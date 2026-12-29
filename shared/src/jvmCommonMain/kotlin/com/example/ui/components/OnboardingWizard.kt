package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.platform.LocalPlatformCapabilities
import com.example.platform.rememberPlatformSystemController
import java.util.Calendar

@Composable
fun OnboardingQuickBannerCard(
  onStartWizard: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    shape = RoundedCornerShape(22.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
      ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    modifier = modifier.fillMaxWidth().testTag("onboarding_banner_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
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
            imageVector = Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "30 秒完成學期與專注設定",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("onboarding_dismiss_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "關閉引導",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }
      Text(
        text = "快速設定本學期、番茄鐘專注目標與提醒權限，也可載入範例課表掌握每日空堂時段。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        Button(
          onClick = onStartWizard,
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("onboarding_start_button"),
        ) {
          Text("開始設定精靈")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingWizardBottomSheet(
  initialSemester: String,
  initialFocusMinutes: Int,
  initialDailyGoalMinutes: Int,
  initialReminderMinutes: Int?,
  initialSemesterStartMillis: Long?,
  onFinish: (
    semester: String,
    semesterStartMillis: Long?,
    importSampleCourses: Boolean,
    focusMinutes: Int,
    dailyGoalMinutes: Int,
    reminderMinutesBefore: Int?,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val capabilities = LocalPlatformCapabilities.current
  val systemController = rememberPlatformSystemController()
  val lifecycleOwner = LocalLifecycleOwner.current

  var step by remember { mutableIntStateOf(0) }
  var semester by remember { mutableStateOf(initialSemester.ifBlank { "114-2" }) }
  var startWeekOption by remember {
    mutableIntStateOf(if (initialSemesterStartMillis != null) 0 else 1)
  }
  var importSampleCourses by remember { mutableStateOf(false) }
  var focusMinutes by remember { mutableIntStateOf(initialFocusMinutes) }
  var dailyGoalMinutes by remember { mutableIntStateOf(initialDailyGoalMinutes) }
  var reminderMinutes by remember { mutableStateOf(initialReminderMinutes) }

  DisposableEffect(lifecycleOwner, systemController) {
    val obs = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        systemController.refreshStatus()
      }
    }
    lifecycleOwner.lifecycle.addObserver(obs)
    onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
  }

  val systemStatus = systemController.status

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .testTag("onboarding_wizard_sheet"),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "快速設定精靈（${step + 1}/3）",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.ExtraBold,
        )
        TextButton(onClick = onDismiss) { Text("略過") }
      }

      LinearProgressIndicator(
        progress = { (step + 1) / 3f },
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
        strokeCap = StrokeCap.Round,
      )

      when (step) {
        0 -> {
          Column(
            modifier = Modifier.fillMaxWidth().testTag("onboarding_step_1"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(imageVector = Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text("步驟 1：設定學期與課表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(
              value = semester,
              onValueChange = { semester = it },
              label = { Text("目前學期代碼") },
              placeholder = { Text("如 114-2") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("onboarding_semester_input"),
            )
            Text("學期開學日（用於顯示第幾週）", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = startWeekOption == 1,
                onClick = { startWeekOption = 1 },
                label = { Text("設為本週一（第 1 週）") },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
              )
              FilterChip(
                selected = startWeekOption == 2,
                onClick = { startWeekOption = 2 },
                label = { Text("兩週前開學（第 3 週）") },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
              )
              FilterChip(
                selected = startWeekOption == 0,
                onClick = { startWeekOption = 0 },
                label = { Text(if (initialSemesterStartMillis != null) "保持現有" else "暫不設定") },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
              )
            }
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                  Text("匯入範例課表", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                  Text(
                    "立即體驗今日時間軸與課表空堂整理，之後可隨時清空或覆蓋",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Switch(
                  checked = importSampleCourses,
                  onCheckedChange = { importSampleCourses = it },
                  modifier = Modifier.testTag("onboarding_sample_timetable_switch"),
                )
              }
            }
          }
        }
        1 -> {
          Column(
            modifier = Modifier.fillMaxWidth().testTag("onboarding_step_2"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(imageVector = Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text("步驟 2：專注節奏與目標", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text("預設番茄鐘專注時長", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(25, 45, 50).forEach { mins ->
                FilterChip(
                  selected = focusMinutes == mins,
                  onClick = { focusMinutes = mins },
                  label = { Text("$mins 分鐘") },
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
              }
            }
            Text("每日專注目標", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(60, 90, 120, 150).forEach { goal ->
                FilterChip(
                  selected = dailyGoalMinutes == goal,
                  onClick = { dailyGoalMinutes = goal },
                  label = { Text("$goal 分鐘") },
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
              }
            }
            Text("任務截止前預設提醒", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(15 to "15 分前", 30 to "30 分前", 60 to "1 小時前", null to "不提醒").forEach { (mins, label) ->
                FilterChip(
                  selected = reminderMinutes == mins,
                  onClick = { reminderMinutes = mins },
                  label = { Text(label) },
                  modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
              }
            }
          }
        }
        else -> {
          val hasAnySystemPrompt =
            capabilities.supportsNotificationPermissionPrompt ||
              capabilities.supportsDeviceCalendarSync ||
              capabilities.supportsSystemDnd
          Column(
            modifier = Modifier.fillMaxWidth().testTag("onboarding_step_3"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(imageVector = Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(
                if (hasAnySystemPrompt) "步驟 3：通知、日曆與勿擾授權（可選）" else "步驟 3：桌面環境與備份就緒",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            if (hasAnySystemPrompt) {
              Text(
                "下列授權皆可隨時於「設定」調整，沒有授權也能完整使用本機所有規劃功能。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (capabilities.supportsNotificationPermissionPrompt) {
                OnboardingPermissionRow(
                  icon = Icons.Default.Notifications,
                  title = "通知權限（倒數進度與作業提醒）",
                  granted = systemStatus.hasNotificationPermission,
                  onRequest = { systemController.requestNotificationPermission() },
                )
              }
              if (capabilities.supportsDeviceCalendarSync) {
                OnboardingPermissionRow(
                  icon = Icons.Default.CalendarMonth,
                  title = "本機日曆雙向同步",
                  granted = systemStatus.hasCalendarPermissions,
                  onRequest = { systemController.requestCalendarPermissions() },
                )
              }
              if (capabilities.supportsSystemDnd) {
                OnboardingPermissionRow(
                  icon = Icons.Default.DoNotDisturbOn,
                  title = "勿擾政策存取（專注時自動靜音）",
                  granted = systemStatus.hasDndPolicyAccess,
                  onRequest = { systemController.openDndPolicySettings() },
                )
              }
            } else {
              Text(
                "桌面版所有功能已在本機完整啟用，可隨時在「設定」自訂視窗行為與 JSON 備份。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OnboardingPermissionRow(
                icon = Icons.Default.Notifications,
                title = "系統匣駐留與桌面專注完成通知",
                granted = true,
                onRequest = {},
              )
              OnboardingPermissionRow(
                icon = Icons.Default.DesktopWindows,
                title = "視窗置頂專注與桌面合成白噪音",
                granted = true,
                onRequest = {},
              )
              OnboardingPermissionRow(
                icon = Icons.Default.Backup,
                title = "本機 SQLite 資料庫與跨裝置 JSON 備份",
                granted = true,
                onRequest = {},
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (step > 0) {
          OutlinedButton(
            onClick = { step-- },
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("onboarding_prev_button"),
          ) {
            Text("上一步")
          }
        } else {
          OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
          ) {
            Text("稍後再設")
          }
        }
        if (step < 2) {
          Button(
            onClick = { step++ },
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("onboarding_next_button"),
          ) {
            Text("下一步")
          }
        } else {
          Button(
            onClick = {
              val resolvedStartMillis =
                when (startWeekOption) {
                  1 -> mondayOfWeekMillis(weeksAgo = 0)
                  2 -> mondayOfWeekMillis(weeksAgo = 2)
                  else -> initialSemesterStartMillis
                }
              onFinish(
                semester,
                resolvedStartMillis,
                importSampleCourses,
                focusMinutes,
                dailyGoalMinutes,
                reminderMinutes,
              )
            },
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("onboarding_finish_button"),
          ) {
            Text("完成設定")
          }
        }
      }
    }
  }
}

@Composable
private fun OnboardingPermissionRow(
  icon: ImageVector,
  title: String,
  granted: Boolean,
  onRequest: () -> Unit,
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
      }
      if (granted) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = "已授權",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text("已就緒", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
      } else {
        OutlinedButton(
          onClick = onRequest,
          modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
          Text("授權")
        }
      }
    }
  }
}

private fun mondayOfWeekMillis(weeksAgo: Int): Long {
  val cal =
    Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) {
        add(Calendar.DAY_OF_YEAR, -1)
      }
      if (weeksAgo > 0) {
        add(Calendar.WEEK_OF_YEAR, -weeksAgo)
      }
    }
  return cal.timeInMillis
}
