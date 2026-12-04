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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.notifications.NotificationDispatchGuard
import com.example.security.PasscodeSecurityHelper
import com.example.ui.components.DirectChatThreadSheet
import com.example.ui.components.DirectChatsListSection
import com.example.ui.components.NotificationInboxSheet
import com.example.ui.components.RequestsModalSheet
import com.example.ui.screens.OnboardingScreen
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
}
