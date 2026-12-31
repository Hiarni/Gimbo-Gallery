package de.luma.gallery.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.lifecycle.*
import androidx.lifecycle.viewmodel.*
import androidx.room.Room
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.data.*
import de.luma.gallery.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import java.io.File

/** Der Fotoeditor auf Handy, Handy quer, kleinem Handy mit großer Schrift und Tablet: alles erreichbar, nichts überdeckt. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-w360dp-h720dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
@OptIn(ExperimentalCoroutinesApi::class)
class EditorLayoutTest {
    @get:Rule val compose = activityRule()
    @Before fun setup() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun reset() { Dispatchers.resetMain() }

    @Test fun phone() = checkEveryArea("handy", 1f)
    @Test fun phoneInLightDesign() = checkEveryArea("hell", 1f, ThemeMode.LIGHT)
    @Test @Config(qualifiers = "de-w320dp-h569dp") fun smallPhoneWithLargeText() = checkEveryArea("klein", 1.8f)
    @Test @Config(qualifiers = "de-w720dp-h340dp-land") fun phoneSideways() = checkEveryArea("quer", 1f)
    @Test @Config(qualifiers = "de-w1280dp-h800dp-land") fun tablet() = checkEveryArea("tablet", 1f)

    private fun area(name: String) = hasText(name) and hasAnyAncestor(hasTestTag("editor_areas"))

    private fun checkEveryArea(name: String, scale: Float, theme: ThemeMode = ThemeMode.DARK) = editor(scale, theme) { vm ->
        val areas = listOf("Zuschneiden", "Anpassen", "Filter", "Markieren")
        for (current in areas) {
            compose.onNode(area(current)).performClick()
            compose.waitForIdle()
            picture("$name-$current")
            val panel = bounds(hasTestTag("editor_controls"))
            areas.forEach {
                val button = bounds(area(it))
                assertTrue("$current/$it $button $panel", button.width > 0 && button.left >= panel.left && button.right <= panel.right && button.top >= panel.top && button.bottom <= panel.bottom)
            }
            val save = bounds(hasText("Speichern"))
            val root = compose.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().boundsInRoot
            assertTrue("$current Speichern $save $root", save.right <= root.right && save.height > 0)
            // Vorschau und Bedienfeld überlappen nicht
            val preview = compose.onAllNodes(hasContentDescription("Bearbeitungsvorschau") or hasContentDescription("Bild für Zuschnitt") or hasContentDescription("Zeichenfläche")).onFirst().fetchSemanticsNode().boundsInRoot
            assertTrue("$current $preview $panel", preview.height > 60 && (preview.bottom <= panel.top || preview.right <= panel.left))
        }
        compose.onNode(area("Anpassen")).performClick()
        AdjustTool.entries.forEach { tool ->
            compose.onNodeWithText(RuntimeEnvironment.getApplication().getString(tool.label)).let { if (name == "tablet") it else it.performScrollTo() }.performClick().assertIsSelected()
        }
        picture("$name-Bereich")
        compose.onNodeWithText("Speichern").performClick()
        compose.waitForIdle()
        val sheet = bounds(hasTestTag("confirm_sheet"))
        listOf("Kopie speichern", "Original überschreiben", "Abbrechen").forEach {
            val button = bounds(hasText(it))
            assertTrue("$it $button $sheet", button.top >= sheet.top && button.bottom <= sheet.bottom && button.right <= sheet.right)
        }
        compose.onNodeWithText("Abbrechen").performClick()
        compose.runOnIdle { assertEquals(PhotoRecipe(), vm.state.value.editor!!.photo ?: PhotoRecipe()) }
    }

    @Test fun holdingThePictureShowsTheOriginalOnlyWhileTouching() = editor(1f) {
        compose.onNodeWithContentDescription("Bearbeitungsvorschau").performTouchInput { down(center); advanceEventTime(400); move() }
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Original").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Original").performTouchInput { up() }
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Bearbeitungsvorschau").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Vergleichen").assertIsOff()
    }

    @Test fun rotatingTheCropTurnsTheFrameAndKeepsTheChosenTool() = editor(1f) { vm ->
        compose.onNodeWithText("Zuschneiden").performClick()
        compose.onNodeWithText("4:3").performClick()
        compose.onNodeWithText("Drehen").performClick()
        compose.runOnIdle {
            val recipe = vm.state.value.editor!!.photo!!
            assertEquals(1, recipe.quarterTurns); assertEquals(3f / 4, recipe.cropRatio!!, .001f)
        }
        compose.onNodeWithText("Format").assertIsSelected()
        compose.onNodeWithText("Quer neigen").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Horizontale Perspektive").performSemanticsAction(SemanticsActions.SetProgress) { it(.2f) }
        compose.runOnIdle { assertEquals(.2f, vm.state.value.editor!!.photo!!.perspectiveX, .0001f) }
        compose.onNodeWithText("Quer neigen").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "geändert"))
    }

    @Test fun resetAllIsInTheMenuAndCanBeUndone() = editor(1f) { vm ->
        compose.onNodeWithText("Kontrast").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Kontrast").performSemanticsAction(SemanticsActions.SetProgress) { it(1.4f) }
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Alle Änderungen zurücksetzen").performClick()
        compose.runOnIdle { assertEquals(PhotoRecipe(), vm.state.value.editor!!.photo) }
        compose.onNodeWithContentDescription("Mehr").performClick()
        compose.onNodeWithText("Alle Änderungen zurücksetzen").assertIsNotEnabled()
        compose.onNodeWithText("Projekt speichern").performClick()
        compose.onNodeWithText("Abbrechen").performClick()
        compose.onNodeWithContentDescription("Rückgängig").performClick()
        compose.runOnIdle { assertEquals(1.4f, vm.state.value.editor!!.photo!!.contrast, .0001f) }
    }

    private fun bounds(matcher: SemanticsMatcher) = compose.onNode(matcher).fetchSemanticsNode().boundsInRoot

    // Zum Ansehen beim Umbauen, wie die übrigen Bilder unter build/
    private fun picture(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(image))
        File("build/editor/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
    }

    private fun editor(scale: Float, theme: ThemeMode = ThemeMode.DARK, action: (GalleryViewModel) -> Unit) {
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        val database = Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build()
        val store = ViewModelStore()
        val vm = GalleryViewModel(app, ProjectRepository(database))
        ViewModelProvider(store, viewModelFactory { initializer { vm } })[GalleryViewModel::class.java]
        try {
            val file = File(app.cacheDir, "editor-layout.png")
            val bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
            for (y in 0 until 320) for (x in 0 until 480) bitmap.setPixel(x, y, android.graphics.Color.rgb(x / 2, 90 + y / 3, 220 - x / 4))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
            val source = GalleryMedia("layout", Uri.fromFile(file), "Bild.png", "Test", 0)
            vm.beginEditor(source)
            compose.setContent {
                val state by vm.state.collectAsState()
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    LumaTheme(state.settings.copy(theme = theme)) { Surface(color = MaterialTheme.colorScheme.background) { PhotoEditor(source, vm, state.editor!!, {}) } }
                }
            }
            compose.waitUntil(15_000) { compose.onAllNodesWithContentDescription("Bearbeitungsvorschau").fetchSemanticsNodes().isNotEmpty() && vm.state.value.settingsReady }
            action(vm)
        } finally { compose.runOnIdle { TestPlatform.clearViewModels(store, vm) }; database.close() }
    }
}
