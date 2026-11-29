package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.example.playback.AudioVisualizerAnalyzer
import com.example.playback.Media3EqualizerAudioProcessor
import com.example.playback.VISUALIZER_BAND_COUNT
import com.example.playback.VISUALIZER_FFT_SIZE
import com.example.playback.VISUALIZER_WAVEFORM_POINTS
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioVisualizerTest {
  @Test
  fun fftAnalyzer_distinguishesLowVsHighFrequencyTones() {
    val sampleRate = 44100
    val lowAnalyzer = AudioVisualizerAnalyzer()
    val lowSamples =
      FloatArray(VISUALIZER_FFT_SIZE) { i ->
        (0.75 * sin(2.0 * PI * 180.0 * i / sampleRate.toDouble())).toFloat()
      }
    // Feed two frames to pass attack smoothing
    lowAnalyzer.processPcmFrame(lowSamples, lowSamples.size, sampleRate)
    val lowFrame = lowAnalyzer.processPcmFrame(lowSamples, lowSamples.size, sampleRate)

    assertEquals(VISUALIZER_BAND_COUNT, lowFrame.spectrumBins.size)
    assertEquals(VISUALIZER_BAND_COUNT, lowFrame.peakHoldBins.size)
    assertEquals(VISUALIZER_WAVEFORM_POINTS, lowFrame.waveformSamples.size)

    val lowBandMax = lowFrame.spectrumBins.take(10).maxOrNull() ?: 0f
    val highBandAvgForLowTone = lowFrame.spectrumBins.drop(20).average().toFloat()
    assertTrue("Expected low band energy ($lowBandMax) > high band ($highBandAvgForLowTone)", lowBandMax > highBandAvgForLowTone + 0.25f)

    val highAnalyzer = AudioVisualizerAnalyzer()
    val highSamples =
      FloatArray(VISUALIZER_FFT_SIZE) { i ->
        (0.75 * sin(2.0 * PI * 5000.0 * i / sampleRate.toDouble())).toFloat()
      }
    highAnalyzer.processPcmFrame(highSamples, highSamples.size, sampleRate)
    val highFrame = highAnalyzer.processPcmFrame(highSamples, highSamples.size, sampleRate)

    val highBandMax = highFrame.spectrumBins.drop(20).maxOrNull() ?: 0f
    val lowBandAvgForHighTone = highFrame.spectrumBins.take(8).average().toFloat()
    assertTrue("Expected high band energy ($highBandMax) > low band ($lowBandAvgForHighTone)", highBandMax > lowBandAvgForHighTone + 0.25f)
  }

  @Test
  fun waveformAndPeakHold_stayBoundedAndDecayTowardSilence() {
    val analyzer = AudioVisualizerAnalyzer()
    val sampleRate = 48000
    val tone =
      FloatArray(VISUALIZER_FFT_SIZE) { i ->
        (0.85 * sin(2.0 * PI * 440.0 * i / sampleRate.toDouble())).toFloat()
      }

    val activeFrame = analyzer.processPcmFrame(tone, tone.size, sampleRate)
    assertTrue(activeFrame.rmsLevel > 0.2f)
    assertTrue(activeFrame.waveformSamples.all { it in -1f..1f })
    assertTrue(activeFrame.waveformSamples.any { it > 0.2f })
    assertTrue(activeFrame.waveformSamples.any { it < -0.2f })
    assertTrue(activeFrame.peakHoldBins.maxOrNull()!! >= activeFrame.spectrumBins.maxOrNull()!! - 0.001f)

    var decayed = activeFrame
    repeat(40) {
      decayed = analyzer.decayIdleStep(sampleRateHz = sampleRate, isPlaying = false)
    }
    assertEquals(0f, decayed.rmsLevel, 0.001f)
    assertTrue(decayed.spectrumBins.all { it == 0f })
    assertTrue(decayed.peakHoldBins.all { it == 0f })
    assertTrue(decayed.waveformSamples.all { abs(it) < 0.005f })
  }

  @Test
  fun media3Processor_capturesVisualizerSamplesForPassThroughAndEq() {
    var capturedCount = 0
    var capturedRate = 0
    var capturedMaxAbs = 0f

    val processor =
      Media3EqualizerAudioProcessor(
        onVisualizerSamples = { samples, count, rateHz ->
          capturedCount = count
          capturedRate = rateHz
          var maxA = 0f
          for (i in 0 until count) {
            val a = abs(samples[i])
            if (a > maxA) maxA = a
          }
          capturedMaxAbs = maxA
        },
      )

    processor.configure(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
    processor.flush()
    processor.updateEq(enabled = false, bands10 = List(10) { 0f })

    val frames = 512
    val input = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until frames) {
      val s = (sin(2.0 * PI * 880.0 * i / 44100.0) * 16000.0).toInt().toShort()
      input.putShort(s)
      input.putShort(s)
    }
    input.flip()

    processor.queueInput(input)
    assertEquals(VISUALIZER_FFT_SIZE, capturedCount)
    assertEquals(44100, capturedRate)
    assertTrue("Expected captured PCM amplitude > 0.2, was $capturedMaxAbs", capturedMaxAbs > 0.2f)

    // Verify DSP-active path also triggers visualizer snapshot after flush + new buffer
    capturedCount = 0
    capturedMaxAbs = 0f
    Thread.sleep(32)
    processor.updateEq(enabled = true, bands10 = listOf(4f, 3f, 2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f))
    val input2 = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until frames) {
      val s = (sin(2.0 * PI * 220.0 * i / 44100.0) * 14000.0).toInt().toShort()
      input2.putShort(s)
      input2.putShort(s)
    }
    input2.flip()

    processor.queueInput(input2)
    assertEquals(VISUALIZER_FFT_SIZE, capturedCount)
    assertTrue("Expected captured DSP PCM amplitude > 0.15, was $capturedMaxAbs", capturedMaxAbs > 0.15f)
    processor.reset()
  }
}
