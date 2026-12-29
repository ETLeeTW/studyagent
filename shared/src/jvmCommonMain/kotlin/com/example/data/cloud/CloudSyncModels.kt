package com.example.data.cloud

import androidx.compose.runtime.Immutable
import com.example.data.local.SyncConflictEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.PomodoroMode
import com.example.platform.platformCurrentTimeMillis

enum class CloudEntityType(val collectionPath: String, val label: String) {
  TASK("tasks", "任務"),
  CATEGORY("categories", "分類"),
  TEMPLATE("templates", "任務範本"),
  COURSE("courses", "課程"),
  POMODORO_SESSION("pomodoroSessions", "番茄鐘紀錄"),
  DISTRACTION_LOG("distractionLogs", "分心紀錄"),
  SETTINGS("state/settings", "偏好設定"),
  ACTIVE_POMODORO("state/activePomodoro", "番茄鐘倒數狀態"),
  ;

  val isSingletonState: Boolean
    get() = this == SETTINGS || this == ACTIVE_POMODORO

  companion object {
    val SYNCABLE_COLLECTIONS: List<CloudEntityType> =
      listOf(CATEGORY, TEMPLATE, TASK, COURSE, POMODORO_SESSION, DISTRACTION_LOG)

    fun fromName(name: String): CloudEntityType? =
      entries.firstOrNull { it.name == name }
  }
}

enum class ConflictResolution(val label: String) {
  KEEP_LOCAL("保留本機"),
  USE_REMOTE("採用雲端"),
  KEEP_BOTH("兩者都保留"),
}

@Immutable
data class CloudAuthUser(
  val uid: String,
  val displayName: String,
  val email: String,
  val photoUrl: String? = null,
)

sealed interface CloudAuthState {
  data object Checking : CloudAuthState
  data object SignedOut : CloudAuthState
  data object SigningIn : CloudAuthState
  data class Authenticated(val user: CloudAuthUser) : CloudAuthState
  data class Error(val message: String, val isConfigMissing: Boolean = false) : CloudAuthState
}

enum class CloudConnectionStatus(val label: String) {
  IDLE("待同步"),
  MERGING("正在合併本機與雲端資料…"),
  SYNCING("同步中…"),
  SYNCED("已即時同步"),
  OFFLINE("離線（待連線後自動上傳）"),
  CONFLICT("有衝突待手動處理"),
  ERROR("同步暫時失敗"),
}

data class CloudDocument(
  val entityType: CloudEntityType,
  val syncId: String,
  val data: Map<String, Any?>,
  val updatedAtMillis: Long = 0L,
  val exists: Boolean = true,
)

data class CloudRealtimeBatch(
  val entityType: CloudEntityType,
  val documents: List<CloudDocument>,
  val isFromCache: Boolean = false,
)

@Immutable
data class CloudSettingsSyncPayload(
  val conflictStrategy: ConflictStrategy,
  val pomodoroFocusMinutes: Int,
  val pomodoroShortBreakMinutes: Int,
  val pomodoroLongBreakMinutes: Int,
  val dailyFocusGoalMinutes: Int,
  val weeklyFocusGoalMinutes: Int,
  val defaultReminderMinutesBefore: Int?,
  val savedSemesters: Set<String>,
  val themeMode: AppThemeMode,
  val themePalette: AppThemePalette,
  val dynamicColorEnabled: Boolean,
  val pomodoroAutoLongBreakCycle: Boolean,
  val pomodoroSessionsBeforeLongBreak: Int,
  val pomodoroWhiteNoiseMode: String,
  val pomodoroWhiteNoiseVolume: Float,
  val pomodoroDndReminderEnabled: Boolean,
  val semesterStartDateMillis: Long?,
  val hasCompletedOnboarding: Boolean,
  val pomodoroKeepScreenOn: Boolean,
  val pomodoroStrictFocusEnabled: Boolean,
)

@Immutable
data class CloudSyncUiSnapshot(
  val authState: CloudAuthState = CloudAuthState.Checking,
  val connectionStatus: CloudConnectionStatus = CloudConnectionStatus.IDLE,
  val lastSyncedAtMillis: Long? = null,
  val pendingUploadCount: Int = 0,
  val unresolvedConflicts: List<SyncConflictEntity> = emptyList(),
  val statusMessage: String? = null,
  val lastErrorMessage: String? = null,
  val deviceName: String = "",
  val supportsDesktopOAuthConfig: Boolean = false,
  val desktopOAuthConfigured: Boolean = true,
  val desktopOAuthConfigHint: String? = null,
  val isInitialMergeDone: Boolean = false,
  val activeStatusTimestampMillis: Long = platformCurrentTimeMillis(),
) {
  val currentUser: CloudAuthUser?
    get() = (authState as? CloudAuthState.Authenticated)?.user

  val conflictCount: Int
    get() = unresolvedConflicts.size
}
