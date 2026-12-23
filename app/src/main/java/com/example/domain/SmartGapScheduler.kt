package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.TaskPriority
import com.example.util.StudyFormatters
import java.util.Calendar

@Immutable
data class FreeTimeGap(
  val dayOfWeek: Int,
  val dateMillis: Long,
  val startMinuteOfDay: Int,
  val endMinuteOfDay: Int,
  val startTimeMillis: Long,
  val endTimeMillis: Long,
  val label: String,
) {
  val durationMinutes: Int
    get() = (endMinuteOfDay - startMinuteOfDay).coerceAtLeast(0)
}

@Immutable
data class SmartGapSuggestion(
  val task: StudyTaskEntity,
  val gap: FreeTimeGap,
  val plannedStartMillis: Long,
  val plannedEndMillis: Long,
)

object SmartGapScheduler {

  fun findFreeGapsForDate(
    dateMillis: Long,
    courses: List<CourseScheduleEntity>,
    activeTasks: List<StudyTaskEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    windowStartMinute: Int = 8 * 60,
    windowEndMinute: Int = 22 * 60,
    minGapMinutes: Int = 35,
  ): List<FreeTimeGap> {
    val dayStart = startOfDayMillis(dateMillis)
    val dayEnd = dayStart + 86_400_000L
    val isoDay = isoDayOfWeek(dayStart)
    val isToday = isSameDay(dayStart, nowMillis)
    val nowMinute =
      if (isToday) {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE) + 10)
      } else {
        windowStartMinute
      }
    val effectiveStart = maxOf(windowStartMinute, nowMinute)
    if (effectiveStart + minGapMinutes > windowEndMinute) return emptyList()

    val busyBlocks = mutableListOf<IntRange>()
    courses
      .filter { it.dayOfWeek == isoDay }
      .forEach { course ->
        val s = course.startMinuteOfDay.coerceIn(0, 1440)
        val e = course.endMinuteOfDay.coerceIn(s, 1440)
        if (e > s) busyBlocks.add(s until e)
      }

    activeTasks
      .filter { !it.isDeleted && !it.isCompleted }
      .filter { task ->
        val span = task.dueTimeMillis - task.startTimeMillis
        span in 1L..16 * 3_600_000L &&
          task.dueTimeMillis > dayStart &&
          task.startTimeMillis < dayEnd
      }
      .forEach { task ->
        val sMin =
          if (task.startTimeMillis <= dayStart) 0
          else minuteOfDay(task.startTimeMillis)
        val eMin =
          if (task.dueTimeMillis >= dayEnd) 1440
          else minuteOfDay(task.dueTimeMillis).coerceAtLeast(sMin + 15)
        if (eMin > sMin) busyBlocks.add(sMin until eMin)
      }

    val mergedBusy = mergeRanges(busyBlocks)
    val freeGaps = mutableListOf<FreeTimeGap>()
    var cursor = effectiveStart

    for (block in mergedBusy) {
      if (block.last < cursor) continue
      if (block.first > cursor) {
        val gapEnd = minOf(block.first, windowEndMinute)
        if (gapEnd - cursor >= minGapMinutes) {
          freeGaps.add(
            buildGap(
              isoDay = isoDay,
              dayStartMillis = dayStart,
              startMinute = cursor,
              endMinute = gapEnd,
            )
          )
        }
      }
      cursor = maxOf(cursor, block.last + 1)
      if (cursor >= windowEndMinute) break
    }

    if (cursor + minGapMinutes <= windowEndMinute) {
      freeGaps.add(
        buildGap(
          isoDay = isoDay,
          dayStartMillis = dayStart,
          startMinute = cursor,
          endMinute = windowEndMinute,
        )
      )
    }

    return freeGaps
  }

  fun suggestGapPlacements(
    courses: List<CourseScheduleEntity>,
    activeTasks: List<StudyTaskEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    daysAhead: Int = 4,
    maxSuggestions: Int = 6,
  ): List<SmartGapSuggestion> {
    val candidates =
      activeTasks
        .filter { !it.isDeleted && !it.isCompleted }
        .sortedWith(
          compareByDescending<StudyTaskEntity> { it.dueTimeMillis < nowMillis }
            .thenBy {
              when (it.priority) {
                TaskPriority.HIGH -> 0
                TaskPriority.MEDIUM -> 1
                TaskPriority.LOW -> 2
              }
            }
            .thenBy { it.dueTimeMillis }
        )
    if (candidates.isEmpty()) return emptyList()

    val availableGaps = mutableListOf<FreeTimeGap>()
    val cal = Calendar.getInstance().apply { timeInMillis = startOfDayMillis(nowMillis) }
    repeat(daysAhead.coerceIn(1, 7)) {
      availableGaps.addAll(
        findFreeGapsForDate(
          dateMillis = cal.timeInMillis,
          courses = courses,
          activeTasks = activeTasks,
          nowMillis = nowMillis,
        )
      )
      cal.add(Calendar.DAY_OF_YEAR, 1)
    }
    if (availableGaps.isEmpty()) return emptyList()

    val gapCursors = availableGaps.map { it.startMinuteOfDay }.toMutableList()
    val suggestions = mutableListOf<SmartGapSuggestion>()

    for (task in candidates) {
      if (suggestions.size >= maxSuggestions) break
      val desiredMinutes =
        when {
          task.estimatedPomodoros > 0 -> (task.estimatedPomodoros * 25).coerceIn(25, 120)
          else -> ((task.dueTimeMillis - task.startTimeMillis) / 60_000L).toInt().coerceIn(45, 90)
        }
      val gapIdx =
        availableGaps.indices.firstOrNull { idx ->
          availableGaps[idx].endMinuteOfDay - gapCursors[idx] >= minOf(desiredMinutes, 40)
        } ?: continue

      val gap = availableGaps[gapIdx]
      val startMin = gapCursors[gapIdx]
      val allocated = minOf(desiredMinutes, gap.endMinuteOfDay - startMin)
      val endMin = (startMin + allocated).coerceAtMost(gap.endMinuteOfDay)
      gapCursors[gapIdx] = endMin + 10 // 10 min buffer

      val dayStart = startOfDayMillis(gap.dateMillis)
      suggestions.add(
        SmartGapSuggestion(
          task = task,
          gap = gap,
          plannedStartMillis = dayStart + startMin * 60_000L,
          plannedEndMillis = dayStart + endMin * 60_000L,
        )
      )
    }
    return suggestions
  }

  fun nextOccurrenceWindowForGap(
    dayOfWeek: Int,
    startMinuteOfDay: Int,
    endMinuteOfDay: Int,
    nowMillis: Long = System.currentTimeMillis(),
  ): Pair<Long, Long> {
    val targetCalDay =
      when (dayOfWeek) {
        1 -> Calendar.MONDAY
        2 -> Calendar.TUESDAY
        3 -> Calendar.WEDNESDAY
        4 -> Calendar.THURSDAY
        5 -> Calendar.FRIDAY
        6 -> Calendar.SATURDAY
        else -> Calendar.SUNDAY
      }
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    var guard = 0
    while (cal.get(Calendar.DAY_OF_WEEK) != targetCalDay && guard < 7) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
      guard++
    }
    val dayStart = cal.timeInMillis
    val startMillis = dayStart + startMinuteOfDay * 60_000L
    val clampedEndMin = endMinuteOfDay.coerceAtLeast(startMinuteOfDay + 30)
    val endMillis = dayStart + minOf(clampedEndMin, startMinuteOfDay + 90) * 60_000L
    return if (endMillis <= nowMillis) {
      (startMillis + 7 * 86_400_000L) to (endMillis + 7 * 86_400_000L)
    } else {
      startMillis to endMillis
    }
  }

  private fun buildGap(
    isoDay: Int,
    dayStartMillis: Long,
    startMinute: Int,
    endMinute: Int,
  ): FreeTimeGap {
    val label =
      when {
        startMinute >= 11 * 60 + 30 && endMinute <= 13 * 60 + 30 -> "午休空堂"
        startMinute >= 18 * 60 -> "晚間學習時段"
        else -> "空堂時段"
      }
    return FreeTimeGap(
      dayOfWeek = isoDay,
      dateMillis = dayStartMillis,
      startMinuteOfDay = startMinute,
      endMinuteOfDay = endMinute,
      startTimeMillis = dayStartMillis + startMinute * 60_000L,
      endTimeMillis = dayStartMillis + endMinute * 60_000L,
      label = "${StudyFormatters.dayOfWeekLabel(isoDay)} $label",
    )
  }

  private fun mergeRanges(ranges: List<IntRange>): List<IntRange> {
    if (ranges.isEmpty()) return emptyList()
    val sorted = ranges.sortedBy { it.first }
    val result = mutableListOf(sorted.first())
    for (i in 1 until sorted.size) {
      val current = sorted[i]
      val last = result.last()
      if (current.first <= last.last + 1) {
        result[result.lastIndex] = last.first..maxOf(last.last, current.last)
      } else {
        result.add(current)
      }
    }
    return result
  }

  private fun isoDayOfWeek(millis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return when (cal.get(Calendar.DAY_OF_WEEK)) {
      Calendar.MONDAY -> 1
      Calendar.TUESDAY -> 2
      Calendar.WEDNESDAY -> 3
      Calendar.THURSDAY -> 4
      Calendar.FRIDAY -> 5
      Calendar.SATURDAY -> 6
      else -> 7
    }
  }

  private fun minuteOfDay(millis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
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

  private fun isSameDay(a: Long, b: Long): Boolean = startOfDayMillis(a) == startOfDayMillis(b)
}
