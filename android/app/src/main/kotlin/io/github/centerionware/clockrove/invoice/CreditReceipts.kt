package io.github.centerionware.clockrove.invoice

import android.content.Context
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext
import io.github.centerionware.clockrove.tracking.CurrencyDisplay
import io.github.centerionware.clockrove.tracking.InvoiceStore
import io.github.centerionware.clockrove.tracking.JobCreditStore
import io.github.centerionware.clockrove.tracking.TimerRepository
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * A credit receipt is a derived document: it renders the live credit through the
 * same styles, preview, save, email and share path as prepared invoices and
 * quotes without allocating an invoice number or writing a financial record.
 */
internal object CreditReceipts {
    fun ensure(context: Context, repository: TimerRepository, jobId: String, creditId: String, languageTag: String? = null): InvoiceStore.Record {
        val receipt = repository.creditReceipt(jobId, creditId)
        val strings = localizedContext(context, languageTag)
        val entry = receipt.entry
        val symbols = repository.businessSnapshot().settings.currencySymbols
        val currencySymbol = CurrencyDisplay.symbol(entry.currency, strings, symbols)
        val locale = strings.resources.configuration.locales[0] ?: Locale.getDefault()
        val received = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
            .apply { timeZone = TimeZone.getTimeZone(entry.timezone) }
            .format(Date(entry.received))
        val method = strings.getString(when (entry.method) {
            JobCreditStore.CASH -> R.string.credit_method_cash
            JobCreditStore.CHECK -> R.string.credit_method_check
            else -> R.string.credit_method_electronic
        })
        val amount = InvoiceStore.amount(entry.amountMinor, receipt.digits)
        val number = strings.getString(R.string.credit_receipt_number, entry.id.takeLast(8).uppercase(Locale.ROOT))
        val company = receipt.company
        val customer = receipt.customer
        val customerName = customer?.name.orEmpty()
        val companyName = company.companyName.ifBlank { strings.getString(R.string.app_name) }
        val greeting = if (customerName.isBlank()) {
            strings.getString(R.string.credit_receipt_email_body_generic, number, receipt.jobName, currencySymbol, amount, companyName)
        } else {
            strings.getString(R.string.credit_receipt_email_body, customerName, number, receipt.jobName, currencySymbol, amount, companyName)
        }
        val snapshot = InvoiceStore.Snapshot(
            number = number,
            created = entry.received,
            style = company.invoiceStyle,
            currency = entry.currency,
            digits = receipt.digits,
            company = companyName,
            companyContact = listOf(company.companyAddress, company.companyPhone, company.companyEmail, company.companyWebsite)
                .filter { it.isNotBlank() }.joinToString("\n"),
            customer = customerName,
            customerContact = listOfNotNull(customer?.address, customer?.email, customer?.phone)
                .filter { it.isNotBlank() }.joinToString("\n"),
            job = receipt.jobName,
            period = strings.getString(R.string.pdf_credit_received_on, received),
            basis = if (entry.note.isBlank()) strings.getString(R.string.pdf_credit_method, method)
                else strings.getString(R.string.pdf_credit_method_note, method, entry.note),
            header = "",
            footer = company.invoiceFooter,
            total = amount,
            email = receipt.customer?.email.orEmpty(),
            subject = strings.getString(R.string.credit_receipt_email_subject, number, receipt.jobName),
            body = greeting,
            lines = emptyList(),
        )
        val pdf = InvoicePdf.generate(context, snapshot, receipt.logo, "CREDIT", languageTag, symbols)
        return InvoiceStore.Record(
            id = creditId, jobId = jobId, number = number, payload = snapshot.encode(),
            pdf = pdf, logo = receipt.logo, documentKind = "CREDIT",
        )
    }
}
