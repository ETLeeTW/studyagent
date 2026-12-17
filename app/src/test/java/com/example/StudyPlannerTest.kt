package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.repository.StudyRepository
import com.example.domain.CsvTimetableParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
            category = TaskCategory.PRESENTATION,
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
  fun `bottom navigation switches across all four tabs`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("add_task_fab").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_pomodoro").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("pomodoro_timer_text").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_timetable").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_csv_import_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_analytics").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("analytics_hero_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("analytics_range_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule
      .onNodeWithTag("analytics_lazy_column")
      .performScrollToNode(hasTestTag("daily_focus_chart_card"))
    composeTestRule.onNodeWithTag("daily_focus_chart_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_tab_sync").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("grant_calendar_permission_button").assertIsDisplayed()
  }
}
