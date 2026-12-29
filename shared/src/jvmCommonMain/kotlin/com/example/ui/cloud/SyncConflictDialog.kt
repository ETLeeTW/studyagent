package com.example.ui.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.cloud.CloudEntityType
import com.example.data.cloud.ConflictResolution
import com.example.data.local.SyncConflictEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SyncConflictDialog(
  conflicts: List<SyncConflictEntity>,
  onResolve: (conflictId: Long, resolution: ConflictResolution) -> Unit,
  onDismiss: () -> Unit,
) {
  if (conflicts.isEmpty()) return
  var currentIndex by remember(conflicts.size) { mutableIntStateOf(0) }
  val safeIndex = currentIndex.coerceIn(0, conflicts.lastIndex)
  val conflict = conflicts[safeIndex]
  val entityLabel = CloudEntityType.fromName(conflict.entityType)?.label ?: "資料"

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(28.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
      modifier =
        Modifier.padding(16.dp)
          .widthIn(max = 760.dp)
          .fillMaxWidth()
          .heightIn(max = 680.dp)
          .testTag("sync_conflict_dialog"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Default.WarningAmber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "偵測到離線修改衝突",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
            )
            Text(
              text = "$entityLabel · ${conflict.displayTitle}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
          ) {
            Text(
              text = "${safeIndex + 1} / ${conflicts.size}",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "差異欄位：${conflict.diffSummary}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
          val isWide = maxWidth >= 560.dp
          val scrollState = rememberScrollState()
          if (isWide) {
            Row(
              modifier = Modifier.fillMaxWidth().verticalScroll(scrollState),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              ConflictVersionPane(
                title = "本機版本",
                deviceName = conflict.localDeviceName.ifBlank { "此裝置" },
                updatedAtMillis = conflict.localUpdatedAtMillis,
                isDeleted = conflict.isLocalDeleted,
                jsonSnapshot = conflict.localJson,
                isLocal = true,
                modifier = Modifier.weight(1f),
              )
              ConflictVersionPane(
                title = "雲端版本",
                deviceName = conflict.remoteDeviceName.ifBlank { "其他裝置" },
                updatedAtMillis = conflict.remoteUpdatedAtMillis,
                isDeleted = conflict.isRemoteDeleted,
                jsonSnapshot = conflict.remoteJson,
                isLocal = false,
                modifier = Modifier.weight(1f),
              )
            }
          } else {
            Column(
              modifier = Modifier.fillMaxWidth().verticalScroll(scrollState),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              ConflictVersionPane(
                title = "本機版本",
                deviceName = conflict.localDeviceName.ifBlank { "此裝置" },
                updatedAtMillis = conflict.localUpdatedAtMillis,
                isDeleted = conflict.isLocalDeleted,
                jsonSnapshot = conflict.localJson,
                isLocal = true,
                modifier = Modifier.fillMaxWidth(),
              )
              ConflictVersionPane(
                title = "雲端版本",
                deviceName = conflict.remoteDeviceName.ifBlank { "其他裝置" },
                updatedAtMillis = conflict.remoteUpdatedAtMillis,
                isDeleted = conflict.isRemoteDeleted,
                jsonSnapshot = conflict.remoteJson,
                isLocal = false,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = { onResolve(conflict.id, ConflictResolution.KEEP_LOCAL) },
              shapes = ButtonDefaults.shapes(),
              modifier = Modifier.weight(1f).height(48.dp).testTag("conflict_keep_local_button"),
            ) {
              Text("保留本機")
            }
            FilledTonalButton(
              onClick = { onResolve(conflict.id, ConflictResolution.USE_REMOTE) },
              shapes = ButtonDefaults.shapes(),
              modifier = Modifier.weight(1f).height(48.dp).testTag("conflict_use_remote_button"),
            ) {
              Text("採用雲端")
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (conflict.canKeepBoth && !conflict.isLocalDeleted && !conflict.isRemoteDeleted) {
              OutlinedButton(
                onClick = { onResolve(conflict.id, ConflictResolution.KEEP_BOTH) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f).height(48.dp).testTag("conflict_keep_both_button"),
              ) {
                Text("兩者都保留")
              }
            }
            if (conflicts.size > 1) {
              TextButton(
                onClick = { currentIndex = (safeIndex + 1) % conflicts.size },
                modifier = Modifier.height(48.dp),
              ) {
                Text("下一筆")
              }
            }
            Spacer(modifier = Modifier.weight(if (conflict.canKeepBoth) 0.1f else 1f))
            TextButton(
              onClick = onDismiss,
              modifier = Modifier.height(48.dp),
            ) {
              Text("稍後決定")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ConflictVersionPane(
  title: String,
  deviceName: String,
  updatedAtMillis: Long,
  isDeleted: Boolean,
  jsonSnapshot: String,
  isLocal: Boolean,
  modifier: Modifier = Modifier,
) {
  val accent = if (isLocal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
  val lines = remember(jsonSnapshot) { summarizeJsonSnapshot(jsonSnapshot) }

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    color = if (isDeleted) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, if (isDeleted) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else accent.copy(alpha = 0.35f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = if (isDeleted) Icons.Default.DeleteOutline else if (isLocal) Icons.Default.PhoneAndroid else Icons.Default.Cloud,
          contentDescription = null,
          tint = if (isDeleted) MaterialTheme.colorScheme.error else accent,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = if (isDeleted) "$title（已刪除）" else title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = if (isDeleted) MaterialTheme.colorScheme.error else accent,
        )
      }
      val tsText =
        if (updatedAtMillis > 0L) {
          SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(updatedAtMillis))
        } else {
          "未知時間"
        }
      Text(
        text = "$deviceName · $tsText",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (isDeleted) {
        Text(
          text = "此版本標記為刪除。若選擇此版本，資料將於所有裝置移除。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
        )
      } else {
        lines.forEach { (label, value) ->
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "$label：",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = value,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

private fun summarizeJsonSnapshot(json: String): List<Pair<String, String>> {
  return runCatching {
    val o = JSONObject(json)
    val labels =
      mapOf(
        "title" to "標題",
        "name" to "名稱",
        "courseName" to "課程",
        "semester" to "學期",
        "categoryKey" to "分類",
        "priority" to "優先級",
        "completed" to "已完成",
        "notes" to "備註",
        "classroom" to "教室",
        "instructor" to "教師",
        "credits" to "學分",
        "absenceCount" to "缺席次數",
        "maxAbsenceLimit" to "缺席上限",
        "targetScore" to "目標成績",
        "durationMinutes" to "時長(分)",
        "reason" to "分心原因",
        "note" to "說明",
        "themePalette" to "配色",
        "themeMode" to "外觀",
        "pomodoroFocusMinutes" to "專注(分)",
        "dailyFocusGoalMinutes" to "每日目標(分)",
      )
    buildList {
      labels.forEach { (key, label) ->
        if (o.has(key) && !o.isNull(key)) {
          val raw = o.opt(key)?.toString().orEmpty()
          if (raw.isNotBlank()) {
            val pretty =
              when (raw) {
                "true" -> "是"
                "false" -> "否"
                else -> raw
              }
            add(label to pretty)
          }
        }
      }
    }.take(8)
  }.getOrDefault(listOf("內容" to "無法解析差異預覽"))
}
