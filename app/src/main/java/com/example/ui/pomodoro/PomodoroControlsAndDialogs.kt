package com.example.ui.pomodoro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.DistractionReason
import com.example.domain.NotesChecklistCodec
import com.example.ui.components.ExpressiveConnectedSegmentedRow
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters
import kotlin.math.roundToInt

@Composable
internal fun PomodoroBoundTaskCard(
  uiState: PomodoroUiState,
  onOpenPicker: () -> Unit,
  onCompleteBoundTask: () -> Unit,
) {
  Card(
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onOpenPicker)
        .testTag("bind_task_card"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Link,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "關聯任務",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = uiState.boundTask?.title ?: "自由專注",
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        uiState.boundTask?.let { task ->
          val categoryName =
            TaskCategoryEntity.resolveName(task.categoryKey, uiState.categoriesByKey)
          Text(
            text = "$categoryName · 截止 ${StudyFormatters.formatDateTime(task.dueTimeMillis)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      if (uiState.boundTask != null) {
        FilledTonalButton(
          onClick = onCompleteBoundTask,
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("complete_bound_task_button"),
        ) {
          Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("結案", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
        }
      }
    }
  }
}

@Composable
internal fun PomodoroSummaryCard(
  uiState: PomodoroUiState,
  modeAccentColor: Color = MaterialTheme.colorScheme.primary,
  modeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  modeOnContainerColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.extraLarge,
    colors =
      CardDefaults.cardColors(
        containerColor = modeContainerColor.copy(alpha = 0.72f)
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${uiState.todayFocusCount} 次",
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            color = modeOnContainerColor,
            modifier = Modifier.testTag("today_focus_count_text"),
          )
          Text(
            text = "今日次數",
            style = MaterialTheme.typography.labelMedium,
            color = modeOnContainerColor.copy(alpha = 0.85f),
          )
        }
        VerticalDivider(
          modifier = Modifier.height(36.dp),
          color = modeOnContainerColor.copy(alpha = 0.2f),
        )
        Column(
          modifier = Modifier.weight(1.4f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = StudyFormatters.formatDurationSeconds(uiState.todayActualFocusSeconds),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            color = modeOnContainerColor,
            modifier = Modifier.testTag("today_focus_minutes_text"),
          )
          Text(
            text = "今日專注",
            style = MaterialTheme.typography.labelMedium,
            color = modeOnContainerColor.copy(alpha = 0.85f),
          )
        }
      }
      val focusDev = uiState.todayFocusDeviation
      if (focusDev.sessionCount > 0) {
        Row(
          modifier = Modifier.fillMaxWidth().testTag("today_focus_deviation_summary"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
          ) {
            Text(
              text =
                "超時 ${focusDev.overtimeCount} (+${StudyFormatters.formatDurationSeconds(focusDev.totalOvertimeSeconds)})",
              style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
              color = MaterialTheme.colorScheme.error,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
          Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
          ) {
            Text(
              text =
                "提前 ${focusDev.earlyCount} (-${StudyFormatters.formatDurationSeconds(focusDev.totalEarlySeconds)})",
              style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
        }
      }
      val goal = uiState.focusGoalSummary
      Surface(
        modifier = Modifier.fillMaxWidth().testTag("pomodoro_goal_summary"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Default.LocalFireDepartment,
                contentDescription = null,
                tint = modeAccentColor,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "連續 ${goal.currentStreakDays} 天達標",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            Text(
              text = "今日 ${goal.todayFocusMinutes} / ${goal.dailyGoalMinutes} 分",
              style = MonoBadgeTextStyle,
              color = modeAccentColor,
            )
          }
          ExpressiveWavyProgressBar(
            progress = goal.dailyProgress,
            activeColor = modeAccentColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          )
          if (goal.dailyProgress >= 1f) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = modeContainerColor,
              modifier = Modifier.testTag("pomodoro_goal_achieved_badge"),
            ) {
              Text(
                text =
                  if (goal.currentStreakDays >= 2) {
                    "今日專注目標已達成 · 連續 ${goal.currentStreakDays} 天達標"
                  } else {
                    "今日專注目標已達成！"
                  },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = modeOnContainerColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
      }
      val breakDev = uiState.todayBreakDeviation
      if (breakDev.sessionCount > 0) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("today_break_deviation_summary"),
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text =
                "休息 ${breakDev.sessionCount} 次 · ${StudyFormatters.formatDurationSeconds(breakDev.totalActualSeconds)}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text =
                  "超時 ${breakDev.overtimeCount} (+${StudyFormatters.formatDurationSeconds(breakDev.totalOvertimeSeconds)})",
                style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Text(
                text =
                  "提前 ${breakDev.earlyCount} (-${StudyFormatters.formatDurationSeconds(breakDev.totalEarlySeconds)})",
                style = MonoBadgeTextStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun PomodoroDurationsDialog(
  currentFocusMinutes: Int,
  currentShortBreakMinutes: Int,
  currentLongBreakMinutes: Int,
  onConfirm: (focus: Int, shortBreak: Int, longBreak: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var focusText by remember(currentFocusMinutes) { mutableStateOf(currentFocusMinutes.toString()) }
  var shortText by
    remember(currentShortBreakMinutes) { mutableStateOf(currentShortBreakMinutes.toString()) }
  var longText by
    remember(currentLongBreakMinutes) { mutableStateOf(currentLongBreakMinutes.toString()) }

  val parsedFocus = focusText.trim().toIntOrNull()
  val parsedShort = shortText.trim().toIntOrNull()
  val parsedLong = longText.trim().toIntOrNull()
  val valid =
    parsedFocus != null &&
      parsedFocus in 1..180 &&
      parsedShort != null &&
      parsedShort in 1..60 &&
      parsedLong != null &&
      parsedLong in 1..90

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("自訂番茄鐘時長") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = focusText,
          onValueChange = { focusText = it.filter(Char::isDigit).take(3) },
          label = { Text("專注時長（分鐘，1–180）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_focus_minutes_input"),
        )
        OutlinedTextField(
          value = shortText,
          onValueChange = { shortText = it.filter(Char::isDigit).take(2) },
          label = { Text("短休息時長（分鐘，1–60）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_short_break_minutes_input"),
        )
        OutlinedTextField(
          value = longText,
          onValueChange = { longText = it.filter(Char::isDigit).take(2) },
          label = { Text("長休息時長（分鐘，1–90）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("pomodoro_long_break_minutes_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsedFocus != null && parsedShort != null && parsedLong != null) {
            onConfirm(parsedFocus, parsedShort, parsedLong)
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_pomodoro_durations_button"),
      ) {
        Text("套用")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
  )
}

@Composable
internal fun PomodoroQuickControlsSection(
  uiState: PomodoroUiState,
  onBindTask: (StudyTaskEntity?) -> Unit,
  onOpenTaskPicker: () -> Unit = {},
  onSelectCycleCount: (Int) -> Unit,
  onSelectWhiteNoise: (WhiteNoiseMode) -> Unit,
  onSelectWhiteNoiseVolume: (Float) -> Unit = {},
  onToggleChecklistItem: (Int) -> Unit = {},
  onCompleteBoundTask: () -> Unit = {},
) {
  val cycleOptions = remember { listOf(2, 3, 4, 6) }
  val selectedCycle =
    uiState.sessionsBeforeLongBreak.let { if (it in cycleOptions) it else 4 }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val pickerTitle =
      uiState.boundTask?.title
        ?: uiState.selectedFocusCourseName?.takeIf { it.isNotBlank() }?.let { "課程專注 · $it" }
        ?: "自由專注"

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
      val useSideBySide = maxWidth >= 300.dp
      if (useSideBySide) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          PomodoroTaskPickerTriggerField(
            selectedTitle = pickerTitle,
            onClick = onOpenTaskPicker,
            modifier =
              Modifier.weight(1.25f)
                .testTag("bind_task_card"),
          )
          CompactPomodoroDropdownField(
            label = "循環次數",
            options = cycleOptions,
            selectedOption = selectedCycle,
            onSelect = onSelectCycleCount,
            displayLabelOf = { "每 $it 次長休" },
            menuLabelOf = { "每 $it 次長休" },
            leadingIcon = Icons.Default.Loop,
            fieldTestTag = "pomodoro_cycle_dropdown",
            itemTagOf = { _, count -> "pomodoro_cycle_option_$count" },
            modifier = Modifier.weight(1f),
          )
        }
      } else {
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PomodoroTaskPickerTriggerField(
            selectedTitle = pickerTitle,
            onClick = onOpenTaskPicker,
            modifier =
              Modifier.fillMaxWidth()
                .testTag("bind_task_card"),
          )
          CompactPomodoroDropdownField(
            label = "循環次數",
            options = cycleOptions,
            selectedOption = selectedCycle,
            onSelect = onSelectCycleCount,
            displayLabelOf = { "每 $it 次長休" },
            menuLabelOf = { "每 $it 次長休" },
            leadingIcon = Icons.Default.Loop,
            fieldTestTag = "pomodoro_cycle_dropdown",
            itemTagOf = { _, count -> "pomodoro_cycle_option_$count" },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    uiState.boundTask?.let { task ->
      PomodoroBoundChecklistCard(
        task = task,
        completedPomodoros = uiState.boundTaskCompletedPomodoros,
        onToggleChecklistItem = onToggleChecklistItem,
        onCompleteBoundTask = onCompleteBoundTask,
      )
    }

    // White noise selector
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Default.GraphicEq,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(15.dp),
        )
        Text(
          text = "背景音場",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      ExpressiveConnectedSegmentedRow(
        items = WhiteNoiseMode.entries,
        selectedItem = uiState.whiteNoiseMode,
        onSelect = onSelectWhiteNoise,
        labelOf = { it.label },
        tagPrefix = "pomodoro_noise",
        minHeight = 44.dp,
      )
      if (uiState.whiteNoiseMode != WhiteNoiseMode.OFF) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Slider(
                value = uiState.whiteNoiseVolume.coerceIn(0.05f, 1f),
                onValueChange = onSelectWhiteNoiseVolume,
                valueRange = 0.05f..1.0f,
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                  ),
                modifier = Modifier.weight(1f).testTag("pomodoro_noise_volume_slider"),
              )
              Text(
                text = "${(uiState.whiteNoiseVolume * 100).roundToInt()}%",
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text = "休息時自動暫停 · 專注最後 5 秒自動淡出",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PomodoroBoundChecklistCard(
  task: StudyTaskEntity,
  completedPomodoros: Int,
  onToggleChecklistItem: (Int) -> Unit,
  onCompleteBoundTask: () -> Unit,
) {
  val parsedNotes = remember(task.notes) { NotesChecklistCodec.parse(task.notes) }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    modifier = Modifier.fillMaxWidth().testTag("pomodoro_bound_checklist_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = Icons.Default.Checklist,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (parsedNotes.checklist.isNotEmpty()) {
                  "子項目 (${parsedNotes.completedCount}/${parsedNotes.totalCount})"
                } else {
                  task.title
                },
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (parsedNotes.checklist.isEmpty()) {
              Text(
                text = "截止 ${StudyFormatters.formatDateTime(task.dueTimeMillis)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          if (task.estimatedPomodoros > 0) {
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              modifier = Modifier.testTag("pomodoro_bound_est_badge"),
            ) {
              Text(
                text = "🍅 $completedPomodoros/${task.estimatedPomodoros} 顆",
                style = MonoBadgeTextStyle,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
        Spacer(modifier = Modifier.width(8.dp))
        FilledTonalButton(
          onClick = onCompleteBoundTask,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("complete_bound_task_button"),
        ) {
          Icon(
            imageVector = Icons.Default.DoneAll,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text("結案", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
      }

      parsedNotes.checklist.forEachIndexed { idx, item ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { onToggleChecklistItem(idx) }
              .padding(horizontal = 4.dp, vertical = 4.dp)
              .testTag("pomodoro_checklist_row_$idx"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector =
              if (item.isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
            contentDescription = if (item.isChecked) "已完成子項目" else "未完成子項目",
            tint =
              if (item.isChecked) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = item.text,
            style =
              MaterialTheme.typography.bodyMedium.copy(
                textDecoration = if (item.isChecked) TextDecoration.LineThrough else null
              ),
            color =
              if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant
              else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun PomodoroTaskPickerTriggerField(
  selectedTitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick),
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Default.Link,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(16.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "關聯任務",
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = selectedTitle,
          style = MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp),
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.Default.KeyboardArrowDown,
        contentDescription = "選擇關聯任務",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> CompactPomodoroDropdownField(
  label: String,
  options: List<T>,
  selectedOption: T,
  onSelect: (T) -> Unit,
  displayLabelOf: (T) -> String,
  menuLabelOf: (T) -> String,
  leadingIcon: ImageVector,
  modifier: Modifier = Modifier,
  fieldTestTag: String? = null,
  itemTagOf: ((Int, T) -> String)? = null,
) {
  var expanded by remember { mutableStateOf(false) }
  val chevronRotationState =
    animateFloatAsState(
      targetValue = if (expanded) 180f else 0f,
      animationSpec = ExpressiveMotion.fastSpring(),
      label = "compact_dropdown_chevron",
    )

  ExposedDropdownMenuBox(
    expanded = expanded && options.isNotEmpty(),
    onExpandedChange = { next ->
      if (options.isNotEmpty()) {
        expanded = next
      }
    },
    modifier = modifier,
  ) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color =
        if (expanded) MaterialTheme.colorScheme.surfaceContainerHigh
        else MaterialTheme.colorScheme.surfaceContainerLow,
      border =
        BorderStroke(
          width = 1.dp,
          color =
            if (expanded) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
      modifier =
        Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .let { base -> if (fieldTestTag != null) base.testTag(fieldTestTag) else base },
    ) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = displayLabelOf(selectedOption),
            style = MaterialTheme.typography.labelLarge.copy(lineHeight = 16.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Icon(
          imageVector = Icons.Default.KeyboardArrowDown,
          contentDescription = if (expanded) "收合選單" else "展開選單",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier =
            Modifier.size(18.dp)
              .graphicsLayer { rotationZ = chevronRotationState.value },
        )
      }
    }

    ExposedDropdownMenu(
      expanded = expanded && options.isNotEmpty(),
      onDismissRequest = { expanded = false },
      matchAnchorWidth = false,
      shape = RoundedCornerShape(18.dp),
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      modifier = Modifier.widthIn(min = 190.dp, max = 300.dp),
    ) {
      options.forEachIndexed { index, option ->
        val isSelected = option == selectedOption
        DropdownMenuItem(
          text = {
            Text(
              text = menuLabelOf(option),
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              color =
                if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
          },
          trailingIcon =
            if (isSelected) {
              {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = "已選取",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PomodoroDistractionReasonDialog(
  todayCount: Int,
  onConfirm: (DistractionReason, String) -> Unit,
  onDismiss: () -> Unit,
) {
  var selectedReason by remember { mutableStateOf(DistractionReason.PHONE) }
  var noteText by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("distraction_reason_dialog"),
    title = { Text("紀錄專注干擾") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "快速標記剛剛被打斷的原因（今日已紀錄 $todayCount 次），計時器會持續運作。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DistractionReason.entries.forEach { reason ->
            val isSelected = selectedReason == reason
            Surface(
              shape = RoundedCornerShape(14.dp),
              color =
                if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surfaceContainerLow,
              border =
                BorderStroke(
                  width = if (isSelected) 1.5.dp else 1.dp,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
              modifier =
                Modifier.defaultMinSize(minHeight = 48.dp)
                  .clickable { selectedReason = reason }
                  .testTag("distraction_reason_${reason.name.lowercase()}"),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                if (isSelected) {
                  Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Text(
                  text = reason.label,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
        OutlinedTextField(
          value = noteText,
          onValueChange = { noteText = it.take(60) },
          label = { Text("備註（選填）") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("distraction_note_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedReason, noteText) },
        modifier = Modifier.testTag("confirm_distraction_button"),
      ) {
        Text("紀錄")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("取消")
      }
    },
  )
}
