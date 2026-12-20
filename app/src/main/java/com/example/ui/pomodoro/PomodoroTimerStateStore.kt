package com.example.ui.pomodoro

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PomodoroMode
import kotlinx.coroutines.flow.first

private val Context.pomodoroTimerDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "pomodoro_timer_state")

enum class PersistedTimerStatus {
  IDLE,
  RUNNING,
  PAUSED,
}

data class PersistedPomodoroState(
  val status: PersistedTimerStatus = PersistedTimerStatus.IDLE,
  val mode: PomodoroMode = PomodoroMode.FOCUS,
  val focusDurationMinutes: Int = 25,
  val shortBreakMinutes: Int = 5,
  val longBreakMinutes: Int = 15,
  val totalSeconds: Int = 25 * 60,
  val targetElapsedRealtimeMs: Long = 0L,
  val targetEpochMs: Long = 0L,
  val savedAtElapsedRealtimeMs: Long = 0L,
  val pausedElapsedSeconds: Int = 0,
  val pausedRemainingSeconds: Int = 25 * 60,
  val overtimeAlertPosted: Boolean = false,
  val boundTaskId: Long? = null,
  val boundTaskTitle: String? = null,
  val isLiveNotificationDismissed: Boolean = false,
) {
  data class ResolvedRestore(
    val snapshot: PomodoroTimerSnapshot,
    val status: PersistedTimerStatus,
    val targetElapsedRealtimeMs: Long,
    val targetEpochMs: Long,
    val remainingMillis: Long,
    val didRebaseAfterReboot: Boolean,
    val overtimeAlertPosted: Boolean,
  )

  fun resolve(
    nowElapsedMs: Long,
    nowEpochMs: Long,
    forceWallClockRebase: Boolean = false,
  ): ResolvedRestore {
    val safeFocus = focusDurationMinutes.coerceIn(1, 180)
    val safeShort = shortBreakMinutes.coerceIn(1, 60)
    val safeLong = longBreakMinutes.coerceIn(1, 90)
    val safeTotal = totalSeconds.coerceAtLeast(1)

    return when (status) {
      PersistedTimerStatus.IDLE -> {
        ResolvedRestore(
          snapshot =
            PomodoroTimerSnapshot(
              mode = mode,
              focusDurationMinutes = safeFocus,
              shortBreakMinutes = safeShort,
              longBreakMinutes = safeLong,
              totalSeconds = safeTotal,
              remainingSeconds = safeTotal,
              elapsedSeconds = 0,
              isRunning = false,
              isOvertime = false,
              boundTaskId = boundTaskId,
              boundTaskTitle = boundTaskTitle,
              isLiveNotificationDismissed = false,
              isEnded = false,
            ),
          status = PersistedTimerStatus.IDLE,
          targetElapsedRealtimeMs = 0L,
          targetEpochMs = 0L,
          remainingMillis = safeTotal * 1000L,
          didRebaseAfterReboot = false,
          overtimeAlertPosted = false,
        )
      }

      PersistedTimerStatus.PAUSED -> {
        val safeElapsed = pausedElapsedSeconds.coerceAtLeast(0)
        val safeRemaining = pausedRemainingSeconds
        val isOvertime = safeRemaining <= 0 && safeElapsed > 0
        ResolvedRestore(
          snapshot =
            PomodoroTimerSnapshot(
              mode = mode,
              focusDurationMinutes = safeFocus,
              shortBreakMinutes = safeShort,
              longBreakMinutes = safeLong,
              totalSeconds = safeTotal,
              remainingSeconds = safeRemaining,
              elapsedSeconds = safeElapsed,
              isRunning = false,
              isOvertime = isOvertime,
              boundTaskId = boundTaskId,
              boundTaskTitle = boundTaskTitle,
              isLiveNotificationDismissed = isLiveNotificationDismissed,
              isEnded = false,
            ),
          status = PersistedTimerStatus.PAUSED,
          targetElapsedRealtimeMs = 0L,
          targetEpochMs = 0L,
          remainingMillis = safeRemaining * 1000L,
          didRebaseAfterReboot = false,
          overtimeAlertPosted = overtimeAlertPosted,
        )
      }

      PersistedTimerStatus.RUNNING -> {
        val rebootDetected = forceWallClockRebase || nowElapsedMs < savedAtElapsedRealtimeMs
        val effectiveRemainingMs: Long
        val effectiveTargetElapsedMs: Long
        if (rebootDetected && targetEpochMs > 0L) {
          effectiveRemainingMs = targetEpochMs - nowEpochMs
          effectiveTargetElapsedMs = nowElapsedMs + effectiveRemainingMs
        } else {
          effectiveRemainingMs = targetElapsedRealtimeMs - nowElapsedMs
          effectiveTargetElapsedMs = targetElapsedRealtimeMs
        }

        val elapsedMs = (safeTotal * 1000L - effectiveRemainingMs).coerceAtLeast(0L)
        val elapsedSec = (elapsedMs / 1000L).toInt()
        val remainingSec = safeTotal - elapsedSec
        val isOvertime = remainingSec <= 0

        ResolvedRestore(
          snapshot =
            PomodoroTimerSnapshot(
              mode = mode,
              focusDurationMinutes = safeFocus,
              shortBreakMinutes = safeShort,
              longBreakMinutes = safeLong,
              totalSeconds = safeTotal,
              remainingSeconds = remainingSec,
              elapsedSeconds = elapsedSec,
              isRunning = true,
              isOvertime = isOvertime,
              boundTaskId = boundTaskId,
              boundTaskTitle = boundTaskTitle,
              isLiveNotificationDismissed = isLiveNotificationDismissed,
              isEnded = false,
            ),
          status = PersistedTimerStatus.RUNNING,
          targetElapsedRealtimeMs = effectiveTargetElapsedMs,
          targetEpochMs = if (targetEpochMs > 0L) targetEpochMs else nowEpochMs + effectiveRemainingMs,
          remainingMillis = effectiveRemainingMs,
          didRebaseAfterReboot = rebootDetected,
          overtimeAlertPosted = overtimeAlertPosted,
        )
      }
    }
  }
}

