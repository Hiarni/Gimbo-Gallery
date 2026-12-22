package de.luma.gallery.ui

import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.MutableState
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

// Über SAVED_ID_LIMIT speichert der Zustand nichts: beim Drehen muss die Liste trotzdem bleiben, sonst zeigt eine große Sammlung danach die ganze Bibliothek
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class IdListRotationTest {
    class Host : ComponentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent { held = rememberIdList(boundedTransferIds) { emptyList() } }
        }
        companion object { var held: MutableState<List<String>>? = null }
    }
    private fun frames() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
    @Test fun aLongListSurvivesRotationButANewScreenStartsEmpty() {
        val controller = Robolectric.buildActivity(Host::class.java).setup(); frames()
        val many = List(SAVED_ID_LIMIT + 500) { "id-$it" }
        Host.held!!.value = many; frames()
        val rotated = controller.recreate(); frames()
        assertEquals(many, Host.held!!.value)
        rotated.pause().stop().destroy()
        Robolectric.buildActivity(Host::class.java).setup(); frames()
        assertEquals(emptyList<String>(), Host.held!!.value)
    }
    // Geschlossen und neu geöffnet (ohne Drehen): leer, auch wenn vorher über der Grenze ausgewählt war
    class Toggle : ComponentActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContent { val open = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(true) }; shown = open
                if (open.value) held = rememberIdList(boundedTransferIds) { emptyList() } }
        }
        companion object { var held: MutableState<List<String>>? = null; var shown: MutableState<Boolean>? = null }
    }
    @Test fun aClosedListStartsEmptyWhenReopenedAfterRotation() {
        val controller = Robolectric.buildActivity(Toggle::class.java).setup(); frames()
        val many = List(SAVED_ID_LIMIT + 1) { "id-$it" }
        Toggle.held!!.value = many; frames()
        controller.recreate(); frames()
        assertEquals(many, Toggle.held!!.value)
        Toggle.shown!!.value = false; frames()
        Toggle.shown!!.value = true; frames()
        assertEquals(emptyList<String>(), Toggle.held!!.value)
    }
    // Tresor-Import: bis 2000 Einträge auch im gespeicherten Zustand
    @Test fun vaultImportsKeepUpTo2000IdsInSavedState() {
        val scope = object : androidx.compose.runtime.saveable.SaverScope { override fun canBeSaved(value: Any) = true }
        assertEquals(1500, with(boundedVaultIds) { scope.save(List(1500) { "id-$it" }) }!!.size)
        assertEquals(null, with(boundedVaultIds) { scope.save(List(2001) { "id-$it" }) })
    }
}
