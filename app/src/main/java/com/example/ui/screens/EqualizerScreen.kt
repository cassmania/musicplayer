package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.AuxEffectInfo
import com.example.model.BuiltinCatalog
import com.example.model.EqPresetModel
import com.example.model.LanguageMode
import com.example.model.ReverbPreset
import com.example.playback.Media3AudioFxStatus
import com.example.rust.RustAudioBridge
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.EqCrimson
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onToggleEnabled: (Boolean) -> Unit,
  onSelectPreset: (EqPresetModel) -> Unit,
  onResetFlat: () -> Unit,
  onToggleBandMode: (Boolean) -> Unit,
  onBandChange: (Int, Float) -> Unit,
  onReverbChange: (Int) -> Unit,
  onBassBoostChange: (Int) -> Unit,
  onVirtualizerChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val s = state.settings
  val skin = LocalMacAmpSkin.current
  val accentColor = skin.accent
  var showReverbMenu by remember { mutableStateOf(false) }

  val presetsRow1 = remember(state.eqPresets) {
    state.eqPresets.filterIndexed { index, _ -> index % 2 == 0 }
  }
  val presetsRow2 = remember(state.eqPresets) {
    state.eqPresets.filterIndexed { index, _ -> index % 2 == 1 }
  }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xFF0E1014))
        .verticalScroll(rememberScrollState()),
  ) {
    SubScreenTopBar(
      title = if (isEn) "Equalizer" else "이퀄라이저",
      onBack = onBack,
      onGoHome = onGoHome,
      trailingContent = {
        IconButton(
          onClick = onResetFlat,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("eq_reset_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.RestartAlt,
            contentDescription = if (isEn) "Reset to Flat" else "플랫으로 초기화",
            tint = TextPrimary,
          )
        }
        Switch(
          checked = s.eqEnabled,
          onCheckedChange = onToggleEnabled,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = accentColor,
              uncheckedThumbColor = Color(0xFFB0B7C3),
              uncheckedTrackColor = Color(0xFF2B2F3A),
            ),
          modifier = Modifier.padding(end = 6.dp).testTag("eq_master_switch"),
        )
      },
    )

    Media3AudioFxStatusCard(
      status = state.audioFxStatus,
      eqEnabled = s.eqEnabled,
      accentColor = accentColor,
      isEn = isEn,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )

    Spacer(Modifier.height(10.dp))

    // 2-Row Horizontally Scrollable Preset Chips (Bass Boost, Acoustic, Vocal, Flat, etc.)
    val presetScroll = rememberScrollState()
    Column(
      modifier = Modifier.fillMaxWidth().horizontalScroll(presetScroll).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presetsRow1.forEach { preset ->
          PresetChip(
            label = if (isEn) preset.nameEn else preset.nameKo,
            selected = s.activeEqPresetId == preset.id,
            accentColor = accentColor,
            onClick = { onSelectPreset(preset) },
            modifier = Modifier.testTag("eq_preset_${preset.id}"),
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presetsRow2.forEach { preset ->
          PresetChip(
            label = if (isEn) preset.nameEn else preset.nameKo,
            selected = s.activeEqPresetId == preset.id,
            accentColor = accentColor,
            onClick = { onSelectPreset(preset) },
            modifier = Modifier.testTag("eq_preset_${preset.id}"),
          )
        }
      }
    }

    Spacer(Modifier.height(14.dp))

    // Live Frequency Response Curve Visualizer
    EqFrequencyCurveCard(
      bands10 = s.customBands10,
      enabled = s.eqEnabled,
      accentColor = accentColor,
      modifier = Modifier.padding(horizontal = 16.dp).testTag("eq_frequency_curve"),
    )

    Spacer(Modifier.height(14.dp))

    // Vertical Band Sliders with 15 / 0 / -15 axis
    val bandLabels = if (s.is10BandMode) BuiltinCatalog.bands10Labels else BuiltinCatalog.bands5Labels
    val bandValues =
      if (s.is10BandMode) {
        s.customBands10
      } else {
        listOf(
          (s.customBands10[0] + s.customBands10[1]) / 2f,
          (s.customBands10[2] + s.customBands10[3]) / 2f,
          (s.customBands10[4] + s.customBands10[5]) / 2f,
          (s.customBands10[6] + s.customBands10[7]) / 2f,
          (s.customBands10[8] + s.customBands10[9]) / 2f,
        )
      }

    Row(
      modifier = Modifier.fillMaxWidth().height(258.dp).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.fillMaxHeight().padding(vertical = 24.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End,
      ) {
        Text("+15", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Text("0", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        Text("-15", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
      }

      Row(
        modifier =
          Modifier
            .weight(1f)
            .fillMaxHeight()
            .then(if (s.is10BandMode) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        horizontalArrangement =
          if (s.is10BandMode) Arrangement.spacedBy(10.dp) else Arrangement.SpaceEvenly,
      ) {
        bandValues.forEachIndexed { idx, gain ->
          VerticalEqBandSlider(
            label = bandLabels[idx],
            valueDb = gain,
            enabled = s.eqEnabled,
            activeColor = accentColor,
            onValueChange = { newDb -> onBandChange(idx, newDb) },
            modifier =
              (if (s.is10BandMode) Modifier.width(56.dp) else Modifier.weight(1f))
                .testTag("eq_band_slider_$idx"),
          )
        }
      }
    }

    Spacer(Modifier.height(12.dp))

    // 5밴드 / 10밴드 Segmented Control
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .clip(SquircleShapeMedium)
          .background(Color(0xFF1A1D24))
          .padding(4.dp),
    ) {
      val mode5Selected = !s.is10BandMode
      Box(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (mode5Selected) Color(0xFF3E424B) else Color.Transparent)
            .clickable { onToggleBandMode(false) }
            .padding(vertical = 11.dp)
            .testTag("eq_5band_button"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = if (isEn) "5-Band" else "5밴드",
          style = MaterialTheme.typography.titleMedium,
          color = if (mode5Selected) TextPrimary else TextSecondary,
        )
      }
      Box(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (!mode5Selected) Color(0xFF3E424B) else Color.Transparent)
            .clickable { onToggleBandMode(true) }
            .padding(vertical = 11.dp)
            .testTag("eq_10band_button"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = if (isEn) "10-Band" else "10밴드",
          style = MaterialTheme.typography.titleMedium,
          color = if (!mode5Selected) TextPrimary else TextSecondary,
        )
      }
    }

    Spacer(Modifier.height(20.dp))

    // Reverb (AuxEffectInfo) Dropdown
    val currentReverb = ReverbPreset.entries.firstOrNull { it.index == s.reverbIndex } ?: ReverbPreset.NONE
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(
          text = if (isEn) "Reverb (AuxEffect)" else "소리 울림 (Reverb)",
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
        )
        Text(
          text =
            if (state.audioFxStatus.auxEffectId != AuxEffectInfo.NO_AUX_EFFECT_ID) {
              if (isEn) "Attached to Media3 Aux #${state.audioFxStatus.auxEffectId}"
              else "Media3 AuxEffect #${state.audioFxStatus.auxEffectId} 연결됨"
            } else {
              if (isEn) "Bypassed" else "비활성"
            },
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      Box {
        Row(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .clickable { showReverbMenu = true }
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("eq_reverb_selector"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isEn) currentReverb.labelEn else currentReverb.labelKo,
            style = MaterialTheme.typography.titleMedium,
            color = accentColor,
          )
          Icon(
            imageVector = if (showReverbMenu) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
            contentDescription = if (isEn) "Select reverb preset" else "리버브 선택",
            tint = accentColor,
          )
        }
        DropdownMenu(
          expanded = showReverbMenu,
          onDismissRequest = { showReverbMenu = false },
          modifier = Modifier.background(Color(0xFF23262F)),
        ) {
          ReverbPreset.entries.forEach { preset ->
            DropdownMenuItem(
              text = {
                Text(
                  text = if (isEn) preset.labelEn else preset.labelKo,
                  color = if (preset.index == s.reverbIndex) Color.White else TextSecondary,
                  fontWeight = if (preset.index == s.reverbIndex) FontWeight.Bold else FontWeight.Normal,
                )
              },
              onClick = {
                onReverbChange(preset.index)
                showReverbMenu = false
              },
            )
          }
        }
      }
    }

    Spacer(Modifier.height(16.dp))

    SegmentedEffectBar(
      label = if (isEn) "Bass Boost" else "베이스 부스트",
      value = s.bassBoost,
      enabled = s.eqEnabled,
      activeColor = accentColor,
      onValueChange = onBassBoostChange,
      modifier = Modifier.padding(horizontal = 18.dp).testTag("eq_bass_boost_bar"),
    )

    Spacer(Modifier.height(16.dp))

    SegmentedEffectBar(
      label = if (isEn) "Virtualizer" else "버추얼라이저",
      value = s.virtualizer,
      enabled = s.eqEnabled,
      activeColor = accentColor,
      onValueChange = onVirtualizerChange,
      modifier = Modifier.padding(horizontal = 18.dp).testTag("eq_virtualizer_bar"),
    )

    Spacer(Modifier.height(14.dp))
    Text(
      text = "DSP: ${state.rustEngineBanner}",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun Media3AudioFxStatusCard(
  status: Media3AudioFxStatus,
  eqEnabled: Boolean,
  accentColor: Color,
  isEn: Boolean,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeMedium)
        .background(Color(0xFF171A21))
        .border(0.8.dp, Color.White.copy(alpha = 0.08f), SquircleShapeMedium)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(34.dp)
          .clip(CircleShape)
          .background(if (eqEnabled) accentColor.copy(alpha = 0.2f) else Color(0xFF252932)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.GraphicEq,
        contentDescription = null,
        tint = if (eqEnabled) accentColor else TextSecondary,
        modifier = Modifier.size(18.dp),
      )
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          if (isEn) "Media3 AudioSink DSP"
          else "Media3 오디오 이펙트 엔진",
        style = MaterialTheme.typography.titleSmall,
        color = TextPrimary,
        fontWeight = FontWeight.SemiBold,
      )
      val formatLabel =
        if (status.sampleRateHz > 0) "${status.sampleRateHz / 1000f}kHz · ${status.channelCount}ch"
        else if (isEn) "Awaiting audio stream" else "오디오 스트림 대기 중"
      val sessionLabel =
        if (status.audioSessionId > 0) "Session #${status.audioSessionId}"
        else "Session --"
      Text(
        text = "$formatLabel · $sessionLabel",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
      )
    }
    Box(
      modifier =
        Modifier
          .clip(CircleShape)
          .background(
            if (eqEnabled) accentColor.copy(alpha = 0.22f)
            else Color.White.copy(alpha = 0.07f),
          )
          .padding(horizontal = 9.dp, vertical = 4.dp),
    ) {
      Text(
        text =
          when {
            !eqEnabled -> "BYPASS"
            status.processorActive -> "ACTIVE"
            else -> "READY"
          },
        style = MaterialTheme.typography.labelSmall,
        color = if (eqEnabled) accentColor else TextSecondary,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun EqFrequencyCurveCard(
  bands10: List<Float>,
  enabled: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val animatedBands =
    List(10) { idx ->
      val raw = if (enabled) bands10.getOrElse(idx) { 0f } else 0f
      val v by
        animateFloatAsState(
          targetValue = raw.coerceIn(-15f, 15f),
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "eq_curve_band_$idx",
        )
      v
    }
  val curveSamples = remember(animatedBands) { RustAudioBridge.sampleFrequencyResponse(animatedBands, steps = 42) }
  val strokeColor by
    animateColorAsState(
      targetValue = if (enabled) accentColor else Color(0xFF565B68),
      label = "eq_curve_color",
    )

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(92.dp)
        .clip(SquircleShapeLarge)
        .background(Color(0xFF151820))
        .border(0.8.dp, Color.White.copy(alpha = 0.08f), SquircleShapeLarge)
        .padding(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val midY = h / 2f

      // Horizontal 0dB and +/-7.5dB grid lines
      drawLine(
        color = Color.White.copy(alpha = 0.14f),
        start = Offset(0f, midY),
        end = Offset(w, midY),
        strokeWidth = 1.5f,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.05f),
        start = Offset(0f, h * 0.25f),
        end = Offset(w, h * 0.25f),
        strokeWidth = 1f,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.05f),
        start = Offset(0f, h * 0.75f),
        end = Offset(w, h * 0.75f),
        strokeWidth = 1f,
      )

      if (curveSamples.size >= 2) {
        val linePath = Path()
        val fillPath = Path()
        val points =
          curveSamples.mapIndexed { idx, db ->
            val x = (idx.toFloat() / (curveSamples.size - 1).toFloat()) * w
            val normY = ((15f - db.coerceIn(-15f, 15f)) / 30f)
            val y = (normY * (h - 12f)) + 6f
            Offset(x, y)
          }

        linePath.moveTo(points.first().x, points.first().y)
        fillPath.moveTo(points.first().x, midY)
        fillPath.lineTo(points.first().x, points.first().y)

        for (i in 1 until points.size) {
          val prev = points[i - 1]
          val curr = points[i]
          val cx = (prev.x + curr.x) / 2f
          linePath.cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
          fillPath.cubicTo(cx, prev.y, cx, curr.y, curr.x, curr.y)
        }
        fillPath.lineTo(points.last().x, midY)
        fillPath.close()

        drawPath(
          path = fillPath,
          brush =
            Brush.verticalGradient(
              colors = listOf(strokeColor.copy(alpha = 0.34f), strokeColor.copy(alpha = 0.04f)),
            ),
        )
        drawPath(
          path = linePath,
          color = strokeColor,
          style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }
    }
  }
}

