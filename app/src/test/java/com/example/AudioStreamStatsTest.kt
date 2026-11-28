package com.example

import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import com.example.playback.AudioStreamStatsFormatter
import com.example.playback.AudioStreamStatsTelemetry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioStreamStatsTest {
  @Before
  fun setUp() {
    AudioStreamStatsTelemetry.clear()
  }

  @After
  fun tearDown() {
    AudioStreamStatsTelemetry.clear()
  }

  @Test
  fun resolveCodecLabel_mapsMimeTypesCodecsAndUris() {
    assertEquals("FLAC", AudioStreamStatsFormatter.resolveCodecLabel(MimeTypes.AUDIO_FLAC, null, null))
    assertEquals("MP3", AudioStreamStatsFormatter.resolveCodecLabel(MimeTypes.AUDIO_MPEG, null, null))
    assertEquals("AAC", AudioStreamStatsFormatter.resolveCodecLabel(MimeTypes.AUDIO_AAC, null, null))
    assertEquals("Opus", AudioStreamStatsFormatter.resolveCodecLabel(MimeTypes.AUDIO_OPUS, null, null))
    assertEquals("ALAC", AudioStreamStatsFormatter.resolveCodecLabel(MimeTypes.AUDIO_MP4, "alac", null))
    assertEquals("PCM", AudioStreamStatsFormatter.resolveCodecLabel(null, null, "android.resource://app/raw/sample_1"))
    assertEquals("FLAC", AudioStreamStatsFormatter.resolveCodecLabel(null, null, "file:///music/track.flac"))
  }

  @Test
  fun computeUncompressedBitrateKbps_calculatesPcmRateCorrectly() {
    assertEquals(1411, AudioStreamStatsFormatter.computeUncompressedBitrateKbps(44_100, 2, 16))
    assertEquals(4608, AudioStreamStatsFormatter.computeUncompressedBitrateKbps(96_000, 2, 24))
    assertEquals(0, AudioStreamStatsFormatter.computeUncompressedBitrateKbps(0, 2, 16))
  }

  @Test
  fun resolveEffectiveBitrateKbps_prefersEncodedAndFallsBackToPcm() {
    assertEquals(
      320,
      AudioStreamStatsFormatter.resolveEffectiveBitrateKbps(
        encodedBitrateBps = 320_000,
        sampleRateHz = 44_100,
        channelCount = 2,
        bitDepth = 16,
        codec = "MP3",
      ),
    )
    assertEquals(
      1411,
      AudioStreamStatsFormatter.resolveEffectiveBitrateKbps(
        encodedBitrateBps = 0,
        sampleRateHz = 44_100,
        channelCount = 2,
        bitDepth = 16,
        codec = "PCM",
      ),
    )
  }

  @Test
  fun formatHelpers_produceCleanMinimalistLabels() {
    assertEquals("44.1 kHz", AudioStreamStatsFormatter.formatSampleRate(44_100))
    assertEquals("48.0 kHz", AudioStreamStatsFormatter.formatSampleRate(48_000))
    assertEquals("Stereo · 2ch", AudioStreamStatsFormatter.formatChannelLayout(2))
    assertEquals("1,411 kbps", AudioStreamStatsFormatter.formatBitrate(1411))
    assertEquals("-∞ dBFS", AudioStreamStatsFormatter.formatDbfs(-60f))
    assertEquals(-6.0f, AudioStreamStatsFormatter.toDbfs(0.5011872f), 0.1f)
  }

  @Test
  fun qualityTierBadge_classifiesStreamsByResolutionAndCodec() {
    assertEquals("HI-RES", AudioStreamStatsFormatter.qualityTierBadge("FLAC", 96_000, 24, 2800))
    assertEquals("STUDIO PCM", AudioStreamStatsFormatter.qualityTierBadge("PCM", 44_100, 16, 1411))
    assertEquals("LOSSLESS", AudioStreamStatsFormatter.qualityTierBadge("FLAC", 44_100, 16, 950))
    assertEquals("HD AUDIO", AudioStreamStatsFormatter.qualityTierBadge("MP3", 44_100, 16, 320))
    assertEquals("AUDIO", AudioStreamStatsFormatter.qualityTierBadge("AAC", 44_100, 16, 128))
  }

  @Test
  fun telemetry_updatesFormatProcessorLevelsAndPauseReset() {
    AudioStreamStatsTelemetry.resetForTrack("t1", "file:///song.wav")
    assertEquals("PCM", AudioStreamStatsTelemetry.status.value.codec)

    AudioStreamStatsTelemetry.updateFormat(
      trackId = "t1",
      mimeType = MimeTypes.AUDIO_RAW,
      codecs = null,
      uriString = "file:///song.wav",
      encodedBitrateBps = 0,
      sampleRateHz = 44_100,
      channelCount = 2,
      pcmEncoding = C.ENCODING_PCM_16BIT,
    )
    assertEquals(1411, AudioStreamStatsTelemetry.status.value.bitrateKbps)
    assertEquals(44_100, AudioStreamStatsTelemetry.status.value.sampleRateHz)
    assertEquals(2, AudioStreamStatsTelemetry.status.value.channelCount)

    AudioStreamStatsTelemetry.updateProcessorFormat(sampleRateHz = 48_000, channelCount = 2)
    assertEquals(48_000, AudioStreamStatsTelemetry.status.value.sampleRateHz)
    assertEquals(1536, AudioStreamStatsTelemetry.status.value.pcmBitrateKbps)

    repeat(32) { index ->
      AudioStreamStatsTelemetry.updateSignalLevels(
        rmsNormalized = (index + 1) / 40f,
        peakNormalized = ((index + 2) / 40f).coerceAtMost(1f),
      )
    }

    val live = AudioStreamStatsTelemetry.status.value
    assertTrue(live.isPlaying)
    assertEquals(28, live.liveSignalHistory.size)
    assertTrue(live.rmsDbfs > -20f)
    assertEquals(28, live.bitrateHistoryKbps.size)

    AudioStreamStatsTelemetry.updatePlaying(false)
    val paused = AudioStreamStatsTelemetry.status.value
    assertFalse(paused.isPlaying)
    assertEquals(0f, paused.rmsNormalized, 0.0001f)
    assertEquals(-60f, paused.rmsDbfs, 0.0001f)
  }
}
