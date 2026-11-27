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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.runtime.setValue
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
) {
  val skin = LocalMacAmpSkin.current
  var showManualSearchDialog by remember { mutableStateOf(false) }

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
                  lyricsState.isSynced -> "LRC"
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
            text = track?.let { "${it.title} · ${it.artist}" } ?: "MacAmp",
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
                text = if (isEn) "Fetching synced LRC lyrics..." else "싱크 가사(LRC)를 불러오는 중...",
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
              OverlaySyncedLyricsList(
                lines = lyricsState.lines,
                isSynced = lyricsState.isSynced,
                sourceLabel = "${lyricsState.matchedTitle} · ${lyricsState.matchedArtist} (${lyricsState.sourceLabel})",
                trackId = lyricsState.trackId,
                positionMs = positionMs,
                accentColor = skin.accent,
                isVisible = visible,
                isEn = isEn,
                onSeek = onSeek,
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

@Composable
private fun OverlaySyncedLyricsList(
  lines: List<LyricLine>,
  isSynced: Boolean,
  sourceLabel: String,
  trackId: String,
  positionMs: Long,
  accentColor: Color,
  isVisible: Boolean,
  isEn: Boolean,
  onSeek: (Long) -> Unit,
) {
  val listState = rememberLazyListState()
  val activeIndex =
    remember(lines, positionMs, isSynced) {
      if (isSynced) LrcParser.findActiveLineIndex(lines, positionMs) else -1
    }

  LaunchedEffect(activeIndex, trackId, isVisible) {
    if (isSynced && isVisible && activeIndex >= 0 && !listState.isScrollInProgress) {
      listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
    }
  }

  LazyColumn(
    state = listState,
    contentPadding = PaddingValues(vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
    modifier = Modifier.fillMaxSize().testTag("lyrics_overlay_list"),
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
          isSynced && isPast -> TextSecondary.copy(alpha = 0.42f)
          isSynced -> TextSecondary.copy(alpha = 0.72f)
          else -> TextPrimary.copy(alpha = 0.92f)
        }
      val textColor by animateColorAsState(
        targetValue = targetTextColor,
        animationSpec = tween(220),
        label = "overlay_lyric_text_color",
      )
      val rowBg by animateColorAsState(
        targetValue = if (isActive) accentColor.copy(alpha = 0.24f) else Color.Transparent,
        animationSpec = tween(220),
        label = "overlay_lyric_bg",
      )
      val scale by animateFloatAsState(
        targetValue = if (isActive) 1.02f else 0.98f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "overlay_lyric_scale",
      )

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
            }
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

    item(key = "overlay_lyrics_source") {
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
