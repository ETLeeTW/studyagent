package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.calendar.CalendarProviderDataSource
import com.example.data.calendar.CalendarSyncManager
import com.example.data.calendar.CalendarSyncWorker
import com.example.data.local.CourseScheduleDao
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogDao
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionDao
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.StudyTaskDao
import com.example.data.local.StudyTaskEntity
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
import com.example.data.reminder.TaskReminderScheduler
import com.example.domain.BackupRestoreResult
import com.example.domain.IcsCalendarExporter
import com.example.domain.RecurringTaskHelper
import com.example.domain.StudyBackupCodec
import com.example.domain.StudyBackupData
import com.example.domain.StudyBackupPreview
import com.example.domain.TaskConflictDetector
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import com.example.data.backup.AutoBackupScheduler
import com.example.widget.StudyPlannerWidgetUpdater
import com.example.widget.TimetableWidgetUpdater

class StudyRepository(
  private val appContext: Context,
  private val database: StudyDatabase,
  private val taskDao: StudyTaskDao,
  private val categoryDao: TaskCategoryDao,
  private val courseDao: CourseScheduleDao,
  private val pomodoroDao: PomodoroSessionDao,
  private val distractionDao: DistractionLogDao = database.distractionLogDao(),
  private val templateDao: TaskTemplateDao = database.taskTemplateDao(),
  private val preferencesRepository: SyncPreferencesRepository,
  private val calendarDataSource: CalendarProviderDataSource,
  private val syncManager: CalendarSyncManager,
) {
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
    val cleanName = name.trim()
    val nextSort = categoryDao.getMaxSortOrder() + 1
    val key = "CUSTOM_${UUID.randomUUID().toString().replace("-", "").take(10).uppercase()}"
    val entity =
      TaskCategoryEntity(
        categoryKey = key,
        name = cleanName,
        colorHex = colorHex,
        sortOrder = nextSort,
        isSystemFallback = false,
      )
    val id = categoryDao.insertIgnore(entity)
    return entity.copy(id = id)
  }

  suspend fun updateCategory(categoryKey: String, name: String, colorHex: Long) {
    categoryDao.ensureDefaultCategoriesSeeded()
    val existing = categoryDao.getByKey(categoryKey) ?: return
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return
    categoryDao.update(existing.copy(name = cleanName, colorHex = colorHex))
  }

  suspend fun deleteCategory(categoryKey: String): Boolean {
    categoryDao.ensureDefaultCategoriesSeeded()
    return categoryDao.deleteCategoryWithReassignment(categoryKey, System.currentTimeMillis())
  }

  suspend fun saveTask(task: StudyTaskEntity): Long {
    val now = System.currentTimeMillis()
    var updatedTask = task.copy(updatedAtMillis = now, isDeleted = false)
    val categoriesByKey = getAllCategories().associateBy { it.categoryKey }

    if (updatedTask.syncEnabled && calendarDataSource.hasCalendarPermissions()) {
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
            calendarDataSource.insertEvent(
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
            calendarDataSource.updateEvent(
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
    TaskReminderScheduler.scheduleOrCancel(appContext, updatedTask.copy(id = savedId))
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
    return savedId
  }

  suspend fun ensureDedicatedCalendar(): DeviceCalendarInfo? {
    val dedicated = calendarDataSource.ensureDedicatedAppCalendar() ?: return null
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

  /**
   * Marks [taskId] completed/unfinished and, if completing a recurring task, spawns the next
   * occurrence if an identical active task doesn't already exist. Returns the spawned task or null.
   */
  suspend fun toggleTaskCompletedAndSpawnNext(taskId: Long, completed: Boolean): StudyTaskEntity? {
    val now = System.currentTimeMillis()
    taskDao.markCompleted(taskId, completed, now)
    val updated = taskDao.getTaskById(taskId)
    if (updated != null) {
      TaskReminderScheduler.scheduleOrCancel(appContext, updated)
    } else if (completed) {
      TaskReminderScheduler.cancel(appContext, taskId)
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
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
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
    val now = System.currentTimeMillis()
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
    TaskReminderScheduler.cancel(appContext, taskId)
    val task = taskDao.getTaskById(taskId) ?: return
    if (task.calendarEventId != null) {
      taskDao.softDelete(taskId, System.currentTimeMillis())
    } else {
      taskDao.hardDelete(taskId)
    }
    if (notifyWidget) {
      StudyPlannerWidgetUpdater.requestUpdate(appContext)
    }
  }

  suspend fun getActiveTasksOnce(): List<StudyTaskEntity> = taskDao.getActiveTasksOnce()

  /**
   * Finds all active tasks whose user-facing fields are completely identical, keeps a single best
   * row per group (preferring calendar-linked, then oldest id), and deletes the rest.
   */
  suspend fun removeExactDuplicateTasks(): Int {
    val active = taskDao.getActiveTasksOnce()
    val duplicatesToRemove = TaskConflictDetector.findExactDuplicatesToRemove(active)
    duplicatesToRemove.forEach { dup ->
      deleteTaskInternal(dup.id, notifyWidget = false)
    }
    if (duplicatesToRemove.isNotEmpty()) {
      StudyPlannerWidgetUpdater.requestUpdate(appContext)
    }
    return duplicatesToRemove.size
  }

  suspend fun deduplicateDedicatedCalendarEvents(): Int {
    if (!calendarDataSource.hasCalendarPermissions()) return 0
    val linkedEventIds =
      taskDao.getActiveTasksOnce().mapNotNull { it.calendarEventId }.toSet()
    return calendarDataSource.deduplicateDedicatedCalendarEvents(linkedEventIds).size
  }

  /**
   * Attempts to delete exact duplicate events inside the dedicated local calendar, selected
   * calendar, and all visible device calendars (including ones flagged read-only by the provider).
   * OS-refused deletions are safely caught and returned in [CalendarProviderDataSource.CalendarDedupResult.blockedCount].
   */
  suspend fun deduplicateSyncedCalendarEventsDetailed(): CalendarProviderDataSource.CalendarDedupResult {
    if (!calendarDataSource.hasCalendarPermissions()) {
      return CalendarProviderDataSource.CalendarDedupResult(emptyList(), 0)
    }
    val prefs = preferencesRepository.getSnapshot()
    val linkedEventIds =
      taskDao.getActiveTasksOnce().mapNotNull { it.calendarEventId }.toSet()
    val allCalendars = calendarDataSource.getAllCalendars()
    val targetIds =
      buildSet {
        prefs.dedicatedCalendarId?.let(::add)
        prefs.selectedCalendarId?.let(::add)
        allCalendars
          .filter { it.isDedicatedAppCalendar || it.id.toString() !in prefs.hiddenCalendarIds }
          .forEach { add(it.id) }
      }
    return calendarDataSource.deduplicateCalendarEventsDetailed(targetIds, linkedEventIds)
  }

  suspend fun deduplicateSyncedCalendarEvents(): Int =
    deduplicateSyncedCalendarEventsDetailed().deletedIds.size

  suspend fun restoreTask(task: StudyTaskEntity) {
    val restored = task.copy(isDeleted = false, updatedAtMillis = System.currentTimeMillis())
    val savedId = taskDao.insert(restored)
    TaskReminderScheduler.scheduleOrCancel(appContext, restored.copy(id = savedId))
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun restoreTasks(tasks: List<StudyTaskEntity>) {
    if (tasks.isEmpty()) return
    val now = System.currentTimeMillis()
    tasks.forEach { task ->
      val restored = task.copy(isDeleted = false, updatedAtMillis = now)
      val savedId = taskDao.insert(restored)
      TaskReminderScheduler.scheduleOrCancel(appContext, restored.copy(id = savedId))
    }
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  data class BatchUpdateResult(
    val updatedCount: Int,
    val removedDuplicatesCount: Int,
  )

  /**
   * Batch-updates selected active tasks. Passing null for a field leaves it unchanged.
   * Only updates [courseName] when [updateCourseName] is true (so callers can distinguish
   * "leave unchanged" from "clear course name"), and only updates [reminderMinutesBefore]
   * when [updateReminder] is true.
   */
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
    val now = System.currentTimeMillis()
    val cleanCourse = courseName.trim()
    val targets = taskDao.getActiveTasksOnce().filter { it.id in taskIds }
    val hasCalendarAccess = calendarDataSource.hasCalendarPermissions()
    val categoriesByKey =
      if (hasCalendarAccess) getAllCategories().associateBy { it.categoryKey } else emptyMap()
    val hasFixedTimes = fixedStartTimeMillis != null && fixedDueTimeMillis != null
    val safeFixedStart =
      if (hasFixedTimes) minOf(fixedStartTimeMillis!!, fixedDueTimeMillis!!) else null
    val safeFixedDue =
      if (hasFixedTimes) maxOf(fixedStartTimeMillis!!, fixedDueTimeMillis!!) else null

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
        )
      val existingEventId = updated.calendarEventId
      if (updated.syncEnabled && existingEventId != null && hasCalendarAccess) {
        val updatedOk =
          calendarDataSource.updateEvent(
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
      TaskReminderScheduler.scheduleOrCancel(appContext, updated)
    }
    val removedDups = removeExactDuplicateTasks()
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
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
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
    return deleted
  }

  suspend fun getAllCourses(): List<CourseScheduleEntity> = courseDao.getAllCourses()

  suspend fun importCourses(courses: List<CourseScheduleEntity>, overwrite: Boolean) {
    if (overwrite) {
      courseDao.replaceAll(courses)
    } else {
      courseDao.insertAll(courses)
    }
    courses.map { it.semester.trim() }.filter { it.isNotEmpty() }.distinct().forEach {
      preferencesRepository.addSavedSemester(it)
    }
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun addCourse(course: CourseScheduleEntity) {
    courseDao.insert(course)
    preferencesRepository.addSavedSemester(course.semester)
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun updateCourse(course: CourseScheduleEntity) {
    courseDao.insert(course)
    preferencesRepository.addSavedSemester(course.semester)
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun deleteCourse(courseId: Long) {
    courseDao.deleteById(courseId)
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun clearCourses() {
    courseDao.deleteAll()
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun addSavedSemester(semester: String) {
    preferencesRepository.addSavedSemester(semester)
  }

  suspend fun deleteEntireSemester(semester: String): Int {
    val clean = semester.trim()
    if (clean.isEmpty()) return 0
    val deletedCount = courseDao.deleteBySemester(clean)
    preferencesRepository.removeSavedSemester(clean)
    TimetableWidgetUpdater.requestUpdate(appContext)
    return deletedCount
  }

  suspend fun restoreCourses(
    courses: List<CourseScheduleEntity>,
    semesterToEnsure: String? = null,
  ) {
    if (courses.isNotEmpty()) {
      courseDao.insertAll(courses)
    }
    val semestersToRestore =
      (listOfNotNull(semesterToEnsure?.trim()?.takeIf { it.isNotEmpty() }) +
        courses.map { it.semester.trim() }.filter { it.isNotEmpty() })
        .distinct()
    semestersToRestore.forEach { preferencesRepository.addSavedSemester(it) }
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  data class CourseCalendarSyncResult(
    val addedCount: Int,
    val skippedCount: Int,
    val missingPermission: Boolean = false,
  )

  suspend fun syncSemesterCoursesToLocalCalendar(semester: String): CourseCalendarSyncResult {
    if (!calendarDataSource.hasCalendarPermissions()) {
      return CourseCalendarSyncResult(addedCount = 0, skippedCount = 0, missingPermission = true)
    }
    val semesterCourses = courseDao.getAllCourses().filter { it.semester == semester }
    if (semesterCourses.isEmpty()) {
      return CourseCalendarSyncResult(addedCount = 0, skippedCount = 0)
    }
    val prefs = preferencesRepository.getSnapshot()
    val targetCalId = ensureDedicatedCalendar()?.id ?: prefs.selectedCalendarId
      ?: return CourseCalendarSyncResult(addedCount = 0, skippedCount = semesterCourses.size)
    val anchorMillis = prefs.semesterStartDateMillis ?: System.currentTimeMillis()
    val windowStart = anchorMillis - 7 * 86_400_000L
    val windowEnd = anchorMillis + 21 * 86_400_000L
    val existingTitlesAndStarts =
      calendarDataSource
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
          calendarDataSource.insertEvent(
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
    pomodoroDao.insert(
      PomodoroSessionEntity(
        taskId = taskId,
        taskTitleSnapshot = taskTitleSnapshot,
        mode = mode,
        durationMinutes = durationMinutes,
        actualElapsedSeconds = actualElapsedSeconds,
        deviationSeconds = deviationSeconds,
        completedAtMillis = System.currentTimeMillis(),
        dateKey = todayDateKey(),
      )
    )
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun insertManualFocusSession(
    taskId: Long?,
    taskTitleSnapshot: String?,
    durationMinutes: Int,
    completedAtMillis: Long,
  ) {
    val safeMinutes = durationMinutes.coerceIn(1, 360)
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(completedAtMillis))
    pomodoroDao.insert(
      PomodoroSessionEntity(
        taskId = taskId,
        taskTitleSnapshot = taskTitleSnapshot?.takeIf { it.isNotBlank() },
        mode = PomodoroMode.FOCUS,
        durationMinutes = safeMinutes,
        actualElapsedSeconds = safeMinutes * 60,
        deviationSeconds = 0,
        completedAtMillis = completedAtMillis,
        dateKey = dateKey,
      )
    )
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun deletePomodoroSession(sessionId: Long): PomodoroSessionEntity? {
    val existing = pomodoroDao.getById(sessionId) ?: return null
    pomodoroDao.deleteById(sessionId)
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
    return existing
  }

  suspend fun restorePomodoroSession(session: PomodoroSessionEntity) {
    pomodoroDao.insert(session)
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun reassignPomodoroSessionTask(
    sessionId: Long,
    taskId: Long?,
    taskTitleSnapshot: String?,
  ) {
    pomodoroDao.updateTaskBinding(
      sessionId = sessionId,
      taskId = taskId,
      taskTitleSnapshot = taskTitleSnapshot,
    )
  }

  suspend fun logDistraction(
    reason: DistractionReason,
    note: String = "",
    taskId: Long? = null,
    taskTitleSnapshot: String? = null,
    courseName: String = "",
    timestampMillis: Long = System.currentTimeMillis(),
  ): Long {
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMillis))
    val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
    val hourOfDay = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
    return distractionDao.insert(
      DistractionLogEntity(
        timestampMillis = timestampMillis,
        dateKey = dateKey,
        hourOfDay = hourOfDay,
        reason = reason,
        note = note.trim(),
        taskId = taskId,
        taskTitleSnapshot = taskTitleSnapshot?.takeIf { it.isNotBlank() },
        courseName = courseName.trim(),
      )
    )
  }

  suspend fun deleteDistractionLog(logId: Long) {
    distractionDao.deleteById(logId)
  }

  suspend fun ensureTemplatesSeeded() {
    templateDao.ensureBuiltInTemplatesSeeded()
  }

  suspend fun saveCustomTemplate(template: TaskTemplateEntity): Long {
    templateDao.ensureBuiltInTemplatesSeeded()
    return templateDao.insert(
      template.copy(
        id = 0L,
        templateKey = null,
        isBuiltIn = false,
        createdAtMillis = System.currentTimeMillis(),
      )
    )
  }

  suspend fun deleteTemplate(templateId: Long) {
    templateDao.deleteById(templateId)
  }

  suspend fun exportFullBackupJson(): String {
    categoryDao.ensureDefaultCategoriesSeeded()
    templateDao.ensureBuiltInTemplatesSeeded()
    val data =
      StudyBackupData(
        exportedAtMillis = System.currentTimeMillis(),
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
      oldActiveTasks.forEach { TaskReminderScheduler.cancel(appContext, it.id) }

      database.withTransaction {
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

      TaskReminderScheduler.rescheduleAll(appContext, taskDao.getActiveTasksOnce())
      StudyPlannerWidgetUpdater.requestUpdate(appContext)
      TimetableWidgetUpdater.requestUpdate(appContext)
      TimetableWidgetUpdater.requestUpdate(appContext)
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

      database.withTransaction {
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
      TaskReminderScheduler.rescheduleAll(appContext, taskDao.getActiveTasksOnce())
      StudyPlannerWidgetUpdater.requestUpdate(appContext)

      return BackupRestoreResult(
        categoryCount = addedCategories,
        taskCount = addedTasks,
        courseCount = addedCourses,
        sessionCount = addedSessions,
        overwrite = false,
      )
    }
  }

  fun hasCalendarPermissions(): Boolean = calendarDataSource.hasCalendarPermissions()

  fun hasReadCalendarPermission(): Boolean = calendarDataSource.hasReadCalendarPermission()

  suspend fun loadAllCalendars(): List<DeviceCalendarInfo> =
    calendarDataSource.getAllCalendars()

  suspend fun loadWritableCalendars(): List<DeviceCalendarInfo> =
    calendarDataSource.getWritableCalendars()

  suspend fun loadCalendarInstances(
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
  }

  suspend fun setAutoSync(enabled: Boolean, intervalHours: Int) {
    preferencesRepository.setAutoSync(enabled, intervalHours)
    if (enabled) {
      CalendarSyncWorker.schedulePeriodicSync(appContext, intervalHours)
    } else {
      CalendarSyncWorker.cancelPeriodicSync(appContext)
    }
  }

  suspend fun setPomodoroFocusMinutes(minutes: Int) {
    preferencesRepository.setPomodoroFocusMinutes(minutes)
  }

  suspend fun setPomodoroDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    preferencesRepository.setPomodoroDurations(focusMinutes, shortBreakMinutes, longBreakMinutes)
  }

  suspend fun setFocusGoals(dailyMinutes: Int, weeklyMinutes: Int) {
    preferencesRepository.setFocusGoals(dailyMinutes, weeklyMinutes)
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun setDefaultReminderMinutesBefore(minutesBefore: Int?) {
    preferencesRepository.setDefaultReminderMinutesBefore(minutesBefore)
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    preferencesRepository.setThemeMode(mode)
  }

  suspend fun setThemePalette(palette: AppThemePalette) {
    preferencesRepository.setThemePalette(palette)
  }

  suspend fun setDynamicColorEnabled(enabled: Boolean) {
    preferencesRepository.setDynamicColorEnabled(enabled)
  }

  suspend fun setScreenOrientationMode(mode: ScreenOrientationMode) {
    preferencesRepository.setScreenOrientationMode(mode)
  }

  suspend fun setPomodoroCycleSettings(autoCycle: Boolean, sessionsBeforeLongBreak: Int) {
    preferencesRepository.setPomodoroCycleSettings(autoCycle, sessionsBeforeLongBreak)
  }

  suspend fun setPomodoroWhiteNoiseMode(modeName: String) {
    preferencesRepository.setPomodoroWhiteNoiseMode(modeName)
  }

  suspend fun setPomodoroWhiteNoiseVolume(volume: Float) {
    preferencesRepository.setPomodoroWhiteNoiseVolume(volume)
  }

  suspend fun setSemesterStartDateMillis(startDateMillis: Long?) {
    preferencesRepository.setSemesterStartDateMillis(startDateMillis)
    TimetableWidgetUpdater.requestUpdate(appContext)
  }

  suspend fun setPomodoroDndReminderEnabled(enabled: Boolean) {
    preferencesRepository.setPomodoroDndReminderEnabled(enabled)
  }

  suspend fun setHasCompletedOnboarding(completed: Boolean) {
    preferencesRepository.setHasCompletedOnboarding(completed)
  }

  suspend fun setPomodoroKeepScreenOn(enabled: Boolean) {
    preferencesRepository.setPomodoroKeepScreenOn(enabled)
  }

  suspend fun setPomodoroStrictFocusEnabled(enabled: Boolean) {
    preferencesRepository.setPomodoroStrictFocusEnabled(enabled)
  }

  suspend fun adjustCourseAbsence(courseId: Long, delta: Int): CourseScheduleEntity? {
    val existing = courseDao.getAllCourses().firstOrNull { it.id == courseId } ?: return null
    val nextCount = (existing.absenceCount + delta).coerceIn(0, 99)
    val updated = existing.copy(absenceCount = nextCount)
    courseDao.insert(updated)
    TimetableWidgetUpdater.requestUpdate(appContext)
    return updated
  }

  suspend fun setAutoBackupConfig(enabled: Boolean, intervalHours: Int, folderUri: String) {
    preferencesRepository.setAutoBackupConfig(enabled, intervalHours, folderUri)
    AutoBackupScheduler.scheduleOrCancel(appContext, enabled && folderUri.isNotBlank(), intervalHours)
  }

  suspend fun updateLastAutoBackupInfo(timestampMillis: Long, summary: String) {
    preferencesRepository.updateLastAutoBackupInfo(timestampMillis, summary)
  }

  suspend fun syncWithLocalCalendar(): SyncResult = syncManager.syncNow()

  companion object {
    fun todayDateKey(): String {
      val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      return sdf.format(Date())
    }
  }
}
