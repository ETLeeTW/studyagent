package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.TaskCategory

@Database(
  entities = [
    StudyTaskEntity::class,
    CourseScheduleEntity::class,
    PomodoroSessionEntity::class,
    TaskCategoryEntity::class,
    DistractionLogEntity::class,
    TaskTemplateEntity::class,
  ],
  version = 9,
  exportSchema = true,
)
@TypeConverters(StudyTypeConverters::class)
abstract class StudyDatabase : RoomDatabase() {
  abstract fun studyTaskDao(): StudyTaskDao

  abstract fun courseScheduleDao(): CourseScheduleDao

  abstract fun pomodoroSessionDao(): PomodoroSessionDao

  abstract fun taskCategoryDao(): TaskCategoryDao

  abstract fun distractionLogDao(): DistractionLogDao

  abstract fun taskTemplateDao(): TaskTemplateDao

  companion object {
    @Volatile private var INSTANCE: StudyDatabase? = null

    private fun hasColumn(db: SupportSQLiteDatabase, tableName: String, columnName: String): Boolean {
      db.query("PRAGMA table_info($tableName)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        if (nameIndex < 0) return false
        while (cursor.moveToNext()) {
          if (cursor.getString(nameIndex) == columnName) {
            return true
          }
        }
      }
      return false
    }

    fun seedDefaultCategories(db: SupportSQLiteDatabase) {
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

    fun seedDefaultTemplates(db: SupportSQLiteDatabase) {
      val now = System.currentTimeMillis()
      for (tpl in TaskTemplateEntity.builtInDefaults(now)) {
        db.execSQL(
          """
          INSERT OR IGNORE INTO `task_templates`
          (`templateKey`, `name`, `description`, `defaultTitle`, `courseName`, `categoryKey`, `priority`, `recurrenceRule`, `estimatedPomodoros`, `defaultDurationMinutes`, `notes`, `isBuiltIn`, `createdAtMillis`)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """.trimIndent(),
          arrayOf<Any>(
            tpl.templateKey ?: "",
            tpl.name,
            tpl.description,
            tpl.defaultTitle,
            tpl.courseName,
            tpl.categoryKey,
            tpl.priority.name,
            tpl.recurrenceRule.name,
            tpl.estimatedPomodoros,
            tpl.defaultDurationMinutes,
            tpl.notes,
            if (tpl.isBuiltIn) 1 else 0,
            tpl.createdAtMillis,
          ),
        )
      }
    }

    val DEFAULT_CALLBACK: Callback =
      object : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
          super.onCreate(db)
          seedDefaultCategories(db)
          seedDefaultTemplates(db)
        }
      }

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `course_schedules` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `courseName` TEXT NOT NULL,
              `semester` TEXT NOT NULL DEFAULT '114-2',
              `dayOfWeek` INTEGER NOT NULL,
              `startMinuteOfDay` INTEGER NOT NULL,
              `endMinuteOfDay` INTEGER NOT NULL,
              `classroom` TEXT NOT NULL,
              `instructor` TEXT NOT NULL,
              `colorIndex` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `pomodoro_sessions` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `taskId` INTEGER,
              `taskTitleSnapshot` TEXT,
              `mode` TEXT NOT NULL,
              `durationMinutes` INTEGER NOT NULL,
              `actualElapsedSeconds` INTEGER NOT NULL DEFAULT 0,
              `deviationSeconds` INTEGER NOT NULL DEFAULT 0,
              `completedAtMillis` INTEGER NOT NULL,
              `dateKey` TEXT NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_2_3: Migration =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          if (!hasColumn(db, "course_schedules", "semester")) {
            db.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `semester` TEXT NOT NULL DEFAULT '114-2'"
            )
          }
        }
      }

    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          if (!hasColumn(db, "pomodoro_sessions", "actualElapsedSeconds")) {
            db.execSQL(
              "ALTER TABLE `pomodoro_sessions` ADD COLUMN `actualElapsedSeconds` INTEGER NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(db, "pomodoro_sessions", "deviationSeconds")) {
            db.execSQL(
              "ALTER TABLE `pomodoro_sessions` ADD COLUMN `deviationSeconds` INTEGER NOT NULL DEFAULT 0"
            )
          }
        }
      }

    val MIGRATION_4_5: Migration =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_categories` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `categoryKey` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `colorHex` INTEGER NOT NULL,
              `sortOrder` INTEGER NOT NULL,
              `isSystemFallback` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_categories_categoryKey` ON `task_categories` (`categoryKey`)"
          )
          seedDefaultCategories(db)
          if (!hasColumn(db, "study_tasks", "reminderMinutesBefore")) {
            db.execSQL(
              "ALTER TABLE `study_tasks` ADD COLUMN `reminderMinutesBefore` INTEGER"
            )
          }
        }
      }

    val MIGRATION_5_6: Migration =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_study_tasks_isDeleted_dueTimeMillis` ON `study_tasks` (`isDeleted`, `dueTimeMillis`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_study_tasks_calendarEventId` ON `study_tasks` (`calendarEventId`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_course_schedules_semester_dayOfWeek` ON `course_schedules` (`semester`, `dayOfWeek`)"
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pomodoro_sessions_dateKey_completedAtMillis` ON `pomodoro_sessions` (`dateKey`, `completedAtMillis`)"
          )
        }
      }

    val MIGRATION_6_7: Migration =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          if (!hasColumn(db, "study_tasks", "recurrenceRule")) {
            db.execSQL(
              "ALTER TABLE `study_tasks` ADD COLUMN `recurrenceRule` TEXT NOT NULL DEFAULT 'NONE'"
            )
          }
          if (!hasColumn(db, "study_tasks", "estimatedPomodoros")) {
            db.execSQL(
              "ALTER TABLE `study_tasks` ADD COLUMN `estimatedPomodoros` INTEGER NOT NULL DEFAULT 0"
            )
          }
        }
      }

    val MIGRATION_7_8: Migration =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          if (!hasColumn(db, "course_schedules", "credits")) {
            db.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `credits` REAL NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(db, "course_schedules", "absenceCount")) {
            db.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `absenceCount` INTEGER NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(db, "course_schedules", "maxAbsenceLimit")) {
            db.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `maxAbsenceLimit` INTEGER NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(db, "course_schedules", "targetScore")) {
            db.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `targetScore` TEXT NOT NULL DEFAULT ''"
            )
          }
        }
      }

    val MIGRATION_8_9: Migration =
      object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `distraction_logs` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `timestampMillis` INTEGER NOT NULL,
              `dateKey` TEXT NOT NULL,
              `hourOfDay` INTEGER NOT NULL,
              `reason` TEXT NOT NULL,
              `note` TEXT NOT NULL,
              `taskId` INTEGER,
              `taskTitleSnapshot` TEXT,
              `courseName` TEXT NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_distraction_logs_dateKey_timestampMillis` ON `distraction_logs` (`dateKey`, `timestampMillis`)"
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `task_templates` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `templateKey` TEXT,
              `name` TEXT NOT NULL,
              `description` TEXT NOT NULL,
              `defaultTitle` TEXT NOT NULL,
              `courseName` TEXT NOT NULL,
              `categoryKey` TEXT NOT NULL,
              `priority` TEXT NOT NULL,
              `recurrenceRule` TEXT NOT NULL,
              `estimatedPomodoros` INTEGER NOT NULL,
              `defaultDurationMinutes` INTEGER NOT NULL,
              `notes` TEXT NOT NULL,
              `isBuiltIn` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_templates_templateKey` ON `task_templates` (`templateKey`)"
          )
          seedDefaultTemplates(db)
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
              .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
              )
              .addCallback(DEFAULT_CALLBACK)
              .build()
              .also { INSTANCE = it }
        }
    }
  }
}
