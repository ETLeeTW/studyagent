package com.example.ui.sync

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.model.AppThemeMode
import com.example.data.model.AppThemePalette
import com.example.data.model.ConflictStrategy
import com.example.data.model.DeviceCalendarInfo
import com.example.data.model.ScreenOrientationMode
import com.example.data.model.SyncPreferencesState
import com.example.data.model.SyncResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SyncUiState(
  val hasPermissions: Boolean = false,
  val calendars: List<DeviceCalendarInfo> = emptyList(),
  val preferences: SyncPreferencesState = SyncPreferencesState(),
  val isLoadingCalendars: Boolean = false,
  val isSyncing: Boolean = false,
  val lastSyncResult: SyncResult? = null,
)

class SyncViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val hasPermissions = MutableStateFlow(repository.hasCalendarPermissions())
  private val calendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
  private val isLoadingCalendars = MutableStateFlow(false)
  private val isSyncing = MutableStateFlow(false)
  private val lastSyncResult = MutableStateFlow<SyncResult?>(null)

  val uiState: StateFlow<SyncUiState> =
    combine(
        hasPermissions,
        calendars,
        repository.syncPreferences,
        isLoadingCalendars,
        isSyncing,
        lastSyncResult,
      ) { values ->
        val perms = values[0] as Boolean
        @Suppress("UNCHECKED_CAST")
        val cals = values[1] as List<DeviceCalendarInfo>
        val prefs = values[2] as SyncPreferencesState
        val loading = values[3] as Boolean
        val syncing = values[4] as Boolean
        val result = values[5] as SyncResult?

        SyncUiState(
          hasPermissions = perms,
          calendars = cals,
          preferences = prefs,
          isLoadingCalendars = loading,
          isSyncing = syncing,
          lastSyncResult = result,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SyncUiState(),
      )

  init {
    refreshCalendars()
  }

  fun refreshCalendars() {
    val granted = repository.hasCalendarPermissions()
    hasPermissions.value = granted
    if (!granted) {
      calendars.value = emptyList()
      return
    }
    viewModelScope.launch {
      isLoadingCalendars.value = true
      repository.ensureDedicatedCalendar()
      val loaded = repository.loadWritableCalendars()
      calendars.value = loaded
      isLoadingCalendars.value = false

      val currentSelected = uiState.value.preferences.selectedCalendarId
      if (currentSelected == null && loaded.isNotEmpty()) {
        val preferred = loaded.firstOrNull { it.isDedicatedAppCalendar } ?: loaded.first()
        repository.selectCalendar(preferred)
      }
    }
  }

  fun selectCalendar(calendar: DeviceCalendarInfo) {
    viewModelScope.launch { repository.selectCalendar(calendar) }
  }

  fun setUseDedicatedCalendarForNewTasks(enabled: Boolean) {
    viewModelScope.launch { repository.setUseDedicatedCalendarForNewTasks(enabled) }
  }

  fun setConflictStrategy(strategy: ConflictStrategy) {
    viewModelScope.launch { repository.setConflictStrategy(strategy) }
  }

  fun setAutoSync(enabled: Boolean, intervalHours: Int) {
    viewModelScope.launch { repository.setAutoSync(enabled, intervalHours) }
  }

  fun setThemeMode(mode: AppThemeMode) {
    viewModelScope.launch { repository.setThemeMode(mode) }
  }

  fun setThemePalette(palette: AppThemePalette) {
    viewModelScope.launch { repository.setThemePalette(palette) }
  }

  fun setDynamicColorEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.setDynamicColorEnabled(enabled) }
  }

  fun setScreenOrientationMode(mode: ScreenOrientationMode) {
    viewModelScope.launch { repository.setScreenOrientationMode(mode) }
  }

  fun setPomodoroFocusMinutes(minutes: Int) {
    viewModelScope.launch { repository.setPomodoroFocusMinutes(minutes) }
  }

  fun syncNow() {
    if (isSyncing.value) return
    viewModelScope.launch {
      hasPermissions.value = repository.hasCalendarPermissions()
      isSyncing.value = true
      val result = repository.syncWithLocalCalendar()
      lastSyncResult.value = result
      isSyncing.value = false
    }
  }
}
