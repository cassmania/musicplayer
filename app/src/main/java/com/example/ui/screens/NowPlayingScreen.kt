package com.example.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.LanguageMode
import com.example.model.LyricsState
import com.example.model.RepeatMode
import com.example.model.VisualizerDisplayMode
import com.example.playback.GainRampPhase
import com.example.playback.VisualizerFrame
import com.example.playback.VisualizerTelemetry
import com.example.ui.components.AudioStatsHudPill
import com.example.ui.components.AudioStatsOverlay
import com.example.ui.components.BlurredArtworkBackdrop
import com.example.ui.components.MacTrafficLights
import com.example.ui.components.MiniSpectrumBars
import com.example.ui.components.PlaybackProgressSlider
import com.example.ui.components.RealtimeMedia3VisualizerPanel
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SyncedLyricsHeadlinePill
import com.example.ui.components.SyncedLyricsOverlay
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import kotlinx.coroutines.flow.StateFlow

@Composable
fun NowPlayingScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onPrev: () -> Unit,
  onSeek: (Long) -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onOpenEqualizer: () -> Unit,
  onOpenQueue: () -> Unit,
  onOpenSleepTimer: () -> Unit,
  onShareTrack: () -> Unit,
  lyricsState: LyricsState = state.lyricsState,
  onRefreshLyrics: (String?, String?) -> Unit = { _, _ -> },
  onSaveLyrics: (String) -> Unit = {},
  onLoadLrcFile: () -> Unit = {},
  onOpenAiCoverStudio: (String?) -> Unit = {},
  visualizerFrameFlow: StateFlow<VisualizerFrame> = VisualizerTelemetry.frame,
  visualizerMode: VisualizerDisplayMode = state.settings.visualizerMode,
  onSelectVisualizerMode: (VisualizerDisplayMode) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = state.settings.language == LanguageMode.EN
  val pb = state.playback
  val track = pb.currentTrack
  var showLyricsOverlay by rememberSaveable { mutableStateOf(false) }
  var showAudioStatsOverlay by rememberSaveable { mutableStateOf(false) }

  BackHandler(enabled = showLyricsOverlay || showAudioStatsOverlay) {
    showLyricsOverlay = false
    showAudioStatsOverlay = false
  }

  BlurredArtworkBackdrop(
    track = track,
    isPlaying = pb.isPlaying,
    modifier = modifier.fillMaxSize(),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // macOS Window Title Bar
      Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("now_playing_close"),
        ) {
          Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = if (isEn) "Close" else "닫기", tint = TextPrimary, modifier = Modifier.size(28.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          MacTrafficLights()
          Spacer(Modifier.height(4.dp))
          val rampPhase = state.gainRampStatus.phase
          val gainPct = (state.gainRampStatus.currentGain * 100).toInt().coerceIn(0, 100)
          val headerLabel =
            when {
              rampPhase == GainRampPhase.RAMPING_DOWN ->
                if (isEn) "FADING OUT · $gainPct%" else "부드럽게 정지 · $gainPct%"
              rampPhase == GainRampPhase.RAMPING_UP ->
                if (isEn) "RAMPING UP · $gainPct%" else "부드럽게 재생 · $gainPct%"
              showLyricsOverlay -> if (isEn) "SYNCED LYRICS" else "싱크 가사"
              else -> if (isEn) "NOW PLAYING" else "현재 재생 중"
            }
          Text(
            text = headerLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (showLyricsOverlay || rampPhase != GainRampPhase.IDLE) skin.accent else TextSecondary,
            fontWeight = if (showLyricsOverlay || rampPhase != GainRampPhase.IDLE) FontWeight.Bold else FontWeight.Medium,
          )
        }
        Row {
          IconToggleButton(
            checked = showLyricsOverlay,
            onCheckedChange = { checked ->
              showLyricsOverlay = checked
              if (checked) showAudioStatsOverlay = false
            },
            colors =
              IconButtonDefaults.iconToggleButtonColors(
                containerColor = Color.Transparent,
                contentColor = TextPrimary,
                checkedContainerColor = skin.accent.copy(alpha = 0.24f),
                checkedContentColor = skin.accent,
              ),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("now_playing_lyrics_toggle"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Lyrics,
              contentDescription = if (isEn) "Toggle synced lyrics overlay" else "싱크 가사 오버레이 전환",
            )
          }
          IconButton(
            onClick = onGoHome,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("now_playing_home"),
          ) {
            Icon(Icons.Rounded.Home, contentDescription = if (isEn) "Home" else "홈", tint = TextPrimary)
          }
          IconButton(onClick = onShareTrack, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Share, contentDescription = if (isEn) "Share" else "공유", tint = TextPrimary)
          }
        }
      }

      // Hero Stage: Artwork + Smooth Synced LRC Lyric Overlay
      BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().weight(1f),
        contentAlignment = Alignment.Center,
      ) {
        val adaptiveArtworkSize = minOf(244.dp, (maxHeight - 12.dp).coerceAtLeast(136.dp))
        Box(contentAlignment = Alignment.BottomCenter) {
          Box(
            modifier =
              Modifier
                .shadow(28.dp, RoundedCornerShape(34.dp))
                .clip(RoundedCornerShape(34.dp))
                .clickable { showLyricsOverlay = true },
          ) {
            SquircleArtwork(track = track, size = adaptiveArtworkSize, cornerRadius = 34.dp)
          }

          if (!showLyricsOverlay && !showAudioStatsOverlay && track != null) {
            AudioStatsHudPill(
              stats = state.audioStreamStats,
              isPlaying = pb.isPlaying,
              isExpanded = showAudioStatsOverlay,
              onClick = {
                showLyricsOverlay = false
                showAudioStatsOverlay = true
              },
              modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            )
            Row(
              modifier =
                Modifier
                  .align(Alignment.TopEnd)
                  .padding(10.dp)
                  .minimumInteractiveComponentSize()
                  .clip(CircleShape)
                  .background(Color.Black.copy(alpha = 0.62f))
                  .border(0.8.dp, skin.accent.copy(alpha = 0.65f), CircleShape)
                  .clickable { onOpenAiCoverStudio(track.id) }
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("now_playing_ai_art_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = if (isEn) "AI Album Art Studio" else "AI 앨범 커버 스튜디오",
                tint = skin.accent,
                modifier = Modifier.size(15.dp),
              )
              Text(
                text =
                  when {
                    track.isAiGeneratedArt -> if (isEn) "Sample AI" else "AI 샘플"
                    track.artworkUri.isNullOrBlank() -> if (isEn) "AI Cover" else "AI 커버"
                    else -> if (isEn) "AI Art" else "AI 아트"
                  },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
              )
            }
          }

          if (!showLyricsOverlay && !showAudioStatsOverlay) {
            SyncedLyricsHeadlinePill(
              lyricsState = lyricsState,
              positionMs = pb.positionMs,
              isEn = isEn,
              onClick = {
                showAudioStatsOverlay = false
                showLyricsOverlay = true
              },
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            )
          }
        }

        SyncedLyricsOverlay(
          visible = showLyricsOverlay,
          track = track,
          lyricsState = lyricsState,
          positionMs = pb.positionMs,
          isEn = isEn,
          onSeek = onSeek,
          onRefreshLyrics = onRefreshLyrics,
          onSaveLyrics = onSaveLyrics,
          onLoadLrcFile = onLoadLrcFile,
          onDismiss = { showLyricsOverlay = false },
          modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
        )

        AudioStatsOverlay(
          visible = showAudioStatsOverlay,
          stats =
            if (showAudioStatsOverlay) com.example.playback.AudioStreamStatsTelemetry.status.collectAsStateWithLifecycle().value
            else state.audioStreamStats,
          audioFxStatus = state.audioFxStatus,
          isPlaying = pb.isPlaying,
          isEn = isEn,
          onDismiss = { showAudioStatsOverlay = false },
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
      }

      Spacer(Modifier.height(10.dp))

      // Track Title, Artist & Favorite
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = track?.title ?: (if (isEn) "No Track Selected" else "선택된 트랙 없음"),
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(4.dp))
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pb.isPlaying) MiniSpectrumBars(color = skin.accent)
            Text(
              text =
                if (track != null) "${track.artist} · ${track.album}"
                else if (isEn) "Coupang Music Player · Studio"
                else "쿠팡 뮤직 플레이어 · 스튜디오",
              style = MaterialTheme.typography.bodyLarge,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (track != null) {
          IconButton(
            onClick = { onToggleFavorite(track.id) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("now_playing_favorite"),
          ) {
            Icon(
              imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
              contentDescription = if (isEn) "Favorite" else "즐겨찾기",
              tint = if (track.isFavorite) Color(0xFFFF4D6D) else TextPrimary,
            )
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      com.example.ui.components.LiveVisualizerPanel(
        frameFlow = visualizerFrameFlow,
        mode = visualizerMode,
        isPlaying = pb.isPlaying,
        isEn = isEn,
        onSelectMode = onSelectVisualizerMode,
        compact = false,
      )

      Spacer(Modifier.height(10.dp))

      // Scrubbable Seekbar with granular haptic markers
      val duration = pb.durationMs.coerceAtLeast(1L)
      var previewRatio by remember { mutableStateOf<Float?>(null) }
      val displayedPosMs = previewRatio?.let { (it * duration).toLong() } ?: pb.positionMs
      PlaybackProgressSlider(
        positionMs = pb.positionMs,
        durationMs = duration,
        accentColor = skin.accent,
        compact = false,
        bufferedPositionMs = pb.bufferedPositionMs,
        isEn = isEn,
        onPreviewRatioChange = { previewRatio = it },
        onSeek = onSeek,
        modifier = Modifier.fillMaxWidth().testTag("now_playing_seekbar"),
      )
      // 재생 시간 · 남은 시간 · 전체 시간
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = (if (isEn) "Elapsed " else "재생 ") + formatDuration(displayedPosMs),
          style = MaterialTheme.typography.labelMedium,
          color = if (previewRatio != null) skin.accent else TextSecondary,
          fontWeight = if (previewRatio != null) FontWeight.Bold else FontWeight.Medium,
        )
        Text(
          text = (if (isEn) "Left -" else "남은 -") + formatDuration((duration - displayedPosMs).coerceAtLeast(0L)),
          style = MaterialTheme.typography.labelMedium,
          color = skin.accent,
          fontWeight = FontWeight.SemiBold,
        )
        Text((if (isEn) "Total " else "전체 ") + formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
      }
      // 재생 구간 이동: 10초 뒤로·앞으로, 시간 입력해 이동
      var showSeekDialog by remember { mutableStateOf(false) }
      Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(
          (if (isEn) "−10s" else "10초 뒤로") to { onSeek((pb.positionMs - 10_000L).coerceAtLeast(0L)) },
          (if (isEn) "Go to time" else "시간 입력 이동") to { showSeekDialog = true },
          (if (isEn) "+10s" else "10초 앞으로") to { onSeek((pb.positionMs + 10_000L).coerceAtMost(duration - 500L).coerceAtLeast(0L)) },
        ).forEach { (label, action) ->
          Box(
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .background(skin.glassSurface)
                .border(0.8.dp, skin.glassBorder, CircleShape)
                .clickable(onClick = action)
                .testTag("now_playing_seek_" + label),
            contentAlignment = Alignment.Center,
          ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1)
          }
        }
      }
      if (showSeekDialog) {
        var input by remember { mutableStateOf(formatDuration(pb.positionMs)) }
        val target = parseClock(input)
        androidx.compose.material3.AlertDialog(
          onDismissRequest = { showSeekDialog = false },
          title = { Text(if (isEn) "Go to time" else "재생 구간 이동") },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text((if (isEn) "Total " else "전체 길이 ") + formatDuration(duration), color = TextSecondary)
              androidx.compose.material3.OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(8) },
                label = { Text(if (isEn) "Time (m:ss)" else "시간 (분:초, 예: 1:30)") },
                singleLine = true,
                isError = target == null || target > duration,
              )
            }
          },
          confirmButton = {
            androidx.compose.material3.TextButton(
              enabled = target != null && target <= duration,
              onClick = {
                target?.let(onSeek)
                showSeekDialog = false
              },
            ) { Text(if (isEn) "Go" else "이동") }
          },
          dismissButton = { androidx.compose.material3.TextButton(onClick = { showSeekDialog = false }) { Text(if (isEn) "Cancel" else "취소") } },
        )
      }

      Spacer(Modifier.height(16.dp))

      // Transport Controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconToggleButton(
          checked = pb.shuffleEnabled,
          onCheckedChange = { onToggleShuffle() },
          colors =
            IconButtonDefaults.iconToggleButtonColors(
              containerColor = Color.Transparent,
              contentColor = TextSecondary,
              checkedContainerColor = skin.accent.copy(alpha = 0.22f),
              checkedContentColor = skin.accent,
            ),
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .testTag("now_playing_shuffle_button"),
        ) {
          Icon(
            Icons.Rounded.Shuffle,
            contentDescription = if (isEn) "Shuffle" else "셔플",
          )
        }
        com.example.ui.components.ControlLabel(
          text = if (isEn) (if (pb.shuffleEnabled) "Shuffle on" else "Shuffle off") else (if (pb.shuffleEnabled) "셔플 켬" else "셔플 끔"),
          active = pb.shuffleEnabled,
          accent = skin.accent,
        )
        }
        IconButton(onClick = onPrev, modifier = Modifier.size(56.dp)) {
          Icon(Icons.Rounded.SkipPrevious, contentDescription = if (isEn) "Previous" else "이전 곡", tint = TextPrimary, modifier = Modifier.size(36.dp))
        }
        Box(
          modifier =
            Modifier
              .size(74.dp)
              .clip(CircleShape)
              .background(Color.White)
              .clickable(onClick = onPlayPause)
              .testTag("now_playing_play_pause"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (pb.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (pb.isPlaying) "일시 정지" else "재생",
            tint = Color(0xFF0B0D13),
            modifier = Modifier.size(38.dp),
          )
        }
        IconButton(onClick = onNext, modifier = Modifier.size(56.dp)) {
          Icon(Icons.Rounded.SkipNext, contentDescription = if (isEn) "Next" else "다음 곡", tint = TextPrimary, modifier = Modifier.size(36.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onCycleRepeat, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(
            imageVector = if (pb.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = com.example.ui.components.repeatLabel(pb.repeatMode, isEn),
            tint = if (pb.repeatMode != RepeatMode.OFF) skin.accent else TextSecondary,
          )
        }
        com.example.ui.components.ControlLabel(
          text = com.example.ui.components.repeatLabel(pb.repeatMode, isEn),
          active = pb.repeatMode != RepeatMode.OFF,
          accent = skin.accent,
        )
        }
      }

      Spacer(Modifier.height(16.dp))

      // Bottom Frosted Dock Actions (Lyrics, EQ, Queue, Sleep Timer)
      val lyricsPillBg by animateColorAsState(
        targetValue = if (showLyricsOverlay) skin.accent.copy(alpha = 0.24f) else Color.Transparent,
        label = "dock_lyrics_bg",
      )
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(SquircleShapeLarge)
            .background(skin.glassSurface)
            .border(0.8.dp, skin.glassBorder, SquircleShapeLarge)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(lyricsPillBg)
              .clickable { showLyricsOverlay = !showLyricsOverlay }
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("now_playing_dock_lyrics_button"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(Icons.Rounded.Lyrics, contentDescription = null, tint = skin.accent, modifier = Modifier.size(18.dp))
          Text(
            text = if (isEn) "Lyrics" else "가사",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
          )
        }

        Row(
          modifier =
            Modifier
              .clip(CircleShape)
              .clickable(onClick = onOpenEqualizer)
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("now_playing_eq_button"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(Icons.Rounded.Tune, contentDescription = null, tint = skin.accent, modifier = Modifier.size(18.dp))
          Text(
            text = if (isEn) "EQ" else "이퀄",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
          )
        }

        Row(
          modifier =
            Modifier
              .clip(CircleShape)
              .clickable(onClick = onOpenQueue)
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("now_playing_queue_button"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = if (isEn) "Playback queue" else "재생 대기열",
            tint = skin.accent,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = "${pb.upcomingEntries.size}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
          )
        }

        Row(
          modifier =
            Modifier
              .clip(CircleShape)
              .clickable(onClick = onOpenSleepTimer)
              .padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(Icons.Rounded.Timer, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
          Text(
            text = pb.sleepTimerRemainingSec?.let { "${it / 60}m" } ?: if (isEn) "Timer" else "타이머",
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
          )
        }
      }
    }
  }
}

/** "1:30" 또는 "90" 또는 "1:02:03" → 밀리초. 잘못된 형식이면 null. */
internal fun parseClock(s: String): Long? {
  val parts = s.trim().split(":").map { it.trim().toLongOrNull() ?: return null }
  if (parts.isEmpty() || parts.size > 3 || parts.any { it < 0 }) return null
  if (parts.size > 1 && parts.drop(1).any { it >= 60 }) return null
  return parts.fold(0L) { acc, v -> acc * 60 + v } * 1000L
}