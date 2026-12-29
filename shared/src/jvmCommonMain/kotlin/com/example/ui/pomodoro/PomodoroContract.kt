package com.example.ui.pomodoro

import androidx.compose.runtime.Immutable
import com.example.data.model.PomodoroMode
import com.example.util.StudyFormatters
import kotlinx.coroutines.flow.StateFlow

enum class WhiteNoiseMode(val label: String) {
  OFF("關閉"),
  WHITE("白噪音"),
  PINK("粉紅"),
  BROWN("褐噪音"),
}

enum class PomodoroLiveState(val label: String) {
  NORMAL("正常"),
  ENDING_SOON("即將結束"),
  ENDED("已結束"),
  OVERTIME("超時"),
  PAUSED("已暫停"),
}

@Immutable
data class PomodoroTimerSnapshot(
  val mode: PomodoroMode = PomodoroMode.FOCUS,
  val focusDurationMinutes: Int = 25,
  val shortBreakMinutes: Int = 5,
  val longBreakMinutes: Int = 15,
  val totalSeconds: Int = 25 * 60,
  val remainingSeconds: Int = 25 * 60,
  val elapsedSeconds: Int = 0,
  val isRunning: Boolean = false,
  val isOvertime: Boolean = false,
  val boundTaskId: Long? = null,
  val boundTaskTitle: String? = null,
  val lastCompletedMessage: String? = null,
  val isLiveNotificationDismissed: Boolean = false,
  val isEnded: Boolean = false,
) {
  val isActiveSession: Boolean
    get() = isRunning || elapsedSeconds > 0
}

object PomodoroLiveFormatter {
  fun endingSoonThresholdSeconds(totalSeconds: Int): Int {
    if (totalSeconds <= 0) return 0
    return (totalSeconds * 0.2).toInt().coerceIn(30, 120).coerceAtMost(totalSeconds - 1).coerceAtLeast(0)
  }

  fun resolveLiveState(state: PomodoroTimerSnapshot): PomodoroLiveState {
    if (state.isEnded) return PomodoroLiveState.ENDED
    if (state.isOvertime) return PomodoroLiveState.OVERTIME
    if (!state.isRunning && state.elapsedSeconds > 0) return PomodoroLiveState.PAUSED
    val threshold = endingSoonThresholdSeconds(state.totalSeconds)
    if (state.isRunning && threshold > 0 && state.remainingSeconds in 1..threshold) {
      return PomodoroLiveState.ENDING_SOON
    }
    return PomodoroLiveState.NORMAL
  }

  fun formatChipText(
    state: PomodoroTimerSnapshot,
    liveState: PomodoroLiveState = resolveLiveState(state),
  ): String {
    return when (liveState) {
      PomodoroLiveState.NORMAL -> {
        val rem = state.remainingSeconds.coerceAtLeast(0)
        if (rem >= 3600) {
          val h = rem / 3600
          val m = (rem % 3600) / 60
          "${h}h${m.toString().padStart(2, '0')}m"
        } else {
          val m = rem / 60
          val s = rem % 60
          "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        }
      }
      PomodoroLiveState.ENDING_SOON -> {
        val rem = state.remainingSeconds.coerceAtLeast(0)
        if (rem < 60) {
          "剩${rem}s"
        } else {
          val m = rem / 60
          val s = rem % 60
          "剩${m}:${s.toString().padStart(2, '0')}"
        }
      }
      PomodoroLiveState.ENDED -> "已結束"
      PomodoroLiveState.OVERTIME -> {
        val timeLabel = StudyFormatters.formatTimerRemaining(state.remainingSeconds)
        if (timeLabel.length <= 6) timeLabel else "超時"
      }
      PomodoroLiveState.PAUSED -> "已暫停"
    }
  }
}

@Immutable
data class RemotePomodoroSyncState(
  val status: String, // "IDLE" | "RUNNING" | "PAUSED"
  val mode: PomodoroMode,
  val targetEpochMillis: Long,
  val remainingSeconds: Int,
  val totalSeconds: Int,
  val elapsedSeconds: Int,
  val overtime: Boolean,
  val ended: Boolean,
  val boundTaskSyncId: String? = null,
  val boundTaskTitle: String? = null,
  val updatedAtMillis: Long = 0L,
)

interface PomodoroControllerContract {
  val state: StateFlow<PomodoroTimerSnapshot>

  fun selectMode(newMode: PomodoroMode)

  fun selectFocusDuration(minutes: Int)

  fun updateDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int)

  fun bindTask(taskId: Long?, taskTitle: String?)

  fun bindTaskById(taskId: Long?, taskTitle: String? = null)

  fun syncBoundTaskTitle(taskId: Long?, resolvedTitle: String?)

  fun startOrPause()

  fun pauseForStrictFocus(): Boolean

  fun resetTimer()

  fun finishCurrentSessionNow()

  fun completeBoundTask()

  fun dismissCompletedMessage()

  fun reshowLiveNotification()

  fun setWhiteNoiseMode(mode: WhiteNoiseMode)

  fun setWhiteNoiseVolume(volume: Float)

  fun setCycleSettings(autoCycle: Boolean, sessionsCount: Int)

  fun setDndReminderEnabled(enabled: Boolean)

  fun setOnRemoteSyncListener(listener: ((RemotePomodoroSyncState) -> Unit)?) {}

  fun applyRemoteSyncState(remote: RemotePomodoroSyncState, resolvedTaskId: Long?) {}

  fun currentRemoteSyncState(): RemotePomodoroSyncState? = null
}