@Composable
private fun PresetChip(
  label: String,
  selected: Boolean,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg by
    animateColorAsState(
      targetValue = if (selected) accentColor else Color(0xFF23262E),
      label = "preset_chip_bg",
    )
  Box(
    modifier =
      modifier
        .heightIn(min = 44.dp)
        .clip(CircleShape)
        .background(bg)
        .border(
          width = if (selected) 1.dp else 0.6.dp,
          color = if (selected) Color.White.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.08f),
          shape = CircleShape,
        )
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = Color.White,
    )
  }
}

@Composable
private fun VerticalEqBandSlider(
  label: String,
  valueDb: Float,
  enabled: Boolean,
  activeColor: Color,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val sliderColor = if (enabled) activeColor else Color(0xFF565B68)
  Column(
    modifier =
      modifier
        .fillMaxHeight()
        .semantics {
          contentDescription = "$label ${"%.1f".format(valueDb)} dB"
          progressBarRangeInfo = ProgressBarRangeInfo(valueDb, -15f..15f)
        },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = if (valueDb > 0f) "+%.1f".format(valueDb) else "%.1f".format(valueDb),
      style = MaterialTheme.typography.labelMedium,
      color = if (enabled) TextPrimary else TextSecondary,
    )
    Box(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(vertical = 8.dp)
          .pointerInput(enabled) {
            detectTapGestures(
              onDoubleTap = { onValueChange(0f) },
              onTap = { offset ->
                val norm = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
                onValueChange(db)
              },
            )
          }
          .pointerInput(enabled) {
            detectDragGestures { change, _ ->
              change.consume()
              val norm = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
              val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
              onValueChange(db)
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width / 2f
        val topPad = 14f
        val botPad = size.height - 14f
        val zeroY = (topPad + botPad) / 2f
        val norm = ((valueDb + 15f) / 30f).coerceIn(0f, 1f)
        val thumbY = botPad - norm * (botPad - topPad)

        drawLine(
          color = Color(0xFF343842),
          start = Offset(cx, topPad),
          end = Offset(cx, botPad),
          strokeWidth = 6f,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = sliderColor,
          start = Offset(cx, zeroY),
          end = Offset(cx, thumbY),
          strokeWidth = 6f,
          cap = StrokeCap.Round,
        )
        drawCircle(
          color = if (enabled) Color.White else Color(0xFFB0B7C3),
          radius = 15f,
          center = Offset(cx, thumbY),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = TextSecondary,
    )
  }
}

@Composable
private fun SegmentedEffectBar(
  label: String,
  value: Int,
  enabled: Boolean,
  activeColor: Color,
  onValueChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val totalSegments = 16
  val activeSegments = ((value / 1000f) * totalSegments).roundToInt().coerceIn(0, totalSegments)
  val barColor = if (enabled) activeColor else Color(0xFF565B68)
  val percent = ((value / 1000f) * 100f).roundToInt().coerceIn(0, 100)

  Row(
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.width(114.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
      )
      Text(
        text = "$percent%",
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled && percent > 0) activeColor else TextSecondary,
      )
    }
    Row(
      modifier =
        Modifier
          .weight(1f)
          .height(34.dp)
          .pointerInput(enabled) {
            detectTapGestures { offset ->
              val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
              onValueChange((ratio * 1000f).roundToInt())
            }
          }
          .pointerInput(enabled) {
            detectDragGestures { change, _ ->
              change.consume()
              val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
              onValueChange((ratio * 1000f).roundToInt())
            }
          },
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      for (i in 0 until totalSegments) {
        val lit = i < activeSegments
        Box(
          modifier =
            Modifier
              .weight(1f)
              .height(if (lit && i == activeSegments - 1) 24.dp else 18.dp)
              .clip(RoundedCornerShape(3.dp))
              .background(if (lit) barColor else Color(0xFF282B33)),
        )
      }
    }
  }
}
