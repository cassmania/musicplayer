package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.LanguageMode
import com.example.model.LibraryTab
import com.example.model.TrackItem
import com.example.playback.ForegroundShakeSkipEffect
import com.example.ui.components.MacOsAmbientBackdrop
import com.example.ui.components.PersistentPlayerBottomSheetContent
import com.example.ui.screens.AiCoverStudioScreen
import com.example.ui.screens.BackupRestoreDialog
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.CrossfadeSettingsScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.FaqDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MusicRecapScreen
import com.example.ui.screens.MusicScanDialog
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.OtaUpdateScreen
import com.example.ui.screens.QueueScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkinThemeScreen
import com.example.ui.screens.SleepTimerDialog
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.LocalMacAmpSkin
import com.example.ui.theme.MacAmpDynamicThemeProvider
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.MacAmpViewModel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object RouteLibrary
@Serializable data class RouteCollection(
  val title: String,
  val filterKind: String,
  val showPlayCounts: Boolean,
  val playlistId: Long = -1L,
)
@Serializable data object RouteNowPlaying
@Serializable data object RouteQueue
@Serializable data object RouteEqualizer
@Serializable data object RouteSettings
@Serializable data object RouteCrossfadeSettings
@Serializable data object RouteSkinTheme
@Serializable data object RouteOtaUpdates
@Serializable data object RouteRecap
@Serializable data object RouteVideoPlayer
@Serializable data class RouteAiCoverStudio(val trackId: String? = null)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MacAmpRootApp()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MacAmpRootApp(vm: MacAmpViewModel = viewModel()) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val bottomSheetState =
    rememberStandardBottomSheetState(
      initialValue = SheetValue.PartiallyExpanded,
      skipHiddenState = true,
    )
  val scaffoldState =
    rememberBottomSheetScaffoldState(
      bottomSheetState = bottomSheetState,
      snackbarHostState = snackbarHostState,
    )

  var showSleepTimerDialog by remember { mutableStateOf(false) }
  var showScanDialog by remember { mutableStateOf(false) }
  var showBackupDialog by remember { mutableStateOf(false) }
  var showFaqDialog by remember { mutableStateOf(false) }

  // Collection cache for arbitrary custom collections
  var customCollectionTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
  var pendingTargetPlaylistId by remember { mutableStateOf<Long?>(null) }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      vm.clearMessage()
    }
  }

  val pickAudioFilesLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      val targetPlaylistId = pendingTargetPlaylistId
      pendingTargetPlaylistId = null
      if (uris.isNotEmpty()) vm.importAudioFiles(uris, targetPlaylistId)
    }

  val pickVaultFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      treeUri?.let { vm.scanVaultFolder(it) }
    }

  val audioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        vm.scanDeviceMediaStore()
      } else {
        vm.showMessage("오디오 권한이 거부되어 Vault 폴더 스캔으로 진행할 수 있습니다")
      }
    }

  val videoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      uri?.let { vm.addVideo(it) }
    }

  val exportBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      uri?.let { vm.exportBackup(it) }
    }

  val importBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      uri?.let { vm.importBackup(it) }
    }

  val pickLrcFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      uri?.let { vm.importLrcForCurrentTrack(it) }
    }

  fun triggerMediaStoreScan() {
    val perm =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
      } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
      }
    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
      vm.scanDeviceMediaStore()
    } else {
      audioPermissionLauncher.launch(perm)
    }
  }

  fun shareTextOrTrack(text: String) {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
      }
    val chooserTitle =
      if (state.settings.language == LanguageMode.EN) "Share from Coupang Music Player"
      else "쿠팡 뮤직 플레이어 공유"
    context.startActivity(Intent.createChooser(intent, chooserTitle))
  }

  fun goHome() {
    vm.selectTab(LibraryTab.FOR_YOU)
    navController.popBackStack(RouteLibrary, inclusive = false)
  }

  MacAmpDynamicThemeProvider(
    activeSkin = state.activeSkin,
    availableSkins = state.skins,
    blurIntensity = state.settings.glassBlurIntensity,
    onSelectSkin = vm::selectSkin,
    onSelectBlurIntensity = vm::setGlassBlurIntensity,
  ) {
    val backEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backEntry?.destination?.route ?: ""
    val showPersistentSheet =
      !currentRoute.contains("RouteVideoPlayer") &&
        !currentRoute.contains("RouteNowPlaying") &&
        !currentRoute.contains("RouteQueue")
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val sheetPeekHeight = if (showPersistentSheet) 156.dp + navBarBottom else 0.dp
    val isSheetExpanded =
      bottomSheetState.currentValue == SheetValue.Expanded ||
        bottomSheetState.targetValue == SheetValue.Expanded
    val dynamicSheetColor = LocalMacAmpSkin.current.sheetContainerColor

    BackHandler(enabled = bottomSheetState.currentValue == SheetValue.Expanded) {
      scope.launch { bottomSheetState.partialExpand() }
    }

    ForegroundShakeSkipEffect(
      enabled = state.settings.shakeToSkipEnabled,
      onShakeSkip = vm::skipNextFromShake,
    )

    MacOsAmbientBackdrop {
      BottomSheetScaffold(
        scaffoldState = scaffoldState,
        containerColor = Color.Transparent,
        sheetPeekHeight = sheetPeekHeight,
        sheetMaxWidth = 720.dp,
        sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sheetContainerColor = dynamicSheetColor,
        sheetContentColor = TextPrimary,
        sheetTonalElevation = 8.dp,
        sheetShadowElevation = if (state.settings.dockFloatingGlow) 20.dp else 8.dp,
        sheetSwipeEnabled = showPersistentSheet,
        sheetDragHandle = {
          if (showPersistentSheet) {
            Box(
              modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.35f), CircleShape),
              )
            }
          }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        sheetContent = {
          if (showPersistentSheet) {
            PersistentPlayerBottomSheetContent(
              playback = state.playback,
              lyricsState = state.lyricsState,
              crossfadeStatus = state.crossfadeStatus,
              gainRampStatus = state.gainRampStatus,
              audioStreamStats = state.audioStreamStats,
              audioFxStatus = state.audioFxStatus,
              crossfadeEnabled = state.settings.crossfadeEnabled,
              crossfadeDurationMs = state.settings.crossfadeDurationMs,
              eqEnabled = state.settings.eqEnabled,
              language = state.settings.language,
              isExpanded = isSheetExpanded,
              onToggleExpand = {
                scope.launch {
                  if (bottomSheetState.currentValue == SheetValue.Expanded) {
                    bottomSheetState.partialExpand()
                  } else {
                    bottomSheetState.expand()
                  }
                }
              },
              onPlayPauseClick = vm::togglePlayPause,
              onNextClick = vm::skipNext,
              onPrevClick = vm::skipPrevious,
              onSeek = vm::seekTo,
              onToggleShuffle = vm::toggleShuffle,
              onCycleRepeat = vm::cycleRepeatMode,
              onToggleFavorite = vm::toggleFavorite,
              onRefreshLyrics = vm::refreshLyrics,
              onOpenEqualizer = {
                scope.launch { bottomSheetState.partialExpand() }
                if (!currentRoute.contains("RouteEqualizer")) {
                  navController.navigate(RouteEqualizer)
                }
              },
              onOpenQueue = {
                scope.launch { bottomSheetState.partialExpand() }
                if (!currentRoute.contains("RouteQueue")) {
                  navController.navigate(RouteQueue)
                }
              },
              onOpenSleepTimer = { showSleepTimerDialog = true },
              onShareTrack = {
                state.playback.currentTrack?.let { t ->
                  val brand =
                    if (state.settings.language == LanguageMode.EN) "Coupang Music Player"
                    else "쿠팡 뮤직 플레이어"
                  shareTextOrTrack("🎵 ${t.title} - ${t.artist} ($brand)")
                }
              },
              onLoadLrcFile = { pickLrcFileLauncher.launch(arrayOf("*/*")) },
              onOpenFullPlayer = {
                scope.launch { bottomSheetState.partialExpand() }
                if (!currentRoute.contains("RouteNowPlaying")) {
                  navController.navigate(RouteNowPlaying)
                }
              },
              visualizerFrameFlow = vm.visualizerFrame,
              visualizerMode = state.settings.visualizerMode,
              onSelectVisualizerMode = vm::setVisualizerMode,
            )
          }
        },
      ) { innerPadding ->
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .statusBarsPadding()
              .padding(
                top = innerPadding.calculateTopPadding().coerceAtMost(8.dp),
                bottom = if (showPersistentSheet) innerPadding.calculateBottomPadding() else 0.dp,
              )
              .then(
                if (showPersistentSheet) Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                else Modifier,
              ),
          contentAlignment = Alignment.TopCenter,
        ) {
          Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            NavHost(navController = navController, startDestination = RouteLibrary) {
              composable<RouteLibrary> {
                LibraryScreen(
                  state = state,
                  onSelectTab = vm::selectTab,
                  onToggleSearch = vm::toggleSearchVisibility,
                  onSearchQueryChange = vm::updateSearchQuery,
                  onSearchFilterScopeChange = vm::setSearchFilterScope,
                  onSortOrderChange = vm::setSortOrder,
                  onToggleSortDirection = vm::toggleSortDirection,
                  onPlayTracks = vm::playTracks,
                  onPlayPlaylistTracks = vm::playPlaylistTracks,
                  onToggleFavorite = vm::toggleFavorite,
                  onOpenCollection = { title, list, showPlayCounts, playlistId, filterKind ->
                    customCollectionTracks = list
                    navController.navigate(RouteCollection(title, filterKind, showPlayCounts, playlistId))
                  },
                  onOpenRecap = { navController.navigate(RouteRecap) },
                  onOpenVideo = { navController.navigate(RouteVideoPlayer) },
                  onOpenSettings = { navController.navigate(RouteSettings) },
                  onPickAudioFiles = {
                    pendingTargetPlaylistId = null
                    pickAudioFilesLauncher.launch(arrayOf("audio/*"))
                  },
                  onPickAudioFilesForPlaylist = { playlistId ->
                    pendingTargetPlaylistId = playlistId
                    pickAudioFilesLauncher.launch(arrayOf("audio/*"))
                  },
                  onPickVaultFolder = { pickVaultFolderLauncher.launch(null) },
                  onCreatePlaylist = vm::createPlaylist,
                  onAddTrackToPlaylist = vm::addTrackToPlaylist,
                  onDeletePlaylist = vm::deletePlaylist,
                  onCreateSmartPlaylist = vm::createSmartPlaylist,
                  onAutoGenerateSmartPlaylists = vm::autoGenerateSmartPlaylists,
                  onDeleteSmartPlaylist = vm::deleteSmartPlaylist,
                  onPlayNext = vm::playNext,
                  onAddToQueue = vm::addToQueue,
                  onShareTrack = { t ->
                    val brand =
                      if (state.settings.language == LanguageMode.EN) "Coupang Music Player"
                      else "쿠팡 뮤직 플레이어"
                    shareTextOrTrack("🎵 ${t.title} - ${t.artist} ($brand)")
                  },
                  onToggleMultiSelect = vm::toggleMultiSelectMode,
                  onEnterMultiSelect = vm::enterMultiSelectMode,
                  onExitMultiSelect = vm::exitMultiSelectMode,
                  onToggleTrackSelect = vm::toggleTrackSelection,
                  onSelectAllTracks = vm::selectAllTracks,
                  onClearTrackSelection = vm::clearTrackSelection,
                  onDeleteSelectedTracks = vm::deleteSelectedLibraryTracks,
                  onDeleteSingleTrack = { trackId -> vm.deleteLibraryTracks(listOf(trackId)) },
                  onOpenAiCoverStudio = { trackId ->
                    navController.navigate(RouteAiCoverStudio(trackId))
                  },
                )
              }

              composable<RouteCollection> { entry ->
                val args = entry.toRoute<RouteCollection>()
                val matchedPlaylist =
                  if (args.playlistId > 0L) {
                    state.playlists.firstOrNull { it.id == args.playlistId }
                  } else {
                    null
                  }
                val tracksById = remember(state.tracks) { state.tracks.associateBy { it.id } }
                val list =
                  when {
                    matchedPlaylist != null ->
                      matchedPlaylist.trackIds.mapNotNull { id -> tracksById[id] }
                    args.filterKind == "most_played" -> state.mostPlayedTracks
                    args.filterKind == "favorites" -> state.favoriteTracks
                    args.filterKind == "recent" -> state.recentTracks
                    args.filterKind == "folder" ->
                      state.tracks.filter { it.folderName == args.title }
                    args.filterKind == "album" ->
                      state.tracks
                        .filter { it.album == args.title }
                        .sortedBy { it.title.lowercase() }
                    args.filterKind == "artist" ->
                      state.tracks
                        .filter { it.artist == args.title }
                        .sortedWith(
                          compareBy<TrackItem> { it.album.lowercase() }.thenBy { it.title.lowercase() },
                        )
                    else -> customCollectionTracks
                  }
                CollectionDetailScreen(
                  title = matchedPlaylist?.name ?: args.title,
                  tracks = list,
                  showPlayCounts = args.showPlayCounts,
                  activeTrackId = state.playback.currentTrack?.id,
                  language = state.settings.language,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onPlayTracks = { playList, startIdx, shuffle ->
                    if (matchedPlaylist != null) {
                      vm.playPlaylistTracks(matchedPlaylist.id, playList, startIdx, shuffle)
                    } else {
                      vm.playTracks(playList, startIdx, shuffle)
                    }
                  },
                  onToggleFavorite = vm::toggleFavorite,
                  allLibraryTracks = state.tracks,
                  canAddFiles = matchedPlaylist != null,
                  canDeleteTracks =
                    matchedPlaylist != null ||
                      args.filterKind in setOf("favorites", "folder", "album", "artist"),
                  isReorderable = matchedPlaylist != null,
                  onPickAudioFiles = {
                    pendingTargetPlaylistId = matchedPlaylist?.id
                    pickAudioFilesLauncher.launch(arrayOf("audio/*"))
                  },
                  onAddLibraryTracks = { ids ->
                    matchedPlaylist?.let { vm.addTracksToPlaylist(it.id, ids) }
                  },
                  onDeleteSelectedTracks = { ids ->
                    when {
                      matchedPlaylist != null -> vm.removeTracksFromPlaylist(matchedPlaylist.id, ids)
                      args.filterKind == "favorites" -> ids.forEach(vm::toggleFavorite)
                      else -> vm.deleteLibraryTracks(ids)
                    }
                  },
                  onMoveTrack = { fromIdx, toIdx ->
                    matchedPlaylist?.let { vm.movePlaylistTrack(it.id, fromIdx, toIdx) }
                  },
                )
              }

              composable<RouteNowPlaying> {
                NowPlayingScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onPlayPause = vm::togglePlayPause,
                  onNext = vm::skipNext,
                  onPrev = vm::skipPrevious,
                  onSeek = vm::seekTo,
                  onToggleShuffle = vm::toggleShuffle,
                  onCycleRepeat = vm::cycleRepeatMode,
                  onToggleFavorite = vm::toggleFavorite,
                  onOpenEqualizer = { navController.navigate(RouteEqualizer) },
                  onOpenQueue = { navController.navigate(RouteQueue) },
                  onOpenSleepTimer = { showSleepTimerDialog = true },
                  onShareTrack = {
                    state.playback.currentTrack?.let { t ->
                      val brand =
                        if (state.settings.language == LanguageMode.EN) "Coupang Music Player"
                        else "쿠팡 뮤직 플레이어"
                      shareTextOrTrack("🎵 ${t.title} - ${t.artist} ($brand)")
                    }
                  },
                  lyricsState = state.lyricsState,
                  onRefreshLyrics = vm::refreshLyrics,
                  onLoadLrcFile = { pickLrcFileLauncher.launch(arrayOf("*/*")) },
                  onOpenAiCoverStudio = { trackId ->
                    navController.navigate(RouteAiCoverStudio(trackId))
                  },
                  visualizerFrameFlow = vm.visualizerFrame,
                  visualizerMode = state.settings.visualizerMode,
                  onSelectVisualizerMode = vm::setVisualizerMode,
                )
              }

              composable<RouteQueue> {
                QueueScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onPlayPause = vm::togglePlayPause,
                  onNext = vm::skipNext,
                  onToggleShuffle = vm::toggleShuffle,
                  onToggleFavorite = vm::toggleFavorite,
                  onPlayQueueIndex = vm::playQueueIndex,
                  onMoveQueueItem = vm::moveQueueItem,
                  onRemoveQueueItem = vm::removeQueueItem,
                  onClearUpcoming = vm::clearUpcomingQueue,
                  onPlayNext = vm::playNext,
                  onAddToQueue = vm::addToQueue,
                  onUndoRemove = vm::undoRemoveQueueItem,
                  onDismissUndo = vm::dismissRemovedQueueBanner,
                )
              }

              composable<RouteEqualizer> {
                EqualizerScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onToggleEnabled = vm::setEqEnabled,
                  onSelectPreset = vm::selectEqPreset,
                  onResetFlat = vm::resetEqualizerToFlat,
                  onToggleBandMode = vm::toggleBandMode,
                  onBandChange = vm::updateBandGain,
                  onReverbChange = vm::setReverbIndex,
                  onBassBoostChange = vm::setBassBoost,
                  onVirtualizerChange = vm::setVirtualizer,
                  onSaveUserPreset = vm::saveCurrentAsEqPreset,
                  onRenameUserPreset = vm::renameUserEqPreset,
                  onDeleteUserPreset = vm::deleteUserEqPreset,
                  onDuplicatePresetToUser = vm::duplicatePresetToUserProfile,
                )
              }

              composable<RouteSettings> {
                SettingsScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onOpenUpdates = { navController.navigate(RouteOtaUpdates) },
                  onOpenRecap = { navController.navigate(RouteRecap) },
                  onOpenMusicScan = { showScanDialog = true },
                  onOpenAiCoverStudio = { navController.navigate(RouteAiCoverStudio(null)) },
                  onOpenSleepTimer = { showSleepTimerDialog = true },
                  onOpenEqualizer = { navController.navigate(RouteEqualizer) },
                  onToggleConcurrent = vm::setConcurrentPlayback,
                  onAudioFocusPolicyChange = vm::setAudioFocusPolicy,
                  onOpenCrossfadeSettings = { navController.navigate(RouteCrossfadeSettings) },
                  onToggleCrossfade = { enabled -> vm.setCrossfade(enabled) },
                  onCrossfadeDurationMsChange = { ms -> vm.setCrossfadeDurationMs(ms) },
                  onCrossfadeCurveChange = vm::setCrossfadeCurve,
                  onToggleCrossfadeOnManualSkip = vm::setCrossfadeOnManualSkip,
                  onToggleGapless = vm::setGapless,
                  onTogglePauseResumeFade = { enabled -> vm.setPauseResumeFade(enabled) },
                  onPauseRampDurationMsChange = { ms ->
                    vm.setPauseResumeFade(
                      enabled = state.settings.pauseResumeFadeEnabled,
                      pauseDurationMs = ms,
                    )
                  },
                  onResumeRampDurationMsChange = { ms ->
                    vm.setPauseResumeFade(
                      enabled = state.settings.pauseResumeFadeEnabled,
                      resumeDurationMs = ms,
                    )
                  },
                  onToggleShakeToSkip = vm::setShakeToSkip,
                  onToggleDockGlow = vm::setDockFloatingGlow,
                  onOpenVideoPlayer = { navController.navigate(RouteVideoPlayer) },
                  onScanVideo = {
                    videoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                    )
                  },
                  onOpenSkinTheme = { navController.navigate(RouteSkinTheme) },
                  onCycleBlurIntensity = vm::cycleGlassBlurIntensity,
                  onShareLibrary = {
                    val summary =
                      state.tracks.take(10).joinToString("\n") { "• ${it.title} - ${it.artist}" }
                    shareTextOrTrack("쿠팡 뮤직 플레이어 (Coupang Music Player) 내 음악 라이브러리 (${state.tracks.size}곡):\n$summary")
                  },
                  onOpenBackupRestore = { showBackupDialog = true },
                  onTogglePauseDisconnect = vm::setPauseOnDisconnect,
                  onToggleNotifications = vm::setNotifications,
                  onToggleLanguage = {
                    val next =
                      if (state.settings.language == LanguageMode.KO) LanguageMode.EN else LanguageMode.KO
                    vm.setLanguage(next)
                  },
                  onOpenFaq = { showFaqDialog = true },
                  onOpenManifestInspector = { navController.navigate(RouteOtaUpdates) },
                  onSendFeedback = {
                    val mailIntent =
                      Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:support@coupangmusic.audio")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, "Coupang Music Player Feedback (v1.2.0)")
                      }
                    runCatching { context.startActivity(mailIntent) }
                      .onFailure { shareTextOrTrack("Coupang Music Player Feedback (v1.2.0)") }
                  },
                )
              }

              composable<RouteCrossfadeSettings> {
                CrossfadeSettingsScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onToggleCrossfade = { enabled -> vm.setCrossfade(enabled) },
                  onCrossfadeDurationMsChange = { ms -> vm.setCrossfadeDurationMs(ms) },
                  onCrossfadeCurveChange = vm::setCrossfadeCurve,
                  onToggleCrossfadeOnManualSkip = vm::setCrossfadeOnManualSkip,
                  onAudioFocusPolicyChange = vm::setAudioFocusPolicy,
                )
              }

              composable<RouteSkinTheme> {
                SkinThemeScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onSelectSkin = vm::selectSkin,
                  onSelectBlurIntensity = vm::setGlassBlurIntensity,
                )
              }

              composable<RouteOtaUpdates> {
                val manifestRaw = remember { vm.otaManager.readBundledManifestRaw() }
                val versionsRaw = remember { vm.otaManager.readBundledVersionsRaw() }
                OtaUpdateScreen(
                  state = state,
                  manifestRaw = manifestRaw,
                  versionsRaw = versionsRaw,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onSaveFeedUrl = vm::setCustomOtaUrl,
                  onCheckUpdates = { urlOrRepo -> vm.saveAndCheckUpdates(urlOrRepo) },
                  onInstallBundle = vm::installPendingOtaBundle,
                  onDownloadApkUpdate = { downloadUrl ->
                    runCatching {
                      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                    }.onFailure {
                      vm.showMessage(
                        if (state.settings.language == LanguageMode.EN) "Unable to open download link"
                        else "다운로드 링크를 열 수 없습니다",
                      )
                    }
                  },
                )
              }

              composable<RouteRecap> {
                MusicRecapScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onPlayTop = {
                    vm.playTracks(state.mostPlayedTracks, 0, false)
                    scope.launch { bottomSheetState.expand() }
                  },
                )
              }

              composable<RouteVideoPlayer> {
                VideoPlayerScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onPickVideo = {
                    videoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                    )
                  },
                )
              }

              composable<RouteAiCoverStudio> { entry ->
                val args = entry.toRoute<RouteAiCoverStudio>()
                AiCoverStudioScreen(
                  state = state,
                  initialTrackId = args.trackId,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onGenerateCover = vm::generateAiAlbumArt,
                  onGenerateAllMissing = vm::generateAllMissingAlbumArt,
                  onClearGeneratedArt = vm::clearAiAlbumArt,
                  onSaveTags = vm::saveTrackMetadataTags,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showSleepTimerDialog) {
    SleepTimerDialog(
      activeRemainingSec = state.playback.sleepTimerRemainingSec,
      onDismiss = { showSleepTimerDialog = false },
      onSelectMinutes = vm::startSleepTimer,
    )
  }

  if (showScanDialog) {
    MusicScanDialog(
      onDismiss = { showScanDialog = false },
      onScanMediaStore = { triggerMediaStoreScan() },
      onPickVaultFolder = { pickVaultFolderLauncher.launch(null) },
      onPickMp3Files = {
        pendingTargetPlaylistId = null
        pickAudioFilesLauncher.launch(arrayOf("audio/*"))
      },
    )
  }

  if (showBackupDialog) {
    BackupRestoreDialog(
      lastBackup = state.settings.lastBackupTimestamp,
      onDismiss = { showBackupDialog = false },
      onExportJson = { exportBackupLauncher.launch("coupang_music_player_backup.json") },
      onImportJson = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
    )
  }

  if (showFaqDialog) {
    FaqDialog(
      onDismiss = { showFaqDialog = false },
      isEn = state.settings.language == LanguageMode.EN,
    )
  }

  val pendingApk = state.otaStatus?.appReleaseUpdate
  val promptKey = pendingApk?.let { it.tagName.ifBlank { it.latestVersion } }
  if (
    pendingApk != null &&
      pendingApk.hasAppUpdate &&
      !promptKey.isNullOrBlank() &&
      state.dismissedApkUpdateTag != promptKey
  ) {
    val isEn = state.settings.language == LanguageMode.EN
    val targetUrl = pendingApk.apkDownloadUrl ?: pendingApk.releasePageUrl
    androidx.compose.material3.AlertDialog(
      onDismissRequest = { vm.dismissApkUpdatePrompt(promptKey) },
      title = {
        androidx.compose.material3.Text(
          text =
            if (isEn) "New Update Available (v${pendingApk.latestVersion})"
            else "새 버전 APK 업데이트 가능 (v${pendingApk.latestVersion})",
        )
      },
      text = {
        val body =
          buildString {
            append(
              if (isEn) "Installed: v${pendingApk.currentAppVersion} → Latest: v${pendingApk.latestVersion}"
              else "현재 버전: v${pendingApk.currentAppVersion} → 최신 버전: v${pendingApk.latestVersion}",
            )
            if (pendingApk.releaseNotes.isNotBlank()) {
              append("\n\n")
              append(pendingApk.releaseNotes.take(320))
            }
          }
        androidx.compose.material3.Text(text = body)
      },
      confirmButton = {
        androidx.compose.material3.Button(
          onClick = {
            vm.dismissApkUpdatePrompt(promptKey)
            if (targetUrl.isNotBlank()) {
              runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
              }
            }
          },
        ) {
          androidx.compose.material3.Text(
            if (isEn) "Download APK" else "지금 업데이트",
          )
        }
      },
      dismissButton = {
        androidx.compose.material3.TextButton(
          onClick = { vm.dismissApkUpdatePrompt(promptKey) },
        ) {
          androidx.compose.material3.Text(if (isEn) "Later" else "나중에")
        }
      },
    )
  }
}
