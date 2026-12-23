package com.example.domain

import com.example.data.local.StudyTaskEntity
import com.example.data.model.TaskRecurrence
import java.util.Calendar

enum class SpacedRepetitionPreset(
  val label: String,
  val shortLabel: String,
  val dayOffsets: List<Int>,
) {
  STANDARD(
    label = "經典艾賓浩斯（+1 / +3 / +7 / +14 天）",
    shortLabel = "+1/+3/+7/+14天",
    dayOffsets = listOf(1, 3, 7, 14),
  ),
  EXAM_CRAM(
    label = "考前衝刺（+1 / +2 / +4 / +7 天）",
    shortLabel = "+1/+2/+4/+7天",
    dayOffsets = listOf(1, 2, 4, 7),
  ),
}

object SpacedRepetitionHelper {

  fun generateReviewTasks(
    baseTask: StudyTaskEntity,
    preset: SpacedRepetitionPreset = SpacedRepetitionPreset.STANDARD,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<StudyTaskEntity> {
    val cleanTitle = baseTask.title.trim().removePrefix("[複習]").trim()
    if (cleanTitle.isEmpty()) return emptyList()
    val duration = (baseTask.dueTimeMillis - baseTask.startTimeMillis).coerceIn(30 * 60_000L, 4 * 3_600_000L)
    val parsed = NotesChecklistCodec.parse(baseTask.notes)
    val resetChecklist = parsed.checklist.map { it.copy(isChecked = false) }
    val reviewNotes = NotesChecklistCodec.encode(resetChecklist, parsed.plainNotes)

    return preset.dayOffsets.map { offsetDays ->
      val startCal =
        Calendar.getInstance().apply {
          timeInMillis = baseTask.startTimeMillis
          add(Calendar.DAY_OF_YEAR, offsetDays)
        }
      val startMillis = startCal.timeInMillis
      val dueMillis = startMillis + duration
      StudyTaskEntity(
        id = 0L,
        title = "[複習 D+$offsetDays] $cleanTitle",
        courseName = baseTask.courseName.trim(),
        categoryKey = baseTask.categoryKey,
        priority = baseTask.priority,
        notes = reviewNotes,
        startTimeMillis = startMillis,
        dueTimeMillis = dueMillis,
        isCompleted = false,
        syncEnabled = baseTask.syncEnabled,
        updatedAtMillis = nowMillis,
        reminderMinutesBefore = baseTask.reminderMinutesBefore,
        recurrenceRule = TaskRecurrence.NONE,
        estimatedPomodoros = baseTask.estimatedPomodoros.coerceIn(0, 2),
      )
    }
  }
}
