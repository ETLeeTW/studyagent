package com.example.ui.pomodoro

import android.Manifest
import androidx.compose.material3.VerticalDivider
import android.os.Build
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskPriority
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.GraphicEq
import com.example.ui.components.ExpressiveLoadMoreFooter
import com.example.ui.components.ExpressiveSegmentedSurface
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.ui.theme.EditorialNumericStyle
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.MonoTimerTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val FOCUS_DURATION_OPTIONS = listOf(15, 25, 45, 50)
private val SHORT_BREAK_DURATION_OPTIONS = listOf(3, 5, 10, 15)
private val LONG_BREAK_DURATION_OPTIONS = listOf(10, 15, 20, 30)
private const val POMODORO_SESSION_PAGE_SIZE = 5

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PomodoroScreen(
  viewModel: PomodoroViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var showTaskPickerSheet by remember { mutableStateOf(false) }
  var showDurationSettingsDialog by remember { mutableStateOf(false) }
  var editingSession by remember { mutableStateOf<PomodoroSessionEntity?>(null) }
  var isFullscreen by remember { mutableStateOf(false) }
  var focusSessionLimit by remember { mutableIntStateOf(POMODORO_SESSION_PAGE_SIZE) }
  var breakSessionLimit by remember { mutableIntStateOf(POMODORO_SESSION_PAGE_SIZE) }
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

  val isDarkTheme = LocalIsDarkTheme.current
  val modeAccentColor = pomodoroModeAccentColor(uiState.mode, isDarkTheme)
  val modeOnAccentColor = pomodoroModeOnAccentColor(uiState.mode, isDarkTheme)
  val modeContainerColor = pomodoroModeContainerColor(uiState.mode, isDarkTheme)
  val modeOnContainerColor = pomodoroModeOnContainerColor(uiState.mode, isDarkTheme)

  val ringColor =
    when (uiState.liveState) {
      PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.error
      PomodoroLiveState.ENDING_SOON -> StudySemanticColors.priorityColor(TaskPriority.MEDIUM, isDarkTheme)
      else -> modeAccentColor
    }

  val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "番茄鐘",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
          )
        },
        scrollBehavior = scrollBehavior,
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
                checkedContainerColor = modeAccentColor,
                checkedContentColor = modeOnAccentColor,
                minHeight = 56.dp,
              )
              if (uiState.hasRecordedProgress) {
                Text(
                  text = "進行中已鎖定模式",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("pomodoro_mode_locked_hint"),
                )
              }
            }

            PomodoroDurationRow(
              mode = uiState.mode,
              focusMinutes = uiState.focusDurationMinutes,
              shortBreakMinutes = uiState.shortBreakMinutes,
              longBreakMinutes = uiState.longBreakMinutes,
              isLocked = uiState.hasRecordedProgress,
              accentContainerColor = modeContainerColor,
              accentContentColor = modeOnContainerColor,
              accentBorderColor = modeAccentColor,
              onSelectDuration = { mins ->
                when (uiState.mode) {
                  PomodoroMode.FOCUS -> viewModel.selectFocusDuration(mins)
                  PomodoroMode.SHORT_BREAK ->
                    viewModel.updateDurations(
                      focusMinutes = uiState.focusDurationMinutes,
                      shortBreakMinutes = mins,
                      longBreakMinutes = uiState.longBreakMinutes,
                    )
                  PomodoroMode.LONG_BREAK ->
                    viewModel.updateDurations(
                      focusMinutes = uiState.focusDurationMinutes,
                      shortBreakMinutes = uiState.shortBreakMinutes,
                      longBreakMinutes = mins,
                    )
                }
              },
            )

            PomodoroTimerRing(
              uiState = uiState,
              animatedProgressState = animatedProgressState,
              ringColor = ringColor,
              ringSize = 288.dp,
            )

            PomodoroControlButtons(
              uiState = uiState,
              ringColor = ringColor,
              onReset = viewModel::resetTimer,
              onStartOrPause = handleStartOrPause,
              onFinishNow = viewModel::finishCurrentSessionNow,
            )

            if (uiState.hasRecordedProgress || uiState.liveState == PomodoroLiveState.ENDED) {
              PomodoroLiveNotificationPill(
                liveState = uiState.liveState,
                chipText = uiState.liveChipText,
                isDismissed = uiState.isLiveNotificationDismissed,
                canPostPromoted = canPostPromoted,
                onOpenPromotionSettings = { PomodoroNotificationHelper.openPromotionSettings(context) },
                onReshow = viewModel::reshowLiveNotification,
              )
            }
          }

          Column(
            modifier = Modifier.weight(0.9f).fillMaxHeight().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
          ) {
            PomodoroQuickControlsSection(
              uiState = uiState,
              onBindTask = viewModel::bindTask,
              onSelectCycleCount = { count ->
                viewModel.setCycleSettings(uiState.autoLongBreakCycle, count)
              },
              onSelectWhiteNoise = viewModel::setWhiteNoiseMode,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("pomodoro_lazy_column"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (uiState.isOvertime || uiState.liveState == PomodoroLiveState.ENDING_SOON) {
            item(key = "pomodoro_overtime_banner") {
              PomodoroOvertimeWarningBanner(uiState = uiState)
            }
          }

          if (!uiState.lastCompletedMessage.isNullOrBlank()) {
            item(key = "pomodoro_banner") {
              PomodoroCompletedBanner(
                message = uiState.lastCompletedMessage,
                onDismiss = viewModel::dismissCompletedMessage,
              )
            }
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
                checkedContainerColor = modeAccentColor,
                checkedContentColor = modeOnAccentColor,
                minHeight = 56.dp,
              )
              if (uiState.hasRecordedProgress) {
                Text(
                  text = "進行中已鎖定模式",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.testTag("pomodoro_mode_locked_hint"),
                )
              }
            }
          }

          item(key = "pomodoro_duration_row") {
            PomodoroDurationRow(
              mode = uiState.mode,
              focusMinutes = uiState.focusDurationMinutes,
              shortBreakMinutes = uiState.shortBreakMinutes,
              longBreakMinutes = uiState.longBreakMinutes,
              isLocked = uiState.hasRecordedProgress,
              accentContainerColor = modeContainerColor,
              accentContentColor = modeOnContainerColor,
              accentBorderColor = modeAccentColor,
              onSelectDuration = { mins ->
                when (uiState.mode) {
                  PomodoroMode.FOCUS -> viewModel.selectFocusDuration(mins)
                  PomodoroMode.SHORT_BREAK ->
                    viewModel.updateDurations(
                      focusMinutes = uiState.focusDurationMinutes,
                      shortBreakMinutes = mins,
                      longBreakMinutes = uiState.longBreakMinutes,
                    )
                  PomodoroMode.LONG_BREAK ->
                    viewModel.updateDurations(
                      focusMinutes = uiState.focusDurationMinutes,
                      shortBreakMinutes = uiState.shortBreakMinutes,
                      longBreakMinutes = mins,
                    )
                }
              },
            )
          }

          item(key = "pomodoro_ring") {
            PomodoroTimerRing(
              uiState = uiState,
              animatedProgressState = animatedProgressState,
              ringColor = ringColor,
              ringSize = 284.dp,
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

          if (uiState.hasRecordedProgress || uiState.liveState == PomodoroLiveState.ENDED) {
            item(key = "pomodoro_live_badge") {
              PomodoroLiveNotificationPill(
                liveState = uiState.liveState,
                chipText = uiState.liveChipText,
                isDismissed = uiState.isLiveNotificationDismissed,
                canPostPromoted = canPostPromoted,
                onOpenPromotionSettings = { PomodoroNotificationHelper.openPromotionSettings(context) },
                onReshow = viewModel::reshowLiveNotification,
              )
            }
          }

          item(key = "pomodoro_quick_controls") {
            PomodoroQuickControlsSection(
              uiState = uiState,
              onBindTask = viewModel::bindTask,
              onSelectCycleCount = { count ->
                viewModel.setCycleSettings(uiState.autoLongBreakCycle, count)
              },
              onSelectWhiteNoise = viewModel::setWhiteNoiseMode,
            )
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
      categoriesByKey = uiState.categoriesByKey,
      onSelectTask = { selectedTask ->
        viewModel.reassignSessionTask(targetSession.id, selectedTask)
        editingSession = null
      },
      onDismiss = { editingSession = null },
    )
  }

  if (showDurationSettingsDialog) {
    PomodoroDurationsDialog(
      currentFocusMinutes = uiState.focusDurationMinutes,
      currentShortBreakMinutes = uiState.shortBreakMinutes,
      currentLongBreakMinutes = uiState.longBreakMinutes,
      onConfirm = { focus, shortBreak, longBreak ->
        viewModel.updateDurations(focus, shortBreak, longBreak)
        showDurationSettingsDialog = false
      },
      onDismiss = { showDurationSettingsDialog = false },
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
          text = "綁定任務",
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
            text = "自由專注",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(14.dp),
          )
        }

        if (uiState.unfinishedTasks.isEmpty()) {
          Text(
            text = "尚無未完成任務",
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
                  val categoryName =
                    TaskCategoryEntity.resolveName(task.categoryKey, uiState.categoriesByKey)
                  Text(
                    text = "[$categoryName] ${task.title}",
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
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler { progressFlow ->
      try {
        progressFlow.collect { event ->
          backProgress = event.progress.coerceIn(0f, 1f)
        }
        backProgress = 0f
        onExitFullscreen()
      } catch (_: CancellationException) {
        backProgress = 0f
      }
    }
    Surface(
      modifier =
        Modifier.fillMaxSize()
          .graphicsLayer {
            val scale = 1f - 0.08f * backProgress
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.25f * backProgress
          }
          .testTag("pomodoro_fullscreen_container"),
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
              text = "螢幕常亮 · ${uiState.totalSeconds / 60} 分鐘",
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
        Text(
          text = "${uiState.mode.label}已超時 ${StudyFormatters.formatTimerRemaining(uiState.remainingSeconds)}",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun PomodoroLiveNotificationPill(
  liveState: PomodoroLiveState,
  chipText: String,
  isDismissed: Boolean,
  canPostPromoted: Boolean,
  onOpenPromotionSettings: () -> Unit,
  onReshow: () -> Unit,
) {
  val isEnded = liveState == PomodoroLiveState.ENDED
  val needsPromotionSetting =
    !isEnded && PomodoroNotificationHelper.isLiveUpdateApiSupported() && !canPostPromoted
  val onClickAction: (() -> Unit)? =
    when {
      isDismissed && !isEnded -> onReshow
      needsPromotionSetting -> onOpenPromotionSettings
      else -> null
    }

  val containerColor =
    when {
      isDismissed && !isEnded -> MaterialTheme.colorScheme.surfaceVariant
      needsPromotionSetting -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
      liveState == PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
      liveState == PomodoroLiveState.ENDING_SOON -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f)
      liveState == PomodoroLiveState.ENDED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
      liveState == PomodoroLiveState.PAUSED -> MaterialTheme.colorScheme.surfaceVariant
      else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
    }
  val contentColor =
    when {
      isDismissed && !isEnded -> MaterialTheme.colorScheme.onSurfaceVariant
      needsPromotionSetting -> MaterialTheme.colorScheme.onTertiaryContainer
      liveState == PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.onErrorContainer
      liveState == PomodoroLiveState.ENDING_SOON -> MaterialTheme.colorScheme.onTertiaryContainer
      liveState == PomodoroLiveState.ENDED -> MaterialTheme.colorScheme.onPrimaryContainer
      liveState == PomodoroLiveState.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
      else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
  val chipContainerColor =
    when (liveState) {
      PomodoroLiveState.NORMAL -> MaterialTheme.colorScheme.primary
      PomodoroLiveState.ENDING_SOON -> StudySemanticColors.priorityColor(TaskPriority.MEDIUM, LocalIsDarkTheme.current)
      PomodoroLiveState.ENDED -> StudySemanticColors.priorityColor(TaskPriority.LOW, LocalIsDarkTheme.current)
      PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.error
      PomodoroLiveState.PAUSED -> MaterialTheme.colorScheme.outline
    }
  val chipContentColor = MaterialTheme.colorScheme.onPrimary
  val statusLabel =
    when {
      isDismissed && !isEnded -> "已略過 · 重開"
      needsPromotionSetting -> "開啟即時動態"
      else -> liveState.label
    }
  val iconRes = PomodoroNotificationHelper.iconResForState(liveState)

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
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Mirrors the Android 16 Live Update status bar chip (icon + concise text).
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = chipContainerColor,
        modifier = Modifier.testTag("pomodoro_live_status_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            painter = painterResource(id = iconRes),
            contentDescription = liveState.label,
            tint = chipContentColor,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = chipText,
            style = MonoBadgeTextStyle,
            color = chipContentColor,
            maxLines = 1,
          )
        }
      }
      val displayStatusLabel =
        if (statusLabel == chipText && liveState == PomodoroLiveState.PAUSED) {
          "點擊繼續"
        } else if (statusLabel == chipText) {
          ""
        } else {
          statusLabel
        }
      if (displayStatusLabel.isNotBlank()) {
        Text(
          text = displayStatusLabel,
          style = MaterialTheme.typography.labelMedium,
          color = contentColor,
          maxLines = 1,
        )
      }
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
private fun pomodoroModeAccentColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.primary
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFF4DB6AC) else Color(0xFF00796B)
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFFB39DDB) else Color(0xFF6A1B9A)
  }

@Composable
private fun pomodoroModeOnAccentColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.onPrimary
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFF003731) else Color.White
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFF28104B) else Color.White
  }

