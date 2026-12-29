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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.backup.AutoBackupScheduler
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import com.example.data.local.seedDefaultCategories
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.local.TaskTemplateEntity
import com.example.data.model.DistractionReason
import com.example.data.model.PomodoroMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.repository.StudyRepository
import com.example.domain.DistractionAnalyzer
import com.example.domain.ExamReadinessCalculator
import com.example.domain.FocusGoalCalculator
import com.example.domain.FreeGapFinder
import com.example.domain.IcsCalendarExporter
import com.example.domain.NotesChecklistCodec
import com.example.domain.RecurringTaskHelper
import com.example.domain.ScheduleHealthLevel
import com.example.domain.SemesterComparisonCalculator
import com.example.domain.SpacedRepetitionHelper
import com.example.domain.SpacedRepetitionPreset
import com.example.domain.StudyBackupCodec
import com.example.domain.StudyBackupData
import com.example.domain.StudyDigestCalculator
import com.example.domain.SubjectEstimationInsight
import com.example.domain.TimetablePngExporter
import com.example.domain.WeeklyRecapCalculator
import com.example.domain.WeeklyRecapPngExporter
import com.example.ui.pomodoro.PomodoroTileService
import com.example.ui.pomodoro.PomodoroTimerSnapshot
import com.example.ui.pomodoro.WhiteNoiseMode
import com.example.ui.pomodoro.resolvePomodoroTilePresentation
import com.example.widget.buildLaunchPomodoroIntent
import com.example.widget.buildLaunchScheduleIntent
import com.example.widget.buildLaunchTimetableIntent
import com.example.widget.loadStudyWidgetSnapshot
import com.example.widget.loadTimetableWidgetSnapshot
import java.io.ByteArrayOutputStream
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar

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
    composeTestRule.onAllNodes(hasText("專注轉場測試任務", substring = true))[0].assertIsDisplayed()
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

  @Test
  fun `recurring task completion spawns next occurrence and resets checklist`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    val spawned = runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      val taskId =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "每週演算法習題",
            courseName = "演算法",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            priority = TaskPriority.HIGH,
            notes = "- [x] 讀完第一章\n- [x] 完成習題",
            startTimeMillis = now + 3_600_000L,
            dueTimeMillis = now + 7_200_000L,
            recurrenceRule = TaskRecurrence.WEEKLY,
            estimatedPomodoros = 3,
          )
        )
      app.repository.toggleTaskCompletedAndSpawnNext(taskId, completed = true)
    }

    assertNotNull(spawned)
    assertEquals("每週演算法習題", spawned!!.title)
    assertEquals(TaskRecurrence.WEEKLY, spawned.recurrenceRule)
    assertEquals(3, spawned.estimatedPomodoros)
    assertTrue(spawned.dueTimeMillis > now + 7_200_000L)
    val parsedNotes = NotesChecklistCodec.parse(spawned.notes)
    assertEquals(2, parsedNotes.checklist.size)
    assertTrue(parsedNotes.checklist.none { it.isChecked })
  }

  @Test
  fun `overdue reschedule shifts missed tasks to today cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()
    val twoDaysAgo = now - 2 * 86_400_000L

    val count = runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      app.repository.saveTask(
        StudyTaskEntity(
          title = "逾期筆記整理",
          courseName = "線性代數",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          startTimeMillis = twoDaysAgo - 3_600_000L,
          dueTimeMillis = twoDaysAgo,
        )
      )
      app.repository.rescheduleAllOverdueTasks()
    }

    assertEquals(1, count)
    val active = runBlocking { app.repository.activeTasks.first() }
    assertEquals(1, active.size)
    assertTrue(active.first().dueTimeMillis >= now - 60_000L)
  }

  @Test
  fun `ics exporter, analytics csv exporter, and study digest calculator produce valid outputs`() {
    val now = System.currentTimeMillis()
    val course =
      CourseScheduleEntity(
        id = 10L,
        courseName = "編譯器設計",
        semester = "114-2",
        dayOfWeek = 2,
        startMinuteOfDay = 9 * 60 + 10,
        endMinuteOfDay = 12 * 60,
        classroom = "資工館 201",
        instructor = "王教授",
      )
    val ics = IcsCalendarExporter.exportSemesterCoursesToIcs("114-2", listOf(course), now)
    assertTrue(ics.contains("BEGIN:VCALENDAR"))
    assertTrue(ics.contains("SUMMARY:編譯器設計"))
    assertTrue(ics.contains("RRULE:FREQ=WEEKLY;BYDAY=TU;COUNT=18"))
    assertTrue(ics.contains("LOCATION:資工館 201"))

    val task =
      StudyTaskEntity(
        id = 5L,
        title = "期中考複習",
        courseName = "編譯器設計",
        categoryKey = TaskCategory.KEY_EXAM,
        startTimeMillis = now + 86_400_000L,
        dueTimeMillis = now + 2 * 86_400_000L,
      )
    val session =
      PomodoroSessionEntity(
        id = 1L,
        taskId = 5L,
        taskTitleSnapshot = "期中考複習",
        mode = PomodoroMode.FOCUS,
        durationMinutes = 50,
        actualElapsedSeconds = 3000,
        deviationSeconds = 0,
        completedAtMillis = now,
        dateKey = StudyRepository.todayDateKey(),
      )
    val csv =
      IcsCalendarExporter.exportStudyAnalyticsCsv(
        sessions = listOf(session),
        tasks = listOf(task),
        categoriesByKey = TaskCategoryEntity.defaults().associateBy { it.categoryKey },
      )
    assertTrue(csv.startsWith("\uFEFF"))
    assertTrue(csv.contains("編譯器設計"))
    assertTrue(csv.contains("期中考複習"))

    val exams = StudyDigestCalculator.findUpcomingExams(listOf(task), now)
    assertEquals(1, exams.size)
    assertEquals(2, exams.first().daysRemaining)

    val subjectStats = StudyDigestCalculator.computeSubjectFocusStats(listOf(task), listOf(session))
    assertEquals(1, subjectStats.size)
    assertEquals("編譯器設計", subjectStats.first().courseName)
    assertEquals(50, subjectStats.first().focusMinutes)

    val weekNo = StudyDigestCalculator.computeSemesterWeekNumber(now - 14 * 86_400_000L, now)
    assertEquals(3, weekNo)

    val digest =
      StudyDigestCalculator.buildStudyDigest(
        rangeLabel = "近 7 天",
        totalFocusSecondsInRange = 3000,
        focusSessionCount = 1,
        completionRate = 0.5f,
        goalSummary = FocusGoalCalculator.compute(listOf(session), 60, 300),
        heatmapCells = emptyList(),
        subjectInsights = emptyList(),
        subjectFocusStats = subjectStats,
      )
    assertTrue(digest.shareableText.contains("編譯器設計"))
    assertTrue(digest.headline.isNotBlank())
  }

  @Test
  fun `timetable widget snapshot and intent resolve today courses and semester week`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val cal = Calendar.getInstance()
    val todayIso =
      when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
      }
    runBlocking {
      app.repository.clearCourses()
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "軟體工程專題",
          semester = "114-2",
          dayOfWeek = todayIso,
          startMinuteOfDay = 10 * 60,
          endMinuteOfDay = 12 * 60,
          classroom = "工綜 301",
        )
      )
      app.repository.setSemesterStartDateMillis(System.currentTimeMillis())
    }

    val intent = buildLaunchTimetableIntent(context)
    assertEquals("timetable", intent.getStringExtra(MainActivity.EXTRA_INITIAL_TAB))

    val snapshot = runBlocking { loadTimetableWidgetSnapshot(context) }
    assertEquals(1, snapshot.courses.size)
    assertEquals("軟體工程專題", snapshot.courses.first().courseName)
    assertEquals(1, snapshot.weekNumber)
  }

  @Test
  fun `ui flows cover schedule editor recurrence, timetable timeline mode, pomodoro checklist and analytics manual log`() {
    val app = composeTestRule.activity.application as StudyPlannerApplication
    val now = System.currentTimeMillis()
    val tid = runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      app.repository.clearCourses()
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "數位邏輯",
          semester = "114-2",
          dayOfWeek = 1,
          startMinuteOfDay = 9 * 60,
          endMinuteOfDay = 11 * 60,
          classroom = "電資 101",
        )
      )
      app.repository.saveTask(
        StudyTaskEntity(
          title = "UI 整合測試任務",
          courseName = "數位邏輯",
          categoryKey = TaskCategory.KEY_EXAM,
          notes = "- [ ] 練習卡諾圖",
          startTimeMillis = now + 3_600_000L,
          dueTimeMillis = now + 7_200_000L,
          recurrenceRule = TaskRecurrence.DAILY,
          estimatedPomodoros = 2,
        )
      )
    }

    // 1. Schedule shows cross-module card & recurrence badge
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("schedule_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("today_cross_module_card"))
    composeTestRule.onNodeWithTag("today_cross_module_card").assertIsDisplayed()

    // Open Add Task editor and verify recurrence + estimated pomodoro chips exist
    composeTestRule.onNodeWithTag("add_task_fab").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("task_recurrence_weekly").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("艾賓浩斯間隔複習排程（儲存時自動產生）").performScrollTo()
    composeTestRule.onNodeWithTag("task_recurrence_weekly").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("task_est_pomodoro_3").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("取消").performScrollTo().performClick()

    // 2. Switch to Pomodoro: bind task via picker sheet, inline checklist card + volume slider + fullscreen keepScreenOn toggle
    composeTestRule.onNodeWithTag("nav_tab_pomodoro").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("pomodoro_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("pomodoro_lazy_column")
      .performScrollToNode(hasTestTag("bind_task_card"))
    composeTestRule.onNodeWithTag("bind_task_card").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("bind_task_$tid").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("bind_task_$tid").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      composeTestRule.onAllNodesWithTag("pomodoro_bound_checklist_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("pomodoro_lazy_column")
      .performScrollToNode(hasTestTag("pomodoro_bound_checklist_card"))
    composeTestRule.onNodeWithTag("pomodoro_bound_est_badge").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("pomodoro_lazy_column")
      .performScrollToNode(hasTestTag("pomodoro_checklist_row_0"))
    composeTestRule.onNodeWithTag("pomodoro_checklist_row_0").performClick()
    composeTestRule
      .onNodeWithTag("pomodoro_lazy_column")
      .performScrollToNode(hasTestTag("pomodoro_noise_1"))
    composeTestRule.onNodeWithTag("pomodoro_noise_1").performClick()
    composeTestRule
      .onNodeWithTag("pomodoro_lazy_column")
      .performScrollToNode(hasTestTag("pomodoro_noise_volume_slider"))
    composeTestRule.onNodeWithTag("pomodoro_noise_volume_slider").assertIsDisplayed()
    composeTestRule.onNodeWithTag("pomodoro_noise_0").performClick()
    composeTestRule.onNodeWithTag("pomodoro_fullscreen_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("fullscreen_keep_screen_on_toggle").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("fullscreen_checklist_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("fullscreen_keep_screen_on_toggle").performClick()
    composeTestRule.onNodeWithTag("exit_fullscreen_button").performClick()

    // 3. Switch to Timetable: weekly grid timeline mode toggle
    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("toggle_timetable_view_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("toggle_timetable_view_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("weekly_mode_timeline").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("weekly_mode_timeline").performClick()
    composeTestRule.onNodeWithTag("weekly_timeline_grid").assertIsDisplayed()

    // 4. Switch to Analytics: study digest card + manual backfill dialog
    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("analytics_digest_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("analytics_digest_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("add_manual_focus_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("manual_focus_dialog").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("manual_focus_min_45").performClick()
    composeTestRule.onNodeWithTag("save_manual_focus_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("manual_focus_dialog").fetchSemanticsNodes().isEmpty()
    }

    // Cleanup timer state
    app.pomodoroController.setWhiteNoiseMode(WhiteNoiseMode.OFF)
    app.pomodoroController.resetTimer()
  }

  @Test
  fun `free gap finder locates open slots and weekday averages cleanly`() {
    val morningCal =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 8)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    val nowMs = morningCal.timeInMillis
    val isoDay =
      when (morningCal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
      }
    val course =
      CourseScheduleEntity(
        id = 1L,
        courseName = "資料結構",
        semester = "114-2",
        dayOfWeek = isoDay,
        startMinuteOfDay = 9 * 60,
        endMinuteOfDay = 12 * 60,
      )
    val middayTask =
      StudyTaskEntity(
        id = 10L,
        title = "演算法練習",
        courseName = "資料結構",
        priority = TaskPriority.HIGH,
        startTimeMillis = nowMs + 6 * 3_600_000L,
        dueTimeMillis = nowMs + 7 * 3_600_000L,
        estimatedPomodoros = 2,
      )

    val gaps =
      FreeGapFinder.findFreeGapsForDate(
        dateMillis = nowMs,
        courses = listOf(course),
        activeTasks = listOf(middayTask),
        nowMillis = nowMs,
      )
    assertTrue(gaps.any { it.startMinuteOfDay >= 12 * 60 && it.durationMinutes >= 60 })

    val avgWeekdayFree = FreeGapFinder.calculateAverageWeekdayFreeMinutes(listOf(course))
    assertTrue(avgWeekdayFree in 600..840)

    val (winStart, winEnd) = FreeGapFinder.nextOccurrenceWindowForGap(isoDay, 12 * 60, 13 * 60, nowMs)
    assertTrue(winEnd > winStart)
    assertTrue(winStart >= nowMs)
  }

  @Test
  fun `spaced repetition helper generates deduplicated offsets and png exporter produces valid png`() {
    val cal =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 10)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    val base =
      StudyTaskEntity(
        id = 2L,
        title = "計算機組織期中考",
        courseName = "計算機組織",
        categoryKey = TaskCategory.KEY_EXAM,
        startTimeMillis = cal.timeInMillis,
        dueTimeMillis = cal.timeInMillis + 3_600_000L,
      )
    val reviews =
      SpacedRepetitionHelper.generateReviewTasks(
        baseTask = base,
        preset = SpacedRepetitionPreset.STANDARD,
      )
    assertEquals(4, reviews.size)
    assertTrue(reviews.first().title.contains("[複習 D+1]"))

    val cramReviews =
      SpacedRepetitionHelper.generateReviewTasks(
        baseTask = base,
        preset = SpacedRepetitionPreset.EXAM_CRAM,
      )
    assertEquals(4, cramReviews.size)
    assertTrue(cramReviews.last().title.contains("[複習 D+7]"))

    val bitmap =
      TimetablePngExporter.renderWeeklyTimetableBitmap(
        semester = "114-2",
        courses =
          listOf(
            CourseScheduleEntity(
              id = 1L,
              courseName = "演算法",
              semester = "114-2",
              dayOfWeek = 1,
              startMinuteOfDay = 9 * 60 + 10,
              endMinuteOfDay = 12 * 60,
              classroom = "德田 101",
              credits = 3f,
            )
          ),
        semesterWeekNumber = 5,
      )
    val out = ByteArrayOutputStream()
    TimetablePngExporter.writeBitmapPng(bitmap, out)
    bitmap.recycle()
    val bytes = out.toByteArray()
    assertTrue(bytes.size > 100)
    // PNG magic bytes: 89 50 4E 47
    assertEquals(0x89.toByte(), bytes[0])
    assertEquals(0x50.toByte(), bytes[1])
    assertEquals(0x4E.toByte(), bytes[2])
    assertEquals(0x47.toByte(), bytes[3])
  }

  @Test
  fun `migration 7 to 8 preserves courses and tasks and repository adjusts absences cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_7_8_test.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
              object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_tasks` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `title` TEXT NOT NULL,
                      `courseName` TEXT NOT NULL,
                      `category` TEXT NOT NULL,
                      `priority` TEXT NOT NULL,
                      `notes` TEXT NOT NULL,
                      `startTimeMillis` INTEGER NOT NULL,
                      `dueTimeMillis` INTEGER NOT NULL,
                      `isCompleted` INTEGER NOT NULL,
                      `calendarEventId` INTEGER,
                      `syncEnabled` INTEGER NOT NULL,
                      `isDeleted` INTEGER NOT NULL,
                      `updatedAtMillis` INTEGER NOT NULL,
                      `lastSyncedAtMillis` INTEGER,
                      `lastSyncedHash` TEXT,
                      `reminderMinutesBefore` INTEGER,
                      `recurrenceRule` TEXT NOT NULL,
                      `estimatedPomodoros` INTEGER NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_tasks_isDeleted_dueTimeMillis` ON `study_tasks` (`isDeleted`, `dueTimeMillis`)"
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_tasks_calendarEventId` ON `study_tasks` (`calendarEventId`)"
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `course_schedules` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `courseName` TEXT NOT NULL,
                      `semester` TEXT NOT NULL,
                      `dayOfWeek` INTEGER NOT NULL,
                      `startMinuteOfDay` INTEGER NOT NULL,
                      `endMinuteOfDay` INTEGER NOT NULL,
                      `classroom` TEXT NOT NULL,
                      `instructor` TEXT NOT NULL,
                      `colorIndex` INTEGER NOT NULL,
                      `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_course_schedules_semester_dayOfWeek` ON `course_schedules` (`semester`, `dayOfWeek`)"
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `taskId` INTEGER,
                      `taskTitleSnapshot` TEXT,
                      `mode` TEXT NOT NULL,
                      `durationMinutes` INTEGER NOT NULL,
                      `actualElapsedSeconds` INTEGER NOT NULL,
                      `deviationSeconds` INTEGER NOT NULL,
                      `completedAtMillis` INTEGER NOT NULL,
                      `dateKey` TEXT NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pomodoro_sessions_dateKey_completedAtMillis` ON `pomodoro_sessions` (`dateKey`, `completedAtMillis`)"
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `task_categories` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `categoryKey` TEXT NOT NULL,
                      `name` TEXT NOT NULL,
                      `colorHex` INTEGER NOT NULL,
                      `sortOrder` INTEGER NOT NULL,
                      `isSystemFallback` INTEGER NOT NULL,
                      `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_categories_categoryKey` ON `task_categories` (`categoryKey`)"
                  )
                  StudyDatabase.seedDefaultCategories(db)
                  db.execSQL(
                    "INSERT INTO `course_schedules` VALUES (1, '線性代數', '114-2', 3, 550, 720, '博雅 101', '李老師', 2, 1000)"
                  )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
              }
            )
            .build()
        )
    helper.writableDatabase.close()

    val migrated =
      Room.databaseBuilder(context, StudyDatabase::class.java, dbName)
        .addMigrations(
          StudyDatabase.MIGRATION_7_8,
          StudyDatabase.MIGRATION_8_9,
          StudyDatabase.MIGRATION_9_10,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val courses = runBlocking { migrated.courseScheduleDao().getAllCourses() }
      assertEquals(1, courses.size)
      assertEquals("線性代數", courses.first().courseName)
      assertEquals(0f, courses.first().credits)
      assertEquals(0, courses.first().absenceCount)
      assertEquals(0, courses.first().maxAbsenceLimit)
      assertEquals("", courses.first().targetScore)
    } finally {
      migrated.close()
      context.deleteDatabase(dbName)
    }

    val app = context.applicationContext as StudyPlannerApplication
    val updatedAbsence = runBlocking {
      app.repository.clearCourses()
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "軟體工程",
          semester = "114-2",
          dayOfWeek = 1,
          startMinuteOfDay = 600,
          endMinuteOfDay = 720,
          credits = 3f,
          maxAbsenceLimit = 4,
          targetScore = "A+",
        )
      )
      val c = app.repository.getAllCourses().first { it.courseName == "軟體工程" }
      app.repository.adjustCourseAbsence(c.id, 1)
    }
    assertEquals(1, updatedAbsence?.absenceCount)
    assertEquals(4, updatedAbsence?.maxAbsenceLimit)
  }

  @Test
  fun `ui flows cover today timeline, timetable absence stepper, and onboarding wizard`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val cal = Calendar.getInstance()
    val isoDay =
      when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
      }
    val now = System.currentTimeMillis()
    val courseId = runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      app.repository.clearCourses()
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "離散數學",
          semester = "114-2",
          dayOfWeek = isoDay,
          startMinuteOfDay = 9 * 60,
          endMinuteOfDay = 11 * 60,
          credits = 3f,
          maxAbsenceLimit = 4,
          targetScore = "A",
        )
      )
      app.repository.saveTask(
        StudyTaskEntity(
          title = "準備離散數學小考",
          courseName = "離散數學",
          priority = TaskPriority.HIGH,
          startTimeMillis = now + 10_800_000L,
          dueTimeMillis = now + 86_400_000L,
          estimatedPomodoros = 2,
        )
      )
      app.repository.getAllCourses().first().id
    }

    // 1. Schedule Today Timeline + Smart Gap Sheet
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("schedule_view_today").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("schedule_view_today").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("today_timeline_header_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("today_timeline_header_card").assertIsDisplayed()

    // 2. Timetable Course Detail absence stepper + Weekly PNG export button
    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("day_tab_$isoDay").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("day_tab_$isoDay").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("course_card_$courseId").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("course_card_$courseId").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("course_absence_inc_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("course_absence_inc_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("缺課紀錄：1 次").fetchSemanticsNodes().isNotEmpty()
    }
    // Transition from detail sheet to edit dialog and cancel cleanly
    composeTestRule.onNodeWithTag("course_detail_edit_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("取消").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("取消").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("course_detail_sheet").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.onNodeWithTag("toggle_timetable_view_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("weekly_export_png_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("weekly_export_png_button").assertIsDisplayed()

    // 3. Settings -> Reopen 3-step Onboarding Wizard
    composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("settings_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("settings_lazy_column")
      .performScrollToNode(hasTestTag("reopen_onboarding_button"))
    composeTestRule.onNodeWithTag("reopen_onboarding_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("onboarding_step_1").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("onboarding_step_2").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("onboarding_next_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("onboarding_finish_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("onboarding_finish_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("onboarding_wizard_sheet").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      runBlocking { app.repository.getPreferencesSnapshot().hasCompletedOnboarding }
    }
    val completed = runBlocking { app.repository.getPreferencesSnapshot().hasCompletedOnboarding }
    assertTrue(completed)
  }

  @Test
  fun `study digest does not claim weekly goal achieved when only rolling range exceeds target`() {
    val summary =
      com.example.domain.FocusGoalSummary(
        todayFocusMinutes = 40,
        dailyGoalMinutes = 60,
        weeklyFocusMinutes = 314,
        weeklyGoalMinutes = 450,
        currentStreakDays = 1,
      )
    val digest =
      StudyDigestCalculator.buildStudyDigest(
        rangeLabel = "近 7 天",
        totalFocusSecondsInRange = 1013 * 60,
        focusSessionCount = 12,
        completionRate = 0.6f,
        goalSummary = summary,
        heatmapCells = emptyList(),
        subjectInsights = emptyList(),
        subjectFocusStats = emptyList(),
      )
    assertTrue("Expected 本週 314 / 450 分 in headline: ${digest.headline}", digest.headline.contains("本週 314 / 450 分"))
    org.junit.Assert.assertFalse(
      "Must not falsely report weekly goal achieved: ${digest.headline}",
      digest.headline.contains("已達成") || digest.headline.contains("已超越"),
    )
  }

  @Test
  fun `today timeline deduplicates matching courses, linked tasks, and synced calendar events`() {
    val dayCal =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 10)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    val startMs = dayCal.timeInMillis
    val endMs = startMs + 3_600_000L
    val examTask =
      StudyTaskEntity(
        id = 1L,
        title = "熱力學期末考",
        courseName = "熱力學",
        categoryKey = TaskCategory.KEY_EXAM,
        startTimeMillis = startMs,
        dueTimeMillis = endMs,
        calendarEventId = 50L,
      )
    val dupTask = examTask.copy(id = 2L, calendarEventId = null)
    val course =
      CourseScheduleEntity(
        id = 10L,
        courseName = "藝術概論",
        semester = "114-2",
        dayOfWeek = 1,
        startMinuteOfDay = 10 * 60,
        endMinuteOfDay = 11 * 60,
        classroom = "二教 201",
      )
    val dupCourseEvent =
      com.example.data.model.LocalCalendarEvent(
        id = 51L,
        calendarId = 1L,
        calendarDisplayName = "個人日曆",
        calendarColor = 0,
        title = "[課程] 藝術概論",
        description = "",
        location = "二教 305",
        startTimeMillis = startMs,
        endTimeMillis = endMs,
        allDay = false,
        dirty = false,
      )
    val linkedExamEvent = dupCourseEvent.copy(id = 50L, title = "熱力學期末考")
    val unlinkedMatchingExamEvent = dupCourseEvent.copy(id = 52L, title = "熱力學期末考")

    val entries =
      com.example.ui.schedule.buildTodayTimelineEntries(
        uiState =
          com.example.ui.schedule.ScheduleUiState(
            allActiveTasks = listOf(examTask, dupTask),
            todayCourses = listOf(course, course.copy(id = 11L)),
            calendarEvents = listOf(dupCourseEvent, linkedExamEvent, unlinkedMatchingExamEvent),
          ),
        nowMillis = startMs,
      )
    assertEquals(1, entries.count { it is com.example.ui.schedule.TodayTimelineEntry.CourseEntry })
    assertEquals(1, entries.count { it is com.example.ui.schedule.TodayTimelineEntry.TaskEntry })
    assertEquals(0, entries.count { it is com.example.ui.schedule.TodayTimelineEntry.EventEntry })
  }

  @Test
  fun `migration 8 to 9 creates distraction logs, seeds templates, and supports custom templates`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_8_9_test.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
              object : SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_tasks` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `title` TEXT NOT NULL,
                      `courseName` TEXT NOT NULL,
                      `category` TEXT NOT NULL,
                      `priority` TEXT NOT NULL,
                      `notes` TEXT NOT NULL,
                      `startTimeMillis` INTEGER NOT NULL,
                      `dueTimeMillis` INTEGER NOT NULL,
                      `isCompleted` INTEGER NOT NULL,
                      `calendarEventId` INTEGER,
                      `syncEnabled` INTEGER NOT NULL,
                      `isDeleted` INTEGER NOT NULL,
                      `updatedAtMillis` INTEGER NOT NULL,
                      `lastSyncedAtMillis` INTEGER,
                      `lastSyncedHash` TEXT,
                      `reminderMinutesBefore` INTEGER,
                      `recurrenceRule` TEXT NOT NULL,
                      `estimatedPomodoros` INTEGER NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_tasks_isDeleted_dueTimeMillis` ON `study_tasks` (`isDeleted`, `dueTimeMillis`)"
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_tasks_calendarEventId` ON `study_tasks` (`calendarEventId`)"
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `course_schedules` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `courseName` TEXT NOT NULL,
                      `semester` TEXT NOT NULL,
                      `dayOfWeek` INTEGER NOT NULL,
                      `startMinuteOfDay` INTEGER NOT NULL,
                      `endMinuteOfDay` INTEGER NOT NULL,
                      `classroom` TEXT NOT NULL,
                      `instructor` TEXT NOT NULL,
                      `colorIndex` INTEGER NOT NULL,
                      `createdAtMillis` INTEGER NOT NULL,
                      `credits` REAL NOT NULL,
                      `absenceCount` INTEGER NOT NULL,
                      `maxAbsenceLimit` INTEGER NOT NULL,
                      `targetScore` TEXT NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_course_schedules_semester_dayOfWeek` ON `course_schedules` (`semester`, `dayOfWeek`)"
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `taskId` INTEGER,
                      `taskTitleSnapshot` TEXT,
                      `mode` TEXT NOT NULL,
                      `durationMinutes` INTEGER NOT NULL,
                      `actualElapsedSeconds` INTEGER NOT NULL,
                      `deviationSeconds` INTEGER NOT NULL,
                      `completedAtMillis` INTEGER NOT NULL,
                      `dateKey` TEXT NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pomodoro_sessions_dateKey_completedAtMillis` ON `pomodoro_sessions` (`dateKey`, `completedAtMillis`)"
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `task_categories` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `categoryKey` TEXT NOT NULL,
                      `name` TEXT NOT NULL,
                      `colorHex` INTEGER NOT NULL,
                      `sortOrder` INTEGER NOT NULL,
                      `isSystemFallback` INTEGER NOT NULL,
                      `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_categories_categoryKey` ON `task_categories` (`categoryKey`)"
                  )
                  StudyDatabase.seedDefaultCategories(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
              }
            )
            .build()
        )
    helper.writableDatabase.close()

    val migrated =
      Room.databaseBuilder(context, StudyDatabase::class.java, dbName)
        .addMigrations(StudyDatabase.MIGRATION_8_9, StudyDatabase.MIGRATION_9_10)
        .allowMainThreadQueries()
        .build()

    try {
      runBlocking {
        val templates = migrated.taskTemplateDao().getAll()
        assertEquals(3, templates.size)
        assertTrue(templates.any { it.recurrenceRule == TaskRecurrence.BIWEEKLY })

        val customId =
          migrated.taskTemplateDao().insert(
            TaskTemplateEntity(
              name = "自訂物理預習",
              defaultTitle = "普通物理習題",
              courseName = "普通物理",
              categoryKey = TaskCategory.KEY_HOMEWORK,
              priority = TaskPriority.HIGH,
              recurrenceRule = TaskRecurrence.WEEKLY,
              estimatedPomodoros = 2,
              defaultDurationMinutes = 60,
              isBuiltIn = false,
            )
          )
        assertEquals(4, migrated.taskTemplateDao().getAll().size)
        migrated.taskTemplateDao().deleteById(customId)
        assertEquals(3, migrated.taskTemplateDao().getAll().size)

        migrated.distractionLogDao().insert(
          DistractionLogEntity(
            dateKey = "2026-12-24",
            hourOfDay = 14,
            reason = DistractionReason.PHONE,
            note = "訊息干擾",
            courseName = "材料力學",
          )
        )
        val logs = migrated.distractionLogDao().getAll()
        assertEquals(1, logs.size)
        assertEquals(DistractionReason.PHONE, logs.first().reason)
      }
    } finally {
      migrated.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `exam readiness, distraction analyzer, weekly recap png, and semester comparison compute accurately`() {
    val cal =
      Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 10)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    val nowMs = cal.timeInMillis

    val examTask =
      StudyTaskEntity(
        id = 101L,
        title = "材料力學期末考",
        courseName = "材料力學",
        categoryKey = TaskCategory.KEY_EXAM,
        priority = TaskPriority.HIGH,
        startTimeMillis = nowMs + 2 * 86_400_000L,
        dueTimeMillis = nowMs + 3 * 86_400_000L,
        estimatedPomodoros = 10,
      )
    val recentFocus =
      PomodoroSessionEntity(
        id = 1L,
        taskId = 101L,
        taskTitleSnapshot = "材料力學期末考",
        mode = PomodoroMode.FOCUS,
        durationMinutes = 50,
        actualElapsedSeconds = 3000,
        deviationSeconds = 0,
        completedAtMillis = nowMs - 86_400_000L,
        dateKey = StudyRepository.todayDateKey(),
      )
    val examInsight =
      SubjectEstimationInsight(
        categoryKey = TaskCategory.KEY_EXAM,
        categoryName = "考試",
        colorHex = 0xFFB55464,
        plannedSeconds = 3000,
        actualSeconds = 3600,
        sessionCount = 3,
        errorRatePercent = 20,
      )

    val readiness =
      ExamReadinessCalculator.compute(
        tasks = listOf(examTask),
        courses = emptyList(),
        allFocusSessions = listOf(recentFocus),
        subjectInsights = listOf(examInsight),
        defaultPomodoroMinutes = 30,
        nowMillis = nowMs,
      )
    assertEquals(1, readiness.forecasts.size)
    assertTrue(readiness.forecasts.first().adjustedNeededHours > 5f)
    assertTrue(readiness.forecasts.first().remainingHours > 4f)
    assertTrue(readiness.forecasts.first().recommendedExtraDailyMinutes > 0)
    assertNotEquals(ScheduleHealthLevel.HEALTHY, readiness.healthLevel)
    assertTrue(readiness.headlineText.contains("材料力學期末考"))

    val distractionSummary =
      DistractionAnalyzer.summarize(
        listOf(
          DistractionLogEntity(dateKey = "2026-12-24", hourOfDay = 13, reason = DistractionReason.PHONE),
          DistractionLogEntity(dateKey = "2026-12-24", hourOfDay = 15, reason = DistractionReason.PHONE),
          DistractionLogEntity(dateKey = "2026-12-24", hourOfDay = 21, reason = DistractionReason.FATIGUE),
        )
      )
    assertEquals(3, distractionSummary.totalCount)
    assertEquals(DistractionReason.PHONE, distractionSummary.topReason)
    assertEquals("12:00–16:00", distractionSummary.peakBucketLabel)
    assertEquals(2, distractionSummary.peakBucketCount)

    val doneTask = examTask.copy(id = 102L, title = "已完成作業", isCompleted = true, updatedAtMillis = nowMs)
    val recap =
      WeeklyRecapCalculator.computeForRollingWeek(
        allSessions = listOf(recentFocus),
        tasks = listOf(examTask, doneTask),
        dailyGoalMinutes = 60,
        weeklyGoalMinutes = 300,
        nowMillis = nowMs,
      )
    assertEquals(3000, recap.totalFocusSeconds)
    assertEquals(1, recap.completedTasksCount)
    assertEquals("材料力學", recap.topCourseName)

    val recapBitmap = WeeklyRecapPngExporter.renderRecapBitmap(recap)
    val pngOut = ByteArrayOutputStream()
    WeeklyRecapPngExporter.writeBitmapPng(recapBitmap, pngOut)
    recapBitmap.recycle()
    val pngBytes = pngOut.toByteArray()
    assertEquals(0x89.toByte(), pngBytes[0])
    assertEquals(0x50.toByte(), pngBytes[1])

    val semComparison =
      SemesterComparisonCalculator.computeComparison(
        allCourses =
          listOf(
            CourseScheduleEntity(
              id = 1L,
              courseName = "高等微積分",
              semester = "114-2",
              dayOfWeek = 1,
              startMinuteOfDay = 9 * 60,
              endMinuteOfDay = 12 * 60,
            ),
            CourseScheduleEntity(
              id = 2L,
              courseName = "微積分甲",
              semester = "114-1",
              dayOfWeek = 1,
              startMinuteOfDay = 9 * 60,
              endMinuteOfDay = 11 * 60,
            ),
          ),
        availableSemesters = listOf("114-2", "114-1"),
        selectedSemester = "114-2",
      )
    assertNotNull(semComparison)
    assertEquals("114-2", semComparison!!.currentSemester)
    assertEquals("114-1", semComparison.previousSemester)
    assertEquals(1.0f, semComparison.weeklyClassHoursDelta, 0.05f)
  }

  @Test
  fun `backup codec roundtrips distraction logs and templates and repository shifts task dates`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    val backup =
      StudyBackupData(
        categories = TaskCategoryEntity.defaults(),
        tasks = emptyList(),
        courses = emptyList(),
        pomodoroSessions = emptyList(),
        preferences = SyncPreferencesState(),
        distractionLogs =
          listOf(
            DistractionLogEntity(
              id = 7L,
              timestampMillis = now,
              dateKey = "2026-12-24",
              hourOfDay = 14,
              reason = DistractionReason.INTERRUPTION,
              note = "同學詢問實驗",
              courseName = "材料力學",
            )
          ),
        taskTemplates =
          listOf(
            TaskTemplateEntity(
              id = 9L,
              name = "雙週報告",
              defaultTitle = "雙週進度報告",
              courseName = "專題研究",
              categoryKey = TaskCategory.KEY_PROJECT,
              priority = TaskPriority.HIGH,
              recurrenceRule = TaskRecurrence.BIWEEKLY,
              estimatedPomodoros = 3,
              defaultDurationMinutes = 90,
            )
          ),
      )
    val encoded = StudyBackupCodec.encode(backup)
    val decoded = StudyBackupCodec.decode(encoded).getOrThrow().data
    assertEquals(1, decoded.distractionLogs.size)
    assertEquals(DistractionReason.INTERRUPTION, decoded.distractionLogs.first().reason)
    assertEquals(1, decoded.taskTemplates.size)
    assertEquals(TaskRecurrence.BIWEEKLY, decoded.taskTemplates.first().recurrenceRule)

    runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      val savedId =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "甘特拖曳測試任務",
            startTimeMillis = now,
            dueTimeMillis = now + 3_600_000L,
          )
        )
      val shifted = app.repository.rescheduleTaskByDays(savedId, 2)
      assertTrue(shifted)
      val updated = app.repository.getActiveTasksOnce().first { it.id == savedId }
      assertTrue(updated.startTimeMillis >= now + 2 * 86_400_000L - 3_600_000L)
    }
  }

  @Test
  fun `ui flows cover course detail start pomodoro, template editor, distraction logging, and analytics cards`() {
    val app = composeTestRule.activity.application as StudyPlannerApplication
    val cal = Calendar.getInstance()
    val isoDay =
      when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        else -> 7
      }
    val now = System.currentTimeMillis()
    val courseId = runBlocking {
      app.repository.activeTasks.first().forEach { app.repository.deleteTask(it.id) }
      app.repository.clearCourses()
      app.pomodoroController.awaitInitialRestore()
      app.pomodoroController.resetTimer()
      app.repository.ensureTemplatesSeeded()
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "材料力學",
          semester = "114-2",
          dayOfWeek = isoDay,
          startMinuteOfDay = 9 * 60,
          endMinuteOfDay = 11 * 60,
          credits = 3f,
        )
      )
      app.repository.saveTask(
        StudyTaskEntity(
          title = "材料力學期末考",
          courseName = "材料力學",
          categoryKey = TaskCategory.KEY_EXAM,
          priority = TaskPriority.HIGH,
          startTimeMillis = now + 86_400_000L,
          dueTimeMillis = now + 2 * 86_400_000L,
          estimatedPomodoros = 4,
        )
      )
      app.repository.getAllCourses().first().id
    }

    // 1. Schedule editor shows built-in templates and biweekly recurrence
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("add_task_fab").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("add_task_fab").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("open_template_library_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("open_template_library_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("預估番茄鐘數").performScrollTo()
    composeTestRule.onNodeWithTag("task_recurrence_biweekly").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("取消").performScrollTo().performClick()

    // 2. Timetable CourseDetailBottomSheet shows unfinished task and launches Pomodoro
    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("day_tab_$isoDay").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("day_tab_$isoDay").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("course_card_$courseId").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("course_card_$courseId").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("course_detail_start_pomodoro_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("course_detail_start_pomodoro_button").performScrollTo().performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("pomodoro_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("pomodoro_lazy_column").performScrollToNode(hasTestTag("bind_task_card"))
    composeTestRule.onAllNodes(hasText("材料力學期末考", substring = true))[0].assertIsDisplayed()

    // 3. Start Pomodoro & log a distraction via "被打斷" dialog
    composeTestRule.onNodeWithTag("pomodoro_lazy_column").performScrollToNode(hasTestTag("pomodoro_start_pause_button"))
    composeTestRule.onNodeWithTag("pomodoro_start_pause_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("pomodoro_distraction_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("pomodoro_lazy_column").performScrollToNode(hasTestTag("pomodoro_distraction_button"))
    composeTestRule.onNodeWithTag("pomodoro_distraction_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("distraction_reason_dialog").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("distraction_reason_fatigue").performClick()
    composeTestRule.onNodeWithTag("confirm_distraction_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("distraction_reason_dialog").fetchSemanticsNodes().isEmpty()
    }
    app.pomodoroController.resetTimer()

    // 4. Analytics shows ExamReadinessCard, WeeklyRecapCard, and DistractionInsightsCard
    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("analytics_exam_readiness_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("analytics_exam_readiness_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("analytics_weekly_recap_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("analytics_page_tab_4").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("analytics_distraction_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("analytics_distraction_card").performScrollTo().assertIsDisplayed()
  }
}
