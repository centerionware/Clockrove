package io.github.centerionware.clockrove.tracking

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import io.github.centerionware.clockrove.R
import java.math.BigDecimal
import java.math.BigInteger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONObject

/** Immutable prepared invoice data; rendering is derived outside the write lock. */
internal object InvoiceStore {
    data class Record(val id: String, val jobId: String, val number: String, val payload: String, val pdf: ByteArray?, val logo: ByteArray?, val copyId: String? = null, val documentKind: String = "INVOICE", val quoteRevision: Int? = null)
    data class Line(val title: String, val detail: String, val amount: String, val quantityUnits: String? = null,
        val unitPriceMinor: String? = null, val chargeType: String = TaskClassification.UNCLASSIFIED)
    data class Statement(val kind: String, val status: String, val created: Long, val paid: String, val due: String,
        val events: List<Line>, val reference: String = "") {
        fun encode(): JSONObject = JSONObject(mapOf("kind" to kind, "status" to status, "created" to created,
            "paid" to paid, "due" to due, "reference" to reference, "events" to JSONArray(events.map { JSONObject(mapOf("title" to it.title, "detail" to it.detail, "amount" to it.amount)) })))
        companion object {
            fun decode(value: JSONObject): Statement {
                val rows = value.getJSONArray("events")
                return Statement(value.getString("kind"), value.getString("status"), value.getLong("created"), value.getString("paid"), value.getString("due"),
                    (0 until rows.length()).map { val row = rows.getJSONObject(it); Line(row.getString("title"), row.getString("detail"), row.getString("amount")) }, value.optString("reference", ""))
            }
        }
    }
    data class Snapshot(val number: String, val created: Long, val style: String, val currency: String, val digits: Int,
        val company: String, val companyContact: String, val customer: String, val customerContact: String,
        val job: String, val period: String, val basis: String, val header: String, val footer: String,
        val total: String, val email: String, val subject: String, val body: String, val lines: List<Line>,
        val subtotal: String? = null, val taxRateUnits: Int? = null, val taxAmount: String? = null, val statement: Statement? = null,
        val billingPolicy: String? = null, val creditApplied: String? = null) {
        fun encode(): String = JSONObject(mapOf("number" to number, "created" to created, "style" to style, "currency" to currency, "digits" to digits,
            "company" to company, "companyContact" to companyContact, "customer" to customer, "customerContact" to customerContact,
            "job" to job, "period" to period, "basis" to basis, "header" to header, "footer" to footer, "total" to total, "email" to email,
            "subject" to subject, "body" to body, "lines" to JSONArray(lines.map { JSONObject(mapOf("title" to it.title, "detail" to it.detail, "amount" to it.amount, "quantityUnits" to it.quantityUnits, "unitPriceMinor" to it.unitPriceMinor, "chargeType" to it.chargeType)) }),
            "subtotal" to subtotal, "taxRateUnits" to taxRateUnits, "taxAmount" to taxAmount, "statement" to statement?.encode(),
            "billingPolicy" to billingPolicy, "creditApplied" to creditApplied)).toString()
        companion object {
            fun decode(value: String): Snapshot { val v = JSONObject(value); val rows = v.getJSONArray("lines")
                return Snapshot(v.getString("number"), v.getLong("created"), v.getString("style"), v.getString("currency"), v.getInt("digits"),
                    v.getString("company"), v.getString("companyContact"), v.getString("customer"), v.getString("customerContact"), v.getString("job"),
                    v.getString("period"), v.getString("basis"), v.getString("header"), v.getString("footer"), v.getString("total"), v.getString("email"),
                    v.getString("subject"), v.getString("body"), (0 until rows.length()).map { val row = rows.getJSONObject(it); Line(row.getString("title"), row.getString("detail"), row.getString("amount"), if (row.isNull("quantityUnits")) null else row.getString("quantityUnits"), if (row.isNull("unitPriceMinor")) null else row.getString("unitPriceMinor"), row.optString("chargeType", TaskClassification.UNCLASSIFIED)) },
                    if (v.isNull("subtotal")) null else v.getString("subtotal"),
                    if (v.isNull("taxRateUnits")) null else v.getInt("taxRateUnits"),
                    if (v.isNull("taxAmount")) null else v.getString("taxAmount"),
                    if (v.isNull("statement")) null else Statement.decode(v.getJSONObject("statement")),
                    if (v.isNull("billingPolicy")) null else v.getString("billingPolicy"),
                    if (v.isNull("creditApplied")) null else v.getString("creditApplied"))
            }
        }
    }
    fun amount(value: BigInteger, digits: Int): String = BigDecimal(value, digits).toPlainString()
    private fun instant(value: Long, zone: String): String = SimpleDateFormat("yyyy-MM-dd HH:mm XXX", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date(value))
    private fun duration(value: BigInteger, strings: Context): String = strings.getString(
        R.string.invoice_duration_minutes,
        value.add(BigInteger.valueOf(30_000)).divide(BigInteger.valueOf(60_000)).toString(),
    )
    private fun taskLines(report: ReportStore.Report, total: ReportStore.Total, strings: Context, digits: Int,
        symbols: Map<String, String> = emptyMap()): List<Line> =
        report.tasks.map { task ->
            val price = task.priceMinor?.takeIf { task.currency == total.currency }
            val unitPrice = price?.let { strings.getString(
                R.string.invoice_unit_price_each,
                amount(it, digits),
                CurrencyDisplay.symbol(total.currency, strings, symbols),
            ) } ?: strings.getString(R.string.invoice_unit_price_unset)
            val detail = strings.getString(
                R.string.invoice_task_line_detail,
                TaskQuantityStore.format(task.quantityUnits),
                unitPrice,
                strings.getString(
                    R.string.invoice_completed_at,
                    instant(task.completed, report.selection.timezone),
                ),
            )
            Line(task.title, detail,
                price?.let { amount(TaskQuantityStore.amount(it, task.quantityUnits), digits) }.orEmpty(), task.quantityUnits.toString(), price?.toString(), task.chargeType)
        } + listOfNotNull(total.minimumTaskAdjustmentMinor.takeIf { it.signum() > 0 }?.let { fee ->
            Line(
                strings.getString(R.string.invoice_task_minimum_fee),
                strings.getString(R.string.invoice_task_minimum_fee_detail),
                amount(fee, digits),
            )
        })
    private fun timeLines(report: ReportStore.Report, total: ReportStore.Total, strings: Context, digits: Int,
        symbols: Map<String, String> = emptyMap()): List<Line> =
        if (total.policyHourlyMode == InvoiceBillingPolicy.ROUND_TOTAL_UP) listOf(Line(
            strings.getString(R.string.invoice_finalized_work),
            strings.getString(R.string.invoice_hours_count, total.billedHours ?: "0"),
            (total.hourlyAmountMinor ?: total.amountMinor)?.let { amount(it, digits) }.orEmpty(), chargeType = TaskClassification.LABOR,
        ))
        else listOf(Line(strings.getString(R.string.invoice_finalized_work), listOf(
            strings.getString(
                R.string.invoice_actual_work_duration,
                duration(total.durationMillis, strings),
            ),
            strings.getString(R.string.invoice_billed_hours, total.billedHours ?: "0"),
            strings.getString(
                R.string.invoice_billing_basis,
                strings.getString(R.string.invoice_minimum_then_exact),
                total.hourlyMinor?.let {
                    strings.getString(
                        R.string.invoice_rate_per_hour,
                        amount(it, digits),
                        CurrencyDisplay.symbol(total.currency, strings, symbols),
                    )
                } ?: strings.getString(R.string.invoice_hourly_rate_unset),
            ),
        ).joinToString("\n"),
            (total.hourlyAmountMinor ?: total.amountMinor)?.let { amount(it, digits) }.orEmpty(), chargeType = TaskClassification.LABOR)) + report.intervals.map {
                Line(it.date, strings.getString(
                    R.string.invoice_interval_detail,
                    instant(it.start, report.selection.timezone),
                    instant(it.end, report.selection.timezone),
                    duration(BigInteger.valueOf(it.end - it.start), strings),
                ), "")
            }
    fun billableLines(report: ReportStore.Report, strings: Context,
        symbols: Map<String, String> = emptyMap()): List<Line> {
        val total = report.totals.single()
        val digits = CurrencyCatalog.requireDigits(total.currency)
        return when (total.mode) {
            BillingMode.TASK -> taskLines(report, total, strings, digits, symbols)
            BillingMode.HOURLY -> timeLines(report, total, strings, digits, symbols)
            else -> (if (report.intervals.isEmpty()) emptyList()
                else timeLines(report, total, strings, digits, symbols)) + taskLines(report, total, strings, digits, symbols)
        }
    }
    fun coverageProblem(preview: InvoiceCoverageStore.Preview): String? {
        val report = preview.report; val total = report.totals.single()
        if (preview.legacy.isNotEmpty()) return "LEGACY_INVOICE_REVIEW_REQUIRED"
        val billsTime = BillingMode.billsTime(total.mode)
        val billsTasks = BillingMode.billsTasks(total.mode)
        if ((billsTime && report.intervals.isEmpty()) && (billsTasks && report.tasks.isEmpty()) ||
            (total.mode == BillingMode.HOURLY && report.intervals.isEmpty()) ||
            (total.mode == BillingMode.TASK && report.tasks.isEmpty())) return "NO_BILLABLE_ITEMS"
        if (total.amountMinor == null) {
            return if (billsTime && report.intervals.isNotEmpty() && total.hourlyMinor == null)
                "HOURLY_RATE_REQUIRED" else "TASK_PRICES_REQUIRED"
        }
        if (report.intervals.size > 5000 || report.tasks.size > 2000) return "INVOICE_TOO_LARGE"
        return null
    }
    fun prepare(db: SQLiteDatabase, id: String, selection: ReportStore.Selection, at: Long, strings: Context): String? {
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,100}")) || selection.jobIds.size != 1 || at < 0) return "INVALID_INVOICE"
        if (db.rawQuery("SELECT id FROM invoices WHERE id=?", arrayOf(id)).use { it.moveToFirst() }) return "INVOICE_ID_EXISTS"
        val preview = InvoiceCoverageStore.preview(db, ReportStore.read(db, selection))
        return prepareReviewed(db, id, preview, at, strings)
    }
    /** Quote caller supplies a native revalidated report, never client amounts. */
    fun prepareReviewed(db: SQLiteDatabase, id: String, preview: InvoiceCoverageStore.Preview, at: Long, strings: Context,
        agreement: QuoteInvoiceReviewStore.Reviewed? = null): String? {
        val selection = preview.report.selection
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,100}")) || selection.jobIds.size != 1 || at < 0) return "INVALID_INVOICE"
        if (db.rawQuery("SELECT id FROM invoices WHERE id=?", arrayOf(id)).use { it.moveToFirst() }) return "INVOICE_ID_EXISTS"
        coverageProblem(preview)?.let { return it }
        val report = preview.report
        val total = report.totals.single()
        val amountMinor = requireNotNull(total.amountMinor)
        val job = BusinessStore.job(db, selection.jobIds.single()); val company = BusinessStore.settings(db)
        if (!InvoiceEmailTemplate.valid(company.emailSubject, true)) return "INVALID_EMAIL_SUBJECT"
        if (!InvoiceEmailTemplate.valid(company.emailBody, false)) return "INVALID_EMAIL_BODY"
        val taxUnits = agreement?.taxUnits ?: job.effectiveTaxUnits
        if (!TaxRate.valid(taxUnits)) return "INVALID_TAX_RATE"
        val accepted = agreement?.takeIf { it.acceptedParty }?.context?.issued?.payload?.let(::JSONObject)
        val customer = accepted?.getString("customer") ?: job.customer?.name.orEmpty()
        val email = accepted?.getString("email") ?: job.effectiveEmail
        val contact = if (accepted == null) listOf(job.customer?.address.orEmpty(), email, job.customer?.phone.orEmpty()).filter { it.isNotBlank() }.joinToString("\n")
            else listOf(accepted.getString("customerAddress"), email).filter { it.isNotBlank() }.joinToString("\n")
        val sequence = db.rawQuery("SELECT next_invoice_number FROM app_settings WHERE id=1", null).use { it.moveToFirst(); it.getLong(0).coerceAtLeast(1000) }
        if (sequence == Long.MAX_VALUE) return "INVOICE_SEQUENCE_EXHAUSTED"
        val number = "INV-$sequence"
        val digits = CurrencyCatalog.requireDigits(total.currency)
        val tax = TaxRate.amount(amountMinor, taxUnits)
        val subtotal = amount(amountMinor, digits)
        val gross = amountMinor.add(tax)
        val credited = JobCreditStore.available(db, total.jobId, total.currency).min(gross)
        val formatted = amount(gross, digits)
        val quoteCaption = agreement?.let {
            strings.getString(
                R.string.quote_email_reference,
                it.context.issued.number,
                it.context.issued.revision.toString(),
            )
        }
        val lines = billableLines(report, strings, company.currencySymbols).map { line ->
            if (quoteCaption == null) line else line.copy(detail = line.detail + "\n" + quoteCaption)
        }
        val currencySymbol = CurrencyDisplay.symbol(total.currency, strings, company.currencySymbols)
        val values = mapOf("company_name" to company.companyName, "customer_name" to customer, "job_name" to job.settings.name,
            "invoice_number" to number, "amount" to formatted, "currency" to currencySymbol)
        val snapshot = Snapshot(number, at, company.invoiceStyle, total.currency, digits, company.companyName,
            listOf(company.companyEmail, company.companyPhone, company.companyAddress, company.companyWebsite).filter { it.isNotBlank() }.joinToString("\n"),
            customer, contact,
            job.settings.name,
            strings.getString(
                R.string.invoice_period,
                selection.firstDate,
                selection.lastDate,
                selection.timezone,
            ),
            (if (total.mode == BillingMode.TASK) listOfNotNull(
                quoteCaption,
                strings.getString(R.string.invoice_task_basis),
                if (total.minimumTaskAdjustmentMinor.signum() > 0)
                    strings.getString(
                        R.string.invoice_minimum_fee_adjustment,
                        amount(total.minimumTaskAdjustmentMinor, digits),
                        currencySymbol,
                    )
                else null,
                strings.getString(R.string.invoice_currency_rounding, digits.toString()),
            ) else if (total.mode == BillingMode.COMBINED) listOfNotNull(
                quoteCaption,
                total.billedHours?.let { strings.getString(
                    R.string.invoice_time_basis,
                    strings.getString(R.string.invoice_minimum_then_exact),
                    duration(total.durationMillis, strings),
                    it,
                ) },
                strings.getString(R.string.invoice_task_basis),
                if (total.minimumTaskAdjustmentMinor.signum() > 0)
                    strings.getString(
                        R.string.invoice_minimum_fee_adjustment,
                        amount(total.minimumTaskAdjustmentMinor, digits),
                        currencySymbol,
                    )
                else null,
                strings.getString(R.string.invoice_currency_rounding, digits.toString()),
            ) else if (total.policyHourlyMode == InvoiceBillingPolicy.ROUND_TOTAL_UP) listOfNotNull(
                quoteCaption,
                strings.getString(
                    R.string.invoice_billing_basis,
                    strings.getString(R.string.invoice_round_time_up),
                    total.hourlyMinor?.let {
                        strings.getString(
                            R.string.invoice_rate_per_hour,
                            amount(it, digits),
                            currencySymbol,
                        )
                    } ?: strings.getString(R.string.invoice_hourly_rate_unset),
                ),
            ) else listOfNotNull(
                quoteCaption,
                strings.getString(
                    R.string.invoice_time_basis,
                    strings.getString(R.string.invoice_minimum_then_exact),
                    duration(total.durationMillis, strings),
                    total.billedHours ?: "0",
                ),
                strings.getString(R.string.invoice_currency_rounding, digits.toString()),
            )).joinToString(" · "),
            company.invoiceHeader, company.invoiceFooter, formatted, email,
            InvoiceEmailTemplate.renderDefaultAware(strings, company, values, true),
            InvoiceEmailTemplate.renderDefaultAware(strings, company, values, false), lines,
            subtotal, taxUnits, amount(tax, digits), billingPolicy = JSONObject(mapOf(
                "mode" to total.mode, "hourlyMode" to total.policyHourlyMode, "minimumHours" to total.policyMinimumHours,
                "minimumTaskFeeMinor" to total.policyTaskMinimumMinor?.toString(), "exactDurationMillis" to total.durationMillis.toString(),
                "billedHours" to total.billedHours, "taskMinimumAdjustmentMinor" to total.minimumTaskAdjustmentMinor.toString())).toString(),
            creditApplied = credited.takeIf { it.signum() > 0 }?.let { amount(it, digits) })
        // A single SQLite cursor row must remain readable even when exact prices
        // or repeated template substitutions are very large. Reject before any
        // number, source claim or immutable document is committed; never truncate.
        val payload = snapshot.encode()
        if (payload.toByteArray(Charsets.UTF_8).size > 1_000_000) return "INVOICE_TOO_LARGE"
        val logoId = db.rawQuery("SELECT logo_id FROM app_settings WHERE id=1", null).use { it.moveToFirst(); if (it.isNull(0)) null else it.getString(0) }
        db.execSQL("INSERT INTO invoices(id,job_id,customer_id,number,created_ms,payload,logo_id) VALUES(?,?,?,?,?,?,?)", arrayOf<Any?>(id, total.jobId, if (accepted == null) job.customer?.id else agreement.context.agreement.customerId, number, at, payload, logoId))
        InvoiceCoverageStore.reserve(db, id, report, at)
        if (credited.signum() > 0) {
            val applied = JobCreditStore.apply(db, id, total.jobId, total.currency, at)
            check(applied == credited) { "Credit application mismatch" }
        }
        db.execSQL("UPDATE app_settings SET next_invoice_number=? WHERE id=1", arrayOf<Any?>(sequence + 1))
        RevisionStore.snapshotRows(db, "invoices", "invoice", listOf("id", "job_id", "customer_id", "number", "created_ms", "payload", "logo_id"), at, "job_id", "id=?", arrayOf(id))
        RevisionStore.snapshotRows(db, "app_settings", "settings", BusinessSchema.settingsColumns, at)
        return null
    }
    fun read(db: SQLiteDatabase, id: String, includePdf: Boolean = true): Record {
        val header = db.rawQuery("SELECT id,job_id,number,payload,logo_id FROM invoices WHERE id=?", arrayOf(id)).use {
            require(it.moveToFirst()) { "INVOICE_UNAVAILABLE" }
            Record(it.getString(0), it.getString(1), it.getString(2), it.getString(3), null, null) to if (it.isNull(4)) null else it.getString(4)
        }
        return header.first.copy(pdf = if (includePdf) InvoiceBlobs.original(db, id) else null,
            logo = header.second?.let { InvoiceBlobs.logo(db, it) })
    }
}
