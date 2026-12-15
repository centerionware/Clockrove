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
    override fun onCreate(savedInstanceState: Bundle?) { setResult(Activity.RESULT_CANCELED); super.onCreate(savedInstanceState) }
    override fun getInitialRoute() = "/widget-configuration"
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

/** The shared collection template dispatches only known actions to fixed destinations. */
class WidgetStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val collection = intent.action == COLLECTION_TEMPLATE
        val action = if (collection) intent.getStringExtra(COLLECTION_ACTION) else CombinedCollectionAction.START.name
        when (action) {
            CombinedCollectionAction.CONFIGURE.name -> {
                startActivity(Intent(this, WidgetConfigurationActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
            CombinedCollectionAction.OPEN_BOARD.name -> {
                startActivity(Intent(this, WidgetBoardActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra("jobId", intent.getStringExtra("jobId"))
                    .putExtra("taskId", intent.getStringExtra("taskId")))
                finish()
            }
            CombinedCollectionAction.START.name, CombinedCollectionAction.STOP.name ->
                worker.execute { applyTimerAction(id, action == CombinedCollectionAction.STOP.name, collection) }
            else -> finish()
        }
    }

    private fun applyTimerAction(id: Int, stop: Boolean, collection: Boolean) {
        var choose = false
        var startLocation = false
        try {
            if (TimerWidget.owned(this, id)) {
                val repository = TimerRepository.get(this)
                val binding = repository.widgetSnapshot(id)
                val before = binding.state
                val running = before.running
                val job = binding.defaultJob
                val token = binding.configuration.token
                // Never toggle on delivery. A repeated Start cannot stop a session,
                // and an old Stop cannot close a different session after a switch.
                if (stop) {
                    if (running != null && running.id == intent.getStringExtra("sessionId")) {
                        repository.executeFromSurface("widget-stop-$id-${before.version}", before.version,
                            TimerRepository.Action.STOP, null, TimerRepository.Origin.WIDGET)
                    }
                } else if (running == null && (!collection || token == intent.getStringExtra("bindingToken"))) {
                    if (job == null || token == null) {
                        choose = true
                    } else {
                        val outcome = repository.startConfiguredWidget(id, before.version, token, job.id)
                        startLocation = outcome.conflict == null && repository.snapshot().running?.jobId == job.id
                    }
                }
            } else if (!collection) {
                choose = true
            }
        } catch (_: Exception) {
            // Republish committed state even if storage was unavailable.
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
    companion object { private val worker = Executors.newSingleThreadExecutor() }
}
