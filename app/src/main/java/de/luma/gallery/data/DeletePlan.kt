package de.luma.gallery.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Was beim Löschen einer Datei oder eines Ordners passiert: media kann in den Papierkorb, others nur endgültig weg.
 * trashed zählt Dateien, die schon im Papierkorb liegen: Android bewahrt sie im alten Ordner auf, mit ihm wären sie verloren.
 */
data class DeletePlan(val entry: DocumentEntry, val media: List<GalleryMedia> = emptyList(), val others: List<DocumentEntry> = emptyList(),
    val unindexed: Int = 0, val trashed: Int = 0, val trashHere: Boolean = false)

class DeletePlanner(context: Context, private val volumes: (Context) -> Set<String> = { MediaStore.getExternalVolumeNames(it) }) {
    private val context = context.applicationContext
    private val tools = DocumentTools(this.context)

    suspend fun plan(entry: DocumentEntry): DeletePlan = withContext(Dispatchers.IO) {
        val place = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) place(entry.uri) else null
        val known = place?.let { indexed(it.first, if (entry.directory) it.second else it.second.substringBeforeLast('/', "")) }.orEmpty()
        val files = mutableListOf<DocumentEntry>()
        if (entry.directory) {
            val open = ArrayDeque(listOf(entry.uri))
            while (open.isNotEmpty()) {
                currentCoroutineContext().ensureActive()
                tools.children(open.removeFirst(), limit = MAX_FILES).forEach { if (it.directory) open += it.uri else files += it }
                requireMessage(files.size + open.size <= MAX_FILES, R.string.folder_too_large)
            }
        } else files += entry
        val media = mutableListOf<GalleryMedia>(); val others = mutableListOf<DocumentEntry>(); var trashed = 0; var unindexed = 0
        files.forEach { file ->
            val item = place?.let { place(file.uri) }?.let { known[it.second.lowercase(Locale.ROOT)] }
            when {
                item != null -> media += item
                file.name.startsWith(TRASHED) -> trashed++
                else -> { others += file; if (file.mime.startsWith("image/") || file.mime.startsWith("video/")) unindexed++ }
            }
        }
        DeletePlan(entry, media.distinctBy { it.id }, others, unindexed, trashed, place != null)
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
    private fun place(uri: Uri): Pair<String, String>? {
        if (uri.authority != "com.android.externalstorage.documents") return null
        val (volume, path) = documentPlace(runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null) ?: return null
        return if (volume in volumes(context)) volume to path else null
    }

    private fun indexed(volume: String, folder: String): Map<String, GalleryMedia> {
        val result = HashMap<String, GalleryMedia>()
        for (video in listOf(false, true)) {
            val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.SIZE)
            val args = Bundle().apply {
                putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?")
                putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(if (folder.isEmpty()) "%" else "$folder/%"))
            }
            // Ohne Freigabe für Fotos oder Videos bleibt die Liste leer: die Dateien gelten dann als „andere“ und werden nur nach eigenem Häkchen gelöscht
            try {
                context.contentResolver.query(mediaCollection(video, volume), columns, args, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(1) ?: continue
                        val path = cursor.getString(2).orEmpty().trim('/')
                        // LIKE kennt Platzhalter: „_“ und „%“ im Ordnernamen träfen sonst auch Nachbarordner
                        if (folder.isNotEmpty() && !(path + "/").startsWith("$folder/", true)) continue
                        val uri = ContentUris.withAppendedId(mediaCollection(video), cursor.getLong(0))
                        result[(if (path.isEmpty()) name else "$path/$name").lowercase(Locale.ROOT)] =
                            GalleryMedia(uri.toString(), uri, name, path.substringAfterLast('/'), 0, video, 0, cursor.getLong(3))
                    }
                }
            } catch (_: SecurityException) { }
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
