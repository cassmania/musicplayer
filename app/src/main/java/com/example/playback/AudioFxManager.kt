package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.util.Log
import com.example.rust.RustAudioBridge

/**
 * Binds Android AudioEffect hardware DSP (Equalizer, BassBoost, Virtualizer, PresetReverb)
 * to Media3 ExoPlayer's audioSessionId using band curves computed by RustAudioBridge.
 */
class AudioFxManager {
  private var equalizer: Equalizer? = null
  private var bassBoost: BassBoost? = null
  private var virtualizer: Virtualizer? = null
  private var presetReverb: PresetReverb? = null
  private var boundSessionId: Int = 0

  fun attachToSession(audioSessionId: Int) {
    if (audioSessionId == 0 || audioSessionId == boundSessionId) return
    release()
    boundSessionId = audioSessionId
    runCatching {
      equalizer = Equalizer(0, audioSessionId)
      bassBoost = BassBoost(0, audioSessionId)
      virtualizer = Virtualizer(0, audioSessionId)
      presetReverb = PresetReverb(0, audioSessionId)
    }.onFailure {
      Log.w("AudioFxManager", "AudioEffect init partial or unsupported on emulator: ${it.message}")
    }
  }

  fun applySettings(
    enabled: Boolean,
    bands10: List<Float>,
    bassStrength: Int,
    virtualizerStrength: Int,
    reverbIndex: Int,
  ) {
    runCatching {
      equalizer?.let { eq ->
        eq.enabled = enabled
        val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
        val hwCentersHz =
          FloatArray(numBands) { b ->
            (eq.getCenterFreq(b.toShort()) / 1000f).coerceAtLeast(30f)
          }
        val mappedMillibels =
          RustAudioBridge.resampleEqToHardware(
            bands10 = bands10.take(10).toFloatArray(),
            hwCentersHz = hwCentersHz,
          )
        val range = eq.bandLevelRange
        val minLevel = range[0].toInt()
        val maxLevel = range[1].toInt()
        for (b in 0 until numBands) {
          val level = mappedMillibels[b].toInt().coerceIn(minLevel, maxLevel).toShort()
          eq.setBandLevel(b.toShort(), level)
        }
      }
      bassBoost?.let { bb ->
        bb.enabled = enabled && bassStrength > 0
        if (bb.strengthSupported) {
          bb.setStrength(bassStrength.coerceIn(0, 1000).toShort())
        }
      }
      virtualizer?.let { virt ->
        virt.enabled = enabled && virtualizerStrength > 0
        if (virt.strengthSupported) {
          virt.setStrength(virtualizerStrength.coerceIn(0, 1000).toShort())
        }
      }
      presetReverb?.let { rev ->
        val preset =
          when (reverbIndex) {
            1 -> PresetReverb.PRESET_SMALLROOM
            2 -> PresetReverb.PRESET_MEDIUMROOM
            3 -> PresetReverb.PRESET_LARGEROOM
            4 -> PresetReverb.PRESET_MEDIUMHALL
            5 -> PresetReverb.PRESET_LARGEHALL
            6 -> PresetReverb.PRESET_PLATE
            else -> PresetReverb.PRESET_NONE
          }
        rev.enabled = enabled && reverbIndex > 0
        rev.preset = preset
      }
    }.onFailure {
      Log.w("AudioFxManager", "Failed to apply AudioFx: ${it.message}")
    }
  }

  fun release() {
    runCatching { equalizer?.release() }
    runCatching { bassBoost?.release() }
    runCatching { virtualizer?.release() }
    runCatching { presetReverb?.release() }
    equalizer = null
    bassBoost = null
    virtualizer = null
    presetReverb = null
    boundSessionId = 0
  }
}
