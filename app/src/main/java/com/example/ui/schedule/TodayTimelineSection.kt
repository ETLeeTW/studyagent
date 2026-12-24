package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.LocalCalendarEvent
import com.example.domain.FreeTimeGap
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.ui.theme.studySharedBounds
import com.example.util.StudyFormatters
import java.util.Calendar

internal sealed interface TodayTimelineEntry {
  val sortMinute: Int
  val stableKey: String

  data class CourseEntry(
    val course: CourseScheduleEntity,
  ) : TodayTimelineEntry {
    override val sortMinute: Int = course.startMinuteOfDay
    override val stableKey: String = "course_${course.id}"
  }

  data class TaskEntry(
    val task: StudyTaskEntity,
    override val sortMinute: Int,
  ) : TodayTimelineEntry {
    override val stableKey: String = "task_${task.id}"
  }

  data class EventEntry(
    val event: LocalCalendarEvent,
    override val sortMinute: Int,
  ) : TodayTimelineEntry {
    override val stableKey: String = "event_${event.id}_${event.startTimeMillis}"
  }

  data class FreeGapEntry(
    val gap: FreeTimeGap,
  ) : TodayTimelineEntry {
    override val sortMinute: Int = gap.startMinuteOfDay
    override val stableKey: String = "gap_${gap.startMinuteOfDay}_${gap.endMinuteOfDay}"
  }
}

private fun normalizeTimelineTitle(raw: String): String =
  raw.trim()
    .replace(Regex("^\\[[^\\]]+]\\s*"), "")
    .replace('（', '(')
    .replace('）', ')')
    .replace(Regex("\\s+"), "")
    .lowercase()

internal fun buildTodayTimelineEntries(
  uiState: ScheduleUiState,
  nowMillis: Long = System.currentTimeMillis(),
): List<TodayTimelineEntry> {
  val dayStart = startOfDayMillis(nowMillis)
  val dayEnd = dayStart + 86_400_000L

  val entries = mutableListOf<TodayTimelineEntry>()

  val dedupedCourses =
    uiState.todayCourses.distinctBy { course ->
      Triple(
        normalizeTimelineTitle(course.courseName),
        course.startMinuteOfDay,
        course.endMinuteOfDay,
      )
    }
  dedupedCourses.forEach { course ->
    entries.add(TodayTimelineEntry.CourseEntry(course))
  }

  val todayTasksRaw =
    uiState.allActiveTasks
      .filter { !it.isDeleted && it.dueTimeMillis >= dayStart && it.startTimeMillis < dayEnd }
      .sortedWith(
        compareBy<StudyTaskEntity>(
          { if (it.calendarEventId != null) 0 else 1 },
          { it.id },
        )
      )
  val dedupedTasks =
    todayTasksRaw.distinctBy { task ->
      Triple(
        normalizeTimelineTitle(task.title),
        task.startTimeMillis,
        task.dueTimeMillis,
      )
    }
  val linkedEventIds = dedupedTasks.mapNotNull { it.calendarEventId }.toSet()
  val taskKeys =
    dedupedTasks.map { task ->
      val startMin =
        if (task.startTimeMillis < dayStart) minuteOfDay(task.dueTimeMillis)
        else minuteOfDay(task.startTimeMillis)
      val endMin = minuteOfDay(task.dueTimeMillis)
      Triple(normalizeTimelineTitle(task.title), startMin, endMin)
    }
  val courseKeys =
    dedupedCourses.map { course ->
      Triple(normalizeTimelineTitle(course.courseName), course.startMinuteOfDay, course.endMinuteOfDay)
    }

  dedupedTasks.forEach { task ->
    val minute =
      if (task.startTimeMillis < dayStart) minuteOfDay(task.dueTimeMillis)
      else minuteOfDay(task.startTimeMillis)
    entries.add(TodayTimelineEntry.TaskEntry(task = task, sortMinute = minute))
  }

  val dedupedEvents =
    com.example.domain.TaskConflictDetector.deduplicateEventsForDisplay(
      events = uiState.calendarEvents.filter { it.endTimeMillis >= dayStart && it.startTimeMillis < dayEnd },
      linkedEventIds = linkedEventIds,
    )
  dedupedEvents.forEach { event ->
    if (event.id in linkedEventIds) return@forEach
    val normEventTitle = normalizeTimelineTitle(event.title)
    val eventStartMin =
      if (event.allDay || event.startTimeMillis < dayStart) 0
      else minuteOfDay(event.startTimeMillis)
    val eventEndMin =
      if (event.allDay || event.endTimeMillis >= dayEnd) 24 * 60
      else minuteOfDay(event.endTimeMillis)

    val matchesTask =
      taskKeys.any { (taskTitle, taskStartMin, taskEndMin) ->
        normEventTitle == taskTitle &&
          (event.allDay || kotlin.math.abs(eventStartMin - taskStartMin) <= 15 ||
            (eventStartMin < taskEndMin && taskStartMin < eventEndMin))
      }
    if (matchesTask) return@forEach

    val matchesCourse =
      courseKeys.any { (courseTitle, courseStartMin, courseEndMin) ->
        normEventTitle == courseTitle &&
          (event.allDay || (eventStartMin == courseStartMin && eventEndMin == courseEndMin) ||
            kotlin.math.abs(eventStartMin - courseStartMin) <= 10)
      }
    if (matchesCourse) return@forEach

    entries.add(TodayTimelineEntry.EventEntry(event = event, sortMinute = eventStartMin))
  }

  uiState.todayFreeGaps.forEach { gap ->
    entries.add(TodayTimelineEntry.FreeGapEntry(gap))
  }

  return entries.sortedWith(
    compareBy<TodayTimelineEntry> { it.sortMinute }
      .thenBy {
        when (it) {
          is TodayTimelineEntry.EventEntry -> 0
          is TodayTimelineEntry.CourseEntry -> 1
          is TodayTimelineEntry.TaskEntry -> 2
          is TodayTimelineEntry.FreeGapEntry -> 3
        }
      }
  )
}

