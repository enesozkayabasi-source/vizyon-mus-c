package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
  }

private fun List<Signature>.toDistinctSha1s(): List<String> =
  mapNotNull { sig ->
    runCatching {
      MessageDigest.getInstance("SHA-1")
        .digest(sig.toByteArray())
        .joinToString(":") { "%02X".format(it) }
    }.getOrNull()
  }.distinct()

@Suppress("DEPRECATION")
private fun getAppSigningSha1(context: Context): String? =
  runCatching {
    val pm = context.packageManager
    val pkg = context.packageName
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
        ?: return@runCatching null
      val activeHashes = (info.apkContentsSigners?.toList() ?: emptyList()).toDistinctSha1s()
      val historyHashes =
        (info.signingCertificateHistory?.toList() ?: emptyList())
          .toDistinctSha1s()
          .filterNot { it in activeHashes }
      when {
        activeHashes.isNotEmpty() && historyHashes.isNotEmpty() ->
          "${activeHashes.joinToString(" / ")} | Geçmiş: ${historyHashes.joinToString(" / ")}"
        activeHashes.isNotEmpty() -> activeHashes.joinToString(" / ")
        historyHashes.isNotEmpty() -> "Geçmiş: ${historyHashes.joinToString(" / ")}"
        else -> null
      }
    } else {
      val legacy = (pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures?.toList() ?: emptyList())
        .toDistinctSha1s()
      legacy.takeIf { it.isNotEmpty() }?.joinToString(" / ")
    }
  }.getOrNull()

private fun getWebClientIdPrefix(context: Context): String? =
  runCatching { context.getString(R.string.default_web_client_id).take(24) }.getOrNull()

private fun isPlainUserCancellation(detail: String): Boolean {
  if (detail.isBlank()) return true
  val lower = detail.lowercase()
  val hasErrorIndicator =
    listOf(
      "28444",
      "developer",
      "whitelisted",
      "cannot find",
      "no credential",
      "sha",
      "oauth",
      "[10]",
      "10:",
      "[16]",
      "16:",
      "network",
      "apiexception",
      "failed",
      "error",
      "reauth",
      "mismatch",
      "unsupported",
      "configuration"
    ).any { it in lower }
  if (hasErrorIndicator) return false
  return "cancel" in lower || "dismiss" in lower || "iptal" in lower
}

private fun isWebFlowCancellation(error: Throwable): Boolean {
  if (error is FirebaseAuthException) {
    if (error.errorCode == "ERROR_WEB_CONTEXT_CANCELED") return true
  }
  val lower = (error.message ?: "").lowercase()
  return "canceled" in lower || "cancelled" in lower || "closed" in lower
}

private fun formatAuthDiagnosticError(
  context: Context,
  prefix: String,
  primaryDetail: String,
  fallbackDetail: String? = null
): String {
  val sha1 = getAppSigningSha1(context)
  val webPrefix = getWebClientIdPrefix(context)
  val body =
    if (!fallbackDetail.isNullOrBlank()) {
      "$primaryDetail | Tarayıcı: $fallbackDetail"
    } else {
      primaryDetail
    }
  val meta =
    buildList {
      add("Paket: ${context.packageName}")
      if (!sha1.isNullOrBlank()) add("SHA-1: $sha1")
      if (!webPrefix.isNullOrBlank()) add("WebID: $webPrefix...")
    }.joinToString(" | ")
  return "$prefix: $body\n($meta)"
}

private fun buildGoogleOAuthProvider(loginHint: String? = null): OAuthProvider {
  val builder = OAuthProvider.newBuilder("google.com")
  builder.setScopes(listOf("email", "profile"))
  val params = mutableMapOf("prompt" to "select_account")
  if (!loginHint.isNullOrBlank()) {
    params["login_hint"] = loginHint
  }
  builder.addCustomParameters(params)
  return builder.build()
}

private suspend fun performGoogleWebSignIn(activity: Activity) {
  val provider = buildGoogleOAuthProvider()
  Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
}

private suspend fun performGoogleWebReauth(activity: Activity) {
  val currentUser = Firebase.auth.currentUser
  val provider = buildGoogleOAuthProvider(loginHint = currentUser?.email)
  if (currentUser != null) {
    currentUser.startActivityForReauthenticateWithProvider(activity, provider).await()
  } else {
    Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
  }
}

fun isRecentLoginFresh(user: FirebaseUser?, maxAgeMillis: Long = 5 * 60 * 1000L): Boolean {
  val lastSignIn = user?.metadata?.lastSignInTimestamp ?: return false
  if (lastSignIn <= 0L) return false
  return (System.currentTimeMillis() - lastSignIn) <= maxAgeMillis
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope
) {
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onUnauthenticated()
      return
    }
  val targetContext = context.findActivity() ?: context
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(targetContext, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      Log.w(AUTH_TAG, "Auto sign-in skipped or unavailable: ${t.message}")
      onUnauthenticated()
    }
  }
}

