package com.example.ui.components

import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.model.MusicStoryItem
import com.example.model.MusicTrack
import com.example.model.StoryCardTheme
import com.example.model.TrackSource
import com.example.model.UserStoryGroup
import com.example.model.formatRelativeTimeTr
import com.example.ui.stories.StoryBitmapRenderer
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryStudioSheet(
  userName: String,
  userHandle: String,
  userPhotoUrl: String,
  initialTrack: MusicTrack?,
  candidateTracks: List<MusicTrack>,
  initialTheme: StoryCardTheme = StoryCardTheme.NEON_WAVE,
  onDismiss: () -> Unit,
  onPublishStory: (MusicTrack, String, StoryCardTheme) -> Unit,
  onNotifyMessage: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val fallbackTrack = remember(userName) {
    MusicTrack(
      trackId = "vizyon_studio_session",
      title = "Gece Stüdyo Seçkisi",
      artistId = "vizyon_artist",
      artistName = userName.ifBlank { "Vizyon Dinleyicisi" },
      source = TrackSource.HYBRID
    )
  }
  val trackOptions = remember(initialTrack, candidateTracks, fallbackTrack) {
    (listOfNotNull(initialTrack) + candidateTracks).distinctBy { it.trackId }.ifEmpty { listOf(fallbackTrack) }
  }
  var selectedTrack by remember(trackOptions) {
    mutableStateOf(initialTrack ?: trackOptions.firstOrNull() ?: fallbackTrack)
  }
  var selectedTheme by remember(initialTheme) { mutableStateOf(initialTheme) }
  var noteText by remember { mutableStateOf("") }
  var isRenderingShare by remember { mutableStateOf(false) }

  val previewStory = remember(userName, userHandle, userPhotoUrl, selectedTrack, noteText, selectedTheme) {
    MusicStoryItem(
      id = "preview",
      userId = "self",
      userName = userName.ifBlank { "Vizyon Dinleyicisi" },
      userHandle = userHandle.ifBlank { "@vizyon" },
      userAvatarUrl = userPhotoUrl,
      trackId = selectedTrack.trackId,
      trackTitle = selectedTrack.title,
      artistId = selectedTrack.artistId,
      artistName = selectedTrack.artistName,
      albumArtUrl = selectedTrack.artworkUrl,
      youtubeVideoId = selectedTrack.youtubeVideoId,
      source = selectedTrack.source.name,
      note = noteText.trim(),
      cardTheme = selectedTheme.name
    )
  }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("story_studio_sheet")
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(max = 680.dp)
          .imePadding()
          .navigationBarsPadding()
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "HİKAYE KARTI STÜDYOSU",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "Hikaye Oluştur & Paylaş",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
        }
        StudioCircleIconButton(
          icon = Icons.Rounded.Close,
          contentDescription = "Hikaye stüdyosunu kapat",
          onClick = onDismiss,
          size = 48.dp,
          modifier = Modifier.testTag("close_story_studio_btn")
        )
      }

      Column(
        modifier =
          Modifier.weight(1f, fill = false)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        // 1. Compact Live Preview of Story Card
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier.fillMaxWidth()
        ) {
          StoryCardVisualPreview(
            story = previewStory,
            modifier =
              Modifier.width(176.dp)
                .aspectRatio(9f / 13f)
                .testTag("story_card_preview")
          )
        }

        // 2. Theme Selector
        Text(
          text = "Kart Teması",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(StoryCardTheme.entries) { theme ->
            val selected = selectedTheme == theme
            val accent = Color(theme.accentColorHex)
            Surface(
              color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
              shape = RoundedCornerShape(999.dp),
              modifier =
                Modifier.clip(RoundedCornerShape(999.dp))
                  .border(
                    width = if (selected) 1.6.dp else 1.dp,
                    color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(999.dp)
                  )
                  .clickable { selectedTheme = theme }
                  .testTag("story_theme_${theme.name}")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
              ) {
                Box(
                  modifier =
                    Modifier.size(14.dp)
                      .clip(CircleShape)
                      .background(Brush.linearGradient(listOf(Color(theme.startColorHex), accent)))
                )
                Text(
                  text = theme.label,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
              }
            }
          }
        }

        // 3. Track Picker
        if (trackOptions.size > 1) {
          Text(
            text = "Parça Seç",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
          )
          val uniqueTrackOptions =
            trackOptions.distinctBy { it.trackId.ifBlank { "${it.title}_${it.artistName}" } }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uniqueTrackOptions, key = { it.trackId.ifBlank { "${it.title}_${it.artistName}" } }) { tr ->
              StudioInteractiveChip(
                label = "${tr.title} • ${tr.artistName}",
                selected = selectedTrack.trackId == tr.trackId,
                leadingIcon = Icons.Rounded.MusicNote,
                onClick = { selectedTrack = tr }
              )
            }
          }
        }

        // 4. Mood Note
        OutlinedTextField(
          value = noteText,
          onValueChange = { noteText = it.take(140) },
          label = { Text("Hikaye Notu (isteğe bağlı, maks 140)") },
          placeholder = { Text("Örn: Bu gece ritim hiç durmuyor...") },
          maxLines = 2,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
          ),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("story_note_input")
        )
      }

      // 5. Always-visible Sticky Action Footer (In-App Story + External PNG Share)
      Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier =
          Modifier.fillMaxWidth()
            .border(
              width = 0.8.dp,
              color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)
            )
            .testTag("story_studio_sticky_footer")
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
          StudioGradientCtaButton(
            text = "Hikayemde Paylaş (24 Saat)",
            icon = Icons.Rounded.AutoAwesome,
            onClick = {
              onPublishStory(selectedTrack, noteText, selectedTheme)
              onDismiss()
            },
            modifier = Modifier.fillMaxWidth().testTag("publish_story_btn")
          )
          StudioGlassButton(
            text = if (isRenderingShare) "PNG Kart Hazırlanıyor..." else "Diğer Uygulamalarda Paylaş (PNG)",
            icon = Icons.Rounded.Share,
            enabled = !isRenderingShare,
            onClick = {
              isRenderingShare = true
              scope.launch {
                val uri = StoryBitmapRenderer.renderAndCacheStoryPngUri(context, previewStory)
                isRenderingShare = false
                if (uri != null) {
                  val launched = StoryBitmapRenderer.launchExternalStoryShareChooser(context, uri, previewStory)
                  if (!launched) {
                    onNotifyMessage("Paylaşım penceresi açılamadı.")
                  }
                } else {
                  onNotifyMessage("Hikaye kartı görseli oluşturulamadı.")
                }
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("share_story_png_btn")
          )
        }
      }
    }
  }
}

