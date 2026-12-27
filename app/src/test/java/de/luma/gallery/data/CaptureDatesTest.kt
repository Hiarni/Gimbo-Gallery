package de.luma.gallery.data

import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureDatesTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val zone = ZoneId.systemDefault()
    private lateinit var provider: SafeReplacementTest.WritableProvider
    private val folder get() = File(app.filesDir, "gimbo-capture-dates")
    private fun millis(text: String, at: ZoneId = zone) = LocalDateTime.parse(text).atZone(at).toInstant().toEpochMilli()
    private fun photo(name: String = "scan.jpg", timestamp: Long = 1000) = GalleryMedia("original", Uri.parse("content://media/external/images/media/1"), name, "Camera", timestamp)

    @Before fun setup() {
        TestPlatform.resetFileProvider(app)
        provider = SafeReplacementTest.WritableProvider(); provider.attachInfo(app, ProviderInfo().apply { authority = "media"; exported = true; grantUriPermissions = true })
        ShadowContentResolver.registerProviderInternal("media", provider)
        provider.file = File.createTempFile("capture-date-", ".jpg", app.cacheDir)
        val image = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        provider.file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }
    @After fun cleanup() { provider.file.delete(); provider.created.values.forEach { it.delete() }; folder.deleteRecursively() }

    @Test fun namesOfCamerasAndMessengersAreUnderstood() {
        fun name(name: String, timestamp: Long = 1000) = CaptureDates.fromName(photo(name, timestamp), millis("2026-12-27T12:00:00"), zone)
        assertEquals(millis("2023-05-14T12:34:56"), name("IMG_20230514_123456.jpg"))
        assertEquals(millis("2023-05-14T12:34:56"), name("Screenshot_2023-05-14-12-34-56-789_com.app.png"))
        assertEquals(millis("2023-05-14T12:34:56"), name("WhatsApp Image 2023-05-14 at 12.34.56.jpeg"))
        assertEquals(millis("2023-05-14T12:34:56", ZoneOffset.UTC), name("PXL_20230514_123456789.jpg"))
        assertEquals(millis("2023-05-14T12:00:07"), name("IMG-20230514-WA0007.jpg"))
        assertEquals(1684060496000, name("FB_IMG_1684060496000.jpg"))
        // Der Tag stimmt schon: die bekannte Uhrzeit bleibt
        assertEquals(millis("2023-05-14T18:20:00"), name("IMG-20230514-WA0007.jpg", millis("2023-05-14T18:20:00")))
        for (other in listOf("DSC_0001.jpg", "20231345.jpg", "2023-02-31.jpg", "12023051499.jpg", "IMG_20990101_120000.jpg", "bild.jpg")) assertNull(other, name(other))
    }
    @Test fun theDateIsWrittenWithItsTimeZoneAndEverythingElseStays() = runBlocking {
        ExifInterface(provider.file).run { setAttribute(ExifInterface.TAG_MODEL, "Camera X"); setLatLong(48.2, 16.37); saveAttributes() }
        // Wie bei bewegten Fotos: Anhang hinter dem Bild
        val tail = ByteArray(300) { it.toByte() }; provider.file.appendBytes(tail)
        val pixels = android.graphics.BitmapFactory.decodeFile(provider.file.path).getPixel(5, 5)
        CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11"))
        val exif = ExifInterface(provider.file)
        assertEquals("2001:07:08 09:10:11", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertTrue(exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL).orEmpty().matches(Regex("[+-]\\d\\d:\\d\\d")))
        assertEquals("Camera X", exif.getAttribute(ExifInterface.TAG_MODEL)); assertEquals(48.2, exif.latLong!![0], .001)
        assertArrayEquals(tail, provider.file.readBytes().takeLast(300).toByteArray())
        assertEquals(pixels, android.graphics.BitmapFactory.decodeFile(provider.file.path).getPixel(5, 5))
        assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun aFailedWriteBringsTheOriginalBack() = runBlocking {
        val before = provider.file.readBytes(); provider.failNextWrite = true
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }
        assertArrayEquals(before, provider.file.readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun aWriteCutOffByTheEndOfTheProcessIsRepairedAtTheNextStart() = runBlocking {
        val before = provider.file.readBytes(); provider.failWrites = 2
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }
        assertEquals(1, provider.file.length()); assertEquals(1, folder.list()!!.size)
        assertFalse(CaptureDates(app).recover()); assertArrayEquals(before, provider.file.readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun withoutWriteAccessTheOriginalComesBackAsACopy() = runBlocking {
        val before = provider.file.readBytes(); provider.failWrites = 2
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }
        provider.denyWrites = true
        assertTrue(CaptureDates(app).recover()); assertArrayEquals(before, provider.created.values.single().readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun aVideoOnlyChangesItsCreationTime() = runBlocking {
        fun box(type: String, body: ByteArray) = ByteBuffer.allocate(8 + body.size).putInt(8 + body.size).put(type.toByteArray()).put(body).array()
        for (long in listOf(false, true)) {
            val header = ByteArray(if (long) 112 else 100) { 7 }.also { it[0] = if (long) 1 else 0 }
            val bytes = box("ftyp", ByteArray(8)) + box("mdat", ByteArray(500) { 3 }) + box("moov", box("free", ByteArray(5)) + box("mvhd", header) + box("trak", ByteArray(9)))
            provider.file.writeBytes(bytes); val time = millis("2015-03-04T05:06:07")
            CaptureDates(app).set(GalleryMedia("v", Uri.parse("content://media/external/video/media/1"), "clip.mp4", "Camera", 1000, isVideo = true), time)
            val after = provider.file.readBytes(); val at = 16 + 508 + 8 + 13 + 8 + 4
            val value = ByteBuffer.wrap(after, at, 8).let { if (long) it.getLong() else it.getInt().toLong() and 0xffffffffL }
            assertEquals(time / 1000 + CaptureDates.EPOCH_1904, value)
            val changed = bytes.indices.filter { bytes[it] != after[it] }
            assertEquals(bytes.size, after.size); assertTrue("$changed", changed.all { it in at until at + if (long) 8 else 4 })
        }
        provider.file.writeBytes(ByteArray(200))
        assertThrows(IllegalArgumentException::class.java) { runBlocking { CaptureDates(app).set(GalleryMedia("v", Uri.parse("content://media/external/video/media/1"), "clip.mp4", "Camera", 1000, isVideo = true), 5) } }; Unit
    }
    @Test fun oneDateForManyKeepsTheirOrder() {
        val items = listOf(photo("b.jpg", 3000).copy(id = "b"), photo("a.jpg", 2000).copy(id = "a"))
        assertEquals(mapOf("a" to 10_000L, "b" to 11_000L), CaptureDates.sameDate(items, 10_000).mapKeys { it.key.id })
        assertFalse(CaptureDates.supported(photo("a.heic"))); assertTrue(CaptureDates.supported(photo("a.JPG")))
    }
}
