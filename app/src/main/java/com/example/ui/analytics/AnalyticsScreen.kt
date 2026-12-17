package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveWavyProgressBar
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
    LazyColumn(
      modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("analytics_lazy_column"),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        ExpressiveHeroAnalyticsCard(uiState = uiState)
      }

      item {
        ExpressiveConnectedSegmentedRow(
          items = AnalyticsRange.entries,
          selectedItem = uiState.selectedRange,
          onSelect = viewModel::selectRange,
          labelOf = { it.label },
          tagPrefix = "analytics_range",
        )
      }

      item {
        DailyFocusBarChartCard(
          stats = uiState.dailyFocusStats,
          averageMinutes = uiState.averageDailyFocusMinutes,
          totalMinutes = uiState.totalFocusMinutesInRange,
          totalSessions = uiState.totalFocusSessionsInRange,
        )
      }

      item {
        CategoryDonutChartCard(
          categoryStats = uiState.categoryStats,
          totalTasks = uiState.totalTasks,
          completedTasks = uiState.completedTasks,
        )
      }

      item {
        CategoryCompletionChartCard(categoryStats = uiState.categoryStats)
      }

      item {
        WeeklyCourseLoadChartCard(
          weeklyStats = uiState.weeklyCourseStats,
          totalWeeklyMinutes = uiState.totalWeeklyCourseMinutes,
        )
      }
    }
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
              text = "累計專注總時長",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
              text = StudyFormatters.formatDurationMinutes(uiState.allTimeFocusMinutes),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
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
