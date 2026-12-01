package com.example.util

import android.content.Context
import com.example.model.sanitizeFirestoreId

object VizyonChatHideHelper {
  private const val PREF_NAME = "vizyon_chat_hide_prefs"

  fun hideChatThread(context: Context, uid: String, peerId: String, hideTimeMs: Long = System.currentTimeMillis()) {
    if (uid.isBlank() || peerId.isBlank()) return
    val safePeer = sanitizeFirestoreId(peerId)
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    val set = prefs.getStringSet("hidden_chats", emptySet())?.toMutableSet() ?: mutableSetOf()
    set.add(safePeer)
    prefs.edit()
      .putStringSet("hidden_chats", set)
      .putLong("hidden_chat_time_$safePeer", hideTimeMs)
      .apply()
  }

  fun unhideChatThread(context: Context, uid: String, peerId: String) {
    if (uid.isBlank() || peerId.isBlank()) return
    val safePeer = sanitizeFirestoreId(peerId)
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    val set = prefs.getStringSet("hidden_chats", emptySet())?.toMutableSet() ?: return
    if (set.remove(safePeer)) {
      prefs.edit().putStringSet("hidden_chats", set).apply()
    }
  }

  fun getChatHiddenTimestamp(context: Context, uid: String, peerId: String): Long {
    if (uid.isBlank() || peerId.isBlank()) return 0L
    val safePeer = sanitizeFirestoreId(peerId)
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    return prefs.getLong("hidden_chat_time_$safePeer", 0L)
  }

  fun isChatHidden(
    context: Context,
    uid: String,
    peerId: String,
    lastMessageTimestampMs: Long = 0L
  ): Boolean {
    if (uid.isBlank() || peerId.isBlank()) return false
    val safePeer = sanitizeFirestoreId(peerId)
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    val set = prefs.getStringSet("hidden_chats", emptySet()) ?: emptySet()
    if (safePeer !in set) return false

    if (lastMessageTimestampMs > 0L) {
      val hiddenAt = prefs.getLong("hidden_chat_time_$safePeer", 0L)
      if (hiddenAt > 0L && lastMessageTimestampMs > hiddenAt) {
        unhideChatThread(context, uid, safePeer)
        return false
      }
    }
    return true
  }

  fun hideMessage(context: Context, uid: String, messageId: String) {
    if (uid.isBlank() || messageId.isBlank()) return
    val safeMsg = sanitizeFirestoreId(messageId)
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    val set = prefs.getStringSet("hidden_msgs", emptySet())?.toMutableSet() ?: mutableSetOf()
    set.add(safeMsg)
    prefs.edit().putStringSet("hidden_msgs", set).apply()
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
    val prefs = context.applicationContext.getSharedPreferences("${PREF_NAME}_$uid", Context.MODE_PRIVATE)
    val set = prefs.getStringSet("hidden_msgs", emptySet()) ?: emptySet()
    if (safeMsg in set) return true

    if (peerId.isNotBlank() && messageTimestampMs > 0L) {
      val safePeer = sanitizeFirestoreId(peerId)
      val threadHiddenAt = prefs.getLong("hidden_chat_time_$safePeer", 0L)
      if (threadHiddenAt > 0L && messageTimestampMs <= threadHiddenAt) {
        return true
      }
    }
    return false
  }
}
