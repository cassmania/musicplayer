package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.data.SettingsStore
import com.example.model.AudioFocusPolicy
import com.example.model.PlayerSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MacAmpPlaybackService : MediaSessionService() {
  private class PlaybackDeck(
    val id: String,
    val player: ExoPlayer,
    val eqProcessor: Media3EqualizerAudioProcessor,
    val fxManager: AudioFxManager,
  ) {
    lateinit var sessionPlayer: ForwardingPlayer
    // 고음질(32비트 실수) 출력 중이면 앱 EQ 처리기를 안 거치므로 기기 EQ 로 대신 건다
    var floatOut = false
  }

  private inner class MacAmpSessionPlayer(
    private val deck: PlaybackDeck,
  ) : ForwardingPlayer(deck.player) {
    override fun pause() {
      handlePauseRequest(deck, manual = true)
    }

    override fun play() {
      handleResumeRequest(deck)
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
      if (playWhenReady) {
        handleResumeRequest(deck)
      } else {
        handlePauseRequest(deck, manual = true)
      }
    }

    override fun seekToNext() {
      if (tryManualCrossfadeToIndex(deck, deck.player.nextMediaItemIndex)) return
      super.seekToNext()
    }

    override fun seekToNextMediaItem() {
      if (tryManualCrossfadeToIndex(deck, deck.player.nextMediaItemIndex)) return
      super.seekToNextMediaItem()
    }

    override fun seekToPrevious() {
      if (deck.player.currentPosition <= 3500L &&
        tryManualCrossfadeToIndex(deck, deck.player.previousMediaItemIndex)
      ) {
        return
      }
      super.seekToPrevious()
    }

    override fun seekToPreviousMediaItem() {
      if (tryManualCrossfadeToIndex(deck, deck.player.previousMediaItemIndex)) return
      super.seekToPreviousMediaItem()
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
      if (mediaItemIndex != deck.player.currentMediaItemIndex && positionMs <= 100L) {
        if (tryManualCrossfadeToIndex(deck, mediaItemIndex)) return
      }
      super.seekTo(mediaItemIndex, positionMs)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
      onQueueReplaced(deck)
      super.setMediaItems(mediaItems, resetPosition)
    }

    override fun setMediaItems(
      mediaItems: MutableList<MediaItem>,
      startIndex: Int,
      startPositionMs: Long,
    ) {
      onQueueReplaced(deck)
      super.setMediaItems(mediaItems, startIndex, startPositionMs)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
      onQueueReplaced(deck)
      super.setMediaItems(mediaItems)
    }

    override fun setMediaItem(mediaItem: MediaItem) {
      onQueueReplaced(deck)
      super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
      onQueueReplaced(deck)
      super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
      onQueueReplaced(deck)
      super.setMediaItem(mediaItem, resetPosition)
    }
  }

  private var mediaSession: MediaSession? = null
  private lateinit var deckA: PlaybackDeck
  private lateinit var deckB: PlaybackDeck
  private lateinit var activeDeck: PlaybackDeck
  private var fadingOutDeck: PlaybackDeck? = null

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var audioFocusCoordinator: Media3AudioFocusCoordinator

  private var crossfadeMonitorJob: Job? = null
  private var activeFadeJob: Job? = null
  private var gainRampJob: Job? = null
  private var isCrossfading: Boolean = false
  private var activeRampPhase: GainRampPhase = GainRampPhase.IDLE
  private var pausedViaSmoothRamp: Boolean = false
  private var justReplacedQueue: Boolean = false
  private var preppedTargetKey: String? = null

  private var activeDeckLogicalGain: Float = 1f
  private var outgoingDeckLogicalGain: Float = 0f
  private var currentFocusMultiplier: Float = 1f

  private var pauseOnDisconnectEnabled = true
  private var latestSettings = PlayerSettings()
  private var shakeController: ServiceShakeController? = null
  private var servicePrefsListener: android.content.SharedPreferences.OnSharedPreferenceChangeListener? = null

  private val isGainRamping: Boolean
    get() = activeRampPhase != GainRampPhase.IDLE

  private val audioAttributes =
    AudioAttributes.Builder()
      .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
      .setUsage(C.USAGE_MEDIA)
      .build()

  private val becomingNoisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && pauseOnDisconnectEnabled) {
          audioFocusCoordinator.onManualPause()
          cancelPauseResumeRamp(restoreVolume = true)
          cancelActiveCrossfadeAndResetStandby()
          activeDeck.player.pause()
        }
      }
    }

  private fun standbyDeck(): PlaybackDeck = if (activeDeck === deckA) deckB else deckA

  private fun syncDeckVolumes() {
    if (::activeDeck.isInitialized) {
      activeDeck.player.volume = (activeDeckLogicalGain * currentFocusMultiplier).coerceIn(0f, 1f)
    }
    fadingOutDeck?.let { out ->
      out.player.volume = (outgoingDeckLogicalGain * currentFocusMultiplier).coerceIn(0f, 1f)
    }
  }

  private fun createDeck(id: String, initialTelemetryActive: Boolean): PlaybackDeck {
    val eqProcessor =
      Media3EqualizerAudioProcessor(
        onFormatChanged = { sampleRateHz, channelCount, active ->
          if (::activeDeck.isInitialized && activeDeck.id == id) {
            AudioFxTelemetry.updateProcessorFormat(sampleRateHz, channelCount, active)
            AudioStreamStatsTelemetry.updateProcessorFormat(sampleRateHz, channelCount)
          }
        },
        onSignalLevel = { rmsNorm, peakNorm ->
          if (::activeDeck.isInitialized && activeDeck.id == id) {
            AudioStreamStatsTelemetry.updateSignalLevels(rmsNorm, peakNorm)
          }
        },
        onVisualizerSamples = { samples, count, sampleRateHz ->
          if (VisualizerTelemetry.hasViewers && ::activeDeck.isInitialized && activeDeck.id == id) {
            val displayGain =
              if (pausedViaSmoothRamp || activeRampPhase == GainRampPhase.RAMPING_DOWN) {
                activeDeckLogicalGain
              } else {
                (activeDeckLogicalGain * currentFocusMultiplier.coerceAtLeast(0.45f)).coerceIn(0f, 1f)
              }
            VisualizerTelemetry.onPcmSamples(samples, count, sampleRateHz, displayGain)
          }
        },
      )
    val fxManager = AudioFxManager(isTelemetryActive = initialTelemetryActive)
    val renderersFactory =
      object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
          context: Context,
          enableFloatOutput: Boolean,
          enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink {
          // 고음질 출력: 24비트 이상 원음(FLAC·WAV 등)을 16비트로 줄이지 않고 32비트 실수로 내보낸다.
          // 이때 그 곡은 앱 안 EQ 처리기를 건너뛴다(기기 EQ 효과는 그대로).
          val hiRes = context.getSharedPreferences("audio_quality", Context.MODE_PRIVATE).getBoolean("hi_res", false)
          return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput || hiRes)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(eqProcessor))
            .build()
        }
      }.apply {
        // 기기 코덱이 못 푸는 소리(ALAC·AC3·DTS 등)는 FFmpeg 로 푼다
        setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        // 기기(삼성) FLAC 디코더는 실수 출력을 요청해도 16비트로 내보내 소리가 찢어진다 → FLAC 만 FFmpeg 로 푼다
        setMediaCodecSelector { mime, secure, tunneling ->
          if (mime == androidx.media3.common.MimeTypes.AUDIO_FLAC) emptyList()
          else androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
        }
      }

    lateinit var deck: PlaybackDeck
    val exoPlayer =
      ExoPlayer.Builder(this, renderersFactory)
        // Media3AudioFocusCoordinator manages one shared AudioFocusRequest across both decks
        .setAudioAttributes(audioAttributes, false)
        .setHandleAudioBecomingNoisy(false)
        // 화면이 꺼져 있을 때 CPU 가 잠들어 재생이 끊기지 않게, 재생하는 동안만 깨어 있게 한다(WAKE_LOCK 권한)
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build()
        .apply {
          addAnalyticsListener(
            object : AnalyticsListener {
              override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: DecoderReuseEvaluation?,
              ) {
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  publishExoAudioFormat(deck, format)
                }
              }

              override fun onAudioTrackInitialized(
                eventTime: AnalyticsListener.EventTime,
                audioTrackConfig: AudioSink.AudioTrackConfig,
              ) {
                val f = audioTrackConfig.encoding == C.ENCODING_PCM_FLOAT
                if (f != deck.floatOut) {
                  deck.floatOut = f
                  applyAudioFxToDeck(deck, latestSettings)
                }
              }

              override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long,
              ) {
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  AudioStreamStatsTelemetry.updateDecoder(decoderName)
                }
              }
            },
          )
          addListener(
            object : Player.Listener {
              override fun onAudioSessionIdChanged(audioSessionId: Int) {
                fxManager.attachToSession(audioSessionId)
                applyAudioFxToDeck(deck, latestSettings)
              }

              override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (::activeDeck.isInitialized && activeDeck === deck && mediaItem != null) {
                  val uriStr = mediaItem.localConfiguration?.uri?.toString()
                  AudioStreamStatsTelemetry.resetForTrack(mediaItem.mediaId, uriStr)
                  publishExoAudioFormat(deck, audioFormat)
                  probeMetadataBitrateIfMissing(mediaItem.mediaId, mediaItem.localConfiguration?.uri, audioFormat)
                }
              }

              override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                  fxManager.attachToSession(audioSessionId)
                  applyAudioFxToDeck(deck, latestSettings)
                }
                if (playbackState == Player.STATE_READY && ::activeDeck.isInitialized && activeDeck === deck) {
                  publishExoAudioFormat(deck, audioFormat)
                }
                if (playbackState == Player.STATE_ENDED && ::activeDeck.isInitialized && activeDeck === deck) {
                  pausedViaSmoothRamp = false
                  VisualizerTelemetry.setPlaying(false)
                  if (!isCrossfading && !isGainRamping) {
                    activeDeckLogicalGain = 1f
                    syncDeckVolumes()
                  }
                }
              }

              override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  AudioStreamStatsTelemetry.updatePlaying(isPlaying)
                  VisualizerTelemetry.setPlaying(isPlaying)
                  if (!isPlaying && isCrossfading && !deck.player.playWhenReady) {
                    cancelActiveCrossfadeAndResetStandby()
                  }
                }
              }

              override fun onPlayerError(error: PlaybackException) {
                if (isCrossfading && (deck === activeDeck || deck === fadingOutDeck)) {
                  cancelActiveCrossfadeAndResetStandby(restoreVolume = true)
                }
                // 전에는 오류가 나면 그 자리에서 재생이 멈췄다 → 다시 하거나 다음 곡으로 넘어간다
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  recoverFromPlaybackError(deck, error)
                }
              }

              override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
              ) {
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_REMOVE) {
                    if (isCrossfading) cancelActiveCrossfadeAndResetStandby()
                    preppedTargetKey = null
                  }
                }
              }

              override fun onRepeatModeChanged(repeatMode: Int) {
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  preppedTargetKey = null
                  if (!isCrossfading) {
                    standbyDeck().player.repeatMode = repeatMode
                  }
                }
              }

              override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(mediaItemCount))
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  preppedTargetKey = null
                }
              }

              override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(mediaItemCount))
                if (::activeDeck.isInitialized && activeDeck === deck && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                  preppedTargetKey = null
                  if (!isCrossfading) {
                    val standby = standbyDeck()
                    if (standby.player.mediaItemCount > 0) {
                      standby.player.stop()
                      standby.player.clearMediaItems()
                    }
                  }
                }
              }
            },
          )
        }

    deck = PlaybackDeck(id = id, player = exoPlayer, eqProcessor = eqProcessor, fxManager = fxManager)
    deck.sessionPlayer = MacAmpSessionPlayer(deck)
    return deck
  }

  // 재생 오류에서 이어 가기: 최근 오류 시각들과, 같은 곡에서 다시 해 본 횟수
  private val recentErrorTimes = ArrayDeque<Long>()
  private var errorRetryKey: String? = null
  private var errorRetryCount = 0

  private fun recoverFromPlaybackError(deck: PlaybackDeck, error: PlaybackException) {
    val player = deck.player
    val now = SystemClock.elapsedRealtime()
    while (recentErrorTimes.isNotEmpty() && now - recentErrorTimes.first() > PlaybackErrorRecovery.ERROR_WINDOW_MS) {
      recentErrorTimes.removeFirst()
    }
    if (recentErrorTimes.isEmpty()) errorRetryCount = 0
    recentErrorTimes.addLast(now)
    val key = "${player.currentMediaItemIndex}:${player.currentMediaItem?.mediaId}"
    if (key != errorRetryKey) {
      errorRetryKey = key
      errorRetryCount = 0
    }
    val action =
      PlaybackErrorRecovery.decide(
        errorCode = error.errorCode,
        retriesOnThisItem = errorRetryCount,
        hasNext = player.hasNextMediaItem(),
        errorsInWindow = recentErrorTimes.size,
        queueSize = player.mediaItemCount,
      )
    android.util.Log.w("MacAmpPlayback", "재생 오류 ${error.errorCodeName} → $action", error)
    if (action == PlaybackErrorRecovery.Action.GIVE_UP) return
    val resumeAt = player.currentPosition
    serviceScope.launch {
      if (!::activeDeck.isInitialized || activeDeck !== deck) return@launch
      // 소리 크기 조절(천천히 줄이기 등) 도중이었다면 원래 크기로
      if (!isCrossfading) {
        cancelPauseResumeRamp(restoreVolume = true)
        activeDeckLogicalGain = 1f
        syncDeckVolumes()
      }
      when (action) {
        PlaybackErrorRecovery.Action.RETRY_SAME -> {
          errorRetryCount++
          delay(400L)
          player.prepare()
          player.seekTo(player.currentMediaItemIndex, resumeAt.coerceAtLeast(0L))
        }
        PlaybackErrorRecovery.Action.SKIP_NEXT -> {
          player.seekToNextMediaItem()
          player.prepare()
        }
        PlaybackErrorRecovery.Action.GIVE_UP -> Unit
      }
      // playWhenReady 는 오류 뒤에도 그대로라, 재생 중이었으면 준비되는 대로 다시 소리가 난다
    }
  }

  private fun publishExoAudioFormat(deck: PlaybackDeck, format: Format?) {
    val item = deck.player.currentMediaItem
    val trackId = item?.mediaId
    val uriString = item?.localConfiguration?.uri?.toString()
    if (format == null) {
      if (trackId != null) {
        AudioStreamStatsTelemetry.updateFormat(
          trackId = trackId,
          mimeType = null,
          codecs = null,
          uriString = uriString,
          encodedBitrateBps = 0,
          sampleRateHz = 0,
          channelCount = 0,
          pcmEncoding = 0,
        )
      }
      return
    }
    AudioStreamStatsTelemetry.updateFormat(
      trackId = trackId,
      mimeType = format.sampleMimeType ?: format.containerMimeType,
      codecs = format.codecs,
      uriString = uriString,
      encodedBitrateBps = format.bitrate.takeIf { it != Format.NO_VALUE && it > 0 } ?: 0,
      sampleRateHz = format.sampleRate.takeIf { it != Format.NO_VALUE && it > 0 } ?: 0,
      channelCount = format.channelCount.takeIf { it != Format.NO_VALUE && it > 0 } ?: 0,
      pcmEncoding = format.pcmEncoding.takeIf { it != Format.NO_VALUE && it > 0 } ?: 0,
    )
  }

  private fun probeMetadataBitrateIfMissing(trackId: String, uri: Uri?, format: Format?) {
    if (uri == null) return
    if (format != null && format.bitrate != Format.NO_VALUE && format.bitrate > 0) return
    serviceScope.launch(Dispatchers.IO) {
      val retriever = MediaMetadataRetriever()
      val (bitrateBps, mime) =
        runCatching {
          retriever.setDataSource(this@MacAmpPlaybackService, uri)
          val br = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
          val m = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
          br to m
        }.getOrDefault(0 to null)
      runCatching { retriever.release() }
      if (bitrateBps > 0 || !mime.isNullOrBlank()) {
        AudioStreamStatsTelemetry.updateFormat(
          trackId = trackId,
          mimeType = mime,
          codecs = format?.codecs,
          uriString = uri.toString(),
          encodedBitrateBps = bitrateBps,
          sampleRateHz = format?.sampleRate?.takeIf { it > 0 } ?: 0,
          channelCount = format?.channelCount?.takeIf { it > 0 } ?: 0,
          pcmEncoding = format?.pcmEncoding?.takeIf { it > 0 } ?: 0,
        )
      }
    }
  }

  private fun onQueueReplaced(deck: PlaybackDeck) {
    if (deck !== activeDeck) return
    justReplacedQueue = true
    pausedViaSmoothRamp = false
    preppedTargetKey = null
    if (isCrossfading) {
      cancelActiveCrossfadeAndResetStandby(restoreVolume = true)
    } else {
      val standby = standbyDeck()
      if (standby.player.mediaItemCount > 0) {
        standby.player.stop()
        standby.player.clearMediaItems()
      }
    }
    cancelPauseResumeRamp(restoreVolume = true)
  }

  private fun handlePauseRequest(deck: PlaybackDeck, manual: Boolean) {
    if (manual) {
      audioFocusCoordinator.onManualPause()
    }
    if (deck !== activeDeck) {
      deck.player.pause()
      return
    }
    justReplacedQueue = false

    if (isCrossfading) {
      cancelActiveCrossfadeAndResetStandby(restoreVolume = false)
      if (!latestSettings.pauseResumeFadeEnabled) {
        activeDeckLogicalGain = 1f
        syncDeckVolumes()
        deck.player.pause()
      } else {
        startPauseGainRamp(deck)
      }
      return
    }

    if (!latestSettings.pauseResumeFadeEnabled) {
      pausedViaSmoothRamp = false
      cancelPauseResumeRamp(restoreVolume = true)
      deck.player.pause()
      return
    }

    if (activeRampPhase == GainRampPhase.RAMPING_DOWN) {
      return
    }

    if (!deck.player.playWhenReady && activeRampPhase == GainRampPhase.IDLE) {
      deck.player.pause()
      return
    }

    startPauseGainRamp(deck)
  }

  private fun handleResumeRequest(deck: PlaybackDeck) {
    if (deck !== activeDeck) {
      deck.player.play()
      return
    }

    val focusGranted = audioFocusCoordinator.requestFocusForPlayback(latestSettings.audioFocusPolicy)
    if (!focusGranted) {
      val inCall = (getSystemService(AUDIO_SERVICE) as AudioManager).mode != AudioManager.MODE_NORMAL
      if (inCall) {
        deck.player.playWhenReady = false
        return
      }
      // Android 15+ 오디오 하드닝: 꺼진 앱을 위젯·블루투스로 깨우면 아직 포그라운드 서비스가 아니라
      // 포커스 요청이 막힌다("Audio focus request blocked by hardening"). 먼저 재생해 포그라운드로 올린 뒤
      // 포커스를 다시 받는다(통화 중에는 재생하지 않는다).
      deck.player.play()
      serviceScope.launch {
        repeat(20) {
          delay(250)
          if (audioFocusCoordinator.requestFocusForPlayback(latestSettings.audioFocusPolicy)) return@launch
        }
      }
      return
    }

    if (justReplacedQueue) {
      justReplacedQueue = false
      pausedViaSmoothRamp = false
      cancelPauseResumeRamp(restoreVolume = true)
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
      deck.player.play()
      return
    }

    if (!latestSettings.pauseResumeFadeEnabled) {
      pausedViaSmoothRamp = false
      cancelPauseResumeRamp(restoreVolume = true)
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
      deck.player.play()
      return
    }

    if (activeRampPhase == GainRampPhase.RAMPING_UP) {
      return
    }

    if (pausedViaSmoothRamp || !deck.player.playWhenReady || activeRampPhase == GainRampPhase.RAMPING_DOWN) {
      startResumeGainRamp(deck)
    } else {
      if (!isCrossfading) {
        activeDeckLogicalGain = 1f
        syncDeckVolumes()
      }
      deck.player.play()
    }
  }

  private fun handleFocusLossPause(permanent: Boolean) {
    val active = activeDeck
    justReplacedQueue = false
    if (isCrossfading) {
      cancelActiveCrossfadeAndResetStandby(restoreVolume = true)
    }
    if (permanent) {
      cancelPauseResumeRamp(restoreVolume = true)
      pausedViaSmoothRamp = false
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
      active.player.pause()
    } else {
      cancelPauseResumeRamp(restoreVolume = true)
      pausedViaSmoothRamp = false
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
      active.player.pause()
    }
  }

  private fun handleTransientFocusResume() {
    val active = activeDeck
    if (active.player.mediaItemCount == 0) return
    if (latestSettings.pauseResumeFadeEnabled) {
      pausedViaSmoothRamp = true
      startResumeGainRamp(active)
    } else {
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
      active.player.play()
    }
  }

  private fun startPauseGainRamp(deck: PlaybackDeck) {
    gainRampJob?.cancel()
    val startGain = activeDeckLogicalGain.coerceIn(0f, 1f)
    val durationMs =
      PauseResumeGainRampMath.scaledDurationMs(
        configuredDurationMs = latestSettings.pauseRampDurationMs,
        currentGain = startGain,
        targetGain = 0f,
      )
    if (durationMs <= 0L || startGain <= 0.01f) {
      activeDeckLogicalGain = 0f
      syncDeckVolumes()
      pausedViaSmoothRamp = true
      activeRampPhase = GainRampPhase.IDLE
      GainRampTelemetry.clear()
      deck.player.pause()
      return
    }

    activeRampPhase = GainRampPhase.RAMPING_DOWN
    GainRampTelemetry.update(
      GainRampStatus(
        phase = GainRampPhase.RAMPING_DOWN,
        currentGain = startGain,
        targetDurationMs = durationMs.toInt(),
      ),
    )

    gainRampJob =
      serviceScope.launch {
        val startMs = SystemClock.elapsedRealtime()
        while (isActive && activeDeck === deck) {
          val elapsed = SystemClock.elapsedRealtime() - startMs
          val progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
          val gain = PauseResumeGainRampMath.interpolateGain(startGain, 0f, progress)
          activeDeckLogicalGain = gain
          syncDeckVolumes()
          GainRampTelemetry.update(
            GainRampStatus(
              phase = GainRampPhase.RAMPING_DOWN,
              currentGain = gain,
              targetDurationMs = durationMs.toInt(),
            ),
          )
          if (progress >= 1f) break
          delay(PauseResumeGainRampMath.FRAME_STEP_MS)
        }
        if (isActive && activeDeck === deck) {
          activeDeckLogicalGain = 0f
          syncDeckVolumes()
          pausedViaSmoothRamp = true
          activeRampPhase = GainRampPhase.IDLE
          gainRampJob = null
          GainRampTelemetry.clear()
          deck.player.pause()
        }
      }
  }

  private fun startResumeGainRamp(deck: PlaybackDeck) {
    val priorPhase = activeRampPhase
    gainRampJob?.cancel()

    val startGain =
      if (pausedViaSmoothRamp && !deck.player.playWhenReady) {
        0f
      } else if (priorPhase == GainRampPhase.RAMPING_DOWN) {
        activeDeckLogicalGain.coerceIn(0f, 1f)
      } else {
        0f
      }

    pausedViaSmoothRamp = false
    activeDeckLogicalGain = startGain
    syncDeckVolumes()
    deck.player.play()

    val durationMs =
      PauseResumeGainRampMath.scaledDurationMs(
        configuredDurationMs = latestSettings.resumeRampDurationMs,
        currentGain = startGain,
        targetGain = 1f,
      )
    if (durationMs <= 0L || startGain >= 0.99f) {
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
      activeRampPhase = GainRampPhase.IDLE
      gainRampJob = null
      GainRampTelemetry.clear()
      return
    }

    activeRampPhase = GainRampPhase.RAMPING_UP
    GainRampTelemetry.update(
      GainRampStatus(
        phase = GainRampPhase.RAMPING_UP,
        currentGain = startGain,
        targetDurationMs = durationMs.toInt(),
      ),
    )

    gainRampJob =
      serviceScope.launch {
        val startMs = SystemClock.elapsedRealtime()
        while (isActive && activeDeck === deck && deck.player.playWhenReady) {
          val elapsed = SystemClock.elapsedRealtime() - startMs
          val progress = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
          val gain = PauseResumeGainRampMath.interpolateGain(startGain, 1f, progress)
          activeDeckLogicalGain = gain
          syncDeckVolumes()
          GainRampTelemetry.update(
            GainRampStatus(
              phase = GainRampPhase.RAMPING_UP,
              currentGain = gain,
              targetDurationMs = durationMs.toInt(),
            ),
          )
          if (progress >= 1f) break
          delay(PauseResumeGainRampMath.FRAME_STEP_MS)
        }
        if (isActive && activeDeck === deck) {
          activeDeckLogicalGain = 1f
          syncDeckVolumes()
          activeRampPhase = GainRampPhase.IDLE
          gainRampJob = null
          GainRampTelemetry.clear()
        }
      }
  }

  private fun cancelPauseResumeRamp(restoreVolume: Boolean) {
    gainRampJob?.cancel()
    gainRampJob = null
    activeRampPhase = GainRampPhase.IDLE
    GainRampTelemetry.clear()
    if (restoreVolume && ::activeDeck.isInitialized && !isCrossfading) {
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
    }
  }

  override fun onCreate() {
    super.onCreate()
    audioFocusCoordinator =
      Media3AudioFocusCoordinator(
        context = this,
        audioAttributes = audioAttributes,
        scope = serviceScope,
        isPlaybackActive = {
          (::activeDeck.isInitialized && activeDeck.player.isPlaying) || isCrossfading
        },
        onPauseForFocusLoss = { permanent -> handleFocusLossPause(permanent) },
        onResumeFromTransientLoss = { handleTransientFocusResume() },
        onFocusMultiplierChanged = { mult ->
          currentFocusMultiplier = mult
          syncDeckVolumes()
        },
      )

    deckA = createDeck(id = "deck_a", initialTelemetryActive = true)
    deckB = createDeck(id = "deck_b", initialTelemetryActive = false)
    activeDeck = deckA

    mediaSession = MediaSession.Builder(this, activeDeck.sessionPlayer).build()

    // 흔들기: 재생 중이면 화면이 꺼져 있어도 듣는다(한 번 = 다음 곡, 두 번 = 이전 곡)
    shakeController =
      ServiceShakeController(
        context = this,
        onNext = { activeDeck.sessionPlayer.seekToNextMediaItem() },
        onPrevious = { activeDeck.sessionPlayer.seekToPreviousMediaItem() },
      )
    val servicePrefs = getSharedPreferences("service_prefs", Context.MODE_PRIVATE)
    val audioPrefs = getSharedPreferences("audio_quality", Context.MODE_PRIVATE)
    fun refreshShake() {
      shakeController?.update(
        enabled = servicePrefs.getBoolean("shake_enabled", true),
        playing = activeDeck.player.isPlaying || isCrossfading,
      )
    }
    val shakePlayingListener =
      object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refreshShake()
      }
    deckA.player.addListener(shakePlayingListener)
    deckB.player.addListener(shakePlayingListener)
    servicePrefsListener =
      android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
          "shake_enabled" -> refreshShake()
          // 순수 음질 모드를 켜고 끄면 바로 효과를 다시 건다
          "pure" -> {
            applyAudioFxToDeck(deckA, latestSettings)
            applyAudioFxToDeck(deckB, latestSettings)
          }
        }
      }
    servicePrefs.registerOnSharedPreferenceChangeListener(servicePrefsListener)
    audioPrefs.registerOnSharedPreferenceChangeListener(servicePrefsListener)
    // 홈 화면 위젯: 곡·재생 상태가 바뀌면 다시 그린다(커버 읽기는 IO 스레드)
    val widgetListener =
      object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
          if (
            events.containsAny(
              Player.EVENT_MEDIA_METADATA_CHANGED,
              Player.EVENT_IS_PLAYING_CHANGED,
              Player.EVENT_MEDIA_ITEM_TRANSITION,
            )
          ) {
            pushWidget()
          }
          // 앱이 꺼진 뒤에도 위젯 재생 단추가 듣도록 재생 목록·위치를 저장한다
          if (
            events.containsAny(
              Player.EVENT_MEDIA_ITEM_TRANSITION,
              Player.EVENT_TIMELINE_CHANGED,
              Player.EVENT_IS_PLAYING_CHANGED,
            ) && player.mediaItemCount > 0
          ) {
            val snap = com.example.widget.HeraWidget.snapshot(player)
            serviceScope.launch(Dispatchers.IO) {
              com.example.widget.HeraWidget.saveQueue(this@MacAmpPlaybackService, snap)
            }
          }
        }
      }
    deckA.sessionPlayer.addListener(widgetListener)
    deckB.sessionPlayer.addListener(widgetListener)
    registerReceiver(becomingNoisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))

    val settingsStore = SettingsStore(this)
    serviceScope.launch {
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
      }.collectLatest { settings ->
        latestSettings = settings
        pauseOnDisconnectEnabled = settings.pauseOnDisconnect

        val activelyPlaying = activeDeck.player.isPlaying || isCrossfading
        audioFocusCoordinator.updatePolicy(
          policy = settings.audioFocusPolicy,
          activelyPlaying = activelyPlaying,
        )

        deckA.player.setAudioAttributes(audioAttributes, false)
        deckB.player.setAudioAttributes(audioAttributes, false)
        deckA.player.skipSilenceEnabled = settings.gaplessEnabled
        deckB.player.skipSilenceEnabled = settings.gaplessEnabled

        if (!settings.pauseResumeFadeEnabled && isGainRamping) {
          val wasRampingDown = activeRampPhase == GainRampPhase.RAMPING_DOWN
          cancelPauseResumeRamp(restoreVolume = true)
          if (wasRampingDown) {
            activeDeck.player.pause()
          }
        }

        val transitionMode =
          GaplessPlaybackEngine.resolveTransitionMode(
            crossfadeEnabled = settings.crossfadeEnabled,
            gaplessEnabled = settings.gaplessEnabled,
          )
        if (transitionMode == TransitionMode.NONE && isCrossfading) {
          cancelActiveCrossfadeAndResetStandby()
        }

        applyAudioFxToDeck(deckA, settings)
        applyAudioFxToDeck(deckB, settings)
      }
    }

    startCrossfadeMonitor()
  }

  private fun startCrossfadeMonitor() {
    crossfadeMonitorJob?.cancel()
    crossfadeMonitorJob =
      serviceScope.launch {
        while (isActive) {
          if (!isCrossfading && !isGainRamping) {
            evaluateCrossfadeReadiness()
          }
          delay(80L)
        }
      }
  }

  private fun tryManualCrossfadeToIndex(deck: PlaybackDeck, targetIndex: Int): Boolean {
    if (deck !== activeDeck) return false
    val settings = latestSettings
    if (!settings.crossfadeEnabled || !settings.crossfadeOnManualSkip) return false
    if (isGainRamping) return false
    val player = deck.player
    if (!player.isPlaying) return false
    if (targetIndex == C.INDEX_UNSET || targetIndex !in 0 until player.mediaItemCount) return false
    if (targetIndex == player.currentMediaItemIndex) return false

    if (isCrossfading) {
      cancelActiveCrossfadeAndResetStandby(restoreVolume = true)
    }

    val currentPos = player.currentPosition.coerceAtLeast(0L)
    val currentDur = player.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
    val remainingMs = if (currentDur > 0L) (currentDur - currentPos).coerceAtLeast(0L) else 0L
    val targetItem = player.getMediaItemAt(targetIndex)
    val clippedDur =
      targetItem.clippingConfiguration.endPositionMs.takeIf { it != C.TIME_END_OF_SOURCE && it > 0L } ?: 0L
    val fadeMs =
      CrossfadeMath.computeManualSkipFadeMs(
        configuredMs = settings.crossfadeDurationMs,
        currentRemainingMs = remainingMs,
        nextDurationMs = clippedDur,
      )
    if (fadeMs <= 0L) return false

    val standby = standbyDeck()
    val targetKey =
      "${player.currentMediaItemIndex}_${targetIndex}_${targetItem.mediaId}_${settings.gaplessEnabled}_${player.repeatMode}_${player.shuffleModeEnabled}"
    if (preppedTargetKey != targetKey) {
      prepareStandbyDeck(
        active = deck,
        standby = standby,
        nextIndex = targetIndex,
        targetKey = targetKey,
        gaplessEnabled = settings.gaplessEnabled,
      )
    }

    beginCrossfadeTransition(
      outgoing = deck,
      incoming = standby,
      effectiveFadeMs = fadeMs,
      fromTitle = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(),
      toTitle = targetItem.mediaMetadata.title?.toString().orEmpty(),
      publishTelemetry = true,
      isManualTransition = true,
    )
    return true
  }

  private fun evaluateCrossfadeReadiness() {
    val active = activeDeck
    val standby = standbyDeck()
    val settings = latestSettings
    val player = active.player
    val transitionMode =
      GaplessPlaybackEngine.resolveTransitionMode(
        crossfadeEnabled = settings.crossfadeEnabled,
        gaplessEnabled = settings.gaplessEnabled,
      )

    if (transitionMode == TransitionMode.NONE || !player.isPlaying) {
      if (!isGainRamping && !pausedViaSmoothRamp && activeDeckLogicalGain != 1f) {
        activeDeckLogicalGain = 1f
        syncDeckVolumes()
      }
      if (preppedTargetKey != null && transitionMode == TransitionMode.NONE) {
        standby.player.stop()
        standby.player.clearMediaItems()
        preppedTargetKey = null
      }
      return
    }

    val duration = player.duration
    val position = player.currentPosition
    val nextIndex = player.nextMediaItemIndex
    val hasNext =
      nextIndex != C.INDEX_UNSET &&
        !(player.repeatMode == Player.REPEAT_MODE_ONE && nextIndex == player.currentMediaItemIndex)

    val effectiveFadeMs =
      GaplessPlaybackEngine.computeTransitionFadeMsExact(
        crossfadeEnabled = settings.crossfadeEnabled,
        crossfadeDurationMs = settings.crossfadeDurationMs,
        gaplessEnabled = settings.gaplessEnabled,
        trackDurationMs = duration,
      )
    if (!hasNext || effectiveFadeMs <= 0L) {
      if (!isGainRamping && !pausedViaSmoothRamp && activeDeckLogicalGain != 1f) {
        activeDeckLogicalGain = 1f
        syncDeckVolumes()
      }
      return
    }

    val remaining = duration - position
    val nextItem = player.getMediaItemAt(nextIndex)
    val targetKey =
      "${player.currentMediaItemIndex}_${nextIndex}_${nextItem.mediaId}_${settings.gaplessEnabled}_${player.repeatMode}_${player.shuffleModeEnabled}"

    if (remaining <= effectiveFadeMs + 2500L && preppedTargetKey != targetKey) {
      prepareStandbyDeck(
        active = active,
        standby = standby,
        nextIndex = nextIndex,
        targetKey = targetKey,
        gaplessEnabled = settings.gaplessEnabled,
      )
    }

    if (
      GaplessPlaybackEngine.shouldTriggerTransition(
        isPlaying = player.isPlaying,
        crossfadeEnabled = settings.crossfadeEnabled,
        gaplessEnabled = settings.gaplessEnabled,
        positionMs = position,
        durationMs = duration,
        effectiveFadeMs = effectiveFadeMs,
        hasNextTrack = hasNext,
      )
    ) {
      if (preppedTargetKey != targetKey) {
        prepareStandbyDeck(
          active = active,
          standby = standby,
          nextIndex = nextIndex,
          targetKey = targetKey,
          gaplessEnabled = settings.gaplessEnabled,
        )
      }
      beginCrossfadeTransition(
        outgoing = active,
        incoming = standby,
        effectiveFadeMs = effectiveFadeMs,
        fromTitle = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty(),
        toTitle = nextItem.mediaMetadata.title?.toString().orEmpty(),
        publishTelemetry = transitionMode == TransitionMode.FULL_CROSSFADE,
        isManualTransition = false,
      )
    }
  }

  private fun prepareStandbyDeck(
    active: PlaybackDeck,
    standby: PlaybackDeck,
    nextIndex: Int,
    targetKey: String,
    gaplessEnabled: Boolean,
  ) {
    val count = active.player.mediaItemCount
    if (nextIndex !in 0 until count) return
    val items = (0 until count).map { active.player.getMediaItemAt(it) }
    standby.player.setAudioAttributes(audioAttributes, false)
    standby.player.skipSilenceEnabled = gaplessEnabled
    standby.player.playWhenReady = false
    standby.player.repeatMode = active.player.repeatMode
    standby.player.shuffleModeEnabled = active.player.shuffleModeEnabled
    standby.player.volume = 0f
    standby.player.setMediaItems(items, nextIndex, 0L)
    standby.player.setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(items.size))
    standby.player.prepare()
    preppedTargetKey = targetKey
  }

  private fun beginCrossfadeTransition(
    outgoing: PlaybackDeck,
    incoming: PlaybackDeck,
    effectiveFadeMs: Long,
    fromTitle: String,
    toTitle: String,
    publishTelemetry: Boolean,
    isManualTransition: Boolean,
  ) {
    cancelPauseResumeRamp(restoreVolume = false)
    pausedViaSmoothRamp = false
    activeFadeJob?.cancel()
    preppedTargetKey = null

    val focusGranted = audioFocusCoordinator.requestFocusForPlayback(latestSettings.audioFocusPolicy)
    if (!focusGranted && latestSettings.audioFocusPolicy != AudioFocusPolicy.CONCURRENT_MIX) {
      outgoing.player.pause()
      return
    }

    isCrossfading = true
    fadingOutDeck = outgoing
    val activeCurve = latestSettings.crossfadeCurve

    // Keep handleAudioFocus = false on both ExoPlayers; Media3AudioFocusCoordinator owns unified focus
    outgoing.player.setAudioAttributes(audioAttributes, false)
    incoming.player.setAudioAttributes(audioAttributes, false)
    incoming.player.skipSilenceEnabled = latestSettings.gaplessEnabled

    outgoingDeckLogicalGain = 1f
    activeDeckLogicalGain = 0f
    activeDeck = incoming
    syncDeckVolumes()
    incoming.player.play()

    outgoing.fxManager.isTelemetryActive = false
    incoming.fxManager.isTelemetryActive = true
    incoming.player.currentMediaItem?.let { item ->
      AudioStreamStatsTelemetry.resetForTrack(
        trackId = item.mediaId,
        uriString = item.localConfiguration?.uri?.toString(),
      )
      publishExoAudioFormat(incoming, incoming.player.audioFormat)
      probeMetadataBitrateIfMissing(
        trackId = item.mediaId,
        uri = item.localConfiguration?.uri,
        format = incoming.player.audioFormat,
      )
    }
    incoming.fxManager.attachToSession(incoming.player.audioSessionId)
    applyAudioFxToDeck(incoming, latestSettings)
    incoming.fxManager.publishTelemetry()

    mediaSession?.setPlayer(incoming.sessionPlayer)
    pushWidget()

    activeFadeJob =
      serviceScope.launch {
        val startMs = SystemClock.elapsedRealtime()
        try {
          while (isActive) {
            val elapsed = SystemClock.elapsedRealtime() - startMs
            val t = (elapsed.toFloat() / effectiveFadeMs.toFloat()).coerceIn(0f, 1f)
            outgoingDeckLogicalGain = CrossfadeMath.outgoingGain(t, activeCurve)
            activeDeckLogicalGain = CrossfadeMath.incomingGain(t, activeCurve)
            syncDeckVolumes()
            if (publishTelemetry) {
              CrossfadeTelemetry.update(
                CrossfadeStatus(
                  isCrossfading = t < 1f,
                  progress = t,
                  fromTitle = fromTitle,
                  toTitle = toTitle,
                  curve = activeCurve,
                  isManualTransition = isManualTransition,
                ),
              )
            }
            if (t >= 1f) break
            delay(24L)
          }
        } finally {
          outgoingDeckLogicalGain = 0f
          activeDeckLogicalGain = 1f
          outgoing.player.volume = 0f
          outgoing.player.pause()
          outgoing.player.stop()
          outgoing.player.clearMediaItems()
          fadingOutDeck = null
          isCrossfading = false
          syncDeckVolumes()
          CrossfadeTelemetry.clear()
        }
      }
  }

  private fun cancelActiveCrossfadeAndResetStandby(restoreVolume: Boolean = true) {
    activeFadeJob?.cancel()
    activeFadeJob = null
    outgoingDeckLogicalGain = 0f
    fadingOutDeck?.let { out ->
      out.player.volume = 0f
      out.player.pause()
      out.player.stop()
      out.player.clearMediaItems()
    }
    fadingOutDeck = null
    if (restoreVolume) {
      activeDeckLogicalGain = 1f
      syncDeckVolumes()
    }
    isCrossfading = false
    preppedTargetKey = null
    CrossfadeTelemetry.clear()
  }

  private fun applyAudioFxToDeck(deck: PlaybackDeck, settings: PlayerSettings) {
    val isActiveOrReady = deck === activeDeck || deck.player.playbackState != Player.STATE_IDLE
    if (isActiveOrReady) {
      deck.fxManager.attachToSession(deck.player.audioSessionId)
    }
    // 순수 음질 모드: EQ·베이스·가상 서라운드·리버브를 모두 끄고 원음 그대로 내보낸다
    val pure = getSharedPreferences("audio_quality", Context.MODE_PRIVATE).getBoolean("pure", false)
    val fxOn = settings.eqEnabled && !pure
    val auxEffectInfo =
      deck.fxManager.applySettings(
        enabled = fxOn,
        bands10 = settings.customBands10,
        bassStrength = settings.bassBoost,
        virtualizerStrength = settings.virtualizer,
        reverbIndex = settings.reverbIndex,
        useHardwareEq = deck.floatOut,
      )
    deck.eqProcessor.updateEq(
      enabled = fxOn,
      bands10 = settings.customBands10,
      virtualizerStrength = if (deck.fxManager.hasHardwareVirtualizer) 0 else settings.virtualizer,
      reverbIndex = if (deck.fxManager.hasHardwareReverb) 0 else settings.reverbIndex,
      bassStrength = settings.bassBoost,
    )
    if (auxEffectInfo.effectId != AuxEffectInfo.NO_AUX_EFFECT_ID) {
      deck.player.setAuxEffectInfo(auxEffectInfo)
    } else {
      deck.player.clearAuxEffectInfo()
    }
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  private var widgetJob: kotlinx.coroutines.Job? = null

  private fun pushWidget() {
    val state = com.example.widget.HeraWidget.stateOf(mediaSession?.player ?: return)
    widgetJob?.cancel()
    widgetJob =
      serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        com.example.widget.HeraWidget.publish(this@MacAmpPlaybackService, state)
      }
  }

  override fun onDestroy() {
    servicePrefsListener?.let {
      getSharedPreferences("service_prefs", Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it)
      getSharedPreferences("audio_quality", Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(it)
    }
    shakeController?.release()
    runCatching { unregisterReceiver(becomingNoisyReceiver) }
    crossfadeMonitorJob?.cancel()
    activeFadeJob?.cancel()
    gainRampJob?.cancel()
    audioFocusCoordinator.release()
    CrossfadeTelemetry.clear()
    GainRampTelemetry.clear()
    AudioStreamStatsTelemetry.clear()
    VisualizerTelemetry.reset()
    deckA.fxManager.release()
    deckB.fxManager.release()
    mediaSession?.run {
      release()
      mediaSession = null
    }
    deckA.player.release()
    deckB.player.release()
    serviceScope.cancel()
    super.onDestroy()
  }
}
