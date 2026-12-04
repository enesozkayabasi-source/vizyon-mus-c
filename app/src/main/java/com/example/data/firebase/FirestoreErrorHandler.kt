package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write")
}

fun handleFirestoreError(
  exception: Throwable,
  operationType: OperationType,
  path: String?
): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError =
    causes.firstOrNull { it is FirebaseFirestoreException }
      ?: causes.firstOrNull { it !is CancellationException }
      ?: exception

  val currentUser = Firebase.auth.currentUser
  val providerInfoList =
    currentUser?.providerData?.map { provider ->
      JSONObject().apply {
        put("providerId", provider.providerId)
        put("email", provider.email)
      }
    } ?: emptyList()

  val authInfoJson =
    JSONObject().apply {
      put("userId", currentUser?.uid)
      put("email", currentUser?.email)
      put("emailVerified", currentUser?.isEmailVerified)
      put("tenantId", currentUser?.tenantId)
      put("providerInfo", JSONArray(providerInfoList))
    }

  val errorInfoJson =
    JSONObject().apply {
      put("error", rootError.message ?: rootError.toString())
      put("operationType", operationType.value)
      put("path", path)
      put("authInfo", authInfoJson)
    }

  val jsonString = errorInfoJson.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString")
  return jsonString
}

fun isFirestoreQuotaExceeded(exception: Throwable?): Boolean {
  if (exception == null) return false
  val chain = generateSequence(exception) { it.cause }
  return chain.any { t ->
    (t is FirebaseFirestoreException && t.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED) ||
      (t.message?.contains("RESOURCE_EXHAUSTED", ignoreCase = true) == true) ||
      (t.message?.contains("Quota limit exceeded", ignoreCase = true) == true) ||
      (t.message?.contains("Quota exceeded", ignoreCase = true) == true)
  }
}

fun isFirestoreTerminalError(exception: Throwable?): Boolean {
  if (exception == null) return false
  if (isFirestoreQuotaExceeded(exception)) return true
  val chain = generateSequence(exception) { it.cause }
  return chain.any { t ->
    t is FirebaseFirestoreException &&
      (t.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
        t.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
        t.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION)
  }
}

fun friendlyFirestoreErrorMessage(
  exception: Throwable?,
  fallback: String = "İşlem tamamlanamadı.",
  quotaMessage: String = "Günlük bulut okuma kotası geçici olarak doldu. Lütfen biraz sonra tekrar dene."
): String {
  if (exception == null) return fallback
  if (isFirestoreQuotaExceeded(exception)) return quotaMessage
  val chain = generateSequence(exception) { it.cause }
  val fsEx = chain.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
  if (fsEx != null) {
    return when (fsEx.code) {
      FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Bu işlem için yetkin yok veya kullanıcı seni engellemiş olabilir."
      FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Devam etmek için Google hesabınla oturum açmalısın."
      FirebaseFirestoreException.Code.UNAVAILABLE,
      FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "Bağlantı zaman aşımına uğradı. İnternetini kontrol edip tekrar dene."
      else -> fallback
    }
  }
  val msg = exception.localizedMessage?.trim().orEmpty()
  return if (msg.isBlank() || msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) || msg.length > 160) {
    fallback
  } else {
    msg
  }
}

