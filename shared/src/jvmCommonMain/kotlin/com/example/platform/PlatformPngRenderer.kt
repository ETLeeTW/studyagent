package com.example.platform

import com.example.data.local.CourseScheduleEntity
import com.example.domain.WeeklyRecapSummary

expect object PlatformPngRenderer {
  fun renderWeeklyTimetablePngBytes(
    semester: String,
    courses: List<CourseScheduleEntity>,
    semesterWeekNumber: Int? = null,
    width: Int = 1440,
    height: Int = 1800,
  ): ByteArray

  fun renderWeeklyRecapPngBytes(
    recap: WeeklyRecapSummary,
    width: Int = 1080,
    height: Int = 1360,
  ): ByteArray
}
