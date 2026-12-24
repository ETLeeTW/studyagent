package com.example.ui.pomodoro

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.DistractionReason
import com.example.data.model.PomodoroMode
import com.example.data.model.SyncPreferencesState
import com.example.data.repository.StudyRepository
import com.example.domain.FocusGoalCalculator
import com.example.domain.FocusGoalSummary
import com.example.domain.NotesChecklistCodec
import com.example.domain.SessionDeviationSummary
import com.example.domain.breakOnly
import com.example.domain.focusOnly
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
  val allTasks: List<StudyTaskEntity> = emptyList(),
  val categoriesByKey: Map<String, TaskCategoryEntity> = emptyMap(),
  val todayFocusCount: Int = 0,
  val todayActualFocusSeconds: Int = 0,
  val todayDeviationSeconds: Int = 0,
  val todayFocusMinutes: Int = 0,
  val todayFocusDeviation: SessionDeviationSummary = SessionDeviationSummary(),
  val todayBreakDeviation: SessionDeviationSummary = SessionDeviationSummary(),
  val focusGoalSummary: FocusGoalSummary = FocusGoalSummary(),
  val todaySessions: List<PomodoroSessionEntity> = emptyList(),
  val todayBreakSessions: List<PomodoroSessionEntity> = emptyList(),
  val lastCompletedMessage: String? = null,
  val isLiveNotificationDismissed: Boolean = false,
  val autoLongBreakCycle: Boolean = true,
  val sessionsBeforeLongBreak: Int = 4,
  val whiteNoiseMode: WhiteNoiseMode = WhiteNoiseMode.OFF,
  val whiteNoiseVolume: Float = 0.28f,
  val boundTaskCompletedPomodoros: Int = 0,
  val dndReminderEnabled: Boolean = false,
  val keepScreenOn: Boolean = true,
  val strictFocusEnabled: Boolean = false,
  val selectedFocusCourseName: String? = null,
  val todayDistractionCount: Int = 0,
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

  val liveState: PomodoroLiveState
    get() =
      when {
        isOvertime -> PomodoroLiveState.OVERTIME
        !hasRecordedProgress && lastCompletedMessage != null -> PomodoroLiveState.ENDED
        !isRunning && elapsedSeconds > 0 -> PomodoroLiveState.PAUSED
        isRunning &&
          remainingSeconds in 1..PomodoroNotificationHelper.endingSoonThresholdSeconds(totalSeconds) ->
          PomodoroLiveState.ENDING_SOON
        else -> PomodoroLiveState.NORMAL
      }

  val isEndingSoon: Boolean
    get() = liveState == PomodoroLiveState.ENDING_SOON

  val liveChipText: String
    get() =
      PomodoroNotificationHelper.formatChipText(
        state =
          PomodoroTimerSnapshot(
            mode = mode,
            totalSeconds = totalSeconds,
            remainingSeconds = remainingSeconds,
            elapsedSeconds = elapsedSeconds,
            isRunning = isRunning,
            isOvertime = isOvertime,
            isEnded = liveState == PomodoroLiveState.ENDED,
          ),
        liveState = liveState,
      )
}

class PomodoroViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as StudyPlannerApplication
  private val repository = app.repository
  private val controller = app.pomodoroController

  private val selectedFocusCourseFlow = MutableStateFlow<String?>(null)

  private val taskCatalogFlow =
    combine(repository.activeTasks, repository.allCategories) { activeTasks, categories ->
      activeTasks to categories
    }

  private val sessionCatalogFlow =
    combine(
      repository.observeTodayAllSessions(StudyRepository.todayDateKey()),
      repository.allPomodoroSessions,
    ) { allTodaySessions, allSessions ->
      allTodaySessions to allSessions
    }

  private val focusExtrasFlow =
    combine(
      repository.syncPreferences,
      selectedFocusCourseFlow,
      repository.allDistractionLogs,
    ) { prefs, focusCourse, distractions ->
      Triple(prefs, focusCourse, distractions)
    }

  val uiState: StateFlow<PomodoroUiState> =
    combine(
        controller.state,
        taskCatalogFlow,
        sessionCatalogFlow,
        focusExtrasFlow,
      ) { snapshot, taskCatalog, sessionCatalog, extras ->
        val (allActiveTasks, categories) = taskCatalog
        val (allTodaySessions, allSessions) = sessionCatalog
        val (prefs, focusCourse, allDistractions) = extras

        val unfinished = allActiveTasks.filter { !it.isCompleted }
        val matchedTask = unfinished.firstOrNull { it.id == snapshot.boundTaskId }
        if (matchedTask != null && snapshot.boundTaskTitle != matchedTask.title) {
          controller.syncBoundTaskTitle(matchedTask.id, matchedTask.title)
        }
        val categoriesByKey = categories.associateBy { it.categoryKey }
        val focusSessions = allTodaySessions.focusOnly()
        val breakSessions = allTodaySessions.breakOnly()
        val focusSummary = SessionDeviationSummary.fromSessions(focusSessions)
        val breakSummary = SessionDeviationSummary.fromSessions(breakSessions)
        val goalSummary =
          FocusGoalCalculator.compute(
            sessions = allSessions,
            dailyGoalMinutes = prefs.dailyFocusGoalMinutes,
            weeklyGoalMinutes = prefs.weeklyFocusGoalMinutes,
          )
        val completedForBound =
          if (matchedTask != null) {
            allSessions.count { it.mode == PomodoroMode.FOCUS && it.taskId == matchedTask.id }
          } else {
            0
          }
        val todayKey = StudyRepository.todayDateKey()
        val todayDistractions = allDistractions.count { it.dateKey == todayKey }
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
          categoriesByKey = categoriesByKey,
          todayFocusCount = focusSummary.sessionCount,
          todayActualFocusSeconds = focusSummary.totalActualSeconds,
          todayDeviationSeconds = focusSummary.totalDeviationSeconds,
          todayFocusMinutes = focusSummary.totalActualSeconds / 60,
          todayFocusDeviation = focusSummary,
          todayBreakDeviation = breakSummary,
          focusGoalSummary = goalSummary,
          todaySessions = focusSessions,
          todayBreakSessions = breakSessions,
          lastCompletedMessage = snapshot.lastCompletedMessage,
          isLiveNotificationDismissed = snapshot.isLiveNotificationDismissed,
          autoLongBreakCycle = prefs.pomodoroAutoLongBreakCycle,
          sessionsBeforeLongBreak = prefs.pomodoroSessionsBeforeLongBreak,
          whiteNoiseMode =
            runCatching { WhiteNoiseMode.valueOf(prefs.pomodoroWhiteNoiseMode) }
              .getOrDefault(WhiteNoiseMode.OFF),
          whiteNoiseVolume = prefs.pomodoroWhiteNoiseVolume.coerceIn(0.05f, 1f),
          boundTaskCompletedPomodoros = completedForBound,
          dndReminderEnabled = prefs.pomodoroDndReminderEnabled,
          keepScreenOn = prefs.pomodoroKeepScreenOn,
          strictFocusEnabled = prefs.pomodoroStrictFocusEnabled,
          selectedFocusCourseName = if (matchedTask == null) focusCourse else null,
          todayDistractionCount = todayDistractions,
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

  fun setWhiteNoiseMode(mode: WhiteNoiseMode) {
    controller.setWhiteNoiseMode(mode)
  }

  fun setWhiteNoiseVolume(volume: Float) {
    controller.setWhiteNoiseVolume(volume)
  }

  fun toggleBoundTaskChecklistItem(itemIndex: Int) {
    val task = uiState.value.boundTask ?: return
    val updatedNotes = NotesChecklistCodec.toggleItemAt(task.notes, itemIndex)
    if (updatedNotes != task.notes) {
      viewModelScope.launch {
        repository.saveTask(task.copy(notes = updatedNotes))
      }
    }
  }

  fun setCycleSettings(autoCycle: Boolean, sessionsCount: Int) {
    controller.setCycleSettings(autoCycle, sessionsCount)
  }

  fun setDndReminderEnabled(enabled: Boolean) {
    controller.setDndReminderEnabled(enabled)
  }

  fun setKeepScreenOn(enabled: Boolean) {
    viewModelScope.launch { repository.setPomodoroKeepScreenOn(enabled) }
  }

  fun setStrictFocusEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.setPomodoroStrictFocusEnabled(enabled) }
  }

  fun pauseForStrictFocusIfNeeded() {
    if (uiState.value.strictFocusEnabled) {
      controller.pauseForStrictFocus()
    }
  }

  fun updateDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    controller.updateDurations(focusMinutes, shortBreakMinutes, longBreakMinutes)
  }

  fun updateFocusGoals(dailyMinutes: Int, weeklyMinutes: Int) {
    viewModelScope.launch { repository.setFocusGoals(dailyMinutes, weeklyMinutes) }
  }

  fun bindTask(task: StudyTaskEntity?) {
    if (task != null) {
      selectedFocusCourseFlow.value = null
    }
    controller.bindTask(task?.id, task?.title)
  }

  fun bindTaskById(taskId: Long?) {
    if (taskId != null) {
      selectedFocusCourseFlow.value = null
    }
    controller.bindTaskById(taskId)
  }

  fun preselectCourseForFocus(courseName: String) {
    val clean = courseName.trim()
    selectedFocusCourseFlow.value = clean.ifBlank { null }
    if (!uiState.value.hasRecordedProgress) {
      controller.bindTask(null, clean.ifBlank { null })
      controller.selectMode(PomodoroMode.FOCUS)
    }
  }

  fun logDistraction(reason: DistractionReason, note: String = "") {
    val current = uiState.value
    val boundTask = current.boundTask
    val courseName =
      boundTask?.courseName?.takeIf { it.isNotBlank() } ?: current.selectedFocusCourseName.orEmpty()
    viewModelScope.launch {
      repository.logDistraction(
        reason = reason,
        taskId = boundTask?.id,
        taskTitleSnapshot = boundTask?.title.orEmpty(),
        courseName = courseName,
        note = note,
      )
    }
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
