package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.AtomicFile
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.canManageMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Schreibt das Aufnahmedatum in die Dateien selbst, damit es in jeder App gilt und jeden Umzug übersteht. */
internal class CaptureDates(private val context: Context,
    private val mountedVolumes: () -> Set<String>? = { runCatching { MediaStore.getExternalVolumeNames(context) }.getOrNull() }) {
    private val resolver = context.contentResolver
    private val root get() = File(context.filesDir, "gimbo-capture-dates")

    /** Fehlt unter Android 10 das Schreibrecht, kommt die RecoverableSecurityException durch, bevor etwas geändert ist. */
    suspend fun set(item: GalleryMedia, millis: Long) = withContext(Dispatchers.IO) { running.withLock {
        requireMessage(canManageMedia(item), R.string.local_media_only)
        if (item.isVideo) setVideo(item.uri, millis) else setPhoto(item, millis)
        resolver.notifyChange(item.uri, null)
    } }

    // Vier bzw. acht Bytes an fester Stelle: Bild und Ton bleiben unberührt, eine Sicherungskopie ist nicht nötig
    private fun setVideo(uri: Uri, millis: Long) = (resolver.openFileDescriptor(uri, "rw") ?: throw java.io.IOException()).use { file ->
        java.io.FileInputStream(file.fileDescriptor).channel.let { input ->
            val (position, long) = requireNotNull(creationTime(input)) { "mvhd" }
            val seconds = millis / 1000 + EPOCH_1904
            val value = if (long) ByteBuffer.allocate(8).putLong(seconds) else ByteBuffer.allocate(4).putInt(seconds.toInt())
            value.flip()
            java.io.FileOutputStream(file.fileDescriptor).channel.let { output ->
                var at = position; while (value.hasRemaining()) at += output.write(value, at)
                output.force(true)
            }
        }
    }

    private suspend fun setPhoto(item: GalleryMedia, millis: Long) {
        // Schreibrecht zuerst: ohne wird nichts kopiert
        (resolver.openFileDescriptor(item.uri, "rw") ?: throw java.io.IOException()).close()
        requireMessage(context.filesDir.usableSpace > item.size.coerceAtLeast(16_000_000) * 3, R.string.storage_unavailable)
        val dir = File(root, java.util.UUID.randomUUID().toString()).apply { mkdirs() }
        val journal = AtomicFile(File(dir, JOURNAL))
        var settled = true
        try {
            // Ohne setRequireOriginal schwärzte Android den Ort, und die Datei verlöre ihn beim Zurückschreiben
            val original = File(dir, ORIGINAL)
            (resolver.openInputStream(MediaStore.setRequireOriginal(item.uri)) ?: throw java.io.IOException()).use { input ->
                java.io.FileOutputStream(original).use { input.copyTo(it); it.fd.sync() } }
            val before = sha256Hex(original)
            val edited = File(dir, EDITED)
            if (!ExifDate.copy(original, edited, local(millis), offset(millis))) { original.copyTo(edited, overwrite = true); ExifInterface(edited).run { stamp(this, millis); saveAttributes() } }
            // Nach einem Stromausfall wird die halb geschriebene Datei am Vergleich mit dieser Fassung erkannt
            java.io.RandomAccessFile(edited, "rw").use { it.fd.sync() }
            requireMessage(bounds(edited) == bounds(original) && ExifInterface(edited).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) == local(millis), R.string.copy_verify_failed)
            val after = sha256Hex(edited)
            currentCoroutineContext().ensureActive()
            requireMessage(hash(item.uri) == before, R.string.copy_source_changed)
            withContext(NonCancellable) {
                settled = false
                journal.writeJson(JSONObject().put("uri", item.uri.toString()).put("before", before).put("after", after).put("name", item.name).put("volume", volume(item.uri)))
                try { write(edited, item.uri); requireMessage(hash(item.uri) == after, R.string.copy_verify_failed); settled = true }
                catch (error: Exception) { write(original, item.uri); settled = hash(item.uri) == before; throw error }
            }
            // Android 10 liest das Datum nur aus JPEG
            if (android.os.Build.VERSION.SDK_INT < 30) MovedDates(context).record(mapOf(item.id to (millis to item.name)))
        } finally { if (settled) discard(dir) }
    }

    /** message: das Original kam nur als neue Datei zurück. open: ein Original liegt noch gesichert und wartet, etwa auf die Speicherkarte. */
    data class Recovery(@androidx.annotation.StringRes val message: Int? = null, val open: Boolean = false)
    /** Nach einem Abbruch mitten im Schreiben das Original zurückbringen. Gelöscht wird die Sicherung nur, wenn ihr Inhalt nachweislich wieder an seinem Platz liegt. */
    suspend fun recover(): Recovery = withContext(Dispatchers.IO) { if (!root.exists()) return@withContext Recovery(); running.withLock {
        var message: Int? = null; var open = false
        root.listFiles().orEmpty().forEach { dir ->
            val journal = AtomicFile(File(dir, JOURNAL)); val original = File(dir, ORIGINAL)
            // Ohne Eintrag wurde noch nichts geschrieben
            if (!original.exists() || !journal.baseFile.exists() && !File(journal.baseFile.path + ".bak").exists()) { discard(dir); return@forEach }
            try {
                val saved = journal.readJson(); val before = saved.getString("before"); val uri = Uri.parse(saved.getString("uri"))
                check(sha256Hex(original) == before)
                suspend fun asCopy(reason: Int) {
                    val name = saved.getString("name"); val extension = name.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
                    val mime = when (extension) { "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
                    val copy = GalleryRepository(context).saveCopy(original, false, mime, extension, "${name.substringBeforeLast('.').take(80)}-${dir.name.take(8)}")
                    check(hash(copy) == before); message = reason
                }
                val now = try { hash(uri) } catch (error: java.io.FileNotFoundException) {
                    // Auch eine kurz nicht lesbare Datei meldet sich so: nur eine wirklich fehlende auf eingesteckter Karte gilt als gelöscht
                    if (listed(uri) != false || mountedVolumes()?.contains(saved.optString("volume")) != true) throw error
                    null
                }
                when {
                    now == null -> asCopy(R.string.overwrite_restored_as_copy)
                    now == before || now == saved.getString("after") -> Unit
                    // Inzwischen anderswo bearbeitet: die neue Fassung bleibt
                    !halfWritten(context, uri, false, original, File(dir, EDITED)) -> asCopy(R.string.capture_date_original_copied)
                    else -> try { write(original, uri); check(hash(uri) == before) } catch (_: SecurityException) { asCopy(R.string.overwrite_restored_without_access) } // Nach einem Neustart fehlt die Freigabe
                }
                discard(dir)
            } catch (error: Exception) { if (error is CancellationException) throw error; open = true; if (error is UnsupportedOperationException) message = R.string.capture_date_original_sealed }
        }
        Recovery(message, open)
    } }
    private fun listed(uri: Uri): Boolean? = resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 }
    // Eintrag zuerst: bricht das Löschen ab, gilt der Rest als unbenutzt
    private fun discard(dir: File) { AtomicFile(File(dir, JOURNAL)).delete(); dir.deleteRecursively() }

    private val unfinished get() = File(context.filesDir, "gimbo-capture-dates-open")
    /** Merkt sich einen begonnenen Stapel, damit der nächste Start sagen kann, dass er nicht fertig wurde. */
    suspend fun begin() = withContext(Dispatchers.IO) { active = true; runCatching { unfinished.createNewFile() }; Unit }
    suspend fun end() = withContext(NonCancellable + Dispatchers.IO) { unfinished.delete(); active = false }
    suspend fun interrupted() = withContext(Dispatchers.IO) { !active && unfinished.delete() }

    private fun hash(uri: Uri) = (resolver.openInputStream(MediaStore.setRequireOriginal(uri)) ?: throw java.io.IOException()).use(::sha256Hex)
    private fun write(file: File, uri: Uri) = (resolver.openOutputStream(uri, "wt") ?: throw java.io.IOException()).use { output ->
        file.inputStream().use { it.copyTo(output) }; output.flush()
        try { (output as? java.io.FileOutputStream)?.fd?.sync() } catch (_: java.io.SyncFailedException) {}
    }
    private fun bounds(file: File) = android.graphics.BitmapFactory.Options().run { inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeFile(file.path, this); outWidth to outHeight }
    private fun volume(uri: Uri): String? = runCatching { resolver.query(uri, arrayOf(MediaStore.MediaColumns.VOLUME_NAME), null, null, null)?.use { c ->
        val column = c.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME); if (column >= 0 && c.moveToFirst()) c.getString(column) else null } }.getOrNull()

    companion object {
        private val running = Mutex()
        private const val JOURNAL = "journal.json"
        private const val ORIGINAL = "original"
        private const val EDITED = "edited"
        /** Ein Stapel läuft in diesem Prozess; endet seine Ansicht vorher, gilt er als unterbrochen. */
        @Volatile internal var active = false
        // MP4 zählt Sekunden seit 1904
        internal const val EPOCH_1904 = 2_082_844_800L
        private val formats = setOf("jpg", "jpeg", "png", "webp", "mp4", "m4v", "mov", "3gp")
        /** Formate, in die sich ein Aufnahmedatum schreiben lässt; HEIC, GIF und MKV gehören nicht dazu. */
        fun supported(item: GalleryMedia) = canManageMedia(item) && item.name.substringAfterLast('.', "").lowercase(Locale.ROOT) in formats

        private fun local(millis: Long) = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
        private fun offset(millis: Long) = DateTimeFormatter.ofPattern("xxx", Locale.ROOT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
        /** Mit Zeitzone: ohne sie verwirft Android das Datum, wenn es weit von der Änderungszeit der Datei abweicht. */
        fun stamp(exif: ExifInterface, millis: Long) {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, local(millis))
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset(millis))
            exif.setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, null)
        }

        /** Stelle der Aufnahmezeit im Kopf „mvhd“ und ob sie acht statt vier Bytes lang ist. */
        internal fun creationTime(file: FileChannel): Pair<Long, Boolean>? {
            fun box(from: Long, to: Long, type: String): LongRange? {
                var at = from
                while (at + 8 <= to) {
                    val head = ByteBuffer.allocate(16); while (head.hasRemaining() && file.read(head, at + head.position()) > 0) Unit
                    head.flip(); if (head.remaining() < 8) return null
                    val short = head.getInt().toLong() and 0xffffffffL
                    val name = String(ByteArray(4).also(head::get), Charsets.ISO_8859_1)
                    val start = if (short == 1L) 16 else 8
                    val size = when (short) { 0L -> to - at; 1L -> if (head.remaining() < 8) return null else head.getLong(); else -> short }
                    if (size < start || size > to - at) return null
                    if (name == type) return at + start until at + size
                    at += size
                }
                return null
            }
            val movie = box(0, file.size(), "moov") ?: return null
            val header = box(movie.first, movie.last + 1, "mvhd") ?: return null
            if (header.last - header.first < 20) return null
            val version = ByteBuffer.allocate(1).also { file.read(it, header.first) }.get(0).toInt()
            return if (version > 1) null else header.first + 4 to (version == 1)
        }

        // Kamera, Bildschirmfoto, WhatsApp, Signal …: Jahr-Monat-Tag, oft mit Uhrzeit dahinter
        private val dated = Regex("""(?<!\d)((?:19|20)\d\d)([-_.]?)(0[1-9]|1[0-2])\2(0[1-9]|[12]\d|3[01])(?:(?:[-_ T.]| at | um )?([01]\d|2[0-3]|\d(?=[.:]))([-_.:]?)([0-5]\d)\6([0-5]\d)(?:[ \u00A0\u202F]?([AaPp])[Mm](?![A-Za-z]))?|(?!\d))""")
        private val epoch = Regex("""(?<!\d)(1\d{12})(?!\d)""")
        private val whatsApp = Regex("""-WA(\d{1,4})""")
        /**
         * Datum aus dem Dateinamen, sonst null. Steht dort nur der Tag, bleibt eine passende bekannte Uhrzeit;
         * sonst mittags, WhatsApp-Bilder nach ihrer Nummer, damit ihre Reihenfolge stimmt.
         */
        fun fromName(item: GalleryMedia, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long? {
            val found = dated.find(item.name)?.let { match ->
                val (year, _, month, day, hour, _, minute, second, half) = match.destructured
                val date = runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull() ?: return@let null
                if (hour.isNotEmpty()) LocalDateTime.of(date, LocalTime.of(if (half.isEmpty()) hour.toInt() else hour.toInt() % 12 + if (half.equals("p", true)) 12 else 0, minute.toInt(), second.toInt()))
                    // Pixel-Kameras benennen nach Weltzeit
                    .atZone(if (item.name.startsWith("PXL_")) ZoneOffset.UTC else zone).toInstant().toEpochMilli()
                else if (item.timestamp > 0 && Instant.ofEpochMilli(item.timestamp).atZone(zone).toLocalDate() == date) item.timestamp
                else date.atTime(12, 0).plusSeconds(whatsApp.find(item.name)?.groupValues?.get(1)?.toLong() ?: 0).atZone(zone).toInstant().toEpochMilli()
            } ?: epoch.find(item.name)?.groupValues?.get(1)?.toLong()
            return found?.takeIf { it > 0 && it <= now + 24 * 3_600_000L }
        }
        /** Ein gemeinsames Datum für mehrere: je eine Sekunde später, damit ihre Reihenfolge bleibt; kurz vor Mitternacht entsprechend früher, damit alle auf diesen Tag fallen. */
        fun sameDate(items: List<GalleryMedia>, millis: Long, newestFirst: Boolean = true, zone: ZoneId = ZoneId.systemDefault()): Map<GalleryMedia, Long> {
            val midnight = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val first = minOf(millis, midnight - items.size * 1000L)
            // Gleich alte wie in der Anzeige: dort steht die kleinere ID immer vorn
            val ties = compareBy<GalleryMedia> { it.id }
            return items.sortedWith(compareBy<GalleryMedia> { it.timestamp }.then(if (newestFirst) ties.reversed() else ties)).withIndex().associate { (index, item) -> item to first + index * 1000L }
        }
    }
}

/** Abgebrochen geschrieben: ein Anfangsstück einer der Fassungen oder gar kein Bild oder Video mehr. Sonst hat eine andere App die Datei seither gespeichert. */
internal fun halfWritten(context: Context, uri: Uri, video: Boolean, vararg versions: File): Boolean {
    fun open() = context.contentResolver.openInputStream(MediaStore.setRequireOriginal(uri)) ?: throw java.io.IOException()
    val readable = if (video) android.media.MediaMetadataRetriever().let { probe -> try { probe.setDataSource(context, uri); probe.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes" }
        catch (_: RuntimeException) { false } finally { probe.release() } }
        else open().use { input -> android.graphics.BitmapFactory.Options().run { inJustDecodeBounds = true; android.graphics.BitmapFactory.decodeStream(input, null, this); outWidth > 0 } }
    return !readable || versions.any { version -> version.exists() && open().buffered().use { input -> version.inputStream().buffered().use { other ->
        var same = true; while (same) { val byte = input.read(); if (byte < 0) break; same = byte == other.read() }; same } } }
}
