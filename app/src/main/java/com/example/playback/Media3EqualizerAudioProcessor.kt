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
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Media3 [BaseAudioProcessor] implementing a real-time 10-band peaking biquad equalizer
 * inside ExoPlayer's [androidx.media3.exoplayer.audio.DefaultAudioSink], plus software
 * Mid-Side stereo virtualizer, light room reverb fallback, and real-time PCM signal telemetry.
 */
@UnstableApi
class Media3EqualizerAudioProcessor(
  private val onFormatChanged: (sampleRateHz: Int, channelCount: Int, active: Boolean) -> Unit = { _, _, _ -> },
  private val onSignalLevel: (rmsNormalized: Float, peakNormalized: Float) -> Unit = { _, _ -> },
  private val onVisualizerSamples: (samples: FloatArray, count: Int, sampleRateHz: Int) -> Unit = { _, _, _ -> },
) : BaseAudioProcessor() {

  @Volatile
  private var eqEnabled: Boolean = true

  @Volatile
  private var targetBands10: FloatArray = FloatArray(10)

  @Volatile
  private var softwareVirtualizerStrength: Int = 0

  @Volatile
  private var softwareReverbIndex: Int = 0

  // 기기 베이스 부스트는 이 처리기 뒤에서 걸려 여유가 없다. 0dBFS 음원(FLAC)이 찢어지지 않게 미리 낮춘다.
  @Volatile
  private var bassHeadroomGain: Float = 1f

  @Volatile
  private var coeffsDirty: Boolean = true

  private var lastTelemetryAtMs: Long = Long.MIN_VALUE
  private var lastVisualizerAtMs: Long = Long.MIN_VALUE

  private val pcmRing = FloatArray(VISUALIZER_FFT_SIZE)
  private val visualizerScratch = FloatArray(VISUALIZER_FFT_SIZE)
  private var pcmRingWriteIdx: Int = 0
  private var pcmRingFilled: Int = 0

  private var coeffsByBand: Array<BiquadCoeffs> = emptyArray()
  private var stateX1: Array<FloatArray> = emptyArray()
  private var stateX2: Array<FloatArray> = emptyArray()
  private var stateY1: Array<FloatArray> = emptyArray()
  private var stateY2: Array<FloatArray> = emptyArray()

  private var reverbBuffers: Array<FloatArray> = emptyArray()
  private var reverbWriteIdx: Int = 0

  fun updateEq(
    enabled: Boolean,
    bands10: List<Float>,
    virtualizerStrength: Int = 0,
    reverbIndex: Int = 0,
    bassStrength: Int = 0,
  ) {
    bassHeadroomGain = if (enabled && bassStrength > 0) 10f.pow(-(bassStrength.coerceIn(0, 1000) * 0.006f) / 20f) else 1f
    val sanitized = FloatArray(10) { idx -> bands10.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
    eqEnabled = enabled
    targetBands10 = sanitized
    softwareVirtualizerStrength = virtualizerStrength.coerceIn(0, 1000)
    softwareReverbIndex = reverbIndex.coerceIn(0, 6)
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
    allocateChannelState(inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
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
    val hasActiveEq = eqEnabled && bands.any { abs(it) >= 0.05f }
    val virtStrength = if (eqEnabled) softwareVirtualizerStrength else 0
    val revIndex = if (eqEnabled) softwareReverbIndex else 0
    val bassGain = bassHeadroomGain
    val hasAnyDsp = hasActiveEq || (virtStrength > 0 && channels == 2) || revIndex > 0 || bassGain < 1f

    val outputBuffer = replaceOutputBuffer(remaining)
    outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

    val nowMs = System.nanoTime() / 1_000_000L
    val shouldSampleTelemetry = lastTelemetryAtMs == Long.MIN_VALUE || (nowMs - lastTelemetryAtMs) >= 65L
    val shouldSampleVisualizer = lastVisualizerAtMs == Long.MIN_VALUE || (nowMs - lastVisualizerAtMs) >= 28L
    val sampleRateHz = inputAudioFormat.sampleRate

    if (!hasAnyDsp) {
      capturePassThroughPcmRing(
        readBuf = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN),
        remainingBytes = remaining,
        channels = channels,
      )
      if (shouldSampleTelemetry) {
        samplePassThroughLevels(inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN), remaining, nowMs)
      }
      if (shouldSampleVisualizer && pcmRingFilled > 0) {
        emitVisualizerSnapshot(sampleRateHz, nowMs)
      }
      outputBuffer.put(inputBuffer)
      outputBuffer.flip()
      return
    }

    if (coeffsDirty || coeffsByBand.size != 10) {
      rebuildCoefficients(sampleRate, bands)
      coeffsDirty = false
    }

    if (stateX1.size != 10 || stateX1.firstOrNull()?.size != channels) {
      allocateChannelState(channels, sampleRate.toInt())
    }

    val readBuf = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    val totalSamples = remaining / 2
    val totalFrames = totalSamples / channels

    // Precompute headroom attenuation when cumulative peak boost is high
    val headroomGain = (if (hasActiveEq) EqHeadroomMath.computeHeadroomGain(bands) else 1f) * bassGain
    val widthFactor = if (virtStrength > 0 && channels == 2) 1f + (virtStrength / 1000f) * 0.55f else 1f
    val (revWet, revFeedback, revDelaySamples) = resolveReverbParams(revIndex, sampleRate.toInt())
    val revLen = reverbBuffers.firstOrNull()?.size ?: 0
    val safeDelay = revDelaySamples.coerceIn(1, (revLen - 1).coerceAtLeast(1))

    var sumSquares = 0.0
    var peakAbs = 0f

    if (channels == 2) {
      val revBufL = reverbBuffers.getOrNull(0)
      val revBufR = reverbBuffers.getOrNull(1)
      for (frame in 0 until totalFrames) {
        var sampleL = readBuf.getShort().toFloat() / 32768f * headroomGain
        var sampleR = readBuf.getShort().toFloat() / 32768f * headroomGain

        if (hasActiveEq) {
          for (b in 0 until 10) {
            val gain = bands[b]
            if (abs(gain) < 0.05f) continue
            val c = coeffsByBand[b]

            val x1L = stateX1[b][0]
            val x2L = stateX2[b][0]
            val y1L = stateY1[b][0]
            val y2L = stateY2[b][0]
            val outL = c.b0 * sampleL + c.b1 * x1L + c.b2 * x2L - c.a1 * y1L - c.a2 * y2L
            stateX2[b][0] = x1L
            stateX1[b][0] = sampleL
            stateY2[b][0] = y1L
            stateY1[b][0] = outL
            sampleL = outL

            val x1R = stateX1[b][1]
            val x2R = stateX2[b][1]
            val y1R = stateY1[b][1]
            val y2R = stateY2[b][1]
            val outR = c.b0 * sampleR + c.b1 * x1R + c.b2 * x2R - c.a1 * y1R - c.a2 * y2R
            stateX2[b][1] = x1R
            stateX1[b][1] = sampleR
            stateY2[b][1] = y1R
            stateY1[b][1] = outR
            sampleR = outR
          }
        }

        if (widthFactor != 1f) {
          val mid = 0.5f * (sampleL + sampleR)
          val side = 0.5f * (sampleL - sampleR) * widthFactor
          sampleL = mid + side
          sampleR = mid - side
        }

        if (revWet > 0f && revBufL != null && revBufR != null && revLen > 0) {
          val readIdx = (reverbWriteIdx - safeDelay + revLen) % revLen
          val delayedL = revBufL[readIdx]
          val delayedR = revBufR[readIdx]
          // Cross-coupled subtle early reflections
          revBufL[reverbWriteIdx] = (sampleL + delayedR * revFeedback).coerceIn(-1f, 1f)
          revBufR[reverbWriteIdx] = (sampleR + delayedL * revFeedback).coerceIn(-1f, 1f)
          sampleL += delayedL * revWet
          sampleR += delayedR * revWet
          reverbWriteIdx = (reverbWriteIdx + 1) % revLen
        }

        val satL = softLimit(sampleL)
        val satR = softLimit(sampleR)
        pushMonoSampleToRing(0.5f * (satL + satR))
        if (shouldSampleTelemetry) {
          val magL = abs(satL)
          val magR = abs(satR)
          sumSquares += (magL * magL + magR * magR).toDouble()
          if (magL > peakAbs) peakAbs = magL
          if (magR > peakAbs) peakAbs = magR
        }
        outputBuffer.putShort(toPcm16(satL))
        outputBuffer.putShort(toPcm16(satR))
      }
    } else {
      for (frame in 0 until totalFrames) {
        var frameMonoAccum = 0f
        for (ch in 0 until channels) {
          var sample = readBuf.getShort().toFloat() / 32768f * headroomGain
          if (hasActiveEq) {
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
          }

          if (revWet > 0f && revLen > 0) {
            val chBuf = reverbBuffers.getOrNull(ch)
            if (chBuf != null) {
              val readIdx = (reverbWriteIdx - safeDelay + revLen) % revLen
              val delayed = chBuf[readIdx]
              chBuf[reverbWriteIdx] = (sample + delayed * revFeedback).coerceIn(-1f, 1f)
              sample += delayed * revWet
              if (ch == channels - 1) {
                reverbWriteIdx = (reverbWriteIdx + 1) % revLen
              }
            }
          }

          val saturated = softLimit(sample)
          frameMonoAccum += saturated
          if (shouldSampleTelemetry) {
            val mag = abs(saturated)
            sumSquares += (mag * mag).toDouble()
            if (mag > peakAbs) peakAbs = mag
          }
          outputBuffer.putShort(toPcm16(saturated))
        }
        pushMonoSampleToRing(frameMonoAccum / channels.toFloat())
      }
    }

    if (shouldSampleTelemetry && totalSamples > 0) {
      val rms = sqrt(sumSquares / totalSamples.toDouble()).toFloat().coerceIn(0f, 1f)
      lastTelemetryAtMs = nowMs
      onSignalLevel(rms, peakAbs.coerceIn(0f, 1f))
    }
    if (shouldSampleVisualizer && totalFrames > 0 && pcmRingFilled > 0) {
      emitVisualizerSnapshot(sampleRateHz, nowMs)
    }

    // Consume original buffer up to aligned frame bytes
    inputBuffer.position(inputBuffer.position() + totalFrames * channels * 2)
    outputBuffer.flip()
  }

  private fun softLimit(sample: Float): Float =
    when {
      sample > 0.92f -> 0.92f + (sample - 0.92f) / (1f + (sample - 0.92f) * 2.5f)
      sample < -0.92f -> -0.92f + (sample + 0.92f) / (1f + (-sample - 0.92f) * 2.5f)
      else -> sample
    }

  private fun toPcm16(sample: Float): Short =
    (sample * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

  private fun resolveReverbParams(reverbIndex: Int, sampleRateHz: Int): Triple<Float, Float, Int> {
    if (reverbIndex <= 0) return Triple(0f, 0f, 1)
    val rate = sampleRateHz.coerceIn(8000, 192000)
    return when (reverbIndex) {
      1 -> Triple(0.08f, 0.28f, (rate * 0.022f).toInt())
      2 -> Triple(0.11f, 0.34f, (rate * 0.032f).toInt())
      3 -> Triple(0.14f, 0.40f, (rate * 0.044f).toInt())
      4 -> Triple(0.16f, 0.46f, (rate * 0.056f).toInt())
      5 -> Triple(0.19f, 0.52f, (rate * 0.068f).toInt())
      else -> Triple(0.15f, 0.45f, (rate * 0.038f).toInt())
    }
  }

  private fun samplePassThroughLevels(readBuf: ByteBuffer, remainingBytes: Int, nowMs: Long) {
    val totalSamples = remainingBytes / 2
    if (totalSamples <= 0) return
    val stride = if (totalSamples > 256) 4 else 1
    var sumSquares = 0.0
    var peakAbs = 0f
    var count = 0
    var i = 0
    val basePos = readBuf.position()
    while (i < totalSamples) {
      val sample = abs(readBuf.getShort(basePos + i * 2).toFloat() / 32768f)
      sumSquares += (sample * sample).toDouble()
      if (sample > peakAbs) peakAbs = sample
      count++
      i += stride
    }
    if (count > 0) {
      val rms = sqrt(sumSquares / count.toDouble()).toFloat().coerceIn(0f, 1f)
      lastTelemetryAtMs = nowMs
      onSignalLevel(rms, peakAbs.coerceIn(0f, 1f))
    }
  }

  private fun pushMonoSampleToRing(sample: Float) {
    pcmRing[pcmRingWriteIdx] = sample
    pcmRingWriteIdx = (pcmRingWriteIdx + 1) and (VISUALIZER_FFT_SIZE - 1)
    if (pcmRingFilled < VISUALIZER_FFT_SIZE) {
      pcmRingFilled++
    }
  }

  private fun capturePassThroughPcmRing(readBuf: ByteBuffer, remainingBytes: Int, channels: Int) {
    val totalFrames = (remainingBytes / 2) / channels
    if (totalFrames <= 0) return
    val basePos = readBuf.position()
    // Keep at most the latest VISUALIZER_FFT_SIZE frames to avoid extra scanning on huge buffers
    val startFrame = (totalFrames - VISUALIZER_FFT_SIZE).coerceAtLeast(0)
    if (channels == 2) {
      for (frame in startFrame until totalFrames) {
        val byteOffset = basePos + frame * 4
        val l = readBuf.getShort(byteOffset).toFloat() / 32768f
        val r = readBuf.getShort(byteOffset + 2).toFloat() / 32768f
        pushMonoSampleToRing(0.5f * (l + r))
      }
    } else {
      for (frame in startFrame until totalFrames) {
        var accum = 0f
        val frameBase = basePos + frame * channels * 2
        for (ch in 0 until channels) {
          accum += readBuf.getShort(frameBase + ch * 2).toFloat() / 32768f
        }
        pushMonoSampleToRing(accum / channels.toFloat())
      }
    }
  }

  private fun emitVisualizerSnapshot(sampleRateHz: Int, nowMs: Long) {
    val count = pcmRingFilled.coerceIn(0, VISUALIZER_FFT_SIZE)
    if (count <= 0) return
    val startIdx =
      if (count < VISUALIZER_FFT_SIZE) 0
      else pcmRingWriteIdx
    for (i in 0 until count) {
      visualizerScratch[i] = pcmRing[(startIdx + i) and (VISUALIZER_FFT_SIZE - 1)]
    }
    lastVisualizerAtMs = nowMs
    onVisualizerSamples(visualizerScratch, count, sampleRateHz)
  }

  override fun onFlush() {
    clearChannelState()
    pcmRing.fill(0f)
    pcmRingWriteIdx = 0
    pcmRingFilled = 0
  }

  override fun onReset() {
    coeffsByBand = emptyArray()
    stateX1 = emptyArray()
    stateX2 = emptyArray()
    stateY1 = emptyArray()
    stateY2 = emptyArray()
    reverbBuffers = emptyArray()
    reverbWriteIdx = 0
    pcmRing.fill(0f)
    pcmRingWriteIdx = 0
    pcmRingFilled = 0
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

  private fun allocateChannelState(channels: Int, sampleRateHz: Int) {
    stateX1 = Array(10) { FloatArray(channels) }
    stateX2 = Array(10) { FloatArray(channels) }
    stateY1 = Array(10) { FloatArray(channels) }
    stateY2 = Array(10) { FloatArray(channels) }
    val delayLen = (sampleRateHz.coerceIn(8000, 192000) * 0.08f).toInt().coerceAtLeast(640)
    reverbBuffers = Array(channels) { FloatArray(delayLen) }
    reverbWriteIdx = 0
  }

  private fun clearChannelState() {
    for (b in stateX1.indices) {
      stateX1[b].fill(0f)
      stateX2[b].fill(0f)
      stateY1[b].fill(0f)
      stateY2[b].fill(0f)
    }
    for (buf in reverbBuffers) {
      buf.fill(0f)
    }
    reverbWriteIdx = 0
  }
}
