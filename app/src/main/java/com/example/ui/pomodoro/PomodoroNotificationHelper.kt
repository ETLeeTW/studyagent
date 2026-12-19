package com.example.ui.pomodoro

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.util.StudyFormatters
import kotlin.math.abs

object PomodoroNotificationHelper {
  const val CHANNEL_LIVE_ID = "pomodoro_live_channel"
  const val CHANNEL_ALERT_ID = "pomodoro_overtime_alert_channel"
  const val LIVE_NOTIFICATION_ID = 4201
  const val OVERTIME_ALERT_NOTIFICATION_ID = 4202

  const val ACTION_TOGGLE_PAUSE = "com.example.pomodoro.ACTION_TOGGLE_PAUSE"
  const val ACTION_STOP_AND_RECORD = "com.example.pomodoro.ACTION_STOP_AND_RECORD"
  const val ACTION_RESET = "com.example.pomodoro.ACTION_RESET"

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    val liveChannel =
      NotificationChannel(
        CHANNEL_LIVE_ID,
        "番茄鐘即時狀態通知",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "顯示專注計時倒數、暫停與超時進度"
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
      }

    val alertChannel =
      NotificationChannel(
        CHANNEL_ALERT_ID,
        "番茄鐘超時提醒",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "計時器達到目標時間進入超時狀態時發出提醒"
        enableVibration(true)
      }

    manager.createNotificationChannel(liveChannel)
    manager.createNotificationChannel(alertChannel)
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun buildLiveNotification(context: Context, state: PomodoroTimerSnapshot): Notification {
    ensureChannels(context)

    val openAppIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, "pomodoro")
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        101,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val toggleIntent =
      Intent(context, PomodoroTimerService::class.java).apply { action = ACTION_TOGGLE_PAUSE }
    val togglePendingIntent =
      PendingIntent.getService(
        context,
        102,
        toggleIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent =
      Intent(context, PomodoroTimerService::class.java).apply { action = ACTION_STOP_AND_RECORD }
    val stopPendingIntent =
      PendingIntent.getService(
        context,
        103,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val timeLabel = StudyFormatters.formatTimerRemaining(state.remainingSeconds)
    val taskLabel = state.boundTaskTitle?.takeIf { it.isNotBlank() } ?: "自由專注"
    val now = System.currentTimeMillis()

    val title =
      when {
        state.isOvertime -> "${state.mode.label}已超時 $timeLabel"
        state.isRunning -> "${state.mode.label}進行中 · $timeLabel"
        else -> "${state.mode.label}已暫停 · $timeLabel"
      }

    val detailText =
      when {
        state.isOvertime ->
          "已超過設定時長（累計 ${StudyFormatters.formatDurationSeconds(state.elapsedSeconds)}），請手動停止並紀錄 · $taskLabel"
        state.isRunning ->
          "實際已計時 ${StudyFormatters.formatDurationSeconds(state.elapsedSeconds)} · $taskLabel"
        else ->
          "已計時 ${StudyFormatters.formatDurationSeconds(state.elapsedSeconds)}（暫停中）· $taskLabel"
      }

    val builder =
      NotificationCompat.Builder(context, CHANNEL_LIVE_ID)
        .setSmallIcon(R.drawable.ic_timer_notification)
        .setContentTitle(title)
        .setContentText(detailText)
        .setStyle(NotificationCompat.BigTextStyle().bigText(detailText))
        .setContentIntent(contentPendingIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setShowWhen(state.isRunning)

    if (state.isRunning) {
      val chronometerBase =
        if (state.isOvertime) {
          now - abs(state.remainingSeconds) * 1000L
        } else {
          now + state.remainingSeconds.coerceAtLeast(0) * 1000L
        }
      builder
        .setWhen(chronometerBase)
        .setUsesChronometer(true)
        .setChronometerCountDown(!state.isOvertime)
    }

    if (state.isOvertime) {
      builder.setColorized(true).setColor(0xFFBA1A1A.toInt())
    }

    val maxProgress = state.totalSeconds.coerceAtLeast(1)
    val currentProgress = state.elapsedSeconds.coerceIn(0, maxProgress)
    builder.setProgress(maxProgress, currentProgress, state.isOvertime && state.isRunning)

    builder.addAction(
      0,
      if (state.isRunning) "暫停" else "繼續",
      togglePendingIntent,
    )
    builder.addAction(
      0,
      "停止並紀錄",
      stopPendingIntent,
    )

    return builder.build()
  }

  fun postOvertimeAlert(context: Context, state: PomodoroTimerSnapshot) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val openAppIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, "pomodoro")
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        104,
        openAppIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stopIntent =
      Intent(context, PomodoroTimerService::class.java).apply { action = ACTION_STOP_AND_RECORD }
    val stopPendingIntent =
      PendingIntent.getService(
        context,
        105,
        stopIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERT_ID)
        .setSmallIcon(R.drawable.ic_timer_notification)
        .setContentTitle("${state.mode.label}已達目標時間")
        .setContentText("已進入超時計時，計時器將持續累計直到您手動停止並紀錄。")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)
        .addAction(0, "停止並紀錄", stopPendingIntent)
        .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    try {
      NotificationManagerCompat.from(context).notify(OVERTIME_ALERT_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
    }
  }

  fun cancelOvertimeAlert(context: Context) {
    runCatching {
      NotificationManagerCompat.from(context).cancel(OVERTIME_ALERT_NOTIFICATION_ID)
    }
  }
}
