package com.example.ui.timetable

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CourseScheduleEntity
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Calendar

@Composable
internal fun SemesterSelectorRow(
  allSemesters: List<String>,
  selectedSemester: String,
  onSelectSemester: (String) -> Unit,
  onManageSemesters: () -> Unit,
  @Suppress("UNUSED_PARAMETER") onRequestDeleteCurrentSemester: () -> Unit,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    allSemesters.forEach { semester ->
      val isSelected = semester == selectedSemester
      Surface(
        shape = CircleShape,
        color =
          if (isSelected) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainer,
        border =
          if (isSelected) null
          else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier =
          Modifier.minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable { onSelectSemester(semester) }
            .testTag("semester_chip_$semester"),
      ) {
        Text(
          text = semester,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
          color =
            if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier =
        Modifier.minimumInteractiveComponentSize()
          .clip(CircleShape)
          .clickable(onClick = onManageSemesters)
          .testTag("manage_semesters_button"),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Add,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "管理",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SemesterManagerBottomSheet(
  allSemesters: List<String>,
  selectedSemester: String,
  courseCountBySemester: Map<String, Int>,
  semesterWeekNumber: Int? = null,
  semesterStartDateMillis: Long? = null,
  supportsDeviceCalendarSync: Boolean = true,
  onSelectSemester: (String) -> Unit,
  onPickSemesterStartDate: () -> Unit = {},
  onClearSemesterStartDate: () -> Unit = {},
  onExportIcs: () -> Unit = {},
  onExportPng: () -> Unit = {},
  onSharePng: () -> Unit = {},
  onSyncCoursesToCalendar: () -> Unit = {},
  onClearCurrentSemesterCourses: () -> Unit,
  onDeleteSemester: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var newSemesterInput by remember { mutableStateOf("") }
  var showClearConfirm by remember { mutableStateOf(false) }
  var pendingDeleteSemester by remember { mutableStateOf<String?>(null) }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "管理學期",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = newSemesterInput,
          onValueChange = { newSemesterInput = it },
          label = { Text("學期代碼（如 115-1）") },
          singleLine = true,
          modifier = Modifier.weight(1f).testTag("new_semester_input"),
        )
        Button(
          onClick = {
            val trimmed = newSemesterInput.trim()
            if (trimmed.isNotBlank()) {
              onSelectSemester(trimmed)
              newSemesterInput = ""
            }
          },
          enabled = newSemesterInput.isNotBlank(),
          modifier = Modifier.testTag("create_semester_button"),
        ) {
          Text("新增")
        }
      }

      Text(
        text = "現有學期",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        allSemesters.forEach { sem ->
          val isSelected = sem == selectedSemester
          val count = courseCountBySemester[sem] ?: 0
          Surface(
            shape = MaterialTheme.shapes.medium,
            color =
              if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column {
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onSelectSemester(sem) }
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = if (isSelected) "$sem（目前檢視）" else sem,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "$count 堂課程",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(
                  onClick = {
                    pendingDeleteSemester = if (pendingDeleteSemester == sem) null else sem
                  },
                  modifier = Modifier.testTag("delete_semester_$sem"),
                ) {
                  Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "刪除學期 $sem",
                    tint = MaterialTheme.colorScheme.error,
                  )
                }
              }
              if (pendingDeleteSemester == sem) {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, bottom = 10.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "確定刪除整學期與 $count 堂課程？",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(onClick = { pendingDeleteSemester = null }) { Text("取消") }
                  Button(
                    onClick = {
                      onDeleteSemester(sem)
                      pendingDeleteSemester = null
                    },
                    colors =
                      ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_semester_$sem"),
                  ) {
                    Text("刪除")
                  }
                }
              }
            }
          }
        }
      }

      if (!showClearConfirm) {
        OutlinedButton(
          onClick = { showClearConfirm = true },
          modifier = Modifier.fillMaxWidth().testTag("clear_semester_button"),
        ) {
          Text("清空 $selectedSemester 課表", color = MaterialTheme.colorScheme.error)
        }
      } else {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "確定清空 $selectedSemester？",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { showClearConfirm = false }) {
              Text("取消")
            }
            Button(
              onClick = {
                onClearCurrentSemesterCourses()
                showClearConfirm = false
              },
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.error
                ),
              modifier = Modifier.testTag("confirm_clear_semester_button"),
            ) {
              Text("確定")
            }
          }
        }
      }

      HorizontalDivider()

      Text(
        text = "週次與課表匯出工具",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
      )

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (semesterWeekNumber != null) "目前學期：第 $semesterWeekNumber 週"
                else "學期開學日（顯示週次）",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (semesterStartDateMillis != null)
                  "開學日：${StudyFormatters.formatDateOnly(semesterStartDateMillis)}"
                else "設定開學第一天，即可於首頁與課表顯示週次",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (semesterStartDateMillis != null) {
              TextButton(onClick = onClearSemesterStartDate) { Text("清除") }
            }
            TextButton(
              onClick = onPickSemesterStartDate,
              modifier = Modifier.testTag("pick_semester_start_date_button"),
            ) {
              Text(if (semesterStartDateMillis != null) "變更" else "設定日期")
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onExportIcs,
          modifier = Modifier.weight(1f).testTag("export_ics_button"),
        ) {
          Icon(imageVector = Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("匯出 .ics")
        }
        if (supportsDeviceCalendarSync) {
          OutlinedButton(
            onClick = onSyncCoursesToCalendar,
            modifier = Modifier.weight(1f).testTag("sync_courses_calendar_button"),
          ) {
            Icon(imageVector = Icons.Default.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("寫入系統日曆")
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onExportPng,
          modifier = Modifier.weight(1f).testTag("export_png_button"),
        ) {
          Icon(imageVector = Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("存成 PNG 課表")
        }
        OutlinedButton(
          onClick = onSharePng,
          modifier = Modifier.weight(1f).testTag("share_png_button"),
        ) {
          Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("分享課表圖片")
        }
      }

      OutlinedButton(
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
      ) {
        Text("完成")
      }
    }
  }
}

