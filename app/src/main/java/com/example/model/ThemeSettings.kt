package com.example.model

enum class AppThemeMode(val label: String, val subtitle: String) {
  SYSTEM("Sistem", "Cihaz ayarını takip et"),
  LIGHT("Aydınlık", "Gündüz stüdyo teması"),
  DARK("Karanlık", "Obsidyen stüdyo modu"),
  NIGHT_AMOLED("Gece Modu", "Saf siyah AMOLED tasarruf")
}

enum class AppLanguage(
  val label: String,
  val subtitle: String,
  val itunesCountry: String,
  val badge: String
) {
  TURKISH("Türkçe", "Türkiye müzik kataloğu & Türkçe arayüz", "TR", "TR"),
  ENGLISH("English", "Global & US catalog focus", "US", "EN"),
  BILINGUAL("TR & Global", "Türkçe ve uluslararası karma seçki", "TR", "TR/EN")
}

enum class AccentPalette(
  val label: String,
  val primaryHex: Long,
  val secondaryHex: Long,
  val hexString: String
) {
  VIZYON_BLUE("Vizyon Mavi", 0xFF2979FF, 0xFF38BDF8, "#2979FF"),
  CYAN("Buz Turkuaz", 0xFF00B4D8, 0xFF60A5FA, "#00B4D8"),
  VIOLET("Gece Moru", 0xFF8B5CF6, 0xFF38BDF8, "#8B5CF6"),
  CORAL("Mercan Ateşi", 0xFFFB7185, 0xFFF59E0B, "#FB7185"),
  EMERALD("Stüdyo Yeşil", 0xFF1ED760, 0xFF38BDF8, "#1ED760")
}

enum class CornerDensity(val label: String, val cardCornerDp: Int) {
  SHARP("Keskin", 10),
  BALANCED("Dengeli", 20),
  PILL("Yumuşak", 28)
}

enum class ChatPrivacy(val label: String, val subtitle: String) {
  PUBLIC("Herkes (Açık DM)", "Tüm Vizyon dinleyicileri sana doğrudan mesaj gönderebilir"),
  FOLLOWERS_ONLY("Yalnızca Takip Ettiklerim", "Sadece takip ettiğin kişiler sana mesaj gönderebilir");

  companion object {
    fun fromRaw(raw: String?): ChatPrivacy =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PUBLIC
  }
}

enum class ChatBackgroundTheme(
  val label: String,
  val startColorHex: Long,
  val endColorHex: Long,
  val accentColorHex: Long,
  val isDarkBackdrop: Boolean = true
) {
  STUDIO_DEFAULT("Stüdyo Camı", 0xFF0A1224, 0xFF162544, 0xFF2979FF, true),
  AMOLED_STARS("Saf AMOLED", 0xFF030508, 0xFF0D1322, 0xFF38BDF8, true),
  OCEAN_DEPTH("Okyanus Derin", 0xFF051829, 0xFF0B3553, 0xFF00B4D8, true),
  SUNSET_VINYL("Gün Batımı", 0xFF230C1B, 0xFF531D28, 0xFFFB7185, true),
  AURORA_WAVE("Neon Aurora", 0xFF071D1A, 0xFF0D3B34, 0xFF1ED760, true),
  CYBERPUNK_NEON("Cyberpunk Neon", 0xFF120326, 0xFF2A0845, 0xFF00F5D4, true),
  RETRO_SYNTHWAVE("Retro Dalga", 0xFF1A0A2A, 0xFF3D1255, 0xFFFF2A85, true),
  CLUB_STROBE("Gece Kulübü", 0xFF06060F, 0xFF151530, 0xFF7928CA, true),
  EMERALD_PULSE("Zümrüt Nabız", 0xFF031A14, 0xFF0A3327, 0xFF10B981, true),
  CUSTOM_PHOTO("Özel Fotoğraf", 0xFF080E1C, 0xFF141E33, 0xFF38BDF8, true);

  companion object {
    fun fromRaw(raw: String?): ChatBackgroundTheme =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STUDIO_DEFAULT
  }
}

enum class ChatBubbleStyle(val label: String, val description: String) {
  ADAPTIVE_GLASS("Stüdyo Cam", "Arka plana göre kontrastı otomatik ayarlar"),
  NEON_BORDER("Neon Çerçeve", "İnce parlak tema çizgileriyle net ayrım"),
  SOFT_MATTE("Yumuşak Mat", "Göz yormayan mat yüzey ve yüksek okunurluk"),
  STUDIO_GRADIENT("Stüdyo Gradyan", "Giden balonlarda çok tonlu stüdyo geçişi");

  companion object {
    fun fromRaw(raw: String?): ChatBubbleStyle =
      entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ADAPTIVE_GLASS
  }
}

const val DISCOVER_AUTO_REFRESH_INTERVAL_MS: Long = 60L * 60L * 1000L

data class AppAppearanceConfig(
  val themeMode: AppThemeMode = AppThemeMode.NIGHT_AMOLED,
  val accentPalette: AccentPalette = AccentPalette.VIZYON_BLUE,
  val cornerDensity: CornerDensity = CornerDensity.BALANCED,
  val preferredLanguage: AppLanguage = AppLanguage.TURKISH,
  val defaultStoryTheme: StoryCardTheme = StoryCardTheme.NEON_WAVE,
  val chatPrivacy: ChatPrivacy = ChatPrivacy.PUBLIC,
  val chatBackgroundTheme: ChatBackgroundTheme = ChatBackgroundTheme.STUDIO_DEFAULT,
  val chatBubbleStyle: ChatBubbleStyle = ChatBubbleStyle.ADAPTIVE_GLASS,
  val customChatWallpaperPath: String = "",
  val shareListeningActivity: Boolean = true,
  val compactCards: Boolean = false,
  val onboardingCompleted: Boolean = false,
  val ageVerified: Boolean = false,
  val favoriteGenres: List<String> = emptyList(),
  val localAvatarPath: String = "",
  val cloudAvatarDataUrl: String = "",
  val notificationsEnabled: Boolean = true,
  val lastCatalogRefreshMs: Long = 0L,
  val rememberMe: Boolean = true,
  val lockOnLaunch: Boolean = false,
  val hasVaultPasscode: Boolean = false,
  val requireFollowApproval: Boolean = false,
  val backgroundNotifServiceEnabled: Boolean = true,
  val notifPermissionPrompted: Boolean = false
)
