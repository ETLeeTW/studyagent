package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.domain.NotesChecklistCodec
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar
import kotlin.math.roundToInt

private const val DAY_MILLIS = 24L * 60L * 60L * 1000L

private data class GanttDayHeader(
  val startMillis: Long,
  val dateKey: String,
  val monthDayLabel: String,
  val weekdayLabel: String,
  val isWeekend: Boolean,
  val isToday: Boolean,
)

fun LazyListScope.ganttViewItems(
  uiState: ScheduleUiState,
  onSelectZoom: (GanttZoomRange) -> Unit,
  onShiftWindow: (Int) -> Unit,
  onJumpToToday: () -> Unit,
  onJumpToTask: (StudyTaskEntity) -> Unit,
  onSelectCategory: (String?) -> Unit,
  onTaskClick: (StudyTaskEntity) -> Unit,
  onTaskLongClick: (StudyTaskEntity) -> Unit = {},
  onShiftTaskDates: (StudyTaskEntity, Int) -> Unit = { _, _ -> },
  onAddTask: () -> Unit,
) {
  item(key = "gantt_controls") {
    GanttControlsCard(
      windowStartMillis = uiState.ganttWindowStartMillis,
      zoomRange = uiState.ganttZoomRange,
      onSelectZoom = onSelectZoom,
      onShiftWindow = onShiftWindow,
      onJumpToToday = onJumpToToday,
    )
  }

  item(key = "gantt_category_filters") {
    val filterScroll = rememberScrollState()
    Box(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(filterScroll)
            .padding(end = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = uiState.selectedCategoryKey == null,
          onClick = { onSelectCategory(null) },
          label = { Text("全部") },
          modifier = Modifier.testTag("gantt_filter_all"),
        )
        uiState.categories.forEach { category ->
          FilterChip(
            selected = uiState.selectedCategoryKey == category.categoryKey,
            onClick = {
              val next =
                if (uiState.selectedCategoryKey == category.categoryKey) null else category.categoryKey
              onSelectCategory(next)
            },
            label = { Text(category.name) },
            modifier = Modifier.testTag("gantt_filter_${category.categoryKey.lowercase()}"),
          )
        }
      }
      if (filterScroll.canScrollForward) {
        Box(
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .width(28.dp)
              .height(40.dp)
              .background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                  listOf(
                    Color.Transparent,
                    MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                  )
                )
              ),
          contentAlignment = Alignment.CenterEnd,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "向右捲動查看更多類型",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }

  if (uiState.tasks.isEmpty()) {
    item(key = "gantt_empty_state") {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("gantt_empty_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Timeline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp),
          )
          Text(
            text = "尚無排程",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Button(
            onClick = onAddTask,
            modifier = Modifier.testTag("gantt_add_task_button"),
          ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("新增排程")
          }
        }
      }
    }
  } else {
    item(key = "gantt_board") {
      GanttChartBoard(
        tasks = uiState.tasks,
        categoriesByKey = uiState.categoriesByKey,
        conflictingTaskIds = uiState.conflictingTaskIds,
        selectedTaskIds = uiState.selectedTaskIds,
        isSelectionMode = uiState.isSelectionMode,
        windowStartMillis = uiState.ganttWindowStartMillis,
        zoomRange = uiState.ganttZoomRange,
        onSelectZoom = onSelectZoom,
        onTaskClick = onTaskClick,
        onTaskLongClick = onTaskLongClick,
        onShiftTaskDates = onShiftTaskDates,
        onJumpToTask = onJumpToTask,
      )
    }

    item(key = "gantt_legend") {
      GanttLegendStrip(categories = uiState.categories)
    }
  }
}

