package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowContentResolver
import java.io.OutputStream

// Verschieben löscht das Original: vorher muss die Kopie auf dem Speicher liegen, nicht nur im Zwischenspeicher
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], shadows = [SyncBeforeDeleteTest.Sync::class], instrumentedPackages = ["de.luma.gallery.data.DocumentToolsKt"])
class SyncBeforeDeleteTest {
    @Implements(className = "de.luma.gallery.data.DocumentToolsKt")
    class Sync {
        companion object {
            val sourceThere = mutableListOf<Boolean>(); var source: () -> Boolean = { false }
            @JvmStatic @Implementation fun syncToDisk(output: OutputStream) { sourceThere += source() }
        }
    }
    private val context get() = RuntimeEnvironment.getApplication()
    private val provider = DocumentToolsTest.TestProvider()
    private fun uri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(DocumentsContract.buildTreeDocumentUri("luma.test.docs", "root"), id)
    @Before fun setup() {
        provider.attachInfo(context, ProviderInfo().apply { authority = "luma.test.docs"; exported = true; grantUriPermissions = true
            readPermission = Manifest.permission.MANAGE_DOCUMENTS; writePermission = Manifest.permission.MANAGE_DOCUMENTS })
        ShadowContentResolver.registerProviderInternal("luma.test.docs", provider)
        Sync.sourceThere.clear(); Sync.source = { "source" in provider.records }
    }
    @After fun cleanup() { TransferJournal(context).delete(); provider.folder.deleteRecursively() }

    @Test fun movingAFolderEntrySyncsTheCopyFirst() = runBlocking {
        ResumableTransfer(context) { TransferJournal(context).write(it) }.run(TransferTask(uri("source").toString(), uri("target").toString(), true, sourceParent = uri("root").toString())) {}
        assertFalse("source" in provider.records)
        assertEquals(listOf(true), Sync.sourceThere)
    }
    @Test fun movingSelectedMediaSyncsTheCopyAndPlainCopiesStayFast() = runBlocking {
        val tools = DocumentTools(context); val source = tools.describe(uri("source"))
        tools.copyVerified(source, uri("target"), mutableSetOf(), strict = true)
        tools.copyVerified(source, uri("target"), mutableSetOf("photo.jpg"))
        assertEquals(listOf(true), Sync.sourceThere)
    }
}
