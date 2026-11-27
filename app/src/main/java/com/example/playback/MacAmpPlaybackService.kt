package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MacAmpPlaybackService : MediaSessionService() {
  private var mediaSession: MediaSession? = null
  private var player: ExoPlayer? = null
  private val audioFxManager = AudioFxManager()
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private var pauseOnDisconnectEnabled = true

  private val becomingNoisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && pauseOnDisconnectEnabled) {
          player?.pause()
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    val audioAttributes =
      AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    val exoPlayer =
      ExoPlayer.Builder(this)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(false)
        .build()
        .apply {
          addListener(
            object : Player.Listener {
              override fun onAudioSessionIdChanged(audioSessionId: Int) {
                audioFxManager.attachToSession(audioSessionId)
              }
            },
          )
        }

    player = exoPlayer
    mediaSession = MediaSession.Builder(this, exoPlayer).build()
    registerReceiver(becomingNoisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))

    val settingsStore = SettingsStore(this)
    serviceScope.launch {
      settingsStore.settingsFlow.collectLatest { settings ->
        pauseOnDisconnectEnabled = settings.pauseOnDisconnect
        exoPlayer.setAudioAttributes(audioAttributes, !settings.concurrentPlayback)
        audioFxManager.attachToSession(exoPlayer.audioSessionId)
        audioFxManager.applySettings(
          enabled = settings.eqEnabled,
          bands10 = settings.customBands10,
          bassStrength = settings.bassBoost,
          virtualizerStrength = settings.virtualizer,
          reverbIndex = settings.reverbIndex,
        )
      }
    }
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

  override fun onDestroy() {
    runCatching { unregisterReceiver(becomingNoisyReceiver) }
    audioFxManager.release()
    mediaSession?.run {
      player.release()
      release()
      mediaSession = null
    }
    serviceScope.cancel()
    super.onDestroy()
  }
}
