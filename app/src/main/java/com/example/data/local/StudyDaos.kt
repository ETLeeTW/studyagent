package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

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

  @Query("SELECT * FROM study_tasks WHERE id = :id LIMIT 1")
  suspend fun getTaskById(id: Long): StudyTaskEntity?

  @Query("SELECT * FROM study_tasks WHERE calendarEventId = :eventId LIMIT 1")
  suspend fun getTaskByCalendarEventId(eventId: Long): StudyTaskEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(task: StudyTaskEntity): Long

  @Update
  suspend fun update(task: StudyTaskEntity)

  @Query(
    "UPDATE study_tasks SET isDeleted = 1, updatedAtMillis = :updatedAtMillis WHERE id = :id"
  )
  suspend fun softDelete(id: Long, updatedAtMillis: Long)

  @Query("DELETE FROM study_tasks WHERE id = :id")
  suspend fun hardDelete(id: Long)

  @Query(
    "UPDATE study_tasks SET isCompleted = :completed, updatedAtMillis = :updatedAtMillis WHERE id = :id"
  )
  suspend fun markCompleted(id: Long, completed: Boolean, updatedAtMillis: Long)
}

@Dao
interface CourseScheduleDao {
  @Query(
    "SELECT * FROM course_schedules ORDER BY dayOfWeek ASC, startMinuteOfDay ASC, courseName ASC"
  )
  fun observeAllCourses(): Flow<List<CourseScheduleEntity>>

  @Query(
    "SELECT DISTINCT semester FROM course_schedules ORDER BY semester DESC"
  )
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

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(session: PomodoroSessionEntity): Long

  @Query(
    "UPDATE pomodoro_sessions SET taskId = :taskId, taskTitleSnapshot = :taskTitleSnapshot WHERE id = :sessionId"
  )
  suspend fun updateTaskBinding(sessionId: Long, taskId: Long?, taskTitleSnapshot: String?)
}
