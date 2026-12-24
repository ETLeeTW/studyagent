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
import com.example.data.local.TaskTemplateEntity
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.domain.ChecklistItem
import com.example.domain.NotesChecklistCodec
import com.example.domain.ScheduleImportFormat
import com.example.domain.SpacedRepetitionPreset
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
  prefillCourseName: String? = null,
  prefillStartMillis: Long? = null,
  prefillDueMillis: Long? = null,
  initialBatchImport: Boolean = false,
  templates: List<TaskTemplateEntity> = emptyList(),
  onSaveAsTemplate: (
    name: String,
    defaultTitle: String,
    courseName: String,
    categoryKey: String,
    priority: TaskPriority,
    recurrenceRule: TaskRecurrence,
    estimatedPomodoros: Int,
    defaultDurationMinutes: Int,
    notes: String,
  ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
  onDeleteTemplate: (Long) -> Unit = {},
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
    recurrenceRule: TaskRecurrence,
    estimatedPomodoros: Int,
    spacedRepetitionPreset: SpacedRepetitionPreset?,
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
  var courseName by remember(existingTask, prefillCourseName) {
    mutableStateOf(existingTask?.courseName ?: prefillCourseName.orEmpty())
  }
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

  var startMillis by remember(existingTask, prefillStartMillis) {
    mutableLongStateOf(existingTask?.startTimeMillis ?: prefillStartMillis ?: (now + 60 * 60 * 1000L))
  }
  var dueMillis by remember(existingTask, prefillDueMillis) {
    mutableLongStateOf(existingTask?.dueTimeMillis ?: prefillDueMillis ?: (now + 2 * 60 * 60 * 1000L))
  }
  var syncEnabled by remember(existingTask) { mutableStateOf(existingTask?.syncEnabled ?: true) }
  var reminderMinutesBefore by remember(existingTask) {
    mutableStateOf(
      if (existingTask != null) existingTask.reminderMinutesBefore
      else defaultReminderMinutesBefore
    )
  }
  var recurrenceRule by remember(existingTask) {
    mutableStateOf(existingTask?.recurrenceRule ?: TaskRecurrence.NONE)
  }
  var estimatedPomodoros by remember(existingTask) {
    mutableIntStateOf(existingTask?.estimatedPomodoros ?: 0)
  }
  var spacedRepetitionPreset by remember(existingTask) {
    mutableStateOf<SpacedRepetitionPreset?>(null)
  }

  var pickingStart by remember { mutableStateOf<Boolean?>(null) }
  var pickingTimeForStart by remember { mutableStateOf<Boolean?>(null) }
  var showTemplateLibraryDialog by remember { mutableStateOf(false) }
  var showSaveTemplateDialog by remember { mutableStateOf(false) }
  var customTemplateName by remember { mutableStateOf("") }

  fun applyTemplate(tpl: TaskTemplateEntity) {
    title = tpl.defaultTitle
    if (tpl.courseName.isNotBlank()) {
      courseName = tpl.courseName
    }
    if (categories.any { it.categoryKey == tpl.categoryKey }) {
      categoryKey = tpl.categoryKey
    }
    priority = tpl.priority
    recurrenceRule = tpl.recurrenceRule
    estimatedPomodoros = tpl.estimatedPomodoros
    dueMillis = startMillis + (tpl.defaultDurationMinutes.coerceIn(15, 720) * 60_000L)
    val parsedTpl = NotesChecklistCodec.parse(tpl.notes)
    checklistItems.clear()
    checklistItems.addAll(parsedTpl.checklist)
    nextChecklistSeq = parsedTpl.checklist.size
    plainNotes = parsedTpl.plainNotes
  }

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
        if (templates.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("快速套用範本", style = MaterialTheme.typography.labelLarge)
              TextButton(
                onClick = { showTemplateLibraryDialog = true },
                modifier = Modifier.testTag("open_template_library_button"),
              ) {
                Text("全部範本（${templates.size}）")
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              templates.take(6).forEach { tpl ->
                AssistChip(
                  onClick = { applyTemplate(tpl) },
                  label = {
                    Text(
                      text = tpl.name,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  modifier = Modifier.testTag("apply_template_chip_${tpl.id}"),
                )
              }
            }
          }
        }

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

        Text("重複週期（完成後自動建立下一次）", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TaskRecurrence.entries.forEach { rule ->
            FilterChip(
              selected = recurrenceRule == rule,
              onClick = { recurrenceRule = rule },
              label = { Text(rule.label) },
              modifier = Modifier.testTag("task_recurrence_${rule.name.lowercase()}"),
            )
          }
        }

        Text("預估番茄鐘數", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(0, 1, 2, 3, 4, 6, 8).forEach { count ->
            FilterChip(
              selected = estimatedPomodoros == count,
              onClick = { estimatedPomodoros = count },
              label = { Text(if (count == 0) "未設定" else "$count 顆") },
              modifier = Modifier.testTag("task_est_pomodoro_$count"),
            )
          }
        }

        Text("艾賓浩斯間隔複習排程（儲存時自動產生）", style = MaterialTheme.typography.labelLarge)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = spacedRepetitionPreset == null,
            onClick = { spacedRepetitionPreset = null },
            label = { Text("不建立") },
            modifier = Modifier.testTag("task_spaced_rep_none"),
          )
          SpacedRepetitionPreset.entries.forEach { preset ->
            FilterChip(
              selected = spacedRepetitionPreset == preset,
              onClick = { spacedRepetitionPreset = preset },
              label = { Text(preset.shortLabel) },
              modifier = Modifier.testTag("task_spaced_rep_${preset.name.lowercase()}"),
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
            recurrenceRule,
            estimatedPomodoros,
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
                recurrenceRule = recurrenceRule,
                estimatedPomodoros = estimatedPomodoros,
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

        if (title.isNotBlank()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(
              onClick = {
                customTemplateName = title.trim()
                showSaveTemplateDialog = true
              },
              modifier = Modifier.testTag("save_as_template_button"),
            ) {
              Text("將目前內容存為自訂範本")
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
                recurrenceRule,
                estimatedPomodoros,
                spacedRepetitionPreset,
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

  if (showTemplateLibraryDialog) {
    AlertDialog(
      onDismissRequest = { showTemplateLibraryDialog = false },
      title = { Text("排程範本庫") },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          templates.forEach { tpl ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = tpl.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                  )
                  if (tpl.description.isNotBlank()) {
                    Text(
                      text = tpl.description,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  val meta =
                    buildList {
                      if (tpl.recurrenceRule != TaskRecurrence.NONE) add(tpl.recurrenceRule.label)
                      if (tpl.estimatedPomodoros > 0) add("預估 ${tpl.estimatedPomodoros} 顆番茄")
                      add("${tpl.defaultDurationMinutes} 分鐘")
                    }.joinToString(" · ")
                  Text(
                    text = meta,
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
                if (!tpl.isBuiltIn) {
                  IconButton(
                    onClick = { onDeleteTemplate(tpl.id) },
                    modifier = Modifier.testTag("delete_template_${tpl.id}"),
                  ) {
                    Icon(
                      imageVector = Icons.Default.DeleteOutline,
                      contentDescription = "刪除範本",
                      tint = MaterialTheme.colorScheme.error,
                    )
                  }
                }
                FilledTonalButton(
                  onClick = {
                    applyTemplate(tpl)
                    showTemplateLibraryDialog = false
                  },
                  modifier = Modifier.testTag("library_apply_template_${tpl.id}"),
                ) {
                  Text("套用")
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showTemplateLibraryDialog = false }) { Text("關閉") }
      },
    )
  }

  if (showSaveTemplateDialog) {
    AlertDialog(
      onDismissRequest = { showSaveTemplateDialog = false },
      title = { Text("儲存為自訂範本") },
      text = {
        OutlinedTextField(
          value = customTemplateName,
          onValueChange = { customTemplateName = it },
          label = { Text("範本名稱") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("custom_template_name_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            addPendingChecklistItem()
            val encodedNotes = NotesChecklistCodec.encode(checklistItems.toList(), plainNotes)
            val durationMin =
              ((dueMillis - startMillis) / 60_000L).toInt().coerceIn(15, 720)
            onSaveAsTemplate(
              customTemplateName.trim(),
              title.trim(),
              courseName.trim(),
              categoryKey,
              priority,
              recurrenceRule,
              estimatedPomodoros,
              durationMin,
              encodedNotes,
            )
            showSaveTemplateDialog = false
          },
          enabled = customTemplateName.isNotBlank(),
          modifier = Modifier.testTag("confirm_save_template_button"),
        ) {
          Text("儲存範本")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSaveTemplateDialog = false }) { Text("取消") }
      },
    )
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

