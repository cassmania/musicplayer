package com.example.viewmodel

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.MacAmpDatabase
import com.example.data.MusicRepository
import com.example.data.SettingsStore
import com.example.model.BuiltinCatalog
import com.example.model.EqPresetModel
import com.example.model.LanguageMode
import com.example.model.LibraryTab
import com.example.model.PlayerSettings
import com.example.model.PlaylistItem
import com.example.model.RepeatMode
import com.example.model.SkinThemeModel
import com.example.model.SortOrder
import com.example.model.TrackItem
import com.example.model.VideoItem
import com.example.ota.OtaCheckResult
import com.example.ota.OtaUpdateManager
import com.example.playback.MacAmpPlaybackService
import com.example.rust.RustAudioBridge
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlaybackUiState(
  val currentTrack: TrackItem? = null,
  val queue: List<TrackItem> = emptyList(),
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val shuffleEnabled: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.ALL,
  val sleepTimerRemainingSec: Int? = null,
)

data class MacAmpUiState(
  val tracks: List<TrackItem> = emptyList(),
  val playlists: List<PlaylistItem> = emptyList(),
  val videos: List<VideoItem> = emptyList(),
  val skins: List<SkinThemeModel> = BuiltinCatalog.defaultSkins,
  val eqPresets: List<EqPresetModel> = RustAudioBridge.loadBuiltinPresets(),
  val settings: PlayerSettings = PlayerSettings(),
  val playback: PlaybackUiState = PlaybackUiState(),
  val selectedTab: LibraryTab = LibraryTab.FOR_YOU,
  val sortOrder: SortOrder = SortOrder.TITLE,
  val searchQuery: String = "",
  val isSearchVisible: Boolean = false,
  val selectedTrackIds: Set<String> = emptySet(),
  val isMultiSelectMode: Boolean = false,
  val otaStatus: OtaCheckResult? = null,
  val isCheckingOta: Boolean = false,
  val isScanning: Boolean = false,
  val snackbarMessage: String? = null,
  val rustEngineBanner: String = RustAudioBridge.engineBanner(),
) {
  val activeSkin: SkinThemeModel
    get() = skins.firstOrNull { it.id == settings.activeSkinId } ?: skins.first()

  val favoriteTracks: List<TrackItem>
    get() = tracks.filter { it.isFavorite }

  val recentTracks: List<TrackItem>
    get() = tracks.sortedByDescending { it.lastPlayedAt }

  val mostPlayedTracks: List<TrackItem>
    get() = tracks.sortedByDescending { it.playCount }

  val sortedFilteredTracks: List<TrackItem>
    get() {
      val q = searchQuery.trim().lowercase()
      val filtered =
        if (q.isEmpty()) tracks
        else tracks.filter {
          it.title.lowercase().contains(q) ||
            it.artist.lowercase().contains(q) ||
            it.album.lowercase().contains(q) ||
            it.folderName.lowercase().contains(q)
        }
      return when (sortOrder) {
        SortOrder.TITLE -> filtered.sortedBy { it.title.lowercase() }
        SortOrder.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
        SortOrder.MOST_PLAYED -> filtered.sortedByDescending { it.playCount }
        SortOrder.RECENT -> filtered.sortedByDescending { it.lastPlayedAt }
      }
    }
}

class MacAmpViewModel(application: Application) : AndroidViewModel(application) {
  private val db = MacAmpDatabase.getInstance(application)
  private val settingsStore = SettingsStore(application)
  private val repository = MusicRepository(application, db, settingsStore)
  val otaManager = OtaUpdateManager(application, db, settingsStore)

  private val builtinPresets = RustAudioBridge.loadBuiltinPresets()

