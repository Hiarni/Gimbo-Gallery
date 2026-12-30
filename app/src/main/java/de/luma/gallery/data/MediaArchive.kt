package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import de.luma.gallery.R
import de.luma.gallery.localization.messageError
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.util.zip.*

data class ArchiveMedia(val source: GalleryMedia, val entry: String, val mime: String, val bytes: Long, val hash: String)
data class ArchiveReview(val file: File, val backup: BackupReview, val media: List<ArchiveMedia>) {
    val totalBytes get() = media.sumOf { it.bytes }
}

data class ArchiveWriteResult(val skipped: Int = 0, val projectsSkipped: Int = 0, val withoutLocation: Boolean = false)
internal fun archiveReferences(project: EditorProject): List<String> = listOf(project.source.uri.toString()) + project.video?.extraClips.orEmpty().map { it.source.uri.toString() } +
    listOfNotNull(project.video?.music?.uri) + project.video?.audioTracks.orEmpty().map { it.music.uri } + project.video?.overlays.orEmpty().mapNotNull { it.imageUri }
internal fun libraryUri(media: Uri?, mime: String): Uri? {
    if (media == null || media.authority != android.provider.MediaStore.AUTHORITY) return null
    val id = media.lastPathSegment?.toLongOrNull() ?: return null
    if (!mime.startsWith("video/") && !mime.startsWith("image/")) return null
    val collection = mediaCollection(mime.startsWith("video/"))
    return android.content.ContentUris.withAppendedId(collection, id)
}

