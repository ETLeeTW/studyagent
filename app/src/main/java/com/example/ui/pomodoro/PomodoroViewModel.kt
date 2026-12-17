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
  val isRunning: Boolean = false,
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
  private val isRunning = MutableStateFlow(false)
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
          }
        }
      }
    }
  }

  private val timerFlow =
    combine(mode, focusMinutes, totalSeconds, remainingSeconds, isRunning) {
      m,
      fMins,
      total,
      rem,
      running ->
      TimerInternalState(m, fMins, total, rem, running)
    }

  val uiState: StateFlow<PomodoroUiState> =
    combine(
        timerFlow,
        boundTaskId,
        repository.unfinishedTasks,
        repository.observeTodayFocusSessions(StudyRepository.todayDateKey()),
        lastCompletedMessage,
      ) { timer, taskId, unfinished, sessions, completedMsg ->
        val matchedTask = unfinished.firstOrNull { it.id == taskId }
        PomodoroUiState(
          mode = timer.mode,
          focusDurationMinutes = timer.focusMinutes,
          totalSeconds = timer.totalSeconds,
          remainingSeconds = timer.remainingSeconds,
          isRunning = timer.isRunning,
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
    lastCompletedMessage.value = null
  }

  fun selectFocusDuration(minutes: Int) {
    focusMinutes.value = minutes
    viewModelScope.launch { repository.setPomodoroFocusMinutes(minutes) }
    if (mode.value == PomodoroMode.FOCUS) {
      pauseTimer()
      totalSeconds.value = minutes * 60
      remainingSeconds.value = minutes * 60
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
    lastCompletedMessage.value = null
  }

  fun finishCurrentSessionNow() {
    pauseTimer()
    onTimerFinished()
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
    if (remainingSeconds.value <= 0) {
      remainingSeconds.value = totalSeconds.value
    }
    lastCompletedMessage.value = null
    isRunning.value = true
    timerJob?.cancel()

    val startElapsed = SystemClock.elapsedRealtime()
    val startRemaining = remainingSeconds.value

    timerJob =
      viewModelScope.launch {
        while (isRunning.value) {
          val elapsedSec = ((SystemClock.elapsedRealtime() - startElapsed) / 1000L).toInt()
          val nextRemaining = (startRemaining - elapsedSec).coerceAtLeast(0)
          remainingSeconds.value = nextRemaining
          if (nextRemaining <= 0) {
            isRunning.value = false
            onTimerFinished()
            break
          }
          delay(250L)
        }
      }
  }

  private fun pauseTimer() {
    isRunning.value = false
    timerJob?.cancel()
    timerJob = null
  }

  private fun onTimerFinished() {
    triggerCompletionVibration()
    val finishedMode = mode.value
    val durationMins = (totalSeconds.value / 60).coerceAtLeast(1)
    val currentBoundTask = uiState.value.boundTask

    viewModelScope.launch {
      repository.recordPomodoroSession(
        taskId = if (finishedMode == PomodoroMode.FOCUS) currentBoundTask?.id else null,
        taskTitleSnapshot =
          if (finishedMode == PomodoroMode.FOCUS) currentBoundTask?.title else null,
        mode = finishedMode,
        durationMinutes = durationMins,
      )
    }

    if (finishedMode == PomodoroMode.FOCUS) {
      val nextBreak =
        if ((uiState.value.todayFocusCount + 1) % 4 == 0) {
          PomodoroMode.LONG_BREAK
        } else {
          PomodoroMode.SHORT_BREAK
        }
      lastCompletedMessage.value =
        "完成 $durationMins 分鐘專注！已累計今日專注紀錄，建議切換至${nextBreak.label}。"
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
          vibrator.vibrate(VibrationEffect.createOneShot(250L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION")
          vibrator.vibrate(250L)
        }
      }
    }
  }

  private data class TimerInternalState(
    val mode: PomodoroMode,
    val focusMinutes: Int,
    val totalSeconds: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean,
  )
}
