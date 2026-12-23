package com.example.ui.sync

import android.app.Application
import android.content.Context
import android.net.Uri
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
import com.example.domain.StudyBackupCodec
import com.example.domain.StudyBackupPreview
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class SyncUiState(
  val hasPermissions: Boolean = false,
  val calendars: List<DeviceCalendarInfo> = emptyList(),
  val preferences: SyncPreferencesState = SyncPreferencesState(),
  val isLoadingCalendars: Boolean = false,
  val isSyncing: Boolean = false,
  val lastSyncResult: SyncResult? = null,
  val backupPreview: StudyBackupPreview? = null,
  val backupStatusMessage: String? = null,
  val isBackupBusy: Boolean = false,
)

class SyncViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val hasPermissions = MutableStateFlow(repository.hasCalendarPermissions())
  private val calendars = MutableStateFlow<List<DeviceCalendarInfo>>(emptyList())
  private val isLoadingCalendars = MutableStateFlow(false)
  private val isSyncing = MutableStateFlow(false)
  private val lastSyncResult = MutableStateFlow<SyncResult?>(null)
  private val backupPreview = MutableStateFlow<StudyBackupPreview?>(null)
  private val backupStatusMessage = MutableStateFlow<String?>(null)
  private val isBackupBusy = MutableStateFlow(false)

  private data class SyncCalendarMeta(
    val hasPermissions: Boolean,
    val calendars: List<DeviceCalendarInfo>,
    val isLoadingCalendars: Boolean,
    val isSyncing: Boolean,
    val lastSyncResult: SyncResult?,
  )

  private data class SyncBackupMeta(
    val preview: StudyBackupPreview?,
    val statusMessage: String?,
    val isBusy: Boolean,
  )

  private val calendarMetaFlow =
    combine(
      hasPermissions,
      calendars,
      isLoadingCalendars,
      isSyncing,
      lastSyncResult,
    ) { perms, cals, loading, syncing, result ->
      SyncCalendarMeta(
        hasPermissions = perms,
        calendars = cals,
        isLoadingCalendars = loading,
        isSyncing = syncing,
        lastSyncResult = result,
      )
    }

  private val backupMetaFlow =
    combine(
      backupPreview,
      backupStatusMessage,
      isBackupBusy,
    ) { preview, msg, busy ->
      SyncBackupMeta(
        preview = preview,
        statusMessage = msg,
        isBusy = busy,
      )
    }

  val uiState: StateFlow<SyncUiState> =
    combine(
        calendarMetaFlow,
        repository.syncPreferences,
        backupMetaFlow,
      ) { calMeta, prefs, backupMeta ->
        SyncUiState(
          hasPermissions = calMeta.hasPermissions,
          calendars = calMeta.calendars,
          preferences = prefs,
          isLoadingCalendars = calMeta.isLoadingCalendars,
          isSyncing = calMeta.isSyncing,
          lastSyncResult = calMeta.lastSyncResult,
          backupPreview = backupMeta.preview,
          backupStatusMessage = backupMeta.statusMessage,
          isBackupBusy = backupMeta.isBusy,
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

  fun setPomodoroDurations(focusMinutes: Int, shortBreakMinutes: Int, longBreakMinutes: Int) {
    viewModelScope.launch {
      repository.setPomodoroDurations(focusMinutes, shortBreakMinutes, longBreakMinutes)
      backupStatusMessage.value = "已更新番茄鐘時長設定"
    }
  }

  fun setPomodoroCycleSettings(autoCycle: Boolean, sessionsBeforeLongBreak: Int) {
    viewModelScope.launch {
      repository.setPomodoroCycleSettings(autoCycle, sessionsBeforeLongBreak.coerceIn(2, 8))
    }
  }

  fun setPomodoroDndReminderEnabled(enabled: Boolean) {
    viewModelScope.launch {
      repository.setPomodoroDndReminderEnabled(enabled)
    }
  }

  fun setPomodoroKeepScreenOn(enabled: Boolean) {
    viewModelScope.launch {
      repository.setPomodoroKeepScreenOn(enabled)
    }
  }

  fun setPomodoroStrictFocusEnabled(enabled: Boolean) {
    viewModelScope.launch {
      repository.setPomodoroStrictFocusEnabled(enabled)
    }
  }

  fun applyOnboardingSetup(
    semester: String,
    semesterStartMillis: Long?,
    importSampleCourses: Boolean,
    focusMinutes: Int,
    dailyGoalMinutes: Int,
    reminderMinutesBefore: Int?,
  ) {
    viewModelScope.launch {
      val cleanSem = semester.trim().ifEmpty { "114-2" }
      repository.addSavedSemester(cleanSem)
      if (semesterStartMillis != null) {
        repository.setSemesterStartDateMillis(semesterStartMillis)
      }
      if (importSampleCourses) {
        val parsed = com.example.domain.CsvTimetableParser.parse(com.example.domain.CsvTimetableParser.SAMPLE_CSV, cleanSem)
        if (parsed.courses.isNotEmpty()) {
          val existing = repository.getAllCourses()
          val existingSigs =
            existing
              .map { listOf(it.semester, it.courseName.trim(), it.dayOfWeek, it.startMinuteOfDay) }
              .toSet()
          val newCourses =
            parsed.courses
              .map { it.copy(semester = cleanSem) }
              .filter {
                listOf(it.semester, it.courseName.trim(), it.dayOfWeek, it.startMinuteOfDay) !in
                  existingSigs
              }
          if (newCourses.isNotEmpty()) {
            repository.importCourses(newCourses, overwrite = false)
          }
        }
      }
      repository.setPomodoroFocusMinutes(focusMinutes)
      repository.setFocusGoals(dailyGoalMinutes, (dailyGoalMinutes * 5).coerceIn(60, 3000))
      repository.setDefaultReminderMinutesBefore(reminderMinutesBefore)
      repository.setHasCompletedOnboarding(true)
      backupStatusMessage.value = "已套用快速設定精靈結果"
    }
  }

  fun setFocusGoals(dailyMinutes: Int, weeklyMinutes: Int) {
    viewModelScope.launch {
      repository.setFocusGoals(dailyMinutes, weeklyMinutes)
      backupStatusMessage.value = "已更新每日與每週專注目標"
    }
  }

  fun setDefaultReminderMinutesBefore(minutesBefore: Int?) {
    viewModelScope.launch { repository.setDefaultReminderMinutesBefore(minutesBefore) }
  }

  fun setAutoBackupConfig(enabled: Boolean, intervalHours: Int, folderUri: String) {
    viewModelScope.launch {
      repository.setAutoBackupConfig(enabled, intervalHours, folderUri)
      backupStatusMessage.value =
        when {
          !enabled -> "已停用定期本機自動備份"
          folderUri.isBlank() -> "請先選擇自動備份資料夾"
          else -> "已啟用每 ${intervalHours} 小時自動備份"
        }
    }
  }

  fun exportBackupToUri(context: Context, uri: Uri) {
    if (isBackupBusy.value) return
    viewModelScope.launch {
      isBackupBusy.value = true
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val json = repository.exportFullBackupJson()
            val stream =
              context.contentResolver.openOutputStream(uri)
                ?: error("無法寫入選擇的檔案位置")
            stream.use { output ->
              output.write(json.toByteArray(StandardCharsets.UTF_8))
              output.flush()
            }
          }
        }
      isBackupBusy.value = false
      result
        .onSuccess { backupStatusMessage.value = "已匯出完整 JSON 備份" }
        .onFailure { err ->
          backupStatusMessage.value = "匯出備份失敗：${err.localizedMessage ?: "未知錯誤"}"
        }
    }
  }

  fun inspectBackupFromUri(context: Context, uri: Uri) {
    if (isBackupBusy.value) return
    viewModelScope.launch {
      isBackupBusy.value = true
      val decoded =
        withContext(Dispatchers.IO) {
          runCatching {
            val raw =
              context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
              } ?: ""
            StudyBackupCodec.decode(raw).getOrThrow()
          }
        }
      isBackupBusy.value = false
      decoded
        .onSuccess { preview -> backupPreview.value = preview }
        .onFailure { err ->
          backupStatusMessage.value = "無法讀取備份檔：${err.localizedMessage ?: "格式無效"}"
        }
    }
  }

  fun confirmBackupRestore(overwrite: Boolean) {
    val preview = backupPreview.value ?: return
    if (isBackupBusy.value) return
    viewModelScope.launch {
      isBackupBusy.value = true
      val result = runCatching { repository.importFullBackup(preview, overwrite) }
      isBackupBusy.value = false
      backupPreview.value = null
      result
        .onSuccess { summary ->
          val modeLabel = if (summary.overwrite) "覆蓋還原完成" else "合併匯入完成"
          backupStatusMessage.value =
            "$modeLabel：類型 ${summary.categoryCount}、排程 ${summary.taskCount}、課程 ${summary.courseCount}、專注 ${summary.sessionCount}"
        }
        .onFailure { err ->
          backupStatusMessage.value = "還原失敗：${err.localizedMessage ?: "未知錯誤"}"
        }
    }
  }

  fun dismissBackupPreview() {
    backupPreview.value = null
  }

  fun clearBackupStatusMessage() {
    backupStatusMessage.value = null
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
