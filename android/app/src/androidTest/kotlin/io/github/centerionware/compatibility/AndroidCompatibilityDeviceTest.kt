package io.github.centerionware.compatibility

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Point
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.centerionware.clockrove.MainActivity
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.location.WorkLocationService
import io.github.centerionware.clockrove.location.geofence.AndroidGeofencePlatform
import io.github.centerionware.clockrove.location.workLocationNotification
import io.github.centerionware.clockrove.location.workNotificationsAvailable
import io.github.centerionware.clockrove.tracking.TimerRepository
import io.github.centerionware.clockrove.widget.TaskListWidget
import io.github.centerionware.clockrove.widget.TimerOnlyWidget
import io.github.centerionware.clockrove.widget.TimerWidget
import io.github.centerionware.clockrove.widget.WidgetTestHostActivity
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidCompatibilityDeviceTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val args get() = InstrumentationRegistry.getArguments()
    private val scenario get() = requireNotNull(args.getString("scenario"))
    private val app get() = instrumentation.targetContext
    private val automation by lazy {
        instrumentation.uiAutomation.apply {
            serviceInfo = serviceInfo.apply {
                flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            }
        }
    }
    private val repository get() = TimerRepository.get(app)
    private val evidence get() = File(app.getExternalFilesDir(null), "compatibility").apply { mkdirs() }

    @Test fun legacyCompatibility() {
        assertEquals(24, Build.VERSION.SDK_INT)
        assertTrue(has(Manifest.permission.ACCESS_FINE_LOCATION))
        assertFalse(has(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
        assertTrue(AndroidGeofencePlatform.hasPermission(app))
        assertTrue(workNotificationsAvailable(app))
        val jobName = "Compatibility Android 7 Back"
        val job = repository.createJob(jobName)
        val activity = launchMain()
        try {
            openJob(jobName)
            click("Work history")
            click("Add work entry")
            tap(scrollTo("End local time"))
            await("Editor must focus the final input") { findNode { it.isEditable && it.isFocused } != null }
            val draft = "2026-01-02T13:00:00.000"
            setFocusedText(draft)
            backToDiscard()
            click("Keep editing")
            waitFor(draft)
            backToDiscard()
            click("Discard changes")
            waitFor("Work history")
            assertTrue(repository.sessionHistory(job).page.entries.isEmpty())
            capture("legacy-back")
            val session = start(job)
            val manager = app.getSystemService(NotificationManager::class.java)
            val notificationId = 1936
            manager.notify(notificationId, workLocationNotification(app, repository.snapshot()))
            try {
                await("Android 7 must post the ongoing timer notification without a channel") {
                    manager.activeNotifications.any { it.id == notificationId }
                }
                val notification = manager.activeNotifications.single { it.id == notificationId }.notification
                val clockOut = notification.actions.single()
                assertEquals(app.getString(R.string.widget_stop), clockOut.title)
                clockOut.actionIntent.send()
                await("Legacy notification action must finalize the original timer") { repository.snapshot().running == null }
                assertCompleted(session)
                // Stopping via the notification preserves the origin of the session start.
                assertEquals("MANUAL", repository.sessionHistory(job).page.entries.single().origin)
            } finally {
                manager.cancel(notificationId)
            }
            observed("entry=app-editor,notification mode=system-back foreground=precise separateBackgroundGrant=false draft=retained-then-discarded")
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test fun automationGrant() {
        assertTrue(has(Manifest.permission.ACCESS_COARSE_LOCATION))
        assertTrue(has(Manifest.permission.ACCESS_FINE_LOCATION))
        assertFalse(AndroidGeofencePlatform.hasPermission(app))
        val jobName = "Compatibility location permissions"
        val job = repository.createJob(jobName)
        val activity = launchMain()
        try {
            openJob(jobName)
            click("Work sites")
            click("Allow background location")
            click("Continue")
            if (Build.VERSION.SDK_INT == 29) {
                var choice: AccessibilityNodeInfo? = null
                await("Android background permission dialog") {
                    choice = findNode { node -> node.viewIdResourceName?.substringAfterLast('/') in
                        setOf("permission_allow_foreground_only_button", "permission_deny_button") }
                        ?: find("Keep while-in-use access") ?: find("Allow only while using the app") ?: find("Deny")
                    choice != null
                }
                tap(clickable(requireNotNull(choice)))
            } else {
                waitFor("Permissions")
                back()
            }
            waitFor("Allow background location")
            assertFalse(has(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
            capture("returned-without-background")
            click("Allow background location")
            click("Continue")
            if (Build.VERSION.SDK_INT >= 30) {
                click("Permissions")
                await("Android permission controller location row") {
                    val root = automation.rootInActiveWindow
                    root?.packageName?.toString()?.endsWith("permissioncontroller") == true &&
                        find("Location", actionable = true) != null
                }
                click("Location")
            }
            click("Allow all the time")
            if (Build.VERSION.SDK_INT >= 30) {
                back()
                back()
                back()
            }
            waitFor("Work sites")
            await("System permission and resumed app must agree about background location") {
                AndroidGeofencePlatform.hasPermission(app) && find("Allow background location") == null
            }
            capture("returned-with-background")
            val session = start(job)
            stop()
            assertCompleted(session)
            observed("entry=automation foreground=precise background=denied-then-granted session=${session.id}")
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test fun seedRunning() {
        val job = repository.createJob("Compatibility recovery shift")
        val session = start(job)
        val host = AppWidgetHost(app, 936)
        val manager = AppWidgetManager.getInstance(app)
        val widgetIds = if (Build.VERSION.SDK_INT == 36) TimerWidget.providers.map { provider ->
            host.allocateAppWidgetId().also { id ->
                assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, provider), widgetOptions()))
                assertNull(repository.saveWidgetConfiguration(UUID.randomUUID().toString(), repository.snapshot().version, id, job).conflict)
            }
        } else emptyList()
        File(app.filesDir, "compatibility-running").writeText(
            listOf(session.id, session.jobId, session.startUtcMillis.toString(), *widgetIds.map { it.toString() }.toTypedArray()).joinToString("\n"),
        )
        observed("entry=native-manual session=${session.id} started=${session.startUtcMillis} widgets=${widgetIds.size}")
    }

    @Test fun verifyRunning() {
        val fixture = File(app.filesDir, "compatibility-running").readLines()
        val session = requireNotNull(repository.snapshot().running)
        assertEquals(fixture[0], session.id)
        assertEquals(fixture[1], session.jobId)
        assertEquals(fixture[2].toLong(), session.startUtcMillis)
        assertEquals(args.getString("permission"), permission())
        assertTrue(repository.locationPoints(session.id).isEmpty())
        val manager = AppWidgetManager.getInstance(app)
        for (id in fixture.drop(3).map(String::toInt)) {
            assertNotNull(manager.getAppWidgetInfo(id))
            assertEquals(session.jobId, repository.widgetSnapshot(id).configuration.jobId)
        }
        val activity = launchMain()
        try {
            waitFor("Clock out")
            capture("recovered")
            if (fixture.size > 3) verifyRecoveredWidgets(fixture.drop(3).map(String::toInt), session)
            click("Clock out")
            await("UI clock-out must finalize the original session") { repository.snapshot().running == null }
            assertCompleted(session)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
        observed("entry=app permission=${permission()} session=${session.id} started=${session.startUtcMillis} widgets=${fixture.size - 3}")
    }

    @Test fun notificationAccess() {
        val allowed = args.getString("allowed").toBoolean()
        val blocked = args.getString("blockChannel").toBoolean()
        if (blocked) {
            val manager = app.getSystemService(NotificationManager::class.java)
            assertTrue(manager.areNotificationsEnabled())
            manager.createNotificationChannel(NotificationChannel(
                WorkLocationService.CHANNEL, "Synthetic work channel", NotificationManager.IMPORTANCE_NONE,
            ))
        }
        assertEquals(allowed, workNotificationsAvailable(app))
        val job = repository.createJob("Compatibility notifications")
        val session = start(job)
        val activity = launchMain()
        try {
            waitFor("Clock out")
            if (!allowed) scrollTo("Allow notifications")
            capture("clock-out-available")
            scrollTo("Clock out", direction = -1)
            click("Clock out")
            await("App must clock out independently of notifications") { repository.snapshot().running == null }
            assertCompleted(session)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
        observed("entry=app notifications=$allowed channelBlocked=$blocked session=${session.id}")
    }

    @Test fun foregroundService() {
        val background = has(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        assertTrue(has(Manifest.permission.ACCESS_FINE_LOCATION))
        val job = repository.createJob("Compatibility foreground service $scenario")
        val settings = repository.jobDetail(job).job.settings.copy(locationRecordingOverride = true)
        assertNull(repository.saveJobSettings(UUID.randomUUID().toString(), repository.snapshot().version, settings).conflict)
        val activity = launchMain()
        try {
            click("Clock in")
            await("Clock in must commit the selected job") { repository.snapshot().running?.jobId == job }
            val session = requireNotNull(repository.snapshot().running)
            waitFor("Clock out")
            await("Foreground clock-in must attempt real location startup") {
                WorkLocationService.health !in setOf("STOPPED", "IDLE")
            }
            capture("location-service")
            assertEquals(session, repository.snapshot().running)
            val health = WorkLocationService.health
            click("Clock out")
            await("Service must leave single clock-out control available") { repository.snapshot().running == null }
            val entry = repository.sessionHistory(session.jobId).page.entries.single()
            assertEquals(session.id, entry.id)
            assertNotNull(entry.end)
            val widgetHealth = verifyWidgetService(job)
            observed("entry=app,widget foreground=precise background=$background appService=$health widgetService=$widgetHealth session=${session.id}")
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    @Test fun insets() {
        val jobName = "Compatibility work entry $scenario"
        val job = repository.createJob(jobName)
        val activity = launchMain()
        try {
            openJob(jobName)
            click("Work history")
            click("Add work entry")
            tap(scrollTo("End local time"))
            await("Actual software keyboard must be visible") { keyboardVisible(activity) }
            // Both modes run against the same database, which rejects overlapping work.
            val date = if (scenario == "insets-gestural") "2026-01-02" else "2026-01-03"
            val draft = "${date}T13:00:00.000"
            setFocusedText(draft)
            capture("editor-ime")
            back()
            await("Keyboard must close before navigating") { !keyboardVisible(activity) }
            if (scenario == "insets-gestural") {
                swipeBack(cancel = true)
                assertNotNull("Canceled edge swipe must leave field value", waitFor(draft))
                swipeBack(cancel = false)
            } else {
                back()
            }
            click("Keep editing")
            waitFor(draft)
            backToDiscard()
            click("Discard changes")
            waitFor("Work history")
            assertTrue(repository.sessionHistory(job).page.entries.isEmpty())
            click("Add work entry")
            tap(waitFor("Start local time"))
            await("Start field must summon the keyboard") { keyboardVisible(activity) }
            setFocusedText("${date}T12:00:00.000")
            back()
            await("Start entry keyboard must close") { !keyboardVisible(activity) }
            tap(waitFor("End local time"))
            await("End field must summon the keyboard") { keyboardVisible(activity) }
            setFocusedText(draft)
            back()
            await("End entry keyboard must close") { !keyboardVisible(activity) }
            tap(clickable(scrollTo("Review times and UTC offsets")))
            tap(clickable(scrollTo("Save work entry", 0.52f)))
            await("Physically tapping Save must commit the reviewed interval") {
                repository.sessionHistory(job).page.entries.size == 1
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
        widgetConfiguration(job, jobName)
        observed("entry=app-editor,framework-widget-host mode=${scenario.substringAfter("insets-")} ime=visible draft=retained-then-discarded reviewedEntry=saved")
    }

    private fun widgetOptions() = android.os.Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 340)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 340)
    }

    private fun verifyWidgetService(job: String): String {
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 934)
        val id = host.allocateAppWidgetId()
        val activity = instrumentation.startActivitySync(
            Intent(app, WidgetTestHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, TimerOnlyWidget::class.java)))
            assertNull(repository.saveWidgetConfiguration(UUID.randomUUID().toString(), repository.snapshot().version, id, job).conflict)
            var view: AppWidgetHostView? = null
            instrumentation.runOnMainSync {
                host.startListening()
                view = host.createView(activity, id, manager.getAppWidgetInfo(id)).also { activity.setContentView(it) }
            }
            TimerWidget.refreshAll(app)
            val clockIn = app.getString(R.string.widget_clock_in_job, repository.snapshot().jobs.single().name)
            await("Actual widget must offer the configured clock-in") {
                var ready = false
                instrumentation.runOnMainSync {
                    ready = view?.findViewById<android.view.View>(R.id.widget_action)?.contentDescription == clockIn
                }
                ready
            }
            instrumentation.runOnMainSync { assertTrue(view!!.findViewById<android.view.View>(R.id.widget_action).performClick()) }
            await("Widget PendingIntent must commit the same job") { repository.snapshot().running?.jobId == job }
            val session = requireNotNull(repository.snapshot().running)
            await("Widget must update to Clock out") {
                var ready = false
                instrumentation.runOnMainSync {
                    ready = view?.findViewById<android.view.View>(R.id.widget_action)?.contentDescription ==
                        app.getString(R.string.widget_stop)
                }
                ready
            }
            val health = WorkLocationService.health
            capture("widget-location-service")
            instrumentation.runOnMainSync { assertTrue(view!!.findViewById<android.view.View>(R.id.widget_action).performClick()) }
            await("Widget PendingIntent must clock out without creating a second session") { repository.snapshot().running == null }
            assertEquals("WIDGET", repository.sessionHistory(job).page.entries.first { it.id == session.id }.origin)
            return health
        } finally {
            repository.removeWidgetConfigurations(listOf(id))
            instrumentation.runOnMainSync { host.stopListening(); host.deleteHost(); activity.finish() }
        }
    }

    private fun verifyRecoveredWidgets(ids: List<Int>, session: TimerRepository.Session) {
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 936)
        val activity = instrumentation.startActivitySync(
            Intent(app, WidgetTestHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            assertEquals(TimerWidget.providers.size, ids.size)
            instrumentation.runOnMainSync { host.startListening() }
            for (id in ids) {
                val info = requireNotNull(manager.getAppWidgetInfo(id))
                val provider = info.provider.shortClassName.substringAfterLast('.')
                var view: AppWidgetHostView? = null
                instrumentation.runOnMainSync {
                    view = host.createView(activity, id, info).also { activity.setContentView(it) }
                }
                await("Actual RemoteViews must show committed recovery state for $provider") {
                    var ready = false
                    instrumentation.runOnMainSync {
                        val widget = requireNotNull(view)
                        ready = if (info.provider.className == TaskListWidget::class.java.name) {
                            widget.findViewById<TextView>(R.id.widget_tasks_title)?.text ==
                                app.getString(R.string.widget_due_job, session.jobName)
                        } else {
                            widget.findViewById<TextView>(R.id.widget_job)?.text == session.jobName &&
                                widget.findViewById<android.view.View>(R.id.widget_action)?.contentDescription ==
                                app.getString(R.string.widget_stop)
                        }
                    }
                    ready
                }
                capture("recovered-$provider")
            }
        } finally {
            instrumentation.runOnMainSync { host.stopListening(); activity.finish() }
        }
    }

    private fun widgetConfiguration(job: String, jobName: String) {
        val host = AppWidgetHost(app, 935)
        val manager = AppWidgetManager.getInstance(app)
        val id = host.allocateAppWidgetId()
        val hostActivity = instrumentation.startActivitySync(
            Intent(app, WidgetTestHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, TimerOnlyWidget::class.java)))
            val initial = repository.widgetSnapshot(id).configuration
            instrumentation.runOnMainSync { host.startAppWidgetConfigureActivityForResult(hostActivity, id, 0, 17, null) }
            tap(clickable(waitFor(jobName)))
            capture("widget-setup")
            tap(clickable(scrollTo("Cancel")))
            await("Cancel must return to the widget host") { hostActivity.hasWindowFocus() }
            assertEquals(initial, repository.widgetSnapshot(id).configuration)
            instrumentation.runOnMainSync { host.startAppWidgetConfigureActivityForResult(hostActivity, id, 0, 18, null) }
            tap(clickable(waitFor(jobName)))
            tap(clickable(scrollTo("Save widget")))
            await("Save must persist the chosen binding") { repository.widgetSnapshot(id).configuration.jobId == job }
        } finally {
            repository.removeWidgetConfigurations(listOf(id))
            instrumentation.runOnMainSync { host.deleteHost(); hostActivity.finish() }
        }
    }

    private fun openJob(jobName: String) {
        await("Workspace navigation ready") {
            // Changing the emulator navigation overlay can stall its Quickstep launcher.
            // Dismiss only that system dialog; failures in Clockrove remain visible.
            val root = automation.rootInActiveWindow
            if (root?.packageName == "android" && find("Quickstep isn't responding") != null) {
                findNode { it.viewIdResourceName == "android:id/aerr_close" }
                    ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            find("Navigation", actionable = true) != null || find("Jobs", actionable = true) != null
        }
        if (find("Navigation", actionable = true) != null) click("Navigation")
        click("Jobs")
        click(jobName)
    }

    private fun launchMain(): MainActivity = instrumentation.startActivitySync(
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    ) as MainActivity

    private fun has(permission: String) = app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun permission() = when {
        has(Manifest.permission.ACCESS_FINE_LOCATION) -> "precise"
        has(Manifest.permission.ACCESS_COARSE_LOCATION) -> "approximate"
        else -> "denied"
    }

    private fun start(job: String): TimerRepository.Session {
        assertNull(repository.snapshot().running)
        assertNull(repository.executeFromSurface(UUID.randomUUID().toString(), repository.snapshot().version,
            TimerRepository.Action.START, job, TimerRepository.Origin.MANUAL).conflict)
        return requireNotNull(repository.snapshot().running)
    }

    private fun stop() {
        SystemClock.sleep(10)
        assertNull(repository.executeFromSurface(UUID.randomUUID().toString(), repository.snapshot().version,
            TimerRepository.Action.STOP, null, TimerRepository.Origin.MANUAL).conflict)
    }

    private fun assertCompleted(session: TimerRepository.Session) {
        val entry = repository.sessionHistory(session.jobId).page.entries.single()
        assertEquals(session.id, entry.id)
        assertEquals(session.startUtcMillis, entry.start)
        assertTrue(requireNotNull(entry.end) > entry.start)
        assertTrue(repository.locationPoints(session.id).isEmpty())
    }

    private fun setFocusedText(value: String) {
        val editable = requireNotNull(findNode { it.isEditable && it.isFocused })
        assertTrue(editable.performAction(
            AccessibilityNodeInfo.ACTION_SET_TEXT,
            android.os.Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
            },
        ))
    }

    private fun keyboardVisible(activity: MainActivity): Boolean {
        var visible = false
        instrumentation.runOnMainSync {
            visible = activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
        }
        return visible
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 25000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(100)
        }
        capture("failure")
        throw AssertionError(description)
    }

    private fun findNode(predicate: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        fun visit(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (!node.refresh()) return null
            for (index in 0 until node.childCount) node.getChild(index)?.let { visit(it)?.let { match -> return match } }
            return node.takeIf { it.isVisibleToUser && predicate(it) }
        }
        return automation.rootInActiveWindow?.let(::visit)
    }

    private fun find(label: String, actionable: Boolean = false) = findNode { node ->
        val fieldId = when (label) {
            "Start local time" -> "history-start-local"
            "End local time" -> "history-end-local"
            else -> null
        }
        (!actionable || clickableAncestor(node) != null) && ((fieldId != null && node.viewIdResourceName == fieldId) ||
        listOf(node.text, node.contentDescription, if (Build.VERSION.SDK_INT >= 26) node.hintText else null).any { value ->
            value?.lineSequence()?.any { it.trim().equals(label, ignoreCase = true) || (node.isEditable && it.contains(label)) } == true
        })
    }

    private fun waitFor(label: String): AccessibilityNodeInfo {
        var node: AccessibilityNodeInfo? = null
        await("Visible Android control: $label") { find(label).also { node = it } != null }
        return requireNotNull(node)
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var candidate: AccessibilityNodeInfo? = node
        while (candidate != null) {
            if (candidate.isEnabled && (candidate.isClickable || candidate.isCheckable)) return candidate
            candidate = candidate.parent
        }
        return null
    }

    private fun clickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo =
        requireNotNull(clickableAncestor(node)) { "No enabled action for ${node.text ?: node.contentDescription}" }

    private fun click(label: String) {
        await("Clickable Android control: $label") {
            find(label, actionable = true)?.let(::clickableAncestor)
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
    }

    private fun tap(node: AccessibilityNodeInfo) {
        val bounds = android.graphics.Rect()
        node.getBoundsInScreen(bounds)
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        val time = SystemClock.uptimeMillis()
        inject(time, MotionEvent.ACTION_DOWN, x, y)
        inject(time, MotionEvent.ACTION_UP, x, y)
    }

    private fun backToDiscard() {
        back()
        val deadline = SystemClock.uptimeMillis() + 1500
        while (SystemClock.uptimeMillis() < deadline) {
            if (find("Keep editing") != null) return
            SystemClock.sleep(100)
        }
        // A focused field may reopen the keyboard after dismissing the dialog.
        back()
        waitFor("Keep editing")
    }

    private fun back() {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            assertTrue(automation.injectInputEvent(
                KeyEvent(time, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_BACK, 0),
                true,
            ))
        }
    }

    @Suppress("DEPRECATION")
    private fun displaySize() = Point().also {
        app.getSystemService(android.view.WindowManager::class.java).defaultDisplay.getRealSize(it)
    }

    private fun scrollTo(
        label: String,
        startFraction: Float? = null,
        direction: Int = 1,
    ): AccessibilityNodeInfo {
        val display = displaySize()
        val x = display.x * 0.5f
        val start = display.y * (startFraction ?: if (direction > 0) 0.82f else 0.30f)
        repeat(12) {
            find(label)?.let { node -> return node }
            val time = SystemClock.uptimeMillis()
            inject(time, MotionEvent.ACTION_DOWN, x, start)
            repeat(10) { index ->
                SystemClock.sleep(16)
                inject(time, MotionEvent.ACTION_MOVE, x, start - direction * (index + 1) * display.y * 0.025f)
            }
            inject(time, MotionEvent.ACTION_UP, x, start - direction * display.y * 0.25f)
            SystemClock.sleep(400)
        }
        return waitFor(label)
    }

    private fun swipeBack(cancel: Boolean) {
        val display = displaySize()
        val y = display.y / 2f
        val time = SystemClock.uptimeMillis()
        inject(time, MotionEvent.ACTION_DOWN, 1f, y)
        repeat(10) { index ->
            SystemClock.sleep(20)
            inject(time, MotionEvent.ACTION_MOVE, (index + 1) * display.x / 40f, y)
        }
        inject(time, if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, display.x / 4f, y)
    }

    private fun inject(down: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
        event.source = InputDevice.SOURCE_TOUCHSCREEN
        try { assertTrue(automation.injectInputEvent(event, true)) } finally { event.recycle() }
    }

    private fun capture(name: String) {
        val bitmap = requireNotNull(automation.takeScreenshot())
        File(evidence, "$scenario-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun observed(details: String) {
        val result = "CLOCKROVE_COMPATIBILITY api=${Build.VERSION.SDK_INT} scenario=$scenario $details"
        instrumentation.sendStatus(2, android.os.Bundle().apply { putString("stream", "\n$result\n") })
        File(evidence, "$scenario.txt").writeText("$result\n")
    }
}
