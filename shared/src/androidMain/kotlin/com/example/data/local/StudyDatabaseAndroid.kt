package com.example.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.TaskCategory

@Volatile private var androidDbInstance: StudyDatabase? = null

fun StudyDatabase.Companion.getInstance(context: Context): StudyDatabase {
  return androidDbInstance
    ?: synchronized(StudyDatabase::class.java) {
      androidDbInstance
        ?: Room.databaseBuilder(
            context.applicationContext,
            StudyDatabase::class.java,
            "study_planner.db",
          )
          .addMigrations(*StudyDatabase.DEFAULT_MIGRATIONS)
          .addCallback(StudyDatabase.DEFAULT_CALLBACK)
          .build()
          .also { androidDbInstance = it }
    }
}

fun StudyDatabase.Companion.seedDefaultCategories(db: SupportSQLiteDatabase) {
  val now = System.currentTimeMillis()
  for (cat in TaskCategory.entries) {
    val isFallback = if (cat == TaskCategory.OTHER) 1 else 0
    db.execSQL(
      """
      INSERT OR IGNORE INTO `task_categories`
      (`categoryKey`, `name`, `colorHex`, `sortOrder`, `isSystemFallback`, `createdAtMillis`)
      VALUES (?, ?, ?, ?, ?, ?)
      """.trimIndent(),
      arrayOf<Any>(
        cat.name,
        cat.label,
        cat.defaultColorHex,
        cat.defaultSortOrder,
        isFallback,
        now,
      ),
    )
  }
}
