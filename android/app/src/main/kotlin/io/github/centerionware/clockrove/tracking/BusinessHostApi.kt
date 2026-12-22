package io.github.centerionware.clockrove.tracking

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import io.github.centerionware.clockrove.localizedContext
import android.content.Intent
import android.os.Handler
import android.os.Looper
import io.flutter.plugin.common.BinaryMessenger
import io.github.centerionware.clockrove.R
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.github.centerionware.clockrove.invoice.TaskShareProvider
import io.github.centerionware.clockrove.widget.TimerWidget
import org.json.JSONObject

/** Strict transport codec. All prices cross the channel as decimal integer strings. */
internal class BusinessHostApi(context: Context, messenger: BinaryMessenger) {
    private val app = context.applicationContext
    private val activity = context as? Activity
    private val main = Handler(Looper.getMainLooper())
    private val repository = TimerRepository.get(app)
    private val channel = MethodChannel(messenger, "clockrove/business/v1", io.flutter.plugin.common.StandardMethodCodec.INSTANCE, messenger.makeBackgroundTaskQueue())
    init {
        channel.setMethodCallHandler { call, result ->
            if (call.method == "shareTaskImages") {
                share(call, result)
                return@setMethodCallHandler
            }
            try {
                val response = BusinessDispatch(repository) { token -> io.github.centerionware.clockrove.invoice.LogoImages.recall(app, token) }.call(call)
                if (response == null) result.notImplemented() else {
                    if (response is TimerRepository.Outcome) {
                        TimerWidget.refreshSettled(app)
                        if (response.conflict == null && call.method in setOf("saveSettings", "saveJob")) {
                            io.github.centerionware.clockrove.location.WorkLocationService.reconcile(app, repository)
                        }
                        result.success(mapOf("version" to response.version, "conflict" to response.conflict))
                    } else result.success(response)
                }
            } catch (_: IllegalArgumentException) { result.error("INVALID_ARGUMENT", "Invalid business request", null) }
            catch (_: ClassCastException) { result.error("INVALID_ARGUMENT", "Invalid business request", null) }
            catch (_: Exception) { result.error("STORAGE_UNAVAILABLE", "Business storage is unavailable", null) }
        }
    }
    /** Builds one chooser intent; images ride on grant-only content URIs. */
    private fun share(call: MethodCall, result: MethodChannel.Result) {
        val input = call.arguments as? Map<*, *> ?: emptyMap<String, Any?>()
        val rawIds = input["attachmentIds"] as? List<*> ?: emptyList<Any?>()
        val ids = rawIds.map { requireNotNull(it as? String) }
        require(ids.all { ATTACHMENT_ID.matches(it) })
        val text = input["text"] as? String
        require(text == null || text.length <= 100_000)
        require(ids.isNotEmpty() || !text.isNullOrBlank())
        val target = activity
        if (target == null) {
            result.error("ACTIVITY_UNAVAILABLE", "Reopen the task to share", null)
            return
        }
        val uris = ids.map { TaskShareProvider.uri(app, it) }
        main.post {
            val intent = when {
                uris.isEmpty() -> Intent(Intent.ACTION_SEND).apply { type = "text/plain" }
                uris.size == 1 -> Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, uris.single())
                }
                else -> Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                }
            }
            if (!text.isNullOrEmpty()) intent.putExtra(Intent.EXTRA_TEXT, text)
            if (uris.isNotEmpty()) {
                val clip = ClipData.newUri(target.contentResolver, localizedContext(app).getString(R.string.document_host_task_photo_label), uris.first())
                for (uri in uris.drop(1)) clip.addItem(ClipData.Item(uri))
                intent.clipData = clip
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            try {
                target.startActivity(Intent.createChooser(intent, null))
                result.success(true)
            } catch (_: ActivityNotFoundException) {
                result.error("NO_COMPATIBLE_APP", "No compatible app is installed", null)
            } catch (_: SecurityException) {
                result.error("SHARE_UNAVAILABLE", "The task images could not be shared", null)
            } catch (_: RuntimeException) {
                result.error("SHARE_UNAVAILABLE", "The share app could not accept this task", null)
            }
        }
    }

    fun detach() { channel.setMethodCallHandler(null) }

    private companion object {
        val ATTACHMENT_ID = Regex("[A-Za-z0-9_-]{1,200}")
    }
}

