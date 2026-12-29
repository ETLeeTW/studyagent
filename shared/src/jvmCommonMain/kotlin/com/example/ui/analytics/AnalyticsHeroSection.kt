package com.example.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.theme.EditorialNumericStyle
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import kotlin.math.roundToInt

@Composable
internal fun ExpressiveHeroAnalyticsCard(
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
              )
            }
          }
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
internal fun TodayPomodoroStatsCard(uiState: AnalyticsUiState) {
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
