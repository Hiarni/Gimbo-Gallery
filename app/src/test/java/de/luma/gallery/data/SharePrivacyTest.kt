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
}
