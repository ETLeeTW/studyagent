package com.example.ui.timetable

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.StudyPlannerApplication
import com.example.data.local.CourseScheduleEntity
import com.example.domain.CsvParseResult
import com.example.domain.CsvTimetableParser
import com.example.util.StudyFormatters
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class TimetableDisplayMode {
  DAILY,
  WEEKLY,
}

@Immutable
data class TimetableUiState(
  val courses: List<CourseScheduleEntity> = emptyList(),
  val selectedDayOfWeek: Int = StudyFormatters.todayDayOfWeek(),
  val displayMode: TimetableDisplayMode = TimetableDisplayMode.DAILY,
  val csvInput: String = "",
  val parsePreview: CsvParseResult? = null,
  val overwriteExisting: Boolean = true,
  val statusMessage: String? = null,
)

class TimetableViewModel(application: Application) : AndroidViewModel(application) {
  private val repository = (application as StudyPlannerApplication).repository

  private val selectedDay = MutableStateFlow(StudyFormatters.todayDayOfWeek())
  private val displayMode = MutableStateFlow(TimetableDisplayMode.DAILY)
  private val csvInput = MutableStateFlow("")
  private val parsePreview = MutableStateFlow<CsvParseResult?>(null)
  private val overwriteExisting = MutableStateFlow(true)
  private val statusMessage = MutableStateFlow<String?>(null)

  val uiState: StateFlow<TimetableUiState> =
    combine(
        repository.allCourses,
        selectedDay,
        displayMode,
        csvInput,
        parsePreview,
        overwriteExisting,
        statusMessage,
      ) { values ->
        @Suppress("UNCHECKED_CAST")
        val courses = values[0] as List<CourseScheduleEntity>
        val day = values[1] as Int
        val mode = values[2] as TimetableDisplayMode
        val csv = values[3] as String
        val preview = values[4] as CsvParseResult?
        val overwrite = values[5] as Boolean
        val msg = values[6] as String?

        TimetableUiState(
          courses = courses,
          selectedDayOfWeek = day,
          displayMode = mode,
          csvInput = csv,
          parsePreview = preview,
          overwriteExisting = overwrite,
          statusMessage = msg,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TimetableUiState(),
      )

  fun selectDay(dayOfWeek: Int) {
    selectedDay.value = dayOfWeek.coerceIn(1, 7)
  }

  fun setDisplayMode(mode: TimetableDisplayMode) {
    displayMode.value = mode
  }

  fun updateCsvInput(text: String) {
    csvInput.value = text
    parsePreview.value = if (text.isBlank()) null else CsvTimetableParser.parse(text)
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
            statusMessage.value = "選擇的檔案沒有內容，請確認為 UTF-8 CSV 檔案。"
          } else {
            updateCsvInput(content)
          }
        }
        .onFailure { err ->
          statusMessage.value = "讀取檔案失敗：${err.localizedMessage ?: "未知錯誤"}"
        }
    }
  }

  fun confirmCsvImport(): Boolean {
    val preview = parsePreview.value ?: return false
    if (preview.courses.isEmpty()) {
      statusMessage.value = "沒有可匯入的有效課程資料"
      return false
    }

    val overwrite = overwriteExisting.value
    viewModelScope.launch {
      repository.importCourses(preview.courses, overwrite = overwrite)
      val firstDay = preview.courses.minOfOrNull { it.dayOfWeek }
      if (firstDay != null) {
        selectedDay.value = firstDay
      }
      csvInput.value = ""
      parsePreview.value = null
      statusMessage.value =
        if (overwrite) {
          "已覆蓋並匯入 ${preview.courses.size} 堂課程"
        } else {
          "已附加匯入 ${preview.courses.size} 堂課程"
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
    viewModelScope.launch {
      repository.addCourse(
        CourseScheduleEntity(
          courseName = trimmed,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMinuteOfDay,
          endMinuteOfDay = endMinuteOfDay,
          classroom = classroom.trim(),
          instructor = instructor.trim(),
          colorIndex = abs(trimmed.hashCode()) % 6,
        )
      )
      selectedDay.value = dayOfWeek
      statusMessage.value = "已新增課程「$trimmed」"
    }
  }

  fun deleteCourse(course: CourseScheduleEntity) {
    viewModelScope.launch {
      repository.deleteCourse(course.id)
      statusMessage.value = "已刪除課程「${course.courseName}」"
    }
  }

  fun clearAllCourses() {
    viewModelScope.launch {
      repository.clearCourses()
      statusMessage.value = "已清空所有課表資料"
    }
  }

  fun clearStatusMessage() {
    statusMessage.value = null
  }
}
