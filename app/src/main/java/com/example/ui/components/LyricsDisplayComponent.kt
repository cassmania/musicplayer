package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.lyrics.LrcParser
import com.example.model.LyricLine
import com.example.model.LyricsState
import com.example.model.TrackItem
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Floating live synced-LRC caption pill anchored on the playback artwork stage when the
 * full lyrics overlay is collapsed.
 */
@Composable
fun SyncedLyricsHeadlinePill(
  lyricsState: LyricsState,
  positionMs: Long,
  isEn: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val loaded = lyricsState as? LyricsState.Loaded
  val activeText =
    remember(loaded, positionMs) {
      when {
        loaded == null -> null
        loaded.isSynced && loaded.lines.isNotEmpty() -> {
          val idx = LrcParser.findActiveLineIndex(loaded.lines, positionMs)
          loaded.lines.getOrNull(idx)?.text ?: loaded.lines.firstOrNull()?.text
        }
        loaded.lines.isNotEmpty() -> loaded.lines.firstOrNull()?.text
        else -> null
      }
    }

  AnimatedVisibility(
    visible = activeText != null || lyricsState is LyricsState.Loading,
    enter = fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 2 },
    exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
    modifier = modifier,
  ) {
    Row(
      modifier =
        Modifier
          .clip(CircleShape)
          .background(Color(0xCC0D1018))
          .border(0.8.dp, skin.glassBorder, CircleShape)
          .clickable(onClick = onClick)
          .padding(horizontal = 14.dp, vertical = 8.dp)
          .testTag("now_playing_lyrics_caption_pill"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Lyrics,
        contentDescription = null,
        tint = skin.accent,
        modifier = Modifier.size(16.dp),
      )
      AnimatedContent(
        targetState = activeText ?: if (isEn) "Fetching synced lyrics..." else "싱크 가사 불러오는 중...",
        transitionSpec = {
          (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
            (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 3 })
        },
        label = "caption_lyric_line",
      ) { lineText ->
        Text(
          text = lineText,
          style = MaterialTheme.typography.labelLarge,
          color = Color.White,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/**
 * Full frosted glassmorphic LRC lyric-display overlay for the playback screen, with smooth
 * show/hide transitions, auto-scrolling synced line highlights, tap-to-seek, LRCLIB search,
 * and local .lrc file loading.
 */
@Composable
fun SyncedLyricsOverlay(
  visible: Boolean,
  track: TrackItem?,
  lyricsState: LyricsState,
  positionMs: Long,
  isEn: Boolean,
  onSeek: (Long) -> Unit,
  onRefreshLyrics: (customTitle: String?, customArtist: String?) -> Unit,
  onLoadLrcFile: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  onSaveLyrics: (String) -> Unit = {},
) {
  val skin = LocalMacAmpSkin.current
  var showManualSearchDialog by remember { mutableStateOf(false) }
  var showEditDialog by remember { mutableStateOf(false) }

  AnimatedVisibility(
    visible = visible,
    enter =
      fadeIn(animationSpec = tween(260)) +
        scaleIn(initialScale = 0.96f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
    exit =
      fadeOut(animationSpec = tween(200)) +
        scaleOut(targetScale = 0.96f, animationSpec = tween(200)),
    modifier = modifier,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .clip(SquircleShapeLarge)
          .background(
            Brush.verticalGradient(
              colors = listOf(
                skin.sheetContainerColor.copy(alpha = 0.94f),
                skin.bottomGradient.copy(alpha = 0.95f),
              ),
            ),
          )
          .border(1.dp, skin.glassBorder, SquircleShapeLarge)
          .padding(horizontal = 14.dp, vertical = 12.dp)
          .testTag("lyrics_playback_overlay"),
    ) {
      // Overlay Header Toolbar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = Icons.Rounded.Lyrics,
          contentDescription = null,
          tint = skin.accent,
          modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = if (isEn) "Synced Lyrics" else "실시간 가사",
              style = MaterialTheme.typography.titleSmall,
              color = TextPrimary,
              fontWeight = FontWeight.Bold,
            )
            if (lyricsState is LyricsState.Loaded) {
              val tagText =
                when {
                  lyricsState.isInstrumental -> if (isEn) "INSTRUMENTAL" else "연주곡"
                  lyricsState.sourceLabel.contains("ID3", ignoreCase = true) ->
                    if (lyricsState.isSynced) "ID3 SYNCED" else "ID3 TAG"
                  lyricsState.isSynced -> "SYNCED"
                  else -> "PLAIN"
                }
              Box(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .background(skin.accent.copy(alpha = 0.22f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
              ) {
                Text(
                  text = tagText,
                  style = MaterialTheme.typography.labelSmall,
                  color = skin.accent,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
          Text(
            text = track?.let { "${it.title} · ${it.artist}" }
              ?: if (isEn) "Coupang Music Player" else "쿠팡 뮤직 플레이어",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        IconButton(
          onClick = onLoadLrcFile,
          enabled = track != null,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_overlay_load_lrc"),
        ) {
          Icon(
            imageVector = Icons.Rounded.FileOpen,
            contentDescription = if (isEn) "Load local .lrc file" else "로컬 .lrc 파일 불러오기",
            tint = TextPrimary,
          )
        }
        IconButton(
          onClick = { showEditDialog = true },
          enabled = track != null && lyricsState !is LyricsState.Loading,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_overlay_edit"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Edit,
            contentDescription = if (isEn) "Edit lyrics" else "가사 수정",
            tint = TextPrimary,
          )
        }
        IconButton(
          onClick = { showManualSearchDialog = true },
          enabled = track != null,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_overlay_search"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = if (isEn) "Search lyrics" else "가사 검색",
            tint = TextPrimary,
          )
        }
        IconButton(
          onClick = { onRefreshLyrics(null, null) },
          enabled = track != null && lyricsState !is LyricsState.Loading,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_overlay_refresh"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = if (isEn) "Refresh lyrics" else "새로고침",
            tint = TextPrimary,
          )
        }
        IconButton(
          onClick = onDismiss,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("lyrics_overlay_close"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = if (isEn) "Close lyrics overlay" else "가사 오버레이 닫기",
            tint = TextPrimary,
          )
        }
      }

      Spacer(Modifier.height(8.dp))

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
              modifier = Modifier.padding(16.dp),
            ) {
              CircularProgressIndicator(
                color = skin.accent,
                strokeWidth = 3.dp,
                modifier = Modifier.size(34.dp),
              )
              Text(
                text =
                  if (isEn) "Reading embedded ID3 tags & synced lyrics..."
                  else "내장 ID3 태그 및 싱크 가사를 불러오는 중...",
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
                modifier = Modifier.padding(20.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.GraphicEq,
                  contentDescription = null,
                  tint = skin.accent,
                  modifier = Modifier.size(40.dp),
                )
                Text(
                  text = if (isEn) "Instrumental Track" else "연주곡 (가사 없음)",
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
                  fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  FilledTonalButton(onClick = onLoadLrcFile) {
                    Text(if (isEn) "Load .LRC" else ".LRC 불러오기")
                  }
                  OutlinedButton(onClick = { showManualSearchDialog = true }) {
                    Text(if (isEn) "Search" else "검색")
                  }
                }
              }
            } else {
              SyncedLyricsViewport(
                lines = lyricsState.lines,
                isSynced = lyricsState.isSynced,
                sourceLabel = "${lyricsState.matchedTitle} · ${lyricsState.matchedArtist} (${lyricsState.sourceLabel})",
                trackId = lyricsState.trackId,
                positionMs = positionMs,
                accentColor = skin.accent,
                isVisible = visible,
                isEn = isEn,
                onSeek = onSeek,
                listTestTag = "lyrics_overlay_list",
              )
            }
          }

          is LyricsState.NotFound -> {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(20.dp),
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
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onLoadLrcFile) {
                  Text(if (isEn) "Load .LRC" else ".LRC 불러오기")
                }
                OutlinedButton(onClick = { showManualSearchDialog = true }) {
                  Text(if (isEn) "Search" else "직접 검색")
                }
              }
            }
          }

          is LyricsState.Error -> {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.padding(20.dp),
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
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onRefreshLyrics(null, null) }) {
                  Text(if (isEn) "Retry" else "다시 시도")
                }
                OutlinedButton(onClick = onLoadLrcFile) {
                  Text(if (isEn) "Load .LRC" else ".LRC 파일")
                }
              }
            }
          }
        }
      }
    }
  }

  if (showEditDialog) {
    LyricsEditDialog(
      lyricsState = lyricsState,
      isEn = isEn,
      onDismiss = { showEditDialog = false },
      onSave = { showEditDialog = false; onSaveLyrics(it) },
    )
  }

  if (showManualSearchDialog) {
    OverlayLyricsSearchDialog(
      initialTitle = track?.title.orEmpty(),
      initialArtist = track?.artist.orEmpty(),
      isEn = isEn,
      onDismiss = { showManualSearchDialog = false },
      onSearch = { title, artist ->
        showManualSearchDialog = false
        onRefreshLyrics(title, artist)
      },
    )
  }
}

