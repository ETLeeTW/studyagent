package com.example.ui.schedule

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.StudyTaskEntity
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScheduleUiState(
  val tasks: List<StudyTaskEntity> = emptyList(),
  val selectedCategory: TaskCategory? = null,
  val showCompleted: Boolean = true,
  val courseSuggestions: List<String> = emptyList(),
  val syncPreferences: SyncPreferencesState = SyncPreferencesState(),
  val hasCalendarPermissions: Boolean = false,
  val isSyncing: Boolean = false,
  val unfinishedCount: Int = 0,
  val completedCount: Int = 0,
  val overdueCount: Int = 0,
)

class ScheduleViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val selectedCategory = MutableStateFlow<TaskCategory?>(null)
  private val showCompleted = MutableStateFlow(true)
  private val isSyncing = MutableStateFlow(false)
  private val permissionRefreshTrigger = MutableStateFlow(0)

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage

  val uiState: StateFlow<ScheduleUiState> =
    combine(
        repository.activeTasks,
        repository.allCourses,
        repository.syncPreferences,
        selectedCategory,
        showCompleted,
        isSyncing,
        permissionRefreshTrigger,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allTasks = values[0] as List<StudyTaskEntity>
        @Suppress("UNCHECKED_CAST")
        val courses = values[1] as List<com.example.data.local.CourseScheduleEntity>
        val prefs = values[2] as SyncPreferencesState
        val catFilter = values[3] as TaskCategory?
        val showDone = values[4] as Boolean
        val syncing = values[5] as Boolean

        val now = System.currentTimeMillis()
        val unfinished = allTasks.count { !it.isCompleted }
        val completed = allTasks.count { it.isCompleted }
        val overdue = allTasks.count { !it.isCompleted && it.dueTimeMillis < now }

        val filtered =
          allTasks.filter { task ->
            val catMatch = catFilter == null || task.category == catFilter
            val doneMatch = showDone || !task.isCompleted
            catMatch && doneMatch
          }

        ScheduleUiState(
          tasks = filtered,
          selectedCategory = catFilter,
          showCompleted = showDone,
          courseSuggestions = courses.map { it.courseName }.distinct(),
          syncPreferences = prefs,
          hasCalendarPermissions = repository.hasCalendarPermissions(),
          isSyncing = syncing,
          unfinishedCount = unfinished,
          completedCount = completed,
          overdueCount = overdue,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScheduleUiState(),
      )

  fun setCategoryFilter(category: TaskCategory?) {
    selectedCategory.value = category
  }

  fun toggleShowCompleted() {
    showCompleted.value = !showCompleted.value
  }

  fun refreshPermissions() {
    permissionRefreshTrigger.value++
  }

  fun saveTask(
    existingTask: StudyTaskEntity?,
    title: String,
    courseName: String,
    category: TaskCategory,
    priority: TaskPriority,
    notes: String,
    startTimeMillis: Long,
    dueTimeMillis: Long,
    syncEnabled: Boolean,
  ) {
    val trimmedTitle = title.trim()
    if (trimmedTitle.isEmpty()) return

    viewModelScope.launch {
      val safeStart = minOf(startTimeMillis, dueTimeMillis)
      val safeEnd = maxOf(startTimeMillis, dueTimeMillis)
      val entity =
        (existingTask ?: StudyTaskEntity(title = trimmedTitle, startTimeMillis = safeStart, dueTimeMillis = safeEnd))
          .copy(
            title = trimmedTitle,
            courseName = courseName.trim(),
            category = category,
            priority = priority,
            notes = notes.trim(),
            startTimeMillis = safeStart,
            dueTimeMillis = safeEnd,
            syncEnabled = syncEnabled,
          )
      repository.saveTask(entity)
      _snackbarMessage.value = if (existingTask == null) "已新增學習排程「$trimmedTitle」" else "已更新排程「$trimmedTitle」"
    }
  }

  fun toggleTaskCompleted(task: StudyTaskEntity) {
    viewModelScope.launch {
      val next = !task.isCompleted
      repository.toggleTaskCompleted(task.id, next)
    }
  }

  fun deleteTask(task: StudyTaskEntity) {
    viewModelScope.launch {
      repository.deleteTask(task.id)
      _snackbarMessage.value = "已刪除「${task.title}」"
    }
  }

  fun syncNow() {
    if (isSyncing.value) return
    viewModelScope.launch {
      isSyncing.value = true
      val result = repository.syncWithLocalCalendar()
      isSyncing.value = false
      _snackbarMessage.value = result.message
    }
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }
}
