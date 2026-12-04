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

enum class ChatWallpaperCategory(val label: String) {
  ALL("Tümü"),
  MINIMAL_GLASS("Minimal & Cam"),
  FLUID_SILK("Akışkan İpek"),
  ARCHITECTURAL_ACOUSTIC("Mimari & Akustik"),
  LIGHT_PRISM("Işık & Prizma")
}

enum class ChatBackgroundTheme(
  val label: String,
  val subtitle: String,
  val category: ChatWallpaperCategory,
  val startColorHex: Long,
  val endColorHex: Long,
  val accentColorHex: Long,
  val lightStartColorHex: Long,
  val lightEndColorHex: Long,
  val lightAccentColorHex: Long,
  val isDarkBackdrop: Boolean = true
) {
  STUDIO_DEFAULT(
    label = "Stüdyo Akış",
    subtitle = "Dinamik tema armonisi",
    category = ChatWallpaperCategory.MINIMAL_GLASS,
    startColorHex = 0xFF0A1326,
    endColorHex = 0xFF132447,
    accentColorHex = 0xFF2979FF,
    lightStartColorHex = 0xFFF3F6FC,
    lightEndColorHex = 0xFFE5ECF9,
    lightAccentColorHex = 0xFF2979FF,
    isDarkBackdrop = true
  ),
  AMOLED_STARS(
    label = "Saf Obsidyen",
    subtitle = "Minimal mikro yıldız",
    category = ChatWallpaperCategory.MINIMAL_GLASS,
    startColorHex = 0xFF03050A,
    endColorHex = 0xFF0A111D,
    accentColorHex = 0xFF38BDF8,
    lightStartColorHex = 0xFFF1F5FB,
    lightEndColorHex = 0xFFE3EBF6,
    lightAccentColorHex = 0xFF0284C7,
    isDarkBackdrop = true
  ),
  TOPOGRAPHIC_MATTE(
    label = "Topografi",
    subtitle = "İnce izohips katmanları",
    category = ChatWallpaperCategory.MINIMAL_GLASS,
    startColorHex = 0xFF0B111C,
    endColorHex = 0xFF172235,
    accentColorHex = 0xFF60A5FA,
    lightStartColorHex = 0xFFF5F6FA,
    lightEndColorHex = 0xFFE7ECF5,
    lightAccentColorHex = 0xFF3B82F6,
    isDarkBackdrop = true
  ),
  AURORA_WAVE(
    label = "İpek Aurora",
    subtitle = "Kuzey ışıkları kurdelesi",
    category = ChatWallpaperCategory.FLUID_SILK,
    startColorHex = 0xFF061B1A,
    endColorHex = 0xFF0D3331,
    accentColorHex = 0xFF2DD4BF,
    lightStartColorHex = 0xFFECFAF7,
    lightEndColorHex = 0xFFD9F3EE,
    lightAccentColorHex = 0xFF0D9488,
    isDarkBackdrop = true
  ),
  OCEAN_DEPTH(
    label = "Okyanus Cam",
    subtitle = "Derinlik mercek halkaları",
    category = ChatWallpaperCategory.FLUID_SILK,
    startColorHex = 0xFF041627,
    endColorHex = 0xFF0A3254,
    accentColorHex = 0xFF38BDF8,
    lightStartColorHex = 0xFFEDF6FD,
    lightEndColorHex = 0xFFD9ECFA,
    lightAccentColorHex = 0xFF0284C7,
    isDarkBackdrop = true
  ),
  SUNSET_VINYL(
    label = "Altın İpek",
    subtitle = "Şampanya ve mercan tülü",
    category = ChatWallpaperCategory.FLUID_SILK,
    startColorHex = 0xFF1D0D1A,
    endColorHex = 0xFF3B192B,
    accentColorHex = 0xFFFB7185,
    lightStartColorHex = 0xFFFCF3F4,
    lightEndColorHex = 0xFFF7E2E6,
    lightAccentColorHex = 0xFFE11D48,
    isDarkBackdrop = true
  ),
  EMERALD_PULSE(
    label = "Akustik Dalga",
    subtitle = "Harmonik frekans ağı",
    category = ChatWallpaperCategory.ARCHITECTURAL_ACOUSTIC,
    startColorHex = 0xFF051813,
    endColorHex = 0xFF0C3227,
    accentColorHex = 0xFF10B981,
    lightStartColorHex = 0xFFEEFBF5,
    lightEndColorHex = 0xFFD9F5E8,
    lightAccentColorHex = 0xFF059669,
    isDarkBackdrop = true
  ),
  RETRO_SYNTHWAVE(
    label = "Lazer Ufuk",
    subtitle = "İnce perspektif düzlemi",
    category = ChatWallpaperCategory.ARCHITECTURAL_ACOUSTIC,
    startColorHex = 0xFF140924,
    endColorHex = 0xFF2B1147,
    accentColorHex = 0xFFE879F9,
    lightStartColorHex = 0xFFF8F1FC,
    lightEndColorHex = 0xFFEEDDF8,
    lightAccentColorHex = 0xFFA855F7,
    isDarkBackdrop = true
  ),
  CLUB_STROBE(
    label = "Prizma Işık",
    subtitle = "Kırılmalı sahne hüzmesi",
    category = ChatWallpaperCategory.LIGHT_PRISM,
    startColorHex = 0xFF0F0822,
    endColorHex = 0xFF22134A,
    accentColorHex = 0xFFA855F7,
    lightStartColorHex = 0xFFF5F2FD,
    lightEndColorHex = 0xFFE8E0FA,
    lightAccentColorHex = 0xFF7C3AED,
    isDarkBackdrop = true
  ),
  CYBERPUNK_NEON(
    label = "Siber Kafes",
    subtitle = "Kristal diyagonal ızgara",
    category = ChatWallpaperCategory.LIGHT_PRISM,
    startColorHex = 0xFF080D1F,
    endColorHex = 0xFF181038,
    accentColorHex = 0xFF00F5D4,
    lightStartColorHex = 0xFFEEFAFC,
    lightEndColorHex = 0xFFDDF3F7,
    lightAccentColorHex = 0xFF0891B2,
    isDarkBackdrop = true
  ),
  CUSTOM_PHOTO(
    label = "Özel Fotoğraf",
    subtitle = "Galeriden seçilen görsel",
    category = ChatWallpaperCategory.MINIMAL_GLASS,
    startColorHex = 0xFF080E1C,
    endColorHex = 0xFF141E33,
    accentColorHex = 0xFF38BDF8,
    lightStartColorHex = 0xFFF2F5FA,
    lightEndColorHex = 0xFFE4EBF7,
    lightAccentColorHex = 0xFF2979FF,
    isDarkBackdrop = true
  );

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
