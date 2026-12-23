package com.example.ui.analytics

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val ANALYTICS_PAGE_LABELS = listOf("達成", "專注", "偏差", "類型", "熱力", "課時")

@Composable
internal fun AnalyticsPagerIndicatorRow(
  labels: List<String>,
  currentPage: Int,
  onSelectPage: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    labels.forEachIndexed { index, label ->
      val selected = index == currentPage
      val bgColor by animateColorAsState(
        targetValue =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "pager_tab_bg_$index",
      )
      val fgColor by animateColorAsState(
        targetValue =
          if (selected) MaterialTheme.colorScheme.onPrimary
          else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "pager_tab_fg_$index",
      )
      Surface(
        shape = CircleShape,
        color = bgColor,
        modifier =
          Modifier.weight(1f)
            .clip(CircleShape)
            .clickable { onSelectPage(index) }
            .testTag("analytics_page_tab_$index"),
      ) {
        Box(
          modifier = Modifier.padding(vertical = 7.dp, horizontal = 2.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AnalyticsBottomTimeFilterBar(
  selectedRange: AnalyticsRange,
  hasCustomSpan: Boolean,
  onSelectRange: (AnalyticsRange) -> Unit,
  onOpenCustomRange: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().testTag("analytics_time_filter_bar"),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AnalyticsRange.entries.forEachIndexed { index, rangeItem ->
      val selected = !hasCustomSpan && selectedRange == rangeItem
      val shapes =
        if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes()
        else ButtonGroupDefaults.connectedMiddleButtonShapes()

      ToggleButton(
        checked = selected,
        onCheckedChange = { onSelectRange(rangeItem) },
        shapes = shapes,
        colors =
          ToggleButtonDefaults.colors(
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        modifier =
          Modifier.weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .semantics { role = Role.RadioButton }
            .testTag("analytics_range_$index"),
      ) {
        Text(
          text = rangeItem.label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    // Trailing connected IconButton for custom time span
    ToggleButton(
      checked = hasCustomSpan,
      onCheckedChange = { onOpenCustomRange() },
      shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
      colors =
        ToggleButtonDefaults.colors(
          checkedContainerColor = MaterialTheme.colorScheme.tertiary,
          checkedContentColor = MaterialTheme.colorScheme.onTertiary,
          containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      modifier =
        Modifier.defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
          .testTag("analytics_custom_range_button"),
    ) {
      Icon(
        imageVector = Icons.Default.DateRange,
        contentDescription = "自訂時間跨距",
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AnalyticsBottomSemesterFilterBar(
  semesters: List<String>,
  selectedSemester: String?,
  onSelectSemester: (String?) -> Unit,
) {
  val items: List<String?> = remember(semesters) { listOf(null) + semesters }
  val scrollState = rememberScrollState()
  val rowModifier =
    if (items.size > 4) {
      Modifier.fillMaxWidth().horizontalScroll(scrollState).testTag("analytics_semester_filter_bar")
    } else {
      Modifier.fillMaxWidth().testTag("analytics_semester_filter_bar")
    }

  Row(
    modifier = rowModifier,
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items.forEachIndexed { index, semester ->
      val selected = selectedSemester == semester
      val label = semester ?: "全部學期"
      val shapes =
        when {
          items.size == 1 -> ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.MinHeight)
          index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
          index == items.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
          else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        }
      val btnModifier =
        if (items.size > 4) {
          Modifier.defaultMinSize(minWidth = 84.dp, minHeight = 48.dp)
        } else {
          Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
        }

      ToggleButton(
        checked = selected,
        onCheckedChange = { onSelectSemester(semester) },
        shapes = shapes,
        colors =
          ToggleButtonDefaults.colors(
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier =
          btnModifier
            .semantics { role = Role.RadioButton }
            .testTag(if (semester == null) "analytics_semester_all" else "analytics_semester_$semester"),
      ) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
internal fun CustomTimeSpanDialog(
  currentDays: Int,
  hasCustomSpan: Boolean,
  onApplyDays: (Int) -> Unit,
  onResetDefault: () -> Unit,
  onDismiss: () -> Unit,
) {
  var daysInput by remember(currentDays) { mutableStateOf(currentDays.toString()) }
  val parsedDays = daysInput.trim().toIntOrNull()
  val isValid = parsedDays != null && parsedDays in 1..365
  val quickPresets = listOf(14, 45, 60, 90, 180)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("自訂時間跨距") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = "快速選擇或輸入要統計的最近天數（1–365 天）",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          quickPresets.forEach { preset ->
            val active = parsedDays == preset
            Surface(
              shape = RoundedCornerShape(12.dp),
              color =
                if (active) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { daysInput = preset.toString() },
            ) {
              Box(
                modifier = Modifier.padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${preset}天",
                  style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                  fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                  color =
                    if (active) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }
        OutlinedTextField(
          value = daysInput,
          onValueChange = { daysInput = it.filter(Char::isDigit).take(3) },
          label = { Text("自訂天數（1–365）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("custom_range_days_input"),
        )
        if (hasCustomSpan) {
          FilledTonalButton(
            onClick = onResetDefault,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text("恢復預設範圍")
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { parsedDays?.let(onApplyDays) },
        enabled = isValid,
        modifier = Modifier.testTag("apply_custom_range_button"),
      ) {
        Text("套用")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}

@Composable
internal fun FocusGoalEditDialog(
  currentDailyMinutes: Int,
  currentWeeklyMinutes: Int,
  onConfirm: (dailyMinutes: Int, weeklyMinutes: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var dailyInput by remember(currentDailyMinutes) { mutableStateOf(currentDailyMinutes.toString()) }
  var weeklyInput by remember(currentWeeklyMinutes) { mutableStateOf(currentWeeklyMinutes.toString()) }
  val parsedDaily = dailyInput.trim().toIntOrNull()
  val parsedWeekly = weeklyInput.trim().toIntOrNull()
  val valid =
    parsedDaily != null && parsedDaily in 10..720 && parsedWeekly != null && parsedWeekly in 30..5040

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("設定專注目標") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = dailyInput,
          onValueChange = { dailyInput = it.filter(Char::isDigit).take(3) },
          label = { Text("每日目標（分鐘，10–720）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("goal_daily_minutes_input"),
        )
        OutlinedTextField(
          value = weeklyInput,
          onValueChange = { weeklyInput = it.filter(Char::isDigit).take(4) },
          label = { Text("每週目標（分鐘，30–5040）") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth().testTag("goal_weekly_minutes_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsedDaily != null && parsedWeekly != null) {
            onConfirm(parsedDaily, parsedWeekly)
          }
        },
        enabled = valid,
        modifier = Modifier.testTag("save_focus_goals_button"),
      ) {
        Text("儲存")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
  )
}
