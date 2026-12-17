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
import com.example.data.model.ConflictStrategy
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.PomodoroMode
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
  val allFocusSessions: Flow<List<PomodoroSessionEntity>> = pomodoroDao.observeAllFocusSessions()
  val syncPreferences: Flow<SyncPreferencesState> = preferencesRepository.preferencesFlow

  fun observeTodayFocusSessions(dateKey: String = todayDateKey()): Flow<List<PomodoroSessionEntity>> =
    pomodoroDao.observeTodayFocusSessions(dateKey)

  suspend fun saveTask(task: StudyTaskEntity): Long {
    val now = System.currentTimeMillis()
    val updatedTask = task.copy(updatedAtMillis = now, isDeleted = false)
    return if (updatedTask.id == 0L) {
      taskDao.insert(updatedTask)
    } else {
      taskDao.update(updatedTask)
      updatedTask.id
    }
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
  ) {
    pomodoroDao.insert(
      PomodoroSessionEntity(
        taskId = taskId,
        taskTitleSnapshot = taskTitleSnapshot,
        mode = mode,
        durationMinutes = durationMinutes,
        completedAtMillis = System.currentTimeMillis(),
        dateKey = todayDateKey(),
      )
    )
  }

  fun hasCalendarPermissions(): Boolean = calendarDataSource.hasCalendarPermissions()

  suspend fun loadWritableCalendars(): List<DeviceCalendarInfo> =
    calendarDataSource.getWritableCalendars()

  suspend fun selectCalendar(calendar: DeviceCalendarInfo) {
    preferencesRepository.setSelectedCalendar(calendar.id, calendar.displayName)
  }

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

  suspend fun syncWithLocalCalendar(): SyncResult = syncManager.syncNow()

  companion object {
    fun todayDateKey(): String {
      val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      return sdf.format(Date())
    }
  }
}
