package com.example.ui.screens

import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.automirrored.rounded.Undo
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
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
  onPickAudioFolder: () -> Unit = {},
  onAddLibraryTracks: (List<String>) -> Unit = {},
  onDeleteSelectedTracks: (List<String>) -> Unit = {},
  onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
  onMoveTrackById: ((trackId: String, orderedIds: List<String>) -> Unit)? = null,
  onMoveSelected: (ids: Set<String>, up: Boolean) -> Unit = { _, _ -> },
  onSaveTags: (trackId: String, title: String, artist: String, album: String, genre: String) -> Unit = { _, _, _, _, _ -> },
  onMoveSelectedToEdge: (ids: Set<String>, top: Boolean) -> Unit = { _, _ -> },
  onAutoTag: (ids: List<String>, replaceCover: Boolean) -> Unit = { _, _ -> },
  // 다른 재생목록(즐겨찾기·애청곡 등) 목록: id 와 이름
  playlistTargets: List<Pair<Long, String>> = emptyList(),
  onAddToPlaylist: (playlistId: Long, ids: List<String>) -> Unit = { _, _ -> },
  // 이 목록에서 빼고 다른 목록에 넣기(재생목록 화면에서만)
  onMoveToPlaylist: ((playlistId: Long, ids: List<String>) -> Unit)? = null,
  // 저장공간에서 음악 파일 자체를 지우기(확인 창을 거친다)
  onDeleteFiles: ((List<String>) -> Unit)? = null,
  // 목록에서 뺀 곡을 되돌리기(있으면 빼자마자 '되돌리기' 줄이 뜨고, 없으면 빼기 전에 한 번 묻는다)
  onRestoreRemoved: ((List<String>) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  val isEn = language == LanguageMode.EN
  var showSearch by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  var isSelectionMode by remember { mutableStateOf(false) }
  var selectedTrackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
  // 방금 목록에서 뺀 곡(되돌리기 줄), 빼기 전에 물어볼 곡, 옮긴 뒤 화면에 보이게 할 곡
  var undoRemovedIds by remember { mutableStateOf<List<String>?>(null) }
  var confirmRemoveIds by remember { mutableStateOf<List<String>?>(null) }
  var revealTrackId by remember { mutableStateOf<String?>(null) }
  var selectionBarHeightPx by remember { mutableIntStateOf(0) }
  BackHandler(enabled = isSelectionMode) {
    isSelectionMode = false
    selectedTrackIds = emptySet()
    revealTrackId = null
  }
  LaunchedEffect(undoRemovedIds) {
    if (undoRemovedIds != null) {
      delay(6000L)
      undoRemovedIds = null
    }
  }
  var showAddFromLibraryDialog by remember { mutableStateOf(false) }
  var tagEditTrack by remember { mutableStateOf<TrackItem?>(null) }
  // 재생목록 고르기 창: (곡 id 목록, 이동이면 true)
  var playlistPick by remember { mutableStateOf<Pair<List<String>, Boolean>?>(null) }
  playlistPick?.let { (ids, isMove) ->
    AlertDialog(
      onDismissRequest = { playlistPick = null },
      title = {
        Text(
          if (isEn) (if (isMove) "Move ${ids.size} to…" else "Add ${ids.size} to…")
          else (if (isMove) "${ids.size}곡을 옮길 목록" else "${ids.size}곡을 넣을 목록"),
        )
      },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          if (playlistTargets.isEmpty()) Text(if (isEn) "No other playlists." else "다른 재생목록이 없습니다.")
          playlistTargets.forEach { (plId, plName) ->
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clickable {
                    if (isMove) onMoveToPlaylist?.invoke(plId, ids) else onAddToPlaylist(plId, ids)
                    playlistPick = null
                    selectedTrackIds = emptySet()
                  }
                  .padding(vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = skin.accent)
              Spacer(Modifier.width(10.dp))
              Text(plName, color = TextPrimary)
            }
          }
        }
      },
      confirmButton = { TextButton(onClick = { playlistPick = null }) { Text(if (isEn) "Cancel" else "취소") } },
    )
  }
  var fileDeleteIds by remember { mutableStateOf<List<String>?>(null) }
  fileDeleteIds?.let { ids ->
    AlertDialog(
      onDismissRequest = { fileDeleteIds = null },
      title = { Text(if (isEn) "Delete ${ids.size} file(s) from storage?" else "${ids.size}곡 파일을 저장공간에서 지울까요?") },
      text = {
        Text(
          if (isEn) "The music files are deleted from the phone and removed from every playlist. This cannot be undone."
          else "휴대폰 저장공간에서 음악 파일을 지우고 모든 재생목록에서도 뺍니다. 되돌릴 수 없습니다.",
        )
      },
      confirmButton = {
        TextButton(onClick = {
          onDeleteFiles?.invoke(ids)
          fileDeleteIds = null
          selectedTrackIds = emptySet()
        }) { Text(if (isEn) "Delete file" else "파일 삭제", color = Color(0xFFFF5A5F)) }
      },
      dismissButton = { TextButton(onClick = { fileDeleteIds = null }) { Text(if (isEn) "Cancel" else "취소") } },
    )
  }
  var showAutoTagDialog by remember { mutableStateOf(false) }
  if (showAutoTagDialog) {
    var replaceCover by remember { mutableStateOf(false) }
    val n = selectedTrackIds.size
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { showAutoTagDialog = false },
      title = { Text(if (isEn) "Auto-tag & original covers" else "태그 자동 수정 · 원본 앨범 커버") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
          Text(
            if (isEn) "$n tracks · about ${(n * 3 + 59) / 60} min (3 s per track)."
            else "${n}곡 · 약 ${(n * 3 + 59) / 60}분 걸립니다(검색 서버 제한 때문에 3초에 1곡).",
          )
          Text(
            if (isEn) "Titles and artists are sent to Apple iTunes song search. Only matching songs are changed; others just get their titles cleaned."
            else "곡 제목과 가수 이름을 Apple iTunes 곡 검색으로 보내 찾습니다. 제목·가수가 맞는 곡만 바꾸고, 못 찾은 곡은 제목의 잡음만 정리합니다. 앱 안의 정보만 바뀌고 음악 파일은 그대로입니다.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { replaceCover = !replaceCover }) {
            androidx.compose.material3.Checkbox(checked = replaceCover, onCheckedChange = { replaceCover = it })
            Text(if (isEn) "Replace existing covers with official ones" else "커버가 있는 곡도 공식 앨범 커버로 바꾸기")
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          onAutoTag(tracks.map { it.id }.filter { it in selectedTrackIds }, replaceCover)
          showAutoTagDialog = false
          selectedTrackIds = emptySet()
          isSelectionMode = false
        }) { Text(if (isEn) "Start" else "시작") }
      },
      dismissButton = { TextButton(onClick = { showAutoTagDialog = false }) { Text(if (isEn) "Cancel" else "취소") } },
    )
  }
  tagEditTrack?.let { t ->
    TrackTagEditDialog(
      track = t,
      isEn = isEn,
      onDismiss = { tagEditTrack = null },
      onSave = { title, artist, album, genre ->
        onSaveTags(t.id, title, artist, album, genre)
        tagEditTrack = null
      },
    )
  }

  // 끌어서 순서 바꾸는 동안은 화면 안의 목록만 바꾸고(끊김 없이), 손을 떼면 한 번만 저장한다
  var dragOrder by remember { mutableStateOf<List<TrackItem>?>(null) }
  var dragFromIndex by remember { mutableIntStateOf(-1) }
  val baseFiltered =
    remember(tracks, query) {
      if (query.isBlank()) tracks
      else tracks.filter {
        it.title.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true)
      }
    }

  val filtered = dragOrder ?: baseFiltered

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

  // 곡을 길게 누르면: 선택 모드로 들어가며 그 곡이 선택된다
  fun enterSelectionWith(trackId: String) {
    isSelectionMode = true
    selectedTrackIds = setOf(trackId)
    revealTrackId = null
    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
  }

  // 이 목록에서 빼기: 되돌릴 수 있으면 바로 빼고 '되돌리기' 줄을, 아니면 먼저 묻는다
  fun removeFromList(ids: List<String>) {
    if (ids.isEmpty()) return
    if (onRestoreRemoved != null) {
      onDeleteSelectedTracks(ids)
      undoRemovedIds = ids
      selectedTrackIds = selectedTrackIds - ids.toSet()
      if (selectedTrackIds.isEmpty()) isSelectionMode = false
    } else {
      confirmRemoveIds = ids
    }
  }

  // 선택한 곡을 옮기고, 옮긴 곡이 화면 밖으로 나가면 따라가서 보이게 한다
  fun moveSelected(up: Boolean, toEdge: Boolean) {
    if (selectedTrackIds.isEmpty()) return
    val inOrder = filtered.filter { it.id in selectedTrackIds }
    revealTrackId = (if (up) inOrder.firstOrNull() else inOrder.lastOrNull())?.id
    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
    if (toEdge) onMoveSelectedToEdge(selectedTrackIds, up) else onMoveSelected(selectedTrackIds, up)
  }

  LaunchedEffect(filtered) {
    val id = revealTrackId ?: return@LaunchedEffect
    revealTrackId = null
    val idx = filtered.indexOfFirst { it.id == id }
    if (idx < 0) return@LaunchedEffect
    val info = listState.layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.key == id }
    val visibleEnd = info.viewportEndOffset - selectionBarHeightPx
    if (item == null || item.offset < info.viewportStartOffset || item.offset + item.size > visibleEnd) {
      val head = (info.totalItemsCount - filtered.size).coerceAtLeast(0)
      listState.animateScrollToItem(head + idx, -(info.viewportSize.height / 3))
    }
  }

  confirmRemoveIds?.let { ids ->
    AlertDialog(
      onDismissRequest = { confirmRemoveIds = null },
      title = { Text(if (isEn) "Remove ${ids.size} song(s)?" else "${ids.size}곡을 지울까요?") },
      text = {
        Text(
          if (isEn) "They are removed from the library list. Music files stay on the phone."
          else "보관함 목록에서 뺍니다. 휴대폰의 음악 파일은 그대로 있습니다.",
        )
      },
      confirmButton = {
        TextButton(onClick = {
          onDeleteSelectedTracks(ids)
          selectedTrackIds = selectedTrackIds - ids.toSet()
          if (selectedTrackIds.isEmpty()) isSelectionMode = false
          confirmRemoveIds = null
        }) { Text(if (isEn) "Remove" else "지우기", color = Color(0xFFFF5A5F)) }
      },
      dismissButton = { TextButton(onClick = { confirmRemoveIds = null }) { Text(if (isEn) "Cancel" else "취소") } },
    )
  }

  var draggedTrackId by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(tracks) { if (draggedTrackId == null) dragOrder = null }
  var dragOffsetY by remember { mutableFloatStateOf(0f) }
  // 손가락이 가리키는 끌린 곡의 가운데(화면 좌표). 끌린 줄은 이 자리에 그대로 그려 끊김이 없게 한다
  var fingerCenter by remember { mutableFloatStateOf(0f) }
  var indexBase by remember { mutableIntStateOf(0) }
  var autoScrollSpeedPx by remember { mutableFloatStateOf(0f) }

  val latestTracks by rememberUpdatedState(filtered)
  val latestOnMoveTrack by rememberUpdatedState(onMoveTrack)
  val latestOnMoveTrackById by rememberUpdatedState(onMoveTrackById)

  fun commitDrag(trackId: String) {
    val order = dragOrder
    val to = order?.indexOfFirst { it.id == trackId } ?: -1
    val from = dragFromIndex
    dragFromIndex = -1
    if (order != null && from >= 0 && to >= 0 && from != to) {
      val byId = latestOnMoveTrackById
      if (byId != null) byId(trackId, order.map { it.id }) else latestOnMoveTrack(from, to)
    } else dragOrder = null
  }

  fun tryReorderStep(trackId: String) {
    val currentList = dragOrder ?: latestTracks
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
    // 목록 그리기가 바뀐 순서를 따라잡기 전에는 다음 자리 바꿈을 하지 않는다(왔다 갔다 막기)
    if (curInfo.index - indexBase != curIdx) return
    val draggedCenter = fingerCenter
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
      dragOrder = currentList.toMutableList().apply { add(curIdx + 1, removeAt(curIdx)) }
      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
    } else if (prevInfo != null && draggedCenter < prevInfo.offset + prevInfo.size / 2f) {
      dragOrder = currentList.toMutableList().apply { add(curIdx - 1, removeAt(curIdx)) }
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
      contentPadding = PaddingValues(bottom = if (isSelectionMode) with(density) { selectionBarHeightPx.toDp() } + 24.dp else 28.dp),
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
                  text = if (isEn) "Add Files" else "파일 추가",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                  color = Color.White,
                )
              }
              Row(
                modifier =
                  Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(SquircleShapeMedium)
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.9.dp, Color.White.copy(alpha = 0.18f), SquircleShapeMedium)
                    .clickable(onClick = onPickAudioFolder)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("collection_add_folder_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.CreateNewFolder,
                  contentDescription = null,
                  tint = skin.accent,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                  text = if (isEn) "Add Folder" else "폴더 추가",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = TextPrimary,
                )
              }
            }
            if (allLibraryTracks.isNotEmpty()) {
              Spacer(Modifier.height(10.dp))
              Row(modifier = Modifier.fillMaxWidth()) {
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
                if (isEn) "Long-press a song to select it, then move it up/down or remove it · drag ⋮⋮ to reorder"
                else "곡을 길게 누르면 선택돼요. 선택하면 바로 위·아래로 옮기거나 뺄 수 있어요 · ⋮⋮ 를 끌면 순서 바꾸기",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          Spacer(Modifier.height(10.dp))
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
                  .animateItem()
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
                  .combinedClickable(
                    onLongClick = {
                      selectedTrackIds =
                        if (checked) selectedTrackIds - track.id
                        else selectedTrackIds + track.id
                      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MINOR_TICK)
                    },
                  ) {
                    selectedTrackIds =
                      if (checked) selectedTrackIds - track.id
                      else selectedTrackIds + track.id
                  }
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("collection_select_row_$idx"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = (idx + 1).toString(),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(26.dp),
              )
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
                  onClick = { removeFromList(listOf(track.id)) },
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
                  translationY =
                    if (isDragged) {
                      listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                        ?.let { fingerCenter - (it.offset + it.size / 2f) } ?: 0f
                    } else {
                      0f
                    }
                  scaleX = if (isDragged) 1.02f else 1f
                  scaleY = if (isDragged) 1.02f else 1f
                }

            // pointerInput 블록은 곡 id 가 같으면 다시 만들어지지 않아 idx·filtered 가 옛 값에 굳는다 → 매번 최신 값을 읽는다
            val idxNow by rememberUpdatedState(idx)
            val filteredNow by rememberUpdatedState(filtered)
            val handleDragModifier =
              Modifier.pointerInput(track.id) {
                detectVerticalDragGestures(
                  onDragStart = {
                    dragOrder = filteredNow
                    dragFromIndex = idxNow
                    draggedTrackId = track.id
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }?.let { info ->
                      fingerCenter = info.offset + info.size / 2f
                      indexBase = info.index - idxNow
                    }
                    dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.GRAB)
                  },
                  onDragEnd = {
                    if (draggedTrackId == track.id) {
                      dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
                    }
                    commitDrag(track.id)
                    draggedTrackId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onDragCancel = {
                    commitDrag(track.id)
                    draggedTrackId = null
                    dragOffsetY = 0f
                    autoScrollSpeedPx = 0f
                  },
                  onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    fingerCenter += dragAmount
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
              onLongClick = if (canDeleteTracks) ({ enterSelectionWith(track.id) }) else null,
              onFavoriteClick = { onToggleFavorite(track.id) },
              // 줄의 연필 단추: 이 곡의 태그 정보를 바로 수정(여러 곡 선택은 위쪽 '선택·삭제')
              onEnterSelectForTrack = { tagEditTrack = track },
              onMenuDelete = { removeFromList(listOf(track.id)) },
              onMenuDeleteFile = if (onDeleteFiles != null) ({ fileDeleteIds = listOf(track.id) }) else null,
              onMenuToTop = { onMoveSelectedToEdge(setOf(track.id), true) },
              onMenuToBottom = { onMoveSelectedToEdge(setOf(track.id), false) },
              onMenuAddTo = if (playlistTargets.isNotEmpty()) ({ playlistPick = listOf(track.id) to false }) else null,
              onMenuMoveTo =
                if (playlistTargets.isNotEmpty() && onMoveToPlaylist != null) ({ playlistPick = listOf(track.id) to true }) else null,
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
                  .testTag("collection_track_row_$idx"),
            )
          } else {
            TrackListRow(
              track = track,
              isActive = track.id == activeTrackId,
              showPlayCount = showPlayCounts,
              onClick = { onPlayTracks(filtered, idx, false) },
              onFavoriteClick = { onToggleFavorite(track.id) },
              onMoreClick = { tagEditTrack = track },
              onLongClick = if (canDeleteTracks) ({ enterSelectionWith(track.id) }) else null,
              modifier = Modifier.padding(horizontal = 8.dp).testTag("collection_track_row_$idx"),
            )
          }
        }
      }
    }
    // 곡이 많을 때 맨 위·맨 아래로 바로 가기
    com.example.ui.components.ScrollJumpButtons(
      listState = listState,
      isEn = isEn,
      modifier =
        Modifier.align(Alignment.BottomEnd).padding(
          end = 14.dp,
          bottom = if (isSelectionMode && canDeleteTracks) with(density) { selectionBarHeightPx.toDp() } + 12.dp else 28.dp,
        ),
      playingIndexInList = if (activeTrackId == null) -1 else filtered.indexOfFirst { it.id == activeTrackId },
      listSize = filtered.size,
    )
    // 방금 뺀 곡 되돌리기 줄(6초 동안)
    undoRemovedIds?.let { ids ->
      Row(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .padding(
              start = 12.dp,
              end = 76.dp,
              bottom = if (isSelectionMode && canDeleteTracks) with(density) { selectionBarHeightPx.toDp() } + 8.dp else 20.dp,
            )
            .fillMaxWidth()
            .clip(SquircleShapeMedium)
            .background(Color(0xF2181A20))
            .border(0.9.dp, skin.accent.copy(alpha = 0.45f), SquircleShapeMedium)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
            .testTag("collection_undo_bar"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (isEn) "Removed ${ids.size} song(s) from this list" else "이 목록에서 ${ids.size}곡을 뺐어요",
          style = MaterialTheme.typography.bodyMedium,
          color = TextPrimary,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = {
            onRestoreRemoved?.invoke(ids)
            undoRemovedIds = null
          },
          modifier = Modifier.testTag("collection_undo_button"),
        ) {
          Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = skin.accent, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (isEn) "Undo" else "되돌리기", color = skin.accent, fontWeight = FontWeight.Bold)
        }
      }
    }
    // 선택 단추 줄: 화면 아래에 고정(목록을 내려도 보인다)
    if (isSelectionMode && canDeleteTracks) {
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .onSizeChanged { selectionBarHeightPx = it.height },
      ) {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(SquircleShapeLarge)
            .background(Color(0xF2181A20))
            .border(0.9.dp, skin.accent.copy(alpha = 0.45f), SquircleShapeLarge)
            .padding(12.dp)
            .testTag("collection_selection_bar"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val hasSelected = selectedTrackIds.isNotEmpty()
        val canMove = isReorderable && query.isBlank()
        // 자주 쓰는 단추(옮기기·빼기)는 밀지 않아도 한 줄에 다 보이게
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (canMove) {
            QuickSelectionButton(
              icon = Icons.Rounded.VerticalAlignTop,
              label = if (isEn) "Top" else "맨 위",
              enabled = hasSelected,
              accent = skin.accent,
              onClick = { moveSelected(up = true, toEdge = true) },
              modifier = Modifier.weight(1f).testTag("collection_move_top_button"),
            )
            QuickSelectionButton(
              icon = Icons.Rounded.KeyboardArrowUp,
              label = if (isEn) "Up" else "위로",
              enabled = hasSelected,
              accent = skin.accent,
              onClick = { moveSelected(up = true, toEdge = false) },
              modifier = Modifier.weight(1f).testTag("collection_move_up_button"),
            )
            QuickSelectionButton(
              icon = Icons.Rounded.KeyboardArrowDown,
              label = if (isEn) "Down" else "아래로",
              enabled = hasSelected,
              accent = skin.accent,
              onClick = { moveSelected(up = false, toEdge = false) },
              modifier = Modifier.weight(1f).testTag("collection_move_down_button"),
            )
            QuickSelectionButton(
              icon = Icons.Rounded.VerticalAlignBottom,
              label = if (isEn) "Bottom" else "맨 아래",
              enabled = hasSelected,
              accent = skin.accent,
              onClick = { moveSelected(up = false, toEdge = true) },
              modifier = Modifier.weight(1f).testTag("collection_move_bottom_button"),
            )
          }
          QuickSelectionButton(
            icon = Icons.Rounded.DeleteOutline,
            label =
              if (isReorderable) (if (isEn) "Remove" else "빼기")
              else (if (isEn) "Delete" else "삭제"),
            enabled = hasSelected,
            accent = Color(0xFFD9383A),
            onClick = { removeFromList(filtered.map { it.id }.filter { it in selectedTrackIds }) },
            modifier = Modifier.weight(1f).testTag("collection_delete_selected_button"),
          )
        }
        Text(
          text =
            if (isEn) "${selectedTrackIds.size} of ${filtered.size} selected · tap or long-press songs to add · swipe for more"
            else "${selectedTrackIds.size}곡 선택됨 (전체 ${filtered.size}곡) · 다른 곡도 눌러 더 고를 수 있어요 · 옆으로 밀면 단추가 더 있어요",
          style = MaterialTheme.typography.labelMedium,
          color = TextPrimary,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onDeleteFiles != null) {
            SelectionActionChip(
              icon = Icons.Rounded.DeleteForever,
              label = if (isEn) "Delete files" else "파일 삭제",
              enabled = hasSelected,
              containerColor = if (hasSelected) Color(0xFF8E1F22) else Color.White.copy(alpha = 0.06f),
              contentColor = if (hasSelected) Color.White else TextSecondary,
              onClick = { if (hasSelected) fileDeleteIds = selectedTrackIds.toList() },
              modifier = Modifier.testTag("collection_delete_files_button"),
            )
          }
          SelectionActionChip(
            icon = Icons.Rounded.Edit,
            label = if (isEn) "Edit Tags" else "태그 수정",
            enabled = selectedTrackIds.size == 1,
            containerColor = Color.White.copy(alpha = 0.1f),
            contentColor = if (selectedTrackIds.size == 1) TextPrimary else TextSecondary,
            onClick = { tagEditTrack = tracks.firstOrNull { it.id == selectedTrackIds.firstOrNull() } },
            modifier = Modifier.testTag("collection_edit_tags_button"),
          )
          SelectionActionChip(
            icon = Icons.Rounded.AutoAwesome,
            label = if (isEn) "Auto-tag" else "태그 자동 수정",
            enabled = hasSelected,
            containerColor = Color.White.copy(alpha = 0.1f),
            contentColor = if (hasSelected) TextPrimary else TextSecondary,
            onClick = { showAutoTagDialog = true },
            modifier = Modifier.testTag("collection_autotag_button"),
          )
          if (playlistTargets.isNotEmpty()) {
            SelectionActionChip(
              icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
              label = if (isEn) "Add to playlist" else "재생목록에 추가",
              enabled = hasSelected,
              containerColor = Color.White.copy(alpha = 0.1f),
              contentColor = if (hasSelected) TextPrimary else TextSecondary,
              onClick = { playlistPick = tracks.map { it.id }.filter { it in selectedTrackIds } to false },
              modifier = Modifier.testTag("collection_add_to_playlist_button"),
            )
            if (onMoveToPlaylist != null) {
              SelectionActionChip(
                icon = Icons.Rounded.DriveFileMove,
                label = if (isEn) "Move to playlist" else "다른 목록으로 이동",
                enabled = hasSelected,
                containerColor = Color.White.copy(alpha = 0.1f),
                contentColor = if (hasSelected) TextPrimary else TextSecondary,
                onClick = { playlistPick = tracks.map { it.id }.filter { it in selectedTrackIds } to true },
                modifier = Modifier.testTag("collection_move_to_playlist_button"),
              )
            }
          }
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
              revealTrackId = null
            },
            modifier = Modifier.testTag("collection_exit_select_button"),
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

