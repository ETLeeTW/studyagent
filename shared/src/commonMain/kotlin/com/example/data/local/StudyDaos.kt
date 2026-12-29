package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.TaskCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskCategoryDao {
  @Query("SELECT * FROM task_categories ORDER BY sortOrder ASC, id ASC")
  fun observeAll(): Flow<List<TaskCategoryEntity>>

  @Query("SELECT * FROM task_categories ORDER BY sortOrder ASC, id ASC")
  suspend fun getAll(): List<TaskCategoryEntity>

  @Query("SELECT * FROM task_categories WHERE categoryKey = :key LIMIT 1")
  suspend fun getByKey(key: String): TaskCategoryEntity?

  @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM task_categories")
  suspend fun getMaxSortOrder(): Int

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIgnore(category: TaskCategoryEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAllIgnore(categories: List<TaskCategoryEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(categories: List<TaskCategoryEntity>)

  @Update
  suspend fun update(category: TaskCategoryEntity)

  @Query("DELETE FROM task_categories WHERE categoryKey = :key")
  suspend fun deleteByKey(key: String)

  @Query("DELETE FROM task_categories")
  suspend fun deleteAll()

  @Query("SELECT COUNT(*) FROM study_tasks WHERE isDeleted = 0 AND category = :categoryKey")
  suspend fun countActiveTasksForCategory(categoryKey: String): Int

  @Query("SELECT COUNT(*) FROM study_tasks WHERE category = :categoryKey")
  suspend fun countAllTasksForCategory(categoryKey: String): Int

  @Query(
    "UPDATE study_tasks SET category = :targetKey, updatedAtMillis = :updatedAtMillis WHERE category = :sourceKey"
  )
  suspend fun reassignTasksCategory(sourceKey: String, targetKey: String, updatedAtMillis: Long)

  @Transaction
  suspend fun ensureDefaultCategoriesSeeded() {
    if (getAll().isEmpty()) {
      insertAllIgnore(TaskCategoryEntity.defaults())
    }
  }

  @Transaction
  suspend fun deleteCategoryWithReassignment(categoryKey: String, nowMillis: Long): Boolean {
    if (categoryKey == TaskCategory.KEY_OTHER) {
      val activeCount = countActiveTasksForCategory(TaskCategory.KEY_OTHER)
      if (activeCount > 0) {
        return false
      }
      reassignTasksCategory(
        sourceKey = TaskCategory.KEY_OTHER,
        targetKey = TaskCategory.KEY_OTHER,
        updatedAtMillis = nowMillis,
      )
      deleteByKey(TaskCategory.KEY_OTHER)
      return true
    }

    val totalCount = countAllTasksForCategory(categoryKey)
    if (totalCount > 0) {
      if (getByKey(TaskCategory.KEY_OTHER) == null) {
        insertIgnore(TaskCategoryEntity.fallbackOther())
      }
      reassignTasksCategory(
        sourceKey = categoryKey,
        targetKey = TaskCategory.KEY_OTHER,
        updatedAtMillis = nowMillis,
      )
    }
    deleteByKey(categoryKey)
    return true
  }

  @Transaction
  suspend fun replaceAll(categories: List<TaskCategoryEntity>) {
    deleteAll()
    if (categories.isNotEmpty()) {
      upsertAll(categories)
    }
  }
}

@Dao
interface StudyTaskDao {
  @Query(
    "SELECT * FROM study_tasks WHERE isDeleted = 0 ORDER BY isCompleted ASC, dueTimeMillis ASC"
  )
  fun observeActiveTasks(): Flow<List<StudyTaskEntity>>

  @Query(
    "SELECT * FROM study_tasks WHERE isDeleted = 0 AND isCompleted = 0 ORDER BY dueTimeMillis ASC"
  )
  fun observeUnfinishedTasks(): Flow<List<StudyTaskEntity>>

  @Query("SELECT * FROM study_tasks")
  suspend fun getAllTasksIncludingDeleted(): List<StudyTaskEntity>

  @Query("SELECT * FROM study_tasks WHERE isDeleted = 0 ORDER BY dueTimeMillis ASC")
  suspend fun getActiveTasksOnce(): List<StudyTaskEntity>

  @Query("SELECT * FROM study_tasks WHERE id = :id LIMIT 1")
  suspend fun getTaskById(id: Long): StudyTaskEntity?

  @Query("SELECT * FROM study_tasks WHERE calendarEventId = :eventId LIMIT 1")
  suspend fun getTaskByCalendarEventId(eventId: Long): StudyTaskEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(task: StudyTaskEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(tasks: List<StudyTaskEntity>)

  @Update
  suspend fun update(task: StudyTaskEntity)

  @Query(
    "UPDATE study_tasks SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id"
  )
  suspend fun softDelete(id: Long, updatedAtMillis: Long)

  @Query("DELETE FROM study_tasks WHERE id = :id")
  suspend fun hardDelete(id: Long)

  @Query("DELETE FROM study_tasks")
  suspend fun deleteAll()

  @Query(
    "UPDATE study_tasks SET isCompleted = :completed, updatedAtMillis = :updatedAtMillis WHERE id = :id"
  )
  suspend fun markCompleted(id: Long, completed: Boolean, updatedAtMillis: Long)

  @Transaction
  suspend fun replaceAll(tasks: List<StudyTaskEntity>) {
    deleteAll()
    if (tasks.isNotEmpty()) {
      insertAll(tasks)
    }
  }
}

@Dao
interface CourseScheduleDao {
  @Query(
    "SELECT * FROM course_schedules ORDER BY dayOfWeek ASC, startMinuteOfDay ASC, courseName ASC"
  )
  fun observeAllCourses(): Flow<List<CourseScheduleEntity>>

  @Query("SELECT DISTINCT semester FROM course_schedules ORDER BY semester DESC")
  fun observeAllSemesters(): Flow<List<String>>

  @Query(
    "SELECT * FROM course_schedules WHERE semester = :semester ORDER BY dayOfWeek ASC, startMinuteOfDay ASC, courseName ASC"
  )
  fun observeCoursesBySemester(semester: String): Flow<List<CourseScheduleEntity>>

  @Query(
    "SELECT * FROM course_schedules ORDER BY dayOfWeek ASC, startMinuteOfDay ASC, courseName ASC"
  )
  suspend fun getAllCourses(): List<CourseScheduleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(course: CourseScheduleEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(courses: List<CourseScheduleEntity>)

  @Query("DELETE FROM course_schedules")
  suspend fun deleteAll()

  @Query("DELETE FROM course_schedules WHERE semester = :semester")
  suspend fun deleteBySemester(semester: String): Int

  @Query("DELETE FROM course_schedules WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Transaction
  suspend fun replaceAll(courses: List<CourseScheduleEntity>) {
    deleteAll()
    if (courses.isNotEmpty()) {
      insertAll(courses)
    }
  }
}

@Dao
interface PomodoroSessionDao {
  @Query(
    "SELECT * FROM pomodoro_sessions WHERE dateKey = :dateKey AND mode = 'FOCUS' ORDER BY completedAtMillis DESC"
  )
  fun observeTodayFocusSessions(dateKey: String): Flow<List<PomodoroSessionEntity>>

  @Query(
    "SELECT * FROM pomodoro_sessions WHERE dateKey = :dateKey ORDER BY completedAtMillis DESC"
  )
  fun observeTodayAllSessions(dateKey: String): Flow<List<PomodoroSessionEntity>>

  @Query(
    "SELECT * FROM pomodoro_sessions WHERE mode = 'FOCUS' ORDER BY completedAtMillis DESC"
  )
  fun observeAllFocusSessions(): Flow<List<PomodoroSessionEntity>>

  @Query("SELECT * FROM pomodoro_sessions ORDER BY completedAtMillis DESC")
  fun observeAllSessions(): Flow<List<PomodoroSessionEntity>>

  @Query("SELECT * FROM pomodoro_sessions ORDER BY completedAtMillis DESC LIMIT 30")
  fun observeRecentSessions(): Flow<List<PomodoroSessionEntity>>

  @Query("SELECT * FROM pomodoro_sessions ORDER BY completedAtMillis DESC")
  suspend fun getAllSessions(): List<PomodoroSessionEntity>

  @Query(
    "SELECT * FROM pomodoro_sessions WHERE dateKey = :dateKey AND mode = 'FOCUS' ORDER BY completedAtMillis DESC"
  )
  suspend fun getTodayFocusSessions(dateKey: String): List<PomodoroSessionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(session: PomodoroSessionEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(sessions: List<PomodoroSessionEntity>)

  @Query("SELECT * FROM pomodoro_sessions WHERE id = :id LIMIT 1")
  suspend fun getById(id: Long): PomodoroSessionEntity?

  @Query("DELETE FROM pomodoro_sessions WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM pomodoro_sessions")
  suspend fun deleteAll()

  @Query(
    "UPDATE pomodoro_sessions SET taskId = :taskId, taskTitleSnapshot = :taskTitleSnapshot WHERE id = :sessionId"
  )
  suspend fun updateTaskBinding(sessionId: Long, taskId: Long?, taskTitleSnapshot: String?)

  @Transaction
  suspend fun replaceAll(sessions: List<PomodoroSessionEntity>) {
    deleteAll()
    if (sessions.isNotEmpty()) {
      insertAll(sessions)
    }
  }
}

@Dao
interface DistractionLogDao {
  @Query("SELECT * FROM distraction_logs ORDER BY timestampMillis DESC")
  fun observeAll(): Flow<List<DistractionLogEntity>>

  @Query("SELECT * FROM distraction_logs ORDER BY timestampMillis DESC")
  suspend fun getAll(): List<DistractionLogEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(log: DistractionLogEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(logs: List<DistractionLogEntity>)

  @Query("DELETE FROM distraction_logs WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM distraction_logs")
  suspend fun deleteAll()

  @Transaction
  suspend fun replaceAll(logs: List<DistractionLogEntity>) {
    deleteAll()
    if (logs.isNotEmpty()) {
      insertAll(logs)
    }
  }
}

@Dao
interface TaskTemplateDao {
  @Query("SELECT * FROM task_templates ORDER BY isBuiltIn DESC, createdAtMillis DESC, id ASC")
  fun observeAll(): Flow<List<TaskTemplateEntity>>

  @Query("SELECT * FROM task_templates ORDER BY isBuiltIn DESC, createdAtMillis DESC, id ASC")
  suspend fun getAll(): List<TaskTemplateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(template: TaskTemplateEntity): Long

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertAllIgnore(templates: List<TaskTemplateEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(templates: List<TaskTemplateEntity>)

  @Query("DELETE FROM task_templates WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM task_templates")
  suspend fun deleteAll()

  @Transaction
  suspend fun ensureBuiltInTemplatesSeeded() {
    insertAllIgnore(TaskTemplateEntity.builtInDefaults())
  }

  @Transaction
  suspend fun replaceAll(templates: List<TaskTemplateEntity>) {
    deleteAll()
    if (templates.isNotEmpty()) {
      insertAll(templates)
    }
    insertAllIgnore(TaskTemplateEntity.builtInDefaults())
  }
}
