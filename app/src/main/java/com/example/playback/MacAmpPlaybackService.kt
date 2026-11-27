package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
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
  )

  private var mediaSession: MediaSession? = null
  private lateinit var deckA: PlaybackDeck
  private lateinit var deckB: PlaybackDeck
  private lateinit var activeDeck: PlaybackDeck
  private var fadingOutDeck: PlaybackDeck? = null

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var crossfadeMonitorJob: Job? = null
  private var activeFadeJob: Job? = null
  private var isCrossfading: Boolean = false
  private var preppedTargetKey: String? = null

  private var pauseOnDisconnectEnabled = true
  private var latestSettings = PlayerSettings()

  private val audioAttributes =
    AudioAttributes.Builder()
      .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
      .setUsage(C.USAGE_MEDIA)
      .build()

  private val becomingNoisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && pauseOnDisconnectEnabled) {
          cancelActiveCrossfadeAndResetStandby()
          activeDeck.player.pause()
        }
      }
    }

  private fun standbyDeck(): PlaybackDeck = if (activeDeck === deckA) deckB else deckA

  private fun createDeck(id: String, initialTelemetryActive: Boolean): PlaybackDeck {
    val eqProcessor =
      Media3EqualizerAudioProcessor { sampleRateHz, channelCount, active ->
        if (::activeDeck.isInitialized && activeDeck.id == id) {
          AudioFxTelemetry.updateProcessorFormat(sampleRateHz, channelCount, active)
        }
      }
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
          addListener(
            object : Player.Listener {
              override fun onAudioSessionIdChanged(audioSessionId: Int) {
                fxManager.attachToSession(audioSessionId)
                applyAudioFxToDeck(deck, latestSettings)
              }

              override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                  fxManager.attachToSession(audioSessionId)
                  applyAudioFxToDeck(deck, latestSettings)
                }
              }

              override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (::activeDeck.isInitialized && activeDeck === deck && !isPlaying && isCrossfading) {
                  cancelActiveCrossfadeAndResetStandby()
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
    return deck
  }

  override fun onCreate() {
    super.onCreate()
    deckA = createDeck(id = "deck_a", initialTelemetryActive = true)
    deckB = createDeck(id = "deck_b", initialTelemetryActive = false)
    activeDeck = deckA

    mediaSession = MediaSession.Builder(this, activeDeck.player).build()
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
          if (!isCrossfading) {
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
      if (player.volume != 1f) player.volume = 1f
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
      if (player.volume != 1f) player.volume = 1f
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
    incoming.fxManager.attachToSession(incoming.player.audioSessionId)
    applyAudioFxToDeck(incoming, latestSettings)
    incoming.fxManager.publishTelemetry()

    mediaSession?.setPlayer(incoming.player)

    activeFadeJob =
      serviceScope.launch {
        val startMs = android.os.SystemClock.elapsedRealtime()
        try {
          while (isActive) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - startMs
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

  private fun cancelActiveCrossfadeAndResetStandby() {
    activeFadeJob?.cancel()
    activeFadeJob = null
    fadingOutDeck?.let { out ->
      out.player.volume = 0f
      out.player.pause()
      out.player.stop()
      out.player.clearMediaItems()
    }
    fadingOutDeck = null
    activeDeck.player.volume = 1f
    isCrossfading = false
    preppedTargetKey = null
    CrossfadeTelemetry.clear()
  }

  private fun applyAudioFxToDeck(deck: PlaybackDeck, settings: PlayerSettings) {
    deck.fxManager.attachToSession(deck.player.audioSessionId)
    deck.eqProcessor.updateEq(
      enabled = settings.eqEnabled,
      bands10 = settings.customBands10,
    )
    val auxEffectInfo =
      deck.fxManager.applySettings(
        enabled = settings.eqEnabled,
        bands10 = settings.customBands10,
        bassStrength = settings.bassBoost,
        virtualizerStrength = settings.virtualizer,
        reverbIndex = settings.reverbIndex,
        useHardwareEq = false,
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
    CrossfadeTelemetry.clear()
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
