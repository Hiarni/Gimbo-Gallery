package de.luma.gallery.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import de.luma.gallery.model.AppSettings
import de.luma.gallery.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Helles Design: dunkle Uhr und Akkuanzeige, über der schwarzen Vollansicht aber helle, auch wenn sich das Design dabei neu zeichnet
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class SystemIconsTest {
    @get:Rule val compose = activityRule()
    @Test fun theFullViewTurnsTheSystemIconsLightAndGivesThemBack() {
        val viewer = mutableStateOf(false); val settings = mutableStateOf(AppSettings(theme = ThemeMode.LIGHT))
        compose.setContent { LumaTheme(settings.value) { if (viewer.value) LightSystemIcons() } }
        fun dark() = compose.runOnIdle { compose.activity.window.let { WindowCompat.getInsetsController(it, it.decorView) }.run { isAppearanceLightStatusBars to isAppearanceLightNavigationBars } }
        assertEquals(true to true, dark())
        compose.runOnIdle { viewer.value = true }; assertEquals(false to false, dark())
        compose.runOnIdle { settings.value = settings.value.copy(newestFirst = false) }; assertEquals(false to false, dark())
        compose.runOnIdle { viewer.value = false }; assertEquals(true to true, dark())
        compose.runOnIdle { settings.value = settings.value.copy(theme = ThemeMode.DARK) }; assertEquals(false to false, dark())
    }
    // Zweites Fenster (Auswahl für eine andere App), während im ersten noch ein Foto offen ist
    @Test fun anotherWindowKeepsItsOwnIcons() {
        compose.setContent { LumaTheme(AppSettings(theme = ThemeMode.LIGHT)) { LightSystemIcons() } }; compose.waitForIdle()
        val other = org.robolectric.Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        compose.runOnIdle { other.setContent { LumaTheme(AppSettings(theme = ThemeMode.LIGHT)) {} } }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200))
        assertEquals(true, WindowCompat.getInsetsController(other.window, other.window.decorView).isAppearanceLightStatusBars)
        other.finish()
    }
}
