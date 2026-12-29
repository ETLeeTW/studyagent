package com.example.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudSyncUiSnapshot
import com.example.platform.LocalPlatformCapabilities
import com.example.platform.rememberPlatformOpenTextFileLauncher
import com.example.platform.rememberPlatformSaveTextFileLauncher
import com.example.platform.rememberPlatformSelectDirectoryLauncher
import com.example.platform.rememberPlatformSystemController
import com.example.ui.cloud.CloudSyncStatusCard
import com.example.ui.components.OnboardingWizardBottomSheet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncScreen(
  viewModel: SyncViewModel,
  modifier: Modifier = Modifier,
  cloudSyncState: CloudSyncUiSnapshot? = null,
  onCloudSyncNow: () -> Unit = {},
  onCloudOpenConflicts: () -> Unit = {},
  onCloudSignOut: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val capabilities = LocalPlatformCapabilities.current
  val systemController = rememberPlatformSystemController()
  val lifecycleOwner = LocalLifecycleOwner.current
  val snackbarHostState = remember { SnackbarHostState() }
  var showDurationsDialog by remember { mutableStateOf(false) }
  var showGoalsDialog by remember { mutableStateOf(false) }
  var showOnboardingSheet by remember { mutableStateOf(false) }

  val systemStatus = systemController.status
  val hasNotificationPermission = systemStatus.hasNotificationPermission
  val canPostPromoted = systemStatus.canPostPromotedNotifications
  val isLiveUpdateSupported = systemStatus.isLiveUpdateApiSupported

  DisposableEffect(lifecycleOwner, systemController) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        systemController.refreshStatus()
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

  val createBackupLauncher =
    rememberPlatformSaveTextFileLauncher(
      mimeType = "application/json",
      onResult = viewModel::onBackupExportFinished,
    )

  val openBackupLauncher =
    rememberPlatformOpenTextFileLauncher(
      mimeTypes = arrayOf("application/json", "*/*"),
      onResult = viewModel::inspectBackupContent,
    )

  val selectAutoBackupFolderLauncher =
    rememberPlatformSelectDirectoryLauncher { folderUri ->
      viewModel.setAutoBackupConfig(
        enabled = true,
        intervalHours = uiState.preferences.autoBackupIntervalHours,
        folderUri = folderUri,
      )
    }

  val handleDefaultReminderSelect: (Int?) -> Unit = { mins ->
    if (mins != null &&
        capabilities.supportsNotificationPermissionPrompt &&
        !systemController.status.hasNotificationPermission
    ) {
      systemController.requestNotificationPermission()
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
          if (capabilities.supportsDeviceCalendarSync) {
            IconButton(
              onClick = { viewModel.refreshCalendars() },
              modifier = Modifier.testTag("refresh_calendars_button"),
            ) {
              Icon(imageVector = Icons.Default.Refresh, contentDescription = "重新整理本機日曆清單")
            }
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
            if (cloudSyncState?.currentUser != null) {
              CloudSyncStatusCard(
                uiState = cloudSyncState,
                onSyncNow = onCloudSyncNow,
                onOpenConflicts = onCloudOpenConflicts,
                onSignOut = onCloudSignOut,
              )
            }
            AppearanceAndDisplaySection(
              uiState = uiState,
              onSelectThemeMode = viewModel::setThemeMode,
              onSelectThemePalette = viewModel::setThemePalette,
              onToggleDynamicColor = viewModel::setDynamicColorEnabled,
              onSelectOrientation = viewModel::setScreenOrientationMode,
              onSelectPomodoroDefault = viewModel::setPomodoroFocusMinutes,
              onToggleDesktopAlwaysOnTop = viewModel::setDesktopAlwaysOnTop,
              onToggleDesktopCloseToTray = viewModel::setDesktopCloseToTray,
            )
            if (capabilities.supportsDeviceCalendarSync) {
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
            }
            BackupRestoreSettingsCard(
              isBusy = uiState.isBackupBusy,
              autoBackupEnabled = uiState.preferences.autoBackupEnabled,
              autoBackupIntervalHours = uiState.preferences.autoBackupIntervalHours,
              autoBackupFolderUri = uiState.preferences.autoBackupFolderUri,
              lastAutoBackupTimestampMillis = uiState.preferences.lastAutoBackupTimestampMillis,
              lastAutoBackupSummary = uiState.preferences.lastAutoBackupSummary,
              onExportBackup = {
                val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                createBackupLauncher("study_planner_backup_$dateTag.json") {
                  viewModel.generateFullBackupJson()
                }
              },
              onImportBackup = { openBackupLauncher() },
              onSelectAutoBackupFolder = { selectAutoBackupFolderLauncher() },
              onToggleAutoBackup = { enabled ->
                if (enabled && uiState.preferences.autoBackupFolderUri.isBlank()) {
                  selectAutoBackupFolderLauncher()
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
            if (!capabilities.supportsDeviceCalendarSync) {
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
            }
            if (capabilities.supportsDeviceCalendarSync || capabilities.supportsDesktopNotifications || capabilities.supportsNotificationPermissionPrompt || capabilities.supportsLiveUpdates) {
              PermissionsStatusCard(
                hasCalendarPermissions = uiState.hasPermissions,
                hasNotificationPermission = hasNotificationPermission,
                canPostPromoted = canPostPromoted,
                isLiveUpdateSupported = isLiveUpdateSupported,
                onRequestCalendarPermission = {
                  systemController.requestCalendarPermissions { viewModel.refreshCalendars() }
                },
                onRequestNotificationPermission = {
                  systemController.requestNotificationPermission()
                },
                onOpenPromotionSettings = { systemController.openLiveUpdateSettings() },
              )
            }
            if (capabilities.supportsDeviceCalendarSync) {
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
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("settings_lazy_column"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          if (cloudSyncState?.currentUser != null) {
            item(key = "cloud_sync_status_card") {
              CloudSyncStatusCard(
                uiState = cloudSyncState,
                onSyncNow = onCloudSyncNow,
                onOpenConflicts = onCloudOpenConflicts,
                onSignOut = onCloudSignOut,
                modifier = Modifier.animateItem(),
              )
            }
          }

          item(key = "appearance_section") {
            AppearanceAndDisplaySection(
              uiState = uiState,
              onSelectThemeMode = viewModel::setThemeMode,
              onSelectThemePalette = viewModel::setThemePalette,
              onToggleDynamicColor = viewModel::setDynamicColorEnabled,
              onSelectOrientation = viewModel::setScreenOrientationMode,
              onSelectPomodoroDefault = viewModel::setPomodoroFocusMinutes,
              onToggleDesktopAlwaysOnTop = viewModel::setDesktopAlwaysOnTop,
              onToggleDesktopCloseToTray = viewModel::setDesktopCloseToTray,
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
                createBackupLauncher("study_planner_backup_$dateTag.json") {
                  viewModel.generateFullBackupJson()
                }
              },
              onImportBackup = { openBackupLauncher() },
              onSelectAutoBackupFolder = { selectAutoBackupFolderLauncher() },
              onToggleAutoBackup = { enabled ->
                if (enabled && uiState.preferences.autoBackupFolderUri.isBlank()) {
                  selectAutoBackupFolderLauncher()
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

          if (capabilities.supportsDeviceCalendarSync || capabilities.supportsDesktopNotifications || capabilities.supportsNotificationPermissionPrompt || capabilities.supportsLiveUpdates) {
            item(key = "permissions_status_card") {
              PermissionsStatusCard(
                hasCalendarPermissions = uiState.hasPermissions,
                hasNotificationPermission = hasNotificationPermission,
                canPostPromoted = canPostPromoted,
                isLiveUpdateSupported = isLiveUpdateSupported,
                onRequestCalendarPermission = {
                  systemController.requestCalendarPermissions { viewModel.refreshCalendars() }
                },
                onRequestNotificationPermission = {
                  systemController.requestNotificationPermission()
                },
                onOpenPromotionSettings = { systemController.openLiveUpdateSettings() },
                modifier = Modifier.animateItem(),
              )
            }
          }

          if (capabilities.supportsDeviceCalendarSync) {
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
