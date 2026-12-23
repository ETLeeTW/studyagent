package com.example.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.PomodoroMode
import com.example.domain.SessionDeviationSummary
import com.example.ui.components.ExpressiveSegmentedSurface
import com.example.ui.components.ExpressiveSegmentedSwipeItem
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.util.StudyFormatters

const val RECENT_DEVIATION_PREVIEW_COUNT = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FocusDeviationCard(
  focusSummary: SessionDeviationSummary,
  breakSummary: SessionDeviationSummary,
  recentFocusItems: List<FocusSessionDeviationItem>,
  recentBreakItems: List<FocusSessionDeviationItem>,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)? = null,
  onDeleteSession: ((FocusSessionDeviationItem) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  var showFocusSheet by rememberSaveable { mutableStateOf(false) }
  var showBreakSheet by rememberSaveable { mutableStateOf(false) }

  Card(
    modifier = modifier.fillMaxWidth().testTag("focus_deviation_card"),
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(
        text = "計時偏差",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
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
          DeviationRecordSheetTriggerRow(
            title = "近期專注",
            items = recentFocusItems,
            accentColor = MaterialTheme.colorScheme.primary,
            onOpenSheet = { showFocusSheet = true },
            toggleTestTag = "focus_recent_toggle_button",
            onEditSession = onEditSession,
            onDeleteSession = onDeleteSession,
          )
        }
        if (recentBreakItems.isNotEmpty()) {
          DeviationRecordSheetTriggerRow(
            title = "近期休息",
            items = recentBreakItems,
            accentColor = MaterialTheme.colorScheme.tertiary,
            onOpenSheet = { showBreakSheet = true },
            toggleTestTag = "break_recent_toggle_button",
            onEditSession = null,
            onDeleteSession = onDeleteSession,
          )
        }
      }
    }
  }

  if (showFocusSheet) {
    AllDeviationSessionsModalSheet(
      title = "全部專注紀錄（${recentFocusItems.size} 筆）",
      items = recentFocusItems,
      accentColor = MaterialTheme.colorScheme.primary,
      onEditSession = onEditSession,
      onDeleteSession = onDeleteSession,
      onDismiss = { showFocusSheet = false },
      sheetTestTag = "focus_records_sheet",
    )
  }

  if (showBreakSheet) {
    AllDeviationSessionsModalSheet(
      title = "全部休息紀錄（${recentBreakItems.size} 筆）",
      items = recentBreakItems,
      accentColor = MaterialTheme.colorScheme.tertiary,
      onEditSession = null,
      onDeleteSession = onDeleteSession,
      onDismiss = { showBreakSheet = false },
      sheetTestTag = "break_records_sheet",
    )
  }
}

@Composable
private fun DeviationRecordSheetTriggerRow(
  title: String,
  items: List<FocusSessionDeviationItem>,
  accentColor: Color,
  onOpenSheet: () -> Unit,
  toggleTestTag: String,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)?,
  onDeleteSession: ((FocusSessionDeviationItem) -> Unit)?,
) {
  val previewItems = items.take(RECENT_DEVIATION_PREVIEW_COUNT)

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
          text = "${items.size} 筆",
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
          totalCount = previewItems.size,
          containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
          tonalElevation = 0.dp,
        ) { _ ->
          DeviationSessionRow(
            item = item,
            onEditSession = onEditSession,
            onDeleteSession = onDeleteSession,
          )
        }
      }
    }

    FilledTonalButton(
      onClick = onOpenSheet,
      shape = RoundedCornerShape(24.dp),
      colors =
        ButtonDefaults.filledTonalButtonColors(
          containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
      contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
      modifier =
        Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 48.dp)
          .testTag(toggleTestTag),
    ) {
      Icon(
        imageVector = Icons.Default.ExpandMore,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text = "查看全部${title.removePrefix("近期")}紀錄（${items.size} 筆）",
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AllDeviationSessionsModalSheet(
  title: String,
  items: List<FocusSessionDeviationItem>,
  accentColor: Color,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)?,
  onDeleteSession: ((FocusSessionDeviationItem) -> Unit)?,
  onDismiss: () -> Unit,
  sheetTestTag: String,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.testTag(sheetTestTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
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
          Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accentColor))
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "關閉視窗",
          )
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        itemsIndexed(items = items, key = { _, item -> item.id }) { index, item ->
          ExpressiveSegmentedSwipeItem(
            index = index,
            totalCount = items.size,
            onSwipeRemove = { onDeleteSession?.invoke(item) },
            enableSwipe = onDeleteSession != null,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 0.dp,
            removeLabel = "刪除",
            swipeTestTag = "analytics_session_swipe_${item.id}",
          ) { _ ->
            DeviationSessionRow(
              item = item,
              onEditSession = onEditSession,
              onDeleteSession = onDeleteSession,
            )
          }
        }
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
            summary.totalDeviationSeconds > 0 -> MaterialTheme.colorScheme.tertiaryContainer
            summary.totalDeviationSeconds < 0 -> MaterialTheme.colorScheme.secondaryContainer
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
              summary.totalDeviationSeconds > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
              summary.totalDeviationSeconds < 0 -> MaterialTheme.colorScheme.onSecondaryContainer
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
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier.weight(1f).testTag("${tagPrefix}_overtime_pill"),
      )
      DeviationCountPill(
        label = "準時",
        count = summary.onTimeCount,
        durationSubtext = null,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.weight(1f).testTag("${tagPrefix}_ontime_pill"),
      )
      DeviationCountPill(
        label = "提前",
        count = summary.earlyCount,
        durationSubtext =
          if (summary.totalEarlySeconds > 0) "-${StudyFormatters.formatDurationSeconds(summary.totalEarlySeconds)}"
          else null,
        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.weight(1f).testTag("${tagPrefix}_early_pill"),
      )
    }
  }
}

@Composable
private fun DeviationSessionRow(
  item: FocusSessionDeviationItem,
  onEditSession: ((FocusSessionDeviationItem) -> Unit)?,
  onDeleteSession: ((FocusSessionDeviationItem) -> Unit)? = null,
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
            end = if (onEditSession != null || onDeleteSession != null) 4.dp else 14.dp,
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
              item.deviationSeconds > 0 -> MaterialTheme.colorScheme.tertiaryContainer
              item.deviationSeconds < 0 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
              else -> MaterialTheme.colorScheme.surfaceVariant
            },
        ) {
          Text(
            text = StudyFormatters.formatDeviationSeconds(item.deviationSeconds),
            style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            fontWeight = FontWeight.SemiBold,
            color =
              when {
                item.deviationSeconds > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                item.deviationSeconds < 0 -> MaterialTheme.colorScheme.onSecondaryContainer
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
        if (onDeleteSession != null) {
          IconButton(
            onClick = { onDeleteSession(item) },
            modifier = Modifier.testTag("analytics_delete_session_${item.id}"),
          ) {
            Icon(
              imageVector = Icons.Default.DeleteOutline,
              contentDescription = "刪除此紀錄",
              tint = MaterialTheme.colorScheme.error,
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
