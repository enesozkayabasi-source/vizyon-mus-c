package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.VoiceMessageAudioHelper
import com.example.model.AppAppearanceConfig
import com.example.model.BlockedUser
import com.example.model.ChatBackgroundTheme
import com.example.model.ChatBubbleStyle
import com.example.model.ChatPrivacy
import com.example.model.ChatWallpaperCategory
import com.example.model.DirectChatMessage
import com.example.model.DirectChatThread
import com.example.model.FollowConnection
import com.example.model.MusicTrack
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.model.formatRelativeTimeTr
import com.example.util.DevicePerfHelper
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DirectChatsListSection(
  chatsState: UiState<List<DirectChatThread>>,
  currentUserId: String?,
  publicListeners: List<PublicProfile>,
  onOpenChatThread: (PublicProfile) -> Unit,
  onOpenListenersTab: () -> Unit,
  onDeleteChatThread: (String) -> Unit = {},
  onBlockUser: (PublicProfile) -> Unit = {},
  onReportUser: (PublicProfile) -> Unit = {},
  onRetry: () -> Unit = {}
) {
  val selfUid = currentUserId ?: "local"
  val haptic = LocalHapticFeedback.current
  var openedActionPeerId by remember { mutableStateOf<String?>(null) }
  var pendingThreadActionPeer by remember { mutableStateOf<PublicProfile?>(null) }
  var pendingDeleteChat by remember { mutableStateOf<Pair<String, String>?>(null) }

  Column(
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth().testTag("direct_chats_list_section")
  ) {
    if (publicListeners.isNotEmpty()) {
      StudioSectionHeader(
        title = "Hızlı Sohbet Başlat",
        subtitle = "Müzik paylaşmak veya sohbet etmek için bir dinleyiciye dokun"
      )
      val quickChatPeers =
        remember(publicListeners) {
          publicListeners
            .distinctBy {
              it.userId.ifBlank { it.id }.ifBlank { it.handle }.ifBlank { it.hashCode().toString() }
            }
            .take(12)
        }
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        items(
          items = quickChatPeers,
          key = { person ->
            val keyId =
              person.userId.ifBlank { person.id }.ifBlank { person.handle }.ifBlank {
                person.hashCode().toString()
              }
            "quick_chat_$keyId"
          }
        ) { person ->
          GlassStudioCard(
            cornerRadius = 18.dp,
            onClick = { onOpenChatThread(person) },
            modifier = Modifier.width(116.dp).testTag("quick_chat_peer_${person.userId}")
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.fillMaxWidth().padding(10.dp)
            ) {
              StudioAvatar(
                photoUrlOrPath = person.photoUrl,
                contentDescription = person.displayName,
                size = 44.dp
              )
              Text(
                text = person.displayName.ifBlank { "Dinleyici" },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
              Text(
                text = person.handle.ifBlank { "@vizyon" },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }
    }

    when (chatsState) {
      is UiState.Loading -> {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
          CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }
      }
      is UiState.Error -> {
        StudioRetryStatusCard(
          message = chatsState.message,
          onRetry = onRetry,
          testTagPrefix = "chats_retry"
        )
      }
      is UiState.Success -> {
        val threads = remember(chatsState.data, selfUid) {
          chatsState.data.distinctBy { it.id.ifBlank { it.peerIdFor(selfUid) } }
        }
        StudioSectionHeader(
          title = "Sohbet Kutusu",
          subtitle = "İşlemler için sola kaydır veya basılı tut",
          badge = "${threads.size}"
        )
        if (threads.isEmpty()) {
          EmptySocialCard(
            icon = Icons.Rounded.ChatBubbleOutline,
            title = "Henüz sohbet başlamamış",
            subtitle = "Yukarıdan veya Dinleyiciler sekmesinden bir kullanıcı seçip anında mesaj ve şarkı gönderebilirsin.",
            actionLabel = "Dinleyicileri Keşfet",
            onAction = onOpenListenersTab
          )
        } else {
          threads.forEach { thread ->
            val peerId = thread.peerIdFor(selfUid)
            val peerName = thread.peerName(selfUid)
            val peerHandle = thread.peerHandle(selfUid)
            val peerAvatar = thread.peerAvatar(selfUid)
            val peerProfile =
              publicListeners.firstOrNull { it.userId == peerId }
                ?: PublicProfile(
                  id = peerId,
                  userId = peerId,
                  displayName = peerName,
                  handle = peerHandle,
                  photoUrl = peerAvatar
                )
            val resolvedName = peerProfile.displayName.ifBlank { peerName }.ifBlank { "Vizyon Dinleyicisi" }

            key(thread.id.ifBlank { peerId }) {
              SwipeableChatThreadRow(
                thread = thread,
                selfUid = selfUid,
                peerId = peerId,
                peerProfile = peerProfile,
                resolvedName = resolvedName,
                peerAvatar = peerAvatar,
                isActionsOpen = openedActionPeerId == peerId,
                onOpenActions = { openedActionPeerId = peerId },
                onCloseActions = {
                  if (openedActionPeerId == peerId) openedActionPeerId = null
                },
                onOpenChat = {
                  openedActionPeerId = null
                  onOpenChatThread(peerProfile)
                },
                onLongPress = {
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  openedActionPeerId = null
                  pendingThreadActionPeer = peerProfile.copy(displayName = resolvedName)
                },
                onBlock = {
                  openedActionPeerId = null
                  onBlockUser(peerProfile.copy(displayName = resolvedName))
                },
                onReport = {
                  openedActionPeerId = null
                  onReportUser(peerProfile.copy(displayName = resolvedName))
                },
                onDelete = {
                  openedActionPeerId = null
                  pendingDeleteChat = peerId to resolvedName
                }
              )
            }
          }
        }
      }
    }
  }

  pendingThreadActionPeer?.let { targetPeer ->
    val targetUid = targetPeer.userId.ifBlank { targetPeer.id }
    val targetName = targetPeer.displayName.ifBlank { "Vizyon Dinleyicisi" }
    AlertDialog(
      onDismissRequest = { pendingThreadActionPeer = null },
      title = { Text(targetName, fontWeight = FontWeight.Bold) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "${targetPeer.handle.ifBlank { "@vizyon" }} ile olan sohbet için bir işlem seç:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          StudioGlassButton(
            text = "Kullanıcıyı Şikayet Et",
            icon = Icons.Rounded.Flag,
            tintColor = MaterialTheme.colorScheme.secondary,
            onClick = {
              pendingThreadActionPeer = null
              onReportUser(targetPeer)
            },
            modifier = Modifier.fillMaxWidth().testTag("chat_thread_action_report_btn")
          )
          StudioGlassButton(
            text = "Kullanıcıyı Engelle",
            icon = Icons.Rounded.Block,
            tintColor = MaterialTheme.colorScheme.error,
            onClick = {
              pendingThreadActionPeer = null
              onBlockUser(targetPeer)
            },
            modifier = Modifier.fillMaxWidth().testTag("chat_thread_action_block_btn")
          )
          StudioGlassButton(
            text = "Sohbeti Benden Sil",
            icon = Icons.Rounded.DeleteOutline,
            tintColor = MaterialTheme.colorScheme.error,
            onClick = {
              pendingThreadActionPeer = null
              pendingDeleteChat = targetUid to targetName
            },
            modifier = Modifier.fillMaxWidth().testTag("chat_thread_action_delete_btn")
          )
        }
      },
      confirmButton = {
        TextButton(onClick = { pendingThreadActionPeer = null }) {
          Text("Vazgeç")
        }
      },
      modifier = Modifier.testTag("chat_thread_actions_dialog")
    )
  }

  pendingDeleteChat?.let { (peerId, peerDisplayName) ->
    ConfirmDeleteChatDialog(
      peerName = peerDisplayName,
      onDismiss = { pendingDeleteChat = null },
      onConfirm = {
        pendingDeleteChat = null
        onDeleteChatThread(peerId)
      }
    )
  }
}

