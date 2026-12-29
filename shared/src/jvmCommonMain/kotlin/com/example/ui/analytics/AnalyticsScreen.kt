package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.platform.rememberPlatformSaveBytesFileLauncher
import com.example.platform.rememberPlatformSaveTextFileLauncher
import com.example.platform.rememberPlatformShareActions
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.util.StudyFormatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnalyticsScreen(
  viewModel: AnalyticsViewModel,
  onOpenTimetable: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val canUndoDeleteSession by viewModel.canUndoDeleteSession.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val shareActions = rememberPlatformShareActions { msg -> viewModel.setSnackbarMessage(msg) }
  var editingSession by remember { mutableStateOf<FocusSessionDeviationItem?>(null) }
  var showGoalDialog by remember { mutableStateOf(false) }
  var showCustomRangeDialog by remember { mutableStateOf(false) }
  var showManualFocusDialog by remember { mutableStateOf(false) }

  val launchCsvExport =
    rememberPlatformSaveTextFileLauncher("text/csv") { result ->
      viewModel.onAnalyticsCsvExportFinished(result)
    }

  val launchWeeklyRecapPng =
    rememberPlatformSaveBytesFileLauncher("image/png") { result ->
      viewModel.onWeeklyRecapPngExportFinished(result)
    }

  val exportCsv = {
    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    launchCsvExport("study_analytics_$stamp.csv") {
      viewModel.exportAnalyticsCsvContent()
    }
  }

  val exportWeeklyRecapPng = {
    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    launchWeeklyRecapPng("weekly_recap_$stamp.png") {
      viewModel.renderWeeklyRecapPngBytes()
    }
  }

  val shareWeeklyRecapPng = {
    val safeLabel = uiState.weeklyRecapSummary.weekRangeLabel.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    shareActions.sharePng(
      subject = "StudyPlanner 每週學習回顧 ${uiState.weeklyRecapSummary.weekRangeLabel}",
      chooserTitle = "分享每週學習回顧圖片",
      fileName = "weekly_recap_${safeLabel}.png",
      cacheSubdir = "recap_exports",
    ) {
      viewModel.renderWeeklyRecapPngBytes()
    }
  }

  val shareStudyDigest = {
    shareActions.shareText(
      subject = "StudyPlanner 學習摘要",
      chooserTitle = "分享學習摘要",
      text = uiState.studyDigest.shareableText,
    )
  }

  LaunchedEffect(snackbarMessage, canUndoDeleteSession) {
    val msg = snackbarMessage ?: return@LaunchedEffect
    val result =
      snackbarHostState.showSnackbar(
        message = msg,
        actionLabel = if (canUndoDeleteSession) "復原" else null,
        duration = SnackbarDuration.Short,
      )
    if (result == SnackbarResult.ActionPerformed && canUndoDeleteSession) {
      viewModel.undoDeleteSession()
    } else {
      viewModel.clearSnackbar()
    }
  }

  val pagerState = rememberPagerState(initialPage = 0, pageCount = { ANALYTICS_PAGE_LABELS.size })

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background)
          .statusBarsPadding(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      AnalyticsPagerIndicatorRow(
        labels = ANALYTICS_PAGE_LABELS,
        currentPage = pagerState.currentPage,
        onSelectPage = { target ->
          pagerState.requestScrollToPage(target)
        },
        modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp).padding(horizontal = 16.dp, vertical = 6.dp),
      )

      val isCourseLoadPage = pagerState.currentPage == 5
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 1040.dp)
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .testTag("analytics_time_filter_bar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (isCourseLoadPage) {
          var semMenuExpanded by remember { mutableStateOf(false) }
          Box {
            FilterChip(
              selected = false,
              onClick = { semMenuExpanded = true },
              label = {
                Text(
                  text = uiState.selectedSemester ?: "全部學期",
                  maxLines = 1,
                  softWrap = false,
                )
              },
              modifier = Modifier.testTag("analytics_semester_dropdown"),
            )
            DropdownMenu(
              expanded = semMenuExpanded,
              onDismissRequest = { semMenuExpanded = false },
            ) {
              DropdownMenuItem(
                text = { Text("全部學期") },
                onClick = {
                  viewModel.selectSemester(null)
                  semMenuExpanded = false
                },
              )
              uiState.availableSemesters.forEach { sem ->
                DropdownMenuItem(
                  text = { Text(sem) },
                  onClick = {
                    viewModel.selectSemester(sem)
                    semMenuExpanded = false
                  },
                )
              }
            }
          }
          val comparison = uiState.semesterComparisonSummary
          if (comparison != null) {
            val deltaSign = if (comparison.weeklyClassHoursDelta >= 0f) "+" else ""
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
              modifier = Modifier.testTag("analytics_semester_delta_chip"),
            ) {
              Text(
                text = "較 ${comparison.previousSemester} $deltaSign${String.format(Locale.US, "%.1f", comparison.weeklyClassHoursDelta)}h",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          } else {
            Text(
              text = "學期課程統計",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          var rangeMenuExpanded by remember { mutableStateOf(false) }
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box {
              FilterChip(
                selected = uiState.customDateSpan == null,
                onClick = { rangeMenuExpanded = true },
                label = {
                  Text(
                    text = "${uiState.activeRangeLabel} ▾",
                    maxLines = 1,
                    softWrap = false,
                  )
                },
                modifier = Modifier.testTag("analytics_range_dropdown"),
              )
              DropdownMenu(
                expanded = rangeMenuExpanded,
                onDismissRequest = { rangeMenuExpanded = false },
              ) {
                AnalyticsRange.entries.forEachIndexed { index, rangeItem ->
                  DropdownMenuItem(
                    text = { Text(rangeItem.label) },
                    onClick = {
                      viewModel.selectRange(rangeItem)
                      rangeMenuExpanded = false
                    },
                    modifier = Modifier.testTag("analytics_range_$index"),
                  )
                }
              }
            }
            FilterChip(
              selected = uiState.customDateSpan != null,
              onClick = { showCustomRangeDialog = true },
              label = {
                Text(
                  text = uiState.customDateSpan?.let { "自訂 ${it.dayCount} 天" } ?: "自訂範圍",
                  maxLines = 1,
                  softWrap = false,
                )
              },
              modifier = Modifier.testTag("analytics_custom_range_button"),
            )
            if (uiState.customDateSpan != null) {
              IconButton(
                onClick = { viewModel.clearCustomRange() },
                modifier = Modifier.size(48.dp).testTag("clear_custom_span_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.Close,
                  contentDescription = "清除自訂時間跨距",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
          Text(
            text = "目標依本週（週一至週日）計算",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }

      HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxWidth().weight(1f).testTag("analytics_pager"),
      ) { page ->
        BoxWithConstraints(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.TopCenter,
        ) {
          val isWide = maxWidth >= 600.dp
          val pageScroll = rememberScrollState()
          Column(
            modifier =
              Modifier.fillMaxSize()
                .widthIn(max = 1040.dp)
                .verticalScroll(pageScroll)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            when (page) {
              0 -> {
                if (isWide) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      ExpressiveHeroAnalyticsCard(
                        uiState = uiState,
                        onEditGoals = { showGoalDialog = true },
                      )
                      TodayPomodoroStatsCard(uiState = uiState)
                      ExamReadinessCard(summary = uiState.examReadinessSummary)
                    }
                    Column(
                      modifier = Modifier.weight(1f),
                      verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      WeeklyRecapCard(
                        recap = uiState.weeklyRecapSummary,
                        onExportPng = exportWeeklyRecapPng,
                        onSharePng = shareWeeklyRecapPng,
                      )
                      StudySummaryDigestCard(
                        rangeLabel = uiState.activeRangeLabel,
                        digest = uiState.studyDigest,
                        onAddManualFocus = { showManualFocusDialog = true },
                        onShareDigest = shareStudyDigest,
                        onExportCsv = exportCsv,
                      )
                    }
                  }
                } else {
                  ExpressiveHeroAnalyticsCard(
                    uiState = uiState,
                    onEditGoals = { showGoalDialog = true },
                  )
                  TodayPomodoroStatsCard(uiState = uiState)
                  ExamReadinessCard(summary = uiState.examReadinessSummary)
                  WeeklyRecapCard(
                    recap = uiState.weeklyRecapSummary,
                    onExportPng = exportWeeklyRecapPng,
                    onSharePng = shareWeeklyRecapPng,
                  )
                  StudySummaryDigestCard(
                    rangeLabel = uiState.activeRangeLabel,
                    digest = uiState.studyDigest,
                    onAddManualFocus = { showManualFocusDialog = true },
                    onShareDigest = shareStudyDigest,
                    onExportCsv = exportCsv,
                  )
                }
              }
              1 -> {
                DailyFocusBarChartCard(
                  stats = uiState.dailyFocusStats,
                  averageMinutes = uiState.averageDailyFocusMinutes,
                  averageSeconds = uiState.averageDailyFocusSeconds,
                  totalSeconds = uiState.totalFocusSecondsInRange,
                  totalDeviationSeconds = uiState.totalDeviationSecondsInRange,
                  totalSessions = uiState.totalFocusSessionsInRange,
                  rangeLabel = uiState.activeRangeLabel,
                )
              }
              2 -> {
                FilledTonalButton(
                  onClick = { showManualFocusDialog = true },
                  modifier =
                    Modifier.fillMaxWidth()
                      .defaultMinSize(minHeight = 48.dp)
                      .testTag("page2_add_manual_focus_button"),
                ) {
                  Icon(
                    imageVector = Icons.Default.AddCircleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text("補登專注紀錄")
                }
                FocusDeviationCard(
                  focusSummary = uiState.focusDeviationInRange,
                  breakSummary = uiState.breakDeviationInRange,
                  recentFocusItems = uiState.recentFocusDeviationItems,
                  recentBreakItems = uiState.recentBreakDeviationItems,
                  onEditSession = { editingSession = it },
                  onDeleteSession = { viewModel.deleteSession(it.id) },
                )
              }
              3 -> {
                if (isWide) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    CategoryDonutChartCard(
                      categoryStats = uiState.categoryStats,
                      totalTasks = uiState.totalTasks,
                      completedTasks = uiState.completedTasks,
                      modifier = Modifier.weight(1f),
                    )
                    CategoryCompletionChartCard(
                      categoryStats = uiState.categoryStats,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    SubjectFocusBreakdownCard(
                      stats = uiState.subjectFocusStats,
                      modifier = Modifier.weight(1f),
                    )
                    SubjectErrorRateCard(
                      insights = uiState.subjectInsights,
                      modifier = Modifier.weight(1f),
                    )
                  }
                } else {
                  CategoryDonutChartCard(
                    categoryStats = uiState.categoryStats,
                    totalTasks = uiState.totalTasks,
                    completedTasks = uiState.completedTasks,
                  )
                  CategoryCompletionChartCard(
                    categoryStats = uiState.categoryStats,
                  )
                  SubjectFocusBreakdownCard(
                    stats = uiState.subjectFocusStats,
                  )
                  SubjectErrorRateCard(
                    insights = uiState.subjectInsights,
                  )
                }
              }
              4 -> {
                if (isWide) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    FocusHeatmapCard(
                      cells = uiState.focusHeatmap,
                      modifier = Modifier.weight(1f),
                    )
                    DistractionInsightsCard(
                      summary = uiState.distractionSummary,
                      rangeLabel = uiState.activeRangeLabel,
                      modifier = Modifier.weight(1f),
                    )
                  }
                } else {
                  FocusHeatmapCard(
                    cells = uiState.focusHeatmap,
                  )
                  DistractionInsightsCard(
                    summary = uiState.distractionSummary,
                    rangeLabel = uiState.activeRangeLabel,
                  )
                }
              }
              5 -> {
                uiState.semesterComparisonSummary?.let { comparison ->
                  SemesterComparisonCard(comparison = comparison)
                }
                if (isWide) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                  ) {
                    WeeklyCourseLoadChartCard(
                      weeklyStats = uiState.weeklyCourseStats,
                      totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
                      modifier = Modifier.weight(1f),
                    )
                    CourseCreditFocusCard(
                      stats = uiState.courseCreditFocusStats,
                      totalCredits = uiState.totalFilteredCredits,
                      onOpenTimetable = onOpenTimetable,
                      modifier = Modifier.weight(1f),
                    )
                  }
                } else {
                  WeeklyCourseLoadChartCard(
                    weeklyStats = uiState.weeklyCourseStats,
                    totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
                  )
                  CourseCreditFocusCard(
                    stats = uiState.courseCreditFocusStats,
                    totalCredits = uiState.totalFilteredCredits,
                    onOpenTimetable = onOpenTimetable,
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(10.dp))
          }
        }
      }
    }
  }

  editingSession?.let { session ->
    ReassignSessionTaskSheet(
      currentTaskId = session.taskId,
      sessionSummary = "${session.title} · ${StudyFormatters.formatDurationSeconds(session.actualSeconds)}",
      tasks = uiState.availableTasks,
      categoriesByKey = uiState.categoriesByKey,
      onSelectTask = { target ->
        viewModel.reassignSessionTask(session.id, target)
        editingSession = null
      },
      onDismiss = { editingSession = null },
    )
  }

  if (showGoalDialog) {
    FocusGoalEditDialog(
      currentDailyMinutes = uiState.focusGoalSummary.dailyGoalMinutes,
      currentWeeklyMinutes = uiState.focusGoalSummary.weeklyGoalMinutes,
      onConfirm = { daily, weekly ->
        viewModel.updateFocusGoals(daily, weekly)
        showGoalDialog = false
      },
      onDismiss = { showGoalDialog = false },
    )
  }

  if (showCustomRangeDialog) {
    CustomTimeSpanDialog(
      currentDays = uiState.customDateSpan?.dayCount ?: uiState.selectedRange.days,
      hasCustomSpan = uiState.customDateSpan != null,
      onApplyDays = { days ->
        viewModel.selectCustomDays(days)
        showCustomRangeDialog = false
      },
      onResetDefault = {
        viewModel.clearCustomRange()
        showCustomRangeDialog = false
      },
      onDismiss = { showCustomRangeDialog = false },
    )
  }

  if (showManualFocusDialog) {
    AddManualFocusSessionDialog(
      tasks = uiState.availableTasks.filter { !it.isDeleted },
      onConfirm = { task, durationMinutes, completedAtMillis ->
        viewModel.insertManualFocusSession(task, durationMinutes, completedAtMillis)
        showManualFocusDialog = false
      },
      onDismiss = { showManualFocusDialog = false },
    )
  }
}
