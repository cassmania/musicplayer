package com.example.ui.components

import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.playback.AudioStreamStats
import com.example.playback.AudioStreamStatsFormatter
import com.example.playback.Media3AudioFxStatus
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Compact, minimalist floating HUD pill showing live codec, sample rate, and bitrate summary.
 * Tapping expands the full real-time audio statistics overlay.
 */
@Composable
fun AudioStatsHudPill(
  stats: AudioStreamStats,
  isPlaying: Boolean,
  isExpanded: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val pulseTransition = rememberInfiniteTransition(label = "audio_hud_pulse")
  val pulseAlpha = pulseTransition.animateFloat(
    initialValue = 0.45f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "audio_hud_dot",
  )
  // 점 하나 때문에 매 프레임 다시 그리지 않게 8단계로만 바꾼다
  val pulseStep = remember { derivedStateOf { (pulseAlpha.value * 14f).roundToInt() / 14f } }

  val codecLabel = stats.codec.ifBlank { "AUDIO" }
  val rateLabel = if (stats.sampleRateHz > 0) AudioStreamStatsFormatter.formatSampleRate(stats.sampleRateHz) else "—"
  val kbpsLabel = if (stats.bitrateKbps > 0) "${stats.bitrateKbps}k" else "—"

  Row(
    modifier =
      modifier
        .minimumInteractiveComponentSize()
        .clip(CircleShape)
        .background(
          if (isExpanded) skin.accent.copy(alpha = 0.28f)
          else Color.Black.copy(alpha = 0.58f),
        )
        .border(
          width = 0.8.dp,
          color = if (isExpanded) skin.accent else Color.White.copy(alpha = 0.18f),
          shape = CircleShape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 6.dp)
        .testTag("audio_stats_hud_pill"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(6.dp)
          .clip(CircleShape)
          .drawBehind {
            drawRect(
              if (isPlaying) skin.accent.copy(alpha = pulseStep.value)
              else TextSecondary.copy(alpha = 0.5f),
            )
          },
    )
    Icon(
      imageVector = Icons.Rounded.Insights,
      contentDescription = null,
      tint = if (isExpanded) Color.White else skin.accent,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = "$codecLabel · $rateLabel · $kbpsLabel",
      style =
        TextStyle(
          fontFamily = FontFamily.Monospace,
          fontSize = 10.5.sp,
          fontWeight = FontWeight.SemiBold,
          fontFeatureSettings = "tnum",
        ),
      color = Color.White,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * Sleek, minimalist frosted-glass overlay visualizing real-time audio telemetry:
 * codec, bitrate, sample rate, bit depth, channel layout, decoder pipeline, and live PCM signal trace.
 */
@Composable
fun AudioStatsOverlay(
  visible: Boolean,
  stats: AudioStreamStats,
  audioFxStatus: Media3AudioFxStatus,
  isPlaying: Boolean,
  isEn: Boolean,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val effectiveRateHz = if (stats.sampleRateHz > 0) stats.sampleRateHz else audioFxStatus.sampleRateHz
  val effectiveChannels = if (stats.channelCount > 0) stats.channelCount else audioFxStatus.channelCount
  val qualityBadge =
    AudioStreamStatsFormatter.qualityTierBadge(
      codec = stats.codec,
      sampleRateHz = effectiveRateHz,
      bitDepth = stats.bitDepth,
      bitrateKbps = stats.bitrateKbps,
    )

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)),
    exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.96f, animationSpec = tween(160)),
    modifier = modifier,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(24.dp))
          .background(
            Brush.verticalGradient(
              listOf(
                Color(0xDC0B101B),
                Color(0xE807090F),
              ),
            ),
          )
          .border(0.9.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
          .padding(horizontal = 16.dp, vertical = 14.dp)
          .testTag("audio_stats_overlay"),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header bar: tier pill + live status + dismiss
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier =
              Modifier
                .clip(CircleShape)
                .background(skin.accent.copy(alpha = 0.22f))
                .border(0.8.dp, skin.accent.copy(alpha = 0.65f), CircleShape)
                .padding(horizontal = 9.dp, vertical = 4.dp),
          ) {
            Text(
              text = qualityBadge,
              style =
                TextStyle(
                  fontFamily = FontFamily.Monospace,
                  fontSize = 10.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = 0.8.sp,
                ),
              color = Color.White,
            )
          }
          Column {
            Text(
              text = if (isEn) "STREAM TELEMETRY" else "실시간 오디오 텔레메트리",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
              letterSpacing = 0.7.sp,
            )
            Text(
              text =
                if (isPlaying) {
                  if (isEn) "Active PCM Signal" else "실시간 출력 분석 중"
                } else {
                  if (isEn) "Standby · Paused" else "대기 중 · 일시정지"
                },
              style = MaterialTheme.typography.labelMedium,
              color = if (isPlaying) skin.accent else TextSecondary,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        IconButton(
          onClick = onDismiss,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("audio_stats_close_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = if (isEn) "Close audio statistics" else "오디오 통계 닫기",
            tint = TextPrimary,
          )
        }
      }

      // Real-time PCM RMS Waveform Sparkline + Live Level Bars
      LiveSignalTelemetryGraph(
        history = stats.liveSignalHistory,
        rmsNormalized = stats.rmsNormalized,
        peakNormalized = stats.peakNormalized,
        rmsDbfs = stats.rmsDbfs,
        peakDbfs = stats.peakDbfs,
        isPlaying = isPlaying,
        accentColor = skin.accent,
        isEn = isEn,
      )

      // Minimalist 2x2 Metric Matrix
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryStatTile(
            label = if (isEn) "BITRATE" else "비트레이트",
            value = AudioStreamStatsFormatter.formatBitrate(stats.bitrateKbps),
            subValue =
              if (stats.pcmBitrateKbps > 0 && stats.pcmBitrateKbps != stats.bitrateKbps) {
                "Out ${stats.pcmBitrateKbps} kbps"
              } else {
                if (isEn) "Constant / PCM" else "고정 · PCM 스트림"
              },
            accent = skin.accent,
            modifier = Modifier.weight(1f).testTag("audio_stat_bitrate"),
          )
          TelemetryStatTile(
            label = if (isEn) "SAMPLE RATE" else "샘플레이트",
            value = AudioStreamStatsFormatter.formatSampleRate(effectiveRateHz),
            subValue = "${stats.bitDepth}-bit Depth",
            accent = skin.accent,
            modifier = Modifier.weight(1f).testTag("audio_stat_sample_rate"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryStatTile(
            label = if (isEn) "CODEC" else "코덱",
            value = stats.codec.ifBlank { "—" },
            subValue = stats.mimeType.ifBlank { "Media3 Audio" },
            accent = skin.accent,
            modifier = Modifier.weight(1f).testTag("audio_stat_codec"),
          )
          TelemetryStatTile(
            label = if (isEn) "CHANNELS" else "채널",
            value = AudioStreamStatsFormatter.formatChannelLayout(effectiveChannels),
            subValue =
              if (audioFxStatus.processorActive) {
                if (isEn) "10-Band DSP On" else "10밴드 DSP 활성"
              } else {
                if (isEn) "Direct Bypass" else "다이렉트 패스스루"
              },
            accent = skin.accent,
            modifier = Modifier.weight(1f).testTag("audio_stat_channels"),
          )
        }
      }

      // Footer micro telemetry strip: Decoder + Session ID
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            stats.decoderName.ifBlank {
              if (isEn) "Decoder: ExoPlayer DefaultAudioSink" else "디코더: ExoPlayer DefaultAudioSink"
            },
          style =
            TextStyle(
              fontFamily = FontFamily.Monospace,
              fontSize = 10.5.sp,
            ),
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
          text = "SID #${audioFxStatus.audioSessionId}",
          style =
            TextStyle(
              fontFamily = FontFamily.Monospace,
              fontSize = 10.5.sp,
              fontWeight = FontWeight.SemiBold,
              fontFeatureSettings = "tnum",
            ),
          color = skin.accent,
        )
      }
    }
  }
}

