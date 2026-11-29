package io.github.centerionware.clockrove.autobackup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupWorkerBridgeTest {
    @Test
    fun anEngineThatNeverReachesDartIsNotReportedAsStarted() {
        val bridge = AutoBackupWorkerBridge()

        assertFalse(bridge.awaitStarted(10))
        assertNull(bridge.await(10))
    }

    @Test
    fun dartStartAndOutcomeAreDeliveredOnce() {
        val bridge = AutoBackupWorkerBridge()

        bridge.signalStarted()
        bridge.complete(ok = false, retry = true)

        assertTrue(bridge.awaitStarted(10))
        assertEquals(AutoBackupWorkerBridge.Outcome(ok = false, retry = true), bridge.await(10))
    }
}
