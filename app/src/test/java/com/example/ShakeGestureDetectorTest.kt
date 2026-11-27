package com.example

import com.example.playback.ShakeDetectorStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeGestureDetectorTest {
  @Test
  fun stationaryGravityNeverTriggersShake() {
    val detector = ShakeDetectorStateMachine()
    for (i in 0..20) {
      val triggered =
        detector.onAccelerometerSample(
          ax = 0f,
          ay = 0f,
          az = ShakeDetectorStateMachine.GRAVITY_EARTH,
          timestampMs = i * 50L,
        )
      assertFalse(triggered)
    }
  }

  @Test
  fun singleBumpDoesNotTriggerShake() {
    val detector = ShakeDetectorStateMachine()
    val singleSpike =
      detector.onAccelerometerSample(
        ax = 24f,
        ay = 0f,
        az = 9.8f,
        timestampMs = 100L,
      )
    assertFalse(singleSpike)

    // Subsequent stationary samples should not fire
    assertFalse(detector.onAccelerometerSample(0f, 0f, 9.8f, 250L))
    assertFalse(detector.onAccelerometerSample(0f, 0f, 9.8f, 800L))
  }

  @Test
  fun twoPeaksWithinWindowTriggerSkipAndEnforceCooldown() {
    val detector = ShakeDetectorStateMachine()
    // Peak 1 (~2.65g)
    assertFalse(detector.onAccelerometerSample(25f, 4f, 5f, 1_000L))
    // Same-impulse debounce (< 80ms) does not count as 2nd peak
    assertFalse(detector.onAccelerometerSample(26f, 4f, 5f, 1_040L))
    // Peak 2 after reversal (> 80ms, within 650ms window) triggers shake!
    assertTrue(detector.onAccelerometerSample(-25f, 3f, 4f, 1_220L))

    // Cooldown (1200ms) suppresses follow-through shakes
    assertFalse(detector.onAccelerometerSample(26f, 5f, 4f, 1_450L))
    assertFalse(detector.onAccelerometerSample(-26f, 5f, 4f, 1_650L))

    // After cooldown expires (> 1200ms since 1_220L), a new shake triggers cleanly
    assertFalse(detector.onAccelerometerSample(25f, 0f, 0f, 2_600L))
    assertTrue(detector.onAccelerometerSample(-25f, 0f, 0f, 2_820L))
  }

  @Test
  fun expiredWindowResetsPeakCounter() {
    val detector = ShakeDetectorStateMachine()
    // Peak 1 at t=1000
    assertFalse(detector.onAccelerometerSample(25f, 0f, 0f, 1_000L))
    // Peak 2 arrives too late (at t=1800, > 650ms window) -> resets to peak 1 instead of triggering
    assertFalse(detector.onAccelerometerSample(-25f, 0f, 0f, 1_800L))
    // Peak 3 arrives 180ms later -> triggers!
    assertTrue(detector.onAccelerometerSample(25f, 0f, 0f, 1_980L))
  }

  @Test
  fun normalizedGForceComputesExpectedMagnitude() {
    val resting =
      ShakeDetectorStateMachine.computeNormalizedGForce(
        ax = 0f,
        ay = ShakeDetectorStateMachine.GRAVITY_EARTH,
        az = 0f,
      )
    assertEquals(1.0f, resting, 0.001f)
  }
}
