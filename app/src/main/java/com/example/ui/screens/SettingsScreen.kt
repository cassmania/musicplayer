package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Backup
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
import com.example.model.LanguageMode
import com.example.playback.CrossfadeMath
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.EqCrimson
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
  onOpenSleepTimer: () -> Unit,
  onOpenEqualizer: () -> Unit,
  onToggleConcurrent: (Boolean) -> Unit,
  onToggleCrossfade: (Boolean) -> Unit,
  onCrossfadeDurationChange: (Int) -> Unit,
  onToggleGapless: (Boolean) -> Unit,
  onToggleDockGlow: (Boolean) -> Unit,
  onOpenVideoPlayer: () -> Unit,
  onScanVideo: () -> Unit,
  onOpenSkinTheme: () -> Unit,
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
  val isEn = state.settings.language == LanguageMode.EN
  val s = state.settings
  val hasUpdate = state.otaStatus?.hasUpdate == true

  Column(modifier = modifier.fillMaxSize()) {
    SubScreenTopBar(
      title = if (isEn) "Settings" else "설정",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(bottom = 36.dp),
    ) {
      item {
        SettingsActionRow(
          icon = Icons.Rounded.Home,
          title = if (isEn) "Go to Home Screen" else "홈 화면으로 바로가기",
          subtitle = if (isEn) "Return to For You & Library" else "나를 위한 · 음악 라이브러리 홈으로 이동",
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
          subtitle = "Obsidian OTA · v${s.installedBundleVersion}",
          badgeCount = if (hasUpdate) 1 else 0,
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
        SettingsActionRow(
          icon = Icons.Rounded.Tune,
          title = if (isEn) "Equalizer" else "이퀄라이저",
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
        )
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.GraphicEq,
          title = if (isEn) "Crossfade" else "크로스페이드",
          subtitle =
            if (isEn) "Overlap tracks with an equal-power ${s.crossfadeDurationSec}s transition"
            else "현재 곡이 서서히 사라지며 다음 곡과 ${s.crossfadeDurationSec}초간 자연스럽게 겹쳐집니다",
          checked = s.crossfadeEnabled,
          onCheckedChange = onToggleCrossfade,
          switchModifier = Modifier.testTag("settings_crossfade_switch"),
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
                text = "${s.crossfadeDurationSec}s",
                style = MaterialTheme.typography.labelLarge,
                color = EqCrimson,
                fontWeight = FontWeight.Bold,
              )
            }
            Slider(
              value = s.crossfadeDurationSec.toFloat(),
              onValueChange = { raw ->
                val sec =
                  raw.roundToInt().coerceIn(
                    CrossfadeMath.MIN_DURATION_SEC,
                    CrossfadeMath.MAX_DURATION_SEC,
                  )
                if (sec != s.crossfadeDurationSec) {
                  onCrossfadeDurationChange(sec)
                }
              },
              valueRange = CrossfadeMath.MIN_DURATION_SEC.toFloat()..CrossfadeMath.MAX_DURATION_SEC.toFloat(),
              steps = CrossfadeMath.MAX_DURATION_SEC - CrossfadeMath.MIN_DURATION_SEC - 1,
              colors =
                SliderDefaults.colors(
                  thumbColor = Color.White,
                  activeTrackColor = EqCrimson,
                  inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
              modifier = Modifier.fillMaxWidth().testTag("settings_crossfade_duration_slider"),
            )
          }
        }
      }
      item {
        SettingsToggleRow(
          icon = Icons.Rounded.AllInclusive,
          title = if (isEn) "Gapless Playback" else "갭리스 재생",
          subtitle =
            if (isEn) "Play consecutive tracks without silence"
            else "연속된 곡이 끊김 없이 재생됩니다. 일부 기기에서 재생 문제가 발생할 수 있음",
          checked = s.gaplessEnabled,
          onCheckedChange = onToggleGapless,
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
        SettingsActionRow(
          icon = Icons.Rounded.Checkroom,
          title = if (isEn) "Skin Theme" else "스킨 테마",
          subtitle = if (isEn) state.activeSkin.nameEn else state.activeSkin.nameKo,
          onClick = onOpenSkinTheme,
          modifier = Modifier.testTag("settings_skin_theme"),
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
          Icon(Icons.Rounded.Language, contentDescription = null, tint = EqCrimson, modifier = Modifier.size(24.dp))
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
            color = EqCrimson,
            fontWeight = FontWeight.SemiBold,
          )
          Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = EqCrimson)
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
          icon = Icons.Rounded.Code,
          title = if (isEn) "Obsidian Manifest & Rust Core" else "매니페스트 & Rust 빌드 정보",
          subtitle = state.rustEngineBanner,
          onClick = onOpenManifestInspector,
          modifier = Modifier.testTag("settings_manifest_inspector"),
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
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = EqCrimson, modifier = Modifier.size(24.dp))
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
        modifier = Modifier.size(22.dp).clip(CircleShape).background(EqCrimson),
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
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 18.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = EqCrimson, modifier = Modifier.size(24.dp))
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
          checkedTrackColor = EqCrimson,
          uncheckedThumbColor = Color(0xFFB0B7C3),
          uncheckedTrackColor = Color(0xFF3E424B),
        ),
      modifier = switchModifier,
    )
  }
}
