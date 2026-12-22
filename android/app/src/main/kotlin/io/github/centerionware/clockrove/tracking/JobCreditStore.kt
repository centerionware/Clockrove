package io.github.centerionware.clockrove.tracking

import android.database.sqlite.SQLiteDatabase
import java.math.BigInteger
import java.util.TimeZone

/** Append-only job credit entries, their immutable voids, and the invoices that consumed them. */
internal object JobCreditStore {
    const val CASH = "CASH"
    const val CHECK = "CHECK"
    const val ELECTRONIC = "ELECTRONIC"
    val methods = setOf(CASH, CHECK, ELECTRONIC)

    /** Frozen into every revision payload; keep aligned with the backup validator. */
    internal val entryColumns = listOf(
        "id", "job_id", "amount_minor", "currency", "received_ms", "timezone",
        "offset_seconds", "method", "note", "recorded_ms",
    )
    internal val applicationColumns = listOf(
        "invoice_id", "job_id", "amount_minor", "currency", "applied_ms",
    )
    internal val voidColumns = listOf(
        "credit_id", "job_id", "replacement_credit_id", "voided_ms", "timezone",
    )

    private val idPattern = Regex("[A-Za-z0-9_-]{1,100}")
    private val zones = TimeZone.getAvailableIDs().toSet()
    private fun bounded(value: String, limit: Int) = value.length <= limit && '\u0000' !in value
    private const val AMOUNT_COLUMN = "amount_minor TEXT NOT NULL CHECK(typeof(amount_minor)='text' AND length(amount_minor) BETWEEN 1 AND 1024 AND (amount_minor='0' OR (substr(amount_minor,1,1) BETWEEN '1' AND '9' AND amount_minor NOT GLOB '*[^0-9]*')))"

    fun install(db: SQLiteDatabase) {
        // Credits are financial history: no FK so purging a job cannot erase them.
        db.execSQL("CREATE TABLE IF NOT EXISTS job_credits(id TEXT PRIMARY KEY NOT NULL,job_id TEXT NOT NULL,$AMOUNT_COLUMN,currency TEXT NOT NULL,received_ms INTEGER NOT NULL CHECK(received_ms>=0),timezone TEXT NOT NULL,offset_seconds INTEGER NOT NULL CHECK(offset_seconds BETWEEN -64800 AND 64800),method TEXT NOT NULL CHECK(method IN('CASH','CHECK','ELECTRONIC')),note TEXT NOT NULL,recorded_ms INTEGER NOT NULL CHECK(recorded_ms>=0))")
        db.execSQL("CREATE INDEX IF NOT EXISTS job_credits_job_date ON job_credits(job_id,received_ms,id)")
        db.execSQL("CREATE TABLE IF NOT EXISTS invoice_credit_applications(invoice_id TEXT PRIMARY KEY NOT NULL REFERENCES invoices(id),job_id TEXT NOT NULL,$AMOUNT_COLUMN,currency TEXT NOT NULL,applied_ms INTEGER NOT NULL CHECK(applied_ms>=0))")
        db.execSQL("CREATE INDEX IF NOT EXISTS invoice_credit_applications_job ON invoice_credit_applications(job_id,invoice_id)")
        // A void supersedes one entry. The entry itself is never updated or deleted,
        // and an edit is a void plus a replacement row.
        db.execSQL("CREATE TABLE IF NOT EXISTS job_credit_voids(credit_id TEXT PRIMARY KEY NOT NULL REFERENCES job_credits(id),job_id TEXT NOT NULL,replacement_credit_id TEXT NOT NULL,voided_ms INTEGER NOT NULL CHECK(voided_ms>=0),timezone TEXT NOT NULL,CHECK(replacement_credit_id='' OR replacement_credit_id<>credit_id))")
        db.execSQL("CREATE INDEX IF NOT EXISTS job_credit_voids_job ON job_credit_voids(job_id,credit_id)")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS job_credits_immutable_update BEFORE UPDATE ON job_credits BEGIN SELECT RAISE(ABORT,'Credit history is immutable'); END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS job_credits_immutable_delete BEFORE DELETE ON job_credits BEGIN SELECT RAISE(ABORT,'Credit history is immutable'); END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS invoice_credit_applications_immutable_update BEFORE UPDATE ON invoice_credit_applications BEGIN SELECT RAISE(ABORT,'Credit history is immutable'); END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS invoice_credit_applications_immutable_delete BEFORE DELETE ON invoice_credit_applications BEGIN SELECT RAISE(ABORT,'Credit history is immutable'); END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS job_credit_voids_immutable_update BEFORE UPDATE ON job_credit_voids BEGIN SELECT RAISE(ABORT,'Credit history is immutable'); END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS job_credit_voids_immutable_delete BEFORE DELETE ON job_credit_voids BEGIN SELECT RAISE(ABORT,'Credit history is immutable'); END")
    }

