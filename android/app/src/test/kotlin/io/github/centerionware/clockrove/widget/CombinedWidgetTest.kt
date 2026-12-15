package io.github.centerionware.clockrove.widget

import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.tracking.TimerRepository
import io.github.centerionware.clockrove.tracking.WidgetConfigurationStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Expanded Combined uses one collection for its timer header and due tasks on
 * every supported API. The adapter identity stays stable across clock changes;
 * the factory supplies the current timer snapshot as row zero so no separately
 * cached root header can remain behind after a stop.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class CombinedWidgetTest {
    private val running = TimerRepository.Session("synthetic-session", "synthetic-job", 1000, "Synthetic running job")
    private val job = TimerRepository.Job("synthetic-job", "Synthetic idle job")
    private fun bound(active: Boolean, version: Long = 7, token: String = "synthetic-token") =
        TimerRepository.WidgetSnapshot(
            TimerRepository.Snapshot(version, if (active) running else null, listOf(job)),
            WidgetConfigurationStore.Configuration(100, job.id, token),
        )
    private fun views(snapshot: TimerRepository.WidgetSnapshot) =
        TimerWidget.viewsForSize(RuntimeEnvironment.getApplication(), snapshot, 100, TimerWidget::class.java, 300, 340)

    @Test fun everyCombinedTimerStateKeepsRootAndCollectionViews() {
        // The root layouts remain distinct, while the actual timer content comes
        // from the collection row rather than a separately cached header.
        val pending = bound(true).copy(departure = TimerRepository.Departure(running.id, 1, 2))
        val ids = listOf(views(bound(true)).layoutId, views(pending).layoutId, views(bound(false)).layoutId)
        assertEquals(3, ids.toSet().size)
        // The files share every view id, so the task list and the settings taps
        // survive the inflation.
        val app = RuntimeEnvironment.getApplication()
        for (spec in listOf(bound(true), pending, bound(false))) {
            val root = views(spec).apply(app, FrameLayout(app))
            assertNotNull(root.findViewById<View>(R.id.widget_tasks))
            val header = requireNotNull(combinedCollectionItemView(app, 100, WidgetTaskRows(timer = spec), 0))
                .apply(app, FrameLayout(app))
            assertNotNull(header.findViewById<View>(R.id.widget_action))
            // Only an attached collection receives its template and click listeners.
            // WidgetHostDeviceTest exercises those callbacks on both Android APIs.
            assertEquals(spec.state.running?.jobName ?: job.name, header.findViewById<TextView>(R.id.widget_job).text)
        }
    }

    @Test fun stoppedPublishReplacesARunningHeader() {
        val app = RuntimeEnvironment.getApplication()
        val running = requireNotNull(combinedCollectionItemView(app, 100, WidgetTaskRows(timer = bound(true)), 0)).apply(app, FrameLayout(app))
        assertEquals("Synthetic running job", running.findViewById<TextView>(R.id.widget_job).text)
        assertEquals(View.VISIBLE, running.findViewById<Chronometer>(R.id.widget_elapsed).visibility)

        // The stopped snapshot supplies a new collection row on every API;
        // it does not depend on the root layout being reinflated.
        val stopped = requireNotNull(combinedCollectionItemView(app, 100, WidgetTaskRows(timer = bound(false, version = 8)), 0)).apply(app, FrameLayout(app))
        assertEquals(View.GONE, stopped.findViewById<Chronometer>(R.id.widget_elapsed).visibility)
        assertEquals("Synthetic idle job", stopped.findViewById<TextView>(R.id.widget_job).text)
        assertEquals(app.getString(R.string.widget_clock_in_job, job.name),
            stopped.findViewById<View>(R.id.widget_action).contentDescription)
    }

    @Test fun collectionIdentitySurvivesTimerAndLanguageStateChanges() {
        assertEquals(
            TimerWidget.taskAdapterUri(bound(false), 100, "2026-12-13"),
            TimerWidget.taskAdapterUri(bound(true, version = 9), 100, "2026-12-13"),
        )
    }

    @Test fun rebindingTheWidgetOrANewDayStillLoadsAFreshCollection() {
        val base = TimerWidget.taskAdapterUri(bound(false), 100, "2026-12-13")
        assertNotEquals(base, TimerWidget.taskAdapterUri(bound(false, token = "another-token"), 100, "2026-12-13"))
        assertNotEquals(base, TimerWidget.taskAdapterUri(bound(false), 100, "2026-12-14"))
        assertNotEquals(base, TimerWidget.taskAdapterUri(bound(false), 101, "2026-12-13"))
    }
}
