package io.github.centerionware.clockrove.location.geofence

/** Native transition facts, not a location trail or a second timer writer. */
internal object GeofenceMembership {
    enum class Presence { UNKNOWN, INSIDE, OUTSIDE }
    data class Site(val id: String, val jobId: String, val enabled: Boolean = true)
    data class Observation(val presence: Presence, val observedUtcMillis: Long)
    data class State(
        val sites: Map<String, Observation> = emptyMap(),
        val lastDefiniteJobs: Map<String, Presence> = emptyMap(),
    )
    data class Result(
        val state: State,
        val insideJobs: Set<String>,
        val enteredJobs: Set<String>,
        val departedJobs: Set<String>,
        val lateOrConflictingSites: Set<String>,
        val ignoredSites: Set<String>,
    )
    data class StartSelection(val startJobId: String? = null, val choices: Set<String> = emptySet())

    /**
     * [staleInsideJobs] voids an inside fact that work at another job has already disproved, so
     * an exit callback Android never delivered cannot hide the next arrival indefinitely.
     */
    fun apply(
        state: State,
        configuredSites: List<Site>,
        eventSiteIds: Set<String>,
        presence: Presence,
        observedUtcMillis: Long,
        archivedJobs: Set<String> = emptySet(),
        staleInsideJobs: Set<String> = emptySet(),
    ): Result {
        require(presence != Presence.UNKNOWN) { "Missing GPS is not a transition" }
        require(configuredSites.all { it.id.isNotBlank() && it.jobId.isNotBlank() })
        require(configuredSites.map { it.id }.distinct().size == configuredSites.size) { "Duplicate site IDs" }
        val eligible = configuredSites.filter { it.enabled && it.jobId !in archivedJobs }
        require(eligible.size <= 100) { "Android supports at most 100 active sites" }
        val siteIds = eligible.map { it.id }.toSet()
        val groups = eligible.groupBy { it.jobId }
        val records = state.sites.filterKeys { it in siteIds }.toMutableMap()
        val definitive = state.lastDefiniteJobs.filterKeys { it in groups }.toMutableMap()
        val previous = groups.mapValues { (job, sites) ->
            definitive[job] ?: jobPresence(sites, records)
        }
        val late = mutableSetOf<String>()
        val ignored = eventSiteIds - siteIds
        for (id in eventSiteIds.intersect(siteIds)) {
            val prior = records[id]
            if (prior != null && (observedUtcMillis < prior.observedUtcMillis ||
                    (observedUtcMillis == prior.observedUtcMillis && prior.presence != presence))) {
                late.add(id)
            } else records[id] = Observation(presence, observedUtcMillis)
        }
        val entered = mutableSetOf<String>()
        val departed = mutableSetOf<String>()
        val inside = mutableSetOf<String>()
        groups.forEach { (job, sites) ->
            val current = jobPresence(sites, records)
            if (current == Presence.INSIDE) inside.add(job)
            if (current != Presence.UNKNOWN) {
                val prior = if (job in staleInsideJobs && current == Presence.INSIDE) {
                    Presence.OUTSIDE
                } else previous[job]
                if (current == Presence.INSIDE && prior != Presence.INSIDE) entered.add(job)
                if (current == Presence.OUTSIDE && prior == Presence.INSIDE) departed.add(job)
                definitive[job] = current
            }
            // Unknown does not erase an earlier inside observation or prove exit.
        }
        return Result(State(records.toMap(), definitive.toMap()), inside, entered, departed, late, ignored)
    }

    /** Caller persists arming/suppression and uses the serialized repository for commands. */
    fun selectAutoStart(result: Result, enabledJobs: Set<String>, armedJobs: Set<String>,
        suppressedJobs: Set<String>, activeSessionId: String?): StartSelection {
        if (activeSessionId != null || result.lateOrConflictingSites.isNotEmpty()) return StartSelection()
        val matches = autoStartMatches(result, enabledJobs, armedJobs, suppressedJobs)
        if (result.enteredJobs.intersect(matches).isEmpty()) return StartSelection()
        return if (matches.size == 1) StartSelection(startJobId = matches.single())
            else StartSelection(choices = matches)
    }

    /**
     * A uniquely eligible arrival can take over an already-departed session. Ambiguous arrivals,
     * late facts and jobs that are not armed keep the running session and its pending departure.
     */
    fun selectAutoHandoff(result: Result, enabledJobs: Set<String>, armedJobs: Set<String>,
        suppressedJobs: Set<String>): String? {
        if (result.lateOrConflictingSites.isNotEmpty()) return null
        val matches = autoStartMatches(result, enabledJobs, armedJobs, suppressedJobs)
        if (result.enteredJobs.intersect(matches).isEmpty()) return null
        return matches.singleOrNull()
    }

    private fun autoStartMatches(result: Result, enabledJobs: Set<String>, armedJobs: Set<String>,
        suppressedJobs: Set<String>): Set<String> =
        result.insideJobs.intersect(enabledJobs).intersect(armedJobs) - suppressedJobs

    private fun jobPresence(sites: List<Site>, records: Map<String, Observation>): Presence = when {
        sites.any { records[it.id]?.presence == Presence.INSIDE } -> Presence.INSIDE
        sites.all { records[it.id]?.presence == Presence.OUTSIDE } -> Presence.OUTSIDE
        else -> Presence.UNKNOWN
    }
}
