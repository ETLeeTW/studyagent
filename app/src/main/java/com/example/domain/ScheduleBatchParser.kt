package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

enum class ScheduleImportFormat(val label: String) {
  AUTO("自動辨識"),
  CSV("CSV"),
  JSON("JSON"),
}

@Immutable
data class ScheduleBatchParseResult(
  val tasks: List<StudyTaskEntity>,
  val errors: List<String>,
  val detectedFormat: ScheduleImportFormat,
)

object ScheduleBatchParser {

  private val DATE_TIME_PATTERNS =
    listOf(
      "yyyy-MM-dd HH:mm:ss",
      "yyyy-MM-dd HH:mm",
      "yyyy/MM/dd HH:mm:ss",
      "yyyy/MM/dd HH:mm",
      "yyyy-MM-dd'T'HH:mm:ss",
      "yyyy-MM-dd'T'HH:mm",
      "yyyy-MM-dd",
      "yyyy/MM/dd",
    )

  fun sampleCsv(): String {
    val day1 = offsetDateString(daysFromToday = 1)
    val day2 = offsetDateString(daysFromToday = 2)
    val day3 = offsetDateString(daysFromToday = 4)
    return """標題,課程,類型,優先順序,開始時間,結束時間,備註,待辦事項
資料結構第三次作業,資料結構與演算法,作業,高,$day1 19:00,$day1 21:30,完成紅黑樹實作與複雜度分析,實作插入旋轉;撰寫單元測試;整理心得
人機互動期中簡報,人機互動設計,簡報,高,$day2 14:00,$day2 16:00,準備 10 分鐘原型展示,繪製流程圖;錄製 Demo 影片
行動裝置開發閱讀筆記,行動裝置開發,其他,中,$day3 10:00,$day3 11:30,第 5 章 Compose 狀態管理,整理 State Hoisting 重點"""
  }

  fun sampleJson(): String {
    val day1 = offsetDateString(daysFromToday = 1)
    val day2 = offsetDateString(daysFromToday = 3)
    return """[
  {
    "title": "軟體工程期末專題規劃",
    "courseName": "軟體工程專題",
    "category": "專案",
    "priority": "高",
    "startTime": "$day1 18:30",
    "dueTime": "$day1 21:00",
    "notes": "確認分工與里程碑排程",
    "checklist": ["訂定系統架構", "建立 Git 分支規範", "指派測試項目"]
  },
  {
    "title": "演算法小考複習",
    "courseName": "資料結構與演算法",
    "category": "考試",
    "priority": "中",
    "startTime": "$day2 09:00",
    "dueTime": "$day2 11:30",
    "notes": "動態規劃與圖論最短路徑",
    "checklist": ["複習 Dijkstra", "練習 3 題 DP 考古題"]
  }
]"""
  }

  fun parse(
    rawContent: String,
    format: ScheduleImportFormat = ScheduleImportFormat.AUTO,
    defaultSyncEnabled: Boolean = true,
    categories: List<TaskCategoryEntity> = TaskCategoryEntity.defaults(),
  ): ScheduleBatchParseResult {
    val cleaned = rawContent.removePrefix("\uFEFF").trim()
    if (cleaned.isEmpty()) {
      return ScheduleBatchParseResult(
        tasks = emptyList(),
        errors = listOf("請上傳或貼上非空的 CSV 或 JSON 排程內容"),
        detectedFormat = format,
      )
    }

    val effectiveFormat =
      when (format) {
        ScheduleImportFormat.AUTO ->
          if (cleaned.startsWith("{") || cleaned.startsWith("[")) ScheduleImportFormat.JSON
          else ScheduleImportFormat.CSV
        ScheduleImportFormat.CSV -> ScheduleImportFormat.CSV
        ScheduleImportFormat.JSON -> ScheduleImportFormat.JSON
      }

    return when (effectiveFormat) {
      ScheduleImportFormat.JSON -> parseJson(cleaned, defaultSyncEnabled, categories)
      ScheduleImportFormat.CSV,
      ScheduleImportFormat.AUTO -> parseCsv(cleaned, defaultSyncEnabled, categories)
    }
  }

