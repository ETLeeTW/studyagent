package com.example.ui.analytics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PomodoroMode
import com.example.domain.SessionDeviationSummary
import com.example.ui.components.ExpressiveSegmentedSurface
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import java.util.Locale
import kotlin.math.roundToInt

const val RECENT_DEVIATION_PREVIEW_COUNT = 3

@Composable
fun DailyFocusBarChartCard(
  stats: List<DailyFocusStat>,
  averageMinutes: Float,
  averageSeconds: Int,
  totalSeconds: Int,
  totalDeviationSeconds: Int,
  totalSessions: Int,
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

  Card(
    modifier = modifier.fillMaxWidth().testTag("daily_focus_chart_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "專注趨勢",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "$totalSessions 次 · ${StudyFormatters.formatDurationSeconds(totalSeconds)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (totalSessions > 0) {
            Text(
              text = "偏差 ${StudyFormatters.formatDeviationSeconds(totalDeviationSeconds)}",
              style = MaterialTheme.typography.labelMedium,
              color =
                when {
                  totalDeviationSeconds > 0 -> MaterialTheme.colorScheme.error
                  totalDeviationSeconds < 0 -> MaterialTheme.colorScheme.tertiary
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
          }
        }
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Text(
            text = "日均 ${StudyFormatters.formatDurationSeconds(averageSeconds)}",
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }

      AnimatedVisibility(visible = selectedIndex != null && hasAnyData) {
        val item = selectedIndex?.let { stats.getOrNull(it) }
        if (item != null) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
          ) {
            Text(
              text =
                "${item.fullLabel}：實際 ${StudyFormatters.formatDurationSeconds(item.actualSeconds)}（${item.sessionCount} 次）· 偏差 ${StudyFormatters.formatDeviationSeconds(item.deviationSeconds)}",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }

      if (!hasAnyData) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(160.dp)
              .clip(MaterialTheme.shapes.medium)
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "尚無專注紀錄",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val barPrimary = MaterialTheme.colorScheme.secondary
        val barMuted = MaterialTheme.colorScheme.secondary.copy(alpha = 0.42f)
        val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        val avgLineColor = MaterialTheme.colorScheme.tertiary

        Canvas(
          modifier =
            Modifier.fillMaxWidth()
              .height(176.dp)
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
          val chartTop = 12.dp.toPx()
          val chartHeight = (chartBottom - chartTop).coerceAtLeast(1f)
          val count = stats.size.coerceAtLeast(1)
          val slotWidth = size.width / count
          val barWidth = (slotWidth * 0.56f).coerceIn(6.dp.toPx(), 26.dp.toPx())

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

          // Average dashed line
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

          val currentReveal = revealProgressState.value
          stats.forEachIndexed { idx, stat ->
            val ratio = (stat.chartMinutes / maxMinutes).coerceIn(0f, 1f)
            val animatedHeight = (chartHeight * ratio * currentReveal).coerceIn(0f, chartHeight)
            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
            val top = chartBottom - animatedHeight
            val isSelected = selectedIndex == idx
            val radius = (barWidth / 2f).coerceAtMost(10.dp.toPx())

            // Subtle track behind bar
            drawRoundRect(
              color = gridColor.copy(alpha = 0.16f),
              topLeft = Offset(left, chartTop),
              size = Size(barWidth, chartHeight),
              cornerRadius = CornerRadius(radius, radius),
            )

            if (animatedHeight > 1f) {
              drawRoundRect(
                brush =
                  Brush.verticalGradient(
                    colors =
                      if (isSelected) listOf(barPrimary, barPrimary.copy(alpha = 0.8f))
                      else listOf(barMuted, barMuted.copy(alpha = 0.65f))
                  ),
                topLeft = Offset(left, top),
                size = Size(barWidth, animatedHeight),
                cornerRadius = CornerRadius(radius, radius),
              )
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
            if (idx % step == 0 || idx == stats.lastIndex) {
              Text(
                text = stat.shortLabel,
                style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color =
                  if (selectedIndex == idx) MaterialTheme.colorScheme.secondary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun FocusDeviationCard(
  focusSummary: SessionDeviationSummary,
  breakSummary: SessionDeviationSummary,
  recentFocusItems: List<FocusSessionDeviationItem>,
  recentBreakItems: List<FocusSessionDeviationItem>,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  var focusExpanded by rememberSaveable { mutableStateOf(false) }
  var breakExpanded by rememberSaveable { mutableStateOf(false) }

  Card(
    modifier = modifier.fillMaxWidth().testTag("focus_deviation_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(
        text = "計時偏差",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )

      DeviationSummarySection(
        title = "專注（${focusSummary.sessionCount} 次）",
        summary = focusSummary,
        tagPrefix = "focus_deviation",
        accentColor = MaterialTheme.colorScheme.secondary,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

      DeviationSummarySection(
        title = "休息（${breakSummary.sessionCount} 次）",
        summary = breakSummary,
        tagPrefix = "break_deviation",
        accentColor = MaterialTheme.colorScheme.tertiary,
      )

      if (recentFocusItems.isEmpty() && recentBreakItems.isEmpty()) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
              .padding(vertical = 22.dp, horizontal = 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "尚無偏差紀錄",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

        if (recentFocusItems.isNotEmpty()) {
          CollapsibleDeviationSessionGroup(
            title = "近期專注",
            items = recentFocusItems,
            accentColor = MaterialTheme.colorScheme.secondary,
            expanded = focusExpanded,
            onToggleExpanded = { focusExpanded = !focusExpanded },
            toggleTestTag = "focus_recent_toggle_button",
            onEditSession = onEditSession,
          )
        }
        if (recentBreakItems.isNotEmpty()) {
          CollapsibleDeviationSessionGroup(
            title = "近期休息",
            items = recentBreakItems,
            accentColor = MaterialTheme.colorScheme.tertiary,
            expanded = breakExpanded,
            onToggleExpanded = { breakExpanded = !breakExpanded },
            toggleTestTag = "break_recent_toggle_button",
            onEditSession = null,
          )
        }
      }
    }
  }
}

@Composable
private fun CollapsibleDeviationSessionGroup(
  title: String,
  items: List<FocusSessionDeviationItem>,
  accentColor: Color,
  expanded: Boolean,
  onToggleExpanded: () -> Unit,
  toggleTestTag: String,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)?,
) {
  val previewItems = items.take(RECENT_DEVIATION_PREVIEW_COUNT)
  val hiddenItems = items.drop(RECENT_DEVIATION_PREVIEW_COUNT)
  val hasOverflow = hiddenItems.isNotEmpty()
  val isExpanded = hasOverflow && expanded
  val visibleTotal = if (isExpanded) items.size else previewItems.size

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accentColor))
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
      ) {
        Text(
          text =
            if (hasOverflow && !isExpanded) "顯示 ${previewItems.size} / ${items.size} 筆"
            else "${items.size} 筆",
          style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
      previewItems.forEachIndexed { index, item ->
        ExpressiveSegmentedSurface(
          index = index,
          totalCount = visibleTotal,
          containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
          tonalElevation = 0.dp,
        ) { _ ->
          DeviationSessionRow(
            item = item,
            onEditSession = onEditSession,
          )
        }
      }

      AnimatedVisibility(
        visible = isExpanded,
        enter =
          expandVertically(animationSpec = ExpressiveMotion.spatialSpring()) +
            fadeIn(animationSpec = ExpressiveMotion.effectsSpring()),
        exit =
          shrinkVertically(animationSpec = ExpressiveMotion.spatialSpring()) +
            fadeOut(animationSpec = ExpressiveMotion.effectsSpring()),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          hiddenItems.forEachIndexed { offset, item ->
            ExpressiveSegmentedSurface(
              index = previewItems.size + offset,
              totalCount = items.size,
              containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
              tonalElevation = 0.dp,
            ) { _ ->
              DeviationSessionRow(
                item = item,
                onEditSession = onEditSession,
              )
            }
          }
        }
      }
    }

    if (hasOverflow) {
      FilledTonalButton(
        onClick = onToggleExpanded,
        shape = RoundedCornerShape(24.dp),
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        modifier =
          Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag(toggleTestTag),
      ) {
        Icon(
          imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (isExpanded) "收合紀錄" else "展開其餘 ${hiddenItems.size} 筆",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun DeviationSummarySection(
  title: String,
  summary: SessionDeviationSummary,
  tagPrefix: String,
  accentColor: Color,
) {
  Column(
    modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier = Modifier.size(10.dp).clip(CircleShape).background(accentColor)
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }
      Surface(
        shape = MaterialTheme.shapes.medium,
        color =
          when {
            summary.totalDeviationSeconds > 0 -> MaterialTheme.colorScheme.errorContainer
            summary.totalDeviationSeconds < 0 -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
          },
      ) {
        Text(
          text =
            if (summary.sessionCount > 0) {
              "平均 ${StudyFormatters.formatDeviationSeconds(summary.averageDeviationSeconds)}"
            } else {
              "尚無紀錄"
            },
          style = MonoBadgeTextStyle,
          color =
            when {
              summary.totalDeviationSeconds > 0 -> MaterialTheme.colorScheme.onErrorContainer
              summary.totalDeviationSeconds < 0 -> MaterialTheme.colorScheme.onTertiaryContainer
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      DeviationCountPill(
        label = "超時",
        count = summary.overtimeCount,
        durationSubtext =
          if (summary.totalOvertimeSeconds > 0) "+${StudyFormatters.formatDurationSeconds(summary.totalOvertimeSeconds)}"
          else null,
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.weight(1f).testTag("${tagPrefix}_overtime_pill"),
      )
      DeviationCountPill(
        label = "準時",
        count = summary.onTimeCount,
        durationSubtext = null,
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.weight(1f).testTag("${tagPrefix}_ontime_pill"),
      )
      DeviationCountPill(
        label = "提前",
        count = summary.earlyCount,
        durationSubtext =
          if (summary.totalEarlySeconds > 0) "-${StudyFormatters.formatDurationSeconds(summary.totalEarlySeconds)}"
          else null,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.weight(1f).testTag("${tagPrefix}_early_pill"),
      )
    }
  }
}

@Composable
private fun DeviationSessionRow(
  item: FocusSessionDeviationItem,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)?,
) {
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .let { base ->
          if (onEditSession != null) base.clickable { onEditSession(item) } else base
        }
        .testTag("analytics_session_row_${item.id}"),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(
            start = 14.dp,
            end = if (onEditSession != null) 4.dp else 14.dp,
            top = 10.dp,
            bottom = 10.dp,
          ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (item.mode != PomodoroMode.FOCUS) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
            ) {
              Text(
                text = item.mode.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          Text(
            text = item.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text =
            "${StudyFormatters.formatDurationSeconds(item.plannedSeconds)} → ${StudyFormatters.formatDurationSeconds(item.actualSeconds)} · ${StudyFormatters.formatTimeOnly(item.completedAtMillis)}",
          style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color =
            when {
              item.deviationSeconds > 0 -> MaterialTheme.colorScheme.errorContainer
              item.deviationSeconds < 0 -> MaterialTheme.colorScheme.tertiaryContainer
              else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
          Text(
            text = StudyFormatters.formatDeviationSeconds(item.deviationSeconds),
            style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            fontWeight = FontWeight.SemiBold,
            color =
              when {
                item.deviationSeconds > 0 -> MaterialTheme.colorScheme.onErrorContainer
                item.deviationSeconds < 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        if (onEditSession != null) {
          IconButton(
            onClick = { onEditSession(item) },
            modifier = Modifier.testTag("analytics_edit_session_${item.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.Edit,
              contentDescription = "變更所屬項目",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DeviationCountPill(
  label: String,
  count: Int,
  durationSubtext: String?,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color = containerColor,
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = "$count 次",
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
        fontWeight = FontWeight.Bold,
        color = contentColor,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
      )
      if (durationSubtext != null) {
        Text(
          text = durationSubtext,
          style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
          color = contentColor,
        )
      }
    }
  }
}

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
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(
        text = "類型分佈",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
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
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        text = "類型完成率",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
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
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .height(12.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            ) {
              val minVisibleFraction = if (stat.completedCount > 0) 0.04f else 0f
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .graphicsLayer {
                      scaleX = animatedRatioState.value.coerceIn(minVisibleFraction, 1f)
                      transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .clip(CircleShape)
                    .background(barColor)
              )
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
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "每週課時",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = StudyFormatters.formatDurationMinutes(totalWeeklyMinutes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (!hasCourses) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(120.dp)
              .clip(MaterialTheme.shapes.medium)
              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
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
        val todayColor = MaterialTheme.colorScheme.tertiary
        val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

        Row(
          modifier = Modifier.fillMaxWidth().height(150.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Bottom,
        ) {
          weeklyStats.forEach { stat ->
            val ratio = (stat.totalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
            val isToday = stat.dayOfWeek == today
            val barColor = if (isToday) todayColor else activeColor

            Column(
              modifier = Modifier.weight(1f),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.Bottom,
            ) {
              Text(
                text =
                  if (stat.totalMinutes > 0) String.format(Locale.US, "%.1fh", stat.hours)
                  else "-",
                style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color =
                  if (isToday) todayColor else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Box(
                modifier =
                  Modifier.width(24.dp)
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(trackColor),
                contentAlignment = Alignment.BottomCenter,
              ) {
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(96.dp)
                      .graphicsLayer {
                        scaleY = (ratio * revealProgressState.value).coerceIn(0f, 1f)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                      }
                      .clip(RoundedCornerShape(12.dp))
                      .background(barColor)
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = stat.shortLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                color =
                  if (isToday) todayColor else MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }
  }
}
