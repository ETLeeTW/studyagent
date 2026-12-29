package com.example.data.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

object AndroidGoogleAuthHelper {
  private const val TAG = "AndroidGoogleAuth"

  @Volatile
  var activityProvider: (() -> Activity?)? = null

  private fun webClientId(context: Context): String {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    return if (resId != 0) context.getString(resId) else ""
  }

  suspend fun attemptSilentSignIn(context: Context): CloudAuthUser? {
    if (FirebaseApp.getApps(context).isEmpty()) {
      return null
    }
    val current = Firebase.auth.currentUser
    if (current != null) {
      return current.toCloudAuthUser()
    }
    val clientId = webClientId(context)
    if (clientId.isBlank()) {
      Log.w(TAG, "default_web_client_id missing; skipping silent Google sign-in.")
      return null
    }
    val activity = activityProvider?.invoke() ?: context.findActivity() ?: return null
    val credentialManager = CredentialManager.create(context.applicationContext)
    return try {
      val option =
        GetGoogleIdOption.Builder()
          .setFilterByAuthorizedAccounts(true)
          .setServerClientId(clientId)
          .setAutoSelectEnabled(true)
          .build()
      val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
      val response = credentialManager.getCredential(activity, request)
      exchangeCredential(response.credential)
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      Log.w(TAG, "Silent sign-in cancelled by user", e)
      null
    } catch (e: NoCredentialException) {
      Log.i(TAG, "No previously authorized Google credential found")
      null
    } catch (e: GetCredentialException) {
      Log.w(TAG, "Silent sign-in unavailable: ${e.type}", e)
      null
    } catch (e: Exception) {
      Log.w(TAG, "Silent sign-in failed", e)
      null
    }
  }

  suspend fun signInInteractive(context: Context): Result<CloudAuthUser> {
    val clientId = webClientId(context)
    if (clientId.isBlank()) {
      return Result.failure(IllegalStateException("缺少 Google OAuth Web Client ID（default_web_client_id）"))
    }
    val activity =
      activityProvider?.invoke()
        ?: context.findActivity()
        ?: return Result.failure(IllegalStateException("無法取得前景畫面以啟動 Google 登入，請再試一次"))
    val credentialManager = CredentialManager.create(context.applicationContext)
    return try {
      val option =
        GetSignInWithGoogleOption.Builder(clientId)
          .build()
      val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
      val response = credentialManager.getCredential(activity, request)
      val user =
        exchangeCredential(response.credential)
          ?: return Result.failure(IllegalStateException("Google 驗證失敗，請重試"))
      Result.success(user)
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      Log.w(TAG, "Interactive Google sign-in cancelled", e)
      Result.failure(IllegalStateException("已取消 Google 登入"))
    } catch (e: NoCredentialException) {
      Log.w(TAG, "No Google account available on device", e)
      Result.failure(IllegalStateException("此裝置找不到可用的 Google 帳號，請先於系統設定登入帳號"))
    } catch (e: GetCredentialException) {
      Log.e(TAG, "Interactive sign-in failed: ${e.type}", e)
      Result.failure(IllegalStateException("Google 登入失敗（${e.type}），請確認網路與 Google Play 服務"))
    } catch (e: Exception) {
      Log.e(TAG, "Firebase Google credential exchange failed", e)
      Result.failure(e)
    }
  }

  private suspend fun exchangeCredential(credential: androidx.credentials.Credential): CloudAuthUser? {
    if (credential is CustomCredential &&
      credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
      val authCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
      val result = Firebase.auth.signInWithCredential(authCredential).await()
      return result.user?.toCloudAuthUser()
    }
    return null
  }

  suspend fun signOut(context: Context) {
    withContext(NonCancellable) {
      runCatching {
        CredentialManager.create(context.applicationContext)
          .clearCredentialState(ClearCredentialStateRequest())
      }.onFailure {
        Log.w(TAG, "Failed to clear credential state during sign-out", it)
      }
      runCatching { Firebase.auth.signOut() }
        .onFailure { Log.w(TAG, "Failed to sign out of Firebase Auth", it) }
    }
  }

  fun com.google.firebase.auth.FirebaseUser.toCloudAuthUser(): CloudAuthUser =
    CloudAuthUser(
      uid = uid,
      displayName = displayName?.takeIf { it.isNotBlank() } ?: email?.substringBefore('@') ?: "學習者",
      email = email.orEmpty(),
      photoUrl = photoUrl?.toString(),
    )
}
