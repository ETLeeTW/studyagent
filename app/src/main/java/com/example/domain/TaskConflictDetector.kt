package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.util.StudyFormatters
import java.util.Calendar

@Immutable
data class CalendarEventSignature(
  val title: String,
  val description: String,
  val location: String,
  val startTimeMillis: Long,
  val endTimeMillis: Long,
  val allDay: Boolean,
)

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
  val recurrenceRule: TaskRecurrence = TaskRecurrence.NONE,
  val estimatedPomodoros: Int = 0,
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
      recurrenceRule = task.recurrenceRule,
      estimatedPomodoros = task.estimatedPomodoros,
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

  private const val MAX_TASK_DURATION_FOR_COURSE_CONFLICT_MS = 24L * 60L * 60L * 1000L

  /**
   * True when two minute-of-day intervals strictly overlap. Touching endpoints do NOT conflict.
   */
  fun minutesOverlap(startA: Int, endA: Int, startB: Int, endB: Int): Boolean {
    val aStart = minOf(startA, endA)
    val aEnd = maxOf(startA, endA)
    val bStart = minOf(startB, endB)
    val bEnd = maxOf(startB, endB)
    return aStart < bEnd && bStart < aEnd
  }

  /**
   * Maps courseId -> list of conflicting courseIds on the same weekday within the same semester.
   */
  fun computeCourseConflicts(courses: List<CourseScheduleEntity>): Map<Long, List<Long>> {
    val valid = courses.filter { it.id > 0L }
    if (valid.size <= 1) return emptyMap()

    val conflicts = mutableMapOf<Long, MutableList<Long>>()
    valid
      .groupBy { it.semester.trim() to it.dayOfWeek }
      .values
      .forEach { group ->
        val sorted = group.sortedBy { it.startMinuteOfDay }
        for (i in sorted.indices) {
          val a = sorted[i]
          for (j in i + 1 until sorted.size) {
            val b = sorted[j]
            if (minutesOverlap(a.startMinuteOfDay, a.endMinuteOfDay, b.startMinuteOfDay, b.endMinuteOfDay)) {
              conflicts.getOrPut(a.id) { mutableListOf() }.add(b.id)
              conflicts.getOrPut(b.id) { mutableListOf() }.add(a.id)
            }
          }
        }
      }
    return conflicts
  }

  fun findCourseConflictsForCandidate(
    semester: String,
    dayOfWeek: Int,
    startMinuteOfDay: Int,
    endMinuteOfDay: Int,
    excludeCourseId: Long? = null,
    existingCourses: List<CourseScheduleEntity>,
  ): List<CourseScheduleEntity> {
    val cleanSem = semester.trim()
    return existingCourses
      .filter { other ->
        other.semester.trim() == cleanSem &&
          other.dayOfWeek == dayOfWeek &&
          (excludeCourseId == null || other.id != excludeCourseId) &&
          minutesOverlap(startMinuteOfDay, endMinuteOfDay, other.startMinuteOfDay, other.endMinuteOfDay)
      }
      .sortedBy { it.startMinuteOfDay }
  }

  /**
   * Detects uncompleted active tasks (<= 24h window so long multi-day projects don't false-alarm)
   * whose scheduled time overlaps any class slot on the matching weekday (1=Mon .. 7=Sun).
   * Returns taskId -> distinct conflicting course names.
   */
  fun computeTaskCourseConflicts(
    tasks: List<StudyTaskEntity>,
    courses: List<CourseScheduleEntity>,
  ): Map<Long, List<String>> {
    if (tasks.isEmpty() || courses.isEmpty()) return emptyMap()
    val coursesByDay = courses.groupBy { it.dayOfWeek }
    val result = mutableMapOf<Long, List<String>>()
    val cal = Calendar.getInstance()

    tasks.forEach { task ->
      if (task.isDeleted || task.isCompleted || task.id <= 0L) return@forEach
      val start = minOf(task.startTimeMillis, task.dueTimeMillis)
      val end = maxOf(task.startTimeMillis, task.dueTimeMillis)
      if (end - start > MAX_TASK_DURATION_FOR_COURSE_CONFLICT_MS) return@forEach

      val hits = linkedSetOf<String>()
      // Check start day and end day (if crossing midnight)
      cal.timeInMillis = start
      val startDayIso = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
      val startMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
      cal.timeInMillis = end
      val endDayIso = calendarDayToIso(cal.get(Calendar.DAY_OF_WEEK))
      val endMinute = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

      if (startDayIso == endDayIso) {
        val taskEndMin = if (endMinute <= startMinute) startMinute + 1 else endMinute
        coursesByDay[startDayIso]?.forEach { course ->
          if (minutesOverlap(startMinute, taskEndMin, course.startMinuteOfDay, course.endMinuteOfDay)) {
            hits.add(course.courseName)
          }
        }
      } else {
        coursesByDay[startDayIso]?.forEach { course ->
          if (minutesOverlap(startMinute, 24 * 60, course.startMinuteOfDay, course.endMinuteOfDay)) {
            hits.add(course.courseName)
          }
        }
        coursesByDay[endDayIso]?.forEach { course ->
          if (minutesOverlap(0, endMinute.coerceAtLeast(0), course.startMinuteOfDay, course.endMinuteOfDay)) {
            hits.add(course.courseName)
          }
        }
      }
      if (hits.isNotEmpty()) {
        result[task.id] = hits.toList()
      }
    }
    return result
  }

  private fun calendarDayToIso(calendarDayOfWeek: Int): Int {
    return when (calendarDayOfWeek) {
      Calendar.MONDAY -> 1
      Calendar.TUESDAY -> 2
      Calendar.WEDNESDAY -> 3
      Calendar.THURSDAY -> 4
      Calendar.FRIDAY -> 5
      Calendar.SATURDAY -> 6
      Calendar.SUNDAY -> 7
      else -> 1
    }
  }

  fun eventSignature(event: LocalCalendarEvent): CalendarEventSignature =
    CalendarEventSignature(
      title = event.title.trim(),
      description = event.description.replace("\r\n", "\n").trim(),
      location = event.location.trim(),
      startTimeMillis = event.startTimeMillis,
      endTimeMillis = event.endTimeMillis,
      allDay = event.allDay,
    )

  /**
   * Finds exact duplicate calendar events so only 1 keeper remains per identical group.
   * Prefers keeping an event already linked to a Room task ([linkedEventIds]), then smallest id.
   */
  fun findExactDuplicateCalendarEvents(
    events: List<LocalCalendarEvent>,
    linkedEventIds: Set<Long> = emptySet(),
  ): List<LocalCalendarEvent> {
    if (events.size <= 1) return emptyList()
    val toRemove = mutableListOf<LocalCalendarEvent>()
    events
      .groupBy(::eventSignature)
      .values
      .filter { it.size > 1 }
      .forEach { group ->
        val keeper =
          group.minWith(
            compareBy<LocalCalendarEvent>(
              { if (it.id in linkedEventIds) 0 else 1 },
              { it.id },
            )
          )
        group.forEach { candidate ->
          if (candidate.id != keeper.id) {
            toRemove.add(candidate)
          }
        }
      }
    return toRemove
  }

  /**
   * Finds an existing unlinked local calendar event matching a task's prospective content signature,
   * preferring [preferredCalendarId] so sync links instead of inserting a duplicate event.
   */
  fun findMatchingUnlinkedEvent(
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
    events: List<LocalCalendarEvent>,
    linkedEventIds: Set<Long>,
    preferredCalendarId: Long? = null,
  ): LocalCalendarEvent? {
    val safeEnd =
      if (endTimeMillis > startTimeMillis) endTimeMillis
      else startTimeMillis + 60 * 60 * 1000L
    val targetSig =
      CalendarEventSignature(
        title = title.trim(),
        description = description.replace("\r\n", "\n").trim(),
        location = location.trim(),
        startTimeMillis = startTimeMillis,
        endTimeMillis = safeEnd,
        allDay = false,
      )
    return events
      .filter { it.id !in linkedEventIds && eventSignature(it) == targetSig }
      .minWithOrNull(
        compareBy<LocalCalendarEvent>(
          { if (preferredCalendarId != null && it.calendarId == preferredCalendarId) 0 else 1 },
          { it.id },
        )
      )
  }

  /**
   * Finds exact duplicate events across multiple calendars (e.g. same event existing in both the
   * dedicated app calendar and the selected synced local calendar). Keeps the single best event per
   * identical signature (linked > [preferredCalendarId] > smallest event id) and only returns
   * duplicates whose calendarId is in [deletableCalendarIds].
   */
  fun findCrossCalendarDuplicateEvents(
    events: List<LocalCalendarEvent>,
    linkedEventIds: Set<Long> = emptySet(),
    preferredCalendarId: Long? = null,
    deletableCalendarIds: Set<Long> = emptySet(),
  ): List<LocalCalendarEvent> {
    if (events.size <= 1 || deletableCalendarIds.isEmpty()) return emptyList()
    val toRemove = mutableListOf<LocalCalendarEvent>()
    events
      .groupBy(::eventSignature)
      .values
      .filter { it.size > 1 }
      .forEach { group ->
        val keeper =
          group.minWith(
            compareBy<LocalCalendarEvent>(
              { if (it.id in linkedEventIds) 0 else 1 },
              { if (preferredCalendarId != null && it.calendarId == preferredCalendarId) 0 else 1 },
              { it.id },
            )
          )
        group.forEach { candidate ->
          if (candidate.id != keeper.id && candidate.calendarId in deletableCalendarIds) {
            toRemove.add(candidate)
          }
        }
      }
    return toRemove
  }

  /**
   * Deduplicates calendar events for UI display, keeping one best entry per identical signature
   * (preferring events linked to Room tasks, then smallest id).
   */
  fun deduplicateEventsForDisplay(
    events: List<LocalCalendarEvent>,
    linkedEventIds: Set<Long> = emptySet(),
  ): List<LocalCalendarEvent> {
    if (events.size <= 1) return events
    val keepersBySig =
      events
        .groupBy(::eventSignature)
        .mapValues { (_, group) ->
          group.minWith(
            compareBy<LocalCalendarEvent>(
              { if (it.id in linkedEventIds) 0 else 1 },
              { it.id },
            )
          )
        }
    val seen = mutableSetOf<CalendarEventSignature>()
    val result = mutableListOf<LocalCalendarEvent>()
    events.forEach { event ->
      val sig = eventSignature(event)
      if (seen.add(sig)) {
        result.add(keepersBySig.getValue(sig))
      }
    }
    return result
  }
}