  private val playbackFlow = MutableStateFlow(PlaybackUiState())
  private val navFilterFlow = MutableStateFlow(NavFilterState())
  private val otaFlow = MutableStateFlow<OtaCheckResult?>(null)
  private val loadingFlagsFlow = MutableStateFlow(LoadingFlags())

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var mediaController: MediaController? = null
  private var sleepTimerJob: Job? = null
  private var pendingPlayRequest: Triple<List<TrackItem>, Int, Boolean>? = null
  private var hasAutoStarted = false

  private data class NavFilterState(
    val selectedTab: LibraryTab = LibraryTab.FOR_YOU,
    val sortOrder: SortOrder = SortOrder.TITLE,
    val searchQuery: String = "",
    val isSearchVisible: Boolean = false,
    val selectedTrackIds: Set<String> = emptySet(),
    val isMultiSelectMode: Boolean = false,
  )

  private data class LoadingFlags(
    val isCheckingOta: Boolean = false,
    val isScanning: Boolean = false,
    val snackbarMessage: String? = null,
  )

  private val libraryCombined =
    combine(
      repository.tracksFlow,
      repository.playlistsFlow,
      repository.videosFlow,
      repository.otaThemesFlow,
      repository.otaPresetsFlow,
    ) { tracks, playlists, videos, otaThemes, otaPresets ->
      LibraryBundle(tracks, playlists, videos, otaThemes, otaPresets)
    }

  private data class LibraryBundle(
    val tracks: List<TrackItem>,
    val playlists: List<PlaylistItem>,
    val videos: List<VideoItem>,
    val otaThemes: List<SkinThemeModel>,
    val otaPresets: List<EqPresetModel>,
  )

  val uiState: StateFlow<MacAmpUiState> =
    combine(
      libraryCombined,
      settingsStore.settingsFlow,
      playbackFlow,
      navFilterFlow,
      combine(otaFlow, loadingFlagsFlow) { ota, flags -> ota to flags },
    ) { lib, settings, playback, nav, (ota, flags) ->
      val current =
        playback.currentTrack?.let { cur -> lib.tracks.firstOrNull { it.id == cur.id } ?: cur }
          ?: lib.tracks.firstOrNull()
      MacAmpUiState(
        tracks = lib.tracks,
        playlists = lib.playlists,
        videos = lib.videos,
        skins = BuiltinCatalog.defaultSkins + lib.otaThemes,
        eqPresets = builtinPresets + lib.otaPresets,
        settings = settings,
        playback = playback.copy(currentTrack = current),
        selectedTab = nav.selectedTab,
        sortOrder = nav.sortOrder,
        searchQuery = nav.searchQuery,
        isSearchVisible = nav.isSearchVisible,
        selectedTrackIds = nav.selectedTrackIds,
        isMultiSelectMode = nav.isMultiSelectMode,
        otaStatus = ota,
        isCheckingOta = flags.isCheckingOta,
        isScanning = flags.isScanning,
        snackbarMessage = flags.snackbarMessage,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = MacAmpUiState(),
    )

  init {
    viewModelScope.launch {
      repository.seedDemoLibraryIfEmpty()
      val seeded = repository.tracksFlow.first()
      if (seeded.isNotEmpty() && !hasAutoStarted) {
        hasAutoStarted = true
        playTracks(seeded, startIndex = 0, shuffle = false)
      }
      val settings = settingsStore.settingsFlow.first()
      checkOtaUpdates(silent = true, customUrl = settings.customOtaFeedUrl, bundleVer = settings.installedBundleVersion)
    }
    connectMediaController()
    startPlaybackPolling()
  }

  private fun connectMediaController() {
    val app = getApplication<Application>()
    val token = SessionToken(app, ComponentName(app, MacAmpPlaybackService::class.java))
    val future = MediaController.Builder(app, token).buildAsync()
    controllerFuture = future
    future.addListener(
      {
        runCatching {
          val controller = future.get()
          mediaController = controller
          controller.repeatMode = Player.REPEAT_MODE_ALL
          pendingPlayRequest?.let { (tracks, idx, shuffle) ->
            pendingPlayRequest = null
            playTracks(tracks, idx, shuffle)
          }
          controller.addListener(
            object : Player.Listener {
              override fun onIsPlayingChanged(isPlaying: Boolean) {
                playbackFlow.update { it.copy(isPlaying = isPlaying) }
              }

              override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val trackId = mediaItem?.mediaId ?: return
                val matched = uiState.value.tracks.firstOrNull { it.id == trackId }
                if (matched != null) {
                  playbackFlow.update {
                    it.copy(
                      currentTrack = matched,
                      durationMs = controller.duration.coerceAtLeast(matched.durationMs),
                    )
                  }
                  viewModelScope.launch { repository.recordTrackPlayed(matched.id) }
                }
              }
            },
          )
        }
      },
      MoreExecutors.directExecutor(),
    )
  }

