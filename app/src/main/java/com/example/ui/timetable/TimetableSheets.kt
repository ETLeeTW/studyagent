package com.example.ui.timetable

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CourseScheduleEntity
import com.example.domain.CsvParseResult
import com.example.domain.CsvTimetableParser
import com.example.domain.TaskConflictDetector
import com.example.util.StudyFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CsvImportBottomSheet(
  selectedSemester: String,
  csvInput: String,
  parsePreview: CsvParseResult?,
  overwriteExisting: Boolean,
  existingSemesterCourses: List<CourseScheduleEntity> = emptyList(),
  onCsvInputChange: (String) -> Unit,
  onPickCsvFile: () -> Unit,
  onLoadSample: () -> Unit,
  onOverwriteChange: (Boolean) -> Unit,
  onConfirmImport: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "匯入 $selectedSemester 課表",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "課程,星期,開始,結束,教室,教師",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onPickCsvFile,
          modifier = Modifier.weight(1f).testTag("pick_csv_file_button"),
        ) {
          Icon(imageVector = Icons.Default.FileOpen, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("選擇檔案")
        }
        TextButton(
          onClick = onLoadSample,
          modifier = Modifier.testTag("sheet_load_sample_button"),
        ) {
          Text("範例")
        }
      }

      OutlinedTextField(
        value = csvInput,
        onValueChange = onCsvInputChange,
        label = { Text("CSV 內容") },
        minLines = 4,
        maxLines = 7,
        modifier = Modifier.fillMaxWidth().testTag("csv_text_input"),
      )

      if (parsePreview != null) {
        val previewConflictCount =
          remember(parsePreview, overwriteExisting, existingSemesterCourses, selectedSemester) {
            val base = if (overwriteExisting) emptyList() else existingSemesterCourses
            val merged =
              (base + parsePreview.courses.map { it.copy(semester = selectedSemester) }).mapIndexed { idx, c ->
                if (c.id > 0L) c else c.copy(id = (idx + 10_000).toLong())
              }
            TaskConflictDetector.computeCourseConflicts(merged).size
          }
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "即時預覽：共解析 ${parsePreview.courses.size} 堂課",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            if (previewConflictCount > 0) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth().testTag("course_import_conflict_notice"),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = "偵測到 $previewConflictCount 堂課程時間衝堂",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
              }
            }
            parsePreview.errors.take(3).forEach { err ->
              Text(
                text = "• $err",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }
            parsePreview.courses.take(5).forEach { course ->
              Text(
                text =
                  "${StudyFormatters.dayOfWeekLabel(course.dayOfWeek)} ${StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay)}-${StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay)}  ${course.courseName} ${if (course.classroom.isNotBlank()) "(${course.classroom})" else ""}",
                style = MaterialTheme.typography.bodyMedium,
              )
            }
            if (parsePreview.courses.size > 5) {
              Text(
                text = "…還有 ${parsePreview.courses.size - 5} 堂課程",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "覆蓋現有課表",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f),
        )
        Switch(
          checked = overwriteExisting,
          thumbContent = {
            Icon(
              imageVector = if (overwriteExisting) Icons.Default.Check else Icons.Default.Close,
              contentDescription = null,
              modifier = Modifier.size(SwitchDefaults.IconSize),
            )
          },
          onCheckedChange = onOverwriteChange,
          modifier = Modifier.testTag("overwrite_timetable_switch"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
          Text("取消")
        }
        Button(
          onClick = onConfirmImport,
          enabled = (parsePreview?.courses?.isNotEmpty() == true),
          modifier = Modifier.weight(1f).testTag("confirm_csv_import_button"),
        ) {
          Text("確認匯入")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddCourseBottomSheet(
  selectedSemester: String,
  initialDay: Int,
  existingSemesterCourses: List<CourseScheduleEntity> = emptyList(),
  onDismiss: () -> Unit,
  onSave: (
    courseName: String,
    dayOfWeek: Int,
    startMinute: Int,
    endMinute: Int,
    classroom: String,
    instructor: String,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var courseName by remember { mutableStateOf("") }
  var dayOfWeek by remember { mutableIntStateOf(initialDay) }
  var startTimeText by remember { mutableStateOf("09:10") }
  var endTimeText by remember { mutableStateOf("11:00") }
  var classroom by remember { mutableStateOf("") }
  var instructor by remember { mutableStateOf("") }

  val startMin = CsvTimetableParser.parseTimeToMinutes(startTimeText)
  val endMin = CsvTimetableParser.parseTimeToMinutes(endTimeText)
  val isValid = courseName.isNotBlank() && startMin != null && endMin != null && endMin > startMin
  val conflicts =
    remember(selectedSemester, dayOfWeek, startMin, endMin, existingSemesterCourses) {
      if (startMin != null && endMin != null && endMin > startMin) {
        TaskConflictDetector.findCourseConflictsForCandidate(
          semester = selectedSemester,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMin,
          endMinuteOfDay = endMin,
          existingCourses = existingSemesterCourses,
        )
      } else {
        emptyList()
      }
    }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "新增課程 ($selectedSemester)",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      OutlinedTextField(
        value = courseName,
        onValueChange = { courseName = it },
        label = { Text("課程名稱") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
      Text("星期", style = MaterialTheme.typography.labelLarge)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        (1..7).forEach { day ->
          FilterChip(
            selected = dayOfWeek == day,
            onClick = { dayOfWeek = day },
            label = { Text(StudyFormatters.dayOfWeekLabel(day)) },
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = startTimeText,
          onValueChange = { startTimeText = it },
          label = { Text("開始 (HH:mm)") },
          singleLine = true,
          isError = startMin == null,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = endTimeText,
          onValueChange = { endTimeText = it },
          label = { Text("結束 (HH:mm)") },
          singleLine = true,
          isError = endMin == null || (startMin != null && endMin <= startMin),
          modifier = Modifier.weight(1f),
        )
      }
      if (conflicts.isNotEmpty()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier.fillMaxWidth().testTag("course_conflict_warning_card"),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.WarningAmber,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                "此時段與「${conflicts.take(2).joinToString("、") { it.courseName }}」衝堂（仍可儲存）",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
          }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = classroom,
          onValueChange = { classroom = it },
          label = { Text("教室") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = instructor,
          onValueChange = { instructor = it },
          label = { Text("教師") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
          Text("取消")
        }
        Button(
          onClick = {
            if (isValid && startMin != null && endMin != null) {
              onSave(courseName, dayOfWeek, startMin, endMin, classroom, instructor)
            }
          },
          enabled = isValid,
          modifier = Modifier.weight(1f),
        ) {
          Text("儲存課程")
        }
      }
    }
  }
}
