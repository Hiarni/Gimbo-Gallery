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
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class AlbumSortCoverTest {
    @get:Rule val compose = createComposeRule()
    private val media = listOf(
        GalleryMedia("p1", Uri.EMPTY, "K1.jpg", "Kamera", 100), GalleryMedia("p2", Uri.EMPTY, "K2.jpg", "Kamera", 300),
        GalleryMedia("p3", Uri.EMPTY, "U1.jpg", "Urlaub", 200), GalleryMedia("p4", Uri.EMPTY, "U2.jpg", "Urlaub", 50),
        GalleryMedia("p5", Uri.EMPTY, "Z1.jpg", "Zoo", 400))
    // Alpha: neuestes 100, ein Medium; Beta: neuestes 300, drei Medien; Gamma: neuestes 400, zwei Medien
    private val albums = listOf(VirtualAlbum("alpha", "Alpha", setOf("p1"), 0, 0),
        VirtualAlbum("beta", "Beta", setOf("p2", "p3", "p4"), 0, 0), VirtualAlbum("gamma", "Gamma", setOf("p5", "p1"), 0, 0))
    private val names = Comparator<String> { a, b -> a.compareTo(b, true) }

    private fun cards(sort: AlbumSort, order: List<String> = emptyList()) =
        sortAlbumCards(albums.map { a -> AlbumCard("virtual:${a.id}", a.id, a.name, media.filter { it.id in a.mediaIds }) }, sort, order, names).map { it.id }

    @Test fun eachSortOrdersAlbumsAsLabelled() {
        assertEquals(listOf("gamma", "beta", "alpha"), cards(AlbumSort.NEWEST))
        assertEquals(listOf("alpha", "beta", "gamma"), cards(AlbumSort.NAME))
        assertEquals(listOf("beta", "gamma", "alpha"), cards(AlbumSort.COUNT))
        // Eigene Reihenfolge; nicht eingeordnete Alben folgen nach Namen
        assertEquals(listOf("gamma", "alpha", "beta"), cards(AlbumSort.MANUAL, listOf("virtual:gamma", "virtual:missing")))
    }

    @Test fun manualOrderKeepsLegacyFolderNamesAndHiddenFolders() {
        val kamera = AlbumCard("folder:primary/DCIM/Kamera", "primary/DCIM/Kamera", "Kamera", media.take(2), folderName = "Kamera", legacyKey = "folder:Kamera")
        val urlaub = AlbumCard("folder:primary/Urlaub", "primary/Urlaub", "Urlaub", media.subList(2, 4), folderName = "Urlaub", legacyKey = "folder:Urlaub")
        assertEquals(listOf(urlaub, kamera), sortAlbumCards(listOf(kamera, urlaub), AlbumSort.MANUAL, listOf("folder:Urlaub", "folder:Kamera"), names))
        val moved = moveAlbumCard(emptyList(), listOf(urlaub, kamera), kamera.key, -1, listOf("folder:Urlaub", "folder:Kamera", "folder:archived/Alt", "virtual:deleted"))
        assertEquals(listOf(kamera.key, urlaub.key, "folder:archived/Alt"), moved)
        assertNull(moveAlbumCard(emptyList(), listOf(urlaub, kamera), urlaub.key, -1, emptyList()))
    }

    @Test fun chosenCoverFallsBackToNewestWhenTheMediumIsGone() {
        assertEquals("p2", albumCover(media.take(2), null)?.id)
        assertEquals("p1", albumCover(media.take(2), "p1")?.id)
        assertEquals("p2", albumCover(media.take(2), "removed")?.id)
        assertNull(albumCover(emptyList(), "p1"))
    }

    private fun position(key: String) = compose.onNodeWithTag("album:$key", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private fun shownAlbums() = albums.map { "virtual:${it.id}" }.sortedWith(compareBy({ position(it).top }, { position(it).left })).map { it.removePrefix("virtual:") }
    private fun assertCard(id: String, name: String, cover: String) {
        compose.onNode(hasTestTag("album_cover:$cover") and hasAnyAncestor(hasTestTag("album:virtual:$id")), useUnmergedTree = true).assertExists()
        compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("album:virtual:$id")), useUnmergedTree = true).assertExists()
    }

    @Test fun resortingBackAndForthKeepsEveryAlbumWithItsOwnCoverAndName() {
        var sort by mutableStateOf(AlbumSort.NAME)
        compose.setContent { MaterialTheme { AlbumsScreen(albums, media, false, null, false, {}, {}, {}, { _, _ -> }, {},
            albumSort = sort, onAlbumSort = { sort = it }, hiddenSections = setOf("shortcuts"), covers = mapOf("virtual:gamma" to "p1")) } }
        val expected = mapOf(AlbumSort.NAME to listOf("alpha", "beta", "gamma"), AlbumSort.COUNT to listOf("beta", "gamma", "alpha"), AlbumSort.NEWEST to listOf("gamma", "beta", "alpha"))
        for (next in listOf(AlbumSort.NAME, AlbumSort.COUNT, AlbumSort.NEWEST, AlbumSort.NAME, AlbumSort.COUNT)) {
            compose.runOnIdle { sort = next }
            compose.waitForIdle()
            assertEquals(expected[next], shownAlbums())
            assertCard("alpha", "Alpha", "p1"); assertCard("beta", "Beta", "p2"); assertCard("gamma", "Gamma", "p1")
        }
    }

    @Test fun sortMenuSwitchesSortAndMovingSavesTheVisibleOrderAsCustom() {
        var sort by mutableStateOf(AlbumSort.NEWEST)
        var arranged: List<String>? = null
        compose.setContent { MaterialTheme { AlbumsScreen(albums, media, false, null, false, {}, {}, {}, { _, _ -> }, {},
            albumSort = sort, onAlbumSort = { sort = it }, onArrange = { arranged = it; sort = AlbumSort.MANUAL }, hiddenSections = setOf("shortcuts")) } }
        compose.onNodeWithContentDescription("Albumaktionen für Alpha").performClick()
        compose.onNodeWithText("Nach oben").performClick()
        compose.runOnIdle {
            assertEquals(listOf("virtual:gamma", "virtual:alpha", "virtual:beta", "folder:Zoo", "folder:Kamera", "folder:Urlaub"), arranged)
            assertEquals(AlbumSort.MANUAL, sort)
        }
        compose.onNodeWithContentDescription("Alben sortieren").performClick()
        compose.onNodeWithText("Anzahl").performClick()
        compose.runOnIdle { assertEquals(AlbumSort.COUNT, sort) }
        assertEquals(listOf("beta", "gamma", "alpha"), shownAlbums())
    }

    @Test fun arrangeDialogSavesTheNewOrder() {
        var arranged: List<String>? = null
        compose.setContent { MaterialTheme { AlbumsScreen(albums, media, false, null, false, {}, {}, {}, { _, _ -> }, {},
            albumSort = AlbumSort.NAME, onArrange = { arranged = it }, hiddenSections = setOf("shortcuts")) } }
        compose.onNodeWithContentDescription("Alben sortieren").performClick()
        compose.onNodeWithText("Reihenfolge anpassen").performClick()
        compose.onNodeWithContentDescription("Nach unten: Alpha").performClick()
        compose.onNodeWithText("Speichern").performClick()
        compose.runOnIdle { assertEquals(listOf("virtual:beta", "virtual:alpha", "virtual:gamma", "folder:Kamera", "folder:Urlaub", "folder:Zoo"), arranged) }
    }

    @Test fun coverCanBeChosenAndResetToAutomatic() {
        var covers by mutableStateOf(mapOf("virtual:alpha" to "gone"))
        compose.setContent { MaterialTheme { AlbumsScreen(albums, media, false, null, false, {}, {}, {}, { _, _ -> }, {},
            albumSort = AlbumSort.NAME, hiddenSections = setOf("shortcuts"), covers = covers,
            onCover = { key, id -> covers = if (id == null) covers - key else covers + (key to id) }) } }
        assertCard("alpha", "Alpha", "p1")
        assertCard("beta", "Beta", "p2")
        compose.onNodeWithContentDescription("Albumaktionen für Beta").performClick()
        compose.onNodeWithText("Titelbild wählen").performClick()
        compose.onNodeWithContentDescription("U2.jpg").performClick()
        compose.runOnIdle { assertEquals("p4", covers["virtual:beta"]) }
        assertCard("beta", "Beta", "p4")
        compose.onNodeWithContentDescription("Albumaktionen für Beta").performClick()
        compose.onNodeWithText("Titelbild wählen").performClick()
        compose.onNodeWithContentDescription("Aktuelles Titelbild").assertExists()
        compose.onNodeWithText("Automatisch (neuestes)").performClick()
        compose.runOnIdle { assertNull(covers["virtual:beta"]) }
        assertCard("beta", "Beta", "p2")
    }
}
