package com.example.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.FocusHourHeatmapCell
import com.example.domain.StudyDigestSummary
import com.example.domain.SubjectEstimationInsight
import com.example.domain.SubjectFocusStat
import com.example.ui.components.ExpressiveSectionCard
import com.example.ui.theme.MonoBadgeTextStyle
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudySummaryDigestCard(
  rangeLabel: String,
  digest: StudyDigestSummary,
  onAddManualFocus: () -> Unit,
  onShareDigest: () -> Unit,
  onExportCsv: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ExpressiveSectionCard(
    title = "學習摘要與建議",
    subtitle = "$rangeLabel 節奏重點彙整",
    icon = Icons.Default.AutoAwesome,
    modifier = modifier.testTag("analytics_digest_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (digest.headline.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = digest.headline,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }

      digest.highlights.forEach { bullet ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Box(
            modifier =
              Modifier.padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
          )
          Text(
            text = bullet,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalButton(
          onClick = onAddManualFocus,
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("add_manual_focus_button"),
        ) {
          Icon(
            imageVector = Icons.Default.AddCircleOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("補登專注")
        }

        OutlinedButton(
          onClick = onShareDigest,
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("share_study_digest_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Share,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("分享摘要")
        }

        OutlinedButton(
          onClick = onExportCsv,
          shape = RoundedCornerShape(16.dp),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("export_analytics_csv_button"),
        ) {
          Icon(
            imageVector = Icons.Default.Download,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("匯出 CSV")
        }
      }
    }
  }
}

@Composable
fun SubjectFocusBreakdownCard(
  stats: List<SubjectFocusStat>,
  modifier: Modifier = Modifier,
) {
  val maxSeconds = (stats.maxOfOrNull { it.focusSeconds } ?: 0).coerceAtLeast(1)

  ExpressiveSectionCard(
    title = "各科目投入與進度",
    subtitle = "依任務課程欄位統計專注時長與完成進度",
    icon = Icons.Default.MenuBook,
    modifier = modifier.testTag("analytics_subject_focus_card"),
  ) {
    if (stats.isEmpty()) {
      Text(
        text = "在任務填寫課程名稱後，即可在此檢視各科投入時間與達成狀況。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        stats.take(8).forEach { stat ->
          val progress = (stat.focusSeconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stat.courseName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "完成 ${stat.completedTasks}/${stat.totalTasks}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                  Text(
                    text = "${stat.focusMinutes} 分 · ${stat.sessionCount} 次",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
            }
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
              color = MaterialTheme.colorScheme.primary,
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
fun CourseCreditFocusCard(
  stats: List<CourseCreditFocusStat>,
  totalCredits: Float,
  onOpenTimetable: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val subtitle =
    if (totalCredits > 0f) {
      val crText = if (totalCredits % 1f == 0f) "${totalCredits.toInt()}" else "%.1f".format(totalCredits)
      "目前篩選學期共 $crText 學分 · 點擊課程前往課表調整學分與缺課上限"
    } else {
      "點擊課程或下方按鈕前往課表，設定學分數與缺課上限後即可檢視健康度"
    }

  ExpressiveSectionCard(
    title = "學分投入與出席統計",
    subtitle = subtitle,
    icon = Icons.Default.School,
    modifier = modifier.testTag("analytics_course_credit_card"),
  ) {
    if (stats.isEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "目前尚無課程資料，請先於「課表」新增或匯入課程。",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.material3.FilledTonalButton(
          onClick = onOpenTimetable,
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("credit_card_open_timetable_button"),
        ) {
          Text("前往課表設定")
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        stats.take(8).forEach { item ->
          val isAbsenceWarning =
            item.maxAbsenceLimit > 0 && item.absenceCount >= item.maxAbsenceLimit
          Surface(
            shape = RoundedCornerShape(14.dp),
            color =
              if (isAbsenceWarning) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
              else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenTimetable),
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
                  text = item.courseName,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Row(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (item.credits > 0f) {
                    val cr =
                      if (item.credits % 1f == 0f) "${item.credits.toInt()}"
                      else "%.1f".format(item.credits)
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                      Text(
                        text = "$cr 學分",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                      )
                    }
                  }
                  if (item.targetScore.isNotBlank()) {
                    Surface(
                      shape = RoundedCornerShape(999.dp),
                      color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                      Text(
                        text = "目標 ${item.targetScore}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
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
                val perCreditText =
                  if (item.credits > 0f && item.focusMinutes > 0) {
                    "累計 ${item.focusMinutes} 分（約 ${item.minutesPerCredit.toInt()} 分/學分）"
                  } else {
                    "累計專注 ${item.focusMinutes} 分"
                  }
                Text(
                  text = perCreditText,
                  style = MonoBadgeTextStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.absenceCount > 0 || item.maxAbsenceLimit > 0) {
                  Text(
                    text =
                      if (item.maxAbsenceLimit > 0) "缺 ${item.absenceCount}/${item.maxAbsenceLimit}"
                      else "缺 ${item.absenceCount} 次",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color =
                      if (isAbsenceWarning) MaterialTheme.colorScheme.error
                      else MaterialTheme.colorScheme.onSurfaceVariant,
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
