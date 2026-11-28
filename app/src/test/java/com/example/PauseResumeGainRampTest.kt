package com.example

import com.example.playback.GainRampPhase
import com.example.playback.GainRampStatus
import com.example.playback.GainRampTelemetry
import com.example.playback.PauseResumeGainRampMath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseResumeGainRampTest {

  @After
  fun tearDown() {
    GainRampTelemetry.clear()
  }

  @Test
  fun smoothStep_isMonotonicAndZeroSlopeAtEndpoints() {
    assertEquals(0f, PauseResumeGainRampMath.smoothStep(0f), 1e-4f)
    assertEquals(0.5f, PauseResumeGainRampMath.smoothStep(0.5f), 1e-4f)
    assertEquals(1f, PauseResumeGainRampMath.smoothStep(1f), 1e-4f)

    // S-curve starts gently near 0 and accelerates smoothly through 0.5
    val early = PauseResumeGainRampMath.smoothStep(0.1f)
    val mid = PauseResumeGainRampMath.smoothStep(0.5f)
    val late = PauseResumeGainRampMath.smoothStep(0.9f)
    assertTrue(early < 0.05f)
    assertTrue(early < mid && mid < late)
    assertTrue(late > 0.95f)
  }

  @Test
  fun interpolateGain_handlesPauseRampDownResumeRampUpAndMidFadeReversal() {
    // Pause ramp-down: 1.0f -> 0.0f
    assertEquals(1f, PauseResumeGainRampMath.interpolateGain(1f, 0f, 0f), 1e-4f)
    assertEquals(0.5f, PauseResumeGainRampMath.interpolateGain(1f, 0f, 0.5f), 1e-4f)
    assertEquals(0f, PauseResumeGainRampMath.interpolateGain(1f, 0f, 1f), 1e-4f)

    // Resume ramp-up from 0.0f -> 1.0f
    assertEquals(0f, PauseResumeGainRampMath.interpolateGain(0f, 1f, 0f), 1e-4f)
    assertEquals(0.5f, PauseResumeGainRampMath.interpolateGain(0f, 1f, 0.5f), 1e-4f)
    assertEquals(1f, PauseResumeGainRampMath.interpolateGain(0f, 1f, 1f), 1e-4f)

    // Reversal mid-fade from 0.4f -> 1.0f
    val revStart = PauseResumeGainRampMath.interpolateGain(0.4f, 1f, 0f)
    val revMid = PauseResumeGainRampMath.interpolateGain(0.4f, 1f, 0.5f)
    val revEnd = PauseResumeGainRampMath.interpolateGain(0.4f, 1f, 1f)
    assertEquals(0.4f, revStart, 1e-4f)
    assertEquals(0.7f, revMid, 1e-4f)
    assertEquals(1f, revEnd, 1e-4f)
  }

  @Test
  fun scaledDurationMs_scalesProportionallyForPartialFades() {
    assertEquals(320L, PauseResumeGainRampMath.scaledDurationMs(320, currentGain = 1f, targetGain = 0f))
    assertEquals(160L, PauseResumeGainRampMath.scaledDurationMs(320, currentGain = 0.5f, targetGain = 0f))
    assertEquals(140L, PauseResumeGainRampMath.scaledDurationMs(280, currentGain = 0.5f, targetGain = 1f))
    assertEquals(0L, PauseResumeGainRampMath.scaledDurationMs(320, currentGain = 0.005f, targetGain = 0f))
  }

  @Test
  fun clampDurationMs_andTelemetry_enforceBoundsAndResetCleanly() {
    assertEquals(PauseResumeGainRampMath.MIN_DURATION_MS, PauseResumeGainRampMath.clampDurationMs(10))
    assertEquals(PauseResumeGainRampMath.MAX_DURATION_MS, PauseResumeGainRampMath.clampDurationMs(5000))
    assertEquals(350, PauseResumeGainRampMath.clampDurationMs(350))

    GainRampTelemetry.update(
      GainRampStatus(phase = GainRampPhase.RAMPING_DOWN, currentGain = 0.62f, targetDurationMs = 320),
    )
    assertEquals(GainRampPhase.RAMPING_DOWN, GainRampTelemetry.status.value.phase)
    assertEquals(0.62f, GainRampTelemetry.status.value.currentGain, 1e-4f)

    GainRampTelemetry.clear()
    assertEquals(GainRampPhase.IDLE, GainRampTelemetry.status.value.phase)
    assertEquals(1f, GainRampTelemetry.status.value.currentGain, 1e-4f)
  }
}
