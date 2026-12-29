package com.example.data.reminder

import android.Manifest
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
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import com.example.data.local.TaskCategoryEntity
import com.example.ui.ROUTE_POMODORO
import com.example.ui.ROUTE_SCHEDULE
import com.example.util.StudyFormatters

object TaskReminderNotificationHelper {
  const val CHANNEL_ID = "study_task_reminder_channel"

  private val recentShownLock = Any()
  private val recentShownTriggers = mutableMapOf<Long, Pair<Long, Int>>()

  fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel =
          NotificationChannel(
              CHANNEL_ID,
              "排程到期提醒",
              NotificationManager.IMPORTANCE_HIGH,
            )
            .apply { description = "學習排程到期前本地通知提醒" }
        manager.createNotificationChannel(channel)
      }
    }
  }

  suspend fun showReminderIfDue(context: Context, taskId: Long): Boolean {
    if (taskId <= 0L) return false
    val appContext = context.applicationContext
    val db = StudyDatabase.getInstance(appContext)
    val task = db.studyTaskDao().getTaskById(taskId) ?: return false
    val reminderOffset = task.reminderMinutesBefore
    if (task.isDeleted || task.isCompleted || reminderOffset == null) {
      TaskReminderScheduler.cancel(appContext, taskId)
      return false
    }

    val triggerSig = task.dueTimeMillis to reminderOffset
    synchronized(recentShownLock) {
      if (recentShownTriggers[taskId] == triggerSig) {
        TaskReminderScheduler.cancel(appContext, taskId)
        return false
      }
      recentShownTriggers[taskId] = triggerSig
    }

    // Cancel any paired backup alarm/WorkManager entry so the reminder fires once.
    TaskReminderScheduler.cancel(appContext, taskId)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(
          appContext,
          Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    ) {
      return false
    }

    ensureNotificationChannel(appContext)

    val categoriesByKey = db.taskCategoryDao().getAll().associateBy { it.categoryKey }
    val categoryName = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
    val notifId = TaskReminderScheduler.notificationIdForTask(task.id)

    val openScheduleIntent =
      Intent(appContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, ROUTE_SCHEDULE)
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        appContext,
        notifId,
        openScheduleIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val completeIntent =
      Intent(appContext, TaskReminderActionReceiver::class.java).apply {
        action = TaskReminderActionReceiver.ACTION_MARK_COMPLETED
        putExtra(TaskReminderActionReceiver.EXTRA_TASK_ID, task.id)
      }
    val completePendingIntent =
      PendingIntent.getBroadcast(
        appContext,
        notifId + 10_000,
        completeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val startFocusIntent =
      Intent(appContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, ROUTE_POMODORO)
        putExtra(MainActivity.EXTRA_POMODORO_TASK_ID, task.id)
      }
    val focusPendingIntent =
      PendingIntent.getActivity(
        appContext,
        notifId + 20_000,
        startFocusIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val dueText = StudyFormatters.formatDateTime(task.dueTimeMillis)
    val collapsedBody = "${task.title} · 截止 $dueText"
    val expandedDetails =
      buildList {
          add(task.title)
          add(categoryName)
          if (task.courseName.isNotBlank()) add(task.courseName)
          add("截止 $dueText")
        }
        .joinToString(" · ")

    val notification =
      NotificationCompat.Builder(appContext, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_timer_notification)
        .setContentTitle("排程截止提醒")
        .setContentText(collapsedBody)
        .setStyle(NotificationCompat.BigTextStyle().bigText(expandedDetails))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)
        .addAction(0, "完成", completePendingIntent)
        .addAction(0, "專注", focusPendingIntent)
        .build()

    NotificationManagerCompat.from(appContext).notify(notifId, notification)
    return true
  }

  fun clearDeduplicationStateForTest() {
    synchronized(recentShownLock) { recentShownTriggers.clear() }
  }
}
