package com.example.ui.sync

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConflictStrategy
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.util.StudyFormatters

private val AUTO_SYNC_HOURS_OPTIONS = listOf(1, 6, 12, 24)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(
  viewModel: SyncViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshCalendars()
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "本機日曆雙向同步",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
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
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.large,
          colors =
            CardDefaults.cardColors(
              containerColor =
                if (uiState.hasPermissions) MaterialTheme.colorScheme.tertiaryContainer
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
                  if (uiState.hasPermissions) Icons.Default.CheckCircle else Icons.Default.Security,
                contentDescription = null,
                tint =
                  if (uiState.hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
                  else MaterialTheme.colorScheme.onErrorContainer,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (uiState.hasPermissions) "已取得本機日曆讀寫權限" else "需要本機日曆讀寫權限",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color =
                    if (uiState.hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                  text =
                    if (uiState.hasPermissions)
                      "支援將作業、簡報、專案與考試排程與本機 CalendarContract 雙向同步。"
                    else "授權 READ_CALENDAR 與 WRITE_CALENDAR 後即可讀取並同步裝置上的行事曆。",
                  style = MaterialTheme.typography.bodyMedium,
                  color =
                    if (uiState.hasPermissions) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
            if (!uiState.hasPermissions) {
              Button(
                onClick = {
                  permissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.READ_CALENDAR,
                      Manifest.permission.WRITE_CALENDAR,
                    )
                  )
                },
                modifier = Modifier.testTag("grant_calendar_permission_button"),
              ) {
                Text("授權日曆讀寫")
              }
            }
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "指定目標日曆",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "新增項目自動放入獨立新日曆",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "建立專屬的「學程規劃」本機日曆，所有後來新增的排程都會放進此獨立日曆",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.preferences.useDedicatedCalendarForNewTasks,
                onCheckedChange = viewModel::setUseDedicatedCalendarForNewTasks,
                modifier = Modifier.testTag("dedicated_calendar_switch"),
              )
            }

            if (!uiState.hasPermissions) {
              Text(
                text = "授權日曆權限後將顯示可用的裝置日曆清單。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else if (uiState.isLoadingCalendars) {
              CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else if (uiState.calendars.isEmpty()) {
              Text(
                text = "裝置上目前找不到可寫入的本機日曆帳戶，請先在系統日曆建立或登入帳戶。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              uiState.calendars.forEach { cal ->
                val isSelected = uiState.preferences.selectedCalendarId == cal.id
                Surface(
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(MaterialTheme.shapes.small)
                      .clickable { viewModel.selectCalendar(cal) }
                      .testTag("select_calendar_${cal.id}"),
                  shape = MaterialTheme.shapes.small,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    RadioButton(
                      selected = isSelected,
                      onClick = { viewModel.selectCalendar(cal) },
                    )
                    Box(
                      modifier =
                        Modifier.size(12.dp)
                          .clip(CircleShape)
                          .background(Color(cal.color or 0xFF000000.toInt()))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = cal.displayName,
                        style = MaterialTheme.typography.titleMedium,
                      )
                      if (cal.accountName.isNotBlank()) {
                        Text(
                          text = cal.accountName,
                          style = MaterialTheme.typography.labelMedium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "雙向同步衝突策略",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            ConflictStrategy.entries.forEach { strategy ->
              val selected = uiState.preferences.conflictStrategy == strategy
              Surface(
                modifier =
                  Modifier.fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { viewModel.setConflictStrategy(strategy) }
                    .testTag("strategy_${strategy.name.lowercase()}"),
                shape = MaterialTheme.shapes.small,
                color =
                  if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  RadioButton(
                    selected = selected,
                    onClick = { viewModel.setConflictStrategy(strategy) },
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = strategy.label,
                      style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                      text = strategy.description,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }

      item {
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "背景自動雙向同步 (WorkManager)",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "定期於背景執行雙向比對與更新",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.preferences.autoSyncEnabled,
                onCheckedChange = { enabled ->
                  viewModel.setAutoSync(enabled, uiState.preferences.autoSyncIntervalHours)
                },
                modifier = Modifier.testTag("auto_sync_switch"),
              )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              AUTO_SYNC_HOURS_OPTIONS.forEach { hours ->
                FilterChip(
                  selected = uiState.preferences.autoSyncIntervalHours == hours,
                  onClick = {
                    viewModel.setAutoSync(uiState.preferences.autoSyncEnabled, hours)
                  },
                  label = { Text("每 ${hours}h") },
                  enabled = uiState.preferences.autoSyncEnabled,
                )
              }
            }
          }
        }
      }

      item {
        Button(
          onClick = { viewModel.syncNow() },
          enabled = !uiState.isSyncing && uiState.hasPermissions && uiState.preferences.selectedCalendarId != null,
          modifier = Modifier.fillMaxWidth().testTag("sync_now_button"),
          contentPadding = PaddingValues(vertical = 14.dp),
        ) {
          if (uiState.isSyncing) {
            ExpressiveMorphingLoader(
              size = 22.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("正在執行雙向同步…")
          } else {
            Icon(imageVector = Icons.Default.Sync, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("立即執行雙向同步")
          }
        }
      }

      val lastSummary = uiState.lastSyncResult?.message ?: uiState.preferences.lastSyncSummary
      val lastTime = uiState.lastSyncResult?.timestampMillis ?: uiState.preferences.lastSyncTimestampMillis
      if (lastSummary.isNotBlank()) {
        item {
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
  }
}