/**
 * Reusable synchronized lyrics viewport that centers the active lyric line in time with playback,
 * animates per-line progress, supports tap-to-seek, and pauses auto-follow cleanly when the user
 * drags manually (with a quick "Sync to Playing" pill and idle resume).
 */
@Composable
fun SyncedLyricsViewport(
  lines: List<LyricLine>,
  isSynced: Boolean,
  sourceLabel: String,
  trackId: String,
  positionMs: Long,
  accentColor: Color,
  isVisible: Boolean,
  isEn: Boolean,
  onSeek: (Long) -> Unit,
  listTestTag: String = "lyrics_lazy_column",
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  val density = LocalDensity.current
  val defaultCenterOffsetPx = with(density) { 110.dp.roundToPx() }
  var autoFollowEnabled by remember(trackId) { mutableStateOf(true) }

  val activeIndex =
    remember(lines, positionMs, isSynced) {
      if (isSynced) LrcParser.findActiveLineIndex(lines, positionMs) else -1
    }

  val activeLineProgress =
    remember(lines, activeIndex, positionMs, isSynced) {
      if (isSynced && activeIndex >= 0) {
        LrcParser.lineProgressFraction(lines, activeIndex, positionMs)
      } else {
        0f
      }
    }

  LaunchedEffect(listState.interactionSource, trackId) {
    listState.interactionSource.interactions.collect { interaction ->
      if (interaction is DragInteraction.Start) {
        autoFollowEnabled = false
      }
    }
  }

  LaunchedEffect(autoFollowEnabled, listState.isScrollInProgress, trackId) {
    if (!autoFollowEnabled && !listState.isScrollInProgress && isSynced) {
      delay(5500L)
      autoFollowEnabled = true
    }
  }

  suspend fun scrollToCenterActive(idx: Int) {
    if (idx !in lines.indices) return
    val layoutInfo = listState.layoutInfo
    val viewportH = layoutInfo.viewportSize.height
    val itemH =
      layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }?.size
        ?: layoutInfo.visibleItemsInfo.firstOrNull()?.size
        ?: 0
    val centerOffset =
      if (viewportH > 0 && itemH > 0) {
        -((viewportH - itemH) / 2).coerceAtLeast(0)
      } else {
        -defaultCenterOffsetPx
      }
    listState.animateScrollToItem(idx, scrollOffset = centerOffset)
  }

  LaunchedEffect(activeIndex, trackId, isVisible, autoFollowEnabled) {
    if (isSynced && isVisible && autoFollowEnabled && activeIndex >= 0 && !listState.isScrollInProgress) {
      scrollToCenterActive(activeIndex)
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      contentPadding = PaddingValues(top = 18.dp, bottom = 52.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.fillMaxSize().testTag(listTestTag),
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
            isSynced && isPast -> TextSecondary.copy(alpha = 0.44f)
            isSynced -> TextSecondary.copy(alpha = 0.74f)
            else -> TextPrimary.copy(alpha = 0.92f)
          }
        val textColor by animateColorAsState(
          targetValue = targetTextColor,
          animationSpec = tween(220),
          label = "synced_lyric_text_color",
        )
        val rowBg by animateColorAsState(
          targetValue = if (isActive) accentColor.copy(alpha = 0.24f) else Color.Transparent,
          animationSpec = tween(220),
          label = "synced_lyric_bg",
        )
        val scale by animateFloatAsState(
          targetValue = if (isActive) 1.02f else 0.985f,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          label = "synced_lyric_scale",
        )

        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .graphicsLayer {
                scaleX = scale
                scaleY = scale
              }
              .clip(SquircleShapeSmall)
              .background(rowBg)
              .then(
                if (isActive) {
                  Modifier.border(0.8.dp, accentColor.copy(alpha = 0.45f), SquircleShapeSmall)
                } else {
                  Modifier
                },
              )
              .clickable(enabled = line.timestampMs != null) {
                line.timestampMs?.let { ts ->
                  autoFollowEnabled = true
                  onSeek(ts)
                }
              }
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("synced_lyric_line_$index"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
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
          if (isActive) {
            Spacer(Modifier.height(6.dp))
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(3.dp)
                  .clip(RoundedCornerShape(2.dp))
                  .background(Color.White.copy(alpha = 0.14f)),
            ) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth(activeLineProgress.coerceIn(0.04f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentColor),
              )
            }
          }
        }
      }

      item(key = "lyrics_attribution_footer") {
        Spacer(Modifier.height(6.dp))
        Text(
          text = if (isEn) "Source: $sourceLabel" else "출처: $sourceLabel",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary.copy(alpha = 0.65f),
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
      }
    }

    AnimatedVisibility(
      visible = isSynced && !autoFollowEnabled && activeIndex >= 0,
      enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
      exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { it / 2 },
      modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
    ) {
      Row(
        modifier =
          Modifier
            .heightIn(min = 48.dp)
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(Color(0xE6141926))
            .border(0.9.dp, accentColor.copy(alpha = 0.7f), CircleShape)
            .clickable {
              autoFollowEnabled = true
              scope.launch { scrollToCenterActive(activeIndex) }
            }
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("lyrics_resync_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.MyLocation,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = if (isEn) "Sync to Playing" else "현재 위치로 동기화",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = Color.White,
        )
      }
    }
  }
}

