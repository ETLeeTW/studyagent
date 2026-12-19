package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.components.ReassignSessionTaskSheet
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
  viewModel: AnalyticsViewModel,
  modifier: Modifier = Modifier,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var editingSession by remember { mutableStateOf<FocusSessionDeviationItem?>(null) }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "學習統計分析",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "專注趨勢・任務分佈・每週課表負荷",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      val isWide = maxWidth >= 600.dp

      LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("analytics_lazy_column"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        item(key = "analytics_hero") {
          ExpressiveHeroAnalyticsCard(uiState = uiState)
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

        if (isWide) {
          item(key = "analytics_wide_row_1") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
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
              CategoryDonutChartCard(
                categoryStats = uiState.categoryStats,
                totalTasks = uiState.totalTasks,
                completedTasks = uiState.completedTasks,
                modifier = Modifier.weight(1f),
              )
            }
          }
          item(key = "analytics_wide_row_deviation") {
            FocusDeviationCard(
              totalDeviationSeconds = uiState.totalDeviationSecondsInRange,
              averageDeviationSeconds = uiState.averageDeviationSecondsInRange,
              overtimeCount = uiState.overtimeSessionCountInRange,
              earlyCount = uiState.earlySessionCountInRange,
              onTimeCount = uiState.onTimeSessionCountInRange,
              recentItems = uiState.recentDeviationItems,
              onEditSession = { editingSession = it },
            )
          }
          item(key = "analytics_wide_row_2") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
              verticalAlignment = Alignment.Top,
            ) {
              CategoryCompletionChartCard(
                categoryStats = uiState.categoryStats,
                modifier = Modifier.weight(1f),
              )
              WeeklyCourseLoadChartCard(
                weeklyStats = uiState.weeklyCourseStats,
                totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
                modifier = Modifier.weight(1f),
              )
            }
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
              totalDeviationSeconds = uiState.totalDeviationSecondsInRange,
              averageDeviationSeconds = uiState.averageDeviationSecondsInRange,
              overtimeCount = uiState.overtimeSessionCountInRange,
              earlyCount = uiState.earlySessionCountInRange,
              onTimeCount = uiState.onTimeSessionCountInRange,
              recentItems = uiState.recentDeviationItems,
              onEditSession = { editingSession = it },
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
      onSelectTask = { selectedTask ->
        viewModel.reassignSessionTask(targetSession.id, selectedTask)
        editingSession = null
      },
      onDismiss = { editingSession = null },
    )
  }
}

@Composable
private fun ExpressiveHeroAnalyticsCard(uiState: AnalyticsUiState) {
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
        )
    )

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
              text = "任務總達成率",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = "${(uiState.completionRate * 100).roundToInt()}%",
              style = MaterialTheme.typography.displayLarge,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "累計實際專注",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = StudyFormatters.formatDurationSeconds(uiState.allTimeFocusSeconds),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.testTag("analytics_all_time_focus_text"),
            )
            if (uiState.allTimeFocusSessions > 0) {
              Text(
                text = "累計偏差 ${StudyFormatters.formatDeviationSeconds(uiState.allTimeDeviationSeconds)}",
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
          trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          HeroStatBadge(
            title = "已完成任務",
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
      }
    }
  }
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
    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
        fontWeight = FontWeight.Bold,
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
