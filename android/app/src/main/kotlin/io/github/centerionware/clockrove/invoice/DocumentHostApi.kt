package io.github.centerionware.clockrove.invoice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Handler
import android.os.Looper
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodChannel
import io.github.centerionware.clockrove.tracking.TimerRepository
import java.io.File
import java.io.FileInputStream

internal class DocumentHostApi(
    private val activity: Activity,
    messenger: BinaryMessenger,
    private val backupActionPending: () -> Boolean = { false },
) {
    private val repository = TimerRepository.get(activity.applicationContext)
    private val main = Handler(Looper.getMainLooper())
    private val channel = MethodChannel(messenger, "clockrove/documents/v1", io.flutter.plugin.common.StandardMethodCodec.INSTANCE, messenger.makeBackgroundTaskQueue())
    private data class Save(val bytes: ByteArray, val result: MethodChannel.Result)
    private var save: Save? = null
    private var logoResult: MethodChannel.Result? = null
    private var photoResult: MethodChannel.Result? = null
    private var photoCaptureFile: File? = null
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()
    @Volatile private var attached = true
    init {
        channel.setMethodCallHandler { call, result ->
            try {
                when (call.method) {
                    "settingsInvoicePreview" -> {
                        val style = requireNotNull(call.argument<String>("style"))
                        val currency = requireNotNull(call.argument<String>("currency"))
                        val digits = requireNotNull(call.argument<Int>("digits"))
                        val page = requireNotNull(call.argument<Int>("page"))
                        val currencySymbols = call.argument<Map<*, *>>("currencySymbols")
                            ?.entries?.mapNotNull { entry ->
                                val key = entry.key as? String ?: return@mapNotNull null
                                val value = entry.value as? String ?: return@mapNotNull null
                                key to value
                            }?.toMap().orEmpty()
                        val pdf = InvoiceDocuments.settingsPreview(activity, style, currency, digits,
                            call.argument<ByteArray>("logo"), call.argument<String>("languageTag"), currencySymbols)
                        result.success(InvoiceDocuments.preview(activity, pdf, page))
                    }
                    "pickLogo" -> main.post {
                        if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to choose a logo", null)
                        else if (externalActionPending()) result.error("DOCUMENT_PICKER_OPEN", "Finish the open document or photo action first", null)
                        else {
                            logoResult = result
                            try { activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/png", "image/jpeg", "image/webp"))
                            }, 0xcc43) }
                            catch (_: ActivityNotFoundException) { logoResult = null; result.error("NO_DOCUMENT_PICKER", "No image document picker is installed", null) }
                        }
                    }
                    "pickTaskPhoto" -> launchTaskPhoto(result, camera = false)
                    "captureTaskPhoto" -> launchTaskPhoto(result, camera = true)
                    "invoicePreview", "quotePreview" -> {
                        val id = requireNotNull(call.argument<String>(if (call.method == "quotePreview") "quoteId" else "invoiceId"))
                        val index = requireNotNull(call.argument<Int>("page"))
                        val languageTag = call.argument<String>("languageTag")
                        val quote = call.method == "quotePreview" || call.method.endsWith("Quote")
                        val record = if (quote) InvoiceDocuments.ensureQuote(activity, repository, id, requireNotNull(call.argument<Int>("revision")), languageTag)
                            else InvoiceDocuments.ensure(activity, repository, id, call.argument<String>("copyId"), languageTag)
                        result.success(InvoiceDocuments.preview(activity, record, index) + mapOf(
                            "notice" to InvoiceDocuments.historicalNotice(activity, repository, record, languageTag),
                        ))
                    }
                    "creditReceiptPreview" -> {
                        val record = InvoiceDocuments.ensureCredit(activity, repository,
                            requireNotNull(call.argument<String>("jobId")), requireNotNull(call.argument<String>("creditId")),
                            call.argument<String>("languageTag"))
                        result.success(InvoiceDocuments.preview(activity, record, requireNotNull(call.argument<Int>("page"))) + mapOf("notice" to null))
                    }
                    "saveCreditReceipt" -> {
                        val record = InvoiceDocuments.ensureCredit(activity, repository,
                            requireNotNull(call.argument<String>("jobId")), requireNotNull(call.argument<String>("creditId")),
                            call.argument<String>("languageTag"))
                        val languageTag = call.argument<String>("languageTag")
                        main.post {
                            if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to save this receipt", null)
                            else if (externalActionPending()) result.error("DOCUMENT_PICKER_OPEN", "Finish the open document or photo action first", null)
                            else {
                                save = Save(requireNotNull(record.pdf), result)
                                try { activity.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"; putExtra(Intent.EXTRA_TITLE, InvoiceDocuments.filename(activity, record, languageTag))
                                }, 0xcc42) }
                                catch (_: ActivityNotFoundException) { save = null; result.error("NO_DOCUMENT_PICKER", "No document picker is installed", null) }
                            }
                        }
                    }
                    "emailCreditReceipt", "shareCreditReceipt" -> {
                        val record = InvoiceDocuments.ensureCredit(activity, repository,
                            requireNotNull(call.argument<String>("jobId")), requireNotNull(call.argument<String>("creditId")),
                            call.argument<String>("languageTag"))
                        val languageTag = call.argument<String>("languageTag")
                        val snapshot = io.github.centerionware.clockrove.tracking.InvoiceStore.Snapshot.decode(record.payload)
                        if (call.method == "emailCreditReceipt" && !io.github.centerionware.clockrove.tracking.BusinessStore.validEmail(snapshot.email)) {
                            result.error("CUSTOMER_EMAIL_REQUIRED", "Add an email address for this customer before emailing a credit receipt.", null)
                            return@setMethodCallHandler
                        }
                        val intent = if (call.method == "emailCreditReceipt") {
                            InvoiceDocuments.email(activity, record, repository.businessSnapshot().settings, null, languageTag)
                        } else {
                            Intent.createChooser(
                                InvoiceDocuments.share(activity, record, null, languageTag),
                                localizedContext(activity, languageTag).getString(R.string.share_credit_receipt),
                            )
                        }
                        main.post {
                            if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to share your receipt", null)
                            else try { activity.startActivity(intent); result.success(null) }
                            catch (_: ActivityNotFoundException) { result.error("NO_COMPATIBLE_APP", "No compatible app is installed. Save or share the PDF instead.", null) }
                            catch (_: SecurityException) { result.error("SHARE_UNAVAILABLE", "The receipt could not be shared", null) }
                            catch (_: RuntimeException) { result.error("SHARE_UNAVAILABLE", "The email or share app could not accept this document. Save the PDF instead.", null) }
                        }
                    }
                    "saveReport" -> {
                        val selection = io.github.centerionware.clockrove.tracking.ReportStore.Selection(requireNotNull(call.argument<String>("firstDate")), requireNotNull(call.argument<String>("lastDate")), requireNotNull(call.argument<String>("timezone")), requireNotNull(call.argument<List<*>>("jobIds")).map { requireNotNull(it as? String) })
                        val snapshot = repository.report(selection)
                        val rawVersion = call.argument<Any>("version"); require(rawVersion is Int || rawVersion is Long)
                        val expected = (rawVersion as Number).toLong()
                        if (snapshot.version != expected) { result.error("STALE_STATE", "Work changed. Refresh the report before exporting.", null); return@setMethodCallHandler }
                        val gps = requireNotNull(call.argument<Boolean>("gps"))
                        val strings = localizedContext(activity)
                        val filenameResource = if (gps) R.string.report_filename_gps
                            else R.string.report_filename_work
                        val filename = strings.getString(
                            filenameResource,
                            strings.getString(R.string.app_name),
                            selection.firstDate,
                            selection.lastDate,
                        )
                        val bytes = (if (gps) io.github.centerionware.clockrove.tracking.ReportCsv.gps(strings, snapshot.report) else io.github.centerionware.clockrove.tracking.ReportCsv.work(strings, snapshot.report)).toByteArray(Charsets.UTF_8)
                        main.post {
                            if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to save your report", null)
                            else if (externalActionPending()) result.error("DOCUMENT_PICKER_OPEN", "Finish the open document or photo action first", null)
                            else {
                                save = Save(bytes, result)
                                try { activity.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE); type = "text/csv"; putExtra(Intent.EXTRA_TITLE, filename)
                                }, 0xcc42) }
                                catch (_: ActivityNotFoundException) { save = null; result.error("NO_DOCUMENT_PICKER", "No document picker is installed", null) }
                            }
                        }
                    }
                    "saveBusinessReport" -> {
                        val selection = io.github.centerionware.clockrove.tracking.BusinessReportStore.Selection(
                            requireNotNull(call.argument<String>("firstDate")),
                            requireNotNull(call.argument<String>("lastDate")),
                            requireNotNull(call.argument<String>("timezone")),
                            requireNotNull(call.argument<List<*>>("jobIds")).map { requireNotNull(it as? String) },
                            requireNotNull(call.argument<List<*>>("customerIds")).map { requireNotNull(it as? String) },
                        )
                        val snapshot = repository.businessReport(selection)
                        val rawVersion = call.argument<Any>("version")
                        require(rawVersion is Int || rawVersion is Long)
                        val expected = (rawVersion as Number).toLong()
                        if (snapshot.version != expected) {
                            result.error("STALE_STATE", "Business data changed. Refresh the report before exporting.", null)
                            return@setMethodCallHandler
                        }
                        val pdf = requireNotNull(call.argument<Boolean>("pdf"))
                        val strings = localizedContext(activity)
                        val filenameResource = if (pdf) R.string.business_report_filename_pdf
                            else R.string.business_report_filename_csv
                        val filename = strings.getString(
                            filenameResource,
                            strings.getString(R.string.app_name),
                            selection.firstDate,
                            selection.lastDate,
                        )
                        val bytes = if (pdf) BusinessReportPdf.generate(strings, snapshot.report, repository.businessSnapshot().settings.currencySymbols)
                            else io.github.centerionware.clockrove.tracking.ReportCsv.business(strings, snapshot.report).toByteArray(Charsets.UTF_8)
                        main.post {
                            if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to save your report", null)
                            else if (externalActionPending()) result.error("DOCUMENT_PICKER_OPEN", "Finish the open document or photo action first", null)
                            else {
                                save = Save(bytes, result)
                                try { activity.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = if (pdf) "application/pdf" else "text/csv"
                                    putExtra(Intent.EXTRA_TITLE, filename)
                                }, 0xcc42) }
                                catch (_: ActivityNotFoundException) { save = null; result.error("NO_DOCUMENT_PICKER", "No document picker is installed", null) }
                            }
                        }
                    }
                    "saveInvoice", "saveQuote" -> {
                        val id = requireNotNull(call.argument<String>(if (call.method == "saveQuote") "quoteId" else "invoiceId"))
                        val languageTag = call.argument<String>("languageTag")
                        val quote = call.method == "quotePreview" || call.method.endsWith("Quote")
                        val record = if (quote) InvoiceDocuments.ensureQuote(activity, repository, id, requireNotNull(call.argument<Int>("revision")), languageTag)
                            else InvoiceDocuments.ensure(activity, repository, id, call.argument<String>("copyId"), languageTag)
                        main.post {
                            if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to save your invoice", null)
                            else if (externalActionPending()) result.error("DOCUMENT_PICKER_OPEN", "Finish the open document or photo action first", null)
                            else {
                                save = Save(requireNotNull(record.pdf), result)
                                try { activity.startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE); type = "application/pdf"; putExtra(Intent.EXTRA_TITLE, InvoiceDocuments.filename(activity, record, languageTag))
                                }, 0xcc42) }
                                catch (_: ActivityNotFoundException) { save = null; result.error("NO_DOCUMENT_PICKER", "No document picker is installed", null) }
                            }
                        }
                    }
                    "emailInvoice", "shareInvoice", "emailQuote", "shareQuote" -> {
                        val id = requireNotNull(call.argument<String>(if (call.method.endsWith("Quote")) "quoteId" else "invoiceId"))
                        val languageTag = call.argument<String>("languageTag")
                        val quote = call.method == "quotePreview" || call.method.endsWith("Quote")
                        val record = if (quote) InvoiceDocuments.ensureQuote(activity, repository, id, requireNotNull(call.argument<Int>("revision")), languageTag)
                            else InvoiceDocuments.ensure(activity, repository, id, call.argument<String>("copyId"), languageTag)
                        val notice = InvoiceDocuments.historicalNotice(activity, repository, record, languageTag)
                        val intent = if (call.method == "emailInvoice" || call.method == "emailQuote") {
                            InvoiceDocuments.email(activity, record, repository.businessSnapshot().settings, notice, languageTag)
                        } else {
                            val title = localizedContext(activity, languageTag).getString(
                                if (quote) R.string.share_quote else R.string.share_invoice,
                            )
                            Intent.createChooser(InvoiceDocuments.share(activity, record, notice, languageTag), title)
                        }
                        main.post {
                            if (!attached || activity.isFinishing) result.error("ACTIVITY_UNAVAILABLE", "Reopen the app to share your invoice", null)
                            else try { activity.startActivity(intent); result.success(null) }
                            catch (_: ActivityNotFoundException) { result.error("NO_COMPATIBLE_APP", "No compatible app is installed. Save or share the PDF instead.", null) }
                            catch (_: SecurityException) { result.error("SHARE_UNAVAILABLE", "The invoice could not be shared", null) }
                            catch (_: RuntimeException) { result.error("SHARE_UNAVAILABLE", "The email or share app could not accept this document. Save the PDF instead.", null) }
                        }
                    }
                    else -> result.notImplemented()
                }
            } catch (failure: IllegalArgumentException) {
                if (failure.message == "PAYMENT_HISTORY_TOO_LARGE") result.error("PAYMENT_HISTORY_TOO_LARGE", "This history is too long for one PDF. Open individual saved receipts instead.", null)
                else if (failure.message == "BUSINESS_REPORT_PDF_TOO_LARGE") result.error("REPORT_TOO_LARGE", "Choose a shorter period for PDF export, or export the full report as CSV.", null)
                else result.error("DOCUMENT_UNAVAILABLE", "The selected document is unavailable", null)
            }
            catch (_: Exception) { result.error("DOCUMENT_UNAVAILABLE", "The document could not be prepared. Your saved invoice is retained.", null) }
        }
    }
    fun hasPendingExternalAction(): Boolean = save != null || logoResult != null || photoResult != null

    private fun externalActionPending() = hasPendingExternalAction() || backupActionPending()

    private fun launchTaskPhoto(result: MethodChannel.Result, camera: Boolean) = main.post {
        if (!attached || activity.isFinishing) {
            result.error("ACTIVITY_UNAVAILABLE", localizedContext(activity).getString(R.string.document_host_photo_activity_unavailable), null)
            return@post
        }
        if (externalActionPending()) {
            result.error("DOCUMENT_PICKER_OPEN", "Finish the open document or photo action first", null)
            return@post
        }
        val requestCode = if (camera) 0xcc45 else 0xcc44
        try {
            val intent = if (camera) {
                val directory = File(activity.cacheDir, "task-captures").apply { mkdirs() }
                val file = File.createTempFile("capture-", ".jpg", directory)
                val uri = Uri.parse("content://${activity.packageName}.task-capture/capture/${file.name}")
                photoCaptureFile = file
                Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                    clipData = ClipData.newUri(activity.contentResolver, localizedContext(activity).getString(R.string.document_host_task_photo_label), uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/png", "image/jpeg", "image/webp"))
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
            if (camera && isCiCameraFixtureEnabled()) {
                intent.setClassName(
                    activity,
                    "io.github.centerionware.clockrove.testsupport.TaskPhotoCameraActivity",
                )
            }
            photoResult = result
            activity.startActivityForResult(intent, requestCode)
        } catch (_: ActivityNotFoundException) {
            photoResult = null
            photoCaptureFile?.delete()
            photoCaptureFile = null
            result.error(if (camera) "NO_CAMERA_APP" else "NO_DOCUMENT_PICKER", if (camera) "No camera app is available" else "No image picker is installed", null)
        } catch (_: SecurityException) {
            photoResult = null
            photoCaptureFile?.delete()
            photoCaptureFile = null
            result.error("PHOTO_SOURCE_UNAVAILABLE", "The selected photo source could not be opened", null)
        } catch (_: RuntimeException) {
            photoResult = null
            photoCaptureFile?.delete()
            photoCaptureFile = null
            result.error("PHOTO_SOURCE_UNAVAILABLE", "The selected photo source could not be opened", null)
        }
    }

    private fun isCiCameraFixtureEnabled(): Boolean =
        (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
            activity.getSharedPreferences("clockrove_ci_test_flags", Context.MODE_PRIVATE)
                .getBoolean("camera_fixture", false)

    fun activityResult(code: Int, status: Int, data: Intent?): Boolean {
        if (code == 0xcc44 || code == 0xcc45) {
            val pending = photoResult ?: return true
            photoResult = null
            val camera = code == 0xcc45
            val file = photoCaptureFile
            photoCaptureFile = null
            val strings = localizedContext(activity)
            if (status != Activity.RESULT_OK) {
                file?.delete()
                pending.success(null)
                return true
            }
            writer.execute {
                try {
                    val images = if (camera) {
                        val capture = requireNotNull(file).also { require(it.isFile && it.length() in 1..io.github.centerionware.clockrove.tracking.ImageLimits.SOURCE_BYTES) }
                        listOf(FileInputStream(capture).use { LogoImages.normalize(activity, it).bytes })
                    } else {
                        val selected = data?.clipData?.let { clip ->
                            (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                        } ?: listOfNotNull(data?.data)
                        val uris = selected.distinctBy { it.toString() }
                        if (uris.isEmpty()) throw TaskPhotoImportException("PHOTO_SOURCE_UNAVAILABLE", strings.getString(R.string.document_host_no_photos_selected))
                        if (uris.size > io.github.centerionware.clockrove.tracking.ImageLimits.TASK_IMAGES_PER_SELECTION) {
                            throw TaskPhotoImportException("TASK_IMAGE_SELECTION_LIMIT", strings.getString(R.string.document_host_photo_selection_limit))
                        }
                        val normalized = ArrayList<ByteArray>(uris.size)
                        var totalBytes = 0L
                        for (uri in uris) {
                            val input = requireNotNull(activity.contentResolver.openInputStream(uri))
                            val bytes = input.use { LogoImages.normalize(activity, it).bytes }
                            totalBytes += bytes.size
                            if (totalBytes > io.github.centerionware.clockrove.tracking.ImageLimits.TASK_IMAGE_BATCH_BYTES) {
                                throw TaskPhotoImportException("TASK_IMAGE_BATCH_STORAGE_LIMIT", strings.getString(R.string.document_host_photo_batch_size_limit))
                            }
                            normalized.add(bytes)
                        }
                        normalized
                    }
                    main.post { if (attached) pending.success(images) else pending.error("ACTIVITY_UNAVAILABLE", strings.getString(R.string.document_host_photo_activity_unavailable), null) }
                } catch (failure: TaskPhotoImportException) {
                    main.post { pending.error(failure.code, failure.message, null) }
                } catch (_: Exception) {
                    main.post { pending.error("INVALID_TASK_PHOTO", strings.getString(R.string.document_host_photo_invalid_image), null) }
                } finally {
                    file?.delete()
                }
            }

            return true
        }
        if (code == 0xcc43) {
            val pending = logoResult ?: return true
            logoResult = null
            val uri = data?.data
            if (status != Activity.RESULT_OK || uri == null) { pending.success(null); return true }
            val strings = localizedContext(activity)
            writer.execute {
                try {
                    val asset = requireNotNull(activity.contentResolver.openInputStream(uri)).use { LogoImages.normalize(activity, it) }
                    LogoImages.remember(activity, asset)
                    main.post { pending.success(mapOf("token" to asset.id, "width" to asset.width, "height" to asset.height, "png" to asset.bytes)) }
                } catch (_: Exception) { main.post { pending.error("INVALID_LOGO", strings.getString(R.string.document_host_photo_invalid_image), null) } }
            }
            return true
        }
        if (code != 0xcc42) return false
        val pending = save ?: return true
        save = null
        val uri = data?.data
        if (status != Activity.RESULT_OK || uri == null) { pending.result.success(false); return true }
        writer.execute {
            try {
                val bytes = pending.bytes
                requireNotNull(activity.contentResolver.openOutputStream(uri, "w")).use { it.write(bytes) }
                main.post { pending.result.success(true) }
            } catch (_: Exception) { main.post { pending.result.error("SAVE_UNAVAILABLE", "The PDF could not be saved. Your prepared invoice is retained.", null) } }
        }
        return true
    }

    private class TaskPhotoImportException(val code: String, override val message: String) : Exception(message)

    fun detach() {
        attached = false
        val strings = localizedContext(activity)
        logoResult?.error("ACTIVITY_UNAVAILABLE", strings.getString(R.string.document_host_logo_activity_unavailable), null)
        logoResult = null
        save?.result?.error("ACTIVITY_UNAVAILABLE", strings.getString(R.string.document_host_invoice_activity_unavailable), null)
        save = null
        photoResult?.error("ACTIVITY_UNAVAILABLE", strings.getString(R.string.document_host_photo_activity_unavailable), null)
        photoResult = null
        photoCaptureFile?.delete()
        photoCaptureFile = null
        writer.shutdown()
        channel.setMethodCallHandler(null)
    }
}
