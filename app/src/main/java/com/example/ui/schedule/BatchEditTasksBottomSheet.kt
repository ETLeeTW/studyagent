package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskPriority
import com.example.ui.theme.StudySemanticColors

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
  onApply: (
    categoryKey: String?,
    priority: TaskPriority?,
    updateCourseName: Boolean,
    courseName: String,
    isCompleted: Boolean?,
    syncEnabled: Boolean?,
  ) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var selectedCategoryKey by remember { mutableStateOf<String?>(null) }
  var selectedPriority by remember { mutableStateOf<TaskPriority?>(null) }
  var updateCourseName by remember { mutableStateOf(false) }
  var courseNameInput by remember { mutableStateOf("") }
  var selectedCompleted by remember { mutableStateOf<Boolean?>(null) }
  var selectedSyncEnabled by remember { mutableStateOf<Boolean?>(null) }

  val hasAnyChange =
    selectedCategoryKey != null ||
      selectedPriority != null ||
      updateCourseName ||
      selectedCompleted != null ||
      selectedSyncEnabled != null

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
            modifier = Modifier.fillMaxWidth(),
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

        // 5. Local calendar sync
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
            selectedCategoryKey,
            selectedPriority,
            updateCourseName,
            courseNameInput,
            selectedCompleted,
            selectedSyncEnabled,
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
