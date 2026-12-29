package com.example.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SyncPreferencesRepository(private val dataStore: DataStore<Preferences>) {
  private object Keys {
    val SELECTED_CALENDAR_ID = longPreferencesKey("selected_calendar_id")
    val SELECTED_CALENDAR_NAME = stringPreferencesKey("selected_calendar_name")
    val DEDICATED_CALENDAR_ID = longPreferencesKey("dedicated_calendar_id")
    val USE_DEDICATED_CALENDAR = booleanPreferencesKey("use_dedicated_calendar_for_new_tasks")
    val HIDDEN_CALENDAR_IDS = stringSetPreferencesKey("hidden_calendar_ids")
    val CONFLICT_STRATEGY = stringPreferencesKey("conflict_strategy")
    val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
    val AUTO_SYNC_INTERVAL_HOURS = intPreferencesKey("auto_sync_interval_hours")
    val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
    val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
    val POMODORO_FOCUS_MINUTES = intPreferencesKey("pomodoro_focus_minutes")
    val POMODORO_SHORT_BREAK_MINUTES = intPreferencesKey("pomodoro_short_break_minutes")
    val POMODORO_LONG_BREAK_MINUTES = intPreferencesKey("pomodoro_long_break_minutes")
    val DAILY_FOCUS_GOAL_MINUTES = intPreferencesKey("daily_focus_goal_minutes")
    val WEEKLY_FOCUS_GOAL_MINUTES = intPreferencesKey("weekly_focus_goal_minutes")
    val DEFAULT_REMINDER_MINUTES_BEFORE = intPreferencesKey("default_reminder_minutes_before")
    val SAVED_SEMESTERS = stringSetPreferencesKey("saved_semesters")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val THEME_PALETTE = stringPreferencesKey("theme_palette")
    val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
    val SCREEN_ORIENTATION_MODE = stringPreferencesKey("screen_orientation_mode")
    val POMODORO_AUTO_LONG_BREAK_CYCLE = booleanPreferencesKey("pomodoro_auto_long_break_cycle")
    val POMODORO_SESSIONS_BEFORE_LONG_BREAK = intPreferencesKey("pomodoro_sessions_before_long_break")
    val POMODORO_WHITE_NOISE_MODE = stringPreferencesKey("pomodoro_white_noise_mode")
    val POMODORO_WHITE_NOISE_VOLUME = floatPreferencesKey("pomodoro_white_noise_volume")
    val POMODORO_DND_REMINDER_ENABLED = booleanPreferencesKey("pomodoro_dnd_reminder_enabled")
    val SEMESTER_START_DATE_MILLIS = longPreferencesKey("semester_start_date_millis")
    val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
    val AUTO_BACKUP_INTERVAL_HOURS = intPreferencesKey("auto_backup_interval_hours")
    val AUTO_BACKUP_FOLDER_URI = stringPreferencesKey("auto_backup_folder_uri")
    val LAST_AUTO_BACKUP_TIMESTAMP = longPreferencesKey("last_auto_backup_timestamp")
    val LAST_AUTO_BACKUP_SUMMARY = stringPreferencesKey("last_auto_backup_summary")
    val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
    val POMODORO_KEEP_SCREEN_ON = booleanPreferencesKey("pomodoro_keep_screen_on")
    val POMODORO_STRICT_FOCUS_ENABLED = booleanPreferencesKey("pomodoro_strict_focus_enabled")
    val DESKTOP_ALWAYS_ON_TOP = booleanPreferencesKey("desktop_always_on_top")
    val DESKTOP_CLOSE_TO_TRAY = booleanPreferencesKey("desktop_close_to_tray")
    val CLOUD_DEVICE_ID = stringPreferencesKey("cloud_device_id")
    val CLOUD_DEVICE_NAME = stringPreferencesKey("cloud_device_name")
    val CLOUD_LAST_USER_ID = stringPreferencesKey("cloud_last_user_id")
    val CLOUD_LAST_SYNCED_AT_MILLIS = longPreferencesKey("cloud_last_synced_at_millis")
    val CLOUD_SETTINGS_UPDATED_AT_MILLIS = longPreferencesKey("cloud_settings_updated_at_millis")
    val CLOUD_SETTINGS_LAST_SYNCED_HASH = stringPreferencesKey("cloud_settings_last_synced_hash")
    val CLOUD_SETTINGS_DIRTY = booleanPreferencesKey("cloud_settings_dirty")
  }

  val preferencesFlow: Flow<SyncPreferencesState> =
    dataStore.data.map { prefs -> prefs.toSyncPreferencesState() }

  suspend fun getSnapshot(): SyncPreferencesState =
    dataStore.data.first().toSyncPreferencesState()

  suspend fun setSelectedCalendar(calendarId: Long?, calendarName: String) {
    dataStore.edit { prefs ->
      if (calendarId != null) {
        prefs[Keys.SELECTED_CALENDAR_ID] = calendarId
      } else {
        prefs.remove(Keys.SELECTED_CALENDAR_ID)
      }
      prefs[Keys.SELECTED_CALENDAR_NAME] = calendarName
    }
  }

  suspend fun setDedicatedCalendarId(calendarId: Long?) {
    dataStore.edit { prefs ->
      if (calendarId != null) {
        prefs[Keys.DEDICATED_CALENDAR_ID] = calendarId
      } else {
        prefs.remove(Keys.DEDICATED_CALENDAR_ID)
      }
    }
  }

  suspend fun setUseDedicatedCalendarForNewTasks(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.USE_DEDICATED_CALENDAR] = enabled }
  }

  suspend fun setCalendarVisible(calendarId: Long, visible: Boolean) {
    dataStore.edit { prefs ->
      val current = prefs[Keys.HIDDEN_CALENDAR_IDS]?.toMutableSet() ?: mutableSetOf()
      val key = calendarId.toString()
      if (visible) {
        current.remove(key)
      } else {
        current.add(key)
      }
      prefs[Keys.HIDDEN_CALENDAR_IDS] = current
    }
  }

  suspend fun showAllCalendars() {
    dataStore.edit { prefs -> prefs[Keys.HIDDEN_CALENDAR_IDS] = emptySet() }
  }

  suspend fun setConflictStrategy(strategy: ConflictStrategy) {
    dataStore.edit { prefs -> prefs[Keys.CONFLICT_STRATEGY] = strategy.name }
  }

  suspend fun setAutoSync(enabled: Boolean, intervalHours: Int? = null) {
    dataStore.edit { prefs ->
      prefs[Keys.AUTO_SYNC_ENABLED] = enabled
      if (intervalHours != null) {
        prefs[Keys.AUTO_SYNC_INTERVAL_HOURS] = intervalHours
      }
    }
  }

  suspend fun updateLastSyncInfo(timestampMillis: Long, summary: String) {
    dataStore.edit { prefs ->
      prefs[Keys.LAST_SYNC_TIMESTAMP] = timestampMillis
      prefs[Keys.LAST_SYNC_SUMMARY] = summary
    }
  }

  suspend fun setPomodoroFocusMinutes(minutes: Int) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_FOCUS_MINUTES] = minutes.coerceIn(1, 180)
    }
  }

  suspend fun setPomodoroDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_FOCUS_MINUTES] = focusMinutes.coerceIn(1, 180)
      prefs[Keys.POMODORO_SHORT_BREAK_MINUTES] = shortBreakMinutes.coerceIn(1, 60)
      prefs[Keys.POMODORO_LONG_BREAK_MINUTES] = longBreakMinutes.coerceIn(1, 90)
    }
  }

  suspend fun setFocusGoals(dailyMinutes: Int, weeklyMinutes: Int) {
    dataStore.edit { prefs ->
      prefs[Keys.DAILY_FOCUS_GOAL_MINUTES] = dailyMinutes.coerceIn(10, 720)
      prefs[Keys.WEEKLY_FOCUS_GOAL_MINUTES] = weeklyMinutes.coerceIn(30, 5040)
    }
  }

  suspend fun setDefaultReminderMinutesBefore(minutesBefore: Int?) {
    dataStore.edit { prefs ->
      prefs[Keys.DEFAULT_REMINDER_MINUTES_BEFORE] = minutesBefore ?: REMINDER_DISABLED_SENTINEL
    }
  }

  suspend fun addSavedSemester(semester: String) {
    val clean = semester.trim()
    if (clean.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[Keys.SAVED_SEMESTERS]?.toMutableSet() ?: mutableSetOf("114-2")
      current.add(clean)
      prefs[Keys.SAVED_SEMESTERS] = current
    }
  }

  suspend fun removeSavedSemester(semester: String) {
    val clean = semester.trim()
    if (clean.isEmpty()) return
    dataStore.edit { prefs ->
      val current = prefs[Keys.SAVED_SEMESTERS]?.toMutableSet() ?: mutableSetOf("114-2")
      current.remove(clean)
      prefs[Keys.SAVED_SEMESTERS] = current
    }
  }

  suspend fun setSavedSemesters(semesters: Set<String>) {
    dataStore.edit { prefs ->
      prefs[Keys.SAVED_SEMESTERS] =
        semesters.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setThemePalette(palette: AppThemePalette) {
    dataStore.edit { prefs -> prefs[Keys.THEME_PALETTE] = palette.name }
  }

  suspend fun setDynamicColorEnabled(enabled: Boolean) {
    dataStore.edit { prefs -> prefs[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
  }

  suspend fun setScreenOrientationMode(mode: ScreenOrientationMode) {
    dataStore.edit { prefs -> prefs[Keys.SCREEN_ORIENTATION_MODE] = mode.name }
  }

  suspend fun setPomodoroCycleSettings(autoCycle: Boolean, sessionsBeforeLongBreak: Int) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_AUTO_LONG_BREAK_CYCLE] = autoCycle
      prefs[Keys.POMODORO_SESSIONS_BEFORE_LONG_BREAK] = sessionsBeforeLongBreak.coerceIn(2, 8)
    }
  }

  suspend fun setPomodoroWhiteNoiseMode(modeName: String) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_WHITE_NOISE_MODE] = modeName
    }
  }

  suspend fun setPomodoroWhiteNoiseVolume(volume: Float) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_WHITE_NOISE_VOLUME] = volume.coerceIn(0.05f, 1.0f)
    }
  }

  suspend fun setSemesterStartDateMillis(startDateMillis: Long?) {
    dataStore.edit { prefs ->
      if (startDateMillis != null) {
        prefs[Keys.SEMESTER_START_DATE_MILLIS] = startDateMillis
      } else {
        prefs.remove(Keys.SEMESTER_START_DATE_MILLIS)
      }
    }
  }

  suspend fun setPomodoroDndReminderEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_DND_REMINDER_ENABLED] = enabled
    }
  }

  suspend fun setAutoBackupConfig(
    enabled: Boolean,
    intervalHours: Int,
    folderUri: String,
  ) {
    dataStore.edit { prefs ->
      prefs[Keys.AUTO_BACKUP_ENABLED] = enabled
      prefs[Keys.AUTO_BACKUP_INTERVAL_HOURS] = intervalHours.coerceIn(12, 168)
      prefs[Keys.AUTO_BACKUP_FOLDER_URI] = folderUri
    }
  }

  suspend fun updateLastAutoBackupInfo(timestampMillis: Long, summary: String) {
    dataStore.edit { prefs ->
      prefs[Keys.LAST_AUTO_BACKUP_TIMESTAMP] = timestampMillis
      prefs[Keys.LAST_AUTO_BACKUP_SUMMARY] = summary
    }
  }

  suspend fun setHasCompletedOnboarding(completed: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.HAS_COMPLETED_ONBOARDING] = completed
    }
  }

  suspend fun setPomodoroKeepScreenOn(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_KEEP_SCREEN_ON] = enabled
    }
  }

  suspend fun setPomodoroStrictFocusEnabled(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_STRICT_FOCUS_ENABLED] = enabled
    }
  }

  suspend fun setDesktopAlwaysOnTop(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.DESKTOP_ALWAYS_ON_TOP] = enabled
    }
  }

  suspend fun setDesktopCloseToTray(enabled: Boolean) {
    dataStore.edit { prefs ->
      prefs[Keys.DESKTOP_CLOSE_TO_TRAY] = enabled
    }
  }

  suspend fun getOrCreateCloudDeviceId(defaultPrefix: String, generatedUuid: String): String {
    var resolved = ""
    dataStore.edit { prefs ->
      val existing = prefs[Keys.CLOUD_DEVICE_ID]
      if (!existing.isNullOrBlank()) {
        resolved = existing
      } else {
        val next = "${defaultPrefix}_${generatedUuid.replace("-", "").take(16)}"
        prefs[Keys.CLOUD_DEVICE_ID] = next
        resolved = next
      }
    }
    return resolved
  }

  suspend fun getCloudMeta(): CloudSyncLocalMeta {
    val prefs = dataStore.data.first()
    return CloudSyncLocalMeta(
      deviceId = prefs[Keys.CLOUD_DEVICE_ID].orEmpty(),
      deviceName = prefs[Keys.CLOUD_DEVICE_NAME].orEmpty(),
      lastUserId = prefs[Keys.CLOUD_LAST_USER_ID].orEmpty(),
      lastSyncedAtMillis = prefs[Keys.CLOUD_LAST_SYNCED_AT_MILLIS] ?: 0L,
      settingsUpdatedAtMillis = prefs[Keys.CLOUD_SETTINGS_UPDATED_AT_MILLIS] ?: 0L,
      settingsLastSyncedHash = prefs[Keys.CLOUD_SETTINGS_LAST_SYNCED_HASH],
      settingsDirty = prefs[Keys.CLOUD_SETTINGS_DIRTY] ?: false,
    )
  }

  suspend fun setCloudDeviceName(name: String) {
    dataStore.edit { prefs -> prefs[Keys.CLOUD_DEVICE_NAME] = name.take(100) }
  }

  suspend fun setCloudLastUserId(uid: String) {
    dataStore.edit { prefs -> prefs[Keys.CLOUD_LAST_USER_ID] = uid }
  }

  suspend fun setCloudLastSyncedAtMillis(timestampMillis: Long) {
    dataStore.edit { prefs -> prefs[Keys.CLOUD_LAST_SYNCED_AT_MILLIS] = timestampMillis }
  }

  suspend fun markCloudSettingsDirty(updatedAtMillis: Long) {
    dataStore.edit { prefs ->
      prefs[Keys.CLOUD_SETTINGS_DIRTY] = true
      prefs[Keys.CLOUD_SETTINGS_UPDATED_AT_MILLIS] = updatedAtMillis
    }
  }

  suspend fun markCloudSettingsSynced(updatedAtMillis: Long, contentHash: String) {
    dataStore.edit { prefs ->
      prefs[Keys.CLOUD_SETTINGS_DIRTY] = false
      prefs[Keys.CLOUD_SETTINGS_UPDATED_AT_MILLIS] = updatedAtMillis
      prefs[Keys.CLOUD_SETTINGS_LAST_SYNCED_HASH] = contentHash
    }
  }

  suspend fun applyRemoteSyncedPreferences(
    conflictStrategy: ConflictStrategy?,
    pomodoroFocusMinutes: Int,
    pomodoroShortBreakMinutes: Int,
    pomodoroLongBreakMinutes: Int,
    dailyFocusGoalMinutes: Int,
    weeklyFocusGoalMinutes: Int,
    defaultReminderMinutesBefore: Int?,
    savedSemesters: Set<String>?,
    themeMode: AppThemeMode,
    themePalette: AppThemePalette,
    dynamicColorEnabled: Boolean?,
    pomodoroAutoLongBreakCycle: Boolean?,
    pomodoroSessionsBeforeLongBreak: Int?,
    pomodoroWhiteNoiseMode: String?,
    pomodoroWhiteNoiseVolume: Float?,
    pomodoroDndReminderEnabled: Boolean?,
    semesterStartDateMillis: Long?,
    hasCompletedOnboarding: Boolean?,
    pomodoroKeepScreenOn: Boolean?,
    pomodoroStrictFocusEnabled: Boolean?,
    updatedAtMillis: Long,
    syncedHash: String,
  ) {
    dataStore.edit { prefs ->
      if (conflictStrategy != null) prefs[Keys.CONFLICT_STRATEGY] = conflictStrategy.name
      prefs[Keys.POMODORO_FOCUS_MINUTES] = pomodoroFocusMinutes.coerceIn(1, 180)
      prefs[Keys.POMODORO_SHORT_BREAK_MINUTES] = pomodoroShortBreakMinutes.coerceIn(1, 60)
      prefs[Keys.POMODORO_LONG_BREAK_MINUTES] = pomodoroLongBreakMinutes.coerceIn(1, 90)
      prefs[Keys.DAILY_FOCUS_GOAL_MINUTES] = dailyFocusGoalMinutes.coerceIn(10, 720)
      prefs[Keys.WEEKLY_FOCUS_GOAL_MINUTES] = weeklyFocusGoalMinutes.coerceIn(30, 5040)
      prefs[Keys.DEFAULT_REMINDER_MINUTES_BEFORE] =
        defaultReminderMinutesBefore ?: REMINDER_DISABLED_SENTINEL
      if (savedSemesters != null) {
        prefs[Keys.SAVED_SEMESTERS] =
          savedSemesters.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
      }
      prefs[Keys.THEME_MODE] = themeMode.name
      prefs[Keys.THEME_PALETTE] = themePalette.name
      if (dynamicColorEnabled != null) prefs[Keys.DYNAMIC_COLOR_ENABLED] = dynamicColorEnabled
      if (pomodoroAutoLongBreakCycle != null) {
        prefs[Keys.POMODORO_AUTO_LONG_BREAK_CYCLE] = pomodoroAutoLongBreakCycle
      }
      if (pomodoroSessionsBeforeLongBreak != null) {
        prefs[Keys.POMODORO_SESSIONS_BEFORE_LONG_BREAK] =
          pomodoroSessionsBeforeLongBreak.coerceIn(2, 8)
      }
      if (!pomodoroWhiteNoiseMode.isNullOrBlank()) {
        prefs[Keys.POMODORO_WHITE_NOISE_MODE] = pomodoroWhiteNoiseMode
      }
      if (pomodoroWhiteNoiseVolume != null) {
        prefs[Keys.POMODORO_WHITE_NOISE_VOLUME] = pomodoroWhiteNoiseVolume.coerceIn(0.05f, 1.0f)
      }
      if (pomodoroDndReminderEnabled != null) {
        prefs[Keys.POMODORO_DND_REMINDER_ENABLED] = pomodoroDndReminderEnabled
      }
      if (semesterStartDateMillis != null) {
        prefs[Keys.SEMESTER_START_DATE_MILLIS] = semesterStartDateMillis
      } else {
        prefs.remove(Keys.SEMESTER_START_DATE_MILLIS)
      }
      if (hasCompletedOnboarding != null) {
        prefs[Keys.HAS_COMPLETED_ONBOARDING] = hasCompletedOnboarding
      }
      if (pomodoroKeepScreenOn != null) prefs[Keys.POMODORO_KEEP_SCREEN_ON] = pomodoroKeepScreenOn
      if (pomodoroStrictFocusEnabled != null) {
        prefs[Keys.POMODORO_STRICT_FOCUS_ENABLED] = pomodoroStrictFocusEnabled
      }
      prefs[Keys.CLOUD_SETTINGS_DIRTY] = false
      prefs[Keys.CLOUD_SETTINGS_UPDATED_AT_MILLIS] = updatedAtMillis
      prefs[Keys.CLOUD_SETTINGS_LAST_SYNCED_HASH] = syncedHash
    }
  }

  suspend fun applyBackupPreferences(
    pomodoroFocusMinutes: Int,
    pomodoroShortBreakMinutes: Int,
    pomodoroLongBreakMinutes: Int,
    dailyFocusGoalMinutes: Int,
    weeklyFocusGoalMinutes: Int,
    defaultReminderMinutesBefore: Int?,
    savedSemesters: Set<String>,
    themeMode: AppThemeMode,
    themePalette: AppThemePalette,
    dynamicColorEnabled: Boolean,
    screenOrientationMode: ScreenOrientationMode,
    conflictStrategy: ConflictStrategy,
    pomodoroWhiteNoiseVolume: Float = 0.28f,
    semesterStartDateMillis: Long? = null,
  ) {
    dataStore.edit { prefs ->
      prefs[Keys.POMODORO_FOCUS_MINUTES] = pomodoroFocusMinutes.coerceIn(1, 180)
      prefs[Keys.POMODORO_SHORT_BREAK_MINUTES] = pomodoroShortBreakMinutes.coerceIn(1, 60)
      prefs[Keys.POMODORO_LONG_BREAK_MINUTES] = pomodoroLongBreakMinutes.coerceIn(1, 90)
      prefs[Keys.DAILY_FOCUS_GOAL_MINUTES] = dailyFocusGoalMinutes.coerceIn(10, 720)
      prefs[Keys.WEEKLY_FOCUS_GOAL_MINUTES] = weeklyFocusGoalMinutes.coerceIn(30, 5040)
      prefs[Keys.DEFAULT_REMINDER_MINUTES_BEFORE] =
        defaultReminderMinutesBefore ?: REMINDER_DISABLED_SENTINEL
      prefs[Keys.SAVED_SEMESTERS] =
        savedSemesters.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
      prefs[Keys.THEME_MODE] = themeMode.name
      prefs[Keys.THEME_PALETTE] = themePalette.name
      prefs[Keys.DYNAMIC_COLOR_ENABLED] = dynamicColorEnabled
      prefs[Keys.SCREEN_ORIENTATION_MODE] = screenOrientationMode.name
      prefs[Keys.CONFLICT_STRATEGY] = conflictStrategy.name
      prefs[Keys.POMODORO_WHITE_NOISE_VOLUME] = pomodoroWhiteNoiseVolume.coerceIn(0.05f, 1.0f)
      if (semesterStartDateMillis != null) {
        prefs[Keys.SEMESTER_START_DATE_MILLIS] = semesterStartDateMillis
      } else {
        prefs.remove(Keys.SEMESTER_START_DATE_MILLIS)
      }
    }
  }

  private fun Preferences.toSyncPreferencesState(): SyncPreferencesState {
    val strategyName = this[Keys.CONFLICT_STRATEGY]
    val strategy =
      if (strategyName != null) {
        runCatching { ConflictStrategy.valueOf(strategyName) }
          .getOrDefault(ConflictStrategy.LATEST_WINS)
      } else {
        ConflictStrategy.LATEST_WINS
      }

    val themeMode =
      this[Keys.THEME_MODE]?.let { name ->
        runCatching { AppThemeMode.valueOf(name) }.getOrNull()
      } ?: AppThemeMode.SYSTEM

    val themePalette =
      this[Keys.THEME_PALETTE]?.let { name ->
        runCatching { AppThemePalette.valueOf(name) }.getOrNull()
      } ?: AppThemePalette.OCEAN

    val orientationMode =
      this[Keys.SCREEN_ORIENTATION_MODE]?.let { name ->
        runCatching { ScreenOrientationMode.valueOf(name) }.getOrNull()
      } ?: ScreenOrientationMode.AUTO

    val storedDefaultReminder = this[Keys.DEFAULT_REMINDER_MINUTES_BEFORE]
    val resolvedDefaultReminder =
      when (storedDefaultReminder) {
        null -> 30
        REMINDER_DISABLED_SENTINEL -> null
        else -> storedDefaultReminder.coerceAtLeast(0)
      }

    return SyncPreferencesState(
      selectedCalendarId = this[Keys.SELECTED_CALENDAR_ID],
      selectedCalendarName = this[Keys.SELECTED_CALENDAR_NAME] ?: "",
      dedicatedCalendarId = this[Keys.DEDICATED_CALENDAR_ID],
      useDedicatedCalendarForNewTasks = this[Keys.USE_DEDICATED_CALENDAR] ?: true,
      hiddenCalendarIds = this[Keys.HIDDEN_CALENDAR_IDS] ?: emptySet(),
      conflictStrategy = strategy,
      autoSyncEnabled = this[Keys.AUTO_SYNC_ENABLED] ?: false,
      autoSyncIntervalHours = this[Keys.AUTO_SYNC_INTERVAL_HOURS] ?: 6,
      lastSyncTimestampMillis = this[Keys.LAST_SYNC_TIMESTAMP],
      lastSyncSummary = this[Keys.LAST_SYNC_SUMMARY] ?: "",
      pomodoroFocusMinutes = this[Keys.POMODORO_FOCUS_MINUTES] ?: 25,
      pomodoroShortBreakMinutes = this[Keys.POMODORO_SHORT_BREAK_MINUTES] ?: 5,
      pomodoroLongBreakMinutes = this[Keys.POMODORO_LONG_BREAK_MINUTES] ?: 15,
      dailyFocusGoalMinutes = this[Keys.DAILY_FOCUS_GOAL_MINUTES] ?: 90,
      weeklyFocusGoalMinutes = this[Keys.WEEKLY_FOCUS_GOAL_MINUTES] ?: 450,
      defaultReminderMinutesBefore = resolvedDefaultReminder,
      savedSemesters = this[Keys.SAVED_SEMESTERS] ?: setOf("114-2"),
      themeMode = themeMode,
      themePalette = themePalette,
      dynamicColorEnabled = this[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
      screenOrientationMode = orientationMode,
      pomodoroAutoLongBreakCycle = this[Keys.POMODORO_AUTO_LONG_BREAK_CYCLE] ?: true,
      pomodoroSessionsBeforeLongBreak = (this[Keys.POMODORO_SESSIONS_BEFORE_LONG_BREAK] ?: 4).coerceIn(2, 8),
      pomodoroWhiteNoiseMode = this[Keys.POMODORO_WHITE_NOISE_MODE] ?: "OFF",
      pomodoroWhiteNoiseVolume = (this[Keys.POMODORO_WHITE_NOISE_VOLUME] ?: 0.28f).coerceIn(0.05f, 1.0f),
      pomodoroDndReminderEnabled = this[Keys.POMODORO_DND_REMINDER_ENABLED] ?: false,
      semesterStartDateMillis = this[Keys.SEMESTER_START_DATE_MILLIS],
      autoBackupEnabled = this[Keys.AUTO_BACKUP_ENABLED] ?: false,
      autoBackupIntervalHours = (this[Keys.AUTO_BACKUP_INTERVAL_HOURS] ?: 24).coerceIn(12, 168),
      autoBackupFolderUri = this[Keys.AUTO_BACKUP_FOLDER_URI] ?: "",
      lastAutoBackupTimestampMillis = this[Keys.LAST_AUTO_BACKUP_TIMESTAMP],
      lastAutoBackupSummary = this[Keys.LAST_AUTO_BACKUP_SUMMARY] ?: "",
      hasCompletedOnboarding = this[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
      pomodoroKeepScreenOn = this[Keys.POMODORO_KEEP_SCREEN_ON] ?: true,
      pomodoroStrictFocusEnabled = this[Keys.POMODORO_STRICT_FOCUS_ENABLED] ?: false,
      desktopAlwaysOnTop = this[Keys.DESKTOP_ALWAYS_ON_TOP] ?: false,
      desktopCloseToTray = this[Keys.DESKTOP_CLOSE_TO_TRAY] ?: true,
    )
  }

  companion object {
    const val REMINDER_DISABLED_SENTINEL = -1
  }
}

data class CloudSyncLocalMeta(
  val deviceId: String = "",
  val deviceName: String = "",
  val lastUserId: String = "",
  val lastSyncedAtMillis: Long = 0L,
  val settingsUpdatedAtMillis: Long = 0L,
  val settingsLastSyncedHash: String? = null,
  val settingsDirty: Boolean = false,
)

