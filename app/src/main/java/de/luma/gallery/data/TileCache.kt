package de.luma.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.provider.MediaStore
import coil.ImageLoader
import coil.decode.BitmapFactoryDecoder
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.decode.ImageSource
import coil.fetch.SourceResult
import coil.request.Options
import de.luma.gallery.model.GalleryMedia
import java.io.File

/**
 * Fertige Fotokacheln auf der Platte. Scharfe Kacheln entstehen aus dem Original (mehrere MB lesen, 12 MP und mehr entpacken);
 * ohne Ablage fiele das bei jedem Start und jedem Zurückscrollen wieder an und kostet Zeit und Akku.
 * Liegt im Cache-Ordner der App: Android darf ihn jederzeit leeren, in Sicherungen kommt er nicht vor.
 */
internal class TileCache(private val folder: File, limit: Long? = null) {
    private val limit by lazy { limit ?: (folder.parentFile!!.usableSpace / 50).coerceIn(20L shl 20, 200L shl 20) }
    private var bytes = -1L
    // Kacheln, deren Original gerade gelesen wird; schwach gehalten, abgebrochene verschwinden von selbst
    private val loading = java.util.Collections.newSetFromMap(java.util.WeakHashMap<TileTarget, Boolean>())

    fun file(id: String, stamp: String, width: Int, height: Int) = File(folder, "$id-$stamp-${width}x$height")

    /** Fertige Kachel oder null. Einmal am Tag als benutzt markiert, damit beim Aufräumen die ältesten gehen. */
    fun find(id: String, stamp: String, width: Int, height: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888, now: Long = System.currentTimeMillis()): Bitmap? {
        // Das Raster verteilt Restpixel auf die vorderen Spalten: rückt ein Foto eine Spalte weiter, zählt auch die um 1 px andere Kachel
        for (offset in intArrayOf(0, 1, -1)) {
            val file = file(id, stamp, width + offset, height + offset)
            val used = file.lastModified()
            if (used == 0L) continue
            val bytes = try { file.readBytes() } catch (_: java.io.IOException) { continue }
            val bitmap = if (complete(bytes)) BitmapFactory.decodeByteArray(bytes, 0, bytes.size - END.size, BitmapFactory.Options().apply { inPreferredConfig = config }) else null
            // Defekt, etwa nach leerem Akku beim Schreiben: weg damit, das Original liefert eine neue
            if (bitmap == null) { file.delete(); continue }
            if (now - used > 86_400_000L) file.setLastModified(now)
            return bitmap
        }
        return null
    }

    // Abgeschnittene oder hinten leere Dateien dekodiert Android ohne Fehler, der Rest bliebe grau: nur mit unserer Endmarke ist sie vollständig
    private fun complete(bytes: ByteArray) = bytes.size > END.size && bytes.copyOfRange(bytes.size - END.size, bytes.size).contentEquals(END)

    /** Erst vollständig schreiben, dann umbenennen: ein Abbruch hinterlässt keine halbe Kachel. */
    fun store(file: File, bitmap: Bitmap, target: TileTarget? = null) {
        val part = try { folder.mkdirs(); File.createTempFile("part", null, folder) } catch (_: java.io.IOException) { return }
        try {
            val format = if (!bitmap.hasAlpha()) Bitmap.CompressFormat.JPEG else if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
            if (part.outputStream().use { out -> bitmap.compress(format, QUALITY, out).also { out.write(END) } } && place(part, file, target)) grown(file.length())
        } catch (_: java.io.IOException) { } finally { part.delete() }
    }

    fun begin(target: TileTarget) { synchronized(loading) { loading += target } }

    // Verschwindet ein Foto, während es noch dekodiert wird, käme seine Kachel sonst nach dem Aufräumen wieder dazu
    private fun place(part: File, file: File, target: TileTarget?) = synchronized(loading) { target?.gone != true && part.renameTo(file) }
    private fun drop(gone: (TileTarget) -> Boolean) = synchronized(loading) { loading.forEach { if (gone(it)) it.gone = true } }

    @Synchronized private fun grown(added: Long) {
        if (bytes >= 0) bytes += added
        if (bytes in 0..limit) return
        // Nachzählen: Android oder „Cache leeren“ können den Ordner bei laufender App geleert haben
        bytes = entries().sumOf { it.length() }
        if (bytes <= limit) return
        // Auf 80 % kürzen, sonst liefe das Aufräumen danach bei jeder neuen Kachel
        entries().map { Triple(it, it.lastModified(), it.length()) }.sortedBy { it.second }.forEach { (file, _, size) ->
            if (bytes <= limit * 8 / 10) return
            if (file.delete()) bytes -= size
        }
    }

    /** Nur Kacheln der Bibliothek im jetzigen Stand ([key]) behalten: Gelöschtes, Papierkorb, Tresor, ohne Zugriff und alte Fassungen gehen. */
    @Synchronized fun keepOnly(keys: Set<String>) {
        drop { "${it.id}-${it.stamp}" !in keys }
        entries().forEach { if (it.name.substringBeforeLast('-') !in keys) it.delete() }
        bytes = -1L
    }

