package com.example

import androidx.compose.ui.unit.Dp
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.collectAsState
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
@Serializable data class RouteDownloader(val query: String = "")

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
  // 재생 위치를 뺀 상태: 재생 중에도 보관함·설정 화면을 다시 짜지 않는다
  val state by vm.screenState.collectAsStateWithLifecycle()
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
  var showTransferDialog by remember { mutableStateOf(false) }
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

  var pendingFolderPlaylistId by remember { mutableStateOf<Long?>(null) }
  val pickPlaylistFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      val target = pendingFolderPlaylistId
      pendingFolderPlaylistId = null
      if (treeUri != null && target != null) vm.importFolderToPlaylist(treeUri, target)
    }

  val pickVaultFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
      treeUri?.let { vm.scanVaultFolder(it) }
    }

  // 저장공간 파일 삭제에 시스템 확인 창이 필요할 때
  val deleteConfirmLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
      vm.onDeleteConfirmed(res.resultCode == android.app.Activity.RESULT_OK)
    }
  val pendingDelete by vm.deleteConfirm.collectAsState()
  LaunchedEffect(pendingDelete) {
    pendingDelete?.let { deleteConfirmLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(it.sender).build()) }
  }

  val dlCtx = androidx.compose.ui.platform.LocalContext.current
  LaunchedEffect(vm) {
    com.example.download.DlHub.init(dlCtx)
    com.example.download.DlHub.onFolderChanged = { vm.scanVaultFolder(it) } // 받기가 끝나면 보관함 폴더를 다시 읽는다
  }
  val missingFolder by vm.missingFolderGrant.collectAsState()
  LaunchedEffect(missingFolder) {
    missingFolder?.let { tree ->
      vm.consumeMissingFolderPrompt()
      val name = Uri.decode(tree.lastPathSegment ?: "").substringAfter(':')
      vm.showMessage("'$name' 폴더 접근 권한이 사라져 재생이 안 됩니다. 열린 창에서 '이 폴더 사용'을 눌러 주세요")
      // 처음 열 위치는 트리 주소가 아니라 문서 주소여야 그 폴더에서 열린다
      val start =
        runCatching {
          android.provider.DocumentsContract.buildDocumentUri(
            tree.authority,
            android.provider.DocumentsContract.getTreeDocumentId(tree),
          )
        }.getOrDefault(tree)
      pickVaultFolderLauncher.launch(start)
    }
  }

  val audioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        vm.scanDeviceMediaStore()
      } else {
        vm.showMessage("오디오 권한이 거부되어 폴더 스캔으로 진행할 수 있습니다")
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

  // mp3 파일 자체를 보낸다(캐시에 복사 → FileProvider). 하나도 못 읽으면 제목 글자만 공유
  fun shareTrackFiles(list: List<TrackItem>) {
    if (list.isEmpty()) return
    if (list.size > 1) android.widget.Toast.makeText(context, "${list.size}곡 준비 중…", android.widget.Toast.LENGTH_SHORT).show()
    scope.launch {
      val uris =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
          val dir = java.io.File(context.cacheDir, "share").apply { mkdirs() }
          dir.listFiles()?.forEach { it.delete() }
          val used = HashSet<String>()
          list.mapNotNull { t ->
            runCatching {
              val src = Uri.parse(t.uriString)
              val ext = (src.lastPathSegment ?: "").substringAfterLast('.', "").takeIf { it.length in 2..4 } ?: "mp3"
              val base = "${t.artist} - ${t.title}".replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(80)
              var name = "$base.$ext"
              var n = 2
              while (!used.add(name)) name = "$base (${n++}).$ext"
              val out = java.io.File(dir, name)
              val input =
                if (src.scheme == null) java.io.FileInputStream(t.uriString) else context.contentResolver.openInputStream(src)
              input!!.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
              androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", out)
            }.getOrNull()
          }
        }
      if (uris.isEmpty()) {
        android.widget.Toast.makeText(context, "파일을 읽지 못해 제목만 공유합니다", android.widget.Toast.LENGTH_SHORT).show()
        shareTextOrTrack(list.joinToString("\n") { "🎵 ${it.title} - ${it.artist}" })
        return@launch
      }
      if (uris.size < list.size) {
        android.widget.Toast.makeText(context, "${list.size - uris.size}곡은 파일을 읽지 못해 뺐습니다", android.widget.Toast.LENGTH_SHORT).show()
      }
      val clip = android.content.ClipData.newRawUri("music", uris[0]).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
      val intent =
        if (uris.size == 1) {
          Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
          Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.apply {
          type = "audio/*"
          clipData = clip
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(Intent.createChooser(intent, "음악 보내기"))
    }
  }

  fun shareTrackFile(t: TrackItem) = shareTrackFiles(listOf(t))

  fun goHome() {
    vm.selectTab(LibraryTab.FOR_YOU)
    navController.popBackStack(RouteLibrary, inclusive = false)
  }

  var videoImmersive by remember { mutableStateOf(false) }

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
    // 156dp + 셔플·반복 단추 밑 한글 이름 줄(16dp)
    val sheetPeekHeight = if (showPersistentSheet) 172.dp + navBarBottom else 0.dp
    val isSheetExpanded =
      bottomSheetState.currentValue == SheetValue.Expanded ||
        bottomSheetState.targetValue == SheetValue.Expanded
    val dynamicSheetColor = LocalMacAmpSkin.current.sheetContainerColor

    BackHandler(enabled = bottomSheetState.currentValue == SheetValue.Expanded) {
      scope.launch { bottomSheetState.partialExpand() }
    }

    // 설정값을 재생 서비스에 알린다(서비스가 재생 중 흔들기를 듣는다)
    val shakeCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(state.settings.shakeToSkipEnabled) {
      shakeCtx.getSharedPreferences("service_prefs", android.content.Context.MODE_PRIVATE).edit()
        .putBoolean("shake_enabled", state.settings.shakeToSkipEnabled).apply()
    }
    ForegroundShakeSkipEffect(
      // 재생 중에는 재생 서비스가 듣는다(화면이 켜져 있을 때만). 멈춰 있을 때만 여기서 듣는다.
      enabled = state.settings.shakeToSkipEnabled && !state.playback.isPlaying,
      onShakeSkip = vm::skipNextFromShake,
      onShakePrevious = vm::skipPrevious,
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
            val live by vm.uiState.collectAsStateWithLifecycle()
            PersistentPlayerBottomSheetContent(
              playback = live.playback,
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
                  onSaveLyrics = vm::saveEditedLyrics,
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
                  shareTrackFile(t)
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
        // 비디오 전체 화면: 상태줄 여백과 최대 폭을 풀어 화면을 꽉 채운다
        val immersive = videoImmersive && currentRoute.contains("RouteVideoPlayer")
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .then(
                if (immersive) {
                  Modifier
                } else {
                  Modifier
                    .statusBarsPadding()
                    .padding(
                      top = innerPadding.calculateTopPadding().coerceAtMost(8.dp),
                      bottom = if (showPersistentSheet) innerPadding.calculateBottomPadding() else 0.dp,
                    )
                },
              )
              .then(
                if (showPersistentSheet) Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                else Modifier,
              ),
          contentAlignment = Alignment.TopCenter,
        ) {
          Box(modifier = Modifier.widthIn(max = if (immersive) Dp.Unspecified else 720.dp).fillMaxSize()) {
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
                  onSaveTags = vm::saveTrackMetadataTags,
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
                    shareTrackFile(t)
                  },
                  onToggleMultiSelect = vm::toggleMultiSelectMode,
                  onEnterMultiSelect = vm::enterMultiSelectMode,
                  onExitMultiSelect = vm::exitMultiSelectMode,
                  onToggleTrackSelect = vm::toggleTrackSelection,
                  onSelectAllTracks = vm::selectAllTracks,
                  onClearTrackSelection = vm::clearTrackSelection,
                  onDeleteSelectedTracks = vm::deleteSelectedLibraryTracks,
                  onDeleteSingleTrack = { trackId -> vm.deleteLibraryTracks(listOf(trackId)) },
                  onDeleteTrackFile = { trackId -> vm.deleteTrackFiles(listOf(trackId)) },
                  onOpenAiCoverStudio = { trackId ->
                    navController.navigate(RouteAiCoverStudio(trackId))
                  },
                  onOpenDownloader = { q -> navController.navigate(RouteDownloader(q)) },
                )
              }

              composable<RouteDownloader> { entry ->
                com.example.download.DownloadScreen(
                  initialQuery = entry.toRoute<RouteDownloader>().query,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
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
                  onPickAudioFolder = {
                    matchedPlaylist?.let {
                      pendingFolderPlaylistId = it.id
                      pickPlaylistFolderLauncher.launch(null)
                    }
                  },
                  onAddLibraryTracks = { ids ->
                    matchedPlaylist?.let { vm.addTracksToPlaylist(it.id, ids) }
                  },
                  onDeleteFiles = { ids -> vm.deleteTrackFiles(ids) },
                  onDeleteSelectedTracks = { ids ->
                    when {
                      matchedPlaylist != null -> vm.removeTracksFromPlaylist(matchedPlaylist.id, ids, quiet = true)
                      args.filterKind == "favorites" -> ids.forEach(vm::toggleFavorite)
                      else -> vm.deleteLibraryTracks(ids)
                    }
                  },
                  onRestoreRemoved =
                    when {
                      matchedPlaylist != null -> { ids -> vm.restoreRemovedPlaylistTracks(matchedPlaylist.id, ids) }
                      // 즐겨찾기에서 빼기는 즐겨찾기 해제라, 되돌리기는 다시 즐겨찾기
                      args.filterKind == "favorites" -> { ids -> ids.forEach(vm::toggleFavorite) }
                      else -> null
                    },
                  onMoveTrack = { fromIdx, toIdx ->
                    matchedPlaylist?.let { vm.movePlaylistTrack(it.id, fromIdx, toIdx) }
                  },
                  onMoveTrackById = { tid, ids ->
                    matchedPlaylist?.let { vm.movePlaylistTrackById(it.id, tid, ids) }
                  },
                  onSaveTags = vm::saveTrackMetadataTags,
                  onAutoTag = vm::autoTagTracks,
                  onMoveSelectedToEdge = { ids, top ->
                    matchedPlaylist?.let { vm.movePlaylistTracksToEdge(it.id, ids, top) }
                  },
                  onMoveSelected = { ids, up ->
                    matchedPlaylist?.let { vm.movePlaylistTracksStep(it.id, ids, up) }
                  },
                  playlistTargets = state.playlists.filter { it.id != matchedPlaylist?.id }.map { it.id to it.name },
                  onAddToPlaylist = { plId, ids -> vm.addTracksToPlaylist(plId, ids) },
                  onMoveToPlaylist =
                    matchedPlaylist?.let { cur -> { plId: Long, ids: List<String> -> vm.moveTracksToPlaylist(cur.id, plId, ids) } },
                )
              }

              composable<RouteNowPlaying> {
                val live by vm.uiState.collectAsStateWithLifecycle()
                NowPlayingScreen(
                  state = live,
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
                      shareTrackFile(t)
                    }
                  },
                  lyricsState = state.lyricsState,
                  onRefreshLyrics = vm::refreshLyrics,
                  onSaveLyrics = vm::saveEditedLyrics,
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
                val live by vm.uiState.collectAsStateWithLifecycle()
                QueueScreen(
                  state = live,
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
                  onShareLibrary = { showTransferDialog = true },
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
                      Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:cassmania@gmail.com")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, "쿠팡 뮤직 플레이어 의견 (v" + com.example.BuildConfig.VERSION_NAME + ")")
                      }
                    runCatching { context.startActivity(mailIntent) }
                      .onFailure { shareTextOrTrack("쿠팡 뮤직 플레이어 의견 (v" + com.example.BuildConfig.VERSION_NAME + ") → cassmania@gmail.com") }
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
                  onSaveCustomTheme = vm::saveCustomTheme,
                  onDeleteCustomTheme = vm::deleteCustomTheme,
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
                  onCheckUpdates = { vm.checkOtaUpdates(silent = false) },
                  onInstallBundle = vm::installPendingOtaBundle,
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
                  onImmersiveChange = { videoImmersive = it },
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
      onOpenDownloader = { q ->
        showScanDialog = false
        navController.navigate(RouteDownloader(q))
      },
      onPickMp3Files = {
        pendingTargetPlaylistId = null
        pickAudioFilesLauncher.launch(arrayOf("audio/*"))
      },
    )
  }

  if (showTransferDialog) {
    com.example.wifisync.WifiTransferHubDialog(
      tracks = state.tracks,
      playlists = state.playlists,
      initialId = state.playback.currentTrack?.id,
      onDismiss = { showTransferDialog = false },
      onShareFiles = { shareTrackFiles(it) },
    )
  }
  if (showBackupDialog) {
    BackupRestoreDialog(
      lastBackup = state.settings.lastBackupTimestamp,
      onDismiss = { showBackupDialog = false },
      onExportJson = { exportBackupLauncher.launch("coupang_music_player_backup.json") },
      onImportJson = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
      onShareJson = {
        vm.prepareBackupShare { file ->
          // 공유 창에서 Gmail(이메일)·Quick Share·카카오톡 '나에게'·PC 연결 앱 등을 고른다
          val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
          val send =
            Intent(Intent.ACTION_SEND).apply {
              type = "application/json"
              putExtra(Intent.EXTRA_STREAM, uri)
              putExtra(Intent.EXTRA_SUBJECT, "헤라 뮤직 플레이어 백업 " + file.nameWithoutExtension.removePrefix("hera_music_backup_"))
              putExtra(Intent.EXTRA_TEXT, "헤라 뮤직 플레이어 백업 파일입니다. 휴대폰 설정 > 데이터 백업과 복원 > 백업 JSON 파일에서 복원으로 되살릴 수 있습니다.")
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
          context.startActivity(Intent.createChooser(send, "백업 파일 보내기(이메일·PC)"))
        }
      },
    )
  }

  if (showFaqDialog) {
    FaqDialog(
      onDismiss = { showFaqDialog = false },
      isEn = state.settings.language == LanguageMode.EN,
    )
  }
}
