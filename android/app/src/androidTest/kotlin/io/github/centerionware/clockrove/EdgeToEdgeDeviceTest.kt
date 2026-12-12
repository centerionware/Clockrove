package io.github.centerionware.clockrove

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EdgeToEdgeDeviceTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext
    private val automation get() = instrumentation.uiAutomation

    // The window color getters still expose the configured values on older APIs.
    @Suppress("DEPRECATION")
    private fun assertTransparentSystemBars(window: Window) {
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
    }

    // API 24–29 expose these layout flags and insets only through the legacy API.
    @Suppress("DEPRECATION")
    private fun checkLegacyLayout(view: View): Int {
        val flags = view.systemUiVisibility
        assertTrue("Edge-to-edge must draw under the status bar", flags and View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN != 0)
        assertTrue("Edge-to-edge must draw under the navigation bar", flags and View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION != 0)
        return view.rootWindowInsets?.systemWindowInsetBottom ?: 0
    }

    @Test fun mainActivityUsesTheEdgeToEdgeWindowOnEverySupportedApi() {
        val activity = instrumentation.startActivitySync(
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        ) as MainActivity
        try {
            instrumentation.waitForIdleSync()
            automation.waitForIdle(200, 5000)
            // Let the first Flutter frame replace the launch theme before the
            // visual evidence is captured.
            SystemClock.sleep(1500)
            val window = activity.window
            var navigationInset = 0
            instrumentation.runOnMainSync {
                assertTransparentSystemBars(window)
                if (Build.VERSION.SDK_INT >= 29) {
                    assertFalse("Edge-to-edge must disable the navigation-bar scrim", window.isNavigationBarContrastEnforced)
                }
                if (Build.VERSION.SDK_INT >= 30) {
                    assertEquals(
                        "Edge-to-edge must allow the display cutout area",
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS,
                        window.attributes.layoutInDisplayCutoutMode,
                    )
                    navigationInset = window.decorView.rootWindowInsets
                        ?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
                } else {
                    navigationInset = checkLegacyLayout(window.decorView)
                }
            }
            assertTrue("The device must expose a system navigation area", navigationInset > 0)
            val bitmap = requireNotNull(automation.takeScreenshot())
            File(app.getExternalFilesDir(null), "edge-to-edge.png").outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }
}
