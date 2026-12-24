package com.example.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DistractionInsightSummary
import com.example.domain.ExamReadinessSummary
import com.example.domain.ScheduleHealthLevel
import com.example.domain.SemesterComparisonSummary
import com.example.domain.WeeklyRecapSummary
import com.example.ui.components.ExpressiveSectionCard
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import java.util.Locale

@Composable
internal fun ExamReadinessCard(
  summary: ExamReadinessSummary,
  modifier: Modifier = Modifier,
) {
  val healthContainer =
    when (summary.healthLevel) {
      ScheduleHealthLevel.HEALTHY -> MaterialTheme.colorScheme.primaryContainer
      ScheduleHealthLevel.ATTENTION -> MaterialTheme.colorScheme.tertiaryContainer
      ScheduleHealthLevel.OVERLOADED -> MaterialTheme.colorScheme.errorContainer
    }
  val healthContent =
    when (summary.healthLevel) {
      ScheduleHealthLevel.HEALTHY -> MaterialTheme.colorScheme.onPrimaryContainer
      ScheduleHealthLevel.ATTENTION -> MaterialTheme.colorScheme.onTertiaryContainer
      ScheduleHealthLevel.OVERLOADED -> MaterialTheme.colorScheme.onErrorContainer
    }

  ExpressiveSectionCard(
    title = "考前複習預測與健康度",
    subtitle = "依近 7 天專注節奏與科目誤差率動態推算",
    icon = Icons.Default.EventNote,
    modifier = modifier.testTag("analytics_exam_readiness_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = healthContainer,
          modifier = Modifier.testTag("exam_health_badge"),
        ) {
          Text(
            text = summary.healthLevel.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = healthContent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
        Text(
          text = "近 7 天均速 ${summary.recentSevenDayPaceMinutesPerDay} 分/天",
          style = MonoBadgeTextStyle,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = summary.headlineText.ifBlank { "持續累積專注紀錄以產生考前預測。" },
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }

      if (summary.overdueCount > 0 || summary.conflictingTaskPairsCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (summary.overdueCount > 0) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
            ) {
              Text(
                text = "逾期 ${summary.overdueCount} 項",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
          if (summary.conflictingTaskPairsCount > 0) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
            ) {
              Text(
                text = "時段衝突 ${summary.conflictingTaskPairsCount} 項",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      if (summary.forecasts.isEmpty()) {
        Text(
          text = "目前尚無即將到來的未完成考試排程。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        summary.forecasts.take(3).forEach { item ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().testTag("exam_forecast_item_${item.task.id}"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = item.task.title,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                  Text(
                    text = "倒數 ${item.daysRemaining} 天",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
              val loggedStr = String.format(Locale.US, "%.1f", item.loggedHours)
              val neededStr = String.format(Locale.US, "%.1f", item.adjustedNeededHours)
              val remStr = String.format(Locale.US, "%.1f", item.remainingHours)
              val adviceText =
                if (item.remainingHours <= 0.05f) {
                  "已達成預估複習時數（$loggedStr / $neededStr 小時）"
                } else if (item.recommendedExtraDailyMinutes > 0) {
                  "已投 $loggedStr / 需 $neededStr 小時（差 $remStr 小時 · 建議每日 +${item.recommendedExtraDailyMinutes} 分）"
                } else {
                  "已投 $loggedStr / 需 $neededStr 小時（照目前速度可達標）"
                }
              Text(
                text = adviceText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeeklyRecapCard(
  recap: WeeklyRecapSummary,
  onExportPng: () -> Unit,
  onSharePng: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val emptyCellColor = MaterialTheme.colorScheme.surfaceContainerHighest

  ExpressiveSectionCard(
    title = "每週學習回顧",
    subtitle = "${recap.weekRangeLabel} · 本週專注與達成簡報",
    icon = Icons.Default.Summarize,
    modifier = modifier.testTag("analytics_weekly_recap_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      if (recap.headline.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = recap.headline,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        RecapStatTile(
          label = "總專注",
          value = StudyFormatters.formatDurationSeconds(recap.totalFocusSeconds),
          modifier = Modifier.weight(1f),
        )
        RecapStatTile(
          label = "完成任務",
          value = "${recap.completedTasksCount} 項",
          modifier = Modifier.weight(1f),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        RecapStatTile(
          label = "最投入科目",
          value = recap.topCourseName,
          modifier = Modifier.weight(1f),
        )
        RecapStatTile(
          label = "最佳連續",
          value = "${recap.bestStreakDays} 天",
          modifier = Modifier.weight(1f),
        )
      }

      // Compact 7x6 heatmap thumbnail
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "近 7 天專注熱力縮圖",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val cellMap = recap.heatmapCells.associateBy { it.dayOfWeek to it.hourSlot }
          Canvas(
            modifier =
              Modifier.fillMaxWidth()
                .height(64.dp)
                .testTag("weekly_recap_heatmap_thumbnail")
          ) {
            val cols = 7
            val rows = 6
            val gap = 4.dp.toPx()
            val cellW = (size.width - gap * (cols - 1)) / cols
            val cellH = (size.height - gap * (rows - 1)) / rows
            val radius = 3.dp.toPx()
            for (d in 1..cols) {
              val x = (d - 1) * (cellW + gap)
              for (s in 0 until rows) {
                val y = s * (cellH + gap)
                val intensity = (cellMap[d to s]?.intensity ?: 0f).coerceIn(0f, 1f)
                val color =
                  when {
                    intensity <= 0.01f -> emptyCellColor
                    intensity < 0.35f -> primaryColor.copy(alpha = 0.35f)
                    intensity < 0.70f -> primaryColor.copy(alpha = 0.68f)
                    else -> primaryColor
                  }
                drawRoundRect(
                  color = color,
                  topLeft = Offset(x, y),
                  size = Size(cellW, cellH),
                  cornerRadius = CornerRadius(radius, radius),
                )
              }
            }
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onExportPng,
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier =
            Modifier.defaultMinSize(minHeight = 48.dp)
              .testTag("weekly_recap_export_png_button"),
        ) {
          Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("匯出週報圖卡")
        }
        OutlinedButton(
          onClick = onSharePng,
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier =
            Modifier.defaultMinSize(minHeight = 48.dp)
              .testTag("weekly_recap_share_png_button"),
        ) {
          Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("分享週報圖片")
        }
      }
    }
  }
}

@Composable
private fun RecapStatTile(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
internal fun DistractionInsightsCard(
  summary: DistractionInsightSummary,
  rangeLabel: String,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "專注干擾分析 · $rangeLabel",
    subtitle = "統計番茄鐘「被打斷」的原因比例與高發時段",
    icon = Icons.Default.NotificationsPaused,
    modifier = modifier.testTag("analytics_distraction_card"),
  ) {
    if (summary.totalCount == 0) {
      Text(
        text = "此期間尚無專注干擾紀錄；專注計時中若被打斷，可點擊「被打斷」按鈕記錄原因。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "累計干擾 ${summary.totalCount} 次",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          if (summary.peakBucketLabel.isNotBlank()) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
              Text(
                text = "易分心時段 ${summary.peakBucketLabel} (${summary.peakBucketCount})",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }

        summary.reasonStats.forEach { stat ->
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stat.reason.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "${stat.count} 次（${stat.sharePercent}%）",
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            LinearProgressIndicator(
              progress = { (stat.sharePercent / 100f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              color = MaterialTheme.colorScheme.tertiary,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              strokeCap = StrokeCap.Round,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun SemesterComparisonCard(
  comparison: SemesterComparisonSummary,
  modifier: Modifier = Modifier,
) {
  val hoursDeltaPrefix = if (comparison.weeklyClassHoursDelta >= 0f) "+" else ""
  val freeDeltaPrefix = if (comparison.avgDailyFreeMinutesDelta >= 0) "+" else ""

  ExpressiveSectionCard(
    title = "多學期課時對比",
    subtitle = "比較 ${comparison.currentSemester} 與上一學期 ${comparison.previousSemester}",
    icon = Icons.Default.CompareArrows,
    modifier = modifier.testTag("analytics_semester_comparison_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.weight(1f).testTag("weekly_hours_delta_badge"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "每週總課時變化",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "${hoursDeltaPrefix}${String.format(Locale.US, "%.1f", comparison.weeklyClassHoursDelta)} 小時",
            style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "${comparison.currentWeeklyClassHours}h（上期 ${comparison.previousWeeklyClassHours}h）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
        modifier = Modifier.weight(1f).testTag("daily_free_delta_badge"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "平均每天空堂變化",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          Text(
            text = "${freeDeltaPrefix}${comparison.avgDailyFreeMinutesDelta} 分鐘",
            style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          Text(
            text = "${comparison.currentAvgDailyFreeMinutes} 分（上期 ${comparison.previousAvgDailyFreeMinutes} 分）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
          )
        }
      }
    }
  }
}
