package com.example.data.model

import androidx.compose.runtime.Immutable
import com.example.platform.platformCurrentTimeMillis

enum class TaskCategory(
  val label: String,
  val tagPrefix: String,
  val defaultColorHex: Long,
  val defaultSortOrder: Int,
) {
  HOMEWORK("作業", "[作業]", 0xFF1B4965, 0),
  PRESENTATION("簡報", "[簡報]", 0xFFE07A5F, 1),
  PROJECT("專案", "[專案]", 0xFF2A9D8F, 2),
  EXAM("考試", "[考試]", 0xFFB55464, 3),
  OTHER("其他", "[學程]", 0xFF5C6B73, 4);

  companion object {
    const val KEY_HOMEWORK = "HOMEWORK"
    const val KEY_PRESENTATION = "PRESENTATION"
    const val KEY_PROJECT = "PROJECT"
    const val KEY_EXAM = "EXAM"
    const val KEY_OTHER = "OTHER"

    fun fromTitleOrDefault(title: String): Pair<TaskCategory, String> {
      val trimmed = title.trim()
      for (category in entries) {
        if (trimmed.startsWith(category.tagPrefix)) {
          val clean = trimmed.removePrefix(category.tagPrefix).trim()
          return category to (clean.ifEmpty { trimmed })
        }
      }
      if (trimmed.startsWith("[其他]")) {
        val clean = trimmed.removePrefix("[其他]").trim()
        return OTHER to (clean.ifEmpty { trimmed })
      }
      return OTHER to trimmed
    }
  }
}

@Immutable
data class CategoryColorOption(
  val name: String,
  val colorHex: Long,
)

enum class TaskPriority(val label: String) {
  HIGH("高"),
  MEDIUM("中"),
  LOW("低"),
}

enum class TaskRecurrence(val label: String, val shortLabel: String) {
  NONE("不重複", ""),
  DAILY("每日", "每日"),
  WEEKLY("每週", "每週"),
  BIWEEKLY("雙週", "雙週"),
  MONTHLY("每月", "每月"),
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

enum class DistractionReason(val label: String) {
  PHONE("手機分心"),
  INTERRUPTION("臨時事件"),
  FATIGUE("精神疲勞"),
  OTHER("其他干擾"),
}

enum class AppThemeMode(val label: String) {
  SYSTEM("跟隨系統"),
  LIGHT("淺色"),
  DARK("深色"),
}

enum class AppThemePalette(
  val label: String,
  val description: String,
  val swatchHex: Long,
) {
  OCEAN("深海學院藍", "沉穩普魯士藍搭配赤陶暖橘", 0xFF1B4965),
  TERRACOTTA("暖陽赤陶", "溫暖陶土紅搭配鼠尾草綠", 0xFFC85A3F),
  FOREST("森系青瓷", "清新鼠尾草綠搭配深海藍", 0xFF1F7A6E),
  LAVENDER("紫藤學苑", "沉靜靛紫搭配暖珊瑚點綴", 0xFF5B569C),
}

enum class ScreenOrientationMode(val label: String) {
  AUTO("自動旋轉"),
  PORTRAIT("直向"),
  LANDSCAPE("橫向"),
}

@Immutable
data class DeviceCalendarInfo(
  val id: Long,
  val displayName: String,
  val accountName: String,
  val accountType: String,
  val color: Int,
  val isWritable: Boolean = true,
  val isDedicatedAppCalendar: Boolean = false,
)

@Immutable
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

@Immutable
data class SyncResult(
  val pushedCount: Int = 0,
  val pulledCount: Int = 0,
  val importedCount: Int = 0,
  val deletedCount: Int = 0,
  val conflictsResolved: Int = 0,
  val timestampMillis: Long = platformCurrentTimeMillis(),
  val message: String,
  val isError: Boolean = false,
)

@Immutable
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
  val dailyFocusGoalMinutes: Int = 90,
  val weeklyFocusGoalMinutes: Int = 450,
  val defaultReminderMinutesBefore: Int? = 30,
  val savedSemesters: Set<String> = setOf("114-2"),
  val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  val themePalette: AppThemePalette = AppThemePalette.OCEAN,
  val dynamicColorEnabled: Boolean = true,
  val screenOrientationMode: ScreenOrientationMode = ScreenOrientationMode.AUTO,
  val pomodoroAutoLongBreakCycle: Boolean = true,
  val pomodoroSessionsBeforeLongBreak: Int = 4,
  val pomodoroWhiteNoiseMode: String = "OFF",
  val pomodoroWhiteNoiseVolume: Float = 0.28f,
  val pomodoroDndReminderEnabled: Boolean = false,
  val semesterStartDateMillis: Long? = null,
  val autoBackupEnabled: Boolean = false,
  val autoBackupIntervalHours: Int = 24,
  val autoBackupFolderUri: String = "",
  val lastAutoBackupTimestampMillis: Long? = null,
  val lastAutoBackupSummary: String = "",
  val hasCompletedOnboarding: Boolean = false,
  val pomodoroKeepScreenOn: Boolean = true,
  val pomodoroStrictFocusEnabled: Boolean = false,
  val desktopAlwaysOnTop: Boolean = false,
  val desktopCloseToTray: Boolean = true,
)
