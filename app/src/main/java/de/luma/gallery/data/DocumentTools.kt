package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest


data class DocumentEntry(val uri: Uri, val name: String, val mime: String, val flags: Int, val size: Long = -1) {
    val directory get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
    val renameable get() = flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME != 0
    val deletable get() = flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE != 0
    val canCreate get() = flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE != 0
}
fun documentName(value: String): String = value.trim().also {
    requireMessage(it.isNotEmpty() && it.length <= 120 && it !in listOf(".", "..") && it.none { c -> c.isISOControl() || c == '/' || c == '\\' }, R.string.invalid_file_name)
}
fun copyName(value: String): String {
    val cleaned = value.map { if (it.isISOControl() || it == '/' || it == '\\') '_' else it }.joinToString("").trim().takeUnless { it.isEmpty() || it == "." || it == ".." } ?: "Media"
    if (cleaned.length <= 120) return cleaned
    val dot = cleaned.lastIndexOf('.').takeIf { it > 0 && cleaned.length - it <= 20 } ?: cleaned.length
    return cleaned.take(120 - (cleaned.length - dot)).trimEnd().ifEmpty { "Media" } + cleaned.substring(dot)
}
internal fun storedName(value: String): String = value.also { require(it.isNotBlank() && it.length <= 1024 && '/' !in it) }
internal fun permissionKey(value: String?): String? = value?.takeIf { it.isNotBlank() }?.let { text -> val uri = Uri.parse(text)
    if (DocumentsContract.isTreeUri(uri)) DocumentsContract.buildTreeDocumentUri(uri.authority.orEmpty(), DocumentsContract.getTreeDocumentId(uri)).toString() else text }
