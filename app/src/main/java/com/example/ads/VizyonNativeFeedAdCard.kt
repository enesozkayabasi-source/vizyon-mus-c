package com.example.ads

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.components.GlassStudioCard
import com.google.android.gms.ads.nativead.AdChoicesView
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

private val ShowcaseEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Coordinates the smooth transition between a glassmorphic shimmer skeleton while native ads
 * are loading and the ultra-clean GlassStudio AdMob showcase card once loaded.
 */
@Composable
fun VizyonNativeFeedAdSlot(
  nativeAd: NativeAd?,
  isLoading: Boolean,
  modifier: Modifier = Modifier
) {
  Crossfade(
    targetState = nativeAd,
    animationSpec = tween(durationMillis = 240, easing = ShowcaseEase),
    label = "native_feed_ad_slot",
    modifier = modifier.fillMaxWidth()
  ) { resolvedAd ->
    if (resolvedAd != null) {
      VizyonNativeFeedAdCard(nativeAd = resolvedAd)
    } else if (isLoading) {
      VizyonNativeFeedAdShimmerCard()
    }
  }
}

/**
 * Ultra-clean GlassStudio-themed AdMob Native Ad showcase card rendered inside Social Feed
 * every 5 posts: REKLAM pill + AdChoices, large rounded MediaView, bold headline, and
 * full-width gradient pill CTA button.
 */
@Composable
fun VizyonNativeFeedAdCard(
  nativeAd: NativeAd,
  modifier: Modifier = Modifier
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val primaryArgb = primaryColor.toArgb()
  val secondaryArgb = secondaryColor.toArgb()
  val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()
  val badgeBgArgb = primaryColor.copy(alpha = 0.16f).toArgb()
  val badgeStrokeArgb = primaryColor.copy(alpha = 0.55f).toArgb()
  val mediaBgArgb = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f).toArgb()
  val mediaStrokeArgb = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f).toArgb()
  val ctaTextArgb = MaterialTheme.colorScheme.onPrimary.toArgb()

  var entered by remember(nativeAd) { mutableStateOf(false) }
  LaunchedEffect(nativeAd) { entered = true }
  val cardAlpha by
    animateFloatAsState(
      targetValue = if (entered) 1f else 0f,
      animationSpec = tween(durationMillis = 240, easing = ShowcaseEase),
      label = "native_ad_alpha"
    )
  val cardTranslationY by
    animateFloatAsState(
      targetValue = if (entered) 0f else 18f,
      animationSpec =
        spring(
          stiffness = Spring.StiffnessMediumLow,
          dampingRatio = Spring.DampingRatioNoBouncy
        ),
      label = "native_ad_slide"
    )

  GlassStudioCard(
    cornerRadius = 24.dp,
    highlighted = true,
    modifier =
      modifier
        .fillMaxWidth()
        .graphicsLayer {
          alpha = cardAlpha
          translationY = cardTranslationY
        }
        .testTag("social_feed_native_ad_card")
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth().drawBehind {
          // Soft ambient top spotlight inside the glass showcase
          drawRect(
            brush =
              Brush.radialGradient(
                colors =
                  listOf(
                    primaryColor.copy(alpha = 0.16f),
                    secondaryColor.copy(alpha = 0.06f),
                    Color.Transparent
                  ),
                center = Offset(size.width * 0.18f, 0f),
                radius = size.width * 0.95f
              )
          )
        }
    ) {
      AndroidView(
        factory = { context ->
          val inflater = LayoutInflater.from(context)
          inflater.inflate(R.layout.view_vizyon_native_ad, null, false) as NativeAdView
        },
        update = { adView ->
          val density = adView.resources.displayMetrics.density

          val badgeView = adView.findViewById<TextView>(R.id.vizyon_ad_badge)
          val headlineView = adView.findViewById<TextView>(R.id.vizyon_ad_headline)
          val adChoicesView = adView.findViewById<AdChoicesView>(R.id.vizyon_ad_choices)
          val mediaContainer = adView.findViewById<View>(R.id.vizyon_ad_media_container)
          val mediaView = adView.findViewById<MediaView>(R.id.vizyon_ad_media)
          val ctaButton = adView.findViewById<Button>(R.id.vizyon_ad_cta)

          adView.headlineView = headlineView
          adView.adChoicesView = adChoicesView
          adView.mediaView = mediaView
          adView.callToActionView = ctaButton

          badgeView.setTextColor(primaryArgb)
          badgeView.background =
            GradientDrawable().apply {
              setColor(badgeBgArgb)
              cornerRadius = 999f * density
              setStroke((1f * density).toInt().coerceAtLeast(1), badgeStrokeArgb)
            }

          headlineView.setTextColor(onSurfaceArgb)

          mediaContainer.background =
            GradientDrawable().apply {
              setColor(mediaBgArgb)
              cornerRadius = 18f * density
              setStroke((1f * density).toInt().coerceAtLeast(1), mediaStrokeArgb)
            }
          mediaContainer.clipToOutline = true
          mediaView.clipToOutline = true
          mediaView.outlineProvider =
            object : android.view.ViewOutlineProvider() {
              override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 17f * density)
              }
            }

          ctaButton.backgroundTintList = null
          ctaButton.setTextColor(ctaTextArgb)
          ctaButton.background =
            GradientDrawable(
              GradientDrawable.Orientation.LEFT_RIGHT,
              intArrayOf(primaryArgb, secondaryArgb)
            ).apply {
              cornerRadius = 16f * density
            }

          headlineView.text = nativeAd.headline.orEmpty()

          val mediaContent = nativeAd.mediaContent
          if (mediaContent != null) {
            mediaView.mediaContent = mediaContent
            mediaContainer.visibility = View.VISIBLE
          } else {
            mediaContainer.visibility = View.GONE
          }

          val ctaText = nativeAd.callToAction
          if (!ctaText.isNullOrBlank()) {
            ctaButton.text = ctaText
            ctaButton.visibility = View.VISIBLE
          } else {
            ctaButton.visibility = View.GONE
          }

          if (adView.tag !== nativeAd) {
            adView.tag = nativeAd
            adView.setNativeAd(nativeAd)
          }
        },
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

