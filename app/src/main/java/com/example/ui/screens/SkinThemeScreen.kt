package com.example.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.model.GlassBlurIntensity
import com.example.model.LanguageMode
import com.example.model.SkinThemeModel
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.LocalMacAmpThemeController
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
  onSelectBlurIntensity: (GlassBlurIntensity) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val activeSkin = state.activeSkin
  val themeColors = LocalMacAmpSkin.current
  val themeController = LocalMacAmpThemeController.current
  val blurIntensity = state.settings.glassBlurIntensity

  val previewTop = themeColors.topGradient
  val previewBottom = themeColors.bottomGradient
  val previewAccent = themeColors.accent

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = if (isEn) "Glass & Theme" else "테마 · 블러 스튜디오",
      onBack = onBack,
      onGoHome = onGoHome,
    )

    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(bottom = 24.dp),
    ) {
      // Live Miniature Glassmorphic Phone Preview
      Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier
              .width(228.dp)
              .height(340.dp)
              .clip(RoundedCornerShape(28.dp))
              .background(Brush.verticalGradient(listOf(previewTop, previewBottom)))
              .border(1.2.dp, themeColors.glassBorder, RoundedCornerShape(28.dp)),
        ) {
          val orbBlur =
            if (themeColors.blurRadiusDp > 0.dp) Modifier.blur(themeColors.blurRadiusDp) else Modifier
          Canvas(modifier = Modifier.fillMaxSize().then(orbBlur)) {
            val c1 = Offset(size.width * 0.25f, size.height * 0.22f)
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(previewAccent.copy(alpha = themeColors.backdropGlowAlpha), Color.Transparent),
                  center = c1,
                  radius = size.maxDimension * 0.55f,
                ),
              radius = size.maxDimension * 0.55f,
              center = c1,
            )
            val c2 = Offset(size.width * 0.82f, size.height * 0.78f)
            drawCircle(
              brush =
                Brush.radialGradient(
                  colors = listOf(previewTop.copy(alpha = (themeColors.backdropGlowAlpha * 1.15f).coerceAtMost(0.8f)), Color.Transparent),
                  center = c2,
                  radius = size.maxDimension * 0.55f,
                ),
              radius = size.maxDimension * 0.55f,
              center = c2,
            )
          }

          Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = if (isEn) "Coupang Music Player" else "쿠팡 뮤직 플레이어",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
              }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              val pills = if (isEn) listOf("For You", "Songs", "Queue") else listOf("나를 위한", "노래", "대기열")
              pills.forEachIndexed { idx, p ->
                Box(
                  modifier =
                    Modifier
                      .clip(CircleShape)
                      .background(if (idx == 1) Color.White else themeColors.glassSurface)
                      .border(0.6.dp, themeColors.glassBorder, CircleShape)
                      .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                  Text(p, fontSize = 8.sp, color = if (idx == 1) Color.Black else Color.White)
                }
              }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(themeColors.glassSurface)
                    .border(0.6.dp, themeColors.glassBorder, RoundedCornerShape(8.dp))
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = previewAccent, modifier = Modifier.size(11.dp))
                  Text(if (isEn) "Shuffle" else "셔플", fontSize = 9.sp, color = Color.White)
                }
              }
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(themeColors.glassSurface)
                    .border(0.6.dp, themeColors.glassBorder, RoundedCornerShape(8.dp))
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = previewAccent, modifier = Modifier.size(12.dp))
                  Text(if (isEn) "Play" else "재생", fontSize = 9.sp, color = Color.White)
                }
              }
            }

            Spacer(Modifier.height(10.dp))

            val sampleList = state.tracks.take(4)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
              sampleList.forEachIndexed { idx, track ->
                Row(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(9.dp))
                      .background(themeColors.glassSurface)
                      .padding(horizontal = 6.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Image(
                    painter = painterResource(track.fallbackArtRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)),
                  )
                  Spacer(Modifier.width(7.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = track.title,
                      fontSize = 9.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = if (idx == 0) previewAccent else Color.White,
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

            // Mini Glass Dock Preview
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(12.dp))
                  .background(themeColors.sheetContainerColor)
                  .border(0.8.dp, themeColors.glassBorder, RoundedCornerShape(12.dp))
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
              Icon(Icons.Rounded.Pause, contentDescription = null, tint = previewAccent, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(4.dp))
              Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
          }
        }
      }

      Text(
        text =
          if (isEn) "${activeSkin.nameEn} · ${blurIntensity.labelEn} (${blurIntensity.blurRadiusDp.toInt()}dp)"
          else "${activeSkin.nameKo} · ${blurIntensity.labelKo} (${blurIntensity.blurRadiusDp.toInt()}dp)",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary,
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp),
      )

      // Blur Intensity Toggle Section
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.BlurOn, contentDescription = null, tint = previewAccent, modifier = Modifier.size(20.dp))
          Text(
            text = if (isEn) "Blur Intensity" else "글래스 블러 강도",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
        }
        Row(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(CircleShape)
              .background(themeColors.glassSurface)
              .border(0.8.dp, themeColors.glassBorder, CircleShape)
              .clickable { themeController.cycleBlurIntensity() }
              .padding(horizontal = 14.dp, vertical = 10.dp)
              .testTag("theme_cycle_blur_button"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isEn) "Cycle Blur" else "블러 전환",
            style = MaterialTheme.typography.labelLarge,
            color = previewAccent,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        GlassBlurIntensity.entries.forEach { level ->
          val selected = level == blurIntensity
          Column(
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                  if (selected) previewAccent.copy(alpha = 0.24f) else themeColors.glassSurface,
                )
                .border(
                  width = if (selected) 1.2.dp else 0.8.dp,
                  color = if (selected) previewAccent else themeColors.glassBorder,
                  shape = RoundedCornerShape(14.dp),
                )
                .clickable { onSelectBlurIntensity(level) }
                .padding(horizontal = 6.dp, vertical = 8.dp)
                .testTag("blur_intensity_${level.name.lowercase()}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Text(
              text = if (isEn) level.labelEn else level.labelKo,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              color = if (selected) Color.White else TextPrimary,
              maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
              text = "${level.blurRadiusDp.toInt()}dp",
              style = MaterialTheme.typography.labelSmall,
              color = if (selected) previewAccent else TextSecondary,
            )
          }
        }
      }

      Spacer(Modifier.height(10.dp))

      // Glassmorphic Color Palettes Section
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Rounded.Palette, contentDescription = null, tint = previewAccent, modifier = Modifier.size(20.dp))
          Text(
            text = if (isEn) "Glassmorphic Palettes" else "글래스 컬러 팔레트",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
        }
        Row(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(CircleShape)
              .background(themeColors.glassSurface)
              .border(0.8.dp, themeColors.glassBorder, CircleShape)
              .clickable { themeController.cyclePalette() }
              .padding(horizontal = 14.dp, vertical = 10.dp)
              .testTag("theme_cycle_palette_button"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isEn) "Next Palette" else "다음 팔레트",
            style = MaterialTheme.typography.labelLarge,
            color = previewAccent,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
        modifier = Modifier.height(176.dp),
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
