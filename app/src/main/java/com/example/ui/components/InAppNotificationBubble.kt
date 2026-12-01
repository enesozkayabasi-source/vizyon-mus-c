package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.NotificationType
import com.example.model.UserNotification
import com.example.notifications.VizyonNotificationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Floating top notification banner shown silently while the user is inside the app
 * (suppressed when already chatting with the sender). Supports quick "Okundu" and inline "Yanıtla".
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
      delay(4800L)
      currentOnDismiss()
    }
  }

  Box(
    contentAlignment = Alignment.TopCenter,
    modifier =
      modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 8.dp)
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
        val badgeIcon =
          when (nType) {
            NotificationType.LIKE, NotificationType.STORY_LIKE -> Icons.Rounded.Favorite
            NotificationType.COMMENT -> Icons.Rounded.ChatBubble
            NotificationType.REPOST -> Icons.Rounded.Repeat
            NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST -> Icons.Rounded.PersonAdd
            NotificationType.STORY -> Icons.Rounded.AutoAwesome
            NotificationType.VOICE_MESSAGE -> Icons.Rounded.GraphicEq
            NotificationType.MESSAGE, NotificationType.MESSAGE_REQUEST -> Icons.Rounded.ChatBubble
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
          shape = RoundedCornerShape(26.dp),
          color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
          shadowElevation = 14.dp,
          modifier =
            Modifier
              .widthIn(max = 520.dp)
              .fillMaxWidth()
              .clip(RoundedCornerShape(26.dp))
              .border(
                width = 1.2.dp,
                brush =
                  Brush.horizontalGradient(
                    listOf(
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                      MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                    )
                  ),
                shape = RoundedCornerShape(26.dp)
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
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth()
            ) {
              Box(contentAlignment = Alignment.BottomEnd) {
                StudioAvatar(
                  photoUrlOrPath = notif.senderAvatarUrl,
                  contentDescription = displayName,
                  size = 40.dp,
                  ringColor = badgeColor
                )
                Box(
                  contentAlignment = Alignment.Center,
                  modifier =
                    Modifier
                      .size(16.dp)
                      .clip(CircleShape)
                      .background(badgeColor)
                      .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                ) {
                  Icon(
                    imageVector = badgeIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(10.dp)
                  )
                }
              }

              Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                  ) {
                    Text(
                      text = nType.label,
                      style = MaterialTheme.typography.labelSmall,
                      color = badgeColor,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                  }
                }
                Text(
                  text =
                    if (notif.trackTitle.isNotBlank() && nType == NotificationType.MESSAGE) {
                      "♪ ${notif.trackTitle} • $cleanPreview"
                    } else {
                      cleanPreview
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis
                )
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
              ) {
                if (onSendInlineReply != null && canReply) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                      Modifier.size(40.dp)
                        .clip(CircleShape)
                        .clickable { isReplyExpanded = !isReplyExpanded }
                        .testTag("in_app_notification_reply_btn")
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier =
                        Modifier.size(width = 34.dp, height = 28.dp)
                          .clip(RoundedCornerShape(999.dp))
                          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                          .border(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(999.dp)
                          )
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                        contentDescription = "Yanıtla",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                      )
                    }
                  }
                }

                if (onMarkRead != null) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                      Modifier.size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                          onMarkRead(notif)
                          onDismiss()
                        }
                        .testTag("in_app_notification_mark_read_btn")
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier =
                        Modifier.size(width = 34.dp, height = 28.dp)
                          .clip(RoundedCornerShape(999.dp))
                          .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                          .border(
                            width = 0.8.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(999.dp)
                          )
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = "Okundu İşaretle",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                      )
                    }
                  }
                }

                IconButton(
                  onClick = onDismiss,
                  modifier = Modifier.size(40.dp).testTag("in_app_notification_dismiss_btn")
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Baloncuğu kapat",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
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
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, end = 4.dp)
              ) {
                OutlinedTextField(
                  value = replyDraft,
                  onValueChange = { replyDraft = it.take(500) },
                  placeholder = {
                    Text(
                      text = "$displayName kişisine yanıt yaz…",
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      style = MaterialTheme.typography.bodySmall
                    )
                  },
                  singleLine = true,
                  shape = RoundedCornerShape(999.dp),
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = MaterialTheme.colorScheme.primary,
                      unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                      focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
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
                    else MaterialTheme.colorScheme.surfaceVariant,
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
                          else MaterialTheme.colorScheme.onSurfaceVariant,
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
