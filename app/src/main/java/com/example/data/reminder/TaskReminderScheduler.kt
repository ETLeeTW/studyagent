package com.example.data.reminder

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.StudyTaskEntity
import java.util.concurrent.TimeUnit

object TaskReminderScheduler {
  private fun uniqueWorkName(taskId: Long): String = "task_reminder_$taskId"

  fun notificationIdForTask(taskId: Long): Int = 5200 + (taskId % 10_000L).toInt()

  fun computeDelayMillis(
    dueTimeMillis: Long,
    reminderMinutesBefore: Int?,
    nowMillis: Long = System.currentTimeMillis(),
  ): Long? {
    val offset = reminderMinutesBefore ?: return null
    if (dueTimeMillis <= nowMillis) return null
    val triggerAt = dueTimeMillis - offset.coerceAtLeast(0) * 60_000L
    return (triggerAt - nowMillis).coerceAtLeast(0L)
  }

  fun scheduleOrCancel(
    context: Context,
    task: StudyTaskEntity,
    nowMillis: Long = System.currentTimeMillis(),
  ) {
    if (task.id <= 0L) return
    val workManager = runCatching { WorkManager.getInstance(context.applicationContext) }.getOrNull() ?: return
    val workName = uniqueWorkName(task.id)

    if (task.isDeleted || task.isCompleted || task.reminderMinutesBefore == null) {
      workManager.cancelUniqueWork(workName)
      return
    }

    val delayMillis = computeDelayMillis(task.dueTimeMillis, task.reminderMinutesBefore, nowMillis)
    if (delayMillis == null) {
      workManager.cancelUniqueWork(workName)
      return
    }

    val inputData = Data.Builder().putLong(TaskReminderWorker.KEY_TASK_ID, task.id).build()
    val request =
      OneTimeWorkRequestBuilder<TaskReminderWorker>()
        .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
        .setInputData(inputData)
        .build()

    workManager.enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, request)
  }

  fun cancel(context: Context, taskId: Long) {
    if (taskId <= 0L) return
    runCatching {
      WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueWorkName(taskId))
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
