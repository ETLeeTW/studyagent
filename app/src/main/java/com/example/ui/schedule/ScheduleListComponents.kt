package com.example.ui.schedule

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.StudyTaskEntity
import com.example.data.local.TaskCategoryEntity
import com.example.data.model.TaskRecurrence
import com.example.domain.ExamCountdownItem
import com.example.domain.NextClassInfo
import com.example.domain.NotesChecklistCodec
import com.example.ui.components.ExpressiveWavyProgressBar
import com.example.ui.theme.ExpressiveMotion
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MonoBadgeTextStyle
import com.example.ui.theme.StudySemanticColors
import com.example.ui.theme.studySharedBounds
import com.example.util.StudyFormatters

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ScheduleOverviewCard(
  unfinishedCount: Int,
  completedCount: Int,
  overdueCount: Int,
  calendarName: String,
  hasPermissions: Boolean,
  onOpenSyncSettings: () -> Unit,
  onOpenAnalytics: () -> Unit,
) {
  val total = unfinishedCount + completedCount
  val progress = if (total == 0) 0f else completedCount.toFloat() / total.toFloat()
  val completionPct = (progress * 100f).toInt().coerceIn(0, 100)
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        )
    )

  Card(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAnalytics),
    shape = MaterialTheme.shapes.extraLarge,
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().background(gradient).padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "學習概覽",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "整體完成率 $completionPct%（已完成 $completedCount / $total 項）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
          )
          AssistChip(
            onClick = onOpenSyncSettings,
            label = {
              Text(
                text =
                  when {
                    !hasPermissions -> "未授權日曆"
                    calendarName.isBlank() -> "選擇日曆"
                    else -> calendarName
                  },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Default.EventAvailable,
                contentDescription = "日曆同步狀態",
                modifier = Modifier.size(16.dp),
              )
            },
            modifier = Modifier.testTag("sync_status_chip"),
          )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.size(76.dp),
        ) {
          CircularWavyProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(76.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f),
          )
          Text(
            text = "$completionPct%",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
      }

      ExpressiveWavyProgressBar(
        progress = progress,
        activeColor = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.65f),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OverviewMetricPill(
          label = "進行中",
          value = unfinishedCount.toString(),
          modifier = Modifier.weight(1f),
        )
        OverviewMetricPill(
          label = "已完成",
          value = completedCount.toString(),
          modifier = Modifier.weight(1f),
        )
        OverviewMetricPill(
          label = "已逾期",
          value = overdueCount.toString(),
          isAlert = overdueCount > 0,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
internal fun OverviewMetricPill(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  isAlert: Boolean = false,
) {
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    color =
      if (isAlert) MaterialTheme.colorScheme.errorContainer
      else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = value,
        style = MonoBadgeTextStyle.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
        fontWeight = FontWeight.ExtraBold,
        color =
          if (isAlert) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color =
          if (isAlert) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayCrossModuleCard(
  nextClassInfo: NextClassInfo?,
  upcomingExams: List<ExamCountdownItem>,
  semesterWeekNumber: Int?,
  overdueCount: Int,
  smartGapCount: Int = 0,
  onOpenTimetable: () -> Unit,
  onExamClick: (StudyTaskEntity) -> Unit,
  onRescheduleAllOverdue: () -> Unit,
  onOpenSmartGapSheet: () -> Unit = {},
) {
  if (nextClassInfo == null && upcomingExams.isEmpty() && overdueCount <= 0 && smartGapCount <= 0) return

  Surface(
    modifier = Modifier.fillMaxWidth().testTag("today_cross_module_card"),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (nextClassInfo != null) {
        val statusText =
          if (nextClassInfo.isOngoing) {
            "上課中 · 剩 ${nextClassInfo.minutesUntilStartOrEnd} 分下課"
          } else {
            "下一堂課 · 還有 ${nextClassInfo.minutesUntilStartOrEnd} 分"
          }
        val classroomSuffix =
          if (nextClassInfo.course.classroom.isNotBlank()) " · ${nextClassInfo.course.classroom}"
          else ""
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .defaultMinSize(minHeight = 48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onOpenTimetable)
              .padding(horizontal = 6.dp, vertical = 4.dp)
              .testTag("today_next_class_row"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color =
              if (nextClassInfo.isOngoing) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.secondaryContainer,
          ) {
            Icon(
              imageVector = Icons.Default.School,
              contentDescription = "今日下一堂課程",
              tint =
                if (nextClassInfo.isOngoing) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(8.dp).size(18.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              if (semesterWeekNumber != null) {
                Text(
                  text = "第 $semesterWeekNumber 週",
                  style = MonoBadgeTextStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Text(
              text = "${nextClassInfo.course.courseName}$classroomSuffix",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = StudyFormatters.formatMinuteOfDay(nextClassInfo.course.startMinuteOfDay),
            style = MonoBadgeTextStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (upcomingExams.isNotEmpty() || overdueCount > 0 || smartGapCount > 0) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          upcomingExams.take(3).forEach { exam ->
            val dayLabel =
              when (exam.daysRemaining) {
                0 -> "今天"
                1 -> "明天"
                else -> "剩 ${exam.daysRemaining} 天"
              }
            AssistChip(
              onClick = { onExamClick(exam.task) },
              label = {
                Text(
                  text = "考試倒數 · ${exam.task.title}（$dayLabel）",
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              modifier = Modifier.testTag("exam_countdown_${exam.task.id}"),
            )
          }
          if (overdueCount > 0) {
            AssistChip(
              onClick = onRescheduleAllOverdue,
              leadingIcon = {
                Icon(
                  imageVector = Icons.Default.Update,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              label = { Text("順延 $overdueCount 筆逾期任務") },
              modifier = Modifier.testTag("reschedule_all_overdue_button"),
            )
          }
          if (smartGapCount > 0) {
            AssistChip(
              onClick = onOpenSmartGapSheet,
              label = { Text("智慧排入空堂（$smartGapCount 建議）") },
              modifier = Modifier.testTag("cross_module_smart_gap_button"),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun StudyTaskRowContent(
  task: StudyTaskEntity,
  categoriesByKey: Map<String, TaskCategoryEntity>,
  conflictCount: Int = 0,
  completedPomodoros: Int = 0,
  isSelectionMode: Boolean = false,
  isSelected: Boolean = false,
  onToggleComplete: () -> Unit,
  onToggleChecklistItem: (Int) -> Unit,
  onRescheduleOverdue: (() -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: () -> Unit = {},
  onStartPomodoro: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val catColor = StudySemanticColors.categoryColor(task.categoryKey, categoriesByKey)
  val catLabel = TaskCategoryEntity.resolveName(task.categoryKey, categoriesByKey)
  val isOverdue = !task.isCompleted && task.dueTimeMillis < System.currentTimeMillis()
  val parsedNotes = remember(task.notes) { NotesChecklistCodec.parse(task.notes) }
  val haptic = LocalHapticFeedback.current

  Box(
    modifier =
      modifier.fillMaxWidth()
        .animateContentSize(animationSpec = ExpressiveMotion.spatialSpring())
        .combinedClickable(
          onClick = onClick,
          onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClick()
          },
        )
        .semantics {
          if (isSelectionMode) {
            selected = isSelected
          }
        }
        .testTag("task_card_${task.id}"),
  ) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp)) {
      Box(
        modifier =
          Modifier.width(4.dp)
            .height(52.dp)
            .align(Alignment.CenterVertically)
            .clip(RoundedCornerShape(4.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primary else catColor)
      )

      if (isSelectionMode) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.align(Alignment.Top)
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onToggleComplete)
              .semantics {
                contentDescription = if (isSelected) "取消選取此任務" else "選取此任務"
              }
              .testTag("task_select_${task.id}"),
        ) {
          Icon(
            imageVector =
              if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint =
              if (isSelected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp),
          )
        }
      } else {
        val checkBg by
          animateColorAsState(
            targetValue =
              if (task.isCompleted) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.surfaceContainerHighest,
            animationSpec = ExpressiveMotion.fastSpring(),
            label = "task_check_bg_${task.id}",
          )
        val checkScale by
          animateFloatAsState(
            targetValue = if (task.isCompleted) 1.0f else 0.94f,
            animationSpec = ExpressiveMotion.fastSpring(),
            label = "task_check_scale_${task.id}",
          )
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.align(Alignment.Top)
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onToggleComplete)
              .semantics {
                contentDescription = if (task.isCompleted) "標記為未完成" else "標記為已完成"
              }
              .testTag("task_check_${task.id}"),
        ) {
          Surface(
            shape = RoundedCornerShape(if (task.isCompleted) 10.dp else 14.dp),
            color = checkBg,
            border =
              if (task.isCompleted) null
              else BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier.size(26.dp)
                .graphicsLayer {
                  scaleX = checkScale
                  scaleY = checkScale
                },
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (task.isCompleted) {
                Icon(
                  imageVector = Icons.Default.Check,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f).padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FlowRow(
          verticalArrangement = Arrangement.spacedBy(4.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = catColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = catLabel,
              style = MaterialTheme.typography.labelSmall,
              color = catColor,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }

          val prioShape =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> RoundedCornerShape(50)
              com.example.data.model.TaskPriority.MEDIUM -> RoundedCornerShape(8.dp)
              com.example.data.model.TaskPriority.LOW -> RoundedCornerShape(4.dp)
            }
          val prioIcon =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> Icons.Default.PriorityHigh
              com.example.data.model.TaskPriority.MEDIUM -> Icons.Default.DragHandle
              com.example.data.model.TaskPriority.LOW -> Icons.Default.ArrowDownward
            }
          val prioContainerColor =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> MaterialTheme.colorScheme.errorContainer
              com.example.data.model.TaskPriority.MEDIUM -> MaterialTheme.colorScheme.tertiaryContainer
              com.example.data.model.TaskPriority.LOW -> MaterialTheme.colorScheme.surfaceContainerHighest
            }
          val prioContentColor =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> MaterialTheme.colorScheme.onErrorContainer
              com.example.data.model.TaskPriority.MEDIUM -> MaterialTheme.colorScheme.onTertiaryContainer
              com.example.data.model.TaskPriority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
            }
          val prioBorder =
            when (task.priority) {
              com.example.data.model.TaskPriority.HIGH -> BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f))
              com.example.data.model.TaskPriority.MEDIUM -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
              com.example.data.model.TaskPriority.LOW -> null
            }
          Surface(
            shape = prioShape,
            color = prioContainerColor,
            border = prioBorder,
            modifier =
              Modifier.semantics {
                contentDescription = "優先度：${task.priority.label}"
              },
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Icon(
                imageVector = prioIcon,
                contentDescription = null,
                tint = prioContentColor,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = task.priority.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight =
                  if (task.priority == com.example.data.model.TaskPriority.HIGH) FontWeight.Bold
                  else FontWeight.SemiBold,
                color = prioContentColor,
              )
            }
          }

          if (parsedNotes.totalCount > 0) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
              Text(
                text = "待辦 ${parsedNotes.completedCount}/${parsedNotes.totalCount}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }

          if (conflictCount > 0 && !task.isCompleted) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer,
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
              modifier =
                Modifier.semantics {
                  contentDescription = "與 $conflictCount 個未完成排程時段衝突"
                }.testTag("task_conflict_badge_${task.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.WarningAmber,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(12.dp),
                )
                Text(
                  text = "衝突 $conflictCount",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
              }
            }
          }

          if (task.recurrenceRule != TaskRecurrence.NONE) {
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
              modifier = Modifier.testTag("task_recurrence_badge_${task.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Repeat,
                  contentDescription = "循環任務",
                  tint = MaterialTheme.colorScheme.onSecondaryContainer,
                  modifier = Modifier.size(11.dp),
                )
                Text(
                  text = task.recurrenceRule.shortLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }
          }

          if (task.estimatedPomodoros > 0) {
            val doneGoal = completedPomodoros >= task.estimatedPomodoros
            Surface(
              shape = RoundedCornerShape(6.dp),
              color =
                if (doneGoal) MaterialTheme.colorScheme.tertiaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHighest,
              modifier = Modifier.testTag("task_pomodoro_badge_${task.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Timer,
                  contentDescription = "預估番茄鐘進度",
                  tint =
                    if (doneGoal) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(11.dp),
                )
                Text(
                  text = "$completedPomodoros/${task.estimatedPomodoros}",
                  style = MonoBadgeTextStyle,
                  color =
                    if (doneGoal) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        Text(
          text = task.title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
          color =
            if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )

        if (task.courseName.isNotBlank()) {
          Text(
            text = task.courseName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (parsedNotes.checklist.isNotEmpty()) {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(horizontal = 6.dp, vertical = 4.dp),
          ) {
            parsedNotes.checklist.forEachIndexed { idx, item ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .toggleable(
                      value = item.isChecked,
                      role = Role.Checkbox,
                      onValueChange = { onToggleChecklistItem(idx) },
                    )
                    .testTag("task_${task.id}_checklist_row_$idx"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = item.isChecked,
                  onCheckedChange = null,
                  modifier = Modifier.padding(horizontal = 8.dp).testTag("task_${task.id}_checklist_box_$idx"),
                )
                Text(
                  text = item.text,
                  style = MaterialTheme.typography.bodyMedium,
                  textDecoration =
                    if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                  color =
                    if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f).padding(end = 6.dp),
                )
              }
            }
          }
        }

        if (parsedNotes.plainNotes.isNotBlank()) {
          Text(
            text = parsedNotes.plainNotes,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Default.Schedule,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint =
              if (isOverdue) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "${StudyFormatters.formatDateTime(task.startTimeMillis)} - ${StudyFormatters.formatTimeOnly(task.dueTimeMillis)}",
            style = MonoBadgeTextStyle,
            color =
              if (isOverdue) MaterialTheme.colorScheme.error
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (task.calendarEventId != null) {
            Icon(
              imageVector = Icons.Default.EventAvailable,
              contentDescription = "已連結本機日曆",
              modifier = Modifier.size(15.dp),
              tint = MaterialTheme.colorScheme.tertiary,
            )
          }
          if (isOverdue && !isSelectionMode && onRescheduleOverdue != null) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(8.dp))
                  .clickable(onClick = onRescheduleOverdue)
                  .testTag("task_reschedule_${task.id}"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.Update,
                  contentDescription = "順延逾期任務",
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(12.dp),
                )
                Text(
                  text = "順延",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }
      }

      if (!task.isCompleted) {
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier.align(Alignment.CenterVertically)
              .studySharedBounds("task_pomodoro_focus_${task.id}")
              .size(48.dp)
              .clip(RoundedCornerShape(14.dp))
              .clickable(onClick = onStartPomodoro)
              .semantics { contentDescription = "以此任務開始番茄鐘專注" }
              .testTag("task_focus_${task.id}"),
        ) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun ScheduleEmptyStateCard(
  hasFilter: Boolean,
  onClearFilters: () -> Unit,
  onAddTask: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_study_empty_1797501807452),
        contentDescription = "整齊的書桌與計畫筆記本插圖",
        modifier = Modifier.fillMaxWidth().height(168.dp).clip(MaterialTheme.shapes.medium),
        contentScale = ContentScale.Crop,
      )
      Text(
        text = if (hasFilter) "找不到相符排程" else "尚無學習排程",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = if (hasFilter) "請調整搜尋或篩選條件" else "點擊下方按鈕新增第一筆任務",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (hasFilter) {
          AssistChip(
            onClick = onClearFilters,
            label = { Text("清除篩選") },
            modifier = Modifier.testTag("clear_schedule_filters_empty_button"),
          )
        }
        Button(
          onClick = onAddTask,
          modifier = Modifier.testTag("empty_add_task_button"),
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("新增排程")
        }
      }
    }
  }
}
