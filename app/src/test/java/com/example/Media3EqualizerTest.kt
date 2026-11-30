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

  @Test
  fun media3AudioProcessor_preventsClippingOnHotFlacFloatAnd24BitPcm() {
    var observedPeak = 0f
    val processor =
      Media3EqualizerAudioProcessor(
        onSignalLevel = { _, peak -> observedPeak = peak },
      )

    // Test 32-bit float PCM (used by Media3 DefaultAudioSink with float output for FLAC)
    val floatFmt = AudioFormat(96000, 2, C.ENCODING_PCM_FLOAT)
    assertEquals(floatFmt, processor.configure(floatFmt))
    processor.flush()
    processor.updateEq(
      enabled = true,
      bands10 = listOf(8f, 7f, 5f, 3f, 0f, 2f, 4f, 6f, 7f, 6f),
      virtualizerStrength = 800,
      reverbIndex = 5,
      bassStrength = 800,
    )

    val frames = 512
    val floatBuf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until frames) {
      // Near 0 dBFS lossless FLAC sine wave
      val sample = (sin(2.0 * PI * 65.0 * i / 96000.0) * 0.98).toFloat()
      floatBuf.putFloat(sample)
      floatBuf.putFloat(sample)
    }
    floatBuf.flip()

    processor.queueInput(floatBuf)
    val floatOut = processor.output
    assertEquals(frames * 2 * 4, floatOut.remaining())
    while (floatOut.hasRemaining()) {
      val s = floatOut.getFloat()
      assertTrue("Float output sample $s clipped beyond 0.99!", kotlin.math.abs(s) <= 0.99f)
    }
    assertTrue("Signal level peak should be bounded < 0.99, was $observedPeak", observedPeak <= 0.99f)

    // Test 24-bit PCM (common Hi-Res FLAC decoding output)
    val pcm24Fmt = AudioFormat(48000, 2, C.ENCODING_PCM_24BIT)
    assertEquals(pcm24Fmt, processor.configure(pcm24Fmt))
    processor.flush()
    val pcm24Buf = ByteBuffer.allocateDirect(frames * 2 * 3).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until frames) {
      val raw = (sin(2.0 * PI * 110.0 * i / 48000.0) * 8_000_000.0).toInt()
      pcm24Buf.put((raw and 0xFF).toByte())
      pcm24Buf.put(((raw ushr 8) and 0xFF).toByte())
      pcm24Buf.put(((raw ushr 16) and 0xFF).toByte())
      pcm24Buf.put((raw and 0xFF).toByte())
      pcm24Buf.put(((raw ushr 8) and 0xFF).toByte())
      pcm24Buf.put(((raw ushr 16) and 0xFF).toByte())
    }
    pcm24Buf.flip()

    processor.queueInput(pcm24Buf)
    val pcm24Out = processor.output
    assertEquals(frames * 2 * 3, pcm24Out.remaining())
    processor.reset()
  }
}
