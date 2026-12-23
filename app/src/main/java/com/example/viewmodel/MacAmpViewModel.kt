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
import com.example.ai.AiAlbumArtRepository
import com.example.ai.AlbumArtGenerationRequest
import com.example.ai.AlbumArtStylePreset
import com.example.ai.PlaceholderAiAlbumArtRepository
import com.example.ai.TrackMetadataInspector
import com.example.data.MacAmpDatabase
import com.example.data.MusicRepository
import com.example.data.SettingsStore
import com.example.lyrics.LyricsRepository
import com.example.model.AudioFocusPolicy
import com.example.model.BuiltinCatalog
import com.example.model.CrossfadeCurve
import com.example.model.EqPresetModel
import com.example.model.GlassBlurIntensity
import com.example.model.LanguageMode
import com.example.model.LibrarySearchResults
import com.example.model.LibrarySorter
import com.example.model.LibraryTab
import com.example.model.LyricsState
import com.example.model.PlayerSettings
import com.example.model.PlaylistItem
import com.example.model.RepeatMode
import com.example.model.SearchFilterScope
import com.example.model.SkinThemeModel
import com.example.model.SmartPlaylistItem
import com.example.model.SmartPlaylistRuleType
import com.example.model.SortOrder
import com.example.model.TrackItem
import com.example.model.VideoItem
import com.example.model.VisualizerDisplayMode
import com.example.ota.OtaCheckResult
import com.example.ota.OtaUpdateManager
import com.example.playback.AudioFocusStatus
import com.example.playback.AudioFocusTelemetry
import com.example.playback.AudioFxLiveBridge
import com.example.playback.AudioFxTelemetry
import com.example.playback.AudioStreamStats
import com.example.playback.AudioStreamStatsTelemetry
import com.example.playback.CrossfadeMath
import com.example.playback.CrossfadeStatus
import com.example.playback.CrossfadeTelemetry
import com.example.playback.GainRampPhase
import com.example.playback.GainRampStatus
import com.example.playback.GainRampTelemetry
import com.example.playback.GaplessPlaybackEngine
import com.example.playback.LiveAudioFxParams
import com.example.playback.MacAmpPlaybackService
import com.example.playback.Media3AudioFxStatus
import com.example.playback.PauseResumeGainRampMath
import com.example.playback.QueueEntry
import com.example.playback.QueueManager
import com.example.playback.QueueState
import com.example.rust.RustAudioBridge
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

data class RemovedQueueRecord(
  val entry: QueueEntry,
  val originalIndex: Int,
)

data class PlaybackUiState(
  val currentTrack: TrackItem? = null,
  val queue: List<TrackItem> = emptyList(),
  val queueEntries: List<QueueEntry> = emptyList(),
  val unshuffledQueueEntries: List<QueueEntry> = emptyList(),
  val currentQueueIndex: Int = 0,
  val isPlaying: Boolean = false,
  val positionMs: Long = 0L,
  val bufferedPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val shuffleEnabled: Boolean = false,
  val repeatMode: RepeatMode = RepeatMode.ALL,
  val sleepTimerRemainingSec: Int? = null,
  val lastRemovedQueueItem: RemovedQueueRecord? = null,
) {
  val upcomingEntries: List<QueueEntry>
    get() =
      if (currentQueueIndex in queueEntries.indices && currentQueueIndex + 1 < queueEntries.size) {
        queueEntries.subList(currentQueueIndex + 1, queueEntries.size)
      } else {
        emptyList()
      }

  val previousEntries: List<QueueEntry>
    get() =
      if (currentQueueIndex in 1..queueEntries.size) {
        queueEntries.subList(0, currentQueueIndex.coerceAtMost(queueEntries.size))
      } else {
        emptyList()
      }
}

sealed interface AiCoverArtState {
  data object Idle : AiCoverArtState

  data class Generating(
    val trackId: String,
    val trackTitle: String,
    val batchIndex: Int? = null,
    val batchTotal: Int? = null,
  ) : AiCoverArtState

  data class Success(
    val trackId: String,
    val trackTitle: String,
    val prompt: String,
    val artworkUri: String,
    val isPlaceholder: Boolean,
    val noticeEn: String,
    val noticeKo: String,
  ) : AiCoverArtState

  data class Error(
    val trackId: String?,
    val message: String,
  ) : AiCoverArtState
}

data class MacAmpUiState(
  val tracks: List<TrackItem> = emptyList(),
  val playlists: List<PlaylistItem> = emptyList(),
  val smartPlaylists: List<SmartPlaylistItem> = emptyList(),
  val videos: List<VideoItem> = emptyList(),
  val skins: List<SkinThemeModel> = BuiltinCatalog.defaultSkins,
  val eqPresets: List<EqPresetModel> = RustAudioBridge.loadBuiltinPresets(),
  val userEqPresets: List<EqPresetModel> = emptyList(),
  val settings: PlayerSettings = PlayerSettings(),
  val playback: PlaybackUiState = PlaybackUiState(),
  val selectedTab: LibraryTab = LibraryTab.FOR_YOU,
  val sortOrder: SortOrder = SortOrder.TITLE,
  val sortAscending: Boolean = true,
  val searchQuery: String = "",
  val searchFilterScope: SearchFilterScope = SearchFilterScope.ALL,
  val isSearchVisible: Boolean = false,
  val selectedTrackIds: Set<String> = emptySet(),
  val isMultiSelectMode: Boolean = false,
  val otaStatus: OtaCheckResult? = null,
  val isCheckingOta: Boolean = false,
  val isScanning: Boolean = false,
  val snackbarMessage: String? = null,
  val lyricsState: LyricsState = LyricsState.Idle,
  val aiCoverArtState: AiCoverArtState = AiCoverArtState.Idle,
  val aiRequiresFirebaseSetup: Boolean = true,
  val audioFxStatus: Media3AudioFxStatus = Media3AudioFxStatus(),
  val crossfadeStatus: CrossfadeStatus = CrossfadeStatus(),
  val gainRampStatus: GainRampStatus = GainRampStatus(),
  val audioFocusStatus: AudioFocusStatus = AudioFocusStatus(),
  val audioStreamStats: AudioStreamStats = AudioStreamStats(),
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

  val tracksMissingMetadata: List<TrackItem>
    get() = tracks.filter { TrackMetadataInspector.needsAiArtwork(it) }

  val sortedFilteredTracks: List<TrackItem>
    get() = LibrarySorter.sortAndFilter(tracks, searchQuery, searchFilterScope, sortOrder, sortAscending)

  val searchResults: LibrarySearchResults
    get() = LibrarySorter.searchGrouped(tracks, searchQuery, searchFilterScope, sortOrder, sortAscending)
}

/**
 * 재생 중에는 위치가 초당 8번 바뀐다. 그때마다 대기열 전체를 새로 만들지 않도록,
 * 대기열이나 보관함이 실제로 바뀌었을 때만 다시 계산하고 아니면 앞 결과를 그대로 돌려준다.
 */
internal class QueueRefreshCache {
  private var inEntries: List<QueueEntry>? = null
  private var inTracks: Map<String, TrackItem>? = null
  var entries: List<QueueEntry> = emptyList()
    private set
  var tracks: List<TrackItem> = emptyList()
    private set

  fun refresh(source: List<QueueEntry>, tracksById: Map<String, TrackItem>): List<QueueEntry> {
    if (source !== inEntries || tracksById !== inTracks) {
      inEntries = source
      inTracks = tracksById
      entries = QueueManager.refreshTrackMetadata(source, tracksById)
      tracks = entries.map { it.track }
    }
    return entries
  }
}

/** 재생 위치처럼 계속 바뀌는 값만 뺀 상태. 보관함·설정 화면은 이것을 써서 재생 중에도 다시 그리지 않는다. */
internal fun MacAmpUiState.withoutPosition(): MacAmpUiState =
  copy(playback = playback.copy(positionMs = 0L, bufferedPositionMs = 0L))

class MacAmpViewModel(application: Application) : AndroidViewModel(application) {
  private val db = MacAmpDatabase.getInstance(application)
  private val settingsStore = SettingsStore(application)
  private val repository = MusicRepository(application, db, settingsStore)
  private val lyricsRepository = LyricsRepository(db, application)
  private val aiAlbumArtRepository: AiAlbumArtRepository = PlaceholderAiAlbumArtRepository()
  val otaManager = OtaUpdateManager(application, db, settingsStore)

  private val builtinPresets = RustAudioBridge.loadBuiltinPresets()

  private val playbackFlow = MutableStateFlow(PlaybackUiState())
  private val navFilterFlow = MutableStateFlow(NavFilterState())
  private val otaFlow = MutableStateFlow<OtaCheckResult?>(null)
  private val loadingFlagsFlow = MutableStateFlow(LoadingFlags())
  private val missingFolderFlow = MutableStateFlow<Uri?>(null)
  /** 권한이 없어 재생할 수 없는 폴더. 화면이 폴더 선택 창을 띄워 다시 허용받는다. */
  val missingFolderGrant: StateFlow<Uri?> = missingFolderFlow
  private var lastPromptedFolder: Uri? = null

  private suspend fun checkStorageAccess() {
    val missing = repository.repairStorageAccess()
    if (missing != null && missing != lastPromptedFolder) {
      lastPromptedFolder = missing
      missingFolderFlow.value = missing
    }
  }

  fun consumeMissingFolderPrompt() {
    missingFolderFlow.value = null
  }
  private val lyricsFlow = MutableStateFlow<LyricsState>(LyricsState.Idle)
  private val aiCoverArtFlow = MutableStateFlow<AiCoverArtState>(AiCoverArtState.Idle)
  private val optimisticPlaylistOrderFlow = MutableStateFlow<Map<Long, List<String>>>(emptyMap())
  val visualizerFrame: StateFlow<com.example.playback.VisualizerFrame> =
    com.example.playback.VisualizerTelemetry.frame

  private var controllerFuture: ListenableFuture<MediaController>? = null
  private var mediaController: MediaController? = null
  private var sleepTimerJob: Job? = null
  private var lyricsFetchJob: Job? = null
  private var aiCoverJob: Job? = null
  private var eqPersistJob: Job? = null
  private var playlistReorderPersistJob: Job? = null
  private var activeSourcePlaylistId: Long? = null
  private var pendingPlayRequest: Triple<List<TrackItem>, Int, Boolean>? = null
  private var pendingSeekHoldUntilMs = 0L

