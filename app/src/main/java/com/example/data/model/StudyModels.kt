package com.example.data.model

enum class TaskCategory(val label: String, val tagPrefix: String) {
  HOMEWORK("作業", "[作業]"),
  PRESENTATION("簡報", "[簡報]"),
  PROJECT("專案", "[專案]"),
  EXAM("考試", "[考試]"),
  OTHER("其他", "[學程]");

  companion object {
    fun fromTitleOrDefault(title: String): Pair<TaskCategory, String> {
      val trimmed = title.trim()
      for (category in entries) {
        if (trimmed.startsWith(category.tagPrefix)) {
          val clean = trimmed.removePrefix(category.tagPrefix).trim()
          return category to (clean.ifEmpty { trimmed })
        }
      }
      return OTHER to trimmed
    }
  }
}

enum class TaskPriority(val label: String) {
  HIGH("高"),
  MEDIUM("中"),
  LOW("低"),
}

enum class ConflictStrategy(val label: String, val description: String) {
  LATEST_WINS(
    label = "最新修改優先",
    description = "同時變更時比較最後修改與同步時間，保留較新的變更內容",
  ),
  APP_WINS(
    label = "本 App 優先",
    description = "衝突時以本應用程式中的學習任務與排程為主，覆蓋系統日曆",
  ),
  CALENDAR_WINS(
    label = "系統日曆優先",
    description = "衝突時以本機系統日曆中的事件為主，更新本應用程式任務",
  ),
}

enum class PomodoroMode(val label: String) {
  FOCUS("專注"),
  SHORT_BREAK("短休息"),
  LONG_BREAK("長休息"),
}

data class DeviceCalendarInfo(
  val id: Long,
  val displayName: String,
  val accountName: String,
  val accountType: String,
  val color: Int,
  val isWritable: Boolean = true,
  val isDedicatedAppCalendar: Boolean = false,
)

data class LocalCalendarEvent(
  val id: Long,
  val calendarId: Long,
  val title: String,
  val description: String,
  val location: String,
  val startTimeMillis: Long,
  val endTimeMillis: Long,
  val dirty: Boolean,
  val allDay: Boolean = false,
  val calendarDisplayName: String = "",
  val calendarColor: Int = 0,
) {
  fun contentHash(): String {
    return listOf(
        title.trim(),
        description.trim(),
        location.trim(),
        startTimeMillis.toString(),
        endTimeMillis.toString(),
      )
      .joinToString("|")
      .hashCode()
      .toString()
  }
}

data class SyncResult(
  val pushedCount: Int = 0,
  val pulledCount: Int = 0,
  val importedCount: Int = 0,
  val deletedCount: Int = 0,
  val conflictsResolved: Int = 0,
  val timestampMillis: Long = System.currentTimeMillis(),
  val message: String,
  val isError: Boolean = false,
)

data class SyncPreferencesState(
  val selectedCalendarId: Long? = null,
  val selectedCalendarName: String = "",
  val dedicatedCalendarId: Long? = null,
  val useDedicatedCalendarForNewTasks: Boolean = true,
  val hiddenCalendarIds: Set<String> = emptySet(),
  val conflictStrategy: ConflictStrategy = ConflictStrategy.LATEST_WINS,
  val autoSyncEnabled: Boolean = false,
  val autoSyncIntervalHours: Int = 6,
  val lastSyncTimestampMillis: Long? = null,
  val lastSyncSummary: String = "",
  val pomodoroFocusMinutes: Int = 25,
  val pomodoroShortBreakMinutes: Int = 5,
  val pomodoroLongBreakMinutes: Int = 15,
)
