package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.core.content.edit
import de.luma.gallery.model.GalleryMedia
import org.json.JSONArray
import org.json.JSONObject
import java.io.File


internal data class TransferNode(val source: String, val parent: Int, val name: String, val mime: String,
    val flags: Int, var target: String? = null, var targetName: String? = null,
    var size: Long = -1, var hash: String? = null, var deleting: Boolean = false, var removed: Boolean = false,
    // Bibliotheks-ID der Quelle, vor dem Löschen gemerkt: Favoriten, Archiv und Alben hängen daran
    var media: String? = null,
    // Ihr Datum in der Galerie, für die Kopie
    var date: Long = 0,
    // Beim Kopieren: Quelle war schon fort, bevor sie an der Reihe war
    var skipped: Boolean = false) {
    val directory get() = mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR
}
// Nach dem Erfolg braucht nur die Dateiansicht noch den Quellordner; das Recht auf den Zielordner zählte sonst dauerhaft gegen das Import-Budget
internal fun releaseTransferTarget(context: Context, task: TransferTask) {
    if (permissionKey(task.destination) != permissionKey(task.source)) releaseUnusedPermission(context, Uri.parse(task.destination))
}
internal data class TransferTask(val source: String, val destination: String, val move: Boolean,
    val nodes: MutableList<TransferNode> = mutableListOf(), var verified: Boolean = false, var sourceParent: String? = null) {
    fun json(): String = JSONObject().put("version", 1).put("source", source).put("destination", destination)
        .put("move", move).put("sourceParent", sourceParent).put("verified", verified).put("nodes", JSONArray(nodes.map { n ->
            JSONObject().put("source", n.source).put("parent", n.parent).put("name", n.name).put("mime", n.mime)
                .put("flags", n.flags).put("target", n.target).put("targetName", n.targetName).put("size", n.size)
                .put("hash", n.hash).put("deleting", n.deleting).put("removed", n.removed).put("media", n.media).put("date", n.date).put("skipped", n.skipped)
        })).toString()
    companion object {
        fun read(value: String): TransferTask {
            require(value.toByteArray().size <= 8 * 1024 * 1024)
            val j = JSONObject(value); require(j.getInt("version") == 1)
            fun uri(value: String) = value.also { require(it.length <= 8192 && Uri.parse(it).scheme == "content") }
            val a = j.getJSONArray("nodes"); require(a.length() <= 5000)
            val task = TransferTask(uri(j.getString("source")), uri(j.getString("destination")), j.getBoolean("move"), verified = j.getBoolean("verified"), sourceParent = if (j.isNull("sourceParent")) null else uri(j.getString("sourceParent")))
            for (i in 0 until a.length()) {
                val n = a.getJSONObject(i); val parent = n.getInt("parent"); require(parent >= -1 && parent < i && (i == 0) == (parent == -1))
                val node = TransferNode(uri(n.getString("source")), parent, storedName(n.getString("name")), n.getString("mime"), n.getInt("flags"),
                    if (n.isNull("target")) null else uri(n.getString("target")), if (n.isNull("targetName")) null else storedName(n.getString("targetName")),
                    n.getLong("size"), if (n.isNull("hash")) null else n.getString("hash"), n.getBoolean("deleting"), n.getBoolean("removed"),
                    if (n.isNull("media")) null else n.getString("media"), n.optLong("date"), n.optBoolean("skipped"))
                require(node.mime.length in 1..256 && node.size >= -1 && (node.hash == null || node.hash!!.matches(Regex("[a-f0-9]{64}"))))
                require(!node.skipped || !task.move); require(!node.removed || node.deleting); require(!node.deleting || task.verified && task.move)
                if (parent >= 0) require(task.nodes[parent].directory)
                task.nodes += node
            }
            require(task.nodes.map { it.source }.distinct().size == task.nodes.size)
            return task
        }
    }
}
// Bibliotheks-ID eines Dokuments wie in GalleryMedia.id; null, wenn es nicht (oder noch nicht) in der Bibliothek steht
internal fun libraryId(context: Context, document: Uri, video: Boolean): String? =
    runCatching { android.provider.MediaStore.getMediaUri(context, document) }.getOrNull()?.takeIf { it.authority == "media" }?.lastPathSegment?.toLongOrNull()
        ?.let { android.content.ContentUris.withAppendedId(mediaCollection(video), it).toString() }
