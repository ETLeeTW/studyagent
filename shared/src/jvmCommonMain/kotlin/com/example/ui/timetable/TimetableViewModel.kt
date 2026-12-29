package com.example.ui.timetable

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.model.SyncPreferencesState
import com.example.data.repository.StudyRepository
import com.example.domain.CsvParseResult
import com.example.domain.CsvTimetableParser
import com.example.domain.IcsCalendarExporter
import com.example.domain.StudyDigestCalculator
import com.example.domain.TaskConflictDetector
import com.example.platform.PlatformPngRenderer
import com.example.util.StudyFormatters
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TimetableDisplayMode {
  DAILY,
  WEEKLY,
}

@Immutable
data class TimetableUiState(
  val allCourses: List<CourseScheduleEntity> = emptyList(),
  val courses: List<CourseScheduleEntity> = emptyList(),
  val allSemesters: List<String> = listOf("114-2"),
  val selectedSemester: String = "114-2",
  val selectedDayOfWeek: Int = StudyFormatters.todayDayOfWeek(),
  val displayMode: TimetableDisplayMode = TimetableDisplayMode.DAILY,
  val weeklyTimelineMode: Boolean = false,
  val csvInput: String = "",
  val parsePreview: CsvParseResult? = null,
  val overwriteExisting: Boolean = true,
  val statusMessage: String? = null,
  val canUndoDelete: Boolean = false,
  val conflictingCourseIds: Map<Long, List<Long>> = emptyMap(),
  val semesterWeekNumber: Int? = null,
  val semesterStartDateMillis: Long? = null,
  val focusMinutesByCourseName: Map<String, Int> = emptyMap(),
  val unfinishedTasksByCourseName: Map<String, List<StudyTaskEntity>> = emptyMap(),
  val totalSemesterCredits: Float = 0f,
)

private data class TimetableControlsSnapshot(
  val selectedSemester: String,
  val selectedDay: Int,
  val displayMode: TimetableDisplayMode,
  val weeklyTimelineMode: Boolean,
  val csvInput: String,
  val parsePreview: CsvParseResult?,
)

private data class TimetableStatusSnapshot(
  val overwriteExisting: Boolean,
  val statusMessage: String?,
  val canUndoDelete: Boolean,
)

private data class TimetableMetaSnapshot(
  val allCourses: List<CourseScheduleEntity>,
  val courses: List<CourseScheduleEntity>,
  val semesters: List<String>,
  val prefs: SyncPreferencesState,
  val tasks: List<StudyTaskEntity>,
  val focusSessions: List<PomodoroSessionEntity>,
)

private data class DeletedCourseUndo(
  val courses: List<CourseScheduleEntity>,
  val restoredSemester: String? = null,
  val label: String,
)

class TimetableViewModel(private val repository: StudyRepository) : ViewModel() {

  private val selectedSemester = MutableStateFlow("114-2")
  private val selectedDay = MutableStateFlow(StudyFormatters.todayDayOfWeek())
  private val displayMode = MutableStateFlow(TimetableDisplayMode.DAILY)
  private val weeklyTimelineMode = MutableStateFlow(false)
  private val csvInput = MutableStateFlow("")
  private val parsePreview = MutableStateFlow<CsvParseResult?>(null)
  private val overwriteExisting = MutableStateFlow(true)
  private val statusMessage = MutableStateFlow<String?>(null)
  private val lastDeletedUndo = MutableStateFlow<DeletedCourseUndo?>(null)

