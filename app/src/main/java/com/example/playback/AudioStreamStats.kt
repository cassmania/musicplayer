package com.example.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import java.util.Locale
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

private const val HISTORY_WINDOW_SIZE = 28
private val SILENT_HISTORY = List(HISTORY_WINDOW_SIZE) { 0f }

data class AudioStreamStats(
  val trackId: String = "",
  val codec: String = "—",
  val mimeType: String = "",
  val bitrateKbps: Int = 0,
  val pcmBitrateKbps: Int = 0,
  val sampleRateHz: Int = 0,
  val channelCount: Int = 0,
  val bitDepth: Int = 16,
  val decoderName: String = "",
  val rmsNormalized: Float = 0f,
  val peakNormalized: Float = 0f,
  val rmsDbfs: Float = -60f,
  val peakDbfs: Float = -60f,
  val isPlaying: Boolean = false,
  val liveSignalHistory: List<Float> = List(HISTORY_WINDOW_SIZE) { 0f },
  val bitrateHistoryKbps: List<Int> = emptyList(),
)

object AudioStreamStatsFormatter {
  fun resolveCodecLabel(
    mimeType: String?,
    codecs: String?,
    uriString: String?,
  ): String {
    val cleanCodecs = codecs?.trim()?.lowercase(Locale.US).orEmpty()
    if (cleanCodecs.contains("alac")) return "ALAC"
    if (cleanCodecs.contains("flac")) return "FLAC"
    if (cleanCodecs.contains("opus")) return "Opus"

    when (mimeType?.trim()?.lowercase(Locale.US)) {
      MimeTypes.AUDIO_MPEG -> return "MP3"
      MimeTypes.AUDIO_AAC -> return "AAC"
      MimeTypes.AUDIO_MP4 -> return "AAC"
      MimeTypes.AUDIO_FLAC -> return "FLAC"
      MimeTypes.AUDIO_OPUS -> return "Opus"
      MimeTypes.AUDIO_VORBIS -> return "Vorbis"
      MimeTypes.AUDIO_ALAC -> return "ALAC"
      MimeTypes.AUDIO_AC3 -> return "AC-3"
      MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> return "E-AC-3"
      MimeTypes.AUDIO_RAW, "audio/wav", "audio/x-wav", "audio/vnd.wave" -> return "PCM"
      MimeTypes.AUDIO_AMR_NB, MimeTypes.AUDIO_AMR_WB -> return "AMR"
    }

    val uriLower = uriString?.lowercase(Locale.US).orEmpty()
    return when {
      uriLower.endsWith(".flac") -> "FLAC"
      uriLower.endsWith(".mp3") -> "MP3"
      uriLower.endsWith(".m4a") || uriLower.endsWith(".aac") -> "AAC"
      uriLower.endsWith(".opus") -> "Opus"
      uriLower.endsWith(".ogg") -> "Vorbis"
      uriLower.endsWith(".wav") || uriLower.contains("raw/sample_") -> "PCM"
      uriLower.endsWith(".alac") -> "ALAC"
      else -> {
        val ext = runCatching { Uri.parse(uriString.orEmpty()).lastPathSegment }.getOrNull()
        val extLower = ext?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        if (extLower.isNotBlank() && extLower.length <= 5) extLower.uppercase(Locale.US) else "AUDIO"
      }
    }
  }

  fun resolveBitDepth(pcmEncoding: Int): Int =
    when (pcmEncoding) {
      C.ENCODING_PCM_8BIT -> 8
      C.ENCODING_PCM_16BIT -> 16
      C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
      C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
      else -> 16
    }

  fun computeUncompressedBitrateKbps(
    sampleRateHz: Int,
    channelCount: Int,
    bitDepth: Int,
  ): Int {
    if (sampleRateHz <= 0 || channelCount <= 0 || bitDepth <= 0) return 0
    return ((sampleRateHz.toLong() * channelCount * bitDepth) / 1000L).toInt()
  }

  fun resolveEffectiveBitrateKbps(
    encodedBitrateBps: Int,
    sampleRateHz: Int,
    channelCount: Int,
    bitDepth: Int,
    codec: String,
  ): Int {
    if (encodedBitrateBps > 0) {
      return (encodedBitrateBps / 1000f).roundToInt().coerceAtLeast(1)
    }
    if (codec == "PCM" || codec == "WAV") {
      return computeUncompressedBitrateKbps(sampleRateHz, channelCount, bitDepth)
    }
    return 0
  }

