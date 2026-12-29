package com.example.data.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

fun handleFirestoreError(
  exception: Exception,
  operationType: OperationType,
  path: String?,
) {
  val auth = runCatching { Firebase.auth }.getOrNull()
  val user = auth?.currentUser
  val providers = JSONArray()
  user?.providerData?.forEach { info ->
    providers.put(
      JSONObject().apply {
        put("providerId", info.providerId)
        put("email", info.email ?: JSONObject.NULL)
      }
    )
  }
  val payload =
    JSONObject().apply {
      put("error", exception.message ?: exception.javaClass.simpleName)
      put("operationType", operationType.value)
      put("path", path ?: JSONObject.NULL)
      put(
        "authInfo",
        JSONObject().apply {
          put("userId", user?.uid ?: JSONObject.NULL)
          put("email", user?.email ?: JSONObject.NULL)
          put("emailVerified", user?.isEmailVerified ?: false)
          put("providerInfo", providers)
        },
      )
    }
  Log.e("FirestoreError", payload.toString(), exception)
}
