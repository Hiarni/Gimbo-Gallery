package de.luma.gallery.data

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLooper

// Ein Stapel-Export legt alle paar Sekunden eine Datei an: nicht jede Meldung darf die ganze Bibliothek neu laden
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@LooperMode(LooperMode.Mode.PAUSED)
class LibraryObserverTest {
    @Test fun steadyChangesReloadAtMostOncePerGap() {
        val app = RuntimeEnvironment.getApplication()
        var reloads = 0
        LibraryObserver(app) { reloads++ }.use {
            val media = Uri.parse("content://media/external/images/media/1")
            app.contentResolver.notifyChange(media, null)
            ShadowLooper.idleMainLooper(700, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertEquals(1, reloads)
            // Weitere Dateien im 2-s-Takt: erst nach dem Mindestabstand wieder laden
            repeat(4) { app.contentResolver.notifyChange(media, null); ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS) }
            assertEquals(1, reloads)
            ShadowLooper.idleMainLooper(3, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals(2, reloads)
        }
    }
    // Eine Kamera-Serie oder ein Sync meldet sich schneller als alle 600 ms: trotzdem spätestens nach dem Mindestabstand laden
    @Test fun unbrokenChangesStillReloadAfterTheGap() {
        val app = RuntimeEnvironment.getApplication()
        var reloads = 0
        LibraryObserver(app) { reloads++ }.use {
            val media = Uri.parse("content://media/external/images/media/1")
            repeat(60) { app.contentResolver.notifyChange(media, null); ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) }
            assertEquals(1, reloads)
        }
    }
}
