package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.studyPlannerDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "study_planner_prefs")

class SyncPreferencesRepository(private val context: Context) {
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
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val THEME_PALETTE = stringPreferencesKey("theme_palette")
    val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
    val SCREEN_ORIENTATION_MODE = stringPreferencesKey("screen_orientation_mode")
  }

  val preferencesFlow: Flow<SyncPreferencesState> =
    context.studyPlannerDataStore.data.map { prefs -> prefs.toSyncPreferencesState() }

  suspend fun getSnapshot(): SyncPreferencesState =
    context.studyPlannerDataStore.data.first().toSyncPreferencesState()

  suspend fun setSelectedCalendar(calendarId: Long?, calendarName: String) {
    context.studyPlannerDataStore.edit { prefs ->
      if (calendarId != null) {
        prefs[Keys.SELECTED_CALENDAR_ID] = calendarId
      } else {
        prefs.remove(Keys.SELECTED_CALENDAR_ID)
      }
      prefs[Keys.SELECTED_CALENDAR_NAME] = calendarName
    }
  }

  suspend fun setDedicatedCalendarId(calendarId: Long?) {
    context.studyPlannerDataStore.edit { prefs ->
      if (calendarId != null) {
        prefs[Keys.DEDICATED_CALENDAR_ID] = calendarId
      } else {
        prefs.remove(Keys.DEDICATED_CALENDAR_ID)
      }
    }
  }

  suspend fun setUseDedicatedCalendarForNewTasks(enabled: Boolean) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.USE_DEDICATED_CALENDAR] = enabled }
  }

  suspend fun setCalendarVisible(calendarId: Long, visible: Boolean) {
    context.studyPlannerDataStore.edit { prefs ->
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
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.HIDDEN_CALENDAR_IDS] = emptySet() }
  }

  suspend fun setConflictStrategy(strategy: ConflictStrategy) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.CONFLICT_STRATEGY] = strategy.name }
  }

  suspend fun setAutoSync(enabled: Boolean, intervalHours: Int? = null) {
    context.studyPlannerDataStore.edit { prefs ->
      prefs[Keys.AUTO_SYNC_ENABLED] = enabled
      if (intervalHours != null) {
        prefs[Keys.AUTO_SYNC_INTERVAL_HOURS] = intervalHours
      }
    }
  }

  suspend fun updateLastSyncInfo(timestampMillis: Long, summary: String) {
    context.studyPlannerDataStore.edit { prefs ->
      prefs[Keys.LAST_SYNC_TIMESTAMP] = timestampMillis
      prefs[Keys.LAST_SYNC_SUMMARY] = summary
    }
  }

  suspend fun setPomodoroFocusMinutes(minutes: Int) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.POMODORO_FOCUS_MINUTES] = minutes }
  }

  suspend fun setThemeMode(mode: AppThemeMode) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setThemePalette(palette: AppThemePalette) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.THEME_PALETTE] = palette.name }
  }

  suspend fun setDynamicColorEnabled(enabled: Boolean) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.DYNAMIC_COLOR_ENABLED] = enabled }
  }

  suspend fun setScreenOrientationMode(mode: ScreenOrientationMode) {
    context.studyPlannerDataStore.edit { prefs -> prefs[Keys.SCREEN_ORIENTATION_MODE] = mode.name }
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
      themeMode = themeMode,
      themePalette = themePalette,
      dynamicColorEnabled = this[Keys.DYNAMIC_COLOR_ENABLED] ?: true,
      screenOrientationMode = orientationMode,
    )
  }
}
