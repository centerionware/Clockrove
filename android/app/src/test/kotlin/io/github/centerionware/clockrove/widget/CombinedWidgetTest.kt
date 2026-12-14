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
 * A per-state layout id or a changing adapter identity makes the launcher rebuild
 * that collection while the timer row is applied, which is the reported stale
 * "still running" row and stale language. These tests pin the stable identities.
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

    @Test fun everyCombinedStateSharesOneLayoutId() {
        val pending = bound(true).copy(departure = TimerRepository.Departure(running.id, 1, 2))
        assertEquals(1, setOf(views(bound(true)).layoutId, views(pending).layoutId, views(bound(false)).layoutId).size)
    }

    @Test fun stoppedPublishReplacesARunningHeaderInPlace() {
        val app = RuntimeEnvironment.getApplication()
        val row = views(bound(true)).apply(app, FrameLayout(app))
        assertEquals("Synthetic running job", row.findViewById<TextView>(R.id.widget_job).text)
        assertEquals(View.VISIBLE, row.findViewById<Chronometer>(R.id.widget_elapsed).visibility)

        views(bound(false, version = 8)).reapply(app, row)

        assertEquals(View.GONE, row.findViewById<Chronometer>(R.id.widget_elapsed).visibility)
        assertEquals("Synthetic idle job", row.findViewById<TextView>(R.id.widget_job).text)
        assertEquals(app.getString(R.string.widget_clock_in_job, job.name),
            row.findViewById<View>(R.id.widget_action).contentDescription)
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
