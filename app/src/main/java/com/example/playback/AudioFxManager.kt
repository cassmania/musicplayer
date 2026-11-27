package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.util.Log
import androidx.media3.common.AuxEffectInfo
import com.example.rust.RustAudioBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.ln

object EqHeadroomMath {
  fun computeHeadroomGain(bands10: FloatArray): Float {
    val maxBoostDb = bands10.maxOrNull()?.coerceAtLeast(0f) ?: 0f
    return if (maxBoostDb > 3f) 1f / (1f + (maxBoostDb - 3f) * 0.045f) else 1f
  }

  fun computeHeadroomAttenuationDb(bands10: List<Float>): Float {
    val gain = computeHeadroomGain(FloatArray(10) { idx -> bands10.getOrElse(idx) { 0f } })
    return if (gain >= 0.999f) 0f else (20f * (ln(gain) / ln(10f)))
  }
}

data class LiveAudioFxParams(
  val eqEnabled: Boolean,
  val activeEqPresetId: String,
  val is10BandMode: Boolean,
  val bands10: List<Float>,
  val bassBoost: Int,
  val virtualizer: Int,
  val reverbIndex: Int,
)

object AudioFxLiveBridge {
  private val _liveParams = MutableStateFlow<LiveAudioFxParams?>(null)
  val liveParams: StateFlow<LiveAudioFxParams?> = _liveParams.asStateFlow()

  fun publish(params: LiveAudioFxParams) {
    _liveParams.value = params
  }
}

data class Media3AudioFxStatus(
  val audioSessionId: Int = 0,
  val processorActive: Boolean = false,
  val sampleRateHz: Int = 0,
  val channelCount: Int = 0,
  val hardwareEqBands: Int = 0,
  val hardwarePresets: List<String> = emptyList(),
  val bassBoostSupported: Boolean = false,
  val virtualizerSupported: Boolean = false,
  val auxEffectId: Int = AuxEffectInfo.NO_AUX_EFFECT_ID,
  val appliedBands10: List<Float> = List(10) { 0f },
  val headroomAttenuationDb: Float = 0f,
)

object AudioFxTelemetry {
  private val _status = MutableStateFlow(Media3AudioFxStatus())
  val status: StateFlow<Media3AudioFxStatus> = _status.asStateFlow()

  fun updateProcessorFormat(sampleRateHz: Int, channelCount: Int, active: Boolean) {
    _status.update {
      it.copy(
        sampleRateHz = sampleRateHz,
        channelCount = channelCount,
        processorActive = active && sampleRateHz > 0,
      )
    }
  }

  fun updateAppliedEq(enabled: Boolean, bands10: List<Float>) {
    val sanitized = List(10) { idx -> bands10.getOrElse(idx) { 0f }.coerceIn(-15f, 15f) }
    val headroomDb = if (enabled) EqHeadroomMath.computeHeadroomAttenuationDb(sanitized) else 0f
    _status.update {
      it.copy(
        appliedBands10 = if (enabled) sanitized else List(10) { 0f },
        headroomAttenuationDb = headroomDb,
      )
    }
  }

  fun updateSessionEffects(
    audioSessionId: Int,
    hardwareEqBands: Int,
    hardwarePresets: List<String>,
    bassBoostSupported: Boolean,
    virtualizerSupported: Boolean,
    auxEffectId: Int,
  ) {
    _status.update {
      it.copy(
        audioSessionId = audioSessionId,
        hardwareEqBands = hardwareEqBands,
        hardwarePresets = hardwarePresets,
        bassBoostSupported = bassBoostSupported,
        virtualizerSupported = virtualizerSupported,
        auxEffectId = auxEffectId,
      )
    }
  }

  fun updateAuxEffectId(auxEffectId: Int) {
    _status.update { it.copy(auxEffectId = auxEffectId) }
  }
}

/**
 * Binds Android AudioEffect hardware DSP (Equalizer telemetry/fallback, BassBoost, Virtualizer,
 * and AuxEffectInfo PresetReverb) to Media3 ExoPlayer's audioSessionId alongside
 * [Media3EqualizerAudioProcessor].
 */
