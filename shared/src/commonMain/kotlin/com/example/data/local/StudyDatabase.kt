package com.example.data.local

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.example.data.model.TaskCategory
import com.example.platform.platformCurrentTimeMillis

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object StudyDatabaseConstructor : RoomDatabaseConstructor<StudyDatabase> {
  override fun initialize(): StudyDatabase
}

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
@ConstructedBy(StudyDatabaseConstructor::class)
@TypeConverters(StudyTypeConverters::class)
abstract class StudyDatabase : RoomDatabase() {
  abstract fun studyTaskDao(): StudyTaskDao

  abstract fun courseScheduleDao(): CourseScheduleDao

  abstract fun pomodoroSessionDao(): PomodoroSessionDao

  abstract fun taskCategoryDao(): TaskCategoryDao

  abstract fun distractionLogDao(): DistractionLogDao

  abstract fun taskTemplateDao(): TaskTemplateDao

  companion object {
    private fun hasColumn(
      connection: SQLiteConnection,
      tableName: String,
      columnName: String,
    ): Boolean {
      val stmt = connection.prepare("PRAGMA table_info($tableName)")
      try {
        var nameIndex = -1
        for (i in 0 until stmt.getColumnCount()) {
          if (stmt.getColumnName(i) == "name") {
            nameIndex = i
            break
          }
        }
        if (nameIndex < 0) return false
        while (stmt.step()) {
          if (stmt.getText(nameIndex) == columnName) {
            return true
          }
        }
        return false
      } finally {
        stmt.close()
      }
    }

    fun seedDefaultCategories(connection: SQLiteConnection) {
      val now = platformCurrentTimeMillis()
      for (cat in TaskCategory.entries) {
        val isFallback = if (cat == TaskCategory.OTHER) 1L else 0L
        val stmt =
          connection.prepare(
            """
            INSERT OR IGNORE INTO `task_categories`
            (`categoryKey`, `name`, `colorHex`, `sortOrder`, `isSystemFallback`, `createdAtMillis`)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent()
          )
        try {
          stmt.bindText(1, cat.name)
          stmt.bindText(2, cat.label)
          stmt.bindLong(3, cat.defaultColorHex)
          stmt.bindInt(4, cat.defaultSortOrder)
          stmt.bindLong(5, isFallback)
          stmt.bindLong(6, now)
          stmt.step()
        } finally {
          stmt.close()
        }
      }
    }

    fun seedDefaultTemplates(connection: SQLiteConnection) {
      val now = platformCurrentTimeMillis()
      for (tpl in TaskTemplateEntity.builtInDefaults(now)) {
        val stmt =
          connection.prepare(
            """
            INSERT OR IGNORE INTO `task_templates`
            (`templateKey`, `name`, `description`, `defaultTitle`, `courseName`, `categoryKey`, `priority`, `recurrenceRule`, `estimatedPomodoros`, `defaultDurationMinutes`, `notes`, `isBuiltIn`, `createdAtMillis`)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
          )
        try {
          stmt.bindText(1, tpl.templateKey ?: "")
          stmt.bindText(2, tpl.name)
          stmt.bindText(3, tpl.description)
          stmt.bindText(4, tpl.defaultTitle)
          stmt.bindText(5, tpl.courseName)
          stmt.bindText(6, tpl.categoryKey)
          stmt.bindText(7, tpl.priority.name)
          stmt.bindText(8, tpl.recurrenceRule.name)
          stmt.bindInt(9, tpl.estimatedPomodoros)
          stmt.bindInt(10, tpl.defaultDurationMinutes)
          stmt.bindText(11, tpl.notes)
          stmt.bindLong(12, if (tpl.isBuiltIn) 1L else 0L)
          stmt.bindLong(13, tpl.createdAtMillis)
          stmt.step()
        } finally {
          stmt.close()
        }
      }
    }

    val DEFAULT_CALLBACK: Callback =
      object : Callback() {
        override fun onCreate(connection: SQLiteConnection) {
          super.onCreate(connection)
          seedDefaultCategories(connection)
          seedDefaultTemplates(connection)
        }
      }

    val MIGRATION_1_2: Migration =
      object : Migration(1, 2) {
        override fun migrate(connection: SQLiteConnection) {
          connection.execSQL(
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
          connection.execSQL(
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
        override fun migrate(connection: SQLiteConnection) {
          if (!hasColumn(connection, "course_schedules", "semester")) {
            connection.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `semester` TEXT NOT NULL DEFAULT '114-2'"
            )
          }
        }
      }

    val MIGRATION_3_4: Migration =
      object : Migration(3, 4) {
        override fun migrate(connection: SQLiteConnection) {
          if (!hasColumn(connection, "pomodoro_sessions", "actualElapsedSeconds")) {
            connection.execSQL(
              "ALTER TABLE `pomodoro_sessions` ADD COLUMN `actualElapsedSeconds` INTEGER NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(connection, "pomodoro_sessions", "deviationSeconds")) {
            connection.execSQL(
              "ALTER TABLE `pomodoro_sessions` ADD COLUMN `deviationSeconds` INTEGER NOT NULL DEFAULT 0"
            )
          }
        }
      }

    val MIGRATION_4_5: Migration =
      object : Migration(4, 5) {
        override fun migrate(connection: SQLiteConnection) {
          connection.execSQL(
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
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_categories_categoryKey` ON `task_categories` (`categoryKey`)"
          )
          seedDefaultCategories(connection)
          if (!hasColumn(connection, "study_tasks", "reminderMinutesBefore")) {
            connection.execSQL(
              "ALTER TABLE `study_tasks` ADD COLUMN `reminderMinutesBefore` INTEGER"
            )
          }
        }
      }

    val MIGRATION_5_6: Migration =
      object : Migration(5, 6) {
        override fun migrate(connection: SQLiteConnection) {
          connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_study_tasks_isDeleted_dueTimeMillis` ON `study_tasks` (`isDeleted`, `dueTimeMillis`)"
          )
          connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_study_tasks_calendarEventId` ON `study_tasks` (`calendarEventId`)"
          )
          connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_course_schedules_semester_dayOfWeek` ON `course_schedules` (`semester`, `dayOfWeek`)"
          )
          connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pomodoro_sessions_dateKey_completedAtMillis` ON `pomodoro_sessions` (`dateKey`, `completedAtMillis`)"
          )
        }
      }

    val MIGRATION_6_7: Migration =
      object : Migration(6, 7) {
        override fun migrate(connection: SQLiteConnection) {
          if (!hasColumn(connection, "study_tasks", "recurrenceRule")) {
            connection.execSQL(
              "ALTER TABLE `study_tasks` ADD COLUMN `recurrenceRule` TEXT NOT NULL DEFAULT 'NONE'"
            )
          }
          if (!hasColumn(connection, "study_tasks", "estimatedPomodoros")) {
            connection.execSQL(
              "ALTER TABLE `study_tasks` ADD COLUMN `estimatedPomodoros` INTEGER NOT NULL DEFAULT 0"
            )
          }
        }
      }

    val MIGRATION_7_8: Migration =
      object : Migration(7, 8) {
        override fun migrate(connection: SQLiteConnection) {
          if (!hasColumn(connection, "course_schedules", "credits")) {
            connection.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `credits` REAL NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(connection, "course_schedules", "absenceCount")) {
            connection.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `absenceCount` INTEGER NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(connection, "course_schedules", "maxAbsenceLimit")) {
            connection.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `maxAbsenceLimit` INTEGER NOT NULL DEFAULT 0"
            )
          }
          if (!hasColumn(connection, "course_schedules", "targetScore")) {
            connection.execSQL(
              "ALTER TABLE `course_schedules` ADD COLUMN `targetScore` TEXT NOT NULL DEFAULT ''"
            )
          }
        }
      }

    val MIGRATION_8_9: Migration =
      object : Migration(8, 9) {
        override fun migrate(connection: SQLiteConnection) {
          connection.execSQL(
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
          connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_distraction_logs_dateKey_timestampMillis` ON `distraction_logs` (`dateKey`, `timestampMillis`)"
          )
          connection.execSQL(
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
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_templates_templateKey` ON `task_templates` (`templateKey`)"
          )
          seedDefaultTemplates(connection)
        }
      }

    val DEFAULT_MIGRATIONS: Array<Migration> =
      arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
      )
  }
}
