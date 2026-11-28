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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AuxEffectInfo
import com.example.model.BuiltinCatalog
import com.example.model.EqPresetModel
import com.example.model.LanguageMode
import com.example.model.ReverbPreset
import com.example.playback.Media3AudioFxStatus
import com.example.rust.RustAudioBridge
import com.example.ui.components.EqPresetManagerSheet
import com.example.ui.components.EqProfileActionBar
import com.example.ui.components.SaveEqProfileDialog
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import kotlin.math.abs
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
  onSaveUserPreset: (String, String?) -> Unit = { _, _ -> },
  onRenameUserPreset: (String, String) -> Unit = { _, _ -> },
  onDeleteUserPreset: (String) -> Unit = {},
  onDuplicatePresetToUser: (EqPresetModel, String) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val s = state.settings
  val skin = LocalMacAmpSkin.current
  val accentColor = skin.accent
  var showReverbMenu by remember { mutableStateOf(false) }
  var useHorizontalSliders by remember { mutableStateOf(false) }
  var showPresetManagerSheet by remember { mutableStateOf(false) }
  var showCreateProfileDialog by remember { mutableStateOf(false) }
  var renameTargetPreset by remember { mutableStateOf<EqPresetModel?>(null) }
  var cloneSourcePreset by remember { mutableStateOf<EqPresetModel?>(null) }

  val presetsRow1 = remember(state.eqPresets) {
    state.eqPresets.filterIndexed { index, _ -> index % 2 == 0 }
  }
  val presetsRow2 = remember(state.eqPresets) {
    state.eqPresets.filterIndexed { index, _ -> index % 2 == 1 }
  }

  val activeUserPreset =
    remember(state.userEqPresets, s.activeEqPresetId) {
      state.userEqPresets.firstOrNull { it.id == s.activeEqPresetId }
    }
  val activePreset =
    remember(state.userEqPresets, state.eqPresets, s.activeEqPresetId) {
      activeUserPreset ?: state.eqPresets.firstOrNull { it.id == s.activeEqPresetId }
    }
  val activePresetLabel =
    when {
      activePreset != null -> if (isEn) activePreset.nameEn else activePreset.nameKo
      s.activeEqPresetId == "custom" -> if (isEn) "Custom" else "맞춤"
      else -> s.activeEqPresetId.replaceFirstChar { it.uppercase() }
    }

  val bandLabels = if (s.is10BandMode) BuiltinCatalog.bands10Labels else BuiltinCatalog.bands5Labels
  val bandValues =
    remember(s.is10BandMode, s.customBands10) {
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
    }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .verticalScroll(rememberScrollState())
        .navigationBarsPadding(),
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
      glassSurface = skin.glassSurface,
      glassBorder = skin.glassBorder,
      isEn = isEn,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )

    Spacer(Modifier.height(10.dp))

    EqProfileActionBar(
      userProfileCount = state.userEqPresets.size,
      activeUserPreset = activeUserPreset,
      accentColor = accentColor,
      glassSurface = skin.glassSurface,
      glassBorder = skin.glassBorder,
      isEn = isEn,
      onSaveNewClick = { showCreateProfileDialog = true },
      onOverwriteActiveClick = { target ->
        onSaveUserPreset(if (isEn) target.nameEn else target.nameKo, target.id)
      },
      onManageClick = { showPresetManagerSheet = true },
      modifier = Modifier.padding(horizontal = 16.dp),
    )

    if (state.userEqPresets.isNotEmpty()) {
      Spacer(Modifier.height(10.dp))
      val userRowScroll = rememberScrollState()
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(userRowScroll)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        state.userEqPresets.forEach { userPreset ->
          PresetChip(
            label = if (isEn) userPreset.nameEn else userPreset.nameKo,
            selected = s.activeEqPresetId == userPreset.id,
            accentColor = accentColor,
            glassElevated = skin.glassElevated,
            glassBorder = accentColor.copy(alpha = 0.42f),
            onClick = { onSelectPreset(userPreset) },
            modifier = Modifier.testTag("eq_user_preset_chip_${userPreset.id}"),
          )
        }
      }
    }

    Spacer(Modifier.height(10.dp))

    // 2-Row Horizontally Scrollable Preset Chips (Flat, Bass Boost, Acoustic, Vocal, etc.)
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
            glassElevated = skin.glassElevated,
            glassBorder = skin.glassBorder,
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
            glassElevated = skin.glassElevated,
            glassBorder = skin.glassBorder,
            onClick = { onSelectPreset(preset) },
            modifier = Modifier.testTag("eq_preset_${preset.id}"),
          )
        }
      }
    }

    Spacer(Modifier.height(14.dp))

    // Interactive Visual Frequency Response Curve Card (tap/drag on graph directly adjusts bands)
    EqFrequencyCurveCard(
      bands10 = s.customBands10,
      visibleBandValues = bandValues,
      visibleBandLabels = bandLabels,
      is10BandMode = s.is10BandMode,
      enabled = s.eqEnabled,
      activePresetLabel = activePresetLabel,
      headroomAttenuationDb = state.audioFxStatus.headroomAttenuationDb,
      accentColor = accentColor,
      glassSurface = skin.glassSurface,
      glassBorder = skin.glassBorder,
      isEn = isEn,
      onDirectBandChange = onBandChange,
      modifier = Modifier.padding(horizontal = 16.dp).testTag("eq_frequency_curve"),
    )

    Spacer(Modifier.height(14.dp))

    // Interactive Frequency Band Mixer Rack
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .clip(SquircleShapeLarge)
          .background(skin.glassSurface)
          .border(0.8.dp, skin.glassBorder, SquircleShapeLarge)
          .padding(top = 12.dp, bottom = 14.dp, start = 10.dp, end = 12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (isEn) "Frequency Bands (${bandValues.size}-Band)" else "주파수 밴드 (${bandValues.size}밴드)",
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              if (useHorizontalSliders) {
                if (isEn) "Tap dB pill to reset band to 0 dB" else "dB 배지를 탭하면 0 dB로 초기화됩니다"
              } else {
                if (isEn) "Double-tap fader = 0 dB" else "더블 탭 시 0 dB 초기화"
              },
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
        Row(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = 0.08f))
              .border(0.8.dp, skin.glassBorder, CircleShape)
              .clickable { useHorizontalSliders = !useHorizontalSliders }
              .padding(horizontal = 12.dp, vertical = 8.dp)
              .testTag("eq_slider_layout_toggle"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text =
              if (useHorizontalSliders) {
                if (isEn) "Faders" else "페이더 뷰"
              } else {
                if (isEn) "Sliders" else "슬라이더 뷰"
              },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
          )
        }
      }

      Spacer(Modifier.height(8.dp))

      if (useHorizontalSliders) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          bandValues.forEachIndexed { idx, gain ->
            HorizontalEqBandSliderRow(
              label = bandLabels[idx],
              valueDb = gain,
              enabled = s.eqEnabled,
              activeColor = accentColor,
              onValueChange = { newDb -> onBandChange(idx, newDb) },
              modifier = Modifier.testTag("eq_horizontal_slider_$idx"),
            )
          }
        }
      } else {
        Row(
          modifier = Modifier.fillMaxWidth().height(254.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.fillMaxHeight().padding(vertical = 26.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
          ) {
            Text("+15", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("0dB", style = MaterialTheme.typography.labelSmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text("-15", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
          }

          Row(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(if (s.is10BandMode) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
            horizontalArrangement =
              if (s.is10BandMode) Arrangement.spacedBy(8.dp) else Arrangement.SpaceEvenly,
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
      }
    }

    Spacer(Modifier.height(12.dp))

    // 5-Band / 10-Band Segmented Control
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .clip(SquircleShapeMedium)
          .background(skin.glassSurface)
          .border(0.8.dp, skin.glassBorder, SquircleShapeMedium)
          .padding(4.dp),
    ) {
      val mode5Selected = !s.is10BandMode
      Box(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (mode5Selected) accentColor.copy(alpha = 0.24f) else Color.Transparent)
            .border(
              width = if (mode5Selected) 0.8.dp else 0.dp,
              color = if (mode5Selected) accentColor.copy(alpha = 0.7f) else Color.Transparent,
              shape = RoundedCornerShape(12.dp),
            )
            .clickable { onToggleBandMode(false) }
            .padding(vertical = 11.dp)
            .testTag("eq_5band_button"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = if (isEn) "5-Band" else "5밴드",
          style = MaterialTheme.typography.titleMedium,
          color = if (mode5Selected) TextPrimary else TextSecondary,
          fontWeight = if (mode5Selected) FontWeight.SemiBold else FontWeight.Normal,
        )
      }
      Box(
        modifier =
          Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (!mode5Selected) accentColor.copy(alpha = 0.24f) else Color.Transparent)
            .border(
              width = if (!mode5Selected) 0.8.dp else 0.dp,
              color = if (!mode5Selected) accentColor.copy(alpha = 0.7f) else Color.Transparent,
              shape = RoundedCornerShape(12.dp),
            )
            .clickable { onToggleBandMode(true) }
            .padding(vertical = 11.dp)
            .testTag("eq_10band_button"),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = if (isEn) "10-Band" else "10밴드",
          style = MaterialTheme.typography.titleMedium,
          color = if (!mode5Selected) TextPrimary else TextSecondary,
          fontWeight = if (!mode5Selected) FontWeight.SemiBold else FontWeight.Normal,
        )
      }
    }

    Spacer(Modifier.height(14.dp))

    // Spatial / Dynamics Card: Reverb (Media3 AuxEffectInfo), Bass Boost & Virtualizer
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp)
          .clip(SquircleShapeLarge)
          .background(skin.glassSurface)
          .border(0.8.dp, skin.glassBorder, SquircleShapeLarge)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      val currentReverb = ReverbPreset.entries.firstOrNull { it.index == s.reverbIndex } ?: ReverbPreset.NONE
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (isEn) "Reverb (AuxEffect)" else "소리 울림 (Reverb)",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          Text(
            text =
              when {
                state.audioFxStatus.auxEffectId != AuxEffectInfo.NO_AUX_EFFECT_ID ->
                  if (isEn) "Attached to Media3 Aux #${state.audioFxStatus.auxEffectId}"
                  else "Media3 AuxEffect #${state.audioFxStatus.auxEffectId} 연결됨"
                state.audioFxStatus.softwareReverbActive ->
                  if (isEn) "Media3 PCM Spatial DSP" else "Media3 PCM 공간 DSP"
                else ->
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

      SegmentedEffectBar(
        label = if (isEn) "Bass Boost" else "베이스 부스트",
        value = s.bassBoost,
        enabled = s.eqEnabled,
        activeColor = accentColor,
        onValueChange = onBassBoostChange,
        modifier = Modifier.testTag("eq_bass_boost_bar"),
      )

      SegmentedEffectBar(
        label = if (isEn) "Virtualizer" else "버추얼라이저",
        value = s.virtualizer,
        enabled = s.eqEnabled,
        activeColor = accentColor,
        onValueChange = onVirtualizerChange,
        modifier = Modifier.testTag("eq_virtualizer_bar"),
      )
    }

    Spacer(Modifier.height(10.dp))
    Text(
      text = "DSP: ${state.rustEngineBanner}",
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
    )
    Spacer(Modifier.height(16.dp))
  }

  if (showPresetManagerSheet) {
    EqPresetManagerSheet(
      userPresets = state.userEqPresets,
      builtinPresets = state.eqPresets,
      activePresetId = s.activeEqPresetId,
      accentColor = accentColor,
      glassSurface = skin.glassSurface,
      glassBorder = skin.glassBorder,
      isEn = isEn,
      onDismiss = { showPresetManagerSheet = false },
      onApplyPreset = { preset ->
        onSelectPreset(preset)
      },
      onRequestCreateNew = { showCreateProfileDialog = true },
      onOverwriteUserPreset = { preset ->
        onSaveUserPreset(if (isEn) preset.nameEn else preset.nameKo, preset.id)
      },
      onRequestRename = { preset -> renameTargetPreset = preset },
      onDeleteUserPreset = { preset -> onDeleteUserPreset(preset.id) },
      onRequestDuplicateBuiltin = { template -> cloneSourcePreset = template },
    )
  }

  if (showCreateProfileDialog) {
    val suggested =
      if (isEn) "Custom EQ ${state.userEqPresets.size + 1}"
      else "내 EQ 프로필 ${state.userEqPresets.size + 1}"
    SaveEqProfileDialog(
      title = if (isEn) "Save EQ Profile" else "새 EQ 프로필 저장",
      confirmLabel = if (isEn) "Save" else "저장",
      initialName = suggested,
      accentColor = accentColor,
      isEn = isEn,
      onDismiss = { showCreateProfileDialog = false },
      onConfirm = { cleanName ->
        onSaveUserPreset(cleanName, null)
        showCreateProfileDialog = false
      },
    )
  }

  renameTargetPreset?.let { target ->
    SaveEqProfileDialog(
      title = if (isEn) "Rename EQ Profile" else "EQ 프로필 이름 변경",
      confirmLabel = if (isEn) "Rename" else "변경",
      initialName = if (isEn) target.nameEn else target.nameKo,
      accentColor = accentColor,
      isEn = isEn,
      onDismiss = { renameTargetPreset = null },
      onConfirm = { newName ->
        onRenameUserPreset(target.id, newName)
        renameTargetPreset = null
      },
    )
  }

  cloneSourcePreset?.let { template ->
    val templateLabel = if (isEn) template.nameEn else template.nameKo
    SaveEqProfileDialog(
      title = if (isEn) "Clone '$templateLabel'" else "'$templateLabel' 복제 저장",
      confirmLabel = if (isEn) "Clone" else "복제",
      initialName = if (isEn) "$templateLabel Custom" else "$templateLabel 맞춤",
      accentColor = accentColor,
      isEn = isEn,
      onDismiss = { cloneSourcePreset = null },
      onConfirm = { customName ->
        onDuplicatePresetToUser(template, customName)
        cloneSourcePreset = null
      },
    )
  }
}

