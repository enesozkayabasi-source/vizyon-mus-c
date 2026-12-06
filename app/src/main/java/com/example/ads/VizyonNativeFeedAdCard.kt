package com.example.ads

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.components.GlassStudioCard
import com.google.android.gms.ads.nativead.AdChoicesView
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Custom GlassStudio-themed AdMob Native Ad card rendered inside Social Feed every 5 posts.
 * Wraps genuine Google Mobile Ads NativeAdView, MediaView, AdChoicesView, and CTA assets
 * to preserve full AdMob policy and impression verification compliance.
 */
@Composable
fun VizyonNativeFeedAdCard(
  nativeAd: NativeAd,
  modifier: Modifier = Modifier
) {
  val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
  val secondaryArgb = MaterialTheme.colorScheme.secondary.toArgb()
  val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()
  val onSurfaceVariantArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
  val badgeBgArgb = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f).toArgb()
  val mediaBgArgb = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f).toArgb()
  val ctaTextArgb = MaterialTheme.colorScheme.onPrimary.toArgb()

  GlassStudioCard(
    cornerRadius = 22.dp,
    highlighted = true,
    modifier = modifier.fillMaxWidth().testTag("social_feed_native_ad_card")
  ) {
    AndroidView(
      factory = { context ->
        val inflater = LayoutInflater.from(context)
        inflater.inflate(R.layout.view_vizyon_native_ad, null, false) as NativeAdView
      },
      update = { adView ->
        val density = adView.resources.displayMetrics.density

        val iconView = adView.findViewById<ImageView>(R.id.vizyon_ad_icon)
        val badgeView = adView.findViewById<TextView>(R.id.vizyon_ad_badge)
        val advertiserView = adView.findViewById<TextView>(R.id.vizyon_ad_advertiser)
        val headlineView = adView.findViewById<TextView>(R.id.vizyon_ad_headline)
        val adChoicesView = adView.findViewById<AdChoicesView>(R.id.vizyon_ad_choices)
        val mediaContainer = adView.findViewById<View>(R.id.vizyon_ad_media_container)
        val mediaView = adView.findViewById<MediaView>(R.id.vizyon_ad_media)
        val bodyView = adView.findViewById<TextView>(R.id.vizyon_ad_body)
        val ctaButton = adView.findViewById<Button>(R.id.vizyon_ad_cta)

        adView.iconView = iconView
        adView.advertiserView = advertiserView
        adView.headlineView = headlineView
        adView.adChoicesView = adChoicesView
        adView.mediaView = mediaView
        adView.bodyView = bodyView
        adView.callToActionView = ctaButton

        badgeView.setTextColor(primaryArgb)
        badgeView.background =
          GradientDrawable().apply {
            setColor(badgeBgArgb)
            cornerRadius = 999f * density
            setStroke((1f * density).toInt(), primaryArgb)
          }

        advertiserView.setTextColor(onSurfaceVariantArgb)
        headlineView.setTextColor(onSurfaceArgb)
        bodyView.setTextColor(onSurfaceVariantArgb)

        mediaContainer.background =
          GradientDrawable().apply {
            setColor(mediaBgArgb)
            cornerRadius = 16f * density
          }
        mediaContainer.clipToOutline = true

        ctaButton.setTextColor(ctaTextArgb)
        ctaButton.background =
          GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(primaryArgb, secondaryArgb)
          ).apply {
            cornerRadius = 14f * density
          }

        headlineView.text = nativeAd.headline.orEmpty()

        val iconDrawable = nativeAd.icon?.drawable
        if (iconDrawable != null) {
          iconView.setImageDrawable(iconDrawable)
          iconView.visibility = View.VISIBLE
        } else {
          iconView.visibility = View.GONE
        }

        val advertiserText = nativeAd.advertiser?.takeIf { it.isNotBlank() } ?: nativeAd.store.orEmpty()
        if (advertiserText.isNotBlank()) {
          advertiserView.text = advertiserText
          advertiserView.visibility = View.VISIBLE
        } else {
          advertiserView.visibility = View.GONE
        }

        val mediaContent = nativeAd.mediaContent
        if (mediaContent != null) {
          mediaView.mediaContent = mediaContent
          mediaContainer.visibility = View.VISIBLE
        } else {
          mediaContainer.visibility = View.GONE
        }

        val bodyText = nativeAd.body
        if (!bodyText.isNullOrBlank()) {
          bodyView.text = bodyText
          bodyView.visibility = View.VISIBLE
        } else {
          bodyView.visibility = View.GONE
        }

        val ctaText = nativeAd.callToAction
        if (!ctaText.isNullOrBlank()) {
          ctaButton.text = ctaText
          ctaButton.visibility = View.VISIBLE
        } else {
          ctaButton.visibility = View.GONE
        }

        adView.setNativeAd(nativeAd)
      },
      modifier = Modifier.fillMaxWidth()
    )
  }
}
