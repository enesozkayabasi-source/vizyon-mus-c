package com.example

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.example.model.ActivityFeedItem
import com.example.model.ActivityLikeUser
import com.example.model.ChatPrivacy
import com.example.model.DirectChatMessage
import com.example.model.DirectChatThread
import com.example.model.DirectMessageType
import com.example.model.FollowRequest
import com.example.model.MessageRequest
import com.example.model.MusicStoryItem
import com.example.model.MusicTrack
import com.example.model.NotificationType
import com.example.model.PublicProfile
import com.example.model.ReportReason
import com.example.model.StoryCardTheme
import com.example.model.UiState
import com.example.model.UserNotification
import com.example.ui.components.ActivityLikersModalSheet
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.DirectChatThreadSheet
import com.example.ui.components.DirectChatsListSection
import com.example.ui.components.InAppNotificationBubble
import com.example.ui.components.NotificationInboxSheet
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.RequestsModalSheet
import com.example.ui.components.ShareTrackDialog
import com.example.ui.components.SocialFeedTab
import com.example.ui.components.SocialSegmentedTabs
import com.example.ui.components.StoryViewerDialog
import com.example.ui.components.StoryViewerOverlay
import com.example.ui.components.VaultUnlockDialog
import com.example.ui.theme.VizyonMusicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h800dp")
class NotificationAndStoryOverlayRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun otherUserStoryViewer_showsAllBottomActionPanelsCleanly() {
    var dmClicked = false
    val otherStory =
      MusicStoryItem(
        id = "story_other_1",
        userId = "other_user_123",
        userName = "Deniz Aksoy",
        userHandle = "@deniz",
        trackId = "tr_1",
        trackTitle = "Yalnızlık Senfonisi",
        artistId = "art_1",
        artistName = "Sertab Erener",
        note = "Gece yürüyüşüne çok yakışıyor."
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        StoryViewerDialog(
          story = otherStory,
          isAuthor = false,
          onDismiss = {},
          onPlayTrack = {},
          onDeleteStory = {},
          onNotifyMessage = {},
          onOpenAuthorProfile = {},
          onMessageAuthor = { dmClicked = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("story_viewer_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_bottom_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_play_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_dm_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_share_png_btn").assertIsDisplayed()

    composeTestRule.onNodeWithTag("story_viewer_dm_btn").performClick()
    assertTrue(dmClicked)
  }

  @Test
  fun inAppNotificationBubble_andNotificationInbox_displayOnlyDisplayNameWithoutHandle() {
    var dismissed = false
    val incoming =
      UserNotification(
        id = "notif_msg_1",
        senderId = "u_selin",
        senderName = "Selin Yılmaz",
        senderHandle = "@selin_muzik",
        type = NotificationType.MESSAGE.name,
        trackTitle = "Dudu",
        message = "Selin Yılmaz (@selin_muzik): Yeni parçayı dinledin mi?"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        InAppNotificationBubble(
          notification = incoming,
          onOpen = {},
          onDismiss = { dismissed = true }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("in_app_notification_bubble").assertIsDisplayed()
    composeTestRule.onNodeWithText("Selin Yılmaz").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("@selin_muzik", substring = true).fetchSemanticsNodes().size)

    composeTestRule.onNodeWithTag("in_app_notification_dismiss_btn").performClick()
    assertTrue(dismissed)
  }

  @Test
  fun notificationInboxSheet_hidesHandleAndHighlightsDisplayName() {
    val items =
      listOf(
        UserNotification(
          id = "n_inbox_1",
          senderId = "u_emre",
          senderName = "Emre Kaya",
          senderHandle = "@emrekaya",
          type = NotificationType.FOLLOW.name,
          message = "Emre Kaya (@emrekaya) seni takip etmeye başladı!"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(items),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = {},
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notification_item_n_inbox_1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Emre Kaya").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("@emrekaya", substring = true).fetchSemanticsNodes().size)
  }

  @Test
  fun notificationDispatchGuard_deduplicatesSeenNotificationsAcrossBackgroundSyncs() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    com.example.notifications.NotificationDispatchGuard.clearForUser(context, "uid_test")

    com.example.notifications.NotificationDispatchGuard.markBaselineSeen(context, "uid_test", listOf("n1", "n2"))
    assertTrue(com.example.notifications.NotificationDispatchGuard.isBaselineInitialized(context, "uid_test"))

    val firstBatch =
      com.example.notifications.NotificationDispatchGuard.filterAndMarkUnseen(
        context,
        "uid_test",
        listOf("n1", "n2", "n3")
      )
    assertEquals(listOf("n3"), firstBatch)

    val repeatBatch =
      com.example.notifications.NotificationDispatchGuard.filterAndMarkUnseen(
        context,
        "uid_test",
        listOf("n1", "n2", "n3")
      )
    assertTrue(repeatBatch.isEmpty())
  }

  @Test
  @Config(sdk = [24])
  fun legacyApi24_backgroundNotificationPostsCleanlyWithDisplayNameOnly() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    assertTrue(com.example.util.DevicePerfHelper.isConstrainedDevice(context))

    val notif =
      UserNotification(
        id = "n_legacy_1",
        senderId = "u_legacy",
        senderName = "Can Demir",
        senderHandle = "@candemir",
        type = NotificationType.MESSAGE.name,
        message = "Can Demir (@candemir): Eski cihazdan selam!"
      )
    com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, notif)

    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    val shadowNm = org.robolectric.Shadows.shadowOf(nm)
    val posted = shadowNm.allNotifications
    assertTrue(posted.isNotEmpty())
    val extras = posted.last().extras
    assertEquals("Can Demir", extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString())
    assertEquals("Eski cihazdan selam!", extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString())
  }

  @Test
  fun socialSegmentedTabs_omitsCountParenthesesEvenWithPositiveCounts() {
    composeTestRule.setContent {
      VizyonMusicTheme {
        SocialSegmentedTabs(
          selectedTab = SocialFeedTab.ALL,
          followingCount = 14,
          listenersCount = 42,
          chatsCount = 8,
          onSelectTab = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Akış").assertIsDisplayed()
    composeTestRule.onNodeWithText("Takip").assertIsDisplayed()
    composeTestRule.onNodeWithText("Kişiler").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sohbet").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("(", substring = true).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText(")", substring = true).fetchSemanticsNodes().size)
  }

  @Test
  fun consecutiveBackgroundNotifications_accumulatePerSenderInMessagingStyleWithoutGroupCollapse() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    repeat(5) { idx ->
      val notif =
        UserNotification(
          id = "n_multi_${idx + 1}",
          senderId = "u_sender_same",
          senderName = "Selin Kaya",
          type = NotificationType.MESSAGE.name,
          message = "Arka plan mesajı #${idx + 1}"
        )
      com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, notif)
    }

    val shadowNm = org.robolectric.Shadows.shadowOf(nm)
    val posted = shadowNm.allNotifications
    assertTrue(posted.size == 1)
    val single = posted.first()
    assertTrue(single.group == null)
    assertTrue((single.flags and android.app.Notification.FLAG_GROUP_SUMMARY) == 0)
    @Suppress("DEPRECATION")
    val messages = single.extras.getParcelableArray(android.app.Notification.EXTRA_MESSAGES)
    assertEquals(5, messages?.size ?: 0)
  }

  @Test
  fun directChatThreadAndList_confirmDeletionCallbacksWork() {
    var deletedChatPeerId: String? = null
    val peer =
      PublicProfile(
        id = "u_peer_1",
        userId = "u_peer_1",
        displayName = "Deniz Yıldız",
        handle = "@denizy"
      )
    val threads =
      listOf(
        DirectChatThread(
          id = "local__u_peer_1",
          chatId = "local__u_peer_1",
          participantIds = listOf("local", "u_peer_1"),
          participantNames = mapOf("local" to "Ben", "u_peer_1" to "Deniz Yıldız"),
          lastMessageText = "Selam!"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatsListSection(
          chatsState = UiState.Success(threads),
          currentUserId = "local",
          publicListeners = listOf(peer),
          onOpenChatThread = {},
          onOpenListenersTab = {},
          onDeleteChatThread = { deletedChatPeerId = it }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_thread_card_u_peer_1").performTouchInput { swipeLeft() }
    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("delete_chat_btn_u_peer_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("confirm_delete_chat_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_chat_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("u_peer_1", deletedChatPeerId)
  }

  @Test
  fun directChatThreadSheet_confirmsSingleMessageDeletion() {
    var deletedMessageId: String? = null
    val peer =
      PublicProfile(
        id = "u_peer_2",
        userId = "u_peer_2",
        displayName = "Ece Akın",
        handle = "@eceakin"
      )
    val messages =
      listOf(
        DirectChatMessage(
          id = "msg_single_1",
          chatId = "local__u_peer_2",
          senderId = "local",
          senderName = "Ben",
          text = "Bu mesaj silinecek"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "local",
          isFollowerOrFollowing = true,
          messagesState = UiState.Success(messages),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          onDeleteChatThread = {},
          onDeleteMessage = { deletedMessageId = it.id }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(400L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_msg_bubble_msg_single_1").performTouchInput { swipeLeft() }
    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("delete_chat_msg_btn_msg_single_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("confirm_delete_message_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_message_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("msg_single_1", deletedMessageId)
  }

  @Test
  fun profileSoundPreviewCard_displaysAndClicksAllThreeSoundTestButtons() {
    composeTestRule.setContent {
      VizyonMusicTheme {
        com.example.ui.screens.ProfileSoundPreviewCard()
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("sound_preview_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("test_send_sound_btn").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("test_receive_sound_btn").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("test_notify_sound_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun notificationInboxSheet_rendersTodayYesterdayAndOlderTimeGroups() {
    val nowMs = System.currentTimeMillis()
    val oneDayMs = 24L * 60L * 60L * 1000L
    val items =
      listOf(
        UserNotification(
          id = "n_today",
          senderId = "u1",
          senderName = "Selin",
          type = NotificationType.LIKE.name,
          message = "Bugün beğendi",
          createdAt = Timestamp(java.util.Date(nowMs - 60_000L))
        ),
        UserNotification(
          id = "n_yesterday",
          senderId = "u2",
          senderName = "Emre",
          type = NotificationType.FOLLOW.name,
          message = "Dün takip etti",
          createdAt = Timestamp(java.util.Date(nowMs - oneDayMs))
        ),
        UserNotification(
          id = "n_older",
          senderId = "u3",
          senderName = "Deniz",
          type = NotificationType.COMMENT.name,
          message = "Eski yorum",
          createdAt = Timestamp(java.util.Date(nowMs - 5L * oneDayMs))
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(items),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = {},
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("notif_group_header_TODAY").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notif_inbox_lazy_list")
      .performScrollToNode(hasTestTag("notif_group_header_YESTERDAY"))
    composeTestRule.onNodeWithTag("notif_group_header_YESTERDAY").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notif_inbox_lazy_list")
      .performScrollToNode(hasTestTag("notif_group_header_OLDER"))
    composeTestRule.onNodeWithTag("notif_group_header_OLDER").assertIsDisplayed()
  }

  @Test
  fun notificationInboxSheet_swipeLeftAndRight_triggersSingleNotificationDelete() {
    val deletedIds = mutableListOf<String>()
    val items =
      listOf(
        UserNotification(
          id = "n_swipe_left",
          senderId = "u1",
          senderName = "Selin",
          type = NotificationType.MESSAGE.name,
          message = "Sola kaydırınca silinecek"
        ),
        UserNotification(
          id = "n_swipe_right",
          senderId = "u2",
          senderName = "Can",
          type = NotificationType.FOLLOW.name,
          message = "Sağa kaydırınca silinecek"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(items),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = {},
          onDeleteNotification = { deletedIds.add(it.id) },
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("notification_item_n_swipe_left").performTouchInput { swipeLeft() }
    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("notification_item_n_swipe_right").performTouchInput { swipeRight() }
    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()

    assertTrue(deletedIds.contains("n_swipe_left"))
    assertTrue(deletedIds.contains("n_swipe_right"))
  }

  @Test
  fun notificationInboxSheet_threeDotMenu_confirmsClearAllNotifications() {
    var clearedAll = false
    var markedAllRead = false
    val items =
      listOf(
        UserNotification(
          id = "n_clear_1",
          senderId = "u1",
          senderName = "Ece",
          read = false,
          type = NotificationType.LIKE.name,
          message = "Parçanı beğendi"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(items),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = { markedAllRead = true },
          onClearAllNotifications = { clearedAll = true },
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("notif_more_menu_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("mark_all_notifications_read_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(markedAllRead)

    composeTestRule.onNodeWithTag("notif_more_menu_btn").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("clear_all_notifications_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("confirm_clear_notifications_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_clear_notifications_btn").performClick()
    composeTestRule.waitForIdle()

    assertTrue(clearedAll)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w360dp-h640dp")
  fun compactScreen_storyViewer_showsAllBottomActionButtonsWithoutClipping() {
    var played = false
    val story =
      MusicStoryItem(
        id = "story_compact_1",
        userId = "other_u_compact",
        userName = "Mert Kaya",
        userHandle = "@mert",
        trackId = "tr_compact",
        trackTitle = "Uzun Bir Şarkı İsmi Testi",
        artistId = "art_compact",
        artistName = "Duman",
        note = "Kompakt ekranda bile alt butonlar eksiksiz görünmeli."
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        StoryViewerDialog(
          story = story,
          isAuthor = false,
          onDismiss = {},
          onPlayTrack = { played = true },
          onDeleteStory = {},
          onNotifyMessage = {},
          onOpenAuthorProfile = {},
          onMessageAuthor = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("story_viewer_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_bottom_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_play_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_dm_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_share_png_btn").assertIsDisplayed()

    composeTestRule.onNodeWithTag("story_viewer_play_btn").performClick()
    assertTrue(played)
  }

  @Test
  fun inAppStoryViewerOverlay_displaysCenteredHeaderCardAndBottomActionBar() {
    var closed = false
    var dmClicked = false
    val story =
      MusicStoryItem(
        id = "story_overlay_1",
        userId = "other_u_overlay",
        userName = "Aslı Demir",
        userHandle = "@asli",
        trackId = "tr_overlay",
        trackTitle = "Yalnızlık Senfonisi",
        artistId = "art_overlay",
        artistName = "Sertab Erener",
        note = "Merkezde ortalanmış hikaye katmanı."
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        StoryViewerOverlay(
          story = story,
          isAuthor = false,
          onDismiss = { closed = true },
          onPlayTrack = {},
          onDeleteStory = {},
          onNotifyMessage = {},
          onOpenAuthorProfile = {},
          onMessageAuthor = { dmClicked = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("story_viewer_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_bottom_bar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_play_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_dm_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("story_viewer_share_png_btn").assertIsDisplayed()

    composeTestRule.onNodeWithTag("story_viewer_dm_btn").performClick()
    assertTrue(dmClicked)

    composeTestRule.onNodeWithTag("close_story_viewer_btn").performClick()
    assertTrue(closed)
  }

  @Test
  fun consecutiveSixBackgroundNotifications_allPostDistinctlyWithSoundCooldownAndNoGroupCollapse() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val types =
      listOf(
        NotificationType.FOLLOW_REQUEST,
        NotificationType.MESSAGE_REQUEST,
        NotificationType.VOICE_MESSAGE,
        NotificationType.MESSAGE,
        NotificationType.COMMENT,
        NotificationType.FOLLOW
      )
    val startMs = System.currentTimeMillis()
    types.forEachIndexed { idx, nType ->
      val notif =
        UserNotification(
          id = "n_six_${idx + 1}",
          senderId = "u_sender_six_${idx + 1}",
          senderName = "Aylin Demir ${idx + 1}",
          type = nType.name,
          message = "Bildirim testi #${idx + 1}"
        )
      com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, notif)
    }
    val elapsedMs = System.currentTimeMillis() - startMs

    val shadowNm = org.robolectric.Shadows.shadowOf(nm)
    val posted = shadowNm.allNotifications
    assertTrue(posted.size >= 6)
    assertTrue(posted.all { it.group == null })
    assertTrue(posted.none { (it.flags and android.app.Notification.FLAG_GROUP_SUMMARY) != 0 })
    assertTrue(
      "Expected >= 5 cooldown intervals of ${com.example.notifications.VizyonNotificationHelper.MIN_SOUND_COOLDOWN_MS}ms, took ${elapsedMs}ms",
      elapsedMs >= 5L * com.example.notifications.VizyonNotificationHelper.MIN_SOUND_COOLDOWN_MS - 150L
    )
  }

  @Test
  fun requestsModalSheet_switchesTabsAndTriggersAcceptDeclineCallbacks() {
    var acceptedFollowId: String? = null
    var declinedMsgId: String? = null
    val followReq =
      FollowRequest(
        id = "freq_1",
        requesterId = "u_req_1",
        requesterName = "Arda Güler",
        requesterHandle = "@arda"
      )
    val voiceMsgReq =
      MessageRequest(
        id = "mreq_voice_1",
        requesterId = "u_req_2",
        requesterName = "Zeynep Ak",
        requesterHandle = "@zeynepak",
        previewText = "Sesli mesaj isteği gönderdi",
        messageType = DirectMessageType.VOICE.name,
        audioBase64 = "UklGRg==",
        audioDurationMs = 4500L
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        RequestsModalSheet(
          followRequestsState = UiState.Success(listOf(followReq)),
          messageRequestsState = UiState.Success(listOf(voiceMsgReq)),
          onDismiss = {},
          onRespondFollowRequest = { req, accept -> if (accept) acceptedFollowId = req.id },
          onRespondMessageRequest = { req, accept -> if (!accept) declinedMsgId = req.id }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("requests_modal_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("accept_follow_req_freq_1").performClick()
    assertEquals("freq_1", acceptedFollowId)

    composeTestRule.onNodeWithTag("requests_tab_message").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("play_msg_req_voice_mreq_voice_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("decline_msg_req_mreq_voice_1").performClick()
    assertEquals("mreq_voice_1", declinedMsgId)
  }

  @Test
  fun directChatThreadSheet_followersOnlyPeer_allowsSendingMessageRequestAndShowsVoiceRecordBtn() {
    var sentRequestText: String? = null
    val peer =
      PublicProfile(
        id = "u_private_peer",
        userId = "u_private_peer",
        displayName = "Kerem Soylu",
        handle = "@kerem",
        chatPrivacy = ChatPrivacy.FOLLOWERS_ONLY.name
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "local",
          isFollowerOrFollowing = false,
          messagesState = UiState.Success(emptyList()),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          onSendMessageRequest = { sentRequestText = it }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("direct_chat_request_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("direct_chat_voice_record_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("direct_chat_input").performTextInput("Merhaba takip isteği gönderdim")
    composeTestRule.onNodeWithTag("direct_chat_send_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Merhaba takip isteği gönderdim", sentRequestText)
  }

  @Test
  fun reportUserDialog_selectsReasonAndSubmits() {
    var reportedReason: ReportReason? = null
    composeTestRule.setContent {
      VizyonMusicTheme {
        ReportUserDialog(
          targetDisplayName = "Test Kullanıcı",
          onDismiss = {},
          onSubmitReport = { reason, _ -> reportedReason = reason }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("report_user_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("report_reason_HARASSMENT").performClick()
    composeTestRule.onNodeWithTag("submit_report_btn").performClick()
    assertEquals(ReportReason.HARASSMENT, reportedReason)
  }

  @Test
  fun blockUserConfirmDialog_confirmsBlockAction() {
    var blockedConfirmed = false
    composeTestRule.setContent {
      VizyonMusicTheme {
        BlockUserConfirmDialog(
          targetDisplayName = "Test Kullanıcı",
          onDismiss = {},
          onConfirmBlock = { blockedConfirmed = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("block_user_confirm_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_block_user_btn").performClick()
    assertTrue(blockedConfirmed)
  }

  @Test
  fun vaultUnlockDialog_acceptsFourDigitPasscode() {
    var unlockedPasscode: String? = null
    composeTestRule.setContent {
      VizyonMusicTheme {
        VaultUnlockDialog(
          userName = "Deniz",
          errorMessage = null,
          onUnlockSubmit = { unlockedPasscode = it }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("vault_unlock_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("vault_unlock_input").performTextInput("1234")
    composeTestRule.onNodeWithTag("vault_unlock_btn").performClick()
    assertEquals("1234", unlockedPasscode)
  }

  @Test
  fun mergedManifest_removesForegroundServiceAndBootPermissionsAndRegistersFcmService() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_PERMISSIONS or android.content.pm.PackageManager.GET_SERVICES
      )
    val permissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
    assertTrue(!permissions.contains(android.Manifest.permission.FOREGROUND_SERVICE))
    assertTrue(!permissions.contains("android.permission.FOREGROUND_SERVICE_DATA_SYNC"))
    assertTrue(!permissions.contains(android.Manifest.permission.RECEIVE_BOOT_COMPLETED))
    val services = pkgInfo.services?.map { it.name }.orEmpty()
    assertTrue(services.any { it.endsWith("VizyonFirebaseMessagingService") })
  }

  @Test
  fun shareTrackDialog_switchesThreePanelsAndTriggersCallbacks() {
    var feedSharedNote: String? = null
    var storySharedNote: String? = null
    var dmPeerId: String? = null
    val sampleTrack =
      MusicTrack(
        trackId = "tr_share_1",
        title = "Kış Güneşi",
        artistId = "art_tarkan",
        artistName = "Tarkan"
      )
    val peer =
      PublicProfile(
        id = "u_share_peer",
        userId = "u_share_peer",
        displayName = "Mert Akın",
        handle = "@mertakin"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        ShareTrackDialog(
          track = sampleTrack,
          listeners = listOf(peer),
          followingIds = setOf("u_share_peer"),
          onDismiss = {},
          onShareToFeed = { feedSharedNote = it },
          onShareToStory = { note, _ -> storySharedNote = note },
          onSendTrackDirectMessage = { targetPeer, _ -> dmPeerId = targetPeer.userId }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("share_studio_tab_feed").assertIsDisplayed()
    composeTestRule.onNodeWithTag("share_studio_tab_story").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("share_studio_story_preview").assertIsDisplayed()

    composeTestRule.onNodeWithTag("share_studio_tab_dm").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("share_studio_send_dm_u_share_peer").assertIsDisplayed().performClick()
    assertEquals("u_share_peer", dmPeerId)
  }

  @Test
  fun activityLikersModalSheet_rendersLikersAndHandlesSelection() {
    var openedUserId: String? = null
    val post =
      ActivityFeedItem(
        id = "act_likes_1",
        userId = "u_author",
        userName = "Deniz",
        trackTitle = "Dudu",
        likesCount = 1L
      )
    val likers =
      listOf(
        ActivityLikeUser(
          id = "u_liker_1",
          userId = "u_liker_1",
          displayName = "Selin Kaya",
          handle = "@selink"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        ActivityLikersModalSheet(
          activity = post,
          likersState = UiState.Success(likers),
          onDismiss = {},
          onOpenListenerProfile = { openedUserId = it.userId }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("activity_likers_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("activity_liker_item_u_liker_1").assertIsDisplayed().performClick()
    assertEquals("u_liker_1", openedUserId)
  }

  @Test
  fun messagingStyle_rehydratesActiveNotificationHistoryAfterInMemoryClear() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val baseMs = System.currentTimeMillis() - 10_000L
    repeat(2) { idx ->
      val notif =
        UserNotification(
          id = "n_rehydrate_${idx + 1}",
          senderId = "u_rehydrate_sender",
          senderName = "Merve Ak",
          type = NotificationType.MESSAGE.name,
          message = "İlk oturum mesajı #${idx + 1}",
          createdAt = Timestamp(java.util.Date(baseMs + idx * 1000L))
        )
      com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, notif)
    }

    // Simulate process death & cold wake-up by wiping in-memory history while NotificationManager keeps active notification
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val coldWakeNotif =
      UserNotification(
        id = "n_rehydrate_3",
        senderId = "u_rehydrate_sender",
        senderName = "Merve Ak",
        type = NotificationType.MESSAGE.name,
        message = "Uygulama kapalıyken gelen FCM mesajı #3",
        createdAt = Timestamp(java.util.Date(baseMs + 5000L))
      )
    com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, coldWakeNotif)

    val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications
    assertEquals(1, posted.size)
    @Suppress("DEPRECATION")
    val messages = posted.first().extras.getParcelableArray(android.app.Notification.EXTRA_MESSAGES)
    assertEquals(3, messages?.size ?: 0)
  }

  @Test
  fun fcmService_coldStartDataOnlyPayload_createsChannelPostsNotificationAndDeduplicates() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()
    com.example.notifications.NotificationDispatchGuard.clearForUser(context, "u_recipient_fcm")

    val service =
      org.robolectric.Robolectric.setupService(com.example.notifications.VizyonFirebaseMessagingService::class.java)
    val remoteMessage =
      com.google.firebase.messaging.RemoteMessage.Builder("fcm_sender@gcm.googleapis.com")
        .setMessageId("fcm_msg_cold_1")
        .addData("notificationId", "notif_fcm_cold_1")
        .addData("recipientId", "u_recipient_fcm")
        .addData("senderId", "u_sender_fcm")
        .addData("senderName", "Arda Şen")
        .addData("type", NotificationType.MESSAGE.name)
        .addData("message", "Uygulama kapalıyken gelen test mesajı")
        .build()

    service.onMessageReceived(remoteMessage)
    // Duplicate redelivery of the same notificationId should be suppressed by NotificationDispatchGuard
    service.onMessageReceived(remoteMessage)

    assertTrue(nm.getNotificationChannel(com.example.notifications.VizyonNotificationHelper.CHANNEL_MESSAGES) != null)
    val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications
    assertEquals(1, posted.size)
    @Suppress("DEPRECATION")
    val messages = posted.first().extras.getParcelableArray(android.app.Notification.EXTRA_MESSAGES)
    assertEquals(1, messages?.size ?: 0)
  }

  @Test
  fun mergedManifest_declaresFcmDefaultChannelAndIconMetadata() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val appInfo =
      context.packageManager.getApplicationInfo(
        context.packageName,
        android.content.pm.PackageManager.GET_META_DATA
      )
    val meta = appInfo.metaData
    assertEquals(
      com.example.notifications.VizyonNotificationHelper.CHANNEL_MESSAGES,
      meta.getString("com.google.firebase.messaging.default_notification_channel_id")
    )
    assertTrue(meta.getInt("com.google.firebase.messaging.default_notification_icon", 0) != 0)
  }

  @Test
  fun directChatThreadSheet_blockedByPeer_displaysBlockedPanelAndHidesComposer() {
    val peer =
      PublicProfile(
        id = "u_blocker",
        userId = "u_blocker",
        displayName = "Bora Yılmaz",
        handle = "@boray"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "u_me",
          isFollowerOrFollowing = true,
          isBlockedByPeer = true,
          messagesState = UiState.Success(emptyList()),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_blocked_by_peer_panel").assertIsDisplayed()
    composeTestRule.onNodeWithText("Bu kişi tarafından engellendiniz").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("direct_chat_input")).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("direct_chat_send_btn")).fetchSemanticsNodes().size)
  }

  @Test
  fun reportUserDialog_transitionsToPostReportBlockStepAndTriggersCallback() {
    var reportedReason: ReportReason? = null
    var blockedAfterReport = false

    composeTestRule.setContent {
      VizyonMusicTheme {
        ReportUserDialog(
          targetDisplayName = "Kaya Aksoy",
          isAlreadyBlocked = false,
          onDismiss = {},
          onSubmitReport = { reason, _ -> reportedReason = reason },
          onBlockAfterReport = { blockedAfterReport = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("report_reason_SPAM").performClick()
    composeTestRule.onNodeWithTag("submit_report_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals(ReportReason.SPAM, reportedReason)

    composeTestRule.onNodeWithTag("report_post_block_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    assertTrue(blockedAfterReport)
  }

  @Test
  fun profileAboutPrivacySubScreen_showsStreamlinedPrivacyAndInstantNotificationsOnly() {
    var toggledNotifs: Boolean? = null

    composeTestRule.setContent {
      VizyonMusicTheme {
        com.example.ui.screens.ProfileAboutPrivacySubScreen(
          appearance = com.example.model.AppAppearanceConfig(notificationsEnabled = true),
          unreadNotificationCount = 3,
          bridgeStatus = null,
          blockedUsers = emptyList(),
          firebaseUid = "uid_privacy_test",
          onBack = {},
          onChatPrivacyChange = {},
          onRequireFollowApprovalToggle = {},
          onNotificationsToggle = { toggledNotifs = it },
          onBackgroundNotifServiceToggle = {},
          onOpenNotifications = {},
          onUnblockUser = {},
          onOpenDataSafety = {},
          onRefreshFcmToken = {},
          onSendTestNotification = {},
          onNotifyMessage = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("about_chat_privacy_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_follow_approval_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("profile_about_privacy_subscreen")
      .performScrollToNode(hasTestTag("notifications_permission_switch"))
    composeTestRule.onNodeWithTag("notifications_permission_switch").assertIsDisplayed().performClick()
    assertEquals(false, toggledNotifs)
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("profile_bg_notif_card")).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("blocked_users_management_card")).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("notifications_open_inbox_btn")).fetchSemanticsNodes().size)
  }

  @Test
  fun appearanceSettingsScreen_showsToplulugumLabelInsteadOfBaglantilar() {
    composeTestRule.setContent {
      VizyonMusicTheme {
        com.example.ui.screens.AppearanceSettingsScreen(
          isSignedIn = true,
          firebaseUid = "uid_1",
          firebaseEmail = "user@example.com",
          userPhotoUrl = "",
          unreadNotificationCount = 0,
          appearance = com.example.model.AppAppearanceConfig(),
          userProfileState = UiState.Success(com.example.model.UserProfile(displayName = "Ali", handle = "@ali")),
          bridgeStatus = null,
          isDeletingAccount = false,
          onThemeModeChange = {},
          onAccentChange = {},
          onCornerDensityChange = {},
          onLanguageChange = {},
          onShareActivityToggle = {},
          onNotificationsToggle = {},
          onPickProfilePhoto = {},
          onOpenNotifications = {},
          onSaveProfile = { _, _, _, _, _ -> },
          onDeleteAccount = { _, _, _ -> },
          onNotifyMessage = {},
          onSignedOut = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("profile_open_follow_lists_btn").assertIsDisplayed()
    composeTestRule.onNodeWithText("Topluluğum").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithText("Bağlantılar", substring = true).fetchSemanticsNodes().size)
  }

  @Test
  fun nowPlayingModal_omitsSwitchMatchedVideoChip() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val webView = android.webkit.WebView(context)
    val track =
      MusicTrack(
        trackId = "tr_np_1",
        title = "Firuze",
        artistId = "art_sezen",
        artistName = "Sezen Aksu",
        youtubeVideoId = "dQw4w9WgXcQ"
      )
    val state =
      com.example.player.PlaybackUiState(
        currentTrack = track,
        queue = listOf(track),
        activeVideoId = "dQw4w9WgXcQ",
        isPlaying = true,
        isPlayerReady = true
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        com.example.ui.components.NowPlayingModal(
          playbackState = state,
          lyricsState = UiState.Success(null),
          sharedWebView = webView,
          isFavorite = false,
          onDismiss = {},
          onIFrameLoadFailure = {},
          onRetryVideo = {},
          onPlayPauseClick = {},
          onSeekTo = {},
          onNextClick = {},
          onPreviousClick = {},
          onToggleShuffle = {},
          onCycleRepeat = {},
          onToggleFavorite = {},
          onOpenPlaylistPicker = {},
          onShareTrack = {},
          onRefreshLyrics = {},
          onArtistClick = {},
          onSelectTrackFromQueue = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("now_playing_modal").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodes(hasTestTag("switch_matched_video_btn")).fetchSemanticsNodes().size)
    assertEquals(0, composeTestRule.onAllNodesWithText("Videoyu Değiştir", substring = true).fetchSemanticsNodes().size)
  }

  @Test
  fun notificationDispatchGuard_persistsUidTokenAndBlockedSenderSuppression() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    com.example.notifications.NotificationDispatchGuard.clearForUser(context, "uid_guard_1")
    com.example.notifications.NotificationDispatchGuard.setLastActiveUserId(context, "uid_guard_1")
    com.example.notifications.NotificationDispatchGuard.cacheFcmToken(context, "token_abc_123456789")
    com.example.notifications.NotificationDispatchGuard.markTokenSyncedForUser(
      context = context,
      uid = "uid_guard_1",
      token = "token_abc_123456789",
      pushEnabled = true
    )
    com.example.notifications.NotificationDispatchGuard.setBlockedUserIds(context, "uid_guard_1", setOf("u_bad_sender"))

    assertEquals("uid_guard_1", com.example.notifications.NotificationDispatchGuard.getLastActiveUserId(context))
    assertEquals("token_abc_123456789", com.example.notifications.NotificationDispatchGuard.getCachedFcmToken(context))
    assertTrue(com.example.notifications.NotificationDispatchGuard.isTokenSyncedForUser(context, "uid_guard_1"))
    assertTrue(com.example.notifications.NotificationDispatchGuard.isSenderBlocked(context, "uid_guard_1", "u_bad_sender"))
    assertTrue(!com.example.notifications.NotificationDispatchGuard.isSenderBlocked(context, "uid_guard_1", "u_ok_sender"))
  }

  @Test
  fun directChatThreadSheet_whenBlockedByPeer_showsBlockedPanelAndDisablesComposer() {
    val blockedPeer =
      PublicProfile(
        id = "u_kuzey_blk",
        userId = "u_kuzey_blk",
        displayName = "Kuzey Demir",
        handle = "@kuzey_blk"
      )
    val threadId = "local__${blockedPeer.userId}"
    val msgs =
      listOf(
        DirectChatMessage(
          id = "dm_blk_1",
          chatId = threadId,
          senderId = blockedPeer.userId,
          senderName = blockedPeer.displayName,
          text = "Önceki mesaj"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = blockedPeer,
          currentUserId = "local",
          isFollowerOrFollowing = true,
          isBlockedByPeer = true,
          messagesState = UiState.Success(msgs),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          onDeleteChatThread = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_blocked_by_peer_panel").assertIsDisplayed()
    composeTestRule.onNodeWithText("Bu kişi tarafından engellendiniz").assertIsDisplayed()
  }

  @Test
  fun profileEditSubScreen_publicAndPrivateAccountToggleSavesSelection() {
    var savedReqApproval: Boolean? = null

    composeTestRule.setContent {
      VizyonMusicTheme {
        com.example.ui.screens.ProfileEditSubScreen(
          userPhotoUrl = "",
          initialDisplayName = "Ece",
          initialHandle = "@ece",
          initialBio = "Pop",
          initialShareActivity = true,
          initialRequireFollowApproval = false,
          onBack = {},
          onPickProfilePhoto = {},
          onShareActivityToggle = {},
          onSaveProfile = { _, _, _, _, req -> savedReqApproval = req }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("profile_edit_subscreen")
      .performScrollToNode(hasTestTag("profile_account_private_btn"))
    composeTestRule.onNodeWithTag("profile_account_private_btn").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("profile_edit_subscreen")
      .performScrollToNode(hasTestTag("save_profile_btn"))
    composeTestRule.onNodeWithTag("save_profile_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals(true, savedReqApproval)
  }

  @Test
  fun followConnectionsModalSheet_ownCommunityShowsThirdBlockedTabAndUnblocks() {
    var unblockedId: String? = null
    val blocked =
      listOf(
        com.example.model.BlockedUser(
          id = "u_blk_99",
          blockedUserId = "u_blk_99",
          displayName = "Engelli Hesap",
          handle = "@engelli99"
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        com.example.ui.components.FollowConnectionsModalSheet(
          title = "Ali • Topluluğum",
          followersState = UiState.Success(emptyList()),
          followingState = UiState.Success(emptyList()),
          currentUserId = "u_me",
          myFollowingIds = emptySet(),
          onDismiss = {},
          onOpenProfileById = {},
          onOpenChatById = {},
          blockedUsers = blocked,
          isOwnCommunity = true,
          onUnblockUser = { unblockedId = it }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("follow_modal_tab_0").assertIsDisplayed()
    composeTestRule.onNodeWithTag("follow_modal_tab_1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("follow_modal_tab_2").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("community_blocked_users_list").assertIsDisplayed()
    composeTestRule.onNodeWithTag("community_unblock_btn_u_blk_99").performClick()
    assertEquals("u_blk_99", unblockedId)
  }

  @Test
  fun directChatThreadSheet_embeddedMode_opensProfileChatSettingsAndShowsReadReceipts() {
    var openedProfile = false
    var selectedBg: com.example.model.ChatBackgroundTheme? = null
    var selectedBubble: com.example.model.ChatBubbleStyle? = null
    val peer =
      PublicProfile(
        id = "u_peer_read",
        userId = "u_peer_read",
        displayName = "Zeynep Kaya",
        handle = "@zeynep"
      )
    val msgs =
      listOf(
        DirectChatMessage(
          id = "msg_seen_1",
          chatId = "u_me__u_peer_read",
          senderId = "u_me",
          senderName = "Ben",
          text = "Görüldü testi",
          createdAt = Timestamp(java.util.Date(10_000L))
        ),
        DirectChatMessage(
          id = "msg_sent_2",
          chatId = "u_me__u_peer_read",
          senderId = "u_me",
          senderName = "Ben",
          text = "Henüz görülmedi",
          createdAt = Timestamp(java.util.Date(20_000L))
        )
      )
    val thread =
      DirectChatThread(
        id = "u_me__u_peer_read",
        chatId = "u_me__u_peer_read",
        participantIds = listOf("u_me", "u_peer_read"),
        lastReadAtBy = mapOf("u_peer_read" to 15_000L)
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "u_me",
          isFollowerOrFollowing = true,
          messagesState = UiState.Success(msgs),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          embeddedInWindow = true,
          chatThread = thread,
          onOpenPeerProfile = { openedProfile = true },
          onSelectChatBackground = { selectedBg = it },
          onSelectChatBubbleStyle = { selectedBubble = it }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(400L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("msg_read_receipt_seen_msg_seen_1", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("msg_read_receipt_sent_msg_sent_2", useUnmergedTree = true).assertExists()

    composeTestRule.onNodeWithTag("chat_header_profile_btn").performClick()
    assertTrue(openedProfile)

    composeTestRule.onNodeWithTag("chat_settings_btn").assertIsDisplayed().performClick()
    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_settings_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_bg_theme_AMOLED_STARS").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("chat_bubble_style_STUDIO_GRADIENT").performScrollTo().performClick()
    assertEquals(com.example.model.ChatBackgroundTheme.AMOLED_STARS, selectedBg)
    assertEquals(com.example.model.ChatBubbleStyle.STUDIO_GRADIENT, selectedBubble)

    composeTestRule.onNodeWithTag("chat_report_user_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_block_user_btn").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("delete_active_chat_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun vizyonNotificationHelper_messageNotification_attachesStudioActionsAndSubtext() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val notif =
      UserNotification(
        id = "notif_shade_studio_1",
        recipientId = "u_me",
        senderId = "u_selim",
        senderName = "Selim Kaya",
        senderHandle = "@selim",
        type = NotificationType.MESSAGE.name,
        message = "Bu şarkıya bayılacaksın!",
        createdAt = Timestamp(java.util.Date(50_000L))
      )
    com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, notif)

    val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications
    assertEquals(1, posted.size)
    val postedNotif = posted.first()
    assertTrue(postedNotif.actions != null && postedNotif.actions.size >= 2)
    val titles = postedNotif.actions.map { it.title.toString() }
    assertTrue(titles.any { it.contains("Yanıtla") })
    assertTrue(titles.any { it.contains("Okundu") })
    val subText = postedNotif.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
    assertTrue(subText.contains("Vizyon Stüdyo"))
  }

  @Test
  fun vizyonNotificationHelper_mergedHistoryJsonPreservesIsMeFlag() {
    val lines =
      listOf(
        com.example.notifications.VizyonNotificationHelper.MessagingHistoryEntry(
          senderName = "Ece",
          body = "Merhaba!",
          timestampMs = 100L,
          isMe = false
        ),
        com.example.notifications.VizyonNotificationHelper.MessagingHistoryEntry(
          senderName = "Sen",
          body = "Selam!",
          timestampMs = 200L,
          isMe = true
        )
      )
    val encoded = com.example.notifications.VizyonNotificationHelper.encodeHistoryJson(lines)
    val decoded = com.example.notifications.VizyonNotificationHelper.decodeHistoryJson(encoded)
    assertEquals(2, decoded.size)
    assertFalse(decoded[0].isMe)
    assertTrue(decoded[1].isMe)
    assertEquals("Selam!", decoded[1].body)
  }

  @Test
  @Config(sdk = [36], qualifiers = "w411dp-h420dp")
  fun directChatThreadSheet_embeddedMode_compactImeHeight_keepsHeaderInputAndSendButtonVisible() {
    var sentMessage: String? = null
    val peer =
      PublicProfile(
        id = "u_peer_ime",
        userId = "u_peer_ime",
        displayName = "Deniz Keyboard Test",
        handle = "@denizime"
      )
    val msgs =
      (1..12).map { idx ->
        DirectChatMessage(
          id = "ime_msg_$idx",
          chatId = "u_me__u_peer_ime",
          senderId = if (idx % 2 == 0) "u_me" else "u_peer_ime",
          senderName = if (idx % 2 == 0) "Ben" else "Deniz Keyboard Test",
          text = "Uzun mesaj satırı #$idx"
        )
      }

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "u_me",
          isFollowerOrFollowing = true,
          messagesState = UiState.Success(msgs),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { txt, _ -> sentMessage = txt },
          onPlayTrack = {},
          embeddedInWindow = true
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(450L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("chat_header_profile_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("direct_chat_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("direct_chat_send_btn").assertIsDisplayed()

    composeTestRule.onNodeWithTag("direct_chat_input").performTextInput("Klavye acikken mesaj")
    composeTestRule.onNodeWithTag("direct_chat_send_btn").performClick()
    composeTestRule.waitForIdle()
    assertEquals("Klavye acikken mesaj", sentMessage)
  }

  @Test
  fun fcmWorkerWakeHelper_ignoresBlankAndPlaceholderUrlsSafely() {
    com.example.notifications.FcmWorkerWakeHelper.pingWakeAsync("")
    com.example.notifications.FcmWorkerWakeHelper.pingWakeAsync("   ")
    com.example.notifications.FcmWorkerWakeHelper.pingWakeAsync("MY_FCM_WORKER_WAKE_URL")
    com.example.notifications.FcmWorkerWakeHelper.pingWakeAsync("ftp://not-http.example.com")
    assertTrue(true)
  }

  @Test
  fun notificationInboxSheet_showsReadStatusBadgeMarkReadAndReplyButtons() {
    var markedAllRead = false
    var singleMarkedId: String? = null
    var repliedId: String? = null
    val items =
      listOf(
        UserNotification(
          id = "n_unread_dm",
          senderId = "u_selin",
          senderName = "Selin Ak",
          type = NotificationType.MESSAGE.name,
          message = "Yeni şarkıyı dinledin mi?",
          read = false
        ),
        UserNotification(
          id = "n_read_dm",
          senderId = "u_emre",
          senderName = "Emre Can",
          type = NotificationType.MESSAGE.name,
          message = "Görüşürüz!",
          read = true
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(items),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = { markedAllRead = true },
          onMarkNotificationRead = { singleMarkedId = it.id },
          onReplyNotification = { repliedId = it.id },
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("header_mark_all_read_btn").assertIsDisplayed().performClick()
    assertTrue(markedAllRead)

    composeTestRule.onNodeWithTag("notification_read_status_n_unread_dm", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("notification_read_status_n_read_dm", useUnmergedTree = true).assertExists()
    composeTestRule.onNodeWithTag("notification_mark_read_btn_n_unread_dm").assertIsDisplayed().performClick()
    assertEquals("n_unread_dm", singleMarkedId)

    composeTestRule.onNodeWithTag("notification_reply_btn_n_unread_dm").assertIsDisplayed().performClick()
    assertEquals("n_unread_dm", repliedId)
  }

  @Test
  fun vizyonNotificationHelper_localTestNotification_includesReplyAndMarkReadActions() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val probe =
      UserNotification(
        id = "local_test_probe_1",
        recipientId = "u_me",
        senderId = "vizyon_channel_probe",
        senderName = "Vizyon Bildirim Testi",
        type = NotificationType.MESSAGE.name,
        message = "Test bildirimi"
      )
    com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, probe)

    val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications
    assertEquals(1, posted.size)
    val titles = posted.first().actions?.map { it.title.toString() }.orEmpty()
    assertTrue(titles.any { it.contains("Yanıtla") })
    assertTrue(titles.any { it.contains("Okundu") })
  }

  @Test
  fun notificationInboxSheet_groupsSameSenderMessagesAndTriggersReply() {
    val nowMs = System.currentTimeMillis()
    var repliedNotifId = ""
    val batchMarkedIds = mutableListOf<String>()

    val items =
      listOf(
        UserNotification(
          id = "n_grp_2",
          senderId = "u_kerem",
          senderName = "Kerem Demir",
          type = NotificationType.MESSAGE.name,
          message = "Nasılsın?",
          read = false,
          createdAt = Timestamp(java.util.Date(nowMs - 5_000L))
        ),
        UserNotification(
          id = "n_grp_1",
          senderId = "u_kerem",
          senderName = "Kerem Demir",
          type = NotificationType.MESSAGE.name,
          message = "Selam kanka!",
          read = false,
          createdAt = Timestamp(java.util.Date(nowMs - 30_000L))
        )
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Success(items),
          onDismiss = {},
          onNotificationClick = { repliedNotifId = it.id },
          onMarkAllRead = {},
          onMarkNotificationsRead = { list -> batchMarkedIds.addAll(list.map { it.id }) },
          onReplyNotification = { repliedNotifId = it.id },
          onPermissionResultMessage = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("notification_item_n_grp_2").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notification_item_n_grp_1").assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("notification_message_stack_n_grp_2", useUnmergedTree = true).fetchSemanticsNodes().size)

    composeTestRule.onNodeWithTag("notification_reply_btn_n_grp_2").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    assertEquals("n_grp_2", repliedNotifId)

    composeTestRule.onNodeWithTag("notification_mark_read_btn_n_grp_2").performClick()
    assertEquals(listOf("n_grp_2"), batchMarkedIds)
  }

  @Test
  fun fcmWorkerWakeHelper_normalizesAndResolvesRuntimeCustomUrl() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    com.example.notifications.NotificationDispatchGuard.setCustomFcmWorkerWakeUrl(context, "")
    assertEquals(
      "https://vizyon-worker.onrender.com",
      com.example.notifications.FcmWorkerWakeHelper.normalizeBaseUrl("vizyon-worker.onrender.com/wake")
    )
    assertEquals("", com.example.notifications.FcmWorkerWakeHelper.normalizeBaseUrl("MY_FCM_WORKER_WAKE_URL"))

    com.example.notifications.NotificationDispatchGuard.setCustomFcmWorkerWakeUrl(
      context,
      "https://vizyon-custom.onrender.com/health"
    )
    assertEquals(
      "https://vizyon-custom.onrender.com",
      com.example.notifications.FcmWorkerWakeHelper.resolveConfiguredBaseUrl(context)
    )
    com.example.notifications.NotificationDispatchGuard.setCustomFcmWorkerWakeUrl(context, "")
  }

  @Test
  fun vizyonChatHideHelper_hidesForCurrentUserAndAutoUnhidesOnNewMessage() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    val myUid = "user_me_123"
    val peerUid = "user_peer_456"
    val otherUid = "user_other_789"

    val hideTime = 1_000_000L
    com.example.util.VizyonChatHideHelper.hideChatThread(context, myUid, peerUid, hideTime)

    // Hidden for myUid
    assertTrue(com.example.util.VizyonChatHideHelper.isChatHidden(context, myUid, peerUid))
    // Not hidden for otherUid (keeps conversation intact on peer's device)
    assertFalse(com.example.util.VizyonChatHideHelper.isChatHidden(context, otherUid, peerUid))

    // Old message before hide time is considered hidden
    assertTrue(com.example.util.VizyonChatHideHelper.isMessageHidden(context, myUid, "msg_old", peerUid, hideTime - 100L))

    // New message after hide time automatically unhides the chat
    assertFalse(com.example.util.VizyonChatHideHelper.isChatHidden(context, myUid, peerUid, hideTime + 500L))
    // And message after hide time is NOT hidden
    assertFalse(com.example.util.VizyonChatHideHelper.isMessageHidden(context, myUid, "msg_new", peerUid, hideTime + 500L))

    // Test explicit single message hide
    com.example.util.VizyonChatHideHelper.hideMessage(context, myUid, "msg_single_delete")
    assertTrue(com.example.util.VizyonChatHideHelper.isMessageHidden(context, myUid, "msg_single_delete"))
    assertFalse(com.example.util.VizyonChatHideHelper.isMessageHidden(context, otherUid, "msg_single_delete"))
  }

  @Test
  fun deleteChatDialog_showsBendenSilAndKeepsPeerIntact() {
    var confirmed = false
    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatsListSection(
          chatsState = UiState.Success(
            listOf(
              DirectChatThread(
                id = "thread_test_1",
                chatId = "thread_test_1",
                participantIds = listOf("me", "peer_ali"),
                participantNames = mapOf("peer_ali" to "Ali"),
                lastMessageText = "Selam!"
              )
            )
          ),
          currentUserId = "me",
          publicListeners = emptyList(),
          onOpenChatThread = {},
          onOpenListenersTab = {},
          onDeleteChatThread = { confirmed = true }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_thread_card_peer_ali").performTouchInput { swipeLeft() }
    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("delete_chat_btn_peer_ali").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("confirm_delete_chat_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("Sohbeti Benden Sil").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_chat_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    assertTrue(confirmed)
  }

  @Test
  fun vizyonNotificationHelper_messageNotification_setsShortcutIdAndRemoteInputActions() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val notif =
      UserNotification(
        id = "notif_conv_1",
        recipientId = "u_me",
        senderId = "u_ece_conv",
        senderName = "Ece Akın",
        type = NotificationType.MESSAGE.name,
        message = "Selam, yeni parça efsane!",
        targetType = "CHAT",
        targetId = "u_ece_conv",
        createdAt = Timestamp(java.util.Date(90_000L))
      )
    val postedOk = com.example.notifications.VizyonNotificationHelper.postFcmNotificationFast(context, notif)
    assertTrue(postedOk)

    val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications
    assertEquals(1, posted.size)
    val sysNotif = posted.first()
    assertEquals("vizyon_chat_u_ece_conv", sysNotif.shortcutId)
    val actions = sysNotif.actions?.toList().orEmpty()
    assertTrue(actions.size >= 2)
    val replyAction = actions.firstOrNull { it.title.toString().contains("Yanıtla") }
    assertTrue(replyAction != null && replyAction.remoteInputs?.isNotEmpty() == true)
    assertTrue(actions.any { it.title.toString() == "Okundu İşaretle" })
  }

  @Test
  fun inAppNotificationBubble_showsMarkReadAndInlineReplyComposer() {
    var markedId = ""
    var sentReply = ""
    var dismissed = false
    val incoming =
      UserNotification(
        id = "notif_bubble_action_1",
        senderId = "u_deniz",
        senderName = "Deniz Kaya",
        type = NotificationType.MESSAGE.name,
        message = "Müzik dinliyor musun?",
        targetType = "CHAT",
        targetId = "u_deniz"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        InAppNotificationBubble(
          notification = incoming,
          onOpen = {},
          onDismiss = { dismissed = true },
          onMarkRead = { markedId = it.id },
          onSendInlineReply = { _, txt ->
            sentReply = txt
            Result.success(Unit)
          }
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("in_app_notification_reply_btn", useUnmergedTree = true).assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("in_app_notification_reply_input", useUnmergedTree = true).assertIsDisplayed().performTextInput("Evet, harika!")
    composeTestRule.onNodeWithTag("in_app_notification_reply_send_btn", useUnmergedTree = true).performClick()
    composeTestRule.waitForIdle()

    assertEquals("Evet, harika!", sentReply)
    assertTrue(dismissed)
  }

  @Test
  fun inAppNotificationBubble_markReadButtonTriggersReadAndDismiss() {
    var markedId = ""
    var dismissed = false
    val incoming =
      UserNotification(
        id = "notif_bubble_action_2",
        senderId = "u_deniz",
        senderName = "Deniz Kaya",
        type = NotificationType.MESSAGE.name,
        message = "Müzik dinliyor musun?",
        targetType = "CHAT",
        targetId = "u_deniz"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        InAppNotificationBubble(
          notification = incoming,
          onOpen = {},
          onDismiss = { dismissed = true },
          onMarkRead = { markedId = it.id },
          onSendInlineReply = { _, _ -> Result.success(Unit) }
        )
      }
    }
    composeTestRule.mainClock.advanceTimeBy(300L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("in_app_notification_mark_read_btn", useUnmergedTree = true).assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()

    assertEquals("notif_bubble_action_2", markedId)
    assertTrue(dismissed)
  }

  @Test
  fun notificationHelper_appendSelfReplyToNotification_clearsUnreadCountAndUpdatesToOkundu() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    nm.cancelAll()
    com.example.notifications.VizyonNotificationHelper.clearAllHistory()

    val incoming =
      UserNotification(
        id = "n_reply_read_1",
        senderId = "u_selin_reply",
        senderName = "Selin Acar",
        type = NotificationType.MESSAGE.name,
        message = "Stüdyoda mısın?"
      )
    com.example.notifications.VizyonNotificationHelper.postSocialNotificationSync(context, incoming)
    val initialActiveId =
      nm.activeNotifications.firstOrNull()?.id
        ?: "${com.example.notifications.VizyonNotificationHelper.CHANNEL_MESSAGES}_u_selin_reply".let {
          "thread_$it".hashCode()
        }
    com.example.notifications.VizyonNotificationHelper.appendSelfReplyToNotification(
      context = context,
      channelId = com.example.notifications.VizyonNotificationHelper.CHANNEL_MESSAGES,
      threadNotifId = initialActiveId,
      notificationId = "n_reply_read_1",
      senderId = "u_selin_reply",
      senderName = "Selin Acar",
      recipientId = "u_me",
      targetType = "CHAT",
      notifTypeRaw = NotificationType.MESSAGE.name,
      replyBody = "Evet geldim",
      delivered = true
    )

    val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications
    assertEquals(1, posted.size)
    val updated = posted.first()
    assertEquals(0, updated.number)
    val subText = updated.extras.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
    assertTrue("Expected Okundu subtext, got '$subText'", subText.contains("Okundu", ignoreCase = true))
    val actions = updated.actions?.toList().orEmpty()
    assertTrue(actions.any { it.title.toString().contains("Yanıtla") })
    assertTrue(actions.none { it.title.toString() == "Okundu İşaretle" })
  }

  @Test
  fun chatSettingsModalSheet_displaysLiveWhatsAppPreviewFiveThemesAndGalleryButtonAcrossAppThemes() {
    var selectedTheme: com.example.model.ChatBackgroundTheme? = null
    val initialAppearance =
      com.example.model.AppAppearanceConfig(
        themeMode = com.example.model.AppThemeMode.LIGHT,
        chatBackgroundTheme = com.example.model.ChatBackgroundTheme.STUDIO_DEFAULT
      )

    composeTestRule.setContent {
      VizyonMusicTheme(appearance = initialAppearance) {
        com.example.ui.components.ChatSettingsModalSheet(
          peerName = "Deniz Aksoy",
          appearance = initialAppearance,
          onDismiss = {},
          onSelectChatBackground = { selectedTheme = it },
          onSelectChatBubbleStyle = {},
          onPickChatWallpaper = {},
          onResetChatWallpaper = {},
          onReportUser = {},
          onBlockUser = {},
          onDeleteChatThread = {}
        )
      }
    }

    composeTestRule.mainClock.advanceTimeBy(350L)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_settings_sheet").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_settings_live_preview").assertIsDisplayed()
    composeTestRule.onNodeWithTag("chat_bg_categories_row").assertIsDisplayed()

    assertEquals(10, com.example.ui.components.STUDIO_CHAT_WALLPAPER_PRESETS.size)
    com.example.ui.components.STUDIO_CHAT_WALLPAPER_PRESETS.forEach { bg ->
      composeTestRule.onNodeWithTag("chat_bg_theme_${bg.name}").performScrollTo().assertIsDisplayed()
    }

    composeTestRule.onNodeWithTag("chat_bg_theme_TOPOGRAPHIC_MATTE").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(com.example.model.ChatBackgroundTheme.TOPOGRAPHIC_MATTE, selectedTheme)

    composeTestRule.onNodeWithTag("chat_bg_categories_row").performScrollTo()
    composeTestRule.onNodeWithTag("chat_bg_categories_row")
      .performScrollToNode(hasTestTag("chat_bg_category_ARCHITECTURAL_ACOUSTIC"))
    composeTestRule.onNodeWithTag("chat_bg_category_ARCHITECTURAL_ACOUSTIC").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_bg_theme_EMERALD_PULSE").performScrollTo().assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("chat_bg_theme_AURORA_WAVE").fetchSemanticsNodes().size)

    composeTestRule.onNodeWithTag("chat_bg_categories_row").performScrollTo()
    composeTestRule.onNodeWithTag("chat_bg_categories_row")
      .performScrollToNode(hasTestTag("chat_bg_category_ALL"))
    composeTestRule.onNodeWithTag("chat_bg_category_ALL").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_bg_theme_CLUB_STROBE").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(com.example.model.ChatBackgroundTheme.CLUB_STROBE, selectedTheme)

    composeTestRule.onNodeWithTag("chat_pick_wallpaper_btn").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun directChatThreadSheet_rendersPendingSendingReceiptAndGuestDraftWarning() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val peer = PublicProfile(id = "u_peer_s", userId = "u_peer_s", displayName = "Ece Yılmaz", handle = "@ece")
    val sendingMsg =
      DirectChatMessage(
        id = "msg_pending_1",
        senderId = "u_me",
        senderName = "Ben",
        text = "Bu mesaj gönderiliyor",
        createdAt = Timestamp(java.util.Date(50_000L))
      )

    val guestModeState = androidx.compose.runtime.mutableStateOf(false)
    composeTestRule.setContent {
      VizyonMusicTheme {
        if (!guestModeState.value) {
          DirectChatThreadSheet(
            peer = peer,
            currentUserId = "u_me",
            isFollowerOrFollowing = true,
            messagesState = UiState.Success(listOf(sendingMsg)),
            pendingSendingMessageIds = setOf("msg_pending_1"),
            currentTrack = null,
            candidateTracks = emptyList(),
            onDismiss = {},
            onSendMessage = { _, _ -> },
            onPlayTrack = {},
            embeddedInWindow = true
          )
        } else {
          DirectChatThreadSheet(
            peer = peer,
            currentUserId = null,
            isFollowerOrFollowing = true,
            messagesState = UiState.Success(
              listOf(
                DirectChatMessage(
                  id = "msg_draft_1",
                  senderId = "local",
                  senderName = "Ben",
                  text = "Çevrimdışı taslak",
                  createdAt = Timestamp(java.util.Date(60_000L))
                )
              )
            ),
            currentTrack = null,
            candidateTracks = emptyList(),
            onDismiss = {},
            onSendMessage = { _, _ -> },
            onPlayTrack = {},
            embeddedInWindow = true
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("msg_read_receipt_sending_msg_pending_1", useUnmergedTree = true).assertExists()

    composeTestRule.runOnUiThread { guestModeState.value = true }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_guest_warning_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("msg_read_receipt_draft_msg_draft_1", useUnmergedTree = true).assertExists()

    // Also verify VizyonChatHideHelper clock-skew tolerance and NotificationDispatchGuard dedup
    com.example.util.VizyonChatHideHelper.hideChatThread(
      context = context,
      uid = "uid_self_skew",
      peerId = "uid_peer_skew",
      hideTimeMs = 100_000L,
      lastKnownMessageTimestampMs = 80_000L
    )
    assertTrue(
      com.example.util.VizyonChatHideHelper.isChatHidden(
        context = context,
        uid = "uid_self_skew",
        peerId = "uid_peer_skew",
        lastMessageTimestampMs = 80_000L,
        lastSenderId = "uid_peer_skew"
      )
    )
    // Peer responds with timestamp behind local hideTimeMs (within skew window) but newer than baseline
    assertFalse(
      com.example.util.VizyonChatHideHelper.isChatHidden(
        context = context,
        uid = "uid_self_skew",
        peerId = "uid_peer_skew",
        lastMessageTimestampMs = 95_000L,
        lastSenderId = "uid_peer_skew"
      )
    )
    assertFalse(
      com.example.util.VizyonChatHideHelper.isMessageHidden(
        context = context,
        uid = "uid_self_skew",
        messageId = "msg_skew_new",
        peerId = "uid_peer_skew",
        messageTimestampMs = 95_000L
      )
    )

    com.example.notifications.NotificationDispatchGuard.recordContentDispatched(
      context = context,
      uidKey = "uid_self_skew",
      senderKey = "uid_peer_skew",
      typeName = NotificationType.MESSAGE.name,
      messageBody = "Selam kanka!",
      nowMs = 500_000L
    )
    assertTrue(
      com.example.notifications.NotificationDispatchGuard.wasContentRecentlyDispatched(
        context = context,
        uidKey = "uid_self_skew",
        senderKey = "uid_peer_skew",
        typeName = NotificationType.MESSAGE.name,
        messageBody = "Selam kanka!",
        nowMs = 510_000L
      )
    )
  }

  @Test
  fun directChatThreadSheet_showsInChatErrorBannerAndFailedRetryWithoutFakeSentReceipt() {
    val peer = PublicProfile(id = "u_peer_err", userId = "u_peer_err", displayName = "Kerem Ak", handle = "@kerem")
    val failedMsg =
      DirectChatMessage(
        id = "msg_failed_1",
        senderId = "u_me",
        senderName = "Ben",
        text = "Akşam gönderilemeyen mesaj",
        createdAt = Timestamp(java.util.Date(70_000L))
      )
    val pendingMsg =
      DirectChatMessage(
        id = "msg_pending_2",
        senderId = "u_me",
        senderName = "Ben",
        text = "Sunucuya yazılan mesaj",
        createdAt = Timestamp(java.util.Date(75_000L))
      )

    var bannerDismissCount = 0
    val retriedMessageIds = mutableListOf<String>()
    val bannerState = androidx.compose.runtime.mutableStateOf<String?>("Sunucu yoğunluğu nedeniyle mesaj gönderilemedi.")

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "u_me",
          isFollowerOrFollowing = true,
          messagesState = UiState.Success(listOf(failedMsg, pendingMsg)),
          pendingSendingMessageIds = setOf("msg_pending_2"),
          failedMessageErrors = mapOf("msg_failed_1" to "Kota dolu"),
          chatErrorBanner = bannerState.value,
          onRetryFailedMessage = { id -> retriedMessageIds.add(id) },
          onDismissChatErrorBanner = {
            bannerDismissCount++
            bannerState.value = null
          },
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          embeddedInWindow = true
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("chat_error_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("msg_read_receipt_failed_msg_failed_1", useUnmergedTree = true).assertExists()
    assertEquals(0, composeTestRule.onAllNodesWithTag("msg_read_receipt_sent_msg_failed_1", useUnmergedTree = true).fetchSemanticsNodes().size)

    composeTestRule.onNodeWithTag("msg_read_receipt_sending_msg_pending_2", useUnmergedTree = true).assertExists()
    assertEquals(0, composeTestRule.onAllNodesWithTag("msg_read_receipt_sent_msg_pending_2", useUnmergedTree = true).fetchSemanticsNodes().size)

    composeTestRule
      .onNodeWithTag("retry_failed_msg_msg_failed_1", useUnmergedTree = true)
      .assertHeightIsAtLeast(48.dp)
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf("msg_failed_1"), retriedMessageIds)

    composeTestRule
      .onNodeWithTag("dismiss_chat_error_banner_btn")
      .assertHeightIsAtLeast(48.dp)
      .performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, bannerDismissCount)
    assertEquals(0, composeTestRule.onAllNodesWithTag("chat_error_banner").fetchSemanticsNodes().size)
  }

  @Test
  fun notificationDispatchGuard_isTokenAlreadySyncedSkipsRepeatAndInvalidatesOnChange() {
    val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    val uid = "uid_token_dedup_test"
    com.example.notifications.NotificationDispatchGuard.clearForUser(context, uid)

    assertFalse(com.example.notifications.NotificationDispatchGuard.isTokenAlreadySynced(context, uid, "tok_abc", true))

    com.example.notifications.NotificationDispatchGuard.markTokenSyncedForUser(context, uid, "tok_abc", true)
    assertTrue(com.example.notifications.NotificationDispatchGuard.isTokenAlreadySynced(context, uid, "tok_abc", true))
    assertFalse(com.example.notifications.NotificationDispatchGuard.isTokenAlreadySynced(context, uid, "tok_xyz", true))
    assertFalse(com.example.notifications.NotificationDispatchGuard.isTokenAlreadySynced(context, uid, "tok_abc", false))

    com.example.notifications.NotificationDispatchGuard.markTokenSyncedForUser(context, uid, "", false)
    assertTrue(com.example.notifications.NotificationDispatchGuard.isTokenAlreadySynced(context, uid, "", false))
    assertFalse(com.example.notifications.NotificationDispatchGuard.isTokenAlreadySynced(context, uid, "tok_abc", true))
  }
}
