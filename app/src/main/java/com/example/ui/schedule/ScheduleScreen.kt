package com.example.ui.schedule

import android.Manifest
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.domain.NotesChecklistCodec
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveLoadMoreFooter
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressiveSegmentedSwipeItem
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.OnboardingQuickBannerCard
import com.example.ui.components.OnboardingWizardBottomSheet
import com.example.ui.theme.EditorialNumericStyle
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.ui.graphics.graphicsLayer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScheduleScreen(
  viewModel: ScheduleViewModel,
  onStartPomodoroForTask: (Long) -> Unit,
  onNavigateToSync: () -> Unit,
  onNavigateToAnalytics: () -> Unit = {},
  onNavigateToTimetable: () -> Unit = {},
  pendingAddTaskCourse: String? = null,
  pendingAddTaskStartMillis: Long? = null,
  pendingAddTaskDueMillis: Long? = null,
  openAddTaskSignal: Int = 0,
  onConsumeAddTaskRequest: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val importState by viewModel.importState.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val lastDeletedTask by viewModel.lastDeletedTask.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  var showTaskSheet by remember { mutableStateOf(false) }
  var openBatchImportOnSheet by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<StudyTaskEntity?>(null) }
  var prefillCourseForEditor by remember { mutableStateOf<String?>(null) }
  var prefillStartForEditor by remember { mutableStateOf<Long?>(null) }
  var prefillDueForEditor by remember { mutableStateOf<Long?>(null) }

  LaunchedEffect(openAddTaskSignal, pendingAddTaskCourse, pendingAddTaskStartMillis, pendingAddTaskDueMillis) {
    if (openAddTaskSignal > 0 || !pendingAddTaskCourse.isNullOrBlank()) {
      editingTask = null
      openBatchImportOnSheet = false
      prefillCourseForEditor = pendingAddTaskCourse
      prefillStartForEditor = pendingAddTaskStartMillis
      prefillDueForEditor = pendingAddTaskDueMillis
      showTaskSheet = true
      onConsumeAddTaskRequest()
    }
  }
  var showCalendarFilterSheet by remember { mutableStateOf(false) }
  var showFilterSheet by remember { mutableStateOf(false) }
  var showCategoryManagerSheet by remember { mutableStateOf(false) }
  var showBatchEditSheet by remember { mutableStateOf(false) }
  var showBatchDeleteConfirm by remember { mutableStateOf(false) }
  var showOnboardingSheet by remember { mutableStateOf(false) }
  var calendarDayLimit by remember(uiState.selectedDateKey) { mutableIntStateOf(CALENDAR_DAY_PAGE_SIZE) }
  var toolbarExpanded by rememberSaveable { mutableStateOf(true) }
  var fabMenuExpanded by rememberSaveable { mutableStateOf(false) }

  PredictiveBackHandler(enabled = uiState.isSelectionMode) { progressFlow ->
    try {
      progressFlow.collect { }
      viewModel.clearSelection()
    } catch (_: CancellationException) {
      // Gesture cancelled; keep selection mode active.
    }
  }

  PredictiveBackHandler(enabled = !uiState.isSelectionMode && fabMenuExpanded) { progressFlow ->
    try {
      progressFlow.collect { }
      fabMenuExpanded = false
    } catch (_: CancellationException) {
      // Gesture cancelled; keep FAB menu expanded.
    }
  }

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

  LaunchedEffect(snackbarMessage, lastDeletedTask) {
    val msg = snackbarMessage ?: return@LaunchedEffect
    val canUndo = lastDeletedTask != null
    val result =
      snackbarHostState.showSnackbar(
        message = msg,
        actionLabel = if (canUndo) "復原" else null,
        duration = if (canUndo) SnackbarDuration.Short else SnackbarDuration.Short,
      )
    if (result == SnackbarResult.ActionPerformed && canUndo) {
      viewModel.undoLastDelete()
    } else {
      viewModel.clearSnackbar()
    }
  }

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  val listState = rememberLazyListState()
  val todayListState = rememberLazyListState()
  val calendarListState = rememberLazyListState()
  val ganttListState = rememberLazyListState()
  val listStateForMode: (ScheduleViewMode) -> androidx.compose.foundation.lazy.LazyListState = { mode ->
    when (mode) {
      ScheduleViewMode.TODAY -> todayListState
      ScheduleViewMode.LIST -> listState
      ScheduleViewMode.CALENDAR -> calendarListState
      ScheduleViewMode.GANTT -> ganttListState
    }
  }
  val currentListState = listStateForMode(uiState.viewMode)
  val isScrolledDown by
    remember(currentListState) {
      derivedStateOf {
        currentListState.firstVisibleItemIndex > 0 || currentListState.firstVisibleItemScrollOffset > 64
      }
    }
  val isToolbarExpanded = scrollBehavior.state.collapsedFraction < 0.35f && !isScrolledDown

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      if (uiState.isSelectionMode) {
        val allVisibleSelected =
          uiState.tasks.isNotEmpty() && uiState.tasks.all { it.id in uiState.selectedTaskIds }
        TopAppBar(
          title = {
            Text(
              text = "已選取 ${uiState.selectedTaskIds.size} 項",
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.testTag("selection_count_text"),
            )
          },
          navigationIcon = {
            IconButton(
              onClick = { viewModel.clearSelection() },
              modifier = Modifier.testTag("exit_selection_mode_button"),
            ) {
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "取消選取",
              )
            }
          },
          actions = {
            TextButton(
              onClick = { viewModel.toggleSelectAllVisible() },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("toggle_select_all_button"),
            ) {
              Text(
                text = if (allVisibleSelected) "取消全選" else "全選",
                maxLines = 1,
                softWrap = false,
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        )
      } else {
        MediumFlexibleTopAppBar(
          title = {
            Text(
              text = "學習時程",
              fontWeight = FontWeight.ExtraBold,
            )
          },
          subtitle = {
            Text(
              text = StudyFormatters.formatDateOnly(System.currentTimeMillis()),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          scrollBehavior = scrollBehavior,
          actions = {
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
              ExpressiveMorphingLoader(size = 24.dp)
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
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      Column(modifier = Modifier.fillMaxSize()) {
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
            fadeIn(animationSpec = tween(180)).togetherWith(fadeOut(animationSpec = tween(130)))
          },
          label = "schedule_view_mode_transition",
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { viewMode ->
          LazyColumn(
            state = listStateForMode(viewMode),
            modifier =
              Modifier.fillMaxSize()
                .testTag("schedule_lazy_column"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 136.dp),
            verticalArrangement = Arrangement.spacedBy(if (viewMode == ScheduleViewMode.GANTT) 12.dp else 3.dp),
          ) {
          when (viewMode) {
            ScheduleViewMode.LIST -> {
              item(key = "list_overview") {
                Box(modifier = Modifier.padding(bottom = 9.dp)) {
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
              }

              if (!uiState.syncPreferences.hasCompletedOnboarding && uiState.allActiveTasks.isEmpty()) {
                item(key = "list_onboarding_banner") {
                  Box(modifier = Modifier.padding(bottom = 9.dp)) {
                    OnboardingQuickBannerCard(
                      onStartWizard = { showOnboardingSheet = true },
                      onDismiss = viewModel::completeOnboarding,
                    )
                  }
                }
              }

              if (uiState.nextClassInfo != null ||
                  uiState.upcomingExams.isNotEmpty() ||
                  uiState.overdueCount > 0
              ) {
                item(key = "list_today_cross_module") {
                  Box(modifier = Modifier.padding(bottom = 9.dp)) {
                    TodayCrossModuleCard(
                      nextClassInfo = uiState.nextClassInfo,
                      upcomingExams = uiState.upcomingExams,
                      semesterWeekNumber = uiState.semesterWeekNumber,
                      overdueCount = uiState.overdueCount,
                      onOpenTimetable = onNavigateToTimetable,
                      onExamClick = { examTask ->
                        editingTask = examTask
                        openBatchImportOnSheet = false
                        prefillCourseForEditor = null
                        prefillStartForEditor = null
                        prefillDueForEditor = null
                        showTaskSheet = true
                      },
                      onRescheduleAllOverdue = viewModel::rescheduleAllOverdueTasks,
                    )
                  }
                }
              }

              item(key = "list_filters") {
                Box(modifier = Modifier.padding(bottom = 9.dp)) {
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
              }

              if (uiState.tasks.isEmpty()) {
                item(key = "list_empty") {
                  ScheduleEmptyStateCard(
                    hasFilter = uiState.filterState.hasAnyFilterOrSearch,
                    onClearFilters = { viewModel.resetFilters(keepSearch = false) },
                    onAddTask = {
                      editingTask = null
                      openBatchImportOnSheet = false
                      showTaskSheet = true
                    },
                  )
                }
              } else {
                item(key = "list_section_header") {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "排程清單",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text =
                        if (uiState.remainingTaskCount > 0)
                          "顯示 ${uiState.displayedTasks.size} / ${uiState.tasks.size} · 左滑移除"
                        else
                          "${uiState.tasks.size} 項 · 左滑移除",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }

                itemsIndexed(
                  items = uiState.displayedTasks,
                  key = { _, task -> task.id },
                ) { index, task ->
                  val isSelected = task.id in uiState.selectedTaskIds
                  ExpressiveSegmentedSwipeItem(
                    index = index,
                    totalCount = uiState.displayedTasks.size,
                    onSwipeRemove = { viewModel.deleteTask(task) },
                    enableSwipe = !uiState.isSelectionMode,
                    containerColor =
                      when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        task.isCompleted -> MaterialTheme.colorScheme.surfaceContainerLow
                        else -> MaterialTheme.colorScheme.surfaceContainer
                      },
                    border =
                      if (isSelected) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
                      else null,
                    tonalElevation = if (task.isCompleted) 0.dp else 1.dp,
                    removeLabel = "移除",
                    swipeTestTag = "task_swipe_${task.id}",
                    modifier = Modifier.animateItem(),
                  ) { _ ->
                    StudyTaskRowContent(
                      task = task,
                      categoriesByKey = uiState.categoriesByKey,
                      conflictCount = uiState.conflictingTaskIds[task.id]?.size ?: 0,
                      completedPomodoros = uiState.completedPomodoroCounts[task.id] ?: 0,
                      isSelectionMode = uiState.isSelectionMode,
                      isSelected = isSelected,
                      onToggleComplete = {
                        if (uiState.isSelectionMode) {
                          viewModel.toggleTaskSelection(task.id)
                        } else {
                          viewModel.toggleTaskCompleted(task)
                        }
                      },
                      onToggleChecklistItem = { itemIdx -> viewModel.toggleChecklistItem(task, itemIdx) },
                      onRescheduleOverdue = { viewModel.rescheduleOverdueTask(task) },
                      onClick = {
                        if (uiState.isSelectionMode) {
                          viewModel.toggleTaskSelection(task.id)
                        } else {
                          editingTask = task
                          openBatchImportOnSheet = false
                          prefillCourseForEditor = null
                          showTaskSheet = true
                        }
                      },
                      onLongClick = { viewModel.enterSelectionMode(task.id) },
                      onStartPomodoro = { onStartPomodoroForTask(task.id) },
                    )
                  }
                }

                if (uiState.remainingTaskCount > 0 || uiState.tasks.size > uiState.pageSize) {
                  item(key = "list_load_more_footer") {
                    ExpressiveLoadMoreFooter(
                      shownCount = uiState.displayedTasks.size,
                      totalCount = uiState.tasks.size,
                      initialPageSize = uiState.pageSize,
                      onLoadMore = viewModel::loadMoreTasks,
                      onCollapse = viewModel::collapseTasks,
                    )
                  }
                }
              }
            }
            ScheduleViewMode.TODAY -> {
              todayTimelineItems(
                uiState = uiState,
                onToggleTaskComplete = viewModel::toggleTaskCompleted,
                onTaskClick = { task ->
                  editingTask = task
                  openBatchImportOnSheet = false
                  prefillCourseForEditor = null
                  prefillStartForEditor = null
                  prefillDueForEditor = null
                  showTaskSheet = true
                },
                onStartPomodoroForTask = onStartPomodoroForTask,
                onAddTaskInGap = { gap ->
                  editingTask = null
                  openBatchImportOnSheet = false
                  prefillCourseForEditor = null
                  prefillStartForEditor = gap.startTimeMillis
                  prefillDueForEditor = gap.endTimeMillis
                  showTaskSheet = true
                },
                onOpenTimetable = onNavigateToTimetable,
              )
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
                  if (uiState.isSelectionMode) {
                    viewModel.toggleTaskSelection(task.id)
                  } else {
                    editingTask = task
                    openBatchImportOnSheet = false
                    showTaskSheet = true
                  }
                },
                onTaskLongClick = { task -> viewModel.enterSelectionMode(task.id) },
                onDeleteTask = { task -> viewModel.deleteTask(task) },
                onShiftTaskDates = viewModel::shiftTaskDatesByDays,
                dayItemLimit = calendarDayLimit,
                onLoadMoreDayItems = { calendarDayLimit += CALENDAR_DAY_PAGE_SIZE },
                onCollapseDayItems = { calendarDayLimit = CALENDAR_DAY_PAGE_SIZE },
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
                  if (uiState.isSelectionMode) {
                    viewModel.toggleTaskSelection(task.id)
                  } else {
                    editingTask = task
                    openBatchImportOnSheet = false
                    showTaskSheet = true
                  }
                },
                onTaskLongClick = { task -> viewModel.enterSelectionMode(task.id) },
                onShiftTaskDates = viewModel::shiftTaskDatesByDays,
                onAddTask = {
                  editingTask = null
                  openBatchImportOnSheet = false
                  showTaskSheet = true
                },
              )
            }
          }
        }
      }
      }

      // FAB split-button dropdown uses DropdownMenu dismiss handling directly.

      if (uiState.isSelectionMode) {
        Surface(
          shape = RoundedCornerShape(28.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          tonalElevation = 6.dp,
          shadowElevation = 6.dp,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .padding(horizontal = 16.dp, vertical = 16.dp)
              .zIndex(2f)
              .testTag("batch_action_bar"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = { showBatchEditSheet = true },
              shapes = ButtonDefaults.shapes(),
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("batch_edit_button"),
            ) {
              Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("批量編輯", maxLines = 1, softWrap = false)
            }
            IconButton(
              onClick = { viewModel.toggleBatchComplete() },
              modifier = Modifier.size(48.dp).testTag("batch_complete_button"),
            ) {
              Icon(
                imageVector = Icons.Default.DoneAll,
                contentDescription = "批量切換完成狀態",
                tint = MaterialTheme.colorScheme.tertiary,
              )
            }
            IconButton(
              onClick = { showBatchDeleteConfirm = true },
              modifier = Modifier.size(48.dp).testTag("batch_delete_button"),
            ) {
              Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "刪除選取的排程",
                tint = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      } else {
        Row(
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .padding(end = 16.dp, bottom = 16.dp)
              .zIndex(2f),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          HorizontalFloatingToolbar(
            expanded = isToolbarExpanded,
            colors =
              FloatingToolbarDefaults.standardFloatingToolbarColors(
                toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                toolbarContentColor = MaterialTheme.colorScheme.onSurface,
              ),
          ) {
            if (uiState.viewMode != ScheduleViewMode.LIST) {
              IconButton(
                onClick = { showFilterSheet = true },
                modifier = Modifier.testTag("toolbar_filter_button"),
              ) {
                Icon(imageVector = Icons.Default.FilterList, contentDescription = "進階篩選排程")
              }
            }
            IconButton(
              onClick = { showCategoryManagerSheet = true },
              modifier = Modifier.testTag("fab_menu_categories"),
            ) {
              Icon(imageVector = Icons.Default.Category, contentDescription = "管理任務類型")
            }
          }

          Box {
            val trailingRotation by
              animateFloatAsState(
                targetValue = if (fabMenuExpanded) 180f else 0f,
                animationSpec = ExpressiveMotion.fastSpring(),
                label = "split_trailing_rotation",
              )
            SplitButtonLayout(
              leadingButton = {
                SplitButtonDefaults.LeadingButton(
                  onClick = {
                    editingTask = null
                    openBatchImportOnSheet = false
                    prefillCourseForEditor = null
                    showTaskSheet = true
                  },
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.primary,
                      contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                  contentPadding =
                    if (isToolbarExpanded) PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    else PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                  modifier =
                    Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                      .animateContentSize(animationSpec = ExpressiveMotion.spatialSpring())
                      .testTag("add_task_fab"),
                ) {
                  Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新增排程",
                    modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                  )
                  AnimatedVisibility(visible = isToolbarExpanded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                      Text("新增排程", maxLines = 1, softWrap = false)
                    }
                  }
                }
              },
              trailingButton = {
                SplitButtonDefaults.TrailingButton(
                  checked = fabMenuExpanded,
                  onCheckedChange = { fabMenuExpanded = it },
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.primary,
                      contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                  modifier =
                    Modifier.defaultMinSize(minHeight = 48.dp)
                      .semantics {
                        stateDescription = if (fabMenuExpanded) "已展開" else "已收合"
                        contentDescription = "更多新增排程選項"
                      }
                      .testTag("add_task_split_menu_button"),
                ) {
                  Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier =
                      Modifier.size(SplitButtonDefaults.TrailingIconSize).graphicsLayer {
                        rotationZ = trailingRotation
                      },
                  )
                }
              },
            )

            DropdownMenu(
              expanded = fabMenuExpanded,
              onDismissRequest = { fabMenuExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text("批次匯入（CSV / JSON）") },
                leadingIcon = { Icon(imageVector = Icons.Default.UploadFile, contentDescription = null) },
                onClick = {
                  fabMenuExpanded = false
                  editingTask = null
                  openBatchImportOnSheet = true
                  showTaskSheet = true
                },
                modifier = Modifier.testTag("split_menu_batch_import"),
              )
              DropdownMenuItem(
                text = { Text("管理任務類型") },
                leadingIcon = { Icon(imageVector = Icons.Default.Category, contentDescription = null) },
                onClick = {
                  fabMenuExpanded = false
                  showCategoryManagerSheet = true
                },
                modifier = Modifier.testTag("split_menu_categories"),
              )
              DropdownMenuItem(
                text = { Text("掃描並清理重複排程") },
                leadingIcon = { Icon(imageVector = Icons.Default.CleaningServices, contentDescription = null) },
                onClick = {
                  fabMenuExpanded = false
                  viewModel.scanAndCleanDuplicateTasks()
                },
                modifier = Modifier.testTag("scan_duplicate_tasks_button"),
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
      onScanDuplicates = {
        viewModel.scanAndCleanDuplicateTasks()
        showFilterSheet = false
      },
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
      existingTasks = uiState.allActiveTasks,
      prefillCourseName = prefillCourseForEditor,
      prefillStartMillis = prefillStartForEditor,
      prefillDueMillis = prefillDueForEditor,
      initialBatchImport = openBatchImportOnSheet,
      templates = uiState.taskTemplates,
      onSaveAsTemplate = viewModel::saveCustomTemplate,
      onDeleteTemplate = viewModel::deleteTaskTemplate,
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
          prefillCourseForEditor = null
          prefillStartForEditor = null
          prefillDueForEditor = null
        }
      },
      onOpenCategoryManager = { showCategoryManagerSheet = true },
      onDismiss = {
        showTaskSheet = false
        prefillCourseForEditor = null
        prefillStartForEditor = null
        prefillDueForEditor = null
      },
      onDelete =
        editingTask?.let { target ->
          {
            viewModel.deleteTask(target)
            showTaskSheet = false
            prefillCourseForEditor = null
            prefillStartForEditor = null
            prefillDueForEditor = null
          }
        },
      onSave = { title, courseName, categoryKey, priority, notes, startMillis, dueMillis, syncEnabled, reminderMinutesBefore, recurrenceRule, estimatedPomodoros, spacedRepetitionPreset ->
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
          recurrenceRule = recurrenceRule,
          estimatedPomodoros = estimatedPomodoros,
          spacedRepetitionPreset = spacedRepetitionPreset,
        )
        showTaskSheet = false
        prefillCourseForEditor = null
        prefillStartForEditor = null
        prefillDueForEditor = null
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

  if (showBatchEditSheet && uiState.isSelectionMode) {
    BatchEditTasksBottomSheet(
      selectedCount = uiState.selectedTaskIds.size,
      categories = uiState.categories,
      categoriesByKey = uiState.categoriesByKey,
      courseSuggestions = uiState.courseSuggestions,
      onApply = { request ->
        viewModel.applyBatchEdit(request)
        showBatchEditSheet = false
      },
      onDismiss = { showBatchEditSheet = false },
    )
  }

  if (showBatchDeleteConfirm && uiState.isSelectionMode) {
    AlertDialog(
      onDismissRequest = { showBatchDeleteConfirm = false },
      title = { Text("刪除選取的排程") },
      text = { Text("確定要移除選取的 ${uiState.selectedTaskIds.size} 項排程嗎？移除後可在下方提示點選「復原」。") },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteSelectedTasks()
            showBatchDeleteConfirm = false
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          modifier = Modifier.testTag("confirm_batch_delete_button"),
        ) {
          Text("刪除")
        }
      },
      dismissButton = {
        TextButton(onClick = { showBatchDeleteConfirm = false }) {
          Text("取消")
        }
      },
    )
  }

  if (showOnboardingSheet) {
    OnboardingWizardBottomSheet(
      initialSemester = uiState.syncPreferences.savedSemesters.firstOrNull() ?: "114-2",
      initialFocusMinutes = uiState.syncPreferences.pomodoroFocusMinutes,
      initialDailyGoalMinutes = uiState.syncPreferences.dailyFocusGoalMinutes,
      initialReminderMinutes = uiState.syncPreferences.defaultReminderMinutesBefore,
      initialSemesterStartMillis = uiState.syncPreferences.semesterStartDateMillis,
      onFinish = { semester, startMillis, importSample, focusMin, dailyGoalMin, reminderMin ->
        viewModel.applyOnboardingSetup(
          semester = semester,
          semesterStartMillis = startMillis,
          importSampleCourses = importSample,
          focusMinutes = focusMin,
          dailyGoalMinutes = dailyGoalMin,
          reminderMinutesBefore = reminderMin,
        )
        showOnboardingSheet = false
      },
      onDismiss = { showOnboardingSheet = false },
    )
  }
}

