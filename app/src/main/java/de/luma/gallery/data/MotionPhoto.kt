package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.common.PlaybackException
import android.os.ParcelFileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Bewegtbild-Fotos (Google Motion Photo, älteres MicroVideo, Samsung): Lage des angehängten MP4 in der Datei. */
object MotionPhoto {
    data class Video(val start:Long,val length:Long)

    // XMP steht bei JPEG und HEIC am Dateianfang; mehr als 64 KB werden nie gelesen
    const val HEAD_BYTES = 64*1024
    private const val TAIL_BYTES = 4096
    private const val SAMSUNG_NAME = "MotionPhoto_Data"
    private val FLAG = Regex("(MotionPhoto|MicroVideo)\\W{1,3}1")
    private val MICRO_OFFSET = Regex("MicroVideoOffset\\W{1,3}(\\d+)")
    private val MOTION_OFFSET = Regex("MotionPhotoOffset\\W{1,3}(\\d+)")
    private val LENGTH = Regex("Item:Length\\W{1,3}(\\d+)")
    private val PADDING = Regex("Item:Padding\\W{1,3}(\\d+)")
    private val MIME = Regex("Item:Mime\\W{1,3}([\\w/.+-]+)")
    private val SEMANTIC = Regex("Item:Semantic\\W{1,3}(\\w+)")

    /** MotionPhoto="0" heißt laut Spezifikation „kein Bewegtbild“. */
    fun flagged(xmp:String)=FLAG.containsMatchIn(xmp)

    /** Liest die XMP-Angaben aus dem Dateianfang; null, wenn kein gültiges Bewegtbild beschrieben ist. */
    fun fromXmp(head:ByteArray,fileSize:Long):Video? {
        if(fileSize<=0) return null
        val text=String(head,Charsets.ISO_8859_1)
        val begin=text.indexOf("<x:xmpmeta")
        val xmp=if(begin<0) text else text.substring(begin,text.indexOf("</x:xmpmeta>",begin).let {if(it<0) text.length else it})
        if(!flagged(xmp)) return null
        // Container-Verzeichnis: die Einträge liegen in Dateireihenfolge, das Video ist der Bereich vor allen späteren Einträgen
        val items=xmp.split("<Container:Item").drop(1).map {it.substringBefore("</rdf:li>")}
        val videoIndex=items.indexOfLast {item->
            MIME.find(item)?.groupValues?.get(1)?.startsWith("video/")==true || SEMANTIC.find(item)?.groupValues?.get(1)=="MotionPhoto"}
        if(videoIndex>0) {
            val length=LENGTH.find(items[videoIndex])?.groupValues?.get(1)?.toLongOrNull() ?: return null
            var after=0L
            for(i in videoIndex+1 until items.size) {
                after+=(LENGTH.find(items[i])?.groupValues?.get(1)?.toLongOrNull() ?: return null)+(PADDING.find(items[i])?.groupValues?.get(1)?.toLongOrNull() ?: 0L)
            }
            return range(fileSize-after-length,length,fileSize)
        }
        // MicroVideoOffset und MotionPhotoOffset zählen vom Dateiende bis zum Beginn des MP4
        val offset=(MICRO_OFFSET.find(xmp) ?: MOTION_OFFSET.find(xmp))?.groupValues?.get(1)?.toLongOrNull() ?: return null
        return range(fileSize-offset,offset,fileSize)
    }

    private fun range(start:Long,length:Long,fileSize:Long)=if(length>=8 && start>0 && start+length<=fileSize) Video(start,length) else null

    /** Samsung-Anhang (SEFH … SEFT am Dateiende): Lage der Einträge, deren Kopf noch auf den Namen geprüft werden muss. */
    fun samsungEntries(tail:ByteArray,fileSize:Long):List<Video> {
        if(tail.size<8 || fileSize<tail.size) return emptyList()
        val buffer=ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        if(String(tail,tail.size-4,4,Charsets.ISO_8859_1)!="SEFT") return emptyList()
        val dirLength=buffer.getInt(tail.size-8).toLong()
        val dirAt=tail.size-8-dirLength
        if(dirLength<12 || dirAt<0 || String(tail,dirAt.toInt(),4,Charsets.ISO_8859_1)!="SEFH") return emptyList()
        val dirInFile=fileSize-8-dirLength
        val count=buffer.getInt(dirAt.toInt()+8)
        if(count !in 1..64 || 12+12L*count>dirLength) return emptyList()
        return (0 until count).mapNotNull {i->
            val entry=dirAt.toInt()+12+12*i
            val distance=buffer.getInt(entry+4).toLong() and 0xFFFFFFFFL
            val size=buffer.getInt(entry+8).toLong() and 0xFFFFFFFFL
            val at=dirInFile-distance
            if(at>=0 && size>8 && at+size<=dirInFile) Video(at,size) else null
        }
    }

