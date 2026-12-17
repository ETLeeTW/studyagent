package com.example.ui.schedule

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.local.StudyTaskEntity
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.domain.ChecklistItem
import com.example.domain.NotesChecklistCodec
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorBottomSheet(
  existingTask: StudyTaskEntity?,
  courseSuggestions: List<String>,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    courseName: String,
    category: TaskCategory,
    priority: TaskPriority,
    notes: String,
    startMillis: Long,
    dueMillis: Long,
    syncEnabled: Boolean,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val now = remember { System.currentTimeMillis() }
  val initialParsed = remember(existingTask) { NotesChecklistCodec.parse(existingTask?.notes.orEmpty()) }

  var title by remember(existingTask) { mutableStateOf(existingTask?.title ?: "") }
  var courseName by remember(existingTask) { mutableStateOf(existingTask?.courseName ?: "") }
  var category by remember(existingTask) {
    mutableStateOf(existingTask?.category ?: TaskCategory.HOMEWORK)
  }
  var priority by remember(existingTask) {
    mutableStateOf(existingTask?.priority ?: TaskPriority.MEDIUM)
  }
  val checklistItems = remember(existingTask) {
    mutableStateListOf<ChecklistItem>().apply { addAll(initialParsed.checklist) }
  }
  var nextChecklistSeq by remember(existingTask) { mutableIntStateOf(initialParsed.checklist.size) }
  var newChecklistText by remember(existingTask) { mutableStateOf("") }
  var plainNotes by remember(existingTask) { mutableStateOf(initialParsed.plainNotes) }

  var startMillis by remember(existingTask) {
    mutableLongStateOf(existingTask?.startTimeMillis ?: (now + 60 * 60 * 1000L))
  }
  var dueMillis by remember(existingTask) {
    mutableLongStateOf(existingTask?.dueTimeMillis ?: (now + 2 * 60 * 60 * 1000L))
  }
  var syncEnabled by remember(existingTask) { mutableStateOf(existingTask?.syncEnabled ?: true) }

  var pickingStart by remember { mutableStateOf<Boolean?>(null) }
  var pickingTimeForStart by remember { mutableStateOf<Boolean?>(null) }

  fun addPendingChecklistItem() {
    val clean = newChecklistText.trim()
    if (clean.isEmpty()) return
    checklistItems.add(
      ChecklistItem(id = "new_${nextChecklistSeq++}", text = clean, isChecked = false)
    )
    newChecklistText = ""
  }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = if (existingTask == null) "新增學習排程" else "編輯學習排程",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("任務標題（例如：演算法期末簡報）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
      )

      OutlinedTextField(
        value = courseName,
        onValueChange = { courseName = it },
        label = { Text("所屬課程 / 地點（選填）") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("task_course_input"),
      )

      AnimatedVisibility(visible = courseSuggestions.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          courseSuggestions.forEach { suggested ->
            AssistChip(
              onClick = { courseName = suggested },
              label = { Text(suggested) },
            )
          }
        }
      }

      Text("類型", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TaskCategory.entries.forEach { item ->
          FilterChip(
            selected = category == item,
            onClick = { category = item },
            label = { Text(item.label) },
          )
        }
      }

      Text("優先順序", style = MaterialTheme.typography.labelLarge)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TaskPriority.entries.forEach { item ->
          FilterChip(
            selected = priority == item,
            onClick = { priority = item },
            label = { Text(item.label) },
          )
        }
      }

      Text("時程時間", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = { pickingStart = true },
          modifier = Modifier.weight(1f).testTag("pick_start_time_button"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("開始", style = MaterialTheme.typography.labelSmall)
            Text(
              StudyFormatters.formatDateTime(startMillis),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
        OutlinedButton(
          onClick = { pickingStart = false },
          modifier = Modifier.weight(1f).testTag("pick_due_time_button"),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("結束 / 截止", style = MaterialTheme.typography.labelSmall)
            Text(
              StudyFormatters.formatDateTime(dueMillis),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      // Checklist sub-items section
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("該做事項勾選清單", style = MaterialTheme.typography.labelLarge)
        if (checklistItems.isNotEmpty()) {
          val doneCount = checklistItems.count { it.isChecked }
          Text(
            text = "$doneCount/${checklistItems.size} 完成",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      if (checklistItems.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          checklistItems.forEachIndexed { idx, item ->
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = item.isChecked,
                  onCheckedChange = { checked ->
                    checklistItems[idx] = item.copy(isChecked = checked)
                  },
                  modifier = Modifier.testTag("editor_checklist_checkbox_$idx"),
                )
                Text(
                  text = item.text,
                  style = MaterialTheme.typography.bodyMedium,
                  textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                  color =
                    if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
                IconButton(
                  onClick = { checklistItems.removeAt(idx) },
                  modifier = Modifier.testTag("editor_checklist_delete_$idx"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "刪除此項該做事項",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = newChecklistText,
          onValueChange = { newChecklistText = it },
          label = { Text("新增該做事項（例如：整理簡報大綱）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { addPendingChecklistItem() }),
          modifier = Modifier.weight(1f).testTag("new_checklist_item_input"),
        )
        FilledTonalButton(
          onClick = { addPendingChecklistItem() },
          enabled = newChecklistText.isNotBlank(),
          modifier = Modifier.defaultMinSize(minHeight = 52.dp).testTag("add_checklist_item_button"),
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text("新增")
        }
      }

      OutlinedTextField(
        value = plainNotes,
        onValueChange = { plainNotes = it },
        label = { Text("補充備註（選填）") },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("task_notes_input"),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("同步至本機日曆", style = MaterialTheme.typography.titleMedium)
          Text(
            "執行雙向同步時自動寫入與更新系統日曆事件",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(
          checked = syncEnabled,
          onCheckedChange = { syncEnabled = it },
          modifier = Modifier.testTag("task_sync_switch"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
          Text("取消")
        }
        Button(
          onClick = {
            addPendingChecklistItem()
            val encodedNotes = NotesChecklistCodec.encode(checklistItems.toList(), plainNotes)
            onSave(title, courseName, category, priority, encodedNotes, startMillis, dueMillis, syncEnabled)
          },
          enabled = title.isNotBlank(),
          modifier = Modifier.weight(1f).testTag("save_task_button"),
        ) {
          Text("儲存排程")
        }
      }
    }
  }

  val activeDateTarget = pickingStart
  if (activeDateTarget != null) {
    val currentTargetMillis = if (activeDateTarget) startMillis else dueMillis
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = currentTargetMillis)
    DatePickerDialog(
      onDismissRequest = { pickingStart = null },
      confirmButton = {
        TextButton(
          onClick = {
            val selectedDate = datePickerState.selectedDateMillis ?: currentTargetMillis
            val updated = mergeDateKeepTime(selectedDate, currentTargetMillis)
            if (activeDateTarget) {
              startMillis = updated
              if (dueMillis <= startMillis) {
                dueMillis = startMillis + 60 * 60 * 1000L
              }
            } else {
              dueMillis = updated
            }
            pickingStart = null
            pickingTimeForStart = activeDateTarget
          }
        ) {
          Text("下一步選時間")
        }
      },
      dismissButton = {
        TextButton(onClick = { pickingStart = null }) { Text("取消") }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  val activeTimeTarget = pickingTimeForStart
  if (activeTimeTarget != null) {
    val targetMillis = if (activeTimeTarget) startMillis else dueMillis
    val cal = remember(targetMillis) {
      Calendar.getInstance().apply { timeInMillis = targetMillis }
    }
    val timePickerState =
      rememberTimePickerState(
        initialHour = cal.get(Calendar.HOUR_OF_DAY),
        initialMinute = cal.get(Calendar.MINUTE),
        is24Hour = true,
      )
    AlertDialog(
      onDismissRequest = { pickingTimeForStart = null },
      title = { Text(if (activeTimeTarget) "設定開始時間" else "設定結束 / 截止時間") },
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
              startMillis = updatedCal.timeInMillis
              if (dueMillis <= startMillis) {
                dueMillis = startMillis + 60 * 60 * 1000L
              }
            } else {
              dueMillis = updatedCal.timeInMillis
            }
            pickingTimeForStart = null
          }
        ) {
          Text("確定")
        }
      },
      dismissButton = {
        TextButton(onClick = { pickingTimeForStart = null }) { Text("取消") }
      },
    )
  }
}

private fun mergeDateKeepTime(utcDateMillis: Long, originalLocalMillis: Long): Long {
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
