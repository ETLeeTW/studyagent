package com.example.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.ui.theme.EditorialNumericStyle
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AnalyticsScreen(
  viewModel: AnalyticsViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var editingSession by remember { mutableStateOf<FocusSessionDeviationItem?>(null) }
  var showGoalDialog by remember { mutableStateOf(false) }

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

  Scaffold(
    modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      MediumFlexibleTopAppBar(
        title = {
          Text(
            text = "統計",
            fontWeight = FontWeight.ExtraBold,
          )
        },
        scrollBehavior = scrollBehavior,
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
          ),
      )
    },
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      val isWide = maxWidth >= 600.dp

      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 1040.dp).testTag("analytics_lazy_column"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item(key = "analytics_hero") {
          ExpressiveHeroAnalyticsCard(
            uiState = uiState,
            onEditGoals = { showGoalDialog = true },
          )
        }

        item(key = "analytics_range_selector") {
          ExpressiveConnectedSegmentedRow(
            items = AnalyticsRange.entries,
            selectedItem = uiState.selectedRange,
            onSelect = viewModel::selectRange,
            labelOf = { it.label },
            tagPrefix = "analytics_range",
          )
        }

        item(key = "analytics_section_focus") {
          AnalyticsSectionHeader(
            title = "專注分析",
            badge = uiState.selectedRange.label,
          )
        }

        if (isWide) {
          item(key = "analytics_wide_focus_row") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              DailyFocusBarChartCard(
                stats = uiState.dailyFocusStats,
                averageMinutes = uiState.averageDailyFocusMinutes,
                averageSeconds = uiState.averageDailyFocusSeconds,
                totalSeconds = uiState.totalFocusSecondsInRange,
                totalDeviationSeconds = uiState.totalDeviationSecondsInRange,
                totalSessions = uiState.totalFocusSessionsInRange,
                modifier = Modifier.weight(1f),
              )
              FocusDeviationCard(
                focusSummary = uiState.focusDeviationInRange,
                breakSummary = uiState.breakDeviationInRange,
                recentFocusItems = uiState.recentFocusDeviationItems,
                recentBreakItems = uiState.recentBreakDeviationItems,
                onEditSession = { editingSession = it },
                modifier = Modifier.weight(1f),
              )
            }
          }

          item(key = "analytics_section_tasks") {
            AnalyticsSectionHeader(
              title = "任務與課表",
              badge = "整體概況",
            )
          }

          item(key = "analytics_wide_tasks_row") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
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
          }

          item(key = "analytics_wide_insights_row") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              verticalAlignment = Alignment.Top,
            ) {
              SubjectErrorRateCard(
                insights = uiState.subjectInsights,
                modifier = Modifier.weight(1f),
              )
              FocusHeatmapCard(
                cells = uiState.focusHeatmap,
                modifier = Modifier.weight(1f),
              )
            }
          }

          item(key = "analytics_weekly_course") {
            WeeklyCourseLoadChartCard(
              weeklyStats = uiState.weeklyCourseStats,
              totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
            )
          }
        } else {
          item(key = "analytics_daily_focus") {
            DailyFocusBarChartCard(
              stats = uiState.dailyFocusStats,
              averageMinutes = uiState.averageDailyFocusMinutes,
              averageSeconds = uiState.averageDailyFocusSeconds,
              totalSeconds = uiState.totalFocusSecondsInRange,
              totalDeviationSeconds = uiState.totalDeviationSecondsInRange,
              totalSessions = uiState.totalFocusSessionsInRange,
            )
          }

          item(key = "analytics_focus_deviation") {
            FocusDeviationCard(
              focusSummary = uiState.focusDeviationInRange,
              breakSummary = uiState.breakDeviationInRange,
              recentFocusItems = uiState.recentFocusDeviationItems,
              recentBreakItems = uiState.recentBreakDeviationItems,
              onEditSession = { editingSession = it },
            )
          }

          item(key = "analytics_section_tasks") {
            AnalyticsSectionHeader(
              title = "任務與課表",
              badge = "整體概況",
            )
          }

          item(key = "analytics_category_donut") {
            CategoryDonutChartCard(
              categoryStats = uiState.categoryStats,
              totalTasks = uiState.totalTasks,
              completedTasks = uiState.completedTasks,
            )
          }

          item(key = "analytics_category_completion") {
            CategoryCompletionChartCard(categoryStats = uiState.categoryStats)
          }

          item(key = "analytics_subject_error") {
            SubjectErrorRateCard(insights = uiState.subjectInsights)
          }

          item(key = "analytics_focus_heatmap") {
            FocusHeatmapCard(cells = uiState.focusHeatmap)
          }

          item(key = "analytics_weekly_course") {
            WeeklyCourseLoadChartCard(
              weeklyStats = uiState.weeklyCourseStats,
              totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
            )
          }
        }
      }
    }
  }

  val targetSession = editingSession
  if (targetSession != null) {
    ReassignSessionTaskSheet(
      sessionSummary =
        "[${targetSession.mode.label}] 實際 ${StudyFormatters.formatDurationSeconds(targetSession.actualSeconds)} · ${StudyFormatters.formatTimeOnly(targetSession.completedAtMillis)}",
      currentTaskId = targetSession.taskId,
      tasks = uiState.availableTasks,
      categoriesByKey = uiState.categoriesByKey,
      onSelectTask = { selectedTask ->
        viewModel.reassignSessionTask(targetSession.id, selectedTask)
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
}

@Composable
private fun AnalyticsSectionHeader(
  title: String,
  badge: String,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.ExtraBold,
      color = MaterialTheme.colorScheme.onBackground,
    )
    Surface(
      shape = MaterialTheme.shapes.small,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
      Text(
        text = badge,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      )
    }
  }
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