@Composable
private fun GanttControlsCard(
  windowStartMillis: Long,
  zoomRange: GanttZoomRange,
  onSelectZoom: (GanttZoomRange) -> Unit,
  onShiftWindow: (Int) -> Unit,
  onJumpToToday: () -> Unit,
) {
  val windowEndMillis = windowStartMillis + (zoomRange.days - 1).coerceAtLeast(0) * DAY_MILLIS
  val rangeText = remember(windowStartMillis, windowEndMillis) {
    "${StudyFormatters.formatMonthDay(windowStartMillis)} – ${StudyFormatters.formatMonthDay(windowEndMillis)}"
  }

  Card(
    modifier = Modifier.fillMaxWidth().testTag("gantt_controls_card"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = rangeText,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { onShiftWindow(-(zoomRange.days / 2).coerceAtLeast(3)) },
            modifier = Modifier.testTag("gantt_prev_window_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
              contentDescription = "前一段時間軸",
            )
          }
          TextButton(
            onClick = onJumpToToday,
            modifier = Modifier.testTag("gantt_today_button"),
          ) {
            Text("今天")
          }
          IconButton(
            onClick = { onShiftWindow((zoomRange.days / 2).coerceAtLeast(3)) },
            modifier = Modifier.testTag("gantt_next_window_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "後一段時間軸",
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        GanttZoomRange.entries.forEach { range ->
          FilterChip(
            selected = zoomRange == range,
            onClick = { onSelectZoom(range) },
            label = { Text(range.label) },
            modifier = Modifier.testTag("gantt_zoom_${range.days}"),
          )
        }
      }

      Text(
        text = "提示：支援雙指縮放切換週／月檢視，左右拖曳甘特條即可快速調整日期。",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GanttChartBoard(
  tasks: List<StudyTaskEntity>,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  conflictingTaskIds: Map<Long, List<Long>> = emptyMap(),
  selectedTaskIds: Set<Long> = emptySet(),
  isSelectionMode: Boolean = false,
  windowStartMillis: Long,
  zoomRange: GanttZoomRange,
  onSelectZoom: (GanttZoomRange) -> Unit = {},
  onTaskClick: (StudyTaskEntity) -> Unit,
  onTaskLongClick: (StudyTaskEntity) -> Unit = {},
  onShiftTaskDates: (StudyTaskEntity, Int) -> Unit = { _, _ -> },
  onJumpToTask: (StudyTaskEntity) -> Unit,
) {
  val dayHeaders = remember(windowStartMillis, zoomRange) { buildDayHeaders(windowStartMillis, zoomRange.days) }
  val dayWidth: Dp =
    when (zoomRange) {
      GanttZoomRange.WEEK -> 56.dp
      GanttZoomRange.TWO_WEEKS -> 44.dp
      GanttZoomRange.MONTH -> 34.dp
    }
  val dayWidthPx = with(LocalDensity.current) { dayWidth.toPx() }.coerceAtLeast(1f)
  val totalTimelineWidth = dayWidth * dayHeaders.size
  val windowEndMillis = windowStartMillis + zoomRange.days * DAY_MILLIS
  val totalWindowMillis = (windowEndMillis - windowStartMillis).coerceAtLeast(DAY_MILLIS)
  val sharedScrollState: ScrollState = rememberScrollState()
  val nowMillis = remember(tasks.size, windowStartMillis) { System.currentTimeMillis() }
  val haptic = LocalHapticFeedback.current

  val sortedTasks =
    remember(tasks) {
      tasks.sortedWith(compareBy<StudyTaskEntity> { it.isCompleted }.thenBy { it.startTimeMillis })
    }
  val tasksById = remember(tasks) { tasks.associateBy { it.id } }
  val activeConflictingCount =
    remember(sortedTasks, conflictingTaskIds) {
      sortedTasks.count { !it.isCompleted && conflictingTaskIds[it.id]?.isNotEmpty() == true }
    }
  val conflictIntervals =
    remember(sortedTasks, conflictingTaskIds, tasksById, windowStartMillis, windowEndMillis) {
      val intervals = mutableListOf<Pair<Long, Long>>()
      sortedTasks.forEach { t ->
        if (t.isCompleted) return@forEach
        val tEnd = maxOf(t.dueTimeMillis, t.startTimeMillis + 60 * 60 * 1000L)
        conflictingTaskIds[t.id].orEmpty().forEach { otherId ->
          if (t.id < otherId) {
            val other = tasksById[otherId] ?: return@forEach
            if (!other.isCompleted) {
              val oEnd = maxOf(other.dueTimeMillis, other.startTimeMillis + 60 * 60 * 1000L)
              val overlapStart = maxOf(t.startTimeMillis, other.startTimeMillis, windowStartMillis)
              val overlapEnd = minOf(tEnd, oEnd, windowEndMillis)
              if (overlapEnd > overlapStart) {
                intervals.add(overlapStart to overlapEnd)
              }
            }
          }
        }
      }
      intervals
    }

  Card(
    modifier =
      Modifier.fillMaxWidth()
        .pointerInput(zoomRange) {
          awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var cumulativeZoom = 1f
            do {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val pressedCount = event.changes.count { it.pressed }
              if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                if (zoomChange != 1f) {
                  cumulativeZoom *= zoomChange
                  event.changes.forEach { it.consume() }
                  if (cumulativeZoom > 1.22f) {
                    val nextZoom =
                      when (zoomRange) {
                        GanttZoomRange.MONTH -> GanttZoomRange.TWO_WEEKS
                        GanttZoomRange.TWO_WEEKS -> GanttZoomRange.WEEK
                        GanttZoomRange.WEEK -> GanttZoomRange.WEEK
                      }
                    if (nextZoom != zoomRange) {
                      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onSelectZoom(nextZoom)
                    }
                    cumulativeZoom = 1f
                  } else if (cumulativeZoom < 0.82f) {
                    val nextZoom =
                      when (zoomRange) {
                        GanttZoomRange.WEEK -> GanttZoomRange.TWO_WEEKS
                        GanttZoomRange.TWO_WEEKS -> GanttZoomRange.MONTH
                        GanttZoomRange.MONTH -> GanttZoomRange.MONTH
                      }
                    if (nextZoom != zoomRange) {
                      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onSelectZoom(nextZoom)
                    }
                    cumulativeZoom = 1f
                  }
                }
              }
            } while (event.changes.any { it.pressed })
          }
        }
        .testTag("gantt_chart_board"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      if (activeConflictingCount > 0) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f))
              .padding(horizontal = 12.dp, vertical = 8.dp)
              .testTag("gantt_conflict_banner"),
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
            text = "偵測到 $activeConflictingCount 項時段衝突 · 左右拖曳色條即可調整日期",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
          )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
      }

      // Header row: fixed label column + horizontally scrollable day columns
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .height(52.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier.width(158.dp).fillMaxHeight().padding(horizontal = 12.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          Text(
            text = "排程（${sortedTasks.size}）",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(sharedScrollState),
        ) {
          dayHeaders.forEach { day ->
            Box(
              modifier =
                Modifier.width(dayWidth)
                  .fillMaxHeight()
                  .background(
                    when {
                      day.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                      day.isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                      else -> Color.Transparent
                    }
                  ),
              contentAlignment = Alignment.Center,
            ) {
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = day.weekdayLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (day.isToday) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                )
                Text(
                  text = day.monthDayLabel,
                  style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                  color =
                    if (day.isToday) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                  fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                )
              }
            }
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

      // Task rows
      sortedTasks.forEachIndexed { index, task ->
        val catColor = StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey)
        val catLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
        val parsedNotes = remember(task.notes) { NotesChecklistCodec.parse(task.notes) }
        val hasConflict =
          !task.isCompleted && (conflictingTaskIds[task.id]?.isNotEmpty() == true)
        val isSelected = task.id in selectedTaskIds
        val safeDue = maxOf(task.dueTimeMillis, task.startTimeMillis + 60 * 60 * 1000L)
        val overlapsWindow = safeDue >= windowStartMillis && task.startTimeMillis <= windowEndMillis

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .defaultMinSize(minHeight = 64.dp)
              .height(64.dp)
              .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
                else Color.Transparent
              ),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Fixed left task label cell
          Column(
            modifier =
              Modifier.width(158.dp)
                .fillMaxHeight()
                .combinedClickable(
                  onClick = { onTaskClick(task) },
                  onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onTaskLongClick(task)
                  },
                )
                .semantics {
                  if (isSelectionMode) {
                    selected = isSelected
                  }
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("gantt_task_row_${task.id}"),
            verticalArrangement = Arrangement.Center,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (isSelected) {
                Icon(
                  imageVector = Icons.Default.CheckCircle,
                  contentDescription = "已選取",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(14.dp),
                )
              } else {
                Box(
                  modifier = Modifier.size(8.dp).clip(CircleShape).background(catColor)
                )
              }
              Text(
                text = task.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                textDecoration =
                  if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                color =
                  if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant
                  else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (hasConflict) {
                Icon(
                  imageVector = Icons.Default.WarningAmber,
                  contentDescription = "時段衝突",
                  tint = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.size(14.dp).testTag("gantt_conflict_icon_${task.id}"),
                )
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = catLabel,
                style = MaterialTheme.typography.labelSmall,
                color = catColor,
              )
              if (parsedNotes.totalCount > 0) {
                Text(
                  text = "待辦 ${parsedNotes.completedCount}/${parsedNotes.totalCount}",
                  style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

          // Right scrollable Gantt bar track
          Box(
            modifier = Modifier.weight(1f).fillMaxHeight().horizontalScroll(sharedScrollState),
          ) {
            Box(modifier = Modifier.width(totalTimelineWidth).fillMaxHeight()) {
              // Background day grid lines
              Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                dayHeaders.forEach { day ->
                  Box(
                    modifier =
                      Modifier.width(dayWidth)
                        .fillMaxHeight()
                        .background(
                          when {
                            day.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                            day.isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                            else -> Color.Transparent
                          }
                        )
                  ) {
                    VerticalDivider(
                      modifier = Modifier.align(Alignment.CenterEnd),
                      color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f),
                    )
                  }
                }
              }

              // Highlight conflicting time windows on track
              conflictIntervals.forEach { (overlapStart, overlapEnd) ->
                val oStartRatio = ((overlapStart - windowStartMillis).toFloat() / totalWindowMillis).coerceIn(0f, 1f)
                val oEndRatio = ((overlapEnd - windowStartMillis).toFloat() / totalWindowMillis).coerceIn(0f, 1f)
                val oWidth = (totalTimelineWidth * (oEndRatio - oStartRatio)).coerceAtLeast(6.dp)
                val oLeft = totalTimelineWidth * oStartRatio
                Box(
                  modifier =
                    Modifier.offset(x = oLeft)
                      .width(oWidth)
                      .fillMaxHeight()
                      .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f))
                )
              }

              // Today vertical indicator line
              if (nowMillis in windowStartMillis..windowEndMillis) {
                val nowFraction = ((nowMillis - windowStartMillis).toFloat() / totalWindowMillis).coerceIn(0f, 1f)
                val nowOffset = totalTimelineWidth * nowFraction
                Box(
                  modifier =
                    Modifier.offset(x = nowOffset)
                      .width(2.dp)
                      .fillMaxHeight()
                      .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f))
                )
              }

              if (overlapsWindow) {
                val startRatio =
                  ((task.startTimeMillis - windowStartMillis).toFloat() / totalWindowMillis).coerceIn(0f, 1f)
                val endRatio =
                  ((safeDue - windowStartMillis).toFloat() / totalWindowMillis).coerceIn(0f, 1f)
                val rawWidth = totalTimelineWidth * (endRatio - startRatio).coerceAtLeast(0f)
                val minWidth = 48.dp.coerceAtMost(totalTimelineWidth)
                val barWidth = rawWidth.coerceIn(minWidth, totalTimelineWidth)
                val maxLeft = (totalTimelineWidth - barWidth).coerceAtLeast(0.dp)
                val barLeft = (totalTimelineWidth * startRatio).coerceIn(0.dp, maxLeft)

                var dragOffsetPx by remember(task.id, task.startTimeMillis, task.dueTimeMillis) { mutableFloatStateOf(0f) }
                var lastStepDays by remember(task.id, task.startTimeMillis, task.dueTimeMillis) { mutableIntStateOf(0) }
                val deltaDays = (dragOffsetPx / dayWidthPx).roundToInt()

                val fillRatio =
                  when {
                    task.isCompleted -> 1f
                    parsedNotes.totalCount > 0 -> parsedNotes.completionFraction.coerceIn(0.08f, 1f)
                    else -> 1f
                  }
                val isOverdue = !task.isCompleted && task.dueTimeMillis < nowMillis
                val barBaseColor = if (isOverdue) MaterialTheme.colorScheme.error else catColor

                Box(
                  modifier =
                    Modifier.align(Alignment.CenterStart)
                      .offset(x = barLeft)
                      .offset { IntOffset((deltaDays * dayWidthPx).roundToInt(), 0) }
                      .minimumInteractiveComponentSize()
                      .width(barWidth)
                      .height(34.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(barBaseColor.copy(alpha = if (task.isCompleted) 0.22f else 0.24f))
                      .border(
                        width = if (isSelected || hasConflict || deltaDays != 0) 2.dp else 1.dp,
                        color =
                          when {
                            deltaDays != 0 -> MaterialTheme.colorScheme.primary
                            isSelected -> MaterialTheme.colorScheme.primary
                            hasConflict -> MaterialTheme.colorScheme.tertiary
                            else -> barBaseColor.copy(alpha = if (task.isCompleted) 0.45f else 0.85f)
                          },
                        shape = RoundedCornerShape(10.dp),
                      )
                      .pointerInput(task.id, dayWidthPx, isSelectionMode) {
                        if (isSelectionMode) return@pointerInput
                        detectHorizontalDragGestures(
                          onDragStart = {
                            dragOffsetPx = 0f
                            lastStepDays = 0
                          },
                          onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragOffsetPx += dragAmount
                            val nextDays = (dragOffsetPx / dayWidthPx).roundToInt()
                            if (nextDays != lastStepDays) {
                              lastStepDays = nextDays
                              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                          },
                          onDragEnd = {
                            val commitDays = (dragOffsetPx / dayWidthPx).roundToInt()
                            dragOffsetPx = 0f
                            lastStepDays = 0
                            if (commitDays != 0) {
                              onShiftTaskDates(task, commitDays)
                            }
                          },
                          onDragCancel = {
                            dragOffsetPx = 0f
                            lastStepDays = 0
                          },
                        )
                      }
                      .combinedClickable(
                        onClick = { onTaskClick(task) },
                        onLongClick = {
                          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                          onTaskLongClick(task)
                        },
                      )
                      .semantics {
                        if (isSelectionMode) {
                          selected = isSelected
                        }
                      }
                      .testTag("gantt_bar_${task.id}"),
                ) {
                  // Progress fill overlay inside bar
                  Box(
                    modifier =
                      Modifier.fillMaxWidth(fillRatio.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(
                          barBaseColor.copy(alpha = if (task.isCompleted) 0.45f else 0.82f)
                        )
                  )

                  Row(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    if (task.isCompleted) {
                      Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                    if (barWidth >= 60.dp) {
                      Text(
                        text =
                          if (parsedNotes.totalCount > 0)
                            "${task.title} (${parsedNotes.completedCount}/${parsedNotes.totalCount})"
                          else task.title,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color =
                          if (fillRatio > 0.45f) Color.White
                          else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }

                if (deltaDays != 0) {
                  Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    tonalElevation = 3.dp,
                    modifier =
                      Modifier.align(Alignment.TopStart)
                        .offset(x = barLeft)
                        .offset { IntOffset((deltaDays * dayWidthPx).roundToInt(), 2) }
                        .zIndex(3f)
                        .testTag("gantt_drag_delta_badge_${task.id}"),
                  ) {
                    Text(
                      text = if (deltaDays > 0) "+${deltaDays} 天" else "${deltaDays} 天",
                      style = MonoBadgeTextStyle,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimary,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                  }
                }
              } else {
                TextButton(
                  onClick = { onJumpToTask(task) },
                  modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp),
                ) {
                  Text(
                    text =
                      if (safeDue < windowStartMillis) "← 跳至較早時程"
                      else "跳至後續時程 →",
                    style = MaterialTheme.typography.labelMedium,
                  )
                }
              }
            }
          }
        }

        if (index < sortedTasks.lastIndex) {
          HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
        }
      }
    }
  }
}

