package com.example.data.reminder

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.StudyDatabase
import com.example.data.local.getInstance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TaskReminderAlarmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val appContext = context.applicationContext

    when (action) {
      TaskReminderScheduler.ACTION_SHOW_TASK_REMINDER -> {
        val taskId = intent.getLongExtra(TaskReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return
        val pendingResult: PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
          try {
            TaskReminderNotificationHelper.showReminderIfDue(appContext, taskId)
          } finally {
            pendingResult?.finish()
          }
        }
      }
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_MY_PACKAGE_REPLACED,
      AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
        val pendingResult: PendingResult? = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
          try {
            val tasks = StudyDatabase.getInstance(appContext).studyTaskDao().getActiveTasksOnce()
            TaskReminderScheduler.rescheduleAll(appContext, tasks)
          } finally {
            pendingResult?.finish()
          }
        }
      }
    }
  }
}
