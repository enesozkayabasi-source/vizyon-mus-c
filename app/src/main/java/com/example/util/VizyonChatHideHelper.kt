package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.model.sanitizeFirestoreId

object VizyonChatHideHelper {
  private const val PREF_NAME = "vizyon_chat_hide_prefs"
  private const val CLOCK_SKEW_TOLERANCE_MS = 120_000L

  private class UidHideState(
    val prefsIdentity: Int,
    val hiddenChats: MutableSet<String>,
    val hiddenChatTimes: MutableMap<String, Long>,
    val hiddenChatMsgTs: MutableMap<String, Long>,
    val hiddenMsgs: MutableSet<String>
  )

  private val lock = Any()
  private val stateByUid = HashMap<String, UidHideState>()

  private fun getStateLocked(context: Context, uid: String): Pair<SharedPreferences, UidHideState> {
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    val identity = System.identityHashCode(prefs)
    val existing = stateByUid[uid]
    if (existing != null && existing.prefsIdentity == identity) {
      return prefs to existing
    }

    val hiddenChats = prefs.getStringSet("hidden_chats", emptySet())?.toMutableSet() ?: mutableSetOf()
    val hiddenMsgs = prefs.getStringSet("hidden_msgs", emptySet())?.toMutableSet() ?: mutableSetOf()
    val hiddenTimes = HashMap<String, Long>()
    val hiddenMsgTs = HashMap<String, Long>()
    prefs.all.forEach { (key, value) ->
      if (value is Long) {
        when {
          key.startsWith("hidden_chat_time_") -> {
            hiddenTimes[key.removePrefix("hidden_chat_time_")] = value
          }
          key.startsWith("hidden_chat_msg_ts_") -> {
            hiddenMsgTs[key.removePrefix("hidden_chat_msg_ts_")] = value
          }
        }
      }
    }

    val loaded = UidHideState(
      prefsIdentity = identity,
      hiddenChats = hiddenChats,
      hiddenChatTimes = hiddenTimes,
      hiddenChatMsgTs = hiddenMsgTs,
      hiddenMsgs = hiddenMsgs
    )
    stateByUid[uid] = loaded
    return prefs to loaded
  }

  fun hideChatThread(
    context: Context,
    uid: String,
    peerId: String,
    hideTimeMs: Long = System.currentTimeMillis(),
    lastKnownMessageTimestampMs: Long = 0L
  ) {
    if (uid.isBlank() || peerId.isBlank()) return
    val safePeer = sanitizeFirestoreId(peerId)
    synchronized(lock) {
      val (prefs, state) = getStateLocked(context, uid)
      state.hiddenChats.add(safePeer)
      state.hiddenChatTimes[safePeer] = hideTimeMs
      state.hiddenChatMsgTs[safePeer] = lastKnownMessageTimestampMs
      prefs.edit()
        .putStringSet("hidden_chats", state.hiddenChats.toSet())
        .putLong("hidden_chat_time_$safePeer", hideTimeMs)
        .putLong("hidden_chat_msg_ts_$safePeer", lastKnownMessageTimestampMs)
        .apply()
    }
  }

  fun unhideChatThread(context: Context, uid: String, peerId: String) {
    if (uid.isBlank() || peerId.isBlank()) return
    val safePeer = sanitizeFirestoreId(peerId)
    synchronized(lock) {
      val (prefs, state) = getStateLocked(context, uid)
      if (state.hiddenChats.remove(safePeer)) {
        prefs.edit().putStringSet("hidden_chats", state.hiddenChats.toSet()).apply()
      }
    }
  }

  fun getChatHiddenTimestamp(context: Context, uid: String, peerId: String): Long {
    if (uid.isBlank() || peerId.isBlank()) return 0L
    val safePeer = sanitizeFirestoreId(peerId)
    synchronized(lock) {
      val (_, state) = getStateLocked(context, uid)
      return state.hiddenChatTimes[safePeer] ?: 0L
    }
  }

  fun isChatHidden(
    context: Context,
    uid: String,
    peerId: String,
    lastMessageTimestampMs: Long = 0L,
    lastSenderId: String = ""
  ): Boolean {
    if (uid.isBlank() || peerId.isBlank()) return false
    val safePeer = sanitizeFirestoreId(peerId)
    synchronized(lock) {
      val (prefs, state) = getStateLocked(context, uid)
      if (safePeer !in state.hiddenChats) return false

      if (lastMessageTimestampMs > 0L) {
        val hiddenAt = state.hiddenChatTimes[safePeer] ?: 0L
        val hiddenBaselineMsgTs = state.hiddenChatMsgTs[safePeer] ?: 0L
        val peerSentNewerWithSkew =
          hiddenBaselineMsgTs > 0L &&
            lastMessageTimestampMs > hiddenBaselineMsgTs &&
            lastSenderId.isNotBlank() &&
            lastSenderId != uid &&
            lastMessageTimestampMs >= (hiddenAt - CLOCK_SKEW_TOLERANCE_MS)
        if ((hiddenAt > 0L && lastMessageTimestampMs > hiddenAt) || peerSentNewerWithSkew) {
          if (state.hiddenChats.remove(safePeer)) {
            prefs.edit().putStringSet("hidden_chats", state.hiddenChats.toSet()).apply()
          }
          return false
        }
      }
      return true
    }
  }

  fun hideMessage(context: Context, uid: String, messageId: String) {
    if (uid.isBlank() || messageId.isBlank()) return
    val safeMsg = sanitizeFirestoreId(messageId)
    synchronized(lock) {
      val (prefs, state) = getStateLocked(context, uid)
      if (state.hiddenMsgs.add(safeMsg)) {
        prefs.edit().putStringSet("hidden_msgs", state.hiddenMsgs.toSet()).apply()
      }
    }
  }

  fun isMessageHidden(
    context: Context,
    uid: String,
    messageId: String,
    peerId: String = "",
    messageTimestampMs: Long = 0L
  ): Boolean {
    if (uid.isBlank() || messageId.isBlank()) return false
    val safeMsg = sanitizeFirestoreId(messageId)
    synchronized(lock) {
      val (_, state) = getStateLocked(context, uid)
      if (safeMsg in state.hiddenMsgs) return true

      if (peerId.isNotBlank() && messageTimestampMs > 0L) {
        val safePeer = sanitizeFirestoreId(peerId)
        val threadHiddenAt = state.hiddenChatTimes[safePeer] ?: 0L
        val threadBaselineMsgTs = state.hiddenChatMsgTs[safePeer] ?: 0L
        val isNewerThanBaseline = threadBaselineMsgTs > 0L && messageTimestampMs > threadBaselineMsgTs
        if (threadHiddenAt > 0L && messageTimestampMs <= threadHiddenAt && !isNewerThanBaseline) {
          return true
        }
      }
      return false
    }
  }

  fun clearAllForUser(context: Context, uid: String) {
    if (uid.isBlank()) return
    synchronized(lock) {
      stateByUid.remove(uid)
      val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
      prefs.edit().clear().commit()
    }
  }
}