  private data class NavFilterState(
    val selectedTab: LibraryTab = LibraryTab.FOR_YOU,
    val searchQuery: String = "",
    val searchFilterScope: SearchFilterScope = SearchFilterScope.ALL,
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
      combine(repository.playlistsFlow, repository.smartPlaylistsFlow) { playlists, smartPlaylists ->
        playlists to smartPlaylists
      },
      repository.videosFlow,
      repository.otaThemesFlow,
      combine(repository.otaPresetsFlow, repository.userEqPresetsFlow) { otaPresets, userEqPresets ->
        otaPresets to userEqPresets
      },
    ) { tracks, (playlists, smartPlaylists), videos, otaThemes, (otaPresets, userEqPresets) ->
      LibraryBundle(tracks, playlists, smartPlaylists, videos, otaThemes, otaPresets, userEqPresets)
    }

  private data class LibraryBundle(
    val tracks: List<TrackItem>,
    val playlists: List<PlaylistItem>,
    val smartPlaylists: List<SmartPlaylistItem>,
    val videos: List<VideoItem>,
    val otaThemes: List<SkinThemeModel>,
    val otaPresets: List<EqPresetModel>,
    val userEqPresets: List<EqPresetModel>,
  ) {
    val tracksById: Map<String, TrackItem> = tracks.associateBy { it.id }
    val skins: List<SkinThemeModel> = BuiltinCatalog.defaultSkins + otaThemes
    // 아무것도 재생 전이면 보관함 맨 앞 곡(뉴진스 등)이 아니라 마지막에 들은 곡을 보여 준다
    val idleTrack: TrackItem? =
      tracks.maxByOrNull { it.lastPlayedAt }?.takeIf { it.lastPlayedAt > 0L } ?: tracks.firstOrNull()
  }

  private val queueCache = QueueRefreshCache()
  private val unshuffledCache = QueueRefreshCache()

  private data class AuxiliaryState(
    val ota: OtaCheckResult?,
    val flags: LoadingFlags,
    val lyricsAndAi: Pair<LyricsState, AiCoverArtState>,
    val audioFx: Media3AudioFxStatus,
    val transitions: Pair<CrossfadeStatus, GainRampStatus>,
    val streamAndFocus: Pair<AudioStreamStats, AudioFocusStatus>,
  )

  private val effectiveSettingsFlow =
    combine(settingsStore.settingsFlow, AudioFxLiveBridge.liveParams) { stored, live ->
      if (live == null) stored
      else stored.copy(
        eqEnabled = live.eqEnabled,
        activeEqPresetId = live.activeEqPresetId,
        is10BandMode = live.is10BandMode,
        customBands10 = live.bands10,
        bassBoost = live.bassBoost,
        virtualizer = live.virtualizer,
        reverbIndex = live.reverbIndex,
      )
    }

  private val resolvedPlaylistsFlow =
    combine(repository.playlistsFlow, optimisticPlaylistOrderFlow) { playlists, overrides ->
      if (overrides.isEmpty()) playlists
      else playlists.map { pl ->
        val customOrder = overrides[pl.id]
        if (customOrder == null) {
          pl
        } else {
          val currentSet = pl.trackIds.toSet()
          val merged =
            customOrder.filter { it in currentSet } +
              pl.trackIds.filter { it !in customOrder }
          pl.copy(trackIds = merged)
        }
      }
    }

  private val libraryWithPlaylistsFlow =
    combine(libraryCombined, resolvedPlaylistsFlow) { lib, resolvedPlaylists ->
      lib.copy(playlists = resolvedPlaylists)
    }

  val uiState: StateFlow<MacAmpUiState> =
    combine(
      libraryWithPlaylistsFlow,
      effectiveSettingsFlow,
      playbackFlow,
      navFilterFlow,
      combine(
        otaFlow,
        loadingFlagsFlow,
        combine(lyricsFlow, aiCoverArtFlow) { lyrics, aiArt -> lyrics to aiArt },
        combine(
          AudioFxTelemetry.status,
          combine(AudioStreamStatsTelemetry.format, AudioFocusTelemetry.status) { s, f -> s to f },
        ) { fx, streamFocus -> fx to streamFocus },
        combine(CrossfadeTelemetry.status, GainRampTelemetry.status) { xfade, ramp -> xfade to ramp },
      ) { ota, flags, lyricsAndAi, (audioFx, streamAndFocus), transitions ->
        AuxiliaryState(ota, flags, lyricsAndAi, audioFx, transitions, streamAndFocus)
      },
    ) { lib, settings, playback, nav, aux ->
      val refreshedEntries = queueCache.refresh(playback.queueEntries, lib.tracksById)
      val refreshedUnshuffled = unshuffledCache.refresh(playback.unshuffledQueueEntries, lib.tracksById)
      val current = playback.currentTrack?.let { cur -> lib.tracksById[cur.id] ?: cur } ?: lib.idleTrack
      val gainRamp = aux.transitions.second
      val effectiveIsPlaying =
        when (gainRamp.phase) {
          GainRampPhase.RAMPING_DOWN -> false
          GainRampPhase.RAMPING_UP -> true
          GainRampPhase.IDLE -> playback.isPlaying
        }
      MacAmpUiState(
        tracks = lib.tracks,
        playlists = lib.playlists,
        smartPlaylists = lib.smartPlaylists,
        videos = lib.videos,
        skins = lib.skins,
        eqPresets = builtinPresets + lib.otaPresets,
        userEqPresets = lib.userEqPresets,
        settings = settings,
        playback =
          playback.copy(
            currentTrack = current,
            queueEntries = refreshedEntries,
            unshuffledQueueEntries = refreshedUnshuffled,
            queue = queueCache.tracks,
            isPlaying = effectiveIsPlaying,
          ),
        selectedTab = nav.selectedTab,
        sortOrder = settings.librarySortOrder,
        sortAscending = settings.librarySortAscending,
        searchQuery = nav.searchQuery,
        searchFilterScope = nav.searchFilterScope,
        isSearchVisible = nav.isSearchVisible,
        selectedTrackIds = nav.selectedTrackIds,
        isMultiSelectMode = nav.isMultiSelectMode,
        otaStatus = aux.ota,
        isCheckingOta = aux.flags.isCheckingOta,
        isScanning = aux.flags.isScanning,
        snackbarMessage = aux.flags.snackbarMessage,
        lyricsState = aux.lyricsAndAi.first,
        aiCoverArtState = aux.lyricsAndAi.second,
        aiRequiresFirebaseSetup = aiAlbumArtRepository.requiresFirebaseSetup,
        audioFxStatus = aux.audioFx,
        crossfadeStatus = aux.transitions.first,
        gainRampStatus = gainRamp,
        audioFocusStatus = aux.streamAndFocus.second,
        audioStreamStats = aux.streamAndFocus.first,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = MacAmpUiState(),
    )

  /** 재생 위치를 뺀 화면 상태. 위치가 필요한 플레이어·대기열 화면만 [uiState]를 직접 본다. */
  val screenState: StateFlow<MacAmpUiState> =
    uiState
      .map { it.withoutPosition() }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MacAmpUiState(),
      )

  init {
    viewModelScope.launch {
      repository.initializeLibraryWithoutDemoTracks()
      repository.restoreOriginalArtwork()
      checkStorageAccess()
      val libDupes = repository.removeDuplicateTracks()
      val plDupes = repository.removeDuplicatePlaylistTracks()
      if (libDupes + plDupes > 0) {
        showMessage("중복 곡 정리: 보관함 ${libDupes}곡, 재생목록 ${plDupes}곡 (파일은 그대로)")
      }
      val settings = settingsStore.settingsFlow.first()
      checkOtaUpdates(silent = true, customUrl = settings.customOtaFeedUrl, bundleVer = settings.installedBundleVersion)
    }
    observeTrackForLyrics()
    connectMediaController()
    startPlaybackPolling()
  }

  private fun observeTrackForLyrics() {
    viewModelScope.launch {
      combine(repository.tracksFlow, playbackFlow.map { it.currentTrack }.distinctUntilChanged()) { tracks, playing ->
        playing?.let { cur -> tracks.firstOrNull { it.id == cur.id } ?: cur }
          ?: tracks.firstOrNull()
      }
        .distinctUntilChangedBy { it?.id }
        .collect { track ->
          if (track != null) {
            fetchLyricsForTrack(track)
          } else {
            lyricsFetchJob?.cancel()
            lyricsFlow.value = LyricsState.Idle
          }
        }
    }
  }

  fun refreshLyrics(customTitle: String? = null, customArtist: String? = null) {
    val track = uiState.value.playback.currentTrack ?: return
    fetchLyricsForTrack(
      track = track,
      customTitle = customTitle,
      customArtist = customArtist,
      forceRefresh = true,
    )
  }

  fun saveEditedLyrics(text: String) {
    val track = uiState.value.playback.currentTrack ?: return
    lyricsFetchJob?.cancel()
    lyricsFetchJob =
      viewModelScope.launch {
        lyricsFlow.value = lyricsRepository.saveEditedLyrics(track, text)
        val isEn = uiState.value.settings.language == LanguageMode.EN
        showMessage(if (isEn) "Lyrics saved" else "가사를 저장했습니다")
      }
  }

