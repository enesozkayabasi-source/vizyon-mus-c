package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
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
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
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

@Suppress("DEPRECATION")
private fun getAppSigningSha1(context: Context): String? =
  runCatching {
      val pm = context.packageManager
      val pkg = context.packageName
      val signatures =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
          if (info == null) {
            emptyArray()
          } else {
            val active = info.apkContentsSigners
            if (!active.isNullOrEmpty()) active else info.signingCertificateHistory ?: emptyArray()
          }
        } else {
          pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
        }
      val hashes =
        signatures
          .mapNotNull { sig ->
            runCatching {
                MessageDigest.getInstance("SHA-1")
                  .digest(sig.toByteArray())
                  .joinToString(":") { "%02X".format(it) }
              }
              .getOrNull()
          }
          .distinct()
      hashes.takeIf { it.isNotEmpty() }?.joinToString(" / ")
    }
    .getOrNull()

private fun isPlainUserCancellation(detail: String): Boolean {
  if (detail.isBlank()) return true
  val lower = detail.lowercase()
  val hasErrorIndicator =
    listOf("28444", "developer", "whitelisted", "cannot find", "no credential", "sha", "oauth", "10:", "16:", "network", "apiexception", "failed", "error", "reauth")
      .any { it in lower }
  if (hasErrorIndicator) return false
  return "cancel" in lower || "dismiss" in lower || "iptal" in lower
}

private fun isReauthError(detail: String): Boolean {
  val lower = detail.lowercase()
  return "16:" in lower || "reauth" in lower
}

private fun formatAuthDiagnosticError(context: Context, prefix: String, detail: String): String {
  val sha1 = getAppSigningSha1(context)
  return if (!sha1.isNullOrBlank()) {
    "$prefix: $detail\n(Paket: ${context.packageName} | SHA-1: $sha1)"
  } else {
    "$prefix: $detail"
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

private suspend fun tryGoogleIdFallback(
  activity: Activity,
  credentialManager: CredentialManager,
  clientId: String
): GoogleIdTokenCredential? {
  val fallbackOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(false)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(false)
      .build()
  val fallbackRequest = GetCredentialRequest.Builder().addCredentialOption(fallbackOption).build()
  val cred = credentialManager.getCredential(activity, fallbackRequest).credential
  return if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
    GoogleIdTokenCredential.createFrom(cred.data)
  } else {
    null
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
      if (isPlainUserCancellation(detail)) {
        onAuthCancelled()
        return@launch
      }
      if (isReauthError(detail)) {
        try {
          val fallbackCred = tryGoogleIdFallback(activity, credentialManager, clientId)
          if (fallbackCred != null) {
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(fallbackCred.idToken, null)).await()
            onAuthSuccess()
            return@launch
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (fe: GetCredentialCancellationException) {
          val fDetail = (fe.errorMessage?.toString() ?: fe.message).orEmpty().trim()
          if (isPlainUserCancellation(fDetail)) {
            onAuthCancelled()
            return@launch
          }
          Log.w(AUTH_TAG, "Google ID fallback also failed: $fDetail", fe)
        } catch (ft: Throwable) {
          Log.w(AUTH_TAG, "Google ID fallback error: ${ft.message}", ft)
        }
      }
      onAuthError(formatAuthDiagnosticError(activity, "Google oturum açma reddedildi", detail))
    } catch (t: Throwable) {
      Log.e(AUTH_TAG, "Google Sign-In failed", t)
      val msg = t.localizedMessage ?: "Giriş başarısız oldu."
      onAuthError(formatAuthDiagnosticError(activity, "Google oturum açma hatası", msg))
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
      if (isPlainUserCancellation(detail)) {
        onReauthCancelled()
        return@launch
      }
      if (isReauthError(detail)) {
        try {
          val googleCred = tryGoogleIdFallback(activity, credentialManager, clientId)
          if (googleCred != null) {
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
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (fe: GetCredentialCancellationException) {
          val fDetail = (fe.errorMessage?.toString() ?: fe.message).orEmpty().trim()
          if (isPlainUserCancellation(fDetail)) {
            onReauthCancelled()
            return@launch
          }
          Log.w(AUTH_TAG, "Google re-auth fallback failed: $fDetail", fe)
        } catch (ft: Throwable) {
          Log.w(AUTH_TAG, "Google re-auth fallback error: ${ft.message}", ft)
        }
      }
      onReauthError(formatAuthDiagnosticError(activity, "Google doğrulama reddedildi", detail))
    } catch (t: Throwable) {
      Log.e(AUTH_TAG, "Google re-auth failed", t)
      onReauthError(formatAuthDiagnosticError(activity, "Kimlik doğrulama hatası", t.localizedMessage ?: "Kimlik doğrulama başarısız oldu."))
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
