package io.github.centerionware.clockrove.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/** One collection implementation on every supported API; Combined includes its timer row. */
class WidgetTasksService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Factory(intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))

    private inner class Factory(private val id: Int) : RemoteViewsFactory {
        // Framework adapters may call the same factory through different Binder
        // connections during a resize/reapply. Publish one complete snapshot.
        @Volatile private var rows = WidgetTaskRows()
        private val includeTimer = TimerWidget.isCombined(this@WidgetTasksService, id)

        private fun trace(event: String) {
            android.util.Log.d("ClockroveWidgetFactory", "$event widget=$id factory=${System.identityHashCode(this)} count=${rows.items.size} failed=${rows.failed}")
        }

        override fun onCreate() {
            trace("create")
            onDataSetChanged()
        }

        override fun onDestroy() {
            // No owned resources need closing. In-flight callbacks on an old
            // adapter must not see its cache cleared by another connection.
            // The framework releases the factory and its immutable rows together.
            trace("destroy")
        }

        @Synchronized
        override fun onDataSetChanged() {
            rows = loadWidgetTaskRows(this@WidgetTasksService, id)
            trace("changed")
        }

        override fun getCount(): Int = rows.let {
            if (includeTimer) combinedTaskRowCount(it) + 1
            else (if (it.failed) 1 else it.items.size)
        }
        override fun getViewAt(position: Int): RemoteViews? =
            if (includeTimer)
                combinedCollectionItemView(this@WidgetTasksService, id, rows, position)
            else widgetTaskView(this@WidgetTasksService, rows, position)
        override fun getLoadingView(): RemoteViews? = null
        override fun getViewTypeCount() = 2
        override fun getItemId(position: Int): Long = position.toLong()
        override fun hasStableIds() = false
    }
}
