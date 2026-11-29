package com.example.playback

import com.example.model.CrossfadeCurve
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CrossfadeStatus(
  val isCrossfading: Boolean = false,
  val progress: Float = 0f,
  val fromTitle: String = "",
  val toTitle: String = "",
  val curve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER,
  val isManualTransition: Boolean = false,
)

object CrossfadeTelemetry {
  private val _status = MutableStateFlow(CrossfadeStatus())
  val status: StateFlow<CrossfadeStatus> = _status.asStateFlow()

  fun update(status: CrossfadeStatus) {
    _status.value = status
  }

  fun clear() {
    _status.value = CrossfadeStatus()
  }
}

object CrossfadeMath {
  const val MIN_DURATION_SEC = 1
  const val MAX_DURATION_SEC = 12
  const val MIN_DURATION_MS = 250
  const val MAX_DURATION_MS = 12_000
  const val DEFAULT_DURATION_MS = 4_000
  const val MAX_MANUAL_SKIP_FADE_MS = 2_500L

  fun clampDurationMs(durationMs: Int): Int =
    durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

  fun computeEffectiveFadeMs(configuredSec: Int, trackDurationMs: Long): Long {
    if (trackDurationMs < 3000L) return 0L
    val desiredMs = configuredSec.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC) * 1000L
    val maxAllowedMs = (trackDurationMs * 0.42f).toLong().coerceAtLeast(1000L)
    return min(desiredMs, maxAllowedMs)
  }

  fun computeEffectiveFadeMsExact(configuredMs: Int, trackDurationMs: Long): Long {
    if (trackDurationMs < 2000L) return 0L
    val desiredMs = clampDurationMs(configuredMs).toLong()
    val maxAllowedMs = (trackDurationMs * 0.42f).toLong().coerceAtLeast(MIN_DURATION_MS.toLong())
    return min(desiredMs, maxAllowedMs)
  }

  fun computeManualSkipFadeMs(
    configuredMs: Int,
    currentRemainingMs: Long,
    nextDurationMs: Long,
  ): Long {
    val base = min(clampDurationMs(configuredMs).toLong(), MAX_MANUAL_SKIP_FADE_MS)
    var candidate = base
    if (currentRemainingMs > 0L) {
      if (currentRemainingMs < 350L) return 0L
      candidate = min(candidate, (currentRemainingMs - 100L).coerceAtLeast(0L))
    }
    if (nextDurationMs > 0L) {
      if (nextDurationMs < 2000L) return 0L
      val nextCap = (nextDurationMs * 0.42f).toLong().coerceAtLeast(MIN_DURATION_MS.toLong())
      candidate = min(candidate, nextCap)
    }
    return if (candidate >= MIN_DURATION_MS.toLong()) candidate else 0L
  }

  fun parseValidatedDurationMs(input: String): Int? {
    val clean = input.trim()
    if (clean.isEmpty()) return null
    val parsed = clean.toIntOrNull() ?: return null
    return if (parsed in MIN_DURATION_MS..MAX_DURATION_MS) parsed else null
  }

  fun shouldTriggerCrossfade(
    isPlaying: Boolean,
    crossfadeEnabled: Boolean,
    positionMs: Long,
    durationMs: Long,
    effectiveFadeMs: Long,
    hasNextTrack: Boolean,
  ): Boolean {
    if (!isPlaying || !crossfadeEnabled || !hasNextTrack || effectiveFadeMs <= 0L) return false
    if (durationMs <= effectiveFadeMs) return false
    val remaining = durationMs - positionMs
    return remaining in 120L..effectiveFadeMs
  }

  /** Equal-power fade-out gain: 1.0f -> 0.0f across [0f..1f]. */
  fun outgoingGain(progress: Float): Float = outgoingGain(progress, CrossfadeCurve.EQUAL_POWER)

  /** Equal-power fade-in gain: 0.0f -> 1.0f across [0f..1f]. */
  fun incomingGain(progress: Float): Float = incomingGain(progress, CrossfadeCurve.EQUAL_POWER)

  fun outgoingGain(progress: Float, curve: CrossfadeCurve): Float {
    val t = progress.coerceIn(0f, 1f)
    return when (curve) {
      CrossfadeCurve.EQUAL_POWER -> cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
      CrossfadeCurve.LINEAR -> (1f - t).coerceIn(0f, 1f)
      CrossfadeCurve.S_CURVE -> {
        val smooth = t * t * (3f - 2f * t)
        (1f - smooth).coerceIn(0f, 1f)
      }
    }
  }

  fun incomingGain(progress: Float, curve: CrossfadeCurve): Float {
    val t = progress.coerceIn(0f, 1f)
    return when (curve) {
      CrossfadeCurve.EQUAL_POWER -> sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
      CrossfadeCurve.LINEAR -> t.coerceIn(0f, 1f)
      CrossfadeCurve.S_CURVE -> {
        val smooth = t * t * (3f - 2f * t)
        smooth.coerceIn(0f, 1f)
      }
    }
  }
}