internal class BusinessDispatch(private val repository: TimerRepository, private val logoLoader: (String) -> LogoStore.Asset? = { null }) {
    private class Input(val value: Map<*, *>) {
        fun string(key: String) = requireNotNull(value[key] as? String) { "Missing $key" }
        fun nullable(key: String): String? { val v = value[key]; require(v == null || v is String); return v }
        fun integer(key: String): Long { val v = value[key]; require(v is Int || v is Long); return (v as Number).toLong() }
        fun int(key: String): Int { val v = integer(key); require(v in Int.MIN_VALUE..Int.MAX_VALUE); return v.toInt() }
        fun bool(key: String) = requireNotNull(value[key] as? Boolean)
        fun nullableBool(key: String): Boolean? { val v = value[key]; require(v == null || v is Boolean); return v }
        fun bytes(key: String): ByteArray = requireNotNull(value[key] as? ByteArray).also { require(it.size in 1..ImageLimits.NORMALIZED_BYTES) }
        fun taskImages(key: String): List<Pair<String, ByteArray>> {
            val rows = requireNotNull(value[key] as? List<*>)
            require(rows.size in 1..ImageLimits.TASK_IMAGES_PER_SELECTION)
            return rows.map { raw -> Input(requireNotNull(raw as? Map<*, *>)).let { it.string("attachmentId") to it.bytes("image") } }
        }
        fun money(key: String): java.math.BigInteger? = nullable(key)?.let(MoneyMath::parse)
        fun quantity(): Long = if (!value.containsKey("quantityUnits")) TaskQuantityStore.one else requireNotNull(money("quantityUnits")).let { require(it.signum() > 0 && it <= java.math.BigInteger.valueOf(Long.MAX_VALUE)); it.toLong() }
        fun strings(key: String): List<String> = requireNotNull(value[key] as? List<*>).map { requireNotNull(it as? String) }
        fun stringMap(key: String): Map<String, String> {
            val raw = value[key] ?: return emptyMap()
            require(raw is Map<*, *>)
            return raw.entries.associate { (entryKey, entryValue) ->
                require(entryKey is String && entryValue is String)
                entryKey to entryValue
            }
        }
    }
    private fun historyEntry(entry: SessionHistoryStore.Entry) = mapOf(
        "id" to entry.id, "jobId" to entry.jobId, "start" to entry.start, "end" to entry.end, "timezone" to entry.timezone,
        "offsetSeconds" to entry.offsetSeconds, "origin" to entry.origin, "needsReview" to entry.needsReview)
    private fun historyRevision(value: SessionHistoryStore.Revision) = mapOf("id" to value.id, "changed" to value.changed,
        "origin" to value.origin, "deleted" to value.deleted, "payload" to value.payload, "parents" to value.parents)
    fun call(call: MethodCall): Any? {
        val input = Input((call.arguments ?: emptyMap<String, Any?>()) as Map<*, *>)
        when (call.method) {
            "currencyPrecision" -> {
                val currency = input.string("currency"); require(BusinessStore.validCurrency(currency))
                return mapOf("currency" to currency, "digits" to repository.quoteCurrencyDigits(input.nullable("quoteId"), currency))
            }
            "quotes" -> {
                val raw = input.value["before"]; require(raw == null || raw is Map<*, *>)
                val before = raw?.let { Input(it).let { cursor -> QuoteStore.Cursor(cursor.integer("created"), cursor.string("id")) } }
                val state = repository.quotes(before, if (input.value.containsKey("limit")) input.int("limit") else 20, input.nullable("status"), input.nullable("jobId"))
                return mapOf("version" to state.version, "today" to state.today, "timezone" to state.timezone,
                    "next" to state.page.next?.let { mapOf("created" to it.created, "id" to it.id) },
                    "entries" to state.page.entries.map { entry -> mapOf("quoteId" to entry.id, "number" to entry.number,
                        "created" to entry.created, "title" to entry.title, "currency" to entry.currency, "total" to entry.total,
                        "validUntil" to entry.validUntil, "revision" to entry.revision, "status" to entry.status,
                        "hasDraft" to entry.hasDraft, "jobId" to entry.jobId, "customer" to entry.customer) })
            }
            "quoteRevision" -> return repository.quoteRevision(input.string("quoteId"), input.int("revision"))?.let(::quoteRevision)
                ?: mapOf("unavailable" to true)
            "quoteHistory" -> return repository.quoteHistory(input.string("quoteId"), if (input.value["before"] == null) null else input.int("before"),
                if (input.value.containsKey("limit")) input.int("limit") else 20).map { mapOf("revision" to it.revision, "created" to it.created, "decision" to it.decision) }
            "quoteScopeContext" -> return repository.quoteScopeContext(input.string("quoteId"), input.int("revision"), input.nullable("jobId")).let { state ->
                mapOf("version" to state.version, "issued" to quoteRevision(state.issued), "latestRevision" to state.latestRevision,
                    "linkedLines" to state.linkedLines.toList(),
                    "bindings" to state.bindings.map { mapOf("lineId" to it.lineId, "jobId" to it.jobId, "taskId" to it.taskId, "kind" to it.kind, "originalRevision" to it.originalRevision) },
                    "jobs" to state.jobs.map { mapOf("jobId" to it.id, "name" to it.name, "mode" to it.mode, "currency" to it.currency, "archived" to it.archived) },
                    "target" to state.target?.let { target -> mapOf("jobId" to target.settings.id, "name" to target.settings.name,
                        "mode" to target.settings.billingMode, "currency" to target.settings.currency, "digits" to CurrencyCatalog.requireDigits(target.settings.currency),
                        "archived" to target.archived, "customerId" to target.settings.customerId, "customerName" to target.customer?.name, "taxUnits" to target.effectiveTaxUnits,
                        "hourlyMinor" to target.effectiveHourlyMinor?.toString()) },
                    "tasks" to state.board?.cards.orEmpty().map { task -> mapOf("taskId" to task.id, "title" to task.title,
                        "completed" to task.completedMillis, "billable" to task.billable, "unitPriceMinor" to task.priceMinor?.toString(), "quantityUnits" to task.quantityUnits.toString(),
                        "ownerQuoteId" to state.taskOwners[task.id]?.first, "ownerLineId" to state.taskOwners[task.id]?.second) })
            }
            "quoteInvoiceContext" -> return quoteInvoiceContext(repository.quoteActualReview(quoteInvoiceRequest(input)))
            "calculateQuoteInvoice" -> {
                val request = quoteInvoiceRequest(Input(requireNotNull(input.value["request"] as? Map<*, *>)))
                val choices = quoteInvoiceChoices(Input(requireNotNull(input.value["choices"] as? Map<*, *>)))
                val state = repository.calculateQuoteInvoice(request, choices)
                val value = state.result.value
                val subtotal = value?.report?.totals?.single()?.amountMinor
                val tax = value?.let { TaxRate.amount(requireNotNull(subtotal), it.taxUnits) }
                val accepted = value?.takeIf { it.acceptedParty }?.context?.issued?.payload?.let(::JSONObject)
                return mapOf("version" to state.version, "problem" to state.result.problem,
                    "subtotalMinor" to subtotal?.toString(), "taxMinor" to tax?.toString(), "totalMinor" to subtotal?.add(requireNotNull(tax))?.toString(),
                    "taxUnits" to value?.taxUnits, "currency" to value?.context?.agreement?.currency, "digits" to value?.context?.digits,
                    "customer" to (accepted?.getString("customer") ?: value?.context?.job?.customer?.name.orEmpty()),
                    "email" to (accepted?.getString("email") ?: value?.context?.job?.effectiveEmail.orEmpty()))
            }
            "quoteInvoices" -> {
                val raw = input.value["before"]; require(raw == null || raw is Map<*, *>)
                val before = raw?.let { Input(it).let { cursor -> cursor.integer("created") to cursor.string("invoiceId") } }
                val limit = if (input.value.containsKey("limit")) input.int("limit") else 20
                val rows = repository.quoteInvoices(input.string("quoteId"), before, limit)
                return mapOf("invoices" to rows.map { mapOf("invoiceId" to it.invoiceId, "number" to it.number, "revision" to it.revision, "originalInvoiceId" to it.originalInvoiceId, "created" to it.created, "createdLabel" to ReportCsv.instant(it.created, "UTC")) },
                    "next" to rows.lastOrNull()?.takeIf { rows.size == limit }?.let { mapOf("created" to it.created, "invoiceId" to it.invoiceId) })
            }
            "quoteScope" -> return repository.quoteScope(input.string("quoteId")).let { (version, bindings) ->
                mapOf("version" to version, "bindings" to bindings.map { mapOf("lineId" to it.lineId, "jobId" to it.jobId,
                    "taskId" to it.taskId, "kind" to it.kind, "originalRevision" to it.originalRevision) })
            }
            "quoteContext" -> return repository.quote(input.string("quoteId")).let { state ->
                mapOf("version" to state.version, "draftJson" to state.draft?.encode(), "draftDigits" to state.draftDigits, "today" to state.today, "timezone" to state.timezone,
                    "draftCustomer" to state.draftCustomer, "draftEmail" to state.draftEmail, "draftCompany" to state.draftCompany, "draftStyle" to state.draftStyle,
                    "latest" to state.latest?.let(::quoteRevision), "linkedJobs" to state.linkedJobs, "jobName" to state.jobName)
            }
            "resolveSessionTime" -> return SessionTime.resolve(input.string("localTime"), input.string("timezone")).map {
                mapOf("instant" to it.instant, "offsetSeconds" to it.offsetSeconds, "label" to it.label)
            }
            "formatSessionTime" -> return SessionTime.format(input.integer("instant"), input.string("timezone")).let {
                mapOf("localTime" to it.localTime, "offsetSeconds" to it.offsetSeconds, "label" to it.label)
            }
            "historyContext" -> return mapOf("timezone" to java.util.TimeZone.getDefault().id, "now" to System.currentTimeMillis())
            "previewLocationRangeDeletion" -> {
                val range = GpsDeletionStore.Range(input.nullable("jobId"), input.integer("start"),
                    input.integer("end"), input.string("timezone"))
                val preview = repository.previewLocationRangeDeletion(range)
                return mapOf("version" to preview.version, "pointCount" to preview.pointCount)
            }
            "sessionDetail" -> return repository.sessionDetail(input.string("jobId"), input.string("sessionId")).let {
                mapOf("version" to it.version, "entry" to it.entry?.let(::historyEntry))
            }
            "sessionAudit" -> {
                val before = if (input.value["before"] == null) null else input.integer("before")
                val result = repository.sessionAudit(input.string("jobId"), before, if (input.value.containsKey("limit")) input.int("limit") else 100)
                return mapOf("version" to result.version, "next" to result.page.next, "events" to result.page.events.map {
                    mapOf("sequence" to it.sequence, "sessionId" to it.sessionId, "revision" to historyRevision(it.revision))
                })
            }
            "sessionHistory" -> {
                val raw = input.value["before"]; require(raw == null || raw is Map<*, *>)
                val before = raw?.let { Input(it).let { cursor -> SessionHistoryStore.Cursor(cursor.integer("start"), cursor.string("id")) } }
                val snapshot = repository.sessionHistory(input.string("jobId"), before, if (input.value.containsKey("limit")) input.int("limit") else 200)
                return mapOf("version" to snapshot.version, "entries" to snapshot.page.entries.map { entry -> mapOf(
                    "id" to entry.id, "jobId" to entry.jobId, "start" to entry.start, "end" to entry.end, "timezone" to entry.timezone,
                    "offsetSeconds" to entry.offsetSeconds, "origin" to entry.origin, "needsReview" to entry.needsReview) },
                    "next" to snapshot.page.next?.let { mapOf("start" to it.start, "id" to it.id) })
            }
            "sessionRevisions" -> return repository.sessionRevisions(input.string("jobId"), input.string("sessionId")).map(::historyRevision)
            "board" -> { val s = repository.boardSnapshot(input.string("jobId")); return mapOf("version" to s.version, "jobId" to s.board.jobId, "name" to s.board.name,
                "currency" to s.board.currency, "fractionDigits" to CurrencyCatalog.requireDigits(s.board.currency), "archived" to s.board.archived,
                "columns" to s.board.columns.map { mapOf("id" to it.id, "name" to it.name, "position" to it.position, "completed" to it.completed) },
                "cards" to s.board.cards.map { mapOf("id" to it.id, "columnId" to it.columnId, "title" to it.title, "description" to it.description, "dueDate" to it.dueDate,
                    "position" to it.position, "completedMillis" to it.completedMillis, "billable" to it.billable, "priceMinor" to it.priceMinor?.toString(), "quantityUnits" to it.quantityUnits.toString(), "currency" to it.currency, "chargeType" to it.chargeType) }) }
            "templates" -> return repository.taskTemplates(input.string("search")).map { mapOf("id" to it.id, "title" to it.title, "description" to it.description,
                "priceMinor" to it.priceMinor?.toString(), "quantityUnits" to it.quantityUnits.toString(), "currency" to it.currency, "sourceJobName" to it.sourceJobName, "chargeType" to it.chargeType) }
            "taskConversation" -> return repository.taskConversation(input.string("jobId"), input.string("taskId")).let { snapshot ->
                val conversation = snapshot.conversation
                mapOf("version" to snapshot.version, "jobId" to conversation.jobId, "taskId" to conversation.taskId, "archived" to conversation.archived,
                    "taskAttachments" to conversation.taskAttachments.map { mapOf("id" to it.id, "commentId" to it.commentId, "created" to it.createdMillis, "bytes" to it.bytes) },
                    "comments" to conversation.comments.map { comment -> mapOf("id" to comment.id, "body" to comment.body, "created" to comment.createdMillis,
                        "updated" to comment.updatedMillis, "attachments" to comment.attachments.map { mapOf("id" to it.id, "commentId" to it.commentId, "created" to it.createdMillis, "bytes" to it.bytes) }) },
                    "events" to conversation.events.map { mapOf("commentId" to it.commentId, "action" to it.action, "recorded" to it.recordedMillis) })
            }
            "taskAttachment" -> return repository.taskAttachment(input.string("attachmentId"))?.let { mapOf("id" to it.id, "taskId" to it.taskId, "commentId" to it.commentId, "image" to it.bytes) }
                ?: mapOf("unavailable" to true)
            "invoices" -> { val s = repository.invoices(input.nullable("jobId")); return mapOf("version" to s.version, "invoices" to s.invoices.map { mapOf("id" to it.id, "number" to it.number, "created" to it.created, "total" to it.total, "currency" to it.currency, "style" to it.style,
                "jobId" to it.jobId, "jobName" to it.jobName, "customer" to it.customer, "jobDeleted" to it.jobDeleted, "legacy" to it.legacy, "paidMinor" to it.paidMinor, "dueMinor" to it.dueMinor, "status" to it.status, "digits" to it.digits,
                "createdLabel" to ReportCsv.instant(it.created, java.util.TimeZone.getDefault().id)) }) }
            "invoicePayments" -> return invoicePayments(repository.invoicePaymentContext(input.string("invoiceId")))
            "invoiceLifecycleContext" -> return repository.invoiceLifecycleContext(input.string("invoiceId")).let { state ->
                mapOf("invoice" to invoicePayments(state.payment), "taxUnits" to state.payment.ledger.document.taxRateUnits,
                    "lines" to state.payment.ledger.document.lines.mapIndexed { index, line -> mapOf("sourceIndex" to index,
                        "title" to line.title, "detail" to line.detail, "amountMinor" to line.amount.takeIf { it.isNotBlank() }?.let { PaymentMath.parseMajor(it, state.payment.ledger.document.digits).toString() },
                        "quantityUnits" to line.quantityUnits, "unitPriceMinor" to line.unitPriceMinor) },
                    "claims" to state.claims.map { claim -> mapOf("id" to claim.id, "taskId" to claim.taskId, "sessionId" to claim.sessionId,
                        "start" to claim.start, "end" to claim.end, "timezone" to claim.timezone,
                        "label" to if (claim.taskId != null) claim.label else "${ReportCsv.instant(requireNotNull(claim.start), requireNotNull(claim.timezone))} — ${ReportCsv.instant(requireNotNull(claim.end), requireNotNull(claim.timezone))} · ${claim.timezone}") })
            }
            "invoiceBillingPreview" -> return invoiceBillingPreview(repository.invoiceBillingPreview(ReportStore.Selection(input.string("firstDate"), input.string("lastDate"), input.string("timezone"), input.strings("jobIds"))))
            "legacyInvoiceContext" -> return legacyInvoiceContext(repository.legacyInvoiceContext(input.string("invoiceId")))
            "archivedJobs" -> { val s = repository.archiveSnapshot(); return mapOf("version" to s.version, "jobs" to s.jobs.map { mapOf("id" to it.id, "name" to it.name, "archivedMillis" to it.archivedMillis, "canDelete" to it.canDelete) }) }
            "reportContext" -> {
                val customers = repository.businessSnapshot().customers
                val jobIds = if (input.value.containsKey("jobIds")) input.strings("jobIds") else null
                require(jobIds == null || jobIds.isNotEmpty() && jobIds.size <= 1000 && jobIds.distinct().size == jobIds.size)
                val timezone = java.util.TimeZone.getDefault().id
                return mapOf("timezone" to timezone,
                    "defaultFirstDate" to repository.defaultReportFirstDate(timezone, jobIds),
                    "jobs" to repository.reportChoices().map { mapOf("id" to it.first, "name" to it.second, "archived" to it.third) },
                    "customers" to customers.map { mapOf("id" to it.id, "name" to it.name, "archived" to it.archived) })
            }
            "businessReport" -> return businessReport(repository.businessReport(BusinessReportStore.Selection(
                input.string("firstDate"), input.string("lastDate"), input.string("timezone"),
                input.strings("jobIds"), input.strings("customerIds"),
            )))
            "companyLogo" -> { val s = repository.logo(); return mapOf("version" to s.version, "id" to s.id, "width" to s.width, "height" to s.height, "png" to s.bytes) }
            "business" -> { val s = repository.businessSnapshot(); return mapOf("version" to s.version, "settings" to settings(s.settings), "customers" to s.customers.map(::customer)) }
            "jobCredits" -> {
                val state = repository.jobCredits(input.string("jobId"))
                val context = state.context
                return mapOf("version" to state.version, "jobId" to context.jobId, "jobName" to context.jobName,
                    "currency" to context.currency, "digits" to context.digits, "timezone" to context.timezone,
                    "now" to context.now, "localNow" to context.localNow.localTime,
                    "nowOffsetSeconds" to context.localNow.offsetSeconds, "nowLabel" to context.localNow.label,
                    "availableMinor" to context.availableMinor.toString(), "appliedMinor" to context.appliedMinor.toString(),
                    "entries" to context.entries.map { entry -> mapOf("id" to entry.id,
                        "amountMinor" to entry.amountMinor.toString(), "currency" to entry.currency,
                        "received" to entry.received, "timezone" to entry.timezone,
                        "offsetSeconds" to entry.offsetSeconds, "receivedLabel" to entry.receivedLabel,
                        "method" to entry.method, "note" to entry.note, "recorded" to entry.recorded,
                        "appliedMinor" to entry.appliedMinor.toString()) })
            }
            "actualCosts" -> {
                val raw = input.value["before"]; require(raw == null || raw is Map<*, *>)
                val before = raw?.let { Input(it).let { cursor -> ActualCostStore.Cursor(cursor.integer("occurred"), cursor.string("id")) } }
                val s = repository.actualCosts(before, if (input.value.containsKey("limit")) input.int("limit") else 100)
                return mapOf("version" to s.version, "next" to s.page.next?.let { mapOf("occurred" to it.occurred, "id" to it.id) }, "entries" to s.page.entries.map { entry -> mapOf(
                    "id" to entry.id, "jobId" to entry.jobId, "jobName" to entry.jobName,
                    "customerId" to entry.customerId, "customerName" to entry.customerName,
                    "taskId" to entry.taskId, "taskName" to entry.taskName,
                    "amountMinor" to entry.amountMinor.toString(), "currency" to entry.currency,
                    "fractionDigits" to CurrencyCatalog.requireDigits(entry.currency),
                    "category" to entry.category, "occurred" to entry.occurred,
                    "timezone" to entry.timezone, "offsetSeconds" to entry.offsetSeconds,
                    "vendor" to entry.vendor, "reference" to entry.reference, "note" to entry.note,
                    "created" to entry.created, "updated" to entry.updated,
                ) })
            }
            "job" -> { val s = repository.jobDetail(input.string("jobId")); return mapOf("version" to s.version, "settings" to job(s.job.settings), "archived" to s.job.archived,
                "archivedMillis" to s.job.archivedMillis, "canDelete" to s.canDelete, "customer" to s.job.customer?.let(::customer), "effectiveEmail" to s.job.effectiveEmail, "effectiveHourlyMinor" to s.job.effectiveHourlyMinor?.toString(), "effectiveTaxUnits" to s.job.effectiveTaxUnits,
                "effectiveHourlyBillingMode" to s.job.effectiveHourlyBillingMode, "effectiveMinimumBillableHours" to s.job.effectiveMinimumBillableHours,
                "effectiveMinimumTaskFeeMinor" to s.job.effectiveMinimumTaskFeeMinor.toString(),
                "effectiveLocationRecording" to repository.locationRecordingEnabled(s.job.settings.id)) }
            "report" -> { val s = repository.report(ReportStore.Selection(input.string("firstDate"), input.string("lastDate"), input.string("timezone"), input.strings("jobIds"))); return report(s) }
        }
        val supported = setOf("prepareQuoteInvoice", "applyQuoteScope", "saveQuote", "issueQuote", "decideQuote", "saveColumn", "reorderColumns", "removeColumn", "saveCard", "moveCard", "removeCard", "copyTemplate", "removeTemplate", "saveSettings", "saveCustomer", "removeCustomer", "saveJob", "archiveJob", "restoreJob", "deleteJob", "prepareInvoice", "reconcileInvoiceCoverage", "applyLogo", "removeLogo", "createManualSession", "correctSession", "deleteSession", "recordInvoicePayment", "reverseInvoicePayment", "prepareInvoiceBalanceCopy", "voidInvoice", "replaceInvoice", "saveTaskComment", "removeTaskComment", "attachTaskImage", "attachTaskImages", "removeTaskImage", "saveActualCost", "removeActualCost", "recordJobCredit", "updateJobCredit", "removeJobCredit")
        val supportedMutations = supported + "deleteLocationRange"
        if (call.method !in supportedMutations) return null
        val id = input.string("id"); val version = input.integer("version"); require(version >= 0)
        val v = Input(requireNotNull(input.value["value"] as? Map<*, *>))
        return when (call.method) {
            "prepareQuoteInvoice" -> repository.prepareQuoteInvoice(id, version, QuoteInvoiceStore.Draft(v.string("invoiceId"),
                quoteInvoiceRequest(Input(requireNotNull(v.value["request"] as? Map<*, *>))),
                quoteInvoiceChoices(Input(requireNotNull(v.value["choices"] as? Map<*, *>)))), v.nullable("languageTag"))
            "applyQuoteScope" -> {
                val rows = requireNotNull(v.value["items"] as? List<*>); require(rows.size in 1..2000)
                val items = rows.map { row -> Input(requireNotNull(row as? Map<*, *>)).let { item ->
                    QuoteScopeStore.Item(item.string("lineId"), item.string("taskId"), item.string("title"), item.bool("existing"))
                } }
                repository.applyQuoteScope(id, version, QuoteScopeStore.Draft(v.string("quoteId"), v.int("revision"), v.string("jobId"), items,
                    v.string("note"), v.bool("confirmed"), v.nullable("newJobName"), v.bool("historicalReviewed"), v.bool("jobDifferencesReviewed"),
                    if (v.value.containsKey("acceptRevision")) v.bool("acceptRevision") else false))
            }
            "saveQuote" -> {
                val rows = requireNotNull(v.value["lines"] as? List<*>); require(rows.size in 1..2000)
                val lines = rows.map { row -> Input(requireNotNull(row as? Map<*, *>)).let { line ->
                    QuoteStore.Line(line.string("lineId"), line.string("title"), line.string("detail"), line.string("kind"), line.string("quantityUnits"), line.string("unitPriceMinor"))
                } }
                repository.saveQuote(id, version, QuoteStore.Draft(v.string("quoteId"), v.nullable("customerId"), v.nullable("jobId"),
                    v.string("title"), v.string("currency"), v.int("taxUnits"), lines, v.nullable("validUntil"), v.string("terms"), v.string("notes")))
            }
            "issueQuote" -> repository.issueQuote(id, version, v.string("quoteId"), v.bool("confirmed"), v.nullable("languageTag"))
            "decideQuote" -> repository.decideQuote(id, version, v.string("quoteId"), v.int("revision"), v.string("decision"), v.string("note"), v.bool("confirmed"))
            "voidInvoice" -> repository.voidInvoice(id, version, InvoiceLifecycleStore.VoidDraft(v.string("invoiceId"), v.string("reason"), v.string("timezone"), v.bool("confirmed")))
            "replaceInvoice" -> {
                val lines = requireNotNull(v.value["lines"] as? List<*>).map { entry ->
                    Input(requireNotNull(entry as? Map<*, *>)).let { line -> InvoiceLifecycleStore.LineEdit(line.int("sourceIndex"), line.string("title"), line.string("detail"), line.nullable("amountMinor"), line.nullable("quantityUnits"), line.nullable("unitPriceMinor")) }
                }
                val added = v.value["addedWork"].let { raw ->
                    require(raw == null || raw is Map<*, *>)
                    raw?.let { Input(it).let { selection -> ReportStore.Selection(selection.string("firstDate"), selection.string("lastDate"), selection.string("timezone"), selection.strings("jobIds")) } }
                }
                repository.replaceInvoice(id, version, InvoiceLifecycleStore.ReplacementDraft(v.string("invoiceId"), v.string("replacementId"), lines,
                    v.int("taxUnits"), v.string("reason"), v.string("timezone"), v.bool("confirmed"), v.strings("releaseClaimIds"), added), v.nullable("languageTag"))
            }
            "createManualSession", "correctSession" -> {
                val draft = SessionHistoryStore.Draft(v.string("sessionId"), v.string("jobId"), v.integer("start"), v.integer("end"), v.string("timezone"), v.int("offsetSeconds"))
                if (call.method == "createManualSession") repository.createManualSession(id, version, draft) else repository.correctSession(id, version, draft)
            }
            "deleteSession" -> repository.deleteSession(id, version, v.string("sessionId"))
            "deleteLocationRange" -> repository.deleteLocationRange(id, version, GpsDeletionStore.Range(v.nullable("jobId"),
                v.integer("start"), v.integer("end"), v.string("timezone")))
            "saveColumn" -> repository.saveColumn(id, version, v.string("columnId"), v.string("jobId"), v.string("name"), v.bool("completed"))
            "reorderColumns" -> repository.reorderColumns(id, version, v.string("jobId"), v.strings("columnIds"))
            "removeColumn" -> repository.removeColumn(id, version, v.string("jobId"), v.string("columnId"), v.nullable("destinationId"))
            "saveCard" -> repository.saveCard(id, version, BoardStore.Draft(v.string("cardId"), v.string("jobId"), v.string("columnId"), v.string("title"), v.string("description"), v.nullable("dueDate"), v.bool("billable"), v.money("priceMinor"), v.string("currency"), v.quantity(), v.value["chargeType"] as? String ?: TaskClassification.LABOR))
            "moveCard" -> repository.moveCard(id, version, v.string("jobId"), v.string("cardId"), v.string("destinationId"), v.int("position"))
            "removeCard" -> repository.removeCard(id, version, v.string("jobId"), v.string("cardId"))
            "saveTaskComment" -> repository.saveTaskComment(id, version, v.string("jobId"), v.string("taskId"), v.string("commentId"), v.string("body"))
            "removeTaskComment" -> repository.removeTaskComment(id, version, v.string("jobId"), v.string("taskId"), v.string("commentId"))
            "attachTaskImage" -> repository.attachTaskImage(id, version, v.string("jobId"), v.string("taskId"), v.nullable("commentId"), v.string("attachmentId"), v.bytes("image"))
            "attachTaskImages" -> repository.attachTaskImages(id, version, v.string("jobId"), v.string("taskId"), v.nullable("commentId"), v.taskImages("images"))
            "removeTaskImage" -> repository.removeTaskImage(id, version, v.string("jobId"), v.string("taskId"), v.string("attachmentId"))
            "saveActualCost" -> repository.saveActualCost(id, version, ActualCostStore.Draft(
                v.string("costId"), v.nullable("jobId"), v.nullable("taskId"), v.string("amountMinor"),
                v.string("currency"), v.string("category"), v.integer("occurred"), v.string("timezone"),
                v.string("vendor"), v.string("reference"), v.string("note"),
            ))
            "removeActualCost" -> repository.removeActualCost(id, version, v.string("costId"))
            "recordJobCredit" -> repository.recordJobCredit(id, version, JobCreditStore.Draft(
                v.string("creditId"), v.string("jobId"), v.string("amountMinor"), v.integer("received"),
                v.string("timezone"), v.string("method"), v.string("note")))
            "updateJobCredit" -> repository.updateJobCredit(id, version, v.string("originalCreditId"), JobCreditStore.Draft(
                v.string("creditId"), v.string("jobId"), v.string("amountMinor"), v.integer("received"),
                v.string("timezone"), v.string("method"), v.string("note")))
            "removeJobCredit" -> repository.removeJobCredit(id, version, v.string("creditId"))
            "copyTemplate" -> repository.copyTaskTemplate(id, version, v.string("templateId"), v.string("cardId"), v.string("jobId"), v.string("columnId"), v.bool("copyPrice"))
            "removeTemplate" -> repository.removeTaskTemplate(id, version, v.string("templateId"))
            "saveSettings" -> repository.saveBusinessSettings(id, version, BusinessStore.Settings(v.string("currency"), v.money("defaultHourlyMinor"), v.string("companyName"), v.string("companyEmail"), v.string("companyPhone"), v.string("companyAddress"), v.string("companyWebsite"), v.string("invoiceHeader"), v.string("invoiceFooter"), v.string("invoiceStyle"), v.string("emailSubject"), v.string("emailBody"), if (v.value.containsKey("defaultTaxUnits")) v.int("defaultTaxUnits") else 0, if (v.value.containsKey("receivablesEmail")) v.string("receivablesEmail") else "", if (v.value.containsKey("defaultLocationRecording")) v.bool("defaultLocationRecording") else true,
                if (v.value.containsKey("hourlyBillingMode")) v.string("hourlyBillingMode") else InvoiceBillingPolicy.MINIMUM_THEN_EXACT,
                if (v.value.containsKey("minimumBillableHours")) v.string("minimumBillableHours") else "0",
                v.money("minimumTaskFeeMinor") ?: java.math.BigInteger.ZERO,
                if (v.value.containsKey("defaultBillingMode")) v.string("defaultBillingMode") else BillingMode.HOURLY,
                v.stringMap("currencySymbols")))
            "saveCustomer" -> repository.saveCustomer(id, version, BusinessStore.Customer(v.string("customerId"), v.string("name"), v.string("email"), v.string("phone"), v.string("address"), v.string("notes"), v.bool("archived")))
            "removeCustomer" -> repository.removeCustomer(id, version, v.string("customerId"))
            "archiveJob" -> repository.archiveJob(id, version, v.string("jobId"))
            "restoreJob" -> repository.restoreJob(id, version, v.string("jobId"))
            "deleteJob" -> repository.deleteJob(id, version, v.string("jobId"))
            "applyLogo" -> repository.applyLogo(id, version, v.string("token")) { logoLoader(v.string("token")) }
            "removeLogo" -> repository.removeLogo(id, version)
            "recordInvoicePayment" -> repository.recordInvoicePayment(id, version, InvoicePaymentStore.Draft(v.string("paymentId"), v.string("invoiceId"), v.string("amountMinor"), v.string("currency"), v.integer("received"), v.string("timezone"), v.string("method"), v.string("reference"), v.string("note")))
            "reverseInvoicePayment" -> repository.reverseInvoicePayment(id, version, InvoicePaymentStore.Reversal(v.string("reversalId"), v.string("invoiceId"), v.string("paymentId"), v.integer("effective"), v.string("timezone"), v.string("note")))
            "prepareInvoiceBalanceCopy" -> repository.prepareInvoiceBalanceCopy(id, version, v.string("copyToken"), v.string("invoiceId"))
            "prepareInvoice" -> repository.prepareInvoice(id, version, v.string("invoiceId"), ReportStore.Selection(v.string("firstDate"), v.string("lastDate"), v.string("timezone"), v.strings("jobIds")), v.nullable("languageTag"))
            "reconcileInvoiceCoverage" -> {
                val raw = requireNotNull(v.value["spans"] as? List<*>); require(raw.size <= 1000)
                val spans = raw.map { entry -> Input(requireNotNull(entry as? Map<*, *>)).let { span -> LegacyInvoiceStore.Span(span.integer("start"), span.integer("end"), span.string("timezone")) } }
                repository.reconcileInvoiceCoverage(id, version, LegacyInvoiceStore.Draft(v.string("invoiceId"), v.strings("taskIds"), spans, v.string("note"), v.bool("confirmed"), v.bool("noSources")))
            }
            "saveJob" -> repository.saveJobSettings(id, version, BusinessStore.JobSettings(v.string("jobId"), v.string("name"), v.integer("colorArgb"), v.string("billingMode"), v.string("currency"), v.money("hourlyRateMinor"), v.nullable("customerId"), v.nullable("customerEmailOverride"), if (v.value["taxUnits"] == null) null else v.int("taxUnits"), v.nullableBool("locationRecordingOverride"), v.nullable("hourlyBillingMode"), v.nullable("minimumBillableHours"), v.money("minimumTaskFeeMinor")))
            else -> error("Unreachable")
        }
    }
    private fun quoteInvoiceRequest(value: Input) = QuoteInvoiceReviewStore.Request(value.string("quoteId"), value.int("revision"),
        ReportStore.Selection(value.string("firstDate"), value.string("lastDate"), value.string("timezone"), listOf(value.string("jobId"))))
    private fun quoteInvoiceChoices(value: Input): QuoteInvoiceReviewStore.Choices {
        val tasks = value.strings("taskIds"); require(tasks.size <= 2000)
        val raw = requireNotNull(value.value["times"] as? List<*>); require(raw.size <= 5000)
        val times = raw.map { row -> Input(requireNotNull(row as? Map<*, *>)).let { QuoteInvoiceReviewStore.Time(it.string("sessionId"), it.integer("start"), it.integer("end")) } }
        return QuoteInvoiceReviewStore.Choices(tasks, times, value.bool("currentPrices"), value.bool("currentTax"), value.bool("currentParty"),
            value.string("note"), value.bool("confirmed"), value.bool("historicalReviewed"))
    }
    private fun quoteInvoiceContext(state: TimerRepository.QuoteActualReview): Map<String, Any?> {
        val context = state.result.context ?: return mapOf("version" to state.version, "problem" to state.result.problem)
        val report = context.coverage.report; val job = context.job; val zone = report.selection.timezone
        return mapOf("version" to state.version, "problem" to state.result.problem, "issued" to quoteRevision(context.issued),
            "historical" to context.historical, "mode" to job.settings.billingMode, "currency" to context.agreement.currency, "digits" to context.digits,
            "jobName" to job.settings.name, "archived" to job.archived, "currentCustomer" to job.customer?.name.orEmpty(), "currentEmail" to job.effectiveEmail,
            "currentContact" to listOf(job.customer?.address.orEmpty(), job.effectiveEmail, job.customer?.phone.orEmpty()).filter { it.isNotBlank() }.joinToString("\n"),
            "estimatedHoursUnits" to context.lines.filter { it.kind == "HOURS" }.fold(java.math.BigInteger.ZERO) { sum, line -> sum.add(java.math.BigInteger(line.quantity)) }.toString(),
            "currentTaxUnits" to job.effectiveTaxUnits, "currentHourlyMinor" to job.effectiveHourlyMinor?.toString(), "acceptedHourlyMinor" to context.acceptedRate?.toString(),
            "tasks" to context.tasks.map { mapOf("taskId" to it.actual.id, "title" to it.actual.title, "lineId" to it.accepted.id,
                "actualQuantityUnits" to it.actual.quantityUnits.toString(), "estimatedQuantityUnits" to it.accepted.quantity,
                "currentUnitPriceMinor" to it.actual.priceMinor?.toString(), "acceptedUnitPriceMinor" to it.accepted.unitPrice,
                "completedLabel" to ReportCsv.instant(it.actual.completed, zone)) },
            "times" to report.intervals.map { mapOf("sessionId" to it.sessionId, "start" to it.start, "end" to it.end,
                "durationMillis" to java.math.BigInteger.valueOf(it.end - it.start).toString(), "label" to "${ReportCsv.instant(it.start, zone)} — ${ReportCsv.instant(it.end, zone)} · $zone") },
            "excluded" to context.coverage.excluded.map { mapOf("invoiceId" to it.invoiceId, "number" to it.number, "title" to it.title) },
            "unfinalized" to report.excluded.map { mapOf("sessionId" to it.sessionId, "reason" to it.reason) },
            "legacy" to context.coverage.legacy.map { mapOf("invoiceId" to it.first, "number" to it.second) })
    }
    private fun quoteRevision(revision: QuoteStore.Revision): Map<String, Any?> = mapOf("quoteId" to revision.quoteId,
        "revision" to revision.revision, "number" to revision.number, "payload" to revision.payload,
        "created" to revision.created, "decision" to revision.decision, "decisionNote" to revision.decisionNote)
    private fun invoicePayments(context: TimerRepository.InvoicePaymentContext): Map<String, Any?> {
        val ledger = context.ledger; val document = ledger.document
        return mapOf("version" to context.version, "invoiceId" to ledger.invoice.id, "number" to document.number,
            "jobId" to ledger.invoice.jobId, "jobName" to document.job, "customer" to document.customer,
            "currency" to document.currency, "digits" to document.digits, "totalMinor" to ledger.balance.total.toString(),
            "paidMinor" to ledger.balance.paid.toString(), "creditAppliedMinor" to ledger.balance.credited.toString(),
            "dueMinor" to ledger.balance.due.toString(), "status" to ledger.balance.status,
            "collectedTaxMinor" to ledger.collectedTax?.toString(),
            "replacesInvoiceId" to context.replacesInvoiceId,
            "void" to context.voidInfo?.let { mapOf("replacementId" to it.replacementId, "creditedMinor" to it.credited, "cancelledMinor" to it.cancelled,
                "created" to it.at, "createdLabel" to ReportCsv.instant(it.at, it.timezone), "timezone" to it.timezone, "reason" to it.reason) }, "legacy" to context.legacy, "jobDeleted" to context.jobDeleted,
            "accountingEmail" to context.accountingEmail, "customerEmail" to document.email,
            "now" to context.now, "timezone" to context.timezone, "localNow" to context.localNow.localTime,
            "nowOffsetSeconds" to context.localNow.offsetSeconds, "nowLabel" to context.localNow.label,
            "payments" to ledger.payments.map { mapOf("id" to it.id, "originalInvoiceId" to it.originalInvoiceId, "currentInvoiceId" to it.currentInvoiceId,
                "amountMinor" to it.amount.toString(), "currency" to it.currency, "received" to it.received, "timezone" to it.timezone,
                "offsetSeconds" to it.offsetSeconds, "receivedLabel" to it.receivedLabel, "method" to it.method, "reference" to it.reference,
                "note" to it.note, "recorded" to it.recorded, "reversalId" to it.reversalId, "reversalNote" to it.reversalNote) },
            "copies" to context.copies.map { mapOf("id" to it.id, "kind" to it.kind, "created" to it.created,
                "createdLabel" to ReportCsv.instant(it.created, context.timezone), "paidMinor" to it.paid, "dueMinor" to it.due) })
    }
    private fun settings(v: BusinessStore.Settings): Map<String, Any?> = mapOf("currency" to v.currency, "fractionDigits" to CurrencyCatalog.requireDigits(v.currency),
        "defaultHourlyMinor" to v.defaultHourlyMinor?.toString(), "companyName" to v.companyName, "companyEmail" to v.companyEmail, "companyPhone" to v.companyPhone,
        "companyAddress" to v.companyAddress, "companyWebsite" to v.companyWebsite, "invoiceHeader" to v.invoiceHeader, "invoiceFooter" to v.invoiceFooter,
        "invoiceStyle" to v.invoiceStyle, "emailSubject" to v.emailSubject, "emailBody" to v.emailBody, "defaultTaxUnits" to v.defaultTaxUnits, "receivablesEmail" to v.receivablesEmail,
        "defaultLocationRecording" to v.defaultLocationRecording, "hourlyBillingMode" to v.hourlyBillingMode,
        "minimumBillableHours" to v.minimumBillableHours, "minimumTaskFeeMinor" to v.minimumTaskFeeMinor.toString(),
        "defaultBillingMode" to v.defaultBillingMode, "currencySymbols" to v.currencySymbols)
    private fun customer(v: BusinessStore.Customer): Map<String, Any?> = mapOf("customerId" to v.id, "name" to v.name, "email" to v.email, "phone" to v.phone, "address" to v.address, "notes" to v.notes, "archived" to v.archived)
    private fun job(v: BusinessStore.JobSettings): Map<String, Any?> = mapOf("jobId" to v.id, "name" to v.name, "colorArgb" to v.colorArgb, "billingMode" to v.billingMode,
        "currency" to v.currency, "fractionDigits" to CurrencyCatalog.requireDigits(v.currency), "hourlyRateMinor" to v.hourlyRateMinor?.toString(), "customerId" to v.customerId, "customerEmailOverride" to v.customerEmailOverride, "taxUnits" to v.taxUnits,
        "locationRecordingOverride" to v.locationRecordingOverride, "hourlyBillingMode" to v.hourlyBillingMode,
        "minimumBillableHours" to v.minimumBillableHours, "minimumTaskFeeMinor" to v.minimumTaskFeeMinor?.toString())
    private fun minuteInstant(value: Long, zone: String): String = java.text.SimpleDateFormat(
        "yyyy-MM-dd HH:mm XXX", java.util.Locale.ROOT,
    ).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }.format(java.util.Date(value))
    private fun invoiceBillingPreview(s: TimerRepository.InvoiceBillingPreview): Map<String, Any?> {
        val preview = s.preview; val report = preview.report; val total = report.totals.single()
        val strings = repository.localizedStrings()
        val currencySymbols = repository.businessSnapshot().settings.currencySymbols
        val digits = CurrencyCatalog.requireDigits(total.currency)
        val subtotal = total.amountMinor?.takeIf { preview.legacy.isEmpty() }
        val tax = subtotal?.takeIf { TaxRate.valid(s.taxUnits) }?.let { TaxRate.amount(it, s.taxUnits) }
        val problem = if (!TaxRate.valid(s.taxUnits)) "INVALID_TAX_RATE" else InvoiceStore.coverageProblem(preview)
        return mapOf("version" to s.version, "jobId" to total.jobId, "jobName" to total.jobName, "currency" to total.currency,
            "taxUnits" to s.taxUnits, "subtotal" to subtotal?.let { InvoiceStore.amount(it, digits) },
            "tax" to tax?.let { InvoiceStore.amount(it, digits) }, "total" to tax?.let { InvoiceStore.amount(requireNotNull(subtotal).add(it), digits) },
            "problem" to problem, "mode" to total.mode,
            "lines" to (if (problem == "INVOICE_TOO_LARGE") emptyList() else InvoiceStore.billableLines(report, strings, currencySymbols)).map { mapOf("title" to it.title, "detail" to it.detail, "amount" to it.amount) },
            "excluded" to preview.excluded.map { mapOf("invoiceId" to it.invoiceId, "number" to it.number, "title" to it.title,
                "detail" to if (it.taskId != null) strings.getString(R.string.invoice_previously_invoiced_task) else "${minuteInstant(requireNotNull(it.start), report.selection.timezone)} — ${minuteInstant(requireNotNull(it.end), report.selection.timezone)}") },
            "legacy" to preview.legacy.map { mapOf("invoiceId" to it.first, "number" to it.second) })
    }
    private fun legacyInvoiceContext(s: TimerRepository.LegacyInvoiceContext): Map<String, Any?> {
        val c = s.context; val zone = java.util.TimeZone.getDefault().id
        return mapOf("version" to s.version, "invoiceId" to c.invoiceId, "number" to c.number, "jobId" to c.jobId,
            "jobName" to c.jobName, "total" to c.total, "currency" to c.currency, "period" to c.period, "legacy" to c.legacy,
            "jobDeleted" to c.jobDeleted, "note" to c.note, "reviewed" to c.reviewed, "timezone" to zone,
            "tasks" to c.tasks.map { mapOf("id" to it.id, "title" to it.title,
                "completedLabel" to it.completed?.let { stamp -> ReportCsv.instant(stamp, zone) }, "invoiceId" to it.invoiceId, "number" to it.number) },
            "reservedTimes" to c.reservedTimes.map { mapOf("start" to it.start, "end" to it.end, "timezone" to it.timezone,
                "startLabel" to ReportCsv.instant(it.start, it.timezone), "endLabel" to ReportCsv.instant(it.end, it.timezone), "invoiceId" to it.invoiceId, "number" to it.number) })
    }
    private fun report(s: TimerRepository.ReportSnapshot): Map<String, Any?> {
        val r = s.report
        val strings = repository.localizedStrings()
        fun point(p: ReportStore.Point) = mapOf("id" to p.id, "sessionId" to p.sessionId, "jobId" to p.jobId, "jobName" to p.jobName, "measured" to p.measured, "latitude" to p.latitude, "longitude" to p.longitude, "accuracy" to p.accuracy, "measuredLabel" to ReportCsv.instant(p.measured, r.selection.timezone))
        return mapOf("version" to s.version, "timezone" to r.selection.timezone, "workCsv" to ReportCsv.work(strings, r), "gpsCsv" to ReportCsv.gps(strings, r),
            "days" to r.days.map { mapOf("date" to it.date, "start" to it.start, "end" to it.end) },
            "intervals" to r.intervals.map { mapOf("sessionId" to it.sessionId, "jobId" to it.jobId, "jobName" to it.jobName, "date" to it.date, "start" to it.start, "end" to it.end, "sourceStart" to it.sourceStart, "sourceEnd" to it.sourceEnd, "origin" to it.origin, "startLabel" to ReportCsv.instant(it.start, r.selection.timezone), "endLabel" to ReportCsv.instant(it.end, r.selection.timezone)) },
            "excluded" to r.excluded.map { mapOf("sessionId" to it.sessionId, "jobId" to it.jobId, "start" to it.start, "end" to it.end, "reason" to it.reason, "startLabel" to ReportCsv.instant(it.start, r.selection.timezone)) },
            "points" to r.points.map(::point),
            "provisionalPoints" to r.provisionalPoints.map(::point),
            "tasks" to r.tasks.map { mapOf("id" to it.id, "jobId" to it.jobId, "title" to it.title, "completed" to it.completed, "priceMinor" to it.priceMinor?.toString(), "quantityUnits" to it.quantityUnits.toString(), "currency" to it.currency, "chargeType" to it.chargeType, "completedLabel" to ReportCsv.instant(it.completed, r.selection.timezone)) },
            "totals" to r.totals.map { mapOf("jobId" to it.jobId, "jobName" to it.jobName, "mode" to it.mode, "currency" to it.currency, "fractionDigits" to CurrencyCatalog.requireDigits(it.currency),
                "durationMillis" to it.durationMillis.toString(), "hourlyMinor" to it.hourlyMinor?.toString(), "amountMinor" to it.amountMinor?.toString(), "missingPrices" to it.missingPrices) })
    }

    private fun businessReport(s: TimerRepository.BusinessReportSnapshot): Map<String, Any?> {
        val r = s.report
        return mapOf(
            "version" to s.version,
            "timezone" to r.selection.timezone,
            "firstDate" to r.selection.firstDate,
            "lastDate" to r.selection.lastDate,
            "asOfExclusiveMillis" to r.asOfExclusiveMillis,
            "excludedUnknownCustomerCostCount" to r.excludedUnknownCustomerCostCount,
            "summaries" to r.summaries.map { value -> mapOf(
                "currency" to value.currency, "digits" to value.digits,
                "invoicedSalesMinor" to value.invoicedSales.toString(), "cashReceivedMinor" to value.cashReceived.toString(),
                "taxBilledMinor" to value.taxBilled.toString(), "taxCollectedMinor" to value.taxCollected.toString(),
                "outstandingMinor" to value.outstanding.toString(), "laborMinor" to value.labor.toString(),
                "suppliesMinor" to value.supplies.toString(), "unclassifiedMinor" to value.unclassified.toString(),
                "directCostsMinor" to value.directCosts.toString(), "overheadMinor" to value.overhead.toString(),
                "grossProfitMinor" to value.grossProfit.toString(), "netProfitMinor" to value.netProfit.toString(),
                "grossMarginPercent" to value.grossMarginPercent, "netMarginPercent" to value.netMarginPercent,
                "cashSurplusMinor" to value.cashSurplus.toString(), "costCount" to value.costCount,
                "unattributedCostCount" to value.unattributedCostCount,
                "legacyInvoiceCount" to value.legacyInvoiceCount, "unknownTaxInvoiceCount" to value.unknownTaxInvoiceCount,
            ) },
            "invoices" to r.invoices.map { value -> mapOf(
                "id" to value.id, "invoiceId" to value.invoiceId, "number" to value.number, "kind" to value.kind,
                "occurred" to value.occurred, "occurredLabel" to ReportCsv.instant(value.occurred, r.selection.timezone),
                "jobId" to value.jobId, "job" to value.job, "customerId" to value.customerId, "customer" to value.customer,
                "currency" to value.currency, "digits" to value.digits,
                "salesMinor" to value.salesMinor?.toString(), "taxMinor" to value.taxMinor?.toString(),
                "legacyTotalMinor" to value.legacyTotalMinor?.toString(), "laborMinor" to value.laborMinor?.toString(),
                "suppliesMinor" to value.suppliesMinor?.toString(), "unclassifiedMinor" to value.unclassifiedMinor?.toString(),
                "relatedInvoiceId" to value.relatedInvoiceId, "reason" to value.reason,
            ) },
            "cash" to r.cash.map { value -> mapOf(
                "id" to value.id, "invoiceId" to value.invoiceId, "paymentId" to value.paymentId,
                "number" to value.number, "kind" to value.kind, "occurred" to value.occurred,
                "occurredLabel" to ReportCsv.instant(value.occurred, r.selection.timezone),
                "jobId" to value.jobId, "job" to value.job, "customerId" to value.customerId, "customer" to value.customer,
                "currency" to value.currency, "digits" to value.digits, "cashMinor" to value.cashMinor.toString(),
                "creditMinor" to value.creditMinor.toString(), "salesMinor" to value.salesMinor?.toString(),
                "taxMinor" to value.taxMinor?.toString(), "reference" to value.reference,
            ) },
            "costs" to r.costs.map { value -> mapOf(
                "id" to value.id, "jobId" to value.jobId, "job" to value.job,
                "customerId" to value.customerId, "customer" to value.customer,
                "taskId" to value.taskId, "task" to value.task,
                "occurred" to value.occurred, "occurredLabel" to ReportCsv.instant(value.occurred, r.selection.timezone),
                "timezone" to value.timezone, "offsetSeconds" to value.offsetSeconds,
                "currency" to value.currency, "digits" to value.digits, "category" to value.category,
                "amountMinor" to value.amountMinor.toString(), "vendor" to value.vendor,
                "reference" to value.reference, "note" to value.note,
            ) },
        )
    }
}
