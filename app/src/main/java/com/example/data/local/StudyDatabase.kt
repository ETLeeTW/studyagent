package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
  entities = [StudyTaskEntity::class, CourseScheduleEntity::class, PomodoroSessionEntity::class],
  version = 1,
  exportSchema = false,
)
@TypeConverters(StudyTypeConverters::class)
abstract class StudyDatabase : RoomDatabase() {
  abstract fun studyTaskDao(): StudyTaskDao

  abstract fun courseScheduleDao(): CourseScheduleDao

  abstract fun pomodoroSessionDao(): PomodoroSessionDao

  companion object {
    @Volatile private var INSTANCE: StudyDatabase? = null

    fun getInstance(context: Context): StudyDatabase {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                StudyDatabase::class.java,
                "study_planner.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
