package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.local.TaskTemplateEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.DistractionReason
import com.example.data.model.PomodoroMode
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class StudyBackupData(
  val version: Int = CURRENT_VERSION,
  val exportedAtMillis: Long = System.currentTimeMillis(),
  val categories: List<TaskCategoryEntity>,
  val tasks: List<StudyTaskEntity>,
  val courses: List<CourseScheduleEntity>,
  val pomodoroSessions: List<PomodoroSessionEntity>,
  val preferences: SyncPreferencesState,
  val distractionLogs: List<DistractionLogEntity> = emptyList(),
  val taskTemplates: List<TaskTemplateEntity> = emptyList(),
) {
  companion object {
    const val CURRENT_VERSION = 1
  }
}

@Immutable
data class StudyBackupPreview(
  val data: StudyBackupData,
) {
  val exportedAtMillis: Long get() = data.exportedAtMillis
  val categoryCount: Int get() = data.categories.size
  val taskCount: Int get() = data.tasks.size
  val courseCount: Int get() = data.courses.size
  val sessionCount: Int get() = data.pomodoroSessions.size
}

@Immutable
data class BackupRestoreResult(
  val categoryCount: Int,
  val taskCount: Int,
  val courseCount: Int,
  val sessionCount: Int,
  val overwrite: Boolean,
)

object StudyBackupCodec {

