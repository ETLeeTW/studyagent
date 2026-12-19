package com.example.ui.pomodoro

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.repository.StudyRepository
import com.example.domain.SessionDeviationSummary
import com.example.domain.breakOnly
import com.example.domain.focusOnly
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
  val allTasks: List<StudyTaskEntity> = emptyList(),
  val todayFocusCount: Int = 0,
  val todayActualFocusSeconds: Int = 0,
  val todayDeviationSeconds: Int = 0,
  val todayFocusMinutes: Int = 0,
  val todayFocusDeviation: SessionDeviationSummary = SessionDeviationSummary(),
  val todayBreakDeviation: SessionDeviationSummary = SessionDeviationSummary(),
  val todaySessions: List<PomodoroSessionEntity> = emptyList(),
  val todayBreakSessions: List<PomodoroSessionEntity> = emptyList(),
  val lastCompletedMessage: String? = null,
  val isLiveNotificationDismissed: Boolean = false,
) {
  val progress: Float
    get() =
      when {
        isOvertime -> 1f
        totalSeconds <= 0 -> 0f
        else -> (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
      }

  val overtimeSeconds: Int
    get() = if (remainingSeconds < 0) -remainingSeconds else 0

  val hasRecordedProgress: Boolean
    get() = isRunning || elapsedSeconds > 0
}

class PomodoroViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as StudyPlannerApplication
  private val repository = app.repository
  private val controller = app.pomodoroController

  val uiState: StateFlow<PomodoroUiState> =
    combine(
        controller.state,
        repository.activeTasks,
        repository.observeTodayAllSessions(StudyRepository.todayDateKey()),
      ) { snapshot, allActiveTasks, allTodaySessions ->
        val unfinished = allActiveTasks.filter { !it.isCompleted }
        val matchedTask = unfinished.firstOrNull { it.id == snapshot.boundTaskId }
        if (matchedTask != null && snapshot.boundTaskTitle != matchedTask.title) {
          controller.syncBoundTaskTitle(matchedTask.id, matchedTask.title)
        }
        val focusSessions = allTodaySessions.focusOnly()
        val breakSessions = allTodaySessions.breakOnly()
        val focusSummary = SessionDeviationSummary.fromSessions(focusSessions)
        val breakSummary = SessionDeviationSummary.fromSessions(breakSessions)
        PomodoroUiState(
          mode = snapshot.mode,
          focusDurationMinutes = snapshot.focusDurationMinutes,
          shortBreakMinutes = snapshot.shortBreakMinutes,
          longBreakMinutes = snapshot.longBreakMinutes,
          totalSeconds = snapshot.totalSeconds,
          remainingSeconds = snapshot.remainingSeconds,
          elapsedSeconds = snapshot.elapsedSeconds,
          isRunning = snapshot.isRunning,
          isOvertime = snapshot.isOvertime,
          boundTask = matchedTask,
          unfinishedTasks = unfinished,
          allTasks = allActiveTasks,
          todayFocusCount = focusSummary.sessionCount,
          todayActualFocusSeconds = focusSummary.totalActualSeconds,
          todayDeviationSeconds = focusSummary.totalDeviationSeconds,
          todayFocusMinutes = focusSummary.totalActualSeconds / 60,
          todayFocusDeviation = focusSummary,
          todayBreakDeviation = breakSummary,
          todaySessions = focusSessions,
          todayBreakSessions = breakSessions,
          lastCompletedMessage = snapshot.lastCompletedMessage,
          isLiveNotificationDismissed = snapshot.isLiveNotificationDismissed,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PomodoroUiState(),
      )

  fun selectMode(newMode: PomodoroMode) {
    controller.selectMode(newMode)
  }

  fun selectFocusDuration(minutes: Int) {
    controller.selectFocusDuration(minutes)
  }

  fun bindTask(task: StudyTaskEntity?) {
    controller.bindTask(task?.id, task?.title)
  }

  fun bindTaskById(taskId: Long?) {
    controller.bindTaskById(taskId)
  }

  fun startOrPause() {
    controller.startOrPause()
  }

  fun resetTimer() {
    controller.resetTimer()
  }

  fun finishCurrentSessionNow() {
    controller.finishCurrentSessionNow()
  }

  fun completeBoundTask() {
    controller.completeBoundTask()
  }

  fun dismissCompletedMessage() {
    controller.dismissCompletedMessage()
  }

  fun reshowLiveNotification() {
    controller.reshowLiveNotification()
  }

  fun reassignSessionTask(sessionId: Long, task: StudyTaskEntity?) {
    viewModelScope.launch {
      repository.reassignPomodoroSessionTask(
        sessionId = sessionId,
        taskId = task?.id,
        taskTitleSnapshot = task?.title,
      )
    }
  }
}
