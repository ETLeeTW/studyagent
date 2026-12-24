package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ExpressiveMotion
import androidx.compose.material3.ExposedDropdownMenu

/**
 * Official Material 3 Expressive connected toggle button group powered by [ToggleButton] and
 * [ButtonGroupDefaults] connected shapes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
  checkedContainerColor: Color = MaterialTheme.colorScheme.primary,
  checkedContentColor: Color = MaterialTheme.colorScheme.onPrimary,
  minHeight: Dp = 48.dp,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items.forEachIndexed { index, item ->
      val selected = item == selectedItem
      val shapes =
        when {
          items.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.MinHeight)
          index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
          index == items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
          else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        }

      ToggleButton(
        checked = selected,
        onCheckedChange = { onSelect(item) },
        enabled = enabled,
        shapes = shapes,
        colors =
          ToggleButtonDefaults.colors(
            checkedContainerColor = checkedContainerColor,
            checkedContentColor = checkedContentColor,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier =
          Modifier.weight(1f)
            .defaultMinSize(minHeight = minHeight)
            .semantics { role = Role.RadioButton }
            .testTag(tagOf?.invoke(index, item) ?: "${tagPrefix}_$index"),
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

  ExposedDropdownMenuBox(
    expanded = expanded && enabled && options.isNotEmpty(),
    onExpandedChange = { next ->
      if (enabled && options.isNotEmpty()) {
        expanded = next
      }
    },
    modifier = modifier.fillMaxWidth(),
  ) {
    val selectedSwatch = selectedOption?.let { swatchColorOf?.invoke(it) }
    val selectedText = selectedOption?.let(labelOf) ?: placeholder

    OutlinedTextField(
      value = selectedText,
      onValueChange = {},
      readOnly = true,
      enabled = enabled,
      singleLine = true,
      textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Start),
      label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
          unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
      modifier =
        Modifier
          .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = enabled)
          .fillMaxWidth()
          .let { base -> if (fieldTestTag != null) base.testTag(fieldTestTag) else base },
    )

    ExposedDropdownMenu(
      expanded = expanded && enabled && options.isNotEmpty(),
      onDismissRequest = { expanded = false },
      shape = RoundedCornerShape(20.dp),
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
 * Material 3 Expressive tonal grouped section card using [ColorScheme.surfaceContainerLow]
 * elevation and expressive spatial content transitions.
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
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
      ),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
 * Official Material 3 Expressive morphing pill button using [ButtonDefaults.shapes] and
 * [LoadingIndicator] when busy.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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

  Button(
    onClick = onClick,
    enabled = enabled && !isLoading,
    interactionSource = interactionSource,
    shapes = ButtonDefaults.shapes(),
    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
  ) {
    if (isLoading) {
      LoadingIndicator(
        modifier = Modifier.size(22.dp),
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
 * Official Material 3 Expressive wavy determinate progress indicator powered by
 * [LinearWavyProgressIndicator].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveWavyProgressBar(
  progress: Float,
  modifier: Modifier = Modifier,
  activeColor: Color = MaterialTheme.colorScheme.primary,
  trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
  val clamped = progress.coerceIn(0f, 1f)
  val animatedProgress by
    animateFloatAsState(
      targetValue = clamped,
      animationSpec = ExpressiveMotion.chartSpring(),
      label = "wavy_progress",
    )

  if (clamped < 0.15f) {
    androidx.compose.material3.LinearProgressIndicator(
      progress = { animatedProgress.coerceIn(0f, 1f) },
      modifier = modifier.fillMaxWidth().height(8.dp),
      color = activeColor,
      trackColor = trackColor,
      drawStopIndicator = {},
    )
  } else {
    LinearWavyProgressIndicator(
      progress = { animatedProgress.coerceIn(0f, 1f) },
      modifier = modifier.fillMaxWidth().height(10.dp),
      color = activeColor,
      trackColor = trackColor,
      amplitude = { p -> if (p >= 0.999f) 0f else 0.55f },
      wavelength = 32.dp,
    )
  }
}

/**
 * Official Material 3 Expressive morphing polygon loading indicator powered by [LoadingIndicator].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveMorphingLoader(
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.primary,
  size: Dp = 28.dp,
) {
  LoadingIndicator(
    modifier = modifier.size(size),
    color = color,
  )
}

/**
 * Official Material 3 Expressive floating toolbar container powered by [HorizontalFloatingToolbar].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveFloatingToolbar(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  content: @Composable RowScope.() -> Unit,
) {
  HorizontalFloatingToolbar(
    expanded = true,
    modifier = modifier,
    colors =
      FloatingToolbarDefaults.vibrantFloatingToolbarColors(
        toolbarContainerColor = containerColor,
        toolbarContentColor = contentColor,
      ),
    content = content,
  )
}
