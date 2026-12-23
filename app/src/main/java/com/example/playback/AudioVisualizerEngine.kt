package com.example.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val VISUALIZER_BAND_COUNT = 32
const val VISUALIZER_WAVEFORM_POINTS = 64
const val VISUALIZER_FFT_SIZE = 512

data class VisualizerFrame(
  val spectrumBins: List<Float> = List(VISUALIZER_BAND_COUNT) { 0f },
  val peakHoldBins: List<Float> = List(VISUALIZER_BAND_COUNT) { 0f },
  val waveformSamples: List<Float> = List(VISUALIZER_WAVEFORM_POINTS) { 0f },
  val rmsLevel: Float = 0f,
  val peakLevel: Float = 0f,
  val sampleRateHz: Int = 44100,
  val isPlaying: Boolean = false,
  val sequence: Long = 0L,
)

/**
 * Pure-Kotlin real-time PCM analyzer computing:
 * 1) Hann-windowed 512-point Radix-2 FFT mapped into 32 perceptual log-frequency bands
 * 2) Smoothed spectrum envelopes + gravity peak-hold caps
 * 3) Peak-preserving 64-point time-domain waveform trace
 *
 * Allocation-free in its DSP scratch arrays so Media3's audio thread stays glitch-free.
 */
class AudioVisualizerAnalyzer(
  val bandCount: Int = VISUALIZER_BAND_COUNT,
  val waveformPointCount: Int = VISUALIZER_WAVEFORM_POINTS,
  val fftSize: Int = VISUALIZER_FFT_SIZE,
) {
  init {
    require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
      "fftSize must be a power of 2, got $fftSize"
    }
    require(bandCount > 0) { "bandCount must be positive" }
    require(waveformPointCount > 0) { "waveformPointCount must be positive" }
  }

  private val hannWindow = FloatArray(fftSize) { i ->
    (0.5f * (1f - cos((2.0 * PI * i) / (fftSize - 1)).toFloat()))
  }
  private val realBuf = FloatArray(fftSize)
  private val imagBuf = FloatArray(fftSize)
  private val halfBins = fftSize / 2
  private val magSpectrum = FloatArray(halfBins)

  private var cachedSampleRateHz: Int = -1
  private val bandStartBins = IntArray(bandCount)
  private val bandEndBins = IntArray(bandCount)
  private val bandTiltGain = FloatArray(bandCount)

  private val smoothedSpectrum = FloatArray(bandCount)
  private val peakCaps = FloatArray(bandCount)
  private val smoothedWaveform = FloatArray(waveformPointCount)
  private var smoothedRms = 0f
  private var smoothedPeak = 0f
  private var sequenceCounter = 0L

  fun processPcmFrame(
    monoSamples: FloatArray,
    sampleCount: Int,
    sampleRateHz: Int,
    gainScale: Float = 1f,
    isPlaying: Boolean = true,
  ): VisualizerFrame {
    val validRate = sampleRateHz.coerceIn(8000, 192000)
    if (validRate != cachedSampleRateHz) {
      rebuildFrequencyBands(validRate)
    }

    val usableCount = min(sampleCount, monoSamples.size).coerceAtLeast(0)
    if (usableCount == 0) {
      return decayIdleStep(sampleRateHz = validRate, isPlaying = isPlaying)
    }

    val effectiveGain = gainScale.coerceIn(0f, 1.25f)

    // 1. Time-domain waveform extraction (peak-preserving per segment) + RMS/Peak
    var sumSquares = 0.0
    var framePeak = 0f
    for (i in 0 until usableCount) {
      val s = (monoSamples[i] * effectiveGain).coerceIn(-1f, 1f)
      val absS = abs(s)
      sumSquares += (s * s).toDouble()
      if (absS > framePeak) framePeak = absS
    }
    val frameRms = sqrt(sumSquares / usableCount.toDouble()).toFloat().coerceIn(0f, 1f)
    smoothedRms = smoothedRms * 0.45f + frameRms * 0.55f
    smoothedPeak = max(framePeak, smoothedPeak * 0.78f).coerceIn(0f, 1f)

    for (p in 0 until waveformPointCount) {
      val segStart = (p * usableCount) / waveformPointCount
      val segEnd = (((p + 1) * usableCount) / waveformPointCount).coerceAtLeast(segStart + 1)
      var chosen = 0f
      var maxAbs = -1f
      for (idx in segStart until min(segEnd, usableCount)) {
        val v = (monoSamples[idx] * effectiveGain).coerceIn(-1f, 1f)
        val a = abs(v)
        if (a > maxAbs) {
          maxAbs = a
          chosen = v
        }
      }
      smoothedWaveform[p] = (smoothedWaveform[p] * 0.30f + chosen * 0.70f).coerceIn(-1f, 1f)
    }

    // 2. Hann-windowed 512-point FFT
    for (i in 0 until fftSize) {
      val raw = if (i < usableCount) monoSamples[i] * effectiveGain else 0f
      realBuf[i] = raw * hannWindow[i]
      imagBuf[i] = 0f
    }
    fftInPlace(realBuf, imagBuf)

    val normScale = 2f / fftSize.toFloat()
    for (k in 0 until halfBins) {
      val re = realBuf[k]
      val im = imagBuf[k]
      magSpectrum[k] = sqrt(re * re + im * im) * normScale
    }

    // 3. Map FFT bins into perceptual logarithmic bands + dBFS normalization + smoothing
    for (b in 0 until bandCount) {
      val startBin = bandStartBins[b]
      val endBin = bandEndBins[b]
      var peakMag = 0f
      var energySum = 0f
      var count = 0
      for (k in startBin..endBin) {
        val m = magSpectrum[k]
        if (m > peakMag) peakMag = m
        energySum += m
        count++
      }
      val avgMag = if (count > 0) energySum / count.toFloat() else 0f
      // Blend peak & mean energy so sharp notes and broad chords both respond crisply
      val blended = (peakMag * 0.65f + avgMag * 0.35f) * bandTiltGain[b]
      val db = 20f * log10(max(blended, 1e-4f))
      // Map [-56 dB .. -4 dB] -> [0f .. 1f]
      val normalized = ((db + 56f) / 52f).coerceIn(0f, 1f)

      val prev = smoothedSpectrum[b]
      val next =
        if (normalized >= prev) {
          prev * 0.25f + normalized * 0.75f
        } else {
          prev * 0.72f + normalized * 0.28f
        }
      smoothedSpectrum[b] = if (next < 0.004f) 0f else next.coerceIn(0f, 1f)

      val decayedCap = (peakCaps[b] - 0.022f).coerceAtLeast(0f)
      peakCaps[b] = max(smoothedSpectrum[b], decayedCap).coerceIn(0f, 1f)
    }

    sequenceCounter++
    return snapshot(sampleRateHz = validRate, isPlaying = isPlaying)
  }

  fun decayIdleStep(
    sampleRateHz: Int = cachedSampleRateHz.takeIf { it > 0 } ?: 44100,
    isPlaying: Boolean = false,
  ): VisualizerFrame {
    for (b in 0 until bandCount) {
      smoothedSpectrum[b] = (smoothedSpectrum[b] * 0.68f).let { if (it < 0.004f) 0f else it }
      peakCaps[b] = (peakCaps[b] - 0.03f).coerceAtLeast(0f)
    }
    for (p in 0 until waveformPointCount) {
      smoothedWaveform[p] = (smoothedWaveform[p] * 0.60f).let { if (abs(it) < 0.004f) 0f else it }
    }
    smoothedRms = (smoothedRms * 0.65f).let { if (it < 0.002f) 0f else it }
    smoothedPeak = (smoothedPeak * 0.65f).let { if (it < 0.002f) 0f else it }
    sequenceCounter++
    return snapshot(sampleRateHz = sampleRateHz, isPlaying = isPlaying)
  }

  fun reset(): VisualizerFrame {
    smoothedSpectrum.fill(0f)
    peakCaps.fill(0f)
    smoothedWaveform.fill(0f)
    smoothedRms = 0f
    smoothedPeak = 0f
    sequenceCounter++
    return snapshot(
      sampleRateHz = cachedSampleRateHz.takeIf { it > 0 } ?: 44100,
      isPlaying = false,
    )
  }

  private fun snapshot(sampleRateHz: Int, isPlaying: Boolean): VisualizerFrame =
    VisualizerFrame(
      spectrumBins = smoothedSpectrum.toList(),
      peakHoldBins = peakCaps.toList(),
      waveformSamples = smoothedWaveform.toList(),
      rmsLevel = smoothedRms,
      peakLevel = smoothedPeak,
      sampleRateHz = sampleRateHz,
      isPlaying = isPlaying,
      sequence = sequenceCounter,
    )

  private fun rebuildFrequencyBands(sampleRateHz: Int) {
    cachedSampleRateHz = sampleRateHz
    val minFreq = 40.0
    val maxFreq = min(sampleRateHz * 0.48, 16000.0).coerceAtLeast(minFreq * 2.0)
    val binHz = sampleRateHz.toDouble() / fftSize.toDouble()
    val maxBin = halfBins - 1

    for (b in 0 until bandCount) {
      val t0 = b.toDouble() / bandCount.toDouble()
      val t1 = (b + 1).toDouble() / bandCount.toDouble()
      val f0 = minFreq * (maxFreq / minFreq).pow(t0)
      val f1 = minFreq * (maxFreq / minFreq).pow(t1)
      val startBin = (f0 / binHz).toInt().coerceIn(1, maxBin)
      val endBin = (f1 / binHz).toInt().coerceIn(startBin, maxBin)
      bandStartBins[b] = startBin
      bandEndBins[b] = endBin
      // Gentle perceptual high-frequency tilt (+3dB/oct feel) so cymbal/vocal bands shine
      bandTiltGain[b] = 1f + (b.toFloat() / bandCount.toFloat()) * 1.15f
    }
  }

  private fun fftInPlace(real: FloatArray, imag: FloatArray) {
    val n = real.size
    // Bit-reversal permutation
    var j = 0
    for (i in 1 until n) {
      var bit = n shr 1
      while ((j and bit) != 0) {
        j = j xor bit
        bit = bit shr 1
      }
      j = j xor bit
      if (i < j) {
        val tr = real[i]
        real[i] = real[j]
        real[j] = tr
        val ti = imag[i]
        imag[i] = imag[j]
        imag[j] = ti
      }
    }

    // Cooley-Tukey iterative FFT
    var len = 2
    while (len <= n) {
      val halfLen = len shr 1
      val angle = (-2.0 * PI) / len.toDouble()
      val wLenReal = cos(angle).toFloat()
      val wLenImag = sin(angle).toFloat()
      var i = 0
      while (i < n) {
        var wReal = 1f
        var wImag = 0f
        for (k in 0 until halfLen) {
          val uIdx = i + k
          val vIdx = uIdx + halfLen
          val vReal = real[vIdx] * wReal - imag[vIdx] * wImag
          val vImag = real[vIdx] * wImag + imag[vIdx] * wReal

          real[vIdx] = real[uIdx] - vReal
          imag[vIdx] = imag[uIdx] - vImag
          real[uIdx] = real[uIdx] + vReal
          imag[uIdx] = imag[uIdx] + vImag

          val nextWReal = wReal * wLenReal - wImag * wLenImag
          wImag = wReal * wLenImag + wImag * wLenReal
          wReal = nextWReal
        }
        i += len
      }
      len = len shl 1
    }
  }
}

