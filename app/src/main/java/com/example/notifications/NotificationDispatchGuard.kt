package com.example.notifications

import android.content.Context
import com.example.model.sanitizeFirestoreId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thread-safe persistent deduplication and killed-state metadata store shared between
 * the ViewModel realtime Firestore snapshot listener and VizyonFirebaseMessagingService (FCM).
 */
object NotificationDispatchGuard {
  data class CachedUserIdentity(
    val uid: String,
    val displayName: String,
    val handle: String,
    val avatarUrl: String
  )

  data class PendingNotificationReply(
    val id: String,
    val recipientUid: String,
    val peerId: String,
    val peerName: String,
    val replyText: String,
    val notificationId: String,
    val createdAtMs: Long
  )

  private const val PREFS_NAME = "vizyon_notif_dispatch_guard"
  private const val KEY_BASELINE_PREFIX = "baseline_init_"
  private const val KEY_SEEN_IDS_PREFIX = "seen_ids_"
  private const val KEY_BLOCKED_IDS_PREFIX = "blocked_ids_"
  private const val KEY_USER_IDENTITY_PREFIX = "user_identity_"
  private const val KEY_PEER_IDENTITY_PREFIX = "peer_identity_"
  private const val KEY_PENDING_REPLIES_PREFIX = "pending_replies_"
  private const val KEY_LAST_ACTIVE_UID = "last_active_uid"
  private const val KEY_CACHED_FCM_TOKEN = "cached_fcm_token"
  private const val KEY_TOKEN_SYNCED_UID_PREFIX = "fcm_token_synced_uid_"
  private const val KEY_TOKEN_SYNCED_VAL_PREFIX = "fcm_token_synced_val_"
  private const val KEY_TOKEN_SYNCED_ENABLED_PREFIX = "fcm_token_synced_enabled_"
  private const val KEY_NOTIFICATIONS_ENABLED = "pref_notifications_enabled"
  private const val KEY_BG_PUSH_ENABLED = "pref_bg_push_enabled"
  private const val KEY_LEGACY_CHANNELS_PRUNED = "legacy_channels_pruned_v6"
  private const val KEY_CUSTOM_WAKE_URL = "custom_fcm_worker_wake_url"
  private const val KEY_LAST_WAKE_OK = "last_wake_ok"
  private const val KEY_LAST_WAKE_MSG = "last_wake_msg"
  private const val KEY_LAST_WAKE_AT_MS = "last_wake_at_ms"
  private const val KEY_CONTENT_FP_PREFIX = "content_fp_"
  private const val MAX_STORED_IDS = 260
  private const val MAX_STORED_FINGERPRINTS = 48
  private const val MAX_PENDING_REPLIES = 25
  private const val CONTENT_DEDUP_WINDOW_MS = 120_000L
  private val lock = Any()
  private var cachedPrefsIdentity: Int = 0
  private var cachedLastActiveUidLoaded: Boolean = false
  private var cachedLastActiveUid: String? = null
  private var cachedFcmTokenLoaded: Boolean = false
  private var cachedFcmToken: String = ""
  private var cachedNotificationsEnabled: Boolean? = null
  private var cachedBgPushEnabled: Boolean? = null
  private val cachedUserIdentities = HashMap<String, CachedUserIdentity?>()
  private val cachedPeerIdentities = HashMap<String, CachedUserIdentity?>()
  private val cachedBlockedIds = HashMap<String, Set<String>>()
  private val cachedSeenIds = HashMap<String, List<String>>()
  private val cachedBaselineInit = HashMap<String, Boolean>()
  private val cachedTokenSynced = HashMap<String, Boolean>()
  private val _tokenSyncVersion = MutableStateFlow(0L)
  val tokenSyncVersion: StateFlow<Long> = _tokenSyncVersion.asStateFlow()

  private fun getPrefsLocked(context: Context): android.content.SharedPreferences {
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val identity = System.identityHashCode(prefs)
    if (identity != cachedPrefsIdentity) {
      cachedPrefsIdentity = identity
      cachedLastActiveUidLoaded = false
      cachedLastActiveUid = null
      cachedFcmTokenLoaded = false
      cachedFcmToken = ""
      cachedNotificationsEnabled = null
      cachedBgPushEnabled = null
      cachedUserIdentities.clear()
      cachedPeerIdentities.clear()
      cachedBlockedIds.clear()
      cachedSeenIds.clear()
      cachedBaselineInit.clear()
      cachedTokenSynced.clear()
    }
    return prefs
  }

