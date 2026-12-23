package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.SmartGapSuggestion
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartGapScheduleBottomSheet(
  suggestions: List<SmartGapSuggestion>,
  onApply: (List<SmartGapSuggestion>) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val selectedStates =
    remember(suggestions) {
      mutableStateListOf<Boolean>().apply {
        repeat(suggestions.size) { add(true) }
      }
    }
  val selectedSuggestions =
    suggestions.filterIndexed { index, _ -> selectedStates.getOrElse(index) { false } }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 8.dp)
          .testTag("smart_gap_sheet"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.AutoFixHigh,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
        Column {
          Text(
            text = "智慧空堂排程建議",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "依課表空堂與截止急迫度，自動配對最佳學習時段",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (suggestions.isEmpty()) {
        Text(
          text = "目前沒有可配對的未完成任務或未來空堂時段。",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 12.dp),
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(280.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          itemsIndexed(suggestions, key = { idx, item -> "${item.task.id}_$idx" }) { idx, item ->
            val checked = selectedStates.getOrElse(idx) { true }
            Surface(
              shape = RoundedCornerShape(16.dp),
              color =
                if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    if (idx < selectedStates.size) selectedStates[idx] = !checked
                  }
                  .testTag("smart_gap_suggestion_$idx"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = {
                    if (idx < selectedStates.size) selectedStates[idx] = it
                  },
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = item.task.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${item.gap.label} · ${StudyFormatters.formatDateTime(item.plannedStartMillis)}–${StudyFormatters.formatTimeOnly(item.plannedEndMillis)}",
                    style = MonoBadgeTextStyle,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
        ) {
          Text("取消")
        }
        Button(
          onClick = { onApply(selectedSuggestions) },
          enabled = selectedSuggestions.isNotEmpty(),
          modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("apply_smart_gap_button"),
        ) {
          Text("一鍵排入 (${selectedSuggestions.size})")
        }
      }
    }
  }
}
