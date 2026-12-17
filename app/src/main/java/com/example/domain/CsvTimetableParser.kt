package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import kotlin.math.abs

@Immutable
data class CsvParseResult(
  val courses: List<CourseScheduleEntity>,
  val errors: List<String>,
  val skippedHeader: Boolean,
)

object CsvTimetableParser {

  const val SAMPLE_CSV: String =
    """課程名稱,星期,開始時間,結束時間,教室,教師
資料結構與演算法,週一,09:10,12:00,資電館 204,陳志明
人機互動設計,週二,13:10,16:00,設計學院 305,林雅婷
軟體工程專題,週三,10:10,12:00,工程一館 102,張家豪
行動裝置開發,週四,14:10,17:00,資電館 401,李宗翰
專題研討與簡報,週五,09:10,11:00,管理大樓 201,黃淑芬"""

  fun parse(rawContent: String, semester: String = "114-2"): CsvParseResult {
    val cleaned = rawContent.removePrefix("\uFEFF").trim()
    if (cleaned.isEmpty()) {
      return CsvParseResult(emptyList(), listOf("請輸入或選擇非空的 CSV 課表內容"), false)
    }

    val lines =
      cleaned
        .split(Regex("\r?\n"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    if (lines.isEmpty()) {
      return CsvParseResult(emptyList(), listOf("找不到任何課表資料列"), false)
    }

    val parsedCourses = mutableListOf<CourseScheduleEntity>()
    val errors = mutableListOf<String>()
    var skippedHeader = false

    lines.forEachIndexed { index, line ->
      val fields = splitCsvLine(line)
      val lineNo = index + 1

      if (index == 0 && isHeaderRow(fields)) {
        skippedHeader = true
        return@forEachIndexed
      }

      if (fields.size < 4) {
        errors.add("第 $lineNo 行欄位不足（至少需要：課程名稱,星期,開始時間,結束時間）")
        return@forEachIndexed
      }

      val courseName = fields[0].trim()
      if (courseName.isEmpty()) {
        errors.add("第 $lineNo 行課程名稱不可為空")
        return@forEachIndexed
      }

      val dayOfWeek = parseDayOfWeek(fields[1])
      if (dayOfWeek == null) {
        errors.add("第 $lineNo 行星期格式無法辨識：「${fields[1].trim()}」")
        return@forEachIndexed
      }

      val startMinute = parseTimeToMinutes(fields[2])
      val endMinute = parseTimeToMinutes(fields[3])
      if (startMinute == null || endMinute == null) {
        errors.add("第 $lineNo 行時間格式錯誤，請使用 HH:mm（例如 09:10）")
        return@forEachIndexed
      }

      if (endMinute <= startMinute) {
        errors.add("第 $lineNo 行結束時間必須晚於開始時間")
        return@forEachIndexed
      }

      val classroom = fields.getOrNull(4)?.trim().orEmpty()
      val instructor = fields.getOrNull(5)?.trim().orEmpty()

      parsedCourses.add(
        CourseScheduleEntity(
          courseName = courseName,
          semester = semester,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMinute,
          endMinuteOfDay = endMinute,
          classroom = classroom,
          instructor = instructor,
          colorIndex = abs(courseName.hashCode()) % 6,
        )
      )
    }

    return CsvParseResult(courses = parsedCourses, errors = errors, skippedHeader = skippedHeader)
  }

  private fun isHeaderRow(fields: List<String>): Boolean {
    val first = fields.firstOrNull()?.trim()?.lowercase().orEmpty()
    return first == "課程名稱" ||
      first == "課程" ||
      first == "course" ||
      first == "course_name" ||
      first == "name"
  }

  fun parseDayOfWeek(raw: String): Int? {
    val normalized =
      raw
        .trim()
        .lowercase()
        .removePrefix("星期")
        .removePrefix("禮拜")
        .removePrefix("週")
        .removePrefix("周")
        .trim()

    return when (normalized) {
      "1", "一", "mon", "monday" -> 1
      "2", "二", "tue", "tues", "tuesday" -> 2
      "3", "三", "wed", "wednesday" -> 3
      "4", "四", "thu", "thur", "thursday" -> 4
      "5", "五", "fri", "friday" -> 5
      "6", "六", "sat", "saturday" -> 6
      "7", "日", "天", "0", "sun", "sunday" -> 7
      else -> null
    }
  }

  fun parseTimeToMinutes(raw: String): Int? {
    val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(raw.trim()) ?: return null
    val hour = match.groupValues[1].toIntOrNull() ?: return null
    val minute = match.groupValues[2].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
  }

  fun splitCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      when {
        ch == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            current.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        ch == ',' && !inQuotes -> {
          result.add(current.toString())
          current.clear()
        }
        else -> current.append(ch)
      }
      i++
    }
    result.add(current.toString())
    return result
  }
}
