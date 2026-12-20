package com.example.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.StudyPlannerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TaskReminderActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != ACTION_MARK_COMPLETED) return
    val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
    if (taskId <= 0L) return

    val pendingResult = goAsync()
    val app = context.applicationContext as? StudyPlannerApplication
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        app?.repository?.toggleTaskCompleted(taskId, true)
        NotificationManagerCompat.from(context.applicationContext)
          .cancel(TaskReminderScheduler.notificationIdForTask(taskId))
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_MARK_COMPLETED = "com.example.reminder.ACTION_MARK_COMPLETED"
    const val EXTRA_TASK_ID = "extra_task_id"
  }
}
