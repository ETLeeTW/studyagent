package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ConflictStrategy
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
    val CONFLICT_STRATEGY = stringPreferencesKey("conflict_strategy")
    val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
    val AUTO_SYNC_INTERVAL_HOURS = intPreferencesKey("auto_sync_interval_hours")
    val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
    val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
    val POMODORO_FOCUS_MINUTES = intPreferencesKey("pomodoro_focus_minutes")
    val POMODORO_SHORT_BREAK_MINUTES = intPreferencesKey("pomodoro_short_break_minutes")
    val POMODORO_LONG_BREAK_MINUTES = intPreferencesKey("pomodoro_long_break_minutes")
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

  private fun Preferences.toSyncPreferencesState(): SyncPreferencesState {
    val strategyName = this[Keys.CONFLICT_STRATEGY]
    val strategy =
      if (strategyName != null) {
        runCatching { ConflictStrategy.valueOf(strategyName) }
          .getOrDefault(ConflictStrategy.LATEST_WINS)
      } else {
        ConflictStrategy.LATEST_WINS
      }

    return SyncPreferencesState(
      selectedCalendarId = this[Keys.SELECTED_CALENDAR_ID],
      selectedCalendarName = this[Keys.SELECTED_CALENDAR_NAME] ?: "",
      conflictStrategy = strategy,
      autoSyncEnabled = this[Keys.AUTO_SYNC_ENABLED] ?: false,
      autoSyncIntervalHours = this[Keys.AUTO_SYNC_INTERVAL_HOURS] ?: 6,
      lastSyncTimestampMillis = this[Keys.LAST_SYNC_TIMESTAMP],
      lastSyncSummary = this[Keys.LAST_SYNC_SUMMARY] ?: "",
      pomodoroFocusMinutes = this[Keys.POMODORO_FOCUS_MINUTES] ?: 25,
      pomodoroShortBreakMinutes = this[Keys.POMODORO_SHORT_BREAK_MINUTES] ?: 5,
      pomodoroLongBreakMinutes = this[Keys.POMODORO_LONG_BREAK_MINUTES] ?: 15,
    )
  }
}
