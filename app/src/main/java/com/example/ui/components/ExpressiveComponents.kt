package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
  enabled: Boolean = true,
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
      val scaleState =
        animateFloatAsState(
          targetValue = if (pressed) 0.95f else 1f,
          animationSpec = ExpressiveMotion.fastSpring(),
          label = "seg_scale_$index",
        )
      val containerColor by
        animateColorAsState(
          targetValue =
            when {
              selected && enabled -> MaterialTheme.colorScheme.primary
              selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
              enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
              else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
            },
          animationSpec = ExpressiveMotion.effectsSpring(),
          label = "seg_bg_$index",
        )
      val contentColor by
        animateColorAsState(
          targetValue =
            when {
              selected -> MaterialTheme.colorScheme.onPrimary
              enabled -> MaterialTheme.colorScheme.onSurfaceVariant
              else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            },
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
              val s = if (enabled) scaleState.value else 1f
              scaleX = s
              scaleY = s
            }
            .clip(shape)
            .clickable(
              enabled = enabled,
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
 * Material 3 Expressive exposed dropdown selector with animated chevron, optional color dot,
 * supporting option descriptions, and 48.dp accessible menu rows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ExpressiveDropdownField(
  label: String,
  options: List<T>,
  selectedOption: T?,
  onSelect: (T) -> Unit,
  labelOf: (T) -> String,
  modifier: Modifier = Modifier,
  placeholder: String = "請選擇",
  descriptionOf: ((T) -> String?)? = null,
  swatchColorOf: ((T) -> Color?)? = null,
  leadingIcon: ImageVector? = null,
  enabled: Boolean = true,
  fieldTestTag: String? = null,
  itemTagOf: ((Int, T) -> String)? = null,
) {
  var expanded by remember { mutableStateOf(false) }
  val chevronRotationState =
    animateFloatAsState(
      targetValue = if (expanded) 180f else 0f,
      animationSpec = ExpressiveMotion.fastSpring(),
      label = "dropdown_chevron_rot",
    )

  val currentEnabled by rememberUpdatedState(enabled)
  val currentHasOptions by rememberUpdatedState(options.isNotEmpty())
  val handleExpandedChange = remember {
    { nextExpanded: Boolean ->
      expanded = nextExpanded && currentEnabled && currentHasOptions
    }
  }
  val handleDismissRequest = remember { { expanded = false } }

  Box(modifier = modifier.fillMaxWidth()) {
    val selectedSwatch = selectedOption?.let { swatchColorOf?.invoke(it) }
    val selectedText = selectedOption?.let(labelOf) ?: placeholder

    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      singleLine = true,
      label = { Text(label) },
      leadingIcon =
        when {
          selectedSwatch != null -> {
            {
              Box(
                modifier =
                  Modifier.size(14.dp)
                    .clip(CircleShape)
                    .background(selectedSwatch)
              )
            }
          }
          leadingIcon != null -> {
            {
              Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
          else -> null
        },
      trailingIcon = {
        Icon(
          imageVector = Icons.Default.KeyboardArrowDown,
          contentDescription = if (expanded) "收合選單" else "展開選單",
          modifier = Modifier.graphicsLayer { rotationZ = chevronRotationState.value },
        )
      },
      shape = RoundedCornerShape(18.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
          focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f),
        ),
      modifier =
        Modifier
          .fillMaxWidth()
          .clickable(enabled = enabled) {
            if (enabled && options.isNotEmpty()) {
              expanded = !expanded
            }
          }
          .let { base -> if (fieldTestTag != null) base.testTag(fieldTestTag) else base },
    )

    Box(
      modifier =
        Modifier
          .matchParentSize()
          .clickable(enabled = enabled) {
            if (enabled && options.isNotEmpty()) {
              expanded = !expanded
            }
          }
    )

    DropdownMenu(
      expanded = expanded && enabled && options.isNotEmpty(),
      onDismissRequest = { expanded = false },
      shape = RoundedCornerShape(20.dp),
      containerColor = MaterialTheme.colorScheme.surface,
    ) {
      options.forEachIndexed { index, option ->
        val isSelected = option == selectedOption
        val desc = descriptionOf?.invoke(option)
        val dotColor = swatchColorOf?.invoke(option)

        DropdownMenuItem(
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = labelOf(option),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color =
                  if (isSelected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurface,
              )
              if (!desc.isNullOrBlank()) {
                Text(
                  text = desc,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          },
          leadingIcon =
            if (dotColor != null) {
              {
                Box(
                  modifier =
                    Modifier.size(14.dp)
                      .clip(CircleShape)
                      .background(dotColor)
                )
              }
            } else null,
          trailingIcon =
            if (isSelected) {
              {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "已選取",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            } else null,
          onClick = {
            onSelect(option)
            expanded = false
          },
          modifier =
            Modifier.defaultMinSize(minHeight = 48.dp)
              .let { base ->
                val tag = itemTagOf?.invoke(index, option)
                if (tag != null) base.testTag(tag) else base
              },
        )
      }
    }
  }
}

/**
 * Material 3 Expressive grouped section card with animated height/content transitions.
 */
@Composable
fun ExpressiveSectionCard(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  icon: ImageVector? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  Card(
    modifier =
      modifier.fillMaxWidth()
        .animateContentSize(animationSpec = ExpressiveMotion.spatialSpring()),
    shape = RoundedCornerShape(28.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (icon != null) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      content()
    }
  }
}

/**
 * Material 3 Expressive morphing pill button with spring press feedback.
 */
@Composable
fun ExpressivePillButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isLoading: Boolean = false,
  loadingText: String = "處理中…",
  icon: ImageVector? = null,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val pressed by interactionSource.collectIsPressedAsState()
  val scaleState =
    animateFloatAsState(
      targetValue = if (pressed && enabled && !isLoading) 0.97f else 1f,
      animationSpec = ExpressiveMotion.fastSpring(),
      label = "pill_btn_scale",
    )
  val corner by
    animateDpAsState(
      targetValue = if (isLoading) 16.dp else 28.dp,
      animationSpec = ExpressiveMotion.spatialSpring(),
      label = "pill_btn_corner",
    )

  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    interactionSource = interactionSource,
    shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    modifier =
      modifier.fillMaxWidth()
        .defaultMinSize(minHeight = 52.dp)
        .graphicsLayer {
          val s = scaleState.value
          scaleX = s
          scaleY = s
        },
  ) {
    if (isLoading) {
      ExpressiveMorphingLoader(
        size = 22.dp,
        color = MaterialTheme.colorScheme.onPrimary,
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(loadingText, fontWeight = FontWeight.SemiBold)
    } else {
      if (icon != null) {
        Icon(imageVector = icon, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
      }
      Text(text, fontWeight = FontWeight.SemiBold)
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
  val animatedProgressState: State<Float> =
    animateFloatAsState(
      targetValue = clamped,
      animationSpec = ExpressiveMotion.chartSpring(),
      label = "wavy_progress",
    )
  val transition = rememberInfiniteTransition(label = "wavy_phase")
  val phaseState: State<Float> =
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
    val safeProgress = animatedProgressState.value.coerceIn(0f, 1f)
    val phase = phaseState.value
    val strokePx = strokeWidth.toPx()
    val ampPx = amplitude.toPx()
    val centerY = size.height / 2f
    val usableWidth = (size.width - strokePx).coerceAtLeast(1f)
    val startX = strokePx / 2f
    val activeEndX = startX + usableWidth * safeProgress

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
  val rotationState: State<Float> =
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
  val morphState: State<Float> =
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
    val depth = 0.14f + 0.16f * morphState.value
    val rotRad = (rotationState.value * PI / 180.0).toFloat()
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
