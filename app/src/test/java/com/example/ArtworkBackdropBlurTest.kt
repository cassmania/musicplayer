package com.example

import androidx.compose.ui.unit.dp
import com.example.model.GlassBlurIntensity
import com.example.ui.components.ArtworkBlurEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkBackdropBlurTest {
  @Test
  fun backdropBlurDpIsHighIntensityAcrossAllPresets() {
    GlassBlurIntensity.entries.forEach { intensity ->
      val dp = ArtworkBlurEngine.computeBackdropBlurDp(intensity)
      assertTrue("Expected high-intensity blur >= 48dp for $intensity, got $dp", dp >= 48.dp)
    }
    assertTrue(
      ArtworkBlurEngine.computeBackdropBlurDp(GlassBlurIntensity.DEEP) >
        ArtworkBlurEngine.computeBackdropBlurDp(GlassBlurIntensity.FROSTED),
    )
    assertTrue(
      ArtworkBlurEngine.computeBackdropBlurDp(GlassBlurIntensity.FROSTED) >
        ArtworkBlurEngine.computeBackdropBlurDp(GlassBlurIntensity.CLEAR),
    )
  }

  @Test
  fun softwareBlurPreservesUniformColorBuffer() {
    val width = 24
    val height = 24
    val solidBlue = 0xFF1E88E5.toInt()
    val pixels = IntArray(width * height) { solidBlue }

    ArtworkBlurEngine.blurArgbPixels(pixels, width, height, radius = 8, passes = 3)

    pixels.forEach { px ->
      assertEquals(solidBlue, px)
    }
  }

  @Test
  fun softwareBlurSmoothsSharpContrastEdgeGradually() {
    val width = 32
    val height = 16
    val leftWhite = 0xFFFFFFFF.toInt()
    val rightBlack = 0xFF000000.toInt()
    val pixels =
      IntArray(width * height) { idx ->
        val x = idx % width
        if (x < width / 2) leftWhite else rightBlack
      }

    ArtworkBlurEngine.blurArgbPixels(pixels, width, height, radius = 6, passes = 3)

    val row = height / 2
    val nearEdgeLeft = (pixels[row * width + (width / 2 - 1)] ushr 16) and 0xFF
    val nearEdgeRight = (pixels[row * width + (width / 2)] ushr 16) and 0xFF
    val farLeft = (pixels[row * width + 1] ushr 16) and 0xFF
    val farRight = (pixels[row * width + width - 2] ushr 16) and 0xFF

    assertTrue("Far left should remain bright: $farLeft", farLeft > 220)
    assertTrue("Far right should remain dark: $farRight", farRight < 35)
    assertTrue("Edge should blend smoothly ($nearEdgeLeft vs $nearEdgeRight)", nearEdgeLeft in 100..200)
    assertTrue("Edge right should blend smoothly ($nearEdgeRight)", nearEdgeRight in 55..155)
    assertTrue(farLeft > nearEdgeLeft && nearEdgeLeft >= nearEdgeRight && nearEdgeRight > farRight)
  }
}
