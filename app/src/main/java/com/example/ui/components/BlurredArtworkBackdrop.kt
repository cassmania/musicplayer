package com.example.ui.components

import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import kotlin.math.roundToInt
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.R
import com.example.model.GlassBlurIntensity
import com.example.model.TrackItem
import com.example.ui.theme.LocalMacAmpSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure Kotlin separable multi-pass box blur (3 passes approximate a true Gaussian kernel)
 * and blur radius math for the playback glassmorphic backdrop.
 */
object ArtworkBlurEngine {
  fun computeBackdropBlurDp(intensity: GlassBlurIntensity): Dp =
    when (intensity) {
      GlassBlurIntensity.CLEAR -> 56.dp
      GlassBlurIntensity.SUBTLE -> 68.dp
      GlassBlurIntensity.FROSTED -> 84.dp
      GlassBlurIntensity.DEEP -> 104.dp
    }

  fun computeSoftwareBlurRadiusPx(intensity: GlassBlurIntensity): Int =
    when (intensity) {
      GlassBlurIntensity.CLEAR -> 14
      GlassBlurIntensity.SUBTLE -> 18
      GlassBlurIntensity.FROSTED -> 22
      GlassBlurIntensity.DEEP -> 28
    }

  /**
   * Applies an in-place separable Gaussian-approximating blur (3 box-blur passes) to an ARGB_8888
   * pixel buffer in O(width * height * passes) time regardless of [radius].
   */
  fun blurArgbPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    passes: Int = 3,
  ) {
    if (width <= 0 || height <= 0 || radius <= 0 || pixels.size < width * height) return
    val clampedRadius = radius.coerceAtMost(maxOf(width, height))
    val temp = IntArray(width * height)
    val kernelSize = clampedRadius * 2 + 1

    repeat(passes.coerceAtLeast(1)) {
      // Horizontal pass: pixels -> temp
      for (y in 0 until height) {
        val rowOffset = y * width
        var sumA = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0

        for (i in -clampedRadius..clampedRadius) {
          val sx = i.coerceIn(0, width - 1)
          val c = pixels[rowOffset + sx]
          sumA += (c ushr 24) and 0xFF
          sumR += (c ushr 16) and 0xFF
          sumG += (c ushr 8) and 0xFF
          sumB += c and 0xFF
        }

        for (x in 0 until width) {
          val a = (sumA / kernelSize).coerceIn(0, 255)
          val r = (sumR / kernelSize).coerceIn(0, 255)
          val g = (sumG / kernelSize).coerceIn(0, 255)
          val b = (sumB / kernelSize).coerceIn(0, 255)
          temp[rowOffset + x] = (a shl 24) or (r shl 16) or (g shl 8) or b

          val removeX = (x - clampedRadius).coerceIn(0, width - 1)
          val addX = (x + clampedRadius + 1).coerceIn(0, width - 1)
          val cOut = pixels[rowOffset + removeX]
          val cIn = pixels[rowOffset + addX]

          sumA += ((cIn ushr 24) and 0xFF) - ((cOut ushr 24) and 0xFF)
          sumR += ((cIn ushr 16) and 0xFF) - ((cOut ushr 16) and 0xFF)
          sumG += ((cIn ushr 8) and 0xFF) - ((cOut ushr 8) and 0xFF)
          sumB += (cIn and 0xFF) - (cOut and 0xFF)
        }
      }

      // Vertical pass: temp -> pixels
      for (x in 0 until width) {
        var sumA = 0
        var sumR = 0
        var sumG = 0
        var sumB = 0

        for (i in -clampedRadius..clampedRadius) {
          val sy = i.coerceIn(0, height - 1)
          val c = temp[sy * width + x]
          sumA += (c ushr 24) and 0xFF
          sumR += (c ushr 16) and 0xFF
          sumG += (c ushr 8) and 0xFF
          sumB += c and 0xFF
        }

        for (y in 0 until height) {
          val a = (sumA / kernelSize).coerceIn(0, 255)
          val r = (sumR / kernelSize).coerceIn(0, 255)
          val g = (sumG / kernelSize).coerceIn(0, 255)
          val b = (sumB / kernelSize).coerceIn(0, 255)
          pixels[y * width + x] = (a shl 24) or (r shl 16) or (g shl 8) or b

          val removeY = (y - clampedRadius).coerceIn(0, height - 1)
          val addY = (y + clampedRadius + 1).coerceIn(0, height - 1)
          val cOut = temp[removeY * width + x]
          val cIn = temp[addY * width + x]

          sumA += ((cIn ushr 24) and 0xFF) - ((cOut ushr 24) and 0xFF)
          sumR += ((cIn ushr 16) and 0xFF) - ((cOut ushr 16) and 0xFF)
          sumG += ((cIn ushr 8) and 0xFF) - ((cOut ushr 8) and 0xFF)
          sumB += (cIn and 0xFF) - (cOut and 0xFF)
        }
      }
    }
  }

  fun blurBitmap(source: Bitmap, radius: Int): Bitmap {
    val targetSize = 96
    val scaled =
      if (source.width > targetSize || source.height > targetSize) {
        Bitmap.createScaledBitmap(source, targetSize, targetSize, true)
      } else {
        source.copy(Bitmap.Config.ARGB_8888, true)
      }
    val mutable =
      if (scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
        scaled
      } else {
        scaled.copy(Bitmap.Config.ARGB_8888, true)
      }
    val w = mutable.width
    val h = mutable.height
    val pixels = IntArray(w * h)
    mutable.getPixels(pixels, 0, w, 0, 0, w, h)
    blurArgbPixels(pixels, w, h, radius = radius, passes = 3)
    mutable.setPixels(pixels, 0, w, 0, 0, w, h)
    return mutable
  }
}

