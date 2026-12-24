package com.example.ui.pomodoro

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PomodoroMode
import com.example.ui.theme.studySharedBounds
import com.example.util.StudyFormatters

internal val FOCUS_DURATION_OPTIONS = listOf(15, 25, 45, 50)
internal val SHORT_BREAK_DURATION_OPTIONS = listOf(3, 5, 10, 15)
internal val LONG_BREAK_DURATION_OPTIONS = listOf(10, 15, 20, 30)

@Composable
internal fun pomodoroModeAccentColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.primary
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFF4DB6AC) else Color(0xFF00796B)
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFFB39DDB) else Color(0xFF6A1B9A)
  }

@Composable
internal fun pomodoroModeOnAccentColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.onPrimary
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFF003731) else Color.White
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFF28104B) else Color.White
  }

@Composable
internal fun pomodoroModeContainerColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.primaryContainer
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFF004F47) else Color(0xFFB2DFDB)
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFF3E2763) else Color(0xFFE1BEE7)
  }

@Composable
internal fun pomodoroModeOnContainerColor(mode: PomodoroMode, isDark: Boolean): Color =
  when (mode) {
    PomodoroMode.FOCUS -> MaterialTheme.colorScheme.onPrimaryContainer
    PomodoroMode.SHORT_BREAK -> if (isDark) Color(0xFFB2F1E8) else Color(0xFF00201C)
    PomodoroMode.LONG_BREAK -> if (isDark) Color(0xFFEDE0FF) else Color(0xFF2A0047)
  }

