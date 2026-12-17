package com.example.ui.auth

import android.app.Activity
import android.content.Context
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
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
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

private fun isPlainUserCancellation(detail: String): Boolean {
  if (detail.isBlank()) return true
  val lower = detail.lowercase()
  val hasErrorIndicator =
    listOf("28444", "developer", "whitelisted", "cannot find", "no credential", "sha", "oauth", "10:", "16:", "network", "apiexception", "failed", "error")
      .any { it in lower }
  if (hasErrorIndicator) return false
  return "cancel" in lower || "dismiss" in lower || "iptal" in lower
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
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Beklenmeyen kimlik doğrulama türü.")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      val detail = (e.errorMessage?.toString() ?: e.message).orEmpty().trim()
      Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: $detail", e)
      if (!isPlainUserCancellation(detail)) {
        onAuthError("Google oturum açma reddedildi: $detail")
      } else {
        onAuthCancelled()
      }
    } catch (t: Throwable) {
      Log.e(AUTH_TAG, "Google Sign-In failed", t)
      onAuthError(t.localizedMessage ?: "Giriş başarısız oldu.")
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
      } else {
        onReauthError("Beklenmeyen kimlik doğrulama türü.")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: GetCredentialCancellationException) {
      val detail = (e.errorMessage?.toString() ?: e.message).orEmpty().trim()
      Log.w(AUTH_TAG, "Google re-auth cancelled: $detail", e)
      if (!isPlainUserCancellation(detail)) {
        onReauthError("Google doğrulama reddedildi: $detail")
      } else {
        onReauthCancelled()
      }
    } catch (t: Throwable) {
      Log.e(AUTH_TAG, "Google re-auth failed", t)
      onReauthError(t.localizedMessage ?: "Kimlik doğrulama başarısız oldu.")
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
