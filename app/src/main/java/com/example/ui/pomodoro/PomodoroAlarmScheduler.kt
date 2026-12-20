package com.example.ui.pomodoro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.AlarmManagerCompat

open class PomodoroAlarmScheduler(private val context: Context) {
  open fun scheduleExpiry(triggerAtElapsedRealtimeMs: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pendingIntent = buildPendingIntent(create = true) ?: return

    val canUseExact =
      Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)

    if (canUseExact) {
      try {
        AlarmManagerCompat.setExactAndAllowWhileIdle(
          alarmManager,
          AlarmManager.ELAPSED_REALTIME_WAKEUP,
          triggerAtElapsedRealtimeMs,
          pendingIntent,
        )
        return
      } catch (_: SecurityException) {
        // Fall back to inexact allow-while-idle alarm when exact permission is unavailable.
      }
    }

    runCatching {
      AlarmManagerCompat.setAndAllowWhileIdle(
        alarmManager,
        AlarmManager.ELAPSED_REALTIME_WAKEUP,
        triggerAtElapsedRealtimeMs,
        pendingIntent,
      )
    }
  }

  open fun cancel() {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pendingIntent = buildPendingIntent(create = false) ?: return
    runCatching {
      alarmManager.cancel(pendingIntent)
      pendingIntent.cancel()
    }
  }

  private fun buildPendingIntent(create: Boolean): PendingIntent? {
    val intent =
      Intent(context.applicationContext, PomodoroRecoveryReceiver::class.java).apply {
        action = ACTION_TIMER_TARGET_REACHED
      }
    val flags =
      if (create) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      }
    return PendingIntent.getBroadcast(
      context.applicationContext,
      REQUEST_CODE_EXPIRY_ALARM,
      intent,
      flags,
    )
  }

  companion object {
    const val ACTION_TIMER_TARGET_REACHED = "com.example.pomodoro.ACTION_TIMER_TARGET_REACHED"
    private const val REQUEST_CODE_EXPIRY_ALARM = 4209
  }
}
