package com.example.ui.pomodoro

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveSectionCard

@Composable
fun PomodoroEnhancementsCard(
  todayFocusCount: Int,
  autoLongBreakCycle: Boolean,
  sessionsBeforeLongBreak: Int,
  whiteNoiseMode: WhiteNoiseMode,
  dndReminderEnabled: Boolean,
  onSelectWhiteNoise: (WhiteNoiseMode) -> Unit,
  onCycleSettingsChange: (Boolean, Int) -> Unit,
  onDndReminderChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val notificationManager =
    context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
  val hasDndPolicyAccess =
    runCatching { notificationManager?.isNotificationPolicyAccessGranted == true }
      .getOrDefault(false)
  val cycleLength = sessionsBeforeLongBreak.coerceIn(2, 8)
  val progressInCycle = todayFocusCount % cycleLength

  ExpressiveSectionCard(
    title = "進階專注體驗",
    subtitle = "純本機合成白噪音、長休息自動循環與免打擾提醒",
    icon = Icons.Default.GraphicEq,
    modifier = modifier.testTag("pomodoro_enhancements_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "背景音場（純本機合成）",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        ExpressiveConnectedSegmentedRow(
          items = WhiteNoiseMode.entries,
          selectedItem = whiteNoiseMode,
          onSelect = onSelectWhiteNoise,
          labelOf = { it.label },
          tagPrefix = "pomodoro_noise",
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
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Default.Loop,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Column {
            Text(
              text = "長休息自動循環",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "每 $cycleLength 次專注後長休",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.width(2.dp))
              repeat(cycleLength) { idx ->
                val filled = idx < progressInCycle
                Box(
                  modifier =
                    Modifier.size(8.dp)
                      .clip(CircleShape)
                      .background(
                        if (filled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                      )
                )
              }
            }
          }
        }
        Switch(
          checked = autoLongBreakCycle,
          onCheckedChange = { onCycleSettingsChange(it, cycleLength) },
          thumbContent = {
            Icon(
              imageVector = if (autoLongBreakCycle) Icons.Default.Check else Icons.Default.Close,
              contentDescription = null,
              modifier = Modifier.size(SwitchDefaults.IconSize),
            )
          },
          modifier = Modifier.testTag("pomodoro_auto_cycle_switch"),
        )
      }

      if (autoLongBreakCycle) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "循環次數：",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          listOf(2, 3, 4, 6).forEach { count ->
            FilterChip(
              selected = cycleLength == count,
              onClick = { onCycleSettingsChange(true, count) },
              label = { Text("$count 次") },
            )
          }
        }
      }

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
            imageVector = Icons.Default.DoNotDisturbOn,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(18.dp),
          )
          Column {
            Text(
              text = "專注中免打擾提醒",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (hasDndPolicyAccess) "已授權勿擾設定存取"
                else "開啟後可快速跳轉系統勿擾設定",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Switch(
          checked = dndReminderEnabled,
          onCheckedChange = onDndReminderChange,
          thumbContent = {
            Icon(
              imageVector = if (dndReminderEnabled) Icons.Default.Check else Icons.Default.Close,
              contentDescription = null,
              modifier = Modifier.size(SwitchDefaults.IconSize),
            )
          },
          modifier = Modifier.testTag("pomodoro_dnd_switch"),
        )
      }

      if (dndReminderEnabled && !hasDndPolicyAccess) {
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
}
