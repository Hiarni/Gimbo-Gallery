package de.luma.gallery.ui

import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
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

// Vom Knopf bis zur Anfrage an Android: mit „Medien verwalten“ fragt nur die Galerie, ohne nur Android
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteFlowUiTest {
    @get:Rule val compose = activityRule()
    private val provider = TrashRepositoryTest.TestMediaProvider()
    private lateinit var database: ProjectDatabase
    private val store = ViewModelStore()
    private lateinit var vm: GalleryViewModel

    @Before fun setup() {
        Dispatchers.setMain(android.os.Handler(android.os.Looper.getMainLooper()).asCoroutineDispatcher())
        val app = RuntimeEnvironment.getApplication()
        PermissionSetup.markDone(app)
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO)
        provider.rows += TrashRepositoryTest.Row(1, trashed = false); provider.rows += TrashRepositoryTest.Row(2, trashed = false)
        provider.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", provider)
        database = Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build()
        vm = GalleryViewModel(app, ProjectRepository(database))
        ViewModelProvider(store, viewModelFactory { initializer { vm } })[GalleryViewModel::class.java]
    }
    @After fun cleanup() { compose.runOnIdle { TestPlatform.clearViewModels(store, vm) }; database.close(); Dispatchers.resetMain() }

    private fun open(manageMedia: Boolean) {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.getSystemService(android.app.AppOpsManager::class.java)).setMode("android:manage_media", android.os.Process.myUid(), app.packageName,
            if (manageMedia) android.app.AppOpsManager.MODE_ALLOWED else android.app.AppOpsManager.MODE_ERRORED)
        assertEquals(manageMedia, PermissionSetup.manageMedia(app))
        compose.setContent { GalleryApp(vm) }
        until { !vm.state.value.loading && vm.state.value.media.size == 2 }
    }
    private fun until(condition: () -> Boolean) = compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); condition() }
    private fun question() = compose.onAllNodesWithText("In den Papierkorb").fetchSemanticsNodes().size

    @Test fun theGalleryAsksWhenAndroidStaysSilent() {
        open(manageMedia = true)
        // Auswahl
        compose.onNodeWithContentDescription("1.jpg").performTouchInput { longClick() }
        compose.onNodeWithText("Löschen").performClick(); compose.waitForIdle()
        assertEquals(1, question()); assertTrue(provider.requests.isEmpty()); assertNull(vm.state.value.pendingMediaAction)
        compose.onNodeWithText("Abbrechen").performClick(); compose.waitForIdle()
        assertEquals(0, question()); assertTrue(provider.requests.isEmpty())
        // Erst der Knopf im Blatt schickt die Anfrage los
        compose.onNodeWithText("Löschen").performClick(); compose.onNodeWithText("In den Papierkorb").performClick()
        until { provider.requests.isNotEmpty() }
        assertEquals(1, provider.requests.size)
    }

    @Test fun theViewerAsksToo() {
        open(manageMedia = true)
        compose.onNodeWithContentDescription("1.jpg").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Löschen").performClick(); compose.waitForIdle()
        assertEquals(1, question()); assertTrue(provider.requests.isEmpty())
    }

    @Test fun onlyAndroidAsksWithoutTheAccess() {
        open(manageMedia = false)
        compose.onNodeWithContentDescription("1.jpg").performTouchInput { longClick() }
        compose.onNodeWithText("Löschen").performClick()
        until { provider.requests.isNotEmpty() }
        assertEquals(0, question()); assertEquals(1, provider.requests.size)
    }
}
