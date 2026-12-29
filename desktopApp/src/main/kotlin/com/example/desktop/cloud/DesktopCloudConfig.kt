package com.example.desktop.cloud

import com.example.data.cloud.DesktopOAuthConfigInput
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.Properties

data class DesktopCloudConfig(
  val oauthClientId: String,
  val oauthClientSecret: String,
  val firebaseWebApiKey: String,
  val firebaseProjectId: String = DEFAULT_FIREBASE_PROJECT_ID,
  val firestoreDatabaseId: String = DEFAULT_FIRESTORE_DATABASE_ID,
) {
  val isConfigured: Boolean
    get() =
      oauthClientId.isNotBlank() &&
        firebaseWebApiKey.isNotBlank() &&
        firebaseProjectId.isNotBlank() &&
        firestoreDatabaseId.isNotBlank()

  val missingHint: String
    get() {
      val missing =
        buildList {
          if (oauthClientId.isBlank()) add("DESKTOP_GOOGLE_OAUTH_CLIENT_ID")
          if (firebaseWebApiKey.isBlank()) add("FIREBASE_WEB_API_KEY")
        }
      return if (missing.isEmpty()) {
        ""
      } else {
        "尚未設定桌面版 OAuth 金鑰（${missing.joinToString("、")}）。請在登入畫面點選「設定桌面版連線參數」，或建立 ${configFilePathHint()}。"
      }
    }

  fun toInput(): DesktopOAuthConfigInput =
    DesktopOAuthConfigInput(
      clientId = oauthClientId,
      clientSecret = oauthClientSecret,
      firebaseWebApiKey = firebaseWebApiKey,
      firebaseProjectId = firebaseProjectId,
      firestoreDatabaseId = firestoreDatabaseId,
    )

  companion object {
    const val DEFAULT_FIREBASE_PROJECT_ID = "gen-lang-client-0451160881"
    const val DEFAULT_FIRESTORE_DATABASE_ID = "ai-studio-android-de92be4f-3764-4a71-8ac8-21b88d261402"
    const val CONFIG_FILE_NAME = "cloud_sync.properties"

    fun configFilePathHint(): String = "StudyPlanner/$CONFIG_FILE_NAME"

    fun load(dataDir: File): DesktopCloudConfig {
      val props = Properties()
      val file = File(dataDir, CONFIG_FILE_NAME)
      if (file.isFile) {
        runCatching { file.inputStream().use { props.load(it) } }
      }
      fun readKey(envKey: String, fallback: String = ""): String =
        System.getenv(envKey)?.trim()?.takeIf { it.isNotEmpty() }
          ?: props.getProperty(envKey)?.trim()?.takeIf { it.isNotEmpty() }
          ?: fallback

      return DesktopCloudConfig(
        oauthClientId = readKey("DESKTOP_GOOGLE_OAUTH_CLIENT_ID"),
        oauthClientSecret = readKey("DESKTOP_GOOGLE_OAUTH_CLIENT_SECRET"),
        firebaseWebApiKey = readKey("FIREBASE_WEB_API_KEY"),
        firebaseProjectId = readKey("FIREBASE_PROJECT_ID", DEFAULT_FIREBASE_PROJECT_ID),
        firestoreDatabaseId = readKey("FIREBASE_DATABASE_ID", DEFAULT_FIRESTORE_DATABASE_ID),
      )
    }

    fun save(dataDir: File, input: DesktopOAuthConfigInput): DesktopCloudConfig {
      dataDir.mkdirs()
      val file = File(dataDir, CONFIG_FILE_NAME)
      val props =
        Properties().apply {
          setProperty("DESKTOP_GOOGLE_OAUTH_CLIENT_ID", input.clientId.trim())
          setProperty("DESKTOP_GOOGLE_OAUTH_CLIENT_SECRET", input.clientSecret.trim())
          setProperty("FIREBASE_WEB_API_KEY", input.firebaseWebApiKey.trim())
          setProperty(
            "FIREBASE_PROJECT_ID",
            input.firebaseProjectId.trim().ifBlank { DEFAULT_FIREBASE_PROJECT_ID },
          )
          setProperty(
            "FIREBASE_DATABASE_ID",
            input.firestoreDatabaseId.trim().ifBlank { DEFAULT_FIRESTORE_DATABASE_ID },
          )
        }
      file.outputStream().use { props.store(it, "StudyPlanner Desktop Cloud Sync Config") }
      restrictFilePermissions(file)
      return load(dataDir)
    }

    fun restrictFilePermissions(file: File) {
      runCatching {
        val perms = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        Files.setPosixFilePermissions(file.toPath(), perms)
      }
    }
  }
}
