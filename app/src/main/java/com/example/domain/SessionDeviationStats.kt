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