class MediaArchive(private val context: Context, private val backups: ProjectBackup) {
    private val resolver = context.contentResolver
    suspend fun write(uri: Uri, library: List<GalleryMedia>,snapshot:String?=null,progress:(Int,Int)->Unit={_,_->}): ArchiveWriteResult = withContext(Dispatchers.IO) {
        try { writeArchive(uri,library,snapshot,progress) }
        catch (e: IOException) {
            withContext(NonCancellable) { runCatching { resolver.openOutputStream(uri, "wt")?.close() } }
            if (generateSequence<Throwable>(e) { it.cause }.any { (it as? android.system.ErrnoException)?.errno == android.system.OsConstants.EFBIG || it.message.orEmpty().contains("EFBIG") }) messageError(R.string.archive_file_limit)
            throw e
        }
        // Ziel behalten, aber leeren: der Auftrag schreibt beim Fortsetzen wieder in dieselbe, vom Nutzer gewählte Datei
        catch (e: Throwable) { withContext(NonCancellable) { runCatching { resolver.openOutputStream(uri, "wt")?.close() } }; throw e }
    }
    private fun readable(source: GalleryMedia): Pair<String, InputStream>? {
        val mime = if (source.isDemo) "image/jpeg" else try { resolver.getType(source.uri).orEmpty() } catch (_: SecurityException) { "" }
        if (mime.isEmpty()) return null
        requireMessage(mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/"), R.string.backup_invalid)
        return try { mime to open(source) } catch (_: FileNotFoundException) { null } catch (_: SecurityException) { null }
    }
    // Lesefehler der Quelle von Schreibfehlern des Ziels unterscheiden: nur jene überspringen eine Datei
    private class SourceFailure(cause: IOException) : IOException(cause)
    private class SourceStream(input: InputStream) : FilterInputStream(input) {
        override fun read(): Int = try { super.read() } catch (e: IOException) { throw SourceFailure(e) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = try { super.read(b, off, len) } catch (e: IOException) { throw SourceFailure(e) }
    }
    private suspend fun writeArchive(uri: Uri, library: List<GalleryMedia>,snapshot:String?,progress:(Int,Int)->Unit): ArchiveWriteResult = withContext(Dispatchers.IO) {
        val projectsJson = snapshot ?: backups.snapshot()
        val review = ProjectBackup.decode(projectsJson)
        val referenced = review.projects.flatMap { p -> listOf(p.source) + p.video?.extraClips.orEmpty().map { it.source } +
            listOfNotNull(p.video?.music?.let { GalleryMedia(it.uri, Uri.parse(it.uri), it.name, "", 0, durationMs = it.durationMs) }) +
            p.video?.audioTracks.orEmpty().map { GalleryMedia(it.music.uri, Uri.parse(it.music.uri), it.music.name, "", 0, durationMs = it.music.durationMs) } +
            p.video?.overlays.orEmpty().mapNotNull { o -> o.imageUri?.let { GalleryMedia(it,Uri.parse(it),"Overlay.png","",0) } } }
        val sources = (library + referenced).distinctBy { it.uri.toString() }
        requireMessage(fits(sources), R.string.backup_too_large)
        // Das Verzeichnis entsteht erst nach dem Kopieren: was nicht hineinpasst, vorher ablehnen statt nach Stunden
        requireMessage(manifestEstimate(projectsJson, sources) <= MAX_MANIFEST, R.string.backup_too_large)
        // Auf dem Gerät gespeichert: vorher prüfen, ob es passt, statt das Gerät nach Stunden vollzuschreiben und dann zu scheitern
        targetFree(uri)?.let { free -> requireMessage(free + BackupController.existingBytes(context, uri) > archiveBytes(sources) + 64L * 1024 * 1024, R.string.archive_space_needed) }
        val needed = referenced.mapTo(HashSet()) { it.uri.toString() }
        val missing = mutableSetOf<String>()
        var skipped = 0
        var total = 0L
        val entries = mutableListOf<ArchiveMedia>()
        // Angefangene Einträge nicht lesbarer Dateien lassen sich aus der ZIP nicht zurücknehmen: im Verzeichnis als unvollständig vermerkt
        val incomplete = mutableListOf<String>()
        val projects = resolver.openOutputStream(uri, "wt")?.use { raw -> ZipOutputStream(BufferedOutputStream(raw)).use { zip ->
            zip.setLevel(0)
            for ((index, source) in sources.withIndex()) {
                ensureActive()
                // Zu große Dateien wie nicht lesbare überspringen: sonst bräche erst das Kopieren ab, und mit ihnen gelänge nie ein Archiv
                val opened = if (source.size > MAX_FILE) null else readable(source)
                if (opened == null) { if (source.uri.toString() in needed) missing += source.uri.toString() else skipped++; progress(index+1,sources.size); continue }
                val entry = "media/${entries.size + incomplete.size}"
                val result = try { opened.second.use { input -> zip.putNextEntry(ZipEntry(entry)); copy(SourceStream(input), zip, MAX_FILE) } } catch (_: SourceFailure) { null }
                zip.closeEntry()
                if (result == null) { incomplete += entry; if (source.uri.toString() in needed) missing += source.uri.toString() else skipped++; progress(index+1,sources.size); continue }
                total += result.first
                requireMessage(total <= MAX_TOTAL, R.string.backup_too_large)
                entries += ArchiveMedia(source, entry, opened.first, result.first, result.second)
                progress(index+1,sources.size)
            }
            val kept = review.projects.filter { p -> archiveReferences(p).none { it in missing } }
            val written = entries.mapTo(HashSet()) { it.source.uri.toString() }
            skipped += missing.count { ref -> ref !in written }
            zip.putNextEntry(ZipEntry("manifest.json"))
            val manifest = LimitedOutput(zip, MAX_MANIFEST.toLong())
            manifest.write("{\"format\":\"luma-media\",\"version\":1,\"backup\":".toByteArray())
            manifest.write(ProjectBackup.encode(review.copy(projects = kept)).toByteArray())
            manifest.write(",\"media\":[".toByteArray())
            entries.forEachIndexed { i, e -> ensureActive(); if (i > 0) manifest.write(','.code)
                manifest.write(JSONObject().put("source", RecipeJson.media(e.source)).put("entry", e.entry).put("mime", e.mime).put("bytes", e.bytes).put("sha256", e.hash).toString().toByteArray()) }
            manifest.write("]".toByteArray())
            if (incomplete.isNotEmpty()) manifest.write(",\"incomplete\":${JSONArray(incomplete)}".toByteArray())
            manifest.write("}".toByteArray())
            zip.closeEntry()
            kept.size
        } } ?: throw IOException()
        ArchiveWriteResult(skipped, review.projects.size - projects, !OriginalStreams.located(context) && entries.any { OriginalStreams.eligible(it.source.uri) })
    }
    private class LimitedOutput(private val output: OutputStream, private val limit: Long) : OutputStream() {
        private var written = 0L
        private fun reserve(count: Int) { written += count; requireMessage(written <= limit, R.string.backup_too_large) }
        override fun write(b: Int) { reserve(1); output.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { reserve(len); output.write(b, off, len) }
    }
    suspend fun read(uri: Uri,file:File): ArchiveReview = withContext(Dispatchers.IO) {
        if(file.isFile) {
            try {return@withContext validate(file)} catch(e:CancellationException) {throw e} catch(_:Exception) {file.delete()}
        }
        try {
            val size = runCatching { resolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null } }.getOrNull()
            requireMessage(file.absoluteFile.parentFile!!.usableSpace > (size ?: 0L).coerceAtLeast(0L) + 64L * 1024 * 1024, R.string.backup_space_needed)
            resolver.openInputStream(uri)?.use { input -> file.outputStream().use { copy(input, it, MAX_TOTAL + MAX_MANIFEST + 64L * MAX_READ_FILES) } } ?: throw IOException()
            validate(file)
        } catch (e: Throwable) { file.delete(); throw e }
    }
    internal suspend fun validate(file: File, content: Boolean = true): ArchiveReview = withContext(Dispatchers.IO) {
        ZipFile(file).use { zip ->
            requireMessage(zip.size() in 1..MAX_READ_FILES + 1, R.string.backup_invalid)
            val names = zip.entries().toList().map { it.name }
            requireMessage(names.size in 1..MAX_READ_FILES + 1 && names.distinct().size == names.size && names.all { it == "manifest.json" || it.matches(Regex("media/[0-9]+")) }, R.string.backup_invalid)
            val manifest = requireNotNull(zip.getEntry("manifest.json"))
            val bytes = zip.getInputStream(manifest).use { boundedBytes(it, MAX_MANIFEST) }
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            requireMessage(json.getString("format") == "luma-media" && json.getInt("version") == 1, R.string.backup_invalid)
            val backup = ProjectBackup.decode(json.getJSONObject("backup").toString())
            val media = json.getJSONArray("media"); val incomplete = json.optJSONArray("incomplete")?.let { a -> (0 until a.length()).mapTo(HashSet()) { a.getString(it) } }.orEmpty()
            requireMessage(media.length() <= MAX_READ_FILES && names.size == media.length() + incomplete.size + 1 && names.containsAll(incomplete), R.string.backup_invalid)
            val listed = (0 until media.length()).mapTo(HashSet()) { media.getJSONObject(it).getString("entry") }
            requireMessage(listed.size == media.length() && listed.none { it in incomplete }, R.string.backup_invalid)
            var total = 0L
            val entries = (0 until media.length()).map { index ->
                ensureActive()
                val m = media.getJSONObject(index); val entry = m.getString("entry")
                val size = m.getLong("bytes"); val hash = m.getString("sha256"); val mime = m.getString("mime")
                requireMessage(entry.startsWith("media/") && size in 0..MAX_FILE && hash.matches(Regex("[a-f0-9]{64}")) && mime.length <= 256 &&
                    (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")), R.string.backup_invalid)
                total += size; requireMessage(total <= MAX_TOTAL, R.string.backup_invalid)
                val stored = requireNotNull(zip.getEntry(entry))
                if (content) { val result = zip.getInputStream(stored).use { copy(it, null, size) }; requireMessage(result.first == size && result.second == hash, R.string.backup_invalid) }
                else requireMessage(stored.size == -1L || stored.size == size, R.string.backup_invalid)
                ArchiveMedia(RecipeJson.readMedia(m.getJSONObject("source")), entry, mime, size, hash)
            }
            val known = entries.mapTo(HashSet()) { it.source.uri.toString() }
            requireMessage(known.size == entries.size, R.string.backup_invalid)
            requireMessage(backup.projects.flatMap(::archiveReferences).all { it in known }, R.string.backup_invalid)
            ArchiveReview(file, backup, entries)
        }
    }
    // Das Archiv liegt nach dem vollständig geprüften Einlesen in den App-Daten und jede Datei wird beim Kopieren geprüft:
    // Start und jedes Fortsetzen lesen es nicht noch einmal ganz (60 GB wären rund 10 Minuten ohne Fortschritt)
    internal suspend fun restoreFile(file:File,tree:Uri,journal:ArchiveRestoreJournal,progress:(Int,Int)->Unit):List<Uri> = restoreChecked(validate(file,content=false),tree,journal,progress)
    private suspend fun restoreChecked(checked:ArchiveReview,tree:Uri,journal:ArchiveRestoreJournal,progress:(Int,Int)->Unit):List<Uri> = withContext(Dispatchers.IO) {
        backups.checkRoom(checked.backup, journal.id, checked.media.flatMapTo(HashSet()) { listOf(it.source.id, it.source.uri.toString()) })
        // Außerhalb des Gerätespeichers kennt MediaStore die Dateien nicht: jede würde ein Import, und dafür gilt dieselbe Grenze wie beim Importieren
        if (!indexed(tree)) {
            val gallery = GalleryRepository(context)
            // Beim Fortsetzen schon eingetragene eigene Kopien belegen keinen weiteren Platz
            val registered = gallery.importedReferences()
            val own = journal.targets().count { it in registered }
            val free = (gallery.importBudget - registered.size + own).coerceAtLeast(0)
            requireMessage(checked.media.count { it.mime.startsWith("image/") || it.mime.startsWith("video/") } <= free, R.string.backup_restore_device_storage, free)
        }
        val tools = DocumentTools(context)
        val parent = tools.root(tree)
        if (journal.folder == null) freeBytes(tree)?.let { requireMessage(it >= checked.totalBytes + 64L * 1024 * 1024, R.string.backup_restore_space) }
        val name=journal.folderName
        val folder=journal.folder?.let(Uri::parse) ?: tools.children(parent).firstOrNull {it.directory && (it.name==name || it.name=="Gimbo-Restore-${journal.id}")}?.uri ?: tools.createFolder(parent,name)
        journal.folder=folder.toString()
        val remapped = linkedMapOf<String, GalleryMedia>()
        val ids = mutableMapOf<String, String>()
        val imports = mutableListOf<GalleryMedia>()
        val dates = mutableMapOf<String, Pair<Long, String>>()
        var group = folder
        var groupFiles = emptyMap<String, Uri>()
        val reservedNames = mutableSetOf<String>()
        ZipFile(checked.file).use { zip -> for ((index, m) in checked.media.withIndex()) {
            ensureActive()
            if (index % 1000 == 0) {
                val groupName=(index / 1000 + 1).toString().padStart(4,'0')
                group=tools.children(folder).firstOrNull {it.directory && it.name==groupName}?.uri ?: tools.createFolder(folder,groupName)
                groupFiles = tools.children(group).filter { !it.directory }.associate { it.name to it.uri }
                reservedNames.clear()
            }
            val filename=journal.name(index) ?: DocumentTools.freeName(m.source.name,reservedNames)
            journal.plan(index,filename)
            var target=journal.target(index)?.let(Uri::parse)?.takeIf { tools.find(it) != null }
            val done=target!=null && journal.done(index)==true
            if (target == null) { journal.done(index, false); target = groupFiles[filename] ?: requireNotNull(DocumentsContract.createDocument(resolver,group,m.mime,filename)) }
            journal.target(index,target.toString())
            var verified = false
            try {
                val alreadyVerified=done || runCatching {tools.fingerprint(target)==DocumentTools.Fingerprint(m.bytes,m.hash)}.getOrDefault(false)
                if(!alreadyVerified) zip.getInputStream(zip.getEntry(m.entry)).use { input -> resolver.openOutputStream(target, "wt")?.use { output ->
                    val result = copy(input, output, m.bytes)
                    requireMessage(result.first == m.bytes && result.second == m.hash, R.string.backup_invalid)
                } ?: throw IOException() }
                if (!done) requireMessage(tools.fingerprint(target) == DocumentTools.Fingerprint(m.bytes, m.hash), R.string.copy_verification_failed)
                verified = true
                journal.done(index, true)
                val indexed = if (m.mime.startsWith("image/") || m.mime.startsWith("video/")) libraryUri(runCatching { android.provider.MediaStore.getMediaUri(context, target) }.getOrNull(), m.mime) else null
                val restored = m.source.copy(id = (indexed ?: target).toString(), uri = indexed ?: target, name = tools.describe(target).name, size = m.bytes, isDemo = false, isImported = if (indexed != null) false else m.source.isImported)
                if (indexed == null && (m.mime.startsWith("image/") || m.mime.startsWith("video/"))) imports += restored
                // Ohne Aufnahmezeit in der Datei zählte sonst der Tag der Wiederherstellung
                else if (indexed != null && m.source.timestamp > 0) keptDate(context, restored.id, m.source.timestamp, restored.name)?.let { dates[restored.id] = it }
                reservedNames += restored.name.lowercase(java.util.Locale.ROOT)
                remapped[m.source.uri.toString()] = restored; ids[m.source.id] = restored.id
                progress(index+1,checked.media.size)
            } catch (e: Throwable) {
                if (e !is CancellationException && !verified) withContext(NonCancellable) { if (runCatching { DocumentsContract.deleteDocument(resolver, target) }.getOrDefault(false)) journal.forget(index) }
                throw e
            }
        } }
        MovedDates(context).record(dates)
        // Die Länge bleibt, wie das Projekt sie kennt: eine inzwischen gekürzte Datei ließe sonst alle Projekte und Alben scheitern
        fun moved(source: GalleryMedia) = remapped.getValue(source.uri.toString()).copy(durationMs = source.durationMs)
        val projects = checked.backup.projects.map { p -> p.copy(source = moved(p.source),
            video = p.video?.let { v -> v.copy(extraClips = v.extraClips.map { it.copy(source = moved(it.source)) },
                music = v.music?.let { it.copy(uri = remapped.getValue(it.uri).uri.toString()) },
                audioTracks = v.audioTracks.map { t -> t.copy(music = t.music.copy(uri = remapped.getValue(t.music.uri).uri.toString())) },
                overlays = v.overlays.map { o -> o.copy(imageUri = o.imageUri?.let { remapped.getValue(it).uri.toString() }) }) }) }
        for (project in checked.backup.projects) {
            val sources = listOf(project.source) + project.video?.extraClips.orEmpty().map { it.source }
            for (source in sources) ids.putIfAbsent(source.id, remapped.getValue(source.uri.toString()).id)
        }
        fun marks(all: Set<String>) = all.mapNotNull { ids[it] ?: remapped[it]?.id }.toSet()
        val albums = checked.backup.albums.map { a -> a.copy(mediaIds = marks(a.mediaIds)) }
        val uris = checked.media.filter { it.mime.startsWith("image/") || it.mime.startsWith("video/") }.map { remapped.getValue(it.source.uri.toString()).uri }
        if (imports.isNotEmpty()) GalleryRepository(context).registerGranted(imports.map { it.uri }, imports.associateBy { it.uri })
        backups.restore(BackupReview(projects, albums),journal.id)
        GalleryRepository(context).addMarks(marks(checked.backup.favorites), marks(checked.backup.archived))
        uris
    }
    // Nur Speicher auf dem Gerät: bei Cloud-Anbietern ist der Dateideskriptor oft eine Pipe ohne aussagekräftigen Platz
    // Derselbe Anbieter liefert auch USB-Sticks, die MediaStore nicht einliest. Kennt Android seine Speicher gerade nicht, gilt der Ordner als eingelesen
    private fun indexed(tree: Uri): Boolean {
        if (tree.authority != EXTERNAL_STORAGE) return false
        return indexedVolume(DocumentsContract.getTreeDocumentId(tree), runCatching { android.provider.MediaStore.getExternalVolumeNames(context) }.getOrDefault(emptySet()))
    }
    private fun targetFree(uri: Uri): Long? = if (uri.authority != EXTERNAL_STORAGE && uri.authority != "com.android.providers.downloads.documents") null else try {
        resolver.openFileDescriptor(uri, "r")?.use { val stat = android.system.Os.fstatvfs(it.fileDescriptor); stat.f_bavail * stat.f_frsize }?.takeIf { it > 0 }
    } catch (_: Exception) { null }
    private fun freeBytes(tree: Uri): Long? = try {
        if (tree.authority != EXTERNAL_STORAGE) null else {
            val volume = DocumentsContract.getTreeDocumentId(tree).substringBefore(':')
            val storage = context.getSystemService(android.os.storage.StorageManager::class.java)
            val directory = if (volume.equals("primary", true)) android.os.Environment.getExternalStorageDirectory()
                else if (android.os.Build.VERSION.SDK_INT >= 30) storage.storageVolumes.firstOrNull { it.uuid.equals(volume, true) }?.directory else null
            directory?.usableSpace?.takeIf { it > 0 }
        }
    } catch (_: Exception) { null }
    private fun open(source: GalleryMedia): InputStream = PhotoEngine.openDemo(context, source) ?: OriginalStreams.open(context, source.uri)
    private suspend fun copy(input: InputStream, output: OutputStream?, limit: Long): Pair<Long, String> {
        val job = currentCoroutineContext()
        return hashStream(input, output) { total -> job.ensureActive(); requireMessage(total <= limit, R.string.backup_invalid) }.let { it.size to it.sha256 }
    }
    private suspend fun boundedBytes(input: InputStream, limit: Int): ByteArray { val out = ByteArrayOutputStream(); copy(input, out, limit.toLong()); return out.toByteArray() }
    companion object {
        // Je Eintrag die Quelle plus Reserve für Eintragsname, MIME-Typ, Größe und Prüfsumme (zusammen gut 150 Byte)
        internal fun manifestEstimate(projects: String, sources: List<GalleryMedia>): Long =
            projects.toByteArray(Charsets.UTF_8).size + 64L + sources.sumOf { RecipeJson.media(it).toString().toByteArray(Charsets.UTF_8).size + 200L }
        internal fun indexedVolume(treeId: String, known: Set<String>): Boolean {
            val volume = treeId.substringBefore(':')
            return volume == "primary" || volume == "home" || known.isEmpty() || volume.lowercase(java.util.Locale.ROOT) in known
        }
        private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"
        // Schreiben: so viele Einträge passen mit üblichen Namen sicher ins 32-MB-Verzeichnis; Lesen nimmt auch ältere, größere Archive an
        // Vor dem Dateiwähler prüfbar: sonst legt der Nutzer erst eine Datei an, und die Sicherung scheitert danach
        fun fits(media: List<GalleryMedia>) = media.size <= MAX_FILES && archiveBytes(media) <= MAX_TOTAL
        private fun archiveBytes(media: List<GalleryMedia>) = media.sumOf { if (it.size in 0..MAX_FILE) it.size else 0L }
        const val MAX_FILES = 60_000; const val MAX_READ_FILES = 100_000; const val MAX_MANIFEST = 32 * 1024 * 1024; const val MAX_FILE = 20L * 1024 * 1024 * 1024; const val MAX_TOTAL = 100L * 1024 * 1024 * 1024 }
}
