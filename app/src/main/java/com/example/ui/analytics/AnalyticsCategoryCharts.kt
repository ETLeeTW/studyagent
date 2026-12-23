package com.example.ui.analytics

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDonutChartCard(
  categoryStats: List<CategoryStat>,
  totalTasks: Int,
  completedTasks: Int,
  modifier: Modifier = Modifier,
) {
  val nonEmpty = remember(categoryStats) { categoryStats.filter { it.totalCount > 0 } }
  var highlightedCategoryKey by remember { mutableStateOf<String?>(null) }
  var revealStarted by remember(categoryStats) { mutableStateOf(false) }
  LaunchedEffect(categoryStats) { revealStarted = true }

  val sweepRevealState =
    animateFloatAsState(
      targetValue = if (revealStarted) 1f else 0f,
      animationSpec = ExpressiveMotion.chartSpring(),
      label = "donut_sweep",
    )

  Card(
    modifier = modifier.fillMaxWidth().testTag("category_donut_chart_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(
        text = "類型分佈",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
      )

      if (nonEmpty.isEmpty()) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(140.dp)
              .clip(MaterialTheme.shapes.medium)
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "尚無任務",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Box(
            modifier = Modifier.size(152.dp),
            contentAlignment = Alignment.Center,
          ) {
            val gapDegrees = if (nonEmpty.size > 1) 6f else 0f
            val usableDegrees = 360f - gapDegrees * nonEmpty.size
            val totalFloat = nonEmpty.sumOf { it.totalCount }.toFloat().coerceAtLeast(1f)

            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
              val currentSweepReveal = sweepRevealState.value
              var currentAngle = -90f
              nonEmpty.forEach { stat ->
                val sliceSweep = (stat.totalCount / totalFloat) * usableDegrees * currentSweepReveal
                val isHighlighted = highlightedCategoryKey == stat.categoryKey
                val strokePx = if (isHighlighted) 24.dp.toPx() else 18.dp.toPx()
                val inset = strokePx / 2f
                if (size.width > strokePx && size.height > strokePx) {
                  drawArc(
                    color = StudySemanticColors.categoryColor(stat.colorHex),
                    startAngle = currentAngle,
                    sweepAngle = sliceSweep.coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                  )
                }
                currentAngle += sliceSweep + gapDegrees
              }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              val focusStat =
                highlightedCategoryKey?.let { key -> nonEmpty.firstOrNull { it.categoryKey == key } }
              Text(
                text = (focusStat?.totalCount ?: totalTasks).toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = focusStat?.categoryName ?: "完成 $completedTasks",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            nonEmpty.forEach { stat ->
              val catColor = StudySemanticColors.categoryColor(stat.colorHex)
              val isSelected = highlightedCategoryKey == stat.categoryKey
              val corner by
                animateDpAsState(
                  targetValue = if (isSelected) 20.dp else 10.dp,
                  animationSpec = ExpressiveMotion.spatialSpring(),
                  label = "legend_corner_${stat.categoryKey}",
                )
              val safeCorner = corner.coerceAtLeast(0.dp)
              Surface(
                modifier =
                  Modifier.clip(RoundedCornerShape(safeCorner))
                    .clickable {
                      highlightedCategoryKey =
                        if (highlightedCategoryKey == stat.categoryKey) null else stat.categoryKey
                    },
                shape = RoundedCornerShape(safeCorner),
                color =
                  if (isSelected) catColor.copy(alpha = 0.2f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier = Modifier.size(10.dp).clip(CircleShape).background(catColor)
                  )
                  Text(
                    text = "${stat.categoryName} ${stat.totalCount}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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

@Composable
fun CategoryCompletionChartCard(
  categoryStats: List<CategoryStat>,
  modifier: Modifier = Modifier,
) {
  val nonEmpty = remember(categoryStats) { categoryStats.filter { it.totalCount > 0 } }

  Card(
    modifier = modifier.fillMaxWidth().testTag("category_completion_chart_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        text = "類型完成率",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
      )

      if (nonEmpty.isEmpty()) {
        Text(
          text = "尚無資料",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        nonEmpty.forEach { stat ->
          val barColor = StudySemanticColors.categoryColor(stat.colorHex)
          val animatedRatioState =
            animateFloatAsState(
              targetValue = stat.completionRatio,
              animationSpec = ExpressiveMotion.chartSpring(),
              label = "cat_progress_${stat.categoryKey}",
            )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = stat.categoryName,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "${stat.completedCount}/${stat.totalCount} (${(stat.completionRatio * 100).roundToInt()}%)",
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            ExpressiveWavyProgressBar(
              progress = animatedRatioState.value.coerceIn(0f, 1f),
              activeColor = barColor,
              trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
          }
        }
      }
    }
  }
}
