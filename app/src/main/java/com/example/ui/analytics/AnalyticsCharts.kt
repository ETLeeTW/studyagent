package com.example.ui.analytics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EditorialNumericStyle
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import java.util.Locale

@Composable
fun DailyFocusBarChartCard(
  stats: List<DailyFocusStat>,
  averageMinutes: Float,
  averageSeconds: Int,
  totalSeconds: Int,
  totalDeviationSeconds: Int,
  totalSessions: Int,
  rangeLabel: String = "",
  modifier: Modifier = Modifier,
) {
  var selectedIndex by remember(stats) {
    mutableStateOf(stats.indexOfLast { it.actualSeconds > 0 }.takeIf { it >= 0 })
  }
  var revealStarted by remember(stats) { mutableStateOf(false) }
  LaunchedEffect(stats) { revealStarted = true }

  val revealProgressState =
    animateFloatAsState(
      targetValue = if (revealStarted) 1f else 0f,
      animationSpec = ExpressiveMotion.chartSpring(),
      label = "focus_bar_reveal",
    )

  val maxMinutes =
    remember(stats) { (stats.maxOfOrNull { it.chartMinutes } ?: 0f).coerceAtLeast(30f) }
  val hasAnyData = stats.any { it.actualSeconds > 0 }
  val peakIndex =
    remember(stats) {
      if (!hasAnyData) -1 else stats.indices.maxByOrNull { stats[it].actualSeconds } ?: -1
    }
  val peakStat = stats.getOrNull(peakIndex)

  Card(
    modifier = modifier.fillMaxWidth().testTag("daily_focus_chart_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = if (rangeLabel.isNotBlank()) "專注趨勢 · $rangeLabel" else "專注趨勢",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = StudyFormatters.formatDurationSeconds(totalSeconds),
            style = EditorialNumericStyle.copy(fontSize = MaterialTheme.typography.headlineMedium.fontSize),
            color = MaterialTheme.colorScheme.primary,
          )
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "$totalSessions 次專注",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (totalSessions > 0) {
              Text(
                text = "· 偏差 ${StudyFormatters.formatDeviationSeconds(totalDeviationSeconds)}",
                style = MaterialTheme.typography.labelMedium,
                color =
                  when {
                    totalDeviationSeconds > 0 -> MaterialTheme.colorScheme.tertiary
                    totalDeviationSeconds < 0 -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
              )
            }
          }
        }
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Text(
              text = "日均 ${StudyFormatters.formatDurationSeconds(averageSeconds)}",
              style = MonoBadgeTextStyle,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
          if (peakStat != null && peakStat.actualSeconds > 0) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
              Text(
                text = "峰值 ${StudyFormatters.formatDurationSeconds(peakStat.actualSeconds)}",
                style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
          }
        }
      }

      AnimatedVisibility(visible = selectedIndex != null && hasAnyData) {
        val item = selectedIndex?.let { stats.getOrNull(it) }
        if (item != null) {
          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${item.fullLabel} · ${item.sessionCount} 次",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text =
                  "${StudyFormatters.formatDurationSeconds(item.actualSeconds)}（${StudyFormatters.formatDeviationSeconds(item.deviationSeconds)}）",
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }
      }

      if (!hasAnyData) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(168.dp)
              .clip(MaterialTheme.shapes.large)
              .background(MaterialTheme.colorScheme.surfaceContainer),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "尚無專注紀錄",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val barPrimary = MaterialTheme.colorScheme.primary
        val barAccent = MaterialTheme.colorScheme.secondary
        val barMuted = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        val avgLineColor = MaterialTheme.colorScheme.tertiary
        val peakDotColor = MaterialTheme.colorScheme.tertiary
        val surfaceDotRing = MaterialTheme.colorScheme.surfaceContainerLow

        val maxLabel = "${maxMinutes.toInt()}分"
        val midLabel = "${(maxMinutes / 2f).toInt()}分"
        Row(
          modifier = Modifier.fillMaxWidth().height(186.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Column(
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
          ) {
            Text(
              text = maxLabel,
              style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = midLabel,
              style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "0",
              style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Box(modifier = Modifier.weight(1f).height(186.dp)) {
          Canvas(
            modifier =
              Modifier.fillMaxSize()
                .pointerInput(stats) {
                  detectTapGestures { offset ->
                    if (stats.isNotEmpty()) {
                      val slotWidth = size.width.toFloat() / stats.size
                      val tappedIdx = (offset.x / slotWidth).toInt().coerceIn(0, stats.lastIndex)
                      selectedIndex = tappedIdx
                    }
                  }
                }
          ) {
            val chartBottom = size.height - 8.dp.toPx()
            val chartTop = 16.dp.toPx()
            val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
            val count = stats.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val baseBarWidth = (slotWidth * 0.56f).coerceIn(6.dp.toPx(), 28.dp.toPx())

            // Horizontal reference grid lines
            listOf(0.5f, 1f).forEach { fraction ->
              val y = chartBottom - chartHeight * fraction
              drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
              )
            }

            val currentReveal = revealProgressState.value
            stats.forEachIndexed { idx, stat ->
              val ratio = (stat.chartMinutes / maxMinutes).coerceIn(0f, 1f)
              val isSelected = selectedIndex == idx
              val isPeak = idx == peakIndex && stat.actualSeconds > 0
              val barWidth =
                if (isSelected) (baseBarWidth * 1.16f).coerceAtMost(slotWidth * 0.84f)
                else baseBarWidth
              val animatedHeight = (chartHeight * ratio * currentReveal).coerceIn(0f, chartHeight)
              val left = idx * slotWidth + (slotWidth - barWidth) / 2f
              val top = chartBottom - animatedHeight
              val radius = (barWidth / 2f).coerceAtMost(14.dp.toPx())

              // Subtle highlight backing for selected bar slot
              if (isSelected) {
                val haloPad = 3.dp.toPx()
                drawRoundRect(
                  color = barPrimary.copy(alpha = 0.14f),
                  topLeft = Offset(left - haloPad, chartTop - haloPad),
                  size = Size(barWidth + haloPad * 2f, chartHeight + haloPad * 2f),
                  cornerRadius = CornerRadius(radius + haloPad, radius + haloPad),
                )
              }

              // M3 Expressive capsule tonal track behind bar (matching corner radius)
              drawRoundRect(
                color = trackColor,
                topLeft = Offset(left, chartTop),
                size = Size(barWidth, chartHeight),
                cornerRadius = CornerRadius(radius, radius),
              )

              if (animatedHeight > 1f) {
                drawRoundRect(
                  brush =
                    Brush.verticalGradient(
                      colors =
                        when {
                          isSelected -> listOf(barPrimary, barAccent)
                          isPeak -> listOf(barAccent, barAccent.copy(alpha = 0.78f))
                          else -> listOf(barMuted, barMuted.copy(alpha = 0.65f))
                        }
                    ),
                  topLeft = Offset(left, top),
                  size = Size(barWidth, animatedHeight),
                  cornerRadius = CornerRadius(radius, radius),
                )

                if (isSelected) {
                  drawRoundRect(
                    color = barPrimary,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, animatedHeight),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 2.dp.toPx()),
                  )
                }

                // Peak / Selected dot callout at top of capsule bar
                if (isPeak || isSelected) {
                  val cx = left + barWidth / 2f
                  val dotCy = (top - 6.dp.toPx()).coerceAtLeast(6.dp.toPx())
                  drawCircle(
                    color = surfaceDotRing,
                    radius = 5.dp.toPx(),
                    center = Offset(cx, dotCy),
                  )
                  drawCircle(
                    color = if (isSelected) barPrimary else peakDotColor,
                    radius = 3.2.dp.toPx(),
                    center = Offset(cx, dotCy),
                  )
                }
              }
            }

            // Average dashed line rendered across bars
            if (averageMinutes > 0f) {
              val avgY = chartBottom - chartHeight * (averageMinutes / maxMinutes).coerceIn(0f, 1f)
              drawLine(
                color = avgLineColor,
                start = Offset(0f, avgY),
                end = Offset(size.width, avgY),
                strokeWidth = 1.8.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
              )
            }
          }

          if (averageMinutes > 0f) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
              modifier = Modifier.align(Alignment.TopEnd).padding(top = 2.dp),
            ) {
              Text(
                text = "均線",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
          }
        }

        // X-axis labels (show evenly spaced labels for 14/30d, all for 7d)
        val step =
          when {
            stats.size <= 7 -> 1
            stats.size <= 14 -> 2
            else -> 5
          }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          stats.forEachIndexed { idx, stat ->
            val showLabel = (idx % step == 0 && (stats.lastIndex - idx >= step || idx == stats.lastIndex)) || idx == stats.lastIndex
            if (showLabel) {
              val isSelected = selectedIndex == idx
              Surface(
                shape = RoundedCornerShape(999.dp),
                color =
                  if (isSelected) MaterialTheme.colorScheme.primaryContainer
                  else Color.Transparent,
                modifier =
                  Modifier.clip(RoundedCornerShape(999.dp))
                    .clickable { selectedIndex = idx },
              ) {
                Text(
                  text = stat.shortLabel,
                  style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                  softWrap = false,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}


@Composable
fun WeeklyCourseLoadChartCard(
  weeklyStats: List<WeekdayCourseStat>,
  totalWeeklyMinutes: Int,
  modifier: Modifier = Modifier,
) {
  val today = remember { StudyFormatters.todayDayOfWeek() }
  val maxMinutes = remember(weeklyStats) { (weeklyStats.maxOfOrNull { it.totalMinutes } ?: 0).coerceAtLeast(120) }
  val hasCourses = weeklyStats.any { it.totalMinutes > 0 }
  val peakIndex =
    remember(weeklyStats) {
      if (!hasCourses) -1 else weeklyStats.indices.maxByOrNull { weeklyStats[it].totalMinutes } ?: -1
    }
  var selectedIndex by
    remember(weeklyStats) {
      mutableStateOf(
        weeklyStats.indexOfFirst { it.dayOfWeek == today && it.totalMinutes > 0 }
          .takeIf { it >= 0 }
          ?: peakIndex.takeIf { it >= 0 }
      )
    }

  var revealStarted by remember(weeklyStats) { mutableStateOf(false) }
  LaunchedEffect(weeklyStats) { revealStarted = true }
  val revealProgressState =
    animateFloatAsState(
      targetValue = if (revealStarted) 1f else 0f,
      animationSpec = ExpressiveMotion.chartSpring(),
      label = "weekly_course_reveal",
    )

  Card(
    modifier = modifier.fillMaxWidth().testTag("weekly_course_chart_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "每週課時",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = StudyFormatters.formatDurationMinutes(totalWeeklyMinutes),
            style = EditorialNumericStyle.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
            color = MaterialTheme.colorScheme.primary,
          )
        }
        val selectedStat = selectedIndex?.let { weeklyStats.getOrNull(it) }
        if (selectedStat != null && hasCourses) {
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Text(
              text = "${selectedStat.shortLabel} ${String.format(Locale.US, "%.1fh", selectedStat.hours)}",
              style = MonoBadgeTextStyle,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }

      if (!hasCourses) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(120.dp)
              .clip(MaterialTheme.shapes.large)
              .background(MaterialTheme.colorScheme.surfaceContainer),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "尚無課程",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val activeColor = MaterialTheme.colorScheme.primary
        val activeMuted = MaterialTheme.colorScheme.primary.copy(alpha = 0.56f)
        val todayColor = MaterialTheme.colorScheme.tertiary
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

        Row(
          modifier = Modifier.fillMaxWidth().height(166.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.Bottom,
        ) {
          weeklyStats.forEachIndexed { idx, stat ->
            val ratio = (stat.totalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
            val isToday = stat.dayOfWeek == today
            val isSelected = selectedIndex == idx
            val isPeak = idx == peakIndex && stat.totalMinutes > 0
            val barWidth by
              animateDpAsState(
                targetValue = if (isSelected) 30.dp else 22.dp,
                animationSpec = ExpressiveMotion.spatialSpring(),
                label = "weekly_bar_w_$idx",
              )
            val barBrush =
              when {
                isToday -> Brush.verticalGradient(listOf(todayColor, todayColor.copy(alpha = 0.8f)))
                isSelected -> Brush.verticalGradient(listOf(activeColor, MaterialTheme.colorScheme.secondary))
                else -> Brush.verticalGradient(listOf(activeMuted, activeMuted.copy(alpha = 0.72f)))
              }

            Column(
              modifier =
                Modifier.weight(1f)
                  .clip(MaterialTheme.shapes.medium)
                  .clickable { selectedIndex = idx }
                  .padding(vertical = 2.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Bottom,
            ) {
              Text(
                text =
                  if (stat.totalMinutes > 0) String.format(Locale.US, "%.1fh", stat.hours)
                  else "-",
                style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                color =
                  when {
                    isToday -> todayColor
                    isSelected -> activeColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
              )
              Spacer(modifier = Modifier.height(6.dp))
              Box(
                modifier =
                  Modifier.width(barWidth)
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(trackColor),
                contentAlignment = Alignment.BottomCenter,
              ) {
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(100.dp)
                      .graphicsLayer {
                        scaleY = (ratio * revealProgressState.value).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                      }
                      .clip(RoundedCornerShape(999.dp))
                      .background(barBrush)
                )
                if (isPeak && stat.totalMinutes > 0) {
                  Box(
                    modifier =
                      Modifier.align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(
                          if (isToday) todayColor else MaterialTheme.colorScheme.secondary
                        )
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                shape = RoundedCornerShape(999.dp),
                color =
                  when {
                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                    isToday -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> Color.Transparent
                  },
              ) {
                Text(
                  text = stat.shortLabel,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                  color =
                    when {
                      isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                      isToday -> MaterialTheme.colorScheme.onTertiaryContainer
                      else -> MaterialTheme.colorScheme.onSurface
                    },
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}
