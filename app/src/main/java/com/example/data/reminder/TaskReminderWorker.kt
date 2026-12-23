package com.example.data.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class TaskReminderWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val taskId = inputData.getLong(KEY_TASK_ID, -1L)
    if (taskId <= 0L) return Result.success()
    TaskReminderNotificationHelper.showReminderIfDue(applicationContext, taskId)
    return Result.success()
  }

  companion object {
    const val KEY_TASK_ID = "task_id"
    const val CHANNEL_ID = TaskReminderNotificationHelper.CHANNEL_ID

    fun ensureNotificationChannel(context: Context) {
      TaskReminderNotificationHelper.ensureNotificationChannel(context)
    }
  }
}
