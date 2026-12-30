package de.luma.gallery.data

import android.util.AtomicFile
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** Auftragsjournale: ein gleichzeitiger Leser darf dem Schreiber seinen Stand nicht wegnehmen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35])
class AtomicJournalTest {
    @get:Rule val folder = TemporaryFolder()
    // Jeder Aufrufer legt sein eigenes AtomicFile an, wie in der App
    private fun journal() = AtomicFile(File(folder.root, "auftrag.json"))
    private fun step(value: Int) = JSONObject().put("schritt", value)

    @Test fun writingWaitsForAReaderAndIsNotLost() {
        journal().writeJson(step(1))
        val writer = journal().readLocked {
            val running = thread { journal().writeJson(step(2)) }
            running.join(300); assertTrue("Schreiber wartet", running.isAlive); running
        }
        writer.join(10_000)
        assertEquals(2, journal().readJson().getInt("schritt"))
    }

    // Fehlschlag nur unter Linux und Android möglich: Windows löscht keine offene Datei
    @Test fun everyWriteSurvivesConstantReading() {
        journal().writeJson(step(0)); val done = AtomicBoolean(); val broken = AtomicBoolean()
        val readers = List(3) { thread { while (!done.get()) runCatching { journal().readJson() }.onFailure { broken.set(true) } } }
        try { for (value in 1..200) { journal().writeJson(step(value)); assertEquals(value, journal().readJson().getInt("schritt")) } }
        finally { done.set(true); readers.forEach { it.join(5_000) } }
        assertFalse(broken.get())
    }
}
