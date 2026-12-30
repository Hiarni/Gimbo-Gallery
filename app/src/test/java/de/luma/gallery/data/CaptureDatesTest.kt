package de.luma.gallery.data

import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.R
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
        assertEquals(millis("2023-05-14T22:34:56"), name("WhatsApp Image 2023-05-14 at 10.34.56 PM.jpeg"))
        assertEquals(millis("2023-05-14T00:05:00"), name("WhatsApp Image 2023-05-14 at 12.05.00 AM.jpeg"))
        assertEquals(millis("2023-05-14T15:04:56"), name("Screenshot 2023-05-14 at 3.04.56\u202FPM.png"))
        assertEquals(millis("2023-05-14T03:04:56"), name("Bildschirmfoto 2023-05-14 um 3.04.56.png"))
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
        assertEquals(CaptureDates.Recovery(), CaptureDates(app).recover()); assertArrayEquals(before, provider.file.readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    // Standort-Zugriff inzwischen entzogen: das gesicherte Original wartet, und die Meldung nennt den Grund
    @Test fun withoutLocationAccessTheOriginalWaitsWithAReason() = runBlocking {
        val before = provider.file.readBytes(); provider.failWrites = 2
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }
        provider.sealed = true
        assertEquals(CaptureDates.Recovery(R.string.capture_date_original_sealed, open = true), CaptureDates(app).recover())
        provider.sealed = false; assertEquals(CaptureDates.Recovery(), CaptureDates(app).recover()); assertArrayEquals(before, provider.file.readBytes())
    }
    @Test fun withoutWriteAccessTheOriginalComesBackAsACopy() = runBlocking {
        val before = provider.file.readBytes(); provider.failWrites = 2
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }
        provider.denyWrites = true
        assertEquals(R.string.overwrite_restored_without_access, CaptureDates(app).recover().message); assertArrayEquals(before, provider.created.values.single().readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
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
        // Gleich alte Dateien stehen danach in beiden Richtungen wie vorher
        val equal = listOf("3", "1", "2").map { photo("$it.jpg", 5000).copy(id = it) }
        for (newestFirst in listOf(true, false)) {
            fun shown(list: List<GalleryMedia>) = de.luma.gallery.model.sortMedia(list, de.luma.gallery.model.MediaSort.DATE, newestFirst, java.util.Locale.GERMANY).map { it.id }
            assertEquals(shown(equal), shown(CaptureDates.sameDate(equal, 10_000, newestFirst).map { (item, time) -> item.copy(timestamp = time) }))
        }
        // Kurz vor Mitternacht bleiben alle auf dem gewählten Tag
        val late = CaptureDates.sameDate(List(100) { photo("$it.jpg", it.toLong()).copy(id = "$it") }, millis("2010-05-14T23:59:00"))
        assertEquals(setOf(java.time.LocalDate.of(2010, 5, 14)), late.values.map { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }.toSet())
        assertEquals(100, late.values.toSet().size)
    }

    /** EXIF-Block mit Kameraname, Windows-Kommentar und Herstellerdaten; dates: mit vorhandenem Datum. */
    private fun tiff(order: java.nio.ByteOrder, dates: Boolean): ByteArray = ByteBuffer.allocate(400).order(order).apply {
        fun entry(tag: Int, type: Int, count: Int, value: Int) { putShort(tag.toShort()); putShort(type.toShort()); putInt(count); putInt(value) }
        put((if (order == java.nio.ByteOrder.LITTLE_ENDIAN) "II" else "MM").toByteArray()); putShort(42); putInt(8)
        putShort(3); entry(0x0110, 2, 9, 200); entry(0x8769, 4, 1, 60); entry(0x9c9c, 1, 10, 220); putInt(0)
        position(60); putShort(if (dates) 4 else 1); if (dates) { entry(0x9003, 2, 20, 240); entry(0x9011, 2, 7, 270) }; entry(0x927c, 7, 50, 300); if (dates) entry(0x9291, 2, 3, 0x37370000); putInt(0)
        position(200); put("Camera X\u0000".toByteArray()); position(220); put("H\u0000a\u0000l\u0000l\u0000o\u0000".toByteArray())
        position(240); put("1999:01:02 03:04:05\u0000".toByteArray()); position(270); put("+01:00\u0000".toByteArray()); position(300); repeat(50) { put((it + 100).toByte()) }
    }.array()
    private fun jpeg(tiff: ByteArray): ByteArray { val plain = provider.file.readBytes()
        return plain.copyOf(2) + ByteBuffer.allocate(10).putShort(0xffe1.toShort()).putShort((tiff.size + 8).toShort()).put("Exif\u0000\u0000".toByteArray()).array() + tiff + plain.drop(2) }
    @Test fun fieldsUnknownToAndroidStayInPlace() = runBlocking {
        val plain = provider.file.readBytes()
        for (order in listOf(java.nio.ByteOrder.LITTLE_ENDIAN, java.nio.ByteOrder.BIG_ENDIAN)) for (dates in listOf(true, false)) {
            provider.file.writeBytes(plain); val block = tiff(order, dates); provider.file.writeBytes(jpeg(block))
            CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11"))
            val exif = ExifInterface(provider.file); val after = provider.file.readBytes()
            assertEquals("2001:07:08 09:10:11", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)); assertEquals("Camera X", exif.getAttribute(ExifInterface.TAG_MODEL))
            assertNotNull(exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
            // Kommentar und Herstellerdaten an derselben Stelle, dahinter das unveränderte Bild
            assertArrayEquals(block.copyOfRange(200, 240), after.copyOfRange(212, 252)); assertArrayEquals(block.copyOfRange(300, 350), after.copyOfRange(312, 362))
            assertArrayEquals(plain.copyOfRange(2, plain.size), after.takeLast(plain.size - 2).toByteArray())
            if (dates) assertEquals(plain.size + 10 + 400, after.size)
            // Noch einmal: jetzt sind alle Felder da, die Datei wächst nicht mehr
            CaptureDates(app).set(photo(), millis("2002-07-08T09:10:11")); assertEquals(after.size.toLong(), provider.file.length())
        }
        // Verweise ins Leere: nichts anfassen
        val broken = jpeg(tiff(java.nio.ByteOrder.BIG_ENDIAN, true).also { ByteBuffer.wrap(it).putInt(4, 9999) }); provider.file.writeBytes(broken)
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }
        assertArrayEquals(broken, provider.file.readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun pngAndWebpKeepTheirOtherDetails() = runBlocking {
        val image = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        for ((format, name) in listOf(Bitmap.CompressFormat.PNG to "a.png", @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP to "a.webp")) {
            provider.file.outputStream().use { image.compress(format, 90, it) }
            // Zuerst ohne, dann mit vorhandenem Block
            for (year in listOf(2001, 2002)) {
                CaptureDates(app).set(photo(name), millis("$year-07-08T09:10:11"))
                val bytes = ByteBuffer.wrap(provider.file.readBytes())
                if (name == "a.webp") assertEquals(bytes.capacity() - 8, bytes.order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(4))
                else { var at = 8; while (at < bytes.capacity()) { val size = bytes.getInt(at)
                    assertEquals(java.util.zip.CRC32().apply { update(bytes.array(), at + 4, size + 4) }.value.toInt(), bytes.getInt(at + 8 + size)); at += size + 12 } }
                assertEquals("$name $year", "$year:07:08 09:10:11", ExifInterface(provider.file).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
                if (year == 2001) ExifInterface(provider.file).run { setAttribute(ExifInterface.TAG_MODEL, "Camera X"); setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, null); saveAttributes() }
            }
            assertEquals("Camera X", ExifInterface(provider.file).getAttribute(ExifInterface.TAG_MODEL))
            assertTrue(Color.blue(android.graphics.BitmapFactory.decodeFile(provider.file.path).getPixel(5, 5)) > 240)
        }
        // Android 10 liest das Datum dort nicht: die Galerie merkt es sich, auch wenn es nach dem Hinzufügen liegt
        assertEquals(9000L, MovedDates.of(mapOf("x" to (9000L to "a.png")), "x", "a.png", 1000))
        assertEquals("a.webp", MovedDates(app).all()["original"]?.second)
    }
    @Test fun aBlockWithoutCameraDetailsKeepsItsPreview() {
        for (order in listOf(java.nio.ByteOrder.LITTLE_ENDIAN, java.nio.ByteOrder.BIG_ENDIAN)) {
            fun ByteBuffer.entry(tag: Int, type: Int, count: Int, value: Int) { putShort(tag.toShort()); putShort(type.toShort()); putInt(count); putInt(value) }
            val block = ByteBuffer.allocate(121).order(order).apply {
                put((if (order == java.nio.ByteOrder.LITTLE_ENDIAN) "II" else "MM").toByteArray()); putShort(42); putInt(8)
                putShort(1); entry(0x0110, 2, 9, 60); putInt(26); putShort(2); entry(0x0201, 4, 1, 80); entry(0x0202, 4, 1, 41); putInt(0)
                position(60); put("Camera X\u0000".toByteArray()); position(80); repeat(41) { put((it + 50).toByte()) }
            }.array()
            val after = ExifDate.stamp(block, "2001:07:08 09:10:11", "+02:00"); val data = ByteBuffer.wrap(after).order(order)
            assertArrayEquals(block.copyOfRange(8, 121), after.copyOfRange(8, 121))
            val main = data.getInt(4); val count = data.getShort(main).toInt()
            assertEquals(2, count); assertEquals(26, data.getInt(main + 2 + count * 12)); assertEquals(0, main % 2)
            // XMP davor und Mehrbild-Verzeichnis dahinter bleiben, wie sie sind
            val plain = provider.file.readBytes(); val xmp = byteArrayOf(-1, 0xe1.toByte(), 0, 12) + "http://xmp".toByteArray(); val mpf = byteArrayOf(-1, 0xe2.toByte(), 0, 8) + "MPF\u0000ab".toByteArray()
            val exif = jpeg(block); val at = 2 + 10 + block.size
            provider.file.writeBytes(exif.copyOf(2) + xmp + exif.copyOfRange(2, at) + mpf + exif.copyOfRange(at, exif.size)); val source = provider.file.readBytes()
            runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) }
            val result = provider.file.readBytes(); val tail = source.size - (2 + xmp.size + 10 + block.size)
            assertArrayEquals(source.copyOf(2 + xmp.size), result.copyOf(2 + xmp.size)); assertArrayEquals(source.takeLast(tail).toByteArray(), result.takeLast(tail).toByteArray())
            assertEquals("Camera X", ExifInterface(provider.file).getAttribute(ExifInterface.TAG_MODEL)); assertArrayEquals(block.copyOfRange(80, 121), ExifInterface(provider.file).thumbnailBytes)
            provider.file.writeBytes(plain)
        }
    }
    @Test fun aStillFrameBecomesAPhotoWithTheTimeOfThatMoment() = runBlocking {
        val uri = Uri.parse("content://media/external/video/media/7"); val frame = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        org.robolectric.shadows.ShadowMediaMetadataRetriever.addFrame(app, uri, 2_500_000, frame)
        GalleryRepository(app).saveFrame(GalleryMedia("v", uri, "clip.mp4", "Camera", millis("2020-01-02T03:04:05"), isVideo = true), 2_500)
        val saved = provider.created.values.single(); assertTrue(provider.inserted.single().getAsString("_display_name").startsWith("clip_2s_"))
        assertEquals("2020:01:02 03:04:07", ExifInterface(saved).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals(64, android.graphics.BitmapFactory.decodeFile(saved.path).width)
        assertTrue(app.cacheDir.list().orEmpty().none { it.startsWith("luma_tile_") })
    }
    private fun interrupt(): ByteArray { val before = provider.file.readBytes(); provider.failWrites = 2
        assertThrows(java.io.IOException::class.java) { runBlocking { CaptureDates(app).set(photo(), millis("2001-07-08T09:10:11")) } }; return before }
    @Test fun aFileDeletedMeanwhileComesBackAsACopy() = runBlocking {
        val before = interrupt(); provider.deleted = true
        // Karte ausgeworfen: warten
        assertTrue(CaptureDates(app) { setOf("1234-abcd") }.recover().open); assertEquals(1, folder.list()!!.size); assertTrue(provider.created.isEmpty())
        assertEquals(CaptureDates.Recovery(R.string.overwrite_restored_as_copy), CaptureDates(app) { setOf("external_primary") }.recover())
        assertArrayEquals(before, provider.created.values.single().readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun aLaterEditIsNeverOverwritten() = runBlocking {
        val before = interrupt()
        provider.file.outputStream().use { Bitmap.createBitmap(30, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
        val edit = provider.file.readBytes()
        assertEquals(CaptureDates.Recovery(R.string.capture_date_original_copied), CaptureDates(app).recover())
        assertArrayEquals(edit, provider.file.readBytes()); assertArrayEquals(before, provider.created.values.single().readBytes()); assertTrue(folder.list().orEmpty().isEmpty())
    }
    @Test fun aCutOffFileIsRecognizedByItsBeginning() = runBlocking {
        val before = interrupt(); provider.file.writeBytes(before.copyOf(before.size - 40))
        assertEquals(CaptureDates.Recovery(), CaptureDates(app).recover()); assertArrayEquals(before, provider.file.readBytes())
    }
    @Test fun theSavedOriginalStaysUntilItIsBack() = runBlocking {
        interrupt(); val dir = folder.listFiles()!!.single(); val journal = File(dir, "journal.json"); val text = journal.readText()
        // Lesefehler einer vorhandenen Datei ist kein Löschen
        provider.onRead = { throw java.io.FileNotFoundException("Dead object") }
        assertTrue(CaptureDates(app).recover().open); assertTrue(File(dir, "original").exists()); provider.onRead = null
        journal.writeText("{"); assertTrue(CaptureDates(app).recover().open); assertTrue(File(dir, "original").exists())
        // Halb aufgeräumter Rest
        journal.writeText(text); File(dir, "original").delete(); assertFalse(CaptureDates(app).recover().open); assertTrue(folder.list().orEmpty().isEmpty())
    }

    /** Zwei Stapel nacheinander: der zweite wird angehängt; was sich nicht zurückschreiben ließ, kommt ohne Neustart zurück. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun theGalleryQueuesFurtherFilesAndRepairsWithoutARestart() = runBlocking {
        kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.test.UnconfinedTestDispatcher())
        val database = androidx.room.Room.inMemoryDatabaseBuilder(app, ProjectDatabase::class.java).build(); val store = androidx.lifecycle.ViewModelStore()
        fun create() = androidx.lifecycle.ViewModelProvider(store, object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST") override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = de.luma.gallery.GalleryViewModel(app, ProjectRepository(database)) as T
        })[de.luma.gallery.GalleryViewModel::class.java]
        var vm = create()
        suspend fun finished() = kotlinx.coroutines.withTimeout(10_000) { while (vm.dateTask.value != null || folder.list().orEmpty().isNotEmpty() || File(app.filesDir, "gimbo-capture-dates-open").exists()) kotlinx.coroutines.delay(10) }
        try {
            val gate = java.util.concurrent.CountDownLatch(1); provider.onRead = { gate.await(5, java.util.concurrent.TimeUnit.SECONDS) }
            vm.setCaptureDates(mapOf(photo() to millis("2001-07-08T09:10:11"))); vm.setCaptureDates(mapOf(photo() to millis("2002-07-08T09:10:11")))
            assertEquals(2, vm.dateTask.value!!.total); gate.countDown(); provider.onRead = null; finished()
            assertEquals("2002:07:08 09:10:11", ExifInterface(provider.file).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            val before = provider.file.readBytes(); provider.failWrites = 2
            vm.setCaptureDates(mapOf(photo() to millis("2003-07-08T09:10:11"))); finished()
            assertEquals(0, provider.failWrites); assertArrayEquals(before, provider.file.readBytes())
            // Android 10 fragt je Datei: abgelehnt zählt nur diese als nicht geändert
            val ask = android.app.PendingIntent.getActivity(app, 0, android.content.Intent(), android.app.PendingIntent.FLAG_IMMUTABLE)
            var allowed = false
            provider.onProbe = { if (!allowed) throw android.app.RecoverableSecurityException(SecurityException(), "?", android.app.RemoteAction(android.graphics.drawable.Icon.createWithBitmap(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)), "?", "?", ask)) }
            suspend fun asked() = kotlinx.coroutines.withTimeout(10_000) { while (vm.dateTask.value?.sender == null) kotlinx.coroutines.delay(10) }
            vm.setCaptureDates(linkedMapOf(photo("a.jpg") to millis("2004-07-08T09:10:11"), photo("b.jpg") to millis("2005-07-08T09:10:11")))
            asked(); vm.captureDateAsked(); assertNull(vm.dateTask.value!!.sender); vm.continueCaptureDates(false)
            asked(); assertEquals(1 to 1, vm.dateTask.value!!.run { done to failed }); allowed = true; vm.captureDateAsked(); vm.continueCaptureDates(true); finished(); provider.onProbe = null
            assertEquals("2005:07:08 09:10:11", ExifInterface(provider.file).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            // Mitten im Stapel beendet: die nächste Galerie sagt es
            File(app.filesDir, "gimbo-capture-dates-open").createNewFile(); TestPlatform.clearViewModels(store, vm); vm = create()
            kotlinx.coroutines.withTimeout(10_000) { while (vm.interruptedNotice.value == null) kotlinx.coroutines.delay(10) }
            assertEquals(app.getString(R.string.capture_date_interrupted), vm.interruptedNotice.value)
            // Original noch nicht zurück: auch das sagt der Start
            interrupt(); provider.onRead = { throw java.io.FileNotFoundException("Card removed") }; TestPlatform.clearViewModels(store, vm); vm = create()
            kotlinx.coroutines.withTimeout(10_000) { while (vm.interruptedNotice.value == null) kotlinx.coroutines.delay(10) }
            assertEquals(app.getString(R.string.capture_date_original_waiting), vm.interruptedNotice.value)
        } finally { TestPlatform.clearViewModels(store, vm); database.close(); kotlinx.coroutines.Dispatchers.resetMain() }
    }
}