@Composable
private fun LiveSignalTelemetryGraph(
  history: List<Float>,
  rmsNormalized: Float,
  peakNormalized: Float,
  rmsDbfs: Float,
  peakDbfs: Float,
  isPlaying: Boolean,
  accentColor: Color,
  isEn: Boolean,
) {
  val animatedRms by animateFloatAsState(
    targetValue = if (isPlaying) rmsNormalized else 0f,
    animationSpec = tween(durationMillis = 80),
    label = "rms_meter",
  )
  val animatedPeak by animateFloatAsState(
    targetValue = if (isPlaying) peakNormalized else 0f,
    animationSpec = tween(durationMillis = 80),
    label = "peak_meter",
  )

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(Color.White.copy(alpha = 0.04f))
        .border(0.7.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (isEn) "SIGNAL ENVELOPE" else "실시간 신호 레벨",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        letterSpacing = 0.6.sp,
      )
      Text(
        text = "RMS ${AudioStreamStatsFormatter.formatDbfs(rmsDbfs)} · PK ${AudioStreamStatsFormatter.formatDbfs(peakDbfs)}",
        style =
          TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
          ),
        color = if (peakDbfs > -1.5f) Color(0xFFFF6B6B) else Color.White,
      )
    }

    Box(modifier = Modifier.fillMaxWidth().height(54.dp)) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val gridPaint = Color.White.copy(alpha = 0.09f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

        // Minimalist reference lines
        listOf(0.25f, 0.55f, 0.85f).forEach { yRatio ->
          val y = h * yRatio
          drawLine(
            color = gridPaint,
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1f,
            pathEffect = dash,
          )
        }

        val samples = if (history.size >= 2) history else List(16) { 0f }
        val stepX = w / (samples.size - 1).coerceAtLeast(1)
        val baselineY = h - 3f
        val linePath = Path()
        val fillPath = Path()

        samples.forEachIndexed { idx, raw ->
          val boosted = (raw * 1.35f).coerceIn(0f, 1f)
          val x = idx * stepX
          val y = baselineY - boosted * (h - 10f)
          if (idx == 0) {
            linePath.moveTo(x, y)
            fillPath.moveTo(x, baselineY)
            fillPath.lineTo(x, y)
          } else {
            val prevX = (idx - 1) * stepX
            val prevBoosted = (samples[idx - 1] * 1.35f).coerceIn(0f, 1f)
            val prevY = baselineY - prevBoosted * (h - 10f)
            val midX = (prevX + x) * 0.5f
            linePath.quadraticTo(prevX, prevY, midX, (prevY + y) * 0.5f)
            fillPath.quadraticTo(prevX, prevY, midX, (prevY + y) * 0.5f)
            if (idx == samples.lastIndex) {
              linePath.lineTo(x, y)
              fillPath.lineTo(x, y)
            }
          }
        }
        fillPath.lineTo(w, baselineY)
        fillPath.close()

        drawPath(
          path = fillPath,
          brush =
            Brush.verticalGradient(
              colors = listOf(accentColor.copy(alpha = 0.34f), accentColor.copy(alpha = 0.02f)),
            ),
        )
        drawPath(
          path = linePath,
          color = accentColor,
          style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val lastY = baselineY - ((samples.lastOrNull() ?: 0f) * 1.35f).coerceIn(0f, 1f) * (h - 10f)
        drawCircle(color = Color.White, radius = 3.5f, center = Offset(w - 2f, lastY))
      }
    }

    // Crisp horizontal RMS / Peak bar
    Canvas(modifier = Modifier.fillMaxWidth().height(5.dp)) {
      val w = size.width
      val h = size.height
      drawRoundRect(
        color = Color.White.copy(alpha = 0.10f),
        size = Size(w, h),
        cornerRadius = CornerRadius(h / 2f, h / 2f),
      )
      val peakW = (w * animatedPeak.coerceIn(0f, 1f))
      if (peakW > 0f) {
        drawRoundRect(
          color = accentColor.copy(alpha = 0.38f),
          size = Size(peakW, h),
          cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
      }
      val rmsW = (w * animatedRms.coerceIn(0f, 1f))
      if (rmsW > 0f) {
        drawRoundRect(
          color = accentColor,
          size = Size(rmsW, h),
          cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
      }
    }
  }
}

@Composable
private fun TelemetryStatTile(
  label: String,
  value: String,
  subValue: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(Color.White.copy(alpha = 0.05f))
        .border(0.7.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
        .padding(horizontal = 12.dp, vertical = 9.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = label,
      style =
        TextStyle(
          fontSize = 9.5.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.7.sp,
        ),
      color = accent.copy(alpha = 0.9f),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = value,
      style =
        TextStyle(
          fontFamily = FontFamily.Monospace,
          fontSize = 14.5.sp,
          fontWeight = FontWeight.Bold,
          fontFeatureSettings = "tnum",
        ),
      color = Color.White,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = subValue,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
