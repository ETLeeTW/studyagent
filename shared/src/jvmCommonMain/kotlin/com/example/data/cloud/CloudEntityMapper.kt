package com.example.data.cloud

import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.SyncConstants
import com.example.data.local.TaskCategoryEntity
import com.example.data.local.TaskTemplateEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.DistractionReason
import com.example.data.model.PomodoroMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.platform.platformCurrentTimeMillis
import com.example.ui.pomodoro.RemotePomodoroSyncState
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

object CloudEntityMapper {

  private fun sha256Short(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.take(16).joinToString("") { "%02x".format(it) }
  }

  private fun dateKeyOrFallback(raw: String, fallbackMillis: Long): String {
    val trimmed = raw.trim()
    if (trimmed.length == 10 && trimmed[4] == '-' && trimmed[7] == '-') return trimmed
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(fallbackMillis.coerceAtLeast(0L)))
  }

  private fun formatTimeShort(millis: Long): String {
    if (millis <= 0L) return "未設定"
    return SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(millis))
  }

  private fun Map<String, Any?>.str(key: String, default: String = ""): String =
    when (val v = this[key]) {
      is String -> v
      null -> default
      else -> v.toString()
    }

  private fun Map<String, Any?>.optStr(key: String): String? =
    when (val v = this[key]) {
      is String -> v.takeIf { it.isNotEmpty() }
      else -> null
    }

  private fun Map<String, Any?>.longVal(key: String, default: Long = 0L): Long =
    when (val v = this[key]) {
      is Long -> v
      is Int -> v.toLong()
      is Double -> v.toLong()
      is Float -> v.toLong()
      is Number -> v.toLong()
      is String -> v.toLongOrNull() ?: default
      else -> default
    }

  private fun Map<String, Any?>.optInt(key: String): Int? =
    when (val v = this[key]) {
      is Number -> v.toInt()
      is String -> v.toIntOrNull()
      else -> null
    }

  private fun Map<String, Any?>.optLong(key: String): Long? =
    when (val v = this[key]) {
      is Number -> v.toLong()
      is String -> v.toLongOrNull()
      else -> null
    }

  private fun Map<String, Any?>.doubleVal(key: String, default: Double = 0.0): Double =
    when (val v = this[key]) {
      is Double -> v
      is Float -> v.toDouble()
      is Number -> v.toDouble()
      is String -> v.toDoubleOrNull() ?: default
      else -> default
    }

  private fun Map<String, Any?>.boolVal(key: String, default: Boolean = false): Boolean =
    when (val v = this[key]) {
      is Boolean -> v
      is String -> v.toBooleanStrictOrNull() ?: default
      else -> default
    }

  private fun Map<String, Any?>.stringList(key: String): List<String> =
    when (val v = this[key]) {
      is List<*> -> v.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
      else -> emptyList()
    }

  private fun MutableMap<String, Any>.putMeta(
    userId: String,
    updatedAtMillis: Long,
    deviceId: String,
    deviceName: String,
  ) {
    put("userId", userId)
    put("updatedAtMillis", updatedAtMillis.coerceAtLeast(0L))
    put("updatedByDeviceId", SyncConstants.sanitizeSyncId(deviceId.ifBlank { "device" }))
    val cleanName = deviceName.trim().take(100)
    if (cleanName.isNotEmpty()) {
      put("updatedByDeviceName", cleanName)
    }
  }

  // ---- Content Hashes (exclude local IDs, calendarEventId, updatedAtMillis, sync meta) ----

  fun hashTask(entity: StudyTaskEntity): String =
    sha256Short(
      listOf(
        entity.title.trim(),
        entity.courseName.trim(),
        entity.categoryKey.trim(),
        entity.priority.name,
        entity.notes,
        entity.startTimeMillis.toString(),
        entity.dueTimeMillis.toString(),
        entity.isCompleted.toString(),
        entity.syncEnabled.toString(),
        entity.reminderMinutesBefore?.toString() ?: "null",
        entity.recurrenceRule.name,
        entity.estimatedPomodoros.toString(),
        entity.isDeleted.toString(),
      ).joinToString("\u001F")
    )

  fun hashCategory(entity: TaskCategoryEntity): String =
    sha256Short(
      listOf(
        entity.categoryKey.trim(),
        entity.name.trim(),
        entity.colorHex.toString(),
        entity.sortOrder.toString(),
        entity.isSystemFallback.toString(),
        entity.isDeleted.toString(),
      ).joinToString("\u001F")
    )

  fun hashTemplate(entity: TaskTemplateEntity): String =
    sha256Short(
      listOf(
        entity.templateKey ?: "",
        entity.name.trim(),
        entity.description,
        entity.defaultTitle.trim(),
        entity.courseName.trim(),
        entity.categoryKey.trim(),
        entity.priority.name,
        entity.recurrenceRule.name,
        entity.estimatedPomodoros.toString(),
        entity.defaultDurationMinutes.toString(),
        entity.notes,
        entity.isBuiltIn.toString(),
        entity.isDeleted.toString(),
      ).joinToString("\u001F")
    )

  fun hashCourse(entity: CourseScheduleEntity): String =
    sha256Short(
      listOf(
        entity.courseName.trim(),
        entity.semester.trim(),
        entity.dayOfWeek.toString(),
        entity.startMinuteOfDay.toString(),
        entity.endMinuteOfDay.toString(),
        entity.classroom.trim(),
        entity.instructor.trim(),
        entity.colorIndex.toString(),
        "%.2f".format(Locale.US, entity.credits),
        entity.absenceCount.toString(),
        entity.maxAbsenceLimit.toString(),
        entity.targetScore.trim(),
        entity.isDeleted.toString(),
      ).joinToString("\u001F")
    )

  fun hashSession(entity: PomodoroSessionEntity): String =
    sha256Short(
      listOf(
        entity.taskSyncId ?: "",
        entity.taskTitleSnapshot ?: "",
        entity.mode.name,
        entity.durationMinutes.toString(),
        entity.actualElapsedSeconds.toString(),
        entity.deviationSeconds.toString(),
        entity.completedAtMillis.toString(),
        entity.dateKey.trim(),
        entity.isDeleted.toString(),
      ).joinToString("\u001F")
    )

  fun hashDistraction(entity: DistractionLogEntity): String =
    sha256Short(
      listOf(
        entity.timestampMillis.toString(),
        entity.dateKey.trim(),
        entity.hourOfDay.toString(),
        entity.reason.name,
        entity.note.trim(),
        entity.taskSyncId ?: "",
        entity.taskTitleSnapshot ?: "",
        entity.courseName.trim(),
        entity.isDeleted.toString(),
      ).joinToString("\u001F")
    )

  fun hashSettings(payload: CloudSettingsSyncPayload): String =
    sha256Short(
      listOf(
        payload.conflictStrategy.name,
        payload.pomodoroFocusMinutes.toString(),
        payload.pomodoroShortBreakMinutes.toString(),
        payload.pomodoroLongBreakMinutes.toString(),
        payload.dailyFocusGoalMinutes.toString(),
        payload.weeklyFocusGoalMinutes.toString(),
        payload.defaultReminderMinutesBefore?.toString() ?: "null",
        payload.savedSemesters.map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString(","),
        payload.themeMode.name,
        payload.themePalette.name,
        payload.dynamicColorEnabled.toString(),
        payload.pomodoroAutoLongBreakCycle.toString(),
        payload.pomodoroSessionsBeforeLongBreak.toString(),
        payload.pomodoroWhiteNoiseMode,
        "%.3f".format(Locale.US, payload.pomodoroWhiteNoiseVolume),
        payload.pomodoroDndReminderEnabled.toString(),
        payload.semesterStartDateMillis?.toString() ?: "null",
        payload.hasCompletedOnboarding.toString(),
        payload.pomodoroKeepScreenOn.toString(),
        payload.pomodoroStrictFocusEnabled.toString(),
      ).joinToString("\u001F")
    )

  fun toSettingsPayload(prefs: SyncPreferencesState): CloudSettingsSyncPayload =
    CloudSettingsSyncPayload(
      conflictStrategy = prefs.conflictStrategy,
      pomodoroFocusMinutes = prefs.pomodoroFocusMinutes.coerceIn(1, 180),
      pomodoroShortBreakMinutes = prefs.pomodoroShortBreakMinutes.coerceIn(1, 60),
      pomodoroLongBreakMinutes = prefs.pomodoroLongBreakMinutes.coerceIn(1, 90),
      dailyFocusGoalMinutes = prefs.dailyFocusGoalMinutes.coerceIn(10, 720),
      weeklyFocusGoalMinutes = prefs.weeklyFocusGoalMinutes.coerceIn(30, 5040),
      defaultReminderMinutesBefore = prefs.defaultReminderMinutesBefore?.coerceIn(0, 10080),
      savedSemesters = prefs.savedSemesters.map { it.trim() }.filter { it.isNotEmpty() }.toSet().ifEmpty { setOf("114-2") },
      themeMode = prefs.themeMode,
      themePalette = prefs.themePalette,
      dynamicColorEnabled = prefs.dynamicColorEnabled,
      pomodoroAutoLongBreakCycle = prefs.pomodoroAutoLongBreakCycle,
      pomodoroSessionsBeforeLongBreak = prefs.pomodoroSessionsBeforeLongBreak.coerceIn(2, 8),
      pomodoroWhiteNoiseMode = prefs.pomodoroWhiteNoiseMode.take(30).ifBlank { "OFF" },
      pomodoroWhiteNoiseVolume = prefs.pomodoroWhiteNoiseVolume.coerceIn(0f, 1f),
      pomodoroDndReminderEnabled = prefs.pomodoroDndReminderEnabled,
      semesterStartDateMillis = prefs.semesterStartDateMillis?.takeIf { it >= 0L },
      hasCompletedOnboarding = prefs.hasCompletedOnboarding,
      pomodoroKeepScreenOn = prefs.pomodoroKeepScreenOn,
      pomodoroStrictFocusEnabled = prefs.pomodoroStrictFocusEnabled,
    )

  // ---- Semantic Dedup Signatures for Initial Merge ----

  fun semanticTaskKey(task: StudyTaskEntity): String =
    "${task.title.trim().lowercase()}|${task.startTimeMillis}|${task.dueTimeMillis}"

  fun semanticCourseKey(course: CourseScheduleEntity): String =
    "${course.semester.trim()}|${course.courseName.trim().lowercase()}|${course.dayOfWeek}|${course.startMinuteOfDay}|${course.endMinuteOfDay}"

  fun semanticSessionKey(session: PomodoroSessionEntity): String =
    "${session.mode.name}|${session.completedAtMillis}|${session.durationMinutes}"

  fun semanticDistractionKey(log: DistractionLogEntity): String =
    "${log.timestampMillis}|${log.reason.name}"

  fun semanticTemplateKey(template: TaskTemplateEntity): String =
    template.templateKey?.takeIf { it.isNotBlank() } ?: "custom|${template.name.trim().lowercase()}|${template.defaultTitle.trim().lowercase()}"

  // ---- Entity -> Firestore Map (no nulls, no `id`, no `is*` booleans) ----

  fun taskToMap(entity: StudyTaskEntity, userId: String, deviceId: String, deviceName: String): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, entity.updatedAtMillis, deviceId, deviceName)
      put("title", entity.title.trim().take(300))
      if (entity.courseName.isNotBlank()) put("courseName", entity.courseName.trim().take(200))
      put("categoryKey", entity.categoryKey.trim().ifEmpty { TaskCategory.KEY_OTHER }.take(100))
      put("priority", entity.priority.name)
      if (entity.notes.isNotEmpty()) put("notes", entity.notes.take(20000))
      put("startTimeMillis", entity.startTimeMillis.coerceAtLeast(0L))
      put("dueTimeMillis", entity.dueTimeMillis.coerceAtLeast(0L))
      put("completed", entity.isCompleted)
      put("syncEnabled", entity.syncEnabled)
      entity.reminderMinutesBefore?.let { put("reminderMinutesBefore", it.coerceIn(0, 10080)) }
      put("recurrenceRule", entity.recurrenceRule.name)
      put("estimatedPomodoros", entity.estimatedPomodoros.coerceIn(0, 99))
      put("deleted", entity.isDeleted)
    }

  fun categoryToMap(entity: TaskCategoryEntity, userId: String, deviceId: String, deviceName: String): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, entity.updatedAtMillis, deviceId, deviceName)
      put("categoryKey", entity.categoryKey.trim().take(100).ifEmpty { TaskCategory.KEY_OTHER })
      put("name", entity.name.trim().take(60).ifEmpty { TaskCategory.OTHER.label })
      put("colorHex", entity.colorHex)
      put("sortOrder", entity.sortOrder.coerceIn(0, 10000))
      put("systemFallback", entity.isSystemFallback)
      put("createdAtMillis", entity.createdAtMillis.coerceAtLeast(0L))
      put("deleted", entity.isDeleted)
    }

  fun templateToMap(entity: TaskTemplateEntity, userId: String, deviceId: String, deviceName: String): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, entity.updatedAtMillis, deviceId, deviceName)
      entity.templateKey?.takeIf { it.isNotBlank() }?.let { put("templateKey", it.take(100)) }
      put("name", entity.name.trim().take(120).ifEmpty { "未命名範本" })
      if (entity.description.isNotBlank()) put("description", entity.description.trim().take(500))
      put("defaultTitle", entity.defaultTitle.trim().take(300))
      if (entity.courseName.isNotBlank()) put("courseName", entity.courseName.trim().take(200))
      put("categoryKey", entity.categoryKey.trim().ifEmpty { TaskCategory.KEY_OTHER }.take(100))
      put("priority", entity.priority.name)
      put("recurrenceRule", entity.recurrenceRule.name)
      put("estimatedPomodoros", entity.estimatedPomodoros.coerceIn(0, 99))
      put("defaultDurationMinutes", entity.defaultDurationMinutes.coerceIn(1, 1440))
      if (entity.notes.isNotEmpty()) put("notes", entity.notes.take(20000))
      put("builtIn", entity.isBuiltIn)
      put("createdAtMillis", entity.createdAtMillis.coerceAtLeast(0L))
      put("deleted", entity.isDeleted)
    }

  fun courseToMap(entity: CourseScheduleEntity, userId: String, deviceId: String, deviceName: String): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, entity.updatedAtMillis, deviceId, deviceName)
      put("courseName", entity.courseName.trim().take(200).ifEmpty { "未命名課程" })
      put("semester", entity.semester.trim().take(40).ifEmpty { "114-2" })
      put("dayOfWeek", entity.dayOfWeek.coerceIn(1, 7))
      put("startMinuteOfDay", entity.startMinuteOfDay.coerceIn(0, 1440))
      put("endMinuteOfDay", entity.endMinuteOfDay.coerceIn(0, 1440))
      if (entity.classroom.isNotBlank()) put("classroom", entity.classroom.trim().take(120))
      if (entity.instructor.isNotBlank()) put("instructor", entity.instructor.trim().take(120))
      put("colorIndex", entity.colorIndex.coerceIn(0, 32))
      put("createdAtMillis", entity.createdAtMillis.coerceAtLeast(0L))
      put("credits", entity.credits.toDouble().coerceIn(0.0, 30.0))
      put("absenceCount", entity.absenceCount.coerceIn(0, 200))
      put("maxAbsenceLimit", entity.maxAbsenceLimit.coerceIn(0, 200))
      if (entity.targetScore.isNotBlank()) put("targetScore", entity.targetScore.trim().take(40))
      put("deleted", entity.isDeleted)
    }

  fun sessionToMap(entity: PomodoroSessionEntity, userId: String, deviceId: String, deviceName: String): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, entity.updatedAtMillis, deviceId, deviceName)
      entity.taskSyncId?.takeIf { it.isNotBlank() }?.let { put("taskSyncId", it.take(128)) }
      entity.taskTitleSnapshot?.takeIf { it.isNotBlank() }?.let { put("taskTitleSnapshot", it.take(300)) }
      put("mode", entity.mode.name)
      put("durationMinutes", entity.durationMinutes.coerceIn(0, 600))
      put("actualElapsedSeconds", entity.actualElapsedSeconds.coerceIn(0, 86400))
      put("deviationSeconds", entity.deviationSeconds.coerceIn(-86400, 86400))
      put("completedAtMillis", entity.completedAtMillis.coerceAtLeast(0L))
      put("dateKey", dateKeyOrFallback(entity.dateKey, entity.completedAtMillis))
      put("deleted", entity.isDeleted)
    }

  fun distractionToMap(entity: DistractionLogEntity, userId: String, deviceId: String, deviceName: String): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, entity.updatedAtMillis, deviceId, deviceName)
      put("timestampMillis", entity.timestampMillis.coerceAtLeast(0L))
      put("dateKey", dateKeyOrFallback(entity.dateKey, entity.timestampMillis))
      put("hourOfDay", entity.hourOfDay.coerceIn(0, 23))
      put("reason", entity.reason.name)
      if (entity.note.isNotBlank()) put("note", entity.note.trim().take(1000))
      entity.taskSyncId?.takeIf { it.isNotBlank() }?.let { put("taskSyncId", it.take(128)) }
      entity.taskTitleSnapshot?.takeIf { it.isNotBlank() }?.let { put("taskTitleSnapshot", it.take(300)) }
      if (entity.courseName.isNotBlank()) put("courseName", entity.courseName.trim().take(200))
      put("deleted", entity.isDeleted)
    }

  fun settingsToMap(
    payload: CloudSettingsSyncPayload,
    updatedAtMillis: Long,
    userId: String,
    deviceId: String,
    deviceName: String,
  ): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      putMeta(userId, updatedAtMillis, deviceId, deviceName)
      put("conflictStrategy", payload.conflictStrategy.name)
      put("pomodoroFocusMinutes", payload.pomodoroFocusMinutes.coerceIn(1, 180))
      put("pomodoroShortBreakMinutes", payload.pomodoroShortBreakMinutes.coerceIn(1, 60))
      put("pomodoroLongBreakMinutes", payload.pomodoroLongBreakMinutes.coerceIn(1, 90))
      put("dailyFocusGoalMinutes", payload.dailyFocusGoalMinutes.coerceIn(10, 720))
      put("weeklyFocusGoalMinutes", payload.weeklyFocusGoalMinutes.coerceIn(30, 5040))
      payload.defaultReminderMinutesBefore?.let { put("defaultReminderMinutesBefore", it.coerceIn(0, 10080)) }
      put("savedSemesters", payload.savedSemesters.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted().take(50))
      put("themeMode", payload.themeMode.name)
      put("themePalette", payload.themePalette.name)
      put("dynamicColorEnabled", payload.dynamicColorEnabled)
      put("pomodoroAutoLongBreakCycle", payload.pomodoroAutoLongBreakCycle)
      put("pomodoroSessionsBeforeLongBreak", payload.pomodoroSessionsBeforeLongBreak.coerceIn(2, 8))
      put("pomodoroWhiteNoiseMode", payload.pomodoroWhiteNoiseMode.take(30).ifBlank { "OFF" })
      put("pomodoroWhiteNoiseVolume", payload.pomodoroWhiteNoiseVolume.toDouble().coerceIn(0.0, 1.0))
      put("pomodoroDndReminderEnabled", payload.pomodoroDndReminderEnabled)
      payload.semesterStartDateMillis?.takeIf { it >= 0L }?.let { put("semesterStartDateMillis", it) }
      put("hasCompletedOnboarding", payload.hasCompletedOnboarding)
      put("pomodoroKeepScreenOn", payload.pomodoroKeepScreenOn)
      put("pomodoroStrictFocusEnabled", payload.pomodoroStrictFocusEnabled)
    }

  fun activePomodoroToMap(
    state: RemotePomodoroSyncState,
    userId: String,
    deviceId: String,
    deviceName: String,
  ): Map<String, Any> =
    linkedMapOf<String, Any>().apply {
      val updatedAt = if (state.updatedAtMillis > 0L) state.updatedAtMillis else platformCurrentTimeMillis()
      putMeta(userId, updatedAt, deviceId, deviceName)
      put("status", state.status.takeIf { it in setOf("IDLE", "RUNNING", "PAUSED") } ?: "IDLE")
      put("mode", state.mode.name)
      put("targetEpochMillis", state.targetEpochMillis.coerceAtLeast(0L))
      put("remainingSeconds", state.remainingSeconds.coerceIn(-86400, 86400))
      put("totalSeconds", state.totalSeconds.coerceIn(0, 86400))
      put("elapsedSeconds", state.elapsedSeconds.coerceIn(0, 86400))
      put("overtime", state.overtime)
      put("ended", state.ended)
      state.boundTaskSyncId?.takeIf { it.isNotBlank() }?.let { put("boundTaskSyncId", it.take(128)) }
      state.boundTaskTitle?.takeIf { it.isNotBlank() }?.let { put("boundTaskTitle", it.take(300)) }
    }

  // ---- Firestore Map -> Room Entity ----

  fun mapToTask(doc: CloudDocument, existingLocal: StudyTaskEntity? = null): StudyTaskEntity {
    val d = doc.data
    val now = platformCurrentTimeMillis()
    val entity =
      StudyTaskEntity(
        id = existingLocal?.id ?: 0L,
        title = d.str("title"),
        courseName = d.str("courseName"),
        categoryKey = d.str("categoryKey", TaskCategory.KEY_OTHER).ifBlank { TaskCategory.KEY_OTHER },
        priority = runCatching { TaskPriority.valueOf(d.str("priority")) }.getOrDefault(TaskPriority.MEDIUM),
        notes = d.str("notes"),
        startTimeMillis = d.longVal("startTimeMillis", now),
        dueTimeMillis = d.longVal("dueTimeMillis", now),
        isCompleted = d.boolVal("completed", false),
        calendarEventId = existingLocal?.calendarEventId,
        syncEnabled = d.boolVal("syncEnabled", true),
        isDeleted = d.boolVal("deleted", false),
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
        lastSyncedAtMillis = existingLocal?.lastSyncedAtMillis,
        lastSyncedHash = existingLocal?.lastSyncedHash,
        reminderMinutesBefore = d.optInt("reminderMinutesBefore"),
        recurrenceRule = runCatching { TaskRecurrence.valueOf(d.str("recurrenceRule")) }.getOrDefault(TaskRecurrence.NONE),
        estimatedPomodoros = d.optInt("estimatedPomodoros") ?: 0,
        syncId = doc.syncId,
        syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
        lastUpdatedByDevice = d.str("updatedByDeviceName").ifBlank { d.str("updatedByDeviceId") },
      )
    return entity.copy(lastCloudSyncedHash = hashTask(entity))
  }

  fun mapToCategory(doc: CloudDocument, existingLocal: TaskCategoryEntity? = null): TaskCategoryEntity {
    val d = doc.data
    val entity =
      TaskCategoryEntity(
        id = existingLocal?.id ?: 0L,
        categoryKey = d.str("categoryKey", TaskCategory.KEY_OTHER),
        name = d.str("name", TaskCategory.OTHER.label),
        colorHex = d.longVal("colorHex", TaskCategory.OTHER.defaultColorHex),
        sortOrder = d.optInt("sortOrder") ?: 0,
        isSystemFallback = d.boolVal("systemFallback", false),
        createdAtMillis = d.longVal("createdAtMillis", doc.updatedAtMillis),
        syncId = doc.syncId,
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
        isDeleted = d.boolVal("deleted", false),
        syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
        lastUpdatedByDevice = d.str("updatedByDeviceName").ifBlank { d.str("updatedByDeviceId") },
      )
    return entity.copy(lastCloudSyncedHash = hashCategory(entity))
  }

  fun mapToTemplate(doc: CloudDocument, existingLocal: TaskTemplateEntity? = null): TaskTemplateEntity {
    val d = doc.data
    val entity =
      TaskTemplateEntity(
        id = existingLocal?.id ?: 0L,
        templateKey = d.optStr("templateKey"),
        name = d.str("name"),
        description = d.str("description"),
        defaultTitle = d.str("defaultTitle"),
        courseName = d.str("courseName"),
        categoryKey = d.str("categoryKey", TaskCategory.KEY_OTHER),
        priority = runCatching { TaskPriority.valueOf(d.str("priority")) }.getOrDefault(TaskPriority.MEDIUM),
        recurrenceRule = runCatching { TaskRecurrence.valueOf(d.str("recurrenceRule")) }.getOrDefault(TaskRecurrence.NONE),
        estimatedPomodoros = d.optInt("estimatedPomodoros") ?: 2,
        defaultDurationMinutes = (d.optInt("defaultDurationMinutes") ?: 90).coerceIn(1, 1440),
        notes = d.str("notes"),
        isBuiltIn = d.boolVal("builtIn", false),
        createdAtMillis = d.longVal("createdAtMillis", doc.updatedAtMillis),
        syncId = doc.syncId,
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
        isDeleted = d.boolVal("deleted", false),
        syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
        lastUpdatedByDevice = d.str("updatedByDeviceName").ifBlank { d.str("updatedByDeviceId") },
      )
    return entity.copy(lastCloudSyncedHash = hashTemplate(entity))
  }

  fun mapToCourse(doc: CloudDocument, existingLocal: CourseScheduleEntity? = null): CourseScheduleEntity {
    val d = doc.data
    val entity =
      CourseScheduleEntity(
        id = existingLocal?.id ?: 0L,
        courseName = d.str("courseName"),
        semester = d.str("semester", "114-2"),
        dayOfWeek = (d.optInt("dayOfWeek") ?: 1).coerceIn(1, 7),
        startMinuteOfDay = (d.optInt("startMinuteOfDay") ?: 540).coerceIn(0, 1440),
        endMinuteOfDay = (d.optInt("endMinuteOfDay") ?: 660).coerceIn(0, 1440),
        classroom = d.str("classroom"),
        instructor = d.str("instructor"),
        colorIndex = (d.optInt("colorIndex") ?: 0).coerceIn(0, 32),
        createdAtMillis = d.longVal("createdAtMillis", doc.updatedAtMillis),
        credits = d.doubleVal("credits", 0.0).toFloat().coerceIn(0f, 30f),
        absenceCount = (d.optInt("absenceCount") ?: 0).coerceIn(0, 200),
        maxAbsenceLimit = (d.optInt("maxAbsenceLimit") ?: 0).coerceIn(0, 200),
        targetScore = d.str("targetScore"),
        syncId = doc.syncId,
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
        isDeleted = d.boolVal("deleted", false),
        syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
        lastUpdatedByDevice = d.str("updatedByDeviceName").ifBlank { d.str("updatedByDeviceId") },
      )
    return entity.copy(lastCloudSyncedHash = hashCourse(entity))
  }

  fun mapToSession(
    doc: CloudDocument,
    existingLocal: PomodoroSessionEntity? = null,
    resolvedTaskId: Long? = null,
  ): PomodoroSessionEntity {
    val d = doc.data
    val completedAt = d.longVal("completedAtMillis", doc.updatedAtMillis)
    val entity =
      PomodoroSessionEntity(
        id = existingLocal?.id ?: 0L,
        taskId = resolvedTaskId ?: existingLocal?.taskId,
        taskTitleSnapshot = d.optStr("taskTitleSnapshot"),
        mode = runCatching { PomodoroMode.valueOf(d.str("mode")) }.getOrDefault(PomodoroMode.FOCUS),
        durationMinutes = (d.optInt("durationMinutes") ?: 25).coerceIn(0, 600),
        actualElapsedSeconds = (d.optInt("actualElapsedSeconds") ?: 0).coerceIn(0, 86400),
        deviationSeconds = (d.optInt("deviationSeconds") ?: 0).coerceIn(-86400, 86400),
        completedAtMillis = completedAt,
        dateKey = dateKeyOrFallback(d.str("dateKey"), completedAt),
        syncId = doc.syncId,
        taskSyncId = d.optStr("taskSyncId"),
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
        isDeleted = d.boolVal("deleted", false),
        syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
        lastUpdatedByDevice = d.str("updatedByDeviceName").ifBlank { d.str("updatedByDeviceId") },
      )
    return entity.copy(lastCloudSyncedHash = hashSession(entity))
  }

  fun mapToDistraction(
    doc: CloudDocument,
    existingLocal: DistractionLogEntity? = null,
    resolvedTaskId: Long? = null,
  ): DistractionLogEntity {
    val d = doc.data
    val ts = d.longVal("timestampMillis", doc.updatedAtMillis)
    val entity =
      DistractionLogEntity(
        id = existingLocal?.id ?: 0L,
        timestampMillis = ts,
        dateKey = dateKeyOrFallback(d.str("dateKey"), ts),
        hourOfDay = (d.optInt("hourOfDay") ?: 12).coerceIn(0, 23),
        reason = runCatching { DistractionReason.valueOf(d.str("reason")) }.getOrDefault(DistractionReason.PHONE),
        note = d.str("note"),
        taskId = resolvedTaskId ?: existingLocal?.taskId,
        taskTitleSnapshot = d.optStr("taskTitleSnapshot"),
        courseName = d.str("courseName"),
        syncId = doc.syncId,
        taskSyncId = d.optStr("taskSyncId"),
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
        isDeleted = d.boolVal("deleted", false),
        syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
        lastUpdatedByDevice = d.str("updatedByDeviceName").ifBlank { d.str("updatedByDeviceId") },
      )
    return entity.copy(lastCloudSyncedHash = hashDistraction(entity))
  }

  fun mapToSettings(doc: CloudDocument, fallback: SyncPreferencesState): Pair<CloudSettingsSyncPayload, Long> {
    val d = doc.data
    val payload =
      CloudSettingsSyncPayload(
        conflictStrategy = runCatching { ConflictStrategy.valueOf(d.str("conflictStrategy")) }.getOrDefault(fallback.conflictStrategy),
        pomodoroFocusMinutes = (d.optInt("pomodoroFocusMinutes") ?: fallback.pomodoroFocusMinutes).coerceIn(1, 180),
        pomodoroShortBreakMinutes = (d.optInt("pomodoroShortBreakMinutes") ?: fallback.pomodoroShortBreakMinutes).coerceIn(1, 60),
        pomodoroLongBreakMinutes = (d.optInt("pomodoroLongBreakMinutes") ?: fallback.pomodoroLongBreakMinutes).coerceIn(1, 90),
        dailyFocusGoalMinutes = (d.optInt("dailyFocusGoalMinutes") ?: fallback.dailyFocusGoalMinutes).coerceIn(10, 720),
        weeklyFocusGoalMinutes = (d.optInt("weeklyFocusGoalMinutes") ?: fallback.weeklyFocusGoalMinutes).coerceIn(30, 5040),
        defaultReminderMinutesBefore =
          if (d.containsKey("defaultReminderMinutesBefore")) d.optInt("defaultReminderMinutesBefore")?.coerceIn(0, 10080)
          else fallback.defaultReminderMinutesBefore,
        savedSemesters = d.stringList("savedSemesters").toSet().ifEmpty { fallback.savedSemesters },
        themeMode = runCatching { AppThemeMode.valueOf(d.str("themeMode")) }.getOrDefault(fallback.themeMode),
        themePalette = runCatching { AppThemePalette.valueOf(d.str("themePalette")) }.getOrDefault(fallback.themePalette),
        dynamicColorEnabled = if (d.containsKey("dynamicColorEnabled")) d.boolVal("dynamicColorEnabled", true) else fallback.dynamicColorEnabled,
        pomodoroAutoLongBreakCycle = if (d.containsKey("pomodoroAutoLongBreakCycle")) d.boolVal("pomodoroAutoLongBreakCycle", true) else fallback.pomodoroAutoLongBreakCycle,
        pomodoroSessionsBeforeLongBreak = (d.optInt("pomodoroSessionsBeforeLongBreak") ?: fallback.pomodoroSessionsBeforeLongBreak).coerceIn(2, 8),
        pomodoroWhiteNoiseMode = d.optStr("pomodoroWhiteNoiseMode") ?: fallback.pomodoroWhiteNoiseMode,
        pomodoroWhiteNoiseVolume = if (d.containsKey("pomodoroWhiteNoiseVolume")) d.doubleVal("pomodoroWhiteNoiseVolume", fallback.pomodoroWhiteNoiseVolume.toDouble()).toFloat().coerceIn(0f, 1f) else fallback.pomodoroWhiteNoiseVolume,
        pomodoroDndReminderEnabled = if (d.containsKey("pomodoroDndReminderEnabled")) d.boolVal("pomodoroDndReminderEnabled", false) else fallback.pomodoroDndReminderEnabled,
        semesterStartDateMillis = if (d.containsKey("semesterStartDateMillis")) d.optLong("semesterStartDateMillis")?.takeIf { it > 0L } else fallback.semesterStartDateMillis,
        hasCompletedOnboarding = if (d.containsKey("hasCompletedOnboarding")) d.boolVal("hasCompletedOnboarding", false) else fallback.hasCompletedOnboarding,
        pomodoroKeepScreenOn = if (d.containsKey("pomodoroKeepScreenOn")) d.boolVal("pomodoroKeepScreenOn", true) else fallback.pomodoroKeepScreenOn,
        pomodoroStrictFocusEnabled = if (d.containsKey("pomodoroStrictFocusEnabled")) d.boolVal("pomodoroStrictFocusEnabled", false) else fallback.pomodoroStrictFocusEnabled,
      )
    return payload to d.longVal("updatedAtMillis", doc.updatedAtMillis)
  }

  fun mapToActivePomodoro(doc: CloudDocument): Pair<RemotePomodoroSyncState, String> {
    val d = doc.data
    val state =
      RemotePomodoroSyncState(
        status = d.str("status", "IDLE").takeIf { it in setOf("IDLE", "RUNNING", "PAUSED") } ?: "IDLE",
        mode = runCatching { PomodoroMode.valueOf(d.str("mode")) }.getOrDefault(PomodoroMode.FOCUS),
        targetEpochMillis = d.longVal("targetEpochMillis", 0L).coerceAtLeast(0L),
        remainingSeconds = (d.optInt("remainingSeconds") ?: 0).coerceIn(-86400, 86400),
        totalSeconds = (d.optInt("totalSeconds") ?: 0).coerceIn(0, 86400),
        elapsedSeconds = (d.optInt("elapsedSeconds") ?: 0).coerceIn(0, 86400),
        overtime = d.boolVal("overtime", false),
        ended = d.boolVal("ended", false),
        boundTaskSyncId = d.optStr("boundTaskSyncId"),
        boundTaskTitle = d.optStr("boundTaskTitle"),
        updatedAtMillis = d.longVal("updatedAtMillis", doc.updatedAtMillis),
      )
    val deviceId = d.str("updatedByDeviceId")
    return state to deviceId
  }

  // ---- JSON Snapshot Serialization for SyncConflictEntity ----

  fun taskToJson(e: StudyTaskEntity): String =
    JSONObject().apply {
      put("syncId", e.syncId)
      put("title", e.title)
      put("courseName", e.courseName)
      put("categoryKey", e.categoryKey)
      put("priority", e.priority.name)
      put("notes", e.notes)
      put("startTimeMillis", e.startTimeMillis)
      put("dueTimeMillis", e.dueTimeMillis)
      put("completed", e.isCompleted)
      put("syncEnabled", e.syncEnabled)
      e.reminderMinutesBefore?.let { put("reminderMinutesBefore", it) }
      put("recurrenceRule", e.recurrenceRule.name)
      put("estimatedPomodoros", e.estimatedPomodoros)
      put("deleted", e.isDeleted)
      put("updatedAtMillis", e.updatedAtMillis)
      put("lastUpdatedByDevice", e.lastUpdatedByDevice)
    }.toString()

  fun taskFromJson(json: String, existingLocal: StudyTaskEntity? = null): StudyTaskEntity {
    val o = JSONObject(json)
    return StudyTaskEntity(
      id = existingLocal?.id ?: 0L,
      syncId = o.optString("syncId", existingLocal?.syncId ?: SyncConstants.newSyncId()),
      title = o.optString("title", ""),
      courseName = o.optString("courseName", ""),
      categoryKey = o.optString("categoryKey", TaskCategory.KEY_OTHER),
      priority = runCatching { TaskPriority.valueOf(o.optString("priority")) }.getOrDefault(TaskPriority.MEDIUM),
      notes = o.optString("notes", ""),
      startTimeMillis = o.optLong("startTimeMillis", 0L),
      dueTimeMillis = o.optLong("dueTimeMillis", 0L),
      isCompleted = o.optBoolean("completed", false),
      calendarEventId = existingLocal?.calendarEventId,
      syncEnabled = o.optBoolean("syncEnabled", true),
      isDeleted = o.optBoolean("deleted", false),
      updatedAtMillis = o.optLong("updatedAtMillis", platformCurrentTimeMillis()),
      reminderMinutesBefore = if (o.has("reminderMinutesBefore") && !o.isNull("reminderMinutesBefore")) o.optInt("reminderMinutesBefore") else null,
      recurrenceRule = runCatching { TaskRecurrence.valueOf(o.optString("recurrenceRule")) }.getOrDefault(TaskRecurrence.NONE),
      estimatedPomodoros = o.optInt("estimatedPomodoros", 0),
      syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
      lastUpdatedByDevice = o.optString("lastUpdatedByDevice", ""),
    )
  }

  fun categoryToJson(e: TaskCategoryEntity): String =
    JSONObject().apply {
      put("syncId", e.syncId)
      put("categoryKey", e.categoryKey)
      put("name", e.name)
      put("colorHex", e.colorHex)
      put("sortOrder", e.sortOrder)
      put("systemFallback", e.isSystemFallback)
      put("createdAtMillis", e.createdAtMillis)
      put("deleted", e.isDeleted)
      put("updatedAtMillis", e.updatedAtMillis)
      put("lastUpdatedByDevice", e.lastUpdatedByDevice)
    }.toString()

  fun categoryFromJson(json: String, existingLocal: TaskCategoryEntity? = null): TaskCategoryEntity {
    val o = JSONObject(json)
    return TaskCategoryEntity(
      id = existingLocal?.id ?: 0L,
      syncId = o.optString("syncId", existingLocal?.syncId ?: SyncConstants.newSyncId()),
      categoryKey = o.optString("categoryKey", TaskCategory.KEY_OTHER),
      name = o.optString("name", TaskCategory.OTHER.label),
      colorHex = o.optLong("colorHex", TaskCategory.OTHER.defaultColorHex),
      sortOrder = o.optInt("sortOrder", 0),
      isSystemFallback = o.optBoolean("systemFallback", false),
      createdAtMillis = o.optLong("createdAtMillis", platformCurrentTimeMillis()),
      isDeleted = o.optBoolean("deleted", false),
      updatedAtMillis = o.optLong("updatedAtMillis", platformCurrentTimeMillis()),
      syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
      lastUpdatedByDevice = o.optString("lastUpdatedByDevice", ""),
    )
  }

  fun templateToJson(e: TaskTemplateEntity): String =
    JSONObject().apply {
      put("syncId", e.syncId)
      e.templateKey?.let { put("templateKey", it) }
      put("name", e.name)
      put("description", e.description)
      put("defaultTitle", e.defaultTitle)
      put("courseName", e.courseName)
      put("categoryKey", e.categoryKey)
      put("priority", e.priority.name)
      put("recurrenceRule", e.recurrenceRule.name)
      put("estimatedPomodoros", e.estimatedPomodoros)
      put("defaultDurationMinutes", e.defaultDurationMinutes)
      put("notes", e.notes)
      put("builtIn", e.isBuiltIn)
      put("createdAtMillis", e.createdAtMillis)
      put("deleted", e.isDeleted)
      put("updatedAtMillis", e.updatedAtMillis)
      put("lastUpdatedByDevice", e.lastUpdatedByDevice)
    }.toString()

  fun templateFromJson(json: String, existingLocal: TaskTemplateEntity? = null): TaskTemplateEntity {
    val o = JSONObject(json)
    return TaskTemplateEntity(
      id = existingLocal?.id ?: 0L,
      syncId = o.optString("syncId", existingLocal?.syncId ?: SyncConstants.newSyncId()),
      templateKey = if (o.has("templateKey") && !o.isNull("templateKey")) o.optString("templateKey") else null,
      name = o.optString("name", ""),
      description = o.optString("description", ""),
      defaultTitle = o.optString("defaultTitle", ""),
      courseName = o.optString("courseName", ""),
      categoryKey = o.optString("categoryKey", TaskCategory.KEY_OTHER),
      priority = runCatching { TaskPriority.valueOf(o.optString("priority")) }.getOrDefault(TaskPriority.MEDIUM),
      recurrenceRule = runCatching { TaskRecurrence.valueOf(o.optString("recurrenceRule")) }.getOrDefault(TaskRecurrence.NONE),
      estimatedPomodoros = o.optInt("estimatedPomodoros", 2),
      defaultDurationMinutes = o.optInt("defaultDurationMinutes", 90),
      notes = o.optString("notes", ""),
      isBuiltIn = o.optBoolean("builtIn", false),
      createdAtMillis = o.optLong("createdAtMillis", platformCurrentTimeMillis()),
      isDeleted = o.optBoolean("deleted", false),
      updatedAtMillis = o.optLong("updatedAtMillis", platformCurrentTimeMillis()),
      syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
      lastUpdatedByDevice = o.optString("lastUpdatedByDevice", ""),
    )
  }

  fun courseToJson(e: CourseScheduleEntity): String =
    JSONObject().apply {
      put("syncId", e.syncId)
      put("courseName", e.courseName)
      put("semester", e.semester)
      put("dayOfWeek", e.dayOfWeek)
      put("startMinuteOfDay", e.startMinuteOfDay)
      put("endMinuteOfDay", e.endMinuteOfDay)
      put("classroom", e.classroom)
      put("instructor", e.instructor)
      put("colorIndex", e.colorIndex)
      put("createdAtMillis", e.createdAtMillis)
      put("credits", e.credits.toDouble())
      put("absenceCount", e.absenceCount)
      put("maxAbsenceLimit", e.maxAbsenceLimit)
      put("targetScore", e.targetScore)
      put("deleted", e.isDeleted)
      put("updatedAtMillis", e.updatedAtMillis)
      put("lastUpdatedByDevice", e.lastUpdatedByDevice)
    }.toString()

  fun courseFromJson(json: String, existingLocal: CourseScheduleEntity? = null): CourseScheduleEntity {
    val o = JSONObject(json)
    return CourseScheduleEntity(
      id = existingLocal?.id ?: 0L,
      syncId = o.optString("syncId", existingLocal?.syncId ?: SyncConstants.newSyncId()),
      courseName = o.optString("courseName", ""),
      semester = o.optString("semester", "114-2"),
      dayOfWeek = o.optInt("dayOfWeek", 1).coerceIn(1, 7),
      startMinuteOfDay = o.optInt("startMinuteOfDay", 540).coerceIn(0, 1440),
      endMinuteOfDay = o.optInt("endMinuteOfDay", 660).coerceIn(0, 1440),
      classroom = o.optString("classroom", ""),
      instructor = o.optString("instructor", ""),
      colorIndex = o.optInt("colorIndex", 0),
      createdAtMillis = o.optLong("createdAtMillis", platformCurrentTimeMillis()),
      credits = o.optDouble("credits", 0.0).toFloat(),
      absenceCount = o.optInt("absenceCount", 0),
      maxAbsenceLimit = o.optInt("maxAbsenceLimit", 0),
      targetScore = o.optString("targetScore", ""),
      isDeleted = o.optBoolean("deleted", false),
      updatedAtMillis = o.optLong("updatedAtMillis", platformCurrentTimeMillis()),
      syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
      lastUpdatedByDevice = o.optString("lastUpdatedByDevice", ""),
    )
  }

  fun sessionToJson(e: PomodoroSessionEntity): String =
    JSONObject().apply {
      put("syncId", e.syncId)
      e.taskSyncId?.let { put("taskSyncId", it) }
      e.taskTitleSnapshot?.let { put("taskTitleSnapshot", it) }
      put("mode", e.mode.name)
      put("durationMinutes", e.durationMinutes)
      put("actualElapsedSeconds", e.actualElapsedSeconds)
      put("deviationSeconds", e.deviationSeconds)
      put("completedAtMillis", e.completedAtMillis)
      put("dateKey", e.dateKey)
      put("deleted", e.isDeleted)
      put("updatedAtMillis", e.updatedAtMillis)
      put("lastUpdatedByDevice", e.lastUpdatedByDevice)
    }.toString()

  fun sessionFromJson(
    json: String,
    existingLocal: PomodoroSessionEntity? = null,
    resolvedTaskId: Long? = null,
  ): PomodoroSessionEntity {
    val o = JSONObject(json)
    return PomodoroSessionEntity(
      id = existingLocal?.id ?: 0L,
      syncId = o.optString("syncId", existingLocal?.syncId ?: SyncConstants.newSyncId()),
      taskId = resolvedTaskId ?: existingLocal?.taskId,
      taskSyncId = if (o.has("taskSyncId") && !o.isNull("taskSyncId")) o.optString("taskSyncId") else null,
      taskTitleSnapshot = if (o.has("taskTitleSnapshot") && !o.isNull("taskTitleSnapshot")) o.optString("taskTitleSnapshot") else null,
      mode = runCatching { PomodoroMode.valueOf(o.optString("mode")) }.getOrDefault(PomodoroMode.FOCUS),
      durationMinutes = o.optInt("durationMinutes", 25),
      actualElapsedSeconds = o.optInt("actualElapsedSeconds", 0),
      deviationSeconds = o.optInt("deviationSeconds", 0),
      completedAtMillis = o.optLong("completedAtMillis", platformCurrentTimeMillis()),
      dateKey = o.optString("dateKey", ""),
      isDeleted = o.optBoolean("deleted", false),
      updatedAtMillis = o.optLong("updatedAtMillis", platformCurrentTimeMillis()),
      syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
      lastUpdatedByDevice = o.optString("lastUpdatedByDevice", ""),
    )
  }

  fun distractionToJson(e: DistractionLogEntity): String =
    JSONObject().apply {
      put("syncId", e.syncId)
      put("timestampMillis", e.timestampMillis)
      put("dateKey", e.dateKey)
      put("hourOfDay", e.hourOfDay)
      put("reason", e.reason.name)
      put("note", e.note)
      e.taskSyncId?.let { put("taskSyncId", it) }
      e.taskTitleSnapshot?.let { put("taskTitleSnapshot", it) }
      put("courseName", e.courseName)
      put("deleted", e.isDeleted)
      put("updatedAtMillis", e.updatedAtMillis)
      put("lastUpdatedByDevice", e.lastUpdatedByDevice)
    }.toString()

  fun distractionFromJson(
    json: String,
    existingLocal: DistractionLogEntity? = null,
    resolvedTaskId: Long? = null,
  ): DistractionLogEntity {
    val o = JSONObject(json)
    return DistractionLogEntity(
      id = existingLocal?.id ?: 0L,
      syncId = o.optString("syncId", existingLocal?.syncId ?: SyncConstants.newSyncId()),
      timestampMillis = o.optLong("timestampMillis", platformCurrentTimeMillis()),
      dateKey = o.optString("dateKey", ""),
      hourOfDay = o.optInt("hourOfDay", 12),
      reason = runCatching { DistractionReason.valueOf(o.optString("reason")) }.getOrDefault(DistractionReason.PHONE),
      note = o.optString("note", ""),
      taskId = resolvedTaskId ?: existingLocal?.taskId,
      taskSyncId = if (o.has("taskSyncId") && !o.isNull("taskSyncId")) o.optString("taskSyncId") else null,
      taskTitleSnapshot = if (o.has("taskTitleSnapshot") && !o.isNull("taskTitleSnapshot")) o.optString("taskTitleSnapshot") else null,
      courseName = o.optString("courseName", ""),
      isDeleted = o.optBoolean("deleted", false),
      updatedAtMillis = o.optLong("updatedAtMillis", platformCurrentTimeMillis()),
      syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
      lastUpdatedByDevice = o.optString("lastUpdatedByDevice", ""),
    )
  }

  fun settingsToJson(p: CloudSettingsSyncPayload): String =
    JSONObject().apply {
      put("conflictStrategy", p.conflictStrategy.name)
      put("pomodoroFocusMinutes", p.pomodoroFocusMinutes)
      put("pomodoroShortBreakMinutes", p.pomodoroShortBreakMinutes)
      put("pomodoroLongBreakMinutes", p.pomodoroLongBreakMinutes)
      put("dailyFocusGoalMinutes", p.dailyFocusGoalMinutes)
      put("weeklyFocusGoalMinutes", p.weeklyFocusGoalMinutes)
      p.defaultReminderMinutesBefore?.let { put("defaultReminderMinutesBefore", it) }
      put("savedSemesters", JSONArray(p.savedSemesters.sorted()))
      put("themeMode", p.themeMode.name)
      put("themePalette", p.themePalette.name)
      put("dynamicColorEnabled", p.dynamicColorEnabled)
      put("pomodoroAutoLongBreakCycle", p.pomodoroAutoLongBreakCycle)
      put("pomodoroSessionsBeforeLongBreak", p.pomodoroSessionsBeforeLongBreak)
      put("pomodoroWhiteNoiseMode", p.pomodoroWhiteNoiseMode)
      put("pomodoroWhiteNoiseVolume", p.pomodoroWhiteNoiseVolume.toDouble())
      put("pomodoroDndReminderEnabled", p.pomodoroDndReminderEnabled)
      p.semesterStartDateMillis?.let { put("semesterStartDateMillis", it) }
      put("hasCompletedOnboarding", p.hasCompletedOnboarding)
      put("pomodoroKeepScreenOn", p.pomodoroKeepScreenOn)
      put("pomodoroStrictFocusEnabled", p.pomodoroStrictFocusEnabled)
    }.toString()

  fun settingsFromJson(json: String, fallback: SyncPreferencesState): CloudSettingsSyncPayload {
    val o = JSONObject(json)
    val semesters = mutableSetOf<String>()
    val arr = o.optJSONArray("savedSemesters")
    if (arr != null) {
      for (i in 0 until arr.length()) {
        val s = arr.optString(i, "").trim()
        if (s.isNotEmpty()) semesters.add(s)
      }
    }
    return CloudSettingsSyncPayload(
      conflictStrategy = runCatching { ConflictStrategy.valueOf(o.optString("conflictStrategy")) }.getOrDefault(fallback.conflictStrategy),
      pomodoroFocusMinutes = o.optInt("pomodoroFocusMinutes", fallback.pomodoroFocusMinutes).coerceIn(1, 180),
      pomodoroShortBreakMinutes = o.optInt("pomodoroShortBreakMinutes", fallback.pomodoroShortBreakMinutes).coerceIn(1, 60),
      pomodoroLongBreakMinutes = o.optInt("pomodoroLongBreakMinutes", fallback.pomodoroLongBreakMinutes).coerceIn(1, 90),
      dailyFocusGoalMinutes = o.optInt("dailyFocusGoalMinutes", fallback.dailyFocusGoalMinutes).coerceIn(10, 720),
      weeklyFocusGoalMinutes = o.optInt("weeklyFocusGoalMinutes", fallback.weeklyFocusGoalMinutes).coerceIn(30, 5040),
      defaultReminderMinutesBefore = if (o.has("defaultReminderMinutesBefore") && !o.isNull("defaultReminderMinutesBefore")) o.optInt("defaultReminderMinutesBefore") else null,
      savedSemesters = semesters.ifEmpty { fallback.savedSemesters },
      themeMode = runCatching { AppThemeMode.valueOf(o.optString("themeMode")) }.getOrDefault(fallback.themeMode),
      themePalette = runCatching { AppThemePalette.valueOf(o.optString("themePalette")) }.getOrDefault(fallback.themePalette),
      dynamicColorEnabled = o.optBoolean("dynamicColorEnabled", fallback.dynamicColorEnabled),
      pomodoroAutoLongBreakCycle = o.optBoolean("pomodoroAutoLongBreakCycle", fallback.pomodoroAutoLongBreakCycle),
      pomodoroSessionsBeforeLongBreak = o.optInt("pomodoroSessionsBeforeLongBreak", fallback.pomodoroSessionsBeforeLongBreak).coerceIn(2, 8),
      pomodoroWhiteNoiseMode = o.optString("pomodoroWhiteNoiseMode", fallback.pomodoroWhiteNoiseMode),
      pomodoroWhiteNoiseVolume = o.optDouble("pomodoroWhiteNoiseVolume", fallback.pomodoroWhiteNoiseVolume.toDouble()).toFloat().coerceIn(0f, 1f),
      pomodoroDndReminderEnabled = o.optBoolean("pomodoroDndReminderEnabled", fallback.pomodoroDndReminderEnabled),
      semesterStartDateMillis = if (o.has("semesterStartDateMillis") && !o.isNull("semesterStartDateMillis")) o.optLong("semesterStartDateMillis") else null,
      hasCompletedOnboarding = o.optBoolean("hasCompletedOnboarding", fallback.hasCompletedOnboarding),
      pomodoroKeepScreenOn = o.optBoolean("pomodoroKeepScreenOn", fallback.pomodoroKeepScreenOn),
      pomodoroStrictFocusEnabled = o.optBoolean("pomodoroStrictFocusEnabled", fallback.pomodoroStrictFocusEnabled),
    )
  }

  // ---- Diff Summary Builders (Traditional Chinese) ----

  fun diffTask(local: StudyTaskEntity, remote: StudyTaskEntity): String {
    if (local.isDeleted != remote.isDeleted) {
      return if (remote.isDeleted) "雲端已刪除，本機有修改" else "本機已刪除，雲端有修改"
    }
    return buildList {
      if (local.title != remote.title) add("標題")
      if (local.courseName != remote.courseName) add("課程")
      if (local.categoryKey != remote.categoryKey) add("分類")
      if (local.priority != remote.priority) add("優先級")
      if (local.isCompleted != remote.isCompleted) add("完成狀態")
      if (local.startTimeMillis != remote.startTimeMillis || local.dueTimeMillis != remote.dueTimeMillis) {
        add("時間 (${formatTimeShort(local.dueTimeMillis)} vs ${formatTimeShort(remote.dueTimeMillis)})")
      }
      if (local.notes != remote.notes) add("備註/清單")
      if (local.reminderMinutesBefore != remote.reminderMinutesBefore) add("提醒")
      if (local.recurrenceRule != remote.recurrenceRule) add("重複規則")
      if (local.estimatedPomodoros != remote.estimatedPomodoros) add("預估番茄數")
    }.joinToString("、").ifEmpty { "內容差異" }
  }

  fun diffCourse(local: CourseScheduleEntity, remote: CourseScheduleEntity): String {
    if (local.isDeleted != remote.isDeleted) {
      return if (remote.isDeleted) "雲端已刪除，本機有修改" else "本機已刪除，雲端有修改"
    }
    return buildList {
      if (local.courseName != remote.courseName) add("課程名稱")
      if (local.semester != remote.semester) add("學期")
      if (local.dayOfWeek != remote.dayOfWeek || local.startMinuteOfDay != remote.startMinuteOfDay || local.endMinuteOfDay != remote.endMinuteOfDay) add("上課時間")
      if (local.classroom != remote.classroom) add("教室")
      if (local.instructor != remote.instructor) add("教師")
      if (local.credits != remote.credits) add("學分 (${local.credits} vs ${remote.credits})")
      if (local.absenceCount != remote.absenceCount) add("缺席次數 (${local.absenceCount} vs ${remote.absenceCount})")
      if (local.maxAbsenceLimit != remote.maxAbsenceLimit) add("缺席上限")
      if (local.targetScore != remote.targetScore) add("目標成績")
    }.joinToString("、").ifEmpty { "內容差異" }
  }

  fun diffCategory(local: TaskCategoryEntity, remote: TaskCategoryEntity): String {
    if (local.isDeleted != remote.isDeleted) {
      return if (remote.isDeleted) "雲端已刪除，本機有修改" else "本機已刪除，雲端有修改"
    }
    return buildList {
      if (local.name != remote.name) add("名稱 (${local.name} vs ${remote.name})")
      if (local.colorHex != remote.colorHex) add("顏色")
      if (local.sortOrder != remote.sortOrder) add("排序")
    }.joinToString("、").ifEmpty { "內容差異" }
  }

  fun diffTemplate(local: TaskTemplateEntity, remote: TaskTemplateEntity): String {
    if (local.isDeleted != remote.isDeleted) {
      return if (remote.isDeleted) "雲端已刪除，本機有修改" else "本機已刪除，雲端有修改"
    }
    return buildList {
      if (local.name != remote.name) add("範本名稱")
      if (local.defaultTitle != remote.defaultTitle) add("預設標題")
      if (local.priority != remote.priority) add("優先級")
      if (local.notes != remote.notes) add("清單備註")
      if (local.defaultDurationMinutes != remote.defaultDurationMinutes) add("預設時長")
    }.joinToString("、").ifEmpty { "內容差異" }
  }

  fun diffSession(local: PomodoroSessionEntity, remote: PomodoroSessionEntity): String {
    if (local.isDeleted != remote.isDeleted) {
      return if (remote.isDeleted) "雲端已刪除，本機有修改" else "本機已刪除，雲端有修改"
    }
    return buildList {
      if (local.taskTitleSnapshot != remote.taskTitleSnapshot) add("綁定任務")
      if (local.durationMinutes != remote.durationMinutes) add("時長")
      if (local.actualElapsedSeconds != remote.actualElapsedSeconds) add("實際秒數")
    }.joinToString("、").ifEmpty { "內容差異" }
  }

  fun diffDistraction(local: DistractionLogEntity, remote: DistractionLogEntity): String {
    if (local.isDeleted != remote.isDeleted) {
      return if (remote.isDeleted) "雲端已刪除，本機有修改" else "本機已刪除，雲端有修改"
    }
    return buildList {
      if (local.reason != remote.reason) add("原因 (${local.reason.label} vs ${remote.reason.label})")
      if (local.note != remote.note) add("備註")
      if (local.courseName != remote.courseName) add("課程")
    }.joinToString("、").ifEmpty { "內容差異" }
  }

  fun diffSettings(local: CloudSettingsSyncPayload, remote: CloudSettingsSyncPayload): String =
    buildList {
      if (local.themeMode != remote.themeMode || local.themePalette != remote.themePalette || local.dynamicColorEnabled != remote.dynamicColorEnabled) add("外觀主題")
      if (local.pomodoroFocusMinutes != remote.pomodoroFocusMinutes || local.pomodoroShortBreakMinutes != remote.pomodoroShortBreakMinutes || local.pomodoroLongBreakMinutes != remote.pomodoroLongBreakMinutes) add("番茄鐘時長")
      if (local.dailyFocusGoalMinutes != remote.dailyFocusGoalMinutes || local.weeklyFocusGoalMinutes != remote.weeklyFocusGoalMinutes) add("專注目標")
      if (local.savedSemesters != remote.savedSemesters) add("學期清單")
      if (local.defaultReminderMinutesBefore != remote.defaultReminderMinutesBefore) add("預設提醒")
      if (local.pomodoroAutoLongBreakCycle != remote.pomodoroAutoLongBreakCycle || local.pomodoroSessionsBeforeLongBreak != remote.pomodoroSessionsBeforeLongBreak) add("長休息循環")
      if (local.pomodoroWhiteNoiseMode != remote.pomodoroWhiteNoiseMode || local.pomodoroWhiteNoiseVolume != remote.pomodoroWhiteNoiseVolume) add("白噪音設定")
      if (local.pomodoroKeepScreenOn != remote.pomodoroKeepScreenOn || local.pomodoroStrictFocusEnabled != remote.pomodoroStrictFocusEnabled || local.pomodoroDndReminderEnabled != remote.pomodoroDndReminderEnabled) add("專注模式選項")
    }.joinToString("、").ifEmpty { "偏好設定差異" }
}
