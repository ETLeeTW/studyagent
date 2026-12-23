package com.example

import android.content.Context
import android.service.quicksettings.Tile
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.backup.AutoBackupScheduler
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.repository.StudyRepository
import com.example.ui.pomodoro.PomodoroTileService
import com.example.ui.pomodoro.PomodoroTimerSnapshot
import com.example.ui.pomodoro.resolvePomodoroTilePresentation
import com.example.widget.buildLaunchPomodoroIntent
import com.example.widget.buildLaunchScheduleIntent
import com.example.widget.loadStudyWidgetSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyPlannerEnhancementsTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `widget intents carry unique uris and task ids and snapshot loads pending tasks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = StudyDatabase.getInstance(context)
    val now = System.currentTimeMillis()
    val todayKey = StudyRepository.todayDateKey()

    val taskAId = runBlocking {
      db.studyTaskDao().getActiveTasksOnce().forEach { db.studyTaskDao().softDelete(it.id, now) }
      val id1 =
        db.studyTaskDao().insert(
          StudyTaskEntity(
            title = "小工具任務甲",
            courseName = "演算法",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            priority = TaskPriority.HIGH,
            startTimeMillis = now + 1_800_000L,
            dueTimeMillis = now + 3_600_000L,
          )
        )
      db.studyTaskDao().insert(
        StudyTaskEntity(
          title = "小工具任務乙",
          courseName = "資結",
          categoryKey = TaskCategory.KEY_EXAM,
          priority = TaskPriority.MEDIUM,
          startTimeMillis = now + 7_200_000L,
          dueTimeMillis = now + 10_800_000L,
        )
      )
      db.pomodoroSessionDao().insert(
        PomodoroSessionEntity(
          taskId = id1,
          taskTitleSnapshot = "小工具任務甲",
          mode = PomodoroMode.FOCUS,
          durationMinutes = 25,
          actualElapsedSeconds = 1500,
          deviationSeconds = 0,
          completedAtMillis = now,
          dateKey = todayKey,
        )
      )
      id1
    }

    val scheduleIntent = buildLaunchScheduleIntent(context)
    val intentA = buildLaunchPomodoroIntent(context, taskAId)
    val intentFree = buildLaunchPomodoroIntent(context, null)

    assertEquals("schedule", scheduleIntent.getStringExtra(MainActivity.EXTRA_INITIAL_TAB))
    assertEquals("pomodoro", intentA.getStringExtra(MainActivity.EXTRA_INITIAL_TAB))
    assertEquals(taskAId, intentA.getLongExtra(MainActivity.EXTRA_POMODORO_TASK_ID, -1L))
    assertEquals(-1L, intentFree.getLongExtra(MainActivity.EXTRA_POMODORO_TASK_ID, -1L))
    assertNotEquals(intentA.data, intentFree.data)

    val snapshot = runBlocking { loadStudyWidgetSnapshot(context) }
    assertTrue(snapshot.todayFocusMinutes >= 25)
    assertEquals(2, snapshot.totalPendingCount)
    assertEquals(taskAId, snapshot.pendingTasks.first().taskId)
    assertEquals("小工具任務甲", snapshot.pendingTasks.first().title)
  }

  @Test
  fun `pomodoro tile presentation and service click toggle controller directly`() {
    val idle =
      resolvePomodoroTilePresentation(
        snapshot = PomodoroTimerSnapshot(isRunning = false, elapsedSeconds = 0),
        defaultLabel = "開始番茄鐘",
        idleSubtitle = "點擊開啟專注",
      )
    assertEquals(Tile.STATE_INACTIVE, idle.state)
    assertEquals("開始番茄鐘", idle.label)

    val running =
      resolvePomodoroTilePresentation(
        snapshot =
          PomodoroTimerSnapshot(
            mode = PomodoroMode.FOCUS,
            isRunning = true,
            remainingSeconds = 1200,
            elapsedSeconds = 300,
          ),
        defaultLabel = "開始番茄鐘",
        idleSubtitle = "點擊開啟專注",
      )
    assertEquals(Tile.STATE_ACTIVE, running.state)
    assertTrue(running.subtitle.contains("20:00"))

    val paused =
      resolvePomodoroTilePresentation(
        snapshot =
          PomodoroTimerSnapshot(
            mode = PomodoroMode.FOCUS,
            isRunning = false,
            remainingSeconds = 900,
            elapsedSeconds = 600,
          ),
        defaultLabel = "開始番茄鐘",
        idleSubtitle = "點擊開啟專注",
      )
    assertEquals(Tile.STATE_INACTIVE, paused.state)
    assertTrue(paused.label.contains("已暫停"))

    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    runBlocking { app.pomodoroController.awaitInitialRestore() }
    app.pomodoroController.resetTimer()
    Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

    val controller = Robolectric.buildService(PomodoroTileService::class.java).create()
    val service = controller.get()
    service.onClick()
    val deadlineStart = System.currentTimeMillis() + 3_000L
    while (!app.pomodoroController.state.value.isRunning && System.currentTimeMillis() < deadlineStart) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertTrue(app.pomodoroController.state.value.isRunning)

    service.onClick()
    val deadlinePause = System.currentTimeMillis() + 3_000L
    while (app.pomodoroController.state.value.isRunning && System.currentTimeMillis() < deadlinePause) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      Thread.sleep(10)
    }
    assertEquals(false, app.pomodoroController.state.value.isRunning)
    app.pomodoroController.resetTimer()
  }

  @Test
  fun `auto backup scheduler enqueues and cancels unique periodic work`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AutoBackupScheduler.scheduleOrCancel(context, enabled = true, intervalHours = 24)
    val workInfos =
      WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(AutoBackupScheduler.UNIQUE_WORK_NAME)
        .get()
    assertTrue(workInfos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })

    AutoBackupScheduler.scheduleOrCancel(context, enabled = false, intervalHours = 24)
    val cancelledInfos =
      WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(AutoBackupScheduler.UNIQUE_WORK_NAME)
        .get()
    assertTrue(cancelledInfos.all { it.state == WorkInfo.State.CANCELLED })
  }

  @Test
  fun `schedule split button opens batch import sheet directly`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_task_split_menu_button").assertIsDisplayed().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("split_menu_batch_import").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("split_menu_batch_import").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("schedule_batch_input").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("schedule_batch_input").assertIsDisplayed()
  }

  @Test
  fun `task focus button navigates to pomodoro with shared transition bound task`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()
    val taskId = runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      app.repository.saveTask(
        StudyTaskEntity(
          title = "專注轉場測試任務",
          courseName = "作業系統",
          categoryKey = TaskCategory.KEY_PROJECT,
          startTimeMillis = now + 3_600_000L,
          dueTimeMillis = now + 7_200_000L,
        )
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.onNodeWithTag("schedule_lazy_column").performScrollToNode(hasTestTag("task_card_$taskId"))
    composeTestRule.onNodeWithTag("task_focus_$taskId").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("pomodoro_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("pomodoro_lazy_column").performScrollToNode(hasTestTag("bind_task_card"))
    composeTestRule.onNodeWithTag("bind_task_card").assertIsDisplayed()
    composeTestRule.onNode(hasText("專注轉場測試任務", substring = true)).assertIsDisplayed()
  }

  @Test
  fun `touch targets on timetable semester chips and analytics custom span clear meet 48dp`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("manage_semesters_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("manage_semesters_button")
      .assertHeightIsAtLeast(48.dp)

    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("analytics_custom_range_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("analytics_custom_range_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("custom_range_days_input").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("custom_range_days_input").performTextInput("10")
    composeTestRule.onNodeWithTag("apply_custom_range_button").performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("clear_custom_span_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("clear_custom_span_button")
      .assertWidthIsAtLeast(48.dp)
      .assertHeightIsAtLeast(48.dp)
  }
}
