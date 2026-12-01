package com.example.ui.screens

import androidx.compose.material.icons.rounded.BatteryChargingFull
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Download
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SendToMobile
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AudioFocusPolicy
import com.example.model.CrossfadeCurve
import com.example.model.LanguageMode
import com.example.playback.AudioFocusState
import com.example.playback.CrossfadeMath
import com.example.playback.PauseResumeGainRampMath
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onOpenUpdates: () -> Unit,
  onOpenRecap: () -> Unit,
  onOpenMusicScan: () -> Unit,
  onOpenAiCoverStudio: () -> Unit,
  onOpenSleepTimer: () -> Unit,
  onOpenEqualizer: () -> Unit,
  onToggleConcurrent: (Boolean) -> Unit,
  onAudioFocusPolicyChange: (AudioFocusPolicy) -> Unit = {},
  onOpenCrossfadeSettings: () -> Unit,
  onToggleCrossfade: (Boolean) -> Unit,
  onCrossfadeDurationMsChange: (Int) -> Unit,
  onCrossfadeCurveChange: (CrossfadeCurve) -> Unit = {},
  onToggleCrossfadeOnManualSkip: (Boolean) -> Unit = {},
  onToggleGapless: (Boolean) -> Unit,
  onTogglePauseResumeFade: (Boolean) -> Unit,
  onPauseRampDurationMsChange: (Int) -> Unit,
  onResumeRampDurationMsChange: (Int) -> Unit,
  onToggleShakeToSkip: (Boolean) -> Unit,
  onToggleDockGlow: (Boolean) -> Unit,
  onOpenVideoPlayer: () -> Unit,
  onScanVideo: () -> Unit,
  onOpenSkinTheme: () -> Unit,
  onCycleBlurIntensity: () -> Unit,
  onShareLibrary: () -> Unit,
  onOpenBackupRestore: () -> Unit,
  onTogglePauseDisconnect: (Boolean) -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onToggleLanguage: () -> Unit,
  onOpenFaq: () -> Unit,
  onOpenManifestInspector: () -> Unit,
  onSendFeedback: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = LocalMacAmpSkin.current.accent
  val isEn = state.settings.language == LanguageMode.EN
  val s = state.settings
  val hasUpdate = state.otaStatus?.hasUpdate == true
  val appCtx = androidx.compose.ui.platform.LocalContext.current
  var appLatest by remember { mutableStateOf<com.example.update.AppUpdater.Release?>(null) }
  var appChecked by remember { mutableStateOf(false) }
  val appScope = androidx.compose.runtime.rememberCoroutineScope()
  fun recheckApp() {
    appChecked = false
    appScope.launch { appLatest = runCatching { com.example.update.AppUpdater.latest() }.getOrNull(); appChecked = true }
  }
  LaunchedEffect(Unit) { recheckApp() }
  val appCurrent = com.example.update.AppUpdater.installedVersion(appCtx)
  val appHasNew = appLatest?.let { com.example.update.AppUpdater.newer(it.version, appCurrent) } == true

  Column(modifier = modifier.fillMaxSize()) {
    // '설정' 제목은 왼쪽, 만든 사람 표시는 화면 가운데(글씨 12sp × 1.4 × 1.2 = 20.2sp). 모두 같은 줄
    Box(modifier = Modifier.fillMaxWidth()) {
      SubScreenTopBar(
        title = "",
        onBack = onBack,
        onGoHome = onGoHome,
      )
      Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) {
        Text(
          text = if (isEn) "Settings" else "설정",
          style = MaterialTheme.typography.titleLarge,
          color = TextPrimary,
          modifier = Modifier.padding(start = 56.dp),
        )
      }
      Box(modifier = Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
        com.example.ui.components.CoupangProducedByText(
          fontSize = 20.2.sp,
          letterSpacing = 0.4.sp,
          textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          modifier = Modifier.testTag("settings_produced_by"),
        )
      }
    }

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 36.dp),
    ) {
      item {
        SettingsActionRow(
          icon = Icons.Rounded.Home,
          title = if (isEn) "Go to Home Screen" else "홈 화면으로 바로가기",
          subtitle = if (isEn) "Return to Home & Library" else "홈 · 음악 라이브러리 홈으로 이동",
          onClick = onGoHome,
          modifier = Modifier.testTag("settings_go_home_row"),
        )
      }
      // 업그레이드
      item { SectionLabel(if (isEn) "Upgrade & OTA" else "업그레이드") }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.RocketLaunch,
          title = if (isEn) "Version Update" else "버전 업데이트",
          subtitle =
            when {
              appHasNew -> "v$appCurrent → 새 버전 v${appLatest?.version} 있음"
              appChecked && appLatest != null -> "v$appCurrent · 최신 버전입니다"
              else -> "v$appCurrent"
            },
          badgeCount = if (hasUpdate || appHasNew) 1 else 0,
          onClick = onOpenUpdates,
          modifier = Modifier.testTag("settings_version_update"),
        )
      }

      // 음악
      item { SectionLabel(if (isEn) "Music" else "음악") }
      item {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable(onClick = onOpenRecap)
              .padding(horizontal = 18.dp, vertical = 14.dp)
              .testTag("settings_recap"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                  Brush.linearGradient(listOf(Color(0xFFFF6B6B), Color(0xFF9333EA))),
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
          }
          Spacer(Modifier.width(16.dp))
          Text(
            text = if (isEn) "My Music Recap" else "내 음악 리캡",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
        }
      }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.Radar,
          title = if (isEn) "Music Scan" else "음악 스캔",
          subtitle = if (isEn) "Scan device MP3s or Vault folders" else "기기 MP3 및 Vault 폴더 스캔",
          onClick = onOpenMusicScan,
          modifier = Modifier.testTag("settings_music_scan"),
        )
      }
      item {
        val missingCount = state.tracksMissingMetadata.size
        SettingsActionRow(
          icon = Icons.Rounded.AutoAwesome,
          title = if (isEn) "AI Album Art Studio" else "AI 앨범 커버 스튜디오",
          subtitle =
            if (missingCount > 0) {
              if (isEn) "$missingCount tracks missing artwork or metadata"
              else "커버/태그 누락 ${missingCount}곡 · 샘플 AI 생성"
            } else {
              if (isEn) "Generate covers from song title & artist tags"
              else "곡 제목·아티스트 기반 앨범 아트 생성"
            },
          badgeCount = missingCount.coerceAtMost(99),
          onClick = onOpenAiCoverStudio,
          modifier = Modifier.testTag("settings_ai_cover_studio"),
        )
      }
      item {
        val timerText =
          state.playback.sleepTimerRemainingSec?.let { sec ->
            if (isEn) "Active (${sec / 60}m ${sec % 60}s)" else "작동 중 (${sec / 60}분 ${sec % 60}초)"
          }
        SettingsActionRow(
          icon = Icons.Rounded.Timer,
          title = if (isEn) "Sleep Timer" else "수면 타이머",
          subtitle = timerText,
          onClick = onOpenSleepTimer,
          modifier = Modifier.testTag("settings_sleep_timer"),
        )
      }
      item {
        val eqPreset = state.eqPresets.firstOrNull { it.id == s.activeEqPresetId }
        val eqPresetName =
          when {
            eqPreset != null -> if (isEn) eqPreset.nameEn else eqPreset.nameKo
            s.activeEqPresetId == "custom" -> if (isEn) "Custom" else "맞춤"
            else -> s.activeEqPresetId.replaceFirstChar { it.uppercase() }
          }
        val bandsText = if (s.is10BandMode) (if (isEn) "10-Band" else "10밴드") else (if (isEn) "5-Band" else "5밴드")
        val eqSummary =
          if (s.eqEnabled) {
            if (isEn) "Active · $eqPresetName ($bandsText)" else "작동 중 · $eqPresetName ($bandsText)"
          } else {
            if (isEn) "Bypassed" else "비활성 (바이패스)"
          }
        SettingsActionRow(
          icon = Icons.Rounded.Tune,
          title = if (isEn) "Equalizer" else "이퀄라이저",
          subtitle = eqSummary,
          onClick = onOpenEqualizer,
          modifier = Modifier.testTag("settings_equalizer"),
        )
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.LibraryMusic,
          title = if (isEn) "Concurrent Playback" else "동시 재생",
          subtitle = if (isEn) "Allow playback while using other audio apps" else "다른 앱 사용 중에도 음악 재생 허용",
          checked = s.concurrentPlayback,
          onCheckedChange = onToggleConcurrent,
          switchModifier = Modifier.testTag("settings_concurrent_switch"),
        )
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(start = 58.dp, end = 18.dp, bottom = 10.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(Color.White.copy(alpha = 0.05f))
              .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val focusStateLabel =
            when (state.audioFocusStatus.state) {
              AudioFocusState.FOCUSED -> if (isEn) "Focused" else "포커스 활성"
              AudioFocusState.DUCKED -> if (isEn) "Ducked" else "볼륨 낮춤"
              AudioFocusState.PAUSED_TRANSIENT -> if (isEn) "Transient Pause" else "일시 중단"
              AudioFocusState.PAUSED_PERMANENT -> if (isEn) "Focus Lost" else "포커스 손실"
              AudioFocusState.CONCURRENT_MIX -> if (isEn) "Concurrent" else "동시 재생"
              AudioFocusState.IDLE -> if (isEn) "Idle" else "대기 중"
            }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isEn) "Media3 Audio Focus" else "Media3 오디오 포커스 정책",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
            )
            Box(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(accent.copy(alpha = 0.22f))
                  .padding(horizontal = 8.dp, vertical = 3.dp)
                  .testTag("settings_audio_focus_badge"),
            ) {
              Text(
                text = focusStateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            AudioFocusPolicy.entries.forEach { policy ->
              val selected = s.audioFocusPolicy == policy
              val shortLabel =
                when (policy) {
                  AudioFocusPolicy.PAUSE_AND_DUCK -> if (isEn) "Pause/Duck" else "정지·낮춤"
                  AudioFocusPolicy.PAUSE_ON_ALL -> if (isEn) "Pause All" else "모두 정지"
                  AudioFocusPolicy.CONCURRENT_MIX -> if (isEn) "Mix" else "동시 믹스"
                }
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                    .border(
                      width = 0.8.dp,
                      color = if (selected) accent else Color.White.copy(alpha = 0.12f),
                      shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { onAudioFocusPolicyChange(policy) }
                    .testTag("settings_focus_policy_${policy.name.lowercase()}"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = shortLabel,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) Color.White else TextSecondary,
                )
              }
            }
          }
          Text(
            text = if (isEn) s.audioFocusPolicy.descriptionEn else s.audioFocusPolicy.descriptionKo,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
        }
      }
      item {
        val curveShort = if (isEn) s.crossfadeCurve.labelEn else s.crossfadeCurve.labelKo
        SettingsToggleRow(
          icon = Icons.Rounded.GraphicEq,
          title = if (isEn) "Crossfade" else "크로스페이드",
          subtitle =
            if (isEn) "Overlap tracks with $curveShort ${s.crossfadeDurationMs}ms transition"
            else "$curveShort 곡선으로 ${s.crossfadeDurationMs}ms 동안 두 트랙이 부드럽게 겹쳐집니다",
          checked = s.crossfadeEnabled,
          onCheckedChange = onToggleCrossfade,
          switchModifier = Modifier.testTag("settings_crossfade_switch"),
        )
        SettingsActionRow(
          icon = Icons.Rounded.Tune,
          title = if (isEn) "Crossfade Duration Menu (ms)" else "크로스페이드 밀리초(ms) 상세 설정",
          subtitle =
            if (isEn) "Curve, manual skip & ms timing · Current: ${s.crossfadeDurationMs} ms ($curveShort)"
            else "곡선 · 수동 넘김 · ms 길이 설정 · 현재 ${s.crossfadeDurationMs} ms ($curveShort)",
          onClick = onOpenCrossfadeSettings,
          modifier = Modifier.testTag("settings_open_crossfade_menu"),
        )
        AnimatedVisibility(visible = s.crossfadeEnabled) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(start = 58.dp, end = 18.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isEn) "Crossfade Duration" else "크로스페이드 전환 길이",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
              Text(
                text = "${s.crossfadeDurationMs} ms",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = s.crossfadeDurationMs.toFloat(),
              onValueChange = { raw ->
                val ms = CrossfadeMath.clampDurationMs(raw.roundToInt())
                if (ms != s.crossfadeDurationMs) {
                  onCrossfadeDurationMsChange(ms)
                }
              },
              valueRange = CrossfadeMath.MIN_DURATION_MS.toFloat()..CrossfadeMath.MAX_DURATION_MS.toFloat(),
              colors =
                SliderDefaults.colors(
                  thumbColor = Color.White,
                  activeTrackColor = accent,
                  inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
              modifier = Modifier.fillMaxWidth().testTag("settings_crossfade_duration_slider"),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(500, 1500, 4000, 8000, 12000).forEach { presetMs ->
                val selected = s.crossfadeDurationMs == presetMs
                Box(
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .clip(CircleShape)
                      .background(if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                      .border(
                        width = 0.8.dp,
                        color = if (selected) accent else Color.White.copy(alpha = 0.12f),
                        shape = CircleShape,
                      )
                      .clickable { onCrossfadeDurationMsChange(presetMs) }
                      .testTag("crossfade_preset_${presetMs}ms"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "${presetMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color.White else TextSecondary,
                  )
                }
              }
            }
            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              CrossfadeCurve.entries.forEach { curve ->
                val selected = s.crossfadeCurve == curve
                Box(
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(if (selected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                      .border(
                        width = 0.8.dp,
                        color = if (selected) accent else Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                      )
                      .clickable { onCrossfadeCurveChange(curve) }
                      .testTag("settings_crossfade_curve_${curve.name.lowercase()}"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = if (isEn) curve.labelEn else curve.labelKo,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color.White else TextSecondary,
                  )
                }
              }
            }
            Spacer(Modifier.height(6.dp))
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { onToggleCrossfadeOnManualSkip(!s.crossfadeOnManualSkip) }
                  .padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isEn) "Crossfade on manual Next/Prev skip" else "다음/이전 수동 넘김 시 크로스페이드",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = s.crossfadeOnManualSkip,
                onCheckedChange = onToggleCrossfadeOnManualSkip,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = accent,
                    uncheckedThumbColor = Color(0xFFB0B7C3),
                    uncheckedTrackColor = Color(0xFF3E424B),
                  ),
                modifier = Modifier.testTag("settings_crossfade_manual_skip_switch"),
              )
            }
          }
        }
      }
      item {
        // 고음질 출력(24비트 이상 원음): 재생 서비스가 시작될 때 읽으므로 앱을 다시 켜면 적용
        val hrCtx = androidx.compose.ui.platform.LocalContext.current
        val hrPrefs = remember { hrCtx.getSharedPreferences("audio_quality", android.content.Context.MODE_PRIVATE) }
        var hiRes by remember { mutableStateOf(hrPrefs.getBoolean("hi_res", false)) }
        SettingsToggleRow(
          icon = Icons.Rounded.GraphicEq,
          title = if (isEn) "Hi-Res Output (24-bit+)" else "고음질 출력 (24비트 이상 원음)",
          subtitle =
            if (isEn) "FLAC/WAV/ALAC 24-bit·96kHz play without 16-bit reduction. Those songs use the phone's built-in EQ instead of the in-app one. Applies after restarting the app."
            else "24비트·96kHz FLAC·WAV·ALAC 를 16비트로 줄이지 않고 내보냅니다. 이 곡들은 앱 EQ 대신 폰 기본 EQ 로 같은 설정을 겁니다. 앱을 다시 켜면 적용됩니다.",
          checked = hiRes,
          onCheckedChange = {
            hiRes = it
            hrPrefs.edit().putBoolean("hi_res", it).apply()
          },
          switchModifier = Modifier.testTag("settings_hires_switch"),
        )
      }
      item {
        // 순수 음질 모드: 재생 서비스가 바로 반영한다
        val pCtx = androidx.compose.ui.platform.LocalContext.current
        val pPrefs = remember { pCtx.getSharedPreferences("audio_quality", android.content.Context.MODE_PRIVATE) }
        var pure by remember { mutableStateOf(pPrefs.getBoolean("pure", false)) }
        SettingsToggleRow(
          icon = Icons.Rounded.GraphicEq,
          title = if (isEn) "Pure Sound Mode" else "순수 음질 모드",
          subtitle =
            if (isEn) "Turns off EQ, bass boost, virtual surround and reverb, and plays the original sound as is."
            else "이퀄라이저·베이스 부스트·가상 서라운드·리버브를 모두 끄고 원음 그대로 재생합니다. 바로 적용됩니다.",
          checked = pure,
          onCheckedChange = {
            pure = it
            pPrefs.edit().putBoolean("pure", it).apply()
          },
          switchModifier = Modifier.testTag("settings_pure_switch"),
        )
      }
      item {
        // 끊김 방지: 배터리 최적화에서 제외
        val bCtx = androidx.compose.ui.platform.LocalContext.current
        val bOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        val pm = remember { bCtx.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager }
        var unrestricted by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(bCtx.packageName)) }
        androidx.compose.runtime.DisposableEffect(bOwner) {
          val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) unrestricted = pm.isIgnoringBatteryOptimizations(bCtx.packageName)
          }
          bOwner.lifecycle.addObserver(obs)
          onDispose { bOwner.lifecycle.removeObserver(obs) }
        }
        SettingsActionRow(
          icon = Icons.Rounded.BatteryChargingFull,
          title = if (isEn) "Keep Playing in Background" else "재생 끊김 방지",
          subtitle =
            if (unrestricted) (if (isEn) "Battery restriction is off · OK" else "배터리 제한 없음 · 정상")
            else (if (isEn) "Tap to exclude from battery optimization" else "눌러서 배터리 최적화에서 제외하면 화면을 꺼도 끊기지 않습니다"),
          badgeCount = if (unrestricted) 0 else 1,
          onClick = {
            val i =
              if (unrestricted) android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
              else android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + bCtx.packageName))
            runCatching { bCtx.startActivity(i) }
          },
          modifier = Modifier.testTag("settings_battery_row"),
        )
      }
      item {
        val gaplessSubtitle =
          when {
            s.gaplessEnabled && s.crossfadeEnabled ->
              if (isEn) "Active · ExoPlayer clipping + ${s.crossfadeDurationMs}ms crossfade"
              else "활성 · ExoPlayer 클리핑 및 ${s.crossfadeDurationMs}ms 크로스페이드"
            s.gaplessEnabled ->
              if (isEn) "Active · ExoPlayer silence clipping & 300ms seamless bridge"
              else "활성 · ExoPlayer 무음 클리핑 및 300ms 심리스 전환"
            else ->
              if (isEn) "Off · Standard unclipped track boundaries"
              else "끔 · 클리핑 없이 기본 트랙 간격으로 재생"
          }
        SettingsToggleRow(
          icon = Icons.Rounded.AllInclusive,
          title = if (isEn) "Gapless Playback" else "갭리스 재생",
          subtitle = gaplessSubtitle,
          checked = s.gaplessEnabled,
          onCheckedChange = onToggleGapless,
          switchModifier = Modifier.testTag("settings_gapless_switch"),
        )
        AnimatedVisibility(visible = s.gaplessEnabled) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(start = 58.dp, end = 18.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .border(0.8.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("settings_gapless_status_card"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text =
                  if (isEn) "ExoPlayer Clipping + Crossfade Bridge"
                  else "ExoPlayer 클리핑 + 크로스페이드 브리지",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (s.crossfadeEnabled) {
                    if (isEn) "Encoder padding clipped · ${s.crossfadeDurationMs}ms equal-power crossfade"
                    else "인코더 무음 구간 클리핑 · ${s.crossfadeDurationMs}ms 등전력 크로스페이드"
                  } else {
                    if (isEn) "Encoder padding clipped · skipSilence + 300ms overlap"
                    else "무음 구간 자동 클리핑 · skipSilence + 300ms 오버랩"
                  },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
            }
            Box(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(accent.copy(alpha = 0.22f))
                  .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = if (isEn) "ACTIVE" else "작동 중",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
      item {
        val fadeSubtitle =
          if (s.pauseResumeFadeEnabled) {
            if (isEn) {
              "Fade out ${s.pauseRampDurationMs}ms on pause · Fade in ${s.resumeRampDurationMs}ms on resume"
            } else {
              "일시정지 ${s.pauseRampDurationMs}ms 페이드아웃 · 재개 ${s.resumeRampDurationMs}ms 페이드인"
            }
          } else {
            if (isEn) "Off · Instant pause and resume cut" else "끔 · 즉시 일시정지 및 재생 전환"
          }
        SettingsToggleRow(
          icon = Icons.Rounded.GraphicEq,
          title = if (isEn) "Smooth Pause & Resume Fade" else "부드러운 일시정지 · 재개 페이드",
          subtitle = fadeSubtitle,
          checked = s.pauseResumeFadeEnabled,
          onCheckedChange = onTogglePauseResumeFade,
          switchModifier = Modifier.testTag("settings_pause_resume_fade_switch"),
        )
        AnimatedVisibility(visible = s.pauseResumeFadeEnabled) {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(start = 58.dp, end = 18.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.05f))
                .border(0.8.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isEn) "Pause Ramp-Down" else "일시정지 감쇠 시간",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
              Text(
                text = "${s.pauseRampDurationMs} ms",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = s.pauseRampDurationMs.toFloat(),
              onValueChange = { raw ->
                val ms = PauseResumeGainRampMath.clampDurationMs(raw.roundToInt())
                if (ms != s.pauseRampDurationMs) {
                  onPauseRampDurationMsChange(ms)
                }
              },
              valueRange =
                PauseResumeGainRampMath.MIN_DURATION_MS.toFloat()..
                  PauseResumeGainRampMath.MAX_DURATION_MS.toFloat(),
              colors =
                SliderDefaults.colors(
                  thumbColor = Color.White,
                  activeTrackColor = accent,
                  inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
              modifier = Modifier.fillMaxWidth().testTag("settings_pause_ramp_slider"),
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isEn) "Resume Ramp-Up" else "재생 재개 상승 시간",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
              Text(
                text = "${s.resumeRampDurationMs} ms",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = s.resumeRampDurationMs.toFloat(),
              onValueChange = { raw ->
                val ms = PauseResumeGainRampMath.clampDurationMs(raw.roundToInt())
                if (ms != s.resumeRampDurationMs) {
                  onResumeRampDurationMsChange(ms)
                }
              },
              valueRange =
                PauseResumeGainRampMath.MIN_DURATION_MS.toFloat()..
                  PauseResumeGainRampMath.MAX_DURATION_MS.toFloat(),
              colors =
                SliderDefaults.colors(
                  thumbColor = Color.White,
                  activeTrackColor = accent,
                  inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
              modifier = Modifier.fillMaxWidth().testTag("settings_resume_ramp_slider"),
            )
          }
        }
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.Vibration,
          title = if (isEn) "Shake to Skip" else "흔들어서 다음 곡",
          subtitle =
            if (isEn) "Shake once = next track, twice = previous. Screen on only (also outside the app while playing)"
            else "한 번 흔들면 다음 곡, 두 번 흔들면 이전 곡. 화면이 켜져 있을 때만 작동합니다(재생 중이면 다른 앱 화면에서도)",
          checked = s.shakeToSkipEnabled,
          onCheckedChange = onToggleShakeToSkip,
          switchModifier = Modifier.testTag("settings_shake_to_skip_switch"),
        )
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.Widgets,
          title = if (isEn) "Dock & Widget Glow" else "위젯 · 독 스타일",
          subtitle = if (isEn) "macOS translucent squircle dock glow" else "하단 스쿼클 미니 독 글로우 효과 활성화",
          checked = s.dockFloatingGlow,
          onCheckedChange = onToggleDockGlow,
        )
      }

      // 동영상
      item { SectionLabel(if (isEn) "Video" else "동영상") }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.PlayCircleOutline,
          title = if (isEn) "Video Player" else "비디오 플레이어",
          subtitle = if (isEn) "${state.videos.size} clips" else "${state.videos.size}개 미디어",
          onClick = onOpenVideoPlayer,
          modifier = Modifier.testTag("settings_video_player"),
        )
      }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.VideoLibrary,
          title = if (isEn) "Video Scan" else "비디오 스캔",
          subtitle = if (isEn) "Zero-permission Photo Picker" else "기기 내 뮤직비디오 선택",
          onClick = onScanVideo,
          modifier = Modifier.testTag("settings_video_scan"),
        )
      }

      // 일반
      item { SectionLabel(if (isEn) "General" else "일반") }
      item {
        val blurLabel = if (isEn) s.glassBlurIntensity.labelEn else s.glassBlurIntensity.labelKo
        val skinLabel = if (isEn) state.activeSkin.nameEn else state.activeSkin.nameKo
        SettingsActionRow(
          icon = Icons.Rounded.Checkroom,
          title = if (isEn) "Skin Theme & Palettes" else "스킨 테마 · 팔레트",
          subtitle = "$skinLabel · $blurLabel",
          onClick = onOpenSkinTheme,
          modifier = Modifier.testTag("settings_skin_theme"),
        )
      }
      item {
        val blurLabel = if (isEn) s.glassBlurIntensity.labelEn else s.glassBlurIntensity.labelKo
        SettingsActionRow(
          icon = Icons.Rounded.BlurOn,
          title = if (isEn) "Glass Blur Intensity" else "글래스 블러 강도",
          subtitle = "$blurLabel (${s.glassBlurIntensity.blurRadiusDp.toInt()}dp) — ${if (isEn) "Tap to cycle" else "탭하여 강도 전환"}",
          onClick = onCycleBlurIntensity,
          modifier = Modifier.testTag("settings_blur_intensity_toggle"),
        )
      }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.SendToMobile,
          title = if (isEn) "Transfer Music" else "음악 전송",
          subtitle = if (isEn) "Share songs and playlists to another device" else "노래와 재생목록을 다른 기기로 전송하세요",
          onClick = onShareLibrary,
        )
      }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.Backup,
          title = if (isEn) "Backup & Restore" else "데이터 백업과 복원",
          subtitle = if (isEn) "Last backup: ${s.lastBackupTimestamp}" else "마지막 백업: ${s.lastBackupTimestamp}",
          onClick = onOpenBackupRestore,
          modifier = Modifier.testTag("settings_backup_restore"),
        )
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.HeadsetOff,
          title = if (isEn) "Pause on Disconnect" else "분리시 일시 중지",
          subtitle = if (isEn) "Pause playback when headphones unplug" else "헤드폰이 분리되면 재생을 일시 중지합니다",
          checked = s.pauseOnDisconnect,
          onCheckedChange = onTogglePauseDisconnect,
        )
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.NotificationsNone,
          title = if (isEn) "Notifications" else "알림",
          subtitle = if (isEn) "Receive latest bundle update alerts" else "최신 업데이트 알림 받기",
          checked = s.notificationsEnabled,
          onCheckedChange = onToggleNotifications,
        )
      }
      item {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable(onClick = onToggleLanguage)
              .padding(horizontal = 18.dp, vertical = 14.dp)
              .testTag("settings_language"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Rounded.Language, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
          Spacer(Modifier.width(16.dp))
          Text(
            text = if (isEn) "Language" else "언어",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = s.language.displayName,
            style = MaterialTheme.typography.bodyMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold,
          )
          Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = accent)
        }
      }

      // 도움말
      item { SectionLabel(if (isEn) "Help & Build Info" else "도움말") }
      item {
        SettingsActionRow(
          icon = Icons.AutoMirrored.Rounded.HelpOutline,
          title = "FAQ",
          onClick = onOpenFaq,
        )
      }
      item {
        SettingsActionRow(
          icon = Icons.Rounded.Feedback,
          title = if (isEn) "Feedback" else "피드백",
          onClick = onSendFeedback,
        )
      }
    }
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = TextSecondary,
    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 6.dp),
  )
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String? = null,
  badgeCount: Int = 0,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = LocalMacAmpSkin.current.accent
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
    Spacer(Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
      }
    }
    if (badgeCount > 0) {
      Box(
        modifier = Modifier.size(22.dp).clip(CircleShape).background(accent),
        contentAlignment = Alignment.Center,
      ) {
        Text(badgeCount.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun SettingsToggleRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  switchModifier: Modifier = Modifier,
) {
  val accent = LocalMacAmpSkin.current.accent
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 18.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
    Spacer(Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
      Spacer(Modifier.height(2.dp))
      Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      colors =
        SwitchDefaults.colors(
          checkedThumbColor = Color.White,
          checkedTrackColor = accent,
          uncheckedThumbColor = Color(0xFFB0B7C3),
          uncheckedTrackColor = Color(0xFF3E424B),
        ),
      modifier = switchModifier,
    )
  }
}
