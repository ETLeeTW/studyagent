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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Category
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
import androidx.compose.material.icons.filled.SelectAll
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
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.ui.graphics.graphicsLayer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
  val lastDeletedTask by viewModel.lastDeletedTask.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  var showTaskSheet by remember { mutableStateOf(false) }
  var openBatchImportOnSheet by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<StudyTaskEntity?>(null) }
  var showCalendarFilterSheet by remember { mutableStateOf(false) }
  var showFilterSheet by remember { mutableStateOf(false) }
  var showCategoryManagerSheet by remember { mutableStateOf(false) }
  var showBatchEditSheet by remember { mutableStateOf(false) }
  var showBatchDeleteConfirm by remember { mutableStateOf(false) }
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
  val isToolbarExpanded = scrollBehavior.state.collapsedFraction < 0.35f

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
            (fadeIn(animationSpec = tween(220)) +
              slideInVertically(animationSpec = ExpressiveMotion.spatialSpring()) { it / 18 })
              .togetherWith(fadeOut(animationSpec = tween(150)))
          },
          label = "schedule_view_mode_transition",
          modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { viewMode ->
          LazyColumn(
            modifier =
              Modifier.fillMaxSize()
                .testTag("schedule_lazy_column"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 128.dp),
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
                      onClick = {
                        if (uiState.isSelectionMode) {
                          viewModel.toggleTaskSelection(task.id)
                        } else {
                          editingTask = task
                          openBatchImportOnSheet = false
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
                  editingTask = task
                  openBatchImportOnSheet = false
                  showTaskSheet = true
                },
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

      AnimatedVisibility(
        visible = fabMenuExpanded,
        enter = fadeIn(animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(150)),
        modifier = Modifier.fillMaxSize().zIndex(1f),
      ) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.24f))
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { fabMenuExpanded = false },
              )
        )
      }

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
            IconButton(
              onClick = { showFilterSheet = true },
              modifier = Modifier.testTag("toolbar_filter_button"),
            ) {
              Icon(imageVector = Icons.Default.FilterList, contentDescription = "進階篩選排程")
            }
            IconButton(
              onClick = { showCategoryManagerSheet = true },
              modifier = Modifier.testTag("fab_menu_categories"),
            ) {
              Icon(imageVector = Icons.Default.Category, contentDescription = "管理任務類型")
            }
          }

          Button(
            onClick = {
              editingTask = null
              openBatchImportOnSheet = false
              showTaskSheet = true
            },
            shapes = ButtonDefaults.shapes(),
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
            Icon(imageVector = Icons.Default.Add, contentDescription = "新增排程", modifier = Modifier.size(20.dp))
            AnimatedVisibility(visible = isToolbarExpanded) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(6.dp))
                Text("新增排程", maxLines = 1, softWrap = false)
              }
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
      initialBatchImport = openBatchImportOnSheet,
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
      onDelete =
        editingTask?.let { target ->
          {
            viewModel.deleteTask(target)
            showTaskSheet = false
          }
        },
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

  if (showBatchEditSheet && uiState.isSelectionMode) {
    BatchEditTasksBottomSheet(
      selectedCount = uiState.selectedTaskIds.size,
      categories = uiState.categories,
      categoriesByKey = uiState.categoriesByKey,
      courseSuggestions = uiState.courseSuggestions,
      onApply = { categoryKey, priority, updateCourseName, courseName, isCompleted, syncEnabled ->
        viewModel.applyBatchEdit(
          categoryKey = categoryKey,
          priority = priority,
          updateCourseName = updateCourseName,
          courseName = courseName,
          isCompleted = isCompleted,
          syncEnabled = syncEnabled,
        )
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
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
  val completionPct = (progress * 100f).toInt().coerceIn(0, 100)
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        )
    )

  Card(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAnalytics),
    shape = MaterialTheme.shapes.extraLarge,
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().background(gradient).padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "學習概覽",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "整體完成率 $completionPct%（已完成 $completedCount / $total 項）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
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
        Spacer(modifier = Modifier.width(12.dp))
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(76.dp),
        ) {
          CircularWavyProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(76.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
          )
          Text(
            text = "$completionPct%",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }

      ExpressiveWavyProgressBar(
        progress = progress,
        activeColor = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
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
      else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
        fontWeight = FontWeight.ExtraBold,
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun StudyTaskRowContent(
  task: StudyTaskEntity,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  conflictCount: Int = 0,
  isSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  onToggleComplete: () -> Unit,
  onToggleChecklistItem: (Int) -> Unit,
  onClick: () -> Unit,
  onLongClick: () -> Unit = {},
  onStartPomodoro: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val catColor = StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey)
  val catLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
  val prioColor = StudySemanticColors.priorityColor(task.priority, LocalIsDarkTheme.current)
  val isOverdue = !task.isCompleted && task.dueTimeMillis < System.currentTimeMillis()
  val parsedNotes = remember(task.notes) { NotesChecklistCodec.parse(task.notes) }
  val haptic = LocalHapticFeedback.current

  Box(
    modifier =
      modifier.fillMaxWidth()
        .animateContentSize(animationSpec = ExpressiveMotion.spatialSpring())
        .combinedClickable(
          onClick = onClick,
          onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClick()
          },
        )
        .semantics {
          if (isSelectionMode) {
            selected = isSelected
          }
        }
        .testTag("task_card_${task.id}"),
  ) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp)) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(52.dp)
            .align(Alignment.CenterVertically)
            .clip(RoundedCornerShape(4.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary else catColor)
      )

      if (isSelectionMode) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.align(Alignment.Top)
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onToggleComplete)
              .semantics {
                contentDescription = if (isSelected) "取消選取此任務" else "選取此任務"
              }
              .testTag("task_select_${task.id}"),
        ) {
          Icon(
            imageVector =
              if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint =
              if (isSelected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp),
          )
        }
      } else {
        val checkBg by
          animateColorAsState(
            targetValue =
              if (task.isCompleted) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.surfaceContainerHighest,
            animationSpec = ExpressiveMotion.fastSpring(),
            label = "task_check_bg_${task.id}",
          )
        val checkScale by
          animateFloatAsState(
            targetValue = if (task.isCompleted) 1.0f else 0.94f,
            animationSpec = ExpressiveMotion.fastSpring(),
            label = "task_check_scale_${task.id}",
          )
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.align(Alignment.Top)
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onToggleComplete)
              .semantics {
                contentDescription = if (task.isCompleted) "標記為未完成" else "標記為已完成"
              }
              .testTag("task_check_${task.id}"),
        ) {
          Surface(
            shape = RoundedCornerShape(if (task.isCompleted) 10.dp else 14.dp),
            color = checkBg,
            border =
              if (task.isCompleted) null
              else BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier.size(26.dp)
                .graphicsLayer {
                  scaleX = checkScale
                  scaleY = checkScale
                },
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (task.isCompleted) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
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

          val prioShape =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> RoundedCornerShape(50)
              com.example.data.model.TaskPriority.MEDIUM -> RoundedCornerShape(8.dp)
              com.example.data.model.TaskPriority.LOW -> RoundedCornerShape(4.dp)
            }
          val prioIcon =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> Icons.Default.PriorityHigh
              com.example.data.model.TaskPriority.MEDIUM -> Icons.Default.DragHandle
              com.example.data.model.TaskPriority.LOW -> Icons.Default.ArrowDownward
            }
          val prioContainerColor =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> MaterialTheme.colorScheme.errorContainer
              com.example.data.model.TaskPriority.MEDIUM -> MaterialTheme.colorScheme.tertiaryContainer
              com.example.data.model.TaskPriority.LOW -> MaterialTheme.colorScheme.surfaceContainerHighest
            }
          val prioContentColor =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> MaterialTheme.colorScheme.onErrorContainer
              com.example.data.model.TaskPriority.MEDIUM -> MaterialTheme.colorScheme.onTertiaryContainer
              com.example.data.model.TaskPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
            }
          val prioBorder =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
              com.example.data.model.TaskPriority.MEDIUM -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
              com.example.data.model.TaskPriority.LOW -> null
            }
          Surface(
            shape = prioShape,
            color = prioContainerColor,
            border = prioBorder,
            modifier =
              Modifier.semantics {
                contentDescription = "優先度：${task.priority.label}"
              },
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Icon(
                imageVector = prioIcon,
                contentDescription = null,
                tint = prioContentColor,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = task.priority.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight =
                  if (task.priority == com.example.data.model.TaskPriority.HIGH) FontWeight.Bold
                  else FontWeight.SemiBold,
                color = prioContentColor,
              )
            }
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

          if (conflictCount > 0 && !task.isCompleted) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
              modifier =
                Modifier.semantics {
                  contentDescription = "與 $conflictCount 個未完成排程時段衝突"
                }.testTag("task_conflict_badge_${task.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(12.dp),
                )
                Text(
                  text = "衝突 $conflictCount",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
              }
            }
          }

        }

        Text(
          text = task.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
          color =
            if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )

        if (task.courseName.isNotBlank()) {
          Text(
            text = task.courseName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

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

      if (!task.isCompleted) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.align(Alignment.CenterVertically)
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onStartPomodoro)
              .semantics { contentDescription = "以此任務開始番茄鐘專注" }
              .testTag("task_focus_${task.id}"),
        ) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
              )
            }
          }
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
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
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
