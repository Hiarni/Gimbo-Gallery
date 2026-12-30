package de.luma.gallery.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.provider.MediaStore
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import coil.size.Dimension
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okio.buffer
import okio.source

/** Kleine Vorschaubilder aus dem Miniaturen-Speicher von Android statt das ganze Foto zu dekodieren. */
class MediaThumbnailFetcher internal constructor(private val context: Context, private val uri: Uri, private val width: Int, private val height: Int, internal val sharp: Boolean = false,
    private val tile: TileTarget? = null) : Fetcher {
    override suspend fun fetch(): FetchResult {
        // Fertige Kachel: ohne Rückfrage bei Android und ohne das Original anzufassen
        // Füllt sie das Ziel nicht, war schon das Original kleiner: als „verkleinert“ gemeldet, verwürfe Coil sie im Arbeitsspeicher jedes Mal
        tile?.find()?.let { return DrawableResult(BitmapDrawable(context.resources, it), isSampled = it.width >= width - 1 && it.height >= height - 1, dataSource = DataSource.DISK) }
        if (sharp && fromOriginal(context.contentResolver.getType(uri))) return original(tile)
        // Abbrechbar: beim schnellen Scrollen soll Android keine Miniaturen für längst überflogene Kacheln mehr erzeugen
        // Ein Wächter löst das Signal beim Abbrechen aus; invokeOnCompletion käme erst, wenn der blockierte Aufruf ohnehin fertig ist
        val signal = android.os.CancellationSignal()
        val bitmap = kotlinx.coroutines.coroutineScope {
            val watcher = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { try { kotlinx.coroutines.awaitCancellation() } finally { signal.cancel() } }
            try { runCatching { context.contentResolver.loadThumbnail(uri, android.util.Size(width, height), signal) }.getOrNull() } finally { watcher.cancel() }
        }
        kotlin.coroutines.coroutineContext.ensureActive()
        if (bitmap != null) return DrawableResult(BitmapDrawable(context.resources, bitmap), isSampled = true, dataSource = DataSource.DISK)
        // Ohne Miniatur (z. B. gerade erst gespeichert) wie gewohnt aus der Datei
        return original()
    }

    private fun original(target: TileTarget? = null): FetchResult {
        target?.begin()
        val stream = checkNotNull(context.contentResolver.openInputStream(uri)) { "stream" }
        // Mit der URI als Herkunft liest der Video-Decoder direkt aus der Datei statt das ganze Video in den Cache zu kopieren
        return SourceResult(ImageSource(stream.source().buffer(), context, target ?: coil.decode.ContentMetadata(uri)), context.contentResolver.getType(uri), DataSource.DISK)
    }

    class Factory(private val context: Context) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != ContentResolver.SCHEME_CONTENT || data.authority != MediaStore.AUTHORITY) return null
            // Bestimmte Videobilder (videoFrameMillis) liefert nur der Video-Decoder
            if (!options.parameters.isEmpty()) return null
            val video = data.pathSegments.contains("video")
            val size = thumbnailSize(options.size.width, options.size.height) ?: return null
            val sharp = !video && maxOf(size.first, size.second) > PHOTO_LIMIT
            // Nur mit Stand des Fotos (Änderungszeit und Größe): sonst bliebe nach dem Bearbeiten die alte Kachel stehen
            val stamp = options.diskCacheKey.takeIf { sharp && options.diskCachePolicy.readEnabled }
            val tile = stamp?.let { TileTarget(TileCache.of(context), data.lastPathSegment.orEmpty(), it, size.first, size.second, options.config) }
            return MediaThumbnailFetcher(context, data, size.first, size.second, sharp, tile)
        }
    }

    companion object {
        // Android hält Miniaturen bis etwa 512 × 384 px und stark komprimiert vor: für Fotokacheln zu unscharf,
        // daher Fotos ab dieser Größe verkleinert aus dem Original. Videos behalten die Miniatur, ein Videobild kostet viel mehr
        internal const val LIMIT = 640
        internal const val PHOTO_LIMIT = 200
        internal fun thumbnailSize(width: Dimension, height: Dimension): Pair<Int, Int>? {
            val w = (width as? Dimension.Pixels)?.px ?: return null
            val h = (height as? Dimension.Pixels)?.px ?: return null
            if (w <= 0 || h <= 0 || maxOf(w, h) > LIMIT) return null
            return w to h
        }
        // Nur Formate, die schnell verkleinert dekodieren und deren Drehung Coil beachtet; HEIC und RAW lesen die ganze Datei
        // in voller Größe, RAW käme sogar quer heraus
        internal fun fromOriginal(type: String?): Boolean = type == "image/jpeg" || type == "image/webp" || type == "image/png"
    }
}
