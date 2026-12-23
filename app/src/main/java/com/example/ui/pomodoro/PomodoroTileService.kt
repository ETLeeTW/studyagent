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
import com.example.util.StudyFormatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

internal data class PomodoroTilePresentation(
  val state: Int,
  val label: String,
  val subtitle: String,
)

internal fun resolvePomodoroTilePresentation(
  snapshot: PomodoroTimerSnapshot,
  defaultLabel: String,
  idleSubtitle: String,
): PomodoroTilePresentation {
  val remainingText = StudyFormatters.formatCountdown(snapshot.remainingSeconds)
  return when {
    snapshot.isRunning ->
      PomodoroTilePresentation(
        state = Tile.STATE_ACTIVE,
        label = "${snapshot.mode.label}中",
        subtitle =
          if (snapshot.isOvertime) "已超時 $remainingText · 點擊暫停"
          else "$remainingText · 點擊暫停",
      )
    snapshot.isActiveSession ->
      PomodoroTilePresentation(
        state = Tile.STATE_INACTIVE,
        label = "已暫停${snapshot.mode.label}",
        subtitle = "$remainingText · 點擊繼續",
      )
    else ->
      PomodoroTilePresentation(
        state = Tile.STATE_INACTIVE,
        label = defaultLabel,
        subtitle = idleSubtitle,
      )
  }
}

/**
 * Quick Settings Tile to start/pause the Pomodoro timer directly from the system shade,
 * or open the Pomodoro screen when tapped without an active controller.
 */
class PomodoroTileService : TileService() {
  private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  override fun onStartListening() {
    super.onStartListening()
    refreshTile()
  }

  override fun onClick() {
    super.onClick()
    val controller = (application as? StudyPlannerApplication)?.pomodoroController
    if (controller == null) {
      openPomodoroScreen()
      return
    }
    if (controller.isInitialRestoreComplete()) {
      controller.startOrPause()
      refreshTile()
    } else {
      tileScope.launch {
        controller.awaitInitialRestore()
        controller.startOrPause()
        refreshTile()
      }
    }
  }

  internal fun refreshTile() {
    val tile = qsTile ?: return
    val snapshot =
      (application as? StudyPlannerApplication)?.pomodoroController?.state?.value
        ?: PomodoroTimerSnapshot()
    val presentation =
      resolvePomodoroTilePresentation(
        snapshot = snapshot,
        defaultLabel = getString(R.string.pomodoro_tile_label),
        idleSubtitle = getString(R.string.pomodoro_tile_subtitle_idle),
      )
    tile.label = presentation.label
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      tile.subtitle = presentation.subtitle
    }
    tile.state = presentation.state
    tile.updateTile()
  }

  private fun openPomodoroScreen() {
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

  override fun onDestroy() {
    tileScope.cancel()
    super.onDestroy()
  }
}
