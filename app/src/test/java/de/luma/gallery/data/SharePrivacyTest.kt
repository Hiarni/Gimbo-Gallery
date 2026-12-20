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

    @Test fun stripRemovesLocationButKeepsOtherData() {
        val file = folder.newFile("photo.jpg")
        // Kleinstes gültiges JPEG (1x1), java.awt fehlt im Android-Testpfad
        file.writeBytes(java.util.Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA="))
        ExifInterface(file).apply { setLatLong(48.2, 16.37); setAttribute(ExifInterface.TAG_MAKE, "Gimbo"); saveAttributes() }
        assertNotNull(ExifInterface(file).latLong)
        SharePrivacy.strip(file)
        val exif = ExifInterface(file)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertEquals("Gimbo", exif.getAttribute(ExifInterface.TAG_MAKE))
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
}
