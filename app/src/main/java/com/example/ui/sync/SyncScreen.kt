package com.example.ui.sync

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.ScreenOrientationMode
import com.example.domain.StudyBackupPreview
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressivePillButton
import com.example.ui.components.ExpressiveSectionCard
import com.example.ui.components.OnboardingWizardBottomSheet
import com.example.ui.pomodoro.PomodoroNotificationHelper
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.Intent

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncScreen(
  viewModel: SyncViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }
  var showDurationsDialog by remember { mutableStateOf(false) }
  var showGoalsDialog by remember { mutableStateOf(false) }
  var showOnboardingSheet by remember { mutableStateOf(false) }
  var hasNotificationPermission by remember(context) {
    mutableStateOf(PomodoroNotificationHelper.hasNotificationPermission(context))
  }
  var canPostPromoted by remember(context) {
    mutableStateOf(PomodoroNotificationHelper.canPostPromotedNotifications(context))
  }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        hasNotificationPermission = PomodoroNotificationHelper.hasNotificationPermission(context)
        canPostPromoted = PomodoroNotificationHelper.canPostPromotedNotifications(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(uiState.backupStatusMessage) {
    uiState.backupStatusMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      viewModel.clearBackupStatusMessage()
    }
  }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      hasNotificationPermission = PomodoroNotificationHelper.hasNotificationPermission(context)
      canPostPromoted = PomodoroNotificationHelper.canPostPromotedNotifications(context)
    }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshCalendars()
    }

  val createBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        viewModel.exportBackupToUri(context, uri)
      }
    }

  val openBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.inspectBackupFromUri(context, uri)
      }
    }

  val selectAutoBackupFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }
        viewModel.setAutoBackupConfig(
          enabled = true,
          intervalHours = uiState.preferences.autoBackupIntervalHours,
          folderUri = uri.toString(),
        )
      }
    }

  val handleDefaultReminderSelect: (Int?) -> Unit = { mins ->
    if (mins != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !PomodoroNotificationHelper.hasNotificationPermission(context)
    ) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    viewModel.setDefaultReminderMinutesBefore(mins)
  }

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      MediumFlexibleTopAppBar(
        title = {
          Text(
            text = "設定",
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.testTag("settings_screen_title"),
          )
        },
        scrollBehavior = scrollBehavior,
        actions = {
          IconButton(
            onClick = { viewModel.refreshCalendars() },
            modifier = Modifier.testTag("refresh_calendars_button"),
          ) {
            Icon(imageVector = Icons.Default.Refresh, contentDescription = "重新整理本機日曆清單")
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
          modifier =
            Modifier.fillMaxSize()
              .padding(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            AppearanceAndDisplaySection(
              uiState = uiState,
              onSelectThemeMode = viewModel::setThemeMode,
              onSelectThemePalette = viewModel::setThemePalette,
              onToggleDynamicColor = viewModel::setDynamicColorEnabled,
              onSelectOrientation = viewModel::setScreenOrientationMode,
              onSelectPomodoroDefault = viewModel::setPomodoroFocusMinutes,
            )
            PomodoroAndGoalsSettingsCard(
              uiState = uiState,
              onOpenDurationsDialog = { showDurationsDialog = true },
              onOpenGoalsDialog = { showGoalsDialog = true },
              onSelectDefaultReminder = handleDefaultReminderSelect,
              onToggleAutoCycle = { enabled ->
                viewModel.setPomodoroCycleSettings(enabled, uiState.preferences.pomodoroSessionsBeforeLongBreak)
              },
              onToggleDndReminder = viewModel::setPomodoroDndReminderEnabled,
              onToggleKeepScreenOn = viewModel::setPomodoroKeepScreenOn,
              onToggleStrictFocus = viewModel::setPomodoroStrictFocusEnabled,
              onOpenOnboardingWizard = { showOnboardingSheet = true },
            )
            BackupRestoreSettingsCard(
              isBusy = uiState.isBackupBusy,
              autoBackupEnabled = uiState.preferences.autoBackupEnabled,
              autoBackupIntervalHours = uiState.preferences.autoBackupIntervalHours,
              autoBackupFolderUri = uiState.preferences.autoBackupFolderUri,
              lastAutoBackupTimestampMillis = uiState.preferences.lastAutoBackupTimestampMillis,
              lastAutoBackupSummary = uiState.preferences.lastAutoBackupSummary,
              onExportBackup = {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                createBackupLauncher.launch("study_planner_backup_$dateTag.json")
              },
              onImportBackup = {
                openBackupLauncher.launch(arrayOf("application/json", "*/*"))
              },
              onSelectAutoBackupFolder = {
                selectAutoBackupFolderLauncher.launch(null)
              },
              onToggleAutoBackup = { enabled ->
                if (enabled && uiState.preferences.autoBackupFolderUri.isBlank()) {
                  selectAutoBackupFolderLauncher.launch(null)
                } else {
                  viewModel.setAutoBackupConfig(
                    enabled = enabled,
                    intervalHours = uiState.preferences.autoBackupIntervalHours,
                    folderUri = uiState.preferences.autoBackupFolderUri,
                  )
                }
              },
              onSelectAutoBackupInterval = { hours ->
                viewModel.setAutoBackupConfig(
                  enabled = uiState.preferences.autoBackupEnabled,
                  intervalHours = hours,
                  folderUri = uiState.preferences.autoBackupFolderUri,
                )
              },
            )
          }

          Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            LiveUpdateSettingsCard(
              hasNotificationPermission = hasNotificationPermission,
              canPostPromoted = canPostPromoted,
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              onOpenPromotionSettings = { PomodoroNotificationHelper.openPromotionSettings(context) },
            )
            CalendarPermissionCard(
              hasPermissions = uiState.hasPermissions,
              onRequestPermission = {
                permissionLauncher.launch(
                  arrayOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                  )
                )
              },
            )
            CalendarSyncSettingsSection(
              uiState = uiState,
              onToggleDedicatedCalendar = viewModel::setUseDedicatedCalendarForNewTasks,
              onSelectCalendar = viewModel::selectCalendar,
              onSelectConflictStrategy = viewModel::setConflictStrategy,
              onSetAutoSync = viewModel::setAutoSync,
              onSyncNow = viewModel::syncNow,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("settings_lazy_column"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          item(key = "appearance_section") {
            AppearanceAndDisplaySection(
              uiState = uiState,
              onSelectThemeMode = viewModel::setThemeMode,
              onSelectThemePalette = viewModel::setThemePalette,
              onToggleDynamicColor = viewModel::setDynamicColorEnabled,
              onSelectOrientation = viewModel::setScreenOrientationMode,
              onSelectPomodoroDefault = viewModel::setPomodoroFocusMinutes,
              modifier = Modifier.animateItem(),
            )
          }

          item(key = "pomodoro_goals_section") {
            PomodoroAndGoalsSettingsCard(
              uiState = uiState,
              onOpenDurationsDialog = { showDurationsDialog = true },
              onOpenGoalsDialog = { showGoalsDialog = true },
              onSelectDefaultReminder = handleDefaultReminderSelect,
              onToggleAutoCycle = { enabled ->
                viewModel.setPomodoroCycleSettings(enabled, uiState.preferences.pomodoroSessionsBeforeLongBreak)
              },
              onToggleDndReminder = viewModel::setPomodoroDndReminderEnabled,
              onToggleKeepScreenOn = viewModel::setPomodoroKeepScreenOn,
              onToggleStrictFocus = viewModel::setPomodoroStrictFocusEnabled,
              onOpenOnboardingWizard = { showOnboardingSheet = true },
              modifier = Modifier.animateItem(),
            )
          }

          item(key = "backup_restore_section") {
            BackupRestoreSettingsCard(
              isBusy = uiState.isBackupBusy,
              autoBackupEnabled = uiState.preferences.autoBackupEnabled,
              autoBackupIntervalHours = uiState.preferences.autoBackupIntervalHours,
              autoBackupFolderUri = uiState.preferences.autoBackupFolderUri,
              lastAutoBackupTimestampMillis = uiState.preferences.lastAutoBackupTimestampMillis,
              lastAutoBackupSummary = uiState.preferences.lastAutoBackupSummary,
              onExportBackup = {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                createBackupLauncher.launch("study_planner_backup_$dateTag.json")
              },
              onImportBackup = {
                openBackupLauncher.launch(arrayOf("application/json", "*/*"))
              },
              onSelectAutoBackupFolder = {
                selectAutoBackupFolderLauncher.launch(null)
              },
              onToggleAutoBackup = { enabled ->
                if (enabled && uiState.preferences.autoBackupFolderUri.isBlank()) {
                  selectAutoBackupFolderLauncher.launch(null)
                } else {
                  viewModel.setAutoBackupConfig(
                    enabled = enabled,
                    intervalHours = uiState.preferences.autoBackupIntervalHours,
                    folderUri = uiState.preferences.autoBackupFolderUri,
                  )
                }
              },
              onSelectAutoBackupInterval = { hours ->
                viewModel.setAutoBackupConfig(
                  enabled = uiState.preferences.autoBackupEnabled,
                  intervalHours = hours,
                  folderUri = uiState.preferences.autoBackupFolderUri,
                )
              },
              modifier = Modifier.animateItem(),
            )
          }

          item(key = "live_update_settings_card") {
            LiveUpdateSettingsCard(
              hasNotificationPermission = hasNotificationPermission,
              canPostPromoted = canPostPromoted,
              onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              onOpenPromotionSettings = { PomodoroNotificationHelper.openPromotionSettings(context) },
              modifier = Modifier.animateItem(),
            )
          }

          item(key = "calendar_permission_card") {
            CalendarPermissionCard(
              hasPermissions = uiState.hasPermissions,
              onRequestPermission = {
                permissionLauncher.launch(
                  arrayOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                  )
                )
              },
              modifier = Modifier.animateItem(),
            )
          }

          item(key = "calendar_sync_section") {
            CalendarSyncSettingsSection(
              uiState = uiState,
              onToggleDedicatedCalendar = viewModel::setUseDedicatedCalendarForNewTasks,
              onSelectCalendar = viewModel::selectCalendar,
              onSelectConflictStrategy = viewModel::setConflictStrategy,
              onSetAutoSync = viewModel::setAutoSync,
              onSyncNow = viewModel::syncNow,
              modifier = Modifier.animateItem(),
            )
          }
        }
      }
    }
  }

  if (showDurationsDialog) {
    SyncPomodoroDurationsDialog(
      currentFocusMinutes = uiState.preferences.pomodoroFocusMinutes,
      currentShortBreakMinutes = uiState.preferences.pomodoroShortBreakMinutes,
      currentLongBreakMinutes = uiState.preferences.pomodoroLongBreakMinutes,
      onConfirm = { focus, shortBreak, longBreak ->
        viewModel.setPomodoroDurations(focus, shortBreak, longBreak)
        showDurationsDialog = false
      },
      onDismiss = { showDurationsDialog = false },
    )
  }

  if (showGoalsDialog) {
    SyncFocusGoalsDialog(
      currentDailyMinutes = uiState.preferences.dailyFocusGoalMinutes,
      currentWeeklyMinutes = uiState.preferences.weeklyFocusGoalMinutes,
      onConfirm = { daily, weekly ->
        viewModel.setFocusGoals(daily, weekly)
        showGoalsDialog = false
      },
      onDismiss = { showGoalsDialog = false },
    )
  }

  uiState.backupPreview?.let { preview ->
    BackupRestorePreviewDialog(
      preview = preview,
      onOverwrite = { viewModel.confirmBackupRestore(overwrite = true) },
      onMerge = { viewModel.confirmBackupRestore(overwrite = false) },
      onDismiss = viewModel::dismissBackupPreview,
    )
  }

  if (showOnboardingSheet) {
    OnboardingWizardBottomSheet(
      initialSemester = uiState.preferences.savedSemesters.firstOrNull() ?: "114-2",
      initialFocusMinutes = uiState.preferences.pomodoroFocusMinutes,
      initialDailyGoalMinutes = uiState.preferences.dailyFocusGoalMinutes,
      initialReminderMinutes = uiState.preferences.defaultReminderMinutesBefore,
      initialSemesterStartMillis = uiState.preferences.semesterStartDateMillis,
      onFinish = { semester, startMillis, importSample, focusMin, dailyGoalMin, reminderMin ->
        viewModel.applyOnboardingSetup(
          semester = semester,
          semesterStartMillis = startMillis,
          importSampleCourses = importSample,
          focusMinutes = focusMin,
          dailyGoalMinutes = dailyGoalMin,
          reminderMinutesBefore = reminderMin,
        )
        showOnboardingSheet = false
      },
      onDismiss = { showOnboardingSheet = false },
    )
  }
}

