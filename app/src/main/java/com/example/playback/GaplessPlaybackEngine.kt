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
  TRUE_GAPLESS,
  FULL_CROSSFADE,
}

/**
 * Coordinates true sample-accurate Media3 gapless album playback (relying on container/encoder
 * GaplessInfoHolder trimming in ExoPlayer without destructive artificial tail chopping or
 * silence-skipping artifacts) alongside optional equal-power dual-deck crossfading.
 */
object GaplessPlaybackEngine {
  fun computeClippingWindow(
    @Suppress("UNUSED_PARAMETER") durationMs: Long,
    @Suppress("UNUSED_PARAMETER") gaplessEnabled: Boolean,
  ): ClippingWindow =
    ClippingWindow(
      startMs = 0L,
      endMs = C.TIME_END_OF_SOURCE,
      isClipped = false,
    )

  fun resolveTransitionMode(crossfadeEnabled: Boolean, gaplessEnabled: Boolean): TransitionMode =
    when {
      crossfadeEnabled -> TransitionMode.FULL_CROSSFADE
      gaplessEnabled -> TransitionMode.TRUE_GAPLESS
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
      TransitionMode.TRUE_GAPLESS -> 0L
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
    if (mode != TransitionMode.FULL_CROSSFADE || !isPlaying || !hasNextTrack || effectiveFadeMs <= 0L) {
      return false
    }
    if (durationMs <= effectiveFadeMs) return false
    val remaining = durationMs - positionMs
    return remaining in 40L..effectiveFadeMs
  }

  fun applyClippingToMediaItem(
    item: MediaItem,
    @Suppress("UNUSED_PARAMETER") durationMs: Long,
    @Suppress("UNUSED_PARAMETER") gaplessEnabled: Boolean,
  ): MediaItem {
    // Preserve native container frames & GaplessInfoHolder trimming without artificial time clipping
    if (item.clippingConfiguration == MediaItem.ClippingConfiguration.UNSET) {
      return item
    }
    return item.buildUpon()
      .setClippingConfiguration(MediaItem.ClippingConfiguration.UNSET)
      .build()
  }
}
