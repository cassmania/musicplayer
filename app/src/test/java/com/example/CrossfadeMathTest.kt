package com.example

import com.example.playback.CrossfadeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeMathTest {
  @Test
  fun equalPowerGains_maintainConstantEnergyAcrossTransition() {
    assertEquals(1f, CrossfadeMath.outgoingGain(0f), 0.001f)
    assertEquals(0f, CrossfadeMath.incomingGain(0f), 0.001f)
    assertEquals(0f, CrossfadeMath.outgoingGain(1f), 0.001f)
    assertEquals(1f, CrossfadeMath.incomingGain(1f), 0.001f)

    val steps = listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)
    for (t in steps) {
      val outG = CrossfadeMath.outgoingGain(t)
      val inG = CrossfadeMath.incomingGain(t)
      val powerSum = outG * outG + inG * inG
      assertEquals(1f, powerSum, 0.002f)
    }
  }

  @Test
  fun effectiveFadeDuration_capsProportionallyForShortTracks() {
    assertEquals(0L, CrossfadeMath.computeEffectiveFadeMs(4, 2500L))
    assertEquals(4000L, CrossfadeMath.computeEffectiveFadeMs(4, 180_000L))
    assertEquals(2100L, CrossfadeMath.computeEffectiveFadeMs(8, 5000L))
    assertEquals(12_000L, CrossfadeMath.computeEffectiveFadeMs(30, 240_000L))
  }

  @Test
  fun shouldTriggerCrossfade_respectsWindowAndPlaybackState() {
    assertTrue(
      CrossfadeMath.shouldTriggerCrossfade(
        isPlaying = true,
        crossfadeEnabled = true,
        positionMs = 176_500L,
        durationMs = 180_000L,
        effectiveFadeMs = 4000L,
        hasNextTrack = true,
      ),
    )
    assertFalse(
      CrossfadeMath.shouldTriggerCrossfade(
        isPlaying = true,
        crossfadeEnabled = true,
        positionMs = 170_000L,
        durationMs = 180_000L,
        effectiveFadeMs = 4000L,
        hasNextTrack = true,
      ),
    )
    assertFalse(
      CrossfadeMath.shouldTriggerCrossfade(
        isPlaying = true,
        crossfadeEnabled = false,
        positionMs = 176_500L,
        durationMs = 180_000L,
        effectiveFadeMs = 4000L,
        hasNextTrack = true,
      ),
    )
    assertFalse(
      CrossfadeMath.shouldTriggerCrossfade(
        isPlaying = true,
        crossfadeEnabled = true,
        positionMs = 176_500L,
        durationMs = 180_000L,
        effectiveFadeMs = 4000L,
        hasNextTrack = false,
      ),
    )
  }
}
