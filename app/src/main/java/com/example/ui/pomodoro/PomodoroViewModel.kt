package com.example.ui.pomodoro

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.repository.StudyRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class PomodoroUiState(
  val mode: PomodoroMode = PomodoroMode.FOCUS,
  val focusDurationMinutes: Int = 25,
  val shortBreakMinutes: Int = 5,
  val longBreakMinutes: Int = 15,
  val totalSeconds: Int = 25 * 60,
  val remainingSeconds: Int = 25 * 60,
  val elapsedSeconds: Int = 0,
  val isRunning: Boolean = false,
  val isOvertime: Boolean = false,
  val boundTask: StudyTaskEntity? = null,
  val unfinishedTasks: List<StudyTaskEntity> = emptyList(),
  val todayFocusCount: Int = 0,
  val todayFocusMinutes: Int = 0,
  val todaySessions: List<PomodoroSessionEntity> = emptyList(),
  val lastCompletedMessage: String? = null,
) {
  val progress: Float
    get() = if (totalSeconds <= 0) 0f else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
}

class PomodoroViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val mode = MutableStateFlow(PomodoroMode.FOCUS)
  private val focusMinutes = MutableStateFlow(25)
  private val totalSeconds = MutableStateFlow(25 * 60)
  private val remainingSeconds = MutableStateFlow(25 * 60)
  private val elapsedSeconds = MutableStateFlow(0)
  private val isRunning = MutableStateFlow(false)
  private val isOvertime = MutableStateFlow(false)
  private val boundTaskId = MutableStateFlow<Long?>(null)
  private val lastCompletedMessage = MutableStateFlow<String?>(null)

  private var timerJob: Job? = null

  init {
    viewModelScope.launch {
      repository.syncPreferences.collect { prefs ->
        if (!isRunning.value && mode.value == PomodoroMode.FOCUS) {
          val savedFocus = prefs.pomodoroFocusMinutes
          if (focusMinutes.value != savedFocus && remainingSeconds.value == totalSeconds.value) {
            focusMinutes.value = savedFocus
            totalSeconds.value = savedFocus * 60
            remainingSeconds.value = savedFocus * 60
            elapsedSeconds.value = 0
            isOvertime.value = false
          }
        }
      }
    }
  }

  val uiState: StateFlow<PomodoroUiState> =
    combine(
      mode,
      focusMinutes,
      totalSeconds,
      remainingSeconds,
      elapsedSeconds,
      isRunning,
      isOvertime,
      boundTaskId,
      repository.unfinishedTasks,
      repository.observeTodayFocusSessions(StudyRepository.todayDateKey()),
      lastCompletedMessage,
    ) { values ->
      val m = values[0] as PomodoroMode
      val fMins = values[1] as Int
      val total = values[2] as Int
      val rem = values[3] as Int
      val elapsed = values[4] as Int
      val running = values[5] as Boolean
      val over = values[6] as Boolean
      val taskId = values[7] as Long?
      @Suppress("UNCHECKED_CAST")
      val unfinished = values[8] as List<StudyTaskEntity>
      @Suppress("UNCHECKED_CAST")
      val sessions = values[9] as List<PomodoroSessionEntity>
      val completedMsg = values[10] as String?

      val matchedTask = unfinished.firstOrNull { it.id == taskId }
      PomodoroUiState(
        mode = m,
        focusDurationMinutes = fMins,
        totalSeconds = total,
        remainingSeconds = rem,
        elapsedSeconds = elapsed,
        isRunning = running,
        isOvertime = over,
        boundTask = matchedTask,
        unfinishedTasks = unfinished,
        todayFocusCount = sessions.size,
        todayFocusMinutes = sessions.sumOf { it.durationMinutes },
        todaySessions = sessions,
        lastCompletedMessage = completedMsg,
      )
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = PomodoroUiState(),
    )

  fun selectMode(newMode: PomodoroMode) {
    pauseTimer()
    mode.value = newMode
    val minutes =
      when (newMode) {
        PomodoroMode.FOCUS -> focusMinutes.value
        PomodoroMode.SHORT_BREAK -> 5
        PomodoroMode.LONG_BREAK -> 15
      }
    totalSeconds.value = minutes * 60
    remainingSeconds.value = minutes * 60
    elapsedSeconds.value = 0
    isOvertime.value = false
    lastCompletedMessage.value = null
  }

  fun selectFocusDuration(minutes: Int) {
    focusMinutes.value = minutes
    viewModelScope.launch { repository.setPomodoroFocusMinutes(minutes) }
    if (mode.value == PomodoroMode.FOCUS) {
      pauseTimer()
      totalSeconds.value = minutes * 60
      remainingSeconds.value = minutes * 60
      elapsedSeconds.value = 0
      isOvertime.value = false
    }
  }

  fun bindTask(task: StudyTaskEntity?) {
    boundTaskId.value = task?.id
  }

  fun bindTaskById(taskId: Long?) {
    boundTaskId.value = taskId
    if (mode.value != PomodoroMode.FOCUS) {
      selectMode(PomodoroMode.FOCUS)
    }
  }

  fun startOrPause() {
    if (isRunning.value) {
      pauseTimer()
    } else {
      startTimer()
    }
  }

  fun resetTimer() {
    pauseTimer()
    remainingSeconds.value = totalSeconds.value
    elapsedSeconds.value = 0
    isOvertime.value = false
    lastCompletedMessage.value = null
  }

  fun finishCurrentSessionNow() {
    val elapsed = elapsedSeconds.value
    pauseTimer()
    onTimerFinished(manualElapsedSeconds = elapsed.coerceAtLeast(1))
  }

  fun completeBoundTask() {
    val taskId = boundTaskId.value ?: return
    viewModelScope.launch {
      repository.toggleTaskCompleted(taskId, true)
      boundTaskId.value = null
      lastCompletedMessage.value = "已將綁定任務標記為完成！"
    }
  }

  fun dismissCompletedMessage() {
    lastCompletedMessage.value = null
  }

  private fun startTimer() {
    if (remainingSeconds.value <= 0 && !isOvertime.value) {
      remainingSeconds.value = totalSeconds.value
      elapsedSeconds.value = 0
    }
    lastCompletedMessage.value = null
    isRunning.value = true
    timerJob?.cancel()

    val startElapsed = SystemClock.elapsedRealtime()
    val initialElapsed = elapsedSeconds.value
    val targetTotal = totalSeconds.value

    timerJob =
      viewModelScope.launch {
        while (isRunning.value) {
          val tickElapsed = initialElapsed + ((SystemClock.elapsedRealtime() - startElapsed) / 1000L).toInt()
          elapsedSeconds.value = tickElapsed
          val rem = targetTotal - tickElapsed
          remainingSeconds.value = rem

          if (rem <= 0 && !isOvertime.value) {
            isOvertime.value = true
            triggerCompletionVibration()
          }

          delay(200L)
        }
      }
  }

  private fun pauseTimer() {
    isRunning.value = false
    timerJob?.cancel()
    timerJob = null
  }

  private fun onTimerFinished(manualElapsedSeconds: Int? = null) {
    triggerCompletionVibration()
    val finishedMode = mode.value
    val targetSec = totalSeconds.value
    val actualSec = manualElapsedSeconds ?: elapsedSeconds.value
    val deviationSec = actualSec - targetSec
    val actualMins = kotlin.math.max(1, (actualSec + 30) / 60)
    val currentBoundTask = uiState.value.boundTask

    viewModelScope.launch {
      repository.recordPomodoroSession(
        taskId = if (finishedMode == PomodoroMode.FOCUS) currentBoundTask?.id else null,
        taskTitleSnapshot =
          if (finishedMode == PomodoroMode.FOCUS) currentBoundTask?.title else null,
        mode = finishedMode,
        durationMinutes = actualMins,
        actualElapsedSeconds = actualSec,
        deviationSeconds = deviationSec,
      )
    }

    if (finishedMode == PomodoroMode.FOCUS) {
      val nextBreak =
        if ((uiState.value.todayFocusCount + 1) % 4 == 0) {
          PomodoroMode.LONG_BREAK
        } else {
          PomodoroMode.SHORT_BREAK
        }
      val devText =
        when {
          deviationSec > 0 -> "（超時 ${deviationSec / 60} 分 ${deviationSec % 60} 秒）"
          deviationSec < 0 -> "（提前 ${(-deviationSec) / 60} 分 ${(-deviationSec) % 60} 秒完成）"
          else -> "（準時完成）"
        }
      lastCompletedMessage.value =
        "完成 ${actualMins} 分鐘專注$devText！已記錄實際專注時長與偏差，建議切換至${nextBreak.label}。"
      selectModeAfterCompletion(nextBreak)
    } else {
      lastCompletedMessage.value = "${finishedMode.label}結束，準備好開始下一輪專注吧！"
      selectModeAfterCompletion(PomodoroMode.FOCUS)
    }
  }

  private fun selectModeAfterCompletion(nextMode: PomodoroMode) {
    mode.value = nextMode
    val mins =
      when (nextMode) {
        PomodoroMode.FOCUS -> focusMinutes.value
        PomodoroMode.SHORT_BREAK -> 5
        PomodoroMode.LONG_BREAK -> 15
      }
    totalSeconds.value = mins * 60
    remainingSeconds.value = mins * 60
    elapsedSeconds.value = 0
    isOvertime.value = false
  }

  private fun triggerCompletionVibration() {
    runCatching {
      val app = getApplication<Application>()
      val vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val manager =
            app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
          manager?.defaultVibrator
        } else {
          @Suppress("DEPRECATION")
          app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
      if (vibrator?.hasVibrator() == true) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          vibrator.vibrate(VibrationEffect.createOneShot(300L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(300L)
        }
      }
    }
  }
}