  private fun startPlaybackPolling() {
    viewModelScope.launch {
      while (true) {
        val controller = mediaController
        if (controller != null) {
          val dur = controller.duration.coerceAtLeast(0L)
          val pos = controller.currentPosition.coerceAtLeast(0L)
          val s = uiState.value.settings
          // Smooth crossfade volume ramp at tail when EQ is off
          if (s.crossfadeEnabled && !s.eqEnabled && controller.isPlaying && dur > 3000L) {
            val fadeMs = s.crossfadeDurationSec * 1000L
            val remaining = dur - pos
            if (remaining in 1..fadeMs) {
              controller.volume = (remaining.toFloat() / fadeMs.toFloat()).coerceIn(0.15f, 1f)
            } else if (pos < fadeMs) {
              controller.volume = (pos.toFloat() / fadeMs.toFloat()).coerceIn(0.25f, 1f)
            } else {
              controller.volume = 1f
            }
          } else if (controller.volume != 1f) {
            controller.volume = 1f
          }
          playbackFlow.update {
            it.copy(
              isPlaying = controller.isPlaying,
              positionMs = pos,
              durationMs = if (dur > 0L) dur else (it.currentTrack?.durationMs ?: 0L),
            )
          }
        }
        delay(250)
      }
    }
  }

  fun playTracks(tracks: List<TrackItem>, startIndex: Int = 0, shuffle: Boolean = false) {
    if (tracks.isEmpty()) return
    val ordered = if (shuffle) tracks.shuffled() else tracks
    val idx = if (shuffle) 0 else startIndex.coerceIn(0, ordered.lastIndex)
    val target = ordered[idx]
    playbackFlow.update {
      it.copy(
        currentTrack = target,
        queue = ordered,
        shuffleEnabled = shuffle,
        isPlaying = true,
        positionMs = 0L,
        durationMs = target.durationMs,
      )
    }
    viewModelScope.launch { repository.recordTrackPlayed(target.id) }

    val controller = mediaController
    if (controller == null) {
      pendingPlayRequest = Triple(ordered, idx, shuffle)
      return
    }
    val mediaItems =
      ordered.map { t ->
        MediaItem.Builder()
          .setMediaId(t.id)
          .setUri(t.uriString)
          .setMediaMetadata(
            MediaMetadata.Builder()
              .setTitle(t.title)
              .setArtist(t.artist)
              .setAlbumTitle(t.album)
              .build(),
          )
          .build()
      }
    controller.shuffleModeEnabled = shuffle
    controller.setMediaItems(mediaItems, idx, 0L)
    controller.prepare()
    controller.play()
  }

  fun togglePlayPause() {
    val controller = mediaController
    val current = uiState.value.playback.currentTrack
    if (controller == null) {
      val list = uiState.value.tracks
      if (list.isNotEmpty()) {
        val idx = current?.let { c -> list.indexOfFirst { it.id == c.id } }?.coerceAtLeast(0) ?: 0
        pendingPlayRequest = Triple(list, idx, false)
      }
      return
    }
    if (controller.mediaItemCount == 0 && current != null) {
      val list = uiState.value.tracks.ifEmpty { listOf(current) }
      val idx = list.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
      playTracks(list, idx)
      return
    }
    if (controller.isPlaying) controller.pause() else controller.play()
  }