@Composable
private fun pomodoroModeContainerColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.primaryContainer
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFF004F47) else Color(0xFFB2DFDB)
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFF3E2763) else Color(0xFFE1BEE7)
  }

@Composable
private fun pomodoroModeOnContainerColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.onPrimaryContainer
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFFB2F1E8) else Color(0xFF00201C)
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFFEDE0FF) else Color(0xFF2A0047)
  }

@Composable
private fun PomodoroDurationRow(
  mode: PomodoroMode,
  focusMinutes: Int,
  shortBreakMinutes: Int,
  longBreakMinutes: Int,
  isLocked: Boolean,
  onSelectDuration: (Int) -> Unit,
  accentContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  accentContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  accentBorderColor: Color = MaterialTheme.colorScheme.primary,
) {
  val selectedMinutes =
    when (mode) {
      PomodoroMode.FOCUS -> focusMinutes
      PomodoroMode.SHORT_BREAK -> shortBreakMinutes
      PomodoroMode.LONG_BREAK -> longBreakMinutes
    }
  val baseOptions =
    when (mode) {
      PomodoroMode.FOCUS -> FOCUS_DURATION_OPTIONS
      PomodoroMode.SHORT_BREAK -> SHORT_BREAK_DURATION_OPTIONS
      PomodoroMode.LONG_BREAK -> LONG_BREAK_DURATION_OPTIONS
    }
  val options =
    remember(baseOptions, selectedMinutes) {
      if (selectedMinutes in baseOptions) baseOptions
      else (baseOptions + selectedMinutes).sorted()
    }
  val tagPrefix =
    when (mode) {
      PomodoroMode.FOCUS -> "focus_duration_"
      PomodoroMode.SHORT_BREAK -> "short_break_duration_"
      PomodoroMode.LONG_BREAK -> "long_break_duration_"
    }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    options.forEach { mins ->
      val isSelected = selectedMinutes == mins
      FilterChip(
        selected = isSelected,
        onClick = { onSelectDuration(mins) },
        label = {
          Text(
            text = "${mins} 分",
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
          )
        },
        enabled = !isLocked,
        shape = RoundedCornerShape(14.dp),
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentContainerColor,
            selectedLabelColor = accentContentColor,
            selectedLeadingIconColor = accentContentColor,
          ),
        border =
          FilterChipDefaults.filterChipBorder(
            enabled = !isLocked,
            selected = isSelected,
            selectedBorderColor = accentBorderColor.copy(alpha = 0.5f),
            selectedBorderWidth = 1.dp,
          ),
        modifier = Modifier.testTag("$tagPrefix$mins"),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
      MaterialTheme.colorScheme.surfaceContainerHighest
    }

  Box(
    modifier = Modifier.size(ringSize).padding(4.dp).testTag("pomodoro_morph_timer_frame"),
    contentAlignment = Alignment.Center,
  ) {
    val strokePx = with(LocalDensity.current) { 10.dp.toPx() }
    val clampedProgress = animatedProgressState.value.coerceIn(0f, 1f)
    CircularWavyProgressIndicator(
      progress = { clampedProgress },
      modifier = Modifier.size(ringSize * 0.88f),
      color = ringColor,
      trackColor = trackColor,
      stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
      trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
      amplitude = { if (uiState.isRunning) 0.8f else 0f },
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = ringColor.copy(alpha = 0.14f),
      ) {
        Text(
          text =
            when (uiState.liveState) {
              PomodoroLiveState.OVERTIME -> "${uiState.mode.label} · 超時警示"
              PomodoroLiveState.ENDING_SOON -> "${uiState.mode.label} · 即將結束"
              else -> uiState.mode.label
            },
          style = MaterialTheme.typography.labelMedium,
          color = ringColor,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }
      Text(
        text = StudyFormatters.formatTimerRemaining(uiState.remainingSeconds),
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (useFullscreenTimerTestTag) 62.sp else 56.sp,
            lineHeight = if (useFullscreenTimerTestTag) 68.sp else 62.sp,
            letterSpacing = (-1.5).sp,
            fontFeatureSettings = "tnum",
          ),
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
              "超時 · ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            uiState.isRunning ->
              "已計時 ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            uiState.elapsedSeconds > 0 ->
              "已暫停 · ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            else -> "準備開始"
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PomodoroControlButtons(
  uiState: PomodoroUiState,
  ringColor: Color,
  onReset: () -> Unit,
  onStartOrPause: () -> Unit,
  onFinishNow: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedIconButton(
      onClick = onReset,
      shape = CircleShape,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      colors =
        IconButtonDefaults.outlinedIconButtonColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
      modifier = Modifier.size(60.dp).testTag("pomodoro_reset_button"),
    ) {
      Icon(
        imageVector = Icons.Default.Refresh,
        contentDescription = "重設計時器",
        modifier = Modifier.size(26.dp),
      )
    }

    Button(
      onClick = onStartOrPause,
      shape = RoundedCornerShape(28.dp),
      colors = ButtonDefaults.buttonColors(containerColor = ringColor),
      contentPadding = PaddingValues(horizontal = 36.dp, vertical = 16.dp),
      modifier =
        Modifier.defaultMinSize(minWidth = 176.dp, minHeight = 68.dp)
          .testTag("pomodoro_start_pause_button"),
    ) {
      Icon(
        imageVector = if (uiState.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
        contentDescription = null,
        modifier = Modifier.size(28.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (uiState.isRunning) "暫停" else if (uiState.elapsedSeconds > 0) "繼續" else "開始",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
      )
    }

    FilledTonalIconButton(
      onClick = onFinishNow,
      shape = CircleShape,
      colors =
        if (uiState.isOvertime) {
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          )
        } else {
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
          )
        },
      modifier = Modifier.size(60.dp).testTag("pomodoro_complete_now_button"),
    ) {
      Icon(
        imageVector = if (uiState.hasRecordedProgress) Icons.Default.Stop else Icons.Default.SkipNext,
        contentDescription = if (uiState.hasRecordedProgress) "停止並紀錄" else "完成本段",
        modifier = Modifier.size(26.dp),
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
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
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
          text = "關聯任務",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = uiState.boundTask?.title ?: "自由專注",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        uiState.boundTask?.let { task ->
          val categoryName =
            TaskCategoryEntity.resolveName(task.categoryKey, uiState.categoriesByKey)
          Text(
            text = "$categoryName · 截止 ${StudyFormatters.formatDateTime(task.dueTimeMillis)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      if (uiState.boundTask != null) {
        FilledTonalButton(
          onClick = onCompleteBoundTask,
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("complete_bound_task_button"),
        ) {
          Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("結案", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
      }
    }
  }
}

@Composable
private fun PomodoroSummaryCard(
  uiState: PomodoroUiState,
  modeAccentColor: Color = MaterialTheme.colorScheme.primary,
  modeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  modeOnContainerColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.extraLarge,
    colors =
      CardDefaults.cardColors(
        containerColor = modeContainerColor.copy(alpha = 0.72f)
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${uiState.todayFocusCount} 次",
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            color = modeOnContainerColor,
            modifier = Modifier.testTag("today_focus_count_text"),
          )
          Text(
            text = "今日次數",
            style = MaterialTheme.typography.labelMedium,
            color = modeOnContainerColor.copy(alpha = 0.85f),
          )
        }
        VerticalDivider(
          modifier = Modifier.height(36.dp),
          color = modeOnContainerColor.copy(alpha = 0.2f),
        )
        Column(
          modifier = Modifier.weight(1.4f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = StudyFormatters.formatDurationSeconds(uiState.todayActualFocusSeconds),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            color = modeOnContainerColor,
            modifier = Modifier.testTag("today_focus_minutes_text"),
          )
          Text(
            text = "今日專注",
            style = MaterialTheme.typography.labelMedium,
            color = modeOnContainerColor.copy(alpha = 0.85f),
          )
        }
      }
      val focusDev = uiState.todayFocusDeviation
      if (focusDev.sessionCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth().testTag("today_focus_deviation_summary"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
          ) {
            Text(
              text =
                "超時 ${focusDev.overtimeCount} (+${StudyFormatters.formatDurationSeconds(focusDev.totalOvertimeSeconds)})",
              style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
              color = MaterialTheme.colorScheme.error,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
          ) {
            Text(
              text =
                "提前 ${focusDev.earlyCount} (-${StudyFormatters.formatDurationSeconds(focusDev.totalEarlySeconds)})",
              style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
        }
      }
      val goal = uiState.focusGoalSummary
      Surface(
        modifier = Modifier.fillMaxWidth().testTag("pomodoro_goal_summary"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.LocalFireDepartment,
                contentDescription = null,
                tint = modeAccentColor,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "連續 ${goal.currentStreakDays} 天達標",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = "今日 ${goal.todayFocusMinutes} / ${goal.dailyGoalMinutes} 分",
              style = MonoBadgeTextStyle,
              color = modeAccentColor,
            )
          }
          ExpressiveWavyProgressBar(
            progress = goal.dailyProgress,
            activeColor = modeAccentColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                "休息 ${breakDev.sessionCount} 次 · ${StudyFormatters.formatDurationSeconds(breakDev.totalActualSeconds)}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text =
                  "超時 ${breakDev.overtimeCount} (+${StudyFormatters.formatDurationSeconds(breakDev.totalOvertimeSeconds)})",
                style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Text(
                text =
                  "提前 ${breakDev.earlyCount} (-${StudyFormatters.formatDurationSeconds(breakDev.totalEarlySeconds)})",
                style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PomodoroDurationsDialog(
  currentFocusMinutes: Int,
  currentShortBreakMinutes: Int,
  currentLongBreakMinutes: Int,
  onConfirm: (focus: Int, shortBreak: Int, longBreak: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var focusText by remember(currentFocusMinutes) { mutableStateOf(currentFocusMinutes.toString()) }
  var shortText by
    remember(currentShortBreakMinutes) { mutableStateOf(currentShortBreakMinutes.toString()) }
  var longText by
    remember(currentLongBreakMinutes) { mutableStateOf(currentLongBreakMinutes.toString()) }

  val parsedFocus = focusText.trim().toIntOrNull()
  val parsedShort = shortText.trim().toIntOrNull()
  val parsedLong = longText.trim().toIntOrNull()
  val valid =
    parsedFocus != null &&
      parsedFocus in 1..180 &&
      parsedShort != null &&
      parsedShort in 1..60 &&
      parsedLong != null &&
      parsedLong in 1..90

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("自訂番茄鐘時長") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = focusText,
          onValueChange = { focusText = it.filter(Char::isDigit).take(3) },
          label = { Text("專注時長（分鐘，1–180）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_focus_minutes_input"),
        )
        OutlinedTextField(
          value = shortText,
          onValueChange = { shortText = it.filter(Char::isDigit).take(2) },
          label = { Text("短休息時長（分鐘，1–60）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_short_break_minutes_input"),
        )
        OutlinedTextField(
          value = longText,
          onValueChange = { longText = it.filter(Char::isDigit).take(2) },
          label = { Text("長休息時長（分鐘，1–90）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_long_break_minutes_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsedFocus != null && parsedShort != null && parsedLong != null) {
            onConfirm(parsedFocus, parsedShort, parsedLong)
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_pomodoro_durations_button"),
      ) {
        Text("套用")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
  )
}

@Composable
private fun PomodoroSessionRow(
  session: PomodoroSessionEntity,
  index: Int,
  totalCount: Int,
  onEditTask: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val actualSec = session.effectiveActualSeconds()
  val deviationSec = session.deviationSeconds
  val isFocus = session.mode == PomodoroMode.FOCUS
  ExpressiveSegmentedSurface(
    index = index,
    totalCount = totalCount,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    tonalElevation = 1.dp,
    modifier = modifier.testTag("pomodoro_session_row_${session.id}"),
  ) { _ ->
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .let { base -> if (onEditTask != null) base.clickable(onClick = onEditTask) else base }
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


@Composable
private fun PomodoroQuickControlsSection(
  uiState: PomodoroUiState,
  onBindTask: (StudyTaskEntity?) -> Unit,
  onSelectCycleCount: (Int) -> Unit,
  onSelectWhiteNoise: (WhiteNoiseMode) -> Unit,
) {
  val taskOptions: List<StudyTaskEntity?> = remember(uiState.unfinishedTasks) {
    listOf(null) + uiState.unfinishedTasks
  }
  val cycleOptions = remember { listOf(2, 3, 4, 6) }
  val selectedCycle =
    uiState.sessionsBeforeLongBreak.let { if (it in cycleOptions) it else 4 }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val useSideBySide = maxWidth >= 280.dp
      if (useSideBySide) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CompactPomodoroDropdownField<StudyTaskEntity?>(
            label = "關聯任務",
            options = taskOptions,
            selectedOption = uiState.boundTask,
            onSelect = onBindTask,
            displayLabelOf = { it?.title ?: "自由專注" },
            menuLabelOf = { it?.title ?: "自由專注" },
            leadingIcon = Icons.Default.Link,
            fieldTestTag = "bind_task_card",
            itemTagOf = { _, task -> if (task == null) "bind_task_free" else "bind_task_${task.id}" },
            modifier = Modifier.weight(1.3f),
          )
          CompactPomodoroDropdownField(
            label = "循環次數",
            options = cycleOptions,
            selectedOption = selectedCycle,
            onSelect = onSelectCycleCount,
            displayLabelOf = { "每 $it 次" },
            menuLabelOf = { "每 $it 次長休" },
            leadingIcon = Icons.Default.Loop,
            fieldTestTag = "pomodoro_cycle_dropdown",
            itemTagOf = { _, count -> "pomodoro_cycle_option_$count" },
            modifier = Modifier.weight(1f),
          )
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CompactPomodoroDropdownField<StudyTaskEntity?>(
            label = "關聯任務",
            options = taskOptions,
            selectedOption = uiState.boundTask,
            onSelect = onBindTask,
            displayLabelOf = { it?.title ?: "自由專注" },
            menuLabelOf = { it?.title ?: "自由專注" },
            leadingIcon = Icons.Default.Link,
            fieldTestTag = "bind_task_card",
            itemTagOf = { _, task -> if (task == null) "bind_task_free" else "bind_task_${task.id}" },
            modifier = Modifier.fillMaxWidth(),
          )
          CompactPomodoroDropdownField(
            label = "循環次數",
            options = cycleOptions,
            selectedOption = selectedCycle,
            onSelect = onSelectCycleCount,
            displayLabelOf = { "每 $it 次長休" },
            menuLabelOf = { "每 $it 次長休" },
            leadingIcon = Icons.Default.Loop,
            fieldTestTag = "pomodoro_cycle_dropdown",
            itemTagOf = { _, count -> "pomodoro_cycle_option_$count" },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    // White noise selector
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Default.GraphicEq,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = "背景音場",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ExpressiveConnectedSegmentedRow(
        items = WhiteNoiseMode.entries,
        selectedItem = uiState.whiteNoiseMode,
        onSelect = onSelectWhiteNoise,
        labelOf = { it.label },
        tagPrefix = "pomodoro_noise",
        minHeight = 44.dp,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> CompactPomodoroDropdownField(
  label: String,
  options: List<T>,
  selectedOption: T,
  onSelect: (T) -> Unit,
  displayLabelOf: (T) -> String,
  menuLabelOf: (T) -> String,
  leadingIcon: ImageVector,
  modifier: Modifier = Modifier,
  fieldTestTag: String? = null,
  itemTagOf: ((Int, T) -> String)? = null,
) {
  var expanded by remember { mutableStateOf(false) }
  val chevronRotationState =
    animateFloatAsState(
      targetValue = if (expanded) 180f else 0f,
      animationSpec = ExpressiveMotion.fastSpring(),
      label = "compact_dropdown_chevron",
    )

  ExposedDropdownMenuBox(
    expanded = expanded && options.isNotEmpty(),
    onExpandedChange = { next ->
      if (options.isNotEmpty()) {
        expanded = next
      }
    },
    modifier = modifier,
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color =
        if (expanded) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainerLow,
      border =
        BorderStroke(
          width = 1.dp,
          color =
            if (expanded) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .let { base -> if (fieldTestTag != null) base.testTag(fieldTestTag) else base },
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = displayLabelOf(selectedOption),
            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Icon(
          imageVector = Icons.Default.KeyboardArrowDown,
          contentDescription = if (expanded) "收合選單" else "展開選單",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier =
            Modifier.size(18.dp)
              .graphicsLayer { rotationZ = chevronRotationState.value },
        )
      }
    }

    ExposedDropdownMenu(
      expanded = expanded && options.isNotEmpty(),
      onDismissRequest = { expanded = false },
      matchAnchorWidth = false,
      shape = RoundedCornerShape(18.dp),
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.widthIn(min = 190.dp, max = 300.dp),
    ) {
      options.forEachIndexed { index, option ->
        val isSelected = option == selectedOption
        DropdownMenuItem(
          text = {
            Text(
              text = menuLabelOf(option),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              color =
                if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
          },
          trailingIcon =
            if (isSelected) {
              {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "已選取",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            } else null,
          onClick = {
            onSelect(option)
            expanded = false
          },
          modifier =
            Modifier.defaultMinSize(minHeight = 48.dp)
              .let { base ->
                val tag = itemTagOf?.invoke(index, option)
                if (tag != null) base.testTag(tag) else base
              },
        )
      }
    }
  }
}
