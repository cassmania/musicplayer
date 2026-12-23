package com.example

import com.example.model.TrackItem
import com.example.playback.AudioStreamStats
import com.example.playback.AudioStreamStatsTelemetry
import com.example.playback.QueueManager
import com.example.ui.components.pingPong
import com.example.viewmodel.MacAmpUiState
import com.example.viewmodel.PlaybackUiState
import com.example.viewmodel.QueueRefreshCache
import com.example.viewmodel.withoutPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** 재생 중 위치·소리 크기만 바뀔 때 화면 상태가 그대로인지(= 다시 그리지 않는지) 지킨다. */
class PlaybackStateChurnTest {
  private fun track(id: String, title: String) =
    TrackItem(id = id, title = title, artist = "가수", album = "앨범", folderName = "Music", durationMs = 1000L, uriString = "content://" + id)

  @Test
  fun `queue is rebuilt only when queue or library changes`() {
    val a = track("a", "하나")
    val entries = QueueManager.createQueue(listOf(a), 0).entries
    val byId = mapOf("a" to a)
    val cache = QueueRefreshCache()
    val first = cache.refresh(entries, byId)
    assertSame(first, cache.refresh(entries, byId))

    val renamed = cache.refresh(entries, mapOf("a" to a.copy(title = "둘")))
    assertEquals("둘", renamed[0].track.title)
    assertEquals("둘", cache.tracks[0].title)
  }

  @Test
  fun `position ticks do not change screen state`() {
    val s = MacAmpUiState(playback = PlaybackUiState(isPlaying = true, positionMs = 1_000L, bufferedPositionMs = 9_000L))
    val later = s.copy(playback = s.playback.copy(positionMs = 1_120L, bufferedPositionMs = 9_500L))
    assertEquals(s.withoutPosition(), later.withoutPosition())
    assertNotEquals(s.withoutPosition(), s.copy(playback = s.playback.copy(isPlaying = false)).withoutPosition())
  }

  @Test
  fun `spectrum bars go up and back within one period`() {
    assertEquals(listOf(0f, 0.5f, 1f, 0.5f, 0f), listOf(0L, 210L, 420L, 630L, 840L).map { pingPong(it, 420) })
  }

  @Test
  fun `signal levels do not change stream format`() {
    val quiet = AudioStreamStats(codec = "FLAC", sampleRateHz = 44_100)
    val loud = quiet.copy(rmsNormalized = 0.8f, peakNormalized = 1f, rmsDbfs = -2f, peakDbfs = 0f, liveSignalHistory = List(28) { 0.5f }, bitrateHistoryKbps = listOf(900))
    assertEquals(AudioStreamStatsTelemetry.withoutLevels(quiet), AudioStreamStatsTelemetry.withoutLevels(loud))
    assertNotEquals(AudioStreamStatsTelemetry.withoutLevels(quiet), AudioStreamStatsTelemetry.withoutLevels(loud.copy(codec = "MP3")))
  }
}