internal fun LazyListScope.todayTimelineItems(
  uiState: ScheduleUiState,
  onToggleTaskComplete: (StudyTaskEntity) -> Unit,
  onTaskClick: (StudyTaskEntity) -> Unit,
  onStartPomodoroForTask: (Long) -> Unit,
  onAddTaskInGap: (FreeTimeGap) -> Unit,
  onOpenTimetable: () -> Unit,
) {
  val now = System.currentTimeMillis()
  val timelineEntries = buildTodayTimelineEntries(uiState, now)
  val totalFreeMinutes = uiState.todayFreeGaps.sumOf { it.durationMinutes }

  item(key = "today_timeline_header") {
    Card(
      modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("today_timeline_header_card"),
      shape = MaterialTheme.shapes.extraLarge,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "今日統一時間軸",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text =
              "課程 ${uiState.todayCourses.size} 堂 · 可用空堂 ${totalFreeMinutes} 分（點擊下方空堂即可手動新增）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }

  if (timelineEntries.isEmpty()) {
    item(key = "today_timeline_empty") {
      Card(
        modifier = Modifier.fillMaxWidth().testTag("today_timeline_empty_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "今日尚未排定課程或任務",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "可新增今日待辦任務，或於課表頁匯入本學期課表以自動計算空堂時段。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
              onClick = onOpenTimetable,
              modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
              Text("查看課表")
            }
            Button(
              onClick = {
                onAddTaskInGap(
                  FreeTimeGap(
                    dayOfWeek = 1,
                    dateMillis = startOfDayMillis(now),
                    startMinuteOfDay = 19 * 60,
                    endMinuteOfDay = 20 * 60,
                    startTimeMillis = startOfDayMillis(now) + 19 * 3_600_000L,
                    endTimeMillis = startOfDayMillis(now) + 20 * 3_600_000L,
                    label = "今日學習時段",
                  )
                )
              },
              modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("today_empty_add_button"),
            ) {
              Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("安排今日任務")
            }
          }
        }
      }
    }
  } else {
    itemsIndexed(
      items = timelineEntries,
      key = { _, item -> item.stableKey },
    ) { _, entry ->
      Box(modifier = Modifier.padding(bottom = 8.dp).animateItem()) {
        when (entry) {
          is TodayTimelineEntry.CourseEntry ->
            TodayCourseTimelineCard(
              course = entry.course,
              onClick = onOpenTimetable,
            )
          is TodayTimelineEntry.TaskEntry ->
            TodayTaskTimelineCard(
              task = entry.task,
              categoriesByKey = uiState.categoriesByKey,
              onToggleComplete = { onToggleTaskComplete(entry.task) },
              onClick = { onTaskClick(entry.task) },
              onStartPomodoro = { onStartPomodoroForTask(entry.task.id) },
            )
          is TodayTimelineEntry.EventEntry -> TodayCalendarEventTimelineCard(event = entry.event)
          is TodayTimelineEntry.FreeGapEntry ->
            TodayFreeGapTimelineCard(
              gap = entry.gap,
              onAddTaskInGap = { onAddTaskInGap(entry.gap) },
            )
        }
      }
    }
  }
}

