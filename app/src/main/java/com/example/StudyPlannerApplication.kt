package com.example

import android.app.Application
import androidx.work.Configuration
import com.example.data.calendar.CalendarProviderDataSource
import com.example.data.calendar.CalendarSyncManager
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import com.example.data.preferences.SyncPreferencesRepository
import com.example.data.repository.StudyRepository
import com.example.platform.AndroidCalendarBridge
import com.example.platform.AndroidStudyHooks
import com.example.platform.StudyAppDependencies
import com.example.platform.StudyAppDependencyRegistry
import com.example.ui.pomodoro.PomodoroTimerController

class StudyPlannerApplication : Application(), Configuration.Provider {
  init {
    StudyAppDependencyRegistry.provider = {
      StudyAppDependencies(
        repository = repository,
        pomodoroController = pomodoroController,
      )
    }
  }

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().build()

  val database: StudyDatabase by lazy { StudyDatabase.getInstance(this) }
  val preferencesRepository: SyncPreferencesRepository by lazy {
    SyncPreferencesRepository(this)
  }
  val calendarDataSource: CalendarProviderDataSource by lazy {
    CalendarProviderDataSource(this)
  }
  val calendarSyncManager: CalendarSyncManager by lazy {
    CalendarSyncManager(
      taskDao = database.studyTaskDao(),
      taskCategoryDao = database.taskCategoryDao(),
      calendarDataSource = calendarDataSource,
      preferencesRepository = preferencesRepository,
    )
  }
  val repository: StudyRepository by lazy {
    StudyRepository(
      database = database,
      taskDao = database.studyTaskDao(),
      categoryDao = database.taskCategoryDao(),
      courseDao = database.courseScheduleDao(),
      pomodoroDao = database.pomodoroSessionDao(),
      distractionDao = database.distractionLogDao(),
      templateDao = database.taskTemplateDao(),
      preferencesRepository = preferencesRepository,
      calendarBridge = AndroidCalendarBridge(this, calendarDataSource, calendarSyncManager),
      platformHooks = AndroidStudyHooks(this),
    )
  }
  val pomodoroController: PomodoroTimerController by lazy {
    PomodoroTimerController(
      appContext = this,
      repository = repository,
    )
  }

  override fun onCreate() {
    super.onCreate()
    // Eagerly trigger controller restoration on process startup so timers survive updates & restarts.
    pomodoroController
    com.example.data.reminder.WeeklyRecapScheduler.scheduleWeeklySundayRecap(this)
  }
}
