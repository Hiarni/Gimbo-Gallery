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
    // Liegt der Fehler am Ziel (hier: kein MediaStore, wie bei vollem Speicher), bleibt der Auftrag unterbrochen und lässt sich fortsetzen
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun aBatchWhoseTargetFailsStaysInterruptedInsteadOfSkippingEverything() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        val file = java.io.File(context.cacheDir, "export-source.png")
        file.outputStream().use { android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val provider = object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri) = "image/png"
            override fun openFile(uri: Uri, mode: String) = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
            override fun insert(uri: Uri, values: android.content.ContentValues?) = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
        }
        provider.attachInfo(context, android.content.pm.ProviderInfo().apply { authority = "readable.test" })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("readable.test", provider)
        // Ziel nimmt keine neue Datei an, wie bei vollem Speicher
        val media = object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri) = null
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
            override fun insert(uri: Uri, values: android.content.ContentValues?) = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
        }
        media.attachInfo(context, android.content.pm.ProviderInfo().apply { authority = android.provider.MediaStore.AUTHORITY })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(android.provider.MediaStore.AUTHORITY, media)
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        val photo = GalleryMedia("ok", Uri.parse("content://readable.test/image/1"), "Da.png", "", 0)
        try {
            ExportController.write(context, ExportRequest(items = listOf(photo, photo.copy(id = "ok-2")), photo = PhotoRecipe()))
            val service = org.robolectric.Robolectric.buildService(de.luma.gallery.ExportService::class.java,
                android.content.Intent().setAction(de.luma.gallery.ExportService.START)).create().startCommand(0, 1)
            val deadline = System.currentTimeMillis() + 20_000
            while ((ExportController.state.value.running || ExportController.state.value.event == 0L) && System.currentTimeMillis() < deadline) {
                shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20)
            }
            assertTrue(ExportController.state.value.toString(), ExportController.state.value.interrupted)
            assertEquals(0, ExportController.read(context)!!.skipped)
            service.destroy()
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()); file.delete() }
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
