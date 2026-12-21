package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.FocusHourHeatmapCell
import com.example.domain.SubjectEstimationInsight
import com.example.ui.components.ExpressiveSectionCard
import com.example.util.StudyFormatters
import kotlin.math.abs

@Composable
fun SubjectErrorRateCard(
  insights: List<SubjectEstimationInsight>,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "各科目預估誤差率",
    subtitle = "比較預估時長與實際專注時間，協助校正下次估算",
    icon = Icons.Default.Insights,
    modifier = modifier.testTag("analytics_subject_error_card"),
  ) {
    if (insights.isEmpty()) {
      Text(
        text = "此期間尚無綁定任務或科目的專注紀錄。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        insights.take(6).forEach { item ->
          val dotColor = Color(item.colorHex)
          val ratio =
            if (item.plannedSeconds <= 0) 1f
            else (item.actualSeconds.toFloat() / item.plannedSeconds).coerceIn(0f, 1.5f)
          val pct = item.errorRatePercent
          val badgeText =
            when {
              pct > 0 -> "+${pct}%"
              pct < 0 -> "${pct}%"
              else -> "0%"
            }
          val badgeColor =
            when {
              pct > 15 -> MaterialTheme.colorScheme.error
              pct < -15 -> MaterialTheme.colorScheme.secondary
              else -> MaterialTheme.colorScheme.primary
            }

          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor)
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = item.categoryName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "${StudyFormatters.formatDurationSeconds(item.actualSeconds)} / ${StudyFormatters.formatDurationSeconds(item.plannedSeconds)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor.copy(alpha = 0.14f),
              ) {
                Text(
                  text = badgeText,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = badgeColor,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
            LinearProgressIndicator(
              progress = { (ratio / 1.5f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              color = badgeColor,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
              strokeCap = StrokeCap.Round,
            )
          }
        }

        val worst = insights.maxByOrNull { abs(it.errorRatePercent) }
        if (worst != null && abs(worst.errorRatePercent) >= 15) {
          val tip =
            if (worst.errorRatePercent > 0) {
              "建議下次排「${worst.categoryName}」時，可適度多預留約 ${worst.errorRatePercent}% 時間。"
            } else {
              "「${worst.categoryName}」實際花費較預期短，可將多餘時間撥給高優先度科目。"
            }
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = tip,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
fun FocusHeatmapCard(
  cells: List<FocusHourHeatmapCell>,
  modifier: Modifier = Modifier,
) {
  val dayLabels = listOf("一", "二", "三", "四", "五", "六", "日")
  val slotLabels = listOf("00", "04", "08", "12", "16", "20")
  val cellMap = cells.associateBy { it.dayOfWeek to it.hourSlot }
  val peak = cells.maxByOrNull { it.totalMinutes }?.takeIf { it.totalMinutes > 0 }

  ExpressiveSectionCard(
    title = "最常專注時段熱力圖",
    subtitle =
      if (peak != null) {
        "高峰時段：週${dayLabels.getOrElse(peak.dayOfWeek - 1) { "" }} ${slotLabels.getOrElse(peak.hourSlot) { "00" }}:00 起（累計 ${peak.totalMinutes} 分）"
      } else {
        "依星期與 4 小時區間彙整專注分佈"
      },
    icon = Icons.Default.GridView,
    modifier = modifier.testTag("analytics_focus_heatmap_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Spacer(modifier = Modifier.width(24.dp))
        slotLabels.forEach { slot ->
          Text(
            text = "${slot}h",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
          )
        }
      }

      (1..7).forEach { day ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = dayLabels[day - 1],
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
          )
          (0..5).forEach { slot ->
            val intensity = cellMap[day to slot]?.intensity ?: 0f
            val bgColor =
              when {
                intensity <= 0.01f -> MaterialTheme.colorScheme.surfaceContainerHighest
                intensity < 0.34f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                intensity < 0.67f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
                else -> MaterialTheme.colorScheme.primary
              }
            val cellBorderColor =
              if (intensity <= 0.01f) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            Box(
              modifier =
                Modifier.weight(1f)
                  .aspectRatio(1.6f)
                  .clip(RoundedCornerShape(6.dp))
                  .background(bgColor)
                  .border(1.dp, cellBorderColor, RoundedCornerShape(6.dp)),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "少",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(6.dp))
        listOf(
          MaterialTheme.colorScheme.surfaceContainerHighest,
          MaterialTheme.colorScheme.primary.copy(alpha = 0.36f),
          MaterialTheme.colorScheme.primary.copy(alpha = 0.68f),
          MaterialTheme.colorScheme.primary,
        ).forEach { color ->
          Box(
            modifier =
              Modifier.size(12.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
          )
          Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
          text = "多",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}
