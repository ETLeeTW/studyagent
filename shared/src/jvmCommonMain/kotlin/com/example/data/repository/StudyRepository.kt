package com.example.data.repository

import com.example.data.local.CourseScheduleDao
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogDao
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionDao
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.StudyTaskDao
import com.example.data.local.StudyTaskEntity
import com.example.data.local.SyncConstants
import com.example.data.local.TaskCategoryDao
import com.example.data.local.TaskCategoryEntity
import com.example.data.local.TaskTemplateDao
import com.example.data.local.TaskTemplateEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.DistractionReason
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.PomodoroMode
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.SyncResult
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.preferences.SyncPreferencesRepository
import com.example.domain.BackupRestoreResult
import com.example.domain.IcsCalendarExporter
import com.example.domain.RecurringTaskHelper
import com.example.domain.StudyBackupCodec
import com.example.domain.StudyBackupData
import com.example.domain.StudyBackupPreview
import com.example.domain.TaskConflictDetector
import com.example.platform.CalendarDedupOutcome
import com.example.platform.NoOpPlatformCalendarBridge
import com.example.platform.NoOpPlatformStudyHooks
import com.example.platform.PlatformCalendarBridge
import com.example.platform.PlatformStudyHooks
import com.example.platform.platformCurrentTimeMillis
import com.example.platform.platformRandomUuid
import com.example.platform.runStudyTransaction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow

