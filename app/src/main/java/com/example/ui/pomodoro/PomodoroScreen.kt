package com.example.ui.pomodoro

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PomodoroSessionEntity
import com.example.data.model.PomodoroMode
import androidx.compose.ui.draw.clip
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.MonoTimerTextStyle
import com.example.util.StudyFormatters

private val FOCUS_DURATION_OPTIONS = listOf(15, 25, 45, 50)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PomodoroScreen(
  viewModel: PomodoroViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var showTaskPickerSheet by remember { mutableStateOf(false) }
  var editingSession by remember { mutableStateOf<PomodoroSessionEntity?>(null) }
  var isFullscreen by remember { mutableStateOf(false) }
  var askedNotificationPermission by remember { mutableStateOf(false) }
  var canPostPromoted by remember(context) {
    mutableStateOf(PomodoroNotificationHelper.canPostPromotedNotifications(context))
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        canPostPromoted = PomodoroNotificationHelper.canPostPromotedNotifications(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      canPostPromoted = PomodoroNotificationHelper.canPostPromotedNotifications(context)
      // Live notification updates automatically on the next tick when permission is granted.
    }

  val handleStartOrPause = {
    if (!uiState.isRunning &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !PomodoroNotificationHelper.hasNotificationPermission(context) &&
        !askedNotificationPermission
    ) {
      askedNotificationPermission = true
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    viewModel.startOrPause()
  }

  val animatedProgressState =
    animateFloatAsState(
      targetValue = uiState.progress,
      animationSpec = tween(durationMillis = 300),
      label = "pomodoro_ring_progress",
    )

  val ringColor =
    if (uiState.isOvertime) {
      MaterialTheme.colorScheme.error
    } else {
      when (uiState.mode) {
        PomodoroMode.FOCUS -> MaterialTheme.colorScheme.secondary
        PomodoroMode.SHORT_BREAK -> MaterialTheme.colorScheme.tertiary
        PomodoroMode.LONG_BREAK -> MaterialTheme.colorScheme.primary
      }
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "番茄鐘專注計時",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        },
        actions = {
          FilledTonalButton(
            onClick = { isFullscreen = true },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.padding(end = 8.dp).testTag("pomodoro_fullscreen_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Fullscreen,
              contentDescription = "切換全螢幕計時器",
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("全螢幕")
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      val isWide = maxWidth >= 600.dp

      if (isWide) {
        Row(
          modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            PomodoroOvertimeWarningBanner(uiState = uiState)

            PomodoroCompletedBanner(
              message = uiState.lastCompletedMessage,
              onDismiss = viewModel::dismissCompletedMessage,
            )

            Column(
              modifier = Modifier.fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ExpressiveConnectedSegmentedRow(
                items = PomodoroMode.entries,
                selectedItem = uiState.mode,
                onSelect = viewModel::selectMode,
                labelOf = { it.label },
                enabled = !uiState.hasRecordedProgress,
                tagOf = { _, modeItem -> "pomodoro_mode_${modeItem.name.lowercase()}" },
              )
              if (uiState.hasRecordedProgress) {
                Text(
                  text = "計時進行中已鎖定模式切換，請先「停止並紀錄」或「重設」",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("pomodoro_mode_locked_hint"),
                )
              }
            }

            if (uiState.mode == PomodoroMode.FOCUS) {
              PomodoroDurationRow(
                selectedMinutes = uiState.focusDurationMinutes,
                isLocked = uiState.hasRecordedProgress,
                onSelectDuration = viewModel::selectFocusDuration,
              )
            }

            PomodoroTimerRing(
              uiState = uiState,
              animatedProgressState = animatedProgressState,
              ringColor = ringColor,
              ringSize = 216.dp,
            )

            PomodoroControlButtons(
              uiState = uiState,
              ringColor = ringColor,
              onReset = viewModel::resetTimer,
              onStartOrPause = handleStartOrPause,
              onFinishNow = viewModel::finishCurrentSessionNow,
            )

            if (uiState.hasRecordedProgress) {
              PomodoroLiveNotificationPill(
                isOvertime = uiState.isOvertime,
                isDismissed = uiState.isLiveNotificationDismissed,
                canPostPromoted = canPostPromoted,
                onOpenPromotionSettings = { PomodoroNotificationHelper.openPromotionSettings(context) },
                onReshow = viewModel::reshowLiveNotification,
              )
            }
          }

          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            item(key = "pomodoro_bound_task") {
              PomodoroBoundTaskCard(
                uiState = uiState,
                onOpenPicker = { showTaskPickerSheet = true },
                onCompleteBoundTask = viewModel::completeBoundTask,
              )
            }
            item(key = "pomodoro_summary") {
              PomodoroSummaryCard(uiState = uiState)
            }
            if (uiState.todaySessions.isNotEmpty()) {
              item(key = "pomodoro_sessions_header") {
                Text(
                  text = "今日專注紀錄",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              items(uiState.todaySessions, key = { it.id }) { session ->
                PomodoroSessionRow(
                  session = session,
                  onEditTask = { editingSession = session },
                  modifier = Modifier.animateItem(),
                )
              }
            }
            if (uiState.todayBreakSessions.isNotEmpty()) {
              item(key = "pomodoro_break_sessions_header") {
                Text(
                  text = "今日休息紀錄",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.tertiary,
                )
              }
              items(uiState.todayBreakSessions, key = { it.id }) { session ->
                PomodoroSessionRow(
                  session = session,
                  onEditTask = null,
                  modifier = Modifier.animateItem(),
                )
              }
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("pomodoro_lazy_column"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          item(key = "pomodoro_overtime_banner") {
            PomodoroOvertimeWarningBanner(uiState = uiState)
          }

          item(key = "pomodoro_banner") {
            PomodoroCompletedBanner(
              message = uiState.lastCompletedMessage,
              onDismiss = viewModel::dismissCompletedMessage,
            )
          }

          item(key = "pomodoro_mode_selector") {
            Column(
              modifier = Modifier.fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ExpressiveConnectedSegmentedRow(
                items = PomodoroMode.entries,
                selectedItem = uiState.mode,
                onSelect = viewModel::selectMode,
                labelOf = { it.label },
                enabled = !uiState.hasRecordedProgress,
                tagOf = { _, modeItem -> "pomodoro_mode_${modeItem.name.lowercase()}" },
              )
              if (uiState.hasRecordedProgress) {
                Text(
                  text = "計時進行中已鎖定模式切換，請先「停止並紀錄」或「重設」",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("pomodoro_mode_locked_hint"),
                )
              }
            }
          }

          if (uiState.mode == PomodoroMode.FOCUS) {
            item(key = "pomodoro_duration_row") {
              PomodoroDurationRow(
                selectedMinutes = uiState.focusDurationMinutes,
                isLocked = uiState.hasRecordedProgress,
                onSelectDuration = viewModel::selectFocusDuration,
              )
            }
          }

          item(key = "pomodoro_ring") {
            PomodoroTimerRing(
              uiState = uiState,
              animatedProgressState = animatedProgressState,
              ringColor = ringColor,
              ringSize = 252.dp,
            )
          }

          item(key = "pomodoro_controls") {
            PomodoroControlButtons(
              uiState = uiState,
              ringColor = ringColor,
              onReset = viewModel::resetTimer,
              onStartOrPause = handleStartOrPause,
              onFinishNow = viewModel::finishCurrentSessionNow,
            )
          }

          if (uiState.hasRecordedProgress) {
            item(key = "pomodoro_live_badge") {
              PomodoroLiveNotificationPill(
                isOvertime = uiState.isOvertime,
                isDismissed = uiState.isLiveNotificationDismissed,
                canPostPromoted = canPostPromoted,
                onOpenPromotionSettings = { PomodoroNotificationHelper.openPromotionSettings(context) },
                onReshow = viewModel::reshowLiveNotification,
              )
            }
          }

          item(key = "pomodoro_bound_task") {
            PomodoroBoundTaskCard(
              uiState = uiState,
              onOpenPicker = { showTaskPickerSheet = true },
              onCompleteBoundTask = viewModel::completeBoundTask,
            )
          }

          item(key = "pomodoro_summary") {
            PomodoroSummaryCard(uiState = uiState)
          }

          if (uiState.todaySessions.isNotEmpty()) {
            item(key = "pomodoro_sessions_header") {
              Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                  text = "今日專注紀錄",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
            items(uiState.todaySessions, key = { it.id }) { session ->
              PomodoroSessionRow(
                session = session,
                onEditTask = { editingSession = session },
                modifier = Modifier.animateItem(),
              )
            }
          }

          if (uiState.todayBreakSessions.isNotEmpty()) {
            item(key = "pomodoro_break_sessions_header") {
              Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                  text = "今日休息紀錄",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.tertiary,
                )
              }
            }
            items(uiState.todayBreakSessions, key = { it.id }) { session ->
              PomodoroSessionRow(
                session = session,
                onEditTask = null,
                modifier = Modifier.animateItem(),
              )
            }
          }
        }
      }
    }
  }

  if (isFullscreen) {
    PomodoroFullScreenOverlay(
      uiState = uiState,
      animatedProgressState = animatedProgressState,
      ringColor = ringColor,
      onReset = viewModel::resetTimer,
      onStartOrPause = handleStartOrPause,
      onFinishNow = viewModel::finishCurrentSessionNow,
      onExitFullscreen = { isFullscreen = false },
    )
  }

  val targetSession = editingSession
  if (targetSession != null) {
    ReassignSessionTaskSheet(
      sessionSummary =
        "實際 ${StudyFormatters.formatDurationSeconds(targetSession.effectiveActualSeconds())} · ${StudyFormatters.formatTimeOnly(targetSession.completedAtMillis)}",
      currentTaskId = targetSession.taskId,
      tasks = uiState.allTasks,
      onSelectTask = { selectedTask ->
        viewModel.reassignSessionTask(targetSession.id, selectedTask)
        editingSession = null
      },
      onDismiss = { editingSession = null },
    )
  }

  if (showTaskPickerSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { showTaskPickerSheet = false },
      sheetState = sheetState,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "選擇要綁定的未完成任務",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .clickable {
                viewModel.bindTask(null)
                showTaskPickerSheet = false
              },
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
          Text(
            text = "自由專注（不綁定特定任務）",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(14.dp),
          )
        }

        if (uiState.unfinishedTasks.isEmpty()) {
          Text(
            text = "目前沒有未完成的學習任務，您可以先於「時程」分頁新增任務。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(280.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(uiState.unfinishedTasks, key = { it.id }) { task ->
              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      viewModel.bindTask(task)
                      showTaskPickerSheet = false
                    },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Text(
                    text = "[${task.category.label}] ${task.title}",
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text = "截止：${StudyFormatters.formatDateTime(task.dueTimeMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@Composable
private fun PomodoroFullScreenOverlay(
  uiState: PomodoroUiState,
  animatedProgressState: State<Float>,
  ringColor: Color,
  onReset: () -> Unit,
  onStartOrPause: () -> Unit,
  onFinishNow: () -> Unit,
  onExitFullscreen: () -> Unit,
) {
  val view = LocalView.current
  DisposableEffect(view) {
    val previousKeepScreenOn = view.keepScreenOn
    view.keepScreenOn = true
    onDispose {
      view.keepScreenOn = previousKeepScreenOn
    }
  }

  val overlayBackgroundColor =
    if (uiState.isOvertime) {
      MaterialTheme.colorScheme.errorContainer
        .copy(alpha = 0.24f)
        .compositeOver(MaterialTheme.colorScheme.background)
    } else {
      MaterialTheme.colorScheme.background
    }

  Dialog(
    onDismissRequest = onExitFullscreen,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    BackHandler(onBack = onExitFullscreen)
    Surface(
      modifier = Modifier.fillMaxSize().testTag("pomodoro_fullscreen_container"),
      color = overlayBackgroundColor,
    ) {
      BoxWithConstraints(
        modifier =
          Modifier.fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
      ) {
        val reservedForChrome = if (uiState.isOvertime) 260.dp else 170.dp
        val maxRingByHeight = (maxHeight - reservedForChrome).coerceAtLeast(180.dp)
        val maxRingByWidth = (maxWidth - 24.dp).coerceAtLeast(180.dp)
        val ringSize = minOf(maxRingByHeight, maxRingByWidth, 300.dp)

        Column(
          modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = MaterialTheme.shapes.large,
              color =
                if (uiState.isOvertime) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.weight(1f, fill = false),
            ) {
              Text(
                text =
                  uiState.boundTask?.title?.let { "${uiState.mode.label} · $it" }
                    ?: "${uiState.mode.label} · 自由專注",
                style = MaterialTheme.typography.labelLarge,
                color =
                  if (uiState.isOvertime) MaterialTheme.colorScheme.onErrorContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              )
            }

            Spacer(modifier = Modifier.width(12.dp))

            FilledTonalButton(
              onClick = onExitFullscreen,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
              modifier = Modifier.testTag("exit_fullscreen_button"),
            ) {
              Icon(
                imageVector = Icons.Default.FullscreenExit,
                contentDescription = "退出全螢幕",
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("退出全螢幕", maxLines = 1, softWrap = false)
            }
          }

          Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              PomodoroOvertimeWarningBanner(uiState = uiState)

              PomodoroTimerRing(
                uiState = uiState,
                animatedProgressState = animatedProgressState,
                ringColor = ringColor,
                ringSize = ringSize,
                useFullscreenTimerTestTag = true,
              )
            }
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            PomodoroControlButtons(
              uiState = uiState,
              ringColor = ringColor,
              onReset = onReset,
              onStartOrPause = onStartOrPause,
              onFinishNow = onFinishNow,
            )
            Text(
              text = "全螢幕模式已保持螢幕常亮 · 設定 ${uiState.totalSeconds / 60} 分鐘",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              modifier = Modifier.testTag("fullscreen_keep_screen_on_hint"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PomodoroOvertimeWarningBanner(uiState: PomodoroUiState) {
  AnimatedVisibility(visible = uiState.isOvertime) {
    Card(
      modifier = Modifier.fillMaxWidth().testTag("pomodoro_overtime_banner"),
      shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Warning,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${uiState.mode.label}已超時 ${StudyFormatters.formatTimerRemaining(uiState.remainingSeconds)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text = "計時器將持續正向累計直到手動停止，並記錄時間偏差。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }
    }
  }
}

@Composable
private fun PomodoroLiveNotificationPill(
  isOvertime: Boolean,
  isDismissed: Boolean,
  canPostPromoted: Boolean,
  onOpenPromotionSettings: () -> Unit,
  onReshow: () -> Unit,
) {
  val needsPromotionSetting =
    PomodoroNotificationHelper.isLiveUpdateApiSupported() && !canPostPromoted
  val onClickAction: (() -> Unit)? =
    when {
      isDismissed -> onReshow
      needsPromotionSetting -> onOpenPromotionSettings
      else -> null
    }
  val containerColor =
    when {
      isOvertime -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
      needsPromotionSetting -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
      isDismissed -> MaterialTheme.colorScheme.surfaceVariant
      else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
    }
  val contentColor =
    when {
      isOvertime -> MaterialTheme.colorScheme.onErrorContainer
      needsPromotionSetting -> MaterialTheme.colorScheme.onTertiaryContainer
      isDismissed -> MaterialTheme.colorScheme.onSurfaceVariant
      else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
  val message =
    when {
      isDismissed -> "已略過即時動態通知 · 點擊重新顯示"
      needsPromotionSetting -> "點擊開啟「即時動態 (Live Update)」顯示權限"
      isOvertime -> "即時動態已同步超時狀態（可在狀態列或通知欄停止）"
      PomodoroNotificationHelper.isLiveUpdateApiSupported() -> "Live Update 即時動態同步中"
      else -> "即時通知欄倒數同步中"
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = containerColor,
    modifier =
      Modifier.let { base ->
          if (onClickAction != null) {
            base
              .heightIn(min = 48.dp)
              .clip(MaterialTheme.shapes.large)
              .clickable(onClick = onClickAction)
          } else {
            base.clip(MaterialTheme.shapes.large)
          }
        }
        .testTag("pomodoro_live_notification_pill"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Default.NotificationsActive,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = message,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
      )
    }
  }
}

@Composable
private fun PomodoroCompletedBanner(message: String?, onDismiss: () -> Unit) {
  AnimatedVisibility(visible = message != null) {
    Card(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = message.orEmpty(),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "關閉完成提示",
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
          )
        }
      }
    }
  }
}

@Composable
private fun PomodoroDurationRow(
  selectedMinutes: Int,
  isLocked: Boolean,
  onSelectDuration: (Int) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    FOCUS_DURATION_OPTIONS.forEach { mins ->
      FilterChip(
        selected = selectedMinutes == mins,
        onClick = { onSelectDuration(mins) },
        label = { Text("${mins} 分鐘") },
        enabled = !isLocked,
        modifier = Modifier.testTag("focus_duration_$mins"),
      )
    }
  }
}

@Composable
private fun PomodoroTimerRing(
  uiState: PomodoroUiState,
  animatedProgressState: State<Float>,
  ringColor: Color,
  ringSize: Dp,
  useFullscreenTimerTestTag: Boolean = false,
) {
  val trackColor =
    if (uiState.isOvertime) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.surfaceVariant
    }
  Box(
    modifier = Modifier.size(ringSize).padding(8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val strokePx = 16.dp.toPx()
      if (size.width > strokePx && size.height > strokePx) {
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        val topLeft = Offset(inset, inset)

        drawArc(
          color = trackColor,
          startAngle = 0f,
          sweepAngle = 360f,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )

        drawArc(
          color = ringColor,
          startAngle = -90f,
          sweepAngle = (360f * animatedProgressState.value).coerceIn(0f, 360f),
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = if (uiState.isOvertime) "${uiState.mode.label} · 超時警示" else uiState.mode.label,
        style = MaterialTheme.typography.labelLarge,
        color = ringColor,
        fontWeight = if (uiState.isOvertime) FontWeight.Bold else FontWeight.Medium,
      )
      Text(
        text = StudyFormatters.formatTimerRemaining(uiState.remainingSeconds),
        style = MonoTimerTextStyle,
        color =
          if (uiState.isOvertime) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onBackground,
        modifier =
          Modifier.testTag(
            if (useFullscreenTimerTestTag) "fullscreen_pomodoro_timer_text"
            else "pomodoro_timer_text"
          ),
      )
      Text(
        text =
          when {
            uiState.isOvertime ->
              "已超時 · 實際 ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            uiState.isRunning ->
              "進行中 · 已計時 ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            uiState.elapsedSeconds > 0 ->
              "已暫停 · 已計時 ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            else -> "點擊下方開始"
          },
        style = MaterialTheme.typography.bodySmall,
        color =
          if (uiState.isOvertime) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun PomodoroControlButtons(
  uiState: PomodoroUiState,
  ringColor: Color,
  onReset: () -> Unit,
  onStartOrPause: () -> Unit,
  onFinishNow: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedButton(
      onClick = onReset,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
      modifier = Modifier.testTag("pomodoro_reset_button"),
    ) {
      Icon(
        imageVector = Icons.Default.Refresh,
        contentDescription = "重設計時器",
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text("重設", maxLines = 1, softWrap = false)
    }

    val startCorner by
      animateDpAsState(
        targetValue = if (uiState.isRunning) 16.dp else 32.dp,
        animationSpec = ExpressiveMotion.spatialSpring(),
        label = "play_morph_corner",
      )
    Button(
      onClick = onStartOrPause,
      shape = RoundedCornerShape(startCorner.coerceAtLeast(0.dp)),
      colors = ButtonDefaults.buttonColors(containerColor = ringColor),
      contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
      modifier = Modifier.testTag("pomodoro_start_pause_button"),
    ) {
      Icon(
        imageVector = if (uiState.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = if (uiState.isRunning) "暫停" else if (uiState.elapsedSeconds > 0) "繼續" else "開始",
        maxLines = 1,
        softWrap = false,
      )
    }

    FilledTonalButton(
      onClick = onFinishNow,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
      colors =
        if (uiState.isOvertime) {
          ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          )
        } else {
          ButtonDefaults.filledTonalButtonColors()
        },
      modifier = Modifier.testTag("pomodoro_complete_now_button"),
    ) {
      Icon(
        imageVector = if (uiState.hasRecordedProgress) Icons.Default.Stop else Icons.Default.SkipNext,
        contentDescription = "停止並紀錄",
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = if (uiState.hasRecordedProgress) "停止並紀錄" else "完成",
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun PomodoroBoundTaskCard(
  uiState: PomodoroUiState,
  onOpenPicker: () -> Unit,
  onCompleteBoundTask: () -> Unit,
) {
  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onOpenPicker)
        .testTag("bind_task_card"),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Link,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "綁定未完成任務",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = uiState.boundTask?.title ?: "自由專注（點擊選擇待辦任務）",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        uiState.boundTask?.let { task ->
          Text(
            text = "${task.category.label} · 截止 ${StudyFormatters.formatDateTime(task.dueTimeMillis)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      if (uiState.boundTask != null) {
        TextButton(
          onClick = onCompleteBoundTask,
          modifier = Modifier.testTag("complete_bound_task_button"),
        ) {
          Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("結案")
        }
      }
    }
  }
}

@Composable
private fun PomodoroSummaryCard(uiState: PomodoroUiState) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = "${uiState.todayFocusCount} 次",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.testTag("today_focus_count_text"),
          )
          Text(
            text = "今日專注次數",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = StudyFormatters.formatDurationSeconds(uiState.todayActualFocusSeconds),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.testTag("today_focus_minutes_text"),
          )
          Text(
            text = "今日實際專注",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }
      val focusDev = uiState.todayFocusDeviation
      if (focusDev.sessionCount > 0) {
        Surface(
          modifier = Modifier.align(Alignment.CenterHorizontally).testTag("today_focus_deviation_summary"),
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        ) {
          Text(
            text =
              "專注偏差：超時 ${focusDev.overtimeCount} 次 (+${StudyFormatters.formatDurationSeconds(focusDev.totalOvertimeSeconds)}) · 提前 ${focusDev.earlyCount} 次 (-${StudyFormatters.formatDurationSeconds(focusDev.totalEarlySeconds)})",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
      val breakDev = uiState.todayBreakDeviation
      if (breakDev.sessionCount > 0) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("today_break_deviation_summary"),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text =
                "今日休息 ${breakDev.sessionCount} 次 · 實際 ${StudyFormatters.formatDurationSeconds(breakDev.totalActualSeconds)}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
              text =
                "休息偏差：超時 ${breakDev.overtimeCount} 次 (+${StudyFormatters.formatDurationSeconds(breakDev.totalOvertimeSeconds)}) · 提前 ${breakDev.earlyCount} 次 (-${StudyFormatters.formatDurationSeconds(breakDev.totalEarlySeconds)})",
              style = MonoBadgeTextStyle,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PomodoroSessionRow(
  session: PomodoroSessionEntity,
  onEditTask: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val actualSec = session.effectiveActualSeconds()
  val deviationSec = session.deviationSeconds
  val isFocus = session.mode == PomodoroMode.FOCUS
  Surface(
    modifier =
      modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.small)
        .let { base -> if (onEditTask != null) base.clickable(onClick = onEditTask) else base }
        .testTag("pomodoro_session_row_${session.id}"),
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surface,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(
            start = 14.dp,
            end = if (onEditTask != null) 6.dp else 14.dp,
            top = 8.dp,
            bottom = 8.dp,
          ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Default.Timer,
          contentDescription = null,
          tint =
            if (isFocus) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.size(18.dp),
        )
        Column {
          Text(
            text =
              if (isFocus) session.taskTitleSnapshot ?: "自由專注時段"
              else "${session.mode.label}時段",
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "實際 ${StudyFormatters.formatDurationSeconds(actualSec)} · ${StudyFormatters.formatTimeOnly(session.completedAtMillis)}",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color =
            when {
              deviationSec > 0 -> MaterialTheme.colorScheme.errorContainer
              deviationSec < 0 -> MaterialTheme.colorScheme.tertiaryContainer
              else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
          Text(
            text = StudyFormatters.formatDeviationSeconds(deviationSec),
            style = MonoBadgeTextStyle,
            color =
              when {
                deviationSec > 0 -> MaterialTheme.colorScheme.onErrorContainer
                deviationSec < 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        if (onEditTask != null) {
          IconButton(
            onClick = onEditTask,
            modifier = Modifier.testTag("edit_session_task_${session.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "變更所屬項目",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}
