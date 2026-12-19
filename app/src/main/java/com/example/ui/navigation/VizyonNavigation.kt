package com.example.ui.navigation

import android.webkit.WebView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.DirectMessageType
import com.example.model.MusicStoryItem
import com.example.model.MusicTrack
import com.example.model.PlaylistCoverStyle
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.model.groupStoriesByUser
import com.example.model.sanitizeFirestoreId
import com.example.ads.VizyonAdMobManager
import com.example.ads.findHostActivity
import com.example.notifications.VizyonNotificationHelper
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.AnimatedWaveformBackdrop
import com.example.ui.components.BlockUserConfirmDialog
import com.example.ui.components.DataSafetyModalSheet
import com.example.ui.components.DirectChatThreadSheet
import com.example.ui.components.FollowConnectionsModalSheet
import com.example.ui.components.InAppNotificationBubble
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.NotificationInboxSheet
import com.example.ui.components.NowPlayingModal
import com.example.ui.components.ReportUserDialog
import com.example.ui.components.RequestsModalSheet
import com.example.ui.components.ShareTrackDialog
import com.example.ui.components.StoryStudioSheet
import com.example.ui.components.StoryViewerOverlay
import com.example.ui.components.VaultUnlockDialog
import com.example.ui.components.VizyonStatusToastPill
import com.example.ui.components.rememberSharedYouTubeWebView
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.ArtistProfileScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SocialFeedScreen
import com.example.ui.viewmodel.HomeCatalogData
import com.example.ui.viewmodel.VizyonMainViewModel
import kotlinx.serialization.Serializable

private data class BlockTargetUser(
  val userId: String,
  val displayName: String,
  val handle: String,
  val avatarUrl: String
)

private data class ReportTargetUser(
  val targetUserId: String,
  val targetType: String,
  val targetId: String,
  val displayName: String,
  val handle: String = "",
  val avatarUrl: String = ""
)

@Serializable object DiscoverRoute
@Serializable object SearchRoute
@Serializable object SocialFeedRoute
@Serializable object LibraryRoute
@Serializable object StudioRoute

private data class TopNavItem(
  val route: Any,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector
)

