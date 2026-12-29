package com.example.desktop

import com.example.data.model.PomodoroMode
import com.example.data.repository.StudyRepository
import com.example.ui.pomodoro.PomodoroControllerContract
import com.example.ui.pomodoro.PomodoroTimerSnapshot
import com.example.ui.pomodoro.RemotePomodoroSyncState
import com.example.ui.pomodoro.WhiteNoiseMode
import com.example.util.StudyFormatters
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class DesktopPomodoroController(
  private val repository: StudyRepository,
  private val audioPlayer: PomodoroAudioEngine = DesktopAudioPlayer(),
  private val onNotify: (title: String, message: String) -> Unit = { _, _ -> },
  private val nowMillisProvider: () -> Long = { System.currentTimeMillis() },
  dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : PomodoroControllerContract {

  private val scope = CoroutineScope(SupervisorJob() + dispatcher)

  private val _state = MutableStateFlow(PomodoroTimerSnapshot())
  override val state: StateFlow<PomodoroTimerSnapshot> = _state.asStateFlow()

  private var timerJob: Job? = null
  private var activeTargetEpochMs: Long = 0L
  private var overtimeAlertPosted: Boolean = false
  private var latestTodayFocusCount: Int = 0
  private var autoLongBreakCycle: Boolean = true
  private var sessionsBeforeLongBreak: Int = 4
  private var whiteNoiseMode: WhiteNoiseMode = WhiteNoiseMode.OFF
  private var whiteNoiseVolume: Float = 0.28f

  @Volatile private var remoteSyncListener: ((RemotePomodoroSyncState) -> Unit)? = null
  @Volatile private var suppressRemoteEmit: Boolean = false
  @Volatile private var lastRemoteMutationEpochMs: Long = 0L
  @Volatile private var taskSyncIdResolver: (suspend (Long?) -> String?)? = null

  fun setTaskSyncIdResolver(resolver: (suspend (Long?) -> String?)?) {
    taskSyncIdResolver = resolver
  }

  override fun setOnRemoteSyncListener(listener: ((RemotePomodoroSyncState) -> Unit)?) {
    remoteSyncListener = listener
  }

  override fun currentRemoteSyncState(): RemotePomodoroSyncState {
    val snapshot = _state.value
    val statusStr =
      when {
        snapshot.isRunning -> "RUNNING"
        snapshot.isActiveSession -> "PAUSED"
        else -> "IDLE"
      }
    return RemotePomodoroSyncState(
      status = statusStr,
      mode = snapshot.mode,
      targetEpochMillis = if (snapshot.isRunning) activeTargetEpochMs else 0L,
      remainingSeconds = snapshot.remainingSeconds,
      totalSeconds = snapshot.totalSeconds,
      elapsedSeconds = snapshot.elapsedSeconds,
      overtime = snapshot.isOvertime,
      ended = snapshot.isEnded,
      boundTaskSyncId = null,
      boundTaskTitle = snapshot.boundTaskTitle,
      updatedAtMillis = lastRemoteMutationEpochMs.takeIf { it > 0L } ?: nowMillisProvider(),
    )
  }

  private fun emitRemoteState() {
    if (suppressRemoteEmit) return
    val now = nowMillisProvider()
    lastRemoteMutationEpochMs = now
    val listener = remoteSyncListener ?: return
    val snapshot = _state.value
    val statusStr =
      when {
        snapshot.isRunning -> "RUNNING"
        snapshot.isActiveSession -> "PAUSED"
        else -> "IDLE"
      }
    val targetEpoch = if (snapshot.isRunning) activeTargetEpochMs else 0L
    val resolver = taskSyncIdResolver
    scope.launch(Dispatchers.IO) {
      val resolvedSyncId = runCatching { resolver?.invoke(snapshot.boundTaskId) }.getOrNull()
      listener.invoke(
        RemotePomodoroSyncState(
          status = statusStr,
          mode = snapshot.mode,
          targetEpochMillis = targetEpoch,
          remainingSeconds = snapshot.remainingSeconds,
          totalSeconds = snapshot.totalSeconds,
          elapsedSeconds = snapshot.elapsedSeconds,
          overtime = snapshot.isOvertime,
          ended = snapshot.isEnded,
          boundTaskSyncId = resolvedSyncId,
          boundTaskTitle = snapshot.boundTaskTitle,
          updatedAtMillis = now,
        )
      )
    }
  }

  override fun applyRemoteSyncState(remote: RemotePomodoroSyncState, resolvedTaskId: Long?) {
    if (remote.updatedAtMillis > 0L && remote.updatedAtMillis <= lastRemoteMutationEpochMs) return
    scope.launch {
      suppressRemoteEmit = true
      try {
        lastRemoteMutationEpochMs = remote.updatedAtMillis.coerceAtLeast(nowMillisProvider())
        timerJob?.cancel()
        timerJob = null
        val now = nowMillisProvider()
        when (remote.status) {
          "RUNNING" -> {
            val targetEpoch =
              if (remote.targetEpochMillis > 0L) remote.targetEpochMillis
              else now + remote.remainingSeconds * 1000L
            val remainingMs = targetEpoch - now
            val total = remote.totalSeconds.coerceAtLeast(1)
            val elapsed = ((total * 1000L - remainingMs) / 1000L).toInt().coerceAtLeast(0)
            val rem = total - elapsed
            activeTargetEpochMs = targetEpoch
            overtimeAlertPosted = rem <= 0
            _state.update {
              it.copy(
                mode = remote.mode,
                totalSeconds = total,
                remainingSeconds = rem,
                elapsedSeconds = elapsed,
                isRunning = true,
                isOvertime = remote.overtime || rem <= 0,
                isEnded = false,
                boundTaskId = resolvedTaskId,
                boundTaskTitle = remote.boundTaskTitle,
              )
            }
            timerJob =
              scope.launch {
                while (_state.value.isRunning) {
                  syncClockTick()
                  delay(250L)
                }
              }
          }
          "PAUSED" -> {
            activeTargetEpochMs = 0L
            audioPlayer.stop()
            _state.update {
              it.copy(
                mode = remote.mode,
                totalSeconds = remote.totalSeconds.coerceAtLeast(1),
                remainingSeconds = remote.remainingSeconds,
                elapsedSeconds = remote.elapsedSeconds.coerceAtLeast(0),
                isRunning = false,
                isOvertime = remote.overtime,
                isEnded = remote.ended,
                boundTaskId = resolvedTaskId,
                boundTaskTitle = remote.boundTaskTitle,
              )
            }
          }
          else -> {
            activeTargetEpochMs = 0L
            overtimeAlertPosted = false
            audioPlayer.stop()
            val current = _state.value
            val defaultTotal =
              when (remote.mode) {
                PomodoroMode.FOCUS -> current.focusDurationMinutes * 60
                PomodoroMode.SHORT_BREAK -> current.shortBreakMinutes * 60
                PomodoroMode.LONG_BREAK -> current.longBreakMinutes * 60
              }
            val total = remote.totalSeconds.takeIf { it > 0 } ?: defaultTotal
            _state.update {
              it.copy(
                mode = remote.mode,
                totalSeconds = total,
                remainingSeconds = total,
                elapsedSeconds = 0,
                isRunning = false,
                isOvertime = false,
                isEnded = remote.ended,
                boundTaskId = resolvedTaskId,
                boundTaskTitle = remote.boundTaskTitle,
              )
            }
          }
        }
      } finally {
        suppressRemoteEmit = false
      }
    }
  }

  init {
    scope.launch {
      repository.syncPreferences.collect { prefs ->
        val savedFocus = prefs.pomodoroFocusMinutes.coerceIn(1, 180)
        val savedShort = prefs.pomodoroShortBreakMinutes.coerceIn(1, 60)
        val savedLong = prefs.pomodoroLongBreakMinutes.coerceIn(1, 90)
        autoLongBreakCycle = prefs.pomodoroAutoLongBreakCycle
        sessionsBeforeLongBreak = prefs.pomodoroSessionsBeforeLongBreak.coerceIn(2, 8)
        whiteNoiseMode =
          runCatching { WhiteNoiseMode.valueOf(prefs.pomodoroWhiteNoiseMode) }
            .getOrDefault(WhiteNoiseMode.OFF)
        whiteNoiseVolume = prefs.pomodoroWhiteNoiseVolume.coerceIn(0.05f, 1f)

        audioPlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
        if (_state.value.isRunning && _state.value.mode == PomodoroMode.FOCUS && whiteNoiseMode != WhiteNoiseMode.OFF) {
          audioPlayer.start(whiteNoiseMode)
        } else {
          audioPlayer.stop()
        }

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

  override fun selectMode(newMode: PomodoroMode) {
    val current = _state.value
    if (newMode == current.mode || current.isActiveSession) return
    val targetMins =
      when (newMode) {
        PomodoroMode.FOCUS -> current.focusDurationMinutes
        PomodoroMode.SHORT_BREAK -> current.shortBreakMinutes
        PomodoroMode.LONG_BREAK -> current.longBreakMinutes
      }
    activeTargetEpochMs = 0L
    overtimeAlertPosted = false
    audioPlayer.stop()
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
        isEnded = false,
      )
    }
    emitRemoteState()
  }

  override fun selectFocusDuration(minutes: Int) {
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

  override fun updateDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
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

  override fun bindTask(taskId: Long?, taskTitle: String?) {
    _state.update { it.copy(boundTaskId = taskId, boundTaskTitle = taskTitle) }
    emitRemoteState()
  }

  override fun bindTaskById(taskId: Long?, taskTitle: String?) {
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
    emitRemoteState()
  }

  override fun syncBoundTaskTitle(taskId: Long?, resolvedTitle: String?) {
    val current = _state.value
    if (current.boundTaskId == taskId && current.boundTaskTitle != resolvedTitle) {
      _state.update { it.copy(boundTaskTitle = resolvedTitle) }
    }
  }

  override fun startOrPause() {
    if (_state.value.isRunning) {
      pauseTimer()
    } else {
      startTimer()
    }
  }

  override fun pauseForStrictFocus(): Boolean {
    val current = _state.value
    if (!current.isRunning || current.mode != PomodoroMode.FOCUS) return false
    pauseTimer()
    _state.update {
      it.copy(lastCompletedMessage = "嚴格專注已暫停計時：視窗離開前景時為確保專注已自動暫停。")
    }
    return true
  }

  override fun resetTimer() {
    pauseTimer()
    val total = _state.value.totalSeconds
    overtimeAlertPosted = false
    activeTargetEpochMs = 0L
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
    emitRemoteState()
  }

  override fun finishCurrentSessionNow() {
    if (_state.value.isRunning && activeTargetEpochMs != 0L) {
      syncClockTick()
    }
    val finishedSnapshot = _state.value
    val actualSec = finishedSnapshot.elapsedSeconds.coerceAtLeast(1)
    pauseTimer()
    activeTargetEpochMs = 0L
    overtimeAlertPosted = false
    recordAndAdvance(finishedSnapshot = finishedSnapshot, actualSec = actualSec)
  }

  override fun completeBoundTask() {
    val taskId = _state.value.boundTaskId ?: return
    scope.launch {
      val spawned = repository.toggleTaskCompletedAndSpawnNext(taskId, true)
      val msg =
        if (spawned != null) {
          "已將綁定任務標記為完成，並自動產生下一期「${spawned.title}」！"
        } else {
          "已將綁定任務標記為完成！"
        }
      _state.update {
        it.copy(
          boundTaskId = null,
          boundTaskTitle = null,
          lastCompletedMessage = msg,
        )
      }
    }
  }

  override fun dismissCompletedMessage() {
    _state.update { it.copy(lastCompletedMessage = null) }
  }

  override fun reshowLiveNotification() {
    _state.update { it.copy(isLiveNotificationDismissed = false) }
  }

  override fun setWhiteNoiseMode(mode: WhiteNoiseMode) {
    whiteNoiseMode = mode
    scope.launch { repository.setPomodoroWhiteNoiseMode(mode.name) }
    audioPlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    if (_state.value.isRunning && _state.value.mode == PomodoroMode.FOCUS && mode != WhiteNoiseMode.OFF) {
      audioPlayer.start(mode)
    } else {
      audioPlayer.stop()
    }
  }

  override fun setWhiteNoiseVolume(volume: Float) {
    val safe = volume.coerceIn(0.05f, 1f)
    whiteNoiseVolume = safe
    audioPlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    scope.launch { repository.setPomodoroWhiteNoiseVolume(safe) }
  }

  override fun setCycleSettings(autoCycle: Boolean, sessionsCount: Int) {
    val safeCount = sessionsCount.coerceIn(2, 8)
    autoLongBreakCycle = autoCycle
    sessionsBeforeLongBreak = safeCount
    scope.launch { repository.setPomodoroCycleSettings(autoCycle, safeCount) }
  }

  override fun setDndReminderEnabled(enabled: Boolean) {
    scope.launch { repository.setPomodoroDndReminderEnabled(enabled) }
  }

  /** Public tick entry point so unit tests can drive clock progression deterministically. */
  fun syncClockTick() {
    val current = _state.value
    if (!current.isRunning || activeTargetEpochMs == 0L) return

    val now = nowMillisProvider()
    val remainingMs = activeTargetEpochMs - now
    val targetTotal = current.totalSeconds.coerceAtLeast(1)
    val elapsedMs = (targetTotal * 1000L - remainingMs).coerceAtLeast(0L)
    val tickElapsed = (elapsedMs / 1000L).toInt()
    val rem = targetTotal - tickElapsed
    val enteredOvertimeNow = rem <= 0 && !overtimeAlertPosted
    val nextOvertime = current.isOvertime || rem <= 0

    if (tickElapsed != current.elapsedSeconds ||
      rem != current.remainingSeconds ||
      nextOvertime != current.isOvertime
    ) {
      _state.update {
        it.copy(
          elapsedSeconds = tickElapsed,
          remainingSeconds = rem,
          isOvertime = nextOvertime,
        )
      }
    }

    if (_state.value.mode == PomodoroMode.FOCUS && whiteNoiseMode != WhiteNoiseMode.OFF) {
      audioPlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    }

    if (enteredOvertimeNow) {
      overtimeAlertPosted = true
      audioPlayer.playCompletionChime()
      val label = current.mode.label
      val taskPart = current.boundTaskTitle?.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
      onNotify("學程規劃 · ${label}時間到", "目標時長已達成$taskPart，可立即結算或繼續超時專注。")
    }
  }

  fun dispose() {
    timerJob?.cancel()
    timerJob = null
    audioPlayer.release()
    scope.cancel()
  }

  private fun startTimer() {
    val before = _state.value
    if (before.remainingSeconds <= 0 && !before.isOvertime) {
      _state.update {
        it.copy(remainingSeconds = it.totalSeconds, elapsedSeconds = 0, isOvertime = false)
      }
    }
    if (_state.value.elapsedSeconds == 0) {
      overtimeAlertPosted = false
    }

    val remainingMs = _state.value.remainingSeconds * 1000L
    activeTargetEpochMs = nowMillisProvider() + remainingMs

    _state.update {
      it.copy(
        isRunning = true,
        lastCompletedMessage = null,
        isLiveNotificationDismissed = false,
        isEnded = false,
      )
    }

    audioPlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    if (_state.value.mode == PomodoroMode.FOCUS && whiteNoiseMode != WhiteNoiseMode.OFF) {
      audioPlayer.start(whiteNoiseMode)
    } else {
      audioPlayer.stop()
    }

    if (timerJob?.isActive != true) {
      timerJob =
        scope.launch {
          while (_state.value.isRunning) {
            syncClockTick()
            delay(250L)
          }
        }
    }
    emitRemoteState()
  }

  private fun pauseTimer() {
    if (_state.value.isRunning && activeTargetEpochMs != 0L) {
      syncClockTick()
    }
    timerJob?.cancel()
    timerJob = null
    activeTargetEpochMs = 0L
    audioPlayer.stop()
    _state.update { it.copy(isRunning = false) }
    emitRemoteState()
  }

  private fun recordAndAdvance(finishedSnapshot: PomodoroTimerSnapshot, actualSec: Int) {
    audioPlayer.stop()
    audioPlayer.playCompletionChime()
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
        if (autoLongBreakCycle &&
          (latestTodayFocusCount + 1) % sessionsBeforeLongBreak.coerceIn(2, 8) == 0
        ) {
          PomodoroMode.LONG_BREAK
        } else {
          PomodoroMode.SHORT_BREAK
        }
      val nextMins =
        if (nextBreak == PomodoroMode.LONG_BREAK) finishedSnapshot.longBreakMinutes
        else finishedSnapshot.shortBreakMinutes
      val message = "已紀錄實際專注 $actualText$devText，建議切換至${nextBreak.label}。"
      _state.update {
        it.copy(
          mode = nextBreak,
          totalSeconds = nextMins * 60,
          remainingSeconds = nextMins * 60,
          elapsedSeconds = 0,
          isRunning = false,
          isOvertime = false,
          isLiveNotificationDismissed = false,
          isEnded = true,
          lastCompletedMessage = message,
        )
      }
      onNotify("學程規劃 · 專注完成", message)
    } else {
      val focusMins = finishedSnapshot.focusDurationMinutes
      val message = "${finishedMode.label}已結束（實際 $actualText$devText），準備好開始下一輪專注吧！"
      _state.update {
        it.copy(
          mode = PomodoroMode.FOCUS,
          totalSeconds = focusMins * 60,
          remainingSeconds = focusMins * 60,
          elapsedSeconds = 0,
          isRunning = false,
          isOvertime = false,
          isLiveNotificationDismissed = false,
          isEnded = true,
          lastCompletedMessage = message,
        )
      }
      onNotify("學程規劃 · 休息結束", message)
    }
    emitRemoteState()
  }

  private fun effectiveWhiteNoiseVolume(snapshot: PomodoroTimerSnapshot): Float {
    return if (
      snapshot.mode == PomodoroMode.FOCUS &&
      snapshot.isRunning &&
      !snapshot.isOvertime &&
      snapshot.remainingSeconds in 1..5
    ) {
      (whiteNoiseVolume * (snapshot.remainingSeconds / 5f)).coerceIn(0f, 1f)
    } else {
      whiteNoiseVolume
    }
  }
}
