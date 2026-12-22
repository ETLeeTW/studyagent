package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.StudyTaskEntity
import com.example.data.model.TaskPriority
import com.example.util.StudyFormatters

@Immutable
data class TaskContentSignature(
  val title: String,
  val courseName: String,
  val categoryKey: String,
  val priority: TaskPriority,
  val notes: String,
  val startTimeMillis: Long,
  val dueTimeMillis: Long,
  val isCompleted: Boolean,
  val syncEnabled: Boolean,
  val reminderMinutesBefore: Int?,
)

@Immutable
data class BatchImportAnalysis(
  val uniqueTasks: List<StudyTaskEntity>,
  val duplicateIndices: Set<Int>,
  val skippedDuplicates: List<StudyTaskEntity>,
  val conflictIndices: Set<Int>,
  val conflictSummaries: List<String>,
) {
  val duplicateCount: Int
    get() = skippedDuplicates.size

  val conflictCount: Int
    get() = conflictIndices.size
}

/**
 * Pure Kotlin detector for:
 * 1. Exact duplicate tasks (all user-facing fields match identically) so duplicates can be removed
 *    down to a single keeper and blocked from re-import.
 * 2. Time-interval conflicts among active, uncompleted tasks.
 */
object TaskConflictDetector {

  fun contentSignature(task: StudyTaskEntity): TaskContentSignature =
    TaskContentSignature(
      title = task.title.trim(),
      courseName = task.courseName.trim(),
      categoryKey = task.categoryKey.trim(),
      priority = task.priority,
      notes = task.notes.replace("\r\n", "\n").trim(),
      startTimeMillis = task.startTimeMillis,
      dueTimeMillis = task.dueTimeMillis,
      isCompleted = task.isCompleted,
      syncEnabled = task.syncEnabled,
      reminderMinutesBefore = task.reminderMinutesBefore,
    )

  /**
   * Chooses the single row to keep from a non-empty group of identical tasks:
   * prefers a task already linked to a device calendar event so the link is not orphaned,
   * otherwise keeps the oldest row (smallest non-zero id, then earliest updatedAtMillis).
   */
  fun selectKeeper(group: List<StudyTaskEntity>): StudyTaskEntity {
    return group.minWith(
      compareBy<StudyTaskEntity>(
        { if (it.calendarEventId != null) 0 else 1 },
        { if (it.id > 0L) 0 else 1 },
        { if (it.id > 0L) it.id else Long.MAX_VALUE },
        { it.updatedAtMillis },
      )
    )
  }

  /**
   * Returns all exact-duplicate tasks that should be removed so only 1 keeper remains per group.
   */
  fun findExactDuplicatesToRemove(tasks: List<StudyTaskEntity>): List<StudyTaskEntity> {
    if (tasks.size <= 1) return emptyList()
    val toRemove = mutableListOf<StudyTaskEntity>()
    tasks
      .filter { !it.isDeleted }
      .groupBy(::contentSignature)
      .values
      .filter { it.size > 1 }
      .forEach { group ->
        val keeper = selectKeeper(group)
        group.forEach { candidate ->
          if (candidate !== keeper) {
            toRemove.add(candidate)
          }
        }
      }
    return toRemove
  }

  /**
   * Returns a deduplicated list preserving original relative order as closely as possible,
   * keeping the single best row for each exact-duplicate group.
   */
  fun deduplicateKeepBest(tasks: List<StudyTaskEntity>): List<StudyTaskEntity> {
    if (tasks.size <= 1) return tasks
    val keepersBySig =
      tasks
        .groupBy(::contentSignature)
        .mapValues { (_, group) -> selectKeeper(group) }
    val emitted = mutableSetOf<TaskContentSignature>()
    val result = mutableListOf<StudyTaskEntity>()
    tasks.forEach { task ->
      val sig = contentSignature(task)
      if (emitted.add(sig)) {
        result.add(keepersBySig.getValue(sig))
      }
    }
    return result
  }

  fun findExactDuplicatesForCandidate(
    candidate: StudyTaskEntity,
    excludeTaskId: Long? = null,
    existingTasks: List<StudyTaskEntity>,
  ): List<StudyTaskEntity> {
    val sig = contentSignature(candidate)
    return existingTasks.filter { existing ->
      !existing.isDeleted &&
        (excludeTaskId == null || existing.id != excludeTaskId) &&
        contentSignature(existing) == sig
    }
  }

