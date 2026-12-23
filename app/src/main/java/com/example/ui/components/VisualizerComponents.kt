package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.VisualizerDisplayMode
import com.example.playback.AudioStreamStatsFormatter
import com.example.playback.VisualizerFrame
import com.example.playback.VisualizerTelemetry
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.delay

/** 소리 그래프만 따로 구독한다: 새 프레임마다 플레이어 화면 전체가 다시 짜이지 않게. */
@Composable
fun LiveVisualizerPanel(
  frameFlow: kotlinx.coroutines.flow.StateFlow<VisualizerFrame>,
  mode: VisualizerDisplayMode,
  isPlaying: Boolean,
  isEn: Boolean,
  onSelectMode: (VisualizerDisplayMode) -> Unit,
  compact: Boolean = false,
) {
  val frame by frameFlow.collectAsStateWithLifecycle()
  RealtimeMedia3VisualizerPanel(frame, mode, isPlaying, isEn, onSelectMode, compact)
}

@Composable
fun RealtimeMedia3VisualizerPanel(
  frame: VisualizerFrame,
  mode: VisualizerDisplayMode,
  isPlaying: Boolean,
  isEn: Boolean,
  onSelectMode: (VisualizerDisplayMode) -> Unit,
  compact: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val accentColor = skin.accent
  val highlightColor = lerp(accentColor, Color.White, 0.55f)
  val deepGlowColor = lerp(accentColor, skin.topGradient, 0.55f)

  // Smoothly decay any trailing spectrum/waveform energy when playback pauses
  LaunchedEffect(isPlaying, frame.sequence) {
    if (!isPlaying && !frame.isPlaying) {
      val hasEnergy =
        frame.rmsLevel > 0.002f ||
          frame.spectrumBins.any { it > 0.004f } ||
          frame.peakHoldBins.any { it > 0.004f } ||
          frame.waveformSamples.any { abs(it) > 0.004f }
      if (hasEnergy) {
        delay(28L)
        VisualizerTelemetry.stepIdleDecay()
      }
    }
  }

  val activeSignal = isPlaying && frame.isPlaying
  val canvasHeight: Dp = if (compact) 54.dp else 72.dp
  val statusDotColor by animateColorAsState(
    targetValue = if (activeSignal) accentColor else TextSecondary.copy(alpha = 0.45f),
    label = "visualizer_dot_color",
  )

  val rmsDb = AudioStreamStatsFormatter.toDbfs(frame.rmsLevel)
  val rateKhz =
    if (frame.sampleRateHz > 0) AudioStreamStatsFormatter.formatSampleRate(frame.sampleRateHz)
    else "44.1 kHz"
  val liveMetaText =
    if (activeSignal) {
      "$rateKhz · ${AudioStreamStatsFormatter.formatDbfs(rmsDb)}"
    } else {
      if (isEn) "Media3 PCM · Ready" else "Media3 PCM · 대기"
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeLarge)
        .background(skin.glassSurface)
        .border(0.8.dp, skin.glassBorder, SquircleShapeLarge)
        .padding(horizontal = 12.dp, vertical = if (compact) 6.dp else 8.dp)
        .testTag("realtime_audio_visualizer_panel"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(7.dp)
              .clip(CircleShape)
              .background(statusDotColor),
        )
        Text(
          text = liveMetaText,
          style = MaterialTheme.typography.labelSmall,
          color = if (activeSignal) TextPrimary else TextSecondary,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        VisualizerDisplayMode.entries.forEach { option ->
          VisualizerModePill(
            mode = option,
            selected = mode == option,
            accentColor = accentColor,
            isEn = isEn,
            compact = compact,
            onClick = { onSelectMode(option) },
          )
        }
      }
    }

    Spacer(Modifier.height(if (compact) 2.dp else 4.dp))

    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(canvasHeight)
          .clip(RoundedCornerShape(12.dp))
          .background(Color.Black.copy(alpha = 0.24f))
          .border(0.6.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
          .clipToBounds(),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(canvasHeight)
            .padding(horizontal = 6.dp, vertical = 5.dp)
            .testTag("realtime_audio_visualizer_canvas"),
      ) {
        drawGridGuides(guideColor = Color.White.copy(alpha = 0.06f))
        when (mode) {
          VisualizerDisplayMode.SPECTRUM ->
            drawSpectrumBars(
              bins = frame.spectrumBins,
              peakCaps = frame.peakHoldBins,
              accentColor = accentColor,
              highlightColor = highlightColor,
              deepColor = deepGlowColor,
            )
          VisualizerDisplayMode.WAVEFORM ->
            drawWaveformTrace(
              samples = frame.waveformSamples,
              accentColor = accentColor,
              highlightColor = highlightColor,
              fillAlpha = 0.28f,
            )
          VisualizerDisplayMode.DUAL -> {
            drawMirrorSpectrum(
              bins = frame.spectrumBins,
              accentColor = accentColor,
              deepColor = deepGlowColor,
            )
            drawWaveformTrace(
              samples = frame.waveformSamples,
              accentColor = highlightColor,
              highlightColor = Color.White,
              fillAlpha = 0.14f,
            )
          }
        }
      }

      if (!activeSignal && frame.rmsLevel < 0.01f) {
        Text(
          text =
            if (isEn) "MEDIA3 AUDIO ANALYZER"
            else "MEDIA3 실시간 오디오 파형",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary.copy(alpha = 0.55f),
          fontWeight = FontWeight.Medium,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun VisualizerModePill(
  mode: VisualizerDisplayMode,
  selected: Boolean,
  accentColor: Color,
  isEn: Boolean,
  compact: Boolean,
  onClick: () -> Unit,
) {
  val label = if (isEn) mode.labelEn else mode.labelKo
  val icon =
    when (mode) {
      VisualizerDisplayMode.SPECTRUM -> Icons.Rounded.Equalizer
      VisualizerDisplayMode.WAVEFORM -> Icons.Rounded.Waves
      VisualizerDisplayMode.DUAL -> Icons.Rounded.GraphicEq
    }
  val bg by animateColorAsState(
    targetValue = if (selected) accentColor.copy(alpha = 0.28f) else Color.Transparent,
    label = "vis_pill_bg",
  )
  val border by animateColorAsState(
    targetValue = if (selected) accentColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.10f),
    label = "vis_pill_border",
  )
  val contentColor = if (selected) Color.White else TextSecondary

  Box(
    modifier =
      Modifier
        .heightIn(min = 48.dp)
        .clip(CircleShape)
        .clickable(role = Role.Tab, onClick = onClick)
        .semantics { contentDescription = label }
        .padding(vertical = 8.dp)
        .testTag("visualizer_mode_${mode.name.lowercase()}"),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier =
        Modifier
          .clip(CircleShape)
          .background(bg)
          .border(0.8.dp, border, CircleShape)
          .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) accentColor else TextSecondary,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
      )
    }
  }
}

