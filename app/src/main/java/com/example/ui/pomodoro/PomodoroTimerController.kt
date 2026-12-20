package com.example.ui.pomodoro

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.example.data.model.PomodoroMode
import com.example.data.repository.StudyRepository
import com.example.util.StudyFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

class PomodoroTimerController(
  private val appContext: Context,
  private val repository: StudyRepository,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _state = MutableStateFlow(PomodoroTimerSnapshot())
  val state: StateFlow<PomodoroTimerSnapshot> = _state.asStateFlow()

  private var timerJob: Job? = null
  private var latestTodayFocusCount: Int = 0

  init {
    scope.launch {
      repository.syncPreferences.collect { prefs ->
        val savedFocus = prefs.pomodoroFocusMinutes.coerceIn(1, 180)
        val savedShort = prefs.pomodoroShortBreakMinutes.coerceIn(1, 60)
        val savedLong = prefs.pomodoroLongBreakMinutes.coerceIn(1, 90)
        _state.update { current ->
          if (!current.isActiveSession) {
            val targetMins =
              when (current.mode) {
                PomodoroMode.FOCUS -> savedFocus
                PomodoroMode.SHORT_BREAK -> savedShort
                PomodoroMode.LONG_BREAK -> savedLong
              }
            current.copy(
              focusDurationMinutes = savedFocus,
              shortBreakMinutes = savedShort,
              longBreakMinutes = savedLong,
              totalSeconds = targetMins * 60,
              remainingSeconds = targetMins * 60,
              elapsedSeconds = 0,
              isOvertime = false,
            )
          } else {
            current.copy(
              focusDurationMinutes = savedFocus,
              shortBreakMinutes = savedShort,
              longBreakMinutes = savedLong,
            )
          }
        }
      }
    }

    scope.launch {
      repository.observeTodayFocusSessions(StudyRepository.todayDateKey()).collect { sessions ->
        latestTodayFocusCount = sessions.size
      }
    }
  }

  fun selectMode(newMode: PomodoroMode) {
    val current = _state.value
    if (newMode == current.mode || current.isActiveSession) {
      return
    }
    val targetMins =
      when (newMode) {
        PomodoroMode.FOCUS -> current.focusDurationMinutes
        PomodoroMode.SHORT_BREAK -> current.shortBreakMinutes
        PomodoroMode.LONG_BREAK -> current.longBreakMinutes
      }
    _state.update {
      it.copy(
        mode = newMode,
        totalSeconds = targetMins * 60,
        remainingSeconds = targetMins * 60,
        elapsedSeconds = 0,
        isRunning = false,
        isOvertime = false,
        lastCompletedMessage = null,
        isLiveNotificationDismissed = false,
      )
    }
    stopLiveService()
  }

  fun selectFocusDuration(minutes: Int) {
    val safeMinutes = minutes.coerceIn(1, 180)
    scope.launch { repository.setPomodoroFocusMinutes(safeMinutes) }
    val current = _state.value
    if (current.mode == PomodoroMode.FOCUS && !current.isActiveSession) {
      _state.update {
        it.copy(
          focusDurationMinutes = safeMinutes,
          totalSeconds = safeMinutes * 60,
          remainingSeconds = safeMinutes * 60,
          elapsedSeconds = 0,
          isRunning = false,
          isOvertime = false,
        )
      }
    } else {
      _state.update { it.copy(focusDurationMinutes = safeMinutes) }
    }
  }

  fun updateDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    val safeFocus = focusMinutes.coerceIn(1, 180)
    val safeShort = shortBreakMinutes.coerceIn(1, 60)
    val safeLong = longBreakMinutes.coerceIn(1, 90)
    scope.launch { repository.setPomodoroDurations(safeFocus, safeShort, safeLong) }
    _state.update { current ->
      if (!current.isActiveSession) {
        val targetMins =
          when (current.mode) {
            PomodoroMode.FOCUS -> safeFocus
            PomodoroMode.SHORT_BREAK -> safeShort
            PomodoroMode.LONG_BREAK -> safeLong
          }
        current.copy(
          focusDurationMinutes = safeFocus,
          shortBreakMinutes = safeShort,
          longBreakMinutes = safeLong,
          totalSeconds = targetMins * 60,
          remainingSeconds = targetMins * 60,
          elapsedSeconds = 0,
          isRunning = false,
          isOvertime = false,
        )
      } else {
        current.copy(
          focusDurationMinutes = safeFocus,
          shortBreakMinutes = safeShort,
          longBreakMinutes = safeLong,
        )
      }
    }
  }

  fun bindTask(taskId: Long?, taskTitle: String?) {
    _state.update { it.copy(boundTaskId = taskId, boundTaskTitle = taskTitle) }
  }

  fun bindTaskById(taskId: Long?, taskTitle: String? = null) {
    val current = _state.value
    if (current.mode != PomodoroMode.FOCUS && !current.isActiveSession) {
      selectMode(PomodoroMode.FOCUS)
    }
    _state.update {
      it.copy(
        boundTaskId = taskId,
        boundTaskTitle = taskTitle ?: if (taskId == it.boundTaskId) it.boundTaskTitle else null,
      )
    }
  }

  fun syncBoundTaskTitle(taskId: Long?, resolvedTitle: String?) {
    val current = _state.value
    if (current.boundTaskId == taskId && current.boundTaskTitle != resolvedTitle) {
      _state.update { it.copy(boundTaskTitle = resolvedTitle) }
    }
  }

  fun startOrPause() {
    if (_state.value.isRunning) {
      pauseTimer(keepService = true)
    } else {
      startTimer()
    }
  }

  fun resetTimer() {
    pauseTimer(keepService = false)
    PomodoroNotificationHelper.cancelOvertimeAlert(appContext)
    PomodoroNotificationHelper.cancelEndedNotification(appContext)
    val total = _state.value.totalSeconds
    _state.update {
      it.copy(
        remainingSeconds = total,
        elapsedSeconds = 0,
        isRunning = false,
        isOvertime = false,
        lastCompletedMessage = null,
        isLiveNotificationDismissed = false,
        isEnded = false,
      )
    }
    stopLiveService()
  }

  fun finishCurrentSessionNow() {
    val current = _state.value
    val actualSec = current.elapsedSeconds.coerceAtLeast(1)
    pauseTimer(keepService = false)
    PomodoroNotificationHelper.cancelOvertimeAlert(appContext)
    stopLiveService()
    PomodoroNotificationHelper.postEndedNotification(appContext, current, actualSec)
    recordAndAdvance(finishedSnapshot = current, actualSec = actualSec)
  }

  fun completeBoundTask() {
    val taskId = _state.value.boundTaskId ?: return
    scope.launch {
      repository.toggleTaskCompleted(taskId, true)
      _state.update {
        it.copy(
          boundTaskId = null,
          boundTaskTitle = null,
          lastCompletedMessage = "已將綁定任務標記為完成！",
        )
      }
    }
  }

  fun dismissCompletedMessage() {
    _state.update { it.copy(lastCompletedMessage = null) }
  }

  fun markLiveNotificationDismissed() {
    _state.update { it.copy(isLiveNotificationDismissed = true) }
  }

  fun reshowLiveNotification() {
    _state.update { it.copy(isLiveNotificationDismissed = false) }
    if (_state.value.isActiveSession) {
      syncLiveService()
    }
  }

  private fun startTimer() {
    PomodoroNotificationHelper.cancelEndedNotification(appContext)
    val before = _state.value
    if (before.remainingSeconds <= 0 && !before.isOvertime) {
      _state.update {
        it.copy(remainingSeconds = it.totalSeconds, elapsedSeconds = 0, isOvertime = false)
      }
    }
    _state.update {
      it.copy(
        isRunning = true,
        lastCompletedMessage = null,
        isLiveNotificationDismissed = false,
        isEnded = false,
      )
    }
    syncLiveService()

    timerJob?.cancel()
    val startElapsed = SystemClock.elapsedRealtime()
    val initialElapsed = _state.value.elapsedSeconds
    val targetTotal = _state.value.totalSeconds

    timerJob =
      scope.launch {
        while (_state.value.isRunning) {
          val tickElapsed =
            initialElapsed + ((SystemClock.elapsedRealtime() - startElapsed) / 1000L).toInt()
          val rem = targetTotal - tickElapsed
          val enteredOvertimeNow = rem <= 0 && !_state.value.isOvertime
          val nextOvertime = _state.value.isOvertime || rem <= 0

          if (tickElapsed != _state.value.elapsedSeconds ||
              rem != _state.value.remainingSeconds ||
              enteredOvertimeNow
          ) {
            _state.update {
              it.copy(
                elapsedSeconds = tickElapsed,
                remainingSeconds = rem,
                isOvertime = nextOvertime,
              )
            }
          }

          if (enteredOvertimeNow) {
            triggerVibration()
            PomodoroNotificationHelper.postOvertimeAlert(appContext, _state.value)
          }

          delay(250L)
        }
      }
  }

  private fun pauseTimer(keepService: Boolean) {
    timerJob?.cancel()
    timerJob = null
    _state.update { it.copy(isRunning = false) }
    if (keepService && _state.value.isActiveSession) {
      syncLiveService()
    }
  }

  private fun recordAndAdvance(finishedSnapshot: PomodoroTimerSnapshot, actualSec: Int) {
    triggerVibration()
    val finishedMode = finishedSnapshot.mode
    val targetSec = finishedSnapshot.totalSeconds
    val deviationSec = actualSec - targetSec
    val roundedMins = if (actualSec >= 60) (actualSec + 30) / 60 else 0

    scope.launch {
      repository.recordPomodoroSession(
        taskId = if (finishedMode == PomodoroMode.FOCUS) finishedSnapshot.boundTaskId else null,
        taskTitleSnapshot =
          if (finishedMode == PomodoroMode.FOCUS) finishedSnapshot.boundTaskTitle else null,
        mode = finishedMode,
        durationMinutes = roundedMins,
        actualElapsedSeconds = actualSec,
        deviationSeconds = deviationSec,
      )
    }

    val actualText = StudyFormatters.formatDurationSeconds(actualSec)
    val devText =
      when {
        deviationSec > 0 -> "（超時 ${StudyFormatters.formatDurationSeconds(deviationSec)}）"
        deviationSec < 0 -> "（提前 ${StudyFormatters.formatDurationSeconds(-deviationSec)}）"
        else -> "（準時完成）"
      }

    if (finishedMode == PomodoroMode.FOCUS) {
      val nextBreak =
        if ((latestTodayFocusCount + 1) % 4 == 0) {
          PomodoroMode.LONG_BREAK
        } else {
          PomodoroMode.SHORT_BREAK
        }
      val nextMins =
        if (nextBreak == PomodoroMode.LONG_BREAK) finishedSnapshot.longBreakMinutes
        else finishedSnapshot.shortBreakMinutes
      _state.update {
        it.copy(
          mode = nextBreak,
          totalSeconds = nextMins * 60,
          remainingSeconds = nextMins * 60,
          elapsedSeconds = 0,
          isRunning = false,
          isOvertime = false,
          isLiveNotificationDismissed = false,
          lastCompletedMessage =
            "已紀錄實際專注 $actualText$devText，建議切換至${nextBreak.label}。",
        )
      }
    } else {
      val focusMins = finishedSnapshot.focusDurationMinutes
      _state.update {
        it.copy(
          mode = PomodoroMode.FOCUS,
          totalSeconds = focusMins * 60,
          remainingSeconds = focusMins * 60,
          elapsedSeconds = 0,
          isRunning = false,
          isOvertime = false,
          isLiveNotificationDismissed = false,
          lastCompletedMessage =
            "${finishedMode.label}已結束（實際 $actualText$devText），準備好開始下一輪專注吧！",
        )
      }
    }
  }

  private fun syncLiveService() {
    runCatching {
      val intent = Intent(appContext, PomodoroTimerService::class.java)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        ContextCompat.startForegroundService(appContext, intent)
      } else {
        appContext.startService(intent)
      }
    }
  }

  private fun stopLiveService() {
    runCatching {
      appContext.stopService(Intent(appContext, PomodoroTimerService::class.java))
    }
  }

  private fun triggerVibration() {
    runCatching {
      val vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val manager =
            appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
          manager?.defaultVibrator
        } else {
          @Suppress("DEPRECATION")
          appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
      if (vibrator?.hasVibrator() == true) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          vibrator.vibrate(VibrationEffect.createOneShot(350L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(350L)
        }
      }
    }
  }
}