private const val STORY_AUTO_ADVANCE_MS = 6000L

@Composable
fun StoryViewerOverlay(
  story: MusicStoryItem,
  isAuthor: Boolean,
  onDismiss: () -> Unit,
  onPlayTrack: (MusicTrack) -> Unit,
  onDeleteStory: (String) -> Unit,
  onNotifyMessage: (String) -> Unit,
  onOpenAuthorProfile: (() -> Unit)? = null,
  onMessageAuthor: (() -> Unit)? = null,
  onBlockAuthor: (() -> Unit)? = null,
  onReportAuthor: (() -> Unit)? = null,
  storyGroups: List<UserStoryGroup> = emptyList(),
  currentUserId: String? = null,
  onOpenAuthorProfileForStory: ((MusicStoryItem) -> Unit)? = null,
  onMessageAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onBlockAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onReportAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onLikeStory: ((MusicStoryItem) -> Unit)? = null,
  onReplyStory: ((MusicStoryItem, String) -> Unit)? = null,
  likedStoryIds: Set<String> = emptySet()
) {
  BackHandler(enabled = true) { onDismiss() }
  Box(
    modifier =
      Modifier.fillMaxSize()
        .pointerInput(Unit) {
          detectTapGestures { }
        }
  ) {
    StoryViewerContent(
      story = story,
      isAuthor = isAuthor,
      onDismiss = onDismiss,
      onPlayTrack = onPlayTrack,
      onDeleteStory = onDeleteStory,
      onNotifyMessage = onNotifyMessage,
      onOpenAuthorProfile = onOpenAuthorProfile,
      onMessageAuthor = onMessageAuthor,
      onBlockAuthor = onBlockAuthor,
      onReportAuthor = onReportAuthor,
      storyGroups = storyGroups,
      currentUserId = currentUserId,
      onOpenAuthorProfileForStory = onOpenAuthorProfileForStory,
      onMessageAuthorForStory = onMessageAuthorForStory,
      onBlockAuthorForStory = onBlockAuthorForStory,
      onReportAuthorForStory = onReportAuthorForStory,
      onLikeStory = onLikeStory,
      onReplyStory = onReplyStory,
      likedStoryIds = likedStoryIds
    )
  }
}