    data class Draft(
        val id: String,
        val jobId: String,
        val amountMinor: String,
        val received: Long,
        val timezone: String,
        val method: String,
        val note: String,
    )

    data class Entry(
        val id: String,
        val amountMinor: BigInteger,
        val currency: String,
        val received: Long,
        val timezone: String,
        val offsetSeconds: Int,
        val receivedLabel: String,
        val method: String,
        val note: String,
        val recorded: Long,
        /** Applied to live invoices by oldest-first allocation; changing this credit is refused. */
        val appliedMinor: BigInteger = BigInteger.ZERO,
    )

    data class Context(
        val jobId: String,
        val jobName: String,
        val currency: String,
        val digits: Int,
        val timezone: String,
        val now: Long,
        val localNow: SessionTime.Formatted,
        val entries: List<Entry>,
        val availableMinor: BigInteger,
        val appliedMinor: BigInteger,
    )

    private data class LiveCredit(val jobId: String, val currency: String, val timezone: String)

    fun context(db: SQLiteDatabase, jobId: String, now: Long = System.currentTimeMillis()): Context {
        require(idPattern.matches(jobId)) { "INVALID_JOB_CREDIT" }
        val job = db.rawQuery("SELECT name,currency FROM jobs WHERE id=?", arrayOf(jobId)).use {
            require(it.moveToFirst()) { "JOB_UNAVAILABLE" }
            it.getString(0) to it.getString(1)
        }
        val zone = TimeZone.getDefault()
        val entries = entries(db, jobId, job.second)
        val applied = appliedTotal(db, jobId, job.second)
        val allocations = allocate(entries, applied)
        val available = liveCredits(db, jobId, job.second).subtract(applied).max(BigInteger.ZERO)
        return Context(
            jobId, job.first, job.second,
            CurrencyCatalog.requireDigits(job.second),
            zone.id, now, SessionTime.format(now, zone.id),
            entries.map { it.copy(appliedMinor = allocations[it.id] ?: BigInteger.ZERO) },
            available, applied,
        )
    }

    /** One currently valid credit, for a receipt that can still be sent. */
    fun entry(db: SQLiteDatabase, jobId: String, creditId: String): Entry {
        require(idPattern.matches(jobId) && idPattern.matches(creditId)) { "INVALID_JOB_CREDIT" }
        val currency = db.rawQuery("SELECT currency FROM jobs WHERE id=?", arrayOf(jobId)).use {
            require(it.moveToFirst()) { "JOB_UNAVAILABLE" }
            it.getString(0)
        }
        return entries(db, jobId, currency).firstOrNull { it.id == creditId }
            ?: throw IllegalArgumentException("CREDIT_UNAVAILABLE")
    }

    /** Credits in this job/currency not yet consumed by a live invoice. */
    fun available(db: SQLiteDatabase, jobId: String, currency: String): BigInteger {
        require(idPattern.matches(jobId) && BusinessStore.validCurrency(currency)) { "INVALID_JOB_CREDIT" }
        return liveCredits(db, jobId, currency).subtract(appliedTotal(db, jobId, currency)).max(BigInteger.ZERO)
    }

    fun credited(db: SQLiteDatabase, invoiceId: String): BigInteger {
        require(idPattern.matches(invoiceId)) { "INVALID_JOB_CREDIT" }
        return db.rawQuery("SELECT amount_minor FROM invoice_credit_applications WHERE invoice_id=?", arrayOf(invoiceId)).use {
            if (it.moveToFirst()) MoneyMath.parse(it.getString(0)) else BigInteger.ZERO
        }
    }

