package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.ui.components.MacOsAmbientBackdrop
import com.example.ui.components.MacOsSquircleDockPlayer
import com.example.ui.screens.BackupRestoreDialog
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.FaqDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MusicRecapScreen
import com.example.ui.screens.MusicScanDialog
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.OtaUpdateScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkinThemeScreen
import com.example.ui.screens.SleepTimerDialog
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.theme.MacAmpTheme
import com.example.viewmodel.MacAmpViewModel
import kotlinx.serialization.Serializable

@Serializable data object RouteLibrary
@Serializable data class RouteCollection(val title: String, val filterKind: String, val showPlayCounts: Boolean)
@Serializable data object RouteNowPlaying
@Serializable data object RouteEqualizer
@Serializable data object RouteSettings
@Serializable data object RouteSkinTheme
@Serializable data object RouteOtaUpdates
@Serializable data object RouteRecap
@Serializable data object RouteVideoPlayer

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MacAmpRootApp()
    }
  }
}

@Composable
fun MacAmpRootApp(vm: MacAmpViewModel = viewModel()) {
  val state by vm.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }

  var showSleepTimerDialog by remember { mutableStateOf(false) }
  var showScanDialog by remember { mutableStateOf(false) }
  var showBackupDialog by remember { mutableStateOf(false) }
  var showFaqDialog by remember { mutableStateOf(false) }

  // Collection cache for arbitrary folder/album/artist/playlist routes
  var customCollectionTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }

  LaunchedEffect(state.snackbarMessage) {
    state.snackbarMessage?.let { msg ->
      snackbarHostState.showSnackbar(msg)
      vm.clearMessage()
    }
  }

  val pickAudioFilesLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
      if (uris.isNotEmpty()) vm.importAudioFiles(uris)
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
    context.startActivity(Intent.createChooser(intent, "MacAmp 공유"))
  }

  fun goHome() {
    vm.selectTab(LibraryTab.FOR_YOU)
    navController.popBackStack(RouteLibrary, inclusive = false)
  }

  MacAmpTheme(activeSkin = state.activeSkin) {
    val backEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backEntry?.destination?.route ?: ""
    val showDock =
      currentRoute.contains("RouteLibrary") || currentRoute.contains("RouteCollection")

    MacOsAmbientBackdrop {
      Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
      ) { innerPadding ->
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .statusBarsPadding()
              .padding(top = innerPadding.calculateTopPadding().coerceAtMost(8.dp)),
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
                  onSortOrderChange = vm::setSortOrder,
                  onPlayTracks = vm::playTracks,
                  onToggleFavorite = vm::toggleFavorite,
                  onOpenCollection = { title, list, showPlayCounts ->
                    customCollectionTracks = list
                    navController.navigate(RouteCollection(title, "custom", showPlayCounts))
                  },
                  onOpenRecap = { navController.navigate(RouteRecap) },
                  onOpenVideo = { navController.navigate(RouteVideoPlayer) },
                  onOpenSettings = { navController.navigate(RouteSettings) },
                  onPickAudioFiles = { pickAudioFilesLauncher.launch(arrayOf("audio/*")) },
                  onPickVaultFolder = { pickVaultFolderLauncher.launch(null) },
                  onCreatePlaylist = vm::createPlaylist,
                  onAddTrackToPlaylist = vm::addTrackToPlaylist,
                  onDeletePlaylist = vm::deletePlaylist,
                  onShareTrack = { t -> shareTextOrTrack("🎵 ${t.title} - ${t.artist} (MacAmp)") },
                  onToggleMultiSelect = vm::toggleMultiSelectMode,
                  onToggleTrackSelect = vm::toggleTrackSelection,
                )
              }

              composable<RouteCollection> { entry ->
                val args = entry.toRoute<RouteCollection>()
                val list =
                  when (args.filterKind) {
                    "most_played" -> state.mostPlayedTracks
                    "favorites" -> state.favoriteTracks
                    "recent" -> state.recentTracks
                    else -> customCollectionTracks
                  }
                CollectionDetailScreen(
                  title = args.title,
                  tracks = list,
                  showPlayCounts = args.showPlayCounts,
                  activeTrackId = state.playback.currentTrack?.id,
                  language = state.settings.language,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onPlayTracks = vm::playTracks,
                  onToggleFavorite = vm::toggleFavorite,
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
                  onOpenSleepTimer = { showSleepTimerDialog = true },
                  onShareTrack = {
                    state.playback.currentTrack?.let { t ->
                      shareTextOrTrack("🎵 ${t.title} - ${t.artist} (MacAmp)")
                    }
                  },
                )
              }

              composable<RouteEqualizer> {
                EqualizerScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onToggleEnabled = vm::setEqEnabled,
                  onSelectPreset = vm::selectEqPreset,
                  onToggleBandMode = vm::toggleBandMode,
                  onBandChange = vm::updateBandGain,
                  onReverbChange = vm::setReverbIndex,
                  onBassBoostChange = vm::setBassBoost,
                  onVirtualizerChange = vm::setVirtualizer,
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
                  onOpenSleepTimer = { showSleepTimerDialog = true },
                  onOpenEqualizer = { navController.navigate(RouteEqualizer) },
                  onToggleConcurrent = vm::setConcurrentPlayback,
                  onToggleCrossfade = { enabled -> vm.setCrossfade(enabled) },
                  onToggleGapless = vm::setGapless,
                  onToggleDockGlow = vm::setDockFloatingGlow,
                  onOpenVideoPlayer = { navController.navigate(RouteVideoPlayer) },
                  onScanVideo = {
                    videoPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                    )
                  },
                  onOpenSkinTheme = { navController.navigate(RouteSkinTheme) },
                  onShareLibrary = {
                    val summary =
                      state.tracks.take(10).joinToString("\n") { "• ${it.title} - ${it.artist}" }
                    shareTextOrTrack("MacAmp 내 음악 라이브러리 (${state.tracks.size}곡):\n$summary")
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
                      Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:support@macamp.audio")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, "MacAmp Feedback (v1.2.0)")
                      }
                    runCatching { context.startActivity(mailIntent) }
                      .onFailure { shareTextOrTrack("MacAmp Feedback (v1.2.0)") }
                  },
                )
              }

              composable<RouteSkinTheme> {
                SkinThemeScreen(
                  state = state,
                  onBack = { navController.popBackStack() },
                  onGoHome = ::goHome,
                  onSelectSkin = vm::selectSkin,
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
                    navController.navigate(RouteNowPlaying)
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
            }

            // Floating macOS Squircle Dock Mini Player
            val currentTrack = state.playback.currentTrack
            if (showDock && currentTrack != null) {
              MacOsSquircleDockPlayer(
                track = currentTrack,
                isPlaying = state.playback.isPlaying,
                glowEnabled = state.settings.dockFloatingGlow,
                onExpandClick = { navController.navigate(RouteNowPlaying) },
                onPlayPauseClick = vm::togglePlayPause,
                onNextClick = vm::skipNext,
                modifier = Modifier.align(Alignment.BottomCenter),
              )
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
      onPickMp3Files = { pickAudioFilesLauncher.launch(arrayOf("audio/*")) },
    )
  }

  if (showBackupDialog) {
    BackupRestoreDialog(
      lastBackup = state.settings.lastBackupTimestamp,
      onDismiss = { showBackupDialog = false },
      onExportJson = { exportBackupLauncher.launch("macamp_backup.json") },
      onImportJson = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
    )
  }

  if (showFaqDialog) {
    FaqDialog(onDismiss = { showFaqDialog = false })
  }
}
