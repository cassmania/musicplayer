package com.example.playback

import androidx.media3.common.PlaybackException

/**
 * 재생 중 오류가 났을 때 할 일을 정한다(재생이 혼자 멈춰 버리지 않게).
 *
 * - 소리 출력 장치 쪽 오류(블루투스·이어폰이 바뀌는 순간 등)나 잠깐의 시간 초과: 같은 곡, 같은 자리에서 한 번 더
 * - 파일을 못 읽는 오류(지워짐·옮겨짐·권한 없음·깨진 파일·못 푸는 형식): 다음 곡으로 넘어감
 * - 다음 곡이 없거나, 짧은 시간에 오류가 너무 많이 나면(목록 전체가 못 읽는 파일 등): 멈춤
 */
object PlaybackErrorRecovery {
  enum class Action { RETRY_SAME, SKIP_NEXT, GIVE_UP }

  /** 이 시간 안에 난 오류만 '연달아 난 오류'로 센다. */
  const val ERROR_WINDOW_MS = 30_000L

  private val retryableCodes =
    setOf(
      PlaybackException.ERROR_CODE_UNSPECIFIED,
      PlaybackException.ERROR_CODE_TIMEOUT,
      PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK,
      PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
      PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
      PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
      PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED,
      PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
    )

  fun isRetryable(errorCode: Int): Boolean = errorCode in retryableCodes

  /**
   * @param retriesOnThisItem 이 곡에서 이미 다시 해 본 횟수
   * @param errorsInWindow 이번 오류를 포함해 [ERROR_WINDOW_MS] 안에 난 오류 수
   */
  fun decide(
    errorCode: Int,
    retriesOnThisItem: Int,
    hasNext: Boolean,
    errorsInWindow: Int,
    queueSize: Int,
  ): Action {
    if (queueSize <= 0) return Action.GIVE_UP
    // 목록 전체를 한 바퀴 넘게 돌아도(최소 3번, 최대 20번) 계속 오류면 포기한다
    if (errorsInWindow > (queueSize + 1).coerceIn(3, 20)) return Action.GIVE_UP
    if (isRetryable(errorCode) && retriesOnThisItem < 1) return Action.RETRY_SAME
    return if (hasNext) Action.SKIP_NEXT else Action.GIVE_UP
  }
}