/** 선택 단추 줄 맨 위의 큰 단추(아이콘 + 짧은 글). 한 줄에 다섯 개가 고르게 들어간다. */
@Composable
private fun QuickSelectionButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  enabled: Boolean,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .heightIn(min = 56.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(if (enabled) accent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.06f))
        .border(0.8.dp, Color.White.copy(alpha = if (enabled) 0.2f else 0.08f), RoundedCornerShape(14.dp))
        .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
        .padding(vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(icon, contentDescription = null, tint = if (enabled) Color.White else TextSecondary, modifier = Modifier.size(22.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = if (enabled) Color.White else TextSecondary,
      maxLines = 1,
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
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
  onLongClick: (() -> Unit)? = null,
  onFavoriteClick: () -> Unit,
  onEnterSelectForTrack: () -> Unit,
  onMoveUp: () -> Unit,
  onMoveDown: () -> Unit,
  dragHandleModifier: Modifier,
  onMenuDelete: () -> Unit = {},
  onMenuDeleteFile: (() -> Unit)? = null,
  onMenuToTop: () -> Unit = {},
  onMenuToBottom: () -> Unit = {},
  onMenuAddTo: (() -> Unit)? = null,
  onMenuMoveTo: (() -> Unit)? = null,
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
        .then(
          if (onLongClick != null) Modifier.combinedClickable(onLongClick = onLongClick, onClick = onClick)
          else Modifier.clickable(onClick = onClick),
        )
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
        imageVector = Icons.Rounded.Edit,
        contentDescription = if (isEn) "Edit tags of ${track.title}" else "${track.title} 태그 수정",
        tint = TextSecondary,
        modifier = Modifier.size(19.dp),
      )
    }
    // 세로 두 줄 단추: 누르면 메뉴(삭제·이동·태그 편집·재생목록에 추가), 끌면 순서 바꾸기
    var menuOpen by remember { mutableStateOf(false) }
    Box(
      modifier =
        Modifier
          .size(48.dp)
          .clip(CircleShape)
          .pointerInput(track.id) { detectTapGestures(onTap = { menuOpen = true }) }
          .then(dragHandleModifier)
          .testTag("collection_drag_handle_${track.id}"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.DragIndicator,
        contentDescription = if (isEn) "Menu or drag to reorder ${track.title}" else "${track.title} 메뉴 · 끌어서 순서 이동",
        tint = if (isDragged) Color.White else TextSecondary,
        modifier = Modifier.size(24.dp),
      )
      DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
        @Composable
        fun entry(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color = TextPrimary, action: () -> Unit) =
          DropdownMenuItem(
            text = { Text(label, color = color) },
            leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
            onClick = {
              menuOpen = false
              action()
            },
          )
        entry(if (isEn) "Edit tags" else "태그 편집", Icons.Rounded.Edit, action = onEnterSelectForTrack)
        onMenuAddTo?.let { entry(if (isEn) "Add to playlist" else "재생목록에 추가", Icons.AutoMirrored.Rounded.PlaylistAdd, action = it) }
        onMenuMoveTo?.let { entry(if (isEn) "Move to playlist" else "다른 재생목록으로 이동", Icons.Rounded.DriveFileMove, action = it) }
        if (canMoveUp) {
          entry(if (isEn) "Move to top" else "맨 위로 이동", Icons.Rounded.VerticalAlignTop, action = onMenuToTop)
          entry(if (isEn) "Move up" else "위로 한 칸", Icons.Rounded.KeyboardArrowUp, action = onMoveUp)
        }
        if (canMoveDown) {
          entry(if (isEn) "Move down" else "아래로 한 칸", Icons.Rounded.KeyboardArrowDown, action = onMoveDown)
          entry(if (isEn) "Move to bottom" else "맨 아래로 이동", Icons.Rounded.VerticalAlignBottom, action = onMenuToBottom)
        }
        entry(if (isEn) "Remove from this list only" else "이 목록에서만 빼기 (파일은 그대로)", Icons.Rounded.DeleteOutline, Color(0xFFFF5A5F), action = onMenuDelete)
        onMenuDeleteFile?.let { entry(if (isEn) "Delete file from storage" else "저장공간에서 파일 삭제", Icons.Rounded.DeleteForever, Color(0xFFFF5A5F), action = it) }
      }
    }
  }
}
