package io.github.centerionware.clockrove.widget

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.tracking.TimerRepository
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class CompactWidgetTest {
    @Test fun compactRunningAndIdleViewsKeepAnAccessibleActionWithinOneRow() {
        val app = RuntimeEnvironment.getApplication()
        for (running in listOf(false, true)) {
            val state = TimerRepository.Snapshot(version = 7, jobs = emptyList(), running = if (running)
                TimerRepository.Session("synthetic-session", "synthetic-job", System.currentTimeMillis() - 60000,
                    "Synthetic long job name that must be ellipsized") else null)
            val root = TimerWidget.viewsFor(app, state, 100).apply(app, FrameLayout(app))
            val density = app.resources.displayMetrics.density
            fun px(dp: Int) = (dp * density).toInt()
            root.measure(View.MeasureSpec.makeMeasureSpec(px(132), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(px(56), View.MeasureSpec.EXACTLY))
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            val action = root.findViewById<ImageButton>(R.id.widget_action)
            assertEquals(app.getString(if (running) R.string.widget_stop else R.string.widget_open), action.contentDescription)
            assertTrue(action.width >= px(48)); assertTrue(action.height >= px(48))
            assertTrue(action.left >= 0); assertTrue(action.right <= root.width)
            assertTrue(action.top >= 0); assertTrue(action.bottom <= root.height)
            assertNotNull(action.drawable)
            assertEquals(if (running) View.VISIBLE else View.GONE, root.findViewById<Chronometer>(R.id.widget_elapsed).visibility)
            assertEquals(if (running) state.running!!.jobName else app.getString(R.string.widget_idle), root.findViewById<TextView>(R.id.widget_job).text)
        }
    }
    @Test fun everyWidgetSurfaceKeepsTheWallpaperVisibleAndDrawsABorder() {
        val app = RuntimeEnvironment.getApplication()
        val state = TimerRepository.Snapshot(version = 7, jobs = emptyList(), running = null)
        val compact = TimerWidget.viewsFor(app, state, 100).apply(app, FrameLayout(app))
        val combined = TimerWidget.viewsForSize(app, TimerRepository.WidgetSnapshot(state,
            io.github.centerionware.clockrove.tracking.WidgetConfigurationStore.Configuration(100, null, null)),
            100, TimerWidget::class.java, 300, 340).apply(app, FrameLayout(app))
        for (root in listOf(compact, combined)) {
            val background = root.background as GradientDrawable
            assertEquals(Color.TRANSPARENT, background.color?.defaultColor)
        }
    }
    @Test fun pendingDepartureShowsTheGraceEndOnRunningWidgetsOnly() {
        val app = RuntimeEnvironment.getApplication()
        val deadline = System.currentTimeMillis() + 30 * 60_000L
        val state = TimerRepository.Snapshot(version = 7, jobs = emptyList(),
            running = TimerRepository.Session("synthetic-session", "synthetic-job", deadline - 60_000L, "Synthetic work"))
        val bound = TimerRepository.WidgetSnapshot(state,
            io.github.centerionware.clockrove.tracking.WidgetConfigurationStore.Configuration(100, null, null),
            TimerRepository.Departure("synthetic-session", deadline - 60_000L, deadline))
        val root = TimerWidget.viewsFor(app, state, 100, bound).apply(app, FrameLayout(app))
        val departure = root.findViewById<TextView>(R.id.widget_departure)
        val time = android.text.format.DateFormat.getTimeFormat(app).format(java.util.Date(deadline))
        assertEquals(View.VISIBLE, departure.visibility)
        assertEquals(app.getString(R.string.widget_departure_pending, time), departure.text.toString())

        assertEquals(View.GONE, root.findViewById<Chronometer>(R.id.widget_elapsed).visibility)
        for (height in listOf(56, 340)) {
            fun render(snapshot: TimerRepository.WidgetSnapshot) =
                TimerWidget.viewsForSize(app, snapshot, 100, TimerWidget::class.java, 300, height)
            val active = render(bound.copy(departure = null))
            val pending = render(bound)
            val stoppedBound = bound.copy(state = state.copy(version = 8, running = null), departure = null)
            val stopped = render(stoppedBound)
            // Every surface rotates layout ids so a host cannot recycle a stale
            // chronometer row; the Combined surface keeps its task list id and
            // adapter identity stable, so only the header hierarchy is rebuilt.
            val expectedLayouts = 3
            assertEquals(expectedLayouts, setOf(active.layoutId, pending.layoutId, stopped.layoutId).size)
            // A changed layout id makes AppWidgetHostView discard the old
            // hierarchy and inflate the new one. Render each state into its own
            // parent; reapply() cannot replace a layout.
            active.apply(app, FrameLayout(app))
            val pendingRow = if (height == 56) pending.apply(app, FrameLayout(app)) else requireNotNull(combinedCollectionItemView(app, 100, WidgetTaskRows(timer = bound), 0)).apply(app, FrameLayout(app))
            assertEquals(View.VISIBLE, pendingRow.findViewById<TextView>(R.id.widget_departure).visibility)
            val stoppedRow = if (height == 56) stopped.apply(app, FrameLayout(app)) else requireNotNull(combinedCollectionItemView(app, 100, WidgetTaskRows(timer = stoppedBound), 0)).apply(app, FrameLayout(app))
            assertEquals(View.GONE, stoppedRow.findViewById<Chronometer>(R.id.widget_elapsed).visibility)
            assertEquals(View.GONE, stoppedRow.findViewById<TextView>(R.id.widget_departure).visibility)
            assertEquals(app.getString(R.string.widget_open), stoppedRow.findViewById<View>(R.id.widget_action).contentDescription)
            assertEquals(app.getString(R.string.widget_idle), stoppedRow.findViewById<TextView>(R.id.widget_job).text)
        }

        val idle = TimerWidget.viewsFor(app, state.copy(running = null), 100, bound.copy(state = state.copy(running = null)))
            .apply(app, FrameLayout(app))
        assertEquals(View.GONE, idle.findViewById<TextView>(R.id.widget_departure).visibility)
    }

    @Test fun largeTextPrioritizesJobAndClockOutWithoutClippingAnElapsedSecondLine() {
        val app = RuntimeEnvironment.getApplication()
        val large = app.createConfigurationContext(Configuration(app.resources.configuration).apply { fontScale = 1.8f })
        val state = TimerRepository.Snapshot(version = 7, jobs = emptyList(), running = TimerRepository.Session("s", "j", 1000, "Synthetic work"))
        val root = TimerWidget.viewsFor(large, state, 100).apply(large, FrameLayout(large))
        assertEquals(View.GONE, root.findViewById<Chronometer>(R.id.widget_elapsed).visibility)
        assertEquals(large.getString(R.string.widget_stop), root.findViewById<ImageButton>(R.id.widget_action).contentDescription)
        assertEquals("Synthetic work", root.findViewById<TextView>(R.id.widget_job).text)
    }
}
