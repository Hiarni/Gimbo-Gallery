package de.luma.gallery.data

import android.app.Application
import android.content.pm.ProviderInfo
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@OptIn(ExperimentalCoroutinesApi::class)
class TrashViewModelTest {
    private lateinit var database: ProjectDatabase
    private lateinit var store: ViewModelStore
    private lateinit var vm: GalleryViewModel
    private lateinit var provider: TrashRepositoryTest.TestMediaProvider
    private val item = GalleryMedia("content://media/external/images/media/1", Uri.parse("content://media/external/images/media/1"), "Foto.jpg", "Test", 0)

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        // Voller Fotozugriff: nur dann darf die Rückkehr ohne Änderung das Neuladen sparen
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO)
        provider = TrashRepositoryTest.TestMediaProvider()
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        database = Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build()
        store = ViewModelStore()
        vm = ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                GalleryViewModel(app, ProjectRepository(database)) as T
        })[GalleryViewModel::class.java]
    }

    @After fun cleanup() { TestPlatform.clearViewModels(store, vm); database.close(); Dispatchers.resetMain() }

    private suspend fun await(condition: () -> Boolean) = withTimeout(10_000) {
        while (!condition()) delay(10)
    }

    // „Dateien“: das Häkchen für andere Dateien gilt nur, wenn der Papierkorb-Schritt davor geklappt hat
    @Test fun otherFilesStayWhenTheTrashStepFailed() = runBlocking {
        val app = RuntimeEnvironment.getApplication(); val authority = "com.android.externalstorage.documents"
        val docs = DocumentToolsTest.TestProvider()
        docs.attachInfo(app, ProviderInfo().apply { this.authority = authority; exported = true; grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS; writePermission = android.Manifest.permission.MANAGE_DOCUMENTS })
        ShadowContentResolver.registerProviderInternal(authority, docs)
        try {
            docs.records.clear(); docs.addFolder("primary:DCIM", "none", "DCIM")
            val id = "primary:DCIM/Notiz.pdf"
            docs.records[id] = DocumentToolsTest.TestProvider.Record("Notiz.pdf", "application/pdf", "primary:DCIM", java.io.File(docs.folder, "Notiz.pdf").apply { writeText("x") })
            val tree = android.provider.DocumentsContract.buildTreeDocumentUri(authority, "primary:DCIM")
            val note = DocumentTools(app).describe(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id))
            vm.folderOthers = listOf(note); vm.finishFolderDelete(false)
            assertTrue(vm.folderOthers.isEmpty()); vm.finishFolderDelete(true)
            assertEquals(2L, vm.filesChanged.value); assertNotNull(docs.records[id])
            vm.folderOthers = listOf(note); vm.finishFolderDelete(true); await { vm.filesChanged.value == 3L }
            assertNull(docs.records[id])
        } finally { docs.folder.deleteRecursively() }
    }

    // Bis zum Neuladen stand das zurückgeholte Foto noch im Papierkorb: „Leeren“ hätte es endgültig gelöscht
    @Test fun aRestoredPhotoLeavesTheTrashBeforeItIsReloaded() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = true); provider.rows += TrashRepositoryTest.Row(2, trashed = true)
        vm.refreshTrash(); await { vm.state.value.trash.size == 2 && !vm.state.value.trashLoading && !vm.state.value.loading }
        val restored = vm.state.value.trash.first().media
        val gate = java.util.concurrent.CountDownLatch(1); provider.gate = gate
        try {
            // Abgelehnt: alles liegt noch im Papierkorb
            assertNotNull(vm.prepareMediaAction(MediaAction.RESTORE, vm.state.value.trash.map { it.media }))
            vm.completeMediaAction(false); assertEquals(2, vm.state.value.trash.size)
            assertNotNull(vm.prepareMediaAction(MediaAction.RESTORE, listOf(restored)))
            vm.completeMediaAction(true)
            assertEquals(1, vm.state.value.trash.size); assertFalse(vm.state.value.trash.any { it.media.id == restored.id })
        } finally { gate.countDown(); provider.gate = null }
    }

    // Gelöscht oder in den Tresor verschoben: auch die abgelegte Kachel darf nicht liegen bleiben
    @Test fun tilesOfVanishedPhotosAreRemovedWithTheLibrary() = runBlocking {
        val tiles = TileCache.of(RuntimeEnvironment.getApplication())
        provider.rows += TrashRepositoryTest.Row(1, trashed = false); provider.rows += TrashRepositoryTest.Row(2, trashed = false)
        vm.refresh(); await { vm.state.value.media.size == 2 && !vm.state.value.loading }
        val (gone, kept) = vm.state.value.media.sortedByDescending { it.uri.lastPathSegment }.map { tiles.file(it.uri.lastPathSegment!!, TileCache.stamp(it), 300, 300).apply { parentFile!!.mkdirs(); writeText("x") } }
        try {
            provider.rows.removeAll { it.id == 2L }
            vm.refresh(); await { vm.state.value.media.size == 1 && !gone.exists() }
            assertTrue(kept.exists())
            // Aufräumen hängt noch: ein Neuladen in dieser Zeit darf nicht verloren gehen
            val held = java.util.concurrent.CountDownLatch(1); val release = java.util.concurrent.CountDownLatch(1)
            val holder = kotlin.concurrent.thread { synchronized(tiles) { held.countDown(); release.await(20, java.util.concurrent.TimeUnit.SECONDS) } }
            try {
                held.await()
                provider.rows += TrashRepositoryTest.Row(3, trashed = false); vm.refresh(); await { vm.state.value.media.size == 2 && !vm.state.value.loading }
                provider.rows += TrashRepositoryTest.Row(4, trashed = false); vm.refresh(); await { vm.state.value.media.size == 3 }
            } finally { release.countDown(); holder.join() }
        } finally { tiles.keepOnly(emptySet()) }
    }

    // „Öffnen mit“ beendet sich direkt nach dem Löschen, das Neuladen kommt dann nicht mehr dazu
    @Test fun deletingRemovesTheTileEvenIfTheScreenCloses() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = false); provider.rows += TrashRepositoryTest.Row(2, trashed = false)
        vm.refresh(); await { vm.state.value.media.size == 2 && !vm.state.value.loading }
        val (gone, kept) = listOf("2", "1").map { TileCache.of(RuntimeEnvironment.getApplication()).file(it, "1-1", 300, 300).apply { parentFile!!.mkdirs(); writeText("x") } }
        val gate = java.util.concurrent.CountDownLatch(1)
        try {
            assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, vm.state.value.media.filter { it.uri.lastPathSegment == "2" }))
            // Das Neuladen hängt fest: nur der eigene Auftrag kann aufräumen
            provider.gate = gate
            vm.completeMediaAction(true); await { !gone.exists() }; assertTrue(kept.exists())
        } finally { gate.countDown(); provider.gate = null; TileCache.of(RuntimeEnvironment.getApplication()).keepOnly(emptySet()) }
    }

    // Alles gelöscht oder Zugriff entzogen, während die App zu war: die leere Bibliothek ist kein „unverändert“
    @Test fun anEmptyLibraryRemovesAllTiles() = runBlocking {
        await { !vm.state.value.loading }
        val gone = TileCache.of(RuntimeEnvironment.getApplication()).file("2", "1-1", 300, 300)
        gone.parentFile!!.mkdirs(); gone.writeText("x")
        vm.refresh(); await { !gone.exists() }
    }

    // Aussortieren mit „Favorit“ auf ein schon favorisiertes Foto: favoriteAll schaltet um, die Marke darf den Favoriten nicht entfernen
    @Test fun reviewFavoritesNeverRemoveExistingFavorites() {
        vm.favoriteAll(setOf("a"))
        de.luma.gallery.ui.applyReviewMarks(vm, ReviewSession(listOf("a"), listOf(ReviewAction.FAVORITE)))
        assertEquals(setOf("a"), vm.state.value.favorites)
        de.luma.gallery.ui.applyReviewMarks(vm, ReviewSession(listOf("a", "b"), listOf(ReviewAction.FAVORITE, ReviewAction.FAVORITE)))
        assertEquals(setOf("a", "b"), vm.state.value.favorites)
        // Nach einem Prozessende ist nur der gespeicherte Stand bekannt
        val fresh = GalleryViewModel(RuntimeEnvironment.getApplication(), ProjectRepository(database))
        de.luma.gallery.ui.applyReviewMarks(fresh, ReviewSession(listOf("a"), listOf(ReviewAction.FAVORITE)))
        assertEquals(setOf("a", "b"), fresh.repository.favorites())
    }

    // Prozessende im Dateiwähler: das Archiv wartet auf die Bibliothek statt eine leere Liste zu sichern
    @Test fun anArchiveChosenWhileTheLibraryLoadsContainsTheLibrary() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        BackupController.update(BackupSnapshot())
        provider.rows += TrashRepositoryTest.Row(1, trashed = false)
        // Neue Instanz wie nach dem Prozessende: ihre Bibliothek lädt noch, wenn das Ergebnis des Wählers eintrifft
        val fresh = ViewModelStore()
        // Laden anhalten, bis die Wahl eingetroffen ist: sonst ist die Bibliothek unter Last schon fertig und der Test prüft nichts
        val gate = java.util.concurrent.CountDownLatch(1); provider.gate = gate
        val restarted = ViewModelProvider(fresh, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                GalleryViewModel(app, ProjectRepository(database)) as T
        })[GalleryViewModel::class.java]
        try {
            assertTrue(restarted.state.value.loading)
            restarted.saveMediaArchive(Uri.parse("content://luma.test.docs/document/Backup.zip"))
            delay(100); assertNull(BackupController.read(app)); gate.countDown()
            await { BackupController.read(app)?.optString("operation") == BackupOperation.ARCHIVE_WRITE.name }
            assertEquals(1, BackupController.read(app)!!.getJSONArray("media").length()); assertFalse(BackupController.read(app)!!.getBoolean("limited"))
        } finally {
            gate.countDown(); provider.gate = null
            TestPlatform.clearViewModels(fresh, restarted)
            BackupController.update(BackupSnapshot()); java.io.File(app.filesDir, "gimbo-backup-task.json").delete()
        }
    }

    // Ohne Zugriff ist die Mediathek leer: ein leeres Archiv gälte als gelungene Sicherung
    @Test fun anArchiveWithoutAnyAccessIsRefused() = runBlocking {
        val app = RuntimeEnvironment.getApplication(); BackupController.update(BackupSnapshot()); provider.rows.clear()
        org.robolectric.Shadows.shadowOf(app).denyPermissions(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO)
        val fresh = ViewModelStore()
        val bare = ViewModelProvider(fresh, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = GalleryViewModel(app, ProjectRepository(database)) as T
        })[GalleryViewModel::class.java]
        val shown = java.util.Collections.synchronizedList(ArrayList<String>()); val job = launch(kotlinx.coroutines.Dispatchers.Default) { bare.messages.collect { shown += it } }
        try {
            await { !bare.state.value.loading }; delay(100)
            bare.saveMediaArchive(Uri.parse("content://luma.test.docs/document/Backup.zip"))
            await { app.getString(de.luma.gallery.R.string.cloud_access_missing) in shown }
            assertNull(BackupController.read(app))
            // Projekte lassen sich auch so sichern, der Auftrag merkt sich aber den fehlenden Zugriff
            bare.saveBackup(Uri.parse("content://luma.test.docs/document/Backup.json"))
            await { BackupController.read(app)?.optBoolean("limited") == true }
        } finally { job.cancel(); BackupController.update(BackupSnapshot()); java.io.File(app.filesDir, "gimbo-backup-task.json").delete(); TestPlatform.clearViewModels(fresh, bare) }
    }
    // Prozessende im Ordnerwähler: die Prüfung steht nur im Journal, die Wahl des Nutzers darf trotzdem nicht ins Leere gehen
    @Test fun aRestoreChosenBeforeTheReviewIsReloadedStillStarts() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        BackupController.update(BackupSnapshot())
        BackupController.write(app, org.json.JSONObject().put("id", java.util.UUID.randomUUID().toString()).put("operation", BackupOperation.PROJECT_READ.name)
            .put("status", "REVIEW").put("backup", de.luma.gallery.data.ProjectBackup.encode(BackupReview(emptyList(), emptyList()))))
        try {
            vm.restoreBackup()
            await { BackupController.read(app)?.optString("operation") == BackupOperation.PROJECT_RESTORE.name }
        } finally { BackupController.update(BackupSnapshot()); java.io.File(app.filesDir, "gimbo-backup-task.json").delete() }
    }

    // Große Bibliothek: das Sortieren dauert, inzwischen Geändertes darf weder verloren gehen noch zurückspringen
    @Test fun changesMadeWhileALargeLibraryIsSortedAllStay() = runBlocking {
        repeat(5001) { provider.rows += TrashRepositoryTest.Row(100L + it, trashed = false) }
        vm.refresh(); await { vm.state.value.media.size > 5000 && !vm.state.value.loading && vm.state.value.settingsReady }
        val before = vm.state.value.settings
        vm.sortMedia(before.copy(newestFirst = !before.newestFirst))
        vm.sortMedia((vm.sortChoice.value ?: vm.state.value.settings).copy(groupByDay = !before.groupByDay))
        vm.settings(vm.state.value.settings.copy(trashDays = 7))
        await { vm.sortChoice.value == null }
        assertEquals(before.copy(newestFirst = !before.newestFirst, groupByDay = !before.groupByDay, trashDays = 7), vm.state.value.settings)
    }

    // Andere Apps dürfen die Galerie nur content:// öffnen lassen: ein file://-Pfad läse mit den Rechten der Galerie, auch ihre privaten Dateien
    @Test fun otherAppsCannotOpenFilePathsThroughTheGallery() = runBlocking {
        val private = java.io.File(RuntimeEnvironment.getApplication().filesDir, "secret.jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.openExternal(de.luma.gallery.ExternalKind.VIEW, android.net.Uri.fromFile(private), "image/jpeg").join()
        assertNull(vm.external.value)
        // Auch nicht mit dem Zusatz der eigenen Widgets
        val app = RuntimeEnvironment.getApplication(); val inbox = java.io.File(app.filesDir, "vault-inbox").apply { mkdirs() }
        val secret = java.io.File(inbox, "a.jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.openExternal(de.luma.gallery.ExternalKind.VIEW, android.net.Uri.parse("content://${app.packageName}.project-sources/vault_inbox/${secret.name}"), "image/jpeg", inApp = true).join()
        assertNull(vm.external.value)
    }

    // Verschoben: die Kopie hat eine neue ID, Favorit, Archiv und Alben ziehen mit (auch wenn die neue ID schon im Album war)
    @Test fun movedMediaKeepFavoritesArchiveAndAlbums() = runBlocking {
        val prefs = markPreferences(RuntimeEnvironment.getApplication())
        prefs.edit().putStringSet("favorites", setOf("old-1", "keep")).putStringSet("archived", setOf("old-2")).commit()
        val albums = AlbumRepository(database)
        await { vm.state.value.settingsReady }
        vm.settings(vm.state.value.settings.copy(albumCovers = mapOf("album" to "old-1", "other" to "keep")))
        val first = albums.create("Urlaub", setOf("old-1", "old-2", "keep")); val second = albums.create("Strand", setOf("old-1", "new-1"))
        vm.repository.saveRecipe("old-1", de.luma.gallery.model.PhotoRecipe(quarterTurns = 1))
        vm.remapMoved(mapOf("old-1" to "new-1", "old-2" to "new-2"))
        assertEquals(1, vm.repository.loadRecipe("new-1").quarterTurns)
        assertEquals(setOf("new-1", "keep"), prefs.getStringSet("favorites", null))
        assertEquals(setOf("new-2"), prefs.getStringSet("archived", null))
        assertEquals(setOf("new-1", "new-2", "keep"), albums.find(first)!!.mediaIds)
        assertEquals(setOf("new-1"), albums.find(second)!!.mediaIds)
        // Beide Schreibvorgänge der Einstellungen laufen noch: es zählt, was am Ende gilt
        await { vm.state.value.settings.albumCovers == mapOf("album" to "new-1", "other" to "keep") }
    }

    // Verschoben, während ein Projekt offen ist: der Editor arbeitet mit der neuen Adresse weiter und speichert ins Projekt
    @Test fun anOpenProjectFollowsItsMovedPhoto() = runBlocking {
        await { vm.state.value.settingsReady }
        val source = GalleryMedia("content://media/external/images/media/7", Uri.parse("content://media/external/images/media/7"), "A.jpg", "Test", 0)
        val to = "content://media/external/images/media/8"
        val id = ProjectRepository(database).save(source, "Projekt", photo = PhotoRecipe())
        vm.beginEditor(source); vm.saveProject("Projekt", false, photo = PhotoRecipe(quarterTurns = 1))
        await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        val project = vm.state.value.editor!!.projectId!!; val before = vm.state.value.editor!!
        vm.photoDraft(before, PhotoRecipe(quarterTurns = 2))
        vm.remapMoved(mapOf(source.id to to))
        val session = vm.state.value.editor!!
        assertEquals(to, session.source.id); assertEquals(Uri.parse(to), session.source.uri); assertEquals(2, session.photo!!.quarterTurns); assertNotEquals(before.token, session.token)
        vm.photoDraft(session, PhotoRecipe(quarterTurns = 3))
        withTimeout(10_000) { while (ProjectRepository(database).find(project)?.photo?.quarterTurns != 3) delay(10) }
        assertEquals(to, ProjectRepository(database).find(id)!!.source.id)
        // Ein noch wartender Schreibvorgang der alten Sitzung (Editor inzwischen zu) landet unter der neuen Adresse, statt zu scheitern
        vm.closeEditor(); vm.photoDraft(before, PhotoRecipe(quarterTurns = 1))
        withTimeout(10_000) { while (ProjectRepository(database).find(project)?.photo?.quarterTurns != 1) delay(10) }
        assertEquals(to, ProjectRepository(database).find(project)!!.source.id)
    }
    // Ein Original wird gerade lange gesichert: der Umzug wartet, Projekte lassen sich trotzdem öffnen
    @Test fun projectsStayUsableWhileARemapWaits() = runBlocking {
        await { vm.state.value.settingsReady }
        val protection = ProjectSourceProtection(RuntimeEnvironment.getApplication(), database)
        val held = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        val busy = launch(Dispatchers.IO) { protection.remap(emptyMap()) { held.complete(Unit); release.await() } }
        held.await()
        val source = GalleryMedia("content://media/external/images/media/7", Uri.parse("content://media/external/images/media/7"), "A.jpg", "Test", 0)
        val moving = launch(Dispatchers.Default) { vm.remapMoved(mapOf(source.id to "content://media/external/images/media/8")) }
        delay(200)
        vm.beginEditor(source); vm.saveProject("Projekt", false, photo = PhotoRecipe())
        await { vm.state.value.editor?.projectId != null }
        release.complete(Unit); busy.join(); moving.join()
        assertEquals("content://media/external/images/media/8", ProjectRepository(database).find(vm.state.value.editor!!.projectId!!)!!.source.id)
    }
    @Test fun anOpenVideoProjectFollowsItsMovedExtraClip() = runBlocking {
        await { vm.state.value.settingsReady }
        fun video(n: Int) = "content://media/external/video/media/$n".let { GalleryMedia(it, Uri.parse(it), "$n.mp4", "Test", 0, true, 4000) }
        val recipe = VideoRecipe(0, 4000, extraClips = listOf(VideoClip("clip", video(2), 0, 4000)))
        vm.beginEditor(video(1)); vm.saveProject("Film", false, video = recipe)
        await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        vm.videoDraft(vm.state.value.editor!!, recipe)
        vm.remapMoved(mapOf(video(2).id to video(3).id))
        val session = vm.state.value.editor!!; assertEquals(video(3).id, session.video!!.extraClips.single().source.id)
        vm.videoDraft(session, session.video!!.copy(fadeInMs = 500))
        withTimeout(10_000) { while (ProjectRepository(database).find(session.projectId!!)?.video?.fadeInMs != 500L) delay(10) }
        assertEquals(video(3).uri, ProjectRepository(database).find(session.projectId!!)!!.video!!.extraClips.single().source.uri)
    }

    // Über „Dateien“ verschoben, der Dienst meldet das Ende: die Markierungen ziehen ohne weiteres Zutun mit
    @Test fun marksFollowMediaMovedThroughFiles() = runBlocking {
        val app = RuntimeEnvironment.getApplication(); val prefs = markPreferences(app)
        prefs.edit().putStringSet("favorites", setOf("old-1", "keep")).putStringSet("archived", setOf("old-2")).commit()
        await { vm.state.value.settingsReady }
        MovedMedia(app).record(mapOf("old-1" to "new-1", "old-2" to "new-2"))
        val before = TransferController.state.value
        try {
            TransferController.update(before.copy(event = before.event + 1))
            await { MovedMedia(app).pending().isEmpty() }
            assertEquals(setOf("new-1", "keep"), prefs.getStringSet("favorites", null)); assertEquals(setOf("new-2"), prefs.getStringSet("archived", null))
            assertEquals(setOf("new-2"), vm.state.value.archived)
        } finally { TransferController.update(before) }
    }

    // Eine zweite App-Instanz („Öffnen mit“) hat inzwischen markiert: deren Änderung darf nicht überschrieben werden
    @Test fun favoritesAndArchiveKeepChangesMadeByAnotherInstance() {
        val prefs = markPreferences(RuntimeEnvironment.getApplication())
        prefs.edit().putStringSet("favorites", setOf("other")).putStringSet("archived", setOf("hidden")).commit()
        vm.favorite("mine")
        vm.favoriteAll(setOf("both"))
        vm.archive(setOf("old"), true)
        assertEquals(setOf("other", "mine", "both"), prefs.getStringSet("favorites", null))
        assertEquals(setOf("hidden", "old"), prefs.getStringSet("archived", null))
        assertEquals(setOf("other", "mine", "both"), vm.state.value.favorites)
    }

    // Neue Bibliothek: die Suchtabelle der alten wird frei, statt die vorige Bibliothek im Speicher zu halten
    @Test fun aChangedLibraryReleasesTheOldSearchTable() = runBlocking {
        await { !vm.state.value.loading }
        vm.searchTable = Triple(vm.state.value.media, java.util.Locale.ROOT, emptyMap())
        provider.rows += TrashRepositoryTest.Row(77, trashed = false)
        vm.refresh()
        await { vm.state.value.media.any { it.id.endsWith("/77") } }
        // Freigegeben wird einen Schritt nach dem Anzeigen; im Test läuft das in einem anderen Thread
        await { vm.searchTable == null }
    }
    // Die Rückkehr direkt nach dem Start (ON_RESUME) darf die eben geladene Bibliothek nicht ein zweites Mal ganz lesen
    @Test fun returningRightAfterTheStartDoesNotLoadTheLibraryAgain() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = false)
        await { !vm.state.value.loading }
        delay(300); await { !vm.state.value.loading }
        val queries = provider.args.size
        vm.refreshIfChanged(de.luma.gallery.ui.PermissionSetup.media(RuntimeEnvironment.getApplication()))
        delay(300); await { !vm.state.value.loading }
        assertEquals(queries, provider.args.size)
        // Eingeschränkter Zugriff: eine in den Systemeinstellungen geänderte Auswahl ändert keine Generation, also immer neu laden
        org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO)
        vm.refreshIfChanged(false)
        delay(300); await { !vm.state.value.loading }
        val limited = provider.args.size
        vm.refreshIfChanged(false)
        delay(300); await { !vm.state.value.loading }
        assertTrue(provider.args.size > limited)
    }

    @Test fun canceledSystemRequestKeepsMediaAndProjectsAndBlocksDuplicateRequests() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = false)
        val projectId = ProjectRepository(database).save(item, "Bleibt erhalten", photo = PhotoRecipe(exposure = 1f))
        await { !vm.state.value.loading }
        vm.favorite(item.id)
        assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, listOf(item)))
        assertEquals(MediaAction.TRASH, vm.state.value.pendingMediaAction?.action)
        assertNull(vm.prepareMediaAction(MediaAction.DELETE, listOf(item)))
        assertEquals(1, provider.requests.size)
        vm.completeMediaAction(false)
        assertNull(vm.state.value.pendingMediaAction)
        await { !vm.state.value.loading && vm.state.value.media.any { it.uri == item.uri } }
        assertTrue(item.id in vm.state.value.favorites)
        assertNotNull(ProjectRepository(database).find(projectId))
        assertEquals(0, provider.directMutations)
    }

    @Test fun successfulRestoreRefreshesLibraryAndTrashAndLaunchFailureReleasesPendingState() = runBlocking {
        val row = TrashRepositoryTest.Row(1); provider.rows += row
        vm.refreshTrash()
        await { !vm.state.value.trashLoading && vm.state.value.trash.size == 1 }
        assertNotNull(vm.prepareMediaAction(MediaAction.RESTORE, listOf(item)))
        // Der Testdispatcher führt auf mehreren Threads aus: erst das erste Laden abwarten, sonst kann ihm das Neuladen entgehen
        await { !vm.state.value.loading }

        row.trashed = false
        vm.completeMediaAction(true)
        await { !vm.state.value.loading && !vm.state.value.trashLoading &&
            vm.state.value.trash.isEmpty() && vm.state.value.media.any { it.uri == item.uri } }
        assertNull(vm.state.value.pendingMediaAction)
        assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, listOf(item)))
        vm.completeMediaAction(false, launchFailed = true)
        assertNull(vm.state.value.pendingMediaAction)
        assertEquals(0, provider.directMutations)
    }

    // Video 2 wird überschrieben, während es als Clip im offenen Editor steckt: der Editor behält das ungeschnittene Original
    @Test fun anOpenEditorKeepsTheOriginalOfAnOverwrittenClip() = runBlocking {
        await { vm.state.value.settingsReady }
        fun video(n: Int) = "content://media/external/video/media/$n".let { GalleryMedia(it, Uri.parse(it), "$n.mp4", "Test", 0, true, 4000) }
        val recipe = VideoRecipe(0, 4000, extraClips = listOf(VideoClip("clip", video(2), 0, 4000)))
        vm.beginEditor(video(1)); vm.saveProject("Film", false, video = recipe)
        await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        vm.videoDraft(vm.state.value.editor!!, recipe)
        val stale = vm.state.value.editor!!
        val app = RuntimeEnvironment.getApplication(); TestPlatform.resetFileProvider(app); val original = java.io.File.createTempFile("overwritten-", ".mp4", app.cacheDir).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            assertTrue(ProjectSourceProtection(app, database).protect(video(2), original, java.util.UUID.randomUUID().toString()))
            await { vm.state.value.editor!!.token != stale.token }
            fun safe(value: VideoRecipe?) = value!!.extraClips.single().source.uri.authority!!.endsWith(".project-sources")
            assertTrue(safe(vm.state.value.editor!!.video))
            // Auch eine noch von der alten Oberfläche kommende Änderung bringt die alte Adresse nicht zurück
            vm.videoDraft(stale, recipe.copy(fadeInMs = 500))
            withTimeout(10_000) { while (ProjectRepository(database).find(stale.projectId!!)?.video?.fadeInMs != 500L) delay(10) }
            assertTrue(safe(ProjectRepository(database).find(stale.projectId!!)!!.video))
        } finally { original.delete(); java.io.File(app.filesDir, "luma-project-sources").deleteRecursively() }
    }
    // Erst gesichert, dann kommt der noch eingelesene Clip mit der alten Sitzung an: er gehört ins Projekt
    @Test fun aLateClipGoesIntoTheProjectSavedMeanwhile() = runBlocking {
        await { vm.state.value.settingsReady }
        val source = "content://media/external/video/media/1".let { GalleryMedia(it, Uri.parse(it), "1.mp4", "Test", 0, true, 4000) }
        vm.beginEditor(source); val before = vm.state.value.editor!!
        vm.saveProject("Urlaub", false, video = VideoRecipe(0, 4000)); await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        vm.videoDraft(before, VideoRecipe(0, 4000, extraClips = listOf(VideoClip("late", source, 0, 1000))))
        val id = vm.state.value.editor!!.projectId!!
        withTimeout(10_000) { while (ProjectRepository(database).find(id)?.video?.extraClips?.size != 1) delay(10) }
    }
    @Test fun aDraftWithALostClipSaysSo() = runBlocking {
        await { vm.state.value.settingsReady }
        val app = RuntimeEnvironment.getApplication()
        val source = "content://media/external/video/media/1".let { GalleryMedia(it, Uri.parse(it), "1.mp4", "Test", 0, true, 4000) }
        val gone = java.io.File(app.cacheDir, "gone.mp4").apply { delete() }.let { GalleryMedia("gone", Uri.fromFile(it), "gone.mp4", "Test", 0, true, 4000) }
        vm.repository.saveVideoRecipe(source.id, VideoRecipe(0, 4000, extraClips = listOf(VideoClip("clip", gone, 0, 4000))))
        val shown = java.util.Collections.synchronizedList(ArrayList<String>()); val job = launch(kotlinx.coroutines.Dispatchers.Default) { vm.messages.collect { shown += it } }
        delay(100); vm.beginEditor(source)
        await { shown.isNotEmpty() }; job.cancel()
        assertEquals(de.luma.gallery.localization.localizedResources(app).getString(de.luma.gallery.R.string.video_missing_clip), shown.single())
    }
    private suspend fun overwritten(source: GalleryMedia) {
        val app = RuntimeEnvironment.getApplication(); TestPlatform.resetFileProvider(app)
        val original = java.io.File.createTempFile("overwritten-", ".mp4", app.cacheDir).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try { assertTrue(ProjectSourceProtection(app, database).protect(source, original, java.util.UUID.randomUUID().toString())) } finally { original.delete() }
        delay(200)
    }
    private fun clipVideo(n: Int) = "content://media/external/video/media/$n".let { GalleryMedia(it, Uri.parse(it), "$n.mp4", "Test", 0, true, 4000) }
    private fun GalleryMedia.isProtected() = uri.authority!!.endsWith(".project-sources")
    // Überschreiben aus dem Projekt gescheitert: der Editor bleibt offen, und jeder weitere Schritt landet im Projekt
    @Test fun aProjectKeepsSavingAfterItsOverwriteFailed() = runBlocking {
        await { vm.state.value.settingsReady }
        vm.beginEditor(clipVideo(1)); vm.saveProject("Film", false, video = VideoRecipe(0, 4000)); await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        val open = vm.state.value.editor!!
        overwritten(clipVideo(1))
        // Dieselbe Sitzung mit derselben Quelle: nach einem gelungenen Überschreiben schließt sie sich daran
        assertEquals(open.token, vm.state.value.editor!!.token); assertEquals(clipVideo(1), vm.state.value.editor!!.source)
        vm.videoDraft(open, VideoRecipe(0, 1000))
        withTimeout(10_000) { while (ProjectRepository(database).find(open.projectId!!)?.video?.endMs != 1000L) delay(10) }
        assertTrue(ProjectRepository(database).find(open.projectId!!)!!.source.isProtected())
    }
    // Unbeteiligtes Projekt offen: ein danach zugefügter Clip ist das neue Video, nicht das alte Original
    @Test fun aClipAddedAfterItsOverwriteIsTheNewVideo() = runBlocking {
        await { vm.state.value.settingsReady }
        ProjectRepository(database).save(clipVideo(3), "Anderes", video = VideoRecipe(0, 4000, extraClips = listOf(VideoClip("c", clipVideo(2), 0, 4000))))
        vm.beginEditor(clipVideo(1)); vm.saveProject("Film", false, video = VideoRecipe(0, 4000)); await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        val open = vm.state.value.editor!!
        overwritten(clipVideo(2))
        vm.videoDraft(open, VideoRecipe(0, 4000, extraClips = listOf(VideoClip("new", clipVideo(2), 0, 1000))))
        withTimeout(10_000) { while (ProjectRepository(database).find(open.projectId!!)?.video?.extraClips?.size != 1) delay(10) }
        assertEquals(clipVideo(2).uri, ProjectRepository(database).find(open.projectId!!)!!.video!!.extraClips.single().source.uri)
    }
    // Ein Clip aus der Cloud wird beim Öffnen noch geprüft, da wird ein anderer überschrieben: der Editor bekommt den umgeleiteten Stand
    @Test fun aProjectOpenedDuringAnOverwriteGetsTheProtectedClip() = runBlocking {
        await { vm.state.value.settingsReady }
        val app = RuntimeEnvironment.getApplication(); val file = java.io.File(app.cacheDir, "slow.mp4").apply { writeBytes(byteArrayOf(1)) }
        val provider = SlowClip(file).apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "gimbo.test.slowclip" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("gimbo.test.slowclip", provider)
        val slow = GalleryMedia("slow", Uri.parse("content://gimbo.test.slowclip/1"), "slow.mp4", "Test", 0, true, 4000)
        val id = ProjectRepository(database).save(clipVideo(1), "Film", video = VideoRecipe(0, 4000, includeSource = false,
            extraClips = listOf(VideoClip("s", slow, 0, 4000), VideoClip("c", clipVideo(2), 0, 4000))))
        try {
            vm.openProject(id)
            assertTrue(withContext(Dispatchers.IO) { provider.asked.await(10, java.util.concurrent.TimeUnit.SECONDS) })
            overwritten(clipVideo(2)); assertNull(vm.state.value.editor)
        } finally { provider.gate.countDown() }
        await { vm.state.value.editor != null }
        assertTrue(vm.state.value.editor!!.video!!.extraClips.last().source.isProtected())
    }
    class SlowClip(private val file: java.io.File) : android.content.ContentProvider() {
        val asked = java.util.concurrent.CountDownLatch(1); val gate = java.util.concurrent.CountDownLatch(1)
        override fun onCreate() = true
        override fun getType(uri: Uri) = "video/mp4"
        override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
            asked.countDown(); gate.await(20, java.util.concurrent.TimeUnit.SECONDS)
            return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): android.database.Cursor? = null
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    }
    private suspend fun openFilm(source: GalleryMedia): de.luma.gallery.model.EditorSession {
        await { vm.state.value.settingsReady }
        vm.beginEditor(source); vm.saveProject("Film", false, video = VideoRecipe(0, 4000)); await { vm.state.value.editor?.projectId != null && !vm.state.value.savingProject }
        return vm.state.value.editor!!
    }
    private suspend fun awaitFilm(id: String, condition: (VideoRecipe) -> Boolean) = withTimeout(10_000) { while (ProjectRepository(database).find(id)?.video?.let(condition) != true) delay(10) }
    // Dieselbe Datei unter anderer Adresse aus der Galerie überschrieben
    @Test fun aProjectKnowingTheFileByAnotherAddressKeepsSaving() = runBlocking {
        val alias = "content://media/external_primary/video/media/1".let { clipVideo(1).copy(id = it, uri = Uri.parse(it)) }
        val open = openFilm(alias)
        overwritten(clipVideo(1)); await { vm.state.value.editor!!.token != open.token }
        assertTrue(vm.state.value.editor!!.source.isProtected())
        vm.videoDraft(vm.state.value.editor!!, VideoRecipe(0, 1000)); awaitFilm(open.projectId!!) { it.endMs == 1000L }
        vm.videoDraft(open, VideoRecipe(0, 2000)); awaitFilm(open.projectId!!) { it.endMs == 2000L }
    }
    // Nach gescheitertem Überschreiben kommt dieselbe Datei unter anderer Adresse als Clip dazu, dann der zweite Versuch
    @Test fun aSecondOverwriteKeepsTheProjectsFirstRedirect() = runBlocking {
        val open = openFilm(clipVideo(1)); overwritten(clipVideo(1))
        val alias = "content://media/external_primary/video/media/1".let { clipVideo(1).copy(id = it, uri = Uri.parse(it)) }
        val clip = listOf(VideoClip("c", alias, 0, 1000))
        vm.videoDraft(open, VideoRecipe(0, 4000, extraClips = clip)); awaitFilm(open.projectId!!) { it.extraClips.size == 1 }
        overwritten(clipVideo(1))
        assertEquals(open.token, vm.state.value.editor!!.token)
        vm.videoDraft(vm.state.value.editor!!, VideoRecipe(0, 3000, extraClips = clip)); awaitFilm(open.projectId!!) { it.endMs == 3000L }
        ProjectRepository(database).find(open.projectId!!)!!.let { assertTrue(it.source.isProtected()); assertTrue(it.video!!.extraClips.single().source.isProtected()) }
    }
    // Der Auftrag kennt sein Projekt: nur so fällt beim Fortsetzen auf, dass dort weiter bearbeitet wurde
    @Test fun anOverwriteFromAProjectRemembersIt() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        de.luma.gallery.data.ExportController.update(de.luma.gallery.data.ExportSnapshot()); de.luma.gallery.data.ExportController.remove(app)
        try {
            val open = openFilm(clipVideo(1)); vm.overwriteVideo(open.source, VideoRecipe(0, 1000))
            withTimeout(10_000) { while (de.luma.gallery.data.ExportController.read(app) == null) delay(10) }
            assertEquals(open.projectId, de.luma.gallery.data.ExportController.read(app)!!.projectId)
        } finally { de.luma.gallery.data.ExportController.remove(app); de.luma.gallery.data.ExportController.update(de.luma.gallery.data.ExportSnapshot()) }
    }
}
