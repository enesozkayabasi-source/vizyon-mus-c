# Vizyon Müzik — 0 TL Bulut FCM İşçisi & Play Console Yasal Sayfalar

Bu Docker tabanlı Node.js servisi, Firebase **Spark (ücretsiz)** planında `users/{recipientId}/notifications/{notificationId}` koleksiyon grubunu gerçek zamanlı dinleyerek uygulama tamamen kapalıyken dahi yüksek öncelikli **Data-Only FCM HTTP v1** bildirimlerini gönderir (böylece Android `VizyonFirebaseMessagingService` doğrudan uyanır ve `MessagingStyle` + özel bildirim sesi + hızlı yanıt eylemleri çalışır).

Ayrıca Google Play Console için zorunlu olan herkese açık HTTPS sayfalarını ve uyku giderici taramayı aynı servis içinde barındırır:
- `/health` → Canlı dinleyici durumu, gönderim/hata sayaçları ve varsa eksik indeks bağlantısı
- `/wake` → Render uyandıktan sonra uyku sırasında birikmiş tüm `sent=false` bildirimleri anında tarar ve gönderir
- `/privacy` (ve `/privacy-policy`) → Google Play **Privacy Policy URL**
- `/account-deletion` → Google Play **Account Deletion URL**
- `/terms` → Kullanım Koşulları

## 3 Adımda 0 TL Kalıcı Bulut Kurulumu (Bilgisayar Açık Kalmadan)

1. **Firebase Service Account JSON Al:**
   - Firebase Console → Project Settings (`gen-lang-client-0103909720`) → **Service accounts** → **Generate new private key**.
   - İndirdiğin JSON içeriğinin tamamını kopyala (veya tek satır yap).

2. **Ücretsiz Docker Web Servisini Aç (Render veya Hugging Face Spaces):**
   - **Render Free Tier**: `render.yaml` veya **New Web Service (Docker, Root Directory: `fcm-worker`)** seç → Environment Variables içine `FIREBASE_SERVICE_ACCOUNT_JSON` (Service Account JSON metni) ekle → Deploy.
   - **Hugging Face Spaces (Kredi Kartsız 0 TL)**: Yeni Docker Space oluştur → `fcm-worker/` içindeki `Dockerfile`, `package.json`, `index.js` dosyalarını yükle → Space **Settings → Variables & Secrets** altına `FIREBASE_SERVICE_ACCOUNT_JSON` Secret'ını ve `PORT=7860` ekle.

3. **Render Uyku Koruması (Kritik) & İndeks Doğrulama:**
   - **Önemli (Render Free Plan)**: Render ücretsiz web servisleri 15 dakika HTTP trafiği almadığında otomatik uykuya geçer ve dinleyici durur. 7/24 kesintisiz bildirim için [UptimeRobot](https://uptimerobot.com/) veya [cron-job.org](https://cron-job.org/) üzerinden her **5 dakikada bir** `https://<senin-servis-adresin>.onrender.com/wake` adresine ücretsiz HTTP GET isteği tanımla; ayrıca istersen Android AI Studio **Secrets** paneline `FCM_WORKER_WAKE_URL=https://<senin-servis-adresin>.onrender.com` ekle.
   - Servisin adresinde `/health` sayfasını aç. `listeners.sentQuery: "listening"` görünüyorsa hazırdır!
   - Eğer `indexUrls` dizisinde bir `console.firebase.google.com/...` bağlantısı görünürse o linke bir kez tıklayıp **Create Index** de (veya yerelde `firebase deploy --only firestore:indexes` çalıştır).
   - Oluşan `https://<senin-servis-adresin>/privacy` ve `https://<senin-servis-adresin>/account-deletion` linklerini doğrudan Google Play Console'a yapıştır.

## Yerel Test

```bash
cd fcm-worker
npm install
npm test
npm run check
```
