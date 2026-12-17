package com.example.ui.schedule

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.StudyTaskEntity
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveFloatingToolbar
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar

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
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  var showTaskSheet by remember { mutableStateOf(false) }
  var editingTask by remember { mutableStateOf<StudyTaskEntity?>(null) }
  var showCalendarFilterSheet by remember { mutableStateOf(false) }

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
              text = "學習時程規劃",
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
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        ExpressiveConnectedSegmentedRow(
          items = ScheduleViewMode.entries,
          selectedItem = uiState.viewMode,
          onSelect = viewModel::setViewMode,
          labelOf = { it.label },
          tagOf = { _, mode -> "schedule_view_${mode.name.lowercase()}" },
        )
      }

      if (uiState.viewMode == ScheduleViewMode.LIST) {
        item {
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

        item {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = uiState.selectedCategory == null,
              onClick = { viewModel.setCategoryFilter(null) },
              label = { Text("全部") },
              modifier = Modifier.testTag("filter_all"),
            )
            TaskCategory.entries.forEach { category ->
              FilterChip(
                selected = uiState.selectedCategory == category,
                onClick = {
                  val next = if (uiState.selectedCategory == category) null else category
                  viewModel.setCategoryFilter(next)
                },
                label = { Text(category.label) },
                modifier = Modifier.testTag("filter_${category.name.lowercase()}"),
              )
            }
          }
        }

        if (uiState.tasks.isEmpty()) {
          item {
            ScheduleEmptyStateCard(
              hasFilter = uiState.selectedCategory != null,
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
              onToggleComplete = { viewModel.toggleTaskCompleted(task) },
              onClick = {
                editingTask = task
                showTaskSheet = true
              },
              onStartPomodoro = { onStartPomodoroForTask(task.id) },
              onDelete = { viewModel.deleteTask(task) },
            )
          }
        }
      } else {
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

  if (showTaskSheet) {
    TaskEditorBottomSheet(
      existingTask = editingTask,
      courseSuggestions = uiState.courseSuggestions,
      onDismiss = { showTaskSheet = false },
      onSave = { title, courseName, category, priority, notes, startMillis, dueMillis, syncEnabled ->
        viewModel.saveTask(
          existingTask = editingTask,
          title = title,
          courseName = courseName,
          category = category,
          priority = priority,
          notes = notes,
          startTimeMillis = startMillis,
          dueTimeMillis = dueMillis,
          syncEnabled = syncEnabled,
        )
        showTaskSheet = false
      },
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
      modifier = Modifier.fillMaxWidth().background(gradient).padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "學習進度概覽",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "點擊查看完整統計圖表",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
          )
        }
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

@Composable
private fun StudyTaskCard(
  task: StudyTaskEntity,
  onToggleComplete: () -> Unit,
  onClick: () -> Unit,
  onStartPomodoro: () -> Unit,
  onDelete: () -> Unit,
) {
  val catColor = StudySemanticColors.categoryColor(task.category)
  val prioColor = StudySemanticColors.priorityColor(task.priority)
  val isOverdue = !task.isCompleted && task.dueTimeMillis < System.currentTimeMillis()

  Card(
    modifier =
      Modifier.fillMaxWidth()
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = catColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = task.category.label,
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
              text = "優先：${task.priority.label}",
              style = MaterialTheme.typography.labelSmall,
              color = prioColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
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

        if (task.notes.isNotBlank()) {
          Text(
            text = task.notes,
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
private fun ScheduleEmptyStateCard(hasFilter: Boolean, onAddTask: () -> Unit) {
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
        text = if (hasFilter) "此分類目前沒有排程" else "還沒有任何學習排程",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "新增作業、簡報、專案或考試截止時間，並可在同步分頁與本機日曆進行雙向同步。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onAddTask,
        modifier = Modifier.testTag("empty_add_task_button"),
      ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(6.dp))
        Text("建立第一筆排程")
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorBottomSheet(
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

  var title by remember(existingTask) { mutableStateOf(existingTask?.title ?: "") }
  var courseName by remember(existingTask) { mutableStateOf(existingTask?.courseName ?: "") }
  var category by remember(existingTask) {
    mutableStateOf(existingTask?.category ?: TaskCategory.HOMEWORK)
  }
  var priority by remember(existingTask) {
    mutableStateOf(existingTask?.priority ?: TaskPriority.MEDIUM)
  }
  var notes by remember(existingTask) { mutableStateOf(existingTask?.notes ?: "") }
  var startMillis by remember(existingTask) {
    mutableLongStateOf(existingTask?.startTimeMillis ?: (now + 60 * 60 * 1000L))
  }
  var dueMillis by remember(existingTask) {
    mutableLongStateOf(existingTask?.dueTimeMillis ?: (now + 2 * 60 * 60 * 1000L))
  }
  var syncEnabled by remember(existingTask) { mutableStateOf(existingTask?.syncEnabled ?: true) }

  var pickingStart by remember { mutableStateOf<Boolean?>(null) }
  var pickingTimeForStart by remember { mutableStateOf<Boolean?>(null) }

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

      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text("備註 / 進度清單") },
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
            onSave(title, courseName, category, priority, notes, startMillis, dueMillis, syncEnabled)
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
  val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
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