@Composable
private fun TodayCourseTimelineCard(
  course: CourseScheduleEntity,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag("today_course_${course.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
        Text(
          text = StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay),
          style = MonoBadgeTextStyle,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Text(
          text = StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay),
          style = MonoBadgeTextStyle,
          color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f),
        )
      }
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(StudySemanticColors.courseColor(course.colorIndex, LocalIsDarkTheme.current))
      )
      Icon(
        imageVector = Icons.Default.School,
        contentDescription = "今日課程",
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(18.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = course.courseName,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val details =
          listOfNotNull(
            course.classroom.takeIf { it.isNotBlank() },
            course.instructor.takeIf { it.isNotBlank() },
          ).joinToString(" · ")
        if (details.isNotBlank()) {
          Text(
            text = details,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun TodayTaskTimelineCard(
  task: StudyTaskEntity,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  onToggleComplete: () -> Unit,
  onClick: () -> Unit,
  onStartPomodoro: () -> Unit,
) {
  val catColor = StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey)
  Surface(
    shape = RoundedCornerShape(18.dp),
    color =
      if (task.isCompleted) MaterialTheme.colorScheme.surfaceContainerLow
      else MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .clickable(onClick = onClick)
        .testTag("today_task_${task.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
        Text(
          text = StudyFormatters.formatTimeOnly(task.startTimeMillis),
          style = MonoBadgeTextStyle,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = StudyFormatters.formatTimeOnly(task.dueTimeMillis),
          style = MonoBadgeTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggleComplete)
            .testTag("today_task_check_${task.id}"),
      ) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color =
            if (task.isCompleted) MaterialTheme.colorScheme.tertiary
            else MaterialTheme.colorScheme.surfaceContainerHighest,
          border = if (task.isCompleted) null else BorderStroke(1.5.dp, catColor),
          modifier = Modifier.size(24.dp),
        ) {
          if (task.isCompleted) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "已完成",
                tint = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier.size(15.dp),
              )
            }
          }
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = task.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val sub =
          listOfNotNull(
            TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey),
            task.courseName.takeIf { it.isNotBlank() },
          ).joinToString(" · ")
        Text(
          text = sub,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!task.isCompleted) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.studySharedBounds("task_pomodoro_focus_${task.id}")
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onStartPomodoro)
              .testTag("today_task_focus_${task.id}"),
        ) {
          Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "開始番茄鐘",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

@Composable
private fun TodayCalendarEventTimelineCard(event: LocalCalendarEvent) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Event,
        contentDescription = "本機日曆行程",
        tint = MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.size(18.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = event.title.ifBlank { "日曆行程" },
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text =
            if (event.allDay) "${event.calendarDisplayName} · 全天"
            else
              "${event.calendarDisplayName} · ${StudyFormatters.formatTimeOnly(event.startTimeMillis)}–${StudyFormatters.formatTimeOnly(event.endTimeMillis)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun TodayFreeGapTimelineCard(
  gap: FreeTimeGap,
  onAddTaskInGap: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
    modifier = Modifier.fillMaxWidth().testTag("today_gap_card_${gap.startMinuteOfDay}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Default.FreeBreakfast,
        contentDescription = "空堂可用時段",
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "${gap.label}（${StudyFormatters.formatDurationMinutes(gap.durationMinutes)}）",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text =
            "${StudyFormatters.formatMinuteOfDay(gap.startMinuteOfDay)} – ${StudyFormatters.formatMinuteOfDay(gap.endMinuteOfDay)}",
          style = MonoBadgeTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      FilledTonalButton(
        onClick = onAddTaskInGap,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier =
          Modifier.defaultMinSize(minHeight = 48.dp)
            .testTag("today_gap_add_button_${gap.startMinuteOfDay}"),
      ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("安排任務")
      }
    }
  }
}

private fun minuteOfDay(millis: Long): Int {
  val cal = Calendar.getInstance().apply { timeInMillis = millis }
  return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}
