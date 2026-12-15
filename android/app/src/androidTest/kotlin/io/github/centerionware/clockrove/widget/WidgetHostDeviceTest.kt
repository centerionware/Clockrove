package io.github.centerionware.clockrove.widget

import io.github.centerionware.compatibility.checkedForTest
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.FrameLayout
import android.widget.ListView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.tracking.BoardStore
import io.github.centerionware.clockrove.tracking.TimerRepository
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Actual framework host, remote service, scrolling and PendingIntent handoff. Not a launcher mock. */
@RunWith(AndroidJUnit4::class)
class WidgetHostDeviceTest {
    @get:org.junit.Rule val caseName = org.junit.rules.TestName()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext
    /**
     * [retry] is the app's own refresh path, repeated while the host waits: after a resize the
     * launcher can rebind a collection without asking the app again, so a slow emulator leaves the
     * old adapter in place until the next refresh.
     */
    private fun until(description: String, timeoutMillis: Long = 30000, retry: (() -> Unit)? = null,
        predicate: () -> Boolean) {
        val start = SystemClock.uptimeMillis()
        val end = start + timeoutMillis
        var nextRetry = start + 5000
        while (SystemClock.uptimeMillis() < end) {
            var success = false
            instrumentation.runOnMainSync { success = predicate() }
            if (success) return
            SystemClock.sleep(100)
            if (retry != null && SystemClock.uptimeMillis() > nextRetry) {
                retry()
                nextRetry += 5000
            }
        }
        captureSetup("failure")
        throw AssertionError(description)
    }
    private fun options(width: Int, height: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, width)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, height)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
    }
    @Test fun combinedResizesScrollsActualCollectionAndTaskTapOpensMatchingBoard() {
        val repository = TimerRepository.get(app)
        val job = repository.createJob("Synthetic widget board")
        val board = repository.boardSnapshot(job).board
        val column = board.columns.first { !it.completed }
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
        repeat(30) { index ->
            val id = "widget-device-card-${index.toString().padStart(2, '0')}"
            assertNull(repository.saveCard("save-$id", repository.snapshot().version,
                BoardStore.Draft(id, job, column.id, "Synthetic due task $index", dueDate = date, currency = board.currency)).conflict)
        }
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 913)
        val id = host.allocateAppWidgetId()
        val activity = instrumentation.startActivitySync(Intent(app, WidgetTestHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as WidgetTestHostActivity
        var view: AppWidgetHostView? = null
        try {
            assertTrue("CI must grant widget binding before instrumentation", manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, TimerWidget::class.java), options(132, 56)))
            assertNull(repository.saveWidgetConfiguration("widget-device-binding", repository.snapshot().version, id, job).conflict)
            instrumentation.runOnMainSync {
                host.startListening()
                view = host.createView(activity, id, manager.getAppWidgetInfo(id))
                val container = FrameLayout(activity)
                val density = activity.resources.displayMetrics.density
                container.addView(view, FrameLayout.LayoutParams((132 * density).toInt(), (56 * density).toInt()))
                activity.setContentView(container)
            }
            TimerWidget.refreshAll(app)
            until("Compact Combined must omit task list") { view!!.findViewById<View>(R.id.widget_action) != null && view.findViewById<View>(R.id.widget_tasks) == null }
            assertEquals("Native due-task source must already contain all fixture tasks", 30, repository.widgetTasks(id).items.size)
            repeat(3) { cycle ->
                instrumentation.runOnMainSync {
                    val density = activity.resources.displayMetrics.density
                    view!!.layoutParams = FrameLayout.LayoutParams((300 * density).toInt(), (340 * density).toInt())
                }
                manager.updateAppWidgetOptions(id, options(300, 340))
                TimerWidget.refreshAll(app)
                var lastCount = Int.MIN_VALUE
                until("Expanded Combined must bind all 30 tasks through RemoteViewsService, resize $cycle",
                    timeoutMillis = 60000, retry = { TimerWidget.refreshAll(app) }) {
                    val list = view!!.findViewById<ListView>(R.id.widget_tasks)
                    val count = list?.count ?: -1
                    if (count != lastCount) {
                        android.util.Log.i("ClockroveWidgetTest", "Expanded resize=$cycle count=$count attached=${list?.isAttachedToWindow} height=${list?.height} adapter=${list?.adapter?.javaClass?.simpleName}")
                        lastCount = count
                    }
                    count == 31
                }
                if (cycle < 2) {
                    instrumentation.runOnMainSync {
                        val density = activity.resources.displayMetrics.density
                        view!!.layoutParams = FrameLayout.LayoutParams((132 * density).toInt(), (56 * density).toInt())
                    }
                    manager.updateAppWidgetOptions(id, options(132, 56))
                    TimerWidget.refreshAll(app)
                    until("Compact Combined must remove the collection on resize $cycle") { view!!.findViewById<View>(R.id.widget_tasks) == null }
                }
            }
            assertNull(repository.saveCard("widget-live-edit", repository.snapshot().version,
                BoardStore.Draft("widget-device-card-00", job, column.id, "Synthetic revised due task", dueDate = date, currency = board.currency)).conflict)
            TimerWidget.refreshAll(app)
            until("A committed task edit must replace the remote adapter data without another resize") {
                val list = view!!.findViewById<ListView>(R.id.widget_tasks)
                list?.count == 31 && list.getChildAt(1)?.findViewById<android.widget.TextView>(R.id.widget_task_title)?.text == "Synthetic revised due task"
            }
            // Row zero is the timer. The last of 30 tasks is at adapter position 30.
            val lastTaskPosition = 30
            var nextScrollRequest = 0L
            until("Task collection must load and scroll to its final row") {
                val list = view!!.findViewById<ListView>(R.id.widget_tasks)
                val loaded = list != null && list.lastVisiblePosition == lastTaskPosition &&
                    list.getChildAt(list.childCount - 1)?.findViewById<android.widget.TextView>(R.id.widget_task_title)?.text == "Synthetic due task 29"
                // A RemoteViews adapter can expose its count before resize layout
                // and asynchronous reapply finish. A selection sent then can be
                // discarded. Drive the current, laid-out collection until its
                // actual final row is rendered; retain the same bounded deadline.
                val now = SystemClock.uptimeMillis()
                if (!loaded && list != null && list.count == 31 && list.height > 0 &&
                    !list.isLayoutRequested && now >= nextScrollRequest) {
                    android.util.Log.i("ClockroveWidgetTest", "Scroll final row: first=${list.firstVisiblePosition}, last=${list.lastVisiblePosition}, children=${list.childCount}, height=${list.height}")
                    list.setSelection(lastTaskPosition)
                    nextScrollRequest = now + 500
                }
                loaded
            }
            val file = File(app.getExternalFilesDir(null), "widget-combined.png")
            instrumentation.runOnMainSync {
                val bitmap = android.graphics.Bitmap.createBitmap(view!!.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            val monitor = instrumentation.addMonitor(WidgetBoardActivity::class.java.name, null, false)
            var opened: android.app.Activity? = null
            try {
                // A RemoteViews collection reconnects asynchronously: applying new
                // remote views clears the list's adapter until the service rebinds,
                // so the adapter can be null right after the rows were observed.
                // Wait for a live adapter and tap only a list that still shows the
                // final row; requesting the position again is cheap and bounded.
                var tapped = false
                val tapDeadline = SystemClock.uptimeMillis() + 30000
                while (!tapped && SystemClock.uptimeMillis() < tapDeadline) {
                    instrumentation.runOnMainSync {
                        val list = view!!.findViewById<ListView>(R.id.widget_tasks)
                        val adapter = list.adapter
                        if (adapter == null) return@runOnMainSync
                        if (list.lastVisiblePosition != lastTaskPosition) list.setSelection(lastTaskPosition)
                        val child = list.getChildAt(list.childCount - 1)
                        tapped = child != null && list.lastVisiblePosition == lastTaskPosition &&
                            child.findViewById<android.widget.TextView>(R.id.widget_task_title)?.text == "Synthetic due task 29" &&
                            list.performItemClick(child, lastTaskPosition, adapter.getItemId(lastTaskPosition))
                    }
                    if (!tapped) SystemClock.sleep(100)
                }
                assertTrue("Task tap must reach the loaded final row", tapped)
                opened = instrumentation.waitForMonitorWithTimeout(monitor, 30000)
                assertNotNull("Task PendingIntent must open actual board activity", opened)
                val boardActivity = opened as WidgetBoardActivity
                assertEquals(job, boardActivity.intent.getStringExtra("jobId"))
                assertEquals("widget-device-card-29", boardActivity.intent.getStringExtra("taskId"))
                assertTrue(boardActivity.getInitialRoute().contains(job))
                until("Task tap must focus the actual board window") { boardActivity.hasWindowFocus() }
                clickText("Synthetic widget board", false)
                clickText("Task board", false)
                clickText("0 of 30 tasks complete", false)
                clickText("To do", false)
                instrumentation.uiAutomation.waitForIdle(300, 3000)
                SystemClock.sleep(300)
                captureSetup("board")
            } finally { instrumentation.runOnMainSync { opened?.finish() }; instrumentation.removeMonitor(monitor) }
            assertNull("Task tap must never start a timer", repository.snapshot().running)
        } finally {
            repository.removeWidgetConfigurations(listOf(id))
            instrumentation.runOnMainSync { host.stopListening(); host.deleteHost(); activity.finish() }
        }
    }
    @Test fun threeProvidersAreDiscoverableAndOnlyTimerProviderRemainsCompactAtLargeSizes() {
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 914)
        val activity = instrumentation.startActivitySync(Intent(app, WidgetTestHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as WidgetTestHostActivity
        val ids = mutableListOf<Int>()
        try {
            for (provider in TimerWidget.providers) {
                val id = host.allocateAppWidgetId(); ids.add(id)
                assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, provider), options(300, 340)))
                var view: AppWidgetHostView? = null
                instrumentation.runOnMainSync { host.startListening(); view = host.createView(activity, id, manager.getAppWidgetInfo(id)); activity.setContentView(view) }
                TimerWidget.refreshAll(app)
                until("Provider must render its intended surface: ${provider.simpleName}") {
                    if (provider == TimerOnlyWidget::class.java) view!!.findViewById<View>(R.id.widget_action) != null && view.findViewById<View>(R.id.widget_tasks) == null
                    else view!!.findViewById<View>(R.id.widget_tasks) != null
                }
            }
        } finally {
            TimerRepository.get(app).removeWidgetConfigurations(ids)
            instrumentation.runOnMainSync { host.stopListening(); host.deleteHost(); activity.finish() }
        }
    }
    private fun captureSetup(kind: String = "setup") {
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            val directory = File(app.getExternalFilesDir(null), "widget-captures").apply { mkdirs() }
            File(directory, "${caseName.methodName}-$kind.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
    private fun clickText(label: String, click: Boolean = true, checked: Boolean = false) {
        var found: android.view.accessibility.AccessibilityNodeInfo? = null
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo): android.view.accessibility.AccessibilityNodeInfo? {
            // Refresh cached virtual nodes after an asynchronous Flutter data load.
            if (!node.refresh()) return null
            // Flutter may merge a ListTile's title and subtitle into one label.
            fun matches(value: CharSequence?) = value?.toString()?.lineSequence()?.any { it.trim() == label } == true
            for (index in 0 until node.childCount) node.getChild(index)?.let { visit(it)?.let { match -> return match } }
            if (node.isVisibleToUser && (!checked || node.checkedForTest) && (matches(node.text) || matches(node.contentDescription))) return node
            return null
        }
        val deadline = SystemClock.uptimeMillis() + 30000
        while (found == null && SystemClock.uptimeMillis() < deadline) {
            found = instrumentation.uiAutomation.rootInActiveWindow?.let(::visit)
            if (found == null) SystemClock.sleep(100)
        }
        if (found == null) {
            val dump = StringBuilder()
            fun describe(node: android.view.accessibility.AccessibilityNodeInfo, depth: Int) {
                if (dump.length > 200000 || depth > 50) return
                dump.append(" ".repeat(depth)).append(node.toString()).append('\n')
                for (index in 0 until node.childCount) node.getChild(index)?.let { describe(it, depth + 1) }
            }
            instrumentation.uiAutomation.rootInActiveWindow?.let { describe(it, 0) }
            File(app.getExternalFilesDir(null), "widget-accessibility.txt").writeText(dump.toString())
            captureSetup("failure")
        }
        var node = found ?: throw AssertionError("Actual widget setup did not show $label")
        if (!click) return
        while (true) {
            // Flutter's bridge acknowledges ACTION_CLICK even without a TAP
            // semantic action; acknowledgement alone does not prove a control tap.
            if (node.isClickable && node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return
            node = node.parent ?: throw AssertionError("Could not click $label")
        }
    }
    @Test fun actualFlutterConfigurationSavesBindingAndCancelKeepsIt() {
        val repository = TimerRepository.get(app)
        val job = repository.createJob("Widget setup choice")
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 915)
        val id = host.allocateAppWidgetId()
        var activity: WidgetConfigurationActivity? = null
        try {
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, TimerOnlyWidget::class.java), options(132, 56)))
            val intent = Intent(app, WidgetConfigurationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            activity = instrumentation.startActivitySync(intent) as WidgetConfigurationActivity
            clickText("Widget setup choice")
            clickText("Widget setup choice", click = false, checked = true)
            captureSetup()
            clickText("Save widget")
            until("Actual widget setup must commit and close") { activity!!.isFinishing && repository.widgetSnapshot(id).configuration.jobId == job }
            val binding = repository.widgetSnapshot(id).configuration
            activity = instrumentation.startActivitySync(intent) as WidgetConfigurationActivity
            clickText("Choose each time")
            clickText("Choose each time", click = false, checked = true)
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            until("Cancel must close widget setup") { activity.isFinishing }
            assertEquals(binding, repository.widgetSnapshot(id).configuration)
            assertNull(repository.snapshot().running)
        } finally {
            repository.removeWidgetConfigurations(listOf(id))
            instrumentation.runOnMainSync { activity?.finish(); host.deleteHost() }
        }
    }

    // A remote collection child has its own view namespace. Resolve it again
    // after every refresh because the host can replace the whole adapter.
    private fun AppWidgetHostView.timerRow(): View? {
        val list = findViewById<ListView>(R.id.widget_tasks) ?: return null
        return if (list.firstVisiblePosition == 0) list.getChildAt(0) else null
    }

    @Test fun actualTimerActionsWorkWithoutFlutterOrLocationPermission() {
        val repository = TimerRepository.get(app)
        assertNull(repository.snapshot().running)
        assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED, app.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION))
        assertEquals(android.content.pm.PackageManager.PERMISSION_DENIED, app.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION))
        val job = repository.createJob("Synthetic native timer")
        val taskJob = repository.createJob("Synthetic task scope")
        val manager = AppWidgetManager.getInstance(app)
        val host = AppWidgetHost(app, 916)
        val id = host.allocateAppWidgetId()
        val taskWidgetId = host.allocateAppWidgetId()
        val secondWidgetId = host.allocateAppWidgetId()
        val activity = instrumentation.startActivitySync(Intent(app, WidgetTestHostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as WidgetTestHostActivity
        val picker = instrumentation.addMonitor(WidgetPickerActivity::class.java.name, null, false)
        val start = instrumentation.addMonitor(WidgetStartActivity::class.java.name, null, false)
        var view: AppWidgetHostView? = null
        var taskView: AppWidgetHostView? = null
        var secondView: AppWidgetHostView? = null
        try {
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, TimerOnlyWidget::class.java), options(132, 56)))
            assertNull(repository.saveWidgetConfiguration("native-timer-binding", repository.snapshot().version, id, job).conflict)
            assertTrue(manager.bindAppWidgetIdIfAllowed(taskWidgetId, ComponentName(app, TimerWidget::class.java), options(300, 340)))
            assertNull(repository.saveWidgetConfiguration("native-task-scope-binding", repository.snapshot().version, taskWidgetId, taskJob).conflict)
            assertTrue(manager.bindAppWidgetIdIfAllowed(secondWidgetId, ComponentName(app, TimerOnlyWidget::class.java), options(132, 56)))
            assertNull(repository.saveWidgetConfiguration("native-timer-second-binding", repository.snapshot().version, secondWidgetId, job).conflict)
            // Publish the final configuration version before creating host views;
            // a cached earlier binding must not be the action this test clicks.
            TimerWidget.refreshAll(app)
            instrumentation.runOnMainSync {
                host.startListening()
                view = host.createView(activity, id, manager.getAppWidgetInfo(id))
                val container = FrameLayout(activity)
                val density = activity.resources.displayMetrics.density
                container.addView(view, FrameLayout.LayoutParams((132 * density).toInt(), (56 * density).toInt()))
                taskView = host.createView(activity, taskWidgetId, manager.getAppWidgetInfo(taskWidgetId))
                container.addView(taskView, FrameLayout.LayoutParams((300 * density).toInt(), (340 * density).toInt()).apply { topMargin = (72 * density).toInt() })
                secondView = host.createView(activity, secondWidgetId, manager.getAppWidgetInfo(secondWidgetId))
                container.addView(secondView, FrameLayout.LayoutParams((132 * density).toInt(), (56 * density).toInt()).apply { topMargin = (420 * density).toInt() })
                activity.setContentView(container)
            }
            repeat(3) { TimerWidget.refreshAll(app) }
            until("Configured clock-in control must be rendered") {
                view!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic native timer"
            }
            instrumentation.runOnMainSync { assertTrue(view!!.findViewById<View>(R.id.widget_action).performClick()) }
            val started = instrumentation.waitForMonitorWithTimeout(start, 30000)
            assertTrue("PendingIntent must launch the native start activity", started is WidgetStartActivity)
            until("Actual widget PendingIntent must start its configured native job") { repository.snapshot().running?.jobId == job }
            assertNull(picker.waitForActivityWithTimeout(100))
            instrumentation.runOnMainSync {
                val resumed = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                assertTrue("Native widget action must not open a Flutter screen", resumed.none { it is io.github.centerionware.clockrove.MainActivity })
            }
            until("Combined must distinguish its task filter from another running job") {
                taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic native timer" &&
                    taskView.findViewById<android.widget.TextView>(R.id.widget_tasks_title)?.text == "Due soon · Synthetic task scope"
            }
            // The job name is the settings entry point on every surface.
            instrumentation.runOnMainSync {
                assertTrue("The Combined job name must open the widget settings",
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_job)?.hasOnClickListeners() == true)
            }
            until("Every widget must refresh when one single widget clocks in") {
                view!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop) &&
                    secondView!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop)
            }
            // Force a real collection-content change while the timer is running.
            // Both the empty state and a single task have two rows including
            // the timer. Wait for the actual replacement title before tapping.
            val taskBoard = repository.boardSnapshot(taskJob).board
            val taskColumn = taskBoard.columns.first { !it.completed }
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
            assertNull(repository.saveCard("widget-running-collection-change", repository.snapshot().version,
                BoardStore.Draft("widget-running-collection-change", taskJob, taskColumn.id, "Synthetic running header task",
                    dueDate = today, currency = taskBoard.currency)).conflict)
            TimerWidget.refreshAll(app)
            until("Combined timer header must survive a task collection reload") {
                val list = taskView!!.findViewById<ListView>(R.id.widget_tasks)
                taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic native timer" &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_elapsed)?.visibility == View.VISIBLE &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop) &&
                    list?.count == 2 &&
                    list.getChildAt(1)?.findViewById<android.widget.TextView>(R.id.widget_task_title)?.text ==
                        "Synthetic running header task"
            }
            instrumentation.runOnMainSync {
                assertTrue("Repeated updates must keep a tappable collection-owned timer row",
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.hasOnClickListeners() == true)
                val bitmap = android.graphics.Bitmap.createBitmap(view!!.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bitmap))
                File(app.getExternalFilesDir(null), "widget-timer-running.png").outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
            SystemClock.sleep(10)
            instrumentation.runOnMainSync { assertTrue(taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.performClick() == true) }
            until("Combined clock-out must stop work without Flutter or GPS") { repository.snapshot().running == null }
            until("Combined clock-out must refresh every widget") {
                taskView!!.timerRow()?.findViewById<View>(R.id.widget_elapsed)?.visibility == View.GONE &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic task scope" &&
                    taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic task scope" &&
                    view!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic native timer" &&
                    secondView!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic native timer"
            }
            // The combined widget defaults to a different job from the one
            // stopped on Timer. Verify the title, action and clock without
            // injecting a test-side refresh after the stop.
            val restart = instrumentation.addMonitor(WidgetStartActivity::class.java.name, null, false)
            instrumentation.runOnMainSync { assertTrue(view!!.findViewById<View>(R.id.widget_action).performClick()) }
            assertTrue(instrumentation.waitForMonitorWithTimeout(restart, 30000) is WidgetStartActivity)
            until("Combined must follow the other widget's active job") {
                taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic native timer" &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_elapsed)?.visibility == View.VISIBLE &&
                    view!!.findViewById<View>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop)
            }
            instrumentation.runOnMainSync { assertTrue(view!!.findViewById<View>(R.id.widget_action).performClick()) }
            until("Stopping on Timer must restore Combined's different default job") {
                repository.snapshot().running == null &&
                    taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic task scope" &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_elapsed)?.visibility == View.GONE &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic task scope"
            }
            // waitForMonitorWithTimeout removes its monitor after the first hit,
            // so the second launch needs a fresh monitor.
            val combinedStartMonitor = instrumentation.addMonitor(WidgetStartActivity::class.java.name, null, false)
            instrumentation.runOnMainSync { assertTrue(taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.performClick() == true) }
            val combinedStart = instrumentation.waitForMonitorWithTimeout(combinedStartMonitor, 30000)
            assertTrue("Combined clock-in must launch the native start activity", combinedStart is WidgetStartActivity)
            until("Combined clock-in must refresh every widget") {
                taskView!!.timerRow()?.findViewById<View>(R.id.widget_elapsed)?.visibility == View.VISIBLE &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop) &&
                    taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic task scope" &&
                    view!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop) &&
                    secondView!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == app.getString(R.string.widget_stop)
            }
            instrumentation.runOnMainSync { assertTrue(secondView!!.findViewById<View>(R.id.widget_action).performClick()) }
            until("Single-widget clock-out must refresh every widget") {
                repository.snapshot().running == null &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_elapsed)?.visibility == View.GONE &&
                    taskView!!.timerRow()?.findViewById<View>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic task scope" &&
                    taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == "Synthetic task scope" &&
                    view!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic native timer" &&
                    secondView!!.findViewById<android.widget.ImageButton>(R.id.widget_action)?.contentDescription == "Clock in to Synthetic native timer"
            }
            val timerEntries = repository.sessionHistory(job).page.entries
            assertEquals(2, timerEntries.size)
            val entries = timerEntries + repository.sessionHistory(taskJob).page.entries.single()
            entries.forEach { entry ->
                assertEquals("WIDGET", entry.origin)
                assertTrue((entry.end ?: entry.start) > entry.start)
                assertTrue(repository.locationPoints(entry.id).isEmpty())
            }
            assertNull(picker.waitForActivityWithTimeout(100))
            repeat(2) { cycle ->
                val timerName = "Synthetic native timer $cycle"
                val taskName = "Synthetic task scope $cycle"
                val timerSettings = repository.jobDetail(job).job.settings
                val taskSettings = repository.jobDetail(taskJob).job.settings
                assertNull(repository.saveJobSettings("widget-rename-timer-$cycle", repository.snapshot().version,
                    timerSettings.copy(name = timerName)).conflict)
                assertNull(repository.saveJobSettings("widget-rename-task-$cycle", repository.snapshot().version,
                    taskSettings.copy(name = taskName)).conflict)
                TimerWidget.refreshAll(app)
                until("Renaming jobs must refresh every widget label, cycle $cycle") {
                    view!!.findViewById<android.widget.TextView>(R.id.widget_job)?.text == timerName &&
                        secondView!!.findViewById<android.widget.TextView>(R.id.widget_job)?.text == timerName &&
                        taskView!!.timerRow()?.findViewById<android.widget.TextView>(R.id.widget_job)?.text == taskName &&
                        taskView.findViewById<android.widget.TextView>(R.id.widget_tasks_title)?.text == "Due soon · $taskName"
                }
            }
        } finally {
            val current = repository.snapshot()
            if (current.running != null) repository.executeFromSurface("native-widget-test-cleanup-$job", current.version, TimerRepository.Action.STOP, null, TimerRepository.Origin.MANUAL)
            repository.removeWidgetConfigurations(listOf(id, taskWidgetId, secondWidgetId))
            instrumentation.runOnMainSync { host.stopListening(); host.deleteHost(); activity.finish() }
            instrumentation.removeMonitor(picker); instrumentation.removeMonitor(start)
        }
    }

}
