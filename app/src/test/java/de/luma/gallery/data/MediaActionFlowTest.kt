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
