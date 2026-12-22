package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MonoBadgeTextStyle

/**
 * Computes Material 3 Expressive segmented list corner geometry based on item position in a group.
 * Outer group corners are generously rounded (20.dp) while inner adjacent corners are tight (4.dp).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberExpressiveSegmentedShape(
  index: Int,
  totalCount: Int,
  outerRadius: Dp = 20.dp,
  innerRadius: Dp = 4.dp,
  morphFullRounded: Boolean = false,
): Shape {
  val isFirst = index == 0
  val isLast = index == (totalCount - 1).coerceAtLeast(0)
  val targetTop = if (morphFullRounded || isFirst) outerRadius else innerRadius
  val targetBottom = if (morphFullRounded || isLast) outerRadius else innerRadius
  val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()

  val topRadius by
    animateDpAsState(
      targetValue = targetTop,
      animationSpec = spatialSpec,
      label = "seg_list_top_$index",
    )
  val bottomRadius by
    animateDpAsState(
      targetValue = targetBottom,
      animationSpec = spatialSpec,
      label = "seg_list_bottom_$index",
    )

  return RoundedCornerShape(
    topStart = topRadius.coerceAtLeast(0.dp),
    topEnd = topRadius.coerceAtLeast(0.dp),
    bottomStart = bottomRadius.coerceAtLeast(0.dp),
    bottomEnd = bottomRadius.coerceAtLeast(0.dp),
  )
}

/**
 * Material 3 Expressive segmented list row container with optional EndToStart (left) swipe-to-remove
 * gesture, tonal surfaceContainerLow default, spring-morphed corners, haptic threshold feedback,
 * and TalkBack custom dismiss action.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSegmentedSwipeItem(
  index: Int,
  totalCount: Int,
  onSwipeRemove: () -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
  tonalElevation: Dp = 0.dp,
  removeLabel: String = "移除",
  swipeTestTag: String? = null,
  enableSwipe: Boolean = true,
  border: androidx.compose.foundation.BorderStroke? = null,
  content: @Composable (shape: Shape) -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val currentOnRemove by rememberUpdatedState(onSwipeRemove)
  val dismissState =
    rememberSwipeToDismissBoxState(
      confirmValueChange = { targetValue ->
        if (targetValue == SwipeToDismissBoxValue.EndToStart) {
          currentOnRemove()
          true
        } else {
          false
        }
      },
      positionalThreshold = { totalDistance -> totalDistance * 0.35f },
    )

  val isSwipingLeft = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
  val willDismiss = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart

  LaunchedEffect(willDismiss) {
    if (willDismiss) {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  val shape =
    rememberExpressiveSegmentedShape(
      index = index,
      totalCount = totalCount,
      outerRadius = 20.dp,
      innerRadius = 4.dp,
      morphFullRounded = isSwipingLeft,
    )

  val iconScale by
    animateFloatAsState(
      targetValue = if (willDismiss) 1.15f else 0.92f,
      animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
      label = "swipe_delete_icon_scale",
    )

  val backgroundBaseColor by
    animateColorAsState(
      targetValue =
        if (willDismiss) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.errorContainer,
      animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
      label = "swipe_delete_bg",
    )

  val actionContentColor by
    animateColorAsState(
      targetValue =
        if (willDismiss) MaterialTheme.colorScheme.onError
        else MaterialTheme.colorScheme.onErrorContainer,
      animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
      label = "swipe_delete_fg",
    )

  SwipeToDismissBox(
    state = dismissState,
    enableDismissFromStartToEnd = false,
    enableDismissFromEndToStart = enableSwipe,
    modifier =
      modifier
        .fillMaxWidth()
        .semantics {
          if (enableSwipe) {
            customActions =
              listOf(
                CustomAccessibilityAction(label = removeLabel) {
                  currentOnRemove()
                  true
                }
              )
          }
        }
        .let { base -> if (swipeTestTag != null) base.testTag(swipeTestTag) else base },
    backgroundContent = {
      val bgColor =
        if (isSwipingLeft) {
          lerp(
            MaterialTheme.colorScheme.surfaceContainerHigh,
            backgroundBaseColor,
            dismissState.progress.coerceIn(0.25f, 1f),
          )
        } else {
          Color.Transparent
        }

      Box(
        modifier =
          Modifier.fillMaxSize()
            .clip(shape)
            .background(bgColor)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.CenterEnd,
      ) {
        if (isSwipingLeft) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
              Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
              },
          ) {
            Text(
              text = removeLabel,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = actionContentColor,
            )
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = removeLabel,
              tint = actionContentColor,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    },
  ) {
    Surface(
      shape = shape,
      color = containerColor,
      tonalElevation = tonalElevation,
      border = border,
      modifier = Modifier.fillMaxWidth(),
    ) {
      content(shape)
    }
  }
}

/**
 * Material 3 Expressive segmented list item container (non-swipeable) for cohesive list groups.
 */
@Composable
fun ExpressiveSegmentedSurface(
  index: Int,
  totalCount: Int,
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
  tonalElevation: Dp = 0.dp,
  content: @Composable (shape: Shape) -> Unit,
) {
  val shape =
    rememberExpressiveSegmentedShape(
      index = index,
      totalCount = totalCount,
      outerRadius = 20.dp,
      innerRadius = 4.dp,
    )
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = containerColor,
    tonalElevation = tonalElevation,
  ) {
    content(shape)
  }
}

/**
 * Material 3 Expressive pagination footer displaying remaining count and a morphing load-more
 * (or collapse) control at the bottom of a segmented list.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadMoreFooter(
  shownCount: Int,
  totalCount: Int,
  initialPageSize: Int,
  onLoadMore: () -> Unit,
  onCollapse: () -> Unit,
  modifier: Modifier = Modifier,
  loadMoreTestTag: String = "load_more_tasks_button",
  collapseTestTag: String = "collapse_tasks_button",
  itemUnitLabel: String = "項",
) {
  val remaining = (totalCount - shownCount).coerceAtLeast(0)
  if (remaining <= 0 && totalCount <= initialPageSize) return

  Column(
    modifier = modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text =
        if (remaining > 0) "已顯示 $shownCount / $totalCount $itemUnitLabel"
        else "已顯示全部 $totalCount $itemUnitLabel",
      style = MonoBadgeTextStyle,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (remaining > 0) {
      FilledTonalButton(
        onClick = onLoadMore,
        shapes = ButtonDefaults.shapes(),
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .testTag(loadMoreTestTag),
      ) {
        Icon(
          imageVector = Icons.Default.ExpandMore,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "載入更多（剩餘 $remaining $itemUnitLabel）",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
      }
    } else if (totalCount > initialPageSize) {
      TextButton(
        onClick = onCollapse,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag(collapseTestTag),
      ) {
        Icon(
          imageVector = Icons.Default.ExpandLess,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
          text = "收合清單",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}