  fun toDbfs(normalizedAmplitude: Float): Float {
    val safe = max(normalizedAmplitude, 1e-3f)
    return (20f * log10(safe)).coerceIn(-60f, 0f)
  }

  fun formatSampleRate(sampleRateHz: Int): String {
    if (sampleRateHz <= 0) return "—"
    val khz = sampleRateHz / 1000f
    return if (sampleRateHz % 1000 == 0) {
      "${khz.toInt()}.0 kHz"
    } else {
      String.format(Locale.US, "%.1f kHz", khz)
    }
  }

  fun formatChannelLayout(channelCount: Int): String =
    when {
      channelCount <= 0 -> "—"
      channelCount == 1 -> "Mono · 1ch"
      channelCount == 2 -> "Stereo · 2ch"
      channelCount == 6 -> "5.1 · 6ch"
      channelCount == 8 -> "7.1 · 8ch"
      else -> "${channelCount}ch"
    }

  fun formatBitrate(kbps: Int): String {
    if (kbps <= 0) return "—"
    return String.format(Locale.US, "%,d kbps", kbps)
  }

  fun formatDbfs(dbfs: Float): String {
    if (dbfs <= -59.5f) return "-∞ dBFS"
    return String.format(Locale.US, "%.1f dBFS", dbfs)
  }

  fun qualityTierBadge(
    codec: String,
    sampleRateHz: Int,
    bitDepth: Int,
    bitrateKbps: Int,
  ): String =
    when {
      sampleRateHz > 48_000 || bitDepth > 16 -> "HI-RES"
      codec == "PCM" || codec == "WAV" -> "STUDIO PCM"
      codec == "FLAC" || codec == "ALAC" -> "LOSSLESS"
      bitrateKbps >= 256 -> "HD AUDIO"
      else -> "AUDIO"
    }
}

object AudioStreamStatsTelemetry {
  private val _status = MutableStateFlow(AudioStreamStats())
  val status: StateFlow<AudioStreamStats> = _status.asStateFlow()

  /** 소리 크기(초당 수십 번 바뀜)를 뺀 형식 정보만. 화면 전체 상태에는 이것만 넣는다. */
  val format: Flow<AudioStreamStats> = _status.map(::withoutLevels).distinctUntilChanged()

  internal fun withoutLevels(s: AudioStreamStats): AudioStreamStats =
    s.copy(
      rmsNormalized = 0f,
      peakNormalized = 0f,
      rmsDbfs = -60f,
      peakDbfs = -60f,
      liveSignalHistory = SILENT_HISTORY,
      bitrateHistoryKbps = emptyList(),
    )

  fun resetForTrack(trackId: String, uriString: String?) {
    val fallbackCodec = AudioStreamStatsFormatter.resolveCodecLabel(null, null, uriString)
    _status.update { prev ->
      prev.copy(
        trackId = trackId,
        codec = fallbackCodec,
        mimeType = "",
        bitrateKbps = 0,
        pcmBitrateKbps = 0,
        decoderName = "",
        rmsNormalized = 0f,
        peakNormalized = 0f,
        rmsDbfs = -60f,
        peakDbfs = -60f,
        liveSignalHistory = List(HISTORY_WINDOW_SIZE) { 0f },
        bitrateHistoryKbps = emptyList(),
      )
    }
  }

