package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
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

  private val mainHandler = Handler(Looper.getMainLooper())
  private val mobileAdsInitStarted = AtomicBoolean(false)
  private val isConsentGathering = AtomicBoolean(false)
  private val isInterstitialLoading = AtomicBoolean(false)
  private val isNativeLoading = AtomicBoolean(false)

  private val _canRequestAds = MutableStateFlow(false)
  val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

  private val _isPrivacyOptionsRequired = MutableStateFlow(false)
  val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

  private val _isInterstitialReady = MutableStateFlow(false)
  val isInterstitialReady: StateFlow<Boolean> = _isInterstitialReady.asStateFlow()

  private val _cachedNativeAds = MutableStateFlow<List<NativeAd>>(emptyList())
  val cachedNativeAds: StateFlow<List<NativeAd>> = _cachedNativeAds.asStateFlow()

  @Volatile
  private var activeInterstitial: InterstitialAd? = null

  fun isInterstitialAvailable(): Boolean = activeInterstitial != null

  fun gatherConsentAndInitialize(activity: Activity) {
    val appCtx = activity.applicationContext
    if (!isConsentGathering.compareAndSet(false, true)) return

    runCatching {
      val consentInfo = UserMessagingPlatform.getConsentInformation(activity)
      _isPrivacyOptionsRequired.value =
        consentInfo.privacyOptionsRequirementStatus ==
          ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
      if (consentInfo.canRequestAds()) {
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
              _canRequestAds.value = true
              initializeMobileAds(appCtx)
            }
          }
        },
        { requestError ->
          isConsentGathering.set(false)
          Log.w(TAG, "UMP consent info update skipped: ${requestError.message}")
          if (consentInfo.canRequestAds()) {
            _canRequestAds.value = true
            initializeMobileAds(appCtx)
          }
        }
      )
    }.onFailure { err ->
      isConsentGathering.set(false)
      Log.w(TAG, "UMP unavailable in current environment: ${err.message}")
    }
  }

  fun showPrivacyOptionsForm(activity: Activity, onCompleted: (String?) -> Unit = {}) {
    runCatching {
      UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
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
    if (!isInterstitialLoading.compareAndSet(false, true)) return

    val appCtx = context.applicationContext
    val unitId = VizyonAdUnitConfig.resolveInterstitialAdUnitId()
    mainHandler.post {
      runCatching {
        InterstitialAd.load(
          appCtx,
          unitId,
          AdRequest.Builder().build(),
          object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) {
              isInterstitialLoading.set(false)
              activeInterstitial = ad
              _isInterstitialReady.value = true
            }

            override fun onAdFailedToLoad(loadError: LoadAdError) {
              isInterstitialLoading.set(false)
              activeInterstitial = null
              _isInterstitialReady.value = false
              Log.d(TAG, "Interstitial ad failed to load: ${loadError.message}")
            }
          }
        )
      }.onFailure {
        isInterstitialLoading.set(false)
        _isInterstitialReady.value = false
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
    if (!isNativeLoading.compareAndSet(false, true)) return

    val appCtx = context.applicationContext
    val needed = (targetCount - _cachedNativeAds.value.size).coerceIn(1, MAX_NATIVE_POOL_SIZE)
    val unitId = VizyonAdUnitConfig.resolveNativeAdUnitId()

    mainHandler.post {
      runCatching {
        var remainingCallbacks = needed
        val adOptions =
          NativeAdOptions.Builder()
            .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
            .build()
        val loader =
          AdLoader.Builder(appCtx, unitId)
            .forNativeAd { nativeAd ->
              val current = _cachedNativeAds.value
              if (current.size < MAX_NATIVE_POOL_SIZE) {
                _cachedNativeAds.value = current + nativeAd
              } else {
                nativeAd.destroy()
              }
              remainingCallbacks -= 1
              if (remainingCallbacks <= 0) {
                isNativeLoading.set(false)
              }
            }
            .withAdListener(
              object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                  isNativeLoading.set(false)
                  Log.d(TAG, "Native feed ad failed to load: ${error.message}")
                }
              }
            )
            .withNativeAdOptions(adOptions)
            .build()

        loader.loadAds(AdRequest.Builder().build(), needed)
      }.onFailure {
        isNativeLoading.set(false)
      }
    }
  }

  fun destroyAllAds() {
    mainHandler.post {
      activeInterstitial = null
      _isInterstitialReady.value = false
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
