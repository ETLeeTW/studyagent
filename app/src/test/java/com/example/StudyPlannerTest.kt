package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import com.example.data.local.seedDefaultCategories
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.backup.AutoBackupRetention
import com.example.data.backup.BackupDocumentEntry
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.preferences.SyncPreferencesRepository
import com.example.data.reminder.TaskReminderAlarmReceiver
import com.example.data.reminder.TaskReminderNotificationHelper
import com.example.data.reminder.TaskReminderScheduler
import com.example.data.repository.StudyRepository
import com.example.domain.ChecklistItem
import com.example.domain.CsvTimetableParser
import com.example.domain.FocusGoalCalculator
import com.example.domain.NotesChecklistCodec
import com.example.domain.ScheduleBatchParser
import com.example.domain.ScheduleImportFormat
import com.example.domain.SessionDeviationSummary
import com.example.domain.StudyBackupCodec
import com.example.domain.TaskConflictDetector
import com.example.domain.breakOnly
import com.example.domain.focusOnly
import com.example.ui.pomodoro.PomodoroAlarmScheduler
import com.example.ui.pomodoro.PomodoroLiveState
import com.example.ui.pomodoro.PomodoroNotificationHelper
import com.example.ui.pomodoro.PomodoroRecoveryReceiver
import com.example.ui.pomodoro.PomodoroTimerController
import com.example.ui.pomodoro.PomodoroTimerSnapshot
import com.example.ui.pomodoro.PomodoroTimerStateStore
import com.example.ui.schedule.SCHEDULE_PAGE_SIZE
import com.example.ui.schedule.ScheduleFilterState
import com.example.ui.schedule.TaskDueDateFilter
import com.example.ui.schedule.TaskSortOption
import com.example.ui.schedule.TaskStatusFilter
import com.example.ui.schedule.TaskSyncFilter
import com.example.ui.schedule.filterAndSortTasks
import com.example.util.StudyFormatters
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyPlannerTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  private lateinit var db: StudyDatabase

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).allowMainThreadQueries().build()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `csv parser parses utf8 bom sample and rejects invalid rows`() {
    val raw =
      "\uFEFF課程名稱,星期,開始時間,結束時間,教室,教師\n" +
        "\"演算法, 進階\",週一,09:10,12:00,資電204,王老師\n" +
        "資料科學,Tue,13:10,15:00,工館101,李老師\n" +
        "錯誤時間,週三,15:00,14:00,R1,張老師"

    val result = CsvTimetableParser.parse(raw)
    assertTrue(result.skippedHeader)
    assertEquals(2, result.courses.size)
    assertEquals(1, result.errors.size)
    assertEquals("演算法, 進階", result.courses[0].courseName)
    assertEquals(1, result.courses[0].dayOfWeek)
    assertEquals(550, result.courses[0].startMinuteOfDay)
    assertEquals(2, result.courses[1].dayOfWeek)
  }

  @Test
  fun `room dao inserts tasks and records pomodoro sessions`() = runBlocking {
    val now = System.currentTimeMillis()
    val taskId =
      db.studyTaskDao()
        .insert(
          StudyTaskEntity(
            title = "期末專案簡報",
            courseName = "軟體工程",
            categoryKey = TaskCategory.KEY_PRESENTATION,
            priority = TaskPriority.HIGH,
            startTimeMillis = now,
            dueTimeMillis = now + 3600_000L,
          )
        )
    val active = db.studyTaskDao().observeActiveTasks().first()
    assertEquals(1, active.size)
    assertEquals("期末專案簡報", active.first().title)

    val todayKey = StudyRepository.todayDateKey()
    db.pomodoroSessionDao()
      .insert(
        PomodoroSessionEntity(
          taskId = taskId,
          taskTitleSnapshot = "期末專案簡報",
          mode = PomodoroMode.FOCUS,
          durationMinutes = 25,
          dateKey = todayKey,
        )
      )
    val sessions = db.pomodoroSessionDao().observeTodayFocusSessions(todayKey).first()
    assertEquals(1, sessions.size)
    assertEquals(25, sessions.first().durationMinutes)
  }

  @Test
  fun `preferences default to all calendars visible and dedicated calendar enabled`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefsRepo = SyncPreferencesRepository(context)
    val initial = prefsRepo.getSnapshot()
    assertTrue(initial.useDedicatedCalendarForNewTasks)
    assertTrue(initial.hiddenCalendarIds.isEmpty())

    prefsRepo.setCalendarVisible(42L, false)
    val afterHide = prefsRepo.getSnapshot()
    assertTrue("42" in afterHide.hiddenCalendarIds)

    prefsRepo.showAllCalendars()
    val afterReset = prefsRepo.getSnapshot()
    assertFalse("42" in afterReset.hiddenCalendarIds)
  }

  @Test
  fun `notes checklist codec parses toggles and encodes subtasks cleanly`() {
    val encoded =
      NotesChecklistCodec.encode(
        checklist =
          listOf(
            ChecklistItem("1", "整理實驗數據", false),
            ChecklistItem("2", "製作簡報圖表", true),
          ),
        plainNotes = "週五前找助教討論",
      )
    val parsed = NotesChecklistCodec.parse(encoded)
    assertEquals(2, parsed.checklist.size)
    assertEquals(1, parsed.completedCount)
    assertEquals("整理實驗數據", parsed.checklist[0].text)
    assertFalse(parsed.checklist[0].isChecked)
    assertTrue(parsed.checklist[1].isChecked)
    assertEquals("週五前找助教討論", parsed.plainNotes)

    val toggled = NotesChecklistCodec.toggleItemAt(encoded, 0)
    val afterToggle = NotesChecklistCodec.parse(toggled)
    assertEquals(2, afterToggle.completedCount)
    assertTrue(afterToggle.checklist[0].isChecked)
  }

  @Test
  fun `bottom navigation switches across all tabs including checklist gantt and calendar view`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_task_fab").assertIsDisplayed()

    // Create task with checklist sub-items
    composeTestRule.onNodeWithTag("add_task_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("task_title_input").performTextInput("測試任務")
    composeTestRule.onNodeWithTag("new_checklist_item_input").performScrollTo().performTextInput("確認題目範圍")
    composeTestRule.onNodeWithTag("add_checklist_item_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("new_checklist_item_input").performScrollTo().performTextInput("完成初稿")
    composeTestRule.onNodeWithTag("add_checklist_item_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("save_task_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    // Wait for Room Flow emission (empty state disappears) and scroll task card well above the floating toolbar
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    // Verify checklist items render on card and can be toggled inline
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("schedule_lazy_column").performScrollToNode(hasText("測試任務"))
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("確認題目範圍").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithText("確認題目範圍")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("待辦 1/2").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("schedule_lazy_column").performScrollToNode(hasText("待辦 1/2"))
    composeTestRule.onNodeWithText("待辦 1/2").assertIsDisplayed()

    // Switch to Gantt View and test zoom range switching
    composeTestRule.onNodeWithTag("schedule_view_gantt").performClick()
    waitForTagDisplayed("gantt_controls_card")
    composeTestRule.onNodeWithTag("gantt_zoom_7").performClick()
    composeTestRule.onNodeWithTag("gantt_zoom_30").performClick()
    composeTestRule.onNodeWithTag("gantt_today_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("schedule_lazy_column").performScrollToNode(hasTestTag("gantt_chart_board"))
    waitForTagDisplayed("gantt_chart_board")

    // Switch to Calendar View in Schedule tab and open Calendar Visibility Filter sheet
    composeTestRule.onNodeWithTag("schedule_view_calendar").performClick()
    waitForTagDisplayed("monthly_calendar_card")
    composeTestRule.onNodeWithTag("schedule_lazy_column").performScrollToNode(hasTestTag("monthly_calendar_card"))
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("open_calendar_filter_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagDisplayed("show_all_calendars_button")
    composeTestRule.onNodeWithTag("show_all_calendars_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("close_calendar_filter_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("nav_tab_pomodoro").performClick()
    waitForTagDisplayed("pomodoro_timer_text")

    // Test Full-Screen Timer option and exit
    composeTestRule.onNodeWithTag("pomodoro_fullscreen_button").performClick()
    waitForTagDisplayed("pomodoro_fullscreen_container")
    composeTestRule.onNodeWithTag("fullscreen_pomodoro_timer_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("exit_fullscreen_button").performClick()
    composeTestRule.waitForIdle()
    assertTrue(
      composeTestRule.onAllNodesWithTag("pomodoro_fullscreen_container").fetchSemanticsNodes().isEmpty()
    )

    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    waitForTagDisplayed("open_csv_import_button")

    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    waitForTagDisplayed("analytics_hero_card")
    composeTestRule.onNodeWithTag("analytics_all_time_focus_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("analytics_range_dropdown").performClick()
    waitForTagDisplayed("analytics_range_1")
    composeTestRule.onNodeWithTag("analytics_range_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("analytics_page_tab_2").performClick()
    composeTestRule.waitForIdle()
    waitForTagDisplayed("focus_deviation_card")
    composeTestRule.onNodeWithTag("focus_deviation_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("analytics_page_tab_3").performClick()
    composeTestRule.waitForIdle()
    waitForTagExists("category_completion_chart_card")
    composeTestRule.onNodeWithTag("category_completion_chart_card").performScrollTo().assertIsDisplayed()

    // Navigate to Settings tab (formerly Sync) and test theme, orientation, and dropdown controls
    composeTestRule.onNodeWithTag("nav_tab_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_screen_title").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_mode_dark").performClick()
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("theme_palette_dropdown")
      .performScrollTo()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagDisplayed("palette_option_terracotta")
    composeTestRule.onNodeWithTag("palette_option_terracotta").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("orientation_landscape").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("orientation_auto").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithTag("settings_lazy_column")
      .performScrollToNode(hasTestTag("grant_calendar_permission_button"))
    composeTestRule.onNodeWithTag("grant_calendar_permission_button").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("settings_lazy_column")
      .performScrollToNode(hasTestTag("conflict_strategy_dropdown"))
    composeTestRule
      .onNodeWithTag("conflict_strategy_dropdown")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagDisplayed("strategy_app_wins")
    composeTestRule.onNodeWithTag("strategy_app_wins").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("auto_sync_switch").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("auto_sync_interval_dropdown").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("auto_sync_interval_dropdown").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `formatters and session helpers compute overtime and deviation accurately`() {
    assertEquals("01:30", StudyFormatters.formatTimerRemaining(90))
    assertEquals("+01:15", StudyFormatters.formatTimerRemaining(-75))
    assertEquals("2 分 32 秒", StudyFormatters.formatDurationSeconds(152))
    assertEquals("準時（0 秒）", StudyFormatters.formatDeviationSeconds(0))
    assertEquals("+1 分 15 秒", StudyFormatters.formatDeviationSeconds(75))
    assertEquals("-45 秒", StudyFormatters.formatDeviationSeconds(-45))

    val legacySession =
      PomodoroSessionEntity(
        mode = PomodoroMode.FOCUS,
        durationMinutes = 25,
        actualElapsedSeconds = 0,
        deviationSeconds = 0,
        dateKey = "2026-12-17",
      )
    assertEquals(1500, legacySession.effectiveActualSeconds())

    val trackedSession =
      PomodoroSessionEntity(
        mode = PomodoroMode.FOCUS,
        durationMinutes = 26,
        actualElapsedSeconds = 1575,
        deviationSeconds = 75,
        dateKey = "2026-12-17",
      )
    assertEquals(1575, trackedSession.effectiveActualSeconds())
    assertEquals(1500, trackedSession.inferredPlannedSeconds())
  }

  @Test
  fun `database migration from v2 to v4 preserves all tasks courses and sessions`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_test_v2_to_v4.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
              object : SupportSQLiteOpenHelper.Callback(2) {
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
                      `lastSyncedHash` TEXT
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `course_schedules` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `courseName` TEXT NOT NULL,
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
                    """
                    CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `taskId` INTEGER,
                      `taskTitleSnapshot` TEXT,
                      `mode` TEXT NOT NULL,
                      `durationMinutes` INTEGER NOT NULL,
                      `completedAtMillis` INTEGER NOT NULL,
                      `dateKey` TEXT NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "INSERT INTO `study_tasks` VALUES (1, '舊版作業', '計算機概論', 'HOMEWORK', 'HIGH', '', 1000, 2000, 0, NULL, 1, 0, 1000, NULL, NULL)"
                  )
                  db.execSQL(
                    "INSERT INTO `course_schedules` VALUES (1, '線性代數', 1, 550, 660, 'E101', '陳教授', 0, 1000)"
                  )
                  db.execSQL(
                    "INSERT INTO `pomodoro_sessions` VALUES (1, 1, '舊版作業', 'FOCUS', 25, 1500, '2026-12-17')"
                  )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
              }
            )
            .build()
        )
    helper.writableDatabase.close()

    val migratedDb =
      Room.databaseBuilder(context, StudyDatabase::class.java, dbName)
        .addMigrations(
          StudyDatabase.MIGRATION_1_2,
          StudyDatabase.MIGRATION_2_3,
          StudyDatabase.MIGRATION_3_4,
          StudyDatabase.MIGRATION_4_5,
          StudyDatabase.MIGRATION_5_6,
          StudyDatabase.MIGRATION_6_7,
          StudyDatabase.MIGRATION_7_8,
          StudyDatabase.MIGRATION_8_9,
          StudyDatabase.MIGRATION_9_10,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val tasks = migratedDb.studyTaskDao().observeActiveTasks().first()
      assertEquals(1, tasks.size)
      assertEquals("舊版作業", tasks.first().title)

      val courses = migratedDb.courseScheduleDao().getAllCourses()
      assertEquals(1, courses.size)
      assertEquals("線性代數", courses.first().courseName)
      assertEquals("114-2", courses.first().semester)

      val sessions = migratedDb.pomodoroSessionDao().observeAllFocusSessions().first()
      assertEquals(1, sessions.size)
      assertEquals(25, sessions.first().durationMinutes)
      assertEquals(0, sessions.first().actualElapsedSeconds)
      assertEquals(1500, sessions.first().effectiveActualSeconds())
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `schedule batch parser parses csv and json with checklists and validation errors`() {
    val csvRaw =
      "\uFEFF標題,課程,類型,優先順序,開始時間,結束時間,備註,待辦事項\n" +
        "\"演算法, 進階報告\",演算法,簡報,高,2026-12-20 14:00,2026-12-20 16:00,準備投影片,草擬大綱;製作圖表\n" +
        "錯誤排程,資料結構,作業,中,2026-12-20 18:00,2026-12-20 17:00,,\n"

    val csvResult = ScheduleBatchParser.parse(csvRaw)
    assertEquals(ScheduleImportFormat.CSV, csvResult.detectedFormat)
    assertEquals(1, csvResult.tasks.size)
    assertEquals(1, csvResult.errors.size)
    assertEquals("演算法, 進階報告", csvResult.tasks.first().title)
    assertEquals(TaskCategory.KEY_PRESENTATION, csvResult.tasks.first().categoryKey)
    assertEquals(TaskPriority.HIGH, csvResult.tasks.first().priority)
    val csvParsedNotes = NotesChecklistCodec.parse(csvResult.tasks.first().notes)
    assertEquals(2, csvParsedNotes.checklist.size)
    assertEquals("準備投影片", csvParsedNotes.plainNotes)

    val jsonRaw =
      """
      {
        "tasks": [
          {
            "title": "作業系統期中考複習",
            "courseName": "作業系統",
            "category": "EXAM",
            "priority": "高",
            "startTime": "2026-12-22T09:00",
            "dueTime": "2026-12-22T12:00",
            "notes": "重點複習排程演算法",
            "checklist": ["看第 4 章", "寫習題"]
          }
        ]
      }
      """.trimIndent()

    val jsonResult = ScheduleBatchParser.parse(jsonRaw)
    assertEquals(ScheduleImportFormat.JSON, jsonResult.detectedFormat)
    assertEquals(1, jsonResult.tasks.size)
    assertTrue(jsonResult.errors.isEmpty())
    val jsonTask = jsonResult.tasks.first()
    assertEquals("作業系統期中考複習", jsonTask.title)
    assertEquals(TaskCategory.KEY_EXAM, jsonTask.categoryKey)
    assertEquals(TaskPriority.HIGH, jsonTask.priority)
    assertEquals(2, NotesChecklistCodec.parse(jsonTask.notes).checklist.size)
  }

  @Test
  fun `add schedule sheet supports priority slider and csv json batch upload flow`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_task_fab").performClick()
    composeTestRule.waitForIdle()

    // Test Priority Slider across LOW / MEDIUM / HIGH levels
    composeTestRule.onNodeWithTag("priority_slider").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("priority_slider_medium").assertIsSelected()
    composeTestRule.onNodeWithTag("priority_slider_high").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("priority_slider_high").assertIsSelected()
    composeTestRule.onNodeWithTag("priority_slider_low").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("priority_slider_low").assertIsSelected()

    composeTestRule.onNodeWithTag("task_editor_tab_batch_upload").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pick_schedule_file_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("schedule_batch_input").assertIsDisplayed()

    composeTestRule.onNodeWithTag("schedule_sample_json_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("schedule_batch_preview_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_schedule_import_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasText("軟體工程期末專題規劃"))
    composeTestRule.onNodeWithText("軟體工程期末專題規劃").assertIsDisplayed()
  }

  @Test
  fun `pomodoro session task binding can be reassigned to another task or free focus`() = runBlocking {
    val now = System.currentTimeMillis()
    val taskAId =
      db.studyTaskDao()
        .insert(
          StudyTaskEntity(
            title = "線代作業三",
            courseName = "線性代數",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            priority = TaskPriority.MEDIUM,
            startTimeMillis = now,
            dueTimeMillis = now + 3600_000L,
          )
        )
    val taskBId =
      db.studyTaskDao()
        .insert(
          StudyTaskEntity(
            title = "演算法報告",
            courseName = "演算法",
            categoryKey = TaskCategory.KEY_PRESENTATION,
            priority = TaskPriority.HIGH,
            startTimeMillis = now,
            dueTimeMillis = now + 7200_000L,
          )
        )
    val todayKey = StudyRepository.todayDateKey()
    val sessionId =
      db.pomodoroSessionDao()
        .insert(
          PomodoroSessionEntity(
            taskId = taskAId,
            taskTitleSnapshot = "線代作業三",
            mode = PomodoroMode.FOCUS,
            durationMinutes = 25,
            dateKey = todayKey,
          )
        )

    val taskBSyncId = db.studyTaskDao().getTaskById(taskBId)?.syncId
    db.pomodoroSessionDao().updateTaskBinding(
      sessionId = sessionId,
      taskId = taskBId,
      taskSyncId = taskBSyncId,
      taskTitleSnapshot = "演算法報告",
      updatedAtMillis = now + 10L,
    )
    val afterReassign = db.pomodoroSessionDao().observeTodayFocusSessions(todayKey).first().single()
    assertEquals(taskBId, afterReassign.taskId)
    assertEquals("演算法報告", afterReassign.taskTitleSnapshot)

    db.pomodoroSessionDao().updateTaskBinding(
      sessionId = sessionId,
      taskId = null,
      taskSyncId = null,
      taskTitleSnapshot = null,
      updatedAtMillis = now + 1L,
    )
    val afterClear = db.pomodoroSessionDao().observeTodayFocusSessions(todayKey).first().single()
    assertNull(afterClear.taskId)
    assertNull(afterClear.taskTitleSnapshot)
  }

  @Test
  fun `pomodoro live notification meets android 16 live update requirements across states`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // 1. NORMAL running countdown
    val runningSnapshot =
      PomodoroTimerSnapshot(
        mode = PomodoroMode.FOCUS,
        totalSeconds = 1500,
        remainingSeconds = 1200,
        elapsedSeconds = 300,
        isRunning = true,
        isOvertime = false,
        boundTaskTitle = "作業系統複習",
      )
    assertEquals(PomodoroLiveState.NORMAL, PomodoroNotificationHelper.resolveLiveState(runningSnapshot))
    val runningNotification = PomodoroNotificationHelper.buildLiveNotification(context, runningSnapshot)
    assertTrue((runningNotification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
    assertTrue(runningNotification.extras.getBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))
    assertFalse(runningNotification.extras.getBoolean(Notification.EXTRA_COLORIZED, false))
    assertTrue((runningNotification.flags and Notification.FLAG_GROUP_SUMMARY) == 0)
    assertTrue(runningNotification.contentView == null)
    assertTrue(runningNotification.deleteIntent != null)
    assertTrue(!runningNotification.extras.getCharSequence(Notification.EXTRA_TITLE).isNullOrBlank())
    assertEquals("20:00", runningNotification.shortCriticalText)
    assertEquals(PomodoroNotificationHelper.COLOR_FOCUS, runningNotification.color)
    assertTrue(runningNotification.shortCriticalText!!.length < 7)

    // 2. ENDING_SOON running countdown (within final 2 minutes for 25m focus)
    val endingSoonSnapshot =
      runningSnapshot.copy(
        remainingSeconds = 90,
        elapsedSeconds = 1410,
        isRunning = true,
        isOvertime = false,
      )
    assertEquals(PomodoroLiveState.ENDING_SOON, PomodoroNotificationHelper.resolveLiveState(endingSoonSnapshot))
    val endingSoonNotification = PomodoroNotificationHelper.buildLiveNotification(context, endingSoonSnapshot)
    assertTrue((endingSoonNotification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
    assertTrue(endingSoonNotification.extras.getBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))
    assertEquals("剩1:30", endingSoonNotification.shortCriticalText)
    assertEquals(PomodoroNotificationHelper.COLOR_ENDING_SOON, endingSoonNotification.color)
    assertTrue(
      endingSoonNotification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("即將結束")
    )
    assertTrue(endingSoonNotification.shortCriticalText!!.length < 7)

    // 3. ENDED completed session notification (dismissible, full progress, green accent)
    val endedSnapshot =
      runningSnapshot.copy(
        remainingSeconds = 0,
        elapsedSeconds = 1500,
        isRunning = false,
        isOvertime = false,
        isEnded = true,
      )
    assertEquals(PomodoroLiveState.ENDED, PomodoroNotificationHelper.resolveLiveState(endedSnapshot))
    val endedNotification = PomodoroNotificationHelper.buildLiveNotification(context, endedSnapshot)
    assertTrue((endedNotification.flags and Notification.FLAG_ONGOING_EVENT) == 0)
    assertTrue((endedNotification.flags and Notification.FLAG_AUTO_CANCEL) != 0)
    assertFalse(endedNotification.extras.getBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))
    assertEquals("已結束", endedNotification.shortCriticalText)
    assertEquals(PomodoroNotificationHelper.COLOR_ENDED, endedNotification.color)
    assertTrue(endedNotification.shortCriticalText!!.length < 7)

    // 4. OVERTIME counting up past target
    val overtimeSnapshot =
      runningSnapshot.copy(
        remainingSeconds = -75,
        elapsedSeconds = 1575,
        isRunning = true,
        isOvertime = true,
      )
    assertEquals(PomodoroLiveState.OVERTIME, PomodoroNotificationHelper.resolveLiveState(overtimeSnapshot))
    val overtimeNotification = PomodoroNotificationHelper.buildLiveNotification(context, overtimeSnapshot)
    assertFalse(overtimeNotification.extras.getBoolean(Notification.EXTRA_COLORIZED, false))
    assertTrue(overtimeNotification.extras.getBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))
    assertEquals("+01:15", overtimeNotification.shortCriticalText)
    assertEquals(PomodoroNotificationHelper.COLOR_OVERTIME, overtimeNotification.color)

    // 5. PAUSED frozen state
    val pausedSnapshot =
      runningSnapshot.copy(
        isRunning = false,
        isOvertime = false,
      )
    assertEquals(PomodoroLiveState.PAUSED, PomodoroNotificationHelper.resolveLiveState(pausedSnapshot))
    val pausedNotification = PomodoroNotificationHelper.buildLiveNotification(context, pausedSnapshot)
    assertEquals("已暫停", pausedNotification.shortCriticalText)
    assertEquals(PomodoroNotificationHelper.COLOR_PAUSED, pausedNotification.color)
    assertTrue(pausedNotification.extras.getBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, false))

    // Verify all 5 states use distinct notification icon resources and colors
    val distinctIcons = PomodoroLiveState.entries.map { PomodoroNotificationHelper.iconResForState(it) }.toSet()
    val distinctColors =
      PomodoroLiveState.entries.map { PomodoroNotificationHelper.accentColorForState(PomodoroMode.FOCUS, it) }.toSet()
    assertEquals(5, distinctIcons.size)
    assertEquals(5, distinctColors.size)
  }

  @Test
  fun `active pomodoro session is not interrupted by mode duration or task bind switches`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val controller = PomodoroTimerController(appContext = context, repository = app.repository)
    try {
      // Idle mode switch works normally
      controller.selectMode(PomodoroMode.SHORT_BREAK)
      assertEquals(PomodoroMode.SHORT_BREAK, controller.state.value.mode)

      // Start active short break session
      controller.startOrPause()
      assertTrue(controller.state.value.isRunning)

      // Attempting to switch mode (different or same) must not truncate active session
      controller.selectMode(PomodoroMode.FOCUS)
      assertEquals(PomodoroMode.SHORT_BREAK, controller.state.value.mode)
      assertTrue(controller.state.value.isRunning)

      controller.selectMode(PomodoroMode.SHORT_BREAK)
      assertEquals(PomodoroMode.SHORT_BREAK, controller.state.value.mode)
      assertTrue(controller.state.value.isRunning)

      // Binding a task from another tab must not interrupt an active break session
      controller.bindTaskById(taskId = 99L, taskTitle = "線代作業")
      assertEquals(PomodoroMode.SHORT_BREAK, controller.state.value.mode)
      assertTrue(controller.state.value.isRunning)
      assertEquals(99L, controller.state.value.boundTaskId)

      // Resetting stops the session and unlocks mode switching again
      controller.resetTimer()
      assertFalse(controller.state.value.isRunning)
      assertEquals(0, controller.state.value.elapsedSeconds)

      controller.selectMode(PomodoroMode.FOCUS)
      assertEquals(PomodoroMode.FOCUS, controller.state.value.mode)

      // Active focus session must not be truncated by selectFocusDuration
      controller.startOrPause()
      val runningTotal = controller.state.value.totalSeconds
      controller.selectFocusDuration(45)
      assertTrue(controller.state.value.isRunning)
      assertEquals(runningTotal, controller.state.value.totalSeconds)

      controller.resetTimer()
    } finally {
      controller.disposeForTest()
    }
  }

  @Test
  fun `focus and break overtime and early finish deviations are calculated separately`() = runBlocking {
    val todayKey = StudyRepository.todayDateKey()
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(
        mode = PomodoroMode.FOCUS,
        durationMinutes = 28,
        actualElapsedSeconds = 1680,
        deviationSeconds = 180, // +3 min overtime
        dateKey = todayKey,
      )
    )
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(
        mode = PomodoroMode.FOCUS,
        durationMinutes = 22,
        actualElapsedSeconds = 1320,
        deviationSeconds = -180, // -3 min early (nets to 0, but counts stay separate!)
        dateKey = todayKey,
      )
    )
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(
        mode = PomodoroMode.SHORT_BREAK,
        durationMinutes = 7,
        actualElapsedSeconds = 420,
        deviationSeconds = 120, // +2 min overtime
        dateKey = todayKey,
      )
    )
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(
        mode = PomodoroMode.LONG_BREAK,
        durationMinutes = 14,
        actualElapsedSeconds = 840,
        deviationSeconds = -60, // -1 min early
        dateKey = todayKey,
      )
    )
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(
        mode = PomodoroMode.SHORT_BREAK,
        durationMinutes = 5,
        actualElapsedSeconds = 300,
        deviationSeconds = 0, // on time
        dateKey = todayKey,
      )
    )

    val allToday = db.pomodoroSessionDao().observeTodayAllSessions(todayKey).first()
    assertEquals(5, allToday.size)

    val focusSummary = SessionDeviationSummary.fromSessions(allToday.focusOnly())
    assertEquals(2, focusSummary.sessionCount)
    assertEquals(1, focusSummary.overtimeCount)
    assertEquals(180, focusSummary.totalOvertimeSeconds)
    assertEquals(1, focusSummary.earlyCount)
    assertEquals(180, focusSummary.totalEarlySeconds)
    assertEquals(0, focusSummary.onTimeCount)
    assertEquals(0, focusSummary.totalDeviationSeconds)

    val breakSummary = SessionDeviationSummary.fromSessions(allToday.breakOnly())
    assertEquals(3, breakSummary.sessionCount)
    assertEquals(1, breakSummary.overtimeCount)
    assertEquals(120, breakSummary.totalOvertimeSeconds)
    assertEquals(1, breakSummary.earlyCount)
    assertEquals(60, breakSummary.totalEarlySeconds)
    assertEquals(1, breakSummary.onTimeCount)
    assertEquals(60, breakSummary.totalDeviationSeconds)
  }

  @Test
  fun `schedule filter and sort supports search multi select due date sync and sort options`() {
    val cal = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.DECEMBER, 19, 12, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val now = cal.timeInMillis
    val oneHour = 3600_000L
    val oneDay = 24 * oneHour

    val taskTodayOverdue =
      StudyTaskEntity(
        id = 1,
        title = "線代小考複習",
        courseName = "線性代數",
        categoryKey = TaskCategory.KEY_EXAM,
        priority = TaskPriority.HIGH,
        notes = "重點是特徵值",
        startTimeMillis = now - 3 * oneHour,
        dueTimeMillis = now - oneHour,
        isCompleted = false,
        calendarEventId = 101L,
        updatedAtMillis = now - 5 * oneHour,
      )
    val taskSoonHomework =
      StudyTaskEntity(
        id = 2,
        title = "演算法作業三",
        courseName = "演算法",
        categoryKey = TaskCategory.KEY_HOMEWORK,
        priority = TaskPriority.MEDIUM,
        notes = "動態規劃習題",
        startTimeMillis = now + oneDay,
        dueTimeMillis = now + 3 * oneDay,
        isCompleted = false,
        calendarEventId = null,
        updatedAtMillis = now - oneHour,
      )
    val taskLaterCompleted =
      StudyTaskEntity(
        id = 3,
        title = "軟體工程簡報",
        courseName = "軟體工程",
        categoryKey = TaskCategory.KEY_PRESENTATION,
        priority = TaskPriority.LOW,
        notes = "已完成初版投影片",
        startTimeMillis = now + 10 * oneDay,
        dueTimeMillis = now + 12 * oneDay,
        isCompleted = true,
        calendarEventId = 202L,
        updatedAtMillis = now,
      )
    val taskFarProject =
      StudyTaskEntity(
        id = 4,
        title = "系統期末專題",
        courseName = "演算法",
        categoryKey = TaskCategory.KEY_PROJECT,
        priority = TaskPriority.HIGH,
        notes = "效能壓測",
        startTimeMillis = now + 35 * oneDay,
        dueTimeMillis = now + 40 * oneDay,
        isCompleted = false,
        calendarEventId = 303L,
        updatedAtMillis = now - 2 * oneHour,
      )

    val all = listOf(taskTodayOverdue, taskSoonHomework, taskLaterCompleted, taskFarProject)

    // Search across title, course, notes, and category label
    assertEquals(listOf(1L), filterAndSortTasks(all, ScheduleFilterState(searchQuery = "特徵值"), now).map { it.id })
    assertEquals(listOf(2L, 4L), filterAndSortTasks(all, ScheduleFilterState(searchQuery = "演算法"), now).map { it.id })
    assertEquals(listOf(3L), filterAndSortTasks(all, ScheduleFilterState(searchQuery = "簡報"), now).map { it.id })

    // Multi-select categories and priorities
    val multiCatFilter = ScheduleFilterState(selectedCategories = setOf(TaskCategory.KEY_EXAM, TaskCategory.KEY_HOMEWORK))
    assertEquals(listOf(1L, 2L), filterAndSortTasks(all, multiCatFilter, now).map { it.id })
    val multiPrioFilter = ScheduleFilterState(selectedPriorities = setOf(TaskPriority.HIGH, TaskPriority.LOW))
    assertEquals(listOf(1L, 4L, 3L), filterAndSortTasks(all, multiPrioFilter, now).map { it.id })

    // Status filters
    assertEquals(listOf(1L, 2L, 4L), filterAndSortTasks(all, ScheduleFilterState(statusFilter = TaskStatusFilter.UNFINISHED), now).map { it.id })
    assertEquals(listOf(3L), filterAndSortTasks(all, ScheduleFilterState(statusFilter = TaskStatusFilter.COMPLETED), now).map { it.id })
    assertEquals(listOf(1L), filterAndSortTasks(all, ScheduleFilterState(statusFilter = TaskStatusFilter.OVERDUE), now).map { it.id })

    // Due date range filters
    assertEquals(listOf(1L), filterAndSortTasks(all, ScheduleFilterState(dueDateFilter = TaskDueDateFilter.TODAY), now).map { it.id })
    assertEquals(listOf(1L, 2L), filterAndSortTasks(all, ScheduleFilterState(dueDateFilter = TaskDueDateFilter.NEXT_7_DAYS), now).map { it.id })
    assertEquals(listOf(1L, 2L, 3L), filterAndSortTasks(all, ScheduleFilterState(dueDateFilter = TaskDueDateFilter.NEXT_30_DAYS), now).map { it.id })

    // Course and calendar sync filters
    assertEquals(listOf(2L, 4L), filterAndSortTasks(all, ScheduleFilterState(selectedCourses = setOf("演算法")), now).map { it.id })
    assertEquals(listOf(1L, 4L, 3L), filterAndSortTasks(all, ScheduleFilterState(syncFilter = TaskSyncFilter.SYNCED), now).map { it.id })
    assertEquals(listOf(2L), filterAndSortTasks(all, ScheduleFilterState(syncFilter = TaskSyncFilter.UNSYNCED), now).map { it.id })

    // Sort options
    assertEquals(listOf(4L, 2L, 1L, 3L), filterAndSortTasks(all, ScheduleFilterState(sortOption = TaskSortOption.DUE_LATEST), now).map { it.id })
    assertEquals(listOf(1L, 4L, 2L, 3L), filterAndSortTasks(all, ScheduleFilterState(sortOption = TaskSortOption.PRIORITY_HIGH), now).map { it.id })
    assertEquals(listOf(3L, 2L, 4L, 1L), filterAndSortTasks(all, ScheduleFilterState(sortOption = TaskSortOption.RECENT_UPDATED), now).map { it.id })

    // Active filter count excludes default values and search query
    val combined =
      ScheduleFilterState(
        searchQuery = "作業",
        selectedCategories = setOf(TaskCategory.KEY_HOMEWORK, TaskCategory.KEY_EXAM),
        selectedPriorities = setOf(TaskPriority.HIGH),
        statusFilter = TaskStatusFilter.UNFINISHED,
        dueDateFilter = TaskDueDateFilter.NEXT_7_DAYS,
        selectedCourses = setOf("演算法"),
        syncFilter = TaskSyncFilter.UNSYNCED,
        sortOption = TaskSortOption.PRIORITY_HIGH,
      )
    assertEquals(8, combined.activeFilterCount)
    assertTrue(combined.hasAnyFilterOrSearch)
    assertEquals(0, ScheduleFilterState(searchQuery = "測試").activeFilterCount)
    assertTrue(ScheduleFilterState(searchQuery = "測試").hasAnyFilterOrSearch)
  }

  @Test
  fun `home search bar and filter sheet allow searching filtering and resetting`() {
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("schedule_search_input"))
    composeTestRule.onNodeWithTag("schedule_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_schedule_filter_button").assertIsDisplayed()

    // Add a task so we can verify live search filtering and empty-state clearing
    composeTestRule.onNodeWithTag("add_task_fab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("task_title_input").performTextInput("線性代數報告")
    composeTestRule.onNodeWithTag("save_task_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasText("線性代數報告"))
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("線性代數報告").fetchSemanticsNodes().isNotEmpty()
    }

    // Search for non-matching text shows clear button and empty state
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("sync_status_chip"))
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("schedule_search_input"))
    composeTestRule.onNodeWithTag("schedule_search_input").performTextInput("不存在的關鍵字")
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("clear_schedule_search_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("clear_schedule_search_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()
    waitForTagDisplayed("schedule_lazy_column")
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasText("線性代數報告"))
    composeTestRule.onNodeWithText("線性代數報告").assertIsDisplayed()

    // Open filter sheet, select two criteria, verify badge + chips + reset
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("open_schedule_filter_button"))
    composeTestRule.onNodeWithTag("open_schedule_filter_button").performClick()
    waitForTagDisplayed("schedule_filter_sheet")
    composeTestRule.onNodeWithTag("filter_category_homework").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("filter_priority_high").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("apply_schedule_filters_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("schedule_filter_badge").assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("active_filter_chips_row"))
    composeTestRule.onNodeWithTag("schedule_lazy_column").performTouchInput {
      swipeUp(startY = bottom * 0.7f, endY = bottom * 0.45f)
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("active_filter_chips_row").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quick_reset_filters_button").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("active_filter_chips_row").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("schedule_filter_badge").fetchSemanticsNodes().isEmpty()
    }
  }

  @Test
  fun `database migration from v4 to v5 preserves tasks and seeds default categories`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_test_v4_to_v5.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
              object : SupportSQLiteOpenHelper.Callback(4) {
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
                      `lastSyncedHash` TEXT
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `course_schedules` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `courseName` TEXT NOT NULL,
                      `semester` TEXT NOT NULL DEFAULT '114-2',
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
                    """
                    CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `taskId` INTEGER,
                      `taskTitleSnapshot` TEXT,
                      `mode` TEXT NOT NULL,
                      `durationMinutes` INTEGER NOT NULL,
                      `actualElapsedSeconds` INTEGER NOT NULL DEFAULT 0,
                      `deviationSeconds` INTEGER NOT NULL DEFAULT 0,
                      `completedAtMillis` INTEGER NOT NULL,
                      `dateKey` TEXT NOT NULL
                    )
                    """.trimIndent()
                  )
                  db.execSQL(
                    "INSERT INTO `study_tasks` VALUES (1, 'v4 作業', 'OS', 'HOMEWORK', 'HIGH', '', 1000, 2000, 0, NULL, 1, 0, 1000, NULL, NULL)"
                  )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
              }
            )
            .build()
        )
    helper.writableDatabase.close()

    val migratedDb =
      Room.databaseBuilder(context, StudyDatabase::class.java, dbName)
        .addMigrations(
          StudyDatabase.MIGRATION_4_5,
          StudyDatabase.MIGRATION_5_6,
          StudyDatabase.MIGRATION_6_7,
          StudyDatabase.MIGRATION_7_8,
          StudyDatabase.MIGRATION_8_9,
          StudyDatabase.MIGRATION_9_10,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val categories = migratedDb.taskCategoryDao().getAll()
      assertEquals(5, categories.size)
      assertTrue(categories.any { it.categoryKey == TaskCategory.KEY_OTHER && it.isSystemFallback })

      val tasks = migratedDb.studyTaskDao().getActiveTasksOnce()
      assertEquals(1, tasks.size)
      assertEquals("v4 作業", tasks.first().title)
      assertEquals(TaskCategory.KEY_HOMEWORK, tasks.first().categoryKey)
      assertNull(tasks.first().reminderMinutesBefore)
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `custom category crud reassigns deleted category tasks to OTHER and protects active OTHER`() = runBlocking {
    val dao = db.taskCategoryDao()
    val taskDao = db.studyTaskDao()
    dao.ensureDefaultCategoriesSeeded()

    // Create custom category and edit it
    val custom =
      TaskCategoryEntity(
        categoryKey = "CUSTOM_READING",
        name = "論文導讀",
        colorHex = 0xFF7B1FA2,
        sortOrder = 10,
        isSystemFallback = false,
      )
    dao.insertIgnore(custom)
    val now = System.currentTimeMillis()
    val taskId =
      taskDao.insert(
        StudyTaskEntity(
          title = "閱讀 Transformer 論文",
          courseName = "深度學習",
          categoryKey = "CUSTOM_READING",
          priority = TaskPriority.HIGH,
          startTimeMillis = now,
          dueTimeMillis = now + 3600_000L,
        )
      )

    // Delete custom category -> task is reassigned to OTHER
    val deletedCustom = dao.deleteCategoryWithReassignment("CUSTOM_READING", now + 1000L)
    assertTrue(deletedCustom)
    val updatedTask = taskDao.getTaskById(taskId)!!
    assertEquals(TaskCategory.KEY_OTHER, updatedTask.categoryKey)

    // Deleting OTHER while active task still uses it is blocked
    val blockedOther = dao.deleteCategoryWithReassignment(TaskCategory.KEY_OTHER, now + 2000L)
    assertFalse(blockedOther)

    // Reassign task to HOMEWORK, then deleting OTHER is allowed (default & custom freely deletable when unused)
    taskDao.update(updatedTask.copy(categoryKey = TaskCategory.KEY_HOMEWORK))
    val deletedOther = dao.deleteCategoryWithReassignment(TaskCategory.KEY_OTHER, now + 3000L)
    assertTrue(deletedOther)

    // Recreate another custom category -> deleting it auto-recreates OTHER fallback when needed
    dao.insertIgnore(
      TaskCategoryEntity(
        categoryKey = "CUSTOM_LAB",
        name = "實驗",
        colorHex = 0xFF00897B,
        sortOrder = 11,
      )
    )
    taskDao.insert(
      StudyTaskEntity(
        title = "實驗室測試",
        categoryKey = "CUSTOM_LAB",
        startTimeMillis = now,
        dueTimeMillis = now + 3600_000L,
      )
    )
    assertTrue(dao.deleteCategoryWithReassignment("CUSTOM_LAB", now + 4000L))
    assertTrue(dao.getByKey(TaskCategory.KEY_OTHER) != null)
  }

  @Test
  fun `full semester timetable deletion removes courses and clears saved semester`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val repo = app.repository
    repo.clearCourses()

    repo.addCourse(
      CourseScheduleEntity(
        courseName = "計算機結構",
        semester = "115-1",
        dayOfWeek = 1,
        startMinuteOfDay = 550,
        endMinuteOfDay = 660,
      )
    )
    repo.addCourse(
      CourseScheduleEntity(
        courseName = "作業系統",
        semester = "115-1",
        dayOfWeek = 3,
        startMinuteOfDay = 600,
        endMinuteOfDay = 720,
      )
    )
    repo.addCourse(
      CourseScheduleEntity(
        courseName = "編譯器",
        semester = "114-2",
        dayOfWeek = 2,
        startMinuteOfDay = 550,
        endMinuteOfDay = 660,
      )
    )

    assertTrue("115-1" in repo.getPreferencesSnapshot().savedSemesters)
    val deletedCount = repo.deleteEntireSemester("115-1")
    assertEquals(2, deletedCount)

    val remainingCourses = repo.getAllCourses()
    assertTrue(remainingCourses.none { it.semester == "115-1" })
    assertEquals(1, remainingCourses.count { it.semester == "114-2" })
    assertFalse("115-1" in repo.getPreferencesSnapshot().savedSemesters)
  }

  @Test
  fun `pomodoro timer controller applies custom focus and break durations cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val controller = PomodoroTimerController(appContext = context, repository = app.repository)
    try {
      controller.updateDurations(focusMinutes = 40, shortBreakMinutes = 8, longBreakMinutes = 20)
      assertEquals(40, controller.state.value.focusDurationMinutes)
      assertEquals(8, controller.state.value.shortBreakMinutes)
      assertEquals(20, controller.state.value.longBreakMinutes)
      assertEquals(40 * 60, controller.state.value.totalSeconds)

      controller.selectMode(PomodoroMode.SHORT_BREAK)
      assertEquals(8 * 60, controller.state.value.totalSeconds)
      assertEquals(8 * 60, controller.state.value.remainingSeconds)

      controller.selectMode(PomodoroMode.LONG_BREAK)
      assertEquals(20 * 60, controller.state.value.totalSeconds)
      assertEquals(20 * 60, controller.state.value.remainingSeconds)

      // Active session durations must not truncate current running total
      controller.startOrPause()
      assertTrue(controller.state.value.isRunning)
      controller.updateDurations(focusMinutes = 50, shortBreakMinutes = 10, longBreakMinutes = 25)
      assertEquals(20 * 60, controller.state.value.totalSeconds)
      controller.resetTimer()
    } finally {
      controller.disposeForTest()
    }
  }

  @Test
  fun `focus goal calculator computes daily weekly progress and consecutive streaks`() {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val cal =
      java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.DECEMBER, 16, 12, 0, 0) // Wednesday
        set(java.util.Calendar.MILLISECOND, 0)
      }
    val todayMillis = cal.timeInMillis
    val todayKey = sdf.format(cal.time)
    val yesterdayKey =
      sdf.format((cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }.time)
    val twoDaysAgoKey =
      sdf.format((cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -2) }.time)
    val fiveDaysAgoKey =
      sdf.format((cal.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_YEAR, -5) }.time)

    val sessions =
      listOf(
        PomodoroSessionEntity(mode = PomodoroMode.FOCUS, durationMinutes = 90, actualElapsedSeconds = 5400, dateKey = todayKey),
        PomodoroSessionEntity(mode = PomodoroMode.FOCUS, durationMinutes = 60, actualElapsedSeconds = 3600, dateKey = yesterdayKey),
        PomodoroSessionEntity(mode = PomodoroMode.FOCUS, durationMinutes = 60, actualElapsedSeconds = 3600, dateKey = twoDaysAgoKey),
        PomodoroSessionEntity(mode = PomodoroMode.FOCUS, durationMinutes = 70, actualElapsedSeconds = 4200, dateKey = fiveDaysAgoKey),
        PomodoroSessionEntity(mode = PomodoroMode.SHORT_BREAK, durationMinutes = 30, actualElapsedSeconds = 1800, dateKey = todayKey),
      )

    val summary =
      FocusGoalCalculator.compute(
        sessions = sessions,
        dailyGoalMinutes = 60,
        weeklyGoalMinutes = 300,
        nowMillis = todayMillis,
      )
    assertEquals(90, summary.todayFocusMinutes)
    assertTrue(summary.isTodayGoalMet)
    assertEquals(1f, summary.dailyProgress, 0.001f)
    // Mon..Wed in that week: today(90) + Tue(60) + Mon(60) = 210 mins (5 days ago was prev week)
    assertEquals(210, summary.weeklyFocusMinutes)
    assertEquals(3, summary.currentStreakDays)
    assertEquals(3, summary.bestStreakDays)
  }

  @Test
  fun `study backup codec round trip and repository restore support overwrite and merge`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val repo = app.repository
    repo.activeTasks.first().forEach { repo.deleteTask(it.id) }

    val customCat = repo.createCategory("實驗專案", 0xFF7B1FA2)
    val now = System.currentTimeMillis()
    repo.saveTask(
      StudyTaskEntity(
        title = "備份測試任務",
        courseName = "分散式系統",
        categoryKey = customCat.categoryKey,
        priority = TaskPriority.HIGH,
        startTimeMillis = now,
        dueTimeMillis = now + 7200_000L,
        reminderMinutesBefore = 30,
      )
    )
    repo.setPomodoroDurations(35, 7, 18)
    repo.setFocusGoals(120, 600)

    val json = repo.exportFullBackupJson()
    val preview = StudyBackupCodec.decode(json).getOrThrow()
    assertTrue(preview.categoryCount >= 6)
    assertEquals(1, preview.taskCount)
    assertEquals(35, preview.data.preferences.pomodoroFocusMinutes)
    assertEquals(7, preview.data.preferences.pomodoroShortBreakMinutes)
    assertEquals(18, preview.data.preferences.pomodoroLongBreakMinutes)
    assertEquals(120, preview.data.preferences.dailyFocusGoalMinutes)
    assertEquals(600, preview.data.preferences.weeklyFocusGoalMinutes)

    // Merge import skips duplicate task
    val mergeResult = repo.importFullBackup(preview, overwrite = false)
    assertEquals(0, mergeResult.taskCount)

    // Overwrite restores exact snapshot cleanly
    repo.saveTask(
      StudyTaskEntity(
        title = "會被覆蓋的暫時任務",
        categoryKey = TaskCategory.KEY_HOMEWORK,
        startTimeMillis = now,
        dueTimeMillis = now + 3600_000L,
      )
    )
    val overwriteResult = repo.importFullBackup(preview, overwrite = true)
    assertEquals(1, overwriteResult.taskCount)
    val restoredTasks = repo.activeTasks.first()
    assertEquals(1, restoredTasks.size)
    assertEquals("備份測試任務", restoredTasks.first().title)
    assertEquals(30, restoredTasks.first().reminderMinutesBefore)
  }

  @Test
  fun `task reminder scheduler computes trigger delay accurately`() {
    val now = 1_700_000_000_000L
    val due = now + 60 * 60_000L

    assertNull(TaskReminderScheduler.computeDelayMillis(due, null, now))
    assertNull(TaskReminderScheduler.computeDelayMillis(now - 1000L, 15, now))
    assertEquals(45 * 60_000L, TaskReminderScheduler.computeDelayMillis(due, 15, now))
    assertEquals(0L, TaskReminderScheduler.computeDelayMillis(now + 5 * 60_000L, 30, now))
  }

  @Test
  fun `pomodoro timer persists running countdown across process restart and app update`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    runBlocking { app.repository.setPomodoroFocusMinutes(25) }
    val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val storeFile = File(context.cacheDir, "pomodoro_persist_running_${System.nanoTime()}.preferences_pb")
    val dataStore = PreferenceDataStoreFactory.create(scope = storeScope, produceFile = { storeFile })
    val stateStore = PomodoroTimerStateStore(dataStore)

    val scheduledTargets = mutableListOf<Long>()
    var cancelCount = 0
    val fakeScheduler =
      object : PomodoroAlarmScheduler(context) {
        override fun scheduleExpiry(triggerAtElapsedRealtimeMs: Long) {
          scheduledTargets.add(triggerAtElapsedRealtimeMs)
        }

        override fun cancel() {
          cancelCount++
        }
      }

    var fakeElapsed = 100_000L
    var fakeEpoch = 1_700_000_000_000L

    val firstController =
      PomodoroTimerController(
        appContext = context,
        repository = app.repository,
        stateStore = stateStore,
        alarmScheduler = fakeScheduler,
        elapsedRealtimeProvider = { fakeElapsed },
        epochMillisProvider = { fakeEpoch },
      )

    try {
      awaitMainCondition { firstController.isInitialRestoreComplete() }
      firstController.bindTask(77L, "計算機結構")
      firstController.startOrPause()
      awaitMainCondition { !firstController.hasPendingPersistence() }

      assertTrue(firstController.state.value.isRunning)
      assertEquals(100_000L + 1_500_000L, scheduledTargets.last())
      firstController.disposeForTest()

      // Simulate 10 minutes passing while app was killed or updating
      fakeElapsed += 600_000L
      fakeEpoch += 600_000L

      val secondController =
        PomodoroTimerController(
          appContext = context,
          repository = app.repository,
          stateStore = stateStore,
          alarmScheduler = fakeScheduler,
          elapsedRealtimeProvider = { fakeElapsed },
          epochMillisProvider = { fakeEpoch },
        )
      try {
        awaitMainCondition { secondController.isInitialRestoreComplete() }
        val restored = secondController.state.value
        assertTrue(restored.isRunning)
        assertFalse(restored.isOvertime)
        assertEquals(600, restored.elapsedSeconds)
        assertEquals(900, restored.remainingSeconds)
        assertEquals(77L, restored.boundTaskId)
        assertEquals("計算機結構", restored.boundTaskTitle)
        secondController.disposeForTest()

        // Simulate crossing target into overtime while app was closed/updating (+15s overtime)
        fakeElapsed += 915_000L
        fakeEpoch += 915_000L

        val thirdController =
          PomodoroTimerController(
            appContext = context,
            repository = app.repository,
            stateStore = stateStore,
            alarmScheduler = fakeScheduler,
            elapsedRealtimeProvider = { fakeElapsed },
            epochMillisProvider = { fakeEpoch },
          )
        try {
          awaitMainCondition { thirdController.isInitialRestoreComplete() }
          val overtimeState = thirdController.state.value
          assertTrue(overtimeState.isRunning)
          assertTrue(overtimeState.isOvertime)
          assertEquals(1515, overtimeState.elapsedSeconds)
          assertEquals(-15, overtimeState.remainingSeconds)
          assertTrue(cancelCount > 0)
        } finally {
          thirdController.resetTimer()
          awaitMainCondition { !thirdController.hasPendingPersistence() }
          thirdController.disposeForTest()
        }
      } finally {
        secondController.disposeForTest()
      }
    } finally {
      firstController.disposeForTest()
      storeScope.cancel()
      storeFile.delete()
    }
  }

  @Test
  fun `pomodoro timer restores paused state accurately and rebases across device reboot`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val storeFile = File(context.cacheDir, "pomodoro_persist_reboot_${System.nanoTime()}.preferences_pb")
    val dataStore = PreferenceDataStoreFactory.create(scope = storeScope, produceFile = { storeFile })
    val stateStore = PomodoroTimerStateStore(dataStore)

    var fakeElapsed = 500_000L
    var fakeEpoch = 1_700_000_000_000L

    val controller1 =
      PomodoroTimerController(
        appContext = context,
        repository = app.repository,
        stateStore = stateStore,
        elapsedRealtimeProvider = { fakeElapsed },
        epochMillisProvider = { fakeEpoch },
      )

    try {
      awaitMainCondition { controller1.isInitialRestoreComplete() }
      controller1.updateDurations(focusMinutes = 25, shortBreakMinutes = 5, longBreakMinutes = 15)
      awaitMainCondition { controller1.state.value.totalSeconds == 1500 }
      controller1.startOrPause()

      // Run for 5 minutes then pause
      fakeElapsed += 300_000L
      fakeEpoch += 300_000L
      controller1.startOrPause()
      awaitMainCondition { !controller1.hasPendingPersistence() }

      assertFalse(controller1.state.value.isRunning)
      assertEquals(300, controller1.state.value.elapsedSeconds)
      assertEquals(1200, controller1.state.value.remainingSeconds)
      controller1.disposeForTest()

      // Advance clock 1 hour while paused & killed -> must stay frozen at 300s
      fakeElapsed += 3_600_000L
      fakeEpoch += 3_600_000L

      val controller2 =
        PomodoroTimerController(
          appContext = context,
          repository = app.repository,
          stateStore = stateStore,
          elapsedRealtimeProvider = { fakeElapsed },
          epochMillisProvider = { fakeEpoch },
        )
      try {
        awaitMainCondition { controller2.isInitialRestoreComplete() }
        assertFalse(controller2.state.value.isRunning)
        assertEquals(300, controller2.state.value.elapsedSeconds)
        assertEquals(1200, controller2.state.value.remainingSeconds)

        // Resume, run 2 minutes, then simulate device reboot (elapsed resets < savedAt, epoch + 3m)
        controller2.startOrPause()
        fakeElapsed += 120_000L
        fakeEpoch += 120_000L
        awaitMainCondition { !controller2.hasPendingPersistence() }
        controller2.disposeForTest()

        // Device rebooted: elapsedRealtime dropped to 5_000ms while 3 minutes of wall clock passed
        fakeElapsed = 5_000L
        fakeEpoch += 180_000L

        val controller3 =
          PomodoroTimerController(
            appContext = context,
            repository = app.repository,
            stateStore = stateStore,
            elapsedRealtimeProvider = { fakeElapsed },
            epochMillisProvider = { fakeEpoch },
          )
        try {
          awaitMainCondition { controller3.isInitialRestoreComplete() }
          assertTrue(controller3.state.value.isRunning)
          // 5m initial + 2m pre-reboot + 3m across reboot = 10m = 600s
          assertEquals(600, controller3.state.value.elapsedSeconds)
          assertEquals(900, controller3.state.value.remainingSeconds)
        } finally {
          controller3.resetTimer()
          awaitMainCondition { !controller3.hasPendingPersistence() }
          controller3.disposeForTest()
        }
      } finally {
        controller2.disposeForTest()
      }
    } finally {
      controller1.disposeForTest()
      storeScope.cancel()
      storeFile.delete()
    }
  }

  @Test
  fun `pomodoro recovery receiver handles package replace and alarm expiry cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val controller = app.pomodoroController
    awaitMainCondition { controller.isInitialRestoreComplete() }

    try {
      controller.startOrPause()
      awaitMainCondition { !controller.hasPendingPersistence() }
      assertTrue(controller.state.value.isRunning)

      val receiver = PomodoroRecoveryReceiver()
      receiver.onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
      receiver.onReceive(context, Intent(PomodoroAlarmScheduler.ACTION_TIMER_TARGET_REACHED))
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

      assertTrue(controller.state.value.isRunning)
    } finally {
      controller.resetTimer()
      awaitMainCondition { !controller.hasPendingPersistence() }
    }
  }

  private fun awaitMainCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!condition()) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      if (System.currentTimeMillis() > deadline) {
        throw AssertionError("Timed out after ${timeoutMs}ms waiting for main looper condition")
      }
      Thread.sleep(10)
    }
  }

  @Test
  fun `pomodoro alarm scheduler schedules and cancels elapsed wakeup alarm`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val shadowAlarmManager = Shadows.shadowOf(alarmManager)
    val scheduler = PomodoroAlarmScheduler(context)

    scheduler.scheduleExpiry(android.os.SystemClock.elapsedRealtime() + 60_000L)
    val scheduled = shadowAlarmManager.nextScheduledAlarm
    assertTrue(scheduled != null)

    scheduler.cancel()
    assertNull(shadowAlarmManager.nextScheduledAlarm)
  }

  @Test
  fun `schedule list paginates tasks with load more and collapse buttons`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()
    val totalTasks = SCHEDULE_PAGE_SIZE + 2

    val insertedIds = runBlocking {
      val existing = app.repository.activeTasks.first()
      existing.forEach { app.repository.deleteTask(it.id) }
      (1..totalTasks).map { i ->
        app.repository.saveTask(
          StudyTaskEntity(
            title = "分頁測試任務_$i",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            startTimeMillis = now + i * 60_000L,
            dueTimeMillis = now + (i + 1) * 3_600_000L,
          )
        )
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()

    // Scroll to the load more footer and verify only the first page is shown initially.
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_card_${insertedIds.first()}"))
    composeTestRule.onNodeWithTag("task_card_${insertedIds.first()}").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("load_more_tasks_button"))
    composeTestRule.onNodeWithTag("load_more_tasks_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("載入更多（剩餘 2 項）").assertIsDisplayed()
    assertTrue(
      composeTestRule.onAllNodesWithTag("task_card_${insertedIds.last()}").fetchSemanticsNodes().isEmpty()
    )

    // Load more reveals remaining tasks and shows collapse button.
    composeTestRule
      .onNodeWithTag("load_more_tasks_button")
      .performScrollTo()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("load_more_tasks_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_card_${insertedIds.last()}"))
    composeTestRule.onNodeWithTag("task_card_${insertedIds.last()}").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("collapse_tasks_button"))
    composeTestRule.onNodeWithTag("collapse_tasks_button").assertIsDisplayed()

    // Collapse returns list back to initial page size.
    composeTestRule.onNodeWithTag("collapse_tasks_button").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("load_more_tasks_button").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("load_more_tasks_button").assertIsDisplayed()
    assertTrue(
      composeTestRule.onAllNodesWithTag("task_card_${insertedIds.last()}").fetchSemanticsNodes().isEmpty()
    )
  }

  @Test
  fun `schedule list left swipe removes task and undo restores it`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    val taskId = runBlocking {
      val existing = app.repository.activeTasks.first()
      existing.forEach { app.repository.deleteTask(it.id) }
      app.repository.saveTask(
        StudyTaskEntity(
          title = "左滑刪除測試",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          startTimeMillis = now,
          dueTimeMillis = now + 3_600_000L,
        )
      )
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_swipe_$taskId"))
    val fabBounds = composeTestRule.onNodeWithTag("add_task_fab").fetchSemanticsNode().boundsInRoot
    val swipeBounds = composeTestRule.onNodeWithTag("task_swipe_$taskId").fetchSemanticsNode().boundsInRoot
    composeTestRule.onNodeWithTag("task_swipe_$taskId").performTouchInput {
      val safeY = (if (swipeBounds.top < fabBounds.top) (fabBounds.top - swipeBounds.top) * 0.5f else height * 0.2f).coerceIn(8f, height - 8f)
      swipe(
        start = Offset(width * 0.9f, safeY),
        end = Offset(width * 0.05f, safeY),
        durationMillis = 300,
      )
    }
    composeTestRule.mainClock.advanceTimeBy(1_000L)
    composeTestRule.waitForIdle()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runBlocking { app.repository.activeTasks.first().none { it.id == taskId } }
    }
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("復原").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("復原").performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      runBlocking { app.repository.activeTasks.first().any { it.id == taskId && it.title == "左滑刪除測試" } }
    }
  }

  @Test
  fun `repository restoreTask preserves task id and fields`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val repo = app.repository
    val now = System.currentTimeMillis()
    val originalId =
      repo.saveTask(
        StudyTaskEntity(
          title = "復原驗證任務",
          categoryKey = TaskCategory.KEY_EXAM,
          priority = TaskPriority.HIGH,
          startTimeMillis = now,
          dueTimeMillis = now + 7_200_000L,
          notes = "保留備註",
        )
      )
    val saved = repo.activeTasks.first().first { it.id == originalId }
    repo.deleteTask(saved.id)
    assertTrue(repo.activeTasks.first().none { it.id == originalId })

    repo.restoreTask(saved)
    val restored = repo.activeTasks.first().firstOrNull { it.id == originalId }
    assertTrue(restored != null)
    assertEquals("復原驗證任務", restored?.title)
    assertEquals("保留備註", restored?.notes)
    assertEquals(TaskCategory.KEY_EXAM, restored?.categoryKey)
  }

  @Test
  fun `analytics recent focus and break lists show 3 items and fold the rest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication

    runBlocking {
      repeat(5) { idx ->
        app.repository.recordPomodoroSession(
          taskId = null,
          taskTitleSnapshot = "專注折疊測試_${idx + 1}",
          mode = PomodoroMode.FOCUS,
          durationMinutes = 25,
          actualElapsedSeconds = 1500 + idx * 10,
          deviationSeconds = idx * 10,
        )
        Thread.sleep(5)
      }
      repeat(5) { idx ->
        app.repository.recordPomodoroSession(
          taskId = null,
          taskTitleSnapshot = "休息折疊測試_${idx + 1}",
          mode = PomodoroMode.SHORT_BREAK,
          durationMinutes = 5,
          actualElapsedSeconds = 300 + idx * 5,
          deviationSeconds = idx * 5,
        )
        Thread.sleep(5)
      }
    }

    val focusOldestId =
      runBlocking {
        app.repository.allPomodoroSessions.first()
          .first { it.taskTitleSnapshot == "專注折疊測試_1" }
          .id
      }
    val breakOldestId =
      runBlocking {
        app.repository.allPomodoroSessions.first()
          .first { it.taskTitleSnapshot == "休息折疊測試_1" }
          .id
      }

    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    waitForTagDisplayed("analytics_hero_card")
    composeTestRule.onNodeWithTag("analytics_page_tab_2").performClick()
    composeTestRule.waitForIdle()
    waitForTagExists("focus_recent_toggle_button")
    composeTestRule.onNodeWithTag("focus_recent_toggle_button").performScrollTo().assertIsDisplayed()
    assertTrue(
      composeTestRule.onAllNodesWithTag("analytics_session_row_$focusOldestId").fetchSemanticsNodes().isEmpty()
    )

    // Open modal sheet for all focus records
    composeTestRule.onNodeWithTag("focus_recent_toggle_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("focus_records_sheet").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithContentDescription("關閉視窗").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("focus_records_sheet").fetchSemanticsNodes().isEmpty()
    }

    // Open modal sheet for all break records
    composeTestRule.onNodeWithTag("break_recent_toggle_button").performScrollTo().assertIsDisplayed()
    assertTrue(
      composeTestRule.onAllNodesWithTag("analytics_session_row_$breakOldestId").fetchSemanticsNodes().isEmpty()
    )
    composeTestRule.onNodeWithTag("break_recent_toggle_button").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("break_records_sheet").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithContentDescription("關閉視窗").performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("break_records_sheet").fetchSemanticsNodes().isEmpty()
    }
  }

  private fun waitForTagExists(tag: String, timeoutMillis: Long = 5_000L) {
    try {
      composeTestRule.waitUntil(timeoutMillis = timeoutMillis) {
        composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
      }
    } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
      throw AssertionError("Timed out after ${timeoutMillis}ms waiting for testTag='$tag'", e)
    }
    composeTestRule.waitForIdle()
  }

  private fun waitForTagDisplayed(tag: String, timeoutMillis: Long = 5_000L) {
    waitForTagExists(tag, timeoutMillis)
    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
  }

  @Test
  fun `task conflict detector identifies time overlaps and exact duplicates`() {
    val baseStart = 1_700_000_000_000L
    val taskA =
      StudyTaskEntity(
        id = 1L,
        title = "線代作業",
        courseName = "線性代數",
        categoryKey = TaskCategory.KEY_HOMEWORK,
        priority = TaskPriority.HIGH,
        notes = "完成前三題",
        startTimeMillis = baseStart,
        dueTimeMillis = baseStart + 2 * 3600_000L,
        syncEnabled = true,
        reminderMinutesBefore = 30,
      )
    // Identical except metadata (id, updatedAtMillis, calendarEventId) -> exact duplicate; synced row should be kept
    val taskADupSynced =
      taskA.copy(
        id = 2L,
        calendarEventId = 99L,
        updatedAtMillis = baseStart + 10_000L,
      )
    // Differs in reminder -> NOT an exact duplicate
    val taskDiffReminder = taskA.copy(id = 3L, reminderMinutesBefore = 15)
    // Overlaps in time with taskA, different title -> conflict, not duplicate
    val taskOverlap =
      taskA.copy(
        id = 4L,
        title = "演算法報告",
        startTimeMillis = baseStart + 3600_000L,
        dueTimeMillis = baseStart + 3 * 3600_000L,
      )
    // Touches end of taskA (not overlapping)
    val taskTouching =
      taskA.copy(
        id = 5L,
        title = "英文閱讀",
        startTimeMillis = baseStart + 2 * 3600_000L,
        dueTimeMillis = baseStart + 3 * 3600_000L,
      )

    val toRemove = TaskConflictDetector.findExactDuplicatesToRemove(listOf(taskA, taskADupSynced, taskDiffReminder))
    assertEquals(1, toRemove.size)
    assertEquals(1L, toRemove.first().id)

    assertTrue(TaskConflictDetector.timesOverlap(baseStart, baseStart + 3600_000L, baseStart + 1800_000L, baseStart + 5400_000L))
    assertTrue(!TaskConflictDetector.timesOverlap(baseStart, baseStart + 3600_000L, baseStart + 3600_000L, baseStart + 7200_000L))

    val conflicts = TaskConflictDetector.computeConflictingTaskIds(listOf(taskA, taskOverlap, taskTouching))
    assertEquals(listOf(4L), conflicts[1L])
    assertEquals(listOf(1L, 5L), conflicts[4L])
    assertEquals(listOf(4L), conflicts[5L])
    assertTrue(TaskConflictDetector.computeConflictingTaskIds(listOf(taskA, taskTouching)).isEmpty())

    val importCandidates =
      listOf(
        taskA.copy(id = 0L), // duplicate of existing
        taskOverlap.copy(id = 0L), // new unique, conflicts with existing taskA
        taskOverlap.copy(id = 0L), // duplicate inside batch itself
      )
    val analysis = TaskConflictDetector.analyzeBatchImport(importCandidates, listOf(taskA))
    assertEquals(1, analysis.uniqueTasks.size)
    assertEquals(2, analysis.duplicateCount)
    assertEquals(setOf(0, 2), analysis.duplicateIndices)
    assertEquals(1, analysis.conflictCount)
    assertEquals(setOf(1), analysis.conflictIndices)
  }

  @Test
  fun `repository removeExactDuplicateTasks keeps one row per identical task group`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val repo = app.repository
    val appDao = app.database.studyTaskDao()
    val now = System.currentTimeMillis()
    val original =
      StudyTaskEntity(
        title = "重複清理測試",
        courseName = "軟體工程",
        categoryKey = TaskCategory.KEY_PROJECT,
        priority = TaskPriority.MEDIUM,
        notes = "檢查文件",
        startTimeMillis = now,
        dueTimeMillis = now + 3600_000L,
        syncEnabled = false,
        reminderMinutesBefore = 15,
      )
    // Insert 3 identical copies directly via DAO (simulating legacy duplicate imports with distinct syncIds)
    appDao.insert(original.copy(syncId = com.example.data.local.SyncConstants.newSyncId()))
    appDao.insert(original.copy(syncId = com.example.data.local.SyncConstants.newSyncId(), calendarEventId = 777L))
    appDao.insert(original.copy(syncId = com.example.data.local.SyncConstants.newSyncId()))
    // Insert 1 task that differs only in notes (must NOT be removed)
    appDao.insert(original.copy(syncId = com.example.data.local.SyncConstants.newSyncId(), notes = "不同備註"))

    val removedCount = repo.removeExactDuplicateTasks()
    assertEquals(2, removedCount)

    val remaining = repo.getActiveTasksOnce().filter { it.title == "重複清理測試" }
    assertEquals(2, remaining.size)
    assertEquals(1, remaining.count { it.notes == "檢查文件" && it.calendarEventId == 777L })
    assertEquals(1, remaining.count { it.notes == "不同備註" })
  }

  @Test
  fun `conflict detector handles course overlaps task-course clashes and calendar event duplicates`() {
    val monMorning =
      CourseScheduleEntity(
        id = 1L,
        semester = "114-2",
        courseName = "線性代數",
        dayOfWeek = 1,
        startMinuteOfDay = 9 * 60,
        endMinuteOfDay = 11 * 60,
      )
    val monOverlap =
      monMorning.copy(
        id = 2L,
        courseName = "演算法",
        startMinuteOfDay = 10 * 60,
        endMinuteOfDay = 12 * 60,
      )
    val monTouching =
      monMorning.copy(
        id = 3L,
        courseName = "微積分",
        startMinuteOfDay = 11 * 60,
        endMinuteOfDay = 13 * 60,
      )
    val otherSemester =
      monMorning.copy(
        id = 4L,
        semester = "115-1",
        courseName = "作業系統",
      )

    val courseConflicts = TaskConflictDetector.computeCourseConflicts(listOf(monMorning, monOverlap, monTouching, otherSemester))
    assertEquals(listOf(2L), courseConflicts[1L])
    assertEquals(listOf(1L, 3L), courseConflicts[2L])
    assertEquals(listOf(2L), courseConflicts[3L])
    assertNull(courseConflicts[4L])

    val candidateHits =
      TaskConflictDetector.findCourseConflictsForCandidate(
        semester = "114-2",
        dayOfWeek = 1,
        startMinuteOfDay = 9 * 60 + 30,
        endMinuteOfDay = 10 * 60 + 30,
        excludeCourseId = 1L,
        existingCourses = listOf(monMorning, monOverlap, monTouching, otherSemester),
      )
    assertEquals(listOf(2L), candidateHits.map { it.id })

    // Task vs course clash check (Monday 2026-12-21)
    val monCal = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.DECEMBER, 21, 9, 30, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val clashTask =
      StudyTaskEntity(
        id = 10L,
        title = "早八複習",
        categoryKey = TaskCategory.KEY_HOMEWORK,
        startTimeMillis = monCal.timeInMillis,
        dueTimeMillis = monCal.timeInMillis + 60 * 60_000L,
      )
    val multiDayTask =
      clashTask.copy(
        id = 11L,
        title = "期末大專題",
        dueTimeMillis = monCal.timeInMillis + 3 * 24 * 3600_000L,
      )
    val completedTask = clashTask.copy(id = 12L, isCompleted = true)
    val taskCourseConflicts =
      TaskConflictDetector.computeTaskCourseConflicts(
        tasks = listOf(clashTask, multiDayTask, completedTask),
        courses = listOf(monMorning, monOverlap),
      )
    assertEquals(listOf("線性代數", "演算法"), taskCourseConflicts[10L])
    assertNull(taskCourseConflicts[11L])
    assertNull(taskCourseConflicts[12L])

    // Dedicated local calendar exact duplicate detection
    val baseEvent =
      LocalCalendarEvent(
        id = 1L,
        calendarId = 5L,
        calendarDisplayName = "學程規劃",
        calendarColor = 0,
        title = "線代作業",
        description = "完成前三題",
        location = "E101",
        startTimeMillis = monCal.timeInMillis,
        endTimeMillis = monCal.timeInMillis + 3600_000L,
        allDay = false,
        dirty = false,
      )
    val events =
      listOf(
        baseEvent,
        baseEvent.copy(id = 8L), // linked to Room task -> must be kept even with larger id
        baseEvent.copy(id = 3L),
        baseEvent.copy(id = 20L, title = "不同事件"),
        baseEvent.copy(id = 21L, title = "不同事件"),
      )
    val duplicatesToDelete = TaskConflictDetector.findExactDuplicateCalendarEvents(events, linkedEventIds = setOf(8L))
    assertEquals(setOf(1L, 3L, 21L), duplicatesToDelete.map { it.id }.toSet())
  }

  @Test
  fun `auto backup retention overwrites same day file and prunes oldest keeping max count`() {
    val entries =
      listOf(
        BackupDocumentEntry("doc_old_1", "study_planner_auto_backup_2026-12-01.json", 100L),
        BackupDocumentEntry("doc_old_2", "study_planner_auto_backup_2026-12-02.json", 200L),
        BackupDocumentEntry("doc_same_a", "study_planner_auto_backup_2026-12-05.json", 300L),
        BackupDocumentEntry("doc_same_b", "study_planner_auto_backup_2026-12-05.json", 500L),
        BackupDocumentEntry("doc_keep", "study_planner_auto_backup_2026-12-06.json", 600L),
        BackupDocumentEntry("doc_other", "notes.json", 50L),
      )

    val sameDay =
      AutoBackupRetention.findExistingSameDayFile(
        entries,
        AutoBackupRetention.fileNameForDate("2026-12-05"),
      )
    assertEquals("doc_same_b", sameDay?.documentId)

    val pruned = AutoBackupRetention.findFilesToPrune(entries, keepDocumentId = "doc_keep", maxKeep = 3)
    // Managed files sorted by keep -> name desc -> modified desc:
    // doc_keep, doc_same_b, doc_same_a, doc_old_2, doc_old_1 -> drop doc_old_2, doc_old_1
    assertEquals(setOf("doc_old_1", "doc_old_2"), pruned.map { it.documentId }.toSet())
  }

  @Test
  fun `pomodoro dao getTodayFocusSessions returns only today focus records`() = runBlocking {
    val todayKey = StudyRepository.todayDateKey()
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(mode = PomodoroMode.FOCUS, durationMinutes = 25, dateKey = todayKey)
    )
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(mode = PomodoroMode.SHORT_BREAK, durationMinutes = 5, dateKey = todayKey)
    )
    db.pomodoroSessionDao().insert(
      PomodoroSessionEntity(mode = PomodoroMode.FOCUS, durationMinutes = 30, dateKey = "2020-01-01")
    )

    val todayFocus = db.pomodoroSessionDao().getTodayFocusSessions(todayKey)
    assertEquals(1, todayFocus.size)
    assertEquals(25, todayFocus.first().durationMinutes)
    assertEquals(PomodoroMode.FOCUS, todayFocus.first().mode)
  }

  @Test
  fun `schedule split menu exposes scan duplicate tasks button`() {
    composeTestRule.waitForIdle()
    waitForTagExists("add_task_split_menu_button")
    composeTestRule
      .onNodeWithTag("add_task_split_menu_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagExists("scan_duplicate_tasks_button")
    composeTestRule
      .onNodeWithTag("scan_duplicate_tasks_button")
      .assertIsDisplayed()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitForIdle()
  }

  @Test
  fun `calendar sync conflict detector links matching events and deduplicates across calendars`() {
    val start = 1_766_300_000_000L
    val end = start + 3_600_000L
    val eventDedicated =
      LocalCalendarEvent(
        id = 10L,
        calendarId = 100L, // dedicated app calendar
        calendarDisplayName = "學程規劃",
        calendarColor = 0,
        title = "[作業] 演算法",
        description = "第一題",
        location = "演算法",
        startTimeMillis = start,
        endTimeMillis = end,
        allDay = false,
        dirty = false,
      )
    val eventPersonalDup =
      eventDedicated.copy(
        id = 20L,
        calendarId = 200L, // synced personal writable calendar
        calendarDisplayName = "個人日曆",
      )
    val eventReadOnlyDup =
      eventDedicated.copy(
        id = 30L,
        calendarId = 300L, // read-only external calendar (must never be deleted)
        calendarDisplayName = "唯讀日曆",
      )

    // Matching unlinked event prefers dedicated calendar
    val matched =
      TaskConflictDetector.findMatchingUnlinkedEvent(
        title = "[作業] 演算法",
        description = "第一題",
        location = "演算法",
        startTimeMillis = start,
        endTimeMillis = end,
        events = listOf(eventPersonalDup, eventDedicated),
        linkedEventIds = emptySet(),
        preferredCalendarId = 100L,
      )
    assertEquals(10L, matched?.id)

    // Already linked event is skipped
    val matchedSkippingLinked =
      TaskConflictDetector.findMatchingUnlinkedEvent(
        title = "[作業] 演算法",
        description = "第一題",
        location = "演算法",
        startTimeMillis = start,
        endTimeMillis = end,
        events = listOf(eventPersonalDup, eventDedicated),
        linkedEventIds = setOf(10L),
        preferredCalendarId = 100L,
      )
    assertEquals(20L, matchedSkippingLinked?.id)

    // Cross-calendar dedup keeps linked/preferred event and only marks writable duplicates for deletion
    val crossDups =
      TaskConflictDetector.findCrossCalendarDuplicateEvents(
        events = listOf(eventDedicated, eventPersonalDup, eventReadOnlyDup),
        linkedEventIds = setOf(10L),
        preferredCalendarId = 100L,
        deletableCalendarIds = setOf(100L, 200L),
      )
    assertEquals(listOf(20L), crossDups.map { it.id })

    // Display dedup keeps exactly 1 entry preferring linked event id
    val displayDeduped =
      TaskConflictDetector.deduplicateEventsForDisplay(
        events = listOf(eventPersonalDup, eventDedicated, eventReadOnlyDup),
        linkedEventIds = setOf(10L),
      )
    assertEquals(listOf(10L), displayDeduped.map { it.id })
  }

  @Test
  fun `repository batchUpdateTasks updates only requested fields and cleans duplicates`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val repo = app.repository
    val now = System.currentTimeMillis()

    val existingExamId =
      repo.saveTask(
        StudyTaskEntity(
          title = "批量重複驗證",
          courseName = "演算法",
          categoryKey = TaskCategory.KEY_EXAM,
          priority = TaskPriority.HIGH,
          notes = "相同備註",
          startTimeMillis = now,
          dueTimeMillis = now + 3_600_000L,
        )
      )
    val dupCandidateId =
      repo.saveTask(
        StudyTaskEntity(
          title = "批量重複驗證",
          courseName = "演算法",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          priority = TaskPriority.HIGH,
          notes = "相同備註",
          startTimeMillis = now,
          dueTimeMillis = now + 3_600_000L,
        )
      )
    val otherId =
      repo.saveTask(
        StudyTaskEntity(
          title = "批量保留欄位",
          courseName = "線性代數",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          priority = TaskPriority.LOW,
          notes = "保留原本備註與優先度",
          startTimeMillis = now + 7_200_000L,
          dueTimeMillis = now + 10_800_000L,
        )
      )

    val result =
      repo.batchUpdateTasks(
        taskIds = setOf(dupCandidateId, otherId),
        categoryKey = TaskCategory.KEY_EXAM,
      )
    assertEquals(2, result.updatedCount)
    assertEquals(1, result.removedDuplicatesCount)

    val active = repo.getActiveTasksOnce()
    // Exactly 1 copy of 批量重複驗證 remains
    assertEquals(1, active.count { it.title == "批量重複驗證" })
    // Other task has category changed while untouched fields remain intact
    val updatedOther = active.first { it.id == otherId }
    assertEquals(TaskCategory.KEY_EXAM, updatedOther.categoryKey)
    assertEquals(TaskPriority.LOW, updatedOther.priority)
    assertEquals("線性代數", updatedOther.courseName)
    assertEquals("保留原本備註與優先度", updatedOther.notes)
    // Original exam row should still exist (or kept row is EXAM)
    assertTrue(active.any { it.title == "批量重複驗證" && it.categoryKey == TaskCategory.KEY_EXAM })
    assertTrue(existingExamId > 0L)
  }

  @Test
  fun `repository batchDeleteTasks and restoreTasks preserve ids and fields`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val repo = app.repository
    val now = System.currentTimeMillis()

    val id1 =
      repo.saveTask(
        StudyTaskEntity(
          title = "批量刪除_1",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          notes = "筆記1",
          startTimeMillis = now,
          dueTimeMillis = now + 3_600_000L,
        )
      )
    val id2 =
      repo.saveTask(
        StudyTaskEntity(
          title = "批量刪除_2",
          categoryKey = TaskCategory.KEY_PROJECT,
          notes = "筆記2",
          startTimeMillis = now + 3_600_000L,
          dueTimeMillis = now + 7_200_000L,
        )
      )

    val deleted = repo.batchDeleteTasks(setOf(id1, id2))
    assertEquals(2, deleted.size)
    assertTrue(repo.getActiveTasksOnce().none { it.id == id1 || it.id == id2 })

    repo.restoreTasks(deleted)
    val restored = repo.getActiveTasksOnce().filter { it.id == id1 || it.id == id2 }
    assertEquals(2, restored.size)
    assertEquals("筆記1", restored.first { it.id == id1 }.notes)
    assertEquals("筆記2", restored.first { it.id == id2 }.notes)
  }

  @Test
  fun `schedule long press enters selection mode and batch edits category`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    val (id1, id2) = runBlocking {
      val existing = app.repository.activeTasks.first()
      existing.forEach { app.repository.deleteTask(it.id) }
      val first =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "批量編輯測試_A",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            startTimeMillis = now,
            dueTimeMillis = now + 3_600_000L,
          )
        )
      val second =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "批量編輯測試_B",
            categoryKey = TaskCategory.KEY_PROJECT,
            startTimeMillis = now + 7_200_000L,
            dueTimeMillis = now + 10_800_000L,
          )
        )
      first to second
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_card_$id1"))
    composeTestRule.onNodeWithTag("task_card_$id1").performTouchInput { longClick() }
    waitForTagDisplayed("batch_action_bar")
    composeTestRule.onNodeWithText("已選取 1 項").assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_card_$id2"))
    composeTestRule
      .onNodeWithTag("task_card_$id2")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("已選取 2 項").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText("已選取 2 項").assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("batch_edit_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagDisplayed("batch_edit_sheet")

    composeTestRule
      .onNodeWithTag("batch_category_${TaskCategory.KEY_EXAM}")
      .performScrollTo()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("套用至 2 項排程").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("apply_batch_edit_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("batch_edit_sheet").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitUntil(timeoutMillis = 10_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      composeTestRule.onAllNodesWithTag("batch_action_bar").fetchSemanticsNodes().isEmpty()
    }
    val updatedTasks = runBlocking {
      app.repository.getActiveTasksOnce().filter { it.id == id1 || it.id == id2 }
    }
    assertEquals(2, updatedTasks.size)
    assertTrue(updatedTasks.all { it.categoryKey == TaskCategory.KEY_EXAM })
  }

  @Test
  fun `database migration from v5 to v6 creates performance indexes and preserves data`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "test_migration_v5_v6.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory()
        .create(
          SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(
              object : SupportSQLiteOpenHelper.Callback(5) {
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
                      `reminderMinutesBefore` INTEGER
                    )
                    """.trimIndent()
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
                    """
                    CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
                      `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                      `taskId` INTEGER,
                      `taskTitleSnapshot` TEXT,
                      `mode` TEXT NOT NULL,
                      `durationMinutes` INTEGER NOT NULL,
                      `actualElapsedSeconds` INTEGER NOT NULL DEFAULT 0,
                      `deviationSeconds` INTEGER NOT NULL DEFAULT 0,
                      `completedAtMillis` INTEGER NOT NULL,
                      `dateKey` TEXT NOT NULL
                    )
                    """.trimIndent()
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
                    "INSERT INTO `study_tasks` VALUES (1, 'v5 索引任務', 'AI', 'HOMEWORK', 'HIGH', '', 1000, 2000, 0, NULL, 1, 0, 1000, NULL, NULL, 15)"
                  )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
              }
            )
            .build()
        )
    helper.writableDatabase.close()

    val migratedDb =
      Room.databaseBuilder(context, StudyDatabase::class.java, dbName)
        .addMigrations(
          StudyDatabase.MIGRATION_5_6,
          StudyDatabase.MIGRATION_6_7,
          StudyDatabase.MIGRATION_7_8,
          StudyDatabase.MIGRATION_8_9,
          StudyDatabase.MIGRATION_9_10,
        )
        .allowMainThreadQueries()
        .build()

    try {
      val indexNames = mutableSetOf<String>()
      migratedDb.openHelper.writableDatabase
        .query("SELECT name FROM sqlite_master WHERE type = 'index'")
        .use { cursor ->
          while (cursor.moveToNext()) {
            indexNames.add(cursor.getString(0))
          }
        }
      assertTrue(indexNames.contains("index_study_tasks_isDeleted_dueTimeMillis"))
      assertTrue(indexNames.contains("index_study_tasks_calendarEventId"))
      assertTrue(indexNames.contains("index_course_schedules_semester_dayOfWeek"))
      assertTrue(indexNames.contains("index_pomodoro_sessions_dateKey_completedAtMillis"))

      val tasks = migratedDb.studyTaskDao().getActiveTasksOnce()
      assertEquals(1, tasks.size)
      assertEquals("v5 索引任務", tasks.first().title)
    } finally {
      migratedDb.close()
      context.deleteDatabase(dbName)
    }
  }

  @Test
  fun `task reminder scheduler schedules alarm and receiver notifies and reschedules`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    TaskReminderNotificationHelper.clearDeduplicationStateForTest()

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val shadowAlarmManager = Shadows.shadowOf(alarmManager)
    val notificationManager =
      context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val shadowNotificationManager = Shadows.shadowOf(notificationManager)

    val now = System.currentTimeMillis()
    val taskId =
      app.repository.saveTask(
        StudyTaskEntity(
          title = "AlarmManager 提醒驗證",
          courseName = "計算機結構",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          startTimeMillis = now + 600_000L,
          dueTimeMillis = now + 3_600_000L,
          reminderMinutesBefore = 15,
        )
      )

    try {
      assertTrue(shadowAlarmManager.scheduledAlarms.isNotEmpty())

      TaskReminderScheduler.cancel(context, taskId)
      val countAfterCancel = shadowAlarmManager.scheduledAlarms.size

      val receiver = TaskReminderAlarmReceiver()
      receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
      awaitMainCondition(timeoutMs = 5_000L) {
        shadowAlarmManager.scheduledAlarms.size > countAfterCancel
      }

      val notifId = TaskReminderScheduler.notificationIdForTask(taskId)
      val fireIntent =
        Intent(context, TaskReminderAlarmReceiver::class.java).apply {
          action = TaskReminderScheduler.ACTION_SHOW_TASK_REMINDER
          putExtra(TaskReminderScheduler.EXTRA_TASK_ID, taskId)
        }
      receiver.onReceive(context, fireIntent)
      awaitMainCondition(timeoutMs = 5_000L) {
        shadowNotificationManager.getNotification(notifId) != null
      }
      val notification = shadowNotificationManager.getNotification(notifId)!!
      assertEquals(
        "排程截止提醒",
        notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
      )
    } finally {
      TaskReminderScheduler.cancel(context, taskId)
      TaskReminderNotificationHelper.clearDeduplicationStateForTest()
      app.repository.deleteTask(taskId)
    }
  }

  @Test
  fun `batch update shifts dates applies fixed times and gantt long press batch edits`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    val (id1, id2) = runBlocking {
      val existing = app.repository.activeTasks.first()
      existing.forEach { app.repository.deleteTask(it.id) }
      val t1 =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "甘特批量測試_1",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            startTimeMillis = now,
            dueTimeMillis = now + 3_600_000L,
          )
        )
      val t2 =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "甘特批量測試_2",
            categoryKey = TaskCategory.KEY_PRESENTATION,
            startTimeMillis = now + 7_200_000L,
            dueTimeMillis = now + 10_800_000L,
          )
        )
      t1 to t2
    }

    // Repository-level verification for fixed timestamps + shiftDays + reminderMinutesBefore
    runBlocking {
      val fixedStart = now + 86_400_000L
      val fixedDue = now + 90_000_000L
      app.repository.batchUpdateTasks(
        taskIds = setOf(id2),
        fixedStartTimeMillis = fixedStart,
        fixedDueTimeMillis = fixedDue,
        updateReminder = true,
        reminderMinutesBefore = 30,
      )
      val updated2 = app.repository.getActiveTasksOnce().first { it.id == id2 }
      assertEquals(fixedStart, updated2.startTimeMillis)
      assertEquals(fixedDue, updated2.dueTimeMillis)
      assertEquals(30, updated2.reminderMinutesBefore)
    }

    val dueBeforeUiShift = runBlocking {
      app.repository.getActiveTasksOnce().first { it.id == id1 }.dueTimeMillis
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("schedule_view_gantt").performClick()
    waitForTagDisplayed("gantt_controls_card")
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("gantt_empty_card").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("gantt_chart_board"))
    waitForTagDisplayed("gantt_chart_board")
    composeTestRule.onNodeWithTag("gantt_task_row_$id1").performScrollTo()

    composeTestRule.onNodeWithTag("gantt_task_row_$id1").performTouchInput { longClick() }
    waitForTagDisplayed("batch_action_bar")
    composeTestRule.onNodeWithText("已選取 1 項").assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("batch_edit_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagDisplayed("batch_edit_sheet")

    composeTestRule
      .onNodeWithTag("batch_time_shift_1")
      .performScrollTo()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule
      .onNodeWithTag("batch_reminder_15")
      .performScrollTo()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule
      .onNodeWithTag("apply_batch_edit_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("batch_edit_sheet").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.waitUntil(timeoutMillis = 10_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      composeTestRule.onAllNodesWithTag("batch_action_bar").fetchSemanticsNodes().isEmpty()
    }

    val afterUiEdit = runBlocking {
      app.repository.getActiveTasksOnce().first { it.id == id1 }
    }
    assertTrue(afterUiEdit.dueTimeMillis > dueBeforeUiShift)
    assertEquals(15, afterUiEdit.reminderMinutesBefore)

    runBlocking {
      app.repository.deleteTask(id1)
      app.repository.deleteTask(id2)
    }
  }

  @Test
  fun `batch delete tasks via ui and undo restores all deleted tasks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    val (id1, id2) = runBlocking {
      val existing = app.repository.activeTasks.first()
      existing.forEach { app.repository.deleteTask(it.id) }
      val t1 =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "批量刪除復原_1",
            categoryKey = TaskCategory.KEY_HOMEWORK,
            startTimeMillis = now,
            dueTimeMillis = now + 3_600_000L,
          )
        )
      val t2 =
        app.repository.saveTask(
          StudyTaskEntity(
            title = "批量刪除復原_2",
            categoryKey = TaskCategory.KEY_PROJECT,
            startTimeMillis = now + 3_600_000L,
            dueTimeMillis = now + 7_200_000L,
          )
        )
      t1 to t2
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("empty_add_task_button").fetchSemanticsNodes().isEmpty()
    }
    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_card_$id1"))
    composeTestRule.onNodeWithTag("task_card_$id1").performTouchInput { longClick() }
    waitForTagDisplayed("batch_action_bar")

    composeTestRule
      .onNodeWithTag("schedule_lazy_column")
      .performScrollToNode(hasTestTag("task_card_$id2"))
    composeTestRule
      .onNodeWithTag("task_card_$id2")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule
      .onNodeWithTag("batch_delete_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagDisplayed("confirm_batch_delete_button")
    composeTestRule
      .onNodeWithTag("confirm_batch_delete_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("復原").fetchSemanticsNodes().isNotEmpty()
    }
    assertTrue(runBlocking { app.repository.getActiveTasksOnce() }.isEmpty())

    composeTestRule
      .onNodeWithText("復原")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      runBlocking { app.repository.getActiveTasksOnce() }.size == 2
    }
    val restoredIds = runBlocking { app.repository.getActiveTasksOnce().map { it.id }.toSet() }
    assertEquals(setOf(id1, id2), restoredIds)
  }

  @Test
  fun `timetable single course delete and semester delete support undo`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val sem = "115-1"
    val todayDow = StudyFormatters.todayDayOfWeek()

    runBlocking {
      app.repository.clearCourses()
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "計算理論",
          semester = sem,
          dayOfWeek = todayDow,
          startMinuteOfDay = 540,
          endMinuteOfDay = 660,
          classroom = "資電101",
          instructor = "林教授",
          colorIndex = 0,
        )
      )
      app.repository.addCourse(
        CourseScheduleEntity(
          courseName = "編譯器設計",
          semester = sem,
          dayOfWeek = todayDow,
          startMinuteOfDay = 780,
          endMinuteOfDay = 900,
          classroom = "資電202",
          instructor = "吳教授",
          colorIndex = 1,
        )
      )
    }

    val courses = runBlocking { app.repository.getAllCourses().filter { it.semester == sem } }
    val firstCourseId = courses.first().id

    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    waitForTagDisplayed("semester_chip_$sem")
    composeTestRule.onNodeWithTag("semester_chip_$sem").performClick()
    waitForTagDisplayed("course_card_$firstCourseId")

    // Long click single course -> confirm delete -> Undo
    composeTestRule.onNodeWithTag("course_card_$firstCourseId").performTouchInput { longClick() }
    waitForTagDisplayed("confirm_delete_course_$firstCourseId")
    composeTestRule.onNodeWithTag("confirm_delete_course_$firstCourseId").performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("復原").fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(1, runBlocking { app.repository.getAllCourses().count { it.semester == sem } })

    composeTestRule
      .onNodeWithText("復原")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      runBlocking { app.repository.getAllCourses().count { it.semester == sem } } == 2
    }

    // Delete entire semester via Semester Manager sheet -> Undo
    composeTestRule.onNodeWithTag("manage_semesters_button").performClick()
    waitForTagDisplayed("delete_semester_$sem")
    composeTestRule.onNodeWithTag("delete_semester_$sem").performClick()
    waitForTagDisplayed("confirm_delete_semester_$sem")
    composeTestRule.onNodeWithTag("confirm_delete_semester_$sem").performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("復原").fetchSemanticsNodes().isNotEmpty()
    }
    assertEquals(0, runBlocking { app.repository.getAllCourses().count { it.semester == sem } })

    composeTestRule
      .onNodeWithText("復原")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      runBlocking { app.repository.getAllCourses().count { it.semester == sem } } == 2
    }
  }

  @Test
  fun `analytics session delete via ui and undo restores pomodoro session`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication

    val sessionId = runBlocking {
      app.repository.recordPomodoroSession(
        taskId = null,
        taskTitleSnapshot = "可復原專注紀錄",
        mode = PomodoroMode.FOCUS,
        durationMinutes = 25,
        actualElapsedSeconds = 1500,
        deviationSeconds = 0,
      )
      app.repository.allPomodoroSessions.first()
        .first { it.taskTitleSnapshot == "可復原專注紀錄" }
        .id
    }

    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    waitForTagDisplayed("analytics_hero_card")
    composeTestRule.onNodeWithTag("analytics_page_tab_2").performClick()
    waitForTagExists("analytics_delete_session_$sessionId")

    composeTestRule
      .onNodeWithTag("analytics_delete_session_$sessionId")
      .performScrollTo()
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithText("復原").fetchSemanticsNodes().isNotEmpty()
    }
    assertTrue(runBlocking { app.repository.allPomodoroSessions.first().none { it.id == sessionId } })

    composeTestRule
      .onNodeWithText("復原")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
      runBlocking { app.repository.allPomodoroSessions.first().any { it.id == sessionId } }
    }
  }

  @Test
  fun `task editor shows duplicate and conflict warnings and category manager supports crud`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val app = context.applicationContext as StudyPlannerApplication
    val now = System.currentTimeMillis()

    runBlocking {
      val existing = app.repository.activeTasks.first()
      existing.forEach { app.repository.deleteTask(it.id) }
      app.repository.saveTask(
        StudyTaskEntity(
          title = "完全重複任務",
          courseName = "計組",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          startTimeMillis = now + 3_600_000L,
          dueTimeMillis = now + 7_200_000L,
        )
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_task_fab").performClick()
    waitForTagDisplayed("task_title_input")

    // Default new-task window overlaps [now+1h, now+2h], triggering time conflict warning
    composeTestRule.onNodeWithTag("task_title_input").performTextInput("完全重複任務")
    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("task_conflict_warning_card").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("task_conflict_warning_card").performScrollTo().assertIsDisplayed()

    // Open Category Manager and create, edit, and delete a custom category
    composeTestRule
      .onNodeWithTag("editor_manage_categories_button")
      .performScrollTo()
      .performClick()
    waitForTagDisplayed("category_manager_sheet")

    composeTestRule.onNodeWithTag("category_name_input").performTextInput("實驗實作")
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("category_color_swatch_2")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule
      .onNodeWithTag("category_save_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule.waitForIdle()
    awaitMainCondition {
      runBlocking { app.repository.getAllCategories().any { it.name == "實驗實作" } }
    }
    val customCat = runBlocking {
      app.repository.getAllCategories().first { it.name == "實驗實作" }
    }
    val customKey = customCat.categoryKey

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      composeTestRule.onAllNodesWithTag("category_list_lazy_column").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
      .onNodeWithTag("category_list_lazy_column")
      .performScrollToNode(hasTestTag("category_row_$customKey"))
    composeTestRule
      .onNodeWithTag("edit_category_$customKey")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    composeTestRule
      .onNodeWithTag("category_list_lazy_column")
      .performScrollToNode(hasTestTag("category_name_input"))
    composeTestRule.onNodeWithTag("category_name_input").performTextReplacement("實驗實作II")
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("category_save_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule.waitForIdle()
    awaitMainCondition {
      runBlocking { app.repository.getAllCategories().any { it.categoryKey == customKey && it.name == "實驗實作II" } }
    }
    composeTestRule
      .onNodeWithTag("category_list_lazy_column")
      .performScrollToNode(hasTestTag("category_row_$customKey"))
    composeTestRule
      .onNodeWithTag("delete_category_$customKey")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
    waitForTagExists("confirm_delete_category_$customKey")
    composeTestRule
      .onNodeWithTag("confirm_delete_category_$customKey")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)

    composeTestRule.waitForIdle()
    awaitMainCondition {
      runBlocking { app.repository.getAllCategories().none { it.categoryKey == customKey } }
    }
    composeTestRule
      .onNodeWithTag("close_category_manager_button")
      .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
  }

  @Test
  @Config(qualifiers = "w840dp-h800dp")
  fun `wide screen layout renders expandable wide navigation rail`() {
    composeTestRule.waitForIdle()
    waitForTagDisplayed("nav_rail_toggle")
    waitForTagDisplayed("nav_rail_fab")

    composeTestRule.onNodeWithTag("nav_rail_toggle").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_tab_analytics").assertIsDisplayed().performClick()
    waitForTagDisplayed("analytics_hero_card")
  }
}
