package com.example.domain

import com.example.data.local.StudyTaskEntity
import com.example.data.model.TaskRecurrence
import java.util.Calendar

object RecurringTaskHelper {

  fun computeNextOccurrence(
    completedTask: StudyTaskEntity,
    nowMillis: Long = System.currentTimeMillis(),
  ): StudyTaskEntity? {
    val rule = completedTask.recurrenceRule
    if (rule == TaskRecurrence.NONE) return null

    val duration = (completedTask.dueTimeMillis - completedTask.startTimeMillis).coerceAtLeast(30 * 60 * 1000L)
    var nextStart = shiftMillisByRecurrence(completedTask.startTimeMillis, rule)
    var nextDue = nextStart + duration

    // If the task was severely overdue, advance until the next occurrence's due date is in the future
    var guard = 0
    while (nextDue <= nowMillis && guard < 120) {
      nextStart = shiftMillisByRecurrence(nextStart, rule)
      nextDue = nextStart + duration
      guard++
    }

    val parsedNotes = NotesChecklistCodec.parse(completedTask.notes)
    val resetChecklist = parsedNotes.checklist.map { it.copy(isChecked = false) }
    val resetNotes = NotesChecklistCodec.encode(resetChecklist, parsedNotes.plainNotes)

    return completedTask.copy(
      id = 0L,
      notes = resetNotes,
      startTimeMillis = nextStart,
      dueTimeMillis = nextDue,
      isCompleted = false,
      calendarEventId = null,
      isDeleted = false,
      updatedAtMillis = nowMillis,
      lastSyncedAtMillis = null,
      lastSyncedHash = null,
    )
  }

  fun shiftMillisByRecurrence(millis: Long, rule: TaskRecurrence): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    when (rule) {
      TaskRecurrence.NONE -> Unit
      TaskRecurrence.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
      TaskRecurrence.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
      TaskRecurrence.BIWEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 14)
      TaskRecurrence.MONTHLY -> cal.add(Calendar.MONTH, 1)
    }
    return cal.timeInMillis
  }

  fun rescheduleIntervalToToday(
    startMillis: Long,
    dueMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
  ): Pair<Long, Long> {
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val dueCal = Calendar.getInstance().apply { timeInMillis = dueMillis }
    val duration = (dueMillis - startMillis).coerceAtLeast(30 * 60 * 1000L)

    val targetDueCal =
      Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, dueCal.get(Calendar.HOUR_OF_DAY))
        set(Calendar.MINUTE, dueCal.get(Calendar.MINUTE))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    // If today's original due clock time already passed, move to tomorrow at that time (or +2h today if close)
    if (targetDueCal.timeInMillis <= nowCal.timeInMillis) {
      targetDueCal.add(Calendar.DAY_OF_YEAR, 1)
    }
    val newDue = targetDueCal.timeInMillis
    val newStart = newDue - duration
    return newStart to newDue
  }
}