  fun encode(data: StudyBackupData): String {
    val root = JSONObject()
    root.put("version", data.version)
    root.put("exportedAtMillis", data.exportedAtMillis)

    val categoriesArray = JSONArray()
    data.categories.forEach { cat ->
      categoriesArray.put(
        JSONObject().apply {
          put("id", cat.id)
          put("categoryKey", cat.categoryKey)
          put("name", cat.name)
          put("colorHex", cat.colorHex)
          put("sortOrder", cat.sortOrder)
          put("isSystemFallback", cat.isSystemFallback)
          put("createdAtMillis", cat.createdAtMillis)
        }
      )
    }
    root.put("categories", categoriesArray)

    val tasksArray = JSONArray()
    data.tasks.forEach { task ->
      tasksArray.put(
        JSONObject().apply {
          put("id", task.id)
          put("title", task.title)
          put("courseName", task.courseName)
          put("categoryKey", task.categoryKey)
          put("priority", task.priority.name)
          put("notes", task.notes)
          put("startTimeMillis", task.startTimeMillis)
          put("dueTimeMillis", task.dueTimeMillis)
          put("isCompleted", task.isCompleted)
          put("syncEnabled", task.syncEnabled)
          put("updatedAtMillis", task.updatedAtMillis)
          if (task.reminderMinutesBefore != null) {
            put("reminderMinutesBefore", task.reminderMinutesBefore)
          } else {
            put("reminderMinutesBefore", JSONObject.NULL)
          }
          put("recurrenceRule", task.recurrenceRule.name)
          put("estimatedPomodoros", task.estimatedPomodoros)
        }
      )
    }
    root.put("tasks", tasksArray)

    val coursesArray = JSONArray()
    data.courses.forEach { course ->
      coursesArray.put(
        JSONObject().apply {
          put("id", course.id)
          put("courseName", course.courseName)
          put("semester", course.semester)
          put("dayOfWeek", course.dayOfWeek)
          put("startMinuteOfDay", course.startMinuteOfDay)
          put("endMinuteOfDay", course.endMinuteOfDay)
          put("classroom", course.classroom)
          put("instructor", course.instructor)
          put("colorIndex", course.colorIndex)
          put("createdAtMillis", course.createdAtMillis)
          put("credits", course.credits.toDouble())
          put("absenceCount", course.absenceCount)
          put("maxAbsenceLimit", course.maxAbsenceLimit)
          put("targetScore", course.targetScore)
        }
      )
    }
    root.put("courses", coursesArray)

    val sessionsArray = JSONArray()
    data.pomodoroSessions.forEach { session ->
      sessionsArray.put(
        JSONObject().apply {
          put("id", session.id)
          if (session.taskId != null) put("taskId", session.taskId) else put("taskId", JSONObject.NULL)
          if (session.taskTitleSnapshot != null) {
            put("taskTitleSnapshot", session.taskTitleSnapshot)
          } else {
            put("taskTitleSnapshot", JSONObject.NULL)
          }
          put("mode", session.mode.name)
          put("durationMinutes", session.durationMinutes)
          put("actualElapsedSeconds", session.actualElapsedSeconds)
          put("deviationSeconds", session.deviationSeconds)
          put("completedAtMillis", session.completedAtMillis)
          put("dateKey", session.dateKey)
        }
      )
    }
    root.put("pomodoroSessions", sessionsArray)

    val prefs = data.preferences
    val prefsObj =
      JSONObject().apply {
        put("pomodoroFocusMinutes", prefs.pomodoroFocusMinutes)
        put("pomodoroShortBreakMinutes", prefs.pomodoroShortBreakMinutes)
        put("pomodoroLongBreakMinutes", prefs.pomodoroLongBreakMinutes)
        put("dailyFocusGoalMinutes", prefs.dailyFocusGoalMinutes)
        put("weeklyFocusGoalMinutes", prefs.weeklyFocusGoalMinutes)
        if (prefs.defaultReminderMinutesBefore != null) {
          put("defaultReminderMinutesBefore", prefs.defaultReminderMinutesBefore)
        } else {
          put("defaultReminderMinutesBefore", JSONObject.NULL)
        }
        put("savedSemesters", JSONArray(prefs.savedSemesters.sorted()))
        put("themeMode", prefs.themeMode.name)
        put("themePalette", prefs.themePalette.name)
        put("dynamicColorEnabled", prefs.dynamicColorEnabled)
        put("screenOrientationMode", prefs.screenOrientationMode.name)
        put("conflictStrategy", prefs.conflictStrategy.name)
        put("pomodoroWhiteNoiseVolume", prefs.pomodoroWhiteNoiseVolume.toDouble())
        if (prefs.semesterStartDateMillis != null) {
          put("semesterStartDateMillis", prefs.semesterStartDateMillis)
        } else {
          put("semesterStartDateMillis", JSONObject.NULL)
        }
      }
    root.put("preferences", prefsObj)

    val distractionsArray = JSONArray()
    data.distractionLogs.forEach { log ->
      distractionsArray.put(
        JSONObject().apply {
          put("id", log.id)
          put("timestampMillis", log.timestampMillis)
          put("dateKey", log.dateKey)
          put("hourOfDay", log.hourOfDay)
          put("reason", log.reason.name)
          put("note", log.note)
          if (log.taskId != null) put("taskId", log.taskId) else put("taskId", JSONObject.NULL)
          if (log.taskTitleSnapshot != null) {
            put("taskTitleSnapshot", log.taskTitleSnapshot)
          } else {
            put("taskTitleSnapshot", JSONObject.NULL)
          }
          put("courseName", log.courseName)
        }
      )
    }
    root.put("distractionLogs", distractionsArray)

    val templatesArray = JSONArray()
    data.taskTemplates.filter { !it.isBuiltIn }.forEach { tpl ->
      templatesArray.put(
        JSONObject().apply {
          put("id", tpl.id)
          put("name", tpl.name)
          put("description", tpl.description)
          put("defaultTitle", tpl.defaultTitle)
          put("courseName", tpl.courseName)
          put("categoryKey", tpl.categoryKey)
          put("priority", tpl.priority.name)
          put("recurrenceRule", tpl.recurrenceRule.name)
          put("estimatedPomodoros", tpl.estimatedPomodoros)
          put("defaultDurationMinutes", tpl.defaultDurationMinutes)
          put("notes", tpl.notes)
          put("createdAtMillis", tpl.createdAtMillis)
        }
      )
    }
    root.put("taskTemplates", templatesArray)

    return root.toString(2)
  }

