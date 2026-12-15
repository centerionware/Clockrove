package io.github.centerionware.clockrove.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import io.github.centerionware.clockrove.MainActivity
import io.github.centerionware.clockrove.tracking.TimerRepository
import java.util.concurrent.Executors

/** Separate activities preserve pending forms in an already-open main Flutter engine. */
class WidgetBoardActivity : MainActivity() {
    override fun getInitialRoute(): String {
        val action = intent.getStringExtra(COLLECTION_ACTION)
        if (action != null && action != CombinedCollectionAction.OPEN_BOARD.name) return "/widget-unavailable"
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val job = intent.getStringExtra("jobId")
        val active = try { if (TimerWidget.owned(this, id)) TimerRepository.get(this).snapshot().jobs.firstOrNull { it.id == job } else null }
            catch (_: Exception) { null }
        return if (active == null) "/widget-unavailable" else android.net.Uri.Builder().path("/widget-board")
            .appendQueryParameter("job", active.id).appendQueryParameter("name", active.name).build().toString()
    }
}
class WidgetPickerActivity : MainActivity() { override fun getInitialRoute() = "/" }
class WidgetConfigurationActivity : MainActivity() {
    private var channel: MethodChannel? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        // Tapping the job name in the root Combined layout does not create the
        // launcher's add-widget flow. Existing-widget settings still must save.
        val openedFromCombined = intent.getStringExtra(COLLECTION_ACTION) == CombinedCollectionAction.CONFIGURE.name
        setResult(if (openedFromCombined) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)))
        super.onCreate(savedInstanceState)
    }
    override fun getInitialRoute(): String {
        val action = intent.getStringExtra(COLLECTION_ACTION)
        return if (action == null || action == CombinedCollectionAction.CONFIGURE.name) "/widget-configuration"
        else "/widget-unavailable"
    }
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "clockrove/widget/v1",
            io.flutter.plugin.common.StandardMethodCodec.INSTANCE, flutterEngine.dartExecutor.binaryMessenger.makeBackgroundTaskQueue()).also { api ->
            api.setMethodCallHandler { call, result ->
                try {
                    val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                    require(widgetId > 0)
                    val owned = TimerWidget.owned(this, widgetId)
                    val repository = TimerRepository.get(this)
                    when (call.method) {
                        "configuration" -> {
                            require(owned)
                            val snapshot = repository.widgetSnapshot(widgetId)
                            val taskOnly = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)?.provider?.className == TaskListWidget::class.java.name
                            result.success(mapOf("widgetId" to widgetId, "jobId" to snapshot.configuration.jobId,
                                "missing" to snapshot.missingDefault, "taskOnly" to taskOnly))
                        }
                        "save" -> {
                            val args = call.arguments as Map<*, *>
                            val id = args["id"] as String
                            val rawVersion = args["version"]; require(rawVersion is Int || rawVersion is Long)
                            val version = (rawVersion as Number).toLong(); require(version >= 0)
                            val job = args["jobId"]; require(job == null || job is String)
                            val outcome = repository.saveWidgetConfiguration(id, version, widgetId, job, available = owned)
                            TimerWidget.refreshSettled(this)
                            result.success(mapOf("version" to outcome.version, "conflict" to outcome.conflict))
                        }
                        "finish" -> runOnUiThread {
                            // A removed widget has no launcher configuration to
                            // finish; close cleanly without reporting it added.
                            setResult(if (owned) Activity.RESULT_OK else Activity.RESULT_CANCELED,
                                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                            result.success(null)
                            finish()
                        }
                        else -> result.notImplemented()
                    }
                } catch (_: IllegalArgumentException) { result.error("INVALID_WIDGET", "This widget is unavailable. Add it again from your launcher.", null) }
                catch (_: Exception) { result.error("STORAGE_UNAVAILABLE", "Widget settings are unavailable. Retry the same operation.", null) }
            }
        }
    }
    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) { channel?.setMethodCallHandler(null); channel = null; super.cleanUpFlutterEngine(flutterEngine) }
}

/**
 * Clock-in executes natively, even with no Flutter engine and no GPS permission.
 *
 * The tap carries no trusted version: a launcher can keep an older published
 * RemoteViews, and a stale version used to make start fail and fall back to the
 * main screen. The activity reads the current binding and the committed version
 * itself. The job picker opens only when the widget has no usable default job;
 * a conflict (already running, stale race) just republishes the truth.
 */
class WidgetStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        worker.execute {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            var choose = false
            var startLocation = false
            try {
                if (!TimerWidget.owned(this, id)) {
                    choose = true
                } else {
                    val repository = TimerRepository.get(this)
                    val collectionToggle = intent.getStringExtra(COLLECTION_ACTION) ==
                        CombinedCollectionAction.TOGGLE_TIMER.name
                    val before = repository.snapshot()
                    if (collectionToggle && before.running != null) {
                        repository.stopFromWidget(id)
                    } else {
                        val binding = repository.widgetSnapshot(id)
                        val job = binding.defaultJob
                        val token = binding.configuration.token
                        if (job == null || token == null) {
                            choose = true
                        } else {
                            val outcome = repository.startConfiguredWidget(id, before.version, token, job.id)
                            startLocation = outcome.conflict == null && before.running == null &&
                                repository.snapshot().running?.jobId == job.id
                        }
                    }
                }
            } catch (_: Exception) {
                // Leave the timer untouched; the refresh below shows committed state.
            }
            TimerWidget.refreshSettled(this)
            runOnUiThread {
                if (choose) startActivity(Intent(this, WidgetPickerActivity::class.java))
                else if (startLocation) {
                    io.github.centerionware.clockrove.location.WorkLocationService.startForManualTimer(this)
                }
                finish()
            }
        }
    }
    companion object { private val worker = Executors.newSingleThreadExecutor() }
}
