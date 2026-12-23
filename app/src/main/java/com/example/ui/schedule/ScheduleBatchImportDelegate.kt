package com.example.ui.schedule

import android.content.Context
import android.net.Uri
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.repository.StudyRepository
import com.example.domain.ScheduleBatchParser
import com.example.domain.ScheduleImportFormat
import com.example.domain.TaskConflictDetector
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ScheduleBatchImportDelegate(
  private val repository: StudyRepository,
  private val scope: CoroutineScope,
  private val categoriesProvider: () -> List<TaskCategoryEntity>,
  private val activeTasksProvider: () -> List<StudyTaskEntity>,
  private val onImportCompleted: () -> Unit,
  private val onMessage: (String) -> Unit,
) {
  private val _importState = MutableStateFlow(ScheduleImportUiState())
  val importState: StateFlow<ScheduleImportUiState> = _importState.asStateFlow()

  fun updateImportInput(text: String) {
    val liveCategories = categoriesProvider()
    _importState.update { current ->
      current.copy(
        rawInput = text,
        fileMessage = null,
        preview =
          if (text.isBlank()) null
          else ScheduleBatchParser.parse(text, current.selectedFormat, current.syncEnabled, liveCategories),
      )
    }
  }

  fun selectImportFormat(format: ScheduleImportFormat) {
    val liveCategories = categoriesProvider()
    _importState.update { current ->
      current.copy(
        selectedFormat = format,
        preview =
          if (current.rawInput.isBlank()) null
          else ScheduleBatchParser.parse(current.rawInput, format, current.syncEnabled, liveCategories),
      )
    }
  }

  fun setImportSyncEnabled(enabled: Boolean) {
    val liveCategories = categoriesProvider()
    _importState.update { current ->
      current.copy(
        syncEnabled = enabled,
        preview =
          if (current.rawInput.isBlank()) null
          else ScheduleBatchParser.parse(current.rawInput, current.selectedFormat, enabled, liveCategories),
      )
    }
  }

  fun loadSampleCsvImport() {
    val sample = ScheduleBatchParser.sampleCsv()
    val liveCategories = categoriesProvider()
    _importState.update { current ->
      current.copy(
        rawInput = sample,
        selectedFormat = ScheduleImportFormat.CSV,
        fileMessage = "已填入 CSV 排程範例",
        preview = ScheduleBatchParser.parse(sample, ScheduleImportFormat.CSV, current.syncEnabled, liveCategories),
      )
    }
  }

  fun loadSampleJsonImport() {
    val sample = ScheduleBatchParser.sampleJson()
    val liveCategories = categoriesProvider()
    _importState.update { current ->
      current.copy(
        rawInput = sample,
        selectedFormat = ScheduleImportFormat.JSON,
        fileMessage = "已填入 JSON 排程範例",
        preview = ScheduleBatchParser.parse(sample, ScheduleImportFormat.JSON, current.syncEnabled, liveCategories),
      )
    }
  }

  fun readScheduleFileFromUri(context: Context, uri: Uri) {
    scope.launch {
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
            _importState.update {
              it.copy(fileMessage = "選擇的檔案沒有內容，請確認為 UTF-8 CSV 或 JSON 檔案。")
            }
          } else {
            val trimmed = content.removePrefix("\uFEFF").trim()
            val guessedFormat =
              if (trimmed.startsWith("{") || trimmed.startsWith("[")) ScheduleImportFormat.JSON
              else ScheduleImportFormat.CSV
            val liveCategories = categoriesProvider()
            _importState.update { current ->
              current.copy(
                rawInput = content,
                selectedFormat = guessedFormat,
                fileMessage = "已載入檔案（偵測為 ${guessedFormat.label}）",
                preview = ScheduleBatchParser.parse(content, guessedFormat, current.syncEnabled, liveCategories),
              )
            }
          }
        }
        .onFailure { err ->
          _importState.update {
            it.copy(fileMessage = "讀取檔案失敗：${err.localizedMessage ?: "未知錯誤"}")
          }
        }
    }
  }

  fun confirmBatchImport(): Boolean {
    val current = _importState.value
    val tasksToImport =
      current.preview?.tasks.orEmpty().map { it.copy(syncEnabled = current.syncEnabled) }
    if (tasksToImport.isEmpty()) {
      _importState.update { it.copy(fileMessage = "沒有可匯入的有效排程資料") }
      return false
    }

    val precheckAnalysis =
      TaskConflictDetector.analyzeBatchImport(
        candidates = tasksToImport,
        existingTasks = activeTasksProvider(),
      )
    if (precheckAnalysis.uniqueTasks.isEmpty()) {
      _importState.update {
        it.copy(
          fileMessage = "這 ${precheckAnalysis.duplicateCount} 筆排程皆已完全重複，已略過匯入"
        )
      }
      return false
    }

    scope.launch {
      val latestActive = repository.getActiveTasksOnce()
      val analysis =
        TaskConflictDetector.analyzeBatchImport(
          candidates = tasksToImport,
          existingTasks = latestActive,
        )
      analysis.uniqueTasks.forEach { task ->
        repository.saveTask(task)
      }
      val extraRemoved = repository.removeExactDuplicateTasks()
      onImportCompleted()
      _importState.value = ScheduleImportUiState(syncEnabled = current.syncEnabled)
      val skippedTotal = analysis.duplicateCount + extraRemoved
      val importedCount = analysis.uniqueTasks.size
      val baseMessage =
        if (current.syncEnabled && repository.hasCalendarPermissions()) {
          "已批次匯入 $importedCount 筆排程並同步至本機日曆"
        } else {
          "已批次匯入 $importedCount 筆學習排程"
        }
      val details = buildList {
        if (skippedTotal > 0) add("已略過 $skippedTotal 筆重複")
        if (analysis.conflictCount > 0) add("${analysis.conflictCount} 筆時段衝突")
      }
      onMessage(
        if (details.isEmpty()) baseMessage else "$baseMessage（${details.joinToString("、")}）"
      )
    }
    return true
  }
}
