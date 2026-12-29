package com.example

import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.createDesktopStudyDatabase
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.preferences.createDesktopPreferencesRepository
import com.example.data.repository.StudyRepository
import com.example.domain.CsvTimetableParser
import com.example.domain.FreeGapFinder
import com.example.domain.StudyBackupCodec
import com.example.domain.TaskConflictDetector
import com.example.platform.NoOpPlatformCalendarBridge
import com.example.platform.NoOpPlatformStudyHooks
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopSharedTests {
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    tempDir = Files.createTempDirectory("study_planner_desktop_test").toFile()
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  @Test
  fun `bundled sqlite room db supports task course pomodoro CRUD and backup roundtrip`() = runBlocking {
    val db = createDesktopStudyDatabase(File(tempDir, "test.db"))
    val prefs = createDesktopPreferencesRepository(File(tempDir, "prefs.preferences_pb"))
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

    try {
      val now = System.currentTimeMillis()
      val taskId =
        repo.saveTask(
          StudyTaskEntity(
            title = "Windows 專題報告",
            courseName = "軟體工程",
            categoryKey = TaskCategory.KEY_PROJECT,
            priority = TaskPriority.HIGH,
            startTimeMillis = now,
            dueTimeMillis = now + 3_600_000L,
          )
        )
      assertTrue(taskId > 0L)
      assertEquals(1, repo.getActiveTasksOnce().size)

      repo.addCourse(
        CourseScheduleEntity(
          courseName = "軟體工程",
          semester = "114-2",
          dayOfWeek = 1,
          startMinuteOfDay = 550,
          endMinuteOfDay = 660,
          classroom = "資電204",
          credits = 3f,
        )
      )
      assertEquals(1, repo.getAllCourses().size)

      repo.recordPomodoroSession(
        taskId = taskId,
        taskTitleSnapshot = "Windows 專題報告",
        mode = PomodoroMode.FOCUS,
        durationMinutes = 25,
        actualElapsedSeconds = 1500,
        deviationSeconds = 0,
      )
      assertEquals(1, repo.observeTodayFocusSessions(StudyRepository.todayDateKey()).first().size)

      val backupJson = repo.exportFullBackupJson()
      val preview = StudyBackupCodec.decode(backupJson).getOrThrow()
      assertEquals(1, preview.taskCount)
      assertEquals(1, preview.courseCount)
      assertEquals(1, preview.sessionCount)

      val db2 = createDesktopStudyDatabase(File(tempDir, "restored.db"))
      val prefs2 = createDesktopPreferencesRepository(File(tempDir, "restored.preferences_pb"))
      val repo2 =
        StudyRepository(
          database = db2,
          taskDao = db2.studyTaskDao(),
          categoryDao = db2.taskCategoryDao(),
          courseDao = db2.courseScheduleDao(),
          pomodoroDao = db2.pomodoroSessionDao(),
          distractionDao = db2.distractionLogDao(),
          templateDao = db2.taskTemplateDao(),
          preferencesRepository = prefs2,
          calendarBridge = NoOpPlatformCalendarBridge,
          platformHooks = NoOpPlatformStudyHooks,
        )
      try {
        val summary = repo2.importFullBackup(preview, overwrite = true)
        assertEquals(1, summary.taskCount)
        assertEquals(1, summary.courseCount)
        assertEquals(1, summary.sessionCount)
        assertEquals("Windows 專題報告", repo2.getActiveTasksOnce().single().title)
      } finally {
        db2.close()
      }
    } finally {
      db.close()
    }
  }

  @Test
  fun `desktop preferences persist alwaysOnTop and closeToTray flags`() = runBlocking {
    val prefs = createDesktopPreferencesRepository(File(tempDir, "desktop_prefs.preferences_pb"))
    val initial = prefs.preferencesFlow.first()
    assertFalse(initial.desktopAlwaysOnTop)
    assertTrue(initial.desktopCloseToTray)

    prefs.setDesktopAlwaysOnTop(true)
    prefs.setDesktopCloseToTray(false)

    val updated = prefs.preferencesFlow.first()
    assertTrue(updated.desktopAlwaysOnTop)
    assertFalse(updated.desktopCloseToTray)
  }

  @Test
  fun `shared domain parsers and gap finder work on desktop jvm`() {
    val csv = CsvTimetableParser.parse(CsvTimetableParser.SAMPLE_CSV, "114-2")
    assertTrue(csv.courses.isNotEmpty())
    assertTrue(csv.errors.isEmpty())

    val conflicts =
      TaskConflictDetector.computeConflictingTaskIds(
        listOf(
          StudyTaskEntity(
            id = 1L,
            title = "A",
            startTimeMillis = 100_000L,
            dueTimeMillis = 200_000L,
          ),
          StudyTaskEntity(
            id = 2L,
            title = "B",
            startTimeMillis = 150_000L,
            dueTimeMillis = 250_000L,
          ),
        )
      )
    assertTrue(1L in conflicts && 2L in conflicts)

    val cal = java.util.Calendar.getInstance().apply {
      set(2026, java.util.Calendar.DECEMBER, 28, 7, 0, 0)
      set(java.util.Calendar.MILLISECOND, 0)
    }
    val dayStart = cal.timeInMillis
    val gaps =
      FreeGapFinder.findFreeGapsForDate(
        dateMillis = dayStart,
        courses = emptyList(),
        activeTasks =
          listOf(
            StudyTaskEntity(
              id = 10L,
              title = "Morning",
              startTimeMillis = dayStart + 60 * 60_000L,
              dueTimeMillis = dayStart + 3 * 60 * 60_000L,
            ),
            StudyTaskEntity(
              id = 11L,
              title = "Noon",
              startTimeMillis = dayStart + 4 * 60 * 60_000L,
              dueTimeMillis = dayStart + 5 * 60 * 60_000L,
            ),
          ),
        nowMillis = dayStart,
        windowStartMinute = 7 * 60,
        windowEndMinute = 13 * 60,
        minGapMinutes = 30,
      )
    assertTrue(gaps.any { it.startMinuteOfDay == 10 * 60 && it.endMinuteOfDay == 11 * 60 })
  }
}
