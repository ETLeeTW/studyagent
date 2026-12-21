package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.StudyPlannerApplication
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object AutoBackupScheduler {
  const val UNIQUE_WORK_NAME = "study_planner_auto_backup"

  fun scheduleOrCancel(context: Context, enabled: Boolean, intervalHours: Int) {
    val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
    if (!enabled) {
      workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
      return
    }
    val safeHours = intervalHours.coerceIn(12, 168).toLong()
    val request =
      PeriodicWorkRequestBuilder<AutoBackupWorker>(safeHours, TimeUnit.HOURS).build()
    workManager.enqueueUniquePeriodicWork(
      UNIQUE_WORK_NAME,
      ExistingPeriodicWorkPolicy.UPDATE,
      request,
    )
  }
}

class AutoBackupWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? StudyPlannerApplication ?: return Result.failure()
    val repository = app.repository
    val prefs = repository.getPreferencesSnapshot()
    if (!prefs.autoBackupEnabled || prefs.autoBackupFolderUri.isBlank()) {
      return Result.success()
    }

    val treeUri = runCatching { Uri.parse(prefs.autoBackupFolderUri) }.getOrNull()
      ?: return Result.failure()

    return runCatching {
      val json = repository.exportFullBackupJson()
      val dateTag = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
      val fileName = "study_planner_auto_backup_$dateTag.json"
      val docId = DocumentsContract.getTreeDocumentId(treeUri)
      val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
      val targetUri =
        DocumentsContract.createDocument(
          applicationContext.contentResolver,
          parentUri,
          "application/json",
          fileName,
        ) ?: error("無法在選定資料夾建立備份檔案")

      applicationContext.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
        out.write(json.toByteArray(StandardCharsets.UTF_8))
      } ?: error("無法寫入備份檔案輸出串流")

      val now = System.currentTimeMillis()
      repository.updateLastAutoBackupInfo(
        timestampMillis = now,
        summary = "已自動備份至 $fileName",
      )
      Result.success()
    }.getOrElse { err ->
      repository.updateLastAutoBackupInfo(
        timestampMillis = System.currentTimeMillis(),
        summary = "自動備份失敗：${err.message ?: "請重新選擇資料夾授權"}",
      )
      Result.retry()
    }
  }
}
