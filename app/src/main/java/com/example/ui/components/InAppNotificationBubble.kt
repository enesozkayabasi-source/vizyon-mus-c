package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.model.NotificationType
import com.example.model.UserNotification
import com.example.notifications.VizyonNotificationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Slim single-row Dynamic Pill top notification banner shown silently while the user
 * is inside the app. Expands smoothly only when the user opens inline reply.
 */
@Composable
fun InAppNotificationBubble(
  notification: UserNotification?,
  onOpen: (UserNotification) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  onMarkRead: ((UserNotification) -> Unit)? = null,
  onSendInlineReply: (suspend (UserNotification, String) -> Result<Unit>)? = null
) {
  val scope = rememberCoroutineScope()
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  var isReplyExpanded by remember(notification?.id) { mutableStateOf(false) }
  var replyDraft by remember(notification?.id) { mutableStateOf("") }
  var isSendingReply by remember(notification?.id) { mutableStateOf(false) }
  var dragDismissTriggered by remember(notification?.id) { mutableStateOf(false) }

  LaunchedEffect(notification?.id, isReplyExpanded) {
    if (notification != null && !isReplyExpanded) {
      delay(4400L)
      currentOnDismiss()
    }
  }

  val cornerRadius by animateDpAsState(
    targetValue = if (isReplyExpanded) 24.dp else 999.dp,
    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
    label = "notif_pill_corner"
  )
  val safeCorner = cornerRadius.coerceAtLeast(0.dp)

  Box(
    contentAlignment = Alignment.TopCenter,
    modifier =
      modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 16.dp, vertical = 6.dp)
  ) {
    AnimatedVisibility(
      visible = notification != null,
      enter =
        slideInVertically(
          animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
          initialOffsetY = { -it * 2 }
        ) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { -it * 2 }) + fadeOut()
    ) {
      notification?.let { notif ->
        val nType = NotificationType.fromRaw(notif.type)
        val displayName = VizyonNotificationHelper.cleanDisplayNameOnly(notif.senderName)
        val cleanPreview = VizyonNotificationHelper.sanitizeNotificationMessage(notif)
        val previewLine =
          if (notif.trackTitle.isNotBlank() && nType == NotificationType.MESSAGE) {
            "♪ ${notif.trackTitle} • $cleanPreview"
          } else {
            cleanPreview.ifBlank { nType.label }
          }
        val badgeColor =
          when (nType) {
            NotificationType.LIKE, NotificationType.STORY_LIKE -> MaterialTheme.colorScheme.secondary
            NotificationType.REPOST, NotificationType.STORY -> MaterialTheme.colorScheme.tertiary
            NotificationType.MESSAGE,
            NotificationType.VOICE_MESSAGE,
            NotificationType.MESSAGE_REQUEST -> MaterialTheme.colorScheme.secondary
            NotificationType.COMMENT,
            NotificationType.FOLLOW,
            NotificationType.FOLLOW_REQUEST -> MaterialTheme.colorScheme.primary
          }
        val canReply =
          (notif.senderId.isNotBlank() && notif.senderId != "vizyon_channel_probe") ||
            (notif.targetType.equals("CHAT", ignoreCase = true) && notif.targetId.isNotBlank())

        Surface(
          shape = RoundedCornerShape(safeCorner),
          color = Color(0xEB0C1324),
          shadowElevation = 12.dp,
          modifier =
            Modifier
              .widthIn(max = 460.dp)
              .fillMaxWidth()
              .clip(RoundedCornerShape(safeCorner))
              .border(
                width = 1.dp,
                brush =
                  Brush.horizontalGradient(
                    listOf(
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                      badgeColor.copy(alpha = 0.55f)
                    )
                  ),
                shape = RoundedCornerShape(safeCorner)
              )
              .pointerInput(notif.id) {
                detectVerticalDragGestures { _, dragAmount ->
                  if (dragAmount < -18f && !dragDismissTriggered) {
                    dragDismissTriggered = true
                    currentOnDismiss()
                  }
                }
              }
              .clickable { onOpen(notif) }
              .testTag("in_app_notification_bubble")
        ) {
          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp)
            ) {
              Box(contentAlignment = Alignment.BottomEnd) {
                StudioAvatar(
                  photoUrlOrPath = notif.senderAvatarUrl,
                  contentDescription = displayName,
                  size = 30.dp,
                  ringColor = badgeColor
                )
                Box(
                  modifier =
                    Modifier
                      .size(10.dp)
                      .clip(CircleShape)
                      .background(badgeColor)
                      .border(1.2.dp, Color(0xFF0C1324), CircleShape)
                )
              }

              Column(
                verticalArrangement = Arrangement.spacedBy(1.dp),
                modifier = Modifier.weight(1f)
              ) {
                Text(
                  text = displayName,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                Text(
                  text = previewLine,
                  style = MaterialTheme.typography.bodySmall,
                  color = Color(0xFFC8D6EC),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
              ) {
                if (onSendInlineReply != null && canReply) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                      Modifier.size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                        .clickable { isReplyExpanded = !isReplyExpanded }
                        .testTag("in_app_notification_reply_btn")
                  ) {
                    Icon(
                      imageVector = Icons.AutoMirrored.Rounded.Reply,
                      contentDescription = "Yanıtla",
                      tint = MaterialTheme.colorScheme.secondary,
                      modifier = Modifier.size(15.dp)
                    )
                  }
                }

                if (onMarkRead != null) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                      Modifier.size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable {
                          onMarkRead(notif)
                          onDismiss()
                        }
                        .testTag("in_app_notification_mark_read_btn")
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DoneAll,
                      contentDescription = "Okundu İşaretle",
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(15.dp)
                    )
                  }
                }

                Box(
                  contentAlignment = Alignment.Center,
                  modifier =
                    Modifier.size(34.dp)
                      .clip(CircleShape)
                      .clickable(onClick = onDismiss)
                      .testTag("in_app_notification_dismiss_btn")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Baloncuğu kapat",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                  )
                }
              }
            }

            AnimatedVisibility(
              visible = isReplyExpanded && onSendInlineReply != null,
              enter = expandVertically() + fadeIn(),
              exit = shrinkVertically() + fadeOut()
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp, end = 4.dp)
              ) {
                OutlinedTextField(
                  value = replyDraft,
                  onValueChange = { replyDraft = it.take(500) },
                  placeholder = {
                    Text(
                      text = "$displayName kişisine yanıt yaz…",
                      color = Color.White.copy(alpha = 0.65f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      style = MaterialTheme.typography.bodySmall
                    )
                  },
                  textStyle = MaterialTheme.typography.bodySmall.copy(color = Color.White),
                  singleLine = true,
                  shape = RoundedCornerShape(999.dp),
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedTextColor = Color.White,
                      unfocusedTextColor = Color.White,
                      focusedBorderColor = MaterialTheme.colorScheme.primary,
                      unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                      focusedContainerColor = Color(0xFF15203B),
                      unfocusedContainerColor = Color(0xFF101930)
                    ),
                  keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                  keyboardActions =
                    KeyboardActions(
                      onSend = {
                        val txt = replyDraft.trim()
                        if (txt.isNotBlank() && !isSendingReply && onSendInlineReply != null) {
                          isSendingReply = true
                          scope.launch {
                            val res = onSendInlineReply(notif, txt)
                            isSendingReply = false
                            if (res.isSuccess) {
                              replyDraft = ""
                              onDismiss()
                            }
                          }
                        }
                      }
                    ),
                  modifier = Modifier.weight(1f).testTag("in_app_notification_reply_input")
                )
                Surface(
                  onClick = {
                    val txt = replyDraft.trim()
                    if (txt.isNotBlank() && !isSendingReply && onSendInlineReply != null) {
                      isSendingReply = true
                      scope.launch {
                        val res = onSendInlineReply(notif, txt)
                        isSendingReply = false
                        if (res.isSuccess) {
                          replyDraft = ""
                          onDismiss()
                        }
                      }
                    }
                  },
                  enabled = replyDraft.isNotBlank() && !isSendingReply,
                  shape = CircleShape,
                  color =
                    if (replyDraft.isNotBlank()) MaterialTheme.colorScheme.primary
                    else Color.White.copy(alpha = 0.14f),
                  modifier = Modifier.size(48.dp).testTag("in_app_notification_reply_send_btn")
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    if (isSendingReply) {
                      CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                      )
                    } else {
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Yanıtı gönder",
                        tint =
                          if (replyDraft.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                          else Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(19.dp)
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
