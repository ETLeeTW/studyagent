package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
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
}
