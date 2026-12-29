package com.example.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.model.TaskCategory
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryManagerBottomSheet(
  categories: List<TaskCategoryEntity>,
  activeTasks: List<StudyTaskEntity>,
  onCreateCategory: (name: String, colorHex: Long) -> Unit,
  onUpdateCategory: (categoryKey: String, name: String, colorHex: Long) -> Unit,
  onDeleteCategory: (categoryKey: String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var editingKey by remember { mutableStateOf<String?>(null) }
  var nameInput by remember { mutableStateOf("") }
  var selectedColorHex by remember {
    mutableLongStateOf(StudySemanticColors.categoryPalette.first().colorHex)
  }
  var confirmingDeleteKey by remember { mutableStateOf<String?>(null) }

  val listState = androidx.compose.foundation.lazy.rememberLazyListState()
  val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

  val taskCountsByKey =
    remember(activeTasks) { activeTasks.groupingBy { it.categoryKey }.eachCount() }

  val trimmedName = nameInput.trim()
  val isDuplicateName =
    trimmedName.isNotEmpty() &&
      categories.any {
        it.name.trim().equals(trimmedName, ignoreCase = true) && it.categoryKey != editingKey
      }
  val canSave = trimmedName.isNotEmpty() && !isDuplicateName

  fun resetForm() {
    editingKey = null
    nameInput = ""
    selectedColorHex = StudySemanticColors.categoryPalette.first().colorHex
  }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp)
          .testTag("category_manager_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "管理排程類型",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("close_category_manager_button"),
        ) {
          Text("完成")
        }
      }

      LazyColumn(
        state = listState,
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(min = 160.dp, max = 560.dp)
            .testTag("category_list_lazy_column"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item(key = "category_form") {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = if (editingKey == null) "新增類型" else "編輯類型",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                  value = nameInput,
                  onValueChange = { if (it.length <= 20) nameInput = it },
                  label = { Text("類型名稱") },
                  singleLine = true,
                  isError = isDuplicateName,
                  supportingText =
                    if (isDuplicateName) {
                      { Text("此類型名稱已存在") }
                    } else null,
                  modifier = Modifier.fillMaxWidth().testTag("category_name_input"),
                )

                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  StudySemanticColors.categoryPalette.forEachIndexed { idx, option ->
                    val isSelected = selectedColorHex == option.colorHex
                    Box(
                      modifier =
                        Modifier.minimumInteractiveComponentSize()
                          .size(36.dp)
                          .clip(CircleShape)
                          .background(Color(option.colorHex))
                          .then(
                            if (isSelected) {
                              Modifier.border(
                                width = 2.5.dp,
                                color = MaterialTheme.colorScheme.onSurface,
                                shape = CircleShape,
                              )
                            } else Modifier
                          )
                          .clickable(role = Role.RadioButton) { selectedColorHex = option.colorHex }
                          .testTag("category_color_swatch_$idx"),
                      contentAlignment = Alignment.Center,
                    ) {
                      if (isSelected) {
                        Icon(
                          imageVector = Icons.Default.Check,
                          contentDescription = "已選擇${option.name}",
                          tint = Color.White,
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    }
                  }
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (editingKey != null) {
                    OutlinedButton(
                      onClick = ::resetForm,
                      modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("category_cancel_edit_button"),
                    ) {
                      Text("取消")
                    }
                  }
                  Button(
                    onClick = {
                      val targetKey = editingKey
                      if (targetKey == null) {
                        onCreateCategory(trimmedName, selectedColorHex)
                      } else {
                        onUpdateCategory(targetKey, trimmedName, selectedColorHex)
                      }
                      resetForm()
                    },
                    enabled = canSave,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("category_save_button"),
                  ) {
                    if (editingKey == null) {
                      Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("新增類型")
                    } else {
                      Text("儲存變更")
                    }
                  }
                }
              }
            }
            HorizontalDivider()
          }
        }

        items(categories, key = { it.categoryKey }) { category ->
          val catColor = StudySemanticColors.categoryColor(category.colorHex)
          val usageCount = taskCountsByKey[category.categoryKey] ?: 0
          val isFallbackOther = category.categoryKey == TaskCategory.KEY_OTHER
          val isConfirmingDelete = confirmingDeleteKey == category.categoryKey
          val blockedReason =
            when {
              isFallbackOther && usageCount > 0 -> "仍有 $usageCount 筆排程使用，無法刪除「其他」"
              categories.size <= 1 -> "至少保留一個類型"
              else -> null
            }

          Surface(
            shape = MaterialTheme.shapes.medium,
            color =
              if (editingKey == category.categoryKey) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth().testTag("category_row_${category.categoryKey}"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(16.dp)
                      .clip(CircleShape)
                      .background(catColor)
                )
                Column(modifier = Modifier.weight(1f)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = category.name,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (isFallbackOther) {
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                      ) {
                        Text(
                          text = "預設",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSecondaryContainer,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                  }
                  Text(
                    text = "$usageCount 筆排程",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                IconButton(
                  onClick = {
                    confirmingDeleteKey = null
                    editingKey = category.categoryKey
                    nameInput = category.name
                    selectedColorHex = category.colorHex
                    coroutineScope.launch { listState.animateScrollToItem(0) }
                  },
                  modifier = Modifier.testTag("edit_category_${category.categoryKey}"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "編輯類型 ${category.name}",
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }

                IconButton(
                  onClick = {
                    confirmingDeleteKey =
                      if (confirmingDeleteKey == category.categoryKey) null
                      else category.categoryKey
                  },
                  enabled = blockedReason == null,
                  modifier = Modifier.testTag("delete_category_${category.categoryKey}"),
                ) {
                  Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "刪除類型 ${category.name}",
                    tint =
                      if (blockedReason == null) MaterialTheme.colorScheme.onSurfaceVariant
                      else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                  )
                }
              }

              if (blockedReason != null && isFallbackOther && usageCount > 0) {
                Text(
                  text = blockedReason,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              if (isConfirmingDelete && blockedReason == null) {
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text =
                        if (!isFallbackOther && usageCount > 0) {
                          "刪除後 $usageCount 筆排程將歸類回「其他」"
                        } else {
                          "確定刪除「${category.name}」？"
                        },
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onErrorContainer,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { confirmingDeleteKey = null }) {
                      Text("取消")
                    }
                    Button(
                      onClick = {
                        if (editingKey == category.categoryKey) {
                          resetForm()
                        }
                        confirmingDeleteKey = null
                        onDeleteCategory(category.categoryKey)
                      },
                      colors =
                        ButtonDefaults.buttonColors(
                          containerColor = MaterialTheme.colorScheme.error
                        ),
                      modifier = Modifier.testTag("confirm_delete_category_${category.categoryKey}"),
                    ) {
                      Text("刪除")
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
