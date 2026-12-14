package io.github.centerionware.clockrove.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext
import io.github.centerionware.clockrove.tracking.TimerRepository
import java.util.concurrent.Executors

/** Existing provider remains the combined widget so installed widgets survive upgrades. */
open class TimerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = update(context)
    private fun update(context: Context) {
        val pending = goAsync()
        worker.execute { try { refreshAll(context) } finally { pending.finish() } }
    }
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        // Launcher IDs are device-local. Restored widgets safely return to picker
        // instead of applying a stale binding or ever starting work on restore.
        val pending = goAsync()
        worker.execute { try { TimerRepository.get(context).removeWidgetConfigurations(oldIds.filter { it !in newIds }.distinct()); refreshAll(context) } catch (_: Exception) { refreshAll(context) } finally { pending.finish() } }
    }
    override fun onDeleted(context: Context, ids: IntArray) {
        val pending = goAsync()
        worker.execute { try { TimerRepository.get(context).removeWidgetConfigurations(ids.toList()); refreshAll(context) } catch (_: Exception) { refreshAll(context) } finally { pending.finish() } }
    }
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_DATE_CHANGED)) { update(context); return }
        if (intent.action != STOP) { super.onReceive(context, intent); return }
        val pending = goAsync()
        worker.execute {
            try {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                val version = intent.getLongExtra("version", -1)
                if (owned(context, id) && version >= 0) TimerRepository.get(context).executeFromSurface(
                    "widget-stop-$id-$version", version, TimerRepository.Action.STOP, null, TimerRepository.Origin.WIDGET)
            } finally {
                // A collection host can still be applying its previous adapter when
                // the stop arrives. Publish immediately and again as the host
                // settles; the broadcast is not held open for the later attempts.
                // Each publish reads committed state, so a late attempt can only
                // converge on the truth, never replay this idle view.
                try { refreshSettled(context.applicationContext) } finally { pending.finish() }
            }
        }
    }
    companion object {
        private const val STOP = "io.github.centerionware.clockrove.WIDGET_STOP"
        private val worker = Executors.newSingleThreadScheduledExecutor()
        internal val providers = listOf(TimerWidget::class.java, TimerOnlyWidget::class.java, TaskListWidget::class.java)
        internal fun owned(context: Context, id: Int): Boolean = id > 0 && providers.any {
            id in AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it))
        }
        internal fun refreshAfterOpen(context: Context) {
            val app = context.applicationContext
            worker.execute { refreshAll(app) }
        }

        /**
         * Publishes committed timer or language state now, then again while the host
         * settles. Launchers drop an apply that lands while they are rebinding a
         * collection or restoring a host after unlock, which leaves the Combined
         * widget on its previous timer row or copy long after the change; the later
         * attempts are what recover it. Every attempt stays on the widget worker:
         * callers run on the platform main thread, and a collection reload must not
         * stall an in-progress form.
         */
        internal fun refreshSettled(context: Context) {
            val app = context.applicationContext
            worker.execute { publish(app) }
            for (delay in SETTLE_DELAYS) worker.schedule({ publish(app) }, delay, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        private fun publish(app: Context) { try { refreshAll(app) } catch (_: Exception) { } }
        private val SETTLE_DELAYS = listOf(750L, 3000L, 10000L)

        private fun notifyTasks(manager: AppWidgetManager, id: Int) {
            // Compact layouts have no collection view; a missing view is not a
            // refresh failure and must not trigger the unavailable fallback.
            @Suppress("DEPRECATION")
            runCatching { manager.notifyAppWidgetViewDataChanged(id, R.id.widget_tasks) }
        }

        @Synchronized
        fun refreshAll(context: Context) {
            val strings = localizedContext(context)
            val manager = AppWidgetManager.getInstance(context)
            val repository = TimerRepository.get(context)
            providers.forEach { provider -> manager.getAppWidgetIds(ComponentName(context, provider)).forEach { id ->
                try {
                val bound = repository.widgetSnapshot(id)
                val options = manager.getAppWidgetOptions(id)
                val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
                val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 56)
                val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
                val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minHeight)
                val portrait = viewsForSize(context, bound, id, provider, minWidth, maxHeight)
                val landscape = viewsForSize(context, bound, id, provider, maxWidth, minHeight)
                val views = RemoteViews(landscape, portrait)
                // A launcher can rebind the collection while the layout is applied,
                // so reload rows on both sides. A stale widget report also has to
                // distinguish "never published" from "the launcher dropped the
                // apply"; this line settles that from logcat.
                android.util.Log.i("ClockroveWidget", "publish id=$id provider=${provider.simpleName} running=${bound.state.running != null} version=${bound.state.version} layout=${views.layoutId}")
                notifyTasks(manager, id)
                manager.updateAppWidget(id, views)
                notifyTasks(manager, id)
                } catch (_: Exception) {
                    // A failed refresh must not crash an already committed timer/settings command.
                    val unavailable = RemoteViews(context.packageName, R.layout.timer_widget).apply {
                        setTextViewText(R.id.widget_job, strings.getString(R.string.widget_unavailable))
                        setViewVisibility(R.id.widget_elapsed, View.GONE)
                        setViewVisibility(R.id.widget_departure, View.GONE)
                        setImageViewResource(R.id.widget_action, R.drawable.ic_widget_open)
                        setContentDescription(R.id.widget_action, strings.getString(R.string.widget_open))
                        setOnClickPendingIntent(R.id.widget_action, PendingIntent.getActivity(context, id,
                            Intent(context, WidgetPickerActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    }
                    try { manager.updateAppWidget(id, unavailable) } catch (_: RuntimeException) { /* Host removed this widget. */ }
                }
            } }
        }
        internal fun viewsForSize(context: Context, bound: TimerRepository.WidgetSnapshot, id: Int, provider: Class<out TimerWidget>, width: Int, height: Int): RemoteViews {
                val strings = localizedContext(context)
                val tasks = provider == TaskListWidget::class.java || (provider == TimerWidget::class.java && hasTaskRoom(width, height, context.resources.configuration.fontScale))
                val views = if (!tasks) viewsFor(context, bound.state, id, bound) else RemoteViews(context.packageName, timerLayout(bound.state, bound, true)).apply {
                    // Bind the timer row directly. A nested timer RemoteViews could
                    // keep an old running state after one host reapply.
                    bindTimer(this, context, bound.state, id, bound)
                    setViewVisibility(R.id.widget_timer_container, if (provider == TaskListWidget::class.java) View.GONE else View.VISIBLE)
                    val defaultJob = bound.defaultJob
                    val taskTitle = when {
                        defaultJob != null -> strings.getString(R.string.widget_due_job, defaultJob.name)
                        bound.missingDefault -> strings.getString(R.string.widget_configure_unavailable)
                        else -> strings.getString(R.string.widget_due_all)
                    }
                    setTextViewText(R.id.widget_tasks_title, taskTitle)
                    setContentDescription(R.id.widget_tasks_title, strings.getString(R.string.widget_change_settings, taskTitle))
                    setOnClickPendingIntent(R.id.widget_tasks_title, configureIntent(context, id))
                    val emptyMessage = if (bound.missingDefault) R.string.widget_choose_active_job
                        else R.string.widget_no_due_tasks
                    setTextViewText(R.id.widget_tasks_empty, strings.getString(emptyMessage))
                    val adapter = Intent(context, WidgetTasksService::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .setData(taskAdapterUri(
                            bound, id,
                            io.github.centerionware.clockrove.tracking.WidgetTasksStore.localDate(System.currentTimeMillis(), java.util.TimeZone.getDefault().id),
                        ))
                    @Suppress("DEPRECATION")
                    setRemoteAdapter(R.id.widget_tasks, adapter)
                    setEmptyView(R.id.widget_tasks, R.id.widget_tasks_empty)
                    val template = Intent(context, WidgetBoardActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .setData(Uri.parse("clockrove://widget/$id/board"))
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    setPendingIntentTemplate(R.id.widget_tasks, PendingIntent.getActivity(context, id, template, flags))
                }
                return views
        }
        // AbsListView.setRemoteViewsAdapter ignores a repeated intent that
        // filterEquals() the connected one, and every change to this URI tears the
        // collection down and reconnects RemoteViewsService instead. So the identity
        // carries only what really rebinds it: the widget, its saved binding token,
        // and the local day. The committed state version and the app language used to
        // be part of it, which rebuilt the collection on every clock action and
        // language change; rows still refresh through notifyAppWidgetViewDataChanged
        // (the factory re-reads committed rows and re-localizes in getViewAt).
        internal fun taskAdapterUri(bound: TimerRepository.WidgetSnapshot, id: Int, day: String): Uri = Uri.Builder()
            .scheme("clockrove").authority("widget").appendPath(id.toString()).appendPath("tasks")
            .appendPath(bound.configuration.token ?: "picker").appendPath(day).build()
        internal fun hasTaskRoom(width: Int, height: Int, fontScale: Float): Boolean = width >= 180 && height >= 64 + (120 * fontScale.coerceAtLeast(1f)).toInt()
        internal fun configureIntent(context: Context, id: Int): PendingIntent = PendingIntent.getActivity(context, id,
            Intent(context, WidgetConfigurationActivity::class.java).setData(Uri.parse("clockrove://widget/$id/configure"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        internal fun viewsFor(context: Context, snapshot: TimerRepository.Snapshot, id: Int, bound: TimerRepository.WidgetSnapshot? = null): RemoteViews =
            RemoteViews(context.packageName, timerLayout(snapshot, bound, false)).also {
                bindTimer(it, context, snapshot, id, bound)
            }
        /**
         * Every surface rotates its layout id on a timer state change, so the host
         * inflates a fresh hierarchy and cannot keep the previous timer row.
         *
         * The expanded (Combined/Tasks) surface needs this as much as the compact
         * one. With one shared id the host re-applied the header in place, and a
         * device report showed the running row for a split second before the pre-tap
         * idle row came back and stayed through every settled republish. A fresh
         * inflation is the only apply such a host honours.
         *
         * Rotating the id alone no longer rebuilds the collection: the task list id
         * and [taskAdapterUri] stay stable, so the inflated list asks the same
         * RemoteViewsService source again instead of tearing it down on each clock
         * action or language change.
         */
        private fun timerLayout(state: TimerRepository.Snapshot, bound: TimerRepository.WidgetSnapshot?, expanded: Boolean): Int = when {
            state.running == null -> if (expanded) R.layout.tasks_widget else R.layout.timer_widget
            bound?.departure != null -> if (expanded) R.layout.combined_departing else R.layout.timer_departing
            else -> if (expanded) R.layout.combined_running else R.layout.timer_running
        }

        private fun bindTimer(views: RemoteViews, context: Context, snapshot: TimerRepository.Snapshot, id: Int, bound: TimerRepository.WidgetSnapshot?) {
            val strings = localizedContext(context)
            val running = snapshot.running
            val defaultJob = bound?.defaultJob
            val emptyJob = if (bound?.missingDefault == true) R.string.widget_choose_unavailable
                else R.string.widget_idle
            views.setTextViewText(R.id.widget_job, running?.jobName ?: defaultJob?.name ?: strings.getString(emptyJob))
            val showElapsed = running != null && bound?.departure == null && context.resources.configuration.fontScale <= 1.3f
            views.setViewVisibility(R.id.widget_elapsed, if (showElapsed) View.VISIBLE else View.GONE)
            if (running != null) {
                val elapsed = (System.currentTimeMillis() - running.startUtcMillis).coerceAtLeast(0)
                views.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime() - elapsed, null, showElapsed)
            } else {
                views.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime(), null, false)
            }
            // A pending departure is part of the running state: show the same provisional
            // grace boundary the app does, so a widget never looks like a settled session.
            val departure = bound?.departure?.takeIf { running != null }
            val departureText = departure?.let {
                strings.getString(R.string.widget_departure_pending,
                    android.text.format.DateFormat.getTimeFormat(strings).format(java.util.Date(it.deadlineUtcMillis)))
            }
            views.setViewVisibility(R.id.widget_departure, if (departureText == null) View.GONE else View.VISIBLE)
            if (departureText != null) {
                views.setTextViewText(R.id.widget_departure, departureText)
                views.setContentDescription(R.id.widget_departure, departureText)
            }
            val actionDescription = when {
                running != null -> strings.getString(R.string.widget_stop)
                defaultJob != null -> strings.getString(R.string.widget_clock_in_job, defaultJob.name)
                else -> strings.getString(R.string.widget_open)
            }
            views.setContentDescription(R.id.widget_action, actionDescription)
            views.setImageViewResource(R.id.widget_action, if (running != null) R.drawable.ic_widget_stop else if (bound?.defaultJob != null) R.drawable.ic_widget_start else R.drawable.ic_widget_open)
            val tap = if (running == null) {
                val intent = Intent(context, WidgetStartActivity::class.java).setData(Uri.parse("clockrove://widget/$id/start/${snapshot.version}/${bound?.configuration?.token}"))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("version", snapshot.version)
                    .putExtra("token", bound?.configuration?.token).putExtra("jobId", bound?.defaultJob?.id)
                PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            } else PendingIntent.getBroadcast(context, id, Intent(context, TimerWidget::class.java).setAction(STOP)
                .setData(Uri.parse("clockrove://widget/$id/stop/${snapshot.version}"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("version", snapshot.version), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_action, tap)
            // The timer's title also provides configuration on launchers without a
            // reconfigure menu.
            views.setOnClickPendingIntent(R.id.widget_job, configureIntent(context, id))
        }
    }
}
class TimerOnlyWidget : TimerWidget()
class TaskListWidget : TimerWidget()