private fun DrawScope.drawGridGuides(guideColor: Color) {
  val w = size.width
  val h = size.height
  if (w <= 0f || h <= 0f) return
  val midY = h * 0.5f
  drawLine(
    color = guideColor.copy(alpha = 0.12f),
    start = Offset(0f, midY),
    end = Offset(w, midY),
    strokeWidth = 1f,
  )
  drawLine(
    color = guideColor,
    start = Offset(0f, h * 0.25f),
    end = Offset(w, h * 0.25f),
    strokeWidth = 1f,
  )
  drawLine(
    color = guideColor,
    start = Offset(0f, h * 0.75f),
    end = Offset(w, h * 0.75f),
    strokeWidth = 1f,
  )
}

private fun DrawScope.drawSpectrumBars(
  bins: List<Float>,
  peakCaps: List<Float>,
  accentColor: Color,
  highlightColor: Color,
  deepColor: Color,
) {
  val count = bins.size
  if (count == 0 || size.width <= 0f || size.height <= 0f) return

  val slotWidth = size.width / count.toFloat()
  val barWidth = (slotWidth * 0.68f).coerceAtLeast(2f)
  val xOffset = (slotWidth - barWidth) * 0.5f
  val corner = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)
  val maxBarHeight = size.height
  val capHeight = 2.5.dp.toPx().coerceAtLeast(2f)

  val barBrush =
    Brush.verticalGradient(
      colors = listOf(highlightColor, accentColor, deepColor.copy(alpha = 0.85f)),
      startY = 0f,
      endY = maxBarHeight,
    )

  for (i in 0 until count) {
    val amp = bins[i].coerceIn(0f, 1f)
    val barHeight = max(amp * maxBarHeight, 2.dp.toPx())
    val left = i * slotWidth + xOffset
    val top = maxBarHeight - barHeight

    if (amp > 0.04f) {
      drawRoundRect(
        color = accentColor.copy(alpha = 0.22f * amp),
        topLeft = Offset(left - 1f, (top - 2f).coerceAtLeast(0f)),
        size = Size(barWidth + 2f, (barHeight + 2f).coerceAtMost(maxBarHeight)),
        cornerRadius = corner,
      )
    }

    drawRoundRect(
      brush = barBrush,
      topLeft = Offset(left, top),
      size = Size(barWidth, barHeight),
      cornerRadius = corner,
    )

    val capAmp = peakCaps.getOrElse(i) { amp }.coerceIn(0f, 1f)
    if (capAmp > 0.02f) {
      val capY = (maxBarHeight - capAmp * maxBarHeight - capHeight).coerceIn(0f, maxBarHeight - capHeight)
      drawRoundRect(
        color = Color.White.copy(alpha = (0.45f + capAmp * 0.55f).coerceIn(0f, 1f)),
        topLeft = Offset(left, capY),
        size = Size(barWidth, capHeight),
        cornerRadius = CornerRadius(capHeight * 0.5f, capHeight * 0.5f),
      )
    }
  }
}

