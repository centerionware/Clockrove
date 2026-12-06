package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import io.flutter.plugin.common.MethodCall
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class InvoicePreviewTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var repository: TimerRepository
    private lateinit var job: String
    private val version get() = repository.snapshot().version
    private val selection get() = ReportStore.Selection("2026-11-01", "2026-11-01", "UTC", listOf(job))
    @Before fun setup() {
        app.deleteDatabase("clockrove.db")
        repository = TimerRepository(app, wallClock = { 1793494800000 })
        assertNull(repository.saveBusinessSettings("rate", version, repository.businessSnapshot().settings.copy(currency = "USD", defaultHourlyMinor = java.math.BigInteger.valueOf(10000), defaultTaxUnits = 75000)).conflict)
        job = repository.createJob("Synthetic invoice preview")
    }
    @After fun close() { repository.close() }
    private fun preview(): Map<*, *> = BusinessDispatch(repository).call(MethodCall("invoiceBillingPreview", mapOf(
        "firstDate" to selection.firstDate, "lastDate" to selection.lastDate, "timezone" to selection.timezone, "jobIds" to selection.jobIds))) as Map<*, *>
    private fun counter(): Long = SQLiteDatabase.openDatabase(app.getDatabasePath("clockrove.db").path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        db.rawQuery("SELECT next_invoice_number FROM app_settings", null).use { it.moveToFirst(); it.getLong(0) }
    }
    @Test fun nativePreviewDoesNotReserveWorkAndMatchesTheCommittedTaxedSnapshot() {
        assertNull(repository.createManualSession("work", version, SessionHistoryStore.Draft("work", job, 1793491200000, 1793494800000, "UTC", 0)).conflict)
        val before = version; val draft = preview()
        assertEquals(before, version); assertEquals(1000L, counter())
        assertNull(draft["problem"]); assertEquals("100.00", draft["subtotal"]); assertEquals("7.50", draft["tax"]); assertEquals("107.50", draft["total"])
        assertNull(repository.prepareInvoice("prepare", before, "invoice", selection).conflict)
        val issued = InvoiceStore.Snapshot.decode(repository.invoice("invoice").payload)
        assertEquals(draft["total"], issued.total); assertEquals(draft["subtotal"], issued.subtotal); assertEquals(draft["tax"], issued.taxAmount)
        val remaining = preview()
        assertEquals("NO_BILLABLE_ITEMS", remaining["problem"])
        val excluded = (remaining["excluded"] as List<*>).single() as Map<*, *>
        assertEquals("invoice", excluded["invoiceId"]); assertEquals("INV-1000", excluded["number"])
        assertEquals(1001L, counter())
    }
    @Test fun unpricedTaskPreviewIsActionableAndDoesNotAllocateOrThrow() {
        assertNull(repository.saveJobSettings("task-mode", version, repository.jobDetail(job).job.settings.copy(billingMode = "TASK")).conflict)
        val board = repository.boardSnapshot(job).board
        assertNull(repository.saveCard("task", version, BoardStore.Draft("task", job, board.columns.last().id, "Synthetic unpriced task", currency = "USD")).conflict)
        val result = preview()
        assertEquals("TASK_PRICES_REQUIRED", result["problem"]); assertNull(result["subtotal"]); assertNull(result["total"])
        assertEquals("", ((result["lines"] as List<*>).single() as Map<*, *>)["amount"])
        assertEquals(1000L, counter())
    }

    @Test fun hourlyMinimumIsInvoiceOnlyAndItsPolicyIsFrozenInTheIssuedDocument() {
        val settings = repository.businessSnapshot().settings
        assertNull(repository.saveBusinessSettings("minimum", version,
            settings.copy(minimumBillableHours = "1")).conflict)
        val start = 1793491200000L
        assertNull(repository.createManualSession("five-minute-session", version,
            SessionHistoryStore.Draft("five-minute-session", job, start, start + 300_000, "UTC", 0)).conflict)

        val actual = repository.report(selection).report.totals.single()
        assertEquals(java.math.BigInteger.valueOf(300_000), actual.durationMillis)
        assertEquals("100.00", preview()["subtotal"])
        val lines = preview()["lines"] as List<*>
        val workLine = lines.first() as Map<*, *>
        assertTrue((workLine["detail"] as String).contains("Billed hours: 1"))

        assertNull(repository.prepareInvoice("prepare-minimum", version, "minimum-invoice", selection).conflict)
        val issued = InvoiceStore.Snapshot.decode(repository.invoice("minimum-invoice").payload)
        assertEquals("100.00", issued.subtotal)
        assertEquals("1", org.json.JSONObject(requireNotNull(issued.billingPolicy)).getString("minimumHours"))
        assertEquals("107.50", issued.total)
    }

    @Test fun nearestHourInvoiceUsesOneRoundedLineWithoutIntervalBreakdown() {
        val settings = repository.businessSnapshot().settings
        assertNull(repository.saveBusinessSettings("nearest-hour", version,
            settings.copy(hourlyBillingMode = InvoiceBillingPolicy.ROUND_TOTAL_UP)).conflict)
        val start = 1793491200000L
        assertNull(repository.createManualSession("long-session", version,
            SessionHistoryStore.Draft("long-session", job, start, start + 3_660_000, "UTC", 0)).conflict)

        val draft = preview()
        val line = (draft["lines"] as List<*>).single() as Map<*, *>
        assertEquals("Finalized work", line["title"])
        assertEquals("1 h", line["detail"])
        assertEquals("100.00", line["amount"])
        assertEquals("100.00", draft["subtotal"])

        assertNull(repository.prepareInvoice("prepare-nearest-hour", version, "nearest-hour-invoice", selection).conflict)
        val issued = InvoiceStore.Snapshot.decode(repository.invoice("nearest-hour-invoice").payload)
        assertEquals(1, issued.lines.size)
        assertEquals("1 h", issued.lines.single().detail)
        assertFalse(issued.basis.contains("actual"))
        assertFalse(issued.basis.contains("billed"))
    }

    @Test fun taskMinimumFeeIsVisibleAndJobZeroOverrideSuppressesTheGlobalFee() {
        val taskJob = repository.jobDetail(job).job.settings.copy(billingMode = "TASK")
        assertNull(repository.saveJobSettings("task-mode", version, taskJob).conflict)
        val board = repository.boardSnapshot(job).board
        assertNull(repository.saveCard("task", version, BoardStore.Draft("minimum-task", job,
            board.columns.last().id, "Synthetic task", priceMinor = java.math.BigInteger.valueOf(1_000), currency = "USD")).conflict)
        val settings = repository.businessSnapshot().settings
        assertNull(repository.saveBusinessSettings("minimum-fee", version,
            settings.copy(minimumTaskFeeMinor = java.math.BigInteger.valueOf(2_500))).conflict)
        val selection = this.selection.copy(lastDate = "2026-11-02")
        val raised = BusinessDispatch(repository).call(MethodCall("invoiceBillingPreview", mapOf(
            "firstDate" to selection.firstDate, "lastDate" to selection.lastDate, "timezone" to selection.timezone, "jobIds" to selection.jobIds))) as Map<*, *>
        assertEquals("25.00", raised["subtotal"])
        val raisedLines = raised["lines"] as List<*>
        assertTrue(raisedLines.any { (it as Map<*, *>)["title"] == "Task-rate minimum fee" })

        val jobSettings = repository.jobDetail(job).job.settings.copy(minimumTaskFeeMinor = java.math.BigInteger.ZERO)
        assertNull(repository.saveJobSettings("disable-minimum-fee", version, jobSettings).conflict)
        val overridden = BusinessDispatch(repository).call(MethodCall("invoiceBillingPreview", mapOf(
            "firstDate" to selection.firstDate, "lastDate" to selection.lastDate, "timezone" to selection.timezone, "jobIds" to selection.jobIds))) as Map<*, *>
        assertEquals("10.00", overridden["subtotal"])
        val overriddenLines = overridden["lines"] as List<*>
        assertFalse(overriddenLines.any { (it as Map<*, *>)["title"] == "Task-rate minimum fee" })

        assertNull(repository.saveJobSettings("inherit-task-minimum", version,
            repository.jobDetail(job).job.settings.copy(minimumTaskFeeMinor = null)).conflict)
        val changedCurrency = repository.businessSnapshot().settings.copy(
            currency = "EUR", defaultHourlyMinor = null, minimumTaskFeeMinor = java.math.BigInteger.valueOf(5_000))
        assertNull(repository.saveBusinessSettings("minimum-fee-eur", version, changedCurrency).conflict)
        val otherCurrency = BusinessDispatch(repository).call(MethodCall("invoiceBillingPreview", mapOf(
            "firstDate" to selection.firstDate, "lastDate" to selection.lastDate, "timezone" to selection.timezone, "jobIds" to selection.jobIds))) as Map<*, *>
        assertEquals("10.00", otherCurrency["subtotal"])
        val otherCurrencyLines = otherCurrency["lines"] as List<*>
        assertFalse(otherCurrencyLines.any { (it as Map<*, *>)["title"] == "Task-rate minimum fee" })
    }

    @Test fun combinedBillingAddsFinalizedTimeAndTasksWithTheirOwnMinimumFee() {
        assertNull(repository.saveJobSettings("combined-mode", version,
            repository.jobDetail(job).job.settings.copy(billingMode = BillingMode.COMBINED)).conflict)
        val start = 1793491200000L
        assertNull(repository.createManualSession("combined-session", version,
            SessionHistoryStore.Draft("combined-session", job, start, start + 3_600_000, "UTC", 0)).conflict)
        val board = repository.boardSnapshot(job).board
        assertNull(repository.saveCard("combined-task", version, BoardStore.Draft("combined-task", job,
            board.columns.last().id, "Synthetic combined task", priceMinor = java.math.BigInteger.valueOf(1_000), currency = "USD")).conflict)
        val settings = repository.businessSnapshot().settings
        assertNull(repository.saveBusinessSettings("combined-minimum-fee", version,
            settings.copy(minimumTaskFeeMinor = java.math.BigInteger.valueOf(2_500))).conflict)

        val report = repository.report(selection).report.totals.single()
        assertEquals(BillingMode.COMBINED, report.mode)
        assertEquals(java.math.BigInteger.valueOf(11_000), report.amountMinor)

        val draft = preview()
        assertEquals("125.00", draft["subtotal"])
        val lines = draft["lines"] as List<*>
        val titles = lines.map { (it as Map<*, *>)["title"] }
        assertEquals(listOf("Finalized work", "2026-11-01", "Synthetic combined task", "Task-rate minimum fee"), titles)
        assertEquals("100.00", (lines[0] as Map<*, *>)["amount"])
        assertEquals("10.00", (lines[2] as Map<*, *>)["amount"])
        assertEquals("15.00", (lines[3] as Map<*, *>)["amount"])

        assertNull(repository.prepareInvoice("prepare-combined", version, "combined-invoice", selection).conflict)
        val issued = InvoiceStore.Snapshot.decode(repository.invoice("combined-invoice").payload)
        assertEquals("125.00", issued.subtotal)
        assertEquals("9.38", issued.taxAmount)
        assertEquals("134.38", issued.total)
        assertEquals(BillingMode.COMBINED, org.json.JSONObject(requireNotNull(issued.billingPolicy)).getString("mode"))
        assertTrue(issued.basis.contains("Finalized time"))
        assertTrue(issued.basis.contains("Completed billable tasks"))

        val remaining = preview()
        assertEquals("NO_BILLABLE_ITEMS", remaining["problem"])
        val excluded = remaining["excluded"] as List<*>
        assertTrue(excluded.any { (it as Map<*, *>)["title"] == "Synthetic combined task" })
        assertTrue(excluded.any { (it as Map<*, *>)["title"] == "" && it["detail"].toString().isNotEmpty() })
        assertEquals(1001L, counter())
    }

    @Test fun combinedBillingOnlyAppliesTheHourlyMinimumWhenTimeWasWorked() {
        assertNull(repository.saveJobSettings("combined-tasks-only", version,
            repository.jobDetail(job).job.settings.copy(billingMode = BillingMode.COMBINED, minimumBillableHours = "1")).conflict)
        val board = repository.boardSnapshot(job).board
        assertNull(repository.saveCard("tasks-only", version, BoardStore.Draft("tasks-only", job,
            board.columns.last().id, "Synthetic tasks-only job", priceMinor = java.math.BigInteger.valueOf(1_000), currency = "USD")).conflict)
        val tasksOnly = preview()
        assertEquals("10.00", tasksOnly["subtotal"])
        val taskLines = tasksOnly["lines"] as List<*>
        assertEquals(1, taskLines.size)
        assertEquals("Synthetic tasks-only job", (taskLines.single() as Map<*, *>)["title"])

        assertNull(repository.removeCard("remove-tasks-only", version, job, "tasks-only").conflict)
        assertNull(repository.saveCard("unpriced-combined", version, BoardStore.Draft("unpriced-combined", job,
            board.columns.last().id, "Synthetic unpriced combined task", currency = "USD")).conflict)
        val start = 1793491200000L
        assertNull(repository.createManualSession("combined-unpriced", version,
            SessionHistoryStore.Draft("combined-unpriced", job, start, start + 300_000, "UTC", 0)).conflict)
        assertEquals("TASK_PRICES_REQUIRED", preview()["problem"])
        assertNull(repository.removeCard("remove-unpriced-combined", version, job, "unpriced-combined").conflict)

        val settings = repository.businessSnapshot().settings
        assertNull(repository.saveBusinessSettings("clear-combined-rate", version,
            settings.copy(defaultHourlyMinor = null)).conflict)
        assertEquals("HOURLY_RATE_REQUIRED", preview()["problem"])
    }

    @Test fun invalidGlobalAndJobBillingPoliciesAreRejectedWithoutChangingSettings() {
        val original = repository.businessSnapshot()
        assertEquals("INVALID_MINIMUM_HOURS", repository.saveBusinessSettings("bad-global-hours", version,
            original.settings.copy(minimumBillableHours = "1e2")).conflict)
        assertEquals("INVALID_HOURLY_BILLING_MODE", repository.saveBusinessSettings("bad-global-mode", version,
            original.settings.copy(hourlyBillingMode = "ROUND_DOWN")).conflict)
        assertEquals(original, repository.businessSnapshot())

        val jobBefore = repository.jobDetail(job).job.settings
        assertEquals("INVALID_MINIMUM_HOURS", repository.saveJobSettings("bad-job-hours", version,
            jobBefore.copy(minimumBillableHours = "-1")).conflict)
        assertEquals("INVALID_HOURLY_BILLING_MODE", repository.saveJobSettings("bad-job-mode", version,
            jobBefore.copy(hourlyBillingMode = "ROUND_DOWN")).conflict)
        assertEquals(jobBefore, repository.jobDetail(job).job.settings)
    }
}
