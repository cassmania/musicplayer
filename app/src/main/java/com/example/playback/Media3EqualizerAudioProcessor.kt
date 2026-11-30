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
import kotlin.math.sqrt

/**
 * Media3 [BaseAudioProcessor] implementing a real-time 10-band peaking biquad equalizer +
 * soft-headroom low-shelf bass contour inside ExoPlayer's [androidx.media3.exoplayer.audio.DefaultAudioSink],
 * plus software Mid-Side stereo virtualizer, room reverb, bounded soft-knee limiter, and
 * real-time PCM visualizer capture.
 *
 * Supports 16-bit, 24-bit, 32-bit, and 32-bit float PCM streams natively so high-resolution
 * FLAC tracks never clip or fail format negotiation.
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
  private var softwareBassStrength: Int = 0

  @Volatile
  private var softwareVirtualizerStrength: Int = 0

  @Volatile
  private var softwareReverbIndex: Int = 0

  @Volatile
  private var coeffsDirty: Boolean = true

  private var lastTelemetryAtMs: Long = Long.MIN_VALUE
  private var lastVisualizerAtMs: Long = Long.MIN_VALUE

  private val pcmRing = FloatArray(VISUALIZER_FFT_SIZE)
  private val visualizerScratch = FloatArray(VISUALIZER_FFT_SIZE)
  private var pcmRingWriteIdx: Int = 0
  private var pcmRingFilled: Int = 0

  private var coeffsByBand: Array<BiquadCoeffs> = emptyArray()
  private var bassShelfCoeffs: BiquadCoeffs = BiquadCoeffs(1f, 0f, 0f, 0f, 0f)
  private var stateX1: Array<FloatArray> = emptyArray()
  private var stateX2: Array<FloatArray> = emptyArray()
  private var stateY1: Array<FloatArray> = emptyArray()
  private var stateY2: Array<FloatArray> = emptyArray()
  private var bassX1: FloatArray = FloatArray(0)
  private var bassX2: FloatArray = FloatArray(0)
  private var bassY1: FloatArray = FloatArray(0)
  private var bassY2: FloatArray = FloatArray(0)

  private var reverbBuffers: Array<FloatArray> = emptyArray()
  private var reverbWriteIdx: Int = 0

  fun updateEq(
    enabled: Boolean,
    bands10: List<Float>,
    virtualizerStrength: Int = 0,
    reverbIndex: Int = 0,
    bassStrength: Int = 0,
  ) {
    val sanitized = FloatArray(10) { idx -> bands10.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
    eqEnabled = enabled
    targetBands10 = sanitized
    softwareBassStrength = bassStrength.coerceIn(0, 1000)
    softwareVirtualizerStrength = virtualizerStrength.coerceIn(0, 1000)
    softwareReverbIndex = reverbIndex.coerceIn(0, 6)
    coeffsDirty = true
    val fmt = inputAudioFormat
    if (fmt != AudioFormat.NOT_SET) {
      onFormatChanged(fmt.sampleRate, fmt.channelCount, enabled)
    }
  }

  override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
    if (inputAudioFormat.channelCount <= 0 || bytesPerSample(inputAudioFormat.encoding) == 0) {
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

    val encoding = inputAudioFormat.encoding
    val bytesPerSample = bytesPerSample(encoding)
    if (bytesPerSample == 0) return

    val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
    val sampleRate = inputAudioFormat.sampleRate.toFloat().coerceAtLeast(8000f)
    val bands = targetBands10
    val hasActiveEq = eqEnabled && bands.any { abs(it) >= 0.05f }
    val bassStrength = if (eqEnabled) softwareBassStrength else 0
    val hasSoftBass = bassStrength > 20
    val virtStrength = if (eqEnabled) softwareVirtualizerStrength else 0
    val revIndex = if (eqEnabled) softwareReverbIndex else 0
    val hasAnyDsp = hasActiveEq || hasSoftBass || (virtStrength > 0 && channels == 2) || revIndex > 0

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
        encoding = encoding,
        bytesPerSample = bytesPerSample,
      )
      if (shouldSampleTelemetry) {
        samplePassThroughLevels(
          readBuf = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN),
          remainingBytes = remaining,
          encoding = encoding,
          bytesPerSample = bytesPerSample,
          nowMs = nowMs,
        )
      }
      if (shouldSampleVisualizer && pcmRingFilled > 0) {
        emitVisualizerSnapshot(sampleRateHz, nowMs)
      }
      outputBuffer.put(inputBuffer)
      outputBuffer.flip()
      return
    }

    if (coeffsDirty || coeffsByBand.size != 10) {
      rebuildCoefficients(sampleRate, bands, bassStrength)
      coeffsDirty = false
    }

    if (stateX1.size != 10 || stateX1.firstOrNull()?.size != channels) {
      allocateChannelState(channels, sampleRate.toInt())
    }

    val readBuf = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
    val totalSamples = remaining / bytesPerSample
    val totalFrames = totalSamples / channels

    val headroomGain =
      if (hasActiveEq || hasSoftBass) {
        EqHeadroomMath.computeHeadroomGain(bands, bassStrength)
      } else {
        1f
      }
    val widthFactor = if (virtStrength > 0 && channels == 2) 1f + (virtStrength / 1000f) * 0.40f else 1f
    val stereoTrim = if (widthFactor > 1f) 1f / (1f + (widthFactor - 1f) * 0.35f) else 1f
    val (revWet, revFeedback, revDelaySamples) = resolveReverbParams(revIndex, sampleRate.toInt())
    val revDryGain = if (revWet > 0f) (1f - revWet * 0.32f) else 1f
    val revLen = reverbBuffers.firstOrNull()?.size ?: 0
    val safeDelay = revDelaySamples.coerceIn(1, (revLen - 1).coerceAtLeast(1))

    var sumSquares = 0.0
    var peakAbs = 0f

    if (channels == 2) {
      val revBufL = reverbBuffers.getOrNull(0)
      val revBufR = reverbBuffers.getOrNull(1)
      for (frame in 0 until totalFrames) {
        var sampleL = readNextSample(readBuf, encoding) * headroomGain
        var sampleR = readNextSample(readBuf, encoding) * headroomGain

        if (hasSoftBass) {
          val bc = bassShelfCoeffs
          val bx1L = bassX1[0]
          val bx2L = bassX2[0]
          val by1L = bassY1[0]
          val by2L = bassY2[0]
          val bOutL = bc.b0 * sampleL + bc.b1 * bx1L + bc.b2 * bx2L - bc.a1 * by1L - bc.a2 * by2L
          bassX2[0] = bx1L
          bassX1[0] = sampleL
          bassY2[0] = by1L
          bassY1[0] = bOutL
          sampleL = bOutL

          val bx1R = bassX1[1]
          val bx2R = bassX2[1]
          val by1R = bassY1[1]
          val by2R = bassY2[1]
          val bOutR = bc.b0 * sampleR + bc.b1 * bx1R + bc.b2 * bx2R - bc.a1 * by1R - bc.a2 * by2R
          bassX2[1] = bx1R
          bassX1[1] = sampleR
          bassY2[1] = by1R
          bassY1[1] = bOutR
          sampleR = bOutR
        }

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
          sampleL = (mid + side) * stereoTrim
          sampleR = (mid - side) * stereoTrim
        }

        if (revWet > 0f && revBufL != null && revBufR != null && revLen > 0) {
          val readIdx = (reverbWriteIdx - safeDelay + revLen) % revLen
          val delayedL = revBufL[readIdx]
          val delayedR = revBufR[readIdx]
          revBufL[reverbWriteIdx] = (sampleL * 0.78f + delayedR * revFeedback).coerceIn(-0.98f, 0.98f)
          revBufR[reverbWriteIdx] = (sampleR * 0.78f + delayedL * revFeedback).coerceIn(-0.98f, 0.98f)
          sampleL = sampleL * revDryGain + delayedL * revWet
          sampleR = sampleR * revDryGain + delayedR * revWet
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
        writeSample(outputBuffer, satL, encoding)
        writeSample(outputBuffer, satR, encoding)
      }
    } else {
      for (frame in 0 until totalFrames) {
        var frameMonoAccum = 0f
        for (ch in 0 until channels) {
          var sample = readNextSample(readBuf, encoding) * headroomGain
          if (hasSoftBass) {
            val bc = bassShelfCoeffs
            val bx1 = bassX1[ch]
            val bx2 = bassX2[ch]
            val by1 = bassY1[ch]
            val by2 = bassY2[ch]
            val bOut = bc.b0 * sample + bc.b1 * bx1 + bc.b2 * bx2 - bc.a1 * by1 - bc.a2 * by2
            bassX2[ch] = bx1
            bassX1[ch] = sample
            bassY2[ch] = by1
            bassY1[ch] = bOut
            sample = bOut
          }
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
              chBuf[reverbWriteIdx] = (sample * 0.78f + delayed * revFeedback).coerceIn(-0.98f, 0.98f)
              sample = sample * revDryGain + delayed * revWet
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
          writeSample(outputBuffer, saturated, encoding)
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

    inputBuffer.position(inputBuffer.position() + totalFrames * channels * bytesPerSample)
    outputBuffer.flip()
  }

  /**
   * True asymptotic soft-knee limiter.
   * Linear inside [-0.80, 0.80] for transparent lossless fidelity; smoothly saturates above 0.80
   * and asymptotically approaches 0.985 so PCM output NEVER hard-clips.
   */
  private fun softLimit(sample: Float): Float {
    val absVal = abs(sample)
    if (absVal <= 0.80f) return sample
    val excess = absVal - 0.80f
    val limited = 0.80f + 0.185f * (excess / (excess + 0.185f))
    return if (sample >= 0f) limited else -limited
  }

  private fun bytesPerSample(encoding: Int): Int =
    when (encoding) {
      C.ENCODING_PCM_16BIT -> 2
      C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3
      C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 4
      else -> 0
    }

  private fun readNextSample(buf: ByteBuffer, encoding: Int): Float =
    when (encoding) {
      C.ENCODING_PCM_16BIT -> buf.getShort().toFloat() / 32768f
      C.ENCODING_PCM_24BIT -> {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() // signed high byte
        val raw = (b2 shl 16) or (b1 shl 8) or b0
        raw.toFloat() / 8388608f
      }
      C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
        val b0 = buf.get().toInt() // signed high byte
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() and 0xFF
        val raw = (b0 shl 16) or (b1 shl 8) or b2
        raw.toFloat() / 8388608f
      }
      C.ENCODING_PCM_32BIT -> buf.getInt().toFloat() / 2147483648f
      C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
        val b0 = buf.get().toInt()
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() and 0xFF
        val b3 = buf.get().toInt() and 0xFF
        ((b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3).toFloat() / 2147483648f
      }
      C.ENCODING_PCM_FLOAT -> buf.getFloat().coerceIn(-4f, 4f)
      else -> 0f
    }

  private fun readSampleAt(buf: ByteBuffer, byteOffset: Int, encoding: Int): Float =
    when (encoding) {
      C.ENCODING_PCM_16BIT -> buf.getShort(byteOffset).toFloat() / 32768f
      C.ENCODING_PCM_24BIT -> {
        val b0 = buf.get(byteOffset).toInt() and 0xFF
        val b1 = buf.get(byteOffset + 1).toInt() and 0xFF
        val b2 = buf.get(byteOffset + 2).toInt()
        ((b2 shl 16) or (b1 shl 8) or b0).toFloat() / 8388608f
      }
      C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
        val b0 = buf.get(byteOffset).toInt()
        val b1 = buf.get(byteOffset + 1).toInt() and 0xFF
        val b2 = buf.get(byteOffset + 2).toInt() and 0xFF
        ((b0 shl 16) or (b1 shl 8) or b2).toFloat() / 8388608f
      }
      C.ENCODING_PCM_32BIT -> buf.getInt(byteOffset).toFloat() / 2147483648f
      C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
        val b0 = buf.get(byteOffset).toInt()
        val b1 = buf.get(byteOffset + 1).toInt() and 0xFF
        val b2 = buf.get(byteOffset + 2).toInt() and 0xFF
        val b3 = buf.get(byteOffset + 3).toInt() and 0xFF
        ((b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3).toFloat() / 2147483648f
      }
      C.ENCODING_PCM_FLOAT -> buf.getFloat(byteOffset).coerceIn(-4f, 4f)
      else -> 0f
    }

  private fun writeSample(buf: ByteBuffer, sample: Float, encoding: Int) {
    val clamped = sample.coerceIn(-0.9999f, 0.9999f)
    when (encoding) {
      C.ENCODING_PCM_16BIT -> {
        val s = (clamped * 32767f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        buf.putShort(s)
      }
      C.ENCODING_PCM_24BIT -> {
        val raw = (clamped * 8388607f).roundToInt().coerceIn(-8388608, 8388607)
        buf.put((raw and 0xFF).toByte())
        buf.put(((raw ushr 8) and 0xFF).toByte())
        buf.put(((raw ushr 16) and 0xFF).toByte())
      }
      C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
        val raw = (clamped * 8388607f).roundToInt().coerceIn(-8388608, 8388607)
        buf.put(((raw ushr 16) and 0xFF).toByte())
        buf.put(((raw ushr 8) and 0xFF).toByte())
        buf.put((raw and 0xFF).toByte())
      }
      C.ENCODING_PCM_32BIT -> {
        val raw = (clamped.toDouble() * 2147483647.0).roundToInt()
        buf.putInt(raw)
      }
      C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
        val raw = (clamped.toDouble() * 2147483647.0).roundToInt()
        buf.put(((raw ushr 24) and 0xFF).toByte())
        buf.put(((raw ushr 16) and 0xFF).toByte())
        buf.put(((raw ushr 8) and 0xFF).toByte())
        buf.put((raw and 0xFF).toByte())
      }
      C.ENCODING_PCM_FLOAT -> buf.putFloat(clamped)
    }
  }

  private fun resolveReverbParams(reverbIndex: Int, sampleRateHz: Int): Triple<Float, Float, Int> {
    if (reverbIndex <= 0) return Triple(0f, 0f, 1)
    val rate = sampleRateHz.coerceIn(8000, 192000)
    return when (reverbIndex) {
      1 -> Triple(0.06f, 0.24f, (rate * 0.022f).toInt())
      2 -> Triple(0.08f, 0.30f, (rate * 0.032f).toInt())
      3 -> Triple(0.10f, 0.35f, (rate * 0.044f).toInt())
      4 -> Triple(0.12f, 0.40f, (rate * 0.056f).toInt())
      5 -> Triple(0.14f, 0.44f, (rate * 0.068f).toInt())
      else -> Triple(0.11f, 0.38f, (rate * 0.038f).toInt())
    }
  }

  private fun samplePassThroughLevels(
    readBuf: ByteBuffer,
    remainingBytes: Int,
    encoding: Int,
    bytesPerSample: Int,
    nowMs: Long,
  ) {
    val totalSamples = remainingBytes / bytesPerSample
    if (totalSamples <= 0) return
    val stride = if (totalSamples > 256) 4 else 1
    var sumSquares = 0.0
    var peakAbs = 0f
    var count = 0
    var i = 0
    val basePos = readBuf.position()
    while (i < totalSamples) {
      val sample = abs(readSampleAt(readBuf, basePos + i * bytesPerSample, encoding))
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

  private fun capturePassThroughPcmRing(
    readBuf: ByteBuffer,
    remainingBytes: Int,
    channels: Int,
    encoding: Int,
    bytesPerSample: Int,
  ) {
    val frameBytes = bytesPerSample * channels
    val totalFrames = remainingBytes / frameBytes
    if (totalFrames <= 0) return
    val basePos = readBuf.position()
    val startFrame = (totalFrames - VISUALIZER_FFT_SIZE).coerceAtLeast(0)
    if (channels == 2) {
      for (frame in startFrame until totalFrames) {
        val byteOffset = basePos + frame * frameBytes
        val l = readSampleAt(readBuf, byteOffset, encoding)
        val r = readSampleAt(readBuf, byteOffset + bytesPerSample, encoding)
        pushMonoSampleToRing(0.5f * (l + r))
      }
    } else {
      for (frame in startFrame until totalFrames) {
        var accum = 0f
        val frameBase = basePos + frame * frameBytes
        for (ch in 0 until channels) {
          accum += readSampleAt(readBuf, frameBase + ch * bytesPerSample, encoding)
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
    bassShelfCoeffs = BiquadCoeffs(1f, 0f, 0f, 0f, 0f)
    stateX1 = emptyArray()
    stateX2 = emptyArray()
    stateY1 = emptyArray()
    stateY2 = emptyArray()
    bassX1 = FloatArray(0)
    bassX2 = FloatArray(0)
    bassY1 = FloatArray(0)
    bassY2 = FloatArray(0)
    reverbBuffers = emptyArray()
    reverbWriteIdx = 0
    pcmRing.fill(0f)
    pcmRingWriteIdx = 0
    pcmRingFilled = 0
    onFormatChanged(0, 0, false)
  }

  private fun rebuildCoefficients(sampleRate: Float, bands: FloatArray, bassStrength: Int) {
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
    val bassDb = (bassStrength.coerceIn(0, 1000) / 1000f) * 3.5f
    bassShelfCoeffs =
      RustAudioBridge.computePeakingBiquad(
        sampleRate = sampleRate,
        freqHz = 72f,
        q = 0.78f,
        gainDb = bassDb,
      )
  }

  private fun allocateChannelState(channels: Int, sampleRateHz: Int) {
    stateX1 = Array(10) { FloatArray(channels) }
    stateX2 = Array(10) { FloatArray(channels) }
    stateY1 = Array(10) { FloatArray(channels) }
    stateY2 = Array(10) { FloatArray(channels) }
    bassX1 = FloatArray(channels)
    bassX2 = FloatArray(channels)
    bassY1 = FloatArray(channels)
    bassY2 = FloatArray(channels)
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
    bassX1.fill(0f)
    bassX2.fill(0f)
    bassY1.fill(0f)
    bassY2.fill(0f)
    for (buf in reverbBuffers) {
      buf.fill(0f)
    }
    reverbWriteIdx = 0
  }
}