fun onGoogleWebSignInClicked(
  context: Context,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {}
) {
  val activity = context.findActivity()
  if (activity == null) {
    onAuthError("Tarayıcı giriş ekranı başlatılamadı.")
    return
  }
  scope.launch {
    try {
      performGoogleWebSignIn(activity)
      onAuthSuccess()
    } catch (ce: CancellationException) {
      throw ce
    } catch (wt: Throwable) {
      Log.e(AUTH_TAG, "Web Google Sign-In failed", wt)
      if (isWebFlowCancellation(wt)) {
        onAuthCancelled()
      } else {
        val detail = wt.localizedMessage ?: wt.message ?: "Tarayıcı girişi başarısız oldu."
        onAuthError(formatAuthDiagnosticError(activity, "Google tarayıcı giriş hatası", detail))
      }
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {}
) {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onAuthError("Google Giriş yapılandırması eksik: default_web_client_id bulunamadı")
      return
    }
  val activity = context.findActivity()
  if (activity == null) {
    onAuthError("Oturum açma ekranı başlatılamadı.")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    var primaryErrorDetail: String? = null
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
        return@launch
      } else {
        primaryErrorDetail = "Beklenmeyen kimlik doğrulama türü."
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      val detail = (e.errorMessage?.toString() ?: e.message).orEmpty().trim()
      Log.w(AUTH_TAG, "Google Sign-In flow cancelled or rejected: $detail", e)
      if (isPlainUserCancellation(detail)) {
        onAuthCancelled()
        return@launch
      }
      primaryErrorDetail = detail.ifBlank { "[16] Credential Manager reddetti" }
    } catch (t: Throwable) {
      Log.w(AUTH_TAG, "Google Sign-In Credential Manager failed, falling back to web OAuth: ${t.message}", t)
      primaryErrorDetail = t.localizedMessage ?: t.message ?: t.javaClass.simpleName
    }

    // Fallback: Chrome Custom Tab Firebase OAuthProvider("google.com")
    // Bypasses Play Services Credential Manager [16] Account reauth failed / [10] / HMS issues
    // and signs into the exact same Google FirebaseUser account.
    try {
      Log.i(AUTH_TAG, "Attempting Google Web OAuth fallback after Credential Manager error: $primaryErrorDetail")
      performGoogleWebSignIn(activity)
      onAuthSuccess()
    } catch (ce: CancellationException) {
      throw ce
    } catch (wt: Throwable) {
      Log.e(AUTH_TAG, "Google Web OAuth fallback also failed", wt)
      if (isWebFlowCancellation(wt)) {
        onAuthCancelled()
      } else {
        val webDetail = wt.localizedMessage ?: wt.message ?: wt.javaClass.simpleName
        onAuthError(
          formatAuthDiagnosticError(
            context = activity,
            prefix = "Google oturum açma reddedildi",
            primaryDetail = primaryErrorDetail ?: "Giriş başarısız",
            fallbackDetail = webDetail
          )
        )
      }
    }
  }
}

fun reauthenticateWithGoogle(
  context: Context,
  credentialManager: CredentialManager,
  onReauthSuccess: () -> Unit,
  onReauthError: (String) -> Unit,
  scope: CoroutineScope,
  onReauthCancelled: () -> Unit = {}
) {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      onReauthError("Google kimlik yapılandırması bulunamadı.")
      return
    }
  val activity = context.findActivity()
  if (activity == null) {
    onReauthError("Doğrulama ekranı başlatılamadı.")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    var primaryErrorDetail: String? = null
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null) {
          val activeEmail = currentUser.email.orEmpty()
          val selectedEmail = googleCred.id
          if (activeEmail.isNotBlank() &&
            selectedEmail.isNotBlank() &&
            !activeEmail.equals(selectedEmail, ignoreCase = true)
          ) {
            onReauthError("Güvenlik doğrulaması için lütfen aktif hesap ($activeEmail) ile devam edin.")
            return@launch
          }
          currentUser.reauthenticate(GoogleAuthProvider.getCredential(googleCred.idToken, null)).await()
        } else {
          Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null)).await()
        }
        onReauthSuccess()
        return@launch
      } else {
        primaryErrorDetail = "Beklenmeyen kimlik doğrulama türü."
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      val detail = (e.errorMessage?.toString() ?: e.message).orEmpty().trim()
      Log.w(AUTH_TAG, "Google re-auth cancelled or rejected: $detail", e)
      if (isPlainUserCancellation(detail)) {
        onReauthCancelled()
        return@launch
      }
      primaryErrorDetail = detail.ifBlank { "[16] Credential Manager reddetti" }
    } catch (t: Throwable) {
      Log.w(AUTH_TAG, "Google re-auth Credential Manager failed, falling back to web OAuth: ${t.message}", t)
      primaryErrorDetail = t.localizedMessage ?: t.message ?: t.javaClass.simpleName
    }

    try {
      performGoogleWebReauth(activity)
      onReauthSuccess()
    } catch (ce: CancellationException) {
      throw ce
    } catch (wt: Throwable) {
      Log.e(AUTH_TAG, "Google re-auth Web OAuth fallback failed", wt)
      if (isWebFlowCancellation(wt)) {
        onReauthCancelled()
      } else if (wt is FirebaseAuthException && wt.errorCode == "ERROR_USER_MISMATCH") {
        val activeEmail = Firebase.auth.currentUser?.email.orEmpty()
        val suffix = if (activeEmail.isNotBlank()) " ($activeEmail)" else ""
        onReauthError("Güvenlik doğrulaması için lütfen aktif hesap$suffix ile devam edin.")
      } else {
        val webDetail = wt.localizedMessage ?: wt.message ?: wt.javaClass.simpleName
        onReauthError(
          formatAuthDiagnosticError(
            context = activity,
            prefix = "Google doğrulama reddedildi",
            primaryDetail = primaryErrorDetail ?: "Doğrulama başarısız",
            fallbackDetail = webDetail
          )
        )
      }
    }
  }
}

suspend fun clearCredentialStateSafely(credentialManager: CredentialManager) {
  withContext(NonCancellable) {
    try {
      credentialManager.clearCredentialState(ClearCredentialStateRequest())
    } catch (e: Exception) {
      Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
    }
  }
}

fun signOutUser(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {}
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}
