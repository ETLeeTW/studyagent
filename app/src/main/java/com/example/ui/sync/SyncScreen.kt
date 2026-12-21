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
import com.example.ui.pomodoro.PomodoroNotificationHelper
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Loop
import android.content.Intent

private val AUTO_SYNC_HOURS_OPTIONS = listOf(1, 6, 12, 24)
private val POMODORO_DEFAULT_OPTIONS = listOf(15, 25, 45, 50)
private val DEFAULT_REMINDER_OPTIONS: List<Int?> = listOf(null, 0, 15, 30, 60, 1440)

private fun reminderOptionLabel(minutes: Int?): String =
  when (minutes) {
    null -> "不提醒"
    0 -> "截止時間準時"
    15 -> "截止前 15 分鐘"
    30 -> "截止前 30 分鐘"
    60 -> "截止前 1 小時"
    1440 -> "截止前 1 天"
    else -> "截止前 $minutes 分鐘"
  }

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
}

@Composable
private fun AppearanceAndDisplaySection(
  uiState: SyncUiState,
  onSelectThemeMode: (AppThemeMode) -> Unit,
  onSelectThemePalette: (AppThemePalette) -> Unit,
  onToggleDynamicColor: (Boolean) -> Unit,
  onSelectOrientation: (ScreenOrientationMode) -> Unit,
  onSelectPomodoroDefault: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "外觀與顯示",
    icon = Icons.Default.Palette,
    modifier = modifier.testTag("appearance_settings_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "色彩模式",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      ExpressiveConnectedSegmentedRow(
        items = AppThemeMode.entries,
        selectedItem = uiState.preferences.themeMode,
        onSelect = onSelectThemeMode,
        labelOf = { it.label },
        tagOf = { _, mode -> "theme_mode_${mode.name.lowercase()}" },
      )
    }

    ExpressiveDropdownField(
      label = "主題色盤",
      options = AppThemePalette.entries,
      selectedOption = uiState.preferences.themePalette,
      onSelect = onSelectThemePalette,
      labelOf = { it.label },
      descriptionOf = { it.description },
      swatchColorOf = { Color(it.swatchHex) },
      fieldTestTag = "theme_palette_dropdown",
      itemTagOf = { _, palette -> "palette_option_${palette.name.lowercase()}" },
    )

    // Live Material 3 Expressive palette swatch preview
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      modifier = Modifier.fillMaxWidth().testTag("theme_palette_preview_card"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1.2f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "主色", maxLines = 1, softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimary,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.weight(1f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "容器", maxLines = 1, softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.weight(1f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "次色", maxLines = 1, softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier.weight(1f).height(28.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "強調", maxLines = 1, softWrap = false,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Default.ColorLens,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "動態色彩 (Material You)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Switch(
          checked = uiState.preferences.dynamicColorEnabled,
                thumbContent = {
                  Icon(
                    imageVector = if (uiState.preferences.dynamicColorEnabled) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                  )
                },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
              checkedTrackColor = MaterialTheme.colorScheme.primary,
              checkedIconColor = MaterialTheme.colorScheme.primary,
              uncheckedThumbColor = MaterialTheme.colorScheme.outline,
              uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              uncheckedBorderColor = MaterialTheme.colorScheme.outline,
              uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
          onCheckedChange = onToggleDynamicColor,
          modifier = Modifier.testTag("dynamic_color_switch"),
        )
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Default.ScreenRotation,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "螢幕顯示方向",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ExpressiveConnectedSegmentedRow(
        items = ScreenOrientationMode.entries,
        selectedItem = uiState.preferences.screenOrientationMode,
        onSelect = onSelectOrientation,
        labelOf = { it.label },
        tagOf = { _, mode -> "orientation_${mode.name.lowercase()}" },
      )
    }

    ExpressiveDropdownField(
      label = "番茄鐘預設時長",
      options = POMODORO_DEFAULT_OPTIONS,
      selectedOption = uiState.preferences.pomodoroFocusMinutes,
      onSelect = onSelectPomodoroDefault,
      labelOf = { "$it 分鐘" },
      leadingIcon = Icons.Default.Timer,
      fieldTestTag = "pomodoro_default_dropdown",
      itemTagOf = { _, mins -> "pomodoro_default_option_$mins" },
    )
  }
}

