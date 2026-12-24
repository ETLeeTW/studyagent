package com.example.ui.schedule

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.local.TaskTemplateEntity
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.domain.CsvTimetableParser
import com.example.domain.FreeGapFinder
import com.example.domain.NotesChecklistCodec
import com.example.domain.ScheduleImportFormat
import com.example.domain.SpacedRepetitionHelper
import com.example.domain.SpacedRepetitionPreset
import com.example.domain.StudyDigestCalculator
import com.example.domain.TaskConflictDetector
import java.util.Calendar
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

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val filterState = MutableStateFlow(ScheduleFilterState())
  private val visibleTaskLimit = MutableStateFlow(SCHEDULE_PAGE_SIZE)
  private val isSyncing = MutableStateFlow(false)
  private val permissionRefreshTrigger = MutableStateFlow(0)

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage

  private val _selectedTaskIds = MutableStateFlow<Set<Long>>(emptySet())
  private val _lastDeletedTasks = MutableStateFlow<List<StudyTaskEntity>>(emptyList())
  private val _lastDeletedTask = MutableStateFlow<StudyTaskEntity?>(null)
  val lastDeletedTask: StateFlow<StudyTaskEntity?> = _lastDeletedTask.asStateFlow()

  private val calendarDelegate =
    ScheduleCalendarDelegate(
      repository = repository,
      scope = viewModelScope,
    )

  private val importDelegate =
    ScheduleBatchImportDelegate(
      repository = repository,
      scope = viewModelScope,
      categoriesProvider = { uiState.value.categories },
      activeTasksProvider = { uiState.value.allActiveTasks },
      onImportCompleted = { calendarDelegate.refreshCalendarViewData() },
      onMessage = { message -> _snackbarMessage.value = message },
    )

  val importState: StateFlow<ScheduleImportUiState> = importDelegate.importState

  private data class ScheduleSourceSnapshot(
    val tasks: List<StudyTaskEntity>,
    val categories: List<TaskCategoryEntity>,
    val courses: List<CourseScheduleEntity>,
    val focusSessions: List<PomodoroSessionEntity>,
    val prefs: SyncPreferencesState,
  )

  private data class ScheduleMetaSnapshot(
    val filters: ScheduleFilterState,
    val isSyncing: Boolean,
    val permissionRefresh: Int,
    val visibleLimit: Int,
    val selectedIds: Set<Long>,
  )

  private val scheduleSourceFlow =
    combine(
      repository.activeTasks,
      repository.allCategories,
      repository.allCourses,
      repository.allFocusSessions,
      repository.syncPreferences,
    ) { allTasks, rawCategories, courses, focusSessions, prefs ->
      ScheduleSourceSnapshot(allTasks, rawCategories, courses, focusSessions, prefs)
    }

  private val scheduleMetaFlow =
    combine(
      filterState,
      isSyncing,
      permissionRefreshTrigger,
      visibleTaskLimit,
      _selectedTaskIds,
    ) { filters, syncing, permTrigger, limit, selectedIds ->
      ScheduleMetaSnapshot(filters, syncing, permTrigger, limit, selectedIds)
    }

  val uiState: StateFlow<ScheduleUiState> =
    combine(
        scheduleSourceFlow,
        scheduleMetaFlow,
        calendarDelegate.displayStateFlow,
        repository.allTaskTemplates,
      ) { source, meta, calState, taskTemplates ->
        val allTasks = source.tasks
        val rawCategories = source.categories
        val courses = source.courses
        val focusSessions = source.focusSessions
        val prefs = source.prefs
        val filters = meta.filters
        val syncing = meta.isSyncing
        val limit = meta.visibleLimit.coerceAtLeast(SCHEDULE_PAGE_SIZE)
        val validActiveIds = allTasks.map { it.id }.toSet()
        val selectedIds = meta.selectedIds.intersect(validActiveIds)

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
        val completedPomodoroCounts =
          focusSessions.mapNotNull { it.taskId }.groupingBy { it }.eachCount()
        val latestSemester = courses.map { it.semester }.distinct().sortedDescending().firstOrNull()
        val currentSemesterCourses =
          if (latestSemester != null) courses.filter { it.semester == latestSemester } else courses
        val nextClassInfo = StudyDigestCalculator.findNextOrOngoingClass(currentSemesterCourses, now)
        val upcomingExams = StudyDigestCalculator.findUpcomingExams(allTasks, now)
        val semesterWeekNumber =
          StudyDigestCalculator.computeSemesterWeekNumber(prefs.semesterStartDateMillis, now)
        val calNow = Calendar.getInstance().apply { timeInMillis = now }
        val todayIsoDay =
          when (calNow.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
          }
        val todayCourses =
          currentSemesterCourses
            .filter { it.dayOfWeek == todayIsoDay }
            .sortedBy { it.startMinuteOfDay }
        val todayFreeGaps =
          FreeGapFinder.findFreeGapsForDate(
            dateMillis = now,
            courses = currentSemesterCourses,
            activeTasks = allTasks,
            nowMillis = now,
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
          completedPomodoroCounts = completedPomodoroCounts,
          nextClassInfo = nextClassInfo,
          upcomingExams = upcomingExams,
          semesterWeekNumber = semesterWeekNumber,
          todayCourses = todayCourses,
          todayFreeGaps = todayFreeGaps,
          taskTemplates = taskTemplates,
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
      repository.ensureTemplatesSeeded()
      val removedDuplicates = repository.removeExactDuplicateTasks()
      val calResult = repository.deduplicateSyncedCalendarEventsDetailed()
      if (removedDuplicates > 0 || calResult.deletedIds.isNotEmpty() || calResult.blockedCount > 0) {
        _snackbarMessage.value =
          buildDuplicateCleanupMessage(removedDuplicates, calResult.deletedIds.size, calResult.blockedCount)
      }
    }
    calendarDelegate.refreshCalendarViewData()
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
        calendarDelegate.refreshCalendarViewData()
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

  internal fun applyBatchEdit(request: BatchEditRequest) {
    applyBatchEdit(
      categoryKey = request.categoryKey,
      priority = request.priority,
      updateCourseName = request.updateCourseName,
      courseName = request.courseName,
      isCompleted = request.isCompleted,
      syncEnabled = request.syncEnabled,
      shiftDays = request.shiftDays,
      fixedStartTimeMillis = request.fixedStartTimeMillis,
      fixedDueTimeMillis = request.fixedDueTimeMillis,
      updateReminder = request.updateReminder,
      reminderMinutesBefore = request.reminderMinutesBefore,
    )
  }

  fun applyBatchEdit(
    categoryKey: String?,
    priority: TaskPriority?,
    updateCourseName: Boolean,
    courseName: String,
    isCompleted: Boolean?,
    syncEnabled: Boolean?,
    shiftDays: Int? = null,
    fixedStartTimeMillis: Long? = null,
    fixedDueTimeMillis: Long? = null,
    updateReminder: Boolean = false,
    reminderMinutesBefore: Int? = null,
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
          shiftDays = shiftDays,
          fixedStartTimeMillis = fixedStartTimeMillis,
          fixedDueTimeMillis = fixedDueTimeMillis,
          updateReminder = updateReminder,
          reminderMinutesBefore = reminderMinutesBefore,
        )
      clearSelection()
      calendarDelegate.refreshCalendarViewData()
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
      calendarDelegate.refreshCalendarViewData()
      if (deleted.isNotEmpty()) {
        _lastDeletedTasks.value = deleted
        _lastDeletedTask.value = deleted.first()
        _snackbarMessage.value = "已移除 ${deleted.size} 項排程"
      }
    }
  }

  fun setViewMode(mode: ScheduleViewMode) = calendarDelegate.setViewMode(mode)

  fun previousMonth() = calendarDelegate.previousMonth()

  fun nextMonth() = calendarDelegate.nextMonth()

  fun jumpToToday() = calendarDelegate.jumpToToday()

  fun selectDate(dateKey: String) = calendarDelegate.selectDate(dateKey)

  fun setCalendarVisible(calendarId: Long, visible: Boolean) =
    calendarDelegate.setCalendarVisible(calendarId, visible)

  fun showAllCalendars() = calendarDelegate.showAllCalendars()

  fun setGanttZoomRange(range: GanttZoomRange) = calendarDelegate.setGanttZoomRange(range)

  fun shiftGanttWindow(deltaDays: Int) = calendarDelegate.shiftGanttWindow(deltaDays)

  fun jumpGanttToToday() = calendarDelegate.jumpGanttToToday()

  fun jumpGanttToTask(task: StudyTaskEntity) = calendarDelegate.jumpGanttToTask(task)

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
    calendarDelegate.refreshCalendarViewData()
  }

  fun refreshCalendarViewData() = calendarDelegate.refreshCalendarViewData()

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
    recurrenceRule: TaskRecurrence = TaskRecurrence.NONE,
    estimatedPomodoros: Int = 0,
    spacedRepetitionPreset: SpacedRepetitionPreset? = null,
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
            recurrenceRule = recurrenceRule,
            estimatedPomodoros = estimatedPomodoros.coerceIn(0, 20),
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
      var createdReviewCount = 0
      if (spacedRepetitionPreset != null) {
        val reviewCandidates =
          SpacedRepetitionHelper.generateReviewTasks(
            baseTask = entity.copy(id = savedId),
            preset = spacedRepetitionPreset,
            nowMillis = System.currentTimeMillis(),
          )
        val refreshedActive = repository.getActiveTasksOnce()
        reviewCandidates.forEach { reviewTask ->
          val dup =
            TaskConflictDetector.findExactDuplicatesForCandidate(
              candidate = reviewTask,
              existingTasks = refreshedActive,
            )
          if (dup.isEmpty()) {
            repository.saveTask(reviewTask)
            createdReviewCount++
          }
        }
      }
      val removedDuplicates = repository.removeExactDuplicateTasks()
      val timeConflictCount =
        TaskConflictDetector.findTimeConflictsForCandidate(
          startTimeMillis = safeStart,
          dueTimeMillis = safeEnd,
          excludeTaskId = existingTask?.id ?: savedId,
          existingTasks = activeTasks,
        ).size
      calendarDelegate.refreshCalendarViewData()
      val conflictSuffix =
        if (timeConflictCount > 0) "（與 $timeConflictCount 項排程時段衝突）" else ""
      val dedupSuffix =
        if (removedDuplicates > 0) "，並清理 $removedDuplicates 筆重複排程" else ""
      val reviewSuffix =
        if (createdReviewCount > 0) "，已建立 $createdReviewCount 筆間隔複習" else ""
      _snackbarMessage.value =
        if (existingTask == null) {
          if (syncEnabled && repository.hasCalendarPermissions()) {
            "已新增排程「$trimmedTitle」並放入獨立「學程規劃」日曆$reviewSuffix$conflictSuffix"
          } else {
            "已新增學習排程「$trimmedTitle」$reviewSuffix$conflictSuffix"
          }
        } else {
          "已更新排程「$trimmedTitle」$reviewSuffix$dedupSuffix$conflictSuffix"
        }
    }
  }

  fun shiftTaskDatesByDays(task: StudyTaskEntity, deltaDays: Int) {
    if (deltaDays == 0) return
    viewModelScope.launch {
      val ok = repository.rescheduleTaskByDays(task.id, deltaDays)
      if (ok) {
        calendarDelegate.refreshCalendarViewData()
        val directionLabel = if (deltaDays > 0) "延後 $deltaDays 天" else "提前 ${-deltaDays} 天"
        _snackbarMessage.value = "已將「${task.title}」$directionLabel"
      }
    }
  }

  fun saveCustomTemplate(
    name: String,
    defaultTitle: String,
    courseName: String,
    categoryKey: String,
    priority: TaskPriority,
    recurrenceRule: TaskRecurrence,
    estimatedPomodoros: Int,
    defaultDurationMinutes: Int,
    notes: String,
  ) {
    val cleanName = name.trim()
    val cleanTitle = defaultTitle.trim().ifEmpty { cleanName }
    if (cleanName.isEmpty()) return
    viewModelScope.launch {
      repository.saveCustomTemplate(
        TaskTemplateEntity(
          name = cleanName,
          description = "自訂排程範本",
          defaultTitle = cleanTitle,
          courseName = courseName.trim(),
          categoryKey = categoryKey,
          priority = priority,
          recurrenceRule = recurrenceRule,
          estimatedPomodoros = estimatedPomodoros.coerceIn(0, 20),
          defaultDurationMinutes = defaultDurationMinutes.coerceIn(15, 720),
          notes = notes.trim(),
          isBuiltIn = false,
        )
      )
      _snackbarMessage.value = "已儲存範本「$cleanName」"
    }
  }

  fun deleteTaskTemplate(templateId: Long) {
    viewModelScope.launch {
      repository.deleteTemplate(templateId)
      _snackbarMessage.value = "已刪除自訂範本"
    }
  }

  fun completeOnboarding() {
    viewModelScope.launch {
      repository.setHasCompletedOnboarding(true)
    }
  }

  fun applyOnboardingSetup(
    semester: String,
    semesterStartMillis: Long?,
    importSampleCourses: Boolean,
    focusMinutes: Int,
    dailyGoalMinutes: Int,
    reminderMinutesBefore: Int?,
  ) {
    viewModelScope.launch {
      val cleanSem = semester.trim().ifEmpty { "114-2" }
      repository.addSavedSemester(cleanSem)
      if (semesterStartMillis != null) {
        repository.setSemesterStartDateMillis(semesterStartMillis)
      }
      if (importSampleCourses) {
        val parsed = CsvTimetableParser.parse(CsvTimetableParser.SAMPLE_CSV, cleanSem)
        if (parsed.courses.isNotEmpty()) {
          val existing = repository.getAllCourses()
          val existingSigs =
            existing
              .map { listOf(it.semester, it.courseName.trim(), it.dayOfWeek, it.startMinuteOfDay) }
              .toSet()
          val newCourses =
            parsed.courses
              .map { it.copy(semester = cleanSem) }
              .filter {
                listOf(it.semester, it.courseName.trim(), it.dayOfWeek, it.startMinuteOfDay) !in
                  existingSigs
              }
          if (newCourses.isNotEmpty()) {
            repository.importCourses(newCourses, overwrite = false)
          }
        }
      }
      repository.setPomodoroFocusMinutes(focusMinutes)
      repository.setFocusGoals(dailyGoalMinutes, (dailyGoalMinutes * 5).coerceIn(60, 3000))
      repository.setDefaultReminderMinutesBefore(reminderMinutesBefore)
      repository.setHasCompletedOnboarding(true)
      _snackbarMessage.value = "已完成初始設定，祝你學習順利！"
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
      val spawned = repository.toggleTaskCompletedAndSpawnNext(task.id, next)
      if (spawned != null) {
        calendarDelegate.refreshCalendarViewData()
        _lastDeletedTasks.value = emptyList()
        _lastDeletedTask.value = null
        _snackbarMessage.value = "已完成「${task.title}」，已自動建立下次循環排程"
      }
    }
  }

  fun rescheduleOverdueTask(task: StudyTaskEntity) {
    viewModelScope.launch {
      val ok = repository.rescheduleTaskToToday(task.id)
      if (ok) {
        calendarDelegate.refreshCalendarViewData()
        _lastDeletedTasks.value = emptyList()
        _lastDeletedTask.value = null
        _snackbarMessage.value = "已將「${task.title}」順延重新排定"
      }
    }
  }

  fun rescheduleAllOverdueTasks() {
    viewModelScope.launch {
      val count = repository.rescheduleAllOverdueTasks()
      if (count > 0) {
        calendarDelegate.refreshCalendarViewData()
        _lastDeletedTasks.value = emptyList()
        _lastDeletedTask.value = null
        _snackbarMessage.value = "已將 $count 項逾期任務順延重新排定"
      }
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
      calendarDelegate.refreshCalendarViewData()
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
      calendarDelegate.refreshCalendarViewData()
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
      calendarDelegate.refreshCalendarViewData()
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

  fun updateImportInput(text: String) = importDelegate.updateImportInput(text)

  fun selectImportFormat(format: ScheduleImportFormat) = importDelegate.selectImportFormat(format)

  fun setImportSyncEnabled(enabled: Boolean) = importDelegate.setImportSyncEnabled(enabled)

  fun loadSampleCsvImport() = importDelegate.loadSampleCsvImport()

  fun loadSampleJsonImport() = importDelegate.loadSampleJsonImport()

  fun readScheduleFileFromUri(context: Context, uri: Uri) =
    importDelegate.readScheduleFileFromUri(context, uri)

  fun confirmBatchImport(): Boolean = importDelegate.confirmBatchImport()
}
