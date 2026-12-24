package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.data.model.DistractionReason
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence

@Immutable
@Entity(
  tableName = "task_categories",
  indices = [Index(value = ["categoryKey"], unique = true)],
)
data class TaskCategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val categoryKey: String,
  val name: String,
  val colorHex: Long,
  val sortOrder: Int = 0,
  val isSystemFallback: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  fun tagPrefix(): String =
    if (categoryKey == TaskCategory.KEY_OTHER && name == TaskCategory.OTHER.label) {
      TaskCategory.OTHER.tagPrefix
    } else {
      "[${name.trim().ifEmpty { TaskCategory.OTHER.label }}]"
    }

  companion object {
    fun defaults(): List<TaskCategoryEntity> =
      TaskCategory.entries.map { cat ->
        TaskCategoryEntity(
          categoryKey = cat.name,
          name = cat.label,
          colorHex = cat.defaultColorHex,
          sortOrder = cat.defaultSortOrder,
          isSystemFallback = cat == TaskCategory.OTHER,
        )
      }

    fun fallbackOther(): TaskCategoryEntity =
      TaskCategoryEntity(
        categoryKey = TaskCategory.KEY_OTHER,
        name = TaskCategory.OTHER.label,
        colorHex = TaskCategory.OTHER.defaultColorHex,
        sortOrder = 999,
        isSystemFallback = true,
      )

    fun resolveName(categoryKey: String, categoriesByKey: Map<String, TaskCategoryEntity>): String {
      return categoriesByKey[categoryKey]?.name
        ?: runCatching { TaskCategory.valueOf(categoryKey).label }.getOrDefault(TaskCategory.OTHER.label)
    }

    fun resolveTagPrefix(
      categoryKey: String,
      categoriesByKey: Map<String, TaskCategoryEntity>,
    ): String {
      val found = categoriesByKey[categoryKey]
      if (found != null) return found.tagPrefix()
      return runCatching { TaskCategory.valueOf(categoryKey).tagPrefix }
        .getOrDefault(TaskCategory.OTHER.tagPrefix)
    }
  }
}

@Immutable
@Entity(
  tableName = "study_tasks",
  indices = [
    Index(value = ["isDeleted", "dueTimeMillis"]),
    Index(value = ["calendarEventId"]),
  ],
)
data class StudyTaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val courseName: String = "",
  @ColumnInfo(name = "category") val categoryKey: String = TaskCategory.KEY_HOMEWORK,
  val priority: TaskPriority = TaskPriority.MEDIUM,
  val notes: String = "",
  val startTimeMillis: Long,
  val dueTimeMillis: Long,
  val isCompleted: Boolean = false,
  val calendarEventId: Long? = null,
  val syncEnabled: Boolean = true,
  val isDeleted: Boolean = false,
  val updatedAtMillis: Long = System.currentTimeMillis(),
  val lastSyncedAtMillis: Long? = null,
  val lastSyncedHash: String? = null,
  val reminderMinutesBefore: Int? = null,
  val recurrenceRule: TaskRecurrence = TaskRecurrence.NONE,
  val estimatedPomodoros: Int = 0,
) {
  fun calendarTitle(categoriesByKey: Map<String, TaskCategoryEntity> = emptyMap()): String {
    val prefix = TaskCategoryEntity.resolveTagPrefix(categoryKey, categoriesByKey)
    return "$prefix $title".trim()
  }

  fun calendarContentHash(categoriesByKey: Map<String, TaskCategoryEntity> = emptyMap()): String {
    return listOf(
        calendarTitle(categoriesByKey).trim(),
        notes.trim(),
        courseName.trim(),
        startTimeMillis.toString(),
        dueTimeMillis.toString(),
      )
      .joinToString("|")
      .hashCode()
      .toString()
  }
}

@Immutable
@Entity(
  tableName = "course_schedules",
  indices = [Index(value = ["semester", "dayOfWeek"])],
)
data class CourseScheduleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val courseName: String,
  val semester: String = "114-2", // e.g. "114-2", "115-1"
  val dayOfWeek: Int, // 1 = Monday .. 7 = Sunday
  val startMinuteOfDay: Int,
  val endMinuteOfDay: Int,
  val classroom: String = "",
  val instructor: String = "",
  val colorIndex: Int = 0,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val credits: Float = 0f,
  val absenceCount: Int = 0,
  val maxAbsenceLimit: Int = 0,
  val targetScore: String = "",
)

@Immutable
@Entity(
  tableName = "pomodoro_sessions",
  indices = [Index(value = ["dateKey", "completedAtMillis"])],
)
data class PomodoroSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val taskId: Long? = null,
  val taskTitleSnapshot: String? = null,
  val mode: PomodoroMode,
  val durationMinutes: Int,
  val actualElapsedSeconds: Int = 0,
  val deviationSeconds: Int = 0, // positive = overdue / overtime, negative = finished early
  val completedAtMillis: Long = System.currentTimeMillis(),
  val dateKey: String,
) {
  fun effectiveActualSeconds(): Int =
    if (actualElapsedSeconds > 0) actualElapsedSeconds else (durationMinutes * 60).coerceAtLeast(0)

  fun inferredPlannedSeconds(): Int = (effectiveActualSeconds() - deviationSeconds).coerceAtLeast(0)
}

