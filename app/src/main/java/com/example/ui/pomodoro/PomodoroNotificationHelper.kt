package com.example.ui.pomodoro

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.PomodoroMode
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
  const val ACTION_NOTIFICATION_DISMISSED = "com.example.pomodoro.ACTION_NOTIFICATION_DISMISSED"

  private val COLOR_FOCUS = Color.parseColor("#2E6F5E")
  private val COLOR_SHORT_BREAK = Color.parseColor("#3D7EA6")
  private val COLOR_LONG_BREAK = Color.parseColor("#5E60CE")
  private val COLOR_OVERTIME = Color.parseColor("#BA1A1A")

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    val liveChannel =
      NotificationChannel(
        CHANNEL_LIVE_ID,
        "番茄鐘即時動態通知",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "顯示專注計時倒數、暫停與超時進度（支援 Android 16 Live Update 即時動態）"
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

  fun isLiveUpdateApiSupported(): Boolean = Build.VERSION.SDK_INT >= 36

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun canPostPromotedNotifications(context: Context): Boolean {
    if (!hasNotificationPermission(context)) return false
    if (Build.VERSION.SDK_INT >= 36) {
      return runCatching {
        NotificationManagerCompat.from(context).canPostPromotedNotifications()
      }.getOrDefault(false)
    }
    return true
  }

  fun isLiveNotificationPromoted(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 36) return false
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
    return runCatching {
      val active = manager.activeNotifications.firstOrNull { it.id == LIVE_NOTIFICATION_ID } ?: return@runCatching false
      (active.notification.flags and Notification.FLAG_PROMOTED_ONGOING) != 0
    }.getOrDefault(false)
  }

  fun hasPromotableCharacteristics(notification: Notification): Boolean {
    return if (Build.VERSION.SDK_INT >= 36) {
      runCatching { notification.hasPromotableCharacteristics() }.getOrDefault(false)
    } else {
      false
    }
  }

  fun openPromotionSettings(context: Context) {
    val targetIntent =
      if (Build.VERSION.SDK_INT >= 36) {
        Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
      }
    targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    try {
      context.startActivity(targetIntent)
    } catch (_: ActivityNotFoundException) {
      val fallbackIntent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
          putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      runCatching { context.startActivity(fallbackIntent) }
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

    val dismissIntent =
      Intent(context, PomodoroTimerService::class.java).apply { action = ACTION_NOTIFICATION_DISMISSED }
    val dismissPendingIntent =
      PendingIntent.getService(
        context,
        106,
        dismissIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val timeLabel = StudyFormatters.formatTimerRemaining(state.remainingSeconds)
    val taskLabel = state.boundTaskTitle?.takeIf { it.isNotBlank() } ?: "自由專注"
    val now = System.currentTimeMillis()
    val accentColor =
      if (state.isOvertime) {
        COLOR_OVERTIME
      } else {
        when (state.mode) {
          PomodoroMode.FOCUS -> COLOR_FOCUS
          PomodoroMode.SHORT_BREAK -> COLOR_SHORT_BREAK
          PomodoroMode.LONG_BREAK -> COLOR_LONG_BREAK
        }
      }

    val title =
      when {
        state.isOvertime -> "${state.mode.label}已超時 $timeLabel"
        state.isRunning -> "${state.mode.label}進行中 · $timeLabel"
        else -> "${state.mode.label}已暫停 · $timeLabel"
      }

    val detailText =
      when {
        state.isOvertime ->
          "累計 ${StudyFormatters.formatDurationSeconds(state.elapsedSeconds)}，請停止並紀錄 · $taskLabel"
        state.isRunning ->
          "已計時 ${StudyFormatters.formatDurationSeconds(state.elapsedSeconds)} · $taskLabel"
        else ->
          "已暫停（累計 ${StudyFormatters.formatDurationSeconds(state.elapsedSeconds)}）· $taskLabel"
      }

    val maxProgress = state.totalSeconds.coerceAtLeast(1)
    val currentProgress = state.elapsedSeconds.coerceIn(0, maxProgress)

    val builder =
      NotificationCompat.Builder(context, CHANNEL_LIVE_ID)
        .setSmallIcon(R.drawable.ic_timer_notification)
        .setContentTitle(title)
        .setContentText(detailText)
        .setSubText(taskLabel)
        .setContentIntent(contentPendingIntent)
        .setDeleteIntent(dismissPendingIntent)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setRequestPromotedOngoing(true)
        .setColor(accentColor)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

    // Android 16 Live Update status chip & timestamp consistency:
    // - Running countdown: use positive Chronometer countdown in chip.
    // - Overtime: show concise overtime duration matching the card title.
    // - Paused: hide chronometer and show concise paused label.
    when {
      state.isOvertime && state.isRunning -> {
        val chipText = if (timeLabel.length <= 6) timeLabel else "超時"
        builder
          .setShowWhen(true)
          .setWhen(now - abs(state.remainingSeconds) * 1000L)
          .setUsesChronometer(true)
          .setChronometerCountDown(false)
          .setShortCriticalText(chipText)
      }
      state.isRunning -> {
        builder
          .setShowWhen(true)
          .setWhen(now + state.remainingSeconds.coerceAtLeast(0) * 1000L)
          .setUsesChronometer(true)
          .setChronometerCountDown(true)
      }
      else -> {
        builder
          .setShowWhen(false)
          .setUsesChronometer(false)
          .setShortCriticalText("已暫停")
      }
    }

    // Use AndroidX ProgressStyle (maps to Notification.ProgressStyle on Android 16+).
    // Do NOT setColorized(true), as colorized notifications are disqualified from Live Updates.
    val progressStyle =
      NotificationCompat.ProgressStyle()
        .setStyledByProgress(true)
        .setProgress(currentProgress)
        .setProgressTrackerIcon(IconCompat.createWithResource(context, R.drawable.ic_timer_notification))
        .setProgressSegments(
          listOf(
            NotificationCompat.ProgressStyle.Segment(maxProgress).setColor(accentColor)
          )
        )

    if (maxProgress >= 600 && !state.isOvertime) {
      progressStyle.setProgressPoints(
        listOf(
          NotificationCompat.ProgressStyle.Point(maxProgress / 2).setColor(accentColor)
        )
      )
    } else if (state.isOvertime) {
      progressStyle.setProgressPoints(
        listOf(
          NotificationCompat.ProgressStyle.Point(maxProgress).setColor(COLOR_OVERTIME)
        )
      )
    }

    builder.setStyle(progressStyle)
    if (Build.VERSION.SDK_INT < 36) {
      builder.setProgress(maxProgress, currentProgress, false)
    }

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
