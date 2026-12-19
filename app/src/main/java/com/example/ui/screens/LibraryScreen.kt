package com.example.ui.screens

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MusicRepository
import com.example.data.SmartPlaylistEngine
import com.example.model.LanguageMode
import com.example.model.LibrarySearchResults
import com.example.model.LibrarySorter
import com.example.model.LibraryTab
import com.example.model.PlaylistItem
import com.example.model.SearchFilterScope
import com.example.model.SmartPlaylistItem
import com.example.model.SmartPlaylistRuleType
import com.example.model.SortOrder
import com.example.model.TrackItem
import com.example.ui.components.SquircleArtwork
import com.example.ui.components.SquircleShapeLarge
import com.example.ui.components.SquircleShapeMedium
import com.example.ui.components.TrackListRow
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MacAmpUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
  state: MacAmpUiState,
  onSelectTab: (LibraryTab) -> Unit,
  onToggleSearch: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSearchFilterScopeChange: (SearchFilterScope) -> Unit,
  onSortOrderChange: (SortOrder) -> Unit,
  onToggleSortDirection: () -> Unit,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onPlayPlaylistTracks: (Long, List<TrackItem>, Int, Boolean) -> Unit = { _, tracks, idx, shuffle ->
    onPlayTracks(tracks, idx, shuffle)
  },
  onToggleFavorite: (String) -> Unit,
  onOpenCollection: (
    title: String,
    tracks: List<TrackItem>,
    showPlayCounts: Boolean,
    playlistId: Long,
    filterKind: String,
  ) -> Unit,
  onOpenRecap: () -> Unit,
  onOpenVideo: () -> Unit,
  onOpenSettings: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onPickAudioFilesForPlaylist: (Long) -> Unit = {},
  onPickVaultFolder: () -> Unit,
  onCreatePlaylist: (String, List<String>) -> Unit,
  onAddTrackToPlaylist: (Long, String) -> Unit,
  onDeletePlaylist: (Long) -> Unit,
  onCreateSmartPlaylist: (String, SmartPlaylistRuleType, String?, Int, Int) -> Unit,
  onAutoGenerateSmartPlaylists: () -> Unit,
  onDeleteSmartPlaylist: (String) -> Unit,
  onPlayNext: (TrackItem) -> Unit,
  onAddToQueue: (TrackItem) -> Unit,
  onShareTrack: (TrackItem) -> Unit,
  onToggleMultiSelect: () -> Unit,
  onEnterMultiSelect: (String?) -> Unit = { _ -> onToggleMultiSelect() },
  onExitMultiSelect: () -> Unit = onToggleMultiSelect,
  onToggleTrackSelect: (String) -> Unit,
  onSelectAllTracks: (List<String>) -> Unit = {},
  onClearTrackSelection: () -> Unit = {},
  onDeleteSelectedTracks: () -> Unit = {},
  onDeleteSingleTrack: (String) -> Unit = {},
  // 저장공간에서 음악 파일 자체를 지우기
  onDeleteTrackFile: (String) -> Unit = {},
  onOpenAiCoverStudio: (String?) -> Unit = {},
  onOpenDownloader: (String) -> Unit = {},
  onSaveTags: (trackId: String, title: String, artist: String, album: String, genre: String) -> Unit = { _, _, _, _, _ -> },
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val skin = LocalMacAmpSkin.current
  val focusManager = LocalFocusManager.current
  val searchFocusRequester = remember { FocusRequester() }
  var isSearchFocused by remember { mutableStateOf(false) }
  var showFilterChipsManual by remember { mutableStateOf(false) }
  var contextTrack by remember { mutableStateOf<TrackItem?>(null) }
  var deleteConfirmTrack by remember { mutableStateOf<TrackItem?>(null) }
  var tagEditTrack by remember { mutableStateOf<TrackItem?>(null) }
  var deleteFileConfirmTrack by remember { mutableStateOf<TrackItem?>(null) }
  var showCreatePlaylistDialog by remember { mutableStateOf(false) }
  var showCreateSmartDialog by remember { mutableStateOf(false) }

  val showScopeChips =
    showFilterChipsManual ||
      isSearchFocused ||
      state.isSearchVisible ||
      state.searchQuery.isNotBlank() ||
      state.searchFilterScope != SearchFilterScope.ALL

  Column(modifier = modifier.fillMaxSize()) {
    com.example.ui.components.MacOsTopBar(
      hasOtaUpdate = state.otaStatus?.hasUpdate == true,
      onHomeClick = { onSelectTab(LibraryTab.FOR_YOU) },
      onSearchClick = {
        showFilterChipsManual = true
        searchFocusRequester.requestFocus()
      },
      onVideoClick = onOpenVideo,
      onSettingsClick = onOpenSettings,
      isEn = isEn,
    )

    // Persistent Top Library Search Bar
    LibrarySearchBar(
      query = state.searchQuery,
      isEn = isEn,
      accent = skin.accent,
      focusRequester = searchFocusRequester,
      showFiltersActive = showScopeChips,
      onFocusChanged = { focused -> isSearchFocused = focused },
      onQueryChange = onSearchQueryChange,
      onClearQuery = {
        onSearchQueryChange("")
        onSearchFilterScopeChange(SearchFilterScope.ALL)
        focusManager.clearFocus()
      },
      onToggleFilters = { showFilterChipsManual = !showFilterChipsManual },
      onSearchSubmit = { focusManager.clearFocus() },
    )

    AnimatedVisibility(visible = showScopeChips) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SearchFilterScope.entries.forEach { scope ->
          val selected = state.searchFilterScope == scope
          Box(
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(if (selected) skin.accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f))
                .border(
                  width = 0.8.dp,
                  color = if (selected) skin.accent else Color.White.copy(alpha = 0.14f),
                  shape = CircleShape,
                )
                .clickable { onSearchFilterScopeChange(scope) }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("search_scope_${scope.name.lowercase()}"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (isEn) scope.labelEn else scope.labelKo,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              color = if (selected) Color.White else TextSecondary,
            )
          }
        }
      }
    }

    // Horizontal Category Pills matching reference screenshots _09 & _11
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LibraryTab.entries.forEach { tab ->
        val selected = state.selectedTab == tab
        Box(
          modifier =
            Modifier
              .clip(CircleShape)
              .background(if (selected) Color.White else Color.White.copy(alpha = 0.11f))
              .border(
                width = 0.8.dp,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.15f),
                shape = CircleShape,
              )
              .clickable {
                // 검색 중에 탭을 누르면 검색을 끝내고 그 탭으로
                if (state.searchQuery.isNotBlank()) onSearchQueryChange("")
                onSelectTab(tab)
              }
              .padding(horizontal = 16.dp, vertical = 9.dp)
              .testTag("tab_${tab.name.lowercase()}"),
        ) {
          Text(
            text = if (isEn) tab.labelEn else tab.labelKo,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color(0xFF0E1118) else TextPrimary,
          )
        }
      }
    }

    // 검색어가 있으면 어느 탭이든 검색 결과만 보인다
    when (if (state.searchQuery.isNotBlank()) LibraryTab.FOR_YOU else state.selectedTab) {
      LibraryTab.FOR_YOU ->
        if (state.searchQuery.isNotBlank()) {
          LibrarySearchResultsContent(
            query = state.searchQuery,
            scope = state.searchFilterScope,
            results = state.searchResults,
            activeTrackId = state.playback.currentTrack?.id,
            isEn = isEn,
            onPlayTracks = onPlayTracks,
            onToggleFavorite = onToggleFavorite,
            onMoreClick = { contextTrack = it },
            onOpenCollection = onOpenCollection,
            onClearSearch = {
              onSearchQueryChange("")
              onSearchFilterScopeChange(SearchFilterScope.ALL)
              focusManager.clearFocus()
            },
          )
        } else {
          ForYouContent(
            state = state,
            isEn = isEn,
            onPlayTracks = onPlayTracks,
            onOpenCollection = onOpenCollection,
            onOpenRecap = onOpenRecap,
            onPickAudioFiles = onPickAudioFiles,
            onPickVaultFolder = onPickVaultFolder,
            onOpenAiCoverStudio = onOpenAiCoverStudio,
            onOpenDownloader = onOpenDownloader,
            onMoreClick = { contextTrack = it },
          )
        }
      LibraryTab.SONGS ->
        SongsContent(
          state = state,
          onOpenDownloader = onOpenDownloader,
          isEn = isEn,
          onSortOrderChange = onSortOrderChange,
          onToggleSortDirection = onToggleSortDirection,
          onPlayTracks = onPlayTracks,
          onToggleFavorite = onToggleFavorite,
          onMoreClick = { contextTrack = it },
          onToggleMultiSelect = onToggleMultiSelect,
          onEnterMultiSelect = onEnterMultiSelect,
          onExitMultiSelect = onExitMultiSelect,
          onToggleTrackSelect = onToggleTrackSelect,
          onSelectAllTracks = onSelectAllTracks,
          onClearTrackSelection = onClearTrackSelection,
          onDeleteSelectedTracks = onDeleteSelectedTracks,
          onDeleteSingleTrack = onDeleteSingleTrack,
          onSaveSelectedAsPlaylist = { showCreatePlaylistDialog = true },
          onPickVaultFolder = onPickVaultFolder,
          onPickAudioFiles = onPickAudioFiles,
        )
      LibraryTab.PLAYLISTS ->
        PlaylistsContent(
          state = state,
          isEn = isEn,
          onCreateClick = { showCreatePlaylistDialog = true },
          onCreateSmartClick = { showCreateSmartDialog = true },
          onAutoGenerateSmartPlaylists = onAutoGenerateSmartPlaylists,
          onOpenSmartPlaylist = { smart ->
            val title = if (isEn) smart.titleEn else smart.titleKo
            onOpenCollection(title, smart.tracks, smart.ruleType != SmartPlaylistRuleType.GENRE, -1L, "custom")
          },
          onPlaySmartPlaylist = { smart ->
            if (smart.tracks.isNotEmpty()) {
              onPlayTracks(smart.tracks, 0, false)
            }
          },
          onDeleteSmartPlaylist = onDeleteSmartPlaylist,
          onOpenPlaylist = { pl ->
            val trackMap = state.tracks.associateBy { it.id }
            val plTracks = pl.trackIds.mapNotNull { id -> trackMap[id] }
            onOpenCollection(pl.name, plTracks, false, pl.id, "playlist")
          },
          onDeletePlaylist = onDeletePlaylist,
        )
      LibraryTab.FOLDERS ->
        FoldersVaultContent(
          state = state,
          isEn = isEn,
          onDeletePlaylist = onDeletePlaylist,
          onPickVaultFolder = onPickVaultFolder,
          onPickAudioFiles = onPickAudioFiles,
          onPickAudioFilesForPlaylist = onPickAudioFilesForPlaylist,
          onPlayPlaylistTracks = onPlayPlaylistTracks,
          onOpenSystemFolder = { pl, plTracks ->
            onOpenCollection(pl.name, plTracks, false, pl.id, "playlist")
          },
          onOpenFolder = { folderName, tracks ->
            onOpenCollection(folderName, tracks, false, -1L, "folder")
          },
        )
      LibraryTab.ALBUMS -> {
        val sortedAlbums =
          remember(state.tracks, state.searchQuery) {
            LibrarySorter.filterAlbums(state.tracks, state.searchQuery)
          }
        GroupedGridContent(
          items = sortedAlbums,
          icon = Icons.Rounded.Album,
          isEn = isEn,
          searchQuery = state.searchQuery,
          onOpenGroup = { title, list ->
            onOpenCollection(title, list.sortedBy { it.title.lowercase() }, false, -1L, "album")
          },
        )
      }
      LibraryTab.ARTISTS -> {
        val sortedArtists =
          remember(state.tracks, state.searchQuery) {
            LibrarySorter.filterArtists(state.tracks, state.searchQuery)
          }
        GroupedGridContent(
          items = sortedArtists,
          icon = Icons.Rounded.Person,
          isEn = isEn,
          searchQuery = state.searchQuery,
          onOpenGroup = { title, list ->
            onOpenCollection(
              title,
              list.sortedWith(compareBy<TrackItem> { it.album.lowercase() }.thenBy { it.title.lowercase() }),
              false,
              -1L,
              "artist",
            )
          },
        )
      }
    }
  }

  contextTrack?.let { track ->
    TrackContextDialog(
      track = track,
      playlists = state.playlists,
      isEn = isEn,
      onDismiss = { contextTrack = null },
      onPlayNext = {
        onPlayNext(track)
        contextTrack = null
      },
      onAddToQueue = {
        onAddToQueue(track)
        contextTrack = null
      },
      onToggleFavorite = {
        onToggleFavorite(track.id)
        contextTrack = null
      },
      onAddToPlaylist = { plId ->
        onAddTrackToPlaylist(plId, track.id)
        contextTrack = null
      },
      onShare = {
        onShareTrack(track)
        contextTrack = null
      },
      onGenerateAiCover = {
        contextTrack = null
        onOpenAiCoverStudio(track.id)
      },
      onEditTags = {
        contextTrack = null
        tagEditTrack = track
      },
      onOpenFolder = {
        contextTrack = null
        onOpenCollection(track.folderName, state.tracks.filter { it.folderName == track.folderName }, false, -1L, "folder")
      },
      onDelete = {
        contextTrack = null
        deleteConfirmTrack = track
      },
      onDeleteFile = {
        contextTrack = null
        deleteFileConfirmTrack = track
      },
    )
  }

  deleteFileConfirmTrack?.let { track ->
    AlertDialog(
      onDismissRequest = { deleteFileConfirmTrack = null },
      title = { Text(if (isEn) "Delete the file from storage?" else "저장공간에서 파일을 지울까요?") },
      text = {
        Text(
          if (isEn) "'${track.title}' will be deleted from the phone storage and removed from all playlists. This cannot be undone."
          else "'${track.title}' 음악 파일을 휴대폰 저장공간에서 지우고 모든 재생목록에서도 뺍니다. 되돌릴 수 없습니다.",
        )
      },
      confirmButton = {
        TextButton(onClick = {
          onDeleteTrackFile(track.id)
          deleteFileConfirmTrack = null
        }, modifier = Modifier.testTag("delete_file_confirm")) { Text(if (isEn) "Delete file" else "파일 삭제", color = Color(0xFFFF5A5F)) }
      },
      dismissButton = { TextButton(onClick = { deleteFileConfirmTrack = null }) { Text(if (isEn) "Cancel" else "취소") } },
    )
  }

  deleteConfirmTrack?.let { track ->
    AlertDialog(
      onDismissRequest = { deleteConfirmTrack = null },
      title = { Text(if (isEn) "Delete from library?" else "보관함에서 삭제할까요?") },
      text = {
        Text(
          if (isEn) "'${track.title}' is removed from the library and all playlists. The music file on the phone stays."
          else "'${track.title}'을(를) 보관함과 모든 재생목록에서 뺍니다. 휴대폰의 음악 파일은 지우지 않습니다.",
        )
      },
      confirmButton = {
        TextButton(onClick = {
          onDeleteSingleTrack(track.id)
          deleteConfirmTrack = null
        }) { Text(if (isEn) "Delete" else "삭제", color = Color(0xFFFF5A5F)) }
      },
      dismissButton = { TextButton(onClick = { deleteConfirmTrack = null }) { Text(if (isEn) "Cancel" else "취소") } },
    )
  }

  tagEditTrack?.let { track ->
    TrackTagEditDialog(
      track = track,
      isEn = isEn,
      onDismiss = { tagEditTrack = null },
      onSave = { title, artist, album, genre ->
        onSaveTags(track.id, title, artist, album, genre)
        tagEditTrack = null
      },
    )
  }

  if (showCreatePlaylistDialog) {
    CreatePlaylistDialog(
      isEn = isEn,
      onDismiss = { showCreatePlaylistDialog = false },
      onCreate = { name ->
        onCreatePlaylist(name, state.selectedTrackIds.toList())
        showCreatePlaylistDialog = false
      },
    )
  }

  if (showCreateSmartDialog) {
    CreateSmartPlaylistDialog(
      availableGenres = SmartPlaylistEngine.extractAvailableGenres(state.tracks),
      isEn = isEn,
      onDismiss = { showCreateSmartDialog = false },
      onCreate = { title, ruleType, filterValue, minPlays, maxTracks ->
        onCreateSmartPlaylist(title, ruleType, filterValue, minPlays, maxTracks)
        showCreateSmartDialog = false
      },
    )
  }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ForYouContent(
  state: MacAmpUiState,
  isEn: Boolean,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onOpenCollection: (String, List<TrackItem>, Boolean, Long, String) -> Unit,
  onOpenRecap: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onPickVaultFolder: () -> Unit,
  onOpenAiCoverStudio: (String?) -> Unit,
  onOpenDownloader: (String) -> Unit = {},
  // 홈의 곡을 길게 누르거나 ⋮ 단추: 태그 수정·삭제·폴더로 이동 메뉴
  onMoreClick: (TrackItem) -> Unit = {},
) {
  val skin = LocalMacAmpSkin.current
  val homeCtx = androidx.compose.ui.platform.LocalContext.current
  var homeLayout by remember { mutableStateOf(HomeLayout.load(homeCtx)) }
  var showHomeEditor by remember { mutableStateOf(false) }
  // 칸마다 사용자가 정한 곡 수(0 = 기본)
  fun <T> List<T>.lim(key: String, def: Int = 0): List<T> {
    val n = homeLayout.limit(key, def)
    return if (n > 0) take(n) else this
  }
  val featured = state.tracks.lim("featured", 8)
  val favorites = state.favoriteTracks.ifEmpty { state.tracks }.lim("favorites")
  val recent = state.recentTracks.lim("recent")
  val mostPlayed = state.mostPlayedTracks.lim("mostplayed")
  val added = remember(state.tracks) { state.tracks.sortedByDescending { it.dateAdded } }.lim("added", 12)
  val shuffled = remember(state.tracks.size) { state.tracks.shuffled() }.lim("shuffle", 12)
  if (showHomeEditor) {
    HomeLayoutDialog(
      layout = homeLayout,
      isEn = isEn,
      onDismiss = { showHomeEditor = false },
      onSave = {
        homeLayout = it
        HomeLayout.save(homeCtx, it)
        showHomeEditor = false
      },
    )
  }
  val sections: Map<String, androidx.compose.foundation.lazy.LazyListScope.() -> Unit> = mapOf(
    "download" to {
      // 받기: 검색창 한 줄. 검색하면 받기 화면에 결과가 세로로 길게 나온다
      item(key = "home_download") {
        com.example.download.DownloadHomeBar(onSearch = onOpenDownloader, modifier = Modifier.padding(horizontal = 16.dp))
      }
    },
    "added" to {
      item(key = "home_added") {
        CoverStrip(if (isEn) "Recently Added" else "최근 추가", added, homeLayout.cardDp("added"), onPlayTracks, onMoreClick)
      }
    },
    "shuffle" to {
      item(key = "home_shuffle") {
        CoverStrip(if (isEn) "Shuffle Picks" else "무작위 추천", shuffled, homeLayout.cardDp("shuffle"), onPlayTracks, onMoreClick)
      }
    },
    "featured" to {
      // Top Featured Carousel
      item {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          itemsIndexed(featured) { idx, track ->
            Column(
              modifier =
                Modifier
                  .width(homeLayout.cardDp("featured").dp)
                  .combinedClickable(onLongClick = { onMoreClick(track) }) { onPlayTracks(featured, idx, false) },
            ) {
              Box {
                SquircleArtwork(track = track, size = homeLayout.cardDp("featured").dp, cornerRadius = 18.dp)
                Box(
                  modifier =
                    Modifier
                      .align(Alignment.BottomEnd)
                      .padding(8.dp)
                      .size(30.dp)
                      .clip(CircleShape)
                      .background(Color.Black.copy(alpha = 0.55f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "재생",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Spacer(Modifier.height(8.dp))
              Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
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
          }
        }
      }
    },
    "import" to {
      // 폴더 스캔 · 파일 추가 단추 줄
      item {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier
                .weight(1f)
                .clip(SquircleShapeMedium)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, Color.White.copy(alpha = 0.14f), SquircleShapeMedium)
                .clickable(onClick = onPickVaultFolder)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("import_vault_button"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = skin.accent, modifier = Modifier.size(20.dp))
              Text(
                text = if (isEn) "Scan Folder" else "폴더 스캔",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
              )
            }
          }
          Box(
            modifier =
              Modifier
                .weight(1f)
                .clip(SquircleShapeMedium)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, Color.White.copy(alpha = 0.14f), SquircleShapeMedium)
                .clickable(onClick = onPickAudioFiles)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("import_mp3_button"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = skin.accent, modifier = Modifier.size(20.dp))
              Text(
                text = if (isEn) "Pick MP3 Files" else "MP3 파일 추가",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
              )
            }
          }
        }
      }
    },
    "aicover" to {
      // AI Album Art Generator Card for tracks missing cover art or metadata
      item {
        val missingCount = state.tracksMissingMetadata.size
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp)
              .clip(SquircleShapeMedium)
              .background(skin.accent.copy(alpha = 0.14f))
              .border(0.9.dp, skin.accent.copy(alpha = 0.42f), SquircleShapeMedium)
              .clickable { onOpenAiCoverStudio(state.tracksMissingMetadata.firstOrNull()?.id) }
              .padding(horizontal = 14.dp, vertical = 12.dp)
              .testTag("for_you_ai_cover_studio_card"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(skin.accent.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = if (isEn) "AI Album Cover Studio" else "AI 앨범 커버 스튜디오",
              tint = skin.accent,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isEn) "AI Album Art Studio" else "AI 앨범 커버 스튜디오",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
            )
            Text(
              text =
                if (missingCount > 0) {
                  if (isEn) "$missingCount tracks missing artwork or tags · Sample AI preview"
                  else "커버/태그 누락 ${missingCount}곡 · 제목·아티스트 기반 샘플 생성"
                } else {
                  if (isEn) "Generate custom covers from song title & artist tags"
                  else "곡 제목·아티스트 태그 기반 맞춤 커버 아트 생성"
                },
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = TextSecondary,
          )
        }
      }
    },
    "favorites" to {
      // 내 즐겨 찾기 > (2-row compact horizontal columns matching _11)
      item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          SectionHeaderRow(
            title = if (isEn) "My Favorites" else "내 즐겨 찾기",
            onHeaderClick = {
              onOpenCollection(if (isEn) "My Favorites" else "내 즐겨 찾기", favorites, false, -1L, "favorites")
            },
          )
          val pairs = favorites.chunked(2)
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(pairs) { columnTracks ->
              Column(
                modifier = Modifier.width(268.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                columnTracks.forEach { t ->
                  val idx = favorites.indexOf(t).coerceAtLeast(0)
                  Row(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .clip(SquircleShapeMedium)
                        .background(Color.White.copy(alpha = 0.05f))
                        .combinedClickable(onLongClick = { onMoreClick(t) }) { onPlayTracks(favorites, idx, false) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    SquircleArtwork(track = t, size = 48.dp, cornerRadius = 11.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = t.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = t.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    IconButton(onClick = { onMoreClick(t) }) {
                      Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = if (isEn) "More for ${t.title}" else "${t.title} 메뉴(수정·삭제·폴더)",
                        tint = TextPrimary,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    "recent" to {
      // 최근 재생 > + 리캡 보기 pill button
      item {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier =
                Modifier
                  .weight(1f)
                  .clickable {
                    onOpenCollection(if (isEn) "Recently Played" else "최근 재생", recent, false, -1L, "recent")
                  },
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isEn) "Recently Played" else "최근 재생",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
              )
              Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextSecondary)
            }
            Box(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(skin.accent.copy(alpha = 0.24f))
                  .border(0.8.dp, skin.accent.copy(alpha = 0.65f), CircleShape)
                  .clickable(onClick = onOpenRecap)
                  .padding(horizontal = 14.dp, vertical = 7.dp)
                  .testTag("view_recap_button"),
            ) {
              Text(
                text = if (isEn) "View Recap" else "리캡 보기",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
              )
            }
          }
  
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            itemsIndexed(recent.take(8)) { idx, track ->
              Column(
                modifier =
                  Modifier
                    .width(126.dp)
                    .combinedClickable(onLongClick = { onMoreClick(track) }) { onPlayTracks(recent, idx, false) },
              ) {
                SquircleArtwork(track = track, size = 126.dp, cornerRadius = 16.dp)
                Spacer(Modifier.height(6.dp))
                Text(
                  text = track.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = TextPrimary,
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
            }
          }
        }
      }
    },
    "mostplayed" to {
      // 최다 재생 >
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionHeaderRow(
            title = if (isEn) "Most Played" else "최다 재생",
            onHeaderClick = {
              onOpenCollection(if (isEn) "Most Played" else "최다 재생", mostPlayed, true, -1L, "most_played")
            },
          )
          mostPlayed.take(4).forEachIndexed { idx, track ->
            TrackListRow(
              track = track,
              isActive = state.playback.currentTrack?.id == track.id,
              showPlayCount = true,
              onClick = { onPlayTracks(mostPlayed, idx, false) },
              onFavoriteClick = {},
              onMoreClick = { onMoreClick(track) },
              modifier = Modifier.padding(horizontal = 8.dp),
            )
          }
        }
      }
    },
  )

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    if (state.tracks.isEmpty()) {
      item {
        EmptyLibraryOnboardingCard(
          isEn = isEn,
          accentColor = skin.accent,
          onPickVaultFolder = onPickVaultFolder,
          onPickAudioFiles = onPickAudioFiles,
          onOpenDownloader = onOpenDownloader,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
      return@LazyColumn
    }

    // 홈 편집: 보일 칸과 순서를 사용자가 정한다
    item(key = "home_edit") {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = { showHomeEditor = true }, modifier = Modifier.testTag("home_edit_button")) {
          Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (isEn) "Customize Home" else "홈 편집")
        }
      }
    }
    homeLayout.order.filter { it !in homeLayout.hidden }.forEach { key -> sections[key]?.invoke(this) }
  }
}