@Composable
private fun Media3AudioFxStatusCard(
  status: Media3AudioFxStatus,
  eqEnabled: Boolean,
  accentColor: Color,
  glassSurface: Color,
  glassBorder: Color,
  isEn: Boolean,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeMedium)
        .background(glassSurface)
        .border(0.8.dp, glassBorder, SquircleShapeMedium)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier =
        Modifier
          .size(36.dp)
          .clip(CircleShape)
          .background(if (eqEnabled) accentColor.copy(alpha = 0.22f) else Color(0xFF252932)),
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
          if (isEn) "Media3 ExoPlayer Session"
          else "Media3 ExoPlayer 오디오 세션",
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
        text = "$sessionLabel · $formatLabel",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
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
          .border(
            width = 0.7.dp,
            color = if (eqEnabled) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f),
            shape = CircleShape,
          )
          .padding(horizontal = 10.dp, vertical = 5.dp)
          .testTag("eq_session_status_badge"),
    ) {
      Text(
        text =
          when {
            !eqEnabled -> "BYPASS"
            status.processorActive -> "LIVE DSP"
            else -> "ARMED"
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
  visibleBandValues: List<Float>,
  visibleBandLabels: List<String>,
  is10BandMode: Boolean,
  enabled: Boolean,
  activePresetLabel: String,
  headroomAttenuationDb: Float,
  accentColor: Color,
  glassSurface: Color,
  glassBorder: Color,
  isEn: Boolean,
  onDirectBandChange: (Int, Float) -> Unit,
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
  val curveSamples = remember(animatedBands) { RustAudioBridge.sampleFrequencyResponse(animatedBands, steps = 48) }
  val strokeColor by
    animateColorAsState(
      targetValue = if (enabled) accentColor else Color(0xFF565B68),
      label = "eq_curve_color",
    )

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeLarge)
        .background(glassSurface)
        .border(0.8.dp, glassBorder, SquircleShapeLarge)
        .padding(horizontal = 14.dp, vertical = 12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = activePresetLabel,
          style = MaterialTheme.typography.titleSmall,
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = if (isEn) "Response Curve" else "주파수 응답 커브",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
      val trimLabel =
        if (enabled && abs(headroomAttenuationDb) >= 0.1f) {
          if (isEn) "Trim ${"%.1f".format(headroomAttenuationDb)} dB"
          else "피크 보호 ${"%.1f".format(headroomAttenuationDb)} dB"
        } else {
          if (isEn) "Interactive · Drag" else "터치 · 드래그 조절"
        }
      Text(
        text = trimLabel,
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled && abs(headroomAttenuationDb) >= 0.1f) accentColor else TextSecondary,
        fontWeight = FontWeight.Medium,
      )
    }

    Spacer(Modifier.height(8.dp))

    Canvas(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(104.dp)
          .pointerInput(enabled, visibleBandValues.size) {
            detectTapGestures { offset ->
              val count = visibleBandValues.size.coerceAtLeast(1)
              val idx = ((offset.x / size.width.toFloat()) * count).toInt().coerceIn(0, count - 1)
              val norm = 1f - ((offset.y - 8f) / (size.height.toFloat() - 16f)).coerceIn(0f, 1f)
              val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
              onDirectBandChange(idx, db)
            }
          }
          .pointerInput(enabled, visibleBandValues.size) {
            detectDragGestures { change, _ ->
              change.consume()
              val count = visibleBandValues.size.coerceAtLeast(1)
              val idx = ((change.position.x / size.width.toFloat()) * count).toInt().coerceIn(0, count - 1)
              val norm = 1f - ((change.position.y - 8f) / (size.height.toFloat() - 16f)).coerceIn(0f, 1f)
              val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
              onDirectBandChange(idx, db)
            }
          },
    ) {
      val w = size.width
      val h = size.height
      val midY = h / 2f
      val nodeCount = visibleBandValues.size.coerceAtLeast(1)
      val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

      // Horizontal 0dB and +/-7.5dB grid lines
      drawLine(
        color = Color.White.copy(alpha = 0.22f),
        start = Offset(0f, midY),
        end = Offset(w, midY),
        strokeWidth = 1.6f,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.08f),
        start = Offset(0f, h * 0.25f),
        end = Offset(w, h * 0.25f),
        strokeWidth = 1f,
        pathEffect = dashedEffect,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.08f),
        start = Offset(0f, h * 0.75f),
        end = Offset(w, h * 0.75f),
        strokeWidth = 1f,
        pathEffect = dashedEffect,
      )

      // Vertical frequency band guides
      for (i in 0 until nodeCount) {
        val x =
          if (nodeCount == 1) w / 2f
          else (i.toFloat() / (nodeCount - 1).toFloat()) * (w - 20f) + 10f
        drawLine(
          color = Color.White.copy(alpha = 0.06f),
          start = Offset(x, 4f),
          end = Offset(x, h - 4f),
          strokeWidth = 1f,
        )
      }

      if (curveSamples.size >= 2) {
        val linePath = Path()
        val fillPath = Path()
        val points =
          curveSamples.mapIndexed { idx, db ->
            val x = (idx.toFloat() / (curveSamples.size - 1).toFloat()) * (w - 20f) + 10f
            val normY = ((15f - db.coerceIn(-15f, 15f)) / 30f)
            val y = (normY * (h - 16f)) + 8f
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
              colors = listOf(strokeColor.copy(alpha = 0.36f), strokeColor.copy(alpha = 0.04f)),
            ),
        )
        drawPath(
          path = linePath,
          color = strokeColor,
          style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }

      // Glowing interactive nodes for each active frequency band
      visibleBandValues.forEachIndexed { i, rawDb ->
        val db = if (enabled) rawDb else 0f
        val x =
          if (nodeCount == 1) w / 2f
          else (i.toFloat() / (nodeCount - 1).toFloat()) * (w - 20f) + 10f
        val normY = ((15f - db.coerceIn(-15f, 15f)) / 30f)
        val y = (normY * (h - 16f)) + 8f

        drawCircle(
          color = strokeColor.copy(alpha = if (enabled) 0.32f else 0.14f),
          radius = if (is10BandMode) 11f else 14f,
          center = Offset(x, y),
        )
        drawCircle(
          color = if (enabled) Color.White else Color(0xFFB0B7C3),
          radius = if (is10BandMode) 5f else 6.5f,
          center = Offset(x, y),
        )
      }
    }

    Spacer(Modifier.height(4.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      val axisLabels =
        if (is10BandMode) listOf("31Hz", "125Hz", "500Hz", "2kHz", "8kHz", "16kHz")
        else visibleBandLabels
      axisLabels.forEach { lbl ->
        Text(
          text = lbl,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = TextSecondary,
          textAlign = TextAlign.Center,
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
  glassElevated: Color,
  glassBorder: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg by
    animateColorAsState(
      targetValue = if (selected) accentColor else glassElevated,
      label = "preset_chip_bg",
    )
  Box(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(CircleShape)
        .background(bg)
        .border(
          width = if (selected) 1.dp else 0.7.dp,
          color = if (selected) Color.White.copy(alpha = 0.45f) else glassBorder,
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
private fun HorizontalEqBandSliderRow(
  label: String,
  valueDb: Float,
  enabled: Boolean,
  activeColor: Color,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  val sliderColor = if (enabled) activeColor else Color(0xFF565B68)
  val formattedDb = if (valueDb > 0f) "+%.1f".format(valueDb) else "%.1f".format(valueDb)
  Row(
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = TextPrimary,
      modifier = Modifier.width(54.dp),
    )
    Slider(
      value = valueDb.coerceIn(-15f, 15f),
      onValueChange = { raw ->
        val snapped = (raw * 2f).roundToInt() / 2f
        if (snapped == 0f && valueDb != 0f) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        onValueChange(snapped.coerceIn(-15f, 15f))
      },
      valueRange = -15f..15f,
      steps = 59,
      colors =
        SliderDefaults.colors(
          thumbColor = Color.White,
          activeTrackColor = sliderColor,
          inactiveTrackColor = Color.White.copy(alpha = 0.16f),
          activeTickColor = Color.Transparent,
          inactiveTickColor = Color.Transparent,
        ),
      modifier =
        Modifier
          .weight(1f)
          .semantics {
            contentDescription = "$label $formattedDb dB"
          },
    )
    Box(
      modifier =
        Modifier
          .width(64.dp)
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(
            if (enabled && abs(valueDb) >= 0.1f) sliderColor.copy(alpha = 0.2f)
            else Color.White.copy(alpha = 0.06f),
          )
          .border(
            width = 0.8.dp,
            color = if (enabled && abs(valueDb) >= 0.1f) sliderColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
            shape = RoundedCornerShape(12.dp),
          )
          .clickable {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onValueChange(0f)
          },
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "${formattedDb}dB",
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled) TextPrimary else TextSecondary,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
      )
    }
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
  val haptic = LocalHapticFeedback.current
  val sliderColor = if (enabled) activeColor else Color(0xFF565B68)
  val formattedDb = if (valueDb > 0f) "+%.1f".format(valueDb) else "%.1f".format(valueDb)
  Column(
    modifier =
      modifier
        .fillMaxHeight()
        .semantics {
          contentDescription = "$label $formattedDb dB"
          progressBarRangeInfo = ProgressBarRangeInfo(valueDb, -15f..15f)
          setProgress { target ->
            val snapped = ((target.coerceIn(-15f, 15f)) * 2f).roundToInt() / 2f
            onValueChange(snapped)
            true
          }
        },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Box(
      modifier =
        Modifier
          .clip(CircleShape)
          .background(
            if (enabled && abs(valueDb) >= 0.1f) sliderColor.copy(alpha = 0.18f)
            else Color.White.copy(alpha = 0.05f),
          )
          .padding(horizontal = 6.dp, vertical = 2.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = formattedDb,
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled) TextPrimary else TextSecondary,
        fontWeight = if (abs(valueDb) >= 0.1f) FontWeight.SemiBold else FontWeight.Normal,
      )
    }

    Box(
      modifier =
        Modifier
          .weight(1f)
          .fillMaxWidth()
          .padding(vertical = 8.dp)
          .pointerInput(enabled) {
            detectTapGestures(
              onDoubleTap = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onValueChange(0f)
              },
              onTap = { offset ->
                val norm = 1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
                if (db == 0f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onValueChange(db)
              },
            )
          }
          .pointerInput(enabled) {
            detectVerticalDragGestures { change, _ ->
              change.consume()
              val norm = 1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
              val db = ((norm * 30f - 15f) * 2f).roundToInt() / 2f
              if (db == 0f && valueDb != 0f) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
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

        // Recessed outer slot + center 0dB notch
        drawLine(
          color = Color.White.copy(alpha = 0.10f),
          start = Offset(cx, topPad),
          end = Offset(cx, botPad),
          strokeWidth = 9f,
          cap = StrokeCap.Round,
        )
        drawLine(
          color = Color.White.copy(alpha = 0.25f),
          start = Offset(cx - 10f, zeroY),
          end = Offset(cx + 10f, zeroY),
          strokeWidth = 1.5f,
        )

        // Active gain fill from 0dB center line to current thumb position
        drawLine(
          color = sliderColor,
          start = Offset(cx, zeroY),
          end = Offset(cx, thumbY),
          strokeWidth = 7f,
          cap = StrokeCap.Round,
        )

        // Soft halo + crisp thumb cap
        if (enabled) {
          drawCircle(
            color = sliderColor.copy(alpha = 0.28f),
            radius = 22f,
            center = Offset(cx, thumbY),
          )
        }
        drawCircle(
          color = if (enabled) Color.White else Color(0xFFB0B7C3),
          radius = 13.5f,
          center = Offset(cx, thumbY),
        )
        drawCircle(
          color = sliderColor,
          radius = 5.5f,
          center = Offset(cx, thumbY),
        )
      }
    }

    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = TextSecondary,
      fontWeight = FontWeight.Medium,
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
              .background(if (lit) barColor else Color.White.copy(alpha = 0.09f)),
        )
      }
    }
  }
}
