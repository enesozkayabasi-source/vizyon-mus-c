package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppAppearanceConfig
import com.example.model.DirectChatMessage
import com.example.model.DirectChatThread
import com.example.model.DirectMessageType
import com.example.model.MusicStoryItem
import com.example.model.MusicTrack
import com.example.model.NotificationType
import com.example.model.PlaybackHistoryRecord
import com.example.model.PublicProfile
import com.example.model.TrackSource
import com.example.model.UiState
import com.example.model.UserNotification
import com.example.model.groupStoriesByUser
import com.example.notifications.NotificationDispatchGuard
import com.example.ui.components.DirectChatThreadSheet
import com.example.ui.components.DirectChatsListSection
import com.example.ui.components.NotificationInboxSheet
import com.example.ui.screens.LibraryScreen
import com.example.ui.theme.VizyonMusicTheme
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class StageUpgradeRobolectricTests {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `groupStoriesByUser groups stories per user chronologically and sorts groups newest first`() {
    val olderUserFirst =
      MusicStoryItem(
        id = "s1",
        userId = "u1",
        userName = "Ayşe",
        trackTitle = "İlk Parça",
        createdAt = Timestamp(Date(1_000_000L))
      )
    val olderUserSecond =
      MusicStoryItem(
        id = "s2",
        userId = "u1",
        userName = "Ayşe",
        trackTitle = "İkinci Parça",
        createdAt = Timestamp(Date(2_000_000L))
      )
    val newerUserOnly =
      MusicStoryItem(
        id = "s3",
        userId = "u2",
        userName = "Kerem",
        trackTitle = "Son Parça",
        createdAt = Timestamp(Date(3_000_000L))
      )

    val groups = groupStoriesByUser(listOf(olderUserSecond, newerUserOnly, olderUserFirst))
    assertEquals(2, groups.size)
    assertEquals("u2", groups[0].userId)
    assertEquals(1, groups[0].stories.size)
    assertEquals("u1", groups[1].userId)
    assertEquals(listOf("s1", "s2"), groups[1].stories.map { it.id })
    assertEquals("s2", groups[1].latestStory.id)
  }

  @Test
  fun `deletedForEveryone message clears voice and track payloads and shows tombstone`() {
    val tombstoneMsg =
      DirectChatMessage(
        id = "m1",
        chatId = "u1__u2",
        senderId = "u1",
        text = "Yanlış mesaj",
        messageType = DirectMessageType.VOICE.name,
        audioBase64 = "ZmFrZWF1ZGlv",
        audioDurationMs = 4000L,
        trackTitle = "Gizli Parça",
        deletedForEveryone = true,
        deletedAtMillis = 123456L
      )

    assertTrue(tombstoneMsg.hasTombstone)
    assertFalse(tombstoneMsg.isVoiceMessage)
    assertNull(tombstoneMsg.toAttachedTrack())
  }

  @Test
  fun `NotificationDispatchGuard deduplicates identical notification content within window`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    NotificationDispatchGuard.clearForUser(context, "test_uid")
    val now = 1_700_000_000_000L

    assertFalse(
      NotificationDispatchGuard.wasContentRecentlyDispatched(
        context = context,
        uidKey = "test_uid",
        senderKey = "peer1",
        typeName = NotificationType.MESSAGE.name,
        messageBody = "Selam, yeni parça süper!",
        nowMs = now
      )
    )

    NotificationDispatchGuard.recordContentDispatched(
      context = context,
      uidKey = "test_uid",
      senderKey = "peer1",
      typeName = NotificationType.MESSAGE.name,
      messageBody = "Selam, yeni parça süper!",
      nowMs = now
    )

    assertTrue(
      NotificationDispatchGuard.wasContentRecentlyDispatched(
        context = context,
        uidKey = "test_uid",
        senderKey = "peer1",
        typeName = NotificationType.MESSAGE.name,
        messageBody = "  selam,   yeni parça süper! ",
        nowMs = now + 30_000L
      )
    )

    assertFalse(
      NotificationDispatchGuard.wasContentRecentlyDispatched(
        context = context,
        uidKey = "test_uid",
        senderKey = "peer1",
        typeName = NotificationType.MESSAGE.name,
        messageBody = "Selam, yeni parça süper!",
        nowMs = now + 180_000L
      )
    )
  }

  @Test
  fun `NotificationInboxSheet lists each notification individually and toggles inline reply`() {
    val n1 =
      UserNotification(
        id = "n1",
        senderId = "peer_a",
        senderName = "Mert",
        type = NotificationType.MESSAGE.name,
        message = "İlk mesaj",
        read = false,
        createdAt = Timestamp(Date(System.currentTimeMillis() - 10_000L))
      )
    val n2 =
      UserNotification(
        id = "n2",
        senderId = "peer_a",
        senderName = "Mert",
        type = NotificationType.MESSAGE.name,
        message = "İkinci ayrı mesaj",
        read = false,
        createdAt = Timestamp(Date(System.currentTimeMillis() - 5_000L))
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(listOf(n2, n1)),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = {},
          onSendInlineReply = { _, _, _ -> Result.success(Unit) },
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(400L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notification_item_n1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notification_item_n2").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("notification_message_stack_n1").fetchSemanticsNodes().size)
    composeTestRule.onNodeWithTag("notification_mark_read_btn_n1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notification_reply_btn_n1", useUnmergedTree = true).assertIsDisplayed().performClick()
    composeTestRule.mainClock.advanceTimeBy(400L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("inline_reply_input_n1", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun `DirectChatsListSection long press shows block, report, and delete actions`() {
    val peer = PublicProfile(id = "p1", userId = "p1", displayName = "Ece Yılmaz", handle = "@ece")
    val thread =
      DirectChatThread(
        id = "me__p1",
        participantIds = listOf("me", "p1"),
        participantNames = mapOf("p1" to "Ece Yılmaz"),
        participantHandles = mapOf("p1" to "@ece"),
        lastMessageText = "Yeni şarkıyı dinledin mi?",
        lastSenderId = "p1"
      )
    var blockedCalled = false
    var reportedCalled = false

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatsListSection(
          chatsState = UiState.Success(listOf(thread)),
          currentUserId = "me",
          publicListeners = listOf(peer),
          onOpenChatThread = {},
          onOpenListenersTab = {},
          onBlockUser = { blockedCalled = true },
          onReportUser = { reportedCalled = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("chat_thread_card_p1").assertIsDisplayed().performTouchInput { longClick() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_thread_actions_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_thread_action_report_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_thread_action_block_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_thread_action_delete_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_thread_action_report_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(reportedCalled)
    assertFalse(blockedCalled)
  }

  @Test
  fun `DirectChatThreadSheet offers Herkesten Sil and Benden Sil and renders tombstone`() {
    val peer = PublicProfile(id = "p1", userId = "p1", displayName = "Can", handle = "@can")
    val myMsg =
      DirectChatMessage(
        id = "msg_mine",
        chatId = "me__p1",
        senderId = "me",
        text = "Hatalı yazdım"
      )
    val deletedMsg =
      DirectChatMessage(
        id = "msg_gone",
        chatId = "me__p1",
        senderId = "me",
        deletedForEveryone = true
      )
    var everyoneDeletedId: String? = null

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "me",
          isFollowerOrFollowing = true,
          messagesState = UiState.Success(listOf(myMsg, deletedMsg)),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          onDeleteMessageForEveryone = { everyoneDeletedId = it.id },
          embeddedInWindow = true,
          appearance = AppAppearanceConfig()
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_msg_tombstone_msg_gone", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithText("Bu mesaj herkes için silindi", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_msg_bubble_msg_mine").performTouchInput { swipeLeft() }
    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("delete_chat_msg_btn_msg_mine").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("confirm_delete_message_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_message_everyone_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_message_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_message_everyone_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("msg_mine", everyoneDeletedId)
  }

  @Test
  fun `LibraryScreen fourth Gecmis tab shows playback history and clears cleanly`() {
    val track =
      MusicTrack(
        trackId = "tr_hist_1",
        title = "Gece Yürüyüşü",
        artistId = "art_1",
        artistName = "Vizyon Sahne",
        source = TrackSource.YOUTUBE
      )
    val record =
      PlaybackHistoryRecord(
        track = track,
        playedAtMs = System.currentTimeMillis() - 120_000L,
        playCount = 3
      )
    var cleared = false

    composeTestRule.setContent {
      VizyonMusicTheme {
        LibraryScreen(
          favoritesState = UiState.Success(emptyList()),
          playlistsState = UiState.Success(emptyList()),
          selectedPlaylistId = null,
          selectedPlaylistTracksState = UiState.Success(emptyList()),
          followedArtistsState = UiState.Success(emptyList()),
          currentTrackId = null,
          isPlaying = false,
          favoriteIds = emptySet(),
          onSelectPlaylist = {},
          onCreatePlaylist = { _, _, _, _, _ -> },
          onDeletePlaylist = {},
          onRemoveTrackFromPlaylist = { _, _ -> },
          onPlayTrack = { _, _ -> },
          onArtistClick = {},
          onToggleFavorite = {},
          onAddToQueue = {},
          onOpenPlaylistPicker = {},
          onShareTrack = {},
          playbackHistory = listOf(record),
          onRemoveHistoryItem = {},
          onClearHistory = { cleared = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("library_tab_3").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("library_history_list").assertIsDisplayed()
    composeTestRule.onNodeWithText("Gece Yürüyüşü").assertIsDisplayed()
    composeTestRule.onNodeWithTag("remove_history_item_tr_hist_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("clear_history_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("confirm_clear_history_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_clear_history_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(cleared)
  }
}
