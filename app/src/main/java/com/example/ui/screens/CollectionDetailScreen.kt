package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.components.MiniSpectrumBars
import com.example.ui.components.SeekHapticCue
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.SubScreenTopBar
import com.example.ui.components.TrackListRow
import com.example.ui.components.dispatchSeekHaptic
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun CollectionDetailScreen(
  title: String,
  tracks: List<TrackItem>,
  showPlayCounts: Boolean,
  activeTrackId: String?,
  language: LanguageMode,
  onBack: () -> Unit,
  onGoHome: () -> Unit,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onToggleFavorite: (String) -> Unit,
  allLibraryTracks: List<TrackItem> = emptyList(),
  canAddFiles: Boolean = false,
  canDeleteTracks: Boolean = false,
  isReorderable: Boolean = false,
  onPickAudioFiles: () -> Unit = {},
  onAddLibraryTracks: (List<String>) -> Unit = {},
  onDeleteSelectedTracks: (List<String>) -> Unit = {},
  onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = language == LanguageMode.EN
  var showSearch by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var isSelectionMode by remember { mutableStateOf(false) }
  var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  var showAddFromLibraryDialog by remember { mutableStateOf(false) }

  val filtered =
    remember(tracks, query) {
      if (query.isBlank()) tracks
      else tracks.filter {
        it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
      }
    }

  LaunchedEffect(tracks) {
    val validIds = tracks.mapTo(mutableSetOf()) { it.id }
    selectedTrackIds = selectedTrackIds.intersect(validIds)
  }

  val canDragReorderNow = isReorderable && query.isBlank() && !isSelectionMode && filtered.size > 1

  val listState = rememberLazyListState()
  val view = LocalView.current
  val hapticFeedback = LocalHapticFeedback.current
  val density = LocalDensity.current
  val autoScrollMarginPx = with(density) { 72.dp.toPx() }
  val maxAutoScrollStepPx = with(density) { 12.dp.toPx() }

  var draggedTrackId by remember { mutableStateOf<String?>(null) }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  var autoScrollSpeedPx by remember { mutableFloatStateOf(0f) }

  val latestTracks by rememberUpdatedState(filtered)
  val latestOnMoveTrack by rememberUpdatedState(onMoveTrack)

  fun tryReorderStep(trackId: String) {
    val currentList = latestTracks
    val curIdx = currentList.indexOfFirst { it.id == trackId }
    if (curIdx < 0) {
      autoScrollSpeedPx = 0f
      return
    }
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val curInfo = visibleItems.firstOrNull { it.key == trackId }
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

    val nextTrack = currentList.getOrNull(curIdx + 1)
    val prevTrack = currentList.getOrNull(curIdx - 1)
    val nextInfo = nextTrack?.let { n -> visibleItems.firstOrNull { it.key == n.id } }
    val prevInfo = prevTrack?.let { p -> visibleItems.firstOrNull { it.key == p.id } }

    if (nextInfo != null && draggedCenter > nextInfo.offset + nextInfo.size / 2f) {
      latestOnMoveTrack(curIdx, curIdx + 1)
      dragOffsetY -= (nextInfo.offset - curInfo.offset)
      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
    } else if (prevInfo != null && draggedCenter < prevInfo.offset + prevInfo.size / 2f) {
      latestOnMoveTrack(curIdx, curIdx - 1)
      dragOffsetY += (curInfo.offset - prevInfo.offset)
      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
    }
  }

  LaunchedEffect(draggedTrackId) {
    val activeId = draggedTrackId ?: run {
      autoScrollSpeedPx = 0f
      return@LaunchedEffect
    }
    while (draggedTrackId == activeId) {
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

  Box(modifier = modifier.fillMaxSize()) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(340.dp)
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0xFF7D3B26), Color(0xFF231312), Color.Transparent),
            ),
          ),
    )

    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize().testTag("collection_detail_list"),
      contentPadding = PaddingValues(bottom = 28.dp),
    ) {
      item(key = "top_bar") {
        SubScreenTopBar(
          title = "",
          onBack = onBack,
          onGoHome = onGoHome,
          trailingContent = {
            if (canDeleteTracks && filtered.isNotEmpty()) {
              IconButton(
                onClick = {
                  if (isSelectionMode) {
                    isSelectionMode = false
                    selectedTrackIds = emptySet()
                  } else {
                    isSelectionMode = true
                  }
                },
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("collection_toggle_select_button"),
              ) {
                Icon(
                  imageVector = if (isSelectionMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                  contentDescription = if (isEn) "Select files" else "파일 선택",
                  tint = if (isSelectionMode) skin.accent else TextPrimary,
                )
              }
            }
            if (canAddFiles) {
              IconButton(
                onClick = onPickAudioFiles,
                modifier =
                  Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("collection_top_add_files_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.AudioFile,
                  contentDescription = if (isEn) "Add audio files" else "음악 파일 추가",
                  tint = skin.accent,
                )
              }
            }
            IconButton(
              onClick = { showSearch = !showSearch },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("collection_search_button"),
            ) {
              Icon(
                Icons.Rounded.Search,
                contentDescription = if (isEn) "Search" else "검색",
                tint = TextPrimary,
              )
            }
          },
        )
      }

      if (showSearch) {
        item(key = "search_field") {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (isEn) "Filter tracks..." else "곡 필터링...") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
          )
        }
      }

      item(key = "hero_header") {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
            Box(
              modifier =
                Modifier
                  .size(156.dp)
                  .rotate(7f)
                  .alpha(0.35f)
                  .clip(RoundedCornerShape(26.dp))
                  .background(Color.White),
            )
            SquircleArtwork(
              track = filtered.firstOrNull() ?: tracks.firstOrNull(),
              size = 164.dp,
              cornerRadius = 26.dp,
            )
          }
          Spacer(Modifier.height(8.dp))
          Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
          )
          Spacer(Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isEn) "${filtered.size} Songs" else "${filtered.size}곡",
              style = MaterialTheme.typography.titleMedium,
              color = TextSecondary,
            )
            if (canDeleteTracks && filtered.isNotEmpty()) {
              Row(
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(
                      if (isSelectionMode) skin.accent.copy(alpha = 0.24f)
                      else Color.White.copy(alpha = 0.08f),
                    )
                    .border(
                      width = 0.8.dp,
                      color = if (isSelectionMode) skin.accent else Color.White.copy(alpha = 0.16f),
                      shape = CircleShape,
                    )
                    .clickable {
                      if (isSelectionMode) {
                        isSelectionMode = false
                        selectedTrackIds = emptySet()
                      } else {
                        isSelectionMode = true
                      }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("collection_select_mode_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Checklist,
                  contentDescription = null,
                  tint = if (isSelectionMode) Color.White else skin.accent,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text =
                    if (isSelectionMode) {
                      if (isEn) "Selecting (${selectedTrackIds.size})" else "선택 중 (${selectedTrackIds.size})"
                    } else {
                      if (isEn) "Select / Delete" else "선택 · 삭제"
                    },
                  style = MaterialTheme.typography.labelLarge,
                  color = if (isSelectionMode) Color.White else TextPrimary,
                )
              }
            }
          }

          if (filtered.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            ShuffleAndPlayButtons(
              isEn = isEn,
              onShuffle = { onPlayTracks(filtered, 0, true) },
              onPlay = { onPlayTracks(filtered, 0, false) },
            )
          }

          if (canAddFiles) {
            Spacer(Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier =
                  Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(SquircleShapeMedium)
                    .background(skin.accent)
                    .clickable(onClick = onPickAudioFiles)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("collection_add_files_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.AudioFile,
                  contentDescription = null,
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = if (isEn) "Add Music Files" else "음악 파일 추가",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
              }
              if (allLibraryTracks.isNotEmpty()) {
                Row(
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .clip(SquircleShapeMedium)
                      .background(Color.White.copy(alpha = 0.09f))
                      .border(0.9.dp, Color.White.copy(alpha = 0.18f), SquircleShapeMedium)
                      .clickable { showAddFromLibraryDialog = true }
                      .padding(horizontal = 12.dp, vertical = 12.dp)
                      .testTag("collection_add_from_library_button"),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                ) {
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = null,
                    tint = skin.accent,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text = if (isEn) "From Library" else "보관함에서 추가",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                  )
                }
              }
            }
          }

          if (canDragReorderNow) {
            Spacer(Modifier.height(10.dp))
            Text(
              text =
                if (isEn) "Press & hold any track or drag the handle up/down to reorder playback"
                else "파일을 길게 누르거나 핸들을 잡고 위·아래로 이동하면 재생 순서가 바뀝니다",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          Spacer(Modifier.height(10.dp))
        }
      }

      if (isSelectionMode && canDeleteTracks) {
        item(key = "selection_action_bar") {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(SquircleShapeLarge)
                .background(Color.White.copy(alpha = 0.09f))
                .border(0.9.dp, skin.accent.copy(alpha = 0.45f), SquircleShapeLarge)
                .padding(12.dp)
                .testTag("collection_selection_bar"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text =
                if (isEn) "Tap files below to select or deselect (${selectedTrackIds.size}/${filtered.size})"
                else "아래 파일을 눌러 선택하거나 선택 해제하세요 (${selectedTrackIds.size}/${filtered.size}곡 선택됨)",
              style = MaterialTheme.typography.labelMedium,
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val hasSelected = selectedTrackIds.isNotEmpty()
              SelectionActionChip(
                icon = Icons.Rounded.DeleteOutline,
                label = if (isEn) "Delete (${selectedTrackIds.size})" else "삭제 (${selectedTrackIds.size})",
                enabled = hasSelected,
                containerColor = if (hasSelected) Color(0xFFD9383A) else Color.White.copy(alpha = 0.06f),
                contentColor = if (hasSelected) Color.White else TextSecondary,
                onClick = {
                  val toDelete = selectedTrackIds.toList()
                  if (toDelete.isNotEmpty()) {
                    onDeleteSelectedTracks(toDelete)
                    selectedTrackIds = emptySet()
                  }
                },
                modifier = Modifier.testTag("collection_delete_selected_button"),
              )
              SelectionActionChip(
                icon = Icons.Rounded.SelectAll,
                label = if (isEn) "Select All" else "전체 선택",
                enabled = filtered.isNotEmpty() && selectedTrackIds.size < filtered.size,
                containerColor = Color.White.copy(alpha = 0.1f),
                contentColor = TextPrimary,
                onClick = { selectedTrackIds = filtered.mapTo(mutableSetOf()) { it.id } },
                modifier = Modifier.testTag("collection_select_all_button"),
              )
              SelectionActionChip(
                icon = Icons.Rounded.Deselect,
                label = if (isEn) "Deselect All" else "전체 선택 해제",
                enabled = hasSelected,
                containerColor = Color.White.copy(alpha = 0.1f),
                contentColor = if (hasSelected) TextPrimary else TextSecondary,
                onClick = { selectedTrackIds = emptySet() },
                modifier = Modifier.testTag("collection_deselect_all_button"),
              )
              SelectionActionChip(
                icon = Icons.Rounded.Close,
                label = if (isEn) "Cancel Select" else "선택 해제",
                enabled = true,
                containerColor = skin.accent.copy(alpha = 0.22f),
                contentColor = Color.White,
                onClick = {
                  selectedTrackIds = emptySet()
                  isSelectionMode = false
                },
                modifier = Modifier.testTag("collection_exit_select_button"),
              )
            }
          }
        }
      }

      if (filtered.isEmpty()) {
        item(key = "empty_collection_card") {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(SquircleShapeLarge)
                .background(Color.White.copy(alpha = 0.06f))
                .border(0.9.dp, Color.White.copy(alpha = 0.14f), SquircleShapeLarge)
                .padding(horizontal = 20.dp, vertical = 28.dp)
                .testTag("collection_empty_state"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.FolderSpecial,
              contentDescription = null,
              tint = skin.accent,
              modifier = Modifier.size(40.dp),
            )
            Text(
              text =
                if (query.isNotBlank()) {
                  if (isEn) "No matching tracks" else "검색 결과와 일치하는 곡이 없습니다"
                } else {
                  if (isEn) "This folder has no music files yet" else "이 폴더에 아직 추가된 음악 파일이 없습니다"
                },
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
            )
            if (canAddFiles && query.isBlank()) {
              Text(
                text =
                  if (isEn) "Add audio files from your device or library. Tap any added song to play it immediately."
                  else "기기의 음악 파일을 추가하거나 보관함에서 선택하세요. 추가된 음악을 누르면 바로 재생됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
              )
              Row(
                modifier =
                  Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(skin.accent)
                    .clickable(onClick = onPickAudioFiles)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("collection_empty_add_files_cta"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(
                  text = if (isEn) "Add Music Files" else "음악 파일 추가하기",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
              }
            }
          }
        }
      } else {
        itemsIndexed(filtered, key = { _, t -> t.id }) { idx, track ->
          if (isSelectionMode) {
            val checked = track.id in selectedTrackIds
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 4.dp)
                  .clip(SquircleShapeMedium)
                  .background(
                    if (checked) skin.accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.05f),
                  )
                  .border(
                    width = 0.8.dp,
                    color = if (checked) skin.accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.1f),
                    shape = SquircleShapeMedium,
                  )
                  .clickable {
                    selectedTrackIds =
                      if (checked) selectedTrackIds - track.id
                      else selectedTrackIds + track.id
                  }
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("collection_select_row_$idx"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription =
                  if (checked) {
                    if (isEn) "Selected, tap to deselect" else "선택됨, 누르면 선택 해제"
                  } else {
                    if (isEn) "Not selected, tap to select" else "선택 안 됨, 누르면 선택"
                  },
                tint = if (checked) skin.accent else TextSecondary,
              )
              Spacer(Modifier.width(12.dp))
              SquircleArtwork(track = track, size = 48.dp, cornerRadius = 11.dp)
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = track.title,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    if (checked) {
                      if (isEn) "${track.artist} · Tap to deselect" else "${track.artist} · 탭하면 선택 해제"
                    } else {
                      track.artist
                    },
                  style = MaterialTheme.typography.bodySmall,
                  color = if (checked) skin.accent else TextSecondary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (checked && canDeleteTracks) {
                IconButton(
                  onClick = { onDeleteSelectedTracks(listOf(track.id)) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("collection_row_delete_$idx"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = if (isEn) "Delete ${track.title}" else "${track.title} 삭제",
                    tint = Color(0xFFFF6B6B),
                  )
                }
              }
            }
          } else if (canDragReorderNow) {
            val isDragged = draggedTrackId == track.id
            val isActive = track.id == activeTrackId
            val canMoveUp = idx > 0
            val canMoveDown = idx < filtered.lastIndex
            val dragElevation by
              animateDpAsState(
                targetValue = if (isDragged) 14.dp else 0.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "collection_drag_elevation",
              )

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
              Modifier.pointerInput(track.id) {
                detectDragGesturesAfterLongPress(
                  onDragStart = {
                    draggedTrackId = track.id
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
                  },
                  onDragEnd = {
                    if (draggedTrackId == track.id) {
                      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                    }
                    draggedTrackId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDragCancel = {
                    draggedTrackId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetY += dragAmount.y
                    tryReorderStep(track.id)
                  },
                )
              }

            val handleDragModifier =
              Modifier.pointerInput(track.id) {
                detectVerticalDragGestures(
                  onDragStart = {
                    draggedTrackId = track.id
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
                  },
                  onDragEnd = {
                    if (draggedTrackId == track.id) {
                      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                    }
                    draggedTrackId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDragCancel = {
                    draggedTrackId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    dragOffsetY += dragAmount
                    tryReorderStep(track.id)
                  },
                )
              }

            ReorderableCollectionTrackRow(
              track = track,
              positionNumber = idx + 1,
              isActive = isActive,
              isDragged = isDragged,
              canMoveUp = canMoveUp,
              canMoveDown = canMoveDown,
              accentColor = skin.accent,
              isEn = isEn,
              onClick = { onPlayTracks(filtered, idx, false) },
              onFavoriteClick = { onToggleFavorite(track.id) },
              onEnterSelectForTrack = {
                isSelectionMode = true
                selectedTrackIds = setOf(track.id)
              },
              onMoveUp = {
                if (canMoveUp) {
                  dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
                  onMoveTrack(idx, idx - 1)
                }
              },
              onMoveDown = {
                if (canMoveDown) {
                  dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
                  onMoveTrack(idx, idx + 1)
                }
              },
              dragHandleModifier = handleDragModifier,
              modifier =
                rowTransformModifier
                  .padding(horizontal = 12.dp, vertical = 4.dp)
                  .shadow(dragElevation, SquircleShapeMedium)
                  .then(longPressDragModifier)
                  .testTag("collection_track_row_$idx"),
            )
          } else {
            TrackListRow(
              track = track,
              isActive = track.id == activeTrackId,
              showPlayCount = showPlayCounts,
              onClick = { onPlayTracks(filtered, idx, false) },
              onFavoriteClick = { onToggleFavorite(track.id) },
              onMoreClick = {
                if (canDeleteTracks) {
                  isSelectionMode = true
                  selectedTrackIds = setOf(track.id)
                } else {
                  onToggleFavorite(track.id)
                }
              },
              modifier = Modifier.padding(horizontal = 8.dp).testTag("collection_track_row_$idx"),
            )
          }
        }
      }
    }
  }

  if (showAddFromLibraryDialog) {
    val existingIds = remember(tracks) { tracks.mapTo(mutableSetOf()) { it.id } }
    val candidates = remember(allLibraryTracks, existingIds) {
      allLibraryTracks.filter { it.id !in existingIds }
    }
    var pickedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    AlertDialog(
      onDismissRequest = { showAddFromLibraryDialog = false },
      title = {
        Text(
          text = if (isEn) "Add from Library to $title" else "보관함에서 '$title'에 추가",
        )
      },
      text = {
        if (candidates.isEmpty()) {
          Text(
            text =
              if (allLibraryTracks.isEmpty()) {
                if (isEn) "Your library is empty. Pick audio files from your device first."
                else "보관함에 곡이 없습니다. 먼저 기기에서 음악 파일을 추가해 주세요."
              } else {
                if (isEn) "All library tracks are already in this folder."
                else "보관함의 모든 곡이 이미 이 폴더에 추가되어 있습니다."
              },
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().height(320.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            items(candidates, key = { it.id }) { candidate ->
              val checked = candidate.id in pickedIds
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(SquircleShapeMedium)
                    .clickable {
                      pickedIds = if (checked) pickedIds - candidate.id else pickedIds + candidate.id
                    }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Checkbox(
                  checked = checked,
                  onCheckedChange = { isChecked ->
                    pickedIds = if (isChecked) pickedIds + candidate.id else pickedIds - candidate.id
                  },
                )
                Spacer(Modifier.width(6.dp))
                SquircleArtwork(track = candidate, size = 40.dp, cornerRadius = 10.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = candidate.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (pickedIds.isNotEmpty()) {
              onAddLibraryTracks(pickedIds.toList())
            }
            showAddFromLibraryDialog = false
          },
          enabled = pickedIds.isNotEmpty(),
          modifier = Modifier.testTag("collection_confirm_add_from_library"),
        ) {
          Text(if (isEn) "Add (${pickedIds.size})" else "추가 (${pickedIds.size})")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddFromLibraryDialog = false }) {
          Text(if (isEn) "Close" else "닫기")
        }
      },
    )
  }
}

@Composable
private fun SelectionActionChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  enabled: Boolean,
  containerColor: Color,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(CircleShape)
        .background(containerColor)
        .border(0.8.dp, Color.White.copy(alpha = if (enabled) 0.18f else 0.08f), CircleShape)
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(16.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = contentColor,
      maxLines = 1,
    )
  }
}

