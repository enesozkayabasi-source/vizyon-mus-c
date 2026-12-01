package com.example.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.WebView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.StudioSoundEngine
import com.example.data.firebase.VizyonFirestoreRepository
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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
import kotlinx.coroutines.tasks.await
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

  fun updateAuthenticatedUser(uid: String?) {
    val cleanUid = uid?.takeIf { it.isNotBlank() }
    if (_currentUserIdFlow.value == cleanUid) return
    _currentUserIdFlow.value = cleanUid
    inMemoryBaselineReady = false
    inMemorySeenNotificationIds.clear()
    hydratedLikeCheckIds.clear()
    openChatBaselinePeerId = null
    seenOpenChatMessageIds.clear()
    _likedActivityIdsInSession.value = emptySet()
    _optimisticChatMessages.value = emptyList()
    _activeInAppBubble.value = null
    _activeChatPeer.value = null
    _selectedPlaylistId.value = null
    _inspectedFollowUserId.value = null
    lastAutoTokenHealAtMs = 0L
    if (!cleanUid.isNullOrBlank()) {
      appContext?.let { ctx ->
        NotificationDispatchGuard.setLastActiveUserId(ctx, cleanUid)
      }
      bootstrapCloudProfile(cleanUid)
    }
    syncPushNotificationRegistration()
  }

  private fun <T> Flow<T>.asSafeUiState(label: String): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        emit(UiState.Error(rootError.message ?: "$label yüklenemedi"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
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

  private val _lyricsState = MutableStateFlow<UiState<TrackLyrics?>>(UiState.Success(null))
  val lyricsState: StateFlow<UiState<TrackLyrics?>> = _lyricsState.asStateFlow()

  private val _openNowPlayingNonce = MutableStateFlow(0)
  val openNowPlayingNonce: StateFlow<Int> = _openNowPlayingNonce.asStateFlow()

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

  private val _activeChatPeer = MutableStateFlow<PublicProfile?>(null)
  val activeChatPeer: StateFlow<PublicProfile?> = _activeChatPeer.asStateFlow()
  private val _optimisticChatMessages = MutableStateFlow<List<DirectChatMessage>>(emptyList())

  private val _inspectedFollowUserId = MutableStateFlow<String?>(null)
  val inspectedFollowUserId: StateFlow<String?> = _inspectedFollowUserId.asStateFlow()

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
  private var inMemoryBaselineReady: Boolean = false
  private val inMemorySeenNotificationIds = mutableSetOf<String>()
  private var lastAutoTokenHealAtMs: Long = 0L
  private var openChatBaselinePeerId: String? = null
  private val seenOpenChatMessageIds = mutableSetOf<String>()
  private val hydratedLikeCheckIds = mutableSetOf<String>()
  private val excludedVideoIdsPerTrack = mutableMapOf<String, MutableSet<String>>()
  private val autoFallbackAttemptsPerTrack = mutableMapOf<String, Int>()
  private var lastHistoryRecordedTrackId: String? = null
  private var lastHistoryRecordedAtMs: Long = 0L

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
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowing(uid)
        } else {
          localLibraryDao.observeFollowing().map { list -> list.map { it.toFollowConnection() } }
        }
      }
      .asSafeUiState("following")

  val followersState: StateFlow<UiState<List<FollowConnection>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) firestoreRepo.observeFollowers(uid)
        else flowOf(emptyList())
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
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) firestoreRepo.observeOutgoingRequestKeys(uid)
        else flowOf(emptySet())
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
    combine(_inspectedFollowUserId, _currentUserIdFlow) { targetId, uid ->
      targetId to uid
    }
      .flatMapLatest { (targetId, uid) ->
        if (targetId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowing(targetId)
        } else {
          localLibraryDao.observeFollowing().map { list -> list.map { it.toFollowConnection() } }
        }
      }
      .asSafeUiState("inspectedFollowing")

  val inspectedFollowersState: StateFlow<UiState<List<FollowConnection>>> =
    combine(_inspectedFollowUserId, _currentUserIdFlow) { targetId, uid ->
      targetId to uid
    }
      .flatMapLatest { (targetId, uid) ->
        if (targetId.isNullOrBlank()) {
          flowOf(emptyList())
        } else if (!uid.isNullOrBlank()) {
          firestoreRepo.observeFollowers(targetId)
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
                  VizyonChatHideHelper.isChatHidden(ctx, activeUid, peer, thread.lastMessageAtMillis)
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
                  VizyonChatHideHelper.isChatHidden(ctx, uid, latest.peerId, latest.createdAtMs)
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

  val activeChatMessagesState: StateFlow<UiState<List<DirectChatMessage>>> =
    combine(
      combine(_activeChatPeer, _currentUserIdFlow) { peer, uid -> peer to uid }
        .flatMapLatest { (peer, uid) ->
          val rawPeerId = peer?.userId?.ifBlank { peer.id }.orEmpty()
          if (peer == null || rawPeerId.isBlank()) {
            flowOf(emptyList())
          } else {
            val peerId = sanitizeFirestoreId(rawPeerId)
            if (!uid.isNullOrBlank()) {
              val chatId = buildDirectChatId(uid, peerId)
              firestoreRepo.observeChatMessages(chatId, uid)
            } else {
              val chatId = buildDirectChatId("local", peerId)
              localLibraryDao.observeDirectMessagesForChat(chatId)
                .map { list -> list.map { it.toDirectChatMessage() } }
            }
          }
        },
      _optimisticChatMessages,
      _activeChatPeer,
      _currentUserIdFlow,
      _chatHideTrigger
    ) { confirmed, optimistic, peer, uidRaw, _ ->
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
    }.asSafeUiState("activeChatMessages")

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
            blockedIdSetFlow
          ) { list, blockedIds ->
            list.filterNot { item ->
              item.actionType == ActivityActionType.LISTENING.name ||
                (item.userId.isNotBlank() && sanitizeFirestoreId(item.userId) in blockedIds)
            }
          }
        } else {
          combine(
            localLibraryDao.observeActivityFeed(),
            blockedIdSetFlow
          ) { list, blockedIds ->
            list.filterNot { it.actionType == ActivityActionType.LISTENING.name }
              .map { it.toActivityFeedItem() }
              .filterNot { it.userId.isNotBlank() && sanitizeFirestoreId(it.userId) in blockedIds }
          }
        }
      }
      .asSafeUiState("activityFeed")

  val storiesState: StateFlow<UiState<List<MusicStoryItem>>> =
    _currentUserIdFlow
      .flatMapLatest { uid ->
        if (!uid.isNullOrBlank()) {
          combine(
            firestoreRepo.observePublicStories(uid),
            blockedIdSetFlow
          ) { list, blockedIds ->
            val now = System.currentTimeMillis()
            list.filter { story ->
              (story.expiresAtMillis == 0L || story.expiresAtMillis > now) &&
                (story.userId.isBlank() || sanitizeFirestoreId(story.userId) !in blockedIds)
            }
          }
        } else {
          combine(
            localLibraryDao.observeStories(),
            blockedIdSetFlow
          ) { list, blockedIds ->
            val now = System.currentTimeMillis()
            list.map { it.toMusicStoryItem() }.filter { story ->
              (story.expiresAtMillis == 0L || story.expiresAtMillis > now) &&
                (story.userId.isBlank() || sanitizeFirestoreId(story.userId) !in blockedIds)
            }
          }
        }
      }
      .asSafeUiState("stories")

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
      combine(_currentUserIdFlow, activityFeedState) { uid, st ->
        uid to st
      }.collect { (uid, st) ->
        if (uid.isNullOrBlank()) return@collect
        val items = (st as? UiState.Success)?.data ?: return@collect
        val unhydrated =
          items.map { sanitizeFirestoreId(it.id) }
            .filter { it.isNotBlank() && it !in hydratedLikeCheckIds }
            .take(35)
        if (unhydrated.isNotEmpty()) {
          hydratedLikeCheckIds.addAll(unhydrated)
          val liked = firestoreRepo.fetchLikedActivityIds(uid, unhydrated)
          if (liked.isNotEmpty()) {
            _likedActivityIdsInSession.value = _likedActivityIdsInSession.value + liked
          }
        }
      }
    }
    refreshCatalog()
    viewModelScope.launch {
      appearancePrefs.configFlow
        .map { it.favoriteGenres }
        .distinctUntilChanged()
        .collect { genres ->
          if (genres.isNotEmpty()) {
            refreshCatalog(genres)
          }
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
      playTrack(track, queue)
    }
    startRealtimeNotificationDispatcher()
    startActiveChatReceiveChimeWatcher()
    viewModelScope.launch {
      combine(_currentUserIdFlow, userProfileState, appearanceState) { uid, st, cfg ->
        Triple(uid, st, cfg)
      }.collect { (uid, st, cfg) ->
        if (uid.isNullOrBlank()) return@collect
        val profile = (st as? UiState.Success)?.data ?: return@collect
        val pushAllowed = cfg.notificationsEnabled && cfg.backgroundNotifServiceEnabled
        val needsHeal = pushAllowed && (profile.fcmToken.isBlank() || !profile.fcmPushEnabled)
        val now = System.currentTimeMillis()
        if (needsHeal && now - lastAutoTokenHealAtMs > 20_000L) {
          lastAutoTokenHealAtMs = now
          syncPushNotificationRegistration(cfg)
        }
      }
    }
  }

  private fun startRealtimeNotificationDispatcher() {
    viewModelScope.launch {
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
            Log.w(TAG, "Notification observer interrupted (attempt=$attempt), reconnecting...", cause)
            val backoffMs = (2_000L * (attempt + 1L)).coerceAtMost(20_000L)
            delay(backoffMs)
            true
          }
        }
        .catch { error -> Log.w(TAG, "Notification observer terminated", error) }
        .collect { list ->
          processIncomingNotifications(list)
        }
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
    val uid = currentUserId ?: return
    viewModelScope.launch {
      firestoreRepo.markDirectChatRead(uid, cleanPeerId, readAtMillis)
    }
  }

  private fun syncPushNotificationRegistration(cfgOverride: AppAppearanceConfig? = null) {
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
          fcmPushEnabled = true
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
        NotificationDispatchGuard.markBaselineSeen(ctx, uidKey, filteredList.map { it.id })
        return
      }
      if (!NotificationDispatchGuard.isNotificationsEnabled(ctx) || !appearanceState.value.notificationsEnabled) {
        return
      }
      val isInitialProcessBatch = !inMemoryBaselineReady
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
        if (isInitialProcessBatch && newNotif.sent) {
          NotificationDispatchGuard.markNotificationSeen(ctx, uidKey, newNotif.id)
          return@forEach
        }
        if (_isAppInForeground.value) {
          NotificationDispatchGuard.markNotificationSeen(ctx, uidKey, newNotif.id)
          val dedupSenderKey = newNotif.senderId.ifBlank { VizyonNotificationHelper.cleanDisplayNameOnly(newNotif.senderName) }
          val dedupBody = VizyonNotificationHelper.sanitizeNotificationMessage(newNotif)
          val sentTimeMs = newNotif.createdAt?.toDate()?.time ?: System.currentTimeMillis()
          NotificationDispatchGuard.recordContentDispatched(ctx, uidKey, dedupSenderKey, nType.name, dedupBody, sentTimeMs)
          presentInAppBubbleIfAllowed(newNotif)
        } else {
          // Cross-channel content dedup: skip system notification if FCM already posted this same notification
          val dedupSenderKey = newNotif.senderId.ifBlank { VizyonNotificationHelper.cleanDisplayNameOnly(newNotif.senderName) }
          val dedupBody = VizyonNotificationHelper.sanitizeNotificationMessage(newNotif)
          val sentTimeMs = newNotif.createdAt?.toDate()?.time ?: System.currentTimeMillis()
          if (NotificationDispatchGuard.wasContentRecentlyDispatched(ctx, uidKey, dedupSenderKey, nType.name, dedupBody, sentTimeMs)) {
            NotificationDispatchGuard.markNotificationSeen(ctx, uidKey, newNotif.id)
            return@forEach
          }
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

  private fun bootstrapCloudProfile(uid: String) {
    viewModelScope.launch {
      val fbUser = Firebase.auth.currentUser
      val localProfile = runCatching { appearancePrefs.localProfileFlow.first() }.getOrNull()
      val config = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
      val recentTracks = appearancePrefs.currentRecentTracks()

      val remoteProfile = firestoreRepo.fetchUserProfileOnce(uid).getOrNull()
      if (remoteProfile != null && remoteProfile.onboardingCompleted && !(config?.onboardingCompleted ?: false)) {
        // Reinstall / new-device cloud recovery!
        appearancePrefs.restoreFromCloudUserProfile(remoteProfile)
        if (remoteProfile.securityPasscodeHash.isNotBlank() && (remoteProfile.lockOnLaunch || !remoteProfile.rememberMe)) {
          _isVaultLocked.value = true
        }
        val restoredCfg = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
        syncPushNotificationRegistration(restoredCfg)
        refreshCatalog(remoteProfile.favoriteGenres, AppLanguage.entries.firstOrNull { it.name == remoteProfile.preferredLanguage } ?: AppLanguage.TURKISH)
        notifyUser("Hoş geldin ${remoteProfile.displayName}! Bulut verilerin ve ayarların geri yüklendi.")
        return@launch
      }

      val preferredName =
        localProfile?.displayName?.takeIf { it.isNotBlank() && it != "Vizyon Dinleyicisi" }
          ?: fbUser?.displayName?.takeIf { it.isNotBlank() }
          ?: "Vizyon Dinleyicisi"
      val preferredAvatar =
        config?.cloudAvatarDataUrl?.takeIf { it.isNotBlank() }
          ?: fbUser?.photoUrl?.toString().orEmpty()
      val (passHash, passSalt) = appearancePrefs.currentVaultPasscodePair()
      var cachedToken = appContext?.let { NotificationDispatchGuard.getCachedFcmToken(it) }.orEmpty()
      val pushEnabledFlag =
        (config?.notificationsEnabled ?: true) && (config?.backgroundNotifServiceEnabled ?: true)
      if (pushEnabledFlag && cachedToken.isBlank()) {
        val freshToken =
          runCatching {
            @Suppress("DEPRECATION")
            FirebaseMessaging.getInstance().token.await()
          }.getOrNull()?.trim().orEmpty()
        if (freshToken.isNotBlank()) {
          cachedToken = freshToken
          appContext?.let { NotificationDispatchGuard.cacheFcmToken(it, freshToken) }
        }
      }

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
      syncPushNotificationRegistration(config)

      if (remoteProfile != null && (config?.onboardingCompleted == true)) {
        // Sync latest local setup or photo to cloud if user finished onboarding before Google sign-in
        val backupMap = mutableMapOf<String, Any>()
        if (passHash.isNotBlank() && passSalt.isNotBlank() && remoteProfile.securityPasscodeHash.isBlank()) {
          backupMap["securityPasscodeHash"] = passHash
          backupMap["securityPasscodeSalt"] = passSalt
          backupMap["rememberMe"] = config.rememberMe
          backupMap["lockOnLaunch"] = config.lockOnLaunch
        }
        if (preferredAvatar.startsWith("data:image/") && remoteProfile.photoUrl != preferredAvatar) {
          backupMap["photoUrl"] = preferredAvatar
        }
        if (recentTracks.isNotEmpty() && remoteProfile.recentTracks.isEmpty()) {
          backupMap["recentTracks"] = recentTracks.take(5).map { it.toFirestoreMap() }
        }
        if (!remoteProfile.onboardingCompleted) {
          backupMap["onboardingCompleted"] = true
          backupMap["preferredThemeMode"] = config.themeMode.name
          backupMap["preferredAccentPalette"] = config.accentPalette.name
          backupMap["preferredCornerDensity"] = config.cornerDensity.name
          backupMap["preferredLanguage"] = config.preferredLanguage.name
          backupMap["chatPrivacy"] = config.chatPrivacy.name
          backupMap["defaultStoryTheme"] = config.defaultStoryTheme.name
        }
        if (backupMap.isNotEmpty()) {
          firestoreRepo.updateCloudBackupFields(uid, backupMap)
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
      val latestCfg = runCatching { appearancePrefs.configFlow.first() }.getOrNull()
      syncPushNotificationRegistration(latestCfg)
      refreshCatalog(favoriteGenres, preferredLanguage)
      notifyUser("Stüdyo kurulumu tamamlandı, hoş geldin!")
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
          }
        }
        playerManager.resetAllForAccountDeletion()
        if (!uid.isNullOrBlank()) {
          val res = firestoreRepo.deleteAllUserDataAndAccount(uid)
          val err = res.exceptionOrNull()
          if (err is FirebaseAuthRecentLoginRequiredException) {
            _isDeletingAccount.value = false
            notifyUser("Güvenlik doğrulaması için lütfen Google hesabınla yeniden oturum aç.")
            onReauthRequired()
            return@launch
          }
          if (res.isFailure) {
            _isDeletingAccount.value = false
            notifyUser(err?.localizedMessage ?: "Hesap silinemedi")
            return@launch
          }
        }
        localLibraryDao.clearAllUserData()
        appearancePrefs.resetAllForAccountDeletion()
        notifyUser("Hesabın ve tüm verilerin kalıcı olarak silindi.")
        onCompleted()
      } finally {
        _isDeletingAccount.value = false
      }
    }
  }

  private suspend fun buildPersonalizedGenrePreferences(
    settingsGenres: List<String> = appearanceState.value.favoriteGenres
  ): List<String> {
    val resolvedSettingsGenres =
      settingsGenres.ifEmpty {
        runCatching { appearancePrefs.configFlow.first().favoriteGenres }.getOrDefault(emptyList())
      }
    val validCategoryLabels = MusicCategory.entries.map { it.label }.toSet()
    val historyRows = runCatching { localLibraryDao.getTopPlaybackHistory(60) }.getOrDefault(emptyList())
    val historyScoreByGenre = mutableMapOf<String, Int>()
    historyRows.forEach { entry ->
      val tag = entry.categoryTag.trim()
      if (tag.isNotBlank() && tag in validCategoryLabels) {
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
    isAutoRefresh: Boolean = false
  ) {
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
        val personalizedGenres = buildPersonalizedGenrePreferences(preferredGenres)
        val (tracks, artists, status) =
          hybridMusicRepo.loadHomeCatalog(personalizedGenres, preferredLanguage, showcaseSeed = launchSeed)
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

  fun playTrack(track: MusicTrack, queue: List<MusicTrack> = listOf(track)) {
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
    _openNowPlayingNonce.value += 1
    viewModelScope.launch {
      val updatedRecent = appearancePrefs.recordRecentTrack(initialTrack)
      recordTrackInLocalHistory(initialTrack)
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        val cfg = appearanceState.value
        val profile = (userProfileState.value as? UiState.Success)?.data
        val shareAllowed = cfg.shareListeningActivity && (profile?.shareActivity ?: true)
        if (shareAllowed) {
          firestoreRepo.updateLiveListeningStatus(uid, initialTrack, updatedRecent)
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
                firestoreRepo.updateLiveListeningStatus(uid, result.track, updatedRecent)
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

  fun onHostResumed() {
    _isAppInForeground.value = true
    playerManager.onHostResumed()
    checkAndAutoRefreshDiscover()
    appContext?.let { ctx ->
      StudioSoundEngine.warmup(ctx)
      FcmWorkerWakeHelper.initContext(ctx)
    }
    syncPushNotificationRegistration()
    if (appearanceState.value.notificationsEnabled && appearanceState.value.backgroundNotifServiceEnabled) {
      FcmWorkerWakeHelper.pingWakeAsync()
    }
    val uid = currentUserId
    if (!uid.isNullOrBlank()) {
      viewModelScope.launch {
        val latest = firestoreRepo.fetchLatestNotificationsOnce(uid)
        if (latest.isNotEmpty()) {
          processIncomingNotifications(latest)
        }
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

    if (!isFollowing && target.requireFollowApproval) {
      if (hasPendingFollowRequestTo(targetId)) {
        notifyUser("Bu kullanıcıya zaten takip isteği gönderdin.")
        return
      }
      viewModelScope.launch {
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
          notifyUser(it.localizedMessage ?: "Takip isteği gönderilemedi.")
        }
      }
      return
    }

    viewModelScope.launch {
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
        .onFailure { notifyUser(it.localizedMessage ?: "İşlem başarısız") }
    }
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
      if (firestoreRepo.isBlockedByPeer(uid, safePeerId)) {
        notifyUser("Bu kişi tarafından engellendiniz.")
        return@launch
      }
      StudioSoundEngine.playMessageSendChime(appContext)
      firestoreRepo.sendMessageRequest(
        requesterId = uid,
        requesterName = myName,
        requesterHandle = myHandle,
        requesterAvatarUrl = myAvatar,
        recipientId = safePeerId,
        previewText = previewText,
        messageType = messageType,
        audioBase64 = audioBase64,
        audioDurationMs = audioDurationMs
      ).onSuccess {
        notifyUser("${peer.displayName} kullanıcısına mesaj isteği gönderildi!")
        firestoreRepo.sendNotification(
          recipientUserId = safePeerId,
          senderId = uid,
          senderName = myName,
          senderHandle = myHandle,
          senderAvatarUrl = myAvatar,
          type = NotificationType.MESSAGE_REQUEST,
          message =
            if (messageType == DirectMessageType.VOICE) "Sana sesli mesaj isteği gönderdi."
            else previewText.trim().ifBlank { "Sana mesaj isteği gönderdi." }.take(120),
          targetType = "REQUESTS",
          targetId = uid
        ).onFailure { err ->
          Log.w(TAG, "MessageRequest notification write failed for peer=$safePeerId", err)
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

  fun inspectFollowLists(userId: String) {
    if (userId.isBlank()) return
    _inspectedFollowUserId.value = sanitizeFirestoreId(userId)
  }

  fun closeInspectFollowLists() {
    _inspectedFollowUserId.value = null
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
    _activeChatPeer.value = found
    markActiveChatRead(safeId)
  }

  fun closeDirectChat() {
    _activeChatPeer.value = null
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
    val me = (userProfileState.value as? UiState.Success)?.data
    val myName = me?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val selfUid = currentUserId ?: "local"
    val chatId = buildDirectChatId(selfUid, peerId)
    val msgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        if (firestoreRepo.isBlockedByPeer(activeUid, peerId)) {
          notifyUser("Bu kişi tarafından engellendiniz.")
          return@launch
        }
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
        ).onFailure {
          _optimisticChatMessages.value = _optimisticChatMessages.value.filterNot { m -> m.id == msgId }
          notifyUser(it.localizedMessage ?: "Çıkartma gönderilemedi")
        }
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
    val msgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, authorId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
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
          trackTitle = story.trackTitle,
          artistName = story.artistName,
          albumArtUrl = story.albumArtUrl,
          createdAt = Timestamp.now(),
          updatedAt = Timestamp.now()
        )
        _optimisticChatMessages.value = _optimisticChatMessages.value + optimisticMsg
        StudioSoundEngine.playMessageSendChime(appContext)
        firestoreRepo.sendDirectMessage(
          senderId = activeUid,
          senderName = myName,
          senderHandle = myHandle,
          senderAvatarUrl = myAvatar,
          peer = authorPeer,
          text = cleanText,
          messageType = DirectMessageType.STORY_REPLY,
          storyId = story.id,
          storyOwnerId = story.userId,
          storyOwnerName = story.userName,
          storyTheme = story.cardTheme,
          storyNote = story.note,
          messageId = msgId
        ).onFailure {
          _optimisticChatMessages.value = _optimisticChatMessages.value.filterNot { m -> m.id == msgId }
          notifyUser(it.localizedMessage ?: "Hikaye yanıtı gönderilemedi")
        }
      }
    }
  }

  fun toggleStoryLike(story: MusicStoryItem) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    val publicProfile = PublicProfile(
      userId = profile?.userId?.ifBlank { currentUserId.orEmpty() } ?: currentUserId.orEmpty(),
      displayName = profile?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi",
      handle = profile?.handle?.ifBlank { "@vizyon" } ?: "@vizyon",
      photoUrl = profile?.photoUrl?.ifBlank { resolvedCurrentUserAvatar() } ?: resolvedCurrentUserAvatar()
    )
    viewModelScope.launch {
      firestoreRepo.toggleStoryLike(story, publicProfile)
        .onSuccess { liked ->
          notifyUser(if (liked) "Hikaye beğenildi ❤️" else "Hikaye beğenisi kaldırıldı")
        }
        .onFailure { notifyUser(it.localizedMessage ?: "İşlem başarısız") }
    }
  }

  fun toggleMessageReaction(message: DirectChatMessage, emoji: String) {
    val chatId = message.chatId
    val messageId = message.id
    if (chatId.isBlank() || messageId.isBlank()) return
    viewModelScope.launch {
      firestoreRepo.toggleMessageReaction(chatId, messageId, emoji)
        .onFailure { notifyUser(it.localizedMessage ?: "Tepki eklenemedi") }
    }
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
    val msgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        if (firestoreRepo.isBlockedByPeer(activeUid, peerId)) {
          notifyUser("Bu kişi tarafından engellendiniz.")
          return@launch
        }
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
            firestoreRepo.sendNotification(
              recipientUserId = peerId,
              senderId = activeUid,
              senderName = myName,
              senderHandle = myHandle,
              senderAvatarUrl = myAvatar,
              type = NotificationType.MESSAGE,
              trackId = attachedTrack?.trackId.orEmpty(),
              trackTitle = attachedTrack?.title.orEmpty(),
              message = cleanText.take(120),
              targetType = "CHAT",
              targetId = activeUid
            ).onFailure { err ->
              Log.w(TAG, "DirectMessage notification write failed for peer=$peerId", err)
            }
          }
          .onFailure {
            _optimisticChatMessages.value = _optimisticChatMessages.value.filterNot { m -> m.id == msgId }
            notifyUser(it.localizedMessage ?: "Mesaj gönderilemedi")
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
            messageType = if (attachedTrack != null) DirectMessageType.TRACK.name else DirectMessageType.TEXT.name,
            trackId = attachedTrack?.trackId.orEmpty(),
            trackTitle = attachedTrack?.title.orEmpty(),
            artistName = attachedTrack?.artistName.orEmpty(),
            albumArtUrl = attachedTrack?.artworkUrl.orEmpty(),
            youtubeVideoId = attachedTrack?.youtubeVideoId.orEmpty(),
            source = attachedTrack?.source?.name.orEmpty()
          )
        )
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
    val msgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        if (firestoreRepo.isBlockedByPeer(activeUid, peerId)) {
          notifyUser("Bu kişi tarafından engellendiniz.")
          return@launch
        }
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
            notifyUser("${peer.displayName} adlı dinleyiciye şarkı gönderildi!")
            firestoreRepo.sendNotification(
              recipientUserId = peerId,
              senderId = activeUid,
              senderName = myName,
              senderHandle = myHandle,
              senderAvatarUrl = myAvatar,
              type = NotificationType.MESSAGE,
              trackId = track.trackId,
              trackTitle = track.title,
              message = cleanText.take(120),
              targetType = "CHAT",
              targetId = activeUid
            ).onFailure { err ->
              Log.w(TAG, "Track DM notification write failed for peer=$peerId", err)
            }
          }
          .onFailure {
            _optimisticChatMessages.value = _optimisticChatMessages.value.filterNot { m -> m.id == msgId }
            notifyUser(it.localizedMessage ?: "Şarkı gönderilemedi")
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
        notifyUser("${peer.displayName} adlı dinleyiciye şarkı gönderildi!")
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
    val msgId = sanitizeFirestoreId("msg_${UUID.randomUUID().toString().take(12)}")

    viewModelScope.launch {
      val activeUid = currentUserId.takeIf { !it.isNullOrBlank() } ?: firestoreRepo.currentUserIdOrNull()
      appContext?.let { ctx ->
        val uid = activeUid ?: "local"
        VizyonChatHideHelper.unhideChatThread(ctx, uid, peerId)
        _chatHideTrigger.value = System.currentTimeMillis()
      }
      if (activeUid != null) {
        if (firestoreRepo.isBlockedByPeer(activeUid, peerId)) {
          notifyUser("Bu kişi tarafından engellendiniz.")
          return@launch
        }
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
            firestoreRepo.sendNotification(
              recipientUserId = peerId,
              senderId = activeUid,
              senderName = myName,
              senderHandle = myHandle,
              senderAvatarUrl = myAvatar,
              type = NotificationType.VOICE_MESSAGE,
              message = cleanText.take(120),
              targetType = "CHAT",
              targetId = activeUid
            ).onFailure { err ->
              Log.w(TAG, "Voice DM notification write failed for peer=$peerId", err)
            }
          }
          .onFailure {
            _optimisticChatMessages.value = _optimisticChatMessages.value.filterNot { m -> m.id == msgId }
            notifyUser(it.localizedMessage ?: "Sesli mesaj gönderilemedi")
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
            messageType = DirectMessageType.VOICE.name,
            audioBase64 = audioBase64,
            audioDurationMs = durationMs
          )
        )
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
      VizyonChatHideHelper.hideChatThread(ctx, uid, safePeerId)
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
    val userHandle = profile?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val avatar = resolvedCurrentUserAvatar()
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .publishActivity(
            userId = uid,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            actionType = ActivityActionType.SHARED_TRACK,
            track = track,
            note = note
          )
          .onSuccess { notifyUser("Akışta paylaşıldı!") }
          .onFailure { notifyUser(it.localizedMessage ?: "Paylaşılamadı") }
      } else {
        localLibraryDao.insertActivity(
          LocalActivityEntity(
            id = sanitizeFirestoreId("act_${UUID.randomUUID().toString().take(12)}"),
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
            note = note.trim().take(240),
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
      val uid = currentUserId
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
          .onFailure {
            _likedActivityIdsInSession.value =
              if (wasLiked) _likedActivityIdsInSession.value + safeId
              else _likedActivityIdsInSession.value - safeId
            notifyUser(it.localizedMessage ?: "Beğeni güncellenemedi")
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
      val uid = currentUserId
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
          .onFailure { notifyUser(it.localizedMessage ?: "Yorum gönderilemedi") }
      } else {
        val safeId = sanitizeFirestoreId(activity.id)
        localLibraryDao.insertActivityComment(
          LocalActivityCommentEntity(
            id = sanitizeFirestoreId("cmt_${UUID.randomUUID().toString().take(12)}"),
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
    val myHandle = me?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val myAvatar = resolvedCurrentUserAvatar()
    val cleanNote = quoteNote.trim().take(240)
    viewModelScope.launch {
      val uid = currentUserId
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .repostActivityItem(
            original = original,
            userId = uid,
            userName = myName,
            userHandle = myHandle,
            userAvatarUrl = myAvatar,
            quoteNote = cleanNote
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
          .onFailure { notifyUser(it.localizedMessage ?: "Yeniden paylaşılamadı") }
      } else {
        localLibraryDao.insertActivity(
          LocalActivityEntity(
            id = sanitizeFirestoreId("act_${UUID.randomUUID().toString().take(12)}"),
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
    val uid = currentUserId
    val isOwner = event.userId == "local" || (!uid.isNullOrBlank() && event.userId == uid)
    if (!isOwner) {
      notifyUser("Yalnızca kendi paylaşımlarını silebilirsin.")
      return
    }
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .deleteActivityItem(uid, event.id)
          .onSuccess { notifyUser("Paylaşım silindi.") }
          .onFailure { notifyUser(it.localizedMessage ?: "Paylaşım silinemedi") }
      } else {
        localLibraryDao.deleteCommentsForActivity(event.id)
        localLibraryDao.deleteActivity(event.id)
        notifyUser("Paylaşım silindi.")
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
        firestoreRepo.updateLiveListeningStatus(uid, track, updatedRecent)
      }
    }
  }

  fun publishStory(track: MusicTrack, note: String, theme: StoryCardTheme) {
    val profile = (userProfileState.value as? UiState.Success)?.data
    val userName = profile?.displayName?.ifBlank { "Vizyon Dinleyicisi" } ?: "Vizyon Dinleyicisi"
    val userHandle = profile?.handle?.ifBlank { "@vizyon" } ?: "@vizyon"
    val avatar = resolvedCurrentUserAvatar()
    val cleanNote = note.trim().take(140)
    val expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L

    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo
          .publishStory(
            userId = uid,
            userName = userName,
            userHandle = userHandle,
            userAvatarUrl = avatar,
            track = track,
            note = cleanNote,
            cardTheme = theme
          )
          .onSuccess { notifyUser("Hikayen paylaşıldı!") }
          .onFailure { notifyUser(it.localizedMessage ?: "Hikaye paylaşılamadı") }
      } else {
        localLibraryDao.insertStory(
          LocalStoryEntity(
            id = sanitizeFirestoreId("story_${UUID.randomUUID().toString().take(12)}"),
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
    val uid = currentUserId
    viewModelScope.launch {
      if (!uid.isNullOrBlank()) {
        firestoreRepo.deleteStory(uid, storyId)
      } else {
        localLibraryDao.deleteStory(storyId)
      }
      notifyUser("Hikaye kaldırıldı")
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
    if (firestoreRepo.isBlockedByPeer(activeUid, peerId)) {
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
      notifyUser("${resolvedPeer.displayName.ifBlank { "Dinleyici" }} adlı kişiye yanıt gönderildi ✓✓")
      Result.success(Unit)
    } else {
      val err = sendRes.exceptionOrNull()
      notifyUser(err?.localizedMessage ?: "Yanıt gönderilemedi.")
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
  }
}
