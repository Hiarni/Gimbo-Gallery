package de.luma.gallery.data

import android.net.Uri
import de.luma.gallery.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ExportControllerTest {
    @Test fun committedJournalCanResumeAfterProcessStateLossAndDiscardKeepsMediaReferences() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        val photo = GalleryMedia("ref", Uri.parse("content://test/image"), "Original", "", 0)
        val request = ExportRequest(items = listOf(photo, photo.copy(id = "second")), photo = PhotoRecipe(), completed = 1)
        try {
            ExportController.write(context, request)
            ExportController.inspect(context)
            assertTrue(ExportController.state.value.interrupted)
            assertEquals(1, ExportController.state.value.completed)
            assertEquals(request, ExportController.read(context))
            ExportController.resume(context)
            assertTrue(ExportController.state.value.running)
            assertEquals("de.luma.gallery.EXPORT", shadowOf(context).nextStartedService.action)
            ExportController.update(ExportSnapshot(interrupted = true))
            ExportController.discard(context)
            assertNull(ExportController.read(context))
            assertFalse(ExportController.state.value.interrupted)
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }
    @Test fun unreadablePhotosInABatchAreSkippedInsteadOfBlockingTheExport() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        // Beide Quellen gibt es nicht (z. B. SD-Karte entfernt): der Stapel endet trotzdem, mit Hinweis statt Dauer-Unterbrechung
        val photo = GalleryMedia("gone", Uri.parse("content://missing.provider/image/1"), "Weg.jpg", "", 0)
        val request = ExportRequest(items = listOf(photo, photo.copy(id = "gone-2")), photo = PhotoRecipe())
        try {
            ExportController.write(context, request)
            val service = org.robolectric.Robolectric.buildService(de.luma.gallery.ExportService::class.java,
                android.content.Intent().setAction(de.luma.gallery.ExportService.START)).create().startCommand(0, 1)
            val deadline = System.currentTimeMillis() + 20_000
            while ((ExportController.state.value.running || ExportController.state.value.event == 0L) && System.currentTimeMillis() < deadline) {
                shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20)
            }
            val state = ExportController.state.value
            assertFalse(state.interrupted)
            assertTrue(state.message.orEmpty(), state.message.orEmpty().contains("2"))
            assertNull(ExportController.read(context))
            service.destroy()
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }
    @Test fun skippedCountSurvivesTheJournal() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        val photo = GalleryMedia("ref", Uri.parse("content://test/image"), "Original", "", 0)
        try {
            ExportController.write(context, ExportRequest(items = listOf(photo, photo.copy(id = "second")), photo = PhotoRecipe(), completed = 1, skipped = 1))
            assertEquals(1, ExportController.read(context)!!.skipped)
            assertTrue(runCatching { ExportRequest(items = listOf(photo), photo = PhotoRecipe(), completed = 0, skipped = 1) }.isFailure)
        } finally { ExportController.remove(context) }
    }
    @Test fun unreadableJournalCanStillBeDiscardedSoNewExportsAreNotBlocked() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        try {
            java.io.File(context.filesDir, "luma-export.json").writeText("{broken")
            assertTrue(runCatching { ExportController.inspect(context) }.isFailure)
            assertTrue(ExportController.state.value.interrupted)
            assertTrue(runCatching { ExportController.resume(context) }.isFailure)
            ExportController.discard(context)
            assertFalse(java.io.File(context.filesDir, "luma-export.json").exists())
            assertNull(ExportController.read(context))
            assertFalse(ExportController.state.value.interrupted)
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }
}
