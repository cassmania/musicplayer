package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.model.BuiltinCatalog
import com.example.rust.BiquadCoeffs
import com.example.rust.RustAudioBridge
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Media3 [BaseAudioProcessor] implementing a real-time 10-band peaking biquad equalizer
 * inside ExoPlayer's [androidx.media3.exoplayer.audio.DefaultAudioSink].
 */
@UnstableApi
class Media3EqualizerAudioProcessor(
  private val onFormatChanged: (sampleRateHz: Int, channelCount: Int, active: Boolean) -> Unit = { _, _, _ -> },
) : BaseAudioProcessor() {

  @Volatile
  private var eqEnabled: Boolean = true

  @Volatile
  private var targetBands10: FloatArray = FloatArray(10)

  @Volatile
  private var coeffsDirty: Boolean = true

  private var coeffsByBand: Array<BiquadCoeffs> = emptyArray()
  private var stateX1: Array<FloatArray> = emptyArray()
  private var stateX2: Array<FloatArray> = emptyArray()
  private var stateY1: Array<FloatArray> = emptyArray()
  private var stateY2: Array<FloatArray> = emptyArray()

  fun updateEq(enabled: Boolean, bands10: List<Float>) {
    val sanitized = FloatArray(10) { idx -> bands10.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
    eqEnabled = enabled
    targetBands10 = sanitized
    coeffsDirty = true
    val fmt = inputAudioFormat
    if (fmt != AudioFormat.NOT_SET) {
      onFormatChanged(fmt.sampleRate, fmt.channelCount, enabled)
    }
  }

  override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
    if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount <= 0) {
      throw UnhandledAudioFormatException(inputAudioFormat)
    }
    allocateChannelState(inputAudioFormat.channelCount)
    coeffsDirty = true
    onFormatChanged(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, eqEnabled)
    return inputAudioFormat
  }

  override fun queueInput(inputBuffer: ByteBuffer) {
    val remaining = inputBuffer.remaining()
    if (remaining == 0) return

    val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
    val sampleRate = inputAudioFormat.sampleRate.toFloat().coerceAtLeast(8000f)
    val bands = targetBands10
    val hasActiveGain = eqEnabled && bands.any { abs(it) >= 0.05f }

    val outputBuffer = replaceOutputBuffer(remaining)
    outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

    if (!hasActiveGain) {
      outputBuffer.put(inputBuffer)
      outputBuffer.flip()
      return
    }

    if (coeffsDirty || coeffsByBand.size != 10) {
      rebuildCoefficients(sampleRate, bands)
      coeffsDirty = false
    }

    if (stateX1.size != 10 || stateX1.firstOrNull()?.size != channels) {
      allocateChannelState(channels)
    }

    val readBuf = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    val totalSamples = remaining / 2
    val totalFrames = totalSamples / channels

    // Precompute headroom attenuation when cumulative peak boost is high
    val maxBoostDb = bands.maxOrNull()?.coerceAtLeast(0f) ?: 0f
    val headroomGain = if (maxBoostDb > 3f) 1f / (1f + (maxBoostDb - 3f) * 0.045f) else 1f

    for (frame in 0 until totalFrames) {
      for (ch in 0 until channels) {
        var sample = readBuf.getShort().toFloat() / 32768f * headroomGain
        for (b in 0 until 10) {
          val gain = bands[b]
          if (abs(gain) < 0.05f) continue
          val c = coeffsByBand[b]
          val x1 = stateX1[b][ch]
          val x2 = stateX2[b][ch]
          val y1 = stateY1[b][ch]
          val y2 = stateY2[b][ch]

          val out = c.b0 * sample + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2
          stateX2[b][ch] = x1
          stateX1[b][ch] = sample
          stateY2[b][ch] = y1
          stateY1[b][ch] = out
          sample = out
        }

        // Smooth soft-knee saturation near +/-1.0 to avoid harsh digital clipping
        val saturated =
          when {
            sample > 0.92f -> 0.92f + (sample - 0.92f) / (1f + (sample - 0.92f) * 2.5f)
            sample < -0.92f -> -0.92f + (sample + 0.92f) / (1f + (-sample - 0.92f) * 2.5f)
            else -> sample
          }
        val pcmOut = (saturated * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        outputBuffer.putShort(pcmOut)
      }
    }

    // Consume original buffer up to aligned frame bytes
    inputBuffer.position(inputBuffer.position() + totalFrames * channels * 2)
    outputBuffer.flip()
  }

  override fun onFlush() {
    clearChannelState()
  }

  override fun onReset() {
    coeffsByBand = emptyArray()
    stateX1 = emptyArray()
    stateX2 = emptyArray()
    stateY1 = emptyArray()
    stateY2 = emptyArray()
    onFormatChanged(0, 0, false)
  }

  private fun rebuildCoefficients(sampleRate: Float, bands: FloatArray) {
    val freqs = BuiltinCatalog.bands10Hz
    coeffsByBand =
      Array(10) { idx ->
        RustAudioBridge.computePeakingBiquad(
          sampleRate = sampleRate,
          freqHz = freqs[idx],
          q = 1.41f,
          gainDb = bands[idx],
        )
      }
  }

  private fun allocateChannelState(channels: Int) {
    stateX1 = Array(10) { FloatArray(channels) }
    stateX2 = Array(10) { FloatArray(channels) }
    stateY1 = Array(10) { FloatArray(channels) }
    stateY2 = Array(10) { FloatArray(channels) }
  }

  private fun clearChannelState() {
    for (b in stateX1.indices) {
      stateX1[b].fill(0f)
      stateX2[b].fill(0f)
      stateY1[b].fill(0f)
      stateY2[b].fill(0f)
    }
  }
}
