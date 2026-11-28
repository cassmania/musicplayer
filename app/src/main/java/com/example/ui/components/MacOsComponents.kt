package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.TrackItem
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import android.os.SystemClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import com.example.lyrics.LrcParser
import com.example.model.LanguageMode
import com.example.model.LyricLine
import com.example.model.LyricsState
import com.example.model.RepeatMode
import com.example.playback.CrossfadeStatus
import com.example.viewmodel.PlaybackUiState
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrafficGreen
import com.example.ui.theme.TrafficRed
import com.example.ui.theme.TrafficYellow
import kotlinx.coroutines.launch

val SquircleShapeLarge = RoundedCornerShape(24.dp)
val SquircleShapeMedium = RoundedCornerShape(16.dp)
val SquircleShapeSmall = RoundedCornerShape(12.dp)

@Composable
fun MacOsAmbientBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  val blurMod =
    if (skin.blurRadiusDp > 0.dp) Modifier.blur(skin.blurRadiusDp) else Modifier
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(skin.topGradient, skin.bottomGradient, Color(0xFF07080B)),
          ),
        ),
  ) {
    // Atmospheric glassmorphic ambient orbs modulated by active palette & blur intensity
    Canvas(modifier = Modifier.fillMaxSize().then(blurMod)) {
      val topOrbCenter = Offset(x = size.width * 0.18f, y = size.height * 0.14f)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(
              skin.accent.copy(alpha = skin.backdropGlowAlpha),
              Color.Transparent,
            ),
            center = topOrbCenter,
            radius = size.maxDimension * 0.45f,
          ),
        radius = size.maxDimension * 0.45f,
        center = topOrbCenter,
      )
      val bottomOrbCenter = Offset(x = size.width * 0.86f, y = size.height * 0.78f)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(
              skin.topGradient.copy(alpha = (skin.backdropGlowAlpha * 1.15f).coerceAtMost(0.75f)),
              Color.Transparent,
            ),
            center = bottomOrbCenter,
            radius = size.maxDimension * 0.50f,
          ),
        radius = size.maxDimension * 0.50f,
        center = bottomOrbCenter,
      )
    }
    content()
  }
}

@Composable
fun MacTrafficLights(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(TrafficRed))
    Box(Modifier.size(8.dp).clip(CircleShape).background(TrafficYellow))
    Box(Modifier.size(8.dp).clip(CircleShape).background(TrafficGreen))
  }
}

@Composable
fun SquircleArtwork(
  track: TrackItem?,
  size: Dp,
  cornerRadius: Dp = 14.dp,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(cornerRadius)
  Box(
    modifier =
      modifier
        .size(size)
        .clip(shape)
        .background(Color(0xFF1B202C))
        .border(0.8.dp, Color.White.copy(alpha = 0.16f), shape),
  ) {
    val fallback = track?.fallbackArtRes ?: R.drawable.img_album_midnight
    if (!track?.artworkUri.isNullOrBlank()) {
      AsyncImage(
        model = track.artworkUri,
        contentDescription = track.title,
        placeholder = painterResource(fallback),
        error = painterResource(fallback),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Image(
        painter = painterResource(fallback),
        contentDescription = track?.title ?: "Album Art",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
  }
}

@Composable
fun MacOsTopBar(
  hasOtaUpdate: Boolean,
  onHomeClick: () -> Unit,
  onSearchClick: () -> Unit,
  onVideoClick: () -> Unit,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      modifier =
        Modifier
          .weight(1f)
          .clip(SquircleShapeSmall)
          .clickable(onClick = onHomeClick)
          .padding(vertical = 2.dp)
          .testTag("top_brand_home_button"),
    ) {
      Image(
        painter = painterResource(R.drawable.ic_macamp_logo),
        contentDescription = "MacAmp 홈으로 이동",
        contentScale = ContentScale.Crop,
        modifier =
          Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
      )
      Column {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "MacAmp",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
          )
          MacTrafficLights()
        }
        Text(
          text = "RUST AUDIO · MACOS STYLE",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
          letterSpacing = 0.8.sp,
        )
      }
    }

    IconButton(
      onClick = onHomeClick,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("top_home_button"),
    ) {
      Icon(Icons.Rounded.Home, contentDescription = "홈", tint = TextPrimary)
    }
    IconButton(
      onClick = onSearchClick,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("top_search_button"),
    ) {
      Icon(Icons.Rounded.Search, contentDescription = "검색", tint = TextPrimary)
    }
    IconButton(
      onClick = onVideoClick,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("top_video_button"),
    ) {
      Icon(Icons.Rounded.SmartDisplay, contentDescription = "비디오", tint = TextPrimary)
    }
    IconButton(
      onClick = onSettingsClick,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("top_settings_button"),
    ) {
      BadgedBox(
        badge = {
          if (hasOtaUpdate) {
            Badge(containerColor = Color(0xFFE52521), contentColor = Color.White) { Text("1") }
          }
        },
      ) {
        Icon(Icons.Rounded.Settings, contentDescription = "설정", tint = TextPrimary)
      }
    }
  }
}