@Composable
private fun SongsContent(
  state: MacAmpUiState,
  isEn: Boolean,
  onSortOrderChange: (SortOrder) -> Unit,
  onToggleSortDirection: () -> Unit,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onMoreClick: (TrackItem) -> Unit,
  onToggleMultiSelect: () -> Unit,
  onEnterMultiSelect: (String?) -> Unit,
  onExitMultiSelect: () -> Unit,
  onToggleTrackSelect: (String) -> Unit,
  onSelectAllTracks: (List<String>) -> Unit,
  onClearTrackSelection: () -> Unit,
  onDeleteSelectedTracks: () -> Unit,
  onDeleteSingleTrack: (String) -> Unit,
  onSaveSelectedAsPlaylist: () -> Unit,
  onPickVaultFolder: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onOpenDownloader: (String) -> Unit = {},
) {
  val skin = LocalMacAmpSkin.current
  val list = state.sortedFilteredTracks
  var showSortMenu by remember { mutableStateOf(false) }

  val songsListState = androidx.compose.foundation.lazy.rememberLazyListState()
  Box(modifier = Modifier.fillMaxSize()) {
  LazyColumn(
    state = songsListState,
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 20.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (isEn) "${list.size} Songs" else "${list.size} 노래",
          style = MaterialTheme.typography.titleMedium,
          color = TextSecondary,
          modifier = Modifier.weight(1f),
        )
        Box {
          Row(
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.09f))
                .border(0.8.dp, skin.accent.copy(alpha = 0.45f), CircleShape)
                .clickable { showSortMenu = true }
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("library_sort_menu_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Sort,
              contentDescription = if (isEn) "Sort Options" else "정렬 옵션",
              tint = skin.accent,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = if (isEn) state.sortOrder.labelEn else state.sortOrder.labelKo,
              style = MaterialTheme.typography.labelLarge,
              color = TextPrimary,
              maxLines = 1,
            )
            Icon(
              imageVector = Icons.Rounded.ArrowDropDown,
              contentDescription = null,
              tint = TextSecondary,
              modifier = Modifier.size(18.dp),
            )
          }
          DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
            SortOrder.entries.forEach { order ->
              val isSelected = state.sortOrder == order
              DropdownMenuItem(
                text = {
                  Text(
                    text = if (isEn) order.labelEn else order.labelKo,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  )
                },
                trailingIcon = {
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.Rounded.Check,
                      contentDescription = null,
                      tint = skin.accent,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                },
                onClick = {
                  onSortOrderChange(order)
                  showSortMenu = false
                },
                modifier = Modifier.testTag("sort_menu_${order.name.lowercase()}"),
              )
            }
          }
        }
        IconButton(
          onClick = onToggleSortDirection,
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .testTag("library_sort_direction_button"),
        ) {
          Icon(
            imageVector =
              if (state.sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
            contentDescription =
              if (state.sortAscending) {
                if (isEn) "Sort ascending" else "오름차순 정렬"
              } else {
                if (isEn) "Sort descending" else "내림차순 정렬"
              },
            tint = skin.accent,
          )
        }
        IconButton(
          onClick = onToggleMultiSelect,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("library_multiselect_button"),
        ) {
          Icon(
            imageVector = if (state.isMultiSelectMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
            contentDescription = if (isEn) "Multi-select" else "선택 · 삭제",
            tint = if (state.isMultiSelectMode) skin.accent else TextPrimary,
          )
        }
      }
    }

    if (state.isMultiSelectMode && list.isNotEmpty()) {
      item {
        val selectedCount = state.selectedTrackIds.size
        val hasSelected = selectedCount > 0
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp)
              .clip(SquircleShapeLarge)
              .background(Color.White.copy(alpha = 0.08f))
              .border(0.9.dp, skin.accent.copy(alpha = 0.42f), SquircleShapeLarge)
              .padding(12.dp)
              .testTag("songs_selection_bar"),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text =
              if (isEn) "Tap tracks to select or deselect ($selectedCount/${list.size})"
              else "파일을 눌러 선택하거나 선택 해제하세요 ($selectedCount/${list.size}곡 선택됨)",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            SongsActionChip(
              icon = Icons.Rounded.DeleteOutline,
              label = if (isEn) "Delete ($selectedCount)" else "삭제 ($selectedCount)",
              enabled = hasSelected,
              containerColor = if (hasSelected) Color(0xFFD9383A) else Color.White.copy(alpha = 0.06f),
              contentColor = if (hasSelected) Color.White else TextSecondary,
              onClick = onDeleteSelectedTracks,
              modifier = Modifier.testTag("songs_delete_selected_button"),
            )
            SongsActionChip(
              icon = Icons.Rounded.SelectAll,
              label = if (isEn) "Select All" else "전체 선택",
              enabled = selectedCount < list.size,
              containerColor = Color.White.copy(alpha = 0.1f),
              contentColor = TextPrimary,
              onClick = { onSelectAllTracks(list.map { it.id }) },
              modifier = Modifier.testTag("songs_select_all_button"),
            )
            SongsActionChip(
              icon = Icons.Rounded.Deselect,
              label = if (isEn) "Deselect All" else "전체 선택 해제",
              enabled = hasSelected,
              containerColor = Color.White.copy(alpha = 0.1f),
              contentColor = if (hasSelected) TextPrimary else TextSecondary,
              onClick = onClearTrackSelection,
              modifier = Modifier.testTag("songs_deselect_all_button"),
            )
            SongsActionChip(
              icon = Icons.Rounded.Close,
              label = if (isEn) "Cancel Select" else "선택 해제",
              enabled = true,
              containerColor = skin.accent.copy(alpha = 0.22f),
              contentColor = Color.White,
              onClick = onExitMultiSelect,
              modifier = Modifier.testTag("songs_exit_select_button"),
            )
            if (hasSelected) {
              SongsActionChip(
                icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                label = if (isEn) "Playlist ($selectedCount)" else "목록 저장 ($selectedCount)",
                enabled = true,
                containerColor = Color.White.copy(alpha = 0.1f),
                contentColor = TextPrimary,
                onClick = onSaveSelectedAsPlaylist,
                modifier = Modifier.testTag("songs_save_playlist_button"),
              )
            }
          }
        }
      }
    }

    // Quick-access Sort Chips (Date Added, Album, Artist, Title, Most Played, Recent)
    item {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SortOrder.entries.forEach { order ->
          val selected = state.sortOrder == order
          Row(
            modifier =
              Modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .background(
                  if (selected) skin.accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f),
                )
                .border(
                  width = 0.8.dp,
                  color = if (selected) skin.accent else Color.White.copy(alpha = 0.14f),
                  shape = CircleShape,
                )
                .clickable { onSortOrderChange(order) }
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("sort_chip_${order.name.lowercase()}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = if (isEn) order.labelEn else order.labelKo,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
              color = if (selected) Color.White else TextSecondary,
            )
            if (selected) {
              Icon(
                imageVector =
                  if (state.sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = null,
                tint = skin.accent,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
    }

    if (list.isNotEmpty()) {
      item {
        ShuffleAndPlayButtons(
          isEn = isEn,
          onShuffle = { onPlayTracks(list, 0, true) },
          onPlay = { onPlayTracks(list, 0, false) },
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
    }

    if (list.isEmpty()) {
      item {
        if (state.searchQuery.isBlank()) {
          EmptyLibraryOnboardingCard(
            isEn = isEn,
            accentColor = skin.accent,
            onPickVaultFolder = onPickVaultFolder,
            onPickAudioFiles = onPickAudioFiles,
            onOpenDownloader = onOpenDownloader,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          )
        } else {
          SearchEmptyStateCard(
            message =
              if (isEn) "No matching songs found for \"${state.searchQuery.trim()}\""
              else "\"${state.searchQuery.trim()}\"에 일치하는 곡이 없습니다",
          )
        }
      }
    } else {
      itemsIndexed(list, key = { _, t -> t.id }) { idx, track ->
        val subtitleOverride =
          when (state.sortOrder) {
            SortOrder.ALBUM -> "${track.album} · ${track.artist}"
            SortOrder.DATE_ADDED ->
              "${track.artist} · ${formatTrackDateAdded(LibrarySorter.effectiveDateAdded(track), isEn)}"
            else -> null
          }
        if (state.isMultiSelectMode) {
          val checked = track.id in state.selectedTrackIds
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
                .clickable { onToggleTrackSelect(track.id) }
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("songs_select_row_$idx"),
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
            SquircleArtwork(track = track, size = 46.dp, cornerRadius = 11.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  if (checked) {
                    val base = subtitleOverride ?: track.artist
                    if (isEn) "$base · Tap to deselect" else "$base · 탭하면 선택 해제"
                  } else {
                    subtitleOverride ?: track.artist
                  },
                style = MaterialTheme.typography.bodySmall,
                color = if (checked) skin.accent else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (checked) {
              IconButton(
                onClick = { onDeleteSingleTrack(track.id) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("songs_row_delete_$idx"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteOutline,
                  contentDescription = if (isEn) "Delete ${track.title}" else "${track.title} 삭제",
                  tint = Color(0xFFFF6B6B),
                )
              }
            }
          }
        } else {
          TrackListRow(
            track = track,
            isActive = state.playback.currentTrack?.id == track.id,
            showPlayCount = state.sortOrder == SortOrder.MOST_PLAYED,
            subtitleOverride = subtitleOverride,
            onClick = { onPlayTracks(list, idx, false) },
            onFavoriteClick = { onToggleFavorite(track.id) },
            onMoreClick = { onMoreClick(track) },
            onLongClick = { onEnterMultiSelect(track.id) },
            modifier = Modifier.padding(horizontal = 8.dp),
          )
        }
      }
    }
  }
  // 곡이 많을 때 맨 위·맨 아래로 바로 가기
  val playingId = state.playback.currentTrack?.id
  com.example.ui.components.ScrollJumpButtons(
    listState = songsListState,
    isEn = isEn,
    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 24.dp),
    playingIndexInList = if (playingId == null) -1 else list.indexOfFirst { it.id == playingId },
    listSize = list.size,
  )
  }
}

@Composable
private fun SongsActionChip(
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

private fun formatTrackDateAdded(timestampMs: Long, isEn: Boolean): String {
  if (timestampMs <= 0L) return if (isEn) "Unknown date" else "날짜 없음"
  val pattern = if (isEn) "MMM d, yyyy" else "yyyy.MM.dd"
  return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
}

@Composable
private fun EmptyLibraryOnboardingCard(
  isEn: Boolean,
  accentColor: Color,
  onPickVaultFolder: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onOpenDownloader: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeLarge)
        .background(Color.White.copy(alpha = 0.06f))
        .border(0.9.dp, accentColor.copy(alpha = 0.36f), SquircleShapeLarge)
        .padding(horizontal = 20.dp, vertical = 26.dp)
        .testTag("empty_library_onboarding_card"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 앱을 처음 설치해 곡이 없을 때: 유튜브 MP3·MP4 다운로더를 폴더 스캔·파일 추가보다 맨 앞에 둔다
    com.example.download.DownloadHomeBar(onSearch = onOpenDownloader, modifier = Modifier.testTag("empty_library_downloader"))
    Box(
      modifier =
        Modifier
          .size(60.dp)
          .clip(SquircleShapeMedium)
          .background(accentColor.copy(alpha = 0.18f))
          .border(1.dp, accentColor.copy(alpha = 0.45f), SquircleShapeMedium),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.MusicNote,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(30.dp),
      )
    }
    Text(
      text = if (isEn) "Your Music Library Is Empty" else "음악 라이브러리가 비어 있습니다",
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.Bold,
      color = TextPrimary,
    )
    Text(
      text =
        if (isEn) "Download MP3/MP4 from YouTube right here, or scan a folder / import local audio files."
        else "유튜브에서 MP3·MP4를 바로 받거나, 음악 폴더를 스캔해 가져와 재생을 시작하세요.",
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
    )
    Spacer(Modifier.height(4.dp))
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
            .background(accentColor)
            .clickable(onClick = onPickVaultFolder)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("empty_library_scan_folder_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.CreateNewFolder,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = if (isEn) "Scan Folder" else "폴더 스캔",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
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
            .clickable(onClick = onPickAudioFiles)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("empty_library_pick_files_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.AudioFile,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = if (isEn) "Pick Files" else "파일 가져오기",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun PlaylistsContent(
  state: MacAmpUiState,
  isEn: Boolean,
  onCreateClick: () -> Unit,
  onCreateSmartClick: () -> Unit,
  onAutoGenerateSmartPlaylists: () -> Unit,
  onOpenSmartPlaylist: (SmartPlaylistItem) -> Unit,
  onPlaySmartPlaylist: (SmartPlaylistItem) -> Unit,
  onDeleteSmartPlaylist: (String) -> Unit,
  onOpenPlaylist: (PlaylistItem) -> Unit,
  onDeletePlaylist: (Long) -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  val q = state.searchQuery.trim().lowercase()
  val visibleSmartPlaylists =
    remember(state.smartPlaylists, q) {
      if (q.isEmpty()) state.smartPlaylists
      else state.smartPlaylists.filter { smart ->
        smart.titleEn.lowercase().contains(q) ||
          smart.titleKo.lowercase().contains(q) ||
          smart.subtitleEn.lowercase().contains(q) ||
          smart.subtitleKo.lowercase().contains(q) ||
          smart.tracks.any {
            it.title.lowercase().contains(q) ||
              it.artist.lowercase().contains(q) ||
              it.album.lowercase().contains(q)
          }
      }
    }
  val visiblePlaylists =
    remember(state.playlists, q) {
      if (q.isEmpty()) state.playlists
      else state.playlists.filter { it.name.lowercase().contains(q) }
    }
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = skin.accent,
            modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (isEn) "Smart Playlists" else "스마트 재생목록",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
          )
        }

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
                .background(skin.accent.copy(alpha = 0.22f))
                .border(0.8.dp, skin.accent.copy(alpha = 0.6f), SquircleShapeMedium)
                .clickable(onClick = onAutoGenerateSmartPlaylists)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("auto_generate_smart_playlists_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (isEn) "Auto-Generate" else "자동 생성",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
              maxLines = 1,
            )
          }

          Row(
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(SquircleShapeMedium)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.8.dp, Color.White.copy(alpha = 0.16f), SquircleShapeMedium)
                .clickable(onClick = onCreateSmartClick)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("create_smart_playlist_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              tint = skin.accent,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (isEn) "Smart Rule" else "스마트 규칙",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = TextPrimary,
              maxLines = 1,
            )
          }
        }
      }
    }

    items(visibleSmartPlaylists, key = { it.id }) { smart ->
      val ruleIcon =
        when (smart.ruleType) {
          SmartPlaylistRuleType.PLAY_FREQUENCY,
          SmartPlaylistRuleType.MOST_PLAYED -> Icons.AutoMirrored.Rounded.TrendingUp
          SmartPlaylistRuleType.ARTIST_POPULARITY -> Icons.Rounded.Star
          SmartPlaylistRuleType.GENRE -> Icons.Rounded.MusicNote
          SmartPlaylistRuleType.RECENTLY_ADDED -> Icons.Rounded.Add
        }
      val ruleBadgeLabel = if (isEn) smart.ruleType.labelEn else smart.ruleType.labelKo
      val title = if (isEn) smart.titleEn else smart.titleKo
      val subtitle = if (isEn) smart.subtitleEn else smart.subtitleKo

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.8.dp, skin.accent.copy(alpha = 0.28f), SquircleShapeLarge)
            .clickable { onOpenSmartPlaylist(smart) }
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("smart_playlist_card_${smart.id}"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(52.dp)
              .clip(SquircleShapeMedium)
              .background(skin.accent.copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = ruleIcon,
            contentDescription = ruleBadgeLabel,
            tint = skin.accent,
            modifier = Modifier.size(26.dp),
          )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Box(
              modifier =
                Modifier
                  .clip(CircleShape)
                  .background(skin.accent.copy(alpha = 0.22f))
                  .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
              Text(
                text = ruleBadgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
              )
            }
          }
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (smart.tracks.isNotEmpty()) {
          IconButton(
            onClick = { onPlaySmartPlaylist(smart) },
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .testTag("play_smart_${smart.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = if (isEn) "Play $title" else "$title 재생",
              tint = skin.accent,
            )
          }
        }
        IconButton(
          onClick = { onDeleteSmartPlaylist(smart.id) },
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .testTag("delete_smart_${smart.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = if (isEn) "Delete $title" else "$title 삭제",
            tint = TextSecondary,
          )
        }
      }
    }

    item {
      Spacer(Modifier.height(4.dp))
      Text(
        text = if (isEn) "My Playlists" else "내 재생목록",
        style = MaterialTheme.typography.titleLarge,
        color = TextPrimary,
      )
    }

    item {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(skin.accent.copy(alpha = 0.2f))
            .border(0.8.dp, skin.accent.copy(alpha = 0.5f), SquircleShapeLarge)
            .clickable(onClick = onCreateClick)
            .padding(16.dp)
            .testTag("create_manual_playlist_button"),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Text(
          text = if (isEn) "Create New Playlist" else "새 재생목록 만들기",
          style = MaterialTheme.typography.titleMedium,
          color = Color.White,
        )
      }
    }
    items(visiblePlaylists, key = { it.id }) { pl ->
      val firstTrack = pl.trackIds.firstOrNull()?.let { id -> state.tracks.firstOrNull { it.id == id } }
      val isSystemFolder = MusicRepository.isSystemFolderName(pl.name)
      var askDeletePl by remember { mutableStateOf(false) }
      if (askDeletePl) {
        ConfirmDeleteFolderDialog(pl.name, isEn, { askDeletePl = false }) { askDeletePl = false; onDeletePlaylist(pl.id) }
      }
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(
              if (isSystemFolder) skin.accent.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.06f),
            )
            .border(
              width = 0.8.dp,
              color = if (isSystemFolder) skin.accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.1f),
              shape = SquircleShapeLarge,
            )
            .clickable { onOpenPlaylist(pl) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SquircleArtwork(track = firstTrack, size = 54.dp, cornerRadius = 14.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(pl.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            if (isSystemFolder) {
              Box(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .background(skin.accent.copy(alpha = 0.24f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
              ) {
                Text(
                  text = if (isEn) "Pinned" else "고정 폴더",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
              }
            }
          }
          Text(
            text = if (isEn) "${pl.trackIds.size} songs" else "${pl.trackIds.size}곡",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
        IconButton(
          onClick = { if (isSystemFolder) askDeletePl = true else onDeletePlaylist(pl.id) },
          modifier = Modifier.minimumInteractiveComponentSize(),
        ) {
          Icon(
            Icons.Rounded.DeleteOutline,
            contentDescription = if (isEn) "Delete playlist" else "재생목록 삭제",
            tint = TextSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun ConfirmDeleteFolderDialog(name: String, isEn: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "Delete \"$name\"?" else "\"$name\" 삭제") },
    text = {
      Text(
        if (isEn) "Only the list is removed. Songs stay in your library."
        else "목록만 지워집니다. 곡 파일은 그대로 남습니다.",
      )
    },
    confirmButton = { TextButton(onClick = onConfirm) { Text(if (isEn) "Delete" else "삭제") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "취소") } },
  )
}

@Composable
private fun FoldersVaultContent(
  state: MacAmpUiState,
  isEn: Boolean,
  onDeletePlaylist: (Long) -> Unit,
  onPickVaultFolder: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onPickAudioFilesForPlaylist: (Long) -> Unit,
  onPlayPlaylistTracks: (Long, List<TrackItem>, Int, Boolean) -> Unit,
  onOpenSystemFolder: (PlaylistItem, List<TrackItem>) -> Unit,
  onOpenFolder: (String, List<TrackItem>) -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  val q = state.searchQuery.trim().lowercase()
  val tracksById = remember(state.tracks) { state.tracks.associateBy { it.id } }

  val systemFolders =
    remember(state.playlists, tracksById, q) {
      state.playlists
        .filter { MusicRepository.isSystemFolderName(it.name) }
        .map { pl -> pl to pl.trackIds.mapNotNull { id -> tracksById[id] } }
        .filter { (pl, list) ->
          q.isEmpty() ||
            pl.name.lowercase().contains(q) ||
            list.any {
              it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
            }
        }
    }

  val grouped =
    remember(state.tracks, q) {
      state.tracks
        .groupBy { it.folderName }
        .entries
        .filter { (folder, list) ->
          q.isEmpty() ||
            folder.lowercase().contains(q) ||
            list.any {
              it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
            }
        }
        .sortedBy { it.key.lowercase() }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (systemFolders.isNotEmpty()) {
      item {
        Text(
          text = if (isEn) "Pinned Music Folders" else "내 폴더 · 즐겨찾기 / 애청곡",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = TextPrimary,
          modifier = Modifier.padding(top = 2.dp),
        )
      }

      items(systemFolders, key = { (pl, _) -> "sys_folder_${pl.id}" }) { (pl, list) ->
        var askDelete by remember { mutableStateOf(false) }
        if (askDelete) {
          ConfirmDeleteFolderDialog(pl.name, isEn, { askDelete = false }) { askDelete = false; onDeletePlaylist(pl.id) }
        }
        val isFavoritesFolder = pl.name == MusicRepository.SYSTEM_FOLDER_FAVORITES
        val folderIcon = if (isFavoritesFolder) Icons.Rounded.Favorite else Icons.Rounded.FolderSpecial
        val badgeColor = if (isFavoritesFolder) Color(0xFFFF4D6D) else skin.accent

        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(SquircleShapeLarge)
              .background(badgeColor.copy(alpha = 0.13f))
              .border(0.9.dp, badgeColor.copy(alpha = 0.42f), SquircleShapeLarge)
              .clickable { onOpenSystemFolder(pl, list) }
              .padding(horizontal = 14.dp, vertical = 12.dp)
              .testTag("system_folder_card_${pl.name}"),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .size(50.dp)
                .clip(SquircleShapeMedium)
                .background(badgeColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = folderIcon,
              contentDescription = pl.name,
              tint = badgeColor,
              modifier = Modifier.size(26.dp),
            )
          }
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = pl.name,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = TextPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (list.isEmpty()) {
                  if (isEn) "0 songs · Tap + to add music files"
                  else "0곡 · +를 눌러 음악 파일 추가"
                } else {
                  if (isEn) "${list.size} songs · Tap to play, reorder, or delete"
                  else "${list.size}곡 · 재생 · 순서 변경 · 삭제 가능"
                },
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (list.isNotEmpty()) {
            IconButton(
              onClick = { onPlayPlaylistTracks(pl.id, list, 0, false) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("system_folder_play_${pl.name}"),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = if (isEn) "Play ${pl.name}" else "${pl.name} 재생",
                tint = badgeColor,
              )
            }
          }
          IconButton(
            onClick = { onPickAudioFilesForPlaylist(pl.id) },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("system_folder_add_${pl.name}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = if (isEn) "Add files to ${pl.name}" else "${pl.name}에 음악 추가",
              tint = Color.White,
            )
          }
          IconButton(
            onClick = { askDelete = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("system_folder_delete_${pl.name}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = if (isEn) "Delete ${pl.name}" else "${pl.name} 삭제",
              tint = TextSecondary,
            )
          }
        }
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(SquircleShapeLarge)
              .background(Color.White.copy(alpha = 0.1f))
              .clickable(onClick = onPickVaultFolder)
              .padding(14.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = skin.accent)
            Text(if (isEn) "Add Folder" else "폴더 추가", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
          }
        }
        Box(
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(SquircleShapeLarge)
              .background(Color.White.copy(alpha = 0.1f))
              .clickable(onClick = onPickAudioFiles)
              .padding(14.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = skin.accent)
            Text(if (isEn) "Pick MP3" else "MP3 선택", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }

    if (grouped.isNotEmpty()) {
      item {
        Text(
          text = if (isEn) "Device Folders" else "기기 음악 폴더",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = TextSecondary,
          modifier = Modifier.padding(top = 4.dp),
        )
      }
    }

    items(grouped, key = { it.key }) { (folder, list) ->
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), SquircleShapeLarge)
            .clickable { onOpenFolder(folder, list) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(48.dp)
              .clip(SquircleShapeMedium)
              .background(skin.accent.copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.Folder, contentDescription = null, tint = skin.accent)
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(folder, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Text(
            text = if (isEn) "${list.size} audio files" else "${list.size}개 음원",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextSecondary)
      }
    }
  }
}

@Composable
private fun GroupedGridContent(
  items: List<Map.Entry<String, List<TrackItem>>>,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  isEn: Boolean,
  searchQuery: String,
  onOpenGroup: (String, List<TrackItem>) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (items.isEmpty()) {
      item {
        SearchEmptyStateCard(
          message =
            if (searchQuery.isNotBlank()) {
              if (isEn) "No matching results for \"${searchQuery.trim()}\""
              else "\"${searchQuery.trim()}\"에 일치하는 항목이 없습니다"
            } else {
              if (isEn) "Nothing here yet" else "표시할 항목이 없습니다"
            },
        )
      }
    } else {
      items(items, key = { it.key }) { (name, tracks) ->
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(SquircleShapeLarge)
              .background(Color.White.copy(alpha = 0.06f))
              .clickable { onOpenGroup(name, tracks) }
              .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SquircleArtwork(track = tracks.firstOrNull(), size = 52.dp, cornerRadius = 13.dp)
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (isEn) "${tracks.size} songs" else "${tracks.size}곡", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
          }
          Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        }
      }
    }
  }
}

@Composable
private fun LibrarySearchBar(
  query: String,
  isEn: Boolean,
  accent: Color,
  focusRequester: FocusRequester,
  showFiltersActive: Boolean,
  onFocusChanged: (Boolean) -> Unit,
  onQueryChange: (String) -> Unit,
  onClearQuery: () -> Unit,
  onToggleFilters: () -> Unit,
  onSearchSubmit: () -> Unit,
) {
  OutlinedTextField(
    value = query,
    onValueChange = onQueryChange,
    placeholder = {
      Text(
        text = if (isEn) "Search tracks, albums, or artists..." else "노래, 앨범, 아티스트 검색...",
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    leadingIcon = {
      Icon(
        imageVector = Icons.Rounded.Search,
        contentDescription = if (isEn) "Search library" else "라이브러리 검색",
        tint = if (query.isNotEmpty()) accent else TextSecondary,
      )
    },
    trailingIcon = {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (query.isNotEmpty()) {
          IconButton(
            onClick = onClearQuery,
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .testTag("library_search_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = if (isEn) "Clear search" else "검색어 지우기",
              tint = TextPrimary,
            )
          }
        }
        IconButton(
          onClick = onToggleFilters,
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .testTag("library_search_filter_toggle"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = if (isEn) "Filter search scope" else "검색 필터 범위",
            tint = if (showFiltersActive) accent else TextSecondary,
          )
        }
      }
    },
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onSearchSubmit() }),
    shape = RoundedCornerShape(16.dp),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Color.White.copy(alpha = 0.11f),
        unfocusedContainerColor = Color.White.copy(alpha = 0.07f),
        focusedBorderColor = accent,
        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = accent,
      ),
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp)
        .focusRequester(focusRequester)
        .onFocusChanged { onFocusChanged(it.isFocused) }
        .testTag("library_search_input"),
  )
}

