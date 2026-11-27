package com.example.playback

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

  fun computeEffectiveFadeMs(configuredSec: Int, trackDurationMs: Long): Long {
    if (trackDurationMs < 3000L) return 0L
    val desiredMs = configuredSec.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC) * 1000L
    val maxAllowedMs = (trackDurationMs * 0.42f).toLong().coerceAtLeast(1000L)
    return min(desiredMs, maxAllowedMs)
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
  fun outgoingGain(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
  }

  /** Equal-power fade-in gain: 0.0f -> 1.0f across [0f..1f]. */
  fun incomingGain(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
  }
}
