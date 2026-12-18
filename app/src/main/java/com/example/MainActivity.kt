package com.example

import android.content.Intent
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
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import com.example.ui.StudyPlannerApp
import com.example.ui.theme.StudyPlannerTheme

class MainActivity : ComponentActivity() {
  private var requestedTab by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    requestedTab = intent?.getStringExtra(EXTRA_INITIAL_TAB)
    val preferencesRepository = (application as StudyPlannerApplication).preferencesRepository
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

      StudyPlannerTheme(
        themeMode = prefs.themeMode,
        themePalette = prefs.themePalette,
        dynamicColor = prefs.dynamicColorEnabled,
      ) {
        StudyPlannerApp(
          requestedTab = requestedTab,
          onRequestedTabConsumed = { requestedTab = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    intent.getStringExtra(EXTRA_INITIAL_TAB)?.let { tab ->
      requestedTab = tab
    }
  }

  companion object {
    const val EXTRA_INITIAL_TAB = "extra_initial_tab"
  }
}
