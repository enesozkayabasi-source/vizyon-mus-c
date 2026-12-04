package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

data class WakeProbeResult(
  val configured: Boolean,
  val ok: Boolean,
  val httpCode: Int = 0,
  val status: String = "",
  val sweptCount: Int = 0,
  val sentCount: Int = 0,
  val errorCount: Int = 0,
  val message: String = ""
)

/**
 * Wakes an external Render/Docker fcm-worker /wake endpoint when a Firestore notification
 * document is written or when the user verifies server health, using cold-start tolerant timeouts
 * (15s connect / 35s read + retry) so sleeping free-tier instances boot and flush queued pushes.
 */
object FcmWorkerWakeHelper {
  private const val TAG = "FcmWorkerWakeHelper"
  private const val MIN_PING_INTERVAL_MS = 60_000L
  private val lastPingWallMs = AtomicLong(0L)
  private val wakeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  @Volatile private var appContextRef: Context? = null

  fun initContext(context: Context) {
    appContextRef = context.applicationContext
  }

  fun normalizeBaseUrl(raw: String): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank() || trimmed == "MY_FCM_WORKER_WAKE_URL") return ""
    val withScheme =
      if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
        trimmed
      } else if (!trimmed.contains("://") && trimmed.contains(".")) {
        "https://$trimmed"
      } else {
        return ""
      }
    return withScheme.removeSuffix("/wake").removeSuffix("/health").trimEnd('/')
  }

  fun resolveConfiguredBaseUrl(context: Context? = appContextRef, explicitUrl: String = ""): String {
    val explicit = normalizeBaseUrl(explicitUrl)
    if (explicit.isNotBlank()) return explicit
    val fromPrefs =
      context?.let { NotificationDispatchGuard.getCustomFcmWorkerWakeUrl(it) }
        ?.let(::normalizeBaseUrl)
        .orEmpty()
    if (fromPrefs.isNotBlank()) return fromPrefs
    return normalizeBaseUrl(BuildConfig.FCM_WORKER_WAKE_URL)
  }

  fun pingWakeAsync(customBaseUrl: String = "") {
    val cleanBase =
      if (customBaseUrl.isNotEmpty()) {
        normalizeBaseUrl(customBaseUrl)
      } else {
        resolveConfiguredBaseUrl(appContextRef)
      }
    if (cleanBase.isBlank()) return

    val now = System.currentTimeMillis()
    val prev = lastPingWallMs.get()
    if (now - prev < MIN_PING_INTERVAL_MS || !lastPingWallMs.compareAndSet(prev, now)) {
      return
    }
    wakeScope.launch {
      executeWakeRequest(cleanBase, maxAttempts = 2)
    }
  }

  suspend fun probeAndWakeWorker(context: Context, customUrlOverride: String = ""): WakeProbeResult =
    withContext(Dispatchers.IO) {
      initContext(context)
      val base = resolveConfiguredBaseUrl(context, customUrlOverride)
      if (base.isBlank()) {
        return@withContext WakeProbeResult(
          configured = false,
          ok = false,
          message = "Render bildirim sunucu adresi henüz ayarlanmadı."
        )
      }
      executeWakeRequest(base, maxAttempts = 2)
    }

  private suspend fun executeWakeRequest(cleanBase: String, maxAttempts: Int): WakeProbeResult {
    val wakeUrl = "$cleanBase/wake"
    var lastErrorMsg = "Sunucuya ulaşılamadı."
    var lastCode = 0

    for (attempt in 1..maxAttempts) {
      val result =
        runCatching {
          val conn = (URL(wakeUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 35_000
            useCaches = false
            setRequestProperty("Accept", "application/json")
          }
          try {
            val code = conn.responseCode
            lastCode = code
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
              val json = runCatching { JSONObject(body) }.getOrNull()
              val status = json?.optString("status", "listening").orEmpty().ifBlank { "listening" }
              val swept = json?.optInt("swept", 0) ?: 0
              val stats = json?.optJSONObject("stats")
              val sentCount = stats?.optInt("sentCount", 0) ?: 0
              val errorCount = stats?.optInt("errorCount", 0) ?: 0
              val ok = json?.optBoolean("ok", true) ?: true
              val msg =
                "Render sunucusu aktif ($status) • Bekleyen tarama: $swept • Toplam teslim: $sentCount"
              appContextRef?.let { NotificationDispatchGuard.recordWakeResult(it, ok, msg) }
              WakeProbeResult(
                configured = true,
                ok = ok,
                httpCode = code,
                status = status,
                sweptCount = swept,
                sentCount = sentCount,
                errorCount = errorCount,
                message = msg
              )
            } else {
              lastErrorMsg = "HTTP $code: sunucu hazırlanıyor veya yanıt vermedi."
              null
            }
          } finally {
            conn.disconnect()
          }
        }
      val parsed = result.getOrNull()
      if (parsed != null) {
        Log.d(TAG, "Wake success -> $wakeUrl (${parsed.message})")
        return parsed
      }
      result.exceptionOrNull()?.let { err ->
        lastErrorMsg = err.localizedMessage ?: "Bağlantı zaman aşımı (Render açılıyor olabilir)."
        Log.d(TAG, "Wake attempt=$attempt failed ($wakeUrl): $lastErrorMsg")
      }
      if (attempt < maxAttempts && (lastCode == 0 || lastCode >= 500)) {
        delay(2_500L)
      }
    }

    appContextRef?.let { NotificationDispatchGuard.recordWakeResult(it, false, lastErrorMsg) }
    return WakeProbeResult(
      configured = true,
      ok = false,
      httpCode = lastCode,
      message = lastErrorMsg
    )
  }
}
