package com.example.rust

import android.util.Log
import com.example.model.BuiltinCatalog
import com.example.model.EqPresetModel
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

data class BiquadCoeffs(
  val b0: Float,
  val b1: Float,
  val b2: Float,
  val a1: Float,
  val a2: Float,
)

/**
 * Bridge to the Rust `sonata_core` crate via JNI (`libsonata_core.so`).
 * When compiled without `-PrustBuild=true` (such as cloud sandbox builds without `cargo-ndk`),
 * seamlessly mirrors the exact Rust DSP and Obsidian semver validation logic in Kotlin.
 */
object RustAudioBridge {
  private const val TAG = "RustAudioBridge"
  private val json = Json { ignoreUnknownKeys = true }

  val isNativeLoaded: Boolean =
    try {
      System.loadLibrary("sonata_core")
      true
    } catch (_: Throwable) {
      runCatching {
        Log.i(TAG, "libsonata_core.so not packaged; using Kotlin mirror of Rust sonata_core")
      }
      false
    }

  private external fun nativeEngineBanner(): String
  private external fun nativeBuiltinPresetsJson(): String
  private external fun nativeResampleEqToHardware(
    bands10: FloatArray,
    hwCentersHz: FloatArray,
  ): ShortArray

  private external fun nativeExtractPalette(pixels: IntArray): IntArray?

  /** 사진 테마: ARGB 픽셀 → [대표색, 강조색] (Rust palette.rs, 없으면 같은 계산의 Kotlin 판). */
  fun extractPalette(pixels: IntArray): IntArray {
    if (isNativeLoaded) {
      runCatching { nativeExtractPalette(pixels) }.getOrNull()?.let { return it }
    }
    return extractPaletteKotlin(pixels)
  }

