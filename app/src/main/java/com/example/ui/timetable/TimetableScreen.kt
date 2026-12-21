package com.example.ui.timetable

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.CourseScheduleEntity
import com.example.domain.CsvTimetableParser
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.HorizontalDivider
import com.example.ui.components.ExpressiveSegmentedSwipeItem

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimetableScreen(
  viewModel: TimetableViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  var showCsvImportSheet by remember { mutableStateOf(false) }
  var showAddCourseSheet by remember { mutableStateOf(false) }
  var showSemesterManagerSheet by remember { mutableStateOf(false) }
  var showDeleteCurrentSemesterDialog by remember { mutableStateOf(false) }
  var pendingDeleteCourse by remember { mutableStateOf<CourseScheduleEntity?>(null) }

  val csvPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.readCsvFromUri(context, uri)
      }
    }

  LaunchedEffect(uiState.statusMessage) {
    uiState.statusMessage?.let {
      snackbarHostState.showSnackbar(it)
      viewModel.clearStatusMessage()
    }
  }

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      MediumFlexibleTopAppBar(
        title = {
          Text(
            text = "課表",
            fontWeight = FontWeight.ExtraBold,
          )
        },
        subtitle = {
          Text(
            text = "${uiState.selectedSemester} · ${uiState.courses.size} 堂",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        },
        scrollBehavior = scrollBehavior,
        actions = {
          IconButton(
            onClick = {
              val nextMode =
                if (uiState.displayMode == TimetableDisplayMode.DAILY) TimetableDisplayMode.WEEKLY
                else TimetableDisplayMode.DAILY
              viewModel.setDisplayMode(nextMode)
            },
            modifier = Modifier.testTag("toggle_timetable_view_button"),
          ) {
            Icon(
              imageVector =
                if (uiState.displayMode == TimetableDisplayMode.DAILY)
                  Icons.Default.CalendarViewWeek
                else Icons.Default.ViewDay,
              contentDescription = "切換每日或每週總覽模式",
            )
          }
          IconButton(
            onClick = { showCsvImportSheet = true },
            modifier = Modifier.testTag("open_csv_import_button"),
          ) {
            Icon(
              imageVector = Icons.Default.UploadFile,
              contentDescription = "匯入 CSV 課表",
            )
          }
          IconButton(
            onClick = { showAddCourseSheet = true },
            modifier = Modifier.testTag("add_course_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "手動新增課程",
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
    ) {
      // Semester selector chip row
      SemesterSelectorRow(
        allSemesters = uiState.allSemesters,
        selectedSemester = uiState.selectedSemester,
        onSelectSemester = viewModel::selectSemester,
        onManageSemesters = { showSemesterManagerSheet = true },
        onRequestDeleteCurrentSemester = { showDeleteCurrentSemesterDialog = true },
      )

      if (uiState.displayMode == TimetableDisplayMode.DAILY) {
        DaySelectorRow(
          selectedDay = uiState.selectedDayOfWeek,
          courses = uiState.courses,
          onSelectDay = viewModel::selectDay,
        )
      }

      if (uiState.courses.isEmpty()) {
        EmptyTimetableCard(
          selectedSemester = uiState.selectedSemester,
          onOpenCsvImport = { showCsvImportSheet = true },
          onLoadSampleDirectly = {
            viewModel.loadSampleCsv()
            showCsvImportSheet = true
          },
          modifier = Modifier.padding(16.dp),
        )
      } else if (uiState.displayMode == TimetableDisplayMode.DAILY) {
        val dayCourses =
          remember(uiState.courses, uiState.selectedDayOfWeek) {
            uiState.courses
              .filter { it.dayOfWeek == uiState.selectedDayOfWeek }
              .sortedBy { it.startMinuteOfDay }
          }
        if (dayCourses.isEmpty()) {
          Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "${StudyFormatters.dayOfWeekLabel(uiState.selectedDayOfWeek)}無課程",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            dayCourses.forEachIndexed { idx, course ->
              if (idx > 0) {
                val prev = dayCourses[idx - 1]
                val gapMinutes = course.startMinuteOfDay - prev.endMinuteOfDay
                if (gapMinutes >= 40) {
                  item(key = "gap_${prev.id}_${course.id}") {
                    val gapLabel =
                      when {
                        prev.endMinuteOfDay <= 12 * 60 + 15 && course.startMinuteOfDay >= 13 * 60 ->
                          "午休空堂 · ${StudyFormatters.formatDurationMinutes(gapMinutes)}"
                        else -> "空堂 · ${StudyFormatters.formatDurationMinutes(gapMinutes)}"
                      }
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp, horizontal = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                      )
                      Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                      ) {
                        Text(
                          text = gapLabel,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                      }
                      HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                      )
                    }
                  }
                }
              }
              item(key = course.id) {
                ExpressiveSegmentedSwipeItem(
                  index = idx,
                  totalCount = dayCourses.size,
                  onSwipeRemove = { viewModel.deleteCourse(course) },
                  containerColor = MaterialTheme.colorScheme.surfaceContainer,
                  tonalElevation = 1.dp,
                  removeLabel = "刪除",
                  swipeTestTag = "course_swipe_${course.id}",
                  modifier = Modifier.animateItem(),
                ) { _ ->
                  CourseCard(
                    course = course,
                    onRequestDelete = { pendingDeleteCourse = course },
                  )
                }
              }
            }
          }
        }
      } else {
        WeeklyGridOverview(
          courses = uiState.courses,
          onSelectDay = { day ->
            viewModel.selectDay(day)
            viewModel.setDisplayMode(TimetableDisplayMode.DAILY)
          },
        )
      }
    }
  }

  val courseToDelete = pendingDeleteCourse
  if (courseToDelete != null) {
    AlertDialog(
      onDismissRequest = { pendingDeleteCourse = null },
      title = { Text("刪除課程") },
      text = {
        Text(
          "確定要刪除「${courseToDelete.courseName}」（${StudyFormatters.formatMinuteOfDay(courseToDelete.startMinuteOfDay)}–${StudyFormatters.formatMinuteOfDay(courseToDelete.endMinuteOfDay)}）嗎？"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteCourse(courseToDelete)
            pendingDeleteCourse = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_delete_course_${courseToDelete.id}"),
        ) {
          Text("確定刪除")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteCourse = null }) { Text("取消") }
      },
    )
  }

  if (showDeleteCurrentSemesterDialog) {
    AlertDialog(
      onDismissRequest = { showDeleteCurrentSemesterDialog = false },
      title = { Text("刪除整學期課表") },
      text = {
        Text(
          "確定要刪除「${uiState.selectedSemester}」與該學期的 ${uiState.courses.size} 堂課程嗎？此操作無法復原。"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteEntireSemester(uiState.selectedSemester)
            showDeleteCurrentSemesterDialog = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_delete_current_semester_dialog_button"),
        ) {
          Text("確定刪除")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteCurrentSemesterDialog = false }) { Text("取消") }
      },
    )
  }

  if (showSemesterManagerSheet) {
    val courseCountBySemester =
      remember(uiState.allCourses) {
        uiState.allCourses.groupingBy { it.semester }.eachCount()
      }
    SemesterManagerBottomSheet(
      allSemesters = uiState.allSemesters,
      selectedSemester = uiState.selectedSemester,
      courseCountBySemester = courseCountBySemester,
      onSelectSemester = viewModel::selectSemester,
      onClearCurrentSemesterCourses = viewModel::clearAllCoursesForCurrentSemester,
      onDeleteSemester = viewModel::deleteEntireSemester,
      onDismiss = { showSemesterManagerSheet = false },
    )
  }

  if (showCsvImportSheet) {
    CsvImportBottomSheet(
      selectedSemester = uiState.selectedSemester,
      csvInput = uiState.csvInput,
      parsePreview = uiState.parsePreview,
      overwriteExisting = uiState.overwriteExisting,
      onCsvInputChange = viewModel::updateCsvInput,
      onPickCsvFile = {
        csvPickerLauncher.launch(
          arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")
        )
      },
      onLoadSample = viewModel::loadSampleCsv,
      onOverwriteChange = viewModel::setOverwriteExisting,
      onConfirmImport = {
        if (viewModel.confirmCsvImport()) {
          showCsvImportSheet = false
        }
      },
      onDismiss = { showCsvImportSheet = false },
    )
  }

  if (showAddCourseSheet) {
    AddCourseBottomSheet(
      selectedSemester = uiState.selectedSemester,
      initialDay = uiState.selectedDayOfWeek,
      onDismiss = { showAddCourseSheet = false },
      onSave = { name, day, startMin, endMin, room, teacher ->
        viewModel.addCourse(name, day, startMin, endMin, room, teacher)
        showAddCourseSheet = false
      },
    )
  }
}