private data class BackdropArtKey(
  val trackId: String?,
  val artworkUri: String?,
  @DrawableRes val fallbackRes: Int,
)

/**
 * Dynamic glassmorphic playback backdrop that renders the active track's album artwork
 * with a high-intensity Gaussian blur (hardware RenderEffect on API 31+, multi-pass Gaussian
 * pixel blur fallback on API 24–30), ambient motion while playing, and frosted glass contrast scrims.
 */
@Composable
fun BlurredArtworkBackdrop(
  track: TrackItem?,
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
  isSheetContainer: Boolean = false,
  content: @Composable BoxScope.() -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  val context = LocalContext.current
  val fallbackRes = track?.fallbackArtRes ?: R.drawable.img_album_midnight
  val artKey = BackdropArtKey(track?.id, track?.artworkUri, fallbackRes)
  val highIntensityBlurDp = ArtworkBlurEngine.computeBackdropBlurDp(skin.blurIntensity)
  val softwareBlurRadiusPx = ArtworkBlurEngine.computeSoftwareBlurRadiusPx(skin.blurIntensity)

  // 재생 중에만 움직이고, 값은 그리기 단계에서만 읽는다(매 프레임 화면을 다시 짜지 않게)
  val drift =
    if (!isPlaying) null
    else rememberInfiniteTransition(label = "artwork_backdrop_motion").animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 14000, easing = LinearEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "artwork_drift_phase",
    )

  // 14초에 40px 남짓 움직이므로 초당 15번이면 충분하다(한 번에 0.2px). 매 프레임 다시 그리지 않는다
  val driftStep = remember(drift) { derivedStateOf { drift?.let { (it.value * 210f).roundToInt() / 210f } } }

  Box(
    modifier =
      modifier
        .background(
          Brush.verticalGradient(
            colors = listOf(skin.topGradient, skin.bottomGradient, Color(0xFF06070A)),
          ),
        )
        .testTag("playback_blurred_backdrop"),
  ) {
    // Layer 1: High-intensity Gaussian blurred album art crossfading between tracks
    AnimatedContent(
      targetState = artKey,
      transitionSpec = { fadeIn(tween(650)) togetherWith fadeOut(tween(650)) },
      label = "blurred_artwork_crossfade",
      modifier = Modifier.fillMaxSize(),
    ) { key ->
      val transformModifier =
        Modifier
          .fillMaxSize()
          .graphicsLayer {
            val p = driftStep.value
            val zoom = if (p != null) 1.28f + p * 0.08f else 1.30f
            scaleX = zoom
            scaleY = zoom
            translationX = if (p != null) size.width * (p - 0.5f) * 0.06f else 0f
            translationY = if (p != null) size.height * (0.5f - p) * 0.05f else 0f
            alpha = 0.90f
          }

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val blurModifier =
          transformModifier.blur(
            radius = highIntensityBlurDp,
            edgeTreatment = BlurredEdgeTreatment.Rectangle,
          )
        if (!key.artworkUri.isNullOrBlank()) {
          AsyncImage(
            model = key.artworkUri,
            contentDescription = null,
            placeholder = painterResource(key.fallbackRes),
            error = painterResource(key.fallbackRes),
            contentScale = ContentScale.Crop,
            modifier = blurModifier,
          )
        } else {
          Image(
            painter = painterResource(key.fallbackRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = blurModifier,
          )
        }
      } else {
        // Software multi-pass Gaussian blur for API 24–30 where Compose Modifier.blur is a no-op
        val blurredBitmap by
          produceState<ImageBitmap?>(
            initialValue = null,
            key1 = key,
            key2 = softwareBlurRadiusPx,
          ) {
            value =
              loadAndBlurArtworkBitmap(
                context = context,
                artworkUri = key.artworkUri,
                fallbackRes = key.fallbackRes,
                blurRadiusPx = softwareBlurRadiusPx,
              )
          }

        val bitmap = blurredBitmap
        if (bitmap != null) {
          Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = transformModifier,
          )
        }
      }
    }

    // Layer 2: Luminous accent bloom harmonized with the active glassmorphic skin
    Canvas(modifier = Modifier.fillMaxSize()) {
      val bloomCenter = Offset(x = size.width * 0.5f, y = size.height * 0.34f)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                skin.accent.copy(alpha = (skin.backdropGlowAlpha * 0.45f).coerceIn(0.08f, 0.24f)),
                Color.Transparent,
              ),
            center = bloomCenter,
            radius = size.maxDimension * 0.62f,
          ),
        radius = size.maxDimension * 0.62f,
        center = bloomCenter,
      )
    }

    // Layer 3: Frosted glassmorphic scrim to preserve rich album color while ensuring legible UI
    val topScrimAlpha = if (isSheetContainer) 0.42f else 0.38f
    val midScrimAlpha = if (isSheetContainer) 0.26f else 0.22f
    val bottomScrimAlpha = if (isSheetContainer) 0.78f else 0.74f
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              0.0f to Color(0xFF07090F).copy(alpha = topScrimAlpha),
              0.38f to skin.topGradient.copy(alpha = midScrimAlpha),
              0.68f to skin.bottomGradient.copy(alpha = 0.56f),
              1.0f to Color(0xFF06070B).copy(alpha = bottomScrimAlpha),
            ),
          )
          .background(Color.White.copy(alpha = 0.035f)),
    )

    content()
  }
}

private suspend fun loadAndBlurArtworkBitmap(
  context: Context,
  artworkUri: String?,
  @DrawableRes fallbackRes: Int,
  blurRadiusPx: Int,
): ImageBitmap? =
  withContext(Dispatchers.IO) {
    runCatching {
      val loader = Coil.imageLoader(context)
      val data: Any = artworkUri?.takeIf { it.isNotBlank() } ?: fallbackRes
      val request =
        ImageRequest.Builder(context)
          .data(data)
          .size(128, 128)
          .allowHardware(false)
          .build()
      val result = loader.execute(request)
      val drawable =
        (result as? SuccessResult)?.drawable
          ?: ContextCompat.getDrawable(context, fallbackRes)
          ?: return@runCatching null
      val rawBitmap =
        (drawable as? BitmapDrawable)?.bitmap
          ?: drawable.toBitmap(width = 96, height = 96, config = Bitmap.Config.ARGB_8888)
      withContext(Dispatchers.Default) {
        ArtworkBlurEngine.blurBitmap(rawBitmap, radius = blurRadiusPx).asImageBitmap()
      }
    }.getOrNull()
  }
