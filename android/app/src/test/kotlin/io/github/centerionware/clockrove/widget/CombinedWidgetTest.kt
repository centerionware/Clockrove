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
 * The expanded Combined surface is the only widget that carries a task collection.
 * A changing adapter identity makes the launcher rebuild the collection while the
 * timer row is applied, which is the reported stale "still running" row and stale
 * language. A shared layout id, in turn, lets a launcher keep the pre-tap timer row
 * after a clock-in. These tests pin both halves: a stable collection identity and a
 * fresh inflation on every timer state change.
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

    @Test fun everyCombinedTimerStateInflatesAFreshLayout() {
        // A launcher that receives one layout id for every state re-applies the
        // header in place and can keep the pre-tap row. Three real layout files
        // force an inflation, which is the apply a reported device honoured.
        val pending = bound(true).copy(departure = TimerRepository.Departure(running.id, 1, 2))
        val ids = listOf(views(bound(true)).layoutId, views(pending).layoutId, views(bound(false)).layoutId)
        assertEquals(3, ids.toSet().size)
        // The files share every view id, so the task list and the settings taps
        // survive the inflation.
        val app = RuntimeEnvironment.getApplication()
        for (spec in listOf(bound(true), pending, bound(false))) {
            val root = views(spec).apply(app, FrameLayout(app))
            assertNotNull(root.findViewById<View>(R.id.widget_tasks))
            assertNotNull(root.findViewById<View>(R.id.widget_action))
            assertTrue("The job name must open the widget settings",
                root.findViewById<View>(R.id.widget_job).hasOnClickListeners())
            assertTrue(root.findViewById<View>(R.id.widget_action).hasOnClickListeners())
        }
    }

    @Test fun stoppedPublishReplacesARunningHeader() {
        val app = RuntimeEnvironment.getApplication()
        val running = views(bound(true)).apply(app, FrameLayout(app))
        assertEquals("Synthetic running job", running.findViewById<TextView>(R.id.widget_job).text)
        assertEquals(View.VISIBLE, running.findViewById<Chronometer>(R.id.widget_elapsed).visibility)

        // AppWidgetHostView discards the old hierarchy and calls apply() when
        // the layout id changes. RemoteViews.reapply() only replays actions on
        // the existing root and cannot exercise a replacement layout.
        val stopped = views(bound(false, version = 8)).apply(app, FrameLayout(app))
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
