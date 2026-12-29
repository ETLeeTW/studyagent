package com.example.ui.cloud

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.cloud.CloudAuthState
import com.example.data.cloud.CloudSyncUiSnapshot
import com.example.data.cloud.DesktopOAuthConfigInput
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AuthScreen(
  uiState: CloudSyncUiSnapshot,
  initialDesktopConfig: DesktopOAuthConfigInput? = null,
  onSignInClick: () -> Unit,
  onCancelSignIn: () -> Unit,
  onSaveDesktopConfig: suspend (DesktopOAuthConfigInput) -> Result<Unit>,
  modifier: Modifier = Modifier,
) {
  var showDesktopConfigDialog by remember { mutableStateOf(false) }
  var configFeedback by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  val isChecking = uiState.authState is CloudAuthState.Checking
  val isSigningIn = uiState.authState is CloudAuthState.SigningIn
  val errorState = uiState.authState as? CloudAuthState.Error

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    BoxWithConstraints(
      modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 24.dp, vertical = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      val isWide = maxWidth >= 720.dp

      if (isWide) {
        Row(
          modifier = Modifier.widthIn(max = 1040.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(32.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AuthHeroColumn(modifier = Modifier.weight(1.1f))
          AuthActionCard(
            uiState = uiState,
            isChecking = isChecking,
            isSigningIn = isSigningIn,
            errorState = errorState,
            configFeedback = configFeedback,
            onSignInClick = onSignInClick,
            onCancelSignIn = onCancelSignIn,
            onOpenDesktopConfig = { showDesktopConfigDialog = true },
            modifier = Modifier.weight(0.9f),
          )
        }
      } else {
        Column(
          modifier =
            Modifier.widthIn(max = 480.dp)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          AuthHeroColumn(modifier = Modifier.fillMaxWidth(), centered = true)
          AuthActionCard(
            uiState = uiState,
            isChecking = isChecking,
            isSigningIn = isSigningIn,
            errorState = errorState,
            configFeedback = configFeedback,
            onSignInClick = onSignInClick,
            onCancelSignIn = onCancelSignIn,
            onOpenDesktopConfig = { showDesktopConfigDialog = true },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }

  if (showDesktopConfigDialog) {
    DesktopOAuthConfigDialog(
      initial = initialDesktopConfig,
      onSave = { input ->
        scope.launch {
          val res = onSaveDesktopConfig(input)
          configFeedback =
            if (res.isSuccess) "已儲存桌面版連線設定，現在可以點選 Google 登入。"
            else "儲存失敗：${res.exceptionOrNull()?.message ?: "請檢查輸入內容"}"
          showDesktopConfigDialog = false
        }
      },
      onDismiss = { showDesktopConfigDialog = false },
    )
  }
}

@Composable
private fun AuthHeroColumn(
  modifier: Modifier = Modifier,
  centered: Boolean = false,
) {
  val primary = MaterialTheme.colorScheme.primary
  val tertiary = MaterialTheme.colorScheme.tertiary

  Column(
    modifier = modifier,
    horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Box(
      modifier =
        Modifier.size(72.dp)
          .clip(RoundedCornerShape(22.dp))
          .background(Brush.linearGradient(listOf(primary, tertiary))),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Default.Sync,
        contentDescription = "學程規劃即時跨裝置同步",
        tint = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(38.dp),
      )
    }

    Text(
      text = "學程規劃",
      style = MaterialTheme.typography.displaySmall,
      fontWeight = FontWeight.ExtraBold,
      color = MaterialTheme.colorScheme.onBackground,
      textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )
    Text(
      text = "Android 與 Windows 桌面版即時跨裝置同步",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.primary,
      textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )
    Text(
      text = "登入 Google 帳號後，任務、課表、學分缺席、番茄鐘紀錄、倒數狀態、分心紀錄與偏好設定會即時保持一致。",
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )

    Spacer(modifier = Modifier.height(4.dp))

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
      AuthFeatureRow(Icons.Default.Devices, "雙平台即時同步", "手機與 Windows 電腦變更秒級同步")
      AuthFeatureRow(Icons.Default.Timer, "番茄鐘倒數接續", "跨裝置接續專注倒數與綁定任務")
      AuthFeatureRow(Icons.Default.MergeType, "首次合併不遺失", "自動合併既有本機資料與雲端紀錄，衝突手動挑選")
    }
  }
}

@Composable
private fun AuthFeatureRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      modifier = Modifier.size(40.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AuthActionCard(
  uiState: CloudSyncUiSnapshot,
  isChecking: Boolean,
  isSigningIn: Boolean,
  errorState: CloudAuthState.Error?,
  configFeedback: String?,
  onSignInClick: () -> Unit,
  onCancelSignIn: () -> Unit,
  onOpenDesktopConfig: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(28.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Default.CloudDone,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "開始同步學習空間",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
        )
      }

      Text(
        text = "所有雲端資料皆以您的 Google 帳號安全隔離儲存，僅您本人可存取。",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )

      if (uiState.supportsDesktopOAuthConfig && !uiState.desktopOAuthConfigured) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = uiState.desktopOAuthConfigHint ?: "尚未設定桌面版 Google OAuth 連線參數。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (configFeedback != null) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = configFeedback,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (errorState != null) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth().testTag("auth_error_banner"),
        ) {
          Text(
            text = errorState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Button(
        onClick = onSignInClick,
        enabled = !isChecking && !isSigningIn,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.fillMaxWidth().height(54.dp).testTag("google_sign_in_button"),
      ) {
        if (isChecking || isSigningIn) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(if (isChecking) "正在檢查登入狀態…" else "等待 Google 登入中…")
        } else {
          Icon(imageVector = Icons.Default.Login, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("使用 Google 帳號登入", fontWeight = FontWeight.Bold)
        }
      }

      if (isSigningIn && uiState.supportsDesktopOAuthConfig) {
        TextButton(
          onClick = onCancelSignIn,
          modifier = Modifier.height(48.dp).testTag("cancel_sign_in_button"),
        ) {
          Text("取消登入")
        }
      }

      if (uiState.supportsDesktopOAuthConfig) {
        OutlinedButton(
          onClick = onOpenDesktopConfig,
          shapes = ButtonDefaults.shapes(),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("desktop_oauth_config_button"),
        ) {
          Icon(imageVector = Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (uiState.desktopOAuthConfigured) "檢視 / 修改桌面版 OAuth 設定" else "設定桌面版 OAuth 連線參數")
        }
      }
    }
  }
}

@Composable
private fun DesktopOAuthConfigDialog(
  initial: DesktopOAuthConfigInput?,
  onSave: (DesktopOAuthConfigInput) -> Unit,
  onDismiss: () -> Unit,
) {
  var clientId by remember { mutableStateOf(initial?.clientId.orEmpty()) }
  var clientSecret by remember { mutableStateOf(initial?.clientSecret.orEmpty()) }
  var webApiKey by remember { mutableStateOf(initial?.firebaseWebApiKey.orEmpty()) }
  var projectId by remember { mutableStateOf(initial?.firebaseProjectId.orEmpty()) }
  var databaseId by remember { mutableStateOf(initial?.firestoreDatabaseId.orEmpty()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("桌面版雲端連線設定") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "請輸入 Google Cloud 桌面版 OAuth 用戶端與 Firebase Web API Key，設定將僅儲存在本機使用者的 StudyPlanner 資料夾。",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = clientId,
          onValueChange = { clientId = it },
          label = { Text("Desktop OAuth Client ID") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("desktop_oauth_client_id_input"),
        )
        OutlinedTextField(
          value = clientSecret,
          onValueChange = { clientSecret = it },
          label = { Text("Desktop OAuth Client Secret（選填）") },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = webApiKey,
          onValueChange = { webApiKey = it },
          label = { Text("Firebase Web API Key") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("desktop_firebase_api_key_input"),
        )
        OutlinedTextField(
          value = projectId,
          onValueChange = { projectId = it },
          label = { Text("Firebase Project ID") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = databaseId,
          onValueChange = { databaseId = it },
          label = { Text("Firestore Database ID") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            DesktopOAuthConfigInput(
              clientId = clientId.trim(),
              clientSecret = clientSecret.trim(),
              firebaseWebApiKey = webApiKey.trim(),
              firebaseProjectId = projectId.trim(),
              firestoreDatabaseId = databaseId.trim(),
            )
          )
        },
        enabled = clientId.isNotBlank() && webApiKey.isNotBlank(),
        modifier = Modifier.testTag("save_desktop_oauth_config_button"),
      ) {
        Text("儲存並套用")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("取消") }
    },
    modifier = Modifier.testTag("desktop_oauth_config_dialog"),
  )
}
