package com.example.platform

import com.example.data.local.CourseScheduleEntity
import com.example.domain.TimetablePngExporter
import com.example.domain.WeeklyRecapPngExporter
import com.example.domain.WeeklyRecapSummary
import java.io.ByteArrayOutputStream

actual object PlatformPngRenderer {
  actual fun renderWeeklyTimetablePngBytes(
    semester: String,
    courses: List<CourseScheduleEntity>,
    semesterWeekNumber: Int?,
    width: Int,
    height: Int,
  ): ByteArray {
    val bitmap =
      TimetablePngExporter.renderWeeklyTimetableBitmap(
        semester = semester,
        courses = courses,
        semesterWeekNumber = semesterWeekNumber,
        width = width,
        height = height,
      )
    return try {
      ByteArrayOutputStream().use { out ->
        TimetablePngExporter.writeBitmapPng(bitmap, out)
        out.toByteArray()
      }
    } finally {
      bitmap.recycle()
    }
  }

  actual fun renderWeeklyRecapPngBytes(
    recap: WeeklyRecapSummary,
    width: Int,
    height: Int,
  ): ByteArray {
    val bitmap =
      WeeklyRecapPngExporter.renderRecapBitmap(
        recap = recap,
        width = width,
        height = height,
      )
    return try {
      ByteArrayOutputStream().use { out ->
        WeeklyRecapPngExporter.writeBitmapPng(bitmap, out)
        out.toByteArray()
      }
    } finally {
      bitmap.recycle()
    }
  }
}
