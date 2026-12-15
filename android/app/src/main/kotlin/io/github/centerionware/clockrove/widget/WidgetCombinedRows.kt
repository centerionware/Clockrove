package io.github.centerionware.clockrove.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext

internal enum class CombinedCollectionAction { TOGGLE_TIMER, CONFIGURE, OPEN_BOARD }
internal const val COLLECTION_ACTION = "combinedCollectionAction"
internal const val COLLECTION_TARGET = "combinedCollectionTarget"

/** Shared by every API: position zero is the timer, followed by task/error rows. */
internal fun combinedCollectionItemView(context: Context, id: Int, rows: WidgetTaskRows, position: Int): RemoteViews? {
    if (position > 0) {
        if (!rows.failed && rows.items.isEmpty()) return emptyCombinedTaskView(context, rows)
        return widgetTaskView(context, rows, position - 1)
    }
    val bound = rows.timer ?: return null
    return RemoteViews(context.packageName, R.layout.widget_combined_row).apply {
        TimerWidget.bindTimerRow(this, context, bound, id)
        setCombinedAction(context, id, R.id.widget_action, CombinedCollectionAction.TOGGLE_TIMER, WidgetStartActivity::class.java, 1)
        setCombinedAction(context, id, R.id.widget_job, CombinedCollectionAction.CONFIGURE, WidgetConfigurationActivity::class.java, 2)
    }
}

internal fun combinedTaskRowCount(rows: WidgetTaskRows): Int = if (rows.failed || rows.items.isEmpty()) 1 else rows.items.size

private fun emptyCombinedTaskView(context: Context, rows: WidgetTaskRows): RemoteViews {
    val strings = localizedContext  (context)
    val message = strings.getString(if (rows.timer?.missingDefault == true)
        R.string.widget_choose_active_job else R.string.widget_no_due_tasks)
    return RemoteViews  (context.packageName, R.layout.widget_task_row).apply {
        setTextViewText(R.id.widget_task_title, message)
        setViewVisibility(R.id.widget_task_detail, View.GONE)
        setContentDescription(R.id.widget_task_row, message)
    }
}

private fun RemoteViews.setCombinedAction(context: Context, id: Int, viewId: Int,
    action: CombinedCollectionAction, target: Class<*>, requestOffset: Int) {
    val requestCode = id * 2 + requestOffset
    val template = Intent(context, target)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(COLLECTION_ACTION, action.name)
        .putExtra(COLLECTION_TARGET, target.name)
        .setData(Uri.parse("clockrove://widget/$id/collection/${action.name.lowercase()}"))
    // The target and logical action stay in the template as launcher caches do
    // not preserve fill-in extras. The framework adds the collection position.
    val fillIn = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    val pending = PendingIntent.getActivity(context, requestCode, template, flags)
    setOnClickFillInIntent(viewId, fillIn)
}
