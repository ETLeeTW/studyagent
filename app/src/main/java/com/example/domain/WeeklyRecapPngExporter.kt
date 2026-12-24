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
import com.example.util.StudyFormatters
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

object WeeklyRecapPngExporter {

  fun renderRecapBitmap(
    recap: WeeklyRecapSummary,
    width: Int = 1080,
    height: Int = 1360,
  ): Bitmap {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // Warm paper background
    canvas.drawColor(Color.rgb(246, 248, 252))

    val pad = 56f
    val headerCardPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(27, 73, 101)
      }
    val headerRect = RectF(pad, pad, width - pad, 340f)
    canvas.drawRoundRect(headerRect, 36f, 36f, headerCardPaint)

    val badgePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(198, 231, 255)
        textSize = 26f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    canvas.drawText("每週學習回顧 · ${recap.weekRangeLabel}", pad + 40f, pad + 64f, badgePaint)

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 54f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    canvas.drawText("StudyPlanner 學習週報", pad + 40f, pad + 132f, titlePaint)

    val headlinePaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(225, 241, 255)
        textSize = 28f
      }
    canvas.save()
    canvas.translate(pad + 40f, pad + 162f)
    val headlineLayout =
      StaticLayout.Builder.obtain(
          recap.headline,
          0,
          recap.headline.length,
          headlinePaint,
          (width - pad * 2 - 80f).toInt(),
        )
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setMaxLines(2)
        .build()
    headlineLayout.draw(canvas)
    canvas.restore()

    // 2x2 KPI Cards
    val cardPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
      }
    val kpiLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(92, 102, 118)
        textSize = 26f
      }
    val kpiValPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 26, 36)
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    val kpiSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(42, 157, 143)
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }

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
      canvas.drawRoundRect(RectF(left, top, left + kpiW, top + kpiH), 28f, 28f, cardPaint)
      canvas.drawText(label, left + 28f, top + 48f, kpiLabelPaint)
      canvas.drawText(value, left + 28f, top + 108f, kpiValPaint)
      canvas.drawText(sub, left + 28f, top + 150f, kpiSubPaint)
    }

    // Heatmap thumbnail card
    val heatTop = kpiTop2 + kpiH + 28f
    val heatBottom = height - 110f
    canvas.drawRoundRect(RectF(pad, heatTop, width - pad, heatBottom), 32f, 32f, cardPaint)

    val sectionTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(24, 28, 36)
        textSize = 34f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
    canvas.drawText("本週專注熱力分佈（週一至週日 × 4 小時時段）", pad + 32f, heatTop + 56f, sectionTitlePaint)

    val gridLeft = pad + 140f
    val gridRight = width - pad - 36f
    val gridTop = heatTop + 96f
    val gridBottom = heatBottom - 44f
    val cellGap = 12f
    val cols = 7
    val rows = 6
    val cellW = (gridRight - gridLeft - cellGap * (cols - 1)) / cols.toFloat()
    val cellH = (gridBottom - gridTop - cellGap * (rows - 1)) / rows.toFloat()

    val axisPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(104, 114, 130)
        textSize = 24f
      }
    val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val slotLabels = listOf("00–04", "04–08", "08–12", "12–16", "16–20", "20–24")
    for (s in 0 until rows) {
      val y = gridTop + s * (cellH + cellGap) + cellH * 0.65f
      canvas.drawText(slotLabels[s], pad + 32f, y, axisPaint)
    }

    val cellMap = recap.heatmapCells.associateBy { it.dayOfWeek to it.hourSlot }
    for (d in 1..cols) {
      val x = gridLeft + (d - 1) * (cellW + cellGap)
      for (s in 0 until rows) {
        val y = gridTop + s * (cellH + cellGap)
        val cell = cellMap[d to s]
        val intensity = (cell?.intensity ?: 0f).coerceIn(0f, 1f)
        cellPaint.color =
          when {
            intensity <= 0.01f -> Color.rgb(236, 240, 247)
            intensity < 0.35f -> Color.rgb(186, 224, 219)
            intensity < 0.70f -> Color.rgb(92, 184, 172)
            else -> Color.rgb(27, 73, 101)
          }
        canvas.drawRoundRect(RectF(x, y, x + cellW, y + cellH), 14f, 14f, cellPaint)
      }
    }

    val footerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(112, 122, 138)
        textSize = 24f
      }
    canvas.drawText("學程規劃 StudyPlanner · 本機離線學習分析產生", pad, height - 48f, footerPaint)

    return bitmap
  }

  fun writeBitmapPng(bitmap: Bitmap, outputStream: OutputStream) {
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
    outputStream.flush()
  }

  fun saveToShareableUri(context: Context, recap: WeeklyRecapSummary): Uri {
    val dir = File(context.cacheDir, "shared_recaps").apply { mkdirs() }
    val file = File(dir, "weekly_recap_${System.currentTimeMillis() / 60_000L}.png")
    val bitmap = renderRecapBitmap(recap)
    try {
      FileOutputStream(file).use { out -> writeBitmapPng(bitmap, out) }
    } finally {
      bitmap.recycle()
    }
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }
}
