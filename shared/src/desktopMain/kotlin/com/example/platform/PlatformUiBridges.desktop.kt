package com.example.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.DialogProperties
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.nio.charset.StandardCharsets
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null

actual fun platformFullscreenDialogProperties(): DialogProperties =
  DialogProperties(usePlatformDefaultWidth = false)

@Composable
actual fun PlatformPredictiveBackHandler(
  enabled: Boolean,
  onBack: suspend (Flow<Float>) -> Unit,
) = Unit

@Composable
actual fun PlatformKeepScreenOnEffect(enabled: Boolean) = Unit

@Composable
actual fun rememberPlatformSystemController(): PlatformSystemController {
  return remember {
    object : PlatformSystemController {
      override val status: PlatformSystemStatus = PlatformSystemStatus()

      override fun refreshStatus() = Unit

      override fun requestNotificationPermission(onComplete: () -> Unit) {
        onComplete()
      }

      override fun requestCalendarPermissions(onResult: (Boolean) -> Unit) {
        onResult(false)
      }

      override fun openLiveUpdateSettings() = Unit

      override fun openDndPolicySettings() = Unit
    }
  }
}

private fun showNativeOpenFileDialog(title: String, extensions: List<String>): File? {
  var chosen: File? = null
  val show = {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    if (extensions.isNotEmpty()) {
      dialog.file = extensions.joinToString(";") { "*.$it" }
    }
    dialog.isVisible = true
    val dir = dialog.directory
    val file = dialog.file
    if (dir != null && file != null) {
      chosen = File(dir, file)
    }
  }
  if (SwingUtilities.isEventDispatchThread()) {
    show()
  } else {
    SwingUtilities.invokeAndWait(show)
  }
  return chosen
}

private fun showNativeSaveFileDialog(title: String, suggestedName: String): File? {
  var chosen: File? = null
  val show = {
    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
    dialog.file = suggestedName
    dialog.isVisible = true
    val dir = dialog.directory
    val file = dialog.file
    if (dir != null && file != null) {
      chosen = File(dir, file)
    }
  }
  if (SwingUtilities.isEventDispatchThread()) {
    show()
  } else {
    SwingUtilities.invokeAndWait(show)
  }
  return chosen
}

private fun showNativeDirectoryDialog(title: String): File? {
  var chosen: File? = null
  val show = {
    val chooser = JFileChooser()
    chooser.dialogTitle = title
    chooser.fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    chooser.isAcceptAllFileFilterUsed = false
    if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
      chosen = chooser.selectedFile
    }
  }
  if (SwingUtilities.isEventDispatchThread()) {
    show()
  } else {
    SwingUtilities.invokeAndWait(show)
  }
  return chosen
}

private fun extensionsForMimeTypes(mimeTypes: Array<String>): List<String> =
  mimeTypes
    .flatMap { mime ->
      when {
        mime.contains("csv") -> listOf("csv", "txt")
        mime.contains("json") -> listOf("json")
        mime.contains("calendar") -> listOf("ics")
        mime.contains("png") -> listOf("png")
        else -> emptyList()
      }
    }
    .distinct()

@Composable
actual fun rememberPlatformOpenTextFileLauncher(
  mimeTypes: Array<String>,
  onResult: (Result<String>?) -> Unit,
): () -> Unit {
  val scope = rememberCoroutineScope()
  val extensions = remember(mimeTypes) { extensionsForMimeTypes(mimeTypes) }
  return remember(extensions) {
    {
      scope.launch {
        val selectedFile =
          withContext(Dispatchers.IO) {
            runCatching { showNativeOpenFileDialog("選擇檔案", extensions) }.getOrNull()
          }
        if (selectedFile == null) {
          onResult(null)
          return@launch
        }
        val readResult =
          withContext(Dispatchers.IO) {
            runCatching { selectedFile.readText(StandardCharsets.UTF_8) }
          }
        onResult(readResult)
      }
    }
  }
}

@Composable
actual fun rememberPlatformSaveTextFileLauncher(
  mimeType: String,
  onResult: (Result<Unit>) -> Unit,
): (suggestedFileName: String, contentProvider: suspend () -> String) -> Unit {
  val scope = rememberCoroutineScope()
  return remember {
    { suggestedName, provider ->
      scope.launch {
        val selectedFile =
          withContext(Dispatchers.IO) {
            runCatching { showNativeSaveFileDialog("儲存檔案", suggestedName) }.getOrNull()
          } ?: return@launch
        val writeResult =
          withContext(Dispatchers.IO) {
            runCatching {
              val content = provider()
              selectedFile.writeText(content, StandardCharsets.UTF_8)
            }
          }
        onResult(writeResult)
      }
    }
  }
}

@Composable
actual fun rememberPlatformSaveBytesFileLauncher(
  mimeType: String,
  onResult: (Result<Unit>) -> Unit,
): (suggestedFileName: String, bytesProvider: suspend () -> ByteArray) -> Unit {
  val scope = rememberCoroutineScope()
  return remember {
    { suggestedName, provider ->
      scope.launch {
        val selectedFile =
          withContext(Dispatchers.IO) {
            runCatching { showNativeSaveFileDialog("匯出檔案", suggestedName) }.getOrNull()
          } ?: return@launch
        val writeResult =
          withContext(Dispatchers.IO) {
            runCatching {
              val bytes = provider()
              selectedFile.writeBytes(bytes)
            }
          }
        onResult(writeResult)
      }
    }
  }
}

@Composable
actual fun rememberPlatformSelectDirectoryLauncher(
  onDirectorySelected: (String) -> Unit,
): () -> Unit {
  val scope = rememberCoroutineScope()
  return remember {
    {
      scope.launch {
        val dir =
          withContext(Dispatchers.IO) {
            runCatching { showNativeDirectoryDialog("選擇自動備份資料夾") }.getOrNull()
          }
        if (dir != null) {
          onDirectorySelected(dir.absolutePath)
        }
      }
    }
  }
}

@Composable
actual fun rememberPlatformShareActions(
  onFeedback: (String) -> Unit,
): PlatformShareActions {
  val scope = rememberCoroutineScope()
  return remember {
    object : PlatformShareActions {
      override fun shareText(
        subject: String,
        chooserTitle: String,
        text: String,
      ) {
        val result = runCatching {
          val clipboard = Toolkit.getDefaultToolkit().systemClipboard
          clipboard.setContents(StringSelection(text), null)
        }
        result
          .onSuccess { onFeedback("已複製「$subject」至系統剪貼簿") }
          .onFailure { err -> onFeedback("複製失敗：${err.localizedMessage ?: "未知錯誤"}") }
      }

      override fun sharePng(
        subject: String,
        chooserTitle: String,
        fileName: String,
        cacheSubdir: String,
        pngBytesProvider: suspend () -> ByteArray,
      ) {
        scope.launch {
          val res =
            withContext(Dispatchers.IO) {
              runCatching {
                val bytes = pngBytesProvider()
                val safeName = fileName.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_")
                val dir = File(System.getProperty("java.io.tmpdir"), "studyplanner_$cacheSubdir").apply {
                  mkdirs()
                }
                val file = File(dir, safeName)
                file.writeBytes(bytes)
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                  Desktop.getDesktop().open(file)
                  "已匯出並開啟圖片：${file.absolutePath}"
                } else {
                  "已匯出圖片至：${file.absolutePath}"
                }
              }
            }
          res
            .onSuccess { msg -> onFeedback(msg) }
            .onFailure { err -> onFeedback("產生圖片失敗：${err.localizedMessage ?: "未知錯誤"}") }
        }
      }
    }
  }
}
