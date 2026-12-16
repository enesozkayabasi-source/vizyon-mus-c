package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

object VizyonAdUnitConfig {
  const val TEST_NATIVE_AD_UNIT_ID = "ca-app-pub-3940256099942544/2247696110"
  const val TEST_INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"

  fun resolveNativeAdUnitId(): String {
    if (BuildConfig.DEBUG) return TEST_NATIVE_AD_UNIT_ID
    val configured = runCatching { BuildConfig.ADMOB_NATIVE_AD_UNIT_ID }.getOrDefault("").trim()
    return if (isValidLiveUnitId(configured)) configured else TEST_NATIVE_AD_UNIT_ID
  }

  fun resolveInterstitialAdUnitId(): String {
    if (BuildConfig.DEBUG) return TEST_INTERSTITIAL_AD_UNIT_ID
    val configured = runCatching { BuildConfig.ADMOB_INTERSTITIAL_AD_UNIT_ID }.getOrDefault("").trim()
    return if (isValidLiveUnitId(configured)) configured else TEST_INTERSTITIAL_AD_UNIT_ID
  }

  private fun isValidLiveUnitId(value: String): Boolean =
    value.startsWith("ca-app-pub-") &&
      value.contains('/') &&
      !value.contains("MY_", ignoreCase = true)
}

/**
 * Coordinates Google UMP consent, MobileAds SDK initialization, preloaded Interstitial ads
 * for the 5-track playback gate, and a bounded NativeAd pool for the Social Feed.
 */
object VizyonAdMobManager {
  private const val TAG = "VizyonAdMobManager"
  private const val MAX_NATIVE_POOL_SIZE = 3
  private const val RETRY_COOLDOWN_MS = 10_000L

  private val mainHandler = Handler(Looper.getMainLooper())
  private val mobileAdsInitStarted = AtomicBoolean(false)
  private val isConsentGathering = AtomicBoolean(false)
  private val isInterstitialLoading = AtomicBoolean(false)
  private val isNativeLoading = AtomicBoolean(false)

  @Volatile private var lastInterstitialFailureAtMs = 0L
  @Volatile private var lastNativeFailureAtMs = 0L

  private val _canRequestAds = MutableStateFlow(false)
  val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

  private val _useNonPersonalizedAds = MutableStateFlow(false)

  private val _isPrivacyOptionsRequired = MutableStateFlow(false)
  val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

  private val _isInterstitialReady = MutableStateFlow(false)
  val isInterstitialReady: StateFlow<Boolean> = _isInterstitialReady.asStateFlow()

  private val _cachedNativeAds = MutableStateFlow<List<NativeAd>>(emptyList())
  val cachedNativeAds: StateFlow<List<NativeAd>> = _cachedNativeAds.asStateFlow()

  private val _isNativeAdsLoading = MutableStateFlow(false)
  val isNativeAdsLoading: StateFlow<Boolean> = _isNativeAdsLoading.asStateFlow()

  @Volatile
  private var activeInterstitial: InterstitialAd? = null

  fun isInterstitialAvailable(): Boolean = activeInterstitial != null

  private fun buildAdRequest(): AdRequest {
    val builder = AdRequest.Builder()
    if (_useNonPersonalizedAds.value) {
      val extras = Bundle().apply { putString("npa", "1") }
      builder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
    }
    return builder.build()
  }

