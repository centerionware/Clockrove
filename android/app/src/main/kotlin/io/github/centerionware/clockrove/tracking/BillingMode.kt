package io.github.centerionware.clockrove.tracking

/** A job bills finalized time, completed tasks, or both. */
internal object BillingMode {
    const val HOURLY = "HOURLY"
    const val TASK = "TASK"
    const val COMBINED = "COMBINED"

    fun valid(value: String): Boolean = value == HOURLY || value == TASK || value == COMBINED

    /** Finalized report time contributes to this mode's total. */
    fun billsTime(value: String): Boolean = value != TASK

    /** Completed billable task prices contribute to this mode's total. */
    fun billsTasks(value: String): Boolean = value != HOURLY
}
