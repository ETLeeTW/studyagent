package com.example.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.window.DialogProperties
import com.example.data.cloud.CloudSyncEngine
import com.example.data.repository.StudyRepository
import com.example.ui.pomodoro.PomodoroControllerContract
import kotlinx.coroutines.flow.Flow

@Immutable
data class StudyAppDependencies(
  val repository: StudyRepository,
  val pomodoroController: PomodoroControllerContract,
  val cloudSyncEngine: CloudSyncEngine? = null,
)

object StudyAppDependencyRegistry {
  @Volatile
  var provider: (() -> StudyAppDependencies)? = null
}

val LocalStudyAppDependencies = compositionLocalOf<StudyAppDependencies?> { null }

@Composable
fun rememberResolvedStudyAppDependencies(): StudyAppDependencies {
  val local = LocalStudyAppDependencies.current
  if (local != null) return local
  return StudyAppDependencyRegistry.provider?.invoke()
    ?: error("StudyAppDependencies 尚未註冊。請透過 LocalStudyAppDependencies 或 StudyAppDependencyRegistry 提供。")
}

@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?

expect fun platformFullscreenDialogProperties(): DialogProperties

@Composable
expect fun PlatformPredictiveBackHandler(
  enabled: Boolean = true,
  onBack: suspend (Flow<Float>) -> Unit,
)

@Composable
expect fun PlatformKeepScreenOnEffect(enabled: Boolean)

@Immutable
data class PlatformSystemStatus(
  val hasNotificationPermission: Boolean = true,
  val canPostPromotedNotifications: Boolean = false,
  val isLiveUpdateApiSupported: Boolean = false,
  val hasCalendarPermissions: Boolean = false,
  val hasDndPolicyAccess: Boolean = false,
)

interface PlatformSystemController {
  val status: PlatformSystemStatus

  fun refreshStatus()

  fun requestNotificationPermission(onComplete: () -> Unit = {})

  fun requestCalendarPermissions(onResult: (granted: Boolean) -> Unit = {})

  fun openLiveUpdateSettings()

  fun openDndPolicySettings()
}

@Composable
expect fun rememberPlatformSystemController(): PlatformSystemController

@Composable
expect fun rememberPlatformOpenTextFileLauncher(
  mimeTypes: Array<String>,
  onResult: (Result<String>?) -> Unit,
): () -> Unit

@Composable
expect fun rememberPlatformSaveTextFileLauncher(
  mimeType: String,
  onResult: (Result<Unit>) -> Unit,
): (suggestedFileName: String, contentProvider: suspend () -> String) -> Unit

@Composable
expect fun rememberPlatformSaveBytesFileLauncher(
  mimeType: String,
  onResult: (Result<Unit>) -> Unit,
): (suggestedFileName: String, bytesProvider: suspend () -> ByteArray) -> Unit

@Composable
expect fun rememberPlatformSelectDirectoryLauncher(
  onDirectorySelected: (String) -> Unit,
): () -> Unit

interface PlatformShareActions {
  fun shareText(
    subject: String,
    chooserTitle: String,
    text: String,
  )

  fun sharePng(
    subject: String,
    chooserTitle: String,
    fileName: String,
    cacheSubdir: String,
    pngBytesProvider: suspend () -> ByteArray,
  )
}

@Composable
expect fun rememberPlatformShareActions(
  onFeedback: (String) -> Unit,
): PlatformShareActions
