package de.luma.gallery.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.fitWithin
import java.io.File

// Teilen ohne Standort bzw. verkleinert: Fotos gehen als Kopie hinaus, das Original bleibt unverändert
object SharePrivacy {
    @Volatile var stripLocation = true
    // Längste Kante verkleinerter Kopien, 0 = Originalgröße
    @Volatile var maxEdge = 0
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
    private val PNG_TEXT = setOf("tEXt","zTXt","iTXt")
    private val SHRINKABLE = setOf("image/jpeg","image/heic","image/heif")
    // Aufnahmezeit bleibt erhalten, damit die empfangende App das Foto richtig einsortiert
    private val KEPT = listOf(ExifInterface.TAG_DATETIME,ExifInterface.TAG_DATETIME_ORIGINAL,ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,ExifInterface.TAG_OFFSET_TIME_ORIGINAL,ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,ExifInterface.TAG_MAKE,ExifInterface.TAG_MODEL)

    /** Alte Kopien löschen, auch beim App-Start; die empfangende App hatte einen Tag Zeit. */
    internal fun cleanup(context:Context) {
        File(context.cacheDir,"share").listFiles()?.filter {System.currentTimeMillis()-it.lastModified()>86_400_000}?.forEach {it.delete()}
    }

    /** Liefert die Adressen zum Teilen; Videos und Fotos ohne Standort bleiben die Originale. Läuft auf einem Hintergrund-Thread. */
    fun prepare(context:Context,media:List<GalleryMedia>):List<Uri> {
        val strip=stripLocation;val edge=maxEdge
        if(!strip && edge<=0) return media.map {it.uri}
        val folder=File(context.cacheDir,"share").apply {mkdirs()}
        cleanup(context)
        return media.map {item->
            if(item.isVideo) return@map item.uri
            try {
                // Nur Kamerafotos: PNG verlöre seine Transparenz, GIF/WebP die Animation; misslingt es, geht es wie ohne Verkleinern weiter
                val smaller=if(edge>0 && context.contentResolver.getType(item.uri) in SHRINKABLE) runCatching {shrink(context,item,folder,edge,strip)}.getOrNull() else null
                if(smaller!=null) return@map FileProvider.getUriForFile(context,"${context.packageName}.project-sources",smaller)
                if(!strip) return@map item.uri
                val mime=context.contentResolver.getType(item.uri) ?: "image/jpeg"
                // GIF ohne XMP-Block trägt keinen Standort und geht unverändert hinaus; der Typ stammt aus der Dateiendung, daher Inhalt prüfen
                if(mime=="image/gif" && OriginalStreams.open(context,item.uri).use {plainGif(it)}) return@map item.uri
                // Immer kopieren: ohne ACCESS_MEDIA_LOCATION liefert MediaStore den Standort geschwärzt, die App könnte ihn also nicht sicher erkennen
                val copy=strippedCopy(context,item,folder,mime,edge)
                FileProvider.getUriForFile(context,"${context.packageName}.project-sources",copy)
            } catch(e:Exception) {throw IllegalStateException("share copy failed",e)}
        }
    }
    /** true, wenn der Inhalt wirklich ein GIF ohne XMP-Block ist; zu große Dateien gelten vorsichtshalber als nicht geprüft. */
    internal fun plainGif(input:java.io.InputStream,limit:Long=256L shl 20):Boolean {
        val header=ByteArray(4); if(input.readNBytesCompat(header)<4 || String(header,Charsets.ISO_8859_1)!="GIF8") return false
        val marker="XMP DataXMP".toByteArray(Charsets.ISO_8859_1)
        val buffer=ByteArray(65536+marker.size); var kept=0; var total=4L
        while(true) {
            val n=input.read(buffer,kept,buffer.size-kept); if(n<0) return true
            total+=n; if(total>limit) return false
            val end=kept+n
            for(i in 0..end-marker.size) if((marker.indices).all {buffer[i+it]==marker[it]}) return false
            // Ende behalten, damit ein Treffer über die Puffergrenze hinweg nicht verloren geht
            kept=minOf(marker.size-1,end); System.arraycopy(buffer,end-kept,buffer,0,kept)
        }
    }
    /** Kopiert ein GIF Block für Block ohne XMP-Anwendungserweiterung; false, wenn der Inhalt kein lesbares GIF ist. */
    internal fun copyGifWithoutXmp(source:java.io.InputStream,target:java.io.OutputStream):Boolean {
        val input=java.io.DataInputStream(java.io.BufferedInputStream(source,65536)); val out=java.io.BufferedOutputStream(target,65536)
        val block=ByteArray(256)
        fun copy(count:Int) { var left=count; while(left>0) { val n=minOf(left,block.size); input.readFully(block,0,n); out.write(block,0,n); left-=n } }
        fun colors(flags:Int) { if(flags and 0x80!=0) copy(3 shl ((flags and 7)+1)) }
        // XMP nutzt den „magischen Anhang“: auch seine Rohdaten lassen sich als Unterblöcke bis zur 0 lesen
        fun subBlocks(keep:Boolean) { while(true) { val n=input.readUnsignedByte(); if(keep) out.write(n); if(n==0) return; input.readFully(block,0,n); if(keep) out.write(block,0,n) } }
        try {
            val head=ByteArray(13); input.readFully(head)
            if(String(head,0,4,Charsets.ISO_8859_1)!="GIF8") return false
            out.write(head); colors(head[10].toInt() and 255)
            blocks@ while(true) when(input.read()) {
                -1,0x3B -> { out.write(0x3B); break@blocks }
                0x00 -> continue@blocks
                0x21 -> {
                    val label=input.readUnsignedByte()
                    if(label!=0xFF) { out.write(0x21); out.write(label); subBlocks(true); continue@blocks }
                    val size=input.readUnsignedByte(); input.readFully(block,0,size)
                    val xmp=size==11 && String(block,0,11,Charsets.ISO_8859_1)=="XMP DataXMP"
                    if(!xmp) { out.write(0x21); out.write(label); out.write(size); out.write(block,0,size) }
                    subBlocks(!xmp)
                }
                0x2C -> {
                    input.readFully(block,0,9); out.write(0x2C); out.write(block,0,9); colors(block[8].toInt() and 255)
                    out.write(input.readUnsignedByte()); subBlocks(true)
                }
                else -> return false
            }
            out.flush(); return true
        } catch(_:java.io.EOFException) {return false}
    }
    private fun java.io.InputStream.readNBytesCompat(target:ByteArray):Int {
        var read=0; while(read<target.size) { val n=read(target,read,target.size-read); if(n<0) break; read+=n }
        return read
    }
    /** Zielgröße der verkleinerten Kopie; null, wenn das Foto schon klein genug ist oder nicht verkleinert werden soll. */
    internal fun scaledSize(width:Int,height:Int,edge:Int):Pair<Int,Int>? =
        if(edge<=0 || width<=0 || height<=0 || maxOf(width,height)<=edge) null else fitWithin(width,height,edge)

