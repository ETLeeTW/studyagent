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
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.StudyDatabase
import com.example.data.local.TaskCategoryEntity
import com.example.ui.ROUTE_POMODORO
import com.example.ui.ROUTE_SCHEDULE
import com.example.util.StudyFormatters

class TaskReminderWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val taskId = inputData.getLong(KEY_TASK_ID, -1L)
    if (taskId <= 0L) return Result.success()

    val db = StudyDatabase.getInstance(applicationContext)
    val task = db.studyTaskDao().getTaskById(taskId) ?: return Result.success()
    if (task.isDeleted || task.isCompleted || task.reminderMinutesBefore == null) {
      return Result.success()
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(
          applicationContext,
          Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    ) {
      return Result.success()
    }

    ensureNotificationChannel(applicationContext)

    val categoriesByKey = db.taskCategoryDao().getAll().associateBy { it.categoryKey }
    val categoryName = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
    val notifId = TaskReminderScheduler.notificationIdForTask(task.id)

    val openScheduleIntent =
      Intent(applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, ROUTE_SCHEDULE)
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        applicationContext,
        notifId,
        openScheduleIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val completeIntent =
      Intent(applicationContext, TaskReminderActionReceiver::class.java).apply {
        action = TaskReminderActionReceiver.ACTION_MARK_COMPLETED
        putExtra(TaskReminderActionReceiver.EXTRA_TASK_ID, task.id)
      }
    val completePendingIntent =
      PendingIntent.getBroadcast(
        applicationContext,
        notifId + 10_000,
        completeIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val startFocusIntent =
      Intent(applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, ROUTE_POMODORO)
        putExtra(MainActivity.EXTRA_POMODORO_TASK_ID, task.id)
      }
    val focusPendingIntent =
      PendingIntent.getActivity(
        applicationContext,
        notifId + 20_000,
        startFocusIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val dueText = StudyFormatters.formatDateTime(task.dueTimeMillis)
    val collapsedBody = "${task.title} · 截止 $dueText"
    val expandedDetails = buildList {
      add(task.title)
      add(categoryName)
      if (task.courseName.isNotBlank()) add(task.courseName)
      add("截止 $dueText")
    }.joinToString(" · ")

    val notification =
      NotificationCompat.Builder(applicationContext, CHANNEL_ID)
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

    NotificationManagerCompat.from(applicationContext).notify(notifId, notification)
    return Result.success()
  }

  companion object {
    const val KEY_TASK_ID = "task_id"
    const val CHANNEL_ID = "study_task_reminder_channel"

    fun ensureNotificationChannel(context: Context) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager =
          context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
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
  }
}
