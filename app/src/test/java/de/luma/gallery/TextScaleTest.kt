package de.luma.gallery

import android.content.res.Configuration
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Eigene Schriftgröße darf Hell/Dunkel nach System nicht festhalten
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class TextScaleTest {
    @After fun reset() {RuntimeEnvironment.getApplication().getSharedPreferences("display",0).edit().clear().commit()}
    @Test fun aCustomTextSizeOverridesOnlyTheFontScale() {
        val app = RuntimeEnvironment.getApplication()
        RuntimeEnvironment.setQualifiers("+night")
        val config = TextScale.override(app, 1.3f)
        assertEquals(app.resources.configuration.fontScale*1.3f, config.fontScale, 0.001f)
        // Alles andere bleibt „nicht gesetzt“ und folgt damit dem System, auch ein späterer Wechsel auf Hell
        assertEquals(Configuration.UI_MODE_TYPE_UNDEFINED, config.uiMode)
        assertTrue(config.locales.isEmpty)
    }
}
