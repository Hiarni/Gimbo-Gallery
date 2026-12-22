package de.luma.gallery.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import de.luma.gallery.model.AppSettings
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

// Nach einem Zuschnitt liegt eine Maske etwa breiter als 1: der Regler muss den echten Wert zeigen und darf ihn nicht beim Antippen abschneiden
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorSliderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun aValueBeyondTheUsualRangeIsShownAndKept() {
        var value by mutableFloatStateOf(1.6f)
        compose.setContent { LumaTheme(AppSettings()) { EditorSlider("Breite", value, .01f..1f, { value = it }, {}) } }
        val info = compose.onNodeWithContentDescription("Breite").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(1.6f, info.current, .0001f)
        assertEquals(1.6f, info.range.endInclusive, .0001f)
        // Ein kleiner Schritt nach links bleibt nahe am Wert statt auf 1 zu springen
        compose.onNodeWithContentDescription("Breite").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1.5f) }
        compose.runOnIdle { assertEquals(1.5f, value, .0001f) }
    }
}