@Composable
fun SubScreenTopBar(
  title: String,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  modifier: Modifier = Modifier,
  trailingContent: @Composable RowScope.() -> Unit = {},
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onBack,
      modifier = Modifier.minimumInteractiveComponentSize().testTag("subscreen_back_button"),
    ) {
      Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "뒤로", tint = TextPrimary)
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      color = TextPrimary,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    trailingContent()
    Row(
      modifier =
        Modifier
          .padding(end = 6.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.12f))
          .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
          .clickable(onClick = onGoHome)
          .padding(horizontal = 11.dp, vertical = 7.dp)
          .testTag("go_home_button"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        Icons.Rounded.Home,
        contentDescription = "홈 화면으로",
        tint = TextPrimary,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = "홈",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
      )
    }
  }
}

@Composable
fun PersistentPlayerBottomSheetContent(
  playback: PlaybackUiState,
  lyricsState: LyricsState,
  crossfadeStatus: CrossfadeStatus = CrossfadeStatus(),
  gainRampStatus: com.example.playback.GainRampStatus = com.example.playback.GainRampStatus(),
  audioStreamStats: com.example.playback.AudioStreamStats = com.example.playback.AudioStreamStats(),
  audioFxStatus: com.example.playback.Media3AudioFxStatus = com.example.playback.Media3AudioFxStatus(),
  crossfadeEnabled: Boolean = false,
  crossfadeDurationMs: Int = 4000,
  eqEnabled: Boolean,
  language: LanguageMode,
  isExpanded: Boolean,
  onToggleExpand: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onNextClick: () -> Unit,
  onPrevClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onToggleShuffle: () -> Unit,
  onCycleRepeat: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onRefreshLyrics: (customTitle: String?, customArtist: String?) -> Unit,
  onOpenEqualizer: () -> Unit,
  onOpenQueue: () -> Unit,
  onOpenSleepTimer: () -> Unit,
  onShareTrack: () -> Unit,
  onLoadLrcFile: () -> Unit = {},
  onOpenFullPlayer: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = language == LanguageMode.EN
  val track = playback.currentTrack
  val duration = playback.durationMs.coerceAtLeast(1L)

  Surface(
    modifier = modifier.fillMaxWidth(),
    color = Color.Transparent,
    contentColor = TextPrimary,
  ) {
    AnimatedContent(
      targetState = isExpanded,
      transitionSpec = { fadeIn() togetherWith fadeOut() },
      label = "persistent_sheet_mode",
    ) { expanded ->
      if (!expanded) {
        MiniPlayerBar(
          playback = playback,
          crossfadeStatus = crossfadeStatus,
          gainRampStatus = gainRampStatus,
          language = language,
          onToggleExpand = onToggleExpand,
          onPlayPauseClick = onPlayPauseClick,
          onNextClick = onNextClick,
          onPrevClick = onPrevClick,
          onSeek = onSeek,
          onToggleShuffle = onToggleShuffle,
          onCycleRepeat = onCycleRepeat,
          onToggleFavorite = onToggleFavorite,
          onOpenQueue = onOpenQueue,
        )
      } else {
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
        val pagerScope = rememberCoroutineScope()
        var showLyricsSearchDialog by remember { mutableStateOf(false) }
        var showAudioStatsOverlay by remember { mutableStateOf(false) }

        BlurredArtworkBackdrop(
          track = track,
          isPlaying = playback.isPlaying,
          isSheetContainer = true,
          modifier =
            Modifier
              .fillMaxWidth()
              .fillMaxHeight(0.88f)
              .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
        ) {
          Column(
            modifier =
              Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            IconButton(
              onClick = onToggleExpand,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_collapse_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (isEn) "Collapse" else "접기",
                tint = TextPrimary,
                modifier = Modifier.size(28.dp),
              )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              MacTrafficLights()
              Spacer(Modifier.height(4.dp))
              Text(
                text =
                  when {
                    crossfadeStatus.isCrossfading ->
                      if (isEn) "CROSSFADING..." else "크로스페이드 전환 중..."
                    pagerState.currentPage == 1 -> if (isEn) "LYRICS" else "가사"
                    crossfadeEnabled ->
                      if (isEn) "NOW PLAYING · XFADE ${crossfadeDurationMs}ms"
                      else "현재 재생 중 · 크로스페이드 ${crossfadeDurationMs}ms"
                    else -> if (isEn) "NOW PLAYING" else "현재 재생 중"
                  },
                style = MaterialTheme.typography.labelSmall,
                color = if (crossfadeStatus.isCrossfading || crossfadeEnabled) skin.accent else TextSecondary,
                fontWeight = if (crossfadeStatus.isCrossfading) FontWeight.Bold else FontWeight.Medium,
              )
            }
            Row {
              IconButton(
                onClick = onOpenFullPlayer,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_open_now_playing_button"),
              ) {
                Icon(
                  Icons.Rounded.OpenInFull,
                  contentDescription = if (isEn) "Full screen player" else "전체 화면 플레이어",
                  tint = TextPrimary,
                )
              }
              IconButton(
                onClick = onShareTrack,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_share_button"),
              ) {
                Icon(Icons.Rounded.Share, contentDescription = if (isEn) "Share" else "공유", tint = TextPrimary)
              }
            }
          }

          // Swipeable page switcher pills (Cover <-> Lyrics)
          Row(
            modifier =
              Modifier
                .padding(top = 4.dp, bottom = 8.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val coverSelected = pagerState.currentPage == 0
            val lyricsSelected = pagerState.currentPage == 1
            SheetPageTabPill(
              selected = coverSelected,
              icon = Icons.Rounded.Album,
              label = if (isEn) "Cover" else "커버",
              accentColor = skin.accent,
              onClick = { pagerScope.launch { pagerState.animateScrollToPage(0) } },
              modifier = Modifier.testTag("sheet_tab_cover"),
            )
            SheetPageTabPill(
              selected = lyricsSelected,
              icon = Icons.Rounded.Lyrics,
              label = if (isEn) "Lyrics" else "가사",
              accentColor = skin.accent,
              onClick = { pagerScope.launch { pagerState.animateScrollToPage(1) } },
              modifier = Modifier.testTag("sheet_tab_lyrics"),
            )
          }

          HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("sheet_swipe_pager"),
          ) { page ->
            if (page == 0) {
              Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly,
              ) {
                BoxWithConstraints(
                  modifier = Modifier.fillMaxWidth().weight(1f),
                  contentAlignment = Alignment.Center,
                ) {
                  val artworkSize = minOf(232.dp, (maxHeight - 16.dp).coerceAtLeast(132.dp))
                  Box(contentAlignment = Alignment.BottomCenter) {
                    Box(
                      modifier =
                        Modifier
                          .shadow(24.dp, RoundedCornerShape(30.dp))
                          .clip(RoundedCornerShape(30.dp)),
                    ) {
                      SquircleArtwork(track = track, size = artworkSize, cornerRadius = 30.dp)
                    }
                    if (!showAudioStatsOverlay && track != null) {
                      AudioStatsHudPill(
                        stats = audioStreamStats,
                        isPlaying = playback.isPlaying,
                        isExpanded = false,
                        onClick = { showAudioStatsOverlay = true },
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                      )
                    }
                    if (!showAudioStatsOverlay) {
                      SyncedLyricsHeadlinePill(
                        lyricsState = lyricsState,
                        positionMs = playback.positionMs,
                        isEn = isEn,
                        onClick = { pagerScope.launch { pagerState.animateScrollToPage(1) } },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                      )
                    }
                  }
                  AudioStatsOverlay(
                    visible = showAudioStatsOverlay,
                    stats = audioStreamStats,
                    audioFxStatus = audioFxStatus,
                    isPlaying = playback.isPlaying,
                    isEn = isEn,
                    onDismiss = { showAudioStatsOverlay = false },
                    modifier = Modifier.fillMaxWidth(),
                  )
                }

                Spacer(Modifier.height(10.dp))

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
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      if (playback.isPlaying) MiniSpectrumBars(color = skin.accent)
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
                      modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_favorite_button"),
                    ) {
                      Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isEn) "Favorite" else "즐겨찾기",
                        tint = if (track.isFavorite) Color(0xFFFF4D6D) else TextPrimary,
                      )
                    }
                  }
                }
              }
            } else {
              ExpandedLyricsPage(
                track = track,
                lyricsState = lyricsState,
                positionMs = playback.positionMs,
                accentColor = skin.accent,
                isEn = isEn,
                isPageVisible = pagerState.currentPage == 1,
                onSeek = onSeek,
                onRefresh = { onRefreshLyrics(null, null) },
                onOpenManualSearch = { showLyricsSearchDialog = true },
                onLoadLrcFile = onLoadLrcFile,
              )
            }
          }

          Spacer(Modifier.height(10.dp))

          var expandedPreviewRatio by remember { mutableStateOf<Float?>(null) }
          val expandedDisplayedPos =
            expandedPreviewRatio?.let { (it * duration).toLong() } ?: playback.positionMs

          PlaybackProgressSlider(
            positionMs = playback.positionMs,
            durationMs = duration,
            accentColor = skin.accent,
            compact = false,
            onPreviewRatioChange = { expandedPreviewRatio = it },
            onSeek = onSeek,
            modifier = Modifier.fillMaxWidth().testTag("sheet_seekbar"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = formatDuration(expandedDisplayedPos),
              style = MaterialTheme.typography.labelMedium,
              color = if (expandedPreviewRatio != null) skin.accent else TextSecondary,
              fontWeight = if (expandedPreviewRatio != null) FontWeight.Bold else FontWeight.Medium,
            )
            Text(
              text = formatDuration(duration),
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
          }

          Spacer(Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = onToggleShuffle,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_shuffle_button"),
            ) {
              Icon(
                Icons.Rounded.Shuffle,
                contentDescription = if (isEn) "Shuffle" else "셔플",
                tint = if (playback.shuffleEnabled) skin.accent else TextSecondary,
              )
            }
            IconButton(
              onClick = onPrevClick,
              modifier = Modifier.size(54.dp).testTag("sheet_expanded_prev_button"),
            ) {
              Icon(Icons.Rounded.SkipPrevious, contentDescription = if (isEn) "Previous track" else "이전 곡", tint = TextPrimary, modifier = Modifier.size(34.dp))
            }
            FilledIconButton(
              onClick = onPlayPauseClick,
              colors =
                IconButtonDefaults.filledIconButtonColors(
                  containerColor = Color.White,
                  contentColor = Color(0xFF0B0D13),
                ),
              modifier = Modifier.size(64.dp).testTag("sheet_expanded_play_pause_button"),
            ) {
              Icon(
                imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playback.isPlaying) "일시 정지" else "재생",
                modifier = Modifier.size(34.dp),
              )
            }
            IconButton(
              onClick = onNextClick,
              modifier = Modifier.size(54.dp).testTag("sheet_expanded_next_button"),
            ) {
              Icon(Icons.Rounded.SkipNext, contentDescription = if (isEn) "Next track" else "다음 곡", tint = TextPrimary, modifier = Modifier.size(34.dp))
            }
            IconButton(
              onClick = onCycleRepeat,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sheet_repeat_button"),
            ) {
              Icon(
                imageVector = if (playback.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = if (isEn) "Repeat" else "반복",
                tint = if (playback.repeatMode != RepeatMode.OFF) skin.accent else TextSecondary,
              )
            }
          }

          Spacer(Modifier.height(10.dp))

          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(SquircleShapeLarge)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .clickable(onClick = onOpenEqualizer)
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("sheet_eq_button"),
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
                  .heightIn(min = 48.dp)
                  .clip(CircleShape)
                  .clickable(onClick = onOpenQueue)
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("sheet_queue_button"),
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
                  if (isEn) "Queue (${playback.upcomingEntries.size})"
                  else "대기열 (${playback.upcomingEntries.size})",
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
                  .padding(horizontal = 10.dp, vertical = 6.dp)
                  .testTag("sheet_timer_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.Timer, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
              Text(
                text = playback.sleepTimerRemainingSec?.let { "${it / 60}m" } ?: if (isEn) "Timer" else "타이머",
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
            }
          }
        }
        }

        if (showLyricsSearchDialog) {
          LyricsSearchDialog(
            initialTitle = track?.title.orEmpty(),
            initialArtist = track?.artist.orEmpty(),
            isEn = isEn,
            onDismiss = { showLyricsSearchDialog = false },
            onSearch = { title, artist ->
              showLyricsSearchDialog = false
              onRefreshLyrics(title, artist)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun SheetPageTabPill(
  selected: Boolean,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  accentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val bg by
    animateColorAsState(
      targetValue = if (selected) accentColor.copy(alpha = 0.28f) else Color.Transparent,
      label = "tab_pill_bg",
    )
  val border by
    animateColorAsState(
      targetValue = if (selected) accentColor.copy(alpha = 0.65f) else Color.Transparent,
      label = "tab_pill_border",
    )
  Row(
    modifier =
      modifier
        .heightIn(min = 38.dp)
        .clip(CircleShape)
        .background(bg)
        .border(0.8.dp, border, CircleShape)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = if (selected) Color.White else TextSecondary,
      modifier = Modifier.size(16.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = if (selected) Color.White else TextSecondary,
    )
  }
}

@Composable
private fun ExpandedLyricsPage(
  track: TrackItem?,
  lyricsState: LyricsState,
  positionMs: Long,
  accentColor: Color,
  isEn: Boolean,
  isPageVisible: Boolean,
  onSeek: (Long) -> Unit,
  onRefresh: () -> Unit,
  onOpenManualSearch: () -> Unit,
  onLoadLrcFile: () -> Unit,
) {
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .clip(SquircleShapeLarge)
        .background(Color.White.copy(alpha = 0.05f))
        .border(0.8.dp, Color.White.copy(alpha = 0.12f), SquircleShapeLarge)
        .padding(horizontal = 14.dp, vertical = 12.dp),
  ) {
    // Compact track & lyrics toolbar
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SquircleArtwork(track = track, size = 38.dp, cornerRadius = 10.dp)
      Spacer(Modifier.width(10.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = track?.title ?: (if (isEn) "No Track" else "트랙 없음"),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = track?.artist ?: "MacAmp",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (lyricsState is LyricsState.Loaded) {
            val badgeLabel =
              when {
                lyricsState.isInstrumental -> if (isEn) "INSTRUMENTAL" else "연주곡"
                lyricsState.isSynced -> if (isEn) "SYNCED" else "싱크 가사"
                else -> if (isEn) "PLAIN" else "일반 가사"
              }
            Box(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(accentColor.copy(alpha = 0.22f))
                  .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
      IconButton(
        onClick = onLoadLrcFile,
        enabled = track != null,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_sheet_load_lrc"),
      ) {
        Icon(
          imageVector = Icons.Rounded.FileOpen,
          contentDescription = if (isEn) "Load local .lrc file" else "로컬 .lrc 파일 불러오기",
          tint = TextPrimary,
        )
      }
      IconButton(
        onClick = onOpenManualSearch,
        enabled = track != null,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_search_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = if (isEn) "Search lyrics" else "가사 직접 검색",
          tint = TextPrimary,
        )
      }
      IconButton(
        onClick = onRefresh,
        enabled = track != null && lyricsState !is LyricsState.Loading,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_refresh_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Refresh,
          contentDescription = if (isEn) "Refresh lyrics" else "가사 새로고침",
          tint = TextPrimary,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    Box(
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentAlignment = Alignment.Center,
    ) {
      when (lyricsState) {
        is LyricsState.Idle,
        is LyricsState.Loading,
        -> {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp).testTag("lyrics_loading_view"),
          ) {
            CircularProgressIndicator(
              color = accentColor,
              strokeWidth = 3.dp,
              modifier = Modifier.size(34.dp),
            )
            Text(
              text = if (isEn) "Fetching lyrics from LRCLIB..." else "LRCLIB에서 가사를 찾는 중...",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
              textAlign = TextAlign.Center,
            )
          }
        }

        is LyricsState.Loaded -> {
          if (lyricsState.isInstrumental && lyricsState.lines.isEmpty()) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(20.dp).testTag("lyrics_instrumental_view"),
            ) {
              Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(40.dp),
              )
              Text(
                text = if (isEn) "Instrumental Track" else "연주곡 (가사 없음)",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (isEn) "This track is marked as instrumental. You can still search another title."
                  else "이 곡은 보컬 없는 연주곡으로 등록되어 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                textAlign = TextAlign.Center,
              )
              FilledTonalButton(
                onClick = onOpenManualSearch,
                modifier = Modifier.testTag("lyrics_manual_search_cta"),
              ) {
                Text(if (isEn) "Search Another Title" else "다른 제목으로 검색")
              }
            }
          } else {
            SyncedLyricsList(
              lines = lyricsState.lines,
              isSynced = lyricsState.isSynced,
              sourceLabel = "${lyricsState.matchedTitle} · ${lyricsState.matchedArtist} (${lyricsState.sourceLabel})",
              trackId = lyricsState.trackId,
              positionMs = positionMs,
              accentColor = accentColor,
              isPageVisible = isPageVisible,
              isEn = isEn,
              onSeek = onSeek,
            )
          }
        }

        is LyricsState.NotFound -> {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp).testTag("lyrics_not_found_view"),
          ) {
            Icon(
              imageVector = Icons.Rounded.MusicNote,
              contentDescription = null,
              tint = TextSecondary,
              modifier = Modifier.size(38.dp),
            )
            Text(
              text = if (isEn) "No Lyrics Found" else "가사를 찾을 수 없습니다",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text =
                if (isEn) "Searched: \"${lyricsState.queryTitle}\" by ${lyricsState.queryArtist}"
                else "검색어: \"${lyricsState.queryTitle}\" - ${lyricsState.queryArtist}",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              FilledTonalButton(
                onClick = onOpenManualSearch,
                modifier = Modifier.testTag("lyrics_manual_search_cta"),
              ) {
                Text(if (isEn) "Search Manually" else "가사 직접 검색")
              }
              OutlinedButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("lyrics_retry_button"),
              ) {
                Text(if (isEn) "Retry" else "다시 시도")
              }
            }
          }
        }

        is LyricsState.Error -> {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp).testTag("lyrics_error_view"),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = Color(0xFFFF6B6B),
              modifier = Modifier.size(38.dp),
            )
            Text(
              text = if (isEn) "Could Not Load Lyrics" else "가사를 불러오지 못했습니다",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = lyricsState.message,
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              FilledTonalButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("lyrics_retry_button"),
              ) {
                Text(if (isEn) "Retry" else "다시 시도")
              }
              OutlinedButton(
                onClick = onOpenManualSearch,
                modifier = Modifier.testTag("lyrics_manual_search_cta"),
              ) {
                Text(if (isEn) "Search" else "직접 검색")
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SyncedLyricsList(
  lines: List<LyricLine>,
  isSynced: Boolean,
  sourceLabel: String,
  trackId: String,
  positionMs: Long,
  accentColor: Color,
  isPageVisible: Boolean,
  isEn: Boolean,
  onSeek: (Long) -> Unit,
) {
  val listState = rememberLazyListState()
  val activeIndex =
    remember(lines, positionMs, isSynced) {
      if (isSynced) LrcParser.findActiveLineIndex(lines, positionMs) else -1
    }

  LaunchedEffect(activeIndex, trackId, isPageVisible) {
    if (isSynced && isPageVisible && activeIndex >= 0 && !listState.isScrollInProgress) {
      listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
    }
  }

  LazyColumn(
    state = listState,
    contentPadding = PaddingValues(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxSize().testTag("lyrics_lazy_column"),
  ) {
    itemsIndexed(
      items = lines,
      key = { idx, line -> "${trackId}_${idx}_${line.timestampMs ?: -1L}" },
    ) { index, line ->
      val isActive = isSynced && index == activeIndex
      val isPast = isSynced && activeIndex >= 0 && index < activeIndex
      val targetTextColor =
        when {
          isActive -> Color.White
          isSynced && isPast -> TextSecondary.copy(alpha = 0.45f)
          isSynced -> TextSecondary.copy(alpha = 0.72f)
          else -> TextPrimary.copy(alpha = 0.90f)
        }
      val textColor by animateColorAsState(targetValue = targetTextColor, label = "lyric_color")
      val rowBg by
        animateColorAsState(
          targetValue = if (isActive) accentColor.copy(alpha = 0.20f) else Color.Transparent,
          label = "lyric_bg",
        )

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(SquircleShapeSmall)
            .background(rowBg)
            .clickable(enabled = line.timestampMs != null) {
              line.timestampMs?.let(onSeek)
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (line.timestampMs != null) {
          Text(
            text = formatDuration(line.timestampMs),
            style = MaterialTheme.typography.labelSmall,
            color = if (isActive) accentColor else TextSecondary.copy(alpha = 0.55f),
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
          )
        }
        Text(
          text = line.text,
          style =
            if (isActive) MaterialTheme.typography.titleMedium
            else MaterialTheme.typography.bodyLarge,
          fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
          color = textColor,
          modifier = Modifier.weight(1f),
        )
      }
    }

    item(key = "lyrics_attribution") {
      Spacer(Modifier.height(8.dp))
      Text(
        text =
          if (isEn) "Source: $sourceLabel"
          else "출처: $sourceLabel",
        style = MaterialTheme.typography.labelSmall,
        color = TextSecondary.copy(alpha = 0.65f),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun LyricsSearchDialog(
  initialTitle: String,
  initialArtist: String,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onSearch: (title: String, artist: String) -> Unit,
) {
  var titleInput by remember(initialTitle) { mutableStateOf(initialTitle) }
  var artistInput by remember(initialArtist) { mutableStateOf(initialArtist) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(text = if (isEn) "Search Lyrics" else "가사 직접 검색")
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            if (isEn) "Enter the song title and artist to fetch synced or plain lyrics."
            else "곡 제목과 아티스트를 입력하면 LRCLIB에서 가사를 검색합니다.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = titleInput,
          onValueChange = { titleInput = it },
          label = { Text(if (isEn) "Track Title" else "곡 제목") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("lyrics_search_title_input"),
        )
        OutlinedTextField(
          value = artistInput,
          onValueChange = { artistInput = it },
          label = { Text(if (isEn) "Artist (Optional)" else "아티스트 (선택)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("lyrics_search_artist_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSearch(titleInput.trim(), artistInput.trim()) },
        enabled = titleInput.trim().isNotEmpty(),
        modifier = Modifier.testTag("lyrics_search_confirm_button"),
      ) {
        Text(if (isEn) "Search" else "검색")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(if (isEn) "Cancel" else "취소")
      }
    },
  )
}

@Composable
fun PlaybackProgressSlider(
  positionMs: Long,
  durationMs: Long,
  accentColor: Color,
  compact: Boolean,
  onSeek: (Long) -> Unit,
  modifier: Modifier = Modifier,
  onPreviewRatioChange: (Float?) -> Unit = {},
) {
  val safeDuration = durationMs.coerceAtLeast(1L)
  val playbackFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
  val view = LocalView.current
  val hapticFeedback = LocalHapticFeedback.current

  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(playbackFraction) }
  var lastMarkerIndex by remember { mutableIntStateOf(SeekMarkerCalculator.markerIndex(playbackFraction)) }
  var lastHapticElapsedMs by remember { mutableLongStateOf(0L) }
  val activeFraction = if (isDragging) dragFraction else playbackFraction

  val thumbRadius by
    animateDpAsState(
      targetValue =
        when {
          isDragging && compact -> 7.dp
          isDragging -> 10.dp
          compact -> 4.dp
          else -> 7.dp
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "slider_thumb_radius",
    )
  val trackHeight by
    animateDpAsState(
      targetValue =
        when {
          isDragging && compact -> 5.dp
          isDragging -> 7.dp
          compact -> 3.dp
          else -> 5.dp
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "slider_track_height",
    )

  Box(
    modifier =
      modifier
        .height(if (compact) 24.dp else 36.dp)
        .semantics {
          progressBarRangeInfo = ProgressBarRangeInfo(activeFraction, 0f..1f)
          setProgress { targetValue ->
            val clamped = targetValue.coerceIn(0f, 1f)
            onSeek((clamped * safeDuration).toLong())
            true
          }
        }
        .pointerInput(safeDuration) {
          detectTapGestures { offset ->
            val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
            val idx = SeekMarkerCalculator.markerIndex(ratio)
            val cue =
              if (SeekMarkerCalculator.isMajorMilestone(idx)) SeekHapticCue.MAJOR_MILESTONE
              else SeekHapticCue.MINOR_TICK
            dispatchSeekHaptic(view, hapticFeedback, cue)
            onSeek((ratio * safeDuration).toLong())
          }
        }
        .pointerInput(safeDuration) {
          detectHorizontalDragGestures(
            onDragStart = { offset ->
              val ratio = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
              isDragging = true
              dragFraction = ratio
              lastMarkerIndex = SeekMarkerCalculator.markerIndex(ratio)
              lastHapticElapsedMs = SystemClock.elapsedRealtime()
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
              onPreviewRatioChange(ratio)
            },
            onHorizontalDrag = { change, _ ->
              change.consume()
              val ratio = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
              dragFraction = ratio
              val now = SystemClock.elapsedRealtime()
              val transition =
                SeekMarkerCalculator.evaluateStepCue(
                  previousIndex = lastMarkerIndex,
                  newFraction = ratio,
                  elapsedSinceLastMs = now - lastHapticElapsedMs,
                )
              lastMarkerIndex = transition.markerIndex
              if (transition.cue != SeekHapticCue.NONE) {
                lastHapticElapsedMs = now
                dispatchSeekHaptic(view, hapticFeedback, transition.cue)
              }
              onPreviewRatioChange(ratio)
            },
            onDragEnd = {
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.COMMIT)
              onSeek((dragFraction * safeDuration).toLong())
              isDragging = false
              onPreviewRatioChange(null)
            },
            onDragCancel = {
              isDragging = false
              onPreviewRatioChange(null)
            },
          )
        },
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val radiusPx = thumbRadius.toPx()
      val strokePx = trackHeight.toPx()
      val startX = radiusPx
      val endX = (size.width - radiusPx).coerceAtLeast(startX + 1f)
      val centerY = size.height / 2f
      val thumbX = startX + (endX - startX) * activeFraction

      // Frosted inactive track
      drawLine(
        color = Color.White.copy(alpha = 0.16f),
        start = Offset(startX, centerY),
        end = Offset(endX, centerY),
        strokeWidth = strokePx,
        cap = StrokeCap.Round,
      )

      // Granular track progress markers revealed during scrubbing
      if (!compact || isDragging) {
        val markerCount = SeekMarkerCalculator.DEFAULT_MARKER_COUNT
        for (i in 1 until markerCount) {
          val markerRatio = i.toFloat() / markerCount.toFloat()
          val mx = startX + (endX - startX) * markerRatio
          val isMajor = SeekMarkerCalculator.isMajorMilestone(i, markerCount)
          if (isDragging || isMajor) {
            drawCircle(
              color =
                when {
                  isMajor && isDragging -> Color.White.copy(alpha = 0.55f)
                  isMajor -> Color.White.copy(alpha = 0.22f)
                  else -> Color.White.copy(alpha = 0.24f)
                },
              radius = if (isMajor) 2.2f else 1.25f,
              center = Offset(mx, centerY),
            )
          }
        }
      }

      // Ambient glow under active track
      if (activeFraction > 0.005f) {
        drawLine(
          color = accentColor.copy(alpha = if (isDragging) 0.45f else 0.25f),
          start = Offset(startX, centerY),
          end = Offset(thumbX, centerY),
          strokeWidth = strokePx * 2.1f,
          cap = StrokeCap.Round,
        )
        drawLine(
          brush =
            Brush.horizontalGradient(
              colors = listOf(accentColor, accentColor.copy(alpha = 0.9f), Color.White),
              startX = startX,
              endX = thumbX.coerceAtLeast(startX + 1f),
            ),
          start = Offset(startX, centerY),
          end = Offset(thumbX, centerY),
          strokeWidth = strokePx,
          cap = StrokeCap.Round,
        )
      }

      // Outer halo while dragging
      if (isDragging) {
        drawCircle(
          color = accentColor.copy(alpha = 0.32f),
          radius = radiusPx * 1.75f,
          center = Offset(thumbX, centerY),
        )
      }

      // Crisp macOS thumb
      drawCircle(
        color = Color.White,
        radius = radiusPx,
        center = Offset(thumbX, centerY),
      )
    }
  }
}

@Composable
fun MiniSpectrumBars(color: Color, modifier: Modifier = Modifier) {
  val inf = rememberInfiniteTransition(label = "bars")
  val p1 by inf.animateFloat(
    initialValue = 0.3f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), AnimRepeatMode.Reverse),
    label = "b1",
  )
  val p2 by inf.animateFloat(
    initialValue = 0.9f,
    targetValue = 0.25f,
    animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), AnimRepeatMode.Reverse),
    label = "b2",
  )
  val p3 by inf.animateFloat(
    initialValue = 0.4f,
    targetValue = 0.95f,
    animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), AnimRepeatMode.Reverse),
    label = "b3",
  )
  Row(
    modifier = modifier.height(12.dp),
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    listOf(p1, p2, p3).forEach { h ->
      Box(
        Modifier
          .width(2.5.dp)
          .height((12f * h).dp)
          .clip(RoundedCornerShape(2.dp))
          .background(color),
      )
    }
  }
}

