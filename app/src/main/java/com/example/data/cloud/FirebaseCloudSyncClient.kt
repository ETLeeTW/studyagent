package com.example.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.R
import com.example.data.cloud.AndroidGoogleAuthHelper.toCloudAuthUser
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.tasks.await

class FirebaseCloudSyncClient(
  private val context: Context,
) : CloudSyncClient {
  private val appContext = context.applicationContext
  private val auth: FirebaseAuth by lazy { Firebase.auth }
  private val firestore: FirebaseFirestore by lazy {
    val dbId = appContext.getString(R.string.firestore_database_id)
    FirebaseFirestore.getInstance(dbId)
  }

  private val _authState =
    MutableStateFlow<CloudAuthState>(
      runCatching { Firebase.auth.currentUser }
        .getOrNull()
        ?.let { CloudAuthState.Authenticated(it.toCloudAuthUser()) }
        ?: CloudAuthState.Checking
    )
  override val authState: StateFlow<CloudAuthState> = _authState.asStateFlow()

  private val authListener =
    FirebaseAuth.AuthStateListener { firebaseAuth ->
      val user = firebaseAuth.currentUser
      if (user != null) {
        _authState.value = CloudAuthState.Authenticated(user.toCloudAuthUser())
      } else if (_authState.value !is CloudAuthState.SigningIn &&
        _authState.value !is CloudAuthState.Error
      ) {
        _authState.value = CloudAuthState.SignedOut
      }
    }

  init {
    runCatching { auth.addAuthStateListener(authListener) }
  }

  override suspend fun attemptSilentSignIn(): CloudAuthUser? {
    val existing = runCatching { auth.currentUser }.getOrNull()
    if (existing != null) {
      val mapped = existing.toCloudAuthUser()
      _authState.value = CloudAuthState.Authenticated(mapped)
      return mapped
    }
    _authState.value = CloudAuthState.Checking
    val user = AndroidGoogleAuthHelper.attemptSilentSignIn(appContext)
    if (user != null) {
      _authState.value = CloudAuthState.Authenticated(user)
    } else {
      _authState.value = CloudAuthState.SignedOut
    }
    return user
  }

  override suspend fun signInWithGoogle(): Result<CloudAuthUser> {
    _authState.value = CloudAuthState.SigningIn
    val result = AndroidGoogleAuthHelper.signInInteractive(appContext)
    result
      .onSuccess { user ->
        _authState.value = CloudAuthState.Authenticated(user)
      }
      .onFailure { err ->
        if (err is CancellationException) throw err
        val message = err.message ?: "Google 登入失敗，請稍後再試"
        if (message.contains("取消")) {
          _authState.value = CloudAuthState.SignedOut
        } else {
          _authState.value = CloudAuthState.Error(message)
        }
      }
    return result
  }

  override suspend fun signOut() {
    AndroidGoogleAuthHelper.signOut(appContext)
    _authState.value = CloudAuthState.SignedOut
  }

  override fun isNetworkLikelyAvailable(): Boolean {
    return runCatching {
      val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)
  }

  private fun documentRef(userId: String, entityType: CloudEntityType, syncId: String) =
    when (entityType) {
      CloudEntityType.SETTINGS ->
        firestore.collection("users").document(userId).collection("state").document("settings")
      CloudEntityType.ACTIVE_POMODORO ->
        firestore.collection("users").document(userId).collection("state").document("activePomodoro")
      else ->
        firestore.collection("users").document(userId).collection(entityType.collectionPath).document(syncId)
    }

  private fun docPath(userId: String, entityType: CloudEntityType, syncId: String): String =
    when (entityType) {
      CloudEntityType.SETTINGS -> "users/$userId/state/settings"
      CloudEntityType.ACTIVE_POMODORO -> "users/$userId/state/activePomodoro"
      else -> "users/$userId/${entityType.collectionPath}/$syncId"
    }

  override suspend fun fetchAllUserDocuments(
    userId: String,
  ): Result<Map<CloudEntityType, List<CloudDocument>>> {
    return try {
      val result = linkedMapOf<CloudEntityType, List<CloudDocument>>()
      for (type in CloudEntityType.SYNCABLE_COLLECTIONS) {
        val path = "users/$userId/${type.collectionPath}"
        try {
          val snap = firestore.collection("users").document(userId).collection(type.collectionPath).get().await()
          result[type] = snap.documents.map { it.toCloudDocument(type) }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.LIST, path)
          return Result.failure(e)
        }
      }
      for (stateType in listOf(CloudEntityType.SETTINGS, CloudEntityType.ACTIVE_POMODORO)) {
        val docId = if (stateType == CloudEntityType.SETTINGS) "settings" else "activePomodoro"
        val path = docPath(userId, stateType, docId)
        try {
          val snap = documentRef(userId, stateType, docId).get().await()
          result[stateType] =
            if (snap.exists()) listOf(snap.toCloudDocument(stateType)) else emptyList()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          handleFirestoreError(e, OperationType.GET, path)
          return Result.failure(e)
        }
      }
      Result.success(result)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, "users/$userId")
      Result.failure(e)
    }
  }

  override suspend fun upsertDocument(
    userId: String,
    entityType: CloudEntityType,
    syncId: String,
    data: Map<String, Any?>,
    isCreate: Boolean,
  ): Result<Unit> {
    val path = docPath(userId, entityType, syncId)
    val ref = documentRef(userId, entityType, syncId)
    return try {
      if (isCreate) {
        val createPayload =
          linkedMapOf<String, Any>().apply {
            data.forEach { (k, v) ->
              if (k != "id" && v != null) {
                put(k, v)
              }
            }
            put("userId", userId)
            put("createdAt", FieldValue.serverTimestamp())
            put("updatedAt", FieldValue.serverTimestamp())
          }
        ref.set(createPayload).await()
      } else {
        val updatePayload =
          linkedMapOf<String, Any>().apply {
            data.forEach { (k, v) ->
              if (k != "id" && k != "userId" && k != "createdAt" && v != null) {
                put(k, v)
              }
            }
            // Clear optional fields that were removed locally so cloud matches local state
            optionalFieldsFor(entityType).forEach { optKey ->
              if (!data.containsKey(optKey) || data[optKey] == null) {
                put(optKey, FieldValue.delete())
              }
            }
            put("updatedAt", FieldValue.serverTimestamp())
          }
        ref.update(updatePayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  override fun observeRealtimeDocuments(userId: String): Flow<CloudRealtimeBatch> {
    val collectionFlows =
      CloudEntityType.SYNCABLE_COLLECTIONS.map { type ->
        val path = "users/$userId/${type.collectionPath}"
        firestore
          .collection("users")
          .document(userId)
          .collection(type.collectionPath)
          .snapshots()
          .map { snapshot ->
            CloudRealtimeBatch(
              entityType = type,
              documents = snapshot.documents.map { it.toCloudDocument(type) },
              isFromCache = snapshot.metadata.isFromCache,
            )
          }
          .catch { err ->
            if (err is CancellationException) throw err
            if (err is Exception) handleFirestoreError(err, OperationType.LIST, path)
            throw err
          }
      }

    val stateFlows =
      listOf(CloudEntityType.SETTINGS, CloudEntityType.ACTIVE_POMODORO).map { stateType ->
        val docId = if (stateType == CloudEntityType.SETTINGS) "settings" else "activePomodoro"
        val path = docPath(userId, stateType, docId)
        documentRef(userId, stateType, docId)
          .snapshots()
          .map { snap ->
            CloudRealtimeBatch(
              entityType = stateType,
              documents = if (snap.exists()) listOf(snap.toCloudDocument(stateType)) else emptyList(),
              isFromCache = snap.metadata.isFromCache,
            )
          }
          .catch { err ->
            if (err is CancellationException) throw err
            if (err is Exception) handleFirestoreError(err, OperationType.GET, path)
            throw err
          }
      }

    return (collectionFlows + stateFlows).merge()
  }

  private fun DocumentSnapshot.toCloudDocument(entityType: CloudEntityType): CloudDocument {
    val raw = getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
    val updatedAtMillis =
      (raw["updatedAtMillis"] as? Number)?.toLong()
        ?: (raw["updatedAt"] as? Timestamp)?.toDate()?.time
        ?: 0L
    return CloudDocument(
      entityType = entityType,
      syncId = id,
      data = raw,
      updatedAtMillis = updatedAtMillis,
      exists = exists(),
    )
  }

  private fun optionalFieldsFor(type: CloudEntityType): Set<String> =
    when (type) {
      CloudEntityType.TASK -> setOf("courseName", "notes", "reminderMinutesBefore", "updatedByDeviceName")
      CloudEntityType.CATEGORY -> setOf("updatedByDeviceName")
      CloudEntityType.TEMPLATE -> setOf("templateKey", "description", "courseName", "notes", "updatedByDeviceName")
      CloudEntityType.COURSE -> setOf("classroom", "instructor", "targetScore", "updatedByDeviceName")
      CloudEntityType.POMODORO_SESSION -> setOf("taskSyncId", "taskTitleSnapshot", "updatedByDeviceName")
      CloudEntityType.DISTRACTION_LOG -> setOf("note", "taskSyncId", "taskTitleSnapshot", "courseName", "updatedByDeviceName")
      CloudEntityType.SETTINGS -> setOf("defaultReminderMinutesBefore", "semesterStartDateMillis", "updatedByDeviceName")
      CloudEntityType.ACTIVE_POMODORO -> setOf("boundTaskSyncId", "boundTaskTitle", "updatedByDeviceName")
    }
}
