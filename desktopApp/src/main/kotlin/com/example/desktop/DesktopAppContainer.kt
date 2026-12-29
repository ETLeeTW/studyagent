package com.example.desktop

import com.example.data.cloud.CloudSyncEngine
import com.example.data.local.StudyDatabase
import com.example.data.local.createDesktopStudyDatabase
import com.example.data.preferences.SyncPreferencesRepository
import com.example.data.preferences.createDesktopPreferencesRepository
import com.example.data.repository.StudyRepository
import com.example.desktop.cloud.DesktopRestCloudSyncClient
import com.example.platform.NoOpPlatformCalendarBridge
import com.example.platform.PlatformStudyHooks
import com.example.platform.StudyAppDependencies
import java.io.File
import java.net.InetAddress
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class DesktopNotificationEvent(
  val title: String,
  val message: String,
)

class DesktopAppContainer(
  dataDir: File = resolveDefaultDataDirectory(),
  enableCloudSync: Boolean = true,
) {
  private val _notifications = MutableSharedFlow<DesktopNotificationEvent>(extraBufferCapacity = 16)
  val notifications: SharedFlow<DesktopNotificationEvent> = _notifications.asSharedFlow()

  val database: StudyDatabase = createDesktopStudyDatabase(File(dataDir, "study_planner.db"))
  val preferencesRepository: SyncPreferencesRepository =
    createDesktopPreferencesRepository(File(dataDir, "sync_preferences.preferences_pb"))

  private val hooks =
    object : PlatformStudyHooks {
      override fun notifyDesktopMessage(title: String, message: String) {
        emitNotification(title, message)
      }
    }

  val repository: StudyRepository =
    StudyRepository(
      database = database,
      taskDao = database.studyTaskDao(),
      categoryDao = database.taskCategoryDao(),
      courseDao = database.courseScheduleDao(),
      pomodoroDao = database.pomodoroSessionDao(),
      distractionDao = database.distractionLogDao(),
      templateDao = database.taskTemplateDao(),
      preferencesRepository = preferencesRepository,
      calendarBridge = NoOpPlatformCalendarBridge,
      platformHooks = hooks,
    )

  val pomodoroController: DesktopPomodoroController =
    DesktopPomodoroController(
      repository = repository,
      audioPlayer = DesktopAudioPlayer(),
      onNotify = ::emitNotification,
    )

  val cloudSyncClient: DesktopRestCloudSyncClient? =
    if (enableCloudSync) DesktopRestCloudSyncClient(dataDir) else null

  val cloudSyncEngine: CloudSyncEngine? =
    cloudSyncClient?.let { client ->
      val hostName = runCatching { InetAddress.getLocalHost().hostName }.getOrNull().orEmpty()
      val deviceName = if (hostName.isNotBlank()) "Windows ($hostName)" else "Windows 桌面版"
      CloudSyncEngine(
        database = database,
        preferencesRepository = preferencesRepository,
        client = client,
        defaultDeviceName = deviceName,
        pomodoroController = pomodoroController,
        platformHooks = hooks,
      )
    }

  val dependencies: StudyAppDependencies =
    StudyAppDependencies(
      repository = repository,
      pomodoroController = pomodoroController,
      cloudSyncEngine = cloudSyncEngine,
    )

  init {
    cloudSyncEngine?.let { engine ->
      pomodoroController.setTaskSyncIdResolver { taskId ->
        engine.resolveTaskSyncIdByLocalId(taskId)
      }
      repository.onLocalMutation = { engine.onLocalDataMutated() }
      repository.onLocalSettingsMutation = { engine.onLocalSettingsMutated() }
      engine.start()
    }
  }

  fun emitNotification(title: String, message: String) {
    _notifications.tryEmit(DesktopNotificationEvent(title = title, message = message))
  }

  fun dispose() {
    cloudSyncEngine?.cancelInteractiveSignIn()
    pomodoroController.dispose()
    runCatching { database.close() }
  }

  companion object {
    fun resolveDefaultDataDirectory(): File {
      val os = System.getProperty("os.name").orEmpty().lowercase()
      val baseDir =
        when {
          os.contains("win") -> {
            val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
            when {
              localAppData != null -> File(localAppData)
              appData != null -> File(appData)
              else -> File(System.getProperty("user.home"), "AppData/Local")
            }
          }
          os.contains("mac") -> File(System.getProperty("user.home"), "Library/Application Support")
          else -> {
            val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            if (xdg != null) File(xdg)
            else File(System.getProperty("user.home"), ".local/share")
          }
        }
      return File(baseDir, "StudyPlanner").apply { mkdirs() }
    }
  }
}
