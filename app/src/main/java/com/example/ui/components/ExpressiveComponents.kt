package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExpressiveMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material 3 Expressive connected toggle button group with spring-animated corner morphing.
 */
@Composable
fun <T> ExpressiveConnectedSegmentedRow(
  items: List<T>,
  selectedItem: T,
  onSelect: (T) -> Unit,
  labelOf: (T) -> String,
  modifier: Modifier = Modifier,
  tagPrefix: String = "expressive_seg",
  tagOf: ((Int, T) -> String)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items.forEachIndexed { index, item ->
      val selected = item == selectedItem
      val interactionSource = remember { MutableInteractionSource() }
      val pressed by interactionSource.collectIsPressedAsState()

      val startOuter = if (index == 0) 24.dp else 8.dp
      val endOuter = if (index == items.lastIndex) 24.dp else 8.dp
      val targetStartCorner = if (selected) 24.dp else startOuter
      val targetEndCorner = if (selected) 24.dp else endOuter

      val startCorner by
        animateDpAsState(
          targetValue = targetStartCorner,
          animationSpec = ExpressiveMotion.spatialSpring(),
          label = "seg_start_$index",
        )
      val endCorner by
        animateDpAsState(
          targetValue = targetEndCorner,
          animationSpec = ExpressiveMotion.spatialSpring(),
          label = "seg_end_$index",
        )
      val scale by
        animateFloatAsState(
          targetValue = if (pressed) 0.95f else 1f,
          animationSpec = ExpressiveMotion.fastSpring(),
          label = "seg_scale_$index",
        )
      val containerColor by
        animateColorAsState(
          targetValue =
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
          animationSpec = ExpressiveMotion.effectsSpring(),
          label = "seg_bg_$index",
        )
      val contentColor by
        animateColorAsState(
          targetValue =
            if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          animationSpec = ExpressiveMotion.effectsSpring(),
          label = "seg_fg_$index",
        )

      val shape =
        RoundedCornerShape(
          topStart = startCorner.coerceAtLeast(0.dp),
          bottomStart = startCorner.coerceAtLeast(0.dp),
          topEnd = endCorner.coerceAtLeast(0.dp),
          bottomEnd = endCorner.coerceAtLeast(0.dp),
        )

      Surface(
        modifier =
          Modifier.weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
            }
            .clip(shape)
            .clickable(
              interactionSource = interactionSource,
              indication = androidx.compose.material3.ripple(),
              role = Role.RadioButton,
              onClick = { onSelect(item) },
            )
            .testTag(tagOf?.invoke(index, item) ?: "${tagPrefix}_$index"),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
        ) {
          Text(
            text = labelOf(item),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

/**
 * Material 3 Expressive wavy determinate progress indicator.
 */
@Composable
fun ExpressiveWavyProgressBar(
  progress: Float,
  modifier: Modifier = Modifier,
  activeColor: Color = MaterialTheme.colorScheme.primary,
  trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
  strokeWidth: Dp = 6.dp,
  amplitude: Dp = 3.dp,
) {
  val clamped = progress.coerceIn(0f, 1f)
  val animatedProgress by
    animateFloatAsState(
      targetValue = clamped,
      animationSpec = ExpressiveMotion.chartSpring(),
      label = "wavy_progress",
    )
  val transition = rememberInfiniteTransition(label = "wavy_phase")
  val phase by
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1600, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "wavy_phase_float",
    )

  Canvas(modifier = modifier.fillMaxWidth().height(18.dp)) {
    val safeProgress = animatedProgress.coerceIn(0f, 1f)
    val strokePx = strokeWidth.toPx()
    val ampPx = amplitude.toPx()
    val centerY = size.height / 2f
    val usableWidth = (size.width - strokePx).coerceAtLeast(1f)
    val startX = strokePx / 2f
    val activeEndX = startX + usableWidth * safeProgress

    // Background track
    if (activeEndX < startX + usableWidth) {
      val trackStart = if (safeProgress > 0.02f) activeEndX + strokePx else startX
      if (trackStart < startX + usableWidth) {
        drawLine(
          color = trackColor,
          start = Offset(trackStart, centerY),
          end = Offset(startX + usableWidth, centerY),
          strokeWidth = strokePx * 0.72f,
          cap = StrokeCap.Round,
        )
      }
    }

    if (safeProgress > 0.01f) {
      val path = Path()
      val wavelength = 28.dp.toPx()
      val steps = ((activeEndX - startX) / 3f).toInt().coerceAtLeast(8)
      for (i in 0..steps) {
        val t = i.toFloat() / steps.toFloat()
        val x = startX + (activeEndX - startX) * t
        val angle = ((x - startX) / wavelength) * (2f * PI).toFloat() - phase
        val edgeTaper = if (t > 0.9f) ((1f - t) / 0.1f) else 1f
        val y = centerY + sin(angle) * ampPx * edgeTaper
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      drawPath(
        path = path,
        color = activeColor,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )
    }
  }
}

/**
 * Material 3 Expressive morphing polygon loading indicator.
 */
@Composable
fun ExpressiveMorphingLoader(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  size: Dp = 28.dp,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "expressive_loader")
  val rotation by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2200, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "loader_rot",
    )
  val morph by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 900),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "loader_morph",
    )

  Canvas(modifier = modifier.size(size)) {
    val cx = this.size.width / 2f
    val cy = this.size.height / 2f
    val baseRadius = (minOf(this.size.width, this.size.height) / 2f) * 0.78f
    val lobes = 6
    val depth = 0.14f + 0.16f * morph
    val rotRad = (rotation * PI / 180.0).toFloat()
    val points = 72
    val path = Path()
    for (i in 0..points) {
      val theta = (i.toFloat() / points) * (2f * PI).toFloat()
      val r = baseRadius * (1f + depth * cos(lobes * theta))
      val angle = theta + rotRad
      val x = cx + r * cos(angle)
      val y = cy + r * sin(angle)
      if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
  }
}

/**
 * Material 3 Expressive floating toolbar container.
 */
@Composable
fun ExpressiveFloatingToolbar(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  content: @Composable RowScope.() -> Unit,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(32.dp),
    color = containerColor,
    contentColor = contentColor,
    tonalElevation = 6.dp,
    shadowElevation = 8.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
      content = content,
    )
  }
}
