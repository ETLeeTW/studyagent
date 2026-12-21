package com.example.ui.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.ui.theme.EditorialNumericStyle
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val ANALYTICS_PAGE_LABELS = listOf("達成", "專注", "偏差", "類型", "熱力", "課時")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnalyticsScreen(
  viewModel: AnalyticsViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var editingSession by remember { mutableStateOf<FocusSessionDeviationItem?>(null) }
  var showGoalDialog by remember { mutableStateOf(false) }
  var showCustomRangeDialog by remember { mutableStateOf(false) }

  val pagerState = rememberPagerState(initialPage = 0, pageCount = { ANALYTICS_PAGE_LABELS.size })
  val coroutineScope = rememberCoroutineScope()

  Column(
    modifier =
      modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .statusBarsPadding(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Minimal M3E page indicator bar (zero bulky TopAppBar)
    AnalyticsPagerIndicatorRow(
      labels = ANALYTICS_PAGE_LABELS,
      currentPage = pagerState.currentPage,
      onSelectPage = { target ->
        coroutineScope.launch { pagerState.scrollToPage(target) }
      },
      modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    )

    // Full-screen swipeable sub-pages
    HorizontalPager(
      state = pagerState,
      modifier = Modifier.fillMaxWidth().weight(1f).testTag("analytics_pager"),
    ) { page ->
      BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
      ) {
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
              ExpressiveHeroAnalyticsCard(
                uiState = uiState,
                onEditGoals = { showGoalDialog = true },
              )
              TodayPomodoroStatsCard(uiState = uiState)
            }
            1 -> {
              DailyFocusBarChartCard(
                stats = uiState.dailyFocusStats,
                averageMinutes = uiState.averageDailyFocusMinutes,
                averageSeconds = uiState.averageDailyFocusSeconds,
                totalSeconds = uiState.totalFocusSecondsInRange,
                totalDeviationSeconds = uiState.totalDeviationSecondsInRange,
                totalSessions = uiState.totalFocusSessionsInRange,
              )
            }
            2 -> {
              FocusDeviationCard(
                focusSummary = uiState.focusDeviationInRange,
                breakSummary = uiState.breakDeviationInRange,
                recentFocusItems = uiState.recentFocusDeviationItems,
                recentBreakItems = uiState.recentBreakDeviationItems,
                onEditSession = { editingSession = it },
              )
            }
            3 -> {
              CategoryDonutChartCard(
                categoryStats = uiState.categoryStats,
                totalTasks = uiState.totalTasks,
                completedTasks = uiState.completedTasks,
              )
              CategoryCompletionChartCard(
                categoryStats = uiState.categoryStats,
              )
              SubjectErrorRateCard(
                insights = uiState.subjectInsights,
              )
            }
            4 -> {
              FocusHeatmapCard(
                cells = uiState.focusHeatmap,
              )
            }
            5 -> {
              WeeklyCourseLoadChartCard(
                weeklyStats = uiState.weeklyCourseStats,
                totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
              )
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
        }
      }
    }

    // Bottom docked connected time-filter group (+ custom span IconButton)
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .widthIn(max = 1040.dp)
          .padding(horizontal = 16.dp)
          .padding(top = 6.dp, bottom = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      val isCourseLoadPage = pagerState.currentPage == 5

      AnimatedVisibility(visible = !isCourseLoadPage && uiState.customDateSpan != null) {
        val span = uiState.customDateSpan
        if (span != null) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.testTag("analytics_active_custom_span_chip"),
          ) {
            Row(
              modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "自訂 ${span.label}（${span.dayCount} 天）",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
              )
              Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "清除自訂時間跨距",
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier =
                  Modifier.size(16.dp)
                    .clip(CircleShape)
                    .clickable { viewModel.clearCustomRange() },
              )
            }
          }
        }
      }

      AnimatedContent(
        targetState = isCourseLoadPage,
        label = "analytics_bottom_filter_mode",
      ) { showSemesterFilter ->
        if (showSemesterFilter) {
          AnalyticsBottomSemesterFilterBar(
            semesters = uiState.availableSemesters,
            selectedSemester = uiState.selectedSemester,
            onSelectSemester = viewModel::selectSemester,
          )
        } else {
          AnalyticsBottomTimeFilterBar(
            selectedRange = uiState.selectedRange,
            hasCustomSpan = uiState.customDateSpan != null,
            onSelectRange = viewModel::selectRange,
            onOpenCustomRange = { showCustomRangeDialog = true },
          )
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
}

@Composable
private fun AnalyticsPagerIndicatorRow(
  labels: List<String>,
  currentPage: Int,
  onSelectPage: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    labels.forEachIndexed { index, label ->
      val selected = index == currentPage
      val bgColor by animateColorAsState(
        targetValue =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "pager_tab_bg_$index",
      )
      val fgColor by animateColorAsState(
        targetValue =
          if (selected) MaterialTheme.colorScheme.onPrimary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "pager_tab_fg_$index",
      )
      Surface(
        shape = CircleShape,
        color = bgColor,
        modifier =
          Modifier.weight(1f)
            .clip(CircleShape)
            .clickable { onSelectPage(index) }
            .testTag("analytics_page_tab_$index"),
      ) {
        Box(
          modifier = Modifier.padding(vertical = 7.dp, horizontal = 2.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnalyticsBottomTimeFilterBar(
  selectedRange: AnalyticsRange,
  hasCustomSpan: Boolean,
  onSelectRange: (AnalyticsRange) -> Unit,
  onOpenCustomRange: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().testTag("analytics_time_filter_bar"),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AnalyticsRange.entries.forEachIndexed { index, rangeItem ->
      val selected = !hasCustomSpan && selectedRange == rangeItem
      val shapes =
        if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
        else ButtonGroupDefaults.connectedMiddleButtonShapes()

      ToggleButton(
        checked = selected,
        onCheckedChange = { onSelectRange(rangeItem) },
        shapes = shapes,
        colors =
          ToggleButtonDefaults.colors(
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier =
          Modifier.weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .semantics { role = Role.RadioButton }
            .testTag("analytics_range_$index"),
      ) {
        Text(
          text = rangeItem.label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Trailing connected IconButton for custom time span
    ToggleButton(
      checked = hasCustomSpan,
      onCheckedChange = { onOpenCustomRange() },
      shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
      colors =
        ToggleButtonDefaults.colors(
          checkedContainerColor = MaterialTheme.colorScheme.tertiary,
          checkedContentColor = MaterialTheme.colorScheme.onTertiary,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      modifier =
        Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
          .testTag("analytics_custom_range_button"),
    ) {
      Icon(
        imageVector = Icons.Default.DateRange,
        contentDescription = "自訂時間跨距",
        modifier = Modifier.size(20.dp),
      )
    }
  }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnalyticsBottomSemesterFilterBar(
  semesters: List<String>,
  selectedSemester: String?,
  onSelectSemester: (String?) -> Unit,
) {
  val items: List<String?> = remember(semesters) { listOf(null) + semesters }
  val scrollState = rememberScrollState()
  val rowModifier =
    if (items.size > 4) {
      Modifier.fillMaxWidth().horizontalScroll(scrollState).testTag("analytics_semester_filter_bar")
    } else {
      Modifier.fillMaxWidth().testTag("analytics_semester_filter_bar")
    }

  Row(
    modifier = rowModifier,
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items.forEachIndexed { index, semester ->
      val selected = selectedSemester == semester
      val label = semester ?: "全部學期"
      val shapes =
        when {
          items.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.MinHeight)
          index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
          index == items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
          else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        }
      val btnModifier =
        if (items.size > 4) {
          Modifier.defaultMinSize(minWidth = 84.dp, minHeight = 48.dp)
        } else {
          Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
        }

      ToggleButton(
        checked = selected,
        onCheckedChange = { onSelectSemester(semester) },
        shapes = shapes,
        colors =
          ToggleButtonDefaults.colors(
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier =
          btnModifier
            .semantics { role = Role.RadioButton }
            .testTag(if (semester == null) "analytics_semester_all" else "analytics_semester_$semester"),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun CustomTimeSpanDialog(
  currentDays: Int,
  hasCustomSpan: Boolean,
  onApplyDays: (Int) -> Unit,
  onResetDefault: () -> Unit,
  onDismiss: () -> Unit,
) {
  var daysInput by remember(currentDays) { mutableStateOf(currentDays.toString()) }
  val parsedDays = daysInput.trim().toIntOrNull()
  val isValid = parsedDays != null && parsedDays in 1..365
  val quickPresets = listOf(14, 45, 60, 90, 180)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("自訂時間跨距") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "快速選擇或輸入要統計的最近天數（1–365 天）",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          quickPresets.forEach { preset ->
            val active = parsedDays == preset
            Surface(
              shape = RoundedCornerShape(12.dp),
              color =
                if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { daysInput = preset.toString() },
            ) {
              Box(
                modifier = Modifier.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${preset}天",
                  style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                  fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (active) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }
        OutlinedTextField(
          value = daysInput,
          onValueChange = { daysInput = it.filter(Char::isDigit).take(3) },
          label = { Text("自訂天數（1–365）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("custom_range_days_input"),
        )
        if (hasCustomSpan) {
          FilledTonalButton(
            onClick = onResetDefault,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("恢復預設範圍")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { parsedDays?.let(onApplyDays) },
        enabled = isValid,
        modifier = Modifier.testTag("apply_custom_range_button"),
      ) {
        Text("套用")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}

@Composable
private fun ExpressiveHeroAnalyticsCard(
  uiState: AnalyticsUiState,
  onEditGoals: () -> Unit,
) {
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
        )
    )
  val goal = uiState.focusGoalSummary

  Card(
    modifier = Modifier.fillMaxWidth().testTag("analytics_hero_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
  ) {
    Box(modifier = Modifier.fillMaxWidth().background(gradient).padding(20.dp)) {
      Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          Column {
            Text(
              text = "達成率",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = "${(uiState.completionRate * 100).roundToInt()}%",
              style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "累計專注",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = StudyFormatters.formatDurationSeconds(uiState.allTimeFocusSeconds),
              style = EditorialNumericStyle.copy(fontSize = MaterialTheme.typography.headlineMedium.fontSize),
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.testTag("analytics_all_time_focus_text"),
            )
            if (uiState.allTimeFocusSessions > 0) {
              Text(
                text = "偏差 ${StudyFormatters.formatDeviationSeconds(uiState.allTimeDeviationSeconds)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.testTag("analytics_all_time_deviation_text"),
              )
            }
          }
        }

        ExpressiveWavyProgressBar(
          progress = uiState.completionRate,
          activeColor = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          HeroStatBadge(
            title = "已完成",
            value = "${uiState.completedTasks}/${uiState.totalTasks}",
            modifier = Modifier.weight(1f),
          )
          HeroStatBadge(
            title = "專注次數",
            value = "${uiState.allTimeFocusSessions} 次",
            modifier = Modifier.weight(1f),
          )
          HeroStatBadge(
            title = "每週課時",
            value = "${(uiState.totalWeeklyCourseMinutes / 60f).roundToInt()} 小時",
            modifier = Modifier.weight(1f),
          )
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("analytics_focus_goal_card"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.LocalFireDepartment,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "連續達標 ${goal.currentStreakDays} 天",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag("analytics_streak_text"),
                )
                Text(
                  text = "（最佳 ${goal.bestStreakDays} 天）",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              TextButton(
                onClick = onEditGoals,
                modifier = Modifier.testTag("edit_focus_goals_button"),
              ) {
                Icon(
                  imageVector = Icons.Default.Edit,
                  contentDescription = null,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("目標設定")
              }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("今日專注目標", style = MaterialTheme.typography.labelSmall)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  if (goal.todayFocusMinutes >= goal.dailyGoalMinutes && goal.dailyGoalMinutes > 0) {
                    val extra = goal.todayFocusMinutes - goal.dailyGoalMinutes
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                      Text(
                        text = if (extra > 0) "已達標 +${extra}分" else "已達標",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      )
                    }
                  }
                  Text(
                    text = "${goal.todayFocusMinutes} / ${goal.dailyGoalMinutes} 分",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              ExpressiveWavyProgressBar(
                progress = goal.dailyProgress,
                activeColor = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeWidth = 5.dp,
              )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("本週專注目標", style = MaterialTheme.typography.labelSmall)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  if (goal.weeklyFocusMinutes >= goal.weeklyGoalMinutes && goal.weeklyGoalMinutes > 0) {
                    val extra = goal.weeklyFocusMinutes - goal.weeklyGoalMinutes
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                      Text(
                        text = if (extra > 0) "已達標 +${extra}分" else "已達標",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      )
                    }
                  }
                  Text(
                    text = "${goal.weeklyFocusMinutes} / ${goal.weeklyGoalMinutes} 分",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.tertiary,
                  )
                }
              }
              ExpressiveWavyProgressBar(
                progress = goal.weeklyProgress,
                activeColor = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                strokeWidth = 5.dp,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FocusGoalEditDialog(
  currentDailyMinutes: Int,
  currentWeeklyMinutes: Int,
  onConfirm: (dailyMinutes: Int, weeklyMinutes: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var dailyInput by remember(currentDailyMinutes) { mutableStateOf(currentDailyMinutes.toString()) }
  var weeklyInput by remember(currentWeeklyMinutes) { mutableStateOf(currentWeeklyMinutes.toString()) }
  val parsedDaily = dailyInput.trim().toIntOrNull()
  val parsedWeekly = weeklyInput.trim().toIntOrNull()
  val valid =
    parsedDaily != null && parsedDaily in 10..720 && parsedWeekly != null && parsedWeekly in 30..5040

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("設定專注目標") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = dailyInput,
          onValueChange = { dailyInput = it.filter(Char::isDigit).take(3) },
          label = { Text("每日目標（分鐘，10–720）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("goal_daily_minutes_input"),
        )
        OutlinedTextField(
          value = weeklyInput,
          onValueChange = { weeklyInput = it.filter(Char::isDigit).take(4) },
          label = { Text("每週目標（分鐘，30–5040）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("goal_weekly_minutes_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsedDaily != null && parsedWeekly != null) {
            onConfirm(parsedDaily, parsedWeekly)
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_focus_goals_button"),
      ) {
        Text("儲存")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}

@Composable
private fun HeroStatBadge(
  title: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}


@Composable
private fun TodayPomodoroStatsCard(uiState: AnalyticsUiState) {
  Card(
    modifier = Modifier.fillMaxWidth().testTag("analytics_today_pomodoro_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "今日番茄鐘",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${uiState.todayFocusCount} 次",
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("today_focus_count_text"),
          )
          Text(
            text = "今日次數",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        VerticalDivider(
          modifier = Modifier.height(36.dp),
          color = MaterialTheme.colorScheme.outlineVariant,
        )
        Column(
          modifier = Modifier.weight(1.4f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = StudyFormatters.formatDurationSeconds(uiState.todayActualFocusSeconds),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("today_focus_minutes_text"),
          )
          Text(
            text = "今日專注",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      val focusDev = uiState.todayFocusDeviation
      if (focusDev.sessionCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth().testTag("today_focus_deviation_summary"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f),
          ) {
            Text(
              text = "超時 ${focusDev.overtimeCount} (+${StudyFormatters.formatDurationSeconds(focusDev.totalOvertimeSeconds)})",
              style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            )
          }
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
          ) {
            Text(
              text = "提前 ${focusDev.earlyCount} (-${StudyFormatters.formatDurationSeconds(focusDev.totalEarlySeconds)})",
              style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            )
          }
        }
      }

      val breakDev = uiState.todayBreakDeviation
      if (breakDev.sessionCount > 0) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("today_break_deviation_summary"),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          Text(
            text = "今日休息 ${breakDev.sessionCount} 次 · ${StudyFormatters.formatDurationSeconds(breakDev.totalActualSeconds)}",
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    }
  }
}