@Composable
internal fun PomodoroDurationRow(
  mode: PomodoroMode,
  focusMinutes: Int,
  shortBreakMinutes: Int,
  longBreakMinutes: Int,
  isLocked: Boolean,
  onSelectDuration: (Int) -> Unit,
  accentContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  accentContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  accentBorderColor: Color = MaterialTheme.colorScheme.primary,
) {
  val selectedMinutes =
    when (mode) {
      PomodoroMode.FOCUS -> focusMinutes
      PomodoroMode.SHORT_BREAK -> shortBreakMinutes
      PomodoroMode.LONG_BREAK -> longBreakMinutes
    }
  val baseOptions =
    when (mode) {
      PomodoroMode.FOCUS -> FOCUS_DURATION_OPTIONS
      PomodoroMode.SHORT_BREAK -> SHORT_BREAK_DURATION_OPTIONS
      PomodoroMode.LONG_BREAK -> LONG_BREAK_DURATION_OPTIONS
    }
  val options =
    remember(baseOptions, selectedMinutes) {
      if (selectedMinutes in baseOptions) baseOptions
      else (baseOptions + selectedMinutes).sorted()
    }
  val tagPrefix =
    when (mode) {
      PomodoroMode.FOCUS -> "focus_duration_"
      PomodoroMode.SHORT_BREAK -> "short_break_duration_"
      PomodoroMode.LONG_BREAK -> "long_break_duration_"
    }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
  ) {
    options.forEach { mins ->
      val isSelected = selectedMinutes == mins
      FilterChip(
        selected = isSelected,
        onClick = { onSelectDuration(mins) },
        label = {
          Text(
            text = "${mins} 分",
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
          )
        },
        enabled = !isLocked,
        shape = RoundedCornerShape(14.dp),
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = accentContainerColor,
            selectedLabelColor = accentContentColor,
            selectedLeadingIconColor = accentContentColor,
          ),
        border =
          FilterChipDefaults.filterChipBorder(
            enabled = !isLocked,
            selected = isSelected,
            selectedBorderColor = accentBorderColor.copy(alpha = 0.5f),
            selectedBorderWidth = 1.dp,
          ),
        modifier = Modifier.testTag("$tagPrefix$mins"),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PomodoroTimerRing(
  uiState: PomodoroUiState,
  animatedProgressState: State<Float>,
  ringColor: Color,
  ringSize: Dp,
  useFullscreenTimerTestTag: Boolean = false,
  sharedBoundsKey: String? = null,
) {
  val animatedRingColor by animateColorAsState(
    targetValue = ringColor,
    animationSpec = tween(durationMillis = 550),
    label = "pomodoro_ring_color",
  )
  val breathTransition = rememberInfiniteTransition(label = "pomodoro_ambient_breath")
  val breathFraction by breathTransition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec =
      infiniteRepeatable(
        animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
    label = "pomodoro_breath_fraction",
  )
  val trackColor =
    if (uiState.isOvertime) {
      MaterialTheme.colorScheme.errorContainer
    } else {
      MaterialTheme.colorScheme.surfaceContainerHighest
    }

  Box(
    modifier =
      Modifier.size(ringSize)
        .padding(4.dp)
        .let { base -> if (sharedBoundsKey != null) base.studySharedBounds(sharedBoundsKey) else base }
        .testTag("pomodoro_morph_timer_frame"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val haloAlpha =
        when {
          uiState.isOvertime -> 0.14f + 0.10f * breathFraction
          uiState.isRunning -> 0.10f + 0.10f * breathFraction
          else -> 0.06f + 0.03f * breathFraction
        }
      val radius = (size.minDimension / 2f) * (0.86f + 0.12f * breathFraction)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(animatedRingColor.copy(alpha = haloAlpha), Color.Transparent),
            center = center,
            radius = radius.coerceAtLeast(1f),
          ),
        radius = radius,
        center = center,
      )
    }
    val strokePx = with(LocalDensity.current) { 10.dp.toPx() }
    val clampedProgress = animatedProgressState.value.coerceIn(0f, 1f)
    CircularWavyProgressIndicator(
      progress = { clampedProgress },
      modifier = Modifier.size(ringSize * 0.88f),
      color = animatedRingColor,
      trackColor = trackColor,
      stroke = Stroke(width = strokePx, cap = StrokeCap.Round),
      trackStroke = Stroke(width = strokePx, cap = StrokeCap.Round),
      amplitude = { if (uiState.isRunning) 0.8f else 0f },
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = ringColor.copy(alpha = 0.14f),
      ) {
        Text(
          text =
            when (uiState.liveState) {
              PomodoroLiveState.OVERTIME -> "${uiState.mode.label} · 超時警示"
              PomodoroLiveState.ENDING_SOON -> "${uiState.mode.label} · 即將結束"
              else -> uiState.mode.label
            },
          style = MaterialTheme.typography.labelMedium,
          color = ringColor,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
      }
      Text(
        text = StudyFormatters.formatTimerRemaining(uiState.remainingSeconds),
        style =
          MaterialTheme.typography.displayLarge.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (useFullscreenTimerTestTag) 62.sp else 56.sp,
            lineHeight = if (useFullscreenTimerTestTag) 68.sp else 62.sp,
            letterSpacing = (-1.5).sp,
            fontFeatureSettings = "tnum",
          ),
        color =
          if (uiState.isOvertime) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onBackground,
        modifier =
          Modifier.testTag(
            if (useFullscreenTimerTestTag) "fullscreen_pomodoro_timer_text"
            else "pomodoro_timer_text"
          ),
      )
      Text(
        text =
          when {
            uiState.isOvertime ->
              "超時 · ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            uiState.isRunning ->
              "已計時 ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            uiState.elapsedSeconds > 0 ->
              "已暫停 · ${StudyFormatters.formatDurationSeconds(uiState.elapsedSeconds)}"
            else -> "準備開始"
          },
        style = MaterialTheme.typography.bodySmall,
        color =
          if (uiState.isOvertime) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PomodoroControlButtons(
  uiState: PomodoroUiState,
  ringColor: Color,
  onReset: () -> Unit,
  onStartOrPause: () -> Unit,
  onFinishNow: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedIconButton(
      onClick = onReset,
      shape = CircleShape,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      colors =
        IconButtonDefaults.outlinedIconButtonColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
      modifier = Modifier.size(60.dp).testTag("pomodoro_reset_button"),
    ) {
      Icon(
        imageVector = Icons.Default.Refresh,
        contentDescription = "重設計時器",
        modifier = Modifier.size(26.dp),
      )
    }

    Button(
      onClick = onStartOrPause,
      shape = RoundedCornerShape(28.dp),
      colors = ButtonDefaults.buttonColors(containerColor = ringColor),
      contentPadding = PaddingValues(horizontal = 36.dp, vertical = 16.dp),
      modifier =
        Modifier.defaultMinSize(minWidth = 176.dp, minHeight = 68.dp)
          .testTag("pomodoro_start_pause_button"),
    ) {
      Icon(
        imageVector = if (uiState.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
        contentDescription = null,
        modifier = Modifier.size(28.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (uiState.isRunning) "暫停" else if (uiState.elapsedSeconds > 0) "繼續" else "開始",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
      )
    }

    FilledTonalIconButton(
      onClick = onFinishNow,
      shape = CircleShape,
      colors =
        if (uiState.isOvertime) {
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          )
        } else {
          IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
          )
        },
      modifier = Modifier.size(60.dp).testTag("pomodoro_complete_now_button"),
    ) {
      Icon(
        imageVector = if (uiState.hasRecordedProgress) Icons.Default.Stop else Icons.Default.SkipNext,
        contentDescription = if (uiState.hasRecordedProgress) "停止並紀錄" else "完成本段",
        modifier = Modifier.size(26.dp),
      )
    }
  }
}
