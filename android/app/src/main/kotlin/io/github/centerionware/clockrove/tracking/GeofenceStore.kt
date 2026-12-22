package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import io.github.centerionware.clockrove.location.geofence.GeofenceMembership
import java.util.UUID

/** SQL helpers used only under TimerRepository's serialized transaction boundary. */
internal object GeofenceStore {
    private val siteTables = setOf("work_sites", "work_sites_new")

    data class Site(val id: String, val jobId: String, val name: String,
        val latitude: Double, val longitude: Double, val radiusMeters: Double = 150.0,
        val enabled: Boolean = true, val registrationKey: String = "")
    data class CurrentFix(val latitude: Double, val longitude: Double, val accuracyMeters: Double,
        val measuredUtcMillis: Long)
    data class Settings(val jobId: String, val enabled: Boolean = false,
        val autoStart: Boolean = false, val automaticDeparture: Boolean = true,
        val graceMinutes: Int = 30)
    data class Policy(val settings: Settings, val armed: Boolean, val suppressed: Boolean,
        val lastPresence: GeofenceMembership.Presence, val configuredUtcMillis: Long,
        val factsSinceUtcMillis: Long, val manualBarrierUtcMillis: Long?)
    data class Observation(val membership: GeofenceMembership.Result,
        val selection: GeofenceMembership.StartSelection, val changed: Boolean)

