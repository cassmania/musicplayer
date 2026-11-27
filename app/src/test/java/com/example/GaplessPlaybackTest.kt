package com.example

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.playback.GaplessPlaybackEngine
import com.example.playback.TransitionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GaplessPlaybackTest {
  @Test
  fun clippingWindowTrimsPaddingOnlyWhenGaplessEnabledForLongTracks() {
    val clipped = GaplessPlaybackEngine.computeClippingWindow(180_000L, gaplessEnabled = true)
    assertTrue(clipped.isClipped)
    assertEquals(GaplessPlaybackEngine.LEAD_PADDING_CLIP_MS, clipped.startMs)
    assertEquals(180_000L - GaplessPlaybackEngine.TAIL_PADDING_CLIP_MS, clipped.endMs)

    val unclippedDisabled = GaplessPlaybackEngine.computeClippingWindow(180_000L, gaplessEnabled = false)
    assertFalse(unclippedDisabled.isClipped)
    assertEquals(0L, unclippedDisabled.startMs)
    assertEquals(C.TIME_END_OF_SOURCE, unclippedDisabled.endMs)

    val unclippedShort = GaplessPlaybackEngine.computeClippingWindow(3_500L, gaplessEnabled = true)
    assertFalse(unclippedShort.isClipped)
  }

  @Test
  fun applyClippingToMediaItemConfiguresAndClearsExoPlayerClipping() {
    val base =
      MediaItem.Builder()
        .setMediaId("track_1")
        .setUri("file:///sample.mp3")
        .setMediaMetadata(MediaMetadata.Builder().setTitle("Midnight Pulse").build())
        .build()

    val clipped = GaplessPlaybackEngine.applyClippingToMediaItem(base, durationMs = 15_000L, gaplessEnabled = true)
    assertEquals("track_1", clipped.mediaId)
    assertEquals("Midnight Pulse", clipped.mediaMetadata.title?.toString())
    assertEquals(GaplessPlaybackEngine.LEAD_PADDING_CLIP_MS, clipped.clippingConfiguration.startPositionMs)
    assertEquals(15_000L - GaplessPlaybackEngine.TAIL_PADDING_CLIP_MS, clipped.clippingConfiguration.endPositionMs)

    val restored = GaplessPlaybackEngine.applyClippingToMediaItem(clipped, durationMs = 15_000L, gaplessEnabled = false)
    assertEquals(MediaItem.ClippingConfiguration.UNSET, restored.clippingConfiguration)
  }

  @Test
  fun transitionModeAndFadeDurationSelectCorrectExoPlayerStrategy() {
    assertEquals(
      TransitionMode.NONE,
      GaplessPlaybackEngine.resolveTransitionMode(crossfadeEnabled = false, gaplessEnabled = false),
    )
    assertEquals(
      TransitionMode.GAPLESS_CLIP_AND_MICRO_XFADE,
      GaplessPlaybackEngine.resolveTransitionMode(crossfadeEnabled = false, gaplessEnabled = true),
    )
    assertEquals(
      TransitionMode.FULL_CROSSFADE,
      GaplessPlaybackEngine.resolveTransitionMode(crossfadeEnabled = true, gaplessEnabled = true),
    )

    assertEquals(
      GaplessPlaybackEngine.GAPLESS_MICRO_FADE_MS,
      GaplessPlaybackEngine.computeTransitionFadeMs(
        crossfadeEnabled = false,
        crossfadeDurationSec = 6,
        gaplessEnabled = true,
        trackDurationMs = 15_000L,
      ),
    )
    assertEquals(
      6_000L,
      GaplessPlaybackEngine.computeTransitionFadeMs(
        crossfadeEnabled = true,
        crossfadeDurationSec = 6,
        gaplessEnabled = true,
        trackDurationMs = 30_000L,
      ),
    )
    assertEquals(
      0L,
      GaplessPlaybackEngine.computeTransitionFadeMs(
        crossfadeEnabled = false,
        crossfadeDurationSec = 6,
        gaplessEnabled = false,
        trackDurationMs = 15_000L,
      ),
    )
  }

  @Test
  fun shouldTriggerTransitionTriggersMicroFadeInGaplessWindow() {
    assertTrue(
      GaplessPlaybackEngine.shouldTriggerTransition(
        isPlaying = true,
        crossfadeEnabled = false,
        gaplessEnabled = true,
        positionMs = 14_780L,
        durationMs = 15_000L,
        effectiveFadeMs = GaplessPlaybackEngine.GAPLESS_MICRO_FADE_MS,
        hasNextTrack = true,
      ),
    )
    assertFalse(
      GaplessPlaybackEngine.shouldTriggerTransition(
        isPlaying = true,
        crossfadeEnabled = false,
        gaplessEnabled = false,
        positionMs = 14_780L,
        durationMs = 15_000L,
        effectiveFadeMs = GaplessPlaybackEngine.GAPLESS_MICRO_FADE_MS,
        hasNextTrack = true,
      ),
    )
  }
}
