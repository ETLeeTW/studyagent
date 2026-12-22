package com.example.data.calendar

import com.example.data.local.StudyTaskDao
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryDao
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.ConflictStrategy
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.SyncResult
import com.example.data.model.TaskCategory
import com.example.data.preferences.SyncPreferencesRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CalendarSyncManager(
  private val taskDao: StudyTaskDao,
  private val taskCategoryDao: TaskCategoryDao,
  private val calendarDataSource: CalendarProviderDataSource,
  private val preferencesRepository: SyncPreferencesRepository,
) {
  private val syncMutex = Mutex()

  suspend fun syncNow(): SyncResult =
    syncMutex.withLock {
      if (!calendarDataSource.hasCalendarPermissions()) {
        return SyncResult(message = "尚未授權本機日曆讀寫權限，請先授權後再進行同步。", isError = true)
      }

      taskCategoryDao.ensureDefaultCategoriesSeeded()
      val categories = taskCategoryDao.getAll()
      val categoriesByKey = categories.associateBy { it.categoryKey }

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
                val restored = restoreTaskFromEvent(task, remoteEvent, now, categories)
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
              title = task.calendarTitle(categoriesByKey),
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
                lastSyncedHash = task.calendarContentHash(categoriesByKey),
              )
            )
            linkedEventIds.add(newEventId)
            pushed++
          }
          continue
        }

        if (remoteEvent == null) {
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
                  title = task.calendarTitle(categoriesByKey),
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
                    lastSyncedHash = task.calendarContentHash(categoriesByKey),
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
                    title = task.calendarTitle(categoriesByKey),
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
                      lastSyncedHash = task.calendarContentHash(categoriesByKey),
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
        val currentAppHash = task.calendarContentHash(categoriesByKey)
        val currentEventHash = remoteEvent.contentHash()
        val lastHash = task.lastSyncedHash

        val appChanged = lastHash == null || currentAppHash != lastHash
        val calendarChanged = lastHash != null && currentEventHash != lastHash

        when {
          !appChanged && !calendarChanged -> Unit
          appChanged && !calendarChanged -> {
            if (pushTaskToEvent(task, remoteEvent.id, now, categoriesByKey)) pushed++
          }
          !appChanged && calendarChanged -> {
            val updated = mergeEventIntoTask(task, remoteEvent, now, categories)
            taskDao.update(updated)
            pulled++
          }
          else -> {
            conflicts++
            when (prefs.conflictStrategy) {
              ConflictStrategy.APP_WINS -> {
                if (pushTaskToEvent(task, remoteEvent.id, now, categoriesByKey)) pushed++
              }
              ConflictStrategy.CALENDAR_WINS -> {
                val updated = mergeEventIntoTask(task, remoteEvent, now, categories)
                taskDao.update(updated)
                pulled++
              }
              ConflictStrategy.LATEST_WINS -> {
                val appEditedAfterSync = task.updatedAtMillis > (task.lastSyncedAtMillis ?: 0L)
                if (appEditedAfterSync && !remoteEvent.dirty) {
                  if (pushTaskToEvent(task, remoteEvent.id, now, categoriesByKey)) pushed++
                } else if (remoteEvent.dirty && !appEditedAfterSync) {
                  val updated = mergeEventIntoTask(task, remoteEvent, now, categories)
                  taskDao.update(updated)
                  pulled++
                } else if (appEditedAfterSync) {
                  if (pushTaskToEvent(task, remoteEvent.id, now, categoriesByKey)) pushed++
                } else {
                  val updated = mergeEventIntoTask(task, remoteEvent, now, categories)
                  taskDao.update(updated)
                  pulled++
                }
              }
            }
          }
        }
      }

      val removedDedicatedDupIds =
        calendarDataSource.deduplicateDedicatedCalendarEvents(linkedEventIds = linkedEventIds).toSet()
      var dedupedCalendarCount = removedDedicatedDupIds.size
      val remainingEvents = events.filter { it.id !in removedDedicatedDupIds }

      val activeTaskSigs =
        taskDao
          .getActiveTasksOnce()
          .map(com.example.domain.TaskConflictDetector::contentSignature)
          .toMutableSet()

      for (event in remainingEvents) {
        if (event.id !in linkedEventIds) {
          val (categoryKey, cleanTitle) = resolveCategoryAndTitle(event.title, categories)
          val importedTask =
            StudyTaskEntity(
              title = cleanTitle,
              courseName = event.location,
              categoryKey = categoryKey,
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
          val sig = com.example.domain.TaskConflictDetector.contentSignature(importedTask)
          if (sig in activeTaskSigs) {
            if (dedicatedCalendar != null && event.calendarId == dedicatedCalendar.id) {
              if (calendarDataSource.deleteEvent(event.id)) {
                dedupedCalendarCount++
              }
            }
            continue
          }
          taskDao.insert(importedTask)
          activeTaskSigs.add(sig)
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
          if (dedupedCalendarCount > 0) parts.add("清理日曆重複 $dedupedCalendarCount 筆")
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
        deletedCount = deleted + dedupedCalendarCount,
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
    categoriesByKey: Map<String, TaskCategoryEntity>,
  ): Boolean {
    val ok =
      calendarDataSource.updateEvent(
        eventId = eventId,
        title = task.calendarTitle(categoriesByKey),
        description = task.notes,
        location = task.courseName,
        startTimeMillis = task.startTimeMillis,
        endTimeMillis = task.dueTimeMillis,
      )
    if (ok) {
      taskDao.update(
        task.copy(
          lastSyncedAtMillis = now,
          lastSyncedHash = task.calendarContentHash(categoriesByKey),
        )
      )
    }
    return ok
  }

  private fun mergeEventIntoTask(
    task: StudyTaskEntity,
    event: LocalCalendarEvent,
    now: Long,
    categories: List<TaskCategoryEntity>,
  ): StudyTaskEntity {
    val categoriesByKey = categories.associateBy { it.categoryKey }
    val (parsedCategoryKey, cleanTitle) = resolveCategoryAndTitle(event.title, categories)
    val resolvedCategoryKey =
      if (parsedCategoryKey == TaskCategory.KEY_OTHER && task.categoryKey != TaskCategory.KEY_OTHER) {
        task.categoryKey
      } else {
        parsedCategoryKey
      }
    val merged =
      task.copy(
        title = cleanTitle,
        courseName = event.location.ifBlank { task.courseName },
        categoryKey = resolvedCategoryKey,
        notes = event.description,
        startTimeMillis = event.startTimeMillis,
        dueTimeMillis = event.endTimeMillis,
        updatedAtMillis = now,
        lastSyncedAtMillis = now,
      )
    return merged.copy(lastSyncedHash = merged.calendarContentHash(categoriesByKey))
  }

  private fun restoreTaskFromEvent(
    task: StudyTaskEntity,
    event: LocalCalendarEvent,
    now: Long,
    categories: List<TaskCategoryEntity>,
  ): StudyTaskEntity {
    return mergeEventIntoTask(task.copy(isDeleted = false), event, now, categories)
  }

  private fun resolveCategoryAndTitle(
    rawTitle: String,
    categories: List<TaskCategoryEntity>,
  ): Pair<String, String> {
    val trimmed = rawTitle.trim()
    for (cat in categories) {
      val prefix = cat.tagPrefix()
      if (trimmed.startsWith(prefix)) {
        val clean = trimmed.removePrefix(prefix).trim()
        return cat.categoryKey to clean.ifEmpty { trimmed }
      }
      val altPrefix = "[${cat.name.trim()}]"
      if (altPrefix != prefix && trimmed.startsWith(altPrefix)) {
        val clean = trimmed.removePrefix(altPrefix).trim()
        return cat.categoryKey to clean.ifEmpty { trimmed }
      }
    }
    val (legacyCat, cleanTitle) = TaskCategory.fromTitleOrDefault(trimmed)
    return legacyCat.name to cleanTitle
  }
}
