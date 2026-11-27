package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem

data class ClippingWindow(
  val startMs: Long,
  val endMs: Long,
  val isClipped: Boolean,
)

enum class TransitionMode {
  NONE,
  GAPLESS_CLIP_AND_MICRO_XFADE,
  FULL_CROSSFADE,
}

/**
 * Coordinates ExoPlayer [MediaItem.ClippingConfiguration], silence skipping, and
 * seamless equal-power micro-crossfading for gapless track transitions.
 */
object GaplessPlaybackEngine {
  const val LEAD_PADDING_CLIP_MS = 18L
  const val TAIL_PADDING_CLIP_MS = 42L
  const val MIN_CLIPPABLE_DURATION_MS = 5_000L
  const val GAPLESS_MICRO_FADE_MS = 300L

  fun computeClippingWindow(durationMs: Long, gaplessEnabled: Boolean): ClippingWindow {
    if (!gaplessEnabled || durationMs < MIN_CLIPPABLE_DURATION_MS) {
      return ClippingWindow(
        startMs = 0L,
        endMs = C.TIME_END_OF_SOURCE,
        isClipped = false,
      )
    }
    val safeEnd = (durationMs - TAIL_PADDING_CLIP_MS).coerceAtLeast(LEAD_PADDING_CLIP_MS + 1000L)
    return ClippingWindow(
      startMs = LEAD_PADDING_CLIP_MS,
      endMs = safeEnd,
      isClipped = true,
    )
  }

  fun resolveTransitionMode(crossfadeEnabled: Boolean, gaplessEnabled: Boolean): TransitionMode =
    when {
      crossfadeEnabled -> TransitionMode.FULL_CROSSFADE
      gaplessEnabled -> TransitionMode.GAPLESS_CLIP_AND_MICRO_XFADE
      else -> TransitionMode.NONE
    }

  fun computeTransitionFadeMs(
    crossfadeEnabled: Boolean,
    crossfadeDurationSec: Int,
    gaplessEnabled: Boolean,
    trackDurationMs: Long,
  ): Long =
    computeTransitionFadeMsExact(
      crossfadeEnabled = crossfadeEnabled,
      crossfadeDurationMs = crossfadeDurationSec * 1000,
      gaplessEnabled = gaplessEnabled,
      trackDurationMs = trackDurationMs,
    )

  fun computeTransitionFadeMsExact(
    crossfadeEnabled: Boolean,
    crossfadeDurationMs: Int,
    gaplessEnabled: Boolean,
    trackDurationMs: Long,
  ): Long {
    if (trackDurationMs < 2000L) return 0L
    return when (resolveTransitionMode(crossfadeEnabled, gaplessEnabled)) {
      TransitionMode.FULL_CROSSFADE ->
        CrossfadeMath.computeEffectiveFadeMsExact(crossfadeDurationMs, trackDurationMs)
      TransitionMode.GAPLESS_CLIP_AND_MICRO_XFADE -> GAPLESS_MICRO_FADE_MS
      TransitionMode.NONE -> 0L
    }
  }

  fun shouldTriggerTransition(
    isPlaying: Boolean,
    crossfadeEnabled: Boolean,
    gaplessEnabled: Boolean,
    positionMs: Long,
    durationMs: Long,
    effectiveFadeMs: Long,
    hasNextTrack: Boolean,
  ): Boolean {
    val mode = resolveTransitionMode(crossfadeEnabled, gaplessEnabled)
    if (mode == TransitionMode.NONE || !isPlaying || !hasNextTrack || effectiveFadeMs <= 0L) {
      return false
    }
    if (durationMs <= effectiveFadeMs) return false
    val remaining = durationMs - positionMs
    return remaining in 40L..effectiveFadeMs
  }

  fun applyClippingToMediaItem(
    item: MediaItem,
    durationMs: Long,
    gaplessEnabled: Boolean,
  ): MediaItem {
    val window = computeClippingWindow(durationMs, gaplessEnabled)
    val clippingConfig =
      if (window.isClipped) {
        MediaItem.ClippingConfiguration.Builder()
          .setStartPositionMs(window.startMs)
          .setEndPositionMs(window.endMs)
          .build()
      } else {
        MediaItem.ClippingConfiguration.UNSET
      }
    return item.buildUpon()
      .setClippingConfiguration(clippingConfig)
      .build()
  }
}
