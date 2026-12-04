package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.model.NotificationType
import com.example.model.UserNotification
import com.example.model.sanitizeFirestoreId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object VizyonNotificationHelper {
  const val CHANNEL_ID = "vizyon_social_channel_v6"
  const val CHANNEL_FOLLOWS = "vizyon_social_follows_v6"
  const val CHANNEL_REACTIONS = "vizyon_social_reactions_v6"
  const val CHANNEL_STORIES = "vizyon_social_stories_v6"
  const val CHANNEL_MESSAGES = "vizyon_social_messages_v6"

  private val LEGACY_CHANNEL_IDS = listOf(
    "vizyon_social_channel",
    "vizyon_social_follows",
    "vizyon_social_reactions",
    "vizyon_social_stories",
    "vizyon_social_messages",
    "vizyon_social_channel_v2",
    "vizyon_social_follows_v2",
    "vizyon_social_reactions_v2",
    "vizyon_social_stories_v2",
    "vizyon_social_messages_v2",
    "vizyon_social_channel_v3",
    "vizyon_social_follows_v3",
    "vizyon_social_reactions_v3",
    "vizyon_social_stories_v3",
    "vizyon_social_messages_v3",
    "vizyon_social_channel_v4",
    "vizyon_social_follows_v4",
    "vizyon_social_reactions_v4",
    "vizyon_social_stories_v4",
    "vizyon_social_messages_v4",
    "vizyon_social_channel_v5",
    "vizyon_social_follows_v5",
    "vizyon_social_reactions_v5",
    "vizyon_social_stories_v5",
    "vizyon_social_messages_v5",
    "vizyon_bg_sync_status_v1"
  )

  private const val CHANNEL_GROUP_SOCIAL = "vizyon_group_social"
  private const val MAX_MESSAGING_STYLE_HISTORY = 6
  private const val HISTORY_PREFS_NAME = "vizyon_notif_msg_history"
  const val MIN_SOUND_COOLDOWN_MS = 1150L

  const val ACTION_MARK_READ = "com.vizyon.music.NOTIF_MARK_READ"
  const val ACTION_INLINE_REPLY = "com.vizyon.music.NOTIF_INLINE_REPLY"
  const val KEY_INLINE_REPLY_TEXT = "vizyon_inline_reply_text"

  const val EXTRA_NOTIF_ID = "extra_notif_id"
  const val EXTRA_NOTIF_TARGET_TYPE = "extra_notif_target_type"
  const val EXTRA_NOTIF_TARGET_ID = "extra_notif_target_id"
  const val EXTRA_NOTIF_TRACK_ID = "extra_notif_track_id"
  const val EXTRA_NOTIF_SENDER_ID = "extra_notif_sender_id"
  const val EXTRA_NOTIF_TYPE = "extra_notif_type"
  const val EXTRA_NOTIF_THREAD_ID = "extra_notif_thread_id"
  const val EXTRA_NOTIF_CHANNEL_ID = "extra_notif_channel_id"
  const val EXTRA_NOTIF_SENDER_NAME = "extra_notif_sender_name"
  const val EXTRA_NOTIF_RECIPIENT_ID = "extra_notif_recipient_id"

  internal data class MessagingHistoryEntry(
    val senderName: String,
    val body: String,
    val timestampMs: Long,
    val isMe: Boolean = false
  )

  private val postMutex = Mutex()
  private val fastPostLock = Any()
  private val historyLock = Any()
  private val avatarCacheLock = Any()
  private val avatarBitmapCache = object : LinkedHashMap<String, Bitmap>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > 24
  }
  private val senderMessageHistory = mutableMapOf<String, MutableList<MessagingHistoryEntry>>()
  @Volatile private var lastPostedWallClockMs: Long = 0L
  private val notifScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val clockFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
  }

  private fun customSoundUri(context: Context): Uri {
    val hasRawChime =
      runCatching {
        context.resources.openRawResourceFd(R.raw.vizyon_notify_chime)?.use { true } ?: false
      }.getOrDefault(false)
    return if (hasRawChime) {
      Uri.parse("android.resource://${context.packageName}/${R.raw.vizyon_notify_chime}")
    } else {
      RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }
  }

  fun ensureChannel(context: Context, requiredChannelId: String? = null) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      if (requiredChannelId != null && manager.getNotificationChannel(requiredChannelId) != null) {
        return
      }
      runCatching {
        manager.createNotificationChannelGroup(
          NotificationChannelGroup(CHANNEL_GROUP_SOCIAL, "Vizyon Sosyal Topluluk")
        )
      }
      if (!NotificationDispatchGuard.isLegacyChannelsPruned(context)) {
        LEGACY_CHANNEL_IDS.forEach { oldId ->
          runCatching { manager.deleteNotificationChannel(oldId) }
        }
        NotificationDispatchGuard.markLegacyChannelsPruned(context)
      }
      val chimeUri = customSoundUri(context)
      val audioAttrs =
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_NOTIFICATION)
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .build()

      val channels = listOf(
        NotificationChannel(
          CHANNEL_ID,
          "Genel Sosyal Bildirimler",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          group = CHANNEL_GROUP_SOCIAL
          description = "Genel dinleyici etkileşimleri"
          setSound(chimeUri, audioAttrs)
          enableVibration(true)
          setShowBadge(true)
        },
        NotificationChannel(
          CHANNEL_FOLLOWS,
          "Takipçiler ve İstekler",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          group = CHANNEL_GROUP_SOCIAL
          description = "Seni takip edenler ve gelen takip istekleri"
          setSound(chimeUri, audioAttrs)
          enableVibration(true)
          setShowBadge(true)
        },
        NotificationChannel(
          CHANNEL_REACTIONS,
          "Beğeni, Yorum ve Paylaşımlar",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          group = CHANNEL_GROUP_SOCIAL
          description = "Paylaşımlarına gelen beğeni, yorum ve yeniden paylaşımlar"
          setSound(chimeUri, audioAttrs)
          enableVibration(true)
          setShowBadge(true)
        },
        NotificationChannel(
          CHANNEL_STORIES,
          "Müzik Hikayeleri",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          group = CHANNEL_GROUP_SOCIAL
          description = "Takip ettiğin dinleyicilerin paylaştığı yeni hikaye kartları"
          setSound(chimeUri, audioAttrs)
          enableVibration(true)
          setShowBadge(true)
        },
        NotificationChannel(
          CHANNEL_MESSAGES,
          "Doğrudan ve Sesli Mesajlar",
          NotificationManager.IMPORTANCE_HIGH
        ).apply {
          group = CHANNEL_GROUP_SOCIAL
          description = "Dinleyicilerden gelen metin, şarkı, sesli mesaj ve mesaj istekleri"
          setSound(chimeUri, audioAttrs)
          enableVibration(true)
          setShowBadge(true)
        }
      )
      channels.forEach { ch ->
        if (manager.getNotificationChannel(ch.id) == null) {
          runCatching { manager.createNotificationChannel(ch) }
        }
      }
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun cleanDisplayNameOnly(senderName: String): String {
    val cleaned =
      senderName
        .replace(Regex("\\s*\\(@[^)]*\\)"), "")
        .replace(Regex("@[A-Za-z0-9_.-]+"), "")
        .trim()
    return cleaned.ifBlank { "Vizyon Dinleyicisi" }
  }

  fun sanitizeNotificationMessage(notification: UserNotification): String {
    val displayName = cleanDisplayNameOnly(notification.senderName)
    var body =
      notification.message
        .replace(Regex("\\s*\\(@[^)]*\\)"), "")
        .trim()

    if (notification.senderHandle.isNotBlank()) {
      body = body.replace(notification.senderHandle, "").trim()
    }
    body = body.replace(Regex("\\s{2,}"), " ").trim()

    val colonPrefix = "$displayName:"
    val commaPrefix = "$displayName,"
    body =
      when {
        body.startsWith(colonPrefix, ignoreCase = true) ->
          body.removeRange(0, colonPrefix.length).trim()
        body.startsWith(commaPrefix, ignoreCase = true) ->
          body.removeRange(0, commaPrefix.length).trim().replaceFirstChar { it.uppercase() }
        body.startsWith("$displayName ", ignoreCase = true) ->
          body.removeRange(0, displayName.length).trim().replaceFirstChar { it.uppercase() }
        else -> body
      }

    if (body.isBlank()) {
      val type = NotificationType.fromRaw(notification.type)
      body =
        when (type) {
          NotificationType.FOLLOW -> "Seni takip etmeye başladı"
          NotificationType.FOLLOW_REQUEST -> "Sana takip isteği gönderdi"
          NotificationType.LIKE -> "Paylaştığın parçayı beğendi"
          NotificationType.COMMENT -> "Paylaşımına yorum yaptı"
          NotificationType.REPOST -> "Paylaşımını yeniden paylaştı"
          NotificationType.STORY -> "Yeni bir müzik hikayesi paylaştı"
          NotificationType.STORY_LIKE -> "Müzik hikayeni beğendi ❤️"
          NotificationType.MESSAGE_REQUEST -> "Sana bir mesaj isteği gönderdi"
          NotificationType.VOICE_MESSAGE -> "Sana bir sesli mesaj gönderdi"
          NotificationType.MESSAGE ->
            if (notification.trackTitle.isNotBlank()) "Sana bir şarkı önerdi"
            else "Sana yeni bir mesaj gönderdi"
        }
    }
    return body
  }

  fun notificationSystemId(notificationId: String): Int =
    abs(notificationId.hashCode()).coerceAtLeast(100)

  fun clearAllHistory(context: Context? = null) {
    synchronized(historyLock) {
      senderMessageHistory.clear()
      context?.applicationContext
        ?.getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
        ?.edit()
        ?.clear()
        ?.apply()
    }
  }

  fun channelForType(type: NotificationType): String =
    when (type) {
      NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST -> CHANNEL_FOLLOWS
      NotificationType.STORY, NotificationType.STORY_LIKE -> CHANNEL_STORIES
      NotificationType.MESSAGE,
      NotificationType.VOICE_MESSAGE,
      NotificationType.MESSAGE_REQUEST -> CHANNEL_MESSAGES
      NotificationType.LIKE, NotificationType.COMMENT, NotificationType.REPOST -> CHANNEL_REACTIONS
    }

  fun threadNotificationId(channelId: String, senderKey: String): Int =
    notificationSystemId("thread_${channelId}_${senderKey}")

  internal fun buildVizyonNotificationSubText(badgeLabel: String, clockLabel: String): String =
    if (clockLabel.isNotBlank()) "Vizyon Stüdyo • $badgeLabel • $clockLabel"
    else "Vizyon Stüdyo • $badgeLabel"

  fun cancelSystemNotification(context: Context, notificationId: String, notification: UserNotification? = null) {
    val appCtx = context.applicationContext
    val mgr = NotificationManagerCompat.from(appCtx)
    if (notificationId.isNotBlank()) {
      runCatching { mgr.cancel(notificationSystemId(notificationId)) }
    }
    if (notification != null) {
      val type = NotificationType.fromRaw(notification.type)
      val channelId = channelForType(type)
      val senderKey = notification.senderId.ifBlank { cleanDisplayNameOnly(notification.senderName) }
      val threadKey = "${channelId}_${senderKey}"
      synchronized(historyLock) {
        senderMessageHistory.remove(threadKey)
        appCtx.getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
          .edit()
          .remove(threadKey)
          .apply()
      }
      runCatching { mgr.cancel(threadNotificationId(channelId, senderKey)) }
    }
  }

  fun cancelNotificationsForSender(context: Context, senderId: String) {
    if (senderId.isBlank()) return
    val appCtx = context.applicationContext
    val mgr = NotificationManagerCompat.from(appCtx)
    val allChannels = listOf(CHANNEL_ID, CHANNEL_FOLLOWS, CHANNEL_REACTIONS, CHANNEL_STORIES, CHANNEL_MESSAGES)
    val prefs = appCtx.getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE).edit()
    synchronized(historyLock) {
      allChannels.forEach { ch ->
        val threadKey = "${ch}_${senderId}"
        senderMessageHistory.remove(threadKey)
        prefs.remove(threadKey)
        runCatching { mgr.cancel(threadNotificationId(ch, senderId)) }
      }
      prefs.apply()
    }
  }

  fun cancelAllSystemNotifications(context: Context) {
    clearAllHistory(context)
    runCatching {
      NotificationManagerCompat.from(context.applicationContext).cancelAll()
    }
  }

  fun postLocalTestNotification(context: Context): Boolean {
    val appCtx = context.applicationContext
    if (!hasNotificationPermission(appCtx)) return false
    ensureChannel(appCtx)
    val nowMs = System.currentTimeMillis()
    val testNotif =
      UserNotification(
        id = "local_test_$nowMs",
        recipientId = NotificationDispatchGuard.getLastActiveUserId(appCtx).orEmpty(),
        senderId = "vizyon_channel_probe",
        senderName = "Vizyon Bildirim Testi",
        senderHandle = "@vizyon",
        type = NotificationType.MESSAGE.name,
        trackTitle = "Yıldızların Altında",
        message = "Bildirim kanalı ve MessagingStyle hazır görünüyor!",
        targetType = "CHAT",
        targetId = "",
        read = false,
        createdAt = com.google.firebase.Timestamp(Date(nowMs))
      )
    postSocialNotification(appCtx, testNotif)
    return true
  }

  fun postSocialNotification(context: Context, notification: UserNotification) {
    val appCtx = context.applicationContext
    if (!hasNotificationPermission(appCtx)) return
    ensureChannel(appCtx)

    notifScope.launch {
      postSocialNotificationSuspend(appCtx, notification)
    }
  }

  suspend fun postSocialNotificationSuspend(context: Context, notification: UserNotification) {
    val appCtx = context.applicationContext
    if (!hasNotificationPermission(appCtx)) return
    ensureChannel(appCtx)

    // Inter-alert cooldown >= 1150ms prevents Android AudioFlinger / NotificationManager
    // from throttling or muting alert sound & banners after 3 rapid consecutive notifications.
    postMutex.withLock {
      val elapsed = System.currentTimeMillis() - lastPostedWallClockMs
      if (elapsed in 0L until MIN_SOUND_COOLDOWN_MS) {
        delay(MIN_SOUND_COOLDOWN_MS - elapsed)
      }
      postSocialNotificationInternal(appCtx, notification)
      lastPostedWallClockMs = System.currentTimeMillis()
    }
  }

  fun postSocialNotificationSync(context: Context, notification: UserNotification) {
    val appCtx = context.applicationContext
    if (!hasNotificationPermission(appCtx)) return
    ensureChannel(appCtx, channelForType(NotificationType.fromRaw(notification.type)))
    runBlocking {
      postSocialNotificationSuspend(appCtx, notification)
    }
  }

  /**
   * Non-blocking, zero-network fast path dedicated to FirebaseMessagingService.onMessageReceived
   * and background listeners so wakeups post MessagingStyle within milliseconds.
   */
  fun postFcmNotificationFast(context: Context, notification: UserNotification): Boolean {
    val appCtx = context.applicationContext
    if (!hasNotificationPermission(appCtx)) return false
    val channelId = channelForType(NotificationType.fromRaw(notification.type))
    ensureChannel(appCtx, channelId)
    return synchronized(fastPostLock) {
      val posted =
        postSocialNotificationInternal(
          appCtx = appCtx,
          notification = notification,
          allowNetworkAvatarFetch = false
        )
      if (posted) {
        lastPostedWallClockMs = System.currentTimeMillis()
      }
      posted
    }
  }

  fun appendSelfReplyToNotification(
    context: Context,
    channelId: String,
    threadNotifId: Int,
    notificationId: String,
    senderId: String,
    senderName: String,
    recipientId: String,
    targetType: String,
    notifTypeRaw: String,
    replyBody: String,
    delivered: Boolean = true
  ) {
    val appCtx = context.applicationContext
    if (!hasNotificationPermission(appCtx)) return
    ensureChannel(appCtx, channelId)
    val displayNameOnly = cleanDisplayNameOnly(senderName)
    val senderKey = senderId.ifBlank { displayNameOnly }
    val threadKey = "${channelId}_${senderKey}"
    val nowMs = System.currentTimeMillis()
    val formattedReply = if (delivered) "✓✓ $replyBody" else replyBody

    val entries =
      synchronized(historyLock) {
        val list = senderMessageHistory.getOrPut(threadKey) { mutableListOf() }
        if (list.isEmpty()) {
          restorePersistedThreadHistory(appCtx, threadKey).forEach { saved ->
            if (list.none { it.timestampMs == saved.timestampMs && it.body == saved.body }) {
              list.add(saved)
            }
          }
          restoreMessagingHistoryFromActiveNotification(appCtx, threadNotifId, displayNameOnly).forEach { restored ->
            if (list.none { it.timestampMs == restored.timestampMs && it.body == restored.body }) {
              list.add(restored)
            }
          }
        }
        list.add(
          MessagingHistoryEntry(
            senderName = "Sen",
            body = formattedReply,
            timestampMs = nowMs,
            isMe = true
          )
        )
        while (list.size > MAX_MESSAGING_STYLE_HISTORY) {
          list.removeAt(0)
        }
        savePersistedThreadHistory(appCtx, threadKey, list)
        list.toList()
      }

    val type = NotificationType.fromRaw(notifTypeRaw)
    val avatarBitmap =
      loadCircularSenderBitmap(
        avatarUrlOrData = "",
        displayName = displayNameOnly,
        sizePx = 64,
        allowNetworkFetch = false
      )
    val clockLabel = runCatching { clockFormatter.get()?.format(Date(nowMs)).orEmpty() }.getOrDefault("")
    val builder =
      buildNotificationBase(
        appCtx = appCtx,
        channelId = channelId,
        threadNotifId = threadNotifId,
        notificationId = notificationId,
        senderId = senderId,
        senderKey = senderKey,
        displayNameOnly = displayNameOnly,
        recipientId = recipientId,
        targetType = targetType.ifBlank { "CHAT" },
        targetId = senderId,
        trackId = "",
        type = type,
        cleanBody = formattedReply,
        clockLabel = clockLabel,
        timestampMs = nowMs,
        avatarBitmap = avatarBitmap,
        entries = entries,
        silentUpdate = true,
        markThreadAsRead = delivered
      )
    runCatching {
      NotificationManagerCompat.from(appCtx).notify(threadNotifId, builder.build())
    }
  }

  private fun postSocialNotificationInternal(
    appCtx: Context,
    notification: UserNotification,
    allowNetworkAvatarFetch: Boolean = true
  ): Boolean {
    val type = NotificationType.fromRaw(notification.type)
    val channelId = channelForType(type)

    val displayNameOnly = cleanDisplayNameOnly(notification.senderName)
    if (notification.senderId.isNotBlank() && notification.senderId != "vizyon_channel_probe") {
      NotificationDispatchGuard.cachePeerIdentity(
        context = appCtx,
        peerId = notification.senderId,
        displayName = displayNameOnly,
        handle = notification.senderHandle,
        avatarUrl = notification.senderAvatarUrl
      )
    }
    val cleanBody = sanitizeNotificationMessage(notification)
    val timestampMs = notification.createdAt?.toDate()?.time ?: System.currentTimeMillis()
    val clockLabel =
      runCatching { clockFormatter.get()?.format(Date(timestampMs)).orEmpty() }.getOrDefault("")

    val resolvedTargetType =
      notification.targetType.ifBlank {
        when (type) {
          NotificationType.FOLLOW -> "PROFILE"
          NotificationType.FOLLOW_REQUEST, NotificationType.MESSAGE_REQUEST -> "REQUESTS"
          NotificationType.COMMENT, NotificationType.REPOST, NotificationType.LIKE -> "POST"
          NotificationType.STORY, NotificationType.STORY_LIKE -> "STORY"
          NotificationType.MESSAGE, NotificationType.VOICE_MESSAGE -> "CHAT"
        }
      }

    val senderKey = notification.senderId.ifBlank { displayNameOnly }
    val threadKey = "${channelId}_${senderKey}"
    val threadNotifId = notificationSystemId("thread_$threadKey")

    // Keep avatar lightweight (64px) and NEVER use setGroup / setGroupSummary,
    // which triggers Android SystemUI auto-bundle silencing after the 3rd notification.
    val avatarBitmap =
      loadCircularSenderBitmap(
        avatarUrlOrData = notification.senderAvatarUrl,
        displayName = displayNameOnly,
        sizePx = 64,
        allowNetworkFetch = allowNetworkAvatarFetch
      )

    val msgText =
      if (notification.trackTitle.isNotBlank()) "$cleanBody (♪ ${notification.trackTitle})"
      else cleanBody

    val accumulatedEntries =
      synchronized(historyLock) {
        val list = senderMessageHistory.getOrPut(threadKey) { mutableListOf() }
        val normalizedIncoming = normalizeDedupBody(msgText)
        if (list.isEmpty()) {
          val activeInShade = isThreadNotificationCurrentlyActive(appCtx, threadNotifId)
          if (activeInShade) {
            restorePersistedThreadHistory(appCtx, threadKey).forEach { saved ->
              val alreadyPresent =
                list.any {
                  it.isMe == saved.isMe &&
                    normalizeDedupBody(it.body) == normalizeDedupBody(saved.body) &&
                    kotlin.math.abs(it.timestampMs - saved.timestampMs) <= 120_000L
                }
              if (!alreadyPresent) list.add(saved)
            }
          } else {
            // Clear stale persisted history if the user already dismissed this notification from the shade
            appCtx.getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
              .edit()
              .remove(threadKey)
              .apply()
          }
          restoreMessagingHistoryFromActiveNotification(appCtx, threadNotifId, displayNameOnly)
            .forEach { restored ->
              val alreadyPresent =
                list.any {
                  it.isMe == restored.isMe &&
                    normalizeDedupBody(it.body) == normalizeDedupBody(restored.body) &&
                    kotlin.math.abs(it.timestampMs - restored.timestampMs) <= 120_000L
                }
              if (!alreadyPresent) list.add(restored)
            }
        }
        val duplicateIncoming =
          list.any {
            !it.isMe &&
              normalizeDedupBody(it.body) == normalizedIncoming &&
              kotlin.math.abs(it.timestampMs - timestampMs) <= 120_000L
          }
        if (!duplicateIncoming) {
          list.add(
            MessagingHistoryEntry(
              senderName = displayNameOnly,
              body = msgText,
              timestampMs = timestampMs,
              isMe = false
            )
          )
        }
        while (list.size > MAX_MESSAGING_STYLE_HISTORY) {
          list.removeAt(0)
        }
        savePersistedThreadHistory(appCtx, threadKey, list)
        list.toList()
      }

    val builder =
      buildNotificationBase(
        appCtx = appCtx,
        channelId = channelId,
        threadNotifId = threadNotifId,
        notificationId = notification.id,
        senderId = notification.senderId,
        senderKey = senderKey,
        displayNameOnly = displayNameOnly,
        recipientId = notification.recipientId,
        targetType = resolvedTargetType,
        targetId = notification.targetId,
        trackId = notification.trackId,
        type = type,
        cleanBody = cleanBody,
        clockLabel = clockLabel,
        timestampMs = timestampMs,
        avatarBitmap = avatarBitmap,
        entries = accumulatedEntries,
        silentUpdate = false
      )

    return runCatching {
      val manager = NotificationManagerCompat.from(appCtx)
      // Prune any duplicate untracked or system-level notifications for this sender or message
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val sysMgr = appCtx.getSystemService(NotificationManager::class.java)
        sysMgr?.activeNotifications?.forEach { active ->
          if (active.id != threadNotifId) {
            val extras = active.notification?.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            if (title.equals(displayNameOnly, ignoreCase = true) ||
              (text.isNotBlank() && cleanBody.isNotBlank() && (text.contains(cleanBody) || cleanBody.contains(text)))
            ) {
              runCatching { sysMgr.cancel(active.tag, active.id) }
            }
          }
        }
      }
      manager.notify(threadNotifId, builder.build())
      true
    }.onFailure { err ->
      android.util.Log.e("VizyonNotificationHelper", "Failed to post system notification id=$threadNotifId", err)
    }.getOrDefault(false)
  }

  private fun buildNotificationBase(
    appCtx: Context,
    channelId: String,
    threadNotifId: Int,
    notificationId: String,
    senderId: String,
    senderKey: String,
    displayNameOnly: String,
    recipientId: String,
    targetType: String,
    targetId: String,
    trackId: String,
    type: NotificationType,
    cleanBody: String,
    clockLabel: String,
    timestampMs: Long,
    avatarBitmap: Bitmap,
    entries: List<MessagingHistoryEntry>,
    silentUpdate: Boolean,
    markThreadAsRead: Boolean = false
  ): NotificationCompat.Builder {
    val intent =
      Intent(appCtx, MainActivity::class.java).apply {
        flags =
          Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_SINGLE_TOP or
            Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_NOTIF_ID, notificationId)
        putExtra(EXTRA_NOTIF_TARGET_TYPE, targetType)
        putExtra(EXTRA_NOTIF_TARGET_ID, targetId)
        putExtra(EXTRA_NOTIF_TRACK_ID, trackId)
        putExtra(EXTRA_NOTIF_SENDER_ID, senderId)
        putExtra(EXTRA_NOTIF_TYPE, type.name)
      }

    val pendingIntent =
      PendingIntent.getActivity(
        appCtx,
        threadNotifId,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )

    val mePerson = Person.Builder().setKey("vizyon_self_me").setName("Sen").build()
    val avatarIcon = IconCompat.createWithBitmap(avatarBitmap)
    val senderPerson =
      Person.Builder()
        .setKey(senderKey)
        .setName(displayNameOnly)
        .setIcon(avatarIcon)
        .setImportant(true)
        .build()

    val isMessagingCategory =
      type == NotificationType.MESSAGE ||
        type == NotificationType.VOICE_MESSAGE ||
        type == NotificationType.MESSAGE_REQUEST

    val messagingStyle =
      NotificationCompat.MessagingStyle(mePerson)
        .setGroupConversation(false)
    entries.forEach { entry ->
      val person =
        when {
          entry.isMe -> mePerson
          entry.senderName == displayNameOnly -> senderPerson
          else -> Person.Builder().setKey(senderKey).setName(entry.senderName).build()
        }
      messagingStyle.addMessage(entry.body, entry.timestampMs, person)
    }

    val replyPeerId =
      senderId.ifBlank {
        if (targetType.equals("CHAT", ignoreCase = true)) targetId else senderKey
      }

    val conversationShortcutId =
      if ((isMessagingCategory || targetType.equals("CHAT", ignoreCase = true)) && senderKey.isNotBlank()) {
        val safeShortcutKey = sanitizeFirestoreId(senderKey).ifBlank { "peer_${notificationSystemId(senderKey)}" }
        val shortcutId = "vizyon_chat_$safeShortcutKey"
        runCatching {
          val shortcutIntent =
            Intent(appCtx, MainActivity::class.java).apply {
              action = Intent.ACTION_VIEW
              flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or
                  Intent.FLAG_ACTIVITY_SINGLE_TOP or
                  Intent.FLAG_ACTIVITY_CLEAR_TOP
              putExtra(EXTRA_NOTIF_ID, notificationId)
              putExtra(EXTRA_NOTIF_TARGET_TYPE, targetType.ifBlank { "CHAT" })
              putExtra(EXTRA_NOTIF_TARGET_ID, replyPeerId.ifBlank { targetId })
              putExtra(EXTRA_NOTIF_SENDER_ID, replyPeerId)
              putExtra(EXTRA_NOTIF_TYPE, type.name)
            }
          val shortcut =
            ShortcutInfoCompat.Builder(appCtx, shortcutId)
              .setShortLabel(displayNameOnly)
              .setLongLived(true)
              .setPerson(senderPerson)
              .setIcon(avatarIcon)
              .setIntent(shortcutIntent)
              .build()
          ShortcutManagerCompat.pushDynamicShortcut(appCtx, shortcut)
        }
        shortcutId
      } else {
        null
      }

    val accentColor =
      runCatching { ContextCompat.getColor(appCtx, R.color.vizyon_notif_accent) }
        .getOrDefault(Color.parseColor("#2979FF"))

    val subTextBadge =
      when {
        markThreadAsRead -> "Okundu • Yanıtlandı"
        isMessagingCategory && entries.size > 1 -> "${entries.size} mesaj"
        else -> type.label
      }

    val builder =
      NotificationCompat.Builder(appCtx, channelId)
        .setSmallIcon(R.drawable.ic_notif_vizyon)
        .setColor(accentColor)
        .setLargeIcon(avatarBitmap)
        .setContentTitle(displayNameOnly)
        .setContentText(cleanBody)
        .setSubText(buildVizyonNotificationSubText(subTextBadge, clockLabel))
        .setNumber(if (markThreadAsRead) 0 else entries.size.coerceAtLeast(1))
        .setSound(customSoundUri(appCtx))
        .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setCategory(
          if (isMessagingCategory) NotificationCompat.CATEGORY_MESSAGE
          else NotificationCompat.CATEGORY_SOCIAL
        )
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setOnlyAlertOnce(silentUpdate)
        .setSilent(silentUpdate)
        .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_ALL)
        .addPerson(senderPerson)
        .setStyle(messagingStyle)
        .setWhen(timestampMs)
        .setShowWhen(true)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)

    if (!conversationShortcutId.isNullOrBlank()) {
      builder.setShortcutId(conversationShortcutId)
    }

    if (isMessagingCategory || targetType.equals("CHAT", ignoreCase = true) || replyPeerId.isNotBlank()) {
      val remoteInput =
        androidx.core.app.RemoteInput.Builder(KEY_INLINE_REPLY_TEXT)
          .setLabel("Mesaj yaz…")
          .build()
      val replyIntent =
        Intent(appCtx, VizyonNotificationActionReceiver::class.java).apply {
          action = ACTION_INLINE_REPLY
          data = Uri.parse("vizyon://reply/$threadNotifId/${sanitizeFirestoreId(notificationId).ifBlank { "msg" }}")
          putExtra(EXTRA_NOTIF_ID, notificationId)
          putExtra(EXTRA_NOTIF_THREAD_ID, threadNotifId)
          putExtra(EXTRA_NOTIF_CHANNEL_ID, channelId)
          putExtra(EXTRA_NOTIF_SENDER_ID, replyPeerId)
          putExtra(EXTRA_NOTIF_SENDER_NAME, displayNameOnly)
          putExtra(EXTRA_NOTIF_RECIPIENT_ID, recipientId)
          putExtra(EXTRA_NOTIF_TARGET_TYPE, targetType)
          putExtra(EXTRA_NOTIF_TYPE, type.name)
        }
      val replyFlags =
        PendingIntent.FLAG_UPDATE_CURRENT or
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE
          else 0
      val replyRequestCode = "reply_${channelId}_${senderKey}".hashCode()
      val replyPendingIntent =
        PendingIntent.getBroadcast(
          appCtx,
          replyRequestCode,
          replyIntent,
          replyFlags
        )
      builder.addAction(
        NotificationCompat.Action.Builder(
          R.drawable.ic_notif_reply,
          "Yanıtla",
          replyPendingIntent
        )
          .addRemoteInput(remoteInput)
          .setAllowGeneratedReplies(true)
          .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
          .setShowsUserInterface(false)
          .extend(
            NotificationCompat.Action.WearableExtender()
              .setHintDisplayActionInline(true)
          )
          .build()
      )
    }

    if (!markThreadAsRead) {
      val markReadIntent =
        Intent(appCtx, VizyonNotificationActionReceiver::class.java).apply {
          action = ACTION_MARK_READ
          data = Uri.parse("vizyon://mark_read/$threadNotifId/${sanitizeFirestoreId(notificationId).ifBlank { "msg" }}")
          putExtra(EXTRA_NOTIF_ID, notificationId)
          putExtra(EXTRA_NOTIF_THREAD_ID, threadNotifId)
          putExtra(EXTRA_NOTIF_CHANNEL_ID, channelId)
          putExtra(EXTRA_NOTIF_SENDER_ID, replyPeerId.ifBlank { senderId })
          putExtra(EXTRA_NOTIF_SENDER_NAME, displayNameOnly)
          putExtra(EXTRA_NOTIF_RECIPIENT_ID, recipientId)
        }
      val markReadRequestCode = "markread_${channelId}_${senderKey}".hashCode()
      val markReadPendingIntent =
        PendingIntent.getBroadcast(
          appCtx,
          markReadRequestCode,
          markReadIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
      builder.addAction(
        NotificationCompat.Action.Builder(
          R.drawable.ic_notif_mark_read,
          "Okundu İşaretle",
          markReadPendingIntent
        )
          .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
          .setShowsUserInterface(false)
          .build()
      )
    }

    return builder
  }

  private fun restorePersistedThreadHistory(
    context: Context,
    threadKey: String
  ): List<MessagingHistoryEntry> =
    runCatching {
      val raw =
        context.applicationContext
          .getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
          .getString(threadKey, "")
          .orEmpty()
      if (raw.isBlank()) return emptyList()
      decodeHistoryJson(raw)
    }.getOrDefault(emptyList())

  private fun savePersistedThreadHistory(
    context: Context,
    threadKey: String,
    entries: List<MessagingHistoryEntry>
  ) {
    runCatching {
      val json = encodeHistoryJson(entries)
      context.applicationContext
        .getSharedPreferences(HISTORY_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(threadKey, json)
        .apply()
    }
  }

  internal fun encodeHistoryJson(entries: List<MessagingHistoryEntry>): String {
    val arr = org.json.JSONArray()
    entries.takeLast(MAX_MESSAGING_STYLE_HISTORY).forEach { e ->
      arr.put(
        org.json.JSONObject().apply {
          put("s", e.senderName)
          put("b", e.body)
          put("t", e.timestampMs)
          put("m", e.isMe)
        }
      )
    }
    return arr.toString()
  }

  internal fun decodeHistoryJson(raw: String): List<MessagingHistoryEntry> {
    if (raw.isBlank()) return emptyList()
    val arr = org.json.JSONArray(raw)
    return buildList {
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val body = obj.optString("b", "").trim()
        if (body.isBlank()) continue
        val sender = obj.optString("s", "").trim().ifBlank { "Vizyon Dinleyicisi" }
        val ts = obj.optLong("t", 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
        val isMe = obj.optBoolean("m", false)
        add(MessagingHistoryEntry(senderName = sender, body = body, timestampMs = ts, isMe = isMe))
      }
    }.takeLast(MAX_MESSAGING_STYLE_HISTORY)
  }

  private fun restoreMessagingHistoryFromActiveNotification(
    context: Context,
    threadNotifId: Int,
    fallbackSenderName: String
  ): List<MessagingHistoryEntry> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return emptyList()
    return runCatching {
      val nm = context.getSystemService(NotificationManager::class.java) ?: return emptyList()
      val active = nm.activeNotifications?.firstOrNull { it.id == threadNotifId } ?: return emptyList()
      val extracted = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(active.notification)
        ?: return emptyList()
      extracted.messages
        .mapNotNull { msg ->
          val body = msg.text?.toString()?.trim().orEmpty()
          if (body.isBlank()) return@mapNotNull null
          val isMe = msg.person?.key == "vizyon_self_me" || msg.person?.name?.toString() == "Sen"
          val sender =
            if (isMe) "Sen"
            else msg.person?.name?.toString()?.trim()?.ifBlank { null } ?: fallbackSenderName
          MessagingHistoryEntry(
            senderName = sender,
            body = body,
            timestampMs = msg.timestamp,
            isMe = isMe
          )
        }
        .takeLast(MAX_MESSAGING_STYLE_HISTORY)
    }.getOrDefault(emptyList())
  }

  private fun isThreadNotificationCurrentlyActive(
    context: Context,
    threadNotifId: Int
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
    return runCatching {
      val nm = context.getSystemService(NotificationManager::class.java) ?: return false
      nm.activeNotifications?.any { it.id == threadNotifId } == true
    }.getOrDefault(false)
  }

  private fun normalizeDedupBody(raw: String): String =
    raw.trim().replace(Regex("\\s+"), " ").lowercase()

  private fun loadCircularSenderBitmap(
    avatarUrlOrData: String,
    displayName: String,
    sizePx: Int = 64,
    allowNetworkFetch: Boolean = true
  ): Bitmap {
    val cacheKey = avatarUrlOrData.trim()
    if (cacheKey.isNotBlank()) {
      synchronized(avatarCacheLock) {
        val cached = avatarBitmapCache[cacheKey]
        if (cached != null && !cached.isRecycled) {
          return cached
        }
      }
    }
    val rawBitmap =
      try {
        when {
          avatarUrlOrData.startsWith("data:image", ignoreCase = true) -> {
            val base64Part = avatarUrlOrData.substringAfter("base64,", "")
            if (base64Part.isNotBlank()) {
              val bytes = Base64.decode(base64Part, Base64.DEFAULT)
              decodeSampledBytes(bytes, sizePx)
            } else null
          }
          avatarUrlOrData.startsWith("http://", ignoreCase = true) ||
            avatarUrlOrData.startsWith("https://", ignoreCase = true) -> {
            if (!allowNetworkFetch) {
              null
            } else {
              val conn = (URL(avatarUrlOrData).openConnection() as HttpURLConnection).apply {
                connectTimeout = 1500
                readTimeout = 1500
                doInput = true
              }
              val bytes = conn.inputStream.use { it.readBytes() }
              decodeSampledBytes(bytes, sizePx)
            }
          }
          avatarUrlOrData.isNotBlank() -> {
            val file = File(avatarUrlOrData)
            if (file.exists()) {
              val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
              BitmapFactory.decodeFile(file.absolutePath, bounds)
              val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, sizePx)
                inPreferredConfig = Bitmap.Config.RGB_565
              }
              BitmapFactory.decodeFile(file.absolutePath, opts)
            } else null
          }
          else -> null
        }
      } catch (_: Throwable) {
        null
      }

    return if (rawBitmap != null && !rawBitmap.isRecycled && rawBitmap.width > 0 && rawBitmap.height > 0) {
      try {
        val circular = cropToCircle(rawBitmap, sizePx)
        if (cacheKey.isNotBlank()) {
          synchronized(avatarCacheLock) {
            avatarBitmapCache[cacheKey] = circular
          }
        }
        circular
      } catch (_: Throwable) {
        createMonogramAvatarBitmap(displayName, sizePx)
      }
    } else {
      createMonogramAvatarBitmap(displayName, sizePx)
    }
  }

  private fun decodeSampledBytes(bytes: ByteArray, targetPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val opts = BitmapFactory.Options().apply {
      inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
      inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }

  private fun computeSampleSize(width: Int, height: Int, targetPx: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= targetPx && height / (sample * 2) >= targetPx) {
      sample *= 2
    }
    return sample
  }

  private fun cropToCircle(source: Bitmap, sizePx: Int): Bitmap {
    val scaled = Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
    val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val radius = sizePx / 2f
    canvas.drawCircle(radius, radius, radius, paint)
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(scaled, Rect(0, 0, sizePx, sizePx), Rect(0, 0, sizePx, sizePx), paint)
    return output
  }

  private fun createMonogramAvatarBitmap(displayName: String, sizePx: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = sizePx / 2f
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader =
        LinearGradient(
          0f,
          0f,
          sizePx.toFloat(),
          sizePx.toFloat(),
          Color.parseColor("#2979FF"),
          Color.parseColor("#38BDF8"),
          Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(radius, radius, radius, bgPaint)

    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "V"
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = sizePx * 0.44f
      textAlign = Paint.Align.CENTER
      isFakeBoldText = true
    }
    val textBounds = Rect()
    textPaint.getTextBounds(initial, 0, initial.length, textBounds)
    val y = radius - textBounds.exactCenterY()
    canvas.drawText(initial, radius, y, textPaint)
    return bitmap
  }
}
