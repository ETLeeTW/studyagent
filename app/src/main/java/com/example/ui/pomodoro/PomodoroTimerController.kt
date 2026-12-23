package com.example.ui.pomodoro

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.model.PomodoroMode
import com.example.data.repository.StudyRepository
import com.example.util.StudyFormatters
import com.example.widget.StudyPlannerWidgetUpdater
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlinx.coroutines.withContext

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
  private val stateStore: PomodoroTimerStateStore = PomodoroTimerStateStore(appContext),
  private val alarmScheduler: PomodoroAlarmScheduler = PomodoroAlarmScheduler(appContext),
  private val elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() },
  private val epochMillisProvider: () -> Long = { System.currentTimeMillis() },
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _state = MutableStateFlow(PomodoroTimerSnapshot())
  val state: StateFlow<PomodoroTimerSnapshot> = _state.asStateFlow()

  private var timerJob: Job? = null
  private var latestTodayFocusCount: Int = 0
  private val whiteNoisePlayer = PomodoroWhiteNoisePlayer()
  private var autoLongBreakCycle: Boolean = true
  private var sessionsBeforeLongBreak: Int = 4
  private var whiteNoiseMode: WhiteNoiseMode = WhiteNoiseMode.OFF
  private var whiteNoiseVolume: Float = 0.28f
  private var dndReminderEnabled: Boolean = false

  private val initialRestoreDeferred = CompletableDeferred<Unit>()
  private var mutationVersion: Long = 0L

  private var activeTargetElapsedRealtimeMs: Long = 0L
  private var activeTargetEpochMs: Long = 0L
  private var overtimeAlertPosted: Boolean = false

  private val persistLock = Any()
  private var pendingPersistState: PersistedPomodoroState? = null
  private var isPersistLoopRunning: Boolean = false
  private var persistLoopJob: Job? = null

  init {
    scope.launch {
      try {
        restoreFromPersistenceInternal(forceWallClockRebase = false, skipIfUserMutated = true)
      } finally {
        if (!initialRestoreDeferred.isCompleted) {
          initialRestoreDeferred.complete(Unit)
        }
      }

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
        dndReminderEnabled = prefs.pomodoroDndReminderEnabled
        if (dndReminderEnabled && _state.value.isRunning && _state.value.mode == PomodoroMode.FOCUS) {
          PomodoroDndHelper.enableFocusDnd(appContext)
        } else {
          PomodoroDndHelper.restoreDndIfNeeded(appContext)
        }
        whiteNoisePlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
        if (_state.value.isRunning && _state.value.mode == PomodoroMode.FOCUS) {
          whiteNoisePlayer.start(whiteNoiseMode)
        } else {
          whiteNoisePlayer.stop()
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

  internal fun disposeForTest() {
    whiteNoisePlayer.release()
    timerJob?.cancel()
    timerJob = null
    scope.coroutineContext[Job]?.cancel()
  }

  fun isInitialRestoreComplete(): Boolean = initialRestoreDeferred.isCompleted

  suspend fun awaitInitialRestore() {
    initialRestoreDeferred.await()
  }

  fun hasPendingPersistence(): Boolean =
    synchronized(persistLock) { isPersistLoopRunning || pendingPersistState != null }

  suspend fun flushPersistence() {
    while (true) {
      val job = synchronized(persistLock) { persistLoopJob } ?: break
      job.join()
      val hasMore = synchronized(persistLock) { isPersistLoopRunning || pendingPersistState != null }
      if (!hasMore) break
    }
  }

  suspend fun restoreAndResumeIfNeeded(forceWallClockRebase: Boolean = false) {
    awaitInitialRestore()
    val current = _state.value
    if (current.isRunning && activeTargetElapsedRealtimeMs != 0L) {
      if (forceWallClockRebase && activeTargetEpochMs > 0L) {
        val nowElapsed = elapsedRealtimeProvider()
        val nowEpoch = epochMillisProvider()
        val remainingMs = activeTargetEpochMs - nowEpoch
        activeTargetElapsedRealtimeMs = nowElapsed + remainingMs
        persistCurrentState(nowElapsed = nowElapsed)
      }
      syncRunningClockTick()
      ensureTimerLoopRunning()
      val remainingMs = activeTargetElapsedRealtimeMs - elapsedRealtimeProvider()
      if (remainingMs > 0L) {
        alarmScheduler.scheduleExpiry(activeTargetElapsedRealtimeMs)
      } else {
        alarmScheduler.cancel()
      }
      if (!_state.value.isLiveNotificationDismissed) {
        syncLiveService()
      }
    } else if (current.isActiveSession) {
      if (!current.isLiveNotificationDismissed) {
        syncLiveService()
      }
    } else if (mutationVersion == 0L) {
      restoreFromPersistenceInternal(
        forceWallClockRebase = forceWallClockRebase,
        skipIfUserMutated = true,
      )
    }
  }

  fun selectMode(newMode: PomodoroMode) {
    val current = _state.value
    if (newMode == current.mode || current.isActiveSession) {
      return
    }
    mutationVersion++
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
    activeTargetElapsedRealtimeMs = 0L
    activeTargetEpochMs = 0L
    overtimeAlertPosted = false
    alarmScheduler.cancel()
    PomodoroDndHelper.restoreDndIfNeeded(appContext)
    persistCurrentState()
    stopLiveService()
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  fun selectFocusDuration(minutes: Int) {
    val safeMinutes = minutes.coerceIn(1, 180)
    mutationVersion++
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
      persistCurrentState()
    } else {
      _state.update { it.copy(focusDurationMinutes = safeMinutes) }
      if (current.isActiveSession) {
        persistCurrentState()
      }
    }
  }

  fun updateDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    val safeFocus = focusMinutes.coerceIn(1, 180)
    val safeShort = shortBreakMinutes.coerceIn(1, 60)
    val safeLong = longBreakMinutes.coerceIn(1, 90)
    mutationVersion++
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
    persistCurrentState()
  }

  fun bindTask(taskId: Long?, taskTitle: String?) {
    mutationVersion++
    _state.update { it.copy(boundTaskId = taskId, boundTaskTitle = taskTitle) }
    persistCurrentState()
  }

  fun bindTaskById(taskId: Long?, taskTitle: String? = null) {
    val current = _state.value
    if (current.mode != PomodoroMode.FOCUS && !current.isActiveSession) {
      selectMode(PomodoroMode.FOCUS)
    }
    mutationVersion++
    _state.update {
      it.copy(
        boundTaskId = taskId,
        boundTaskTitle = taskTitle ?: if (taskId == it.boundTaskId) it.boundTaskTitle else null,
      )
    }
    persistCurrentState()
  }

  fun syncBoundTaskTitle(taskId: Long?, resolvedTitle: String?) {
    val current = _state.value
    if (current.boundTaskId == taskId && current.boundTaskTitle != resolvedTitle) {
      _state.update { it.copy(boundTaskTitle = resolvedTitle) }
      if (current.isActiveSession) {
        persistCurrentState()
      }
    }
  }

  fun startOrPause() {
    if (_state.value.isRunning) {
      pauseTimer(keepService = true)
    } else {
      startTimer()
    }
  }

  fun pauseForStrictFocus(): Boolean {
    val current = _state.value
    if (!current.isRunning || current.mode != PomodoroMode.FOCUS) return false
    pauseTimer(keepService = true)
    _state.update {
      it.copy(lastCompletedMessage = "嚴格專注已暫停計時：離開頁面時為確保專注已自動暫停。")
    }
    return true
  }

  fun resetTimer() {
    mutationVersion++
    pauseTimer(keepService = false, persistAfterPause = false)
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
    activeTargetElapsedRealtimeMs = 0L
    activeTargetEpochMs = 0L
    overtimeAlertPosted = false
    alarmScheduler.cancel()
    PomodoroDndHelper.restoreDndIfNeeded(appContext)
    persistCurrentState()
    stopLiveService()
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  fun finishCurrentSessionNow() {
    mutationVersion++
    if (_state.value.isRunning && activeTargetElapsedRealtimeMs != 0L) {
      syncRunningClockTick(allowPersist = false)
    }
    val current = _state.value
    val actualSec = current.elapsedSeconds.coerceAtLeast(1)
    pauseTimer(keepService = false, persistAfterPause = false)
    PomodoroNotificationHelper.cancelOvertimeAlert(appContext)
    PomodoroDndHelper.restoreDndIfNeeded(appContext)
    stopLiveService()
    PomodoroNotificationHelper.postEndedNotification(appContext, current, actualSec)
    recordAndAdvance(finishedSnapshot = current, actualSec = actualSec)
    activeTargetElapsedRealtimeMs = 0L
    activeTargetEpochMs = 0L
    overtimeAlertPosted = false
    alarmScheduler.cancel()
    persistCurrentState()
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  fun completeBoundTask() {
    mutationVersion++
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
      persistCurrentState()
    }
  }

  fun dismissCompletedMessage() {
    _state.update { it.copy(lastCompletedMessage = null) }
  }

  fun markLiveNotificationDismissed() {
    mutationVersion++
    _state.update { it.copy(isLiveNotificationDismissed = true) }
    if (_state.value.isActiveSession) {
      persistCurrentState()
    }
  }

  fun reshowLiveNotification() {
    mutationVersion++
    _state.update { it.copy(isLiveNotificationDismissed = false) }
    if (_state.value.isActiveSession) {
      persistCurrentState()
      syncLiveService()
    }
  }

  private fun startTimer() {
    mutationVersion++
    PomodoroNotificationHelper.cancelEndedNotification(appContext)
    val before = _state.value
    if (before.remainingSeconds <= 0 && !before.isOvertime) {
      _state.update {
        it.copy(remainingSeconds = it.totalSeconds, elapsedSeconds = 0, isOvertime = false)
      }
    }
    if (_state.value.elapsedSeconds == 0) {
      overtimeAlertPosted = false
    }

    val nowElapsed = elapsedRealtimeProvider()
    val nowEpoch = epochMillisProvider()
    val remainingMs = _state.value.remainingSeconds * 1000L
    activeTargetElapsedRealtimeMs = nowElapsed + remainingMs
    activeTargetEpochMs = nowEpoch + remainingMs

    _state.update {
      it.copy(
        isRunning = true,
        lastCompletedMessage = null,
        isLiveNotificationDismissed = false,
        isEnded = false,
      )
    }
    persistCurrentState(nowElapsed = nowElapsed)

    if (remainingMs > 0L) {
      alarmScheduler.scheduleExpiry(activeTargetElapsedRealtimeMs)
    } else {
      alarmScheduler.cancel()
    }

    whiteNoisePlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    if (_state.value.mode == PomodoroMode.FOCUS && whiteNoiseMode != WhiteNoiseMode.OFF) {
      whiteNoisePlayer.start(whiteNoiseMode)
    } else {
      whiteNoisePlayer.stop()
    }
    if (_state.value.mode == PomodoroMode.FOCUS && dndReminderEnabled) {
      PomodoroDndHelper.enableFocusDnd(appContext)
    } else {
      PomodoroDndHelper.restoreDndIfNeeded(appContext)
    }
    syncLiveService()
    ensureTimerLoopRunning()
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  private fun ensureTimerLoopRunning() {
    if (timerJob?.isActive == true) return
    timerJob =
      scope.launch {
        while (_state.value.isRunning) {
          syncRunningClockTick()
          delay(250L)
        }
      }
  }

  private fun syncRunningClockTick(allowPersist: Boolean = true) {
    val current = _state.value
    if (!current.isRunning || activeTargetElapsedRealtimeMs == 0L) return

    val nowElapsed = elapsedRealtimeProvider()
    val remainingMs = activeTargetElapsedRealtimeMs - nowElapsed
    val targetTotal = current.totalSeconds.coerceAtLeast(1)
    val elapsedMs = (targetTotal * 1000L - remainingMs).coerceAtLeast(0L)
    val tickElapsed = (elapsedMs / 1000L).toInt()
    val rem = targetTotal - tickElapsed
    val enteredOvertimeNow = rem <= 0 && !overtimeAlertPosted
    val nextOvertime = current.isOvertime || rem <= 0

    if (tickElapsed != current.elapsedSeconds ||
        rem != current.remainingSeconds ||
        nextOvertime != current.isOvertime ||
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

    if (_state.value.mode == PomodoroMode.FOCUS && whiteNoiseMode != WhiteNoiseMode.OFF) {
      whiteNoisePlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    }

    if (enteredOvertimeNow) {
      overtimeAlertPosted = true
      alarmScheduler.cancel()
      if (allowPersist) {
        persistCurrentState(nowElapsed = nowElapsed)
      }
      triggerVibration()
      PomodoroNotificationHelper.postOvertimeAlert(appContext, _state.value)
    }
  }

  private fun pauseTimer(keepService: Boolean, persistAfterPause: Boolean = true) {
    if (keepService && _state.value.isRunning && activeTargetElapsedRealtimeMs != 0L) {
      syncRunningClockTick(allowPersist = false)
    }
    mutationVersion++
    timerJob?.cancel()
    timerJob = null
    alarmScheduler.cancel()
    activeTargetElapsedRealtimeMs = 0L
    activeTargetEpochMs = 0L
    whiteNoisePlayer.stop()
    PomodoroDndHelper.restoreDndIfNeeded(appContext)
    _state.update { it.copy(isRunning = false) }
    if (persistAfterPause) {
      persistCurrentState()
    }
    if (keepService && _state.value.isActiveSession && !_state.value.isLiveNotificationDismissed) {
      syncLiveService()
    }
    StudyPlannerWidgetUpdater.requestUpdate(appContext)
  }

  private suspend fun restoreFromPersistenceInternal(
    forceWallClockRebase: Boolean,
    skipIfUserMutated: Boolean,
  ) {
    val versionAtStart = mutationVersion
    val persisted = withContext(ioDispatcher) { runCatching { stateStore.readSnapshot() }.getOrNull() }
      ?: return

    if (skipIfUserMutated && mutationVersion != versionAtStart) {
      return
    }

    val nowElapsed = elapsedRealtimeProvider()
    val nowEpoch = epochMillisProvider()
    val resolved =
      persisted.resolve(
        nowElapsedMs = nowElapsed,
        nowEpochMs = nowEpoch,
        forceWallClockRebase = forceWallClockRebase,
      )

    if (skipIfUserMutated && mutationVersion != versionAtStart) {
      return
    }

    _state.value = resolved.snapshot
    overtimeAlertPosted = resolved.overtimeAlertPosted

    when (resolved.status) {
      PersistedTimerStatus.RUNNING -> {
        activeTargetElapsedRealtimeMs = resolved.targetElapsedRealtimeMs
        activeTargetEpochMs = resolved.targetEpochMs

        val crossedTargetBeforeAlert = resolved.snapshot.isOvertime && !overtimeAlertPosted
        if (crossedTargetBeforeAlert) {
          overtimeAlertPosted = true
          alarmScheduler.cancel()
          persistCurrentState(nowElapsed = nowElapsed)
          triggerVibration()
          PomodoroNotificationHelper.postOvertimeAlert(appContext, resolved.snapshot)
        } else if (resolved.didRebaseAfterReboot) {
          persistCurrentState(nowElapsed = nowElapsed)
        }

        if (resolved.remainingMillis > 0L) {
          alarmScheduler.scheduleExpiry(activeTargetElapsedRealtimeMs)
        } else {
          alarmScheduler.cancel()
        }

        ensureTimerLoopRunning()
        if (resolved.snapshot.mode == PomodoroMode.FOCUS && whiteNoiseMode != WhiteNoiseMode.OFF) {
          whiteNoisePlayer.setVolume(effectiveWhiteNoiseVolume(resolved.snapshot))
          whiteNoisePlayer.start(whiteNoiseMode)
        }
        if (!resolved.snapshot.isLiveNotificationDismissed) {
          syncLiveService()
        }
      }

      PersistedTimerStatus.PAUSED -> {
        activeTargetElapsedRealtimeMs = 0L
        activeTargetEpochMs = 0L
        alarmScheduler.cancel()
        if (!resolved.snapshot.isLiveNotificationDismissed && resolved.snapshot.isActiveSession) {
          syncLiveService()
        }
      }

      PersistedTimerStatus.IDLE -> {
        activeTargetElapsedRealtimeMs = 0L
        activeTargetEpochMs = 0L
        alarmScheduler.cancel()
      }
    }
  }

  private fun persistCurrentState(nowElapsed: Long = elapsedRealtimeProvider()) {
    val snapshot = _state.value
    val status =
      when {
        snapshot.isRunning -> PersistedTimerStatus.RUNNING
        snapshot.isActiveSession -> PersistedTimerStatus.PAUSED
        else -> PersistedTimerStatus.IDLE
      }
    val persisted =
      PersistedPomodoroState(
        status = status,
        mode = snapshot.mode,
        focusDurationMinutes = snapshot.focusDurationMinutes,
        shortBreakMinutes = snapshot.shortBreakMinutes,
        longBreakMinutes = snapshot.longBreakMinutes,
        totalSeconds = snapshot.totalSeconds,
        targetElapsedRealtimeMs = if (status == PersistedTimerStatus.RUNNING) activeTargetElapsedRealtimeMs else 0L,
        targetEpochMs = if (status == PersistedTimerStatus.RUNNING) activeTargetEpochMs else 0L,
        savedAtElapsedRealtimeMs = nowElapsed,
        pausedElapsedSeconds = if (status == PersistedTimerStatus.PAUSED) snapshot.elapsedSeconds else 0,
        pausedRemainingSeconds = if (status == PersistedTimerStatus.PAUSED) snapshot.remainingSeconds else snapshot.totalSeconds,
        overtimeAlertPosted = overtimeAlertPosted,
        boundTaskId = snapshot.boundTaskId,
        boundTaskTitle = snapshot.boundTaskTitle,
        isLiveNotificationDismissed = snapshot.isLiveNotificationDismissed,
      )
    enqueuePersist(persisted)
  }

  private fun enqueuePersist(state: PersistedPomodoroState) {
    synchronized(persistLock) {
      pendingPersistState = state
      if (!isPersistLoopRunning) {
        isPersistLoopRunning = true
        persistLoopJob =
          scope.launch(ioDispatcher) {
            while (true) {
              val next =
                synchronized(persistLock) {
                  val item = pendingPersistState
                  pendingPersistState = null
                  if (item == null) {
                    isPersistLoopRunning = false
                  }
                  item
                } ?: break
              runCatching { stateStore.save(next) }
            }
          }
      }
    }
  }

  private fun recordAndAdvance(finishedSnapshot: PomodoroTimerSnapshot, actualSec: Int) {
    triggerVibration()
    whiteNoisePlayer.stop()
    whiteNoisePlayer.playCompletionChime()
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
        if (autoLongBreakCycle && (latestTodayFocusCount + 1) % sessionsBeforeLongBreak.coerceIn(2, 8) == 0) {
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
    val result =
      runCatching {
        val intent = Intent(appContext, PomodoroTimerService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          ContextCompat.startForegroundService(appContext, intent)
        } else {
          appContext.startService(intent)
        }
      }
    if (result.isFailure) {
      postLiveNotificationFallback(_state.value)
    }
  }

  private fun postLiveNotificationFallback(snapshot: PomodoroTimerSnapshot) {
    if (!snapshot.isActiveSession || snapshot.isLiveNotificationDismissed) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    runCatching {
      val notification = PomodoroNotificationHelper.buildLiveNotification(appContext, snapshot)
      NotificationManagerCompat.from(appContext)
        .notify(PomodoroNotificationHelper.LIVE_NOTIFICATION_ID, notification)
    }
  }

  private fun stopLiveService() {
    runCatching {
      appContext.stopService(Intent(appContext, PomodoroTimerService::class.java))
    }
  }

  fun setWhiteNoiseMode(mode: WhiteNoiseMode) {
    whiteNoiseMode = mode
    scope.launch { repository.setPomodoroWhiteNoiseMode(mode.name) }
    whiteNoisePlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    if (_state.value.isRunning && _state.value.mode == PomodoroMode.FOCUS && mode != WhiteNoiseMode.OFF) {
      whiteNoisePlayer.start(mode)
    } else {
      whiteNoisePlayer.stop()
    }
  }

  fun setWhiteNoiseVolume(volume: Float) {
    val safe = volume.coerceIn(0.05f, 1f)
    whiteNoiseVolume = safe
    whiteNoisePlayer.setVolume(effectiveWhiteNoiseVolume(_state.value))
    scope.launch { repository.setPomodoroWhiteNoiseVolume(safe) }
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

  fun setCycleSettings(autoCycle: Boolean, sessionsCount: Int) {
    val safeCount = sessionsCount.coerceIn(2, 8)
    autoLongBreakCycle = autoCycle
    sessionsBeforeLongBreak = safeCount
    scope.launch { repository.setPomodoroCycleSettings(autoCycle, safeCount) }
  }

  fun setDndReminderEnabled(enabled: Boolean) {
    dndReminderEnabled = enabled
    if (enabled && _state.value.isRunning && _state.value.mode == PomodoroMode.FOCUS) {
      PomodoroDndHelper.enableFocusDnd(appContext)
    } else if (!enabled) {
      PomodoroDndHelper.restoreDndIfNeeded(appContext)
    }
    scope.launch { repository.setPomodoroDndReminderEnabled(enabled) }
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
