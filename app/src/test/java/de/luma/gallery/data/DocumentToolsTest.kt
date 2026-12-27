package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import de.luma.gallery.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DocumentToolsTest {
    private lateinit var provider: TestProvider
    private lateinit var tools: DocumentTools
    private val tree get() = DocumentsContract.buildTreeDocumentUri("luma.test.docs", "root")
    private val target get() = DocumentsContract.buildDocumentUriUsingTree(tree, "target")
    @Before fun setup() {
        val context = RuntimeEnvironment.getApplication()
        provider = TestProvider().apply { attachInfo(context, ProviderInfo().apply {
            authority = "luma.test.docs"; exported = true; grantUriPermissions = true
            readPermission = Manifest.permission.MANAGE_DOCUMENTS; writePermission = Manifest.permission.MANAGE_DOCUMENTS
        }) }
        ShadowContentResolver.registerProviderInternal("luma.test.docs", provider)
        tools = DocumentTools(context)
    }
    @After fun cleanup() { provider.folder.deleteRecursively() }
    private suspend fun source() = tools.children(tools.root(tree)).first { !it.directory }

    // Cloud-Anbieter liefern zuerst eine unvollständige Liste („lädt noch“): fehlende Einträge dürfen dann nicht als gelöscht gelten
    // Google Drive & Co. antworten beim ersten Mal fast immer so: warten und neu fragen, erst nach der Frist aufgeben
    @Test fun aListingThatIsStillLoadingIsNotTakenAsComplete() = runBlocking {
        provider.loading = 2
        assertTrue(tools.children(tools.root(tree)).isNotEmpty())
        provider.loading = Int.MAX_VALUE
        assertTrue(runCatching { tools.children(tools.root(tree), loadingRetries = 2) }.isFailure)
        provider.loading = 0
        assertTrue(tools.children(tools.root(tree), partial = true).isNotEmpty())
    }
    @Test fun copyUsesFreeNameAndVerifiesWithoutOverwritingOriginalOrExistingFile() = runBlocking {
        val item = source(); val original = provider.records.getValue("source").file!!.readBytes()
        provider.add("existing", "target", "Photo.jpg", byteArrayOf(42))
        val copied = tools.copyVerified(item, target, names()).uri
        assertEquals("Photo (2).jpg", tools.describe(copied).name)
        assertArrayEquals(original, provider.records.getValue("source").file!!.readBytes())
        assertArrayEquals(original, provider.records.getValue(DocumentsContract.getDocumentId(copied)).file!!.readBytes())
        assertArrayEquals(byteArrayOf(42), provider.records.getValue("existing").file!!.readBytes())
    }
    @Test fun failedVerificationCleansTargetAndKeepsOriginal() = runBlocking {
        val item = source()
        provider.corruptNewReads = true
        assertTrue(runCatching { tools.copyVerified(item, target, names()) }.isFailure)
        assertTrue(provider.records.containsKey("source"))
        assertTrue(tools.children(target).isEmpty())
        provider.corruptNewReads = false
        val copied = tools.copyVerified(item, target, names())
        assertTrue(provider.records.containsKey("source"))
        assertEquals(copied.fingerprint, tools.fingerprint(copied.uri))
    }
    @Test fun folderActionsRespectCollisions() = runBlocking {
        val folder = tools.createFolder(target, "New")
        tools.rename(target, tools.describe(folder), "Renamed")
        assertEquals("Renamed", tools.describe(folder).name)
        assertTrue(runCatching { tools.createFolder(target, "renamed") }.isFailure)
        assertTrue(runCatching { documentName("../escape") }.isFailure)
    }

    @Test fun missingDocumentsAreReportedAsAbsentSoResumeCanContinue() = runBlocking {
        assertNull(tools.find(DocumentsContract.buildDocumentUriUsingTree(tree, "gone")))
        assertEquals("Target", tools.find(target)?.name)
        val source = source(); tools.delete(tools.root(tree), source)
        assertNull(tools.find(source.uri))
    }

    class TestProvider : DocumentsProvider() {
        data class Record(var name: String, val mime: String, val parent: String?, val file: File?)
        val folder = File(RuntimeEnvironment.getApplication().cacheDir, "docs-${UUID.randomUUID()}").apply { mkdirs() }
        val records = linkedMapOf("root" to Record("Root", DocumentsContract.Document.MIME_TYPE_DIR, null, null),
            "target" to Record("Target", DocumentsContract.Document.MIME_TYPE_DIR, "root", null))
        var onOpenDocument: (() -> Unit)? = null
        var loading = 0 // so viele Abfragen melden noch „lädt“
        val reads = mutableMapOf<String, Int>()
        var corruptNewReads = false
        var failDeleteSource = false
        var blockNewDeletes = false
        val unreadable = mutableSetOf<String>()
        // Manche Anbieter ersetzen Zeichen im gewünschten Namen
        var storedAs: (String) -> String = { it }
        val blockedDeletes = mutableSetOf<String>()
        var onDelete: ((String) -> Unit)? = null
        // Gemeldete Größe, die vom Inhalt abweicht (manche Anbieter, z. B. Cloud-Platzhalter)
        val reportedSizes = mutableMapOf<String, Long>()
        val flagOverrides = mutableMapOf<String, Int>()
        init { add("source", "root", "Photo.jpg", ByteArray(200_000) { (it % 251).toByte() }) }
        fun add(id: String, parent: String, name: String, bytes: ByteArray) {
            records[id] = Record(name, "image/jpeg", parent, File(folder, id).apply { writeBytes(bytes) })
        }
        fun addFolder(id: String, parent: String, name: String) {
            records[id] = Record(name, DocumentsContract.Document.MIME_TYPE_DIR, parent, null)
        }
        override fun onCreate() = true
        override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(projection ?: arrayOf(DocumentsContract.Root.COLUMN_ROOT_ID))
        private fun cursor(ids: List<String>, projection: Array<out String>?): Cursor {
            val columns = projection ?: arrayOf("document_id", "_display_name", "mime_type", "flags")
            val cursor = MatrixCursor(columns)
            for (id in ids) {
                val record = records[id] ?: throw java.io.FileNotFoundException()
                cursor.addRow(columns.map<String, Any?> { column -> when (column) {
                    "document_id" -> id; "_display_name" -> record.name; "mime_type" -> record.mime
                    "flags" -> flagOverrides[id] ?: (DocumentsContract.Document.FLAG_SUPPORTS_RENAME or DocumentsContract.Document.FLAG_SUPPORTS_DELETE or
                        (if (record.file == null) DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE else 0))
                    "_size" -> reportedSizes[id] ?: record.file?.length()
                    else -> null
                } }.toTypedArray())
            }
            return cursor
        }
        override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
            if (documentId in unreadable) throw java.io.FileNotFoundException()
            return cursor(listOf(documentId), projection)
        }
        override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor {
            val ids = records.filterValues { it.parent == parentDocumentId }.keys.toMutableList()
            return cursor(ids, projection).apply { if (loading > 0) { loading--; extras = android.os.Bundle().apply { putBoolean(DocumentsContract.EXTRA_LOADING, true) } } }
        }
        override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
            onOpenDocument?.invoke()
            if (mode == "r") reads.merge(documentId, 1, Int::plus)
            val file = records.getValue(documentId).file ?: throw java.io.FileNotFoundException()
            if (corruptNewReads && mode == "r" && documentId.startsWith("new-")) file.writeBytes(byteArrayOf(9))
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }
        var targetMime: String? = null
        override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
            val id = "new-${UUID.randomUUID()}"
            records[id] = Record(storedAs(displayName), targetMime?.takeIf { mimeType != DocumentsContract.Document.MIME_TYPE_DIR } ?: mimeType, parentDocumentId,
                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) null else File(folder, id).apply { createNewFile() })
            return id
        }
        override fun renameDocument(documentId: String, displayName: String): String { records.getValue(documentId).name = displayName; return documentId }
        override fun deleteDocument(documentId: String) {
            onDelete?.invoke(documentId)
            if (documentId in blockedDeletes || blockNewDeletes && documentId.startsWith("new-") || (documentId == "source" && failDeleteSource)) throw java.io.FileNotFoundException()

            check(records.values.none { it.parent == documentId }) { "Attempt to delete a populated folder" }
            records.remove(documentId)?.file?.delete()
        }
        override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
            var current: String? = documentId
            val seen = mutableSetOf<String>()
            while (current != null && seen.add(current)) {
                if (current == parentDocumentId) return true
                current = records[current]?.parent
            }
            return false
        }
    }
    private suspend fun names() = tools.children(target).mapTo(mutableSetOf()) { it.name.lowercase(java.util.Locale.ROOT) }
}
