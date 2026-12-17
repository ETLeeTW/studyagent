package com.example.data.calendar

import com.example.data.local.StudyTaskDao
import com.example.data.local.StudyTaskEntity
import com.example.data.model.ConflictStrategy
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.SyncResult
import com.example.data.model.TaskCategory
import com.example.data.preferences.SyncPreferencesRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CalendarSyncManager(
  private val taskDao: StudyTaskDao,
  private val calendarDataSource: CalendarProviderDataSource,
  private val preferencesRepository: SyncPreferencesRepository,
) {
  private val syncMutex = Mutex()

  suspend fun syncNow(): SyncResult =
    syncMutex.withLock {
      if (!calendarDataSource.hasCalendarPermissions()) {
        return SyncResult(message = "尚未授權本機日曆讀寫權限，請先授權後再進行同步。", isError = true)
      }

      val prefs = preferencesRepository.getSnapshot()
      val dedicatedCalendar =
        if (prefs.useDedicatedCalendarForNewTasks) {
          calendarDataSource.ensureDedicatedAppCalendar()?.also { cal ->
            preferencesRepository.setDedicatedCalendarId(cal.id)
          }
        } else {
          null
        }

      val calendarId =
        prefs.selectedCalendarId
          ?: dedicatedCalendar?.id
          ?: return SyncResult(message = "尚未指定目標日曆，請先於同步設定選擇日曆。", isError = true)

      if (prefs.selectedCalendarId == null && dedicatedCalendar != null) {
        preferencesRepository.setSelectedCalendar(dedicatedCalendar.id, dedicatedCalendar.displayName)
      }

      val newEventTargetCalendarId =
        if (prefs.useDedicatedCalendarForNewTasks && dedicatedCalendar != null) {
          dedicatedCalendar.id
        } else {
          calendarId
        }

      val now = System.currentTimeMillis()
      val windowStart = now - 30L * 24 * 60 * 60 * 1000
      val windowEnd = now + 180L * 24 * 60 * 60 * 1000

      val primaryEvents = calendarDataSource.getEventsForCalendar(calendarId, windowStart, windowEnd)
      val dedicatedEvents =
        if (newEventTargetCalendarId != calendarId) {
          calendarDataSource.getEventsForCalendar(newEventTargetCalendarId, windowStart, windowEnd)
        } else {
          emptyList()
        }
      val events = (primaryEvents + dedicatedEvents).distinctBy { it.id }
      val eventsById = events.associateBy { it.id }
      val localTasks = taskDao.getAllTasksIncludingDeleted()

      var pushed = 0
      var pulled = 0
      var imported = 0
      var deleted = 0
      var conflicts = 0

      val linkedEventIds = mutableSetOf<Long>()

      for (task in localTasks) {
        if (!task.syncEnabled) {
          task.calendarEventId?.let { linkedEventIds.add(it) }
          continue
        }

        val eventId = task.calendarEventId
        val remoteEvent = if (eventId != null) eventsById[eventId] else null

        if (task.isDeleted) {
          if (remoteEvent != null) {
            when (prefs.conflictStrategy) {
              ConflictStrategy.CALENDAR_WINS -> {
                val restored = restoreTaskFromEvent(task, remoteEvent, now)
                taskDao.update(restored)
                linkedEventIds.add(remoteEvent.id)
                pulled++
                conflicts++
              }
              ConflictStrategy.APP_WINS,
              ConflictStrategy.LATEST_WINS -> {
                if (calendarDataSource.deleteEvent(remoteEvent.id)) {
                  deleted++
                }
                taskDao.hardDelete(task.id)
              }
            }
          } else {
            taskDao.hardDelete(task.id)
          }
          continue
        }

        if (eventId == null) {
          val newEventId =
            calendarDataSource.insertEvent(
              calendarId = newEventTargetCalendarId,
              title = task.calendarTitle(),
              description = task.notes,
              location = task.courseName,
              startTimeMillis = task.startTimeMillis,
              endTimeMillis = task.dueTimeMillis,
            )
          if (newEventId != null) {
            taskDao.update(
              task.copy(
                calendarEventId = newEventId,
                lastSyncedAtMillis = now,
                lastSyncedHash = task.calendarContentHash(),
              )
            )
            linkedEventIds.add(newEventId)
            pushed++
          }
          continue
        }

        if (remoteEvent == null) {
          // Only treat as deleted on calendar if task falls inside queried sync window
          val inWindow = task.startTimeMillis in windowStart..windowEnd
          if (!inWindow) {
            linkedEventIds.add(eventId)
            continue
          }

          val appModifiedSinceSync = task.updatedAtMillis > (task.lastSyncedAtMillis ?: 0L)
          when (prefs.conflictStrategy) {
            ConflictStrategy.APP_WINS -> {
              val recreatedId =
                calendarDataSource.insertEvent(
                  calendarId = calendarId,
                  title = task.calendarTitle(),
                  description = task.notes,
                  location = task.courseName,
                  startTimeMillis = task.startTimeMillis,
                  endTimeMillis = task.dueTimeMillis,
                )
              if (recreatedId != null) {
                taskDao.update(
                  task.copy(
                    calendarEventId = recreatedId,
                    lastSyncedAtMillis = now,
                    lastSyncedHash = task.calendarContentHash(),
                  )
                )
                linkedEventIds.add(recreatedId)
                pushed++
                conflicts++
              }
            }
            ConflictStrategy.CALENDAR_WINS -> {
              taskDao.hardDelete(task.id)
              deleted++
            }
            ConflictStrategy.LATEST_WINS -> {
              if (appModifiedSinceSync) {
                val recreatedId =
                  calendarDataSource.insertEvent(
                    calendarId = calendarId,
                    title = task.calendarTitle(),
                    description = task.notes,
                    location = task.courseName,
                    startTimeMillis = task.startTimeMillis,
                    endTimeMillis = task.dueTimeMillis,
                  )
                if (recreatedId != null) {
                  taskDao.update(
                    task.copy(
                      calendarEventId = recreatedId,
                      lastSyncedAtMillis = now,
                      lastSyncedHash = task.calendarContentHash(),
                    )
                  )
                  linkedEventIds.add(recreatedId)
                  pushed++
                  conflicts++
                }
              } else {
                taskDao.hardDelete(task.id)
                deleted++
              }
            }
          }
          continue
        }

        linkedEventIds.add(remoteEvent.id)
        val currentAppHash = task.calendarContentHash()
        val currentEventHash = remoteEvent.contentHash()
        val lastHash = task.lastSyncedHash

        val appChanged = lastHash == null || currentAppHash != lastHash
        val calendarChanged = lastHash != null && currentEventHash != lastHash

        when {
          !appChanged && !calendarChanged -> Unit
          appChanged && !calendarChanged -> {
            if (pushTaskToEvent(task, remoteEvent.id, now)) pushed++
          }
          !appChanged && calendarChanged -> {
            val updated = mergeEventIntoTask(task, remoteEvent, now)
            taskDao.update(updated)
            pulled++
          }
          else -> {
            // Both sides changed (or initial link with existing hash mismatch)
            conflicts++
            when (prefs.conflictStrategy) {
              ConflictStrategy.APP_WINS -> {
                if (pushTaskToEvent(task, remoteEvent.id, now)) pushed++
              }
              ConflictStrategy.CALENDAR_WINS -> {
                val updated = mergeEventIntoTask(task, remoteEvent, now)
                taskDao.update(updated)
                pulled++
              }
              ConflictStrategy.LATEST_WINS -> {
                val appEditedAfterSync = task.updatedAtMillis > (task.lastSyncedAtMillis ?: 0L)
                if (appEditedAfterSync && !remoteEvent.dirty) {
                  if (pushTaskToEvent(task, remoteEvent.id, now)) pushed++
                } else if (remoteEvent.dirty && !appEditedAfterSync) {
                  val updated = mergeEventIntoTask(task, remoteEvent, now)
                  taskDao.update(updated)
                  pulled++
                } else if (appEditedAfterSync) {
                  if (pushTaskToEvent(task, remoteEvent.id, now)) pushed++
                } else {
                  val updated = mergeEventIntoTask(task, remoteEvent, now)
                  taskDao.update(updated)
                  pulled++
                }
              }
            }
          }
        }
      }

      // Import new events from the selected system calendar that aren't tracked in Room yet
      for (event in events) {
        if (event.id !in linkedEventIds) {
          val (category, cleanTitle) = TaskCategory.fromTitleOrDefault(event.title)
          val importedTask =
            StudyTaskEntity(
              title = cleanTitle,
              courseName = event.location,
              category = category,
              notes = event.description,
              startTimeMillis = event.startTimeMillis,
              dueTimeMillis = event.endTimeMillis,
              isCompleted = false,
              calendarEventId = event.id,
              syncEnabled = true,
              isDeleted = false,
              updatedAtMillis = now,
              lastSyncedAtMillis = now,
              lastSyncedHash = event.contentHash(),
            )
          taskDao.insert(importedTask)
          imported++
        }
      }

      val summary =
        buildString {
          append("雙向同步完成：")
          val parts = mutableListOf<String>()
          if (pushed > 0) parts.add("上傳 $pushed 筆")
          if (pulled > 0) parts.add("更新 $pulled 筆")
          if (imported > 0) parts.add("匯入 $imported 筆")
          if (deleted > 0) parts.add("移除 $deleted 筆")
          if (conflicts > 0) parts.add("解決衝突 $conflicts 筆")
          if (parts.isEmpty()) {
            append("資料皆為最新狀態")
          } else {
            append(parts.joinToString("、"))
          }
        }

      preferencesRepository.updateLastSyncInfo(now, summary)

      return SyncResult(
        pushedCount = pushed,
        pulledCount = pulled,
        importedCount = imported,
        deletedCount = deleted,
        conflictsResolved = conflicts,
        timestampMillis = now,
        message = summary,
        isError = false,
      )
    }

  private suspend fun pushTaskToEvent(
    task: StudyTaskEntity,
    eventId: Long,
    now: Long,
  ): Boolean {
    val ok =
      calendarDataSource.updateEvent(
        eventId = eventId,
        title = task.calendarTitle(),
        description = task.notes,
        location = task.courseName,
        startTimeMillis = task.startTimeMillis,
        endTimeMillis = task.dueTimeMillis,
      )
    if (ok) {
      taskDao.update(
        task.copy(lastSyncedAtMillis = now, lastSyncedHash = task.calendarContentHash())
      )
    }
    return ok
  }

  private fun mergeEventIntoTask(
    task: StudyTaskEntity,
    event: LocalCalendarEvent,
    now: Long,
  ): StudyTaskEntity {
    val (parsedCategory, cleanTitle) = TaskCategory.fromTitleOrDefault(event.title)
    val resolvedCategory =
      if (parsedCategory == TaskCategory.OTHER && task.category != TaskCategory.OTHER) {
        task.category
      } else {
        parsedCategory
      }
    val merged =
      task.copy(
        title = cleanTitle,
        courseName = event.location.ifBlank { task.courseName },
        category = resolvedCategory,
        notes = event.description,
        startTimeMillis = event.startTimeMillis,
        dueTimeMillis = event.endTimeMillis,
        updatedAtMillis = now,
        lastSyncedAtMillis = now,
      )
    return merged.copy(lastSyncedHash = merged.calendarContentHash())
  }

  private fun restoreTaskFromEvent(
    task: StudyTaskEntity,
    event: LocalCalendarEvent,
    now: Long,
  ): StudyTaskEntity {
    return mergeEventIntoTask(task.copy(isDeleted = false), event, now)
  }
}