  fun importLrcForCurrentTrack(uri: Uri) {
    val track = uiState.value.playback.currentTrack ?: return
    lyricsFetchJob?.cancel()
    val isEn = uiState.value.settings.language == LanguageMode.EN
    lyricsFlow.value =
      LyricsState.Loading(
        trackId = track.id,
        queryTitle = track.title,
        queryArtist = track.artist,
      )
    lyricsFetchJob =
      viewModelScope.launch {
        val raw =
          kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
              getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
              }
            }.getOrNull()
          }.orEmpty()
        if (raw.isBlank()) {
          lyricsFlow.value =
            LyricsState.Error(
              trackId = track.id,
              message = if (isEn) "Could not read selected .lrc file" else ".lrc 파일을 읽을 수 없습니다",
              queryTitle = track.title,
              queryArtist = track.artist,
            )
          return@launch
        }
        val state = lyricsRepository.importLocalLrcText(track = track, rawContent = raw)
        lyricsFlow.value = state
        if (state is LyricsState.Loaded) {
          showMessage(
            if (isEn) "Loaded LRC lyrics for ${track.title}" else "${track.title} 가사(LRC) 적용 완료",
          )
        }
      }
  }

  private fun fetchLyricsForTrack(
    track: TrackItem,
    customTitle: String? = null,
    customArtist: String? = null,
    forceRefresh: Boolean = false,
  ) {
    lyricsFetchJob?.cancel()
    val queryTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: track.title
    val queryArtist = customArtist?.trim() ?: track.artist
    lyricsFlow.value =
      LyricsState.Loading(
        trackId = track.id,
        queryTitle = queryTitle,
        queryArtist = queryArtist,
      )
    lyricsFetchJob =
      viewModelScope.launch {
        val result =
          lyricsRepository.fetchLyrics(
            track = track,
            customTitle = customTitle,
            customArtist = customArtist,
            forceRefresh = forceRefresh,
          )
        lyricsFlow.value = result
      }
  }

  /** 앱을 열었을 때 서비스가 이미 재생 중(위젯 등)이면 그 곡·목록을 이어받는다(안 하면 보관함 맨 앞 곡이 뜬다). */
  private fun syncFromController(controller: MediaController) {
    if (controller.mediaItemCount == 0) return
    viewModelScope.launch {
      val tracks =
        kotlinx.coroutines.withTimeoutOrNull(8000) { uiState.first { it.tracks.isNotEmpty() } }?.tracks ?: return@launch
      if (playbackFlow.value.queueEntries.isNotEmpty() || controller.mediaItemCount == 0) return@launch
      val byId = tracks.associateBy { it.id }
      val ordered = (0 until controller.mediaItemCount).mapNotNull { byId[controller.getMediaItemAt(it).mediaId] }
      val curId = controller.currentMediaItem?.mediaId ?: return@launch
      val idx = ordered.indexOfFirst { it.id == curId }
      if (idx < 0) return@launch
      val q = QueueManager.createQueue(ordered, idx)
      playbackFlow.update {
        it.copy(
          currentTrack = ordered[idx],
          queue = ordered,
          queueEntries = q.entries,
          currentQueueIndex = idx,
          isPlaying = controller.isPlaying,
          durationMs = controller.duration.coerceAtLeast(ordered[idx].durationMs),
        )
      }
    }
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
          controller.repeatMode = playbackFlow.value.repeatMode.toMedia3RepeatMode()
          controller.shuffleModeEnabled = playbackFlow.value.shuffleEnabled
          if (pendingPlayRequest == null) syncFromController(controller)
          pendingPlayRequest?.let { (tracks, idx, shuffle) ->
            pendingPlayRequest = null
            playTracks(tracks, idx, shuffle)
          }
          controller.addListener(
            object : Player.Listener {
              override fun onIsPlayingChanged(isPlaying: Boolean) {
                playbackFlow.update { it.copy(isPlaying = isPlaying) }
              }

              override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (playbackFlow.value.shuffleEnabled != shuffleModeEnabled) {
                  applyShuffleState(targetShuffle = shuffleModeEnabled, pushToController = false)
                }
              }

              override fun onRepeatModeChanged(repeatMode: Int) {
                playbackFlow.update { it.copy(repeatMode = repeatMode.toAppRepeatMode()) }
              }

              override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val controllerIdx = controller.currentMediaItemIndex
                val trackId = mediaItem?.mediaId ?: return
                // 위치가 아니라 곡 번호(mediaId)로 찾는다: 위젯·서비스가 목록을 바꿔도 엉뚱한 곡이 안 뜬다
                val entries = playbackFlow.value.queueEntries
                val entryTrack =
                  entries.getOrNull(controllerIdx)?.track?.takeIf { it.id == trackId }
                    ?: entries.firstOrNull { it.track.id == trackId }?.track
                val matched = entryTrack ?: uiState.value.tracks.firstOrNull { it.id == trackId }
                playbackFlow.update { state ->
                  val safeIdx =
                    if (controllerIdx in state.queueEntries.indices) controllerIdx
                    else state.currentQueueIndex
                  state.copy(
                    currentTrack = matched ?: state.currentTrack,
                    currentQueueIndex = safeIdx,
                    durationMs = controller.duration.coerceAtLeast(matched?.durationMs ?: state.durationMs),
                  )
                }
                if (matched != null) {
                  viewModelScope.launch { repository.recordTrackPlayed(matched.id) }
                }
              }
              override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
              ) {
                if (
                  reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                  val targetMs = newPosition.positionMs.coerceAtLeast(0L)
                  pendingSeekHoldUntilMs = 0L
                  playbackFlow.update {
                    it.copy(
                      positionMs = targetMs,
                      bufferedPositionMs = controller.bufferedPosition.coerceAtLeast(0L),
                    )
                  }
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
        val isPlayingNow = controller?.isPlaying == true
        if (controller != null) {
          val dur = controller.duration.coerceAtLeast(0L)
          val buf = controller.bufferedPosition.coerceAtLeast(0L)
          val pos = controller.currentPosition.coerceAtLeast(0L)
          val activeIndex = controller.currentMediaItemIndex
          val nowMs = System.nanoTime() / 1_000_000L
          playbackFlow.update {
            val safeIdx =
              if (activeIndex in it.queueEntries.indices) activeIndex else it.currentQueueIndex
            it.copy(
              isPlaying = isPlayingNow,
              positionMs = if (nowMs < pendingSeekHoldUntilMs) it.positionMs else pos,
              bufferedPositionMs = buf,
              durationMs = if (dur > 0L) dur else (it.currentTrack?.durationMs ?: 0L),
              currentQueueIndex = safeIdx,
            )
          }
        }
        if (playbackFlow.subscriptionCount.value > 1) {
          delay(if (isPlayingNow) 120L else 250L)
        } else {
          // 화면이 꺼졌거나 앱이 뒤에 있음(가사 감시 하나만 남음): 1초에 한 번, 화면이 돌아오면 바로
          withTimeoutOrNull(1000L) { playbackFlow.subscriptionCount.first { it > 1 } }
        }
      }
    }
  }

  fun playTracks(tracks: List<TrackItem>, startIndex: Int = 0, shuffle: Boolean = false) {
    playTracksInternal(tracks = tracks, startIndex = startIndex, shuffle = shuffle, sourcePlaylistId = null)
  }

  fun playPlaylistTracks(
    playlistId: Long,
    tracks: List<TrackItem>,
    startIndex: Int = 0,
    shuffle: Boolean = false,
  ) {
    playTracksInternal(
      tracks = tracks,
      startIndex = startIndex,
      shuffle = shuffle,
      sourcePlaylistId = playlistId,
    )
  }

  private fun playTracksInternal(
    tracks: List<TrackItem>,
    startIndex: Int,
    shuffle: Boolean,
    sourcePlaylistId: Long?,
  ) {
    if (tracks.isEmpty()) return
    activeSourcePlaylistId = sourcePlaylistId
    val baseQueue = QueueManager.createQueue(tracks, startIndex)
    val qState =
      if (shuffle) {
        if (startIndex == 0 && tracks.size > 1) {
          QueueManager.createQueue(baseQueue.entries.shuffled().map { it.track }, 0)
        } else {
          QueueManager.shuffleQueue(baseQueue.entries, baseQueue.currentIndex)
        }
      } else {
        baseQueue
      }
    val ordered = qState.tracks
    val idx = qState.currentIndex
    val target = qState.currentEntry?.track ?: ordered[idx]
    playbackFlow.update {
      it.copy(
        currentTrack = target,
        queue = ordered,
        queueEntries = qState.entries,
        unshuffledQueueEntries = if (shuffle) baseQueue.entries else emptyList(),
        currentQueueIndex = idx,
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
    val mediaItems = ordered.map { it.toMediaItem() }
    controller.shuffleModeEnabled = shuffle
    controller.repeatMode = playbackFlow.value.repeatMode.toMedia3RepeatMode()
    controller.setMediaItems(mediaItems, idx, 0L)
    controller.prepare()
    controller.play()
  }

  private fun TrackItem.toMediaItem(
    gaplessEnabled: Boolean = uiState.value.settings.gaplessEnabled,
  ): MediaItem {
    val base =
      MediaItem.Builder()
        .setMediaId(id)
        .setUri(uriString)
        .setMediaMetadata(
          MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri?.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .build(),
        )
        .build()
    return GaplessPlaybackEngine.applyClippingToMediaItem(
      item = base,
      durationMs = durationMs,
      gaplessEnabled = gaplessEnabled,
    )
  }

  fun moveQueueItem(fromIndex: Int, toIndex: Int) {
    val current = playbackFlow.value
    if (fromIndex !in current.queueEntries.indices || toIndex !in current.queueEntries.indices || fromIndex == toIndex) {
      return
    }
    val updated = QueueManager.moveItem(current.queueEntries, current.currentQueueIndex, fromIndex, toIndex)
    playbackFlow.update {
      it.copy(
        queue = updated.tracks,
        queueEntries = updated.entries,
        currentQueueIndex = updated.currentIndex,
      )
    }
    pendingPlayRequest =
      pendingPlayRequest?.let { Triple(updated.tracks, updated.currentIndex, it.third) }

    mediaController?.let { controller ->
      if (
        controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
          fromIndex in 0 until controller.mediaItemCount &&
          toIndex in 0 until controller.mediaItemCount
      ) {
        controller.moveMediaItem(fromIndex, toIndex)
      }
    }
  }

  fun removeQueueItem(index: Int) {
    val current = playbackFlow.value
    if (index !in current.queueEntries.indices || index == current.currentQueueIndex) {
      return
    }
    val removedEntry = current.queueEntries[index]
    val removedTitle = removedEntry.track.title
    val updated = QueueManager.removeItem(current.queueEntries, current.currentQueueIndex, index)
    playbackFlow.update {
      it.copy(
        queue = updated.tracks,
        queueEntries = updated.entries,
        currentQueueIndex = updated.currentIndex,
        lastRemovedQueueItem = RemovedQueueRecord(entry = removedEntry, originalIndex = index),
      )
    }
    pendingPlayRequest =
      pendingPlayRequest?.let { Triple(updated.tracks, updated.currentIndex, it.third) }

    mediaController?.let { controller ->
      if (
        controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
          index in 0 until controller.mediaItemCount &&
          index != controller.currentMediaItemIndex
      ) {
        controller.removeMediaItem(index)
      }
    }
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (isEn) "Removed \"$removedTitle\" from queue" else "'$removedTitle' 곡을 대기열에서 제거했습니다",
    )
  }

  fun undoRemoveQueueItem() {
    val current = playbackFlow.value
    val record = current.lastRemovedQueueItem ?: return
    val targetIndex = record.originalIndex.coerceIn(0, current.queueEntries.size)
    val updated =
      QueueManager.insertAt(
        entries = current.queueEntries,
        currentIndex = current.currentQueueIndex,
        entry = record.entry,
        targetIndex = targetIndex,
      )
    playbackFlow.update {
      it.copy(
        queue = updated.tracks,
        queueEntries = updated.entries,
        currentQueueIndex = updated.currentIndex,
        lastRemovedQueueItem = null,
      )
    }
    pendingPlayRequest =
      pendingPlayRequest?.let { Triple(updated.tracks, updated.currentIndex, it.third) }

    mediaController?.let { controller ->
      if (controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
        val safeInsert = targetIndex.coerceIn(0, controller.mediaItemCount)
        controller.addMediaItem(safeInsert, record.entry.track.toMediaItem())
      }
    }
  }

  fun dismissRemovedQueueBanner() {
    playbackFlow.update { it.copy(lastRemovedQueueItem = null) }
  }

  fun clearUpcomingQueue() {
    val current = playbackFlow.value
    val upcomingCount = current.upcomingEntries.size
    if (upcomingCount == 0) return
    val curIdx = current.currentQueueIndex
    val updated = QueueManager.clearUpcoming(current.queueEntries, curIdx)
    playbackFlow.update {
      it.copy(
        queue = updated.tracks,
        queueEntries = updated.entries,
        currentQueueIndex = updated.currentIndex,
      )
    }
    pendingPlayRequest =
      pendingPlayRequest?.let { Triple(updated.tracks, updated.currentIndex, it.third) }

    mediaController?.let { controller ->
      val removeStart = curIdx + 1
      if (
        controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
          removeStart in 1 until controller.mediaItemCount
      ) {
        controller.removeMediaItems(removeStart, controller.mediaItemCount)
      }
    }
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (isEn) "Cleared $upcomingCount upcoming songs" else "예정된 ${upcomingCount}곡을 비웠습니다",
    )
  }

  fun playQueueIndex(index: Int) {
    val current = playbackFlow.value
    val targetEntry = current.queueEntries.getOrNull(index) ?: return
    val controller = mediaController
    if (controller == null || controller.mediaItemCount == 0) {
      playExistingQueueAt(index)
      return
    }
    if (index in 0 until controller.mediaItemCount) {
      playbackFlow.update {
        it.copy(
          currentTrack = targetEntry.track,
          currentQueueIndex = index,
          positionMs = 0L,
          durationMs = targetEntry.track.durationMs,
          isPlaying = true,
        )
      }
      controller.seekToDefaultPosition(index)
      controller.play()
      viewModelScope.launch { repository.recordTrackPlayed(targetEntry.track.id) }
    }
  }

  private fun playExistingQueueAt(index: Int) {
    val current = playbackFlow.value
    val targetEntry = current.queueEntries.getOrNull(index) ?: return
    playbackFlow.update {
      it.copy(
        currentTrack = targetEntry.track,
        currentQueueIndex = index,
        positionMs = 0L,
        durationMs = targetEntry.track.durationMs,
        isPlaying = true,
      )
    }
    viewModelScope.launch { repository.recordTrackPlayed(targetEntry.track.id) }
    val controller = mediaController
    if (controller == null) {
      pendingPlayRequest = Triple(current.queue, index, current.shuffleEnabled)
      return
    }
    controller.shuffleModeEnabled = current.shuffleEnabled
    controller.repeatMode = current.repeatMode.toMedia3RepeatMode()
    controller.setMediaItems(current.queue.map { it.toMediaItem() }, index, 0L)
    controller.prepare()
    controller.play()
  }

  fun playNext(track: TrackItem) {
    val current = playbackFlow.value
    if (current.queueEntries.isEmpty()) {
      playTracks(listOf(track), 0, false)
      return
    }
    val insertAt = (current.currentQueueIndex + 1).coerceIn(0, current.queueEntries.size)
    val updated = QueueManager.insertPlayNext(current.queueEntries, current.currentQueueIndex, track)
    playbackFlow.update {
      it.copy(
        queue = updated.tracks,
        queueEntries = updated.entries,
        currentQueueIndex = updated.currentIndex,
      )
    }
    mediaController?.let { controller ->
      if (controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
        val safeInsert = insertAt.coerceIn(0, controller.mediaItemCount)
        controller.addMediaItem(safeInsert, track.toMediaItem())
      }
    }
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (isEn) "Playing next: ${track.title}" else "다음 곡으로 예약됨: ${track.title}",
    )
  }

  fun addToQueue(track: TrackItem) {
    val current = playbackFlow.value
    if (current.queueEntries.isEmpty()) {
      playTracks(listOf(track), 0, false)
      return
    }
    val updated = QueueManager.appendToEnd(current.queueEntries, current.currentQueueIndex, track)
    playbackFlow.update {
      it.copy(
        queue = updated.tracks,
        queueEntries = updated.entries,
        currentQueueIndex = updated.currentIndex,
      )
    }
    mediaController?.let { controller ->
      if (controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
        controller.addMediaItem(track.toMediaItem())
      }
    }
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (isEn) "Added to queue: ${track.title}" else "재생 대기열에 추가됨: ${track.title}",
    )
  }

  /** 재생이 끝난 뒤 다시 누르면 애청곡 재생목록으로 이어 간다(방금 곡이 그 안에 있으면 다음 곡부터). */
  private fun playBelovedAfterEnd(last: TrackItem?): Boolean {
    val state = uiState.value
    val pl = state.playlists.firstOrNull { it.name == MusicRepository.SYSTEM_FOLDER_BELOVED } ?: return false
    val byId = state.tracks.associateBy { it.id }
    val tracks = pl.trackIds.mapNotNull { byId[it] }
    if (tracks.isEmpty()) return false
    val at = last?.let { l -> tracks.indexOfFirst { it.id == l.id } } ?: -1
    playPlaylistTracks(pl.id, tracks, (at + 1) % tracks.size, state.playback.shuffleEnabled)
    return true
  }

  fun togglePlayPause() {
    val controller = mediaController
    val state = uiState.value
    val current = state.playback.currentTrack
    val list = state.tracks
    if (controller == null) {
      if (list.isNotEmpty()) {
        val idx = current?.let { c -> list.indexOfFirst { it.id == c.id } }?.coerceAtLeast(0) ?: 0
        pendingPlayRequest = Triple(list, idx, state.playback.shuffleEnabled)
      } else {
        showEmptyLibraryPlaybackHint()
      }
      return
    }
    if (controller.mediaItemCount == 0) {
      if (current != null) {
        val queueOrLibrary = list.ifEmpty { listOf(current) }
        val idx = queueOrLibrary.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
        playTracks(queueOrLibrary, idx, state.playback.shuffleEnabled)
      } else if (list.isNotEmpty()) {
        playTracks(list, 0, state.playback.shuffleEnabled)
      } else {
        showEmptyLibraryPlaybackHint()
      }
      return
    }
    if (controller.playbackState == Player.STATE_ENDED && playBelovedAfterEnd(current)) return
    when (GainRampTelemetry.status.value.phase) {
      GainRampPhase.RAMPING_DOWN -> controller.play()
      GainRampPhase.RAMPING_UP -> controller.pause()
      GainRampPhase.IDLE -> if (controller.isPlaying) controller.pause() else controller.play()
    }
  }

  fun skipNext() {
    val state = uiState.value
    val activeList = state.playback.queue.ifEmpty { state.tracks }
    val controller = mediaController
    if (controller == null) {
      if (state.playback.queueEntries.isNotEmpty()) {
        val nextIdx = (state.playback.currentQueueIndex + 1) % state.playback.queueEntries.size
        playExistingQueueAt(nextIdx)
      } else if (activeList.isNotEmpty()) {
        val idx = activeList.indexOfFirst { it.id == state.playback.currentTrack?.id }.coerceAtLeast(0)
        playTracks(activeList, (idx + 1) % activeList.size, state.playback.shuffleEnabled)
      } else {
        showEmptyLibraryPlaybackHint()
      }
      return
    }
    if (controller.hasNextMediaItem()) {
      controller.seekToNextMediaItem()
    } else if (controller.mediaItemCount > 0) {
      controller.seekToDefaultPosition(0)
      controller.play()
    } else if (state.playback.queueEntries.isNotEmpty()) {
      playExistingQueueAt(0)
    } else if (activeList.isNotEmpty()) {
      playTracks(activeList, 0, state.playback.shuffleEnabled)
    } else {
      showEmptyLibraryPlaybackHint()
    }
  }

  fun skipNextFromShake() {
    val state = uiState.value
    if (!state.settings.shakeToSkipEnabled) return
    val activeList = state.playback.queue.ifEmpty { state.tracks }
    if (activeList.isEmpty()) return
    skipNext()
    val isEn = state.settings.language == LanguageMode.EN
    showMessage(if (isEn) "Shaken · Skipped to next track" else "흔들기 감지 · 다음 곡으로 이동")
  }

  fun skipPrevious() {
    val state = uiState.value
    val activeList = state.playback.queue.ifEmpty { state.tracks }
    val controller = mediaController
    if (controller == null) {
      if (state.playback.queueEntries.isNotEmpty()) {
        val idx = state.playback.currentQueueIndex.coerceIn(0, state.playback.queueEntries.lastIndex)
        val prevIdx = if (idx - 1 < 0) state.playback.queueEntries.lastIndex else idx - 1
        playExistingQueueAt(prevIdx)
      } else if (activeList.isNotEmpty()) {
        val idx = activeList.indexOfFirst { it.id == state.playback.currentTrack?.id }.coerceAtLeast(0)
        val prevIdx = if (idx - 1 < 0) activeList.lastIndex else idx - 1
        playTracks(activeList, prevIdx, state.playback.shuffleEnabled)
      } else {
        showEmptyLibraryPlaybackHint()
      }
      return
    }
    if (controller.currentPosition > 3500L) {
      controller.seekTo(0L)
    } else if (controller.hasPreviousMediaItem()) {
      controller.seekToPreviousMediaItem()
    } else if (controller.mediaItemCount > 0) {
      controller.seekToDefaultPosition(controller.mediaItemCount - 1)
      controller.play()
    } else if (state.playback.queueEntries.isNotEmpty()) {
      playExistingQueueAt(state.playback.queueEntries.lastIndex)
    } else if (activeList.isNotEmpty()) {
      val idx = activeList.indexOfFirst { it.id == state.playback.currentTrack?.id }.coerceAtLeast(0)
      val prevIdx = if (idx - 1 < 0) activeList.lastIndex else idx - 1
      playTracks(activeList, prevIdx, state.playback.shuffleEnabled)
    } else {
      showEmptyLibraryPlaybackHint()
    }
  }

  private fun showEmptyLibraryPlaybackHint() {
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (isEn) "Scan a music folder or pick audio files first"
      else "먼저 음악 폴더를 스캔하거나 오디오 파일을 추가하세요",
    )
  }

  fun seekTo(positionMs: Long) {
    val dur = playbackFlow.value.durationMs
    if (playbackFlow.value.currentTrack == null && dur <= 0L) return
    val clamped = positionMs.coerceAtLeast(0L)
    val bounded = if (dur > 0L) clamped.coerceAtMost(dur) else clamped
    pendingSeekHoldUntilMs = System.nanoTime() / 1_000_000L + 350L
    mediaController?.seekTo(bounded)
    playbackFlow.update { it.copy(positionMs = bounded) }
  }

  fun toggleShuffle() {
    val next = !playbackFlow.value.shuffleEnabled
    applyShuffleState(targetShuffle = next, pushToController = true)
  }

  private fun applyShuffleState(targetShuffle: Boolean, pushToController: Boolean) {
    val current = playbackFlow.value
    val updatedState: QueueState
    val nextUnshuffled: List<QueueEntry>

    if (targetShuffle) {
      nextUnshuffled = current.unshuffledQueueEntries.ifEmpty { current.queueEntries }
      updatedState = QueueManager.shuffleQueue(current.queueEntries, current.currentQueueIndex)
    } else {
      updatedState =
        QueueManager.restoreUnshuffledQueue(
          currentEntries = current.queueEntries,
          currentIndex = current.currentQueueIndex,
          originalOrder = current.unshuffledQueueEntries,
        )
      nextUnshuffled = emptyList()
    }

    playbackFlow.update {
      it.copy(
        shuffleEnabled = targetShuffle,
        queue = updatedState.tracks,
        queueEntries = updatedState.entries,
        unshuffledQueueEntries = nextUnshuffled,
        currentQueueIndex = updatedState.currentIndex,
        currentTrack = updatedState.currentEntry?.track ?: it.currentTrack,
      )
    }
    pendingPlayRequest =
      pendingPlayRequest?.let { Triple(updatedState.tracks, updatedState.currentIndex, targetShuffle) }

    mediaController?.let { controller ->
      if (pushToController && controller.isCommandAvailable(Player.COMMAND_SET_SHUFFLE_MODE)) {
        controller.shuffleModeEnabled = targetShuffle
      }
      if (
        controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
          updatedState.entries.isNotEmpty()
      ) {
        val count = controller.mediaItemCount
        val curCtrlIdx = controller.currentMediaItemIndex
        if (count > 0 && curCtrlIdx in 0 until count) {
          if (curCtrlIdx + 1 < count) {
            controller.removeMediaItems(curCtrlIdx + 1, count)
          }
          if (curCtrlIdx > 0) {
            controller.removeMediaItems(0, curCtrlIdx)
          }
          val beforeItems =
            updatedState.entries.subList(0, updatedState.currentIndex).map { it.track.toMediaItem() }
          val afterItems =
            updatedState.entries
              .subList(updatedState.currentIndex + 1, updatedState.entries.size)
              .map { it.track.toMediaItem() }
          if (beforeItems.isNotEmpty()) {
            controller.addMediaItems(0, beforeItems)
          }
          if (afterItems.isNotEmpty()) {
            controller.addMediaItems(afterItems)
          }
        }
      }
    }
  }

  fun cycleRepeatMode() {
    val next =
      when (playbackFlow.value.repeatMode) {
        RepeatMode.OFF -> RepeatMode.ALL
        RepeatMode.ALL -> RepeatMode.ONE
        RepeatMode.ONE -> RepeatMode.OFF
      }
    playbackFlow.update { it.copy(repeatMode = next) }
    mediaController?.let { controller ->
      if (controller.isCommandAvailable(Player.COMMAND_SET_REPEAT_MODE)) {
        controller.repeatMode = next.toMedia3RepeatMode()
      }
    }
  }

  private fun RepeatMode.toMedia3RepeatMode(): Int =
    when (this) {
      RepeatMode.OFF -> Player.REPEAT_MODE_OFF
      RepeatMode.ALL -> Player.REPEAT_MODE_ALL
      RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

  private fun Int.toAppRepeatMode(): RepeatMode =
    when (this) {
      Player.REPEAT_MODE_ONE -> RepeatMode.ONE
      Player.REPEAT_MODE_ALL -> RepeatMode.ALL
      else -> RepeatMode.OFF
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

  fun setSortOrder(order: SortOrder) {
    val currentOrder = uiState.value.sortOrder
    val currentAsc = uiState.value.sortAscending
    val nextAsc = if (order == currentOrder) !currentAsc else order.defaultAscending
    viewModelScope.launch {
      settingsStore.setLibrarySort(order, nextAsc)
    }
  }

  fun toggleSortDirection() {
    val currentOrder = uiState.value.sortOrder
    val nextAsc = !uiState.value.sortAscending
    viewModelScope.launch {
      settingsStore.setLibrarySort(currentOrder, nextAsc)
    }
  }
  fun toggleSearchVisibility() =
    navFilterFlow.update {
      val next = !it.isSearchVisible
      it.copy(
        isSearchVisible = next,
        searchQuery = if (!next) "" else it.searchQuery,
        searchFilterScope = if (!next) SearchFilterScope.ALL else it.searchFilterScope,
      )
    }

  fun updateSearchQuery(q: String) = navFilterFlow.update { it.copy(searchQuery = q) }

  fun setSearchFilterScope(scope: SearchFilterScope) =
    navFilterFlow.update { it.copy(searchFilterScope = scope) }

  fun toggleMultiSelectMode() =
    navFilterFlow.update { it.copy(isMultiSelectMode = !it.isMultiSelectMode, selectedTrackIds = emptySet()) }

  fun enterMultiSelectMode(initialTrackId: String? = null) =
    navFilterFlow.update {
      val nextIds =
        if (initialTrackId != null) it.selectedTrackIds + initialTrackId
        else it.selectedTrackIds
      it.copy(isMultiSelectMode = true, selectedTrackIds = nextIds)
    }

  fun exitMultiSelectMode() =
    navFilterFlow.update { it.copy(isMultiSelectMode = false, selectedTrackIds = emptySet()) }

  fun toggleTrackSelection(trackId: String) =
    navFilterFlow.update { state ->
      val next = state.selectedTrackIds.toMutableSet()
      if (!next.add(trackId)) next.remove(trackId)
      state.copy(selectedTrackIds = next)
    }

  fun deselectTrack(trackId: String) =
    navFilterFlow.update { state ->
      state.copy(selectedTrackIds = state.selectedTrackIds - trackId)
    }

  fun selectAllTracks(trackIds: List<String>) =
    navFilterFlow.update { state ->
      state.copy(isMultiSelectMode = true, selectedTrackIds = trackIds.toSet())
    }

  fun clearTrackSelection() =
    navFilterFlow.update { state ->
      state.copy(selectedTrackIds = emptySet())
    }

  fun deleteSelectedLibraryTracks() {
    val selected = navFilterFlow.value.selectedTrackIds.toList()
    if (selected.isEmpty()) return
    val deletedSet = selected.toSet()
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      repository.deleteLibraryTracks(selected)
      reconcilePlaybackAfterTrackDeletion(deletedSet)
      navFilterFlow.update { it.copy(selectedTrackIds = emptySet(), isMultiSelectMode = false) }
      showMessage(
        if (isEn) "Deleted ${selected.size} track(s)" else "${selected.size}곡을 삭제했습니다",
      )
    }
  }

  /** 저장공간에서 지우기에 시스템 확인 창이 필요할 때 화면이 띄울 요청(확인되면 곡 id 들을 보관함에서 뺀다) */
  data class DeleteConfirm(val sender: android.content.IntentSender, val ids: List<String>)
  val deleteConfirm = kotlinx.coroutines.flow.MutableStateFlow<DeleteConfirm?>(null)

  /** 음악 파일을 휴대폰 저장공간에서 지운다(보관함·모든 재생목록에서도 빠짐). */
  fun deleteTrackFiles(trackIds: List<String>) {
    val ids = trackIds.distinct()
    if (ids.isEmpty()) return
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      val r = repository.deleteTrackFiles(ids)
      if (r.deleted.isNotEmpty()) {
        reconcilePlaybackAfterTrackDeletion(r.deleted.toSet())
        navFilterFlow.update { it.copy(selectedTrackIds = it.selectedTrackIds - r.deleted.toSet()) }
      }
      if (r.needConfirm.isNotEmpty() && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        runCatching {
          val pi = android.provider.MediaStore.createDeleteRequest(getApplication<Application>().contentResolver, r.needConfirm.map { it.second })
          deleteConfirm.value = DeleteConfirm(pi.intentSender, r.needConfirm.map { it.first })
        }
      }
      if (r.deleted.isNotEmpty() || r.failed > 0) {
        showMessage(
          if (isEn) "Deleted ${r.deleted.size} file(s)" + (if (r.failed > 0) ", ${r.failed} failed" else "")
          else "${r.deleted.size}곡 파일을 저장공간에서 지웠습니다" + (if (r.failed > 0) " · 못 지운 파일 ${r.failed}곡" else ""),
        )
      }
    }
  }

  /** 시스템 삭제 확인 창의 결과 */
  fun onDeleteConfirmed(ok: Boolean) {
    val d = deleteConfirm.value ?: return
    deleteConfirm.value = null
    if (ok) deleteLibraryTracks(d.ids)
  }

  fun deleteLibraryTracks(trackIds: List<String>) {
    val distinctIds = trackIds.distinct()
    if (distinctIds.isEmpty()) return
    val deletedSet = distinctIds.toSet()
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      repository.deleteLibraryTracks(distinctIds)
      reconcilePlaybackAfterTrackDeletion(deletedSet)
      navFilterFlow.update { state ->
        state.copy(selectedTrackIds = state.selectedTrackIds - deletedSet)
      }
      showMessage(
        if (isEn) "Deleted ${distinctIds.size} track(s)" else "${distinctIds.size}곡을 삭제했습니다",
      )
    }
  }

  private fun reconcilePlaybackAfterTrackDeletion(deletedIds: Set<String>) {
    val current = playbackFlow.value
    if (current.queueEntries.none { it.track.id in deletedIds } &&
      current.currentTrack?.id !in deletedIds
    ) {
      return
    }
    val remainingUnshuffled =
      QueueManager.removeTracksByIds(current.unshuffledQueueEntries, 0, deletedIds)
    val remainingQueue =
      QueueManager.removeTracksByIds(
        entries = current.queueEntries,
        currentIndex = current.currentQueueIndex,
        deletedIds = deletedIds,
      )
    val wasCurrentDeleted = current.currentTrack?.id in deletedIds
    val nextTrack = remainingQueue.currentEntry?.track
    playbackFlow.update {
      it.copy(
        currentTrack = nextTrack,
        queue = remainingQueue.tracks,
        queueEntries = remainingQueue.entries,
        unshuffledQueueEntries = remainingUnshuffled.entries,
        currentQueueIndex = remainingQueue.currentIndex,
        isPlaying = if (remainingQueue.entries.isEmpty()) false else it.isPlaying,
        positionMs = if (wasCurrentDeleted) 0L else it.positionMs,
        durationMs = nextTrack?.durationMs ?: 0L,
      )
    }
    mediaController?.let { controller ->
      if (remainingQueue.entries.isEmpty()) {
        controller.stop()
        controller.clearMediaItems()
      } else if (wasCurrentDeleted) {
        val wasPlaying = controller.isPlaying
        controller.setMediaItems(remainingQueue.tracks.map { it.toMediaItem() }, remainingQueue.currentIndex, 0L)
        controller.prepare()
        if (wasPlaying) controller.play()
      } else if (controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) {
        for (i in (controller.mediaItemCount - 1) downTo 0) {
          val id = controller.getMediaItemAt(i).mediaId
          if (id in deletedIds) {
            controller.removeMediaItem(i)
          }
        }
      }
    }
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
    val pl = uiState.value.playlists.firstOrNull { it.id == playlistId }
    val already = pl?.trackIds?.contains(trackId) == true
    val name = pl?.name ?: ""
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      // 순서 바꾸기가 아직 저장 전이면 그 순서가 새 곡을 밀어내지 않게 화면 순서를 DB 기준으로 되돌린다
      optimisticPlaylistOrderFlow.update { it - playlistId }
      val added = repository.addTracksToPlaylist(playlistId, listOf(trackId))
      showMessage(
        when {
          added > 0 -> if (isEn) "Added to $name" else "'$name'에 추가했습니다"
          already -> if (isEn) "Already in $name, moved to top" else "이미 '$name'에 있는 곡이라 맨 위로 올렸습니다"
          else -> if (isEn) "Same song is already in $name" else "같은 곡(다른 파일)이 이미 '$name'에 있습니다"
        },
      )
    }
  }

  fun addTracksToPlaylist(playlistId: Long, trackIds: List<String>) {
    if (trackIds.isEmpty()) return
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      optimisticPlaylistOrderFlow.update { it - playlistId }
      val added = repository.addTracksToPlaylist(playlistId, trackIds)
      val folderName = uiState.value.playlists.firstOrNull { it.id == playlistId }?.name ?: ""
      showMessage(
        if (isEn) "Added $added track(s) to $folderName"
        else "'$folderName' 폴더에 ${added}곡을 추가했습니다",
      )
    }
  }

  /** 곡을 다른 재생목록으로 옮긴다: 대상에 넣고(중복은 건너뜀) 이 목록에서 뺀다. */
  fun moveTracksToPlaylist(fromPlaylistId: Long, toPlaylistId: Long, trackIds: List<String>) {
    if (trackIds.isEmpty() || fromPlaylistId == toPlaylistId) return
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      repository.addTracksToPlaylist(toPlaylistId, trackIds)
      repository.removeTracksFromPlaylist(fromPlaylistId, trackIds)
      optimisticPlaylistOrderFlow.update { map ->
        val existing = map[fromPlaylistId] ?: return@update map
        map + (fromPlaylistId to existing.filterNot { it in trackIds })
      }
      val name = uiState.value.playlists.firstOrNull { it.id == toPlaylistId }?.name ?: ""
      showMessage(if (isEn) "Moved ${trackIds.size} track(s) to $name" else "'$name'(으)로 ${trackIds.size}곡을 옮겼습니다")
    }
  }

  // 가장 최근에 목록에서 뺀 곡과 빼기 전 순서(되돌리기용)
  private var lastPlaylistRemoval: Triple<Long, List<String>, List<String>>? = null
  private var lastPlaylistRemovalJob: Job? = null

  /** [quiet] 이면 알림 글을 띄우지 않는다(화면이 '되돌리기' 줄을 직접 보여 줄 때). */
  fun removeTracksFromPlaylist(playlistId: Long, trackIds: List<String>, quiet: Boolean = false) {
    if (trackIds.isEmpty()) return
    val isEn = uiState.value.settings.language == LanguageMode.EN
    val before =
      optimisticPlaylistOrderFlow.value[playlistId]
        ?: uiState.value.playlists.firstOrNull { it.id == playlistId }?.trackIds
        ?: emptyList()
    lastPlaylistRemoval = Triple(playlistId, trackIds.distinct(), before)
    lastPlaylistRemovalJob = viewModelScope.launch {
      repository.removeTracksFromPlaylist(playlistId, trackIds)
      optimisticPlaylistOrderFlow.update { map ->
        val existing = map[playlistId] ?: return@update map
        map + (playlistId to existing.filterNot { it in trackIds })
      }
      if (!quiet) {
        showMessage(
          if (isEn) "Removed ${trackIds.size} track(s) from folder"
          else "폴더에서 ${trackIds.size}곡을 삭제했습니다",
        )
      }
    }
  }

  /** 방금 목록에서 뺀 곡을 다시 넣고, 빼기 전 자리(순서)로 되돌린다. */
  fun restoreRemovedPlaylistTracks(playlistId: Long, trackIds: List<String>) {
    if (trackIds.isEmpty()) return
    val snapshot = lastPlaylistRemoval?.takeIf { it.first == playlistId }
    val removalJob = lastPlaylistRemovalJob
    viewModelScope.launch {
      removalJob?.join()
      playlistReorderPersistJob?.join()
      optimisticPlaylistOrderFlow.update { it - playlistId }
      repository.addTracksToPlaylist(playlistId, trackIds)
      val order = snapshot?.third.orEmpty()
      if (order.isNotEmpty()) {
        val now = repository.playlistTrackIdsSnapshot(playlistId)
        repository.reorderPlaylistTracks(playlistId, QueueManager.restoredPlaylistOrder(order, now))
      }
      lastPlaylistRemoval = null
    }
  }

  fun movePlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
    val playlist = uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
    val newIds = QueueManager.moveTrackId(playlist.trackIds, fromIndex, toIndex)
    if (newIds == playlist.trackIds) return
    applyPlaylistOrder(playlistId, newIds, listOf(fromIndex to toIndex))
  }

  /** 화면에 보이는 순서(곡 id 목록)로 재생목록을 저장한다. 화면 번호와 저장 번호가 달라도(없어진 곡 등) 어긋나지 않는다. */
  fun movePlaylistTrackById(playlistId: Long, trackId: String, orderedIds: List<String>) {
    val playlist = uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
    val cur = playlist.trackIds
    val newIds = orderedIds.distinct().filter { it in cur } + cur.filter { it !in orderedIds }
    if (newIds == cur) return
    val from = cur.indexOf(trackId)
    val to = newIds.indexOf(trackId)
    applyPlaylistOrder(playlistId, newIds, if (from >= 0 && to >= 0 && from != to) listOf(from to to) else emptyList())
  }

  /** 선택한 곡들을 한 칸 위(up) 또는 아래로 옮긴다. 맨 끝에 닿은 곡은 그대로 둔다. */
  fun movePlaylistTracksStep(playlistId: Long, selectedIds: Set<String>, up: Boolean) {
    val playlist = uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
    val ids = (optimisticPlaylistOrderFlow.value[playlistId] ?: playlist.trackIds).toMutableList()
    val swaps = mutableListOf<Pair<Int, Int>>()
    val order = if (up) ids.indices else ids.indices.reversed()
    for (i in order) {
      val j = if (up) i - 1 else i + 1
      if (ids[i] in selectedIds && j in ids.indices && ids[j] !in selectedIds) {
        java.util.Collections.swap(ids, i, j)
        swaps += i to j
      }
    }
    if (swaps.isNotEmpty()) applyPlaylistOrder(playlistId, ids, swaps)
  }

  /** 선택한 곡들을 맨 위(top) 또는 맨 아래로. 선택한 곡끼리 순서는 그대로. */
  fun movePlaylistTracksToEdge(playlistId: Long, selectedIds: Set<String>, top: Boolean) {
    val playlist = uiState.value.playlists.firstOrNull { it.id == playlistId } ?: return
    val ids = optimisticPlaylistOrderFlow.value[playlistId] ?: playlist.trackIds
    val (picked, rest) = ids.partition { it in selectedIds }
    val target = if (top) picked + rest else rest + picked
    if (target == ids) return
    // 재생 대기열에도 같은 순서를 주려면 한 칸씩 옮기는 목록이 필요하다
    val cur = ids.toMutableList()
    val moves = mutableListOf<Pair<Int, Int>>()
    for (i in target.indices) {
      if (cur[i] != target[i]) {
        val j = cur.indexOf(target[i])
        cur.add(i, cur.removeAt(j))
        moves += j to i
      }
    }
    applyPlaylistOrder(playlistId, target, moves)
    showMessage(selectedIds.size.toString() + "곡을 " + (if (top) "맨 위로" else "맨 아래로") + " 옮겼습니다")
  }

  private var autoTagJob: Job? = null

  /** 태그 자동 수정·원본 커버. 검색 간격은 AutoTag 가 서버별로 지킨다(Deezer 0.11초, iTunes 3초). */
  fun autoTagTracks(trackIds: List<String>, replaceCover: Boolean) {
    if (trackIds.isEmpty()) return
    if (autoTagJob?.isActive == true) {
      showMessage("이미 태그 자동 수정이 돌고 있습니다")
      return
    }
    autoTagJob =
      viewModelScope.launch {
        var fixed = 0
        var notFound = 0
        var failed = 0
        trackIds.forEachIndexed { i, id ->
          when (repository.autoTagTrack(id, replaceCover)) {
            1 -> fixed++
            2 -> notFound++
            3 -> failed++
          }
          if (i % 5 == 0 || i == trackIds.lastIndex) {
            showMessage("태그 자동 수정 " + (i + 1) + "/" + trackIds.size + " · 고친 곡 " + fixed)
          }
        }
        showMessage("태그 자동 수정 끝 · 고친 곡 " + fixed + (if (notFound > 0) " · 못 찾음 $notFound" else "") + (if (failed > 0) " · 실패 $failed" else ""))
      }
  }

  fun stopAutoTag() {
    autoTagJob?.cancel()
    showMessage("태그 자동 수정을 멈췄습니다")
  }

  private fun applyPlaylistOrder(playlistId: Long, newIds: List<String>, moves: List<Pair<Int, Int>>) {
    optimisticPlaylistOrderFlow.update { it + (playlistId to newIds) }

    // Keep live playback order synchronized if this folder is actively playing (unshuffled)
    if (activeSourcePlaylistId == playlistId && !playbackFlow.value.shuffleEnabled) {
      val current = playbackFlow.value
      val synced =
        QueueManager.reorderQueueEntriesToMatchIds(
          entries = current.queueEntries,
          currentIndex = current.currentQueueIndex,
          orderedTrackIds = newIds,
        )
      playbackFlow.update {
        it.copy(
          queue = synced.tracks,
          queueEntries = synced.entries,
          currentQueueIndex = synced.currentIndex,
        )
      }
      mediaController?.let { controller ->
        if (
          controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
            controller.mediaItemCount == current.queueEntries.size &&
            moves.all { (f, t) -> f in 0 until controller.mediaItemCount && t in 0 until controller.mediaItemCount }
        ) {
          moves.forEach { (f, t) -> controller.moveMediaItem(f, t) }
        }
      }
    }

    playlistReorderPersistJob?.cancel()
    playlistReorderPersistJob =
      viewModelScope.launch {
        delay(120L)
        repository.reorderPlaylistTracks(playlistId, newIds)
        optimisticPlaylistOrderFlow.update { map ->
          if (map[playlistId] == newIds) map - playlistId else map
        }
      }
  }

  fun deletePlaylist(playlistId: Long) {
    viewModelScope.launch { repository.deletePlaylist(playlistId) }
  }

  fun createSmartPlaylist(
    title: String,
    ruleType: SmartPlaylistRuleType,
    filterValue: String? = null,
    minPlayCount: Int = 0,
    maxTracks: Int = 25,
  ) {
    viewModelScope.launch {
      repository.createSmartPlaylist(
        title = title,
        ruleType = ruleType,
        filterValue = filterValue,
        minPlayCount = minPlayCount,
        maxTracks = maxTracks,
      )
      val isEn = uiState.value.settings.language == LanguageMode.EN
      showMessage(
        if (isEn) "Smart playlist rule saved to Room" else "스마트 재생목록 규칙이 Room에 저장되었습니다",
      )
    }
  }

  fun autoGenerateSmartPlaylists() {
    viewModelScope.launch {
      val created = repository.autoGenerateSmartPlaylistsFromLibrary()
      val isEn = uiState.value.settings.language == LanguageMode.EN
      showMessage(
        if (created > 0) {
          if (isEn) "Auto-generated $created smart playlists" else "스마트 재생목록 ${created}개 자동 생성 완료"
        } else {
          if (isEn) "Smart playlists are already up to date" else "이미 모든 추천 스마트 재생목록이 생성되어 있습니다"
        },
      )
    }
  }

  fun deleteSmartPlaylist(id: String) {
    viewModelScope.launch {
      repository.deleteSmartPlaylist(id)
      val isEn = uiState.value.settings.language == LanguageMode.EN
      showMessage(if (isEn) "Smart playlist removed" else "스마트 재생목록을 삭제했습니다")
    }
  }

  fun importAudioFiles(uris: List<Uri>, targetPlaylistId: Long? = null) {
    if (uris.isEmpty()) return
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isScanning = true) }
      if (targetPlaylistId != null) {
        val added = repository.importAudioUrisToPlaylist(uris, targetPlaylistId)
        loadingFlagsFlow.update { it.copy(isScanning = false) }
        val folderName = uiState.value.playlists.firstOrNull { it.id == targetPlaylistId }?.name ?: ""
        showMessage(
          if (isEn) "Added $added audio file(s) to $folderName"
          else "'$folderName' 폴더에 ${added}곡을 추가했습니다",
        )
      } else {
        val added = repository.importAudioUris(uris)
        loadingFlagsFlow.update { it.copy(isScanning = false) }
        showMessage(
          if (isEn) "Added $added track(s) to library"
          else "${added}곡을 라이브러리에 추가했습니다",
        )
      }
    }
  }

  fun importFolderToPlaylist(treeUri: Uri, playlistId: Long) {
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isScanning = true) }
      val added = repository.importTreeToPlaylist(treeUri, playlistId)
      checkStorageAccess()
      loadingFlagsFlow.update { it.copy(isScanning = false) }
      val name = uiState.value.playlists.firstOrNull { it.id == playlistId }?.name ?: ""
      showMessage(if (isEn) "Added $added track(s) from folder to $name" else "폴더에서 ${added}곡을 '$name'에 추가했습니다")
    }
  }

  fun scanVaultFolder(treeUri: Uri) {
    viewModelScope.launch {
      loadingFlagsFlow.update { it.copy(isScanning = true) }
      val added = repository.scanVaultTree(treeUri)
      checkStorageAccess()
      loadingFlagsFlow.update { it.copy(isScanning = false) }
      showMessage("폴더에서 ${added}곡을 스캔했습니다")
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

  fun selectEqPreset(preset: EqPresetModel) {
    val s = uiState.value.settings
    commitLiveAndPersistEq(
      LiveAudioFxParams(
        eqEnabled = true,
        activeEqPresetId = preset.id,
        is10BandMode = if (preset.isUserCustom) preset.is10BandPreferred else s.is10BandMode,
        bands10 = preset.bands10,
        bassBoost = preset.bassBoost,
        virtualizer = preset.virtualizer,
        reverbIndex = preset.reverbIndex,
      ),
    )
  }

  fun saveCurrentAsEqPreset(name: String, overwriteId: String? = null) {
    val s = uiState.value.settings
    val isEn = s.language == LanguageMode.EN
    viewModelScope.launch {
      val saved =
        repository.saveUserEqPreset(
          name = name,
          bands10 = s.customBands10,
          bassBoost = s.bassBoost,
          virtualizer = s.virtualizer,
          reverbIndex = s.reverbIndex,
          is10BandMode = s.is10BandMode,
          existingId = overwriteId,
        )
      commitLiveAndPersistEq(
        LiveAudioFxParams(
          eqEnabled = true,
          activeEqPresetId = saved.id,
          is10BandMode = saved.is10BandPreferred,
          bands10 = saved.bands10,
          bassBoost = saved.bassBoost,
          virtualizer = saved.virtualizer,
          reverbIndex = saved.reverbIndex,
        ),
      )
      showMessage(
        if (overwriteId != null) {
          if (isEn) "Updated profile '${saved.nameEn}'" else "'${saved.nameKo}' 프로필이 업데이트되었습니다"
        } else {
          if (isEn) "Saved EQ profile '${saved.nameEn}'" else "'${saved.nameKo}' EQ 프로필이 저장되었습니다"
        },
      )
    }
  }

  fun duplicatePresetToUserProfile(source: EqPresetModel, name: String) {
    val s = uiState.value.settings
    val isEn = s.language == LanguageMode.EN
    viewModelScope.launch {
      val saved =
        repository.saveUserEqPreset(
          name = name,
          bands10 = source.bands10,
          bassBoost = source.bassBoost,
          virtualizer = source.virtualizer,
          reverbIndex = source.reverbIndex,
          is10BandMode = if (source.isUserCustom) source.is10BandPreferred else s.is10BandMode,
        )
      commitLiveAndPersistEq(
        LiveAudioFxParams(
          eqEnabled = true,
          activeEqPresetId = saved.id,
          is10BandMode = saved.is10BandPreferred,
          bands10 = saved.bands10,
          bassBoost = saved.bassBoost,
          virtualizer = saved.virtualizer,
          reverbIndex = saved.reverbIndex,
        ),
      )
      showMessage(if (isEn) "Cloned to '${saved.nameEn}'" else "'${saved.nameKo}' 프로필로 복사했습니다")
    }
  }

  fun renameUserEqPreset(presetId: String, newName: String) {
    val isEn = uiState.value.settings.language == LanguageMode.EN
    viewModelScope.launch {
      val ok = repository.renameUserEqPreset(presetId, newName)
      if (ok) {
        showMessage(if (isEn) "Renamed EQ profile" else "EQ 프로필 이름을 변경했습니다")
      }
    }
  }

  fun deleteUserEqPreset(presetId: String) {
    val s = uiState.value.settings
    val isEn = s.language == LanguageMode.EN
    viewModelScope.launch {
      repository.deleteUserEqPreset(presetId)
      if (s.activeEqPresetId == presetId) {
        commitLiveAndPersistEq(
          LiveAudioFxParams(
            eqEnabled = s.eqEnabled,
            activeEqPresetId = "custom",
            is10BandMode = s.is10BandMode,
            bands10 = s.customBands10,
            bassBoost = s.bassBoost,
            virtualizer = s.virtualizer,
            reverbIndex = s.reverbIndex,
          ),
        )
      }
      showMessage(if (isEn) "Deleted EQ profile" else "EQ 프로필을 삭제했습니다")
    }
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
    commitLiveAndPersistEq(
      LiveAudioFxParams(
        eqEnabled = true,
        activeEqPresetId = "custom",
        is10BandMode = s.is10BandMode,
        bands10 = updated,
        bassBoost = s.bassBoost,
        virtualizer = s.virtualizer,
        reverbIndex = s.reverbIndex,
      ),
    )
  }

  fun setReverbIndex(index: Int) = updateEq { it.copy(reverbIndex = index) }
  fun setBassBoost(strength: Int) = updateEq { it.copy(bassBoost = strength.coerceIn(0, 1000)) }
  fun setVirtualizer(strength: Int) = updateEq { it.copy(virtualizer = strength.coerceIn(0, 1000)) }

  fun resetEqualizerToFlat() {
    val flat =
      uiState.value.eqPresets.firstOrNull { it.id == "flat" }
        ?: EqPresetModel("flat", "플랫", "Flat", List(10) { 0f }, 0, 0, 0)
    selectEqPreset(flat)
  }

  private fun updateEq(transform: (PlayerSettings) -> PlayerSettings) {
    val next = transform(uiState.value.settings)
    commitLiveAndPersistEq(
      LiveAudioFxParams(
        eqEnabled = next.eqEnabled,
        activeEqPresetId = next.activeEqPresetId,
        is10BandMode = next.is10BandMode,
        bands10 = next.customBands10,
        bassBoost = next.bassBoost,
        virtualizer = next.virtualizer,
        reverbIndex = next.reverbIndex,
      ),
    )
  }

  private fun commitLiveAndPersistEq(params: LiveAudioFxParams) {
    AudioFxLiveBridge.publish(params)
    eqPersistJob?.cancel()
    eqPersistJob =
      viewModelScope.launch {
        settingsStore.updateEqState(
          enabled = params.eqEnabled,
          presetId = params.activeEqPresetId,
          is10Band = params.is10BandMode,
          bands10 = params.bands10,
          reverbIndex = params.reverbIndex,
          bassBoost = params.bassBoost,
          virtualizer = params.virtualizer,
        )
      }
  }

  // Settings & Skin & OTA
  fun selectSkin(skinId: String) {
    viewModelScope.launch {
      settingsStore.updateSkin(skinId)
      // 맥OS 템플릿은 흐림까지 한 벌로 저장돼 있어 같이 바꾼다
      BuiltinCatalog.templateBlur[skinId]?.let { settingsStore.setGlassBlurIntensity(it) }
    }
  }

  fun setGlassBlurIntensity(intensity: GlassBlurIntensity) {
    viewModelScope.launch { settingsStore.setGlassBlurIntensity(intensity) }
  }

  fun cycleGlassBlurIntensity() {
    val values = GlassBlurIntensity.entries
    val current = uiState.value.settings.glassBlurIntensity
    val next = values[(values.indexOf(current) + 1) % values.size]
    setGlassBlurIntensity(next)
  }

  fun cycleSkinPalette() {
    val skins = uiState.value.skins
    if (skins.isEmpty()) return
    val currentId = uiState.value.settings.activeSkinId
    val idx = skins.indexOfFirst { it.id == currentId }
    val next = skins[(idx + 1) % skins.size]
    selectSkin(next.id)
  }

  fun setConcurrentPlayback(v: Boolean) = viewModelScope.launch { settingsStore.setConcurrentPlayback(v) }

  fun setAudioFocusPolicy(policy: AudioFocusPolicy) =
    viewModelScope.launch { settingsStore.setAudioFocusPolicy(policy) }

  fun setCrossfade(enabled: Boolean, durationMs: Int? = null) =
    viewModelScope.launch {
      settingsStore.setCrossfade(enabled, durationMs?.let(CrossfadeMath::clampDurationMs))
    }

  fun setCrossfadeDurationMs(durationMs: Int) =
    viewModelScope.launch {
      val clamped = CrossfadeMath.clampDurationMs(durationMs)
      settingsStore.setCrossfade(enabled = uiState.value.settings.crossfadeEnabled, durationMs = clamped)
    }

  fun setCrossfadeCurve(curve: CrossfadeCurve) =
    viewModelScope.launch { settingsStore.setCrossfadeCurve(curve) }

  fun setCrossfadeOnManualSkip(enabled: Boolean) =
    viewModelScope.launch { settingsStore.setCrossfadeOnManualSkip(enabled) }

  fun setGapless(v: Boolean) {
    viewModelScope.launch { settingsStore.setGapless(v) }
    refreshUpcomingQueueClipping(gaplessEnabled = v)
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (v) {
        if (isEn) "Gapless playback enabled (ExoPlayer clipping & micro-crossfade)"
        else "갭리스 재생 활성화 (ExoPlayer 클리핑 · 심리스 전환)"
      } else {
        if (isEn) "Gapless playback disabled" else "갭리스 재생 비활성화"
      },
    )
  }

  fun setPauseResumeFade(
    enabled: Boolean,
    pauseDurationMs: Int? = null,
    resumeDurationMs: Int? = null,
  ) {
    viewModelScope.launch {
      settingsStore.setPauseResumeFade(
        enabled = enabled,
        pauseDurationMs = pauseDurationMs?.let(PauseResumeGainRampMath::clampDurationMs),
        resumeDurationMs = resumeDurationMs?.let(PauseResumeGainRampMath::clampDurationMs),
      )
    }
  }

  private fun refreshUpcomingQueueClipping(gaplessEnabled: Boolean) {
    val controller = mediaController ?: return
    if (!controller.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS)) return
    val entries = playbackFlow.value.queueEntries
    val currentIdx = controller.currentMediaItemIndex
    for (idx in 0 until controller.mediaItemCount) {
      if (idx == currentIdx) continue
      val track = entries.getOrNull(idx)?.track ?: continue
      controller.replaceMediaItem(idx, track.toMediaItem(gaplessEnabled))
    }
  }

  fun setShakeToSkip(v: Boolean) {
    viewModelScope.launch { settingsStore.setShakeToSkip(v) }
    val isEn = uiState.value.settings.language == LanguageMode.EN
    showMessage(
      if (v) {
        if (isEn) "Shake on · once = next, twice = previous (screen on only)" else "흔들기 켜짐 · 한 번 흔들면 다음 곡, 두 번 흔들면 이전 곡 (화면이 켜져 있을 때만)"
      } else {
        if (isEn) "Shake-to-skip disabled" else "흔들어서 다음 곡 건너뛰기 비활성화"
      },
    )
  }

  fun setPauseOnDisconnect(v: Boolean) = viewModelScope.launch { settingsStore.setPauseOnDisconnect(v) }
  fun setNotifications(v: Boolean) = viewModelScope.launch { settingsStore.setNotifications(v) }
  fun setDockFloatingGlow(v: Boolean) = viewModelScope.launch { settingsStore.setDockFloatingGlow(v) }
  fun setVisualizerMode(mode: VisualizerDisplayMode) = viewModelScope.launch { settingsStore.setVisualizerMode(mode) }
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

  /** 이메일·PC로 보낼 백업 파일을 만들어 넘긴다(공유 창은 화면이 띄움). */
  fun prepareBackupShare(onReady: (java.io.File) -> Unit) {
    viewModelScope.launch {
      val f = runCatching { repository.writeBackupForShare(uiState.value.settings) }.getOrNull()
      if (f != null) onReady(f) else showMessage("백업 파일을 만들지 못했습니다")
    }
  }

  fun saveCustomTheme(skin: com.example.model.SkinThemeModel) {
    viewModelScope.launch {
      repository.saveCustomTheme(skin)
      settingsStore.updateSkin(skin.id)
      showMessage("'${skin.nameKo}' 테마를 저장했습니다")
    }
  }

  fun deleteCustomTheme(id: String) {
    viewModelScope.launch {
      if (uiState.value.settings.activeSkinId == id) settingsStore.updateSkin("royal_blue")
      repository.deleteCustomTheme(id)
    }
  }

  fun importBackup(uri: Uri) {
    viewModelScope.launch {
      val ok = repository.importBackupFromUri(uri)
      showMessage(if (ok) "백업 데이터 복원 완료" else "유효한 백업 JSON 파일이 아닙니다")
    }
  }

  fun generateAiAlbumArt(
    track: TrackItem,
    style: AlbumArtStylePreset = AlbumArtStylePreset.AUTO,
    titleOverride: String? = null,
    artistOverride: String? = null,
    albumOverride: String? = null,
    genreOverride: String? = null,
  ) {
    val effectiveTitle = titleOverride?.trim()?.takeIf { it.isNotEmpty() } ?: track.title
    val effectiveArtist = artistOverride?.trim()?.takeIf { it.isNotEmpty() } ?: track.artist
    val effectiveAlbum = albumOverride?.trim()?.takeIf { it.isNotEmpty() } ?: track.album
    val effectiveGenre = genreOverride?.trim()?.takeIf { it.isNotEmpty() } ?: track.genre

    aiCoverJob?.cancel()
    aiCoverJob =
      viewModelScope.launch {
        aiCoverArtFlow.value =
          AiCoverArtState.Generating(
            trackId = track.id,
            trackTitle = effectiveTitle,
          )
        try {
          if (
            effectiveTitle != track.title ||
              effectiveArtist != track.artist ||
              effectiveAlbum != track.album ||
              effectiveGenre != track.genre
          ) {
            repository.updateTrackTags(
              trackId = track.id,
              title = effectiveTitle,
              artist = effectiveArtist,
              album = effectiveAlbum,
              genre = effectiveGenre,
            )
          }

          val issues = TrackMetadataInspector.inspectMissingMetadata(track)
          val result =
            withTimeout(60_000L) {
              aiAlbumArtRepository.generateAlbumArt(
                AlbumArtGenerationRequest(
                  trackId = track.id,
                  title = effectiveTitle,
                  artist = effectiveArtist,
                  album = effectiveAlbum,
                  genre = effectiveGenre,
                  style = style,
                  missingIssues = issues,
                ),
              )
            }
          val savedUri = repository.saveGeneratedAlbumArt(track.id, result.bitmap)
          aiCoverArtFlow.value =
            AiCoverArtState.Success(
              trackId = track.id,
              trackTitle = effectiveTitle,
              prompt = result.prompt,
              artworkUri = savedUri,
              isPlaceholder = result.isPlaceholder,
              noticeEn = result.noticeEn,
              noticeKo = result.noticeKo,
            )
          val isEn = uiState.value.settings.language == LanguageMode.EN
          showMessage(
            if (isEn) "Generated sample cover for \"$effectiveTitle\" (Firebase required for Gemini)"
            else "\"$effectiveTitle\" 샘플 AI 커버 생성 완료 (Gemini 연동 시 Firebase 필요)",
          )
        } catch (e: TimeoutCancellationException) {
          aiCoverArtFlow.value =
            AiCoverArtState.Error(track.id, "Album art generation timed out after 60 seconds.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          aiCoverArtFlow.value =
            AiCoverArtState.Error(track.id, e.localizedMessage ?: "Failed to generate album art.")
        }
      }
  }

  fun generateAllMissingAlbumArt(style: AlbumArtStylePreset = AlbumArtStylePreset.AUTO) {
    // 원본 커버가 있는 곡은 덮어쓰지 않는다
    val targets = uiState.value.tracks.filter { it.artworkUri.isNullOrBlank() }
    val isEn = uiState.value.settings.language == LanguageMode.EN
    if (targets.isEmpty()) {
      showMessage(if (isEn) "All tracks already have artwork and metadata" else "모든 곡에 이미 앨범 아트와 메타데이터가 있습니다")
      return
    }
    aiCoverJob?.cancel()
    aiCoverJob =
      viewModelScope.launch {
        try {
          var lastResult: AiCoverArtState.Success? = null
          targets.forEachIndexed { index, track ->
            aiCoverArtFlow.value =
              AiCoverArtState.Generating(
                trackId = track.id,
                trackTitle = track.title,
                batchIndex = index + 1,
                batchTotal = targets.size,
              )
            val result =
              withTimeout(60_000L) {
                aiAlbumArtRepository.generateAlbumArt(
                  AlbumArtGenerationRequest(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    genre = track.genre,
                    style = style,
                    missingIssues = TrackMetadataInspector.inspectMissingMetadata(track),
                  ),
                )
              }
            val savedUri = repository.saveGeneratedAlbumArt(track.id, result.bitmap)
            lastResult =
              AiCoverArtState.Success(
                trackId = track.id,
                trackTitle = track.title,
                prompt = result.prompt,
                artworkUri = savedUri,
                isPlaceholder = result.isPlaceholder,
                noticeEn = result.noticeEn,
                noticeKo = result.noticeKo,
              )
          }
          if (lastResult != null) {
            aiCoverArtFlow.value = lastResult!!
          }
          showMessage(
            if (isEn) "Generated sample covers for ${targets.size} tracks"
            else "${targets.size}개 트랙의 샘플 AI 커버 생성 완료",
          )
        } catch (e: TimeoutCancellationException) {
          aiCoverArtFlow.value =
            AiCoverArtState.Error(null, "Batch album art generation timed out.")
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          aiCoverArtFlow.value =
            AiCoverArtState.Error(null, e.localizedMessage ?: "Batch generation failed.")
        }
      }
  }

  fun clearAiAlbumArt(trackId: String) {
    viewModelScope.launch {
      repository.clearGeneratedAlbumArt(trackId)
      if ((aiCoverArtFlow.value as? AiCoverArtState.Success)?.trackId == trackId) {
        aiCoverArtFlow.value = AiCoverArtState.Idle
      }
      val isEn = uiState.value.settings.language == LanguageMode.EN
      showMessage(if (isEn) "Reverted AI album artwork" else "AI 생성 앨범 아트를 초기화했습니다")
    }
  }

  fun saveTrackMetadataTags(
    trackId: String,
    title: String,
    artist: String,
    album: String,
    genre: String,
  ) {
    viewModelScope.launch {
      repository.updateTrackTags(trackId, title, artist, album, genre)
      val isEn = uiState.value.settings.language == LanguageMode.EN
      showMessage(if (isEn) "Saved track metadata tags" else "트랙 메타데이터 태그가 저장되었습니다")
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
