package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.data.model.AppThemeMode
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.AndroidGoogleAuthHelper
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import com.example.ui.StudyPlannerApp
import com.example.ui.theme.StudyPlannerTheme

class MainActivity : ComponentActivity() {
  private var requestedTab by mutableStateOf<String?>(null)
  private var requestedPomodoroTaskId by mutableStateOf<Long?>(null)
  private var requestedOpenAddTask by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    AndroidGoogleAuthHelper.activityProvider = { this }
    enableEdgeToEdge()
    consumeIntentExtras(intent)
    val app = application as StudyPlannerApplication
    val preferencesRepository = app.preferencesRepository
    setContent {
      val prefs by
        preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
          initialValue = SyncPreferencesState()
        )

      LaunchedEffect(prefs.screenOrientationMode) {
        val targetOrientation =
          when (prefs.screenOrientationMode) {
            ScreenOrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ScreenOrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
          }
        if (requestedOrientation != targetOrientation) {
          requestedOrientation = targetOrientation
        }
      }

      val systemDark = isSystemInDarkTheme()
      val isDarkTheme =
        when (prefs.themeMode) {
          AppThemeMode.SYSTEM -> systemDark
          AppThemeMode.LIGHT -> false
          AppThemeMode.DARK -> true
        }
      LaunchedEffect(isDarkTheme) {
        val barStyle =
          if (isDarkTheme) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
          } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
          }
        enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
      }

      StudyPlannerTheme(
        themeMode = prefs.themeMode,
        themePalette = prefs.themePalette,
        dynamicColor = prefs.dynamicColorEnabled,
      ) {
        StudyPlannerApp(
          requestedTab = requestedTab,
          requestedPomodoroTaskId = requestedPomodoroTaskId,
          requestedOpenAddTask = requestedOpenAddTask,
          onRequestedTabConsumed = {
            requestedTab = null
            requestedPomodoroTaskId = null
            requestedOpenAddTask = false
          },
        )
      }
    }
  }

  override fun onStart() {
    super.onStart()
    AndroidGoogleAuthHelper.activityProvider = { this }
    val app = application as StudyPlannerApplication
    if (app.isFirebaseAvailable) {
      app.cloudSyncEngine.notifyAppForegroundChanged(true)
    }
  }

  override fun onStop() {
    val app = application as StudyPlannerApplication
    if (app.isFirebaseAvailable) {
      app.cloudSyncEngine.notifyAppForegroundChanged(false)
    }
    super.onStop()
  }

  override fun onDestroy() {
    if (AndroidGoogleAuthHelper.activityProvider?.invoke() === this) {
      AndroidGoogleAuthHelper.activityProvider = null
    }
    super.onDestroy()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    consumeIntentExtras(intent)
  }

  private fun consumeIntentExtras(intent: Intent?) {
    intent?.getStringExtra(EXTRA_INITIAL_TAB)?.let { tab ->
      requestedTab = tab
    }
    val taskId = intent?.getLongExtra(EXTRA_POMODORO_TASK_ID, -1L) ?: -1L
    if (taskId > 0L) {
      requestedPomodoroTaskId = taskId
    }
    val openAddTask =
      intent?.getBooleanExtra(EXTRA_OPEN_ADD_TASK, false) == true ||
        intent?.getStringExtra(EXTRA_OPEN_ADD_TASK)?.equals("true", ignoreCase = true) == true
    if (openAddTask) {
      requestedOpenAddTask = true
      if (requestedTab == null) {
        requestedTab = "schedule"
      }
    }
  }

  companion object {
    const val EXTRA_INITIAL_TAB = "extra_initial_tab"
    const val EXTRA_POMODORO_TASK_ID = "extra_pomodoro_task_id"
    const val EXTRA_OPEN_ADD_TASK = "extra_open_add_task"
  }
}
