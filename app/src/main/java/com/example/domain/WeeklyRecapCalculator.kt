package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Immutable
data class WeeklyRecapSummary(
  val weekRangeLabel: String,
  val totalFocusSeconds: Int,
  val focusSessionCount: Int,
  val completedTasksCount: Int,
  val topCourseName: String,
  val topCourseMinutes: Int,
  val currentStreakDays: Int,
  val bestStreakDays: Int,
  val heatmapCells: List<FocusHourHeatmapCell>,
  val headline: String,
)

object WeeklyRecapCalculator {

  fun computeForRollingWeek(
    allSessions: List<PomodoroSessionEntity>,
    tasks: List<StudyTaskEntity>,
    dailyGoalMinutes: Int,
    weeklyGoalMinutes: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): WeeklyRecapSummary {
    val endDayStart = startOfDayMillis(nowMillis)
    val startDayStart = endDayStart - 6L * 86_400_000L
    val endWindowMillis = endDayStart + 86_400_000L - 1L

    val weekFocusSessions =
      allSessions.filter {
        it.mode == PomodoroMode.FOCUS && it.completedAtMillis in startDayStart..endWindowMillis
      }
    val totalFocusSeconds = weekFocusSessions.sumOf { it.effectiveActualSeconds() }
    val completedTasks =
      tasks.count {
        !it.isDeleted &&
          it.isCompleted &&
          it.updatedAtMillis in startDayStart..endWindowMillis
      }

    val subjectStats = StudyDigestCalculator.computeSubjectFocusStats(tasks, weekFocusSessions)
    val topSubject = subjectStats.firstOrNull { it.focusMinutes > 0 }
    val goalSummary =
      FocusGoalCalculator.compute(
        sessions = allSessions,
        dailyGoalMinutes = dailyGoalMinutes,
        weeklyGoalMinutes = weeklyGoalMinutes,
        nowMillis = nowMillis,
      )
    val heatmapCells = FocusInsightsCalculator.computeFocusHeatmap(weekFocusSessions)

    val fmt = SimpleDateFormat("MM/dd", Locale.TAIWAN)
    val weekLabel = "${fmt.format(Date(startDayStart))} – ${fmt.format(Date(endDayStart))}"

    val headline =
      when {
        totalFocusSeconds == 0 && completedTasks == 0 ->
          "這 7 天尚未記錄專注或完成任務，選一件最小待辦開始吧！"
        goalSummary.weeklyFocusMinutes >= weeklyGoalMinutes ->
          "本週已累積 ${StudyFormatters.formatDurationSeconds(totalFocusSeconds)}，超越每週目標！"
        else ->
          "這 7 天完成 $completedTasks 項任務、累計專注 ${StudyFormatters.formatDurationSeconds(totalFocusSeconds)}。"
      }

    return WeeklyRecapSummary(
      weekRangeLabel = weekLabel,
      totalFocusSeconds = totalFocusSeconds,
      focusSessionCount = weekFocusSessions.size,
      completedTasksCount = completedTasks,
      topCourseName = topSubject?.courseName ?: "尚無主科紀錄",
      topCourseMinutes = topSubject?.focusMinutes ?: 0,
      currentStreakDays = goalSummary.currentStreakDays,
      bestStreakDays = goalSummary.bestStreakDays,
      heatmapCells = heatmapCells,
      headline = headline,
    )
  }

  private fun startOfDayMillis(millis: Long): Long {
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    return cal.timeInMillis
  }
}
