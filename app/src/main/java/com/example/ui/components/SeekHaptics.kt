package com.example.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlin.math.roundToInt

enum class SeekHapticCue {
  NONE,
  GRAB,
  MINOR_TICK,
  MAJOR_MILESTONE,
  COMMIT,
}

data class SeekMarkerTransition(
  val markerIndex: Int,
  val cue: SeekHapticCue,
)

/**
 * Computes granular track progress marker crossings (20 intervals = 5% steps, with 25% major
 * milestones at 0%, 25%, 50%, 75%, 100%) and applies a minimum cooldown to avoid chatter.
 */
object SeekMarkerCalculator {
  const val DEFAULT_MARKER_COUNT = 20
  const val MIN_HAPTIC_INTERVAL_MS = 28L

  fun markerIndex(fraction: Float, markerCount: Int = DEFAULT_MARKER_COUNT): Int {
    val safeCount = markerCount.coerceAtLeast(1)
    return (fraction.coerceIn(0f, 1f) * safeCount).roundToInt().coerceIn(0, safeCount)
  }

  fun isMajorMilestone(index: Int, markerCount: Int = DEFAULT_MARKER_COUNT): Boolean {
    val safeCount = markerCount.coerceAtLeast(1)
    if (index <= 0 || index >= safeCount) return true
    val quarterStep = (safeCount / 4).coerceAtLeast(1)
    return index % quarterStep == 0
  }

  fun evaluateStepCue(
    previousIndex: Int,
    newFraction: Float,
    elapsedSinceLastMs: Long,
    markerCount: Int = DEFAULT_MARKER_COUNT,
    minIntervalMs: Long = MIN_HAPTIC_INTERVAL_MS,
  ): SeekMarkerTransition {
    val nextIndex = markerIndex(newFraction, markerCount)
    if (nextIndex == previousIndex) {
      return SeekMarkerTransition(markerIndex = previousIndex, cue = SeekHapticCue.NONE)
    }
    if (elapsedSinceLastMs < minIntervalMs) {
      return SeekMarkerTransition(markerIndex = nextIndex, cue = SeekHapticCue.NONE)
    }
    val cue =
      if (isMajorMilestone(nextIndex, markerCount)) SeekHapticCue.MAJOR_MILESTONE
      else SeekHapticCue.MINOR_TICK
    return SeekMarkerTransition(markerIndex = nextIndex, cue = cue)
  }
}

fun dispatchSeekHaptic(
  view: View,
  hapticFeedback: HapticFeedback,
  cue: SeekHapticCue,
) {
  if (cue == SeekHapticCue.NONE) return
  val performed =
    when (cue) {
      SeekHapticCue.GRAB -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
      }
      SeekHapticCue.MINOR_TICK -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
        } else {
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
      }
      SeekHapticCue.MAJOR_MILESTONE -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
        } else {
          view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
      }
      SeekHapticCue.COMMIT -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
        } else {
          view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
      }
      SeekHapticCue.NONE -> true
    }
  if (!performed) {
    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
  }
}
