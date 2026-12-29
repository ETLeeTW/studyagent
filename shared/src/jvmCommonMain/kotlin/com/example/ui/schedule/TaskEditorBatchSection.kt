package com.example.ui.schedule

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskPriority
import com.example.domain.ScheduleImportFormat
import com.example.domain.TaskConflictDetector
import com.example.platform.LocalPlatformCapabilities
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

@Composable
internal fun ScheduleBatchUploadSection(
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
  val capabilities = LocalPlatformCapabilities.current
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

    if (capabilities.supportsDeviceCalendarSync) {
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
internal fun PrioritySlider(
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

internal fun mergeDateKeepTime(utcDateMillis: Long, originalLocalMillis: Long): Long {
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
