package com.example

import androidx.media3.common.PlaybackException
import com.example.playback.PlaybackErrorRecovery
import com.example.playback.PlaybackErrorRecovery.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackErrorRecoveryTest {
  private val track = PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
  private val missing = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
  private val noPerm = PlaybackException.ERROR_CODE_IO_NO_PERMISSION
  private val broken = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED

  @Test
  fun outputGlitch_retriesSameSongOnce_thenSkips() {
    assertEquals(Action.RETRY_SAME, PlaybackErrorRecovery.decide(track, 0, hasNext = true, errorsInWindow = 1, queueSize = 30))
    assertEquals(Action.SKIP_NEXT, PlaybackErrorRecovery.decide(track, 1, hasNext = true, errorsInWindow = 2, queueSize = 30))
  }

  @Test
  fun unreadableFile_skipsToNext() {
    listOf(missing, noPerm, broken).forEach {
      assertEquals(Action.SKIP_NEXT, PlaybackErrorRecovery.decide(it, 0, hasNext = true, errorsInWindow = 1, queueSize = 30))
    }
  }

  @Test
  fun lastSongOrTooManyErrors_givesUp() {
    assertEquals(Action.GIVE_UP, PlaybackErrorRecovery.decide(missing, 0, hasNext = false, errorsInWindow = 1, queueSize = 30))
    // 목록이 3곡이면 오류 4번까지는 넘어가고, 5번째에 멈춘다(무한히 돌지 않게)
    assertEquals(Action.SKIP_NEXT, PlaybackErrorRecovery.decide(missing, 0, hasNext = true, errorsInWindow = 4, queueSize = 3))
    assertEquals(Action.GIVE_UP, PlaybackErrorRecovery.decide(missing, 0, hasNext = true, errorsInWindow = 5, queueSize = 3))
    assertEquals(Action.GIVE_UP, PlaybackErrorRecovery.decide(track, 0, hasNext = true, errorsInWindow = 21, queueSize = 500))
    assertEquals(Action.GIVE_UP, PlaybackErrorRecovery.decide(track, 0, hasNext = true, errorsInWindow = 1, queueSize = 0))
  }
}
