package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
class AlbumSectionsTest {
    @get:Rule val compose = createComposeRule()
    private val album = VirtualAlbum("album-id", "Urlaub", setOf("photo"), 0, 0)
    private val photo = GalleryMedia("photo", Uri.EMPTY, "Foto.jpg", "Kamera", 0)

    @Test fun sectionsCanBeHiddenAndCollapsedAndRememberTheirState() {
        var hidden by mutableStateOf(setOf("shortcuts"))
        var collapsed by mutableStateOf(emptySet<String>())
        compose.setContent { MaterialTheme { AlbumsScreen(listOf(album), listOf(photo), false, null, false, {}, {}, {}, { _, _ -> }, {},
            onFavorites = {}, hiddenSections = hidden, collapsedSections = collapsed, onCollapsed = { collapsed = it }) } }
        compose.onNodeWithText("Schnellzugriff").assertDoesNotExist()
        compose.onNodeWithText("Urlaub").assertExists()
        compose.onNodeWithText("Eigene Alben").performClick()
        compose.runOnIdle { assertEquals(setOf("albums"), collapsed) }
        compose.onNodeWithText("Urlaub").assertDoesNotExist()
        compose.onNodeWithText("Eigene Alben").performClick()
        compose.onNodeWithText("Urlaub").assertExists()
        compose.runOnIdle { hidden = setOf("albums") }
        compose.onNodeWithText("Eigene Alben").assertDoesNotExist()
        compose.onNodeWithText("Urlaub").assertDoesNotExist()
        compose.onNodeWithText("Schnellzugriff").assertExists()
    }

    // Zugeklappte eigene Alben dürfen bei „Alle auswählen“ nicht mitkommen, sonst entfernt „Entfernen“ unsichtbare Alben
    @Test fun selectAllOnlyTakesWhatIsShown() {
        val beach = GalleryMedia("beach", Uri.EMPTY, "Strand.jpg", "Strand", 0)
        compose.setContent { MaterialTheme { AlbumsScreen(listOf(album), listOf(photo, beach), false, null, false, {}, {}, {}, { _, _ -> }, {},
            onFavorites = {}, collapsedSections = setOf("albums")) } }
        compose.onNodeWithContentDescription("Albumvorschau Kamera").performTouchInput { longClick() }
        compose.onNodeWithText("1 ausgewählt").assertExists()
        compose.onNodeWithText("Alle auswählen").performClick()
        compose.onNodeWithText("2 ausgewählt").assertExists()
        compose.onNodeWithText("Album entfernen").assertDoesNotExist()
    }
}
