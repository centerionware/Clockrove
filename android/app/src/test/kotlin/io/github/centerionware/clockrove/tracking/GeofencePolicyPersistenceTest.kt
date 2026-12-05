package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import io.github.centerionware.clockrove.location.geofence.GeofenceMembership.Presence.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24])
class GeofencePolicyPersistenceTest {
    private lateinit var repository: TimerRepository
    private var clock = 1000L
    private var counter = 0
    private var digestUnavailable = false
    private lateinit var job: String
    @Before fun setup() {
        val app = RuntimeEnvironment.getApplication()
        app.deleteDatabase("clockrove.db")
        repository = TimerRepository(app, eventDigest = ::fixtureDigest) { clock }
        job = repository.createJob("Synthetic geofence work")
    }
    @After fun teardown() { repository.close() }
    // Public synthetic test key; this does not exercise the device Keystore provider.
    private fun fixtureDigest(value: String): String {
        if (digestUnavailable) throw java.security.GeneralSecurityException("Synthetic unavailable receipt key")
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(ByteArray(32) { 42 }, "HmacSHA256"))
        return mac.doFinal(value.toByteArray(Charsets.UTF_8)).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
    }
    private fun saveSite(site: GeofenceStore.Site, currentFix: GeofenceStore.CurrentFix? = null) =
        repository.saveSite("config-${counter++}", repository.snapshot().version, site, currentFix)
    private fun settings(value: GeofenceStore.Settings) = repository.saveAutomation("settings-${counter++}", repository.snapshot().version, value)
    private fun configure(jobId: String = job, ids: List<String> = listOf("site"), grace: Int = 30, departure: Boolean = true) {
        ids.forEach { assertNull(saveSite(GeofenceStore.Site(it, jobId, "Synthetic $it", 10.0, 20.0)).conflict) }
        assertNull(settings(GeofenceStore.Settings(jobId, true, true, departure, grace)).conflict)
    }
    private fun keys(vararg ids: String) = repository.sites().filter { it.id in ids }.map { it.registrationKey }.toSet()
    private fun event(id: String, presence: io.github.centerionware.clockrove.location.geofence.GeofenceMembership.Presence,
        at: Long, vararg ids: String, received: Long = at + 10) = repository.geofenceEvent(id, keys(*ids), presence, at, received)
    private fun stop(id: String, at: Long) = repository.execute(TimerRepository.Command(id, repository.snapshot().version,
        TimerRepository.Action.STOP, null, at, "Etc/UTC", 0, TimerRepository.Origin.NOTIFICATION))
    private fun manualStart(id: String, at: Long, selected: String = job) = repository.execute(TimerRepository.Command(id,
        repository.snapshot().version, TimerRepository.Action.START, selected, at, "Etc/UTC", 0, TimerRepository.Origin.MANUAL))
    private fun reopen() {
        repository.close()
        repository = TimerRepository(RuntimeEnvironment.getApplication(), eventDigest = ::fixtureDigest) { clock }
    }

    @Test fun acceptsAWorksiteOfAboutTenSquareMetresAndRejectsSmallerThanSupportedRadius() {
        val small = GeofenceStore.Site("small-site", job, "Synthetic small shop", 10.0, 20.0, 1.8)
        assertNull(saveSite(small).conflict)
        assertEquals(1.8, repository.sites().single().radiusMeters, 0.0)
        assertEquals("INVALID_SITE", saveSite(small.copy(id = "too-small", radiusMeters = 1.79)).conflict)
    }

    @Test fun entryStartsOnceAndManualStopSuppressionSurvivesRecovery() {
        configure()
        val started = event("entry", INSIDE, 1100, "site")
        assertNotNull(started.startedSessionId)
        val version = repository.snapshot().version
        val retry = event("entry", INSIDE, 1100, "site", received = 1200)
        assertTrue(retry.replayed)
        assertEquals(started, retry.copy(replayed = false))
        assertEquals(version, repository.snapshot().version)
        assertNull(stop("manual-stop", 1300).conflict)
        reopen()
        assertTrue(repository.automationPolicies().single().suppressed)
        assertNull(event("still-inside", INSIDE, 1350, "site").startedSessionId)
        assertNull(manualStart("explicit-start", 1360).conflict)
        assertNull(stop("explicit-stop", 1370).conflict)
        event("qualified-exit", OUTSIDE, 1400, "site")
        assertFalse(repository.automationPolicies().single().suppressed)
        assertNotNull(event("qualified-reentry", INSIDE, 1500, "site").startedSessionId)
    }

    @Test fun manualStopWithNoKnownPresenceDoesNotBlockTheNextArrival() {
        configure()
        // Work timed manually away from the site proves nothing about being inside it,
        // so the next arrival must not wait for an exit Android never reports.
        assertNull(manualStart("manual-away", 1100).conflict)
        assertNull(stop("manual-away-stop", 1200).conflict)
        assertFalse(repository.automationPolicies().single().suppressed)
        assertNotNull(event("next-arrival", INSIDE, 1300, "site").startedSessionId)
    }

    @Test fun arrivalAfterMonitoringFaultStartsWithoutWaitingForAnExit() {
        configure(grace = 1)
        event("outside", OUTSIDE, 1100, "site")
        clock = 1200
        repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE)
        assertFalse(repository.automationPolicies().single().armed)
        val started = event("arrival-after-fault", INSIDE, 1300, "site")
        assertNotNull(started.startedSessionId)
        assertTrue(repository.automationPolicies().single().armed)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
    }

    @Test fun currentFixSavedDuringWorkSeedsPresenceSoExitStartsGrace() {
        val site = GeofenceStore.Site("site", job, "Synthetic work", 10.0, 20.0)
        val remote = GeofenceStore.Site("remote", job, "Synthetic remote", 11.0, 21.0)
        assertNull(saveSite(site).conflict)
        assertNull(saveSite(remote).conflict)
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 1)).conflict)
        assertNull(manualStart("manual-before-update", 1100).conflict)
        val session = repository.snapshot().running!!.id

        clock = 1300
        val updatedSite = site.copy(radiusMeters = 200.0)
        val fix = GeofenceStore.CurrentFix(10.0, 20.0, 12.0, 1250)
        assertNull(repository.saveSite("save-current-site", repository.snapshot().version, updatedSite, fix).conflict)
        assertEquals(session, repository.snapshot().running!!.id)
        assertEquals(INSIDE, repository.automationPolicies().single().lastPresence)
        assertFalse(repository.automationPolicies().single().armed)

        event("exit-after-current-fix", OUTSIDE, 1400, "site")
        val pending = repository.pendingDeparture()!!
        assertEquals(TimerRepository.Departure(session, 1400, 61_400), pending)
        clock = pending.deadlineUtcMillis
        assertEquals(TimerRepository.DepartureResult.FINALIZED,
            repository.finalizeDeparture(session, clock, pending.deadlineUtcMillis))
        assertNull(repository.snapshot().running)
        SQLiteDatabase.openOrCreateDatabase(
            RuntimeEnvironment.getApplication().getDatabasePath("clockrove.db"), null,
        ).use { db ->
            db.rawQuery("SELECT end_ms FROM sessions WHERE id=?", arrayOf(session)).use {
                assertTrue(it.moveToFirst()); assertEquals(1400, it.getLong(0))
            }
            db.rawQuery("SELECT fingerprint FROM commands", null).use { rows ->
                while (rows.moveToNext()) assertFalse(rows.getString(0).contains("1250"))
            }
        }
    }

    @Test fun savingACurrentInsideFixStartsWorkWithoutAReentryCallback() {
        val site = GeofenceStore.Site("site", job, "Synthetic work", 10.0, 20.0)
        assertNull(saveSite(site).conflict)
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 1)).conflict)
        clock = 1300
        assertNull(repository.saveSite("save-current-idle", repository.snapshot().version,
            site.copy(radiusMeters = 200.0), GeofenceStore.CurrentFix(10.0, 20.0, 12.0, 1250)).conflict)
        assertEquals(job, repository.snapshot().running?.jobId)
        assertEquals(1300L, repository.snapshot().running?.startUtcMillis)
        // The fix still proves membership, so the matching exit starts the grace period.
        assertNull(event("inside-confirmation", INSIDE, 1350, "site").startedSessionId)
        event("exit-after-fix", OUTSIDE, 1400, "site")
        assertEquals(1400 + 60_000L, repository.pendingDeparture()?.deadlineUtcMillis)
    }

    @Test fun inaccurateCurrentFixCannotCreateFalseDepartureBaseline() {
        val site = GeofenceStore.Site("site", job, "Synthetic work", 10.0, 20.0, 50.0)
        assertNull(saveSite(site).conflict)
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 1)).conflict)
        assertNull(manualStart("manual-before-inaccurate-fix", 1100).conflict)
        clock = 1300
        assertNull(repository.saveSite("save-inaccurate-current-site", repository.snapshot().version,
            site.copy(radiusMeters = 60.0), GeofenceStore.CurrentFix(10.0, 20.0, 100.0, 1250)).conflict)
        assertEquals(UNKNOWN, repository.automationPolicies().single().lastPresence)

        event("exit-after-inaccurate-fix", OUTSIDE, 1400, "site")

        assertNull(repository.pendingDeparture())
        assertNotNull(repository.snapshot().running)
    }

    @Test fun overlappingSitesUseLatestExitAndKnownTimelyReentryWinsOverDelayedWake() {
        configure(ids = listOf("a", "b"), grace = 1)
        event("outside", OUTSIDE, 1100, "a", "b")
        val session = event("inside", INSIDE, 1500, "a", "b").startedSessionId!!
        event("exit-a", OUTSIDE, 2000, "a")
        assertNull(repository.pendingDeparture())
        event("exit-b-later-delivery", OUTSIDE, 1900, "b", received = 2100)
        assertEquals(TimerRepository.Departure(session, 2000, 62000), repository.pendingDeparture())
        event("return-before-deadline", INSIDE, 61999, "b", received = 70000)
        assertNull(repository.pendingDeparture())
        assertEquals(session, repository.snapshot().running!!.id)
        repository.recordLocation(TimerRepository.LocationPoint("kept", session, 70000, 70010, 10.0, 20.0, 30.0))
        event("leave-again", OUTSIDE, 76000, "b")
        repository.recordLocation(TimerRepository.LocationPoint("pruned", session, 80000, 80010, 10.1, 20.1, 30.0))
        reopen()
        assertEquals(TimerRepository.DepartureResult.FINALIZED, repository.finalizeDeparture(session, 150000))
        assertEquals(listOf("kept"), repository.locationPoints(session).map { it.id })
        clock = 155000
        repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        val late = event("late-timely-reentry", INSIDE, 100000, "b", received = 160000)
        assertEquals("TRANSITION_NEEDS_REVIEW", late.conflict)
        assertNull(repository.snapshot().running)
        assertEquals(setOf(job), repository.geofenceReviewJobs())
        clock = 170000
        assertNull(repository.acceptGeofenceReview("accept-history", repository.snapshot().version, job).conflict)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        val accepted = event("inside-after-review", INSIDE, 180000, "b")
        assertNotNull(accepted.startedSessionId)
        event("outside-after-review", OUTSIDE, 190000, "a", "b")
        assertEquals(accepted.startedSessionId, repository.pendingDeparture()?.sessionId)
        assertNull(event("new-entry-after-review", INSIDE, 200000, "b").startedSessionId)
        assertEquals(accepted.startedSessionId, repository.snapshot().running?.id)
        SQLiteDatabase.openOrCreateDatabase(RuntimeEnvironment.getApplication().getDatabasePath("clockrove.db"), null).use { db ->
            db.rawQuery("SELECT end_ms FROM sessions WHERE id=?", arrayOf(session)).use {
                assertTrue(it.moveToFirst()); assertEquals(76000L, it.getLong(0))
            }
        }
    }

    @Test fun unavailableReceiptKeyBlocksAutomaticFinalizationButKeepsManualStopAvailable() {
        configure(grace = 1)
        event("outside", OUTSIDE, 1100, "site")
        val session = event("entry", INSIDE, 2000, "site").startedSessionId!!
        event("exit", OUTSIDE, 3000, "site")
        digestUnavailable = true
        assertEquals("GEOFENCE_RECEIPTS_UNAVAILABLE", event("return-during-key-failure", INSIDE, 4000, "site").conflict)
        assertEquals(TimerRepository.DepartureResult.NEEDS_REVIEW, repository.finalizeDeparture(session, 100000))
        assertEquals(session, repository.snapshot().running!!.id)
        assertNull(stop("manual-during-key-failure", 100100).conflict)
        assertNull(repository.pendingDeparture())
        assertNull(repository.snapshot().running)
    }

    @Test fun invalidClockEventsRequireReviewButProviderFailuresPreserveVerifiedExit() {
        configure(grace = 1)
        event("outside", OUTSIDE, 1100, "site")
        val first = event("entry", INSIDE, 2000, "site").startedSessionId!!
        event("exit", OUTSIDE, 3000, "site")
        assertEquals("INVALID_GEOFENCE_EVENT", event("future-return", INSIDE, 5000, "site", received = 4000).conflict)
        assertEquals(TimerRepository.DepartureResult.NEEDS_REVIEW, repository.finalizeDeparture(first, 100000))
        assertNull(stop("manual-after-clock-error", 100100).conflict)
        clock = 110000
        assertNull(repository.acceptGeofenceReview("review-clock-error", repository.snapshot().version, job).conflict)
        event("fresh-outside", OUTSIDE, 111000, "site")
        val second = event("fresh-entry", INSIDE, 112000, "site").startedSessionId!!
        event("fresh-exit", OUTSIDE, 113000, "site")
        clock = 114000
        assertEquals("PROVIDER_UNAVAILABLE", repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE).conflict)
        assertEquals(TimerRepository.DepartureResult.FINALIZED, repository.finalizeDeparture(second, 200000))
        assertNull(repository.snapshot().running)
    }

    @Test fun freshFactsRecoverIdleFaultsAndTimelyReturnsWithoutExtraManualApproval() {
        configure(grace = 1)
        event("outside", OUTSIDE, 1100, "site")
        clock = 1200
        repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        val session = event("inside-after-idle-fault", INSIDE, 1300, "site").startedSessionId!!
        event("leave", OUTSIDE, 1400, "site")
        clock = 1500
        repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        event("known-timely-return", INSIDE, 1600, "site")
        assertNull(repository.pendingDeparture())
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        assertEquals(session, repository.snapshot().running!!.id)
    }

    @Test fun lateExitDoesNotOverrideNewerInsideOrBlockFutureDeparture() {
        configure(grace = 1)
        event("outside", OUTSIDE, 1100, "site")
        event("entry", INSIDE, 2000, "site")
        event("newer-inside", INSIDE, 100000, "site")
        assertEquals("TRANSITION_IGNORED", event("late-exit", OUTSIDE, 5000, "site", received = 110000).conflict)
        clock = 120000
        repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE)
        assertNull(stop("manual-end-after-late-exit", 130000).conflict)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        assertNull(manualStart("new-manual-work", 140000).conflict)
        val current = repository.snapshot().running!!.id
        event("new-work-inside", INSIDE, 150000, "site")
        event("new-work-exit", OUTSIDE, 160000, "site")
        assertEquals(TimerRepository.DepartureResult.FINALIZED, repository.finalizeDeparture(current, 230000))
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        clock = 240000
        assertNull(repository.acceptGeofenceReview("accept-historical-record", repository.snapshot().version, job).conflict)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
    }

    @Test fun zeroGraceClosesAtExitAndAQualifiedLaterEntryStartsNewWork() {
        configure(grace = 0)
        event("outside", OUTSIDE, 1100, "site")
        val first = event("entry", INSIDE, 2000, "site").startedSessionId!!
        event("zero-exit", OUTSIDE, 3000, "site")
        assertNull(repository.snapshot().running)
        assertNull(repository.pendingDeparture())
        val next = event("later-entry", INSIDE, 4000, "site")
        assertNotNull(next.startedSessionId)
        assertNotEquals(first, next.startedSessionId)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
    }

    @Test fun paidTravelAndOtherJobsNeverSwitchTheActiveSession() {
        val other = repository.createJob("Synthetic other")
        configure(departure = false)
        configure(other, listOf("other-site"))
        event("both-out", OUTSIDE, 1100, "site", "other-site")
        val first = event("first-entry", INSIDE, 2000, "site").startedSessionId!!
        event("travel", OUTSIDE, 3000, "site")
        assertNull(repository.pendingDeparture())
        val otherEntry = event("other-entry", INSIDE, 4000, "other-site")
        assertNull(otherEntry.startedSessionId)
        assertTrue(otherEntry.choices.isEmpty())
        assertEquals(first, repository.snapshot().running!!.id)
        stop("stop-travel", 5000)
        event("duplicate-inside", INSIDE, 5100, "other-site")
        assertNull(repository.snapshot().running)
        event("other-out", OUTSIDE, 5200, "other-site")
        assertNotNull(event("other-back", INSIDE, 5300, "other-site").startedSessionId)
    }

    @Test fun uniqueArrivalDuringDepartureGraceHandsOffAtRecordedBoundaries() {
        val second = repository.createJob("Synthetic second")
        configure(grace = 30)
        configure(second, listOf("second-site"))
        event("both-out", OUTSIDE, 1100, "site", "second-site")
        val first = event("first-entry", INSIDE, 2000, "site").startedSessionId!!
        event("first-exit", OUTSIDE, 3000, "site")
        val pending = TimerRepository.Departure(first, 3000, 3000 + 30 * 60_000L)
        assertEquals(pending, repository.pendingDeparture())
        assertEquals(pending, repository.widgetSnapshot(1).departure)

        val handoff = event("second-entry", INSIDE, 4500, "second-site")

        val running = repository.snapshot().running!!
        assertEquals(second, running.jobId)
        assertEquals(4500L, running.startUtcMillis)
        assertEquals(running.id, handoff.startedSessionId)
        assertNull(repository.pendingDeparture())
        assertNull(repository.widgetSnapshot(1).departure)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        SQLiteDatabase.openOrCreateDatabase(
            RuntimeEnvironment.getApplication().getDatabasePath("clockrove.db"), null,
        ).use { db ->
            db.rawQuery("SELECT end_ms FROM sessions WHERE id=?", arrayOf(first)).use {
                assertTrue(it.moveToFirst()); assertEquals(3000L, it.getLong(0))
            }
            db.rawQuery("SELECT start_ms FROM sessions WHERE id=?", arrayOf(running.id)).use {
                assertTrue(it.moveToFirst()); assertEquals(4500L, it.getLong(0))
            }
        }
    }

    @Test fun arrivalAtAFaultDisarmedSiteStillHandsOffDuringTheRunningJobsGrace() {
        val other = repository.createJob("Synthetic other")
        configure(grace = 30)
        configure(other, listOf("other-site"))
        event("both-out", OUTSIDE, 1100, "site", "other-site")
        val otherSession = event("other-entry", INSIDE, 2000, "other-site").startedSessionId!!
        event("other-exit", OUTSIDE, 3000, "other-site")
        assertEquals(TimerRepository.Departure(otherSession, 3000, 3000 + 30 * 60_000L), repository.pendingDeparture())

        // A monitoring fault disarms the idle arriving job. The handoff must not
        // depend on that job still being armed from an older observation.
        clock = 3500
        repository.geofenceProblem(TimerRepository.GeofenceProblem.PROVIDER_UNAVAILABLE)
        assertFalse(repository.automationPolicies().first { it.settings.jobId == job }.armed)

        val handoff = event("arrival-at-first", INSIDE, 3600, "site")

        val running = repository.snapshot().running!!
        assertEquals(job, running.jobId)
        assertEquals(3600L, running.startUtcMillis)
        assertEquals(running.id, handoff.startedSessionId)
        assertNull(repository.pendingDeparture())
        SQLiteDatabase.openOrCreateDatabase(
            RuntimeEnvironment.getApplication().getDatabasePath("clockrove.db"), null,
        ).use { db ->
            db.rawQuery("SELECT end_ms FROM sessions WHERE id=?", arrayOf(otherSession)).use {
                assertTrue(it.moveToFirst()); assertEquals(3000L, it.getLong(0))
            }
        }
    }

    @Test fun arrivalAfterAMissedExitHandsOffOnceWorkElsewhereProvesTheInsideFactStale() {
        val other = repository.createJob("Synthetic other")
        configure(grace = 30)
        configure(other, listOf("other-site"))
        event("both-out", OUTSIDE, 1100, "site", "other-site")
        // The earlier visit to the first site ended with a manual stop inside and no exit fact.
        assertNotNull(event("first-entry", INSIDE, 1200, "site").startedSessionId)
        assertNull(stop("stop-at-first", 1300).conflict)
        // Clocking in at the other job afterwards disproves "still inside the first site".
        val otherSession = event("other-entry", INSIDE, 2000, "other-site").startedSessionId!!
        event("other-exit", OUTSIDE, 3000, "other-site")
        assertEquals(TimerRepository.Departure(otherSession, 3000, 3000 + 30 * 60_000L), repository.pendingDeparture())

        val handoff = event("return-to-first", INSIDE, 3600, "site")

        val running = repository.snapshot().running!!
        assertEquals(job, running.jobId)
        assertEquals(3600L, running.startUtcMillis)
        assertEquals(running.id, handoff.startedSessionId)
        assertNull(repository.pendingDeparture())
        assertFalse(repository.automationPolicies().first { it.settings.jobId == job }.suppressed)
    }

    @Test fun ambiguousArrivalsDuringGraceKeepThePendingDepartureUnswitched() {
        val second = repository.createJob("Synthetic second")
        val third = repository.createJob("Synthetic third")
        configure(grace = 30)
        configure(second, listOf("second-site"))
        configure(third, listOf("third-site"))
        event("all-out", OUTSIDE, 1100, "site", "second-site", "third-site")
        val first = event("first-entry", INSIDE, 2000, "site").startedSessionId!!
        event("first-exit", OUTSIDE, 3000, "site")
        val pending = repository.pendingDeparture()

        val ambiguous = event("ambiguous-entry", INSIDE, 4500, "second-site", "third-site")

        assertNull(ambiguous.startedSessionId)
        assertTrue(ambiguous.choices.isEmpty())
        assertEquals(first, repository.snapshot().running!!.id)
        assertEquals(pending, repository.pendingDeparture())
    }

    @Test fun arrivalBeforeTheRecordedDepartureCannotOverlapAFutureHandoff() {
        val second = repository.createJob("Synthetic second")
        configure(grace = 30)
        configure(second, listOf("second-site"))
        event("both-out", OUTSIDE, 1100, "site", "second-site")
        val first = event("first-entry", INSIDE, 2000, "site").startedSessionId!!
        event("second-still-out", OUTSIDE, 3100, "second-site")
        event("first-exit", OUTSIDE, 4000, "site")
        val pending = repository.pendingDeparture()
        assertEquals(TimerRepository.Departure(first, 4000, 4000 + 30 * 60_000L), pending)

        val early = event("second-entry-before-exit", INSIDE, 3900, "second-site", received = 4100)

        assertNull(early.startedSessionId)
        assertEquals(first, repository.snapshot().running!!.id)
        assertEquals(pending, repository.pendingDeparture())
        val returnHome = event("timely-return", INSIDE, 4200, "site")
        assertNull(returnHome.startedSessionId)
        assertNull(repository.pendingDeparture())
        assertEquals(first, repository.snapshot().running!!.id)
    }

    @Test fun multipleEligibleJobsRequireChoiceWithoutCreatingAnySession() {
        val other = repository.createJob("Synthetic second")
        configure()
        configure(other, listOf("other-site"))
        event("both-out", OUTSIDE, 1100, "site", "other-site")
        val result = event("ambiguous-entry", INSIDE, 2000, "site", "other-site")
        assertEquals(setOf(job, other), result.choices)
        assertNull(result.startedSessionId)
        assertNull(repository.snapshot().running)
        assertTrue(result.choiceRequired)
        val replay = event("ambiguous-entry", INSIDE, 2000, "site", "other-site")
        assertTrue(replay.replayed)
        assertTrue(replay.choiceRequired)
        assertTrue(replay.choices.isEmpty())
        SQLiteDatabase.openOrCreateDatabase(RuntimeEnvironment.getApplication().getDatabasePath("clockrove.db"), null).use { db ->
            db.rawQuery("SELECT c.id,c.fingerprint,r.payload FROM commands c JOIN geofence_event_results r ON r.id=c.id", null).use {
                while (it.moveToNext()) {
                    assertTrue(it.getString(0).matches(Regex("geofence/[0-9a-f]{64}")))
                    assertTrue(it.getString(1).matches(Regex("[0-9a-f]{64}")))
                    val payload = it.getString(2)
                    assertFalse(payload.contains(job))
                    assertFalse(payload.contains(other))
                    repository.sites().forEach { site -> assertFalse(payload.contains(site.registrationKey)) }
                }
            }
        }
    }

    @Test fun configurationRotatesKeysButLabelOnlyEditsPreserveFactsAndPendingBoundary() {
        configure()
        event("outside", OUTSIDE, 1100, "site")
        val session = event("entry", INSIDE, 1300, "site").startedSessionId!!
        event("exit", OUTSIDE, 1400, "site")
        val before = repository.sites().single()
        val pending = repository.pendingDeparture()
        assertNull(saveSite(before.copy(name = "Renamed site")).conflict)
        assertEquals(before.registrationKey, repository.sites().single().registrationKey)
        assertEquals(pending, repository.pendingDeparture())
        clock = 1500
        assertNull(saveSite(before.copy(latitude = 11.0)).conflict)
        assertNotEquals(before.registrationKey, repository.sites().single().registrationKey)
        assertNull(repository.pendingDeparture())
        val version = repository.snapshot().version
        repository.geofenceEvent("old-registration", setOf(before.registrationKey), INSIDE, 1600, 1610)
        assertEquals(version, repository.snapshot().version)
        event("cached-before-config", INSIDE, 1450, "site", received = 1700)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        assertEquals(session, repository.snapshot().running!!.id)
        event("fresh-inside", INSIDE, 1800, "site")
        event("fresh-outside", OUTSIDE, 1900, "site")
        assertNotNull(repository.pendingDeparture())
        assertNull(settings(GeofenceStore.Settings(job, enabled = false)).conflict)
        assertNull(repository.pendingDeparture())
        assertTrue(repository.sitesToRegister().isEmpty())
        assertEquals(session, repository.snapshot().running!!.id)
    }

    @Test fun settingsEditWhileAwayKeepsArmingForTheNextArrival() {
        configure()
        event("outside", OUTSIDE, 1100, "site")
        assertTrue(repository.automationPolicies().single().armed)
        clock = 1200
        // Changing the departure grace while away must not demand another exit and entry.
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 0)).conflict)
        val policy = repository.automationPolicies().single()
        assertTrue(policy.armed)
        assertEquals(OUTSIDE, policy.lastPresence)
        assertNotNull(event("arrival-after-settings-edit", INSIDE, 1300, "site").startedSessionId)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
    }

    @Test fun radiusEditWhileClockedInStillClocksOutOnExit() {
        configure(grace = 0)
        event("outside", OUTSIDE, 1100, "site")
        val session = event("entry", INSIDE, 1300, "site").startedSessionId!!
        clock = 1400
        assertNull(saveSite(repository.sites().single().copy(radiusMeters = 200.0)).conflict)
        assertEquals(INSIDE, repository.automationPolicies().single().lastPresence)
        event("exit-after-radius-edit", OUTSIDE, 1500, "site")
        assertNull(repository.snapshot().running)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        SQLiteDatabase.openOrCreateDatabase(
            RuntimeEnvironment.getApplication().getDatabasePath("clockrove.db"), null,
        ).use { db ->
            db.rawQuery("SELECT end_ms FROM sessions WHERE id=?", arrayOf(session)).use {
                assertTrue(it.moveToFirst()); assertEquals(1500L, it.getLong(0))
            }
        }
    }

    @Test fun manualStopThenSettingsEditThenRestartStillClocksOutOnExit() {
        configure(grace = 5)
        event("outside", OUTSIDE, 1100, "site")
        val first = event("entry", INSIDE, 1300, "site").startedSessionId!!
        assertNull(stop("manual-stop-inside", 1400).conflict)
        clock = 1450
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 0)).conflict)
        assertTrue(repository.automationPolicies().single().suppressed)
        assertNull(manualStart("manual-restart-inside", 1500).conflict)
        assertNotEquals(first, repository.snapshot().running!!.id)
        event("exit-after-restart", OUTSIDE, 1600, "site")
        assertNull(repository.snapshot().running)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
    }

    @Test fun graceEditWhileAwayKeepsTheRecordedExitAndAppliesTheNewDeadline() {
        configure(grace = 30)
        event("outside", OUTSIDE, 1100, "site")
        val session = event("entry", INSIDE, 1300, "site").startedSessionId!!
        event("exit", OUTSIDE, 1400, "site")
        assertEquals(TimerRepository.Departure(session, 1400, 1400 + 30 * 60_000L), repository.pendingDeparture())
        clock = 1500
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 0)).conflict)
        assertEquals(TimerRepository.Departure(session, 1400, 1400), repository.pendingDeparture())
        assertEquals(TimerRepository.DepartureResult.FINALIZED, repository.finalizeDeparture(session, 1600))
        assertNull(repository.snapshot().running)
    }

    @Test fun reenablingAutomationWhileAwayArmsTheNextArrival() {
        configure(grace = 0)
        event("outside", OUTSIDE, 1100, "site")
        clock = 1200
        assertNull(settings(GeofenceStore.Settings(job, enabled = false)).conflict)
        clock = 1250
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 0)).conflict)
        assertTrue(repository.automationPolicies().single().armed)
        assertNotNull(event("arrival-after-reenable", INSIDE, 1300, "site").startedSessionId)
    }

    @Test fun savingAPositionThenEnablingStartsTheClockWithoutAReentry() {
        clock = 1100
        val site = GeofenceStore.Site("site", job, "Synthetic work", 10.0, 20.0)
        assertNull(saveSite(site, GeofenceStore.CurrentFix(10.0, 20.0, 8.0, 1090)).conflict)
        assertNull(repository.snapshot().running)
        clock = 1200
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 30)).conflict)
        assertEquals(job, repository.snapshot().running?.jobId)
    }

    @Test fun enablingThenSavingAPositionStartsTheClockWithoutAReentry() {
        val site = GeofenceStore.Site("site", job, "Synthetic work", 10.0, 20.0)
        assertNull(saveSite(site).conflict)
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 30)).conflict)
        assertNull(repository.snapshot().running)
        clock = 1300
        assertNull(repository.saveSite("fix-after-enable", repository.snapshot().version, site,
            GeofenceStore.CurrentFix(10.0, 20.0, 6.0, 1290)).conflict)
        assertEquals(job, repository.snapshot().running?.jobId)
        assertEquals(1300L, repository.snapshot().running?.startUtcMillis)
    }

    @Test fun resavingTheSameConfigurationDoesNotStartButEnablingAutoStartDoes() {
        val site = GeofenceStore.Site("site", job, "Synthetic work", 10.0, 20.0)
        assertNull(repository.saveSite("site-with-fix", repository.snapshot().version, site,
            GeofenceStore.CurrentFix(10.0, 20.0, 5.0, 990)).conflict)
        clock = 1100
        val manualOnly = GeofenceStore.Settings(job, true, false, true, 30)
        assertNull(settings(manualOnly).conflict)
        assertNull(repository.snapshot().running)
        clock = 1150
        assertNull(settings(manualOnly).conflict)
        assertNull(repository.snapshot().running)
        clock = 1200
        assertNull(settings(manualOnly.copy(autoStart = true)).conflict)
        assertEquals(job, repository.snapshot().running?.jobId)
    }

    @Test fun aManualStopInsideKeepsSuppressionSoEditingSettingsDoesNotRestart() {
        configure(grace = 30)
        event("outside", OUTSIDE, 1100, "site")
        assertNotNull(event("entry", INSIDE, 1200, "site").startedSessionId)
        assertNull(stop("manual-stop-inside", 1300).conflict)
        assertTrue(repository.automationPolicies().single().suppressed)
        clock = 1400
        assertNull(settings(GeofenceStore.Settings(job, true, true, true, 45)).conflict)
        assertNull(repository.snapshot().running)
    }

    @Test fun capacityValidationPreservesSettingsAndRegistrationKeysAndKeepsRetryOutcome() {
        configure(ids = (1..100).map { "site-$it" })
        val before = repository.sites()
        val version = repository.snapshot().version
        val site = GeofenceStore.Site("overflow", job, "Synthetic overflow", 10.0, 20.0)
        val failure = repository.saveSite("overflow-command", version, site)
        assertEquals("SITE_CAPACITY_EXCEEDED", failure.conflict)
        assertEquals(before, repository.sites())
        assertEquals(version, repository.snapshot().version)
        val other = repository.createJob("Synthetic inactive")
        val off = GeofenceStore.Site("off-site", other, "Synthetic off", 10.0, 20.0)
        assertNull(saveSite(off).conflict)
        assertEquals("SITE_CAPACITY_EXCEEDED", settings(GeofenceStore.Settings(other, enabled = true)).conflict)
        assertFalse(repository.automationPolicies().first { it.settings.jobId == other }.settings.enabled)
        assertEquals(100, repository.sitesToRegister().size)
        assertNull(repository.removeSite("remove", repository.snapshot().version, "site-100").conflict)
        assertEquals(failure, repository.saveSite("overflow-command", version, site))
        assertNull(settings(GeofenceStore.Settings(other, enabled = true)).conflict)
        assertEquals(100, repository.sitesToRegister().size)
        assertEquals("INVALID_SITE", saveSite(site.copy(radiusMeters = 1.79)).conflict)
        assertEquals("INVALID_SITE", saveSite(site.copy(latitude = Double.NaN)).conflict)
    }

    @Test fun oldEventsCannotOverrideManualWorkAndCommandIdsShareOneDedupBoundary() {
        configure()
        event("out", OUTSIDE, 1100, "site")
        event("in", INSIDE, 1300, "site")
        stop("manual-stop", 1400)
        val late = event("late", OUTSIDE, 1350, "site", received = 1500)
        assertEquals("TRANSITION_IGNORED", late.conflict)
        assertTrue(repository.geofenceReviewJobs().isEmpty())
        assertTrue(repository.automationPolicies().single().suppressed)
        assertNull(repository.snapshot().running)
        assertNull(manualStart("manual-overrides-review", 1600).conflict)
        assertEquals("COMMAND_ID_REUSED", repository.executeFromSurface(repository.geofenceCommandId("late"), repository.snapshot().version,
            TimerRepository.Action.STOP, null, TimerRepository.Origin.WIDGET).conflict)
        assertEquals("COMMAND_ID_REUSED", event("late", INSIDE, 1700, "site").conflict)
        assertNotNull(repository.snapshot().running)
    }

    @Test(timeout = 20000) fun simultaneousManualStopAndNativeExitLeaveNoOpenSessionOrCandidate() {
        configure()
        event("out", OUTSIDE, 1100, "site")
        event("in", INSIDE, 1300, "site")
        val pool = Executors.newFixedThreadPool(2)
        val ready = CountDownLatch(1)
        try {
            val exit = pool.submit { ready.await(); event("concurrent-exit", OUTSIDE, 1500, "site") }
            val stopTask = pool.submit {
                ready.await()
                // A fresh native intent captures its version at the serialized boundary.
                synchronized(repository) { stop("concurrent-stop", 1600) }
            }
            ready.countDown()
            exit.get(10, TimeUnit.SECONDS)
            stopTask.get(10, TimeUnit.SECONDS)
            assertNull(repository.snapshot().running)
            assertNull(repository.pendingDeparture())
        } finally { pool.shutdownNow() }
    }

    @Test fun schemaTenUpgradePreservesSmallSiteAndQualifiedArrival() {
        assertNull(saveSite(GeofenceStore.Site("site", job, "Synthetic small site", 10.0, 20.0, 15.0)).conflict)
        assertNull(settings(GeofenceStore.Settings(job, true, true)).conflict)
        event("pre-upgrade-exit", OUTSIDE, 2000, "site")
        val original = repository.sitesToRegister().single()
        repository.close()

        val app = RuntimeEnvironment.getApplication()
        SQLiteDatabase.openDatabase(app.getDatabasePath("clockrove.db").path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP TABLE job_invoice_billing_policy")
            db.execSQL("DROP TABLE invoice_billing_defaults")
            db.execSQL("DROP TABLE actual_costs")
            db.execSQL("DROP TABLE location_deletion_ranges")
            db.version = 10
        }
        repository = TimerRepository(app, eventDigest = ::fixtureDigest) { clock }

        assertEquals(original, repository.sitesToRegister().single())
        assertNotNull(event("post-upgrade-entry", INSIDE, 3000, "site").startedSessionId)
        assertEquals(job, repository.snapshot().running!!.jobId)
    }

    @Test fun schemaThreeUpgradePreservesPendingAndPointsAndFailedUpgradeRollsBack() {
        repository.close()
        val app = RuntimeEnvironment.getApplication()
        app.deleteDatabase("clockrove.db")
        fun legacy(conflictingIndex: Boolean) {
            SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath("clockrove.db"), null).use { db ->
                javaClass.getResourceAsStream("/schema_v3.sql")!!.bufferedReader().use { input ->
                    input.readText().split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { db.execSQL(it) }
                }
                db.execSQL("INSERT INTO jobs VALUES ('old-job','Synthetic old',0)")
                db.execSQL("INSERT INTO sessions VALUES ('old-session','old-job',1000,NULL,'Etc/UTC',0,'MANUAL')")
                db.execSQL("INSERT INTO location_points VALUES ('old-point','old-session',1500,1600,10.0,20.0,30.0)")
                db.execSQL("INSERT INTO pending_departure VALUES ('old-session',2000,62000)")
                if (conflictingIndex) db.execSQL("CREATE INDEX sites_job ON jobs(name)")
                db.version = 3
            }
        }
        legacy(false)
        repository = TimerRepository(app, eventDigest = ::fixtureDigest) { clock }
        assertEquals("old-session", repository.snapshot().running!!.id)
        assertEquals(listOf("old-point"), repository.locationPoints("old-session").map { it.id })
        assertEquals(TimerRepository.Departure("old-session", 2000, 62000), repository.pendingDeparture())
        assertTrue(repository.sites().isEmpty())
        repository.close()
        app.deleteDatabase("clockrove.db")
        legacy(true)
        repository = TimerRepository(app, eventDigest = ::fixtureDigest) { clock }
        try { repository.snapshot(); fail("Conflicting migration accepted") }
        catch (_: android.database.sqlite.SQLiteException) { }
        SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath("clockrove.db"), null).use { db ->
            assertEquals(3, db.version)
            db.rawQuery("SELECT name FROM sqlite_master WHERE name='automation_policies'", null).use { assertFalse(it.moveToFirst()) }
            db.rawQuery("SELECT id FROM location_points", null).use { assertTrue(it.moveToFirst()); assertEquals("old-point", it.getString(0)) }
        }
    }
}
