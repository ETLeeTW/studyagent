package com.example.ui.pomodoro

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.PomodoroMode
import com.example.data.model.TaskPriority
import com.example.domain.NotesChecklistCodec
import com.example.platform.LocalPlatformCapabilities
import com.example.platform.PlatformKeepScreenOnEffect
import com.example.platform.PlatformPredictiveBackHandler
import com.example.platform.platformFullscreenDialogProperties
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.util.StudyFormatters
import kotlin.coroutines.cancellation.CancellationException

@Composable
internal fun PomodoroFullScreenOverlay(
  uiState: PomodoroUiState,
  animatedProgressState: State<Float>,
  ringColor: Color,
  keepScreenOn: Boolean = uiState.keepScreenOn,
  onToggleKeepScreenOn: (Boolean) -> Unit = {},
  onReset: () -> Unit,
  onStartOrPause: () -> Unit,
  onFinishNow: () -> Unit,
  onToggleChecklistItem: (Int) -> Unit = {},
  onLogDistraction: () -> Unit = {},
  onExitFullscreen: () -> Unit,
) {
  val capabilities = LocalPlatformCapabilities.current
  PlatformKeepScreenOnEffect(enabled = keepScreenOn && capabilities.supportsKeepScreenOn)

  val animatedAccent by animateColorAsState(
    targetValue = ringColor,
    animationSpec = tween(durationMillis = 650),
    label = "fullscreen_accent_color",
  )
  val breathTransition = rememberInfiniteTransition(label = "fullscreen_ambient_breath")
  val breathAlpha by breathTransition.animateFloat(
    initialValue = 0.05f,
    targetValue = if (uiState.isRunning) 0.16f else 0.08f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 4200, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "fullscreen_breath_alpha",
  )

  val overlayBackgroundColor =
    if (uiState.isOvertime) {
      MaterialTheme.colorScheme.errorContainer
        .copy(alpha = 0.24f)
        .compositeOver(MaterialTheme.colorScheme.background)
    } else {
      animatedAccent.copy(alpha = breathAlpha).compositeOver(MaterialTheme.colorScheme.background)
    }

  Dialog(
    onDismissRequest = onExitFullscreen,
    properties = platformFullscreenDialogProperties(),
  ) {
    var backProgress by remember { mutableFloatStateOf(0f) }
    PlatformPredictiveBackHandler { progressFlow ->
      try {
        progressFlow.collect { progress ->
          backProgress = progress.coerceIn(0f, 1f)
        }
        backProgress = 0f
        onExitFullscreen()
      } catch (_: CancellationException) {
        backProgress = 0f
      }
    }
    Surface(
      modifier =
        Modifier.fillMaxSize()
          .graphicsLayer {
            val scale = 1f - 0.08f * backProgress
            scaleX = scale
            scaleY = scale
            alpha = 1f - 0.25f * backProgress
          }
          .testTag("pomodoro_fullscreen_container"),
      color = overlayBackgroundColor,
    ) {
      val parsedChecklist =
        remember(uiState.boundTask?.notes) {
          uiState.boundTask?.let { NotesChecklistCodec.parse(it.notes).checklist }.orEmpty()
        }
      BoxWithConstraints(
        modifier =
          Modifier.fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
      ) {
        val reservedForChrome =
          (if (uiState.isOvertime) 260.dp else 190.dp) +
            if (parsedChecklist.isNotEmpty()) 150.dp else 0.dp
        val maxRingByHeight = (maxHeight - reservedForChrome).coerceAtLeast(160.dp)
        val maxRingByWidth = (maxWidth - 24.dp).coerceAtLeast(160.dp)
        val ringSize = minOf(maxRingByHeight, maxRingByWidth, 300.dp)

        Column(
          modifier = Modifier.fillMaxSize().padding(bottom = 12.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = MaterialTheme.shapes.large,
              color =
                if (uiState.isOvertime) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.secondaryContainer,
              modifier = Modifier.weight(1f, fill = false),
            ) {
              val estSuffix =
                uiState.boundTask?.takeIf { it.estimatedPomodoros > 0 }?.let {
                  " · 🍅 ${uiState.boundTaskCompletedPomodoros}/${it.estimatedPomodoros}"
                }.orEmpty()
              Text(
                text =
                  (uiState.boundTask?.title?.let { "${uiState.mode.label} · $it" }
                    ?: "${uiState.mode.label} · 自由專注") + estSuffix,
                style = MaterialTheme.typography.labelLarge,
                color =
                  if (uiState.isOvertime) MaterialTheme.colorScheme.onErrorContainer
                  else MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              )
            }

            Spacer(modifier = Modifier.width(12.dp))

            FilledTonalButton(
              onClick = onExitFullscreen,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
              modifier = Modifier.testTag("exit_fullscreen_button"),
            ) {
              Icon(
                imageVector = Icons.Default.FullscreenExit,
                contentDescription = "退出全螢幕",
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("退出全螢幕", maxLines = 1, softWrap = false)
            }
          }

          Box(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              PomodoroOvertimeWarningBanner(uiState = uiState)

              PomodoroTimerRing(
                uiState = uiState,
                animatedProgressState = animatedProgressState,
                ringColor = ringColor,
                ringSize = ringSize,
                useFullscreenTimerTestTag = true,
              )
            }
          }

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            if (parsedChecklist.isNotEmpty()) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().testTag("fullscreen_checklist_card"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  parsedChecklist.take(3).forEachIndexed { idx, item ->
                    Row(
                      modifier =
                        Modifier.fillMaxWidth()
                          .heightIn(min = 48.dp)
                          .clickable { onToggleChecklistItem(idx) }
                          .padding(horizontal = 4.dp)
                          .testTag("fullscreen_checklist_row_$idx"),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector =
                          if (item.isChecked) Icons.Default.CheckBox
                          else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = if (item.isChecked) "已完成子項目" else "未完成子項目",
                        tint =
                          if (item.isChecked) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = item.text,
                        style =
                          MaterialTheme.typography.bodySmall.copy(
                            textDecoration = if (item.isChecked) TextDecoration.LineThrough else null
                          ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                    }
                  }
                  if (parsedChecklist.size > 3) {
                    Text(
                      text = "另有 ${parsedChecklist.size - 3} 項待辦",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                  }
                }
              }
            }

            PomodoroControlButtons(
              uiState = uiState,
              ringColor = ringColor,
              onReset = onReset,
              onStartOrPause = onStartOrPause,
              onFinishNow = onFinishNow,
            )

            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (uiState.mode == PomodoroMode.FOCUS && uiState.hasRecordedProgress) {
                OutlinedButton(
                  onClick = onLogDistraction,
                  shape = RoundedCornerShape(999.dp),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                  modifier =
                    Modifier.defaultMinSize(minHeight = 48.dp)
                      .testTag("fullscreen_distraction_button"),
                ) {
                  Icon(
                    imageVector = Icons.Default.NotificationsPaused,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("被打斷", maxLines = 1, softWrap = false)
                }
              }

              if (capabilities.supportsKeepScreenOn) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLow,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                  modifier =
                    Modifier.defaultMinSize(minHeight = 48.dp)
                      .clip(RoundedCornerShape(999.dp))
                      .clickable { onToggleKeepScreenOn(!keepScreenOn) }
                      .testTag("fullscreen_keep_screen_on_toggle"),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Default.BrightnessHigh,
                      contentDescription = null,
                      tint =
                        if (keepScreenOn) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text =
                        if (keepScreenOn) "螢幕常亮 · ${uiState.totalSeconds / 60} 分鐘"
                        else "螢幕常亮已關閉 · ${uiState.totalSeconds / 60} 分鐘",
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                      modifier = Modifier.testTag("fullscreen_keep_screen_on_hint"),
                    )
                    Switch(
                      checked = keepScreenOn,
                      onCheckedChange = onToggleKeepScreenOn,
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
}

@Composable
internal fun PomodoroOvertimeWarningBanner(uiState: PomodoroUiState) {
  AnimatedVisibility(visible = uiState.isOvertime) {
    Card(
      modifier = Modifier.fillMaxWidth().testTag("pomodoro_overtime_banner"),
      shape = MaterialTheme.shapes.medium,
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Default.Warning,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
        Text(
          text = "${uiState.mode.label}已超時 ${StudyFormatters.formatTimerRemaining(uiState.remainingSeconds)}",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

private fun iconForLiveState(liveState: PomodoroLiveState): ImageVector =
  when (liveState) {
    PomodoroLiveState.NORMAL -> Icons.Default.Timer
    PomodoroLiveState.ENDING_SOON -> Icons.Default.HourglassBottom
    PomodoroLiveState.ENDED -> Icons.Default.CheckCircle
    PomodoroLiveState.OVERTIME -> Icons.Default.Warning
    PomodoroLiveState.PAUSED -> Icons.Default.PauseCircle
  }

@Composable
internal fun PomodoroLiveNotificationPill(
  liveState: PomodoroLiveState,
  chipText: String,
  isDismissed: Boolean,
  canPostPromoted: Boolean,
  isLiveUpdateApiSupported: Boolean,
  onOpenPromotionSettings: () -> Unit,
  onReshow: () -> Unit,
) {
  val isEnded = liveState == PomodoroLiveState.ENDED
  val needsPromotionSetting = !isEnded && isLiveUpdateApiSupported && !canPostPromoted
  val onClickAction: (() -> Unit)? =
    when {
      isDismissed && !isEnded -> onReshow
      needsPromotionSetting -> onOpenPromotionSettings
      else -> null
    }

  val containerColor =
    when {
      isDismissed && !isEnded -> MaterialTheme.colorScheme.surfaceVariant
      needsPromotionSetting -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
      liveState == PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
      liveState == PomodoroLiveState.ENDING_SOON -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f)
      liveState == PomodoroLiveState.ENDED -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
      liveState == PomodoroLiveState.PAUSED -> MaterialTheme.colorScheme.surfaceVariant
      else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
    }
  val contentColor =
    when {
      isDismissed && !isEnded -> MaterialTheme.colorScheme.onSurfaceVariant
      needsPromotionSetting -> MaterialTheme.colorScheme.onTertiaryContainer
      liveState == PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.onErrorContainer
      liveState == PomodoroLiveState.ENDING_SOON -> MaterialTheme.colorScheme.onTertiaryContainer
      liveState == PomodoroLiveState.ENDED -> MaterialTheme.colorScheme.onPrimaryContainer
      liveState == PomodoroLiveState.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
      else -> MaterialTheme.colorScheme.onSecondaryContainer
    }
  val chipContainerColor =
    when (liveState) {
      PomodoroLiveState.NORMAL -> MaterialTheme.colorScheme.primary
      PomodoroLiveState.ENDING_SOON -> StudySemanticColors.priorityColor(TaskPriority.MEDIUM, LocalIsDarkTheme.current)
      PomodoroLiveState.ENDED -> StudySemanticColors.priorityColor(TaskPriority.LOW, LocalIsDarkTheme.current)
      PomodoroLiveState.OVERTIME -> MaterialTheme.colorScheme.error
      PomodoroLiveState.PAUSED -> MaterialTheme.colorScheme.outline
    }
  val chipContentColor = MaterialTheme.colorScheme.onPrimary
  val statusLabel =
    when {
      isDismissed && !isEnded -> "已略過 · 重開"
      needsPromotionSetting -> "開啟即時動態"
      else -> liveState.label
    }
  val statusIcon = iconForLiveState(liveState)

  Surface(
    shape = MaterialTheme.shapes.large,
    color = containerColor,
    modifier =
      Modifier.let { base ->
          if (onClickAction != null) {
            base
              .heightIn(min = 48.dp)
              .clip(MaterialTheme.shapes.large)
              .clickable(onClick = onClickAction)
          } else {
            base.clip(MaterialTheme.shapes.large)
          }
        }
        .testTag("pomodoro_live_notification_pill"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = chipContainerColor,
        modifier = Modifier.testTag("pomodoro_live_status_chip"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = statusIcon,
            contentDescription = liveState.label,
            tint = chipContentColor,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = chipText,
            style = MonoBadgeTextStyle,
            color = chipContentColor,
            maxLines = 1,
          )
        }
      }
      val displayStatusLabel =
        if (statusLabel == chipText && liveState == PomodoroLiveState.PAUSED) {
          "點擊繼續"
        } else if (statusLabel == chipText) {
          ""
        } else {
          statusLabel
        }
      if (displayStatusLabel.isNotBlank()) {
        Text(
          text = displayStatusLabel,
          style = MaterialTheme.typography.labelMedium,
          color = contentColor,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
internal fun PomodoroCompletedBanner(message: String?, onDismiss: () -> Unit) {
  AnimatedVisibility(visible = message != null) {
    Card(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Default.Check,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onTertiaryContainer,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
          text = message.orEmpty(),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onTertiaryContainer,
          modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "關閉完成提示",
            tint = MaterialTheme.colorScheme.onTertiaryContainer,
          )
        }
      }
    }
  }
}
