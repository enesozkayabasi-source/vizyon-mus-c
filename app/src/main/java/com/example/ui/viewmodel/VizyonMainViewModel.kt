package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ads.VizyonAdMobManager
import com.example.audio.StudioSoundEngine
import com.example.data.firebase.VizyonFirestoreRepository
import com.example.data.firebase.friendlyFirestoreErrorMessage
import com.example.data.firebase.isFirestoreQuotaExceeded
import com.example.data.firebase.isFirestoreTerminalError
import com.example.data.local.AppearancePreferences
import com.example.data.local.LocalActivityCommentEntity
import com.example.data.local.LocalActivityEntity
import com.example.data.local.LocalBlockedUserEntity
import com.example.data.local.LocalDirectMessageEntity
import com.example.data.local.LocalFanPostEntity
import com.example.data.local.LocalFavoriteEntity
import com.example.data.local.LocalFollowedArtistEntity
import com.example.data.local.LocalFollowingEntity
import com.example.data.local.LocalLibraryDao
import com.example.data.local.LocalNotificationEntity
import com.example.data.local.LocalPlaybackHistoryEntity
import com.example.data.local.LocalPlaylistEntity
import com.example.data.local.LocalPlaylistTrackEntity
import com.example.data.local.LocalStoryEntity
import com.example.data.remote.HybridMusicRepository
import com.example.data.remote.VideoResolutionResult
import com.example.ui.components.StickerCatalog
import com.example.model.AccentPalette
import com.example.model.ActivityActionType
import com.example.model.ActivityComment
import com.example.model.ActivityFeedItem
import com.example.model.ActivityLikeUser
import com.example.model.ApiBridgeStatus
import com.example.model.AppAppearanceConfig
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.ArtistFanPost
import com.example.model.ArtistSummary
import com.example.model.BlockedUser
import com.example.model.ChatBackgroundTheme
import com.example.model.ChatBubbleStyle
import com.example.model.ChatPrivacy
import com.example.model.CornerDensity
import com.example.model.DISCOVER_AUTO_REFRESH_INTERVAL_MS
import com.example.model.DirectChatMessage
import com.example.model.DirectChatThread
import com.example.model.DirectMessageType
import com.example.model.FanPostTag
import com.example.model.FollowConnection
import com.example.model.FollowRequest
import com.example.model.FollowedArtist
import com.example.model.MessageRequest
import com.example.model.MusicCategory
import com.example.model.MusicCategoryGroup
import com.example.model.MusicStoryItem
import com.example.model.MusicTrack
import com.example.model.NotificationType
import com.example.model.PlaybackHistoryRecord
import com.example.model.Playlist
import com.example.model.PlaylistCoverStyle
import com.example.model.PublicProfile
import com.example.model.RecentTrackSummary
import com.example.model.ReportReason
import com.example.model.SavedTrack
import com.example.model.SearchAutocompleteSuggestion
import com.example.model.StoryCardTheme
import com.example.model.TrackLyrics
import com.example.model.TrackSource
import com.example.model.UiState
import com.example.model.UserNotification
import com.example.model.UserProfile
import com.example.model.buildDirectChatId
import com.example.model.sanitizeFirestoreId
import com.example.util.VizyonChatHideHelper
import com.example.notifications.FcmWorkerWakeHelper
import com.example.notifications.NotificationDispatchGuard
import com.example.notifications.VizyonFcmTokenSync
import com.example.notifications.VizyonNotificationHelper
import com.example.notifications.WakeProbeResult
import com.example.player.PlaybackUiState
import com.example.player.YouTubeForegroundPlayerManager
import com.example.ui.auth.isRecentLoginFresh
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface NotificationDeepLinkTarget {
  data object OpenFeed : NotificationDeepLinkTarget
  data object OpenRequests : NotificationDeepLinkTarget
  data class OpenPostComments(val activityId: String) : NotificationDeepLinkTarget
  data class OpenListenerProfile(val userId: String) : NotificationDeepLinkTarget
  data class OpenStory(val storyId: String, val trackId: String = "") : NotificationDeepLinkTarget
  data class OpenChat(val userId: String) : NotificationDeepLinkTarget
}

data class HomeCatalogData(
  val tracks: List<MusicTrack> = emptyList(),
  val artists: List<ArtistSummary> = emptyList(),
  val bridgeStatus: ApiBridgeStatus? = null
)

data class SearchResultData(
  val query: String = "",
  val tracks: List<MusicTrack> = emptyList(),
  val artists: List<ArtistSummary> = emptyList()
)

data class ArtistDetailData(
  val artist: ArtistSummary,
  val topTracks: List<MusicTrack>
)