@Immutable
@Entity(
  tableName = "distraction_logs",
  indices = [Index(value = ["dateKey", "timestampMillis"])],
)
data class DistractionLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMillis: Long = System.currentTimeMillis(),
  val dateKey: String,
  val hourOfDay: Int,
  val reason: DistractionReason = DistractionReason.PHONE,
  val note: String = "",
  val taskId: Long? = null,
  val taskTitleSnapshot: String? = null,
  val courseName: String = "",
)

@Immutable
@Entity(
  tableName = "task_templates",
  indices = [Index(value = ["templateKey"], unique = true)],
)
data class TaskTemplateEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val templateKey: String? = null,
  val name: String,
  val description: String = "",
  val defaultTitle: String,
  val courseName: String = "",
  val categoryKey: String = TaskCategory.KEY_HOMEWORK,
  val priority: TaskPriority = TaskPriority.MEDIUM,
  val recurrenceRule: TaskRecurrence = TaskRecurrence.NONE,
  val estimatedPomodoros: Int = 2,
  val defaultDurationMinutes: Int = 90,
  val notes: String = "",
  val isBuiltIn: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
) {
  companion object {
    fun builtInDefaults(nowMillis: Long = System.currentTimeMillis()): List<TaskTemplateEntity> =
      listOf(
        TaskTemplateEntity(
          templateKey = "BUILTIN_WEEKLY_HOMEWORK",
          name = "每週固定作業（週三預報）",
          description = "適合每週固定繳交的實驗預報或週作業，勾選完成後自動產生下週項目",
          defaultTitle = "實驗預報繳交",
          courseName = "",
          categoryKey = TaskCategory.KEY_HOMEWORK,
          priority = TaskPriority.HIGH,
          recurrenceRule = TaskRecurrence.WEEKLY,
          estimatedPomodoros = 2,
          defaultDurationMinutes = 90,
          notes = "[ ] 完成原理與步驟預習\n[ ] 檢查數據表格與單位欄位\n[ ] 上傳作業系統並確認回條",
          isBuiltIn = true,
          createdAtMillis = nowMillis,
        ),
        TaskTemplateEntity(
          templateKey = "BUILTIN_BIWEEKLY_LAB",
          name = "隔週實驗結報與數據分析",
          description = "雙週一次的實驗數據繪圖、誤差討論與結報撰寫範本",
          defaultTitle = "實驗結報與數據整理",
          courseName = "",
          categoryKey = TaskCategory.KEY_PROJECT,
          priority = TaskPriority.MEDIUM,
          recurrenceRule = TaskRecurrence.BIWEEKLY,
          estimatedPomodoros = 3,
          defaultDurationMinutes = 120,
          notes = "[ ] 彙整組別實驗原始數據\n[ ] 繪製趨勢圖並計算誤差率\n[ ] 完成結果討論與參考資料",
          isBuiltIn = true,
          createdAtMillis = nowMillis,
        ),
        TaskTemplateEntity(
          templateKey = "BUILTIN_EXAM_SPRINT",
          name = "期末考重點複習檢核",
          description = "考前重點整理與考古題計時演練範本（不含自動排課）",
          defaultTitle = "期末考重點整理與考古題演練",
          courseName = "",
          categoryKey = TaskCategory.KEY_EXAM,
          priority = TaskPriority.HIGH,
          recurrenceRule = TaskRecurrence.NONE,
          estimatedPomodoros = 4,
          defaultDurationMinutes = 120,
          notes = "[ ] 整理核心公式與關鍵章節定義\n[ ] 計時完成近三年考古題\n[ ] 訂正錯題並補強薄弱單元",
          isBuiltIn = true,
          createdAtMillis = nowMillis,
        ),
      )
  }
}

class StudyTypeConverters {
  @TypeConverter
  fun fromPriority(value: TaskPriority): String = value.name

  @TypeConverter
  fun toPriority(value: String): TaskPriority =
    runCatching { TaskPriority.valueOf(value) }.getOrDefault(TaskPriority.MEDIUM)

  @TypeConverter
  fun fromPomodoroMode(value: PomodoroMode): String = value.name

  @TypeConverter
  fun toPomodoroMode(value: String): PomodoroMode =
    runCatching { PomodoroMode.valueOf(value) }.getOrDefault(PomodoroMode.FOCUS)

  @TypeConverter
  fun fromRecurrence(value: TaskRecurrence): String = value.name

  @TypeConverter
  fun toRecurrence(value: String): TaskRecurrence =
    runCatching { TaskRecurrence.valueOf(value) }.getOrDefault(TaskRecurrence.NONE)

  @TypeConverter
  fun fromDistractionReason(value: DistractionReason): String = value.name

  @TypeConverter
  fun toDistractionReason(value: String): DistractionReason =
    runCatching { DistractionReason.valueOf(value) }.getOrDefault(DistractionReason.PHONE)
}
