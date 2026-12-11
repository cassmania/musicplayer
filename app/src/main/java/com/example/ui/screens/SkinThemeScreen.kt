package com.example.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import com.example.data.CUSTOM_THEME_PREFIX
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
  onSaveCustomTheme: (SkinThemeModel) -> Unit = {},
  onDeleteCustomTheme: (String) -> Unit = {},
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
              val pills = if (isEn) listOf("Home", "Songs", "Queue") else listOf("홈", "노래", "대기열")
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

      // 팔레트: 높이 고정 그리드를 쓰지 않고 줄 단위로 펼친다(화면 전체가 스크롤되므로 몇 개든 잘리지 않음)
      var editing by remember { mutableStateOf<SkinThemeModel?>(null) }
      var creating by remember { mutableStateOf(false) }
      // 기본 팔레트 / 맥OS 새 템플릿 / 내 테마·추가 테마 로 나눠 보여 준다(마지막 칸 = 새 테마 만들기)
      val builtinIds = remember { com.example.model.BuiltinCatalog.defaultSkins.map { it.id }.toSet() }
      val macIds = remember { com.example.model.BuiltinCatalog.macTemplates.map { it.id }.toSet() }
      val classicCards = state.skins.filter { it.id in builtinIds && it.id !in macIds }
      val macCards = state.skins.filter { it.id in macIds }
      val myCards: List<SkinThemeModel?> = state.skins.filter { it.id !in builtinIds } + listOf<SkinThemeModel?>(null)
      val sections =
        listOf(
          (if (isEn) "Classic palettes · ${classicCards.size}" else "기본 팔레트 · ${classicCards.size}종") to classicCards,
          (if (isEn) "macOS glass templates · ${macCards.size}" else "맥OS 유리 템플릿 · ${macCards.size}종") to macCards,
          (if (isEn) "My themes" else "내 테마") to myCards,
        )
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        sections.forEach { (title, cards) ->
          if (cards.isEmpty()) return@forEach
          Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp),
          )
          if (cards === macCards) {
            Text(
              text = if (isEn) "Each template also sets its own glass blur." else "템플릿마다 유리 흐림도 함께 바뀌어요.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              modifier = Modifier.padding(start = 2.dp),
            )
          }
          cards.chunked(3).forEach { rowItems ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
              rowItems.forEach { skin ->
                Box(Modifier.weight(1f)) {
                  if (skin == null) {
                    NewThemeCard(isEn = isEn, onClick = { creating = true })
                  } else {
                    SkinCard(
                      skin = skin,
                      selected = skin.id == activeSkin.id,
                      isEn = isEn,
                      onClick = { onSelectSkin(skin.id) },
                      onEdit = if (skin.id.startsWith(CUSTOM_THEME_PREFIX)) ({ editing = skin }) else null,
                    )
                  }
                }
              }
              repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
          }
        }
      }
      if (creating || editing != null) {
        CustomThemeEditorDialog(
          initial = editing ?: activeSkin,
          isNew = editing == null,
          isEn = isEn,
          onDismiss = {
            creating = false
            editing = null
          },
          onSave = {
            onSaveCustomTheme(it)
            creating = false
            editing = null
          },
          onDelete = editing?.let { e -> { onDeleteCustomTheme(e.id); editing = null } },
        )
      }
    }
  }
}

@Composable
private fun SkinCard(
  skin: SkinThemeModel,
  selected: Boolean,
  isEn: Boolean,
  onClick: () -> Unit,
  onEdit: (() -> Unit)?,
) {
  val shape = RoundedCornerShape(16.dp)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(Color.White.copy(alpha = 0.06f))
        .border(if (selected) 2.dp else 0.8.dp, if (selected) Color.White else Color.White.copy(alpha = 0.16f), shape)
        .clickable(onClick = onClick)
        .padding(8.dp)
        .testTag("skin_swatch_${skin.id}"),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(56.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(Brush.linearGradient(listOf(parseHexColor(skin.swatchStartHex), parseHexColor(skin.swatchEndHex)))),
    ) {
      Box(
        Modifier
          .align(Alignment.BottomEnd)
          .padding(6.dp)
          .size(16.dp)
          .clip(CircleShape)
          .background(parseHexColor(skin.accentHex)),
      )
      if (selected) {
        Icon(
          Icons.Rounded.Check,
          contentDescription = if (isEn) "Selected" else "사용 중",
          tint = Color.White,
          modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(18.dp),
        )
      }
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = if (isEn) skin.nameEn else skin.nameKo,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        maxLines = 2,
        modifier = Modifier.weight(1f),
      )
      if (onEdit != null) {
        Box(
          modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onEdit),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.Edit, contentDescription = if (isEn) "Edit theme" else "테마 고치기", tint = Color.White, modifier = Modifier.size(16.dp))
        }
      }
    }
  }
}

