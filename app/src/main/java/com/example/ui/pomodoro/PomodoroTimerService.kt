package com.example.ui.pomodoro

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.StudyPlannerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class PomodoroTimerService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var stateJob: Job? = null
  private var hasStartedForeground = false

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    PomodoroNotificationHelper.ensureChannels(this)
    observeControllerState()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val controller = (application as StudyPlannerApplication).pomodoroController
    when (intent?.action) {
      PomodoroNotificationHelper.ACTION_NOTIFICATION_DISMISSED -> {
        controller.markLiveNotificationDismissed()
        return START_NOT_STICKY
      }
      PomodoroNotificationHelper.ACTION_TOGGLE_PAUSE -> controller.startOrPause()
      PomodoroNotificationHelper.ACTION_STOP_AND_RECORD -> controller.finishCurrentSessionNow()
      PomodoroNotificationHelper.ACTION_RESET -> controller.resetTimer()
    }

    val snapshot = controller.state.value
    if (snapshot.isActiveSession) {
      if (!snapshot.isLiveNotificationDismissed) {
        promoteToForeground(snapshot)
      }
    } else {
      stopForegroundAndSelf()
    }
    return START_NOT_STICKY
  }

  private fun observeControllerState() {
    val controller = (application as StudyPlannerApplication).pomodoroController
    stateJob?.cancel()
    stateJob =
      serviceScope.launch {
        controller.state.collectLatest { snapshot ->
          if (snapshot.isActiveSession) {
            if (!hasStartedForeground) {
              promoteToForeground(snapshot)
            } else if (!snapshot.isLiveNotificationDismissed) {
              updateNotification(snapshot)
            }
          } else {
            stopForegroundAndSelf()
          }
        }
      }
  }

  private fun promoteToForeground(snapshot: PomodoroTimerSnapshot) {
    val notification = PomodoroNotificationHelper.buildLiveNotification(this, snapshot)
    val fgsType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
      } else {
        0
      }
    runCatching {
      ServiceCompat.startForeground(
        this,
        PomodoroNotificationHelper.LIVE_NOTIFICATION_ID,
        notification,
        fgsType,
      )
      hasStartedForeground = true
    }
  }

  private fun updateNotification(snapshot: PomodoroTimerSnapshot) {
    if (snapshot.isLiveNotificationDismissed) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    val notification = PomodoroNotificationHelper.buildLiveNotification(this, snapshot)
    try {
      NotificationManagerCompat.from(this)
        .notify(PomodoroNotificationHelper.LIVE_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
    }
  }

  private fun stopForegroundAndSelf() {
    hasStartedForeground = false
    PomodoroNotificationHelper.cancelOvertimeAlert(this)
    runCatching {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }
    stopSelf()
  }

  override fun onDestroy() {
    stateJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }
}
