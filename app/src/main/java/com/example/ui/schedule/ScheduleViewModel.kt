package com.example.ui.schedule

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskPriority
import com.example.domain.NotesChecklistCodec
import com.example.domain.ScheduleBatchParseResult
import com.example.domain.ScheduleBatchParser
import com.example.domain.ScheduleImportFormat
import com.example.domain.TaskConflictDetector
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ScheduleViewMode(val label: String) {
  LIST("清單"),
  CALENDAR("日曆"),
  GANTT("甘特圖"),
}

enum class GanttZoomRange(val days: Int, val label: String) {
  WEEK(7, "7 天"),
  TWO_WEEKS(14, "14 天"),
  MONTH(30, "30 天"),
}

const val SCHEDULE_PAGE_SIZE = 6

@Immutable
data class ScheduleUiState(
  val viewMode: ScheduleViewMode = ScheduleViewMode.LIST,
  val tasks: List<StudyTaskEntity> = emptyList(),
  val displayedTasks: List<StudyTaskEntity> = emptyList(),
  val remainingTaskCount: Int = 0,
  val pageSize: Int = SCHEDULE_PAGE_SIZE,
  val allActiveTasks: List<StudyTaskEntity> = emptyList(),
  val categories: List<TaskCategoryEntity> = TaskCategoryEntity.defaults(),
  val categoriesByKey: Map<String, TaskCategoryEntity> =
    TaskCategoryEntity.defaults().associateBy { it.categoryKey },
  val filterState: ScheduleFilterState = ScheduleFilterState(),
  val selectedCategoryKey: String? = null,
  val showCompleted: Boolean = true,
  val courseSuggestions: List<String> = emptyList(),
  val availableCourseFilters: List<String> = emptyList(),
  val syncPreferences: SyncPreferencesState = SyncPreferencesState(),
  val hasCalendarPermissions: Boolean = false,
  val hasReadCalendarPermission: Boolean = false,
  val isSyncing: Boolean = false,
  val unfinishedCount: Int = 0,
  val completedCount: Int = 0,
  val overdueCount: Int = 0,
  val displayedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
  val displayedMonth: Int = Calendar.getInstance().get(Calendar.MONTH),
  val selectedDateKey: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
  val allDeviceCalendars: List<DeviceCalendarInfo> = emptyList(),
  val calendarEvents: List<LocalCalendarEvent> = emptyList(),
  val isLoadingCalendarEvents: Boolean = false,
  val ganttWindowStartMillis: Long = defaultGanttStartMillis(),
  val ganttZoomRange: GanttZoomRange = GanttZoomRange.TWO_WEEKS,
  val conflictingTaskIds: Map<Long, List<Long>> = emptyMap(),
  val selectedTaskIds: Set<Long> = emptySet(),
) {
  val isSelectionMode: Boolean
    get() = selectedTaskIds.isNotEmpty()
}

