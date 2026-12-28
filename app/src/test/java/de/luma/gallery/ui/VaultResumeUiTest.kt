package de.luma.gallery.ui

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.core.app.ActivityOptionsCompat
import de.luma.gallery.data.VaultController
import de.luma.gallery.model.AppSettings
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

// Abgelehnte Standortfreigabe darf das Fortsetzen nicht blockieren: geteilte Einträge brauchen sie nicht
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="de-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class VaultResumeUiTest {
    @get:Rule val compose=activityRule()
    @After fun reset() {VaultController.update {it.copy(unlocked=false,pending=false,error=null)}}
    @Test fun aDeniedLocationStillResumesTheImport() {
        VaultController.update {it.copy(unlocked=true,pending=true,operation="IMPORT",running=false,items=emptyList())}
        // Das System lehnt die Freigabe sofort ab, wie nach „Nicht mehr fragen“
        val denying=object:ActivityResultRegistryOwner {override val activityResultRegistry=object:ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?) {dispatchResult(requestCode,false)}
        }}
        compose.setContent {CompositionLocalProvider(LocalActivityResultRegistryOwner provides denying) {LumaTheme(AppSettings()) {VaultScreen(emptyList(),emptyList(),{}) {}}}}
        compose.onNodeWithText("Gespeicherte Aufgabe fortsetzen").performClick()
        compose.waitForIdle()
        // Ohne Fix bliebe es beim Hinweis auf die Freigabe und VaultController.resume liefe nie
        compose.onNodeWithText("Standortdaten",substring=true).assertDoesNotExist()
    }

    // Verwerfen löscht geteilte Kopien, die noch nicht im Tresor liegen
    @Test fun discardingATaskAsksFirst() {
        VaultController.update {it.copy(unlocked=true,pending=true,operation="IMPORT",running=false,items=emptyList())}
        compose.setContent {LumaTheme(AppSettings()) {VaultScreen(emptyList(),emptyList(),{}) {}}}
        compose.onNodeWithText("Aufgabe verwerfen").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Aufgabe verwerfen?").assertExists()
        compose.onNodeWithText("Abbrechen").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Aufgabe verwerfen?").assertDoesNotExist()
        compose.runOnIdle {org.junit.Assert.assertTrue(VaultController.state.value.pending)}
    }
}