@Composable
private fun GanttLegendStrip(categories: List<TaskCategoryEntity>) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surface,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      categories.forEach { category ->
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(
            modifier =
              Modifier.size(10.dp)
                .clip(CircleShape)
                .background(StudySemanticColors.categoryColor(category.colorHex))
          )
          Text(
            text = category.name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Box(
          modifier =
            Modifier.width(3.dp)
              .height(12.dp)
              .background(MaterialTheme.colorScheme.secondary)
        )
        Text(
          text = "今日線",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

private fun buildDayHeaders(windowStartMillis: Long, days: Int): List<GanttDayHeader> {
  val todayKey = StudyFormatters.formatDateKey(System.currentTimeMillis())
  val cal = Calendar.getInstance().apply { timeInMillis = windowStartMillis }

  return (0 until days).map {
    val timeMillis = cal.timeInMillis
    val key = StudyFormatters.formatDateKey(timeMillis)
    val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
    val weekday =
      when (dayOfWeek) {
        Calendar.SUNDAY -> "日"
        Calendar.MONDAY -> "一"
        Calendar.TUESDAY -> "二"
        Calendar.WEDNESDAY -> "三"
        Calendar.THURSDAY -> "四"
        Calendar.FRIDAY -> "五"
        Calendar.SATURDAY -> "六"
        else -> ""
      }
    val header =
      GanttDayHeader(
        startMillis = timeMillis,
        dateKey = key,
        monthDayLabel = StudyFormatters.formatMonthDay(timeMillis),
        weekdayLabel = weekday,
        isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY,
        isToday = key == todayKey,
      )
    cal.add(Calendar.DAY_OF_MONTH, 1)
    header
  }
}
