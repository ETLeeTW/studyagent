package com.example.ui.schedule

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.domain.ChecklistItem
import com.example.domain.NotesChecklistCodec
import com.example.domain.ScheduleImportFormat
import com.example.domain.TaskConflictDetector
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.pomodoro.PomodoroNotificationHelper
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar
import java.util.TimeZone

private val REMINDER_OPTIONS: List<Pair<Int?, String>> =
  listOf(
    null to "無",
    0 to "準時",
    15 to "15分前",
    30 to "30分前",
    60 to "1小時前",
    1440 to "1天前",
  )

private enum class TaskCreateMode(val label: String) {
  MANUAL("單筆填寫"),
  BATCH_UPLOAD("CSV / JSON 上傳"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorBottomSheet(
  existingTask: StudyTaskEntity?,
  categories: List<TaskCategoryEntity>,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  defaultReminderMinutesBefore: Int?,
  courseSuggestions: List<String>,
  existingTasks: List<StudyTaskEntity> = emptyList(),
  initialBatchImport: Boolean = false,
  importState: ScheduleImportUiState = ScheduleImportUiState(),
  onImportInputChange: (String) -> Unit = {},
  onSelectImportFormat: (ScheduleImportFormat) -> Unit = {},
  onImportSyncChange: (Boolean) -> Unit = {},
  onPickScheduleFile: () -> Unit = {},
  onLoadSampleCsv: () -> Unit = {},
  onLoadSampleJson: () -> Unit = {},
  onConfirmBatchImport: () -> Unit = {},
  onOpenCategoryManager: () -> Unit = {},
  onDelete: (() -> Unit)? = null,
  onDismiss: () -> Unit,
  onSave: (
    title: String,
    courseName: String,
    categoryKey: String,
    priority: TaskPriority,
    notes: String,
    startMillis: Long,
    dueMillis: Long,
    syncEnabled: Boolean,
    reminderMinutesBefore: Int?,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val context = LocalContext.current
  val now = remember { System.currentTimeMillis() }
  val initialParsed = remember(existingTask) { NotesChecklistCodec.parse(existingTask?.notes.orEmpty()) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

  var createMode by
    remember(existingTask, initialBatchImport) {
      mutableStateOf(
        if (existingTask == null && initialBatchImport) TaskCreateMode.BATCH_UPLOAD
        else TaskCreateMode.MANUAL
      )
    }
  var title by remember(existingTask) { mutableStateOf(existingTask?.title ?: "") }
  var courseName by remember(existingTask) { mutableStateOf(existingTask?.courseName ?: "") }
  var categoryKey by remember(existingTask) {
    mutableStateOf(
      existingTask?.categoryKey
        ?: categories.firstOrNull()?.categoryKey
        ?: TaskCategory.KEY_HOMEWORK
    )
  }
  LaunchedEffect(categories) {
    if (categories.isNotEmpty() && categories.none { it.categoryKey == categoryKey }) {
      categoryKey = categories.first().categoryKey
    }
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
  var reminderMinutesBefore by remember(existingTask) {
    mutableStateOf(
      if (existingTask != null) existingTask.reminderMinutesBefore
      else defaultReminderMinutesBefore
    )
  }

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
        text = if (existingTask == null) "新增排程" else "編輯排程",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )

      if (existingTask == null) {
        ExpressiveConnectedSegmentedRow(
          items = TaskCreateMode.entries,
          selectedItem = createMode,
          onSelect = { createMode = it },
          labelOf = { it.label },
          tagOf = { _, modeItem -> "task_editor_tab_${modeItem.name.lowercase()}" },
        )
      }

      if (existingTask == null && createMode == TaskCreateMode.BATCH_UPLOAD) {
        ScheduleBatchUploadSection(
          importState = importState,
          existingTasks = existingTasks,
          categoriesByKey = categoriesByKey,
          onImportInputChange = onImportInputChange,
          onSelectImportFormat = onSelectImportFormat,
          onImportSyncChange = onImportSyncChange,
          onPickScheduleFile = onPickScheduleFile,
          onLoadSampleCsv = onLoadSampleCsv,
          onLoadSampleJson = onLoadSampleJson,
          onConfirmBatchImport = onConfirmBatchImport,
          onDismiss = onDismiss,
        )
      } else {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("標題") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("task_title_input"),
        )

        OutlinedTextField(
          value = courseName,
          onValueChange = { courseName = it },
          label = { Text("課程 / 地點") },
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("類型", style = MaterialTheme.typography.labelLarge)
          TextButton(
            onClick = onOpenCategoryManager,
            modifier = Modifier.testTag("editor_manage_categories_button"),
          ) {
            Icon(imageVector = Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("管理類型")
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          categories.forEach { item ->
            FilterChip(
              selected = categoryKey == item.categoryKey,
              onClick = { categoryKey = item.categoryKey },
              leadingIcon = {
                Box(
                  modifier =
                    Modifier.size(8.dp)
                      .clip(CircleShape)
                      .background(StudySemanticColors.categoryColor(item.colorHex))
                )
              },
              label = { Text(item.name) },
              modifier = Modifier.testTag("editor_category_${item.categoryKey.lowercase()}"),
            )
          }
        }

        PrioritySlider(
          selectedPriority = priority,
          onSelectPriority = { priority = it },
        )

        Text("時間", style = MaterialTheme.typography.labelLarge)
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
              Text("結束", style = MaterialTheme.typography.labelSmall)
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
          Text("待辦清單", style = MaterialTheme.typography.labelLarge)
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
            label = { Text("新增待辦") },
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
          label = { Text("備註") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("task_notes_input"),
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Default.NotificationsActive,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text("到期前提醒", style = MaterialTheme.typography.labelLarge)
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          REMINDER_OPTIONS.forEach { (minutesOffset, label) ->
            val tagKey = minutesOffset?.toString() ?: "none"
            FilterChip(
              selected = reminderMinutesBefore == minutesOffset,
              onClick = {
                reminderMinutesBefore = minutesOffset
                if (minutesOffset != null &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PomodoroNotificationHelper.hasNotificationPermission(context)
                ) {
                  notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
              },
              label = { Text(label) },
              modifier = Modifier.testTag("reminder_chip_$tagKey"),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "同步至本機日曆",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = syncEnabled,
                thumbContent = {
                  Icon(
                    imageVector = if (syncEnabled) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                  )
                },
            onCheckedChange = { syncEnabled = it },
            modifier = Modifier.testTag("task_sync_switch"),
          )
        }

        val currentEncodedNotes =
          remember(checklistItems.toList(), plainNotes) {
            NotesChecklistCodec.encode(checklistItems.toList(), plainNotes)
          }
        val draftEntity =
          remember(
            existingTask,
            title,
            courseName,
            categoryKey,
            priority,
            currentEncodedNotes,
            startMillis,
            dueMillis,
            syncEnabled,
            reminderMinutesBefore,
          ) {
            (existingTask
                ?: StudyTaskEntity(
                  title = title.trim(),
                  startTimeMillis = minOf(startMillis, dueMillis),
                  dueTimeMillis = maxOf(startMillis, dueMillis),
                ))
              .copy(
                title = title.trim(),
                courseName = courseName.trim(),
                categoryKey = categoryKey,
                priority = priority,
                notes = currentEncodedNotes.trim(),
                startTimeMillis = minOf(startMillis, dueMillis),
                dueTimeMillis = maxOf(startMillis, dueMillis),
                syncEnabled = syncEnabled,
                reminderMinutesBefore = reminderMinutesBefore,
              )
          }
        val exactDuplicates =
          remember(draftEntity, existingTasks) {
            if (draftEntity.title.isBlank()) emptyList()
            else
              TaskConflictDetector.findExactDuplicatesForCandidate(
                candidate = draftEntity,
                excludeTaskId = existingTask?.id,
                existingTasks = existingTasks,
              )
          }
        val timeConflicts =
          remember(startMillis, dueMillis, existingTask?.id, existingTasks) {
            TaskConflictDetector.findTimeConflictsForCandidate(
              startTimeMillis = startMillis,
              dueTimeMillis = dueMillis,
              excludeTaskId = existingTask?.id,
              existingTasks = existingTasks,
            )
          }

        if (exactDuplicates.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth().testTag("task_duplicate_warning_card"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = "重複排程警告",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  if (existingTask == null) "已存在完全相同的排程，儲存時會自動防止重複新增。"
                  else "與現有排程內容完全相同，儲存後會自動合併保留一筆。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        } else if (timeConflicts.isNotEmpty()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.fillMaxWidth().testTag("task_conflict_warning_card"),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.WarningAmber,
                  contentDescription = "時段衝突警告",
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "與 ${timeConflicts.size} 項未完成排程時段重疊",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
              }
              timeConflicts.take(2).forEach { conflict ->
                Text(
                  text =
                    "• ${conflict.title}（${StudyFormatters.formatTimeOnly(conflict.startTimeMillis)}-${StudyFormatters.formatTimeOnly(conflict.dueTimeMillis)}）",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (existingTask != null && onDelete != null) {
            IconButton(
              onClick = onDelete,
              modifier = Modifier.testTag("editor_delete_task_button"),
            ) {
              Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "移除此排程",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
          OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
            Text("取消")
          }
          Button(
            onClick = {
              addPendingChecklistItem()
              val encodedNotes = NotesChecklistCodec.encode(checklistItems.toList(), plainNotes)
              onSave(
                title,
                courseName,
                categoryKey,
                priority,
                encodedNotes,
                startMillis,
                dueMillis,
                syncEnabled,
                reminderMinutesBefore,
              )
            },
            enabled = title.isNotBlank(),
            modifier = Modifier.weight(1f).testTag("save_task_button"),
          ) {
            Text("儲存")
          }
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

@Composable
private fun ScheduleBatchUploadSection(
  importState: ScheduleImportUiState,
  existingTasks: List<StudyTaskEntity>,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  onImportInputChange: (String) -> Unit,
  onSelectImportFormat: (ScheduleImportFormat) -> Unit,
  onImportSyncChange: (Boolean) -> Unit,
  onPickScheduleFile: () -> Unit,
  onLoadSampleCsv: () -> Unit,
  onLoadSampleJson: () -> Unit,
  onConfirmBatchImport: () -> Unit,
  onDismiss: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      text = "支援 CSV 與 JSON 格式檔案或直接貼上內容",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalButton(
        onClick = onPickScheduleFile,
        modifier = Modifier.weight(1f).testTag("pick_schedule_file_button"),
      ) {
        Icon(imageVector = Icons.Default.UploadFile, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text("選擇檔案")
      }
      TextButton(
        onClick = onLoadSampleCsv,
        modifier = Modifier.testTag("schedule_sample_csv_button"),
      ) {
        Text("CSV 範例")
      }
      TextButton(
        onClick = onLoadSampleJson,
        modifier = Modifier.testTag("schedule_sample_json_button"),
      ) {
        Text("JSON 範例")
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ScheduleImportFormat.entries.forEach { fmt ->
        FilterChip(
          selected = importState.selectedFormat == fmt,
          onClick = { onSelectImportFormat(fmt) },
          label = { Text(fmt.label) },
          modifier = Modifier.testTag("import_format_${fmt.name.lowercase()}"),
        )
      }
    }

    if (!importState.fileMessage.isNullOrBlank()) {
      Text(
        text = importState.fileMessage,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    OutlinedTextField(
      value = importState.rawInput,
      onValueChange = onImportInputChange,
      label = { Text("CSV / JSON 內容") },
      minLines = 5,
      maxLines = 8,
      modifier = Modifier.fillMaxWidth().testTag("schedule_batch_input"),
    )

    val preview = importState.preview
    val importAnalysis =
      remember(preview, importState.syncEnabled, existingTasks) {
        preview?.let { p ->
          val normalizedCandidates = p.tasks.map { it.copy(syncEnabled = importState.syncEnabled) }
          TaskConflictDetector.analyzeBatchImport(normalizedCandidates, existingTasks)
        }
      }
    if (preview != null) {
      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth().testTag("schedule_batch_preview_card"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          val uniqueCount = importAnalysis?.uniqueTasks?.size ?: preview.tasks.size
          Text(
            text = "預覽（${preview.detectedFormat.label}）· 可匯入 $uniqueCount / ${preview.tasks.size} 筆",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          if ((importAnalysis?.duplicateCount ?: 0) > 0) {
            Text(
              text = "• 已偵測並自動略過 ${importAnalysis?.duplicateCount} 筆完全重複排程",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.error,
              modifier = Modifier.testTag("import_duplicate_notice"),
            )
          }
          if ((importAnalysis?.conflictCount ?: 0) > 0) {
            Text(
              text = "• 偵測到 ${importAnalysis?.conflictCount} 筆時段衝突（仍可匯入）",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.tertiary,
              modifier = Modifier.testTag("import_conflict_notice"),
            )
            importAnalysis?.conflictSummaries?.take(2)?.forEach { line ->
              Text(
                text = "  - $line",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          preview.errors.take(3).forEach { err ->
            Text(
              text = "• $err",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
          if (preview.errors.size > 3) {
            Text(
              text = "…另有 ${preview.errors.size - 3} 筆錯誤",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          preview.tasks.take(5).forEachIndexed { idx, task ->
            val catLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
            val isDup = importAnalysis?.duplicateIndices?.contains(idx) == true
            val isConflict = importAnalysis?.conflictIndices?.contains(idx) == true
            val statusPrefix =
              when {
                isDup -> "[重複略過] "
                isConflict -> "[時段衝突] "
                else -> ""
              }
            Text(
              text =
                "$statusPrefix[$catLabel] ${task.title} · ${StudyFormatters.formatDateTime(task.startTimeMillis)}",
              style = MaterialTheme.typography.bodyMedium,
              color =
                when {
                  isDup -> MaterialTheme.colorScheme.error
                  isConflict -> MaterialTheme.colorScheme.tertiary
                  else -> MaterialTheme.colorScheme.onSurface
                },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (preview.tasks.size > 5) {
            Text(
              text = "…還有 ${preview.tasks.size - 5} 筆",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "同步至本機日曆",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.weight(1f),
      )
      Switch(
        checked = importState.syncEnabled,
                thumbContent = {
                  Icon(
                    imageVector = if (importState.syncEnabled) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                  )
                },
        onCheckedChange = onImportSyncChange,
        modifier = Modifier.testTag("import_sync_switch"),
      )
    }

    val validCount = importAnalysis?.uniqueTasks?.size ?: preview?.tasks?.size ?: 0
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
        Text("取消")
      }
      Button(
        onClick = onConfirmBatchImport,
        enabled = validCount > 0,
        modifier = Modifier.weight(1f).testTag("confirm_schedule_import_button"),
      ) {
        Text(if (validCount > 0) "匯入（$validCount）" else "匯入")
      }
    }
  }
}

@Composable
private fun PrioritySlider(
  selectedPriority: TaskPriority,
  onSelectPriority: (TaskPriority) -> Unit,
) {
  val orderedPriorities = remember {
    listOf(TaskPriority.LOW, TaskPriority.MEDIUM, TaskPriority.HIGH)
  }
  val selectedIndex = orderedPriorities.indexOf(selectedPriority).coerceAtLeast(0)
  val activeColor by
    animateColorAsState(
      targetValue = StudySemanticColors.priorityColor(selectedPriority, LocalIsDarkTheme.current),
      animationSpec = ExpressiveMotion.effectsSpring(),
      label = "priority_slider_color",
    )

  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("優先順序", style = MaterialTheme.typography.labelLarge)
    }

    Slider(
      value = selectedIndex.toFloat(),
      onValueChange = { rawValue ->
        val snapped = rawValue.roundToInt().coerceIn(0, orderedPriorities.lastIndex)
        val targetPriority = orderedPriorities[snapped]
        if (targetPriority != selectedPriority) {
          onSelectPriority(targetPriority)
        }
      },
      valueRange = 0f..2f,
      steps = 1,
      colors =
        SliderDefaults.colors(
          thumbColor = activeColor,
          activeTrackColor = activeColor,
          inactiveTrackColor = activeColor.copy(alpha = 0.24f),
          activeTickColor = Color.White.copy(alpha = 0.85f),
          inactiveTickColor = activeColor.copy(alpha = 0.55f),
        ),
      modifier = Modifier.fillMaxWidth().testTag("priority_slider"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      orderedPriorities.forEach { item ->
        val isSelected = item == selectedPriority
        val labelColor by
          animateColorAsState(
            targetValue =
              if (isSelected) StudySemanticColors.priorityColor(item, LocalIsDarkTheme.current)
              else MaterialTheme.colorScheme.onSurfaceVariant,
            animationSpec = ExpressiveMotion.effectsSpring(),
            label = "priority_label_${item.name}",
          )

        Box(
          modifier =
            Modifier.weight(1f)
              .defaultMinSize(minHeight = 48.dp)
              .clip(RoundedCornerShape(8.dp))
              .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = { onSelectPriority(item) },
              )
              .testTag("priority_slider_${item.name.lowercase()}"),
          contentAlignment =
            when (item) {
              TaskPriority.LOW -> Alignment.CenterStart
              TaskPriority.MEDIUM -> Alignment.Center
              TaskPriority.HIGH -> Alignment.CenterEnd
            },
        ) {
          Text(
            text = item.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = labelColor,
            modifier = Modifier.padding(horizontal = 4.dp),
          )
        }
      }
    }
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