@Composable
private fun SwipeableChatThreadRow(
  thread: DirectChatThread,
  selfUid: String,
  peerId: String,
  peerProfile: PublicProfile,
  resolvedName: String,
  peerAvatar: String,
  isActionsOpen: Boolean,
  onOpenActions: () -> Unit,
  onCloseActions: () -> Unit,
  onOpenChat: () -> Unit,
  onLongPress: () -> Unit,
  onBlock: () -> Unit,
  onReport: () -> Unit,
  onDelete: () -> Unit
) {
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()
  val revealWidthPx = remember(density) { with(density) { 176.dp.toPx() } }
  val offsetX = remember(peerId) { Animatable(0f) }

  LaunchedEffect(isActionsOpen) {
    val target = if (isActionsOpen) -revealWidthPx else 0f
    if (kotlin.math.abs(offsetX.value - target) > 1f) {
      offsetX.animateTo(target, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
    }
  }

  Box(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
  ) {
    if (offsetX.value < -2f) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        modifier =
          Modifier.matchParentSize()
            .background(
              MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
              RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 10.dp)
            .testTag("chat_swipe_actions_panel_$peerId")
      ) {
        SwipeRevealChatActionButton(
          icon = Icons.Rounded.Block,
          label = "Engelle",
          tint = MaterialTheme.colorScheme.error,
          onClick = onBlock,
          modifier = Modifier.testTag("swipe_block_chat_btn_$peerId")
        )
        SwipeRevealChatActionButton(
          icon = Icons.Rounded.Flag,
          label = "Şikayet",
          tint = Color(0xFFF59E0B),
          onClick = onReport,
          modifier = Modifier.testTag("swipe_report_chat_btn_$peerId")
        )
        SwipeRevealChatActionButton(
          icon = Icons.Rounded.DeleteOutline,
          label = "Sil",
          tint = MaterialTheme.colorScheme.error,
          onClick = onDelete,
          modifier = Modifier.testTag("delete_chat_btn_$peerId")
        )
      }
    }

    val myLastReadAt = thread.lastReadAtBy[selfUid] ?: 0L
    val isUnread =
      thread.lastMessageAtMillis > 0L &&
        thread.lastSenderId.isNotBlank() &&
        thread.lastSenderId != selfUid &&
        thread.lastMessageAtMillis > myLastReadAt

    GlassStudioCard(
      highlighted = isUnread,
      cornerRadius = 20.dp,
      onClick = {
        if (offsetX.value < -12f) {
          onCloseActions()
        } else {
          onOpenChat()
        }
      },
      onLongClick = onLongPress,
      modifier =
        Modifier.fillMaxWidth()
          .offset { IntOffset(offsetX.value.roundToInt(), 0) }
          .pointerInput(peerId, revealWidthPx) {
            detectHorizontalDragGestures(
              onDragEnd = {
                scope.launch {
                  if (offsetX.value < -revealWidthPx * 0.38f) {
                    onOpenActions()
                    offsetX.animateTo(-revealWidthPx, spring(stiffness = Spring.StiffnessMediumLow))
                  } else {
                    onCloseActions()
                    offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                  }
                }
              },
              onDragCancel = {
                scope.launch {
                  onCloseActions()
                  offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                }
              },
              onHorizontalDrag = { change, dragAmount ->
                val next = (offsetX.value + dragAmount).coerceIn(-revealWidthPx, 0f)
                if (next != offsetX.value) {
                  change.consume()
                  scope.launch { offsetX.snapTo(next) }
                }
              }
            )
          }
          .testTag("chat_thread_card_$peerId")
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
      ) {
        StudioAvatar(
          photoUrlOrPath = peerProfile.photoUrl.ifBlank { peerAvatar },
          contentDescription = resolvedName,
          size = 48.dp
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = resolvedName,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f)
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
              if (isUnread) {
                Surface(
                  color = MaterialTheme.colorScheme.primary,
                  shape = CircleShape,
                  modifier = Modifier.testTag("chat_thread_unread_badge_$peerId")
                ) {
                  Text(
                    text = "Yeni",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                  )
                }
              }
              Text(
                text = formatRelativeTimeTr(thread.updatedAt),
                style = MaterialTheme.typography.labelSmall,
                color = if (isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
          Text(
            text =
              if (thread.lastTrackTitle.isNotBlank()) "♪ ${thread.lastTrackTitle} • ${thread.lastMessageText}"
              else thread.lastMessageText.ifBlank { "Sohbeti aç" },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@Composable
private fun SwipeRevealChatActionButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    color = tint.copy(alpha = 0.16f),
    shape = RoundedCornerShape(14.dp),
    modifier =
      modifier
        .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
        .clip(RoundedCornerShape(14.dp))
        .border(0.8.dp, tint.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(18.dp)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = tint,
        fontWeight = FontWeight.Bold,
        maxLines = 1
      )
    }
  }
}

@Composable
private fun ConfirmDeleteChatDialog(
  peerName: String,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sohbeti Benden Sil", fontWeight = FontWeight.Bold) },
    text = {
      Text("$peerName ile olan bu sohbet sadece senin cihazından ve hesabından silinecektir. Mesajlar karşı tarafta kalmaya devam eder.")
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.testTag("confirm_delete_chat_btn")
      ) {
        Text("Benden Sil", color = Color.White, fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Vazgeç")
      }
    },
    modifier = Modifier.testTag("confirm_delete_chat_dialog")
  )
}

data class AdaptiveBubblePalette(
  val myContainer: Color,
  val myGradientBrush: Brush?,
  val myBorder: Color,
  val myTextColor: Color,
  val myMetaColor: Color,
  val peerContainer: Color,
  val peerBorder: Color,
  val peerTextColor: Color,
  val peerMetaColor: Color
)

fun resolveAdaptiveBubbleColors(
  style: ChatBubbleStyle,
  bgTheme: ChatBackgroundTheme,
  hasCustomWallpaper: Boolean,
  colorScheme: ColorScheme,
  isDarkSurface: Boolean = colorScheme.background.luminance() < 0.5f
): AdaptiveBubblePalette {
  val backdropIsDark = if (hasCustomWallpaper) true else isDarkSurface
  val rawThemeAccent =
    if (hasCustomWallpaper) {
      colorScheme.primary
    } else if (backdropIsDark) {
      lerp(Color(bgTheme.accentColorHex), colorScheme.primary, 0.36f)
    } else {
      lerp(Color(bgTheme.lightAccentColorHex), colorScheme.primary, 0.44f)
    }

  return when (style) {
    ChatBubbleStyle.ADAPTIVE_GLASS -> {
      if (backdropIsDark) {
        AdaptiveBubblePalette(
          myContainer = rawThemeAccent.copy(alpha = if (hasCustomWallpaper) 0.46f else 0.32f),
          myGradientBrush = null,
          myBorder = rawThemeAccent.copy(alpha = 0.64f),
          myTextColor = Color(0xFFF7FAFF),
          myMetaColor = Color.White.copy(alpha = 0.78f),
          peerContainer = Color(0xFF0E172B).copy(alpha = if (hasCustomWallpaper) 0.86f else 0.78f),
          peerBorder = Color.White.copy(alpha = 0.16f),
          peerTextColor = Color(0xFFF3F7FF),
          peerMetaColor = Color(0xFFB4C4DC)
        )
      } else {
        AdaptiveBubblePalette(
          myContainer = rawThemeAccent.copy(alpha = 0.16f),
          myGradientBrush = null,
          myBorder = rawThemeAccent.copy(alpha = 0.42f),
          myTextColor = colorScheme.onSurface,
          myMetaColor = colorScheme.onSurfaceVariant,
          peerContainer = Color.White.copy(alpha = 0.88f),
          peerBorder = colorScheme.outline.copy(alpha = 0.22f),
          peerTextColor = colorScheme.onSurface,
          peerMetaColor = colorScheme.onSurfaceVariant
        )
      }
    }
    ChatBubbleStyle.NEON_BORDER -> {
      if (backdropIsDark) {
        AdaptiveBubblePalette(
          myContainer = Color(0xFF091326).copy(alpha = 0.90f),
          myGradientBrush = null,
          myBorder = rawThemeAccent.copy(alpha = 0.94f),
          myTextColor = Color(0xFFF8FAFF),
          myMetaColor = Color(0xFFC0D4F2),
          peerContainer = Color(0xFF0D1422).copy(alpha = 0.88f),
          peerBorder = colorScheme.secondary.copy(alpha = 0.68f),
          peerTextColor = Color(0xFFF1F6FF),
          peerMetaColor = Color(0xFFAEC0D8)
        )
      } else {
        AdaptiveBubblePalette(
          myContainer = Color.White.copy(alpha = 0.95f),
          myGradientBrush = null,
          myBorder = rawThemeAccent.copy(alpha = 0.88f),
          myTextColor = colorScheme.onSurface,
          myMetaColor = colorScheme.onSurfaceVariant,
          peerContainer = colorScheme.surface.copy(alpha = 0.92f),
          peerBorder = colorScheme.secondary.copy(alpha = 0.56f),
          peerTextColor = colorScheme.onSurface,
          peerMetaColor = colorScheme.onSurfaceVariant
        )
      }
    }
    ChatBubbleStyle.SOFT_MATTE -> {
      if (backdropIsDark) {
        AdaptiveBubblePalette(
          myContainer = lerp(Color(0xFF182744), rawThemeAccent, 0.22f).copy(alpha = 0.96f),
          myGradientBrush = null,
          myBorder = rawThemeAccent.copy(alpha = 0.30f),
          myTextColor = Color(0xFFF5F8FF),
          myMetaColor = Color(0xFFBBD0EE),
          peerContainer = Color(0xFF151C2A).copy(alpha = 0.95f),
          peerBorder = Color.White.copy(alpha = 0.10f),
          peerTextColor = Color(0xFFF0F4FC),
          peerMetaColor = Color(0xFFA8B8D0)
        )
      } else {
        AdaptiveBubblePalette(
          myContainer = lerp(colorScheme.primaryContainer, rawThemeAccent, 0.16f),
          myGradientBrush = null,
          myBorder = rawThemeAccent.copy(alpha = 0.24f),
          myTextColor = colorScheme.onPrimaryContainer,
          myMetaColor = colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
          peerContainer = Color.White.copy(alpha = 0.94f),
          peerBorder = colorScheme.outline.copy(alpha = 0.18f),
          peerTextColor = colorScheme.onSurface,
          peerMetaColor = colorScheme.onSurfaceVariant
        )
      }
    }
    ChatBubbleStyle.STUDIO_GRADIENT -> {
      AdaptiveBubblePalette(
        myContainer = rawThemeAccent.copy(alpha = 0.90f),
        myGradientBrush =
          Brush.linearGradient(
            listOf(
              rawThemeAccent.copy(alpha = 0.95f),
              lerp(colorScheme.secondary, rawThemeAccent, 0.32f).copy(alpha = 0.88f)
            )
          ),
        myBorder = Color.White.copy(alpha = if (backdropIsDark) 0.28f else 0.42f),
        myTextColor = Color.White,
        myMetaColor = Color.White.copy(alpha = 0.86f),
        peerContainer =
          if (backdropIsDark) Color(0xFF111A2E).copy(alpha = 0.88f)
          else Color.White.copy(alpha = 0.92f),
        peerBorder =
          if (backdropIsDark) Color.White.copy(alpha = 0.16f)
          else colorScheme.outline.copy(alpha = 0.22f),
        peerTextColor = if (backdropIsDark) Color(0xFFF4F7FF) else colorScheme.onSurface,
        peerMetaColor = if (backdropIsDark) Color(0xFFB4C3DC) else colorScheme.onSurfaceVariant
      )
    }
  }
}

val STUDIO_CHAT_WALLPAPER_PRESETS: List<ChatBackgroundTheme> =
  listOf(
    ChatBackgroundTheme.STUDIO_DEFAULT,
    ChatBackgroundTheme.AMOLED_STARS,
    ChatBackgroundTheme.TOPOGRAPHIC_MATTE,
    ChatBackgroundTheme.AURORA_WAVE,
    ChatBackgroundTheme.OCEAN_DEPTH,
    ChatBackgroundTheme.SUNSET_VINYL,
    ChatBackgroundTheme.EMERALD_PULSE,
    ChatBackgroundTheme.RETRO_SYNTHWAVE,
    ChatBackgroundTheme.CLUB_STROBE,
    ChatBackgroundTheme.CYBERPUNK_NEON
  )

@Composable
fun ChatWallpaperBackground(
  bgTheme: ChatBackgroundTheme,
  customWallpaperPath: String = "",
  modifier: Modifier = Modifier,
  isPreviewMini: Boolean = false
) {
  val colorScheme = MaterialTheme.colorScheme
  val isDarkSurface = colorScheme.background.luminance() < 0.5f
  val isPureAmoled = isDarkSurface && colorScheme.background.luminance() < 0.01f
  val customFile =
    remember(customWallpaperPath) {
      customWallpaperPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
  val hasCustomPhoto = bgTheme == ChatBackgroundTheme.CUSTOM_PHOTO && customFile != null

  if (hasCustomPhoto) {
    Box(modifier = modifier) {
      AsyncImage(
        model = customFile,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize()
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color(0x8C040814),
                  Color(0x99060C1C),
                  Color(0xAA040814)
                )
              )
            )
      )
    }
    return
  }

  val baseStart = Color(if (isDarkSurface) bgTheme.startColorHex else bgTheme.lightStartColorHex)
  val baseEnd = Color(if (isDarkSurface) bgTheme.endColorHex else bgTheme.lightEndColorHex)
  val baseAccent = Color(if (isDarkSurface) bgTheme.accentColorHex else bgTheme.lightAccentColorHex)

  val startColor =
    lerp(baseStart, colorScheme.primary, if (isDarkSurface) 0.14f else 0.09f).let { col ->
      if (isPureAmoled) lerp(col, Color(0xFF020408), 0.42f) else col
    }
  val endColor =
    lerp(baseEnd, colorScheme.secondary, if (isDarkSurface) 0.12f else 0.10f).let { col ->
      if (isPureAmoled) lerp(col, Color(0xFF04070D), 0.35f) else col
    }
  val patternAccent = lerp(baseAccent, colorScheme.primary, 0.34f)
  val secondaryAccent = lerp(colorScheme.secondary, patternAccent, 0.30f)

  Box(
    modifier =
      modifier.background(
        Brush.verticalGradient(
          colors =
            listOf(
              startColor,
              endColor,
              lerp(endColor, patternAccent, if (isDarkSurface) 0.14f else 0.06f)
            )
        )
      )
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val w = size.width
      val h = size.height
      if (w <= 0f || h <= 0f) return@Canvas
      val maxDim = w.coerceAtLeast(h)
      val baseStroke = if (isPreviewMini) 0.9.dp.toPx() else 1.25.dp.toPx()
      val glowMul = if (isDarkSurface) 1.0f else 0.72f

      // Layer 1: Multi-anchor ambient mesh gradients synced with active palette
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(patternAccent.copy(alpha = 0.24f * glowMul), Color.Transparent),
            center = Offset(w * 0.18f, h * 0.16f),
            radius = maxDim * 0.62f
          ),
        center = Offset(w * 0.18f, h * 0.16f),
        radius = maxDim * 0.62f
      )
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(secondaryAccent.copy(alpha = 0.18f * glowMul), Color.Transparent),
            center = Offset(w * 0.86f, h * 0.84f),
            radius = maxDim * 0.58f
          ),
        center = Offset(w * 0.86f, h * 0.84f),
        radius = maxDim * 0.58f
      )

      // Layer 2: Curated modern vector / architectural artwork per preset (no childish doodles)
      when (bgTheme) {
        ChatBackgroundTheme.STUDIO_DEFAULT, ChatBackgroundTheme.CUSTOM_PHOTO -> {
          // Subtle studio micro-dot matrix + twin sweeping bezier ribbons
          val step = (if (isPreviewMini) 12.dp else 22.dp).toPx().coerceAtLeast(10f)
          val dotTint = (if (isDarkSurface) Color.White else colorScheme.onSurface).copy(alpha = if (isDarkSurface) 0.045f else 0.04f)
          var x = step * 0.6f
          while (x < w) {
            var y = step * 0.6f
            while (y < h) {
              drawCircle(color = dotTint, radius = if (isPreviewMini) 0.8f else 1.2f, center = Offset(x, y))
              y += step
            }
            x += step
          }
          listOf(0.40f to 0.22f, 0.54f to 0.14f).forEachIndexed { idx, (yFrac, alpha) ->
            val p = Path().apply {
              moveTo(-w * 0.05f, h * yFrac)
              cubicTo(
                w * 0.30f, h * (yFrac - 0.14f),
                w * 0.68f, h * (yFrac + 0.16f),
                w * 1.05f, h * (yFrac - 0.04f)
              )
            }
            drawPath(
              path = p,
              color = (if (idx == 0) patternAccent else secondaryAccent).copy(alpha = alpha * glowMul),
              style = Stroke(width = baseStroke * if (idx == 0) 1.4f else 1.0f, cap = StrokeCap.Round)
            )
          }
        }

        ChatBackgroundTheme.AMOLED_STARS -> {
          // Precision minimal constellation nodes + subtle hairline orbital arcs
          drawCircle(
            color = patternAccent.copy(alpha = 0.12f * glowMul),
            radius = maxDim * 0.44f,
            center = Offset(w * 0.78f, h * 0.22f),
            style = Stroke(width = baseStroke * 0.85f)
          )
          drawCircle(
            color = secondaryAccent.copy(alpha = 0.08f * glowMul),
            radius = maxDim * 0.64f,
            center = Offset(w * 0.78f, h * 0.22f),
            style = Stroke(width = baseStroke * 0.75f)
          )
          val nodes = listOf(
            0.12f to 0.16f, 0.36f to 0.11f, 0.68f to 0.18f, 0.86f to 0.31f,
            0.22f to 0.43f, 0.54f to 0.37f, 0.78f to 0.56f, 0.17f to 0.72f,
            0.46f to 0.69f, 0.84f to 0.85f, 0.33f to 0.89f
          )
          nodes.forEachIndexed { idx, (rx, ry) ->
            val c = Offset(w * rx, h * ry)
            val r = (if (isPreviewMini) 1.2f else 1.9f) * if (idx % 3 == 0) 1.35f else 0.85f
            val starColor =
              if (idx % 3 == 0) patternAccent.copy(alpha = 0.50f * glowMul)
              else (if (isDarkSurface) Color.White else colorScheme.onSurface).copy(alpha = 0.22f)
            drawCircle(color = starColor, radius = r, center = c)
          }
        }

        ChatBackgroundTheme.TOPOGRAPHIC_MATTE -> {
          // Nested organic topographic contour elevation rings
          val anchor = Offset(w * 0.72f, h * 0.34f)
          for (ring in 1..6) {
            val baseR = maxDim * (0.11f * ring)
            val contour = Path()
            val segments = 36
            for (s in 0..segments) {
              val ang = (s / segments.toFloat()) * (2f * PI.toFloat())
              val warp = 1f + 0.14f * sin(ang * 3f + ring * 0.7f) + 0.07f * cos(ang * 2f - ring)
              val rx = anchor.x + cos(ang) * baseR * warp
              val ry = anchor.y + sin(ang) * baseR * warp * 0.84f
              if (s == 0) contour.moveTo(rx, ry) else contour.lineTo(rx, ry)
            }
            contour.close()
            drawPath(
              path = contour,
              color = (if (ring % 2 == 0) patternAccent else secondaryAccent).copy(alpha = (0.18f - ring * 0.018f) * glowMul),
              style = Stroke(width = baseStroke * 0.9f)
            )
          }
        }

        ChatBackgroundTheme.AURORA_WAVE -> {
          // Layered translucent silk northern-lights bands
          listOf(0.28f, 0.44f, 0.62f).forEachIndexed { idx, centerY ->
            val silk = Path().apply {
              moveTo(0f, h)
              val steps = 24
              for (i in 0..steps) {
                val t = i / steps.toFloat()
                val px = w * t
                val wave = sin(t * PI * 1.8 + idx * 1.1).toFloat() * h * 0.09f
                val py = h * centerY + wave
                if (i == 0) moveTo(px, py) else lineTo(px, py)
              }
              lineTo(w, h)
              lineTo(0f, h)
              close()
            }
            val bandColor = if (idx % 2 == 0) patternAccent else secondaryAccent
            drawPath(
              path = silk,
              brush = Brush.verticalGradient(
                colors = listOf(bandColor.copy(alpha = (0.17f - idx * 0.03f) * glowMul), Color.Transparent),
                startY = h * (centerY - 0.12f),
                endY = h
              )
            )
          }
        }

        ChatBackgroundTheme.OCEAN_DEPTH -> {
          // Soft caustics glow + concentric architectural lens ripples
          val lensCenter = Offset(w * 0.82f, h * 0.22f)
          listOf(0.20f, 0.36f, 0.54f, 0.74f).forEachIndexed { idx, mul ->
            drawCircle(
              color = (if (idx % 2 == 0) patternAccent else secondaryAccent).copy(alpha = (0.20f - idx * 0.035f) * glowMul),
              radius = maxDim * mul,
              center = lensCenter,
              style = Stroke(width = baseStroke * (1.25f - idx * 0.15f))
            )
          }
          val bottomLens = Offset(w * 0.14f, h * 0.88f)
          listOf(0.22f, 0.38f).forEachIndexed { idx, mul ->
            drawCircle(
              color = secondaryAccent.copy(alpha = (0.13f - idx * 0.04f) * glowMul),
              radius = maxDim * mul,
              center = bottomLens,
              style = Stroke(width = baseStroke * 0.9f)
            )
          }
        }

        ChatBackgroundTheme.SUNSET_VINYL -> {
          // Warm diffused horizon crescent + golden silk folds
          drawCircle(
            brush = Brush.radialGradient(
              colors = listOf(patternAccent.copy(alpha = 0.28f * glowMul), Color.Transparent),
              center = Offset(w * 0.75f, h * 0.30f),
              radius = maxDim * 0.42f
            ),
            center = Offset(w * 0.75f, h * 0.30f),
            radius = maxDim * 0.42f
          )
          for (layer in 0..2) {
            val yBase = h * (0.56f + layer * 0.12f)
            val fold = Path().apply {
              moveTo(0f, yBase)
              cubicTo(w * 0.32f, yBase - h * 0.09f, w * 0.66f, yBase + h * 0.07f, w, yBase - h * 0.04f)
              lineTo(w, h)
              lineTo(0f, h)
              close()
            }
            drawPath(
              path = fold,
              brush = Brush.verticalGradient(
                colors = listOf(patternAccent.copy(alpha = (0.14f - layer * 0.03f) * glowMul), Color.Transparent),
                startY = yBase - h * 0.1f,
                endY = h
              )
            )
          }
        }

        ChatBackgroundTheme.EMERALD_PULSE -> {
          // Architectural multi-harmonic smooth acoustic wave mesh (5 phase-shifted hairlines)
          for (line in 0 until 5) {
            val phase = line * 0.55f
            val yCenter = h * (0.44f + (line - 2) * 0.045f)
            val amp = h * (0.045f + line * 0.008f)
            val path = Path()
            val steps = 28
            for (s in 0..steps) {
              val t = s / steps.toFloat()
              val px = w * t
              val env = sin(t * PI).toFloat()
              val py = yCenter + sin(t * PI * 2.5 + phase).toFloat() * amp * (0.45f + 0.55f * env)
              if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
              path = path,
              color = (if (line % 2 == 0) patternAccent else secondaryAccent).copy(alpha = (0.24f - line * 0.03f) * glowMul),
              style = Stroke(width = baseStroke * 1.1f, cap = StrokeCap.Round)
            )
          }
        }

        ChatBackgroundTheme.RETRO_SYNTHWAVE -> {
          // Clean minimalist architectural horizon grid (refined hairline opacity)
          val horizonY = h * 0.54f
          drawLine(
            brush = Brush.horizontalGradient(
              listOf(Color.Transparent, patternAccent.copy(alpha = 0.28f * glowMul), Color.Transparent)
            ),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = baseStroke * 1.2f
          )
          val vanishX = w * 0.5f
          for (ray in -4..4) {
            drawLine(
              color = patternAccent.copy(alpha = 0.11f * glowMul),
              start = Offset(vanishX + ray * (w * 0.06f), horizonY),
              end = Offset(vanishX + ray * (w * 0.28f), h),
              strokeWidth = baseStroke * 0.75f
            )
          }
          listOf(0.06f, 0.14f, 0.25f, 0.39f).forEach { off ->
            drawLine(
              color = secondaryAccent.copy(alpha = 0.10f * glowMul),
              start = Offset(0f, horizonY + (h - horizonY) * off),
              end = Offset(w, horizonY + (h - horizonY) * off),
              strokeWidth = baseStroke * 0.7f
            )
          }
        }

        ChatBackgroundTheme.CLUB_STROBE -> {
          // Sculpted prism light shards with soft translucent gradient fills
          val shard1 = Path().apply {
            moveTo(w * 0.10f, 0f)
            lineTo(w * 0.42f, 0f)
            lineTo(w * 0.92f, h)
            lineTo(w * 0.54f, h)
            close()
          }
          drawPath(
            path = shard1,
            brush = Brush.linearGradient(
              colors = listOf(patternAccent.copy(alpha = 0.18f * glowMul), Color.Transparent),
              start = Offset(w * 0.1f, 0f),
              end = Offset(w * 0.9f, h)
            )
          )
          val shard2 = Path().apply {
            moveTo(w * 0.78f, 0f)
            lineTo(w, 0f)
            lineTo(w * 0.36f, h)
            lineTo(w * 0.14f, h)
            close()
          }
          drawPath(
            path = shard2,
            brush = Brush.linearGradient(
              colors = listOf(secondaryAccent.copy(alpha = 0.15f * glowMul), Color.Transparent),
              start = Offset(w, 0f),
              end = Offset(w * 0.2f, h)
            )
          )
        }

        ChatBackgroundTheme.CYBERPUNK_NEON -> {
          // Crisp architectural diagonal diamond lattice + subtle specular nodes
          val spacing = (if (isPreviewMini) 20.dp else 44.dp).toPx().coerceAtLeast(18f)
          val lineColor = patternAccent.copy(alpha = 0.11f * glowMul)
          val accentLineColor = secondaryAccent.copy(alpha = 0.08f * glowMul)
          var offset = -h
          while (offset < w + h) {
            drawLine(lineColor, Offset(offset, 0f), Offset(offset + h * 0.85f, h), strokeWidth = baseStroke * 0.72f)
            drawLine(accentLineColor, Offset(offset + h * 0.85f, 0f), Offset(offset, h), strokeWidth = baseStroke * 0.72f)
            offset += spacing
          }
        }
      }
    }
  }
}

