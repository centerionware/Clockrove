package io.github.centerionware.clockrove.settings

import io.github.centerionware.compatibility.checkedForTest
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.centerionware.clockrove.MainActivity
import io.github.centerionware.clockrove.tracking.TimerRepository
import io.github.centerionware.clockrove.tracking.InvoiceEmailTemplate
import io.github.centerionware.clockrove.tracking.InvoiceStore
import io.github.centerionware.clockrove.tracking.ReportStore
import io.github.centerionware.clockrove.tracking.SessionHistoryStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Actual Flutter + native channel + SQLite journey, not a settings API fixture. */
@RunWith(AndroidJUnit4::class)
class SettingsSaveDeviceTest {
    private data class ScrollPosition(
        val viewport: android.graphics.Rect,
        val firstChild: android.graphics.Rect?,
    )

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation
    private fun matchesLabel(value: CharSequence?, label: String): Boolean {
        val text = value?.toString()?.trim() ?: return false
        return text == label || text.lineSequence().firstOrNull()?.trim() == label
    }
    private fun find(label: String, editable: Boolean = false, checkable: Boolean = false): AccessibilityNodeInfo? {
        val fieldId = when (label) { "Default tax (%)" -> "default-tax-percent"; else -> null }
        fun editableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (node.isEditable && node.className?.toString() == "android.widget.EditText") return node
            for (index in 0 until node.childCount) node.getChild(index)?.let { editableNode(it)?.let { found -> return found } }
            return null
        }
        fun visit(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (!node.refresh()) return null
            if (editable && fieldId != null && node.isVisibleToUser && node.viewIdResourceName == fieldId) {
                editableNode(node)?.let { return it }
            }
            if (checkable && node.isVisibleToUser && node.isCheckable &&
                (matchesLabel(node.text, label) || matchesLabel(node.contentDescription, label) || node.contentDescription?.toString()?.contains(label) == true)) return node
            val matches = matchesLabel(node.text, label) || matchesLabel(node.contentDescription, label) ||
                (editable && android.os.Build.VERSION.SDK_INT >= 26 && node.hintText?.toString()?.contains(label) == true)
            if (node.isVisibleToUser && matches && (!editable || (node.isEditable &&
                node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }))) return node
            for (index in 0 until node.childCount) node.getChild(index)?.let { visit(it)?.let { result -> return result } }
            return null
        }
        return automation.rootInActiveWindow?.let(::visit)
    }
    private fun waitFor(label: String, editable: Boolean = false, checkable: Boolean = false): AccessibilityNodeInfo {
        val until = SystemClock.uptimeMillis() + 30000
        while (SystemClock.uptimeMillis() < until) {
            find(label, editable, checkable)?.let { return it }
            SystemClock.sleep(100)
        }
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "settings-accessibility.txt")
        val dump = StringBuilder()
        fun describe(node: AccessibilityNodeInfo, depth: Int) {
            if (dump.length > 200000 || depth > 50) return
            dump.append(" ".repeat(depth)).append(node.toString()).append('\n')
            for (index in 0 until node.childCount) node.getChild(index)?.let { describe(it, depth + 1) }
        }
        automation.rootInActiveWindow?.let { describe(it, 0) }
        file.writeText(dump.toString())
        automation.takeScreenshot()?.let { bitmap ->
            File(file.parentFile, "settings-screen.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        throw AssertionError("Actual app never exposed $label")
    }
    private fun waitUntil(description: String, timeoutMillis: Long = 30000, predicate: () -> Boolean) {
        val until = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < until) {
            if (predicate()) return
            SystemClock.sleep(100)
        }
        dumpAccessibility("input-readiness")
        throw AssertionError(description)
    }
    private fun keyboardVisible() = automation.windows.any {
        it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD
    }
    private fun hideKeyboard() {
        if (!keyboardVisible()) return
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        waitUntil("Keyboard did not close after Back") { !keyboardVisible() }
        automation.waitForIdle(250, 3000)
    }
    private fun enterText(label: String, value: String) {
        hideKeyboard()
        reveal(label, editable = true)
        focusEditor(label)
        val editable = waitFor(label, editable = true)
        val setText = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
            android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) })
        val deadline = SystemClock.uptimeMillis() + 2_000
        while (setText && SystemClock.uptimeMillis() < deadline &&
            find(label, editable = true)?.text?.toString() != value) {
            SystemClock.sleep(100)
        }
        if (find(label, editable = true)?.text?.toString() != value) {
            // The virtual Flutter editor can reject SET_TEXT even after gaining focus.
            val current = waitFor(label, editable = true)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_MOVE_END)
            repeat(current.text?.length ?: 0) { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DEL) }
            waitUntil("Existing value was not cleared for $label", 5000) {
                find(label, editable = true)?.let { it.isFocused && it.text.isNullOrEmpty() } == true
            }
            instrumentation.sendStringSync(value)
        }
        waitUntil("Entered value was not shown for $label", 5000) {
            find(label, editable = true)?.text?.toString() == value
        }
        hideKeyboard()
        automation.waitForIdle(200, 3000)
    }
    private fun focusEditor(label: String) {
        val field = waitFor(label, editable = true)
        if (field.isFocused) return
        field.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        var nextTouch = SystemClock.uptimeMillis() + 1_000
        waitUntil("Editable field did not focus for $label") {
            val current = find(label, editable = true) ?: return@waitUntil false
            if (current.isFocused) return@waitUntil true
            if (SystemClock.uptimeMillis() >= nextTouch) {
                val window = automation.rootInActiveWindow ?: return@waitUntil false
                val safe = Rect().also(window::getBoundsInScreen)
                // Edge-to-edge Flutter can expose an editor partly behind Android navigation.
                val margin = (64 * instrumentation.targetContext.resources.displayMetrics.density).toInt()
                safe.inset(0, margin)
                val fieldBounds = Rect().also(current::getBoundsInScreen)
                if (fieldBounds.intersect(safe) && fieldBounds.height() >= margin / 2) {
                    tapControl(fieldBounds, label)
                } else {
                    swipeContent(up = fieldBounds.centerY() >= safe.centerY())
                }
                nextTouch = SystemClock.uptimeMillis() + 1_000
            }
            false
        }
    }
    private fun setSwitch(label: String, checked: Boolean, currentChecked: Boolean) {
        reveal(label)
        val current = find(label, checkable = true)
        if (current == null) {
            if (currentChecked != checked) click(label)
            return
        }
        if (current.checkedForTest != checked) {
            assertTrue("Could not change $label", current.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        }
        if (waitForSwitchState(label, checked, 5000)) return

        // Some emulator/API combinations acknowledge Flutter's accessibility
        // ACTION_CLICK without dispatching the SwitchListTile tap. Exercise the
        // same visible control through a touchscreen event before failing.
        val stillCurrent = waitFor(label, checkable = true)
        if (stillCurrent.checkedForTest != checked) {
            tapControl(Rect().also(stillCurrent::getBoundsInScreen), label)
        }
        if (!waitForSwitchState(label, checked, 5000)) {
            dumpAccessibility("switch-state")
            assertEquals("$label did not change after touch input", checked, find(label, checkable = true)?.checkedForTest)
        }
    }
    private fun tapControl(bounds: Rect, label: String) {
        assertFalse("$label has no tappable visible bounds", bounds.isEmpty)
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val downTime = SystemClock.uptimeMillis()
        fun inject(action: Int, eventTime: Long): Boolean {
            val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            return try { automation.injectInputEvent(event, true) } finally { event.recycle() }
        }
        assertTrue("Could not tap $label", inject(MotionEvent.ACTION_DOWN, downTime))
        SystemClock.sleep(60)
        assertTrue("Could not release $label", inject(MotionEvent.ACTION_UP, SystemClock.uptimeMillis()))
    }
    private fun waitForSwitchState(label: String, checked: Boolean, timeoutMillis: Long): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            automation.waitForIdle(100, 1000)
            if (find(label, checkable = true)?.checkedForTest == checked) return true
            SystemClock.sleep(100)
        }
        return false
    }
    private fun openTab(label: String) {
        waitFor("Clockrove")
        if (find("Navigation") != null) click("Navigation")
        click(label)
    }
    private fun click(label: String) {
        var node: AccessibilityNodeInfo? = waitFor(label)
        while (node != null) {
            if ((node.isCheckable || node.isClickable) && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            node = node.parent
        }
        throw AssertionError("Actual app could not click $label")
    }
    private fun capture(name: String) {
        automation.waitForIdle(200, 3000)
        val bitmap = requireNotNull(automation.takeScreenshot())
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "settings-captures").apply { mkdirs() }
        File(directory, "$name.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }
    private fun swipeContent(up: Boolean) {
        val root = automation.rootInActiveWindow ?: return
        val bounds = android.graphics.Rect().also(root::getBoundsInScreen)
        val imeTop = automation.windows
            .filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }
            .map { android.graphics.Rect().also(it::getBoundsInScreen).top }
            .minOrNull()
        val bottom = minOf(bounds.bottom, imeTop ?: bounds.bottom) - 80
        val top = bounds.top + 220
        if (bottom - top < 300) return
        val x = bounds.centerX().toFloat()
        val startY = if (up) bottom - 80 else top + 80
        val endY = if (up) top + (bottom - top) * 2 / 5 else bottom - 160
        val downTime = SystemClock.uptimeMillis()
        fun inject(action: Int, eventTime: Long, y: Float) {
            val event = MotionEvent.obtain(downTime, eventTime, action, x, y, 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
            try { automation.injectInputEvent(event, true) } finally { event.recycle() }
        }
        inject(MotionEvent.ACTION_DOWN, downTime, startY.toFloat())
        for (step in 1..8) {
            val eventTime = SystemClock.uptimeMillis() + 16
            val y = startY + (endY - startY) * step / 8
            inject(MotionEvent.ACTION_MOVE, eventTime, y.toFloat())
            SystemClock.sleep(16)
        }
        inject(MotionEvent.ACTION_UP, SystemClock.uptimeMillis(), endY.toFloat())
    }
    private fun reveal(label: String, editable: Boolean = false, checkable: Boolean = false) {
        for (forward in listOf(true, false)) {
            var attempts = 0
            while (attempts++ < 60 && find(label, editable, checkable) == null) {
                val scrollAction = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                val before = automation.rootInActiveWindow?.let(::scrollPosition)
                fun scroll(node: AccessibilityNodeInfo): Boolean {
                    for (index in 0 until node.childCount) node.getChild(index)?.let { if (scroll(it)) return true }
                    return node.isScrollable && node.performAction(scrollAction)
                }
                val requested = automation.rootInActiveWindow?.let(::scroll) == true
                if (requested && waitForScrollMovement(before, label, editable, checkable)) {
                    if (find(label, editable, checkable) != null) return
                } else {
                    swipeContent(up = forward)
                    SystemClock.sleep(150)
                }
            }
            if (find(label, editable, checkable) != null) return
        }
        waitFor(label, editable, checkable)
    }
    private fun waitForScrollMovement(
        before: ScrollPosition?,
        label: String,
        editable: Boolean,
        checkable: Boolean,
        timeoutMillis: Long = 750,
    ): Boolean {
        // ACTION_SCROLL may be acknowledged before Flutter finishes its animation.
        val startedAt = SystemClock.uptimeMillis()
        var movementDeadline = startedAt + timeoutMillis
        var settleDeadline = movementDeadline + 1500
        var moved = false
        var positionAvailable = before != null
        var lastPosition = before
        var lastMovementAt = startedAt
        var targetVisibleAt: Long? = null
        while (true) {
            val targetVisible = find(label, editable, checkable) != null
            val now = SystemClock.uptimeMillis()
            if (targetVisible) {
                if (targetVisibleAt == null) targetVisibleAt = now
            } else {
                targetVisibleAt = null
            }
            val after = automation.rootInActiveWindow?.let(::scrollPosition)
            if (after == null) {
                if (positionAvailable) {
                    positionAvailable = false
                    movementDeadline = now + timeoutMillis
                    settleDeadline = movementDeadline + 1500
                }
            } else if (!positionAvailable) {
                positionAvailable = true
                lastPosition = after
                lastMovementAt = now
                movementDeadline = now + timeoutMillis
                settleDeadline = movementDeadline + 1500
            } else {
                if (after != lastPosition) {
                    moved = true
                    lastMovementAt = now
                }
                lastPosition = after
            }
            if (after != null && targetVisible && now - maxOf(targetVisibleAt ?: now, lastMovementAt) >= 150) return true
            if (after != null && moved && now - lastMovementAt >= 150) return true
            if (targetVisibleAt != null && now >= settleDeadline && after == null) {
                throw AssertionError("Settings target stayed visible without stable scroll bounds")
            }
            if (!moved && targetVisibleAt == null && now >= movementDeadline) return false
            if (moved && now >= settleDeadline) {
                throw AssertionError("Settings scroll did not settle after accessibility movement")
            }
            SystemClock.sleep(50)
        }
    }
    private fun scrollPosition(node: AccessibilityNodeInfo): ScrollPosition? {
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { child -> scrollPosition(child)?.let { return it } }
        }
        if (!node.isScrollable) return null
        val viewport = android.graphics.Rect().also(node::getBoundsInScreen)
        val firstChild = node.getChild(0)?.let { android.graphics.Rect().also(it::getBoundsInScreen) }
        return ScrollPosition(viewport, firstChild)
    }
    private fun dumpAccessibility(name: String) {
        val dump = StringBuilder()
        dump.append("Capture: ").append(name).append('\n')
        fun describe(node: AccessibilityNodeInfo, depth: Int) {
            if (dump.length > 200000 || depth > 50) return
            dump.append(" ".repeat(depth)).append(node.toString()).append('\n')
            for (index in 0 until node.childCount) node.getChild(index)?.let { describe(it, depth + 1) }
        }
        automation.rootInActiveWindow?.let { describe(it, 0) }
        val externalFiles = instrumentation.targetContext.getExternalFilesDir(null)
        File(externalFiles, "settings-accessibility.txt").writeText(dump.toString())
        automation.takeScreenshot()?.let { bitmap ->
            File(externalFiles, "settings-screen.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }
    @Test fun templatesValidateAndExpandOnActualAndroidWithoutRegexInitialization() {
        try {
            java.util.regex.Pattern.compile("\\{([^{}]*)}")
            fail("Legacy unescaped brace unexpectedly accepted on Android")
        } catch (_: java.util.regex.PatternSyntaxException) { /* Android-only JVM incompatibility reproduced safely. */ }
        val body = "Hello {customer_name},\nInvoice {invoice_number}: {amount} {currency}\n{company_name}"
        assertTrue(InvoiceEmailTemplate.valid("Invoice {invoice_number}", true))
        assertTrue(InvoiceEmailTemplate.valid(body, false))
        for (invalid in listOf("{unknown}", "{", "}", "{company_name", "{{company_name}}", "Invoice {company_name}}")) {
            assertFalse(InvoiceEmailTemplate.valid(invalid, false))
            assertFalse(InvoiceEmailTemplate.valid(invalid, true))
        }
        assertFalse(InvoiceEmailTemplate.valid("Invoice\n{invoice_number}", true))
        val values = mapOf("customer_name" to "Synthetic \$1 \\ customer", "invoice_number" to "INV-1000",
            "amount" to "125.00", "currency" to "USD", "company_name" to "Synthetic company {customer_name}")
        assertEquals("Hello Synthetic \$1 \\ customer,\nInvoice INV-1000: 125.00 USD\nSynthetic company {customer_name}",
            InvoiceEmailTemplate.expand(body, values, false))
        val repository = TimerRepository.get(instrumentation.targetContext)
        val before = repository.businessSnapshot()
        for ((index, invalid) in listOf("{unknown}", "{", "}", "{customer_name", "{{customer_name}}", "{company_name}}").withIndex()) {
            assertEquals("INVALID_EMAIL_SUBJECT", repository.saveBusinessSettings("invalid-subject-$index", before.version, before.settings.copy(emailSubject = invalid)).conflict)
            assertEquals("INVALID_EMAIL_BODY", repository.saveBusinessSettings("invalid-body-$index", before.version, before.settings.copy(emailBody = invalid)).conflict)
            assertEquals(before, repository.businessSnapshot())
        }
        val settings = before.settings.copy(currency = "USD", defaultHourlyMinor = java.math.BigInteger.valueOf(12500), companyName = "Synthetic saved company", emailSubject = "Invoice {invoice_number}", emailBody = body)
        assertNull(repository.saveBusinessSettings("actual-android-template-save", before.version, settings).conflict)
        assertEquals(settings, repository.businessSnapshot().settings)
        val job = repository.createJob("Synthetic actual invoice job")
        assertNull(repository.createManualSession("actual-invoice-work", repository.snapshot().version,
            SessionHistoryStore.Draft("actual-invoice-session", job, 1793491200000, 1793494800000, "UTC", 0)).conflict)
        assertNull(repository.prepareInvoice("actual-invoice-prepare", repository.snapshot().version, "actual-invoice",
            ReportStore.Selection("2026-11-01", "2026-11-01", "UTC", listOf(job))).conflict)
        val invoice = InvoiceStore.Snapshot.decode(repository.invoice("actual-invoice").payload)
        assertEquals("INV-1000", invoice.number)
        assertEquals("Invoice INV-1000", invoice.subject)
        assertTrue(invoice.body.contains("125.00 USD"))
    }
    @Test fun mainSettingsSaveSurvivesNativeCommitAndCanBeOpenedAgain() {
        val app = instrumentation.targetContext
        val repository = TimerRepository.get(app)
        val before = repository.businessSnapshot()
        val savedTaxUnits = if (before.settings.defaultTaxUnits == 12500) 15000 else 12500
        val savedTaxPercent = if (savedTaxUnits == 12500) "1.25" else "1.5"
        // Enable semantics before Flutter creates its accessibility bridge.
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            openTab("More")
            click("Settings"); click("Business and invoices")
            waitFor("Billing defaults")
            enterText("Default tax (%)", savedTaxPercent)
            reveal("Save settings")
            click("Save settings")
            val until = SystemClock.uptimeMillis() + 30000
            while (repository.businessSnapshot().settings.defaultTaxUnits != savedTaxUnits && SystemClock.uptimeMillis() < until) SystemClock.sleep(100)
            val committed = repository.businessSnapshot()
            assertTrue("Changed settings were never committed by the actual app", committed.version > before.version)
            assertEquals("The edited tax default was not persisted", savedTaxUnits, committed.settings.defaultTaxUnits)
            waitFor("Backup and restore"); click("Business and invoices")
            waitFor("Billing defaults")
            assertEquals("The edited setting did not survive reopening Settings", savedTaxUnits, repository.businessSnapshot().settings.defaultTaxUnits)
            capture("main-settings-save-reopened")
        } finally {
            instrumentation.runOnMainSync {
                for (stage in listOf(Stage.RESUMED, Stage.STARTED, Stage.CREATED)) {
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).toList().forEach { it.finish() }
                }
            }
            instrumentation.waitForIdleSync()
            val current = repository.businessSnapshot()
            if (current.settings != before.settings) {
                val cleanupId = "settings-device-cleanup-${java.util.UUID.randomUUID()}"
                assertNull("Could not restore synthetic Settings test data", repository.saveBusinessSettings(cleanupId, current.version, before.settings).conflict)
            }
        }
    }

    @Test fun invoiceStylePreviewOpensRealSampleWithoutSavingInvoiceOrSettings() {
        val app = instrumentation.targetContext
        val repository = TimerRepository.get(app)
        val before = repository.businessSnapshot()
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            openTab("More")
            click("Settings"); click("Business and invoices")
            waitFor("Billing defaults")
            reveal("Preview invoice")
            click("Preview invoice")
            val style = when (before.settings.invoiceStyle) {
                "CLASSIC" -> "Classic"
                "MODERN" -> "Modern"
                else -> "Minimal"
            }
            waitFor("Invoice style preview")
            waitFor("$style · sample invoice")
            waitFor("Page 1 of 1")
            assertEquals("Preview must not change saved settings or consume an invoice number", before, repository.businessSnapshot())
            val directory = File(app.getExternalFilesDir(null), "invoice-previews").apply { mkdirs() }
            automation.waitForIdle(200, 3000)
            val bitmap = requireNotNull(automation.takeScreenshot())
            File(directory, "clockrove-settings-preview-screen.png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        } finally {
            instrumentation.runOnMainSync {
                for (stage in listOf(Stage.RESUMED, Stage.STARTED, Stage.CREATED)) {
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).toList().forEach { it.finish() }
                }
            }
            instrumentation.waitForIdleSync()
        }
    }

    @Test fun locationRecordingDefaultCanBeTurnedOffAndBackOnInActualSettings() {
        val app = instrumentation.targetContext
        val repository = TimerRepository.get(app)
        var before = repository.businessSnapshot()
        if (!before.settings.defaultLocationRecording) {
            assertNull(repository.saveBusinessSettings("location-default-reset", before.version,
                before.settings.copy(defaultLocationRecording = true)).conflict)
            before = repository.businessSnapshot()
        }
        assertTrue(before.settings.defaultLocationRecording)
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        }
        app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            openTab("More"); click("Settings"); click("Maps and location")
            reveal("Record work locations")
            setSwitch(
                "Record work locations",
                checked = false,
                currentChecked = before.settings.defaultLocationRecording,
            )
            capture("location-recording-global-off")
            reveal("Save settings")
            click("Save settings")
            val disabledDeadline = SystemClock.uptimeMillis() + 30000
            while (repository.businessSnapshot().settings.defaultLocationRecording && SystemClock.uptimeMillis() < disabledDeadline) SystemClock.sleep(100)
            assertFalse("Global location recording did not save as off", repository.businessSnapshot().settings.defaultLocationRecording)

            waitFor("Backup and restore"); click("Maps and location")
            reveal("Record work locations")
            setSwitch(
                "Record work locations",
                checked = true,
                currentChecked = repository.businessSnapshot().settings.defaultLocationRecording,
            )
            capture("location-recording-global-on")
            reveal("Save settings")
            click("Save settings")
            val enabledDeadline = SystemClock.uptimeMillis() + 30000
            while (!repository.businessSnapshot().settings.defaultLocationRecording && SystemClock.uptimeMillis() < enabledDeadline) SystemClock.sleep(100)
            assertTrue("Global location recording did not save as on", repository.businessSnapshot().settings.defaultLocationRecording)
        } finally {
            instrumentation.runOnMainSync {
                for (stage in listOf(Stage.RESUMED, Stage.STARTED, Stage.CREATED)) {
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).toList().forEach { it.finish() }
                }
            }
            instrumentation.waitForIdleSync()
        }
    }
}