// Was für die Kopie zu merken ist: nichts, wenn sie eine Aufnahmezeit hat. Der Name kommt aus der Bibliothek, der Anbieter kann den geplanten geändert haben
internal fun keptDate(context: Context, copy: String, date: Long, planned: String): Pair<Long, String>? = runCatching {
    context.contentResolver.query(Uri.parse(copy), arrayOf(android.provider.MediaStore.MediaColumns.DATE_TAKEN, android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (!c.moveToFirst()) date to planned else if (c.getLong(0) > 0) null else date to (c.getString(1) ?: planned) } }.getOrDefault(date to planned)
// Datum wie in der Galerie: Aufnahmezeit, sonst seit wann Android die Datei kennt
internal fun libraryDate(context: Context, media: Uri): Long? = runCatching {
    context.contentResolver.query(media, arrayOf(android.provider.MediaStore.MediaColumns.DATE_TAKEN, android.provider.MediaStore.MediaColumns.DATE_ADDED), null, null, null)?.use { c ->
        if (!c.moveToFirst()) null else c.getLong(0).takeIf { it > 0 } ?: (c.getLong(1) * 1000).takeIf { it > 0 } } }.getOrNull()
// Alte → neue ID über „Dateien“ verschobener Medien, bis das ViewModel die Markierungen umgeschrieben hat (die Übertragung läuft auch ohne offene App)
internal class MovedMedia(context: Context) {
    private val prefs = context.getSharedPreferences("gimbo-moved", Context.MODE_PRIVATE)
    fun pending(): Map<String, String> = prefs.all.mapNotNull { (old, new) -> (new as? String)?.let { old to it } }.toMap()
    fun record(moved: Map<String, String>) {
        if (moved.isEmpty()) return
        // Noch nicht umgeschrieben und schon wieder verschoben: gleich auf die neueste ID zeigen
        prefs.edit(commit = true) { pending().forEach { (old, new) -> moved[new]?.let { putString(old, it) } }; moved.forEach { (old, new) -> putString(old, new) } }
    }
    fun done(applied: Map<String, String>) { val now = pending(); prefs.edit { applied.forEach { (old, new) -> if (now[old] == new) remove(old) } } }
}
// Aufnahmezeit verschobener Medien: ohne Datum in der Datei bekäme die Kopie von Android das heutige und spränge an den Anfang der Galerie.
// Der Dateiname sichert ab, falls Android die IDs neu vergibt
internal class MovedDates(context: Context) {
    private val prefs = context.getSharedPreferences("gimbo-moved-dates", Context.MODE_PRIVATE)
    // replaced: alte IDs nach erneutem Verschieben, sonst wüchse die Liste mit jedem Mal
    fun record(dates: Map<String, Pair<Long, String>>, replaced: Set<String> = emptySet()) { if (dates.isNotEmpty() || replaced.any(prefs::contains)) prefs.edit(commit = true) { replaced.forEach(::remove); dates.forEach { (id, value) -> if (value.first > 0) putString(id, "${value.first}|${value.second}") } } }
    fun all(): Map<String, Pair<Long, String>> = prefs.all.mapNotNull { (id, value) -> (value as? String)?.split('|', limit = 2)?.let { parts -> parts[0].toLongOrNull()?.let { id to (it to parts.getOrElse(1) { "" }) } } }.toMap()
    // Nur ohne eigene Aufnahmezeit: steht eine in der Datei (auch später geändert), gilt sie
    companion object {
        fun apply(media: GalleryMedia, dates: Map<String, Pair<Long, String>>): GalleryMedia =
            if (media.takenKnown || dates.isEmpty()) media else of(dates, media.id, media.name, media.timestamp).let { if (it == media.timestamp) media else media.copy(timestamp = it) }
        /** Datum eines Mediums ohne eigene Aufnahmezeit; added: seit wann Android die Datei kennt */
        fun of(dates: Map<String, Pair<Long, String>>, id: String, name: String?, added: Long): Long = dates[id]?.takeIf { it.second == name && it.first < added }?.first ?: added
    }
}
internal class TransferJournal(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "luma-transfer.json"))
    fun write(task: TransferTask) {
        val data = task.json().toByteArray(); require(data.size <= 8 * 1024 * 1024)
        file.writeAtomically(data)
    }
    fun read(): TransferTask? {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return null
        return file.openRead().use { input ->
            val output = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8192)
            while (true) { val count = input.read(buffer); if (count < 0) break; require(output.size() + count <= 8 * 1024 * 1024); output.write(buffer, 0, count) }
            val bytes = output.toByteArray()
            require(bytes.size <= 8 * 1024 * 1024); TransferTask.read(bytes.toString(Charsets.UTF_8))
        }
    }
    fun delete() = file.delete()
}