    fun createTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE automation_policies(job_id TEXT PRIMARY KEY REFERENCES jobs(id),enabled INTEGER NOT NULL DEFAULT 0 CHECK(enabled IN(0,1)),auto_start INTEGER NOT NULL DEFAULT 0 CHECK(auto_start IN(0,1)),automatic_departure INTEGER NOT NULL DEFAULT 1 CHECK(automatic_departure IN(0,1)),grace_minutes INTEGER NOT NULL DEFAULT 30 CHECK(grace_minutes BETWEEN 0 AND 1440),armed INTEGER NOT NULL DEFAULT 0 CHECK(armed IN(0,1)),suppressed INTEGER NOT NULL DEFAULT 0 CHECK(suppressed IN(0,1)),last_presence TEXT NOT NULL DEFAULT 'UNKNOWN' CHECK(last_presence IN('UNKNOWN','INSIDE','OUTSIDE')),configured_ms INTEGER NOT NULL,facts_since_ms INTEGER NOT NULL,manual_barrier_ms INTEGER)")
        createSiteTable(db, "work_sites")
        db.execSQL("CREATE INDEX sites_job ON work_sites(job_id)")
        db.execSQL("CREATE TABLE geofence_event_results(id TEXT PRIMARY KEY REFERENCES commands(id),payload TEXT NOT NULL)")
        db.execSQL("CREATE TABLE geofence_conflicts(session_id TEXT PRIMARY KEY REFERENCES sessions(id),job_id TEXT NOT NULL REFERENCES jobs(id),observed_ms INTEGER NOT NULL,reason TEXT NOT NULL,requires_history_review INTEGER NOT NULL DEFAULT 0 CHECK(requires_history_review IN(0,1)))")
        db.execSQL("CREATE TABLE finalized_departures(session_id TEXT PRIMARY KEY REFERENCES sessions(id),detected_ms INTEGER NOT NULL,deadline_ms INTEGER NOT NULL)")
    }

    /** Lift the old 150 m schema floor while preserving all persisted site state. */
    fun migrateSmallSiteRadius(db: SQLiteDatabase) {
        createSiteTable(db, "work_sites_new")
        db.execSQL("INSERT INTO work_sites_new(id,job_id,name,latitude,longitude,radius,enabled,registration_key,presence,observed_ms) SELECT id,job_id,name,latitude,longitude,radius,enabled,registration_key,presence,observed_ms FROM work_sites")
        db.execSQL("DROP TABLE work_sites")
        db.execSQL("ALTER TABLE work_sites_new RENAME TO work_sites")
        db.execSQL("CREATE INDEX sites_job ON work_sites(job_id)")
    }

    private fun createSiteTable(db: SQLiteDatabase, table: String) {
        db.execSQL("CREATE TABLE ${SqlIdent.quote(table, siteTables)}(id TEXT PRIMARY KEY,job_id TEXT NOT NULL REFERENCES jobs(id),name TEXT NOT NULL,latitude REAL NOT NULL CHECK(latitude BETWEEN -90 AND 90),longitude REAL NOT NULL CHECK(longitude BETWEEN -180 AND 180),radius REAL NOT NULL CHECK(radius BETWEEN 1.8 AND 10000),enabled INTEGER NOT NULL CHECK(enabled IN(0,1)),registration_key TEXT NOT NULL UNIQUE,presence TEXT NOT NULL DEFAULT 'UNKNOWN' CHECK(presence IN('UNKNOWN','INSIDE','OUTSIDE')),observed_ms INTEGER,CHECK((presence='UNKNOWN' AND observed_ms IS NULL) OR (presence!='UNKNOWN' AND observed_ms IS NOT NULL)))")
    }

    fun sites(db: SQLiteDatabase, enabledOnly: Boolean = false): List<Site> {
        val rows = if (enabledOnly) {
            db.rawQuery(
                "SELECT s.id,s.job_id,s.name,s.latitude,s.longitude,s.radius,s.enabled,s.registration_key FROM work_sites s JOIN jobs j ON j.id=s.job_id LEFT JOIN automation_policies p ON p.job_id=s.job_id WHERE j.archived=0 AND s.enabled=1 AND p.enabled=1 ORDER BY s.job_id,s.id",
                null,
            )
        } else {
            db.rawQuery(
                "SELECT s.id,s.job_id,s.name,s.latitude,s.longitude,s.radius,s.enabled,s.registration_key FROM work_sites s JOIN jobs j ON j.id=s.job_id LEFT JOIN automation_policies p ON p.job_id=s.job_id WHERE j.archived=0 ORDER BY s.job_id,s.id",
                null,
            )
        }
        return rows.use { cursor ->
            buildList { while (cursor.moveToNext()) add(Site(cursor.getString(0), cursor.getString(1),
                cursor.getString(2), cursor.getDouble(3), cursor.getDouble(4), cursor.getDouble(5),
                cursor.getInt(6) != 0, cursor.getString(7))) }
        }
    }

    fun policies(db: SQLiteDatabase): List<Policy> = db.rawQuery(
        "SELECT p.* FROM automation_policies p JOIN jobs j ON j.id=p.job_id WHERE j.archived=0 ORDER BY p.job_id", null,
    ).use { c -> buildList { while (c.moveToNext()) {
        fun int(name: String) = c.getInt(c.getColumnIndexOrThrow(name))
        fun long(name: String) = c.getLong(c.getColumnIndexOrThrow(name))
        add(Policy(Settings(c.getString(c.getColumnIndexOrThrow("job_id")), int("enabled") != 0,
            int("auto_start") != 0, int("automatic_departure") != 0, int("grace_minutes")),
            int("armed") != 0, int("suppressed") != 0,
            GeofenceMembership.Presence.valueOf(c.getString(c.getColumnIndexOrThrow("last_presence"))),
            long("configured_ms"), long("facts_since_ms"), if (c.isNull(c.getColumnIndexOrThrow("manual_barrier_ms"))) null else long("manual_barrier_ms")))
    } } }

    private fun ensurePolicy(db: SQLiteDatabase, jobId: String, now: Long) {
        db.execSQL("INSERT OR IGNORE INTO automation_policies(job_id,configured_ms,facts_since_ms) VALUES (?,?,?)", arrayOf<Any?>(jobId, now, now))
    }
    private fun jobAvailable(db: SQLiteDatabase, id: String) = db.rawQuery(
        "SELECT id FROM jobs WHERE id=? AND archived=0", arrayOf(id),
    ).use { it.moveToFirst() }

    /**
     * Configuration changes invalidate every old registration for this job. Editing a monitored
     * job does not move the worker, so the last known presence, arming and suppression survive:
     * rotated keys and the advanced fact barrier still reject stale callbacks, while the next real
     * arrival or exit can act immediately instead of demanding another physical exit and entry.
     * [resetMembership] is reserved for explicit review acceptance, archive/restore and first
     * enablement; [clearDeparture] for changes that invalidate a recorded exit boundary.
     */
    internal fun invalidate(db: SQLiteDatabase, jobId: String, now: Long,
        resetMembership: Boolean = false, clearDeparture: Boolean = false) {
        ensurePolicy(db, jobId, now)
        sites(db).filter { it.jobId == jobId }.forEach {
            db.execSQL("UPDATE work_sites SET registration_key=?,presence='UNKNOWN',observed_ms=NULL WHERE id=?",
                arrayOf(UUID.randomUUID().toString(), it.id))
        }
        if (resetMembership) {
            db.execSQL(
                "UPDATE automation_policies SET configured_ms=?,facts_since_ms=?,armed=0,suppressed=0,last_presence='UNKNOWN' WHERE job_id=?",
                arrayOf<Any?>(now, now, jobId),
            )
        } else {
            db.execSQL(
                "UPDATE automation_policies SET configured_ms=?,facts_since_ms=? WHERE job_id=?",
                arrayOf<Any?>(now, now, jobId),
            )
        }
        if (clearDeparture)
            db.execSQL("DELETE FROM pending_departure WHERE session_id IN (SELECT id FROM sessions WHERE job_id=?)", arrayOf(jobId))
    }

    fun saveSite(db: SQLiteDatabase, site: Site, now: Long, currentFix: CurrentFix? = null): String? {
        if (site.id.isBlank() || site.name.isBlank() || !site.latitude.isFinite() || site.latitude !in -90.0..90.0 ||
            !site.longitude.isFinite() || site.longitude !in -180.0..180.0 ||
            !site.radiusMeters.isFinite() || site.radiusMeters !in 1.8..10000.0) return "INVALID_SITE"
        if (!jobAvailable(db, site.jobId)) return "JOB_UNAVAILABLE"
        val previous = db.rawQuery("SELECT id,job_id,name,latitude,longitude,radius,enabled,registration_key FROM work_sites WHERE id=?", arrayOf(site.id)).use {
            if (!it.moveToFirst()) null else Site(it.getString(0), it.getString(1), it.getString(2),
                it.getDouble(3), it.getDouble(4), it.getDouble(5), it.getInt(6) != 0, it.getString(7))
        }
        if (previous != null && previous.jobId != site.jobId) return "SITE_JOB_IMMUTABLE"
        val unchanged = previous?.copy(registrationKey = "") == site.copy(registrationKey = "")
        val monitoringChanged = previous == null || previous.copy(name = site.name, registrationKey = "") !=
            site.copy(registrationKey = "")
        val fix = currentFix?.takeIf { validCurrentFix(site, it, now) }
        if (unchanged && fix == null) return null
        val active = policies(db).firstOrNull { it.settings.jobId == site.jobId }?.settings?.enabled == true
        val projected = sites(db, true).size - (if (active && previous?.enabled == true) 1 else 0) +
            (if (active && site.enabled) 1 else 0)
        if (projected > 100) return "SITE_CAPACITY_EXCEEDED"
        if (!unchanged && previous == null) {
            db.execSQL("INSERT INTO work_sites(id,job_id,name,latitude,longitude,radius,enabled,registration_key) VALUES (?,?,?,?,?,?,?,?)",
                arrayOf<Any?>(site.id, site.jobId, site.name, site.latitude, site.longitude, site.radiusMeters,
                    if (site.enabled) 1 else 0, UUID.randomUUID().toString()))
        } else if (!unchanged) {
            db.execSQL("UPDATE work_sites SET name=?,latitude=?,longitude=?,radius=?,enabled=? WHERE id=?",
                arrayOf<Any?>(site.name, site.latitude, site.longitude, site.radiusMeters, if (site.enabled) 1 else 0, site.id))
        }
        if (!unchanged) RevisionStore.snapshotRows(
            db, "work_sites", "site", BusinessSchema.siteColumns, now,
            jobColumn = "job_id", where = "id=?", args = arrayOf(site.id),
        )
        if (monitoringChanged || fix != null) {
            // A radius or label change keeps a recorded exit; only a moved centre, a disabled
            // site or a removed site invalidates where and when the worker left.
            val centerMoved = previous != null &&
                (previous.latitude != site.latitude || previous.longitude != site.longitude)
            invalidate(db, site.jobId, now, clearDeparture = !site.enabled || centerMoved)
        }
        if (fix != null) seedMembershipFromCurrentFix(db, site, fix)
        return null
    }

    private fun validCurrentFix(site: Site, fix: CurrentFix, now: Long): Boolean =
        site.enabled && fix.latitude.isFinite() && fix.latitude in -90.0..90.0 &&
            fix.longitude.isFinite() && fix.longitude in -180.0..180.0 &&
            fix.accuracyMeters.isFinite() && fix.accuracyMeters >= 0.0 &&
            fix.measuredUtcMillis > 0 && fix.measuredUtcMillis <= now &&
            now - fix.measuredUtcMillis <= CURRENT_FIX_MAX_AGE_MS &&
            site.latitude == fix.latitude && site.longitude == fix.longitude

    /**
     * A fresh setup fix seeds membership only; it never creates work or location history. The areas
     * keep the observation even before the job has automation settings, so enabling the toggles
     * afterwards still proves the worker is already inside instead of demanding a re-entry.
     */
    private fun seedMembershipFromCurrentFix(db: SQLiteDatabase, selected: Site, fix: CurrentFix) {
        val activeSites = sites(db).filter { it.jobId == selected.jobId && it.enabled }
        if (activeSites.none { it.id == selected.id }) return
        val seeded = activeSites.associate { candidate ->
            candidate.registrationKey to proximity(fix, candidate)
        }
        activeSites.forEach { candidate ->
            val presence = seeded.getValue(candidate.registrationKey)
            db.execSQL("UPDATE work_sites SET presence=?,observed_ms=? WHERE id=?",
                arrayOf<Any?>(presence.name,
                    if (presence == GeofenceMembership.Presence.UNKNOWN) null else fix.measuredUtcMillis,
                    candidate.id))
        }
        db.execSQL("UPDATE automation_policies SET last_presence=?,facts_since_ms=? WHERE job_id=?",
            arrayOf<Any?>(jobPresence(seeded.values).name, fix.measuredUtcMillis, selected.jobId))
    }

    private fun jobPresence(presences: Collection<GeofenceMembership.Presence>) = when {
        presences.any { it == GeofenceMembership.Presence.INSIDE } -> GeofenceMembership.Presence.INSIDE
        presences.isNotEmpty() && presences.all { it == GeofenceMembership.Presence.OUTSIDE } ->
            GeofenceMembership.Presence.OUTSIDE
        else -> GeofenceMembership.Presence.UNKNOWN
    }

    private fun proximity(fix: CurrentFix, site: Site): GeofenceMembership.Presence {
        val distance = distanceMeters(fix.latitude, fix.longitude, site.latitude, site.longitude)
        return when {
            distance - fix.accuracyMeters > site.radiusMeters -> GeofenceMembership.Presence.OUTSIDE
            distance + fix.accuracyMeters < site.radiusMeters -> GeofenceMembership.Presence.INSIDE
            else -> GeofenceMembership.Presence.UNKNOWN
        }
    }

    private fun distanceMeters(latitude: Double, longitude: Double, otherLatitude: Double, otherLongitude: Double): Double {
        val earthRadius = 6_371_000.0
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(otherLatitude)
        val deltaLat = lat2 - lat1
        val deltaLon = Math.toRadians(otherLongitude - longitude)
        val rawA = kotlin.math.sin(deltaLat / 2) * kotlin.math.sin(deltaLat / 2) +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) *
            kotlin.math.sin(deltaLon / 2) * kotlin.math.sin(deltaLon / 2)
        val a = rawA.coerceIn(0.0, 1.0)
        return 2 * earthRadius * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    }

    fun saveSettings(db: SQLiteDatabase, settings: Settings, now: Long): String? {
        if (settings.graceMinutes !in 0..1440) return "INVALID_GRACE"
        if (!jobAvailable(db, settings.jobId)) return "JOB_UNAVAILABLE"
        val previous = policies(db).firstOrNull { it.settings.jobId == settings.jobId }
        if (previous?.settings == settings) return null
        val siteCount = sites(db).count { it.jobId == settings.jobId && it.enabled }
        val projected = sites(db, true).size - (if (previous?.settings?.enabled == true) siteCount else 0) +
            (if (settings.enabled) siteCount else 0)
        if (projected > 100) return "SITE_CAPACITY_EXCEEDED"
        ensurePolicy(db, settings.jobId, now)
        db.execSQL("UPDATE automation_policies SET enabled=?,auto_start=?,automatic_departure=?,grace_minutes=? WHERE job_id=?",
            arrayOf<Any?>(if (settings.enabled) 1 else 0, if (settings.autoStart) 1 else 0,
                if (settings.automaticDeparture) 1 else 0, settings.graceMinutes, settings.jobId))
        val enabledChanged = previous?.settings?.enabled != settings.enabled
        val departureChanged = previous?.settings?.automaticDeparture != settings.automaticDeparture
        val graceChanged = previous?.settings?.graceMinutes != settings.graceMinutes
        // Editing or enabling a monitored job keeps its known membership: a worker configuring the
        // area they already stand in has entered it, and a worker configuring it from outside needs
        // the next arrival to count. A disabled or non-automatic policy has no exit to finalize.
        invalidate(db, settings.jobId, now, clearDeparture = enabledChanged || departureChanged)
        if (settings.enabled && settings.autoStart)
            db.execSQL("UPDATE automation_policies SET armed=1 WHERE job_id=? AND last_presence=? AND suppressed=0",
                arrayOf<Any?>(settings.jobId, GeofenceMembership.Presence.OUTSIDE.name))
        if (graceChanged && !enabledChanged && !departureChanged)
            db.execSQL("UPDATE pending_departure SET deadline_ms=detected_ms+? WHERE session_id IN (SELECT id FROM sessions WHERE job_id=? AND end_ms IS NULL)",
                arrayOf<Any?>(settings.graceMinutes * 60_000L, settings.jobId))
        return null
    }

    fun removeSite(db: SQLiteDatabase, siteId: String, now: Long): String? {
        val site = sites(db).firstOrNull { it.id == siteId } ?: return "SITE_UNAVAILABLE"
        db.execSQL("DELETE FROM work_sites WHERE id=?", arrayOf(siteId))
        RevisionStore.record(
            db, "site", siteId, site.jobId,
            mapOf("id" to siteId, "job_id" to site.jobId), now, deleted = true,
        )
        invalidate(db, site.jobId, now, clearDeparture = true)
        return null
    }

    /**
     * Caller runs this in the same transaction that commits the manual stop/switch.
     * Only a job the worker is known to be inside is suppressed: with no confirmed presence
     * there is no departure to wait for, and demanding one left the job unable to start on
     * the next real arrival because Android never reports an exit for a worker it never
     * placed inside the area.
     */
    fun manualStop(db: SQLiteDatabase, jobId: String, at: Long) {
        db.execSQL("DELETE FROM geofence_conflicts WHERE requires_history_review=0 AND session_id IN (SELECT id FROM sessions WHERE job_id=? AND end_ms IS NULL)", arrayOf(jobId))
        val presence = policies(db).firstOrNull { it.settings.jobId == jobId }?.lastPresence
        val outside = presence == GeofenceMembership.Presence.OUTSIDE
        val inside = presence == GeofenceMembership.Presence.INSIDE
        db.execSQL("UPDATE automation_policies SET suppressed=?,armed=?,manual_barrier_ms=CASE WHEN manual_barrier_ms IS NULL OR manual_barrier_ms<? THEN ? ELSE manual_barrier_ms END WHERE job_id=?",
            arrayOf<Any?>(if (inside) 1 else 0, if (outside) 1 else 0, at, at, jobId))
    }

    /** Explicit acceptance preserves all recorded history and waits for new qualified entry. */
    fun acceptCurrentHistory(db: SQLiteDatabase, jobId: String, now: Long): String? {
        if (!jobAvailable(db, jobId)) return "JOB_UNAVAILABLE"
        db.execSQL("DELETE FROM geofence_conflicts WHERE job_id=?", arrayOf(jobId))
        invalidate(db, jobId, now, resetMembership = true, clearDeparture = true)
        db.execSQL("UPDATE automation_policies SET manual_barrier_ms=CASE WHEN manual_barrier_ms IS NULL OR manual_barrier_ms<? THEN ? ELSE manual_barrier_ms END WHERE job_id=?", arrayOf<Any?>(now, now, jobId))
        return null
    }

    fun needsReview(db: SQLiteDatabase, sessionId: String): Boolean = db.rawQuery(
        "SELECT session_id FROM geofence_conflicts WHERE session_id=?", arrayOf(sessionId),
    ).use { it.moveToFirst() }

    fun manualStart(db: SQLiteDatabase, jobId: String, at: Long) {
        db.execSQL("UPDATE automation_policies SET manual_barrier_ms=CASE WHEN manual_barrier_ms IS NULL OR manual_barrier_ms<? THEN ? ELSE manual_barrier_ms END WHERE job_id=?",
            arrayOf<Any?>(at, at, jobId))
    }

    fun unresolvedJobs(db: SQLiteDatabase): Set<String> = db.rawQuery(
        "SELECT DISTINCT job_id FROM geofence_conflicts", null,
    ).use { buildSet { while (it.moveToNext()) add(it.getString(0)) } }

    fun conflict(db: SQLiteDatabase, sessionId: String, at: Long, reason: String, historyReview: Boolean = false) {
        // Preserve historical ambiguity even if a newer transient fault also occurs.
        db.execSQL("INSERT OR IGNORE INTO geofence_conflicts(session_id,job_id,observed_ms,reason,requires_history_review) SELECT id,job_id,?,?,? FROM sessions WHERE id=?",
            arrayOf<Any?>(at, reason, if (historyReview) 1 else 0, sessionId))
        db.execSQL("UPDATE geofence_conflicts SET requires_history_review=MAX(requires_history_review,?),reason=CASE WHEN observed_ms<=? THEN ? ELSE reason END,observed_ms=MAX(observed_ms,?) WHERE session_id=?",
            arrayOf<Any?>(if (historyReview) 1 else 0, at, reason, at, sessionId))
    }

    fun suspendFacts(db: SQLiteDatabase, jobId: String, at: Long) {
        db.execSQL("UPDATE work_sites SET presence='UNKNOWN',observed_ms=NULL WHERE job_id=?", arrayOf(jobId))
        db.execSQL("UPDATE automation_policies SET armed=0,last_presence='UNKNOWN',facts_since_ms=MAX(facts_since_ms,?) WHERE job_id=?",
            arrayOf<Any?>(at, jobId))
    }

    fun observe(db: SQLiteDatabase, keys: Set<String>, presence: GeofenceMembership.Presence,
        observed: Long, activeSessionId: String?): Observation {
        val sites = sites(db, true)
        val policyByJob = policies(db).associateBy { it.settings.jobId }
        val records = db.rawQuery("SELECT registration_key,presence,observed_ms FROM work_sites WHERE presence!='UNKNOWN'", null).use {
            buildMap { while (it.moveToNext()) put(it.getString(0), GeofenceMembership.Observation(
                GeofenceMembership.Presence.valueOf(it.getString(1)), it.getLong(2))) }
        }
        val before = GeofenceMembership.State(records, policyByJob.filterValues {
            it.lastPresence != GeofenceMembership.Presence.UNKNOWN
        }.mapValues { it.value.lastPresence })
        val olderFactsKeys = sites.filter { site -> site.registrationKey in keys &&
            observed < policyByJob.getValue(site.jobId).factsSinceUtcMillis }.map { it.registrationKey }.toSet()
        val barrierKeys = sites.filter { site -> site.registrationKey in keys && policyByJob[site.jobId]?.let {
            it.manualBarrierUtcMillis != null && observed <= it.manualBarrierUtcMillis
        } == true }.map { it.registrationKey }.toSet()
        // A stop while the app still believed the worker was inside can outlive a missed exit:
        // Android never sends the exit, so the next real entry arrives as a continuation and the
        // site waits for a departure that will not come. A session at another job after the
        // stored inside sighting proves that sighting is stale, so the entry stands as an arrival.
        val staleInsideJobs = if (presence == GeofenceMembership.Presence.INSIDE) {
            val latestStarts = db.rawQuery("SELECT job_id,MAX(start_ms) FROM sessions GROUP BY job_id", null)
                .use { rows -> buildMap { while (rows.moveToNext()) put(rows.getString(0), rows.getLong(1)) } }
            sites.filter { site ->
                val prior = records[site.registrationKey]
                site.registrationKey in keys && prior != null && prior.presence == GeofenceMembership.Presence.INSIDE &&
                    prior.observedUtcMillis < (latestStarts.filterKeys { it != site.jobId }.values.maxOrNull() ?: Long.MIN_VALUE)
            }.map { it.jobId }.toSet()
        } else emptySet()
        val result = GeofenceMembership.apply(before, sites.map { GeofenceMembership.Site(it.registrationKey, it.jobId) },
            keys - barrierKeys - olderFactsKeys, presence, observed, staleInsideJobs = staleInsideJobs)
        val warnings = result.lateOrConflictingSites + barrierKeys
        result.state.sites.forEach { (key, value) ->
            db.execSQL("UPDATE work_sites SET presence=?,observed_ms=? WHERE registration_key=?",
                arrayOf<Any?>(value.presence.name, value.observedUtcMillis, key))
        }
        result.state.lastDefiniteJobs.forEach { (job, value) ->
            db.execSQL("UPDATE automation_policies SET last_presence=? WHERE job_id=?", arrayOf(value.name, job))
            if (value == GeofenceMembership.Presence.OUTSIDE && sites.filter { it.jobId == job }.all {
                result.state.sites[it.registrationKey]?.presence == GeofenceMembership.Presence.OUTSIDE
            }) {
                db.execSQL("UPDATE automation_policies SET armed=1,suppressed=0 WHERE job_id=?", arrayOf(job))
            }
        }
        // A confirmed entry is the qualified arrival: it arms the job and clears a suppression
        // left by a stop whose exit Android never delivered, so a disarmed or suppressed site
        // cannot swallow the next arrival or block the handoff from another job. Facts at or
        // before the manual stop or the configuration barrier were already excluded above, and
        // a still-inside observation never counts as an entry.
        result.enteredJobs.forEach { job ->
            db.execSQL("UPDATE automation_policies SET armed=1,suppressed=0 WHERE job_id=?", arrayOf(job))
        }
        val enriched = result.copy(lateOrConflictingSites = warnings)
        return Observation(enriched, select(db, enriched, activeSessionId), result.state != before || warnings.isNotEmpty())
    }

    fun select(db: SQLiteDatabase, result: GeofenceMembership.Result, activeSessionId: String?): GeofenceMembership.StartSelection {
        val next = policies(db)
        return GeofenceMembership.selectAutoStart(result, enabledJobs(next), armedJobs(next),
            blockedJobs(db, next), activeSessionId)
    }

    /** One eligible arrival may replace a session whose departure is already pending. */
    fun selectAutoHandoff(db: SQLiteDatabase, result: GeofenceMembership.Result): String? {
        val next = policies(db)
        return GeofenceMembership.selectAutoHandoff(result, enabledJobs(next), armedJobs(next), blockedJobs(db, next))
    }

    private fun enabledJobs(next: List<Policy>) =
        next.filter { it.settings.enabled && it.settings.autoStart }.map { it.settings.jobId }.toSet()
    private fun armedJobs(next: List<Policy>) = next.filter { it.armed }.map { it.settings.jobId }.toSet()
    private fun blockedJobs(db: SQLiteDatabase, next: List<Policy>) =
        next.filter { it.suppressed }.map { it.settings.jobId }.toSet() + unresolvedJobs(db)

    fun departureBoundary(db: SQLiteDatabase, jobId: String): Long? = db.rawQuery(
        "SELECT MAX(s.observed_ms) FROM work_sites s JOIN automation_policies p ON p.job_id=s.job_id WHERE s.job_id=? AND s.enabled=1 AND p.enabled=1", arrayOf(jobId),
    ).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }

    fun timelyFinalizedSessions(db: SQLiteDatabase, jobId: String, observed: Long): Set<String> = db.rawQuery(
        "SELECT d.session_id FROM finalized_departures d JOIN sessions s ON s.id=d.session_id WHERE s.job_id=? AND d.detected_ms<=? AND d.deadline_ms>?",
        arrayOf(jobId, observed.toString(), observed.toString()),
    ).use { buildSet { while (it.moveToNext()) add(it.getString(0)) } }

    private const val CURRENT_FIX_MAX_AGE_MS = 120_000L
}
