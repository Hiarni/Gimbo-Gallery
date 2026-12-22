package de.luma.gallery.ui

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
class ShortcutEditorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reorderingSkipsDeletedAlbumsAndPinningAppendsOwnAlbums() {
        var keys by mutableStateOf(listOf("favorites", "album:gone", "trash"))
        val albums = listOf(VirtualAlbum("a1", "Urlaub", emptySet(), 0, 0))
        compose.setContent { MaterialTheme { ShortcutEditor(keys, albums) { keys = it } } }
        compose.onNodeWithContentDescription("Nach unten: Favoriten").performClick()
        compose.runOnIdle { assertEquals(listOf("trash", "favorites"), keys) }
        compose.onNodeWithContentDescription("Nach unten: Favoriten").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Urlaub").performClick()
        compose.runOnIdle { assertEquals(listOf("trash", "favorites", "album:a1"), keys) }
        compose.onNodeWithContentDescription("Papierkorb").performClick()
        compose.runOnIdle { assertEquals(listOf("favorites", "album:a1"), keys) }
    }
    // Alben noch nicht geladen: ihre Kachel bleibt gespeichert, Verschieben tauscht nur mit sichtbaren Nachbarn
    @Test fun reorderingWhileAlbumsLoadSwapsVisibleNeighboursAndKeepsTheAlbum() {
        var keys by mutableStateOf(listOf("favorites", "album:a1", "trash"))
        compose.setContent { MaterialTheme { ShortcutEditor(keys, emptyList()) { keys = it } } }
        compose.onNodeWithContentDescription("Nach unten: Favoriten").performClick()
        compose.runOnIdle { assertEquals(listOf("trash", "album:a1", "favorites"), keys) }
        compose.onNodeWithContentDescription("Nach unten: Favoriten").assertIsNotEnabled()
    }
}
