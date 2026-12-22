package de.luma.gallery.widget

import android.widget.FrameLayout
import android.widget.TextView
import de.luma.gallery.R
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Android 10-12: Widgets folgen der in der App gewählten Sprache, nicht der Systemsprache
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
class WidgetLanguageTest {
    @After fun reset() { de.luma.gallery.localization.storeLanguage(RuntimeEnvironment.getApplication(), "") }
    @Test fun theWidgetTextUsesTheAppLanguage() {
        val app = RuntimeEnvironment.getApplication()
        de.luma.gallery.localization.storeLanguage(app, "en")
        val view = OnThisDayWidget().render(app).apply(app, FrameLayout(app))
        assertEquals("Open the gallery to allow access", view.findViewById<TextView>(R.id.widget_title).text.toString())
    }
}
