package com.example.ui.sync

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ConflictStrategy
import com.example.data.model.DeviceCalendarInfo
import com.example.platform.LocalPlatformCapabilities
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressivePillButton
import com.example.ui.components.ExpressiveSectionCard
import com.example.util.StudyFormatters

private val AUTO_SYNC_HOURS_OPTIONS = listOf(1, 6, 12, 24)

@Composable
internal fun CalendarPermissionCard(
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
internal fun CalendarSyncSettingsSection(
  uiState: SyncUiState,
  onToggleDedicatedCalendar: (Boolean) -> Unit,
  onSelectCalendar: (DeviceCalendarInfo) -> Unit,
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
internal fun LiveUpdateSettingsCard(
  hasNotificationPermission: Boolean,
  canPostPromoted: Boolean,
  isLiveUpdateSupported: Boolean,
  onRequestNotificationPermission: () -> Unit,
  onOpenPromotionSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val capabilities = LocalPlatformCapabilities.current
  val allReady = hasNotificationPermission && (!isLiveUpdateSupported || canPostPromoted)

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
            isLiveUpdateSupported && !canPostPromoted -> "尚未允許即時動態顯示"
            isLiveUpdateSupported -> "已啟用即時動態"
            else -> "已啟用通知"
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (!hasNotificationPermission && capabilities.supportsNotificationPermissionPrompt) {
      Button(
        onClick = onRequestNotificationPermission,
        modifier = Modifier.fillMaxWidth().testTag("grant_notification_permission_button"),
      ) {
        Text("允許通知")
      }
    } else if (isLiveUpdateSupported && !canPostPromoted) {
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
internal fun PermissionsStatusCard(
  hasCalendarPermissions: Boolean,
  hasNotificationPermission: Boolean,
  canPostPromoted: Boolean,
  isLiveUpdateSupported: Boolean,
  onRequestCalendarPermission: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onOpenPromotionSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val capabilities = LocalPlatformCapabilities.current
  val notificationReady = hasNotificationPermission && (!isLiveUpdateSupported || canPostPromoted)

  ExpressiveSectionCard(
    title = "系統權限狀態",
    icon = Icons.Default.Security,
    modifier = modifier.testTag("live_update_settings_card"),
  ) {
    // Row 1: Notification & Live Updates
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Default.NotificationsActive,
        contentDescription = null,
        tint =
          if (notificationReady) MaterialTheme.colorScheme.secondary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = if (capabilities.isDesktop) "系統匣桌面通知" else "通知與即時動態",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            when {
              capabilities.isDesktop -> "完成專注與休息提醒將透過 Windows 系統匣通知發送"
              !hasNotificationPermission -> "尚未授權通知"
              isLiveUpdateSupported && !canPostPromoted -> "尚未允許即時動態顯示"
              isLiveUpdateSupported -> "已啟用即時動態"
              else -> "已啟用通知"
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      when {
        !hasNotificationPermission && capabilities.supportsNotificationPermissionPrompt -> {
          Button(
            onClick = onRequestNotificationPermission,
            modifier = Modifier.testTag("grant_notification_permission_button"),
          ) {
            Text("授權", maxLines = 1, softWrap = false)
          }
        }
        isLiveUpdateSupported && !canPostPromoted -> {
          Button(
            onClick = onOpenPromotionSettings,
            modifier = Modifier.testTag("open_live_update_settings_button"),
          ) {
            Text("開啟", maxLines = 1, softWrap = false)
          }
        }
        else -> {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Text(
              text = "已啟用",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

    if (capabilities.supportsDeviceCalendarSync) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

      // Row 2: Local Calendar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Icon(
          imageVector =
            if (hasCalendarPermissions) Icons.Default.CheckCircle else Icons.Default.Security,
          contentDescription = null,
          tint =
            if (hasCalendarPermissions) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.error,
          modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "本機日曆存取",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = if (hasCalendarPermissions) "可雙向同步學習排程" else "需授權才能讀寫本機日曆",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (hasCalendarPermissions) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Text(
              text = "已授權",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        } else {
          Button(
            onClick = onRequestCalendarPermission,
            modifier = Modifier.testTag("grant_calendar_permission_button"),
          ) {
            Text("授權", maxLines = 1, softWrap = false)
          }
        }
      }
    }
  }
}
