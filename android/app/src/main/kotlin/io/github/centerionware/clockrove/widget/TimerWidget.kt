package io.github.centerionware.clockrove.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext
import io.github.centerionware.clockrove.tracking.TimerRepository
import io.github.centerionware.clockrove.tracking.WidgetTasksStore
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Combined widget: the running timer row plus the due-task list.
 *
 * The provider name is kept so widgets installed before this rewrite keep their
 * launcher id. [TimerOnlyWidget] and [TaskListWidget] share the same receiver but
 * publish their own surface.
 *
 * Every tap is version-free. A launcher can keep an older published RemoteViews
 * after a clock action, and a version baked into that copy made start fail (the
 * app then opened the main screen) and stop do nothing. The widget id alone
 * identifies the binding; the native repository reads the committed version
 * under its own lock and rejects stale work.
 */
open class TimerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context)

    private fun update(context: Context) {
        val pending = goAsync()
        worker.execute { try { refreshAll(context) } finally { pending.finish() } }
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        // Launcher IDs are device-local. Restored widgets safely return to the
        // picker instead of applying a stale binding or ever starting work.
        val pending = goAsync()
        worker.execute {
            try { TimerRepository.get(context).removeWidgetConfigurations(oldIds.filter { it !in newIds }.distinct()) }
            catch (_: Exception) { /* Keep the old binding rather than crash a restore. */ }
            finally { try { refreshAll(context) } finally { pending.finish() } }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val pending = goAsync()
        worker.execute {
            try { TimerRepository.get(context).removeWidgetConfigurations(ids.toList()) }
            catch (_: Exception) { /* The launcher is already removing the views. */ }
            finally { try { refreshAll(context) } finally { pending.finish() } }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED) {
            update(context)
            return
        }
        if (action != STOP) {
            super.onReceive(context, intent)
            return
        }
        val pending = goAsync()
        worker.execute {
            try {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                // The tap may come from an older publish. The widget id is the
                // only trusted part; stop whatever is running now.
                if (owned(context, id)) TimerRepository.get(context).stopFromWidget(id)
            } catch (_: Exception) {
                // A storage failure leaves the timer untouched. Republish truth below.
            } finally {
                try { refreshSettled(context.applicationContext) } finally { pending.finish() }
            }
        }
    }

    companion object {
        private const val STOP = "io.github.centerionware.clockrove.WIDGET_STOP"
        private val worker = Executors.newSingleThreadScheduledExecutor()
        internal val providers = listOf(TimerWidget::class.java, TimerOnlyWidget::class.java, TaskListWidget::class.java)
        private val SETTLE_DELAYS = listOf(750L, 3000L, 10_000L)

        internal fun owned(context: Context, id: Int): Boolean = id > 0 && providers.any {
            id in AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it))
        }

        internal fun refreshAfterOpen(context: Context) {
            val app = context.applicationContext
            worker.execute { publish(app) }
        }

        /**
         * Publishes committed timer and language state now, then again while the
         * host settles. Launchers drop an apply that lands while they rebind a
         * collection, so the later attempts recover a widget that kept the
         * previous row. Every attempt reads committed state and stays off the
         * main thread.
         */
        internal fun refreshSettled(context: Context) {
            val app = context.applicationContext
            worker.execute { publish(app) }
            for (delay in SETTLE_DELAYS) worker.schedule({ publish(app) }, delay, TimeUnit.MILLISECONDS)
        }

        private fun publish(app: Context) { try { refreshAll(app) } catch (_: Exception) { } }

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
            providers.forEach { provider ->
                manager.getAppWidgetIds(ComponentName(context, provider)).forEach { id ->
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
                        val expandedCombined = provider == TimerWidget::class.java &&
                            (hasTaskRoom(minWidth, maxHeight, context.resources.configuration.fontScale) ||
                                hasTaskRoom(maxWidth, minHeight, context.resources.configuration.fontScale))
                        // A launcher can rebind the collection while the layout is
                        // applied, so reload rows on both sides of the update.
                        notifyTasks(manager, id)
                        manager.updateAppWidget(id, views)
                        notifyTasks(manager, id)
                        if (expandedCombined) {
                            // A collection host can finish an older full apply when
                            // its adapter reconnects. Reassert only the timer header
                            // after the collection notification. Partial updates merge
                            // these actions into the host's current layout (all three
                            // Combined layouts share these ids) without touching the
                            // adapter or replacing the task rows.
                            manager.partiallyUpdateAppWidget(id, combinedTimerHeader(context, bound, id))
                        }
                    } catch (_: Exception) {
                        // A failed refresh must not crash an already committed command.
                        try { manager.updateAppWidget(id, unavailableViews(context, strings, id)) }
                        catch (_: RuntimeException) { /* Host removed this widget. */ }
                    }
                }
            }
        }

        private fun unavailableViews(context: Context, strings: Context, id: Int): RemoteViews =
            RemoteViews(context.packageName, R.layout.timer_widget).apply {
                setTextViewText(R.id.widget_job, strings.getString(R.string.widget_unavailable))
                setViewVisibility(R.id.widget_elapsed, View.GONE)
                setViewVisibility(R.id.widget_departure, View.GONE)
                setImageViewResource(R.id.widget_action, R.drawable.ic_widget_open)
                setContentDescription(R.id.widget_action, strings.getString(R.string.widget_open))
                setOnClickPendingIntent(R.id.widget_action, PendingIntent.getActivity(context, id,
                    Intent(context, WidgetPickerActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }

        /**
         * Picks the published surface.
         *
         * A surface with task room gets the Combined layout (or the task-only
         * layout). A small surface stays on the compact timer row, whose layout id
         * rotates per state so a recycled chronometer row is never kept.
         */
        internal fun viewsForSize(context: Context, bound: TimerRepository.WidgetSnapshot, id: Int,
            provider: Class<out TimerWidget>, width: Int, height: Int): RemoteViews {
            val withTasks = provider == TaskListWidget::class.java ||
                (provider == TimerWidget::class.java && hasTaskRoom(width, height, context.resources.configuration.fontScale))
            if (!withTasks) return viewsFor(context, bound.state, id, bound)
            val views = RemoteViews(context.packageName, taskLayout(provider, bound))
            bindTimerRow(views, context, bound, id)
            if (provider == TaskListWidget::class.java) views.setViewVisibility(R.id.widget_timer_container, View.GONE)
            bindTaskList(views, context, bound, id)
            return views
        }

        internal fun viewsFor(context: Context, snapshot: TimerRepository.Snapshot, id: Int,
            bound: TimerRepository.WidgetSnapshot? = null): RemoteViews =
            RemoteViews(context.packageName, compactLayout(snapshot, bound)).also {
                bindTimerRow(it, context, bound ?: TimerRepository.WidgetSnapshot(snapshot,
                    io.github.centerionware.clockrove.tracking.WidgetConfigurationStore.Configuration(id, null, null)), id)
            }

        private fun compactLayout(state: TimerRepository.Snapshot, bound: TimerRepository.WidgetSnapshot?): Int = when {
            state.running == null -> R.layout.timer_widget
            bound?.departure != null -> R.layout.timer_departing
            else -> R.layout.timer_running
        }

        /**
         * The Combined surface moves to a different real layout file on every
         * timer state change. A launcher that receives one layout id for every
         * state can re-apply the pre-tap timer row in place; a fresh inflation is
         * the apply a reported device honoured. The task list keeps its view id
         * and [taskAdapterUri] so the collection is not rebuilt for a header text
         * change.
         */
        private fun taskLayout(provider: Class<out TimerWidget>, bound: TimerRepository.WidgetSnapshot): Int = when {
            provider == TaskListWidget::class.java -> R.layout.tasks_widget
            bound.state.running == null -> R.layout.combined_widget_idle
            bound.departure != null -> R.layout.combined_widget_departing
            else -> R.layout.combined_widget_running
        }

        // AbsListView.setRemoteViewsAdapter ignores a repeated intent that
        // filterEquals() the connected one, while every change to this URI tears
        // the collection down. The identity therefore carries only what rebinds
        // it: the widget, its saved binding token, and the local day. Rows still
        // refresh through notifyAppWidgetViewDataChanged (the factory re-reads
        // committed rows and re-localizes in getViewAt).
        internal fun taskAdapterUri(bound: TimerRepository.WidgetSnapshot, id: Int, day: String): Uri = Uri.Builder()
            .scheme("clockrove").authority("widget").appendPath(id.toString()).appendPath("tasks")
            .appendPath(bound.configuration.token ?: "picker").appendPath(day).build()

        internal fun hasTaskRoom(width: Int, height: Int, fontScale: Float): Boolean =
            width >= 180 && height >= 64 + (120 * fontScale.coerceAtLeast(1f)).toInt()

        internal fun configureIntent(context: Context, id: Int): PendingIntent = PendingIntent.getActivity(context, id,
            Intent(context, WidgetConfigurationActivity::class.java).setData(Uri.parse("clockrove://widget/$id/configure"))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        /** Idle starts its configured job natively; running stops it. No version. */
        private fun actionIntent(context: Context, id: Int, running: TimerRepository.Session?): PendingIntent =
            if (running == null) PendingIntent.getActivity(context, id,
                Intent(context, WidgetStartActivity::class.java)
                    .setData(Uri.parse("clockrove://widget/$id/start"))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            else PendingIntent.getBroadcast(context, id,
                Intent(context, TimerWidget::class.java).setAction(STOP)
                    .setData(Uri.parse("clockrove://widget/$id/stop"))
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        /** Header-only actions for the incremental publish following a collection refresh. */
        private fun combinedTimerHeader(context: Context, bound: TimerRepository.WidgetSnapshot, id: Int): RemoteViews =
            RemoteViews(context.packageName, taskLayout(TimerWidget::class.java, bound)).also {
                bindTimerRow(it, context, bound, id)
            }

        private fun bindTimerRow(views: RemoteViews, context: Context, bound: TimerRepository.WidgetSnapshot, id: Int) {
            val strings = localizedContext(context)
            val snapshot = bound.state
            val running = snapshot.running
            val defaultJob = bound.defaultJob
            val emptyJob = if (bound.missingDefault) R.string.widget_choose_unavailable else R.string.widget_idle
            views.setTextViewText(R.id.widget_job, running?.jobName ?: defaultJob?.name ?: strings.getString(emptyJob))
            val showElapsed = running != null && bound.departure == null &&
                context.resources.configuration.fontScale <= 1.3f
            views.setViewVisibility(R.id.widget_elapsed, if (showElapsed) View.VISIBLE else View.GONE)
            if (running != null) {
                val elapsed = (System.currentTimeMillis() - running.startUtcMillis).coerceAtLeast(0)
                views.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime() - elapsed, null, showElapsed)
            } else {
                views.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime(), null, false)
            }
            // A pending departure is part of the running state: show the same
            // provisional grace boundary the app does, so the widget never looks
            // like a settled session.
            val departure = bound.departure?.takeIf { running != null }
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
            views.setImageViewResource(R.id.widget_action,
                if (running != null) R.drawable.ic_widget_stop
                else if (defaultJob != null) R.drawable.ic_widget_start else R.drawable.ic_widget_open)
            views.setOnClickPendingIntent(R.id.widget_action, actionIntent(context, id, running))
            // The job name opens the widget settings screen, as on the other widgets.
            views.setOnClickPendingIntent(R.id.widget_job, configureIntent(context, id))
        }

        private fun bindTaskList(views: RemoteViews, context: Context, bound: TimerRepository.WidgetSnapshot, id: Int) {
            val strings = localizedContext(context)
            val defaultJob = bound.defaultJob
            val title = when {
                defaultJob != null -> strings.getString(R.string.widget_due_job, defaultJob.name)
                bound.missingDefault -> strings.getString(R.string.widget_configure_unavailable)
                else -> strings.getString(R.string.widget_due_all)
            }
            views.setTextViewText(R.id.widget_tasks_title, title)
            views.setContentDescription(R.id.widget_tasks_title, strings.getString(R.string.widget_change_settings, title))
            views.setOnClickPendingIntent(R.id.widget_tasks_title, configureIntent(context, id))
            views.setTextViewText(R.id.widget_tasks_empty, strings.getString(
                if (bound.missingDefault) R.string.widget_choose_active_job else R.string.widget_no_due_tasks))
            val adapter = Intent(context, WidgetTasksService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .setData(taskAdapterUri(bound, id,
                    WidgetTasksStore.localDate(System.currentTimeMillis(), TimeZone.getDefault().id)))
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_tasks, adapter)
            views.setEmptyView(R.id.widget_tasks, R.id.widget_tasks_empty)
            val template = Intent(context, WidgetBoardActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .setData(Uri.parse("clockrove://widget/$id/board"))
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            views.setPendingIntentTemplate(R.id.widget_tasks, PendingIntent.getActivity(context, id, template, flags))
        }
    }
}

/** Compact timer surface only. */
class TimerOnlyWidget : TimerWidget()

/** Due-task surface only; the timer row stays hidden. */
class TaskListWidget : TimerWidget()
