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
internal class CaptureDates(private val context: Context) {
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
            val edited = original.copyTo(File(dir, "edited"))
            ExifInterface(edited).run { stamp(this, millis); saveAttributes() }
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
        } finally { if (settled) dir.deleteRecursively() }
    }

    /** Nach einem Abbruch mitten im Schreiben das Original zurückbringen. true: nur als neue Datei möglich, die unvollständige liegt noch da. */
    suspend fun recover(): Boolean = withContext(Dispatchers.IO) { if (!root.exists()) return@withContext false; running.withLock {
        var copied = false
        root.listFiles().orEmpty().forEach { dir ->
            val journal = AtomicFile(File(dir, JOURNAL)); val original = File(dir, ORIGINAL)
            // Ohne Eintrag wurde noch nichts geschrieben
            val saved = if (journal.baseFile.exists() || File(journal.baseFile.path + ".bak").exists()) runCatching { journal.readJson() }.getOrNull() else null
            if (saved == null) { dir.deleteRecursively(); return@forEach }
            val uri = Uri.parse(saved.getString("uri"))
            try {
                if (sha256Hex(original) != saved.getString("before")) return@forEach
                val now = try { hash(uri) } catch (error: java.io.FileNotFoundException) {
                    // Gelöscht: nichts zurückzubringen. Karte nicht eingesteckt: warten
                    if (runCatching { MediaStore.getExternalVolumeNames(context) }.getOrNull()?.contains(saved.optString("volume")) == true) dir.deleteRecursively()
                    return@forEach
                }
                if (now != saved.getString("before") && now != saved.getString("after")) {
                    try { write(original, uri); check(hash(uri) == saved.getString("before")) } catch (_: SecurityException) {
                        // Nach einem Neustart fehlt die Freigabe
                        val name = saved.getString("name"); val extension = name.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
                        val mime = when (extension) { "png" -> "image/png"; "webp" -> "image/webp"; else -> "image/jpeg" }
                        GalleryRepository(context).saveCopy(original, false, mime, extension, "${name.substringBeforeLast('.').take(80)}-${dir.name.take(8)}"); copied = true
                    }
                }
                dir.deleteRecursively()
            } catch (error: Exception) { if (error is CancellationException) throw error }
        }
        copied
    } }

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
        // MP4 zählt Sekunden seit 1904
        internal const val EPOCH_1904 = 2_082_844_800L
        private val formats = setOf("jpg", "jpeg", "png", "webp", "mp4", "m4v", "mov", "3gp")
        /** Formate, in die sich ein Aufnahmedatum schreiben lässt; HEIC, GIF und MKV gehören nicht dazu. */
        fun supported(item: GalleryMedia) = canManageMedia(item) && item.name.substringAfterLast('.', "").lowercase(Locale.ROOT) in formats

        private fun local(millis: Long) = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.ROOT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
        /** Mit Zeitzone: ohne sie verwirft Android das Datum, wenn es weit von der Änderungszeit der Datei abweicht. */
        fun stamp(exif: ExifInterface, millis: Long) {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, local(millis))
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, DateTimeFormatter.ofPattern("xxx", Locale.ROOT).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())))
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
        private val dated = Regex("""(?<!\d)((?:19|20)\d\d)([-_.]?)(0[1-9]|1[0-2])\2(0[1-9]|[12]\d|3[01])(?:(?:[-_ T.]| at | um )?([01]\d|2[0-3])([-_.:]?)([0-5]\d)\6([0-5]\d)|(?!\d))""")
        private val epoch = Regex("""(?<!\d)(1\d{12})(?!\d)""")
        private val whatsApp = Regex("""-WA(\d{1,4})""")
        /**
         * Datum aus dem Dateinamen, sonst null. Steht dort nur der Tag, bleibt eine passende bekannte Uhrzeit;
         * sonst mittags, WhatsApp-Bilder nach ihrer Nummer, damit ihre Reihenfolge stimmt.
         */
        fun fromName(item: GalleryMedia, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Long? {
            val found = dated.find(item.name)?.let { match ->
                val (year, _, month, day, hour, _, minute, second) = match.destructured
                val date = runCatching { LocalDate.of(year.toInt(), month.toInt(), day.toInt()) }.getOrNull() ?: return@let null
                if (hour.isNotEmpty()) LocalDateTime.of(date, LocalTime.of(hour.toInt(), minute.toInt(), second.toInt()))
                    // Pixel-Kameras benennen nach Weltzeit
                    .atZone(if (item.name.startsWith("PXL_")) ZoneOffset.UTC else zone).toInstant().toEpochMilli()
                else if (item.timestamp > 0 && Instant.ofEpochMilli(item.timestamp).atZone(zone).toLocalDate() == date) item.timestamp
                else date.atTime(12, 0).plusSeconds(whatsApp.find(item.name)?.groupValues?.get(1)?.toLong() ?: 0).atZone(zone).toInstant().toEpochMilli()
            } ?: epoch.find(item.name)?.groupValues?.get(1)?.toLong()
            return found?.takeIf { it > 0 && it <= now + 24 * 3_600_000L }
        }
        /** Ein gemeinsames Datum für mehrere: je eine Sekunde später, damit ihre Reihenfolge bleibt. */
        fun sameDate(items: List<GalleryMedia>, millis: Long): Map<GalleryMedia, Long> =
            items.sortedBy { it.timestamp }.withIndex().associate { (index, item) -> item to millis + index * 1000L }
    }
}