@Composable
fun ChatWallpaperLivePreviewCard(
  peerName: String,
  appearance: AppAppearanceConfig,
  modifier: Modifier = Modifier,
  previewTestTag: String = "chat_settings_live_preview"
) {
  val hasWallpaperPhoto =
    appearance.chatBackgroundTheme == ChatBackgroundTheme.CUSTOM_PHOTO &&
      appearance.customChatWallpaperPath.isNotBlank() &&
      File(appearance.customChatWallpaperPath).exists()
  val palette =
    resolveAdaptiveBubbleColors(
      style = appearance.chatBubbleStyle,
      bgTheme = appearance.chatBackgroundTheme,
      hasCustomWallpaper = hasWallpaperPhoto,
      colorScheme = MaterialTheme.colorScheme
    )
  val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val useLightHeaderPill = !isDarkSurface && !hasWallpaperPhoto
  val activeLabel =
    if (hasWallpaperPhoto) "Özel Galeri Fotoğrafı"
    else appearance.chatBackgroundTheme.label

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(178.dp)
        .clip(RoundedCornerShape(22.dp))
        .border(
          width = 1.2.dp,
          brush =
            Brush.linearGradient(
              listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
              )
            ),
          shape = RoundedCornerShape(22.dp)
        )
        .testTag(previewTestTag)
  ) {
    ChatWallpaperBackground(
      bgTheme = appearance.chatBackgroundTheme,
      customWallpaperPath = appearance.customChatWallpaperPath,
      modifier = Modifier.matchParentSize()
    )

    Column(
      verticalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxSize().padding(12.dp)
    ) {
      // Mini WhatsApp-style header badge
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Surface(
          color =
            if (useLightHeaderPill) MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            else Color(0xB3091224),
          shape = RoundedCornerShape(999.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
          ) {
            Box(
              modifier =
                Modifier.size(8.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF22C55E))
            )
            Text(
              text = "${peerName.ifBlank { "Vizyon" }} • Canlı Önizleme",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (useLightHeaderPill) MaterialTheme.colorScheme.onSurface else Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
        }
        Surface(
          color = MaterialTheme.colorScheme.primary.copy(alpha = if (useLightHeaderPill) 0.16f else 0.24f),
          shape = RoundedCornerShape(999.dp),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
        ) {
          Text(
            text = activeLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (useLightHeaderPill) MaterialTheme.colorScheme.primary else Color.White,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
          )
        }
      }

      // Incoming sample bubble (peer)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Surface(
          color = palette.peerContainer,
          shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp),
          border = BorderStroke(1.dp, palette.peerBorder),
          modifier = Modifier.widthIn(max = 232.dp)
        ) {
          Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)) {
            Text(
              text = "Yeni stüdyo miksini duydun mu? 🎧",
              style = MaterialTheme.typography.bodySmall,
              color = palette.peerTextColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = "21:40",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
              color = palette.peerMetaColor
            )
          }
        }
      }

      // Outgoing sample bubble (me)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        val myShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp)
        Box(
          modifier =
            Modifier.widthIn(max = 248.dp)
              .clip(myShape)
              .then(
                if (palette.myGradientBrush != null) {
                  Modifier.background(palette.myGradientBrush, myShape)
                } else {
                  Modifier.background(palette.myContainer, myShape)
                }
              )
              .border(1.dp, palette.myBorder, myShape)
              .padding(horizontal = 11.dp, vertical = 7.dp)
        ) {
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "Evet, bu sohbet duvar kağıdı harika görünüyor!",
              style = MaterialTheme.typography.bodySmall,
              color = palette.myTextColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
              Text(
                text = "21:41",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = palette.myMetaColor
              )
              Icon(
                imageVector = Icons.Rounded.DoneAll,
                contentDescription = null,
                tint = if (palette.myGradientBrush != null) Color.White else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(13.dp)
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DirectChatThreadSheet(
  peer: PublicProfile,
  currentUserId: String?,
  isFollowerOrFollowing: Boolean,
  messagesState: UiState<List<DirectChatMessage>>,
  currentTrack: MusicTrack?,
  candidateTracks: List<MusicTrack>,
  onDismiss: () -> Unit,
  onSendMessage: (String, MusicTrack?) -> Unit,
  onPlayTrack: (MusicTrack) -> Unit,
  onDeleteChatThread: () -> Unit = {},
  onDeleteMessage: (DirectChatMessage) -> Unit = {},
  onDeleteMessageForEveryone: (DirectChatMessage) -> Unit = {},
  hasPendingMessageRequest: Boolean = false,
  isBlockedByPeer: Boolean = false,
  onSendVoiceMessage: (String, Long) -> Unit = { _, _ -> },
  onSendMessageRequest: (String) -> Unit = {},
  onSendVoiceMessageRequest: (String, Long) -> Unit = { _, _ -> },
  onBlockUser: () -> Unit = {},
  onReportUser: () -> Unit = {},
  onNotifyMessage: (String) -> Unit = {},
  embeddedInWindow: Boolean = false,
  appearance: AppAppearanceConfig = AppAppearanceConfig(),
  chatThread: DirectChatThread? = null,
  onOpenPeerProfile: () -> Unit = {},
  onSelectChatBackground: (ChatBackgroundTheme) -> Unit = {},
  onSelectChatBubbleStyle: (ChatBubbleStyle) -> Unit = {},
  onPickChatWallpaper: (Uri) -> Unit = {},
  onResetChatWallpaper: () -> Unit = {},
  onSendSticker: (String) -> Unit = {},
  onToggleReaction: (DirectChatMessage, String) -> Unit = { _, _ -> },
  onOpenStory: (String) -> Unit = {},
  pendingSendingMessageIds: Set<String> = emptySet(),
  failedMessageErrors: Map<String, String> = emptyMap(),
  chatErrorBanner: String? = null,
  onRetryFailedMessage: (String) -> Unit = {},
  onDismissChatErrorBanner: () -> Unit = {},
  onRetry: () -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val selfUid = currentUserId ?: "local"
  val haptic = LocalHapticFeedback.current
  val isConstrainedDevice = remember(context) { DevicePerfHelper.isConstrainedDevice(context) }
  var messageInput by remember { mutableStateOf("") }
  var attachedTrack by remember { mutableStateOf<MusicTrack?>(null) }
  var showTrackPicker by remember { mutableStateOf(false) }
  var showStickerDrawer by remember { mutableStateOf(false) }
  var targetReactionMessage by remember { mutableStateOf<DirectChatMessage?>(null) }
  var showChatSettingsSheet by remember { mutableStateOf(false) }
  var pendingDeleteThreadConfirm by remember { mutableStateOf(false) }
  var pendingDeleteMessage by remember { mutableStateOf<DirectChatMessage?>(null) }
  var revealedDeleteMessageId by remember(peer.userId) { mutableStateOf<String?>(null) }

  // Voice recording & playback state (max 30 seconds)
  var isRecordingVoice by remember { mutableStateOf(false) }
  var recordingElapsedMs by remember { mutableLongStateOf(0L) }
  var recordedPreviewClip by remember { mutableStateOf<VoiceMessageAudioHelper.RecordedVoiceClip?>(null) }
  var playingVoiceKey by remember { mutableStateOf<String?>(null) }

  fun beginVoiceRecording() {
    recordedPreviewClip?.let { VoiceMessageAudioHelper.discardActiveRecording(it.filePath) }
    recordedPreviewClip = null
    VoiceMessageAudioHelper.stopPlayback()
    playingVoiceKey = null
    val res = VoiceMessageAudioHelper.startRecording(context)
    if (res.isSuccess) {
      recordingElapsedMs = 0L
      isRecordingVoice = true
    } else {
      onNotifyMessage(res.exceptionOrNull()?.localizedMessage ?: "Ses kaydı başlatılamadı.")
    }
  }

  val recordAudioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        beginVoiceRecording()
      } else {
        onNotifyMessage("Sesli mesaj kaydetmek için mikrofon izni gereklidir.")
      }
    }

  LaunchedEffect(isRecordingVoice) {
    if (!isRecordingVoice) return@LaunchedEffect
    val startedAt = System.currentTimeMillis()
    while (isRecordingVoice) {
      val elapsed = System.currentTimeMillis() - startedAt
      recordingElapsedMs = elapsed.coerceAtMost(VoiceMessageAudioHelper.MAX_DURATION_MS)
      if (elapsed >= VoiceMessageAudioHelper.MAX_DURATION_MS) {
        isRecordingVoice = false
        VoiceMessageAudioHelper.stopRecordingAndEncode(elapsed)
          .onSuccess { clip -> recordedPreviewClip = clip }
          .onFailure { err -> onNotifyMessage(err.localizedMessage ?: "Ses kaydı tamamlanamadı.") }
        break
      }
      delay(200L)
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      targetReactionMessage = null
      revealedDeleteMessageId = null
      VoiceMessageAudioHelper.stopPlayback()
      VoiceMessageAudioHelper.discardActiveRecording(recordedPreviewClip?.filePath)
    }
  }

  val trackOptions = remember(currentTrack, candidateTracks) {
    (listOfNotNull(currentTrack) + candidateTracks).distinctBy { it.trackId }.take(8)
  }
  val privacy = ChatPrivacy.fromRaw(peer.chatPrivacy)
  val blockedByPrivacy = privacy == ChatPrivacy.FOLLOWERS_ONLY && !isFollowerOrFollowing

  val listState = rememberLazyListState()
  val rawMessages = (messagesState as? UiState.Success)?.data.orEmpty()
  val messages =
    remember(rawMessages) {
      rawMessages.distinctBy { msg ->
        msg.id.ifBlank {
          "${msg.senderId}_${msg.text}_${msg.createdAt?.seconds ?: 0L}_${msg.hashCode()}"
        }
      }
    }
  val seenBubbleIds = remember(peer.userId) { HashSet<String>() }
  var chatBaselineLoaded by remember(peer.userId) { mutableStateOf(false) }

  LaunchedEffect(peer.userId, messagesState) {
    if (messagesState is UiState.Success && !chatBaselineLoaded) {
      messages.forEach { seenBubbleIds.add(it.id) }
      chatBaselineLoaded = true
    }
  }

  LaunchedEffect(messages) {
    val activeKeys = messages.map {
      it.id.ifBlank { "${it.senderId}_${it.text}_${it.createdAt?.seconds ?: 0L}_${it.hashCode()}" }
    }.toSet()
    if (revealedDeleteMessageId != null && revealedDeleteMessageId !in activeKeys) {
      revealedDeleteMessageId = null
    }
    val openRx = targetReactionMessage
    if (openRx != null && messages.none { it.id == openRx.id }) {
      targetReactionMessage = null
    }
  }

  val localDensity = LocalDensity.current
  val imeBottom = WindowInsets.ime.getBottom(localDensity)
  val isImeOpen = imeBottom > 0
  LaunchedEffect(peer.userId, messages.size, messages.lastOrNull()?.id, isImeOpen) {
    if (messages.isNotEmpty()) {
      if (isImeOpen) {
        delay(90L)
      }
      runCatching {
        listState.animateScrollToItem((messages.size - 1).coerceAtLeast(0))
      }
    }
  }

  val customWallpaperFile =
    remember(appearance.customChatWallpaperPath) {
      appearance.customChatWallpaperPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    }
  val hasWallpaperPhoto =
    appearance.chatBackgroundTheme == ChatBackgroundTheme.CUSTOM_PHOTO && customWallpaperFile != null
  val hasRichBackdrop =
    hasWallpaperPhoto || appearance.chatBackgroundTheme != ChatBackgroundTheme.STUDIO_DEFAULT
  val bubblePalette =
    resolveAdaptiveBubbleColors(
      style = appearance.chatBubbleStyle,
      bgTheme = appearance.chatBackgroundTheme,
      hasCustomWallpaper = hasWallpaperPhoto,
      colorScheme = MaterialTheme.colorScheme
    )
  val peerLastReadAtMillis = chatThread?.peerLastReadAtMillis(selfUid) ?: 0L

  val chatBody: @Composable () -> Unit = {
    Box(
      modifier =
        if (embeddedInWindow) Modifier.fillMaxSize()
        else Modifier.fillMaxWidth().heightIn(min = 460.dp, max = 640.dp)
    ) {
      ChatWallpaperBackground(
        bgTheme = appearance.chatBackgroundTheme,
        customWallpaperPath = appearance.customChatWallpaperPath,
        modifier = Modifier.matchParentSize()
      )

      val bottomInsets =
        if (embeddedInWindow) {
          WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)
        } else {
          WindowInsets.ime.only(WindowInsetsSides.Bottom)
        }

      Column(
        modifier =
          (if (embeddedInWindow) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .windowInsetsPadding(bottomInsets)
            .consumeWindowInsets(bottomInsets)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        // Clickable Peer Header -> Opens User Profile + Single Chat Settings Button + Close
        Surface(
          color =
            if (hasRichBackdrop) MaterialTheme.colorScheme.surface.copy(alpha = 0.80f)
            else Color.Transparent,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
              Modifier.fillMaxWidth()
                .padding(
                  horizontal = if (hasRichBackdrop) 10.dp else 2.dp,
                  vertical = if (hasRichBackdrop) 6.dp else 0.dp
                )
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier =
                Modifier.weight(1f)
                  .clip(RoundedCornerShape(14.dp))
                  .clickable(onClick = onOpenPeerProfile)
                  .padding(vertical = 4.dp, horizontal = 4.dp)
                  .testTag("chat_header_profile_btn")
            ) {
              StudioAvatar(
                photoUrlOrPath = peer.photoUrl,
                contentDescription = peer.displayName,
                size = 44.dp
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = peer.displayName.ifBlank { "Vizyon Dinleyicisi" },
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = "${peer.handle.ifBlank { "@vizyon" }} • ${privacy.label}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }
            StudioCircleIconButton(
              icon = Icons.Rounded.Tune,
              contentDescription = "Sohbet ayarları",
              highlighted = showChatSettingsSheet,
              tint = MaterialTheme.colorScheme.primary,
              onClick = { showChatSettingsSheet = true },
              size = 48.dp,
              modifier = Modifier.testTag("chat_settings_btn")
            )
            StudioCircleIconButton(
              icon = Icons.Rounded.Close,
              contentDescription = "Sohbeti kapat",
              onClick = onDismiss,
              size = 48.dp,
              modifier = Modifier.testTag("close_direct_chat_btn")
            )
          }
        }

        if (currentUserId.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("chat_guest_warning_banner")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(16.dp)
              )
              Text(
                text = "Google oturumu bağlı değil — mesajlar karşı tarafa gitmez, yalnızca bu cihazda taslak kalır.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
              )
            }
          }
        }

        if (!isBlockedByPeer && blockedByPrivacy) {
          Surface(
            color =
              if (hasPendingMessageRequest) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
              else MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("direct_chat_request_banner")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(12.dp)
            ) {
              Icon(
                imageVector = if (hasPendingMessageRequest) Icons.Rounded.Schedule else Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (hasPendingMessageRequest) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
              )
              Text(
                text =
                  if (hasPendingMessageRequest)
                    "${peer.displayName} kullanıcısına mesaj isteği gönderildi."
                  else
                    "${peer.displayName} yalnızca takipçilerinden doğrudan mesaj alıyor.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }

        if (!chatErrorBanner.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("chat_error_banner")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
              )
              Text(
                text = chatErrorBanner,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
              )
              IconButton(
                onClick = onDismissChatErrorBanner,
                modifier = Modifier.size(48.dp).testTag("dismiss_chat_error_banner_btn")
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Uyarıyı kapat",
                  tint = MaterialTheme.colorScheme.onErrorContainer,
                  modifier = Modifier.size(18.dp)
                )
              }
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when (messagesState) {
            is UiState.Loading -> {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
              }
            }
            is UiState.Error -> {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                StudioRetryStatusCard(
                  message = messagesState.message,
                  onRetry = onRetry,
                  testTagPrefix = "chat_messages_retry"
                )
              }
            }
            is UiState.Success -> {
              if (messages.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
                  Surface(
                    color =
                      if (hasRichBackdrop) Color(0xFF0A1222).copy(alpha = 0.72f)
                      else Color.Transparent,
                    shape = RoundedCornerShape(16.dp)
                  ) {
                    Text(
                      text =
                        when {
                          isBlockedByPeer -> "${peer.displayName} tarafından engellendiğin için yeni mesaj gönderemezsin."
                          blockedByPrivacy -> "Aşağıdan ${peer.displayName} için mesaj isteği gönderebilirsin."
                          else -> "İlk mesajı, sesli mesajı veya sevdiğin bir şarkıyı ${peer.displayName} ile paylaş!"
                        },
                      style = MaterialTheme.typography.bodyMedium,
                      color = if (hasRichBackdrop) Color(0xFFE9F1FF) else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(14.dp)
                    )
                  }
                }
              } else {
                LazyColumn(
                  state = listState,
                  contentPadding = PaddingValues(vertical = 6.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
                  modifier = Modifier.fillMaxSize()
                ) {
                  items(
                    items = messages,
                    key = { msg ->
                      msg.id.ifBlank {
                        "${msg.senderId}_${msg.text}_${msg.createdAt?.seconds ?: 0L}_${msg.hashCode()}"
                      }
                    },
                    contentType = { "chat_message" }
                  ) { msg ->
                    val isMine = msg.senderId == selfUid
                    val track = msg.toAttachedTrack()
                    val bubbleShape = RoundedCornerShape(
                      topStart = 18.dp,
                      topEnd = 18.dp,
                      bottomStart = if (isMine) 18.dp else 4.dp,
                      bottomEnd = if (isMine) 4.dp else 18.dp
                    )
                    val shouldAnimateEntrance =
                      !isConstrainedDevice && remember(msg.id) { chatBaselineLoaded && seenBubbleIds.add(msg.id) }
                    val revealProgress = remember(msg.id) { Animatable(if (shouldAnimateEntrance) 0f else 1f) }
                    LaunchedEffect(msg.id, shouldAnimateEntrance) {
                      if (shouldAnimateEntrance) {
                        revealProgress.animateTo(
                          targetValue = 1f,
                          animationSpec =
                            spring(
                              dampingRatio = Spring.DampingRatioMediumBouncy,
                              stiffness = Spring.StiffnessMediumLow
                            )
                        )
                      }
                    }

                    val msgCreatedAtMs = msg.createdAt?.toDate()?.time ?: 0L
                    val isSeenByPeer = isMine && msgCreatedAtMs > 0L && peerLastReadAtMillis >= msgCreatedAtMs
                    val myGradient = bubblePalette.myGradientBrush
                    val bubbleContainerColor =
                      if (isMine) {
                        if (myGradient != null) Color.Transparent else bubblePalette.myContainer
                      } else {
                        bubblePalette.peerContainer
                      }
                    val bubbleBorderColor = if (isMine) bubblePalette.myBorder else bubblePalette.peerBorder
                    val bubbleTextColor = if (isMine) bubblePalette.myTextColor else bubblePalette.peerTextColor
                    val bubbleMetaColor = if (isMine) bubblePalette.myMetaColor else bubblePalette.peerMetaColor

                    val msgKey =
                      msg.id.ifBlank {
                        "${msg.senderId}_${msg.text}_${msg.createdAt?.seconds ?: 0L}_${msg.hashCode()}"
                      }
                    var bubbleSize by remember(msgKey) { mutableStateOf(IntSize.Zero) }
                    val bubbleWidthDp = with(localDensity) { bubbleSize.width.toDp() }
                    val bubbleHeightDp = with(localDensity) { bubbleSize.height.toDp() }
                    val deleteActionWidthDp =
                      when {
                        bubbleWidthDp in 1.dp..92.dp -> 60.dp
                        bubbleHeightDp >= 96.dp -> 76.dp
                        else -> 68.dp
                      }
                    val revealDeleteWidthPx = with(localDensity) { (deleteActionWidthDp + 6.dp).toPx() }
                    val deleteOffsetX = remember(msgKey) { Animatable(0f) }
                    var activeSwipeJob by remember(msgKey) { mutableStateOf<Job?>(null) }
                    val isDeleteRevealed = revealedDeleteMessageId == msgKey
                    LaunchedEffect(isDeleteRevealed) {
                      if (!isDeleteRevealed && deleteOffsetX.value != 0f) {
                        activeSwipeJob?.cancel()
                        deleteOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                      }
                    }

                    val revealFraction =
                      (-deleteOffsetX.value / revealDeleteWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val isTallBubble = bubbleHeightDp >= 96.dp

                    Row(
                      horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                      verticalAlignment = Alignment.Bottom,
                      modifier =
                        Modifier.fillMaxWidth()
                          .clipToBounds()
                          .then(
                            if (revealProgress.value < 0.999f) {
                              Modifier.graphicsLayer {
                                val t = revealProgress.value
                                val offsetPx = 28.dp.toPx()
                                val risePx = 14.dp.toPx()
                                translationX = (1f - t) * (if (isMine) offsetPx else -offsetPx)
                                translationY = (1f - t) * risePx
                                val sc = 0.88f + 0.12f * t
                                scaleX = sc
                                scaleY = sc
                                transformOrigin = TransformOrigin(if (isMine) 1f else 0f, 1f)
                                alpha = t.coerceIn(0f, 1f)
                              }
                            } else Modifier
                          )
                    ) {
                      if (!isMine) {
                        Box(
                          modifier =
                            Modifier.offset { IntOffset(deleteOffsetX.value.roundToInt(), 0) }
                        ) {
                          StudioAvatar(
                            photoUrlOrPath = msg.senderAvatarUrl.ifBlank { peer.photoUrl },
                            contentDescription = msg.senderName,
                            size = 28.dp
                          )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                      }

                      Box(
                        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
                      ) {
                        if (deleteOffsetX.value < -3f || isDeleteRevealed) {
                          val actionHeight = bubbleHeightDp.coerceAtLeast(48.dp)
                          Box(
                            contentAlignment = Alignment.CenterEnd,
                            modifier =
                              Modifier.align(Alignment.CenterEnd)
                                .height(actionHeight)
                                .graphicsLayer {
                                  alpha = revealFraction
                                  val sc = 0.86f + 0.14f * revealFraction
                                  scaleX = sc
                                  scaleY = sc
                                  transformOrigin = TransformOrigin(1f, 0.5f)
                                }
                          ) {
                            Surface(
                              color = MaterialTheme.colorScheme.error,
                              shape = bubbleShape,
                              onClick = {
                                revealedDeleteMessageId = null
                                pendingDeleteMessage = msg
                              },
                              modifier =
                                Modifier.width(deleteActionWidthDp)
                                  .fillMaxHeight()
                                  .heightIn(min = 48.dp)
                                  .testTag("delete_chat_msg_btn_${msg.id}")
                            ) {
                              if (isTallBubble) {
                                Column(
                                  horizontalAlignment = Alignment.CenterHorizontally,
                                  verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                  modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp)
                                ) {
                                  Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Mesajı sil",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                  )
                                  Text(
                                    text = "Sil",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                  )
                                }
                              } else {
                                Row(
                                  verticalAlignment = Alignment.CenterVertically,
                                  horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                                  modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                  Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Mesajı sil",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                  )
                                  Text(
                                    text = "Sil",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                  )
                                }
                              }
                            }
                          }
                        }

                        Box(
                          modifier =
                            Modifier.zIndex(1f)
                              .offset { IntOffset(deleteOffsetX.value.roundToInt(), 0) }
                              .pointerInput(msgKey, revealDeleteWidthPx) {
                                detectHorizontalDragGestures(
                                  onDragEnd = {
                                    activeSwipeJob?.cancel()
                                    activeSwipeJob =
                                      scope.launch {
                                        if (deleteOffsetX.value < -revealDeleteWidthPx * 0.38f) {
                                          revealedDeleteMessageId = msgKey
                                          deleteOffsetX.animateTo(
                                            -revealDeleteWidthPx,
                                            spring(stiffness = Spring.StiffnessMediumLow)
                                          )
                                        } else {
                                          if (revealedDeleteMessageId == msgKey) {
                                            revealedDeleteMessageId = null
                                          }
                                          deleteOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                        }
                                      }
                                  },
                                  onDragCancel = {
                                    activeSwipeJob?.cancel()
                                    activeSwipeJob =
                                      scope.launch {
                                        if (revealedDeleteMessageId == msgKey) {
                                          revealedDeleteMessageId = null
                                        }
                                        deleteOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                      }
                                  },
                                  onHorizontalDrag = { change, dragAmount ->
                                    val next = (deleteOffsetX.value + dragAmount).coerceIn(-revealDeleteWidthPx, 0f)
                                    if (next != deleteOffsetX.value) {
                                      change.consume()
                                      if (next < -8f && revealedDeleteMessageId != msgKey) {
                                        revealedDeleteMessageId = msgKey
                                      }
                                      activeSwipeJob?.cancel()
                                      activeSwipeJob = scope.launch { deleteOffsetX.snapTo(next) }
                                    }
                                  }
                                )
                              }
                        ) {
                          Surface(
                            color = bubbleContainerColor,
                            shape = bubbleShape,
                            modifier =
                              Modifier.widthIn(max = 268.dp)
                                .onSizeChanged { bubbleSize = it }
                                .clip(bubbleShape)
                                .then(
                                  if (isMine && myGradient != null) {
                                    Modifier.background(brush = myGradient, shape = bubbleShape)
                                  } else Modifier
                                )
                                .border(1.dp, bubbleBorderColor, bubbleShape)
                                .combinedClickable(
                                  onClick = {
                                    if (revealedDeleteMessageId != null) {
                                      revealedDeleteMessageId = null
                                    }
                                  },
                                  onDoubleClick = {
                                    revealedDeleteMessageId = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleReaction(msg, "❤️")
                                  },
                                  onLongClick = {
                                    revealedDeleteMessageId = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    targetReactionMessage = if (targetReactionMessage?.id == msg.id) null else msg
                                  }
                                )
                                .testTag("chat_msg_bubble_${msg.id}")
                          ) {
                        Column(
                          verticalArrangement = Arrangement.spacedBy(6.dp),
                          modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                          if (msg.hasTombstone) {
                            Row(
                              verticalAlignment = Alignment.CenterVertically,
                              horizontalArrangement = Arrangement.spacedBy(6.dp),
                              modifier = Modifier.testTag("chat_msg_tombstone_${msg.id}")
                            ) {
                              Icon(
                                imageVector = Icons.Rounded.Block,
                                contentDescription = null,
                                tint = bubbleMetaColor,
                                modifier = Modifier.size(14.dp)
                              )
                              Text(
                                text = "Bu mesaj herkes için silindi",
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = bubbleMetaColor
                              )
                            }
                          } else {
                            if (msg.isStickerMessage) {
                              val sticker = StickerCatalog.find(msg.stickerId)
                              if (sticker != null) {
                                StickerCard(
                                  sticker = sticker,
                                  isLargePreview = true,
                                  modifier = Modifier
                                    .width(152.dp)
                                    .heightIn(min = 136.dp)
                                    .testTag("chat_sticker_card_${msg.id}")
                                )
                              } else {
                                Text(
                                  text = msg.text.ifBlank { "[Çıkartma]" },
                                  style = MaterialTheme.typography.titleMedium,
                                  fontWeight = FontWeight.Bold,
                                  color = bubbleTextColor
                                )
                              }
                            }
                            if (msg.isStoryReplyMessage) {
                              Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                  .fillMaxWidth()
                                  .clip(RoundedCornerShape(12.dp))
                                  .combinedClickable(
                                    onClick = {
                                      if (msg.storyId.isNotBlank()) onOpenStory(msg.storyId)
                                    },
                                    onDoubleClick = {
                                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                      onToggleReaction(msg, "❤️")
                                    },
                                    onLongClick = {
                                      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                      targetReactionMessage = if (targetReactionMessage?.id == msg.id) null else msg
                                    }
                                  )
                                  .testTag("story_reply_preview_${msg.id}")
                              ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                  Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                  ) {
                                    Icon(
                                      Icons.Rounded.AutoAwesome,
                                      contentDescription = null,
                                      tint = MaterialTheme.colorScheme.primary,
                                      modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                      text = "Hikaye Yanıtı • ${msg.storyOwnerName.ifBlank { "Hikaye" }}",
                                      style = MaterialTheme.typography.labelSmall,
                                      fontWeight = FontWeight.Bold,
                                      color = MaterialTheme.colorScheme.primary,
                                      maxLines = 1,
                                      overflow = TextOverflow.Ellipsis
                                    )
                                  }
                                  Spacer(modifier = Modifier.height(4.dp))
                                  Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                  ) {
                                    AsyncImage(
                                      model = msg.albumArtUrl.ifBlank { null },
                                      contentDescription = msg.trackTitle,
                                      placeholder = painterResource(R.drawable.img_playlist_cover),
                                      error = painterResource(R.drawable.img_playlist_cover),
                                      contentScale = ContentScale.Crop,
                                      modifier = Modifier
                                        .size(width = 44.dp, height = 60.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                      Text(
                                        text = msg.trackTitle.ifBlank { "Müzik Hikayesi" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                      )
                                      if (msg.artistName.isNotBlank()) {
                                        Text(
                                          text = msg.artistName,
                                          style = MaterialTheme.typography.labelSmall,
                                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                                          maxLines = 1,
                                          overflow = TextOverflow.Ellipsis
                                        )
                                      }
                                      if (msg.storyNote.isNotBlank()) {
                                        Text(
                                          text = "\"${msg.storyNote}\"",
                                          style = MaterialTheme.typography.bodySmall,
                                          fontStyle = FontStyle.Italic,
                                          color = MaterialTheme.colorScheme.primary,
                                          maxLines = 2,
                                          overflow = TextOverflow.Ellipsis
                                        )
                                      }
                                    }
                                  }
                                }
                              }
                            }
                            if (msg.isVoiceMessage) {
                              val voiceKey = "msg_${msg.id}"
                              val isPlayingThis = playingVoiceKey == voiceKey
                              Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("voice_msg_bubble_${msg.id}")
                              ) {
                                Row(
                                  verticalAlignment = Alignment.CenterVertically,
                                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                  StudioCircleIconButton(
                                    icon = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlayingThis) "Sesli mesajı durdur" else "Sesli mesajı çal",
                                    size = 48.dp,
                                    highlighted = true,
                                    onClick = {
                                      if (isPlayingThis) {
                                        VoiceMessageAudioHelper.stopPlayback()
                                        playingVoiceKey = null
                                      } else {
                                        playingVoiceKey = voiceKey
                                        VoiceMessageAudioHelper.playVoiceClip(
                                          context = context,
                                          key = voiceKey,
                                          audioBase64 = msg.audioBase64,
                                          onCompleted = {
                                            if (playingVoiceKey == voiceKey) playingVoiceKey = null
                                          },
                                          onError = { err ->
                                            if (playingVoiceKey == voiceKey) playingVoiceKey = null
                                            onNotifyMessage(err)
                                          }
                                        )
                                      }
                                    },
                                    modifier = Modifier.testTag("play_voice_msg_${msg.id}")
                                  )
                                  Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                  )
                                  Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                      text = "Sesli Mesaj",
                                      style = MaterialTheme.typography.labelMedium,
                                      fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                      text = VoiceMessageAudioHelper.formatDurationMmSs(msg.audioDurationMs),
                                      style = MaterialTheme.typography.labelSmall,
                                      color = MaterialTheme.colorScheme.primary
                                    )
                                  }
                                }
                              }
                            }
                            if (track != null && !msg.isStoryReplyMessage) {
                              Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                                shape = RoundedCornerShape(12.dp),
                                modifier =
                                  Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .combinedClickable(
                                      onClick = { onPlayTrack(track) },
                                      onDoubleClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleReaction(msg, "❤️")
                                      },
                                      onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        targetReactionMessage = if (targetReactionMessage?.id == msg.id) null else msg
                                      }
                                    )
                              ) {
                                Row(
                                  verticalAlignment = Alignment.CenterVertically,
                                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                                  modifier = Modifier.padding(8.dp)
                                ) {
                                  AsyncImage(
                                    model = track.artworkUrl.ifBlank { null },
                                    contentDescription = track.title,
                                    placeholder = painterResource(R.drawable.img_playlist_cover),
                                    error = painterResource(R.drawable.img_playlist_cover),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp))
                                  )
                                  Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                      text = track.title,
                                      style = MaterialTheme.typography.labelMedium,
                                      fontWeight = FontWeight.Bold,
                                      maxLines = 1,
                                      overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                      text = track.artistName,
                                      style = MaterialTheme.typography.labelSmall,
                                      color = MaterialTheme.colorScheme.primary,
                                      maxLines = 1,
                                      overflow = TextOverflow.Ellipsis
                                    )
                                  }
                                  Box(
                                    contentAlignment = Alignment.Center,
                                    modifier =
                                      Modifier.size(32.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                  ) {
                                    Icon(
                                      Icons.Rounded.PlayArrow,
                                      contentDescription = "Dinle",
                                      tint = Color.White,
                                      modifier = Modifier.size(18.dp)
                                    )
                                  }
                                }
                              }
                            }
                            if (msg.text.isNotBlank() && !msg.isVoiceMessage && !msg.isStickerMessage && msg.text != "[Çıkartma]" && msg.text != "[Hikaye Yanıtı]") {
                              Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleTextColor
                              )
                            }
                          }
                          if (msg.reactions.isNotEmpty()) {
                            val groupedReactions = remember(msg.reactions) {
                              msg.reactions.values.groupingBy { it }.eachCount()
                            }
                            Row(
                              horizontalArrangement = Arrangement.spacedBy(4.dp),
                              verticalAlignment = Alignment.CenterVertically,
                              modifier = Modifier.padding(top = 2.dp).testTag("reactions_row_${msg.id}")
                            ) {
                              groupedReactions.forEach { (emoji, count) ->
                                val isMineReacted = msg.reactions[selfUid] == emoji
                                Surface(
                                  shape = CircleShape,
                                  color = if (isMineReacted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                  border = BorderStroke(1.dp, if (isMineReacted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                  modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onToggleReaction(msg, emoji) }
                                    .testTag("reaction_pill_${msg.id}_$emoji")
                                ) {
                                  Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                  ) {
                                    Text(text = emoji, fontSize = 13.sp)
                                    if (count > 1) {
                                      Text(
                                        text = "$count",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isMineReacted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                      )
                                    }
                                  }
                                }
                              }
                            }
                          }
                          val failedReason = if (isMine) failedMessageErrors[msg.id] else null
                          val isFailedSend = isMine && !failedReason.isNullOrBlank()
                          val isLocalDraft = isMine && (currentUserId.isNullOrBlank() || msg.senderId == "local")
                          val isPendingSend = isMine && !isFailedSend && !isLocalDraft && msg.id in pendingSendingMessageIds
                          Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                          ) {
                            Text(
                              text = formatRelativeTimeTr(msg.createdAt),
                              style = MaterialTheme.typography.labelSmall,
                              color = bubbleMetaColor
                            )
                            if (isMine) {
                              val receiptIcon =
                                when {
                                  isLocalDraft -> Icons.Rounded.CloudOff
                                  isFailedSend -> Icons.Rounded.ErrorOutline
                                  isPendingSend -> Icons.Rounded.Schedule
                                  isSeenByPeer -> Icons.Rounded.DoneAll
                                  else -> Icons.Rounded.Check
                                }
                              val receiptDesc =
                                when {
                                  isLocalDraft -> "Taslak"
                                  isFailedSend -> "Gönderilemedi"
                                  isPendingSend -> "Bekliyor"
                                  isSeenByPeer -> "Okundu"
                                  else -> "İletildi"
                                }
                              val receiptTag =
                                when {
                                  isLocalDraft -> "msg_read_receipt_draft_${msg.id}"
                                  isFailedSend -> "msg_read_receipt_failed_${msg.id}"
                                  isPendingSend -> "msg_read_receipt_sending_${msg.id}"
                                  isSeenByPeer -> "msg_read_receipt_seen_${msg.id}"
                                  else -> "msg_read_receipt_sent_${msg.id}"
                                }
                              val receiptTint =
                                when {
                                  isLocalDraft || isFailedSend -> MaterialTheme.colorScheme.error
                                  isSeenByPeer ->
                                    if (myGradient != null) Color.White else MaterialTheme.colorScheme.secondary
                                  else -> bubbleMetaColor
                                }
                              Icon(
                                imageVector = receiptIcon,
                                contentDescription = receiptDesc,
                                tint = receiptTint,
                                modifier = Modifier.size(15.dp).testTag(receiptTag)
                              )
                            }
                          }
                          if (isFailedSend && !isLocalDraft) {
                            Surface(
                              color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                              shape = RoundedCornerShape(10.dp),
                              border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                              modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onRetryFailedMessage(msg.id) }
                                .testTag("retry_failed_msg_${msg.id}")
                            ) {
                              Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                              ) {
                                Icon(
                                  imageVector = Icons.Rounded.Refresh,
                                  contentDescription = "Tekrar gönder",
                                  tint = MaterialTheme.colorScheme.error,
                                  modifier = Modifier.size(15.dp)
                                )
                                Text(
                                  text = "Gönderilemedi • Tekrar Gönder",
                                  style = MaterialTheme.typography.labelSmall,
                                  fontWeight = FontWeight.SemiBold,
                                  color = MaterialTheme.colorScheme.onErrorContainer
                                )
                              }
                            }
                          }
                        }
                        }
                        if (targetReactionMessage?.id == msg.id) {
                          Popup(
                            alignment = if (isMine) Alignment.TopEnd else Alignment.TopStart,
                            offset = IntOffset(0, with(localDensity) { (-66).dp.roundToPx() }),
                            onDismissRequest = { targetReactionMessage = null },
                            properties = PopupProperties(focusable = true, clippingEnabled = true)
                          ) {
                            MessageReactionBar(
                              selectedEmoji = msg.reactions[selfUid],
                              onSelectEmoji = { emoji ->
                                onToggleReaction(msg, emoji)
                                targetReactionMessage = null
                              },
                              onDeleteClick = {
                                targetReactionMessage = null
                                pendingDeleteMessage = msg
                              },
                              onDismiss = { targetReactionMessage = null }
                            )
                          }
                        }
                      }
                    }
                    }
                  }
                }
              }
            }
          }
        }

        AnimatedVisibility(visible = !isBlockedByPeer && showTrackPicker && trackOptions.isNotEmpty() && !blockedByPrivacy) {
          val uniqueDmTrackOptions =
            trackOptions.distinctBy { it.trackId.ifBlank { "${it.title}_${it.artistName}" } }
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(uniqueDmTrackOptions, key = { "dm_track_${it.trackId.ifBlank { "${it.title}_${it.artistName}" }}" }) { tr ->
              StudioInteractiveChip(
                label = "${tr.title} • ${tr.artistName}",
                selected = attachedTrack?.trackId == tr.trackId,
                leadingIcon = Icons.Rounded.MusicNote,
                onClick = {
                  attachedTrack = if (attachedTrack?.trackId == tr.trackId) null else tr
                  showTrackPicker = false
                }
              )
            }
          }
        }

        if (!isBlockedByPeer) {
          attachedTrack?.let { tr ->
            Surface(
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Text(
                  text = "♪ ${tr.title} — ${tr.artistName}",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f)
                )
                StudioCircleIconButton(
                  icon = Icons.Rounded.Close,
                  contentDescription = "Parçayı kaldır",
                  onClick = { attachedTrack = null },
                  size = 36.dp
                )
              }
            }
          }
        }

        if (isBlockedByPeer) {
          Surface(
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
            shape = RoundedCornerShape(18.dp),
            modifier =
              Modifier.fillMaxWidth()
                .padding(bottom = 8.dp)
                .border(
                  width = 1.dp,
                  color = MaterialTheme.colorScheme.error.copy(alpha = 0.42f),
                  shape = RoundedCornerShape(18.dp)
                )
                .testTag("chat_blocked_by_peer_panel")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier =
                  Modifier.size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.18f))
              ) {
                Icon(
                  imageVector = Icons.Rounded.Block,
                  contentDescription = "Engellendiniz",
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(22.dp)
                )
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                  text = "Bu kişi tarafından engellendiniz",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.error
                )
                Text(
                  text = "Bu kullanıcı sizi engellediği için mesaj, sesli mesaj veya şarkı gönderemezsiniz.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        } else if (isRecordingVoice) {
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("voice_recording_bar")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
              Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.error)
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Ses Kaydediliyor • ${VoiceMessageAudioHelper.formatDurationMmSs(recordingElapsedMs)} / 0:30",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.error
                )
                Text(
                  text = "Bitirmek ve önizlemek için Durdur'a dokun",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              StudioCircleIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Kaydı iptal et",
                onClick = {
                  isRecordingVoice = false
                  VoiceMessageAudioHelper.discardActiveRecording()
                },
                size = 48.dp,
                modifier = Modifier.testTag("voice_record_cancel_btn")
              )
              StudioCircleIconButton(
                icon = Icons.Rounded.Stop,
                contentDescription = "Kaydı durdur ve önizle",
                highlighted = true,
                tint = MaterialTheme.colorScheme.error,
                onClick = {
                  val elapsed = recordingElapsedMs
                  isRecordingVoice = false
                  scope.launch {
                    VoiceMessageAudioHelper.stopRecordingAndEncode(elapsed)
                      .onSuccess { clip -> recordedPreviewClip = clip }
                      .onFailure { err -> onNotifyMessage(err.localizedMessage ?: "Ses kaydı alınamadı.") }
                  }
                },
                size = 48.dp,
                modifier = Modifier.testTag("voice_record_stop_btn")
              )
            }
          }
        } else {
          val previewClip = recordedPreviewClip
          if (previewClip != null) {
          val clip = previewClip
          val previewKey = "preview_${clip.filePath}"
          val isPlayingPreview = playingVoiceKey == previewKey
          Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp).testTag("voice_preview_bar")
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
              StudioCircleIconButton(
                icon = if (isPlayingPreview) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlayingPreview) "Önizlemeyi durdur" else "Ses kaydını dinle",
                highlighted = true,
                onClick = {
                  if (isPlayingPreview) {
                    VoiceMessageAudioHelper.stopPlayback()
                    playingVoiceKey = null
                  } else {
                    playingVoiceKey = previewKey
                    VoiceMessageAudioHelper.playVoiceClip(
                      context = context,
                      key = previewKey,
                      filePath = clip.filePath,
                      audioBase64 = clip.base64,
                      onCompleted = {
                        if (playingVoiceKey == previewKey) playingVoiceKey = null
                      },
                      onError = { err ->
                        if (playingVoiceKey == previewKey) playingVoiceKey = null
                        onNotifyMessage(err)
                      }
                    )
                  }
                },
                size = 48.dp,
                modifier = Modifier.testTag("voice_preview_play_btn")
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Sesli Mesaj Önizleme",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = VoiceMessageAudioHelper.formatDurationMmSs(clip.durationMs),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary
                )
              }
              StudioCircleIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = "Ses kaydını sil",
                tint = MaterialTheme.colorScheme.error,
                onClick = {
                  VoiceMessageAudioHelper.stopPlayback()
                  playingVoiceKey = null
                  VoiceMessageAudioHelper.discardActiveRecording(clip.filePath)
                  recordedPreviewClip = null
                },
                size = 48.dp,
                modifier = Modifier.testTag("voice_preview_discard_btn")
              )
              StudioCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.Send,
                contentDescription = if (blockedByPrivacy) "Sesli Mesaj İsteği Gönder" else "Sesli Mesajı Gönder",
                highlighted = !hasPendingMessageRequest,
                onClick = {
                  if (hasPendingMessageRequest) return@StudioCircleIconButton
                  VoiceMessageAudioHelper.stopPlayback()
                  playingVoiceKey = null
                  if (blockedByPrivacy) {
                    onSendVoiceMessageRequest(clip.base64, clip.durationMs)
                  } else {
                    onSendVoiceMessage(clip.base64, clip.durationMs)
                  }
                  VoiceMessageAudioHelper.discardActiveRecording(clip.filePath)
                  recordedPreviewClip = null
                },
                size = 48.dp,
                modifier = Modifier.testTag("voice_preview_send_btn")
              )
            }
          }
          } else {
          Surface(
            color =
              if (hasRichBackdrop) MaterialTheme.colorScheme.surface.copy(alpha = 0.84f)
              else Color.Transparent,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .padding(
                    horizontal = if (hasRichBackdrop) 6.dp else 0.dp,
                    vertical = if (hasRichBackdrop) 6.dp else 4.dp
                  )
            ) {
              if (!blockedByPrivacy) {
                StudioCircleIconButton(
                  icon = Icons.Rounded.MusicNote,
                  contentDescription = "Şarkı ekle",
                  highlighted = attachedTrack != null || showTrackPicker,
                  onClick = { showTrackPicker = !showTrackPicker },
                  size = 48.dp,
                  modifier = Modifier.testTag("direct_chat_attach_track_btn")
                )
              }
              if (!blockedByPrivacy) {
                StudioCircleIconButton(
                  icon = Icons.Default.Mood,
                  contentDescription = "Çıkartma ve Emoji",
                  highlighted = showStickerDrawer,
                  onClick = { showStickerDrawer = !showStickerDrawer },
                  size = 48.dp,
                  modifier = Modifier.testTag("direct_chat_sticker_drawer_btn")
                )
              }
              StudioCircleIconButton(
                icon = Icons.Rounded.Mic,
                contentDescription = "Sesli mesaj kaydet (maks 30 sn)",
                highlighted = false,
                onClick = {
                  if (blockedByPrivacy && hasPendingMessageRequest) {
                    onNotifyMessage("Bu kullanıcıya zaten bekleyen bir mesaj isteğin var.")
                    return@StudioCircleIconButton
                  }
                  val granted =
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                      PackageManager.PERMISSION_GRANTED
                  if (granted) {
                    beginVoiceRecording()
                  } else {
                    recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                },
                size = 48.dp,
                modifier = Modifier.testTag("direct_chat_voice_record_btn")
              )
              val triggerSend = {
                if (blockedByPrivacy) {
                  if (!hasPendingMessageRequest && messageInput.isNotBlank()) {
                    onSendMessageRequest(messageInput.trim())
                    messageInput = ""
                  }
                } else if (messageInput.isNotBlank() || attachedTrack != null) {
                  onSendMessage(messageInput, attachedTrack)
                  messageInput = ""
                  attachedTrack = null
                  showTrackPicker = false
                }
              }
              OutlinedTextField(
                value = messageInput,
                onValueChange = { if (it.length <= 600) messageInput = it },
                enabled = !(blockedByPrivacy && hasPendingMessageRequest),
                placeholder = {
                  Text(
                    when {
                      blockedByPrivacy && hasPendingMessageRequest -> "Mesaj isteği bekleniyor..."
                      blockedByPrivacy -> "Mesaj isteği yaz..."
                      else -> "Mesaj yaz veya şarkı ekle..."
                    }
                  )
                },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { triggerSend() }),
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                ),
                modifier = Modifier.weight(1f).testTag("direct_chat_input")
              )
              StudioCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.Send,
                contentDescription = if (blockedByPrivacy) "Mesaj İsteği Gönder" else "Gönder",
                highlighted =
                  !(blockedByPrivacy && hasPendingMessageRequest) &&
                    (messageInput.isNotBlank() || (!blockedByPrivacy && attachedTrack != null)),
                onClick = triggerSend,
                size = 48.dp,
                modifier = Modifier.testTag("direct_chat_send_btn")
              )
            }
          }
          AnimatedVisibility(visible = showStickerDrawer && !blockedByPrivacy) {
            ChatStickerAndEmojiDrawer(
              onSendSticker = { stickerId ->
                onSendSticker(stickerId)
                showStickerDrawer = false
              },
              onInsertEmoji = { emoji ->
                messageInput += emoji
              },
              onDismiss = { showStickerDrawer = false }
            )
          }
          }
        }
      }
    }
  }

  if (embeddedInWindow) {
    BackHandler(onBack = onDismiss)
    Surface(
      color = MaterialTheme.colorScheme.surface,
      shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
      tonalElevation = 2.dp,
      modifier =
        Modifier.fillMaxSize()
          .border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
          )
          .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
          .testTag("direct_chat_sheet")
    ) {
      chatBody()
    }
  } else {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
      containerColor = MaterialTheme.colorScheme.surface,
      modifier = Modifier.testTag("direct_chat_sheet")
    ) {
      chatBody()
    }
  }

  if (showChatSettingsSheet) {
    ChatSettingsModalSheet(
      peerName = peer.displayName.ifBlank { "Vizyon Dinleyicisi" },
      appearance = appearance,
      onDismiss = { showChatSettingsSheet = false },
      onSelectChatBackground = onSelectChatBackground,
      onSelectChatBubbleStyle = onSelectChatBubbleStyle,
      onPickChatWallpaper = onPickChatWallpaper,
      onResetChatWallpaper = onResetChatWallpaper,
      onReportUser = {
        showChatSettingsSheet = false
        onReportUser()
      },
      onBlockUser = {
        showChatSettingsSheet = false
        onBlockUser()
      },
      onDeleteChatThread = {
        showChatSettingsSheet = false
        pendingDeleteThreadConfirm = true
      }
    )
  }

  if (pendingDeleteThreadConfirm) {
    ConfirmDeleteChatDialog(
      peerName = peer.displayName.ifBlank { "Vizyon Dinleyicisi" },
      onDismiss = { pendingDeleteThreadConfirm = false },
      onConfirm = {
        pendingDeleteThreadConfirm = false
        onDeleteChatThread()
      }
    )
  }

  pendingDeleteMessage?.let { msg ->
    val isMine = msg.senderId == selfUid
    val canDeleteForEveryone = isMine && !msg.hasTombstone
    val preview =
      when {
        msg.hasTombstone -> "Bu mesaj"
        msg.isVoiceMessage -> "Sesli mesaj (${VoiceMessageAudioHelper.formatDurationMmSs(msg.audioDurationMs)})"
        msg.text.isNotBlank() -> msg.text
        msg.trackTitle.isNotBlank() -> "♪ ${msg.trackTitle}"
        else -> "Bu mesaj"
      }
    AlertDialog(
      onDismissRequest = { pendingDeleteMessage = null },
      title = {
        Text(
          text = if (canDeleteForEveryone) "Mesajı Sil" else "Mesajı Benden Sil",
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text =
              if (canDeleteForEveryone) {
                "“$preview” mesajını herkes için silebilir (tüm katılımcılarda “Bu mesaj herkes için silindi” etiketi kalır) veya yalnızca kendinden kaldırabilirsin."
              } else {
                "“$preview” mesajı sadece senin cihazından silinecektir. Karşı tarafın sohbetinde kalmaya devam eder."
              },
            style = MaterialTheme.typography.bodySmall
          )
          if (canDeleteForEveryone) {
            Button(
              onClick = {
                val target = msg
                pendingDeleteMessage = null
                onDeleteMessageForEveryone(target)
              },
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
              modifier = Modifier.fillMaxWidth().testTag("confirm_delete_message_everyone_btn")
            ) {
              Text("Herkesten Sil", color = Color.White, fontWeight = FontWeight.Bold)
            }
            StudioGlassButton(
              text = "Benden Sil",
              icon = Icons.Rounded.DeleteOutline,
              onClick = {
                val target = msg
                pendingDeleteMessage = null
                onDeleteMessage(target)
              },
              modifier = Modifier.fillMaxWidth().testTag("confirm_delete_message_btn")
            )
          }
        }
      },
      confirmButton = {
        if (!canDeleteForEveryone) {
          Button(
            onClick = {
              val target = msg
              pendingDeleteMessage = null
              onDeleteMessage(target)
            },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.testTag("confirm_delete_message_btn")
          ) {
            Text("Benden Sil", color = Color.White, fontWeight = FontWeight.Bold)
          }
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeleteMessage = null }) {
          Text("Vazgeç")
        }
      },
      modifier = Modifier.testTag("confirm_delete_message_dialog")
    )
  }
}

