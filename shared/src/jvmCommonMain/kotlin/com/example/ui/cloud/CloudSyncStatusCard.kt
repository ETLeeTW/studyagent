package com.example.ui.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudConnectionStatus
import com.example.data.cloud.CloudSyncUiSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CloudSyncStatusCard(
  uiState: CloudSyncUiSnapshot,
  onSyncNow: () -> Unit,
  onOpenConflicts: () -> Unit,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val user = uiState.currentUser ?: return
  var showSignOutConfirm by remember { mutableStateOf(false) }

  val statusColor =
    when (uiState.connectionStatus) {
      CloudConnectionStatus.SYNCED -> MaterialTheme.colorScheme.primary
      CloudConnectionStatus.CONFLICT -> MaterialTheme.colorScheme.tertiary
      CloudConnectionStatus.ERROR -> MaterialTheme.colorScheme.error
      CloudConnectionStatus.OFFLINE -> MaterialTheme.colorScheme.onSurfaceVariant
      else -> MaterialTheme.colorScheme.secondary
    }
  val statusIcon =
    when (uiState.connectionStatus) {
      CloudConnectionStatus.SYNCED -> Icons.Default.CloudDone
      CloudConnectionStatus.SYNCING, CloudConnectionStatus.MERGING -> Icons.Default.CloudSync
      CloudConnectionStatus.OFFLINE -> Icons.Default.CloudOff
      CloudConnectionStatus.CONFLICT -> Icons.Default.WarningAmber
      CloudConnectionStatus.ERROR -> Icons.Default.ErrorOutline
      CloudConnectionStatus.IDLE -> Icons.Default.CloudSync
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("cloud_sync_status_card"),
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Box(
          modifier =
            Modifier.size(44.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = user.displayName.firstOrNull()?.uppercase() ?: "U",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = user.displayName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = user.email,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (uiState.deviceName.isNotBlank()) {
            Text(
              text = "目前裝置：${uiState.deviceName}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = statusColor.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(imageVector = statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = uiState.connectionStatus.label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = statusColor,
            )
            val detail =
              buildString {
                uiState.lastSyncedAtMillis?.let { ts ->
                  append("上次同步：")
                  append(SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault()).format(Date(ts)))
                }
                if (uiState.pendingUploadCount > 0) {
                  if (isNotEmpty()) append(" · ")
                  append("待上傳 ${uiState.pendingUploadCount} 筆")
                }
              }
            if (detail.isNotEmpty()) {
              Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            uiState.lastErrorMessage?.takeIf { uiState.connectionStatus == CloudConnectionStatus.ERROR }?.let { err ->
              Text(
                text = err,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      if (uiState.conflictCount > 0) {
        FilledTonalButton(
          onClick = onOpenConflicts,
          shapes = ButtonDefaults.shapes(),
          colors =
            ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.tertiaryContainer,
              contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_sync_conflicts_button"),
        ) {
          Icon(imageVector = Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("處理 ${uiState.conflictCount} 筆離線修改衝突", fontWeight = FontWeight.Bold)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onSyncNow,
          enabled = uiState.connectionStatus != CloudConnectionStatus.MERGING &&
            uiState.connectionStatus != CloudConnectionStatus.SYNCING,
          shapes = ButtonDefaults.shapes(),
          modifier = Modifier.weight(1f).height(48.dp).testTag("cloud_sync_now_button"),
        ) {
          Icon(imageVector = Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("立即同步")
        }
        OutlinedButton(
          onClick = { showSignOutConfirm = true },
          shapes = ButtonDefaults.shapes(),
          modifier = Modifier.height(48.dp).testTag("cloud_sign_out_button"),
        ) {
          Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("登出")
        }
      }
    }
  }

  if (showSignOutConfirm) {
    AlertDialog(
      onDismissRequest = { showSignOutConfirm = false },
      title = { Text("登出 Google 帳號？") },
      text = {
        val msg =
          if (uiState.pendingUploadCount > 0) {
            "目前仍有 ${uiState.pendingUploadCount} 筆離線變更尚未上傳至雲端。本機資料不會被刪除，但登出後暫停同步直到您再次登入。"
          } else {
            "登出後將暫停即時跨裝置同步，已同步的本機資料仍會安全保留在此裝置。"
          }
        Text(msg)
      },
      confirmButton = {
        Button(
          onClick = {
            showSignOutConfirm = false
            onSignOut()
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_cloud_sign_out_button"),
        ) {
          Text("確認登出")
        }
      },
      dismissButton = {
        TextButton(onClick = { showSignOutConfirm = false }) { Text("取消") }
      },
    )
  }
}
