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
            assertEquals(1, BackupController.read(app)!!.getJSONArray("media").length())
        } finally {
            gate.countDown(); provider.gate = null
            TestPlatform.clearViewModels(fresh, restarted)
            BackupController.update(BackupSnapshot()); java.io.File(app.filesDir, "gimbo-backup-task.json").delete()
        }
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

    // Andere Apps dürfen die Galerie nur content:// öffnen lassen: ein file://-Pfad läse mit den Rechten der Galerie, auch ihre privaten Dateien
    @Test fun otherAppsCannotOpenFilePathsThroughTheGallery() = runBlocking {
        val private = java.io.File(RuntimeEnvironment.getApplication().filesDir, "secret.jpg").apply { writeBytes(byteArrayOf(1)) }
        vm.openExternal(de.luma.gallery.ExternalKind.VIEW, android.net.Uri.fromFile(private), "image/jpeg").join()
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
        assertEquals(mapOf("album" to "new-1", "other" to "keep"), vm.state.value.settings.albumCovers)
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
        assertNull(vm.searchTable)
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
}
