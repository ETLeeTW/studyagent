package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.util.StudyFormatters
import java.util.Calendar
import kotlin.math.abs

@Immutable
data class NextClassInfo(
  val course: CourseScheduleEntity,
  val isOngoing: Boolean,
  val minutesUntilStartOrEnd: Int,
)

@Immutable
data class ExamCountdownItem(
  val task: StudyTaskEntity,
  val daysRemaining: Int,
)

@Immutable
data class SubjectFocusStat(
  val courseName: String,
  val focusSeconds: Int,
  val sessionCount: Int,
  val totalTasks: Int,
  val completedTasks: Int,
) {
  val focusMinutes: Int get() = focusSeconds / 60
  val completionRatio: Float get() = if (totalTasks <= 0) 0f else completedTasks.toFloat() / totalTasks
}

@Immutable
data class StudyDigestSummary(
  val headline: String,
  val highlights: List<String>,
  val shareableText: String,
)

object StudyDigestCalculator {

  fun findNextOrOngoingClass(
    courses: List<CourseScheduleEntity>,
    nowMillis: Long = System.currentTimeMillis(),
  ): NextClassInfo? {
    if (courses.isEmpty()) return null
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val todayIso =
      when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
      }
    val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val todayCourses = courses.filter { it.dayOfWeek == todayIso }.sortedBy { it.startMinuteOfDay }
    val ongoing = todayCourses.firstOrNull { nowMin in it.startMinuteOfDay until it.endMinuteOfDay }
    if (ongoing != null) {
      return NextClassInfo(
        course = ongoing,
        isOngoing = true,
        minutesUntilStartOrEnd = (ongoing.endMinuteOfDay - nowMin).coerceAtLeast(1),
      )
    }
    val upcoming = todayCourses.firstOrNull { it.startMinuteOfDay > nowMin } ?: return null
    return NextClassInfo(
      course = upcoming,
      isOngoing = false,
      minutesUntilStartOrEnd = (upcoming.startMinuteOfDay - nowMin).coerceAtLeast(1),
    )
  }

  fun findUpcomingExams(
    tasks: List<StudyTaskEntity>,
    nowMillis: Long = System.currentTimeMillis(),
    maxDaysAhead: Int = 45,
  ): List<ExamCountdownItem> {
    val startOfToday = startOfDayMillis(nowMillis)
    val maxMillis = startOfToday + maxDaysAhead * 86_400_000L
    return tasks
      .filter {
        !it.isDeleted &&
          !it.isCompleted &&
          it.categoryKey == TaskCategory.KEY_EXAM &&
          it.dueTimeMillis >= startOfToday &&
          it.dueTimeMillis <= maxMillis
      }
      .sortedBy { it.dueTimeMillis }
      .map { task ->
        val taskDayStart = startOfDayMillis(task.dueTimeMillis)
        val days = ((taskDayStart - startOfToday) / 86_400_000L).toInt().coerceAtLeast(0)
        ExamCountdownItem(task = task, daysRemaining = days)
      }
  }

  fun computeSemesterWeekNumber(
    semesterStartMillis: Long?,
    nowMillis: Long = System.currentTimeMillis(),
  ): Int? {
    if (semesterStartMillis == null || semesterStartMillis <= 0L) return null
    val startDay = startOfDayMillis(semesterStartMillis)
    val today = startOfDayMillis(nowMillis)
    if (today < startDay) return null
    val diffDays = ((today - startDay) / 86_400_000L).toInt()
    return (diffDays / 7) + 1
  }

  fun computeSubjectFocusStats(
    tasks: List<StudyTaskEntity>,
    sessions: List<PomodoroSessionEntity>,
  ): List<SubjectFocusStat> {
    val taskById = tasks.associateBy { it.id }
    val activeCourses =
      (tasks.map { it.courseName.trim() } +
          sessions.mapNotNull { s -> s.taskId?.let { taskById[it]?.courseName?.trim() } })
        .filter { it.isNotEmpty() }
        .distinct()

    if (activeCourses.isEmpty()) return emptyList()

    val focusByCourse = mutableMapOf<String, MutableList<PomodoroSessionEntity>>()
    sessions
      .filter { it.mode == PomodoroMode.FOCUS }
      .forEach { session ->
        val course = session.taskId?.let { taskById[it]?.courseName?.trim() }.orEmpty()
        if (course.isNotEmpty()) {
          focusByCourse.getOrPut(course) { mutableListOf() }.add(session)
        }
      }

    val tasksByCourse = tasks.filter { !it.isDeleted && it.courseName.isNotBlank() }.groupBy { it.courseName.trim() }

    return activeCourses
      .map { course ->
        val courseSessions = focusByCourse[course].orEmpty()
        val courseTasks = tasksByCourse[course].orEmpty()
        SubjectFocusStat(
          courseName = course,
          focusSeconds = courseSessions.sumOf { it.effectiveActualSeconds() },
          sessionCount = courseSessions.size,
          totalTasks = courseTasks.size,
          completedTasks = courseTasks.count { it.isCompleted },
        )
      }
      .sortedWith(
        compareByDescending<SubjectFocusStat> { it.focusSeconds }.thenByDescending { it.totalTasks }
      )
  }

  fun buildStudyDigest(
    rangeLabel: String,
    totalFocusSecondsInRange: Int,
    focusSessionCount: Int,
    completionRate: Float,
    goalSummary: FocusGoalSummary,
    heatmapCells: List<FocusHourHeatmapCell>,
    subjectInsights: List<SubjectEstimationInsight>,
    subjectFocusStats: List<SubjectFocusStat>,
  ): StudyDigestSummary {
    val highlights = mutableListOf<String>()
    val totalMinutes = totalFocusSecondsInRange / 60
    val completionPct = (completionRate * 100).toInt().coerceIn(0, 100)

    val headline =
      when {
        focusSessionCount == 0 && completionPct == 0 -> "$rangeLabel 尚未累積專注紀錄，從 25 分鐘開始吧！"
        goalSummary.currentStreakDays >= 3 ->
          "已連續 ${goalSummary.currentStreakDays} 天達成每日目標，學習節奏非常穩定！"
        goalSummary.weeklyGoalMinutes > 0 &&
          goalSummary.weeklyFocusMinutes >= goalSummary.weeklyGoalMinutes ->
          "本週已達成 ${goalSummary.weeklyFocusMinutes} / ${goalSummary.weeklyGoalMinutes} 分目標，持續保持！"
        else ->
          "$rangeLabel 累計專注 ${StudyFormatters.formatDurationSeconds(totalFocusSecondsInRange)}（本週 ${goalSummary.weeklyFocusMinutes} / ${goalSummary.weeklyGoalMinutes} 分），任務完成率 $completionPct%。"
      }

    val peakCell = heatmapCells.maxByOrNull { it.totalMinutes }?.takeIf { it.totalMinutes > 0 }
    if (peakCell != null) {
      val dayLabel = StudyFormatters.dayOfWeekLabel(peakCell.dayOfWeek)
      val slotStart = peakCell.hourSlot * 4
      val slotEnd = slotStart + 4
      highlights.add(
        "最佳專注時段：$dayLabel %02d:00–%02d:00（累計 ${peakCell.totalMinutes} 分）".format(slotStart, slotEnd)
      )
    }

    val topCourse = subjectFocusStats.firstOrNull { it.focusMinutes > 0 }
    if (topCourse != null) {
      highlights.add(
        "投入最多科目：「${topCourse.courseName}」共 ${topCourse.focusMinutes} 分（${topCourse.sessionCount} 次專注）"
      )
    }

    val notableInsight = subjectInsights.maxByOrNull { abs(it.errorRatePercent) }
    if (notableInsight != null && abs(notableInsight.errorRatePercent) >= 15) {
      if (notableInsight.errorRatePercent > 0) {
        highlights.add(
          "時間估算建議：「${notableInsight.categoryName}」平均多花 ${notableInsight.errorRatePercent}% 時間，下次可多預留 1 顆番茄"
        )
      } else {
        highlights.add(
          "時間估算建議：「${notableInsight.categoryName}」完成速度比預估快 ${abs(notableInsight.errorRatePercent)}%"
        )
      }
    }

    if (highlights.isEmpty()) {
      highlights.add("目前任務達成率 $completionPct%，試著將待辦綁定番茄鐘以追蹤各科投入比例。")
    }

    val shareText =
      buildString {
        appendLine("【學程規劃｜$rangeLabel 學習摘要】")
        appendLine(headline)
        appendLine("• 任務達成率：$completionPct%")
        appendLine("• 專注總時長：${StudyFormatters.formatDurationSeconds(totalFocusSecondsInRange)}（$focusSessionCount 次）")
        appendLine("• 連續達標：${goalSummary.currentStreakDays} 天（最佳 ${goalSummary.bestStreakDays} 天）")
        highlights.forEach { appendLine("• $it") }
      }.trim()

    return StudyDigestSummary(
      headline = headline,
      highlights = highlights,
      shareableText = shareText,
    )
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
}
