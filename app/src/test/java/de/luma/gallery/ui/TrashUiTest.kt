package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.ui.test.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.luma.gallery.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class TrashUiTest {
    @get:Rule val compose = activityRule()
    private val photo = GalleryMedia("1", Uri.EMPTY, "Foto.jpg", "Urlaub", 0)
    private val video = GalleryMedia("2", Uri.EMPTY, "Video.mp4", "Urlaub", 0, true)

    private fun hold(name: String) = compose.onNodeWithContentDescription(name, substring = true).performTouchInput { longClick() }

    @Test fun tapOpensAndHoldingSelectsTheChosenMedia() {
        var requested: PendingMediaAction? = null; var opened: GalleryMedia? = null
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(video), TrashMedia(photo)), false, null,
            false, true, false, {}, {}, {}, { action, items -> requested = PendingMediaAction(action, items) }, onOpen = { opened = it }) } }
        // Ohne Auswahl gibt es unten keine Knöpfe
        compose.onNodeWithText("Zurückholen").assertDoesNotExist()
        compose.onNodeWithContentDescription("Foto.jpg", substring = true).performClick()
        compose.runOnIdle { assertEquals(photo, opened); opened = null }
        hold("Foto.jpg")
        compose.onNodeWithText("1 ausgewählt").assertExists()
        compose.onNodeWithText("Zurückholen").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.RESTORE, listOf(photo)), requested) }
        // Mit Auswahl schaltet Antippen um, statt zu öffnen
        compose.onNodeWithContentDescription("Video.mp4", substring = true).performClick()
        compose.onNodeWithText("2 ausgewählt").assertExists()
        compose.onNodeWithText("Löschen").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.DELETE, listOf(photo, video)), requested); assertNull(opened) }
    }

    @Test fun emptyingAndRestoringAllCoverMoreThanOneSelectionLimit() {
        val many = (1..450).map { TrashMedia(photo.copy(id = "$it", name = "f$it.jpg")) }
        var requested: PendingMediaAction? = null
        compose.setContent { MaterialTheme { TrashScreen(many, false, null, false, true, false, {}, {}, {}, { action, items -> requested = PendingMediaAction(action, items) }) } }
        compose.onNodeWithText("Leeren").performClick()
        compose.runOnIdle { assertEquals(MediaAction.DELETE, requested?.action); assertEquals(450, requested?.items?.size) }
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Alle wiederherstellen").performClick()
        compose.runOnIdle { assertEquals(MediaAction.RESTORE, requested?.action); assertEquals(450, requested?.items?.size) }
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Alle auswählen").performClick()
        compose.onNodeWithText("450 ausgewählt").assertExists()
    }

    @Test fun mediaThatExpiresSoonFormsItsOwnGroup() {
        val now = System.currentTimeMillis()
        val items = listOf(TrashMedia(photo, now + 2 * 86_400_000L), TrashMedia(video, now + 20 * 86_400_000L))
        var sort by mutableStateOf(TrashSort.EXPIRES)
        compose.setContent { MaterialTheme { TrashScreen(items, false, null, false, true, false, {}, {}, {}, { _, _ -> }, sort = sort) } }
        compose.onNodeWithText("Läuft bald ab").assertExists(); compose.onNodeWithText("Später").assertExists()
        compose.runOnIdle { sort = TrashSort.LARGEST }
        compose.onNodeWithText("Später").assertDoesNotExist()
        assertTrue(expiresSoon(now + 3 * 86_400_000L, now)); assertFalse(expiresSoon(now + 3 * 86_400_000L + 1, now)); assertFalse(expiresSoon(null, now))
    }

    @Test fun overdueMediaIsOfferedInsideTheTrashInsteadOfAtStart() {
        val item = GalleryMedia("content://media/external/images/media/7", Uri.parse("content://media/external/images/media/7"), "alt.jpg", "A", 0)
        de.luma.gallery.data.TrashRetention(compose.activity).record(listOf(item), 1, System.currentTimeMillis() - 2 * 86_400_000L)
        var requested: PendingMediaAction? = null; var period = 0
        var days by mutableStateOf(7)
        var items by mutableStateOf(listOf(TrashMedia(item), TrashMedia(photo)))
        compose.setContent { MaterialTheme { TrashScreen(items, false, null, false, true, false, {}, {}, {}, { a, i -> requested = PendingMediaAction(a, i) }, days = days, onPeriod = { period++ }) } }
        compose.onNodeWithText("1 Medium ist länger hier als deine Frist.").assertExists()
        compose.onNodeWithText("Endgültig löschen").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.DELETE, listOf(item)), requested); items = listOf(TrashMedia(photo)) }
        compose.onNodeWithText("Nach 7 Tagen erinnert", substring = true).assertExists()
        compose.runOnIdle { days = 30 }
        compose.onNodeWithText("Bleibt bis zu 30 Tage", substring = true).assertExists()
        compose.onNodeWithText("Frist ändern").performClick()
        compose.runOnIdle { assertEquals(1, period) }
    }

    @Test fun viewerActsOnTheShownMediumAndClosesAfterTheLastOne() {
        var requested: PendingMediaAction? = null; var closed = 0
        var items by mutableStateOf(listOf(TrashMedia(photo), TrashMedia(photo.copy(id = "3", name = "G.jpg"))))
        compose.setContent { MaterialTheme { TrashViewer(items, "3", TrashSort.EXPIRES, false, false, false, { closed++ }) { a, i -> requested = PendingMediaAction(a, i) } } }
        compose.onNodeWithText("G.jpg").assertExists(); compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithTag("trash_pager").performTouchInput { swipeRight() }
        compose.onNodeWithText("Foto.jpg").assertExists()
        compose.onNodeWithText("Zurückholen").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.RESTORE, listOf(photo)), requested); items = items.drop(1) }
        compose.onNodeWithText("G.jpg").assertExists(); compose.runOnIdle { assertEquals(0, closed); items = emptyList() }
        compose.runOnIdle { assertEquals(1, closed) }
    }

    @Test fun backClearsTheSelectionAndAReloadKeepsIt() {
        var items by mutableStateOf(listOf(TrashMedia(video), TrashMedia(photo)))
        compose.setContent { MaterialTheme { TrashScreen(items, false, null, false, true, false, {}, {}, {}, { _, _ -> }) } }
        hold("Foto.jpg")
        // Nach Prozessende ist die Liste kurz leer, bevor sie neu lädt
        compose.runOnIdle { items = emptyList() }
        compose.runOnIdle { items = listOf(TrashMedia(video), TrashMedia(photo)) }
        compose.onNodeWithText("1 ausgewählt").assertExists()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Leeren").assertExists()
        assertFalse(compose.activity.isFinishing)
    }

    @Test fun theCrossClearsTheSelection() {
        var shown by mutableStateOf(true)
        compose.setContent { MaterialTheme {
            // Wie in der App: der Papierkorb behält seinen Zustand, während er geschlossen ist
            val holder=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            if (shown) holder.SaveableStateProvider("trash") { TrashScreen(listOf(TrashMedia(video), TrashMedia(photo)), false, null, false, true, false, { shown = false }, {}, {}, { _, _ -> }) }
        } }
        hold("Foto.jpg")
        compose.onNodeWithText("1 ausgewählt").assertExists()
        compose.onNodeWithContentDescription("Auswahl aufheben").performClick()
        compose.onNodeWithText("1 ausgewählt").assertDoesNotExist()
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.runOnIdle { assertFalse(shown); shown = true }
        compose.onNodeWithText("1 ausgewählt").assertDoesNotExist()
        compose.onNodeWithText("Leeren").assertExists()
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
        compose.onNodeWithText("Einzeln prüfen").performClick()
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
        compose.onNodeWithContentDescription("Ansicht").assertIsDisplayed()
    }

    @Test fun viewMenuSwitchesToListAndSortOrder() {
        var view: Pair<Int, TrashSort>? = null
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, true, false,
            {}, {}, {}, { _, _ -> }, onView = { c, s -> view = c to s }) } }
        compose.onNodeWithContentDescription("Ansicht").performClick()
        compose.onNodeWithText("Liste").performClick()
        compose.runOnIdle { assertEquals(1 to TrashSort.EXPIRES, view) }
        compose.onNodeWithContentDescription("Ansicht").performClick()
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
        compose.onNodeWithText("2 Medien in den Papierkorb?").assertExists()
        compose.onNodeWithText("Einzeln prüfen").performClick()
        compose.onNodeWithContentDescription("Medium 1 von 2",substring=true).performClick()
        compose.onNodeWithText("1 Medium").assertExists()
        compose.onNodeWithText("In den Papierkorb").performClick()
        compose.runOnIdle {assertEquals(listOf(video),result)}
    }
    @Test fun aCompletelyDeselectedPreviewDisablesDestructiveConfirmation() {
        var confirmed=false
        compose.setContent {MaterialTheme {MediaActionDialog(PendingMediaAction(MediaAction.DELETE,listOf(photo,video)),{}, {confirmed=true})}}
        compose.onNodeWithText("Einzeln prüfen").performClick()
        compose.onNodeWithContentDescription("Medium 1 von 2",substring=true).performClick()
        compose.onNodeWithTag("confirm_pager").performTouchInput { swipeLeft() }
        compose.onNodeWithContentDescription("Medium 2 von 2",substring=true).performClick()
        compose.onNodeWithText("Endgültig löschen").assertIsNotEnabled()
        compose.runOnIdle {assertFalse(confirmed)}
    }

    @Test fun irreversibleDeleteNeedsExplicitConfirmationAndCancelDoesNothing() {
        var confirmed = 0; var dismissed = 0
        compose.setContent { MaterialTheme { MediaActionDialog(PendingMediaAction(MediaAction.DELETE, listOf(photo)),
            { dismissed++ }, { confirmed++ }) } }
        compose.onNodeWithText("1 Medium endgültig löschen?").assertExists()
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
        compose.onNodeWithText("Leeren").assertDoesNotExist()
    }

    @Test fun android10DisplaysUnsupportedStateWithoutDeleteControls() {
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, false, false,
            {}, {}, {}, { _, _ -> fail("Unsupported action") }) } }
        compose.onNodeWithText("Ab Android 11 verfügbar").assertExists()
        compose.onNodeWithText("Leeren").assertDoesNotExist()
    }

    @Test fun pendingSystemActionPreventsRepeatedRequests() {
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, true, true,
            {}, {}, {}, { _, _ -> fail("Repeated request") }) } }
        compose.onNodeWithText("Leeren").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Alle auswählen").assertIsNotEnabled()
        compose.onNodeWithText("Alle wiederherstellen").assertIsNotEnabled()
    }

    @Config(qualifiers = "de-w320dp-h640dp")
    @Test fun narrowScreensKeepEmptyingInTheMenu() {
        var requested: PendingMediaAction? = null
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), false, null, false, true, false, {}, {}, {}, { a, i -> requested = PendingMediaAction(a, i) }) } }
        compose.onNodeWithText("Leeren").assertDoesNotExist()
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Ansicht").performClick()
        compose.onNodeWithText("Liste").assertExists()
        compose.onNodeWithText("Liste").performClick()
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Papierkorb leeren").performClick()
        compose.runOnIdle { assertEquals(PendingMediaAction(MediaAction.DELETE, listOf(photo)), requested) }
    }

    @Test fun confirmationNamesCountAndFreedSpace() {
        compose.setContent { MaterialTheme { MediaActionDialog(PendingMediaAction(MediaAction.DELETE, listOf(photo.copy(size = 2_000_000), video.copy(size = 3_000_000))), {}, {}) } }
        compose.onNodeWithText("2 Medien endgültig löschen?").assertExists()
        compose.onNodeWithText("werden frei", substring = true).assertExists()
        compose.onNodeWithText("2 endgültig löschen").assertIsEnabled()
        val strings = de.luma.gallery.localization.localizedResources(compose.activity)
        assertEquals("2 Medien im Papierkorb · 5,0 MB", mediaActionMessage(compose.activity, strings, MediaAction.TRASH, 2, 5_000_000, false).replace('\u00a0', ' '))
        assertEquals("1 Medium endgültig gelöscht · 5,0 MB frei. Der Rest ist unverändert.", mediaActionMessage(compose.activity, strings, MediaAction.DELETE, 1, 5_000_000, true).replace('\u00a0', ' '))
        assertEquals("3 Medien wiederhergestellt", mediaActionMessage(compose.activity, strings, MediaAction.RESTORE, 3, 5_000_000, false))
    }

    private fun entry(name: String, mime: String = "application/pdf") = de.luma.gallery.data.DocumentEntry(Uri.parse("content://docs/$name"), name, mime, 0, 1)

    @Test fun folderDeletionUsesTheTrashAndOtherFilesNeedTheirOwnTick() {
        val plan = de.luma.gallery.data.DeletePlan(entry("Urlaub", android.provider.DocumentsContract.Document.MIME_TYPE_DIR), listOf(photo, video), listOf(entry("a.pdf"), entry("b.jpg")), 1, 0, true)
        val trashed = mutableListOf<Boolean>(); var forever = 0
        compose.setContent { MaterialTheme { DeleteEntrySheet("Urlaub", true, plan, true, {}, { trashed += it }, { forever++ }) } }
        compose.onNodeWithText("2 Fotos und Videos kommen in den Papierkorb", substring = true).assertExists()
        compose.onNodeWithText("Darunter 1 Foto oder Video", substring = true).assertExists()
        compose.onNodeWithText("In den Papierkorb").performClick()
        compose.onNodeWithText("Auch 2 andere Dateien endgültig löschen").performClick()
        compose.onNodeWithText("In den Papierkorb").performClick()
        compose.runOnIdle { assertEquals(listOf(false, true), trashed); assertEquals(0, forever) }
        compose.onNodeWithText("Stattdessen endgültig löschen").performClick()
        compose.onNodeWithText("Der Ordner und 4 Dateien darin werden gelöscht.", substring = true).assertExists()
        compose.onNodeWithText("Endgültig löschen").performClick()
        compose.runOnIdle { assertEquals(1, forever) }
    }

    @Test fun withoutTrashTheSheetSaysSoAndWarnsAboutTrashedFilesInside() {
        val plan = de.luma.gallery.data.DeletePlan(entry("Stick", android.provider.DocumentsContract.Document.MIME_TYPE_DIR), others = listOf(entry("a.pdf")), trashed = 3)
        compose.setContent { MaterialTheme { DeleteEntrySheet("Stick", true, plan, true, {}, { fail("no trash") }, {}) } }
        compose.onNodeWithText("An diesem Speicherort gibt es keinen Papierkorb.", substring = true).assertExists()
        compose.onNodeWithText("Auch 3 Dateien aus dem Papierkorb", substring = true).assertExists()
        compose.onNodeWithText("In den Papierkorb").assertDoesNotExist()
    }

    @Test fun theLargeViewLeavesWhenTheTrashStaysEmptyAfterLoading() {
        var closed = 0; var loading by mutableStateOf(false)
        compose.setContent { MaterialTheme { TrashViewer(emptyList(), "3", TrashSort.EXPIRES, false, false, loading, { closed++ }) { _, _ -> } } }
        compose.waitForIdle(); assertEquals("noch nicht geladen", 0, closed)
        compose.runOnIdle { loading = true }; compose.waitForIdle(); assertEquals(0, closed)
        compose.runOnIdle { loading = false }; compose.waitForIdle(); assertEquals(1, closed)
    }

    // Nach dem Zurückholen eines vergrößerten Fotos rückt ein Video nach: Wischen muss weiter blättern
    @Test fun aZoomedPhotoThatLeavesDoesNotLockThePager() {
        // Lesbares Bild: ein nicht ladbares zeigt nur Text und lässt sich nicht vergrößern
        val bitmap = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888)
        val bytes = java.io.ByteArrayOutputStream().apply { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, this) }.toByteArray(); bitmap.recycle()
        val provider = de.luma.gallery.data.DocumentToolsTest.TestProvider().apply {
            attachInfo(org.robolectric.RuntimeEnvironment.getApplication(), android.content.pm.ProviderInfo().apply { authority = "luma.test.docs"; exported = true; grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS; writePermission = android.Manifest.permission.MANAGE_DOCUMENTS })
            add("bild", "root", "bild.png", bytes) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("luma.test.docs", provider)
        val uri = android.provider.DocumentsContract.buildDocumentUriUsingTree(android.provider.DocumentsContract.buildTreeDocumentUri("luma.test.docs", "root"), "bild")
        val items = listOf(photo.copy(uri = uri, size = 3), video.copy(size = 2), photo.copy(id = "3", uri = uri, name = "Letztes.jpg", size = 1)).map { TrashMedia(it) }
        var shown by mutableStateOf(items)
        compose.setContent { MaterialTheme { TrashViewer(shown, "1", TrashSort.LARGEST, false, false, false, {}) { _, _ -> } } }
        compose.onNodeWithText("1 / 3").assertExists()
        compose.onNodeWithTag("trash_pager").performTouchInput { doubleClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("trash_pager").performTouchInput { swipeLeft() }
        compose.onNodeWithText("1 / 3").assertExists() // vergrößert gehört das Wischen dem Foto
        compose.runOnIdle { shown = items.drop(1) }
        compose.onNodeWithText("1 / 2").assertExists()
        compose.onNodeWithTag("trash_pager").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("2 / 2").assertExists()
    }

    @Test fun reloadingKeepsTheHeaderAndTheMenu() {
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(photo)), true, null, false, true, false, {}, {}, {}, { _, _ -> }) } }
        // Sichtbar, aber gesperrt: die alte Liste kann eben zurückgeholte Fotos nennen
        compose.onNodeWithText("Leeren").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Alle wiederherstellen").assertIsNotEnabled()
    }

    // Hinblättern: das fehlende Vorschaubild eines Videos sagt nichts darüber, ob es sich abspielen lässt
    @Test fun aVideoWithoutPreviewIsNotCalledUnavailable() {
        compose.setContent { MaterialTheme { TrashViewer(listOf(photo.copy(size = 2), video.copy(size = 1)).map { TrashMedia(it) }, photo.id, TrashSort.LARGEST, false, false, false, {}) { _, _ -> } } }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Dieses Medium lässt sich nicht anzeigen.").fetchSemanticsNodes().size == 1 }
        // Halb hinübergezogen und gehalten: beide Seiten sind zu sehen, das Video hat noch keinen Player
        compose.onNodeWithTag("trash_pager").performTouchInput { down(center); repeat(8) { moveBy(androidx.compose.ui.geometry.Offset(-width / 20f, 0f)) } }
        val end = System.currentTimeMillis() + 1_500
        while (System.currentTimeMillis() < end) { compose.waitForIdle(); Thread.sleep(50) }
        compose.onAllNodesWithText("Dieses Medium lässt sich nicht anzeigen.").assertCountEquals(1)
        compose.onNodeWithTag("trash_pager").performTouchInput { up() }
    }

    @Test fun overdueAndSelectedMediaWaitForAFreshListToo() {
        val item = GalleryMedia("content://media/external/images/media/8", Uri.parse("content://media/external/images/media/8"), "alt.jpg", "A", 0)
        de.luma.gallery.data.TrashRetention(compose.activity).record(listOf(item), 1, System.currentTimeMillis() - 2 * 86_400_000L)
        var loading by mutableStateOf(true)
        compose.setContent { MaterialTheme { TrashScreen(listOf(TrashMedia(item)), loading, null, false, true, false, {}, {}, {}, { _, _ -> }, days = 7) } }
        compose.onNodeWithText("Endgültig löschen").assertIsNotEnabled()
        hold("alt.jpg")
        compose.onNodeWithText("Zurückholen").assertIsNotEnabled(); compose.onNodeWithText("Löschen").assertIsNotEnabled()
        compose.runOnIdle { loading = false }
        compose.onNodeWithText("Zurückholen").assertIsEnabled(); compose.onNodeWithText("Löschen").assertIsEnabled()
    }

    @Test fun limitedAccessAndHugeFoldersAreNamedBeforeDeleting() {
        var plan by mutableStateOf(de.luma.gallery.data.DeletePlan(entry("Urlaub", android.provider.DocumentsContract.Document.MIME_TYPE_DIR), listOf(photo), trashHere = true, hidden = 2)); var useTrash by mutableStateOf(true)
        compose.setContent { MaterialTheme { DeleteEntrySheet("Urlaub", true, plan, useTrash, {}, {}, {}) } }
        compose.onNodeWithText("2 Fotos und Videos bleiben im Ordner", substring = true).assertExists()
        compose.runOnIdle { plan = plan.copy(media = emptyList()) }
        compose.onNodeWithText("Mit vollem Zugriff", substring = true).assertExists()
        // Papierkorb abgeschaltet: nicht mit ihm werben
        compose.runOnIdle { useTrash = false }
        compose.onNodeWithText("Mit vollem Zugriff", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Der Ordner ist leer.", substring = true).assertDoesNotExist()
        compose.runOnIdle { plan = plan.copy(hidden = 0, complete = false) }
        compose.onNodeWithText("Der Ordner ist zu groß", substring = true).assertExists()
        compose.onNodeWithText("Der Ordner ist leer.", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Endgültig löschen").assertExists()
    }

    @Test fun undoAlwaysBelongsToTheLatestAction() = kotlinx.coroutines.runBlocking {
        val host = SnackbarHostState()
        val first = async { host.showLatest("A", "Rückgängig") }; yield()
        assertEquals("A", host.currentSnackbarData?.visuals?.message)
        val second = async { host.showLatest("B", "Rückgängig") }
        assertEquals(SnackbarResult.Dismissed, first.await()); yield()
        assertEquals("B", host.currentSnackbarData?.visuals?.message)
        host.currentSnackbarData!!.performAction(); assertEquals(SnackbarResult.ActionPerformed, second.await())
    }

    @Test fun aLostMultiPartRequestIsReported() {
        assertTrue(mediaActionCutShort(true, false, 5000)); assertFalse(mediaActionCutShort(true, false, 2000))
        assertTrue(mediaActionCutShort(true, false, 3, 2)); assertFalse(mediaActionCutShort(true, true, 3, 2))
        assertFalse(mediaActionCutShort(true, true, 5000)); assertFalse(mediaActionCutShort(false, false, 5000))
    }
}
