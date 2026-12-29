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
    private fun tile(color: Int, stamp: String) = TileCache.of(context).file("42", stamp, 300, 300).also { TileCache.of(context).store(it, bitmap(color)) }

    @Before fun clean() { TileCache.of(context).keepOnly(emptySet()) }
    @After fun remove() { folder.deleteRecursively(); TileCache.of(context).keepOnly(emptySet()) }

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
            fun fresh(): ByteArray { cache.store(file, bitmap().apply { setHasAlpha(alpha) }); assertNotNull(cache.find("42", "1-1", 300, 300)); return file.readBytes() }
            for (damage in listOf<(ByteArray) -> ByteArray>({ ByteArray(0) }, { it.copyOf(it.size / 2) }, { ByteArray(it.size) }, { it.copyOf(it.size / 2) + ByteArray(it.size - it.size / 2) })) {
                file.writeBytes(damage(fresh()))
                assertNull(cache.find("42", "1-1", 300, 300)); assertFalse(file.exists())
            }
        }
    }

    @Test fun removedMediaLoseTheirTiles() {
        val cache = TileCache(folder); val kept = cache.file("4", "1-1", 300, 300); val gone = cache.file("42", "1-1", 300, 300)
        cache.store(kept, bitmap()); cache.store(gone, bitmap())
        cache.keepOnly(setOf("4"))
        assertTrue(kept.exists()); assertFalse(gone.exists())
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

    // Zweites Anzeigen ohne Original, nach dem Bearbeiten wieder daraus
    @Test fun theOriginalIsReadOncePerState() = runBlocking {
        val provider = Provider().install()
        suspend fun load(stamp: String): Bitmap {
            // Neuer Lader = leerer Arbeitsspeicher, wie nach einem Neustart
            val loader = coil.ImageLoader.Builder(context).components { add(MediaThumbnailFetcher.Factory(context)); add(TileDecoder.Factory()) }.diskCache(null).build()
            val request = ImageRequest.Builder(context).data(media).size(300).allowHardware(false).diskCacheKey(stamp).build()
            val job = async(Dispatchers.IO) { loader.execute(request) }
            // Coil liefert über den Haupt-Thread aus, den dieser Test belegt
            withTimeout(15_000) { while (!job.isCompleted) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); delay(10) } }
            val result = job.await(); loader.shutdown()
            return ((result as SuccessResult).drawable as android.graphics.drawable.BitmapDrawable).bitmap
        }
        val first = load("100-2000"); assertEquals(1, provider.opened)
        val second = load("100-2000"); assertEquals("aus der Ablage", 1, provider.opened)
        assertEquals(first.width, second.width); assertEquals(first.height, second.height)
        assertTrue(Color.blue(second.getPixel(150, 150)) > 240 && Color.red(second.getPixel(150, 150)) < 15)
        load("200-2100"); assertEquals("bearbeitet", 2, provider.opened)
        TileCache.of(context).file("42", "200-2100", 300, 300).writeBytes(ByteArray(50))
        load("200-2100"); assertEquals("defekte Kachel", 3, provider.opened)
        load("200-2100"); assertEquals("wieder abgelegt", 3, provider.opened)
    }

    private inner class Provider : android.content.ContentProvider() {
        var opened = 0
        private val source by lazy { File(context!!.cacheDir, "original.jpg").apply { outputStream().use { bitmap(Color.BLUE, 1200).compress(Bitmap.CompressFormat.JPEG, 90, it) } } }
        fun install() = apply { attachInfo(this@TileCacheTest.context, ProviderInfo().apply { authority = "media" }); org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media", this) }
        override fun onCreate() = true
        override fun getType(uri: Uri) = "image/jpeg"
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor { opened++; return ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY) }
        override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
        override fun insert(u: Uri, v: android.content.ContentValues?) = null
        override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
        override fun update(u: Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
    }
}
