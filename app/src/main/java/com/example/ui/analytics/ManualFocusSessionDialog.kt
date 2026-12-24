package com.example.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.StudyTaskEntity
import com.example.util.StudyFormatters
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddManualFocusSessionDialog(
  tasks: List<StudyTaskEntity>,
  onConfirm: (task: StudyTaskEntity?, durationMinutes: Int, completedAtMillis: Long) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var selectedPresetIndex by remember { mutableStateOf(0) } // 0 = today, 1 = yesterday, 2 = custom
  var showDatePicker by remember { mutableStateOf(false) }
  var durationInput by remember { mutableStateOf("25") }
  var selectedTask by remember { mutableStateOf<StudyTaskEntity?>(null) }
  var taskMenuExpanded by remember { mutableStateOf(false) }

  val parsedMinutes = durationInput.trim().toIntOrNull()
  val isValid = parsedMinutes != null && parsedMinutes in 1..360

  val durationPresets = remember { listOf(15, 25, 30, 45, 60, 90) }
  val taskOptions = remember(tasks) { listOf<StudyTaskEntity?>(null) + tasks.take(40) }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("manual_focus_dialog"),
    title = {
      Text(
        text = "補登專注紀錄",
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "選擇日期",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = StudyFormatters.formatDateTime(selectedDateMillis),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = selectedPresetIndex == 0,
              onClick = {
                selectedPresetIndex = 0
                selectedDateMillis = System.currentTimeMillis()
              },
              label = { Text("今天", maxLines = 1, softWrap = false) },
              modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("manual_focus_date_today"),
            )
            FilterChip(
              selected = selectedPresetIndex == 1,
              onClick = {
                selectedPresetIndex = 1
                selectedDateMillis =
                  Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
              },
              label = { Text("昨天", maxLines = 1, softWrap = false) },
              modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("manual_focus_date_yesterday"),
            )
            FilterChip(
              selected = selectedPresetIndex == 2,
              onClick = { showDatePicker = true },
              label = { Text("自訂", maxLines = 1, softWrap = false) },
              modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("manual_focus_date_pick"),
            )
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "專注時長",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
          durationPresets.chunked(3).forEach { rowPresets ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              rowPresets.forEach { mins ->
                FilterChip(
                  selected = parsedMinutes == mins,
                  onClick = { durationInput = mins.toString() },
                  label = { Text("$mins 分", maxLines = 1, softWrap = false) },
                  modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("manual_focus_min_$mins"),
                )
              }
            }
          }
        }

        OutlinedTextField(
          value = durationInput,
          onValueChange = { durationInput = it.filter(Char::isDigit).take(3) },
          label = { Text("專注時長（分鐘，1–360）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("manual_focus_minutes_input"),
        )

        ExposedDropdownMenuBox(
          expanded = taskMenuExpanded,
          onExpandedChange = { taskMenuExpanded = !taskMenuExpanded },
        ) {
          OutlinedTextField(
            value = selectedTask?.title ?: "自由專注（不綁定任務）",
            onValueChange = {},
            readOnly = true,
            label = { Text("關聯任務（選填）") },
            trailingIcon = {
              ExposedDropdownMenuDefaults.TrailingIcon(expanded = taskMenuExpanded)
            },
            modifier =
              Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth()
                .testTag("manual_focus_task_selector"),
          )
          ExposedDropdownMenu(
            expanded = taskMenuExpanded,
            onDismissRequest = { taskMenuExpanded = false },
          ) {
            taskOptions.forEachIndexed { idx, task ->
              DropdownMenuItem(
                text = {
                  Text(
                    text =
                      if (task == null) "自由專注（不綁定任務）"
                      else if (task.courseName.isNotBlank()) "[${task.courseName}] ${task.title}"
                      else task.title
                  )
                },
                onClick = {
                  selectedTask = task
                  taskMenuExpanded = false
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("manual_focus_task_opt_$idx"),
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsedMinutes != null && parsedMinutes in 1..360) {
            onConfirm(selectedTask, parsedMinutes, selectedDateMillis)
          }
        },
        enabled = isValid,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("save_manual_focus_button"),
      ) {
        Text("儲存紀錄")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
      ) {
        Text("取消")
      }
    },
  )

  if (showDatePicker) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
    DatePickerDialog(
      onDismissRequest = { showDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            pickerState.selectedDateMillis?.let { pickedUtcMillis ->
              val currentCal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
              val pickedCal =
                Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                  timeInMillis = pickedUtcMillis
                }
              val merged =
                Calendar.getInstance().apply {
                  set(Calendar.YEAR, pickedCal.get(Calendar.YEAR))
                  set(Calendar.MONTH, pickedCal.get(Calendar.MONTH))
                  set(Calendar.DAY_OF_MONTH, pickedCal.get(Calendar.DAY_OF_MONTH))
                  set(Calendar.HOUR_OF_DAY, currentCal.get(Calendar.HOUR_OF_DAY))
                  set(Calendar.MINUTE, currentCal.get(Calendar.MINUTE))
                }
              selectedDateMillis = merged.timeInMillis
              selectedPresetIndex = 2
            }
            showDatePicker = false
          },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
          Text("確定")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showDatePicker = false },
          modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
          Text("取消")
        }
      },
    ) {
      DatePicker(state = pickerState)
    }
  }
}
