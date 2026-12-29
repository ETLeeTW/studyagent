package com.example.ui.cloud

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudConnectionStatus
import com.example.data.cloud.CloudSyncUiSnapshot

@Composable
fun SyncStatusBanner(
  uiState: CloudSyncUiSnapshot,
  onConflictClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val showBanner =
    uiState.conflictCount > 0 ||
      uiState.connectionStatus == CloudConnectionStatus.MERGING ||
      uiState.connectionStatus == CloudConnectionStatus.OFFLINE

  AnimatedVisibility(visible = showBanner, modifier = modifier) {
    val isConflict = uiState.conflictCount > 0
    val isMerging = uiState.connectionStatus == CloudConnectionStatus.MERGING
    val containerColor =
      when {
        isConflict -> MaterialTheme.colorScheme.tertiaryContainer
        isMerging -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
      }
    val contentColor =
      when {
        isConflict -> MaterialTheme.colorScheme.onTertiaryContainer
        isMerging -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      }
    val message =
      when {
        isConflict -> "有 ${uiState.conflictCount} 筆離線修改衝突待選擇版本，點此立即處理"
        isMerging -> "正在合併本機與雲端資料…"
        uiState.pendingUploadCount > 0 -> "離線模式：${uiState.pendingUploadCount} 筆變更將於恢復連線後自動上傳"
        else -> "目前離線，恢復連線後自動同步"
      }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = containerColor,
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp)
          .heightIn(min = 48.dp)
          .then(if (isConflict) Modifier.clickable(onClick = onConflictClick) else Modifier)
          .testTag(if (isConflict) "sync_conflict_banner" else "sync_status_banner"),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        when {
          isMerging ->
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = contentColor,
            )
          isConflict ->
            Icon(
              imageVector = Icons.Default.WarningAmber,
              contentDescription = null,
              tint = contentColor,
              modifier = Modifier.size(18.dp),
            )
          else ->
            Icon(
              imageVector = Icons.Default.CloudOff,
              contentDescription = null,
              tint = contentColor,
              modifier = Modifier.size(18.dp),
            )
        }
        Text(
          text = message,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = if (isConflict) FontWeight.Bold else FontWeight.Medium,
          color = contentColor,
          modifier = Modifier.weight(1f),
        )
        if (isConflict) {
          Icon(
            imageVector = Icons.Default.CloudSync,
            contentDescription = "處理衝突",
            tint = contentColor,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
