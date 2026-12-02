package io.github.centerionware.clockrove.tracking

/** Read-only report setup derived from outstanding work, never a UI month guess. */
internal fun TimerRepository.defaultReportFirstDate(timezone: String, jobIds: List<String>? = null): String? =
    ReportStore.defaultFirstDate(helper.readableDatabase, timezone, jobIds)