  @OptIn(ExperimentalCoroutinesApi::class)
  private val coursesForSemester: StateFlow<List<CourseScheduleEntity>> =
    selectedSemester
      .flatMapLatest { sem -> repository.observeCoursesBySemester(sem) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val controlsFlow =
    combine(selectedSemester, selectedDay, displayMode, weeklyTimelineMode, csvInput, parsePreview) { values ->
      TimetableControlsSnapshot(
        selectedSemester = values[0] as String,
        selectedDay = values[1] as Int,
        displayMode = values[2] as TimetableDisplayMode,
        weeklyTimelineMode = values[3] as Boolean,
        csvInput = values[4] as String,
        parsePreview = values[5] as CsvParseResult?,
      )
    }

  private val statusFlow =
    combine(overwriteExisting, statusMessage, lastDeletedUndo) { overwrite, msg, undo ->
      TimetableStatusSnapshot(overwrite, msg, undo != null)
    }

  private val semesterMetaFlow =
    combine(
      repository.allCourses,
      coursesForSemester,
      repository.allSemesters,
      repository.syncPreferences,
      repository.activeTasks,
      repository.allFocusSessions,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      val allCourses = values[0] as List<CourseScheduleEntity>
      @Suppress("UNCHECKED_CAST")
      val courses = values[1] as List<CourseScheduleEntity>
      @Suppress("UNCHECKED_CAST")
      val semestersFromDb = values[2] as List<String>
      val prefs = values[3] as SyncPreferencesState
      @Suppress("UNCHECKED_CAST")
      val tasks = values[4] as List<StudyTaskEntity>
      @Suppress("UNCHECKED_CAST")
      val focusSessions = values[5] as List<PomodoroSessionEntity>

      val semesters =
        (semestersFromDb + allCourses.map { it.semester } + prefs.savedSemesters)
          .filter { it.isNotBlank() }
          .distinct()
          .sortedDescending()
          .ifEmpty { listOf("114-2") }
      TimetableMetaSnapshot(allCourses, courses, semesters, prefs, tasks, focusSessions)
    }

  val uiState: StateFlow<TimetableUiState> =
    combine(semesterMetaFlow, controlsFlow, statusFlow) { meta, controls, status ->
        val activeSemester =
          if (controls.selectedSemester in meta.semesters) controls.selectedSemester
          else meta.semesters.first()
        val courseConflicts = TaskConflictDetector.computeCourseConflicts(meta.courses)
        val taskById = meta.tasks.associateBy { it.id }
        val focusMinutesByCourse =
          meta.focusSessions
            .mapNotNull { session ->
              val course = session.taskId?.let { taskById[it]?.courseName?.trim() }.orEmpty()
              if (course.isEmpty()) null else course to session.effectiveActualSeconds()
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, secs) -> secs.sum() / 60 }
        val unfinishedByCourse =
          meta.tasks
            .filter { !it.isCompleted && it.courseName.isNotBlank() }
            .groupBy { it.courseName.trim() }

        val totalSemesterCredits =
          meta.courses
            .filter { it.credits > 0f }
            .distinctBy { it.courseName.trim() }
            .sumOf { it.credits.toDouble() }
            .toFloat()

        TimetableUiState(
          allCourses = meta.allCourses,
          courses = meta.courses,
          allSemesters = meta.semesters,
          selectedSemester = activeSemester,
          selectedDayOfWeek = controls.selectedDay,
          displayMode = controls.displayMode,
          weeklyTimelineMode = controls.weeklyTimelineMode,
          csvInput = controls.csvInput,
          parsePreview = controls.parsePreview,
          overwriteExisting = status.overwriteExisting,
          statusMessage = status.statusMessage,
          canUndoDelete = status.canUndoDelete,
          conflictingCourseIds = courseConflicts,
          semesterWeekNumber =
            StudyDigestCalculator.computeSemesterWeekNumber(meta.prefs.semesterStartDateMillis),
          semesterStartDateMillis = meta.prefs.semesterStartDateMillis,
          focusMinutesByCourseName = focusMinutesByCourse,
          unfinishedTasksByCourseName = unfinishedByCourse,
          totalSemesterCredits = totalSemesterCredits,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TimetableUiState(),
      )

  fun selectSemester(semester: String) {
    val trimmed = semester.trim()
    if (trimmed.isNotBlank()) {
      selectedSemester.value = trimmed
      viewModelScope.launch { repository.addSavedSemester(trimmed) }
    }
  }

  fun selectDay(dayOfWeek: Int) {
    selectedDay.value = dayOfWeek.coerceIn(1, 7)
  }

  fun setDisplayMode(mode: TimetableDisplayMode) {
    displayMode.value = mode
  }

  fun setWeeklyTimelineMode(enabled: Boolean) {
    weeklyTimelineMode.value = enabled
  }

  fun setSemesterStartDateMillis(startDateMillis: Long?) {
    viewModelScope.launch {
      repository.setSemesterStartDateMillis(startDateMillis)
      statusMessage.value =
        if (startDateMillis != null) {
          val week = StudyDigestCalculator.computeSemesterWeekNumber(startDateMillis)
          if (week != null) "已設定開學日（目前為第 $week 週）" else "已設定學期開學日"
        } else {
          "已清除學期開學日設定"
        }
    }
  }

  fun exportSemesterIcsContent(): String {
    val state = uiState.value
    return IcsCalendarExporter.exportSemesterCoursesToIcs(
      semester = state.selectedSemester,
      courses = state.courses,
      semesterStartMillis = state.semesterStartDateMillis,
    )
  }

  fun onIcsExportFinished(semester: String, result: Result<Unit>) {
    lastDeletedUndo.value = null
    statusMessage.value =
      result.fold(
        onSuccess = { "已匯出「$semester」課表至 .ics 檔" },
        onFailure = { "匯出 .ics 失敗：${it.localizedMessage ?: "未知錯誤"}" },
      )
  }

  suspend fun renderSemesterPngBytes(): ByteArray {
    val state = uiState.value
    return withContext(Dispatchers.Default) {
      PlatformPngRenderer.renderWeeklyTimetablePngBytes(
        semester = state.selectedSemester,
        courses = state.courses,
        semesterWeekNumber = state.semesterWeekNumber,
      )
    }
  }

  fun onPngExportFinished(semester: String, result: Result<Unit>) {
    lastDeletedUndo.value = null
    statusMessage.value =
      result.fold(
        onSuccess = { "已匯出「$semester」週課表圖片" },
        onFailure = { "匯出圖片失敗：${it.localizedMessage ?: "未知錯誤"}" },
      )
  }

  fun setStatusMessage(message: String) {
    lastDeletedUndo.value = null
    statusMessage.value = message
  }

  fun syncSemesterCoursesToCalendar() {
    val semester = uiState.value.selectedSemester
    viewModelScope.launch {
      val result = repository.syncSemesterCoursesToLocalCalendar(semester)
      lastDeletedUndo.value = null
      statusMessage.value =
        when {
          result.missingPermission -> "尚未授予日曆權限，無法同步課表"
          result.addedCount == 0 && result.skippedCount == 0 -> "目前「$semester」沒有可同步的課程"
          result.addedCount == 0 -> "「$semester」課程皆已存在於本機日曆（略過 ${result.skippedCount} 堂）"
          else -> "已將 ${result.addedCount} 堂「$semester」課程同步至日曆（每周重複 18 週）"
        }
    }
  }

  fun updateCsvInput(text: String) {
    csvInput.value = text
    parsePreview.value =
      if (text.isBlank()) null else CsvTimetableParser.parse(text, selectedSemester.value)
  }

  fun loadSampleCsv() {
    updateCsvInput(CsvTimetableParser.SAMPLE_CSV)
  }

  fun setOverwriteExisting(overwrite: Boolean) {
    overwriteExisting.value = overwrite
  }

  fun readCsvContent(readResult: Result<String>?) {
    if (readResult == null) return
    readResult
      .onSuccess { content ->
        if (content.isBlank()) {
          lastDeletedUndo.value = null
          statusMessage.value = "選擇的檔案沒有內容，請確認為 UTF-8 CSV 檔案。"
        } else {
          updateCsvInput(content)
        }
      }
      .onFailure { err ->
        lastDeletedUndo.value = null
        statusMessage.value = "讀取檔案失敗：${err.localizedMessage ?: "未知錯誤"}"
      }
  }

  fun confirmCsvImport(): Boolean {
    val preview = parsePreview.value ?: return false
    if (preview.courses.isEmpty()) {
      lastDeletedUndo.value = null
      statusMessage.value = "沒有可匯入的有效課程資料"
      return false
    }

    val overwrite = overwriteExisting.value
    val currentSemester = uiState.value.selectedSemester
    val coursesToImport = preview.courses.map { it.copy(semester = currentSemester) }

    viewModelScope.launch {
      repository.addSavedSemester(currentSemester)
      if (overwrite) {
        val allCurrent = repository.getAllCourses()
        val otherSemesterCourses = allCurrent.filter { it.semester != currentSemester }
        repository.importCourses(otherSemesterCourses + coursesToImport, overwrite = true)
      } else {
        repository.importCourses(coursesToImport, overwrite = false)
      }
      val firstDay = coursesToImport.minOfOrNull { it.dayOfWeek }
      if (firstDay != null) {
        selectedDay.value = firstDay
      }
      csvInput.value = ""
      parsePreview.value = null
      val allAfter =
        if (overwrite) coursesToImport
        else repository.getAllCourses().filter { it.semester == currentSemester }
      val conflictCount =
        TaskConflictDetector.computeCourseConflicts(
            allAfter.mapIndexed { idx, c -> if (c.id > 0L) c else c.copy(id = (idx + 1).toLong()) }
          )
          .size
      val conflictSuffix = if (conflictCount > 0) "（偵測到 $conflictCount 堂衝堂）" else ""
      lastDeletedUndo.value = null
      statusMessage.value =
        if (overwrite) {
          "已覆蓋 [$currentSemester] 並匯入 ${coursesToImport.size} 堂課程$conflictSuffix"
        } else {
          "已附加至 [$currentSemester] 匯入 ${coursesToImport.size} 堂課程$conflictSuffix"
        }
    }
    return true
  }

  fun addCourse(
    courseName: String,
    dayOfWeek: Int,
    startMinuteOfDay: Int,
    endMinuteOfDay: Int,
    classroom: String,
    instructor: String,
    credits: Float = 0f,
    maxAbsenceLimit: Int = 0,
    targetScore: String = "",
  ) {
    val trimmed = courseName.trim()
    if (trimmed.isEmpty() || endMinuteOfDay <= startMinuteOfDay) return
    val currentSemester = uiState.value.selectedSemester
    viewModelScope.launch {
      val existing = repository.getAllCourses()
      val overlaps =
        TaskConflictDetector.findCourseConflictsForCandidate(
          semester = currentSemester,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMinuteOfDay,
          endMinuteOfDay = endMinuteOfDay,
          existingCourses = existing,
        )
      repository.addSavedSemester(currentSemester)
      repository.addCourse(
        CourseScheduleEntity(
          courseName = trimmed,
          semester = currentSemester,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMinuteOfDay,
          endMinuteOfDay = endMinuteOfDay,
          classroom = classroom.trim(),
          instructor = instructor.trim(),
          colorIndex = abs(trimmed.hashCode()) % 6,
          credits = credits.coerceAtLeast(0f),
          maxAbsenceLimit = maxAbsenceLimit.coerceAtLeast(0),
          targetScore = targetScore.trim(),
        )
      )
      selectedDay.value = dayOfWeek
      lastDeletedUndo.value = null
      statusMessage.value =
        if (overlaps.isNotEmpty()) {
          "已新增「$trimmed」（與「${overlaps.first().courseName}」等 ${overlaps.size} 堂衝堂）"
        } else {
          "已新增 [$currentSemester] 課程「$trimmed」"
        }
    }
  }

  fun updateCourse(
    existingCourse: CourseScheduleEntity,
    courseName: String,
    dayOfWeek: Int,
    startMinuteOfDay: Int,
    endMinuteOfDay: Int,
    classroom: String,
    instructor: String,
    credits: Float = existingCourse.credits,
    maxAbsenceLimit: Int = existingCourse.maxAbsenceLimit,
    targetScore: String = existingCourse.targetScore,
  ) {
    val trimmed = courseName.trim()
    if (trimmed.isEmpty() || endMinuteOfDay <= startMinuteOfDay) return
    viewModelScope.launch {
      val existing = repository.getAllCourses()
      val overlaps =
        TaskConflictDetector.findCourseConflictsForCandidate(
          semester = existingCourse.semester,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMinuteOfDay,
          endMinuteOfDay = endMinuteOfDay,
          excludeCourseId = existingCourse.id,
          existingCourses = existing,
        )
      repository.updateCourse(
        existingCourse.copy(
          courseName = trimmed,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMinuteOfDay,
          endMinuteOfDay = endMinuteOfDay,
          classroom = classroom.trim(),
          instructor = instructor.trim(),
          credits = credits.coerceAtLeast(0f),
          maxAbsenceLimit = maxAbsenceLimit.coerceAtLeast(0),
          targetScore = targetScore.trim(),
        )
      )
      selectedDay.value = dayOfWeek
      lastDeletedUndo.value = null
      statusMessage.value =
        if (overlaps.isNotEmpty()) {
          "已更新「$trimmed」（與「${overlaps.first().courseName}」衝堂）"
        } else {
          "已更新課程「$trimmed」"
        }
    }
  }

  fun adjustCourseAbsence(course: CourseScheduleEntity, delta: Int) {
    viewModelScope.launch {
      val updated = repository.adjustCourseAbsence(course.id, delta) ?: return@launch
      lastDeletedUndo.value = null
      statusMessage.value =
        if (updated.maxAbsenceLimit > 0 && updated.absenceCount >= updated.maxAbsenceLimit) {
          "「${updated.courseName}」缺課 ${updated.absenceCount}/${updated.maxAbsenceLimit} 次，已達警戒上限"
        } else {
          "「${updated.courseName}」缺課紀錄：${updated.absenceCount} 次"
        }
    }
  }

  fun deleteCourse(course: CourseScheduleEntity) {
    viewModelScope.launch {
      repository.deleteCourse(course.id)
      lastDeletedUndo.value =
        DeletedCourseUndo(
          courses = listOf(course),
          label = "「${course.courseName}」",
        )
      statusMessage.value = "已刪除課程「${course.courseName}」"
    }
  }

  fun clearAllCoursesForCurrentSemester() {
    viewModelScope.launch {
      val all = repository.getAllCourses()
      val sem = uiState.value.selectedSemester
      val toRemove = all.filter { it.semester == sem }
      val others = all.filter { it.semester != sem }
      repository.importCourses(others, overwrite = true)
      lastDeletedUndo.value =
        if (toRemove.isNotEmpty()) {
          DeletedCourseUndo(
            courses = toRemove,
            restoredSemester = sem,
            label = "[$sem] ${toRemove.size} 堂課程",
          )
        } else {
          null
        }
      statusMessage.value = "已清空 [$sem] 所有課表"
    }
  }

  fun deleteEntireSemester(semester: String) {
    val clean = semester.trim()
    if (clean.isBlank()) return
    viewModelScope.launch {
      val currentSemesters = uiState.value.allSemesters
      val semCourses = repository.getAllCourses().filter { it.semester == clean }
      val deletedCoursesCount = repository.deleteEntireSemester(clean)
      val remaining = currentSemesters.filter { it != clean }
      if (selectedSemester.value == clean) {
        selectedSemester.value = remaining.firstOrNull() ?: "114-2"
      }
      lastDeletedUndo.value =
        DeletedCourseUndo(
          courses = semCourses,
          restoredSemester = clean,
          label = "學期 [$clean]",
        )
      statusMessage.value =
        if (deletedCoursesCount > 0) {
          "已刪除學期 [$clean] 與 $deletedCoursesCount 堂課程"
        } else {
          "已刪除學期 [$clean]"
        }
    }
  }

  fun undoLastDelete() {
    val undo = lastDeletedUndo.value ?: return
    lastDeletedUndo.value = null
    viewModelScope.launch {
      repository.restoreCourses(undo.courses, undo.restoredSemester)
      if (!undo.restoredSemester.isNullOrBlank()) {
        selectedSemester.value = undo.restoredSemester
      }
      statusMessage.value = "已復原${undo.label}"
    }
  }

  fun clearStatusMessage() {
    statusMessage.value = null
    lastDeletedUndo.value = null
  }
}
