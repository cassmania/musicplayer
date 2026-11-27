package com.example

import com.example.ui.components.SeekHapticCue
import com.example.ui.components.SeekMarkerCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekMarkerHapticTest {
  @Test
  fun markerIndexAndMajorMilestones_alignWithQuarterAndFivePercentMarkers() {
    assertEquals(0, SeekMarkerCalculator.markerIndex(0f))
    assertEquals(5, SeekMarkerCalculator.markerIndex(0.25f))
    assertEquals(10, SeekMarkerCalculator.markerIndex(0.50f))
    assertEquals(15, SeekMarkerCalculator.markerIndex(0.75f))
    assertEquals(20, SeekMarkerCalculator.markerIndex(1f))

    assertTrue(SeekMarkerCalculator.isMajorMilestone(0))
    assertTrue(SeekMarkerCalculator.isMajorMilestone(5))
    assertTrue(SeekMarkerCalculator.isMajorMilestone(10))
    assertTrue(SeekMarkerCalculator.isMajorMilestone(15))
    assertTrue(SeekMarkerCalculator.isMajorMilestone(20))

    assertFalse(SeekMarkerCalculator.isMajorMilestone(1))
    assertFalse(SeekMarkerCalculator.isMajorMilestone(6))
    assertFalse(SeekMarkerCalculator.isMajorMilestone(13))
  }

  @Test
  fun evaluateStepCue_distinguishesMinorTicksMajorMilestonesAndJitterThrottle() {
    // Staying within same 5% marker emits NONE
    val sameBucket = SeekMarkerCalculator.evaluateStepCue(previousIndex = 2, newFraction = 0.11f, elapsedSinceLastMs = 60L)
    assertEquals(2, sameBucket.markerIndex)
    assertEquals(SeekHapticCue.NONE, sameBucket.cue)

    // Crossing onto 15% (index 3) after cooldown emits MINOR_TICK
    val minorCross = SeekMarkerCalculator.evaluateStepCue(previousIndex = 2, newFraction = 0.15f, elapsedSinceLastMs = 60L)
    assertEquals(3, minorCross.markerIndex)
    assertEquals(SeekHapticCue.MINOR_TICK, minorCross.cue)

    // Crossing onto 25% (index 5) after cooldown emits MAJOR_MILESTONE
    val majorCross = SeekMarkerCalculator.evaluateStepCue(previousIndex = 4, newFraction = 0.25f, elapsedSinceLastMs = 60L)
    assertEquals(5, majorCross.markerIndex)
    assertEquals(SeekHapticCue.MAJOR_MILESTONE, majorCross.cue)

    // Crossing too rapidly (< minIntervalMs) updates index but suppresses double-buzz
    val throttled = SeekMarkerCalculator.evaluateStepCue(previousIndex = 4, newFraction = 0.25f, elapsedSinceLastMs = 10L)
    assertEquals(5, throttled.markerIndex)
    assertEquals(SeekHapticCue.NONE, throttled.cue)
  }
}