@Immutable
data class ScheduleImportUiState(
  val rawInput: String = "",
  val selectedFormat: ScheduleImportFormat = ScheduleImportFormat.AUTO,
  val syncEnabled: Boolean = true,
  val preview: ScheduleBatchParseResult? = null,
  val fileMessage: String? = null,
)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val viewMode = MutableStateFlow(ScheduleViewMode.LIST)
  private val filterState = MutableStateFlow(ScheduleFilterState())
  private val visibleTaskLimit = MutableStateFlow(SCHEDULE_PAGE_SIZE)
  private val isSyncing = MutableStateFlow(false)
  private val permissionRefreshTrigger = MutableStateFlow(0)

  private val todayCal = Calendar.getInstance()
  private val displayedYearMonth =
    MutableStateFlow(todayCal.get(Calendar.YEAR) to todayCal.get(Calendar.MONTH))
  private val selectedDateKey =
    MutableStateFlow(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(todayCal.time))
  private val allDeviceCalendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
  private val calendarEvents = MutableStateFlow<List<LocalCalendarEvent>>(emptyList())
  private val isLoadingCalendarEvents = MutableStateFlow(false)
  private val ganttWindowStartMillis = MutableStateFlow(defaultGanttStartMillis())
  private val ganttZoomRange = MutableStateFlow(GanttZoomRange.TWO_WEEKS)

  private val _importState = MutableStateFlow(ScheduleImportUiState())
  val importState: StateFlow<ScheduleImportUiState> = _importState.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage

  private val _selectedTaskIds = MutableStateFlow<Set<Long>>(emptySet())
  private val _lastDeletedTasks = MutableStateFlow<List<StudyTaskEntity>>(emptyList())
  private val _lastDeletedTask = MutableStateFlow<StudyTaskEntity?>(null)
  val lastDeletedTask: StateFlow<StudyTaskEntity?> = _lastDeletedTask.asStateFlow()

  private val calendarDisplayStateFlow =
    combine(
      viewMode,
      displayedYearMonth,
      selectedDateKey,
      allDeviceCalendars,
      calendarEvents,
      isLoadingCalendarEvents,
      ganttWindowStartMillis,
      ganttZoomRange,
    ) { values ->
      val mode = values[0] as ScheduleViewMode
      @Suppress("UNCHECKED_CAST")
      val ym = values[1] as Pair<Int, Int>
      val selDate = values[2] as String
      @Suppress("UNCHECKED_CAST")
      val cals = values[3] as List<DeviceCalendarInfo>
      @Suppress("UNCHECKED_CAST")
      val events = values[4] as List<LocalCalendarEvent>
      val loading = values[5] as Boolean
      val ganttStart = values[6] as Long
      val ganttRange = values[7] as GanttZoomRange
      CalendarDisplayState(mode, ym.first, ym.second, selDate, cals, events, loading, ganttStart, ganttRange)
    }

  val uiState: StateFlow<ScheduleUiState> =
    combine(
        repository.activeTasks,
        repository.allCategories,
        repository.allCourses,
        repository.syncPreferences,
        filterState,
        isSyncing,
        permissionRefreshTrigger,
        calendarDisplayStateFlow,
        visibleTaskLimit,
        _selectedTaskIds,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allTasks = values[0] as List<StudyTaskEntity>
        @Suppress("UNCHECKED_CAST")
        val rawCategories = values[1] as List<TaskCategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val courses = values[2] as List<com.example.data.local.CourseScheduleEntity>
        val prefs = values[3] as SyncPreferencesState
        val filters = values[4] as ScheduleFilterState
        val syncing = values[5] as Boolean
        val calState = values[7] as CalendarDisplayState
        val limit = (values[8] as Int).coerceAtLeast(SCHEDULE_PAGE_SIZE)
        @Suppress("UNCHECKED_CAST")
        val rawSelectedIds = values[9] as Set<Long>
        val validActiveIds = allTasks.map { it.id }.toSet()
        val selectedIds = rawSelectedIds.intersect(validActiveIds)

        val categories = rawCategories.ifEmpty { TaskCategoryEntity.defaults() }
        val categoriesByKey = categories.associateBy { it.categoryKey }
        val now = System.currentTimeMillis()
        val unfinished = allTasks.count { !it.isCompleted }
        val completed = allTasks.count { it.isCompleted }
        val overdue = allTasks.count { !it.isCompleted && it.dueTimeMillis < now }
        val filtered = filterAndSortTasks(allTasks, filters, now, categoriesByKey)
        val displayed = filtered.take(limit)
        val remaining = (filtered.size - displayed.size).coerceAtLeast(0)
        val taskCourses =
          allTasks.map { it.courseName.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        val conflictingIds = TaskConflictDetector.computeConflictingTaskIds(allTasks)
        val taskEventIds = allTasks.mapNotNull { it.calendarEventId }.toSet()
        val dedupedCalendarEvents =
          TaskConflictDetector.deduplicateEventsForDisplay(
            events = calState.events,
            linkedEventIds = taskEventIds,
          )

        ScheduleUiState(
          viewMode = calState.viewMode,
          tasks = filtered,
          displayedTasks = displayed,
          remainingTaskCount = remaining,
          pageSize = SCHEDULE_PAGE_SIZE,
          allActiveTasks = allTasks,
          categories = categories,
          categoriesByKey = categoriesByKey,
          filterState = filters,
          selectedCategoryKey = filters.singleCategoryKeyOrNull,
          showCompleted = filters.statusFilter != TaskStatusFilter.UNFINISHED &&
            filters.statusFilter != TaskStatusFilter.OVERDUE,
          courseSuggestions = courses.map { it.courseName }.distinct(),
          availableCourseFilters = taskCourses,
          syncPreferences = prefs,
          hasCalendarPermissions = repository.hasCalendarPermissions(),
          hasReadCalendarPermission = repository.hasReadCalendarPermission(),
          isSyncing = syncing,
          unfinishedCount = unfinished,
          completedCount = completed,
          overdueCount = overdue,
          displayedYear = calState.year,
          displayedMonth = calState.month,
          selectedDateKey = calState.selectedDateKey,
          allDeviceCalendars = calState.calendars,
          calendarEvents = dedupedCalendarEvents,
          isLoadingCalendarEvents = calState.isLoading,
          ganttWindowStartMillis = calState.ganttStartMillis,
          ganttZoomRange = calState.ganttZoomRange,
          conflictingTaskIds = conflictingIds,
          selectedTaskIds = selectedIds,
        )
      }
      .flowOn(Dispatchers.Default)
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScheduleUiState(),
      )

  init {
    viewModelScope.launch {
      repository.ensureCategoriesSeeded()
      val removedDuplicates = repository.removeExactDuplicateTasks()
      val calResult = repository.deduplicateSyncedCalendarEventsDetailed()
      if (removedDuplicates > 0 || calResult.deletedIds.isNotEmpty() || calResult.blockedCount > 0) {
        _snackbarMessage.value =
          buildDuplicateCleanupMessage(removedDuplicates, calResult.deletedIds.size, calResult.blockedCount)
      }
    }
    refreshCalendarViewData()
  }

  fun scanAndCleanDuplicateTasks() {
    viewModelScope.launch {
      val removedTasks = repository.removeExactDuplicateTasks()
      val calResult = repository.deduplicateSyncedCalendarEventsDetailed()
      _snackbarMessage.value =
        if (removedTasks > 0 || calResult.deletedIds.isNotEmpty() || calResult.blockedCount > 0) {
          buildDuplicateCleanupMessage(removedTasks, calResult.deletedIds.size, calResult.blockedCount)
        } else {
          "目前沒有完全重複的排程或日曆事件"
        }
      if (calResult.deletedIds.isNotEmpty()) {
        refreshCalendarViewData()
      }
    }
  }

  private fun buildDuplicateCleanupMessage(
    removedTasks: Int,
    removedCalendarEvents: Int,
    blockedCalendarEvents: Int = 0,
  ): String {
    val parts = mutableListOf<String>()
    if (removedTasks > 0) parts.add("$removedTasks 筆排程")
    if (removedCalendarEvents > 0) parts.add("$removedCalendarEvents 筆日曆重複事件")
    val base = if (parts.isNotEmpty()) "已清理 ${parts.joinToString("、")}" else "未清理可刪除項目"
    return if (blockedCalendarEvents > 0) {
      "$base（系統限制未刪 $blockedCalendarEvents 筆）"
    } else {
      base
    }
  }

  fun enterSelectionMode(taskId: Long) {
    _selectedTaskIds.update { it + taskId }
  }

  fun toggleTaskSelection(taskId: Long) {
    _selectedTaskIds.update { current ->
      if (taskId in current) current - taskId else current + taskId
    }
  }

  fun toggleSelectAllVisible() {
    val visibleIds = uiState.value.tasks.map { it.id }.toSet()
    if (visibleIds.isEmpty()) return
    _selectedTaskIds.update { current ->
      if (visibleIds.all { it in current }) emptySet() else visibleIds
    }
  }

  fun clearSelection() {
    _selectedTaskIds.value = emptySet()
  }

  fun applyBatchEdit(
    categoryKey: String?,
    priority: TaskPriority?,
    updateCourseName: Boolean,
    courseName: String,
    isCompleted: Boolean?,
    syncEnabled: Boolean?,
  ) {
    val targets = _selectedTaskIds.value
    if (targets.isEmpty()) return
    viewModelScope.launch {
      val result =
        repository.batchUpdateTasks(
          taskIds = targets,
          categoryKey = categoryKey,
          priority = priority,
          updateCourseName = updateCourseName,
          courseName = courseName,
          isCompleted = isCompleted,
          syncEnabled = syncEnabled,
        )
      clearSelection()
      refreshCalendarViewData()
      val dupSuffix =
        if (result.removedDuplicatesCount > 0) "，並清理 ${result.removedDuplicatesCount} 筆重複"
        else ""
      _lastDeletedTasks.value = emptyList()
      _lastDeletedTask.value = null
      _snackbarMessage.value = "已批量更新 ${result.updatedCount} 項排程$dupSuffix"
    }
  }

  fun toggleBatchComplete() {
    val targets = _selectedTaskIds.value
    if (targets.isEmpty()) return
    val selectedTasks = uiState.value.allActiveTasks.filter { it.id in targets }
    val targetCompleted = selectedTasks.any { !it.isCompleted }
    applyBatchEdit(
      categoryKey = null,
      priority = null,
      updateCourseName = false,
      courseName = "",
      isCompleted = targetCompleted,
      syncEnabled = null,
    )
  }

  fun deleteSelectedTasks() {
    val targets = _selectedTaskIds.value
    if (targets.isEmpty()) return
    viewModelScope.launch {
      val deleted = repository.batchDeleteTasks(targets)
      clearSelection()
      refreshCalendarViewData()
      if (deleted.isNotEmpty()) {
        _lastDeletedTasks.value = deleted
        _lastDeletedTask.value = deleted.first()
        _snackbarMessage.value = "已移除 ${deleted.size} 項排程"
      }
    }
  }

  fun setViewMode(mode: ScheduleViewMode) {
    viewMode.value = mode
    if (mode == ScheduleViewMode.CALENDAR) {
      refreshCalendarViewData()
    }
  }

  fun previousMonth() {
    val (y, m) = displayedYearMonth.value
    val cal = Calendar.getInstance().apply { set(y, m, 1) }
    cal.add(Calendar.MONTH, -1)
    displayedYearMonth.value = cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    refreshCalendarViewData()
  }

  fun nextMonth() {
    val (y, m) = displayedYearMonth.value
    val cal = Calendar.getInstance().apply { set(y, m, 1) }
    cal.add(Calendar.MONTH, 1)
    displayedYearMonth.value = cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    refreshCalendarViewData()
  }

  fun jumpToToday() {
    val now = Calendar.getInstance()
    displayedYearMonth.value = now.get(Calendar.YEAR) to now.get(Calendar.MONTH)
    selectedDateKey.value = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.time)
    refreshCalendarViewData()
  }

  fun selectDate(dateKey: String) {
    selectedDateKey.value = dateKey
  }

  fun setCalendarVisible(calendarId: Long, visible: Boolean) {
    viewModelScope.launch {
      repository.setCalendarVisible(calendarId, visible)
      loadEventsForDisplayedMonth()
    }
  }

  fun showAllCalendars() {
    viewModelScope.launch {
      repository.showAllCalendars()
      loadEventsForDisplayedMonth()
    }
  }

  fun setGanttZoomRange(range: GanttZoomRange) {
    ganttZoomRange.value = range
  }

  fun shiftGanttWindow(deltaDays: Int) {
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = ganttWindowStartMillis.value
        add(Calendar.DAY_OF_YEAR, deltaDays)
      }
    ganttWindowStartMillis.value = startOfDayMillis(cal.timeInMillis)
  }

  fun jumpGanttToToday() {
    ganttWindowStartMillis.value = defaultGanttStartMillis()
  }

  fun jumpGanttToTask(task: StudyTaskEntity) {
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = task.startTimeMillis
        add(Calendar.DAY_OF_YEAR, -1)
      }
    ganttWindowStartMillis.value = startOfDayMillis(cal.timeInMillis)
  }

  fun loadMoreTasks() {
    visibleTaskLimit.update { it + SCHEDULE_PAGE_SIZE }
  }

  fun collapseTasks() {
    visibleTaskLimit.value = SCHEDULE_PAGE_SIZE
  }

  private fun resetVisibleLimit() {
    visibleTaskLimit.value = SCHEDULE_PAGE_SIZE
  }

  fun setSearchQuery(query: String) {
    filterState.update { it.copy(searchQuery = query) }
    resetVisibleLimit()
  }

  fun setCategoryFilter(categoryKey: String?) {
    filterState.update {
      it.copy(selectedCategories = if (categoryKey == null) emptySet() else setOf(categoryKey))
    }
    resetVisibleLimit()
  }

  fun toggleCategoryFilter(categoryKey: String) {
    filterState.update { current ->
      val next =
        if (categoryKey in current.selectedCategories) current.selectedCategories - categoryKey
        else current.selectedCategories + categoryKey
      current.copy(selectedCategories = next)
    }
    resetVisibleLimit()
  }

  fun togglePriorityFilter(priority: TaskPriority) {
    filterState.update { current ->
      val next =
        if (priority in current.selectedPriorities) current.selectedPriorities - priority
        else current.selectedPriorities + priority
      current.copy(selectedPriorities = next)
    }
    resetVisibleLimit()
  }

  fun setStatusFilter(status: TaskStatusFilter) {
    filterState.update { it.copy(statusFilter = status) }
    resetVisibleLimit()
  }

  fun setDueDateFilter(dueDate: TaskDueDateFilter) {
    filterState.update { it.copy(dueDateFilter = dueDate) }
    resetVisibleLimit()
  }

  fun toggleCourseFilter(course: String) {
    filterState.update { current ->
      val next =
        if (course in current.selectedCourses) current.selectedCourses - course
        else current.selectedCourses + course
      current.copy(selectedCourses = next)
    }
    resetVisibleLimit()
  }

  fun setSyncFilter(syncFilter: TaskSyncFilter) {
    filterState.update { it.copy(syncFilter = syncFilter) }
    resetVisibleLimit()
  }

  fun setSortOption(sortOption: TaskSortOption) {
    filterState.update { it.copy(sortOption = sortOption) }
    resetVisibleLimit()
  }

  fun resetFilters(keepSearch: Boolean = true) {
    filterState.update { current ->
      ScheduleFilterState(searchQuery = if (keepSearch) current.searchQuery else "")
    }
    resetVisibleLimit()
  }

  fun toggleShowCompleted() {
    filterState.update { current ->
      val nextStatus =
        if (current.statusFilter == TaskStatusFilter.UNFINISHED) TaskStatusFilter.ALL
        else TaskStatusFilter.UNFINISHED
      current.copy(statusFilter = nextStatus)
    }
    resetVisibleLimit()
  }

  fun refreshPermissions() {
    permissionRefreshTrigger.value++
    refreshCalendarViewData()
  }

  fun refreshCalendarViewData() {
    if (!repository.hasReadCalendarPermission()) {
      allDeviceCalendars.value = emptyList()
      calendarEvents.value = emptyList()
      return
    }
    viewModelScope.launch {
      if (repository.hasCalendarPermissions()) {
        repository.ensureDedicatedCalendar()
      }
      val cals = repository.loadAllCalendars()
      allDeviceCalendars.value = cals
      loadEventsForDisplayedMonth(cals)
    }
  }

  private suspend fun loadEventsForDisplayedMonth(
    cals: List<DeviceCalendarInfo> = allDeviceCalendars.value
  ) {
    if (!repository.hasReadCalendarPermission() || cals.isEmpty()) {
      calendarEvents.value = emptyList()
      return
    }
    isLoadingCalendarEvents.value = true
    val hiddenIds = repository.getPreferencesSnapshot().hiddenCalendarIds
    val visibleCals = cals.filter { it.id.toString() !in hiddenIds }
    val visibleIds = visibleCals.map { it.id }.toSet()
    val calendarsById = visibleCals.associateBy { it.id }

    val (year, month) = displayedYearMonth.value
    val startCal =
      Calendar.getInstance().apply {
        set(year, month, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, -7)
      }
    val endCal =
      Calendar.getInstance().apply {
        set(year, month, 1, 23, 59, 59)
        set(Calendar.MILLISECOND, 999)
        set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        add(Calendar.DAY_OF_MONTH, 7)
      }

    calendarEvents.value =
      repository.loadCalendarInstances(
        visibleCalendarIds = visibleIds,
        calendarsById = calendarsById,
        windowStartMillis = startCal.timeInMillis,
        windowEndMillis = endCal.timeInMillis,
      )
    isLoadingCalendarEvents.value = false
  }

  fun saveTask(
    existingTask: StudyTaskEntity?,
    title: String,
    courseName: String,
    categoryKey: String,
    priority: TaskPriority,
    notes: String,
    startTimeMillis: Long,
    dueTimeMillis: Long,
    syncEnabled: Boolean,
    reminderMinutesBefore: Int?,
  ) {
    val trimmedTitle = title.trim()
    if (trimmedTitle.isEmpty()) return

    viewModelScope.launch {
      val safeStart = minOf(startTimeMillis, dueTimeMillis)
      val safeEnd = maxOf(startTimeMillis, dueTimeMillis)
      val entity =
        (existingTask
            ?: StudyTaskEntity(
              title = trimmedTitle,
              startTimeMillis = safeStart,
              dueTimeMillis = safeEnd,
            ))
          .copy(
            title = trimmedTitle,
            courseName = courseName.trim(),
            categoryKey = categoryKey,
            priority = priority,
            notes = notes.trim(),
            startTimeMillis = safeStart,
            dueTimeMillis = safeEnd,
            syncEnabled = syncEnabled,
            reminderMinutesBefore = reminderMinutesBefore,
          )
      val activeTasks = repository.getActiveTasksOnce()
      if (existingTask == null) {
        val exactDuplicates =
          TaskConflictDetector.findExactDuplicatesForCandidate(
            candidate = entity,
            existingTasks = activeTasks,
          )
        if (exactDuplicates.isNotEmpty()) {
          _snackbarMessage.value = "已存在完全相同的排程「$trimmedTitle」，已避免重複新增"
          return@launch
        }
      }
      val savedId = repository.saveTask(entity)
      val removedDuplicates = repository.removeExactDuplicateTasks()
      val timeConflictCount =
        TaskConflictDetector.findTimeConflictsForCandidate(
          startTimeMillis = safeStart,
          dueTimeMillis = safeEnd,
          excludeTaskId = existingTask?.id ?: savedId,
          existingTasks = activeTasks,
        ).size
      refreshCalendarViewData()
      val conflictSuffix =
        if (timeConflictCount > 0) "（與 $timeConflictCount 項排程時段衝突）" else ""
      val dedupSuffix =
        if (removedDuplicates > 0) "，並清理 $removedDuplicates 筆重複排程" else ""
      _snackbarMessage.value =
        if (existingTask == null) {
          if (syncEnabled && repository.hasCalendarPermissions()) {
            "已新增排程「$trimmedTitle」並放入獨立「學程規劃」日曆$conflictSuffix"
          } else {
            "已新增學習排程「$trimmedTitle」$conflictSuffix"
          }
        } else {
          "已更新排程「$trimmedTitle」$dedupSuffix$conflictSuffix"
        }
    }
  }

  fun createCategory(name: String, colorHex: Long) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      repository.createCategory(clean, colorHex)
      _snackbarMessage.value = "已新增類型「$clean」"
    }
  }

  fun updateCategory(categoryKey: String, name: String, colorHex: Long) {
    val clean = name.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      repository.updateCategory(categoryKey, clean, colorHex)
      _snackbarMessage.value = "已更新類型「$clean」"
    }
  }

  fun deleteCategory(categoryKey: String) {
    viewModelScope.launch {
      val deleted = repository.deleteCategory(categoryKey)
      if (deleted) {
        filterState.update { current ->
          current.copy(selectedCategories = current.selectedCategories - categoryKey)
        }
        _snackbarMessage.value = "已刪除類型，相關排程已歸類回「其他」"
      } else {
        _snackbarMessage.value = "仍有排程使用「其他」，無法刪除該類型"
      }
    }
  }

  fun toggleTaskCompleted(task: StudyTaskEntity) {
    viewModelScope.launch {
      val next = !task.isCompleted
      repository.toggleTaskCompleted(task.id, next)
    }
  }

  fun toggleChecklistItem(task: StudyTaskEntity, itemIndex: Int) {
    viewModelScope.launch {
      val updatedNotes = NotesChecklistCodec.toggleItemAt(task.notes, itemIndex)
      if (updatedNotes != task.notes) {
        repository.saveTask(task.copy(notes = updatedNotes))
      }
    }
  }

  fun deleteTask(task: StudyTaskEntity) {
    viewModelScope.launch {
      repository.deleteTask(task.id)
      refreshCalendarViewData()
      _lastDeletedTasks.value = listOf(task)
      _lastDeletedTask.value = task
      _snackbarMessage.value = "已移除「${task.title}」"
    }
  }

  fun undoLastDelete() {
    val tasks = _lastDeletedTasks.value.ifEmpty { listOfNotNull(_lastDeletedTask.value) }
    if (tasks.isEmpty()) return
    _lastDeletedTasks.value = emptyList()
    _lastDeletedTask.value = null
    viewModelScope.launch {
      repository.restoreTasks(tasks)
      refreshCalendarViewData()
      _snackbarMessage.value =
        if (tasks.size == 1) "已復原「${tasks.first().title}」"
        else "已復原 ${tasks.size} 項排程"
    }
  }

  fun syncNow() {
    if (isSyncing.value) return
    viewModelScope.launch {
      isSyncing.value = true
      val result = repository.syncWithLocalCalendar()
      isSyncing.value = false
      refreshCalendarViewData()
      _lastDeletedTasks.value = emptyList()
      _lastDeletedTask.value = null
      _snackbarMessage.value = result.message
    }
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
    _lastDeletedTasks.value = emptyList()
    _lastDeletedTask.value = null
  }

  fun updateImportInput(text: String) {
    val liveCategories = uiState.value.categories
    _importState.update { current ->
      current.copy(
        rawInput = text,
        fileMessage = null,
        preview =
          if (text.isBlank()) null
          else ScheduleBatchParser.parse(text, current.selectedFormat, current.syncEnabled, liveCategories),
      )
    }
  }

  fun selectImportFormat(format: ScheduleImportFormat) {
    val liveCategories = uiState.value.categories
    _importState.update { current ->
      current.copy(
        selectedFormat = format,
        preview =
          if (current.rawInput.isBlank()) null
          else ScheduleBatchParser.parse(current.rawInput, format, current.syncEnabled, liveCategories),
      )
    }
  }

  fun setImportSyncEnabled(enabled: Boolean) {
    val liveCategories = uiState.value.categories
    _importState.update { current ->
      current.copy(
        syncEnabled = enabled,
        preview =
          if (current.rawInput.isBlank()) null
          else ScheduleBatchParser.parse(current.rawInput, current.selectedFormat, enabled, liveCategories),
      )
    }
  }

  fun loadSampleCsvImport() {
    val sample = ScheduleBatchParser.sampleCsv()
    val liveCategories = uiState.value.categories
    _importState.update { current ->
      current.copy(
        rawInput = sample,
        selectedFormat = ScheduleImportFormat.CSV,
        fileMessage = "已填入 CSV 排程範例",
        preview = ScheduleBatchParser.parse(sample, ScheduleImportFormat.CSV, current.syncEnabled, liveCategories),
      )
    }
  }

  fun loadSampleJsonImport() {
    val sample = ScheduleBatchParser.sampleJson()
    val liveCategories = uiState.value.categories
    _importState.update { current ->
      current.copy(
        rawInput = sample,
        selectedFormat = ScheduleImportFormat.JSON,
        fileMessage = "已填入 JSON 排程範例",
        preview = ScheduleBatchParser.parse(sample, ScheduleImportFormat.JSON, current.syncEnabled, liveCategories),
      )
    }
  }

  fun readScheduleFileFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val readResult =
        withContext(Dispatchers.IO) {
          runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
              BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
            } ?: ""
          }
        }

      readResult
        .onSuccess { content ->
          if (content.isBlank()) {
            _importState.update {
              it.copy(fileMessage = "選擇的檔案沒有內容，請確認為 UTF-8 CSV 或 JSON 檔案。")
            }
          } else {
            val trimmed = content.removePrefix("\uFEFF").trim()
            val guessedFormat =
              if (trimmed.startsWith("{") || trimmed.startsWith("[")) ScheduleImportFormat.JSON
              else ScheduleImportFormat.CSV
            val liveCategories = uiState.value.categories
            _importState.update { current ->
              current.copy(
                rawInput = content,
                selectedFormat = guessedFormat,
                fileMessage = "已載入檔案（偵測為 ${guessedFormat.label}）",
                preview = ScheduleBatchParser.parse(content, guessedFormat, current.syncEnabled, liveCategories),
              )
            }
          }
        }
        .onFailure { err ->
          _importState.update {
            it.copy(fileMessage = "讀取檔案失敗：${err.localizedMessage ?: "未知錯誤"}")
          }
        }
    }
  }

  fun confirmBatchImport(): Boolean {
    val current = _importState.value
    val tasksToImport =
      current.preview?.tasks.orEmpty().map { it.copy(syncEnabled = current.syncEnabled) }
    if (tasksToImport.isEmpty()) {
      _importState.update { it.copy(fileMessage = "沒有可匯入的有效排程資料") }
      return false
    }

    val precheckAnalysis =
      TaskConflictDetector.analyzeBatchImport(
        candidates = tasksToImport,
        existingTasks = uiState.value.allActiveTasks,
      )
    if (precheckAnalysis.uniqueTasks.isEmpty()) {
      _importState.update {
        it.copy(
          fileMessage = "這 ${precheckAnalysis.duplicateCount} 筆排程皆已完全重複，已略過匯入"
        )
      }
      return false
    }

    viewModelScope.launch {
      val latestActive = repository.getActiveTasksOnce()
      val analysis =
        TaskConflictDetector.analyzeBatchImport(
          candidates = tasksToImport,
          existingTasks = latestActive,
        )
      analysis.uniqueTasks.forEach { task ->
        repository.saveTask(task)
      }
      val extraRemoved = repository.removeExactDuplicateTasks()
      refreshCalendarViewData()
      _importState.value = ScheduleImportUiState(syncEnabled = current.syncEnabled)
      val skippedTotal = analysis.duplicateCount + extraRemoved
      val importedCount = analysis.uniqueTasks.size
      val baseMessage =
        if (current.syncEnabled && repository.hasCalendarPermissions()) {
          "已批次匯入 $importedCount 筆排程並同步至本機日曆"
        } else {
          "已批次匯入 $importedCount 筆學習排程"
        }
      val details = buildList {
        if (skippedTotal > 0) add("已略過 $skippedTotal 筆重複")
        if (analysis.conflictCount > 0) add("${analysis.conflictCount} 筆時段衝突")
      }
      _snackbarMessage.value =
        if (details.isEmpty()) baseMessage else "$baseMessage（${details.joinToString("、")}）"
    }
    return true
  }

  private data class CalendarDisplayState(
    val viewMode: ScheduleViewMode,
    val year: Int,
    val month: Int,
    val selectedDateKey: String,
    val calendars: List<DeviceCalendarInfo>,
    val events: List<LocalCalendarEvent>,
    val isLoading: Boolean,
    val ganttStartMillis: Long,
    val ganttZoomRange: GanttZoomRange,
  )
}

private fun defaultGanttStartMillis(): Long {
  val cal = Calendar.getInstance()
  cal.add(Calendar.DAY_OF_YEAR, -1)
  return startOfDayMillis(cal.timeInMillis)
}

private fun startOfDayMillis(millis: Long): Long {
  val cal =
    Calendar.getInstance().apply {
      timeInMillis = millis
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
  return cal.timeInMillis
}
