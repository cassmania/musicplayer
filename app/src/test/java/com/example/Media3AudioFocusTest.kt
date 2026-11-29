package com.example

import com.example.model.AudioFocusPolicy
import com.example.playback.AudioFocusDecisionEngine
import com.example.playback.AudioFocusState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Media3AudioFocusTest {

  @Test
  fun pauseAndDuckPolicy_ducksAndRestoresGainWithoutPausing() {
    val duckReaction =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.PAUSE_AND_DUCK,
        focusChange = AudioFocusDecisionEngine.FOCUS_LOSS_TRANSIENT_CAN_DUCK,
        isPlayingOrCrossfading = true,
        pausedByTransientLoss = false,
      )
    assertEquals(AudioFocusState.DUCKED, duckReaction.nextState)
    assertEquals(AudioFocusDecisionEngine.DUCK_VOLUME_MULTIPLIER, duckReaction.targetGainMultiplier, 0.001f)
    assertFalse(duckReaction.shouldPause)
    assertFalse(duckReaction.shouldResume)
    assertFalse(duckReaction.pausedByTransientLoss)

    val regainReaction =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.PAUSE_AND_DUCK,
        focusChange = AudioFocusDecisionEngine.FOCUS_GAIN,
        isPlayingOrCrossfading = true,
        pausedByTransientLoss = false,
      )
    assertEquals(AudioFocusState.FOCUSED, regainReaction.nextState)
    assertEquals(1f, regainReaction.targetGainMultiplier, 0.001f)
    assertFalse(regainReaction.shouldResume)
  }

  @Test
  fun transientLossAndRegain_resumesOnlyWhenPausedByTransientLoss() {
    val transientLoss =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.PAUSE_AND_DUCK,
        focusChange = AudioFocusDecisionEngine.FOCUS_LOSS_TRANSIENT,
        isPlayingOrCrossfading = true,
        pausedByTransientLoss = false,
      )
    assertEquals(AudioFocusState.PAUSED_TRANSIENT, transientLoss.nextState)
    assertTrue(transientLoss.shouldPause)
    assertTrue(transientLoss.pausedByTransientLoss)

    val transientRegain =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.PAUSE_AND_DUCK,
        focusChange = AudioFocusDecisionEngine.FOCUS_GAIN,
        isPlayingOrCrossfading = false,
        pausedByTransientLoss = true,
      )
    assertEquals(AudioFocusState.FOCUSED, transientRegain.nextState)
    assertTrue(transientRegain.shouldResume)
    assertFalse(transientRegain.pausedByTransientLoss)
  }

  @Test
  fun pauseOnAllPolicy_pausesEvenOnDuckableNotifications_andPermanentLossAbandonsFocus() {
    val duckAsPause =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.PAUSE_ON_ALL,
        focusChange = AudioFocusDecisionEngine.FOCUS_LOSS_TRANSIENT_CAN_DUCK,
        isPlayingOrCrossfading = true,
        pausedByTransientLoss = false,
      )
    assertEquals(AudioFocusState.PAUSED_TRANSIENT, duckAsPause.nextState)
    assertTrue(duckAsPause.shouldPause)
    assertTrue(duckAsPause.pausedByTransientLoss)

    val permanentLoss =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.PAUSE_ON_ALL,
        focusChange = AudioFocusDecisionEngine.FOCUS_LOSS,
        isPlayingOrCrossfading = true,
        pausedByTransientLoss = true,
      )
    assertEquals(AudioFocusState.PAUSED_PERMANENT, permanentLoss.nextState)
    assertTrue(permanentLoss.shouldPause)
    assertFalse(permanentLoss.pausedByTransientLoss)
    assertTrue(permanentLoss.shouldAbandonFocus)
  }

  @Test
  fun concurrentMixPolicy_neverPausesOrDucksAndAbandonsFocus() {
    val reaction =
      AudioFocusDecisionEngine.evaluateFocusChange(
        policy = AudioFocusPolicy.CONCURRENT_MIX,
        focusChange = AudioFocusDecisionEngine.FOCUS_LOSS,
        isPlayingOrCrossfading = true,
        pausedByTransientLoss = false,
      )
    assertEquals(AudioFocusState.CONCURRENT_MIX, reaction.nextState)
    assertEquals(1f, reaction.targetGainMultiplier, 0.001f)
    assertFalse(reaction.shouldPause)
    assertFalse(reaction.shouldResume)
    assertTrue(reaction.shouldAbandonFocus)
  }
}
