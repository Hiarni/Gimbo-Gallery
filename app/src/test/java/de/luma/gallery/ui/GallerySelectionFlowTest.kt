package de.luma.gallery.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import de.luma.gallery.ExternalKind
import de.luma.gallery.ExternalRequest
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*

// Auswahl darf weder unsichtbare Treffer behalten noch beim Drehen von einer Anfrage einer anderen App zurückgesetzt werden
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@OptIn(ExperimentalCoroutinesApi::class)
class GallerySelectionFlowTest {
    @get:Rule val compose = activityRule()
    private lateinit var provider: DocumentToolsTest.TestProvider
    private lateinit var database: ProjectDatabase
    private val store = ViewModelStore()
    private lateinit var vm: GalleryViewModel

    @Before fun setup() {
        de.luma.gallery.data.TestPlatform.emptyMediaStore()
        Dispatchers.setMain(android.os.Handler(android.os.Looper.getMainLooper()).asCoroutineDispatcher())
        val app = RuntimeEnvironment.getApplication()
        PermissionSetup.markDone(app)
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        provider = DocumentToolsTest.TestProvider()
        provider.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "luma.test.docs"; exported = true; grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS; writePermission = android.Manifest.permission.MANAGE_DOCUMENTS })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("luma.test.docs", provider)
        val bitmap = android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
        val bytes = java.io.ByteArrayOutputStream().apply { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, this) }.toByteArray(); bitmap.recycle()
        val tree = android.provider.DocumentsContract.buildTreeDocumentUri("luma.test.docs", "root")
        val imported = listOf("Strand", "Berge", "Stadt").map { name -> provider.add(name, "root", "$name.jpg", bytes)
            android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, name).toString() }.toSet()
        provider.add("Clip", "root", "Clip.mp4", bytes); provider.records["Clip"] = provider.records.getValue("Clip").copy(mime = "video/mp4")
        val clip = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, "Clip").toString()
        app.getSharedPreferences("luma", 0).edit().putStringSet("imports", imported + clip).commit()
        database = Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build()
        vm = GalleryViewModel(app, ProjectRepository(database))
        ViewModelProvider(store, viewModelFactory { initializer { vm } })[GalleryViewModel::class.java]
    }
    @After fun cleanup() { compose.runOnIdle { TestPlatform.clearViewModels(store, vm) }; database.close(); provider.folder.deleteRecursively(); Dispatchers.resetMain() }

    private fun loaded() = compose.waitUntil(10_000) {
        shadowOf(android.os.Looper.getMainLooper()).idle()
        !vm.state.value.loading && vm.state.value.media.size == 4
    }

    // Widget oder „Öffnen mit“ bei offenem Editor: der Editor darf nicht mit Bild B und den Bearbeitungen von A weiterlaufen
    @Test fun anImageOpenedFromOutsideClosesTheEditorInsteadOfEditingTheWrongFile() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val media = vm.state.value.media
        val first = media.first { it.name == "Strand.jpg" }; val second = media.first { it.name == "Berge.jpg" }
        compose.runOnIdle { vm.beginEditor(first) }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); vm.state.value.editor?.source?.id == first.id }
        compose.runOnIdle { vm.external.value = ExternalRequest(ExternalKind.VIEW, second) }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); vm.state.value.editor == null }
        compose.onNodeWithText("Bearbeiten").assertExists()
    }

    // Widget-Tipp in die laufende Galerie: Zurück aus der Ansicht führt in die Galerie, statt die App zu beenden
    @Test fun anImageOpenedInTheRunningGalleryReturnsToItOnBack() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val second = vm.state.value.media.first { it.name == "Berge.jpg" }
        compose.runOnIdle { vm.external.value = ExternalRequest(ExternalKind.VIEW, second, inApp = true) }
        compose.onNodeWithText("Bearbeiten").assertExists()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals(null, vm.external.value); assertFalse(compose.activity.isFinishing) }
    }

    // Widget-Tipp bei offener Collage: danach ist sie mit allen Änderungen wieder da, eine neue beginnt trotzdem frisch
    @Test fun anImageOpenedFromAWidgetKeepsTheOpenCollage() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        fun collage() {
            compose.onNodeWithContentDescription("Strand.jpg").performScrollTo().performTouchInput { longClick() }
            compose.onNodeWithContentDescription("Berge.jpg").performClick()
            compose.onNode(hasScrollToNodeAction() and hasAnyDescendant(hasText("Teilen"))).performScrollToIndex(10)
            compose.onNodeWithText("Collage erstellen").performClick()
            compose.onNodeWithText("Hauptbild").assertExists()
        }
        fun back() { compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
        collage(); compose.onNodeWithText("Hauptbild").performClick()
        val image = vm.state.value.media.first { it.name == "Stadt.jpg" }
        compose.runOnIdle { vm.external.value = ExternalRequest(ExternalKind.VIEW, image, inApp = true) }
        compose.onNodeWithText("Hauptbild").assertDoesNotExist()
        back(); compose.onNodeWithText("Hauptbild").assertExists()
        // Geändert, also fragt Zurück nach
        back(); compose.onNodeWithText("Collage verwerfen?").assertExists()
        compose.onNodeWithText("Verwerfen").performClick(); compose.onNodeWithText("Hauptbild").assertDoesNotExist()
        collage(); back(); compose.onNodeWithText("Collage verwerfen?").assertDoesNotExist()
        compose.onNodeWithText("Hauptbild").assertDoesNotExist()
    }

    // Wie im Gimbo Kalender: die Leiste bleibt in den Einstellungen stehen und führt von dort weiter
    @Test fun theBottomBarStaysInSettingsAndLeavesThem() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val tab = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        compose.onNodeWithText("Design & Farben").assertExists()
        compose.onAllNodes(tab and isSelected()).assertCountEquals(0)
        compose.onNode(tab and hasContentDescription("Alben")).performClick().assertIsSelected()
        compose.onNodeWithText("Design & Farben").assertDoesNotExist()
        // Zurück aus dem Papierkorb landet wieder in den Einstellungen
        compose.onNode(tab and hasContentDescription("Fotos")).performClick()
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Papierkorb"))
        compose.onNodeWithText("Papierkorb").performClick()
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Papierkorb öffnen"))
        compose.onNodeWithText("Papierkorb öffnen").performClick()
        compose.onNodeWithText("Design & Farben").assertDoesNotExist()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Papierkorb öffnen").assertExists()
    }

    // Quer und auf Tablets: eigener Eintrag in der seitlichen Leiste statt Zahnrad in der Kopfzeile
    @Config(qualifiers = "de-w740dp-h360dp-land")
    @Test fun theRailReachesSettingsAndEveryPageOnALowScreen() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val tab = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)
        listOf("Suche", "Einstellungen", "Fotos").forEach { compose.onNode(tab and hasText(it)).performScrollTo().assertIsDisplayed() }
        compose.onNode(tab and hasContentDescription("Einstellungen")).performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Design & Farben").assertExists()
        compose.onNode(tab and hasText("Suche")).performScrollTo().performClick()
        compose.onNodeWithText("Design & Farben").assertDoesNotExist()
    }

    // Aufgabenliste offen, Aufgabe fertig: bei der nächsten springt sie nicht von selbst wieder auf
    @Test fun theTaskListStaysClosedForTheNextTask() {
        try {
            compose.setContent { GalleryApp(vm) }
            loaded()
            fun task(open: Boolean) { compose.runOnIdle { BackupController.update(BackupSnapshot(interrupted = open)) }
                compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); vm.state.value.backupSnapshot.interrupted == open }; compose.waitForIdle() }
            val pill = hasContentDescription("Hintergrundaufgaben", substring = true) and hasClickAction()
            task(true); compose.onNode(pill).performClick(); compose.onNode(hasText("Hintergrundaufgaben") and hasAnyAncestor(isDialog())).assertExists()
            task(false); task(true)
            compose.onNode(pill).assertExists(); compose.onNode(hasText("Hintergrundaufgaben") and hasAnyAncestor(isDialog())).assertDoesNotExist()
        } finally { BackupController.update(BackupSnapshot()) }
    }

    // „Öffnen mit“ für eine Datei außerhalb der Bibliothek: Favorit und Archiv würden nur eine Wegwerf-Adresse speichern
    @Test fun aForeignFileCannotBeFavoritedOrArchived() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val foreign = vm.state.value.media.first { it.name == "Berge.jpg" }.copy(id = "content://other.app/shared/1")
        compose.runOnIdle { vm.external.value = ExternalRequest(ExternalKind.VIEW, foreign) }
        compose.onNodeWithContentDescription("Favorit").assertIsNotEnabled()
        compose.runOnIdle { assertTrue(vm.state.value.favorites.isEmpty()) }
    }

    // Auswahl für eine andere App: ein offenes Verschieben fragt nicht mitten in deren Ablauf nach dem Abschließen
    @Test fun aPickForAnotherAppDoesNotAskToFinishAMove() {
        try {
            compose.setContent { GalleryApp(vm) }
            loaded()
            compose.runOnIdle { vm.external.value = ExternalRequest(ExternalKind.PICK, mime = "image/*") }
            compose.runOnIdle { de.luma.gallery.data.TransferController.update(de.luma.gallery.data.TransferSnapshot(moveSources = vm.state.value.media.take(1))) }
            compose.runOnIdle { shadowOf(android.os.Looper.getMainLooper()).idle() }
            compose.runOnIdle { assertEquals(null, vm.mediaRequest) }
        } finally { de.luma.gallery.data.TransferController.update(de.luma.gallery.data.TransferSnapshot()) }
    }

    // Scheitert die Prüfung vor dem Löschen der Originale, wird aus dem Verschieben nicht still ein Kopieren
    @Test fun aFailedMoveCheckAsksInsteadOfKeepingTheOriginalsSilently() {
        try {
            compose.setContent { GalleryApp(vm) }
            loaded()
            compose.runOnIdle { de.luma.gallery.data.TransferController.update(de.luma.gallery.data.TransferSnapshot(moveSources = vm.state.value.media.take(1))) }
            compose.onNodeWithText("Verschieben abschließen").assertExists()
            compose.onNodeWithText("Endgültig löschen").performClick() // ohne Journal scheitert die Prüfung
            compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.onAllNodesWithText("Originale behalten?").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(1, de.luma.gallery.data.TransferController.state.value.moveSources.size)
        } finally { de.luma.gallery.data.TransferController.update(de.luma.gallery.data.TransferSnapshot()) }
    }

    // Prüfung gelingt, aber Android nimmt die Löschanfrage nicht an (Mediathek startet neu): ebenfalls fragen
    @Config(sdk = [35], qualifiers = "de")
    @Test fun aRefusedDeleteRequestAfterAMoveAsksToo() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        compose.setContent { GalleryApp(vm) }
        loaded()
        val originals = de.luma.gallery.data.GalleryOperationsTest.OriginalProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", originals)
        originals.add(1, byteArrayOf(1, 2)); provider.add("Kopie", "root", "Photo-1.jpg", byteArrayOf(1, 2))
        val tree = android.provider.DocumentsContract.buildTreeDocumentUri("luma.test.docs", "root")
        val uri = de.luma.gallery.data.GalleryOperationsTest.OriginalProvider.uri(1)
        val media = de.luma.gallery.model.GalleryMedia(uri.toString(), uri, "Photo-1.jpg", "Camera", 0, size = 2)
        val hash = hashStream(byteArrayOf(1, 2).inputStream()).sha256
        val journal = SelectionJournal(app)
        journal.write(SelectionTask(tree.toString(), true, listOf(SelectionCopy(media, android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, "Kopie").toString(), 2, hash)), waiting = true))
        try {
            compose.runOnIdle { TransferController.update(TransferSnapshot(moveSources = listOf(media))) }
            compose.onNodeWithText("Endgültig löschen").performClick()
            compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.onAllNodesWithText("Originale behalten?").fetchSemanticsNodes().isNotEmpty() }
            assertNotNull(journal.read()); assertEquals(1, TransferController.state.value.moveSources.size)
        } finally { TransferController.update(TransferSnapshot()); journal.delete(); originals.files.values.forEach { it.delete() } }
    }

    // Aus der Mediathek geteilt, ohne Standort-Freigabe: erst fragen, die geteilten Bilder warten so lange
    @Test fun sharingIntoTheVaultAsksForLocationAccessFirst() {
        val permission = android.Manifest.permission.ACCESS_MEDIA_LOCATION
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(permission)
        compose.setContent { GalleryApp(vm) }
        loaded()
        val shared = listOf(android.net.Uri.parse("content://media/external/images/media/1"))
        compose.runOnIdle { vm.vaultIncomingType = "image/jpeg"; vm.vaultIncoming.value = shared }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); shadowOf(compose.activity).lastRequestedPermission != null }
        val request = shadowOf(compose.activity).lastRequestedPermission
        assertEquals(listOf(permission), request.requestedPermissions.toList())
        assertEquals(shared, vm.vaultIncoming.value)
        compose.runOnIdle { compose.activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED)) }
        compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.onAllNodesWithText("Der Tresor braucht Zugriff auf die Standortdaten", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(vm.vaultIncoming.value.isEmpty())
    }

    // Zweite Freigabe bei offener Tresor-Ansicht: sie ersetzt die erste, deren unverschlüsselte Kopie darf nicht liegen bleiben
    @Test fun aSecondShareIntoTheVaultRemovesTheCopiesOfTheFirst() {
        val app = RuntimeEnvironment.getApplication(); de.luma.gallery.data.TestPlatform.resetFileProvider(app)
        val source = java.io.File(app.cacheDir, "geteilt.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("share.test", object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: android.net.Uri) = "image/jpeg"
            override fun openFile(uri: android.net.Uri, mode: String) = android.os.ParcelFileDescriptor.open(source, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            override fun query(u: android.net.Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
            override fun insert(u: android.net.Uri, v: android.content.ContentValues?) = null
            override fun delete(u: android.net.Uri, s: String?, a: Array<out String>?) = 0
            override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
        }.apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "share.test" }) })
        val inbox = java.io.File(app.filesDir, "vault-inbox"); inbox.deleteRecursively()
        try {
            compose.setContent { GalleryApp(vm) }
            loaded()
            fun share(name: String): String {
                val before = vm.vaultSources
                compose.runOnIdle { vm.vaultIncomingType = "image/jpeg"; vm.vaultIncoming.value = listOf(android.net.Uri.parse("content://share.test/$name")) }
                wait { compose.waitForIdle(); vm.vaultSources.isNotEmpty() && vm.vaultSources !== before }
                return vm.vaultSources.single().uri.lastPathSegment!!
            }
            val first = share("a"); assertEquals(listOf(first), inbox.list()!!.toList())
            val second = share("b"); assertNotEquals(first, second); assertEquals(listOf(second), inbox.list()!!.toList())
        } finally { inbox.deleteRecursively(); source.delete() }
    }

    // Gemerkte Daten verschobener Medien: was lange fehlt, fällt weg, Vorhandenes bleibt
    @Test fun rememberedDatesOfLongGoneMediaAreForgotten() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        val originals = de.luma.gallery.data.GalleryOperationsTest.OriginalProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", originals)
        originals.add(1, byteArrayOf(1))
        val kept = de.luma.gallery.data.GalleryOperationsTest.OriginalProvider.uri(1).toString(); val gone = de.luma.gallery.data.GalleryOperationsTest.OriginalProvider.uri(99).toString()
        val dates = de.luma.gallery.data.MovedDates(app)
        dates.record(mapOf(kept to (5L to "Photo-1.jpg"), gone to (5L to "Weg.jpg")))
        app.getSharedPreferences("luma", 0).edit().putString("mediaVolumesSeen", "{\"external_primary\":${System.currentTimeMillis()}}").commit()
        java.io.File(app.filesDir, "luma-missing-media.json").writeText("""{"$gone":[1,9]}""")
        try {
            vm.refresh()
            val end = System.currentTimeMillis() + 10_000
            while (gone in dates.all() && System.currentTimeMillis() < end) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20) }
            assertEquals(setOf(kept), dates.all().keys)
        } finally { originals.files.values.forEach { it.delete() } }
    }

    // Aufgaben-Pille im Papierkorb: die Übertragung muss sichtbar aufgehen, nicht verdeckt hinter dem Papierkorb
    @Test fun theTransferPillOpensFileToolsFromTheTrash() {
        try {
            compose.setContent { GalleryApp(vm) }
            loaded()
            // Erst nach dem Start setzen: die Wiederaufnahme beim Start räumt einen Stand ohne Journal sonst weg
            compose.runOnIdle { de.luma.gallery.data.TransferController.update(de.luma.gallery.data.TransferSnapshot(interrupted = true)) }
            compose.onNodeWithContentDescription("Alben").performClick()
            compose.onNodeWithText("Papierkorb").performClick()
            compose.onNodeWithText("Dateiübertragungen", substring = true).performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Dateien und Ordner").assertExists()
        } finally { de.luma.gallery.data.TransferController.update(de.luma.gallery.data.TransferSnapshot()) }
    }

    @Test fun aNewSearchTermDropsSelectedItemsThatAreNoLongerShown() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onNodeWithText("Suche").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Strand")
        compose.onNodeWithContentDescription("Strand.jpg").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("1 ausgewählt").assertExists()
        compose.onNode(hasSetTextAction()).performTextReplacement("Berge")
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(emptySet<String>(), vm.gallerySelection) }
        compose.onNodeWithText("1 ausgewählt").assertDoesNotExist()
    }

    // Zurück zur Suche mit altem Suchtext: Treffer kommen aus der gemerkten Tabelle, nicht neu gebaut im Hauptthread
    @Test fun returningToTheSearchKeepsItsResultsAndTable() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onNodeWithText("Suche").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Strand")
        compose.waitUntil(10_000) { vm.searchTable != null }
        val table = vm.searchTable
        compose.onAllNodesWithText("Fotos").onFirst().performClick()
        compose.onNodeWithText("Suche").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertSame(table, vm.searchTable) }
        compose.onNodeWithContentDescription("Strand.jpg").assertExists()
        compose.onNodeWithContentDescription("Berge.jpg").assertDoesNotExist()
    }

    @Config(qualifiers = "de-w411dp-h891dp")
    @Test fun rotationKeepsWhatWasPickedForAnotherApp() {
        val restore = StateRestorationTester(compose)
        vm.external.value = ExternalRequest(ExternalKind.PICK, multiple = true)
        restore.setContent { GalleryApp(vm) }
        loaded()
        compose.onNodeWithContentDescription("Strand.jpg").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, vm.gallerySelection.size) }
        restore.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(1, vm.gallerySelection.size) }
    }

    // Eine App will ein Foto: ein Video über den Videos-Reiter darf nicht zurückgehen
    @Test fun aPhotoRequestNeverReturnsAVideoChosenInTheVideosTab() {
        vm.external.value = ExternalRequest(ExternalKind.PICK, mime = "image/*")
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onAllNodesWithText("Videos").onFirst().performClick()
        compose.onNodeWithContentDescription("Clip.mp4").performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(compose.activity.isFinishing)
        compose.onNodeWithText("Das passt nicht zur Anfrage der anderen App").assertExists()
    }

    // Langes Drücken und Ziehen wählen über onSelection aus: bei einer Fotoanfrage darf so kein Video in die Auswahl kommen
    @Config(qualifiers = "de-w411dp-h891dp")
    @Test fun dragSelectingAVideoForAPhotoRequestIsRefused() {
        vm.external.value = ExternalRequest(ExternalKind.PICK, mime = "image/*", multiple = true)
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onAllNodesWithText("Videos").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Clip.mp4").performScrollTo().performTouchInput { longClick() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(emptySet<String>(), vm.gallerySelection) }
        compose.onNodeWithText("Das passt nicht zur Anfrage der anderen App").assertExists()
    }

    // Favorit aufheben lässt das Foto aus der Favoriten-Seite verschwinden: es darf nicht unsichtbar ausgewählt bleiben
    @Config(qualifiers = "de-w411dp-h891dp")
    @Test fun unfavoritedMediaLeaveTheSelectionOnTheFavoritesPage() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val photos = vm.state.value.media.filter { !it.isVideo }.take(2)
        compose.runOnIdle { photos.forEach { vm.favorite(it.id) } }
        compose.onNodeWithContentDescription("Alben").performClick()
        compose.onNodeWithText("Favoriten").performClick()
        compose.onNodeWithContentDescription(photos[0].name).performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("1 ausgewählt").assertExists()
        // TalkBack hört, dass der Knopf den Favoriten aufhebt, nicht nur „Favorit“
        compose.onNode(hasText("Favorit") and hasClickAction(), useUnmergedTree = false).assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "Als Favorit gespeichert"))
        compose.onNodeWithText("Favorit").performClick()
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(emptySet<String>(), vm.gallerySelection) }
    }

    // Anderswo archiviert (etwa in der Vollansicht): das Foto verschwindet aus dem Raster und darf nicht ausgewählt bleiben
    @Test fun mediaArchivedElsewhereLeaveTheSelection() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        val photo = vm.state.value.media.first { !it.isVideo }
        compose.onNodeWithContentDescription(photo.name).performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithText("1 ausgewählt").assertExists()
        compose.runOnIdle { vm.archive(setOf(photo.id), true) }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(emptySet<String>(), vm.gallerySelection) }
    }

    // Gedreht während der Rückfrage „Sicherung ersetzen?“: die Rückfrage bleibt, sonst ist die gewählte Datei angelegt, aber nie beschrieben
    @Test fun theBackupReplacePromptSurvivesRotation() {
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent { GalleryApp(vm) }
        loaded()
        compose.runOnIdle { vm.backupReplace = false to android.net.Uri.parse("content://luma.test.docs/document/backup") }
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(de.luma.gallery.R.string.backup_replace_title)).assertExists()
    }

    // Rückfrage offen, das Foto wird in einer anderen App zurückgeholt: Bestätigen darf es nicht mehr mitlöschen
    @Config(sdk = [35], qualifiers = "de")
    @Test fun aPhotoRestoredElsewhereDuringTheQuestionIsNotDeleted() = confirmingAfterAChange({ it.rows.first().trashed = false }) { library ->
        wait { vm.state.value.pendingMediaAction != null }
        assertEquals(listOf("2.jpg"), vm.state.value.pendingMediaAction!!.items.map { it.name })
        assertEquals("die geladene Liste ist noch die alte", 2, vm.state.value.trash.size)
        assertEquals(1, library.requests.size)
    }

    // Ohne Antwort der Mediathek ist offen, was noch im Papierkorb liegt: dann gar nicht löschen
    @Config(sdk = [35], qualifiers = "de")
    @Test fun nothingIsDeletedWhenTheTrashCannotBeChecked() = confirmingAfterAChange({ it.failQueries = true }) { library ->
        wait { compose.onAllNodesWithText("Papierkorb konnte nicht geladen werden", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertNull(vm.state.value.pendingMediaAction); assertTrue(library.requests.isEmpty())
    }

    @Config(sdk = [35], qualifiers = "de")
    @Test fun itIsSaidWhenEverythingWasRestoredElsewhere() = confirmingAfterAChange({ it.rows.forEach { row -> row.trashed = false } }) { library ->
        wait { compose.onAllNodesWithText("Die Auswahl ist im Papierkorb nicht mehr zu finden", substring = true).fetchSemanticsNodes().isNotEmpty() }
        wait { vm.state.value.trash.isEmpty() }
        assertNull(vm.state.value.pendingMediaAction); assertTrue(library.requests.isEmpty())
    }

    // Drehen während der Prüfung: gelöscht wird nichts, und das steht auch da
    @Config(sdk = [35], qualifiers = "de")
    @Test fun rotatingDuringTheTrashCheckIsReported() {
        val gate = java.util.concurrent.CountDownLatch(1)
        confirmingAfterAChange({ it.gate = gate }) { library ->
            compose.waitForIdle(); compose.runOnIdle { shown.value = false }; compose.waitForIdle()
            // Die laufende Abfrage endet erst, dann kommt der Abbruch an
            gate.countDown(); wait { vm.interruptedNotice.value != null }
            compose.runOnIdle { shown.value = true }
            wait { compose.onAllNodesWithText("Die Prüfung des Papierkorbs wurde unterbrochen", substring = true).fetchSemanticsNodes().isNotEmpty() }
            assertNull(vm.state.value.pendingMediaAction); assertTrue(library.requests.isEmpty())
        }
    }

    // Mehr als eine Android-Frage: vor der zweiten wird über die Oberfläche neu geprüft
    @Config(sdk = [35], qualifiers = "de")
    @Test fun aSecondStepSkipsWhatWasRestoredInBetween() = emptyingAHugeTrash({ library, last -> library.rows.first { "${it.id}.jpg" == last }.trashed = false }) { library, answer ->
        wait { library.requests.size == 2 }
        assertEquals(2, library.requests.last().second.getParcelable<android.content.ClipData>("clip_data")!!.itemCount)
        answer()
        wait { compose.onAllNodesWithText("2002 Medien endgültig gelöscht", substring = true).fetchSemanticsNodes().isNotEmpty() }
        assertNull(vm.state.value.pendingMediaAction)
    }

    @Config(sdk = [35], qualifiers = "de")
    @Test fun aFailedCheckBeforeTheSecondStepKeepsTheRest() = emptyingAHugeTrash({ library, _ -> library.failQueries = true }) { library, _ ->
        wait { compose.onAllNodes(hasText("2000 Medien endgültig gelöscht", substring = true) and hasText("Der Rest ist unverändert.", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertNull(vm.state.value.pendingMediaAction); assertEquals(1, library.requests.size)
    }

    private fun emptyingAHugeTrash(between: (de.luma.gallery.data.TrashRepositoryTest.TestMediaProvider, String) -> Unit, check: (de.luma.gallery.data.TrashRepositoryTest.TestMediaProvider, () -> Unit) -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        val library = de.luma.gallery.data.TrashRepositoryTest.TestMediaProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", library)
        (1L..2003L).forEach { library.rows += de.luma.gallery.data.TrashRepositoryTest.Row(it) }
        var asked = -1
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) { asked = requestCode }
        }
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        fun answer() { wait { asked >= 0 }; val code = asked; asked = -1; compose.runOnIdle { registry.dispatchResult(code, android.app.Activity.RESULT_OK, null) } }
        compose.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) { GalleryApp(vm) } }
        loaded()
        compose.onNodeWithContentDescription("Alben").performClick()
        compose.onNodeWithText("Papierkorb").performClick()
        wait { vm.state.value.trash.size == 2003 && !vm.state.value.trashLoading }
        compose.onNodeWithContentDescription("Mehr").performClick(); compose.onNodeWithText("Papierkorb leeren").performClick()
        compose.onNodeWithText("2003 endgültig löschen").performClick()
        wait { library.requests.size == 1 }
        between(library, vm.state.value.pendingMediaAction!!.items.last().name)
        answer()
        check(library, ::answer)
    }

    // Prozessende bei offener Standort-Abfrage: die geteilten Dateien sind fort, die Antwort darf nicht ins Leere gehen
    @Test fun answeringTheLocationQuestionAfterTheShareIsLostSaysSo() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.runOnIdle { vm.vaultIncomingType = "image/jpeg"; vm.vaultIncoming.value = listOf(android.net.Uri.parse("content://media/external/images/media/1")) }
        wait { shadowOf(compose.activity).lastRequestedPermission != null }
        val request = shadowOf(compose.activity).lastRequestedPermission
        compose.runOnIdle { vm.vaultIncoming.value = emptyList()
            compose.activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(android.content.pm.PackageManager.PERMISSION_GRANTED)) }
        wait { compose.onAllNodesWithText("Die geteilten Dateien konnten nicht übernommen werden").fetchSemanticsNodes().isNotEmpty() }
    }

    // Unter Android 14 gibt es SEGMENT_TICK nicht: das Zahnrad tickt dort mit dem älteren Muster
    @Test fun theSettingsWheelTicksOnOlderAndroidToo() = assertTick(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    @Config(sdk = [35], qualifiers = "de")
    @Test fun theSettingsWheelTicks() = assertTick(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
    private fun assertTick(expected: androidx.compose.ui.hapticfeedback.HapticFeedbackType) {
        val ticks = mutableListOf<androidx.compose.ui.hapticfeedback.HapticFeedbackType>()
        val haptics = object : androidx.compose.ui.hapticfeedback.HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) { ticks += hapticFeedbackType } }
        compose.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalHapticFeedback provides haptics) { GalleryApp(vm) } }
        loaded()
        compose.onNodeWithContentDescription("Einstellungen").performClick()
        compose.runOnIdle { assertEquals(listOf(expected), ticks) }
    }

    private val shown = androidx.compose.runtime.mutableStateOf(true)
    private fun wait(done: () -> Boolean) = compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); done() }
    private fun confirmingAfterAChange(change: (de.luma.gallery.data.TrashRepositoryTest.TestMediaProvider) -> Unit, check: (de.luma.gallery.data.TrashRepositoryTest.TestMediaProvider) -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        val library = de.luma.gallery.data.TrashRepositoryTest.TestMediaProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", library)
        library.rows += de.luma.gallery.data.TrashRepositoryTest.Row(1); library.rows += de.luma.gallery.data.TrashRepositoryTest.Row(2)
        compose.setContent { if (shown.value) GalleryApp(vm) }
        loaded()
        compose.onNodeWithContentDescription("Alben").performClick()
        compose.onNodeWithText("Papierkorb").performClick()
        wait { vm.state.value.trash.size == 2 && !vm.state.value.trashLoading }
        compose.onNodeWithContentDescription("1.jpg", substring = true).performTouchInput { longClick() }
        compose.onNodeWithContentDescription("2.jpg", substring = true).performClick()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("2 Medien endgültig löschen?").assertExists()
        change(library)
        compose.onNodeWithText("2 endgültig löschen").performClick()
        check(library)
    }

    // Benachrichtigung „Stimmungen“ bei offenem Papierkorb: die danach gewählte Sammlung liegt vorn, nicht hinter dem Papierkorb
    @Test fun aCollectionOpenedAboveTheTrashIsVisible() {
        val app = RuntimeEnvironment.getApplication()
        val originals = de.luma.gallery.data.GalleryOperationsTest.OriginalProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", originals)
        originals.add(1, byteArrayOf(1)); originals.add(2, byteArrayOf(2))
        try {
            compose.setContent { GalleryApp(vm) }
            compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); vm.state.value.media.size == 6 }
            compose.onNodeWithContentDescription("Alben").performClick()
            compose.onNodeWithText("Papierkorb").performClick()
            compose.runOnIdle { vm.launchRequest.value = "MOODS" }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("1970", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText("1970", substring = true).onFirst().performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Photo-1.jpg").assertExists()
        } finally { originals.files.values.forEach { it.delete() } }
    }

    // Eine Benachrichtigung (Duplikate, Stimmungen, Einstellungen, Kachel) darf eine offene Collage nicht ohne Rückfrage verwerfen
    @Test fun aNotificationKeepsAnOpenCollage() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onNodeWithContentDescription("Strand.jpg").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Berge.jpg").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Auswahlaktionen").performScrollToNode(hasText("Collage erstellen"))
        compose.onNodeWithText("Collage erstellen").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Collagevorschau").fetchSemanticsNodes().isNotEmpty() }
        for (request in listOf("MOODS", de.luma.gallery.Notices.OPEN_SETTINGS, de.luma.gallery.OPEN_REVIEW, de.luma.gallery.OPEN_TRASH)) {
            compose.runOnIdle { vm.launchRequest.value = request }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Collagevorschau").assertExists()
        }
    }

    // Der Papierkorb kann über der Collage nicht aufgehen: das muss dastehen, die Benachrichtigung ist nach dem Tipp weg
    @Test fun aTrashReminderOverACollageSaysWhereToFindIt() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onNodeWithContentDescription("Strand.jpg").performScrollTo().performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Berge.jpg").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Auswahlaktionen").performScrollToNode(hasText("Collage erstellen"))
        compose.onNodeWithText("Collage erstellen").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithContentDescription("Collagevorschau").fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { vm.launchRequest.value = de.luma.gallery.OPEN_TRASH }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Geh zurück, um den Papierkorb zu sehen.").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun settingsOpenWithoutTheLastSearch() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.runOnIdle { vm.launchRequest.value = de.luma.gallery.Notices.OPEN_SETTINGS }
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("cloud")
        compose.onNodeWithText("Fotoübersicht").assertDoesNotExist()
        compose.onAllNodesWithText("Alben").onFirst().performClick()
        compose.waitForIdle()
        compose.runOnIdle { vm.launchRequest.value = de.luma.gallery.Notices.OPEN_SETTINGS }
        compose.waitForIdle()
        compose.onNodeWithText("cloud").assertDoesNotExist()
        compose.onNodeWithText("Fotoübersicht").assertExists()
    }

    // Screenshots aus den Favoriten heraus: Zurück führt dorthin, woher die Favoriten kamen, nicht auf eine namenlose Seite „alles“
    @Test fun backFromScreenshotsOpenedInFavoritesReturnsToTheAlbums() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onAllNodesWithText("Alben").onFirst().performClick()
        compose.onAllNodesWithText("Favoriten").onFirst().performClick()
        compose.onAllNodesWithContentDescription("Mehr").onFirst().performClick()
        compose.onNodeWithText("Screenshots").performClick()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onAllNodesWithText("Alben").onFirst().assertIsSelected()
    }

    // Ansicht aus den Favoriten: „Favorit aufheben“ nimmt das offene Bild nicht aus der Liste, Weiterblättern bleibt möglich
    @Test fun unfavoritingInTheViewerKeepsBrowsing() {
        val rotation = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        rotation.setContent { GalleryApp(vm) }
        loaded()
        compose.runOnIdle { vm.favoriteAll(vm.state.value.media.filter { !it.isVideo }.map { it.id }.toSet()) }
        compose.onAllNodesWithText("Alben").onFirst().performClick()
        compose.onAllNodesWithText("Favoriten").onFirst().performClick()
        compose.onAllNodes(hasContentDescription("Strand.jpg") or hasContentDescription("Berge.jpg") or hasContentDescription("Stadt.jpg")).onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Diashow").assertExists()
        compose.onNodeWithContentDescription("Favorit").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Diashow").assertExists()
        // Drehen: die Liste der Ansicht bleibt dieselbe
        rotation.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Diashow").assertExists()
    }

    // Bild von außen offen (Widget, „Öffnen mit“), dann Kachel oder Mitteilung: die Seite öffnet sich, die App endet nicht
    @Test fun aLaunchRequestOverAnExternalImageDoesNotCloseTheApp() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        for (request in listOf("DUPLICATES", de.luma.gallery.Notices.OPEN_SETTINGS, de.luma.gallery.OPEN_REVIEW, de.luma.gallery.OPEN_TRASH)) {
            compose.runOnIdle { vm.external.value = ExternalRequest(ExternalKind.VIEW, vm.state.value.media.first { !it.isVideo }) }
            compose.waitForIdle()
            compose.onNodeWithContentDescription("Diashow").assertExists()
            compose.runOnIdle { vm.launchRequest.value = request }
            compose.waitForIdle()
            assertFalse(request, compose.activity.isFinishing)
            compose.onNodeWithContentDescription("Diashow").assertDoesNotExist()
        }
    }

    // „Öffnen mit“ scheitert, bevor die Oberfläche steht: die Meldung wartet
    @Test fun aFailedOpenBeforeTheFirstFrameIsStillReported() {
        vm.openExternal(ExternalKind.VIEW, android.net.Uri.parse("content://missing.provider/1"), null)
        repeat(20) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20) }
        assertNotNull(vm.interruptedNotice.value)
        val text = vm.interruptedNotice.value!!
        compose.setContent { GalleryApp(vm) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    // Der Schutz vor Screenshots gilt nur, solange der Tresor offen ist, nicht danach in der ganzen App
    @Test fun leavingTheVaultAllowsScreenshotsAgain() {
        compose.setContent { GalleryApp(vm) }
        loaded()
        fun secure() = compose.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0
        compose.onAllNodesWithText("Alben").onFirst().performClick()
        compose.onAllNodesWithText("Tresor").onFirst().performClick()
        compose.waitForIdle(); assertTrue(secure())
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle(); assertFalse(secure())
    }

    // Eine App will ein Video: der Videos-Reiter ist gewählt, nicht „Fotos“ über einer Videoliste
    @Test fun aVideoRequestSelectsTheVideosTab() {
        vm.external.value = ExternalRequest(ExternalKind.PICK, mime = "video/*")
        compose.setContent { GalleryApp(vm) }
        loaded()
        compose.onAllNodesWithText("Videos").onFirst().assertIsSelected()
    }
}