    /** Prüft den Kopf eines Samsung-Eintrags (2 Byte frei, 2 Byte Typ, 4 Byte Namenslänge, Name) und liefert dessen MP4. */
    fun samsungVideo(entryHead:ByteArray,entry:Video):Video? {
        if(entryHead.size<8+SAMSUNG_NAME.length) return null
        val nameLength=ByteBuffer.wrap(entryHead).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
        if(nameLength!=SAMSUNG_NAME.length || String(entryHead,8,nameLength,Charsets.ISO_8859_1)!=SAMSUNG_NAME) return null
        val skip=8L+nameLength
        return if(entry.length-skip>=8) Video(entry.start+skip,entry.length-skip) else null
    }

    /** Manche Kameras setzen den Samsung-Marker vor das MP4, auf das die XMP-Länge zeigt: höchstens bis „ftyp“ vorrücken. */
    fun mp4Shift(window:ByteArray):Int? {
        for(i in 0..window.size-8) if(window[i+4]=='f'.code.toByte() && window[i+5]=='t'.code.toByte() && window[i+6]=='y'.code.toByte() && window[i+7]=='p'.code.toByte()) return i
        return null
    }

    private val cache by lazy {LruCache<String,Any>(256)}
    private val NONE=Any()

    /** Erkennt ein Bewegtbild ohne die ganze Datei zu lesen; Ergebnis je Datei und Änderungsstand zwischengespeichert. Nur im Hintergrund aufrufen. */
    fun detect(context:Context,uri:Uri,version:String=""):Video? {
        val key="$uri|$version"
        cache.get(key)?.let {return it as? Video}
        val found=try {
            val pfd=context.contentResolver.openFileDescriptor(uri,"r") ?: return null
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use {stream->
                stream.channel.let {channel->
                    val size=channel.size()
                    fun read(at:Long,count:Int):ByteArray {
                        val bytes=ByteBuffer.allocate(count.coerceAtMost((size-at).coerceAtLeast(0).toInt()))
                        while(bytes.hasRemaining()) if(channel.read(bytes,at+bytes.position())<0) break
                        return bytes.array().copyOf(bytes.position())
                    }
                    val fromXmp=fromXmp(read(0,HEAD_BYTES),size)?.let {video->
                        val shift=mp4Shift(read(video.start,64)) ?: return@let null
                        Video(video.start+shift,video.length-shift).takeIf {it.length>=8}
                    }
                    fromXmp ?: samsungEntries(read(maxOf(0,size-TAIL_BYTES),TAIL_BYTES),size).firstNotNullOfOrNull {entry->
                        samsungVideo(read(entry.start,8+SAMSUNG_NAME.length),entry)?.takeIf {mp4Shift(read(it.start,8))==0}
                    }
                }
            }
        } catch(_:Exception) {return null} // Lesefehler nicht merken, beim nächsten Öffnen neu versuchen
        cache.put(key,found ?: NONE)
        return found
    }
}

/** Liest nur den Bereich des angehängten Videos; ExoPlayer sieht ihn als eigenständige MP4-Datei. */
@OptIn(UnstableApi::class)
internal class RangeDataSource(private val upstream:DataSource,private val range:MotionPhoto.Video):DataSource {
    class Factory(private val upstream:DataSource.Factory,private val range:MotionPhoto.Video):DataSource.Factory {
        override fun createDataSource():DataSource=RangeDataSource(upstream.createDataSource(),range)
    }
    override fun addTransferListener(transferListener:TransferListener)=upstream.addTransferListener(transferListener)
    override fun open(dataSpec:DataSpec):Long {
        if(dataSpec.position>range.length) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        val remaining=range.length-dataSpec.position
        val length=if(dataSpec.length==C.LENGTH_UNSET.toLong()) remaining else minOf(dataSpec.length,remaining)
        val opened=upstream.open(dataSpec.buildUpon().setPosition(range.start+dataSpec.position).setLength(length).build())
        return if(opened==C.LENGTH_UNSET.toLong()) length else minOf(opened,length)
    }
    override fun read(buffer:ByteArray,offset:Int,length:Int)=upstream.read(buffer,offset,length)
    override fun getUri()=upstream.uri
    override fun getResponseHeaders()=upstream.responseHeaders
    override fun close()=upstream.close()
}
