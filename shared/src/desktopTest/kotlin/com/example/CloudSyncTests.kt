package com.example

import com.example.data.cloud.CloudAuthState
import com.example.data.cloud.CloudAuthUser
import com.example.data.cloud.CloudDocument
import com.example.data.cloud.CloudEntityMapper
import com.example.data.cloud.CloudEntityType
import com.example.data.cloud.CloudRealtimeBatch
import com.example.data.cloud.CloudSyncClient
import com.example.data.cloud.CloudSyncEngine
import com.example.data.cloud.ConflictResolution
import com.example.data.local.CourseScheduleEntity
import com.example.data.local.StudyTaskEntity
import com.example.data.local.SyncConstants
import com.example.data.local.createDesktopStudyDatabase
import com.example.data.model.SyncPreferencesState
import com.example.data.model.TaskCategory
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.preferences.createDesktopPreferencesRepository
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CloudSyncTests {
  private lateinit var tempDir: File

  @Before
  fun setUp() {
    tempDir = Files.createTempDirectory("study_planner_cloud_test").toFile()
  }

  @After
  fun tearDown() {
    tempDir.deleteRecursively()
  }

  private class FakeCloudSyncClient : CloudSyncClient {
    private val _authState = MutableStateFlow<CloudAuthState>(CloudAuthState.SignedOut)
    override val authState: StateFlow<CloudAuthState> = _authState.asStateFlow()

    val store = mutableMapOf<CloudEntityType, MutableMap<String, CloudDocument>>()
    val realtime = MutableSharedFlow<CloudRealtimeBatch>(extraBufferCapacity = 32)
    var networkAvailable = true

    override suspend fun attemptSilentSignIn(): CloudAuthUser? = null

    override suspend fun signInWithGoogle(): Result<CloudAuthUser> {
      val user = CloudAuthUser(uid = "user_test_1", displayName = "測試同學", email = "test@example.com")
      _authState.value = CloudAuthState.Authenticated(user)
      return Result.success(user)
    }

    override suspend fun signOut() {
      _authState.value = CloudAuthState.SignedOut
    }

    override fun isNetworkLikelyAvailable(): Boolean = networkAvailable

    override suspend fun fetchAllUserDocuments(
      userId: String
    ): Result<Map<CloudEntityType, List<CloudDocument>>> {
      return Result.success(store.mapValues { it.value.values.toList() })
    }

    override suspend fun upsertDocument(
      userId: String,
      entityType: CloudEntityType,
      syncId: String,
      data: Map<String, Any?>,
      isCreate: Boolean,
    ): Result<Unit> {
      val updatedAt = (data["updatedAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
      val bucket = store.getOrPut(entityType) { mutableMapOf() }
      bucket[syncId] =
        CloudDocument(
          entityType = entityType,
          syncId = syncId,
          data = data,
          updatedAtMillis = updatedAt,
          exists = true,
        )
      return Result.success(Unit)
    }

    override fun observeRealtimeDocuments(userId: String): Flow<CloudRealtimeBatch> = realtime
  }

  @Test
  fun `CloudEntityMapper roundtrips task course and settings deterministically`() {
    val now = 1_735_000_000_000L
    val task =
      StudyTaskEntity(
        syncId = "task_abc123",
        title = "線性代數習題",
        courseName = "線性代數",
        categoryKey = TaskCategory.KEY_HOMEWORK,
        priority = TaskPriority.HIGH,
        startTimeMillis = now,
        dueTimeMillis = now + 3_600_000L,
        notes = "完成第 3 章",
        recurrenceRule = TaskRecurrence.WEEKLY,
        estimatedPomodoros = 3,
        updatedAtMillis = now,
        lastUpdatedByDevice = "android_1",
      )
    val taskMap = CloudEntityMapper.taskToMap(task, "u1", "android_1", "Pixel")
    val taskRoundtrip =
      CloudEntityMapper.mapToTask(
        CloudDocument(CloudEntityType.TASK, task.syncId, taskMap, now)
      )
    assertEquals(task.title, taskRoundtrip.title)
    assertEquals(task.courseName, taskRoundtrip.courseName)
    assertEquals(task.priority, taskRoundtrip.priority)
    assertEquals(task.recurrenceRule, taskRoundtrip.recurrenceRule)
    assertEquals(task.estimatedPomodoros, taskRoundtrip.estimatedPomodoros)
    assertEquals(CloudEntityMapper.hashTask(task), CloudEntityMapper.hashTask(taskRoundtrip))

    val taskModified = task.copy(title = "線性代數期末複習")
    assertNotEquals(CloudEntityMapper.hashTask(task), CloudEntityMapper.hashTask(taskModified))
    assertTrue(CloudEntityMapper.diffTask(task, taskModified).contains("標題"))

    val course =
      CourseScheduleEntity(
        syncId = "course_xyz",
        courseName = "作業系統",
        semester = "114-2",
        dayOfWeek = 2,
        startMinuteOfDay = 600,
        endMinuteOfDay = 720,
        credits = 3.0f,
        absenceCount = 1,
        maxAbsenceLimit = 4,
        targetScore = "90",
        updatedAtMillis = now,
      )
    val courseMap = CloudEntityMapper.courseToMap(course, "u1", "win_1", "Windows PC")
    val courseRoundtrip =
      CloudEntityMapper.mapToCourse(
        CloudDocument(CloudEntityType.COURSE, course.syncId, courseMap, now)
      )
    assertEquals(course.courseName, courseRoundtrip.courseName)
    assertEquals(course.credits, courseRoundtrip.credits, 0.001f)
    assertEquals(course.absenceCount, courseRoundtrip.absenceCount)
    assertEquals(course.maxAbsenceLimit, courseRoundtrip.maxAbsenceLimit)
    assertEquals(course.targetScore, courseRoundtrip.targetScore)

    val fallbackPrefs = SyncPreferencesState()
    val payload = CloudEntityMapper.toSettingsPayload(fallbackPrefs.copy(pomodoroFocusMinutes = 40))
    val settingsJson = CloudEntityMapper.settingsToJson(payload)
    val settingsRoundtrip = CloudEntityMapper.settingsFromJson(settingsJson, fallbackPrefs)
    assertEquals(40, settingsRoundtrip.pomodoroFocusMinutes)
    assertEquals(
      CloudEntityMapper.hashSettings(payload),
      CloudEntityMapper.hashSettings(settingsRoundtrip),
    )
  }

  @Test
  fun `initial merge combines local-only and remote-only tasks without data loss`() = runBlocking {
    val db = createDesktopStudyDatabase(File(tempDir, "merge.db"))
    val prefs = createDesktopPreferencesRepository(File(tempDir, "merge.preferences_pb"))
    val fakeClient = FakeCloudSyncClient()
    val engine = CloudSyncEngine(db, prefs, fakeClient, defaultDeviceName = "WindowsTest")

    try {
      val now = System.currentTimeMillis()
      val localTask =
        StudyTaskEntity(
          syncId = "local_only_1",
          title = "本機任務",
          courseName = "演算法",
          startTimeMillis = now,
          dueTimeMillis = now + 3_600_000L,
          updatedAtMillis = now,
          syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
        )
      db.studyTaskDao().insert(localTask)

      val remoteTask =
        StudyTaskEntity(
          syncId = "remote_only_1",
          title = "雲端任務",
          courseName = "資料庫",
          startTimeMillis = now + 7_200_000L,
          dueTimeMillis = now + 10_800_000L,
          updatedAtMillis = now,
        )
      fakeClient.store.getOrPut(CloudEntityType.TASK) { mutableMapOf() }[remoteTask.syncId] =
        CloudDocument(
          entityType = CloudEntityType.TASK,
          syncId = remoteTask.syncId,
          data = CloudEntityMapper.taskToMap(remoteTask, "user_test_1", "android_dev", "Pixel"),
          updatedAtMillis = now,
        )

      engine.start()
      assertTrue(engine.signInWithGoogle().isSuccess)

      withTimeout(10_000L) {
        engine.uiState.first { it.isInitialMergeDone }
      }

      val mergedTitles = db.studyTaskDao().getActiveTasksOnce().map { it.title }.toSet()
      assertTrue("Expected 本機任務 in $mergedTitles", mergedTitles.contains("本機任務"))
      assertTrue("Expected 雲端任務 in $mergedTitles", mergedTitles.contains("雲端任務"))
      assertTrue(fakeClient.store[CloudEntityType.TASK]?.containsKey("local_only_1") == true)
    } finally {
      db.close()
    }
  }

  @Test
  fun `concurrent offline edits raise conflict and support manual keep-both resolution`() =
    runBlocking {
      val db = createDesktopStudyDatabase(File(tempDir, "conflict.db"))
      val prefs = createDesktopPreferencesRepository(File(tempDir, "conflict.preferences_pb"))
      val fakeClient = FakeCloudSyncClient()
      val engine = CloudSyncEngine(db, prefs, fakeClient, defaultDeviceName = "WindowsTest")

      try {
        val now = System.currentTimeMillis()
        val sharedSyncId = "shared_task_conflict_1"
        val localVersion =
          StudyTaskEntity(
            syncId = sharedSyncId,
            title = "本機修改標題",
            courseName = "資料結構",
            startTimeMillis = now,
            dueTimeMillis = now + 3_600_000L,
            updatedAtMillis = now,
            syncDirtyState = SyncConstants.SYNC_STATE_DIRTY,
            lastCloudSyncedHash = "old_base_hash",
          )
        db.studyTaskDao().insert(localVersion)

        val remoteVersion =
          localVersion.copy(
            title = "雲端修改標題",
            updatedAtMillis = now + 5_000L,
            lastUpdatedByDevice = "android_other",
          )
        fakeClient.store.getOrPut(CloudEntityType.TASK) { mutableMapOf() }[sharedSyncId] =
          CloudDocument(
            entityType = CloudEntityType.TASK,
            syncId = sharedSyncId,
            data =
              CloudEntityMapper.taskToMap(remoteVersion, "user_test_1", "android_other", "Pixel"),
            updatedAtMillis = now + 5_000L,
          )

        engine.start()
        assertTrue(engine.signInWithGoogle().isSuccess)

        val conflicts =
          withTimeout(10_000L) {
            db.syncConflictDao().observeAll().first { it.isNotEmpty() }
          }
        assertEquals(1, conflicts.size)
        assertEquals(sharedSyncId, conflicts.first().syncId)
        assertTrue(conflicts.first().canKeepBoth)

        engine.resolveConflict(conflicts.first().id, ConflictResolution.KEEP_BOTH)

        val remaining =
          withTimeout(5_000L) {
            db.syncConflictDao().observeAll().first { it.isEmpty() }
          }
        assertTrue(remaining.isEmpty())

        val activeTitles = db.studyTaskDao().getActiveTasksOnce().map { it.title }
        assertEquals(2, activeTitles.size)
        assertTrue(activeTitles.any { it.contains("雲端修改標題") })
        assertTrue(activeTitles.any { it.contains("本機修改標題") })
        assertFalse(db.syncConflictDao().getAll().isNotEmpty())
      } finally {
        db.close()
      }
    }
}