/** 가사 직접 수정창. 싱크 가사는 [mm:ss.xx] 줄 그대로 보여 주고, 저장하면 곡별 가사 보관함에 덮어쓴다. */
@Composable
fun LyricsEditDialog(
  lyricsState: LyricsState,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  val initial =
    remember(lyricsState) {
      (lyricsState as? LyricsState.Loaded)?.lines.orEmpty().joinToString("\n") { l ->
        val t = l.timestampMs
        if (t == null) l.text
        else "[%02d:%02d.%02d]%s".format(t / 60000, (t / 1000) % 60, (t % 1000) / 10, l.text)
      }
    }
  var text by remember(initial) { mutableStateOf(initial) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "Edit Lyrics" else "가사 수정") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text =
            if (isEn) "Lines like [01:23.45]text keep the sync. Plain text is saved as normal lyrics."
            else "[01:23.45]글 모양의 줄은 싱크가 유지되고, 시간표 없이 쓰면 일반 가사로 저장됩니다.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = text,
          onValueChange = { text = it },
          modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 360.dp).testTag("lyrics_edit_input"),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSave(text) },
        enabled = text.isNotBlank(),
        modifier = Modifier.testTag("lyrics_edit_save"),
      ) { Text(if (isEn) "Save" else "저장") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "취소") } },
  )
}

@Composable
private fun OverlayLyricsSearchDialog(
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
    title = { Text(if (isEn) "Search Lyrics" else "가사 직접 검색") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            if (isEn) "Enter the track title and artist to search synced LRC lyrics."
            else "곡 제목과 아티스트를 입력하면 LRCLIB에서 싱크 가사를 검색합니다.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = titleInput,
          onValueChange = { titleInput = it },
          label = { Text(if (isEn) "Track Title" else "곡 제목") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = artistInput,
          onValueChange = { artistInput = it },
          label = { Text(if (isEn) "Artist (Optional)" else "아티스트 (선택)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = { onSearch(titleInput.trim(), artistInput.trim()) },
        enabled = titleInput.trim().isNotEmpty(),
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