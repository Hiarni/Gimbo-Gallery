package de.luma.gallery.data

import android.net.Uri
import de.luma.gallery.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class TaskRecoveryTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test fun twoAttemptsWithoutProgressThenStopUntilProgressOrClear() {
        TaskRecovery.automatic(context, "export", true)
        assertTrue(TaskRecovery.attempt(context, "export"))
        assertTrue(TaskRecovery.attempt(context, "export"))
        assertFalse(TaskRecovery.attempt(context, "export"))
        // Ein gespeichertes Element setzt den Zähler zurück
        TaskRecovery.progressed(context, "export")
        assertTrue(TaskRecovery.attempt(context, "export"))
        assertTrue(TaskRecovery.attempt(context, "export"))
        assertFalse(TaskRecovery.attempt(context, "export"))
        // Ende, Abbruch oder Verwerfen ebenso; der nächste Auftrag beginnt frisch
        TaskRecovery.automatic(context, "export", false)
        assertTrue(TaskRecovery.attempt(context, "export"))
        TaskRecovery.automatic(context, "export", false)
    }

    // Stürzt ein Element nativ ab, startet die App den Export nur zweimal von selbst und zeigt ihn dann als unterbrochen
    @Test fun recoverStopsResumingAfterTwoStartsWithoutProgress() = runBlocking {
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        val photo = GalleryMedia("ref", Uri.parse("content://test/image"), "Original", "", 0)
        try {
            ExportController.write(context, ExportRequest(items = listOf(photo, photo.copy(id = "second")), photo = PhotoRecipe(), completed = 1))
            TaskRecovery.automatic(context, "export", true)
            repeat(3) { start ->
                ExportController.update(ExportSnapshot())
                TaskRecovery.recover(context)
                val resumed = generateSequence { shadowOf(context).nextStartedService }.toList().any { it.action == "de.luma.gallery.EXPORT" }
                assertEquals("start $start", start < 2, resumed)
            }
            assertTrue(ExportController.state.value.interrupted)
            assertFalse(ExportController.state.value.running)
        } finally {
            TaskRecovery.automatic(context, "export", false); ExportController.remove(context); ExportController.update(ExportSnapshot())
        }
    }

    // Voller Speicher: das Schreiben scheitert; das darf nicht werfen (Absturzschleife) und nicht ungezählt weiterlaufen lassen
    @Test fun aFullDiskNeitherCrashesNorResumesWithoutCounting() {
        val prefs = context.getSharedPreferences("full-disk", android.content.Context.MODE_PRIVATE)
        val full = object : android.content.ContextWrapper(context) {
            override fun getSharedPreferences(name: String?, mode: Int) = object : android.content.SharedPreferences by prefs {
                // put/remove geben sonst den echten Editor zurück, dessen commit gelänge
                override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor by prefs.edit() {
                    override fun putBoolean(key: String?, value: Boolean) = this
                    override fun putInt(key: String?, value: Int) = this
                    override fun remove(key: String?) = this
                    override fun commit() = false
                }
            }
        }
        TaskRecovery.automatic(full, "transfer", false)
        assertFalse(TaskRecovery.attempt(full, "transfer"))
    }
}
