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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.ScreenOrientationMode
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressivePillButton
import com.example.ui.components.ExpressiveSectionCard
import com.example.ui.pomodoro.PomodoroNotificationHelper
import com.example.util.StudyFormatters

private val AUTO_SYNC_HOURS_OPTIONS = listOf(1, 6, 12, 24)
private val POMODORO_DEFAULT_OPTIONS = listOf(15, 25, 45, 50)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(
  viewModel: SyncViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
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

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      hasNotificationPermission = PomodoroNotificationHelper.hasNotificationPermission(context)
      canPostPromoted = PomodoroNotificationHelper.canPostPromotedNotifications(context)
    }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshCalendars()
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "設定",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.testTag("settings_screen_title"),
            )
            Text(
              text = "外觀主題・螢幕方向・日曆雙向同步",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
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
    subtitle = "自訂色彩主題、深淺模式與螢幕旋轉鎖定",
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
          Column {
            Text(
              text = "系統動態色彩 (Material You)",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (uiState.preferences.dynamicColorEnabled)
                  "目前依桌布自動配色；關閉後將套用上方選擇的主題色盤"
                else "已關閉，正在套用自訂主題色盤",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = uiState.preferences.dynamicColorEnabled,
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
      label = "番茄鐘預設專注時長",
      options = POMODORO_DEFAULT_OPTIONS,
      selectedOption = uiState.preferences.pomodoroFocusMinutes,
      onSelect = onSelectPomodoroDefault,
      labelOf = { "$it 分鐘" },
      descriptionOf = { mins ->
        when (mins) {
          15 -> "快速暖身或零碎複習時段"
          25 -> "經典標準番茄鐘節奏"
          45 -> "深度閱讀與作業撰寫"
          else -> "長時程專案開發衝刺"
        }
      },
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
    shape = RoundedCornerShape(24.dp),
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
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (hasPermissions) "已取得本機日曆讀寫權限" else "需要本機日曆讀寫權限",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color =
              if (hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
              else MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text =
              if (hasPermissions)
                "支援將作業、簡報、專案與考試排程與本機 CalendarContract 雙向同步。"
              else "授權 READ_CALENDAR 與 WRITE_CALENDAR 後即可讀取並同步裝置上的行事曆。",
            style = MaterialTheme.typography.bodyMedium,
            color =
              if (hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
              else MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }
      if (!hasPermissions) {
        Button(
          onClick = onRequestPermission,
          modifier = Modifier.testTag("grant_calendar_permission_button"),
        ) {
          Text("授權日曆讀寫")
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
    title = "日曆雙向同步",
    subtitle = "目標日曆、衝突策略與背景定期排程設定",
    icon = Icons.Default.CalendarMonth,
    modifier = modifier.testTag("calendar_sync_settings_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = "新增項目自動放入獨立新日曆",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "建立專屬的「學程規劃」本機日曆，所有新增排程都會寫入此獨立日曆",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = uiState.preferences.useDedicatedCalendarForNewTasks,
        onCheckedChange = onToggleDedicatedCalendar,
        modifier = Modifier.testTag("dedicated_calendar_switch"),
      )
    }

    if (!uiState.hasPermissions) {
      Text(
        text = "授權日曆權限後，可於下方下拉式選單選擇裝置上可寫入的同步目標日曆。",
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
      label = "雙向同步衝突策略",
      options = ConflictStrategy.entries,
      selectedOption = uiState.preferences.conflictStrategy,
      onSelect = onSelectConflictStrategy,
      labelOf = { it.label },
      descriptionOf = { it.description },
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
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = "背景自動雙向同步 (WorkManager)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "依選定間隔於背景自動比對並更新雙邊異動",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = uiState.preferences.autoSyncEnabled,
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
        label = "背景同步頻率",
        options = AUTO_SYNC_HOURS_OPTIONS,
        selectedOption = uiState.preferences.autoSyncIntervalHours,
        onSelect = { hours ->
          onSetAutoSync(uiState.preferences.autoSyncEnabled, hours)
        },
        labelOf = { "每 $it 小時自動同步" },
        leadingIcon = Icons.Default.Sync,
        fieldTestTag = "auto_sync_interval_dropdown",
        itemTagOf = { _, hours -> "auto_sync_option_$hours" },
      )
    }

    Spacer(modifier = Modifier.size(2.dp))

    ExpressivePillButton(
      text = "立即執行雙向同步",
      loadingText = "正在執行雙向同步…",
      onClick = onSyncNow,
      enabled =
        uiState.hasPermissions && uiState.preferences.selectedCalendarId != null,
      isLoading = uiState.isSyncing,
      icon = Icons.Default.Sync,
      modifier = Modifier.testTag("sync_now_button"),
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
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "最近一次同步結果",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(text = lastSummary, style = MaterialTheme.typography.bodyMedium)
          if (lastTime != null) {
            Text(
              text = "時間：${StudyFormatters.formatDateTime(lastTime)}",
              style = MaterialTheme.typography.labelMedium,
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
    title = "即時動態通知 (Live Update)",
    subtitle =
      if (isApi36) {
        "Android 16 狀態列膠囊與鎖定畫面進度追蹤"
      } else {
        "番茄鐘通知欄倒數與超時提醒（Android 16+ 支援升級為即時動態）"
      },
    icon = Icons.Default.NotificationsActive,
    modifier = modifier.testTag("live_update_settings_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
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
              !hasNotificationPermission -> "尚未允許發送通知，請先授權以啟用番茄鐘即時進度"
              isApi36 && !canPostPromoted -> "已開啟通知，請於系統設定允許「即時動態通知」以顯示狀態列膠囊"
              isApi36 -> "已啟用 Android 16 Live Update 即時動態通知"
              else -> "已啟用即時通知（Android 16+ 自動升級為 Live Update）"
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Button(
        onClick = onRequestNotificationPermission,
        modifier = Modifier.fillMaxWidth().testTag("grant_notification_permission_button"),
      ) {
        Text("允許通知權限")
      }
    } else if (isApi36 && !canPostPromoted) {
      Button(
        onClick = onOpenPromotionSettings,
        modifier = Modifier.fillMaxWidth().testTag("open_live_update_settings_button"),
      ) {
        Text("開啟即時動態通知設定")
      }
    }
  }
}