// Ordner, die „Dateien“ gerade zeigt (Wurzel und Ziel): eine fertige Übertragung gibt deren Freigabe sonst zurück, und das Weiterblättern scheitert
internal val openFolders: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
// ignoreOpen: „Dateien“ gibt einen Ordner ab, den es selbst gerade verlassen hat
// SHA-256 eines Datenstroms, wahlweise zugleich nach copyTo kopiert; check läuft nach jedem gelesenen Block mit der Größe bis dahin (Abbruch, Obergrenze)
internal fun hashStream(input: java.io.InputStream, copyTo: java.io.OutputStream? = null, check: (Long) -> Unit = {}): DocumentTools.Fingerprint {
    val digest = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(65536); var size = 0L
    while (true) { val n = input.read(buffer); if (n < 0) break; size += n; check(size); copyTo?.write(buffer, 0, n); digest.update(buffer, 0, n) }
    return DocumentTools.Fingerprint(size, digest.digest().joinToString("") { "%02x".format(it) })
}
// Dasselbe in einer Coroutine: bricht zwischen den Blöcken ab
internal suspend fun hashWhileActive(input: java.io.InputStream, copyTo: java.io.OutputStream? = null): DocumentTools.Fingerprint {
    val job = currentCoroutineContext(); return hashStream(input, copyTo) { job.ensureActive() }
}
// Vor dem Löschen eines Originals: die Kopie liegt sonst womöglich nur im Zwischenspeicher und wäre bei leerem Akku verloren. Anbieter über eine Pipe können das nicht
internal fun syncToDisk(output: java.io.OutputStream) { output.flush(); try { (output as? java.io.FileOutputStream)?.fd?.sync() } catch (_: java.io.SyncFailedException) {} }
internal fun releaseUnusedPermission(context: Context, uri: Uri?, ignoreOpen: Boolean = false) {
    if (uri == null || uri.scheme != "content") return
    val resolver = context.contentResolver
    val key = runCatching { permissionKey(uri.toString()) }.getOrNull() ?: return
    if (!ignoreOpen && key in openFolders) return
    val held = resolver.persistedUriPermissions.filter { runCatching { permissionKey(it.uri.toString()) }.getOrNull() == key }.takeIf { it.isNotEmpty() } ?: return
    val used = try {
        (listOf(context.getSharedPreferences("luma-cloud", Context.MODE_PRIVATE).getString("tree", null), BackupController.targetUri(context), SelectionJournal(context).read()?.tree) +
            TransferJournal(context).read()?.let { listOf(it.source, it.destination) }.orEmpty() +
            context.getSharedPreferences("luma", Context.MODE_PRIVATE).getStringSet("imports", emptySet()).orEmpty() + BackupController.restoreTrees(context)).mapNotNull(::permissionKey).toSet()
    } catch (_: Exception) { return }
    if (key in used) return
    held.forEach { p -> runCatching { resolver.releasePersistableUriPermission(p.uri,
        (if (p.isReadPermission) android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or (if (p.isWritePermission) android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)) } }
}

class DocumentTools(context: Context) {
    private val context = context.applicationContext
    private val resolver = this.context.contentResolver
    fun root(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    suspend fun describe(uri: Uri): DocumentEntry = requireNotNull(find(uri))
    internal suspend fun find(uri: Uri): DocumentEntry? = withContext(Dispatchers.IO) {
        val query = try { resolver.query(uri, COLUMNS, android.os.Bundle(), null) } catch (_: java.io.FileNotFoundException) { return@withContext null }
            catch (e: IllegalArgumentException) { if (missing(uri)) return@withContext null; throw e }
            catch (e: SecurityException) { if (missing(uri)) return@withContext null; throw e }
        if (query == null) { if (missing(uri)) return@withContext null; throw java.io.IOException() }
        query.use { cursor -> if (!cursor.moveToFirst()) null else DocumentEntry(uri, cursor.getString(1), cursor.getString(2), cursor.getInt(3), if (cursor.isNull(4)) -1 else cursor.getLong(4)) }
    }
    private fun missing(uri: Uri): Boolean = try {
        DocumentsContract.isTreeUri(uri) && DocumentsContract.getDocumentId(uri) != DocumentsContract.getTreeDocumentId(uri) &&
            resolver.query(root(uri), COLUMNS, android.os.Bundle(), null)?.use { it.moveToFirst() } == true
    } catch (_: Exception) { false }
    // Cloud-Anbieter liefern zuerst oft eine unvollständige Liste („lädt noch“): fehlende Einträge gälten sonst als gelöscht.
    // Nur die Ordneransicht darf sie zeigen (partial); alles, was kopiert, sichert oder vergleicht, fragt bis zu 10 s neu und gibt dann auf
    suspend fun children(parent: Uri, limit: Int = 5000, partial: Boolean = false, loadingRetries: Int = 20, onIncomplete: () -> Unit = {}): List<DocumentEntry> = withContext(Dispatchers.IO) {
        val result = mutableListOf<DocumentEntry>()
        val query = DocumentsContract.buildChildDocumentsUriUsingTree(parent, DocumentsContract.getDocumentId(parent))
        var attempt = 0
        while (true) {
            result.clear()
            val loading = resolver.query(query, COLUMNS, android.os.Bundle(), null)?.use { cursor ->
                if (cursor.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true) { if (!partial) return@use true; onIncomplete() }
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    requireMessage(result.size < limit, R.string.folder_too_large)
                    result += DocumentEntry(DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(0)), cursor.getString(1), cursor.getString(2), cursor.getInt(3), if (cursor.isNull(4)) -1 else cursor.getLong(4))
                }
                false
            } ?: throw java.io.IOException()
            if (!loading) break
            if (++attempt >= loadingRetries) throw java.io.IOException("Listing still loading")
            kotlinx.coroutines.delay(500)
        }
        result.sortedWith(compareBy<DocumentEntry> { !it.directory }.thenBy { it.name.lowercase(java.util.Locale.ROOT) })
    }
    suspend fun createFolder(parent: Uri, value: String) = withContext(Dispatchers.IO) {
        val name = documentName(value)
        val entries = children(parent)
        requireMessage(entries.size < 5000, R.string.folder_too_large)
        requireMessage(entries.none { it.name.equals(name, true) }, R.string.file_name_exists)
        requireNotNull(DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name))
    }
    suspend fun rename(parent: Uri, source: DocumentEntry, value: String) = withContext(Dispatchers.IO) {
        val name = documentName(value)
        requireMessage(source.renameable, R.string.provider_action_unsupported)
        requireMessage(children(parent).none { it.uri != source.uri && it.name.equals(name, true) }, R.string.file_name_exists)
        requireNotNull(DocumentsContract.renameDocument(resolver, source.uri, name))
    }
    suspend fun delete(parent:Uri,source:DocumentEntry)=withContext(Dispatchers.IO) {
        requireMessage(source.deletable && children(parent).any {it.uri==source.uri && it.name==source.name && it.mime==source.mime},R.string.source_review_changed)
        requireMessage(DocumentsContract.deleteDocument(resolver,source.uri),R.string.file_action_failed)
    }

    internal data class VerifiedCopy(val uri: Uri, val fingerprint: Fingerprint)
    internal data class Fingerprint(val size: Long, val sha256: String)
    internal suspend fun fingerprint(uri: Uri, strict: Boolean = false): Fingerprint = OriginalStreams.open(context, uri, strict).use { hashWhileActive(it) }
    // Beginnt die Quelle genau mit diesen Bytes? Nur dann ist eine kleinere gleichnamige Datei die halbe Kopie eines abgebrochenen Laufs
    // Eine Datei unter dem vorgemerkten Namen gehört nur dann zu uns, wenn sie leer ist oder genau so beginnt wie die Quelle;
    // eine fremde Datei, die inzwischen dort liegt (Sync, Nutzer), wird weder überschrieben noch verworfen
    internal suspend fun isPartialCopy(entry: DocumentEntry, source: Uri): Boolean {
        if (entry.size == 0L) return true
        val sourceSize = find(source)?.size ?: return false
        if (sourceSize >= 0 && entry.size > sourceSize) return false
        val part = try { fingerprint(entry.uri) } catch (_: java.io.IOException) { return false } catch (_: SecurityException) { return false }
        return (sourceSize < 0 || part.size <= sourceSize) && startsWith(source, part)
    }

    // Die halbe Kopie kann mit oder ohne Standort entstanden sein (Freigabe seither erteilt oder entzogen): beide Fassungen vergleichen
    internal suspend fun startsWith(source: Uri, part: Fingerprint): Boolean {
        suspend fun matches(open: () -> java.io.InputStream?): Boolean = try {
            open()?.use { input ->
                var left = part.size
                val head = object : java.io.FilterInputStream(input) {
                    override fun read(b: ByteArray, off: Int, len: Int): Int { if (left <= 0) return -1; val n = super.read(b, off, minOf(len.toLong(), left).toInt()); if (n > 0) left -= n; return n }
                }
                hashWhileActive(head) == part
            } ?: false
        } catch (_: java.io.IOException) { false } catch (_: SecurityException) { false }
        return matches { OriginalStreams.open(context, source) } || OriginalStreams.eligible(source) && matches { resolver.openInputStream(source) }
    }

    // existing: kleingeschriebene Namen im Ziel, die der Aufrufer schon einmal gelesen hat; neue Namen kommen dazu
    internal suspend fun copyVerified(source: DocumentEntry, target: Uri, existing: MutableSet<String>, strict: Boolean = false, fixed: String? = null, onLeftover: (Uri) -> Unit = {}): VerifiedCopy {
        requireMessage(source.uri != target, R.string.provider_action_unsupported)
        val name = fixed ?: freeName(source.name, existing)
        val created = requireNotNull(DocumentsContract.createDocument(resolver, target, source.mime, name))
        existing += name.lowercase(java.util.Locale.ROOT)
        var verified = false
        try {
            val expected = OriginalStreams.open(context, source.uri, strict).use { input ->
                resolver.openOutputStream(created, "wt")?.use { output -> hashWhileActive(input, output).also { if (strict) syncToDisk(output) } } ?: throw java.io.IOException()
            }
            requireMessage(expected == fingerprint(created, strict), R.string.copy_verification_failed)
            currentCoroutineContext().ensureActive()
            verified = true
            return VerifiedCopy(created, expected)
        } finally {
            if (!verified) withContext(NonCancellable + Dispatchers.IO) {
                if (!runCatching { DocumentsContract.deleteDocument(resolver, created) }.getOrDefault(false)) onLeftover(created)
            }
        }
    }
    companion object {
        private val COLUMNS = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_FLAGS, DocumentsContract.Document.COLUMN_SIZE)
        fun freeName(original: String, existing: Set<String>): String {
            val name = copyName(original)
            if (name.lowercase(java.util.Locale.ROOT) !in existing) return name
            val dot = name.lastIndexOf('.').takeIf { it > 0 && name.length - it <= 20 } ?: name.length
            val base = name.take(dot); val extension = name.substring(dot)
            for (i in 2..10_000) {
                val candidate = base.take((120 - extension.length - " ($i)".length).coerceAtLeast(1)) + " ($i)" + extension
                if (candidate.lowercase(java.util.Locale.ROOT) !in existing) return candidate
            }
            throw IllegalStateException()
        }
    }
}
