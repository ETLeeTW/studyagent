package com.example.platform

import android.content.Context
import com.example.data.backup.AutoBackupScheduler
import com.example.data.calendar.CalendarProviderDataSource
import com.example.data.calendar.CalendarSyncManager
import com.example.data.calendar.CalendarSyncWorker
import com.example.data.local.StudyTaskEntity
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.SyncResult
import com.example.data.reminder.TaskReminderScheduler
import com.example.widget.StudyPlannerWidgetUpdater
import com.example.widget.TimetableWidgetUpdater

class AndroidCalendarBridge(
  private val appContext: Context,
  private val calendarDataSource: CalendarProviderDataSource,
  private val syncManager: CalendarSyncManager,
) : PlatformCalendarBridge {
  override fun hasCalendarPermissions(): Boolean = calendarDataSource.hasCalendarPermissions()

  override fun hasReadCalendarPermission(): Boolean = calendarDataSource.hasReadCalendarPermission()

  override suspend fun getAllCalendars(): List<DeviceCalendarInfo> =
    calendarDataSource.getAllCalendars()

  override suspend fun getWritableCalendars(): List<DeviceCalendarInfo> =
    calendarDataSource.getWritableCalendars()

  override suspend fun ensureDedicatedAppCalendar(): DeviceCalendarInfo? =
    calendarDataSource.ensureDedicatedAppCalendar()

  override suspend fun getCalendarInstances(
    visibleCalendarIds: Set<Long>,
    calendarsById: Map<Long, DeviceCalendarInfo>,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> =
    calendarDataSource.getCalendarInstances(
      visibleCalendarIds = visibleCalendarIds,
      calendarsById = calendarsById,
      windowStartMillis = windowStartMillis,
      windowEndMillis = windowEndMillis,
    )

  override suspend fun getEventsForCalendar(
    calendarId: Long,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> =
    calendarDataSource.getEventsForCalendar(calendarId, windowStartMillis, windowEndMillis)

  override suspend fun insertEvent(
    calendarId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
    rrule: String?,
  ): Long? =
    calendarDataSource.insertEvent(
      calendarId = calendarId,
      title = title,
      description = description,
      location = location,
      startTimeMillis = startTimeMillis,
      endTimeMillis = endTimeMillis,
      rrule = rrule,
    )

  override suspend fun updateEvent(
    eventId: Long,
    title: String,
    description: String,
    location: String,
    startTimeMillis: Long,
    endTimeMillis: Long,
  ): Boolean =
    calendarDataSource.updateEvent(
      eventId = eventId,
      title = title,
      description = description,
      location = location,
      startTimeMillis = startTimeMillis,
      endTimeMillis = endTimeMillis,
    )

  override suspend fun deduplicateDedicatedCalendarEvents(linkedEventIds: Set<Long>): List<Long> =
    calendarDataSource.deduplicateDedicatedCalendarEvents(linkedEventIds)

  override suspend fun deduplicateCalendarEventsDetailed(
    targetCalendarIds: Set<Long>,
    linkedEventIds: Set<Long>,
  ): CalendarDedupOutcome {
    val result = calendarDataSource.deduplicateCalendarEventsDetailed(targetCalendarIds, linkedEventIds)
    return CalendarDedupOutcome(
      deletedIds = result.deletedIds,
      blockedCount = result.blockedCount,
    )
  }

  override suspend fun syncNow(): SyncResult = syncManager.syncNow()

  override fun schedulePeriodicSync(intervalHours: Int) {
    CalendarSyncWorker.schedulePeriodicSync(appContext, intervalHours)
  }

  override fun cancelPeriodicSync() {
    CalendarSyncWorker.cancelPeriodicSync(appContext)
  }
}

class AndroidStudyHooks(
  private val appContext: Context,
) : PlatformStudyHooks {
  override fun scheduleOrCancelTaskReminder(task: StudyTaskEntity) {
    TaskReminderScheduler.scheduleOrCancel(appContext, task)
  }

  override fun cancelTaskReminder(taskId: Long) {
    TaskReminderScheduler.cancel(appContext, taskId)
  }

  override fun rescheduleAllTaskReminders(tasks: List<StudyTaskEntity>) {
    TaskReminderScheduler.rescheduleAll(appContext, tasks)
  }

  override fun requestTasksWidgetUpdate() {
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  override fun requestTimetableWidgetUpdate() {
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  override fun scheduleOrCancelAutoBackup(enabled: Boolean, intervalHours: Int) {
    AutoBackupScheduler.scheduleOrCancel(appContext, enabled, intervalHours)
  }
}