@OptIn(ExperimentalCoroutinesApi::class)
class VizyonMainViewModel(
  currentUserId: String?,
  private val firestoreRepo: VizyonFirestoreRepository,
  private val localLibraryDao: LocalLibraryDao,
  private val hybridMusicRepo: HybridMusicRepository,
  private val playerManager: YouTubeForegroundPlayerManager,
  private val appearancePrefs: AppearancePreferences,
  private val appContext: Context? = null
) : ViewModel() {

  private val _currentUserIdFlow = MutableStateFlow(currentUserId?.takeIf { it.isNotBlank() })
  private val currentUserId: String?
    get() = _currentUserIdFlow.value

  private val vmExceptionHandler = CoroutineExceptionHandler { _, throwable ->
    if (throwable is CancellationException) return@CoroutineExceptionHandler
    Log.e(TAG, "Uncaught ViewModel coroutine error", throwable)
  }

  private fun launchSafe(block: suspend CoroutineScope.() -> Unit): Job =
    viewModelScope.launch(vmExceptionHandler, block = block)

  fun updateAuthenticatedUser(uid: String?) {
    val cleanUid = uid?.takeIf { it.isNotBlank() }
    if (_currentUserIdFlow.value == cleanUid) return
    _currentUserIdFlow.value = cleanUid
    bootstrappedUid = null
    if (cleanUid == null) {
      trackChangesSinceLastAd = 0
      _pendingInterstitialRequest.value = null
    }
    inMemoryBaselineReady = false
    inMemorySeenNotificationIds.clear()
    dualChannelChatBaselineReady = false
    seenDualChannelChatTimestamps.clear()
    hydratedLikeCheckIds.clear()
    hydratedStoryLikeCheckIds.clear()
    openChatBaselinePeerId = null
    seenOpenChatMessageIds.clear()
    _likedActivityIdsInSession.value = emptySet()
    _likedStoryIdsInSession.value = emptySet()
    _optimisticChatMessages.value = emptyList()
    _pendingSendingMessageIds.value = emptySet()
    _pendingServerWriteIds.value = emptySet()
    _failedMessageErrors.value = emptyMap()
    _chatErrorBanner.value = null
    retryablePayloads.clear()
    _optimisticMessageReactions.value = emptyMap()
    _optimisticActivityPosts.value = emptyList()
    _deletedActivityIds.value = emptySet()
    _optimisticStories.value = emptyList()
    _deletedStoryIds.value = emptySet()
    _activeInAppBubble.value = null
    _activeChatPeer.value = null
    _selectedPlaylistId.value = null
    _inspectedFollowUserId.value = null
    _inspectedFollowInitialTab.value = 0
    _optimisticSentFollowKeys.value = emptySet()
    _optimisticWithdrawnFollowKeys.value = emptySet()
    _optimisticRemovedFollowerIds.value = emptySet()
    _optimisticUnfollowedIds.value = emptySet()
    inFlightFollowActionIds.clear()
    lastAutoTokenHealAtMs = 0L
    lastResumeNotifFetchAtMs = 0L
    lastQuotaExhaustedAtMs = 0L
    lastLiveListeningWriteAtMs = 0L
    lastLiveListeningTrackId = null
    if (!cleanUid.isNullOrBlank()) {
      appContext?.let { ctx ->
        NotificationDispatchGuard.setLastActiveUserId(ctx, cleanUid)
      }
      bootstrapCloudProfile(cleanUid)
      flushPendingNotificationReplies(cleanUid)
    }
    syncPushNotificationRegistration()
  }

  private val profileBootstrapMutex = Mutex()
  private val _socialRefreshTrigger = MutableStateFlow(0L)

  fun retrySocialSync() {
    _socialRefreshTrigger.value = _socialRefreshTrigger.value + 1L
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      bootstrapCloudProfile(uid, force = true)
    }
  }

  private fun <T> Flow<T>.asSafeUiState(
    label: String,
    initialTimeoutMs: Long = 5500L,
    keepSubscribedMs: Long = 60_000L,
    preserveSuccessOnLateError: Boolean = false,
    onLateError: ((String) -> Unit)? = null
  ): StateFlow<UiState<T>> =
    _socialRefreshTrigger
      .flatMapLatest {
        channelFlow<UiState<T>> {
          send(UiState.Loading)
          var hasEmittedSuccess = false
          val timeoutJob =
            if (initialTimeoutMs > 0L) {
              launch {
                delay(initialTimeoutMs)
                if (!hasEmittedSuccess) {
                  Log.w(TAG, "$label initial load timed out after ${initialTimeoutMs}ms")
                  send(UiState.Error("Sunucu yanıtı gecikti. Lütfen tekrar dene."))
                }
              }
            } else {
              null
            }
          try {
            collect { value ->
              hasEmittedSuccess = true
              timeoutJob?.cancel()
              send(UiState.Success(value))
            }
          } catch (error: Throwable) {
            timeoutJob?.cancel()
            val firestoreError =
              generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            if (isFirestoreQuotaExceeded(rootError)) {
              lastQuotaExhaustedAtMs = System.currentTimeMillis()
            }
            Log.w(TAG, "Error observing $label", rootError)
            val friendly = friendlyFirestoreErrorMessage(rootError, "$label yüklenemedi")
            if (hasEmittedSuccess && preserveSuccessOnLateError) {
              onLateError?.invoke(friendly)
            } else {
              send(UiState.Error(friendly))
            }
          }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(keepSubscribedMs),
        initialValue = UiState.Loading
      )

  val appearanceState: StateFlow<AppAppearanceConfig> =
    appearancePrefs.configFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = AppAppearanceConfig()
    )

  val playbackState: StateFlow<PlaybackUiState> = playerManager.state

  private val _catalogState = MutableStateFlow<UiState<HomeCatalogData>>(UiState.Loading)
  val catalogState: StateFlow<UiState<HomeCatalogData>> = _catalogState.asStateFlow()

  private val _searchState = MutableStateFlow<UiState<SearchResultData>>(
    UiState.Success(SearchResultData())
  )
  val searchState: StateFlow<UiState<SearchResultData>> = _searchState.asStateFlow()

  private val _searchSuggestionsState =
    MutableStateFlow<List<SearchAutocompleteSuggestion>>(emptyList())
  val searchSuggestionsState: StateFlow<List<SearchAutocompleteSuggestion>> =
    _searchSuggestionsState.asStateFlow()

  private val _selectedArtistId = MutableStateFlow<String?>(null)
  private val _artistDetailState = MutableStateFlow<UiState<ArtistDetailData>?>(null)
  val artistDetailState: StateFlow<UiState<ArtistDetailData>?> = _artistDetailState.asStateFlow()

  private val _selectedPlaylistId = MutableStateFlow<String?>(null)
  val selectedPlaylistId: StateFlow<String?> = _selectedPlaylistId.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  private var pausedForStoryOverlay: Boolean = false

  private val _lyricsState = MutableStateFlow<UiState<TrackLyrics?>>(UiState.Success(null))
  val lyricsState: StateFlow<UiState<TrackLyrics?>> = _lyricsState.asStateFlow()

  private val _openNowPlayingNonce = MutableStateFlow(0)
  val openNowPlayingNonce: StateFlow<Int> = _openNowPlayingNonce.asStateFlow()

  data class PendingInterstitialPlayback(
    val track: MusicTrack,
    val queue: List<MusicTrack>,
    val openFullscreen: Boolean
  )

  private val _pendingInterstitialRequest = MutableStateFlow<PendingInterstitialPlayback?>(null)
  val pendingInterstitialRequest: StateFlow<PendingInterstitialPlayback?> =
    _pendingInterstitialRequest.asStateFlow()

  private var trackChangesSinceLastAd = 0
  internal var adReadyChecker: () -> Boolean = { VizyonAdMobManager.isInterstitialAvailable() }

  private val _isDeletingAccount = MutableStateFlow(false)
  val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

  private val _isAutoRefreshingCatalog = MutableStateFlow(false)
  val isAutoRefreshingCatalog: StateFlow<Boolean> = _isAutoRefreshingCatalog.asStateFlow()

  private val _pendingDeepLink = MutableStateFlow<NotificationDeepLinkTarget?>(null)
  val pendingDeepLink: StateFlow<NotificationDeepLinkTarget?> = _pendingDeepLink.asStateFlow()

  private val _selectedCommentActivityId = MutableStateFlow<String?>(null)
  private val _selectedLikesActivityId = MutableStateFlow<String?>(null)
  private val _likedActivityIdsInSession = MutableStateFlow<Set<String>>(emptySet())
  val likedActivityIdsInSession: StateFlow<Set<String>> = _likedActivityIdsInSession.asStateFlow()
  private val _likedStoryIdsInSession = MutableStateFlow<Set<String>>(emptySet())
  val likedStoryIdsInSession: StateFlow<Set<String>> = _likedStoryIdsInSession.asStateFlow()
  private val _optimisticActivityPosts = MutableStateFlow<List<ActivityFeedItem>>(emptyList())
  private val _deletedActivityIds = MutableStateFlow<Set<String>>(emptySet())
  private val _optimisticStories = MutableStateFlow<List<MusicStoryItem>>(emptyList())
  private val _deletedStoryIds = MutableStateFlow<Set<String>>(emptySet())

  private fun nextChronologicalId(prefix: String): String {
    val ts = System.currentTimeMillis().toString().padStart(14, '0')
    val suffix = UUID.randomUUID().toString().replace("-", "").take(6)
    return sanitizeFirestoreId("${prefix}_${ts}_$suffix")
  }

  private fun resolveActiveUserId(): String? =
    currentUserId?.takeIf { it.isNotBlank() } ?: firestoreRepo.currentUserIdOrNull()?.takeIf { it.isNotBlank() }

  private val _activeChatPeer = MutableStateFlow<PublicProfile?>(null)
  val activeChatPeer: StateFlow<PublicProfile?> = _activeChatPeer.asStateFlow()
  private val _optimisticChatMessages = MutableStateFlow<List<DirectChatMessage>>(emptyList())
  private val _pendingSendingMessageIds = MutableStateFlow<Set<String>>(emptySet())
  private val _pendingServerWriteIds = MutableStateFlow<Set<String>>(emptySet())
  val pendingSendingMessageIds: StateFlow<Set<String>> =
    combine(_pendingSendingMessageIds, _pendingServerWriteIds) { localPending, firestorePending ->
      localPending + firestorePending
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = emptySet()
    )
  private val _failedMessageErrors = MutableStateFlow<Map<String, String>>(emptyMap())
  val failedMessageErrors: StateFlow<Map<String, String>> = _failedMessageErrors.asStateFlow()
  private val _chatErrorBanner = MutableStateFlow<String?>(null)
  val chatErrorBanner: StateFlow<String?> = _chatErrorBanner.asStateFlow()
  private val _optimisticMessageReactions = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())

  private data class RetryableDirectMessagePayload(
    val messageId: String,
    val peer: PublicProfile,
    val text: String,
    val attachedTrack: MusicTrack? = null,
    val messageType: DirectMessageType = DirectMessageType.TEXT,
    val audioBase64: String = "",
    val audioDurationMs: Long = 0L,
    val stickerId: String = "",
    val storyId: String = "",
    val storyOwnerId: String = "",
    val storyOwnerName: String = "",
    val storyTheme: String = "",
    val storyNote: String = "",
    val notificationType: NotificationType = NotificationType.MESSAGE,
    val notificationMessage: String = text.take(120),
    val trackIdForNotif: String = attachedTrack?.trackId.orEmpty(),
    val trackTitleForNotif: String = attachedTrack?.title.orEmpty(),
    val markPeerNotificationsRead: Boolean = true
  )

  private val retryablePayloads = mutableMapOf<String, RetryableDirectMessagePayload>()

  private val _inspectedFollowUserId = MutableStateFlow<String?>(null)
  val inspectedFollowUserId: StateFlow<String?> = _inspectedFollowUserId.asStateFlow()

  private val _inspectedFollowInitialTab = MutableStateFlow(0)
  val inspectedFollowInitialTab: StateFlow<Int> = _inspectedFollowInitialTab.asStateFlow()

  private val _optimisticSentFollowKeys = MutableStateFlow<Set<String>>(emptySet())
  private val _optimisticWithdrawnFollowKeys = MutableStateFlow<Set<String>>(emptySet())
  private val _optimisticRemovedFollowerIds = MutableStateFlow<Set<String>>(emptySet())
  private val _optimisticUnfollowedIds = MutableStateFlow<Set<String>>(emptySet())
  private val inFlightFollowActionIds = mutableSetOf<String>()

  private val _isVaultLocked = MutableStateFlow(false)
  val isVaultLocked: StateFlow<Boolean> = _isVaultLocked.asStateFlow()

  private val _vaultUnlockError = MutableStateFlow<String?>(null)
  val vaultUnlockError: StateFlow<String?> = _vaultUnlockError.asStateFlow()

  private val _isAppInForeground = MutableStateFlow(true)
  val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

  private val _activeInAppBubble = MutableStateFlow<UserNotification?>(null)
  val activeInAppBubble: StateFlow<UserNotification?> = _activeInAppBubble.asStateFlow()

  private var lastLyricsTrackId: String? = null
  private var resolveVideoJob: Job? = null
  private var autocompleteJob: Job? = null
  private var searchJob: Job? = null
  private var catalogJob: Job? = null
  private var catalogSeedCounter: Long = 0L
  private var lastCatalogRequestKey: Pair<List<String>, AppLanguage>? = null
  private var bootstrappedUid: String? = null
  private var inMemoryBaselineReady: Boolean = false
  private val inMemorySeenNotificationIds = mutableSetOf<String>()
  private var dualChannelChatBaselineReady: Boolean = false
  private val seenDualChannelChatTimestamps = mutableMapOf<String, Long>()
  private var lastAutoTokenHealAtMs: Long = 0L
  private var lastResumeNotifFetchAtMs: Long = 0L
  private var lastQuotaExhaustedAtMs: Long = 0L
  private var lastLiveListeningWriteAtMs: Long = 0L
  private var lastLiveListeningTrackId: String? = null
  private var pendingReplyFlushJob: Job? = null
  private var openChatBaselinePeerId: String? = null
  private val seenOpenChatMessageIds = mutableSetOf<String>()
  private val hydratedLikeCheckIds = mutableSetOf<String>()
  private val hydratedStoryLikeCheckIds = mutableSetOf<String>()
  private val excludedVideoIdsPerTrack = mutableMapOf<String, MutableSet<String>>()
  private val autoFallbackAttemptsPerTrack = mutableMapOf<String, Int>()
  private var lastHistoryRecordedTrackId: String? = null
  private var lastHistoryRecordedAtMs: Long = 0L

  private fun isInQuotaCooldown(nowMs: Long = System.currentTimeMillis()): Boolean =
    lastQuotaExhaustedAtMs > 0L && nowMs - lastQuotaExhaustedAtMs < QUOTA_COOLDOWN_MS

  val selfRecentTracksState: StateFlow<List<RecentTrackSummary>> =
    appearancePrefs.recentTracksFlow.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = emptyList()
    )

  val playbackHistoryState: StateFlow<List<PlaybackHistoryRecord>> =
    localLibraryDao.observePlaybackHistory()
      .map { list -> list.map { it.toPlaybackHistoryRecord() } }
      .catch { emit(emptyList()) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
      )

  val userProfileState: StateFlow<UiState<UserProfile?>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) firestoreRepo.observeUserProfile(uid)
        else appearancePrefs.localProfileFlow
      }
      .asSafeUiState("userProfile")

  val favoritesState: StateFlow<UiState<List<SavedTrack>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFavorites(uid)
        } else {
          localLibraryDao.observeFavorites().map { list -> list.map { it.toSavedTrack() } }
        }
      }
      .asSafeUiState("favorites")

  val playlistsState: StateFlow<UiState<List<Playlist>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          firestoreRepo.observePlaylists(uid)
        } else {
          localLibraryDao.observePlaylists().map { list -> list.map { it.toPlaylist() } }
        }
      }
      .asSafeUiState("playlists")

  val selectedPlaylistTracksState: StateFlow<UiState<List<SavedTrack>>> =
    combine(_selectedPlaylistId, _currentUserIdFlow) { playlistId, uid ->
      playlistId to uid
    }
      .flatMapLatest { (playlistId, uid) ->
        if (playlistId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observePlaylistTracks(uid, playlistId)
        } else {
          localLibraryDao.observePlaylistTracks(playlistId).map { list -> list.map { it.toSavedTrack() } }
        }
      }
      .asSafeUiState("playlistTracks")

  val blockedUsersState: StateFlow<UiState<List<BlockedUser>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          firestoreRepo.observeBlockedUsers(uid)
        } else {
          localLibraryDao.observeBlockedUsers().map { list -> list.map { it.toBlockedUser() } }
        }
      }
      .asSafeUiState("blockedUsers")

  private val blockedIdSetFlow: Flow<Set<String>> =
    blockedUsersState.map { st ->
      (st as? UiState.Success)?.data
        ?.mapNotNull { blocked ->
          val raw = blocked.blockedUserId.ifBlank { blocked.id }
          raw.takeIf { it.isNotBlank() }?.let(::sanitizeFirestoreId)
        }
        ?.toSet()
        .orEmpty()
    }

  val publicListenersState: StateFlow<UiState<List<PublicProfile>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observePublicListeners(uid),
            blockedIdSetFlow
          ) { listeners, blockedIds ->
            listeners.filterNot { profile ->
              val raw = profile.userId.ifBlank { profile.id }
              raw.isNotBlank() && sanitizeFirestoreId(raw) in blockedIds
            }
          }
        } else {
          flowOf(emptyList())
        }
      }
      .asSafeUiState("publicListeners")

  val followingState: StateFlow<UiState<List<FollowConnection>>> =
    combine(
      _currentUserIdFlow.flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowing(uid)
        } else {
          localLibraryDao.observeFollowing().map { list -> list.map { it.toFollowConnection() } }
        }
      },
      _optimisticUnfollowedIds
    ) { list, removedIds ->
      if (removedIds.isEmpty()) list
      else {
        list.filterNot { conn ->
          val tid = sanitizeFirestoreId(conn.targetUserId.ifBlank { conn.id })
          tid.isNotBlank() && tid in removedIds
        }
      }
    }
      .asSafeUiState("following")

  val followersState: StateFlow<UiState<List<FollowConnection>>> =
    combine(
      _currentUserIdFlow.flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) firestoreRepo.observeFollowers(uid)
        else flowOf(emptyList())
      },
      _optimisticRemovedFollowerIds
    ) { list, removedIds ->
      if (removedIds.isEmpty()) list
      else {
        list.filterNot { conn ->
          val fid = sanitizeFirestoreId(conn.targetUserId.ifBlank { conn.id })
          fid.isNotBlank() && fid in removedIds
        }
      }
    }
      .asSafeUiState("followers")

  val incomingFollowRequestsState: StateFlow<UiState<List<FollowRequest>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observeIncomingFollowRequests(uid),
            blockedIdSetFlow
          ) { list, blockedIds ->
            list.filter { req ->
              val rid = req.requesterId.ifBlank { req.id }
              rid.isNotBlank() && sanitizeFirestoreId(rid) !in blockedIds
            }
          }
        } else {
          flowOf(emptyList())
        }
      }
      .asSafeUiState("incomingFollowRequests")

  val incomingMessageRequestsState: StateFlow<UiState<List<MessageRequest>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observeIncomingMessageRequests(uid),
            blockedIdSetFlow
          ) { list, blockedIds ->
            list.filter { req ->
              val rid = req.requesterId.ifBlank { req.id }
              rid.isNotBlank() && sanitizeFirestoreId(rid) !in blockedIds
            }
          }
        } else {
          flowOf(emptyList())
        }
      }
      .asSafeUiState("incomingMessageRequests")

  val outgoingRequestKeysState: StateFlow<Set<String>> =
    combine(
      _currentUserIdFlow.flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) firestoreRepo.observeOutgoingRequestKeys(uid)
        else flowOf(emptySet())
      },
      _optimisticSentFollowKeys,
      _optimisticWithdrawnFollowKeys
    ) { remoteKeys, optimisticSent, optimisticWithdrawn ->
      (remoteKeys - optimisticWithdrawn) + optimisticSent
    }
      .catch { emit(emptySet()) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptySet()
      )

  val pendingRequestsCount: StateFlow<Int> =
    combine(incomingFollowRequestsState, incomingMessageRequestsState) { followSt, msgSt ->
      val fCount = (followSt as? UiState.Success)?.data?.size ?: 0
      val mCount = (msgSt as? UiState.Success)?.data?.size ?: 0
      fCount + mCount
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = 0
    )

  val inspectedFollowingState: StateFlow<UiState<List<FollowConnection>>> =
    combine(
      _inspectedFollowUserId,
      _currentUserIdFlow,
      _optimisticUnfollowedIds
    ) { targetId, uid, unfollowedIds ->
      Triple(targetId, uid, unfollowedIds)
    }
      .flatMapLatest { (targetId, uid, unfollowedIds) ->
        if (targetId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowing(targetId).map { list ->
            val isOwn = targetId == uid || targetId == "local"
            if (!isOwn || unfollowedIds.isEmpty()) list
            else list.filterNot { sanitizeFirestoreId(it.targetUserId.ifBlank { it.id }) in unfollowedIds }
          }
        } else {
          localLibraryDao.observeFollowing().map { list ->
            list.map { it.toFollowConnection() }.filterNot {
              sanitizeFirestoreId(it.targetUserId.ifBlank { it.id }) in unfollowedIds
            }
          }
        }
      }
      .asSafeUiState("inspectedFollowing")

  val inspectedFollowersState: StateFlow<UiState<List<FollowConnection>>> =
    combine(
      _inspectedFollowUserId,
      _currentUserIdFlow,
      _optimisticRemovedFollowerIds
    ) { targetId, uid, removedFollowerIds ->
      Triple(targetId, uid, removedFollowerIds)
    }
      .flatMapLatest { (targetId, uid, removedFollowerIds) ->
        if (targetId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowers(targetId).map { list ->
            val isOwn = targetId == uid || targetId == "local"
            if (!isOwn || removedFollowerIds.isEmpty()) list
            else list.filterNot { sanitizeFirestoreId(it.targetUserId.ifBlank { it.id }) in removedFollowerIds }
          }
        } else {
          flowOf(emptyList())
        }
      }
      .asSafeUiState("inspectedFollowers")

  private val _chatHideTrigger = kotlinx.coroutines.flow.MutableStateFlow(0L)

  val directChatsState: StateFlow<UiState<List<DirectChatThread>>> =
    _currentUserIdFlow
      .flatMapLatest { activeUid ->
        if (!activeUid.isNullOrBlank()) {
          combine(
            firestoreRepo.observeDirectChats(activeUid),
            blockedIdSetFlow,
            _chatHideTrigger
          ) { threads, blockedIds, _ ->
            val ctx = appContext
            threads.filterNot { thread ->
              val peer = thread.peerIdFor(activeUid)
              val blocked = peer.isNotBlank() && sanitizeFirestoreId(peer) in blockedIds
              val hidden =
                ctx != null &&
                  peer.isNotBlank() &&
                  VizyonChatHideHelper.isChatHidden(
                    context = ctx,
                    uid = activeUid,
                    peerId = peer,
                    lastMessageTimestampMs = thread.lastMessageAtMillis,
                    lastSenderId = thread.lastSenderId
                  )
              blocked || hidden
            }
          }
        } else {
          combine(
            localLibraryDao.observeAllDirectMessages(),
            blockedIdSetFlow,
            _chatHideTrigger
          ) { msgs, blockedIds, _ ->
            val uid = "local"
            val ctx = appContext
            msgs.groupBy { it.chatId }.mapNotNull { (chatId, list) ->
              val latest = list.maxByOrNull { it.createdAtMs } ?: return@mapNotNull null
              val blocked = latest.peerId.isNotBlank() && sanitizeFirestoreId(latest.peerId) in blockedIds
              val hidden =
                ctx != null &&
                  latest.peerId.isNotBlank() &&
                  VizyonChatHideHelper.isChatHidden(
                    context = ctx,
                    uid = uid,
                    peerId = latest.peerId,
                    lastMessageTimestampMs = latest.createdAtMs,
                    lastSenderId = latest.senderId
                  )
              if (blocked || hidden) {
                return@mapNotNull null
              }
              DirectChatThread(
                id = chatId,
                chatId = chatId,
                participantIds = listOf("local", latest.peerId),
                participantNames = mapOf("local" to "Sen", latest.peerId to latest.peerName),
                participantHandles = mapOf("local" to "@vizyon", latest.peerId to latest.peerHandle),
                participantAvatars = mapOf("local" to "", latest.peerId to latest.peerAvatarUrl),
                lastMessageText = latest.text,
                lastSenderId = latest.senderId,
                lastTrackTitle = latest.trackTitle,
                lastMessageAtMillis = latest.createdAtMs
              )
            }
          }
        }
      }
      .asSafeUiState("directChats")

  val unreadDirectChatsCount: StateFlow<Int> =
    combine(directChatsState, _currentUserIdFlow) { state, uid ->
      val selfKey = uid ?: "local"
      val list = (state as? UiState.Success)?.data.orEmpty()
      list.count { thread ->
        val myLastRead = thread.lastReadAtBy[selfKey] ?: 0L
        thread.lastMessageAtMillis > 0L &&
          thread.lastSenderId.isNotBlank() &&
          thread.lastSenderId != selfKey &&
          thread.lastMessageAtMillis > myLastRead
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = 0
    )

  val activeChatMessagesState: StateFlow<UiState<List<DirectChatMessage>>> =
    combine(
      combine(_activeChatPeer, _currentUserIdFlow) { peer, uid -> peer to uid }
        .flatMapLatest { (peer, uid) ->
          val rawPeerId = peer?.userId?.ifBlank { peer.id }.orEmpty()
          if (peer == null || rawPeerId.isBlank()) {
            _pendingServerWriteIds.value = emptySet()
            flowOf(emptyList())
          } else {
            val peerId = sanitizeFirestoreId(rawPeerId)
            if (!uid.isNullOrBlank()) {
              val chatId = buildDirectChatId(uid, peerId)
              firestoreRepo.observeChatMessagesWithPending(chatId, uid)
                .map { (msgs, pendingIds) ->
                  _pendingServerWriteIds.value = pendingIds
                  val serverConfirmedIds =
                    msgs.asSequence()
                      .map { it.id }
                      .filter { it.isNotBlank() && it !in pendingIds }
                      .toSet()
                  if (serverConfirmedIds.isNotEmpty()) {
                    val existingFailed = _failedMessageErrors.value
                    if (existingFailed.keys.any { it in serverConfirmedIds }) {
                      _failedMessageErrors.value = existingFailed - serverConfirmedIds
                      serverConfirmedIds.forEach { retryablePayloads.remove(it) }
                    }
                  }
                  msgs
                }
            } else {
              _pendingServerWriteIds.value = emptySet()
              val chatId = buildDirectChatId("local", peerId)
              localLibraryDao.observeDirectMessagesForChat(chatId)
                .map { list -> list.map { it.toDirectChatMessage() } }
            }
          }
        },
      combine(_optimisticChatMessages, _optimisticMessageReactions) { msgs, reactions -> msgs to reactions },
      _activeChatPeer,
      _currentUserIdFlow,
      _chatHideTrigger
    ) { confirmed, (optimistic, optimisticReactions), peer, uidRaw, _ ->
      val rawPeerId = peer?.userId?.ifBlank { peer.id }.orEmpty()
      if (peer == null || rawPeerId.isBlank()) {
        emptyList()
      } else {
        val selfUid = uidRaw ?: "local"
        val chatId = buildDirectChatId(selfUid, sanitizeFirestoreId(rawPeerId))
        val confirmedIds = confirmed.map { it.id }.toSet()
        val pendingForChat = optimistic.filter { it.chatId == chatId && it.id !in confirmedIds }
        val allMsgs =
          (confirmed + pendingForChat)
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            .distinctBy { msg ->
              msg.id.ifBlank { "${msg.senderId}_${msg.text}_${msg.createdAt?.seconds ?: 0L}" }
            }
            .map { msg ->
              val overrideRx = optimisticReactions[msg.id]
              if (overrideRx != null) msg.copy(reactions = overrideRx) else msg
            }
        val ctx = appContext
        if (ctx == null) allMsgs
        else allMsgs.filterNot {
          VizyonChatHideHelper.isMessageHidden(
            context = ctx,
            uid = selfUid,
            messageId = it.id,
            peerId = sanitizeFirestoreId(rawPeerId),
            messageTimestampMs = it.createdAt?.toDate()?.time ?: 0L
          )
        }
      }
    }.asSafeUiState(
      label = "activeChatMessages",
      keepSubscribedMs = 10_000L,
      preserveSuccessOnLateError = true,
      onLateError = { msg -> _chatErrorBanner.value = msg }
    )

  val activeChatThreadState: StateFlow<DirectChatThread?> =
    combine(_activeChatPeer, _currentUserIdFlow) { peer, uid -> peer to uid }
      .flatMapLatest { (peer, uid) ->
        val rawPeerId = peer?.userId?.ifBlank { peer.id }.orEmpty()
        if (peer == null || rawPeerId.isBlank() || uid.isNullOrBlank()) {
          flowOf(null)
        } else {
          val chatId = buildDirectChatId(uid, sanitizeFirestoreId(rawPeerId))
          firestoreRepo.observeDirectChatThread(chatId, uid)
        }
      }
      .catch { emit(null) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
      )

  val followedArtistsState: StateFlow<UiState<List<FollowedArtist>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowedArtists(uid)
        } else {
          localLibraryDao.observeFollowedArtists().map { list -> list.map { it.toFollowedArtist() } }
        }
      }
      .asSafeUiState("followedArtists")

  // Strictly user-published shares & reposts; automatic LISTENING pings are NEVER shown in Akış.
  val activityFeedState: StateFlow<UiState<List<ActivityFeedItem>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observePublicActivityFeed(uid),
            _optimisticActivityPosts,
            _deletedActivityIds,
            blockedIdSetFlow
          ) { remoteList, optimisticList, deletedIds, blockedIds ->
            val remoteIds = remoteList.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
            val pendingOptimistic = optimisticList.filter { it.id.isNotBlank() && it.id !in remoteIds }
            (remoteList + pendingOptimistic)
              .distinctBy { it.id }
              .filterNot { item ->
                val safeId = sanitizeFirestoreId(item.id)
                item.id in deletedIds ||
                  (safeId.isNotBlank() && safeId in deletedIds) ||
                  item.actionType == ActivityActionType.LISTENING.name ||
                  (item.userId.isNotBlank() && sanitizeFirestoreId(item.userId) in blockedIds)
              }
              .sortedByDescending { it.createdAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: 0L }
          }
        } else {
          combine(
            localLibraryDao.observeActivityFeed(),
            _deletedActivityIds,
            blockedIdSetFlow
          ) { list, deletedIds, blockedIds ->
            list.filterNot { it.actionType == ActivityActionType.LISTENING.name }
              .map { it.toActivityFeedItem() }
              .filterNot { item ->
                val safeId = sanitizeFirestoreId(item.id)
                item.id in deletedIds ||
                  (safeId.isNotBlank() && safeId in deletedIds) ||
                  (item.userId.isNotBlank() && sanitizeFirestoreId(item.userId) in blockedIds)
              }
              .sortedByDescending { it.createdAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: 0L }
          }
        }
      }
      .asSafeUiState(
        label = "activityFeed",
        preserveSuccessOnLateError = true,
        onLateError = { msg -> notifyUser(msg) }
      )

  val storiesState: StateFlow<UiState<List<MusicStoryItem>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observePublicStories(uid),
            _optimisticStories,
            _deletedStoryIds,
            blockedIdSetFlow
          ) { remoteList, optimisticList, deletedIds, blockedIds ->
            val now = System.currentTimeMillis()
            val remoteIds = remoteList.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
            val pendingOptimistic = optimisticList.filter { it.id.isNotBlank() && it.id !in remoteIds }
            (remoteList + pendingOptimistic)
              .distinctBy { it.id }
              .filter { story ->
                val safeId = sanitizeFirestoreId(story.id)
                story.id !in deletedIds &&
                  (safeId.isBlank() || safeId !in deletedIds) &&
                  (story.expiresAtMillis == 0L || story.expiresAtMillis > now) &&
                  (story.userId.isBlank() || sanitizeFirestoreId(story.userId) !in blockedIds)
              }
              .sortedByDescending { it.createdAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: 0L }
          }
        } else {
          combine(
            localLibraryDao.observeStories(),
            _deletedStoryIds,
            blockedIdSetFlow
          ) { list, deletedIds, blockedIds ->
            val now = System.currentTimeMillis()
            list.map { it.toMusicStoryItem() }.filter { story ->
              val safeId = sanitizeFirestoreId(story.id)
              story.id !in deletedIds &&
                (safeId.isBlank() || safeId !in deletedIds) &&
                (story.expiresAtMillis == 0L || story.expiresAtMillis > now) &&
                (story.userId.isBlank() || sanitizeFirestoreId(story.userId) !in blockedIds)
            }
          }
        }
      }
      .asSafeUiState(
        label = "stories",
        preserveSuccessOnLateError = true
      )

  val artistFanPostsState: StateFlow<UiState<List<ArtistFanPost>>> =
    combine(_selectedArtistId, _currentUserIdFlow) { artistId, uid ->
      artistId to uid
    }
      .flatMapLatest { (artistId, uid) ->
        if (artistId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeArtistFanPosts(uid, artistId)
        } else {
          localLibraryDao.observeFanPosts(artistId).map { list -> list.map { it.toArtistFanPost() } }
        }
      }
      .asSafeUiState("artistFanPosts")

  val activityCommentsState: StateFlow<UiState<List<ActivityComment>>> =
    combine(_selectedCommentActivityId, _currentUserIdFlow) { activityId, uid ->
      activityId to uid
    }
      .flatMapLatest { (activityId, uid) ->
        if (activityId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeActivityComments(uid, activityId)
        } else {
          localLibraryDao.observeActivityComments(activityId).map { list -> list.map { it.toActivityComment() } }
        }
      }
      .asSafeUiState("activityComments")

  val activityLikersState: StateFlow<UiState<List<ActivityLikeUser>>> =
    combine(_selectedLikesActivityId, _currentUserIdFlow) { activityId, uid ->
      activityId to uid
    }
      .flatMapLatest { (activityId, uid) ->
        if (activityId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeActivityLikes(uid, activityId)
        } else {
          val me = (userProfileState.value as? UiState.Success)?.data
          if (activityId in _likedActivityIdsInSession.value) {
            flowOf(
              listOf(
                ActivityLikeUser(
                  id = "local",
                  userId = "local",
                  displayName = me?.displayName?.ifBlank { "Sen (Yerel)" } ?: "Sen (Yerel)",
                  handle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon",
                  photoUrl = resolvedCurrentUserAvatar()
                )
              )
            )
          } else {
            flowOf(emptyList())
          }
        }
      }
      .asSafeUiState("activityLikers")

  val notificationsState: StateFlow<UiState<List<UserNotification>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observeNotifications(uid),
            blockedIdSetFlow
          ) { list, blockedIds ->
            list.filterNot { notif ->
              notif.senderId.isNotBlank() && sanitizeFirestoreId(notif.senderId) in blockedIds
            }
          }
        } else {
          combine(
            localLibraryDao.observeNotifications(),
            blockedIdSetFlow
          ) { list, blockedIds ->
            list.map { it.toUserNotification() }.filterNot { notif ->
              notif.senderId.isNotBlank() && sanitizeFirestoreId(notif.senderId) in blockedIds
            }
          }
        }
      }
      .asSafeUiState("notifications")

  val isBlockedByActivePeerState: StateFlow<Boolean> =
    combine(_activeChatPeer, _currentUserIdFlow) { peer, uid -> peer to uid }
      .flatMapLatest { (peer, uid) ->
        val rawPeerId = peer?.userId?.ifBlank { peer.id }.orEmpty()
        if (rawPeerId.isBlank() || uid.isNullOrBlank()) {
          flowOf(false)
        } else {
          firestoreRepo.observeIsBlockedByPeer(uid, sanitizeFirestoreId(rawPeerId))
        }
      }
      .catch { emit(false) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = false
      )

  val unreadNotificationCount: StateFlow<Int> =
    notificationsState
      .map { st ->
        (st as? UiState.Success)?.data?.count { !it.read } ?: 0
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = 0
      )

  init {
    val initialUid = currentUserId
    appContext?.let { ctx ->
      if (!initialUid.isNullOrBlank()) {
        NotificationDispatchGuard.setLastActiveUserId(ctx, initialUid)
      }
      viewModelScope.launch {
        combine(_currentUserIdFlow, blockedIdSetFlow) { uid, blockedIds ->
          (uid ?: "guest") to blockedIds
        }.collect { (uidKey, blockedIds) ->
          NotificationDispatchGuard.setBlockedUserIds(ctx, uidKey, blockedIds)
        }
      }
    }
    viewModelScope.launch {
      val cfg = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
      if (cfg != null) {
        appContext?.let { ctx ->
          NotificationDispatchGuard.setNotificationsEnabled(ctx, cfg.notificationsEnabled)
          NotificationDispatchGuard.setBackgroundPushEnabled(ctx, cfg.backgroundNotifServiceEnabled)
        }
        if (cfg.onboardingCompleted && cfg.lockOnLaunch && cfg.hasVaultPasscode) {
          _isVaultLocked.value = true
        }
      }
      syncPushNotificationRegistration(cfg)
    }
    if (!initialUid.isNullOrBlank()) {
      bootstrapCloudProfile(initialUid)
    }
    viewModelScope.launch {
      combine(_currentUserIdFlow, activityFeedState, _isAppInForeground) { uid, st, fg ->
        Triple(uid, st, fg)
      }.collect { (uid, st, fg) ->
        if (!fg || uid.isNullOrBlank() || isInQuotaCooldown()) return@collect
        val items = (st as? UiState.Success)?.data ?: return@collect
        val unhydrated =
          items.map { sanitizeFirestoreId(it.id) }
            .filter { it.isNotBlank() && it !in hydratedLikeCheckIds }
            .take(20)
        if (unhydrated.isNotEmpty()) {
          hydratedLikeCheckIds.addAll(unhydrated)
          val liked = withContext(Dispatchers.IO) { firestoreRepo.fetchLikedActivityIds(uid, unhydrated) }
          if (liked.isNotEmpty()) {
            _likedActivityIdsInSession.value = _likedActivityIdsInSession.value + liked
          }
        }
      }
    }
    viewModelScope.launch {
      combine(_currentUserIdFlow, storiesState, _isAppInForeground) { uid, st, fg ->
        Triple(uid, st, fg)
      }.collect { (uid, st, fg) ->
        if (!fg || uid.isNullOrBlank() || isInQuotaCooldown()) return@collect
        val items = (st as? UiState.Success)?.data ?: return@collect
        val unhydrated =
          items.map { sanitizeFirestoreId(it.id) }
            .filter { it.isNotBlank() && it !in hydratedStoryLikeCheckIds }
            .take(20)
        if (unhydrated.isNotEmpty()) {
          hydratedStoryLikeCheckIds.addAll(unhydrated)
          val liked = withContext(Dispatchers.IO) { firestoreRepo.fetchLikedStoryIds(uid, unhydrated) }
          if (liked.isNotEmpty()) {
            _likedStoryIdsInSession.value = _likedStoryIdsInSession.value + liked
          }
        }
      }
    }
    viewModelScope.launch {
      appearancePrefs.configFlow
        .map { it.favoriteGenres to it.preferredLanguage }
        .distinctUntilChanged()
        .collect { (genres, lang) ->
          refreshCatalog(genres, lang)
        }
    }
    viewModelScope.launch {
      while (isActive) {
        delay(60_000L)
        checkAndAutoRefreshDiscover()
      }
    }
    playerManager.setOnTrackStartedListener { track ->
      updateProfileListeningStatusOnly(track)
      if (lastLyricsTrackId != track.trackId) {
        loadLyricsForTrack(track)
      }
    }
    playerManager.setOnRequestTrackPlayListener { track, queue ->
      playTrack(track, queue, openFullscreen = false)
    }
    startRealtimeNotificationDispatcher()
    startActiveChatReceiveChimeWatcher()
    startDualChannelChatNotificationWatcher()
    launchSafe {
      combine(_currentUserIdFlow, userProfileState, appearanceState) { uid, st, cfg ->
        Triple(uid, st, cfg)
      }.collect { (uid, st, cfg) ->
        if (uid.isNullOrBlank()) return@collect
        val profile = (st as? UiState.Success)?.data ?: return@collect
        appContext?.let { ctx ->
          NotificationDispatchGuard.cacheUserIdentity(
            context = ctx,
            uid = uid,
            displayName = profile.displayName,
            handle = profile.handle,
            avatarUrl = profile.photoUrl
          )
        }
        val pushAllowed = cfg.notificationsEnabled && cfg.backgroundNotifServiceEnabled
        val needsHeal = pushAllowed && (profile.fcmToken.isBlank() || !profile.fcmPushEnabled)
        val now = System.currentTimeMillis()
        if (needsHeal && !isInQuotaCooldown(now) && now - lastAutoTokenHealAtMs > 120_000L) {
          lastAutoTokenHealAtMs = now
          syncPushNotificationRegistration(cfg)
        }
      }
    }
  }

  private fun startRealtimeNotificationDispatcher() {
    launchSafe {
      _currentUserIdFlow
        .flatMapLatest { uid ->
          if (!uid.isNullOrBlank()) {
            firestoreRepo.observeNotifications(uid)
          } else {
            localLibraryDao.observeNotifications().map { list -> list.map { it.toUserNotification() } }
          }
        }
        .retryWhen { cause, attempt ->
          if (cause is CancellationException) {
            false
          } else {
            val isPrecondition = generateSequence(cause) { it.cause }.any {
              it is FirebaseFirestoreException && it.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
            }
            if (isPrecondition) {
              Log.w(TAG, "Notification observer encountered FAILED_PRECONDITION (retrying with fallback flow)...", cause)
              delay(2_000L)
              true
            } else if (isFirestoreTerminalError(cause)) {
              if (isFirestoreQuotaExceeded(cause)) {
                lastQuotaExhaustedAtMs = System.currentTimeMillis()
              }
              Log.w(TAG, "Notification observer paused on terminal/quota error", cause)
              false
            } else {
              Log.w(TAG, "Notification observer interrupted (attempt=$attempt), reconnecting...", cause)
              val backoffMs = (4_000L * (attempt + 1L)).coerceAtMost(30_000L)
              delay(backoffMs)
              true
            }
          }
        }
        .catch { error -> Log.w(TAG, "Notification observer terminated", error) }
        .collect { list ->
          processIncomingNotifications(list)
        }
    }
  }

  private fun startDualChannelChatNotificationWatcher() {
    launchSafe {
      combine(directChatsState, _currentUserIdFlow) { state, uid -> state to uid }
        .collect { (state, uid) ->
          if (uid.isNullOrBlank()) return@collect
          val threads = (state as? UiState.Success)?.data ?: return@collect
          val ctx = appContext
          val nowMs = System.currentTimeMillis()
          if (!dualChannelChatBaselineReady) {
            seenDualChannelChatTimestamps.clear()
            threads.forEach { thread ->
              val key = thread.chatId.ifBlank { thread.id }
              if (key.isNotBlank()) {
                seenDualChannelChatTimestamps[key] = thread.lastMessageAtMillis
              }
            }
            dualChannelChatBaselineReady = true
            // Also notify for recent unread incoming chat threads (<24h) on launch/reconnect
            if (!appearanceState.value.notificationsEnabled) return@collect
            threads.forEach { thread ->
              val peerId = sanitizeFirestoreId(thread.peerIdFor(uid))
              val myLastRead = thread.lastReadAtBy[uid] ?: 0L
              val isRecentUnreadIncoming =
                peerId.isNotBlank() &&
                  thread.lastSenderId.isNotBlank() &&
                  thread.lastSenderId != uid &&
                  thread.lastMessageAtMillis > myLastRead &&
                  thread.lastMessageAtMillis >= (nowMs - 86_400_000L)
              val openPeerId = _activeChatPeer.value?.let { sanitizeFirestoreId(it.userId.ifBlank { it.id }) }
              if (isRecentUnreadIncoming && !(peerId == openPeerId && _isAppInForeground.value)) {
                dispatchDualChannelChatAlert(ctx, uid, peerId, thread)
              }
            }
            return@collect
          }
          threads.forEach { thread ->
            val key = thread.chatId.ifBlank { thread.id }
            if (key.isBlank()) return@forEach
            val prevTs = seenDualChannelChatTimestamps[key] ?: 0L
            if (thread.lastMessageAtMillis <= prevTs) return@forEach
            seenDualChannelChatTimestamps[key] = thread.lastMessageAtMillis

            val peerId = sanitizeFirestoreId(thread.peerIdFor(uid))
            if (peerId.isBlank()) return@forEach
            if (thread.lastSenderId.isBlank() || thread.lastSenderId == uid) return@forEach
            val myLastRead = thread.lastReadAtBy[uid] ?: 0L
            if (thread.lastMessageAtMillis <= myLastRead) return@forEach
            if (peerId in currentBlockedIdSet()) return@forEach

            if (ctx != null) {
              VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
              _chatHideTrigger.value = System.currentTimeMillis()
            }

            val openPeerId = _activeChatPeer.value?.let { sanitizeFirestoreId(it.userId.ifBlank { it.id }) }
            if (peerId == openPeerId && _isAppInForeground.value) return@forEach
            if (!appearanceState.value.notificationsEnabled) return@forEach
            dispatchDualChannelChatAlert(ctx, uid, peerId, thread)
          }
        }
    }
  }

  private fun dispatchDualChannelChatAlert(
    ctx: Context?,
    uid: String,
    peerId: String,
    thread: DirectChatThread
  ) {
    val senderName = thread.peerName(uid).ifBlank { "Vizyon Dinleyicisi" }
    val senderHandle = thread.peerHandle(uid).ifBlank { "@vizyon" }
    val senderAvatar = thread.peerAvatar(uid)
    val body = thread.lastMessageText.ifBlank { "Sana yeni bir mesaj gönderdi" }.take(240)
    val notifId = sanitizeFirestoreId("chat_${thread.chatId.ifBlank { thread.id }}_${thread.lastMessageAtMillis}")
    val syntheticNotif =
      UserNotification(
        id = notifId,
        recipientId = uid,
        senderId = peerId,
        senderName = senderName,
        senderHandle = senderHandle,
        senderAvatarUrl = senderAvatar,
        type = NotificationType.MESSAGE.name,
        trackTitle = thread.lastTrackTitle,
        message = body,
        targetType = "CHAT",
        targetId = peerId,
        read = false,
        sent = true,
        createdAt = Timestamp(java.util.Date(thread.lastMessageAtMillis.coerceAtLeast(1L)))
      )
    if (ctx != null) {
      if (NotificationDispatchGuard.isNotificationSeen(ctx, uid, notifId)) return
      if (!NotificationDispatchGuard.isNotificationsEnabled(ctx)) return
      val dedupBody = VizyonNotificationHelper.sanitizeNotificationMessage(syntheticNotif)
      if (NotificationDispatchGuard.wasContentRecentlyDispatched(
          context = ctx,
          uidKey = uid,
          senderKey = peerId,
          typeName = NotificationType.MESSAGE.name,
          messageBody = dedupBody,
          nowMs = thread.lastMessageAtMillis
        )
      ) {
        NotificationDispatchGuard.markNotificationSeen(ctx, uid, notifId)
        return
      }
      if (_isAppInForeground.value) {
        NotificationDispatchGuard.markNotificationSeen(ctx, uid, notifId)
        NotificationDispatchGuard.recordContentDispatched(
          context = ctx,
          uidKey = uid,
          senderKey = peerId,
          typeName = NotificationType.MESSAGE.name,
          messageBody = dedupBody,
          nowMs = thread.lastMessageAtMillis
        )
        presentInAppBubbleIfAllowed(syntheticNotif)
      } else {
        val posted = VizyonNotificationHelper.postFcmNotificationFast(ctx, syntheticNotif)
        if (posted) {
          NotificationDispatchGuard.markNotificationSeen(ctx, uid, notifId)
          NotificationDispatchGuard.recordContentDispatched(
            context = ctx,
            uidKey = uid,
            senderKey = peerId,
            typeName = NotificationType.MESSAGE.name,
            messageBody = dedupBody,
            nowMs = thread.lastMessageAtMillis
          )
        }
      }
    } else if (_isAppInForeground.value) {
      presentInAppBubbleIfAllowed(syntheticNotif)
    }
  }

  private fun startActiveChatReceiveChimeWatcher() {
    viewModelScope.launch {
      combine(_activeChatPeer, activeChatMessagesState, _isAppInForeground) { peer, msgState, fg ->
        Triple(peer, msgState, fg)
      }.collect { (peer, msgState, fg) ->
        if (peer == null) {
          openChatBaselinePeerId = null
          seenOpenChatMessageIds.clear()
          return@collect
        }
        if (msgState !is UiState.Success) return@collect
        val peerId = sanitizeFirestoreId(peer.userId.ifBlank { peer.id })
        val selfUid = currentUserId ?: "local"
        val messages = msgState.data
        if (openChatBaselinePeerId != peerId) {
          seenOpenChatMessageIds.clear()
          seenOpenChatMessageIds.addAll(messages.map { it.id })
          openChatBaselinePeerId = peerId
          if (fg) {
            val latestTs =
              messages.maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L }
                ?.takeIf { it > 0L }
                ?: System.currentTimeMillis()
            markActiveChatRead(peerId, latestTs)
          }
          return@collect
        }
        val newlyReceived =
          messages.filter { msg ->
            msg.id.isNotBlank() &&
              msg.id !in seenOpenChatMessageIds &&
              msg.senderId != selfUid &&
              msg.senderId.isNotBlank()
          }
        seenOpenChatMessageIds.addAll(messages.map { it.id })
        if (newlyReceived.isNotEmpty() && fg) {
          val latestTs =
            newlyReceived.maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L }
              ?.takeIf { it > 0L }
              ?: System.currentTimeMillis()
          markActiveChatRead(peerId, latestTs)
          if (appearanceState.value.notificationsEnabled) {
            StudioSoundEngine.playMessageReceiveChime(appContext)
          }
        }
      }
    }
  }

  private fun markActiveChatRead(peerId: String, readAtMillis: Long = System.currentTimeMillis()) {
    val cleanPeerId = sanitizeFirestoreId(peerId)
    if (cleanPeerId.isBlank()) return
    appContext?.let { VizyonNotificationHelper.cancelNotificationsForSender(it, cleanPeerId) }
    val peerDisplayName = _activeChatPeer.value?.displayName.orEmpty()
    markUnreadNotificationsFromPeerRead(cleanPeerId, peerDisplayName)
    val uid = currentUserId ?: return
    viewModelScope.launch {
      firestoreRepo.markDirectChatRead(uid, cleanPeerId, readAtMillis)
    }
  }

  private fun markUnreadNotificationsFromPeerRead(
    peerId: String,
    peerDisplayName: String = ""
  ) {
    val cleanPeerId = sanitizeFirestoreId(peerId)
    if (cleanPeerId.isBlank()) return
    val currentUnreadIds =
      (notificationsState.value as? UiState.Success)?.data
        .orEmpty()
        .filter { notif ->
          !notif.read &&
            (sanitizeFirestoreId(notif.senderId) == cleanPeerId ||
              (notif.targetType.equals("CHAT", ignoreCase = true) &&
                sanitizeFirestoreId(notif.targetId) == cleanPeerId))
        }
        .map { it.id }
        .filter { it.isNotBlank() }
    if (currentUnreadIds.isNotEmpty()) {
      markNotificationsReadBatch(currentUnreadIds)
    }
    val uid = currentUserId
    if (!uid.isNullOrBlank() && notificationsState.value !is UiState.Success) {
      viewModelScope.launch {
        firestoreRepo.markNotificationsFromSenderRead(uid, cleanPeerId)
      }
    }
    viewModelScope.launch {
      localLibraryDao.markNotificationsFromPeerRead(cleanPeerId, peerDisplayName.trim())
    }
  }

  private fun syncPushNotificationRegistration(cfgOverride: AppAppearanceConfig? = null) {
    if (isInQuotaCooldown()) return
    val ctx = appContext ?: return
    val uid = currentUserId ?: return
    val cfg = cfgOverride ?: appearanceState.value
    viewModelScope.launch {
      VizyonFcmTokenSync.syncCurrentUserToken(
        context = ctx,
        uid = uid,
        notificationsEnabled = cfg.notificationsEnabled,
        fcmPushEnabled = cfg.backgroundNotifServiceEnabled
      )
    }
  }

  fun refreshFcmTokenNow() {
    val ctx = appContext ?: return
    val uid = currentUserId
    if (uid.isNullOrBlank()) {
      notifyUser("Anlık push eşitlemesi için Google hesabınla oturum açmalısın.")
      return
    }
    val cfg = appearanceState.value
    if (!cfg.notificationsEnabled || !cfg.backgroundNotifServiceEnabled) {
      notifyUser("Önce bildirimleri ve Anlık Push (FCM) anahtarını açmalısın.")
      return
    }
    viewModelScope.launch {
      val ok =
        VizyonFcmTokenSync.syncCurrentUserTokenWithStatus(
          context = ctx,
          uid = uid,
          notificationsEnabled = true,
          fcmPushEnabled = true,
          forceSync = true
        )
      notifyUser(
        if (ok) "FCM push token buluta başarıyla eşitlendi!"
        else VizyonFcmTokenSync.lastSyncError
          ?: "FCM token alınamadı; internet veya Google Play Hizmetleri bağlantısını kontrol et."
      )
    }
  }

  fun sendLocalTestNotification() {
    val ctx = appContext ?: return
    val posted = VizyonNotificationHelper.postLocalTestNotification(ctx)
    notifyUser(
      if (posted) "MessagingStyle test bildirimi gönderildi!"
      else "Cihaz bildirim izni verilmediği için test bildirimi gösterilemedi."
    )
  }

  internal fun processIncomingNotifications(list: List<UserNotification>) {
    val ctx = appContext
    val uidKey = currentUserId ?: "guest"
    val blockedIds =
      (blockedUsersState.value as? UiState.Success)?.data
        ?.mapNotNull { b -> b.blockedUserId.ifBlank { b.id }.takeIf { it.isNotBlank() }?.let(::sanitizeFirestoreId) }
        ?.toSet()
        .orEmpty()
    val filteredList =
      list.filterNot { notif ->
        notif.senderId.isNotBlank() && sanitizeFirestoreId(notif.senderId) in blockedIds
      }
    if (ctx != null) {
      if (!NotificationDispatchGuard.isBaselineInitialized(ctx, uidKey)) {
        val nowMs = System.currentTimeMillis()
        val recentCutoffMs = nowMs - 86_400_000L
        val baselineSeenIds =
          filteredList.filter { notif ->
            val ts = notif.createdAt?.toDate()?.time ?: 0L
            notif.read || (ts in 1L until recentCutoffMs)
          }.map { it.id }
        NotificationDispatchGuard.markBaselineSeen(ctx, uidKey, baselineSeenIds)
        val hasRecentUnread =
          filteredList.any { notif ->
            val ts = notif.createdAt?.toDate()?.time ?: nowMs
            !notif.read && ts >= recentCutoffMs
          }
        if (!hasRecentUnread) {
          return
        }
      }
      if (!NotificationDispatchGuard.isNotificationsEnabled(ctx) || !appearanceState.value.notificationsEnabled) {
        return
      }
      inMemoryBaselineReady = true
      val unread = filteredList.filter { !it.read }
      unread.forEach { newNotif ->
        val nType = NotificationType.fromRaw(newNotif.type)
        if (newNotif.senderId.isNotBlank() &&
          (nType == NotificationType.MESSAGE || nType == NotificationType.VOICE_MESSAGE || nType == NotificationType.MESSAGE_REQUEST)
        ) {
          VizyonChatHideHelper.unhideChatThread(ctx, uidKey, newNotif.senderId)
          _chatHideTrigger.value = System.currentTimeMillis()
        }
        if (NotificationDispatchGuard.isNotificationSeen(ctx, uidKey, newNotif.id)) return@forEach
        val dedupSenderKey = newNotif.senderId.ifBlank { VizyonNotificationHelper.cleanDisplayNameOnly(newNotif.senderName) }
        val dedupBody = VizyonNotificationHelper.sanitizeNotificationMessage(newNotif)
        val sentTimeMs = newNotif.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        if (NotificationDispatchGuard.wasContentRecentlyDispatched(ctx, uidKey, dedupSenderKey, nType.name, dedupBody, sentTimeMs)) {
          NotificationDispatchGuard.markNotificationSeen(ctx, uidKey, newNotif.id)
          return@forEach
        }
        if (_isAppInForeground.value) {
          NotificationDispatchGuard.markNotificationSeen(ctx, uidKey, newNotif.id)
          NotificationDispatchGuard.recordContentDispatched(ctx, uidKey, dedupSenderKey, nType.name, dedupBody, sentTimeMs)
          presentInAppBubbleIfAllowed(newNotif)
        } else {
          // Use fast non-blocking MessagingStyle path in background so OS process freeze
          // or background network limits never drop or delay delivery, and only mark seen
          // once NotificationManager.notify actually succeeds.
          val posted = VizyonNotificationHelper.postFcmNotificationFast(ctx, newNotif)
          if (posted) {
            NotificationDispatchGuard.markNotificationSeen(ctx, uidKey, newNotif.id)
            NotificationDispatchGuard.recordContentDispatched(ctx, uidKey, dedupSenderKey, nType.name, dedupBody, sentTimeMs)
          }
        }
      }
    } else {
      if (!inMemoryBaselineReady) {
        inMemorySeenNotificationIds.addAll(filteredList.map { it.id })
        inMemoryBaselineReady = true
        return
      }
      val newlyArrived = filteredList.filter { !it.read && it.id !in inMemorySeenNotificationIds }
      inMemorySeenNotificationIds.addAll(filteredList.map { it.id })
      if (!appearanceState.value.notificationsEnabled) return
      newlyArrived.forEach { newNotif ->
        if (_isAppInForeground.value) {
          presentInAppBubbleIfAllowed(newNotif)
        }
      }
    }
  }

  private fun bootstrapCloudProfile(uid: String, force: Boolean = false) {
    if (!force && bootstrappedUid == uid) return
    launchSafe {
      var restoredRemoteProfile: UserProfile? = null
      var refreshedConfig: AppAppearanceConfig? = null

      profileBootstrapMutex.withLock {
        if (!force && bootstrappedUid == uid) return@launchSafe
        val fbUser = Firebase.auth.currentUser
        val localProfile = runCatching { appearancePrefs.localProfileFlow.first() }.getOrNull()
        val config = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
        val recentTracks = appearancePrefs.currentRecentTracks()

        val remoteProfile =
          withTimeoutOrNull(2500L) {
            firestoreRepo.fetchUserProfileOnce(uid).getOrNull()
          }
        if (remoteProfile != null) {
          restoredRemoteProfile = remoteProfile
          appearancePrefs.restoreFromCloudUserProfile(remoteProfile)
          if (remoteProfile.securityPasscodeHash.isNotBlank() && (remoteProfile.lockOnLaunch || !remoteProfile.rememberMe)) {
            _isVaultLocked.value = true
          }
          refreshedConfig = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
          val needsProfileBackfill =
            remoteProfile.displayName.isBlank() ||
              remoteProfile.photoUrl.isBlank() ||
              !remoteProfile.onboardingCompleted
          if (needsProfileBackfill) {
            firestoreRepo.ensureUserProfileExists(
              uid = uid,
              displayName = remoteProfile.displayName.ifBlank { fbUser?.displayName.orEmpty() },
              photoUrl = remoteProfile.photoUrl.ifBlank { fbUser?.photoUrl?.toString().orEmpty() },
              handle = remoteProfile.handle,
              bio = remoteProfile.bio,
              favoriteGenres = remoteProfile.favoriteGenres,
              shareActivity = remoteProfile.shareActivity,
              requireFollowApproval = remoteProfile.requireFollowApproval,
              chatPrivacy = ChatPrivacy.entries.firstOrNull { it.name == remoteProfile.chatPrivacy } ?: ChatPrivacy.PUBLIC,
              defaultStoryTheme = StoryCardTheme.entries.firstOrNull { it.name == remoteProfile.defaultStoryTheme } ?: StoryCardTheme.NEON_WAVE,
              securityPasscodeHash = remoteProfile.securityPasscodeHash,
              securityPasscodeSalt = remoteProfile.securityPasscodeSalt,
              rememberMe = remoteProfile.rememberMe,
              lockOnLaunch = remoteProfile.lockOnLaunch,
              preferredThemeMode = remoteProfile.preferredThemeMode,
              preferredAccentPalette = remoteProfile.preferredAccentPalette,
              preferredCornerDensity = remoteProfile.preferredCornerDensity,
              preferredLanguage = remoteProfile.preferredLanguage,
              onboardingCompleted = true,
              recentTracks = remoteProfile.recentTracks
            )
          }
          bootstrappedUid = uid
        } else {
          refreshedConfig = config
          val preferredName =
            localProfile?.displayName?.takeIf { it.isNotBlank() && it != "Vizyon Dinleyicisi" }
              ?: fbUser?.displayName?.takeIf { it.isNotBlank() }
              ?: "Vizyon Dinleyicisi"
          val preferredAvatar =
            config?.cloudAvatarDataUrl?.takeIf { it.isNotBlank() }
              ?: fbUser?.photoUrl?.toString().orEmpty()
          val (passHash, passSalt) = appearancePrefs.currentVaultPasscodePair()
          val cachedToken = appContext?.let { NotificationDispatchGuard.getCachedFcmToken(it) }.orEmpty()
          val pushEnabledFlag =
            (config?.notificationsEnabled ?: true) && (config?.backgroundNotifServiceEnabled ?: true)

          firestoreRepo.ensureUserProfileExists(
            uid = uid,
            displayName = preferredName,
            photoUrl = preferredAvatar,
            handle = localProfile?.handle.orEmpty(),
            bio = localProfile?.bio.orEmpty(),
            favoriteGenres = config?.favoriteGenres.orEmpty(),
            shareActivity = localProfile?.shareActivity ?: true,
            chatPrivacy = config?.chatPrivacy ?: ChatPrivacy.PUBLIC,
            defaultStoryTheme = config?.defaultStoryTheme ?: StoryCardTheme.NEON_WAVE,
            securityPasscodeHash = passHash,
            securityPasscodeSalt = passSalt,
            rememberMe = config?.rememberMe ?: true,
            lockOnLaunch = config?.lockOnLaunch ?: false,
            preferredThemeMode = config?.themeMode?.name ?: AppThemeMode.NIGHT_AMOLED.name,
            preferredAccentPalette = config?.accentPalette?.name ?: AccentPalette.VIZYON_BLUE.name,
            preferredCornerDensity = config?.cornerDensity?.name ?: CornerDensity.BALANCED.name,
            preferredLanguage = config?.preferredLanguage?.name ?: AppLanguage.TURKISH.name,
            onboardingCompleted = config?.onboardingCompleted ?: false,
            recentTracks = recentTracks,
            fcmToken = if (pushEnabledFlag) cachedToken else "",
            fcmPushEnabled = pushEnabledFlag
          )
          bootstrappedUid = uid
        }
      }

      val remote = restoredRemoteProfile
      if (remote != null) {
        syncPushNotificationRegistration(refreshedConfig)
        val targetLang =
          AppLanguage.entries.firstOrNull { it.name == remote.preferredLanguage } ?: AppLanguage.TURKISH
        refreshCatalog(remote.favoriteGenres, targetLang, skipIfAlreadyLoaded = true)
        launchSafe { mergeLocalAndCloudLibraries(uid) }
      } else {
        syncPushNotificationRegistration(refreshedConfig)
        launchSafe { mergeLocalAndCloudLibraries(uid) }
      }
    }
  }

  private suspend fun mergeLocalAndCloudLibraries(uid: String) {
    runCatching {
      coroutineScope {
        // 1. Migrate local offline favorites to Firestore in parallel
        val localFavs = runCatching { localLibraryDao.observeFavorites().first() }.getOrDefault(emptyList())
        if (localFavs.isNotEmpty()) {
          localFavs.map { fav ->
            async(Dispatchers.IO) {
              val track = fav.toSavedTrack().toMusicTrack()
              firestoreRepo.toggleFavorite(uid, track, currentlyFavorite = false)
            }
          }.awaitAll()
        }
        // 2. Fetch cloud favorites and cache into local Room
        val cloudFavs = runCatching { firestoreRepo.observeFavorites(uid).first() }.getOrDefault(emptyList())
        for (cf in cloudFavs) {
          localLibraryDao.upsertFavorite(
            LocalFavoriteEntity(
              trackId = sanitizeFirestoreId(cf.trackId),
              title = cf.title,
              artistId = sanitizeFirestoreId(cf.artistId),
              artistName = cf.artistName,
              albumName = cf.albumName,
              artworkUrl = cf.artworkUrl,
              youtubeVideoId = cf.youtubeVideoId,
              durationMs = cf.durationMs,
              source = cf.source
            )
          )
        }

        // 3. Migrate local offline playlists to Firestore in parallel
        val localPlaylists = runCatching { localLibraryDao.observePlaylists().first() }.getOrDefault(emptyList())
        if (localPlaylists.isNotEmpty()) {
          localPlaylists.map { pl ->
            async(Dispatchers.IO) {
              val tracks = runCatching { localLibraryDao.observePlaylistTracks(pl.id).first() }.getOrDefault(emptyList())
              val createdPlRes = firestoreRepo.createPlaylist(
                userId = uid,
                title = pl.title,
                description = pl.description,
                accentColorHex = pl.accentColorHex,
                coverStyle = runCatching { PlaylistCoverStyle.valueOf(pl.coverStyle) }.getOrDefault(PlaylistCoverStyle.STAGE),
                sharedPublic = pl.sharedPublic
              )
              val createdId = createdPlRes.getOrNull()
              if (createdId != null) {
                for (tr in tracks) {
                  firestoreRepo.addTrackToPlaylist(uid, createdId, tr.toSavedTrack().toMusicTrack())
                }
              }
            }
          }.awaitAll()
        }
      }
    }
  }

  fun completeOnboarding(
    displayName: String,
    handle: String,
    bio: String,
    favoriteGenres: List<String>,
    ageVerified: Boolean,
    preferredLanguage: AppLanguage,
    themeMode: AppThemeMode,
    shareActivity: Boolean,
    accentPalette: AccentPalette = AccentPalette.VIZYON_BLUE,
    cornerDensity: CornerDensity = CornerDensity.BALANCED,
    defaultStoryTheme: StoryCardTheme = StoryCardTheme.NEON_WAVE,
    chatPrivacy: ChatPrivacy = ChatPrivacy.PUBLIC,
    passcode: String = "",
    rememberMe: Boolean = true,
    lockOnLaunch: Boolean = false,
    requireFollowApproval: Boolean = false,
    backgroundNotifServiceEnabled: Boolean = true
  ) {
    viewModelScope.launch {
      appearancePrefs.completeOnboarding(
        displayName = displayName,
        handle = handle,
        bio = bio,
        favoriteGenres = favoriteGenres,
        ageVerified = ageVerified,
        preferredLanguage = preferredLanguage,
        themeMode = themeMode,
        shareActivity = shareActivity,
        accentPalette = accentPalette,
        cornerDensity = cornerDensity,
        defaultStoryTheme = defaultStoryTheme,
        chatPrivacy = chatPrivacy,
        passcode = passcode,
        rememberMe = rememberMe,
        lockOnLaunch = lockOnLaunch,
        requireFollowApproval = requireFollowApproval,
        backgroundNotifServiceEnabled = backgroundNotifServiceEnabled
      )
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        profileBootstrapMutex.withLock {
          val fbUser = Firebase.auth.currentUser
          val avatarUrl =
            appearancePrefs.currentCloudAvatarDataUrl().ifBlank { fbUser?.photoUrl?.toString().orEmpty() }
          val (passHash, passSalt) = appearancePrefs.currentVaultPasscodePair()
          val recents = appearancePrefs.currentRecentTracks()
          val cachedToken = appContext?.let { NotificationDispatchGuard.getCachedFcmToken(it) }.orEmpty()

          firestoreRepo.ensureUserProfileExists(
            uid = uid,
            displayName = displayName,
            photoUrl = avatarUrl,
            handle = handle,
            bio = bio,
            favoriteGenres = favoriteGenres,
            shareActivity = shareActivity,
            requireFollowApproval = requireFollowApproval,
            chatPrivacy = chatPrivacy,
            defaultStoryTheme = defaultStoryTheme,
            securityPasscodeHash = passHash,
            securityPasscodeSalt = passSalt,
            rememberMe = rememberMe,
            lockOnLaunch = lockOnLaunch,
            preferredThemeMode = themeMode.name,
            preferredAccentPalette = accentPalette.name,
            preferredCornerDensity = cornerDensity.name,
            preferredLanguage = preferredLanguage.name,
            onboardingCompleted = true,
            recentTracks = recents,
            fcmToken = if (backgroundNotifServiceEnabled) cachedToken else "",
            fcmPushEnabled = backgroundNotifServiceEnabled
          )
          firestoreRepo.updateUserProfile(
            userId = uid,
            displayName = displayName,
            handle = handle,
            bio = bio,
            shareActivity = shareActivity,
            requireFollowApproval = requireFollowApproval,
            favoriteGenres = favoriteGenres,
            photoUrl = avatarUrl.takeIf { it.isNotBlank() },
            chatPrivacy = chatPrivacy,
            defaultStoryTheme = defaultStoryTheme,
            securityPasscodeHash = passHash.takeIf { it.isNotBlank() },
            securityPasscodeSalt = passSalt.takeIf { it.isNotBlank() },
            rememberMe = rememberMe,
            lockOnLaunch = lockOnLaunch,
            preferredThemeMode = themeMode.name,
            preferredAccentPalette = accentPalette.name,
            preferredCornerDensity = cornerDensity.name,
            preferredLanguage = preferredLanguage.name,
            onboardingCompleted = true,
            recentTracks = recents
          )
        }
      }
      val latestCfg = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
      syncPushNotificationRegistration(latestCfg)
      refreshCatalog(favoriteGenres, preferredLanguage)
      notifyUser("Stüdyo kurulumu tamamlandı, hoş geldin!")
    }
  }

  fun skipOnboardingToMain() {
    launchSafe {
      val uid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      var resolvedDisplayName = "Vizyon Dinleyicisi"
      var resolvedGenres = listOf("Türkçe Pop", "Anadolu Rock")
      var resolvedLang = AppLanguage.TURKISH
      var latestCfg: AppAppearanceConfig? = null

      profileBootstrapMutex.withLock {
        val fbUser = Firebase.auth.currentUser
        val localProfile = runCatching { appearancePrefs.localProfileFlow.first() }.getOrNull()
        val config = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
        val recentTracks = appearancePrefs.currentRecentTracks()
        val remoteProfile =
          if (!uid.isNullOrBlank()) firestoreRepo.fetchUserProfileOnce(uid).getOrNull() else null
        val profile =
          remoteProfile ?: (userProfileState.value as? UiState.Success)?.data ?: localProfile

        val displayName =
          profile?.displayName?.takeIf { it.isNotBlank() && it != "Vizyon Dinleyicisi" }
            ?: fbUser?.displayName?.takeIf { it.isNotBlank() }
            ?: "Vizyon Dinleyicisi"
        val handle =
          profile?.handle?.takeIf { it.isNotBlank() && it != "@vizyon" }
            ?: "@${displayName.lowercase(java.util.Locale.ROOT).replace(Regex("[^a-z0-9_]"), "").take(18).ifBlank { "vizyon" }}"
        val bio = profile?.bio.orEmpty()
        val genres = profile?.favoriteGenres.orEmpty().ifEmpty { config?.favoriteGenres.orEmpty() }.ifEmpty { listOf("Türkçe Pop", "Anadolu Rock") }
        val lang = AppLanguage.entries.firstOrNull { it.name == profile?.preferredLanguage } ?: config?.preferredLanguage ?: AppLanguage.TURKISH
        val theme = AppThemeMode.entries.firstOrNull { it.name == profile?.preferredThemeMode } ?: config?.themeMode ?: AppThemeMode.NIGHT_AMOLED
        val accent = AccentPalette.entries.firstOrNull { it.name == profile?.preferredAccentPalette } ?: config?.accentPalette ?: AccentPalette.VIZYON_BLUE
        val corner = CornerDensity.entries.firstOrNull { it.name == profile?.preferredCornerDensity } ?: config?.cornerDensity ?: CornerDensity.BALANCED
        val storyTheme = StoryCardTheme.entries.firstOrNull { it.name == profile?.defaultStoryTheme } ?: config?.defaultStoryTheme ?: StoryCardTheme.NEON_WAVE
        val chatPrivacy = ChatPrivacy.entries.firstOrNull { it.name == profile?.chatPrivacy } ?: config?.chatPrivacy ?: ChatPrivacy.PUBLIC
        val avatarUrl =
          remoteProfile?.photoUrl?.takeIf { it.isNotBlank() }
            ?: config?.cloudAvatarDataUrl?.takeIf { it.isNotBlank() }
            ?: fbUser?.photoUrl?.toString().orEmpty()

        resolvedDisplayName = displayName
        resolvedGenres = genres
        resolvedLang = lang

        appearancePrefs.completeOnboarding(
          displayName = displayName,
          handle = handle,
          bio = bio,
          favoriteGenres = genres,
          ageVerified = true,
          preferredLanguage = lang,
          themeMode = theme,
          shareActivity = profile?.shareActivity ?: true,
          accentPalette = accent,
          cornerDensity = corner,
          defaultStoryTheme = storyTheme,
          chatPrivacy = chatPrivacy,
          rememberMe = profile?.rememberMe ?: true,
          lockOnLaunch = profile?.lockOnLaunch ?: false,
          requireFollowApproval = profile?.requireFollowApproval ?: false
        )
        if (remoteProfile != null) {
          appearancePrefs.restoreFromCloudUserProfile(remoteProfile)
        }
        if (!uid.isNullOrBlank()) {
          val (passHash, passSalt) = appearancePrefs.currentVaultPasscodePair()
          val cachedToken = appContext?.let { NotificationDispatchGuard.getCachedFcmToken(it) }.orEmpty()
          val pushEnabled =
            (config?.notificationsEnabled ?: true) && (config?.backgroundNotifServiceEnabled ?: true)
          firestoreRepo.ensureUserProfileExists(
            uid = uid,
            displayName = displayName,
            photoUrl = avatarUrl,
            handle = handle,
            bio = bio,
            favoriteGenres = genres,
            shareActivity = profile?.shareActivity ?: true,
            requireFollowApproval = profile?.requireFollowApproval ?: false,
            chatPrivacy = chatPrivacy,
            defaultStoryTheme = storyTheme,
            securityPasscodeHash = remoteProfile?.securityPasscodeHash?.ifBlank { passHash } ?: passHash,
            securityPasscodeSalt = remoteProfile?.securityPasscodeSalt?.ifBlank { passSalt } ?: passSalt,
            rememberMe = profile?.rememberMe ?: true,
            lockOnLaunch = profile?.lockOnLaunch ?: false,
            preferredThemeMode = theme.name,
            preferredAccentPalette = accent.name,
            preferredCornerDensity = corner.name,
            preferredLanguage = lang.name,
            onboardingCompleted = true,
            recentTracks = remoteProfile?.recentTracks?.ifEmpty { recentTracks } ?: recentTracks,
            fcmToken = if (pushEnabled) cachedToken else "",
            fcmPushEnabled = pushEnabled
          )
        }
        latestCfg = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
      }

      syncPushNotificationRegistration(latestCfg)
      if (!uid.isNullOrBlank()) {
        launchSafe { mergeLocalAndCloudLibraries(uid) }
      }
      refreshCatalog(resolvedGenres, resolvedLang)
      notifyUser("Hoş geldin $resolvedDisplayName! Kurulum atlandı ve stüdyon açıldı.")
    }
  }

  fun unlockVault(passcode: String) {
    viewModelScope.launch {
      val localOk = appearancePrefs.verifyLocalPasscode(passcode)
      val cloudProfile = (userProfileState.value as? UiState.Success)?.data
      val cloudOk =
        if (cloudProfile != null && cloudProfile.securityPasscodeHash.isNotBlank()) {
          com.example.security.PasscodeSecurityHelper.verifyPasscode(
            passcode,
            cloudProfile.securityPasscodeHash,
            cloudProfile.securityPasscodeSalt
          )
        } else true

      if (localOk && cloudOk) {
        _isVaultLocked.value = false
        _vaultUnlockError.value = null
      } else {
        _vaultUnlockError.value = "Güvenlik şifresi hatalı. Lütfen tekrar dene."
      }
    }
  }

  fun updateVaultPasscode(
    newPasscode: String,
    rememberMe: Boolean,
    lockOnLaunch: Boolean
  ) {
    if (_isVaultLocked.value) {
      notifyUser("Kasa kilitliyken güvenlik şifresi değiştirilemez.")
      return
    }
    viewModelScope.launch {
      val ok = appearancePrefs.updateVaultPasscode(newPasscode, rememberMe, lockOnLaunch)
      if (!ok) {
        notifyUser("Güvenlik şifresi en az 4 karakter olmalıdır.")
        return@launch
      }
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        val (hash, salt) = appearancePrefs.currentVaultPasscodePair()
        firestoreRepo.updateCloudBackupFields(
          uid,
          mapOf(
            "securityPasscodeHash" to hash,
            "securityPasscodeSalt" to salt,
            "rememberMe" to rememberMe,
            "lockOnLaunch" to lockOnLaunch
          )
        )
      }
      notifyUser("Stüdyo güvenlik şifren güncellendi ve buluta yedeklendi.")
    }
  }

  fun updateVaultSettings(rememberMe: Boolean, lockOnLaunch: Boolean) {
    if (_isVaultLocked.value) {
      notifyUser("Önce güvenlik kilidini açmalısın.")
      return
    }
    viewModelScope.launch {
      appearancePrefs.updateVaultSettings(rememberMe, lockOnLaunch)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo.updateCloudBackupFields(
          uid,
          mapOf("rememberMe" to rememberMe, "lockOnLaunch" to lockOnLaunch)
        )
      }
    }
  }

  fun syncCloudBackupNow() {
    val uid = currentUserId
    if (uid.isNullOrBlank()) {
      notifyUser("Bulut yedekleme için Google hesabınla oturum açmalısın.")
      return
    }
    viewModelScope.launch {
      val cfg = appearanceState.value
      val profile =
        (userProfileState.value as? UiState.Success)?.data
          ?: runCatching { appearancePrefs.localProfileFlow.first() }.getOrNull()
          ?: UserProfile()
      val (passHash, passSalt) = appearancePrefs.currentVaultPasscodePair()
      val recents = appearancePrefs.currentRecentTracks()
      val avatar = cfg.cloudAvatarDataUrl.ifBlank { profile.photoUrl }

      firestoreRepo.updateUserProfile(
        userId = uid,
        displayName = profile.displayName,
        handle = profile.handle,
        bio = profile.bio,
        shareActivity = cfg.shareListeningActivity,
        requireFollowApproval = cfg.requireFollowApproval,
        favoriteGenres = cfg.favoriteGenres,
        photoUrl = avatar.takeIf { it.isNotBlank() },
        chatPrivacy = cfg.chatPrivacy,
        defaultStoryTheme = cfg.defaultStoryTheme,
        securityPasscodeHash = passHash.takeIf { it.isNotBlank() },
        securityPasscodeSalt = passSalt.takeIf { it.isNotBlank() },
        rememberMe = cfg.rememberMe,
        lockOnLaunch = cfg.lockOnLaunch,
        preferredThemeMode = cfg.themeMode.name,
        preferredAccentPalette = cfg.accentPalette.name,
        preferredCornerDensity = cfg.cornerDensity.name,
        preferredLanguage = cfg.preferredLanguage.name,
        onboardingCompleted = true,
        recentTracks = recents
      ).onSuccess {
        notifyUser("Tüm profil, fotoğraf, tema ve son şarkı verilerin buluta yedeklendi!")
      }.onFailure {
        notifyUser(it.localizedMessage ?: "Bulut yedeklemesi başarısız")
      }
    }
  }

  fun deleteAccount(
    bypassFreshnessPreCheck: Boolean = false,
    onReauthRequired: () -> Unit = {},
    onCompleted: () -> Unit = {}
  ) {
    if (_isVaultLocked.value) {
      notifyUser("Önce güvenlik kilidini doğrulamalısın.")
      return
    }
    if (_isDeletingAccount.value) return
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank() && !bypassFreshnessPreCheck) {
        val fbUser = Firebase.auth.currentUser
        if (fbUser != null && !isRecentLoginFresh(fbUser)) {
          notifyUser("Güvenlik duvarı: Hesabı silmeden önce Google hesabınla yeniden doğrulama yapmalısın.")
          onReauthRequired()
          return@launch
        }
      }
      _isDeletingAccount.value = true
      try {
        appContext?.let { ctx ->
          VizyonNotificationHelper.cancelAllSystemNotifications(ctx)
          if (!uid.isNullOrBlank()) {
            VizyonFcmTokenSync.clearTokenOnSignOutOrDelete(ctx, uid)
            VizyonChatHideHelper.clearAllForUser(ctx, uid)
          }
          VizyonChatHideHelper.clearAllForUser(ctx, "guest")
        }
        playerManager.resetAllForAccountDeletion()
        trackChangesSinceLastAd = 0
        _pendingInterstitialRequest.value = null
        VizyonAdMobManager.destroyAllAds()
        if (!uid.isNullOrBlank()) {
          val res = withTimeoutOrNull(4500L) {
            firestoreRepo.deleteAllUserDataAndAccount(uid)
          } ?: Result.success(Unit)
          val err = res.exceptionOrNull()
          if (err is FirebaseAuthRecentLoginRequiredException) {
            _isDeletingAccount.value = false
            notifyUser("Güvenlik doğrulaması için lütfen Google hesabınla yeniden oturum aç.")
            onReauthRequired()
            return@launch
          }
          if (res.isFailure) {
            _isDeletingAccount.value = false
            notifyUser(err?.localizedMessage ?: "Hesap silinemedi. Lütfen tekrar dene.")
            return@launch
          }
        }
        _activeChatPeer.value = null
        _inspectedFollowUserId.value = null
        _activeInAppBubble.value = null
        _pendingDeepLink.value = null
        _optimisticSentFollowKeys.value = emptySet()
        _optimisticWithdrawnFollowKeys.value = emptySet()
        _optimisticRemovedFollowerIds.value = emptySet()
        _optimisticUnfollowedIds.value = emptySet()
        localLibraryDao.clearAllUserData()
        appearancePrefs.resetAllForAccountDeletion()
        notifyUser("Hesabın, tüm ikili sohbetlerin ve sosyal izlerin kalıcı olarak silindi.")
        onCompleted()
      } finally {
        _isDeletingAccount.value = false
      }
    }
  }

  private suspend fun buildPersonalizedGenrePreferences(
    settingsGenres: List<String> = appearanceState.value.favoriteGenres,
    preferredLanguage: AppLanguage = appearanceState.value.preferredLanguage
  ): List<String> {
    val resolvedSettingsGenres =
      settingsGenres.ifEmpty {
        runCatching { appearancePrefs.configFlow.first().favoriteGenres }.getOrDefault(emptyList())
      }
    val allowGlobal = HybridMusicRepository.allowsGlobalCatalog(resolvedSettingsGenres, preferredLanguage)
    val allowedCategoryLabels =
      MusicCategory.entries
        .filter { allowGlobal || it.group != MusicCategoryGroup.GLOBAL }
        .map { it.label }
        .toSet()
    val historyRows = runCatching { localLibraryDao.getTopPlaybackHistory(60) }.getOrDefault(emptyList())
    val historyScoreByGenre = mutableMapOf<String, Int>()
    historyRows.forEach { entry ->
      val tag = entry.categoryTag.trim()
      if (tag.isNotBlank() && tag in allowedCategoryLabels) {
        historyScoreByGenre[tag] = (historyScoreByGenre[tag] ?: 0) + entry.playCount.coerceAtLeast(1)
      }
    }
    val rankedHistoryGenres =
      historyScoreByGenre.entries
        .sortedByDescending { it.value }
        .map { it.key }
    return (resolvedSettingsGenres + rankedHistoryGenres).distinct().take(8)
  }

  fun refreshCatalog(
    preferredGenres: List<String> = appearanceState.value.favoriteGenres,
    preferredLanguage: AppLanguage = appearanceState.value.preferredLanguage,
    isAutoRefresh: Boolean = false,
    skipIfAlreadyLoaded: Boolean = false
  ) {
    val requestKey = preferredGenres to preferredLanguage
    if (skipIfAlreadyLoaded &&
      lastCatalogRequestKey == requestKey &&
      (catalogJob?.isActive == true || _catalogState.value is UiState.Success)
    ) {
      return
    }
    lastCatalogRequestKey = requestKey
    catalogJob?.cancel()
    catalogJob = viewModelScope.launch {
      if (isAutoRefresh) {
        _isAutoRefreshingCatalog.value = true
      } else if (_catalogState.value !is UiState.Success) {
        _catalogState.value = UiState.Loading
      }
      try {
        catalogSeedCounter += 1L
        val launchSeed = System.currentTimeMillis() + catalogSeedCounter * 7919L
        val resolvedLang =
          runCatching { appearancePrefs.configFlow.first().preferredLanguage }.getOrDefault(preferredLanguage)
        val effectiveLang =
          if (preferredLanguage != appearanceState.value.preferredLanguage) preferredLanguage else resolvedLang
        val personalizedGenres = buildPersonalizedGenrePreferences(preferredGenres, effectiveLang)
        val (tracks, artists, status) =
          hybridMusicRepo.loadHomeCatalog(personalizedGenres, effectiveLang, showcaseSeed = launchSeed)
        _catalogState.value = UiState.Success(HomeCatalogData(tracks, artists, status))
        appearancePrefs.updateLastCatalogRefreshMs(System.currentTimeMillis())
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (!isAutoRefresh) {
          _catalogState.value = UiState.Error(e.localizedMessage ?: "Katalog yüklenemedi")
        }
      } finally {
        if (catalogJob == coroutineContext[Job]) {
          _isAutoRefreshingCatalog.value = false
        }
      }
    }
  }

  fun checkAndAutoRefreshDiscover() {
    val lastRefresh = appearanceState.value.lastCatalogRefreshMs
    if (lastRefresh > 0L && System.currentTimeMillis() - lastRefresh >= DISCOVER_AUTO_REFRESH_INTERVAL_MS) {
      refreshCatalog(isAutoRefresh = true)
    }
  }

  fun onSearchQueryChanged(rawQuery: String) {
    autocompleteJob?.cancel()
    val clean = rawQuery.trim()
    if (clean.length < 2) {
      _searchSuggestionsState.value = emptyList()
      return
    }
    val instant = hybridMusicRepo.instantSearchSuggestions(clean)
    _searchSuggestionsState.value = instant
    autocompleteJob =
      viewModelScope.launch {
        delay(280L)
        val country = appearanceState.value.preferredLanguage.itunesCountry
        val live = hybridMusicRepo.fetchLiveSearchSuggestions(clean, country)
        val merged =
          (instant + live)
            .distinctBy { it.text.lowercase(java.util.Locale.ROOT) }
            .take(8)
        _searchSuggestionsState.value = merged
      }
  }

  fun search(query: String) {
    autocompleteJob?.cancel()
    searchJob?.cancel()
    _searchSuggestionsState.value = emptyList()
    val clean = query.trim()
    if (clean.isEmpty()) {
      _searchState.value = UiState.Success(SearchResultData())
      return
    }
    searchJob =
      viewModelScope.launch {
        _searchState.value = UiState.Loading
        try {
          val country = appearanceState.value.preferredLanguage.itunesCountry
          val (tracks, artists) = hybridMusicRepo.searchUnified(clean, country)
          _searchState.value = UiState.Success(SearchResultData(clean, tracks, artists))
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          _searchState.value = UiState.Error(e.localizedMessage ?: "Arama başarısız")
        }
      }
  }

  fun playTrack(
    track: MusicTrack,
    queue: List<MusicTrack> = listOf(track),
    openFullscreen: Boolean = true,
    bypassAdGate: Boolean = false
  ) {
    pausedForStoryOverlay = false
    if (!bypassAdGate) {
      trackChangesSinceLastAd += 1
      if (trackChangesSinceLastAd >= 5 && !isVaultLocked.value) {
        if (adReadyChecker()) {
          trackChangesSinceLastAd = 0
          playerManager.pauseForBackground()
          _pendingInterstitialRequest.value =
            PendingInterstitialPlayback(
              track = track,
              queue = queue,
              openFullscreen = openFullscreen
            )
          return
        } else {
          appContext?.let { VizyonAdMobManager.preloadInterstitial(it) }
        }
      } else if (!adReadyChecker()) {
        appContext?.let { VizyonAdMobManager.preloadInterstitial(it) }
      }
    }
    resolveVideoJob?.cancel()
    autoFallbackAttemptsPerTrack[track.trackId] = 0
    val excluded = excludedVideoIdsPerTrack[track.trackId]?.toSet().orEmpty()
    val initialTrack =
      if (track.youtubeVideoId.isNotBlank() && track.youtubeVideoId in excluded) {
        track.copy(youtubeVideoId = "")
      } else {
        track
      }
    playerManager.prepareLoading(initialTrack, queue)
    if (openFullscreen) {
      _openNowPlayingNonce.value += 1
    }
    viewModelScope.launch {
      val updatedRecent = appearancePrefs.recordRecentTrack(initialTrack)
      recordTrackInLocalHistory(initialTrack)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        val cfg = appearanceState.value
        val profile = (userProfileState.value as? UiState.Success)?.data
        val shareAllowed = cfg.shareListeningActivity && (profile?.shareActivity ?: true)
        if (shareAllowed) {
          syncLiveListeningIfEligible(uid, initialTrack, updatedRecent)
        }
      }
    }
    resolveVideoJob =
      viewModelScope.launch {
        when (
          val result =
            hybridMusicRepo.resolveYouTubeVideoForTrack(
              track = initialTrack,
              excludedVideoIds = excluded
            )
        ) {
          is VideoResolutionResult.Success -> {
            playerManager.onVideoResolved(result.track, queue)
            val updatedRecent = appearancePrefs.recordRecentTrack(result.track)
            recordTrackInLocalHistory(result.track, countNewPlay = false)
            val uid = currentUserId
            if (!uid.isNullOrBlank()) {
              val cfg = appearanceState.value
              val profile = (userProfileState.value as? UiState.Success)?.data
              val shareAllowed = cfg.shareListeningActivity && (profile?.shareActivity ?: true)
              if (shareAllowed) {
                syncLiveListeningIfEligible(uid, result.track, updatedRecent)
              }
            }
          }
          is VideoResolutionResult.MissingApiKey -> {
            playerManager.onVideoResolutionFailed(
              "YouTube Data API v3 anahtarı tanımlı değil. Lütfen YOUTUBE_API_KEY ekleyin."
            )
          }
          is VideoResolutionResult.NotFound -> {
            playerManager.onVideoResolutionFailed(result.reason)
          }
        }
      }
  }

  fun onInterstitialAdCompleted(
    pending: PendingInterstitialPlayback? = _pendingInterstitialRequest.value
  ) {
    _pendingInterstitialRequest.value = null
    if (pending != null) {
      playTrack(
        track = pending.track,
        queue = pending.queue,
        openFullscreen = pending.openFullscreen,
        bypassAdGate = true
      )
    }
  }

  fun retryCurrentTrackVideo() {
    val current = playbackState.value.currentTrack ?: return
    val activeVid = playbackState.value.activeVideoId.takeIf { it.isNotBlank() }
    val trackExcluded = excludedVideoIdsPerTrack.getOrPut(current.trackId) { mutableSetOf() }
    if (activeVid != null) trackExcluded.add(activeVid)
    if (current.youtubeVideoId.isNotBlank()) trackExcluded.add(current.youtubeVideoId)
    val excludedSnapshot = trackExcluded.toSet()

    resolveVideoJob?.cancel()
    val clearedTrack = current.copy(youtubeVideoId = "")
    playerManager.prepareLoading(clearedTrack, playbackState.value.queue)
    resolveVideoJob =
      viewModelScope.launch {
        when (
          val result =
            hybridMusicRepo.resolveYouTubeVideoForTrack(
              track = clearedTrack,
              forceRefresh = true,
              excludedVideoIds = excludedSnapshot
            )
        ) {
          is VideoResolutionResult.Success -> {
            playerManager.onVideoResolved(result.track, playbackState.value.queue)
            appearancePrefs.recordRecentTrack(result.track)
          }
          is VideoResolutionResult.MissingApiKey ->
            playerManager.onVideoResolutionFailed("YOUTUBE_API_KEY tanımlı değil.")
          is VideoResolutionResult.NotFound ->
            playerManager.onVideoResolutionFailed(result.reason)
        }
      }
  }

  fun attachYouTubeWebView(webView: WebView?) = playerManager.attachWebView(webView)
  fun onYouTubeIFrameReady(videoId: String) = playerManager.onIFrameReady(videoId)
  fun onYouTubeIFrameStateChanged(stateCode: Int) = playerManager.onIFrameStateChanged(stateCode)
  fun onYouTubeIFrameProgress(currentSec: Double, durationSec: Double) =
    playerManager.onIFrameProgress(currentSec, durationSec)

  fun onYouTubeIFrameError(code: Int) {
    val current = playbackState.value.currentTrack
    val retryableCodes = setOf(100, 101, 150, 152, 153)
    if (current != null && code in retryableCodes) {
      val attempts = autoFallbackAttemptsPerTrack.getOrDefault(current.trackId, 0)
      if (attempts < 2) {
        autoFallbackAttemptsPerTrack[current.trackId] = attempts + 1
        retryCurrentTrackVideo()
        return
      }
    }
    resolveVideoJob?.cancel()
    playerManager.onIFrameError(code)
  }

  fun onYouTubeIFrameLoadFailure(reason: String) = playerManager.onIFrameLoadFailure(reason)

  fun pauseForBackground() {
    _isAppInForeground.value = false
    playerManager.pauseForBackground()
  }

  fun pauseForStoryOverlay() {
    if (playerManager.pauseForOverlay()) {
      pausedForStoryOverlay = true
    }
  }

  fun resumeAfterStoryOverlay() {
    if (pausedForStoryOverlay) {
      pausedForStoryOverlay = false
      playerManager.resumeFromOverlay()
    }
  }

  fun clearStoryOverlayPauseFlag() {
    pausedForStoryOverlay = false
  }

  fun onHostResumed() {
    _isAppInForeground.value = true
    playerManager.onHostResumed()
    checkAndAutoRefreshDiscover()
    appContext?.let { ctx ->
      FcmWorkerWakeHelper.initContext(ctx)
    }
    val now = System.currentTimeMillis()
    val inQuotaCooldown = isInQuotaCooldown(now)
    if (!inQuotaCooldown) {
      syncPushNotificationRegistration()
      if (appearanceState.value.notificationsEnabled && appearanceState.value.backgroundNotifServiceEnabled) {
        FcmWorkerWakeHelper.pingWakeAsync()
      }
    }
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      flushPendingNotificationReplies(uid)
      val notifListenerAlreadyActive = notificationsState.value is UiState.Success
      if (!inQuotaCooldown && !notifListenerAlreadyActive && now - lastResumeNotifFetchAtMs >= 120_000L) {
        lastResumeNotifFetchAtMs = now
        launchSafe {
          val latest = firestoreRepo.fetchLatestNotificationsOnce(uid, fromServerOnly = true)
          if (latest.isNotEmpty()) {
            processIncomingNotifications(latest)
          }
        }
      }
    }
  }

  private fun flushPendingNotificationReplies(uid: String) {
    val ctx = appContext ?: return
    val pending = NotificationDispatchGuard.getPendingNotificationReplies(ctx, uid)
    if (pending.isEmpty()) return
    if (pendingReplyFlushJob?.isActive == true) return
    pendingReplyFlushJob = launchSafe {
      val me = (userProfileState.value as? UiState.Success)?.data
      val cachedMe = NotificationDispatchGuard.getCachedUserIdentity(ctx, uid)
      val myName =
        me?.displayName?.takeIf { it.isNotBlank() }
          ?: cachedMe?.displayName?.takeIf { it.isNotBlank() }
          ?: Firebase.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
          ?: "Vizyon Dinleyicisi"
      val myHandle =
        me?.handle?.takeIf { it.isNotBlank() }
          ?: cachedMe?.handle?.takeIf { it.isNotBlank() }
          ?: "@vizyon"
      val myAvatar = resolvedCurrentUserAvatar().ifBlank { cachedMe?.avatarUrl.orEmpty() }

      var sentCount = 0
      for (item in pending) {
        if (!isActive) break
        val cachedPeer = NotificationDispatchGuard.getCachedPeerIdentity(ctx, item.peerId)
        val peerProfile =
          ((publicListenersState.value as? UiState.Success)?.data.orEmpty())
            .firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == item.peerId }
            ?: PublicProfile(
              id = item.peerId,
              userId = item.peerId,
              displayName = cachedPeer?.displayName ?: item.peerName,
              handle = cachedPeer?.handle ?: "@vizyon",
              photoUrl = cachedPeer?.avatarUrl.orEmpty()
            )
        val res =
          firestoreRepo.sendDirectMessage(
            senderId = uid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            peer = peerProfile,
            text = item.replyText,
            messageId = item.id
          )
        if (res.isSuccess) {
          sentCount++
          NotificationDispatchGuard.removePendingNotificationReply(ctx, uid, item.id)
          VizyonChatHideHelper.unhideChatThread(ctx, uid, item.peerId)
          _chatHideTrigger.value = System.currentTimeMillis()
          if (item.notificationId.isNotBlank()) {
            runCatching { firestoreRepo.markNotificationRead(uid, item.notificationId) }
          }
          runCatching {
            firestoreRepo.sendNotification(
              recipientUserId = item.peerId,
              senderId = uid,
              senderName = myName,
              senderHandle = myHandle,
              senderAvatarUrl = myAvatar,
              type = NotificationType.MESSAGE,
              message = item.replyText.take(120),
              targetType = "CHAT",
              targetId = uid
            )
          }
        } else {
          val err = res.exceptionOrNull()
          if (isFirestoreQuotaExceeded(err)) {
            lastQuotaExhaustedAtMs = System.currentTimeMillis()
            break
          }
          if (err is FirebaseFirestoreException &&
            (err.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
              err.code == FirebaseFirestoreException.Code.INVALID_ARGUMENT)
          ) {
            NotificationDispatchGuard.removePendingNotificationReply(ctx, uid, item.id)
          }
        }
      }
      if (sentCount > 0) {
        notifyUser(
          if (sentCount == 1) "Bekleyen bildirim yanıtın gönderildi ✓✓"
          else "$sentCount bekleyen bildirim yanıtın gönderildi ✓✓"
        )
      }
    }
  }

  fun presentInAppBubbleIfAllowed(notification: UserNotification) {
    if (!_isAppInForeground.value || _isVaultLocked.value) return
    val type = NotificationType.fromRaw(notification.type)
    val openPeerId =
      _activeChatPeer.value?.let {
        val raw = it.userId.ifBlank { it.id }
        if (raw.isBlank()) null else sanitizeFirestoreId(raw)
      }
    val senderSafeId = if (notification.senderId.isNotBlank()) sanitizeFirestoreId(notification.senderId) else ""
    if ((type == NotificationType.MESSAGE || type == NotificationType.VOICE_MESSAGE) &&
      openPeerId != null &&
      openPeerId == senderSafeId
    ) {
      // User is already inside the direct chat sheet with this sender; skip top pill bubble
      return
    }
    _activeInAppBubble.value = notification
  }

  fun dismissInAppBubble() {
    _activeInAppBubble.value = null
  }
  fun pauseWhenMinimized() = playerManager.pauseWhenMinimized()
  fun togglePlayPause() = playerManager.togglePlayPause()
  fun seekTo(ms: Long) = playerManager.seekTo(ms)
  fun skipNext() = playerManager.skipNext()
  fun skipPrevious() = playerManager.skipPrevious()
  fun toggleShuffle() = playerManager.toggleShuffle()
  fun cycleRepeat() = playerManager.cycleRepeatMode()

  fun addToQueue(track: MusicTrack) {
    playerManager.addToQueue(track)
    notifyUser("${track.title} sıraya eklendi")
  }

  fun dismissPlaybackMessage() = playerManager.dismissMessage()

  fun stopAndDismissPlayer() {
    resolveVideoJob?.cancel()
    playerManager.stopAndClear()
  }

  fun toggleFavorite(track: MusicTrack) {
    val safeId = sanitizeFirestoreId(track.trackId)
    val currentFavs = (favoritesState.value as? UiState.Success)?.data.orEmpty()
    val isFav = currentFavs.any { it.trackId == safeId || it.id == safeId }
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .toggleFavorite(uid, track, isFav)
          .onSuccess { notifyUser(if (isFav) "Favorilerden çıkarıldı" else "Favorilere eklendi") }
          .onFailure { notifyUser(it.localizedMessage ?: "İşlem başarısız") }
      } else {
        if (isFav) {
          localLibraryDao.deleteFavorite(safeId)
          notifyUser("Favorilerden çıkarıldı")
        } else {
          localLibraryDao.upsertFavorite(
            LocalFavoriteEntity(
              trackId = safeId,
              title = track.title,
              artistId = sanitizeFirestoreId(track.artistId),
              artistName = track.artistName,
              albumName = track.albumName,
              artworkUrl = track.artworkUrl,
              youtubeVideoId = track.youtubeVideoId,
              durationMs = track.durationMs,
              source = track.source.name
            )
          )
          notifyUser("Favorilere eklendi")
        }
      }
    }
  }

  fun loadLyricsForTrack(track: MusicTrack? = playbackState.value.currentTrack, forceRefresh: Boolean = false) {
    val target = track ?: return
    if (!forceRefresh && lastLyricsTrackId == target.trackId && _lyricsState.value is UiState.Success) {
      return
    }
    lastLyricsTrackId = target.trackId
    viewModelScope.launch {
      _lyricsState.value = UiState.Loading
      try {
        val lyrics = hybridMusicRepo.fetchLyrics(target)
        if (lastLyricsTrackId == target.trackId) {
          _lyricsState.value = UiState.Success(lyrics)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (lastLyricsTrackId == target.trackId) {
          _lyricsState.value = UiState.Error(e.localizedMessage ?: "Şarkı sözleri alınamadı")
        }
      }
    }
  }

  fun createPlaylist(
    title: String,
    description: String,
    accentHex: String,
    coverStyle: PlaylistCoverStyle,
    sharedPublic: Boolean
  ) {
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .createPlaylist(uid, title, description, accentHex, coverStyle, sharedPublic)
          .onSuccess { notifyUser("Çalma listesi oluşturuldu") }
          .onFailure { notifyUser(it.localizedMessage ?: "Çalma listesi oluşturulamadı") }
      } else {
        val plId = sanitizeFirestoreId("pl_${UUID.randomUUID().toString().take(12)}")
        localLibraryDao.upsertPlaylist(
          LocalPlaylistEntity(
            id = plId,
            title = title.trim().ifBlank { "Yeni Çalma Listem" },
            description = description.trim(),
            accentColorHex = accentHex,
            coverStyle = coverStyle.name,
            sharedPublic = sharedPublic,
            trackCount = 0L
          )
        )
        notifyUser("Çalma listesi oluşturuldu")
      }
    }
  }

  fun selectPlaylist(playlistId: String?) {
    _selectedPlaylistId.value = playlistId
  }

  fun addTrackToPlaylist(playlistId: String, track: MusicTrack) {
    val safeTrackId = sanitizeFirestoreId(track.trackId)
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .addTrackToPlaylist(uid, playlistId, track)
          .onSuccess { notifyUser("Parça çalma listesine eklendi") }
          .onFailure { notifyUser(it.localizedMessage ?: "Eklenemedi") }
      } else {
        localLibraryDao.upsertPlaylistTrack(
          LocalPlaylistTrackEntity(
            playlistId = playlistId,
            trackId = safeTrackId,
            title = track.title,
            artistId = sanitizeFirestoreId(track.artistId),
            artistName = track.artistName,
            albumName = track.albumName,
            artworkUrl = track.artworkUrl,
            youtubeVideoId = track.youtubeVideoId,
            durationMs = track.durationMs,
            source = track.source.name
          )
        )
        val count = localLibraryDao.countPlaylistTracks(playlistId)
        localLibraryDao.updatePlaylistCount(playlistId, count)
        notifyUser("Parça çalma listesine eklendi")
      }
    }
  }

  fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
    val safeTrackId = sanitizeFirestoreId(trackId)
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .removeTrackFromPlaylist(uid, playlistId, safeTrackId)
          .onSuccess { notifyUser("Parça listeden çıkarıldı") }
          .onFailure { notifyUser(it.localizedMessage ?: "Çıkarılamadı") }
      } else {
        localLibraryDao.deletePlaylistTrack(playlistId, safeTrackId)
        val count = localLibraryDao.countPlaylistTracks(playlistId)
        localLibraryDao.updatePlaylistCount(playlistId, count)
        notifyUser("Parça listeden çıkarıldı")
      }
    }
  }

  fun deletePlaylist(playlistId: String) {
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .deletePlaylist(uid, playlistId)
          .onSuccess {
            if (_selectedPlaylistId.value == playlistId) _selectedPlaylistId.value = null
            notifyUser("Çalma listesi silindi")
          }
          .onFailure { notifyUser(it.localizedMessage ?: "Silinemedi") }
      } else {
        localLibraryDao.deleteTracksForPlaylist(playlistId)
        localLibraryDao.deletePlaylist(playlistId)
        if (_selectedPlaylistId.value == playlistId) _selectedPlaylistId.value = null
        notifyUser("Çalma listesi silindi")
      }
    }
  }

  fun openArtistProfile(artistId: String, fallbackName: String, fallbackImage: String) {
    val safeId = sanitizeFirestoreId(artistId)
    _selectedArtistId.value = safeId
    _artistDetailState.value = UiState.Loading
    viewModelScope.launch {
      try {
        val (detail, tracks) = hybridMusicRepo.fetchArtistDetail(safeId, fallbackName, fallbackImage)
        _artistDetailState.value = UiState.Success(ArtistDetailData(detail, tracks))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _artistDetailState.value = UiState.Error(e.localizedMessage ?: "Sanatçı profili yüklenemedi")
      }
    }
  }

  fun closeArtistProfile() {
    _selectedArtistId.value = null
    _artistDetailState.value = null
  }

  fun toggleFollowArtist(artist: ArtistSummary) {
    val safeId = sanitizeFirestoreId(artist.artistId)
    val followed = (followedArtistsState.value as? UiState.Success)?.data.orEmpty()
    val isFollowing = followed.any { it.artistId == safeId || it.id == safeId }
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .toggleFollowArtist(uid, artist, isFollowing)
          .onSuccess {
            notifyUser(if (isFollowing) "${artist.name} takipten çıkarıldı" else "${artist.name} takip ediliyor")
          }
          .onFailure { notifyUser(it.localizedMessage ?: "İşlem başarısız") }
      } else {
        if (isFollowing) {
          localLibraryDao.deleteFollowedArtist(safeId)
          notifyUser("${artist.name} takipten çıkarıldı")
        } else {
          localLibraryDao.upsertFollowedArtist(
            LocalFollowedArtistEntity(
              artistId = safeId,
              name = artist.name,
              imageUrl = artist.imageUrl,
              genresJoined = artist.genres.joinToString("|"),
              source = artist.source.name
            )
          )
          notifyUser("${artist.name} takip ediliyor")
        }
      }
    }
  }

  fun postFanMessage(artistId: String, message: String, tag: FanPostTag) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    val authorName = profile?.displayName ?: "Vizyon Dinleyicisi"
    val authorHandle = profile?.handle ?: "@vizyon"
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .postArtistFanMessage(uid, artistId, authorName, authorHandle, message, tag)
          .onSuccess { notifyUser("Sanatçı duvarına gönderildi") }
          .onFailure { notifyUser(it.localizedMessage ?: "Gönderilemedi") }
      } else {
        localLibraryDao.insertFanPost(
          LocalFanPostEntity(
            id = sanitizeFirestoreId("post_${UUID.randomUUID().toString().take(12)}"),
            artistId = sanitizeFirestoreId(artistId),
            authorName = authorName,
            authorHandle = authorHandle,
            message = message.trim().take(280),
            tag = tag.name,
            cheersCount = 0L
          )
        )
        notifyUser("Sanatçı duvarına gönderildi")
      }
    }
  }

  fun cheerFanPost(artistId: String, post: ArtistFanPost) {
    viewModelScope.launch {
      if (!currentUserId.isNullOrBlank()) {
        firestoreRepo.cheerArtistFanPost(artistId, post.id, post.cheersCount)
      } else {
        localLibraryDao.incrementFanPostCheer(post.id)
      }
    }
  }

  private fun currentBlockedIdSet(): Set<String> =
    (blockedUsersState.value as? UiState.Success)?.data
      ?.mapNotNull { b -> b.blockedUserId.ifBlank { b.id }.takeIf { it.isNotBlank() }?.let(::sanitizeFirestoreId) }
      ?.toSet()
      .orEmpty()

  fun isUserBlocked(userId: String): Boolean {
    if (userId.isBlank()) return false
    return sanitizeFirestoreId(userId) in currentBlockedIdSet()
  }

  fun hasPendingFollowRequestTo(targetUserId: String): Boolean {
    if (targetUserId.isBlank()) return false
    val key = "follow_${sanitizeFirestoreId(targetUserId)}::PENDING"
    return key in outgoingRequestKeysState.value
  }

  fun hasPendingMessageRequestTo(targetUserId: String): Boolean {
    if (targetUserId.isBlank()) return false
    val key = "message_${sanitizeFirestoreId(targetUserId)}::PENDING"
    return key in outgoingRequestKeysState.value
  }

  fun toggleFollowListener(target: PublicProfile) {
    val rawTargetId = target.userId.ifBlank { target.id }
    if (rawTargetId.isBlank()) {
      notifyUser("Geçersiz kullanıcı profili.")
      return
    }
    val targetId = sanitizeFirestoreId(rawTargetId)
    if (targetId == currentUserId || targetId == "local") {
      notifyUser("Kendini takip edemezsin.")
      return
    }
    if (targetId in currentBlockedIdSet()) {
      notifyUser("Engellediğin bir kullanıcıyı takip edemezsin.")
      return
    }
    val following = (followingState.value as? UiState.Success)?.data.orEmpty()
    val isFollowing = following.any { it.targetUserId == targetId || it.id == targetId }
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()

    val uid = currentUserId
    if (uid.isNullOrBlank()) {
      viewModelScope.launch {
        if (isFollowing) {
          localLibraryDao.deleteFollowing(targetId)
          notifyUser("${target.displayName} takipten çıkarıldı")
        } else {
          localLibraryDao.upsertFollowing(
            LocalFollowingEntity(
              targetUserId = targetId,
              displayName = target.displayName.ifBlank { "Dinleyici" },
              handle = target.handle.ifBlank { "@vizyon" },
              photoUrl = target.photoUrl
            )
          )
          notifyUser("${target.displayName} takip edildi")
        }
      }
      return
    }

    if (!isFollowing && hasPendingFollowRequestTo(targetId)) {
      val actionKey = "withdraw_$targetId"
      if (!inFlightFollowActionIds.add(actionKey)) return
      val pendingKey = "follow_${targetId}::PENDING"
      _optimisticSentFollowKeys.value = _optimisticSentFollowKeys.value - pendingKey
      _optimisticWithdrawnFollowKeys.value = _optimisticWithdrawnFollowKeys.value + pendingKey
      viewModelScope.launch {
        try {
          firestoreRepo.withdrawFollowRequest(
            requesterId = uid,
            recipientId = targetId
          ).onSuccess {
            notifyUser("${target.displayName.ifBlank { "Kullanıcı" }} için takip isteği geri alındı.")
          }.onFailure {
            _optimisticWithdrawnFollowKeys.value = _optimisticWithdrawnFollowKeys.value - pendingKey
            notifyUser(it.localizedMessage ?: "Takip isteği geri alınamadı.")
          }
        } finally {
          inFlightFollowActionIds.remove(actionKey)
        }
      }
      return
    }

    if (!isFollowing && target.requireFollowApproval) {
      val actionKey = "send_$targetId"
      if (!inFlightFollowActionIds.add(actionKey)) return
      val pendingKey = "follow_${targetId}::PENDING"
      _optimisticWithdrawnFollowKeys.value = _optimisticWithdrawnFollowKeys.value - pendingKey
      _optimisticSentFollowKeys.value = _optimisticSentFollowKeys.value + pendingKey
      viewModelScope.launch {
        try {
          firestoreRepo.sendFollowRequest(
            requesterId = uid,
            requesterName = myName,
            requesterHandle = myHandle,
            requesterAvatarUrl = myAvatar,
            recipientId = targetId
          ).onSuccess {
            notifyUser("${target.displayName} kullanıcısına takip isteği gönderildi.")
            firestoreRepo.sendNotification(
              recipientUserId = targetId,
              senderId = uid,
              senderName = myName,
              senderHandle = myHandle,
              senderAvatarUrl = myAvatar,
              type = NotificationType.FOLLOW_REQUEST,
              message = "Sana takip isteği gönderdi.",
              targetType = "REQUESTS",
              targetId = uid
            )
          }.onFailure {
            _optimisticSentFollowKeys.value = _optimisticSentFollowKeys.value - pendingKey
            notifyUser(it.localizedMessage ?: "Takip isteği gönderilemedi.")
          }
        } finally {
          inFlightFollowActionIds.remove(actionKey)
        }
      }
      return
    }

    val followKey = "toggle_$targetId"
    if (!inFlightFollowActionIds.add(followKey)) return
    if (isFollowing) {
      _optimisticUnfollowedIds.value = _optimisticUnfollowedIds.value + targetId
    } else {
      _optimisticUnfollowedIds.value = _optimisticUnfollowedIds.value - targetId
    }
    viewModelScope.launch {
      try {
        firestoreRepo
          .toggleFollowListener(
            userId = uid,
            followerName = myName,
            followerHandle = myHandle,
            followerAvatarUrl = myAvatar,
            target = target,
            currentlyFollowing = isFollowing
          )
          .onSuccess {
            notifyUser(if (isFollowing) "${target.displayName} takipten çıkarıldı" else "${target.displayName} takip edildi")
            if (!isFollowing) {
              firestoreRepo.sendNotification(
                recipientUserId = targetId,
                senderId = uid,
                senderName = myName,
                senderHandle = myHandle,
                senderAvatarUrl = myAvatar,
                type = NotificationType.FOLLOW,
                message = "Seni takip etmeye başladı!",
                targetType = "PROFILE",
                targetId = uid
              )
            }
          }
          .onFailure {
            if (isFollowing) {
              _optimisticUnfollowedIds.value = _optimisticUnfollowedIds.value - targetId
            }
            notifyUser(it.localizedMessage ?: "İşlem başarısız")
          }
      } finally {
        inFlightFollowActionIds.remove(followKey)
      }
    }
  }

  fun removeFollower(
    targetUserId: String,
    displayName: String = ""
  ) {
    if (targetUserId.isBlank()) return
    val safeTargetId = sanitizeFirestoreId(targetUserId)
    val uid = currentUserId
    if (safeTargetId.isBlank() || safeTargetId == uid || safeTargetId == "local") return
    val actionKey = "remove_follower_$safeTargetId"
    if (!inFlightFollowActionIds.add(actionKey)) return
    val label = displayName.ifBlank { "Kullanıcı" }
    _optimisticRemovedFollowerIds.value = _optimisticRemovedFollowerIds.value + safeTargetId
    if (uid.isNullOrBlank()) {
      inFlightFollowActionIds.remove(actionKey)
      notifyUser("$label takipten çıkarıldı.")
      return
    }
    viewModelScope.launch {
      try {
        firestoreRepo.removeFollower(userId = uid, followerUserId = safeTargetId)
          .onSuccess {
            notifyUser("$label takipten çıkarıldı.")
          }
          .onFailure {
            _optimisticRemovedFollowerIds.value = _optimisticRemovedFollowerIds.value - safeTargetId
            notifyUser(it.localizedMessage ?: "Takipçi çıkarılamadı.")
          }
      } finally {
        inFlightFollowActionIds.remove(actionKey)
      }
    }
  }

  fun unfollowUserById(
    targetUserId: String,
    displayName: String = ""
  ) {
    if (targetUserId.isBlank()) return
    val safeTargetId = sanitizeFirestoreId(targetUserId)
    if (safeTargetId.isBlank() || safeTargetId == currentUserId || safeTargetId == "local") return
    val listeners = (publicListenersState.value as? UiState.Success)?.data.orEmpty()
    val followingList = (followingState.value as? UiState.Success)?.data.orEmpty()
    val existingProfile =
      listeners.firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == safeTargetId }
    val existingConn =
      followingList.firstOrNull { sanitizeFirestoreId(it.targetUserId.ifBlank { it.id }) == safeTargetId }
    val profile =
      existingProfile
        ?: PublicProfile(
          id = safeTargetId,
          userId = safeTargetId,
          displayName = existingConn?.displayName?.ifBlank { displayName } ?: displayName.ifBlank { "Dinleyici" },
          handle = existingConn?.handle.orEmpty(),
          photoUrl = existingConn?.photoUrl.orEmpty()
        )
    toggleFollowListener(profile)
  }

  fun blockUser(
    targetUserId: String,
    targetName: String,
    targetHandle: String,
    targetAvatarUrl: String = ""
  ) {
    if (targetUserId.isBlank()) return
    val safeTarget = sanitizeFirestoreId(targetUserId)
    val uid = currentUserId
    if (safeTarget == uid || safeTarget == "local") {
      notifyUser("Kendini engelleyemezsin.")
      return
    }
    val openPeerId = _activeChatPeer.value?.let {
      val raw = it.userId.ifBlank { it.id }
      if (raw.isBlank()) null else sanitizeFirestoreId(raw)
    }
    if (openPeerId == safeTarget) {
      _activeChatPeer.value = null
    }
    appContext?.let { ctx ->
      val uidKey = uid ?: "guest"
      NotificationDispatchGuard.setBlockedUserIds(ctx, uidKey, currentBlockedIdSet() + safeTarget)
      VizyonNotificationHelper.cancelNotificationsForSender(ctx, safeTarget)
    }
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo.blockUser(
          userId = uid,
          targetUserId = safeTarget,
          targetName = targetName,
          targetHandle = targetHandle,
          targetAvatarUrl = targetAvatarUrl
        ).onSuccess {
          val following = (followingState.value as? UiState.Success)?.data.orEmpty()
          if (following.any { it.targetUserId == safeTarget || it.id == safeTarget }) {
            val stub = PublicProfile(id = safeTarget, userId = safeTarget, displayName = targetName, handle = targetHandle)
            firestoreRepo.toggleFollowListener(
              userId = uid,
              followerName = "",
              followerHandle = "",
              followerAvatarUrl = "",
              target = stub,
              currentlyFollowing = true
            )
          }
          notifyUser("${targetName.ifBlank { "Kullanıcı" }} engellendi.")
        }.onFailure {
          notifyUser(it.localizedMessage ?: "Engelleme işlemi başarısız")
        }
      } else {
        localLibraryDao.upsertBlockedUser(
          LocalBlockedUserEntity(
            blockedUserId = safeTarget,
            displayName = targetName.ifBlank { "Dinleyici" },
            handle = targetHandle.ifBlank { "@vizyon" },
            photoUrl = targetAvatarUrl
          )
        )
        localLibraryDao.deleteFollowing(safeTarget)
        notifyUser("${targetName.ifBlank { "Kullanıcı" }} engellendi.")
      }
    }
  }

  fun unblockUser(blockedUserId: String) {
    if (blockedUserId.isBlank()) return
    val safeTarget = sanitizeFirestoreId(blockedUserId)
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo.unblockUser(uid, safeTarget)
          .onSuccess { notifyUser("Kullanıcı engeli kaldırıldı.") }
          .onFailure { notifyUser(it.localizedMessage ?: "Engel kaldırılamadı") }
      } else {
        localLibraryDao.deleteBlockedUser(safeTarget)
        notifyUser("Kullanıcı engeli kaldırıldı.")
      }
    }
  }

  fun reportUser(
    targetUserId: String,
    targetType: String = "USER",
    targetId: String = targetUserId,
    reason: ReportReason,
    details: String = ""
  ) {
    if (targetUserId.isBlank()) return
    val safeTargetUser = sanitizeFirestoreId(targetUserId)
    val uid = currentUserId
    if (safeTargetUser == uid) {
      notifyUser("Kendi hesabını şikayet edemezsin.")
      return
    }
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo.submitUserReport(
          reporterId = uid,
          targetUserId = safeTargetUser,
          targetType = targetType,
          targetId = targetId,
          reason = reason,
          details = details
        ).onSuccess {
          notifyUser("Şikayetin incelemeye alındı. Teşekkür ederiz.")
        }.onFailure {
          notifyUser(it.localizedMessage ?: "Şikayet gönderilemedi")
        }
      } else {
        notifyUser("Şikayetin kaydedildi (${reason.label}).")
      }
    }
  }

  fun sendMessageRequest(
    peer: PublicProfile,
    previewText: String,
    messageType: DirectMessageType = DirectMessageType.TEXT,
    stickerId: String = "",
    audioBase64: String = "",
    audioDurationMs: Long = 0L
  ) {
    val rawPeerId = peer.userId.ifBlank { peer.id }
    if (rawPeerId.isBlank()) return
    val safePeerId = sanitizeFirestoreId(rawPeerId)
    val uid = currentUserId
    if (safePeerId == uid || safePeerId == "local") {
      notifyUser("Kendine mesaj isteği gönderemezsin.")
      return
    }
    if (safePeerId in currentBlockedIdSet()) {
      notifyUser("Engellenen kullanıcıya mesaj isteği gönderilemez.")
      return
    }
    if (uid.isNullOrBlank()) {
      notifyUser("Mesaj isteği göndermek için Google hesabınla oturum açmalısın.")
      return
    }
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    viewModelScope.launch {
      StudioSoundEngine.playMessageSendChime(appContext)
      firestoreRepo.sendMessageRequest(
        requesterId = uid,
        requesterName = myName,
        requesterHandle = myHandle,
        requesterAvatarUrl = myAvatar,
        recipientId = safePeerId,
        previewText = previewText,
        messageType = messageType,
        stickerId = stickerId,
        audioBase64 = audioBase64,
        audioDurationMs = audioDurationMs
      ).onSuccess {
        notifyUser("${peer.displayName} kullanıcısına mesaj isteği gönderildi!")
        launchSafe {
          firestoreRepo.sendNotification(
            recipientUserId = safePeerId,
            senderId = uid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            type = NotificationType.MESSAGE_REQUEST,
            message =
              when (messageType) {
                DirectMessageType.VOICE -> "Sana sesli mesaj isteği gönderdi."
                DirectMessageType.STICKER -> previewText.trim().ifBlank { "Sana bir çıkartma isteği gönderdi." }.take(120)
                else -> previewText.trim().ifBlank { "Sana mesaj isteği gönderdi." }.take(120)
              },
            targetType = "REQUESTS",
            targetId = uid
          ).onFailure { err ->
            Log.w(TAG, "MessageRequest notification write failed for peer=$safePeerId", err)
          }
        }
      }.onFailure {
        notifyUser(it.localizedMessage ?: "Mesaj isteği gönderilemedi.")
      }
    }
  }

  fun respondToFollowRequest(request: FollowRequest, accept: Boolean) {
    val uid = currentUserId ?: return
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    viewModelScope.launch {
      firestoreRepo.respondToFollowRequest(
        recipientId = uid,
        request = request,
        accept = accept,
        recipientName = myName,
        recipientHandle = myHandle,
        recipientAvatarUrl = myAvatar
      ).onSuccess {
        if (accept) {
          val reqUid = sanitizeFirestoreId(request.requesterId.ifBlank { request.id })
          if (reqUid.isNotBlank() && reqUid != uid) {
            firestoreRepo.sendNotification(
              recipientUserId = reqUid,
              senderId = uid,
              senderName = myName,
              senderHandle = myHandle,
              senderAvatarUrl = myAvatar,
              type = NotificationType.FOLLOW,
              message = "Takip isteğini kabul etti!",
              targetType = "PROFILE",
              targetId = uid
            )
          }
        }
        notifyUser(
          if (accept) "${request.requesterName} takip isteği kabul edildi."
          else "${request.requesterName} takip isteği reddedildi."
        )
      }.onFailure {
        notifyUser(it.localizedMessage ?: "İstek yanıtlanamadı.")
      }
    }
  }

  fun followBackFromRequest(request: FollowRequest) {
    val rawId = request.requesterId.ifBlank { request.id }
    val targetUid = sanitizeFirestoreId(rawId)
    if (targetUid.isBlank() || targetUid == currentUserId || targetUid == "local") return
    val listeners = (publicListenersState.value as? UiState.Success)?.data.orEmpty()
    val existing = listeners.firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == targetUid }
    if (existing != null) {
      toggleFollowListener(existing)
    } else {
      viewModelScope.launch {
        val fetched = firestoreRepo.fetchPublicProfileOnce(targetUid).getOrNull()
        val profile =
          fetched?.copy(userId = fetched.userId.ifBlank { targetUid })
            ?: PublicProfile(
              id = targetUid,
              userId = targetUid,
              displayName = request.requesterName.ifBlank { "Vizyon Dinleyicisi" },
              handle = request.requesterHandle.ifBlank { "@vizyon" },
              photoUrl = request.requesterAvatarUrl
            )
        toggleFollowListener(profile)
      }
    }
  }

  fun respondToMessageRequest(
    request: MessageRequest,
    accept: Boolean,
    openChatOnAccept: Boolean = true
  ) {
    val uid = currentUserId ?: return
    val reqUid = sanitizeFirestoreId(request.requesterId.ifBlank { request.id })
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    viewModelScope.launch {
      firestoreRepo.respondToMessageRequest(
        recipientId = uid,
        request = request,
        accept = accept,
        recipientName = myName,
        recipientHandle = myHandle,
        recipientAvatarUrl = myAvatar
      ).onSuccess { createdChatId ->
        if (accept) {
          notifyUser("${request.requesterName} mesaj isteği kabul edildi.")
          if (openChatOnAccept && !createdChatId.isNullOrBlank()) {
            if (reqUid.isNotBlank()) {
              _activeChatPeer.value = PublicProfile(
                id = reqUid,
                userId = reqUid,
                displayName = request.requesterName.ifBlank { "Dinleyici" },
                handle = request.requesterHandle.ifBlank { "@vizyon" },
                photoUrl = request.requesterAvatarUrl
              )
            }
          }
        } else {
          notifyUser("Mesaj isteği reddedildi.")
        }
      }.onFailure {
        notifyUser(it.localizedMessage ?: "Mesaj isteği yanıtlanamadı.")
      }
    }
  }

  fun inspectFollowLists(userId: String, initialTab: Int = 0) {
    if (userId.isBlank()) return
    _inspectedFollowInitialTab.value = initialTab.coerceIn(0, 2)
    _inspectedFollowUserId.value = sanitizeFirestoreId(userId)
  }

  fun closeInspectFollowLists() {
    _inspectedFollowUserId.value = null
    _inspectedFollowInitialTab.value = 0
  }

  fun openListenerProfileById(userId: String) {
    if (userId.isBlank()) return
    val cleanId = sanitizeFirestoreId(userId)
    if (cleanId in currentBlockedIdSet()) {
      notifyUser("Bu kullanıcı engellendiği için profili açılamıyor.")
      return
    }
    _pendingDeepLink.value = NotificationDeepLinkTarget.OpenListenerProfile(cleanId)
  }

  fun openDirectChat(peer: PublicProfile) {
    val rawPeerId = peer.userId.ifBlank { peer.id }
    if (rawPeerId.isBlank()) return
    val safePeerId = sanitizeFirestoreId(rawPeerId)
    if (safePeerId == currentUserId || safePeerId == "local") {
      notifyUser("Kendine mesaj gönderemezsin.")
      return
    }
    if (safePeerId in currentBlockedIdSet()) {
      notifyUser("Engellediğin kullanıcıyla sohbet açılamaz.")
      return
    }
    _chatErrorBanner.value = null
    _activeChatPeer.value = peer
    markActiveChatRead(safePeerId)
  }

  fun openDirectChatById(userId: String) {
    if (userId.isBlank()) return
    val safeId = sanitizeFirestoreId(userId)
    if (safeId == currentUserId || safeId == "local") return
    if (safeId in currentBlockedIdSet()) {
      notifyUser("Engellediğin kullanıcıyla sohbet açılamaz.")
      return
    }
    val listeners = (publicListenersState.value as? UiState.Success)?.data.orEmpty()
    val found =
      listeners.firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == safeId }
        ?: (directChatsState.value as? UiState.Success)?.data
          ?.firstOrNull { safeId in it.participantIds }
          ?.let { thread ->
            PublicProfile(
              id = safeId,
              userId = safeId,
              displayName = thread.peerName(currentUserId ?: "local"),
              handle = thread.peerHandle(currentUserId ?: "local"),
              photoUrl = thread.peerAvatar(currentUserId ?: "local")
            )
          }
        ?: PublicProfile(id = safeId, userId = safeId, displayName = "Dinleyici", handle = "@vizyon")
    _chatErrorBanner.value = null
    _activeChatPeer.value = found
    markActiveChatRead(safeId)
  }

  fun closeDirectChat() {
    _chatErrorBanner.value = null
    _activeChatPeer.value = null
  }

  fun dismissChatErrorBanner() {
    _chatErrorBanner.value = null
  }

  private fun handleChatMessageSendFailure(
    payload: RetryableDirectMessagePayload,
    error: Throwable?,
    fallbackMsg: String
  ) {
    if (isFirestoreQuotaExceeded(error)) {
      lastQuotaExhaustedAtMs = System.currentTimeMillis()
    }
    val friendly = friendlyFirestoreErrorMessage(error, fallbackMsg)
    retryablePayloads[payload.messageId] = payload
    _pendingSendingMessageIds.value = _pendingSendingMessageIds.value - payload.messageId
    _failedMessageErrors.value = _failedMessageErrors.value + (payload.messageId to friendly)
    _chatErrorBanner.value = friendly
    notifyUser(friendly)
  }

  private fun handleChatMessageSendSuccess(
    activeUid: String,
    myName: String,
    myHandle: String,
    myAvatar: String,
    payload: RetryableDirectMessagePayload
  ) {
    _pendingSendingMessageIds.value = _pendingSendingMessageIds.value - payload.messageId
    _failedMessageErrors.value = _failedMessageErrors.value - payload.messageId
    retryablePayloads.remove(payload.messageId)
    _chatErrorBanner.value = null
    val peerId = sanitizeFirestoreId(payload.peer.userId.ifBlank { payload.peer.id })
    launchSafe {
      if (payload.markPeerNotificationsRead) {
        markUnreadNotificationsFromPeerRead(peerId, payload.peer.displayName)
      }
      if (!isInQuotaCooldown()) {
        firestoreRepo.sendNotification(
          recipientUserId = peerId,
          senderId = activeUid,
          senderName = myName,
          senderHandle = myHandle,
          senderAvatarUrl = myAvatar,
          type = payload.notificationType,
          trackId = payload.trackIdForNotif,
          trackTitle = payload.trackTitleForNotif,
          message = payload.notificationMessage,
          targetType = "CHAT",
          targetId = activeUid
        ).onFailure { err ->
          if (isFirestoreQuotaExceeded(err)) {
            lastQuotaExhaustedAtMs = System.currentTimeMillis()
          }
          Log.w(TAG, "DM notification write failed for peer=$peerId", err)
        }
      }
    }
  }

  fun retryFailedMessage(messageId: String) {
    val payload = retryablePayloads[messageId] ?: return
    val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
    if (activeUid.isNullOrBlank()) {
      _chatErrorBanner.value = "Tekrar göndermek için Google oturumunun açık olması gerekir."
      return
    }
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()

    _failedMessageErrors.value = _failedMessageErrors.value - messageId
    _chatErrorBanner.value = null
    _pendingSendingMessageIds.value = _pendingSendingMessageIds.value + messageId

    viewModelScope.launch {
      firestoreRepo.sendDirectMessage(
        senderId = activeUid,
        senderName = myName,
        senderHandle = myHandle,
        senderAvatarUrl = myAvatar,
        peer = payload.peer,
        text = payload.text,
        attachedTrack = payload.attachedTrack,
        messageType = payload.messageType,
        audioBase64 = payload.audioBase64,
        audioDurationMs = payload.audioDurationMs,
        stickerId = payload.stickerId,
        storyId = payload.storyId,
        storyOwnerId = payload.storyOwnerId,
        storyOwnerName = payload.storyOwnerName,
        storyTheme = payload.storyTheme,
        storyNote = payload.storyNote,
        messageId = messageId
      ).onSuccess {
        handleChatMessageSendSuccess(activeUid, myName, myHandle, myAvatar, payload)
      }.onFailure { err ->
        handleChatMessageSendFailure(payload, err, "Mesaj tekrar gönderilemedi.")
      }
    }
  }

  private fun isConnectedWithPeer(peerId: String): Boolean {
    val followingIds = (followingState.value as? UiState.Success)?.data?.map { it.targetUserId }.orEmpty()
    val followerIds = (followersState.value as? UiState.Success)?.data?.map { it.targetUserId }.orEmpty()
    return peerId in followingIds || peerId in followerIds
  }

  fun sendStickerMessage(stickerId: String) {
    val peer = _activeChatPeer.value ?: return
    val rawPeerId = peer.userId.ifBlank { peer.id }
    if (rawPeerId.isBlank()) return
    val peerId = sanitizeFirestoreId(rawPeerId)
    if (peerId in currentBlockedIdSet() || isBlockedByActivePeerState.value) {
      notifyUser("Engellenen kullanıcıya çıkartma gönderilemez.")
      return
    }
    val sticker = StickerCatalog.find(stickerId) ?: return
    if (ChatPrivacy.fromRaw(peer.chatPrivacy) == ChatPrivacy.FOLLOWERS_ONLY && !isConnectedWithPeer(peerId)) {
      sendMessageRequest(
        peer = peer,
        previewText = "${sticker.emoji} ${sticker.title}",
        messageType = DirectMessageType.STICKER,
        stickerId = sticker.id
      )
      return
    }

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val selfUid = currentUserId ?: "local"
    val chatId = buildDirectChatId(selfUid, peerId)
    val msgId = generateChronologicalMessageId()

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        val optimisticMsg =
          DirectChatMessage(
            id = msgId,
            chatId = chatId,
            participantIds = listOf(activeUid, peerId).sorted(),
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = "[Çıkartma]",
            messageType = DirectMessageType.STICKER.name,
            stickerId = sticker.id,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
          )
        val retryPayload = RetryableDirectMessagePayload(
          messageId = msgId,
          peer = peer,
          text = "[Çıkartma]",
          messageType = DirectMessageType.STICKER,
          stickerId = sticker.id,
          notificationType = NotificationType.MESSAGE,
          notificationMessage = "Sana bir çıkartma gönderdi: ${sticker.emoji} ${sticker.title}"
        )
        _failedMessageErrors.value = _failedMessageErrors.value - msgId
        _chatErrorBanner.value = null
        _pendingSendingMessageIds.value = _pendingSendingMessageIds.value + msgId
        _optimisticChatMessages.value = _optimisticChatMessages.value + optimisticMsg
        StudioSoundEngine.playMessageSendChime(appContext)
        firestoreRepo.sendDirectMessage(
          senderId = activeUid,
          senderName = myName,
          senderHandle = myHandle,
          senderAvatarUrl = myAvatar,
          peer = peer,
          text = "[Çıkartma]",
          messageType = DirectMessageType.STICKER,
          stickerId = sticker.id,
          messageId = msgId
        ).onSuccess {
          handleChatMessageSendSuccess(activeUid, myName, myHandle, myAvatar, retryPayload)
        }.onFailure { err ->
          handleChatMessageSendFailure(retryPayload, err, "Çıkartma gönderilemedi.")
        }
      } else {
        notifyUser("Google oturumu kapalı: Mesaj yalnızca bu cihazda taslak olarak kaydedildi.")
        StudioSoundEngine.playMessageSendChime(appContext)
        localLibraryDao.insertDirectMessage(
          LocalDirectMessageEntity(
            id = msgId,
            chatId = chatId,
            peerId = peerId,
            peerName = peer.displayName.ifBlank { "Dinleyici" },
            peerHandle = peer.handle.ifBlank { "@vizyon" },
            peerAvatarUrl = peer.photoUrl,
            senderId = "local",
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = "[Çıkartma]",
            messageType = DirectMessageType.STICKER.name,
            stickerId = sticker.id
          )
        )
        markUnreadNotificationsFromPeerRead(peerId, peer.displayName)
      }
    }
  }

  fun sendStoryReply(story: MusicStoryItem, replyText: String) {
    val cleanText = replyText.trim().take(400)
    if (cleanText.isBlank()) return
    val authorId = sanitizeFirestoreId(story.userId)
    if (authorId.isBlank()) return
    val selfUid = currentUserId ?: "local"
    if (authorId == selfUid) {
      notifyUser("Kendi hikayene yanıt gönderemezsin.")
      return
    }
    if (authorId in currentBlockedIdSet()) {
      notifyUser("Engellenen kullanıcıya yanıt gönderilemez.")
      return
    }
    val authorPeer = PublicProfile(
      userId = authorId,
      id = authorId,
      displayName = story.userName.ifBlank { "Vizyon Dinleyicisi" },
      handle = story.userHandle.ifBlank { "@vizyon" },
      photoUrl = story.userAvatarUrl,
      chatPrivacy = "PUBLIC"
    )
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val chatId = buildDirectChatId(selfUid, authorId)
    val msgId = generateChronologicalMessageId()

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, authorId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        if (firestoreRepo.isBlockedByPeer(activeUid, authorId, preferCacheOnly = true)) {
          notifyUser("Bu kişi tarafından engellendiniz.")
          return@launch
        }
        val optimisticMsg = DirectChatMessage(
          id = msgId,
          chatId = chatId,
          participantIds = listOf(activeUid, authorId).sorted(),
          senderId = activeUid,
          senderName = myName,
          senderHandle = myHandle,
          senderAvatarUrl = myAvatar,
          text = cleanText,
          messageType = DirectMessageType.STORY_REPLY.name,
          storyId = story.id,
          storyOwnerId = story.userId,
          storyOwnerName = story.userName,
          storyTheme = story.cardTheme,
          storyNote = story.note,
          trackId = story.trackId,
          trackTitle = story.trackTitle,
          artistName = story.artistName,
          albumArtUrl = story.albumArtUrl,
          youtubeVideoId = story.youtubeVideoId,
          source = story.source,
          createdAt = Timestamp.now(),
          updatedAt = Timestamp.now()
        )
        val retryPayload = RetryableDirectMessagePayload(
          messageId = msgId,
          peer = authorPeer,
          text = cleanText,
          attachedTrack = story.toMusicTrack(),
          messageType = DirectMessageType.STORY_REPLY,
          storyId = story.id,
          storyOwnerId = story.userId,
          storyOwnerName = story.userName,
          storyTheme = story.cardTheme,
          storyNote = story.note,
          notificationType = NotificationType.MESSAGE,
          notificationMessage = "Hikayene yanıt verdi: ${cleanText.take(100)}",
          trackIdForNotif = story.trackId,
          trackTitleForNotif = story.trackTitle,
          markPeerNotificationsRead = false
        )
        _failedMessageErrors.value = _failedMessageErrors.value - msgId
        _chatErrorBanner.value = null
        _pendingSendingMessageIds.value = _pendingSendingMessageIds.value + msgId
        _optimisticChatMessages.value = _optimisticChatMessages.value + optimisticMsg
        StudioSoundEngine.playMessageSendChime(appContext)
        firestoreRepo.sendDirectMessage(
          senderId = activeUid,
          senderName = myName,
          senderHandle = myHandle,
          senderAvatarUrl = myAvatar,
          peer = authorPeer,
          text = cleanText,
          attachedTrack = story.toMusicTrack(),
          messageType = DirectMessageType.STORY_REPLY,
          storyId = story.id,
          storyOwnerId = story.userId,
          storyOwnerName = story.userName,
          storyTheme = story.cardTheme,
          storyNote = story.note,
          messageId = msgId
        ).onSuccess {
          handleChatMessageSendSuccess(activeUid, myName, myHandle, myAvatar, retryPayload)
        }.onFailure { err ->
          handleChatMessageSendFailure(retryPayload, err, "Hikaye yanıtı gönderilemedi.")
        }
      } else {
        notifyUser("Google oturumu kapalı: Hikaye yanıtı yalnızca bu cihazda taslak kaydedildi.")
        StudioSoundEngine.playMessageSendChime(appContext)
        localLibraryDao.insertDirectMessage(
          LocalDirectMessageEntity(
            id = msgId,
            chatId = chatId,
            peerId = authorId,
            peerName = story.userName.ifBlank { "Dinleyici" },
            peerHandle = story.userHandle.ifBlank { "@vizyon" },
            peerAvatarUrl = story.userAvatarUrl,
            senderId = "local",
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = DirectMessageType.STORY_REPLY.name,
            trackId = story.trackId,
            trackTitle = story.trackTitle,
            artistName = story.artistName,
            albumArtUrl = story.albumArtUrl,
            youtubeVideoId = story.youtubeVideoId,
            source = story.source,
            storyId = story.id,
            storyOwnerId = story.userId,
            storyOwnerName = story.userName,
            storyTheme = story.cardTheme,
            storyNote = story.note
          )
        )
      }
    }
  }

  fun toggleStoryLike(story: MusicStoryItem) {
    val safeId = sanitizeFirestoreId(story.id)
    if (safeId.isBlank()) return
    val currentSet = _likedStoryIdsInSession.value
    val wasLiked = safeId in currentSet
    _likedStoryIdsInSession.value = if (wasLiked) currentSet - safeId else currentSet + safeId

    val profile = (userProfileState.value as? UiState.Success)?.data
    val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
    val publicProfile = PublicProfile(
      userId = profile?.userId?.ifBlank { activeUid.orEmpty() } ?: activeUid.orEmpty(),
      displayName = profile?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi",
      handle = profile?.handle?.ifBlank { "@vizyon" } ?: "@vizyon",
      photoUrl = profile?.photoUrl?.ifBlank { resolvedCurrentUserAvatar() } ?: resolvedCurrentUserAvatar()
    )
    viewModelScope.launch {
      if (activeUid != null) {
        firestoreRepo.toggleStoryLike(story, publicProfile)
          .onSuccess { liked ->
            _likedStoryIdsInSession.value =
              if (liked) _likedStoryIdsInSession.value + safeId
              else _likedStoryIdsInSession.value - safeId
            notifyUser(if (liked) "Hikaye beğenildi ❤️" else "Hikaye beğenisi kaldırıldı")
          }
          .onFailure {
            _likedStoryIdsInSession.value =
              if (wasLiked) _likedStoryIdsInSession.value + safeId
              else _likedStoryIdsInSession.value - safeId
            notifyUser(it.localizedMessage ?: "İşlem başarısız")
          }
      } else {
        val nextCount = if (wasLiked) (story.likesCount - 1L).coerceAtLeast(0L) else story.likesCount + 1L
        localLibraryDao.updateLocalStoryLikesCount(safeId, nextCount)
        notifyUser(if (!wasLiked) "Hikaye beğenildi ❤️" else "Hikaye beğenisi kaldırıldı")
      }
    }
  }

  fun toggleMessageReaction(message: DirectChatMessage, emoji: String) {
    val chatId = message.chatId
    val messageId = message.id
    val cleanEmoji = emoji.trim().take(16)
    if (chatId.isBlank() || messageId.isBlank() || cleanEmoji.isBlank()) return
    val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
    val selfKey = activeUid ?: "local"
    val baseMap = _optimisticMessageReactions.value[messageId] ?: message.reactions
    val willAdd = baseMap[selfKey] != cleanEmoji
    val nextMap =
      baseMap.toMutableMap().apply {
        if (willAdd) put(selfKey, cleanEmoji) else remove(selfKey)
      }.toMap()
    _optimisticMessageReactions.value = _optimisticMessageReactions.value + (messageId to nextMap)

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()

    viewModelScope.launch {
      if (activeUid != null) {
        firestoreRepo.toggleMessageReaction(chatId, messageId, cleanEmoji)
          .onSuccess { added ->
            _optimisticMessageReactions.value = _optimisticMessageReactions.value - messageId
            if (added) {
              val peerRaw = _activeChatPeer.value?.let { it.userId.ifBlank { it.id } }.orEmpty()
              val candidateRecipient =
                message.senderId.takeIf { it.isNotBlank() && it != activeUid }
                  ?: message.participantIds.firstOrNull { it.isNotBlank() && it != activeUid }
                  ?: peerRaw
              val recipientUid = sanitizeFirestoreId(candidateRecipient)
              if (recipientUid.isNotBlank() && recipientUid != activeUid) {
                val msgPreview = when {
                  message.isStickerMessage -> "çıkartmaya"
                  message.isVoiceMessage -> "sesli mesaja"
                  message.trackTitle.isNotBlank() -> "\"${message.trackTitle.take(40)}\""
                  message.text.isNotBlank() -> "\"${message.text.trim().take(50)}\""
                  else -> "mesajına"
                }
                val notifText =
                  if (msgPreview == "mesajına" || msgPreview == "çıkartmaya" || msgPreview == "sesli mesaja") {
                    "$msgPreview $cleanEmoji tepkisi verdi"
                  } else {
                    "Mesajına $cleanEmoji tepkisi verdi: $msgPreview"
                  }
                firestoreRepo.sendNotification(
                  recipientUserId = recipientUid,
                  senderId = activeUid,
                  senderName = myName,
                  senderHandle = myHandle,
                  senderAvatarUrl = myAvatar,
                  type = NotificationType.MESSAGE,
                  trackId = message.trackId,
                  trackTitle = message.trackTitle,
                  message = notifText.take(240),
                  targetType = "CHAT",
                  targetId = activeUid
                ).onFailure { err ->
                  Log.w(TAG, "Reaction notification write failed for peer=$recipientUid", err)
                }
              }
            }
          }
          .onFailure {
            _optimisticMessageReactions.value = _optimisticMessageReactions.value - messageId
            notifyUser(it.localizedMessage ?: "Tepki eklenemedi")
          }
      } else {
        val encoded = nextMap.entries.joinToString(";") { "${it.key}:${it.value}" }
        localLibraryDao.updateLocalMessageReactions(messageId, encoded)
        _optimisticMessageReactions.value = _optimisticMessageReactions.value - messageId
      }
    }
  }

  private fun generateChronologicalMessageId(): String {
    val ts = System.currentTimeMillis().toString().padStart(14, '0')
    val suffix = UUID.randomUUID().toString().replace("-", "").take(6)
    return sanitizeFirestoreId("msg_${ts}_$suffix")
  }

  fun sendDirectMessage(text: String, attachedTrack: MusicTrack? = null) {
    val peer = _activeChatPeer.value ?: return
    val rawPeerId = peer.userId.ifBlank { peer.id }
    if (rawPeerId.isBlank()) return
    val peerId = sanitizeFirestoreId(rawPeerId)
    if (peerId in currentBlockedIdSet()) {
      notifyUser("Engellenen kullanıcıya mesaj gönderilemez.")
      return
    }
    if (isBlockedByActivePeerState.value) {
      notifyUser("Bu kişi tarafından engellendiniz.")
      return
    }
    val cleanText =
      text.trim().ifBlank {
        attachedTrack?.let { "♪ ${it.title} — ${it.artistName}" } ?: ""
      }.take(600)
    if (cleanText.isBlank()) {
      notifyUser("Mesaj yaz veya bir şarkı ekle.")
      return
    }

    if (ChatPrivacy.fromRaw(peer.chatPrivacy) == ChatPrivacy.FOLLOWERS_ONLY && !isConnectedWithPeer(peerId)) {
      sendMessageRequest(peer = peer, previewText = cleanText, messageType = DirectMessageType.TEXT)
      return
    }

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val selfUid = currentUserId ?: "local"
    val chatId = buildDirectChatId(selfUid, peerId)
    val msgId = generateChronologicalMessageId()

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        val optimisticMsg =
          DirectChatMessage(
            id = msgId,
            chatId = chatId,
            participantIds = listOf(activeUid, peerId).sorted(),
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = if (attachedTrack != null) DirectMessageType.TRACK.name else DirectMessageType.TEXT.name,
            trackId = attachedTrack?.trackId.orEmpty(),
            trackTitle = attachedTrack?.title.orEmpty(),
            artistName = attachedTrack?.artistName.orEmpty(),
            albumArtUrl = attachedTrack?.artworkUrl.orEmpty(),
            youtubeVideoId = attachedTrack?.youtubeVideoId.orEmpty(),
            source = attachedTrack?.source?.name.orEmpty(),
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
          )
        val retryPayload = RetryableDirectMessagePayload(
          messageId = msgId,
          peer = peer,
          text = cleanText,
          attachedTrack = attachedTrack,
          messageType = if (attachedTrack != null) DirectMessageType.TRACK else DirectMessageType.TEXT,
          notificationType = NotificationType.MESSAGE,
          notificationMessage = cleanText.take(120)
        )
        _failedMessageErrors.value = _failedMessageErrors.value - msgId
        _chatErrorBanner.value = null
        _pendingSendingMessageIds.value = _pendingSendingMessageIds.value + msgId
        _optimisticChatMessages.value = _optimisticChatMessages.value + optimisticMsg
        StudioSoundEngine.playMessageSendChime(appContext)
        firestoreRepo
          .sendDirectMessage(
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            peer = peer,
            text = cleanText,
            attachedTrack = attachedTrack,
            messageId = msgId
          )
          .onSuccess {
            handleChatMessageSendSuccess(activeUid, myName, myHandle, myAvatar, retryPayload)
          }
          .onFailure { err ->
            handleChatMessageSendFailure(retryPayload, err, "Mesaj gönderilemedi.")
          }
      } else {
        notifyUser("Google oturumu kapalı: Mesaj yalnızca bu cihazda taslak olarak kaydedildi.")
        StudioSoundEngine.playMessageSendChime(appContext)
        localLibraryDao.insertDirectMessage(
          LocalDirectMessageEntity(
            id = msgId,
            chatId = chatId,
            peerId = peerId,
            peerName = peer.displayName.ifBlank { "Dinleyici" },
            peerHandle = peer.handle.ifBlank { "@vizyon" },
            peerAvatarUrl = peer.photoUrl,
            senderId = "local",
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = if (attachedTrack != null) DirectMessageType.TRACK.name else DirectMessageType.TEXT.name,
            trackId = attachedTrack?.trackId.orEmpty(),
            trackTitle = attachedTrack?.title.orEmpty(),
            artistName = attachedTrack?.artistName.orEmpty(),
            albumArtUrl = attachedTrack?.artworkUrl.orEmpty(),
            youtubeVideoId = attachedTrack?.youtubeVideoId.orEmpty(),
            source = attachedTrack?.source?.name.orEmpty()
          )
        )
        markUnreadNotificationsFromPeerRead(peerId, peer.displayName)
      }
    }
  }

  fun sendTrackToPeer(peer: PublicProfile, track: MusicTrack, note: String = "") {
    val rawPeerId = peer.userId.ifBlank { peer.id }
    if (rawPeerId.isBlank()) return
    val peerId = sanitizeFirestoreId(rawPeerId)
    if (peerId == currentUserId || peerId == "local") {
      notifyUser("Kendine şarkı mesajı gönderemezsin.")
      return
    }
    if (peerId in currentBlockedIdSet()) {
      notifyUser("Engellenen kullanıcıya şarkı gönderilemez.")
      return
    }
    val activeRaw = _activeChatPeer.value?.let { it.userId.ifBlank { it.id } }.orEmpty()
    if (isBlockedByActivePeerState.value && sanitizeFirestoreId(activeRaw) == peerId) {
      notifyUser("Bu kişi tarafından engellendiniz.")
      return
    }
    val cleanText =
      note.trim().ifBlank { "♪ ${track.title} — ${track.artistName}" }.take(600)
    if (ChatPrivacy.fromRaw(peer.chatPrivacy) == ChatPrivacy.FOLLOWERS_ONLY && !isConnectedWithPeer(peerId)) {
      sendMessageRequest(
        peer = peer,
        previewText = "♪ ${track.title} • ${cleanText.take(120)}",
        messageType = DirectMessageType.TRACK
      )
      return
    }

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val selfUid = currentUserId ?: "local"
    val chatId = buildDirectChatId(selfUid, peerId)
    val msgId = generateChronologicalMessageId()

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        val optimisticMsg =
          DirectChatMessage(
            id = msgId,
            chatId = chatId,
            participantIds = listOf(activeUid, peerId).sorted(),
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = DirectMessageType.TRACK.name,
            trackId = track.trackId,
            trackTitle = track.title,
            artistName = track.artistName,
            albumArtUrl = track.artworkUrl,
            youtubeVideoId = track.youtubeVideoId,
            source = track.source.name,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
          )
        val retryPayload = RetryableDirectMessagePayload(
          messageId = msgId,
          peer = peer,
          text = cleanText,
          attachedTrack = track,
          messageType = DirectMessageType.TRACK,
          notificationType = NotificationType.MESSAGE,
          notificationMessage = cleanText.take(120),
          markPeerNotificationsRead = false
        )
        _failedMessageErrors.value = _failedMessageErrors.value - msgId
        _chatErrorBanner.value = null
        _pendingSendingMessageIds.value = _pendingSendingMessageIds.value + msgId
        _optimisticChatMessages.value = _optimisticChatMessages.value + optimisticMsg
        StudioSoundEngine.playMessageSendChime(appContext)
        firestoreRepo
          .sendDirectMessage(
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            peer = peer,
            text = cleanText,
            attachedTrack = track,
            messageType = DirectMessageType.TRACK,
            messageId = msgId
          )
          .onSuccess {
            handleChatMessageSendSuccess(activeUid, myName, myHandle, myAvatar, retryPayload)
            notifyUser("${peer.displayName} adlı dinleyiciye şarkı gönderildi!")
          }
          .onFailure { err ->
            handleChatMessageSendFailure(retryPayload, err, "Şarkı gönderilemedi.")
          }
      } else {
        StudioSoundEngine.playMessageSendChime(appContext)
        localLibraryDao.insertDirectMessage(
          LocalDirectMessageEntity(
            id = msgId,
            chatId = chatId,
            peerId = peerId,
            peerName = peer.displayName.ifBlank { "Dinleyici" },
            peerHandle = peer.handle.ifBlank { "@vizyon" },
            peerAvatarUrl = peer.photoUrl,
            senderId = "local",
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = DirectMessageType.TRACK.name,
            trackId = track.trackId,
            trackTitle = track.title,
            artistName = track.artistName,
            albumArtUrl = track.artworkUrl,
            youtubeVideoId = track.youtubeVideoId,
            source = track.source.name
          )
        )
        notifyUser("Google oturumu kapalı: Şarkı yalnızca bu cihazda taslak kaydedildi.")
      }
    }
  }

  fun sendVoiceDirectMessage(
    audioBase64: String,
    durationMs: Long,
    caption: String = ""
  ) {
    val peer = _activeChatPeer.value ?: return
    val rawPeerId = peer.userId.ifBlank { peer.id }
    if (rawPeerId.isBlank() || audioBase64.isBlank()) return
    val peerId = sanitizeFirestoreId(rawPeerId)
    if (peerId in currentBlockedIdSet()) {
      notifyUser("Engellenen kullanıcıya sesli mesaj gönderilemez.")
      return
    }
    if (isBlockedByActivePeerState.value) {
      notifyUser("Bu kişi tarafından engellendiniz.")
      return
    }
    if (ChatPrivacy.fromRaw(peer.chatPrivacy) == ChatPrivacy.FOLLOWERS_ONLY && !isConnectedWithPeer(peerId)) {
      sendMessageRequest(
        peer = peer,
        previewText = caption,
        messageType = DirectMessageType.VOICE,
        audioBase64 = audioBase64,
        audioDurationMs = durationMs
      )
      return
    }

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val secLabel = ((durationMs + 500L) / 1000L).coerceIn(1L, 30L).toString().padStart(2, '0')
    val cleanText = caption.trim().ifBlank { "🎤 Sesli mesaj (0:$secLabel)" }
    val selfUid = currentUserId ?: "local"
    val chatId = buildDirectChatId(selfUid, peerId)
    val msgId = generateChronologicalMessageId()

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        val optimisticVoice =
          DirectChatMessage(
            id = msgId,
            chatId = chatId,
            participantIds = listOf(activeUid, peerId).sorted(),
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = DirectMessageType.VOICE.name,
            audioBase64 = audioBase64,
            audioDurationMs = durationMs,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
          )
        val retryPayload = RetryableDirectMessagePayload(
          messageId = msgId,
          peer = peer,
          text = cleanText,
          messageType = DirectMessageType.VOICE,
          audioBase64 = audioBase64,
          audioDurationMs = durationMs,
          notificationType = NotificationType.VOICE_MESSAGE,
          notificationMessage = cleanText.take(120)
        )
        _failedMessageErrors.value = _failedMessageErrors.value - msgId
        _chatErrorBanner.value = null
        _pendingSendingMessageIds.value = _pendingSendingMessageIds.value + msgId
        _optimisticChatMessages.value = _optimisticChatMessages.value + optimisticVoice
        StudioSoundEngine.playMessageSendChime(appContext)
        firestoreRepo
          .sendDirectMessage(
            senderId = activeUid,
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            peer = peer,
            text = cleanText,
            messageType = DirectMessageType.VOICE,
            audioBase64 = audioBase64,
            audioDurationMs = durationMs,
            messageId = msgId
          )
          .onSuccess {
            handleChatMessageSendSuccess(activeUid, myName, myHandle, myAvatar, retryPayload)
          }
          .onFailure { err ->
            handleChatMessageSendFailure(retryPayload, err, "Sesli mesaj gönderilemedi.")
          }
      } else {
        notifyUser("Google oturumu kapalı: Sesli mesaj yalnızca bu cihazda taslak kaydedildi.")
        StudioSoundEngine.playMessageSendChime(appContext)
        localLibraryDao.insertDirectMessage(
          LocalDirectMessageEntity(
            id = msgId,
            chatId = chatId,
            peerId = peerId,
            peerName = peer.displayName.ifBlank { "Dinleyici" },
            peerHandle = peer.handle.ifBlank { "@vizyon" },
            peerAvatarUrl = peer.photoUrl,
            senderId = "local",
            senderName = myName,
            senderHandle = myHandle,
            senderAvatarUrl = myAvatar,
            text = cleanText,
            messageType = DirectMessageType.VOICE.name,
            audioBase64 = audioBase64,
            audioDurationMs = durationMs
          )
        )
        markUnreadNotificationsFromPeerRead(peerId, peer.displayName)
      }
    }
  }

  fun deleteDirectChat(peerId: String) {
    if (peerId.isBlank()) return
    val safePeerId = sanitizeFirestoreId(peerId)
    if (safePeerId.isBlank()) return
    val openPeerId = _activeChatPeer.value?.let {
      val raw = it.userId.ifBlank { it.id }
      if (raw.isBlank()) null else sanitizeFirestoreId(raw)
    }
    if (openPeerId == safePeerId) {
      _activeChatPeer.value = null
    }
    viewModelScope.launch {
      val ctx = appContext ?: return@launch
      val uid = currentUserId.takeIf { !it.isNullOrBlank() } ?: "local"
      val baselineMsgTs =
        (directChatsState.value as? UiState.Success)?.data
          ?.firstOrNull { sanitizeFirestoreId(it.peerIdFor(uid)) == safePeerId }
          ?.lastMessageAtMillis
          ?: 0L
      VizyonChatHideHelper.hideChatThread(
        context = ctx,
        uid = uid,
        peerId = safePeerId,
        lastKnownMessageTimestampMs = baselineMsgTs
      )
      VizyonNotificationHelper.cancelNotificationsForSender(ctx, safePeerId)
      _chatHideTrigger.value = System.currentTimeMillis()
      notifyUser("Sohbet sizden gizlendi (karşı tarafta kalır).")
    }
  }

  fun deleteDirectMessage(peerId: String, messageId: String) {
    if (peerId.isBlank() || messageId.isBlank()) return
    val safePeerId = sanitizeFirestoreId(peerId)
    val safeMsgId = sanitizeFirestoreId(messageId)
    if (safePeerId.isBlank() || safeMsgId.isBlank()) return
    viewModelScope.launch {
      val ctx = appContext ?: return@launch
      val uid = currentUserId.takeIf { !it.isNullOrBlank() } ?: "local"
      VizyonChatHideHelper.hideMessage(ctx, uid, safeMsgId)
      _chatHideTrigger.value = System.currentTimeMillis()
      notifyUser("Mesaj sizden silindi.")
    }
  }

  fun deleteDirectMessageForEveryone(peerId: String, messageId: String) {
    if (peerId.isBlank() || messageId.isBlank()) return
    val safePeerId = sanitizeFirestoreId(peerId)
    val safeMsgId = sanitizeFirestoreId(messageId)
    if (safePeerId.isBlank() || safeMsgId.isBlank()) return
    val nowMs = System.currentTimeMillis()
    val tombstoneText = "Bu mesaj herkes için silindi"

    _optimisticChatMessages.value =
      _optimisticChatMessages.value.map { msg ->
        if (msg.id == safeMsgId) {
          msg.copy(
            deletedForEveryone = true,
            deletedAtMillis = nowMs,
            text = tombstoneText,
            messageType = DirectMessageType.TEXT.name,
            audioBase64 = "",
            audioDurationMs = 0L,
            trackId = "",
            trackTitle = "",
            artistName = "",
            albumArtUrl = "",
            youtubeVideoId = ""
          )
        } else msg
      }

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      if (!activeUid.isNullOrBlank()) {
        val chatId = buildDirectChatId(activeUid, safePeerId)
        firestoreRepo.deleteDirectMessageForEveryone(activeUid, chatId, safeMsgId)
          .onSuccess { notifyUser("Mesaj herkes için silindi.") }
          .onFailure { notifyUser(it.localizedMessage ?: "Mesaj herkes için silinemedi.") }
      } else {
        localLibraryDao.markDirectMessageDeletedForEveryone(safeMsgId, nowMs)
        notifyUser("Mesaj herkes için silindi.")
      }
    }
  }

  fun removePlaybackHistoryItem(trackId: String) {
    val safeId = sanitizeFirestoreId(trackId)
    if (safeId.isBlank()) return
    viewModelScope.launch {
      localLibraryDao.deletePlaybackHistoryItem(safeId)
      notifyUser("Parça geçmişten kaldırıldı.")
    }
  }

  fun clearPlaybackHistory() {
    viewModelScope.launch {
      localLibraryDao.deleteAllPlaybackHistory()
      notifyUser("Dinleme geçmişi temizlendi.")
    }
  }

  private suspend fun recordTrackInLocalHistory(
    track: MusicTrack,
    countNewPlay: Boolean = true
  ) {
    val safeId = sanitizeFirestoreId(track.trackId)
    if (safeId.isBlank()) return
    val now = System.currentTimeMillis()
    val isDuplicateBurst =
      lastHistoryRecordedTrackId == safeId && (now - lastHistoryRecordedAtMs) < 10_000L
    val shouldIncrement = countNewPlay && !isDuplicateBurst
    lastHistoryRecordedTrackId = safeId
    lastHistoryRecordedAtMs = now
    runCatching {
      val existing = localLibraryDao.getPlaybackHistoryItem(safeId)
      localLibraryDao.upsertPlaybackHistory(
        LocalPlaybackHistoryEntity(
          trackId = safeId,
          title = track.title.ifBlank { existing?.title ?: "Parça" },
          artistId = sanitizeFirestoreId(track.artistId).ifBlank { existing?.artistId.orEmpty() },
          artistName = track.artistName.ifBlank { existing?.artistName ?: "Sanatçı" },
          albumName = track.albumName.ifBlank { existing?.albumName.orEmpty() },
          artworkUrl = track.artworkUrl.ifBlank { existing?.artworkUrl.orEmpty() },
          youtubeVideoId = track.youtubeVideoId.ifBlank { existing?.youtubeVideoId.orEmpty() },
          durationMs = if (track.durationMs > 0L) track.durationMs else (existing?.durationMs ?: 0L),
          source = track.source.name,
          categoryTag = track.categoryTag.ifBlank { existing?.categoryTag ?: "Trendler" },
          playedAtMs = now,
          playCount =
            if (shouldIncrement) (existing?.playCount ?: 0) + 1
            else (existing?.playCount ?: 1).coerceAtLeast(1)
        )
      )
    }
  }

  fun playPublicProfileLastTrack(profile: PublicProfile) {
    val track = profile.toLastListenedTrack()
    if (track == null) {
      notifyUser("${profile.displayName} henüz son dinlenen parça kaydetmemiş.")
      return
    }
    playTrack(track)
  }

  fun openActivityComments(activityId: String) {
    _selectedCommentActivityId.value = sanitizeFirestoreId(activityId)
  }

  fun closeActivityComments() {
    _selectedCommentActivityId.value = null
  }

  fun openActivityLikes(activityId: String) {
    _selectedLikesActivityId.value = sanitizeFirestoreId(activityId)
  }

  fun closeActivityLikes() {
    _selectedLikesActivityId.value = null
  }

  fun publishQuickSocialPost(note: String, selectedTrack: MusicTrack?) {
    val cleanNote = note.trim().take(240)
    if (cleanNote.isBlank() && selectedTrack == null) {
      notifyUser("Lütfen bir durum notu yaz veya parça seç.")
      return
    }
    val profileName =
      (userProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { "Vizyon Dinleyicisi" }
        ?: "Vizyon Dinleyicisi"
    val resolvedTrack =
      selectedTrack
        ?: MusicTrack(
          trackId = "status_note",
          title = "Durum Güncellemesi",
          artistId = "vizyon_studio",
          artistName = profileName,
          source = TrackSource.HYBRID
        )
    shareTrackToActivityFeed(resolvedTrack, cleanNote)
  }

  fun shareTrackToActivityFeed(track: MusicTrack, note: String) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    val userName = profile?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val rawHandle = profile?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val userHandle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
    val avatar = resolvedCurrentUserAvatar()
    val cleanNote = note.trim().take(240)
    val uid = resolveActiveUserId()
    val actId = nextChronologicalId("act")
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        val nowTs = Timestamp.now()
        val optimisticItem =
          ActivityFeedItem(
            id = actId,
            userId = uid,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            actionType = ActivityActionType.SHARED_TRACK.name,
            trackId = sanitizeFirestoreId(track.trackId).ifBlank { "trk_item" },
            trackTitle = track.title.ifBlank { "Bilinmeyen Parça" }.take(160),
            artistId = sanitizeFirestoreId(track.artistId).ifBlank { "art_item" },
            artistName = track.artistName.ifBlank { "Sanatçı" }.take(120),
            albumArtUrl = track.artworkUrl.take(500),
            youtubeVideoId = track.youtubeVideoId.take(64),
            source = track.source.name,
            note = cleanNote,
            visibility = "PUBLIC",
            likesCount = 0L,
            commentsCount = 0L,
            repostsCount = 0L,
            createdAt = nowTs,
            updatedAt = nowTs
          )
        _optimisticActivityPosts.value = listOf(optimisticItem) + _optimisticActivityPosts.value
        firestoreRepo
          .publishActivity(
            userId = uid,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            actionType = ActivityActionType.SHARED_TRACK,
            track = track,
            note = cleanNote,
            activityId = actId
          )
          .onSuccess { notifyUser("Akışta paylaşıldı!") }
          .onFailure { err ->
            _optimisticActivityPosts.value = _optimisticActivityPosts.value.filterNot { it.id == actId }
            Log.w(TAG, "Publish activity cloud sync failed", err)
            notifyUser(friendlyFirestoreErrorMessage(err, "Akışta paylaşılamadı. Lütfen tekrar dene."))
          }
      } else {
        localLibraryDao.insertActivity(
          LocalActivityEntity(
            id = actId,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            actionType = ActivityActionType.SHARED_TRACK.name,
            trackId = sanitizeFirestoreId(track.trackId),
            trackTitle = track.title,
            artistId = sanitizeFirestoreId(track.artistId),
            artistName = track.artistName,
            albumArtUrl = track.artworkUrl,
            youtubeVideoId = track.youtubeVideoId,
            source = track.source.name,
            note = cleanNote,
            likesCount = 0L
          )
        )
        notifyUser("Akışta paylaşıldı!")
      }
    }
  }

  fun likeActivity(item: ActivityFeedItem) = toggleLikeActivity(item)

  fun toggleLikeActivity(item: ActivityFeedItem) {
    val safeId = sanitizeFirestoreId(item.id)
    if (safeId.isBlank()) return
    val currentSet = _likedActivityIdsInSession.value
    val wasLiked = safeId in currentSet
    _likedActivityIdsInSession.value = if (wasLiked) currentSet - safeId else currentSet + safeId

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    viewModelScope.launch {
      val uid = resolveActiveUserId()
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .toggleLikeActivityItem(
            activityId = safeId,
            userId = uid,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar
          )
          .onSuccess { nowLiked ->
            _likedActivityIdsInSession.value =
              if (nowLiked) _likedActivityIdsInSession.value + safeId
              else _likedActivityIdsInSession.value - safeId
            if (nowLiked && item.userId.isNotBlank() && item.userId != uid) {
              firestoreRepo.sendNotification(
                recipientUserId = item.userId,
                senderId = uid,
                senderName = myName,
                senderHandle = myHandle,
                senderAvatarUrl = myAvatar,
                type = NotificationType.LIKE,
                trackId = item.trackId,
                trackTitle = item.trackTitle,
                message = "Paylaştığın '${item.trackTitle}' parçasını beğendi.",
                targetType = "POST",
                targetId = safeId
              )
            }
          }
          .onFailure { err ->
            _likedActivityIdsInSession.value =
              if (wasLiked) _likedActivityIdsInSession.value + safeId
              else _likedActivityIdsInSession.value - safeId
            notifyUser(friendlyFirestoreErrorMessage(err, "Beğeni güncellenemedi."))
          }
      } else {
        if (wasLiked) {
          localLibraryDao.decrementActivityLike(safeId)
        } else {
          localLibraryDao.incrementActivityLike(safeId)
        }
      }
    }
  }

  fun submitActivityComment(activity: ActivityFeedItem, rawText: String) {
    val cleanText = rawText.trim().take(280)
    if (cleanText.isEmpty()) return
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    viewModelScope.launch {
      val uid = resolveActiveUserId()
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .addActivityComment(
            activityId = activity.id,
            userId = uid,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar,
            text = cleanText
          )
          .onSuccess {
            if (activity.userId.isNotBlank() && activity.userId != uid) {
              firestoreRepo.sendNotification(
                recipientUserId = activity.userId,
                senderId = uid,
                senderName = myName,
                senderHandle = myHandle,
                senderAvatarUrl = myAvatar,
                type = NotificationType.COMMENT,
                trackId = activity.trackId,
                trackTitle = activity.trackTitle,
                message = "Paylaşımına yorum yaptı: ${cleanText.take(90)}",
                targetType = "POST",
                targetId = activity.id
              )
            }
          }
          .onFailure { err ->
            notifyUser(friendlyFirestoreErrorMessage(err, "Yorum gönderilemedi."))
          }
      } else {
        val safeId = sanitizeFirestoreId(activity.id)
        localLibraryDao.insertActivityComment(
          LocalActivityCommentEntity(
            id = nextChronologicalId("cmt"),
            activityId = safeId,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar,
            text = cleanText
          )
        )
        localLibraryDao.incrementActivityComment(safeId)
      }
    }
  }

  fun repostActivity(original: ActivityFeedItem, quoteNote: String) {
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val rawHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myHandle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
    val myAvatar = resolvedCurrentUserAvatar()
    val cleanNote = quoteNote.trim().take(240)
    val repostId = nextChronologicalId("act")
    val uid = resolveActiveUserId()
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        val nowTs = Timestamp.now()
        val optimisticRepost =
          ActivityFeedItem(
            id = repostId,
            userId = uid,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar,
            actionType = ActivityActionType.REPOSTED_TRACK.name,
            trackId = sanitizeFirestoreId(original.trackId).ifBlank { "trk_item" },
            trackTitle = original.trackTitle,
            artistId = sanitizeFirestoreId(original.artistId).ifBlank { "art_item" },
            artistName = original.artistName,
            albumArtUrl = original.albumArtUrl,
            youtubeVideoId = original.youtubeVideoId,
            source = original.source,
            note = cleanNote.ifBlank { original.note },
            visibility = "PUBLIC",
            likesCount = 0L,
            commentsCount = 0L,
            repostsCount = 0L,
            repostedFromName = original.userName.ifBlank { "Dinleyici" },
            repostedFromHandle = original.userHandle.ifBlank { "@vizyon" },
            createdAt = nowTs,
            updatedAt = nowTs
          )
        _optimisticActivityPosts.value = listOf(optimisticRepost) + _optimisticActivityPosts.value
        firestoreRepo
          .repostActivityItem(
            original = original,
            userId = uid,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar,
            quoteNote = cleanNote,
            activityId = repostId
          )
          .onSuccess {
            notifyUser("Akışında yeniden paylaşıldı!")
            if (original.userId.isNotBlank() && original.userId != uid) {
              firestoreRepo.sendNotification(
                recipientUserId = original.userId,
                senderId = uid,
                senderName = myName,
                senderHandle = myHandle,
                senderAvatarUrl = myAvatar,
                type = NotificationType.REPOST,
                trackId = original.trackId,
                trackTitle = original.trackTitle,
                message = "'${original.trackTitle}' paylaşımını yeniden paylaştı.",
                targetType = "POST",
                targetId = original.id
              )
            }
          }
          .onFailure { err ->
            _optimisticActivityPosts.value = _optimisticActivityPosts.value.filterNot { it.id == repostId }
            notifyUser(friendlyFirestoreErrorMessage(err, "Yeniden paylaşılamadı."))
          }
      } else {
        localLibraryDao.insertActivity(
          LocalActivityEntity(
            id = repostId,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar,
            actionType = ActivityActionType.REPOSTED_TRACK.name,
            trackId = sanitizeFirestoreId(original.trackId),
            trackTitle = original.trackTitle,
            artistId = sanitizeFirestoreId(original.artistId),
            artistName = original.artistName,
            albumArtUrl = original.albumArtUrl,
            youtubeVideoId = original.youtubeVideoId,
            source = original.source,
            note = cleanNote.ifBlank { original.note },
            likesCount = 0L,
            repostedFromName = original.userName.ifBlank { "Dinleyici" },
            repostedFromHandle = original.userHandle.ifBlank { "@vizyon" }
          )
        )
        localLibraryDao.incrementActivityRepost(sanitizeFirestoreId(original.id))
        notifyUser("Akışında yeniden paylaşıldı!")
      }
    }
  }

  fun deleteActivityPost(event: ActivityFeedItem) {
    val uid = resolveActiveUserId()
    val safeEventUid = sanitizeFirestoreId(event.userId)
    val safeCurrentUid = uid?.let(::sanitizeFirestoreId).orEmpty()
    val isOwner =
      event.userId == "local" ||
        (!uid.isNullOrBlank() && (event.userId == uid || (safeEventUid.isNotBlank() && safeEventUid == safeCurrentUid)))
    if (!isOwner) {
      notifyUser("Yalnızca kendi paylaşımlarını silebilirsin.")
      return
    }
    val targetIds =
      setOfNotNull(
        event.id.takeIf { it.isNotBlank() },
        sanitizeFirestoreId(event.id).takeIf { it.isNotBlank() }
      )
    val removedOptimistic = _optimisticActivityPosts.value.filter { it.id in targetIds }
    _optimisticActivityPosts.value = _optimisticActivityPosts.value.filterNot { it.id in targetIds }
    _deletedActivityIds.value = _deletedActivityIds.value + targetIds
    viewModelScope.launch {
      runCatching {
        localLibraryDao.deleteCommentsForActivity(event.id)
        localLibraryDao.deleteActivity(event.id)
      }
      if (!uid.isNullOrBlank() && event.userId != "local") {
        firestoreRepo
          .deleteActivityItem(uid, event.id)
          .onSuccess { notifyUser("Paylaşım silindi.") }
          .onFailure { err ->
            val notFound =
              (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.NOT_FOUND
            if (notFound) {
              notifyUser("Paylaşım silindi.")
            } else {
              _deletedActivityIds.value = _deletedActivityIds.value - targetIds
              if (removedOptimistic.isNotEmpty()) {
                _optimisticActivityPosts.value = removedOptimistic + _optimisticActivityPosts.value
              }
              Log.w(TAG, "Delete activity cloud sync failed", err)
              notifyUser(friendlyFirestoreErrorMessage(err, "Paylaşım silinemedi. Lütfen tekrar dene."))
            }
          }
      } else {
        notifyUser("Paylaşım silindi.")
      }
    }
  }

  private suspend fun syncLiveListeningIfEligible(
    uid: String,
    track: MusicTrack,
    updatedRecent: List<RecentTrackSummary>
  ) {
    val now = System.currentTimeMillis()
    if (isInQuotaCooldown(now)) return
    val sameTrack = !lastLiveListeningTrackId.isNullOrBlank() && lastLiveListeningTrackId == track.trackId
    if (sameTrack && now - lastLiveListeningWriteAtMs < 120_000L) return
    if (now - lastLiveListeningWriteAtMs < 45_000L) return
    lastLiveListeningWriteAtMs = now
    lastLiveListeningTrackId = track.trackId
    firestoreRepo
      .updateLiveListeningStatus(uid, track, updatedRecent, syncPrivateUserRecentTracks = false)
      .onFailure { err ->
        if (isFirestoreQuotaExceeded(err)) {
          lastQuotaExhaustedAtMs = System.currentTimeMillis()
        }
      }
  }

  /**
   * Updates only the listener's profile listening state and last 5 tracks; never injects cards into Akış.
   */
  private fun updateProfileListeningStatusOnly(track: MusicTrack) {
    val cfg = appearanceState.value
    val profile = (userProfileState.value as? UiState.Success)?.data
    val shareAllowed = cfg.shareListeningActivity && (profile?.shareActivity ?: true)

    viewModelScope.launch {
      recordTrackInLocalHistory(track)
      if (!shareAllowed) return@launch
      val updatedRecent = appearancePrefs.recordRecentTrack(track)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        syncLiveListeningIfEligible(uid, track, updatedRecent)
      }
    }
  }

  fun publishStory(track: MusicTrack, note: String, theme: StoryCardTheme) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    val userName = profile?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val rawHandle = profile?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val userHandle = if (rawHandle.startsWith("@")) rawHandle else "@$rawHandle"
    val avatar = resolvedCurrentUserAvatar()
    val cleanNote = note.trim().take(140)
    val expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
    val storyId = nextChronologicalId("story")
    val uid = resolveActiveUserId()

    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        val nowTs = Timestamp.now()
        val optimisticStory =
          MusicStoryItem(
            id = storyId,
            userId = uid,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            trackId = sanitizeFirestoreId(track.trackId).ifBlank { "trk_item" },
            trackTitle = track.title.ifBlank { "Parça" }.take(160),
            artistId = sanitizeFirestoreId(track.artistId).ifBlank { "art_item" },
            artistName = track.artistName.ifBlank { "Sanatçı" }.take(120),
            albumArtUrl = track.artworkUrl.take(500),
            youtubeVideoId = track.youtubeVideoId.take(64),
            source = track.source.name,
            note = cleanNote,
            cardTheme = theme.name,
            visibility = "PUBLIC",
            likesCount = 0L,
            expiresAtMillis = expiresAt,
            createdAt = nowTs,
            updatedAt = nowTs
          )
        _optimisticStories.value = listOf(optimisticStory) + _optimisticStories.value
        firestoreRepo
          .publishStory(
            userId = uid,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            track = track,
            note = cleanNote,
            cardTheme = theme,
            storyId = storyId
          )
          .onSuccess { notifyUser("Hikayen paylaşıldı!") }
          .onFailure { err ->
            _optimisticStories.value = _optimisticStories.value.filterNot { it.id == storyId }
            notifyUser(friendlyFirestoreErrorMessage(err, "Hikaye paylaşılamadı."))
          }
      } else {
        localLibraryDao.insertStory(
          LocalStoryEntity(
            id = storyId,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            trackId = sanitizeFirestoreId(track.trackId),
            trackTitle = track.title,
            artistId = sanitizeFirestoreId(track.artistId),
            artistName = track.artistName,
            albumArtUrl = track.artworkUrl,
            youtubeVideoId = track.youtubeVideoId,
            source = track.source.name,
            note = cleanNote,
            cardTheme = theme.name,
            expiresAtMillis = expiresAt
          )
        )
        notifyUser("Hikayen paylaşıldı!")
      }
    }
  }

  fun deleteStory(storyId: String) {
    val uid = resolveActiveUserId()
    val targetIds =
      setOfNotNull(
        storyId.takeIf { it.isNotBlank() },
        sanitizeFirestoreId(storyId).takeIf { it.isNotBlank() }
      )
    val removedOptimistic = _optimisticStories.value.filter { it.id in targetIds }
    _optimisticStories.value = _optimisticStories.value.filterNot { it.id in targetIds }
    _deletedStoryIds.value = _deletedStoryIds.value + targetIds
    viewModelScope.launch {
      runCatching { localLibraryDao.deleteStory(storyId) }
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .deleteStory(uid, storyId)
          .onSuccess { notifyUser("Hikaye kaldırıldı") }
          .onFailure { err ->
            val notFound =
              (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.NOT_FOUND
            if (notFound) {
              notifyUser("Hikaye kaldırıldı")
            } else {
              _deletedStoryIds.value = _deletedStoryIds.value - targetIds
              if (removedOptimistic.isNotEmpty()) {
                _optimisticStories.value = removedOptimistic + _optimisticStories.value
              }
              notifyUser(friendlyFirestoreErrorMessage(err, "Hikaye kaldırılamadı."))
            }
          }
      } else {
        notifyUser("Hikaye kaldırıldı")
      }
    }
  }

  fun handleNotificationTap(notification: UserNotification) {
    if (notification.id.isNotBlank()) {
      markNotificationRead(notification.id)
    }
    val nType = NotificationType.fromRaw(notification.type)
    val target =
      when (notification.targetType.uppercase()) {
        "REQUESTS" -> NotificationDeepLinkTarget.OpenRequests
        "CHAT" ->
          if (notification.targetId.isNotBlank()) NotificationDeepLinkTarget.OpenChat(notification.targetId)
          else if (notification.senderId.isNotBlank()) NotificationDeepLinkTarget.OpenChat(notification.senderId)
          else NotificationDeepLinkTarget.OpenFeed
        "POST" ->
          if (notification.targetId.isNotBlank()) NotificationDeepLinkTarget.OpenPostComments(notification.targetId)
          else NotificationDeepLinkTarget.OpenFeed
        "PROFILE" ->
          if (notification.targetId.isNotBlank()) NotificationDeepLinkTarget.OpenListenerProfile(notification.targetId)
          else if (notification.senderId.isNotBlank()) NotificationDeepLinkTarget.OpenListenerProfile(notification.senderId)
          else NotificationDeepLinkTarget.OpenFeed
        "STORY" ->
          if (notification.targetId.isNotBlank()) NotificationDeepLinkTarget.OpenStory(notification.targetId, notification.trackId)
          else NotificationDeepLinkTarget.OpenFeed
        else ->
          when (nType) {
            NotificationType.FOLLOW_REQUEST, NotificationType.MESSAGE_REQUEST ->
              NotificationDeepLinkTarget.OpenRequests
            NotificationType.MESSAGE, NotificationType.VOICE_MESSAGE ->
              if (notification.senderId.isNotBlank()) NotificationDeepLinkTarget.OpenChat(notification.senderId)
              else NotificationDeepLinkTarget.OpenFeed
            NotificationType.FOLLOW ->
              if (notification.senderId.isNotBlank()) NotificationDeepLinkTarget.OpenListenerProfile(notification.senderId)
              else NotificationDeepLinkTarget.OpenFeed
            NotificationType.STORY, NotificationType.STORY_LIKE ->
              if (notification.targetId.isNotBlank()) NotificationDeepLinkTarget.OpenStory(notification.targetId, notification.trackId)
              else NotificationDeepLinkTarget.OpenFeed
            NotificationType.COMMENT, NotificationType.REPOST, NotificationType.LIKE ->
              if (notification.targetId.isNotBlank()) NotificationDeepLinkTarget.OpenPostComments(notification.targetId)
              else NotificationDeepLinkTarget.OpenFeed
          }
      }
    _pendingDeepLink.value = target
  }

  fun handleNotificationIntent(intent: Intent?) {
    if (intent == null) return
    val notifId =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_ID)?.ifBlank { null }
        ?: intent.getStringExtra("notificationId")?.ifBlank { null }
        ?: intent.getStringExtra("id")
        ?: ""
    val targetType =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_TARGET_TYPE)?.ifBlank { null }
        ?: intent.getStringExtra("targetType")
        ?: ""
    val targetId =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_TARGET_ID)?.ifBlank { null }
        ?: intent.getStringExtra("targetId")
        ?: ""
    val trackId =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_TRACK_ID)?.ifBlank { null }
        ?: intent.getStringExtra("trackId")
        ?: ""
    val senderId =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_SENDER_ID)?.ifBlank { null }
        ?: intent.getStringExtra("senderId")
        ?: ""
    val typeRaw =
      intent.getStringExtra(VizyonNotificationHelper.EXTRA_NOTIF_TYPE)?.ifBlank { null }
        ?: intent.getStringExtra("type")?.ifBlank { null }
        ?: intent.getStringExtra("notificationType")
        ?: ""
    if (notifId.isBlank() && targetType.isBlank() && targetId.isBlank() && senderId.isBlank() && typeRaw.isBlank()) {
      return
    }

    if (notifId.isNotBlank()) {
      appContext?.let { ctx ->
        NotificationDispatchGuard.markNotificationSeen(ctx, currentUserId ?: "guest", notifId)
      }
      markNotificationRead(notifId)
    }
    val resolvedNotif =
      UserNotification(
        id = notifId,
        senderId = senderId,
        type = typeRaw.ifBlank { NotificationType.MESSAGE.name },
        trackId = trackId,
        targetType = targetType,
        targetId = targetId
      )
    handleNotificationTap(resolvedNotif)
    listOf(
      VizyonNotificationHelper.EXTRA_NOTIF_ID,
      VizyonNotificationHelper.EXTRA_NOTIF_TARGET_TYPE,
      VizyonNotificationHelper.EXTRA_NOTIF_TARGET_ID,
      VizyonNotificationHelper.EXTRA_NOTIF_TRACK_ID,
      VizyonNotificationHelper.EXTRA_NOTIF_SENDER_ID,
      VizyonNotificationHelper.EXTRA_NOTIF_TYPE,
      "notificationId",
      "id",
      "targetType",
      "targetId",
      "trackId",
      "senderId",
      "type",
      "notificationType",
      "channelId",
      "recipientId"
    ).forEach { key ->
      runCatching { intent.removeExtra(key) }
    }
  }

  fun handleNotificationReply(notification: UserNotification) {
    if (notification.id.isNotBlank()) {
      markNotificationRead(notification.id)
    }
    val peerId =
      when {
        notification.targetType.equals("CHAT", ignoreCase = true) && notification.targetId.isNotBlank() ->
          notification.targetId
        notification.senderId.isNotBlank() -> notification.senderId
        else -> ""
      }
    if (peerId.isNotBlank()) {
      _pendingDeepLink.value = NotificationDeepLinkTarget.OpenChat(peerId)
    } else {
      handleNotificationTap(notification)
    }
  }

  fun consumePendingDeepLink() {
    _pendingDeepLink.value = null
  }

  suspend fun sendQuickReplyFromPanel(
    notification: UserNotification,
    replyText: String,
    groupedNotificationIds: List<String> = listOf(notification.id)
  ): Result<Unit> {
    val cleanReply = replyText.trim().take(600)
    if (cleanReply.isBlank()) {
      notifyUser("Lütfen bir yanıt yaz.")
      return Result.failure(IllegalArgumentException("Boş yanıt gönderilemez."))
    }
    val rawPeerId =
      when {
        notification.targetType.equals("CHAT", ignoreCase = true) && notification.targetId.isNotBlank() ->
          notification.targetId
        notification.senderId.isNotBlank() -> notification.senderId
        else -> ""
      }
    val peerId = sanitizeFirestoreId(rawPeerId)
    if (peerId.isBlank() || peerId == "vizyon_channel_probe") {
      markNotificationsReadBatch(groupedNotificationIds)
      notifyUser("Önizleme yanıtı kaydedildi.")
      return Result.success(Unit)
    }
    if (peerId in currentBlockedIdSet()) {
      notifyUser("Engellenen kullanıcıya mesaj gönderilemez.")
      return Result.failure(IllegalStateException("Engellenen kullanıcı"))
    }
    val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
    if (activeUid.isNullOrBlank()) {
      notifyUser("Mesaj yanıtlamak için Google hesabınla oturum açmalısın.")
      return Result.failure(IllegalStateException("Oturum gerekli"))
    }
    if (peerId == activeUid) {
      markNotificationsReadBatch(groupedNotificationIds)
      return Result.success(Unit)
    }
    if (firestoreRepo.isBlockedByPeer(activeUid, peerId, preferCacheOnly = true)) {
      notifyUser("Bu kişi tarafından engellendiniz.")
      return Result.failure(IllegalStateException("Engellendiniz"))
    }

    val cachedPeer =
      ((publicListenersState.value as? UiState.Success)?.data.orEmpty())
        .firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == peerId }
    val resolvedPeer =
      cachedPeer
        ?: firestoreRepo.fetchPublicProfileOnce(peerId).getOrNull()
        ?: PublicProfile(
          id = peerId,
          userId = peerId,
          displayName = VizyonNotificationHelper.cleanDisplayNameOnly(notification.senderName),
          handle = notification.senderHandle.ifBlank { "@vizyon" },
          photoUrl = notification.senderAvatarUrl
        )
    if (ChatPrivacy.fromRaw(resolvedPeer.chatPrivacy) == ChatPrivacy.FOLLOWERS_ONLY && !isConnectedWithPeer(peerId)) {
      sendMessageRequest(peer = resolvedPeer, previewText = cleanReply, messageType = DirectMessageType.TEXT)
      markNotificationsReadBatch(groupedNotificationIds)
      return Result.success(Unit)
    }

    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val msgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")

    StudioSoundEngine.playMessageSendChime(appContext)
    val sendRes =
      firestoreRepo.sendDirectMessage(
        senderId = activeUid,
        senderName = myName,
        senderHandle = myHandle,
        senderAvatarUrl = myAvatar,
        peer = resolvedPeer,
        text = cleanReply,
        messageId = msgId
      )
    return if (sendRes.isSuccess) {
      appContext?.let { ctx ->
        VizyonChatHideHelper.unhideChatThread(ctx, activeUid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      firestoreRepo.sendNotification(
        recipientUserId = peerId,
        senderId = activeUid,
        senderName = myName,
        senderHandle = myHandle,
        senderAvatarUrl = myAvatar,
        type = NotificationType.MESSAGE,
        message = cleanReply.take(120),
        targetType = "CHAT",
        targetId = activeUid
      ).onFailure { err ->
        Log.w(TAG, "Quick panel reply notification write failed for peer=$peerId", err)
      }
      markNotificationsReadBatch(groupedNotificationIds)
      markUnreadNotificationsFromPeerRead(peerId, resolvedPeer.displayName)
      notifyUser("${resolvedPeer.displayName.ifBlank { "Dinleyici" }} adlı kişiye yanıt gönderildi ✓✓")
      Result.success(Unit)
    } else {
      val err = sendRes.exceptionOrNull()
      if (isFirestoreQuotaExceeded(err)) {
        lastQuotaExhaustedAtMs = System.currentTimeMillis()
      }
      notifyUser(friendlyFirestoreErrorMessage(err, "Yanıt gönderilemedi."))
      Result.failure(err ?: IllegalStateException("Yanıt gönderilemedi"))
    }
  }

  suspend fun saveAndProbeWakeWorker(rawUrl: String): WakeProbeResult {
    val ctx = appContext
      ?: return WakeProbeResult(configured = false, ok = false, message = "Uygulama bağlamı bulunamadı.")
    val normalized = FcmWorkerWakeHelper.normalizeBaseUrl(rawUrl)
    NotificationDispatchGuard.setCustomFcmWorkerWakeUrl(ctx, normalized)
    return FcmWorkerWakeHelper.probeAndWakeWorker(ctx, normalized)
  }

  fun markNotificationRead(notificationId: String) {
    if (notificationId.isBlank()) return
    markNotificationsReadBatch(listOf(notificationId))
  }

  fun markNotificationsReadBatch(notificationIds: List<String>) {
    val cleanIds = notificationIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    if (cleanIds.isEmpty()) return
    val currentList = (notificationsState.value as? UiState.Success)?.data.orEmpty()
    val targetNotifs = currentList.filter { it.id in cleanIds }
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        if (cleanIds.size == 1) {
          firestoreRepo.markNotificationRead(uid, cleanIds.first())
        } else {
          firestoreRepo.markAllNotificationsRead(uid, cleanIds)
        }
      } else {
        cleanIds.forEach { id -> localLibraryDao.markNotificationRead(id) }
      }
      appContext?.let { ctx ->
        if (targetNotifs.isNotEmpty()) {
          targetNotifs.forEach { notif ->
            VizyonNotificationHelper.cancelSystemNotification(ctx, notif.id, notif)
          }
        } else {
          cleanIds.forEach { id -> VizyonNotificationHelper.cancelSystemNotification(ctx, id, null) }
        }
      }
    }
  }

  fun markAllNotificationsRead() {
    val ids =
      (notificationsState.value as? UiState.Success)?.data
        ?.filter { !it.read }
        ?.map { it.id }
        .orEmpty()
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank() && ids.isNotEmpty()) {
        firestoreRepo.markAllNotificationsRead(uid, ids)
      } else if (uid.isNullOrBlank()) {
        localLibraryDao.markAllNotificationsRead()
      }
      appContext?.let { VizyonNotificationHelper.cancelAllSystemNotifications(it) }
    }
  }

  fun deleteNotification(notificationId: String) {
    if (notificationId.isBlank()) return
    val targetNotif =
      (notificationsState.value as? UiState.Success)?.data?.firstOrNull { it.id == notificationId }
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo.deleteNotification(uid, notificationId)
          .onSuccess {
            appContext?.let { VizyonNotificationHelper.cancelSystemNotification(it, notificationId, targetNotif) }
            notifyUser("Bildirim silindi")
          }
          .onFailure {
            notifyUser(it.localizedMessage ?: "Bildirim silinemedi")
          }
      } else {
        localLibraryDao.deleteNotificationById(notificationId)
        appContext?.let { VizyonNotificationHelper.cancelSystemNotification(it, notificationId, targetNotif) }
        notifyUser("Bildirim silindi")
      }
    }
  }

  fun clearAllNotifications() {
    val ids =
      (notificationsState.value as? UiState.Success)?.data
        ?.map { it.id }
        .orEmpty()
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo.clearAllNotifications(uid, ids)
          .onSuccess {
            appContext?.let { VizyonNotificationHelper.cancelAllSystemNotifications(it) }
            notifyUser("Tüm bildirimler temizlendi.")
          }
          .onFailure {
            notifyUser(it.localizedMessage ?: "Bildirimler temizlenemedi")
          }
      } else {
        localLibraryDao.deleteAllNotifications()
        appContext?.let { VizyonNotificationHelper.cancelAllSystemNotifications(it) }
        notifyUser("Tüm bildirimler temizlendi.")
      }
    }
  }

  fun updateProfilePhotoFromUri(context: Context, uri: Uri) {
    viewModelScope.launch {
      val savedOrCloud = appearancePrefs.savePickedAvatarUri(context, uri)
      if (savedOrCloud != null) {
        val cloudData = appearancePrefs.currentCloudAvatarDataUrl()
        val uid = currentUserId
        if (!uid.isNullOrBlank() && cloudData.isNotBlank()) {
          firestoreRepo.updateCloudBackupFields(uid, mapOf("photoUrl" to cloudData))
        }
        notifyUser("Profil fotoğrafın güncellendi ve bulutla eşitlendi!")
      } else {
        notifyUser("Fotoğraf seçilemedi, lütfen başka bir görsel dene.")
      }
    }
  }

  fun updateNotificationsEnabled(enabled: Boolean) =
    viewModelScope.launch {
      appearancePrefs.updateNotificationsEnabled(enabled)
      val cfg = appearanceState.value.copy(notificationsEnabled = enabled)
      syncPushNotificationRegistration(cfg)
      notifyUser(if (enabled) "Sosyal bildirimler etkinleştirildi" else "Sosyal bildirimler sessize alındı")
    }

  fun updateBackgroundNotifServiceEnabled(enabled: Boolean) =
    viewModelScope.launch {
      appearancePrefs.updateBackgroundNotifServiceEnabled(enabled)
      val cfg = appearanceState.value.copy(backgroundNotifServiceEnabled = enabled)
      syncPushNotificationRegistration(cfg)
      notifyUser(
        if (enabled) "Anlık push bildirimleri (FCM) etkinleştirildi."
        else "Anlık push bildirimleri (FCM) devre dışı bırakıldı."
      )
    }

  fun updateRequireFollowApproval(enabled: Boolean) =
    viewModelScope.launch {
      appearancePrefs.updateRequireFollowApproval(enabled)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo.updateCloudBackupFields(uid, mapOf("requireFollowApproval" to enabled))
      }
      notifyUser(
        if (enabled) "Yeni takipçiler için onay isteği etkinleştirildi."
        else "Herkes doğrudan seni takip edebilir."
      )
    }

  fun updateUserProfile(
    displayName: String,
    handle: String,
    bio: String,
    shareActivity: Boolean,
    requireFollowApproval: Boolean? = null
  ) {
    val uid = currentUserId
    if (uid.isNullOrBlank()) {
      viewModelScope.launch {
        appearancePrefs.updateLocalProfile(displayName, handle, bio, shareActivity)
        if (requireFollowApproval != null) {
          appearancePrefs.updateRequireFollowApproval(requireFollowApproval)
        }
        notifyUser("Profil yerel olarak kaydedildi")
      }
      return
    }
    viewModelScope.launch {
      val cloudAvatar = appearancePrefs.currentCloudAvatarDataUrl()
      firestoreRepo
        .updateUserProfile(
          userId = uid,
          displayName = displayName,
          handle = handle,
          bio = bio,
          shareActivity = shareActivity,
          requireFollowApproval = requireFollowApproval,
          photoUrl = cloudAvatar.takeIf { it.isNotBlank() }
        )
        .onSuccess {
          appearancePrefs.updateLocalProfile(displayName, handle, bio, shareActivity)
          if (requireFollowApproval != null) {
            appearancePrefs.updateRequireFollowApproval(requireFollowApproval)
          }
          notifyUser("Profil kaydedildi")
        }
        .onFailure { notifyUser(it.localizedMessage ?: "Profil güncellenemedi") }
    }
  }

  fun updateChatBackgroundTheme(theme: ChatBackgroundTheme) = viewModelScope.launch {
    appearancePrefs.updateChatBackgroundTheme(theme)
    notifyUser("Sohbet teması: ${theme.label}")
  }

  fun updateChatBubbleStyle(style: ChatBubbleStyle) = viewModelScope.launch {
    appearancePrefs.updateChatBubbleStyle(style)
    notifyUser("Mesaj balonları: ${style.label}")
  }

  fun updateChatWallpaperFromUri(context: Context, uri: Uri) = viewModelScope.launch {
    val saved = appearancePrefs.savePickedChatWallpaperUri(context, uri)
    if (saved != null) {
      notifyUser("Özel sohbet arka planı ayarlandı!")
    } else {
      notifyUser("Arka plan görseli yüklenemedi, başka bir görsel dene.")
    }
  }

  fun resetChatWallpaper() = viewModelScope.launch {
    appearancePrefs.clearCustomChatWallpaper()
    notifyUser("Sohbet arka planı varsayılana döndü.")
  }

  fun updateChatPrivacy(privacy: ChatPrivacy) {
    viewModelScope.launch {
      appearancePrefs.updateChatPrivacy(privacy)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo.updateCloudBackupFields(uid, mapOf("chatPrivacy" to privacy.name))
      }
      notifyUser("Sohbet gizliliği: ${privacy.label}")
    }
  }

  fun updateDefaultStoryTheme(theme: StoryCardTheme) {
    viewModelScope.launch {
      appearancePrefs.updateDefaultStoryTheme(theme)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo.updateCloudBackupFields(uid, mapOf("defaultStoryTheme" to theme.name))
      }
      notifyUser("Varsayılan hikaye kartı: ${theme.label}")
    }
  }

  fun updateFavoriteGenres(genres: List<String>) {
    viewModelScope.launch {
      val clean = genres.distinct().take(8)
      appearancePrefs.updateFavoriteGenres(clean)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo.updateCloudBackupFields(uid, mapOf("favoriteGenres" to clean))
      }
      refreshCatalog(clean, appearanceState.value.preferredLanguage)
      notifyUser("Müzik türleri güncellendi!")
    }
  }

  fun updateThemeMode(mode: AppThemeMode) = viewModelScope.launch {
    appearancePrefs.updateThemeMode(mode)
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      firestoreRepo.updateCloudBackupFields(uid, mapOf("preferredThemeMode" to mode.name))
    }
  }

  fun updateAccentPalette(palette: AccentPalette) = viewModelScope.launch {
    appearancePrefs.updateAccentPalette(palette)
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      firestoreRepo.updateCloudBackupFields(uid, mapOf("preferredAccentPalette" to palette.name))
    }
  }

  fun updateCornerDensity(density: CornerDensity) = viewModelScope.launch {
    appearancePrefs.updateCornerDensity(density)
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      firestoreRepo.updateCloudBackupFields(uid, mapOf("preferredCornerDensity" to density.name))
    }
  }

  fun updatePreferredLanguage(language: AppLanguage) = viewModelScope.launch {
    appearancePrefs.updatePreferredLanguage(language)
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      firestoreRepo.updateCloudBackupFields(uid, mapOf("preferredLanguage" to language.name))
    }
    refreshCatalog(appearanceState.value.favoriteGenres, language)
  }

  fun updateCompactCards(compact: Boolean) = viewModelScope.launch { appearancePrefs.updateCompactCards(compact) }

  fun updateShareListening(enabled: Boolean) = viewModelScope.launch {
    appearancePrefs.updateShareListeningActivity(enabled)
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      if (enabled) {
        firestoreRepo.updateCloudBackupFields(uid, mapOf("shareActivity" to true))
      } else {
        firestoreRepo.clearPublicListeningStatus(uid)
      }
    }
    notifyUser(
      if (enabled) "Son dinlediğin müzik profilinde gösterilecek."
      else "Dinlediğin son müzik gizlendi; profilin keşifte görünmeye devam ediyor."
    )
  }

  private fun resolvedCurrentUserAvatar(): String {
    val profilePhoto = (userProfileState.value as? UiState.Success)?.data?.photoUrl.orEmpty()
    val cloudAvatar = appearanceState.value.cloudAvatarDataUrl
    val localAvatar = appearanceState.value.localAvatarPath
    return when {
      cloudAvatar.isNotBlank() -> cloudAvatar
      profilePhoto.isNotBlank() -> profilePhoto
      else -> localAvatar
    }
  }

  fun notifyUser(msg: String) {
    _snackbarMessage.value = msg
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }

  override fun onCleared() {
    super.onCleared()
    playerManager.pauseForBackground()
  }

  private companion object {
    const val TAG = "VizyonMainVM"
    const val QUOTA_COOLDOWN_MS = 600_000L
  }
}
