package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class TrashUiTest {
    @get:Rule val compose = createComposeRule()
    private val photo = GalleryMedia("1", Uri.EMPTY, "Foto.jpg", "Urlaub", 0)
    private val video = GalleryMedia("2", Uri.EMPTY, "Video.mp4", "Urlaub", 0, true)

    @Test fun selectionTargetsChosenMediaAndWithoutSelectionActsOnAll() {
        var requested: PendingMediaAction? = null
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(video), TrashMedia(photo)), false, null,
            false, true, false, {}, {}, {}, { action, items -> requested = PendingMediaAction(action, items) }) } }
        compose.onNodeWithText("Alle wiederherstellen").assertIsEnabled()
        compose.onNodeWithContentDescription("Foto.jpg", substring = true).performClick()
        compose.onNodeWithText("1 von 2 ausgewählt").assertExists()
        compose.onNodeWithText("Wiederherstellen").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.RESTORE, listOf(photo)), requested) }
        compose.onNodeWithText("Auswahl aufheben").performClick()
        compose.onNodeWithText("Papierkorb leeren").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.DELETE, listOf(photo, video)), requested) }
    }

    @Test fun viewMenuSwitchesToListAndSortOrder() {
        var view: Pair<Int, TrashSort>? = null
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, true, false,
            {}, {}, {}, { _, _ -> }, onView = { c, s -> view = c to s }) } }
        compose.onNodeWithContentDescription("Ansicht").performClick()
        compose.onNodeWithText("Liste").performClick()
        compose.runOnIdle { assertEquals(1 to TrashSort.EXPIRES, view) }
        compose.onNodeWithContentDescription("Sortieren", substring = true).performClick()
        compose.onNodeWithText("Größte zuerst").performClick()
        compose.runOnIdle { assertEquals(3 to TrashSort.LARGEST, view) }
    }

    @Test fun listViewShowsNamesAndDaysLeft() {
        val soon = System.currentTimeMillis() + 2 * 86_400_000L - 1000
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo, soon)), false, null, false, true, false,
            {}, {}, {}, { _, _ -> }, columns = 1) } }
        compose.onNodeWithText("Foto.jpg").assertExists()
        compose.onNodeWithText("Android-Frist", substring = true).assertExists()
    }

    @Test fun gridBadgeCountsRemainingDays() {
        val soon = System.currentTimeMillis() + 2 * 86_400_000L - 1000
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo, soon)), false, null, false, true, false,
            {}, {}, {}, { _, _ -> }) } }
        compose.onNodeWithContentDescription("Foto.jpg, noch 2 Tage").assertExists()
    }

    @Test fun sortingUsesTheEarlierDeadlineAndKeepsUnknownLast() {
        val a = TrashMedia(photo.copy(id = "a", name = "a.jpg", size = 5), 300L)
        val b = TrashMedia(photo.copy(id = "b", name = "b.jpg", size = 9), null)
        val c = TrashMedia(photo.copy(id = "c", name = "c.jpg", size = 1), 900L)
        val app = mapOf("c" to 100L)
        val due = { t: TrashMedia -> trashDue(t, app[t.media.id]) }
        assertEquals(listOf("c", "a", "b"), sortTrash(listOf(a, b, c), TrashSort.EXPIRES, due).map { it.media.id })
        assertEquals(listOf("a", "c", "b"), sortTrash(listOf(a, b, c), TrashSort.RECENT, due).map { it.media.id })
        assertEquals(listOf("b", "a", "c"), sortTrash(listOf(a, b, c), TrashSort.LARGEST, due).map { it.media.id })
    }

    @Test fun deletionPreviewLetsUsersReconsiderAndOnlyConfirmsRemainingItems() {
        var result=emptyList<GalleryMedia>()
        compose.setContent {MaterialTheme {MediaActionDialog(PendingMediaAction(MediaAction.TRASH,listOf(photo,video)),{}, {result=it})}}
        compose.onNodeWithContentDescription("Medium 1 von 2",substring=true).performClick()
        compose.onNodeWithText("1 Medium").assertExists()
        compose.onNodeWithText("In den Papierkorb").performClick()
        compose.runOnIdle {assertEquals(listOf(video),result)}
    }
    @Test fun aCompletelyDeselectedPreviewDisablesDestructiveConfirmation() {
        var confirmed=false
        compose.setContent {MaterialTheme {MediaActionDialog(PendingMediaAction(MediaAction.DELETE,listOf(photo)),{}, {confirmed=true})}}
        compose.onNodeWithContentDescription("Medium 1 von 1",substring=true).performClick()
        compose.onNodeWithText("Endgültig löschen").assertIsNotEnabled()
        compose.runOnIdle {assertFalse(confirmed)}
    }

    @Test fun irreversibleDeleteNeedsExplicitConfirmationAndCancelDoesNothing() {
        var confirmed = 0; var dismissed = 0
        compose.setContent { MaterialTheme { MediaActionDialog(PendingMediaAction(MediaAction.DELETE, listOf(photo)),
            { dismissed++ }, { confirmed++ }) } }
        compose.onNodeWithContentDescription("Medium 1 von 1",substring=true).assertExists()
        compose.runOnIdle { assertEquals(0, confirmed) }
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertEquals(1, dismissed); assertEquals(0, confirmed) }
        compose.onNodeWithText("Endgültig löschen").performClick()
        compose.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test fun missingAccessIsNotPresentedAsKnownEmptySystemTrash() {
        var access = 0
        compose.setContent { MaterialTheme { TrashScreen(emptyList(), false, null, true, true, false,
            {}, {}, { access++ }, { _, _ -> }) } }
        compose.onNodeWithText("Keine Einträge sichtbar").assertExists()
        compose.onNodeWithText("Medienzugriff verwalten").performClick()
        compose.runOnIdle { assertEquals(1, access) }
        compose.onNodeWithText("Alle wiederherstellen").assertDoesNotExist()
        compose.onNodeWithText("Papierkorb leeren").assertDoesNotExist()
    }

    @Test fun android10DisplaysUnsupportedStateWithoutDeleteControls() {
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, false, false,
            {}, {}, {}, { _, _ -> fail("Unsupported action") }) } }
        compose.onNodeWithText("Ab Android 11 verfügbar").assertExists()
        compose.onNodeWithText("Papierkorb leeren").assertDoesNotExist()
    }

    @Test fun pendingSystemActionPreventsRepeatedRequests() {
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, true, true,
            {}, {}, {}, { _, _ -> fail("Repeated request") }) } }
        compose.onNodeWithText("Alle auswählen").assertIsNotEnabled()
        compose.onNodeWithText("Alle wiederherstellen").assertIsNotEnabled()
        compose.onNodeWithText("Papierkorb leeren").assertIsNotEnabled()
    }
}
