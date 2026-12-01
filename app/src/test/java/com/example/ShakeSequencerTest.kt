package com.example

import com.example.playback.ShakeSequencer
import com.example.playback.ShakeSequencer.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class ShakeSequencerTest {
  private val g = 9.80665f

  /** t 부터 약 120ms 동안 강한 흔들림 2번(한 번 흔든 것으로 센다) */
  private fun shake(s: ShakeSequencer, t: Long): List<Action> =
    listOf(
      s.onSample(3f * g, 0f, 0f, t),
      s.onSample(0f, 0f, g, t + 40),
      s.onSample(3f * g, 0f, 0f, t + 120),
    )

  private fun idle(s: ShakeSequencer, from: Long, to: Long, step: Long = 20): List<Action> =
    (from..to step step).map { s.onSample(0f, 0f, g, it) }

  @Test fun singleShakeGoesNextAfterWindow() {
    val s = ShakeSequencer()
    val during = shake(s, 1000) + idle(s, 1200, 2000)
    assertEquals("창 안에서는 아직 아무 일 없음", true, during.all { it == Action.NONE })
    val after = idle(s, 2100, 2400)
    assertEquals(1, after.count { it == Action.NEXT })
    assertEquals(0, after.count { it == Action.PREVIOUS })
  }

  @Test fun doubleShakeGoesPreviousOnce() {
    val s = ShakeSequencer()
    val out = shake(s, 1000) + idle(s, 1200, 1500) + shake(s, 1600) + idle(s, 1800, 3500)
    assertEquals(1, out.count { it == Action.PREVIOUS })
    assertEquals(0, out.count { it == Action.NEXT })
  }

  @Test fun calmPhoneDoesNothing() {
    val s = ShakeSequencer()
    assertEquals(true, idle(s, 0, 5000).all { it == Action.NONE })
  }
}
