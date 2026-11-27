package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.LanguageMode
import com.example.model.RepeatMode
import com.example.ui.components.MacTrafficLights
import com.example.ui.components.MiniSpectrumBars
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState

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
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = state.settings.language == LanguageMode.EN
  val pb = state.playback
  val track = pb.currentTrack

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(skin.topGradient, skin.bottomGradient, Color(0xFF06070A)),
          ),
        )
        .navigationBarsPadding()
        .padding(horizontal = 20.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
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
          Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "닫기", tint = TextPrimary, modifier = Modifier.size(28.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          MacTrafficLights()
          Spacer(Modifier.height(4.dp))
          Text(
            text = if (isEn) "NOW PLAYING" else "현재 재생 중",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
          )
        }
        Row {
          IconButton(
            onClick = onGoHome,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("now_playing_home"),
          ) {
            Icon(Icons.Rounded.Home, contentDescription = "홈", tint = TextPrimary)
          }
          IconButton(onClick = onShareTrack, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Rounded.Share, contentDescription = "공유", tint = TextPrimary)
          }
        }
      }

      Spacer(Modifier.weight(0.5f))

      // Hero Squircle Album Art
      Box(
        modifier =
          Modifier
            .shadow(28.dp, RoundedCornerShape(34.dp))
            .clip(RoundedCornerShape(34.dp)),
      ) {
        SquircleArtwork(track = track, size = 276.dp, cornerRadius = 34.dp)
      }

      Spacer(Modifier.height(24.dp))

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
              text = "${track?.artist ?: "MacAmp"} · ${track?.album ?: "macOS Studio"}",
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
              contentDescription = "즐겨찾기",
              tint = if (track.isFavorite) Color(0xFFFF4D6D) else TextPrimary,
            )
          }
        }
      }

      Spacer(Modifier.height(16.dp))

      // Scrubbable Seekbar
      val duration = pb.durationMs.coerceAtLeast(1L)
      val progress = (pb.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
      Slider(
        value = progress,
        onValueChange = { ratio -> onSeek((ratio * duration).toLong()) },
        colors =
          SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = skin.accent,
            inactiveTrackColor = Color.White.copy(alpha = 0.2f),
          ),
        modifier = Modifier.fillMaxWidth().testTag("now_playing_seekbar"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(formatDuration(pb.positionMs), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
      }

      Spacer(Modifier.height(18.dp))

      // Transport Controls
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(onClick = onToggleShuffle, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(
            Icons.Rounded.Shuffle,
            contentDescription = "셔플",
            tint = if (pb.shuffleEnabled) skin.accent else TextSecondary,
          )
        }
        IconButton(onClick = onPrev, modifier = Modifier.size(56.dp)) {
          Icon(Icons.Rounded.SkipPrevious, contentDescription = "이전 곡", tint = TextPrimary, modifier = Modifier.size(36.dp))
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
          Icon(Icons.Rounded.SkipNext, contentDescription = "다음 곡", tint = TextPrimary, modifier = Modifier.size(36.dp))
        }
        IconButton(onClick = onCycleRepeat, modifier = Modifier.minimumInteractiveComponentSize()) {
          Icon(
            imageVector = if (pb.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            contentDescription = "반복",
            tint = if (pb.repeatMode != RepeatMode.OFF) skin.accent else TextSecondary,
          )
        }
      }

      Spacer(Modifier.weight(0.6f))

      // Bottom Frosted Dock Actions (EQ, Sleep Timer, Rust Engine Pill)
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier =
            Modifier
              .clip(CircleShape)
              .clickable(onClick = onOpenEqualizer)
              .padding(horizontal = 10.dp, vertical = 6.dp)
              .testTag("now_playing_eq_button"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Rounded.Tune, contentDescription = null, tint = skin.accent, modifier = Modifier.size(18.dp))
          Text(
            text = if (isEn) "EQ" else "이퀄라이저",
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
            text =
              if (isEn) "Queue (${pb.upcomingEntries.size})"
              else "대기열 (${pb.upcomingEntries.size})",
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
          horizontalArrangement = Arrangement.spacedBy(6.dp),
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
