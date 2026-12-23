package com.example.data.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.AlarmManagerCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.StudyTaskEntity
import java.util.concurrent.TimeUnit

object TaskReminderScheduler {
  const val ACTION_SHOW_TASK_REMINDER = "com.example.reminder.ACTION_SHOW_TASK_REMINDER"
  const val EXTRA_TASK_ID = "extra_task_id"

  private fun uniqueWorkName(taskId: Long): String = "task_reminder_$taskId"

  fun notificationIdForTask(taskId: Long): Int = 5200 + (taskId % 10_000L).toInt()

  private fun alarmRequestCodeForTask(taskId: Long): Int = 6200 + (taskId % 10_000L).toInt()

  fun computeTriggerAtMillis(
    dueTimeMillis: Long,
    reminderMinutesBefore: Int?,
    nowMillis: Long = System.currentTimeMillis(),
  ): Long? {
    val offset = reminderMinutesBefore ?: return null
    if (dueTimeMillis <= nowMillis) return null
    val rawTriggerAt = dueTimeMillis - offset.coerceAtLeast(0) * 60_000L
    return rawTriggerAt.coerceAtLeast(nowMillis)
  }

  fun computeDelayMillis(
    dueTimeMillis: Long,
    reminderMinutesBefore: Int?,
    nowMillis: Long = System.currentTimeMillis(),
  ): Long? {
    val triggerAt = computeTriggerAtMillis(dueTimeMillis, reminderMinutesBefore, nowMillis) ?: return null
    return (triggerAt - nowMillis).coerceAtLeast(0L)
  }

  fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
    return runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
  }

  fun scheduleOrCancel(
    context: Context,
    task: StudyTaskEntity,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    if (task.id <= 0L) return
    val appContext = context.applicationContext

    if (task.isDeleted || task.isCompleted || task.reminderMinutesBefore == null) {
      cancel(appContext, task.id)
      return
    }

    val triggerAtMillis =
      computeTriggerAtMillis(task.dueTimeMillis, task.reminderMinutesBefore, nowMillis)
    if (triggerAtMillis == null) {
      cancel(appContext, task.id)
      return
    }

    scheduleExactOrInexactAlarm(appContext, task.id, triggerAtMillis)

    val delayMillis = (triggerAtMillis - nowMillis).coerceAtLeast(0L)
    val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull()
    if (workManager != null) {
      val inputData = Data.Builder().putLong(TaskReminderWorker.KEY_TASK_ID, task.id).build()
      val request =
        OneTimeWorkRequestBuilder<TaskReminderWorker>()
          .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
          .setInputData(inputData)
          .build()
      workManager.enqueueUniqueWork(uniqueWorkName(task.id), ExistingWorkPolicy.REPLACE, request)
    }
  }

  private fun scheduleExactOrInexactAlarm(
    appContext: Context,
    taskId: Long,
    triggerAtMillis: Long,
  ) {
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pendingIntent = buildAlarmPendingIntent(appContext, taskId, create = true) ?: return

    if (canScheduleExactAlarms(appContext)) {
      try {
        AlarmManagerCompat.setExactAndAllowWhileIdle(
          alarmManager,
          AlarmManager.RTC_WAKEUP,
          triggerAtMillis,
          pendingIntent,
        )
        return
      } catch (_: SecurityException) {
        // Fall through to inexact alarm if exact alarm privilege was revoked.
      }
    }

    runCatching {
      AlarmManagerCompat.setAndAllowWhileIdle(
        alarmManager,
        AlarmManager.RTC_WAKEUP,
        triggerAtMillis,
        pendingIntent,
      )
    }
  }

  internal fun buildAlarmPendingIntent(
    context: Context,
    taskId: Long,
    create: Boolean,
  ): PendingIntent? {
    val appContext = context.applicationContext
    val intent =
      Intent(appContext, TaskReminderAlarmReceiver::class.java).apply {
        action = ACTION_SHOW_TASK_REMINDER
        data = Uri.parse("studyplanner://task_reminder/$taskId")
        putExtra(EXTRA_TASK_ID, taskId)
      }
    val flags =
      if (create) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      } else {
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
      }
    return PendingIntent.getBroadcast(
      appContext,
      alarmRequestCodeForTask(taskId),
      intent,
      flags,
    )
  }

  fun cancel(context: Context, taskId: Long) {
    if (taskId <= 0L) return
    val appContext = context.applicationContext
    val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    val pendingIntent = buildAlarmPendingIntent(appContext, taskId, create = false)
    if (alarmManager != null && pendingIntent != null) {
      runCatching {
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
      }
    }
    runCatching {
      WorkManager.getInstance(appContext).cancelUniqueWork(uniqueWorkName(taskId))
    }
  }

  fun rescheduleAll(
    context: Context,
    tasks: List<StudyTaskEntity>,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    tasks.forEach { task -> scheduleOrCancel(context, task, nowMillis) }
  }
}