  fun setLastActiveUserId(context: Context, uid: String?) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val clean = uid?.trim().orEmpty()
      cachedLastActiveUidLoaded = true
      cachedLastActiveUid = clean.ifBlank { null }
      if (clean.isBlank()) {
        prefs.edit().remove(KEY_LAST_ACTIVE_UID).apply()
      } else {
        prefs.edit().putString(KEY_LAST_ACTIVE_UID, clean).apply()
      }
    }
  }

  fun getLastActiveUserId(context: Context): String? {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      if (!cachedLastActiveUidLoaded) {
        cachedLastActiveUid = prefs.getString(KEY_LAST_ACTIVE_UID, null)?.takeIf { it.isNotBlank() }
        cachedLastActiveUidLoaded = true
      }
      return cachedLastActiveUid
    }
  }

  fun cacheUserIdentity(
    context: Context,
    uid: String,
    displayName: String,
    handle: String,
    avatarUrl: String = ""
  ) {
    val cleanUid = sanitizeFirestoreId(uid)
    if (cleanUid.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val safeName = displayName.trim().ifBlank { "Vizyon Dinleyicisi" }.take(50)
      val safeHandle = handle.trim().ifBlank { "@vizyon" }.take(32)
      val safeAvatar = avatarUrl.trim().take(24000)
      cachedUserIdentities[cleanUid] =
        CachedUserIdentity(
          uid = cleanUid,
          displayName = safeName,
          handle = safeHandle,
          avatarUrl = safeAvatar
        )
      val obj =
        JSONObject().apply {
          put("uid", cleanUid)
          put("displayName", safeName)
          put("handle", safeHandle)
          put("avatarUrl", safeAvatar)
        }
      prefs.edit().putString("$KEY_USER_IDENTITY_PREFIX$cleanUid", obj.toString()).apply()
    }
  }

  fun getCachedUserIdentity(context: Context, uid: String): CachedUserIdentity? {
    val cleanUid = sanitizeFirestoreId(uid)
    if (cleanUid.isBlank()) return null
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      if (cachedUserIdentities.containsKey(cleanUid)) {
        return cachedUserIdentities[cleanUid]
      }
      val raw = prefs.getString("$KEY_USER_IDENTITY_PREFIX$cleanUid", null)
      val parsed =
        if (raw == null) null
        else {
          runCatching {
            val obj = JSONObject(raw)
            CachedUserIdentity(
              uid = cleanUid,
              displayName = obj.optString("displayName", "Vizyon Dinleyicisi").ifBlank { "Vizyon Dinleyicisi" },
              handle = obj.optString("handle", "@vizyon").ifBlank { "@vizyon" },
              avatarUrl = obj.optString("avatarUrl", "")
            )
          }.getOrNull()
        }
      cachedUserIdentities[cleanUid] = parsed
      return parsed
    }
  }

  fun cachePeerIdentity(
    context: Context,
    peerId: String,
    displayName: String,
    handle: String,
    avatarUrl: String = ""
  ) {
    val cleanPeer = sanitizeFirestoreId(peerId)
    if (cleanPeer.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val safeName = displayName.trim().ifBlank { "Vizyon Dinleyicisi" }.take(50)
      val safeHandle = handle.trim().ifBlank { "@vizyon" }.take(32)
      val safeAvatar = avatarUrl.trim().take(2048)
      cachedPeerIdentities[cleanPeer] =
        CachedUserIdentity(
          uid = cleanPeer,
          displayName = safeName,
          handle = safeHandle,
          avatarUrl = safeAvatar
        )
      val obj =
        JSONObject().apply {
          put("uid", cleanPeer)
          put("displayName", safeName)
          put("handle", safeHandle)
          put("avatarUrl", safeAvatar)
        }
      prefs.edit().putString("$KEY_PEER_IDENTITY_PREFIX$cleanPeer", obj.toString()).apply()
    }
  }

  fun getCachedPeerIdentity(context: Context, peerId: String): CachedUserIdentity? {
    val cleanPeer = sanitizeFirestoreId(peerId)
    if (cleanPeer.isBlank()) return null
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      if (cachedPeerIdentities.containsKey(cleanPeer)) {
        return cachedPeerIdentities[cleanPeer]
      }
      val raw = prefs.getString("$KEY_PEER_IDENTITY_PREFIX$cleanPeer", null)
      val parsed =
        if (raw == null) null
        else {
          runCatching {
            val obj = JSONObject(raw)
            CachedUserIdentity(
              uid = cleanPeer,
              displayName = obj.optString("displayName", "Vizyon Dinleyicisi").ifBlank { "Vizyon Dinleyicisi" },
              handle = obj.optString("handle", "@vizyon").ifBlank { "@vizyon" },
              avatarUrl = obj.optString("avatarUrl", "")
            )
          }.getOrNull()
        }
      cachedPeerIdentities[cleanPeer] = parsed
      return parsed
    }
  }

  fun enqueuePendingNotificationReply(
    context: Context,
    reply: PendingNotificationReply
  ) {
    val cleanUid = sanitizeFirestoreId(reply.recipientUid)
    val cleanPeer = sanitizeFirestoreId(reply.peerId)
    val cleanText = reply.replyText.trim().take(600)
    if (cleanUid.isBlank() || cleanPeer.isBlank() || cleanText.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val existing = readPendingRepliesLocked(prefs.getString("$KEY_PENDING_REPLIES_PREFIX$cleanUid", null))
      val deduped = (existing.filterNot { it.id == reply.id } + reply.copy(
        recipientUid = cleanUid,
        peerId = cleanPeer,
        replyText = cleanText
      )).takeLast(MAX_PENDING_REPLIES)
      prefs.edit()
        .putString("$KEY_PENDING_REPLIES_PREFIX$cleanUid", serializePendingReplies(deduped))
        .apply()
    }
  }

  fun getPendingNotificationReplies(context: Context, uid: String): List<PendingNotificationReply> {
    val cleanUid = sanitizeFirestoreId(uid)
    if (cleanUid.isBlank()) return emptyList()
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      return readPendingRepliesLocked(prefs.getString("$KEY_PENDING_REPLIES_PREFIX$cleanUid", null))
    }
  }

  fun removePendingNotificationReply(context: Context, uid: String, replyId: String) {
    val cleanUid = sanitizeFirestoreId(uid)
    if (cleanUid.isBlank() || replyId.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val remaining =
        readPendingRepliesLocked(prefs.getString("$KEY_PENDING_REPLIES_PREFIX$cleanUid", null))
          .filterNot { it.id == replyId }
      if (remaining.isEmpty()) {
        prefs.edit().remove("$KEY_PENDING_REPLIES_PREFIX$cleanUid").apply()
      } else {
        prefs.edit()
          .putString("$KEY_PENDING_REPLIES_PREFIX$cleanUid", serializePendingReplies(remaining))
          .apply()
      }
    }
  }

  fun cacheFcmToken(context: Context, token: String) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val clean = token.trim().take(512)
      val previous = if (cachedFcmTokenLoaded) cachedFcmToken else (prefs.getString(KEY_CACHED_FCM_TOKEN, "") ?: "")
      cachedFcmToken = clean
      cachedFcmTokenLoaded = true
      val editor = prefs.edit().putString(KEY_CACHED_FCM_TOKEN, clean)
      if (clean != previous) {
        cachedTokenSynced.clear()
        // Force re-sync marker reset if token changed
        prefs.all.keys
          .filter { it.startsWith(KEY_TOKEN_SYNCED_UID_PREFIX) }
          .forEach { editor.remove(it) }
      }
      editor.apply()
      _tokenSyncVersion.value = _tokenSyncVersion.value + 1L
    }
  }

  fun getCachedFcmToken(context: Context): String {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      if (!cachedFcmTokenLoaded) {
        cachedFcmToken = prefs.getString(KEY_CACHED_FCM_TOKEN, "") ?: ""
        cachedFcmTokenLoaded = true
      }
      return cachedFcmToken
    }
  }

  fun markTokenSyncedForUser(context: Context, uid: String, token: String, pushEnabled: Boolean) {
    if (uid.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val cleanToken = token.trim().take(512)
      val synced = pushEnabled && cleanToken.isNotBlank()
      cachedTokenSynced[uid] = synced
      prefs.edit()
        .putBoolean("$KEY_TOKEN_SYNCED_UID_PREFIX$uid", true)
        .putBoolean("$KEY_TOKEN_SYNCED_ENABLED_PREFIX$uid", pushEnabled)
        .putString("$KEY_TOKEN_SYNCED_VAL_PREFIX$uid", cleanToken)
        .apply()
      _tokenSyncVersion.value = _tokenSyncVersion.value + 1L
    }
  }

  fun isTokenSyncedForUser(context: Context, uid: String?): Boolean {
    if (uid.isNullOrBlank()) return false
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      cachedTokenSynced[uid]?.let { return it }
      val synced = prefs.getBoolean("$KEY_TOKEN_SYNCED_UID_PREFIX$uid", false)
      val valToken = prefs.getString("$KEY_TOKEN_SYNCED_VAL_PREFIX$uid", "").orEmpty()
      val enabled = prefs.getBoolean("$KEY_TOKEN_SYNCED_ENABLED_PREFIX$uid", true)
      val result = synced && enabled && valToken.isNotBlank()
      cachedTokenSynced[uid] = result
      return result
    }
  }

  fun isTokenAlreadySynced(
    context: Context,
    uid: String?,
    token: String,
    pushEnabled: Boolean
  ): Boolean {
    if (uid.isNullOrBlank()) return false
    val cleanToken = token.trim().take(512)
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val hasMarker = prefs.getBoolean("$KEY_TOKEN_SYNCED_UID_PREFIX$uid", false)
      if (!hasMarker) return false
      val storedToken = prefs.getString("$KEY_TOKEN_SYNCED_VAL_PREFIX$uid", "").orEmpty()
      val storedEnabled = prefs.getBoolean("$KEY_TOKEN_SYNCED_ENABLED_PREFIX$uid", true)
      return storedEnabled == pushEnabled && storedToken == cleanToken && (!pushEnabled || cleanToken.isNotBlank())
    }
  }

  fun setNotificationsEnabled(context: Context, enabled: Boolean) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      cachedNotificationsEnabled = enabled
      prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }
  }

  fun setBackgroundPushEnabled(context: Context, enabled: Boolean) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      cachedBgPushEnabled = enabled
      prefs.edit().putBoolean(KEY_BG_PUSH_ENABLED, enabled).apply()
    }
  }

  fun isNotificationsEnabled(context: Context): Boolean {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      return cachedNotificationsEnabled
        ?: prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true).also { cachedNotificationsEnabled = it }
    }
  }

  fun areNotificationsAllowed(context: Context): Boolean {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val notifOn =
        cachedNotificationsEnabled
          ?: prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true).also { cachedNotificationsEnabled = it }
      val bgPushOn =
        cachedBgPushEnabled
          ?: prefs.getBoolean(KEY_BG_PUSH_ENABLED, true).also { cachedBgPushEnabled = it }
      return notifOn && bgPushOn
    }
  }

  fun isLegacyChannelsPruned(context: Context): Boolean {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      return prefs.getBoolean(KEY_LEGACY_CHANNELS_PRUNED, false)
    }
  }

  fun markLegacyChannelsPruned(context: Context) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      prefs.edit().putBoolean(KEY_LEGACY_CHANNELS_PRUNED, true).apply()
    }
  }

  fun setCustomFcmWorkerWakeUrl(context: Context, rawUrl: String) {
    val clean = rawUrl.trim().trimEnd('/')
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      if (clean.isBlank()) {
        prefs.edit().remove(KEY_CUSTOM_WAKE_URL).apply()
      } else {
        prefs.edit().putString(KEY_CUSTOM_WAKE_URL, clean).apply()
      }
    }
  }

  fun getCustomFcmWorkerWakeUrl(context: Context): String {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      return prefs.getString(KEY_CUSTOM_WAKE_URL, "").orEmpty().trim()
    }
  }

  fun recordWakeResult(context: Context, ok: Boolean, summary: String) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      prefs.edit()
        .putBoolean(KEY_LAST_WAKE_OK, ok)
        .putString(KEY_LAST_WAKE_MSG, summary.take(200))
        .putLong(KEY_LAST_WAKE_AT_MS, System.currentTimeMillis())
        .apply()
    }
  }

  fun getLastWakeSummary(context: Context): Triple<Boolean, String, Long> {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      return Triple(
        prefs.getBoolean(KEY_LAST_WAKE_OK, false),
        prefs.getString(KEY_LAST_WAKE_MSG, "").orEmpty(),
        prefs.getLong(KEY_LAST_WAKE_AT_MS, 0L)
      )
    }
  }

  fun setBlockedUserIds(context: Context, uidKey: String, blockedIds: Set<String>) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val clean = blockedIds.mapNotNull { id -> sanitizeFirestoreId(id).takeIf { it.isNotBlank() } }
      cachedBlockedIds[uidKey] = clean.toSet()
      prefs.edit()
        .putString("$KEY_BLOCKED_IDS_PREFIX$uidKey", clean.joinToString(","))
        .apply()
    }
  }

  fun isSenderBlocked(context: Context, uidKey: String, senderId: String): Boolean {
    if (senderId.isBlank()) return false
    val safeSender = sanitizeFirestoreId(senderId)
    if (safeSender.isBlank()) return false
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val blocked =
        cachedBlockedIds[uidKey]
          ?: readOrderedIds(prefs.getString("$KEY_BLOCKED_IDS_PREFIX$uidKey", ""))
            .toSet()
            .also { cachedBlockedIds[uidKey] = it }
      return safeSender in blocked
    }
  }

  fun isBaselineInitialized(context: Context, uidKey: String): Boolean {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      return cachedBaselineInit[uidKey]
        ?: prefs.getBoolean("$KEY_BASELINE_PREFIX$uidKey", false).also { cachedBaselineInit[uidKey] = it }
    }
  }

  private fun getSeenIdsLocked(prefs: android.content.SharedPreferences, uidKey: String): List<String> =
    cachedSeenIds[uidKey]
      ?: readOrderedIds(prefs.getString("$KEY_SEEN_IDS_PREFIX$uidKey", ""))
        .also { cachedSeenIds[uidKey] = it }

  fun isNotificationSeen(context: Context, uidKey: String, id: String): Boolean {
    if (id.isBlank()) return true
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val existing = getSeenIdsLocked(prefs, uidKey)
      return id in existing
    }
  }

  fun markNotificationSeen(context: Context, uidKey: String, id: String) {
    if (id.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val existing = getSeenIdsLocked(prefs, uidKey)
      val merged = (listOf(id) + existing).distinct().take(MAX_STORED_IDS)
      cachedBaselineInit[uidKey] = true
      cachedSeenIds[uidKey] = merged
      prefs.edit()
        .putBoolean("$KEY_BASELINE_PREFIX$uidKey", true)
        .putString("$KEY_SEEN_IDS_PREFIX$uidKey", merged.joinToString(","))
        .apply()
    }
  }

  fun markBaselineSeen(context: Context, uidKey: String, ids: List<String>) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val existing = getSeenIdsLocked(prefs, uidKey)
      val merged = (ids + existing).distinct().take(MAX_STORED_IDS)
      cachedBaselineInit[uidKey] = true
      cachedSeenIds[uidKey] = merged
      prefs.edit()
        .putBoolean("$KEY_BASELINE_PREFIX$uidKey", true)
        .putString("$KEY_SEEN_IDS_PREFIX$uidKey", merged.joinToString(","))
        .apply()
    }
  }

  fun filterAndMarkUnseen(
    context: Context,
    uidKey: String,
    unreadIds: List<String>
  ): List<String> {
    if (unreadIds.isEmpty()) return emptyList()
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val existing = getSeenIdsLocked(prefs, uidKey)
      val existingSet = existing.toHashSet()
      val unseen = unreadIds.filter { it.isNotBlank() && it !in existingSet }
      if (unseen.isNotEmpty()) {
        val merged = (unseen + existing).distinct().take(MAX_STORED_IDS)
        cachedBaselineInit[uidKey] = true
        cachedSeenIds[uidKey] = merged
        prefs.edit()
          .putBoolean("$KEY_BASELINE_PREFIX$uidKey", true)
          .putString("$KEY_SEEN_IDS_PREFIX$uidKey", merged.joinToString(","))
          .apply()
      }
      return unseen
    }
  }

  fun wasContentRecentlyDispatched(
    context: Context,
    uidKey: String,
    senderKey: String,
    typeName: String,
    messageBody: String,
    nowMs: Long = System.currentTimeMillis()
  ): Boolean {
    val fp = buildContentFingerprint(senderKey, typeName, messageBody)
    if (fp.isBlank()) return false
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val entries = readFingerprints(prefs.getString("$KEY_CONTENT_FP_PREFIX$uidKey", ""), nowMs)
      return entries.any { (storedFp, ts) ->
        storedFp == fp && kotlin.math.abs(nowMs - ts) <= CONTENT_DEDUP_WINDOW_MS
      }
    }
  }

  fun recordContentDispatched(
    context: Context,
    uidKey: String,
    senderKey: String,
    typeName: String,
    messageBody: String,
    nowMs: Long = System.currentTimeMillis()
  ) {
    val fp = buildContentFingerprint(senderKey, typeName, messageBody)
    if (fp.isBlank()) return
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      val existing =
        readFingerprints(prefs.getString("$KEY_CONTENT_FP_PREFIX$uidKey", ""), nowMs)
          .filterNot { it.first == fp }
      val merged = (listOf(fp to nowMs) + existing).take(MAX_STORED_FINGERPRINTS)
      val serialized = merged.joinToString("\n") { "${it.second}|${it.first}" }
      prefs.edit().putString("$KEY_CONTENT_FP_PREFIX$uidKey", serialized).apply()
    }
  }

  fun clearForUser(context: Context, uidKey: String) {
    synchronized(lock) {
      val prefs = getPrefsLocked(context)
      cachedBaselineInit.remove(uidKey)
      cachedSeenIds.remove(uidKey)
      cachedBlockedIds.remove(uidKey)
      cachedUserIdentities.remove(uidKey)
      cachedTokenSynced.remove(uidKey)
      prefs.edit()
        .remove("$KEY_BASELINE_PREFIX$uidKey")
        .remove("$KEY_SEEN_IDS_PREFIX$uidKey")
        .remove("$KEY_BLOCKED_IDS_PREFIX$uidKey")
        .remove("$KEY_USER_IDENTITY_PREFIX$uidKey")
        .remove("$KEY_PENDING_REPLIES_PREFIX$uidKey")
        .remove("$KEY_CONTENT_FP_PREFIX$uidKey")
        .remove("$KEY_TOKEN_SYNCED_UID_PREFIX$uidKey")
        .remove("$KEY_TOKEN_SYNCED_ENABLED_PREFIX$uidKey")
        .remove("$KEY_TOKEN_SYNCED_VAL_PREFIX$uidKey")
        .apply()
      _tokenSyncVersion.value = _tokenSyncVersion.value + 1L
    }
  }

  private fun readPendingRepliesLocked(raw: String?): List<PendingNotificationReply> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val id = obj.optString("id", "")
          val recipientUid = obj.optString("recipientUid", "")
          val peerId = obj.optString("peerId", "")
          val replyText = obj.optString("replyText", "")
          if (id.isNotBlank() && recipientUid.isNotBlank() && peerId.isNotBlank() && replyText.isNotBlank()) {
            add(
              PendingNotificationReply(
                id = id,
                recipientUid = recipientUid,
                peerId = peerId,
                peerName = obj.optString("peerName", "Dinleyici").ifBlank { "Dinleyici" },
                replyText = replyText,
                notificationId = obj.optString("notificationId", ""),
                createdAtMs = obj.optLong("createdAtMs", 0L)
              )
            )
          }
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun serializePendingReplies(list: List<PendingNotificationReply>): String {
    val arr = JSONArray()
    list.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("id", item.id)
          put("recipientUid", item.recipientUid)
          put("peerId", item.peerId)
          put("peerName", item.peerName)
          put("replyText", item.replyText)
          put("notificationId", item.notificationId)
          put("createdAtMs", item.createdAtMs)
        }
      )
    }
    return arr.toString()
  }

  private fun buildContentFingerprint(senderKey: String, typeName: String, body: String): String {
    val cleanSender = sanitizeFirestoreId(senderKey).lowercase()
    val cleanBody = body.trim().replace(Regex("\\s+"), " ").lowercase().take(180)
    if (cleanBody.isBlank()) return ""
    return "${cleanSender}|${typeName.uppercase()}|$cleanBody"
  }

  private fun readFingerprints(raw: String?, nowMs: Long): List<Pair<String, Long>> =
    raw.orEmpty()
      .lineSequence()
      .mapNotNull { line ->
        val sep = line.indexOf('|')
        if (sep <= 0) return@mapNotNull null
        val ts = line.substring(0, sep).toLongOrNull() ?: return@mapNotNull null
        val fp = line.substring(sep + 1)
        if (fp.isBlank() || nowMs - ts > CONTENT_DEDUP_WINDOW_MS) return@mapNotNull null
        fp to ts
      }
      .toList()

  private fun readOrderedIds(raw: String?): List<String> =
    raw.orEmpty()
      .split(',')
      .map { it.trim() }
      .filter { it.isNotBlank() }
}