    fun record(db: SQLiteDatabase, value: Draft, at: Long): String? {
        if (!idPattern.matches(value.id) || !idPattern.matches(value.jobId) ||
            value.received !in 0..at || value.timezone !in zones || value.method !in methods ||
            !bounded(value.note, 4000)) return "INVALID_JOB_CREDIT"
        val amount = try { MoneyMath.parse(value.amountMinor) } catch (_: IllegalArgumentException) { return "INVALID_JOB_CREDIT_AMOUNT" }
        if (amount.signum() <= 0) return "INVALID_JOB_CREDIT_AMOUNT"
        val job = db.rawQuery("SELECT name,currency FROM jobs WHERE id=?", arrayOf(value.jobId)).use {
            if (it.moveToFirst()) it.getString(0) to it.getString(1) else return "JOB_UNAVAILABLE"
        }
        if (db.rawQuery("SELECT 1 FROM job_credits WHERE id=?", arrayOf(value.id)).use { it.moveToFirst() }) return "CREDIT_ID_EXISTS"
        val offset = TimeZone.getTimeZone(value.timezone).getOffset(value.received) / 1000
        val values = mapOf(
            "id" to value.id, "job_id" to value.jobId, "amount_minor" to amount.toString(),
            "currency" to job.second, "received_ms" to value.received, "timezone" to value.timezone,
            "offset_seconds" to offset, "method" to value.method, "note" to value.note,
            "recorded_ms" to at,
        )
        db.execSQL(
            "INSERT INTO job_credits(id,job_id,amount_minor,currency,received_ms,timezone,offset_seconds,method,note,recorded_ms) VALUES(?,?,?,?,?,?,?,?,?,?)",
            arrayOf<Any?>(value.id, value.jobId, amount.toString(), job.second, value.received,
                value.timezone, offset, value.method, value.note, at),
        )
        RevisionStore.record(db, "job_credit", value.id, value.jobId, values, at)
        return null
    }

    /**
     * Editing writes a replacement and voids the original, so every amount ever
     * recorded stays inspectable. An applied credit cannot be rewritten because
     * that would silently change an issued document.
     */
    fun update(db: SQLiteDatabase, creditId: String, replacement: Draft, at: Long): String? {
        if (!idPattern.matches(creditId) || replacement.id == creditId) return "INVALID_JOB_CREDIT"
        val current = liveCredit(db, creditId) ?: return "CREDIT_UNAVAILABLE"
        if (replacement.jobId != current.jobId) return "INVALID_JOB_CREDIT"
        if (appliedFor(db, creditId, current) > BigInteger.ZERO) return "CREDIT_APPLIED"
        val error = record(db, replacement, at)
        if (error != null) return error
        writeVoid(db, creditId, replacement.id, current, at)
        return null
    }

    fun remove(db: SQLiteDatabase, creditId: String, at: Long): String? {
        if (!idPattern.matches(creditId)) return "INVALID_JOB_CREDIT"
        val current = liveCredit(db, creditId) ?: return "CREDIT_UNAVAILABLE"
        if (appliedFor(db, creditId, current) > BigInteger.ZERO) return "CREDIT_APPLIED"
        writeVoid(db, creditId, null, current, at)
        return null
    }

    /** Caller holds the invoice write transaction. Apply only up to the invoice total. */
    fun apply(db: SQLiteDatabase, invoiceId: String, jobId: String, currency: String, at: Long): BigInteger {
        val total = InvoiceStore.Snapshot.decode(InvoiceStore.read(db, invoiceId, includePdf = false).payload)
        val gross = PaymentMath.parseMajor(total.total, total.digits)
        val amount = available(db, jobId, currency).min(gross)
        if (amount.signum() <= 0) return BigInteger.ZERO
        insertApplication(db, invoiceId, jobId, currency, amount, at)
        return amount
    }

    /** A replacement keeps the credit consumed by its predecessor. */
    fun transfer(db: SQLiteDatabase, sourceInvoiceId: String, replacementId: String, jobId: String, currency: String, at: Long, maximum: BigInteger): BigInteger {
        val source = credited(db, sourceInvoiceId).min(maximum).max(BigInteger.ZERO)
        if (source.signum() <= 0) return BigInteger.ZERO
        insertApplication(db, replacementId, jobId, currency, source, at)
        return source
    }

    private fun entries(db: SQLiteDatabase, jobId: String, currency: String): List<Entry> = db.rawQuery(
        "SELECT c.id,c.amount_minor,c.currency,c.received_ms,c.timezone,c.offset_seconds,c.method,c.note,c.recorded_ms " +
            "FROM job_credits c WHERE c.job_id=? AND c.currency=? " +
            "AND NOT EXISTS(SELECT 1 FROM job_credit_voids v WHERE v.credit_id=c.id) " +
            "ORDER BY c.received_ms DESC,c.recorded_ms DESC,c.id",
        arrayOf(jobId, currency),
    ).use { rows -> buildList {
        while (rows.moveToNext()) add(
            Entry(
                rows.getString(0), MoneyMath.parse(rows.getString(1)), rows.getString(2),
                rows.getLong(3), rows.getString(4), rows.getInt(5),
                ReportCsv.instant(rows.getLong(3), rows.getString(4)) + " · " + rows.getString(4),
                rows.getString(6), rows.getString(7), rows.getLong(8),
            ),
        )
    } }

