package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class StickerCategory(val label: String) {
  MUSIC("Müzik & Stüdyo"),
  EMOTION("Duygu & Sohbet")
}

data class StudioSticker(
  val id: String,
  val title: String,
  val subtitle: String,
  val emoji: String,
  val category: StickerCategory,
  val gradientColors: List<Color>,
  val accentColor: Color
)

object StickerCatalog {
  val STICKERS: List<StudioSticker> = listOf(
    // Müzik & Stüdyo Paketi (8 Adet)
    StudioSticker(
      id = "plak_spin",
      title = "Plak Dönüyor",
      subtitle = "Klasik Ritim",
      emoji = "💽",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF2E1C0C), Color(0xFF6E401F), Color(0xFFFFB74D)),
      accentColor = Color(0xFFFFB74D)
    ),
    StudioSticker(
      id = "fire_beat",
      title = "Alev Aldı",
      subtitle = "Sert Beat",
      emoji = "🔥",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF4A0E0E), Color(0xFFC62828), Color(0xFFFF5722)),
      accentColor = Color(0xFFFF5722)
    ),
    StudioSticker(
      id = "headphone_vibe",
      title = "Kafamda Müzik",
      subtitle = "Full Odak",
      emoji = "🎧",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF0D253A), Color(0xFF0288D1), Color(0xFF26C6DA)),
      accentColor = Color(0xFF26C6DA)
    ),
    StudioSticker(
      id = "mic_drop",
      title = "Söz Bitti",
      subtitle = "Mic Drop",
      emoji = "🎤",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF280B3A), Color(0xFF7B1FA2), Color(0xFFE040FB)),
      accentColor = Color(0xFFE040FB)
    ),
    StudioSticker(
      id = "bass_boost",
      title = "Bass Full",
      subtitle = "Titretir",
      emoji = "🔊",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF0E381A), Color(0xFF2E7D32), Color(0xFF00E676)),
      accentColor = Color(0xFF00E676)
    ),
    StudioSticker(
      id = "studio_neon",
      title = "Stüdyo Canlı",
      subtitle = "Kayıttayız",
      emoji = "🎛️",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF380826), Color(0xFFC2185B), Color(0xFFFF4081)),
      accentColor = Color(0xFFFF4081)
    ),
    StudioSticker(
      id = "repeat_infinity",
      title = "Başa Sar",
      subtitle = "Sonsuz Loop",
      emoji = "🔁",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF141A46), Color(0xFF303F9F), Color(0xFF536DFE)),
      accentColor = Color(0xFF536DFE)
    ),
    StudioSticker(
      id = "stage_star",
      title = "Yıldız Sahne",
      subtitle = "Işıklar Üzerinde",
      emoji = "✨",
      category = StickerCategory.MUSIC,
      gradientColors = listOf(Color(0xFF3E2723), Color(0xFFF57F17), Color(0xFFFFEE58)),
      accentColor = Color(0xFFFFEE58)
    ),

    // Duygu & Sohbet Paketi (8 Adet)
    StudioSticker(
      id = "heart_rhythm",
      title = "Kalp Ritmi",
      subtitle = "Aşk Dolu",
      emoji = "❤️",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF3B0716), Color(0xFFAD1457), Color(0xFFFF4081)),
      accentColor = Color(0xFFFF4081)
    ),
    StudioSticker(
      id = "lol_laugh",
      title = "Koptum",
      subtitle = "Gülmekten Öldüm",
      emoji = "😂",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF3D2C00), Color(0xFFF9A825), Color(0xFFFFD54F)),
      accentColor = Color(0xFFFFD54F)
    ),
    StudioSticker(
      id = "cool_shades",
      title = "Havam Yerinde",
      subtitle = "Akıyoruz",
      emoji = "😎",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF00363A), Color(0xFF00897B), Color(0xFF4DB6AC)),
      accentColor = Color(0xFF4DB6AC)
    ),
    StudioSticker(
      id = "applause_hands",
      title = "Büyük Alkış",
      subtitle = "Tebrikler",
      emoji = "👏",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF3E2723), Color(0xFFEF6C00), Color(0xFFFFB74D)),
      accentColor = Color(0xFFFFB74D)
    ),
    StudioSticker(
      id = "high_five",
      title = "Çak Bi Beşlik",
      subtitle = "Aynı Kafadayız",
      emoji = "🙌",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF260D38), Color(0xFF6A1B9A), Color(0xFFBA68C8)),
      accentColor = Color(0xFFBA68C8)
    ),
    StudioSticker(
      id = "coffee_chill",
      title = "Keyif Zamanı",
      subtitle = "Akustik Saatler",
      emoji = "☕",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF261914), Color(0xFF5D4037), Color(0xFFA1887F)),
      accentColor = Color(0xFFA1887F)
    ),
    StudioSticker(
      id = "legend_star",
      title = "Kral Şarkı",
      subtitle = "Tam Bir Efsane",
      emoji = "👑",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF332000), Color(0xFFFF8F00), Color(0xFFFFD700)),
      accentColor = Color(0xFFFFD700)
    ),
    StudioSticker(
      id = "night_mode",
      title = "Gece Modu",
      subtitle = "Hüzünlü Seans",
      emoji = "🌙",
      category = StickerCategory.EMOTION,
      gradientColors = listOf(Color(0xFF0F1424), Color(0xFF283593), Color(0xFF7986CB)),
      accentColor = Color(0xFF7986CB)
    )
  )

  fun find(id: String?): StudioSticker? {
    if (id.isNullOrBlank()) return null
    return STICKERS.firstOrNull { it.id.equals(id, ignoreCase = true) }
  }

  val POPULAR_EMOJIS = listOf(
    "❤️", "🔥", "😂", "👏", "🎵", "😮", "🙌", "💯", "😎", "✨",
    "😍", "🎉", "🎸", "🎧", "👑", "🚀", "⚡", "☕", "🌙", "🤩"
  )

  val REACTION_PRESETS = listOf("❤️", "🔥", "😂", "👏", "🎵", "😮")

  data class EmojiCategory(
    val title: String,
    val icon: String,
    val emojis: List<String>
  )

  val EMOJI_CATEGORIES = listOf(
    EmojiCategory(
      "Sık Kullanılanlar", "⭐",
      listOf("❤️", "🔥", "😂", "👏", "🎵", "😮", "🙌", "💯", "😎", "✨", "😍", "🎉", "🎸", "🎧", "👑", "🚀", "⚡", "☕", "🌙", "🤩", "❤️‍🔥", "🥰", "🥳", "🙏", "💪", "👍", "🎯")
    ),
    EmojiCategory(
      "Müzik & Ses", "🎵",
      listOf("🎵", "🎶", "🎸", "🎧", "🎤", "🎹", "🥁", "🎷", "🎺", "🎻", "🪗", "🪘", "📻", "💽", "💾", "📀", "📼", "🎚️", "🎛️", "🎙️", "🔊", "🔉", "🔈", "🔇", "📢", "📣", "🔔", "🔕", "🎼")
    ),
    EmojiCategory(
      "İfadeler & Duygular", "😀",
      listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "🤣", "😂", "🙂", "🙃", "😉", "😊", "😇", "🥰", "😍", "🤩", "😘", "😗", "😚", "😙",
        "😋", "😛", "😜", "🤪", "😝", "🤑", "🤗", "🤭", "🤫", "🤔", "🤐", "🤨", "😐", "😑", "😶", "😏", "😒", "🙄", "😬", "😮‍💨",
        "😌", "😔", "🤤", "😴", "😷", "🤒", "🤕", "🤢", "🤮", "🤧", "🤠", "🥳", "😎", "🤓", "🧐", "😕", "😟", "🙁", "😮", "😲",
        "😳", "🥺", "😧", "😨", "😰", "😞", "😭", "😱", "😖", "😣",
        "😓", "😩", "🥱", "😤", "😠", "😡", "🤬", "😈", "👿", "💀", "👻", "👽", "🤖", "🎃", "😺", "😸", "😹", "🐵", "🙈", "🙉", "🙊",
        "👋", "🤚", "🖐️", "✋", "🖖", "👌", "🤌", "🤏", "🤞", "🤟", "🤘", "🤙", "👈", "👉", "👆", "👇", "✊", "👊", "👏", "🙌", "👐", "🤲", "🤝", "🙏",
        "✍️", "💅", "💪", "👀", "👅", "💋", "🦸", "🧙", "🧚", "💃", "🕺"
      )
    ),
    EmojiCategory(
      "Hayvanlar & Doğa", "🐶",
      listOf(
        "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸", "🐵", "🐔", "🐧", "🐦", "🐤", "🦆",
        "🦅", "🦉", "🦇", "🐺", "🐗", "🐴", "🦄", "🐝", "🐛", "🦋", "🐌", "🐞", "🐜", "🦟", "🦗", "🕷️", "🕸️", "🐢", "🐍", "🦎",
        "🐙", "🦑", "🦐", "🦞", "🦀", "🐡", "🐠", "🐟", "🐬", "🐳", "🦈", "🐊", "🐆", "🦓", "🦍", "🦧", "🐘", "🦛", "🦏", "🐪", "🦒", "🦘", "🐃", "🐄", "🐂", "🐏", "🐑", "🐐", "🦙", "🐩", "🐕", "🐾", "🐉",
        "🌵", "🎄", "🌲", "🌳", "🌴", "🌱", "🌿", "☘️", "🍀", "🎍", "🍃", "🍂", "🍁", "🍄", "🌸", "🌷", "🌹", "🥀", "🌻", "💐",
        "🌺", "🌼"
      )
    ),
    EmojiCategory(
      "Yiyecek & İçecek", "🍎",
      listOf(
        "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐", "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🍆", "🥑",
        "🥦", "🥒", "🫑", "🥕", "🧄", "🧅", "🥔", "🥐", "🍞", "🥖", "🥨", "🥯", "🥞", "🧇", "🧀", "🍖", "🍗", "🥩", "🥓", "🍔",
        "🍟", "🍕", "🌭", "🥪", "🌮", "🌯", "🧆", "🥚", "🍳", "🍲", "🥣", "🥗", "🍿", "🧈", "🧂", "🥫", "🍱", "🍘", "🍙", "🍚",
        "🍛", "🍜", "🍝", "🍣", "🍤", "🍥", "🍡", "🥟", "🥠", "🥡", "🦪", "🍦", "🍧", "🍨", "🍩", "🍪", "🎂", "🍰", "🧁", "🥧",
        "🍫", "🍬", "🍭", "🍮", "🍯", "🍼", "🥛", "☕", "🫖", "🍵", "🍶", "🍾", "🍷", "🍸", "🍹", "🍺",
        "🍻", "🥂", "🥃", "🥤", "🧃", "🧉", "🧊", "🥢", "🍴", "🥄", "🔪"
      )
    ),
    EmojiCategory(
      "Aktiviteler & Spor", "⚽",
      listOf(
        "⚽", "🏀", "🏈", "⚾", "🥎", "🎾", "🏐", "🏉", "🥏", "🎳", "🏏", "🏑", "🏒", "🥍", "🏓", "🏸", "🥊", "🥋", "🥅", "⛳",
        "⛸️", "🎣", "🤿", "⛷️", "🛷", "🎯", "🪀", "🪁", "🎱", "🔮", "🪄", "🎮", "🕹️", "🎰", "🎲", "🧩", "🧸", "🪅", "♠️", "♥️", "♦️", "♣️", "♟️", "🎭", "🎨", "🎬"
      )
    ),
    EmojiCategory(
      "Seyahat & Yer", "🚗",
      listOf(
        "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑", "🚒", "🚐", "🚚", "🚛", "🚜", "🏍️", "🛵", "🚲", "🚏", "🎫", "⛽",
        "🚨", "🚦", "🚥", "🛑", "🚧", "⚓", "⛵", "🛶", "🚤", "🚢", "⛴️", "✈️", "🛩️", "🪂", "💺", "🚁", "🚀", "🛰️", "⏳",
        "⌚", "⏰", "⏱️", "⏲️", "☀️", "🌙", "☂️", "⚡", "❄️", "⛄", "🔥", "💧", "🌊", "⛺", "🌫️", "🌃", "🌅", "🌄", "🏙️", "🌉",
        "🌌", "🌠", "🎆", "🎇", "🌈", "🏠", "🏰", "🏟️", "🗽", "🏞️", "🎡", "🎢"
      )
    ),
    EmojiCategory(
      "Semboller & Nesneler", "💡",
      listOf(
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔", "❤️‍🔥", "❤️‍🩹", "💕", "💞", "💓", "💗", "💖", "💘", "💝", "💯",
        "💢", "💥", "💫", "💦", "💨", "💬", "💭", "💤", "✅", "☑️", "✔️", "❌", "❎", "➕", "➖", "➗", "✖️", "♾️", "💲", "™️", "©️",
        "®️", "💡", "🔦", "🕯️", "🪔", "📔", "📕", "📖", "📗", "📘", "📙", "📚", "📓", "📜", "📄", "📰", "🔖", "🏷️",
        "💰", "💵", "💶", "💷", "💳", "🧾", "📊", "✉️", "📧", "📥", "📦", "📫", "✏️", "✒️", "🖊️", "🖌️", "🖍️", "📝", "💼", "📁", "📅",
        "🗒️", "📌", "📎", "📏", "✂️", "🗑️", "🔒", "🔓", "🔑", "🔨", "🔧", "🪛", "⚙️", "🔗", "⛓️", "🧰", "🧲"
      )
    )
  )
}

