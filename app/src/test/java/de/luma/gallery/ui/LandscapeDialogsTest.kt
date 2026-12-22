package de.luma.gallery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import de.luma.gallery.model.AppSettings
import de.luma.gallery.model.VirtualAlbum
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Handy quer: was nicht ins Fenster passt, muss sich erreichen lassen
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-w740dp-h320dp-land")
class LandscapeDialogsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theLastSortOptionCanBeReached() {
        var settings = AppSettings(groupByDay = false)
        compose.setContent { MaterialTheme { MediaSortDialog(settings, {}) { settings = it } } }
        compose.onNodeWithText("Nach Tagen gruppieren", substring = true).performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(settings.groupByDay) }
    }
    @Test fun allColorControlsCanBeReached() {
        compose.setContent { MaterialTheme { AccentPicker(AppSettings(), true) {} } }
        compose.onNodeWithContentDescription("Eigene Farbe zusammenstellen").performClick()
        compose.onNodeWithText("Hex", substring = true, ignoreCase = true).performScrollTo().assertIsDisplayed()
    }
    // Ohne Tippen: ein Textfeld im Dialog kommt unter Robolectric hier nicht zur Ruhe
    @Test fun aNewAlbumIsReachableBelowALongList() {
        val albums = List(20) { VirtualAlbum("$it", "Album $it", emptySet(), 0, 0) }
        compose.setContent { MaterialTheme { AlbumPickerDialog(albums, 2, false, null, false, {}, {}, {}) } }
        compose.onNodeWithText("Neues Album", substring = true).performScrollTo().assertIsDisplayed().assertHasClickAction()
    }
    @Test fun theStartPageAndEmptyPagesScroll() {
        var access = 0; var action = 0; var empty by mutableStateOf(false)
        compose.setContent { MaterialTheme { Box(Modifier.height(220.dp)) {
            if (empty) EmptyState(LumaIcons.Info, "Titel", "Text ".repeat(120), "Weiter") { action++ } else Welcome({ access++ }, {})
        } } }
        compose.onNodeWithText("Dateien selbst auswählen").performScrollTo().assertIsDisplayed()
        compose.onNode(hasClickAction() and hasText("erlauben", substring = true)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, access); empty = true }
        compose.onNodeWithText("Weiter").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, action) }
    }
}