private fun DrawScope.drawMirrorSpectrum(
  bins: List<Float>,
  accentColor: Color,
  deepColor: Color,
) {
  val count = bins.size
  if (count == 0 || size.width <= 0f || size.height <= 0f) return

  val slotWidth = size.width / count.toFloat()
  val barWidth = (slotWidth * 0.62f).coerceAtLeast(2f)
  val xOffset = (slotWidth - barWidth) * 0.5f
  val halfH = size.height * 0.5f
  val corner = CornerRadius(barWidth * 0.45f, barWidth * 0.45f)

  for (i in 0 until count) {
    val amp = bins[i].coerceIn(0f, 1f)
    if (amp <= 0.015f) continue
    val halfBar = max(amp * halfH * 0.92f, 2f)
    val left = i * slotWidth + xOffset
    drawRoundRect(
      brush =
        Brush.verticalGradient(
          colors =
            listOf(
              accentColor.copy(alpha = 0.34f),
              deepColor.copy(alpha = 0.16f),
              accentColor.copy(alpha = 0.34f),
            ),
          startY = halfH - halfBar,
          endY = halfH + halfBar,
        ),
      topLeft = Offset(left, halfH - halfBar),
      size = Size(barWidth, halfBar * 2f),
      cornerRadius = corner,
    )
  }
}

private fun DrawScope.drawWaveformTrace(
  samples: List<Float>,
  accentColor: Color,
  highlightColor: Color,
  fillAlpha: Float,
) {
  val count = samples.size
  if (count < 2 || size.width <= 0f || size.height <= 0f) return

  val w = size.width
  val h = size.height
  val midY = h * 0.5f
  val maxAmpPx = h * 0.44f
  val stepX = w / (count - 1).toFloat()

  val strokePath = Path()
  val fillPath = Path()

  val firstY = midY - samples[0].coerceIn(-1f, 1f) * maxAmpPx
  strokePath.moveTo(0f, firstY)
  fillPath.moveTo(0f, midY)
  fillPath.lineTo(0f, firstY)

  var prevX = 0f
  var prevY = firstY
  for (i in 1 until count) {
    val x = i * stepX
    val y = midY - samples[i].coerceIn(-1f, 1f) * maxAmpPx
    val ctrlX = (prevX + x) * 0.5f
    strokePath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
    fillPath.cubicTo(ctrlX, prevY, ctrlX, y, x, y)
    prevX = x
    prevY = y
  }

  fillPath.lineTo(w, midY)
  fillPath.close()

  drawPath(
    path = fillPath,
    brush =
      Brush.verticalGradient(
        colors =
          listOf(
            accentColor.copy(alpha = fillAlpha),
            accentColor.copy(alpha = fillAlpha * 0.18f),
            accentColor.copy(alpha = fillAlpha),
          ),
        startY = 0f,
        endY = h,
      ),
  )

  // Soft outer glow stroke
  drawPath(
    path = strokePath,
    color = accentColor.copy(alpha = 0.36f),
    style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )

  // Crisp core waveform stroke
  drawPath(
    path = strokePath,
    brush = Brush.horizontalGradient(listOf(accentColor, highlightColor, accentColor)),
    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}
