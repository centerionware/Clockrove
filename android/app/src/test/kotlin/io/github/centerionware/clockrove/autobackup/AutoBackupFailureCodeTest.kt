package io.github.centerionware.clockrove.autobackup

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoBackupFailureCodeTest {
    @Test
    fun startFailureReportsEngineUnavailable() {
        val failure = AutoBackupWorkerStartFailure(
            "ENGINE_UNAVAILABLE",
            IllegalStateException("The main thread is unavailable"),
        )

        assertEquals("ENGINE_UNAVAILABLE", headlessFailureCode(failure))
    }

    @Test
    fun unexpectedFailureKeepsBoundedWorkerFailedCode() {
        assertEquals("WORKER_FAILED", headlessFailureCode(RuntimeException("boom")))
    }
}
