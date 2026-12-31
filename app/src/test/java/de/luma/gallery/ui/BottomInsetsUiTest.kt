package de.luma.gallery.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

// Drei-Tasten-Navigation: keine Seite darf Bedienelemente unter die Systemtasten legen, auch nicht nach dem Wechsel
// von einer Seite mit unterer Leiste zu einer ohne (dort galt der Abstand sonst weiter als erledigt)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@OptIn(ExperimentalCoroutinesApi::class)
class BottomInsetsUiTest {
    @get:Rule val compose = activityRule()
    private val provider = TrashRepositoryTest.TestMediaProvider()
    private lateinit var database: ProjectDatabase
    private val store = ViewModelStore()
    private lateinit var vm: GalleryViewModel
    private val bar = 48

    @Before fun setup() {
        Dispatchers.setMain(android.os.Handler(android.os.Looper.getMainLooper()).asCoroutineDispatcher())
        val app = RuntimeEnvironment.getApplication()
        PermissionSetup.markDone(app)
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES, android.Manifest.permission.READ_MEDIA_VIDEO)
        (1L..3L).forEach { provider.rows += TrashRepositoryTest.Row(it, trashed = false) }
        provider.attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", provider)
        database = Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build()
        vm = GalleryViewModel(app, ProjectRepository(database))
        ViewModelProvider(store, viewModelFactory { initializer { vm } })[GalleryViewModel::class.java]
        compose.setContent { GalleryApp(vm) }
        until { !vm.state.value.loading && vm.state.value.media.size == 3 }
        showBars()
    }
    private fun showBars() {
        compose.runOnUiThread {
            val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            ViewCompat.dispatchApplyWindowInsets(view, WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bar))
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 24, 0, 0)).build())
        }
        compose.waitForIdle()
    }
    @After fun cleanup() { compose.runOnIdle { TestPlatform.clearViewModels(store, vm) }; database.close(); Dispatchers.resetMain() }
    private fun until(condition: () -> Boolean) = compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); condition() }

    private fun assertFree(page: String) {
        compose.waitForIdle()
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val buttons = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
        assertTrue("$page zeigt nichts", buttons.isNotEmpty())
        val covered = buttons.map { it.boundsInRoot }.filter { it != Rect.Zero && it.height < root.height / 2 && it.bottom > root.bottom - bar }
        assertTrue("$page: $covered liegen unter den Systemtasten (Rand ${root.bottom - bar})", covered.isEmpty())
    }
    // Der Abstand darf auch nicht doppelt zählen, sonst bleibt über den Systemtasten ein leerer Streifen
    private fun assertFlush(tag: String) {
        val edge = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom - bar
        assertEquals(tag, edge, compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.bottom, 1f)
    }
    private fun menu(entry: String) {
        compose.onNodeWithContentDescription("Mehr").performClick(); compose.waitForIdle()
        compose.onNodeWithText(entry).performScrollTo().performClick(); compose.waitForIdle()
    }

    @Test fun theLibraryItselfStaysAboveTheSystemKeys() = assertFree("Fotos")
    @Test fun reviewKeepsItsButtonsAboveTheSystemKeys() {
        compose.onNodeWithText("Aussortieren").performClick(); compose.waitForIdle()
        compose.onNodeWithTag("review_home").performScrollToNode(hasText("Neueste"))
        compose.onNodeWithText("Neueste").performClick(); compose.waitForIdle()
        compose.onNodeWithTag("review_card").assertExists()
        assertFree("Aussortieren")
    }
    @Test fun duplicatesEndAboveTheSystemKeys() {
        menu("Duplikate finden")
        assertFlush("duplicates_list")
        assertFree("Duplikate")
    }
    @Test fun theViewerKeepsItsActionsAboveTheSystemKeys() {
        compose.onNodeWithContentDescription("1.jpg").performClick(); compose.waitForIdle()
        // Im hellen Design schaltet die Vollansicht auf helle Systemsymbole; Robolectric meldet dabei seine eigenen, leeren Leisten
        showBars()
        assertFree("Vollbild")
    }
    @Test fun theTrashStaysAboveTheSystemKeys() {
        menu("Papierkorb"); assertFree("Papierkorb")
    }
}