@Composable
fun TrackListRow(
  track: TrackItem,
  isActive: Boolean,
  showPlayCount: Boolean = false,
  subtitleOverride: String? = null,
  onClick: () -> Unit,
  onFavoriteClick: () -> Unit,
  onMoreClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeMedium)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isActive) {
      Box(
        Modifier
          .width(3.dp)
          .height(34.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(skin.accent),
      )
      Spacer(Modifier.width(8.dp))
    }
    SquircleArtwork(track = track, size = 50.dp, cornerRadius = 12.dp)
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = track.title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
        color = if (isActive) skin.accent else TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitleOverride ?: track.artist,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (showPlayCount) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(end = 6.dp),
      ) {
        Icon(
          Icons.Rounded.Headphones,
          contentDescription = "재생 횟수",
          tint = TextSecondary,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = track.playCount.toString(),
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
      }
    } else {
      IconButton(
        onClick = onFavoriteClick,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
          contentDescription = "즐겨찾기",
          tint = if (track.isFavorite) Color(0xFFFF4D6D) else TextSecondary,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    IconButton(
      onClick = onMoreClick,
      modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
      Icon(Icons.Rounded.MoreVert, contentDescription = "더보기", tint = TextSecondary)
    }
  }
}

fun formatDuration(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val min = totalSec / 60L
  val sec = totalSec % 60L
  return "%d:%02d".format(min, sec)
}
