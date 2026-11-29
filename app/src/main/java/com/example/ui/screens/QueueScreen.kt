package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.model.LanguageMode
import com.example.model.TrackItem
import com.example.playback.QueueEntry
import com.example.ui.components.MiniSpectrumBars
import com.example.ui.components.SeekHapticCue
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.dispatchSeekHaptic
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import kotlinx.coroutines.delay

@Composable
fun QueueScreen(
  state: MacAmpUiState,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  onToggleShuffle: () -> Unit,
  onToggleFavorite: (String) -> Unit,
  onPlayQueueIndex: (Int) -> Unit,
  onMoveQueueItem: (fromIndex: Int, toIndex: Int) -> Unit,
  onRemoveQueueItem: (index: Int) -> Unit,
  onClearUpcoming: () -> Unit,
  onPlayNext: (TrackItem) -> Unit,
  onAddToQueue: (TrackItem) -> Unit,
  onUndoRemove: () -> Unit = {},
  onDismissUndo: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = state.settings.language == LanguageMode.EN
  val playback = state.playback
  val currentEntry = playback.queueEntries.getOrNull(playback.currentQueueIndex)
  val currentTrack = currentEntry?.track ?: playback.currentTrack
  val upcomingEntries = playback.upcomingEntries
  val previousEntries = playback.previousEntries
  val upcomingDurationMs = upcomingEntries.sumOf { it.track.durationMs }
  val removedRecord = playback.lastRemovedQueueItem

  val listState = rememberLazyListState()
  val view = LocalView.current
  val hapticFeedback = LocalHapticFeedback.current
  val density = LocalDensity.current
  val autoScrollMarginPx = with(density) { 72.dp.toPx() }
  val maxAutoScrollStepPx = with(density) { 12.dp.toPx() }

  var isReorderEditMode by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showAddSongsDialog by remember { mutableStateOf(false) }

  var draggedEntryId by remember { mutableStateOf<Long?>(null) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  var autoScrollSpeedPx by remember { mutableFloatStateOf(0f) }

  val latestUpcoming by rememberUpdatedState(upcomingEntries)
  val upcomingBaseIndex by rememberUpdatedState(
    if (playback.queueEntries.isEmpty()) 0 else playback.currentQueueIndex + 1,
  )
  val latestOnMoveQueueItem by rememberUpdatedState(onMoveQueueItem)
  val latestOnRemoveQueueItem by rememberUpdatedState(onRemoveQueueItem)

  fun tryReorderStep(entryId: Long) {
    val currentList = latestUpcoming
    val curUpcomingIdx = currentList.indexOfFirst { it.instanceId == entryId }
    if (curUpcomingIdx < 0) {
      autoScrollSpeedPx = 0f
      return
    }
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val curInfo = visibleItems.firstOrNull { it.key == entryId }
    if (curInfo == null) {
      autoScrollSpeedPx = 0f
      return
    }
    val draggedCenter = curInfo.offset + curInfo.size / 2f + dragOffsetY
    val viewportStart = listState.layoutInfo.viewportStartOffset.toFloat()
    val viewportEnd = listState.layoutInfo.viewportEndOffset.toFloat()

    autoScrollSpeedPx =
      when {
        draggedCenter < viewportStart + autoScrollMarginPx && listState.canScrollBackward -> {
          val ratio = ((viewportStart + autoScrollMarginPx - draggedCenter) / autoScrollMarginPx).coerceIn(0.25f, 1f)
          -maxAutoScrollStepPx * ratio
        }
        draggedCenter > viewportEnd - autoScrollMarginPx && listState.canScrollForward -> {
          val ratio = ((draggedCenter - (viewportEnd - autoScrollMarginPx)) / autoScrollMarginPx).coerceIn(0.25f, 1f)
          maxAutoScrollStepPx * ratio
        }
        else -> 0f
      }

    val nextEntry = currentList.getOrNull(curUpcomingIdx + 1)
    val prevEntry = currentList.getOrNull(curUpcomingIdx - 1)
    val nextInfo = nextEntry?.let { n -> visibleItems.firstOrNull { it.key == n.instanceId } }
    val prevInfo = prevEntry?.let { p -> visibleItems.firstOrNull { it.key == p.instanceId } }

    val curQueueIdx = upcomingBaseIndex + curUpcomingIdx
    if (nextInfo != null && draggedCenter > nextInfo.offset + nextInfo.size / 2f) {
      latestOnMoveQueueItem(curQueueIdx, curQueueIdx + 1)
      dragOffsetY -= (nextInfo.offset - curInfo.offset)
      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
    } else if (prevInfo != null && draggedCenter < prevInfo.offset + prevInfo.size / 2f) {
      latestOnMoveQueueItem(curQueueIdx, curQueueIdx - 1)
      dragOffsetY += (curInfo.offset - prevInfo.offset)
      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
    }
  }

  LaunchedEffect(draggedEntryId) {
    val activeId = draggedEntryId ?: run {
      autoScrollSpeedPx = 0f
      return@LaunchedEffect
    }
    while (draggedEntryId == activeId) {
      val speed = autoScrollSpeedPx
      if (speed != 0f) {
        val consumed = listState.scrollBy(speed)
        if (consumed != 0f) {
          tryReorderStep(activeId)
        }
      }
      delay(16L)
    }
  }

  LaunchedEffect(removedRecord?.entry?.instanceId) {
    if (removedRecord != null) {
      delay(4500L)
      onDismissUndo()
    }
  }

  Box(modifier = modifier.fillMaxSize().navigationBarsPadding()) {
    Column(modifier = Modifier.fillMaxSize()) {
      SubScreenTopBar(
        title = if (isEn) "Playback Queue" else "재생 대기열",
        onBack = onBack,
        onGoHome = onGoHome,
        trailingContent = {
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
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .testTag("queue_shuffle_toggle_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Shuffle,
              contentDescription = if (isEn) "Toggle Shuffle" else "셔플 전환",
            )
          }
          if (upcomingEntries.isNotEmpty()) {
            IconButton(
              onClick = onClearUpcoming,
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("queue_clear_upcoming_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = if (isEn) "Clear upcoming queue" else "예정 대기열 비우기",
                tint = TextPrimary,
              )
            }
          }
        },
      )

      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("queue_lazy_list"),
        contentPadding =
          PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 6.dp,
            bottom = if (removedRecord != null) 88.dp else 28.dp,
          ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Current Playing Card (pinned section; maintains play state cleanly during queue edits)
        item(key = "now_playing_card") {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(SquircleShapeLarge)
                .background(skin.accent.copy(alpha = 0.14f))
                .border(1.dp, skin.accent.copy(alpha = 0.52f), SquircleShapeLarge)
                .padding(14.dp)
                .testTag("queue_now_playing_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (playback.isPlaying) {
                  MiniSpectrumBars(color = skin.accent)
                }
                Text(
                  text =
                    if (playback.isPlaying) {
                      if (isEn) "NOW PLAYING" else "현재 재생 중"
                    } else {
                      if (isEn) "PAUSED" else "일시 정지됨"
                    },
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = skin.accent,
                )
              }
              Text(
                text = "${formatDuration(playback.positionMs)} / ${formatDuration(playback.durationMs.coerceAtLeast(1L))}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              SquircleArtwork(track = currentTrack, size = 54.dp, cornerRadius = 14.dp)
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = currentTrack?.title ?: (if (isEn) "No Track Selected" else "재생 중인 곡 없음"),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    if (currentTrack != null) "${currentTrack.artist} · ${currentTrack.album}"
                    else if (isEn) "Select a song to start playing" else "재생할 곡을 선택하세요",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (currentTrack != null) {
                IconButton(
                  onClick = { onToggleFavorite(currentTrack.id) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector =
                      if (currentTrack.isFavorite) Icons.Rounded.Favorite
                      else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isEn) "Favorite" else "즐겨찾기",
                    tint = if (currentTrack.isFavorite) Color(0xFFFF4D6D) else TextSecondary,
                  )
                }
              }
              FilledIconButton(
                onClick = onPlayPause,
                colors =
                  IconButtonDefaults.filledIconButtonColors(
                    containerColor = skin.accent,
                    contentColor = Color.White,
                  ),
                modifier = Modifier.size(48.dp).testTag("queue_now_playing_play_pause"),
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
              IconButton(
                onClick = onNext,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("queue_now_playing_next"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.SkipNext,
                  contentDescription = if (isEn) "Next track" else "다음 곡",
                  tint = TextPrimary,
                )
              }
            }

            val progress =
              (playback.positionMs.toFloat() / playback.durationMs.coerceAtLeast(1L).toFloat())
                .coerceIn(0f, 1f)
            LinearProgressIndicator(
              progress = { progress },
              color = skin.accent,
              trackColor = Color.White.copy(alpha = 0.14f),
              strokeCap = StrokeCap.Round,
              modifier = Modifier.fillMaxWidth().height(3.dp),
            )
          }
        }

        // Shuffle mode notice so user understands active shuffle vs sequential queue order
        if (playback.shuffleEnabled) {
          item(key = "shuffle_notice") {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(SquircleShapeMedium)
                  .background(Color.White.copy(alpha = 0.08f))
                  .border(0.8.dp, skin.accent.copy(alpha = 0.35f), SquircleShapeMedium)
                  .clickable(onClick = onToggleShuffle)
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("queue_shuffle_notice"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                tint = skin.accent,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  if (isEn) "Shuffle is ON — Queue randomized & synced (Tap to restore order)"
                  else "셔플 켜짐 — 대기열 순서가 무작위로 동기화됨 (탭하면 원래 순서 복원)",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        // Up Next Header + Edit/Reorder + Add Songs
        item(key = "up_next_header") {
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (isEn) "Up Next (${upcomingEntries.size})"
                  else "다음 재생 예정 (${upcomingEntries.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
              )
              if (upcomingEntries.isNotEmpty()) {
                Text(
                  text =
                    if (isEn) "Remaining ${formatDuration(upcomingDurationMs)} · Drag to reorder or swipe to remove"
                    else "남은 시간 ${formatDuration(upcomingDurationMs)} · 드래그로 순서 변경 · 스와이프로 제거",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
            }
            Row(
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .clip(CircleShape)
                  .background(Color.White.copy(alpha = 0.09f))
                  .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                  .clickable { showAddSongsDialog = true }
                  .padding(horizontal = 12.dp, vertical = 8.dp)
                  .testTag("queue_add_songs_button"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = if (isEn) "Add songs to queue" else "대기열에 곡 추가",
                tint = skin.accent,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = if (isEn) "Add" else "추가",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
              )
            }
            if (upcomingEntries.size > 1) {
              Spacer(Modifier.width(8.dp))
              Row(
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(
                      if (isReorderEditMode) skin.accent.copy(alpha = 0.26f)
                      else Color.White.copy(alpha = 0.09f),
                    )
                    .border(
                      width = 0.8.dp,
                      color =
                        if (isReorderEditMode) skin.accent
                        else Color.White.copy(alpha = 0.16f),
                      shape = CircleShape,
                    )
                    .clickable { isReorderEditMode = !isReorderEditMode }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("queue_edit_mode_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector =
                    if (isReorderEditMode) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                  contentDescription = if (isEn) "Reorder mode" else "순서 편집",
                  tint = if (isReorderEditMode) Color.White else skin.accent,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text =
                    if (isReorderEditMode) {
                      if (isEn) "Done" else "완료"
                    } else {
                      if (isEn) "Edit" else "편집"
                    },
                  style = MaterialTheme.typography.labelLarge,
                  color = if (isReorderEditMode) Color.White else TextPrimary,
                )
              }
            }
          }
        }

        if (upcomingEntries.isEmpty()) {
          item(key = "empty_upcoming") {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(SquircleShapeLarge)
                  .background(Color.White.copy(alpha = 0.06f))
                  .border(0.8.dp, Color.White.copy(alpha = 0.12f), SquircleShapeLarge)
                  .padding(horizontal = 20.dp, vertical = 28.dp)
                  .testTag("queue_empty_upcoming"),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = skin.accent,
                modifier = Modifier.size(38.dp),
              )
              Text(
                text = if (isEn) "No upcoming songs in queue" else "다음 재생 예정 곡이 없습니다",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
              )
              Text(
                text =
                  if (isEn) "Add tracks from your library without interrupting the current song."
                  else "현재 재생 중인 곡을 멈추지 않고 라이브러리에서 곡을 추가할 수 있습니다.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
              Row(
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(skin.accent)
                    .clickable { showAddSongsDialog = true }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("queue_empty_add_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(
                  text = if (isEn) "Add Songs" else "곡 추가하기",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
              }
            }
          }
        } else {
          itemsIndexed(
            items = upcomingEntries,
            key = { _, entry -> entry.instanceId },
          ) { upcomingIndex, entry ->
            val queueIndex = upcomingBaseIndex + upcomingIndex
            val isDragged = draggedEntryId == entry.instanceId
            val canMoveUp = upcomingIndex > 0
            val canMoveDown = upcomingIndex < upcomingEntries.lastIndex
            val dragElevation by
              animateDpAsState(
                targetValue = if (isDragged) 14.dp else 0.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "queue_drag_elevation",
              )

            val dismissState =
              key(entry.instanceId) {
                rememberSwipeToDismissBoxState(
                  confirmValueChange = { targetValue ->
                    if (
                      targetValue == SwipeToDismissBoxValue.StartToEnd ||
                        targetValue == SwipeToDismissBoxValue.EndToStart
                    ) {
                      val liveUpcomingIdx =
                        latestUpcoming.indexOfFirst { it.instanceId == entry.instanceId }
                      if (liveUpcomingIdx >= 0) {
                        dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                        latestOnRemoveQueueItem(upcomingBaseIndex + liveUpcomingIdx)
                        true
                      } else {
                        false
                      }
                    } else {
                      false
                    }
                  },
                )
              }

            val rowTransformModifier =
              Modifier
                .fillMaxWidth()
                .then(if (!isDragged) Modifier.animateItem() else Modifier)
                .zIndex(if (isDragged) 2f else 0f)
                .graphicsLayer {
                  translationY = if (isDragged) dragOffsetY else 0f
                  scaleX = if (isDragged) 1.02f else 1f
                  scaleY = if (isDragged) 1.02f else 1f
                }

            val longPressDragModifier =
              Modifier.pointerInput(entry.instanceId) {
                detectDragGesturesAfterLongPress(
                  onDragStart = {
                    draggedEntryId = entry.instanceId
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
                  },
                  onDragEnd = {
                    if (draggedEntryId == entry.instanceId) {
                      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                    }
                    draggedEntryId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDragCancel = {
                    draggedEntryId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetY += dragAmount.y
                    tryReorderStep(entry.instanceId)
                  },
                )
              }

            val handleDragModifier =
              Modifier.pointerInput(entry.instanceId) {
                detectVerticalDragGestures(
                  onDragStart = {
                    draggedEntryId = entry.instanceId
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
                  },
                  onDragEnd = {
                    if (draggedEntryId == entry.instanceId) {
                      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                    }
                    draggedEntryId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDragCancel = {
                    draggedEntryId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetY += dragAmount
                    tryReorderStep(entry.instanceId)
                  },
                )
              }

            SwipeToDismissBox(
              state = dismissState,
              gesturesEnabled = draggedEntryId == null,
              enableDismissFromStartToEnd = true,
              enableDismissFromEndToStart = true,
              modifier = rowTransformModifier,
              backgroundContent = {
                val targetState = dismissState.targetValue
                val bgColor by
                  animateColorAsState(
                    targetValue =
                      if (targetState == SwipeToDismissBoxValue.Settled) {
                        Color(0xFF8C1D18).copy(alpha = 0.25f)
                      } else {
                        Color(0xFFE53935).copy(alpha = 0.85f)
                      },
                    label = "swipe_dismiss_bg",
                  )
                val isSwipingFromStart =
                  dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                Box(
                  modifier =
                    Modifier
                      .fillMaxSize()
                      .clip(SquircleShapeMedium)
                      .background(bgColor)
                      .padding(horizontal = 18.dp),
                  contentAlignment = if (isSwipingFromStart) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.DeleteOutline,
                      contentDescription = null,
                      tint = Color.White,
                      modifier = Modifier.size(20.dp),
                    )
                    Text(
                      text = if (isEn) "Remove" else "제거",
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = Color.White,
                    )
                  }
                }
              },
            ) {
              UpcomingQueueRow(
                entry = entry,
                positionLabel = "${upcomingIndex + 1}",
                isEn = isEn,
                isDragged = isDragged,
                isEditMode = isReorderEditMode,
                canMoveUp = canMoveUp,
                canMoveDown = canMoveDown,
                accentColor = skin.accent,
                onPlayClick = { onPlayQueueIndex(queueIndex) },
                onMoveUp = {
                  if (canMoveUp) {
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
                    onMoveQueueItem(queueIndex, queueIndex - 1)
                  }
                },
                onMoveDown = {
                  if (canMoveDown) {
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
                    onMoveQueueItem(queueIndex, queueIndex + 1)
                  }
                },
                onRemove = {
                  dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                  onRemoveQueueItem(queueIndex)
                },
                dragHandleModifier = handleDragModifier,
                modifier =
                  longPressDragModifier
                    .shadow(dragElevation, SquircleShapeMedium)
                    .testTag("queue_upcoming_row_$upcomingIndex"),
              )
            }
          }
        }

        if (previousEntries.isNotEmpty()) {
          item(key = "history_toggle") {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(top = 8.dp)
                  .clip(SquircleShapeMedium)
                  .background(Color.White.copy(alpha = 0.05f))
                  .clickable { showHistory = !showHistory }
                  .padding(horizontal = 14.dp, vertical = 12.dp)
                  .testTag("queue_toggle_history_button"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text =
                  if (isEn) "Played Earlier (${previousEntries.size})"
                  else "이전 재생 곡 (${previousEntries.size})",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
              )
              Icon(
                imageVector = if (showHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = TextSecondary,
              )
            }
          }

          if (showHistory) {
            itemsIndexed(
              items = previousEntries,
              key = { _, entry -> entry.instanceId },
            ) { prevIndex, entry ->
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(SquircleShapeMedium)
                    .background(Color.White.copy(alpha = 0.04f))
                    .clickable { onPlayQueueIndex(prevIndex) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                SquircleArtwork(track = entry.track, size = 42.dp, cornerRadius = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = entry.track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = entry.track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(
                  onClick = { onRemoveQueueItem(prevIndex) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = if (isEn) "Remove from history" else "목록에서 제거",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    AnimatedVisibility(
      visible = removedRecord != null,
      enter = fadeIn() + slideInVertically { it / 2 },
      exit = fadeOut() + slideOutVertically { it / 2 },
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
      removedRecord?.let { record ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .shadow(16.dp, CircleShape)
              .clip(CircleShape)
              .background(Color(0xFF192030).copy(alpha = 0.96f))
              .border(1.dp, skin.accent.copy(alpha = 0.55f), CircleShape)
              .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
              .testTag("queue_undo_banner"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = null,
            tint = skin.accent,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(10.dp))
          Text(
            text =
              if (isEn) "Removed \"${record.entry.track.title}\""
              else "'${record.entry.track.title}' 제거됨",
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = {
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
              onUndoRemove()
            },
            modifier = Modifier.heightIn(min = 48.dp).testTag("queue_undo_button"),
          ) {
            Text(
              text = if (isEn) "UNDO" else "실행 취소",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = skin.accent,
            )
          }
          IconButton(
            onClick = onDismissUndo,
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = if (isEn) "Dismiss" else "닫기",
              tint = TextSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
    }
  }

  if (showAddSongsDialog) {
    AddSongsToQueueDialog(
      tracks = state.tracks,
      isEn = isEn,
      accentColor = skin.accent,
      onDismiss = { showAddSongsDialog = false },
      onPlayNext = { track ->
        onPlayNext(track)
        showAddSongsDialog = false
      },
      onAddToEnd = { track ->
        onAddToQueue(track)
        showAddSongsDialog = false
      },
    )
  }
}

@Composable
private fun UpcomingQueueRow(
  entry: QueueEntry,
  positionLabel: String,
  isEn: Boolean,
  isDragged: Boolean,
  isEditMode: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  accentColor: Color,
  onPlayClick: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  onRemove: () -> Unit,
  dragHandleModifier: Modifier,
  modifier: Modifier = Modifier,
) {
  val bg =
    if (isDragged) Color(0xFF1F2636)
    else Color.White.copy(alpha = 0.06f)
  val borderColor =
    if (isDragged) accentColor
    else Color.White.copy(alpha = 0.1f)

  val customA11yActions =
    buildList {
      if (canMoveUp) {
        add(
          CustomAccessibilityAction(label = if (isEn) "Move up" else "위로 이동") {
            onMoveUp()
            true
          },
        )
      }
      if (canMoveDown) {
        add(
          CustomAccessibilityAction(label = if (isEn) "Move down" else "아래로 이동") {
            onMoveDown()
            true
          },
        )
      }
      add(
        CustomAccessibilityAction(label = if (isEn) "Remove from queue" else "대기열에서 제거") {
          onRemove()
          true
        },
      )
    }

  Column(
    modifier =
      modifier
        .clip(SquircleShapeMedium)
        .background(bg)
        .border(if (isDragged) 1.2.dp else 0.8.dp, borderColor, SquircleShapeMedium)
        .semantics { customActions = customA11yActions },
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .clickable(onClick = onPlayClick)
          .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          dragHandleModifier
            .minimumInteractiveComponentSize()
            .testTag("queue_drag_handle_${positionLabel.toIntOrNull()?.minus(1) ?: 0}"),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.DragHandle,
          contentDescription = if (isEn) "Drag to reorder" else "드래그하여 순서 변경",
          tint = if (isDragged) accentColor else TextSecondary,
          modifier = Modifier.size(22.dp),
        )
      }

      SquircleArtwork(track = entry.track, size = 46.dp, cornerRadius = 11.dp)
      Spacer(Modifier.width(10.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = entry.track.title,
          style = MaterialTheme.typography.titleMedium,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${entry.track.artist} · ${formatDuration(entry.track.durationMs)}",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      IconButton(
        onClick = onRemove,
        modifier =
          Modifier
            .minimumInteractiveComponentSize()
            .testTag("queue_remove_${positionLabel.toIntOrNull()?.minus(1) ?: 0}"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = if (isEn) "Remove ${entry.track.title}" else "${entry.track.title} 제거",
          tint = TextSecondary,
          modifier = Modifier.size(20.dp),
        )
      }
    }

    AnimatedVisibility(visible = isEditMode) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "#$positionLabel",
          style = MaterialTheme.typography.labelMedium,
          color = accentColor,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.weight(1f),
        )
        Row(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = if (canMoveUp) 0.1f else 0.04f))
              .clickable(enabled = canMoveUp, onClick = onMoveUp)
              .padding(horizontal = 12.dp, vertical = 8.dp)
              .testTag("queue_move_up_${positionLabel.toIntOrNull()?.minus(1) ?: 0}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ArrowUpward,
            contentDescription = if (isEn) "Move up" else "위로",
            tint = if (canMoveUp) TextPrimary else TextSecondary.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (isEn) "Up" else "위로",
            style = MaterialTheme.typography.labelMedium,
            color = if (canMoveUp) TextPrimary else TextSecondary.copy(alpha = 0.35f),
          )
        }
        Row(
          modifier =
            Modifier
              .heightIn(min = 48.dp)
              .clip(CircleShape)
              .background(Color.White.copy(alpha = if (canMoveDown) 0.1f else 0.04f))
              .clickable(enabled = canMoveDown, onClick = onMoveDown)
              .padding(horizontal = 12.dp, vertical = 8.dp)
              .testTag("queue_move_down_${positionLabel.toIntOrNull()?.minus(1) ?: 0}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ArrowDownward,
            contentDescription = if (isEn) "Move down" else "아래로",
            tint = if (canMoveDown) TextPrimary else TextSecondary.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (isEn) "Down" else "아래로",
            style = MaterialTheme.typography.labelMedium,
            color = if (canMoveDown) TextPrimary else TextSecondary.copy(alpha = 0.35f),
          )
        }
      }
    }
  }
}

@Composable
private fun AddSongsToQueueDialog(
  tracks: List<TrackItem>,
  isEn: Boolean,
  accentColor: Color,
  onDismiss: () -> Unit,
  onPlayNext: (TrackItem) -> Unit,
  onAddToEnd: (TrackItem) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(if (isEn) "Add to Playback Queue" else "재생 대기열에 곡 추가")
    },
    text = {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(tracks, key = { it.id }) { track ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(SquircleShapeMedium)
                .background(Color.White.copy(alpha = 0.05f))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            SquircleArtwork(track = track, size = 40.dp, cornerRadius = 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            TextButton(onClick = { onPlayNext(track) }) {
              Text(if (isEn) "Next" else "다음", color = accentColor)
            }
            IconButton(
              onClick = { onAddToEnd(track) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = if (isEn) "Append to queue" else "대기열 끝에 추가",
                tint = TextPrimary,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(if (isEn) "Close" else "닫기")
      }
    },
  )
}
