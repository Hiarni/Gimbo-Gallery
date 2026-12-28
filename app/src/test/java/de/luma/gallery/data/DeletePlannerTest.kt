package de.luma.gallery.data

import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de")
class DeletePlannerTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val authority = "com.android.externalstorage.documents"
    private val docs = DocumentToolsTest.TestProvider()
    private val media = Media()
    private var volumeReads = 0
    private val planner get() = planner()
    private fun planner(access: Boolean = true, limit: Int = 100) = DeletePlanner(app, { access }, limit) { volumeReads++; setOf("external_primary") }

    // Name, Pfad und Art, wie sie die Mediathek kennt
    class Media : android.content.ContentProvider() {
        var silent = false
        val rows = mutableListOf<Triple<String, String, Boolean>>()
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun query(uri: Uri, projection: Array<out String>?, args: Bundle?, signal: android.os.CancellationSignal?): Cursor? = if (silent) null else MatrixCursor(projection!!).apply {
            val video = "video" in uri.pathSegments
            // Wie SQLite: „_“ und „%“ sind Platzhalter
            val like = args!!.getStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS)!!.single()
            val match = Regex(like.map { when (it) { '%' -> ".*"; '_' -> "."; else -> Regex.escape(it.toString()) } }.joinToString(""), RegexOption.IGNORE_CASE)
            rows.forEachIndexed { i, (name, path, isVideo) -> if (isVideo == video && match.matches(path)) addRow(arrayOf<Any>(i + 1L, name, path, 10L)) }
        }
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
        override fun insert(uri: Uri, values: android.content.ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    }

    @Before fun setup() {
        docs.attachInfo(app, ProviderInfo().apply { authority = this@DeletePlannerTest.authority; exported = true; grantUriPermissions = true
            readPermission = android.Manifest.permission.MANAGE_DOCUMENTS; writePermission = android.Manifest.permission.MANAGE_DOCUMENTS })
        ShadowContentResolver.registerProviderInternal(authority, docs)
        media.attachInfo(app, ProviderInfo().apply { authority = "media" }); ShadowContentResolver.registerProviderInternal("media", media)
        docs.records.clear()
        docs.addFolder("primary:DCIM", "none", "DCIM")
        docs.addFolder("primary:DCIM/A_1", "primary:DCIM", "A_1"); docs.addFolder("primary:DCIM/A_1/Tief", "primary:DCIM/A_1", "Tief")
        file("primary:DCIM/A_1", "eins.jpg", "image/jpeg"); file("primary:DCIM/A_1/Tief", "Film.mp4", "video/mp4")
        file("primary:DCIM/A_1", "Notiz.pdf", "application/pdf"); file("primary:DCIM/A_1", "fremd.jpg", "image/jpeg"); file("primary:DCIM/A_1", ".trashed-1-alt.jpg", "image/jpeg")
        media.rows += listOf(Triple("eins.jpg", "DCIM/A_1/", false), Triple("Film.mp4", "DCIM/A_1/Tief/", true), Triple("nachbar.jpg", "DCIM/AB1/", false))
    }
    @After fun cleanup() { docs.folder.deleteRecursively() }

    private fun file(parent: String, name: String, mime: String) {
        docs.records["$parent/$name"] = DocumentToolsTest.TestProvider.Record(name, mime, parent, java.io.File(docs.folder, name).apply { writeText(name) })
    }
    private fun uri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(DocumentsContract.buildTreeDocumentUri(authority, "primary:DCIM"), id)
    private suspend fun entry(id: String) = DocumentTools(app).describe(uri(id))

    @Test fun aFolderSplitsIntoMediaForTheTrashAndOtherFiles() = runBlocking {
        val plan = planner.plan(entry("primary:DCIM/A_1"))
        assertEquals(setOf("eins.jpg", "Film.mp4"), plan.media.map { it.name }.toSet())
        assertTrue(plan.media.all { de.luma.gallery.model.canManageMedia(it) })
        assertEquals(setOf("Notiz.pdf", "fremd.jpg"), plan.others.map { it.name }.toSet())
        assertEquals(1, plan.unindexed); assertEquals(1, plan.trashed); assertTrue(plan.trashHere)
        assertEquals("Speicher nur einmal lesen", 1, volumeReads)
    }

    @Test fun mediaTheAppCannotSeeAreNeverOfferedAsOtherFiles() = runBlocking {
        val plan = planner(access = false).plan(entry("primary:DCIM/A_1"))
        assertEquals(setOf("eins.jpg", "Film.mp4"), plan.media.map { it.name }.toSet())
        assertEquals(listOf("Notiz.pdf"), plan.others.map { it.name }); assertEquals(1, plan.hidden); assertEquals(0, plan.unindexed)
    }

    // Android 14 „Nur ausgewählte Fotos“ gilt nicht als voller Zugriff
    // Antwortet die Mediathek nicht, darf nicht alles als „kann nicht in den Papierkorb“ gelten
    @Test fun aSilentMediaStoreStopsThePlanInsteadOfOfferingOnlyPermanentDeletion() = runBlocking {
        media.silent = true
        val error = runCatching { planner.plan(entry("primary:DCIM/A_1")) }.exceptionOrNull()
        assertTrue("$error", error is de.luma.gallery.localization.ResourceFailure)
    }

    @Test fun onlySelectedPhotosCountAsLimitedAccess() = runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        val plan = DeletePlanner(app) { setOf("external_primary") }.plan(entry("primary:DCIM/A_1"))
        assertEquals(1, plan.hidden); assertEquals(listOf("Notiz.pdf"), plan.others.map { it.name })
    }

    @Test fun aFolderTooLargeToCountCanStillBeDeletedForever() = runBlocking {
        for (limit in 1..3) planner(limit = limit).plan(entry("primary:DCIM/A_1")).let { assertFalse(it.complete); assertTrue(it.media.isEmpty() && it.others.isEmpty()) }
        assertTrue(planner(limit = 5).plan(entry("primary:DCIM/A_1")).complete)
    }

    @Test fun aSingleFileIsRecognisedAndAnUnknownVolumeHasNoTrash() = runBlocking {
        assertEquals(listOf("Film.mp4"), planner.plan(entry("primary:DCIM/A_1/Tief/Film.mp4")).media.map { it.name })
        assertTrue(planner.plan(entry("primary:DCIM/A_1/Notiz.pdf")).let { it.media.isEmpty() && it.others.size == 1 && it.trashHere })
        val stick = DeletePlanner(app, { false }) { emptySet() }.plan(entry("primary:DCIM/A_1"))
        assertFalse(stick.trashHere); assertTrue(stick.media.isEmpty()); assertEquals(4, stick.others.size)
    }

    @Test fun onlyUnchangedReviewedFilesAreDeleted() = runBlocking {
        val plan = planner.plan(entry("primary:DCIM/A_1"))
        docs.records.getValue("primary:DCIM/A_1/fremd.jpg").file!!.writeText("inzwischen ein anderer Inhalt")
        assertEquals(1, planner.deleteOthers(plan.others))
        assertNull(docs.records["primary:DCIM/A_1/Notiz.pdf"]); assertNotNull(docs.records["primary:DCIM/A_1/fremd.jpg"])
        assertNotNull(docs.records["primary:DCIM/A_1/eins.jpg"]); assertNotNull(docs.records["primary:DCIM/A_1/.trashed-1-alt.jpg"])
    }

    @Test fun documentIdsMapToMediaVolumes() {
        assertEquals("external_primary" to "DCIM/Urlaub", documentPlace("primary:DCIM/Urlaub"))
        assertEquals("external_primary" to "Documents", documentPlace("home:")); assertEquals("external_primary" to "Documents/x", documentPlace("home:x"))
        assertEquals("1a2b-3c4d" to "Fotos", documentPlace("1A2B-3C4D:Fotos")); assertNull(documentPlace("ohne"))
    }
}