    /** Kopie ohne Standort: JPEG, PNG und WebP unverändert bis auf die Metadaten, andere Formate neu als JPEG kodiert. */
    // Mit Zeitstempel davor höchstens 255 Zeichen, sonst lehnt das Dateisystem den Namen ab
    private fun shareName(item:GalleryMedia)=item.name.substringBeforeLast('.').ifBlank {"photo"}.replace(Regex("[^A-Za-z0-9._ -]"),"_").take(150)
    internal fun strippedCopy(context:Context,item:GalleryMedia,folder:File,mime:String,edge:Int):File {
        val base=shareName(item)
        if(mime in WRITABLE) {
            val file=File(folder,"${System.nanoTime()}-$base.${item.name.substringAfterLast('.',"jpg").take(10)}")
            try {OriginalStreams.open(context,item.uri).use {input->file.outputStream().use {input.copyTo(it)}}} catch(e:Exception) {file.delete();throw e}
            // Der Typ stammt aus der Dateiendung: ist es in Wahrheit HEIC oder GIF, unten weiter wie bei diesen
            if(runCatching {strip(file)}.isSuccess) return file
            file.delete()
        }
        // GIF mit XMP-Block (Photoshop, After Effects): nur den Block entfernen, Animation und Transparenz bleiben
        if(mime=="image/gif" || mime in WRITABLE) {
            val gif=File(folder,"${System.nanoTime()}-$base.gif")
            val copied=try {OriginalStreams.open(context,item.uri).use {input->gif.outputStream().use {copyGifWithoutXmp(input,it)}}} catch(e:Exception) {gif.delete();throw e}
            if(copied) return gif
            // Kein GIF-Inhalt, nur die Endung: wie andere Formate neu kodieren
            gif.delete()
        }
        // HEIC und andere Formate kann ExifInterface nicht schreiben: neu als JPEG kodiert, Aufnahmezeit und Kamera kommen ohne Standort mit
        val file=File(folder,"${System.nanoTime()}-$base.jpg")
        val budget=PhotoEngine.bitmapBudget(context)
        val image=PhotoEngine.decode(context,item.uri) {w,h->decodeEdge(w,h,edge,budget)}
        writeJpeg(image,95,file)
        copyKept(context,item,file,stripLocation=true)
        return file
    }
    // compress meldet vollen Speicher nur über den Rückgabewert: eine halbe Datei darf nicht geteilt werden
    private fun writeJpeg(image:Bitmap,quality:Int,file:File) {
        try {if(!file.outputStream().use {image.compress(Bitmap.CompressFormat.JPEG,quality,it)}) throw java.io.IOException("JPEG")}
        catch(e:Exception) {file.delete();throw e} finally {image.recycle()}
    }
    /** Längste Kante der neu kodierten Kopie: gewählte Größe bzw. Originalgröße, bei zu wenig Speicher das Größte, was noch hineinpasst. */
    internal fun decodeEdge(width:Int,height:Int,edge:Int,budget:Long):Int {
        val longest=maxOf(width,height); val wanted=if(edge>0) minOf(edge,longest) else longest
        // Gleiche Grenzen wie in PhotoEngine.decode (20 Byte je Pixel, höchstens Int.MAX_VALUE Byte), mit etwas Luft fürs Runden
        val pixels=minOf(budget/20,Int.MAX_VALUE/4L)*.98
        val scale=minOf(1.0,kotlin.math.sqrt(pixels/(width.toDouble()*height)))
        return maxOf(1,minOf(wanted,(longest*scale).toInt()))
    }