private fun tabOrderFor(dest: NavDestination?): Int =
  when {
    dest == null -> 0
    dest.hasRoute<DiscoverRoute>() -> 0
    dest.hasRoute<SearchRoute>() -> 1
    dest.hasRoute<SocialFeedRoute>() -> 2
    dest.hasRoute<LibraryRoute>() -> 3
    dest.hasRoute<StudioRoute>() -> 4
    else -> 0
  }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VizyonMainShell(
  currentUserId: String?,
  firebaseUserEmail: String? = null,
  viewModel: VizyonMainViewModel,
  onSignedOut: () -> Unit
) {
  val context = LocalContext.current
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination

  val appearance by viewModel.appearanceState.collectAsStateWithLifecycle()
  val catalogState by viewModel.catalogState.collectAsStateWithLifecycle()
  val searchState by viewModel.searchState.collectAsStateWithLifecycle()
  val searchSuggestions by viewModel.searchSuggestionsState.collectAsStateWithLifecycle()
  val artistDetailState by viewModel.artistDetailState.collectAsStateWithLifecycle()
  val userProfileState by viewModel.userProfileState.collectAsStateWithLifecycle()
  val favoritesState by viewModel.favoritesState.collectAsStateWithLifecycle()
  val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
  val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
  val selectedPlaylistTracksState by viewModel.selectedPlaylistTracksState.collectAsStateWithLifecycle()
  val publicListenersState by viewModel.publicListenersState.collectAsStateWithLifecycle()
  val followingState by viewModel.followingState.collectAsStateWithLifecycle()
  val followersState by viewModel.followersState.collectAsStateWithLifecycle()
  val inspectedFollowUserId by viewModel.inspectedFollowUserId.collectAsStateWithLifecycle()
  val inspectedFollowInitialTab by viewModel.inspectedFollowInitialTab.collectAsStateWithLifecycle()
  val inspectedFollowingState by viewModel.inspectedFollowingState.collectAsStateWithLifecycle()
  val inspectedFollowersState by viewModel.inspectedFollowersState.collectAsStateWithLifecycle()
  val directChatsState by viewModel.directChatsState.collectAsStateWithLifecycle()
  val activeChatPeer by viewModel.activeChatPeer.collectAsStateWithLifecycle()
  val activeChatThread by viewModel.activeChatThreadState.collectAsStateWithLifecycle()
  val activeChatMessagesState by viewModel.activeChatMessagesState.collectAsStateWithLifecycle()
  val followedArtistsState by viewModel.followedArtistsState.collectAsStateWithLifecycle()
  val activityFeedState by viewModel.activityFeedState.collectAsStateWithLifecycle()
  val activityCommentsState by viewModel.activityCommentsState.collectAsStateWithLifecycle()
  val activityLikersState by viewModel.activityLikersState.collectAsStateWithLifecycle()
  val storiesState by viewModel.storiesState.collectAsStateWithLifecycle()
  val selfRecentTracks by viewModel.selfRecentTracksState.collectAsStateWithLifecycle()
  val playbackHistory by viewModel.playbackHistoryState.collectAsStateWithLifecycle()
  val isAutoRefreshingCatalog by viewModel.isAutoRefreshingCatalog.collectAsStateWithLifecycle()
  val pendingDeepLink by viewModel.pendingDeepLink.collectAsStateWithLifecycle()
  val likedActivityIds by viewModel.likedActivityIdsInSession.collectAsStateWithLifecycle()
  val likedStoryIds by viewModel.likedStoryIdsInSession.collectAsStateWithLifecycle()
  val artistFanPostsState by viewModel.artistFanPostsState.collectAsStateWithLifecycle()
  val notificationsState by viewModel.notificationsState.collectAsStateWithLifecycle()
  val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
  val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
  val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
  val openNowPlayingNonce by viewModel.openNowPlayingNonce.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
  val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
  val isVaultLocked by viewModel.isVaultLocked.collectAsStateWithLifecycle()
  val vaultUnlockError by viewModel.vaultUnlockError.collectAsStateWithLifecycle()
  val activeInAppBubble by viewModel.activeInAppBubble.collectAsStateWithLifecycle()
  val blockedUsersState by viewModel.blockedUsersState.collectAsStateWithLifecycle()
  val incomingFollowRequestsState by viewModel.incomingFollowRequestsState.collectAsStateWithLifecycle()
  val incomingMessageRequestsState by viewModel.incomingMessageRequestsState.collectAsStateWithLifecycle()
  val outgoingRequestKeys by viewModel.outgoingRequestKeysState.collectAsStateWithLifecycle()
  val pendingRequestsCount by viewModel.pendingRequestsCount.collectAsStateWithLifecycle()
  val unreadDirectChatsCount by viewModel.unreadDirectChatsCount.collectAsStateWithLifecycle()
  val pendingSendingMessageIds by viewModel.pendingSendingMessageIds.collectAsStateWithLifecycle()
  val failedMessageErrors by viewModel.failedMessageErrors.collectAsStateWithLifecycle()
  val chatErrorBanner by viewModel.chatErrorBanner.collectAsStateWithLifecycle()
  val isBlockedByActivePeer by viewModel.isBlockedByActivePeerState.collectAsStateWithLifecycle()
  val pendingInterstitial by viewModel.pendingInterstitialRequest.collectAsStateWithLifecycle()
  val canRequestAds by VizyonAdMobManager.canRequestAds.collectAsStateWithLifecycle()
  val feedNativeAds by VizyonAdMobManager.cachedNativeAds.collectAsStateWithLifecycle()
  val isNativeAdsLoading by VizyonAdMobManager.isNativeAdsLoading.collectAsStateWithLifecycle()
  val isAdPrivacyOptionsRequired by VizyonAdMobManager.isPrivacyOptionsRequired.collectAsStateWithLifecycle()

  var showNowPlaying by remember { mutableStateOf(false) }
  var showNotificationInbox by remember { mutableStateOf(false) }
  var showRequestsSheet by remember { mutableStateOf(false) }
  var showDataSafetySheet by remember { mutableStateOf(false) }
  var pendingBlockTarget by remember { mutableStateOf<BlockTargetUser?>(null) }
  var pendingReportTarget by remember { mutableStateOf<ReportTargetUser?>(null) }
  var playlistPickerTrack by remember { mutableStateOf<MusicTrack?>(null) }
  var shareDialogTrack by remember { mutableStateOf<MusicTrack?>(null) }
  var storyStudioTrackOverlay by remember { mutableStateOf<MusicTrack?>(null) }
  var activeStoryForViewer by remember { mutableStateOf<MusicStoryItem?>(null) }

  LaunchedEffect(Unit) {
    VizyonNotificationHelper.ensureChannel(context)
  }

  val isOnFeedTab = currentDest?.hasRoute<SocialFeedRoute>() == true
  LaunchedEffect(canRequestAds, isOnFeedTab, feedNativeAds.size) {
    if (canRequestAds) {
      VizyonAdMobManager.preloadInterstitial(context)
      if (isOnFeedTab || feedNativeAds.isEmpty()) {
        VizyonAdMobManager.ensureNativePoolPreloaded(context, desiredCount = 2)
      }
    }
  }

  LaunchedEffect(pendingInterstitial, isVaultLocked) {
    val pending = pendingInterstitial ?: return@LaunchedEffect
    if (isVaultLocked) {
      viewModel.onInterstitialAdCompleted(pending)
      return@LaunchedEffect
    }
    val hostActivity = context.findHostActivity()
    if (hostActivity != null) {
      VizyonAdMobManager.showInterstitialIfReady(hostActivity) {
        viewModel.onInterstitialAdCompleted(pending)
      }
    } else {
      viewModel.onInterstitialAdCompleted(pending)
    }
  }

  LaunchedEffect(isVaultLocked) {
    if (isVaultLocked) {
      showNowPlaying = false
      showNotificationInbox = false
      showRequestsSheet = false
      showDataSafetySheet = false
      playlistPickerTrack = null
      shareDialogTrack = null
      storyStudioTrackOverlay = null
      activeStoryForViewer = null
      pendingBlockTarget = null
      pendingReportTarget = null
      viewModel.closeDirectChat()
      viewModel.closeInspectFollowLists()
      viewModel.dismissInAppBubble()
    }
  }

  LaunchedEffect(openNowPlayingNonce, isVaultLocked) {
    if (!isVaultLocked && openNowPlayingNonce > 0 && playbackState.currentTrack != null) {
      showNowPlaying = true
    }
  }

  LaunchedEffect(pendingDeepLink, isVaultLocked) {
    if (!isVaultLocked && pendingDeepLink != null) {
      navController.navigate(SocialFeedRoute) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }
  }

  var activeStatusToast by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(snackbarMessage) {
    snackbarMessage?.takeIf { it.isNotBlank() }?.let {
      activeStatusToast = it
      viewModel.clearSnackbar()
    }
  }

  LaunchedEffect(playbackState.playbackMessage) {
    val msg = playbackState.playbackMessage
    if (!msg.isNullOrBlank() && !showNowPlaying) {
      activeStatusToast = msg
      viewModel.dismissPlaybackMessage()
    }
  }

  val isStoryOverlayVisible = activeStoryForViewer != null && !isVaultLocked
  var wasStoryOverlayVisible by remember { mutableStateOf(false) }
  LaunchedEffect(isStoryOverlayVisible) {
    if (isStoryOverlayVisible && !wasStoryOverlayVisible) {
      viewModel.pauseForStoryOverlay()
    } else if (!isStoryOverlayVisible && wasStoryOverlayVisible) {
      viewModel.resumeAfterStoryOverlay()
    }
    wasStoryOverlayVisible = isStoryOverlayVisible
  }

  val favoriteIds =
    ((favoritesState as? UiState.Success)?.data ?: emptyList())
      .map { sanitizeFirestoreId(it.trackId.ifBlank { it.id }) }
      .toSet()

  val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()

  val navItems = remember {
    listOf(
      TopNavItem(DiscoverRoute, "Keşfet", Icons.Rounded.Explore, Icons.Outlined.Explore),
      TopNavItem(SearchRoute, "Ara", Icons.Rounded.Search, Icons.Outlined.Search),
      TopNavItem(SocialFeedRoute, "Akış", Icons.Rounded.Groups, Icons.Outlined.Groups),
      TopNavItem(LibraryRoute, "Kitaplık", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
      TopNavItem(StudioRoute, "Profil", Icons.Rounded.Person, Icons.Outlined.Person)
    )
  }

  val profile = (userProfileState as? UiState.Success)?.data
  val userName = profile?.displayName ?: "Dinleyici"
  val effectiveUserPhoto =
    appearance.cloudAvatarDataUrl.ifBlank { profile?.photoUrl.orEmpty() }.ifBlank { appearance.localAvatarPath }
  val followingCount = (followingState as? UiState.Success)?.data?.size ?: 0
  val followersCount = (followersState as? UiState.Success)?.data?.size ?: 0
  val myFollowingIds =
    ((followingState as? UiState.Success)?.data ?: emptyList())
      .map { sanitizeFirestoreId(it.targetUserId.ifBlank { it.id }) }
      .toSet()
  val myFollowerIds =
    ((followersState as? UiState.Success)?.data ?: emptyList())
      .map { sanitizeFirestoreId(it.targetUserId.ifBlank { it.id }) }
      .toSet()
  val blockedUsers = (blockedUsersState as? UiState.Success)?.data.orEmpty()

  // Allocate one shared foreground WebView whenever a track is active so minimizing into the
  // compact MiniPlayer video viewport continues playback with zero interruption or overlap.
  val sharedWebView: WebView? =
    if (playbackState.currentTrack != null) {
      rememberSharedYouTubeWebView(
        initialVideoId = playbackState.activeVideoId,
        onAttachWebView = { viewModel.attachYouTubeWebView(it) },
        onIFrameReady = { viewModel.onYouTubeIFrameReady(it) },
        onIFrameStateChanged = { viewModel.onYouTubeIFrameStateChanged(it) },
        onIFrameProgress = { cur, dur -> viewModel.onYouTubeIFrameProgress(cur, dur) },
        onIFrameError = { viewModel.onYouTubeIFrameError(it) },
        onIFrameLoadFailure = { viewModel.onYouTubeIFrameLoadFailure(it) }
      )
    } else null

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 700.dp

    AnimatedWaveformBackdrop(
      currentStep = if (playbackState.isPlaying) 3 else 1,
      selectedGenreCount = appearance.favoriteGenres.size
    )

    Scaffold(
      containerColor = Color.Transparent,
      contentColor = MaterialTheme.colorScheme.onBackground,
      contentWindowInsets = if (activeChatPeer != null) WindowInsets.systemBars else WindowInsets.safeDrawing,
      bottomBar = {
        Column {
          if (sharedWebView != null && playbackState.currentTrack != null && !showNowPlaying && activeChatPeer == null && artistDetailState == null) {
            MiniPlayerBar(
              playbackState = playbackState,
              sharedWebView = sharedWebView,
              onIFrameLoadFailure = { viewModel.onYouTubeIFrameLoadFailure(it) },
              onRetryVideo = { viewModel.retryCurrentTrackVideo() },
              onExpandClick = {
                if (isVaultLocked) return@MiniPlayerBar
                val track = playbackState.currentTrack
                if (track != null) {
                  if (track.youtubeVideoId.isBlank() && playbackState.activeVideoId.isBlank()) {
                    viewModel.playTrack(track, playbackState.queue)
                  }
                  showNowPlaying = true
                }
              },
              onPlayPauseClick = { if (!isVaultLocked) viewModel.togglePlayPause() },
              onNextClick = { if (!isVaultLocked) viewModel.skipNext() },
              onDismissSwipe = { if (!isVaultLocked) viewModel.stopAndDismissPlayer() }
            )
          }

          if (!useRail) {
            val dockShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            Surface(
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
              shape = dockShape,
              tonalElevation = 0.dp,
              shadowElevation = 0.dp,
              modifier =
                Modifier.clip(dockShape)
                  .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.16f),
                    shape = dockShape
                  )
            ) {
              NavigationBar(
                containerColor = Color.Transparent,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars
              ) {
                navItems.forEach { item ->
                  val selected = currentDest?.hasRoute(item.route::class) == true
                  val socialAlertsCount = unreadNotificationCount + pendingRequestsCount + unreadDirectChatsCount
                  val showSocialBadge = item.route == SocialFeedRoute && socialAlertsCount > 0
                  NavigationBarItem(
                    selected = selected,
                    onClick = {
                      if (isVaultLocked) return@NavigationBarItem
                      navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                      }
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.primary,
                      indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                      unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    icon = {
                      if (showSocialBadge) {
                        BadgedBox(badge = { Badge { Text(socialAlertsCount.coerceAtMost(9).toString()) } }) {
                          Icon(
                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label
                          )
                        }
                      } else {
                        Icon(
                          imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                          contentDescription = item.label
                        )
                      }
                    },
                    modifier = Modifier.testTag("nav_tab_${item.label}"),
                    label = {
                      Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  )
                }
              }
            }
          }
        }
      }
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
            modifier = Modifier.fillMaxHeight()
          ) {
            navItems.forEach { item ->
              val selected = currentDest?.hasRoute(item.route::class) == true
              val socialAlertsCount = unreadNotificationCount + pendingRequestsCount + unreadDirectChatsCount
              val showSocialBadge = item.route == SocialFeedRoute && socialAlertsCount > 0
              NavigationRailItem(
                selected = selected,
                onClick = {
                  navController.navigate(item.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                colors = NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.primary,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                icon = {
                  if (showSocialBadge) {
                    BadgedBox(badge = { Badge { Text(socialAlertsCount.coerceAtMost(9).toString()) } }) {
                      Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label
                      )
                    }
                  } else {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label
                    )
                  }
                },
                label = {
                  Text(
                    text = item.label,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                  )
                }
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
          val navSlideSpec = tween<IntOffset>(durationMillis = 150, easing = smoothEase)
          val navEnterFade = tween<Float>(durationMillis = 150, easing = smoothEase)
          val navExitFade = tween<Float>(durationMillis = 100, easing = smoothEase)
          NavHost(
            navController = navController,
            startDestination = DiscoverRoute,
            enterTransition = {
              val dir = if (tabOrderFor(targetState.destination) >= tabOrderFor(initialState.destination)) 1 else -1
              slideInHorizontally(animationSpec = navSlideSpec) { fullWidth -> dir * (fullWidth / 32) } +
                fadeIn(animationSpec = navEnterFade)
            },
            exitTransition = {
              fadeOut(animationSpec = navExitFade)
            },
            popEnterTransition = {
              val dir = if (tabOrderFor(targetState.destination) >= tabOrderFor(initialState.destination)) 1 else -1
              slideInHorizontally(animationSpec = navSlideSpec) { fullWidth -> dir * (fullWidth / 32) } +
                fadeIn(animationSpec = navEnterFade)
            },
            popExitTransition = {
              fadeOut(animationSpec = navExitFade)
            }
          ) {
            composable<DiscoverRoute> {
              DiscoverScreen(
                catalogState = catalogState,
                userName = userName,
                userPhotoUrl = effectiveUserPhoto,
                unreadNotificationCount = unreadNotificationCount,
                preferredGenres = appearance.favoriteGenres,
                preferredLanguage = appearance.preferredLanguage,
                currentTrackId = playbackState.currentTrack?.trackId,
                isPlaying = playbackState.isPlaying,
                favoriteIds = favoriteIds,
                lastCatalogRefreshMs = appearance.lastCatalogRefreshMs,
                isAutoRefreshing = isAutoRefreshingCatalog,
                onRefresh = { viewModel.refreshCatalog() },
                onOpenNotifications = { showNotificationInbox = true },
                onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                onArtistClick = { artist ->
                  viewModel.openArtistProfile(artist.artistId, artist.name, artist.imageUrl)
                },
                onToggleFavorite = { viewModel.toggleFavorite(it) },
                onAddToQueue = { viewModel.addToQueue(it) },
                onOpenPlaylistPicker = { playlistPickerTrack = it },
                onShareTrack = { shareDialogTrack = it },
                onOpenStudio = {
                  navController.navigate(StudioRoute) { launchSingleTop = true }
                }
              )
            }
            composable<SearchRoute> {
              SearchScreen(
                searchState = searchState,
                suggestions = searchSuggestions,
                currentTrackId = playbackState.currentTrack?.trackId,
                isPlaying = playbackState.isPlaying,
                favoriteIds = favoriteIds,
                onQueryChange = { viewModel.onSearchQueryChanged(it) },
                onSearchSubmit = { viewModel.search(it) },
                onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                onArtistClick = { artist ->
                  viewModel.openArtistProfile(artist.artistId, artist.name, artist.imageUrl)
                },
                onToggleFavorite = { viewModel.toggleFavorite(it) },
                onAddToQueue = { viewModel.addToQueue(it) },
                onOpenPlaylistPicker = { playlistPickerTrack = it },
                onShareTrack = { shareDialogTrack = it }
              )
            }

            composable<SocialFeedRoute> {
              val favTracks =
                ((favoritesState as? UiState.Success)?.data ?: emptyList())
                  .map { it.toMusicTrack() }
              val catalogTracks =
                (catalogState as? UiState.Success<HomeCatalogData>)?.data?.tracks.orEmpty()
              val candidateTracks =
                remember(favTracks, catalogTracks) {
                  (favTracks + catalogTracks).distinctBy { it.trackId }.take(8)
                }
              SocialFeedScreen(
                currentUserId = currentUserId,
                userName = userName,
                userHandle = profile?.handle ?: "@vizyon",
                userBio = profile?.bio ?: "",
                userPhotoUrl = effectiveUserPhoto,
                currentTrack = playbackState.currentTrack,
                candidateTracks = candidateTracks,
                selfRecentTracks = selfRecentTracks,
                defaultStoryTheme = appearance.defaultStoryTheme,
                storiesState = storiesState,
                activityFeedState = activityFeedState,
                activityCommentsState = activityCommentsState,
                activityLikersState = activityLikersState,
                publicListenersState = publicListenersState,
                followingState = followingState,
                followersCount = followersCount,
                directChatsState = directChatsState,
                likedActivityIds = likedActivityIds,
                unreadNotificationCount = unreadNotificationCount,
                unreadDirectChatsCount = unreadDirectChatsCount,
                pendingDeepLink = if (isVaultLocked) null else pendingDeepLink,
                onConsumeDeepLink = { viewModel.consumePendingDeepLink() },
                onOpenNotifications = { showNotificationInbox = true },
                onPublishQuickPost = { note, track -> viewModel.publishQuickSocialPost(note, track) },
                onPublishStory = { tr, note, theme -> viewModel.publishStory(tr, note, theme) },
                onDeleteStory = { viewModel.deleteStory(it) },
                onPlayActivityTrack = { viewModel.playTrack(it) },
                onLikeActivity = { viewModel.likeActivity(it) },
                onOpenLikes = { viewModel.openActivityLikes(it.id) },
                onCloseLikes = { viewModel.closeActivityLikes() },
                onOpenComments = { viewModel.openActivityComments(it.id) },
                onCloseComments = { viewModel.closeActivityComments() },
                onSubmitComment = { activity, text -> viewModel.submitActivityComment(activity, text) },
                onRepostActivity = { activity, quote -> viewModel.repostActivity(activity, quote) },
                onDeleteActivityPost = { viewModel.deleteActivityPost(it) },
                onToggleFollowListener = { viewModel.toggleFollowListener(it) },
                onRemoveFollower = { listener ->
                  viewModel.removeFollower(listener.userId.ifBlank { listener.id }, listener.displayName)
                },
                followerIds = myFollowerIds,
                onOpenDirectChat = { viewModel.openDirectChat(it) },
                onOpenDirectChatById = { viewModel.openDirectChatById(it) },
                onDeleteDirectChat = { viewModel.deleteDirectChat(it) },
                onInspectFollowLists = { viewModel.inspectFollowLists(it) },
                onArtistClick = { artist ->
                  viewModel.openArtistProfile(artist.artistId, artist.name, artist.imageUrl)
                },
                onOpenStudioForCloudSync = {
                  navController.navigate(StudioRoute) { launchSingleTop = true }
                },
                onOpenStoryViewer = { activeStoryForViewer = it },
                onNotifyMessage = { viewModel.notifyUser(it) },
                pendingRequestsCount = pendingRequestsCount,
                outgoingRequestKeys = outgoingRequestKeys,
                onOpenRequests = { showRequestsSheet = true },
                onBlockUser = { uid, name, handle, avatar ->
                  if (uid.isNotBlank()) {
                    pendingBlockTarget = BlockTargetUser(uid, name, handle, avatar)
                  }
                },
                onReportUser = { uid, type, id, name ->
                  if (uid.isNotBlank()) {
                    val safeUid = sanitizeFirestoreId(uid)
                    val listener = (publicListenersState as? UiState.Success)?.data
                      ?.firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == safeUid }
                    pendingReportTarget =
                      ReportTargetUser(
                        targetUserId = uid,
                        targetType = type,
                        targetId = id,
                        displayName = name,
                        handle = listener?.handle.orEmpty(),
                        avatarUrl = listener?.photoUrl.orEmpty()
                      )
                  }
                },
                onRetrySocialSync = { viewModel.retrySocialSync() },
                nativeAds = feedNativeAds,
                isNativeAdsLoading = isNativeAdsLoading
              )
            }
            composable<LibraryRoute> {
              LibraryScreen(
                favoritesState = favoritesState,
                playlistsState = playlistsState,
                selectedPlaylistId = selectedPlaylistId,
                selectedPlaylistTracksState = selectedPlaylistTracksState,
                followedArtistsState = followedArtistsState,
                currentTrackId = playbackState.currentTrack?.trackId,
                isPlaying = playbackState.isPlaying,
                favoriteIds = favoriteIds,
                onSelectPlaylist = { viewModel.selectPlaylist(it) },
                onCreatePlaylist = { title, desc, hex, style, pub ->
                  viewModel.createPlaylist(title, desc, hex, style, pub)
                },
                onDeletePlaylist = { viewModel.deletePlaylist(it) },
                onRemoveTrackFromPlaylist = { plId, trId ->
                  viewModel.removeTrackFromPlaylist(plId, trId)
                },
                onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                onArtistClick = { artist ->
                  viewModel.openArtistProfile(artist.artistId, artist.name, artist.imageUrl)
                },
                onToggleFavorite = { viewModel.toggleFavorite(it) },
                onAddToQueue = { viewModel.addToQueue(it) },
                onOpenPlaylistPicker = { playlistPickerTrack = it },
                onShareTrack = { shareDialogTrack = it },
                playbackHistory = playbackHistory,
                onRemoveHistoryItem = { viewModel.removePlaybackHistoryItem(it) },
                onClearHistory = { viewModel.clearPlaybackHistory() }
              )
            }
            composable<StudioRoute> {
              val bridge = (catalogState as? UiState.Success<HomeCatalogData>)?.data?.bridgeStatus
              AppearanceSettingsScreen(
                isSignedIn = !currentUserId.isNullOrBlank(),
                firebaseUid = currentUserId,
                firebaseEmail = firebaseUserEmail,
                userPhotoUrl = effectiveUserPhoto,
                unreadNotificationCount = unreadNotificationCount,
                appearance = appearance,
                userProfileState = userProfileState,
                recentTracks = selfRecentTracks,
                bridgeStatus = bridge,
                isDeletingAccount = isDeletingAccount,
                followersCount = followersCount,
                followingCount = followingCount,
                favoritesCount = favoriteIds.size,
                onThemeModeChange = { viewModel.updateThemeMode(it) },
                onAccentChange = { viewModel.updateAccentPalette(it) },
                onCornerDensityChange = { viewModel.updateCornerDensity(it) },
                onLanguageChange = { viewModel.updatePreferredLanguage(it) },
                onShareActivityToggle = { viewModel.updateShareListening(it) },
                onNotificationsToggle = { viewModel.updateNotificationsEnabled(it) },
                onPickProfilePhoto = { uri -> viewModel.updateProfilePhotoFromUri(context, uri) },
                onOpenNotifications = { showNotificationInbox = true },
                onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                onShareTrackAsStory = { tr -> storyStudioTrackOverlay = tr },
                onSaveProfile = { name, handle, bio, share, reqApproval ->
                  viewModel.updateUserProfile(name, handle, bio, share, reqApproval)
                },
                onSaveVaultPasscode = { passcode, rememberMe, lockOnLaunch ->
                  viewModel.updateVaultPasscode(passcode, rememberMe, lockOnLaunch)
                },
                onUpdateVaultSettings = { rememberMe, lockOnLaunch ->
                  viewModel.updateVaultSettings(rememberMe, lockOnLaunch)
                },
                onChatPrivacyChange = { viewModel.updateChatPrivacy(it) },
                onRequireFollowApprovalToggle = { viewModel.updateRequireFollowApproval(it) },
                onBackgroundNotifServiceToggle = { viewModel.updateBackgroundNotifServiceEnabled(it) },
                blockedUsers = blockedUsers,
                onUnblockUser = { viewModel.unblockUser(it) },
                onOpenDataSafety = { showDataSafetySheet = true },
                isAdPrivacyOptionsRequired = isAdPrivacyOptionsRequired,
                onOpenAdPrivacyOptions = {
                  val host = context.findHostActivity()
                  if (host != null) {
                    VizyonAdMobManager.showPrivacyOptionsForm(host) { err ->
                      if (!err.isNullOrBlank()) {
                        viewModel.notifyUser("Reklam tercihleri açılamadı: $err")
                      }
                    }
                  }
                },
                onDefaultStoryThemeChange = { viewModel.updateDefaultStoryTheme(it) },
                onChatBackgroundThemeChange = { viewModel.updateChatBackgroundTheme(it) },
                onChatBubbleStyleChange = { viewModel.updateChatBubbleStyle(it) },
                onPickChatWallpaper = { viewModel.updateChatWallpaperFromUri(context, it) },
                onResetChatWallpaper = { viewModel.resetChatWallpaper() },
                onUpdateFavoriteGenres = { viewModel.updateFavoriteGenres(it) },
                onOpenFollowLists = { viewModel.inspectFollowLists(currentUserId ?: "local", 0) },
                onOpenFollowingLists = { viewModel.inspectFollowLists(currentUserId ?: "local", 1) },
                onSyncCloudBackupNow = { viewModel.syncCloudBackupNow() },
                onRefreshFcmToken = { viewModel.refreshFcmTokenNow() },
                onSendTestNotification = { viewModel.sendLocalTestNotification() },
                onDeleteAccount = { bypassPreCheck, onReauth, onCompleted ->
                  viewModel.deleteAccount(
                    bypassFreshnessPreCheck = bypassPreCheck,
                    onReauthRequired = onReauth,
                    onCompleted = onCompleted
                  )
                },
                onNotifyMessage = { viewModel.notifyUser(it) },
                onSignedOut = onSignedOut
              )
            }
          }
        }
      }
    }

    // Artist Profile Overlay with crisp 160ms glide+fade
    val overlayEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    AnimatedVisibility(
      visible = artistDetailState != null && !isVaultLocked,
      enter =
        slideInHorizontally(tween(160, easing = overlayEase)) { it / 16 } +
          fadeIn(tween(160, easing = overlayEase)),
      exit = ExitTransition.None
    ) {
      val artistWebViewAllowed =
        this.transition.targetState == EnterExitState.Visible &&
          sharedWebView != null &&
          playbackState.currentTrack != null &&
          !showNowPlaying &&
          activeChatPeer == null &&
          !isVaultLocked
      artistDetailState?.let { detailState ->
        val followedArtists = (followedArtistsState as? UiState.Success)?.data.orEmpty()
        val currentArtistId = (detailState as? UiState.Success)?.data?.artist?.artistId.orEmpty()
        val isFollowing = followedArtists.any { sanitizeFirestoreId(it.artistId) == currentArtistId }

        ArtistProfileScreen(
          artistDetailState = detailState,
          fanPostsState = artistFanPostsState,
          isFollowingArtist = isFollowing,
          currentTrackId = playbackState.currentTrack?.trackId,
          isPlaying = playbackState.isPlaying,
          favoriteIds = favoriteIds,
          onBack = { viewModel.closeArtistProfile() },
          onToggleFollow = { viewModel.toggleFollowArtist(it) },
          onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
          onToggleFavorite = { viewModel.toggleFavorite(it) },
          onAddToQueue = { viewModel.addToQueue(it) },
          onOpenPlaylistPicker = { playlistPickerTrack = it },
          onShareTrack = { shareDialogTrack = it },
          onPostFanMessage = { artId, msg, tag -> viewModel.postFanMessage(artId, msg, tag) },
          onCheerFanPost = { artId, post -> viewModel.cheerFanPost(artId, post) },
          bottomOverlayContent =
            if (artistWebViewAllowed) {
              {
                MiniPlayerBar(
                  playbackState = playbackState,
                  sharedWebView = sharedWebView,
                  onIFrameLoadFailure = { viewModel.onYouTubeIFrameLoadFailure(it) },
                  onRetryVideo = { viewModel.retryCurrentTrackVideo() },
                  onExpandClick = {
                    if (isVaultLocked) return@MiniPlayerBar
                    val track = playbackState.currentTrack
                    if (track != null) {
                      if (track.youtubeVideoId.isBlank() && playbackState.activeVideoId.isBlank()) {
                        viewModel.playTrack(track, playbackState.queue)
                      }
                      showNowPlaying = true
                    }
                  },
                  onPlayPauseClick = { if (!isVaultLocked) viewModel.togglePlayPause() },
                  onNextClick = { if (!isVaultLocked) viewModel.skipNext() },
                  onDismissSwipe = { if (!isVaultLocked) viewModel.stopAndDismissPlayer() },
                  modifier = Modifier.fillMaxWidth().testTag("artist_profile_mini_player")
                )
              }
            } else {
              null
            }
        )
      }
    }

    // Embedded Direct Chat Overlay with slide-down Top Mini Video Player
    AnimatedVisibility(
      visible = activeChatPeer != null && !isVaultLocked,
      enter =
        slideInVertically(tween(180, easing = overlayEase)) { it / 16 } +
          fadeIn(tween(170, easing = overlayEase)),
      exit = ExitTransition.None
    ) {
      val chatWebViewAllowed =
        this.transition.targetState == EnterExitState.Visible &&
          !showNowPlaying &&
          sharedWebView != null &&
          playbackState.currentTrack != null &&
          !isVaultLocked
      activeChatPeer?.let { peer ->
        val rawPeerId = peer.userId.ifBlank { peer.id }
        val peerSafeId = if (rawPeerId.isNotBlank()) sanitizeFirestoreId(rawPeerId) else ""
        val favTracks =
          ((favoritesState as? UiState.Success)?.data ?: emptyList()).map { it.toMusicTrack() }
        val catalogTracks =
          (catalogState as? UiState.Success<HomeCatalogData>)?.data?.tracks.orEmpty()
        val dmCandidateTracks =
          remember(favTracks, catalogTracks) {
            (favTracks + catalogTracks).distinctBy { it.trackId }.take(8)
          }
        val hasPendingMsgReq =
          peerSafeId.isNotBlank() && "message_${peerSafeId}::PENDING" in outgoingRequestKeys

        Column(
          modifier =
            Modifier.fillMaxSize()
              .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
              .statusBarsPadding()
              .consumeWindowInsets(WindowInsets.statusBars)
              .testTag("chat_overlay_container")
        ) {
          if (!showNowPlaying) {
            if (chatWebViewAllowed) {
              MiniPlayerBar(
                playbackState = playbackState,
                sharedWebView = sharedWebView,
                onIFrameLoadFailure = { viewModel.onYouTubeIFrameLoadFailure(it) },
                onRetryVideo = { viewModel.retryCurrentTrackVideo() },
                onExpandClick = {
                  if (isVaultLocked) return@MiniPlayerBar
                  val track = playbackState.currentTrack
                  if (track != null) {
                    if (track.youtubeVideoId.isBlank() && playbackState.activeVideoId.isBlank()) {
                      viewModel.playTrack(track, playbackState.queue)
                    }
                    showNowPlaying = true
                  }
                },
                onPlayPauseClick = { if (!isVaultLocked) viewModel.togglePlayPause() },
                onNextClick = { if (!isVaultLocked) viewModel.skipNext() },
                onDismissSwipe = { if (!isVaultLocked) viewModel.stopAndDismissPlayer() },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp).testTag("chat_top_mini_player")
              )
            } else {
              val quickStarterTrack = dmCandidateTracks.firstOrNull()
              Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                shape = RoundedCornerShape(18.dp),
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .border(
                      1.dp,
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                      RoundedCornerShape(18.dp)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                      if (quickStarterTrack != null) {
                        viewModel.playTrack(quickStarterTrack, dmCandidateTracks)
                      } else {
                        viewModel.closeDirectChat()
                      }
                    }
                    .testTag("chat_top_idle_player_bar")
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                      Modifier.size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                  ) {
                    Icon(
                      imageVector = if (quickStarterTrack != null) Icons.Rounded.PlayArrow else Icons.Rounded.MusicNote,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(19.dp)
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text =
                        if (quickStarterTrack != null) "Sohbet ederken müzik & klip aç"
                        else "Vizyon Stüdyo • Müzik Hazır",
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text =
                        if (quickStarterTrack != null) "${quickStarterTrack.title} • ${quickStarterTrack.artistName}"
                        else "Keşfet'ten bir parça başlattığında burada görünür",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            DirectChatThreadSheet(
              peer = peer,
              currentUserId = currentUserId,
              isFollowerOrFollowing = peerSafeId.isNotBlank() && (peerSafeId in myFollowingIds || peerSafeId in myFollowerIds),
              isBlockedByPeer = isBlockedByActivePeer,
              messagesState = activeChatMessagesState,
              pendingSendingMessageIds = pendingSendingMessageIds,
              failedMessageErrors = failedMessageErrors,
              chatErrorBanner = chatErrorBanner,
              onRetryFailedMessage = { msgId -> viewModel.retryFailedMessage(msgId) },
              onDismissChatErrorBanner = { viewModel.dismissChatErrorBanner() },
              currentTrack = playbackState.currentTrack,
              candidateTracks = dmCandidateTracks,
              onDismiss = { viewModel.closeDirectChat() },
              onSendMessage = { txt, tr -> viewModel.sendDirectMessage(txt, tr) },
              onPlayTrack = { tr -> viewModel.playTrack(tr, dmCandidateTracks) },
              onDeleteChatThread = {
                if (peerSafeId.isNotBlank()) viewModel.deleteDirectChat(peerSafeId)
              },
              onDeleteMessage = { msg ->
                if (peerSafeId.isNotBlank()) viewModel.deleteDirectMessage(peerSafeId, msg.id)
              },
              onDeleteMessageForEveryone = { msg ->
                if (peerSafeId.isNotBlank()) viewModel.deleteDirectMessageForEveryone(peerSafeId, msg.id)
              },
              hasPendingMessageRequest = hasPendingMsgReq,
              onSendVoiceMessage = { b64, dur -> viewModel.sendVoiceDirectMessage(b64, dur) },
              onSendMessageRequest = { txt ->
                viewModel.sendMessageRequest(peer = peer, previewText = txt, messageType = DirectMessageType.TEXT)
              },
              onSendVoiceMessageRequest = { b64, dur ->
                viewModel.sendMessageRequest(
                  peer = peer,
                  previewText = "",
                  messageType = DirectMessageType.VOICE,
                  audioBase64 = b64,
                  audioDurationMs = dur
                )
              },
              onBlockUser = {
                if (peerSafeId.isNotBlank()) {
                  pendingBlockTarget = BlockTargetUser(peerSafeId, peer.displayName, peer.handle, peer.photoUrl)
                }
              },
              onReportUser = {
                if (peerSafeId.isNotBlank()) {
                  pendingReportTarget =
                    ReportTargetUser(
                      targetUserId = peerSafeId,
                      targetType = "USER",
                      targetId = peerSafeId,
                      displayName = peer.displayName,
                      handle = peer.handle,
                      avatarUrl = peer.photoUrl
                    )
                }
              },
              onNotifyMessage = { viewModel.notifyUser(it) },
              embeddedInWindow = true,
              appearance = appearance,
              chatThread = activeChatThread,
              onOpenPeerProfile = {
                if (peerSafeId.isNotBlank()) {
                  viewModel.closeDirectChat()
                  viewModel.openListenerProfileById(peerSafeId)
                }
              },
              onSelectChatBackground = { viewModel.updateChatBackgroundTheme(it) },
              onSelectChatBubbleStyle = { viewModel.updateChatBubbleStyle(it) },
              onPickChatWallpaper = { viewModel.updateChatWallpaperFromUri(context, it) },
              onResetChatWallpaper = { viewModel.resetChatWallpaper() },
              onSendSticker = { stickerId -> viewModel.sendStickerMessage(stickerId) },
              onToggleReaction = { msg, emoji -> viewModel.toggleMessageReaction(msg, emoji) },
              onOpenStory = { storyId ->
                val matched =
                  (storiesState as? UiState.Success)?.data
                    ?.firstOrNull { sanitizeFirestoreId(it.id) == sanitizeFirestoreId(storyId) }
                if (matched != null) {
                  viewModel.closeDirectChat()
                  activeStoryForViewer = matched
                } else {
                  viewModel.notifyUser("Bu hikaye süresi dolmuş veya kaldırılmış olabilir.")
                }
              },
              onRetry = { viewModel.retrySocialSync() }
            )
          }
        }
      }
    }

    // Fullscreen Now Playing Modal sharing the active WebView cleanly with MiniPlayerBar
    AnimatedVisibility(
      visible = showNowPlaying && !isVaultLocked && sharedWebView != null && playbackState.currentTrack != null,
      enter =
        slideInVertically(tween(170, easing = overlayEase)) { it / 18 } +
          fadeIn(tween(170, easing = overlayEase)),
      exit = ExitTransition.None
    ) {
      val activeTrack = playbackState.currentTrack
      if (sharedWebView != null && activeTrack != null) {
        val safeId = sanitizeFirestoreId(activeTrack.trackId)
        NowPlayingModal(
          playbackState = playbackState,
          lyricsState = lyricsState,
          sharedWebView = sharedWebView,
          isFavorite = safeId in favoriteIds,
          onDismiss = { showNowPlaying = false },
          onIFrameLoadFailure = { viewModel.onYouTubeIFrameLoadFailure(it) },
          onRetryVideo = { viewModel.retryCurrentTrackVideo() },
          onPlayPauseClick = { viewModel.togglePlayPause() },
          onSeekTo = { viewModel.seekTo(it) },
          onNextClick = { viewModel.skipNext() },
          onPreviousClick = { viewModel.skipPrevious() },
          onToggleShuffle = { viewModel.toggleShuffle() },
          onCycleRepeat = { viewModel.cycleRepeat() },
          onToggleFavorite = { viewModel.toggleFavorite(it) },
          onOpenPlaylistPicker = { playlistPickerTrack = it },
          onShareTrack = { shareDialogTrack = it },
          onRefreshLyrics = { viewModel.loadLyricsForTrack(activeTrack, forceRefresh = true) },
          onArtistClick = { tr ->
            showNowPlaying = false
            viewModel.openArtistProfile(tr.artistId, tr.artistName, tr.artworkUrl)
          },
          onSelectTrackFromQueue = { tr -> viewModel.playTrack(tr, playbackState.queue) }
        )
      }
    }

    if (!isVaultLocked) {
      if (showNotificationInbox) {
        NotificationInboxSheet(
          notificationsState = notificationsState,
          onDismiss = { showNotificationInbox = false },
          onNotificationClick = { notif ->
            showNotificationInbox = false
            viewModel.handleNotificationTap(notif)
          },
          onMarkAllRead = { viewModel.markAllNotificationsRead() },
          onMarkNotificationRead = { notif -> viewModel.markNotificationRead(notif.id) },
          onMarkNotificationsRead = { list -> viewModel.markNotificationsReadBatch(list.map { it.id }) },
          onReplyNotification = { notif ->
            showNotificationInbox = false
            viewModel.handleNotificationReply(notif)
          },
          onSendInlineReply = { notif, replyText, groupedIds ->
            viewModel.sendQuickReplyFromPanel(notif, replyText, groupedIds)
          },
          onDeleteNotification = { notif -> viewModel.deleteNotification(notif.id) },
          onClearAllNotifications = { viewModel.clearAllNotifications() },
          onPermissionResultMessage = { viewModel.notifyUser(it) },
          onRetry = { viewModel.retrySocialSync() }
        )
      }

      if (showRequestsSheet) {
        val followReqCount = (incomingFollowRequestsState as? UiState.Success)?.data?.size ?: 0
        val msgReqCount = (incomingMessageRequestsState as? UiState.Success)?.data?.size ?: 0
        val defaultReqTab = if (followReqCount == 0 && msgReqCount > 0) 1 else 0
        RequestsModalSheet(
          followRequestsState = incomingFollowRequestsState,
          messageRequestsState = incomingMessageRequestsState,
          initialTab = defaultReqTab,
          onDismiss = { showRequestsSheet = false },
          onRespondFollowRequest = { req, accept -> viewModel.respondToFollowRequest(req, accept) },
          onRespondMessageRequest = { req, accept ->
            if (accept) showRequestsSheet = false
            viewModel.respondToMessageRequest(req, accept, openChatOnAccept = accept)
          },
          myFollowingIds = myFollowingIds,
          outgoingRequestKeys = outgoingRequestKeys,
          onToggleFollowRequester = { req -> viewModel.followBackFromRequest(req) },
          onNotifyMessage = { viewModel.notifyUser(it) },
          onRetry = { viewModel.retrySocialSync() }
        )
      }

      if (showDataSafetySheet) {
        DataSafetyModalSheet(onDismiss = { showDataSafetySheet = false })
      }

      playlistPickerTrack?.let { tr ->
        AddToPlaylistDialog(
          track = tr,
          playlists = playlists,
          onDismiss = { playlistPickerTrack = null },
          onSelectPlaylist = { plId -> viewModel.addTrackToPlaylist(plId, tr) },
          onCreateNewQuick = { name ->
            viewModel.createPlaylist(
              title = name,
              description = "",
              accentHex = appearance.accentPalette.hexString,
              coverStyle = PlaylistCoverStyle.CHROME,
              sharedPublic = true
            )
          }
        )
      }

      shareDialogTrack?.let { tr ->
        val listenersForShare =
          ((publicListenersState as? UiState.Success)?.data ?: emptyList())
            .filter { it.userId != currentUserId }
        ShareTrackDialog(
          track = tr,
          listeners = listenersForShare,
          followingIds = myFollowingIds,
          currentUserName = userName,
          currentUserHandle = profile?.handle ?: "@vizyon",
          currentUserPhotoUrl = effectiveUserPhoto,
          defaultStoryTheme = appearance.defaultStoryTheme,
          onDismiss = { shareDialogTrack = null },
          onShareToFeed = { note -> viewModel.shareTrackToActivityFeed(tr, note) },
          onShareToStory = { note, theme -> viewModel.publishStory(tr, note, theme) },
          onSendTrackDirectMessage = { peer, note -> viewModel.sendTrackToPeer(peer, tr, note) },
          onNotifyMessage = { viewModel.notifyUser(it) }
        )
      }

      storyStudioTrackOverlay?.let { tr ->
        val catalogTracks =
          (catalogState as? UiState.Success<HomeCatalogData>)?.data?.tracks.orEmpty()
        StoryStudioSheet(
          userName = userName,
          userHandle = profile?.handle ?: "@vizyon",
          userPhotoUrl = effectiveUserPhoto,
          initialTrack = tr,
          candidateTracks = (listOf(tr) + catalogTracks).distinctBy { it.trackId }.take(8),
          initialTheme = appearance.defaultStoryTheme,
          onDismiss = { storyStudioTrackOverlay = null },
          onPublishStory = { track, note, theme -> viewModel.publishStory(track, note, theme) },
          onNotifyMessage = { viewModel.notifyUser(it) }
        )
      }

      inspectedFollowUserId?.let { targetUid ->
        val listeners = (publicListenersState as? UiState.Success)?.data.orEmpty()
        val isOwnCommunity = targetUid == currentUserId || targetUid == "local"
        val targetLabel =
          if (isOwnCommunity) {
            "$userName • Topluluğum"
          } else {
            listeners.firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == targetUid }?.displayName
              ?.let { "$it • Topluluğu" } ?: "Topluluk Listesi"
          }
        FollowConnectionsModalSheet(
          title = targetLabel,
          followersState = inspectedFollowersState,
          followingState = inspectedFollowingState,
          currentUserId = currentUserId,
          myFollowingIds = myFollowingIds,
          onDismiss = { viewModel.closeInspectFollowLists() },
          onOpenProfileById = { uidToOpen ->
            viewModel.closeInspectFollowLists()
            if (uidToOpen == currentUserId || uidToOpen == "local") {
              navController.navigate(StudioRoute) { launchSingleTop = true }
            } else {
              viewModel.openListenerProfileById(uidToOpen)
            }
          },
          onOpenChatById = { uidToChat ->
            viewModel.closeInspectFollowLists()
            viewModel.openDirectChatById(uidToChat)
          },
          blockedUsers = blockedUsers,
          isOwnCommunity = isOwnCommunity,
          initialTab = inspectedFollowInitialTab,
          onRemoveFollower = { uid, name -> viewModel.removeFollower(uid, name) },
          onUnfollowUser = { uid, name -> viewModel.unfollowUserById(uid, name) },
          onUnblockUser = { viewModel.unblockUser(it) },
          onRetry = { viewModel.retrySocialSync() }
        )
      }

      pendingReportTarget?.let { target ->
        val alreadyBlocked = viewModel.isUserBlocked(target.targetUserId)
        ReportUserDialog(
          targetDisplayName = target.displayName,
          isAlreadyBlocked = alreadyBlocked,
          onDismiss = { pendingReportTarget = null },
          onSubmitReport = { reason, details ->
            viewModel.reportUser(
              targetUserId = target.targetUserId,
              targetType = target.targetType,
              targetId = target.targetId,
              reason = reason,
              details = details
            )
          },
          onBlockAfterReport = {
            val safeUid = sanitizeFirestoreId(target.targetUserId)
            val listener = (publicListenersState as? UiState.Success)?.data
              ?.firstOrNull { sanitizeFirestoreId(it.userId.ifBlank { it.id }) == safeUid }
            viewModel.blockUser(
              targetUserId = target.targetUserId,
              targetName = target.displayName,
              targetHandle = target.handle.ifBlank { listener?.handle.orEmpty() },
              targetAvatarUrl = target.avatarUrl.ifBlank { listener?.photoUrl.orEmpty() }
            )
            pendingReportTarget = null
          }
        )
      }

      pendingBlockTarget?.let { target ->
        BlockUserConfirmDialog(
          targetDisplayName = target.displayName,
          onDismiss = { pendingBlockTarget = null },
          onConfirmBlock = {
            pendingBlockTarget = null
            viewModel.blockUser(
              targetUserId = target.userId,
              targetName = target.displayName,
              targetHandle = target.handle,
              targetAvatarUrl = target.avatarUrl
            )
          }
        )
      }
    }

    AnimatedVisibility(
      visible = activeStoryForViewer != null && !isVaultLocked,
      enter = fadeIn(animationSpec = tween(180)),
      exit = fadeOut(animationSpec = tween(160))
    ) {
      activeStoryForViewer?.let { story ->
        val activeStoriesList = (storiesState as? UiState.Success)?.data.orEmpty()
        val storyGroups = remember(activeStoriesList) { groupStoriesByUser(activeStoriesList) }
        val isAuthor =
          story.userId == "local" || (!currentUserId.isNullOrBlank() && story.userId == currentUserId)
        val listeners = (publicListenersState as? UiState.Success)?.data.orEmpty()
        val resolveAuthorProfile: (MusicStoryItem) -> PublicProfile = { item ->
          listeners.firstOrNull { it.userId == item.userId }
            ?: PublicProfile(
              id = item.userId,
              userId = item.userId,
              displayName = item.userName.ifBlank { "Vizyon Dinleyicisi" },
              handle = item.userHandle.ifBlank { "@vizyon" },
              photoUrl = item.userAvatarUrl,
              currentTrackTitle = item.trackTitle,
              currentArtistName = item.artistName
            )
        }
        val authorProfile = resolveAuthorProfile(story)
        StoryViewerOverlay(
          story = story,
          isAuthor = isAuthor,
          onDismiss = { activeStoryForViewer = null },
          onPlayTrack = { tr ->
            viewModel.clearStoryOverlayPauseFlag()
            activeStoryForViewer = null
            viewModel.playTrack(tr)
          },
          onDeleteStory = { storyId ->
            viewModel.deleteStory(storyId)
          },
          onNotifyMessage = { viewModel.notifyUser(it) },
          onOpenAuthorProfile = {
            activeStoryForViewer = null
            viewModel.openListenerProfileById(story.userId)
          },
          onMessageAuthor = {
            activeStoryForViewer = null
            viewModel.openDirectChat(authorProfile)
          },
          onBlockAuthor =
            if (!isAuthor) {
              { pendingBlockTarget = BlockTargetUser(story.userId, story.userName, story.userHandle, story.userAvatarUrl) }
            } else null,
          onReportAuthor =
            if (!isAuthor) {
              {
                pendingReportTarget =
                  ReportTargetUser(
                    targetUserId = story.userId,
                    targetType = "STORY",
                    targetId = story.id,
                    displayName = story.userName,
                    handle = story.userHandle,
                    avatarUrl = story.userAvatarUrl
                  )
              }
            } else null,
          storyGroups = storyGroups,
          currentUserId = currentUserId,
          onOpenAuthorProfileForStory = { item ->
            activeStoryForViewer = null
            viewModel.openListenerProfileById(item.userId)
          },
          onMessageAuthorForStory = { item ->
            activeStoryForViewer = null
            viewModel.openDirectChat(resolveAuthorProfile(item))
          },
          onBlockAuthorForStory = { item ->
            pendingBlockTarget = BlockTargetUser(item.userId, item.userName, item.userHandle, item.userAvatarUrl)
          },
          onReportAuthorForStory = { item ->
            pendingReportTarget =
              ReportTargetUser(
                targetUserId = item.userId,
                targetType = "STORY",
                targetId = item.id,
                displayName = item.userName,
                handle = item.userHandle,
                avatarUrl = item.userAvatarUrl
              )
          },
          onLikeStory = { likedStory -> viewModel.toggleStoryLike(likedStory) },
          onReplyStory = { repliedStory, replyText -> viewModel.sendStoryReply(repliedStory, replyText) },
          likedStoryIds = likedStoryIds
        )
      }
    }

    if (isVaultLocked) {
      VaultUnlockDialog(
        userName = userName,
        errorMessage = vaultUnlockError,
        onUnlockSubmit = { viewModel.unlockVault(it) }
      )
    }

    InAppNotificationBubble(
      notification = if (isVaultLocked) null else activeInAppBubble,
      onOpen = { notif ->
        viewModel.dismissInAppBubble()
        viewModel.handleNotificationTap(notif)
      },
      onDismiss = { viewModel.dismissInAppBubble() },
      onMarkRead = { notif -> viewModel.markNotificationRead(notif.id) },
      onSendInlineReply = { notif, replyText ->
        viewModel.sendQuickReplyFromPanel(notif, replyText)
      },
      modifier = Modifier.align(Alignment.TopCenter)
    )

    VizyonStatusToastPill(
      message = if (isVaultLocked) null else activeStatusToast,
      onDismiss = { activeStatusToast = null },
      hasTopSocialBubble = !isVaultLocked && activeInAppBubble != null,
      modifier = Modifier.align(Alignment.TopCenter)
    )
  }
}
