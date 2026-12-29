package com.example.desktop.cloud

import com.example.data.cloud.CloudAuthUser
import com.sun.net.httpserver.HttpServer
import java.awt.Desktop
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.Properties
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class DesktopAuthSession(
  val user: CloudAuthUser,
  val idToken: String,
  val refreshToken: String,
  val expiresAtEpochMillis: Long,
)

class DesktopOAuthAuthClient(
  private val dataDir: File,
  private val httpClient: HttpClient =
    HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(15))
      .build(),
) {
  private val sessionFile = File(dataDir, "cloud_session.properties")
  private val random = SecureRandom()

  @Volatile private var activeServer: HttpServer? = null
  @Volatile private var activeCodeFuture: CompletableFuture<Result<String>>? = null
  @Volatile private var cachedSession: DesktopAuthSession? = null

  fun cancelInteractiveSignIn() {
    activeCodeFuture?.complete(Result.failure(IllegalStateException("已取消 Google 登入")))
    runCatching { activeServer?.stop(0) }
    activeServer = null
    activeCodeFuture = null
  }

  suspend fun getValidIdToken(config: DesktopCloudConfig): String? =
    withContext(Dispatchers.IO) {
      val current = cachedSession ?: loadSessionFromDisk()
      if (current == null || current.refreshToken.isBlank()) return@withContext null
      if (System.currentTimeMillis() < current.expiresAtEpochMillis - 120_000L && current.idToken.isNotBlank()) {
        return@withContext current.idToken
      }
      refreshFirebaseToken(config, current.refreshToken, current.user)?.idToken
    }

  suspend fun attemptSilentSignIn(config: DesktopCloudConfig): CloudAuthUser? =
    withContext(Dispatchers.IO) {
      if (!config.isConfigured) return@withContext null
      val saved = cachedSession ?: loadSessionFromDisk() ?: return@withContext null
      if (saved.refreshToken.isBlank()) return@withContext null
      val refreshed = refreshFirebaseToken(config, saved.refreshToken, saved.user)
      refreshed?.user
    }

  suspend fun signInInteractive(config: DesktopCloudConfig): Result<DesktopAuthSession> =
    withContext(Dispatchers.IO) {
      if (!config.isConfigured) {
        return@withContext Result.failure(IllegalStateException(config.missingHint))
      }
      cancelInteractiveSignIn()

      val codeVerifier = generatePkceVerifier()
      val codeChallenge = generatePkceChallenge(codeVerifier)
      val state = generateRandomUrlSafe(24)

      val codeFuture = CompletableFuture<Result<String>>()
      activeCodeFuture = codeFuture

      val server =
        try {
          HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        } catch (e: Exception) {
          return@withContext Result.failure(IllegalStateException("無法建立本機登入回呼連接埠：${e.message}"))
        }
      activeServer = server
      val port = server.address.port
      val redirectUri = "http://127.0.0.1:$port/callback"

      server.createContext("/callback") { exchange ->
        val query = exchange.requestURI.rawQuery.orEmpty()
        val params = parseQueryParams(query)
        val returnedState = params["state"].orEmpty()
        val error = params["error"]
        val code = params["code"]

        val html: String
        val statusCode: Int
        when {
          error != null -> {
            statusCode = 400
            html = "<html><meta charset='utf-8'><body style='font-family:sans-serif;text-align:center;padding:48px'><h2>登入已取消或失敗</h2><p>$error</p><p>您可以關閉此分頁並返回「學程規劃」。</p></body></html>"
            codeFuture.complete(Result.failure(IllegalStateException("已取消 Google 登入（$error）")))
          }
          returnedState != state -> {
            statusCode = 400
            html = "<html><meta charset='utf-8'><body style='font-family:sans-serif;text-align:center;padding:48px'><h2>驗證失敗</h2><p>State 參數不符，請重新登入。</p></body></html>"
            codeFuture.complete(Result.failure(IllegalStateException("OAuth 驗證狀態不符，請重新登入")))
          }
          code.isNullOrBlank() -> {
            statusCode = 400
            html = "<html><meta charset='utf-8'><body style='font-family:sans-serif;text-align:center;padding:48px'><h2>缺少授權碼</h2><p>請返回「學程規劃」再試一次。</p></body></html>"
            codeFuture.complete(Result.failure(IllegalStateException("未取得 Google 授權碼")))
          }
          else -> {
            statusCode = 200
            html = "<html><meta charset='utf-8'><body style='font-family:sans-serif;text-align:center;padding:48px'><h2>✅ 登入成功</h2><p>您可以關閉此視窗，返回「學程規劃」開始即時跨裝置同步。</p></body></html>"
            codeFuture.complete(Result.success(code))
          }
        }
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        exchange.sendResponseHeaders(statusCode, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
      }
      server.start()

      try {
        val authUrl =
          buildString {
            append("https://accounts.google.com/o/oauth2/v2/auth")
            append("?client_id=").append(enc(config.oauthClientId))
            append("&redirect_uri=").append(enc(redirectUri))
            append("&response_type=code")
            append("&scope=").append(enc("openid email profile"))
            append("&code_challenge=").append(enc(codeChallenge))
            append("&code_challenge_method=S256")
            append("&state=").append(enc(state))
            append("&access_type=offline")
            append("&prompt=select_account")
          }
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
          Desktop.getDesktop().browse(URI(authUrl))
        } else {
          return@withContext Result.failure(IllegalStateException("無法自動開啟系統瀏覽器，請手動前往：$authUrl"))
        }

        val codeResult =
          try {
            codeFuture.get(180, TimeUnit.SECONDS)
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            return@withContext Result.failure(IllegalStateException("等待 Google 登入逾時，請再試一次"))
          }
        val code = codeResult.getOrElse { return@withContext Result.failure(it) }

        val googleIdToken = exchangeCodeForGoogleIdToken(config, code, redirectUri, codeVerifier)
          .getOrElse { return@withContext Result.failure(it) }

        val session = signInToFirebaseWithGoogleIdToken(config, googleIdToken, redirectUri)
          .getOrElse { return@withContext Result.failure(it) }

        cachedSession = session
        saveSessionToDisk(session)
        Result.success(session)
      } finally {
        runCatching { server.stop(0) }
        if (activeServer === server) activeServer = null
        if (activeCodeFuture === codeFuture) activeCodeFuture = null
      }
    }

  private fun exchangeCodeForGoogleIdToken(
    config: DesktopCloudConfig,
    code: String,
    redirectUri: String,
    codeVerifier: String,
  ): Result<String> {
    val form =
      buildString {
        append("code=").append(enc(code))
        append("&client_id=").append(enc(config.oauthClientId))
        if (config.oauthClientSecret.isNotBlank()) {
          append("&client_secret=").append(enc(config.oauthClientSecret))
        }
        append("&redirect_uri=").append(enc(redirectUri))
        append("&grant_type=authorization_code")
        append("&code_verifier=").append(enc(codeVerifier))
      }
    val req =
      HttpRequest.newBuilder()
        .uri(URI("https://oauth2.googleapis.com/token"))
        .header("Content-Type", "application/x-www-form-urlencoded")
        .timeout(Duration.ofSeconds(20))
        .POST(HttpRequest.BodyPublishers.ofString(form))
        .build()
    val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
    if (res.statusCode() !in 200..299) {
      return Result.failure(IllegalStateException("Google Token 交換失敗 (${res.statusCode()})：${res.body().take(200)}"))
    }
    val json = JSONObject(res.body())
    val idToken = json.optString("id_token", "")
    return if (idToken.isNotBlank()) Result.success(idToken)
    else Result.failure(IllegalStateException("Google 回應中未包含 id_token"))
  }

  private fun signInToFirebaseWithGoogleIdToken(
    config: DesktopCloudConfig,
    googleIdToken: String,
    redirectUri: String,
  ): Result<DesktopAuthSession> {
    val body =
      JSONObject().apply {
        put("postBody", "id_token=${enc(googleIdToken)}&providerId=google.com")
        put("requestUri", redirectUri)
        put("returnIdpCredential", true)
        put("returnSecureToken", true)
      }
    val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=${enc(config.firebaseWebApiKey)}"
    val req =
      HttpRequest.newBuilder()
        .uri(URI(url))
        .header("Content-Type", "application/json; charset=utf-8")
        .timeout(Duration.ofSeconds(20))
        .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        .build()
    val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
    if (res.statusCode() !in 200..299) {
      return Result.failure(IllegalStateException("Firebase 驗證失敗 (${res.statusCode()})：${res.body().take(220)}"))
    }
    val json = JSONObject(res.body())
    val uid = json.optString("localId", "")
    val email = json.optString("email", "")
    val displayName =
      json.optString("displayName", "")
        .ifBlank { json.optString("fullName", "") }
        .ifBlank { email.substringBefore('@').ifBlank { "學習者" } }
    val photoUrl = json.optString("photoUrl", "").takeIf { it.isNotBlank() }
    val idToken = json.optString("idToken", "")
    val refreshToken = json.optString("refreshToken", "")
    val expiresInSec = json.optLong("expiresIn", 3600L)
    if (uid.isBlank() || idToken.isBlank()) {
      return Result.failure(IllegalStateException("Firebase 登入回應不完整"))
    }
    return Result.success(
      DesktopAuthSession(
        user = CloudAuthUser(uid = uid, displayName = displayName, email = email, photoUrl = photoUrl),
        idToken = idToken,
        refreshToken = refreshToken,
        expiresAtEpochMillis = System.currentTimeMillis() + expiresInSec * 1000L,
      )
    )
  }

  private fun refreshFirebaseToken(
    config: DesktopCloudConfig,
    refreshToken: String,
    previousUser: CloudAuthUser,
  ): DesktopAuthSession? {
    return runCatching {
      val url = "https://securetoken.googleapis.com/v1/token?key=${enc(config.firebaseWebApiKey)}"
      val form = "grant_type=refresh_token&refresh_token=${enc(refreshToken)}"
      val req =
        HttpRequest.newBuilder()
          .uri(URI(url))
          .header("Content-Type", "application/x-www-form-urlencoded")
          .timeout(Duration.ofSeconds(15))
          .POST(HttpRequest.BodyPublishers.ofString(form))
          .build()
      val res = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
      if (res.statusCode() !in 200..299) {
        if (res.statusCode() == 400 || res.statusCode() == 401) {
          clearSession()
        }
        return null
      }
      val json = JSONObject(res.body())
      val newIdToken = json.optString("id_token", "")
      val newRefreshToken = json.optString("refresh_token", refreshToken)
      val expiresIn = json.optLong("expires_in", 3600L)
      val uid = json.optString("user_id", previousUser.uid)
      if (newIdToken.isBlank() || uid.isBlank()) return null
      val refreshed =
        DesktopAuthSession(
          user = previousUser.copy(uid = uid),
          idToken = newIdToken,
          refreshToken = newRefreshToken,
          expiresAtEpochMillis = System.currentTimeMillis() + expiresIn * 1000L,
        )
      cachedSession = refreshed
      saveSessionToDisk(refreshed)
      refreshed
    }.getOrNull()
  }

  fun clearSession() {
    cancelInteractiveSignIn()
    cachedSession = null
    runCatching { sessionFile.delete() }
  }

  private fun saveSessionToDisk(session: DesktopAuthSession) {
    runCatching {
      dataDir.mkdirs()
      val props =
        Properties().apply {
          setProperty("uid", session.user.uid)
          setProperty("displayName", session.user.displayName)
          setProperty("email", session.user.email)
          setProperty("photoUrl", session.user.photoUrl.orEmpty())
          setProperty("refreshToken", session.refreshToken)
        }
      sessionFile.outputStream().use { props.store(it, "StudyPlanner Desktop Auth Session") }
      DesktopCloudConfig.restrictFilePermissions(sessionFile)
    }
  }

  private fun loadSessionFromDisk(): DesktopAuthSession? {
    if (!sessionFile.isFile) return null
    return runCatching {
      val props = Properties()
      sessionFile.inputStream().use { props.load(it) }
      val uid = props.getProperty("uid").orEmpty()
      val refreshToken = props.getProperty("refreshToken").orEmpty()
      if (uid.isBlank() || refreshToken.isBlank()) return null
      DesktopAuthSession(
        user =
          CloudAuthUser(
            uid = uid,
            displayName = props.getProperty("displayName").orEmpty().ifBlank { "學習者" },
            email = props.getProperty("email").orEmpty(),
            photoUrl = props.getProperty("photoUrl")?.takeIf { it.isNotBlank() },
          ),
        idToken = "",
        refreshToken = refreshToken,
        expiresAtEpochMillis = 0L,
      )
    }.getOrNull()
  }

  private fun generatePkceVerifier(): String = generateRandomUrlSafe(48)

  private fun generatePkceChallenge(verifier: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.US_ASCII))
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
  }

  private fun generateRandomUrlSafe(bytesCount: Int): String {
    val bytes = ByteArray(bytesCount)
    random.nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
  }

  private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

  private fun parseQueryParams(rawQuery: String): Map<String, String> =
    rawQuery
      .split('&')
      .mapNotNull { pair ->
        val idx = pair.indexOf('=')
        if (idx <= 0) null
        else {
          val k = java.net.URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8)
          val v = java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8)
          k to v
        }
      }
      .toMap()
}
