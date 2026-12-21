package com.example.ui.pomodoro

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.StudyPlannerApplication
import com.example.ui.ROUTE_POMODORO

/**
 * Quick Settings Tile to jump directly into the Pomodoro timer tab from system shade.
 */
class PomodoroTileService : TileService() {
  override fun onStartListening() {
    super.onStartListening()
    val tile = qsTile ?: return
    val isRunning =
      (application as? StudyPlannerApplication)?.pomodoroController?.state?.value?.isRunning == true
    tile.label = getString(R.string.pomodoro_tile_label)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      tile.subtitle =
        getString(
          if (isRunning) R.string.pomodoro_tile_subtitle_running
          else R.string.pomodoro_tile_subtitle_idle
        )
    }
    tile.state = if (isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.updateTile()
  }

  override fun onClick() {
    super.onClick()
    val launchIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_INITIAL_TAB, ROUTE_POMODORO)
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val pendingIntent =
        PendingIntent.getActivity(
          this,
          1002,
          launchIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      startActivityAndCollapse(pendingIntent)
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(launchIntent)
    }
  }
}
