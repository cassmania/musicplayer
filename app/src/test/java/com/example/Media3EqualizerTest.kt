package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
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
  fun media3AudioProcessor_processes16BitPcmWithBassBoost() {
    var observedRate = 0
    var observedChannels = 0
    var observedActive = false
    val processor =
      Media3EqualizerAudioProcessor { rate, ch, active ->
        observedRate = rate
        observedChannels = ch
        observedActive = active
      }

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
}
