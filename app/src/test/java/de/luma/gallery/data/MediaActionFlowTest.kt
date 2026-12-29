package de.luma.gallery.data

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
class MediaActionFlowTest {
    private lateinit var database: ProjectDatabase
    private lateinit var store: ViewModelStore
    private lateinit var vm: GalleryViewModel
    private lateinit var provider: TrashRepositoryTest.TestMediaProvider
    private val item = GalleryMedia("content://media/external/images/media/1", Uri.parse("content://media/external/images/media/1"), "Foto.jpg", "Test", 0)

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        app.getSharedPreferences("luma-trash-policy", 0).edit().clear().commit()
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

    private suspend fun await(condition: () -> Boolean) = withTimeout(10_000) { while (!condition()) delay(10) }

    // Favoriten und Archiv kommen beim Laden der Bibliothek mit (im Hintergrund gelesen), nicht schon beim Bau des ViewModels
    @Test fun storedFavoritesAndArchiveArriveWithTheLibrary() = runBlocking {
        RuntimeEnvironment.getApplication().getSharedPreferences("gimbo-marks", 0).edit().clear()
            .putBoolean("moved", true).putStringSet("favorites", setOf(item.id)).putStringSet("archived", setOf("other")).commit()
        try {
            vm.refresh()
            await { !vm.state.value.loading && vm.state.value.favorites.isNotEmpty() }
            assertEquals(setOf(item.id), vm.state.value.favorites)
            assertEquals(setOf("other"), vm.state.value.archived)
        } finally { RuntimeEnvironment.getApplication().getSharedPreferences("gimbo-marks", 0).edit().clear().commit() }
    }

