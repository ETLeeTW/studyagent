package com.example.ui.timetable

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.CourseScheduleEntity
import com.example.data.model.SyncPreferencesState
import com.example.domain.CsvParseResult
import com.example.domain.CsvTimetableParser
import com.example.domain.TaskConflictDetector
import com.example.util.StudyFormatters
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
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
  val csvInput: String = "",
  val parsePreview: CsvParseResult? = null,
  val overwriteExisting: Boolean = true,
  val statusMessage: String? = null,
  val canUndoDelete: Boolean = false,
  val conflictingCourseIds: Map<Long, List<Long>> = emptyMap(),
)

private data class TimetableControlsSnapshot(
  val selectedSemester: String,
  val selectedDay: Int,
  val displayMode: TimetableDisplayMode,
  val csvInput: String,
  val parsePreview: CsvParseResult?,
)

private data class TimetableStatusSnapshot(
  val overwriteExisting: Boolean,
  val statusMessage: String?,
  val canUndoDelete: Boolean,
)

private data class DeletedCourseUndo(
  val courses: List<CourseScheduleEntity>,
  val restoredSemester: String? = null,
  val label: String,
)

class TimetableViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val selectedSemester = MutableStateFlow("114-2")
  private val selectedDay = MutableStateFlow(StudyFormatters.todayDayOfWeek())
  private val displayMode = MutableStateFlow(TimetableDisplayMode.DAILY)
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
    combine(selectedSemester, selectedDay, displayMode, csvInput, parsePreview) {
      semester,
      day,
      mode,
      csv,
      preview ->
      TimetableControlsSnapshot(semester, day, mode, csv, preview)
    }

  private val statusFlow =
    combine(overwriteExisting, statusMessage, lastDeletedUndo) { overwrite, msg, undo ->
      TimetableStatusSnapshot(overwrite, msg, undo != null)
    }

  private val semesterMetaFlow =
    combine(repository.allCourses, coursesForSemester, repository.allSemesters, repository.syncPreferences) {
      allCourses,
      courses,
      semestersFromDb,
      prefs ->
      val semesters =
        (semestersFromDb + allCourses.map { it.semester } + prefs.savedSemesters)
          .filter { it.isNotBlank() }
          .distinct()
          .sortedDescending()
          .ifEmpty { listOf("114-2") }
      Triple(allCourses, courses, semesters)
    }

  val uiState: StateFlow<TimetableUiState> =
    combine(semesterMetaFlow, controlsFlow, statusFlow) { meta, controls, status ->
        val (allCourses, courses, semesters) = meta
        val activeSemester =
          if (controls.selectedSemester in semesters) controls.selectedSemester else semesters.first()
        val courseConflicts = TaskConflictDetector.computeCourseConflicts(courses)

        TimetableUiState(
          allCourses = allCourses,
          courses = courses,
          allSemesters = semesters,
          selectedSemester = activeSemester,
          selectedDayOfWeek = controls.selectedDay,
          displayMode = controls.displayMode,
          csvInput = controls.csvInput,
          parsePreview = controls.parsePreview,
          overwriteExisting = status.overwriteExisting,
          statusMessage = status.statusMessage,
          canUndoDelete = status.canUndoDelete,
          conflictingCourseIds = courseConflicts,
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

  fun readCsvFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val readResult =
        withContext(Dispatchers.IO) {
          runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
              BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
            } ?: ""
          }
        }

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
        TaskConflictDetector.computeCourseConflicts(allAfter.mapIndexed { idx, c -> if (c.id > 0L) c else c.copy(id = (idx + 1).toLong()) }).size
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
