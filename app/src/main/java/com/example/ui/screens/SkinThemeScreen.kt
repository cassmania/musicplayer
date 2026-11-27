package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.LanguageMode
import com.example.model.SkinThemeModel
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.parseHexColor
import com.example.viewmodel.MacAmpUiState

@Composable
fun SkinThemeScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onSelectSkin: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val activeSkin = state.activeSkin
  val previewTop = parseHexColor(activeSkin.topGradientHex)
  val previewBottom = parseHexColor(activeSkin.bottomGradientHex)
  val previewAccent = parseHexColor(activeSkin.accentHex)

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(Color(0xFF0B0E14))
        .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = if (isEn) "Skin Theme" else "스킨 테마",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    // Live Miniature Phone Preview matching screenshot _09
    Box(
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier
            .width(238.dp)
            .height(410.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(listOf(previewTop, previewBottom)))
            .border(1.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(28.dp))
            .padding(12.dp),
      ) {
        Column(modifier = Modifier.fillMaxSize()) {
          // Mini Header
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "MacAmp",
              fontSize = 13.sp,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
              Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
          }
          Spacer(Modifier.height(10.dp))
          // Mini Pills
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val pills = if (isEn) listOf("For You", "Songs", "Playlists", "Vault") else listOf("나를 위한", "노래", "재생 목록", "폴더")
            pills.forEachIndexed { idx, p ->
              Box(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .background(if (idx == 1) Color.White else Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
              ) {
                Text(p, fontSize = 8.sp, color = if (idx == 1) Color.Black else Color.White)
              }
            }
          }
          Spacer(Modifier.height(10.dp))
          Text(
            text = if (isEn) "${state.tracks.size} Songs" else "${state.tracks.size} 노래",
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.7f),
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
              modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = previewAccent, modifier = Modifier.size(11.dp))
                Text(if (isEn) "Shuffle" else "셔플", fontSize = 9.sp, color = Color.White)
              }
            }
            Box(
              modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.1f)).padding(vertical = 6.dp),
              contentAlignment = Alignment.Center,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = previewAccent, modifier = Modifier.size(12.dp))
                Text(if (isEn) "Play" else "재생", fontSize = 9.sp, color = Color.White)
              }
            }
          }
          Spacer(Modifier.height(10.dp))
          // Mini Track Rows
          val sampleList = state.tracks.take(5)
          Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            sampleList.forEachIndexed { idx, track ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                  painter = painterResource(track.fallbackArtRes),
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = track.title,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (idx == 1) previewAccent else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = track.artist,
                    fontSize = 7.5.sp,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                  )
                }
              }
            }
          }

          // Mini Dock Preview
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xDD1A1D24))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Image(
              painter = painterResource(R.drawable.img_album_crimson),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(state.playback.currentTrack?.title ?: "Midnight Pulse", fontSize = 8.5.sp, color = Color.White, maxLines = 1)
              Text(state.playback.currentTrack?.artist ?: "Sonata Core", fontSize = 7.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
            }
            Icon(Icons.Rounded.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
          }
        }
      }
    }

    Text(
      text = if (isEn) activeSkin.nameEn else activeSkin.nameKo,
      style = MaterialTheme.typography.titleMedium,
      color = TextPrimary,
      modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
    )

    // 5-Column macOS Squircle Swatch Grid matching screenshot _09
    LazyVerticalGrid(
      columns = GridCells.Fixed(5),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      modifier = Modifier.height(172.dp),
    ) {
      items(state.skins, key = { it.id }) { skin ->
        SkinSwatchItem(
          skin = skin,
          selected = skin.id == activeSkin.id,
          onClick = { onSelectSkin(skin.id) },
        )
      }
    }
  }
}

@Composable
private fun SkinSwatchItem(
  skin: SkinThemeModel,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val start = parseHexColor(skin.swatchStartHex)
  val end = parseHexColor(skin.swatchEndHex)
  val shape = RoundedCornerShape(16.dp)
  Box(
    modifier = Modifier.aspectRatio(1f).clickable(onClick = onClick).testTag("skin_swatch_${skin.id}"),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(3.dp)
          .clip(shape)
          .background(Brush.verticalGradient(listOf(start, end)))
          .border(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.18f),
            shape = shape,
          ),
    )
    if (selected) {
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomEnd)
            .offset(x = 2.dp, y = 2.dp)
            .size(20.dp)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center,
      ) {
        Icon(Icons.Rounded.Check, contentDescription = "선택됨", tint = Color.Black, modifier = Modifier.size(14.dp))
      }
    }
  }
}
