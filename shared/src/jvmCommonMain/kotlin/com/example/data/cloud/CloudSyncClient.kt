package com.example.data.cloud

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class DesktopOAuthConfigInput(
  val clientId: String,
  val clientSecret: String,
  val firebaseWebApiKey: String,
  val firebaseProjectId: String,
  val firestoreDatabaseId: String,
)

interface CloudSyncClient {
  val authState: StateFlow<CloudAuthState>

  val supportsDesktopOAuthConfig: Boolean get() = false

  val desktopOAuthConfigured: Boolean get() = true

  val desktopOAuthConfigHint: String? get() = null

  fun currentDesktopOAuthConfig(): DesktopOAuthConfigInput? = null

  suspend fun saveDesktopOAuthConfig(config: DesktopOAuthConfigInput): Result<Unit> =
    Result.failure(UnsupportedOperationException("此平台不支援桌面版 OAuth 設定"))

  suspend fun attemptSilentSignIn(): CloudAuthUser?

  suspend fun signInWithGoogle(): Result<CloudAuthUser>

  fun cancelInteractiveSignIn() {}

  suspend fun signOut()

  fun isNetworkLikelyAvailable(): Boolean

  suspend fun fetchAllUserDocuments(userId: String): Result<Map<CloudEntityType, List<CloudDocument>>>

  suspend fun fetchDeltaDocuments(
    userId: String,
    entityType: CloudEntityType,
    updatedAfterMillis: Long,
  ): Result<List<CloudDocument>> =
    fetchAllUserDocuments(userId).map { it[entityType].orEmpty() }

  suspend fun upsertDocument(
    userId: String,
    entityType: CloudEntityType,
    syncId: String,
    data: Map<String, Any?>,
    isCreate: Boolean,
  ): Result<Unit>

  fun observeRealtimeDocuments(userId: String): Flow<CloudRealtimeBatch>

  fun notifyAppForegroundChanged(isForeground: Boolean) {}

  fun requestImmediatePull() {}
}
