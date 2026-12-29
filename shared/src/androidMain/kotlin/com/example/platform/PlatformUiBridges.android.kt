package com.example.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
  val context = LocalContext.current
  return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

actual fun platformFullscreenDialogProperties(): DialogProperties =
  DialogProperties(
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false,
  )

@Composable
actual fun PlatformPredictiveBackHandler(
  enabled: Boolean,
  onBack: suspend (Flow<Float>) -> Unit,
) {
  PredictiveBackHandler(enabled = enabled) { progressFlow ->
    onBack(progressFlow.map { it.progress.coerceIn(0f, 1f) })
  }
}

@Composable
actual fun PlatformKeepScreenOnEffect(enabled: Boolean) {
  val view = LocalView.current
  DisposableEffect(view, enabled) {
    val previousKeepScreenOn = view.keepScreenOn
    view.keepScreenOn = enabled
    onDispose {
      view.keepScreenOn = previousKeepScreenOn
    }
  }
}

private fun queryAndroidSystemStatus(context: Context): PlatformSystemStatus {
  val hasNotifPerm =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  val isLiveApi = Build.VERSION.SDK_INT >= 36
  val canPromote =
    if (!hasNotifPerm) {
      false
    } else if (isLiveApi) {
      runCatching {
        NotificationManagerCompat.from(context).canPostPromotedNotifications()
      }.getOrDefault(false)
    } else {
      true
    }
  val hasCalendarPerm =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
      PackageManager.PERMISSION_GRANTED &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
      PackageManager.PERMISSION_GRANTED
  val notificationManager =
    context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
  val hasDnd =
    runCatching { notificationManager?.isNotificationPolicyAccessGranted == true }
      .getOrDefault(false)
  return PlatformSystemStatus(
    hasNotificationPermission = hasNotifPerm,
    canPostPromotedNotifications = canPromote,
    isLiveUpdateApiSupported = isLiveApi,
    hasCalendarPermissions = hasCalendarPerm,
    hasDndPolicyAccess = hasDnd,
  )
}

@Composable
actual fun rememberPlatformSystemController(): PlatformSystemController {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var statusState by remember(context) { mutableStateOf(queryAndroidSystemStatus(context)) }
  var pendingNotifCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
  var pendingCalendarCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }

  DisposableEffect(lifecycleOwner, context) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        statusState = queryAndroidSystemStatus(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
      statusState = queryAndroidSystemStatus(context)
      pendingNotifCallback?.invoke()
      pendingNotifCallback = null
    }

  val calendarPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
      statusState = queryAndroidSystemStatus(context)
      val granted =
        res[Manifest.permission.READ_CALENDAR] == true &&
          res[Manifest.permission.WRITE_CALENDAR] == true
      pendingCalendarCallback?.invoke(granted)
      pendingCalendarCallback = null
    }

  return remember(context) {
    object : PlatformSystemController {
      override val status: PlatformSystemStatus
        get() = statusState

      override fun refreshStatus() {
        statusState = queryAndroidSystemStatus(context)
      }

      @SuppressLint("InlinedApi")
      override fun requestNotificationPermission(onComplete: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pendingNotifCallback = onComplete
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
          refreshStatus()
          onComplete()
        }
      }

      override fun requestCalendarPermissions(onResult: (Boolean) -> Unit) {
        pendingCalendarCallback = onResult
        calendarPermissionLauncher.launch(
          arrayOf(
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
          )
        )
      }

      override fun openLiveUpdateSettings() {
        val targetIntent =
          if (Build.VERSION.SDK_INT >= 36) {
            Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
              putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
          } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
              putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
          }
        targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
          context.startActivity(targetIntent)
        } catch (_: ActivityNotFoundException) {
          val fallbackIntent =
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
              putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          runCatching { context.startActivity(fallbackIntent) }
        }
      }

      override fun openDndPolicySettings() {
        runCatching {
          context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          )
        }
      }
    }
  }
}

@Composable
actual fun rememberPlatformOpenTextFileLauncher(
  mimeTypes: Array<String>,
  onResult: (Result<String>?) -> Unit,
): () -> Unit {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri == null) {
        onResult(null)
        return@rememberLauncherForActivityResult
      }
      scope.launch {
        val readResult =
          withContext(Dispatchers.IO) {
            runCatching {
              context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).readText()
              } ?: ""
            }
          }
        onResult(readResult)
      }
    }
  return remember(launcher, mimeTypes) { { launcher.launch(mimeTypes) } }
}

