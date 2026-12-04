package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.NotificationType
import com.example.model.UiState
import com.example.model.UserNotification
import com.example.model.formatRelativeTimeTr
import com.example.notifications.VizyonNotificationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class NotificationInboxFilter(val label: String, val icon: ImageVector) {
  ALL("Tümü", Icons.Rounded.NotificationsActive),
  UNREAD("Okunmamış", Icons.Rounded.MarkEmailUnread),
  MESSAGE("Mesajlar", Icons.Rounded.ChatBubble),
  STORY("Hikaye", Icons.Rounded.AutoAwesome),
  FOLLOW("Takip", Icons.Rounded.PersonAdd),
  LIKE("Beğeni", Icons.Rounded.Favorite),
  SOCIAL("Yorum & Paylaşım", Icons.Rounded.Repeat)
}

enum class NotificationTimeBucket(val label: String) {
  TODAY("Bugün"),
  YESTERDAY("Dün"),
  OLDER("Daha Eski")
}

private data class NotificationConversationGroup(
  val groupKey: String,
  val latest: UserNotification,
  val items: List<UserNotification>
) {
  val unreadCount: Int get() = items.count { !it.read }
}

private data class NotificationTimeSection(
  val bucket: NotificationTimeBucket,
  val groups: List<NotificationConversationGroup>
)

private fun isMessagingNotificationType(type: NotificationType): Boolean =
  type == NotificationType.MESSAGE ||
    type == NotificationType.VOICE_MESSAGE ||
    type == NotificationType.MESSAGE_REQUEST