  internal fun extractPaletteKotlin(pixels: IntArray): IntArray {
    fun bucket(p: Int) = (((p ushr 16) and 0xFF) ushr 3 shl 10) or (((p ushr 8) and 0xFF) ushr 3 shl 5) or ((p and 0xFF) ushr 3)
    fun center(q: Int): Int {
      val r = ((q shr 10) and 31) shl 3 or 4
      val g = ((q shr 5) and 31) shl 3 or 4
      val b = (q and 31) shl 3 or 4
      return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    fun vivid(p: Int): Double {
      val r = ((p ushr 16) and 0xFF).toDouble()
      val g = ((p ushr 8) and 0xFF).toDouble()
      val b = (p and 0xFF).toDouble()
      val max = maxOf(r, g, b)
      val min = minOf(r, g, b)
      return if (max <= 0.0) 0.0 else ((max - min) / max) * (max / 255.0)
    }
    val counts = IntArray(1 shl 15)
    var any = false
    for (px in pixels) {
      if ((px ushr 24) >= 128) {
        counts[bucket(px)]++
        any = true
      }
    }
    if (!any) return IntArray(0)
    var dom = 0
    var vib = 0
    var vibScore = -1.0
    for (q in counts.indices) {
      val n = counts[q]
      if (n == 0) continue
      if (n > counts[dom]) dom = q
      val v = vivid(center(q))
      val score = n.toDouble() * v * v
      if (score > vibScore) {
        vibScore = score
        vib = q
      }
    }
    return intArrayOf(center(dom), center(vib))
  }

  private external fun nativeVerifyObsidianBundle(
    manifestJson: String,
    versionsJson: String,
    appVersion: String,
  ): Boolean

  fun engineBanner(): String {
    return if (isNativeLoaded) {
      runCatching { nativeEngineBanner() }.getOrDefault("sonata_core v0.2.0 (Rust JNI)")
    } else {
      "sonata_core v0.2.0 (Rust Crate + Kotlin Mirror)"
    }
  }

  fun loadBuiltinPresets(): List<EqPresetModel> {
    if (isNativeLoaded) {
      val raw = runCatching { nativeBuiltinPresetsJson() }.getOrNull()
      if (!raw.isNullOrBlank()) {
        runCatching { json.decodeFromString<List<EqPresetModel>>(raw) }.getOrNull()?.let {
          if (it.isNotEmpty()) return it
        }
      }
    }
    return fallbackPresets()
  }

  fun resampleEqToHardware(bands10: FloatArray, hwCentersHz: FloatArray): ShortArray {
    if (isNativeLoaded) {
      val res = runCatching { nativeResampleEqToHardware(bands10, hwCentersHz) }.getOrNull()
      if (res != null && res.size == hwCentersHz.size) return res
    }
    return ShortArray(hwCentersHz.size) { idx ->
      val db = interpolateCurve(bands10, hwCentersHz[idx])
      (db * 100f).roundToInt().coerceIn(-1500, 1500).toShort()
    }
  }

  fun verifyObsidianBundle(
    manifestJson: String,
    versionsJson: String,
    appVersion: String,
  ): Boolean {
    if (isNativeLoaded) {
      val ok = runCatching {
        nativeVerifyObsidianBundle(manifestJson, versionsJson, appVersion)
      }.getOrNull()
      if (ok != null) return ok
    }
    return runCatching {
      val minVer = Regex(""""minAppVersion"\s*:\s*"([^"]+)"""").find(manifestJson)?.groupValues?.get(1) ?: "1.0.0"
      parseSemver(appVersion) >= parseSemver(minVer) && versionsJson.contains("{")
    }.getOrDefault(true)
  }

  fun computePeakingBiquad(
    sampleRate: Float = 44100f,
    freqHz: Float,
    q: Float = 1.41f,
    gainDb: Float,
  ): BiquadCoeffs {
    val clamped = gainDb.coerceIn(-15f, 15f)
    val a = 10f.pow(clamped / 40f)
    val omega = (2.0 * PI * freqHz.coerceAtMost(sampleRate * 0.45f) / sampleRate).toFloat()
    val sinW = sin(omega)
    val cosW = cos(omega)
    val alpha = sinW / (2f * q.coerceAtLeast(0.1f))
    val a0 = 1f + alpha / a
    return BiquadCoeffs(
      b0 = (1f + alpha * a) / a0,
      b1 = (-2f * cosW) / a0,
      b2 = (1f - alpha * a) / a0,
      a1 = (-2f * cosW) / a0,
      a2 = (1f - alpha / a) / a0,
    )
  }

  fun sampleFrequencyResponse(bands10: List<Float>, steps: Int = 40): List<Float> {
    if (steps <= 1) return listOf(bands10.firstOrNull() ?: 0f)
    val arr = FloatArray(10) { idx -> bands10.getOrElse(idx) { 0f } }
    val minLog = ln(BuiltinCatalog.bands10Hz.first())
    val maxLog = ln(BuiltinCatalog.bands10Hz.last())
    return List(steps) { step ->
      val t = step.toFloat() / (steps - 1).toFloat()
      val freq = kotlin.math.exp(minLog + (maxLog - minLog) * t)
      interpolateCurve(arr, freq)
    }
  }

  private fun interpolateCurve(bands10: FloatArray, targetHz: Float): Float {
    val hz = BuiltinCatalog.bands10Hz
    if (bands10.size < 10) return 0f
    if (targetHz <= hz.first()) return bands10.first()
    if (targetHz >= hz.last()) return bands10.last()
    for (i in 0 until 9) {
      val f0 = hz[i]
      val f1 = hz[i + 1]
      if (targetHz in f0..f1) {
        val logT = (ln(targetHz) - ln(f0)) / (ln(f1) - ln(f0))
        return bands10[i] + (bands10[i + 1] - bands10[i]) * logT
      }
    }
    return 0f
  }

  fun parseSemver(ver: String): Int {
    val parts = ver.trimStart('v').split('.')
    val maj = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val min = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val pat = parts.getOrNull(2)?.toIntOrNull() ?: 0
    return maj * 1_000_000 + min * 1_000 + pat
  }

  private fun fallbackPresets(): List<EqPresetModel> =
    listOf(
      EqPresetModel("custom", "맞춤", "Custom", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 350, 300, 0),
      EqPresetModel("flat", "플랫", "Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), 0, 0, 0),
      EqPresetModel("bass", "베이스 부스트", "Bass Boost", listOf(7.5f, 6.5f, 4.5f, 2f, 0f, 0f, 0f, 0f, 0.5f, 0.5f), 900, 300, 0),
      EqPresetModel("acoustic", "어쿠스틱", "Acoustic", listOf(2.5f, 2f, 1f, 1.5f, 2f, 1.5f, 2f, 3f, 3.5f, 2f), 200, 350, 1),
      EqPresetModel("vocal", "보컬 강화", "Vocal", listOf(-1.5f, -1f, 0f, 2f, 4.5f, 5f, 4f, 2f, 1f, 0f), 150, 350, 1),
      EqPresetModel("electronic", "일렉트로닉", "Electronic", listOf(4f, 4f, 3f, 2f, -1f, 1.5f, 2.5f, 3.5f, 4.5f, 4f), 650, 700, 5),
      EqPresetModel("rock", "락", "Rock", listOf(4.5f, 3.5f, 2f, 0.5f, -1f, -0.5f, 1.5f, 3f, 4f, 4.5f), 500, 400, 2),
      EqPresetModel("pop", "팝", "Pop", listOf(-1f, 1f, 3f, 4f, 3f, 1f, -0.5f, 1f, 2.5f, 3f), 350, 400, 1),
      EqPresetModel("jazz", "재즈", "Jazz", listOf(3f, 2f, 1f, 2f, -1f, -0.5f, 1.5f, 2.5f, 3.5f, 3f), 300, 500, 2),
      EqPresetModel("classical", "클래시컬", "Classical", listOf(3.5f, 2.5f, 1.5f, 0f, -0.5f, 0f, 1.5f, 2.5f, 3.5f, 4f), 150, 550, 5),
      EqPresetModel("hiphop", "힙합", "Hip-Hop", listOf(5.5f, 4.5f, 2.5f, 1f, -1f, -0.5f, 1f, 2.5f, 3f, 3.5f), 750, 450, 1),
      EqPresetModel("treble", "고음 부스트", "Treble Boost", listOf(-1f, -0.5f, 0f, 0.5f, 1.5f, 2.5f, 4f, 5.5f, 6f, 6.5f), 100, 300, 0),
      EqPresetModel("normal", "보통", "Normal", listOf(1f, 0.5f, 0f, 0f, 0.5f, 1f, 1f, 0.5f, 1f, 1.5f), 250, 200, 0),
      EqPresetModel("folk", "포크", "Folk", listOf(2f, 1.5f, 0.5f, 1f, 2f, 1.5f, 1f, 2f, 2.5f, 1.5f), 200, 250, 1),
      EqPresetModel("headphone", "헤드폰", "Headphone", listOf(3f, 4f, 2.5f, 0.5f, -1f, 0.5f, 2f, 3.5f, 4f, 3f), 400, 700, 2),
      EqPresetModel("deep", "딥", "Deep", listOf(6f, 5f, 3f, 1f, -1.5f, -2f, -1f, 1f, 2f, 2.5f), 800, 500, 3),
      EqPresetModel("lounge", "라운지", "Lounge", listOf(2f, 3f, 2f, 0f, -1f, 0.5f, 1.5f, 2f, 1.5f, 1f), 350, 600, 3),
      EqPresetModel("rnb", "리듬&블루스", "R&B", listOf(4f, 5f, 3f, 0.5f, -1.5f, 0.5f, 2f, 2.5f, 3f, 2.5f), 600, 450, 2),
      EqPresetModel("dance", "댄스", "Dance", listOf(5f, 4.5f, 2.5f, 0f, 1f, 2.5f, 3.5f, 3f, 3.5f, 3f), 650, 550, 2),
      EqPresetModel("straight", "스트레이트", "Straight", listOf(0.5f, 0.5f, 0f, 0f, 0f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f), 100, 150, 0),
      EqPresetModel("metal", "헤비 메탈", "Heavy Metal", listOf(4f, 3f, 1.5f, -2f, -3f, 0f, 3f, 4.5f, 4f, 3f), 550, 400, 2),
      EqPresetModel("latin", "라틴", "Latin", listOf(3.5f, 2.5f, 0f, 0f, -1f, -0.5f, 1.5f, 3f, 4f, 4.5f), 450, 450, 2),
      EqPresetModel("loud", "라우드", "Loud", listOf(5f, 4f, 2f, 0.5f, 1f, 2f, 3.5f, 4.5f, 5f, 4.5f), 700, 500, 1),
      EqPresetModel("piano", "피아노", "Piano", listOf(2.5f, 2f, 1f, 2f, 2.5f, 2f, 2.5f, 3.5f, 3f, 2f), 200, 450, 4),
    )
}