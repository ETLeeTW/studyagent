package com.example.data.cloud

import com.example.data.local.CourseScheduleEntity
import com.example.data.local.DistractionLogEntity
import com.example.data.local.PomodoroSessionEntity
import com.example.data.local.StudyDatabase
import com.example.data.local.StudyTaskEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.local.SyncConstants
import com.example.data.local.TaskCategoryEntity
import com.example.data.local.TaskTemplateEntity
import com.example.data.preferences.SyncPreferencesRepository
import com.example.platform.PlatformStudyHooks
import com.example.platform.NoOpPlatformStudyHooks
import com.example.platform.platformCurrentTimeMillis
import com.example.platform.platformRandomUuid
import com.example.ui.pomodoro.PomodoroControllerContract
import com.example.ui.pomodoro.RemotePomodoroSyncState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class CloudSyncEngine(
  private val database: StudyDatabase,
  private val preferencesRepository: SyncPreferencesRepository,
  val client: CloudSyncClient,
  private val defaultDeviceName: String,
  private val pomodoroController: PomodoroControllerContract? = null,
  private val platformHooks: PlatformStudyHooks = NoOpPlatformStudyHooks,
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
  private val taskDao = database.studyTaskDao()
  private val categoryDao = database.taskCategoryDao()
  private val templateDao = database.taskTemplateDao()
  private val courseDao = database.courseScheduleDao()
  private val sessionDao = database.pomodoroSessionDao()
  private val distractionDao = database.distractionLogDao()
  private val conflictDao = database.syncConflictDao()

  private val syncMutex = Mutex()
  private val knownCloudExists = mutableSetOf<String>()
  private var cachedDeviceId: String = ""

  private val _uiState =
    MutableStateFlow(
      CloudSyncUiSnapshot(
        authState = client.authState.value,
        deviceName = defaultDeviceName,
        supportsDesktopOAuthConfig = client.supportsDesktopOAuthConfig,
        desktopOAuthConfigured = client.desktopOAuthConfigured,
        desktopOAuthConfigHint = client.desktopOAuthConfigHint,
      )
    )
  val uiState: StateFlow<CloudSyncUiSnapshot> = _uiState.asStateFlow()

  private var activeUserId: String? = null
  private var realtimeJob: Job? = null
  private var pushDebounceJob: Job? = null
  private var settingsDebounceJob: Job? = null
  private var pomodoroDebounceJob: Job? = null
  private var started = false

  fun start() {
    if (started) return
    started = true

    scope.launch {
      cachedDeviceId =
        preferencesRepository.getOrCreateCloudDeviceId(
          defaultPrefix = defaultDeviceName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "device" },
          generatedUuid = platformRandomUuid(),
        )
      val meta = preferencesRepository.getCloudMeta()
      _uiState.update {
        it.copy(
          lastSyncedAtMillis = meta.lastSyncedAtMillis,
          deviceName = meta.deviceName.ifBlank { defaultDeviceName },
        )
      }
    }

    scope.launch {
      conflictDao.observeAll().collectLatest { conflicts ->
        _uiState.update { current ->
          val nextStatus =
            when {
              conflicts.isNotEmpty() -> CloudConnectionStatus.CONFLICT
              current.connectionStatus == CloudConnectionStatus.CONFLICT ->
                if (client.isNetworkLikelyAvailable()) CloudConnectionStatus.SYNCED else CloudConnectionStatus.OFFLINE
              else -> current.connectionStatus
            }
          current.copy(unresolvedConflicts = conflicts, connectionStatus = nextStatus)
        }
      }
    }

    scope.launch {
      client.authState.collectLatest { auth ->
        _uiState.update {
          it.copy(
            authState = auth,
            desktopOAuthConfigured = client.desktopOAuthConfigured,
            desktopOAuthConfigHint = client.desktopOAuthConfigHint,
          )
        }
        when (auth) {
          is CloudAuthState.Authenticated -> {
            if (activeUserId != auth.user.uid) {
              activeUserId = auth.user.uid
              onUserAuthenticated(auth.user.uid)
            }
          }
          is CloudAuthState.SignedOut, is CloudAuthState.Error -> {
            if (activeUserId != null) {
              realtimeJob?.cancel()
              realtimeJob = null
              activeUserId = null
              knownCloudExists.clear()
            }
          }
          else -> Unit
        }
      }
    }

    pomodoroController?.setOnRemoteSyncListener { remote ->
      onLocalPomodoroChanged(remote)
    }

    scope.launch {
      client.attemptSilentSignIn()
    }
  }

  fun onLocalDataMutated() {
    val uid = activeUserId ?: return
    pushDebounceJob?.cancel()
    pushDebounceJob =
      scope.launch {
        delay(350L)
        pushDirtyDocuments(uid)
      }
  }

  fun onLocalSettingsMutated() {
    val uid = activeUserId ?: return
    settingsDebounceJob?.cancel()
    settingsDebounceJob =
      scope.launch {
        delay(450L)
        pushDirtySettings(uid)
      }
  }

  private fun onLocalPomodoroChanged(remote: RemotePomodoroSyncState) {
    val uid = activeUserId ?: return
    pomodoroDebounceJob?.cancel()
    pomodoroDebounceJob =
      scope.launch {
        delay(250L)
        publishActivePomodoro(uid, remote)
      }
  }

  fun notifyAppForegroundChanged(isForeground: Boolean) {
    client.notifyAppForegroundChanged(isForeground)
    if (isForeground && activeUserId != null) {
      scope.launch { syncNow() }
    }
  }

  suspend fun signInWithGoogle(): Result<CloudAuthUser> = client.signInWithGoogle()

  fun cancelInteractiveSignIn() = client.cancelInteractiveSignIn()

  suspend fun saveDesktopOAuthConfig(config: DesktopOAuthConfigInput): Result<Unit> {
    val res = client.saveDesktopOAuthConfig(config)
    _uiState.update {
      it.copy(
        desktopOAuthConfigured = client.desktopOAuthConfigured,
        desktopOAuthConfigHint = client.desktopOAuthConfigHint,
      )
    }
    return res
  }

  suspend fun getPendingUploadCount(): Int {
    val meta = preferencesRepository.getCloudMeta()
    val dirtyEntities =
      categoryDao.getDirty().size +
        templateDao.getDirty().size +
        taskDao.getDirty().size +
        courseDao.getDirty().size +
        sessionDao.getDirty().size +
        distractionDao.getDirty().size
    val dirtySettings = if (meta.settingsDirty) 1 else 0
    return dirtyEntities + dirtySettings
  }

  suspend fun signOut() {
    withContext(NonCancellable) {
      realtimeJob?.cancel()
      realtimeJob = null
      pushDebounceJob?.cancel()
      settingsDebounceJob?.cancel()
      pomodoroDebounceJob?.cancel()
      activeUserId = null
      knownCloudExists.clear()
      client.signOut()
      _uiState.update {
        it.copy(
          authState = CloudAuthState.SignedOut,
          connectionStatus = CloudConnectionStatus.IDLE,
          isInitialMergeDone = false,
          statusMessage = null,
          lastErrorMessage = null,
        )
      }
    }
  }

  suspend fun syncNow() {
    val uid = activeUserId ?: return
    client.requestImmediatePull()
    if (!client.isNetworkLikelyAvailable()) {
      val pending = getPendingUploadCount()
      _uiState.update {
        it.copy(
          connectionStatus = CloudConnectionStatus.OFFLINE,
          pendingUploadCount = pending,
          statusMessage = "目前離線，有 $pending 筆待上傳變更",
        )
      }
      return
    }
    syncMutex.withLock {
      _uiState.update { it.copy(connectionStatus = CloudConnectionStatus.SYNCING, lastErrorMessage = null) }
      try {
        pushDirtyDocumentsLocked(uid)
        pushDirtySettingsLocked(uid)
        val fetched = client.fetchAllUserDocuments(uid)
        fetched
          .onSuccess { docsByType ->
            applyRemoteSnapshotMap(uid, docsByType, isInitialMerge = false)
            markSyncedNow()
          }
          .onFailure { e ->
            if (e is CancellationException) throw e
            handleSyncError(e)
          }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleSyncError(e)
      }
    }
  }

  private fun onUserAuthenticated(uid: String) {
    realtimeJob?.cancel()
    scope.launch {
      if (cachedDeviceId.isBlank()) {
        cachedDeviceId =
          preferencesRepository.getOrCreateCloudDeviceId(
            defaultPrefix = defaultDeviceName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "device" },
            generatedUuid = platformRandomUuid(),
          )
      }
      val previousUid = preferencesRepository.getCloudMeta().lastUserId
      if (previousUid != null && previousUid.isNotBlank() && previousUid != uid) {
        // Switching accounts: clear prior conflict records so they don't bleed across accounts.
        conflictDao.deleteAll()
      }
      preferencesRepository.setCloudLastUserId(uid)

      syncMutex.withLock {
        _uiState.update {
          it.copy(
            connectionStatus = CloudConnectionStatus.MERGING,
            statusMessage = "正在合併本機與雲端資料…",
            lastErrorMessage = null,
            isInitialMergeDone = false,
          )
        }
        try {
          performInitialMergeLocked(uid)
          _uiState.update { it.copy(isInitialMergeDone = true) }
          markSyncedNow()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          _uiState.update { it.copy(isInitialMergeDone = true) }
          handleSyncError(e)
        }
      }

      startRealtimeListener(uid)
    }
  }

  private fun startRealtimeListener(uid: String) {
    realtimeJob?.cancel()
    realtimeJob =
      scope.launch {
        try {
          client.observeRealtimeDocuments(uid).collect { batch ->
            syncMutex.withLock {
              try {
                if (!batch.isFromCache) {
                  applyRealtimeBatchLocked(uid, batch)
                  if (conflictDao.getAll().isEmpty()) {
                    markSyncedNow()
                  }
                }
              } catch (e: CancellationException) {
                throw e
              } catch (e: Exception) {
                if (e.cause is CancellationException) throw e.cause as CancellationException
                handleSyncError(e)
              }
            }
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          if (e.cause is CancellationException) throw e.cause as CancellationException
          handleSyncError(e)
        }
      }
  }

  private suspend fun ensureDeviceMeta(): Pair<String, String> {
    if (cachedDeviceId.isBlank()) {
      cachedDeviceId =
        preferencesRepository.getOrCreateCloudDeviceId(
          defaultPrefix = defaultDeviceName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(24).ifBlank { "device" },
          generatedUuid = platformRandomUuid(),
        )
    }
    val name = preferencesRepository.getCloudMeta().deviceName.ifBlank { defaultDeviceName }
    return cachedDeviceId to name
  }

  private fun docKey(type: CloudEntityType, syncId: String): String = "${type.name}:$syncId"

  // ---- Initial Merge (first sign-in or app launch) ----

  private suspend fun performInitialMergeLocked(uid: String) {
    categoryDao.ensureDefaultCategoriesSeeded()
    templateDao.ensureBuiltInTemplatesSeeded()

    val fetchResult = client.fetchAllUserDocuments(uid)
    val remoteByType =
      fetchResult.getOrElse { err ->
        if (err is CancellationException) throw err
        throw err
      }

    // Track which docs already exist on cloud so upserts pick create vs update properly
    knownCloudExists.clear()
    remoteByType.forEach { (type, docs) ->
      docs.forEach { doc ->
        if (doc.exists) knownCloudExists.add(docKey(type, doc.syncId))
      }
    }

    // 1. Align categories first so foreign categoryKey references resolve properly
    mergeCategories(uid, remoteByType[CloudEntityType.CATEGORY].orEmpty(), isInitialMerge = true)
    // 2. Templates
    mergeTemplates(uid, remoteByType[CloudEntityType.TEMPLATE].orEmpty(), isInitialMerge = true)
    // 3. Tasks (before sessions/distractions so taskSyncId -> taskId maps cleanly)
    mergeTasks(uid, remoteByType[CloudEntityType.TASK].orEmpty(), isInitialMerge = true)
    // 4. Courses
    mergeCourses(uid, remoteByType[CloudEntityType.COURSE].orEmpty(), isInitialMerge = true)
    // 5. Pomodoro sessions
    mergeSessions(uid, remoteByType[CloudEntityType.POMODORO_SESSION].orEmpty(), isInitialMerge = true)
    // 6. Distraction logs
    mergeDistractions(uid, remoteByType[CloudEntityType.DISTRACTION_LOG].orEmpty(), isInitialMerge = true)
    // 7. Settings
    mergeSettings(uid, remoteByType[CloudEntityType.SETTINGS]?.firstOrNull(), isInitialMerge = true)
    // 8. Active Pomodoro state (newer timestamp wins; never conflicts)
    mergeActivePomodoro(uid, remoteByType[CloudEntityType.ACTIVE_POMODORO]?.firstOrNull())

    platformHooks.rescheduleAllTaskReminders(taskDao.getActiveTasksOnce())
    platformHooks.requestTasksWidgetUpdate()
    platformHooks.requestTimetableWidgetUpdate()
  }

  private suspend fun applyRemoteSnapshotMap(
    uid: String,
    remoteByType: Map<CloudEntityType, List<CloudDocument>>,
    isInitialMerge: Boolean,
  ) {
    remoteByType.forEach { (type, docs) ->
      docs.forEach { if (it.exists) knownCloudExists.add(docKey(type, it.syncId)) }
    }
    mergeCategories(uid, remoteByType[CloudEntityType.CATEGORY].orEmpty(), isInitialMerge)
    mergeTemplates(uid, remoteByType[CloudEntityType.TEMPLATE].orEmpty(), isInitialMerge)
    mergeTasks(uid, remoteByType[CloudEntityType.TASK].orEmpty(), isInitialMerge)
    mergeCourses(uid, remoteByType[CloudEntityType.COURSE].orEmpty(), isInitialMerge)
    mergeSessions(uid, remoteByType[CloudEntityType.POMODORO_SESSION].orEmpty(), isInitialMerge)
    mergeDistractions(uid, remoteByType[CloudEntityType.DISTRACTION_LOG].orEmpty(), isInitialMerge)
    remoteByType[CloudEntityType.SETTINGS]?.firstOrNull()?.let {
      mergeSettings(uid, it, isInitialMerge)
    }
    remoteByType[CloudEntityType.ACTIVE_POMODORO]?.firstOrNull()?.let {
      mergeActivePomodoro(uid, it)
    }
  }

  private suspend fun applyRealtimeBatchLocked(uid: String, batch: CloudRealtimeBatch) {
    batch.documents.forEach { doc ->
      if (doc.exists) knownCloudExists.add(docKey(batch.entityType, doc.syncId))
    }
    when (batch.entityType) {
      CloudEntityType.CATEGORY -> mergeCategories(uid, batch.documents, isInitialMerge = false)
      CloudEntityType.TEMPLATE -> mergeTemplates(uid, batch.documents, isInitialMerge = false)
      CloudEntityType.TASK -> {
        mergeTasks(uid, batch.documents, isInitialMerge = false)
        platformHooks.rescheduleAllTaskReminders(taskDao.getActiveTasksOnce())
        platformHooks.requestTasksWidgetUpdate()
      }
      CloudEntityType.COURSE -> {
        mergeCourses(uid, batch.documents, isInitialMerge = false)
        platformHooks.requestTimetableWidgetUpdate()
      }
      CloudEntityType.POMODORO_SESSION -> {
        mergeSessions(uid, batch.documents, isInitialMerge = false)
        platformHooks.requestTasksWidgetUpdate()
      }
      CloudEntityType.DISTRACTION_LOG -> mergeDistractions(uid, batch.documents, isInitialMerge = false)
      CloudEntityType.SETTINGS -> mergeSettings(uid, batch.documents.firstOrNull(), isInitialMerge = false)
      CloudEntityType.ACTIVE_POMODORO -> mergeActivePomodoro(uid, batch.documents.firstOrNull())
    }
  }

  private suspend fun mergeCategories(uid: String, remoteDocs: List<CloudDocument>, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val locals = categoryDao.getAllIncludingDeleted().toMutableList()
    val localBySyncId = locals.associateBy { it.syncId }.toMutableMap()
    val localByKey = locals.associateBy { it.categoryKey }.toMutableMap()
    val seenRemote = mutableSetOf<String>()

    for (doc in remoteDocs) {
      seenRemote.add(doc.syncId)
      val remoteEntity = CloudEntityMapper.mapToCategory(doc)
      val local = localBySyncId[doc.syncId] ?: localByKey[remoteEntity.categoryKey]
      val remoteHash = CloudEntityMapper.hashCategory(remoteEntity)

      if (local == null) {
        categoryDao.upsert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
      } else {
        // Align deterministic syncId on matching default categoryKey
        val alignedLocal = if (local.syncId != doc.syncId) local.copy(syncId = doc.syncId) else local
        val localHash = CloudEntityMapper.hashCategory(alignedLocal)
        if (localHash == remoteHash) {
          val clean = alignedLocal.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = remoteHash)
          categoryDao.upsert(clean)
          conflictDao.deleteByKey(CloudEntityType.CATEGORY.name, doc.syncId)
        } else if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN || remoteHash == alignedLocal.lastCloudSyncedHash) {
          if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN) {
            categoryDao.upsert(remoteEntity.copy(id = alignedLocal.id, syncId = doc.syncId, lastCloudSyncedHash = remoteHash))
            conflictDao.deleteByKey(CloudEntityType.CATEGORY.name, doc.syncId)
          }
        } else {
          val localWithDevice = alignedLocal.copy(lastUpdatedByDevice = alignedLocal.lastUpdatedByDevice.ifBlank { deviceName })
          conflictDao.upsert(
            SyncConflictEntity(
              entityType = CloudEntityType.CATEGORY.name,
              syncId = doc.syncId,
              displayTitle = alignedLocal.name.ifBlank { remoteEntity.name },
              localJson = CloudEntityMapper.categoryToJson(localWithDevice),
              remoteJson = CloudEntityMapper.categoryToJson(remoteEntity),
              diffSummary = CloudEntityMapper.diffCategory(localWithDevice, remoteEntity),
              localUpdatedAtMillis = alignedLocal.updatedAtMillis,
              remoteUpdatedAtMillis = remoteEntity.updatedAtMillis,
              localDeviceName = localWithDevice.lastUpdatedByDevice,
              remoteDeviceName = remoteEntity.lastUpdatedByDevice,
              isLocalDeleted = alignedLocal.isDeleted,
              isRemoteDeleted = remoteEntity.isDeleted,
              canKeepBoth = false,
            )
          )
        }
      }
    }

    if (isInitialMerge) {
      for (local in categoryDao.getAllIncludingDeleted()) {
        if (local.syncId !in seenRemote && !local.isDeleted) {
          val payload = CloudEntityMapper.categoryToMap(local, uid, deviceId, deviceName)
          val ok = upsertTracked(uid, CloudEntityType.CATEGORY, local.syncId, payload)
          if (ok) {
            categoryDao.upsert(
              local.copy(
                syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
                lastCloudSyncedHash = CloudEntityMapper.hashCategory(local),
                lastUpdatedByDevice = deviceName,
              )
            )
          }
        }
      }
    }
  }

  private suspend fun mergeTemplates(uid: String, remoteDocs: List<CloudDocument>, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val locals = templateDao.getAllIncludingDeleted()
    val localBySyncId = locals.associateBy { it.syncId }
    val localBySemantic = locals.associateBy { CloudEntityMapper.semanticTemplateKey(it) }
    val seenRemote = mutableSetOf<String>()

    for (doc in remoteDocs) {
      seenRemote.add(doc.syncId)
      val remoteEntity = CloudEntityMapper.mapToTemplate(doc)
      val local = localBySyncId[doc.syncId] ?: localBySemantic[CloudEntityMapper.semanticTemplateKey(remoteEntity)]
      val remoteHash = CloudEntityMapper.hashTemplate(remoteEntity)

      if (local == null) {
        templateDao.insert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
      } else {
        val alignedLocal = if (local.syncId != doc.syncId) local.copy(syncId = doc.syncId) else local
        val localHash = CloudEntityMapper.hashTemplate(alignedLocal)
        if (localHash == remoteHash) {
          templateDao.insert(alignedLocal.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.TEMPLATE.name, doc.syncId)
        } else if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN) {
          templateDao.insert(remoteEntity.copy(id = alignedLocal.id, syncId = doc.syncId, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.TEMPLATE.name, doc.syncId)
        } else if (remoteHash != alignedLocal.lastCloudSyncedHash) {
          val localWithDevice = alignedLocal.copy(lastUpdatedByDevice = alignedLocal.lastUpdatedByDevice.ifBlank { deviceName })
          conflictDao.upsert(
            SyncConflictEntity(
              entityType = CloudEntityType.TEMPLATE.name,
              syncId = doc.syncId,
              displayTitle = alignedLocal.name.ifBlank { remoteEntity.name },
              localJson = CloudEntityMapper.templateToJson(localWithDevice),
              remoteJson = CloudEntityMapper.templateToJson(remoteEntity),
              diffSummary = CloudEntityMapper.diffTemplate(localWithDevice, remoteEntity),
              localUpdatedAtMillis = alignedLocal.updatedAtMillis,
              remoteUpdatedAtMillis = remoteEntity.updatedAtMillis,
              localDeviceName = localWithDevice.lastUpdatedByDevice,
              remoteDeviceName = remoteEntity.lastUpdatedByDevice,
              isLocalDeleted = alignedLocal.isDeleted,
              isRemoteDeleted = remoteEntity.isDeleted,
              canKeepBoth = !alignedLocal.isBuiltIn && !remoteEntity.isBuiltIn,
            )
          )
        }
      }
    }

    if (isInitialMerge) {
      for (local in templateDao.getAllIncludingDeleted()) {
        if (local.syncId !in seenRemote && !local.isDeleted) {
          val payload = CloudEntityMapper.templateToMap(local, uid, deviceId, deviceName)
          if (upsertTracked(uid, CloudEntityType.TEMPLATE, local.syncId, payload)) {
            templateDao.insert(
              local.copy(
                syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
                lastCloudSyncedHash = CloudEntityMapper.hashTemplate(local),
                lastUpdatedByDevice = deviceName,
              )
            )
          }
        }
      }
    }
  }

  private suspend fun mergeTasks(uid: String, remoteDocs: List<CloudDocument>, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val locals = taskDao.getAllTasksIncludingDeleted()
    val localBySyncId = locals.associateBy { it.syncId }
    val localUnsyncedBySemantic =
      locals.filter { it.lastCloudSyncedHash == null && !it.isDeleted }
        .associateBy { CloudEntityMapper.semanticTaskKey(it) }
    val seenRemote = mutableSetOf<String>()

    for (doc in remoteDocs) {
      seenRemote.add(doc.syncId)
      val remoteEntity = CloudEntityMapper.mapToTask(doc)
      val local = localBySyncId[doc.syncId]
        ?: if (isInitialMerge) localUnsyncedBySemantic[CloudEntityMapper.semanticTaskKey(remoteEntity)] else null
      val remoteHash = CloudEntityMapper.hashTask(remoteEntity)

      if (local == null) {
        if (!remoteEntity.isDeleted) {
          taskDao.insert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
        } else {
          // Keep soft tombstone so local never accidentally resurrects a deleted cloud item
          taskDao.insert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
        }
      } else {
        val alignedLocal = if (local.syncId != doc.syncId) local.copy(syncId = doc.syncId) else local
        val localHash = CloudEntityMapper.hashTask(alignedLocal)
        if (localHash == remoteHash) {
          taskDao.insert(alignedLocal.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.TASK.name, doc.syncId)
        } else if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN) {
          taskDao.insert(remoteEntity.copy(id = alignedLocal.id, syncId = doc.syncId, calendarEventId = alignedLocal.calendarEventId, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.TASK.name, doc.syncId)
        } else if (remoteHash != alignedLocal.lastCloudSyncedHash) {
          val localWithDevice = alignedLocal.copy(lastUpdatedByDevice = alignedLocal.lastUpdatedByDevice.ifBlank { deviceName })
          conflictDao.upsert(
            SyncConflictEntity(
              entityType = CloudEntityType.TASK.name,
              syncId = doc.syncId,
              displayTitle = alignedLocal.title.ifBlank { remoteEntity.title },
              localJson = CloudEntityMapper.taskToJson(localWithDevice),
              remoteJson = CloudEntityMapper.taskToJson(remoteEntity),
              diffSummary = CloudEntityMapper.diffTask(localWithDevice, remoteEntity),
              localUpdatedAtMillis = alignedLocal.updatedAtMillis,
              remoteUpdatedAtMillis = remoteEntity.updatedAtMillis,
              localDeviceName = localWithDevice.lastUpdatedByDevice,
              remoteDeviceName = remoteEntity.lastUpdatedByDevice,
              isLocalDeleted = alignedLocal.isDeleted,
              isRemoteDeleted = remoteEntity.isDeleted,
              canKeepBoth = true,
            )
          )
        }
      }
    }

    if (isInitialMerge) {
      for (local in taskDao.getAllTasksIncludingDeleted()) {
        if (local.syncId !in seenRemote && (!local.isDeleted || local.syncDirtyState == SyncConstants.SYNC_STATE_DIRTY)) {
          val payload = CloudEntityMapper.taskToMap(local, uid, deviceId, deviceName)
          if (upsertTracked(uid, CloudEntityType.TASK, local.syncId, payload)) {
            taskDao.insert(
              local.copy(
                syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
                lastCloudSyncedHash = CloudEntityMapper.hashTask(local),
                lastUpdatedByDevice = deviceName,
              )
            )
          }
        }
      }
    }
  }

  private suspend fun mergeCourses(uid: String, remoteDocs: List<CloudDocument>, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val locals = courseDao.getAllIncludingDeleted()
    val localBySyncId = locals.associateBy { it.syncId }
    val localUnsyncedBySemantic =
      locals.filter { it.lastCloudSyncedHash == null && !it.isDeleted }
        .associateBy { CloudEntityMapper.semanticCourseKey(it) }
    val seenRemote = mutableSetOf<String>()

    for (doc in remoteDocs) {
      seenRemote.add(doc.syncId)
      val remoteEntity = CloudEntityMapper.mapToCourse(doc)
      val local = localBySyncId[doc.syncId]
        ?: if (isInitialMerge) localUnsyncedBySemantic[CloudEntityMapper.semanticCourseKey(remoteEntity)] else null
      val remoteHash = CloudEntityMapper.hashCourse(remoteEntity)

      if (local == null) {
        courseDao.insert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
        if (!remoteEntity.isDeleted) {
          preferencesRepository.addSavedSemester(remoteEntity.semester)
        }
      } else {
        val alignedLocal = if (local.syncId != doc.syncId) local.copy(syncId = doc.syncId) else local
        val localHash = CloudEntityMapper.hashCourse(alignedLocal)
        if (localHash == remoteHash) {
          courseDao.insert(alignedLocal.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.COURSE.name, doc.syncId)
        } else if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN) {
          courseDao.insert(remoteEntity.copy(id = alignedLocal.id, syncId = doc.syncId, lastCloudSyncedHash = remoteHash))
          if (!remoteEntity.isDeleted) {
            preferencesRepository.addSavedSemester(remoteEntity.semester)
          }
          conflictDao.deleteByKey(CloudEntityType.COURSE.name, doc.syncId)
        } else if (remoteHash != alignedLocal.lastCloudSyncedHash) {
          val localWithDevice = alignedLocal.copy(lastUpdatedByDevice = alignedLocal.lastUpdatedByDevice.ifBlank { deviceName })
          conflictDao.upsert(
            SyncConflictEntity(
              entityType = CloudEntityType.COURSE.name,
              syncId = doc.syncId,
              displayTitle = "${alignedLocal.semester} ${alignedLocal.courseName}",
              localJson = CloudEntityMapper.courseToJson(localWithDevice),
              remoteJson = CloudEntityMapper.courseToJson(remoteEntity),
              diffSummary = CloudEntityMapper.diffCourse(localWithDevice, remoteEntity),
              localUpdatedAtMillis = alignedLocal.updatedAtMillis,
              remoteUpdatedAtMillis = remoteEntity.updatedAtMillis,
              localDeviceName = localWithDevice.lastUpdatedByDevice,
              remoteDeviceName = remoteEntity.lastUpdatedByDevice,
              isLocalDeleted = alignedLocal.isDeleted,
              isRemoteDeleted = remoteEntity.isDeleted,
              canKeepBoth = true,
            )
          )
        }
      }
    }

    if (isInitialMerge) {
      for (local in courseDao.getAllIncludingDeleted()) {
        if (local.syncId !in seenRemote && (!local.isDeleted || local.syncDirtyState == SyncConstants.SYNC_STATE_DIRTY)) {
          val payload = CloudEntityMapper.courseToMap(local, uid, deviceId, deviceName)
          if (upsertTracked(uid, CloudEntityType.COURSE, local.syncId, payload)) {
            courseDao.insert(
              local.copy(
                syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
                lastCloudSyncedHash = CloudEntityMapper.hashCourse(local),
                lastUpdatedByDevice = deviceName,
              )
            )
          }
        }
      }
    }
  }

  private suspend fun mergeSessions(uid: String, remoteDocs: List<CloudDocument>, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val locals = sessionDao.getAllIncludingDeleted()
    val localBySyncId = locals.associateBy { it.syncId }
    val localUnsyncedBySemantic =
      locals.filter { it.lastCloudSyncedHash == null && !it.isDeleted }
        .associateBy { CloudEntityMapper.semanticSessionKey(it) }
    val taskIdBySyncId = taskDao.getAllTasksIncludingDeleted().associate { it.syncId to it.id }
    val seenRemote = mutableSetOf<String>()

    for (doc in remoteDocs) {
      seenRemote.add(doc.syncId)
      val taskSyncId = doc.data["taskSyncId"] as? String
      val resolvedTaskId = taskSyncId?.let { taskIdBySyncId[it] }
      val remoteEntity = CloudEntityMapper.mapToSession(doc, resolvedTaskId = resolvedTaskId)
      val local = localBySyncId[doc.syncId]
        ?: if (isInitialMerge) localUnsyncedBySemantic[CloudEntityMapper.semanticSessionKey(remoteEntity)] else null
      val remoteHash = CloudEntityMapper.hashSession(remoteEntity)

      if (local == null) {
        sessionDao.insert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
      } else {
        val alignedLocal = if (local.syncId != doc.syncId) local.copy(syncId = doc.syncId) else local
        val localHash = CloudEntityMapper.hashSession(alignedLocal)
        if (localHash == remoteHash) {
          sessionDao.insert(alignedLocal.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = remoteHash, taskId = resolvedTaskId ?: alignedLocal.taskId))
          conflictDao.deleteByKey(CloudEntityType.POMODORO_SESSION.name, doc.syncId)
        } else if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN) {
          sessionDao.insert(remoteEntity.copy(id = alignedLocal.id, syncId = doc.syncId, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.POMODORO_SESSION.name, doc.syncId)
        } else if (remoteHash != alignedLocal.lastCloudSyncedHash) {
          val localWithDevice = alignedLocal.copy(lastUpdatedByDevice = alignedLocal.lastUpdatedByDevice.ifBlank { deviceName })
          conflictDao.upsert(
            SyncConflictEntity(
              entityType = CloudEntityType.POMODORO_SESSION.name,
              syncId = doc.syncId,
              displayTitle = "${alignedLocal.dateKey} ${alignedLocal.mode.label} (${alignedLocal.durationMinutes}分)",
              localJson = CloudEntityMapper.sessionToJson(localWithDevice),
              remoteJson = CloudEntityMapper.sessionToJson(remoteEntity),
              diffSummary = CloudEntityMapper.diffSession(localWithDevice, remoteEntity),
              localUpdatedAtMillis = alignedLocal.updatedAtMillis,
              remoteUpdatedAtMillis = remoteEntity.updatedAtMillis,
              localDeviceName = localWithDevice.lastUpdatedByDevice,
              remoteDeviceName = remoteEntity.lastUpdatedByDevice,
              isLocalDeleted = alignedLocal.isDeleted,
              isRemoteDeleted = remoteEntity.isDeleted,
              canKeepBoth = true,
            )
          )
        }
      }
    }

    if (isInitialMerge) {
      for (local in sessionDao.getAllIncludingDeleted()) {
        if (local.syncId !in seenRemote && (!local.isDeleted || local.syncDirtyState == SyncConstants.SYNC_STATE_DIRTY)) {
          val payload = CloudEntityMapper.sessionToMap(local, uid, deviceId, deviceName)
          if (upsertTracked(uid, CloudEntityType.POMODORO_SESSION, local.syncId, payload)) {
            sessionDao.insert(
              local.copy(
                syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
                lastCloudSyncedHash = CloudEntityMapper.hashSession(local),
                lastUpdatedByDevice = deviceName,
              )
            )
          }
        }
      }
    }
  }

  private suspend fun mergeDistractions(uid: String, remoteDocs: List<CloudDocument>, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val locals = distractionDao.getAllIncludingDeleted()
    val localBySyncId = locals.associateBy { it.syncId }
    val localUnsyncedBySemantic =
      locals.filter { it.lastCloudSyncedHash == null && !it.isDeleted }
        .associateBy { CloudEntityMapper.semanticDistractionKey(it) }
    val taskIdBySyncId = taskDao.getAllTasksIncludingDeleted().associate { it.syncId to it.id }
    val seenRemote = mutableSetOf<String>()

    for (doc in remoteDocs) {
      seenRemote.add(doc.syncId)
      val taskSyncId = doc.data["taskSyncId"] as? String
      val resolvedTaskId = taskSyncId?.let { taskIdBySyncId[it] }
      val remoteEntity = CloudEntityMapper.mapToDistraction(doc, resolvedTaskId = resolvedTaskId)
      val local = localBySyncId[doc.syncId]
        ?: if (isInitialMerge) localUnsyncedBySemantic[CloudEntityMapper.semanticDistractionKey(remoteEntity)] else null
      val remoteHash = CloudEntityMapper.hashDistraction(remoteEntity)

      if (local == null) {
        distractionDao.insert(remoteEntity.copy(id = 0L, lastCloudSyncedHash = remoteHash))
      } else {
        val alignedLocal = if (local.syncId != doc.syncId) local.copy(syncId = doc.syncId) else local
        val localHash = CloudEntityMapper.hashDistraction(alignedLocal)
        if (localHash == remoteHash) {
          distractionDao.insert(alignedLocal.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = remoteHash, taskId = resolvedTaskId ?: alignedLocal.taskId))
          conflictDao.deleteByKey(CloudEntityType.DISTRACTION_LOG.name, doc.syncId)
        } else if (alignedLocal.syncDirtyState == SyncConstants.SYNC_STATE_CLEAN) {
          distractionDao.insert(remoteEntity.copy(id = alignedLocal.id, syncId = doc.syncId, lastCloudSyncedHash = remoteHash))
          conflictDao.deleteByKey(CloudEntityType.DISTRACTION_LOG.name, doc.syncId)
        } else if (remoteHash != alignedLocal.lastCloudSyncedHash) {
          val localWithDevice = alignedLocal.copy(lastUpdatedByDevice = alignedLocal.lastUpdatedByDevice.ifBlank { deviceName })
          conflictDao.upsert(
            SyncConflictEntity(
              entityType = CloudEntityType.DISTRACTION_LOG.name,
              syncId = doc.syncId,
              displayTitle = "${alignedLocal.dateKey} 分心紀錄 (${alignedLocal.reason.label})",
              localJson = CloudEntityMapper.distractionToJson(localWithDevice),
              remoteJson = CloudEntityMapper.distractionToJson(remoteEntity),
              diffSummary = CloudEntityMapper.diffDistraction(localWithDevice, remoteEntity),
              localUpdatedAtMillis = alignedLocal.updatedAtMillis,
              remoteUpdatedAtMillis = remoteEntity.updatedAtMillis,
              localDeviceName = localWithDevice.lastUpdatedByDevice,
              remoteDeviceName = remoteEntity.lastUpdatedByDevice,
              isLocalDeleted = alignedLocal.isDeleted,
              isRemoteDeleted = remoteEntity.isDeleted,
              canKeepBoth = true,
            )
          )
        }
      }
    }

    if (isInitialMerge) {
      for (local in distractionDao.getAllIncludingDeleted()) {
        if (local.syncId !in seenRemote && (!local.isDeleted || local.syncDirtyState == SyncConstants.SYNC_STATE_DIRTY)) {
          val payload = CloudEntityMapper.distractionToMap(local, uid, deviceId, deviceName)
          if (upsertTracked(uid, CloudEntityType.DISTRACTION_LOG, local.syncId, payload)) {
            distractionDao.insert(
              local.copy(
                syncDirtyState = SyncConstants.SYNC_STATE_CLEAN,
                lastCloudSyncedHash = CloudEntityMapper.hashDistraction(local),
                lastUpdatedByDevice = deviceName,
              )
            )
          }
        }
      }
    }
  }

  private suspend fun mergeSettings(uid: String, remoteDoc: CloudDocument?, isInitialMerge: Boolean) {
    val (deviceId, deviceName) = ensureDeviceMeta()
    val localPrefs = preferencesRepository.getSnapshot()
    val meta = preferencesRepository.getCloudMeta()
    val localPayload = CloudEntityMapper.toSettingsPayload(localPrefs)
    val localHash = CloudEntityMapper.hashSettings(localPayload)

    if (remoteDoc == null || !remoteDoc.exists) {
      if (isInitialMerge || meta.settingsDirty) {
        val now = if (meta.settingsUpdatedAtMillis > 0L) meta.settingsUpdatedAtMillis else platformCurrentTimeMillis()
        val data = CloudEntityMapper.settingsToMap(localPayload, now, uid, deviceId, deviceName)
        if (upsertTracked(uid, CloudEntityType.SETTINGS, "settings", data)) {
          preferencesRepository.markCloudSettingsSynced(now, localHash)
        }
      }
      return
    }

    val (remotePayload, remoteUpdatedAt) = CloudEntityMapper.mapToSettings(remoteDoc, localPrefs)
    val remoteHash = CloudEntityMapper.hashSettings(remotePayload)

    if (localHash == remoteHash) {
      preferencesRepository.markCloudSettingsSynced(remoteUpdatedAt, remoteHash)
      conflictDao.deleteByKey(CloudEntityType.SETTINGS.name, "settings")
      return
    }

    if (!meta.settingsDirty || meta.settingsLastSyncedHash == null && !isInitialMerge) {
      applyRemoteSettingsPayload(remotePayload, remoteUpdatedAt, remoteHash)
      conflictDao.deleteByKey(CloudEntityType.SETTINGS.name, "settings")
      return
    }

    if (meta.settingsLastSyncedHash == remoteHash) {
      // Only local changed since last sync
      val now = meta.settingsUpdatedAtMillis.coerceAtLeast(platformCurrentTimeMillis())
      val data = CloudEntityMapper.settingsToMap(localPayload, now, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.SETTINGS, "settings", data)) {
        preferencesRepository.markCloudSettingsSynced(now, localHash)
      }
      return
    }

    val remoteDevice =
      (remoteDoc.data["updatedByDeviceName"] as? String).orEmpty()
        .ifBlank { (remoteDoc.data["updatedByDeviceId"] as? String).orEmpty() }
    conflictDao.upsert(
      SyncConflictEntity(
        entityType = CloudEntityType.SETTINGS.name,
        syncId = "settings",
        displayTitle = "跨裝置偏好設定",
        localJson = CloudEntityMapper.settingsToJson(localPayload),
        remoteJson = CloudEntityMapper.settingsToJson(remotePayload),
        diffSummary = CloudEntityMapper.diffSettings(localPayload, remotePayload),
        localUpdatedAtMillis = meta.settingsUpdatedAtMillis,
        remoteUpdatedAtMillis = remoteUpdatedAt,
        localDeviceName = deviceName,
        remoteDeviceName = remoteDevice,
        isLocalDeleted = false,
        isRemoteDeleted = false,
        canKeepBoth = false,
      )
    )
  }

  private suspend fun applyRemoteSettingsPayload(
    p: CloudSettingsSyncPayload,
    updatedAtMillis: Long,
    syncedHash: String,
  ) {
    preferencesRepository.applyRemoteSyncedPreferences(
      conflictStrategy = p.conflictStrategy,
      pomodoroFocusMinutes = p.pomodoroFocusMinutes,
      pomodoroShortBreakMinutes = p.pomodoroShortBreakMinutes,
      pomodoroLongBreakMinutes = p.pomodoroLongBreakMinutes,
      dailyFocusGoalMinutes = p.dailyFocusGoalMinutes,
      weeklyFocusGoalMinutes = p.weeklyFocusGoalMinutes,
      defaultReminderMinutesBefore = p.defaultReminderMinutesBefore,
      savedSemesters = p.savedSemesters,
      themeMode = p.themeMode,
      themePalette = p.themePalette,
      dynamicColorEnabled = p.dynamicColorEnabled,
      pomodoroAutoLongBreakCycle = p.pomodoroAutoLongBreakCycle,
      pomodoroSessionsBeforeLongBreak = p.pomodoroSessionsBeforeLongBreak,
      pomodoroWhiteNoiseMode = p.pomodoroWhiteNoiseMode,
      pomodoroWhiteNoiseVolume = p.pomodoroWhiteNoiseVolume,
      pomodoroDndReminderEnabled = p.pomodoroDndReminderEnabled,
      semesterStartDateMillis = p.semesterStartDateMillis,
      hasCompletedOnboarding = p.hasCompletedOnboarding,
      pomodoroKeepScreenOn = p.pomodoroKeepScreenOn,
      pomodoroStrictFocusEnabled = p.pomodoroStrictFocusEnabled,
      updatedAtMillis = updatedAtMillis,
      syncedHash = syncedHash,
    )
    platformHooks.requestTasksWidgetUpdate()
    platformHooks.requestTimetableWidgetUpdate()
  }

  private suspend fun mergeActivePomodoro(uid: String, remoteDoc: CloudDocument?) {
    val controller = pomodoroController ?: return
    val (deviceId, deviceName) = ensureDeviceMeta()
    if (remoteDoc == null || !remoteDoc.exists) {
      val localState = controller.currentRemoteSyncState() ?: return
      val data = CloudEntityMapper.activePomodoroToMap(localState, uid, deviceId, deviceName)
      upsertTracked(uid, CloudEntityType.ACTIVE_POMODORO, "activePomodoro", data)
      return
    }
    val (remoteState, remoteDeviceId) = CloudEntityMapper.mapToActivePomodoro(remoteDoc)
    if (remoteDeviceId == deviceId) return // Echo from this device
    val resolvedTaskId = remoteState.boundTaskSyncId?.let { taskDao.getTaskBySyncId(it)?.id }
    controller.applyRemoteSyncState(remoteState, resolvedTaskId)
  }

  private suspend fun publishActivePomodoro(uid: String, remote: RemotePomodoroSyncState) {
    if (!client.isNetworkLikelyAvailable()) return
    val (deviceId, deviceName) = ensureDeviceMeta()
    val data = CloudEntityMapper.activePomodoroToMap(remote, uid, deviceId, deviceName)
    upsertTracked(uid, CloudEntityType.ACTIVE_POMODORO, "activePomodoro", data)
  }

  // ---- Dirty Push Loops ----

  private suspend fun pushDirtyDocuments(uid: String) {
    syncMutex.withLock {
      pushDirtyDocumentsLocked(uid)
    }
  }

  private suspend fun pushDirtyDocumentsLocked(uid: String) {
    if (!client.isNetworkLikelyAvailable()) {
      val pending = getPendingUploadCount()
      _uiState.update { it.copy(connectionStatus = CloudConnectionStatus.OFFLINE, pendingUploadCount = pending) }
      return
    }
    val (deviceId, deviceName) = ensureDeviceMeta()

    categoryDao.getDirty().forEach { local ->
      val data = CloudEntityMapper.categoryToMap(local, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.CATEGORY, local.syncId, data)) {
        categoryDao.upsert(local.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashCategory(local), lastUpdatedByDevice = deviceName))
      }
    }
    templateDao.getDirty().forEach { local ->
      val data = CloudEntityMapper.templateToMap(local, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.TEMPLATE, local.syncId, data)) {
        templateDao.insert(local.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashTemplate(local), lastUpdatedByDevice = deviceName))
      }
    }
    taskDao.getDirty().forEach { local ->
      val data = CloudEntityMapper.taskToMap(local, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.TASK, local.syncId, data)) {
        taskDao.insert(local.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashTask(local), lastUpdatedByDevice = deviceName))
      }
    }
    courseDao.getDirty().forEach { local ->
      val data = CloudEntityMapper.courseToMap(local, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.COURSE, local.syncId, data)) {
        courseDao.insert(local.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashCourse(local), lastUpdatedByDevice = deviceName))
      }
    }
    sessionDao.getDirty().forEach { local ->
      val data = CloudEntityMapper.sessionToMap(local, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.POMODORO_SESSION, local.syncId, data)) {
        sessionDao.insert(local.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashSession(local), lastUpdatedByDevice = deviceName))
      }
    }
    distractionDao.getDirty().forEach { local ->
      val data = CloudEntityMapper.distractionToMap(local, uid, deviceId, deviceName)
      if (upsertTracked(uid, CloudEntityType.DISTRACTION_LOG, local.syncId, data)) {
        distractionDao.insert(local.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashDistraction(local), lastUpdatedByDevice = deviceName))
      }
    }

    val remaining = getPendingUploadCount()
    _uiState.update { it.copy(pendingUploadCount = remaining) }
    if (remaining == 0 && conflictDao.getAll().isEmpty()) {
      markSyncedNow()
    }
  }

  private suspend fun pushDirtySettings(uid: String) {
    syncMutex.withLock {
      pushDirtySettingsLocked(uid)
    }
  }

  private suspend fun pushDirtySettingsLocked(uid: String) {
    val meta = preferencesRepository.getCloudMeta()
    if (!meta.settingsDirty) return
    if (!client.isNetworkLikelyAvailable()) {
      _uiState.update { it.copy(connectionStatus = CloudConnectionStatus.OFFLINE, pendingUploadCount = getPendingUploadCount()) }
      return
    }
    val (deviceId, deviceName) = ensureDeviceMeta()
    val payload = CloudEntityMapper.toSettingsPayload(preferencesRepository.getSnapshot())
    val now = meta.settingsUpdatedAtMillis.coerceAtLeast(platformCurrentTimeMillis())
    val data = CloudEntityMapper.settingsToMap(payload, now, uid, deviceId, deviceName)
    if (upsertTracked(uid, CloudEntityType.SETTINGS, "settings", data)) {
      preferencesRepository.markCloudSettingsSynced(now, CloudEntityMapper.hashSettings(payload))
      _uiState.update { it.copy(pendingUploadCount = getPendingUploadCount()) }
    }
  }

  private suspend fun upsertTracked(
    uid: String,
    type: CloudEntityType,
    syncId: String,
    data: Map<String, Any>,
  ): Boolean {
    val key = docKey(type, syncId)
    val isCreate = key !in knownCloudExists
    val res = client.upsertDocument(uid, type, syncId, data, isCreate = isCreate)
    return if (res.isSuccess) {
      knownCloudExists.add(key)
      true
    } else {
      val err = res.exceptionOrNull()
      if (err is CancellationException) throw err
      // Retry as update/create once if existence assumption was stale
      val retryRes = client.upsertDocument(uid, type, syncId, data, isCreate = !isCreate)
      if (retryRes.isSuccess) {
        knownCloudExists.add(key)
        true
      } else {
        val retryErr = retryRes.exceptionOrNull()
        if (retryErr is CancellationException) throw retryErr
        handleSyncError(retryErr ?: err ?: IllegalStateException("雲端寫入失敗"))
        false
      }
    }
  }

  // ---- Manual Conflict Resolution ----

  suspend fun resolveConflict(conflictId: Long, resolution: ConflictResolution) {
    val uid = activeUserId ?: return
    syncMutex.withLock {
      val conflict = conflictDao.getById(conflictId) ?: return
      val type = CloudEntityType.fromName(conflict.entityType) ?: return
      val (deviceId, deviceName) = ensureDeviceMeta()
      val now = platformCurrentTimeMillis()

      when (type) {
        CloudEntityType.TASK -> {
          val local = taskDao.getTaskBySyncId(conflict.syncId)
          val remote = CloudEntityMapper.taskFromJson(conflict.remoteJson, local)
          val remoteHash = CloudEntityMapper.hashTask(remote)
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> if (local != null) {
              val stamped = local.copy(updatedAtMillis = now, lastUpdatedByDevice = deviceName, syncDirtyState = SyncConstants.SYNC_STATE_DIRTY)
              taskDao.insert(stamped)
              if (upsertTracked(uid, type, stamped.syncId, CloudEntityMapper.taskToMap(stamped, uid, deviceId, deviceName))) {
                taskDao.insert(stamped.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashTask(stamped)))
              }
            }
            ConflictResolution.USE_REMOTE -> {
              taskDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = remoteHash, syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
            ConflictResolution.KEEP_BOTH -> {
              if (local != null && !local.isDeleted) {
                val copy = local.copy(id = 0L, syncId = SyncConstants.newSyncId(), title = "${local.title} (本機副本)", updatedAtMillis = now, syncDirtyState = SyncConstants.SYNC_STATE_DIRTY, lastCloudSyncedHash = null, lastUpdatedByDevice = deviceName)
                taskDao.insert(copy)
                upsertTracked(uid, type, copy.syncId, CloudEntityMapper.taskToMap(copy, uid, deviceId, deviceName))
              }
              taskDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = remoteHash, syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
          }
          platformHooks.rescheduleAllTaskReminders(taskDao.getActiveTasksOnce())
          platformHooks.requestTasksWidgetUpdate()
        }
        CloudEntityType.CATEGORY -> {
          val local = categoryDao.getBySyncId(conflict.syncId)
          val remote = CloudEntityMapper.categoryFromJson(conflict.remoteJson, local)
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> if (local != null) {
              val stamped = local.copy(updatedAtMillis = now, lastUpdatedByDevice = deviceName)
              if (upsertTracked(uid, type, stamped.syncId, CloudEntityMapper.categoryToMap(stamped, uid, deviceId, deviceName))) {
                categoryDao.upsert(stamped.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashCategory(stamped)))
              }
            }
            ConflictResolution.USE_REMOTE, ConflictResolution.KEEP_BOTH -> {
              categoryDao.upsert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashCategory(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
          }
        }
        CloudEntityType.TEMPLATE -> {
          val local = templateDao.getBySyncId(conflict.syncId)
          val remote = CloudEntityMapper.templateFromJson(conflict.remoteJson, local)
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> if (local != null) {
              val stamped = local.copy(updatedAtMillis = now, lastUpdatedByDevice = deviceName)
              if (upsertTracked(uid, type, stamped.syncId, CloudEntityMapper.templateToMap(stamped, uid, deviceId, deviceName))) {
                templateDao.insert(stamped.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashTemplate(stamped)))
              }
            }
            ConflictResolution.USE_REMOTE -> templateDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashTemplate(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            ConflictResolution.KEEP_BOTH -> {
              if (local != null && !local.isDeleted) {
                val copy = local.copy(id = 0L, syncId = SyncConstants.newSyncId(), templateKey = null, isBuiltIn = false, name = "${local.name} (本機副本)", updatedAtMillis = now, syncDirtyState = SyncConstants.SYNC_STATE_DIRTY, lastCloudSyncedHash = null)
                templateDao.insert(copy)
                upsertTracked(uid, type, copy.syncId, CloudEntityMapper.templateToMap(copy, uid, deviceId, deviceName))
              }
              templateDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashTemplate(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
          }
        }
        CloudEntityType.COURSE -> {
          val local = courseDao.getBySyncId(conflict.syncId)
          val remote = CloudEntityMapper.courseFromJson(conflict.remoteJson, local)
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> if (local != null) {
              val stamped = local.copy(updatedAtMillis = now, lastUpdatedByDevice = deviceName)
              if (upsertTracked(uid, type, stamped.syncId, CloudEntityMapper.courseToMap(stamped, uid, deviceId, deviceName))) {
                courseDao.insert(stamped.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashCourse(stamped)))
              }
            }
            ConflictResolution.USE_REMOTE -> courseDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashCourse(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            ConflictResolution.KEEP_BOTH -> {
              if (local != null && !local.isDeleted) {
                val copy = local.copy(id = 0L, syncId = SyncConstants.newSyncId(), courseName = "${local.courseName} (本機副本)", updatedAtMillis = now, syncDirtyState = SyncConstants.SYNC_STATE_DIRTY, lastCloudSyncedHash = null)
                courseDao.insert(copy)
                upsertTracked(uid, type, copy.syncId, CloudEntityMapper.courseToMap(copy, uid, deviceId, deviceName))
              }
              courseDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashCourse(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
          }
          platformHooks.requestTimetableWidgetUpdate()
        }
        CloudEntityType.POMODORO_SESSION -> {
          val local = sessionDao.getBySyncId(conflict.syncId)
          val remote = CloudEntityMapper.sessionFromJson(conflict.remoteJson, local)
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> if (local != null) {
              val stamped = local.copy(updatedAtMillis = now, lastUpdatedByDevice = deviceName)
              if (upsertTracked(uid, type, stamped.syncId, CloudEntityMapper.sessionToMap(stamped, uid, deviceId, deviceName))) {
                sessionDao.insert(stamped.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashSession(stamped)))
              }
            }
            ConflictResolution.USE_REMOTE -> sessionDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashSession(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            ConflictResolution.KEEP_BOTH -> {
              if (local != null && !local.isDeleted) {
                val copy = local.copy(id = 0L, syncId = SyncConstants.newSyncId(), updatedAtMillis = now, syncDirtyState = SyncConstants.SYNC_STATE_DIRTY, lastCloudSyncedHash = null)
                sessionDao.insert(copy)
                upsertTracked(uid, type, copy.syncId, CloudEntityMapper.sessionToMap(copy, uid, deviceId, deviceName))
              }
              sessionDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashSession(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
          }
          platformHooks.requestTasksWidgetUpdate()
        }
        CloudEntityType.DISTRACTION_LOG -> {
          val local = distractionDao.getBySyncId(conflict.syncId)
          val remote = CloudEntityMapper.distractionFromJson(conflict.remoteJson, local)
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> if (local != null) {
              val stamped = local.copy(updatedAtMillis = now, lastUpdatedByDevice = deviceName)
              if (upsertTracked(uid, type, stamped.syncId, CloudEntityMapper.distractionToMap(stamped, uid, deviceId, deviceName))) {
                distractionDao.insert(stamped.copy(syncDirtyState = SyncConstants.SYNC_STATE_CLEAN, lastCloudSyncedHash = CloudEntityMapper.hashDistraction(stamped)))
              }
            }
            ConflictResolution.USE_REMOTE -> distractionDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashDistraction(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            ConflictResolution.KEEP_BOTH -> {
              if (local != null && !local.isDeleted) {
                val copy = local.copy(id = 0L, syncId = SyncConstants.newSyncId(), updatedAtMillis = now, syncDirtyState = SyncConstants.SYNC_STATE_DIRTY, lastCloudSyncedHash = null)
                distractionDao.insert(copy)
                upsertTracked(uid, type, copy.syncId, CloudEntityMapper.distractionToMap(copy, uid, deviceId, deviceName))
              }
              distractionDao.insert(remote.copy(id = local?.id ?: 0L, lastCloudSyncedHash = CloudEntityMapper.hashDistraction(remote), syncDirtyState = SyncConstants.SYNC_STATE_CLEAN))
            }
          }
        }
        CloudEntityType.SETTINGS -> {
          val fallback = preferencesRepository.getSnapshot()
          when (resolution) {
            ConflictResolution.KEEP_LOCAL -> {
              val localPayload = CloudEntityMapper.toSettingsPayload(fallback)
              val data = CloudEntityMapper.settingsToMap(localPayload, now, uid, deviceId, deviceName)
              if (upsertTracked(uid, type, "settings", data)) {
                preferencesRepository.markCloudSettingsSynced(now, CloudEntityMapper.hashSettings(localPayload))
              }
            }
            ConflictResolution.USE_REMOTE, ConflictResolution.KEEP_BOTH -> {
              val remotePayload = CloudEntityMapper.settingsFromJson(conflict.remoteJson, fallback)
              applyRemoteSettingsPayload(remotePayload, conflict.remoteUpdatedAtMillis, CloudEntityMapper.hashSettings(remotePayload))
            }
          }
        }
        CloudEntityType.ACTIVE_POMODORO -> Unit
      }

      conflictDao.deleteById(conflictId)
      if (conflictDao.getAll().isEmpty()) {
        markSyncedNow()
      }
    }
  }

  private suspend fun markSyncedNow() {
    val now = platformCurrentTimeMillis()
    preferencesRepository.setCloudLastSyncedAtMillis(now)
    val pending = getPendingUploadCount()
    val hasConflicts = conflictDao.getAll().isNotEmpty()
    _uiState.update {
      it.copy(
        connectionStatus =
          when {
            hasConflicts -> CloudConnectionStatus.CONFLICT
            pending > 0 && !client.isNetworkLikelyAvailable() -> CloudConnectionStatus.OFFLINE
            else -> CloudConnectionStatus.SYNCED
          },
        lastSyncedAtMillis = now,
        pendingUploadCount = pending,
        statusMessage = if (hasConflicts) "有離線修改衝突待選擇" else "已與雲端即時同步",
        lastErrorMessage = null,
        activeStatusTimestampMillis = now,
      )
    }
  }

  private suspend fun handleSyncError(e: Throwable) {
    val pending = runCatching { getPendingUploadCount() }.getOrDefault(0)
    val offline = !client.isNetworkLikelyAvailable()
    _uiState.update {
      it.copy(
        connectionStatus = if (offline) CloudConnectionStatus.OFFLINE else CloudConnectionStatus.ERROR,
        pendingUploadCount = pending,
        lastErrorMessage = e.message?.take(160) ?: "同步失敗，請稍後再試",
        statusMessage = if (offline) "離線中，恢復連線後將自動同步" else "同步發生錯誤，將於背景重試",
      )
    }
  }

  suspend fun resolveTaskSyncIdByLocalId(taskId: Long?): String? =
    taskId?.let { taskDao.getTaskById(it)?.syncId }
}
