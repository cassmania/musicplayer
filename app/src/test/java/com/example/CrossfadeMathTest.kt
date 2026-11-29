package com.example

import com.example.model.CrossfadeCurve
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
  fun linearAndSCurveGains_sumToUnityAndStayBounded() {
    val steps = listOf(0f, 0.2f, 0.5f, 0.8f, 1f)
    for (t in steps) {
      val linOut = CrossfadeMath.outgoingGain(t, CrossfadeCurve.LINEAR)
      val linIn = CrossfadeMath.incomingGain(t, CrossfadeCurve.LINEAR)
      assertEquals(1f, linOut + linIn, 0.001f)

      val sOut = CrossfadeMath.outgoingGain(t, CrossfadeCurve.S_CURVE)
      val sIn = CrossfadeMath.incomingGain(t, CrossfadeCurve.S_CURVE)
      assertEquals(1f, sOut + sIn, 0.001f)
    }
    assertEquals(0.5f, CrossfadeMath.outgoingGain(0.5f, CrossfadeCurve.S_CURVE), 0.001f)
    assertTrue(CrossfadeMath.incomingGain(0.25f, CrossfadeCurve.S_CURVE) < 0.25f)
    assertTrue(CrossfadeMath.incomingGain(0.75f, CrossfadeCurve.S_CURVE) > 0.75f)
  }

  @Test
  fun manualSkipFadeMs_capsAt2500AndRespectsRemainingAndNextDurations() {
    assertEquals(2500L, CrossfadeMath.computeManualSkipFadeMs(6000, 120_000L, 180_000L))
    assertEquals(1200L, CrossfadeMath.computeManualSkipFadeMs(1200, 60_000L, 120_000L))
    assertEquals(0L, CrossfadeMath.computeManualSkipFadeMs(4000, 300L, 180_000L))
    assertEquals(900L, CrossfadeMath.computeManualSkipFadeMs(4000, 1000L, 180_000L))
    assertEquals(0L, CrossfadeMath.computeManualSkipFadeMs(4000, 60_000L, 1500L))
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
