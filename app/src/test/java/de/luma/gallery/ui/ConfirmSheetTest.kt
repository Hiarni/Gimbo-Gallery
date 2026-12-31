package de.luma.gallery.ui

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ConfirmSheetTest {
    @get:Rule val compose = composeRule()

    // Android fragt vor dem Überschreiben selbst nach; wer dabei dreht, bekommt das Blatt in der anderen Anordnung zurück
    @Test fun theAnswerToASystemQuestionReachesTheButtonAfterTurningThePhone() {
        var request = 0; var answers = 0; var side by mutableStateOf(false)
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) { request = requestCode }
        }
        val owner = object : ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        // Ohne den Dialog: dessen gespeicherter Zustand hängt an der Activity, die dieser Test nicht neu aufbaut
        val restore = StateRestorationTester(compose)
        restore.setContent {
            MaterialTheme { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { SheetActions(side) {
                Button({}) { Text("Kopie speichern") }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { answers++ }
                Button({ ask.launch(android.content.Intent("test")) }) { Text("Überschreiben") }
                Button({}) { Text("Abbrechen") }
            } } }
        }
        fun bounds(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInWindow
        assertTrue(bounds("Kopie speichern").bottom < bounds("Überschreiben").top && bounds("Überschreiben").bottom < bounds("Abbrechen").top)
        compose.onNodeWithText("Überschreiben").performClick()
        compose.runOnIdle { side = true }
        restore.emulateSavedInstanceStateRestore()
        compose.runOnIdle { registry.dispatchResult(request, android.app.Activity.RESULT_OK, null) }
        compose.runOnIdle { assertEquals(1, answers) }
        // Nebeneinander steht der wichtigste Knopf rechts
        assertTrue(bounds("Abbrechen").right < bounds("Überschreiben").left && bounds("Überschreiben").right < bounds("Kopie speichern").left)
        assertEquals(bounds("Abbrechen").top, bounds("Kopie speichern").top, 1f)
    }
}