@Composable
private fun LibrarySearchResultsContent(
  query: String,
  scope: SearchFilterScope,
  results: LibrarySearchResults,
  activeTrackId: String?,
  isEn: Boolean,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onToggleFavorite: (String) -> Unit,
  onMoreClick: (TrackItem) -> Unit,
  onOpenCollection: (title: String, tracks: List<TrackItem>, showPlayCounts: Boolean, playlistId: Long, filterKind: String) -> Unit,
  onClearSearch: () -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("library_search_results_list"),
    contentPadding = PaddingValues(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (isEn) "${results.totalCount} results (${scope.labelEn}) for \"${query.trim()}\""
            else "\"${query.trim()}\" ${scope.labelKo} 검색 결과 ${results.totalCount}건",
          style = MaterialTheme.typography.bodyMedium,
          color = TextSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        TextButton(
          onClick = onClearSearch,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("library_search_reset_button"),
        ) {
          Text(if (isEn) "Clear" else "초기화", color = skin.accent)
        }
      }
    }

    if (results.isEmpty) {
      item {
        SearchEmptyStateCard(
          message =
            if (isEn) "No matching tracks, albums, or artists for \"${query.trim()}\""
            else "\"${query.trim()}\"에 일치하는 노래, 앨범 또는 아티스트가 없습니다",
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
    }

    if (results.artists.isNotEmpty()) {
      item {
        Text(
          text = if (isEn) "Artists (${results.artists.size})" else "아티스트 (${results.artists.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
      item {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(results.artists, key = { "artist_${it.key}" }) { (artistName, artistTracks) ->
            Row(
              modifier =
                Modifier
                  .width(220.dp)
                  .clip(SquircleShapeMedium)
                  .background(Color.White.copy(alpha = 0.08f))
                  .border(0.8.dp, Color.White.copy(alpha = 0.14f), SquircleShapeMedium)
                  .clickable {
                    onOpenCollection(
                      artistName,
                      artistTracks.sortedWith(compareBy<TrackItem> { it.album.lowercase() }.thenBy { it.title.lowercase() }),
                      false,
                      -1L,
                      "artist",
                    )
                  }
                  .padding(10.dp)
                  .testTag("search_artist_result_$artistName"),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              SquircleArtwork(track = artistTracks.firstOrNull(), size = 46.dp, cornerRadius = 23.dp)
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = artistName,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (isEn) "${artistTracks.size} songs" else "${artistTracks.size}곡",
                  style = MaterialTheme.typography.bodySmall,
                  color = TextSecondary,
                )
              }
              Icon(Icons.Rounded.Person, contentDescription = null, tint = skin.accent, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    if (results.albums.isNotEmpty()) {
      item {
        Text(
          text = if (isEn) "Albums (${results.albums.size})" else "앨범 (${results.albums.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
      item {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(results.albums, key = { "album_${it.key}" }) { (albumName, albumTracks) ->
            Column(
              modifier =
                Modifier
                  .width(136.dp)
                  .clip(SquircleShapeMedium)
                  .background(Color.White.copy(alpha = 0.06f))
                  .border(0.8.dp, Color.White.copy(alpha = 0.12f), SquircleShapeMedium)
                  .clickable {
                    onOpenCollection(albumName, albumTracks.sortedBy { it.title.lowercase() }, false, -1L, "album")
                  }
                  .padding(8.dp)
                  .testTag("search_album_result_$albumName"),
            ) {
              SquircleArtwork(track = albumTracks.firstOrNull(), size = 120.dp, cornerRadius = 14.dp)
              Spacer(Modifier.height(6.dp))
              Text(
                text = albumName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = albumTracks.firstOrNull()?.artist ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    if (results.tracks.isNotEmpty()) {
      item {
        Text(
          text = if (isEn) "Tracks (${results.tracks.size})" else "노래 (${results.tracks.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = TextPrimary,
          modifier = Modifier.padding(horizontal = 16.dp),
        )
      }
      itemsIndexed(results.tracks, key = { _, t -> "search_track_${t.id}" }) { idx, track ->
        TrackListRow(
          track = track,
          isActive = activeTrackId == track.id,
          showPlayCount = false,
          subtitleOverride = "${track.artist} · ${track.album}",
          onClick = { onPlayTracks(results.tracks, idx, false) },
          onFavoriteClick = { onToggleFavorite(track.id) },
          onMoreClick = { onMoreClick(track) },
          modifier = Modifier.padding(horizontal = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun SearchEmptyStateCard(
  message: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(SquircleShapeLarge)
        .background(Color.White.copy(alpha = 0.06f))
        .border(0.8.dp, Color.White.copy(alpha = 0.12f), SquircleShapeLarge)
        .padding(horizontal = 20.dp, vertical = 28.dp)
        .testTag("library_search_empty_state"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Search,
      contentDescription = null,
      tint = TextSecondary,
      modifier = Modifier.size(32.dp),
    )
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = TextSecondary,
    )
  }
}

@Composable
fun ShuffleAndPlayButtons(
  isEn: Boolean,
  onShuffle: () -> Unit,
  onPlay: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val skin = LocalMacAmpSkin.current
  Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      modifier =
        Modifier
          .weight(1f)
          .clip(SquircleShapeMedium)
          .background(Color.White.copy(alpha = 0.1f))
          .border(0.8.dp, Color.White.copy(alpha = 0.15f), SquircleShapeMedium)
          .clickable(onClick = onShuffle)
          .padding(vertical = 13.dp)
          .testTag("shuffle_all_button"),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = skin.accent, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text(if (isEn) "Shuffle" else "셔플", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
    Row(
      modifier =
        Modifier
          .weight(1f)
          .clip(SquircleShapeMedium)
          .background(Color.White.copy(alpha = 0.1f))
          .border(0.8.dp, Color.White.copy(alpha = 0.15f), SquircleShapeMedium)
          .clickable(onClick = onPlay)
          .padding(vertical = 13.dp)
          .testTag("play_all_button"),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = skin.accent, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
      Text(if (isEn) "Play" else "재생", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
    }
  }
}

@Composable
private fun SectionHeaderRow(title: String, onHeaderClick: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable(onClick = onHeaderClick).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = TextSecondary)
  }
}

@Composable
private fun TrackContextDialog(
  track: TrackItem,
  playlists: List<PlaylistItem>,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onPlayNext: () -> Unit,
  onAddToQueue: () -> Unit,
  onToggleFavorite: () -> Unit,
  onAddToPlaylist: (Long) -> Unit,
  onShare: () -> Unit,
  onGenerateAiCover: () -> Unit,
  onEditTags: () -> Unit,
  onOpenFolder: (() -> Unit)? = null,
  onDelete: (() -> Unit)? = null,
  onDeleteFile: (() -> Unit)? = null,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    text = {
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
      ) {
        TextButton(
          onClick = onEditTags,
          modifier = Modifier.fillMaxWidth().testTag("track_context_edit_tags"),
        ) {
          Text(if (isEn) "Edit Tags (title, artist…)" else "태그 정보 수정 (제목·가수·앨범·장르)")
        }
        if (onOpenFolder != null && track.folderName.isNotBlank()) {
          TextButton(onClick = onOpenFolder, modifier = Modifier.fillMaxWidth().testTag("track_context_open_folder")) {
            Text(if (isEn) "Go to folder (${track.folderName})" else "폴더로 이동 (${track.folderName})")
          }
        }
        if (onDelete != null) {
          TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth().testTag("track_context_delete")) {
            Text(if (isEn) "Remove from library (keep file)" else "보관함에서만 빼기 (파일은 그대로)", color = Color(0xFFFF5A5F))
          }
        }
        if (onDeleteFile != null) {
          TextButton(onClick = onDeleteFile, modifier = Modifier.fillMaxWidth().testTag("track_context_delete_file")) {
            Text(if (isEn) "Delete file from storage" else "저장공간에서 파일 삭제", color = Color(0xFFFF5A5F))
          }
        }
        TextButton(
          onClick = onGenerateAiCover,
          modifier = Modifier.fillMaxWidth().testTag("track_context_ai_cover"),
        ) {
          Text(if (isEn) "Generate AI Album Art" else "AI 앨범 커버 생성")
        }
        TextButton(onClick = onPlayNext, modifier = Modifier.fillMaxWidth()) {
          Text(if (isEn) "Play Next" else "다음 곡으로 재생")
        }
        TextButton(onClick = onAddToQueue, modifier = Modifier.fillMaxWidth()) {
          Text(if (isEn) "Add to Queue" else "재생 대기열에 추가")
        }
        TextButton(onClick = onToggleFavorite, modifier = Modifier.fillMaxWidth()) {
          Text(
            if (track.isFavorite) {
              if (isEn) "Remove from Favorites" else "즐겨찾기에서 제거"
            } else {
              if (isEn) "Add to Favorites" else "즐겨찾기에 추가"
            },
          )
        }
        TextButton(onClick = onShare, modifier = Modifier.fillMaxWidth()) {
          Text(if (isEn) "Share Track" else "음악 파일 / 정보 전송(공유)")
        }
        if (playlists.isNotEmpty()) {
          Text(
            text = if (isEn) "Add to Playlist" else "재생목록에 추가",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
          )
          playlists.forEach { pl ->
            Row(
              modifier = Modifier.fillMaxWidth().clickable { onAddToPlaylist(pl.id) }.padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null)
              Spacer(Modifier.width(8.dp))
              Text(pl.name)
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Close" else "닫기") } },
  )
}

@Composable
private fun CreatePlaylistDialog(
  isEn: Boolean,
  onDismiss: () -> Unit,
  onCreate: (String) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "New Playlist" else "새 재생목록") },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(if (isEn) "Playlist Name" else "재생목록 이름") },
        singleLine = true,
      )
    },
    confirmButton = {
      TextButton(onClick = { if (name.isNotBlank()) onCreate(name) }) {
        Text(if (isEn) "Create" else "만들기")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "취소") } },
  )
}

@Composable
private fun CreateSmartPlaylistDialog(
  availableGenres: List<String>,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onCreate: (title: String, ruleType: SmartPlaylistRuleType, filterValue: String?, minPlayCount: Int, maxTracks: Int) -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  var ruleType by remember { mutableStateOf(SmartPlaylistRuleType.GENRE) }
  var title by remember { mutableStateOf("") }
  var genreInput by remember { mutableStateOf(availableGenres.firstOrNull() ?: "Synthwave") }
  var minPlays by remember { mutableIntStateOf(100) }
  var maxTracks by remember { mutableIntStateOf(20) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "New Smart Playlist" else "새 스마트 재생목록") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
          text = if (isEn) "Auto-Generation Rule" else "자동 생성 기준",
          style = MaterialTheme.typography.labelLarge,
          color = TextSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          SmartPlaylistRuleType.entries.forEach { candidate ->
            val selected = ruleType == candidate
            Box(
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .clip(CircleShape)
                  .background(
                    if (selected) skin.accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                  )
                  .border(
                    width = 0.8.dp,
                    color = if (selected) skin.accent else Color.White.copy(alpha = 0.16f),
                    shape = CircleShape,
                  )
                  .clickable { ruleType = candidate }
                  .padding(horizontal = 14.dp, vertical = 12.dp)
                  .testTag("smart_rule_${candidate.name.lowercase()}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = if (isEn) candidate.labelEn else candidate.labelKo,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else TextSecondary,
              )
            }
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text(if (isEn) "Playlist Title (optional)" else "재생목록 이름 (선택)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("smart_playlist_title_input"),
        )

        when (ruleType) {
          SmartPlaylistRuleType.GENRE -> {
            if (availableGenres.isNotEmpty()) {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                availableGenres.forEach { genre ->
                  val selected = genreInput.equals(genre, ignoreCase = true)
                  Box(
                    modifier =
                      Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(
                          if (selected) skin.accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                        )
                        .border(
                          width = 0.8.dp,
                          color = if (selected) skin.accent else Color.White.copy(alpha = 0.16f),
                          shape = CircleShape,
                        )
                        .clickable { genreInput = genre }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = genre,
                      style = MaterialTheme.typography.labelMedium,
                      color = if (selected) Color.White else TextSecondary,
                    )
                  }
                }
              }
            }
            OutlinedTextField(
              value = genreInput,
              onValueChange = { genreInput = it },
              label = { Text(if (isEn) "Genre" else "장르") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("smart_playlist_genre_input"),
            )
          }
          SmartPlaylistRuleType.PLAY_FREQUENCY -> {
            Text(
              text = if (isEn) "Minimum Play Count" else "최소 재생 횟수",
              style = MaterialTheme.typography.labelLarge,
              color = TextSecondary,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(0, 10, 100, 200, 400).forEach { threshold ->
                val selected = minPlays == threshold
                Box(
                  modifier =
                    Modifier
                      .heightIn(min = 48.dp)
                      .clip(CircleShape)
                      .background(
                        if (selected) skin.accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                      )
                      .border(
                        width = 0.8.dp,
                        color = if (selected) skin.accent else Color.White.copy(alpha = 0.16f),
                        shape = CircleShape,
                      )
                      .clickable { minPlays = threshold }
                      .padding(horizontal = 12.dp, vertical = 8.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = if (threshold == 0) (if (isEn) "Any" else "전체") else "≥ $threshold",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Color.White else TextSecondary,
                  )
                }
              }
            }
          }
          SmartPlaylistRuleType.ARTIST_POPULARITY -> {
            Text(
              text =
                if (isEn) "Automatically ranks tracks by total artist plays in Room."
                else "Room 데이터베이스의 아티스트 누적 재생수를 기준으로 자동 정렬됩니다.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
          SmartPlaylistRuleType.MOST_PLAYED -> {
            Text(
              text =
                if (isEn) "Includes played tracks ordered by highest play count."
                else "재생 횟수가 많은 순서대로 자동 정렬됩니다.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
          SmartPlaylistRuleType.RECENTLY_ADDED -> {
            Text(
              text =
                if (isEn) "Includes tracks ordered by most recently added date."
                else "최근 라이브러리에 추가된 순서대로 자동 정렬됩니다.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
        }

        Text(
          text = if (isEn) "Track Limit" else "최대 트랙 수",
          style = MaterialTheme.typography.labelLarge,
          color = TextSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(10, 20, 30, 50).forEach { limit ->
            val selected = maxTracks == limit
            Box(
              modifier =
                Modifier
                  .heightIn(min = 48.dp)
                  .clip(CircleShape)
                  .background(
                    if (selected) skin.accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
                  )
                  .border(
                    width = 0.8.dp,
                    color = if (selected) skin.accent else Color.White.copy(alpha = 0.16f),
                    shape = CircleShape,
                  )
                  .clickable { maxTracks = limit }
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = if (isEn) "$limit tracks" else "${limit}곡",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else TextSecondary,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          onCreate(
            title,
            ruleType,
            if (ruleType == SmartPlaylistRuleType.GENRE) genreInput else null,
            if (ruleType == SmartPlaylistRuleType.PLAY_FREQUENCY) minPlays else 0,
            maxTracks,
          )
        },
        modifier = Modifier.testTag("confirm_smart_playlist_button"),
      ) {
        Text(if (isEn) "Create" else "생성")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(if (isEn) "Cancel" else "취소")
      }
    },
  )
}

/** 곡 태그(제목·가수·앨범·장르) 수정 창. 앱 보관함의 정보만 바꾸고 음악 파일은 건드리지 않는다. */
@Composable
internal fun TrackTagEditDialog(
  track: TrackItem,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onSave: (title: String, artist: String, album: String, genre: String) -> Unit,
) {
  var title by remember(track.id) { mutableStateOf(track.title.trim()) }
  var artist by remember(track.id) { mutableStateOf(track.artist) }
  var album by remember(track.id) { mutableStateOf(track.album) }
  var genre by remember(track.id) { mutableStateOf(track.genre.takeIf { it != "Unknown" }.orEmpty()) }
  val canSave = title.isNotBlank()
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "Edit Tags" else "태그 정보 수정") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
          Triple(if (isEn) "Title" else "제목", title) { v: String -> title = v },
          Triple(if (isEn) "Artist" else "가수", artist) { v: String -> artist = v },
          Triple(if (isEn) "Album" else "앨범", album) { v: String -> album = v },
          Triple(if (isEn) "Genre" else "장르", genre) { v: String -> genre = v },
        ).forEach { (label, value, set) ->
          OutlinedTextField(
            value = value,
            onValueChange = { set(it.take(200)) },
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("tag_edit_" + label),
          )
        }
        Text(
          text = if (isEn) "Changes apply in this app; the music file itself is not modified." else "앱 안의 곡 정보만 바뀌고, 음악 파일은 그대로 둡니다.",
          style = MaterialTheme.typography.labelSmall,
          color = TextSecondary,
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = canSave,
        onClick = {
          onSave(
            title.trim(),
            artist.trim().ifBlank { "Unknown Artist" },
            album.trim().ifBlank { "Unknown Album" },
            genre.trim().ifBlank { "Unknown" },
          )
        },
      ) { Text(if (isEn) "Save" else "저장") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "취소") } },
  )
}


/** 홈 화면 칸: 순서·숨김·칸별 곡 수·커버 크기를 기기에 저장한다. */
internal data class HomeLayout(
  val order: List<String>,
  val hidden: Set<String>,
  val limits: Map<String, Int> = emptyMap(), // 칸마다 보일 곡 수(0 = 기본)
  val sizes: Map<String, Int> = emptyMap(), // 큰 커버 크기 0 작게 · 1 보통 · 2 크게
) {
  fun limit(key: String, def: Int = 0): Int = limits[key]?.takeIf { it > 0 } ?: def

  fun cardDp(key: String): Int =
    when (sizes[key] ?: 1) {
      0 -> 108
      2 -> 168
      else -> 136
    }

  companion object {
    val ALL = listOf("download", "featured", "import", "aicover", "favorites", "recent", "mostplayed", "added", "shuffle")
    private val DEFAULT_HIDDEN = setOf("shuffle")
    val LIMITED = setOf("featured", "favorites", "recent", "mostplayed", "added", "shuffle")
    val SIZED = setOf("featured", "added", "shuffle")
    private const val PREFS = "home_layout"

    /** 처음 고를 수 있는 구성. */
    val PRESETS: List<Pair<String, HomeLayout>> =
      listOf(
        "기본" to HomeLayout(ALL, DEFAULT_HIDDEN),
        "심플" to HomeLayout(listOf("download", "recent", "favorites") + ALL.filter { it !in setOf("download", "recent", "favorites") }, ALL.toSet() - setOf("download", "recent", "favorites")),
        "음악 중심" to HomeLayout(listOf("featured", "recent", "mostplayed", "added", "favorites") + listOf("download", "import", "aicover", "shuffle"), setOf("download", "import", "aicover", "shuffle")),
        "탐색" to HomeLayout(listOf("download", "shuffle", "added", "featured") + ALL.filter { it !in setOf("download", "shuffle", "added", "featured") }, ALL.toSet() - setOf("download", "shuffle", "added", "featured")),
      )

    private fun parseMap(s: String?): Map<String, Int> =
      s.orEmpty().split(',').mapNotNull { p ->
        val kv = p.split(':')
        if (kv.size == 2 && kv[0] in ALL) kv[1].toIntOrNull()?.let { kv[0] to it } else null
      }.toMap()

    fun load(ctx: android.content.Context): HomeLayout {
      val p = ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
      val saved = p.getString("order", null)?.split(',')?.filter { it in ALL }.orEmpty()
      val known = p.getString("known", null)?.split(',')?.toSet() ?: saved.toSet()
      val fresh = ALL.filter { it !in saved }
      // 새로 생긴 칸: 받기는 맨 위, 나머지는 맨 아래
      val order = if (saved.isEmpty()) ALL else fresh.filter { it == "download" } + saved + fresh.filter { it != "download" }
      val hiddenSaved = p.getString("hidden", "")!!.split(',').filter { it in ALL }.toSet()
      val hidden = hiddenSaved + fresh.filter { it !in known && it in DEFAULT_HIDDEN }
      return HomeLayout(order, hidden, parseMap(p.getString("limits", null)), parseMap(p.getString("sizes", null)))
    }

    fun save(ctx: android.content.Context, l: HomeLayout) {
      ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit()
        .putString("order", l.order.joinToString(","))
        .putString("hidden", l.hidden.joinToString(","))
        .putString("known", ALL.joinToString(","))
        .putString("limits", l.limits.entries.joinToString(",") { "${it.key}:${it.value}" })
        .putString("sizes", l.sizes.entries.joinToString(",") { "${it.key}:${it.value}" })
        .apply()
    }

    fun label(key: String, isEn: Boolean): String =
      when (key) {
        "download" -> if (isEn) "Download search bar" else "다운로드 (검색창)"
        "featured" -> if (isEn) "Featured carousel" else "추천 곡 (큰 커버)"
        "import" -> if (isEn) "Add music buttons" else "음악 추가 단추"
        "aicover" -> if (isEn) "AI cover studio" else "AI 앨범 커버 스튜디오"
        "favorites" -> if (isEn) "My favorites" else "내 즐겨 찾기"
        "recent" -> if (isEn) "Recently played" else "최근 재생"
        "added" -> if (isEn) "Recently added" else "최근 추가"
        "shuffle" -> if (isEn) "Shuffle picks" else "무작위 추천"
        else -> if (isEn) "Most played" else "최다 재생"
      }
  }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CoverStrip(
  title: String,
  tracks: List<TrackItem>,
  cardDp: Int,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onMoreClick: (TrackItem) -> Unit,
) {
  if (tracks.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    SectionHeaderRow(title = title, onHeaderClick = {})
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      itemsIndexed(tracks, key = { _, t -> t.id }) { idx, t ->
        Column(
          modifier =
            Modifier
              .width(cardDp.dp)
              .combinedClickable(onLongClick = { onMoreClick(t) }) { onPlayTracks(tracks, idx, false) },
        ) {
          SquircleArtwork(track = t, size = cardDp.dp, cornerRadius = 18.dp)
          Spacer(Modifier.height(8.dp))
          Text(t.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(t.artist, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}

@Composable
private fun HomeLayoutDialog(
  layout: HomeLayout,
  isEn: Boolean,
  onDismiss: () -> Unit,
  onSave: (HomeLayout) -> Unit,
) {
  var order by remember { mutableStateOf(layout.order) }
  var hidden by remember { mutableStateOf(layout.hidden) }
  var limits by remember { mutableStateOf(layout.limits) }
  var sizes by remember { mutableStateOf(layout.sizes) }
  var picked by remember { mutableStateOf<String?>(null) }
  var dragKey by remember { mutableStateOf<String?>(null) }
  var dragDy by remember { mutableStateOf(0f) }
  val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.toPx() }
  val accent = LocalMacAmpSkin.current.accent

  @Composable
  fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
      text,
      color = if (on) Color.White else TextSecondary,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.clip(CircleShape).background(if (on) accent else Color.White.copy(alpha = 0.10f)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isEn) "Customize Home" else "홈 편집") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
          if (isEn) "Drag the handle to reorder. Tap a name to set its size and count." else "오른쪽 손잡이를 끌어 순서를 바꾸고, 이름을 누르면 곡 수·커버 크기를 정합니다.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState())) {
          HomeLayout.PRESETS.forEach { (name, p) ->
            Pill(name, false) {
              order = p.order; hidden = p.hidden; limits = emptyMap(); sizes = emptyMap(); picked = null
            }
          }
        }
        order.forEachIndexed { i, key ->
          val dragging = dragKey == key
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .fillMaxWidth()
                .height(52.dp)
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = if (dragging) dragDy else 0f }
                .background(if (dragging) Color.White.copy(alpha = 0.12f) else if (picked == key) accent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(10.dp)),
          ) {
            androidx.compose.material3.Checkbox(
              checked = key !in hidden,
              onCheckedChange = { on -> hidden = if (on) hidden - key else hidden + key },
            )
            Text(
              HomeLayout.label(key, isEn),
              modifier = Modifier.weight(1f).clickable { picked = if (picked == key) null else key },
              maxLines = 2,
            )
            Icon(
              Icons.Rounded.DragHandle,
              contentDescription = if (isEn) "Drag to reorder" else "끌어서 순서 바꾸기",
              tint = TextSecondary,
              modifier =
                Modifier
                  .size(44.dp)
                  .padding(10.dp)
                  .pointerInput(key) {
                    detectDragGestures(
                      onDragStart = { dragKey = key; dragDy = 0f },
                      onDragEnd = { dragKey = null; dragDy = 0f },
                      onDragCancel = { dragKey = null; dragDy = 0f },
                    ) { change, d ->
                      change.consume()
                      dragDy += d.y
                      val idx = order.indexOf(key)
                      if (dragDy > rowPx * 0.5f && idx < order.size - 1) {
                        order = order.toMutableList().apply { add(idx + 1, removeAt(idx)) }
                        dragDy -= rowPx
                      } else if (dragDy < -rowPx * 0.5f && idx > 0) {
                        order = order.toMutableList().apply { add(idx - 1, removeAt(idx)) }
                        dragDy += rowPx
                      }
                    }
                  },
            )
          }
        }
        picked?.let { key ->
          Column(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.07f)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(HomeLayout.label(key, isEn), fontWeight = FontWeight.SemiBold)
            if (key in HomeLayout.LIMITED) {
              Text(if (isEn) "Items" else "보일 곡 수", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to (if (isEn) "Default" else "기본"), 5 to "5", 10 to "10", 20 to "20", 40 to "40").forEach { (n, label) ->
                  Pill(label, (limits[key] ?: 0) == n) { limits = if (n == 0) limits - key else limits + (key to n) }
                }
              }
            }
            if (key in HomeLayout.SIZED) {
              Text(if (isEn) "Cover size" else "커버 크기", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to (if (isEn) "Small" else "작게"), 1 to (if (isEn) "Medium" else "보통"), 2 to (if (isEn) "Large" else "크게")).forEach { (n, label) ->
                  Pill(label, (sizes[key] ?: 1) == n) { sizes = if (n == 1) sizes - key else sizes + (key to n) }
                }
              }
            }
            if (key !in HomeLayout.LIMITED && key !in HomeLayout.SIZED) {
              Text(if (isEn) "No extra options." else "이 칸은 켜고 끄기와 순서만 바꿀 수 있습니다.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
          }
        }
        TextButton(onClick = {
          order = HomeLayout.ALL; hidden = HomeLayout.PRESETS[0].second.hidden; limits = emptyMap(); sizes = emptyMap(); picked = null
        }) { Text(if (isEn) "Reset" else "처음대로") }
      }
    },
    confirmButton = { TextButton(onClick = { onSave(HomeLayout(order, hidden, limits, sizes)) }) { Text(if (isEn) "Save" else "저장") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "취소") } },
  )
}