@Composable
fun StickerCard(
  sticker: StudioSticker,
  modifier: Modifier = Modifier,
  isLargePreview: Boolean = false,
  onClick: (() -> Unit)? = null
) {
  val shape = RoundedCornerShape(16.dp)
  val brush = Brush.linearGradient(sticker.gradientColors)

  Surface(
    modifier = modifier
      .clip(shape)
      .then(
        if (onClick != null) {
          Modifier.clickable(
            role = Role.Button,
            onClickLabel = "${sticker.title} çıkartması gönder",
            onClick = onClick
          )
        } else Modifier
      )
      .border(1.dp, sticker.accentColor.copy(alpha = 0.45f), shape),
    shape = shape,
    color = Color.Transparent
  ) {
    Box(
      modifier = Modifier
        .background(brush)
        .padding(if (isLargePreview) 12.dp else 10.dp),
      contentAlignment = Alignment.Center
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        // Emoji avatar
        Box(
          modifier = Modifier
            .size(if (isLargePreview) 56.dp else 42.dp)
            .background(Color.Black.copy(alpha = 0.35f), CircleShape)
            .border(1.5.dp, sticker.accentColor.copy(alpha = 0.6f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = sticker.emoji,
            fontSize = if (isLargePreview) 34.sp else 22.sp
          )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
          text = sticker.title,
          color = Color.White,
          fontWeight = FontWeight.Bold,
          fontSize = if (isLargePreview) 14.sp else 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
        )

        Text(
          text = sticker.subtitle,
          color = Color.White.copy(alpha = 0.82f),
          fontSize = if (isLargePreview) 11.sp else 9.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}

/**
 * Bottom drawer for stickers and emojis in direct chat.
 * Single-tap instantly sends the sticker.
 */
@Composable
fun ChatStickerAndEmojiDrawer(
  onSendSticker: (stickerId: String) -> Unit,
  onInsertEmoji: (emoji: String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  var selectedTab by remember { mutableIntStateOf(0) } // 0: Çıkartmalar, 1: Emojiler
  var selectedCategory by remember { mutableStateOf<StickerCategory?>(null) } // null = Tümü

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .shadow(8.dp, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
      .testTag("sticker_emoji_drawer"),
    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHighest
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(bottom = 8.dp)
    ) {
      // Header & Close
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        TabRow(
          selectedTabIndex = selectedTab,
          modifier = Modifier.weight(1f),
          containerColor = Color.Transparent,
          contentColor = MaterialTheme.colorScheme.primary,
          indicator = { tabPositions ->
            if (selectedTab < tabPositions.size) {
              TabRowDefaults.SecondaryIndicator(
                Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                color = MaterialTheme.colorScheme.primary,
                height = 3.dp
              )
            }
          }
        ) {
          Tab(
            selected = selectedTab == 0,
            onClick = { selectedTab = 0 },
            modifier = Modifier.testTag("tab_stickers"),
            text = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Default.GraphicEq,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Çıkartmalar", fontWeight = FontWeight.SemiBold)
              }
            }
          )
          Tab(
            selected = selectedTab == 1,
            onClick = { selectedTab = 1 },
            modifier = Modifier.testTag("tab_emojis"),
            text = {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  Icons.Default.EmojiEmotions,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Emojiler", fontWeight = FontWeight.SemiBold)
              }
            }
          )
        }

        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .size(48.dp)
            .testTag("close_sticker_drawer_btn")
        ) {
          Icon(Icons.Default.Close, contentDescription = "Kapat")
        }
      }

      if (selectedTab == 0) {
        // Category chips: Tümü, Müzik & Stüdyo, Duygu & Sohbet
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          FilterChip(
            selected = selectedCategory == null,
            onClick = { selectedCategory = null },
            label = { Text("Tümü (16)") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.testTag("category_all_chip")
          )
          FilterChip(
            selected = selectedCategory == StickerCategory.MUSIC,
            onClick = { selectedCategory = StickerCategory.MUSIC },
            label = { Text("🎵 Müzik") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.testTag("category_music_chip")
          )
          FilterChip(
            selected = selectedCategory == StickerCategory.EMOTION,
            onClick = { selectedCategory = StickerCategory.EMOTION },
            label = { Text("💬 Duygu") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier.testTag("category_emotion_chip")
          )
        }

        val filteredStickers = remember(selectedCategory) {
          if (selectedCategory == null) StickerCatalog.STICKERS
          else StickerCatalog.STICKERS.filter { it.category == selectedCategory }
        }

        LazyVerticalGrid(
          columns = GridCells.Fixed(4),
          modifier = Modifier
            .fillMaxWidth()
            .height(230.dp)
            .padding(horizontal = 12.dp),
          contentPadding = PaddingValues(4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          items(filteredStickers, key = { it.id }) { sticker ->
            StickerCard(
              sticker = sticker,
              modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .testTag("sticker_item_${sticker.id}"),
              onClick = {
                onSendSticker(sticker.id)
                onDismiss()
              }
            )
          }
        }
      } else {
        // Emoji categories and grid
        var selectedEmojiCategoryIndex by remember { mutableIntStateOf(0) }
        val activeCategory = StickerCatalog.EMOJI_CATEGORIES.getOrElse(selectedEmojiCategoryIndex) { StickerCatalog.EMOJI_CATEGORIES[0] }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
            .padding(horizontal = 12.dp)
        ) {
          // Category selector row (WhatsApp/Instagram style)
          LazyRow(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            itemsIndexed(StickerCatalog.EMOJI_CATEGORIES, key = { _, cat -> cat.title }) { index, cat ->
              val isSelected = selectedEmojiCategoryIndex == index
              Surface(
                shape = CircleShape,
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                  .clip(CircleShape)
                  .clickable { selectedEmojiCategoryIndex = index }
                  .testTag("emoji_category_tab_$index")
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                  Text(text = cat.icon, fontSize = 16.sp)
                  if (isSelected) {
                    Text(
                      text = cat.title,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                  }
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          val distinctEmojis = remember(activeCategory.title) { activeCategory.emojis.distinct() }
          LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentPadding = PaddingValues(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            gridItemsIndexed(distinctEmojis, key = { idx, e -> "${activeCategory.title}_${idx}_$e" }) { _, emoji ->
              Box(
                modifier = Modifier
                  .size(42.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable(
                    role = Role.Button,
                    onClickLabel = "$emoji emojisi ekle",
                    onClick = { onInsertEmoji(emoji) }
                  )
                  .testTag("emoji_item_$emoji"),
                contentAlignment = Alignment.Center
              ) {
                Text(text = emoji, fontSize = 22.sp)
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Modern frosted-glass floating reaction capsule with spring scale-in animation
 * and glowing active ring for the user's selected emoji reaction.
 */
@Composable
fun MessageReactionBar(
  onSelectEmoji: (emoji: String) -> Unit,
  onDismiss: () -> Unit,
  selectedEmoji: String? = null,
  onDeleteClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier
) {
  val capsuleScale = remember { Animatable(0.76f) }
  LaunchedEffect(Unit) {
    capsuleScale.animateTo(
      targetValue = 1f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium
        )
    )
  }

  val primary = MaterialTheme.colorScheme.primary
  val secondary = MaterialTheme.colorScheme.secondary

  Surface(
    modifier = modifier
      .scale(capsuleScale.value)
      .shadow(18.dp, RoundedCornerShape(999.dp))
      .testTag("message_reaction_bar"),
    shape = RoundedCornerShape(999.dp),
    color = Color(0xDB0D1426),
    border =
      BorderStroke(
        width = 1.2.dp,
        brush =
          Brush.horizontalGradient(
            listOf(
              Color.White.copy(alpha = 0.42f),
              primary.copy(alpha = 0.65f),
              secondary.copy(alpha = 0.48f)
            )
          )
      )
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      StickerCatalog.REACTION_PRESETS.forEach { emoji ->
        GlassReactionPillItem(
          emoji = emoji,
          isSelected = selectedEmoji == emoji,
          accentColor = primary,
          onClick = {
            onSelectEmoji(emoji)
            onDismiss()
          }
        )
      }
      if (onDeleteClick != null) {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0x33EF4444))
            .clickable(
              role = Role.Button,
              onClickLabel = "Mesajı sil",
              onClick = {
                onDismiss()
                onDeleteClick()
              }
            )
            .testTag("reaction_bar_delete_btn"),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.DeleteOutline,
            contentDescription = "Mesajı sil",
            tint = Color(0xFFFCA5A5),
            modifier = Modifier.size(20.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun GlassReactionPillItem(
  emoji: String,
  isSelected: Boolean,
  accentColor: Color,
  onClick: () -> Unit
) {
  val itemScale by animateFloatAsState(
    targetValue = if (isSelected) 1.15f else 1f,
    animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium),
    label = "reaction_item_scale"
  )
  val containerColor by animateColorAsState(
    targetValue = if (isSelected) accentColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.06f),
    label = "reaction_item_bg"
  )

  Box(
    modifier = Modifier
      .size(48.dp)
      .scale(itemScale)
      .clip(CircleShape)
      .background(containerColor)
      .then(
        if (isSelected) {
          Modifier.border(
            width = 1.8.dp,
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.9f), accentColor)),
            shape = CircleShape
          )
        } else {
          Modifier
        }
      )
      .clickable(
        role = Role.Button,
        onClickLabel = "$emoji tepkisi ver",
        onClick = onClick
      )
      .testTag("reaction_preset_$emoji"),
    contentAlignment = Alignment.Center
  ) {
    Text(text = emoji, fontSize = 21.sp)
  }
}
