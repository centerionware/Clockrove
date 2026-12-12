package io.github.centerionware.clockrove

import android.content.res.Configuration
import io.github.centerionware.clockrove.widget.formatDueDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class LanguageResourcesTest {
    @Test
    fun nativeResourcesFollowOverrideAndReturnToDeviceLanguageWhenCleared() {
        val app = RuntimeEnvironment.getApplication()
        val device = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        })
        val preferences = languagePreferences(device)
        try {
            assertTrue(preferences.edit().putString("language", "es").commit())
            val spanish = localizedContext(device)
            assertEquals("es", spanish.resources.configuration.locales[0].language)
            assertEquals("Tareas de Clockrove", spanish.getString(R.string.widget_tasks_label))
            assertEquals("Fichar entrada en Synthetic job", spanish.getString(R.string.widget_clock_in_job, "Synthetic job"))

            assertTrue(preferences.edit().remove("language").commit())
            assertSame(device, localizedContext(device))
            assertEquals("Clockrove Tasks", device.getString(R.string.widget_tasks_label))
        } finally {
            preferences.edit().remove("language").commit()
        }
    }

    @Test
    fun widgetTaskCopyFollowsTheSavedLanguageNotThePhoneLanguage() {
        val app = RuntimeEnvironment.getApplication()
        val device = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
            setLocale(Locale.ENGLISH)
        })
        val preferences = languagePreferences(device)
        try {
            assertEquals("Due soon · all jobs", device.getString(R.string.widget_due_all))
            assertTrue(preferences.edit().putString("language", "de").commit())
            val german = localizedContext(device)
            assertEquals("Bald fällig · alle Aufträge", german.getString(R.string.widget_due_all))
            assertEquals("Bald fällig · Synthetic job", german.getString(R.string.widget_due_job, "Synthetic job"))
            assertEquals("Heute", german.getString(R.string.widget_today))
        } finally {
            preferences.edit().remove("language").commit()
        }
    }

    @Test
    fun dutchOverrideReachesWidgetsAutomationAndGeneratedDocumentCopy() {
        val app = RuntimeEnvironment.getApplication()
        val preferences = languagePreferences(app)
        try {
            assertTrue(preferences.edit().putString("language", "nl").commit())
            val strings = localizedContext(app)
            assertEquals("Uitklokken", strings.getString(R.string.widget_stop))
            assertEquals("Vertrek in afwachting · tot 14:30",
                strings.getString(R.string.widget_departure_pending, "14:30"))
            assertEquals("Binnenkort · alle opdrachten", strings.getString(R.string.widget_due_all))
            assertEquals("Vandaag", strings.getString(R.string.widget_today))
            assertEquals("Werklocatie", strings.getString(R.string.tracking_channel))
            assertEquals("Meerdere werklocaties komen overeen", strings.getString(R.string.automation_choose_title))
            assertEquals("OFFERTE", strings.getString(R.string.pdf_quote_title))
            assertEquals("TEGOEDBEWIJS", strings.getString(R.string.pdf_credit_receipt_title))
            assertEquals("Bedrijfsrapport", strings.getString(R.string.report_pdf_business_report))
            assertEquals("Tegoedbewijs CR-123 · Synthetic",
                strings.getString(R.string.credit_receipt_email_subject, "CR-123", "Synthetic"))
        } finally {
            preferences.edit().remove("language").commit()
        }
    }

    @Test
    fun regionalOverridesReachWidgetsAndQuotesAndInheritOtherLabels() {
        val app = RuntimeEnvironment.getApplication()
        for (tag in listOf("es-419", "es-US")) {
            val strings = localizedContext(app, tag)
            assertEquals(tag, "Registrar salida", strings.getString(R.string.widget_stop))
            assertEquals(tag, "COTIZACIÓN", strings.getString(R.string.pdf_quote_title))
            assertEquals(tag, "Hoy", strings.getString(R.string.widget_today))
        }
        assertEquals("Registrar saída", localizedContext(app, "pt-BR").getString(R.string.widget_stop))
        assertEquals("Registar saída", localizedContext(app, "pt-PT").getString(R.string.widget_stop))
        assertEquals("Pointer la sortie", localizedContext(app, "fr-CA").getString(R.string.widget_stop))
        assertEquals("下班打卡", localizedContext(app, "zh-Hant-HK").getString(R.string.widget_stop))
        assertEquals("نرخ‌نامه", localizedContext(app, "fa-AF").getString(R.string.pdf_quote_title))
    }

    @Test
    fun scriptAndLanguageCodesResolveNativeLabels() {
        val app = RuntimeEnvironment.getApplication()
        for ((tag, today) in mapOf(
            "he" to "היום", "fil" to "Ngayon", "nb" to "I dag",
            "id" to "Hari ini", "rm" to "Oz", "ur" to "آج",
        )) {
            assertEquals(tag, today, localizedContext(app, tag).getString(R.string.widget_today))
        }
        val urdu = localizedContext(app, "ur")
        assertEquals("کریڈٹ رسید", urdu.getString(R.string.pdf_credit_receipt_title))
        assertEquals("کام ختم کریں", urdu.getString(R.string.widget_stop))
    }

    @Test
    fun widgetDueDatesUseTheSavedLanguageDateFormat() {
        val spanish = formatDueDate("2026-11-29", Locale.forLanguageTag("es"))
        val english = formatDueDate("2026-11-29", Locale.US)
        assertNotEquals("2026-11-29", spanish)
        assertNotEquals("2026-11-29", english)
        assertTrue(spanish.contains("2026"))
        assertNotEquals(english, spanish)
        assertEquals("not-a-date", formatDueDate("not-a-date", Locale.US))
    }
}
