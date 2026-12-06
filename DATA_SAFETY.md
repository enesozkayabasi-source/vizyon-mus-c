# Google Play Data Safety Form — Vizyon Music (`com.vizyon.music`)

**App Version:** `2.9.3` (`versionCode` `8`)  
**Updated:** December 6, 2026

This guide maps **Vizyon Music**'s exact runtime behavior, permissions, Firebase architecture, and **Google AdMob (`AD_ID` + UMP)** integration to the Google Play Console **Data safety** questionnaire.

---

## 1. Overview (Data Collection & Security)

| Play Console Question | Answer | Notes |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | Required for optional Google/social features and Google AdMob ad serving. |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | All network calls (Firebase, Google AdMob / UMP, YouTube Data API v3, iTunes Search API, LRCLIB) use **HTTPS / TLS**. |
| Do you provide a way for users to request that their data is deleted? | **Yes** | In-app **Hesabı Kalıcı Sil** flow (`Profile Settings -> AccountDeletionSecurityWall`, completes within ~5 seconds) + hosted `/account-deletion` web page wipes Firebase Auth user + Firestore profile, posts, stories, DMs, requests, notifications, and local Room/DataStore state. |
| Does your app use Advertising ID (`AD_ID`)? | **Yes** | Used by Google Mobile Ads SDK (`com.google.android.gms:play-services-ads`) for Native & Interstitial ad serving, frequency capping, and invalid-traffic prevention. |
| Does your app contain ads? | **Yes** | Social Feed Native Advanced cards (every 5 posts) & Interstitial ads (every 5 track changes, with YouTube playback paused). |

---

## 2. Data Types Collected / Shared (Play Console Categories)

### A. Personal Info
- **Name** (Görünen Ad & `@handle`) — **Optional** (user-entered during onboarding or Profile Edit).
  - *Purpose:* App functionality, Account management, Social profile display.
  - *Shared with third parties:* Only displayed to other Vizyon Music users when `discoverable` is enabled in Firestore `publicProfiles`.
- **Email Address** — **Optional** (collected only if user signs in with Google Sign-In via Jetpack `CredentialManager`).
  - *Purpose:* Account management & cross-device cloud backup authentication.
- **User IDs** (Firebase Auth UID / sanitized handle ID) — **Optional** (only for signed-in cloud features).
  - *Purpose:* App functionality, account management, social follow/DM/request routing, moderation reports, and blocking.

### B. Photos and Videos
- **Photos** (Profile Avatar & optional 24-hour Music Story card share PNG) — **Optional**.
  - Selected exclusively via zero-permission **Android Photo Picker** (`ActivityResultContracts.PickVisualMedia`). No `READ_MEDIA_IMAGES` or `READ_EXTERNAL_STORAGE` permission is requested.
  - *Purpose:* App functionality (displaying user avatar alongside posts, stories, and direct chats).

### C. Audio Files
- **Voice or sound recordings** (Direct Message Voice Clips, max 30 seconds `.m4a` AAC) — **Optional**.
  - Recorded strictly on-demand when the user taps the microphone button in a Direct Message thread (`Manifest.permission.RECORD_AUDIO`).
  - Includes a local preview/play/discard step before sending.
  - *Purpose:* App functionality (Direct messaging & message requests between users).

### D. Messages
- **Other in-app messages** (Direct chat text messages, message requests, story notes, post comments, fan lounge messages) — **Optional**.
  - *Purpose:* App functionality & social interaction.
  - Users can delete individual messages, entire chat threads, or their own posts/stories at any time.

### E. App Activity & App Info / Performance (Includes AdMob SDK)
- **In-app search history / Recent tracks / Favorites / Playlists** — Stored locally in Room/DataStore and optionally synced to Firestore when signed in.
- **Blocked users list & User safety reports** — Used strictly for safety, abuse prevention, and user-controlled moderation.
- **App interactions, Crash logs & Diagnostics (Google AdMob SDK):**
  - *Collected & Shared (SDK):* Ad impression/click interactions and SDK performance diagnostics.
  - *Purposes:* Advertising or marketing, Analytics, Fraud prevention, security, and compliance.

### F. Device or Other IDs (AdMob `AD_ID` + Optional FCM Token)
- **Advertising ID (`AD_ID`):**
  - *Collected & Shared:* Automatically handled by Google Mobile Ads SDK (`com.google.android.gms.permission.AD_ID`), subject to user consent via **Google UMP** in EEA/UK/applicable regions.
  - *Purposes:* Advertising or marketing, Analytics, Fraud prevention, security, and compliance.
- **Firebase Cloud Messaging (FCM) Registration Token** (`fcmToken`) — **Optional** (only stored when signed in and **Anlık Bildirimler** + `POST_NOTIFICATIONS` are enabled).
  - *Purpose:* App functionality (high-priority Data-Only FCM delivery with inline **Yanıtla** and **✓✓ Okundu İşaretle**).
  - *Lifecycle:* Automatically cleared on sign-out, push toggle disable, or **Hesabı Kalıcı Sil**.

---

## 3. Permissions & Justification

| Permission | Protection Level | When Requested | Purpose |
|---|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Normal | Install-time | Music catalog, lyrics, video playback, cloud sync, FCM & AdMob |
| `com.google.android.gms.permission.AD_ID` | Normal | Install-time (via AdMob SDK) | Google AdMob ad serving, attribution & fraud prevention |
| `POST_NOTIFICATIONS` | Runtime (API 33+) | On user toggle or notification setup | Delivers follow, like, comment, story, DM, and request alerts |
| `RECORD_AUDIO` | Runtime | Only when tapping mic in DM thread | Records <=30s AAC voice messages with preview before send |

**Foreground Services & Architecture (v2.9.3 / `versionCode` 8):**
- **Zero persistent foreground services:** Vizyon Music does **not** use `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `RECEIVE_BOOT_COMPLETED`, or `WAKE_LOCK`.

**Removed / Never Requested Permissions:**
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `ACCESS_FINE_LOCATION`, `CAMERA`.

---

## 4. Security & Policy Practices Implemented
- **YouTube + AdMob Separation:** Video playback pauses before any Interstitial ad displays, and resumes cleanly upon dismissal; no ads overlay the YouTube IFrame video surface.
- **Vault Lock Protection:** Passcodes are hashed using **SHA-256 + per-user cryptographic salt** (`PasscodeSecurityHelper`).
- **Age Gate (13+) & UMP GDPR Consent:** 13+ age gate during onboarding plus Google UMP consent form and in-app **Reklam Gizlilik Tercihleri** controls.
- **R8 Shrinking & Obfuscation:** Enabled in release builds (`isMinifyEnabled = true`, `isShrinkResources = true`).