    private fun liveCredits(db: SQLiteDatabase, jobId: String, currency: String): BigInteger {
        var credits = BigInteger.ZERO
        db.rawQuery(
            "SELECT c.amount_minor FROM job_credits c WHERE c.job_id=? AND c.currency=? " +
                "AND NOT EXISTS(SELECT 1 FROM job_credit_voids v WHERE v.credit_id=c.id)",
            arrayOf(jobId, currency),
        ).use { rows -> while (rows.moveToNext()) credits = credits.add(MoneyMath.parse(rows.getString(0))) }
        return credits
    }

    private fun appliedTotal(db: SQLiteDatabase, jobId: String, currency: String): BigInteger {
        var applied = BigInteger.ZERO
        db.rawQuery(
            "SELECT a.amount_minor FROM invoice_credit_applications a WHERE a.job_id=? AND a.currency=? " +
                "AND NOT EXISTS(SELECT 1 FROM invoice_voids v WHERE v.invoice_id=a.invoice_id)",
            arrayOf(jobId, currency),
        ).use { rows -> while (rows.moveToNext()) applied = applied.add(MoneyMath.parse(rows.getString(0))) }
        return applied
    }

    /**
     * Invoices consume the job's credits oldest first. The ledger stores applications
     * per job rather than per entry, so this projection is the stable, conservative
     * way to know which entries an invoice has already used.
     */
    private fun allocate(entries: List<Entry>, applied: BigInteger): Map<String, BigInteger> {
        if (applied.signum() <= 0) return emptyMap()
        var remaining = applied
        val allocations = mutableMapOf<String, BigInteger>()
        entries.sortedWith(compareBy({ it.received }, { it.recorded }, { it.id })).forEach { entry ->
            if (remaining.signum() <= 0) return@forEach
            val used = remaining.min(entry.amountMinor)
            allocations[entry.id] = used
            remaining = remaining.subtract(used)
        }
        return allocations
    }

    private fun liveCredit(db: SQLiteDatabase, creditId: String): LiveCredit? = db.rawQuery(
        "SELECT c.job_id,c.currency,c.timezone FROM job_credits c WHERE c.id=? " +
            "AND NOT EXISTS(SELECT 1 FROM job_credit_voids v WHERE v.credit_id=c.id)",
        arrayOf(creditId),
    ).use { rows ->
        if (rows.moveToFirst()) LiveCredit(rows.getString(0), rows.getString(1), rows.getString(2)) else null
    }

    private fun appliedFor(db: SQLiteDatabase, creditId: String, credit: LiveCredit): BigInteger =
        allocate(entries(db, credit.jobId, credit.currency), appliedTotal(db, credit.jobId, credit.currency))[creditId]
            ?: BigInteger.ZERO

    private fun writeVoid(db: SQLiteDatabase, creditId: String, replacementId: String?, credit: LiveCredit, at: Long) {
        // An empty replacement marks a plain delete; keep the payload complete so
        // backup revision validation always sees every declared column.
        val replacement = replacementId ?: ""
        val values = mapOf(
            "credit_id" to creditId, "job_id" to credit.jobId,
            "replacement_credit_id" to replacement, "voided_ms" to at, "timezone" to credit.timezone,
        )
        db.execSQL(
            "INSERT INTO job_credit_voids(credit_id,job_id,replacement_credit_id,voided_ms,timezone) VALUES(?,?,?,?,?)",
            arrayOf<Any?>(creditId, credit.jobId, replacement, at, credit.timezone),
        )
        RevisionStore.record(db, "job_credit_void", creditId, credit.jobId, values, at)
    }

    private fun insertApplication(db: SQLiteDatabase, invoiceId: String, jobId: String, currency: String, amount: BigInteger, at: Long) {
        require(amount.signum() > 0 && idPattern.matches(invoiceId) && idPattern.matches(jobId) && BusinessStore.validCurrency(currency)) { "INVALID_JOB_CREDIT" }
        db.execSQL(
            "INSERT INTO invoice_credit_applications(invoice_id,job_id,amount_minor,currency,applied_ms) VALUES(?,?,?,?,?)",
            arrayOf<Any?>(invoiceId, jobId, amount.toString(), currency, at),
        )
        val values = mapOf(
            "invoice_id" to invoiceId, "job_id" to jobId, "amount_minor" to amount.toString(),
            "currency" to currency, "applied_ms" to at,
        )
        RevisionStore.record(db, "invoice_credit_application", invoiceId, jobId, values, at)
    }
}
