# Vizyon Music — Google Play Console & AdMob Yayın Paketi (`v2.9.3` / `versionCode 8`)

Bu dosya; **Google Play Console** inceleme sürecinde gereken tüm beyanları, **AdMob kurulum adımlarını**, mağaza giriş metinlerini, `R8 mapping` / `.aab` çıktı adımlarını ve 7/24 ücretsiz bildirim + gizlilik + `app-ads.txt` sunucu kurulumunu tek pakette sunar.

---

## 1. Uygulama Kimliği, Sürüm ve Teknik Uyumluluk
- **Uygulama Adı (`app_name`)**: `Vizyon Music` (12 karakter, 30 karakter sınırının altında)
- **Paket Adı (`applicationId`)**: `com.vizyon.music`
- **Sürüm Kodu (`versionCode`)**: `8`
- **Sürüm Adı (`versionName`)**: `2.9.3`
- **Min / Target / Compile SDK**: `24` / `36` / `36`
- **Yönelim Kilidi (Portrait-Only)**: Tüm telefon, katlanabilir ve tablet ekranlarda dikey (`portrait`) mod kilitlidir.
- **Google AdMob & UMP Rıza Sistemi**:
  - **Akış İçi Özel Native Kart**: Sosyal Akış (`Akış` ve `Takip`) içinde her 5 gönderide bir tema renkleriyle uyumlu cam tasarımlı `NativeAdView` kartı görünür (`Reklam` rozeti + `AdChoices` + `MediaView` zorunluluklarıyla %100 uyumlu).
  - **5 Şarkıda Bir Geçiş Reklamı**: 5. parça değişiminde YouTube oynatıcısı duraklatılır, AdMob Geçiş Reklamı gösterilir ve reklam kapatılınca seçilen şarkı kaldığı yerden/hedef formda çalmaya devam eder.
  - **UMP (GDPR)**: Avrupa/EEA/BK bölgelerinde rıza formu açılır ve Profil -> Hakkında & Gizlilik altında *Reklam Gizlilik Tercihleri* sunulur.
- **R8 Kod Küçültme & Kaynak Sıkıştırma**: `release` derlemelerinde `isMinifyEnabled = true` ve `isShrinkResources = true` aktiftir.
- **Reklam Kimliği (`AD_ID`)**: AdMob SDK gereği manifest içinde etkindir (`Play Console -> Advertising ID` formunda **Yes** olarak beyan edilmelidir).

---

## 2. AdMob ID'lerini Bulma, Secrets Girişi ve `app-ads.txt` (Adım Adım)

