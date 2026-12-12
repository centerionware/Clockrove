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

    @Test fun receiptUsesTheLiveCreditAndStopsAfterRemoval() {
        assertNull(credit("1250", "receipt", "CHECK", "Check #42").conflict)
        val receipt = repository.creditReceipt(job, "receipt")
        assertEquals("receipt", receipt.entry.id)
        assertEquals(n(1250), receipt.entry.amountMinor)
        assertEquals("CHECK", receipt.entry.method)
        assertEquals("USD", receipt.currency)
        assertEquals(2, receipt.digits)
        assertNull(receipt.customer)

        assertNull(repository.removeJobCredit("remove-receipt", version, "receipt").conflict)
        val failure = assertThrows(IllegalArgumentException::class.java) {
            repository.creditReceipt(job, "receipt")
        }
        assertEquals("CREDIT_UNAVAILABLE", failure.message)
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

    @Test fun editingACreditVoidsTheOriginalWithoutRewritingIt() {
        assertNull(credit().conflict)
        val replacement = JobCreditStore.Draft("replacement", job, "7500", at - 1000, "UTC", "CHECK", "Corrected note")
        assertNull(repository.updateJobCredit("edit", version, "credit", replacement).conflict)

        val context = repository.jobCredits(job).context
        assertEquals(listOf("replacement"), context.entries.map { it.id })
        assertEquals(n(7500), context.entries.single().amountMinor)
        assertEquals(n(7500), context.availableMinor)
        inspect { db ->
            assertEquals(2, count(db, "job_credits"))
            assertEquals(1, count(db, "job_credit_voids"))
            assertEquals(1, count(db, "entity_revisions", "kind='job_credit_void'"))
            db.rawQuery("SELECT replacement_credit_id FROM job_credit_voids WHERE credit_id='credit'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("replacement", it.getString(0))
            }
            db.rawQuery("SELECT amount_minor,method,note FROM job_credits WHERE id='credit'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("5000", it.getString(0))
                assertEquals("CASH", it.getString(1))
                assertEquals("Synthetic credit note", it.getString(2))
            }
        }
        assertEquals("CREDIT_UNAVAILABLE", repository.updateJobCredit("edit-again", version, "credit",
            replacement.copy(id = "other")).conflict)
        assertEquals("CREDIT_UNAVAILABLE", repository.removeJobCredit("remove-voided", version, "credit").conflict)
    }

    @Test fun deletingACreditVoidsItButRetainsTheFinancialRow() {
        assertNull(credit().conflict)
        assertNull(repository.removeJobCredit("delete", version, "credit").conflict)
        assertEquals(emptyList<String>(), repository.jobCredits(job).context.entries.map { it.id })
        assertEquals(n(0), repository.jobCredits(job).context.availableMinor)
        assertEquals("CREDIT_UNAVAILABLE", repository.removeJobCredit("delete-again", version, "credit").conflict)
        assertEquals("CREDIT_UNAVAILABLE", repository.updateJobCredit("edit-deleted", version, "credit",
            JobCreditStore.Draft("replacement", job, "7500", at - 1000, "UTC", "CASH", "")).conflict)
        inspect { db ->
            assertEquals(1, count(db, "job_credits"))
            assertEquals(1, count(db, "job_credit_voids"))
            db.rawQuery("SELECT replacement_credit_id FROM job_credit_voids WHERE credit_id='credit'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("", it.getString(0))
            }
        }
    }

    @Test fun appliedCreditsAreLockedUntilTheInvoiceIsVoided() {
        assertNull(credit("3000").conflict)
        assertNull(addTask("locked", 5000).conflict)
        assertNull(repository.prepareInvoice("locked-invoice", version, "locked-invoice", selection).conflict)
        val applied = repository.jobCredits(job).context
        assertEquals(n(3000), applied.entries.single().appliedMinor)
        assertEquals(n(0), applied.availableMinor)

        val replacement = JobCreditStore.Draft("replacement", job, "4500", at - 1000, "UTC", "CASH", "")
        assertEquals("CREDIT_APPLIED", repository.updateJobCredit("edit-locked", version, "credit", replacement).conflict)
        assertEquals("CREDIT_APPLIED", repository.removeJobCredit("remove-locked", version, "credit").conflict)
        assertEquals(n(3000), repository.jobCredits(job).context.entries.single().amountMinor)

        assertNull(repository.voidInvoice("void-locked", version,
            InvoiceLifecycleStore.VoidDraft("locked-invoice", "Synthetic credit correction", "UTC", true)).conflict)
        assertEquals(n(3000), repository.jobCredits(job).context.availableMinor)
        assertEquals(n(0), repository.jobCredits(job).context.entries.single().appliedMinor)
        assertNull(repository.updateJobCredit("edit-released", version, "credit", replacement).conflict)
        assertEquals(n(4500), repository.jobCredits(job).context.availableMinor)
    }

    private fun inspect(block: (android.database.sqlite.SQLiteDatabase) -> Unit) {
        android.database.sqlite.SQLiteDatabase.openDatabase(
            app.getDatabasePath("clockrove.db").path, null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
        ).use(block)
    }

    private fun count(db: android.database.sqlite.SQLiteDatabase, table: String, where: String? = null): Int =
        db.rawQuery("SELECT COUNT(*) FROM $table" + if (where == null) "" else " WHERE $where", null).use {
            it.moveToFirst()
            it.getInt(0)
        }
}