@Composable
private fun CalendarPermissionCard(
  hasPermissions: Boolean,
  onRequestPermission: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = if (hasPermissions) CircleShape else RoundedCornerShape(28.dp),
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (hasPermissions) MaterialTheme.colorScheme.tertiaryContainer
          else MaterialTheme.colorScheme.errorContainer
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector =
            if (hasPermissions) Icons.Default.CheckCircle else Icons.Default.Security,
          contentDescription = null,
          tint =
            if (hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
            else MaterialTheme.colorScheme.onErrorContainer,
        )
        Text(
          text = if (hasPermissions) "已授權本機日曆" else "需要日曆權限",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color =
            if (hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
            else MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.weight(1f),
        )
      }
      if (!hasPermissions) {
        Button(
          onClick = onRequestPermission,
          modifier = Modifier.testTag("grant_calendar_permission_button"),
        ) {
          Text("授權")
        }
      }
    }
  }
}

@Composable
private fun CalendarSyncSettingsSection(
  uiState: SyncUiState,
  onToggleDedicatedCalendar: (Boolean) -> Unit,
  onSelectCalendar: (com.example.data.model.DeviceCalendarInfo) -> Unit,
  onSelectConflictStrategy: (ConflictStrategy) -> Unit,
  onSetAutoSync: (Boolean, Int) -> Unit,
  onSyncNow: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "日曆同步",
    icon = Icons.Default.CalendarMonth,
    modifier = modifier.testTag("calendar_sync_settings_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "使用專屬「學程規劃」日曆",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f).padding(end = 12.dp),
      )
      Switch(
        checked = uiState.preferences.useDedicatedCalendarForNewTasks,
                thumbContent = {
                  Icon(
                    imageVector = if (uiState.preferences.useDedicatedCalendarForNewTasks) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                  )
                },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
              checkedTrackColor = MaterialTheme.colorScheme.primary,
              checkedIconColor = MaterialTheme.colorScheme.primary,
              uncheckedThumbColor = MaterialTheme.colorScheme.outline,
              uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              uncheckedBorderColor = MaterialTheme.colorScheme.outline,
              uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        onCheckedChange = onToggleDedicatedCalendar,
        modifier = Modifier.testTag("dedicated_calendar_switch"),
      )
    }

    if (!uiState.hasPermissions) {
      Text(
        text = "授權後可選擇同步日曆",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else if (uiState.isLoadingCalendars) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ExpressiveMorphingLoader(size = 20.dp)
        Text("正在載入本機日曆清單…", style = MaterialTheme.typography.bodyMedium)
      }
    } else if (uiState.calendars.isEmpty()) {
      Text(
        text = "裝置上目前找不到可寫入的本機日曆帳戶，請先在系統日曆建立或登入帳戶。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      val selectedCalendar =
        uiState.calendars.firstOrNull { it.id == uiState.preferences.selectedCalendarId }
      ExpressiveDropdownField(
        label = "目標同步日曆",
        options = uiState.calendars,
        selectedOption = selectedCalendar,
        onSelect = onSelectCalendar,
        labelOf = { it.displayName },
        descriptionOf = { cal -> cal.accountName.ifBlank { null } },
        swatchColorOf = { cal -> Color(cal.color or 0xFF000000.toInt()) },
        placeholder = "請選擇要同步的本機日曆",
        fieldTestTag = "target_calendar_dropdown",
        itemTagOf = { _, cal -> "select_calendar_${cal.id}" },
      )
    }

    ExpressiveDropdownField(
      label = "衝突處理策略",
      options = ConflictStrategy.entries,
      selectedOption = uiState.preferences.conflictStrategy,
      onSelect = onSelectConflictStrategy,
      labelOf = { it.label },
      leadingIcon = Icons.Default.Tune,
      fieldTestTag = "conflict_strategy_dropdown",
      itemTagOf = { _, strategy -> "strategy_${strategy.name.lowercase()}" },
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "背景自動同步",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f).padding(end = 12.dp),
      )
      Switch(
        checked = uiState.preferences.autoSyncEnabled,
                thumbContent = {
                  Icon(
                    imageVector = if (uiState.preferences.autoSyncEnabled) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                  )
                },
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
              checkedTrackColor = MaterialTheme.colorScheme.primary,
              checkedIconColor = MaterialTheme.colorScheme.primary,
              uncheckedThumbColor = MaterialTheme.colorScheme.outline,
              uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              uncheckedBorderColor = MaterialTheme.colorScheme.outline,
              uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
        onCheckedChange = { enabled ->
          onSetAutoSync(enabled, uiState.preferences.autoSyncIntervalHours)
        },
        modifier = Modifier.testTag("auto_sync_switch"),
      )
    }

    AnimatedVisibility(
      visible = uiState.preferences.autoSyncEnabled,
      enter = expandVertically() + fadeIn(),
      exit = shrinkVertically() + fadeOut(),
    ) {
      ExpressiveDropdownField(
        label = "同步頻率",
        options = AUTO_SYNC_HOURS_OPTIONS,
        selectedOption = uiState.preferences.autoSyncIntervalHours,
        onSelect = { hours ->
          onSetAutoSync(uiState.preferences.autoSyncEnabled, hours)
        },
        labelOf = { "每 $it 小時" },
        leadingIcon = Icons.Default.Sync,
        fieldTestTag = "auto_sync_interval_dropdown",
        itemTagOf = { _, hours -> "auto_sync_option_$hours" },
      )
    }

    Spacer(modifier = Modifier.size(2.dp))

    ExpressivePillButton(
      text = "立即同步",
      loadingText = "同步中…",
      onClick = onSyncNow,
      enabled =
        uiState.hasPermissions && uiState.preferences.selectedCalendarId != null,
      isLoading = uiState.isSyncing,
      icon = Icons.Default.Sync,
      modifier = Modifier.height(54.dp).testTag("sync_now_button"),
    )

    val lastSummary = uiState.lastSyncResult?.message ?: uiState.preferences.lastSyncSummary
    val lastTime =
      uiState.lastSyncResult?.timestampMillis ?: uiState.preferences.lastSyncTimestampMillis
    AnimatedVisibility(
      visible = lastSummary.isNotBlank(),
      enter = expandVertically() + fadeIn(),
      exit = shrinkVertically() + fadeOut(),
    ) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors =
          CardDefaults.cardColors(
            containerColor =
              if (uiState.lastSyncResult?.isError == true)
                MaterialTheme.colorScheme.errorContainer
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
          ),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(text = lastSummary, style = MaterialTheme.typography.bodyMedium)
          if (lastTime != null) {
            Text(
              text = StudyFormatters.formatDateTime(lastTime),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LiveUpdateSettingsCard(
  hasNotificationPermission: Boolean,
  canPostPromoted: Boolean,
  onRequestNotificationPermission: () -> Unit,
  onOpenPromotionSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isApi36 = PomodoroNotificationHelper.isLiveUpdateApiSupported()
  val allReady = hasNotificationPermission && (!isApi36 || canPostPromoted)

  ExpressiveSectionCard(
    title = "即時動態通知",
    icon = Icons.Default.NotificationsActive,
    modifier = modifier.testTag("live_update_settings_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector =
          if (allReady) Icons.Default.CheckCircle else Icons.Default.NotificationsActive,
        contentDescription = null,
        tint =
          if (allReady) MaterialTheme.colorScheme.secondary
          else MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text =
          when {
            !hasNotificationPermission -> "尚未授權通知"
            isApi36 && !canPostPromoted -> "尚未允許即時動態顯示"
            isApi36 -> "已啟用即時動態"
            else -> "已啟用通知"
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Button(
        onClick = onRequestNotificationPermission,
        modifier = Modifier.fillMaxWidth().testTag("grant_notification_permission_button"),
      ) {
        Text("允許通知")
      }
    } else if (isApi36 && !canPostPromoted) {
      Button(
        onClick = onOpenPromotionSettings,
        modifier = Modifier.fillMaxWidth().testTag("open_live_update_settings_button"),
      ) {
        Text("開啟設定")
      }
    }
  }
}

@Composable
private fun PomodoroAndGoalsSettingsCard(
  uiState: SyncUiState,
  onOpenDurationsDialog: () -> Unit,
  onOpenGoalsDialog: () -> Unit,
  onSelectDefaultReminder: (Int?) -> Unit,
  onToggleAutoCycle: (Boolean) -> Unit,
  onToggleDndReminder: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val prefs = uiState.preferences
  val context = LocalContext.current
  val notificationManager =
    context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
  val hasDndPolicyAccess =
    runCatching { notificationManager?.isNotificationPolicyAccessGranted == true }
      .getOrDefault(false)
  ExpressiveSectionCard(
    title = "番茄鐘、目標與提醒",
    icon = Icons.Default.Flag,
    modifier = modifier.testTag("pomodoro_goals_settings_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = "專注與休息時長",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            "專注 ${prefs.pomodoroFocusMinutes} 分 · 短休 ${prefs.pomodoroShortBreakMinutes} 分 · 長休 ${prefs.pomodoroLongBreakMinutes} 分",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      OutlinedButton(
        onClick = onOpenDurationsDialog,
        modifier = Modifier.testTag("sync_edit_durations_button"),
      ) {
        Text("自訂時長")
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Text(
          text = "專注目標",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "每日 ${prefs.dailyFocusGoalMinutes} 分鐘 · 每週 ${prefs.weeklyFocusGoalMinutes} 分鐘",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      OutlinedButton(
        onClick = onOpenGoalsDialog,
        modifier = Modifier.testTag("sync_edit_goals_button"),
      ) {
        Text("目標設定")
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    ExpressiveDropdownField(
      label = "新排程預設截止提醒",
      options = DEFAULT_REMINDER_OPTIONS,
      selectedOption = prefs.defaultReminderMinutesBefore,
      onSelect = onSelectDefaultReminder,
      labelOf = ::reminderOptionLabel,
      leadingIcon = Icons.Default.Notifications,
      fieldTestTag = "sync_default_reminder_dropdown",
      itemTagOf = { _, mins -> "sync_default_reminder_option_${mins ?: "none"}" },
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f).padding(end = 12.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Loop,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Column {
          Text(
            text = "長休息自動循環",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "完成每 ${prefs.pomodoroSessionsBeforeLongBreak} 次專注後自動進入長休息",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Switch(
        checked = prefs.pomodoroAutoLongBreakCycle,
        onCheckedChange = onToggleAutoCycle,
        thumbContent = {
          Icon(
            imageVector = if (prefs.pomodoroAutoLongBreakCycle) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            modifier = Modifier.size(SwitchDefaults.IconSize),
          )
        },
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          ),
        modifier = Modifier.testTag("settings_pomodoro_auto_cycle_switch"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f).padding(end = 12.dp),
      ) {
        Icon(
          imageVector = Icons.Default.DoNotDisturbOn,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        Column {
          Text(
            text = "專注中免打擾提醒",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              if (hasDndPolicyAccess) "已授權系統勿擾設定存取"
              else "開啟後可快速跳轉系統勿擾設定",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Switch(
        checked = prefs.pomodoroDndReminderEnabled,
        onCheckedChange = onToggleDndReminder,
        thumbContent = {
          Icon(
            imageVector = if (prefs.pomodoroDndReminderEnabled) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            modifier = Modifier.size(SwitchDefaults.IconSize),
          )
        },
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          ),
        modifier = Modifier.testTag("settings_pomodoro_dnd_switch"),
      )
    }

    if (prefs.pomodoroDndReminderEnabled && !hasDndPolicyAccess) {
      TextButton(
        onClick = {
          runCatching {
            context.startActivity(
              Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              }
            )
          }
        },
      ) {
        Text("前往系統勿擾設定")
      }
    }
  }
}

@Composable
private fun BackupRestoreSettingsCard(
  isBusy: Boolean,
  autoBackupEnabled: Boolean,
  autoBackupIntervalHours: Int,
  autoBackupFolderUri: String,
  lastAutoBackupTimestampMillis: Long?,
  lastAutoBackupSummary: String,
  onExportBackup: () -> Unit,
  onImportBackup: () -> Unit,
  onSelectAutoBackupFolder: () -> Unit,
  onToggleAutoBackup: (Boolean) -> Unit,
  onSelectAutoBackupInterval: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "資料備份與還原",
    icon = Icons.Default.Backup,
    modifier = modifier.testTag("backup_restore_settings_card"),
  ) {
    Text(
      text = "匯出或還原排程類型、排程待辦、課表、番茄鐘紀錄與個人化設定。",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onExportBackup,
        enabled = !isBusy,
        modifier = Modifier.weight(1f).testTag("export_backup_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Download,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text("匯出備份")
      }
      OutlinedButton(
        onClick = onImportBackup,
        enabled = !isBusy,
        modifier = Modifier.weight(1f).testTag("import_backup_button"),
      ) {
        Icon(
          imageVector = Icons.Default.Restore,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(6.dp))
        Text("匯入還原")
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "定期本機自動備份",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            if (autoBackupFolderUri.isBlank()) "尚未選擇備份資料夾（支援 SAF / 下載 / Drive）"
            else "已授權資料夾，背景定期寫入 JSON 備份",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = autoBackupEnabled,
        onCheckedChange = onToggleAutoBackup,
        thumbContent = {
          Icon(
            imageVector = if (autoBackupEnabled) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            modifier = Modifier.size(SwitchDefaults.IconSize),
          )
        },
        colors =
          SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            uncheckedIconColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          ),
        modifier = Modifier.testTag("auto_backup_switch"),
      )
    }

    if (autoBackupEnabled) {
      val intervals = listOf(12 to "每 12 小時", 24 to "每日", 168 to "每週")
      ExpressiveConnectedSegmentedRow(
        items = intervals.map { it.first },
        selectedItem = if (autoBackupIntervalHours in listOf(12, 24, 168)) autoBackupIntervalHours else 24,
        onSelect = onSelectAutoBackupInterval,
        labelOf = { hours -> intervals.firstOrNull { it.first == hours }?.second ?: "每日" },
        tagPrefix = "auto_backup_interval",
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      OutlinedButton(
        onClick = onSelectAutoBackupFolder,
        modifier = Modifier.testTag("select_auto_backup_folder_button"),
      ) {
        Text(if (autoBackupFolderUri.isBlank()) "選擇備份資料夾" else "更換資料夾")
      }
      if (lastAutoBackupTimestampMillis != null) {
        Text(
          text = "上次：${StudyFormatters.formatDateTime(lastAutoBackupTimestampMillis)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    if (lastAutoBackupSummary.isNotBlank()) {
      Text(
        text = lastAutoBackupSummary,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun SyncPomodoroDurationsDialog(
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
          modifier = Modifier.fillMaxWidth().testTag("sync_focus_minutes_input"),
        )
        OutlinedTextField(
          value = shortText,
          onValueChange = { shortText = it.filter(Char::isDigit).take(2) },
          label = { Text("短休息時長（分鐘，1–60）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("sync_short_break_minutes_input"),
        )
        OutlinedTextField(
          value = longText,
          onValueChange = { longText = it.filter(Char::isDigit).take(2) },
          label = { Text("長休息時長（分鐘，1–90）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("sync_long_break_minutes_input"),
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
        modifier = Modifier.testTag("sync_save_durations_button"),
      ) {
        Text("套用")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
  )
}

@Composable
private fun SyncFocusGoalsDialog(
  currentDailyMinutes: Int,
  currentWeeklyMinutes: Int,
  onConfirm: (dailyMinutes: Int, weeklyMinutes: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var dailyInput by remember(currentDailyMinutes) { mutableStateOf(currentDailyMinutes.toString()) }
  var weeklyInput by remember(currentWeeklyMinutes) { mutableStateOf(currentWeeklyMinutes.toString()) }
  val parsedDaily = dailyInput.trim().toIntOrNull()
  val parsedWeekly = weeklyInput.trim().toIntOrNull()
  val valid =
    parsedDaily != null && parsedDaily in 10..720 && parsedWeekly != null && parsedWeekly in 30..5040

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("設定專注目標") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = dailyInput,
          onValueChange = { dailyInput = it.filter(Char::isDigit).take(3) },
          label = { Text("每日目標（分鐘，10–720）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("sync_daily_goal_input"),
        )
        OutlinedTextField(
          value = weeklyInput,
          onValueChange = { weeklyInput = it.filter(Char::isDigit).take(4) },
          label = { Text("每週目標（分鐘，30–5040）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("sync_weekly_goal_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsedDaily != null && parsedWeekly != null) {
            onConfirm(parsedDaily, parsedWeekly)
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("sync_save_goals_button"),
      ) {
        Text("儲存")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
  )
}

@Composable
private fun BackupRestorePreviewDialog(
  preview: StudyBackupPreview,
  onOverwrite: () -> Unit,
  onMerge: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("還原備份預覽") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "匯出時間：${StudyFormatters.formatDateTime(preview.exportedAtMillis)}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text =
            "內含：類型 ${preview.categoryCount} 項、排程 ${preview.taskCount} 筆、課程 ${preview.courseCount} 堂、專注紀錄 ${preview.sessionCount} 筆",
          style = MaterialTheme.typography.bodyMedium,
        )
        Text(
          text = "「覆蓋還原」會取代現有資料；「合併匯入」僅補入尚未重複的資料。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onMerge,
          modifier = Modifier.testTag("confirm_backup_merge_button"),
        ) {
          Text("合併匯入")
        }
        Button(
          onClick = onOverwrite,
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_backup_overwrite_button"),
        ) {
          Text("覆蓋還原")
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
  )
}

