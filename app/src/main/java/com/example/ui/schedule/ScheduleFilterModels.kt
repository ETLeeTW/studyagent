package com.example.ui.schedule

import androidx.compose.runtime.Immutable
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskPriority
import java.util.Calendar

enum class TaskStatusFilter(val label: String) {
  ALL("全部"),
  UNFINISHED("未完成"),
  COMPLETED("已完成"),
  OVERDUE("已逾期"),
}

enum class TaskDueDateFilter(val label: String) {
  ALL("不限日期"),
  TODAY("今天到期"),
  NEXT_7_DAYS("7 天內"),
  NEXT_30_DAYS("30 天內"),
}

enum class TaskSyncFilter(val label: String) {
  ALL("全部"),
  SYNCED("已同步日曆"),
  UNSYNCED("未同步"),
}

enum class TaskSortOption(val label: String) {
  DUE_SOONEST("截止由近到遠"),
  DUE_LATEST("截止由遠到近"),
  PRIORITY_HIGH("優先度高到低"),
  RECENT_UPDATED("最近更新"),
}

@Immutable
data class ScheduleFilterState(
  val searchQuery: String = "",
  val selectedCategories: Set<String> = emptySet(),
  val selectedPriorities: Set<TaskPriority> = emptySet(),
  val statusFilter: TaskStatusFilter = TaskStatusFilter.ALL,
  val dueDateFilter: TaskDueDateFilter = TaskDueDateFilter.ALL,
  val selectedCourses: Set<String> = emptySet(),
  val syncFilter: TaskSyncFilter = TaskSyncFilter.ALL,
  val sortOption: TaskSortOption = TaskSortOption.DUE_SOONEST,
) {
  val activeFilterCount: Int
    get() {
      var count = 0
      count += selectedCategories.size
      count += selectedPriorities.size
      if (statusFilter != TaskStatusFilter.ALL) count++
      if (dueDateFilter != TaskDueDateFilter.ALL) count++
      count += selectedCourses.size
      if (syncFilter != TaskSyncFilter.ALL) count++
      if (sortOption != TaskSortOption.DUE_SOONEST) count++
      return count
    }

  val hasAnyFilterOrSearch: Boolean
    get() = searchQuery.isNotBlank() || activeFilterCount > 0

  val singleCategoryKeyOrNull: String?
    get() = selectedCategories.singleOrNull()
}

fun filterAndSortTasks(
  tasks: List<StudyTaskEntity>,
  filter: ScheduleFilterState,
  nowMillis: Long = System.currentTimeMillis(),
  categoriesByKey: Map<String, TaskCategoryEntity> = emptyMap(),
): List<StudyTaskEntity> {
  val query = filter.searchQuery.trim().lowercase()
  val endOfTodayMillis = endOfDayOffsetMillis(nowMillis, 0)
  val endOf7DaysMillis = endOfDayOffsetMillis(nowMillis, 6)
  val endOf30DaysMillis = endOfDayOffsetMillis(nowMillis, 29)
  val startOfTodayMillis = startOfDayOffsetMillis(nowMillis, 0)

  val matched =
    tasks.filter { task ->
      if (query.isNotEmpty()) {
        val categoryLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
        val haystack =
          listOf(task.title, task.courseName, task.notes, categoryLabel, task.priority.label)
            .joinToString(" ")
            .lowercase()
        if (!haystack.contains(query)) return@filter false
      }

      if (filter.selectedCategories.isNotEmpty() && task.categoryKey !in filter.selectedCategories) {
        return@filter false
      }

      if (filter.selectedPriorities.isNotEmpty() && task.priority !in filter.selectedPriorities) {
        return@filter false
      }

      val statusMatch =
        when (filter.statusFilter) {
          TaskStatusFilter.ALL -> true
          TaskStatusFilter.UNFINISHED -> !task.isCompleted
          TaskStatusFilter.COMPLETED -> task.isCompleted
          TaskStatusFilter.OVERDUE -> !task.isCompleted && task.dueTimeMillis < nowMillis
        }
      if (!statusMatch) return@filter false

      val dateMatch =
        when (filter.dueDateFilter) {
          TaskDueDateFilter.ALL -> true
          TaskDueDateFilter.TODAY -> task.dueTimeMillis in startOfTodayMillis..endOfTodayMillis
          TaskDueDateFilter.NEXT_7_DAYS -> task.dueTimeMillis in startOfTodayMillis..endOf7DaysMillis
          TaskDueDateFilter.NEXT_30_DAYS -> task.dueTimeMillis in startOfTodayMillis..endOf30DaysMillis
        }
      if (!dateMatch) return@filter false

      if (filter.selectedCourses.isNotEmpty()) {
        val course = task.courseName.trim()
        if (course !in filter.selectedCourses) return@filter false
      }

      val syncMatch =
        when (filter.syncFilter) {
          TaskSyncFilter.ALL -> true
          TaskSyncFilter.SYNCED -> task.calendarEventId != null
          TaskSyncFilter.UNSYNCED -> task.calendarEventId == null
        }
      syncMatch
    }

  return when (filter.sortOption) {
    TaskSortOption.DUE_SOONEST ->
      matched.sortedWith(compareBy<StudyTaskEntity> { it.isCompleted }.thenBy { it.dueTimeMillis })
    TaskSortOption.DUE_LATEST ->
      matched.sortedWith(compareBy<StudyTaskEntity> { it.isCompleted }.thenByDescending { it.dueTimeMillis })
    TaskSortOption.PRIORITY_HIGH ->
      matched.sortedWith(
        compareBy<StudyTaskEntity> { it.isCompleted }
          .thenBy { priorityRank(it.priority) }
          .thenBy { it.dueTimeMillis }
      )
    TaskSortOption.RECENT_UPDATED ->
      matched.sortedByDescending { it.updatedAtMillis }
  }
}

private fun priorityRank(priority: TaskPriority): Int =
  when (priority) {
    TaskPriority.HIGH -> 0
    TaskPriority.MEDIUM -> 1
    TaskPriority.LOW -> 2
  }

private fun startOfDayOffsetMillis(nowMillis: Long, dayOffset: Int): Long =
  Calendar.getInstance()
    .apply {
      timeInMillis = nowMillis
      add(Calendar.DAY_OF_YEAR, dayOffset)
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    .timeInMillis

private fun endOfDayOffsetMillis(nowMillis: Long, dayOffset: Int): Long =
  Calendar.getInstance()
    .apply {
      timeInMillis = nowMillis
      add(Calendar.DAY_OF_YEAR, dayOffset)
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
      set(Calendar.MILLISECOND, 999)
    }
    .timeInMillis
