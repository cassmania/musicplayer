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

class GaplessPlaybackTest {
  @Test
  fun clippingWindowPreservesAllLosslessAndAlbumFrames() {
    val window = GaplessPlaybackEngine.computeClippingWindow(180_000L, gaplessEnabled = true)
    assertFalse(window.isClipped)
    assertEquals(0L, window.startMs)
    assertEquals(C.TIME_END_OF_SOURCE, window.endMs)

    val disabled = GaplessPlaybackEngine.computeClippingWindow(180_000L, gaplessEnabled = false)
    assertFalse(disabled.isClipped)
    assertEquals(0L, disabled.startMs)
    assertEquals(C.TIME_END_OF_SOURCE, disabled.endMs)
  }

  @Test
  fun applyClippingToMediaItemPreservesNativeUnclippedItem() {
    val base =
      MediaItem.Builder()
        .setMediaId("track_1")
        .setMediaMetadata(MediaMetadata.Builder().setTitle("Midnight Pulse").build())
        .build()

    val item = GaplessPlaybackEngine.applyClippingToMediaItem(base, durationMs = 15_000L, gaplessEnabled = true)
    assertEquals("track_1", item.mediaId)
    assertEquals("Midnight Pulse", item.mediaMetadata.title?.toString())
    assertEquals(MediaItem.ClippingConfiguration.UNSET, item.clippingConfiguration)

    val legacyClipped =
      base.buildUpon()
        .setClippingConfiguration(
          MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(18L)
            .setEndPositionMs(14_958L)
            .build(),
        )
        .build()
    val cleared = GaplessPlaybackEngine.applyClippingToMediaItem(legacyClipped, durationMs = 15_000L, gaplessEnabled = true)
    assertEquals(MediaItem.ClippingConfiguration.UNSET, cleared.clippingConfiguration)
  }

  @Test
  fun transitionModeAndFadeDurationSelectTrueGaplessOrCrossfade() {
    assertEquals(
      TransitionMode.NONE,
      GaplessPlaybackEngine.resolveTransitionMode(crossfadeEnabled = false, gaplessEnabled = false),
    )
    assertEquals(
      TransitionMode.TRUE_GAPLESS,
      GaplessPlaybackEngine.resolveTransitionMode(crossfadeEnabled = false, gaplessEnabled = true),
    )
    assertEquals(
      TransitionMode.FULL_CROSSFADE,
      GaplessPlaybackEngine.resolveTransitionMode(crossfadeEnabled = true, gaplessEnabled = true),
    )

    // True gapless does NOT smear album tracks with a 300ms crossfade overlap
    assertEquals(
      0L,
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
  fun shouldTriggerTransitionOnlyFiresWhenFullCrossfadeEnabled() {
    assertFalse(
      GaplessPlaybackEngine.shouldTriggerTransition(
        isPlaying = true,
        crossfadeEnabled = false,
        gaplessEnabled = true,
        positionMs = 14_780L,
        durationMs = 15_000L,
        effectiveFadeMs = 300L,
        hasNextTrack = true,
      ),
    )
    assertTrue(
      GaplessPlaybackEngine.shouldTriggerTransition(
        isPlaying = true,
        crossfadeEnabled = true,
        gaplessEnabled = true,
        positionMs = 26_000L,
        durationMs = 30_000L,
        effectiveFadeMs = 5_000L,
        hasNextTrack = true,
      ),
    )
  }
}
