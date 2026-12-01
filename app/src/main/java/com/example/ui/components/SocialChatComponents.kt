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
import androidx.compose.ui.unit.sp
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.audio.VoiceMessageAudioHelper
import com.example.model.AppAppearanceConfig
import com.example.model.BlockedUser
import com.example.model.ChatBackgroundTheme
import com.example.model.ChatBubbleStyle
import com.example.model.ChatPrivacy
import com.example.model.DirectChatMessage
import com.example.model.DirectChatThread
import com.example.model.FollowConnection
import com.example.model.MusicTrack
import com.example.model.PublicProfile
import com.example.model.UiState
import com.example.model.formatRelativeTimeTr
import com.example.util.DevicePerfHelper
import java.io.File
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
  onReportUser: (PublicProfile) -> Unit = {}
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
        Text(
          text = chatsState.message,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall
        )
      }
      is UiState.Success -> {
        val threads = chatsState.data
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

    GlassStudioCard(
      highlighted = thread.lastSenderId.isNotBlank() && thread.lastSenderId != selfUid,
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
            Text(
              text = formatRelativeTimeTr(thread.updatedAt),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary
            )
          }
          Text(
            text =
              if (thread.lastTrackTitle.isNotBlank()) "♪ ${thread.lastTrackTitle} • ${thread.lastMessageText}"
              else thread.lastMessageText.ifBlank { "Sohbeti aç" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
  val hasRichBackdrop = hasCustomWallpaper || bgTheme != ChatBackgroundTheme.STUDIO_DEFAULT
  val backdropIsDark = if (hasRichBackdrop) bgTheme.isDarkBackdrop else isDarkSurface
  val themeAccent =
    if (bgTheme != ChatBackgroundTheme.STUDIO_DEFAULT && !hasCustomWallpaper) {
      Color(bgTheme.accentColorHex)
    } else {
      colorScheme.primary
    }

  return when (style) {
    ChatBubbleStyle.ADAPTIVE_GLASS -> {
      if (backdropIsDark) {
        AdaptiveBubblePalette(
          myContainer = themeAccent.copy(alpha = if (hasCustomWallpaper) 0.48f else 0.34f),
          myGradientBrush = null,
          myBorder = themeAccent.copy(alpha = 0.68f),
          myTextColor = Color(0xFFF7FAFF),
          myMetaColor = Color.White.copy(alpha = 0.78f),
          peerContainer = Color(0xFF0E172B).copy(alpha = if (hasCustomWallpaper) 0.86f else 0.76f),
          peerBorder = Color.White.copy(alpha = 0.18f),
          peerTextColor = Color(0xFFF3F7FF),
          peerMetaColor = Color(0xFFB4C4DC)
        )
      } else {
        AdaptiveBubblePalette(
          myContainer = colorScheme.primary.copy(alpha = 0.18f),
          myGradientBrush = null,
          myBorder = colorScheme.primary.copy(alpha = 0.46f),
          myTextColor = colorScheme.onSurface,
          myMetaColor = colorScheme.onSurfaceVariant,
          peerContainer = colorScheme.surfaceVariant.copy(alpha = 0.82f),
          peerBorder = colorScheme.outline.copy(alpha = 0.24f),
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
          myBorder = themeAccent.copy(alpha = 0.95f),
          myTextColor = Color(0xFFF8FAFF),
          myMetaColor = Color(0xFFC0D4F2),
          peerContainer = Color(0xFF0D1422).copy(alpha = 0.88f),
          peerBorder = colorScheme.secondary.copy(alpha = 0.70f),
          peerTextColor = Color(0xFFF1F6FF),
          peerMetaColor = Color(0xFFAEC0D8)
        )
      } else {
        AdaptiveBubblePalette(
          myContainer = colorScheme.surface.copy(alpha = 0.96f),
          myGradientBrush = null,
          myBorder = colorScheme.primary.copy(alpha = 0.90f),
          myTextColor = colorScheme.onSurface,
          myMetaColor = colorScheme.onSurfaceVariant,
          peerContainer = colorScheme.surfaceVariant.copy(alpha = 0.90f),
          peerBorder = colorScheme.secondary.copy(alpha = 0.60f),
          peerTextColor = colorScheme.onSurface,
          peerMetaColor = colorScheme.onSurfaceVariant
        )
      }
    }
    ChatBubbleStyle.SOFT_MATTE -> {
      if (backdropIsDark) {
        AdaptiveBubblePalette(
          myContainer = Color(0xFF1A2B4C).copy(alpha = 0.96f),
          myGradientBrush = null,
          myBorder = themeAccent.copy(alpha = 0.30f),
          myTextColor = Color(0xFFF5F8FF),
          myMetaColor = Color(0xFFBBD0EE),
          peerContainer = Color(0xFF161D2B).copy(alpha = 0.95f),
          peerBorder = Color.White.copy(alpha = 0.10f),
          peerTextColor = Color(0xFFF0F4FC),
          peerMetaColor = Color(0xFFA8B8D0)
        )
      } else {
        AdaptiveBubblePalette(
          myContainer = colorScheme.primaryContainer,
          myGradientBrush = null,
          myBorder = colorScheme.primary.copy(alpha = 0.25f),
          myTextColor = colorScheme.onPrimaryContainer,
          myMetaColor = colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
          peerContainer = colorScheme.surfaceVariant,
          peerBorder = colorScheme.outline.copy(alpha = 0.16f),
          peerTextColor = colorScheme.onSurfaceVariant,
          peerMetaColor = colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
        )
      }
    }
    ChatBubbleStyle.STUDIO_GRADIENT -> {
      AdaptiveBubblePalette(
        myContainer = themeAccent.copy(alpha = 0.88f),
        myGradientBrush =
          Brush.linearGradient(
            listOf(
              themeAccent.copy(alpha = 0.94f),
              colorScheme.secondary.copy(alpha = 0.86f)
            )
          ),
        myBorder = Color.White.copy(alpha = 0.30f),
        myTextColor = Color.White,
        myMetaColor = Color.White.copy(alpha = 0.84f),
        peerContainer =
          if (backdropIsDark) Color(0xFF111A2E).copy(alpha = 0.88f)
          else colorScheme.surfaceVariant.copy(alpha = 0.92f),
        peerBorder =
          if (backdropIsDark) Color.White.copy(alpha = 0.16f)
          else colorScheme.outline.copy(alpha = 0.22f),
        peerTextColor = if (backdropIsDark) Color(0xFFF4F7FF) else colorScheme.onSurface,
        peerMetaColor = if (backdropIsDark) Color(0xFFB4C3DC) else colorScheme.onSurfaceVariant
      )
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
  onOpenStory: (String) -> Unit = {}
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
      if (hasWallpaperPhoto) {
        AsyncImage(
          model = customWallpaperFile,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.matchParentSize()
        )
        Box(
          modifier =
            Modifier.matchParentSize()
              .background(Color(0xFF050914).copy(alpha = 0.56f))
        )
      } else if (appearance.chatBackgroundTheme != ChatBackgroundTheme.STUDIO_DEFAULT) {
        Box(
          modifier =
            Modifier.matchParentSize()
              .background(
                Brush.verticalGradient(
                  listOf(
                    Color(appearance.chatBackgroundTheme.startColorHex),
                    Color(appearance.chatBackgroundTheme.endColorHex),
                    Color(appearance.chatBackgroundTheme.accentColorHex).copy(alpha = 0.24f)
                  )
                )
              )
        )
      }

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

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          when (messagesState) {
            is UiState.Loading -> {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(32.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
              }
            }
            is UiState.Error -> {
              Text(
                text = messagesState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
              )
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

                    Row(
                      horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                      verticalAlignment = Alignment.Bottom,
                      modifier =
                        Modifier.fillMaxWidth()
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
                        StudioAvatar(
                          photoUrlOrPath = msg.senderAvatarUrl.ifBlank { peer.photoUrl },
                          contentDescription = msg.senderName,
                          size = 28.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                      } else {
                        IconButton(
                          onClick = { pendingDeleteMessage = msg },
                          modifier = Modifier.size(48.dp).testTag("delete_chat_msg_btn_${msg.id}")
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Mesajı sil",
                            tint =
                              if (hasRichBackdrop) Color.White.copy(alpha = 0.72f)
                              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp)
                          )
                        }
                      }
                      Surface(
                        color = bubbleContainerColor,
                        shape = bubbleShape,
                        modifier =
                          Modifier.widthIn(max = 268.dp)
                            .clip(bubbleShape)
                            .then(
                              if (isMine && myGradient != null) {
                                Modifier.background(brush = myGradient, shape = bubbleShape)
                              } else Modifier
                            )
                            .border(1.dp, bubbleBorderColor, bubbleShape)
                            .combinedClickable(
                              onClick = {},
                              onDoubleClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleReaction(msg, "❤️")
                              },
                              onLongClick = {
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
                                    .width(140.dp)
                                    .height(130.dp)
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
                                  .clickable {
                                    if (msg.storyId.isNotBlank()) onOpenStory(msg.storyId)
                                  }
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
                            if (track != null) {
                              Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                                shape = RoundedCornerShape(12.dp),
                                modifier =
                                  Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onPlayTrack(track) }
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
                              Icon(
                                imageVector = if (isSeenByPeer) Icons.Rounded.DoneAll else Icons.Rounded.Check,
                                contentDescription = if (isSeenByPeer) "Okundu" else "Gönderildi",
                                tint =
                                  if (isSeenByPeer) {
                                    if (myGradient != null) Color.White else MaterialTheme.colorScheme.secondary
                                  } else {
                                    bubbleMetaColor
                                  },
                                modifier =
                                  Modifier.size(15.dp)
                                    .testTag(
                                      if (isSeenByPeer) "msg_read_receipt_seen_${msg.id}"
                                      else "msg_read_receipt_sent_${msg.id}"
                                    )
                              )
                            }
                          }
                        }
                      }
                      if (targetReactionMessage?.id == msg.id) {
                        MessageReactionBar(
                          onSelectEmoji = { emoji ->
                            onToggleReaction(msg, emoji)
                            targetReactionMessage = null
                          },
                          onDismiss = { targetReactionMessage = null },
                          modifier = Modifier.padding(horizontal = 6.dp)
                        )
                      }
                      if (!isMine) {
                        IconButton(
                          onClick = { pendingDeleteMessage = msg },
                          modifier = Modifier.size(48.dp).testTag("delete_chat_msg_btn_${msg.id}")
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Mesajı sil",
                            tint =
                              if (hasRichBackdrop) Color.White.copy(alpha = 0.72f)
                              else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(18.dp)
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

        AnimatedVisibility(visible = !isBlockedByPeer && showTrackPicker && trackOptions.isNotEmpty() && !blockedByPrivacy) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(trackOptions, key = { "dm_track_${it.trackId}" }) { tr ->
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
  val wallpaperPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri != null) onPickChatWallpaper(uri)
    }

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

      // 1. Chat Wallpaper Presets & Custom Gallery Picker
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text("Sohbet Arka Planı", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        val presetThemes = remember {
          ChatBackgroundTheme.entries.filter { it != ChatBackgroundTheme.CUSTOM_PHOTO }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          items(presetThemes, key = { it.name }) { bg ->
            val selected = appearance.chatBackgroundTheme == bg
            Surface(
              color =
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
              shape = RoundedCornerShape(16.dp),
              modifier =
                Modifier.width(96.dp)
                  .clip(RoundedCornerShape(16.dp))
                  .border(
                    width = if (selected) 1.8.dp else 0.8.dp,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(16.dp)
                  )
                  .clickable { onSelectChatBackground(bg) }
                  .testTag("chat_bg_theme_${bg.name}")
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(10.dp)
              ) {
                Box(
                  modifier =
                    Modifier.size(44.dp)
                      .clip(CircleShape)
                      .background(
                        Brush.linearGradient(
                          listOf(Color(bg.startColorHex), Color(bg.endColorHex), Color(bg.accentColorHex))
                        )
                      )
                      .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )
                Text(
                  text = bg.label,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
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
            modifier = Modifier.weight(1f).testTag("chat_pick_wallpaper_btn")
          )
          if (
            appearance.chatBackgroundTheme != ChatBackgroundTheme.STUDIO_DEFAULT ||
            appearance.customChatWallpaperPath.isNotBlank()
          ) {
            StudioGlassButton(
              text = "Sıfırla",
              icon = Icons.Rounded.Refresh,
              onClick = onResetChatWallpaper,
              modifier = Modifier.testTag("chat_reset_wallpaper_btn")
            )
          }
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

      // 2. Adaptive Message Bubbles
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
                    .testTag("chat_bubble_style_${style.name}")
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
  onUnblockUser: (String) -> Unit = {}
) {
  var selectedTab by remember { mutableIntStateOf(0) }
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
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("community_blocked_users_list")
          ) {
            items(blockedUsers, key = { "blocked_${it.blockedUserId.ifBlank { it.id }}" }) { blocked ->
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
            Text(activeState.message, color = MaterialTheme.colorScheme.error)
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
              LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                items(activeList, key = { "${selectedTab}_${it.id}_${it.targetUserId}" }) { conn ->
                  val targetUid = conn.targetUserId.ifBlank { conn.id }
                  val isSelf = targetUid == currentUserId
                  GlassStudioCard(
                    cornerRadius = 18.dp,
                    onClick = { onOpenProfileById(targetUid) },
                    modifier = Modifier.fillMaxWidth()
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      modifier = Modifier.padding(12.dp)
                    ) {
                      StudioAvatar(
                        photoUrlOrPath = conn.photoUrl,
                        contentDescription = conn.displayName,
                        size = 44.dp
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = conn.displayName.ifBlank { "Vizyon Dinleyicisi" },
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
                          color = MaterialTheme.colorScheme.primary
                        )
                      }
                      if (!isSelf) {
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
