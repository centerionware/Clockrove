package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Restores a backup onto a second, freshly installed device. The self-restore
 * round-trip tests cannot cover this: there the archive's rows are already the
 * local rows, so every insert is skipped and a rejected insert never runs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class BackupImportStoreCrossDeviceTest : BackupImportStoreTestBase() {
    /** Replaces the app database with a fresh install, as on a new device. */
    private fun freshInstall() {
        database.close()
        repository.close()
        app.deleteDatabase("clockrove.db")
        repository = TimerRepository(app, wallClock = { now })
        repository.snapshot()
        database = SQLiteDatabase.openDatabase(
            app.getDatabasePath("clockrove.db").path,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        )
        database.setForeignKeyConstraintsEnabled(true)
    }

    private fun restoreIntoFreshInstall(snapshot: BackupExportStore.Started) {
        freshInstall()
        val started = stageSnapshot(snapshot)
        try {
            val preview = importStore.finish(database, started.importId)
            assertEquals(0L, preview.unresolvedReferenceCount)
            // A second device already has its own default settings, so rows such
            // as app_settings are genuine conflicts and need an explicit choice
            // before apply, exactly as the restore screen requires.
            if (preview.conflictCount > 0L) {
                resolveSafeConflictChoices(
                    started.importId,
                    preview,
                    readAllConflicts(started.importId, preview),
                )
            }
            val applied = importStore.apply(
                database,
                started.importId,
                preview.previewToken,
                preview.localStateVersion,
            )
            assertTrue(
                "Cross-device apply must commit",
                applied.stateVersion >= preview.localStateVersion,
            )
        } finally {
            importStore.close(started.importId)
        }
    }

    @Test
    fun restoresABackupFromAnAppWithNoJobsOntoAFreshDevice() {
        freshInstall()
        val snapshot = exportStore.start(database)
        try {
            restoreIntoFreshInstall(snapshot)

            assertEquals(0L, number("SELECT COUNT(*) FROM jobs"))
            assertEquals(1L, number("SELECT COUNT(*) FROM app_settings"))
            assertEquals(1L, number("SELECT COUNT(*) FROM state"))
        } finally {
            exportStore.close(snapshot.snapshotId)
        }
    }

    @Test
    fun restoresABackupWithCustomizedSettingsOntoAFreshDevice() {
        freshInstall()
        assertNull(
            repository.saveBusinessSettings(
                "cross-device-settings",
                repository.snapshot().version,
                repository.businessSnapshot().settings.copy(
                    currency = "USD",
                    companyName = "Synthetic cross-device company",
                    companyEmail = "company@example.test",
                    defaultHourlyMinor = BigInteger.valueOf(12345),
                    defaultTaxUnits = 75000,
                ),
            ).conflict,
        )
        val snapshot = exportStore.start(database)
        try {
            restoreIntoFreshInstall(snapshot)

            // Settings, money and tax rows already exist on the fresh device, so
            // this path exercises the merge-only tables that a job-less backup
            // carries and the self-restore round trip never inserts.
            assertEquals(1L, number("SELECT COUNT(*) FROM app_settings"))
            assertEquals(1L, number("SELECT COUNT(*) FROM app_settings WHERE id=1"))
            assertEquals(1L, number("SELECT COUNT(*) FROM settings_money"))
        } finally {
            exportStore.close(snapshot.snapshotId)
        }
    }

    @Test
    fun restoresCreditVoidsAndKeepsThemOutOfTheAvailableBalance() {
        assertNull(
            repository.saveBusinessSettings(
                "credit-settings",
                repository.snapshot().version,
                repository.businessSnapshot().settings.copy(currency = "USD"),
            ).conflict,
        )
        assertNull(
            repository.recordJobCredit(
                "credit-record",
                repository.snapshot().version,
                JobCreditStore.Draft("credit-entry", jobId, "5000", now - 1000, "UTC", "CASH", "Synthetic"),
            ).conflict,
        )
        assertNull(
            repository.removeJobCredit(
                "credit-remove",
                repository.snapshot().version,
                "credit-entry",
            ).conflict,
        )
        val snapshot = exportStore.start(database)
        try {
            restoreIntoFreshInstall(snapshot)

            assertEquals(1L, number("SELECT COUNT(*) FROM job_credits"))
            assertEquals(1L, number("SELECT COUNT(*) FROM job_credit_voids"))
            assertEquals(BigInteger.ZERO, repository.jobCredits(jobId).context.availableMinor)
            assertTrue(repository.jobCredits(jobId).context.entries.isEmpty())
        } finally {
            exportStore.close(snapshot.snapshotId)
        }
    }

    @Test
    fun restoresABackupWhoseSessionEndPrunedASample() {
        assertNull(
            repository.execute(
                TimerRepository.Command(
                    "truncate-start",
                    repository.snapshot().version,
                    TimerRepository.Action.START,
                    jobId,
                    now,
                    "Etc/UTC",
                    0,
                    TimerRepository.Origin.MANUAL,
                ),
            ).conflict,
        )
        val sessionId = requireNotNull(repository.snapshot().running).id
        assertEquals(
            TimerRepository.SampleResult.RECORDED,
            repository.recordLocation(
                TimerRepository.LocationPoint(
                    "truncated-sample",
                    sessionId,
                    now + 2_000L,
                    now + 2_000L,
                    12.0,
                    -34.0,
                    5.0,
                ),
            ),
        )
        // Ending the session before the sample's measured time is how the app
        // prunes samples past the finalized end: the point row is deleted while
        // its live head stays, because point deletion writes no revision.
        assertNull(
            repository.execute(
                TimerRepository.Command(
                    "truncate-stop",
                    repository.snapshot().version,
                    TimerRepository.Action.STOP,
                    null,
                    now + 1_000L,
                    "Etc/UTC",
                    0,
                    TimerRepository.Origin.MANUAL,
                ),
            ).conflict,
        )
        assertEquals(0L, number("SELECT COUNT(*) FROM location_points WHERE id='truncated-sample'"))
        assertEquals(
            1L,
            number(
                "SELECT COUNT(*) FROM entity_heads h JOIN entity_revisions r ON r.id=h.revision_id " +
                    "WHERE h.kind='location' AND h.entity_id='truncated-sample' AND r.deleted=0",
            ),
        )

        val snapshot = exportStore.start(database)
        try {
            restoreIntoFreshInstall(snapshot)

            // The backup carries this headless sample, so the restore must keep it
            // rather than reject the archive as an invalid location graph.
            assertEquals(
                1L,
                number(
                    "SELECT COUNT(*) FROM entity_heads h WHERE h.kind='location' " +
                        "AND h.entity_id='truncated-sample'",
                ),
            )
            assertEquals(0L, number("SELECT COUNT(*) FROM location_points"))
        } finally {
            exportStore.close(snapshot.snapshotId)
        }
    }

    @Test
    fun restoresABackupAcrossDevicesAfterTheOnlyJobWasDeleted() {
        assertNull(
            repository.archiveJob(
                "cross-device-archive",
                repository.snapshot().version,
                jobId,
            ).conflict,
        )
        database.execSQL("UPDATE jobs SET archived_ms=0 WHERE id=?", arrayOf<Any?>(jobId))
        assertNull(
            repository.deleteJob(
                "cross-device-delete",
                repository.snapshot().version,
                jobId,
            ).conflict,
        )
        val snapshot = exportStore.start(database)
        try {
            restoreIntoFreshInstall(snapshot)

            // The deleted job must never reappear as a live job; whether the
            // deletion fence itself is kept depends on the resolved choice.
            assertEquals(0L, number("SELECT COUNT(*) FROM jobs WHERE archived_ms IS NULL"))
            assertEquals(1L, number("SELECT COUNT(*) FROM app_settings"))
        } finally {
            exportStore.close(snapshot.snapshotId)
        }
    }
}
