package io.github.centerionware.clockrove.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext

internal enum class CombinedCollectionAction { START, STOP, CONFIGURE, OPEN_BOARD }
internal const val COLLECTION_ACTION = "combinedCollectionAction"
internal const val COLLECTION_TEMPLATE = "io.github.centerionware.clockrove.COMBINED_ROW"

/** Shared by every API: position zero is the timer, followed by task/error rows. */
internal fun combinedCollectionItemView(context: Context, id: Int, rows: WidgetTaskRows, position: Int): RemoteViews? {
    if (position > 0) {
        if (!rows.failed && rows.items.isEmpty()) return emptyCombinedTaskView(context, rows)
        return widgetTaskView(context, rows, position - 1)
    }
    val bound = rows.timer ?: return null
    return RemoteViews(context.packageName, R.layout.widget_combined_row).apply {
        TimerWidget.bindTimerRow(this, context, bound, id, inCollection = true)
        val running = bound.state.running
        val action = if (running == null) CombinedCollectionAction.START else CombinedCollectionAction.STOP
        setOnClickFillInIntent(R.id.widget_action, Intent()
            .putExtra(COLLECTION_ACTION, action.name)
            .putExtra("sessionId", running?.id)
            .putExtra("bindingToken", bound.configuration.token))
        setOnClickFillInIntent(R.id.widget_job, Intent()
            .putExtra(COLLECTION_ACTION, CombinedCollectionAction.CONFIGURE.name))
    }
}

internal fun combinedTaskRowCount(rows: WidgetTaskRows): Int = if (rows.failed || rows.items.isEmpty()) 1 else rows.items.size

private fun emptyCombinedTaskView(context: Context, rows: WidgetTaskRows): RemoteViews {
    val strings = localizedContext(context)
    val message = strings.getString(if (rows.timer?.missingDefault == true)
        R.string.widget_choose_active_job else R.string.widget_no_due_tasks)
    return RemoteViews(context.packageName, R.layout.widget_task_row).apply {
        setTextViewText(R.id.widget_task_title, message)
        setViewVisibility(R.id.widget_task_detail, View.GONE)
        setContentDescription(R.id.widget_task_row, message)
    }
}
