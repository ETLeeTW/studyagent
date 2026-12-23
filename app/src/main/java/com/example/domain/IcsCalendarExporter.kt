package com.example.domain

import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object IcsCalendarExporter {

  fun exportSemesterCoursesToIcs(
    semester: String,
    courses: List<CourseScheduleEntity>,
    semesterStartMillis: Long? = null,
    repeatWeeks: Int = 18,
  ): String {
    val sb = StringBuilder()
    sb.appendLine("BEGIN:VCALENDAR")
    sb.appendLine("VERSION:2.0")
    sb.appendLine("PRODID:-//StudyPlanner//Timetable Export//ZH-TW")
    sb.appendLine("CALSCALE:GREGORIAN")
    sb.appendLine("X-WR-CALNAME:${escapeIcsText("$semester 課表")}")

    val baseAnchorMillis = semesterStartMillis ?: System.currentTimeMillis()
    val tzId = TimeZone.getDefault().id
    val dtFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss", Locale.US)

    courses.forEach { course ->
      val (startMillis, endMillis) = computeFirstCourseOccurrenceMillis(course, baseAnchorMillis)
      val byDay = isoDayToIcsByDay(course.dayOfWeek)
      val uid = "course-${course.id}-${course.semester.hashCode()}@studyplanner.local"
      val descParts = buildList {
        add("學期：${course.semester}")
        if (course.instructor.isNotBlank()) add("授課教師：${course.instructor}")
      }

      sb.appendLine("BEGIN:VEVENT")
      sb.appendLine("UID:$uid")
      sb.appendLine("DTSTAMP:${dtFormat.format(Date())}")
      sb.appendLine("DTSTART;TZID=$tzId:${dtFormat.format(Date(startMillis))}")
      sb.appendLine("DTEND;TZID=$tzId:${dtFormat.format(Date(endMillis))}")
      sb.appendLine("RRULE:FREQ=WEEKLY;BYDAY=$byDay;COUNT=${repeatWeeks.coerceIn(1, 30)}")
      sb.appendLine("SUMMARY:${escapeIcsText(course.courseName)}")
      if (course.classroom.isNotBlank()) {
        sb.appendLine("LOCATION:${escapeIcsText(course.classroom)}")
      }
      if (descParts.isNotEmpty()) {
        sb.appendLine("DESCRIPTION:${escapeIcsText(descParts.joinToString("\n"))}")
      }
      sb.appendLine("END:VEVENT")
    }

    sb.appendLine("END:VCALENDAR")
    return sb.toString()
  }

  fun computeFirstCourseOccurrenceMillis(
    course: CourseScheduleEntity,
    anchorMillis: Long,
  ): Pair<Long, Long> {
    val targetCalDay = isoDayToCalendarDay(course.dayOfWeek)
    val cal =
      Calendar.getInstance().apply {
        timeInMillis = anchorMillis
        set(Calendar.HOUR_OF_DAY, course.startMinuteOfDay / 60)
        set(Calendar.MINUTE, course.startMinuteOfDay % 60)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    var guard = 0
    while (cal.get(Calendar.DAY_OF_WEEK) != targetCalDay && guard < 7) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
      guard++
    }
    val startMillis = cal.timeInMillis
    val durationMin = (course.endMinuteOfDay - course.startMinuteOfDay).coerceAtLeast(15)
    val endMillis = startMillis + durationMin * 60_000L
    return startMillis to endMillis
  }

  fun exportStudyAnalyticsCsv(
    sessions: List<PomodoroSessionEntity>,
    tasks: List<StudyTaskEntity>,
    categoriesByKey: Map<String, TaskCategoryEntity>,
  ): String {
    val taskMap = tasks.associateBy { it.id }
    val sb = StringBuilder("\uFEFF")
    sb.appendLine("日期,完成時間,模式,關聯任務,課程,類型,預計分鐘,實際分鐘,偏差秒數")
    sessions.sortedByDescending { it.completedAtMillis }.forEach { s ->
      val task = s.taskId?.let { taskMap[it] }
      val taskTitle = task?.title ?: s.taskTitleSnapshot.orEmpty().ifBlank { "自由專注" }
      val courseName = task?.courseName.orEmpty()
      val catName =
        task?.let { TaskCategoryEntity.resolveName(it.categoryKey, categoriesByKey) }.orEmpty()
      val timeOnly = StudyFormatters.formatTimeOnly(s.completedAtMillis)
      val actualMin = String.format(Locale.US, "%.1f", s.effectiveActualSeconds() / 60f)
      sb.appendLine(
        listOf(
            s.dateKey,
            timeOnly,
            s.mode.label,
            taskTitle,
            courseName,
            catName,
            s.durationMinutes.toString(),
            actualMin,
            s.deviationSeconds.toString(),
          )
          .joinToString(",") { escapeCsvField(it) }
      )
    }
    return sb.toString()
  }

  private fun isoDayToIcsByDay(isoDay: Int): String =
    when (isoDay) {
      1 -> "MO"
      2 -> "TU"
      3 -> "WE"
      4 -> "TH"
      5 -> "FR"
      6 -> "SA"
      7 -> "SU"
      else -> "MO"
    }

  private fun isoDayToCalendarDay(isoDay: Int): Int =
    when (isoDay) {
      1 -> Calendar.MONDAY
      2 -> Calendar.TUESDAY
      3 -> Calendar.WEDNESDAY
      4 -> Calendar.THURSDAY
      5 -> Calendar.FRIDAY
      6 -> Calendar.SATURDAY
      7 -> Calendar.SUNDAY
      else -> Calendar.MONDAY
    }

  private fun escapeIcsText(raw: String): String =
    raw
      .replace("\\", "\\\\")
      .replace(";", "\\;")
      .replace(",", "\\,")
      .replace("\r\n", "\\n")
      .replace("\n", "\\n")

  private fun escapeCsvField(raw: String): String {
    val clean = raw.replace("\"", "\"\"")
    return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
      "\"$clean\""
    } else {
      clean
    }
  }
}
