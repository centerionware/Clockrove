package io.github.centerionware.clockrove.location

import io.github.centerionware.clockrove.tracking.TimerRepository
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupSampleRetryTest {
    @Test fun attemptsAreBounded() {
        assertTrue(StartupSampleRetry.shouldAttempt(0))
        assertTrue(StartupSampleRetry.shouldAttempt(StartupSampleRetry.MAX_ATTEMPTS - 1))
        assertFalse(StartupSampleRetry.shouldAttempt(StartupSampleRetry.MAX_ATTEMPTS))
        assertFalse(StartupSampleRetry.shouldAttempt(StartupSampleRetry.MAX_ATTEMPTS + 1))
    }

    @Test fun missingOrRejectedFixesAreRetriedUntilBounded() {
        assertTrue(StartupSampleRetry.shouldRetry(null))
        assertTrue(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.OUTSIDE_SESSION))
        assertTrue(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.INVALID_SAMPLE))
        assertTrue(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.ID_CONFLICT))
    }

    @Test fun storedOrTerminalOutcomesStopRetrying() {
        assertFalse(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.RECORDED))
        assertFalse(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.DUPLICATE))
        assertFalse(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.THROTTLED))
        assertFalse(StartupSampleRetry.shouldRetry(TimerRepository.SampleResult.RECORDING_DISABLED))
    }
}
