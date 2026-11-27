package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BuiltinCatalog
import com.example.model.EqPresetModel
import com.example.model.LanguageMode
import com.example.model.ReverbPreset
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.EqCrimson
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
  onToggleBandMode: (Boolean) -> Unit,
  onBandChange: (Int, Float) -> Unit,
  onReverbChange: (Int) -> Unit,
  onBassBoostChange: (Int) -> Unit,
  onVirtualizerChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val s = state.settings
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
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState()),
  ) {
    SubScreenTopBar(
      title = if (isEn) "Equalizer" else "이퀄라이저",
      onBack = onBack,
      onGoHome = onGoHome,
      trailingContent = {
        Switch(
          checked = s.eqEnabled,
          onCheckedChange = onToggleEnabled,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = EqCrimson,
              uncheckedThumbColor = Color(0xFFB0B7C3),
              uncheckedTrackColor = Color(0xFF2B2F3A),
            ),
          modifier = Modifier.padding(end = 6.dp).testTag("eq_master_switch"),
        )
      },
    )

    // 2-Row Horizontally Scrollable Preset Chips matching _02 / _05 / _08
    val presetScroll = rememberScrollState()
    Column(
      modifier = Modifier.fillMaxWidth().horizontalScroll(presetScroll).padding(horizontal = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presetsRow1.forEach { preset ->
          PresetChip(
            label = if (isEn) preset.nameEn else preset.nameKo,
            selected = s.activeEqPresetId == preset.id,
            onClick = { onSelectPreset(preset) },
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        presetsRow2.forEach { preset ->
          PresetChip(
            label = if (isEn) preset.nameEn else preset.nameKo,
            selected = s.activeEqPresetId == preset.id,
            onClick = { onSelectPreset(preset) },
          )
        }
      }
    }

    Spacer(Modifier.height(20.dp))

    // Vertical Band Sliders with 15 / 0 / -15 axis matching _02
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
      modifier = Modifier.fillMaxWidth().height(290.dp).padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.fillMaxHeight().padding(vertical = 24.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End,
      ) {
        Text("15", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        Text("0", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
        Text("-15", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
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
            onValueChange = { newDb -> onBandChange(idx, newDb) },
            modifier = if (s.is10BandMode) Modifier.width(56.dp) else Modifier.weight(1f),
          )
        }
      }
    }

    Spacer(Modifier.height(14.dp))

    // 5밴드 / 10밴드 Segmented Control matching _02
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

    Spacer(Modifier.height(24.dp))

    // 소리 울림 (Reverb) Dropdown matching _03
    val currentReverb = ReverbPreset.entries.firstOrNull { it.index == s.reverbIndex } ?: ReverbPreset.NONE
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (isEn) "Reverb" else "소리 울림",
        style = MaterialTheme.typography.titleMedium,
        color = TextPrimary,
      )
      Box {
        Row(
          modifier =
            Modifier
              .clip(RoundedCornerShape(10.dp))
              .clickable { showReverbMenu = true }
              .padding(horizontal = 8.dp, vertical = 6.dp)
              .testTag("eq_reverb_selector"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isEn) currentReverb.labelEn else currentReverb.labelKo,
            style = MaterialTheme.typography.titleMedium,
            color = EqCrimson,
          )
          Icon(
            imageVector = if (showReverbMenu) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
            contentDescription = null,
            tint = EqCrimson,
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

    Spacer(Modifier.height(20.dp))

    // 베이스 부스트 & 버추얼라이저 Segmented LED Bars matching _02
    SegmentedEffectBar(
      label = if (isEn) "Bass Boost" else "베이스 부스트",
      value = s.bassBoost,
      enabled = s.eqEnabled,
      onValueChange = onBassBoostChange,
      modifier = Modifier.padding(horizontal = 18.dp).testTag("eq_bass_boost_bar"),
    )

    Spacer(Modifier.height(20.dp))

    SegmentedEffectBar(
      label = if (isEn) "Virtualizer" else "버추얼라이저",
      value = s.virtualizer,
      enabled = s.eqEnabled,
      onValueChange = onVirtualizerChange,
      modifier = Modifier.padding(horizontal = 18.dp).testTag("eq_virtualizer_bar"),
    )

    Spacer(Modifier.height(18.dp))
    Text(
      text = "DSP: ${state.rustEngineBanner}",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
    )
  }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
  Box(
    modifier =
      Modifier
        .clip(CircleShape)
        .background(if (selected) Color.White else Color(0xFF23262E))
        .border(0.6.dp, Color.White.copy(alpha = 0.08f), CircleShape)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 9.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = if (selected) Color(0xFF0E1014) else TextPrimary,
    )
  }
}

@Composable
private fun VerticalEqBandSlider(
  label: String,
  valueDb: Float,
  enabled: Boolean,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val activeColor = if (enabled) EqCrimson else Color(0xFF565B68)
  Column(
    modifier = modifier.fillMaxHeight(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = "%.1f".format(valueDb),
      style = MaterialTheme.typography.labelMedium,
      color = TextSecondary,
    )
    Box(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(vertical = 8.dp)
          .pointerInput(enabled) {
            detectTapGestures { offset ->
              val norm = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
              val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
              onValueChange(db)
            }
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
          color = activeColor,
          start = Offset(cx, thumbY),
          end = Offset(cx, botPad),
          strokeWidth = 6f,
          cap = StrokeCap.Round,
        )
        drawCircle(
          color = if (enabled) Color.White else Color(0xFFB0B7C3),
          radius = 16f,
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
  onValueChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val totalSegments = 16
  val activeSegments = ((value / 1000f) * totalSegments).roundToInt().coerceIn(0, totalSegments)
  val activeColor = if (enabled) EqCrimson else Color(0xFF565B68)

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
      modifier = Modifier.width(116.dp),
    )
    Row(
      modifier =
        Modifier
          .weight(1f)
          .height(28.dp)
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
              .background(if (lit) activeColor else Color(0xFF282B33)),
        )
      }
    }
  }
}
