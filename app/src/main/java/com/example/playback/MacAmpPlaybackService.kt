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
  }

  private inner class MacAmpSessionPlayer(
    private val deck: PlaybackDeck,
  ) : ForwardingPlayer(deck.player) {
    override fun pause() {
      handlePauseRequest(deck)
    }

    override fun play() {
      handleResumeRequest(deck)
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
      if (playWhenReady) {
        handleResumeRequest(deck)
      } else {
        handlePauseRequest(deck)
      }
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
  private var crossfadeMonitorJob: Job? = null
  private var activeFadeJob: Job? = null
  private var gainRampJob: Job? = null
  private var isCrossfading: Boolean = false
  private var activeRampPhase: GainRampPhase = GainRampPhase.IDLE
  private var pausedViaSmoothRamp: Boolean = false
  private var justReplacedQueue: Boolean = false
  private var preppedTargetKey: String? = null

  private var pauseOnDisconnectEnabled = true
  private var latestSettings = PlayerSettings()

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
          cancelPauseResumeRamp(restoreVolume = true)
          cancelActiveCrossfadeAndResetStandby()
          activeDeck.player.pause()
        }
      }
    }

  private fun standbyDeck(): PlaybackDeck = if (activeDeck === deckA) deckB else deckA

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
      )
    val fxManager = AudioFxManager(isTelemetryActive = initialTelemetryActive)
    val renderersFactory =
      object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(
          context: Context,
          enableFloatOutput: Boolean,
          enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink {
          return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(eqProcessor))
            .build()
        }
      }

    lateinit var deck: PlaybackDeck
    val exoPlayer =
      ExoPlayer.Builder(this, renderersFactory)
        .setAudioAttributes(audioAttributes, initialTelemetryActive)
        .setHandleAudioBecomingNoisy(false)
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
                  if (!isCrossfading && !isGainRamping && volume != 1f) {
                    volume = 1f
                  }
                }
              }

              override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (::activeDeck.isInitialized && activeDeck === deck) {
                  AudioStreamStatsTelemetry.updatePlaying(isPlaying)
                  if (!isPlaying && isCrossfading) {
                    cancelActiveCrossfadeAndResetStandby()
                  }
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

              override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                setShuffleOrder(ShuffleOrder.UnshuffledShuffleOrder(mediaItemCount))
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
    cancelPauseResumeRamp(restoreVolume = true)
  }

  private fun handlePauseRequest(deck: PlaybackDeck) {
    if (deck !== activeDeck) {
      deck.player.pause()
      return
    }
    justReplacedQueue = false

    if (isCrossfading) {
      cancelActiveCrossfadeAndResetStandby(restoreVolume = false)
      if (!latestSettings.pauseResumeFadeEnabled) {
        deck.player.volume = 1f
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

    if (justReplacedQueue) {
      justReplacedQueue = false
      pausedViaSmoothRamp = false
      cancelPauseResumeRamp(restoreVolume = true)
      deck.player.play()
      return
    }

    if (!latestSettings.pauseResumeFadeEnabled) {
      pausedViaSmoothRamp = false
      cancelPauseResumeRamp(restoreVolume = true)
      deck.player.play()
      return
    }

    if (activeRampPhase == GainRampPhase.RAMPING_UP) {
      return
    }

    if (pausedViaSmoothRamp || !deck.player.playWhenReady || activeRampPhase == GainRampPhase.RAMPING_DOWN) {
      startResumeGainRamp(deck)
    } else {
      if (!isCrossfading && deck.player.volume != 1f) {
        deck.player.volume = 1f
      }
      deck.player.play()
    }
  }

  private fun startPauseGainRamp(deck: PlaybackDeck) {
    gainRampJob?.cancel()
    val startGain = deck.player.volume.coerceIn(0f, 1f)
    val durationMs =
      PauseResumeGainRampMath.scaledDurationMs(
        configuredDurationMs = latestSettings.pauseRampDurationMs,
        currentGain = startGain,
        targetGain = 0f,
      )
    if (durationMs <= 0L || startGain <= 0.01f) {
      deck.player.volume = 0f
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
          deck.player.volume = gain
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
          deck.player.volume = 0f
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
        deck.player.volume.coerceIn(0f, 1f)
      } else {
        0f
      }

    pausedViaSmoothRamp = false
    deck.player.volume = startGain
    deck.player.play()

    val durationMs =
      PauseResumeGainRampMath.scaledDurationMs(
        configuredDurationMs = latestSettings.resumeRampDurationMs,
        currentGain = startGain,
        targetGain = 1f,
      )
    if (durationMs <= 0L || startGain >= 0.99f) {
      deck.player.volume = 1f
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
          deck.player.volume = gain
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
          deck.player.volume = 1f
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
      activeDeck.player.volume = 1f
    }
  }

  override fun onCreate() {
    super.onCreate()
    deckA = createDeck(id = "deck_a", initialTelemetryActive = true)
    deckB = createDeck(id = "deck_b", initialTelemetryActive = false)
    activeDeck = deckA

    mediaSession = MediaSession.Builder(this, activeDeck.sessionPlayer).build()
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

        activeDeck.player.setAudioAttributes(audioAttributes, !settings.concurrentPlayback)
        standbyDeck().player.setAudioAttributes(audioAttributes, false)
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
      if (!isGainRamping && !pausedViaSmoothRamp && player.volume != 1f) {
        player.volume = 1f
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
      if (!isGainRamping && !pausedViaSmoothRamp && player.volume != 1f) {
        player.volume = 1f
      }
      return
    }

    val remaining = duration - position
    val nextItem = player.getMediaItemAt(nextIndex)
    val targetKey = "${player.currentMediaItemIndex}_${nextIndex}_${nextItem.mediaId}_${settings.gaplessEnabled}"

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
  ) {
    cancelPauseResumeRamp(restoreVolume = false)
    pausedViaSmoothRamp = false
    activeFadeJob?.cancel()
    isCrossfading = true
    preppedTargetKey = null
    fadingOutDeck = outgoing

    // Transfer audio focus & session ownership cleanly to incoming deck before starting playback
    outgoing.player.setAudioAttributes(audioAttributes, false)
    incoming.player.setAudioAttributes(audioAttributes, !latestSettings.concurrentPlayback)
    incoming.player.skipSilenceEnabled = latestSettings.gaplessEnabled
    incoming.player.volume = 0f
    incoming.player.play()

    outgoing.fxManager.isTelemetryActive = false
    incoming.fxManager.isTelemetryActive = true
    activeDeck = incoming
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

    activeFadeJob =
      serviceScope.launch {
        val startMs = SystemClock.elapsedRealtime()
        try {
          while (isActive) {
            val elapsed = SystemClock.elapsedRealtime() - startMs
            val t = (elapsed.toFloat() / effectiveFadeMs.toFloat()).coerceIn(0f, 1f)
            outgoing.player.volume = CrossfadeMath.outgoingGain(t)
            incoming.player.volume = CrossfadeMath.incomingGain(t)
            if (publishTelemetry) {
              CrossfadeTelemetry.update(
                CrossfadeStatus(
                  isCrossfading = t < 1f,
                  progress = t,
                  fromTitle = fromTitle,
                  toTitle = toTitle,
                ),
              )
            }
            if (t >= 1f) break
            delay(24L)
          }
        } finally {
          outgoing.player.volume = 0f
          outgoing.player.pause()
          outgoing.player.stop()
          outgoing.player.clearMediaItems()
          incoming.player.volume = 1f
          fadingOutDeck = null
          isCrossfading = false
          CrossfadeTelemetry.clear()
        }
      }
  }

  private fun cancelActiveCrossfadeAndResetStandby(restoreVolume: Boolean = true) {
    activeFadeJob?.cancel()
    activeFadeJob = null
    fadingOutDeck?.let { out ->
      out.player.volume = 0f
      out.player.pause()
      out.player.stop()
      out.player.clearMediaItems()
    }
    fadingOutDeck = null
    if (restoreVolume) {
      activeDeck.player.volume = 1f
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
    val auxEffectInfo =
      deck.fxManager.applySettings(
        enabled = settings.eqEnabled,
        bands10 = settings.customBands10,
        bassStrength = settings.bassBoost,
        virtualizerStrength = settings.virtualizer,
        reverbIndex = settings.reverbIndex,
        useHardwareEq = false,
      )
    deck.eqProcessor.updateEq(
      enabled = settings.eqEnabled,
      bands10 = settings.customBands10,
      virtualizerStrength = if (deck.fxManager.hasHardwareVirtualizer) 0 else settings.virtualizer,
      reverbIndex = if (deck.fxManager.hasHardwareReverb) 0 else settings.reverbIndex,
    )
    if (auxEffectInfo.effectId != AuxEffectInfo.NO_AUX_EFFECT_ID) {
      deck.player.setAuxEffectInfo(auxEffectInfo)
    } else {
      deck.player.clearAuxEffectInfo()
    }
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onDestroy() {
    runCatching { unregisterReceiver(becomingNoisyReceiver) }
    crossfadeMonitorJob?.cancel()
    activeFadeJob?.cancel()
    gainRampJob?.cancel()
    CrossfadeTelemetry.clear()
    GainRampTelemetry.clear()
    AudioStreamStatsTelemetry.clear()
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