    /** Verkleinerte JPEG-Kopie mit aufrecht gedrehten Pixeln und Aufnahmezeit; null, wenn das Foto schon klein genug ist. */
    internal fun shrink(context:Context,item:GalleryMedia,folder:File,edge:Int,stripLocation:Boolean):File? {
        // Die längste Kante hängt nicht von der Drehung ab, daher reicht der Dateikopf ohne Dekodieren
        val bounds=BitmapFactory.Options().apply {inJustDecodeBounds=true}
        context.contentResolver.openInputStream(item.uri)?.use {BitmapFactory.decodeStream(it,null,bounds)}
        if(bounds.outWidth>0 && scaledSize(bounds.outWidth,bounds.outHeight,edge)==null) return null
        // ImageDecoder dreht die Pixel nach der EXIF-Ausrichtung, die Kopie braucht daher keine Ausrichtungsangabe
        val image=PhotoEngine.decode(context,item.uri,edge)
        val base=shareName(item)
        val file=File(folder,"${System.nanoTime()}-$base.jpg")
        writeJpeg(image,90,file)
        copyKept(context,item,file,stripLocation)
        return file
    }
    // Neu kodierte Kopien: Aufnahmezeit und Kamera übernehmen, damit Empfänger richtig sortieren; den Standort nur, wenn er geteilt werden darf.
    // Ohne ACCESS_MEDIA_LOCATION wäre er ohnehin geschwärzt
    private fun copyKept(context:Context,item:GalleryMedia,file:File,stripLocation:Boolean) {
        val source=runCatching {OriginalStreams.open(context,item.uri).use {ExifInterface(it)}}.getOrNull() ?: return
        runCatching {
            val target=ExifInterface(file)
            (if(stripLocation) KEPT else KEPT+GPS).forEach {tag->source.getAttribute(tag)?.let {target.setAttribute(tag,it)}}
            target.saveAttributes()
        }
    }
    // WebP führt XMP als eigenen Block, den ExifInterface weder liest noch entfernt: Blöcke dahinter aufrücken und Kopf anpassen
    private fun dropWebpXmp(file:File)=java.io.RandomAccessFile(file,"rw").use {data->
        val head=ByteArray(12)
        if(data.length()<head.size) return@use
        data.readFully(head)
        if(chunkName(head,0)!="RIFF" || chunkName(head,8)!="WEBP") return@use
        fun size()=(0..3).sumOf {(head[4+it].toLong() and 255) shl 8*it}
        val end=minOf(data.length(),size()+8);var flags=-1L
        val to=dropChunks(data,12,end,head,{val length=size();8+length+(length and 1)}) {at->
            if(chunkName(head,0)=="VP8X") flags=at+8
            chunkName(head,0)=="XMP "
        }
        if(to==end) return@use
        data.setLength(to);data.seek(4);data.writeInt(Integer.reverseBytes((to-8).toInt()))
        if(flags>=0) {data.seek(flags);val value=data.read();data.seek(flags);data.write(value and 0x04.inv())}
    }
    // PNG-Textblöcke können Koordinaten im Klartext tragen (etwa nach dem Umwandeln am PC), ExifInterface übernimmt sie unverändert
    private fun dropPngText(file:File)=java.io.RandomAccessFile(file,"rw").use {data->
        val head=ByteArray(8)
        if(data.length()<head.size) return@use
        data.readFully(head)
        if(!head.contentEquals(byteArrayOf(0x89.toByte(),0x50,0x4E,0x47,0x0D,0x0A,0x1A,0x0A))) return@use
        val to=dropChunks(data,8,data.length(),head,{12+(0..3).fold(0L) {sum,i->(sum shl 8) or (head[i].toLong() and 255)}}) {chunkName(head,4) in PNG_TEXT}
        if(to<data.length()) data.setLength(to)
    }
    private fun chunkName(head:ByteArray,offset:Int)=String(head,offset,4,Charsets.ISO_8859_1)
    // Rückt die behaltenen Blöcke auf und liefert das neue Ende; length und drop lesen den Blockkopf aus head, drop bekommt dessen neue Stelle
    private fun dropChunks(data:java.io.RandomAccessFile,start:Long,end:Long,head:ByteArray,length:()->Long,drop:(Long)->Boolean):Long {
        val buffer=ByteArray(65536);var from=start;var to=start
        while(from+8<=end) {
            data.seek(from);data.readFully(head,0,8)
            val next=minOf(end,from+length())
            if(!drop(to)) {
                if(from==to) to=next else while(from<next) {
                    val n=minOf(buffer.size.toLong(),next-from).toInt()
                    data.seek(from);data.readFully(buffer,0,n);data.seek(to);data.write(buffer,0,n);from+=n;to+=n
                }
            }
            from=next
        }
        return if(from==to) end else to
    }
    fun strip(file:File) {
        dropWebpXmp(file);dropPngText(file)
        val exif=ExifInterface(file)
        GPS.forEach {exif.setAttribute(it,null)}
        // Bearbeitete Fotos (Lightroom, Snapseed) tragen den Standort oft zusätzlich im XMP
        exif.setAttribute(ExifInterface.TAG_XMP,null)
        exif.saveAttributes()
    }
}
