package com.example.platform

import com.example.data.local.CourseScheduleEntity
import com.example.domain.WeeklyRecapSummary
import com.example.util.StudyFormatters
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

actual object PlatformPngRenderer {
  private val COURSE_ACCENTS =
    arrayOf(
      Color(27, 73, 101),
      Color(42, 157, 143),
      Color(224, 122, 95),
      Color(91, 86, 156),
      Color(181, 84, 100),
      Color(45, 106, 79),
    )

  private fun pickUiFont(style: Int, size: Int): Font {
    val available =
      runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
      }.getOrDefault(emptySet())
    val family =
      listOf("Microsoft JhengHei", "PingFang TC", "Noto Sans CJK TC", "Noto Sans TC", Font.SANS_SERIF)
        .firstOrNull { it in available } ?: Font.SANS_SERIF
    return Font(family, style, size)
  }

  private fun BufferedImage.toPngByteArray(): ByteArray =
    ByteArrayOutputStream().use { out ->
      ImageIO.write(this, "PNG", out)
      out.toByteArray()
    }

  private fun Graphics2D.enableAntialias() {
    setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
  }

  private fun drawWrappedLines(
    g: Graphics2D,
    text: String,
    x: Float,
    startY: Float,
    maxWidth: Float,
    maxLines: Int,
  ): Float {
    val fm = g.fontMetrics
    val lineHeight = fm.height.toFloat()
    val lines = mutableListOf<String>()
    val current = StringBuilder()
    for (ch in text) {
      if (ch == '\n') {
        lines.add(current.toString())
        current.clear()
        if (lines.size >= maxLines) break
        continue
      }
      val next = current.toString() + ch
      if (fm.stringWidth(next) > maxWidth && current.isNotEmpty()) {
        lines.add(current.toString())
        current.clear()
        if (lines.size >= maxLines) break
      }
      current.append(ch)
    }
    if (lines.size < maxLines && current.isNotEmpty()) {
      lines.add(current.toString())
    }
    var y = startY
    lines.take(maxLines).forEachIndexed { idx, line ->
      val drawn =
        if (idx == maxLines - 1 && line.length > 2 && text.length > lines.sumOf { it.length }) {
          line.dropLast(1) + "…"
        } else {
          line
        }
      g.drawString(drawn, x, y)
      y += lineHeight
    }
    return lines.take(maxLines).size * lineHeight
  }

  actual fun renderWeeklyTimetablePngBytes(
    semester: String,
    courses: List<CourseScheduleEntity>,
    semesterWeekNumber: Int?,
    width: Int,
    height: Int,
  ): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    try {
      g.enableAntialias()
      g.color = Color(248, 249, 252)
      g.fillRect(0, 0, width, height)

      val headerPad = 56f
      g.color = Color(24, 28, 36)
      g.font = pickUiFont(Font.BOLD, 50)
      val weekSuffix = semesterWeekNumber?.let { " · 第 $it 週" } ?: ""
      g.drawString("$semester 週課表$weekSuffix", headerPad, 96f)

      g.color = Color(92, 102, 118)
      g.font = pickUiFont(Font.PLAIN, 28)
      val totalCredits =
        courses.map { it.courseName.trim() to it.credits }.distinctBy { it.first }.sumOf { it.second.toDouble() }
      val creditSuffix = if (totalCredits > 0.0) " · 共 %.1f 學分".format(totalCredits) else ""
      g.drawString("共 ${courses.size} 堂課程$creditSuffix · 學程規劃 StudyPlanner", headerPad, 142f)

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

      val headerFont = pickUiFont(Font.BOLD, 26)
      for (dayIdx in 0 until dayCount) {
        val day = dayIdx + 1
        val left = gridLeft + dayIdx * (colWidth + colGap)
        g.color = Color(225, 234, 246)
        g.fill(RoundRectangle2D.Float(left, headerRowTop, colWidth, headerRowHeight, 18f, 18f))

        g.color = Color(27, 73, 101)
        g.font = headerFont
        val label = StudyFormatters.dayOfWeekLabel(day)
        val fm = g.fontMetrics
        val labelX = left + (colWidth - fm.stringWidth(label)) / 2f
        val labelY = headerRowTop + (headerRowHeight + fm.ascent - fm.descent) / 2f
        g.drawString(label, labelX, labelY)
      }

      g.color = Color.WHITE
      for (dayIdx in 0 until dayCount) {
        val left = gridLeft + dayIdx * (colWidth + colGap)
        g.fill(RoundRectangle2D.Float(left, gridTop, colWidth, gridBottom - gridTop, 20f, 20f))
      }

      val rulerFont = Font(Font.MONOSPACED, Font.PLAIN, 22)
      for (h in 0..totalHours) {
        val y = gridTop + h * hourHeight
        g.color = Color(230, 233, 240)
        g.stroke = BasicStroke(2f)
        g.drawLine(gridLeft.toInt(), y.toInt(), gridRight.toInt(), y.toInt())
        if (h < totalHours) {
          g.color = Color(110, 118, 132)
          g.font = rulerFont
          g.drawString(String.format("%02d:00", startHour + h), headerPad, y + 24f)
        }
      }

      val titleFont = pickUiFont(Font.BOLD, 22)
      val subFont = pickUiFont(Font.PLAIN, 18)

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
          val rect = RoundRectangle2D.Float(left, top, right - left, bottom - top, 18f, 18f)
          g.color = Color(accent.red, accent.green, accent.blue, 36)
          g.fill(rect)
          g.color = Color(accent.red, accent.green, accent.blue, 170)
          g.stroke = BasicStroke(3f)
          g.draw(rect)

          val textWidth = (right - left - 20f).coerceAtLeast(24f)
          g.color = Color(22, 26, 34)
          g.font = titleFont
          val usedTitleHeight =
            drawWrappedLines(
              g = g,
              text = course.courseName,
              x = left + 10f,
              startY = top + g.fontMetrics.ascent + 8f,
              maxWidth = textWidth,
              maxLines = 2,
            )

          val timeText =
            "${StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay)}–${StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay)}"
          val detail =
            if (course.classroom.isNotBlank()) "$timeText\n${course.classroom}" else timeText
          val nextBaseline = top + 12f + usedTitleHeight + 16f
          if (nextBaseline < bottom - 8f) {
            g.color = Color(74, 84, 98)
            g.font = subFont
            drawWrappedLines(
              g = g,
              text = detail,
              x = left + 10f,
              startY = nextBaseline,
              maxWidth = textWidth,
              maxLines = 2,
            )
          }
        }
    } finally {
      g.dispose()
    }
    return image.toPngByteArray()
  }

  actual fun renderWeeklyRecapPngBytes(
    recap: WeeklyRecapSummary,
    width: Int,
    height: Int,
  ): ByteArray {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g = image.createGraphics()
    try {
      g.enableAntialias()
      g.color = Color(246, 248, 252)
      g.fillRect(0, 0, width, height)

      val pad = 56f
      g.color = Color(27, 73, 101)
      g.fill(RoundRectangle2D.Float(pad, pad, width - pad * 2, 340f - pad, 36f, 36f))

      g.color = Color(198, 231, 255)
      g.font = pickUiFont(Font.BOLD, 24)
      g.drawString("每週學習回顧 · ${recap.weekRangeLabel}", pad + 40f, pad + 64f)

      g.color = Color.WHITE
      g.font = pickUiFont(Font.BOLD, 50)
      g.drawString("StudyPlanner 學習週報", pad + 40f, pad + 132f)

      g.color = Color(225, 241, 255)
      g.font = pickUiFont(Font.PLAIN, 26)
      drawWrappedLines(
        g = g,
        text = recap.headline,
        x = pad + 40f,
        startY = pad + 190f,
        maxWidth = width - pad * 2 - 80f,
        maxLines = 2,
      )

      val colGap = 24f
      val kpiW = (width - pad * 2 - colGap) / 2f
      val kpiH = 180f
      val kpiTop1 = 376f
      val kpiTop2 = kpiTop1 + kpiH + 22f

      val kpis =
        listOf(
          Triple("本週專注時長", StudyFormatters.formatDurationSeconds(recap.totalFocusSeconds), "${recap.focusSessionCount} 次完成"),
          Triple("本週完成任務", "${recap.completedTasksCount} 項", "持續累積進度"),
          Triple("最投入科目", recap.topCourseName.take(10), if (recap.topCourseMinutes > 0) "${recap.topCourseMinutes} 分鐘" else "待累積"),
          Triple("最佳連續天數", "${recap.bestStreakDays} 天", "目前連續 ${recap.currentStreakDays} 天"),
        )

      kpis.forEachIndexed { idx, (label, value, sub) ->
        val col = idx % 2
        val row = idx / 2
        val left = pad + col * (kpiW + colGap)
        val top = if (row == 0) kpiTop1 else kpiTop2
        g.color = Color.WHITE
        g.fill(RoundRectangle2D.Float(left, top, kpiW, kpiH, 28f, 28f))

        g.color = Color(92, 102, 118)
        g.font = pickUiFont(Font.PLAIN, 24)
        g.drawString(label, left + 28f, top + 48f)

        g.color = Color(22, 26, 36)
        g.font = pickUiFont(Font.BOLD, 42)
        g.drawString(value, left + 28f, top + 108f)

        g.color = Color(42, 157, 143)
        g.font = pickUiFont(Font.BOLD, 22)
        g.drawString(sub, left + 28f, top + 150f)
      }

      val heatTop = kpiTop2 + kpiH + 28f
      val heatBottom = height - 110f
      g.color = Color.WHITE
      g.fill(RoundRectangle2D.Float(pad, heatTop, width - pad * 2, heatBottom - heatTop, 32f, 32f))

      g.color = Color(24, 28, 36)
      g.font = pickUiFont(Font.BOLD, 32)
      g.drawString("本週專注熱力分佈（週一至週日 × 4 小時時段）", pad + 32f, heatTop + 56f)

      val gridLeft = pad + 140f
      val gridRight = width - pad - 36f
      val gridTop = heatTop + 96f
      val gridBottom = heatBottom - 44f
      val cellGap = 12f
      val cols = 7
      val rows = 6
      val cellW = (gridRight - gridLeft - cellGap * (cols - 1)) / cols.toFloat()
      val cellH = (gridBottom - gridTop - cellGap * (rows - 1)) / rows.toFloat()

      g.font = pickUiFont(Font.PLAIN, 22)
      val slotLabels = listOf("00–04", "04–08", "08–12", "12–16", "16–20", "20–24")
      for (s in 0 until rows) {
        g.color = Color(104, 114, 130)
        val y = gridTop + s * (cellH + cellGap) + cellH * 0.65f
        g.drawString(slotLabels[s], pad + 32f, y)
      }

      val cellMap = recap.heatmapCells.associateBy { it.dayOfWeek to it.hourSlot }
      for (d in 1..cols) {
        val x = gridLeft + (d - 1) * (cellW + cellGap)
        for (s in 0 until rows) {
          val y = gridTop + s * (cellH + cellGap)
          val cell = cellMap[d to s]
          val intensity = (cell?.intensity ?: 0f).coerceIn(0f, 1f)
          g.color =
            when {
              intensity <= 0.01f -> Color(236, 240, 247)
              intensity < 0.35f -> Color(186, 224, 219)
              intensity < 0.70f -> Color(92, 184, 172)
              else -> Color(27, 73, 101)
            }
          g.fill(RoundRectangle2D.Float(x, y, cellW, cellH, 14f, 14f))
        }
      }

      g.color = Color(112, 122, 138)
      g.font = pickUiFont(Font.PLAIN, 22)
      g.drawString("學程規劃 StudyPlanner · 本機離線學習分析產生", pad, height - 48f)
    } finally {
      g.dispose()
    }
    return image.toPngByteArray()
  }
}
