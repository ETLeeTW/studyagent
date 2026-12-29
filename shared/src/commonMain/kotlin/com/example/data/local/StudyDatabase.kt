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
    SyncConflictEntity::class,
  ],
  version = 10,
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

  abstract fun syncConflictDao(): SyncConflictDao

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

    fun seedDefaultCategories(
      connection: SQLiteConnection,
      includeSyncColumns: Boolean = true,
    ) {
      val now = platformCurrentTimeMillis()
      for (cat in TaskCategory.entries) {
        val isFallback = if (cat == TaskCategory.OTHER) 1L else 0L
        val sql =
          if (includeSyncColumns) {
            """
            INSERT OR IGNORE INTO `task_categories`
            (`categoryKey`, `name`, `colorHex`, `sortOrder`, `isSystemFallback`, `createdAtMillis`, `syncId`, `updatedAtMillis`, `isDeleted`, `syncDirtyState`, `lastCloudSyncedHash`, `lastUpdatedByDevice`)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, 1, NULL, '')
            """.trimIndent()
          } else {
            """
            INSERT OR IGNORE INTO `task_categories`
            (`categoryKey`, `name`, `colorHex`, `sortOrder`, `isSystemFallback`, `createdAtMillis`)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent()
          }
        val stmt = connection.prepare(sql)
        try {
          stmt.bindText(1, cat.name)
          stmt.bindText(2, cat.label)
          stmt.bindLong(3, cat.defaultColorHex)
          stmt.bindInt(4, cat.defaultSortOrder)
          stmt.bindLong(5, isFallback)
          stmt.bindLong(6, now)
          if (includeSyncColumns) {
            stmt.bindText(7, SyncConstants.defaultCategorySyncId(cat.name))
            stmt.bindLong(8, now)
          }
          stmt.step()
        } finally {
          stmt.close()
        }
      }
    }

    fun seedDefaultTemplates(
      connection: SQLiteConnection,
      includeSyncColumns: Boolean = true,
    ) {
      val now = platformCurrentTimeMillis()
      for (tpl in TaskTemplateEntity.builtInDefaults(now)) {
        val sql =
          if (includeSyncColumns) {
            """
            INSERT OR IGNORE INTO `task_templates`
            (`templateKey`, `name`, `description`, `defaultTitle`, `courseName`, `categoryKey`, `priority`, `recurrenceRule`, `estimatedPomodoros`, `defaultDurationMinutes`, `notes`, `isBuiltIn`, `createdAtMillis`, `syncId`, `updatedAtMillis`, `isDeleted`, `syncDirtyState`, `lastCloudSyncedHash`, `lastUpdatedByDevice`)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 1, NULL, '')
            """.trimIndent()
          } else {
            """
            INSERT OR IGNORE INTO `task_templates`
            (`templateKey`, `name`, `description`, `defaultTitle`, `courseName`, `categoryKey`, `priority`, `recurrenceRule`, `estimatedPomodoros`, `defaultDurationMinutes`, `notes`, `isBuiltIn`, `createdAtMillis`)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
          }
        val stmt = connection.prepare(sql)
        try {
          val tKey = tpl.templateKey ?: ""
          stmt.bindText(1, tKey)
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
          if (includeSyncColumns) {
            stmt.bindText(14, tpl.syncId)
            stmt.bindLong(15, tpl.createdAtMillis)
          }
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
          seedDefaultCategories(connection, includeSyncColumns = false)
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
          seedDefaultTemplates(connection, includeSyncColumns = false)
        }
      }

    val MIGRATION_9_10: Migration =
      object : Migration(9, 10) {
        override fun migrate(connection: SQLiteConnection) {
          fun addColumnIfMissing(table: String, column: String, sqlDef: String) {
            if (!hasColumn(connection, table, column)) {
              connection.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $sqlDef")
            }
          }

          // task_categories
          addColumnIfMissing("task_categories", "syncId", "TEXT NOT NULL DEFAULT ''")
          addColumnIfMissing("task_categories", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("task_categories", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("task_categories", "syncDirtyState", "INTEGER NOT NULL DEFAULT 1")
          addColumnIfMissing("task_categories", "lastCloudSyncedHash", "TEXT")
          addColumnIfMissing("task_categories", "lastUpdatedByDevice", "TEXT NOT NULL DEFAULT ''")
          connection.execSQL(
            "UPDATE `task_categories` SET `syncId` = 'cat_' || `categoryKey`, `updatedAtMillis` = `createdAtMillis` WHERE `syncId` = ''"
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_categories_syncId` ON `task_categories` (`syncId`)"
          )

          // study_tasks
          addColumnIfMissing("study_tasks", "syncId", "TEXT NOT NULL DEFAULT ''")
          addColumnIfMissing("study_tasks", "syncDirtyState", "INTEGER NOT NULL DEFAULT 1")
          addColumnIfMissing("study_tasks", "lastCloudSyncedHash", "TEXT")
          addColumnIfMissing("study_tasks", "lastUpdatedByDevice", "TEXT NOT NULL DEFAULT ''")
          connection.execSQL(
            "UPDATE `study_tasks` SET `syncId` = 'legacy_task_' || `id` || '_' || lower(hex(randomblob(6))) WHERE `syncId` = ''"
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_study_tasks_syncId` ON `study_tasks` (`syncId`)"
          )

          // course_schedules
          addColumnIfMissing("course_schedules", "syncId", "TEXT NOT NULL DEFAULT ''")
          addColumnIfMissing("course_schedules", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("course_schedules", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("course_schedules", "syncDirtyState", "INTEGER NOT NULL DEFAULT 1")
          addColumnIfMissing("course_schedules", "lastCloudSyncedHash", "TEXT")
          addColumnIfMissing("course_schedules", "lastUpdatedByDevice", "TEXT NOT NULL DEFAULT ''")
          connection.execSQL(
            "UPDATE `course_schedules` SET `syncId` = 'legacy_course_' || `id` || '_' || lower(hex(randomblob(6))), `updatedAtMillis` = `createdAtMillis` WHERE `syncId` = ''"
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_course_schedules_syncId` ON `course_schedules` (`syncId`)"
          )

          // pomodoro_sessions
          addColumnIfMissing("pomodoro_sessions", "syncId", "TEXT NOT NULL DEFAULT ''")
          addColumnIfMissing("pomodoro_sessions", "taskSyncId", "TEXT")
          addColumnIfMissing("pomodoro_sessions", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("pomodoro_sessions", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("pomodoro_sessions", "syncDirtyState", "INTEGER NOT NULL DEFAULT 1")
          addColumnIfMissing("pomodoro_sessions", "lastCloudSyncedHash", "TEXT")
          addColumnIfMissing("pomodoro_sessions", "lastUpdatedByDevice", "TEXT NOT NULL DEFAULT ''")
          connection.execSQL(
            "UPDATE `pomodoro_sessions` SET `syncId` = 'legacy_session_' || `id` || '_' || lower(hex(randomblob(6))), `updatedAtMillis` = `completedAtMillis` WHERE `syncId` = ''"
          )
          connection.execSQL(
            """
            UPDATE `pomodoro_sessions`
            SET `taskSyncId` = (
              SELECT `syncId` FROM `study_tasks` WHERE `study_tasks`.`id` = `pomodoro_sessions`.`taskId` LIMIT 1
            )
            WHERE `taskId` IS NOT NULL AND `taskSyncId` IS NULL
            """.trimIndent()
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_pomodoro_sessions_syncId` ON `pomodoro_sessions` (`syncId`)"
          )

          // distraction_logs
          addColumnIfMissing("distraction_logs", "syncId", "TEXT NOT NULL DEFAULT ''")
          addColumnIfMissing("distraction_logs", "taskSyncId", "TEXT")
          addColumnIfMissing("distraction_logs", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("distraction_logs", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("distraction_logs", "syncDirtyState", "INTEGER NOT NULL DEFAULT 1")
          addColumnIfMissing("distraction_logs", "lastCloudSyncedHash", "TEXT")
          addColumnIfMissing("distraction_logs", "lastUpdatedByDevice", "TEXT NOT NULL DEFAULT ''")
          connection.execSQL(
            "UPDATE `distraction_logs` SET `syncId` = 'legacy_distraction_' || `id` || '_' || lower(hex(randomblob(6))), `updatedAtMillis` = `timestampMillis` WHERE `syncId` = ''"
          )
          connection.execSQL(
            """
            UPDATE `distraction_logs`
            SET `taskSyncId` = (
              SELECT `syncId` FROM `study_tasks` WHERE `study_tasks`.`id` = `distraction_logs`.`taskId` LIMIT 1
            )
            WHERE `taskId` IS NOT NULL AND `taskSyncId` IS NULL
            """.trimIndent()
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_distraction_logs_syncId` ON `distraction_logs` (`syncId`)"
          )

          // task_templates
          addColumnIfMissing("task_templates", "syncId", "TEXT NOT NULL DEFAULT ''")
          addColumnIfMissing("task_templates", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("task_templates", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
          addColumnIfMissing("task_templates", "syncDirtyState", "INTEGER NOT NULL DEFAULT 1")
          addColumnIfMissing("task_templates", "lastCloudSyncedHash", "TEXT")
          addColumnIfMissing("task_templates", "lastUpdatedByDevice", "TEXT NOT NULL DEFAULT ''")
          connection.execSQL(
            """
            UPDATE `task_templates`
            SET `syncId` = CASE
              WHEN `templateKey` IS NOT NULL AND `templateKey` != '' THEN 'tpl_' || `templateKey`
              ELSE 'legacy_tpl_' || `id` || '_' || lower(hex(randomblob(6)))
            END,
            `updatedAtMillis` = `createdAtMillis`
            WHERE `syncId` = ''
            """.trimIndent()
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_task_templates_syncId` ON `task_templates` (`syncId`)"
          )

          // sync_conflicts
          connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_conflicts` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `entityType` TEXT NOT NULL,
              `syncId` TEXT NOT NULL,
              `displayTitle` TEXT NOT NULL,
              `localJson` TEXT NOT NULL,
              `remoteJson` TEXT NOT NULL,
              `diffSummary` TEXT NOT NULL,
              `localUpdatedAtMillis` INTEGER NOT NULL,
              `remoteUpdatedAtMillis` INTEGER NOT NULL,
              `localDeviceName` TEXT NOT NULL,
              `remoteDeviceName` TEXT NOT NULL,
              `isLocalDeleted` INTEGER NOT NULL,
              `isRemoteDeleted` INTEGER NOT NULL,
              `canKeepBoth` INTEGER NOT NULL,
              `createdAtMillis` INTEGER NOT NULL
            )
            """.trimIndent()
          )
          connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_conflicts_entityType_syncId` ON `sync_conflicts` (`entityType`, `syncId`)"
          )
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
        MIGRATION_9_10,
      )
  }
}