@Composable
private fun ReorderableCollectionTrackRow(
  track: TrackItem,
  positionNumber: Int,
  isActive: Boolean,
  isDragged: Boolean,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  accentColor: Color,
  isEn: Boolean,
  onClick: () -> Unit,
  onFavoriteClick: () -> Unit,
  onEnterSelectForTrack: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  dragHandleModifier: Modifier,
  modifier: Modifier = Modifier,
) {
  val moveUpLabel = if (isEn) "Move Up" else "위로 이동"
  val moveDownLabel = if (isEn) "Move Down" else "아래로 이동"

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeMedium)
        .background(
          when {
            isDragged -> accentColor.copy(alpha = 0.24f)
            isActive -> accentColor.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.06f)
          },
        )
        .border(
          width = if (isDragged || isActive) 1.dp else 0.8.dp,
          color =
            when {
              isDragged -> accentColor
              isActive -> accentColor.copy(alpha = 0.5f)
              else -> Color.White.copy(alpha = 0.1f)
            },
          shape = SquircleShapeMedium,
        )
        .semantics {
          customActions =
            buildList {
              if (canMoveUp) {
                add(CustomAccessibilityAction(moveUpLabel) { onMoveUp(); true })
              }
              if (canMoveDown) {
                add(CustomAccessibilityAction(moveDownLabel) { onMoveDown(); true })
              }
            }
        }
        .clickable(onClick = onClick)
        .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier.width(24.dp),
      contentAlignment = Alignment.Center,
    ) {
      if (isActive) {
        MiniSpectrumBars(color = accentColor)
      } else {
        Text(
          text = positionNumber.toString(),
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
    Spacer(Modifier.width(8.dp))
    SquircleArtwork(track = track, size = 48.dp, cornerRadius = 11.dp)
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = track.title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
        color = if (isActive) accentColor else TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "${track.artist} · ${formatDuration(track.durationMs)}",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(
      onClick = onFavoriteClick,
      modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
      Icon(
        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        contentDescription = if (isEn) "Favorite" else "즐겨찾기",
        tint = if (track.isFavorite) Color(0xFFFF4D6D) else TextSecondary,
        modifier = Modifier.size(19.dp),
      )
    }
    IconButton(
      onClick = onEnterSelectForTrack,
      modifier = Modifier.minimumInteractiveComponentSize(),
    ) {
      Icon(
        imageVector = Icons.Rounded.Checklist,
        contentDescription = if (isEn) "Select track" else "선택",
        tint = TextSecondary,
        modifier = Modifier.size(19.dp),
      )
    }
    Box(
      modifier =
        Modifier
          .size(48.dp)
          .clip(CircleShape)
          .then(dragHandleModifier)
          .testTag("collection_drag_handle_${track.id}"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.DragHandle,
        contentDescription = if (isEn) "Drag to reorder ${track.title}" else "${track.title} 순서 이동",
        tint = if (isDragged) Color.White else TextSecondary,
        modifier = Modifier.size(22.dp),
      )
    }
  }
}
