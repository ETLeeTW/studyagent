package com.example.ui.analytics

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AnalyticsRange(val days: Int, val label: String) {
  SEVEN_DAYS(7, "近 7 天"),
  FOURTEEN_DAYS(14, "近 14 天"),
  THIRTY_DAYS(30, "近 30 天"),
}

@Immutable
data class DailyFocusStat(
  val dateKey: String,
  val shortLabel: String,
  val fullLabel: String,
  val actualSeconds: Int,
  val deviationSeconds: Int,
  val minutes: Int,
  val sessionCount: Int,
) {
  val chartMinutes: Float
    get() = actualSeconds / 60f
}

@Immutable
data class FocusSessionDeviationItem(
  val id: Long,
  val taskId: Long?,
  val mode: PomodoroMode,
  val title: String,
  val plannedSeconds: Int,
  val actualSeconds: Int,
  val deviationSeconds: Int,
  val completedAtMillis: Long,
)

@Immutable
data class CategoryStat(
  val category: TaskCategory,
  val totalCount: Int,
  val completedCount: Int,
) {
  val pendingCount: Int get() = (totalCount - completedCount).coerceAtLeast(0)
  val completionRatio: Float get() = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount
}

@Immutable
data class WeekdayCourseStat(
  val dayOfWeek: Int,
  val shortLabel: String,
  val totalMinutes: Int,
  val courseCount: Int,
) {
  val hours: Float get() = totalMinutes / 60f
}

@Immutable
data class AnalyticsUiState(
  val selectedRange: AnalyticsRange = AnalyticsRange.SEVEN_DAYS,
  val dailyFocusStats: List<DailyFocusStat> = emptyList(),
  val totalFocusSecondsInRange: Int = 0,
  val totalFocusMinutesInRange: Int = 0,
  val totalFocusSessionsInRange: Int = 0,
  val averageDailyFocusSeconds: Int = 0,
  val averageDailyFocusMinutes: Float = 0f,
  val allTimeFocusSeconds: Int = 0,
  val allTimeFocusMinutes: Int = 0,
  val allTimeFocusSessions: Int = 0,
  val totalDeviationSecondsInRange: Int = 0,
  val allTimeDeviationSeconds: Int = 0,
  val averageDeviationSecondsInRange: Int = 0,
  val overtimeSessionCountInRange: Int = 0,
  val earlySessionCountInRange: Int = 0,
  val onTimeSessionCountInRange: Int = 0,
  val recentDeviationItems: List<FocusSessionDeviationItem> = emptyList(),
  val availableTasks: List<StudyTaskEntity> = emptyList(),
  val totalTasks: Int = 0,
  val completedTasks: Int = 0,
  val completionRate: Float = 0f,
  val categoryStats: List<CategoryStat> = emptyList(),
  val weeklyCourseStats: List<WeekdayCourseStat> = emptyList(),
  val totalWeeklyCourseMinutes: Int = 0,
)

class AnalyticsViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository
  private val selectedRange = MutableStateFlow(AnalyticsRange.SEVEN_DAYS)

  val uiState: StateFlow<AnalyticsUiState> =
    combine(
        repository.activeTasks,
        repository.allFocusSessions,
        repository.recentPomodoroSessions,
        repository.allCourses,
        selectedRange,
      ) { tasks, focusSessions, recentAllSessions, courses, range ->
        buildAnalyticsState(tasks, focusSessions, recentAllSessions, courses, range)
      }
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnalyticsUiState(),
      )

  fun selectRange(range: AnalyticsRange) {
    selectedRange.value = range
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

  private fun buildAnalyticsState(
    tasks: List<StudyTaskEntity>,
    focusSessions: List<PomodoroSessionEntity>,
    recentAllSessions: List<PomodoroSessionEntity>,
    courses: List<CourseScheduleEntity>,
    range: AnalyticsRange,
  ): AnalyticsUiState {
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val shortFmt = SimpleDateFormat("MM/dd", Locale.US)
    val fullFmt = SimpleDateFormat("MM/dd (E)", Locale.TRADITIONAL_CHINESE)

    val sessionsByDate = focusSessions.groupBy { it.dateKey }
    val dailyStats = mutableListOf<DailyFocusStat>()
    val sessionsInRange = mutableListOf<PomodoroSessionEntity>()
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -(range.days - 1))

    repeat(range.days) {
      val date = cal.time
      val key = keyFmt.format(date)
      val daySessions = sessionsByDate[key].orEmpty()
      sessionsInRange.addAll(daySessions)
      val dayActualSec = daySessions.sumOf { it.effectiveActualSeconds() }
      val dayDevSec = daySessions.sumOf { it.deviationSeconds }
      dailyStats.add(
        DailyFocusStat(
          dateKey = key,
          shortLabel = shortFmt.format(date),
          fullLabel = fullFmt.format(date),
          actualSeconds = dayActualSec,
          deviationSeconds = dayDevSec,
          minutes = dayActualSec / 60,
          sessionCount = daySessions.size,
        )
      )
      cal.add(Calendar.DAY_OF_YEAR, 1)
    }

    val rangeSeconds = dailyStats.sumOf { it.actualSeconds }
    val rangeMinutes = rangeSeconds / 60
    val rangeSessions = dailyStats.sumOf { it.sessionCount }
    val avgDailySec = if (dailyStats.isEmpty()) 0 else rangeSeconds / dailyStats.size
    val avgDailyMin = if (dailyStats.isEmpty()) 0f else (rangeSeconds / 60f) / dailyStats.size

    val allTimeSec = focusSessions.sumOf { it.effectiveActualSeconds() }
    val allTimeMin = allTimeSec / 60
    val rangeDeviationSec = sessionsInRange.sumOf { it.deviationSeconds }
    val allTimeDeviationSec = focusSessions.sumOf { it.deviationSeconds }
    val avgDeviationSec =
      if (sessionsInRange.isEmpty()) 0 else rangeDeviationSec / sessionsInRange.size

    val overtimeCount = sessionsInRange.count { it.deviationSeconds > 0 }
    val earlyCount = sessionsInRange.count { it.deviationSeconds < 0 }
    val onTimeCount = sessionsInRange.count { it.deviationSeconds == 0 }

    val recentItems =
      recentAllSessions.take(8).map { session ->
        FocusSessionDeviationItem(
          id = session.id,
          taskId = session.taskId,
          mode = session.mode,
          title = session.taskTitleSnapshot?.takeIf { it.isNotBlank() } ?: "${session.mode.label}時段",
          plannedSeconds = session.inferredPlannedSeconds(),
          actualSeconds = session.effectiveActualSeconds(),
          deviationSeconds = session.deviationSeconds,
          completedAtMillis = session.completedAtMillis,
        )
      }

    val completedTasks = tasks.count { it.isCompleted }
    val totalTasks = tasks.size
    val completionRate = if (totalTasks == 0) 0f else completedTasks.toFloat() / totalTasks

    val catStats =
      TaskCategory.entries.map { category ->
        val matching = tasks.filter { it.category == category }
        CategoryStat(
          category = category,
          totalCount = matching.size,
          completedCount = matching.count { it.isCompleted },
        )
      }

    val coursesByDay = courses.groupBy { it.dayOfWeek }
    val weeklyStats =
      (1..7).map { day ->
        val dayCourses = coursesByDay[day].orEmpty()
        val mins = dayCourses.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).coerceAtLeast(0) }
        WeekdayCourseStat(
          dayOfWeek = day,
          shortLabel = StudyFormatters.dayOfWeekShortLabel(day),
          totalMinutes = mins,
          courseCount = dayCourses.size,
        )
      }

    return AnalyticsUiState(
      selectedRange = range,
      dailyFocusStats = dailyStats,
      totalFocusSecondsInRange = rangeSeconds,
      totalFocusMinutesInRange = rangeMinutes,
      totalFocusSessionsInRange = rangeSessions,
      averageDailyFocusSeconds = avgDailySec,
      averageDailyFocusMinutes = avgDailyMin,
      allTimeFocusSeconds = allTimeSec,
      allTimeFocusMinutes = allTimeMin,
      allTimeFocusSessions = focusSessions.size,
      totalDeviationSecondsInRange = rangeDeviationSec,
      allTimeDeviationSeconds = allTimeDeviationSec,
      averageDeviationSecondsInRange = avgDeviationSec,
      overtimeSessionCountInRange = overtimeCount,
      earlySessionCountInRange = earlyCount,
      onTimeSessionCountInRange = onTimeCount,
      recentDeviationItems = recentItems,
      availableTasks = tasks,
      totalTasks = totalTasks,
      completedTasks = completedTasks,
      completionRate = completionRate,
      categoryStats = catStats,
      weeklyCourseStats = weeklyStats,
      totalWeeklyCourseMinutes = weeklyStats.sumOf { it.totalMinutes },
    )
  }
}
