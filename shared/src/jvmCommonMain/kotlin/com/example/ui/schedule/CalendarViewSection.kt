package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.LocalCalendarEvent
import com.example.ui.components.ExpressiveLoadMoreFooter
import com.example.ui.components.ExpressiveMorphingLoader
import com.example.ui.components.ExpressiveSegmentedSurface
import com.example.ui.components.ExpressiveSegmentedSwipeItem
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar

private val WEEKDAY_HEADERS = listOf("日", "一", "二", "三", "四", "五", "六")

private data class MonthCell(
  val dateKey: String,
  val dayOfMonth: Int,
  val inCurrentMonth: Boolean,
)

const val CALENDAR_DAY_PAGE_SIZE = 6

fun LazyListScope.calendarViewItems(
  uiState: ScheduleUiState,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onJumpToToday: () -> Unit,
  onSelectDate: (String) -> Unit,
  onOpenCalendarFilter: () -> Unit,
  onRequestCalendarPermission: () -> Unit,
  onTaskClick: (StudyTaskEntity) -> Unit,
  onTaskLongClick: (StudyTaskEntity) -> Unit = {},
  onDeleteTask: (StudyTaskEntity) -> Unit = {},
  onShiftTaskDates: (StudyTaskEntity, Int) -> Unit = { _, _ -> },
  dayItemLimit: Int = CALENDAR_DAY_PAGE_SIZE,
  onLoadMoreDayItems: () -> Unit = {},
  onCollapseDayItems: () -> Unit = {},
  supportsDeviceCalendarSync: Boolean = true,
) {
  if (supportsDeviceCalendarSync && !uiState.hasReadCalendarPermission) {
    item(key = "cal_perm_banner") {
      Box(modifier = Modifier.padding(bottom = 9.dp)) {
        Card(
          modifier = Modifier.fillMaxWidth().testTag("calendar_view_permission_card"),
          shape = MaterialTheme.shapes.large,
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer
            ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Security,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
              text = "授權讀取本機日曆",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.weight(1f),
            )
            Button(
              onClick = onRequestCalendarPermission,
              modifier = Modifier.testTag("calendar_view_grant_permission"),
            ) {
              Text("授權")
            }
          }
        }
      }
    }
  }

  item(key = "cal_month_grid") {
    Box(modifier = Modifier.padding(bottom = 9.dp)) {
      MonthlyCalendarCard(
        year = uiState.displayedYear,
        month = uiState.displayedMonth,
        selectedDateKey = uiState.selectedDateKey,
        allCalendars = uiState.allDeviceCalendars,
        hiddenCalendarIds = uiState.syncPreferences.hiddenCalendarIds,
        calendarEvents = uiState.calendarEvents,
        tasks = uiState.allActiveTasks,
        conflictingTaskIds = uiState.conflictingTaskIds,
        categoriesByKey = uiState.categoriesByKey,
        isLoadingEvents = uiState.isLoadingCalendarEvents,
        supportsDeviceCalendarSync = supportsDeviceCalendarSync,
        onPreviousMonth = onPreviousMonth,
        onNextMonth = onNextMonth,
        onJumpToToday = onJumpToToday,
        onSelectDate = onSelectDate,
        onOpenCalendarFilter = onOpenCalendarFilter,
      )
    }
  }

  val rawDayTasks =
    uiState.allActiveTasks.filter { task ->
      dateKeyOfMillis(task.startTimeMillis) == uiState.selectedDateKey
    }
  val dayTasks =
    rawDayTasks.distinctBy { task ->
      Triple(
        task.title.trim().replace('（', '(').replace('）', ')').replace(Regex("\\s+"), "").lowercase(),
        task.startTimeMillis,
        task.dueTimeMillis,
      )
    }
  val linkedTaskEventIds = dayTasks.mapNotNull { it.calendarEventId }.toSet()
  val dayTaskSigs =
    dayTasks.flatMap { task ->
      val safeEnd =
        if (task.dueTimeMillis > task.startTimeMillis) task.dueTimeMillis
        else task.startTimeMillis + 60 * 60 * 1000L
      val desc = task.notes.replace("\r\n", "\n").trim()
      val loc = task.courseName.trim()
      val rawSig =
        com.example.domain.CalendarEventSignature(
          title = task.title.trim(),
          description = desc,
          location = loc,
          startTimeMillis = task.startTimeMillis,
          endTimeMillis = safeEnd,
          allDay = false,
        )
      listOf(rawSig, rawSig.copy(title = task.calendarTitle(uiState.categoriesByKey).trim()))
    }.toSet()
  val dayTaskTitleTimes =
    dayTasks.map { task ->
      Triple(
        task.title.trim().replace(Regex("^\\[[^\\]]+]\\s*"), "").replace('（', '(').replace('）', ')').replace(Regex("\\s+"), "").lowercase(),
        task.startTimeMillis,
        task.dueTimeMillis,
      )
    }
  val dayEvents =
    com.example.domain.TaskConflictDetector.deduplicateEventsForDisplay(
      events = uiState.calendarEvents.filter { event -> eventFallsOnDate(event, uiState.selectedDateKey) },
      linkedEventIds = uiState.allActiveTasks.mapNotNull { it.calendarEventId }.toSet(),
    ).filter { event ->
      if (event.id in linkedTaskEventIds) return@filter false
      val sig = com.example.domain.TaskConflictDetector.eventSignature(event)
      if (sig in dayTaskSigs) return@filter false
      val normTitle =
        event.title.trim()
          .replace(Regex("^\\[[^\\]]+]\\s*"), "")
          .replace('（', '(')
          .replace('）', ')')
          .replace(Regex("\\s+"), "")
          .lowercase()
      dayTaskTitleTimes.none { (taskTitle, taskStart, taskEnd) ->
        normTitle == taskTitle &&
          (event.allDay || kotlin.math.abs(event.startTimeMillis - taskStart) <= 15 * 60_000L ||
            (event.startTimeMillis < taskEnd && taskStart < event.endTimeMillis))
      }
    }

  val totalDayCount = dayEvents.size + dayTasks.size
  val visibleEvents = dayEvents.take(dayItemLimit)
  val remainingForTasks = (dayItemLimit - visibleEvents.size).coerceAtLeast(0)
  val visibleTasks = dayTasks.take(remainingForTasks)
  val visibleTotal = visibleEvents.size + visibleTasks.size

  val dayConflictCount =
    dayTasks.count { !it.isCompleted && uiState.conflictingTaskIds[it.id]?.isNotEmpty() == true }

  item(key = "cal_selected_day_header") {
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 5.dp, start = 4.dp, end = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = uiState.selectedDateKey,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text =
          if (totalDayCount > visibleTotal) "顯示 $visibleTotal / $totalDayCount 項"
          else "$totalDayCount 項",
        style = MonoBadgeTextStyle,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  if (dayConflictCount > 0) {
    item(key = "cal_day_conflict_banner") {
      Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("cal_day_conflict_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Default.WarningAmber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = "當日有 $dayConflictCount 項排程時段重疊，可點選「順延1天」快速錯開。",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
          )
        }
      }
    }
  }

  if (totalDayCount == 0) {
    item(key = "cal_day_empty") {
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
      ) {
        Text(
          text = "無行程",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(18.dp),
        )
      }
    }
  } else {
    itemsIndexed(
      items = visibleEvents,
      key = { index, event -> "cal_event_${index}_${event.calendarId}_${event.id}" },
    ) { index, event ->
      LocalCalendarEventCard(
        event = event,
        index = index,
        totalCount = visibleTotal,
        modifier = Modifier.animateItem(),
      )
    }
    itemsIndexed(
      items = visibleTasks,
      key = { _, task -> "cal_task_${task.id}" },
    ) { index, task ->
      val groupIndex = visibleEvents.size + index
      val isSelected = task.id in uiState.selectedTaskIds
      ExpressiveSegmentedSwipeItem(
        index = groupIndex,
        totalCount = visibleTotal,
        onSwipeRemove = { onDeleteTask(task) },
        enableSwipe = !uiState.isSelectionMode,
        containerColor =
          if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
          else MaterialTheme.colorScheme.surfaceContainerLow,
        border =
          if (isSelected) BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
          else null,
        removeLabel = "移除",
        swipeTestTag = "cal_task_swipe_${task.id}",
        modifier = Modifier.animateItem(),
      ) { _ ->
        CalendarTaskAgendaCard(
          task = task,
          categoriesByKey = uiState.categoriesByKey,
          conflictCount = uiState.conflictingTaskIds[task.id]?.size ?: 0,
          isSelectionMode = uiState.isSelectionMode,
          isSelected = isSelected,
          onShiftNextDay =
            if (!uiState.isSelectionMode && !task.isCompleted) {
              { onShiftTaskDates(task, 1) }
            } else null,
          onClick = { onTaskClick(task) },
          onLongClick = { onTaskLongClick(task) },
        )
      }
    }
    if (totalDayCount > visibleTotal || totalDayCount > CALENDAR_DAY_PAGE_SIZE) {
      item(key = "cal_day_load_more_footer") {
        ExpressiveLoadMoreFooter(
          shownCount = visibleTotal,
          totalCount = totalDayCount,
          initialPageSize = CALENDAR_DAY_PAGE_SIZE,
          onLoadMore = onLoadMoreDayItems,
          onCollapse = onCollapseDayItems,
          loadMoreTestTag = "cal_load_more_button",
          collapseTestTag = "cal_collapse_button",
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyCalendarCard(
  year: Int,
  month: Int,
  selectedDateKey: String,
  allCalendars: List<DeviceCalendarInfo>,
  hiddenCalendarIds: Set<String>,
  calendarEvents: List<LocalCalendarEvent>,
  tasks: List<StudyTaskEntity>,
  conflictingTaskIds: Map<Long, List<Long>> = emptyMap(),
  categoriesByKey: Map<String, TaskCategoryEntity>,
  isLoadingEvents: Boolean,
  supportsDeviceCalendarSync: Boolean = true,
  onPreviousMonth: () -> Unit,
  onNextMonth: () -> Unit,
  onJumpToToday: () -> Unit,
  onSelectDate: (String) -> Unit,
  onOpenCalendarFilter: () -> Unit,
) {
  val todayKey = remember { StudyFormatters.formatDateKey(System.currentTimeMillis()) }
  val cells = remember(year, month) { buildMonthCells(year, month) }

  val conflictDates =
    remember(tasks, conflictingTaskIds) {
      buildSet {
        tasks.forEach { task ->
          if (!task.isCompleted && (conflictingTaskIds[task.id]?.isNotEmpty() == true)) {
            add(dateKeyOfMillis(task.startTimeMillis))
          }
        }
      }
    }

  val dotsByDate =
    remember(calendarEvents, tasks, categoriesByKey) {
      val map = mutableMapOf<String, MutableList<Color>>()
      calendarEvents.forEach { ev ->
        val key = dateKeyOfMillis(ev.startTimeMillis)
        val color =
          if (ev.calendarColor != 0) Color(ev.calendarColor or 0xFF000000.toInt())
          else Color(0xFF1B4965)
        map.getOrPut(key) { mutableListOf() }.add(color)
      }
      tasks.forEach { task ->
        val key = dateKeyOfMillis(task.startTimeMillis)
        map.getOrPut(key) { mutableListOf() }
          .add(StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey))
      }
      map
    }

  val visibleCount = allCalendars.count { it.id.toString() !in hiddenCalendarIds }

  Card(
    modifier = Modifier.fillMaxWidth().testTag("monthly_calendar_card"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onPreviousMonth,
            modifier = Modifier.testTag("cal_prev_month_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
              contentDescription = "上個月",
            )
          }
          Text(
            text = "${year}年${month + 1}月",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          IconButton(
            onClick = onNextMonth,
            modifier = Modifier.testTag("cal_next_month_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "下個月",
            )
          }
          if (isLoadingEvents) {
            ExpressiveMorphingLoader(size = 18.dp)
          }
        }

        Row(
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(
            onClick = onJumpToToday,
            modifier = Modifier.testTag("cal_today_button"),
          ) {
            Text("今天")
          }
          if (supportsDeviceCalendarSync) {
            FilledTonalButton(
              onClick = onOpenCalendarFilter,
              contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
              modifier = Modifier.testTag("open_calendar_filter_button"),
            ) {
              Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = "篩選顯示日曆",
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                if (allCalendars.isEmpty()) "篩選"
                else "$visibleCount/${allCalendars.size}"
              )
            }
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth()) {
        WEEKDAY_HEADERS.forEach { dayName ->
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(
              text = dayName,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      cells.chunked(7).forEach { week ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          week.forEach { cell ->
            val isSelected = cell.dateKey == selectedDateKey
            val isToday = cell.dateKey == todayKey
            val hasConflictDay = cell.dateKey in conflictDates
            val dayDots = dotsByDate[cell.dateKey].orEmpty().distinct().take(3)

            Box(
              modifier =
                Modifier.weight(1f)
                  .defaultMinSize(minHeight = 48.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                    when {
                      isSelected -> MaterialTheme.colorScheme.primary
                      hasConflictDay -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                      isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                      else -> Color.Transparent
                    }
                  )
                  .then(
                    when {
                      isToday && !isSelected ->
                        Modifier.border(
                          width = 1.dp,
                          color = MaterialTheme.colorScheme.primary,
                          shape = RoundedCornerShape(14.dp),
                        )
                      hasConflictDay && !isSelected ->
                        Modifier.border(
                          width = 1.dp,
                          color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f),
                          shape = RoundedCornerShape(14.dp),
                        )
                      else -> Modifier
                    }
                  )
                  .clickable { onSelectDate(cell.dateKey) }
                  .padding(vertical = 6.dp)
                  .testTag("cal_cell_${cell.dateKey}"),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = cell.dayOfMonth.toString(),
                  style = MonoBadgeTextStyle,
                  fontWeight = if (isSelected || isToday || hasConflictDay) FontWeight.Bold else FontWeight.Medium,
                  color =
                    when {
                      isSelected -> MaterialTheme.colorScheme.onPrimary
                      hasConflictDay -> MaterialTheme.colorScheme.onTertiaryContainer
                      !cell.inCurrentMonth ->
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                      else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                Row(
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (hasConflictDay) {
                    Box(
                      modifier =
                        Modifier.size(6.dp)
                          .clip(CircleShape)
                          .background(
                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.tertiary
                          )
                          .testTag("cal_conflict_dot_${cell.dateKey}")
                    )
                  }
                  dayDots.forEach { dotColor ->
                    Box(
                      modifier =
                        Modifier.size(5.dp)
                          .clip(CircleShape)
                          .background(
                            if (isSelected) MaterialTheme.colorScheme.onPrimary else dotColor
                          )
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LocalCalendarEventCard(
  event: LocalCalendarEvent,
  index: Int,
  totalCount: Int,
  modifier: Modifier = Modifier,
) {
  val dotColor =
    if (event.calendarColor != 0) Color(event.calendarColor or 0xFF000000.toInt())
    else MaterialTheme.colorScheme.primary

  ExpressiveSegmentedSurface(
    index = index,
    totalCount = totalCount,
    modifier = modifier.testTag("local_cal_event_${event.id}"),
    containerColor = MaterialTheme.colorScheme.surface,
    tonalElevation = 1.dp,
  ) { _ ->
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.width(5.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(dotColor)
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = dotColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = event.calendarDisplayName.ifBlank { "本機日曆" },
              style = MaterialTheme.typography.labelSmall,
              color = dotColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Text(
            text =
              if (event.allDay) "全天"
              else
                "${StudyFormatters.formatTimeOnly(event.startTimeMillis)} - ${StudyFormatters.formatTimeOnly(event.endTimeMillis)}",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = event.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        if (event.location.isNotBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Default.LocationOn,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = event.location,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun CalendarTaskAgendaCard(
  task: StudyTaskEntity,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  conflictCount: Int = 0,
  isSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  onShiftNextDay: (() -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  val catColor = StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey)
  val catLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
  val parsedNotes = remember(task.notes) { com.example.domain.NotesChecklistCodec.parse(task.notes) }
  Box(
    modifier =
      modifier.fillMaxWidth()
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
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (isSelectionMode) {
        Surface(
          shape = CircleShape,
          color =
            if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceContainerHighest,
          border =
            if (isSelected) null
            else BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
          modifier = Modifier.size(24.dp),
        ) {
          if (isSelected) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(15.dp),
              )
            }
          }
        }
      } else {
        Box(
          modifier =
            Modifier.width(5.dp)
              .height(44.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(catColor)
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Surface(shape = RoundedCornerShape(8.dp), color = catColor.copy(alpha = 0.14f)) {
            Text(
              text = catLabel,
              style = MaterialTheme.typography.labelSmall,
              color = catColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          if (parsedNotes.totalCount > 0) {
            Surface(
              shape = RoundedCornerShape(8.dp),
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
          if (!task.isCompleted && conflictCount > 0) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
              modifier = Modifier.testTag("cal_task_conflict_badge_${task.id}"),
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
          Text(
            text =
              "${StudyFormatters.formatTimeOnly(task.startTimeMillis)} - ${StudyFormatters.formatTimeOnly(task.dueTimeMillis)}",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Text(
          text = task.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        if (parsedNotes.plainNotes.isNotBlank()) {
          Text(
            text = parsedNotes.plainNotes,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (onShiftNextDay != null && (conflictCount > 0 || task.dueTimeMillis < System.currentTimeMillis())) {
        TextButton(
          onClick = onShiftNextDay,
          modifier =
            Modifier.defaultMinSize(minHeight = 48.dp)
              .testTag("cal_task_shift_next_day_${task.id}"),
        ) {
          Text("順延1天", maxLines = 1, softWrap = false)
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarVisibilityFilterSheet(
  allCalendars: List<DeviceCalendarInfo>,
  hiddenCalendarIds: Set<String>,
  onToggleCalendar: (Long, Boolean) -> Unit,
  onShowAllCalendars: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "日曆顯示",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = onShowAllCalendars,
          modifier = Modifier.testTag("show_all_calendars_button"),
        ) {
          Text("全部顯示")
        }
      }

      if (allCalendars.isEmpty()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(imageVector = Icons.Default.CalendarMonth, contentDescription = null)
            Text(
              text = "找不到本機日曆",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      } else {
        allCalendars.forEach { cal ->
          val isVisible = cal.id.toString() !in hiddenCalendarIds
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable { onToggleCalendar(cal.id, !isVisible) }
                .testTag("filter_calendar_item_${cal.id}"),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                modifier =
                  Modifier.size(14.dp)
                    .clip(CircleShape)
                    .background(Color(cal.color or 0xFF000000.toInt()))
              )
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = cal.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (cal.isDedicatedAppCalendar) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                      Text(
                        text = "新增專用",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
                if (cal.accountName.isNotBlank()) {
                  Text(
                    text = cal.accountName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              Switch(
                checked = isVisible,
                thumbContent = {
                  Icon(
                    imageVector = if (isVisible) Icons.Default.Check else Icons.Default.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                  )
                },
                onCheckedChange = { checked -> onToggleCalendar(cal.id, checked) },
                modifier = Modifier.testTag("calendar_visibility_switch_${cal.id}"),
              )
            }
          }
        }
      }

      OutlinedButton(
        onClick = onDismiss,
        modifier =
          Modifier.fillMaxWidth()
            .padding(top = 4.dp, bottom = 24.dp)
            .testTag("close_calendar_filter_button"),
      ) {
        Text("完成")
      }
    }
  }
}

private fun buildMonthCells(year: Int, month: Int): List<MonthCell> {
  val cal = Calendar.getInstance().apply { set(year, month, 1, 12, 0, 0) }
  val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
  val leadingDays = firstDayOfWeek - Calendar.SUNDAY
  cal.add(Calendar.DAY_OF_MONTH, -leadingDays)

  val result = ArrayList<MonthCell>(42)
  repeat(42) {
    result.add(
      MonthCell(
        dateKey = StudyFormatters.formatDateKey(cal.timeInMillis),
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
        inCurrentMonth = cal.get(Calendar.MONTH) == month,
      )
    )
    cal.add(Calendar.DAY_OF_MONTH, 1)
  }
  return result
}

private fun dateKeyOfMillis(millis: Long): String = StudyFormatters.formatDateKey(millis)

private fun eventFallsOnDate(event: LocalCalendarEvent, dateKey: String): Boolean {
  val startKey = dateKeyOfMillis(event.startTimeMillis)
  val endKey = dateKeyOfMillis((event.endTimeMillis - 1L).coerceAtLeast(event.startTimeMillis))
  return dateKey in startKey..endKey
}