class AudioFxManager(
  var isTelemetryActive: Boolean = true,
) {
  private var equalizer: Equalizer? = null
  private var bassBoost: BassBoost? = null
  private var virtualizer: Virtualizer? = null
  private var presetReverb: PresetReverb? = null
  private var boundSessionId: Int = 0
  private var hardwarePresets: List<String> = emptyList()

  fun attachToSession(audioSessionId: Int) {
    if (audioSessionId == 0 || audioSessionId == boundSessionId) return
    releaseEffectsOnly()
    boundSessionId = audioSessionId
    runCatching {
      val eq = Equalizer(0, audioSessionId)
      equalizer = eq
      val numPresets = eq.numberOfPresets.toInt().coerceAtLeast(0)
      hardwarePresets =
        (0 until numPresets).mapNotNull { idx ->
          runCatching { eq.getPresetName(idx.toShort()) }.getOrNull()?.takeIf { it.isNotBlank() }
        }
      bassBoost = BassBoost(0, audioSessionId)
      virtualizer = Virtualizer(0, audioSessionId)
      presetReverb = PresetReverb(0, audioSessionId)
    }.onFailure {
      Log.w("AudioFxManager", "AudioEffect init partial or unsupported on emulator: ${it.message}")
    }
    if (isTelemetryActive) publishTelemetry()
  }

  fun applySettings(
    enabled: Boolean,
    bands10: List<Float>,
    bassStrength: Int,
    virtualizerStrength: Int,
    reverbIndex: Int,
    useHardwareEq: Boolean = false,
  ): AuxEffectInfo {
    var auxEffectInfo = AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f)
    runCatching {
      equalizer?.let { eq ->
        // Avoid double-applying EQ when Media3EqualizerAudioProcessor is handling the 10-band biquad DSP
        eq.enabled = enabled && useHardwareEq
        if (eq.enabled) {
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
        val revActive = enabled && reverbIndex > 0
        rev.enabled = revActive
        rev.preset = preset
        auxEffectInfo =
          if (revActive) AuxEffectInfo(rev.id, 0.72f)
          else AuxEffectInfo(AuxEffectInfo.NO_AUX_EFFECT_ID, 0f)
      }
    }.onFailure {
      Log.w("AudioFxManager", "Failed to apply AudioFx: ${it.message}")
    }
    if (isTelemetryActive) {
      AudioFxTelemetry.updateAuxEffectId(auxEffectInfo.effectId)
      AudioFxTelemetry.updateAppliedEq(enabled = enabled, bands10 = bands10)
    }
    return auxEffectInfo
  }

  fun publishTelemetry() {
    if (!isTelemetryActive) return
    val eqBands = runCatching { equalizer?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)
    val bbSupported = runCatching { bassBoost?.strengthSupported ?: false }.getOrDefault(false)
    val virtSupported = runCatching { virtualizer?.strengthSupported ?: false }.getOrDefault(false)
    val revId =
      runCatching {
        val rev = presetReverb
        if (rev != null && rev.enabled) rev.id else AuxEffectInfo.NO_AUX_EFFECT_ID
      }.getOrDefault(AuxEffectInfo.NO_AUX_EFFECT_ID)
    AudioFxTelemetry.updateSessionEffects(
      audioSessionId = boundSessionId,
      hardwareEqBands = eqBands,
      hardwarePresets = hardwarePresets,
      bassBoostSupported = bbSupported,
      virtualizerSupported = virtSupported,
      auxEffectId = revId,
    )
  }

  private fun releaseEffectsOnly() {
    runCatching { equalizer?.release() }
    runCatching { bassBoost?.release() }
    runCatching { virtualizer?.release() }
    runCatching { presetReverb?.release() }
    equalizer = null
    bassBoost = null
    virtualizer = null
    presetReverb = null
    hardwarePresets = emptyList()
  }

  fun release() {
    releaseEffectsOnly()
    boundSessionId = 0
    if (isTelemetryActive) {
      AudioFxTelemetry.updateSessionEffects(
        audioSessionId = 0,
        hardwareEqBands = 0,
        hardwarePresets = emptyList(),
        bassBoostSupported = false,
        virtualizerSupported = false,
        auxEffectId = AuxEffectInfo.NO_AUX_EFFECT_ID,
      )
    }
  }
}
