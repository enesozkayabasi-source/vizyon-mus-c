package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

enum class StatusToastKind {
  SUCCESS,
  ERROR,
  INFO
}

fun classifyStatusToast(message: String): StatusToastKind {
  val lower = message.lowercase()
  val errorKeywords =
    listOf(
      "hata",
      "reddedildi",
      "başarısız",
      "basarisiz",
      "yapılamadı",
      "bulunamadı",
      "eksik",
      "engellendi",
      "geçersiz",
      "silinemedi",
      "gönderilemedi",
      "oluşturulamadı",
      "eklenemedi",
      "çıkarılamadı",
      "kaldırılamadı",
      "açılamadı",
      "yüklenemedi",
      "yanıtlanamadı",
      "edemezsin",
      "olmalısın",
      "doğrulamalısın",
      "kilitliyken",
      "olmalıdır",
      "en az",
      "reauth",
      "[16]",
      "[10]",
      "error",
      "failed"
    )
  if (errorKeywords.any { it in lower }) return StatusToastKind.ERROR

  val successKeywords =
    listOf(
      "eklendi",
      "kaydedildi",
      "tamamlandı",
      "güncellendi",
      "yedeklendi",
      "oluşturuldu",
      "silindi",
      "kaldırıldı",
      "gönderildi",
      "kabul edildi",
      "takip edildi",
      "takip ediliyor",
      "çıkarıldı",
      "geri alındı",
      "hoş geldin",
      "açıldı",
      "kopyalandı",
      "eşlendi",
      "eşitlendi",
      "engellendi."
    )
  if (successKeywords.any { it in lower }) return StatusToastKind.SUCCESS

  return StatusToastKind.INFO
}

/**
 * Modern top floating dark glass status pill that replaces the harsh white Material
 * bottom SnackbarHost, aligning with InAppNotificationBubble's Dynamic Pill visual language.
 */
@Composable
fun VizyonStatusToastPill(
  message: String?,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  hasTopSocialBubble: Boolean = false
) {
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  var dragDismissTriggered by remember(message) { mutableStateOf(false) }

  val topOffset by animateDpAsState(
    targetValue = if (hasTopSocialBubble) 72.dp else 0.dp,
    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
    label = "status_pill_offset"
  )

  val kind = remember(message) { if (message != null) classifyStatusToast(message) else StatusToastKind.INFO }

  LaunchedEffect(message) {
    if (!message.isNullOrBlank()) {
      delay(if (kind == StatusToastKind.ERROR) 3800L else 2300L)
      currentOnDismiss()
    }
  }

  val pillShape = RoundedCornerShape(22.dp)
  val accentColor =
    when (kind) {
      StatusToastKind.ERROR -> MaterialTheme.colorScheme.error
      StatusToastKind.SUCCESS -> MaterialTheme.colorScheme.secondary
      StatusToastKind.INFO -> MaterialTheme.colorScheme.primary
    }
  val iconVector =
    when (kind) {
      StatusToastKind.ERROR -> Icons.Rounded.ErrorOutline
      StatusToastKind.SUCCESS -> Icons.Rounded.CheckCircle
      StatusToastKind.INFO -> Icons.Rounded.Info
    }

  Box(
    contentAlignment = Alignment.TopCenter,
    modifier =
      modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(top = topOffset + 6.dp, start = 16.dp, end = 16.dp)
  ) {
    AnimatedVisibility(
      visible = !message.isNullOrBlank(),
      enter =
        slideInVertically(
          animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
          initialOffsetY = { -it * 2 }
        ) + fadeIn(),
      exit = slideOutVertically(targetOffsetY = { -it * 2 }) + fadeOut()
    ) {
      val displayText = message.orEmpty()
      Surface(
        shape = pillShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
        shadowElevation = 10.dp,
        modifier =
          Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(pillShape)
            .border(
              width = 1.dp,
              brush =
                Brush.horizontalGradient(
                  listOf(
                    accentColor.copy(alpha = 0.72f),
                    accentColor.copy(alpha = 0.28f),
                    accentColor.copy(alpha = 0.52f)
                  )
                ),
              shape = pillShape
            )
            .pointerInput(displayText) {
              detectVerticalDragGestures { _, dragAmount ->
                if (!dragDismissTriggered && dragAmount < -18f) {
                  dragDismissTriggered = true
                  currentOnDismiss()
                }
              }
            }
            .clickable { currentOnDismiss() }
            .testTag("vizyon_status_toast_pill")
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
          Box(
            contentAlignment = Alignment.Center,
            modifier =
              Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.16f))
          ) {
            Icon(
              imageVector = iconVector,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(18.dp)
            )
          }
          Text(
            text = displayText,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          IconButton(
            onClick = { currentOnDismiss() },
            modifier = Modifier.testTag("vizyon_status_toast_dismiss")
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Bildirimi kapat",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp)
            )
          }
        }
      }
    }
  }
}
