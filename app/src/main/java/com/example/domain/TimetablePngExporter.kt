package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.local.CourseScheduleEntity
import com.example.util.StudyFormatters
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object TimetablePngExporter {

  private val COURSE_ACCENTS =
    intArrayOf(
      Color.rgb(27, 73, 101),
      Color.rgb(42, 157, 143),
      Color.rgb(224, 122, 95),
      Color.rgb(91, 86, 156),
      Color.rgb(181, 84, 100),
      Color.rgb(45, 106, 79),
    )

  fun renderWeeklyTimetableBitmap(
    semester: String,
    courses: List<CourseScheduleEntity>,
    semesterWeekNumber: Int? = null,
    width: Int = 1440,
    height: Int = 1800,
  ): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // Warm paper background
    canvas.drawColor(Color.rgb(248, 249, 252))

    val headerPad = 56f
    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 28, 36)
        textSize = 54f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val subPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(92, 102, 118)
        textSize = 30f
      }

    val weekSuffix = semesterWeekNumber?.let { " · 第 $it 週" } ?: ""
    canvas.drawText("$semester 週課表$weekSuffix", headerPad, 96f, titlePaint)
    val totalCredits = courses.map { it.courseName.trim() to it.credits }.distinctBy { it.first }.sumOf { it.second.toDouble() }
    val creditSuffix = if (totalCredits > 0.0) " · 共 %.1f 學分".format(totalCredits) else ""
    canvas.drawText("共 ${courses.size} 堂課程$creditSuffix · 學程規劃 StudyPlanner", headerPad, 142f, subPaint)

    val startHour = ((courses.minOfOrNull { it.startMinuteOfDay } ?: (8 * 60)) / 60).coerceIn(6, 8)
    val endHour = (((courses.maxOfOrNull { it.endMinuteOfDay } ?: (21 * 60)) + 59) / 60).coerceIn(18, 22)
    val totalHours = (endHour - startHour).coerceAtLeast(8)

    val rulerWidth = 104f
    val gridLeft = headerPad + rulerWidth
    val gridRight = width - headerPad
    val headerRowTop = 186f
    val headerRowHeight = 56f
    val gridTop = headerRowTop + headerRowHeight + 12f
    val gridBottom = height - 70f
    val gridHeight = gridBottom - gridTop
    val hourHeight = gridHeight / totalHours.toFloat()

    val hasWeekendCourses = courses.any { it.dayOfWeek >= 6 }
    val dayCount = if (hasWeekendCourses) 7 else 5
    val colGap = 12f
    val colWidth = (gridRight - gridLeft - colGap * (dayCount - 1)) / dayCount.toFloat()

    val dayHeaderBgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(225, 234, 246)
      }
    val dayHeaderTextPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(27, 73, 101)
        textSize = 28f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }

    for (dayIdx in 0 until dayCount) {
      val day = dayIdx + 1
      val left = gridLeft + dayIdx * (colWidth + colGap)
      val rect = RectF(left, headerRowTop, left + colWidth, headerRowTop + headerRowHeight)
      canvas.drawRoundRect(rect, 18f, 18f, dayHeaderBgPaint)
      canvas.drawText(
        StudyFormatters.dayOfWeekLabel(day),
        rect.centerX(),
        rect.centerY() + 10f,
        dayHeaderTextPaint,
      )
    }

    val colBgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
      }
    for (dayIdx in 0 until dayCount) {
      val left = gridLeft + dayIdx * (colWidth + colGap)
      canvas.drawRoundRect(RectF(left, gridTop, left + colWidth, gridBottom), 20f, 20f, colBgPaint)
    }

    val linePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(230, 233, 240)
        strokeWidth = 2f
      }
    val rulerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(110, 118, 132)
        textSize = 24f
        typeface = Typeface.MONOSPACE
      }

    for (h in 0..totalHours) {
      val y = gridTop + h * hourHeight
      canvas.drawLine(gridLeft, y, gridRight, y, linePaint)
      if (h < totalHours) {
        canvas.drawText(String.format("%02d:00", startHour + h), headerPad, y + 24f, rulerPaint)
      }
    }

    val blockBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val blockBorderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
      }
    val blockTextPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 26, 34)
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val blockSubPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(74, 84, 98)
        textSize = 20f
      }

    courses
      .filter { it.dayOfWeek in 1..dayCount }
      .forEach { course ->
        val dayIdx = course.dayOfWeek - 1
        val startHours = (course.startMinuteOfDay - startHour * 60) / 60f
        val durationHours = ((course.endMinuteOfDay - course.startMinuteOfDay).coerceAtLeast(30)) / 60f
        if (startHours < 0f) return@forEach

        val left = gridLeft + dayIdx * (colWidth + colGap) + 6f
        val right = left + colWidth - 12f
        val top = (gridTop + startHours * hourHeight + 3f).coerceAtLeast(gridTop)
        val bottom = (top + durationHours * hourHeight - 6f).coerceAtMost(gridBottom)
        if (bottom <= top + 12f) return@forEach

        val accent = COURSE_ACCENTS[course.colorIndex.mod(COURSE_ACCENTS.size)]
        blockBgPaint.color =
          Color.argb(36, Color.red(accent), Color.green(accent), Color.blue(accent))
        blockBorderPaint.color =
          Color.argb(170, Color.red(accent), Color.green(accent), Color.blue(accent))

        val rect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(rect, 18f, 18f, blockBgPaint)
        canvas.drawRoundRect(rect, 18f, 18f, blockBorderPaint)

        val textWidth = (right - left - 18f).toInt().coerceAtLeast(24)
        canvas.save()
        canvas.translate(left + 10f, top + 10f)
        val nameLayout =
          StaticLayout.Builder.obtain(course.courseName, 0, course.courseName.length, blockTextPaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()
        nameLayout.draw(canvas)

        val timeText =
          "${StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay)}–${StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay)}"
        val detail =
          if (course.classroom.isNotBlank()) "$timeText\n${course.classroom}" else timeText
        val subOffset = nameLayout.height + 6f
        if (top + 10f + subOffset + 24f < bottom) {
          canvas.translate(0f, subOffset)
          val subLayout =
            StaticLayout.Builder.obtain(detail, 0, detail.length, blockSubPaint, textWidth)
              .setAlignment(Layout.Alignment.ALIGN_NORMAL)
              .setMaxLines(2)
              .build()
          subLayout.draw(canvas)
        }
        canvas.restore()
      }

    return bitmap
  }

  fun writeBitmapPng(bitmap: Bitmap, outputStream: OutputStream) {
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
    outputStream.flush()
  }

  fun saveToShareableUri(
    context: Context,
    semester: String,
    courses: List<CourseScheduleEntity>,
    semesterWeekNumber: Int? = null,
  ): Uri {
    val dir = File(context.cacheDir, "shared_timetables").apply { mkdirs() }
    val safeName = semester.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val file = File(dir, "timetable_$safeName.png")
    val bitmap = renderWeeklyTimetableBitmap(semester, courses, semesterWeekNumber)
    try {
      FileOutputStream(file).use { out -> writeBitmapPng(bitmap, out) }
    } finally {
      bitmap.recycle()
    }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }
}
