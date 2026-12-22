package com.example.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.StudyBackupPreview
import com.example.util.StudyFormatters

@Composable
internal fun SyncPomodoroDurationsDialog(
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
internal fun SyncFocusGoalsDialog(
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
internal fun BackupRestorePreviewDialog(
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