class PomodoroTimerStateStore internal constructor(
  private val dataStore: DataStore<Preferences>,
) {
  constructor(context: Context) : this(context.applicationContext.pomodoroTimerDataStore)

  private object Keys {
    val STATUS = stringPreferencesKey("timer_status")
    val MODE = stringPreferencesKey("timer_mode")
    val FOCUS_MINUTES = intPreferencesKey("focus_minutes")
    val SHORT_BREAK_MINUTES = intPreferencesKey("short_break_minutes")
    val LONG_BREAK_MINUTES = intPreferencesKey("long_break_minutes")
    val TOTAL_SECONDS = intPreferencesKey("total_seconds")
    val TARGET_ELAPSED_REALTIME_MS = longPreferencesKey("target_elapsed_realtime_ms")
    val TARGET_EPOCH_MS = longPreferencesKey("target_epoch_ms")
    val SAVED_AT_ELAPSED_REALTIME_MS = longPreferencesKey("saved_at_elapsed_realtime_ms")
    val PAUSED_ELAPSED_SECONDS = intPreferencesKey("paused_elapsed_seconds")
    val PAUSED_REMAINING_SECONDS = intPreferencesKey("paused_remaining_seconds")
    val OVERTIME_ALERT_POSTED = booleanPreferencesKey("overtime_alert_posted")
    val BOUND_TASK_ID = longPreferencesKey("bound_task_id")
    val BOUND_TASK_TITLE = stringPreferencesKey("bound_task_title")
    val LIVE_NOTIFICATION_DISMISSED = booleanPreferencesKey("live_notification_dismissed")
    val HAS_PERSISTED_RECORD = booleanPreferencesKey("has_persisted_record")
  }

  suspend fun readSnapshot(): PersistedPomodoroState? {
    val prefs = dataStore.data.first()
    if (prefs[Keys.HAS_PERSISTED_RECORD] != true) {
      return null
    }
    val status =
      prefs[Keys.STATUS]?.let { name ->
        runCatching { PersistedTimerStatus.valueOf(name) }.getOrNull()
      } ?: PersistedTimerStatus.IDLE

    val mode =
      prefs[Keys.MODE]?.let { name ->
        runCatching { PomodoroMode.valueOf(name) }.getOrNull()
      } ?: PomodoroMode.FOCUS

    return PersistedPomodoroState(
      status = status,
      mode = mode,
      focusDurationMinutes = (prefs[Keys.FOCUS_MINUTES] ?: 25).coerceIn(1, 180),
      shortBreakMinutes = (prefs[Keys.SHORT_BREAK_MINUTES] ?: 5).coerceIn(1, 60),
      longBreakMinutes = (prefs[Keys.LONG_BREAK_MINUTES] ?: 15).coerceIn(1, 90),
      totalSeconds = (prefs[Keys.TOTAL_SECONDS] ?: (25 * 60)).coerceAtLeast(1),
      targetElapsedRealtimeMs = prefs[Keys.TARGET_ELAPSED_REALTIME_MS] ?: 0L,
      targetEpochMs = prefs[Keys.TARGET_EPOCH_MS] ?: 0L,
      savedAtElapsedRealtimeMs = prefs[Keys.SAVED_AT_ELAPSED_REALTIME_MS] ?: 0L,
      pausedElapsedSeconds = (prefs[Keys.PAUSED_ELAPSED_SECONDS] ?: 0).coerceAtLeast(0),
      pausedRemainingSeconds = prefs[Keys.PAUSED_REMAINING_SECONDS] ?: (25 * 60),
      overtimeAlertPosted = prefs[Keys.OVERTIME_ALERT_POSTED] ?: false,
      boundTaskId = prefs[Keys.BOUND_TASK_ID],
      boundTaskTitle = prefs[Keys.BOUND_TASK_TITLE],
      isLiveNotificationDismissed = prefs[Keys.LIVE_NOTIFICATION_DISMISSED] ?: false,
    )
  }

  suspend fun save(state: PersistedPomodoroState) {
    dataStore.edit { prefs ->
      prefs[Keys.HAS_PERSISTED_RECORD] = true
      prefs[Keys.STATUS] = state.status.name
      prefs[Keys.MODE] = state.mode.name
      prefs[Keys.FOCUS_MINUTES] = state.focusDurationMinutes
      prefs[Keys.SHORT_BREAK_MINUTES] = state.shortBreakMinutes
      prefs[Keys.LONG_BREAK_MINUTES] = state.longBreakMinutes
      prefs[Keys.TOTAL_SECONDS] = state.totalSeconds
      prefs[Keys.TARGET_ELAPSED_REALTIME_MS] = state.targetElapsedRealtimeMs
      prefs[Keys.TARGET_EPOCH_MS] = state.targetEpochMs
      prefs[Keys.SAVED_AT_ELAPSED_REALTIME_MS] = state.savedAtElapsedRealtimeMs
      prefs[Keys.PAUSED_ELAPSED_SECONDS] = state.pausedElapsedSeconds
      prefs[Keys.PAUSED_REMAINING_SECONDS] = state.pausedRemainingSeconds
      prefs[Keys.OVERTIME_ALERT_POSTED] = state.overtimeAlertPosted
      if (state.boundTaskId != null) {
        prefs[Keys.BOUND_TASK_ID] = state.boundTaskId
      } else {
        prefs.remove(Keys.BOUND_TASK_ID)
      }
      if (!state.boundTaskTitle.isNullOrBlank()) {
        prefs[Keys.BOUND_TASK_TITLE] = state.boundTaskTitle
      } else {
        prefs.remove(Keys.BOUND_TASK_TITLE)
      }
      prefs[Keys.LIVE_NOTIFICATION_DISMISSED] = state.isLiveNotificationDismissed
    }
  }
}
