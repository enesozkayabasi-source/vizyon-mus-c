package com.example

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.model.ActivityActionType
import com.example.model.ActivityFeedItem
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.FollowConnection
import com.example.model.FollowRequest
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.notifications.NotificationDispatchGuard
import com.example.security.PasscodeSecurityHelper
import com.example.ui.components.DirectChatThreadSheet
import com.example.ui.components.DirectChatsListSection
import com.example.ui.components.FollowConnectionsModalSheet
import com.example.ui.components.ListenerProfileSheet
import com.example.ui.components.NotificationInboxSheet
import com.example.ui.components.RequestsModalSheet
import com.example.model.CornerDensity
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.OnboardingStep2IdentityAndAvatar
import com.example.ui.screens.SocialFeedScreen
import com.example.ui.theme.VizyonMusicTheme
import com.example.util.VizyonChatHideHelper
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class InstantSocialAndBootstrapTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `NotificationDispatchGuard in-memory cache tracks seen blocked and user clearing consistently`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val uid = "user_cache_test"
    NotificationDispatchGuard.clearForUser(context, uid)

    NotificationDispatchGuard.setBlockedUserIds(context, uid, setOf("bad_user_1"))
    assertTrue(NotificationDispatchGuard.isSenderBlocked(context, uid, "bad_user_1"))
    assertFalse(NotificationDispatchGuard.isSenderBlocked(context, uid, "good_user_2"))

    val unseenFirst = NotificationDispatchGuard.filterAndMarkUnseen(context, uid, listOf("n1", "n2"))
    assertEquals(listOf("n1", "n2"), unseenFirst)

    val unseenSecond = NotificationDispatchGuard.filterAndMarkUnseen(context, uid, listOf("n1", "n2", "n3"))
    assertEquals(listOf("n3"), unseenSecond)
    assertTrue(NotificationDispatchGuard.isBaselineInitialized(context, uid))

    NotificationDispatchGuard.clearForUser(context, uid)
    assertFalse(NotificationDispatchGuard.isSenderBlocked(context, uid, "bad_user_1"))
    assertFalse(NotificationDispatchGuard.isBaselineInitialized(context, uid))
  }

  @Test
  fun `VizyonChatHideHelper caches hidden threads and unhides when peer sends newer message`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val uid = "uid_hide_test"
    val peer = "peer_hide_test"

    VizyonChatHideHelper.hideChatThread(
      context = context,
      uid = uid,
      peerId = peer,
      hideTimeMs = 1_000_000L,
      lastKnownMessageTimestampMs = 990_000L
    )

    assertTrue(
      VizyonChatHideHelper.isChatHidden(
        context = context,
        uid = uid,
        peerId = peer,
        lastMessageTimestampMs = 990_000L,
        lastSenderId = uid
      )
    )
    assertTrue(
      VizyonChatHideHelper.isMessageHidden(
        context = context,
        uid = uid,
        messageId = "old_msg",
        peerId = peer,
        messageTimestampMs = 980_000L
      )
    )

    // Peer sends a newer message even slightly behind local clock skew tolerance -> auto unhides
    assertFalse(
      VizyonChatHideHelper.isChatHidden(
        context = context,
        uid = uid,
        peerId = peer,
        lastMessageTimestampMs = 995_000L,
        lastSenderId = peer
      )
    )
    assertFalse(
      VizyonChatHideHelper.isChatHidden(
        context = context,
        uid = uid,
        peerId = peer
      )
    )
  }

  @Test
  fun `PasscodeSecurityHelper decodes data URL bitmap asynchronously and populates LruCache`() = runBlocking {
    PasscodeSecurityHelper.clearBitmapCache()
    val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    bmp.recycle()
    val dataUrl = "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)

    val decoded = PasscodeSecurityHelper.decodeDataUrlBitmapAsync(dataUrl)
    assertNotNull(decoded)
    assertNotNull(PasscodeSecurityHelper.getCachedDataUrlBitmap(dataUrl))
  }

  @Test
  fun `SocialFeedScreen shows listeners retry button on timeout error and triggers callback`() {
    var retryCalls = 0
    composeTestRule.setContent {
      VizyonMusicTheme {
        SocialFeedScreen(
          currentUserId = "uid_1",
          userName = "Yeni Kullanıcı",
          userHandle = "@yeni",
          userBio = "",
          userPhotoUrl = "",
          currentTrack = null,
          candidateTracks = emptyList(),
          activityFeedState = UiState.Success(emptyList()),
          activityCommentsState = UiState.Success(emptyList()),
          publicListenersState = UiState.Error("Sunucu yanıtı gecikti. Lütfen tekrar dene."),
          followingState = UiState.Success(emptyList()),
          likedActivityIds = emptySet(),
          unreadNotificationCount = 0,
          onOpenNotifications = {},
          onPublishQuickPost = { _, _ -> },
          onPlayActivityTrack = {},
          onLikeActivity = {},
          onOpenComments = {},
          onCloseComments = {},
          onSubmitComment = { _, _ -> },
          onRepostActivity = { _, _ -> },
          onToggleFollowListener = {},
          onArtistClick = {},
          onOpenStudioForCloudSync = {},
          onRetrySocialSync = { retryCalls++ }
        )
      }
    }

    composeTestRule.onNodeWithTag("feed_tab_LISTENERS").performClick()
    composeTestRule.onNodeWithTag("listeners_retry_btn").performScrollTo().assertIsDisplayed().performClick()
    assertEquals(1, retryCalls)
  }

  @Test
  fun `DirectChatsListSection renders retry control on error and invokes callback`() {
    var listRetryCalls = 0

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatsListSection(
          chatsState = UiState.Error("Sohbet kutusu zaman aşımı"),
          currentUserId = "u1",
          publicListeners = emptyList(),
          onOpenChatThread = {},
          onOpenListenersTab = {},
          onRetry = { listRetryCalls++ }
        )
      }
    }
    composeTestRule.onNodeWithTag("chats_retry_btn").assertIsDisplayed().performClick()
    assertEquals(1, listRetryCalls)
  }

  @Test
  fun `DirectChatThreadSheet renders retry control on error and invokes callback`() {
    var threadRetryCalls = 0
    val peer = PublicProfile(id = "p1", userId = "p1", displayName = "Ece", handle = "@ece")

    composeTestRule.setContent {
      VizyonMusicTheme {
        DirectChatThreadSheet(
          peer = peer,
          currentUserId = "u1",
          isFollowerOrFollowing = true,
          messagesState = UiState.Error("Mesajlar yüklenemedi"),
          currentTrack = null,
          candidateTracks = emptyList(),
          onDismiss = {},
          onSendMessage = { _, _ -> },
          onPlayTrack = {},
          embeddedInWindow = true,
          onRetry = { threadRetryCalls++ }
        )
      }
    }
    composeTestRule.onNodeWithTag("chat_messages_retry_btn").assertIsDisplayed().performClick()
    assertEquals(1, threadRetryCalls)
  }

  @Test
  fun `RequestsModalSheet renders retry buttons on follow and message errors`() {
    var reqRetryCalls = 0

    composeTestRule.setContent {
      VizyonMusicTheme {
        RequestsModalSheet(
          followRequestsState = UiState.Error("İstekler alınamadı"),
          messageRequestsState = UiState.Error("Mesaj istekleri alınamadı"),
          initialTab = 0,
          onDismiss = {},
          onRespondFollowRequest = { _, _ -> },
          onRespondMessageRequest = { _, _ -> },
          onRetry = { reqRetryCalls++ }
        )
      }
    }
    composeTestRule.onNodeWithTag("follow_requests_retry_btn").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("requests_tab_message").performClick()
    composeTestRule.onNodeWithTag("message_requests_retry_btn").assertIsDisplayed().performClick()
    assertEquals(2, reqRetryCalls)
  }

  @Test
  fun `NotificationInboxSheet renders retry button on error and invokes callback`() {
    var notifRetryCalls = 0

    composeTestRule.setContent {
      VizyonMusicTheme {
        NotificationInboxSheet(
          notificationsState = UiState.Error("Bildirim akışı gecikti"),
          onDismiss = {},
          onNotificationClick = {},
          onMarkAllRead = {},
          onPermissionResultMessage = {},
          onRetry = { notifRetryCalls++ }
        )
      }
    }
    composeTestRule.onNodeWithTag("notifications_retry_btn").assertIsDisplayed().performClick()
    assertEquals(1, notifRetryCalls)
  }

  @Test
  fun `OnboardingScreen auto-skip dispatches at most once across recompositions`() {
    var skipCount = 0
    var signedIn by mutableIntStateOf(0)

    composeTestRule.setContent {
      VizyonMusicTheme {
        OnboardingScreen(
          initialDisplayName = "Yeni Kullanıcı $signedIn",
          isSignedInWithGoogle = true,
          initialThemeMode = AppThemeMode.NIGHT_AMOLED,
          initialLanguage = AppLanguage.TURKISH,
          onSkipOnboarding = { skipCount++ },
          onThemePreviewChange = {},
          onCompleteOnboarding = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
        )
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 3000L) { skipCount >= 1 }
    signedIn++
    composeTestRule.waitForIdle()
    composeTestRule.mainClock.advanceTimeBy(1000L)
    composeTestRule.waitForIdle()
    assertEquals(1, skipCount)
  }

  @Test
  fun `OnboardingStep2IdentityAndAvatar renders Google connect button and triggers click`() {
    var googleAuthClicked = false
    var isConnected by androidx.compose.runtime.mutableStateOf(false)

    composeTestRule.setContent {
      VizyonMusicTheme {
        OnboardingStep2IdentityAndAvatar(
          displayName = "Barış",
          handle = "baris_rock",
          bio = "Rock dinleyicisi",
          avatarPath = "",
          selectedCorner = CornerDensity.BALANCED,
          isSignedInWithGoogle = isConnected,
          googleConnecting = false,
          googleAuthError = null,
          onPickPhotoClick = {},
          onDisplayNameChange = {},
          onHandleChange = {},
          onBioChange = {},
          onGoogleAuthClick = { googleAuthClicked = true }
        )
      }
    }

    composeTestRule.onNodeWithTag("onboarding_step2_google_connect_btn").assertIsDisplayed()
    composeTestRule.onNodeWithText("Google Hesabı Bağla").assertIsDisplayed()
    composeTestRule.onNodeWithTag("onboarding_step2_google_connect_btn").performClick()
    assertTrue(googleAuthClicked)

    isConnected = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Google Hesabı Bağlandı").assertIsDisplayed()
  }

  @Test
  fun `SocialFeedScreen shows visible delete and menu controls only for own posts and deletes via confirmation or sheet`() {
    val deletedIds = mutableListOf<String>()
    val ownPost =
      ActivityFeedItem(
        id = "act_own_1",
        userId = "uid_me",
        userName = "Ben",
        userHandle = "@ben",
        actionType = ActivityActionType.SHARED_TRACK.name,
        trackId = "tr_1",
        trackTitle = "Kış Güneşi",
        artistId = "art_1",
        artistName = "Tarkan",
        note = "Kendi paylaşımım"
      )
    val otherPost =
      ActivityFeedItem(
        id = "act_other_1",
        userId = "uid_other",
        userName = "Merve",
        userHandle = "@merve",
        actionType = ActivityActionType.SHARED_TRACK.name,
        trackId = "tr_2",
        trackTitle = "Yalnızlık Senfonisi",
        artistId = "art_2",
        artistName = "Sertab Erener",
        note = "Diğer kullanıcının paylaşımı"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        SocialFeedScreen(
          currentUserId = "uid_me",
          userName = "Ben",
          userHandle = "@ben",
          userBio = "",
          userPhotoUrl = "",
          currentTrack = null,
          candidateTracks = emptyList(),
          activityFeedState = UiState.Success(listOf(ownPost, otherPost)),
          activityCommentsState = UiState.Success(emptyList()),
          publicListenersState = UiState.Success(emptyList()),
          followingState = UiState.Success(emptyList()),
          likedActivityIds = emptySet(),
          unreadNotificationCount = 0,
          onOpenNotifications = {},
          onPublishQuickPost = { _, _ -> },
          onPlayActivityTrack = {},
          onLikeActivity = {},
          onOpenComments = {},
          onCloseComments = {},
          onSubmitComment = { _, _ -> },
          onRepostActivity = { _, _ -> },
          onDeleteActivityPost = { deletedIds.add(it.id) },
          onToggleFollowListener = {},
          onArtistClick = {},
          onOpenStudioForCloudSync = {}
        )
      }
    }

    composeTestRule.waitForIdle()

    // Author post shows BOTH visible quick-delete button and 3-dot more menu
    composeTestRule.onNodeWithTag("post_quick_delete_btn_act_own_1").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("post_more_btn_act_own_1").performScrollTo().assertIsDisplayed()

    // Other user's post shows 3-dot menu, but MUST NOT show quick-delete button
    composeTestRule.onNodeWithTag("post_more_btn_act_other_1").performScrollTo().assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("post_quick_delete_btn_act_other_1").fetchSemanticsNodes().size)

    // 1. Delete via visible quick-delete button + confirmation dialog
    composeTestRule.onNodeWithTag("post_quick_delete_btn_act_own_1").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("confirm_delete_post_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithTag("confirm_delete_post_btn").performClick()
    assertEquals(listOf("act_own_1"), deletedIds)

    // 2. Delete via 3-dot More menu -> post_actions_bottom_sheet -> post_action_delete_btn
    composeTestRule.onNodeWithTag("post_more_btn_act_own_1").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 3000L) {
      composeTestRule.onAllNodesWithTag("post_actions_bottom_sheet").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("post_action_delete_btn").assertIsDisplayed().performClick()
    assertEquals(listOf("act_own_1", "act_own_1"), deletedIds)
  }

  @Test
  fun `SocialFeedScreen FOLLOWING tab shows own and followed posts while hiding unfollowed posts`() {
    val ownPost =
      ActivityFeedItem(
        id = "act_f_own",
        userId = "uid_me",
        userName = "Ben",
        userHandle = "@ben",
        actionType = ActivityActionType.SHARED_TRACK.name,
        trackId = "tr_1",
        trackTitle = "Kendi Şarkım",
        artistId = "art_1",
        artistName = "Sanatçı A",
        note = "Takip sekmesinde görünmeli"
      )
    val followedPost =
      ActivityFeedItem(
        id = "act_f_friend",
        userId = "uid_friend",
        userName = "Arda",
        userHandle = "@arda",
        actionType = ActivityActionType.SHARED_TRACK.name,
        trackId = "tr_2",
        trackTitle = "Arkadaş Şarkısı",
        artistId = "art_2",
        artistName = "Sanatçı B",
        note = "Arkadaş gönderisi görünmeli"
      )
    val strangerPost =
      ActivityFeedItem(
        id = "act_f_stranger",
        userId = "uid_stranger",
        userName = "Yabancı",
        userHandle = "@yabanci",
        actionType = ActivityActionType.SHARED_TRACK.name,
        trackId = "tr_3",
        trackTitle = "Yabancı Şarkı",
        artistId = "art_3",
        artistName = "Sanatçı C",
        note = "Takip edilmeyen gizlenmeli"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        SocialFeedScreen(
          currentUserId = "uid_me",
          userName = "Ben",
          userHandle = "@ben",
          userBio = "",
          userPhotoUrl = "",
          currentTrack = null,
          candidateTracks = emptyList(),
          activityFeedState = UiState.Success(listOf(ownPost, followedPost, strangerPost)),
          activityCommentsState = UiState.Success(emptyList()),
          publicListenersState = UiState.Success(emptyList()),
          followingState = UiState.Success(listOf(FollowConnection(id = "uid_friend", targetUserId = "uid_friend"))),
          likedActivityIds = emptySet(),
          unreadNotificationCount = 0,
          onOpenNotifications = {},
          onPublishQuickPost = { _, _ -> },
          onPlayActivityTrack = {},
          onLikeActivity = {},
          onOpenComments = {},
          onCloseComments = {},
          onSubmitComment = { _, _ -> },
          onRepostActivity = { _, _ -> },
          onToggleFollowListener = {},
          onArtistClick = {},
          onOpenStudioForCloudSync = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("feed_tab_FOLLOWING").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("activity_post_card_act_f_own").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("activity_post_card_act_f_friend").performScrollTo().assertIsDisplayed()
    assertEquals(0, composeTestRule.onAllNodesWithTag("activity_post_card_act_f_stranger").fetchSemanticsNodes().size)
  }

  @Test
  fun `FollowConnectionsModalSheet shows remove follower and unfollow buttons in own community and triggers callbacks`() {
    val removedFollowers = mutableListOf<Pair<String, String>>()
    val unfollowedUsers = mutableListOf<Pair<String, String>>()
    val followers = listOf(FollowConnection(id = "f1", targetUserId = "f1", displayName = "Deniz", handle = "@deniz"))
    val following = listOf(FollowConnection(id = "u2", targetUserId = "u2", displayName = "Cem", handle = "@cem"))

    composeTestRule.setContent {
      VizyonMusicTheme {
        FollowConnectionsModalSheet(
          title = "Ben • Topluluğum",
          followersState = UiState.Success(followers),
          followingState = UiState.Success(following),
          currentUserId = "uid_me",
          myFollowingIds = setOf("u2"),
          isOwnCommunity = true,
          initialTab = 0,
          onDismiss = {},
          onOpenProfileById = {},
          onOpenChatById = {},
          onRemoveFollower = { uid, name -> removedFollowers.add(uid to name) },
          onUnfollowUser = { uid, name -> unfollowedUsers.add(uid to name) }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("remove_follower_btn_f1").assertIsDisplayed().performClick()
    assertEquals(listOf("f1" to "Deniz"), removedFollowers)

    composeTestRule.onNodeWithTag("follow_modal_tab_1").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("unfollow_connection_btn_u2").assertIsDisplayed().performClick()
    assertEquals(listOf("u2" to "Cem"), unfollowedUsers)
  }

  @Test
  fun `ListenerProfileSheet shows Takibi Birak, Istek Gonderildi withdraw, and conditional Takipten Cikart`() {
    var toggleCalls = 0
    var removeFollowerCalls = 0
    val person = PublicProfile(id = "p_other", userId = "p_other", displayName = "Bora", handle = "@bora")

    composeTestRule.setContent {
      VizyonMusicTheme {
        ListenerProfileSheet(
          person = person,
          isSelf = false,
          isFollowing = true,
          isFollowRequestPending = false,
          isFollowerOfMe = true,
          recentPosts = emptyList(),
          onDismiss = {},
          onToggleFollow = { toggleCalls++ },
          onRemoveFollower = { removeFollowerCalls++ },
          onPlayActivityTrack = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("Takibi Bırak").assertIsDisplayed().performClick()
    assertEquals(1, toggleCalls)
    composeTestRule.onNodeWithTag("profile_sheet_remove_follower_btn").performScrollTo().assertIsDisplayed().performClick()
    assertEquals(1, removeFollowerCalls)
  }

  @Test
  fun `ListenerProfileSheet renders Istek Gonderildi when pending and invokes toggle to withdraw`() {
    var toggleCalls = 0
    val person = PublicProfile(id = "p_req", userId = "p_req", displayName = "Eylül", handle = "@eylul", requireFollowApproval = true)

    composeTestRule.setContent {
      VizyonMusicTheme {
        ListenerProfileSheet(
          person = person,
          isSelf = false,
          isFollowing = false,
          isFollowRequestPending = true,
          isFollowerOfMe = false,
          recentPosts = emptyList(),
          onDismiss = {},
          onToggleFollow = { toggleCalls++ },
          onPlayActivityTrack = {}
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("İstek Gönderildi").assertIsDisplayed().performClick()
    assertEquals(1, toggleCalls)
    assertEquals(0, composeTestRule.onAllNodesWithTag("profile_sheet_remove_follower_btn").fetchSemanticsNodes().size)
  }

  @Test
  fun `SocialFeedScreen people directory supports pending request withdraw and ListenerProfileSheet follower removal`() {
    val toggledProfiles = mutableListOf<String>()
    val removedFollowerProfiles = mutableListOf<String>()
    val pendingListener =
      PublicProfile(
        id = "p_pending",
        userId = "p_pending",
        displayName = "Selin",
        handle = "@selin",
        requireFollowApproval = true
      )
    val followerListener =
      PublicProfile(
        id = "p_follower",
        userId = "p_follower",
        displayName = "Kaan",
        handle = "@kaan"
      )

    composeTestRule.setContent {
      VizyonMusicTheme {
        SocialFeedScreen(
          currentUserId = "uid_me",
          userName = "Ben",
          userHandle = "@ben",
          userBio = "",
          userPhotoUrl = "",
          currentTrack = null,
          candidateTracks = emptyList(),
          activityFeedState = UiState.Success(emptyList()),
          activityCommentsState = UiState.Success(emptyList()),
          publicListenersState = UiState.Success(listOf(pendingListener, followerListener)),
          followingState = UiState.Success(emptyList()),
          followerIds = setOf("p_follower"),
          outgoingRequestKeys = setOf("follow_p_pending::PENDING"),
          likedActivityIds = emptySet(),
          unreadNotificationCount = 0,
          onOpenNotifications = {},
          onPublishQuickPost = { _, _ -> },
          onPlayActivityTrack = {},
          onLikeActivity = {},
          onOpenComments = {},
          onCloseComments = {},
          onSubmitComment = { _, _ -> },
          onRepostActivity = { _, _ -> },
          onToggleFollowListener = { toggledProfiles.add(it.userId) },
          onRemoveFollower = { removedFollowerProfiles.add(it.userId) },
          onArtistClick = {},
          onOpenStudioForCloudSync = {}
        )
      }
    }

    composeTestRule.onNodeWithTag("feed_tab_LISTENERS").performClick()
    composeTestRule.waitForIdle()

    // Tap "İstek Gönderildi" on pending listener card -> triggers toggle callback to withdraw
    composeTestRule.onNodeWithText("İstek Gönderildi").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("follow_user_btn_p_pending").performScrollTo().performClick()
    assertEquals(listOf("p_pending"), toggledProfiles)

    // Open follower's ListenerProfileSheet -> tap "Takipten Çıkart"
    composeTestRule.onNodeWithTag("listener_card_p_follower").performScrollTo().performClick()
    composeTestRule.waitUntil(timeoutMillis = 3000L) {
      composeTestRule.onAllNodesWithTag("profile_sheet_remove_follower_btn").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("profile_sheet_remove_follower_btn").performScrollTo().performClick()
    assertEquals(listOf("p_follower"), removedFollowerProfiles)
  }

  @Test
  fun `RequestsModalSheet retains accepted request when not following and displays Sen de Takip Et button`() {
    val req = FollowRequest(id = "req_1", requesterId = "u_fan_1", requesterName = "Can", requesterHandle = "@can")
    var respondedAccept = false
    var followBackTargetId = ""

    composeTestRule.setContent {
      VizyonMusicTheme {
        RequestsModalSheet(
          followRequestsState = UiState.Success(listOf(req)),
          messageRequestsState = UiState.Success(emptyList()),
          initialTab = 0,
          onDismiss = {},
          onRespondFollowRequest = { _, accept -> respondedAccept = accept },
          onRespondMessageRequest = { _, _ -> },
          myFollowingIds = emptySet(),
          outgoingRequestKeys = emptySet(),
          onToggleFollowRequester = { followBackTargetId = it.requesterId }
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("accept_follow_req_req_1").assertIsDisplayed().performClick()
    assertTrue(respondedAccept)

    // Card stays in sheet and shows "Onaylandı" badge + "Sen de Takip Et" button
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("follow_request_accepted_card_req_1").assertIsDisplayed()
    composeTestRule.onNodeWithText("Onaylandı").assertIsDisplayed()
    composeTestRule.onNodeWithTag("follow_back_req_btn_req_1").assertIsDisplayed().performClick()
    assertEquals("u_fan_1", followBackTargetId)
  }
}
