package com.example.ui.timetable

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import com.example.domain.TaskConflictDetector
import com.example.domain.CsvTimetableParser
import com.example.ui.components.ExpressiveDropdownField
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.HorizontalDivider
import com.example.ui.components.ExpressiveSegmentedSwipeItem

import android.Manifest
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import com.example.domain.FreeGapFinder
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TimetableScreen(
  viewModel: TimetableViewModel,
  onCreateTaskForCourse: (String) -> Unit = {},
  onScheduleTaskInWindow: (Long, Long) -> Unit = { _, _ -> },
  onStartPomodoroForCourse: (courseName: String, taskId: Long?) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  var showCsvImportSheet by remember { mutableStateOf(false) }
  var showAddCourseSheet by remember { mutableStateOf(false) }
  var editingCourse by remember { mutableStateOf<CourseScheduleEntity?>(null) }
  var selectedCourseForDetail by remember { mutableStateOf<CourseScheduleEntity?>(null) }
  var showSemesterManagerSheet by remember { mutableStateOf(false) }
  var showSemesterStartDatePicker by remember { mutableStateOf(false) }
  var showDeleteCurrentSemesterDialog by remember { mutableStateOf(false) }
  var pendingDeleteCourse by remember { mutableStateOf<CourseScheduleEntity?>(null) }

  val csvPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        viewModel.readCsvFromUri(context, uri)
      }
    }

  val icsExportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
      if (uri != null) {
        viewModel.writeSemesterIcsToUri(context, uri)
      }
    }

  val pngExportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
      if (uri != null) {
        viewModel.exportSemesterPngToUri(context, uri)
      }
    }

  val calendarPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
      if (result[Manifest.permission.READ_CALENDAR] == true &&
          result[Manifest.permission.WRITE_CALENDAR] == true
      ) {
        viewModel.syncSemesterCoursesToCalendar()
      }
    }

  LaunchedEffect(uiState.statusMessage, uiState.canUndoDelete) {
    val msg = uiState.statusMessage ?: return@LaunchedEffect
    val canUndo = uiState.canUndoDelete
    val result =
      snackbarHostState.showSnackbar(
        message = msg,
        actionLabel = if (canUndo) "復原" else null,
        duration = SnackbarDuration.Short,
      )
    if (result == SnackbarResult.ActionPerformed && canUndo) {
      viewModel.undoLastDelete()
    } else {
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
          val weekSuffix = uiState.semesterWeekNumber?.let { " · 第 $it 週" } ?: ""
          val creditSuffix =
            if (uiState.totalSemesterCredits > 0f) {
              val cr =
                if (uiState.totalSemesterCredits % 1f == 0f) "${uiState.totalSemesterCredits.toInt()}"
                else "%.1f".format(uiState.totalSemesterCredits)
              " · $cr 學分"
            } else ""
          Text(
            text = "${uiState.selectedSemester}$weekSuffix · ${uiState.courses.size} 堂$creditSuffix",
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
            onClick = {
              editingCourse = null
              showAddCourseSheet = true
            },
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
                      Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier =
                          Modifier.clip(CircleShape)
                            .clickable {
                              val (startMs, dueMs) =
                                FreeGapFinder.nextOccurrenceWindowForGap(
                                  dayOfWeek = uiState.selectedDayOfWeek,
                                  startMinuteOfDay = prev.endMinuteOfDay,
                                  endMinuteOfDay = course.startMinuteOfDay,
                                )
                              onScheduleTaskInWindow(startMs, dueMs)
                            }
                            .testTag("timetable_gap_schedule_button_$idx"),
                      ) {
                        Text(
                          text = "+ 排入學習",
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.SemiBold,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                    conflictCount = uiState.conflictingCourseIds[course.id]?.size ?: 0,
                    onClick = { selectedCourseForDetail = course },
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
          timelineMode = uiState.weeklyTimelineMode,
          onToggleTimelineMode = viewModel::setWeeklyTimelineMode,
          onExportPng = {
            pngExportLauncher.launch("週課表_${uiState.selectedSemester}.png")
          },
          onSharePng = { viewModel.shareSemesterPng(context) },
          onSelectDay = { day ->
            viewModel.selectDay(day)
            viewModel.setDisplayMode(TimetableDisplayMode.DAILY)
          },
          onCourseClick = { course -> selectedCourseForDetail = course },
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
          "確定要刪除「${uiState.selectedSemester}」與該學期的 ${uiState.courses.size} 堂課程嗎？刪除後可在提示列點選「復原」。"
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
      semesterWeekNumber = uiState.semesterWeekNumber,
      semesterStartDateMillis = uiState.semesterStartDateMillis,
      onSelectSemester = viewModel::selectSemester,
      onPickSemesterStartDate = { showSemesterStartDatePicker = true },
      onClearSemesterStartDate = { viewModel.setSemesterStartDateMillis(null) },
      onExportIcs = {
        icsExportLauncher.launch("課表_${uiState.selectedSemester}.ics")
      },
      onExportPng = {
        pngExportLauncher.launch("週課表_${uiState.selectedSemester}.png")
      },
      onSharePng = {
        viewModel.shareSemesterPng(context)
      },
      onSyncCoursesToCalendar = {
        if ((context as? android.content.Context)?.let {
              androidx.core.content.ContextCompat.checkSelfPermission(
                it,
                Manifest.permission.WRITE_CALENDAR,
              ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            } == true
        ) {
          viewModel.syncSemesterCoursesToCalendar()
        } else {
          calendarPermissionLauncher.launch(
            arrayOf(
              Manifest.permission.READ_CALENDAR,
              Manifest.permission.WRITE_CALENDAR,
            )
          )
        }
      },
      onClearCurrentSemesterCourses = viewModel::clearAllCoursesForCurrentSemester,
      onDeleteSemester = viewModel::deleteEntireSemester,
      onDismiss = { showSemesterManagerSheet = false },
    )
  }

  if (showSemesterStartDatePicker) {
    val datePickerState =
      rememberDatePickerState(
        initialSelectedDateMillis = uiState.semesterStartDateMillis ?: System.currentTimeMillis()
      )
    DatePickerDialog(
      onDismissRequest = { showSemesterStartDatePicker = false },
      confirmButton = {
        TextButton(
          onClick = {
            val utcSelected = datePickerState.selectedDateMillis
            if (utcSelected != null) {
              val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                timeInMillis = utcSelected
              }
              val localCal =
                Calendar.getInstance().apply {
                  set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                  set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                  set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                  set(Calendar.HOUR_OF_DAY, 0)
                  set(Calendar.MINUTE, 0)
                  set(Calendar.SECOND, 0)
                  set(Calendar.MILLISECOND, 0)
                }
              viewModel.setSemesterStartDateMillis(localCal.timeInMillis)
            }
            showSemesterStartDatePicker = false
          }
        ) {
          Text("確定")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSemesterStartDatePicker = false }) { Text("取消") }
      },
    ) {
      DatePicker(state = datePickerState)
    }
  }

  if (showCsvImportSheet) {
    CsvImportBottomSheet(
      selectedSemester = uiState.selectedSemester,
      csvInput = uiState.csvInput,
      parsePreview = uiState.parsePreview,
      overwriteExisting = uiState.overwriteExisting,
      existingSemesterCourses = uiState.courses,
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
      existingCourse = editingCourse,
      existingSemesterCourses = uiState.courses,
      onDismiss = {
        showAddCourseSheet = false
        editingCourse = null
      },
      onSave = { name, day, startMin, endMin, room, teacher, credits, maxAbs, target ->
        val existing = editingCourse
        if (existing != null) {
          viewModel.updateCourse(existing, name, day, startMin, endMin, room, teacher, credits, maxAbs, target)
        } else {
          viewModel.addCourse(name, day, startMin, endMin, room, teacher, credits, maxAbs, target)
        }
        showAddCourseSheet = false
        editingCourse = null
      },
    )
  }

  val detailCourse =
    selectedCourseForDetail?.let { sel -> uiState.courses.firstOrNull { it.id == sel.id } ?: sel }
  if (detailCourse != null) {
    val cleanName = detailCourse.courseName.trim()
    CourseDetailBottomSheet(
      course = detailCourse,
      focusMinutes = uiState.focusMinutesByCourseName[cleanName] ?: 0,
      unfinishedTasks = uiState.unfinishedTasksByCourseName[cleanName].orEmpty(),
      onAdjustAbsence = { delta -> viewModel.adjustCourseAbsence(detailCourse, delta) },
      onEditCourse = {
        selectedCourseForDetail = null
        editingCourse = detailCourse
        showAddCourseSheet = true
      },
      onDeleteCourse = {
        selectedCourseForDetail = null
        pendingDeleteCourse = detailCourse
      },
      onCreateTaskForCourse = { courseName ->
        selectedCourseForDetail = null
        onCreateTaskForCourse(courseName)
      },
      onStartPomodoroForCourse = { courseName, taskId ->
        selectedCourseForDetail = null
        onStartPomodoroForCourse(courseName, taskId)
      },
      onDismiss = { selectedCourseForDetail = null },
    )
  }
}


