package de.luma.gallery.data

import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [29])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class SharePrivacyTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun copiesForSharingAreRemovedAfterADay() {
        val context = org.robolectric.RuntimeEnvironment.getApplication(); val shared = java.io.File(context.cacheDir, "share").apply { mkdirs() }
        val old = java.io.File(shared, "old.jpg").apply { writeText("x"); setLastModified(System.currentTimeMillis() - 25 * 3_600_000L) }
        val recent = java.io.File(shared, "recent.jpg").apply { writeText("x"); setLastModified(System.currentTimeMillis() - 3_600_000L) }
        try { SharePrivacy.cleanup(context); assertFalse(old.exists()); assertTrue(recent.exists()) } finally { recent.delete() }
    }

    @Test fun stripRemovesLocationButKeepsOtherData() {
        val file = folder.newFile("photo.jpg")
        file.writeBytes(tinyJpeg())
        ExifInterface(file).apply { setLatLong(48.2, 16.37); setAttribute(ExifInterface.TAG_MAKE, "Gimbo"); saveAttributes() }
        assertNotNull(ExifInterface(file).latLong)
        SharePrivacy.strip(file)
        val exif = ExifInterface(file)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertEquals("Gimbo", exif.getAttribute(ExifInterface.TAG_MAKE))
    }

    // Kleinstes gültiges JPEG (1x1), java.awt fehlt im Android-Testpfad
    private fun tinyJpeg() = java.util.Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=")

    // Bearbeitete Fotos tragen den Standort im XMP manchmal doppelt: im EXIF-Block und als eigenen APP1-Block; beide müssen weg
    @Test fun stripRemovesLocationFromBothXmpCopiesOfAJpeg() {
        val file = folder.newFile("edited.jpg")
        file.writeBytes(tinyJpeg())
        val xmp = { where: String -> "<x:xmpmeta xmlns:x='adobe:ns:meta/'><rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#'><rdf:Description xmlns:exif='http://ns.adobe.com/exif/1.0/' exif:GPSLatitude='48,12.0N' exif:Note='$where'/></rdf:RDF></x:xmpmeta>" }
        ExifInterface(file).apply { setAttribute(ExifInterface.TAG_XMP, xmp("exif")); saveAttributes() }
        val header = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray() + xmp("app1").toByteArray()
        val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), ((header.size + 2) shr 8).toByte(), (header.size + 2).toByte()) + header
        val bytes = file.readBytes(); file.writeBytes(bytes.copyOfRange(0, 2) + segment + bytes.copyOfRange(2, bytes.size))
        assertEquals(2, Regex("GPSLatitude").findAll(String(file.readBytes(), Charsets.ISO_8859_1)).count())
        SharePrivacy.strip(file)
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("GPSLatitude"))
    }

    // WebP trägt XMP in einem eigenen Block, den ExifInterface nicht kennt
    @Test fun stripRemovesTheXmpChunkOfAWebpAndKeepsPictureAndOtherChunks() {
        fun chunk(type: String, data: ByteArray) = type.toByteArray() + java.nio.ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(data.size).array() + data + ByteArray(data.size % 2)
        fun riff(vararg chunks: ByteArray) = chunks.fold("WEBP".toByteArray()) { a, b -> a + b }.let { chunk("RIFF", it) }
        val picture = java.util.Base64.getDecoder().decode("LwAAAAAH0P/+94iI/gcA")
        val xmp = "<x:xmpmeta xmlns:x='adobe:ns:meta/'><rdf:Description exif:GPSLatitude='48,12.0N'/></x:xmpmeta>".toByteArray()
        fun head(flags: Int) = ByteArray(10).also { it[0] = flags.toByte() }
        for (last in listOf(true, false)) {
            val rest = chunk("NOTE", "keep".toByteArray())
            val chunks = listOf(chunk("VP8X", head(4)), chunk("VP8L", picture)) + if (last) listOf(rest, chunk("XMP ", xmp)) else listOf(chunk("XMP ", xmp), rest)
            val file = folder.newFile("map-$last.webp").apply { writeBytes(riff(*chunks.toTypedArray())) }
            SharePrivacy.strip(file)
            val bytes = file.readBytes(); val text = String(bytes, Charsets.ISO_8859_1)
            assertFalse(text.contains("GPSLatitude")); assertFalse(text.contains("XMP "))
            assertTrue(text.contains("keep")); assertEquals(bytes.size - 8, java.nio.ByteBuffer.wrap(bytes, 4, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).int)
            assertEquals(0, bytes[text.indexOf("VP8X") + 8].toInt() and 4)
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.path, bounds)
            assertEquals(1 to 1, bounds.outWidth to bounds.outHeight)
        }
    }

    // Am PC umgewandelte PNGs tragen EXIF-Werte oft als Textblöcke; ExifInterface übernimmt sie unverändert
    @Test fun stripRemovesTextChunksOfAPngAndKeepsThePicture() {
        fun chunk(type: String, data: ByteArray): ByteArray {
            val body = type.toByteArray() + data; val crc = java.util.zip.CRC32().apply { update(body) }.value.toInt()
            return java.nio.ByteBuffer.allocate(body.size + 8).putInt(data.size).put(body).putInt(crc).array()
        }
        val plain = java.io.ByteArrayOutputStream().also { out -> android.graphics.Bitmap.createBitmap(3, 2, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out) }.toByteArray()
        val head = 8 + 25 // Kennung und IHDR
        val text = chunk("tEXt", "exif:GPSLatitude\u000048/1".toByteArray()) + chunk("iTXt", "XML:com.adobe.xmp\u0000\u0000\u0000de\u0000\u0000exif:GPSLatitude".toByteArray()) + chunk("zTXt", "GPSLatitude\u0000\u0000x".toByteArray())
        val file = folder.newFile("converted.png").apply { writeBytes(plain.copyOf(head) + text + chunk("gAMA", byteArrayOf(0, 0, -79, -113)) + plain.copyOfRange(head, plain.size)) }
        SharePrivacy.strip(file)
        val result = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(result.contains("GPSLatitude")); assertTrue(result.contains("gAMA")); assertTrue(result.contains("IEND"))
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path, bounds)
        assertEquals(3 to 2, bounds.outWidth to bounds.outHeight)
    }

    // Umbenannte Downloads: der gemeldete Typ stammt aus der Endung, der Inhalt ist ein anderer
    @Test fun aGifNamedJpegIsSharedAsGifWithoutXmp() {
        val context = org.robolectric.RuntimeEnvironment.getApplication(); val output = folder.newFolder("share")
        val (tagged, expected) = animatedGif(withXmp = true)
        val source = folder.newFile("fun.jpg").apply { writeBytes(tagged) }
        val item = de.luma.gallery.model.GalleryMedia("fun", android.net.Uri.fromFile(source), "fun.jpg", "Download", 0, size = source.length())
        val copy = SharePrivacy.strippedCopy(context, item, output, "image/jpeg", 0)
        assertTrue(copy.name.endsWith("-fun.gif")); assertArrayEquals(expected, copy.readBytes())
        assertEquals(listOf(copy), output.listFiles()!!.toList())
    }

    @Test fun aVeryLongNameIsShortenedInsteadOfFailing() {
        val context = org.robolectric.RuntimeEnvironment.getApplication(); val output = folder.newFolder("share")
        val source = folder.newFile("fun.gif").apply { writeBytes(animatedGif(withXmp = true).first) }
        val item = de.luma.gallery.model.GalleryMedia("fun", android.net.Uri.fromFile(source), "a".repeat(250) + ".gif", "Download", 0, size = source.length())
        val copy = SharePrivacy.strippedCopy(context, item, output, "image/gif", 0)
        assertTrue(copy.isFile); assertTrue(copy.name.length < 200)
    }

    // Voller Speicher oder Lesefehler ist keine falsche Endung: melden statt mit einer neu kodierten Fassung weiterzumachen
    @Test fun aFailedCopyIsReportedInsteadOfReencoded() {
        val context = org.robolectric.RuntimeEnvironment.getApplication(); val output = folder.newFolder("share")
        val uri = android.net.Uri.parse("content://gimbo.test.broken/a.jpg"); var opened = 0
        org.robolectric.Shadows.shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { opened++
            object : java.io.InputStream() { var left = 5000; override fun read(): Int = if (left-- > 0) 7 else throw java.io.IOException("write failed: ENOSPC") } }
        val item = de.luma.gallery.model.GalleryMedia("a", uri, "a.jpg", "Camera", 0, size = 9000)
        val error = runCatching { SharePrivacy.strippedCopy(context, item, output, "image/jpeg", 0) }.exceptionOrNull()
        assertTrue("$error", error is java.io.IOException && "ENOSPC" in error.message.orEmpty())
        assertEquals(1, opened); assertEquals(0, output.listFiles()!!.size)
    }

    @Test fun scaledSizeKeepsAspectAndNeverEnlarges() {
        assertEquals(2560 to 1920, SharePrivacy.scaledSize(4000, 3000, 2560))
        assertEquals(960 to 1280, SharePrivacy.scaledSize(3000, 4000, 1280))
        assertEquals(1280 to 1, SharePrivacy.scaledSize(5000, 2, 1280))
        assertNull(SharePrivacy.scaledSize(2560, 1440, 2560))
        assertNull(SharePrivacy.scaledSize(800, 600, 1280))
        assertNull(SharePrivacy.scaledSize(4000, 3000, 0))
        assertNull(SharePrivacy.scaledSize(0, 3000, 1280))
    }

    private fun photo(name: String, width: Int, height: Int): de.luma.gallery.model.GalleryMedia {
        val file = folder.newFile(name)
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(40, 120, 200)) }
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; bitmap.recycle()
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2024:07:14 18:30:05"); setLatLong(48.2, 16.37); saveAttributes()
        }
        return de.luma.gallery.model.GalleryMedia(name, android.net.Uri.fromFile(file), name, "Camera", 0, size = file.length())
    }

    @Test fun shrinkWritesUprightSmallerCopyWithDateAndWithoutLocation() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val output = folder.newFolder("share")
        val copy = SharePrivacy.shrink(context, photo("large.jpg", 3000, 1200), output, 1280, stripLocation = true)!!
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(copy.path, bounds)
        // Um 90 Grad gedreht aufgenommen: die Kopie ist hochkant, ohne Drehangabe
        assertEquals(512, bounds.outWidth); assertEquals(1280, bounds.outHeight)
        val exif = ExifInterface(copy)
        assertEquals(ExifInterface.ORIENTATION_UNDEFINED, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED))
        assertEquals("2024:07:14 18:30:05", exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertNull(exif.latLong)
        assertEquals(copy.parentFile, output)
    }

    @Test fun shrinkKeepsLocationWhenAllowedAndSkipsSmallPhotos() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val output = folder.newFolder("share")
        val copy = SharePrivacy.shrink(context, photo("wide.jpg", 3000, 1200), output, 2560, stripLocation = false)!!
        assertNotNull(ExifInterface(copy).latLong)
        assertNull(SharePrivacy.shrink(context, photo("small.jpg", 800, 600), output, 1280, stripLocation = true))
        assertEquals(1, output.listFiles()!!.size)
    }

    // Liefert Dateien mit frei wählbarem MIME-Typ, wie MediaStore es für GIF und HEIC tut
    class TypedProvider : android.content.ContentProvider() {
        val files = mutableMapOf<String, Pair<String, java.io.File>>()
        override fun onCreate() = true
        override fun getType(uri: android.net.Uri) = files[uri.lastPathSegment]?.first
        override fun openFile(uri: android.net.Uri, mode: String): android.os.ParcelFileDescriptor =
            android.os.ParcelFileDescriptor.open(files.getValue(uri.lastPathSegment!!).second, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
        override fun query(uri: android.net.Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): android.database.Cursor? = null
        override fun insert(uri: android.net.Uri, values: android.content.ContentValues?): android.net.Uri? = null
        override fun update(uri: android.net.Uri, values: android.content.ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun delete(uri: android.net.Uri, selection: String?, args: Array<out String>?) = 0
    }

    private fun typed(provider: TypedProvider, name: String, mime: String, file: java.io.File): de.luma.gallery.model.GalleryMedia {
        provider.files[name] = mime to file
        val uri = android.net.Uri.parse("content://luma.test.typed/$name")
        return de.luma.gallery.model.GalleryMedia(name, uri, name, "Camera", 0, size = file.length())
    }

    @Test fun onlyRealGifsWithoutXmpCountAsFreeOfLocation() {
        fun gif(vararg parts: ByteArray) = java.io.ByteArrayInputStream(parts.reduce { a, b -> a + b })
        val header = "GIF89a".toByteArray(); val xmp = "XMP DataXMP<x:xmpmeta exif:GPSLatitude=\"48,12N\"/>".toByteArray()
        assertTrue(SharePrivacy.plainGif(gif(header, ByteArray(200_000) { 7 })))
        // XMP-Block an beliebiger Stelle, auch genau über eine Puffergrenze hinweg
        assertFalse(SharePrivacy.plainGif(gif(header, ByteArray(100) { 1 }, xmp)))
        for (offset in 65_530..65_550) assertFalse("$offset", SharePrivacy.plainGif(gif(header, ByteArray(offset), xmp, ByteArray(50))))
        // Endung .gif, Inhalt JPEG: kein GIF
        assertFalse(SharePrivacy.plainGif(gif(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()), header)))
        assertFalse(SharePrivacy.plainGif(gif("GIF".toByteArray())))
        assertFalse(SharePrivacy.plainGif(gif(header, ByteArray(5000)), limit = 1000))
    }

    // Zwei Bilder (2×1) mit Endlosschleife und Transparenz, wahlweise mit XMP-Block wie aus Photoshop
    private fun animatedGif(withXmp: Boolean): Pair<ByteArray, ByteArray> {
        fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
        val ascii = { text: String -> text.toByteArray(Charsets.ISO_8859_1) }
        val head = ascii("GIF89a") + bytes(2, 0, 1, 0, 0x80, 0, 0, 0xFF, 0, 0, 0, 0, 0xFF)
        val loop = bytes(0x21, 0xFF, 11) + ascii("NETSCAPE2.0") + bytes(3, 1, 0, 0, 0)
        // XMP-Rohdaten plus „magischer Anhang“ (0x01, 0xFF … 0x01, 0x00) und Abschluss 0x00
        val xmp = bytes(0x21, 0xFF, 11) + ascii("XMP DataXMP") + ascii("<x:xmpmeta><rdf:Description exif:GPSLatitude=\"48,12N\"/></x:xmpmeta>") +
            bytes(1) + ByteArray(256) { (255 - it).toByte() } + bytes(0)
        fun frame(transparent: Int) = bytes(0x21, 0xF9, 4, 0x05, 10, 0, transparent, 0) + bytes(0x2C, 0, 0, 0, 0, 2, 0, 1, 0, 0) + bytes(2, 2, 0x44, 0x0A, 0)
        val clean = head + loop + frame(0) + frame(1) + bytes(0x3B)
        return (if (withXmp) head + loop + xmp + frame(0) + frame(1) + bytes(0x3B) else clean) to clean
    }

    @Test fun animatedGifWithXmpLosesOnlyTheXmpBlockAndCleanGifStaysUnchanged() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val output = folder.newFolder("share")
        val (tagged, expected) = animatedGif(withXmp = true)
        val source = folder.newFile("anim.gif").apply { writeBytes(tagged) }
        assertFalse(SharePrivacy.plainGif(tagged.inputStream()))
        val item = de.luma.gallery.model.GalleryMedia("anim", android.net.Uri.fromFile(source), "anim.gif", "Camera", 0, size = source.length())
        val copy = SharePrivacy.strippedCopy(context, item, output, "image/gif", 0)
        assertTrue(copy.name.endsWith("-anim.gif"))
        // Gleiche Bytes ohne den Block: beide Bilder, Schleife und Transparenz bleiben
        assertArrayEquals(expected, copy.readBytes())
        assertFalse(String(copy.readBytes(), Charsets.ISO_8859_1).contains("XMP DataXMP"))
        assertTrue(SharePrivacy.plainGif(copy.inputStream()))
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(copy.path, bounds)
        assertEquals(2 to 1, bounds.outWidth to bounds.outHeight)
        // Sauberes GIF: Kopie wäre byte-gleich, prepare() teilt ohnehin das Original
        val (clean, _) = animatedGif(withXmp = false)
        assertTrue(SharePrivacy.plainGif(clean.inputStream()))
        val sink = java.io.ByteArrayOutputStream()
        assertTrue(SharePrivacy.copyGifWithoutXmp(clean.inputStream(), sink)); assertArrayEquals(clean, sink.toByteArray())
        // Kein GIF-Inhalt oder abgeschnitten: nicht kopiert
        assertFalse(SharePrivacy.copyGifWithoutXmp(java.io.ByteArrayInputStream(byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + ByteArray(20)), java.io.ByteArrayOutputStream()))
        assertFalse(SharePrivacy.copyGifWithoutXmp(java.io.ByteArrayInputStream(tagged.copyOf(60)), java.io.ByteArrayOutputStream()))
    }

    @Test fun aJpegNamedGifIsReencodedWithoutLocation() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val disguised = photo("disguised.jpg", 300, 200)
        assertNotNull(ExifInterface(java.io.File(disguised.uri.path!!)).latLong)
        val item = disguised.copy(name = "disguised.gif")
        assertFalse(java.io.FileInputStream(java.io.File(disguised.uri.path!!)).use { SharePrivacy.plainGif(it) })
        val copy = SharePrivacy.strippedCopy(context, item, folder.newFolder("share"), "image/gif", 0)
        assertTrue(copy.name.endsWith("-disguised.jpg"))
        assertNull(ExifInterface(copy).latLong)
        // Neu kodiert (wie HEIC): die Aufnahmezeit bleibt, sonst landet das Foto beim Empfänger unter „heute“
        assertEquals("2024:07:14 18:30:05", ExifInterface(copy).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
    }

    @Test fun prepareSharesGifUnchangedAndReencodesOtherFormatsInFullSize() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val provider = TypedProvider().apply { attachInfo(context, android.content.pm.ProviderInfo().apply { authority = "luma.test.typed"; exported = true }) }
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("luma.test.typed", provider)
        val strip = SharePrivacy.stripLocation; val edge = SharePrivacy.maxEdge
        try {
            SharePrivacy.stripLocation = true; SharePrivacy.maxEdge = 0
            val gif = typed(provider, "anim.gif", "image/gif", folder.newFile("anim.gif").apply { writeBytes(animatedGif(withXmp = false).first) })
            assertEquals(listOf(gif.uri), SharePrivacy.prepare(context, listOf(gif)))
            // Als HEIC gemeldet, ExifInterface kann es nicht schreiben: neu kodiert, aber nicht auf 4096 px verkleinert
            val large = folder.newFile("large.png")
            android.graphics.Bitmap.createBitmap(4600, 300, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(200, 80, 40)) }
                .also { bitmap -> large.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle() }
            val heic = typed(provider, "large.heic", "image/heic", large)
            // prepare() selbst scheitert hier nur am FileProvider-Pfad der Testumgebung, daher die Kopie direkt
            val copy = SharePrivacy.strippedCopy(context, heic, folder.newFolder("share"), "image/heic", SharePrivacy.maxEdge)
            assertTrue(copy.name.endsWith("-large.jpg"))
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(copy.path, bounds)
            assertEquals(4600 to 300, bounds.outWidth to bounds.outHeight)
            // Gewählte Größe bleibt Obergrenze; reicht der Speicher nicht, wird es so groß wie möglich statt abzubrechen
            assertEquals(2560, SharePrivacy.decodeEdge(4600, 300, 2560, Long.MAX_VALUE))
            assertEquals(4600, SharePrivacy.decodeEdge(4600, 300, 0, Long.MAX_VALUE))
            val tight = SharePrivacy.decodeEdge(20000, 10000, 0, 20L * 50_000_000)
            assertTrue(tight in 9000..10000)
            assertTrue(de.luma.gallery.model.fitWithin(20000, 10000, tight).let { it.first.toLong() * it.second * 20 < 20L * 50_000_000 })
        } finally { SharePrivacy.stripLocation = strip; SharePrivacy.maxEdge = edge }
    }
}
