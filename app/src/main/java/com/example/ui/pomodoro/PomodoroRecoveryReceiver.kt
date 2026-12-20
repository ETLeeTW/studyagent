package com.example.ui.pomodoro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.StudyPlannerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PomodoroRecoveryReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val isPackageReplaced = action == Intent.ACTION_MY_PACKAGE_REPLACED
    val isBootCompleted = action == Intent.ACTION_BOOT_COMPLETED
    val isExpiryAlarm = action == PomodoroAlarmScheduler.ACTION_TIMER_TARGET_REACHED

    if (!isPackageReplaced && !isBootCompleted && !isExpiryAlarm) {
      return
    }

    val app = context.applicationContext as? StudyPlannerApplication ?: return
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
      try {
        app.pomodoroController.restoreAndResumeIfNeeded(
          forceWallClockRebase = isBootCompleted,
        )
      } finally {
        pendingResult?.finish()
      }
    }
  }
}