@Composable
fun StoryViewerDialog(
  story: MusicStoryItem,
  isAuthor: Boolean,
  onDismiss: () -> Unit,
  onPlayTrack: (MusicTrack) -> Unit,
  onDeleteStory: (String) -> Unit,
  onNotifyMessage: (String) -> Unit,
  onOpenAuthorProfile: (() -> Unit)? = null,
  onMessageAuthor: (() -> Unit)? = null,
  onBlockAuthor: (() -> Unit)? = null,
  onReportAuthor: (() -> Unit)? = null,
  storyGroups: List<UserStoryGroup> = emptyList(),
  currentUserId: String? = null,
  onOpenAuthorProfileForStory: ((MusicStoryItem) -> Unit)? = null,
  onMessageAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onBlockAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onReportAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onLikeStory: ((MusicStoryItem) -> Unit)? = null,
  onReplyStory: ((MusicStoryItem, String) -> Unit)? = null,
  likedStoryIds: Set<String> = emptySet()
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false
      )
  ) {
    val hostView = LocalView.current
    val dialogWindow = (hostView.parent as? DialogWindowProvider)?.window
    LaunchedEffect(dialogWindow, hostView) {
      dialogWindow?.let { w ->
        WindowCompat.setDecorFitsSystemWindows(w, false)
        w.setLayout(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT
        )
        @Suppress("DEPRECATION")
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION")
        w.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        w.navigationBarColor = android.graphics.Color.TRANSPARENT
        WindowCompat.getInsetsController(w, hostView).apply {
          isAppearanceLightStatusBars = false
          isAppearanceLightNavigationBars = false
        }
        w.setBackgroundDrawable(ColorDrawable(0xF4040710.toInt()))
      }
    }

    StoryViewerContent(
      story = story,
      isAuthor = isAuthor,
      onDismiss = onDismiss,
      onPlayTrack = onPlayTrack,
      onDeleteStory = onDeleteStory,
      onNotifyMessage = onNotifyMessage,
      onOpenAuthorProfile = onOpenAuthorProfile,
      onMessageAuthor = onMessageAuthor,
      onBlockAuthor = onBlockAuthor,
      onReportAuthor = onReportAuthor,
      storyGroups = storyGroups,
      currentUserId = currentUserId,
      onOpenAuthorProfileForStory = onOpenAuthorProfileForStory,
      onMessageAuthorForStory = onMessageAuthorForStory,
      onBlockAuthorForStory = onBlockAuthorForStory,
      onReportAuthorForStory = onReportAuthorForStory,
      onLikeStory = onLikeStory,
      onReplyStory = onReplyStory,
      likedStoryIds = likedStoryIds
    )
  }
}