### Adım A — `ADMOB_APP_ID` Bulma
1. [admob.google.com](https://admob.google.com) -> **Sol Menü → Uygulamalar → Uygulama Ekle** -> **Android** -> henüz mağazada yayınlamadıysan **Hayır** -> Adı: `Vizyon Music`.
2. Çıkan ekrandaki (veya **Sol Menü → Uygulamalar → Tüm uygulamaları görüntüle → Vizyon Music → Uygulama ayarları** altındaki) **`~` işaretli** kodu kopyala:
   - Örnek: `ca-app-pub-1234567890123456~9876543210` -> Bu senin **`ADMOB_APP_ID`** değerin.

### Adım B — 2 Reklam Birimi ID'sini Bulma
**Sol Menü → Uygulamalar → Vizyon Music → Reklam birimleri → Reklam birimi ekle** kısmından şu ikisini oluştur:
1. **Yerel gelişmiş (`Native advanced`)** -> Adı: `Akış İçi Kart` -> Oluştur -> **`/` işaretli** kodu kopyala -> **`ADMOB_NATIVE_AD_UNIT_ID`**
2. **Geçiş (`Interstitial`)** -> Adı: `5 Şarkı Geçişi` -> Oluştur -> **`/` işaretli** kodu kopyala -> **`ADMOB_INTERSTITIAL_AD_UNIT_ID`**

### Adım C — AI Studio Secrets & `.env` Girişi
- AI Studio **Secrets** paneline (ve yerel `.aab` derlerken proje kökündeki `.env` dosyasına) şu 3 anahtarı gir:
  - `ADMOB_APP_ID=...` (`~` işaretli olan)
  - `ADMOB_NATIVE_AD_UNIT_ID=...` (`/` işaretli Yerel Gelişmiş ID)
  - `ADMOB_INTERSTITIAL_AD_UNIT_ID=...` (`/` işaretli Geçiş ID)
*(Not: `BuildConfig.DEBUG` derlemelerinde uygulama güvenlik gereği otomatik Google Test ID'lerini kullanır; canlı ID'ler yalnızca Release `.aab`/APK derlemelerinde devreye girer.)*

### Adım D — `app-ads.txt` ve GDPR Rıza Mesajı
1. `admob.google.com` -> **Uygulamalar → Tüm uygulamaları görüntüle → `app-ads.txt`** sekmesi -> **"app-ads.txt dosyasını nasıl kurarsınız?"** kısmındaki satırı kopyala (`google.com, pub-..., DIRECT, f08c47fec0942fa0`).
2. Render'daki `fcm-worker` servisinin **Environment** sekmesinde `ADMOB_APP_ADS_TXT` değişkenine bu satırı yapıştır (`https://<SENIN-RENDER-URL>/app-ads.txt` otomatik yayınlanır).
3. Play Console -> **Store settings (Mağaza ayarları) -> Website** kutusuna `https://<SENIN-RENDER-URL>` adresini yaz.
4. `admob.google.com` -> **Gizlilik ve mesajlaşma → Avrupa yönetmelikleri (GDPR) → Oluştur** diyerek `Vizyon Music` için rıza mesajını yayınla (Gizlilik URL'si: `https://<SENIN-RENDER-URL>/privacy`).

---

## 3. 7/24 Ücretsiz Push Sunucusu + Yasal Sayfalar (`fcm-worker`)

Render (**Root Directory**: `fcm-worker`, **Runtime**: `Docker`, **Free**) Environment Variables:
- `FIREBASE_SERVICE_ACCOUNT_JSON`: Firebase Console -> Service Accounts -> Generate new private key JSON'ı
- `PRIVACY_CONTACT_EMAIL`: `enesozkayabasi@gmail.com`
- `FIRESTORE_DATABASE_ID`: `ai-studio-android-vizyonmu-95f9d1d0-40a5-423e-9c63-5985bfe0fd3c`
- `ADMOB_APP_ADS_TXT`: AdMob panelinden aldığın `app-ads.txt` satırı

Sunulan uç noktalar: `/privacy`, `/account-deletion`, `/terms`, `/app-ads.txt`, `/wake`, `/health`.

---

## 4. Google Play Console Mağaza Girişi (Kopyala & Yapıştır)

### Kısa Açıklama (`tr-TR`, maks. 80 karakter)
```text
Keşfet, paylaş, dinle: Senkron şarkı sözleri, müzik hikayeleri ve anlık sohbet.
```

### Tam Açıklama (`tr-TR`)
```text
Vizyon Music; Türkçe ve global müzik keşfini, senkronize şarkı sözlerini, çoklu müzik hikayelerini, kişiselleştirilmiş zevk motorunu ve dinleyiciler arası güvenli anlık sohbeti tek bir hızlı stüdyoda birleştirir.

Öne Çıkan Özellikler:
• Keşfet ve Ara: iTunes müzik kataloğu ve resmi YouTube IFrame oynatıcı entegrasyonu ile sevdiğin parçaları ve sanatçıları keşfet.
• Kesintisiz Mini Video Oynatıcı: Sohbet ederken veya gezinirken mini oynatıcıdaki İleri/Oynat kontrollerini tam ekrana geçmeden kompakt formda kullan.
• Kişiselleştirilmiş Zevk Motoru: Tür tercihlerin ve dinleme geçmişin harmanlanarak sana özel Keşfet akışı oluşturulur.
• Gerçek Zamanlı Şarkı Sözleri: Dinlediğin parçayla eşzamanlı akan senkron şarkı sözlerini takip et.
• Çoklu Müzik Hikayeleri: Favori parçalarını 24 saatlik görsel hikaye kartları olarak paylaş ve topluluk akışında etkileşim kur.
• Kitaplık & Bulut Yedeği: Favorilerin, çalma listelerin ve dinleme geçmişin isteğe bağlı Google hesabınla senkronize edilir.
• Birebir Sohbet & Güvenlik: Metin, şarkı veya <=30 sn sesli mesaj gönder. Mesajları herkes için sil, kullanıcıları tek dokunuşla engelle veya şikayet et.
```

### Sürüm Notları (`v2.9.3` / `versionCode 8` — `tr-TR` & `en-US`)
```text
tr-TR:
• Sosyal Akış içine tema ile uyumlu özel tasarımlı reklam kartları ve her 5 şarkı değişiminde oynatıcıyı duraklatarak açılan geçiş reklamı eklendi.
• Google UMP (GDPR) gizlilik rıza yönetimi ve Reklam Gizlilik Tercihleri desteği eklendi.
• Sürüm numarası ve Play Console Veri Güvenliği / app-ads.txt uyumluluğu güncellendi.

en-US:
• Added theme-matched custom Native Ad cards inside the Social Feed and a 5-track Interstitial ad flow that safely pauses playback.
• Integrated Google UMP privacy consent and Ad Privacy Preferences.
• Updated Data Safety disclosures and app-ads.txt hosting support.
```

---

## 5. Play Console Politika & App Content Beyanları (AdMob Güncel)

- **Ads (Reklamlar)**: **Yes, my app contains ads**
- **Advertising ID (`AD_ID`)**: **Yes** -> Amaçlar: *Advertising or marketing*, *Analytics*, *Fraud prevention, security, and compliance*
- **Data Safety**: `DATA_SAFETY.md` dosyasıyla birebir uyumlu (*Name, Email, User IDs, Photos, Audio recordings, In-app messages, App interactions, Diagnostics, Device or other IDs [AD_ID + FCM]*)
- **App Access (İnceleme Ekibi Talimatı)**:
```text
1. Guest / Local Mode: Launch the app, confirm age (13+), complete onboarding without Google Sign-In, and browse Discover, Search, YouTube IFrame playback, Lyrics, and Library immediately.
2. Social & Cloud Features: Sign in with Google on Step 2 or Profil -> Google ile Bağlan using the provided test Google account.
3. Ads Behavior: Native ads appear every 5 posts in Social Feed; Interstitial ads appear after 5 track switches with YouTube playback automatically paused until the ad closes.
4. Safety & Account Deletion: Block/Report controls exist across posts, stories, profiles, and chats. Full permanent deletion is under Profil -> Ayarlar -> Hesabı Kalıcı Sil.
```
- **Content Rating (IARC)** & **Target Audience**: Hedef kitle `13+`, derecelendirme `12+ / Teen` (UGC + Engelle/Şikayet Et mevcut).
- **İzinler**: `INTERNET`, `ACCESS_NETWORK_STATE`, `AD_ID`, `POST_NOTIFICATIONS` (API 33+), `RECORD_AUDIO` (isteğe bağlı donanım, sohbette mikrofona basınca istenir). Fotoğraf seçimi sıfır izinli Android Photo Picker ile yapılır.

---

## 6. İmzalı `.aab` ve `R8 mapping` Çıktısı Alma
```bash
gradle :app:bundleRelease
```
- Çıktı: `app/build/outputs/bundle/release/app-release.aab`
- R8 Deobfuscation dosyası: `app/build/outputs/mapping/release/`
