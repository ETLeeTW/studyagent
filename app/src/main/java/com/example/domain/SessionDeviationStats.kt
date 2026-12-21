package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.PomodoroSessionEntity
import com.example.data.model.PomodoroMode

@Immutable
data class SessionDeviationSummary(
  val sessionCount: Int = 0,
  val totalActualSeconds: Int = 0,
  val totalDeviationSeconds: Int = 0,
  val averageDeviationSeconds: Int = 0,
  val overtimeCount: Int = 0,
  val totalOvertimeSeconds: Int = 0,
  val earlyCount: Int = 0,
  val totalEarlySeconds: Int = 0,
  val onTimeCount: Int = 0,
) {
  companion object {
    fun fromSessions(sessions: List<PomodoroSessionEntity>): SessionDeviationSummary {
      if (sessions.isEmpty()) return SessionDeviationSummary()
      var totalActual = 0
      var totalDeviation = 0
      var overtimeCount = 0
      var totalOvertime = 0
      var earlyCount = 0
      var totalEarly = 0
      var onTimeCount = 0

      for (session in sessions) {
        totalActual += session.effectiveActualSeconds()
        val dev = session.deviationSeconds
        totalDeviation += dev
        when {
          dev > 0 -> {
            overtimeCount++
            totalOvertime += dev
          }
          dev < 0 -> {
            earlyCount++
            totalEarly += -dev
          }
          else -> onTimeCount++
        }
      }

      return SessionDeviationSummary(
        sessionCount = sessions.size,
        totalActualSeconds = totalActual,
        totalDeviationSeconds = totalDeviation,
        averageDeviationSeconds = totalDeviation / sessions.size,
        overtimeCount = overtimeCount,
        totalOvertimeSeconds = totalOvertime,
        earlyCount = earlyCount,
        totalEarlySeconds = totalEarly,
        onTimeCount = onTimeCount,
      )
    }
  }
}

fun PomodoroMode.isBreakMode(): Boolean =
  this == PomodoroMode.SHORT_BREAK || this == PomodoroMode.LONG_BREAK

fun List<PomodoroSessionEntity>.focusOnly(): List<PomodoroSessionEntity> =
  filter { it.mode == PomodoroMode.FOCUS }

fun List<PomodoroSessionEntity>.breakOnly(): List<PomodoroSessionEntity> =
  filter { it.mode.isBreakMode() }

@Immutable
data class SubjectEstimationInsight(
  val categoryKey: String,
  val categoryName: String,
  val colorHex: Long,
  val plannedSeconds: Int,
  val actualSeconds: Int,
  val sessionCount: Int,
  val errorRatePercent: Int,
)

@Immutable
data class FocusHourHeatmapCell(
  val dayOfWeek: Int,
  val hourSlot: Int,
  val totalMinutes: Int,
  val intensity: Float,
)

object FocusInsightsCalculator {
  fun computeSubjectInsights(
    focusSessions: List<PomodoroSessionEntity>,
    tasksById: Map<Long, com.example.data.local.StudyTaskEntity>,
    categoriesByKey: Map<String, com.example.data.local.TaskCategoryEntity>,
  ): List<SubjectEstimationInsight> {
    if (focusSessions.isEmpty()) return emptyList()
    val grouped =
      focusSessions.groupBy { session ->
        val linked = session.taskId?.let { tasksById[it] }
        linked?.categoryKey ?: com.example.data.model.TaskCategory.KEY_OTHER
      }
    return grouped.map { (catKey, list) ->
      val planned = list.sumOf { it.inferredPlannedSeconds() }.coerceAtLeast(1)
      val actual = list.sumOf { it.effectiveActualSeconds() }
      val errPct = (((actual - planned).toDouble() / planned.toDouble()) * 100.0).toInt()
      val catEntity = categoriesByKey[catKey]
      val fallbackColor =
        runCatching { com.example.data.model.TaskCategory.valueOf(catKey).defaultColorHex }
          .getOrDefault(com.example.data.model.TaskCategory.OTHER.defaultColorHex)
      SubjectEstimationInsight(
        categoryKey = catKey,
        categoryName =
          catEntity?.name
            ?: com.example.data.local.TaskCategoryEntity.resolveName(catKey, categoriesByKey),
        colorHex = catEntity?.colorHex ?: fallbackColor,
        plannedSeconds = planned,
        actualSeconds = actual,
        sessionCount = list.size,
        errorRatePercent = errPct,
      )
    }.sortedByDescending { it.actualSeconds }
  }

  fun computeFocusHeatmap(
    focusSessions: List<PomodoroSessionEntity>,
  ): List<FocusHourHeatmapCell> {
    val buckets = Array(8) { IntArray(6) }
    val cal = java.util.Calendar.getInstance()
    for (session in focusSessions) {
      cal.timeInMillis = session.completedAtMillis
      val javaDay = cal.get(java.util.Calendar.DAY_OF_WEEK)
      val isoDay =
        when (javaDay) {
          java.util.Calendar.MONDAY -> 1
          java.util.Calendar.TUESDAY -> 2
          java.util.Calendar.WEDNESDAY -> 3
          java.util.Calendar.THURSDAY -> 4
          java.util.Calendar.FRIDAY -> 5
          java.util.Calendar.SATURDAY -> 6
          else -> 7
        }
      val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
      val slot = (hour / 4).coerceIn(0, 5)
      buckets[isoDay][slot] += (session.effectiveActualSeconds() / 60).coerceAtLeast(1)
    }
    var maxMinutes = 0
    for (d in 1..7) {
      for (s in 0..5) {
        if (buckets[d][s] > maxMinutes) maxMinutes = buckets[d][s]
      }
    }
    val result = mutableListOf<FocusHourHeatmapCell>()
    for (d in 1..7) {
      for (s in 0..5) {
        val mins = buckets[d][s]
        val intensity = if (maxMinutes <= 0) 0f else mins.toFloat() / maxMinutes.toFloat()
        result.add(
          FocusHourHeatmapCell(
            dayOfWeek = d,
            hourSlot = s,
            totalMinutes = mins,
            intensity = intensity,
          )
        )
      }
    }
    return result
  }
}
