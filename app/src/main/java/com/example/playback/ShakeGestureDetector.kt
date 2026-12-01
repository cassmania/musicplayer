package com.example.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.SeekHapticCue
import com.example.ui.components.dispatchSeekHaptic
import kotlin.math.sqrt

/**
 * Pure Kotlin accelerometer shake state machine.
 * Normalizes acceleration by Earth's gravity and requires consecutive high-G peaks within
 * a short gesture window followed by a cooldown to prevent false triggers or multi-skips.
 */
class ShakeDetectorStateMachine(
  private val gThreshold: Float = DEFAULT_G_THRESHOLD,
  private val minPeakSpacingMs: Long = DEFAULT_MIN_PEAK_SPACING_MS,
  private val windowMs: Long = DEFAULT_WINDOW_MS,
  private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
  private val requiredPeaks: Int = DEFAULT_REQUIRED_PEAKS,
) {
  companion object {
    const val GRAVITY_EARTH = 9.80665f
    const val DEFAULT_G_THRESHOLD = 2.25f
    const val DEFAULT_MIN_PEAK_SPACING_MS = 80L
    const val DEFAULT_WINDOW_MS = 650L
    const val DEFAULT_COOLDOWN_MS = 1200L
    const val DEFAULT_REQUIRED_PEAKS = 2

    fun computeNormalizedGForce(ax: Float, ay: Float, az: Float): Float {
      val gx = ax / GRAVITY_EARTH
      val gy = ay / GRAVITY_EARTH
      val gz = az / GRAVITY_EARTH
      return sqrt(gx * gx + gy * gy + gz * gz)
    }
  }

  private var peakCount: Int = 0
  private var lastPeakMs: Long = 0L
  private var lastTriggerMs: Long = Long.MIN_VALUE / 2

  fun onAccelerometerSample(ax: Float, ay: Float, az: Float, timestampMs: Long): Boolean {
    if (timestampMs - lastTriggerMs < cooldownMs) {
      return false
    }
    val gForce = computeNormalizedGForce(ax, ay, az)
    if (gForce < gThreshold) {
      if (lastPeakMs > 0L && timestampMs - lastPeakMs > windowMs) {
        peakCount = 0
        lastPeakMs = 0L
      }
      return false
    }

    if (lastPeakMs == 0L || timestampMs - lastPeakMs > windowMs) {
      peakCount = 1
      lastPeakMs = timestampMs
    } else if (timestampMs - lastPeakMs >= minPeakSpacingMs) {
      peakCount += 1
      lastPeakMs = timestampMs
    }

    if (peakCount >= requiredPeaks) {
      peakCount = 0
      lastPeakMs = 0L
      lastTriggerMs = timestampMs
      return true
    }
    return false
  }

  fun reset() {
    peakCount = 0
    lastPeakMs = 0L
  }
}

/**
 * 흔들기 순서 판정: 한 번 흔들면 다음 곡, 짧은 사이(약 1.1초) 두 번 흔들면 이전 곡.
 * 한 번 흔든 뒤 두 번째를 기다려야 하므로 다음 곡은 약 1.1초 늦게 넘어간다.
 * 센서 값만 받는 순수 로직이라 앱 화면·재생 서비스 어디서든 같이 쓴다.
 */
class ShakeSequencer(
  private val doubleWindowMs: Long = DOUBLE_WINDOW_MS,
  private val detector: ShakeDetectorStateMachine = ShakeDetectorStateMachine(cooldownMs = SECOND_SHAKE_COOLDOWN_MS),
) {
  enum class Action { NONE, NEXT, PREVIOUS }

  companion object {
    const val DOUBLE_WINDOW_MS = 1100L
    // ponytail: 세게 한 번 흔들 때 남는 흔들림이 두 번째로 잡히지 않게 두는 쉬는 시간. 오작동이 잦으면 늘린다.
    const val SECOND_SHAKE_COOLDOWN_MS = 450L
  }

  private var firstShakeMs = 0L

  fun onSample(ax: Float, ay: Float, az: Float, timestampMs: Long): Action {
    if (detector.onAccelerometerSample(ax, ay, az, timestampMs)) {
      if (firstShakeMs != 0L && timestampMs - firstShakeMs <= doubleWindowMs) {
        firstShakeMs = 0L
        return Action.PREVIOUS
      }
      firstShakeMs = timestampMs
      return Action.NONE
    }
    if (firstShakeMs != 0L && timestampMs - firstShakeMs > doubleWindowMs) {
      firstShakeMs = 0L
      return Action.NEXT
    }
    return Action.NONE
  }

  fun reset() {
    firstShakeMs = 0L
    detector.reset()
  }
}

/**
 * Registers an accelerometer [SensorEventListener] strictly while the host Lifecycle is resumed
 * (app in foreground) and [enabled] is true. Unregisters immediately on pause/dispose.
 */
@Composable
fun ForegroundShakeSkipEffect(
  enabled: Boolean,
  onShakeSkip: () -> Unit,
  onShakePrevious: () -> Unit = {},
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val view = LocalView.current
  val hapticFeedback = LocalHapticFeedback.current
  val currentOnShakeSkip by rememberUpdatedState(onShakeSkip)
  val currentOnShakePrevious by rememberUpdatedState(onShakePrevious)
  val stateMachine = remember { ShakeSequencer() }

  DisposableEffect(lifecycleOwner, enabled) {
    val sensorManager =
      context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    if (!enabled || sensorManager == null || accelerometer == null) {
      stateMachine.reset()
      return@DisposableEffect onDispose { }
    }

    var isRegistered = false
    val listener =
      object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
          if (event == null || event.values.size < 3) return
          val nowMs = SystemClock.elapsedRealtime()
          when (
            stateMachine.onSample(
              ax = event.values[0],
              ay = event.values[1],
              az = event.values[2],
              timestampMs = nowMs,
            )
          ) {
            ShakeSequencer.Action.NEXT -> {
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
              currentOnShakeSkip()
            }
            ShakeSequencer.Action.PREVIOUS -> {
              dispatchSeekHaptic(view, hapticFeedback, SeekHapticCue.MAJOR_MILESTONE)
              currentOnShakePrevious()
            }
            ShakeSequencer.Action.NONE -> Unit
          }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
      }

    fun registerIfResumed() {
      if (!isRegistered && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        isRegistered =
          sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
      }
    }

    fun unregister() {
      if (isRegistered) {
        sensorManager.unregisterListener(listener)
        isRegistered = false
      }
      stateMachine.reset()
    }

    registerIfResumed()

    val observer =
      LifecycleEventObserver { _, event ->
        when (event) {
          Lifecycle.Event.ON_RESUME -> registerIfResumed()
          Lifecycle.Event.ON_PAUSE,
          Lifecycle.Event.ON_STOP,
          Lifecycle.Event.ON_DESTROY,
          -> unregister()
          else -> Unit
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)

    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      unregister()
    }
  }
}