    /** Sofort alle Kacheln dieser Medien entfernen, ohne auf das nächste Laden der Bibliothek zu warten. */
    @Synchronized fun remove(ids: Set<String>) {
        drop { it.id in ids }
        entries().forEach { if (it.name.substringBefore('-') in ids) it.delete() }
        bytes = -1L
    }

    /** Bei geschlossener Galerie anderswo Gelöschtes entfernen, dazu Kacheln von Fotos, deren Datei seit dem letzten Lauf angefasst wurde: dreht eine App
     *  ein Foto und stellt die Änderungszeit zurück, merkt die Mediathek nichts, nur die Statuszeit der Datei verrät es. Läuft im täglichen Papierkorb-Auftrag mit und weckt das Gerät nicht zusätzlich. */
    fun removeVanished(context: Context, touched: (String) -> Long = { path -> try { android.system.Os.stat(path).st_ctime * 1000 } catch (_: android.system.ErrnoException) { 0 } }) {
        val start = System.currentTimeMillis(); val marker = File(folder.path + ".checked"); val last = marker.lastModified()
        val touchedIds = HashSet<String>()
        val ids = entries().mapTo(HashSet()) { it.name.substringBefore('-') }
        if (ids.isEmpty()) return
        val selection = if (Build.VERSION.SDK_INT >= 30) "is_pending = 0 AND is_trashed = 0" else "is_pending = 0"
        // Ohne Antwort der Mediathek nichts auf Verdacht löschen
        try {
            (context.contentResolver.query(mediaCollection(false), arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATA), selection, null, null) ?: return).use {
                while (it.moveToNext()) if (ids.remove(it.getString(0)) && last > 0 && !it.isNull(1) && touched(it.getString(1)) + 1000 > last) touchedIds += it.getString(0)
            }
        } catch (_: RuntimeException) { return }
        if (ids.isNotEmpty() || touchedIds.isNotEmpty()) remove(ids + touchedIds)
        try { marker.createNewFile(); marker.setLastModified(start) } catch (_: java.io.IOException) { }
    }

    private fun entries() = folder.listFiles().orEmpty()

    companion object {
        private const val QUALITY = 92
        private val END = "gimbo".toByteArray()
        // Mit Drehung: manche Apps drehen nur über die Orientierung und behalten Änderungszeit und Größe. Die Generation der Mediathek
        // änderte sich auch bei jeder anderen Kleinigkeit, etwa einem Favoriten, und verwürfe die Kachel umsonst
        fun stamp(media: GalleryMedia) = "${media.dateModified}-${media.size}" + if (media.orientation == 0) "" else "-${media.orientation}"
        fun key(media: GalleryMedia) = "${media.uri.lastPathSegment}-${stamp(media)}"
        fun of(context: Context) = shared ?: synchronized(this) { shared ?: TileCache(File(context.cacheDir, "gimbo-tiles")).also { shared = it } }
        @Volatile private var shared: TileCache? = null
    }
}

/** Kennzeichnet ein Original, dessen Kachel nach dem Dekodieren abgelegt werden soll. */
internal class TileTarget(val cache: TileCache, val id: String, val stamp: String, val width: Int, val height: Int, private val config: Bitmap.Config) : ImageSource.Metadata() {
    /** Foto inzwischen gelöscht oder geändert: nicht mehr ablegen. */
    var gone = false
    fun begin() = cache.begin(this)
    fun find() = cache.find(id, stamp, width, height, config)
    fun store(bitmap: Bitmap) = cache.store(cache.file(id, stamp, width, height), bitmap, this)
}

/** Dekodiert wie Coil selbst und legt die fertige Kachel zusätzlich ab. */
internal class TileDecoder(private val decoder: Decoder, private val target: TileTarget, private val options: Options, private val opaque: Boolean) : Decoder {
    override suspend fun decode(): DecodeResult? {
        val result = decoder.decode() ?: return null
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return result
        // Gedrehte Fotos zeichnet Coil in eine Bitmap mit Alphakanal; als WebP dauerte das Ablegen ein Mehrfaches
        if (opaque) bitmap.setHasAlpha(false)
        target.store(bitmap)
        if (options.config != Bitmap.Config.HARDWARE) return result
        val hardware = bitmap.copy(Bitmap.Config.HARDWARE, false) ?: return result
        return DecodeResult(BitmapDrawable(options.context.resources, hardware), result.isSampled)
    }

    class Factory : Decoder.Factory {
        private val standard = BitmapFactoryDecoder.Factory()
        // Am Inhalt erkennen: der Typ stammt aus der Dateiendung, ein PNG namens .jpg bekäme sonst schwarze Flächen
        private val JPEG = okio.ByteString.of(0xFF.toByte(), 0xD8.toByte())
        override fun create(result: SourceResult, options: Options, imageLoader: ImageLoader): Decoder? {
            val target = result.source.metadata as? TileTarget ?: return null
            // Zum Ablegen im Arbeitsspeicher dekodieren: aus dem Grafikspeicher müsste das Bild erst zurückgelesen werden
            val software = if (options.config == Bitmap.Config.HARDWARE) options.copy(config = Bitmap.Config.ARGB_8888) else options
            return TileDecoder(standard.create(result, software, imageLoader), target, options, result.source.source().rangeEquals(0, JPEG))
        }
    }
}
