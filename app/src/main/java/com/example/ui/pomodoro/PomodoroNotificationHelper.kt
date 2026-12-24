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

enum class PomodoroLiveState(val label: String) {
  NORMAL("正常"),
  ENDING_SOON("即將結束"),
  ENDED("已結束"),
  OVERTIME("超時"),
  PAUSED("已暫停"),
}

object PomodoroNotificationHelper {
  const val CHANNEL_LIVE_ID = "pomodoro_live_channel"
  const val CHANNEL_ALERT_ID = "pomodoro_overtime_alert_channel"
  const val LIVE_NOTIFICATION_ID = 4201
  const val OVERTIME_ALERT_NOTIFICATION_ID = 4202
  const val ENDED_NOTIFICATION_ID = 4203

  const val ACTION_TOGGLE_PAUSE = "com.example.pomodoro.ACTION_TOGGLE_PAUSE"
  const val ACTION_STOP_AND_RECORD = "com.example.pomodoro.ACTION_STOP_AND_RECORD"
  const val ACTION_RESET = "com.example.pomodoro.ACTION_RESET"
  const val ACTION_NOTIFICATION_DISMISSED = "com.example.pomodoro.ACTION_NOTIFICATION_DISMISSED"

  val COLOR_FOCUS: Int = Color.parseColor("#2E6F5E")
  val COLOR_SHORT_BREAK: Int = Color.parseColor("#3D7EA6")
  val COLOR_LONG_BREAK: Int = Color.parseColor("#5E60CE")
  val COLOR_ENDING_SOON: Int = Color.parseColor("#C76D00")
  val COLOR_ENDED: Int = Color.parseColor("#1E7A46")
  val COLOR_OVERTIME: Int = Color.parseColor("#BA1A1A")
  val COLOR_PAUSED: Int = Color.parseColor("#5F6368")

  fun endingSoonThresholdSeconds(totalSeconds: Int): Int {
    if (totalSeconds <= 0) return 0
    return (totalSeconds * 0.2).toInt().coerceIn(30, 120).coerceAtMost(totalSeconds - 1).coerceAtLeast(0)
  }

  fun resolveLiveState(state: PomodoroTimerSnapshot): PomodoroLiveState {
    if (state.isEnded) return PomodoroLiveState.ENDED
    if (state.isOvertime) return PomodoroLiveState.OVERTIME
    if (!state.isRunning && state.elapsedSeconds > 0) return PomodoroLiveState.PAUSED
    val threshold = endingSoonThresholdSeconds(state.totalSeconds)
    if (state.isRunning && threshold > 0 && state.remainingSeconds in 1..threshold) {
      return PomodoroLiveState.ENDING_SOON
    }
    return PomodoroLiveState.NORMAL
  }