  fun updateFormat(
    trackId: String?,
    mimeType: String?,
    codecs: String?,
    uriString: String?,
    encodedBitrateBps: Int,
    sampleRateHz: Int,
    channelCount: Int,
    pcmEncoding: Int,
  ) {
    _status.update { prev ->
      val codec = AudioStreamStatsFormatter.resolveCodecLabel(mimeType, codecs, uriString)
      val effectiveRate = if (sampleRateHz > 0) sampleRateHz else prev.sampleRateHz
      val effectiveChannels = if (channelCount > 0) channelCount else prev.channelCount
      val bitDepth =
        if (pcmEncoding > 0) AudioStreamStatsFormatter.resolveBitDepth(pcmEncoding) else prev.bitDepth
      val resolvedBitrate =
        AudioStreamStatsFormatter.resolveEffectiveBitrateKbps(
          encodedBitrateBps = encodedBitrateBps,
          sampleRateHz = effectiveRate,
          channelCount = effectiveChannels,
          bitDepth = bitDepth,
          codec = codec,
        ).let { if (it > 0) it else prev.bitrateKbps }
      val pcmKbps =
        AudioStreamStatsFormatter.computeUncompressedBitrateKbps(
          sampleRateHz = effectiveRate,
          channelCount = effectiveChannels,
          bitDepth = bitDepth,
        )
      val nextBitrateHistory =
        if (resolvedBitrate > 0) {
          (prev.bitrateHistoryKbps + resolvedBitrate).takeLast(HISTORY_WINDOW_SIZE)
        } else {
          prev.bitrateHistoryKbps
        }
      prev.copy(
        trackId = trackId ?: prev.trackId,
        codec = codec,
        mimeType = mimeType ?: prev.mimeType,
        bitrateKbps = resolvedBitrate,
        pcmBitrateKbps = pcmKbps,
        sampleRateHz = effectiveRate,
        channelCount = effectiveChannels,
        bitDepth = bitDepth,
        bitrateHistoryKbps = nextBitrateHistory,
      )
    }
  }

  fun updateProcessorFormat(sampleRateHz: Int, channelCount: Int) {
    if (sampleRateHz <= 0 || channelCount <= 0) return
    _status.update { prev ->
      val pcmKbps =
        AudioStreamStatsFormatter.computeUncompressedBitrateKbps(
          sampleRateHz = sampleRateHz,
          channelCount = channelCount,
          bitDepth = prev.bitDepth,
        )
      val effectiveBitrate =
        if (prev.bitrateKbps > 0) {
          prev.bitrateKbps
        } else if (prev.codec == "PCM" || prev.codec == "WAV") {
          pcmKbps
        } else {
          0
        }
      val nextBitrateHistory =
        if (effectiveBitrate > 0 && prev.bitrateHistoryKbps.isEmpty()) {
          listOf(effectiveBitrate)
        } else {
          prev.bitrateHistoryKbps
        }
      prev.copy(
        sampleRateHz = sampleRateHz,
        channelCount = channelCount,
        pcmBitrateKbps = pcmKbps,
        bitrateKbps = effectiveBitrate,
        bitrateHistoryKbps = nextBitrateHistory,
      )
    }
  }

  fun updateDecoder(decoderName: String) {
    val clean = decoderName.trim()
    if (clean.isEmpty()) return
    _status.update { it.copy(decoderName = clean) }
  }

  fun updatePlaying(isPlaying: Boolean) {
    _status.update { prev ->
      if (!isPlaying) {
        prev.copy(
          isPlaying = false,
          rmsNormalized = 0f,
          peakNormalized = 0f,
          rmsDbfs = -60f,
          peakDbfs = -60f,
        )
      } else {
        prev.copy(isPlaying = true)
      }
    }
  }

  fun updateSignalLevels(
    rmsNormalized: Float,
    peakNormalized: Float,
  ) {
    val clampedRms = rmsNormalized.coerceIn(0f, 1f)
    val clampedPeak = peakNormalized.coerceIn(0f, 1f)
    val rmsDb = AudioStreamStatsFormatter.toDbfs(clampedRms)
    val peakDb = AudioStreamStatsFormatter.toDbfs(clampedPeak)
    _status.update { prev ->
      val nextHistory = (prev.liveSignalHistory + clampedRms).takeLast(HISTORY_WINDOW_SIZE)
      val nextBitrates =
        if (prev.bitrateKbps > 0) {
          (prev.bitrateHistoryKbps + prev.bitrateKbps).takeLast(HISTORY_WINDOW_SIZE)
        } else {
          prev.bitrateHistoryKbps
        }
      prev.copy(
        isPlaying = true,
        rmsNormalized = clampedRms,
        peakNormalized = clampedPeak,
        rmsDbfs = rmsDb,
        peakDbfs = peakDb,
        liveSignalHistory = nextHistory,
        bitrateHistoryKbps = nextBitrates,
      )
    }
  }

  fun clear() {
    _status.value = AudioStreamStats()
  }
}
