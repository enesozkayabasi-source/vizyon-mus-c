package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.R
import com.example.data.firebase.VizyonFirestoreRepository
import com.example.data.firebase.friendlyFirestoreErrorMessage
import com.example.data.firebase.isFirestoreQuotaExceeded
import com.example.data.local.VizyonDatabase
import com.example.model.NotificationType
import com.example.model.PublicProfile
import com.example.model.sanitizeFirestoreId
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * Handles inline "Yanıtla" (RemoteInput) and "Okundu İşaretle" actions directly from the
 * Android notification shade while the app is closed or in the background.
 */
class VizyonNotificationActionReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    if (action != VizyonNotificationHelper.ACTION_MARK_READ &&
      action != VizyonNotificationHelper.ACTION_INLINE_REPLY
    ) {
      return
    }
    val appCtx = context.applicationContext
    val notifId = intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_ID).orEmpty()
    val threadNotifId = intent.getIntExtra(VizyonNotificationHelper.EXTRA_NOTIF_THREAD_ID, -1)
    val channelId =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_CHANNEL_ID)
        ?: VizyonNotificationHelper.CHANNEL_MESSAGES
    val senderId = intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_SENDER_ID).orEmpty()
    val senderName =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_SENDER_NAME)
        ?.ifBlank { null }
        ?: "Vizyon Dinleyicisi"
    val recipientId = intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_RECIPIENT_ID).orEmpty()
    val targetType = intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_TARGET_TYPE).orEmpty()
    val notifTypeRaw =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_TYPE)
        ?: NotificationType.MESSAGE.name

    val replyText =
      if (action == VizyonNotificationHelper.ACTION_INLINE_REPLY) {
        RemoteInput.getResultsFromIntent(intent)
          ?.getCharSequence(VizyonNotificationHelper.KEY_INLINE_REPLY_TEXT)
          ?.toString()
          ?.trim()
          ?.take(600)
          .orEmpty()
      } else {
        ""
      }

    if (action == VizyonNotificationHelper.ACTION_MARK_READ) {
      if (senderId.isNotBlank()) {
        VizyonNotificationHelper.cancelNotificationsForSender(appCtx, senderId)
      } else if (threadNotifId > 0) {
        runCatching { NotificationManagerCompat.from(appCtx).cancel(threadNotifId) }
      }
      if (notifId.isNotBlank()) {
        VizyonNotificationHelper.cancelSystemNotification(appCtx, notifId, null)
      }
    }

    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        withTimeoutOrNull(8_500L) {
          if (FirebaseApp.getApps(appCtx).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(appCtx) }
          }
          val auth = runCatching { Firebase.auth }.getOrNull()
          val currentUser = resolveCurrentUser(auth)
          val uid = currentUser?.uid?.takeIf { it.isNotBlank() } ?: recipientId
          if (uid.isBlank() || currentUser == null || auth == null) {
            if (action == VizyonNotificationHelper.ACTION_INLINE_REPLY && threadNotifId > 0) {
              if (uid.isNotBlank() && senderId.isNotBlank() && replyText.isNotBlank()) {
                val replyMsgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")
                NotificationDispatchGuard.enqueuePendingNotificationReply(
                  context = appCtx,
                  reply =
                    NotificationDispatchGuard.PendingNotificationReply(
                      id = replyMsgId,
                      recipientUid = uid,
                      peerId = sanitizeFirestoreId(senderId),
                      peerName = senderName,
                      replyText = replyText,
                      notificationId = notifId,
                      createdAtMs = System.currentTimeMillis()
                    )
                )
              }
              VizyonNotificationHelper.appendSelfReplyToNotification(
                context = appCtx,
                channelId = channelId,
                threadNotifId = threadNotifId,
                notificationId = notifId,
                senderId = senderId,
                senderName = senderName,
                recipientId = uid,
                targetType = targetType,
                notifTypeRaw = notifTypeRaw,
                replyBody = "Oturum doğrulanamadı • Yanıt sıraya alındı, uygulamayı açınca iletilecek",
                delivered = false
              )
            }
            return@withTimeoutOrNull
          }

          val dbId = appCtx.getString(R.string.firestore_database_id)
          val db = FirebaseFirestore.getInstance(dbId)
          val repo = VizyonFirestoreRepository(db, auth)

          if (notifId.isNotBlank()) {
            runCatching { repo.markNotificationRead(uid, notifId) }
            runCatching { VizyonDatabase.getInstance(appCtx).localLibraryDao().markNotificationRead(notifId) }
          }
          val safeSenderId = sanitizeFirestoreId(senderId)
          if (safeSenderId.isNotBlank() && safeSenderId != "vizyon_channel_probe") {
            runCatching { repo.markNotificationsFromSenderRead(uid, safeSenderId) }
            runCatching {
              VizyonDatabase.getInstance(appCtx).localLibraryDao()
                .markNotificationsFromPeerRead(safeSenderId, senderName)
            }
            runCatching { repo.markDirectChatRead(uid, safeSenderId, System.currentTimeMillis()) }
          }

          if (action == VizyonNotificationHelper.ACTION_INLINE_REPLY && replyText.isNotBlank()) {
            if (safeSenderId == "vizyon_channel_probe") {
              if (threadNotifId > 0) {
                VizyonNotificationHelper.appendSelfReplyToNotification(
                  context = appCtx,
                  channelId = channelId,
                  threadNotifId = threadNotifId,
                  notificationId = notifId,
                  senderId = safeSenderId,
                  senderName = senderName,
                  recipientId = uid,
                  targetType = targetType.ifBlank { "CHAT" },
                  notifTypeRaw = notifTypeRaw,
                  replyBody = replyText,
                  delivered = true
                )
              }
              return@withTimeoutOrNull
            }
            if (safeSenderId.isBlank()) {
              return@withTimeoutOrNull
            }
            if (NotificationDispatchGuard.isSenderBlocked(appCtx, uid, safeSenderId)) {
              if (threadNotifId > 0) {
                VizyonNotificationHelper.appendSelfReplyToNotification(
                  context = appCtx,
                  channelId = channelId,
                  threadNotifId = threadNotifId,
                  notificationId = notifId,
                  senderId = safeSenderId,
                  senderName = senderName,
                  recipientId = uid,
                  targetType = targetType.ifBlank { "CHAT" },
                  notifTypeRaw = notifTypeRaw,
                  replyBody = "Engellenen kullanıcıya yanıt gönderilemez.",
                  delivered = false
                )
              }
              return@withTimeoutOrNull
            }

            // Read ONLY from local Firestore cache / SharedPreferences — zero server reads!
            val cachedMe = NotificationDispatchGuard.getCachedUserIdentity(appCtx, uid)
            val userCacheSnap =
              runCatching { db.collection("users").document(uid).get(Source.CACHE).await() }.getOrNull()
            val myName =
              userCacheSnap?.getString("displayName")?.takeIf { it.isNotBlank() }
                ?: cachedMe?.displayName?.takeIf { it.isNotBlank() }
                ?: currentUser.displayName?.takeIf { it.isNotBlank() }
                ?: "Vizyon Dinleyicisi"
            val myHandle =
              userCacheSnap?.getString("handle")?.takeIf { it.isNotBlank() }
                ?: cachedMe?.handle?.takeIf { it.isNotBlank() }
                ?: "@vizyon"
            val myAvatar =
              userCacheSnap?.getString("photoUrl")?.takeIf { it.isNotBlank() }
                ?: cachedMe?.avatarUrl.orEmpty()

            val cachedPeer = NotificationDispatchGuard.getCachedPeerIdentity(appCtx, safeSenderId)
            val peerCacheSnap =
              runCatching {
                db.collection("public_profiles").document(safeSenderId).get(Source.CACHE).await()
              }.getOrNull()
            val peerProfile =
              PublicProfile(
                id = safeSenderId,
                userId = safeSenderId,
                displayName =
                  peerCacheSnap?.getString("displayName")?.takeIf { it.isNotBlank() }
                    ?: cachedPeer?.displayName?.takeIf { it.isNotBlank() }
                    ?: senderName,
                handle =
                  peerCacheSnap?.getString("handle")?.takeIf { it.isNotBlank() }
                    ?: cachedPeer?.handle?.takeIf { it.isNotBlank() }
                    ?: "@vizyon",
                photoUrl =
                  peerCacheSnap?.getString("photoUrl")?.takeIf { it.isNotBlank() }
                    ?: cachedPeer?.avatarUrl.orEmpty(),
                chatPrivacy = peerCacheSnap?.getString("chatPrivacy").orEmpty()
              )

            val replyMsgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")
            val sendRes =
              repo.sendDirectMessage(
                senderId = uid,
                senderName = myName,
                senderHandle = myHandle,
                senderAvatarUrl = myAvatar,
                peer = peerProfile,
                text = replyText,
                messageId = replyMsgId
              )

            if (sendRes.isSuccess) {
              runCatching {
                com.example.util.VizyonChatHideHelper.unhideChatThread(appCtx, uid, safeSenderId)
                repo.sendNotification(
                  recipientUserId = safeSenderId,
                  senderId = uid,
                  senderName = myName,
                  senderHandle = myHandle,
                  senderAvatarUrl = myAvatar,
                  type = NotificationType.MESSAGE,
                  message = replyText.take(120),
                  targetType = "CHAT",
                  targetId = uid
                )
              }
              if (threadNotifId > 0) {
                VizyonNotificationHelper.appendSelfReplyToNotification(
                  context = appCtx,
                  channelId = channelId,
                  threadNotifId = threadNotifId,
                  notificationId = notifId,
                  senderId = safeSenderId,
                  senderName = peerProfile.displayName,
                  recipientId = uid,
                  targetType = targetType.ifBlank { "CHAT" },
                  notifTypeRaw = notifTypeRaw,
                  replyBody = replyText,
                  delivered = true
                )
              }
              runCatching { repo.markNotificationsFromSenderRead(uid, safeSenderId) }
            } else if (threadNotifId > 0) {
              val err = sendRes.exceptionOrNull()
              val fsCode = (err as? FirebaseFirestoreException)?.code
              val shouldQueue =
                isFirestoreQuotaExceeded(err) ||
                  fsCode == FirebaseFirestoreException.Code.UNAVAILABLE ||
                  fsCode == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
              if (shouldQueue) {
                NotificationDispatchGuard.enqueuePendingNotificationReply(
                  context = appCtx,
                  reply =
                    NotificationDispatchGuard.PendingNotificationReply(
                      id = replyMsgId,
                      recipientUid = uid,
                      peerId = safeSenderId,
                      peerName = peerProfile.displayName.ifBlank { senderName },
                      replyText = replyText,
                      notificationId = notifId,
                      createdAtMs = System.currentTimeMillis()
                    )
                )
              }
              val statusNote =
                when {
                  isFirestoreQuotaExceeded(err) ->
                    "Bulut kotası dolu • Yanıt sıraya alındı ($replyText)"
                  shouldQueue ->
                    "Bağlantı yok • Yanıt sıraya alındı ($replyText)"
                  else ->
                    "Gönderilemedi: ${friendlyFirestoreErrorMessage(err, "Yanıt iletilemedi.")}"
                }
              VizyonNotificationHelper.appendSelfReplyToNotification(
                context = appCtx,
                channelId = channelId,
                threadNotifId = threadNotifId,
                notificationId = notifId,
                senderId = safeSenderId,
                senderName = senderName,
                recipientId = uid,
                targetType = targetType.ifBlank { "CHAT" },
                notifTypeRaw = notifTypeRaw,
                replyBody = statusNote,
                delivered = false
              )
            }
          }
        }
      } catch (t: Throwable) {
        Log.w("VizyonNotifAction", "Notification action failed", t)
      } finally {
        pendingResult.finish()
      }
    }
  }

  private suspend fun resolveCurrentUser(auth: FirebaseAuth?): FirebaseUser? {
    if (auth == null) return null
    auth.currentUser?.let { return it }
    return withTimeoutOrNull(2500L) {
      callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { fbAuth ->
          val user = fbAuth.currentUser
          if (user != null) {
            trySend(user)
          }
        }
        auth.addAuthStateListener(listener)
        auth.currentUser?.let { trySend(it) }
        awaitClose { auth.removeAuthStateListener(listener) }
      }.firstOrNull()
    }
  }
}
