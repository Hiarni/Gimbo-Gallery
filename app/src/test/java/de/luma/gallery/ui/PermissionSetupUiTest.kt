package de.luma.gallery.ui

import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import de.luma.gallery.model.AppSettings
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de")
class PermissionSetupUiTest {
    // Drehen, während Android nach Benachrichtigungen fragt: die Aufgabe startet danach trotzdem
    @Test fun aTaskStartsAfterRotatingDuringTheNotificationQuestion() {
        var launched: Int? = null; var answer = false; var started = 0; var start: () -> Unit = {}
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) { launched = requestCode }
        }
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent {
            // Wie im echten Ablauf liegt die Antwort schon bereit, wenn die Seite neu entsteht
            androidx.compose.runtime.remember { !answer || registry.dispatchResult(launched!!, android.app.Activity.RESULT_OK, android.content.Intent()) }
            androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) { start = rememberWithNotifications { started++ } }
        }
        compose.runOnIdle { start() }
        compose.runOnIdle { org.junit.Assert.assertNotNull(launched); org.junit.Assert.assertEquals(0, started); answer = true }
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, started) }
    }
    @get:Rule val compose = activityRule()

    // Das Erste, was neue Nutzer sehen: es lag außerhalb des Designs, in Androids Lila und fremder Schrift
    @Test fun theFirstStartDialogWearsTheAppDesign() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val database = androidx.room.Room.inMemoryDatabaseBuilder(app, de.luma.gallery.data.ProjectDatabase::class.java).build()
        val vm = de.luma.gallery.GalleryViewModel(app, de.luma.gallery.data.ProjectRepository(database)); val store = androidx.lifecycle.ViewModelStore().apply { put("vm", vm) }
        try {
            compose.setContent { GalleryApp(vm) }
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            compose.onNodeWithText("Berechtigungen").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
            assertEquals(Inter, layouts.single().layoutInput.style.fontFamily)
        } finally { compose.runOnIdle { de.luma.gallery.data.TestPlatform.clearViewModels(store, vm) }; database.close() }
    }

    @Test fun listsMissingPermissionsAndLaterMarksSetupAsDone() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertFalse(PermissionSetup.done(context))
        var closed = false
        compose.setContent { LumaTheme(AppSettings()) { PermissionSetupDialog(onChanged = {}, onClose = { closed = true }) } }
        compose.onNodeWithText("Fotos und Videos").assertExists()
        compose.onNodeWithText("Medien ohne Android-Rückfrage verwalten").assertExists()
        compose.onNodeWithText("Alle erlauben").assertIsEnabled()
        compose.onNodeWithText("Später").performClick()
        assertTrue(closed)
        assertTrue(PermissionSetup.done(context))
        assertTrue(PermissionSetup.missingRuntime(context).isNotEmpty())
    }

    // Drehen, während Androids Abfrage offen ist: sie läuft weiter, der nächste Schritt kommt erst nach ihrem Ergebnis
    @Test fun rotationDoesNotAskTheSameStepTwice() {
        val requests = mutableListOf<Int>()
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) { requests += requestCode }
        }
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) {
            LumaTheme(AppSettings()) { PermissionSetupDialog(onChanged = {}, onClose = {}) } } }
        compose.onNodeWithText("Alle erlauben").performClick()
        compose.runOnIdle { assertEquals(1, requests.size) }
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(1, requests.size) }
        compose.runOnUiThread { registry.dispatchResult(requests[0], android.app.Activity.RESULT_OK, android.content.Intent()) }
        compose.runOnIdle { assertEquals(2, requests.size) }
    }

    // Erster Start über „Öffnen mit“, Bearbeiten oder Teilen: die Abfrage darf die Anfrage der anderen App nicht verdecken
    @Test fun onlyANormalStartShowsTheSetup() {
        assertTrue(PermissionSetup.showOnStart(false, false, android.content.Intent.ACTION_MAIN))
        assertTrue(PermissionSetup.showOnStart(false, false, null))
        listOf(android.content.Intent.ACTION_VIEW, android.content.Intent.ACTION_EDIT, android.content.Intent.ACTION_SEND).forEach {
            assertFalse(it, PermissionSetup.showOnStart(false, false, it))
        }
        assertFalse(PermissionSetup.showOnStart(true, false, null))
        assertFalse(PermissionSetup.showOnStart(false, true, null))
    }
}