class StudyRepository(
  private val database: StudyDatabase,
  private val taskDao: StudyTaskDao,
  private val categoryDao: TaskCategoryDao,
  private val courseDao: CourseScheduleDao,
  private val pomodoroDao: PomodoroSessionDao,
  private val distractionDao: DistractionLogDao = database.distractionLogDao(),
  private val templateDao: TaskTemplateDao = database.taskTemplateDao(),
  private val preferencesRepository: SyncPreferencesRepository,
  private val calendarBridge: PlatformCalendarBridge = NoOpPlatformCalendarBridge,
  private val platformHooks: PlatformStudyHooks = NoOpPlatformStudyHooks,
) {
  @Volatile var onLocalMutation: (() -> Unit)? = null
  @Volatile var onLocalSettingsMutation: (() -> Unit)? = null

  private fun notifyLocalMutation() {
    onLocalMutation?.invoke()
  }

  private suspend fun notifyLocalSettingsMutation() {
    preferencesRepository.markCloudSettingsDirty(platformCurrentTimeMillis())
    onLocalSettingsMutation?.invoke()
  }

  val activeTasks: Flow<List<StudyTaskEntity>> = taskDao.observeActiveTasks()
  val unfinishedTasks: Flow<List<StudyTaskEntity>> = taskDao.observeUnfinishedTasks()
  val allCategories: Flow<List<TaskCategoryEntity>> = categoryDao.observeAll()
  val allCourses: Flow<List<CourseScheduleEntity>> = courseDao.observeAllCourses()
  val allSemesters: Flow<List<String>> = courseDao.observeAllSemesters()
  val allDistractionLogs: Flow<List<DistractionLogEntity>> = distractionDao.observeAll()
  val allTaskTemplates: Flow<List<TaskTemplateEntity>> = templateDao.observeAll()

  fun observeCoursesBySemester(semester: String): Flow<List<CourseScheduleEntity>> =
    courseDao.observeCoursesBySemester(semester)

  val allFocusSessions: Flow<List<PomodoroSessionEntity>> = pomodoroDao.observeAllFocusSessions()
  val allPomodoroSessions: Flow<List<PomodoroSessionEntity>> = pomodoroDao.observeAllSessions()
  val recentPomodoroSessions: Flow<List<PomodoroSessionEntity>> = pomodoroDao.observeRecentSessions()
  val syncPreferences: Flow<SyncPreferencesState> = preferencesRepository.preferencesFlow

  fun observeTodayFocusSessions(dateKey: String = todayDateKey()): Flow<List<PomodoroSessionEntity>> =
    pomodoroDao.observeTodayFocusSessions(dateKey)

  fun observeTodayAllSessions(dateKey: String = todayDateKey()): Flow<List<PomodoroSessionEntity>> =
    pomodoroDao.observeTodayAllSessions(dateKey)

  suspend fun ensureCategoriesSeeded() {
    categoryDao.ensureDefaultCategoriesSeeded()
  }

  suspend fun getAllCategories(): List<TaskCategoryEntity> {
    categoryDao.ensureDefaultCategoriesSeeded()
    return categoryDao.getAll()
  }

  suspend fun createCategory(name: String, colorHex: Long): TaskCategoryEntity {
    categoryDao.ensureDefaultCategoriesSeeded()
    val now = platformCurrentTimeMillis()
    val cleanName = name.trim()
    val nextSort = categoryDao.getMaxSortOrder() + 1
    val key = "CUSTOM_${platformRandomUuid().replace("-", "").take(10).uppercase()}"
    val entity =
      TaskCategoryEntity(
        categoryKey = key,
        name = cleanName,
        colorHex = colorHex,
        sortOrder = nextSort,
        isSystemFallback = false,
        createdAtMillis = now,
        syncId = SyncConstants.newSyncId(),
        updatedAtMillis = now,
        isDeleted = false,
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    val id = categoryDao.insertIgnore(entity)
    notifyLocalMutation()
    return entity.copy(id = id)
  }

  suspend fun updateCategory(categoryKey: String, name: String, colorHex: Long) {
    categoryDao.ensureDefaultCategoriesSeeded()
    val existing = categoryDao.getByKey(categoryKey) ?: return
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    categoryDao.update(
      existing.copy(
        name = cleanName,
        colorHex = colorHex,
        updatedAtMillis = platformCurrentTimeMillis(),
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    )
    notifyLocalMutation()
  }

  suspend fun deleteCategory(categoryKey: String): Boolean {
    categoryDao.ensureDefaultCategoriesSeeded()
    val deleted = categoryDao.softDeleteCategoryWithReassignment(categoryKey, platformCurrentTimeMillis())
    if (deleted) {
      notifyLocalMutation()
    }
    return deleted
  }

  suspend fun saveTask(task: StudyTaskEntity): Long {
    val now = platformCurrentTimeMillis()
    var updatedTask =
      task.copy(
        updatedAtMillis = now,
        isDeleted = false,
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    val categoriesByKey = getAllCategories().associateBy { it.categoryKey }

    if (updatedTask.syncEnabled && calendarBridge.hasCalendarPermissions()) {
      val prefs = preferencesRepository.getSnapshot()
      if (updatedTask.id == 0L || updatedTask.calendarEventId == null) {
        val targetCalId =
          if (prefs.useDedicatedCalendarForNewTasks) {
            ensureDedicatedCalendar()?.id ?: prefs.selectedCalendarId
          } else {
            prefs.selectedCalendarId ?: ensureDedicatedCalendar()?.id
          }
        if (targetCalId != null) {
          val newEventId =
            calendarBridge.insertEvent(
              calendarId = targetCalId,
              title = updatedTask.calendarTitle(categoriesByKey),
              description = updatedTask.notes,
              location = updatedTask.courseName,
              startTimeMillis = updatedTask.startTimeMillis,
              endTimeMillis = updatedTask.dueTimeMillis,
            )
          if (newEventId != null) {
            updatedTask =
              updatedTask.copy(
                calendarEventId = newEventId,
                lastSyncedAtMillis = now,
                lastSyncedHash = updatedTask.calendarContentHash(categoriesByKey),
              )
          }
        }
      } else {
        val existingEventId = updatedTask.calendarEventId
        if (existingEventId != null) {
          val updatedOk =
            calendarBridge.updateEvent(
              eventId = existingEventId,
              title = updatedTask.calendarTitle(categoriesByKey),
              description = updatedTask.notes,
              location = updatedTask.courseName,
              startTimeMillis = updatedTask.startTimeMillis,
              endTimeMillis = updatedTask.dueTimeMillis,
            )
          if (updatedOk) {
            updatedTask =
              updatedTask.copy(
                lastSyncedAtMillis = now,
                lastSyncedHash = updatedTask.calendarContentHash(categoriesByKey),
              )
          }
        }
      }
    }

    val savedId =
      if (updatedTask.id == 0L) {
        taskDao.insert(updatedTask)
      } else {
        taskDao.update(updatedTask)
        updatedTask.id
      }
    platformHooks.scheduleOrCancelTaskReminder(updatedTask.copy(id = savedId))
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
    return savedId
  }

  suspend fun ensureDedicatedCalendar(): DeviceCalendarInfo? {
    val dedicated = calendarBridge.ensureDedicatedAppCalendar() ?: return null
    preferencesRepository.setDedicatedCalendarId(dedicated.id)
    val prefs = preferencesRepository.getSnapshot()
    if (prefs.selectedCalendarId == null) {
      preferencesRepository.setSelectedCalendar(dedicated.id, dedicated.displayName)
    }
    return dedicated
  }

  suspend fun toggleTaskCompleted(taskId: Long, completed: Boolean) {
    toggleTaskCompletedAndSpawnNext(taskId, completed)
  }

  suspend fun toggleTaskCompletedAndSpawnNext(taskId: Long, completed: Boolean): StudyTaskEntity? {
    val now = platformCurrentTimeMillis()
    taskDao.markCompleted(taskId, completed, now)
    val updated = taskDao.getTaskById(taskId)
    if (updated != null) {
      platformHooks.scheduleOrCancelTaskReminder(updated)
    } else if (completed) {
      platformHooks.cancelTaskReminder(taskId)
    }

    var spawnedTask: StudyTaskEntity? = null
    if (completed && updated != null && updated.recurrenceRule != TaskRecurrence.NONE) {
      val candidate = RecurringTaskHelper.computeNextOccurrence(updated, now)
      if (candidate != null) {
        val activeTasks = taskDao.getActiveTasksOnce()
        val alreadyExists =
          activeTasks.any { existing ->
            !existing.isCompleted &&
              existing.title.trim() == candidate.title.trim() &&
              existing.startTimeMillis == candidate.startTimeMillis &&
              existing.dueTimeMillis == candidate.dueTimeMillis
          }
        if (!alreadyExists) {
          val insertedId = saveTask(candidate)
          spawnedTask = taskDao.getTaskById(insertedId) ?: candidate.copy(id = insertedId)
        }
      }
    }
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
    return spawnedTask
  }

  suspend fun rescheduleTaskToToday(taskId: Long): Boolean {
    val task = taskDao.getTaskById(taskId) ?: return false
    if (task.isDeleted || task.isCompleted) return false
    val (newStart, newDue) =
      RecurringTaskHelper.rescheduleIntervalToToday(
        startMillis = task.startTimeMillis,
        dueMillis = task.dueTimeMillis,
      )
    saveTask(task.copy(startTimeMillis = newStart, dueTimeMillis = newDue))
    return true
  }

  suspend fun rescheduleTaskByDays(taskId: Long, deltaDays: Int): Boolean {
    if (deltaDays == 0) return false
    val task = taskDao.getTaskById(taskId) ?: return false
    if (task.isDeleted) return false
    val newStart = shiftMillisByDays(task.startTimeMillis, deltaDays)
    val newDue = shiftMillisByDays(task.dueTimeMillis, deltaDays)
    saveTask(task.copy(startTimeMillis = newStart, dueTimeMillis = newDue))
    return true
  }

  suspend fun rescheduleAllOverdueTasks(): Int {
    val now = platformCurrentTimeMillis()
    val overdue =
      taskDao.getActiveTasksOnce().filter { !it.isCompleted && !it.isDeleted && it.dueTimeMillis < now }
    if (overdue.isEmpty()) return 0
    overdue.forEach { task ->
      val (newStart, newDue) =
        RecurringTaskHelper.rescheduleIntervalToToday(
          startMillis = task.startTimeMillis,
          dueMillis = task.dueTimeMillis,
          nowMillis = now,
        )
      saveTask(task.copy(startTimeMillis = newStart, dueTimeMillis = newDue))
    }
    return overdue.size
  }

  suspend fun deleteTask(taskId: Long) {
    deleteTaskInternal(taskId, notifyWidget = true)
  }

  private suspend fun deleteTaskInternal(taskId: Long, notifyWidget: Boolean = true) {
    platformHooks.cancelTaskReminder(taskId)
    taskDao.getTaskById(taskId) ?: return
    taskDao.softDelete(taskId, platformCurrentTimeMillis())
    if (notifyWidget) {
      platformHooks.requestTasksWidgetUpdate()
    }
    notifyLocalMutation()
  }

  suspend fun getActiveTasksOnce(): List<StudyTaskEntity> = taskDao.getActiveTasksOnce()

  suspend fun removeExactDuplicateTasks(): Int {
    val active = taskDao.getActiveTasksOnce()
    val duplicatesToRemove = TaskConflictDetector.findExactDuplicatesToRemove(active)
    duplicatesToRemove.forEach { dup ->
      deleteTaskInternal(dup.id, notifyWidget = false)
    }
    if (duplicatesToRemove.isNotEmpty()) {
      platformHooks.requestTasksWidgetUpdate()
    }
    return duplicatesToRemove.size
  }

  suspend fun deduplicateDedicatedCalendarEvents(): Int {
    if (!calendarBridge.hasCalendarPermissions()) return 0
    val linkedEventIds =
      taskDao.getActiveTasksOnce().mapNotNull { it.calendarEventId }.toSet()
    return calendarBridge.deduplicateDedicatedCalendarEvents(linkedEventIds).size
  }

  suspend fun deduplicateSyncedCalendarEventsDetailed(): CalendarDedupOutcome {
    if (!calendarBridge.hasCalendarPermissions()) {
      return CalendarDedupOutcome(emptyList(), 0)
    }
    val prefs = preferencesRepository.getSnapshot()
    val linkedEventIds =
      taskDao.getActiveTasksOnce().mapNotNull { it.calendarEventId }.toSet()
    val allCalendars = calendarBridge.getAllCalendars()
    val targetIds =
      buildSet {
        prefs.dedicatedCalendarId?.let(::add)
        prefs.selectedCalendarId?.let(::add)
        allCalendars
          .filter { it.isDedicatedAppCalendar || it.id.toString() !in prefs.hiddenCalendarIds }
          .forEach { add(it.id) }
      }
    return calendarBridge.deduplicateCalendarEventsDetailed(targetIds, linkedEventIds)
  }

  suspend fun deduplicateSyncedCalendarEvents(): Int =
    deduplicateSyncedCalendarEventsDetailed().deletedIds.size

  suspend fun restoreTask(task: StudyTaskEntity) {
    val restored =
      task.copy(
        isDeleted = false,
        updatedAtMillis = platformCurrentTimeMillis(),
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    val savedId = taskDao.insert(restored)
    platformHooks.scheduleOrCancelTaskReminder(restored.copy(id = savedId))
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
  }

  suspend fun restoreTasks(tasks: List<StudyTaskEntity>) {
    if (tasks.isEmpty()) return
    val now = platformCurrentTimeMillis()
    tasks.forEach { task ->
      val restored =
        task.copy(
          isDeleted = false,
          updatedAtMillis = now,
          syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
        )
      val savedId = taskDao.insert(restored)
      platformHooks.scheduleOrCancelTaskReminder(restored.copy(id = savedId))
    }
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
  }

  data class BatchUpdateResult(
    val updatedCount: Int,
    val removedDuplicatesCount: Int,
  )

  suspend fun batchUpdateTasks(
    taskIds: Set<Long>,
    categoryKey: String? = null,
    priority: TaskPriority? = null,
    updateCourseName: Boolean = false,
    courseName: String = "",
    isCompleted: Boolean? = null,
    syncEnabled: Boolean? = null,
    shiftDays: Int? = null,
    fixedStartTimeMillis: Long? = null,
    fixedDueTimeMillis: Long? = null,
    updateReminder: Boolean = false,
    reminderMinutesBefore: Int? = null,
  ): BatchUpdateResult {
    if (taskIds.isEmpty()) return BatchUpdateResult(0, 0)
    val now = platformCurrentTimeMillis()
    val cleanCourse = courseName.trim()
    val targets = taskDao.getActiveTasksOnce().filter { it.id in taskIds }
    val hasCalendarAccess = calendarBridge.hasCalendarPermissions()
    val categoriesByKey =
      if (hasCalendarAccess) getAllCategories().associateBy { it.categoryKey } else emptyMap()
    val safeFixedStart =
      if (fixedStartTimeMillis != null && fixedDueTimeMillis != null) {
        minOf(fixedStartTimeMillis, fixedDueTimeMillis)
      } else {
        null
      }
    val safeFixedDue =
      if (fixedStartTimeMillis != null && fixedDueTimeMillis != null) {
        maxOf(fixedStartTimeMillis, fixedDueTimeMillis)
      } else {
        null
      }

    targets.forEach { task ->
      val (newStart, newDue) =
        when {
          safeFixedStart != null && safeFixedDue != null -> safeFixedStart to safeFixedDue
          shiftDays != null && shiftDays != 0 ->
            shiftMillisByDays(task.startTimeMillis, shiftDays) to
              shiftMillisByDays(task.dueTimeMillis, shiftDays)
          else -> task.startTimeMillis to task.dueTimeMillis
        }
      var updated =
        task.copy(
          categoryKey = categoryKey ?: task.categoryKey,
          priority = priority ?: task.priority,
          courseName = if (updateCourseName) cleanCourse else task.courseName,
          isCompleted = isCompleted ?: task.isCompleted,
          syncEnabled = syncEnabled ?: task.syncEnabled,
          startTimeMillis = newStart,
          dueTimeMillis = newDue,
          reminderMinutesBefore =
            if (updateReminder) reminderMinutesBefore else task.reminderMinutesBefore,
          updatedAtMillis = now,
          syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
        )
      val existingEventId = updated.calendarEventId
      if (updated.syncEnabled && existingEventId != null && hasCalendarAccess) {
        val updatedOk =
          calendarBridge.updateEvent(
            eventId = existingEventId,
            title = updated.calendarTitle(categoriesByKey),
            description = updated.notes,
            location = updated.courseName,
            startTimeMillis = updated.startTimeMillis,
            endTimeMillis = updated.dueTimeMillis,
          )
        if (updatedOk) {
          updated =
            updated.copy(
              lastSyncedAtMillis = now,
              lastSyncedHash = updated.calendarContentHash(categoriesByKey),
            )
        }
      }
      taskDao.update(updated)
      platformHooks.scheduleOrCancelTaskReminder(updated)
    }
    val removedDups = removeExactDuplicateTasks()
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
    return BatchUpdateResult(updatedCount = targets.size, removedDuplicatesCount = removedDups)
  }

  private fun shiftMillisByDays(millis: Long, deltaDays: Int): Long {
    val cal = Calendar.getInstance().apply {
      timeInMillis = millis
      add(Calendar.DAY_OF_YEAR, deltaDays)
    }
    return cal.timeInMillis
  }

  suspend fun batchDeleteTasks(taskIds: Set<Long>): List<StudyTaskEntity> {
    if (taskIds.isEmpty()) return emptyList()
    val deleted = taskDao.getActiveTasksOnce().filter { it.id in taskIds }
    deleted.forEach { task ->
      deleteTaskInternal(task.id, notifyWidget = false)
    }
    platformHooks.requestTasksWidgetUpdate()
    return deleted
  }

  suspend fun getAllCourses(): List<CourseScheduleEntity> = courseDao.getAllCourses()

  suspend fun importCourses(courses: List<CourseScheduleEntity>, overwrite: Boolean) {
    val now = platformCurrentTimeMillis()
    val stamped =
      courses.map {
        it.copy(
          updatedAtMillis = now,
          isDeleted = false,
          syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
        )
      }
    if (overwrite) {
      courseDao.softDeleteAll(now)
      if (stamped.isNotEmpty()) {
        courseDao.insertAll(stamped.map { it.copy(id = 0L, syncId = SyncConstants.newSyncId()) })
      }
    } else {
      courseDao.insertAll(stamped)
    }
    stamped.map { it.semester.trim() }.filter { it.isNotEmpty() }.distinct().forEach {
      preferencesRepository.addSavedSemester(it)
    }
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
    notifyLocalSettingsMutation()
  }

  suspend fun addCourse(course: CourseScheduleEntity) {
    val now = platformCurrentTimeMillis()
    courseDao.insert(
      course.copy(
        updatedAtMillis = now,
        isDeleted = false,
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    )
    preferencesRepository.addSavedSemester(course.semester)
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
    notifyLocalSettingsMutation()
  }

  suspend fun updateCourse(course: CourseScheduleEntity) {
    val now = platformCurrentTimeMillis()
    courseDao.insert(
      course.copy(
        updatedAtMillis = now,
        isDeleted = false,
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    )
    preferencesRepository.addSavedSemester(course.semester)
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
    notifyLocalSettingsMutation()
  }

  suspend fun deleteCourse(courseId: Long) {
    courseDao.softDeleteById(courseId, platformCurrentTimeMillis())
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
  }

  suspend fun clearCourses() {
    courseDao.softDeleteAll(platformCurrentTimeMillis())
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
  }

  suspend fun addSavedSemester(semester: String) {
    preferencesRepository.addSavedSemester(semester)
    notifyLocalSettingsMutation()
  }

  suspend fun deleteEntireSemester(semester: String): Int {
    val clean = semester.trim()
    if (clean.isEmpty()) return 0
    val deletedCount = courseDao.softDeleteBySemester(clean, platformCurrentTimeMillis())
    preferencesRepository.removeSavedSemester(clean)
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
    notifyLocalSettingsMutation()
    return deletedCount
  }

  suspend fun restoreCourses(
    courses: List<CourseScheduleEntity>,
    semesterToEnsure: String? = null,
  ) {
    val now = platformCurrentTimeMillis()
    if (courses.isNotEmpty()) {
      courseDao.insertAll(
        courses.map {
          it.copy(
            isDeleted = false,
            updatedAtMillis = now,
            syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
          )
        }
      )
    }
    val semestersToRestore =
      (listOfNotNull(semesterToEnsure?.trim()?.takeIf { it.isNotEmpty() }) +
        courses.map { it.semester.trim() }.filter { it.isNotEmpty() })
        .distinct()
    semestersToRestore.forEach { preferencesRepository.addSavedSemester(it) }
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
    notifyLocalSettingsMutation()
  }

  data class CourseCalendarSyncResult(
    val addedCount: Int,
    val skippedCount: Int,
    val missingPermission: Boolean = false,
  )

  suspend fun syncSemesterCoursesToLocalCalendar(semester: String): CourseCalendarSyncResult {
    if (!calendarBridge.hasCalendarPermissions()) {
      return CourseCalendarSyncResult(addedCount = 0, skippedCount = 0, missingPermission = true)
    }
    val semesterCourses = courseDao.getAllCourses().filter { it.semester == semester }
    if (semesterCourses.isEmpty()) {
      return CourseCalendarSyncResult(addedCount = 0, skippedCount = 0)
    }
    val prefs = preferencesRepository.getSnapshot()
    val targetCalId = ensureDedicatedCalendar()?.id ?: prefs.selectedCalendarId
      ?: return CourseCalendarSyncResult(addedCount = 0, skippedCount = semesterCourses.size)
    val anchorMillis = prefs.semesterStartDateMillis ?: platformCurrentTimeMillis()
    val windowStart = anchorMillis - 7 * 86_400_000L
    val windowEnd = anchorMillis + 21 * 86_400_000L
    val existingTitlesAndStarts =
      calendarBridge
        .getEventsForCalendar(targetCalId, windowStart, windowEnd)
        .map { "${it.title.trim()}|${it.startTimeMillis}|${it.endTimeMillis}" }
        .toMutableSet()

    var added = 0
    var skipped = 0
    semesterCourses.forEach { course ->
      val (startMs, endMs) = IcsCalendarExporter.computeFirstCourseOccurrenceMillis(course, anchorMillis)
      val sig = "${course.courseName.trim()}|$startMs|$endMs"
      if (sig in existingTitlesAndStarts) {
        skipped++
      } else {
        val byDay =
          when (course.dayOfWeek) {
            1 -> "MO"
            2 -> "TU"
            3 -> "WE"
            4 -> "TH"
            5 -> "FR"
            6 -> "SA"
            7 -> "SU"
            else -> "MO"
          }
        val desc =
          buildList {
            add("學期：${course.semester}")
            if (course.instructor.isNotBlank()) add("教師：${course.instructor}")
          }.joinToString("\n")
        val insertedId =
          calendarBridge.insertEvent(
            calendarId = targetCalId,
            title = course.courseName,
            description = desc,
            location = course.classroom,
            startTimeMillis = startMs,
            endTimeMillis = endMs,
            rrule = "FREQ=WEEKLY;BYDAY=$byDay;COUNT=18",
          )
        if (insertedId != null) {
          existingTitlesAndStarts.add(sig)
          added++
        } else {
          skipped++
        }
      }
    }
    return CourseCalendarSyncResult(addedCount = added, skippedCount = skipped)
  }

  suspend fun recordPomodoroSession(
    taskId: Long?,
    taskTitleSnapshot: String?,
    mode: PomodoroMode,
    durationMinutes: Int,
    actualElapsedSeconds: Int,
    deviationSeconds: Int,
  ) {
    val now = platformCurrentTimeMillis()
    val taskSyncId = taskId?.let { taskDao.getTaskById(it)?.syncId }
    pomodoroDao.insert(
      PomodoroSessionEntity(
        taskId = taskId,
        taskSyncId = taskSyncId,
        taskTitleSnapshot = taskTitleSnapshot,
        mode = mode,
        durationMinutes = durationMinutes,
        actualElapsedSeconds = actualElapsedSeconds,
        deviationSeconds = deviationSeconds,
        completedAtMillis = now,
        dateKey = todayDateKey(),
        updatedAtMillis = now,
        isDeleted = false,
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    )
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
  }

  suspend fun insertManualFocusSession(
    taskId: Long?,
    taskTitleSnapshot: String?,
    durationMinutes: Int,
    completedAtMillis: Long,
  ) {
    val now = platformCurrentTimeMillis()
    val taskSyncId = taskId?.let { taskDao.getTaskById(it)?.syncId }
    val safeMinutes = durationMinutes.coerceIn(1, 360)
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(completedAtMillis))
    pomodoroDao.insert(
      PomodoroSessionEntity(
        taskId = taskId,
        taskSyncId = taskSyncId,
        taskTitleSnapshot = taskTitleSnapshot?.takeIf { it.isNotBlank() },
        mode = PomodoroMode.FOCUS,
        durationMinutes = safeMinutes,
        actualElapsedSeconds = safeMinutes * 60,
        deviationSeconds = 0,
        completedAtMillis = completedAtMillis,
        dateKey = dateKey,
        updatedAtMillis = now,
        isDeleted = false,
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    )
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
  }

  suspend fun deletePomodoroSession(sessionId: Long): PomodoroSessionEntity? {
    val existing = pomodoroDao.getById(sessionId) ?: return null
    pomodoroDao.softDeleteById(sessionId, platformCurrentTimeMillis())
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
    return existing
  }

  suspend fun restorePomodoroSession(session: PomodoroSessionEntity) {
    pomodoroDao.insert(
      session.copy(
        isDeleted = false,
        updatedAtMillis = platformCurrentTimeMillis(),
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    )
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalMutation()
  }

  suspend fun reassignPomodoroSessionTask(
    sessionId: Long,
    taskId: Long?,
    taskTitleSnapshot: String?,
  ) {
    val taskSyncId = taskId?.let { taskDao.getTaskById(it)?.syncId }
    pomodoroDao.updateTaskBinding(
      sessionId = sessionId,
      taskId = taskId,
      taskSyncId = taskSyncId,
      taskTitleSnapshot = taskTitleSnapshot,
      updatedAtMillis = platformCurrentTimeMillis(),
    )
    notifyLocalMutation()
  }

  suspend fun logDistraction(
    reason: DistractionReason,
    note: String = "",
    taskId: Long? = null,
    taskTitleSnapshot: String? = null,
    courseName: String = "",
    timestampMillis: Long = platformCurrentTimeMillis(),
  ): Long {
    val now = platformCurrentTimeMillis()
    val taskSyncId = taskId?.let { taskDao.getTaskById(it)?.syncId }
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))
    val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
    val hourOfDay = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
    val id =
      distractionDao.insert(
        DistractionLogEntity(
          timestampMillis = timestampMillis,
          dateKey = dateKey,
          hourOfDay = hourOfDay,
          reason = reason,
          note = note.trim(),
          taskId = taskId,
          taskSyncId = taskSyncId,
          taskTitleSnapshot = taskTitleSnapshot?.takeIf { it.isNotBlank() },
          courseName = courseName.trim(),
          updatedAtMillis = now,
          isDeleted = false,
          syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
        )
      )
    notifyLocalMutation()
    return id
  }

  suspend fun deleteDistractionLog(logId: Long) {
    distractionDao.softDeleteById(logId, platformCurrentTimeMillis())
    notifyLocalMutation()
  }

  suspend fun ensureTemplatesSeeded() {
    templateDao.ensureBuiltInTemplatesSeeded()
  }

  suspend fun saveCustomTemplate(template: TaskTemplateEntity): Long {
    templateDao.ensureBuiltInTemplatesSeeded()
    val now = platformCurrentTimeMillis()
    val id =
      templateDao.insert(
        template.copy(
          id = 0L,
          templateKey = null,
          isBuiltIn = false,
          createdAtMillis = now,
          syncId = SyncConstants.newSyncId(),
          updatedAtMillis = now,
          isDeleted = false,
          syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
        )
      )
    notifyLocalMutation()
    return id
  }

  suspend fun deleteTemplate(templateId: Long) {
    templateDao.softDeleteById(templateId, platformCurrentTimeMillis())
    notifyLocalMutation()
  }

  suspend fun exportFullBackupJson(): String {
    categoryDao.ensureDefaultCategoriesSeeded()
    templateDao.ensureBuiltInTemplatesSeeded()
    val data =
      StudyBackupData(
        exportedAtMillis = platformCurrentTimeMillis(),
        categories = categoryDao.getAll(),
        tasks = taskDao.getActiveTasksOnce(),
        courses = courseDao.getAllCourses(),
        pomodoroSessions = pomodoroDao.getAllSessions(),
        preferences = preferencesRepository.getSnapshot(),
        distractionLogs = distractionDao.getAll(),
        taskTemplates = templateDao.getAll(),
      )
    return StudyBackupCodec.encode(data)
  }

  suspend fun importFullBackup(preview: StudyBackupPreview, overwrite: Boolean): BackupRestoreResult {
    val data = preview.data
    val importedCategories =
      data.categories.ifEmpty { TaskCategoryEntity.defaults() }
    val validCategoryKeys = importedCategories.map { it.categoryKey }.toSet()

    if (overwrite) {
      val sanitizedTasks =
        TaskConflictDetector.deduplicateKeepBest(
          data.tasks.map { task ->
            if (task.categoryKey in validCategoryKeys) task
            else task.copy(categoryKey = TaskCategory.KEY_OTHER)
          }
        )
      val needsFallbackOther =
        sanitizedTasks.any { it.categoryKey == TaskCategory.KEY_OTHER } &&
          importedCategories.none { it.categoryKey == TaskCategory.KEY_OTHER }
      val finalCategories =
        if (needsFallbackOther) importedCategories + TaskCategoryEntity.fallbackOther()
        else importedCategories

      val oldActiveTasks = taskDao.getActiveTasksOnce()
      oldActiveTasks.forEach { platformHooks.cancelTaskReminder(it.id) }

      database.runStudyTransaction {
        categoryDao.replaceAll(finalCategories)
        taskDao.replaceAll(sanitizedTasks)
        courseDao.replaceAll(data.courses)
        pomodoroDao.replaceAll(data.pomodoroSessions)
        distractionDao.replaceAll(data.distractionLogs)
        templateDao.replaceAll(data.taskTemplates)
      }

      val prefs = data.preferences
      preferencesRepository.applyBackupPreferences(
        pomodoroFocusMinutes = prefs.pomodoroFocusMinutes,
        pomodoroShortBreakMinutes = prefs.pomodoroShortBreakMinutes,
        pomodoroLongBreakMinutes = prefs.pomodoroLongBreakMinutes,
        dailyFocusGoalMinutes = prefs.dailyFocusGoalMinutes,
        weeklyFocusGoalMinutes = prefs.weeklyFocusGoalMinutes,
        defaultReminderMinutesBefore = prefs.defaultReminderMinutesBefore,
        savedSemesters = prefs.savedSemesters,
        themeMode = prefs.themeMode,
        themePalette = prefs.themePalette,
        dynamicColorEnabled = prefs.dynamicColorEnabled,
        screenOrientationMode = prefs.screenOrientationMode,
        conflictStrategy = prefs.conflictStrategy,
        pomodoroWhiteNoiseVolume = prefs.pomodoroWhiteNoiseVolume,
        semesterStartDateMillis = prefs.semesterStartDateMillis,
      )

      platformHooks.rescheduleAllTaskReminders(taskDao.getActiveTasksOnce())
      platformHooks.requestTasksWidgetUpdate()
      platformHooks.requestTimetableWidgetUpdate()
      notifyLocalMutation()
      notifyLocalSettingsMutation()
      return BackupRestoreResult(
        categoryCount = finalCategories.size,
        taskCount = sanitizedTasks.size,
        courseCount = data.courses.size,
        sessionCount = data.pomodoroSessions.size,
        overwrite = true,
      )
    } else {
      categoryDao.ensureDefaultCategoriesSeeded()
      var addedCategories = 0
      var addedTasks = 0
      var addedCourses = 0
      var addedSessions = 0

      database.runStudyTransaction {
        val existingCatKeys = categoryDao.getAll().map { it.categoryKey }.toMutableSet()
        importedCategories.forEach { cat ->
          if (cat.categoryKey !in existingCatKeys) {
            categoryDao.insertIgnore(cat.copy(id = 0L))
            existingCatKeys.add(cat.categoryKey)
            addedCategories++
          }
        }

        val existingTasks = taskDao.getActiveTasksOnce()
        val existingTaskKeys =
          existingTasks.map { Triple(it.title.trim(), it.startTimeMillis, it.dueTimeMillis) }.toMutableSet()
        val existingExactSigs =
          existingTasks.map(TaskConflictDetector::contentSignature).toMutableSet()
        val oldToNewTaskId = mutableMapOf<Long, Long>()

        data.tasks.forEach { task ->
          val sig = Triple(task.title.trim(), task.startTimeMillis, task.dueTimeMillis)
          val safeCatKey =
            if (task.categoryKey in existingCatKeys) task.categoryKey
            else {
              if (TaskCategory.KEY_OTHER !in existingCatKeys) {
                categoryDao.insertIgnore(TaskCategoryEntity.fallbackOther())
                existingCatKeys.add(TaskCategory.KEY_OTHER)
              }
              TaskCategory.KEY_OTHER
            }
          val normalizedCandidate = task.copy(id = 0L, categoryKey = safeCatKey, isDeleted = false)
          val exactSig = TaskConflictDetector.contentSignature(normalizedCandidate)
          if (exactSig !in existingExactSigs && sig !in existingTaskKeys) {
            val insertedId = taskDao.insert(normalizedCandidate)
            if (task.id > 0L) oldToNewTaskId[task.id] = insertedId
            existingTaskKeys.add(sig)
            existingExactSigs.add(exactSig)
            addedTasks++
          } else {
            val match = existingTasks.firstOrNull {
              TaskConflictDetector.contentSignature(it) == exactSig ||
                Triple(it.title.trim(), it.startTimeMillis, it.dueTimeMillis) == sig
            }
            if (task.id > 0L && match != null) {
              oldToNewTaskId[task.id] = match.id
            }
          }
        }

        val existingCourses = courseDao.getAllCourses()
        val existingCourseSigs =
          existingCourses.map {
            listOf(it.semester, it.courseName.trim(), it.dayOfWeek, it.startMinuteOfDay, it.endMinuteOfDay)
          }.toMutableSet()
        val newCourses =
          data.courses.filter { c ->
            val sig = listOf(c.semester, c.courseName.trim(), c.dayOfWeek, c.startMinuteOfDay, c.endMinuteOfDay)
            if (sig in existingCourseSigs) false
            else {
              existingCourseSigs.add(sig)
              true
            }
          }.map { it.copy(id = 0L) }
        if (newCourses.isNotEmpty()) {
          courseDao.insertAll(newCourses)
          addedCourses = newCourses.size
        }

        val existingSessions = pomodoroDao.getAllSessions()
        val existingSessionSigs =
          existingSessions.map { Triple(it.mode, it.completedAtMillis, it.durationMinutes) }.toMutableSet()
        val newSessions =
          data.pomodoroSessions.filter { s ->
            val sig = Triple(s.mode, s.completedAtMillis, s.durationMinutes)
            if (sig in existingSessionSigs) false
            else {
              existingSessionSigs.add(sig)
              true
            }
          }.map { s ->
            val mappedTaskId = s.taskId?.let { oldToNewTaskId[it] }
            s.copy(id = 0L, taskId = mappedTaskId)
          }
        if (newSessions.isNotEmpty()) {
          pomodoroDao.insertAll(newSessions)
          addedSessions = newSessions.size
        }

        if (data.distractionLogs.isNotEmpty()) {
          val existingLogs = distractionDao.getAll().map { it.timestampMillis to it.reason }.toSet()
          val newLogs =
            data.distractionLogs
              .filter { (it.timestampMillis to it.reason) !in existingLogs }
              .map { it.copy(id = 0L, taskId = it.taskId?.let { oldId -> oldToNewTaskId[oldId] }) }
          if (newLogs.isNotEmpty()) {
            distractionDao.insertAll(newLogs)
          }
        }

        if (data.taskTemplates.isNotEmpty()) {
          templateDao.ensureBuiltInTemplatesSeeded()
          val existingNames = templateDao.getAll().map { it.name.trim() }.toSet()
          val newTemplates =
            data.taskTemplates
              .filter { !it.isBuiltIn && it.name.trim() !in existingNames }
              .map { it.copy(id = 0L, templateKey = null, isBuiltIn = false) }
          if (newTemplates.isNotEmpty()) {
            templateDao.insertAll(newTemplates)
          }
        }
      }

      val mergedSemesters =
        (preferencesRepository.getSnapshot().savedSemesters + data.preferences.savedSemesters).toSet()
      preferencesRepository.setSavedSemesters(mergedSemesters)
      platformHooks.rescheduleAllTaskReminders(taskDao.getActiveTasksOnce())
      platformHooks.requestTasksWidgetUpdate()
      notifyLocalMutation()
      notifyLocalSettingsMutation()

      return BackupRestoreResult(
        categoryCount = addedCategories,
        taskCount = addedTasks,
        courseCount = addedCourses,
        sessionCount = addedSessions,
        overwrite = false,
      )
    }
  }

  fun hasCalendarPermissions(): Boolean = calendarBridge.hasCalendarPermissions()

  fun hasReadCalendarPermission(): Boolean = calendarBridge.hasReadCalendarPermission()

  suspend fun loadAllCalendars(): List<DeviceCalendarInfo> =
    calendarBridge.getAllCalendars()

  suspend fun loadWritableCalendars(): List<DeviceCalendarInfo> =
    calendarBridge.getWritableCalendars()

  suspend fun loadCalendarInstances(
    visibleCalendarIds: Set<Long>,
    calendarsById: Map<Long, DeviceCalendarInfo>,
    windowStartMillis: Long,
    windowEndMillis: Long,
  ): List<LocalCalendarEvent> =
    calendarBridge.getCalendarInstances(
      visibleCalendarIds = visibleCalendarIds,
      calendarsById = calendarsById,
      windowStartMillis = windowStartMillis,
      windowEndMillis = windowEndMillis,
    )

  suspend fun selectCalendar(calendar: DeviceCalendarInfo) {
    preferencesRepository.setSelectedCalendar(calendar.id, calendar.displayName)
  }

  suspend fun setCalendarVisible(calendarId: Long, visible: Boolean) {
    preferencesRepository.setCalendarVisible(calendarId, visible)
  }

  suspend fun showAllCalendars() {
    preferencesRepository.showAllCalendars()
  }

  suspend fun setUseDedicatedCalendarForNewTasks(enabled: Boolean) {
    preferencesRepository.setUseDedicatedCalendarForNewTasks(enabled)
  }

  suspend fun getPreferencesSnapshot(): SyncPreferencesState =
    preferencesRepository.getSnapshot()

  suspend fun setConflictStrategy(strategy: ConflictStrategy) {
    preferencesRepository.setConflictStrategy(strategy)
    notifyLocalSettingsMutation()
  }

  suspend fun setAutoSync(enabled: Boolean, intervalHours: Int) {
    preferencesRepository.setAutoSync(enabled, intervalHours)
    if (enabled) {
      calendarBridge.schedulePeriodicSync(intervalHours)
    } else {
      calendarBridge.cancelPeriodicSync()
    }
  }

  suspend fun setPomodoroFocusMinutes(minutes: Int) {
    preferencesRepository.setPomodoroFocusMinutes(minutes)
    notifyLocalSettingsMutation()
  }

  suspend fun setPomodoroDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    preferencesRepository.setPomodoroDurations(focusMinutes, shortBreakMinutes, longBreakMinutes)
    notifyLocalSettingsMutation()
  }

  suspend fun setFocusGoals(dailyMinutes: Int, weeklyMinutes: Int) {
    preferencesRepository.setFocusGoals(dailyMinutes, weeklyMinutes)
    platformHooks.requestTasksWidgetUpdate()
    notifyLocalSettingsMutation()
  }

  suspend fun setDefaultReminderMinutesBefore(minutesBefore: Int?) {
    preferencesRepository.setDefaultReminderMinutesBefore(minutesBefore)
    notifyLocalSettingsMutation()
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    preferencesRepository.setThemeMode(mode)
    notifyLocalSettingsMutation()
  }

  suspend fun setThemePalette(palette: AppThemePalette) {
    preferencesRepository.setThemePalette(palette)
    notifyLocalSettingsMutation()
  }

  suspend fun setDynamicColorEnabled(enabled: Boolean) {
    preferencesRepository.setDynamicColorEnabled(enabled)
    notifyLocalSettingsMutation()
  }

  suspend fun setScreenOrientationMode(mode: ScreenOrientationMode) {
    preferencesRepository.setScreenOrientationMode(mode)
  }

  suspend fun setPomodoroCycleSettings(autoCycle: Boolean, sessionsBeforeLongBreak: Int) {
    preferencesRepository.setPomodoroCycleSettings(autoCycle, sessionsBeforeLongBreak)
    notifyLocalSettingsMutation()
  }

  suspend fun setPomodoroWhiteNoiseMode(modeName: String) {
    preferencesRepository.setPomodoroWhiteNoiseMode(modeName)
    notifyLocalSettingsMutation()
  }

  suspend fun setPomodoroWhiteNoiseVolume(volume: Float) {
    preferencesRepository.setPomodoroWhiteNoiseVolume(volume)
    notifyLocalSettingsMutation()
  }

  suspend fun setSemesterStartDateMillis(startDateMillis: Long?) {
    preferencesRepository.setSemesterStartDateMillis(startDateMillis)
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalSettingsMutation()
  }

  suspend fun setPomodoroDndReminderEnabled(enabled: Boolean) {
    preferencesRepository.setPomodoroDndReminderEnabled(enabled)
    notifyLocalSettingsMutation()
  }

  suspend fun setHasCompletedOnboarding(completed: Boolean) {
    preferencesRepository.setHasCompletedOnboarding(completed)
    notifyLocalSettingsMutation()
  }

  suspend fun setPomodoroKeepScreenOn(enabled: Boolean) {
    preferencesRepository.setPomodoroKeepScreenOn(enabled)
    notifyLocalSettingsMutation()
  }

  suspend fun setPomodoroStrictFocusEnabled(enabled: Boolean) {
    preferencesRepository.setPomodoroStrictFocusEnabled(enabled)
    notifyLocalSettingsMutation()
  }

  suspend fun setDesktopAlwaysOnTop(enabled: Boolean) {
    preferencesRepository.setDesktopAlwaysOnTop(enabled)
  }

  suspend fun setDesktopCloseToTray(enabled: Boolean) {
    preferencesRepository.setDesktopCloseToTray(enabled)
  }

  suspend fun adjustCourseAbsence(courseId: Long, delta: Int): CourseScheduleEntity? {
    val existing = courseDao.getAllCourses().firstOrNull { it.id == courseId } ?: return null
    val nextCount = (existing.absenceCount + delta).coerceIn(0, 99)
    val updated =
      existing.copy(
        absenceCount = nextCount,
        updatedAtMillis = platformCurrentTimeMillis(),
        syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
      )
    courseDao.insert(updated)
    platformHooks.requestTimetableWidgetUpdate()
    notifyLocalMutation()
    return updated
  }

  suspend fun setAutoBackupConfig(enabled: Boolean, intervalHours: Int, folderUri: String) {
    preferencesRepository.setAutoBackupConfig(enabled, intervalHours, folderUri)
    platformHooks.scheduleOrCancelAutoBackup(enabled && folderUri.isNotBlank(), intervalHours)
  }

  suspend fun updateLastAutoBackupInfo(timestampMillis: Long, summary: String) {
    preferencesRepository.updateLastAutoBackupInfo(timestampMillis, summary)
  }

  suspend fun syncWithLocalCalendar(): SyncResult = calendarBridge.syncNow()

  companion object {
    fun todayDateKey(): String {
      val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      return sdf.format(Date())
    }
  }
}
