package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskPriority
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar
import java.util.TimeZone

internal data class BatchEditRequest(
  val categoryKey: String? = null,
  val priority: TaskPriority? = null,
  val updateCourseName: Boolean = false,
  val courseName: String = "",
  val isCompleted: Boolean? = null,
  val syncEnabled: Boolean? = null,
  val shiftDays: Int? = null,
  val fixedStartTimeMillis: Long? = null,
  val fixedDueTimeMillis: Long? = null,
  val updateReminder: Boolean = false,
  val reminderMinutesBefore: Int? = null,
)

private enum class BatchTimeMode {
  UNCHANGED,
  SHIFT_PRESET,
  SHIFT_CUSTOM,
  FIXED_RANGE,
}

@OptIn(
  ExperimentalMaterial3Api::class,
  ExperimentalMaterial3ExpressiveApi::class,
  ExperimentalLayoutApi::class,
)
@Composable
internal fun BatchEditTasksBottomSheet(
  selectedCount: Int,
  categories: List<TaskCategoryEntity>,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  courseSuggestions: List<String>,
  onApply: (BatchEditRequest) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedCategoryKey by remember { mutableStateOf<String?>(null) }
  var selectedPriority by remember { mutableStateOf<TaskPriority?>(null) }
  var updateCourseName by remember { mutableStateOf(false) }
  var courseNameInput by remember { mutableStateOf("") }
  var selectedCompleted by remember { mutableStateOf<Boolean?>(null) }
  var selectedSyncEnabled by remember { mutableStateOf<Boolean?>(null) }

  var timeMode by remember { mutableStateOf(BatchTimeMode.UNCHANGED) }
  var selectedShiftDays by remember { mutableIntStateOf(1) }
  var customShiftInput by remember { mutableStateOf("2") }
  val initialFixedStart = remember { defaultFixedBatchStartMillis() }
  var fixedStartMillis by remember { mutableLongStateOf(initialFixedStart) }
  var fixedDueMillis by remember { mutableLongStateOf(initialFixedStart + 60 * 60 * 1000L) }
  var pickingDateForStart by remember { mutableStateOf<Boolean?>(null) }
  var pickingTimeForStart by remember { mutableStateOf<Boolean?>(null) }

  var updateReminder by remember { mutableStateOf(false) }
  var selectedReminderMinutes by remember { mutableStateOf<Int?>(null) }

  val parsedCustomShift =
    remember(customShiftInput) {
      customShiftInput.trim().toIntOrNull()?.takeIf { it != 0 && it in -365..365 }
    }
  val effectiveShiftDays =
    when (timeMode) {
      BatchTimeMode.SHIFT_PRESET -> selectedShiftDays
      BatchTimeMode.SHIFT_CUSTOM -> parsedCustomShift
      else -> null
    }
  val hasTimeChange =
    when (timeMode) {
      BatchTimeMode.UNCHANGED -> false
      BatchTimeMode.SHIFT_PRESET -> selectedShiftDays != 0
      BatchTimeMode.SHIFT_CUSTOM -> parsedCustomShift != null
      BatchTimeMode.FIXED_RANGE -> true
    }

  val hasAnyChange =
    selectedCategoryKey != null ||
      selectedPriority != null ||
      updateCourseName ||
      selectedCompleted != null ||
      selectedSyncEnabled != null ||
      hasTimeChange ||
      updateReminder

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .testTag("batch_edit_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column {
            Text(
              text = "批量編輯排程",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "已選取 $selectedCount 項（未選擇的欄位將維持原狀）",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        TextButton(onClick = onDismiss) {
          Text("取消")
        }
      }

      HorizontalDivider()

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 1. Category
        BatchEditSection(title = "修改類型") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = selectedCategoryKey == null,
              onClick = { selectedCategoryKey = null },
              label = { Text("不變更") },
              modifier = Modifier.testTag("batch_category_unchanged"),
            )
            categories.forEach { cat ->
              val catColor = StudySemanticColors.categoryColor(cat.categoryKey, categoriesByKey)
              val isSelected = selectedCategoryKey == cat.categoryKey
              FilterChip(
                selected = isSelected,
                onClick = { selectedCategoryKey = cat.categoryKey },
                leadingIcon =
                  if (isSelected) {
                    {
                      Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = catColor,
                      )
                    }
                  } else null,
                label = { Text(cat.name) },
                border =
                  if (isSelected) BorderStroke(1.2.dp, catColor.copy(alpha = 0.7f))
                  else null,
                modifier = Modifier.testTag("batch_category_${cat.categoryKey}"),
              )
            }
          }
        }

        // 2. Priority
        BatchEditSection(title = "修改優先順序") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = selectedPriority == null,
              onClick = { selectedPriority = null },
              label = { Text("不變更") },
              modifier = Modifier.testTag("batch_priority_unchanged"),
            )
            TaskPriority.entries.forEach { prio ->
              FilterChip(
                selected = selectedPriority == prio,
                onClick = { selectedPriority = prio },
                label = { Text(prio.label) },
                modifier = Modifier.testTag("batch_priority_${prio.name.lowercase()}"),
              )
            }
          }
        }

        // 3. Course name
        BatchEditSection(title = "修改課程名稱") {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier.fillMaxWidth()
                .clickable { updateCourseName = !updateCourseName },
          ) {
            Checkbox(
              checked = updateCourseName,
              onCheckedChange = { updateCourseName = it },
              modifier = Modifier.testTag("batch_course_checkbox"),
            )
            Text(
              text = if (updateCourseName) "覆寫為以下課程（留空可清除）" else "維持各排程原本的課程名稱",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          if (updateCourseName) {
            OutlinedTextField(
              value = courseNameInput,
              onValueChange = { courseNameInput = it },
              label = { Text("課程名稱") },
              singleLine = true,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("batch_course_input"),
            )
            if (courseSuggestions.isNotEmpty()) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 4.dp),
              ) {
                courseSuggestions.take(8).forEach { suggestion ->
                  FilterChip(
                    selected = courseNameInput == suggestion,
                    onClick = { courseNameInput = suggestion },
                    label = { Text(suggestion) },
                  )
                }
              }
            }
          }
        }

        // 4. Completion status
        BatchEditSection(title = "修改完成狀態") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = selectedCompleted == null,
              onClick = { selectedCompleted = null },
              label = { Text("不變更") },
              modifier = Modifier.testTag("batch_status_unchanged"),
            )
            FilterChip(
              selected = selectedCompleted == false,
              onClick = { selectedCompleted = false },
              label = { Text("設為未完成") },
              modifier = Modifier.testTag("batch_status_unfinished"),
            )
            FilterChip(
              selected = selectedCompleted == true,
              onClick = { selectedCompleted = true },
              label = { Text("設為已完成") },
              modifier = Modifier.testTag("batch_status_completed"),
            )
          }
        }

        // 5. Time adjustment (day shift or unified start/due reset)
        BatchEditSection(title = "時間調整") {
          val presetShifts = listOf(1 to "+1 天", 3 to "+3 天", 7 to "+7 天", -1 to "-1 天")
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = timeMode == BatchTimeMode.UNCHANGED,
              onClick = { timeMode = BatchTimeMode.UNCHANGED },
              label = { Text("不變更") },
              modifier = Modifier.testTag("batch_time_unchanged"),
            )
            presetShifts.forEach { (days, label) ->
              val tagSuffix = if (days < 0) "neg${-days}" else days.toString()
              FilterChip(
                selected = timeMode == BatchTimeMode.SHIFT_PRESET && selectedShiftDays == days,
                onClick = {
                  timeMode = BatchTimeMode.SHIFT_PRESET
                  selectedShiftDays = days
                },
                label = { Text(label) },
                modifier = Modifier.testTag("batch_time_shift_$tagSuffix"),
              )
            }
            FilterChip(
              selected = timeMode == BatchTimeMode.SHIFT_CUSTOM,
              onClick = { timeMode = BatchTimeMode.SHIFT_CUSTOM },
              label = { Text("自訂天數") },
              modifier = Modifier.testTag("batch_time_shift_custom"),
            )
            FilterChip(
              selected = timeMode == BatchTimeMode.FIXED_RANGE,
              onClick = { timeMode = BatchTimeMode.FIXED_RANGE },
              label = { Text("統一重設時段") },
              modifier = Modifier.testTag("batch_time_fixed"),
            )
          }

          if (timeMode == BatchTimeMode.SHIFT_CUSTOM) {
            OutlinedTextField(
              value = customShiftInput,
              onValueChange = { raw ->
                val filtered =
                  buildString {
                    raw.forEachIndexed { idx, ch ->
                      if (ch == '-' && idx == 0) append(ch)
                      else if (ch.isDigit()) append(ch)
                    }
                  }.take(4)
                customShiftInput = filtered
              },
              label = { Text("平移天數（正數延後、負數提前，例如 2 或 -3）") },
              singleLine = true,
              isError = parsedCustomShift == null,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().testTag("batch_time_shift_days_input"),
            )
          }

          if (timeMode == BatchTimeMode.FIXED_RANGE) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { pickingDateForStart = true },
                modifier =
                  Modifier.weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("batch_fixed_start_button"),
              ) {
                Text(
                  text = "開始 ${StudyFormatters.formatDateTime(fixedStartMillis)}",
                  maxLines = 1,
                )
              }
              OutlinedButton(
                onClick = { pickingDateForStart = false },
                modifier =
                  Modifier.weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("batch_fixed_due_button"),
              ) {
                Text(
                  text = "截止 ${StudyFormatters.formatDateTime(fixedDueMillis)}",
                  maxLines = 1,
                )
              }
            }
          }
        }

        // 6. Due reminder override
        BatchEditSection(title = "到期前提醒") {
          val reminderChoices =
            listOf(
              null to "不提醒",
              0 to "準時",
              15 to "15 分前",
              30 to "30 分前",
              60 to "1 小時前",
            )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = !updateReminder,
              onClick = { updateReminder = false },
              label = { Text("不變更") },
              modifier = Modifier.testTag("batch_reminder_unchanged"),
            )
            reminderChoices.forEach { (minutes, label) ->
              val tagKey = minutes?.toString() ?: "off"
              FilterChip(
                selected = updateReminder && selectedReminderMinutes == minutes,
                onClick = {
                  updateReminder = true
                  selectedReminderMinutes = minutes
                },
                label = { Text(label) },
                modifier = Modifier.testTag("batch_reminder_$tagKey"),
              )
            }
          }
        }

        // 7. Local calendar sync
        BatchEditSection(title = "本機日曆同步") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FilterChip(
              selected = selectedSyncEnabled == null,
              onClick = { selectedSyncEnabled = null },
              label = { Text("不變更") },
              modifier = Modifier.testTag("batch_sync_unchanged"),
            )
            FilterChip(
              selected = selectedSyncEnabled == true,
              onClick = { selectedSyncEnabled = true },
              label = { Text("開啟同步") },
              modifier = Modifier.testTag("batch_sync_enabled"),
            )
            FilterChip(
              selected = selectedSyncEnabled == false,
              onClick = { selectedSyncEnabled = false },
              label = { Text("關閉同步") },
              modifier = Modifier.testTag("batch_sync_disabled"),
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
      }

      Button(
        onClick = {
          onApply(
            BatchEditRequest(
              categoryKey = selectedCategoryKey,
              priority = selectedPriority,
              updateCourseName = updateCourseName,
              courseName = courseNameInput,
              isCompleted = selectedCompleted,
              syncEnabled = selectedSyncEnabled,
              shiftDays = effectiveShiftDays,
              fixedStartTimeMillis =
                if (timeMode == BatchTimeMode.FIXED_RANGE) minOf(fixedStartMillis, fixedDueMillis)
                else null,
              fixedDueTimeMillis =
                if (timeMode == BatchTimeMode.FIXED_RANGE) maxOf(fixedStartMillis, fixedDueMillis)
                else null,
              updateReminder = updateReminder,
              reminderMinutesBefore = selectedReminderMinutes,
            )
          )
        },
        enabled = hasAnyChange,
        shapes = ButtonDefaults.shapes(),
        modifier =
          Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .testTag("apply_batch_edit_button"),
      ) {
        Text(
          text = if (hasAnyChange) "套用至 $selectedCount 項排程" else "請先選擇要變更的欄位",
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }

  val activeDateTarget = pickingDateForStart
  if (activeDateTarget != null) {
    val currentTargetMillis = if (activeDateTarget) fixedStartMillis else fixedDueMillis
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = currentTargetMillis)
    DatePickerDialog(
      onDismissRequest = { pickingDateForStart = null },
      confirmButton = {
        TextButton(
          onClick = {
            val selectedDate = datePickerState.selectedDateMillis ?: currentTargetMillis
            val updated = mergeBatchDateKeepTime(selectedDate, currentTargetMillis)
            if (activeDateTarget) {
              fixedStartMillis = updated
              if (fixedDueMillis <= fixedStartMillis) {
                fixedDueMillis = fixedStartMillis + 60 * 60 * 1000L
              }
            } else {
              fixedDueMillis = updated
            }
            pickingDateForStart = null
            pickingTimeForStart = activeDateTarget
          }
        ) {
          Text("下一步選時間")
        }
      },
      dismissButton = { TextButton(onClick = { pickingDateForStart = null }) { Text("取消") } },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  val activeTimeTarget = pickingTimeForStart
  if (activeTimeTarget != null) {
    val targetMillis = if (activeTimeTarget) fixedStartMillis else fixedDueMillis
    val cal = remember(targetMillis) { Calendar.getInstance().apply { timeInMillis = targetMillis } }
    val timePickerState =
      rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = true,
      )
    AlertDialog(
      onDismissRequest = { pickingTimeForStart = null },
      title = { Text(if (activeTimeTarget) "設定統一開始時間" else "設定統一截止時間") },
      text = { TimePicker(state = timePickerState) },
      confirmButton = {
        TextButton(
          onClick = {
            val updatedCal =
              Calendar.getInstance().apply {
                timeInMillis = targetMillis
                set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                set(Calendar.MINUTE, timePickerState.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
              }
            if (activeTimeTarget) {
              fixedStartMillis = updatedCal.timeInMillis
              if (fixedDueMillis <= fixedStartMillis) {
                fixedDueMillis = fixedStartMillis + 60 * 60 * 1000L
              }
            } else {
              fixedDueMillis = updatedCal.timeInMillis
            }
            pickingTimeForStart = null
          }
        ) {
          Text("確定")
        }
      },
      dismissButton = { TextButton(onClick = { pickingTimeForStart = null }) { Text("取消") } },
    )
  }
}

private fun defaultFixedBatchStartMillis(): Long {
  val cal = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 19)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
  }
  return cal.timeInMillis
}

private fun mergeBatchDateKeepTime(utcDateMillis: Long, originalLocalMillis: Long): Long {
  val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
    timeInMillis = utcDateMillis
  }
  val localCal = Calendar.getInstance().apply {
    timeInMillis = originalLocalMillis
    set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
    set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
    set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
  }
  return localCal.timeInMillis
}

@Composable
private fun BatchEditSection(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
    )
    content()
  }
}

