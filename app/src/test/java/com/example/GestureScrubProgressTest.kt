package com.example

import com.example.ui.components.GestureScrubMath
import com.example.ui.components.ScrubPrecisionTier
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureScrubProgressTest {
  @Test
  fun resolvePrecisionTier_switchesBasedOnVerticalDragDistance() {
    assertEquals(ScrubPrecisionTier.NORMAL, GestureScrubMath.resolvePrecisionTier(0f))
    assertEquals(ScrubPrecisionTier.NORMAL, GestureScrubMath.resolvePrecisionTier(45f))
    assertEquals(ScrubPrecisionTier.HALF, GestureScrubMath.resolvePrecisionTier(80f))
    assertEquals(ScrubPrecisionTier.HALF, GestureScrubMath.resolvePrecisionTier(-110f))
    assertEquals(ScrubPrecisionTier.FINE, GestureScrubMath.resolvePrecisionTier(145f))
    assertEquals(ScrubPrecisionTier.FINE, GestureScrubMath.resolvePrecisionTier(-180f))
  }

  @Test
  fun computeIncrementalFraction_scalesMovementByPrecisionAndClamps() {
    val normalNext =
      GestureScrubMath.computeIncrementalFraction(
        currentFraction = 0.25f,
        deltaXPx = 100f,
        trackWidthPx = 400f,
        precision = ScrubPrecisionTier.NORMAL,
      )
    assertEquals(0.50f, normalNext, 0.0001f)

    val halfNext =
      GestureScrubMath.computeIncrementalFraction(
        currentFraction = 0.25f,
        deltaXPx = 100f,
        trackWidthPx = 400f,
        precision = ScrubPrecisionTier.HALF,
      )
    assertEquals(0.375f, halfNext, 0.0001f)

    val fineNext =
      GestureScrubMath.computeIncrementalFraction(
        currentFraction = 0.25f,
        deltaXPx = 100f,
        trackWidthPx = 400f,
        precision = ScrubPrecisionTier.FINE,
      )
    assertEquals(0.3125f, fineNext, 0.0001f)

    assertEquals(
      1.0f,
      GestureScrubMath.computeIncrementalFraction(0.95f, 200f, 400f, ScrubPrecisionTier.NORMAL),
      0.0001f,
    )
    assertEquals(
      0.0f,
      GestureScrubMath.computeIncrementalFraction(0.05f, -200f, 400f, ScrubPrecisionTier.NORMAL),
      0.0001f,
    )
  }

  @Test
  fun positionBufferedAndDeltaFormatting_computeExactValues() {
    assertEquals(0.5f, GestureScrubMath.computeFraction(90_000L, 180_000L), 0.0001f)
    assertEquals(0.75f, GestureScrubMath.computeBufferedFraction(135_000L, 180_000L), 0.0001f)
    assertEquals(45_000L, GestureScrubMath.resolvePositionMs(0.25f, 180_000L))
    assertEquals("+15s", GestureScrubMath.formatScrubDelta(45_000L, 30_000L))
    assertEquals("-1:05", GestureScrubMath.formatScrubDelta(25_000L, 90_000L))
  }
}
