package com.example

import com.example.rust.RustAudioBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RustAudioBridgeTest {
  @Test
  fun builtinPresets_have24EntriesWith10Bands() {
    val presets = RustAudioBridge.loadBuiltinPresets()
    assertEquals(24, presets.size)
    assertTrue(presets.all { it.bands10.size == 10 })
  }

  @Test
  fun resampleEqToHardware_interpolatesMillibelsCorrectly() {
    val bands10 = floatArrayOf(4f, 4f, 3f, 2f, -1f, 1.5f, 2.5f, 3.5f, 4.5f, 4f)
    val hw5 = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
    val resampled = RustAudioBridge.resampleEqToHardware(bands10, hw5)
    assertEquals(5, resampled.size)
    assertTrue(resampled[0] in 350..450)
    assertTrue(resampled[4] in 380..460)
  }

  @Test
  fun verifyObsidianBundle_checksMinAppVersion() {
    val manifest = """{"id":"macamp","version":"1.2.0","minAppVersion":"1.1.0"}"""
    val versions = """{"1.2.0":{"minAppVersion":"1.1.0"}}"""
    assertTrue(RustAudioBridge.verifyObsidianBundle(manifest, versions, "1.2.0"))
    assertFalse(RustAudioBridge.verifyObsidianBundle(manifest, versions, "1.0.0"))
  }

  @Test
  fun computePeakingBiquad_producesFiniteNormalizedCoefficients() {
    val c = RustAudioBridge.computePeakingBiquad(44100f, 1000f, 1.41f, 4.0f)
    assertTrue(c.b0.isFinite() && c.b0 > 1.0f)
    assertTrue(c.a1.isFinite() && c.a2.isFinite())
  }
}
