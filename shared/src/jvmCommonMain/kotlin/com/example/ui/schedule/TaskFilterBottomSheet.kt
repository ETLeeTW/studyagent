package com.example.ui.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskPriority
import com.example.platform.LocalPlatformCapabilities
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StudySemanticColors

@Composable
fun ScheduleSearchAndFilterBar(
  filterState: ScheduleFilterState,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  onSearchQueryChange: (String) -> Unit,
  onOpenFilterSheet: () -> Unit,
  onRemoveCategory: (String) -> Unit,
  onRemovePriority: (TaskPriority) -> Unit,
  onClearStatus: () -> Unit,
  onClearDueDate: () -> Unit,
  onRemoveCourse: (String) -> Unit,
  onClearSync: () -> Unit,
  onClearSort: () -> Unit,
  onResetAllFilters: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeCount = filterState.activeFilterCount

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedTextField(
        value = filterState.searchQuery,
        onValueChange = onSearchQueryChange,
        placeholder = {
          Text(
            text = "搜尋排程…",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        trailingIcon = {
          if (filterState.searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { onSearchQueryChange("") },
              modifier = Modifier.testTag("clear_schedule_search_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "清除搜尋文字",
              )
            }
          }
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.weight(1f).testTag("schedule_search_input"),
      )

      BadgedBox(
        badge = {
          if (activeCount > 0) {
            Badge(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.testTag("schedule_filter_badge"),
            ) {
              Text(activeCount.toString())
            }
          }
        },
      ) {
        FilledTonalIconButton(
          onClick = onOpenFilterSheet,
          shape = RoundedCornerShape(16.dp),
          colors =
            if (activeCount > 0) {
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            } else {
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
          modifier = Modifier.size(52.dp).testTag("open_schedule_filter_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = "開啟篩選與排序條件",
          )
        }
      }
    }

    if (activeCount > 0) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("active_filter_chips_row"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (filterState.statusFilter != TaskStatusFilter.ALL) {
          RemovableFilterTag(label = filterState.statusFilter.label, onRemove = onClearStatus)
        }
        filterState.selectedCategories.forEach { categoryKey ->
          val label = TaskCategoryEntity.resolveName(categoryKey, categoriesByKey)
          RemovableFilterTag(label = label, onRemove = { onRemoveCategory(categoryKey) })
        }
        filterState.selectedPriorities.forEach { priority ->
          RemovableFilterTag(
            label = priority.label,
            onRemove = { onRemovePriority(priority) },
          )
        }
        if (filterState.dueDateFilter != TaskDueDateFilter.ALL) {
          RemovableFilterTag(label = filterState.dueDateFilter.label, onRemove = onClearDueDate)
        }
        filterState.selectedCourses.forEach { course ->
          RemovableFilterTag(label = course, onRemove = { onRemoveCourse(course) })
        }
        if (filterState.syncFilter != TaskSyncFilter.ALL) {
          RemovableFilterTag(label = filterState.syncFilter.label, onRemove = onClearSync)
        }
        if (filterState.sortOption != TaskSortOption.DUE_SOONEST) {
          RemovableFilterTag(
            label = filterState.sortOption.label,
            onRemove = onClearSort,
          )
        }
        TextButton(
          onClick = onResetAllFilters,
          modifier = Modifier.testTag("quick_reset_filters_button"),
        ) {
          Text("重設")
        }
      }
    }
  }
}

