package com.example.playback

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.util.UnstableApi
import com.example.model.AudioFocusPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class AudioFocusState {
  IDLE,
  FOCUSED,
  DUCKED,
  PAUSED_TRANSIENT,
  PAUSED_PERMANENT,
  CONCURRENT_MIX,
}

data class AudioFocusStatus(
  val policy: AudioFocusPolicy = AudioFocusPolicy.PAUSE_AND_DUCK,
  val state: AudioFocusState = AudioFocusState.IDLE,
  val focusGainMultiplier: Float = 1f,
  val audioUsageLabel: String = "USAGE_MEDIA · MUSIC",
)

object AudioFocusTelemetry {
  private val _status = MutableStateFlow(AudioFocusStatus())
  val status: StateFlow<AudioFocusStatus> = _status.asStateFlow()

  fun update(status: AudioFocusStatus) {
    _status.value = status
  }

  fun clear() {
    _status.value = AudioFocusStatus()
  }
}

data class AudioFocusReaction(
  val nextState: AudioFocusState,
  val targetGainMultiplier: Float,
  val shouldPause: Boolean,
  val shouldResume: Boolean,
  val pausedByTransientLoss: Boolean,
  val shouldAbandonFocus: Boolean,
)

/**
 * Pure decision engine mapping Android AudioManager focus callbacks and [AudioFocusPolicy]
 * into concrete playback & ducking reactions for Media3 dual-deck playback.
 */
object AudioFocusDecisionEngine {
  const val FOCUS_GAIN = 1
  const val FOCUS_LOSS = -1
  const val FOCUS_LOSS_TRANSIENT = -2
  const val FOCUS_LOSS_TRANSIENT_CAN_DUCK = -3
  const val DUCK_VOLUME_MULTIPLIER = 0.25f

  fun evaluateFocusChange(
    policy: AudioFocusPolicy,
    focusChange: Int,
    isPlayingOrCrossfading: Boolean,
    pausedByTransientLoss: Boolean,
  ): AudioFocusReaction {
    if (policy == AudioFocusPolicy.CONCURRENT_MIX) {
      return AudioFocusReaction(
        nextState = AudioFocusState.CONCURRENT_MIX,
        targetGainMultiplier = 1f,
        shouldPause = false,
        shouldResume = false,
        pausedByTransientLoss = false,
        shouldAbandonFocus = true,
      )
    }

    return when (focusChange) {
      FOCUS_GAIN ->
        AudioFocusReaction(
          nextState = AudioFocusState.FOCUSED,
          targetGainMultiplier = 1f,
          shouldPause = false,
          shouldResume = pausedByTransientLoss,
          pausedByTransientLoss = false,
          shouldAbandonFocus = false,
        )

      FOCUS_LOSS_TRANSIENT_CAN_DUCK ->
        if (policy == AudioFocusPolicy.PAUSE_ON_ALL) {
          AudioFocusReaction(
            nextState = AudioFocusState.PAUSED_TRANSIENT,
            targetGainMultiplier = 1f,
            shouldPause = isPlayingOrCrossfading,
            shouldResume = false,
            pausedByTransientLoss = isPlayingOrCrossfading || pausedByTransientLoss,
            shouldAbandonFocus = false,
          )
        } else {
          AudioFocusReaction(
            nextState = AudioFocusState.DUCKED,
            targetGainMultiplier = DUCK_VOLUME_MULTIPLIER,
            shouldPause = false,
            shouldResume = false,
            pausedByTransientLoss = pausedByTransientLoss,
            shouldAbandonFocus = false,
          )
        }

      FOCUS_LOSS_TRANSIENT ->
        AudioFocusReaction(
          nextState = AudioFocusState.PAUSED_TRANSIENT,
          targetGainMultiplier = 1f,
          shouldPause = isPlayingOrCrossfading,
          shouldResume = false,
          pausedByTransientLoss = isPlayingOrCrossfading || pausedByTransientLoss,
          shouldAbandonFocus = false,
        )

      FOCUS_LOSS ->
        AudioFocusReaction(
          nextState = AudioFocusState.PAUSED_PERMANENT,
          targetGainMultiplier = 1f,
          shouldPause = true,
          shouldResume = false,
          pausedByTransientLoss = false,
          shouldAbandonFocus = true,
        )

      else ->
        AudioFocusReaction(
          nextState = AudioFocusState.FOCUSED,
          targetGainMultiplier = 1f,
          shouldPause = false,
          shouldResume = false,
          pausedByTransientLoss = pausedByTransientLoss,
          shouldAbandonFocus = false,
        )
    }
  }
}

