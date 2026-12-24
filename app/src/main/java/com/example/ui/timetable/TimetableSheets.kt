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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.local.StudyTaskEntity
import com.example.domain.CsvParseResult
import com.example.domain.CsvTimetableParser
import com.example.domain.TaskConflictDetector
import com.example.ui.theme.MonoBadgeTextStyle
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
internal fun CourseDetailBottomSheet(
  course: CourseScheduleEntity,
  focusMinutes: Int,
  unfinishedTasks: List<StudyTaskEntity>,
  onAdjustAbsence: (Int) -> Unit = {},
  onEditCourse: () -> Unit,
  onDeleteCourse: () -> Unit,
  onCreateTaskForCourse: (String) -> Unit,
  onStartPomodoroForCourse: (courseName: String, taskId: Long?) -> Unit = { _, _ -> },
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .testTag("course_detail_sheet"),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = course.courseName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text =
              "${course.semester} · ${StudyFormatters.dayOfWeekLabel(course.dayOfWeek)} ${StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay)}–${StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay)}",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        IconButton(
          onClick = onDeleteCourse,
          modifier = Modifier.testTag("course_detail_delete_button"),
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "刪除課程",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }

      if (course.classroom.isNotBlank() || course.instructor.isNotBlank()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (course.classroom.isNotBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.LocationOn,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
                Text("上課教室：${course.classroom}", style = MaterialTheme.typography.bodyMedium)
              }
            }
            if (course.instructor.isNotBlank()) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Person,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
                Text("授課教師：${course.instructor}", style = MaterialTheme.typography.bodyMedium)
              }
            }
          }
        }
      }

      if (course.credits > 0f || course.targetScore.isNotBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (course.credits > 0f) {
            val creditStr =
              if (course.credits % 1f == 0f) "${course.credits.toInt()}" else "%.1f".format(course.credits)
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.School,
                  contentDescription = null,
                  modifier = Modifier.size(14.dp),
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text = "$creditStr 學分",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }
          if (course.targetScore.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
              Text(
                text = "目標成績：${course.targetScore}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
      }

      Surface(
        shape = MaterialTheme.shapes.medium,
        color =
          if (course.maxAbsenceLimit > 0 && course.absenceCount >= course.maxAbsenceLimit)
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
          else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("course_absence_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Default.EventBusy,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint =
                  if (course.maxAbsenceLimit > 0 && course.absenceCount >= course.maxAbsenceLimit)
                    MaterialTheme.colorScheme.error
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "缺課紀錄：${course.absenceCount} 次",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
              )
            }
            val limitHint =
              if (course.maxAbsenceLimit > 0) {
                val remain = course.maxAbsenceLimit - course.absenceCount
                if (remain <= 0) "已達／超過缺課上限 ${course.maxAbsenceLimit} 次"
                else "上限 ${course.maxAbsenceLimit} 次 · 還可請假 $remain 次"
              } else {
                "尚未設定扣考／缺課上限（可在編輯課程設定）"
              }
            Text(
              text = limitHint,
              style = MaterialTheme.typography.labelSmall,
              color =
                if (course.maxAbsenceLimit > 0 && course.absenceCount >= course.maxAbsenceLimit)
                  MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = { onAdjustAbsence(-1) },
              enabled = course.absenceCount > 0,
              modifier = Modifier.testTag("course_absence_dec_button"),
            ) {
              Icon(imageVector = Icons.Default.Remove, contentDescription = "減少缺課次數")
            }
            IconButton(
              onClick = { onAdjustAbsence(1) },
              modifier = Modifier.testTag("course_absence_inc_button"),
            ) {
              Icon(imageVector = Icons.Default.Add, contentDescription = "增加一次缺課")
            }
          }
        }
      }

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.Timer,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text("本科累計專注", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          }
          Text(
            text = if (focusMinutes > 0) "${focusMinutes} 分鐘" else "尚無紀錄",
            style = MonoBadgeTextStyle,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }

      Text(
        text = "相關待辦排程（${unfinishedTasks.size} 項未完成）",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )
      if (unfinishedTasks.isEmpty()) {
        Text(
          text = "目前沒有未完成的作業或考試，點下方即可快速建立。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          unfinishedTasks.take(4).forEach { task ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceContainer,
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onStartPomodoroForCourse(course.courseName, task.id) }
                  .testTag("course_task_start_pomodoro_${task.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.Schedule,
                      contentDescription = null,
                      modifier = Modifier.size(13.dp),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = StudyFormatters.formatDateTime(task.dueTimeMillis),
                      style = MonoBadgeTextStyle,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Icon(
                  imageVector = Icons.Default.PlayArrow,
                  contentDescription = "從此任務啟動番茄鐘",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      HorizontalDivider()

      Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = {
            onStartPomodoroForCourse(course.courseName, unfinishedTasks.firstOrNull()?.id)
          },
          modifier = Modifier.fillMaxWidth().testTag("course_detail_start_pomodoro_button"),
        ) {
          Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            if (unfinishedTasks.isNotEmpty()) "從該科啟動番茄鐘（${unfinishedTasks.first().title}）"
            else "從「${course.courseName}」啟動番茄鐘"
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onEditCourse,
            modifier = Modifier.weight(1f).testTag("course_detail_edit_button"),
          ) {
            Icon(imageVector = Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("編輯課程")
          }
          FilledTonalButton(
            onClick = { onCreateTaskForCourse(course.courseName) },
            modifier = Modifier.weight(1f).testTag("course_detail_add_task_button"),
          ) {
            Icon(imageVector = Icons.Default.AddTask, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("新增作業／考試")
          }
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
  existingCourse: CourseScheduleEntity? = null,
  existingSemesterCourses: List<CourseScheduleEntity> = emptyList(),
  onDismiss: () -> Unit,
  onSave: (
    courseName: String,
    dayOfWeek: Int,
    startMinute: Int,
    endMinute: Int,
    classroom: String,
    instructor: String,
    credits: Float,
    maxAbsenceLimit: Int,
    targetScore: String,
  ) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var courseName by remember(existingCourse) { mutableStateOf(existingCourse?.courseName ?: "") }
  var dayOfWeek by remember(existingCourse, initialDay) {
    mutableIntStateOf(existingCourse?.dayOfWeek ?: initialDay)
  }
  var startTimeText by remember(existingCourse) {
    mutableStateOf(
      existingCourse?.let { StudyFormatters.formatMinuteOfDay(it.startMinuteOfDay) } ?: "09:10"
    )
  }
  var endTimeText by remember(existingCourse) {
    mutableStateOf(
      existingCourse?.let { StudyFormatters.formatMinuteOfDay(it.endMinuteOfDay) } ?: "11:00"
    )
  }
  var classroom by remember(existingCourse) { mutableStateOf(existingCourse?.classroom ?: "") }
  var instructor by remember(existingCourse) { mutableStateOf(existingCourse?.instructor ?: "") }
  var creditsText by remember(existingCourse) {
    mutableStateOf(
      existingCourse?.takeIf { it.credits > 0f }?.let {
        if (it.credits % 1f == 0f) it.credits.toInt().toString() else it.credits.toString()
      } ?: ""
    )
  }
  var maxAbsenceText by remember(existingCourse) {
    mutableStateOf(
      existingCourse?.takeIf { it.maxAbsenceLimit > 0 }?.maxAbsenceLimit?.toString() ?: ""
    )
  }
  var targetScore by remember(existingCourse) { mutableStateOf(existingCourse?.targetScore ?: "") }

  val startMin = CsvTimetableParser.parseTimeToMinutes(startTimeText)
  val endMin = CsvTimetableParser.parseTimeToMinutes(endTimeText)
  val isValid = courseName.isNotBlank() && startMin != null && endMin != null && endMin > startMin
  val conflicts =
    remember(selectedSemester, dayOfWeek, startMin, endMin, existingCourse, existingSemesterCourses) {
      if (startMin != null && endMin != null && endMin > startMin) {
        TaskConflictDetector.findCourseConflictsForCandidate(
          semester = selectedSemester,
          dayOfWeek = dayOfWeek,
          startMinuteOfDay = startMin,
          endMinuteOfDay = endMin,
          excludeCourseId = existingCourse?.id,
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
        text =
          if (existingCourse == null) "新增課程 ($selectedSemester)"
          else "編輯課程 ($selectedSemester)",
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
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = creditsText,
          onValueChange = { creditsText = it },
          label = { Text("學分") },
          placeholder = { Text("如 3") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.weight(1f).testTag("course_credits_input"),
        )
        OutlinedTextField(
          value = maxAbsenceText,
          onValueChange = { maxAbsenceText = it.filter { ch -> ch.isDigit() } },
          label = { Text("缺課上限") },
          placeholder = { Text("如 4") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(1f).testTag("course_max_absence_input"),
        )
        OutlinedTextField(
          value = targetScore,
          onValueChange = { targetScore = it },
          label = { Text("目標成績") },
          placeholder = { Text("如 A+") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("course_target_score_input"),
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
              onSave(
                courseName,
                dayOfWeek,
                startMin,
                endMin,
                classroom,
                instructor,
                creditsText.trim().toFloatOrNull()?.coerceAtLeast(0f) ?: 0f,
                maxAbsenceText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0,
                targetScore.trim(),
              )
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
