package de.luma.gallery.data

import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import coil.request.ImageRequest
import coil.request.Options
import coil.request.SuccessResult
import coil.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TileCacheTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val folder get() = File(context.cacheDir, "tiles-test")
    private val media = Uri.parse("content://media/external/images/media/42")
    private fun bitmap(color: Int = Color.RED, size: Int = 300) = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { eraseColor(color); setHasAlpha(false) }
    private fun noise(alpha: Boolean) = kotlin.random.Random(1).let { random -> Bitmap.createBitmap(IntArray(90_000) { random.nextInt() or (0xFF shl 24) }, 300, 300, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true).apply { setHasAlpha(alpha) } }
    private fun tile(color: Int, stamp: String) = TileCache.of(context).file("42", stamp, 300, 300).also { TileCache.of(context).store(it, bitmap(color)) }

    @Before fun clean() { TileCache.of(context).keepOnly(emptySet()) }
    @After fun remove() { folder.deleteRecursively(); File(folder.path + ".checked").delete(); TileCache.of(context).keepOnly(emptySet()) }

    @Test fun storedTilesAreFoundAndLeaveNoPartialFiles() {
        val cache = TileCache(folder); val file = cache.file("42", "100-2000", 300, 300)
        assertNull(cache.find("42", "100-2000", 300, 300))
        cache.store(file, bitmap())
        assertEquals(300, cache.find("42", "100-2000", 300, 300)!!.width); assertEquals(listOf(file.name), folder.list()!!.toList())
        assertNull("anderer Stand", cache.find("42", "101-2000", 300, 300))
        assertNull("andere Größe", cache.find("42", "100-2000", 200, 200))
        assertNotNull("eine Spalte weiter", cache.find("42", "100-2000", 299, 299)); assertNotNull(cache.find("42", "100-2000", 301, 301))
    }

    // Leerer Akku mitten im Schreiben: leer, abgeschnitten oder Müll, in beiden Formaten
    @Test fun damagedTilesAreDroppedInsteadOfShown() {
        val cache = TileCache(folder); val file = cache.file("42", "1-1", 300, 300)
        for (alpha in listOf(false, true)) {
            // Verrauscht: ein einfarbiges Bild ist so klein, dass schon der Decoder jede halbe Datei ablehnt
            fun fresh(): ByteArray { cache.store(file, noise(alpha)); assertNotNull(cache.find("42", "1-1", 300, 300)); return file.readBytes() }
            for (damage in listOf<(ByteArray) -> ByteArray>({ ByteArray(0) }, { it.copyOf(it.size / 2) }, { ByteArray(it.size) }, { it.copyOf(it.size / 2) + ByteArray(it.size - it.size / 2) })) {
                file.writeBytes(damage(fresh()))
                assertNull(cache.find("42", "1-1", 300, 300)); assertFalse(file.exists())
            }
        }
    }

    @Test fun transparencySurvives() {
        val cache = TileCache(folder); cache.store(cache.file("42", "1-1", 300, 300), Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888))
        assertEquals(0, Color.alpha(cache.find("42", "1-1", 300, 300)!!.getPixel(150, 150)))
    }

    // Videos behalten die Miniatur von Android
    @Test fun videosGetNoTile() {
        val video = Uri.parse("content://media/external/video/media/42")
        assertFalse((MediaThumbnailFetcher.Factory(context).create(video, Options(context, size = Size(300, 300), diskCacheKey = "1-1"), coil.ImageLoader(context)) as MediaThumbnailFetcher).sharp)
    }

    @Test fun removedMediaLoseTheirTiles() {
        val cache = TileCache(folder); val kept = cache.file("4", "1-1", 300, 300); val gone = cache.file("42", "1-1", 300, 300)
        cache.store(kept, bitmap()); cache.store(gone, bitmap())
        val edited = cache.file("4", "2-1", 300, 300); cache.store(edited, bitmap())
        cache.keepOnly(setOf("4-2-1"))
        assertTrue(edited.exists()); assertFalse(gone.exists()); assertFalse("alte Fassung", kept.exists())
        cache.store(gone, bitmap()); cache.remove(setOf("4"))
        assertFalse(edited.exists()); assertTrue(gone.exists())
    }

    @Test fun libraryAndGridUseTheSameName() {
        val item = de.luma.gallery.model.GalleryMedia("x", media, "a.jpg", "", 0, dateModified = 7, size = 9)
        assertEquals(TileCache.key(item), TileCache(folder).file("42", TileCache.stamp(item), 300, 300).name.substringBeforeLast('-'))
    }

    @Test fun oldestTilesGoWhenTheLimitIsReached() {
        val single = TileCache(folder).let { it.store(it.file("0", "1-1", 300, 300), bitmap()); it.file("0", "1-1", 300, 300).length() }
        folder.deleteRecursively()
        val cache = TileCache(folder, single * 5)
        val files = (1..6).map { cache.file("$it", "1-1", 300, 300) }
        files.forEachIndexed { index, file -> if (index == 5) files[0].setLastModified(5_000_000L)
            cache.store(file, bitmap()); file.setLastModified(1_000_000L * (index + 1).coerceAtMost(4) + index) }
        assertFalse(files[1].exists()); assertFalse(files[2].exists())
        assertTrue("zuletzt benutzt", files[0].exists()); assertTrue(files[5].exists())
        assertTrue(folder.listFiles()!!.sumOf { it.length() } <= single * 4)
    }

    @Test fun usedTilesCountAsRecent() {
        val cache = TileCache(folder); val file = cache.file("42", "1-1", 300, 300); cache.store(file, bitmap())
        val now = System.currentTimeMillis(); file.setLastModified(now - 3 * 86_400_000L)
        assertNotNull(cache.find("42", "1-1", 300, 300, now = now)); assertTrue(now - file.lastModified() < 2_000)
    }

    @Test fun tilesNeedTheStateOfThePhoto() = runBlocking {
        val loader = coil.ImageLoader(context); tile(Color.RED, "100-2000")
        fun fetcher(key: String?, size: Int = 300) = MediaThumbnailFetcher.Factory(context).create(media, Options(context, size = Size(size, size), diskCacheKey = key), loader)!!
        assertTrue(fetcher("100-2000").fetch() is coil.fetch.DrawableResult)
        Provider().install()
        val miss = fetcher("101-2000").fetch() as coil.fetch.SourceResult
        assertEquals("101-2000", (miss.source.metadata as TileTarget).stamp); miss.source.close()
        val plain = fetcher(null).fetch() as coil.fetch.SourceResult
        assertFalse(plain.source.metadata is TileTarget); plain.source.close()
    }

    private fun loader() = coil.ImageLoader.Builder(context).components { add(MediaThumbnailFetcher.Factory(context)); add(TileDecoder.Factory()) }.diskCache(null).build()
    private fun bitmap(result: SuccessResult) = (result.drawable as android.graphics.drawable.BitmapDrawable).bitmap
    private suspend fun load(loader: coil.ImageLoader, stamp: String, memoryKey: String? = null): SuccessResult = coroutineScope {
        // Zuschnitt und Genauigkeit wie AsyncImage in der App
        val request = ImageRequest.Builder(context).data(media).size(300).scale(coil.size.Scale.FILL).precision(coil.size.Precision.INEXACT).allowHardware(false).diskCacheKey(stamp).memoryCacheKey(memoryKey).build()
        val job = async(Dispatchers.IO) { loader.execute(request) }
        // Coil liefert über den Haupt-Thread aus, den dieser Test belegt
        withTimeout(15_000) { while (!job.isCompleted) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); delay(10) } }
        job.await() as SuccessResult
    }

    // Zweites Anzeigen ohne Original, nach dem Bearbeiten wieder daraus
    @Test fun theOriginalIsReadOncePerState() = runBlocking {
        val provider = Provider().install()
        // Neuer Lader = leerer Arbeitsspeicher, wie nach einem Neustart
        suspend fun load(stamp: String): Bitmap { val loader = loader(); return try { bitmap(load(loader, stamp)) } finally { loader.shutdown() } }
        val first = load("100-2000"); assertEquals(1, provider.opened)
        val second = load("100-2000"); assertEquals("aus der Ablage", 1, provider.opened)
        assertEquals(first.width, second.width); assertEquals(first.height, second.height)
        assertTrue(Color.blue(second.getPixel(150, 150)) > 240 && Color.red(second.getPixel(150, 150)) < 15)
        load("200-2100"); assertEquals("bearbeitet", 2, provider.opened)
        TileCache.of(context).file("42", "200-2100", 300, 300).writeBytes(ByteArray(50))
        load("200-2100"); assertEquals("defekte Kachel", 3, provider.opened)
        load("200-2100"); assertEquals("wieder abgelegt", 3, provider.opened)
    }

    // Bilder, die ihre Kachel nicht füllen, müssen beim Zurückscrollen trotzdem aus dem Arbeitsspeicher kommen
    @Test fun smallPhotosStayInMemory() = runBlocking {
        Provider(100).install()
        loader().let { load(it, "1-1"); it.shutdown() }
        val restarted = loader()
        assertEquals(coil.decode.DataSource.DISK, load(restarted, "1-1", "key").dataSource)
        assertEquals(coil.decode.DataSource.MEMORY_CACHE, load(restarted, "1-1", "key").dataSource); restarted.shutdown()
    }

    // Hochkant aufgenommen: Coil dreht das Bild in eine neue Bitmap mit Alphakanal
    @Test fun rotatedPhotosAreStoredAsJpeg() = runBlocking {
        Provider(1200, orientation = 6).install()
        loader().let { load(it, "1-1"); it.shutdown() }
        assertEquals(0xFF.toByte(), TileCache.of(context).file("42", "1-1", 300, 300).readBytes()[0])
    }

    // MediaStore nennt den Typ nach der Dateiendung: ein PNG namens .jpg behält seine durchsichtigen Flächen
    @Test fun aPngNamedJpgStaysTransparent() = runBlocking {
        Provider(1200, png = true).install()
        repeat(2) { loader().let { loader -> assertEquals(0, Color.alpha(bitmap(load(loader, "1-1")).getPixel(150, 150))); loader.shutdown() } }
    }

    // Gelöscht oder überschrieben, während das Original noch gelesen wird: die Kachel käme sonst nach dem Aufräumen wieder dazu
    @Test fun aPhotoThatVanishesWhileLoadingLeavesNoTile() = runBlocking {
        val provider = Provider().install(); val cache = TileCache.of(context); val file = cache.file("42", "1-1", 300, 300)
        for ((change, stays) in listOf<Pair<() -> Unit, Boolean>>({ cache.remove(setOf("42")) } to false, { cache.keepOnly(setOf("42-2-1")) } to false, { cache.keepOnly(setOf("42-1-1")); cache.remove(setOf("4")) } to true)) {
            provider.onOpen = change
            loader().let { load(it, "1-1"); it.shutdown() }
            assertEquals(stays, file.exists())
        }
        // Zurückgeholt: beim nächsten Anzeigen wird wieder abgelegt
        cache.remove(setOf("42")); provider.onOpen = {}
        loader().let { load(it, "1-1"); it.shutdown() }; assertTrue(file.exists())
    }

    // Galerie geschlossen, Foto in einer Dateiverwaltung gelöscht: der tägliche Auftrag räumt auf
    @Test @Config(sdk = [29, 35]) fun theDailyRunRemovesTilesOfPhotosDeletedElsewhere() = runBlocking {
        val library = TrashRepositoryTest.TestMediaProvider().apply { attachInfo(this@TileCacheTest.context, ProviderInfo().apply { authority = "media" }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", library)
        library.rows += TrashRepositoryTest.Row(1, trashed = false); library.rows += TrashRepositoryTest.Row(2)
        val cache = TileCache.of(context); val (kept, trashed, gone) = listOf("1", "2", "3").map { id -> cache.file(id, "1-1", 300, 300).also { cache.store(it, bitmap()) } }
        suspend fun run() = androidx.work.testing.TestListenableWorkerBuilder<TrashReminderWorker>(context).build().doWork()
        library.nullCursor = true; run(); assertTrue("ohne Antwort bleibt alles", kept.exists() && trashed.exists() && gone.exists())
        library.nullCursor = false; library.failQueries = true; run(); assertTrue(gone.exists())
        library.failQueries = false; assertEquals(androidx.work.ListenableWorker.Result.success(), run())
        assertTrue(kept.exists()); assertFalse("im Papierkorb", trashed.exists()); assertFalse("gelöscht", gone.exists())
    }

    // Eine App dreht das Foto in der Datei und stellt die Änderungszeit zurück: nur die Statuszeit der Datei zeigt es
    @Test fun theDailyRunRemovesTilesOfFilesTouchedSinceTheLastRun() {
        val columns = arrayOf("_id", "_data")
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", object : Provider() {
            override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor =
                android.database.MatrixCursor(columns).apply { addRow(arrayOf("1", "/a.jpg")); addRow(arrayOf("2", "/b.jpg")); addRow(arrayOf("3", null)) }
        })
        val cache = TileCache(folder); val tiles = listOf("1", "2", "3").map { id -> cache.file(id, "1-1", 300, 300).also { cache.store(it, bitmap()) } }
        val before = System.currentTimeMillis() - 60_000
        // Erster Lauf: ohne Vergleichszeit wird nichts verworfen
        cache.removeVanished(context) { Long.MAX_VALUE / 2 }; assertTrue(tiles.all { it.exists() })
        cache.removeVanished(context) { if (it == "/a.jpg") System.currentTimeMillis() else before }
        assertEquals(listOf(false, true, true), tiles.map { it.exists() })
        cache.removeVanished(context) { before }; assertTrue(tiles[1].exists())
    }

    // „Cache leeren“ bei laufender App: der Zähler darf neue Kacheln nicht gleich wieder entfernen
    @Test fun aFolderClearedFromOutsideFillsUpAgain() {
        val single = TileCache(folder).let { it.store(it.file("0", "1-1", 300, 300), bitmap()); it.file("0", "1-1", 300, 300).length() }
        folder.deleteRecursively()
        val cache = TileCache(folder, single * 5)
        (1..5).forEach { cache.store(cache.file("$it", "1-1", 300, 300), bitmap()) }
        folder.deleteRecursively()
        (6..8).forEach { cache.store(cache.file("$it", "1-1", 300, 300), bitmap()) }
        assertEquals(3, folder.list()!!.size)
    }

    private open inner class Provider(private val edge: Int = 1200, private val orientation: Int = 1, private val png: Boolean = false) : android.content.ContentProvider() {
        var opened = 0
        var onOpen: () -> Unit = {}
        private val source by lazy { File(context!!.cacheDir, "original.jpg").apply { outputStream().use { if (png) Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) else bitmap(Color.BLUE, edge).compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (orientation != 1) androidx.exifinterface.media.ExifInterface(this).run { setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, "$orientation"); saveAttributes() } } }
        fun install() = apply { attachInfo(this@TileCacheTest.context, ProviderInfo().apply { authority = "media" }); org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", this) }
        override fun onCreate() = true
        override fun getType(uri: Uri) = "image/jpeg"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor { opened++; onOpen(); return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY) }
        override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): android.database.Cursor? = null
        override fun insert(u: Uri, v: android.content.ContentValues?) = null
        override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(u: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    }
}