  fun gatherConsentAndInitialize(activity: Activity) {
    val appCtx = activity.applicationContext
    if (!isConsentGathering.compareAndSet(false, true)) return

    runCatching {
      val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
      _isPrivacyOptionsRequired.value =
        consentInfo.privacyOptionsRequirementStatus ==
          ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
      if (consentInfo.canRequestAds()) {
        _useNonPersonalizedAds.value = false
        _canRequestAds.value = true
        initializeMobileAds(appCtx)
      }

      val params = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(false).build()
      consentInfo.requestConsentInfoUpdate(
        activity,
        params,
        {
          UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
            isConsentGathering.set(false)
            if (formError != null) {
              Log.w(TAG, "UMP consent form warning: ${formError.message}")
            }
            _isPrivacyOptionsRequired.value =
              consentInfo.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            if (consentInfo.canRequestAds()) {
              _useNonPersonalizedAds.value = false
              _canRequestAds.value = true
              initializeMobileAds(appCtx)
            } else if (BuildConfig.DEBUG && formError != null) {
              // Debug/emulator fallback when no published UMP form is available yet
              _useNonPersonalizedAds.value = true
              _canRequestAds.value = true
              initializeMobileAds(appCtx)
            }
          }
        },
        { requestError ->
          isConsentGathering.set(false)
          Log.w(TAG, "UMP consent info update skipped: ${requestError.message}")
          if (consentInfo.canRequestAds()) {
            _useNonPersonalizedAds.value = false
            _canRequestAds.value = true
            initializeMobileAds(appCtx)
          } else if (
            BuildConfig.DEBUG ||
              consentInfo.consentStatus != ConsentInformation.ConsentStatus.REQUIRED
          ) {
            // Fall back to non-personalized ads (npa=1) if UMP check fails before consent is
            // configured (e.g. emulator, offline UMP, or newly created AdMob App ID).
            _useNonPersonalizedAds.value = true
            _canRequestAds.value = true
            initializeMobileAds(appCtx)
          }
        }
      )
    }.onFailure { err ->
      isConsentGathering.set(false)
      Log.w(TAG, "UMP unavailable in current environment: ${err.message}")
      if (BuildConfig.DEBUG) {
        _useNonPersonalizedAds.value = true
        _canRequestAds.value = true
        initializeMobileAds(appCtx)
      }
    }
  }

  fun showPrivacyOptionsForm(activity: Activity, onCompleted: (String?) -> Unit = {}) {
    runCatching {
      UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
        val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
        if (consentInfo.canRequestAds()) {
          _useNonPersonalizedAds.value = false
          _canRequestAds.value = true
          initializeMobileAds(activity.applicationContext)
        }
        onCompleted(formError?.message)
      }
    }.onFailure { err ->
      onCompleted(err.message)
    }
  }

  private fun initializeMobileAds(appContext: Context) {
    if (!mobileAdsInitStarted.compareAndSet(false, true)) {
      preloadInterstitial(appContext)
      ensureNativePoolPreloaded(appContext)
      return
    }
    runCatching {
      MobileAds.initialize(appContext) {
        mainHandler.post {
          preloadInterstitial(appContext)
          ensureNativePoolPreloaded(appContext)
        }
      }
    }.onFailure { err ->
      mobileAdsInitStarted.set(false)
      Log.w(TAG, "MobileAds.initialize failed: ${err.message}")
    }
  }

  fun preloadInterstitial(context: Context) {
    if (!_canRequestAds.value || activeInterstitial != null) return
    val now = System.currentTimeMillis()
    if (now - lastInterstitialFailureAtMs < RETRY_COOLDOWN_MS) return
    if (!isInterstitialLoading.compareAndSet(false, true)) return

    val appCtx = context.applicationContext
    val unitId = VizyonAdUnitConfig.resolveInterstitialAdUnitId()
    mainHandler.post {
      runCatching {
        InterstitialAd.load(
          appCtx,
          unitId,
          buildAdRequest(),
          object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
              isInterstitialLoading.set(false)
              lastInterstitialFailureAtMs = 0L
              activeInterstitial = ad
              _isInterstitialReady.value = true
            }

            override fun onAdFailedToLoad(loadError: LoadAdError) {
              isInterstitialLoading.set(false)
              lastInterstitialFailureAtMs = System.currentTimeMillis()
              activeInterstitial = null
              _isInterstitialReady.value = false
              Log.w(TAG, "Interstitial ad failed to load (${loadError.code}): ${loadError.message}")
            }
          }
        )
      }.onFailure { err ->
        isInterstitialLoading.set(false)
        lastInterstitialFailureAtMs = System.currentTimeMillis()
        _isInterstitialReady.value = false
        Log.w(TAG, "Interstitial load error: ${err.message}")
      }
    }
  }

  fun showInterstitialIfReady(activity: Activity, onFinished: () -> Unit): Boolean {
    val ad = activeInterstitial
    if (ad == null) {
      preloadInterstitial(activity.applicationContext)
      onFinished()
      return false
    }

    val completionDispatched = AtomicBoolean(false)
    val dispatchFinishedOnce = {
      if (completionDispatched.compareAndSet(false, true)) {
        mainHandler.post { onFinished() }
      }
    }

    activeInterstitial = null
    _isInterstitialReady.value = false

    ad.fullScreenContentCallback =
      object : FullScreenContentCallback() {
        override fun onAdDismissedFullScreenContent() {
          preloadInterstitial(activity.applicationContext)
          dispatchFinishedOnce()
        }

        override fun onAdFailedToShowFullScreenContent(adError: AdError) {
          Log.w(TAG, "Interstitial failed to show: ${adError.message}")
          preloadInterstitial(activity.applicationContext)
          dispatchFinishedOnce()
        }
      }

    return runCatching {
      ad.show(activity)
      true
    }.getOrElse { err ->
      Log.w(TAG, "Interstitial show threw exception: ${err.message}")
      preloadInterstitial(activity.applicationContext)
      dispatchFinishedOnce()
      false
    }
  }

  fun ensureNativePoolPreloaded(context: Context, desiredCount: Int = 2) {
    val targetCount = desiredCount.coerceIn(1, MAX_NATIVE_POOL_SIZE)
    if (!_canRequestAds.value || _cachedNativeAds.value.size >= targetCount) return
    val now = System.currentTimeMillis()
    if (now - lastNativeFailureAtMs < RETRY_COOLDOWN_MS) return
    if (!isNativeLoading.compareAndSet(false, true)) return
    _isNativeAdsLoading.value = true

    loadNextNativeAd(context.applicationContext, targetCount)
  }

  private fun loadNextNativeAd(appCtx: Context, targetCount: Int) {
    if (!_canRequestAds.value || _cachedNativeAds.value.size >= targetCount) {
      isNativeLoading.set(false)
      _isNativeAdsLoading.value = false
      return
    }
    val unitId = VizyonAdUnitConfig.resolveNativeAdUnitId()
    mainHandler.post {
      runCatching {
        val adOptions =
          NativeAdOptions.Builder()
            .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
            .build()
        val loader =
          AdLoader.Builder(appCtx, unitId)
            .forNativeAd { nativeAd ->
              lastNativeFailureAtMs = 0L
              val current = _cachedNativeAds.value
              if (current.size < MAX_NATIVE_POOL_SIZE) {
                _cachedNativeAds.value = current + nativeAd
              } else {
                nativeAd.destroy()
              }
              if (_cachedNativeAds.value.size < targetCount) {
                loadNextNativeAd(appCtx, targetCount)
              } else {
                isNativeLoading.set(false)
                _isNativeAdsLoading.value = false
              }
            }
            .withAdListener(
              object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                  lastNativeFailureAtMs = System.currentTimeMillis()
                  isNativeLoading.set(false)
                  _isNativeAdsLoading.value = false
                  Log.w(TAG, "Native feed ad failed to load (${error.code}): ${error.message}")
                }
              }
            )
            .withNativeAdOptions(adOptions)
            .build()

        loader.loadAd(buildAdRequest())
      }.onFailure { err ->
        lastNativeFailureAtMs = System.currentTimeMillis()
        isNativeLoading.set(false)
        _isNativeAdsLoading.value = false
        Log.w(TAG, "Native ad load error: ${err.message}")
      }
    }
  }

  fun destroyAllAds() {
    mainHandler.post {
      activeInterstitial = null
      _isInterstitialReady.value = false
      isNativeLoading.set(false)
      _isNativeAdsLoading.value = false
      val toDestroy = _cachedNativeAds.value
      _cachedNativeAds.value = emptyList()
      toDestroy.forEach { ad -> runCatching { ad.destroy() } }
    }
  }
}

tailrec fun Context.findHostActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
  }
