package com.example.desktop.cloud

import com.example.data.cloud.CloudAuthState
import com.example.data.cloud.CloudAuthUser
import com.example.data.cloud.CloudDocument
import com.example.data.cloud.CloudEntityType
import com.example.data.cloud.CloudRealtimeBatch
import com.example.data.cloud.CloudSyncClient
import com.example.data.cloud.DesktopOAuthConfigInput
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

class DesktopRestCloudSyncClient(
  private val dataDir: File,
  private val httpClient: HttpClient =
    HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(15))
      .build(),
) : CloudSyncClient {

  @Volatile private var config: DesktopCloudConfig = DesktopCloudConfig.load(dataDir)
  private val authClient = DesktopOAuthAuthClient(dataDir, httpClient)

  private val _authState = MutableStateFlow<CloudAuthState>(CloudAuthState.Checking)
  override val authState: StateFlow<CloudAuthState> = _authState.asStateFlow()

  @Volatile private var isAppForeground: Boolean = true
  private val pullTrigger = Channel<Unit>(Channel.CONFLATED)

  override val supportsDesktopOAuthConfig: Boolean = true

  override val desktopOAuthConfigured: Boolean
    get() = config.isConfigured

  override val desktopOAuthConfigHint: String?
    get() = config.missingHint.takeIf { it.isNotBlank() }

  override fun currentDesktopOAuthConfig(): DesktopOAuthConfigInput = config.toInput()

  override suspend fun saveDesktopOAuthConfig(config: DesktopOAuthConfigInput): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        this@DesktopRestCloudSyncClient.config = DesktopCloudConfig.save(dataDir, config)
        if (_authState.value is CloudAuthState.Error) {
          _authState.value = CloudAuthState.SignedOut
        }
      }
    }

  override suspend fun attemptSilentSignIn(): CloudAuthUser? {
    config = DesktopCloudConfig.load(dataDir)
    if (!config.isConfigured) {
      _authState.value = CloudAuthState.SignedOut
      return null
    }
    _authState.value = CloudAuthState.Checking
    val user = authClient.attemptSilentSignIn(config)
    _authState.value = if (user != null) CloudAuthState.Authenticated(user) else CloudAuthState.SignedOut
    return user
  }

  override suspend fun signInWithGoogle(): Result<CloudAuthUser> {
    config = DesktopCloudConfig.load(dataDir)
    if (!config.isConfigured) {
      val hint = config.missingHint
      _authState.value = CloudAuthState.Error(hint, isConfigMissing = true)
      return Result.failure(IllegalStateException(hint))
    }
    _authState.value = CloudAuthState.SigningIn
    val result = authClient.signInInteractive(config)
    return result
      .map { session ->
        _authState.value = CloudAuthState.Authenticated(session.user)
        session.user
      }
      .onFailure { err ->
        if (err is CancellationException) throw err
        val msg = err.message ?: "Google 登入失敗"
        if (msg.contains("取消")) {
          _authState.value = CloudAuthState.SignedOut
        } else {
          _authState.value = CloudAuthState.Error(msg)
        }
      }
  }

  override fun cancelInteractiveSignIn() {
    authClient.cancelInteractiveSignIn()
    if (_authState.value is CloudAuthState.SigningIn) {
      _authState.value = CloudAuthState.SignedOut
    }
  }

  override suspend fun signOut() {
    authClient.clearSession()
    _authState.value = CloudAuthState.SignedOut
  }

  override fun isNetworkLikelyAvailable(): Boolean = true

  override fun notifyAppForegroundChanged(isForeground: Boolean) {
    isAppForeground = isForeground
    if (isForeground) {
      pullTrigger.trySend(Unit)
    }
  }

  override fun requestImmediatePull() {
    pullTrigger.trySend(Unit)
  }

  private fun baseDocumentsRoot(): String =
    "https://firestore.googleapis.com/v1/projects/${config.firebaseProjectId}/databases/${config.firestoreDatabaseId}/documents"

  private fun documentResourceName(userId: String, type: CloudEntityType, syncId: String): String {
    val relative =
      when (type) {
        CloudEntityType.SETTINGS -> "users/$userId/state/settings"
        CloudEntityType.ACTIVE_POMODORO -> "users/$userId/state/activePomodoro"
        else -> "users/$userId/${type.collectionPath}/$syncId"
      }
    return "projects/${config.firebaseProjectId}/databases/${config.firestoreDatabaseId}/documents/$relative"
  }

  override suspend fun fetchAllUserDocuments(
    userId: String,
  ): Result<Map<CloudEntityType, List<CloudDocument>>> =
    withContext(Dispatchers.IO) {
      try {
        val token =
          authClient.getValidIdToken(config)
            ?: return@withContext Result.failure(IllegalStateException("登入憑證已過期，請重新登入"))
        val out = linkedMapOf<CloudEntityType, List<CloudDocument>>()
        for (type in CloudEntityType.SYNCABLE_COLLECTIONS) {
          out[type] = listCollection(userId, type, token)
        }
        for (stateType in listOf(CloudEntityType.SETTINGS, CloudEntityType.ACTIVE_POMODORO)) {
          val docId = if (stateType == CloudEntityType.SETTINGS) "settings" else "activePomodoro"
          val doc = getSingleDocument(userId, stateType, docId, token)
          out[stateType] = if (doc != null) listOf(doc) else emptyList()
        }
        Result.success(out)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  override suspend fun fetchDeltaDocuments(
    userId: String,
    entityType: CloudEntityType,
    updatedAfterMillis: Long,
  ): Result<List<CloudDocument>> =
    withContext(Dispatchers.IO) {
      try {
        val token =
          authClient.getValidIdToken(config)
            ?: return@withContext Result.failure(IllegalStateException("登入憑證已過期，請重新登入"))
        if (entityType.isSingletonState) {
          val docId = if (entityType == CloudEntityType.SETTINGS) "settings" else "activePomodoro"
          val doc = getSingleDocument(userId, entityType, docId, token)
          return@withContext Result.success(if (doc != null) listOf(doc) else emptyList())
        }
        val queryUrl = "${baseDocumentsRoot()}/users/$userId:runQuery"
        val queryBody =
          JSONObject().apply {
            put(
              "structuredQuery",
              JSONObject().apply {
                put("from", JSONArray().put(JSONObject().put("collectionId", entityType.collectionPath)))
                put(
                  "where",
                  JSONObject().put(
                    "fieldFilter",
                    JSONObject().apply {
                      put("field", JSONObject().put("fieldPath", "updatedAtMillis"))
                      put("op", "GREATER_THAN")
                      put("value", JSONObject().put("integerValue", updatedAfterMillis.toString()))
                    },
                  ),
                )
              },
            )
          }
        val req =
          HttpRequest.newBuilder()
            .uri(URI(queryUrl))
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json; charset=utf-8")
            .timeout(Duration.ofSeconds(20))
            .POST(HttpRequest.BodyPublishers.ofString(queryBody.toString()))
            .build()
        val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        if (res.statusCode() !in 200..299) {
          return@withContext Result.failure(IllegalStateException("Firestore 查詢失敗 (${res.statusCode()})"))
        }
        val arr = JSONArray(res.body())
        val docs = mutableListOf<CloudDocument>()
        for (i in 0 until arr.length()) {
          val row = arr.optJSONObject(i) ?: continue
          val docJson = row.optJSONObject("document") ?: continue
          docs.add(parseFirestoreDocument(entityType, docJson))
        }
        Result.success(docs)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  override suspend fun upsertDocument(
    userId: String,
    entityType: CloudEntityType,
    syncId: String,
    data: Map<String, Any?>,
    isCreate: Boolean,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      try {
        val token =
          authClient.getValidIdToken(config)
            ?: return@withContext Result.failure(IllegalStateException("登入憑證已過期，請重新登入"))
        val commitUrl = "${baseDocumentsRoot()}:commit"
        val docName = documentResourceName(userId, entityType, syncId)

        val fieldsJson = JSONObject()
        val fieldPaths = JSONArray()
        data.forEach { (k, v) ->
          if (k == "id" || k == "createdAt" || k == "updatedAt") return@forEach
          if (!isCreate && k == "userId") return@forEach
          if (v != null) {
            fieldsJson.put(k, encodeValue(v))
            fieldPaths.put(k)
          }
        }
        if (isCreate) {
          fieldsJson.put("userId", encodeValue(userId))
          fieldPaths.put("userId")
        }

        val transforms =
          JSONArray().apply {
            if (isCreate) {
              put(
                JSONObject().apply {
                  put("fieldPath", "createdAt")
                  put("setToServerValue", "REQUEST_TIME")
                }
              )
            }
            put(
              JSONObject().apply {
                put("fieldPath", "updatedAt")
                put("setToServerValue", "REQUEST_TIME")
              }
            )
          }

        val writeObj =
          JSONObject().apply {
            put(
              "update",
              JSONObject().apply {
                put("name", docName)
                put("fields", fieldsJson)
              },
            )
            if (isCreate) {
              put("currentDocument", JSONObject().put("exists", false))
            } else {
              // Include optional keys in updateMask without values so removed fields are cleared.
              val maskSet = mutableSetOf<String>()
              for (i in 0 until fieldPaths.length()) maskSet.add(fieldPaths.getString(i))
              optionalFieldsFor(entityType).forEach { maskSet.add(it) }
              put("updateMask", JSONObject().put("fieldPaths", JSONArray(maskSet.toList())))
              put("currentDocument", JSONObject().put("exists", true))
            }
            put("updateTransforms", transforms)
          }

        val body = JSONObject().put("writes", JSONArray().put(writeObj))
        val req =
          HttpRequest.newBuilder()
            .uri(URI(commitUrl))
            .header("Authorization", "Bearer $token")
            .header("Content-Type", "application/json; charset=utf-8")
            .timeout(Duration.ofSeconds(20))
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build()
        val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        if (res.statusCode() !in 200..299) {
          return@withContext Result.failure(
            IllegalStateException("Firestore 寫入失敗 (${res.statusCode()})：${res.body().take(240)}")
          )
        }
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  override fun observeRealtimeDocuments(userId: String): Flow<CloudRealtimeBatch> =
    flow {
      val cursors = mutableMapOf<CloudEntityType, Long>()
      while (true) {
        val intervalMs = if (isAppForeground) 4_000L else 25_000L
        withTimeoutOrNull(intervalMs) { pullTrigger.receive() }

        for (type in CloudEntityType.SYNCABLE_COLLECTIONS) {
          val cursor = cursors[type] ?: 0L
          val res =
            if (cursor == 0L) {
              fetchAllUserDocuments(userId).map { it[type].orEmpty() }
            } else {
              fetchDeltaDocuments(userId, type, cursor)
            }
          val docs = res.getOrNull() ?: continue
          if (docs.isNotEmpty()) {
            val maxUpdated = docs.maxOf { it.updatedAtMillis }
            if (maxUpdated > cursor) cursors[type] = maxUpdated
            emit(CloudRealtimeBatch(entityType = type, documents = docs, isFromCache = false))
          }
        }
        for (stateType in listOf(CloudEntityType.SETTINGS, CloudEntityType.ACTIVE_POMODORO)) {
          val docs = fetchDeltaDocuments(userId, stateType, 0L).getOrNull() ?: continue
          if (docs.isNotEmpty()) {
            val latest = docs.maxOf { it.updatedAtMillis }
            val prev = cursors[stateType] ?: 0L
            if (latest > prev) {
              cursors[stateType] = latest
              emit(CloudRealtimeBatch(entityType = stateType, documents = docs, isFromCache = false))
            }
          }
        }
        delay(200L)
      }
    }.flowOn(Dispatchers.IO)

  private fun listCollection(
    userId: String,
    type: CloudEntityType,
    token: String,
  ): List<CloudDocument> {
    val all = mutableListOf<CloudDocument>()
    var pageToken: String? = null
    do {
      val url =
        buildString {
          append("${baseDocumentsRoot()}/users/$userId/${type.collectionPath}?pageSize=300")
          if (!pageToken.isNullOrBlank()) {
            append("&pageToken=").append(URLEncoder.encode(pageToken, StandardCharsets.UTF_8))
          }
        }
      val req =
        HttpRequest.newBuilder()
          .uri(URI(url))
          .header("Authorization", "Bearer $token")
          .timeout(Duration.ofSeconds(20))
          .GET()
          .build()
      val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
      if (res.statusCode() == 404) return emptyList()
      if (res.statusCode() !in 200..299) {
        throw IllegalStateException("讀取 ${type.collectionPath} 失敗 (${res.statusCode()})")
      }
      val json = JSONObject(res.body())
      val arr = json.optJSONArray("documents")
      if (arr != null) {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          all.add(parseFirestoreDocument(type, obj))
        }
      }
      pageToken = json.optString("nextPageToken", "").takeIf { it.isNotBlank() }
    } while (pageToken != null)
    return all
  }

  private fun getSingleDocument(
    userId: String,
    type: CloudEntityType,
    docId: String,
    token: String,
  ): CloudDocument? {
    val url = "${baseDocumentsRoot()}/users/$userId/state/$docId"
    val req =
      HttpRequest.newBuilder()
        .uri(URI(url))
        .header("Authorization", "Bearer $token")
        .timeout(Duration.ofSeconds(20))
        .GET()
        .build()
    val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
    if (res.statusCode() == 404) return null
    if (res.statusCode() !in 200..299) {
      throw IllegalStateException("讀取 $docId 失敗 (${res.statusCode()})")
    }
    return parseFirestoreDocument(type, JSONObject(res.body()))
  }

  private fun parseFirestoreDocument(type: CloudEntityType, docJson: JSONObject): CloudDocument {
    val fullName = docJson.optString("name", "")
    val syncId = fullName.substringAfterLast('/')
    val fieldsObj = docJson.optJSONObject("fields") ?: JSONObject()
    val data = linkedMapOf<String, Any?>()
    fieldsObj.keys().forEach { key ->
      data[key] = decodeValue(fieldsObj.optJSONObject(key))
    }
    val updatedAtMillis = (data["updatedAtMillis"] as? Number)?.toLong() ?: 0L
    return CloudDocument(
      entityType = type,
      syncId = syncId,
      data = data,
      updatedAtMillis = updatedAtMillis,
      exists = true,
    )
  }

  private fun encodeValue(value: Any?): JSONObject =
    when (value) {
      null -> JSONObject().put("nullValue", JSONObject.NULL)
      is Boolean -> JSONObject().put("booleanValue", value)
      is Int -> JSONObject().put("integerValue", value.toString())
      is Long -> JSONObject().put("integerValue", value.toString())
      is Double -> JSONObject().put("doubleValue", value)
      is Float -> JSONObject().put("doubleValue", value.toDouble())
      is String -> JSONObject().put("stringValue", value)
      is List<*> ->
        JSONObject().put(
          "arrayValue",
          JSONObject().put("values", JSONArray(value.map { encodeValue(it) })),
        )
      is Map<*, *> ->
        JSONObject().put(
          "mapValue",
          JSONObject().put(
            "fields",
            JSONObject().apply {
              value.forEach { (k, v) -> if (k != null) put(k.toString(), encodeValue(v)) }
            },
          ),
        )
      else -> JSONObject().put("stringValue", value.toString())
    }

  private fun decodeValue(v: JSONObject?): Any? {
    if (v == null) return null
    return when {
      v.has("stringValue") -> v.optString("stringValue")
      v.has("integerValue") -> v.optString("integerValue").toLongOrNull() ?: 0L
      v.has("doubleValue") -> v.optDouble("doubleValue")
      v.has("booleanValue") -> v.optBoolean("booleanValue")
      v.has("timestampValue") -> runCatching { Instant.parse(v.optString("timestampValue")).toEpochMilli() }.getOrDefault(0L)
      v.has("nullValue") -> null
      v.has("arrayValue") -> {
        val arr = v.optJSONObject("arrayValue")?.optJSONArray("values") ?: return emptyList<Any?>()
        List(arr.length()) { idx -> decodeValue(arr.optJSONObject(idx)) }
      }
      v.has("mapValue") -> {
        val fields = v.optJSONObject("mapValue")?.optJSONObject("fields") ?: return emptyMap<String, Any?>()
        linkedMapOf<String, Any?>().apply {
          fields.keys().forEach { k -> put(k, decodeValue(fields.optJSONObject(k))) }
        }
      }
      else -> null
    }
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
