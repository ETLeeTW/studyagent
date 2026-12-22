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

data class BackupDocumentEntry(
  val documentId: String,
  val displayName: String,
  val lastModifiedMillis: Long,
)

object AutoBackupRetention {
  const val FILE_PREFIX = "study_planner_auto_backup_"
  const val FILE_SUFFIX = ".json"
  const val DEFAULT_MAX_FILES = 7

  fun fileNameForDate(dateTag: String): String = "$FILE_PREFIX$dateTag$FILE_SUFFIX"

  fun isManagedBackupFile(displayName: String): Boolean {
    return displayName.startsWith(FILE_PREFIX) && displayName.endsWith(FILE_SUFFIX)
  }

  /**
   * Finds an existing file for [targetFileName] so repeated same-day runs overwrite it instead
   * of creating duplicate "(1)", "(2)" files.
   */
  fun findExistingSameDayFile(
    entries: List<BackupDocumentEntry>,
    targetFileName: String,
  ): BackupDocumentEntry? {
    return entries
      .filter { it.displayName == targetFileName }
      .maxByOrNull { it.lastModifiedMillis }
  }

  /**
   * Returns older managed backup files to remove so at most [maxKeep] managed backups remain
   * (always keeping [keepDocumentId] if present).
   */
  fun findFilesToPrune(
    entries: List<BackupDocumentEntry>,
    keepDocumentId: String,
    maxKeep: Int = DEFAULT_MAX_FILES,
  ): List<BackupDocumentEntry> {
    val safeKeep = maxKeep.coerceAtLeast(1)
    val managed =
      entries
        .filter { isManagedBackupFile(it.displayName) }
        .sortedWith(
          compareByDescending<BackupDocumentEntry> { it.documentId == keepDocumentId }
            .thenByDescending { it.displayName }
            .thenByDescending { it.lastModifiedMillis }
        )
    return if (managed.size <= safeKeep) emptyList() else managed.drop(safeKeep)
  }
}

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
      val fileName = AutoBackupRetention.fileNameForDate(dateTag)
      val resolver = applicationContext.contentResolver
      val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
      val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)
      val existingEntries = queryBackupEntries(treeUri, treeDocId)
      val sameDayFile = AutoBackupRetention.findExistingSameDayFile(existingEntries, fileName)

      val targetUri =
        if (sameDayFile != null) {
          DocumentsContract.buildDocumentUriUsingTree(treeUri, sameDayFile.documentId)
        } else {
          DocumentsContract.createDocument(
            resolver,
            parentUri,
            "application/json",
            fileName,
          ) ?: error("無法在選定資料夾建立備份檔案")
        }

      resolver.openOutputStream(targetUri, "wt")?.use { out ->
        out.write(json.toByteArray(StandardCharsets.UTF_8))
      } ?: error("無法寫入備份檔案輸出串流")

      val targetDocId = runCatching { DocumentsContract.getDocumentId(targetUri) }.getOrDefault("")
      val refreshedEntries =
        if (sameDayFile != null) {
          existingEntries
        } else if (targetDocId.isNotBlank()) {
          existingEntries + BackupDocumentEntry(targetDocId, fileName, System.currentTimeMillis())
        } else {
          existingEntries
        }
      val toPrune = AutoBackupRetention.findFilesToPrune(refreshedEntries, keepDocumentId = targetDocId)
      var prunedCount = 0
      toPrune.forEach { oldEntry ->
        val oldUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, oldEntry.documentId)
        val deleted = runCatching { DocumentsContract.deleteDocument(resolver, oldUri) }.getOrDefault(false)
        if (deleted) prunedCount++
      }

      val now = System.currentTimeMillis()
      val summary =
        buildString {
          append(if (sameDayFile != null) "已覆蓋更新 $fileName" else "已自動備份至 $fileName")
          if (prunedCount > 0) append("，並清理 $prunedCount 份舊備份")
        }
      repository.updateLastAutoBackupInfo(
        timestampMillis = now,
        summary = summary,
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

  private fun queryBackupEntries(treeUri: Uri, treeDocId: String): List<BackupDocumentEntry> {
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
    val projection =
      arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
      )
    val result = mutableListOf<BackupDocumentEntry>()
    runCatching {
      applicationContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (cursor.moveToNext()) {
          val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
          val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: continue else continue
          val mod = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
          if (AutoBackupRetention.isManagedBackupFile(name)) {
            result.add(BackupDocumentEntry(docId, name, mod))
          }
        }
      }
    }
    return result
  }
}
