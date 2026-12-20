package com.example.ui.schedule

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.domain.NotesChecklistCodec
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveFloatingToolbar
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(
  viewModel: ScheduleViewModel,
  onStartPomodoroForTask: (Long) -> Unit,
  onNavigateToSync: () -> Unit,
  onNavigateToAnalytics: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val importState by viewModel.importState.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  var showTaskSheet by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<StudyTaskEntity?>(null) }
  var showCalendarFilterSheet by remember { mutableStateOf(false) }
  var showFilterSheet by remember { mutableStateOf(false) }
  var showCategoryManagerSheet by remember { mutableStateOf(false) }

  val scheduleFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.readScheduleFileFromUri(context, uri)
      }
    }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.refreshPermissions()
      if (it[Manifest.permission.READ_CALENDAR] == true &&
        it[Manifest.permission.WRITE_CALENDAR] == true
      ) {
        if (uiState.viewMode != ScheduleViewMode.CALENDAR &&
          uiState.syncPreferences.selectedCalendarId != null
        ) {
          viewModel.syncNow()
        }
      }
    }

  LaunchedEffect(snackbarMessage) {
    snackbarMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearSnackbar()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "學習時程",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = StudyFormatters.formatDateOnly(System.currentTimeMillis()),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        },
        actions = {
          IconButton(
            onClick = onNavigateToAnalytics,
            modifier = Modifier.testTag("open_analytics_shortcut"),
          ) {
            Icon(
              imageVector = Icons.Default.BarChart,
              contentDescription = "查看學習統計圖表",
            )
          }
          IconButton(
            onClick = { viewModel.toggleShowCompleted() },
            modifier = Modifier.testTag("toggle_completed_button"),
          ) {
            Icon(
              imageVector =
                if (uiState.showCompleted) Icons.Default.Visibility else Icons.Default.VisibilityOff,
              contentDescription = if (uiState.showCompleted) "隱藏已完成任務" else "顯示已完成任務",
            )
          }
          IconButton(
            onClick = {
              if (!uiState.hasCalendarPermissions) {
                permissionLauncher.launch(
                  arrayOf(
                    Manifest.permission.READ_CALENDAR,
                    Manifest.permission.WRITE_CALENDAR,
                  )
                )
              } else if (uiState.syncPreferences.selectedCalendarId == null) {
                onNavigateToSync()
              } else {
                viewModel.syncNow()
              }
            },
            modifier = Modifier.testTag("quick_sync_button"),
          ) {
            if (uiState.isSyncing) {
              ExpressiveMorphingLoader(size = 22.dp)
            } else {
              Icon(
                imageVector = Icons.Default.Sync,
                contentDescription = "立即雙向同步本機日曆",
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
    floatingActionButton = {
      ExpressiveFloatingToolbar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
      ) {
        IconButton(
          onClick = onNavigateToAnalytics,
          modifier = Modifier.testTag("toolbar_analytics_button"),
        ) {
          Icon(
            imageVector = Icons.Default.BarChart,
            contentDescription = "查看統計圖表",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Button(
          onClick = {
            editingTask = null
            showTaskSheet = true
          },
          shape = RoundedCornerShape(24.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
          modifier = Modifier.testTag("add_task_fab"),
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("新增排程")
        }
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      ExpressiveConnectedSegmentedRow(
        items = ScheduleViewMode.entries,
        selectedItem = uiState.viewMode,
        onSelect = viewModel::setViewMode,
        labelOf = { it.label },
        tagOf = { _, mode -> "schedule_view_${mode.name.lowercase()}" },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
      )

      AnimatedContent(
        targetState = uiState.viewMode,
        transitionSpec = {
          (fadeIn(animationSpec = tween(220)) +
            slideInVertically(animationSpec = ExpressiveMotion.spatialSpring()) { it / 18 })
            .togetherWith(fadeOut(animationSpec = tween(150)))
        },
        label = "schedule_view_mode_transition",
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) { viewMode ->
        LazyColumn(
          modifier = Modifier.fillMaxSize().testTag("schedule_lazy_column"),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          when (viewMode) {
            ScheduleViewMode.LIST -> {
              item(key = "list_overview") {
                ScheduleOverviewCard(
                  unfinishedCount = uiState.unfinishedCount,
                  completedCount = uiState.completedCount,
                  overdueCount = uiState.overdueCount,
                  calendarName = uiState.syncPreferences.selectedCalendarName,
                  hasPermissions = uiState.hasCalendarPermissions,
                  onOpenSyncSettings = onNavigateToSync,
                  onOpenAnalytics = onNavigateToAnalytics,
                )
              }

              item(key = "list_filters") {
                ScheduleSearchAndFilterBar(
                  filterState = uiState.filterState,
                  categoriesByKey = uiState.categoriesByKey,
                  onSearchQueryChange = viewModel::setSearchQuery,
                  onOpenFilterSheet = { showFilterSheet = true },
                  onRemoveCategory = viewModel::toggleCategoryFilter,
                  onRemovePriority = viewModel::togglePriorityFilter,
                  onClearStatus = { viewModel.setStatusFilter(TaskStatusFilter.ALL) },
                  onClearDueDate = { viewModel.setDueDateFilter(TaskDueDateFilter.ALL) },
                  onRemoveCourse = viewModel::toggleCourseFilter,
                  onClearSync = { viewModel.setSyncFilter(TaskSyncFilter.ALL) },
                  onClearSort = { viewModel.setSortOption(TaskSortOption.DUE_SOONEST) },
                  onResetAllFilters = { viewModel.resetFilters(keepSearch = true) },
                )
              }

              if (uiState.tasks.isEmpty()) {
                item(key = "list_empty") {
                  ScheduleEmptyStateCard(
                    hasFilter = uiState.filterState.hasAnyFilterOrSearch,
                    onClearFilters = { viewModel.resetFilters(keepSearch = false) },
                    onAddTask = {
                      editingTask = null
                      showTaskSheet = true
                    },
                  )
                }
              } else {
                items(uiState.tasks, key = { it.id }) { task ->
                  StudyTaskCard(
                    task = task,
                    categoriesByKey = uiState.categoriesByKey,
                    onToggleComplete = { viewModel.toggleTaskCompleted(task) },
                    onToggleChecklistItem = { itemIdx -> viewModel.toggleChecklistItem(task, itemIdx) },
                    onClick = {
                      editingTask = task
                      showTaskSheet = true
                    },
                    onStartPomodoro = { onStartPomodoroForTask(task.id) },
                    onDelete = { viewModel.deleteTask(task) },
                    modifier = Modifier.animateItem(),
                  )
                }
              }
            }
            ScheduleViewMode.CALENDAR -> {
              calendarViewItems(
                uiState = uiState,
                onPreviousMonth = viewModel::previousMonth,
                onNextMonth = viewModel::nextMonth,
                onJumpToToday = viewModel::jumpToToday,
                onSelectDate = viewModel::selectDate,
                onOpenCalendarFilter = { showCalendarFilterSheet = true },
                onRequestCalendarPermission = {
                  permissionLauncher.launch(
                    arrayOf(
                      Manifest.permission.READ_CALENDAR,
                      Manifest.permission.WRITE_CALENDAR,
                    )
                  )
                },
                onTaskClick = { task ->
                  editingTask = task
                  showTaskSheet = true
                },
              )
            }
            ScheduleViewMode.GANTT -> {
              ganttViewItems(
                uiState = uiState,
                onSelectZoom = viewModel::setGanttZoomRange,
                onShiftWindow = viewModel::shiftGanttWindow,
                onJumpToToday = viewModel::jumpGanttToToday,
                onJumpToTask = viewModel::jumpGanttToTask,
                onSelectCategory = viewModel::setCategoryFilter,
                onTaskClick = { task ->
                  editingTask = task
                  showTaskSheet = true
                },
                onAddTask = {
                  editingTask = null
                  showTaskSheet = true
                },
              )
            }
          }
        }
      }
    }
  }

  if (showCalendarFilterSheet) {
    CalendarVisibilityFilterSheet(
      allCalendars = uiState.allDeviceCalendars,
      hiddenCalendarIds = uiState.syncPreferences.hiddenCalendarIds,
      onToggleCalendar = viewModel::setCalendarVisible,
      onShowAllCalendars = viewModel::showAllCalendars,
      onDismiss = { showCalendarFilterSheet = false },
    )
  }

  if (showFilterSheet) {
    TaskFilterBottomSheet(
      filterState = uiState.filterState,
      categories = uiState.categories,
      availableCourses = uiState.availableCourseFilters,
      matchingCount = uiState.tasks.size,
      onToggleCategory = viewModel::toggleCategoryFilter,
      onOpenCategoryManager = { showCategoryManagerSheet = true },
      onTogglePriority = viewModel::togglePriorityFilter,
      onSelectStatus = viewModel::setStatusFilter,
      onSelectDueDate = viewModel::setDueDateFilter,
      onToggleCourse = viewModel::toggleCourseFilter,
      onSelectSync = viewModel::setSyncFilter,
      onSelectSort = viewModel::setSortOption,
      onResetFilters = { viewModel.resetFilters(keepSearch = true) },
      onDismiss = { showFilterSheet = false },
    )
  }

  if (showTaskSheet) {
    TaskEditorBottomSheet(
      existingTask = editingTask,
      categories = uiState.categories,
      categoriesByKey = uiState.categoriesByKey,
      defaultReminderMinutesBefore = uiState.syncPreferences.defaultReminderMinutesBefore,
      courseSuggestions = uiState.courseSuggestions,
      importState = importState,
      onImportInputChange = viewModel::updateImportInput,
      onSelectImportFormat = viewModel::selectImportFormat,
      onImportSyncChange = viewModel::setImportSyncEnabled,
      onPickScheduleFile = {
        scheduleFileLauncher.launch(
          arrayOf(
            "text/csv",
            "text/comma-separated-values",
            "application/json",
            "text/plain",
            "*/*",
          )
        )
      },
      onLoadSampleCsv = viewModel::loadSampleCsvImport,
      onLoadSampleJson = viewModel::loadSampleJsonImport,
      onConfirmBatchImport = {
        if (viewModel.confirmBatchImport()) {
          showTaskSheet = false
        }
      },
      onOpenCategoryManager = { showCategoryManagerSheet = true },
      onDismiss = { showTaskSheet = false },
      onSave = { title, courseName, categoryKey, priority, notes, startMillis, dueMillis, syncEnabled, reminderMinutesBefore ->
        viewModel.saveTask(
          existingTask = editingTask,
          title = title,
          courseName = courseName,
          categoryKey = categoryKey,
          priority = priority,
          notes = notes,
          startTimeMillis = startMillis,
          dueTimeMillis = dueMillis,
          syncEnabled = syncEnabled,
          reminderMinutesBefore = reminderMinutesBefore,
        )
        showTaskSheet = false
      },
    )
  }

  if (showCategoryManagerSheet) {
    CategoryManagerBottomSheet(
      categories = uiState.categories,
      activeTasks = uiState.allActiveTasks,
      onCreateCategory = viewModel::createCategory,
      onUpdateCategory = viewModel::updateCategory,
      onDeleteCategory = viewModel::deleteCategory,
      onDismiss = { showCategoryManagerSheet = false },
    )
  }
}

@Composable
private fun ScheduleOverviewCard(
  unfinishedCount: Int,
  completedCount: Int,
  overdueCount: Int,
  calendarName: String,
  hasPermissions: Boolean,
  onOpenSyncSettings: () -> Unit,
  onOpenAnalytics: () -> Unit,
) {
  val total = unfinishedCount + completedCount
  val progress = if (total == 0) 0f else completedCount.toFloat() / total.toFloat()
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        )
    )

  Card(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAnalytics),
    shape = MaterialTheme.shapes.extraLarge,
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().background(gradient).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "學習概覽",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        AssistChip(
          onClick = onOpenSyncSettings,
          label = {
            Text(
              text =
                when {
                  !hasPermissions -> "未授權日曆"
                  calendarName.isBlank() -> "選擇日曆"
                  else -> calendarName
                },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.Default.EventAvailable,
              contentDescription = "日曆同步狀態",
              modifier = Modifier.size(16.dp),
            )
          },
          modifier = Modifier.testTag("sync_status_chip"),
        )
      }

      ExpressiveWavyProgressBar(
        progress = progress,
        activeColor = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OverviewMetricPill(
          label = "進行中",
          value = unfinishedCount.toString(),
          modifier = Modifier.weight(1f),
        )
        OverviewMetricPill(
          label = "已完成",
          value = completedCount.toString(),
          modifier = Modifier.weight(1f),
        )
        OverviewMetricPill(
          label = "已逾期",
          value = overdueCount.toString(),
          isAlert = overdueCount > 0,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun OverviewMetricPill(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  isAlert: Boolean = false,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color =
      if (isAlert) MaterialTheme.colorScheme.errorContainer
      else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
        fontWeight = FontWeight.Bold,
        color =
          if (isAlert) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color =
          if (isAlert) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyTaskCard(
  task: StudyTaskEntity,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  onToggleComplete: () -> Unit,
  onToggleChecklistItem: (Int) -> Unit,
  onClick: () -> Unit,
  onStartPomodoro: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val catColor = StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey)
  val catLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
  val prioColor = StudySemanticColors.priorityColor(task.priority)
  val isOverdue = !task.isCompleted && task.dueTimeMillis < System.currentTimeMillis()
  val parsedNotes = remember(task.notes) { NotesChecklistCodec.parse(task.notes) }

  Card(
    modifier =
      modifier.fillMaxWidth()
        .animateContentSize(animationSpec = ExpressiveMotion.spatialSpring())
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("task_card_${task.id}"),
    shape = MaterialTheme.shapes.medium,
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (task.isCompleted) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.surface
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = if (task.isCompleted) 0.dp else 1.dp),
  ) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp)) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(64.dp)
            .align(Alignment.CenterVertically)
            .clip(RoundedCornerShape(4.dp))
            .background(catColor)
      )

      IconButton(
        onClick = onToggleComplete,
        modifier = Modifier.align(Alignment.Top).testTag("task_check_${task.id}"),
      ) {
        Icon(
          imageVector =
            if (task.isCompleted) Icons.Default.CheckCircle
            else Icons.Default.RadioButtonUnchecked,
          contentDescription = if (task.isCompleted) "標記為未完成" else "標記為已完成",
          tint =
            if (task.isCompleted) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Column(
        modifier = Modifier.weight(1f).padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FlowRow(
          verticalArrangement = Arrangement.spacedBy(4.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = catColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = catLabel,
              style = MaterialTheme.typography.labelSmall,
              color = catColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }

          Surface(
            shape = RoundedCornerShape(6.dp),
            color = prioColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = task.priority.label,
              style = MaterialTheme.typography.labelSmall,
              color = prioColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }

          if (parsedNotes.totalCount > 0) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
              Text(
                text = "待辦 ${parsedNotes.completedCount}/${parsedNotes.totalCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }

          if (task.courseName.isNotBlank()) {
            Text(
              text = task.courseName,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Text(
          text = task.title,
          style = MaterialTheme.typography.titleMedium,
          textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
          color =
            if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )

        if (parsedNotes.checklist.isNotEmpty()) {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
          ) {
            parsedNotes.checklist.forEachIndexed { idx, item ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .toggleable(
                      value = item.isChecked,
                      role = Role.Checkbox,
                      onValueChange = { onToggleChecklistItem(idx) },
                    )
                    .testTag("task_${task.id}_checklist_row_$idx"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = item.isChecked,
                  onCheckedChange = null,
                  modifier = Modifier.padding(horizontal = 8.dp).testTag("task_${task.id}_checklist_box_$idx"),
                )
                Text(
                  text = item.text,
                  style = MaterialTheme.typography.bodyMedium,
                  textDecoration =
                    if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                  color =
                    if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f).padding(end = 6.dp),
                )
              }
            }
          }
        }

        if (parsedNotes.plainNotes.isNotBlank()) {
          Text(
            text = parsedNotes.plainNotes,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint =
              if (isOverdue) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "${StudyFormatters.formatDateTime(task.startTimeMillis)} - ${StudyFormatters.formatTimeOnly(task.dueTimeMillis)}",
            style = MonoBadgeTextStyle,
            color =
              if (isOverdue) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (task.calendarEventId != null) {
            Icon(
              imageVector = Icons.Default.EventAvailable,
              contentDescription = "已連結本機日曆",
              modifier = Modifier.size(15.dp),
              tint = MaterialTheme.colorScheme.tertiary,
            )
          }
        }
      }

      Column(horizontalAlignment = Alignment.End) {
        if (!task.isCompleted) {
          IconButton(
            onClick = onStartPomodoro,
            modifier = Modifier.testTag("task_focus_${task.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.PlayArrow,
              contentDescription = "以此任務開始番茄鐘專注",
              tint = MaterialTheme.colorScheme.secondary,
            )
          }
        }
        IconButton(
          onClick = onDelete,
          modifier = Modifier.testTag("task_delete_${task.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "刪除任務",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun ScheduleEmptyStateCard(
  hasFilter: Boolean,
  onClearFilters: () -> Unit,
  onAddTask: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_study_empty_1797501807452),
        contentDescription = "整齊的書桌與計畫筆記本插圖",
        modifier = Modifier.fillMaxWidth().height(168.dp).clip(MaterialTheme.shapes.medium),
        contentScale = ContentScale.Crop,
      )
      Text(
        text = if (hasFilter) "找不到相符排程" else "尚無學習排程",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = if (hasFilter) "請調整搜尋或篩選條件" else "點擊下方按鈕新增第一筆任務",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (hasFilter) {
          AssistChip(
            onClick = onClearFilters,
            label = { Text("清除篩選") },
            modifier = Modifier.testTag("clear_schedule_filters_empty_button"),
          )
        }
        Button(
          onClick = onAddTask,
          modifier = Modifier.testTag("empty_add_task_button"),
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("新增排程")
        }
      }
    }
  }
}
