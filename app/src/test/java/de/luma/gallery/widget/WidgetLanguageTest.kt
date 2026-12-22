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

    // Der Startbildschirm wendet die Angaben auf die bestehende Ansicht an: vom vorigen Foto darf nichts stehen bleiben
    @Test fun anEmptyWidgetHidesThePreviousPhoto() {
        val app = RuntimeEnvironment.getApplication()
        for ((views, extra) in listOf(OnThisDayWidget().render(app) to R.id.widget_subtitle, RandomPhotoWidget().render(app, 7, false) to R.id.widget_shuffle)) {
            val view = views.apply(app, FrameLayout(app))
            val photo = view.findViewById<android.widget.ImageView>(R.id.widget_photo)
            photo.setImageBitmap(android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888))
            listOf<android.view.View>(photo, view.findViewById(extra)).forEach { it.visibility = android.view.View.VISIBLE }
            view.findViewById<android.view.View>(R.id.widget_icon).visibility = android.view.View.GONE
            view.findViewById<android.view.View>(R.id.widget_caption)?.visibility = android.view.View.GONE
            views.reapply(app, view)
            assertEquals(android.view.View.GONE, photo.visibility); assertNull(photo.drawable)
            assertEquals(android.view.View.GONE, view.findViewById<android.view.View>(extra).visibility)
            assertEquals(android.view.View.VISIBLE, view.findViewById<android.view.View>(R.id.widget_icon).visibility)
            view.findViewById<android.view.View>(R.id.widget_caption)?.let { assertEquals(android.view.View.VISIBLE, it.visibility) }
        }
    }
}
