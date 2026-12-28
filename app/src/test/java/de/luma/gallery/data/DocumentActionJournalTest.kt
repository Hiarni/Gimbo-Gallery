package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import android.provider.DocumentsContract
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DocumentActionJournalTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private lateinit var provider: DocumentToolsTest.TestProvider
    private lateinit var tools: DocumentTools
    private val parent get() = tools.root(DocumentsContract.buildTreeDocumentUri("luma.test.docs", "root"))
    @Before fun setup() {
        val app = context // in apply wäre "context" der noch leere Context des Providers
        provider = DocumentToolsTest.TestProvider().apply { attachInfo(app, ProviderInfo().apply {
            authority = "luma.test.docs"; exported = true; grantUriPermissions = true
            readPermission = Manifest.permission.MANAGE_DOCUMENTS; writePermission = Manifest.permission.MANAGE_DOCUMENTS
        }) }
        ShadowContentResolver.registerProviderInternal("luma.test.docs", provider)
        tools = DocumentTools(context)
        DocumentActionJournal(context).delete()
    }
    @After fun cleanup() { DocumentActionJournal(context).delete(); provider.folder.deleteRecursively() }
    private suspend fun source() = tools.children(parent).first { !it.directory }
    // Nach einem Absturz liest ein neuer Journal-Leser den Auftrag und führt ihn erneut aus
    private suspend fun replay() { val journal = DocumentActionJournal(context); journal.run(context, requireNotNull(journal.read())) }

    @Test fun journaledDeleteIsRepeatedAfterACrash() = runBlocking {
        DocumentActionJournal(context).write(DocumentActionTask(DocumentAction.DELETE, parent, source(), "Photo.jpg"))
        replay()
        assertFalse(provider.records.containsKey("source"))
        assertNull(DocumentActionJournal(context).read())
    }
    @Test fun journaledDeleteKeepsASourceRenamedMeanwhile() = runBlocking {
        DocumentActionJournal(context).write(DocumentActionTask(DocumentAction.DELETE, parent, source(), "Photo.jpg"))
        provider.records.getValue("source").name = "Other.jpg"
        assertTrue(runCatching { replay() }.isFailure)
        assertTrue(provider.records.containsKey("source"))
        assertEquals("Other.jpg", provider.records.getValue("source").name)
    }
    // Abgelehnt (Name schon vergeben): kein Journal bleibt liegen, das danach als „unterbrochen“ alle Übertragungen sperrt
    @Test fun aRefusedActionLeavesNoJournalBehind() = runBlocking {
        DocumentActionJournal(context).write(DocumentActionTask(DocumentAction.DELETE, parent, source(), "Photo.jpg"))
        provider.records.getValue("source").name = "Other.jpg"
        assertTrue(runCatching { replay() }.isFailure)
        assertNull(DocumentActionJournal(context).read())
    }
    // Bild ohne Datum in der Datei: nach dem Umbenennen springt es sonst auf den Tag des Verschiebens
    @Test fun renamingKeepsTheRememberedDate() = runBlocking {
        val library = GalleryOperationsTest.OriginalProvider().apply { attachInfo(this@DocumentActionJournalTest.context, ProviderInfo().apply { authority = "media" }); documents["source"] = 41 }
        ShadowContentResolver.registerProviderInternal("media", library)
        val id = GalleryOperationsTest.OriginalProvider.uri(41).toString(); val original = source()
        MovedDates(context).record(mapOf(id to (5_000L to original.name)))
        DocumentActionJournal(context).run(context, DocumentActionTask(DocumentAction.RENAME, parent, original, "Renamed.jpg"))
        assertEquals(mapOf(id to (5_000L to "Renamed.jpg")), MovedDates(context).all())
    }
    @Test fun appliedRenameIsNotAppliedTwice() = runBlocking {
        val original = source()
        DocumentActionJournal(context).write(DocumentActionTask(DocumentAction.RENAME, parent, original, "Renamed.jpg"))
        tools.rename(parent, original, "Renamed.jpg")
        // Ein zweites Umbenennen würde jetzt scheitern: der Anbieter erlaubt es nicht mehr
        provider.flagOverrides["source"] = DocumentsContract.Document.FLAG_SUPPORTS_DELETE
        replay()
        assertEquals("Renamed.jpg", provider.records.getValue("source").name)
        assertEquals(1, tools.children(parent).count { !it.directory })
        assertNull(DocumentActionJournal(context).read())
    }
}
