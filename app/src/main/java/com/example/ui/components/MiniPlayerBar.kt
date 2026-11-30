package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LanguageMode
import com.example.model.RepeatMode
import com.example.playback.CrossfadeStatus
import com.example.playback.GainRampPhase
import com.example.playback.GainRampStatus
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.PlaybackUiState

/**
 * Persistent bottom Mini Player bar shown while browsing the library and secondary screens.
 * Displays active track artwork & metadata with animated transitions, swipe-to-skip gestures,
 * tactile scrub bar, and play/pause/skip/shuffle/repeat/queue controls.
 */
@Composable
fun MiniPlayerBar(
  playback: PlaybackUiState,
  crossfadeStatus: CrossfadeStatus,
  gainRampStatus: GainRampStatus = GainRampStatus(),
  language: LanguageMode,
  onToggleExpand: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onNextClick: () -> Unit,
  onPrevClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onOpenQueue: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = language == LanguageMode.EN
  val track = playback.currentTrack
  val duration = playback.durationMs.coerceAtLeast(1L)
  val view = LocalView.current
  val hapticFeedback = LocalHapticFeedback.current

  var previewRatio by remember { mutableStateOf<Float?>(null) }
  var cumulativeSwipePx by remember { mutableFloatStateOf(0f) }
  val swipeVisualOffset by
    animateFloatAsState(
      targetValue = (cumulativeSwipePx * 0.35f).coerceIn(-42f, 42f),
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "mini_player_swipe_offset",
    )
  val displayedPosMs = previewRatio?.let { (it * duration).toLong() } ?: playback.positionMs

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .widthIn(max = 720.dp)
        .background(
          Brush.verticalGradient(
            listOf(
              skin.accent.copy(alpha = 0.08f),
              Color.Transparent,
            ),
          ),
        )
        .navigationBarsPadding()
        .padding(bottom = 6.dp),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = formatDuration(displayedPosMs),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
        color = if (previewRatio != null) Color.White else skin.accent,
        fontWeight = if (previewRatio != null) FontWeight.Bold else FontWeight.SemiBold,
      )
      PlaybackProgressSlider(
        positionMs = playback.positionMs,
        durationMs = duration,
        accentColor = skin.accent,
        compact = true,
        bufferedPositionMs = playback.bufferedPositionMs,
        isEn = isEn,
        onPreviewRatioChange = { previewRatio = it },
        onSeek = onSeek,
        modifier =
          Modifier
            .weight(1f)
            .testTag("sheet_progress_indicator"),
      )
      // 오른쪽 시간: 누를 때마다 남은 시간(-) ↔ 전체 시간
      var showRemaining by remember { mutableStateOf(true) }
      Text(
        text = if (showRemaining) "-" + formatDuration((duration - displayedPosMs).coerceAtLeast(0L)) else formatDuration(duration),
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFeatureSettings = "tnum"),
        color = TextSecondary,
        modifier =
          Modifier
            .clickable { showRemaining = !showRemaining }
            .padding(vertical = 6.dp)
            .testTag("sheet_time_toggle"),
      )
    }

    // Track info strip (tap to expand full player, swipe left/right to skip tracks)
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .clickable(onClick = onToggleExpand)
          .pointerInput(track?.id) {
            detectHorizontalDragGestures(
              onDragStart = { cumulativeSwipePx = 0f },
              onHorizontalDrag = { change, dragAmount ->
                change.consume()
                cumulativeSwipePx += dragAmount
              },
              onDragEnd = {
                val thresholdPx = 64.dp.toPx()
                if (cumulativeSwipePx <= -thresholdPx) {
                  dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                  onNextClick()
                } else if (cumulativeSwipePx >= thresholdPx) {
                  dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                  onPrevClick()
                }
                cumulativeSwipePx = 0f
              },
              onDragCancel = { cumulativeSwipePx = 0f },
            )
          }
          .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp)
          .testTag("persistent_player_bar"),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AnimatedContent(
        targetState = track?.id ?: "empty",
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "mini_player_track_transition",
        modifier =
          Modifier
            .weight(1f)
            .graphicsLayer { translationX = swipeVisualOffset },
      ) { _ ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SquircleArtwork(track = track, size = 46.dp, cornerRadius = 12.dp)
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = track?.title ?: if (isEn) "Select a Track" else "재생할 곡을 선택하세요",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (playback.isPlaying) MiniSpectrumBars(color = skin.accent)
              val gainPercent = (gainRampStatus.currentGain * 100).toInt().coerceIn(0, 100)
              val isRamping = gainRampStatus.phase != GainRampPhase.IDLE
              val subtitleText =
                when {
                  gainRampStatus.phase == GainRampPhase.RAMPING_DOWN ->
                    if (isEn) "Fading out · $gainPercent%" else "부드럽게 정지 중 · $gainPercent%"
                  gainRampStatus.phase == GainRampPhase.RAMPING_UP ->
                    if (isEn) "Ramping up · $gainPercent%" else "부드럽게 재생 중 · $gainPercent%"
                  crossfadeStatus.isCrossfading && crossfadeStatus.toTitle.isNotBlank() ->
                    if (isEn) "Crossfading → ${crossfadeStatus.toTitle}"
                    else "크로스페이드 → ${crossfadeStatus.toTitle}"
                  track != null -> "${track.artist} · ${track.album}"
                  else -> if (isEn) "Scan a folder or tap a song" else "폴더 스캔 또는 곡을 선택해 재생"
                }
              Text(
                text = subtitleText,
                style = MaterialTheme.typography.bodyMedium,
                color = if (crossfadeStatus.isCrossfading || isRamping) skin.accent else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      if (track != null) {
        IconButton(
          onClick = { onToggleFavorite(track.id) },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("mini_player_favorite_button"),
        ) {
          Icon(
            imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (isEn) "Favorite" else "즐겨찾기",
            tint = if (track.isFavorite) Color(0xFFFF4D6D) else TextSecondary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      IconButton(
        onClick = onToggleExpand,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_expand_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.KeyboardArrowUp,
          contentDescription = if (isEn) "Expand player" else "플레이어 펼치기",
          tint = TextSecondary,
        )
      }
    }

    // Playback transport & queue controls row
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 8.dp),
      horizontalArrangement = Arrangement.SpaceEvenly,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
      IconToggleButton(
        checked = playback.shuffleEnabled,
        onCheckedChange = { onToggleShuffle() },
        colors =
          IconButtonDefaults.iconToggleButtonColors(
            containerColor = Color.Transparent,
            contentColor = TextSecondary,
            checkedContainerColor = skin.accent.copy(alpha = 0.22f),
            checkedContentColor = skin.accent,
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_bar_shuffle_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Shuffle,
          contentDescription = if (isEn) "Shuffle" else "셔플",
          modifier = Modifier.size(20.dp),
        )
      }
      ControlLabel(
        text = if (isEn) (if (playback.shuffleEnabled) "Shuffle on" else "Shuffle off") else (if (playback.shuffleEnabled) "셔플 켬" else "셔플 끔"),
        active = playback.shuffleEnabled,
        accent = skin.accent,
      )
      }

      IconButton(
        onClick = onPrevClick,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_prev_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipPrevious,
          contentDescription = if (isEn) "Previous track" else "이전 곡",
          tint = TextPrimary,
        )
      }

      Box(contentAlignment = Alignment.Center) {
        FilledIconButton(
          onClick = onPlayPauseClick,
          colors =
            IconButtonDefaults.filledIconButtonColors(
              containerColor = skin.accent,
              contentColor = Color.White,
            ),
          modifier = Modifier.size(44.dp).testTag("sheet_play_pause_button"),
        ) {
          Icon(
            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription =
              if (playback.isPlaying) {
                if (isEn) "Pause" else "일시 정지"
              } else {
                if (isEn) "Play" else "재생"
              },
          )
        }
      }

      IconButton(
        onClick = onNextClick,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_next_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.SkipNext,
          contentDescription = if (isEn) "Next track" else "다음 곡",
          tint = TextPrimary,
        )
      }

      val repeatActive = playback.repeatMode != RepeatMode.OFF
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
      IconToggleButton(
        checked = repeatActive,
        onCheckedChange = { onCycleRepeat() },
        colors =
          IconButtonDefaults.iconToggleButtonColors(
            containerColor = Color.Transparent,
            contentColor = TextSecondary,
            checkedContainerColor = skin.accent.copy(alpha = 0.22f),
            checkedContentColor = skin.accent,
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_bar_repeat_button"),
      ) {
        Icon(
          imageVector =
            if (playback.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne
            else Icons.Rounded.Repeat,
          contentDescription =
            when (playback.repeatMode) {
              RepeatMode.OFF -> if (isEn) "Repeat off" else "반복 끔"
              RepeatMode.ALL -> if (isEn) "Repeat all" else "전체 반복"
              RepeatMode.ONE -> if (isEn) "Repeat one" else "한 곡 반복"
            },
          modifier = Modifier.size(20.dp),
        )
      }
      ControlLabel(text = repeatLabel(playback.repeatMode, isEn), active = repeatActive, accent = skin.accent)
      }

      IconButton(
        onClick = onOpenQueue,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_bar_queue_button"),
      ) {
        BadgedBox(
          badge = {
            if (playback.upcomingEntries.isNotEmpty()) {
              Badge(
                containerColor = skin.accent,
                contentColor = Color.White,
              ) {
                Text("${playback.upcomingEntries.size.coerceAtMost(99)}")
              }
            }
          },
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = if (isEn) "Playback queue" else "재생 대기열",
            tint = TextPrimary,
            modifier = Modifier.size(20.dp),
          )
        }
      }
    }
  }
}

/** 단추 밑 한글 이름(셔플·반복 상태). 켜져 있으면 강조색. */
@Composable
internal fun ControlLabel(text: String, active: Boolean, accent: Color) {
  Text(
    text = text,
    fontSize = 10.sp,
    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
    color = if (active) accent else TextSecondary,
    maxLines = 1,
  )
}

internal fun repeatLabel(mode: RepeatMode, isEn: Boolean): String =
  when (mode) {
    RepeatMode.OFF -> if (isEn) "Play once" else "1회 재생"
    RepeatMode.ALL -> if (isEn) "Repeat all" else "전체 반복"
    RepeatMode.ONE -> if (isEn) "Repeat one" else "한 곡 반복"
  }