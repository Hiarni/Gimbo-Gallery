package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()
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

    @Test fun backClearsTheSelectionAndAReloadKeepsIt() {
        var items by mutableStateOf(listOf(TrashMedia(video), TrashMedia(photo)))
        compose.setContent { MaterialTheme { TrashScreen(items, false, null, false, true, false, {}, {}, {}, { _, _ -> }) } }
        compose.onNodeWithContentDescription("Foto.jpg", substring = true).performClick()
        // Nach Prozessende ist die Liste kurz leer, bevor sie neu lädt
        compose.runOnIdle { items = emptyList() }
        compose.runOnIdle { items = listOf(TrashMedia(video), TrashMedia(photo)) }
        compose.onNodeWithText("1 von 2 ausgewählt").assertExists()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Papierkorb leeren").assertExists()
        assertFalse(compose.activity.isFinishing)
    }

    @Test fun leavingWithTheArrowClearsTheSelectionForTheNextVisit() {
        var shown by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            // Wie in der App: der Papierkorb behält seinen Zustand, während er geschlossen ist
            val holder=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            if (shown) holder.SaveableStateProvider("trash") { TrashScreen(listOf(TrashMedia(video), TrashMedia(photo)), false, null, false, true, false, { shown = false }, {}, {}, { _, _ -> }) }
        } }
        compose.onNodeWithContentDescription("Foto.jpg", substring = true).performClick()
        compose.onNodeWithText("1 von 2 ausgewählt").assertExists()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.runOnIdle { shown = true }
        compose.onNodeWithText("1 von 2 ausgewählt").assertDoesNotExist()
        compose.onNodeWithText("Papierkorb leeren").assertExists()
    }

    @Test fun changingTheSortShowsTheTopOfTheNewOrder() {
        val many = (1..60).map { TrashMedia(photo.copy(id = "$it", name = "f$it.jpg", size = it.toLong()), it.toLong()) }
        var sort by mutableStateOf(TrashSort.EXPIRES)
        compose.setContent { MaterialTheme { TrashScreen(many, false, null, false, true, false, {}, {}, {}, { _, _ -> }, sort = sort) } }
        compose.onNodeWithTag("trash_grid").performScrollToIndex(45)
        compose.runOnIdle { sort = TrashSort.LARGEST }
        compose.onNodeWithContentDescription("f60.jpg", substring = true).assertIsDisplayed()
    }

    @Config(qualifiers = "de-w411dp-h891dp")
    @Test fun mediaStripFollowsTheSwipedImage() {
        val many = (1..20).map { photo.copy(id = "$it", name = "f$it.jpg") }
        compose.setContent { MaterialTheme { MediaActionDialog(PendingMediaAction(MediaAction.DELETE, many), {}, {}) } }
        repeat(12) { compose.onNodeWithTag("confirm_pager").performTouchInput { swipeLeft() }; compose.waitForIdle() }
        compose.onNodeWithText("13 / 20").assertExists()
        compose.onNodeWithContentDescription("f13.jpg").assertIsDisplayed()
    }

    @Config(qualifiers = "de-w560dp-h360dp")
    @Test fun lowLandscapeHeaderKeepsMoreMenuReachableWithLargeFont() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        val many = (1..4).map { TrashMedia(photo.copy(id = "$it", name = "f$it.jpg")) }
        compose.setContent { MaterialTheme { TrashScreen(many, false, null, false, true, false, {}, {}, {}, { _, _ -> }) } }
        compose.onNodeWithContentDescription("Mehr").assertIsDisplayed()
        compose.onNodeWithContentDescription("Sortieren", substring = true).assertIsDisplayed()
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
        assertEquals(listOf("c", "a", "b"), sortTrash(listOf(a, b, c), TrashSort.RECENT, due).map { it.media.id })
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
