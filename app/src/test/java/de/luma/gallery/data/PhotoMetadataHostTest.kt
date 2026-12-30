package de.luma.gallery.data

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoMetadataHostTest {
    @Test fun cameraMetadataOmitsLocationUnlessExplicitlySelectedAndKeepsSourceBytes() {
        val context = RuntimeEnvironment.getApplication()
        val files = List(3) { File.createTempFile("metadata_", ".jpg", context.cacheDir) }
        try {
            val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
            try { files.forEach { file -> file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } } } finally { bitmap.recycle() }
            ExifInterface(files[0].path).apply { setAttribute(ExifInterface.TAG_MAKE, "CameraMaker"); setLatLong(52.52, 13.405); saveAttributes() }
            val original = files[0].readBytes()
            val source = GalleryMedia("photo", Uri.fromFile(files[0]), "Original.jpg", "", 0)
            PhotoMetadata.copy(context, source, Uri.fromFile(files[1]), MetadataMode.CAMERA, 40, 20)
            val camera = ExifInterface(files[1].path)
            assertEquals("CameraMaker", camera.getAttribute(ExifInterface.TAG_MAKE))
            assertNull(camera.latLong)
            assertEquals(ExifInterface.ORIENTATION_NORMAL, camera.getAttributeInt(ExifInterface.TAG_ORIENTATION, -1))
            PhotoMetadata.copy(context, source, Uri.fromFile(files[2]), MetadataMode.CAMERA_AND_LOCATION, 40, 20)
            assertArrayEquals(doubleArrayOf(52.52, 13.405), ExifInterface(files[2].path).latLong, .00001)
            assertArrayEquals(original, files[0].readBytes())
        } finally { files.forEach { it.delete() } }
    }
    @Test fun copiesKeepCaptureDatesAndOverwriteKeepsDescriptiveTagsToo() {
        val context = RuntimeEnvironment.getApplication()
        val files = List(3) { File.createTempFile("metadata_", ".jpg", context.cacheDir) }
        try {
            val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
            try { files.forEach { file -> file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } } } finally { bitmap.recycle() }
            ExifInterface(files[0].path).apply { setAttribute(ExifInterface.TAG_DATETIME, "2024:05:01 10:11:12"); setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, "2024:05:01 10:11:12")
                setAttribute(ExifInterface.TAG_OFFSET_TIME, "+02:00"); setAttribute(ExifInterface.TAG_ARTIST, "Tester"); setAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION, "90/1"); setLatLong(52.52, 13.405); saveAttributes() }
            val source = GalleryMedia("photo", Uri.fromFile(files[0]), "Original.jpg", "", 0)
            PhotoMetadata.copy(context, source, Uri.fromFile(files[1]), MetadataMode.CAMERA, 40, 20)
            val copy = ExifInterface(files[1].path)
            assertEquals("2024:05:01 10:11:12", copy.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)); assertEquals("+02:00", copy.getAttribute(ExifInterface.TAG_OFFSET_TIME))
            assertNull(copy.getAttribute(ExifInterface.TAG_ARTIST)); assertNull(copy.getAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION))
            PhotoMetadata.copy(context, source, Uri.fromFile(files[2]), MetadataMode.CAMERA_AND_LOCATION, 40, 20, preserveAll = true)
            val overwrite = ExifInterface(files[2].path)
            assertEquals("Tester", overwrite.getAttribute(ExifInterface.TAG_ARTIST)); assertEquals("90/1", overwrite.getAttribute(ExifInterface.TAG_GPS_IMG_DIRECTION))
            assertArrayEquals(doubleArrayOf(52.52, 13.405), overwrite.latLong, .00001)
        } finally { files.forEach { it.delete() } }
    }
    // Bewertung und Stichwörter aus Lightroom oder digiKam stehen im XMP und bleiben beim Überschreiben, was nur zum alten Bild passt nicht
    @Test fun overwritingKeepsRatingAndKeywordsButNotTheOldFrame() {
        val context = RuntimeEnvironment.getApplication()
        val files = List(2) { File.createTempFile("metadata_", ".jpg", context.cacheDir) }
        try {
            val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
            try { files.forEach { file -> file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) } } } finally { bitmap.recycle() }
            val xmp = """<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF><rdf:Description xmp:Rating="5" tiff:Orientation="6" GPano:ProjectionType="equirectangular"><tiff:ImageWidth>40</tiff:ImageWidth><xmp:Thumbnails><rdf:Alt><rdf:li>x</rdf:li></rdf:Alt></xmp:Thumbnails><dc:subject><rdf:Bag><rdf:li>Müller</rdf:li></rdf:Bag></dc:subject></rdf:Description></rdf:RDF></x:xmpmeta>"""
            val bytes = files[0].readBytes(); val body = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray() + xmp.toByteArray()
            files[0].writeBytes(bytes.copyOf(2) + byteArrayOf(0xff.toByte(), 0xe1.toByte(), ((body.size + 2) shr 8).toByte(), (body.size + 2).toByte()) + body + bytes.copyOfRange(2, bytes.size))
            val source = GalleryMedia("photo", Uri.fromFile(files[0]), "Original.jpg", "", 0)
            fun carried(width: Int, height: Int): String { PhotoMetadata.copy(context, source, Uri.fromFile(files[1]), MetadataMode.CAMERA_AND_LOCATION, width, height, preserveAll = true)
                return ExifInterface(files[1].path).getAttributeBytes(ExifInterface.TAG_XMP)!!.toString(Charsets.UTF_8) }
            val cropped = carried(20, 20)
            assertTrue("xmp:Rating=\"5\"" in cropped); assertTrue("<rdf:li>Müller</rdf:li>" in cropped)
            for (gone in listOf("tiff:Orientation", "tiff:ImageWidth", "GPano", "Thumbnails")) assertFalse(gone, gone in cropped)
            assertEquals(40, android.graphics.BitmapFactory.decodeFile(files[1].path).width)
            // Ein späteres Ändern des Aufnahmedatums lässt den Abschnitt stehen
            ExifInterface(files[1].path).apply { setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+02:00"); saveAttributes() }
            assertTrue("Müller" in ExifInterface(files[1].path).getAttributeBytes(ExifInterface.TAG_XMP)!!.toString(Charsets.UTF_8))
        } finally { files.forEach { it.delete() } }
    }
    @Test fun revokedMediaLocationPermissionStopsGpsCopyBeforeTouchingTheDestination() {
        val context = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(context).denyPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val destination = File.createTempFile("metadata_permission_", ".jpg", context.cacheDir)
        val bytes = byteArrayOf(1, 2, 3, 4)
        try {
            destination.writeBytes(bytes)
            val source = GalleryMedia("photo", Uri.parse("content://media/external/images/media/100"), "Original.jpg", "", 0)
            PhotoMetadata.copy(context, source, Uri.fromFile(destination), MetadataMode.NONE, 40, 20)
            val failure = runCatching { PhotoMetadata.copy(context, source, Uri.fromFile(destination), MetadataMode.CAMERA_AND_LOCATION, 40, 20) }.exceptionOrNull()
            assertTrue(failure is de.luma.gallery.localization.ResourceFailure)
            assertEquals(de.luma.gallery.R.string.metadata_permission_required, (failure as de.luma.gallery.localization.ResourceFailure).messageRes)
            assertArrayEquals(bytes, destination.readBytes())
        } finally { destination.delete() }
    }

}
