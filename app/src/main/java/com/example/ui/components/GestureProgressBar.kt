package com.example.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class ScrubPrecisionTier(
  val multiplier: Float,
  val labelEn: String,
  val labelKo: String,
) {
  NORMAL(multiplier = 1.0f, labelEn = "1×", labelKo = "1배속"),
  HALF(multiplier = 0.5f, labelEn = "½× Fine", labelKo = "½× 정밀"),
  FINE(multiplier = 0.25f, labelEn = "¼× Ultra", labelKo = "¼× 초정밀"),
}

object GestureScrubMath {
  fun resolvePrecisionTier(verticalOffsetPx: Float): ScrubPrecisionTier {
    val dist = abs(verticalOffsetPx)
    return when {
      dist >= 140f -> ScrubPrecisionTier.FINE
      dist >= 72f -> ScrubPrecisionTier.HALF
      else -> ScrubPrecisionTier.NORMAL
    }
  }

  fun computeFraction(positionMs: Long, durationMs: Long): Float {
    val safeDur = durationMs.coerceAtLeast(1L)
    return (positionMs.coerceAtLeast(0L).toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
  }

  fun computeBufferedFraction(bufferedPositionMs: Long, durationMs: Long): Float {
    val safeDur = durationMs.coerceAtLeast(1L)
    return (bufferedPositionMs.coerceAtLeast(0L).toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
  }

  fun computeIncrementalFraction(
    currentFraction: Float,
    deltaXPx: Float,
    trackWidthPx: Float,
    precision: ScrubPrecisionTier,
  ): Float {
    if (trackWidthPx <= 1f) return currentFraction.coerceIn(0f, 1f)
    val baseDeltaRatio = (deltaXPx / trackWidthPx) * precision.multiplier
    return (currentFraction + baseDeltaRatio).coerceIn(0f, 1f)
  }

  fun resolvePositionMs(fraction: Float, durationMs: Long): Long {
    val safeDur = durationMs.coerceAtLeast(1L)
    return (fraction.coerceIn(0f, 1f) * safeDur.toDouble()).roundToLong().coerceIn(0L, safeDur)
  }

  fun formatScrubDelta(targetMs: Long, anchorMs: Long): String {
    val diffMs = targetMs - anchorMs
    val sign = if (diffMs >= 0L) "+" else "-"
    val totalSec = abs(diffMs) / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return if (mins > 0L) "$sign${mins}:%02d".format(secs) else "$sign${secs}s"
  }
}

/**
 * Gesture-based Media3 audio progress bar supporting tap-to-seek, horizontal drag scrubbing,
 * vertical pull-down variable precision (1x / 1/2x / 1/4x), live Media3 buffered position fill,
 * floating scrub preview badge, and milestone haptics.
 */
@Composable
fun PlaybackProgressSlider(
  positionMs: Long,
  durationMs: Long,
  accentColor: Color,
  compact: Boolean,
  onSeek: (Long) -> Unit,
  modifier: Modifier = Modifier,
  bufferedPositionMs: Long = 0L,
  isEn: Boolean = true,
  onPreviewRatioChange: (Float?) -> Unit = {},
) {
  val safeDuration = durationMs.coerceAtLeast(1L)
  val playbackFraction = GestureScrubMath.computeFraction(positionMs, safeDuration)
  val bufferedFraction = GestureScrubMath.computeBufferedFraction(bufferedPositionMs, safeDuration)
  val view = LocalView.current
  val hapticFeedback = LocalHapticFeedback.current

  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(playbackFraction) }
  var anchorPositionMs by remember { mutableLongStateOf(positionMs) }
  var precisionTier by remember { mutableStateOf(ScrubPrecisionTier.NORMAL) }
  var lastMarkerIndex by remember { mutableIntStateOf(SeekMarkerCalculator.markerIndex(playbackFraction)) }
  var lastHapticElapsedMs by remember { mutableLongStateOf(0L) }
  var trackWidthPx by remember { mutableFloatStateOf(1f) }
  val activeFraction = if (isDragging) dragFraction else playbackFraction

  val thumbRadius by
    animateDpAsState(
      targetValue =
        when {
          isDragging && compact -> 7.5.dp
          isDragging -> 10.5.dp
          compact -> 4.5.dp
          else -> 7.dp
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "slider_thumb_radius",
    )
  val trackHeight by
    animateDpAsState(
      targetValue =
        when {
          isDragging && compact -> 5.5.dp
          isDragging -> 7.5.dp
          compact -> 3.dp
          else -> 5.dp
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "slider_track_height",
    )

  Box(
    modifier =
      modifier
        .then(
          if (compact) Modifier.height(28.dp)
          else Modifier.height(48.dp), // heightIn(min)이면 안쪽 Canvas(fillMaxSize)가 남은 높이를 다 먹어 아래 내용이 0 높이가 됐다
        )
        .semantics {
          contentDescription =
            if (isEn) {
              "Playback progress ${formatDuration(positionMs)} of ${formatDuration(safeDuration)}"
            } else {
              "재생 진행률 ${formatDuration(positionMs)} / ${formatDuration(safeDuration)}"
            }
          progressBarRangeInfo = ProgressBarRangeInfo(activeFraction, 0f..1f)
          setProgress { targetValue ->
            val clamped = targetValue.coerceIn(0f, 1f)
            onSeek(GestureScrubMath.resolvePositionMs(clamped, safeDuration))
            true
          }
        }
        .pointerInput(safeDuration) {
          detectTapGestures { offset ->
            val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            val idx = SeekMarkerCalculator.markerIndex(ratio)
            val cue =
              if (SeekMarkerCalculator.isMajorMilestone(idx)) SeekHapticCue.MAJOR_MILESTONE
              else SeekHapticCue.MINOR_TICK
            dispatchSeekHaptic(view, hapticFeedback, cue)
            onSeek(GestureScrubMath.resolvePositionMs(ratio, safeDuration))
          }
        }
        .pointerInput(safeDuration) {
          detectHorizontalDragGestures(
            onDragStart = { offset ->
              val width = size.width.toFloat().coerceAtLeast(1f)
              trackWidthPx = width
              val ratio = (offset.x / width).coerceIn(0f, 1f)
              isDragging = true
              anchorPositionMs = positionMs
              dragFraction = ratio
              precisionTier = ScrubPrecisionTier.NORMAL
              lastMarkerIndex = SeekMarkerCalculator.markerIndex(ratio)
              lastHapticElapsedMs = SystemClock.elapsedRealtime()
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
              onPreviewRatioChange(ratio)
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              val width = size.width.toFloat().coerceAtLeast(1f)
              trackWidthPx = width
              val verticalOffset = change.position.y - (size.height / 2f)
              val nextTier = GestureScrubMath.resolvePrecisionTier(verticalOffset)
              if (nextTier != precisionTier) {
                precisionTier = nextTier
                dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
              }
              val nextRatio =
                GestureScrubMath.computeIncrementalFraction(
                  currentFraction = dragFraction,
                  deltaXPx = dragAmount,
                  trackWidthPx = width,
                  precision = nextTier,
                )
              dragFraction = nextRatio
              val now = SystemClock.elapsedRealtime()
              val transition =
                SeekMarkerCalculator.evaluateStepCue(
                  previousIndex = lastMarkerIndex,
                  newFraction = nextRatio,
                  elapsedSinceLastMs = now - lastHapticElapsedMs,
                )
              lastMarkerIndex = transition.markerIndex
              if (transition.cue != SeekHapticCue.NONE) {
                lastHapticElapsedMs = now
                dispatchSeekHaptic(view, hapticFeedback, transition.cue)
              }
              onPreviewRatioChange(nextRatio)
            },
            onDragEnd = {
              val targetMs = GestureScrubMath.resolvePositionMs(dragFraction, safeDuration)
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.COMMIT)
              onSeek(targetMs)
              isDragging = false
              precisionTier = ScrubPrecisionTier.NORMAL
              onPreviewRatioChange(null)
            },
            onDragCancel = {
              isDragging = false
              precisionTier = ScrubPrecisionTier.NORMAL
              onPreviewRatioChange(null)
            },
          )
        },
    contentAlignment = Alignment.Center,
  ) {
    if (!compact && isDragging) {
      val previewMs = GestureScrubMath.resolvePositionMs(dragFraction, safeDuration)
      val deltaText = GestureScrubMath.formatScrubDelta(previewMs, anchorPositionMs)
      val precisionText =
        if (precisionTier == ScrubPrecisionTier.NORMAL) ""
        else " · ${if (isEn) precisionTier.labelEn else precisionTier.labelKo}"
      val thumbOffsetX = ((activeFraction - 0.5f) * trackWidthPx).roundToInt()

      Popup(
        alignment = Alignment.TopCenter,
        offset = IntOffset(thumbOffsetX, -110),
      ) {
        AnimatedVisibility(
          visible = isDragging,
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(Color(0xEE141824))
                .border(0.9.dp, accentColor.copy(alpha = 0.65f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("scrub_preview_pill"),
          ) {
            Text(
              text = "${formatDuration(previewMs)} ($deltaText)$precisionText",
              style = MaterialTheme.typography.labelMedium,
              color = Color.White,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
      trackWidthPx = size.width
      val radiusPx = thumbRadius.toPx()
      val strokePx = trackHeight.toPx()
      val startX = radiusPx
      val endX = (size.width - radiusPx).coerceAtLeast(startX + 1f)
      val centerY = size.height / 2f
      val thumbX = startX + (endX - startX) * activeFraction

      // Frosted inactive base track
      drawLine(
        color = Color.White.copy(alpha = 0.16f),
        start = Offset(startX, centerY),
        end = Offset(endX, centerY),
        strokeWidth = strokePx,
        cap = StrokeCap.Round,
      )

      // Media3 buffered progress layer
      if (bufferedFraction > activeFraction && bufferedFraction > 0.01f) {
        val bufferedX = startX + (endX - startX) * bufferedFraction
        drawLine(
          color = Color.White.copy(alpha = 0.28f),
          start = Offset(startX, centerY),
          end = Offset(bufferedX, centerY),
          strokeWidth = strokePx,
          cap = StrokeCap.Round,
        )
      }

      // Granular track progress markers revealed during scrubbing
      if (!compact || isDragging) {
        val markerCount = SeekMarkerCalculator.DEFAULT_MARKER_COUNT
        for (i in 1 until markerCount) {
          val markerRatio = i.toFloat() / markerCount.toFloat()
          val mx = startX + (endX - startX) * markerRatio
          val isMajor = SeekMarkerCalculator.isMajorMilestone(i, markerCount)
          if (isDragging || isMajor) {
            drawCircle(
              color =
                when {
                  isMajor && isDragging -> Color.White.copy(alpha = 0.60f)
                  isMajor -> Color.White.copy(alpha = 0.24f)
                  else -> Color.White.copy(alpha = 0.26f)
                },
              radius = if (isMajor) 2.2f else 1.25f,
              center = Offset(mx, centerY),
            )
          }
        }
      }

      // Ambient glow under active played progress fill
      if (activeFraction > 0.005f) {
        drawLine(
          color = accentColor.copy(alpha = if (isDragging) 0.48f else 0.26f),
          start = Offset(startX, centerY),
          end = Offset(thumbX, centerY),
          strokeWidth = strokePx * 2.15f,
          cap = StrokeCap.Round,
        )
        drawLine(
          brush =
            Brush.horizontalGradient(
              colors = listOf(accentColor, accentColor.copy(alpha = 0.92f), Color.White),
              startX = startX,
              endX = thumbX.coerceAtLeast(startX + 1f),
            ),
          start = Offset(startX, centerY),
          end = Offset(thumbX, centerY),
          strokeWidth = strokePx,
          cap = StrokeCap.Round,
        )
      }

      // Outer halo while dragging
      if (isDragging) {
        drawCircle(
          color = accentColor.copy(alpha = 0.34f),
          radius = radiusPx * 1.8f,
          center = Offset(thumbX, centerY),
        )
      }

      // Crisp macOS thumb
      drawCircle(
        color = Color.White,
        radius = radiusPx,
        center = Offset(thumbX, centerY),
      )
    }
  }
}
