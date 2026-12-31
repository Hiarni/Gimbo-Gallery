package de.luma.gallery.ui

import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.data.ProjectDatabase
import de.luma.gallery.data.ProjectRepository
import de.luma.gallery.data.TestPlatform
import de.luma.gallery.model.GalleryMedia
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class VideoEditorFlowTest {
    @get:Rule val compose = activityRule()

    @Test fun completeEditorOpensWithTimelinePreviewAndCanClose() {
        withEditor { vm, _, _ ->
            editorTitle().assertExists()
            compose.onNodeWithContentDescription("Mehr").performClick(); compose.onNodeWithText("Projekt speichern").assertIsEnabled().performClick(); compose.onNode(hasText("Abbrechen") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("Clip-Vorschau").performScrollTo().performClick()
            compose.onNodeWithText("Ganzes Video").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Zeitleiste abspielen").performClick()
            compose.onNodeWithContentDescription("Schließen").performClick()
            compose.runOnIdle { Assert.assertNull(vm.state.value.editor) }
        }
    }

    @Test fun missingSourceShowsRetryAndKeepsEditorToolsAndDraftAvailable() {
        withEditor(missing = true) { vm, source, file ->
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Vorschau erneut laden").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Mehr").performClick(); compose.onNodeWithText("Projekt speichern").assertIsEnabled().performClick(); compose.onNode(hasText("Abbrechen") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithText("Vorschau erneut laden").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Vorschau erneut laden").fetchSemanticsNodes().isNotEmpty() }
            Assert.assertEquals(source.durationMs, vm.state.value.editor!!.video!!.endMs)
            File("src/androidTest/assets/fixture.mp4").copyTo(file, overwrite = true)
            compose.onNodeWithText("Vorschau erneut laden").performClick()
            editorTitle().assertExists()
            compose.onNodeWithContentDescription("Schließen").performClick()
            compose.runOnIdle { Assert.assertNull(vm.state.value.editor) }
        }
    }

    @Test fun unknownDurationDoesNotSeekAnUnconfiguredPlayerOrEnableExport() {
        withEditor(duration = 0) { vm, _, _ ->
            editorTitle().assertExists()
            compose.onNode(hasText("Speichern") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).assertIsNotEnabled()
            compose.onNodeWithContentDescription("Schließen").performClick()
            compose.runOnIdle { Assert.assertNull(vm.state.value.editor) }
        }
    }

    // Auf schmalen Bildschirmen steht der Titel nur als Seitentitel für Bildschirmleser bereit
    private fun editorTitle() = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Video bearbeiten"))

    @Test fun saveDialogSurvivesRotation() {
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        withEditor(restore = restore) { _, _, _ ->
            compose.onNode(hasText("Speichern") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
            compose.onNodeWithText("Kopie speichern").assertExists()
            // Androids Rückfrage zum Überschreiben kann offen sein; ihr Ergebnis braucht den Dialog nach dem Drehen noch
            restore.emulateSavedInstanceStateRestore()
            compose.onNodeWithText("Kopie speichern").assertExists()
        }
    }

    @Test fun projectAndTrimInputSurviveRotation() {
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        withEditor(restore = restore) { _, _, _ ->
            compose.onNodeWithContentDescription("Mehr").performClick(); compose.onNodeWithText("Projekt speichern").performClick()
            compose.onNodeWithText("Projektname").performTextReplacement("Urlaub")
            restore.emulateSavedInstanceStateRestore()
            compose.onNode(hasSetTextAction() and hasText("Urlaub")).assertExists()
            compose.onNode(hasText("Abbrechen") and hasAnyAncestor(isDialog())).performClick()
            compose.onNodeWithContentDescription("Schnittzeiten genau eingeben").performScrollTo().performClick()
            compose.onNodeWithText("Anfang · hh:mm:ss.mmm").performTextReplacement("00:00:01.234")
            restore.emulateSavedInstanceStateRestore()
            compose.onNode(hasSetTextAction() and hasText("00:00:01.234")).assertExists()
        }
    }

    // Während die Musik noch eingelesen wird, geht der Schnitt weiter: beides muss danach im Projekt sein
    @Test fun editsMadeWhileMusicIsImportedAreKept() {
        val app = RuntimeEnvironment.getApplication(); val uri = Uri.parse("content://gimbo.test.music/song")
        val provider = MusicProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "gimbo.test.music" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("gimbo.test.music", provider)
        ShadowMediaMetadataRetriever.addMetadata(DataSource.toDataSource(app, uri), MediaMetadataRetriever.METADATA_KEY_DURATION, "5000")
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {
                dispatchResult(requestCode, android.app.Activity.RESULT_OK, android.content.Intent().setData(uri))
            }
        }
        withEditor(registry = registry) { vm, _, _ ->
            try {
                val tool = { name: String -> compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("editor_areas"))).performClick() }
                tool("Ton")
                compose.onNodeWithText("Musik hinzufügen").performScrollTo().performClick()
                compose.waitForIdle()
                tool("Clips")
                compose.onNodeWithText("Lautstärke").performScrollTo().performClick()
                // Zwei Schnitte: erst ab dem zweiten arbeitete das Einlesen mit einem veralteten Stand
                compose.onNodeWithText("Ton entfernen").performScrollTo().performClick()
                compose.runOnIdle { Assert.assertTrue(vm.state.value.editor!!.video!!.mute) }
                compose.onNodeWithText("Ton entfernen").performScrollTo().performClick()
                compose.runOnIdle { Assert.assertFalse(vm.state.value.editor!!.video!!.mute); Assert.assertNull(vm.state.value.editor!!.video!!.music) }
            } finally { provider.gate.countDown() }
            compose.waitUntil(10_000) { compose.runOnIdle { vm.state.value.editor!!.video!!.music != null } }
            compose.runOnIdle { Assert.assertFalse(vm.state.value.editor!!.video!!.mute) }
        }
    }
    // Aus der Cloud dauert das Einlesen: Drehen verwarf die gewählte Datei, und Speichern ging schon ohne sie
    @Test fun musicStillArrivesAfterTurningThePhoneAndBlocksSavingUntilThen() {
        val app = RuntimeEnvironment.getApplication(); val uri = Uri.parse("content://gimbo.test.slow/song")
        val provider = MusicProvider().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "gimbo.test.slow" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("gimbo.test.slow", provider)
        ShadowMediaMetadataRetriever.addMetadata(DataSource.toDataSource(app, uri), MediaMetadataRetriever.METADATA_KEY_DURATION, "5000")
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {
                dispatchResult(requestCode, android.app.Activity.RESULT_OK, android.content.Intent().setData(uri))
            }
        }
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        val save = hasText("Speichern") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        withEditor(restore = restore, registry = registry) { vm, _, _ ->
            try {
                compose.onNode(hasText("Ton") and hasAnyAncestor(hasTestTag("editor_areas"))).performClick()
                compose.onNodeWithText("Musik hinzufügen").performScrollTo().performClick()
                compose.onNode(save).assertIsNotEnabled()
                restore.emulateSavedInstanceStateRestore()
                compose.onNode(save).assertIsNotEnabled()
            } finally { provider.gate.countDown() }
            compose.waitUntil(10_000) { compose.runOnIdle { vm.state.value.editor!!.video!!.music != null } }
            compose.onNode(save).assertIsEnabled()
        }
    }
    // Übergänge zeigt die Clip-Vorschau nicht: dort läuft immer die ganze Zeitleiste
    @Test fun toolsTheClipPreviewCannotShowUseTheWholeTimeline() {
        withEditor { _, _, _ ->
            compose.onNodeWithText("Clip-Vorschau").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Ausschnitt abspielen").assertExists()
            compose.onNodeWithText("Übergang").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Zeitleiste abspielen").assertExists()
            compose.onNodeWithText("Clip-Vorschau").assertIsNotEnabled()
            compose.onNodeWithText("Länge").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Ausschnitt abspielen").assertExists()
        }
    }
    @Test fun aVideoUnderHalfASecondSaysWhyNothingCanBeSaved() {
        withEditor(duration = 400) { _, _, _ ->
            compose.onNodeWithText("Bitte einen gültigen Ausschnitt von mindestens 0,5 Sekunden wählen.").assertExists()
            compose.onNodeWithText("Clips hinzufügen").assertIsNotEnabled()
        }
    }
    // Der unlesbare Clip ist entfernt: die Vorschau versucht es von selbst wieder
    @Test fun thePreviewRecoversWhenTheClipsChange() {
        var sources by mutableStateOf(listOf("gut", "fort")); var fail: ((Exception) -> Unit)? = null
        compose.setContent { VideoPreview(Uri.EMPTY, {}, sources) { failure -> fail = failure; androidx.compose.material3.Text("Bild") } }
        compose.runOnIdle { fail!!(java.io.IOException()) }
        compose.onNodeWithText("Vorschau erneut laden").assertExists()
        compose.runOnIdle { sources = listOf("gut") }
        compose.onNodeWithText("Bild").assertExists()
    }
    // Während des Einlesens wurde der letzte Platz belegt: Hinweis statt Stille, und die Freigabe der Datei geht zurück
    @Test fun aRejectedImportSaysSoAndReturnsTheFilePermission() {
        val app = RuntimeEnvironment.getApplication(); val uri = Uri.parse("content://gimbo.test.full/clip")
        fun held() = app.contentResolver.persistedUriPermissions.any { it.uri == uri }
        withEditor { vm, _, _ ->
            compose.runOnIdle {
                val token = vm.state.value.editor!!.token
                vm.importForVideo(token, listOf(uri)) { Assert.assertTrue(held()); de.luma.gallery.model.VideoImport(token, apply = { throw IllegalArgumentException() }) }
            }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Der Clip oder die Tondatei konnte nicht hinzugefügt werden", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(10_000) { compose.runOnIdle { !held() } }
            // Der Abspielfehler der Vorschau kommt je nach Last vorher oder nachher und verdrängt den Hinweis nicht
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Vorschau erneut laden").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Der Clip oder die Tondatei konnte nicht hinzugefügt werden", substring = true).assertExists()
        }
    }
    class MusicProvider : android.content.ContentProvider() {
        val gate = java.util.concurrent.CountDownLatch(1)
        override fun onCreate() = true
        override fun getType(uri: Uri): String { gate.await(20, java.util.concurrent.TimeUnit.SECONDS); return "audio/mpeg" }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): android.database.Cursor? = null
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun update(uri: Uri, values: android.content.ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    }

    private fun withEditor(missing: Boolean = false, duration: Long = 3000,
        restore: androidx.compose.ui.test.junit4.StateRestorationTester? = null,
        registry: androidx.activity.result.ActivityResultRegistry = compose.activity.activityResultRegistry,
        action: (GalleryViewModel, GalleryMedia, File) -> Unit) {
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val app = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma", 0).edit().clear().commit()
        val database = Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build()
        val store = ViewModelStore()
        val vm = GalleryViewModel(app, ProjectRepository(database))
        ViewModelProvider(store, viewModelFactory { initializer { vm } })[GalleryViewModel::class.java]
        val file = File(app.cacheDir, "video-editor-entry.mp4")
        if (missing) file.delete() else File("src/androidTest/assets/fixture.mp4").copyTo(file, overwrite = true)
        val source = GalleryMedia("entry", Uri.fromFile(file), "Video.mp4", "Camera", 0, true, duration)
        val dataSource = DataSource.toDataSource(app, source.uri)
        ShadowMediaMetadataRetriever.addMetadata(dataSource, MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH, "320")
        ShadowMediaMetadataRetriever.addMetadata(dataSource, MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT, "240")
        try {
            vm.beginEditor(source)
            val content: @androidx.compose.runtime.Composable () -> Unit = {
                val state by vm.state.collectAsState()
                LumaTheme(state.settings) { Surface {
                    CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) { state.editor?.let { VideoEditor(source, vm, it, vm::closeEditor) } }
                } }
            }
            if (restore != null) restore.setContent(content) else compose.setContent(content)
            action(vm, source, file)
        } finally { compose.runOnIdle { vm.closeEditor(); TestPlatform.clearViewModels(store, vm) }; database.close(); file.delete() }
    }
}
