package de.luma.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.model.GalleryMedia
import java.io.File

// Teilen ohne Standort: Fotos gehen als Kopie ohne GPS-Angaben hinaus, das Original bleibt unverändert
object SharePrivacy {
    @Volatile var stripLocation = true
    @Volatile var busy = false
    private val GPS = listOf(ExifInterface.TAG_GPS_VERSION_ID,ExifInterface.TAG_GPS_LATITUDE,ExifInterface.TAG_GPS_LATITUDE_REF,ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,ExifInterface.TAG_GPS_ALTITUDE,ExifInterface.TAG_GPS_ALTITUDE_REF,ExifInterface.TAG_GPS_TIMESTAMP,ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_SATELLITES,ExifInterface.TAG_GPS_STATUS,ExifInterface.TAG_GPS_MEASURE_MODE,ExifInterface.TAG_GPS_DOP,ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_SPEED,ExifInterface.TAG_GPS_TRACK_REF,ExifInterface.TAG_GPS_TRACK,ExifInterface.TAG_GPS_IMG_DIRECTION_REF,ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_MAP_DATUM,ExifInterface.TAG_GPS_DEST_LATITUDE_REF,ExifInterface.TAG_GPS_DEST_LATITUDE,ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,ExifInterface.TAG_GPS_DEST_BEARING_REF,ExifInterface.TAG_GPS_DEST_BEARING,ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
        ExifInterface.TAG_GPS_DEST_DISTANCE,ExifInterface.TAG_GPS_PROCESSING_METHOD,ExifInterface.TAG_GPS_AREA_INFORMATION,ExifInterface.TAG_GPS_DIFFERENTIAL,
        ExifInterface.TAG_GPS_H_POSITIONING_ERROR)
    private val WRITABLE = setOf("image/jpeg","image/png","image/webp")

    /** Liefert die Adressen zum Teilen; Videos und Fotos ohne Standort bleiben die Originale. Läuft auf einem Hintergrund-Thread. */
    fun prepare(context:Context,media:List<GalleryMedia>):List<Uri> {
        if(!stripLocation) return media.map {it.uri}
        val folder=File(context.cacheDir,"share").apply {mkdirs()}
        // Alte Kopien aufräumen; die empfangende App hatte einen Tag Zeit
        folder.listFiles()?.filter {System.currentTimeMillis()-it.lastModified()>86_400_000}?.forEach {it.delete()}
        return media.map {item->
            if(item.isVideo) return@map item.uri
            try {
                // Immer kopieren: ohne ACCESS_MEDIA_LOCATION liefert MediaStore den Standort geschwärzt, die App könnte ihn also nicht sicher erkennen
                val mime=context.contentResolver.getType(item.uri) ?: "image/jpeg"
                val base=item.name.substringBeforeLast('.').ifBlank {"photo"}.replace(Regex("[^A-Za-z0-9._ -]"),"_")
                val copy=if(mime in WRITABLE) File(folder,"${System.nanoTime()}-$base.${item.name.substringAfterLast('.',"jpg")}").also {file->
                    OriginalStreams.open(context,item.uri).use {input->file.outputStream().use {input.copyTo(it)}}
                    strip(file)
                } else File(folder,"${System.nanoTime()}-$base.jpg").also {file->
                    // HEIC und andere Formate kann ExifInterface nicht schreiben: neu kodiert und damit ohne jede Metadaten
                    val image=PhotoEngine.decode(context,item.uri,4096)
                    try {file.outputStream().use {image.compress(Bitmap.CompressFormat.JPEG,95,it)}} finally {image.recycle()}
                }
                FileProvider.getUriForFile(context,"${context.packageName}.project-sources",copy)
            } catch(e:Exception) {throw IllegalStateException("share copy failed",e)}
        }
    }
    fun strip(file:File) {
        val exif=ExifInterface(file)
        GPS.forEach {exif.setAttribute(it,null)}
        // Bearbeitete Fotos (Lightroom, Snapseed) tragen den Standort oft zusätzlich im XMP
        exif.setAttribute(ExifInterface.TAG_XMP,null)
        exif.saveAttributes()
    }
}
