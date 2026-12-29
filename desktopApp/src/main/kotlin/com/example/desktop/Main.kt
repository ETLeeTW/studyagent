package com.example.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.example.data.model.SyncPreferencesState
import com.example.platform.LocalPlatformCapabilities
import com.example.platform.LocalStudyAppDependencies
import com.example.platform.PlatformCapabilities
import com.example.platform.StudyAppDependencyRegistry
import com.example.ui.StudyPlannerApp
import com.example.ui.pomodoro.PomodoroTimerSnapshot
import com.example.ui.theme.StudyPlannerTheme
import com.example.util.StudyFormatters
import java.awt.Dimension
import java.awt.SystemTray
import javax.imageio.ImageIO

private fun loadAppIconPainter(): Painter {
  val stream =
    Thread.currentThread().contextClassLoader?.getResourceAsStream("icon.png")
      ?: DesktopAppContainer::class.java.classLoader?.getResourceAsStream("icon.png")
  if (stream != null) {
    val bitmap =
      runCatching {
        stream.use { ImageIO.read(it)?.toComposeImageBitmap() }
      }.getOrNull()
    if (bitmap != null) {
      return BitmapPainter(bitmap)
    }
  }
  return object : Painter() {
    override val intrinsicSize: Size = Size(128f, 128f)

    override fun DrawScope.onDraw() {
      drawRect(color = Color(0xFF3F5AA9))
      drawCircle(color = Color.White, radius = size.minDimension * 0.28f, center = Offset(size.width / 2f, size.height / 2f))
    }
  }
}

private fun formatDesktopTooltip(snapshot: PomodoroTimerSnapshot): String {
  val timeText = StudyFormatters.formatTimerRemaining(snapshot.remainingSeconds)
  return when {
    snapshot.isOvertime && snapshot.isRunning -> "學程規劃 · ${snapshot.mode.label}超時 $timeText"
    snapshot.isRunning -> "學程規劃 · ${snapshot.mode.label}中 $timeText"
    snapshot.isActiveSession -> "學程規劃 · 已暫停 $timeText"
    else -> "學程規劃 StudyPlanner"
  }
}

fun main() {
  val container = DesktopAppContainer()
  StudyAppDependencyRegistry.provider = { container.dependencies }

  application {
    val prefs by
      container.preferencesRepository.preferencesFlow.collectAsState(
        initial = SyncPreferencesState()
      )
    val timerSnapshot by container.pomodoroController.state.collectAsState()
    val trayState = rememberTrayState()
    val iconPainter = remember { loadAppIconPainter() }
    val traySupported = remember { runCatching { SystemTray.isSupported() }.getOrDefault(false) }

    var isWindowVisible by remember { mutableStateOf(true) }
    var hasNotifiedHidden by remember { mutableStateOf(false) }
    var requestedTab by remember { mutableStateOf<String?>(null) }
    var requestedOpenAddTask by remember { mutableStateOf(false) }

    val windowState = rememberWindowState(width = 1200.dp, height = 800.dp)
    val statusTitle = remember(timerSnapshot) { formatDesktopTooltip(timerSnapshot) }

    LaunchedEffect(isWindowVisible) {
      container.cloudSyncEngine?.notifyAppForegroundChanged(isWindowVisible)
    }

    LaunchedEffect(Unit) {
      container.notifications.collect { event ->
        if (traySupported) {
          trayState.sendNotification(
            Notification(
              title = event.title,
              message = event.message,
              type = Notification.Type.Info,
            )
          )
        }
      }
    }

    val shutdownApp: () -> Unit = {
      container.dispose()
      exitApplication()
    }

    if (traySupported) {
      Tray(
        state = trayState,
        icon = iconPainter,
        tooltip = statusTitle,
        onAction = { isWindowVisible = true },
        menu = {
          Item(
            text = if (isWindowVisible) "聚焦視窗" else "顯示視窗",
            onClick = { isWindowVisible = true },
          )
          Separator()
          Item(
            text = if (timerSnapshot.isRunning) "暫停番茄鐘" else "開始番茄鐘",
            onClick = { container.pomodoroController.startOrPause() },
          )
          Item(
            text = "重設計時器",
            enabled = timerSnapshot.isActiveSession,
            onClick = { container.pomodoroController.resetTimer() },
          )
          Item(
            text = "快速新增任務",
            onClick = {
              isWindowVisible = true
              requestedOpenAddTask = true
            },
          )
          Separator()
          Item(
            text = "結束程式",
            onClick = shutdownApp,
          )
        },
      )
    }

    Window(
      onCloseRequest = {
        if (traySupported && prefs.desktopCloseToTray) {
          isWindowVisible = false
          if (!hasNotifiedHidden) {
            hasNotifiedHidden = true
            container.emitNotification(
              title = "學程規劃仍在系統匣執行",
              message = "點擊工作列系統匣圖示可重新開啟視窗，番茄鐘倒數會持續進行。",
            )
          }
        } else {
          shutdownApp()
        }
      },
      visible = isWindowVisible,
      state = windowState,
      title = statusTitle,
      icon = iconPainter,
      alwaysOnTop = prefs.desktopAlwaysOnTop,
    ) {
      LaunchedEffect(window) {
        window.minimumSize = Dimension(480, 640)
      }

      CompositionLocalProvider(
        LocalPlatformCapabilities provides PlatformCapabilities.Desktop,
        LocalStudyAppDependencies provides container.dependencies,
      ) {
        StudyPlannerTheme(
          themeMode = prefs.themeMode,
          themePalette = prefs.themePalette,
          dynamicColor = false,
        ) {
          StudyPlannerApp(
            requestedTab = requestedTab,
            requestedOpenAddTask = requestedOpenAddTask,
            onRequestedTabConsumed = {
              requestedTab = null
              requestedOpenAddTask = false
            },
          )
        }
      }
    }
  }
}
