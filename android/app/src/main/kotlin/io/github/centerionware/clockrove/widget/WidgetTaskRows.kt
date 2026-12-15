package io.github.centerionware.clockrove.widget

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.localizedContext
import io.github.centerionware.clockrove.tracking.TimerRepository
import io.github.centerionware.clockrove.tracking.WidgetTasksStore
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale

/** Stored due dates are ISO; the widget shows the app language's short date instead. */
internal fun formatDueDate(isoDate: String, locale: Locale): String = try {
    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(isoDate)
        ?: return isoDate
    DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(parsed)
} catch (_: java.text.ParseException) {
    isoDate
}

internal data class WidgetTaskRows(
    val items: List<WidgetTasksStore.Task> = emptyList(),
    val today: String = "",
    val failed: Boolean = false,
    val filtered: Boolean = false,
    val timer: TimerRepository.WidgetSnapshot? = null,
)

internal fun loadWidgetTaskRows(context: Context, id: Int): WidgetTaskRows = try {
    if (!TimerWidget.owned(context, id)) WidgetTaskRows()
    else {
        val repository = TimerRepository.get(context)
        val data = repository.widgetTasks(id)
        WidgetTaskRows(data.items.toList(), data.today, filtered = data.jobId != null,
            timer = repository.widgetSnapshot(id))
    }
} catch (failure: Exception) {
    android.util.Log.w("ClockroveWidgetFactory", "Load failed: ${failure.javaClass.simpleName}")
    WidgetTaskRows(failed = true)
}

internal fun widgetTaskView(context: Context, rows: WidgetTaskRows, position: Int): RemoteViews? {
    val strings = localizedContext(context)
    val views = RemoteViews(context.packageName, R.layout.widget_task_row)
    if (rows.failed) {
        views.setTextViewText(R.id.widget_task_title, strings.getString(R.string.widget_tasks_unavailable))
        return views
    }
    val item = rows.items.getOrNull(position) ?: return null
    val due = formatDueDate(item.due, strings.resources.configuration.locales[0])
    val date = when {
        item.due < rows.today -> strings.getString(R.string.widget_overdue, due)
        item.due == rows.today -> strings.getString(R.string.widget_today)
        else -> due
    }
    views.setTextViewText(R.id.widget_task_title, item.title)
    views.setTextViewText(R.id.widget_task_detail, if (rows.filtered) date else "${item.jobName} · $date")
    views.setTextColor(R.id.widget_task_detail, if (item.due < rows.today) 0xFFFFB4AB.toInt() else 0xFFCBD5E1.toInt())
    views.setContentDescription(R.id.widget_task_row, strings.getString(R.string.widget_task_open_board, item.title, item.jobName, date))
    views.setOnClickFillInIntent(R.id.widget_task_row, Intent()
        .putExtra(COLLECTION_ACTION, CombinedCollectionAction.OPEN_BOARD.name)
        .putExtra("jobId", item.jobId).putExtra("taskId", item.id))
    return views
}
