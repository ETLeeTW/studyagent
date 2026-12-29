package com.example.platform

import androidx.compose.runtime.Immutable
import com.example.data.local.StudyTaskEntity
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.SyncResult

@Immutable
data class CalendarDedupOutcome(
  val deletedIds: List<Long> = emptyList(),
  val blockedCount: Int = 0,
)

interface PlatformCalendarBridge {
  fun hasCalendarPermissions(): Boolean = false

  fun hasReadCalendarPermission(): Boolean = false

  suspend fun getAllCalendars(): List<DeviceCalendarInfo> = emptyList()

  suspend fun getWritableCalendars(): List<DeviceCalendarInfo> = emptyList()

  suspend fun ensureDedicatedAppCalendar(): DeviceCalendarInfo? = null

  suspend fun getCalendarInstances(
    visibleCalendarIds: Set<Long>,
    calendarsById: Map<Long, DeviceCalendarInfo>,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> = emptyList()

  suspend fun getEventsForCalendar(
    calendarId: Long,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> = emptyList()

  suspend fun insertEvent(
    calendarId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
    rrule: String? = null,
  ): Long? = null

  suspend fun updateEvent(
    eventId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
  ): Boolean = false

  suspend fun deduplicateDedicatedCalendarEvents(linkedEventIds: Set<Long>): List<Long> = emptyList()

  suspend fun deduplicateCalendarEventsDetailed(
    targetCalendarIds: Set<Long>,
    linkedEventIds: Set<Long>,
  ): CalendarDedupOutcome = CalendarDedupOutcome()

  suspend fun syncNow(): SyncResult =
    SyncResult(message = "桌面版不支援系統日曆雙向同步，請改用課表 .ics 匯出")

  fun schedulePeriodicSync(intervalHours: Int) {}

  fun cancelPeriodicSync() {}
}

object NoOpPlatformCalendarBridge : PlatformCalendarBridge

interface PlatformStudyHooks {
  fun scheduleOrCancelTaskReminder(task: StudyTaskEntity) {}

  fun cancelTaskReminder(taskId: Long) {}

  fun rescheduleAllTaskReminders(tasks: List<StudyTaskEntity>) {}

  fun requestTasksWidgetUpdate() {}

  fun requestTimetableWidgetUpdate() {}

  fun scheduleOrCancelAutoBackup(enabled: Boolean, intervalHours: Int) {}

  fun notifyDesktopMessage(title: String, message: String) {}
}

object NoOpPlatformStudyHooks : PlatformStudyHooks
