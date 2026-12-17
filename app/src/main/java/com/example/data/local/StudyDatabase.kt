package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [StudyTaskEntity::class, CourseScheduleEntity::class, PomodoroSessionEntity::class],
  version = 4,
  exportSchema = false,
)
@TypeConverters(StudyTypeConverters::class)
abstract class StudyDatabase : RoomDatabase() {
  abstract fun studyTaskDao(): StudyTaskDao

  abstract fun courseScheduleDao(): CourseScheduleDao

  abstract fun pomodoroSessionDao(): PomodoroSessionDao

  companion object {
    @Volatile private var INSTANCE: StudyDatabase? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        // no-op or add columns if needed
      }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        runCatching {
          db.execSQL("ALTER TABLE course_schedules ADD COLUMN semester TEXT NOT NULL DEFAULT '114-2'")
        }
      }
    }

    private val MIGRATION_3_4 = object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        runCatching {
          db.execSQL("ALTER TABLE pomodoro_sessions ADD COLUMN actualElapsedSeconds INTEGER NOT NULL DEFAULT 0")
        }
        runCatching {
          db.execSQL("ALTER TABLE pomodoro_sessions ADD COLUMN deviationSeconds INTEGER NOT NULL DEFAULT 0")
        }
      }
    }

    fun getInstance(context: Context): StudyDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                StudyDatabase::class.java,
                "study_planner.db",
              )
              .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
