package com.example

import com.example.playback.CrossfadeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
  fun exactMillisecondFadeDuration_preservesSubSecondAndClampsRange() {
    assertEquals(250, CrossfadeMath.clampDurationMs(50))
    assertEquals(1750, CrossfadeMath.clampDurationMs(1750))
    assertEquals(12_000, CrossfadeMath.clampDurationMs(20_000))

    assertEquals(0L, CrossfadeMath.computeEffectiveFadeMsExact(1500, 1999L))
    assertEquals(350L, CrossfadeMath.computeEffectiveFadeMsExact(350, 120_000L))
    assertEquals(4250L, CrossfadeMath.computeEffectiveFadeMsExact(4250, 180_000L))
    assertEquals(2100L, CrossfadeMath.computeEffectiveFadeMsExact(6500, 5000L))
    assertEquals(12_000L, CrossfadeMath.computeEffectiveFadeMsExact(18_000, 240_000L))
  }

  @Test
  fun parseValidatedDurationMs_acceptsValidIntegersWithinBounds() {
    assertEquals(250, CrossfadeMath.parseValidatedDurationMs("250"))
    assertEquals(4325, CrossfadeMath.parseValidatedDurationMs(" 4325 "))
    assertEquals(12_000, CrossfadeMath.parseValidatedDurationMs("12000"))

    assertNull(CrossfadeMath.parseValidatedDurationMs(""))
    assertNull(CrossfadeMath.parseValidatedDurationMs("abc"))
    assertNull(CrossfadeMath.parseValidatedDurationMs("249"))
    assertNull(CrossfadeMath.parseValidatedDurationMs("12001"))
    assertNull(CrossfadeMath.parseValidatedDurationMs("4.5"))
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
