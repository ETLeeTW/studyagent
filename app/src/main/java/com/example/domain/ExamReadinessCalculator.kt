package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class ScheduleHealthLevel(val label: String) {
  HEALTHY("節奏穩健"),
  ATTENTION("留意負荷"),
  OVERLOADED("建議減負"),
}

@Immutable
data class ExamForecastItem(
  val task: StudyTaskEntity,
  val daysRemaining: Int,
  val adjustedNeededHours: Float,
  val loggedHours: Float,
  val remainingHours: Float,
  val currentDailyPaceHours: Float,
  val recommendedExtraDailyMinutes: Int,
  val appliedErrorRatePercent: Int,
)

@Immutable
data class ExamReadinessSummary(
  val forecasts: List<ExamForecastItem> = emptyList(),
  val recentSevenDayPaceMinutesPerDay: Int = 0,
  val overdueCount: Int = 0,
  val conflictingTaskPairsCount: Int = 0,
  val healthLevel: ScheduleHealthLevel = ScheduleHealthLevel.HEALTHY,
  val headlineText: String = "",
)

object ExamReadinessCalculator {

  fun compute(
    tasks: List<StudyTaskEntity>,
    courses: List<CourseScheduleEntity>,
    allFocusSessions: List<PomodoroSessionEntity>,
    subjectInsights: List<SubjectEstimationInsight>,
    defaultPomodoroMinutes: Int = 25,
    nowMillis: Long = System.currentTimeMillis(),
  ): ExamReadinessSummary {
    val startOfToday = startOfDayMillis(nowMillis)
    val sevenDaysAgo = startOfToday - 6L * 86_400_000L

    val recentFocusSeconds =
      allFocusSessions
        .filter { it.mode == PomodoroMode.FOCUS && it.completedAtMillis in sevenDaysAgo..nowMillis }
        .sumOf { it.effectiveActualSeconds() }
    val paceMinutesPerDay = (recentFocusSeconds / 60f / 7f).roundToInt().coerceAtLeast(0)
    val paceHoursPerDay = paceMinutesPerDay / 60f

    val examInsight = subjectInsights.firstOrNull { it.categoryKey == TaskCategory.KEY_EXAM }
    val globalErrorPct =
      if (examInsight != null && examInsight.sessionCount >= 2) {
        examInsight.errorRatePercent.coerceIn(-30, 80)
      } else {
        val avg =
          subjectInsights
            .takeIf { it.isNotEmpty() }
            ?.map { it.errorRatePercent }
            ?.average()
            ?.roundToInt() ?: 0
        avg.coerceIn(-25, 60)
      }

    val upcomingExams =
      tasks
        .filter {
          !it.isDeleted &&
            !it.isCompleted &&
            it.categoryKey == TaskCategory.KEY_EXAM &&
            it.dueTimeMillis >= startOfToday
        }
        .sortedBy { it.dueTimeMillis }
        .take(5)

    val forecasts =
      upcomingExams.map { exam ->
        val examDayStart = startOfDayMillis(exam.dueTimeMillis)
        val daysRemaining =
          (((examDayStart - startOfToday) / 86_400_000L).toInt()).coerceAtLeast(1)

        val baseHours =
          if (exam.estimatedPomodoros > 0) {
            (exam.estimatedPomodoros * defaultPomodoroMinutes.coerceIn(15, 90)) / 60f
          } else {
            // Reasonable default effort when user hasn't entered Pomodoros yet
            4.0f
          }
        val multiplier = 1f + (globalErrorPct / 100f)
        val adjustedHours = (baseHours * multiplier).coerceAtLeast(0.5f)

        val courseKey = exam.courseName.trim()
        val matchingTaskIds =
          tasks
            .filter {
              it.id == exam.id ||
                (courseKey.isNotEmpty() &&
                  !it.isDeleted &&
                  it.courseName.trim().equals(courseKey, ignoreCase = true) &&
                  it.categoryKey == TaskCategory.KEY_EXAM)
            }
            .map { it.id }
            .toSet()

        val loggedSeconds =
          allFocusSessions
            .filter { it.mode == PomodoroMode.FOCUS && it.taskId != null && it.taskId in matchingTaskIds }
            .sumOf { it.effectiveActualSeconds() }
        val loggedHours = loggedSeconds / 3600f
        val remainingHours = (adjustedHours - loggedHours).coerceAtLeast(0f)

        val requiredHoursPerDay = remainingHours / daysRemaining.toFloat()
        val extraHoursPerDay = (requiredHoursPerDay - paceHoursPerDay).coerceAtLeast(0f)
        val extraDailyMinutes =
          if (remainingHours <= 0.05f) 0 else ceil(extraHoursPerDay * 60.0).toInt()

        ExamForecastItem(
          task = exam,
          daysRemaining = daysRemaining,
          adjustedNeededHours = adjustedHours,
          loggedHours = loggedHours,
          remainingHours = remainingHours,
          currentDailyPaceHours = paceHoursPerDay,
          recommendedExtraDailyMinutes = extraDailyMinutes,
          appliedErrorRatePercent = globalErrorPct,
        )
      }

    val activeUnfinished = tasks.filter { !it.isDeleted && !it.isCompleted }
    val overdueCount = activeUnfinished.count { it.dueTimeMillis < nowMillis }
    val conflictMap = TaskConflictDetector.computeConflictingTaskIds(activeUnfinished)
    val conflictCount = conflictMap.values.sumOf { it.size } / 2

    val maxExtraMinutes = forecasts.maxOfOrNull { it.recommendedExtraDailyMinutes } ?: 0
    val healthLevel =
      when {
        overdueCount >= 3 || conflictCount >= 3 || maxExtraMinutes >= 90 -> ScheduleHealthLevel.OVERLOADED
        overdueCount >= 1 || conflictCount >= 1 || maxExtraMinutes >= 30 -> ScheduleHealthLevel.ATTENTION
        else -> ScheduleHealthLevel.HEALTHY
      }

    val primaryForecast = forecasts.firstOrNull()
    val headlineText =
      when {
        primaryForecast != null && primaryForecast.remainingHours <= 0.05f ->
          "「${primaryForecast.task.title}」已達成目前複習時數預估，維持步調即可！"
        primaryForecast != null && primaryForecast.recommendedExtraDailyMinutes > 0 -> {
          val remHoursFormatted = String.format("%.1f", primaryForecast.remainingHours)
          "以近 7 天平均每日 ${paceMinutesPerDay} 分速度，距「${primaryForecast.task.title}」還差 $remHoursFormatted 小時，建議每天多專注 ${primaryForecast.recommendedExtraDailyMinutes} 分鐘"
        }
        primaryForecast != null ->
          "以近 7 天平均每日 ${paceMinutesPerDay} 分節奏，可在「${primaryForecast.task.title}」考前順利達標"
        overdueCount > 0 || conflictCount > 0 ->
          "目前有 $overdueCount 筆逾期、$conflictCount 筆時段衝突，建議微調排程避免累積壓力"
        else ->
          "近 7 天平均每日專注 $paceMinutesPerDay 分鐘，無逾期或衝突排程，整體狀態良好"
      }

    return ExamReadinessSummary(
      forecasts = forecasts,
      recentSevenDayPaceMinutesPerDay = paceMinutesPerDay,
      overdueCount = overdueCount,
      conflictingTaskPairsCount = conflictCount,
      healthLevel = healthLevel,
      headlineText = headlineText,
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
