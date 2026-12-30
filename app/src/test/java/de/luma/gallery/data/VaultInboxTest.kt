package de.luma.gallery.data

import android.net.Uri
import de.luma.gallery.model.GalleryMedia
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VaultInboxTest {
    private val app get() = RuntimeEnvironment.getApplication()
    // Nie älter als der Start der App: die räumt hier wirklich auf, nebenher, und nähme ältere Dateien mit
    private fun copy(name: String, age: Long = 0) = File(VaultInbox.folder(app).apply { mkdirs() }, name).apply { writeBytes(byteArrayOf(1)); setLastModified(System.currentTimeMillis() - age) }
    // Gleicher Aufbau wie FileProvider.getUriForFile, ohne dessen Pfadprüfung (scheitert unter Windows)
    private fun uri(file: File) = Uri.parse("content://${app.packageName}.project-sources/vault_inbox/${file.name}")
    @After fun cleanup() { VaultInbox.folder(app).deleteRecursively() }

    // Überlanger Name (z. B. aus einem Messenger): gekürzt mit Endung, statt den ganzen Stapel scheitern zu lassen
    @Test fun aVeryLongNameIsShortenedAndKeepsItsExtension() {
        val name = VaultInbox.fitName("a".repeat(300) + ".jpeg")
        assertEquals(100, name.length); assertTrue(name.endsWith(".jpeg"))
        assertEquals("kurz.jpg", VaultInbox.fitName("kurz.jpg"))
        assertEquals(100, VaultInbox.fitName("b".repeat(300)).length)
    }
    @Test fun aFileWithoutTypeFromItsProviderUsesTheTypeOfTheShare() {
        val uri = Uri.parse("content://untyped.test/photo")
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("untyped.test", Untyped())
        assertEquals("image/jpeg", VaultInbox.mimeOf(app, uri, "image/jpeg"))
        assertNull(VaultInbox.mimeOf(app, uri, null))
        assertNull(VaultInbox.mimeOf(app, uri, "application/pdf"))
        // Eigener Anbieter: nur geteilte Kopien, nie Projektquellen oder der Tresor-Eingang
        val own = "content://${app.packageName}.project-sources"
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("${app.packageName}.project-sources", Untyped())
        assertEquals("image/jpeg", VaultInbox.mimeOf(app, Uri.parse("$own/share/a.jpg"), "image/jpeg"))
        assertNull(VaultInbox.mimeOf(app, Uri.parse("$own/project_sources/a.jpg"), "image/jpeg"))
        assertNull(VaultInbox.mimeOf(app, Uri.parse("$own/vault_inbox/a.jpg"), "image/jpeg"))
        assertNull(VaultInbox.mimeOf(app, Uri.parse("content://0@${app.packageName}.project-sources/vault_inbox/a.jpg"), "image/jpeg"))
        assertNull(VaultInbox.mimeOf(app, Uri.parse("file:///data/data/${app.packageName}/shared_prefs/luma.xml"), "image/jpeg"))
    }
    // Eine unlesbare Datei (Cloud nicht geladen, zu groß) fehlt nur selbst, die übrigen kommen in den Tresor
    @Test fun oneUnreadableShareDoesNotDiscardTheOthers() {
        TestPlatform.resetFileProvider(app)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("share.test", Shared().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "share.test" }) })
        val copies = VaultInbox.receive(app, listOf(Uri.parse("content://share.test/good"), Uri.parse("content://share.test/bad"), Uri.parse("content://share.test/good2")))
        assertEquals(2, copies.size)
        assertEquals(2, VaultInbox.folder(app).listFiles()!!.size)
    }
    // Abgeschnitten angekommen: zählt als fehlgeschlagen, sonst löschte der Nutzer danach sein einziges ganzes Exemplar
    @Test fun aTruncatedShareIsRejectedAndLeavesNoCopy() {
        TestPlatform.resetFileProvider(app)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("share.test", Shared().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "share.test" }) })
        assertEquals(1, VaultInbox.receive(app, listOf(Uri.parse("content://share.test/cut"), Uri.parse("content://share.test/good"))).size)
        assertEquals(1, VaultInbox.folder(app).listFiles()!!.size)
    }
    // Verworfene Freigabe, während ein pausierter Import wartet: beim nächsten Aufräumen weg, nicht erst nach dem Prozessende
    @Test fun aDiscardedShareIsNoLongerProtectedFromCleanup() {
        TestPlatform.resetFileProvider(app)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("share.test", Shared().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "share.test" }) })
        val shared = VaultInbox.receive(app, listOf(Uri.parse("content://share.test/good"))).single().uri; val file = VaultInbox.file(app, shared)!!
        VaultInbox.prune(app, emptySet()); assertTrue(file.exists())
        VaultInbox.discard(app, shared); file.writeText("x")
        VaultInbox.prune(app, emptySet()); assertFalse(file.exists())
    }
    // Aus der Mediathek käme das Foto ohne Freigabe ohne Aufnahmeort: nichts übernehmen, sondern sagen, was fehlt
    @Test fun aMediaStoreShareWithoutLocationAccessIsRefusedInsteadOfLosingTheLocation() {
        TestPlatform.resetFileProvider(app)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", Shared().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) })
        val photo = Uri.parse("content://media/external/images/media/1")
        val permission = android.Manifest.permission.ACCESS_MEDIA_LOCATION
        org.robolectric.Shadows.shadowOf(app).denyPermissions(permission)
        val error = runCatching { VaultInbox.receive(app, listOf(photo)) }.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.vault_location_required, (error as? de.luma.gallery.localization.ResourceFailure)?.messageRes)
        assertTrue(VaultInbox.folder(app).listFiles().isNullOrEmpty())
        org.robolectric.Shadows.shadowOf(app).grantPermissions(permission)
        assertEquals(1, VaultInbox.receive(app, listOf(photo)).size)
        // Nur ausgewählte Fotos freigegeben: die Freigabe der anderen App deckt die Adresse ohne Zusatz, nicht die mit
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", object : Shared() {
            override fun openFile(uri: Uri, mode: String) = if (uri.getQueryParameter("requireOriginal") != null) throw SecurityException() else super.openFile(uri, mode)
        }.apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "media" }) })
        assertEquals(1, VaultInbox.receive(app, listOf(photo)).size)
    }
    private open class Shared : android.content.ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = "image/jpeg"
        override fun openFile(uri: Uri, mode: String): android.os.ParcelFileDescriptor {
            if (uri.lastPathSegment == "bad") throw java.io.FileNotFoundException("not downloaded")
            val file = File.createTempFile("share", ".jpg").apply { deleteOnExit(); writeBytes(byteArrayOf(1, 2, 3)) }
            return android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        }
        // „cut“ meldet mehr, als die Datei liefert: Verbindung der Cloud-App abgebrochen
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor? =
            if (uri.lastPathSegment == "cut" && p?.singleOrNull() == android.provider.OpenableColumns.SIZE) android.database.MatrixCursor(p).apply { addRow(arrayOf(80)) } else null
        override fun insert(uri: Uri, values: android.content.ContentValues?) = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    }
    private class Untyped : android.content.ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null
        override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
        override fun insert(uri: Uri, values: android.content.ContentValues?) = null
        override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(uri: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    }

    // Tresor schließen: wartet ein Import, der gerade nicht lesbar ist (gesperrt), bleiben die geteilten Kopien; sonst wären sie die einzigen
    @Test fun closingTheVaultKeepsSharedCopiesWhileAPausedImportCannotBeRead() {
        val shared = copy("p.jpg")
        val vault = File(app.filesDir, "gimbo-vault").apply { mkdirs() }
        val pending = File(vault, "pending").apply { writeBytes(byteArrayOf(1)) }
        try {
            assertNull(VaultController.discardInbox(app, listOf(uri(shared))))
            assertTrue(shared.exists())
            pending.delete()
            // Ohne wartenden Auftrag sofort, nicht erst im Hintergrund
            assertNull(VaultController.discardInbox(app, listOf(uri(shared))))
            assertFalse(shared.exists())
        } finally { vault.deleteRecursively() }
    }

    @Test fun pruneKeepsCopiesOfThePendingTaskAndThisProcessButRemovesLeftovers() {
        TestPlatform.resetFileProvider(app)
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("share.test", Shared().apply { attachInfo(app, android.content.pm.ProviderInfo().apply { authority = "share.test" }) })
        val fresh = VaultInbox.file(app, VaultInbox.receive(app, listOf(Uri.parse("content://share.test/good"))).single().uri)!!.apply { setLastModified(1_000) }
        val needed = copy("a.jpg"); val stale = copy("b.jpg")
        val task = JSONObject().put("operation", "IMPORT").put("media", JSONArray()
            .put(JSONObject().put("id", "x").put("source", RecipeJson.media(GalleryMedia("vault-inbox:a.jpg", uri(needed), "a.jpg", "", 0, isImported = true))))
            .put(JSONObject().put("id", "y").put("source", RecipeJson.media(GalleryMedia("other", Uri.parse("content://media/external/images/media/1"), "o.jpg", "", 0)))))
        val keep = VaultInbox.referenced(app, task)
        assertEquals(setOf(needed), keep)
        VaultInbox.prune(app, keep)
        assertTrue(needed.exists()); assertFalse(stale.exists()); assertTrue(fresh.exists())
        assertEquals(stale, VaultInbox.file(app, uri(stale)))
        assertNull(VaultInbox.file(app, Uri.parse("content://media/external/images/media/1")))
    }

    // Aus der Übersicht gewischt, bevor der Import begann: die unverschlüsselte Kopie muss beim nächsten Start weg
    @Test fun theAppStartRemovesLeftoversUnlessAnImportIsPending() {
        val start = System.currentTimeMillis() + 60_000
        val old = copy("a.jpg"); val arriving = copy("b.jpg", -120_000)
        val vault = File(app.filesDir, "gimbo-vault").apply { mkdirs() }; val pending = File(vault, "pending").apply { writeText("x") }
        try { VaultInbox.cleanup(app, start); assertTrue(old.exists()) } finally { pending.delete() }
        VaultInbox.cleanup(app, start); assertFalse(old.exists()); assertTrue(arriving.exists())
    }
}
