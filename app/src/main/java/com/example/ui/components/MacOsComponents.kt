package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrafficGreen
import com.example.ui.theme.TrafficRed
import com.example.ui.theme.TrafficYellow

val SquircleShapeLarge = RoundedCornerShape(24.dp)
val SquircleShapeMedium = RoundedCornerShape(16.dp)
val SquircleShapeSmall = RoundedCornerShape(12.dp)

@Composable
fun MacOsAmbientBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(skin.topGradient, skin.bottomGradient, Color(0xFF07080B)),
          ),
        ),
    content = content,
  )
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
        model = track?.artworkUri,
        contentDescription = track?.title ?: "Album Art",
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
fun MacOsSquircleDockPlayer(
  track: TrackItem,
  isPlaying: Boolean,
  glowEnabled: Boolean,
  onExpandClick: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onNextClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 14.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Expand chevron pill modeled after reference screenshot _11
    Box(
      modifier =
        Modifier
          .padding(bottom = 6.dp)
          .size(34.dp)
          .clip(CircleShape)
          .background(Color.White.copy(alpha = 0.92f))
          .clickable(onClick = onExpandClick)
          .testTag("dock_expand_button"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.KeyboardArrowUp,
        contentDescription = "플레이어 펼치기",
        tint = Color(0xFF0E1118),
      )
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .shadow(if (glowEnabled) 18.dp else 6.dp, SquircleShapeLarge)
          .clip(SquircleShapeLarge)
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  Color(0xE61B202C),
                  if (glowEnabled) skin.topGradient.copy(alpha = 0.88f) else Color(0xE6181C26),
                ),
            ),
          )
          .border(1.dp, Color.White.copy(alpha = 0.18f), SquircleShapeLarge)
          .clickable(onClick = onExpandClick)
          .padding(horizontal = 12.dp, vertical = 10.dp)
          .testTag("mini_player_dock"),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      SquircleArtwork(track = track, size = 46.dp, cornerRadius = 13.dp)
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = track.title,
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (isPlaying) MiniSpectrumBars(color = skin.accent)
          Text(
            text = track.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      IconButton(
        onClick = onPlayPauseClick,
        modifier =
          Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(1.2.dp, Color.White.copy(alpha = 0.5f), CircleShape)
            .testTag("dock_play_pause_button"),
      ) {
        Icon(
          imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
          contentDescription = if (isPlaying) "일시 정지" else "재생",
          tint = TextPrimary,
        )
      }
      Spacer(Modifier.width(4.dp))
      IconButton(
        onClick = onNextClick,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("dock_next_button"),
      ) {
        Icon(Icons.Rounded.SkipNext, contentDescription = "다음 곡", tint = TextPrimary)
      }
    }
  }
}

@Composable
fun MiniSpectrumBars(color: Color, modifier: Modifier = Modifier) {
  val inf = rememberInfiniteTransition(label = "bars")
  val p1 by inf.animateFloat(
    initialValue = 0.3f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
    label = "b1",
  )
  val p2 by inf.animateFloat(
    initialValue = 0.9f,
    targetValue = 0.25f,
    animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
    label = "b2",
  )
  val p3 by inf.animateFloat(
    initialValue = 0.4f,
    targetValue = 0.95f,
    animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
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
        text = track.artist,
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