  fun skipNext() {
    val controller = mediaController ?: return
    if (controller.hasNextMediaItem()) {
      controller.seekToNextMediaItem()
    } else if (uiState.value.tracks.isNotEmpty()) {
      playTracks(uiState.value.tracks, 0)
    }
  }

  fun skipPrevious() {
    val controller = mediaController ?: return
    if (controller.currentPosition > 3500L) {
      controller.seekTo(0L)
    } else if (controller.hasPreviousMediaItem()) {
      controller.seekToPreviousMediaItem()
    }
  }

  fun seekTo(positionMs: Long) {
    mediaController?.seekTo(positionMs.coerceAtLeast(0L))
    playbackFlow.update { it.copy(positionMs = positionMs) }
  }

  fun toggleShuffle() {
    val next = !uiState.value.playback.shuffleEnabled
    mediaController?.shuffleModeEnabled = next
    playbackFlow.update { it.copy(shuffleEnabled = next) }
  }

  fun cycleRepeatMode() {
    val next =
      when (uiState.value.playback.repeatMode) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
      }
    mediaController?.repeatMode =
      when (next) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
      }
    playbackFlow.update { it.copy(repeatMode = next) }
  }

  fun startSleepTimer(minutes: Int) {
    sleepTimerJob?.cancel()
    if (minutes <= 0) {
      playbackFlow.update { it.copy(sleepTimerRemainingSec = null) }
      return
    }
    sleepTimerJob =
      viewModelScope.launch {
        var remaining = minutes * 60
        while (remaining > 0) {
          playbackFlow.update { it.copy(sleepTimerRemainingSec = remaining) }
          delay(1000)
          remaining--
        }
        mediaController?.pause()
        playbackFlow.update { it.copy(sleepTimerRemainingSec = null, isPlaying = false) }
        showMessage("수면 타이머가 종료되어 재생을 일시 정지했습니다")
      }
  }

  fun selectTab(tab: LibraryTab) = navFilterFlow.update { it.copy(selectedTab = tab) }
  fun setSortOrder(order: SortOrder) = navFilterFlow.update { it.copy(sortOrder = order) }
  fun toggleSearchVisibility() =
    navFilterFlow.update {
      val next = !it.isSearchVisible
      it.copy(isSearchVisible = next, searchQuery = if (!next) "" else it.searchQuery)
    }

  fun updateSearchQuery(q: String) = navFilterFlow.update { it.copy(searchQuery = q) }

  fun toggleMultiSelectMode() =
    navFilterFlow.update { it.copy(isMultiSelectMode = !it.isMultiSelectMode, selectedTrackIds = emptySet()) }

  fun toggleTrackSelection(trackId: String) =
    navFilterFlow.update { state ->
      val next = state.selectedTrackIds.toMutableSet()
      if (!next.add(trackId)) next.remove(trackId)
      state.copy(selectedTrackIds = next)
    }

  fun toggleFavorite(trackId: String) {
    viewModelScope.launch { repository.toggleFavorite(trackId) }
  }

  fun createPlaylist(name: String, trackIds: List<String> = emptyList()) {
    viewModelScope.launch {
      repository.createPlaylist(name, trackIds)
      navFilterFlow.update { it.copy(isMultiSelectMode = false, selectedTrackIds = emptySet()) }
      showMessage("재생목록 '$name' 생성 완료")
    }
  }

  fun addTrackToPlaylist(playlistId: Long, trackId: String) {
    viewModelScope.launch {
      repository.addTrackToPlaylist(playlistId, trackId)
      showMessage("재생목록에 추가했습니다")
    }
  }

  fun deletePlaylist(playlistId: Long) {
    viewModelScope.launch { repository.deletePlaylist(playlistId) }
  }

  fun importAudioFiles(uris: List<Uri>) {
    if (uris.isEmpty()) return
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isScanning = true) }
      val added = repository.importAudioUris(uris)
      loadingFlagsFlow.update { it.copy(isScanning = false) }
      showMessage("${added}곡을 라이브러리에 추가했습니다")
    }
  }

  fun scanVaultFolder(treeUri: Uri) {
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isScanning = true) }
      val added = repository.scanVaultTree(treeUri)
      loadingFlagsFlow.update { it.copy(isScanning = false) }
      showMessage("Vault 폴더에서 ${added}곡을 스캔했습니다")
    }
  }

  fun scanDeviceMediaStore() {
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isScanning = true) }
      val added = repository.scanMediaStoreAudio()
      loadingFlagsFlow.update { it.copy(isScanning = false) }
      showMessage("기기 음악 스캔 완료 (${added}곡 발견)")
    }
  }

  fun addVideo(uri: Uri) {
    viewModelScope.launch {
      repository.addVideoUri(uri)
      showMessage("비디오가 추가되었습니다")
    }
  }

  // EQ & Sound FX
  fun setEqEnabled(enabled: Boolean) =
    updateEq { it.copy(eqEnabled = enabled) }

  fun selectEqPreset(preset: EqPresetModel) =
    viewModelScope.launch {
      val s = uiState.value.settings
      settingsStore.updateEqState(
        enabled = true,
        presetId = preset.id,
        is10Band = s.is10BandMode,
        bands10 = preset.bands10,
        reverbIndex = preset.reverbIndex,
        bassBoost = preset.bassBoost,
        virtualizer = preset.virtualizer,
      )
    }

  fun toggleBandMode(is10Band: Boolean) =
    updateEq { it.copy(is10BandMode = is10Band) }

  fun updateBandGain(bandIndex: Int, gainDb: Float) {
    val s = uiState.value.settings
    val updated = s.customBands10.toMutableList()
    if (s.is10BandMode) {
      if (bandIndex in updated.indices) updated[bandIndex] = gainDb.coerceIn(-15f, 15f)
    } else {
      val targetPair =
        when (bandIndex) {
          0 -> listOf(0, 1)
          1 -> listOf(2, 3)
          2 -> listOf(4, 5)
          3 -> listOf(6, 7)
          else -> listOf(8, 9)
        }
      targetPair.forEach { idx -> updated[idx] = gainDb.coerceIn(-15f, 15f) }
    }
    viewModelScope.launch {
      settingsStore.updateEqState(
        enabled = s.eqEnabled,
        presetId = "custom",
        is10Band = s.is10BandMode,
        bands10 = updated,
        reverbIndex = s.reverbIndex,
        bassBoost = s.bassBoost,
        virtualizer = s.virtualizer,
      )
    }
  }

  fun setReverbIndex(index: Int) = updateEq { it.copy(reverbIndex = index) }
  fun setBassBoost(strength: Int) = updateEq { it.copy(bassBoost = strength.coerceIn(0, 1000)) }
  fun setVirtualizer(strength: Int) = updateEq { it.copy(virtualizer = strength.coerceIn(0, 1000)) }

  private fun updateEq(transform: (PlayerSettings) -> PlayerSettings) {
    val next = transform(uiState.value.settings)
    viewModelScope.launch {
      settingsStore.updateEqState(
        enabled = next.eqEnabled,
        presetId = next.activeEqPresetId,
        is10Band = next.is10BandMode,
        bands10 = next.customBands10,
        reverbIndex = next.reverbIndex,
        bassBoost = next.bassBoost,
        virtualizer = next.virtualizer,
      )
    }
  }

  // Settings & Skin & OTA
  fun selectSkin(skinId: String) {
    viewModelScope.launch { settingsStore.updateSkin(skinId) }
  }

  fun setConcurrentPlayback(v: Boolean) = viewModelScope.launch { settingsStore.setConcurrentPlayback(v) }
  fun setCrossfade(enabled: Boolean, sec: Int? = null) =
    viewModelScope.launch {
      if (enabled && uiState.value.settings.eqEnabled) {
        settingsStore.updateEqState(
          enabled = false,
          presetId = uiState.value.settings.activeEqPresetId,
          is10Band = uiState.value.settings.is10BandMode,
          bands10 = uiState.value.settings.customBands10,
          reverbIndex = uiState.value.settings.reverbIndex,
          bassBoost = uiState.value.settings.bassBoost,
          virtualizer = uiState.value.settings.virtualizer,
        )
      }
      settingsStore.setCrossfade(enabled, sec)
    }

  fun setGapless(v: Boolean) = viewModelScope.launch { settingsStore.setGapless(v) }
  fun setPauseOnDisconnect(v: Boolean) = viewModelScope.launch { settingsStore.setPauseOnDisconnect(v) }
  fun setNotifications(v: Boolean) = viewModelScope.launch { settingsStore.setNotifications(v) }
  fun setDockFloatingGlow(v: Boolean) = viewModelScope.launch { settingsStore.setDockFloatingGlow(v) }
  fun setLanguage(lang: LanguageMode) = viewModelScope.launch { settingsStore.setLanguage(lang) }
  fun setCustomOtaUrl(url: String) = viewModelScope.launch { settingsStore.setCustomOtaFeedUrl(url) }

  fun checkOtaUpdates(
    silent: Boolean = false,
    customUrl: String = uiState.value.settings.customOtaFeedUrl,
    bundleVer: String = uiState.value.settings.installedBundleVersion,
  ) {
    viewModelScope.launch {
      if (!silent) loadingFlagsFlow.update { it.copy(isCheckingOta = true) }
      val result = otaManager.checkForUpdates(bundleVer, customUrl)
      otaFlow.value = result
      if (!silent) {
        loadingFlagsFlow.update { it.copy(isCheckingOta = false) }
        showMessage(
          if (result.hasUpdate) "새 번들 ${result.availableBundle.bundleVersion} 업데이트 가능"
          else "최신 번들(${bundleVer})을 사용 중입니다",
        )
      }
    }
  }

  fun installPendingOtaBundle() {
    val result = uiState.value.otaStatus ?: return
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isCheckingOta = true) }
      otaManager.applyOtaBundle(result.availableBundle)
      val refreshed =
        otaManager.checkForUpdates(
          result.availableBundle.bundleVersion,
          uiState.value.settings.customOtaFeedUrl,
        )
      otaFlow.value = refreshed
      loadingFlagsFlow.update { it.copy(isCheckingOta = false) }
      showMessage(
        "OTA 번들 ${result.availableBundle.bundleVersion} 적용 완료! 스킨 ${result.availableBundle.themes.size}종 & EQ ${result.availableBundle.eqPresets.size}종 추가됨",
      )
    }
  }

  fun exportBackup(uri: Uri) {
    viewModelScope.launch {
      val ts = repository.exportBackupToUri(uri, uiState.value.settings)
      showMessage("데이터 백업 완료 ($ts)")
    }
  }

  fun importBackup(uri: Uri) {
    viewModelScope.launch {
      val ok = repository.importBackupFromUri(uri)
      showMessage(if (ok) "백업 데이터 복원 완료" else "유효한 백업 JSON 파일이 아닙니다")
    }
  }

  fun showMessage(msg: String) {
    loadingFlagsFlow.update { it.copy(snackbarMessage = msg) }
  }

  fun clearMessage() {
    loadingFlagsFlow.update { it.copy(snackbarMessage = null) }
  }

  override fun onCleared() {
    controllerFuture?.let { MediaController.releaseFuture(it) }
    super.onCleared()
  }
}
