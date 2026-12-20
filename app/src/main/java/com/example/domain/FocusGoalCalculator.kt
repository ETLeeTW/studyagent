package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.PomodoroSessionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Immutable
data class FocusGoalSummary(
  val todayFocusSeconds: Int = 0,
  val todayFocusMinutes: Int = 0,
  val dailyGoalMinutes: Int = 90,
  val weeklyFocusSeconds: Int = 0,
  val weeklyFocusMinutes: Int = 0,
  val weeklyGoalMinutes: Int = 450,
  val currentStreakDays: Int = 0,
  val bestStreakDays: Int = 0,
  val isTodayGoalMet: Boolean = false,
) {
  val dailyProgress: Float
    get() =
      if (dailyGoalMinutes <= 0) 0f
      else (todayFocusSeconds.toFloat() / (dailyGoalMinutes * 60f)).coerceIn(0f, 1f)

  val weeklyProgress: Float
    get() =
      if (weeklyGoalMinutes <= 0) 0f
      else (weeklyFocusSeconds.toFloat() / (weeklyGoalMinutes * 60f)).coerceIn(0f, 1f)
}

object FocusGoalCalculator {
  private const val ONE_DAY_MILLIS = 24L * 60L * 60L * 1000L

  fun compute(
    sessions: List<PomodoroSessionEntity>,
    dailyGoalMinutes: Int,
    weeklyGoalMinutes: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): FocusGoalSummary {
    val safeDailyGoal = dailyGoalMinutes.coerceAtLeast(1)
    val safeWeeklyGoal = weeklyGoalMinutes.coerceAtLeast(1)
    val focusSessions = sessions.focusOnly()

    val secondsByDate = mutableMapOf<String, Int>()
    focusSessions.forEach { session ->
      secondsByDate[session.dateKey] =
        (secondsByDate[session.dateKey] ?: 0) + session.effectiveActualSeconds()
    }

    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val todayCal = normalizedMidnightCalendar(nowMillis)
    val todayKey = keyFmt.format(todayCal.time)
    val todaySeconds = secondsByDate[todayKey] ?: 0

    // Weekly range: Monday..Sunday containing nowMillis
    val weekStartCal =
      (todayCal.clone() as Calendar).apply {
        firstDayOfWeek = Calendar.MONDAY
        val dow = get(Calendar.DAY_OF_WEEK)
        val daysFromMonday =
          when (dow) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
          }
        add(Calendar.DAY_OF_YEAR, -daysFromMonday)
      }
    var weeklySeconds = 0
    val iterWeekCal = weekStartCal.clone() as Calendar
    repeat(7) {
      val key = keyFmt.format(iterWeekCal.time)
      weeklySeconds += secondsByDate[key] ?: 0
      iterWeekCal.add(Calendar.DAY_OF_YEAR, 1)
    }

    val goalSeconds = safeDailyGoal * 60
    val metDateKeys =
      secondsByDate.filterValues { it >= goalSeconds }.keys.toSet()

    val isTodayMet = todayKey in metDateKeys
    var currentStreak = 0
    val streakCal = todayCal.clone() as Calendar
    if (!isTodayMet) {
      streakCal.add(Calendar.DAY_OF_YEAR, -1)
    }
    while (keyFmt.format(streakCal.time) in metDateKeys) {
      currentStreak++
      streakCal.add(Calendar.DAY_OF_YEAR, -1)
    }

    val bestStreak = computeBestStreak(metDateKeys)

    return FocusGoalSummary(
      todayFocusSeconds = todaySeconds,
      todayFocusMinutes = todaySeconds / 60,
      dailyGoalMinutes = safeDailyGoal,
      weeklyFocusSeconds = weeklySeconds,
      weeklyFocusMinutes = weeklySeconds / 60,
      weeklyGoalMinutes = safeWeeklyGoal,
      currentStreakDays = currentStreak,
      bestStreakDays = maxOf(bestStreak, currentStreak),
      isTodayGoalMet = isTodayMet,
    )
  }

  private fun computeBestStreak(metDateKeys: Set<String>): Int {
    if (metDateKeys.isEmpty()) return 0
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val dayEpochs =
      metDateKeys
        .mapNotNull { key ->
          runCatching { keyFmt.parse(key)?.time }
            .getOrNull()
            ?.let { millis ->
              val c = normalizedMidnightCalendar(millis)
              c.timeInMillis / ONE_DAY_MILLIS
            }
        }
        .distinct()
        .sorted()

    if (dayEpochs.isEmpty()) return 0
    var best = 1
    var run = 1
    for (i in 1 until dayEpochs.size) {
      if (dayEpochs[i] == dayEpochs[i - 1] + 1L) {
        run++
        if (run > best) best = run
      } else {
        run = 1
      }
    }
    return best
  }

  private fun normalizedMidnightCalendar(millis: Long): Calendar {
    return Calendar.getInstance().apply {
      timeInMillis = millis
      set(Calendar.HOUR_OF_DAY, 12)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
  }
}
