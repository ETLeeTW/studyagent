package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import kotlin.math.roundToInt

@Immutable
data class SemesterComparisonSummary(
  val currentSemester: String,
  val previousSemester: String,
  val currentWeeklyClassHours: Float,
  val previousWeeklyClassHours: Float,
  val weeklyClassHoursDelta: Float,
  val currentAvgDailyFreeMinutes: Int,
  val previousAvgDailyFreeMinutes: Int,
  val avgDailyFreeMinutesDelta: Int,
)

object SemesterComparisonCalculator {

  fun computeComparison(
    allCourses: List<CourseScheduleEntity>,
    availableSemesters: List<String>,
    selectedSemester: String?,
  ): SemesterComparisonSummary? {
    val distinctSemesters =
      (availableSemesters + allCourses.map { it.semester.trim() })
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .sortedDescending()

    if (distinctSemesters.size < 2) return null

    val currentSem = selectedSemester?.takeIf { it in distinctSemesters } ?: distinctSemesters.first()
    val currentIdx = distinctSemesters.indexOf(currentSem)
    val previousSem = distinctSemesters.getOrNull(currentIdx + 1) ?: return null

    val currentCourses = allCourses.filter { it.semester.trim() == currentSem }
    val previousCourses = allCourses.filter { it.semester.trim() == previousSem }
    if (currentCourses.isEmpty() || previousCourses.isEmpty()) return null

    val currHours =
      (currentCourses.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).coerceAtLeast(0) } / 60f * 10f)
        .roundToInt() / 10f
    val prevHours =
      (previousCourses.sumOf { (it.endMinuteOfDay - it.startMinuteOfDay).coerceAtLeast(0) } / 60f * 10f)
        .roundToInt() / 10f

    val currFreeMin = FreeGapFinder.calculateAverageWeekdayFreeMinutes(currentCourses)
    val prevFreeMin = FreeGapFinder.calculateAverageWeekdayFreeMinutes(previousCourses)

    return SemesterComparisonSummary(
      currentSemester = currentSem,
      previousSemester = previousSem,
      currentWeeklyClassHours = currHours,
      previousWeeklyClassHours = prevHours,
      weeklyClassHoursDelta = ((currHours - prevHours) * 10f).roundToInt() / 10f,
      currentAvgDailyFreeMinutes = currFreeMin,
      previousAvgDailyFreeMinutes = prevFreeMin,
      avgDailyFreeMinutesDelta = currFreeMin - prevFreeMin,
    )
  }
}