  private fun parseCsv(
    cleaned: String,
    defaultSyncEnabled: Boolean,
    categories: List<TaskCategoryEntity>,
  ): ScheduleBatchParseResult {
    val lines =
      cleaned
        .split(Regex("\r?\n"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    if (lines.isEmpty()) {
      return ScheduleBatchParseResult(emptyList(), listOf("找不到任何 CSV 排程資料列"), ScheduleImportFormat.CSV)
    }

    val firstFields = CsvTimetableParser.splitCsvLine(lines.first())
    val headerMap = detectCsvHeaderMapping(firstFields)
    val startIndex = if (headerMap != null) 1 else 0

    if (startIndex >= lines.size) {
      return ScheduleBatchParseResult(emptyList(), listOf("CSV 僅包含標題列，缺少排程資料列"), ScheduleImportFormat.CSV)
    }

    val tasks = mutableListOf<StudyTaskEntity>()
    val errors = mutableListOf<String>()

    for (i in startIndex until lines.size) {
      val lineNo = i + 1
      val fields = CsvTimetableParser.splitCsvLine(lines[i])

      fun field(key: String, positionalIdx: Int): String {
        val idx = headerMap?.get(key) ?: positionalIdx
        return fields.getOrNull(idx)?.trim().orEmpty()
      }

      val title = field("title", 0)
      if (title.isEmpty()) {
        errors.add("第 $lineNo 行任務標題不可為空")
        continue
      }

      val courseName = field("course", 1)
      val categoryRaw = field("category", 2)
      val categoryKey = parseCategoryKey(categoryRaw, categories)
      if (categoryRaw.isNotEmpty() && categoryKey == null) {
        errors.add("第 $lineNo 行類型無法辨識：「$categoryRaw」（支援自訂類型名稱或 作業/簡報/專案/考試/其他）")
        continue
      }

      val priorityRaw = field("priority", 3)
      val priority = parsePriority(priorityRaw)
      if (priorityRaw.isNotEmpty() && priority == null) {
        errors.add("第 $lineNo 行優先順序無法辨識：「$priorityRaw」（支援 高/中/低）")
        continue
      }

      val startRaw = field("start", 4)
      val dueRaw = field("due", 5)
      val parsedTimes = resolveStartAndDueMillis(startRaw, dueRaw, "第 $lineNo 行")
      if (parsedTimes.error != null) {
        errors.add(parsedTimes.error)
        continue
      }

      val notesRaw = field("notes", 6)
      val checklistRaw = field("checklist", 7)
      val checklistItems = parseChecklistString(checklistRaw)
      val encodedNotes = NotesChecklistCodec.encode(checklistItems, notesRaw)

      val syncRaw = field("sync", 8)
      val syncEnabled = parseBooleanOrDefault(syncRaw, defaultSyncEnabled)

      tasks.add(
        StudyTaskEntity(
          title = title,
          courseName = courseName,
          categoryKey = categoryKey ?: defaultFallbackCategoryKey(categories),
          priority = priority ?: TaskPriority.MEDIUM,
          notes = encodedNotes,
          startTimeMillis = parsedTimes.startMillis,
          dueTimeMillis = parsedTimes.dueMillis,
          syncEnabled = syncEnabled,
        )
      )
    }

    return ScheduleBatchParseResult(
      tasks = tasks,
      errors = errors,
      detectedFormat = ScheduleImportFormat.CSV,
    )
  }

  private fun parseJson(
    cleaned: String,
    defaultSyncEnabled: Boolean,
    categories: List<TaskCategoryEntity>,
  ): ScheduleBatchParseResult {
    val parsedRoot =
      try {
        JSONTokener(cleaned).nextValue()
      } catch (e: Exception) {
        return ScheduleBatchParseResult(
          tasks = emptyList(),
          errors = listOf("JSON 格式解析失敗：${e.localizedMessage ?: "語法錯誤"}"),
          detectedFormat = ScheduleImportFormat.JSON,
        )
      }

    val jsonArray: JSONArray =
      when (parsedRoot) {
        is JSONArray -> parsedRoot
        is JSONObject -> {
          val wrapperKey =
            listOf("tasks", "schedules", "items", "data", "排程").firstOrNull { key ->
              parsedRoot.optJSONArray(key) != null
            }
          if (wrapperKey != null) {
            parsedRoot.getJSONArray(wrapperKey)
          } else {
            JSONArray().apply { put(parsedRoot) }
          }
        }
        else -> {
          return ScheduleBatchParseResult(
            tasks = emptyList(),
            errors = listOf("JSON 根節點必須為陣列 `[...]` 或物件 `{...}`"),
            detectedFormat = ScheduleImportFormat.JSON,
          )
        }
      }

    if (jsonArray.length() == 0) {
      return ScheduleBatchParseResult(
        tasks = emptyList(),
        errors = listOf("JSON 陣列中沒有任何排程項目"),
        detectedFormat = ScheduleImportFormat.JSON,
      )
    }

    val tasks = mutableListOf<StudyTaskEntity>()
    val errors = mutableListOf<String>()

    for (index in 0 until jsonArray.length()) {
      val itemLabel = "第 ${index + 1} 筆 JSON"
      val obj = jsonArray.optJSONObject(index)
      if (obj == null) {
        errors.add("$itemLabel 必須為 JSON 物件")
        continue
      }

      val title = obj.firstNonBlankString("title", "name", "task", "標題", "任務名稱", "任務標題", "名稱")
      if (title.isEmpty()) {
        errors.add("$itemLabel 缺少任務標題（title）")
        continue
      }

      val courseName = obj.firstNonBlankString("courseName", "course", "subject", "location", "課程", "所屬課程", "課程名稱")
      val categoryRaw = obj.firstNonBlankString("category", "type", "類型", "分類")
      val categoryKey = parseCategoryKey(categoryRaw, categories)
      if (categoryRaw.isNotEmpty() && categoryKey == null) {
        errors.add("$itemLabel 類型無法辨識：「$categoryRaw」")
        continue
      }

      val priorityRaw = obj.firstNonBlankString("priority", "優先順序", "優先")
      val priority = parsePriority(priorityRaw)
      if (priorityRaw.isNotEmpty() && priority == null) {
        errors.add("$itemLabel 優先順序無法辨識：「$priorityRaw」")
        continue
      }

      val startRaw = obj.firstNonBlankValueAsString("startTimeMillis", "startTime", "start", "startDate", "開始時間", "開始")
      val dueRaw = obj.firstNonBlankValueAsString("dueTimeMillis", "dueTime", "endTime", "due", "end", "deadline", "dueDate", "結束時間", "截止時間", "結束", "截止")
      val parsedTimes = resolveStartAndDueMillis(startRaw, dueRaw, itemLabel)
      if (parsedTimes.error != null) {
        errors.add(parsedTimes.error)
        continue
      }

      val notesRaw = obj.firstNonBlankString("notes", "note", "description", "備註", "說明")
      val checklistItems = parseChecklistFromJson(obj)
      val encodedNotes = NotesChecklistCodec.encode(checklistItems, notesRaw)

      val syncEnabled =
        if (obj.has("syncEnabled")) obj.optBoolean("syncEnabled", defaultSyncEnabled)
        else if (obj.has("sync")) obj.optBoolean("sync", defaultSyncEnabled)
        else defaultSyncEnabled

      tasks.add(
        StudyTaskEntity(
          title = title,
          courseName = courseName,
          categoryKey = categoryKey ?: defaultFallbackCategoryKey(categories),
          priority = priority ?: TaskPriority.MEDIUM,
          notes = encodedNotes,
          startTimeMillis = parsedTimes.startMillis,
          dueTimeMillis = parsedTimes.dueMillis,
          syncEnabled = syncEnabled,
        )
      )
    }

    return ScheduleBatchParseResult(
      tasks = tasks,
      errors = errors,
      detectedFormat = ScheduleImportFormat.JSON,
    )
  }

  private fun detectCsvHeaderMapping(fields: List<String>): Map<String, Int>? {
    val mapped = mutableMapOf<String, Int>()
    fields.forEachIndexed { idx, rawHeader ->
      val key =
        when (rawHeader.trim().lowercase()) {
          "title", "name", "task", "標題", "任務標題", "任務名稱", "名稱" -> "title"
          "course", "coursename", "course_name", "subject", "location", "課程", "所屬課程", "課程名稱" -> "course"
          "category", "type", "類型", "分類" -> "category"
          "priority", "優先順序", "優先" -> "priority"
          "start", "starttime", "start_time", "startdate", "開始", "開始時間" -> "start"
          "due", "duetime", "due_time", "end", "endtime", "end_time", "deadline", "結束", "結束時間", "截止時間", "截止" -> "due"
          "notes", "note", "description", "備註", "補充備註", "說明" -> "notes"
          "checklist", "subtasks", "todos", "待辦", "待辦事項", "勾選清單", "該做事項" -> "checklist"
          "sync", "syncenabled", "sync_enabled", "同步", "同步日曆" -> "sync"
          else -> null
        }
      if (key != null && key !in mapped) {
        mapped[key] = idx
      }
    }
    return if ("title" in mapped) mapped else null
  }

  private data class TimePairResult(
    val startMillis: Long = 0L,
    val dueMillis: Long = 0L,
    val error: String? = null,
  )

  private fun resolveStartAndDueMillis(
    startRaw: String,
    dueRaw: String,
    rowLabel: String,
  ): TimePairResult {
    val parsedStart =
      if (startRaw.isBlank()) null
      else parseDateTimeMillis(startRaw)
        ?: return TimePairResult(error = "$rowLabel 開始時間格式錯誤：「$startRaw」（範例：2026-12-20 14:00）")

    val parsedDue =
      if (dueRaw.isBlank()) null
      else parseDateTimeMillis(dueRaw)
        ?: return TimePairResult(error = "$rowLabel 結束/截止時間格式錯誤：「$dueRaw」（範例：2026-12-20 16:00）")

    val defaultNextHour = nextWholeHourMillis()
    val finalStart: Long
    val finalDue: Long
    when {
      parsedStart != null && parsedDue != null -> {
        if (parsedDue < parsedStart) {
          return TimePairResult(error = "$rowLabel 結束時間不可早於開始時間")
        }
        finalStart = parsedStart
        finalDue = parsedDue
      }
      parsedStart != null -> {
        finalStart = parsedStart
        finalDue = parsedStart + 60 * 60 * 1000L
      }
      parsedDue != null -> {
        finalDue = parsedDue
        finalStart = parsedDue - 60 * 60 * 1000L
      }
      else -> {
        finalStart = defaultNextHour
        finalDue = defaultNextHour + 60 * 60 * 1000L
      }
    }
    return TimePairResult(startMillis = finalStart, dueMillis = finalDue)
  }

  fun parseDateTimeMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    if (trimmed.all { it.isDigit() }) {
      val numeric = trimmed.toLongOrNull() ?: return null
      return when {
        trimmed.length >= 13 -> numeric
        trimmed.length == 10 -> numeric * 1000L
        else -> null
      }
    }

    val normalizedIso =
      trimmed
        .replace(Regex("Z$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("[+-]\\d{2}:\\d{2}$"), "")
        .replace(Regex("\\.\\d{1,3}$"), "")

    for (pattern in DATE_TIME_PATTERNS) {
      val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
      val parsed = runCatching { sdf.parse(normalizedIso) }.getOrNull()
      if (parsed != null) {
        if (pattern == "yyyy-MM-dd" || pattern == "yyyy/MM/dd") {
          val cal =
            Calendar.getInstance().apply {
              time = parsed
              set(Calendar.HOUR_OF_DAY, 9)
              set(Calendar.MINUTE, 0)
              set(Calendar.SECOND, 0)
              set(Calendar.MILLISECOND, 0)
            }
          return cal.timeInMillis
        }
        return parsed.time
      }
    }
    return null
  }

  private fun defaultFallbackCategoryKey(categories: List<TaskCategoryEntity>): String {
    return categories.firstOrNull { it.categoryKey == TaskCategory.KEY_HOMEWORK }?.categoryKey
      ?: categories.firstOrNull { it.categoryKey == TaskCategory.KEY_OTHER }?.categoryKey
      ?: categories.firstOrNull()?.categoryKey
      ?: TaskCategory.KEY_HOMEWORK
  }

  private fun parseCategoryKey(raw: String, categories: List<TaskCategoryEntity>): String? {
    val normalized = raw.trim().lowercase()
    if (normalized.isEmpty()) return defaultFallbackCategoryKey(categories)

    val directMatch =
      categories.firstOrNull {
        it.name.trim().lowercase() == normalized || it.categoryKey.trim().lowercase() == normalized
      }
    if (directMatch != null) return directMatch.categoryKey

    val builtinAliasKey =
      when (normalized) {
        "作業", "homework", "hw" -> TaskCategory.KEY_HOMEWORK
        "簡報", "報告", "presentation", "ppt", "slides" -> TaskCategory.KEY_PRESENTATION
        "專案", "專題", "project" -> TaskCategory.KEY_PROJECT
        "考試", "測驗", "期中", "期末", "exam", "quiz", "test" -> TaskCategory.KEY_EXAM
        "閱讀", "預習", "reading", "read", "其他", "other" -> TaskCategory.KEY_OTHER
        else -> null
      } ?: return null

    return categories.firstOrNull { it.categoryKey == builtinAliasKey }?.categoryKey
      ?: defaultFallbackCategoryKey(categories)
  }

  private fun parsePriority(raw: String): TaskPriority? {
    val normalized = raw.trim().lowercase()
    if (normalized.isEmpty()) return TaskPriority.MEDIUM
    return when (normalized) {
      "高", "high", "h", "1", "urgent" -> TaskPriority.HIGH
      "中", "medium", "med", "m", "2", "normal" -> TaskPriority.MEDIUM
      "低", "low", "l", "3" -> TaskPriority.LOW
      else -> null
    }
  }

  private fun parseChecklistString(raw: String): List<ChecklistItem> {
    if (raw.isBlank()) return emptyList()
    return raw
      .split(';', '|', '；')
      .map { it.trim() }
      .filter { it.isNotEmpty() }
      .mapIndexed { idx, text ->
        ChecklistItem(id = "import_$idx", text = text, isChecked = false)
      }
  }

  private fun parseChecklistFromJson(obj: JSONObject): List<ChecklistItem> {
    val keys = listOf("checklist", "subtasks", "todos", "待辦事項", "待辦", "勾選清單", "該做事項")
    for (key in keys) {
      if (!obj.has(key) || obj.isNull(key)) continue
      val value = obj.opt(key)
      when (value) {
        is JSONArray -> {
          val items = mutableListOf<ChecklistItem>()
          for (i in 0 until value.length()) {
            val elem = value.opt(i)
            when (elem) {
              is String -> {
                val clean = elem.trim()
                if (clean.isNotEmpty()) {
                  items.add(ChecklistItem(id = "import_${items.size}", text = clean, isChecked = false))
                }
              }
              is JSONObject -> {
                val text = elem.firstNonBlankString("text", "title", "name", "內容")
                if (text.isNotEmpty()) {
                  val checked = elem.optBoolean("isChecked", elem.optBoolean("done", elem.optBoolean("completed", false)))
                  items.add(ChecklistItem(id = "import_${items.size}", text = text, isChecked = checked))
                }
              }
            }
          }
          return items
        }
        is String -> return parseChecklistString(value)
      }
    }
    return emptyList()
  }

  private fun parseBooleanOrDefault(raw: String, defaultValue: Boolean): Boolean {
    return when (raw.trim().lowercase()) {
      "true", "1", "yes", "y", "是" -> true
      "false", "0", "no", "n", "否" -> false
      else -> defaultValue
    }
  }

  private fun JSONObject.firstNonBlankString(vararg keys: String): String {
    for (key in keys) {
      if (!has(key) || isNull(key)) continue
      val str = optString(key, "").trim()
      if (str.isNotEmpty()) return str
    }
    return ""
  }

  private fun JSONObject.firstNonBlankValueAsString(vararg keys: String): String {
    for (key in keys) {
      if (!has(key) || isNull(key)) continue
      val raw = opt(key) ?: continue
      val str = raw.toString().trim()
      if (str.isNotEmpty()) return str
    }
    return ""
  }

  private fun offsetDateString(daysFromToday: Int): String {
    val cal =
      Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, daysFromToday)
      }
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
  }

  private fun nextWholeHourMillis(): Long {
    val cal =
      Calendar.getInstance().apply {
        add(Calendar.HOUR_OF_DAY, 1)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }
    return cal.timeInMillis
  }
}
