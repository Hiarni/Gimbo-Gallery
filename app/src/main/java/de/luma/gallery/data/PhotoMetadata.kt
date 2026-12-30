package de.luma.gallery.data

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import de.luma.gallery.localization.requireMessage
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.model.*
import de.luma.gallery.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PhotoMetadata {
    private val camera = listOf(ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_DIGITIZED, ExifInterface.TAG_SUBSEC_TIME, ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED)
    private val descriptive = listOf(ExifInterface.TAG_IMAGE_DESCRIPTION, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT, ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_SOFTWARE, ExifInterface.TAG_IMAGE_UNIQUE_ID, ExifInterface.TAG_CAMERA_OWNER_NAME, ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_SPECIFICATION, ExifInterface.TAG_LENS_SERIAL_NUMBER, ExifInterface.TAG_EXPOSURE_PROGRAM, ExifInterface.TAG_EXPOSURE_MODE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_APERTURE_VALUE, ExifInterface.TAG_MAX_APERTURE_VALUE, ExifInterface.TAG_SHUTTER_SPEED_VALUE,
        ExifInterface.TAG_BRIGHTNESS_VALUE, ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_LIGHT_SOURCE, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_DIGITAL_ZOOM_RATIO, ExifInterface.TAG_SCENE_CAPTURE_TYPE, ExifInterface.TAG_SCENE_TYPE, ExifInterface.TAG_SUBJECT_DISTANCE,
        ExifInterface.TAG_SUBJECT_DISTANCE_RANGE, ExifInterface.TAG_SENSING_METHOD, ExifInterface.TAG_GAIN_CONTROL, ExifInterface.TAG_CONTRAST,
        ExifInterface.TAG_SATURATION, ExifInterface.TAG_SHARPNESS, ExifInterface.TAG_CUSTOM_RENDERED)
    private val location = listOf(ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF, ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF, ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP, ExifInterface.TAG_GPS_PROCESSING_METHOD, ExifInterface.TAG_GPS_VERSION_ID,
        ExifInterface.TAG_GPS_IMG_DIRECTION, ExifInterface.TAG_GPS_IMG_DIRECTION_REF, ExifInterface.TAG_GPS_SPEED, ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_TRACK, ExifInterface.TAG_GPS_TRACK_REF, ExifInterface.TAG_GPS_MAP_DATUM, ExifInterface.TAG_GPS_DOP,
        ExifInterface.TAG_GPS_MEASURE_MODE, ExifInterface.TAG_GPS_SATELLITES, ExifInterface.TAG_GPS_STATUS)
    private fun read(context: Context, source: GalleryMedia, includeLocation: Boolean = false): ExifInterface {
        val uri = if (includeLocation && source.uri.authority == MediaStore.AUTHORITY) {
            requireMessage(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED,
                R.string.metadata_permission_required)
            MediaStore.setRequireOriginal(source.uri)
        } else source.uri
        val stream = PhotoEngine.openDemo(context, source) ?: context.contentResolver.openInputStream(uri)
        return requireNotNull(stream).use(::ExifInterface)
    }
    suspend fun info(context: Context, source: GalleryMedia): List<Pair<Int, String>> = withContext(Dispatchers.IO) {
        if (source.isVideo) emptyList() else read(context, source).let { exif ->
            listOf(ExifInterface.TAG_MAKE to R.string.camera_make, ExifInterface.TAG_MODEL to R.string.camera_model,
                ExifInterface.TAG_DATETIME_ORIGINAL to R.string.capture_date, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY to R.string.camera_iso,
                ExifInterface.TAG_EXPOSURE_TIME to R.string.camera_exposure, ExifInterface.TAG_F_NUMBER to R.string.camera_aperture,
                ExifInterface.TAG_FOCAL_LENGTH to R.string.camera_focal).mapNotNull { (key, label) -> exif.getAttribute(key)?.let { label to it } }
        }
    }
    // ExifInterface schreibt Texte nur als ASCII: Bewertung, Stichwörter und 360°-Angaben deshalb unverändert als eigener Abschnitt nach den EXIF-Daten
    private fun carryXmp(context: Context, source: GalleryMedia, original: ExifInterface, file: java.io.File, width: Int, height: Int) {
        val xmp = original.getAttributeBytes(ExifInterface.TAG_XMP)?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() } ?: return
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(source.uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        val sameFrame = original.rotationDegrees == 0 && bounds.outWidth == width && bounds.outHeight == height
        val text = "http://ns.adobe.com/xap/1.0/\u0000".toByteArray(Charsets.US_ASCII) + xmpFor(xmp, sameFrame).toByteArray(Charsets.UTF_8)
        val bytes = file.readBytes()
        fun at(index: Int) = bytes[index].toInt() and 0xff
        if (text.size > 65533 || bytes.size < 6 || at(0) != 0xff || at(1) != 0xd8) return
        val start = if (at(2) == 0xff && at(3) == 0xe1) 4 + (at(4) shl 8 or at(5)) else 2
        val length = text.size + 2
        file.outputStream().use { it.write(bytes, 0, start); it.write(byteArrayOf(0xff.toByte(), 0xe1.toByte(), (length shr 8).toByte(), length.toByte())); it.write(text); it.write(bytes, start, bytes.size - start) }
    }
    /** Was nur zum alten Bild passt, fällt weg: Lage und Maße, eingebettete Vorschauen und nach einem Zuschnitt die Panorama-Angaben. */
    internal fun xmpFor(xmp: String, sameFrame: Boolean): String {
        val names = "tiff:Orientation|tiff:ImageWidth|tiff:ImageLength|exif:PixelXDimension|exif:PixelYDimension|xmpNote:HasExtendedXMP" + if (sameFrame) "" else "|GPano:\\w+"
        return xmp.replace(Regex("\\s(?:$names)\\s*=\\s*(?:\"[^\"]*\"|'[^']*')"), "").replace(Regex("<($names)(?:\\s[^>]*)?>[^<]*</\\1>"), "")
            .replace(Regex("<xmp:Thumbnails(?:\\s[^>]*)?>.*?</xmp:Thumbnails>", RegexOption.DOT_MATCHES_ALL), "")
    }
    fun copy(context: Context, source: GalleryMedia, destination: Uri, mode: MetadataMode, width: Int, height: Int, preserveAll: Boolean = false) {
        if (mode == MetadataMode.NONE) return
        val original = read(context, source, mode == MetadataMode.CAMERA_AND_LOCATION)
        val temp = java.io.File.createTempFile("luma_metadata_", ".jpg", context.cacheDir)
        try {
            context.contentResolver.openInputStream(destination)?.use { input -> temp.outputStream().use { output -> input.copyTo(output) } } ?: throw java.io.IOException()
            val edited = ExifInterface(temp.path)
            for (key in camera + (if (preserveAll) descriptive else emptyList()) + if (mode == MetadataMode.CAMERA_AND_LOCATION) location else emptyList())
                edited.setAttribute(key, original.getAttribute(key))

            edited.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            edited.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, width.toString())
            edited.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, height.toString())
            edited.setAttribute(ExifInterface.TAG_COLOR_SPACE, "1")
            edited.saveAttributes()
            if (preserveAll) carryXmp(context, source, original, temp, width, height)
            context.contentResolver.openOutputStream(destination, "wt")?.use { output -> temp.inputStream().use { it.copyTo(output) } } ?: throw java.io.IOException()
        } finally { temp.delete() }
    }
}
