package com.example.ui.schedule

import com.example.data.local.StudyTaskEntity
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.data.repository.StudyRepository
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal data class CalendarDisplayState(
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

internal class ScheduleCalendarDelegate(
  private val repository: StudyRepository,
  private val scope: CoroutineScope,
) {
  private val viewMode = MutableStateFlow(ScheduleViewMode.LIST)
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

  private val baseFlow =
    combine(
      viewMode,
      displayedYearMonth,
      selectedDateKey,
      allDeviceCalendars,
      calendarEvents,
    ) { mode, ym, selDate, cals, events ->
      CalendarDisplayState(
        viewMode = mode,
        year = ym.first,
        month = ym.second,
        selectedDateKey = selDate,
        calendars = cals,
        events = events,
        isLoading = false,
        ganttStartMillis = 0L,
        ganttZoomRange = GanttZoomRange.TWO_WEEKS,
      )
    }

  val displayStateFlow: Flow<CalendarDisplayState> =
    combine(
      baseFlow,
      isLoadingCalendarEvents,
      ganttWindowStartMillis,
      ganttZoomRange,
    ) { base, loading, ganttStart, ganttRange ->
      base.copy(
        isLoading = loading,
        ganttStartMillis = ganttStart,
        ganttZoomRange = ganttRange,
      )
    }

  fun setViewMode(mode: ScheduleViewMode) {
    viewMode.value = mode
    if (mode == ScheduleViewMode.CALENDAR || mode == ScheduleViewMode.TODAY) {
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
    scope.launch {
      repository.setCalendarVisible(calendarId, visible)
      loadEventsForDisplayedMonth()
    }
  }

  fun showAllCalendars() {
    scope.launch {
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

  fun refreshCalendarViewData() {
    if (!repository.hasReadCalendarPermission()) {
      allDeviceCalendars.value = emptyList()
      calendarEvents.value = emptyList()
      return
    }
    scope.launch {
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
}
