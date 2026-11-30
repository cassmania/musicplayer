package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.example.playback.AudioFxLiveBridge
import com.example.playback.AudioFxTelemetry
import com.example.playback.EqHeadroomMath
import com.example.playback.LiveAudioFxParams
import com.example.playback.Media3EqualizerAudioProcessor
import com.example.rust.RustAudioBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Media3EqualizerTest {
  @Test
  fun builtinPresets_includeBassBoostAcousticAndVocal() {
    val presets = RustAudioBridge.loadBuiltinPresets()
    val ids = presets.map { it.id }.toSet()
    assertTrue(ids.contains("bass"))
    assertTrue(ids.contains("acoustic"))
    assertTrue(ids.contains("vocal"))
    assertTrue(ids.contains("flat"))

    val bass = presets.first { it.id == "bass" }
    assertTrue(bass.bands10[0] > bass.bands10[5])
    assertTrue(bass.bassBoost >= 800)

    val vocal = presets.first { it.id == "vocal" }
    assertTrue(vocal.bands10[5] > vocal.bands10[0])
  }

  @Test
  fun graphicEqCatalog_exposesStandard5BandAnd10BandFrequencies() {
    assertEquals(listOf("60Hz", "250Hz", "1kHz", "4kHz", "16kHz"), com.example.model.BuiltinCatalog.bands5Labels)
    assertEquals(10, com.example.model.BuiltinCatalog.bands10Labels.size)
    assertEquals(5, com.example.model.BuiltinCatalog.bands5Hz.size)
    assertEquals(10, com.example.model.BuiltinCatalog.bands10Hz.size)
  }

  @Test
  fun media3AudioProcessor_processes16BitPcmWithBassBoost() {
    var observedRate = 0
    var observedChannels = 0
    var observedActive = false
    val processor =
      Media3EqualizerAudioProcessor(
        onFormatChanged = { rate, ch, active ->
          observedRate = rate
          observedChannels = ch
          observedActive = active
        },
      )

    val format = AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)
    val configured = processor.configure(format)
    assertEquals(format, configured)
    processor.flush()

    val bassPreset = RustAudioBridge.loadBuiltinPresets().first { it.id == "bass" }
    processor.updateEq(enabled = true, bands10 = bassPreset.bands10)
    assertTrue(processor.isActive)
    assertEquals(44100, observedRate)
    assertEquals(2, observedChannels)
    assertTrue(observedActive)

    val frames = 256
    val input = ByteBuffer.allocateDirect(frames * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until frames) {
      val sample = (sin(2.0 * PI * 60.0 * i / 44100.0) * 12000.0).toInt().toShort()
      input.putShort(sample)
      input.putShort(sample)
    }
    input.flip()

    processor.queueInput(input)
    val output = processor.output
    assertNotNull(output)
    assertEquals(frames * 2 * 2, output.remaining())
    assertFalse(input.hasRemaining())

    processor.reset()
  }

  @Test
  fun headroomMathAndLiveBridge_trackAppliedGainAttenuation() {
    assertEquals(0f, EqHeadroomMath.computeHeadroomAttenuationDb(List(10) { 0f }), 0.001f)
    val heavyBoost = listOf(12f, 10f, 6f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
    val trimDb = EqHeadroomMath.computeHeadroomAttenuationDb(heavyBoost)
    assertTrue(trimDb < -1.0f)
    // 올린 만큼 이상 미리 낮춰야 0dBFS 음원(FLAC)도 깎이지 않는다
    val classical = floatArrayOf(3.5f, 2.5f, 1.5f, 0f, -0.5f, 0f, 1.5f, 2.5f, 3.5f, 4f)
    assertTrue(EqHeadroomMath.computeHeadroomGain(classical) * Math.pow(10.0, 4.0 / 20).toFloat() <= 1f)

    val params =
      LiveAudioFxParams(
        eqEnabled = true,
        activeEqPresetId = "custom",
        is10BandMode = true,
        bands10 = heavyBoost,
        bassBoost = 400,
        virtualizer = 300,
        reverbIndex = 1,
      )
    AudioFxLiveBridge.publish(params)
    assertEquals(params, AudioFxLiveBridge.liveParams.value)

    AudioFxTelemetry.updateAppliedEq(enabled = true, bands10 = heavyBoost)
    assertEquals(12f, AudioFxTelemetry.status.value.appliedBands10[0], 0.001f)
    assertTrue(AudioFxTelemetry.status.value.headroomAttenuationDb < -1.0f)

    AudioFxTelemetry.updateAppliedEq(enabled = false, bands10 = heavyBoost)
    assertEquals(0f, AudioFxTelemetry.status.value.appliedBands10[0], 0.001f)
    assertEquals(0f, AudioFxTelemetry.status.value.headroomAttenuationDb, 0.001f)
  }

  @Test
  fun media3AudioProcessor_appliesSoftwareVirtualizerAndReverbSafely() {
    var lastRms = 0f
    var lastPeak = 0f
    val processor =
      Media3EqualizerAudioProcessor(
        onFormatChanged = { _, _, _ -> },
        onSignalLevel = { rms, peak ->
          lastRms = rms
          lastPeak = peak
        },
      )

    processor.configure(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
    processor.flush()
    processor.updateEq(
      enabled = true,
      bands10 = List(10) { 0f },
      virtualizerStrength = 700,
      reverbIndex = 5,
    )
    assertTrue(processor.isActive)

    val frames = 256
    val input = ByteBuffer.allocateDirect(frames * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until frames) {
      val left = (sin(2.0 * PI * 440.0 * i / 44100.0) * 14000.0).toInt().toShort()
      val right = (sin(2.0 * PI * 440.0 * i / 44100.0) * 4000.0).toInt().toShort()
      input.putShort(left)
      input.putShort(right)
    }
    input.flip()

    processor.queueInput(input)
    val output = processor.output
    assertNotNull(output)
    assertEquals(frames * 2 * 2, output.remaining())
    assertTrue(lastRms > 0f)
    assertTrue(lastPeak >= lastRms)

    processor.reset()
  }
}
