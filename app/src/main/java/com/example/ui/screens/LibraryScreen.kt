package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Whatshot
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
  onToggleFavorite: (String) -> Unit,
  onOpenCollection: (title: String, tracks: List<TrackItem>, showPlayCounts: Boolean) -> Unit,
  onOpenRecap: () -> Unit,
  onOpenVideo: () -> Unit,
  onOpenSettings: () -> Unit,
  onPickAudioFiles: () -> Unit,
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
  onToggleTrackSelect: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEn = state.settings.language == LanguageMode.EN
  val skin = LocalMacAmpSkin.current
  val focusManager = LocalFocusManager.current
  val searchFocusRequester = remember { FocusRequester() }
  var isSearchFocused by remember { mutableStateOf(false) }
  var showFilterChipsManual by remember { mutableStateOf(false) }
  var contextTrack by remember { mutableStateOf<TrackItem?>(null) }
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
              .clickable { onSelectTab(tab) }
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

    when (state.selectedTab) {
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
            onOpenSmartPlaylist = { smart ->
              val title = if (isEn) smart.titleEn else smart.titleKo
              val showPlays =
                smart.ruleType == SmartPlaylistRuleType.MOST_PLAYED ||
                  smart.ruleType == SmartPlaylistRuleType.PLAY_FREQUENCY ||
                  smart.ruleType == SmartPlaylistRuleType.ARTIST_POPULARITY
              onOpenCollection(title, smart.tracks, showPlays)
            },
            onOpenRecap = onOpenRecap,
            onPickAudioFiles = onPickAudioFiles,
            onPickVaultFolder = onPickVaultFolder,
          )
        }
      LibraryTab.SONGS ->
        SongsContent(
          state = state,
          isEn = isEn,
          onSortOrderChange = onSortOrderChange,
          onToggleSortDirection = onToggleSortDirection,
          onPlayTracks = onPlayTracks,
          onToggleFavorite = onToggleFavorite,
          onMoreClick = { contextTrack = it },
          onToggleMultiSelect = onToggleMultiSelect,
          onToggleTrackSelect = onToggleTrackSelect,
          onSaveSelectedAsPlaylist = { showCreatePlaylistDialog = true },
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
            val showPlays =
              smart.ruleType == SmartPlaylistRuleType.MOST_PLAYED ||
                smart.ruleType == SmartPlaylistRuleType.PLAY_FREQUENCY ||
                smart.ruleType == SmartPlaylistRuleType.ARTIST_POPULARITY
            onOpenCollection(title, smart.tracks, showPlays)
          },
          onPlaySmartPlaylist = { smart ->
            if (smart.tracks.isNotEmpty()) {
              onPlayTracks(smart.tracks, 0, false)
            }
          },
          onDeleteSmartPlaylist = onDeleteSmartPlaylist,
          onOpenPlaylist = { pl ->
            val plTracks = pl.trackIds.mapNotNull { id -> state.tracks.firstOrNull { it.id == id } }
            onOpenCollection(pl.name, plTracks, false)
          },
          onDeletePlaylist = onDeletePlaylist,
        )
      LibraryTab.FOLDERS ->
        FoldersVaultContent(
          state = state,
          isEn = isEn,
          onPickVaultFolder = onPickVaultFolder,
          onPickAudioFiles = onPickAudioFiles,
          onOpenFolder = { folderName, tracks ->
            onOpenCollection(folderName, tracks, false)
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
            onOpenCollection(title, list.sortedBy { it.title.lowercase() }, false)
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

@Composable
private fun ForYouContent(
  state: MacAmpUiState,
  isEn: Boolean,
  onPlayTracks: (List<TrackItem>, Int, Boolean) -> Unit,
  onOpenCollection: (String, List<TrackItem>, Boolean) -> Unit,
  onOpenSmartPlaylist: (SmartPlaylistItem) -> Unit,
  onOpenRecap: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onPickVaultFolder: () -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  val featured = state.tracks.take(8)
  val favorites = state.favoriteTracks.ifEmpty { state.tracks }
  val recent = state.recentTracks
  val mostPlayed = state.mostPlayedTracks
  val recentlyAdded = state.recentlyAddedTracks

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 20.dp),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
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
                .width(136.dp)
                .clickable { onPlayTracks(featured, idx, false) },
          ) {
            Box {
              SquircleArtwork(track = track, size = 136.dp, cornerRadius = 18.dp)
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

    // Obsidian-style Quick Vault Import Pill Row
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
              text = if (isEn) "Add Music Vault" else "Vault 폴더 스캔",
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

    if (state.smartPlaylists.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionHeaderRow(
            title = if (isEn) "Auto-Generated Playlists" else "자동 생성 재생목록",
            onHeaderClick = {
              state.smartPlaylists.firstOrNull()?.let(onOpenSmartPlaylist)
            },
          )
          LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.testTag("auto_generated_playlists_row"),
          ) {
            items(state.smartPlaylists, key = { it.id }) { smart ->
              val cardTitle = if (isEn) smart.titleEn else smart.titleKo
              val cardSubtitle = if (isEn) smart.subtitleEn else smart.subtitleKo
              val ruleIcon =
                when (smart.ruleType) {
                  SmartPlaylistRuleType.MOST_PLAYED -> Icons.Rounded.Whatshot
                  SmartPlaylistRuleType.RECENTLY_ADDED -> Icons.Rounded.FiberNew
                  SmartPlaylistRuleType.PLAY_FREQUENCY -> Icons.AutoMirrored.Rounded.TrendingUp
                  SmartPlaylistRuleType.ARTIST_POPULARITY -> Icons.Rounded.Star
                  SmartPlaylistRuleType.GENRE -> Icons.Rounded.MusicNote
                }
              Column(
                modifier =
                  Modifier
                    .width(214.dp)
                    .clip(SquircleShapeLarge)
                    .background(
                      Brush.linearGradient(
                        listOf(
                          skin.accent.copy(alpha = 0.22f),
                          Color.White.copy(alpha = 0.06f),
                        ),
                      ),
                    )
                    .border(0.8.dp, skin.accent.copy(alpha = 0.35f), SquircleShapeLarge)
                    .clickable { onOpenSmartPlaylist(smart) }
                    .padding(12.dp)
                    .testTag("for_you_smart_card_${smart.id}"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box {
                    SquircleArtwork(track = smart.tracks.firstOrNull(), size = 50.dp, cornerRadius = 12.dp)
                    Box(
                      modifier =
                        Modifier
                          .align(Alignment.BottomEnd)
                          .size(20.dp)
                          .clip(CircleShape)
                          .background(skin.accent),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = ruleIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp),
                      )
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = cardTitle,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = TextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = cardSubtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = TextSecondary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                if (smart.tracks.isNotEmpty()) {
                  Row(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { onPlayTracks(smart.tracks, 0, false) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("for_you_smart_play_${smart.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.PlayArrow,
                      contentDescription = if (isEn) "Play $cardTitle" else "$cardTitle 재생",
                      tint = skin.accent,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                      text = if (isEn) "Play Mix" else "믹스 재생",
                      style = MaterialTheme.typography.labelLarge,
                      color = TextPrimary,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // 내 즐겨 찾기 > (2-row compact horizontal columns matching _11)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeaderRow(
          title = if (isEn) "My Favorites" else "내 즐겨 찾기",
          onHeaderClick = {
            onOpenCollection(if (isEn) "My Favorites" else "내 즐겨 찾기", favorites, false)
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
                      .clickable { onPlayTracks(favorites, idx, false) }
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
                  Box(
                    modifier =
                      Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      Icons.Rounded.PlayArrow,
                      contentDescription = "재생",
                      tint = TextPrimary,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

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
                  onOpenCollection(if (isEn) "Recently Played" else "최근 재생", recent, false)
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
                  .clickable { onPlayTracks(recent, idx, false) },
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

    // 최다 재생 >
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(
          title = if (isEn) "Most Played" else "최다 재생",
          onHeaderClick = {
            onOpenCollection(if (isEn) "Most Played" else "최다 재생", mostPlayed, true)
          },
        )
        mostPlayed.take(4).forEachIndexed { idx, track ->
          TrackListRow(
            track = track,
            isActive = state.playback.currentTrack?.id == track.id,
            showPlayCount = true,
            onClick = { onPlayTracks(mostPlayed, idx, false) },
            onFavoriteClick = {},
            onMoreClick = {
              onOpenCollection(if (isEn) "Most Played" else "최다 재생", mostPlayed, true)
            },
            modifier = Modifier.padding(horizontal = 8.dp),
          )
        }
      }
    }

    // 최근 추가된 곡 >
    if (recentlyAdded.isNotEmpty()) {
      item {
        Column(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.testTag("recently_added_section"),
        ) {
          SectionHeaderRow(
            title = if (isEn) "Recently Added" else "최근 추가된 곡",
            onHeaderClick = {
              onOpenCollection(
                if (isEn) "Recently Added" else "최근 추가된 곡",
                recentlyAdded,
                false,
              )
            },
          )
          recentlyAdded.take(4).forEachIndexed { idx, track ->
            TrackListRow(
              track = track,
              isActive = state.playback.currentTrack?.id == track.id,
              showPlayCount = false,
              subtitleOverride =
                "${track.artist} · ${formatTrackDateAdded(LibrarySorter.effectiveDateAdded(track), isEn)}",
              onClick = { onPlayTracks(recentlyAdded, idx, false) },
              onFavoriteClick = {},
              onMoreClick = {
                onOpenCollection(
                  if (isEn) "Recently Added" else "최근 추가된 곡",
                  recentlyAdded,
                  false,
                )
              },
              modifier = Modifier.padding(horizontal = 8.dp),
            )
          }
        }
      }
    }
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
  onToggleTrackSelect: (String) -> Unit,
  onSaveSelectedAsPlaylist: () -> Unit,
) {
  val skin = LocalMacAmpSkin.current
  val list = state.sortedFilteredTracks
  var showSortMenu by remember { mutableStateOf(false) }

  LazyColumn(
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
        if (state.isMultiSelectMode && state.selectedTrackIds.isNotEmpty()) {
          TextButton(onClick = onSaveSelectedAsPlaylist) {
            Text(if (isEn) "Save (${state.selectedTrackIds.size})" else "재생목록 저장 (${state.selectedTrackIds.size})")
          }
        }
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
            Icons.AutoMirrored.Rounded.QueueMusic,
            contentDescription = if (isEn) "Multi-select" else "다중 선택",
            tint = TextPrimary,
          )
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

    item {
      ShuffleAndPlayButtons(
        isEn = isEn,
        onShuffle = { onPlayTracks(list, 0, true) },
        onPlay = { onPlayTracks(list, 0, false) },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
      )
    }

    if (list.isEmpty()) {
      item {
        SearchEmptyStateCard(
          message =
            if (state.searchQuery.isNotBlank()) {
              if (isEn) "No matching songs found for \"${state.searchQuery.trim()}\""
              else "\"${state.searchQuery.trim()}\"에 일치하는 곡이 없습니다"
            } else {
              if (isEn) "No songs in library yet" else "라이브러리에 곡이 없습니다"
            },
        )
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
                .clickable { onToggleTrackSelect(track.id) }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
              contentDescription = null,
              tint = if (checked) skin.accent else TextSecondary,
            )
            Spacer(Modifier.width(12.dp))
            SquircleArtwork(track = track, size = 46.dp, cornerRadius = 11.dp)
            Spacer(Modifier.width(12.dp))
            Column {
              Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
              Text(
                text = subtitleOverride ?: track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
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
            modifier = Modifier.padding(horizontal = 8.dp),
          )
        }
      }
    }
  }
}

private fun formatTrackDateAdded(timestampMs: Long, isEn: Boolean): String {
  if (timestampMs <= 0L) return if (isEn) "Unknown date" else "날짜 없음"
  val pattern = if (isEn) "MMM d, yyyy" else "yyyy.MM.dd"
  return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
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
          SmartPlaylistRuleType.MOST_PLAYED -> Icons.Rounded.Whatshot
          SmartPlaylistRuleType.RECENTLY_ADDED -> Icons.Rounded.FiberNew
          SmartPlaylistRuleType.PLAY_FREQUENCY -> Icons.AutoMirrored.Rounded.TrendingUp
          SmartPlaylistRuleType.ARTIST_POPULARITY -> Icons.Rounded.Star
          SmartPlaylistRuleType.GENRE -> Icons.Rounded.MusicNote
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
        if (smart.tracks.isNotEmpty()) {
          Box(modifier = Modifier.size(52.dp)) {
            SquircleArtwork(track = smart.tracks.firstOrNull(), size = 52.dp, cornerRadius = 14.dp)
            Box(
              modifier =
                Modifier
                  .align(Alignment.BottomEnd)
                  .size(20.dp)
                  .clip(CircleShape)
                  .background(skin.accent),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = ruleIcon,
                contentDescription = ruleBadgeLabel,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
              )
            }
          }
        } else {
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
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(SquircleShapeLarge)
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), SquircleShapeLarge)
            .clickable { onOpenPlaylist(pl) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SquircleArtwork(track = firstTrack, size = 54.dp, cornerRadius = 14.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(pl.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
          Text(
            text = if (isEn) "${pl.trackIds.size} songs" else "${pl.trackIds.size}곡",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
        IconButton(onClick = { onDeletePlaylist(pl.id) }) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = "삭제", tint = TextSecondary)
        }
      }
    }
  }
}

@Composable
private fun FoldersVaultContent(
  state: MacAmpUiState,
  isEn: Boolean,
  onPickVaultFolder: () -> Unit,
  onPickAudioFiles: () -> Unit,
  onOpenFolder: (String, List<TrackItem>) -> Unit,
) {
  val q = state.searchQuery.trim().lowercase()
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
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          modifier =
            Modifier
              .weight(1f)
              .clip(SquircleShapeLarge)
              .background(Color.White.copy(alpha = 0.1f))
              .clickable(onClick = onPickVaultFolder)
              .padding(14.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
            Text(if (isEn) "Mount Vault" else "Vault 폴더 추가", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
          }
        }
        Box(
          modifier =
            Modifier
              .weight(1f)
              .clip(SquircleShapeLarge)
              .background(Color.White.copy(alpha = 0.1f))
              .clickable(onClick = onPickAudioFiles)
              .padding(14.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AudioFile, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
            Text(if (isEn) "Pick MP3" else "MP3 선택", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
          }
        }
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
              .background(LocalMacAmpSkin.current.accent.copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(Icons.Rounded.Folder, contentDescription = null, tint = LocalMacAmpSkin.current.accent)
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
  onOpenCollection: (title: String, tracks: List<TrackItem>, showPlayCounts: Boolean) -> Unit,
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
                    onOpenCollection(albumName, albumTracks.sortedBy { it.title.lowercase() }, false)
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
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
          SmartPlaylistRuleType.MOST_PLAYED -> {
            Text(
              text =
                if (isEn) "Automatically ranks played tracks by play count and last played timestamp in Room."
                else "Room 데이터베이스의 재생 횟수와 최근 재생 기록으로 최다 재생 목록을 자동 생성합니다.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
          }
          SmartPlaylistRuleType.RECENTLY_ADDED -> {
            Text(
              text =
                if (isEn) "Automatically gathers the newest tracks in Room sorted by dateAdded timestamp."
                else "Room 데이터베이스의 추가 일시(dateAdded) 메타데이터 기준으로 최신 곡을 자동 수집합니다.",
              style = MaterialTheme.typography.bodySmall,
              color = TextSecondary,
            )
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