@Composable
private fun StoryViewerContent(
  story: MusicStoryItem,
  isAuthor: Boolean,
  onDismiss: () -> Unit,
  onPlayTrack: (MusicTrack) -> Unit,
  onDeleteStory: (String) -> Unit,
  onNotifyMessage: (String) -> Unit,
  onOpenAuthorProfile: (() -> Unit)? = null,
  onMessageAuthor: (() -> Unit)? = null,
  onBlockAuthor: (() -> Unit)? = null,
  onReportAuthor: (() -> Unit)? = null,
  storyGroups: List<UserStoryGroup> = emptyList(),
  currentUserId: String? = null,
  onOpenAuthorProfileForStory: ((MusicStoryItem) -> Unit)? = null,
  onMessageAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onBlockAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onReportAuthorForStory: ((MusicStoryItem) -> Unit)? = null,
  onLikeStory: ((MusicStoryItem) -> Unit)? = null,
  onReplyStory: ((MusicStoryItem, String) -> Unit)? = null,
  likedStoryIds: Set<String> = emptySet()
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val focusManager = LocalFocusManager.current
  var isSharing by remember { mutableStateOf(false) }
  var inViewerConfirmation by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(inViewerConfirmation) {
    if (inViewerConfirmation != null) {
      delay(2400L)
      inViewerConfirmation = null
    }
  }

  fun showStoryConfirmation(msg: String) {
    inViewerConfirmation = msg
    onNotifyMessage(msg)
  }

  val effectiveGroups =
    remember(storyGroups, story) {
      val sourceGroups =
        if (storyGroups.isNotEmpty()) {
          storyGroups.filter { it.stories.isNotEmpty() }
        } else {
          listOf(
            UserStoryGroup(
              userId = story.userId.ifBlank { story.id },
              userName = story.userName,
              userHandle = story.userHandle,
              userAvatarUrl = story.userAvatarUrl,
              stories = listOf(story)
            )
          )
        }
      sourceGroups.distinctBy { grp ->
        grp.userId.ifBlank { grp.stories.firstOrNull()?.id ?: grp.hashCode().toString() }
      }
    }
  if (effectiveGroups.isEmpty()) {
    LaunchedEffect(Unit) { onDismiss() }
    return
  }
  val initialGroupIdx =
    remember(effectiveGroups, story.id, story.userId) {
      val idx =
        effectiveGroups.indexOfFirst { grp ->
          grp.stories.any { it.id == story.id } ||
            (story.userId.isNotBlank() && grp.userId == story.userId)
        }
      idx.coerceIn(0, (effectiveGroups.size - 1).coerceAtLeast(0))
    }
  val pagerState =
    rememberPagerState(
      initialPage = initialGroupIdx,
      pageCount = { effectiveGroups.size }
    )
  LaunchedEffect(effectiveGroups.size) {
    val maxIdx = (effectiveGroups.size - 1).coerceAtLeast(0)
    if (pagerState.currentPage > maxIdx) {
      runCatching { pagerState.scrollToPage(maxIdx) }
    }
  }

  val isImeOpen = WindowInsets.ime.getBottom(density) > 0
  val currentGroup = effectiveGroups.getOrNull(pagerState.currentPage)
  val ambientAccent =
    remember(currentGroup?.stories?.firstOrNull()?.cardTheme) {
      val rawTheme = currentGroup?.stories?.firstOrNull()?.cardTheme
      Color(StoryCardTheme.fromRaw(rawTheme).accentColorHex)
    }

  BoxWithConstraints(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xFF040710), Color(0xFF070C1B), Color(0xFF03050C))
          )
        )
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .imePadding()
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .testTag("story_viewer_dialog")
  ) {
    // Ambient glow backdrop synced with active story's card theme
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.radialGradient(
              colors = listOf(
                ambientAccent.copy(alpha = 0.22f),
                ambientAccent.copy(alpha = 0.06f),
                Color.Transparent
              )
            )
          )
    )

    val fixedChromeHeight = if (isImeOpen) 138.dp else 188.dp
    val availableCardH =
      minOf(maxHeight - fixedChromeHeight, maxHeight * (if (isImeOpen) 0.56f else 0.64f)).coerceAtLeast(156.dp)
    val cardMaxW = (maxWidth - 8.dp).coerceIn(160.dp, 336.dp)
    val computedHeight = minOf(availableCardH, cardMaxW * (14f / 9f)).coerceAtLeast(156.dp)
    val animatedHeight by animateDpAsState(
      targetValue = computedHeight,
      animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
      label = "story_card_height"
    )
    val targetHeight = animatedHeight.coerceAtLeast(120.dp)
    val targetWidth = (targetHeight * (9f / 14f)).coerceIn(120.dp, cardMaxW)

    HorizontalPager(
      state = pagerState,
      key = { page -> "${effectiveGroups.getOrNull(page)?.userId?.ifBlank { "u" } ?: "p"}_$page" },
      modifier = Modifier.fillMaxSize().testTag("story_viewer_pager")
    ) { page ->
      val group = effectiveGroups.getOrNull(page) ?: return@HorizontalPager
      var storyIndex by
        remember(group.userId, story.id) {
          val initialInsideGroup = group.stories.indexOfFirst { it.id == story.id }.coerceAtLeast(0)
          mutableIntStateOf(initialInsideGroup)
        }
      val safeIndex = storyIndex.coerceIn(0, (group.stories.size - 1).coerceAtLeast(0))
      val activeStory = group.stories.getOrNull(safeIndex) ?: return@HorizontalPager
      val isPageActive = pagerState.currentPage == page
      var progress by remember(group.userId, activeStory.id) { mutableFloatStateOf(0f) }
      var isHoldingPause by remember { mutableStateOf(false) }
      var isReplyFocused by remember(activeStory.id) { mutableStateOf(false) }
      val haptic = LocalHapticFeedback.current
      var replyInput by remember(activeStory.id) { mutableStateOf("") }
      var isLikedLocally by remember(activeStory.id, likedStoryIds) {
        mutableStateOf(likedStoryIds.contains(activeStory.id))
      }
      var likesCountDisplay by remember(activeStory.id, activeStory.likesCount) {
        mutableStateOf(activeStory.likesCount)
      }

      val resolvedIsAuthor =
        if (!currentUserId.isNullOrBlank()) {
          activeStory.userId == "local" || activeStory.userId == currentUserId
        } else {
          activeStory.userId == "local" || isAuthor
        }

      val storyAccent = remember(activeStory.cardTheme) {
        Color(StoryCardTheme.fromRaw(activeStory.cardTheme).accentColorHex)
      }

      val isTimerPaused =
        !isPageActive ||
          isSharing ||
          isHoldingPause ||
          isReplyFocused ||
          isImeOpen ||
          replyInput.isNotBlank() ||
          pagerState.isScrollInProgress
      val latestPaused by rememberUpdatedState(isTimerPaused)
      val latestIsPageActive by rememberUpdatedState(isPageActive)
      val latestSafeIndex by rememberUpdatedState(safeIndex)
      val latestGroupLastIndex by rememberUpdatedState(group.stories.lastIndex)

      LaunchedEffect(isPageActive, activeStory.id, group.userId) {
        progress = 0f
        if (!isPageActive) return@LaunchedEffect
        val stepMs = 50L
        val stepFraction = stepMs.toFloat() / STORY_AUTO_ADVANCE_MS.toFloat()
        while (progress < 1f && latestIsPageActive) {
          delay(stepMs)
          if (!latestPaused) {
            progress = (progress + stepFraction).coerceAtMost(1f)
          }
        }
        if (progress >= 1f && latestIsPageActive && !latestPaused) {
          if (latestSafeIndex < latestGroupLastIndex) {
            storyIndex = latestSafeIndex + 1
          } else if (page < effectiveGroups.lastIndex) {
            val nextTarget = (page + 1).coerceIn(0, (effectiveGroups.size - 1).coerceAtLeast(0))
            scope.launch {
              runCatching { pagerState.animateScrollToPage(nextTarget) }
            }
          } else {
            onDismiss()
          }
        }
      }

      val pageOffset =
        ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
      val absOffset = abs(pageOffset)
      val cubeScale = 1f - absOffset * 0.08f
      val cubeAlpha = (1f - absOffset * 0.34f).coerceIn(0.45f, 1f)

      Box(
        contentAlignment = Alignment.Center,
        modifier =
          Modifier.fillMaxSize()
            .graphicsLayer {
              cameraDistance = 16f * density.density
              transformOrigin = TransformOrigin(if (pageOffset >= 0f) 1f else 0f, 0.5f)
              rotationY = -38f * pageOffset
              scaleX = cubeScale
              scaleY = cubeScale
              alpha = cubeAlpha
            }
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
          modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().wrapContentHeight()
        ) {
          // Segmented Instagram-style multi-story progress bar with subtle glow
          Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 4.dp)
                .testTag("story_viewer_progress_bars")
          ) {
            group.stories.forEachIndexed { idx, _ ->
              val fill =
                when {
                  idx < safeIndex -> 1f
                  idx == safeIndex -> progress.coerceIn(0f, 1f)
                  else -> 0f
                }
              Box(
                modifier =
                  Modifier.weight(1f)
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.22f))
              ) {
                Box(
                  modifier =
                    Modifier.fillMaxHeight()
                      .fillMaxWidth(fill)
                      .clip(RoundedCornerShape(999.dp))
                      .background(
                        Brush.horizontalGradient(
                          listOf(Color.White, storyAccent.copy(alpha = 0.92f))
                        )
                      )
                )
              }
            }
          }

          // Frosted Glass Author Header Pill
          Surface(
            color = Color(0x6B0C1428),
            shape = RoundedCornerShape(20.dp),
            border =
              BorderStroke(
                width = 1.dp,
                brush =
                  Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.26f), storyAccent.copy(alpha = 0.35f))
                  )
              ),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                  Modifier.weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(
                      enabled =
                        !resolvedIsAuthor &&
                          (onOpenAuthorProfileForStory != null || onOpenAuthorProfile != null)
                    ) {
                      onDismiss()
                      if (onOpenAuthorProfileForStory != null) {
                        onOpenAuthorProfileForStory(activeStory)
                      } else {
                        onOpenAuthorProfile?.invoke()
                      }
                    }
                    .padding(vertical = 2.dp)
              ) {
                StudioAvatar(
                  photoUrlOrPath = activeStory.userAvatarUrl,
                  contentDescription = activeStory.userName,
                  size = 40.dp,
                  ringColor = storyAccent
                )
                Column {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                  ) {
                    Text(
                      text = activeStory.userName.ifBlank { "Vizyon Dinleyicisi" },
                      style = MaterialTheme.typography.titleSmall,
                      color = Color.White,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f, fill = false)
                    )
                    if (group.stories.size > 1) {
                      Surface(
                        color = storyAccent.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(999.dp)
                      ) {
                        Text(
                          text = "${safeIndex + 1}/${group.stories.size}",
                          style = MaterialTheme.typography.labelSmall,
                          color = Color.White,
                          fontWeight = FontWeight.Bold,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                      }
                    }
                  }
                  Text(
                    text =
                      if (isTimerPaused && (isReplyFocused || isImeOpen || replyInput.isNotBlank())) {
                        "${formatRelativeTimeTr(activeStory.createdAt)} • Yanıt için duraklatıldı"
                      } else {
                        formatRelativeTimeTr(activeStory.createdAt)
                      },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFBBD0F5),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (resolvedIsAuthor) {
                  StudioCircleIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "Hikayeyi sil",
                    onClick = {
                      val deletingId = activeStory.id
                      val isLastStoryOverall = group.stories.size <= 1 && effectiveGroups.size <= 1
                      onDeleteStory(deletingId)
                      if (isLastStoryOverall) {
                        onDismiss()
                      } else if (group.stories.size <= 1) {
                        if (page >= effectiveGroups.lastIndex) {
                          val prevTarget = (page - 1).coerceIn(0, (effectiveGroups.size - 1).coerceAtLeast(0))
                          scope.launch { runCatching { pagerState.animateScrollToPage(prevTarget) } }
                        }
                      } else if (safeIndex >= group.stories.lastIndex) {
                        storyIndex = (safeIndex - 1).coerceAtLeast(0)
                      }
                    },
                    tint = MaterialTheme.colorScheme.error,
                    size = 48.dp,
                    modifier = Modifier.testTag("story_viewer_delete_btn")
                  )
                } else {
                  if (onReportAuthorForStory != null || onReportAuthor != null) {
                    StudioCircleIconButton(
                      icon = Icons.Rounded.Flag,
                      contentDescription = "Kullanıcıyı şikayet et",
                      onClick = {
                        onDismiss()
                        if (onReportAuthorForStory != null) {
                          onReportAuthorForStory(activeStory)
                        } else {
                          onReportAuthor?.invoke()
                        }
                      },
                      tint = Color(0xFFFBBF24),
                      size = 48.dp,
                      modifier = Modifier.testTag("story_viewer_report_btn")
                    )
                  }
                  if (onBlockAuthorForStory != null || onBlockAuthor != null) {
                    StudioCircleIconButton(
                      icon = Icons.Rounded.Block,
                      contentDescription = "Kullanıcıyı engelle",
                      onClick = {
                        onDismiss()
                        if (onBlockAuthorForStory != null) {
                          onBlockAuthorForStory(activeStory)
                        } else {
                          onBlockAuthor?.invoke()
                        }
                      },
                      tint = MaterialTheme.colorScheme.error,
                      size = 48.dp,
                      modifier = Modifier.testTag("story_viewer_block_btn")
                    )
                  }
                }
                StudioCircleIconButton(
                  icon = Icons.Rounded.Close,
                  contentDescription = "Hikayeyi kapat",
                  onClick = onDismiss,
                  tint = Color.White,
                  size = 48.dp,
                  modifier = Modifier.testTag("close_story_viewer_btn")
                )
              }
            }
          }

          Box(
            modifier =
              Modifier.width(targetWidth)
                .height(targetHeight)
                .pointerInput(group.userId, safeIndex, group.stories.size, page, effectiveGroups.size) {
                  detectTapGestures(
                    onPress = {
                      isHoldingPause = true
                      tryAwaitRelease()
                      isHoldingPause = false
                    },
                    onTap = { tapOffset ->
                      focusManager.clearFocus()
                      val isLeftTap = tapOffset.x < size.width * 0.34f
                      if (isLeftTap) {
                        if (safeIndex > 0) {
                          storyIndex = safeIndex - 1
                          progress = 0f
                        } else if (page > 0) {
                          val prevTarget = (page - 1).coerceIn(0, (effectiveGroups.size - 1).coerceAtLeast(0))
                          scope.launch { runCatching { pagerState.animateScrollToPage(prevTarget) } }
                        } else {
                          progress = 0f
                        }
                      } else {
                        if (safeIndex < group.stories.lastIndex) {
                          storyIndex = safeIndex + 1
                          progress = 0f
                        } else if (page < effectiveGroups.lastIndex) {
                          val nextTarget = (page + 1).coerceIn(0, (effectiveGroups.size - 1).coerceAtLeast(0))
                          scope.launch { runCatching { pagerState.animateScrollToPage(nextTarget) } }
                        } else {
                          onDismiss()
                        }
                      }
                    }
                  )
                }
          ) {
            StoryCardVisualPreview(
              story = activeStory,
              modifier = Modifier.fillMaxSize().testTag("story_viewer_card")
            )
          }

          // Quick Reaction chips if not author (compact glass pills)
          if (!resolvedIsAuthor && onReplyStory != null && !isImeOpen) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.fillMaxWidth().testTag("story_quick_reactions_bar")
            ) {
              listOf("🔥", "❤️", "👏", "🎵", "😍", "😂").forEach { emoji ->
                Surface(
                  shape = CircleShape,
                  color = Color(0x880D162C),
                  border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                  modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable {
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      onReplyStory(activeStory, emoji)
                      showStoryConfirmation("$emoji yanıtı iletildi ✓")
                    }
                    .testTag("story_quick_reaction_$emoji")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(text = emoji, fontSize = 20.sp)
                  }
                }
              }
            }
          }

          // Frosted Glass Bottom Bar ("cam efektli alt bar")
          Surface(
            color = Color(0xA60B1328),
            shape = RoundedCornerShape(24.dp),
            border =
              BorderStroke(
                width = 1.dp,
                brush =
                  Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.34f), storyAccent.copy(alpha = 0.22f))
                  )
              ),
            shadowElevation = 12.dp,
            modifier =
              Modifier.fillMaxWidth()
                .testTag("story_viewer_bottom_bar")
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
              ) {
                if (!resolvedIsAuthor && onReplyStory != null) {
                  fun submitReplyText() {
                    val textToSend = replyInput.trim()
                    if (textToSend.isNotBlank()) {
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      onReplyStory(activeStory, textToSend)
                      replyInput = ""
                      isHoldingPause = false
                      isReplyFocused = false
                      focusManager.clearFocus()
                      showStoryConfirmation("İletildi: \"$textToSend\"")
                    }
                  }

                  OutlinedTextField(
                    value = replyInput,
                    onValueChange = { replyInput = it.take(300) },
                    placeholder = {
                      Text(
                        text = "Hikayeye yanıt yaz...",
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitReplyText() }),
                    colors = OutlinedTextFieldDefaults.colors(
                      focusedTextColor = Color.White,
                      unfocusedTextColor = Color.White,
                      cursorColor = storyAccent,
                      focusedBorderColor = storyAccent,
                      unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                      focusedContainerColor = Color(0x99121C36),
                      unfocusedContainerColor = Color(0x66101830)
                    ),
                    trailingIcon = {
                      if (replyInput.isNotBlank()) {
                        IconButton(
                          onClick = { submitReplyText() },
                          modifier = Modifier.size(40.dp).testTag("story_reply_send_btn")
                        ) {
                          Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Gönder",
                            tint = storyAccent,
                            modifier = Modifier.size(19.dp)
                          )
                        }
                      }
                    },
                    modifier =
                      Modifier.weight(1f)
                        .onFocusChanged { focusState ->
                          isReplyFocused = focusState.isFocused
                        }
                        .testTag("story_reply_input")
                  )
                } else {
                  StudioGradientCtaButton(
                    text = "Parçayı Çal",
                    icon = Icons.Rounded.PlayArrow,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 11.dp),
                    onClick = {
                      onPlayTrack(activeStory.toMusicTrack())
                      onDismiss()
                    },
                    modifier = Modifier.weight(1f).testTag("story_viewer_play_btn")
                  )
                }

                // Heart Like Button with counter (48dp touch height)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                  modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(
                      if (isLikedLocally) Color(0x33FF2D55) else Color.White.copy(alpha = 0.14f)
                    )
                    .border(
                      1.dp,
                      if (isLikedLocally) Color(0x88FF2D55) else Color.White.copy(alpha = 0.22f),
                      CircleShape
                    )
                    .clickable {
                      val willLike = !isLikedLocally
                      isLikedLocally = willLike
                      likesCountDisplay = (likesCountDisplay + if (willLike) 1 else -1).coerceAtLeast(0L)
                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                      onLikeStory?.invoke(activeStory)
                      if (willLike) showStoryConfirmation("Hikaye beğenildi ❤️")
                    }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("story_viewer_like_btn")
                ) {
                  Icon(
                    imageVector = if (isLikedLocally) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLikedLocally) "Beğeniyi kaldır" else "Hikayeyi beğen",
                    tint = if (isLikedLocally) Color(0xFFFF2D55) else Color.White,
                    modifier = Modifier.size(22.dp)
                  )
                  if (likesCountDisplay > 0) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                      text = "$likesCountDisplay",
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = Color.White
                    )
                  }
                }

                if (!resolvedIsAuthor && (onMessageAuthorForStory != null || onMessageAuthor != null)) {
                  StudioCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Mesaj Gönder",
                    onClick = {
                      onMessageAuthorForStory?.invoke(activeStory) ?: onMessageAuthor?.invoke()
                    },
                    size = 48.dp,
                    tint = storyAccent,
                    modifier = Modifier.testTag("story_viewer_dm_btn")
                  )
                }

                if (!resolvedIsAuthor && onReplyStory != null) {
                  StudioCircleIconButton(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = "Parçayı Çal",
                    onClick = {
                      onPlayTrack(activeStory.toMusicTrack())
                      onDismiss()
                    },
                    size = 48.dp,
                    tint = Color.White,
                    modifier = Modifier.testTag("story_viewer_play_btn")
                  )
                }

                StudioCircleIconButton(
                  icon = Icons.Rounded.Share,
                  contentDescription = "Kartı Paylaş",
                  onClick = {
                    isSharing = true
                    scope.launch {
                      val uri = StoryBitmapRenderer.renderAndCacheStoryPngUri(context, activeStory)
                      isSharing = false
                      if (uri != null) {
                        val launched = StoryBitmapRenderer.launchExternalStoryShareChooser(context, uri, activeStory)
                        if (!launched) {
                          showStoryConfirmation("Paylaşım penceresi açılamadı.")
                        }
                      } else {
                        showStoryConfirmation("Hikaye kartı görseli oluşturulamadı.")
                      }
                    }
                  },
                  size = 48.dp,
                  tint = Color.White,
                  modifier = Modifier.testTag("story_viewer_share_png_btn")
                )
              }
            }
          }
        }
      }
    }

    // Floating in-viewer confirmation pill (visible inside Dialog above all story layers)
    AnimatedVisibility(
      visible = inViewerConfirmation != null,
      enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp)
    ) {
      Surface(
        color = Color(0xEB0E1830),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, ambientAccent.copy(alpha = 0.65f)),
        shadowElevation = 10.dp,
        modifier = Modifier.testTag("story_viewer_confirmation_pill")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = ambientAccent,
            modifier = Modifier.size(17.dp)
          )
          Text(
            text = inViewerConfirmation.orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
fun StoryCardVisualPreview(
  story: MusicStoryItem,
  modifier: Modifier = Modifier
) {
  val theme = StoryCardTheme.fromRaw(story.cardTheme)
  val startColor = Color(theme.startColorHex)
  val endColor = Color(theme.endColorHex)
  val accentColor = Color(theme.accentColorHex)

  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(26.dp))
        .background(
          Brush.linearGradient(
            colors = listOf(startColor, endColor, Color(0xFF060912))
          )
        )
        .border(1.4.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(26.dp))
        .padding(14.dp)
  ) {
    Column(
      verticalArrangement = Arrangement.SpaceBetween,
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxSize()
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        StudioAvatar(
          photoUrlOrPath = story.userAvatarUrl,
          contentDescription = story.userName,
          size = 28.dp,
          ringColor = accentColor
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = story.userName.ifBlank { "Vizyon Dinleyicisi" },
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = story.userHandle.ifBlank { "@vizyon" },
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        Surface(
          color = accentColor.copy(alpha = 0.22f),
          shape = RoundedCornerShape(999.dp)
        ) {
          Text(
            text = theme.label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
          )
        }
      }

      Surface(
        color = Color(0x990A1224),
        shape = RoundedCornerShape(20.dp),
        modifier =
          Modifier.weight(1f, fill = false)
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
      ) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.padding(12.dp)
        ) {
          AsyncImage(
            model = story.albumArtUrl.ifBlank { null },
            contentDescription = story.trackTitle,
            placeholder = painterResource(R.drawable.img_playlist_cover),
            error = painterResource(R.drawable.img_playlist_cover),
            contentScale = ContentScale.Crop,
            modifier =
              Modifier.fillMaxWidth(0.62f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
          )
          Text(
            text = story.trackTitle.ifBlank { "Vizyon Parçası" },
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = story.artistName.ifBlank { "Vizyon Sanatçısı" },
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          LiveSoundwaveEqualizer(barCount = 16, energyBoost = 0.9f, height = 16.dp)
          if (story.note.isNotBlank()) {
            Text(
              text = "“${story.note}”",
              style = MaterialTheme.typography.bodySmall,
              fontStyle = FontStyle.Italic,
              color = Color(0xFFE2E8F0),
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
      }

      Text(
        text = "VİZYON MUSIC STUDIO",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.85f),
        fontWeight = FontWeight.Bold
      )
    }
  }
}
