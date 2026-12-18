package com.example.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority

@Immutable
@Entity(tableName = "study_tasks")
data class StudyTaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val courseName: String = "",
  val category: TaskCategory = TaskCategory.HOMEWORK,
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
) {
  fun calendarTitle(): String = "${category.tagPrefix} $title".trim()

  fun calendarContentHash(): String {
    return listOf(
        calendarTitle().trim(),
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
@Entity(tableName = "course_schedules")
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
)

@Immutable
@Entity(tableName = "pomodoro_sessions")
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
  fun fromCategory(value: TaskCategory): String = value.name

  @TypeConverter
  fun toCategory(value: String): TaskCategory =
    runCatching { TaskCategory.valueOf(value) }.getOrDefault(TaskCategory.OTHER)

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
}