    // Scheitert das Laden (MediaStore startet neu), stehen Favoriten und Importe trotzdem bereit
    @Test fun marksArriveEvenWhenTheLibraryFailsToLoad() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        vm.refresh(); await { !vm.state.value.loading && vm.state.value.error == null }
        app.getSharedPreferences("gimbo-marks", 0).edit().clear().putBoolean("moved", true).putStringSet("favorites", setOf(item.id)).commit()
        app.getSharedPreferences("luma", 0).edit().putStringSet("imports", setOf("content://imports.test/x")).commit()
        ShadowContentResolver.registerProviderInternal("media", object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = null
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor? = null
            override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
        }.apply { attachInfo(app, ProviderInfo().apply { authority = "media" }) })
        try {
            vm.refresh()
            await { vm.state.value.error != null && !vm.state.value.loading }
            assertEquals(setOf(item.id), vm.state.value.favorites)
            assertEquals(setOf("content://imports.test/x"), vm.state.value.importedReferences)
        } finally { app.getSharedPreferences("gimbo-marks", 0).edit().clear().commit() }
    }

    @Test fun trashDeadlineIsRecordedBeforeTheSystemDialogAndForgottenOnCancel() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = false)
        await { !vm.state.value.settingsLoading && !vm.state.value.loading }
        val retention = TrashRetention(RuntimeEnvironment.getApplication())
        assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, listOf(item)))
        assertNotNull(retention.deadline(item))
        vm.completeMediaAction(false)
        assertNull(retention.deadline(item))
        assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, listOf(item)))
        vm.completeMediaAction(true)
        assertNotNull(retention.deadline(item))
        assertTrue(vm.lastMediaActionSucceeded)
    }

    // Zwischen zwei Android-Fragen holt eine andere App ein Foto zurück: der nächste Schritt darf es nicht mehr nennen
    @Test fun everyFurtherStepOnlyDeletesWhatIsStillInTheTrash() = runBlocking {
        await { !vm.state.value.settingsLoading && !vm.state.value.loading }
        val many = (1L..4500L).map { item.copy(id = "content://media/external/images/media/$it", uri = Uri.parse("content://media/external/images/media/$it")) }
        many.indices.forEach { provider.rows += TrashRepositoryTest.Row(it + 1L) }
        fun lastUris() = provider.requests.last().second.getParcelable<android.content.ClipData>("clip_data")!!.let { c -> (0 until c.itemCount).map { c.getItemAt(it).uri } }
        assertNotNull(vm.prepareMediaAction(MediaAction.DELETE, many, trashed = true))
        provider.rows[2500].trashed = false
        assertTrue(vm.recheckRest(true)); await { vm.stepChecked.value == 1L }
        assertNotNull(vm.confirmMediaAction(true)); assertFalse(many[2500].uri in lastUris()); assertEquals(2000, lastUris().size)
        // Ohne Antwort der Mediathek bleibt es bei dem, was schon bestätigt ist
        provider.failQueries = true
        assertTrue(vm.recheckRest(true)); await { vm.stepChecked.value == 2L }
        assertFalse(vm.stepAllowed); assertNull(vm.confirmMediaAction(vm.stepAllowed))
        assertEquals(4000, vm.lastActionItems.size); assertFalse(many[2500] in vm.lastActionItems); assertEquals(2, provider.requests.size)
        provider.failQueries = false
        // Aus der Galerie gelöscht: dort gibt es nichts nachzusehen
        assertNotNull(vm.prepareMediaAction(MediaAction.DELETE, many)); assertFalse(vm.recheckRest(true)); vm.completeMediaAction(false)
        assertNotNull(vm.prepareMediaAction(MediaAction.DELETE, many, trashed = true)); assertFalse(vm.recheckRest(false)); vm.completeMediaAction(false)
    }

    // Android nimmt höchstens 2000 Medien je Anfrage: mehr läuft in Schritten, und ein Abbruch meldet nur, was schon erledigt ist
    @Test fun aHugeTrashIsHandledInSeveralSystemRequests() = runBlocking {
        await { !vm.state.value.settingsLoading && !vm.state.value.loading }
        val many = (1L..4500L).map { item.copy(id = "content://media/external/images/media/$it", uri = Uri.parse("content://media/external/images/media/$it")) }
        val sizes = { provider.requests.map { r -> r.second.getParcelable<android.content.ClipData>("clip_data")!!.itemCount } }
        assertNotNull(vm.prepareMediaAction(MediaAction.DELETE, many))
        assertNotNull(vm.confirmMediaAction(true)); assertNotNull(vm.confirmMediaAction(true))
        assertEquals(listOf(2000, 2000, 500), sizes())
        assertNotNull(vm.state.value.pendingMediaAction)
        assertNull(vm.confirmMediaAction(true))
        assertTrue(vm.lastMediaActionSucceeded); assertEquals(4500, vm.lastActionItems.size); assertNull(vm.state.value.pendingMediaAction)

        val retention = TrashRetention(RuntimeEnvironment.getApplication())
        assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, many))
        assertNotNull(vm.confirmMediaAction(true)); assertNull(vm.confirmMediaAction(false))
        assertTrue(vm.lastMediaActionSucceeded); assertEquals(many.take(2000), vm.lastActionItems)
        assertNotNull(retention.deadline(many[1999])); assertNull(retention.deadline(many[2000]))

        assertNotNull(vm.prepareMediaAction(MediaAction.RESTORE, many.take(3)))
        assertNull(vm.confirmMediaAction(false))
        assertFalse(vm.lastMediaActionSucceeded); assertTrue(vm.lastActionItems.isEmpty())
    }

    // Android 10: das System fragt je Foto; Abbruch beim zweiten lässt das erste gelöscht, die Oberfläche muss es als erledigt kennen
    @Test @Config(sdk = [29]) fun aLegacyDeleteCancelledHalfwayReportsWhatWasAlreadyDeleted() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = false)
        await { !vm.state.value.loading }
        val app = RuntimeEnvironment.getApplication()
        val second = item.copy(id = "content://media/external/images/media/2", uri = Uri.parse("content://media/external/images/media/2"))
        val asking = object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String? = "image/jpeg"
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor? = null
            override fun insert(uri: Uri, v: android.content.ContentValues?): Uri? = null
            override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
            override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int {
                if (uri.lastPathSegment == "1") return 1
                val intent = android.app.PendingIntent.getActivity(app, 0, android.content.Intent(), android.app.PendingIntent.FLAG_IMMUTABLE)
                throw android.app.RecoverableSecurityException(SecurityException("owned by camera"), "Erlauben?",
                    android.app.RemoteAction(android.graphics.drawable.Icon.createWithBitmap(android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)), "Erlauben", "Erlauben", intent))
            }
        }
        asking.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", asking)
        assertTrue(vm.startLegacyDelete(listOf(item.copy(size = 3_000), second.copy(size = 5_000))))
        await { vm.legacySender.value != null }
        val messages = mutableListOf<String>()
        val listening = launch(Dispatchers.Unconfined) { vm.messages.collect { messages += it } }
        vm.continueLegacyDelete(false)
        listening.cancel()
        assertFalse(vm.lastMediaActionSucceeded)
        assertEquals(mapOf(item.id to 3_000L), vm.legacyDeleted)
        // Den Teilerfolg meldet die Oberfläche; „abgebrochen“ daneben klänge, als wäre nichts gelöscht
        assertFalse("$messages", app.getString(de.luma.gallery.R.string.action_canceled) in messages)
    }

    @Test fun legacyDeleteReportsBusyInsteadOfThrowingAndMessagesNeverBlock() = runBlocking {
        provider.rows += TrashRepositoryTest.Row(1, trashed = false)
        await { !vm.state.value.loading }
        assertNotNull(vm.prepareMediaAction(MediaAction.TRASH, listOf(item)))
        assertFalse(vm.startLegacyDelete(listOf(item)))
        assertEquals(MediaAction.TRASH, vm.state.value.pendingMediaAction?.action)
        withTimeout(2_000) { repeat(20) { assertNull(vm.prepareMediaAction(MediaAction.DELETE, listOf(item))) } }
        vm.completeMediaAction(false)
        assertNull(vm.state.value.pendingMediaAction)
    }
}