/**
 * Glassmorphic shimmer skeleton matching VizyonNativeFeedAdCard's exact spatial proportions
 * while native ads are being fetched.
 */
@Composable
fun VizyonNativeFeedAdShimmerCard(modifier: Modifier = Modifier) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val baseColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
  val highlightColor = primaryColor.copy(alpha = 0.24f)

  val transition = rememberInfiniteTransition(label = "native_ad_shimmer")
  val shift by
    transition.animateFloat(
      initialValue = -0.4f,
      targetValue = 1.4f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart
        ),
      label = "native_ad_shimmer_shift"
    )

  val shimmerBrush =
    Brush.linearGradient(
      colors = listOf(baseColor, highlightColor, secondaryColor.copy(alpha = 0.16f), baseColor),
      start = Offset(shift * 650f - 260f, 0f),
      end = Offset(shift * 650f + 260f, 260f)
    )

  GlassStudioCard(
    cornerRadius = 24.dp,
    highlighted = true,
    modifier =
      modifier
        .fillMaxWidth()
        .semantics { contentDescription = "Sponsorlu içerik yükleniyor" }
        .testTag("social_feed_native_ad_shimmer")
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier =
            Modifier.width(68.dp)
              .height(22.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(shimmerBrush)
              .border(1.dp, primaryColor.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
        )
        Box(
          modifier =
            Modifier.size(20.dp).clip(CircleShape).background(shimmerBrush)
        )
      }

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(204.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(shimmerBrush)
            .border(
              1.dp,
              MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
              RoundedCornerShape(18.dp)
            )
      )

      Spacer(modifier = Modifier.height(2.dp))

      Box(
        modifier =
          Modifier.fillMaxWidth(0.76f)
            .height(20.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(shimmerBrush)
      )

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(16.dp))
            .alpha(0.88f)
            .background(shimmerBrush)
      )
    }
  }
}