  fun decode(rawJson: String): Result<StudyBackupPreview> {
    return runCatching {
      val clean = rawJson.removePrefix("\uFEFF").trim()
      require(clean.isNotEmpty()) { "備份檔案內容為空" }
      val root = JSONObject(clean)
      val version = root.optInt("version", -1)
      require(version >= 1) { "備份格式版本不支援或檔案已損毀" }
      val exportedAtMillis = root.optLong("exportedAtMillis", System.currentTimeMillis())

      val categories = mutableListOf<TaskCategoryEntity>()
      val catArr = root.optJSONArray("categories") ?: JSONArray()
      for (i in 0 until catArr.length()) {
        val obj = catArr.optJSONObject(i) ?: continue
        val key = obj.optString("categoryKey", "").trim()
        val name = obj.optString("name", "").trim()
        if (key.isEmpty() || name.isEmpty()) continue
        categories.add(
          TaskCategoryEntity(
            id = obj.optLong("id", 0L).coerceAtLeast(0L),
            categoryKey = key,
            name = name,
            colorHex = obj.optLong("colorHex", TaskCategory.OTHER.defaultColorHex),
            sortOrder = obj.optInt("sortOrder", i),
            isSystemFallback = obj.optBoolean("isSystemFallback", key == TaskCategory.KEY_OTHER),
            createdAtMillis = obj.optLong("createdAtMillis", exportedAtMillis),
          )
        )
      }

      val tasks = mutableListOf<StudyTaskEntity>()
      val taskArr = root.optJSONArray("tasks") ?: JSONArray()
      for (i in 0 until taskArr.length()) {
        val obj = taskArr.optJSONObject(i) ?: continue
        val title = obj.optString("title", "").trim()
        if (title.isEmpty()) continue
        val categoryKey =
          obj.optString("categoryKey", obj.optString("category", TaskCategory.KEY_OTHER))
            .trim()
            .ifEmpty { TaskCategory.KEY_OTHER }
        val priority =
          runCatching { TaskPriority.valueOf(obj.optString("priority", TaskPriority.MEDIUM.name)) }
            .getOrDefault(TaskPriority.MEDIUM)
        val reminderMinutesBefore =
          if (obj.has("reminderMinutesBefore") && !obj.isNull("reminderMinutesBefore")) {
            obj.optInt("reminderMinutesBefore").coerceAtLeast(0)
          } else {
            null
          }
        tasks.add(
          StudyTaskEntity(
            id = obj.optLong("id", 0L).coerceAtLeast(0L),
            title = title,
            courseName = obj.optString("courseName", ""),
            categoryKey = categoryKey,
            priority = priority,
            notes = obj.optString("notes", ""),
            startTimeMillis = obj.optLong("startTimeMillis", exportedAtMillis),
            dueTimeMillis = obj.optLong("dueTimeMillis", exportedAtMillis + 3_600_000L),
            isCompleted = obj.optBoolean("isCompleted", false),
            calendarEventId = null,
            syncEnabled = obj.optBoolean("syncEnabled", true),
            isDeleted = false,
            updatedAtMillis = obj.optLong("updatedAtMillis", exportedAtMillis),
            lastSyncedAtMillis = null,
            lastSyncedHash = null,
            reminderMinutesBefore = reminderMinutesBefore,
            recurrenceRule =
              runCatching {
                TaskRecurrence.valueOf(obj.optString("recurrenceRule", TaskRecurrence.NONE.name))
              }.getOrDefault(TaskRecurrence.NONE),
            estimatedPomodoros = obj.optInt("estimatedPomodoros", 0).coerceIn(0, 50),
          )
        )
      }

      val courses = mutableListOf<CourseScheduleEntity>()
      val courseArr = root.optJSONArray("courses") ?: JSONArray()
      for (i in 0 until courseArr.length()) {
        val obj = courseArr.optJSONObject(i) ?: continue
        val courseName = obj.optString("courseName", "").trim()
        if (courseName.isEmpty()) continue
        val day = obj.optInt("dayOfWeek", 1).coerceIn(1, 7)
        val startMin = obj.optInt("startMinuteOfDay", 540).coerceIn(0, 1439)
        val endMin = obj.optInt("endMinuteOfDay", 660).coerceIn(startMin + 1, 1440)
        courses.add(
          CourseScheduleEntity(
            id = obj.optLong("id", 0L).coerceAtLeast(0L),
            courseName = courseName,
            semester = obj.optString("semester", "114-2").trim().ifEmpty { "114-2" },
            dayOfWeek = day,
            startMinuteOfDay = startMin,
            endMinuteOfDay = endMin,
            classroom = obj.optString("classroom", ""),
            instructor = obj.optString("instructor", ""),
            colorIndex = obj.optInt("colorIndex", 0),
            createdAtMillis = obj.optLong("createdAtMillis", exportedAtMillis),
            credits = obj.optDouble("credits", 0.0).toFloat().coerceIn(0f, 20f),
            absenceCount = obj.optInt("absenceCount", 0).coerceAtLeast(0),
            maxAbsenceLimit = obj.optInt("maxAbsenceLimit", 0).coerceAtLeast(0),
            targetScore = obj.optString("targetScore", ""),
          )
        )
      }

      val sessions = mutableListOf<PomodoroSessionEntity>()
      val sessionArr = root.optJSONArray("pomodoroSessions") ?: JSONArray()
      for (i in 0 until sessionArr.length()) {
        val obj = sessionArr.optJSONObject(i) ?: continue
        val mode =
          runCatching { PomodoroMode.valueOf(obj.optString("mode", PomodoroMode.FOCUS.name)) }
            .getOrDefault(PomodoroMode.FOCUS)
        val taskId =
          if (obj.has("taskId") && !obj.isNull("taskId")) obj.optLong("taskId") else null
        val taskTitleSnapshot =
          if (obj.has("taskTitleSnapshot") && !obj.isNull("taskTitleSnapshot")) {
            obj.optString("taskTitleSnapshot").takeIf { it.isNotBlank() }
          } else {
            null
          }
        val dateKey = obj.optString("dateKey", "").trim()
        if (dateKey.isEmpty()) continue
        sessions.add(
          PomodoroSessionEntity(
            id = obj.optLong("id", 0L).coerceAtLeast(0L),
            taskId = taskId,
            taskTitleSnapshot = taskTitleSnapshot,
            mode = mode,
            durationMinutes = obj.optInt("durationMinutes", 25).coerceAtLeast(0),
            actualElapsedSeconds = obj.optInt("actualElapsedSeconds", 0).coerceAtLeast(0),
            deviationSeconds = obj.optInt("deviationSeconds", 0),
            completedAtMillis = obj.optLong("completedAtMillis", exportedAtMillis),
            dateKey = dateKey,
          )
        )
      }

      val prefsObj = root.optJSONObject("preferences") ?: JSONObject()
      val savedSemesters = mutableSetOf<String>()
      val semArr = prefsObj.optJSONArray("savedSemesters")
      if (semArr != null) {
        for (i in 0 until semArr.length()) {
          val sem = semArr.optString(i, "").trim()
          if (sem.isNotEmpty()) savedSemesters.add(sem)
        }
      }
      courses.forEach { savedSemesters.add(it.semester) }
      if (savedSemesters.isEmpty()) savedSemesters.add("114-2")

      val defaultReminder =
        if (prefsObj.has("defaultReminderMinutesBefore")) {
          if (prefsObj.isNull("defaultReminderMinutesBefore")) null
          else prefsObj.optInt("defaultReminderMinutesBefore").coerceAtLeast(0)
        } else {
          30
        }

      val prefs =
        SyncPreferencesState(
          pomodoroFocusMinutes = prefsObj.optInt("pomodoroFocusMinutes", 25).coerceIn(1, 180),
          pomodoroShortBreakMinutes =
            prefsObj.optInt("pomodoroShortBreakMinutes", 5).coerceIn(1, 60),
          pomodoroLongBreakMinutes =
            prefsObj.optInt("pomodoroLongBreakMinutes", 15).coerceIn(1, 90),
          dailyFocusGoalMinutes =
            prefsObj.optInt("dailyFocusGoalMinutes", 90).coerceIn(10, 720),
          weeklyFocusGoalMinutes =
            prefsObj.optInt("weeklyFocusGoalMinutes", 450).coerceIn(30, 5040),
          defaultReminderMinutesBefore = defaultReminder,
          savedSemesters = savedSemesters,
          themeMode =
            runCatching {
                AppThemeMode.valueOf(prefsObj.optString("themeMode", AppThemeMode.SYSTEM.name))
              }
              .getOrDefault(AppThemeMode.SYSTEM),
          themePalette =
            runCatching {
                AppThemePalette.valueOf(
                  prefsObj.optString("themePalette", AppThemePalette.OCEAN.name)
                )
              }
              .getOrDefault(AppThemePalette.OCEAN),
          dynamicColorEnabled = prefsObj.optBoolean("dynamicColorEnabled", true),
          screenOrientationMode =
            runCatching {
                ScreenOrientationMode.valueOf(
                  prefsObj.optString("screenOrientationMode", ScreenOrientationMode.AUTO.name)
                )
              }
              .getOrDefault(ScreenOrientationMode.AUTO),
          conflictStrategy =
            runCatching {
                ConflictStrategy.valueOf(
                  prefsObj.optString("conflictStrategy", ConflictStrategy.LATEST_WINS.name)
                )
              }
              .getOrDefault(ConflictStrategy.LATEST_WINS),
          pomodoroWhiteNoiseVolume =
            prefsObj.optDouble("pomodoroWhiteNoiseVolume", 0.28).toFloat().coerceIn(0.05f, 1.0f),
          semesterStartDateMillis =
            if (prefsObj.has("semesterStartDateMillis") && !prefsObj.isNull("semesterStartDateMillis")) {
              prefsObj.optLong("semesterStartDateMillis").takeIf { it > 0L }
            } else {
              null
            },
        )

      val distractionLogs = mutableListOf<DistractionLogEntity>()
      val distractionArr = root.optJSONArray("distractionLogs") ?: JSONArray()
      for (i in 0 until distractionArr.length()) {
        val obj = distractionArr.optJSONObject(i) ?: continue
        val dateKey = obj.optString("dateKey", "").trim()
        if (dateKey.isEmpty()) continue
        val reason =
          runCatching {
            DistractionReason.valueOf(obj.optString("reason", DistractionReason.PHONE.name))
          }.getOrDefault(DistractionReason.PHONE)
        val taskId =
          if (obj.has("taskId") && !obj.isNull("taskId")) obj.optLong("taskId") else null
        val taskTitleSnapshot =
          if (obj.has("taskTitleSnapshot") && !obj.isNull("taskTitleSnapshot")) {
            obj.optString("taskTitleSnapshot").takeIf { it.isNotBlank() }
          } else {
            null
          }
        distractionLogs.add(
          DistractionLogEntity(
            id = obj.optLong("id", 0L).coerceAtLeast(0L),
            timestampMillis = obj.optLong("timestampMillis", exportedAtMillis),
            dateKey = dateKey,
            hourOfDay = obj.optInt("hourOfDay", 12).coerceIn(0, 23),
            reason = reason,
            note = obj.optString("note", ""),
            taskId = taskId,
            taskTitleSnapshot = taskTitleSnapshot,
            courseName = obj.optString("courseName", ""),
          )
        )
      }

      val taskTemplates = mutableListOf<TaskTemplateEntity>()
      val tplArr = root.optJSONArray("taskTemplates") ?: JSONArray()
      for (i in 0 until tplArr.length()) {
        val obj = tplArr.optJSONObject(i) ?: continue
        val name = obj.optString("name", "").trim()
        val defaultTitle = obj.optString("defaultTitle", "").trim()
        if (name.isEmpty() || defaultTitle.isEmpty()) continue
        taskTemplates.add(
          TaskTemplateEntity(
            id = obj.optLong("id", 0L).coerceAtLeast(0L),
            templateKey = null,
            name = name,
            description = obj.optString("description", ""),
            defaultTitle = defaultTitle,
            courseName = obj.optString("courseName", ""),
            categoryKey = obj.optString("categoryKey", TaskCategory.KEY_HOMEWORK),
            priority =
              runCatching { TaskPriority.valueOf(obj.optString("priority", TaskPriority.MEDIUM.name)) }
                .getOrDefault(TaskPriority.MEDIUM),
            recurrenceRule =
              runCatching {
                TaskRecurrence.valueOf(obj.optString("recurrenceRule", TaskRecurrence.NONE.name))
              }.getOrDefault(TaskRecurrence.NONE),
            estimatedPomodoros = obj.optInt("estimatedPomodoros", 2).coerceIn(0, 50),
            defaultDurationMinutes = obj.optInt("defaultDurationMinutes", 90).coerceIn(15, 720),
            notes = obj.optString("notes", ""),
            isBuiltIn = false,
            createdAtMillis = obj.optLong("createdAtMillis", exportedAtMillis),
          )
        )
      }

      StudyBackupPreview(
        StudyBackupData(
          version = version,
          exportedAtMillis = exportedAtMillis,
          categories = categories,
          tasks = tasks,
          courses = courses,
          pomodoroSessions = sessions,
          preferences = prefs,
          distractionLogs = distractionLogs,
          taskTemplates = taskTemplates,
        )
      )
    }
  }
}
