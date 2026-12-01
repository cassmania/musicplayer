package com.example.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock

/**
 * 재생 서비스에서 흔들기를 듣는다. 재생 중이고, 설정이 켜져 있고, 화면이 켜져 있을 때만 센서를 켠다.
 * 앱이 뒤에 있어도(다른 앱 화면) 한 번 흔들면 다음 곡, 두 번 흔들면 이전 곡. 화면이 꺼지면 바로 끈다
 * (주머니 속에서 잘못 넘어가는 일을 막고 배터리를 아낀다).
 */
class ServiceShakeController(
  context: Context,
  private val onNext: () -> Unit,
  private val onPrevious: () -> Unit,
) {
  private val app = context.applicationContext
  private val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
  private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
  private val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
  private val sequencer = ShakeSequencer()
  private var registered = false
  private var enabled = false
  private var playing = false
  private var screenOn = power?.isInteractive ?: true

  private val screenReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(c: Context, i: Intent) {
        screenOn = i.action == Intent.ACTION_SCREEN_ON
        apply()
      }
    }

  init {
    app.registerReceiver(
      screenReceiver,
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
      },
    )
  }

  private val listener =
    object : SensorEventListener {
      override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.values.size < 3) return
        when (sequencer.onSample(event.values[0], event.values[1], event.values[2], SystemClock.elapsedRealtime())) {
          ShakeSequencer.Action.NEXT -> onNext()
          ShakeSequencer.Action.PREVIOUS -> onPrevious()
          ShakeSequencer.Action.NONE -> Unit
        }
      }

      override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

  fun update(enabled: Boolean, playing: Boolean) {
    this.enabled = enabled
    this.playing = playing
    apply()
  }

  private fun apply() {
    val want = enabled && playing && screenOn && accelerometer != null
    if (want && !registered) {
      sequencer.reset()
      registered = sensorManager?.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME) == true
    } else if (!want && registered) {
      sensorManager?.unregisterListener(listener)
      registered = false
      sequencer.reset()
    }
  }

  fun release() {
    runCatching { app.unregisterReceiver(screenReceiver) }
    enabled = false
    apply()
  }
}
