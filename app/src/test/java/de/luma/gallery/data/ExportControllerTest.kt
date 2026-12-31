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
    // Ein Prozessende beim Übertragen der Metadaten darf keine 100-MB-Zwischendatei im Cache zurücklassen
    @Test fun leftoverMetadataCopiesAreRemovedWithOtherExportRests() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        val rest = java.io.File.createTempFile("luma_metadata_", ".jpg", context.cacheDir)
        ExportController.inspect(context)
        assertFalse(rest.exists())
    }
    private suspend fun runBatch(context: android.app.Application, items: List<GalleryMedia>) {
        ExportController.write(context, ExportRequest(items = items, photo = PhotoRecipe()))
        val service = org.robolectric.Robolectric.buildService(de.luma.gallery.ExportService::class.java,
            android.content.Intent().setAction(de.luma.gallery.ExportService.START)).create().startCommand(0, 1)
        val deadline = System.currentTimeMillis() + 20_000
        while ((ExportController.state.value.running || ExportController.state.value.event == 0L) && System.currentTimeMillis() < deadline) {
            shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(20)
        }
        service.destroy()
    }
    private fun serve(context: android.app.Application, authority: String, provider: android.content.ContentProvider) {
        provider.attachInfo(context, android.content.pm.ProviderInfo().apply { this.authority = authority })
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal(authority, provider)
    }
    private open class Provider(private val file: java.io.File? = null) : android.content.ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = if (file == null) null else "image/png"
        override fun openFile(uri: Uri, mode: String) = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    }

    @Test fun unreadablePhotosInABatchAreSkippedInsteadOfBlockingTheExport() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        // Eine Quelle fehlt ganz (z. B. SD-Karte entfernt), eine lässt sich öffnen, ist aber kein Bild: der Stapel endet trotzdem, mit Hinweis
        val broken = java.io.File(context.cacheDir, "export-broken.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        serve(context, "broken.test", Provider(broken))
        val gone = GalleryMedia("gone", Uri.parse("content://missing.provider/image/1"), "Weg.jpg", "", 0)
        try {
            runBatch(context, listOf(gone, GalleryMedia("broken", Uri.parse("content://broken.test/image/2"), "Kaputt.png", "", 0)))
            val state = ExportController.state.value
            assertFalse(state.toString(), state.interrupted)
            assertTrue(state.message.orEmpty(), state.message.orEmpty().contains("2"))
            assertNull(ExportController.read(context))
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()); broken.delete() }
    }
    // Android 15+ verbietet den Start ohne Typ; ServiceCompat strich „mediaProcessing“, und kein einziger Export lief
    @Test @Config(sdk = [35]) fun theServiceStartsWithTheMediaProcessingType() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot())
        ExportController.write(context, ExportRequest(items = listOf(GalleryMedia("ref", Uri.parse("content://missing.provider/image/1"), "Bild.jpg", "", 0)), photo = PhotoRecipe()))
        val service = org.robolectric.Robolectric.buildService(de.luma.gallery.ExportService::class.java,
            android.content.Intent().setAction(de.luma.gallery.ExportService.START)).create().startCommand(0, 1)
        try { assertEquals(android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING, service.get().foregroundServiceType) }
        finally { service.destroy(); ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }
    // Ein einzelnes gescheitertes Foto blieb als „pausiert“ liegen und sperrte jeden weiteren Export, ohne dass die Meldung den Grund nannte
    @Test fun aSinglePhotoThatFailsNamesTheReasonAndDoesNotBlockTheNextExport() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        val photo = GalleryMedia("gone", Uri.parse("content://missing.provider/image/1"), "Weg.jpg", "", 0)
        try {
            runBatch(context, listOf(photo))
            val state = ExportController.state.value
            assertFalse(state.toString(), state.running || state.interrupted)
            assertTrue(state.message.orEmpty(), state.message.orEmpty().isNotBlank())
            assertNull(ExportController.read(context))
            ExportController.start(context, ExportRequest(items = listOf(photo.copy(id = "next")), photo = PhotoRecipe()))
            assertNull("alte Meldung am neuen Auftrag", ExportController.state.value.message)
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }
    @Test fun theFailureMessageNamesTheReason() {
        val strings = RuntimeEnvironment.getApplication().resources
        assertTrue(de.luma.gallery.exportFailure(IllegalStateException("x"), strings).contains("IllegalStateException"))
        assertEquals(strings.getString(de.luma.gallery.R.string.export_no_space), de.luma.gallery.exportFailure(java.io.IOException("write failed: ENOSPC"), strings))
    }
    // Liegt der Fehler am Ziel (hier: kein MediaStore, wie bei vollem Speicher), bleibt der Auftrag unterbrochen und lässt sich fortsetzen
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun aBatchWhoseTargetFailsStaysInterruptedInsteadOfSkippingEverything() = runBlocking<Unit> {
        val context = RuntimeEnvironment.getApplication()
        val file = java.io.File(context.cacheDir, "export-source.png")
        file.outputStream().use { android.graphics.Bitmap.createBitmap(8, 8, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        serve(context, "readable.test", Provider(file))
        // Ziel nimmt keine neue Datei an, wie bei vollem Speicher
        serve(context, android.provider.MediaStore.AUTHORITY, Provider())
        ExportController.update(ExportSnapshot()); ExportController.remove(context)
        val photo = GalleryMedia("ok", Uri.parse("content://readable.test/image/1"), "Da.png", "", 0)
        try {
            runBatch(context, listOf(photo, photo.copy(id = "ok-2")))
            assertTrue(ExportController.state.value.toString(), ExportController.state.value.interrupted)
            assertEquals(0, ExportController.read(context)!!.skipped)
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()); file.delete() }
    }
    // Standortfreigabe entzogen: der Stapel hält an, statt jedes restliche Foto umsonst zu berechnen und „Erfolg“ zu melden
    @Test fun aMissingLocationPermissionStopsTheBatch() {
        val service = org.robolectric.Robolectric.buildService(de.luma.gallery.ExportService::class.java).create().get()
        val missing = runCatching { de.luma.gallery.localization.messageError(de.luma.gallery.R.string.metadata_permission_required) }.exceptionOrNull() as Exception
        assertTrue(service.targetFailure(missing))
        assertFalse(service.targetFailure(java.io.IOException("unexpected end of stream")))
    }
    @Test fun aFullDeviceIsRecognisedEvenWhenWrapped() {
        val full = java.io.IOException("write failed", android.system.ErrnoException("write", android.system.OsConstants.ENOSPC))
        assertTrue(de.luma.gallery.noSpace(RuntimeException("export", full)))
        assertTrue(de.luma.gallery.noSpace(java.io.IOException("write failed: ENOSPC (No space left on device)")))
        assertFalse(de.luma.gallery.noSpace(java.io.IOException("unexpected end of stream")))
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

    // Ein neuer Export vor inspect() darf einen liegengebliebenen Auftrag (etwa ein unterbrochenes Überschreiben) nicht ersetzen
    @Test fun aNewExportNeverReplacesAnUnreportedPendingOne() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val photo = GalleryMedia("ref", Uri.parse("content://test/image"), "Original", "", 0)
        val pending = ExportRequest(items = listOf(photo), photo = PhotoRecipe())
        ExportController.update(ExportSnapshot())
        try {
            ExportController.write(context, pending)
            val failure = runCatching { ExportController.start(context, ExportRequest(items = listOf(photo.copy(id = "other")), photo = PhotoRecipe())) }.exceptionOrNull()
            assertEquals(de.luma.gallery.R.string.export_already_pending, (failure as de.luma.gallery.localization.ResourceFailure).messageRes)
            assertEquals(pending, ExportController.read(context))
            assertTrue(ExportController.state.value.interrupted)
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }

    // Ein später unterbrochener gewöhnlicher Export darf nicht nach dem Schreibrecht eines früher überschriebenen Fotos fragen
    @Test fun startingAnotherExportForgetsAnEarlierOverwriteTarget() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val photo = GalleryMedia("ref", Uri.parse("content://test/image"), "Original", "", 0)
        val batch = ExportRequest(items = listOf(photo, photo.copy(id = "second")), photo = PhotoRecipe())
        try {
            ExportController.write(context, batch)
            ExportController.update(ExportSnapshot(interrupted = true, pendingOverwrite = Uri.parse("content://test/other")))
            ExportController.resume(context)
            assertNull(ExportController.state.value.pendingOverwrite)
        } finally { ExportController.remove(context); ExportController.update(ExportSnapshot()) }
    }
}
