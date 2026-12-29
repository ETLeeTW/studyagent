package com.example.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.platform.LocalPlatformCapabilities
import com.example.platform.rememberPlatformSystemController
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.components.ExpressiveSectionCard
import com.example.util.StudyFormatters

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

@Composable
internal fun PomodoroAndGoalsSettingsCard(
  uiState: SyncUiState,
  onOpenDurationsDialog: () -> Unit,
  onOpenGoalsDialog: () -> Unit,
  onSelectDefaultReminder: (Int?) -> Unit,
  onToggleAutoCycle: (Boolean) -> Unit,
  onToggleDndReminder: (Boolean) -> Unit,
  onToggleKeepScreenOn: (Boolean) -> Unit = {},
  onToggleStrictFocus: (Boolean) -> Unit = {},
  onOpenOnboardingWizard: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val prefs = uiState.preferences
  val capabilities = LocalPlatformCapabilities.current
  val systemController = rememberPlatformSystemController()
  val hasDndPolicyAccess = systemController.status.hasDndPolicyAccess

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

    if (capabilities.supportsSystemDnd) {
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
              text = "專注中自動切換勿擾模式",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (hasDndPolicyAccess) "專注計時開始時自動啟用勿擾，結束後自動恢復"
                else "開啟並授權後，專注計時可自動切換系統勿擾狀態",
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
        TextButton(onClick = { systemController.openDndPolicySettings() }) {
          Text("前往系統勿擾授權設定")
        }
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    if (capabilities.supportsKeepScreenOn) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
          Text(
            text = "全螢幕保持螢幕恆亮",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "開啟專注全螢幕時自動防止螢幕休眠",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = prefs.pomodoroKeepScreenOn,
          onCheckedChange = onToggleKeepScreenOn,
          thumbContent = {
            Icon(
              imageVector = if (prefs.pomodoroKeepScreenOn) Icons.Default.Check else Icons.Default.Close,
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
          modifier = Modifier.testTag("settings_keep_screen_on_switch"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
        Text(
          text = "嚴格專注模式",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            if (capabilities.isDesktop) "切換或最小化視窗到背景時提醒維持專注"
            else "離開 App 到背景超過片刻後自動暫停專注計時",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Switch(
        checked = prefs.pomodoroStrictFocusEnabled,
        onCheckedChange = onToggleStrictFocus,
        thumbContent = {
          Icon(
            imageVector = if (prefs.pomodoroStrictFocusEnabled) Icons.Default.Check else Icons.Default.Close,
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
        modifier = Modifier.testTag("settings_strict_focus_switch"),
      )
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

    OutlinedButton(
      onClick = onOpenOnboardingWizard,
      modifier = Modifier.fillMaxWidth().testTag("reopen_onboarding_button"),
    ) {
      Text("重新開啟快速設定精靈")
    }
  }
}

@Composable
internal fun BackupRestoreSettingsCard(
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
  val capabilities = LocalPlatformCapabilities.current

  ExpressiveSectionCard(
    title = "資料備份與還原",
    icon = Icons.Default.Backup,
    modifier = modifier.testTag("backup_restore_settings_card"),
  ) {
    Text(
      text = "匯出或還原排程類型、排程待辦、課表、番茄鐘紀錄與個人化設定（支援跨 Android / Windows 互通）。",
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

    if (capabilities.supportsAutoBackupFolder) {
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
}