object VisualizerTelemetry {
  private val lock = Any()
  private val analyzer = AudioVisualizerAnalyzer()
  private val _frame = MutableStateFlow(VisualizerFrame())
  val frame: StateFlow<VisualizerFrame> = _frame.asStateFlow()

  /** 그래프를 보는 화면이 있을 때만 true. 화면이 꺼졌거나 다른 화면이면 FFT 를 돌리지 않는다. */
  val hasViewers: Boolean
    get() = _frame.subscriptionCount.value > 0

  fun onPcmSamples(
    samples: FloatArray,
    count: Int,
    sampleRateHz: Int,
    gainScale: Float = 1f,
  ) {
    val next =
      synchronized(lock) {
        analyzer.processPcmFrame(
          monoSamples = samples,
          sampleCount = count,
          sampleRateHz = sampleRateHz,
          gainScale = gainScale,
          isPlaying = true,
        )
      }
    _frame.value = next
  }

  fun setPlaying(playing: Boolean) {
    if (playing) {
      val current = _frame.value
      if (!current.isPlaying) {
        _frame.value = current.copy(isPlaying = true)
      }
    } else {
      val next =
        synchronized(lock) {
          analyzer.reset()
        }
      _frame.value = next
    }
  }

  fun stepIdleDecay() {
    val current = _frame.value
    if (current.isPlaying) return
    val hasResidual =
      current.rmsLevel > 0.002f ||
        current.spectrumBins.any { it > 0.004f } ||
        current.peakHoldBins.any { it > 0.004f } ||
        current.waveformSamples.any { abs(it) > 0.004f }
    if (!hasResidual) return
    _frame.value = synchronized(lock) { analyzer.decayIdleStep(isPlaying = false) }
  }

  fun reset() {
    _frame.value = synchronized(lock) { analyzer.reset() }
  }
}
