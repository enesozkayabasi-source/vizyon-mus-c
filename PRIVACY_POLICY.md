# Privacy Policy — Vizyon Music

**Effective Date:** December 6, 2026  
**Application ID:** `com.vizyon.music` (`2.9.3` / `versionCode` 8)

Vizyon Music ("we", "our", "the App") respects your privacy and is designed with data minimization, on-device storage options, and transparent user control.

---

## 1. Data We Collect & How It Is Used

### 1.1 Optional Profile & Account Data
- **Device-Only Mode:** You can browse music, manage local playlists/favorites, and customize themes completely without creating an account. Preferences and local data remain on your device via Room and Jetpack DataStore.
- **Google Cloud Sync (Optional):** If you choose to sign in with Google (via Android Jetpack `CredentialManager` and Firebase Authentication), we store your Firebase UID, email address, display name, `@handle`, bio, profile photo, favorites, playlists, theme preferences, and recent tracks in Google Cloud Firestore to provide cross-device backup and social features.

### 1.2 Social, Messaging & Voice Clips
- When signed in and using social features, we store your shared activity posts, 24-hour music stories, follow connections, follow/message requests, direct text messages, and optional **voice messages** (AAC `.m4a`, maximum 30 seconds).
- **Microphone Access (`RECORD_AUDIO`):** Requested **only** when you explicitly press the record button inside a direct message thread. Recordings are previewed locally so you can listen, discard, or send.
- **Photo Selection:** Profile photos are selected through Android's zero-permission **Photo Picker** (`PickVisualMedia`). Vizyon Music never requests broad access to your device photo/video library.

### 1.3 User Safety, Blocking & Reporting
- You can block any user to immediately hide their profile, posts, stories, and direct messages, and you can unblock them anytime from **Hakkında & Gizlilik -> Engellenen Kullanıcılar**.
- You can submit user/content safety reports (`USER`, `POST`, `STORY`). Report records contain the reporter UID, reported target, category, and optional note for moderation review.

### 1.4 Real-Time Notifications & Push Delivery (FCM)
- With `POST_NOTIFICATIONS` permission and notifications enabled, Vizyon Music delivers alerts immediately via Cloud Firestore snapshot listeners while the app is open, and via high-priority **Data-Only Firebase Cloud Messaging (FCM)** (`VizyonFirebaseMessagingService`) when the app is in the background or closed.
- Notification shade inline **Yanıtla** replies and **Okundu İşaretle** actions (`VizyonNotificationActionReceiver`) are sent only upon direct user interaction and update your authenticated thread/read state in Firestore.
- When **Anlık Bildirimler** is enabled for a signed-in user, the app stores your device FCM registration token (`fcmToken`) in your private Firestore profile. If configured, a non-PII `/wake` HTTP ping wakes the notification worker without transmitting user or message data. Toggling notifications off, signing out, or deleting your account removes this token. Vizyon Music does not run persistent foreground background services or boot receivers.

### 1.5 Advertising & Consent (Google AdMob & UMP)
- Vizyon Music displays Google AdMob Native Advanced cards inside the Social Feed and Interstitial ads after every 5 track changes (pausing video playback while the ad is shown).
- Google Mobile Ads SDK may process the Google Advertising ID (`com.google.android.gms.permission.AD_ID`), IP address / coarse location, ad interaction events, and crash/diagnostic telemetry strictly for ad delivery, frequency capping, attribution, and fraud prevention.
- For users in the EEA/UK and applicable regions, Google **User Messaging Platform (UMP)** presents a consent dialog on startup, and privacy choices remain accessible inside **Profil -> Hakkında & Gizlilik -> Reklam Gizlilik Tercihleri**.

---

## 2. Third-Party Services & APIs
Vizyon Music uses the following services strictly for core app functionality and ad delivery:
- **Firebase Authentication, Cloud Firestore & Firebase Cloud Messaging (FCM):** Account sign-in, cloud backup, real-time social feed, requests, direct messages, and optional push notification delivery.
- **Google AdMob & Google User Messaging Platform (UMP):** Native and interstitial ads with regional GDPR/EEA consent management.
- **YouTube Data API v3 & Official YouTube IFrame Player:** Legal music video playback inside the embedded foreground player.
- **iTunes Search API & LRCLIB:** Music metadata catalog and time-synced lyrics.

Vizyon Music **never** sells your personal profile data or private messages.

---

## 3. Data Security
- All network communications use **HTTPS / TLS** encryption in transit.
- Optional **Studio Security Vault** passcodes are salted and hashed with **SHA-256** and verified before any passcode change or unlock.
- Release builds are compiled with **R8 code obfuscation & resource shrinking**.

---

## 4. Data Retention & Account Deletion
- You can delete individual chat messages, entire chat threads, your posts, and your stories inside the app.
- To permanently delete your entire account and associated data:
  1. Open **Profil -> Profil Ayarları -> Hesabı Kalıcı Sil**.
  2. Confirm re-authentication if required and complete the security confirmation.
  3. All local Room/DataStore databases and Firestore user records, posts, stories, requests, notifications, messages, and authentication credentials are permanently deleted within ~5 seconds.
- If you no longer have access to the app, email `enesozkayabasi@gmail.com` from your registered address with subject `"Vizyon Music Hesap Silme Talebi"` (processed within 7 days).

---

## 5. Children's Privacy
Vizyon Music is intended for users aged **13 and older** (`13+` onboarding age verification). We do not knowingly collect personal information from children under 13.

---

## 6. Contact
For privacy questions, data-deletion requests, or repository inquiries, please email `enesozkayabasi@gmail.com` or visit the hosted `/privacy`, `/account-deletion`, and `/app-ads.txt` endpoints.
