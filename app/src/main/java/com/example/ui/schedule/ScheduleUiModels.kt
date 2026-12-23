package com.example.ui.schedule

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.data.model.SyncPreferencesState
import com.example.domain.ExamCountdownItem
import com.example.domain.FreeTimeGap
import com.example.domain.NextClassInfo
import com.example.domain.ScheduleBatchParseResult
import com.example.domain.ScheduleImportFormat
import com.example.domain.SmartGapSuggestion
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ScheduleViewMode(val label: String) {
  LIST("清單"),
  TODAY("今日"),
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
  val completedPomodoroCounts: Map<Long, Int> = emptyMap(),
  val nextClassInfo: NextClassInfo? = null,
  val upcomingExams: List<ExamCountdownItem> = emptyList(),
  val semesterWeekNumber: Int? = null,
  val todayCourses: List<CourseScheduleEntity> = emptyList(),
  val todayFreeGaps: List<FreeTimeGap> = emptyList(),
  val smartGapSuggestions: List<SmartGapSuggestion> = emptyList(),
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

internal fun defaultGanttStartMillis(): Long {
  val cal = Calendar.getInstance()
  cal.add(Calendar.DAY_OF_YEAR, -1)
  return startOfDayMillis(cal.timeInMillis)
}

internal fun startOfDayMillis(millis: Long): Long {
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