@Composable
private fun RemovableFilterTag(label: String, onRemove: () -> Unit) {
  InputChip(
    selected = true,
    onClick = onRemove,
    label = { Text(text = label, maxLines = 1) },
    trailingIcon = {
      Icon(
        imageVector = Icons.Default.Close,
        contentDescription = "移除篩選：$label",
        modifier = Modifier.size(16.dp),
      )
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskFilterBottomSheet(
  filterState: ScheduleFilterState,
  categories: List<TaskCategoryEntity>,
  availableCourses: List<String>,
  matchingCount: Int,
  onToggleCategory: (String) -> Unit,
  onOpenCategoryManager: () -> Unit,
  onTogglePriority: (TaskPriority) -> Unit,
  onSelectStatus: (TaskStatusFilter) -> Unit,
  onSelectDueDate: (TaskDueDateFilter) -> Unit,
  onToggleCourse: (String) -> Unit,
  onSelectSync: (TaskSyncFilter) -> Unit,
  onSelectSort: (TaskSortOption) -> Unit,
  onResetFilters: () -> Unit,
  onScanDuplicates: (() -> Unit)? = null,
  onDismiss: () -> Unit,
) {
  val capabilities = LocalPlatformCapabilities.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .padding(bottom = 20.dp)
          .testTag("schedule_filter_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "篩選與排序",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "$matchingCount 筆結果",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        TextButton(
          onClick = onResetFilters,
          enabled = filterState.activeFilterCount > 0,
          modifier = Modifier.testTag("reset_schedule_filters_button"),
        ) {
          Text("重設")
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
        FilterSection(title = "狀態") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            TaskStatusFilter.entries.forEach { status ->
              FilterChip(
                selected = filterState.statusFilter == status,
                onClick = { onSelectStatus(status) },
                label = { Text(status.label) },
                modifier = Modifier.testTag("filter_status_${status.name.lowercase()}"),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "類型",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            TextButton(
              onClick = onOpenCategoryManager,
              modifier = Modifier.testTag("open_category_manager_from_filter_button"),
            ) {
              Text("管理類型")
            }
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            categories.forEach { category ->
              FilterChip(
                selected = category.categoryKey in filterState.selectedCategories,
                onClick = { onToggleCategory(category.categoryKey) },
                leadingIcon = {
                  Box(
                    modifier =
                      Modifier.size(8.dp)
                        .clip(CircleShape)
                        .background(StudySemanticColors.categoryColor(category.colorHex))
                  )
                },
                label = { Text(category.name) },
                modifier = Modifier.testTag("filter_category_${category.categoryKey.lowercase()}"),
              )
            }
          }
        }

        FilterSection(title = "優先順序") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            TaskPriority.entries.forEach { priority ->
              FilterChip(
                selected = priority in filterState.selectedPriorities,
                onClick = { onTogglePriority(priority) },
                leadingIcon = {
                  Box(
                    modifier =
                      Modifier.size(8.dp)
                        .clip(CircleShape)
                        .background(StudySemanticColors.priorityColor(priority, LocalIsDarkTheme.current))
                  )
                },
                label = { Text(priority.label) },
                modifier = Modifier.testTag("filter_priority_${priority.name.lowercase()}"),
              )
            }
          }
        }

        FilterSection(title = "到期範圍") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            TaskDueDateFilter.entries.forEach { range ->
              FilterChip(
                selected = filterState.dueDateFilter == range,
                onClick = { onSelectDueDate(range) },
                label = { Text(range.label) },
                modifier = Modifier.testTag("filter_due_${range.name.lowercase()}"),
              )
            }
          }
        }

        if (availableCourses.isNotEmpty()) {
          FilterSection(title = "課程") {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              availableCourses.forEach { course ->
                val normalizedLabel =
                  course.trim()
                    .replace('(', '（')
                    .replace(')', '）')
                    .replace(Regex("\\s+（"), "（")
                FilterChip(
                  selected = course in filterState.selectedCourses,
                  onClick = { onToggleCourse(course) },
                  label = { Text(normalizedLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  modifier = Modifier.testTag("filter_course_$course"),
                )
              }
            }
          }
        }

        if (capabilities.supportsDeviceCalendarSync) {
          FilterSection(title = "日曆同步") {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              TaskSyncFilter.entries.forEach { sync ->
                FilterChip(
                  selected = filterState.syncFilter == sync,
                  onClick = { onSelectSync(sync) },
                  label = { Text(sync.label) },
                  modifier = Modifier.testTag("filter_sync_${sync.name.lowercase()}"),
                )
              }
            }
          }
        }

        FilterSection(title = "排序") {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            TaskSortOption.entries.forEach { sort ->
              FilterChip(
                selected = filterState.sortOption == sort,
                onClick = { onSelectSort(sort) },
                label = { Text(sort.label) },
                modifier = Modifier.testTag("sort_option_${sort.name.lowercase()}"),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
      }

      Button(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().testTag("apply_schedule_filters_button"),
      ) {
        Text("查看結果（$matchingCount）")
      }
    }
  }
}

@Composable
private fun FilterSection(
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
