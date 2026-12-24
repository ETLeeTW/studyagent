package com.example.ui.pomodoro

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskPriority
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import kotlinx.coroutines.launch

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
  var showDistractionDialog by remember { mutableStateOf(false) }
  var editingSession by remember { mutableStateOf<PomodoroSessionEntity?>(null) }
  var isFullscreen by remember { mutableStateOf(false) }
  val snackbarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  var focusSessionLimit by remember { mutableIntStateOf(POMODORO_SESSION_PAGE_SIZE) }
  var breakSessionLimit by remember { mutableIntStateOf(POMODORO_SESSION_PAGE_SIZE) }
  var askedNotificationPermission by remember { mutableStateOf(false) }
  var canPostPromoted by remember(context) {
    mutableStateOf(PomodoroNotificationHelper.canPostPromotedNotifications(context))
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          canPostPromoted = PomodoroNotificationHelper.canPostPromotedNotifications(context)
        }
        Lifecycle.Event.ON_STOP -> {
          viewModel.pauseForStrictFocusIfNeeded()
        }
        else -> Unit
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
  val sharedBoundsKey = uiState.boundTask?.id?.let { "task_pomodoro_focus_$it" }

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    snackbarHost = { SnackbarHost(snackbarHostState) },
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

            PomodoroGoalCelebrationPill(uiState = uiState)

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
              sharedBoundsKey = sharedBoundsKey,
            )

            PomodoroControlButtons(
              uiState = uiState,
              ringColor = ringColor,
              onReset = viewModel::resetTimer,
              onStartOrPause = handleStartOrPause,
              onFinishNow = viewModel::finishCurrentSessionNow,
            )

            if (uiState.mode == PomodoroMode.FOCUS && uiState.hasRecordedProgress) {
              OutlinedButton(
                onClick = { showDistractionDialog = true },
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier =
                  Modifier.defaultMinSize(minHeight = 48.dp)
                    .testTag("pomodoro_distraction_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.NotificationsPaused,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text =
                    if (uiState.todayDistractionCount > 0) "被打斷（今日 ${uiState.todayDistractionCount}）"
                    else "被打斷",
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }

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
              onOpenTaskPicker = { showTaskPickerSheet = true },
              onSelectCycleCount = { count ->
                viewModel.setCycleSettings(uiState.autoLongBreakCycle, count)
              },
              onSelectWhiteNoise = viewModel::setWhiteNoiseMode,
              onSelectWhiteNoiseVolume = viewModel::setWhiteNoiseVolume,
              onToggleChecklistItem = viewModel::toggleBoundTaskChecklistItem,
              onCompleteBoundTask = viewModel::completeBoundTask,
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

          if (uiState.focusGoalSummary.dailyProgress >= 1f) {
            item(key = "pomodoro_goal_achieved") {
              PomodoroGoalCelebrationPill(uiState = uiState)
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
              sharedBoundsKey = sharedBoundsKey,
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

          if (uiState.mode == PomodoroMode.FOCUS && uiState.hasRecordedProgress) {
            item(key = "pomodoro_distraction_row") {
              OutlinedButton(
                onClick = { showDistractionDialog = true },
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier =
                  Modifier.defaultMinSize(minHeight = 48.dp)
                    .testTag("pomodoro_distraction_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.NotificationsPaused,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text =
                    if (uiState.todayDistractionCount > 0) "被打斷（今日 ${uiState.todayDistractionCount}）"
                    else "被打斷",
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }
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
              onOpenTaskPicker = { showTaskPickerSheet = true },
              onSelectCycleCount = { count ->
                viewModel.setCycleSettings(uiState.autoLongBreakCycle, count)
              },
              onSelectWhiteNoise = viewModel::setWhiteNoiseMode,
              onSelectWhiteNoiseVolume = viewModel::setWhiteNoiseVolume,
              onToggleChecklistItem = viewModel::toggleBoundTaskChecklistItem,
              onCompleteBoundTask = viewModel::completeBoundTask,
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
      keepScreenOn = uiState.keepScreenOn,
      onToggleKeepScreenOn = viewModel::setKeepScreenOn,
      onReset = viewModel::resetTimer,
      onStartOrPause = handleStartOrPause,
      onFinishNow = viewModel::finishCurrentSessionNow,
      onToggleChecklistItem = viewModel::toggleBoundTaskChecklistItem,
      onLogDistraction = { showDistractionDialog = true },
      onExitFullscreen = { isFullscreen = false },
    )
  }

  if (showDistractionDialog) {
    PomodoroDistractionReasonDialog(
      todayCount = uiState.todayDistractionCount,
      onConfirm = { reason, note ->
        viewModel.logDistraction(reason, note)
        showDistractionDialog = false
        coroutineScope.launch {
          snackbarHostState.showSnackbar("已紀錄干擾原因：${reason.label}")
        }
      },
      onDismiss = { showDistractionDialog = false },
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
    var searchQuery by remember { mutableStateOf("") }
    val filteredTasks =
      remember(uiState.unfinishedTasks, searchQuery, uiState.categoriesByKey) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) uiState.unfinishedTasks
        else {
          uiState.unfinishedTasks.filter { task ->
            val catName = TaskCategoryEntity.resolveName(task.categoryKey, uiState.categoriesByKey)
            task.title.lowercase().contains(q) ||
              task.courseName.lowercase().contains(q) ||
              catName.lowercase().contains(q)
          }
        }
      }
    ModalBottomSheet(
      onDismissRequest = { showTaskPickerSheet = false },
      sheetState = sheetState,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "關聯任務",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        androidx.compose.material3.OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          singleLine = true,
          placeholder = { Text("搜尋任務標題、課程或類型") },
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_task_picker_search"),
        )
        Surface(
          modifier =
            Modifier.fillMaxWidth()
              .clickable {
                viewModel.bindTask(null)
                showTaskPickerSheet = false
              }
              .testTag("bind_task_free"),
          shape = MaterialTheme.shapes.medium,
          color =
            if (uiState.boundTask == null) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
          Text(
            text = "自由專注（不綁定特定任務）",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color =
              if (uiState.boundTask == null) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
          )
        }

        if (filteredTasks.isEmpty()) {
          Text(
            text = if (uiState.unfinishedTasks.isEmpty()) "尚無未完成任務" else "找不到符合搜尋條件的任務",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(340.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(filteredTasks, key = { it.id }) { task ->
              val isSelected = uiState.boundTask?.id == task.id
              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      viewModel.bindTask(task)
                      showTaskPickerSheet = false
                    }
                    .testTag("bind_task_${task.id}"),
                shape = MaterialTheme.shapes.medium,
                color =
                  if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                  else MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = if (isSelected) 0.dp else 1.dp,
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  val categoryName =
                    TaskCategoryEntity.resolveName(task.categoryKey, uiState.categoriesByKey)
                  Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                      else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                  )
                  val meta =
                    listOfNotNull(
                      categoryName,
                      task.courseName.takeIf { it.isNotBlank() },
                      "截止 ${StudyFormatters.formatDateTime(task.dueTimeMillis)}",
                    ).joinToString(" · ")
                  Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                      else MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun PomodoroGoalCelebrationPill(uiState: PomodoroUiState) {
  val goal = uiState.focusGoalSummary
  if (goal.dailyProgress < 1f) return
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.tertiaryContainer,
    modifier = Modifier.fillMaxWidth().testTag("pomodoro_goal_achieved_banner"),
  ) {
    Text(
      text =
        if (goal.currentStreakDays >= 2) {
          "今日專注 ${goal.todayFocusMinutes}/${goal.dailyGoalMinutes} 分已達標 · 連續 ${goal.currentStreakDays} 天"
        } else {
          "今日專注 ${goal.todayFocusMinutes}/${goal.dailyGoalMinutes} 分已達標！"
        },
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onTertiaryContainer,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
    )
  }
}
