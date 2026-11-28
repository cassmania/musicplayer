package com.example.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GainRampPhase {
  IDLE,
  RAMPING_DOWN,
  RAMPING_UP,
}

data class GainRampStatus(
  val phase: GainRampPhase = GainRampPhase.IDLE,
  val currentGain: Float = 1f,
  val targetDurationMs: Int = 0,
)

object GainRampTelemetry {
  private val _status = MutableStateFlow(GainRampStatus())
  val status: StateFlow<GainRampStatus> = _status.asStateFlow()

  fun update(status: GainRampStatus) {
    _status.value = status
  }

  fun clear() {
    _status.value = GainRampStatus()
  }
}

/**
 * Pure audio gain envelope helpers for smooth pause fade-out and resume fade-in transitions.
 * Uses a raised-cosine S-curve so d(gain)/dt is 0 at both endpoints, avoiding audible clicks.
 */
object PauseResumeGainRampMath {
  const val MIN_DURATION_MS = 80
  const val MAX_DURATION_MS = 1_200
  const val DEFAULT_PAUSE_RAMP_MS = 320
  const val DEFAULT_RESUME_RAMP_MS = 280
  const val FRAME_STEP_MS = 16L

  fun clampDurationMs(durationMs: Int): Int =
    durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

  /** Raised-cosine S-curve in [0f..1f] with zero slope at t = 0 and t = 1. */
  fun smoothStep(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return ((1.0 - cos(PI * t)) * 0.5).toFloat().coerceIn(0f, 1f)
  }

  fun interpolateGain(startGain: Float, targetGain: Float, progress: Float): Float {
    val start = startGain.coerceIn(0f, 1f)
    val target = targetGain.coerceIn(0f, 1f)
    val eased = smoothStep(progress)
    return (start + (target - start) * eased).coerceIn(0f, 1f)
  }

  /**
   * Scales configured ramp duration proportionally when reversing mid-fade
   * (for example, resuming when gain has only ramped down to 0.45f).
   */
  fun scaledDurationMs(
    configuredDurationMs: Int,
    currentGain: Float,
    targetGain: Float,
  ): Long {
    val delta = abs(targetGain.coerceIn(0f, 1f) - currentGain.coerceIn(0f, 1f))
    if (delta <= 0.01f) return 0L
    val baseMs = clampDurationMs(configuredDurationMs)
    return (baseMs * delta).roundToLong().coerceAtLeast(32L)
  }
}