private fun groupNotificationsForPanel(
  list: List<UserNotification>,
  nowMs: Long = System.currentTimeMillis()
): List<NotificationTimeSection> {
  if (list.isEmpty()) return emptyList()
  val cal =
    Calendar.getInstance().apply {
      timeInMillis = nowMs
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
  val todayStartMs = cal.timeInMillis
  cal.add(Calendar.DAY_OF_YEAR, -1)
  val yesterdayStartMs = cal.timeInMillis

  val todayItems = ArrayList<UserNotification>()
  val yesterdayItems = ArrayList<UserNotification>()
  val olderItems = ArrayList<UserNotification>()

  list.forEach { item ->
    val createdMs = item.createdAt?.toDate()?.time
    when {
      createdMs == null || createdMs >= todayStartMs -> todayItems.add(item)
      createdMs >= yesterdayStartMs -> yesterdayItems.add(item)
      else -> olderItems.add(item)
    }
  }

  val seenKeys = HashSet<String>(list.size.coerceAtLeast(16))
  fun collapseBucket(bucketName: String, bucketItems: List<UserNotification>): List<NotificationConversationGroup> {
    if (bucketItems.isEmpty()) return emptyList()
    return bucketItems.mapIndexed { index, item ->
      val safeId =
        item.id.ifBlank {
          "anon_${item.senderId}_${item.type}_${item.createdAt?.seconds ?: 0L}_$index"
        }
      var candidateKey = "${bucketName}_single_$safeId"
      var collisionSuffix = 1
      while (!seenKeys.add(candidateKey)) {
        candidateKey = "${bucketName}_single_${safeId}_$collisionSuffix"
        collisionSuffix++
      }
      NotificationConversationGroup(
        groupKey = candidateKey,
        latest = item,
        items = listOf(item)
      )
    }
  }

  return buildList {
    val todayGroups = collapseBucket(NotificationTimeBucket.TODAY.name, todayItems)
    if (todayGroups.isNotEmpty()) add(NotificationTimeSection(NotificationTimeBucket.TODAY, todayGroups))
    val yesterdayGroups = collapseBucket(NotificationTimeBucket.YESTERDAY.name, yesterdayItems)
    if (yesterdayGroups.isNotEmpty()) add(NotificationTimeSection(NotificationTimeBucket.YESTERDAY, yesterdayGroups))
    val olderGroups = collapseBucket(NotificationTimeBucket.OLDER.name, olderItems)
    if (olderGroups.isNotEmpty()) add(NotificationTimeSection(NotificationTimeBucket.OLDER, olderGroups))
  }
}

private fun formatShortClock(timestampMs: Long?): String {
  if (timestampMs == null || timestampMs <= 0L) return ""
  return runCatching {
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
  }.getOrDefault("")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotificationInboxSheet(
  notificationsState: UiState<List<UserNotification>>,
  onDismiss: () -> Unit,
  onNotificationClick: (UserNotification) -> Unit,
  onMarkAllRead: () -> Unit,
  onMarkNotificationRead: (UserNotification) -> Unit = {},
  onMarkNotificationsRead: ((List<UserNotification>) -> Unit)? = null,
  onReplyNotification: (UserNotification) -> Unit = onNotificationClick,
  onSendInlineReply: (suspend (UserNotification, String, List<String>) -> Result<Unit>)? = null,
  onDeleteNotification: (UserNotification) -> Unit = {},
  onClearAllNotifications: () -> Unit = {},
  onPermissionResultMessage: (String) -> Unit,
  onRetry: () -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var selectedFilter by remember { mutableStateOf(NotificationInboxFilter.ALL) }
  var showMoreMenu by remember { mutableStateOf(false) }
  var showClearAllConfirmDialog by remember { mutableStateOf(false) }
  var expandedReplyGroupKey by remember { mutableStateOf<String?>(null) }
  val sentQuickReplies = remember { mutableStateMapOf<String, List<Pair<String, Long>>>() }
  var hasPermission by remember {
    mutableStateOf(VizyonNotificationHelper.hasNotificationPermission(context))
  }
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasPermission = granted
      onPermissionResultMessage(
        if (granted) "Cihaz bildirimleri açıldı!"
        else "Cihaz bildirimi kapalı; bildirimlerin uygulama içi kutuya gelmeye devam edecek."
      )
    }

  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val allList = (notificationsState as? UiState.Success)?.data.orEmpty()
  val unreadCount = allList.count { !it.read }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
    modifier = Modifier.testTag("notification_inbox_sheet")
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 480.dp, max = 660.dp)
          .imePadding()
          .padding(horizontal = 18.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      // Vizyon Studio header with live unread badge & overflow menu
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = "Bildirim Paneli",
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold
            )
            Surface(
              color =
                if (unreadCount > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
              shape = RoundedCornerShape(999.dp)
            ) {
              Text(
                text = if (unreadCount > 0) "$unreadCount yeni" else "Güncel",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color =
                  if (unreadCount > 0) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
              )
            }
          }
          Text(
            text = "Canlı Vizyon akışı • Hızlı yanıt ve ✓✓ okundu takibi",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          if (unreadCount > 0) {
            Surface(
              onClick = onMarkAllRead,
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              shape = RoundedCornerShape(999.dp),
              modifier = Modifier.heightIn(min = 36.dp).testTag("header_mark_all_read_btn")
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
              ) {
                Icon(
                  imageVector = Icons.Rounded.DoneAll,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(14.dp)
                )
                Text(
                  text = "Okundu",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary
                )
              }
            }
          }

          Box {
            StudioCircleIconButton(
              icon = Icons.Rounded.MoreVert,
              contentDescription = "Bildirim seçenekleri",
              onClick = { showMoreMenu = true },
              size = 42.dp,
              modifier = Modifier.testTag("notif_more_menu_btn")
            )
            DropdownMenu(
              expanded = showMoreMenu,
              onDismissRequest = { showMoreMenu = false },
              modifier = Modifier.testTag("notif_more_dropdown_menu")
            ) {
              DropdownMenuItem(
                text = { Text(text = "Tümünü Oku", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(imageVector = Icons.Rounded.DoneAll, contentDescription = null) },
                enabled = unreadCount > 0,
                onClick = {
                  showMoreMenu = false
                  onMarkAllRead()
                },
                modifier = Modifier.testTag("mark_all_notifications_read_btn")
              )
              HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(vertical = 2.dp)
              )
              DropdownMenuItem(
                text = { Text(text = "Tümünü Temizle", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(imageVector = Icons.Rounded.DeleteSweep, contentDescription = null) },
                colors =
                  MenuDefaults.itemColors(
                    textColor = MaterialTheme.colorScheme.error,
                    leadingIconColor = MaterialTheme.colorScheme.error,
                    disabledTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    disabledLeadingIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                  ),
                enabled = allList.isNotEmpty(),
                onClick = {
                  showMoreMenu = false
                  showClearAllConfirmDialog = true
                },
                modifier = Modifier.testTag("clear_all_notifications_btn")
              )
            }
          }

          StudioCircleIconButton(
            icon = Icons.Rounded.Close,
            contentDescription = "Bildirim panelini kapat",
            onClick = onDismiss,
            size = 42.dp,
            modifier = Modifier.testTag("close_notification_inbox_btn")
          )
        }
      }

      if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        GlassStudioCard(
          highlighted = true,
          cornerRadius = 18.dp
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
          ) {
            Icon(
              imageVector = Icons.Rounded.NotificationsActive,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Cihaz Bildirimlerini Aç",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
              )
              Text(
                text = "Mesaj, takip ve hikaye bildirimlerini arka planda da anlık al.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            StudioGradientCtaButton(
              text = "İzin Ver",
              onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        NotificationInboxFilter.entries.forEach { filter ->
          val count =
            when (filter) {
              NotificationInboxFilter.ALL -> allList.size
              NotificationInboxFilter.UNREAD -> unreadCount
              NotificationInboxFilter.MESSAGE ->
                allList.count { isMessagingNotificationType(NotificationType.fromRaw(it.type)) }
              NotificationInboxFilter.FOLLOW ->
                allList.count {
                  val t = NotificationType.fromRaw(it.type)
                  t == NotificationType.FOLLOW || t == NotificationType.FOLLOW_REQUEST
                }
              NotificationInboxFilter.LIKE ->
                allList.count { NotificationType.fromRaw(it.type) == NotificationType.LIKE }
              NotificationInboxFilter.SOCIAL ->
                allList.count {
                  val t = NotificationType.fromRaw(it.type)
                  t == NotificationType.COMMENT || t == NotificationType.REPOST
                }
              NotificationInboxFilter.STORY ->
                allList.count { NotificationType.fromRaw(it.type) == NotificationType.STORY }
            }
          val chipText = if (count > 0) "${filter.label} ($count)" else filter.label
          StudioInteractiveChip(
            label = chipText,
            selected = selectedFilter == filter,
            leadingIcon = filter.icon,
            onClick = { selectedFilter = filter },
            modifier = Modifier.testTag("notif_filter_${filter.name}")
          )
        }
      }

      when (notificationsState) {
        is UiState.Loading -> {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(28.dp))
              Text("Bildirimler yükleniyor...", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
        is UiState.Error -> {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
            StudioRetryStatusCard(
              message = notificationsState.message,
              onRetry = onRetry,
              testTagPrefix = "notifications_retry"
            )
          }
        }
        is UiState.Success -> {
          val filteredList =
            remember(allList, selectedFilter) {
              when (selectedFilter) {
                NotificationInboxFilter.ALL -> allList
                NotificationInboxFilter.UNREAD -> allList.filter { !it.read }
                NotificationInboxFilter.MESSAGE ->
                  allList.filter { isMessagingNotificationType(NotificationType.fromRaw(it.type)) }
                NotificationInboxFilter.FOLLOW ->
                  allList.filter {
                    val t = NotificationType.fromRaw(it.type)
                    t == NotificationType.FOLLOW || t == NotificationType.FOLLOW_REQUEST
                  }
                NotificationInboxFilter.LIKE ->
                  allList.filter { NotificationType.fromRaw(it.type) == NotificationType.LIKE }
                NotificationInboxFilter.SOCIAL ->
                  allList.filter {
                    val t = NotificationType.fromRaw(it.type)
                    t == NotificationType.COMMENT || t == NotificationType.REPOST
                  }
                NotificationInboxFilter.STORY ->
                  allList.filter { NotificationType.fromRaw(it.type) == NotificationType.STORY }
              }
            }
          val groupedSections = remember(filteredList) { groupNotificationsForPanel(filteredList) }

          if (filteredList.isEmpty()) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().weight(1f)) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(24.dp)
              ) {
                Box(
                  contentAlignment = Alignment.Center,
                  modifier =
                    Modifier.size(64.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                ) {
                  Icon(
                    imageVector = Icons.Rounded.NotificationsNone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                  )
                }
                Text(
                  text =
                    if (allList.isEmpty()) "Henüz bildirim yok"
                    else "${selectedFilter.label} kategorisinde bildirim yok",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  textAlign = TextAlign.Center
                )
                Text(
                  text = "Yeni mesaj, takipçi, beğeni veya hikaye geldiğinde burada görünür.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center
                )
              }
            }
          } else {
            val inboxListState = rememberLazyListState()
            LaunchedEffect(expandedReplyGroupKey, groupedSections) {
              val targetKey = expandedReplyGroupKey ?: return@LaunchedEffect
              var flatIndex = 0
              for (section in groupedSections) {
                flatIndex += 1
                val idxInSection = section.groups.indexOfFirst { it.groupKey == targetKey }
                if (idxInSection >= 0) {
                  flatIndex += idxInSection
                  delay(90L)
                  runCatching { inboxListState.animateScrollToItem(flatIndex) }
                  break
                }
                flatIndex += section.groups.size
              }
            }
            LazyColumn(
              state = inboxListState,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              contentPadding = PaddingValues(bottom = 14.dp),
              modifier = Modifier.fillMaxWidth().weight(1f).testTag("notif_inbox_lazy_list")
            ) {
              groupedSections.forEach { section ->
                item(
                  key = "header_${section.bucket.name}",
                  contentType = "notification_group_header"
                ) {
                  val sectionTotal = section.groups.sumOf { it.items.size }
                  NotificationTimeSectionHeader(
                    bucket = section.bucket,
                    count = sectionTotal,
                    modifier = Modifier.animateItem()
                  )
                }

                val uniqueSectionGroups =
                  section.groups.distinctBy { "${section.bucket.name}_${it.groupKey}" }
                items(
                  items = uniqueSectionGroups,
                  key = { "${section.bucket.name}_${it.groupKey}" },
                  contentType = { "notification_card" }
                ) { group ->
                  val latest = group.latest
                  val replyKey = group.groupKey
                  key(replyKey) {
                    VizyonConversationNotificationCard(
                      group = group,
                      isInlineReplyExpanded = expandedReplyGroupKey == replyKey,
                      localSentReplies = sentQuickReplies[replyKey].orEmpty(),
                      onClick = { onNotificationClick(latest) },
                      onMarkThreadRead = {
                        val unreadItems = group.items.filter { !it.read }
                        if (onMarkNotificationsRead != null) {
                          onMarkNotificationsRead(unreadItems)
                        } else {
                          unreadItems.forEach { onMarkNotificationRead(it) }
                        }
                      },
                      onToggleOrOpenReply = {
                        if (onSendInlineReply != null) {
                          expandedReplyGroupKey =
                            if (expandedReplyGroupKey == replyKey) null else replyKey
                        } else {
                          onReplyNotification(latest)
                        }
                      },
                      onOpenFullChat = { onReplyNotification(latest) },
                      onSubmitInlineReply =
                        if (onSendInlineReply != null) {
                          replyText, onComplete ->
                            scope.launch {
                              val res = onSendInlineReply(latest, replyText, group.items.map { it.id })
                              if (res.isSuccess) {
                                val existing = sentQuickReplies[replyKey].orEmpty()
                                sentQuickReplies[replyKey] =
                                  (existing + (replyText.trim() to System.currentTimeMillis())).takeLast(3)
                                expandedReplyGroupKey = null
                              }
                              onComplete(res.isSuccess)
                            }
                        } else {
                          null
                        },
                      onDeleteGroup = {
                        group.items.forEach { onDeleteNotification(it) }
                      },
                      modifier = Modifier.animateItem()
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

  if (showClearAllConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showClearAllConfirmDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Rounded.DeleteSweep,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error
        )
      },
      title = { Text(text = "Tüm Bildirimleri Temizle", fontWeight = FontWeight.Bold) },
      text = {
        Text(
          text = "Tüm bildirim geçmişin kalıcı olarak silinecek ve cihaz bildirim çubuğundaki bildirimler temizlenecek. Devam etmek istiyor musun?"
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearAllConfirmDialog = false
            onClearAllNotifications()
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError
            ),
          modifier = Modifier.testTag("confirm_clear_notifications_btn")
        ) {
          Text("Temizle", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showClearAllConfirmDialog = false },
          modifier = Modifier.testTag("cancel_clear_notifications_btn")
        ) {
          Text("Vazgeç")
        }
      },
      modifier = Modifier.testTag("confirm_clear_notifications_dialog")
    )
  }
}

@Composable
private fun NotificationTimeSectionHeader(
  bucket: NotificationTimeBucket,
  count: Int,
  modifier: Modifier = Modifier
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    modifier =
      modifier
        .fillMaxWidth()
        .padding(top = 4.dp, bottom = 2.dp)
        .testTag("notif_group_header_${bucket.name}")
  ) {
    Text(
      text = bucket.label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      color =
        if (bucket == NotificationTimeBucket.TODAY) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
    )
    HorizontalDivider(
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
      modifier = Modifier.weight(1f)
    )
    Surface(
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
      shape = RoundedCornerShape(999.dp)
    ) {
      Text(
        text = count.toString(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VizyonConversationNotificationCard(
  group: NotificationConversationGroup,
  isInlineReplyExpanded: Boolean,
  localSentReplies: List<Pair<String, Long>>,
  onClick: () -> Unit,
  onMarkThreadRead: () -> Unit,
  onToggleOrOpenReply: () -> Unit,
  onOpenFullChat: () -> Unit,
  onSubmitInlineReply: ((String, (Boolean) -> Unit) -> Unit)?,
  onDeleteGroup: () -> Unit,
  modifier: Modifier = Modifier
) {
  val notif = group.latest
  val currentOnDelete by rememberUpdatedState(onDeleteGroup)
  var hasTriggeredDelete by remember(group.groupKey) { mutableStateOf(false) }
  var inlineDraft by remember(group.groupKey) { mutableStateOf("") }
  var isSendingReply by remember(group.groupKey) { mutableStateOf(false) }

  val dismissState =
    rememberSwipeToDismissBoxState(
      confirmValueChange = { value ->
        if (
          (value == SwipeToDismissBoxValue.StartToEnd ||
            value == SwipeToDismissBoxValue.EndToStart) && !hasTriggeredDelete
        ) {
          hasTriggeredDelete = true
          currentOnDelete()
          true
        } else {
          false
        }
      },
      positionalThreshold = { totalDistance -> totalDistance * 0.42f }
    )

  val nType = NotificationType.fromRaw(notif.type)
  val unreadCount = group.unreadCount
  val unread = unreadCount > 0
  val accentTint =
    when (nType) {
      NotificationType.LIKE, NotificationType.STORY_LIKE -> MaterialTheme.colorScheme.secondary
      NotificationType.REPOST, NotificationType.STORY -> MaterialTheme.colorScheme.tertiary
      NotificationType.MESSAGE,
      NotificationType.VOICE_MESSAGE,
      NotificationType.MESSAGE_REQUEST -> MaterialTheme.colorScheme.primary
      NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST -> MaterialTheme.colorScheme.primary
      NotificationType.COMMENT -> MaterialTheme.colorScheme.secondary
    }

  SwipeToDismissBox(
    state = dismissState,
    enableDismissFromStartToEnd = true,
    enableDismissFromEndToStart = true,
    modifier =
      modifier
        .fillMaxWidth()
        .testTag("notification_swipe_${notif.id}"),
    backgroundContent = {
      val direction = dismissState.dismissDirection
      val isSwiping = direction != SwipeToDismissBoxValue.Settled
      if (!isSwiping) {
        Box(modifier = Modifier.fillMaxSize())
      } else {
        val bgColor by
          animateColorAsState(
            targetValue = MaterialTheme.colorScheme.error,
            label = "notif_swipe_bg"
          )
        val contentAlignment =
          when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
            else -> Alignment.CenterEnd
          }
        val iconScale by
          animateFloatAsState(
            targetValue =
              if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) 1.12f else 0.92f,
            label = "notif_swipe_scale"
          )

        Box(
          contentAlignment = contentAlignment,
          modifier =
            Modifier.fillMaxSize()
              .clip(RoundedCornerShape(18.dp))
              .background(bgColor)
              .padding(horizontal = 20.dp)
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.scale(iconScale)
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = "Bildirimi sil",
              tint = MaterialTheme.colorScheme.onError
            )
            Text(
              text = "Sil",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onError
            )
          }
        }
      }
    }
  ) {
    GlassStudioCard(
      highlighted = unread,
      accentColor = accentTint,
      cornerRadius = 18.dp,
      onClick = onClick,
      modifier =
        Modifier.testTag("notification_item_${notif.id}")
          .semantics {
            customActions =
              listOf(
                CustomAccessibilityAction(label = "Bildirimi sil") {
                  if (!hasTriggeredDelete) {
                    hasTriggeredDelete = true
                    currentOnDelete()
                  }
                  true
                }
              )
          }
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)
      ) {
        if (unread) {
          Box(
            modifier =
              Modifier.width(4.dp)
                .fillMaxHeight()
                .background(
                  Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                  )
                )
          )
        }
        Column(
          modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Box(contentAlignment = Alignment.BottomEnd) {
              StudioAvatar(
                photoUrlOrPath = notif.senderAvatarUrl,
                contentDescription = VizyonNotificationHelper.cleanDisplayNameOnly(notif.senderName),
                size = 48.dp,
                ringColor =
                  if (unread) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
              )
              Box(
                contentAlignment = Alignment.Center,
                modifier =
                  Modifier.size(20.dp)
                    .clip(CircleShape)
                    .background(accentTint)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
              ) {
                Icon(
                  imageVector =
                    when (nType) {
                      NotificationType.LIKE, NotificationType.STORY_LIKE -> Icons.Rounded.Favorite
                      NotificationType.COMMENT -> Icons.Rounded.ChatBubble
                      NotificationType.REPOST -> Icons.Rounded.Repeat
                      NotificationType.FOLLOW, NotificationType.FOLLOW_REQUEST -> Icons.Rounded.PersonAdd
                      NotificationType.STORY -> Icons.Rounded.AutoAwesome
                      NotificationType.VOICE_MESSAGE -> Icons.Rounded.GraphicEq
                      NotificationType.MESSAGE, NotificationType.MESSAGE_REQUEST -> Icons.Rounded.ChatBubble
                    },
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(11.dp)
                )
              }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
              val displayNameOnly =
                VizyonNotificationHelper.cleanDisplayNameOnly(notif.senderName)
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Text(
                    text = displayNameOnly,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                  )
                  Surface(
                    color = accentTint.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                  ) {
                    Text(
                      text =
                        if (group.items.size > 1) "${nType.label} (${group.items.size})"
                        else nType.label,
                      style = MaterialTheme.typography.labelSmall,
                      color = accentTint,
                      fontWeight = FontWeight.Bold,
                      modifier =
                        Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                          .testTag("notif_thread_count_${notif.id}")
                    )
                  }
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Text(
                    text = formatRelativeTimeTr(notif.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                    color =
                      if (unread) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  if (unread && unreadCount > 1) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier =
                        Modifier.size(20.dp)
                          .clip(CircleShape)
                          .background(MaterialTheme.colorScheme.primary)
                          .testTag("notif_unread_badge_${notif.id}")
                    ) {
                      Text(
                        text = unreadCount.coerceAtMost(99).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                      )
                    }
                  }
                  Surface(
                    color =
                      if (unread) accentTint.copy(alpha = 0.16f)
                      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("notification_read_status_${notif.id}")
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp),
                      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        tint =
                          if (!unread) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(12.dp)
                      )
                      Text(
                        text = if (unread) "Okunmadı" else "Okundu",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color =
                          if (unread) accentTint
                          else MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                }
              }

              // Vizyon Studio frosted message stack (grouped conversation preview)
              if (group.items.size > 1 || localSentReplies.isNotEmpty()) {
                val visibleMessages = group.items.takeLast(3)
                val hiddenOlderCount = (group.items.size - visibleMessages.size).coerceAtLeast(0)
                Column(
                  verticalArrangement = Arrangement.spacedBy(5.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                      .border(
                        width = 0.8.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(14.dp)
                      )
                      .padding(horizontal = 10.dp, vertical = 8.dp)
                      .testTag("notification_message_stack_${notif.id}")
                ) {
                  if (hiddenOlderCount > 0) {
                    Text(
                      text = "+$hiddenOlderCount önceki mesaj daha",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                  visibleMessages.forEach { msgItem ->
                    val cleanLine = VizyonNotificationHelper.sanitizeNotificationMessage(msgItem)
                    val clock = formatShortClock(msgItem.createdAt?.toDate()?.time)
                    Row(
                      verticalAlignment = Alignment.Top,
                      horizontalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      Text(
                        text = cleanLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                          if (!msgItem.read) MaterialTheme.colorScheme.onSurface
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (!msgItem.read) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                      )
                      if (clock.isNotBlank()) {
                        Text(
                          text = clock,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                      }
                    }
                  }
                  localSentReplies.forEach { (replyBody, sentTs) ->
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                      modifier =
                        Modifier.fillMaxWidth()
                          .clip(RoundedCornerShape(10.dp))
                          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                          .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.DoneAll,
                          contentDescription = "İletildi",
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(13.dp)
                        )
                        Text(
                          text = "Sen: $replyBody",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurface,
                          fontWeight = FontWeight.SemiBold,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis
                        )
                      }
                      Text(
                        text = formatShortClock(sentTs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                      )
                    }
                  }
                }
              } else {
                val cleanBody = VizyonNotificationHelper.sanitizeNotificationMessage(notif)
                Text(
                  text = cleanBody,
                  style = MaterialTheme.typography.bodyMedium,
                  color =
                    if (unread) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis
                )
              }

              val latestTrack = group.items.lastOrNull { it.trackTitle.isNotBlank() }?.trackTitle.orEmpty()
              if (latestTrack.isNotBlank()) {
                Surface(
                  color = accentTint.copy(alpha = 0.12f),
                  shape = RoundedCornerShape(10.dp)
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.MusicNote,
                      contentDescription = null,
                      tint = accentTint,
                      modifier = Modifier.size(13.dp)
                    )
                    Text(
                      text = latestTrack,
                      style = MaterialTheme.typography.labelSmall,
                      color = accentTint,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                }
              }

              val canReplyDirectly =
                (notif.senderId.isNotBlank() && notif.senderId != "vizyon_channel_probe") ||
                  (notif.targetType.equals("CHAT", ignoreCase = true) && notif.targetId.isNotBlank())
              if (unread || canReplyDirectly) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                  modifier = Modifier.fillMaxWidth()
                ) {
                  if (unread) {
                    Surface(
                      onClick = onMarkThreadRead,
                      color = Color.Transparent,
                      shape = CircleShape,
                      modifier = Modifier.size(48.dp).testTag("notification_mark_read_btn_${notif.id}")
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Box(
                          contentAlignment = Alignment.Center,
                          modifier =
                            Modifier.size(width = 40.dp, height = 30.dp)
                              .clip(RoundedCornerShape(999.dp))
                              .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                              .border(
                                width = 0.8.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(999.dp)
                              )
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = "Okundu işaretle",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                          )
                        }
                      }
                    }
                  }
                  if (canReplyDirectly) {
                    Surface(
                      onClick = onToggleOrOpenReply,
                      color = Color.Transparent,
                      shape = CircleShape,
                      modifier = Modifier.size(48.dp).testTag("notification_reply_btn_${notif.id}")
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Box(
                          contentAlignment = Alignment.Center,
                          modifier =
                            Modifier.size(width = 40.dp, height = 30.dp)
                              .clip(RoundedCornerShape(999.dp))
                              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                              .border(
                                width = 0.8.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(999.dp)
                              )
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.ChatBubble,
                            contentDescription = "Yanıtla",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          // Inline Vizyon Studio Quick-Reply Composer right inside the card
          AnimatedVisibility(
            visible = isInlineReplyExpanded && onSubmitInlineReply != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .padding(top = 2.dp)
            ) {
              OutlinedTextField(
                value = inlineDraft,
                onValueChange = { inlineDraft = it.take(500) },
                placeholder = {
                  Text(
                    text = "${VizyonNotificationHelper.cleanDisplayNameOnly(notif.senderName)} kişisine hızlı yanıt…",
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
                      val text = inlineDraft.trim()
                      if (text.isNotBlank() && !isSendingReply && onSubmitInlineReply != null) {
                        isSendingReply = true
                        onSubmitInlineReply(text) { ok ->
                          isSendingReply = false
                          if (ok) inlineDraft = ""
                        }
                      }
                    }
                  ),
                modifier = Modifier.weight(1f).testTag("inline_reply_input_${notif.id}")
              )
              Surface(
                onClick = {
                  val text = inlineDraft.trim()
                  if (text.isNotBlank() && !isSendingReply && onSubmitInlineReply != null) {
                    isSendingReply = true
                    onSubmitInlineReply(text) { ok ->
                      isSendingReply = false
                      if (ok) inlineDraft = ""
                    }
                  }
                },
                enabled = inlineDraft.isNotBlank() && !isSendingReply,
                shape = CircleShape,
                color =
                  if (inlineDraft.isNotBlank()) MaterialTheme.colorScheme.primary
                  else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(48.dp).testTag("inline_reply_send_btn_${notif.id}")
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
                        if (inlineDraft.isNotBlank()) MaterialTheme.colorScheme.onPrimary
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