@Composable
actual fun rememberPlatformSaveTextFileLauncher(
  mimeType: String,
  onResult: (Result<Unit>) -> Unit,
): (suggestedFileName: String, contentProvider: suspend () -> String) -> Unit {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var pendingContentProvider by remember { mutableStateOf<(suspend () -> String)?>(null) }
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
      val provider = pendingContentProvider
      pendingContentProvider = null
      if (uri == null || provider == null) return@rememberLauncherForActivityResult
      scope.launch {
        val writeResult =
          withContext(Dispatchers.IO) {
            runCatching {
              val content = provider()
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
                out.flush()
              } ?: error("無法開啟寫入串流")
            }
          }
        onResult(writeResult)
      }
    }
  return remember(launcher) {
    { fileName, provider ->
      pendingContentProvider = provider
      launcher.launch(fileName)
    }
  }
}

@Composable
actual fun rememberPlatformSaveBytesFileLauncher(
  mimeType: String,
  onResult: (Result<Unit>) -> Unit,
): (suggestedFileName: String, bytesProvider: suspend () -> ByteArray) -> Unit {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var pendingBytesProvider by remember { mutableStateOf<(suspend () -> ByteArray)?>(null) }
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
      val provider = pendingBytesProvider
      pendingBytesProvider = null
      if (uri == null || provider == null) return@rememberLauncherForActivityResult
      scope.launch {
        val writeResult =
          withContext(Dispatchers.IO) {
            runCatching {
              val bytes = provider()
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
              } ?: error("無法開啟寫入串流")
            }
          }
        onResult(writeResult)
      }
    }
  return remember(launcher) {
    { fileName, provider ->
      pendingBytesProvider = provider
      launcher.launch(fileName)
    }
  }
}

@Composable
actual fun rememberPlatformSelectDirectoryLauncher(
  onDirectorySelected: (String) -> Unit,
): () -> Unit {
  val context = LocalContext.current
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }
        onDirectorySelected(uri.toString())
      }
    }
  return remember(launcher) { { launcher.launch(null) } }
}

@Composable
actual fun rememberPlatformShareActions(
  onFeedback: (String) -> Unit,
): PlatformShareActions {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  return remember(context) {
    object : PlatformShareActions {
      override fun shareText(
        subject: String,
        chooserTitle: String,
        text: String,
      ) {
        val sendIntent =
          Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
          }
        val chooser =
          Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is Activity) {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          }
        runCatching { context.startActivity(chooser) }
          .onFailure { err ->
            onFeedback("無法開啟分享選單：${err.localizedMessage ?: "未知錯誤"}")
          }
      }

      override fun sharePng(
        subject: String,
        chooserTitle: String,
        fileName: String,
        cacheSubdir: String,
        pngBytesProvider: suspend () -> ByteArray,
      ) {
        scope.launch {
          val uriResult =
            withContext(Dispatchers.IO) {
              runCatching {
                val bytes = pngBytesProvider()
                val dir = File(context.cacheDir, cacheSubdir).apply { mkdirs() }
                val safeName = fileName.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_")
                val outFile = File(dir, safeName)
                FileOutputStream(outFile).use { out ->
                  out.write(bytes)
                  out.flush()
                }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
              }
            }
          uriResult.fold(
            onSuccess = { uri ->
              val sendIntent =
                Intent(Intent.ACTION_SEND).apply {
                  type = "image/png"
                  putExtra(Intent.EXTRA_STREAM, uri)
                  putExtra(Intent.EXTRA_SUBJECT, subject)
                  addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
              val chooser =
                Intent.createChooser(sendIntent, chooserTitle).apply {
                  if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  }
                }
              runCatching { context.startActivity(chooser) }
                .onFailure { err ->
                  onFeedback("無法開啟分享選單：${err.localizedMessage ?: "未知錯誤"}")
                }
            },
            onFailure = { err ->
              onFeedback("產生分享圖片失敗：${err.localizedMessage ?: "未知錯誤"}")
            },
          )
        }
      }
    }
  }
}