@Composable
internal fun DaySelectorRow(
  selectedDay: Int,
  courses: List<CourseScheduleEntity>,
  onSelectDay: (Int) -> Unit,
) {
  val today = remember { StudyFormatters.todayDayOfWeek() }
  val coursesByDay = remember(courses) { courses.groupBy { it.dayOfWeek } }
  Row(
    modifier =
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    (1..7).forEach { day ->
      val isSelected = selectedDay == day
      val hasCourses = !coursesByDay[day].isNullOrEmpty()
      Surface(
        modifier =
          Modifier.weight(1f)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onSelectDay(day) }
            .testTag("day_tab_$day"),
        shape = RoundedCornerShape(18.dp),
        color =
          if (isSelected) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainer,
        border =
          if (!isSelected && day == today) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
          else null,
      ) {
        Column(
          modifier = Modifier.padding(vertical = 10.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Text(
            text = StudyFormatters.dayOfWeekShortLabel(day),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (isSelected || day == today) FontWeight.Bold else FontWeight.Medium,
            color =
              if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurface,
          )
          Box(
            modifier =
              Modifier.size(5.dp)
                .clip(CircleShape)
                .background(
                  when {
                    hasCourses && isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    hasCourses -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                  }
                )
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CourseCard(
  course: CourseScheduleEntity,
  conflictCount: Int = 0,
  onClick: () -> Unit = {},
  onRequestDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accentColor =
    StudySemanticColors.courseColor(course.colorIndex, LocalIsDarkTheme.current)
      .copy(alpha = if (LocalIsDarkTheme.current) 0.85f else 1f)
  val durationMin = (course.endMinuteOfDay - course.startMinuteOfDay).coerceAtLeast(30)
  val minCardHeight =
    when {
      durationMin >= 150 -> 108.dp
      durationMin >= 100 -> 88.dp
      else -> 72.dp
    }
  val durationBadge = StudyFormatters.formatDurationMinutes(durationMin)

  Box(
    modifier =
      modifier.fillMaxWidth()
        .defaultMinSize(minHeight = minCardHeight)
        .combinedClickable(
          onClick = onClick,
          onLongClick = onRequestDelete,
        )
        .testTag("course_card_${course.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.width(58.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay),
          style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
          fontWeight = FontWeight.ExtraBold,
          color = accentColor,
        )
        Text(
          text = StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay),
          style = MonoBadgeTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        )
      }

      Box(
        modifier =
          Modifier.width(4.dp)
            .height((minCardHeight - 28.dp).coerceAtLeast(44.dp))
            .clip(CircleShape)
            .background(accentColor)
      )

      Spacer(modifier = Modifier.width(12.dp))

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = course.courseName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (conflictCount > 0) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("course_conflict_badge_${course.id}"),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                  Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "衝堂 $conflictCount 堂",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(12.dp),
                  )
                  Text(
                    text = "衝堂 $conflictCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                  )
                }
              }
            }
            Surface(
              shape = CircleShape,
              color = accentColor.copy(alpha = 0.16f),
            ) {
              Text(
                text = durationBadge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (course.classroom.isNotBlank()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = course.classroom,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (course.instructor.isNotBlank()) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = course.instructor,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          if (course.credits > 0f) {
            val creditStr =
              if (course.credits % 1f == 0f) "${course.credits.toInt()}" else "%.1f".format(course.credits)
            Text(
              text = "${creditStr}學分",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold,
            )
          }
          if (course.absenceCount > 0 || course.maxAbsenceLimit > 0) {
            val isWarn = course.maxAbsenceLimit > 0 && course.absenceCount >= course.maxAbsenceLimit
            Surface(
              shape = CircleShape,
              color =
                if (isWarn) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
              modifier = Modifier.testTag("course_absence_badge_${course.id}"),
            ) {
              Text(
                text =
                  if (course.maxAbsenceLimit > 0) "缺 ${course.absenceCount}/${course.maxAbsenceLimit}"
                  else "缺 ${course.absenceCount}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color =
                  if (isWarn) MaterialTheme.colorScheme.onErrorContainer
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun WeeklyGridOverview(
  courses: List<CourseScheduleEntity>,
  timelineMode: Boolean = false,
  onToggleTimelineMode: (Boolean) -> Unit = {},
  onExportPng: () -> Unit = {},
  onSharePng: () -> Unit = {},
  onSelectDay: (Int) -> Unit,
  onCourseClick: (CourseScheduleEntity) -> Unit = {},
) {
  val coursesByDay = remember(courses) { courses.groupBy { it.dayOfWeek } }
  val todayIso = remember { StudyFormatters.todayDayOfWeek() }

  Column(modifier = Modifier.fillMaxSize()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = !timelineMode,
            onClick = { onToggleTimelineMode(false) },
            leadingIcon = {
              Icon(imageVector = Icons.Default.ViewColumn, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text("精簡欄", maxLines = 1, softWrap = false) },
            modifier = Modifier.testTag("weekly_mode_compact"),
          )
          FilterChip(
            selected = timelineMode,
            onClick = { onToggleTimelineMode(true) },
            leadingIcon = {
              Icon(imageVector = Icons.Default.ViewTimeline, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            label = { Text("時間軸格線", maxLines = 1, softWrap = false) },
            modifier = Modifier.testTag("weekly_mode_timeline"),
          )
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(
            onClick = onExportPng,
            modifier = Modifier.size(48.dp).testTag("weekly_export_png_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Image,
              contentDescription = "匯出週課表圖片",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(
            onClick = onSharePng,
            modifier = Modifier.size(48.dp).testTag("weekly_share_png_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Share,
              contentDescription = "分享週課表圖片",
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
      Text(
        text = "左右滑動可檢視完整週一至週日課表",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    if (!timelineMode) {
      Row(
        modifier =
          Modifier.fillMaxSize()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        (1..7).forEach { day ->
          val dayCourses = coursesByDay[day].orEmpty()
          Column(
            modifier =
              Modifier.width(148.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onSelectDay(day) }
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = StudyFormatters.dayOfWeekLabel(day),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color =
                if (day == todayIso) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
            if (dayCourses.isEmpty()) {
              Text(
                text = "無課程",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              dayCourses.forEach { course ->
                val accent = StudySemanticColors.courseColor(course.colorIndex, LocalIsDarkTheme.current)
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = accent.copy(alpha = 0.14f),
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(MaterialTheme.shapes.small)
                      .clickable { onCourseClick(course) }
                      .testTag("weekly_course_${course.id}"),
                ) {
                  Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                      text =
                        "${StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay)}–${StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay)}",
                      style = MonoBadgeTextStyle,
                      color = accent,
                    )
                    Text(
                      text = course.courseName,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (course.classroom.isNotBlank()) {
                      Text(
                        text = course.classroom,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    } else {
      val startHour =
        remember(courses) {
          ((courses.minOfOrNull { it.startMinuteOfDay } ?: (8 * 60)) / 60).coerceIn(6, 8)
        }
      val endHour =
        remember(courses) {
          (((courses.maxOfOrNull { it.endMinuteOfDay } ?: (21 * 60)) + 59) / 60).coerceIn(18, 22)
        }
      val hourHeight = 58.dp
      val totalHours = (endHour - startHour).coerceAtLeast(8)
      val totalGridHeight = hourHeight * totalHours
      val nowMinuteOfDay = remember {
        val cal = Calendar.getInstance()
        cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
      }
      val horizontalScrollState = rememberScrollState()
      val verticalScrollState = rememberScrollState()

      Row(
        modifier =
          Modifier.fillMaxSize()
            .verticalScroll(verticalScrollState)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("weekly_timeline_grid"),
      ) {
        // Hour ruler column
        Column(modifier = Modifier.width(40.dp).padding(top = 34.dp)) {
          (startHour until endHour).forEach { hour ->
            Box(modifier = Modifier.height(hourHeight), contentAlignment = Alignment.TopStart) {
              Text(
                text = String.format("%02d:00", hour),
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        // 7-day proportional columns
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(horizontalScrollState),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          (1..7).forEach { day ->
            val dayCourses = coursesByDay[day].orEmpty()
            val isToday = day == todayIso
            Column(modifier = Modifier.width(108.dp)) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color =
                  if (isToday) MaterialTheme.colorScheme.primaryContainer
                  else MaterialTheme.colorScheme.surfaceContainer,
                modifier =
                  Modifier.fillMaxWidth()
                    .height(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectDay(day) },
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = StudyFormatters.dayOfWeekLabel(day),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color =
                      if (isToday) MaterialTheme.colorScheme.onPrimaryContainer
                      else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }

              Spacer(modifier = Modifier.height(4.dp))

              Box(
                modifier =
                  Modifier.fillMaxWidth()
                    .height(totalGridHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
              ) {
                // Hour lines
                Column(modifier = Modifier.fillMaxSize()) {
                  repeat(totalHours) {
                    Box(modifier = Modifier.fillMaxWidth().height(hourHeight)) {
                      HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                      )
                    }
                  }
                }

                // Course blocks positioned by startMinuteOfDay & duration
                dayCourses.forEach { course ->
                  val startOffsetHours = (course.startMinuteOfDay - startHour * 60) / 60f
                  val durationHours = ((course.endMinuteOfDay - course.startMinuteOfDay).coerceAtLeast(30)) / 60f
                  if (startOffsetHours >= 0f) {
                    val accent = StudySemanticColors.courseColor(course.colorIndex, LocalIsDarkTheme.current)
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = accent.copy(alpha = 0.18f),
                      border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                      modifier =
                        Modifier.fillMaxWidth()
                          .padding(horizontal = 3.dp)
                          .offset(y = hourHeight * startOffsetHours)
                          .height((hourHeight * durationHours).coerceAtLeast(34.dp))
                          .clip(RoundedCornerShape(10.dp))
                          .clickable { onCourseClick(course) }
                          .testTag("timeline_course_${course.id}"),
                    ) {
                      Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                        Text(
                          text = course.courseName,
                          style = MaterialTheme.typography.labelMedium,
                          fontWeight = FontWeight.Bold,
                          maxLines = 3,
                          overflow = TextOverflow.Ellipsis,
                        )
                        if (course.classroom.isNotBlank() && durationHours >= 1f) {
                          Text(
                            text = course.classroom,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                      }
                    }
                  }
                }

                // Live current-time horizontal bar on today's column
                if (isToday && nowMinuteOfDay in (startHour * 60)..(endHour * 60)) {
                  val nowOffsetHours = (nowMinuteOfDay - startHour * 60) / 60f
                  Box(
                    modifier =
                      Modifier.fillMaxWidth()
                        .offset(y = hourHeight * nowOffsetHours)
                        .height(2.dp)
                        .background(MaterialTheme.colorScheme.error)
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun EmptyTimetableCard(
  selectedSemester: String,
  onOpenCsvImport: () -> Unit,
  onLoadSampleDirectly: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "匯入 $selectedSemester 課表",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = "CSV：課程,星期,開始,結束,教室,教師",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onOpenCsvImport,
          modifier = Modifier.weight(1f).testTag("empty_csv_import_button"),
        ) {
          Icon(imageVector = Icons.Default.UploadFile, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("匯入 CSV")
        }
        OutlinedButton(
          onClick = onLoadSampleDirectly,
          modifier = Modifier.weight(1f).testTag("load_sample_csv_button"),
        ) {
          Text("範例")
        }
      }
    }
  }
}
