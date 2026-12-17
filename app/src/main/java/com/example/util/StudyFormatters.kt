package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object StudyFormatters {
  private val dateTimeFormatter =
    ThreadLocal.withInitial { SimpleDateFormat("MM/dd (E) HH:mm", Locale.TRADITIONAL_CHINESE) }
  private val dateOnlyFormatter =
    ThreadLocal.withInitial { SimpleDateFormat("yyyy/MM/dd (E)", Locale.TRADITIONAL_CHINESE) }
  private val timeOnlyFormatter =
    ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }
  private val dateKeyFormatter =
    ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
  private val monthDayFormatter =
    ThreadLocal.withInitial { SimpleDateFormat("MM/dd", Locale.US) }

  fun formatMinuteOfDay(minutes: Int): String {
    val clamped = minutes.coerceIn(0, 23 * 60 + 59)
    val h = clamped / 60
    val m = clamped % 60
    return String.format(Locale.US, "%02d:%02d", h, m)
  }

  fun dayOfWeekLabel(dayOfWeek: Int): String =
    when (dayOfWeek) {
      1 -> "週一"
      2 -> "週二"
      3 -> "週三"
      4 -> "週四"
      5 -> "週五"
      6 -> "週六"
      7 -> "週日"
      else -> "週一"
    }

  fun dayOfWeekShortLabel(dayOfWeek: Int): String =
    when (dayOfWeek) {
      1 -> "一"
      2 -> "二"
      3 -> "三"
      4 -> "四"
      5 -> "五"
      6 -> "六"
      7 -> "日"
      else -> "一"
    }

  fun todayDayOfWeek(): Int {
    val calDay = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    return when (calDay) {
      Calendar.MONDAY -> 1
      Calendar.TUESDAY -> 2
      Calendar.WEDNESDAY -> 3
      Calendar.THURSDAY -> 4
      Calendar.FRIDAY -> 5
      Calendar.SATURDAY -> 6
      Calendar.SUNDAY -> 7
      else -> 1
    }
  }

  fun formatCountdown(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
  }

  fun formatDurationMinutes(totalMinutes: Int): String {
    if (totalMinutes <= 0) return "0 分鐘"
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
      hours > 0 && mins > 0 -> "${hours} 小時 ${mins} 分"
      hours > 0 -> "${hours} 小時"
      else -> "${mins} 分鐘"
    }
  }

  fun formatDateTime(millis: Long): String =
    dateTimeFormatter.get()!!.format(Date(millis))

  fun formatDateOnly(millis: Long): String =
    dateOnlyFormatter.get()!!.format(Date(millis))

  fun formatTimeOnly(millis: Long): String =
    timeOnlyFormatter.get()!!.format(Date(millis))

  fun formatDateKey(millis: Long): String =
    dateKeyFormatter.get()!!.format(Date(millis))

  fun formatMonthDay(millis: Long): String =
    monthDayFormatter.get()!!.format(Date(millis))
}
