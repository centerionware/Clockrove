package io.github.centerionware.clockrove.location

import io.github.centerionware.clockrove.tracking.TimerRepository

/**
 * Bounded retry policy for the first sample of a running session. A missing or
 * unusable fix is retried so the boundary point is not deferred to the
 * ten-minute periodic request. A stored point, a throttle from an already
 * stored point, or a disabled recording preference ends the attempts.
 */
internal object StartupSampleRetry {
    const val MAX_ATTEMPTS = 4
    const val RETRY_DELAY_MILLIS = 10_000L
    const val FIX_DURATION_MILLIS = 15_000L

    fun shouldAttempt(attempts: Int): Boolean = attempts < MAX_ATTEMPTS

    fun shouldRetry(result: TimerRepository.SampleResult?): Boolean = when (result) {
        null -> true
        TimerRepository.SampleResult.OUTSIDE_SESSION,
        TimerRepository.SampleResult.INVALID_SAMPLE,
        TimerRepository.SampleResult.ID_CONFLICT -> true
        TimerRepository.SampleResult.RECORDED,
        TimerRepository.SampleResult.DUPLICATE,
        TimerRepository.SampleResult.THROTTLED,
        TimerRepository.SampleResult.RECORDING_DISABLED -> false
    }
}
