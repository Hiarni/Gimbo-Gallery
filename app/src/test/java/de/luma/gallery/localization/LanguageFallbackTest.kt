package de.luma.gallery.localization

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import de.luma.gallery.R
import de.luma.gallery.ui.dayHeadingPattern
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "en")
class LanguageFallbackTest {
    @Test fun backgroundProcessWithoutActivityUsesTheStoredLanguageUntilSystemIsChosen() {
        val app = RuntimeEnvironment.getApplication()
        AppLanguage.attach(app)
        try {
            AppLanguage.GERMAN.select()
            assertEquals("de", storedLanguage(app))
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
            assertEquals("Fotowerkzeuge", localizedResources(app).getString(R.string.photo_tools))
            AppLanguage.SYSTEM.select()
            assertEquals("", storedLanguage(app))
            assertEquals("Photo tools", localizedResources(app).getString(R.string.photo_tools))
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fr"))
            localizedResources(app)
            assertEquals("fr", storedLanguage(app))
        } finally { AppLanguage.SYSTEM.select() }
    }

    @Test fun dayHeadingsFollowTheLocaleOrder() {
        assertEquals("EEEE, d. MMMM y", dayHeadingPattern(Locale.GERMAN).replace("yyyy", "y"))
        assertEquals("EEEE, MMMM d, y", dayHeadingPattern(Locale.ENGLISH).replace("yyyy", "y"))
        assertTrue(dayHeadingPattern(Locale.FRENCH).replace("yyyy", "y").startsWith("EEEE d MMMM"))
    }
}