/**
 * Coordinates a single system AudioFocusRequest using Media3 [AudioAttributes] across both
 * crossfade ExoPlayer decks, preventing focus churn during track handoffs and keeping
 * ducking/transient pauses synchronized across outgoing & incoming decks.
 */
@OptIn(UnstableApi::class)
class Media3AudioFocusCoordinator(
  context: Context,
  private val audioAttributes: AudioAttributes,
  private val scope: CoroutineScope,
  private val isPlaybackActive: () -> Boolean,
  private val onPauseForFocusLoss: (permanent: Boolean) -> Unit,
  private val onResumeFromTransientLoss: () -> Unit,
  private val onFocusMultiplierChanged: (Float) -> Unit,
) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

  private var currentPolicy: AudioFocusPolicy = AudioFocusPolicy.PAUSE_AND_DUCK
  private var currentState: AudioFocusState = AudioFocusState.IDLE
  private var hasAudioFocus: Boolean = false
  private var pausedByTransientLoss: Boolean = false
  private var currentMultiplier: Float = 1f
  private var multiplierRampJob: Job? = null
  private var activeFocusRequest: AudioFocusRequest? = null

  private val focusChangeListener =
    AudioManager.OnAudioFocusChangeListener { focusChange ->
      scope.launch {
        handleFocusChange(focusChange)
      }
    }

  fun currentFocusMultiplier(): Float = currentMultiplier

  fun isPausedByTransientLoss(): Boolean = pausedByTransientLoss

  fun requestFocusForPlayback(policy: AudioFocusPolicy): Boolean {
    currentPolicy = policy
    pausedByTransientLoss = false

    if (policy == AudioFocusPolicy.CONCURRENT_MIX) {
      abandonPlatformFocus()
      animateMultiplierTo(1f)
      currentState = AudioFocusState.CONCURRENT_MIX
      publishTelemetry()
      return true
    }

    if (hasAudioFocus) {
      animateMultiplierTo(1f)
      currentState = AudioFocusState.FOCUSED
      publishTelemetry()
      return true
    }

    val manager = audioManager
    if (manager == null) {
      hasAudioFocus = true
      currentState = AudioFocusState.FOCUSED
      publishTelemetry()
      return true
    }

    val result = requestPlatformFocus(manager, policy)
    val granted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    hasAudioFocus = granted
    if (granted) {
      animateMultiplierTo(1f)
      currentState = AudioFocusState.FOCUSED
    } else {
      currentState = AudioFocusState.IDLE
    }
    publishTelemetry()
    return granted
  }

  fun updatePolicy(policy: AudioFocusPolicy, activelyPlaying: Boolean) {
    val policyChanged = currentPolicy != policy
    currentPolicy = policy

    if (policy == AudioFocusPolicy.CONCURRENT_MIX) {
      val wasTransientPaused = pausedByTransientLoss
      pausedByTransientLoss = false
      abandonPlatformFocus()
      animateMultiplierTo(1f)
      currentState = AudioFocusState.CONCURRENT_MIX
      publishTelemetry()
      if (wasTransientPaused) {
        onResumeFromTransientLoss()
      }
      return
    }

    if (activelyPlaying) {
      if (!hasAudioFocus || policyChanged) {
        abandonPlatformFocus()
        val granted = requestFocusForPlayback(policy)
        if (!granted) {
          onPauseForFocusLoss(true)
        }
      } else {
        publishTelemetry()
      }
    } else if (currentState == AudioFocusState.CONCURRENT_MIX) {
      currentState = AudioFocusState.IDLE
      publishTelemetry()
    } else {
      publishTelemetry()
    }
  }

  fun onManualPause() {
    pausedByTransientLoss = false
    animateMultiplierTo(1f)
    if (currentPolicy == AudioFocusPolicy.CONCURRENT_MIX) {
      currentState = AudioFocusState.CONCURRENT_MIX
    } else if (!hasAudioFocus) {
      currentState = AudioFocusState.IDLE
    }
    publishTelemetry()
  }

  fun abandonFocus() {
    pausedByTransientLoss = false
    abandonPlatformFocus()
    animateMultiplierTo(1f)
    currentState =
      if (currentPolicy == AudioFocusPolicy.CONCURRENT_MIX) AudioFocusState.CONCURRENT_MIX
      else AudioFocusState.IDLE
    publishTelemetry()
  }

  fun release() {
    multiplierRampJob?.cancel()
    multiplierRampJob = null
    abandonPlatformFocus()
    pausedByTransientLoss = false
    currentMultiplier = 1f
    AudioFocusTelemetry.clear()
  }

  private fun handleFocusChange(focusChange: Int) {
    val reaction =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = currentPolicy,
        focusChange = focusChange,
        isPlayingOrCrossfading = isPlaybackActive(),
        pausedByTransientLoss = pausedByTransientLoss,
      )

    currentState = reaction.nextState
    pausedByTransientLoss = reaction.pausedByTransientLoss
    if (reaction.shouldAbandonFocus) {
      abandonPlatformFocus()
    } else if (focusChange == AudioFocusDecisionEngine.FOCUS_GAIN) {
      hasAudioFocus = true
    }

    animateMultiplierTo(reaction.targetGainMultiplier)
    publishTelemetry()

    if (reaction.shouldPause) {
      onPauseForFocusLoss(focusChange == AudioFocusDecisionEngine.FOCUS_LOSS)
    } else if (reaction.shouldResume) {
      onResumeFromTransientLoss()
    }
  }

  private fun requestPlatformFocus(manager: AudioManager, policy: AudioFocusPolicy): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val platformAttrs = audioAttributes.audioAttributesV21.audioAttributes
      val request =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
          .setAudioAttributes(platformAttrs)
          .setWillPauseWhenDucked(policy == AudioFocusPolicy.PAUSE_ON_ALL)
          .setAcceptsDelayedFocusGain(false)
          .setOnAudioFocusChangeListener(focusChangeListener)
          .build()
      activeFocusRequest = request
      manager.requestAudioFocus(request)
    } else {
      @Suppress("DEPRECATION")
      manager.requestAudioFocus(
        focusChangeListener,
        AudioManager.STREAM_MUSIC,
        AudioManager.AUDIOFOCUS_GAIN,
      )
    }
  }

  private fun abandonPlatformFocus() {
    val manager = audioManager
    if (manager != null) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        activeFocusRequest?.let { req ->
          runCatching { manager.abandonAudioFocusRequest(req) }
        }
        activeFocusRequest = null
      } else {
        @Suppress("DEPRECATION")
        runCatching { manager.abandonAudioFocus(focusChangeListener) }
      }
    }
    hasAudioFocus = false
  }

  private fun animateMultiplierTo(target: Float) {
    val clampedTarget = target.coerceIn(0f, 1f)
    if (kotlin.math.abs(currentMultiplier - clampedTarget) < 0.01f) {
      multiplierRampJob?.cancel()
      multiplierRampJob = null
      currentMultiplier = clampedTarget
      onFocusMultiplierChanged(clampedTarget)
      publishTelemetry()
      return
    }
    multiplierRampJob?.cancel()
    val startVal = currentMultiplier
    val durationMs = 180L
    multiplierRampJob =
      scope.launch {
        val startMs = SystemClock.elapsedRealtime()
        while (isActive) {
          val elapsed = SystemClock.elapsedRealtime() - startMs
          val p = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
          currentMultiplier = startVal + (clampedTarget - startVal) * p
          onFocusMultiplierChanged(currentMultiplier)
          if (p >= 1f) break
          delay(16L)
        }
        currentMultiplier = clampedTarget
        onFocusMultiplierChanged(clampedTarget)
        multiplierRampJob = null
        publishTelemetry()
      }
  }

  private fun publishTelemetry() {
    AudioFocusTelemetry.update(
      AudioFocusStatus(
        policy = currentPolicy,
        state = currentState,
        focusGainMultiplier = currentMultiplier,
      ),
    )
  }
}