@Composable
fun ChatThemeCustomizationSection(
  peerName: String,
  appearance: AppAppearanceConfig,
  onSelectChatBackground: (ChatBackgroundTheme) -> Unit,
  onSelectChatBubbleStyle: (ChatBubbleStyle) -> Unit,
  onPickChatWallpaper: (Uri) -> Unit,
  onResetChatWallpaper: () -> Unit,
  tagPrefix: String = ""
) {
  val wallpaperPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onPickChatWallpaper(uri)
    }

  var selectedCategory by remember { mutableStateOf(ChatWallpaperCategory.ALL) }
  val filteredPresets = remember(selectedCategory) {
    if (selectedCategory == ChatWallpaperCategory.ALL) {
      STUDIO_CHAT_WALLPAPER_PRESETS
    } else {
      STUDIO_CHAT_WALLPAPER_PRESETS.filter { it.category == selectedCategory }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
    ChatWallpaperLivePreviewCard(
      peerName = peerName,
      appearance = appearance,
      previewTestTag = "${tagPrefix}chat_settings_live_preview"
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text("Sohbet Arka Planı", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Text(
          text = "${STUDIO_CHAT_WALLPAPER_PRESETS.size} Seçkin Tasarım",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold
        )
      }

      // Category filter strip
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}chat_bg_categories_row")
      ) {
        items(ChatWallpaperCategory.entries, key = { it.name }) { cat ->
          val isCatSelected = selectedCategory == cat
          val count =
            if (cat == ChatWallpaperCategory.ALL) STUDIO_CHAT_WALLPAPER_PRESETS.size
            else STUDIO_CHAT_WALLPAPER_PRESETS.count { it.category == cat }
          Surface(
            color =
              if (isCatSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
            shape = RoundedCornerShape(999.dp),
            border =
              BorderStroke(
                width = if (isCatSelected) 1.4.dp else 0.8.dp,
                color =
                  if (isCatSelected) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)
              ),
            modifier =
              Modifier.defaultMinSize(minHeight = 36.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable { selectedCategory = cat }
                .testTag("${tagPrefix}chat_bg_category_${cat.name}")
          ) {
            Text(
              text = "${cat.label} ($count)",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Medium,
              color = if (isCatSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
          }
        }
      }

      // 2-column modern preset grid (safe inside scrollable modal sheets and LazyColumn)
      Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("${tagPrefix}chat_bg_themes_row")
      ) {
        filteredPresets.chunked(2).forEach { rowPresets ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            rowPresets.forEach { bg ->
              val selected = appearance.chatBackgroundTheme == bg
              val miniPalette =
                resolveAdaptiveBubbleColors(
                  style = appearance.chatBubbleStyle,
                  bgTheme = bg,
                  hasCustomWallpaper = false,
                  colorScheme = MaterialTheme.colorScheme
                )
              Surface(
                color =
                  if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.44f),
                shape = RoundedCornerShape(18.dp),
                modifier =
                  Modifier.weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                      width = if (selected) 2.dp else 0.8.dp,
                      color =
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f),
                      shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelectChatBackground(bg) }
                    .testTag("${tagPrefix}chat_bg_theme_${bg.name}")
              ) {
                Column(
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.padding(9.dp)
                ) {
                  Box(
                    modifier =
                      Modifier.fillMaxWidth()
                        .height(82.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .border(
                          width = 0.8.dp,
                          color = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f),
                          shape = RoundedCornerShape(13.dp)
                        )
                  ) {
                    ChatWallpaperBackground(
                      bgTheme = bg,
                      isPreviewMini = true,
                      modifier = Modifier.matchParentSize()
                    )
                    Column(
                      verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                      modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp, vertical = 8.dp)
                    ) {
                      Box(
                        modifier =
                          Modifier.fillMaxWidth(0.62f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomEnd = 7.dp, bottomStart = 2.dp))
                            .background(miniPalette.peerContainer)
                            .border(0.6.dp, miniPalette.peerBorder, RoundedCornerShape(7.dp))
                      )
                      Box(
                        modifier =
                          Modifier.align(Alignment.End)
                            .fillMaxWidth(0.68f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 7.dp, bottomEnd = 2.dp))
                            .then(
                              if (miniPalette.myGradientBrush != null) {
                                Modifier.background(miniPalette.myGradientBrush)
                              } else {
                                Modifier.background(miniPalette.myContainer)
                              }
                            )
                            .border(0.6.dp, miniPalette.myBorder, RoundedCornerShape(7.dp))
                      )
                    }
                    if (selected) {
                      Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                          Modifier.align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.Check,
                          contentDescription = "Seçili",
                          tint = Color.White,
                          modifier = Modifier.size(13.dp)
                        )
                      }
                    }
                  }
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Box(
                      modifier =
                        Modifier.size(9.dp)
                          .clip(CircleShape)
                          .background(Color(bg.accentColorHex))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = bg.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = bg.subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }
                }
              }
            }
            if (rowPresets.size == 1) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        StudioGlassButton(
          text = "Galeriden Fotoğraf Seç",
          icon = Icons.Rounded.PhotoLibrary,
          onClick = {
            wallpaperPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          tintColor = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f).testTag("${tagPrefix}chat_pick_wallpaper_btn")
        )
        if (
          appearance.chatBackgroundTheme != ChatBackgroundTheme.STUDIO_DEFAULT ||
          appearance.customChatWallpaperPath.isNotBlank()
        ) {
          StudioGlassButton(
            text = "Sıfırla",
            icon = Icons.Rounded.Refresh,
            onClick = onResetChatWallpaper,
            modifier = Modifier.testTag("${tagPrefix}chat_reset_wallpaper_btn")
          )
        }
      }
    }

    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text("Mesaj Balonları", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      }
      ChatBubbleStyle.entries.chunked(2).forEach { rowStyles ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          rowStyles.forEach { style ->
            val selected = appearance.chatBubbleStyle == style
            val previewPalette =
              resolveAdaptiveBubbleColors(
                style = style,
                bgTheme = appearance.chatBackgroundTheme,
                hasCustomWallpaper = appearance.chatBackgroundTheme == ChatBackgroundTheme.CUSTOM_PHOTO,
                colorScheme = MaterialTheme.colorScheme
              )
            Surface(
              color =
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
              shape = RoundedCornerShape(16.dp),
              modifier =
                Modifier.weight(1f)
                  .defaultMinSize(minHeight = 56.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .border(
                    width = if (selected) 1.5.dp else 0.8.dp,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(16.dp)
                  )
                  .clickable { onSelectChatBubbleStyle(style) }
                  .testTag("${tagPrefix}chat_bubble_style_${style.name}")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(10.dp)
              ) {
                Box(
                  modifier =
                    Modifier.size(22.dp)
                      .clip(RoundedCornerShape(7.dp))
                      .then(
                        if (previewPalette.myGradientBrush != null) {
                          Modifier.background(previewPalette.myGradientBrush)
                        } else {
                          Modifier.background(previewPalette.myContainer)
                        }
                      )
                      .border(1.2.dp, previewPalette.myBorder, RoundedCornerShape(7.dp))
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = style.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                  Text(
                    text = style.description,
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
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatSettingsModalSheet(
  peerName: String,
  appearance: AppAppearanceConfig,
  onDismiss: () -> Unit,
  onSelectChatBackground: (ChatBackgroundTheme) -> Unit,
  onSelectChatBubbleStyle: (ChatBubbleStyle) -> Unit,
  onPickChatWallpaper: (Uri) -> Unit,
  onResetChatWallpaper: () -> Unit,
  onReportUser: () -> Unit,
  onBlockUser: () -> Unit,
  onDeleteChatThread: () -> Unit
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("chat_settings_sheet")
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .navigationBarsPadding()
          .padding(horizontal = 18.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Sohbet Ayarları",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = "$peerName ile sohbet görünümü ve güvenliği",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        StudioCircleIconButton(
          icon = Icons.Rounded.Close,
          contentDescription = "Ayarları kapat",
          onClick = onDismiss,
          size = 48.dp,
          modifier = Modifier.testTag("close_chat_settings_btn")
        )
      }

      ChatThemeCustomizationSection(
        peerName = peerName,
        appearance = appearance,
        onSelectChatBackground = onSelectChatBackground,
        onSelectChatBubbleStyle = onSelectChatBubbleStyle,
        onPickChatWallpaper = onPickChatWallpaper,
        onResetChatWallpaper = onResetChatWallpaper,
        tagPrefix = ""
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

      // 3. Safety & Thread Management Actions (Report, Block, Delete)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Güvenlik & Yönetim", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        StudioGlassButton(
          text = "Kullanıcıyı Şikayet Et",
          icon = Icons.Rounded.Flag,
          tintColor = MaterialTheme.colorScheme.secondary,
          onClick = onReportUser,
          modifier = Modifier.fillMaxWidth().testTag("chat_report_user_btn")
        )
        StudioGlassButton(
          text = "Kullanıcıyı Engelle",
          icon = Icons.Rounded.Block,
          tintColor = MaterialTheme.colorScheme.error,
          onClick = onBlockUser,
          modifier = Modifier.fillMaxWidth().testTag("chat_block_user_btn")
        )
        StudioGlassButton(
          text = "Sohbeti Sil",
          icon = Icons.Rounded.DeleteOutline,
          tintColor = MaterialTheme.colorScheme.error,
          onClick = onDeleteChatThread,
          modifier = Modifier.fillMaxWidth().testTag("delete_active_chat_btn")
        )
      }
      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowConnectionsModalSheet(
  title: String,
  followersState: UiState<List<FollowConnection>>,
  followingState: UiState<List<FollowConnection>>,
  currentUserId: String?,
  myFollowingIds: Set<String>,
  onDismiss: () -> Unit,
  onOpenProfileById: (String) -> Unit,
  onOpenChatById: (String) -> Unit,
  blockedUsers: List<BlockedUser> = emptyList(),
  isOwnCommunity: Boolean = false,
  initialTab: Int = 0,
  onRemoveFollower: (targetUserId: String, displayName: String) -> Unit = { _, _ -> },
  onUnfollowUser: (targetUserId: String, displayName: String) -> Unit = { _, _ -> },
  onUnblockUser: (String) -> Unit = {},
  onRetry: () -> Unit = {}
) {
  var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, if (isOwnCommunity) 2 else 1)) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val followersList = (followersState as? UiState.Success)?.data.orEmpty()
  val followingList = (followingState as? UiState.Success)?.data.orEmpty()
  val tabs =
    remember(followersList.size, followingList.size, blockedUsers.size, isOwnCommunity) {
      if (isOwnCommunity) {
        listOf(
          0 to "Takipçiler (${followersList.size})",
          1 to "Takip (${followingList.size})",
          2 to "Engellenen (${blockedUsers.size})"
        )
      } else {
        listOf(
          0 to "Takipçiler (${followersList.size})",
          1 to "Takip Edilenler (${followingList.size})"
        )
      }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("follow_connections_sheet")
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 380.dp, max = 560.dp)
          .padding(horizontal = 18.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Text(
          text = title.ifBlank { "Topluluk Listesi" },
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f)
        )
        StudioCircleIconButton(
          icon = Icons.Rounded.Close,
          contentDescription = "Kapat",
          onClick = onDismiss,
          size = 48.dp,
          modifier = Modifier.testTag("close_follow_connections_btn")
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        tabs.forEach { (idx, label) ->
          val selected = selectedTab == idx
          val isBlockedTab = idx == 2
          val activePillColor =
            if (isBlockedTab && selected) MaterialTheme.colorScheme.error
            else if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
          Surface(
            color = activePillColor,
            shape = RoundedCornerShape(999.dp),
            modifier =
              Modifier.weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable { selectedTab = idx }
                .testTag("follow_modal_tab_$idx")
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
              )
            }
          }
        }
      }

      if (isOwnCommunity && selectedTab == 2) {
        if (blockedUsers.isEmpty()) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(28.dp)) {
            Text(
              text = "Engellediğin bir kullanıcı bulunmuyor.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        } else {
          val uniqueBlockedUsers = remember(blockedUsers) {
            blockedUsers.distinctBy { it.blockedUserId.ifBlank { it.id }.ifBlank { it.hashCode().toString() } }
          }
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("community_blocked_users_list")
          ) {
            items(uniqueBlockedUsers, key = { "blocked_${it.blockedUserId.ifBlank { it.id }.ifBlank { it.hashCode() }}" }) { blocked ->
              val targetUid = blocked.blockedUserId.ifBlank { blocked.id }
              GlassStudioCard(
                cornerRadius = 18.dp,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.padding(12.dp)
                ) {
                  StudioAvatar(
                    photoUrlOrPath = blocked.photoUrl,
                    contentDescription = blocked.displayName,
                    size = 44.dp
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = blocked.displayName.ifBlank { "Kullanıcı" },
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = blocked.handle.ifBlank { "@vizyon" },
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.error,
                      maxLines = 1
                    )
                  }
                  StudioGlassButton(
                    text = "Engeli Kaldır",
                    onClick = { onUnblockUser(targetUid) },
                    modifier = Modifier.testTag("community_unblock_btn_$targetUid")
                  )
                }
              }
            }
          }
        }
      } else {
        val activeState = if (selectedTab == 0) followersState else followingState
        val activeList = if (selectedTab == 0) followersList else followingList
        when (activeState) {
          is UiState.Loading -> {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(28.dp)) {
              CircularProgressIndicator(modifier = Modifier.size(28.dp))
            }
          }
          is UiState.Error -> {
            StudioRetryStatusCard(
              message = activeState.message,
              onRetry = onRetry,
              testTagPrefix = "follow_connections_retry"
            )
          }
          is UiState.Success -> {
            if (activeList.isEmpty()) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(28.dp)) {
                Text(
                  text = if (selectedTab == 0) "Henüz takipçi yok." else "Henüz takip edilen kullanıcı yok.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            } else {
              val uniqueConnections = remember(activeList) {
                activeList.distinctBy { "${it.id}_${it.targetUserId}" }
              }
              LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                items(uniqueConnections, key = { "${selectedTab}_${it.id}_${it.targetUserId}" }) { conn ->
                  val targetUid = conn.targetUserId.ifBlank { conn.id }
                  val isSelf = targetUid == currentUserId
                  val displayLabel = conn.displayName.ifBlank { "Vizyon Dinleyicisi" }
                  GlassStudioCard(
                    cornerRadius = 18.dp,
                    onClick = { onOpenProfileById(targetUid) },
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      modifier = Modifier.padding(12.dp)
                    ) {
                      StudioAvatar(
                        photoUrlOrPath = conn.photoUrl,
                        contentDescription = displayLabel,
                        size = 44.dp
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = displayLabel,
                          style = MaterialTheme.typography.titleSmall,
                          fontWeight = FontWeight.Bold,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                        Text(
                          text =
                            if (targetUid in myFollowingIds) "${conn.handle.ifBlank { "@vizyon" }} • Takip ediliyor"
                            else conn.handle.ifBlank { "@vizyon" },
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.primary,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                      if (!isSelf) {
                        if (isOwnCommunity && selectedTab == 0) {
                          StudioGlassButton(
                            text = "Takipten Çıkart",
                            tintColor = MaterialTheme.colorScheme.error,
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.48f),
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            onClick = { onRemoveFollower(targetUid, displayLabel) },
                            modifier = Modifier.testTag("remove_follower_btn_$targetUid")
                          )
                        } else if (isOwnCommunity && selectedTab == 1) {
                          StudioGlassButton(
                            text = "Takibi Bırak",
                            tintColor = MaterialTheme.colorScheme.primary,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            onClick = { onUnfollowUser(targetUid, displayLabel) },
                            modifier = Modifier.testTag("unfollow_connection_btn_$targetUid")
                          )
                        }
                        StudioCircleIconButton(
                          icon = Icons.Rounded.ChatBubbleOutline,
                          contentDescription = "Mesaj gönder",
                          onClick = { onOpenChatById(targetUid) },
                          size = 48.dp,
                          tint = MaterialTheme.colorScheme.secondary
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