  fun formatChipText(
    state: PomodoroTimerSnapshot,
    liveState: PomodoroLiveState = resolveLiveState(state),
  ): String {
    return when (liveState) {
      PomodoroLiveState.NORMAL -> {
        val rem = state.remainingSeconds.coerceAtLeast(0)
        if (rem >= 3600) {
          val h = rem / 3600
          val m = (rem % 3600) / 60
          "${h}h${m.toString().padStart(2, '0')}m"
        } else {
          val m = rem / 60
          val s = rem % 60
          "${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        }
      }
      PomodoroLiveState.ENDING_SOON -> {
        val rem = state.remainingSeconds.coerceAtLeast(0)
        if (rem < 60) {
          "剩${rem}s"
        } else {
          val m = rem / 60
          val s = rem % 60
          "剩${m}:${s.toString().padStart(2, '0')}"
        }
      }
      PomodoroLiveState.ENDED -> "已結束"
      PomodoroLiveState.OVERTIME -> {
        val timeLabel = StudyFormatters.formatTimerRemaining(state.remainingSeconds)
        if (timeLabel.length <= 6) timeLabel else "超時"
      }
      PomodoroLiveState.PAUSED -> "已暫停"
    }
  }

  fun iconResForState(liveState: PomodoroLiveState): Int {
    return when (liveState) {
      PomodoroLiveState.NORMAL -> R.drawable.ic_timer_notification
      PomodoroLiveState.ENDING_SOON -> R.drawable.ic_timer_ending_soon
      PomodoroLiveState.ENDED -> R.drawable.ic_timer_done
      PomodoroLiveState.OVERTIME -> R.drawable.ic_timer_overtime
      PomodoroLiveState.PAUSED -> R.drawable.ic_timer_paused
    }
  }

  fun accentColorForState(mode: PomodoroMode, liveState: PomodoroLiveState): Int {
    return when (liveState) {
      PomodoroLiveState.NORMAL ->
        when (mode) {
          PomodoroMode.FOCUS -> COLOR_FOCUS
          PomodoroMode.SHORT_BREAK -> COLOR_SHORT_BREAK
          PomodoroMode.LONG_BREAK -> COLOR_LONG_BREAK
        }
      PomodoroLiveState.ENDING_SOON -> COLOR_ENDING_SOON
      PomodoroLiveState.ENDED -> COLOR_ENDED
      PomodoroLiveState.OVERTIME -> COLOR_OVERTIME
      PomodoroLiveState.PAUSED -> COLOR_PAUSED
    }
  }

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

    val liveChannel =
      NotificationChannel(
        CHANNEL_LIVE_ID,
        "番茄鐘即時動態",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "顯示專注計時倒數與狀態（支援 Android 16 Live Update）"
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
        description = "計時達目標進入超時狀態時提醒"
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

    val liveState = resolveLiveState(state)
    val iconRes = iconResForState(liveState)
    val accentColor = accentColorForState(state.mode, liveState)
    val modeBaseColor = accentColorForState(state.mode, PomodoroLiveState.NORMAL)
    val chipText = formatChipText(state, liveState)
    val timeLabel = StudyFormatters.formatTimerRemaining(state.remainingSeconds)
    val taskLabel = state.boundTaskTitle?.takeIf { it.isNotBlank() } ?: "自由專注"
    val now = System.currentTimeMillis()
    val elapsedLabel = StudyFormatters.formatDurationSeconds(state.elapsedSeconds)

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

    val dismissIntent =
      Intent(context, PomodoroTimerService::class.java).apply { action = ACTION_NOTIFICATION_DISMISSED }
    val dismissPendingIntent =
      PendingIntent.getService(
        context,
        106,
        dismissIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val title =
      when (liveState) {
        PomodoroLiveState.NORMAL -> "${state.mode.label}中"
        PomodoroLiveState.ENDING_SOON -> "即將結束"
        PomodoroLiveState.ENDED -> "${state.mode.label}已結束"
        PomodoroLiveState.OVERTIME -> "${state.mode.label}已超時"
        PomodoroLiveState.PAUSED -> "${state.mode.label}已暫停"
      }

    val detailText =
      when (liveState) {
        PomodoroLiveState.NORMAL -> "剩 $timeLabel · $taskLabel"
        PomodoroLiveState.ENDING_SOON -> "剩 $timeLabel · $taskLabel"
        PomodoroLiveState.ENDED -> {
          val dev = state.elapsedSeconds - state.totalSeconds
          val devText =
            when {
              dev > 0 -> "超時 ${StudyFormatters.formatDurationSeconds(dev)}"
              dev < 0 -> "提前 ${StudyFormatters.formatDurationSeconds(-dev)}"
              else -> "準時"
            }
          "$elapsedLabel ($devText) · $taskLabel"
        }
        PomodoroLiveState.OVERTIME -> "累計 $elapsedLabel · $taskLabel"
        PomodoroLiveState.PAUSED -> "剩 $timeLabel · $taskLabel"
      }

    val maxProgress = state.totalSeconds.coerceAtLeast(1)
    val currentProgress =
      when (liveState) {
        PomodoroLiveState.ENDED, PomodoroLiveState.OVERTIME -> maxProgress
        else -> state.elapsedSeconds.coerceIn(0, maxProgress)
      }

    val lockSummary = "${state.mode.label} · $taskLabel"

    val isOngoingActive = liveState != PomodoroLiveState.ENDED
    val builder =
      NotificationCompat.Builder(context, CHANNEL_LIVE_ID)
        .setSmallIcon(iconRes)
        .setContentTitle(title)
        .setContentText(detailText)
        .setSubText(lockSummary)
        .setContentIntent(contentPendingIntent)
        .setOngoing(isOngoingActive)
        .setAutoCancel(!isOngoingActive)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setRequestPromotedOngoing(isOngoingActive)
        .setColor(accentColor)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setShortCriticalText(chipText)

    if (isOngoingActive) {
      builder
        .setDeleteIntent(dismissPendingIntent)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
    }

    // Android 16 Live Update chip & chronometer sync across all 5 states.
    when (liveState) {
      PomodoroLiveState.NORMAL, PomodoroLiveState.ENDING_SOON -> {
        builder
          .setShowWhen(true)
          .setWhen(now + state.remainingSeconds.coerceAtLeast(0) * 1000L)
          .setUsesChronometer(true)
          .setChronometerCountDown(true)
      }
      PomodoroLiveState.ENDED -> {
        builder
          .setShowWhen(true)
          .setWhen(now)
          .setUsesChronometer(false)
      }
      PomodoroLiveState.OVERTIME -> {
        builder
          .setShowWhen(true)
          .setWhen(now - abs(state.remainingSeconds) * 1000L)
          .setUsesChronometer(true)
          .setChronometerCountDown(false)
      }
      PomodoroLiveState.PAUSED -> {
        builder
          .setShowWhen(false)
          .setUsesChronometer(false)
      }
    }

    // Use AndroidX ProgressStyle with distinct segments, points, and tracker icon per state.
    // Do NOT setColorized(true), as colorized notifications are disqualified from Live Updates.
    val progressStyle =
      NotificationCompat.ProgressStyle()
        .setStyledByProgress(true)
        .setProgress(currentProgress)
        .setProgressTrackerIcon(IconCompat.createWithResource(context, iconRes))

    val threshold = endingSoonThresholdSeconds(maxProgress)
    when (liveState) {
      PomodoroLiveState.NORMAL -> {
        progressStyle.setProgressSegments(
          listOf(NotificationCompat.ProgressStyle.Segment(maxProgress).setColor(accentColor))
        )
        if (maxProgress >= 300) {
          val points =
            listOf(maxProgress / 4, maxProgress / 2, (maxProgress * 3) / 4)
              .distinct()
              .filter { it in 1 until maxProgress }
              .map { NotificationCompat.ProgressStyle.Point(it).setColor(accentColor) }
          if (points.isNotEmpty()) {
            progressStyle.setProgressPoints(points)
          }
        }
      }
      PomodoroLiveState.ENDING_SOON -> {
        val normalPart = (maxProgress - threshold).coerceAtLeast(0)
        val warningPart = (maxProgress - normalPart).coerceAtLeast(0)
        val segments = buildList {
          if (normalPart > 0) {
            add(NotificationCompat.ProgressStyle.Segment(normalPart).setColor(modeBaseColor))
          }
          if (warningPart > 0) {
            add(NotificationCompat.ProgressStyle.Segment(warningPart).setColor(COLOR_ENDING_SOON))
          }
        }
        progressStyle.setProgressSegments(segments)
        if (normalPart in 1 until maxProgress) {
          progressStyle.setProgressPoints(
            listOf(NotificationCompat.ProgressStyle.Point(normalPart).setColor(COLOR_ENDING_SOON))
          )
        }
      }
      PomodoroLiveState.ENDED -> {
        progressStyle.setProgressSegments(
          listOf(NotificationCompat.ProgressStyle.Segment(maxProgress).setColor(COLOR_ENDED))
        )
      }
      PomodoroLiveState.OVERTIME -> {
        progressStyle.setProgressSegments(
          listOf(NotificationCompat.ProgressStyle.Segment(maxProgress).setColor(COLOR_OVERTIME))
        )
        progressStyle.setProgressPoints(
          listOf(NotificationCompat.ProgressStyle.Point(maxProgress).setColor(COLOR_OVERTIME))
        )
      }
      PomodoroLiveState.PAUSED -> {
        progressStyle.setProgressSegments(
          listOf(NotificationCompat.ProgressStyle.Segment(maxProgress).setColor(COLOR_PAUSED))
        )
      }
    }

    builder.setStyle(progressStyle)
    if (Build.VERSION.SDK_INT < 36) {
      builder.setProgress(maxProgress, currentProgress, false)
    }

    if (isOngoingActive) {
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

      val toggleAction =
        NotificationCompat.Action.Builder(
          if (state.isRunning) R.drawable.ic_timer_paused else R.drawable.ic_timer_notification,
          if (state.isRunning) "暫停" else "繼續",
          togglePendingIntent,
        ).build()

      val stopAction =
        NotificationCompat.Action.Builder(
          R.drawable.ic_timer_done,
          "紀錄",
          stopPendingIntent,
        ).build()

      builder.addAction(
        0,
        if (state.isRunning) "暫停" else "繼續",
        togglePendingIntent,
      )
      builder.addAction(
        0,
        "紀錄",
        stopPendingIntent,
      )

      builder.extend(
        NotificationCompat.WearableExtender()
          .addAction(toggleAction)
          .addAction(stopAction)
      )
    }

    return builder.build()
  }

  fun postEndedNotification(
    context: Context,
    finishedSnapshot: PomodoroTimerSnapshot,
    actualSec: Int,
  ) {
    ensureChannels(context)
    if (!hasNotificationPermission(context)) return

    val endedSnapshot =
      finishedSnapshot.copy(
        elapsedSeconds = actualSec,
        remainingSeconds = (finishedSnapshot.totalSeconds - actualSec).coerceAtLeast(0),
        isRunning = false,
        isOvertime = false,
        isEnded = true,
      )
    val notification = buildLiveNotification(context, endedSnapshot)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    try {
      NotificationManagerCompat.from(context).notify(ENDED_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
    }
  }

  fun cancelEndedNotification(context: Context) {
    runCatching {
      NotificationManagerCompat.from(context).cancel(ENDED_NOTIFICATION_ID)
    }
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
        .setSmallIcon(R.drawable.ic_timer_overtime)
        .setColor(COLOR_OVERTIME)
        .setContentTitle("${state.mode.label}已達標")
        .setContentText("已進入超時，請點擊紀錄。")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)
        .addAction(0, "紀錄", stopPendingIntent)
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
