package io.github.centerionware.clockrove.tracking

import java.math.BigInteger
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
class JobCreditTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var repository: TimerRepository
    private lateinit var job: String
    private val at = 1793494800000L
    private val version get() = repository.snapshot().version
    private val selection get() = ReportStore.Selection("2026-11-01", "2026-11-01", "UTC", listOf(job))
    private fun n(value: Long) = BigInteger.valueOf(value)

    @Before fun setup() {
        app.deleteDatabase("clockrove.db")
        repository = TimerRepository(app, wallClock = { at })
        assertNull(repository.saveBusinessSettings("currency", version,
            repository.businessSnapshot().settings.copy(currency = "USD", defaultTaxUnits = 0)).conflict)
        job = repository.createJob("Synthetic credit job")
        assertNull(repository.saveJobSettings("task-mode", version,
            repository.jobDetail(job).job.settings.copy(billingMode = "TASK")).conflict)
    }

    @After fun close() { repository.close() }

    private fun credit(amount: String = "5000", id: String = "credit", method: String = "CASH", note: String = "Synthetic credit note", received: Long = at - 1000) =
        repository.recordJobCredit("command-$id", version,
            JobCreditStore.Draft(id, job, amount, received, "UTC", method, note))

    private fun addTask(id: String, price: Long) = repository.saveCard("task-$id", version,
        BoardStore.Draft(id, job, repository.boardSnapshot(job).board.columns.last().id,
            "Synthetic work $id", priceMinor = n(price), currency = "USD"))

    @Test fun creditsAreAppendOnlyPerJobAndDisplayedExactlyAsEntered() {
        assertNull(credit().conflict)
        assertNull(credit("1250", "second", "CHECK", "  Check #42  ", received = at - 500).conflict)
        val context = repository.jobCredits(job).context
        assertEquals(n(6250), context.availableMinor)
        assertEquals(n(0), context.appliedMinor)
        assertEquals(listOf("second", "credit"), context.entries.map { it.id })
        assertEquals(n(1250), context.entries.first().amountMinor)
        assertEquals("CHECK", context.entries.first().method)
        assertEquals("  Check #42  ", context.entries.first().note)
        assertEquals("USD", context.currency)
        assertEquals(2, context.digits)

        assertEquals("INVALID_JOB_CREDIT_AMOUNT", credit("0", "zero").conflict)
        assertEquals("INVALID_JOB_CREDIT_AMOUNT", credit("-1", "negative").conflict)
        assertEquals("INVALID_JOB_CREDIT_AMOUNT", credit("1.25", "decimal").conflict)
        assertEquals("INVALID_JOB_CREDIT", repository.recordJobCredit("bad-method", version,
            JobCreditStore.Draft("bad-method", job, "100", at, "UTC", "CARD", "")).conflict)
        assertEquals("INVALID_JOB_CREDIT", repository.recordJobCredit("bad-zone", version,
            JobCreditStore.Draft("bad-zone", job, "100", at, "Invalid/Zone", "CASH", "")).conflict)
        assertEquals(n(6250), repository.jobCredits(job).context.availableMinor)
    }

    @Test fun futureCreditsAndUnknownJobsAreRejected() {
        assertEquals("INVALID_JOB_CREDIT", repository.recordJobCredit("future", version,
            JobCreditStore.Draft("future", job, "5000", at + 1, "UTC", "CASH", "")).conflict)
        assertEquals("JOB_UNAVAILABLE", repository.recordJobCredit("unknown", version,
            JobCreditStore.Draft("unknown", "missing-job", "5000", at, "UTC", "CASH", "")).conflict)
        assertEquals(n(0), repository.jobCredits(job).context.availableMinor)
    }

    @Test fun invoiceAppliesCreditsAfterTaxAndLeavesTheRemainder() {
        assertNull(credit().conflict)
        assertNull(addTask("first", 2500).conflict)
        assertNull(repository.prepareInvoice("invoice-one", version, "invoice-one", selection).conflict)

        val first = repository.invoicePayments("invoice-one").second
        assertEquals(n(2500), first.balance.total)
        assertEquals(n(2500), first.balance.credited)
        assertEquals(n(0), first.balance.due)
        assertEquals("PAID", first.balance.status)
        assertEquals("25.00", first.document.creditApplied)
        assertEquals(n(2500), repository.jobCredits(job).context.availableMinor)

        assertNull(addTask("second", 3000).conflict)
        assertNull(repository.prepareInvoice("invoice-two", version, "invoice-two", selection).conflict)
        val second = repository.invoicePayments("invoice-two").second
        assertEquals(n(2500), second.balance.credited)
        assertEquals(n(500), second.balance.due)
        assertEquals("PARTIALLY_PAID", second.balance.status)
        assertEquals("25.00", second.document.creditApplied)
        assertEquals(n(0), repository.jobCredits(job).context.availableMinor)

        assertNull(addTask("third", 1000).conflict)
        assertNull(repository.prepareInvoice("invoice-three", version, "invoice-three", selection).conflict)
        assertEquals(n(0), repository.invoicePayments("invoice-three").second.balance.credited)
        assertEquals(n(1000), repository.invoicePayments("invoice-three").second.balance.due)
    }

    @Test fun creditApplicationUsesGrossAfterTaxAndNeverNegative() {
        assertNull(repository.saveBusinessSettings("tax", version,
            repository.businessSnapshot().settings.copy(currency = "USD", defaultTaxUnits = 75000)).conflict)
        assertNull(credit("5000").conflict)
        assertNull(addTask("taxed", 2500).conflict)
        assertNull(repository.prepareInvoice("invoice", version, "invoice", selection).conflict)
        val ledger = repository.invoicePayments("invoice").second
        assertEquals(n(2688), ledger.balance.total)
        assertEquals(n(2688), ledger.balance.credited)
        assertEquals(n(0), ledger.balance.due)
        assertEquals("26.88", ledger.document.creditApplied)
        assertEquals(n(2312), repository.jobCredits(job).context.availableMinor)
        assertEquals("PAYMENT_EXCEEDS_BALANCE", repository.recordInvoicePayment("payment", version,
            InvoicePaymentStore.Draft("payment", "invoice", "1", "USD", at, "UTC", "Cash", "", "")).conflict)
    }

    @Test fun reportOutstandingUsesTheCreditAdjustedBalance() {
        assertNull(credit("5000").conflict)
        assertNull(addTask("reported", 2500).conflict)
        assertNull(repository.prepareInvoice("invoice", version, "invoice", selection).conflict)
        val report = repository.businessReport(BusinessReportStore.Selection("2026-11-01", "2026-11-01", "UTC")).report
        val summary = report.summaries.single()
        assertEquals(n(0), summary.outstanding)
        assertEquals(n(2500), summary.invoicedSales)
    }

    @Test fun replayingTheSameCreditCommandNeverDuplicatesTheEntry() {
        val initial = version
        val draft = JobCreditStore.Draft("credit", job, "5000", at - 1000, "UTC", "CASH", "")
        val outcome = repository.recordJobCredit("credit-command", initial, draft)
        assertNull(outcome.conflict)
        assertEquals(outcome, repository.recordJobCredit("credit-command", initial, draft))
        assertEquals(1, repository.jobCredits(job).context.entries.size)
        assertEquals(n(5000), repository.jobCredits(job).context.availableMinor)
    }
}