@Composable
private fun SemesterSelectorRow(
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
          Modifier.clip(CircleShape)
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
        Modifier.clip(CircleShape)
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
private fun SemesterManagerBottomSheet(
  allSemesters: List<String>,
  selectedSemester: String,
  courseCountBySemester: Map<String, Int>,
  onSelectSemester: (String) -> Unit,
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
private fun DaySelectorRow(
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
private fun CourseCard(
  course: CourseScheduleEntity,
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
  val durationBadge =
    when {
      durationMin % 60 == 0 -> "${durationMin / 60}h"
      durationMin >= 60 -> "${durationMin / 60}h${durationMin % 60}m"
      else -> "${durationMin}m"
    }

  Box(
    modifier =
      modifier.fillMaxWidth()
        .defaultMinSize(minHeight = minCardHeight)
        .combinedClickable(
          onClick = {},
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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        }
      }
    }
  }
}

@Composable
private fun WeeklyGridOverview(
  courses: List<CourseScheduleEntity>,
  onSelectDay: (Int) -> Unit,
) {
  val coursesByDay = remember(courses) { courses.groupBy { it.dayOfWeek } }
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
          Modifier.width(156.dp)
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
          color = MaterialTheme.colorScheme.primary,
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
              color = accent.copy(alpha = 0.12f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(8.dp)) {
                Text(
                  text =
                    "${StudyFormatters.formatMinuteOfDay(course.startMinuteOfDay)}-${StudyFormatters.formatMinuteOfDay(course.endMinuteOfDay)}",
                  style = MonoBadgeTextStyle,
                  color = accent,
                )
                Text(
                  text = course.courseName,
                  style = MaterialTheme.typography.labelLarge,
                  maxLines = 2,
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
}

@Composable
private fun EmptyTimetableCard(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CsvImportBottomSheet(
  selectedSemester: String,
  csvInput: String,
  parsePreview: com.example.domain.CsvParseResult?,
  overwriteExisting: Boolean,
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
private fun AddCourseBottomSheet(
  selectedSemester: String,
  initialDay: Int,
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