  /**
   * True when two intervals overlap in time. Touching endpoints (e.g. 14:00-15:00 and 15:00-16:00)
   * do NOT count as a conflict. Zero-duration milestones conflict if they fall strictly inside
   * another interval or share the exact same milestone timestamp.
   */
  fun timesOverlap(startA: Long, dueA: Long, startB: Long, dueB: Long): Boolean {
    val aStart = minOf(startA, dueA)
    val aEnd = maxOf(startA, dueA)
    val bStart = minOf(startB, dueB)
    val bEnd = maxOf(startB, dueB)

    return when {
      aStart == aEnd && bStart == bEnd -> aStart == bStart
      aStart == aEnd -> aStart in (bStart + 1) until bEnd || aStart == bStart
      bStart == bEnd -> bStart in (aStart + 1) until aEnd || bStart == aStart
      else -> aStart < bEnd && bStart < aEnd
    }
  }

  fun findTimeConflictsForCandidate(
    startTimeMillis: Long,
    dueTimeMillis: Long,
    excludeTaskId: Long? = null,
    existingTasks: List<StudyTaskEntity>,
  ): List<StudyTaskEntity> {
    return existingTasks
      .filter { other ->
        !other.isDeleted &&
          !other.isCompleted &&
          (excludeTaskId == null || other.id != excludeTaskId) &&
          timesOverlap(startTimeMillis, dueTimeMillis, other.startTimeMillis, other.dueTimeMillis)
      }
      .sortedBy { it.startTimeMillis }
  }

  /**
   * Computes a map of taskId -> list of conflicting uncompleted active taskIds.
   */
  fun computeConflictingTaskIds(tasks: List<StudyTaskEntity>): Map<Long, List<Long>> {
    val activeUnfinished =
      tasks
        .filter { !it.isDeleted && !it.isCompleted && it.id > 0L }
        .sortedBy { it.startTimeMillis }
    if (activeUnfinished.size <= 1) return emptyMap()

    val conflicts = mutableMapOf<Long, MutableList<Long>>()
    for (i in activeUnfinished.indices) {
      val a = activeUnfinished[i]
      for (j in i + 1 until activeUnfinished.size) {
        val b = activeUnfinished[j]
        if (timesOverlap(a.startTimeMillis, a.dueTimeMillis, b.startTimeMillis, b.dueTimeMillis)) {
          conflicts.getOrPut(a.id) { mutableListOf() }.add(b.id)
          conflicts.getOrPut(b.id) { mutableListOf() }.add(a.id)
        }
      }
    }
    return conflicts
  }

  /**
   * Analyzes batch import candidates against existing active tasks (and within the batch itself):
   * - Exact duplicates are placed in [skippedDuplicates] and [duplicateIndices].
   * - Remaining unique tasks are checked for time conflicts against existing active uncompleted
   *   tasks and earlier unique tasks in the same batch.
   */
  fun analyzeBatchImport(
    candidates: List<StudyTaskEntity>,
    existingTasks: List<StudyTaskEntity>,
  ): BatchImportAnalysis {
    val seenSignatures =
      existingTasks
        .filter { !it.isDeleted }
        .map(::contentSignature)
        .toMutableSet()
    val scheduledUnfinished =
      existingTasks
        .filter { !it.isDeleted && !it.isCompleted }
        .toMutableList()

    val uniqueTasks = mutableListOf<StudyTaskEntity>()
    val duplicateIndices = mutableSetOf<Int>()
    val skippedDuplicates = mutableListOf<StudyTaskEntity>()
    val conflictIndices = mutableSetOf<Int>()
    val conflictSummaries = mutableListOf<String>()

    candidates.forEachIndexed { idx, candidate ->
      val sig = contentSignature(candidate)
      if (!seenSignatures.add(sig)) {
        duplicateIndices.add(idx)
        skippedDuplicates.add(candidate)
      } else {
        uniqueTasks.add(candidate)
        if (!candidate.isCompleted) {
          val overlapping =
            scheduledUnfinished.firstOrNull { other ->
              timesOverlap(
                candidate.startTimeMillis,
                candidate.dueTimeMillis,
                other.startTimeMillis,
                other.dueTimeMillis,
              )
            }
          if (overlapping != null) {
            conflictIndices.add(idx)
            val rangeLabel =
              "${StudyFormatters.formatTimeOnly(overlapping.startTimeMillis)}-${StudyFormatters.formatTimeOnly(overlapping.dueTimeMillis)}"
            conflictSummaries.add("「${candidate.title.trim()}」與「${overlapping.title.trim()}」($rangeLabel) 時段重疊")
          }
          scheduledUnfinished.add(candidate)
        }
      }
    }

    return BatchImportAnalysis(
      uniqueTasks = uniqueTasks,
      duplicateIndices = duplicateIndices,
      skippedDuplicates = skippedDuplicates,
      conflictIndices = conflictIndices,
      conflictSummaries = conflictSummaries,
    )
  }
}