@Composable
private fun NewThemeCard(isEn: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .border(1.dp, Color.White.copy(alpha = 0.35f), shape)
        .clickable(onClick = onClick)
        .padding(8.dp)
        .testTag("skin_new_custom"),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
      Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
    }
    Spacer(Modifier.height(6.dp))
    Text(if (isEn) "New theme" else "나만의 테마 만들기", style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 2)
  }
}

private fun Color.toHexRgb(): String = String.format("#%06X", 0xFFFFFF and toArgb())

private fun hsvOf(c: Color): FloatArray = FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }

private val QUICK_COLORS =
  listOf(
    "#000000", "#1C1C1E", "#3A3A3C", "#8E8E93", "#E5E5EA", "#FFFFFF",
    "#FF3B30", "#FF9500", "#FFCC00", "#34C759", "#00C7BE", "#30B0C7",
    "#007AFF", "#5856D6", "#AF52DE", "#FF2D55", "#A2845E", "#0B3B33",
  )

/** 직접 만드는 테마: 위쪽·아래쪽 배경과 강조색을 고른다(빠른 색 + 색상·채도·밝기). */
@Composable
private fun CustomThemeEditorDialog(
  initial: SkinThemeModel,
  isNew: Boolean,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onSave: (SkinThemeModel) -> Unit,
  onDelete: (() -> Unit)?,
) {
  var name by remember { mutableStateOf(if (isNew) (if (isEn) "My Theme" else "나만의 테마") else initial.nameKo) }
  val colors = remember { mutableStateListOf(parseHexColor(initial.topGradientHex), parseHexColor(initial.bottomGradientHex), parseHexColor(initial.accentHex)) }
  var target by remember { mutableStateOf(0) }
  var photoPath by remember { mutableStateOf(initial.photoPath?.takeIf { initial.id.startsWith(CUSTOM_THEME_PREFIX) }) }
  var photoBusy by remember { mutableStateOf(false) }
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  // 내 사진으로 테마: 사진을 앱 안에 줄여 복사하고, 사진에서 색을 뽑아(Rust) 배경·강조색을 채운다
  val pickPhoto =
    androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
      if (uri == null) return@rememberLauncherForActivityResult
      photoBusy = true
      scope.launch {
        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { importThemePhoto(ctx, uri) }
        photoBusy = false
        res?.let { (path, pal) ->
          photoPath = path
          if (pal.size >= 2) {
            val dom = Color(pal[0])
            colors[0] = lerp(Color.Black, dom, 0.55f)
            colors[1] = lerp(Color.Black, dom, 0.18f)
            val v = hsvOf(Color(pal[1]))
            colors[2] = Color.hsv(v[0], v[1].coerceAtLeast(0.45f), v[2].coerceAtLeast(0.8f))
          }
        }
      }
    }
  val labels = if (isEn) listOf("Top", "Bottom", "Accent") else listOf("위쪽 배경", "아래쪽 배경", "강조색")
  val hsv = hsvOf(colors[target])
  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isNew) (if (isEn) "New Theme" else "나만의 테마 만들기") else (if (isEn) "Edit Theme" else "테마 고치기")) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        androidx.compose.material3.OutlinedTextField(
          value = name,
          onValueChange = { name = it.take(24) },
          label = { Text(if (isEn) "Name" else "이름") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          androidx.compose.material3.OutlinedButton(
            onClick = { pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !photoBusy,
            modifier = Modifier.weight(1f),
          ) { Text(if (photoBusy) (if (isEn) "Reading…" else "사진 읽는 중…") else (if (isEn) "Use my photo" else "내 사진으로 만들기"), maxLines = 1) }
          if (photoPath != null) {
            androidx.compose.material3.TextButton(onClick = { photoPath = null }) { Text(if (isEn) "Remove photo" else "사진 빼기") }
          }
        }
        // 미리보기
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(if (photoPath != null) 150.dp else 90.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(Brush.verticalGradient(listOf(colors[0], colors[1]))),
          contentAlignment = Alignment.Center,
        ) {
          photoPath?.let { p ->
            coil.compose.AsyncImage(
              model = java.io.File(p),
              contentDescription = null,
              contentScale = androidx.compose.ui.layout.ContentScale.Crop,
              modifier = Modifier.matchParentSize(),
            )
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.4f)))
          }
          Box(Modifier.size(width = 120.dp, height = 34.dp).clip(CircleShape).background(colors[2]), contentAlignment = Alignment.Center) {
            Text(if (isEn) "Accent" else "강조색", color = Color.White, style = MaterialTheme.typography.labelLarge)
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          labels.forEachIndexed { i, l ->
            val on = i == target
            Row(
              modifier =
                Modifier
                  .weight(1f)
                  .heightIn(min = 44.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(if (on) Color.White else Color.White.copy(alpha = 0.08f))
                  .clickable { target = i }
                  .padding(horizontal = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Box(Modifier.size(12.dp).clip(CircleShape).background(colors[i]).border(0.8.dp, Color.Gray, CircleShape))
              Spacer(Modifier.width(4.dp))
              Text(l, color = if (on) Color.Black else Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
          }
        }
        QUICK_COLORS.chunked(6).forEach { row ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            row.forEach { hex ->
              val c = parseHexColor(hex)
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(c)
                    .border(if (c.toHexRgb() == colors[target].toHexRgb()) 2.dp else 0.8.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    .clickable { colors[target] = c },
              )
            }
          }
        }
        listOf(
          Triple(if (isEn) "Hue" else "색상", 0, 360f),
          Triple(if (isEn) "Saturation" else "채도", 1, 1f),
          Triple(if (isEn) "Brightness" else "밝기", 2, 1f),
        ).forEach { (label, idx, max) ->
          Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
          androidx.compose.material3.Slider(
            value = hsv[idx],
            onValueChange = { v ->
              val h = hsvOf(colors[target])
              h[idx] = v
              colors[target] = Color.hsv(h[0].coerceIn(0f, 360f), h[1].coerceIn(0f, 1f), h[2].coerceIn(0f, 1f))
            },
            valueRange = 0f..max,
          )
        }
        if (onDelete != null) {
          androidx.compose.material3.TextButton(onClick = onDelete) {
            Text(if (isEn) "Delete this theme" else "이 테마 지우기", color = Color(0xFFFF6B6B))
          }
        }
      }
    },
    confirmButton = {
      androidx.compose.material3.TextButton(
        enabled = name.isNotBlank(),
        onClick = {
          val top = colors[0]
          val bottom = colors[1]
          val accent = colors[2]
          val mid = Color((top.red + accent.red) / 2f, (top.green + accent.green) / 2f, (top.blue + accent.blue) / 2f)
          onSave(
            SkinThemeModel(
              id = if (isNew || !initial.id.startsWith(CUSTOM_THEME_PREFIX)) CUSTOM_THEME_PREFIX + System.currentTimeMillis() else initial.id,
              nameKo = name.trim(),
              nameEn = name.trim(),
              topGradientHex = top.toHexRgb(),
              bottomGradientHex = bottom.toHexRgb(),
              swatchStartHex = mid.toHexRgb(),
              swatchEndHex = top.toHexRgb(),
              accentHex = accent.toHexRgb(),
              photoPath = photoPath,
            ),
          )
        },
      ) { Text(if (isEn) "Save" else "저장") }
    },
    dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "취소") } },
  )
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
/** 고른 사진을 앱 안(files/theme-photos)에 긴 변 1280px JPEG 로 줄여 복사하고 색을 뽑는다. */
private fun importThemePhoto(ctx: android.content.Context, uri: android.net.Uri): Pair<String, IntArray>? =
  runCatching {
    val cr = ctx.contentResolver
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
    val bmp =
      cr.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
      } ?: return@runCatching null
    val dir = java.io.File(ctx.filesDir, "theme-photos").apply { mkdirs() }
    val out = java.io.File(dir, "photo_${System.currentTimeMillis()}.jpg")
    val tmp = java.io.File(dir, out.name + ".tmp")
    tmp.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
    tmp.renameTo(out)
    // 색 뽑기는 작은 그림으로 충분(64x64)
    val small = android.graphics.Bitmap.createScaledBitmap(bmp, 64, 64, true)
    val px = IntArray(64 * 64)
    small.getPixels(px, 0, 64, 0, 0, 64, 64)
    if (small !== bmp) small.recycle()
    bmp.recycle()
    out.absolutePath to com.example.rust.RustAudioBridge.extractPalette(px)
  }.getOrNull()
