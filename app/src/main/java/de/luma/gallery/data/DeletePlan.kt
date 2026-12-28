package de.luma.gallery.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import de.luma.gallery.R
import de.luma.gallery.localization.MessageArgumentException
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Was beim Löschen einer Datei oder eines Ordners passiert: media kann in den Papierkorb, others nur endgültig weg.
 * trashed zählt Dateien, die schon im Papierkorb liegen: Android bewahrt sie im alten Ordner auf, mit ihm wären sie verloren.
 * hidden zählt Fotos und Videos, die die App ohne vollen Medienzugriff nicht sieht: ob sie in den Papierkorb könnten, ist unbekannt.
 * complete ist false, wenn der Ordner zu groß zum Durchzählen ist.
 */
data class DeletePlan(val entry: DocumentEntry, val media: List<GalleryMedia> = emptyList(), val others: List<DocumentEntry> = emptyList(),
    val unindexed: Int = 0, val trashed: Int = 0, val trashHere: Boolean = false, val hidden: Int = 0, val complete: Boolean = true)

class DeletePlanner(context: Context, private val fullAccess: (Context) -> Boolean = de.luma.gallery.ui.PermissionSetup::media, private val limit: Int = MAX_FILES,
    private val volumes: (Context) -> Set<String> = { MediaStore.getExternalVolumeNames(it) }) {
    private val context = context.applicationContext
    private val tools = DocumentTools(this.context)

    suspend fun plan(entry: DocumentEntry): DeletePlan = withContext(Dispatchers.IO) {
        val mounted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) volumes(context) else emptySet()
        val place = place(entry.uri, mounted)
        // Vor dem Lesen der Mediathek: ein währenddessen erteilter Zugriff darf Unsichtbares nicht zu „anderen Dateien“ machen
        val seesAll = place == null || fullAccess(context)
        val known = place?.let { indexed(it.first, if (entry.directory) it.second else it.second.substringBeforeLast('/', ""), seesAll) }.orEmpty()
        val files = mutableListOf<DocumentEntry>()
        if (entry.directory) {
            val open = ArrayDeque(listOf(entry.uri))
            while (open.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                // Mehr als das Limit je Ordner liest children nicht: dann bleibt nur das endgültige Löschen, mit Hinweis
                val children = try { tools.children(open.removeFirst(), limit = limit) } catch (e: MessageArgumentException) { if (e.messageRes != R.string.folder_too_large) throw e; null }
                children?.forEach { if (it.directory) open += it.uri else files += it }
                if (children == null || files.size + open.size > limit) return@withContext DeletePlan(entry, trashHere = place != null, complete = false)
            }
        } else files += entry
        val media = mutableListOf<GalleryMedia>(); val others = mutableListOf<DocumentEntry>(); var trashed = 0; var unindexed = 0; var hidden = 0
        files.forEach { file ->
            currentCoroutineContext().ensureActive()
            val visual = file.mime.startsWith("image/") || file.mime.startsWith("video/")
            val item = place?.let { place(file.uri, mounted) }?.let { known[it.second.lowercase(Locale.ROOT)] }
            when {
                item != null -> media += item
                file.name.startsWith(TRASHED) -> trashed++
                visual && !seesAll -> hidden++
                else -> { others += file; if (visual) unindexed++ }
            }
        }
        DeletePlan(entry, media.distinctBy { it.id }, others, unindexed, trashed, place != null, hidden)
    }

    /** Löscht nur, was beim Prüfen gezeigt wurde und seither gleich ist; liefert die Zahl der gelöschten Dateien. */
    suspend fun deleteOthers(files: List<DocumentEntry>): Int = withContext(Dispatchers.IO) {
        files.count { file ->
            currentCoroutineContext().ensureActive()
            try {
                val now = tools.find(file.uri)
                now != null && !now.directory && now.name == file.name && now.mime == file.mime && now.size == file.size &&
                    DocumentsContract.deleteDocument(context.contentResolver, file.uri)
            } catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; false }
        }
    }

    // Speicher und Pfad hinter einer Datei aus der Android-Ordnerauswahl; null bei Cloud-Anbietern und Sticks, die Android nicht als Mediathek führt
    private fun place(uri: Uri, mounted: Set<String>): Pair<String, String>? {
        if (uri.authority != "com.android.externalstorage.documents") return null
        val (volume, path) = documentPlace(runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null) ?: return null
        return if (volume in mounted) volume to path else null
    }

    private suspend fun indexed(volume: String, folder: String, seesAll: Boolean): Map<String, GalleryMedia> {
        val result = HashMap<String, GalleryMedia>()
        for (video in listOf(false, true)) {
            val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.SIZE)
            val args = Bundle().apply {
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?")
                putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(if (folder.isEmpty()) "%" else "$folder/%"))
            }
            // Ohne Freigabe für Fotos oder Videos bleibt die Liste leer: plan zählt die Dateien dann als hidden
            try {
                // Kein Cursor (MediaProvider startet gerade neu): Fehler, sonst gälten alle Fotos als nicht papierkorbfähig und nur das endgültige Löschen bliebe
                (context.contentResolver.query(mediaCollection(video, volume), columns, args, null) ?: de.luma.gallery.localization.messageError(R.string.media_load_failed)).use { cursor ->
                    while (cursor.moveToNext()) {
                        currentCoroutineContext().ensureActive()
                        val name = cursor.getString(1) ?: continue
                        val path = cursor.getString(2).orEmpty().trim('/')
                        // LIKE kennt Platzhalter: „_“ und „%“ im Ordnernamen träfen sonst auch Nachbarordner
                        if (folder.isNotEmpty() && !(path + "/").startsWith("$folder/", true)) continue
                        val uri = ContentUris.withAppendedId(mediaCollection(video), cursor.getLong(0))
                        result[(if (path.isEmpty()) name else "$path/$name").lowercase(Locale.ROOT)] =
                            GalleryMedia(uri.toString(), uri, name, path.substringAfterLast('/'), 0, video, 0, cursor.getLong(3))
                    }
                }
            } catch (e: SecurityException) { if (seesAll) throw e }
        }
        return result
    }

    private companion object { const val MAX_FILES = 50_000; const val TRASHED = ".trashed-" }
}

/** „primary:DCIM/Urlaub“ → Mediathek-Speicher und Pfad. */
internal fun documentPlace(documentId: String): Pair<String, String>? {
    val root = documentId.substringBefore(':', "").ifEmpty { return null }
    val path = documentId.substringAfter(':').trim('/')
    return when (root) {
        "primary" -> MediaStore.VOLUME_EXTERNAL_PRIMARY to path
        "home" -> MediaStore.VOLUME_EXTERNAL_PRIMARY to "Documents/$path".trimEnd('/')
        else -> root.lowercase(Locale.ROOT) to path
    }
}
