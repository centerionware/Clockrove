package io.github.centerionware.clockrove.location

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import io.github.centerionware.clockrove.R
import io.github.centerionware.clockrove.languagePreferences
import io.github.centerionware.clockrove.localizedContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WorkLocationServiceLanguageTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @After fun cleanup() {
        WorkLocationService.active = false
        languagePreferences(app).edit().remove("language").commit()
    }

    @Test fun savedLanguageRefreshesTheActiveTrackingNotificationAndChannel() {
        languagePreferences(app).edit().putString("language", "es").commit()
        WorkLocationService.active = true

        WorkLocationService.refreshLanguage(app)

        val manager = app.getSystemService(NotificationManager::class.java)
        val spanish = localizedContext(app)
        assertEquals(
            spanish.getString(R.string.tracking_channel),
            manager.getNotificationChannel(WorkLocationService.CHANNEL).name,
        )
        val posted = manager.activeNotifications.single { it.id == 101 }.notification
        assertEquals(spanish.getString(R.string.tracking_target), posted.extras.getCharSequence(Notification.EXTRA_TEXT))
    }
}
