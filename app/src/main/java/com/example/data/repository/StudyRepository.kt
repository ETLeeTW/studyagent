package com.example.data.repository

import android.content.Context
import com.example.data.calendar.CalendarProviderDataSource
import com.example.data.calendar.CalendarSyncManager
import com.example.data.calendar.CalendarSyncWorker
import com.example.data.local.CourseScheduleDao
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionDao
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskDao
import com.example.data.local.StudyTaskEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.PomodoroMode
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.SyncResult
import com.example.data.preferences.SyncPreferencesRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow

class StudyRepository(
  private val appContext: Context,
  private val taskDao: StudyTaskDao,
  private val courseDao: CourseScheduleDao,
  private val pomodoroDao: PomodoroSessionDao,
  private val preferencesRepository: SyncPreferencesRepository,
  private val calendarDataSource: CalendarProviderDataSource,
  private val syncManager: CalendarSyncManager,
) {
  val activeTasks: Flow<List<StudyTaskEntity>> = taskDao.observeActiveTasks()
  val unfinishedTasks: Flow<List<StudyTaskEntity>> = taskDao.observeUnfinishedTasks()
  val allCourses: Flow<List<CourseScheduleEntity>> = courseDao.observeAllCourses()
  val allSemesters: Flow<List<String>> = courseDao.observeAllSemesters()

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

  suspend fun saveTask(task: StudyTaskEntity): Long {
    val now = System.currentTimeMillis()
    var updatedTask = task.copy(updatedAtMillis = now, isDeleted = false)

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
              title = updatedTask.calendarTitle(),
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
                lastSyncedHash = updatedTask.calendarContentHash(),
              )
          }
        }
      } else {
        val existingEventId = updatedTask.calendarEventId
        if (existingEventId != null) {
          val updatedOk =
            calendarDataSource.updateEvent(
              eventId = existingEventId,
              title = updatedTask.calendarTitle(),
              description = updatedTask.notes,
              location = updatedTask.courseName,
              startTimeMillis = updatedTask.startTimeMillis,
              endTimeMillis = updatedTask.dueTimeMillis,
            )
          if (updatedOk) {
            updatedTask =
              updatedTask.copy(
                lastSyncedAtMillis = now,
                lastSyncedHash = updatedTask.calendarContentHash(),
              )
          }
        }
      }
    }

    return if (updatedTask.id == 0L) {
      taskDao.insert(updatedTask)
    } else {
      taskDao.update(updatedTask)
      updatedTask.id
    }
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
    taskDao.markCompleted(taskId, completed, System.currentTimeMillis())
  }

  suspend fun deleteTask(taskId: Long) {
    val task = taskDao.getTaskById(taskId) ?: return
    if (task.calendarEventId != null) {
      taskDao.softDelete(taskId, System.currentTimeMillis())
    } else {
      taskDao.hardDelete(taskId)
    }
  }

  suspend fun getAllCourses(): List<CourseScheduleEntity> = courseDao.getAllCourses()

  suspend fun importCourses(courses: List<CourseScheduleEntity>, overwrite: Boolean) {
    if (overwrite) {
      courseDao.replaceAll(courses)
    } else {
      courseDao.insertAll(courses)
    }
  }

  suspend fun addCourse(course: CourseScheduleEntity) {
    courseDao.insert(course)
  }

  suspend fun deleteCourse(courseId: Long) {
    courseDao.deleteById(courseId)
  }

  suspend fun clearCourses() {
    courseDao.deleteAll()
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

  suspend fun syncWithLocalCalendar(): SyncResult = syncManager.syncNow()

  companion object {
    fun todayDateKey(): String {
      val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      return sdf.format(Date())
    }
  }
}
