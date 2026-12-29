package com.example.desktop

import com.example.data.local.createDesktopStudyDatabase
import com.example.data.model.PomodoroMode
import com.example.data.preferences.createDesktopPreferencesRepository
import com.example.data.repository.StudyRepository
import com.example.platform.NoOpPlatformCalendarBridge
import com.example.platform.NoOpPlatformStudyHooks
import com.example.ui.pomodoro.WhiteNoiseMode
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class RecordingAudioEngine : PomodoroAudioEngine {
  var startedMode: WhiteNoiseMode? = null
  var lastVolume: Float = 0f
  var stopCount: Int = 0
  var chimeCount: Int = 0
  var released: Boolean = false

  override fun start(mode: WhiteNoiseMode) {
    startedMode = mode
  }

  override fun setVolume(newVolume: Float) {
    lastVolume = newVolume
  }

  override fun playCompletionChime() {
    chimeCount++
  }

  override fun stop() {
    stopCount++
  }

  override fun release() {
    released = true
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopPomodoroControllerTest {
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    tempDir = Files.createTempDirectory("desktop_pomodoro_test").toFile()
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  @Test
  fun `start tick overtime notify pause reset and finish record session`() = runBlocking {
    val db = createDesktopStudyDatabase(File(tempDir, "pomodoro.db"))
    val prefs = createDesktopPreferencesRepository(File(tempDir, "pomodoro.preferences_pb"))
    val repo =
      StudyRepository(
        database = db,
        taskDao = db.studyTaskDao(),
        categoryDao = db.taskCategoryDao(),
        courseDao = db.courseScheduleDao(),
        pomodoroDao = db.pomodoroSessionDao(),
        distractionDao = db.distractionLogDao(),
        templateDao = db.taskTemplateDao(),
        preferencesRepository = prefs,
        calendarBridge = NoOpPlatformCalendarBridge,
        platformHooks = NoOpPlatformStudyHooks,
      )

    val dispatcher = StandardTestDispatcher()
    val testScope = TestScope(dispatcher)
    var fakeClockMs = 1_000_000L
    val audio = RecordingAudioEngine()
    val notifications = mutableListOf<Pair<String, String>>()

    val controller =
      DesktopPomodoroController(
        repository = repo,
        audioPlayer = audio,
        onNotify = { title, msg -> notifications.add(title to msg) },
        nowMillisProvider = { fakeClockMs },
        dispatcher = dispatcher,
      )

    try {
      testScope.runCurrent()
      controller.updateDurations(focusMinutes = 1, shortBreakMinutes = 5, longBreakMinutes = 15)
      controller.setWhiteNoiseMode(WhiteNoiseMode.BROWN)
      controller.setWhiteNoiseVolume(0.5f)
      controller.bindTask(taskId = null, taskTitle = "微積分練習")

      // Start countdown
      controller.startOrPause()
      assertTrue(controller.state.value.isRunning)
      assertEquals(WhiteNoiseMode.BROWN, audio.startedMode)

      // Advance to 3 seconds remaining -> smooth fade-out active
      fakeClockMs += 57_000L
      controller.syncClockTick()
      assertEquals(57, controller.state.value.elapsedSeconds)
      assertEquals(3, controller.state.value.remainingSeconds)
      assertTrue(audio.lastVolume < 0.5f && audio.lastVolume > 0f)

      // Advance past target -> enters overtime and fires notification + chime
      fakeClockMs += 5_000L
      controller.syncClockTick()
      assertTrue(controller.state.value.isOvertime)
      assertEquals(62, controller.state.value.elapsedSeconds)
      assertEquals(-2, controller.state.value.remainingSeconds)
      assertEquals(1, notifications.size)
      assertTrue(audio.chimeCount >= 1)

      // Pause
      controller.startOrPause()
      assertFalse(controller.state.value.isRunning)
      assertTrue(audio.stopCount >= 1)

      // Finish session -> advances to SHORT_BREAK and persists session
      controller.finishCurrentSessionNow()
      testScope.advanceUntilIdle()
      assertEquals(PomodoroMode.SHORT_BREAK, controller.state.value.mode)
      assertFalse(controller.state.value.isRunning)
      assertTrue(controller.state.value.isEnded)

      // Wait briefly for Dispatchers.IO Room insert
      var savedCount = 0
      val deadline = System.currentTimeMillis() + 3_000L
      while (System.currentTimeMillis() < deadline) {
        savedCount = repo.observeTodayFocusSessions(StudyRepository.todayDateKey()).first().size
        if (savedCount == 1) break
        Thread.sleep(50L)
      }
      assertEquals(1, savedCount)

      // Reset works cleanly
      controller.resetTimer()
      assertEquals(0, controller.state.value.elapsedSeconds)
      assertFalse(controller.state.value.isEnded)
    } finally {
      controller.dispose()
      assertTrue(audio.released)
      db.close()
    }
  }
}
