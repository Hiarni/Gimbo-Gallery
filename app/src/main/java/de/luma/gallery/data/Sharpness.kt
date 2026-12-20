package de.luma.gallery.data

import android.content.Context
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.*

// Schärfe als Varianz des Laplace-Filters auf einer verkleinerten Graustufen-Version; höher = schärfer
object Sharpness {
    const val BLURRY = 60.0
    // Messwerte für diese Sitzung; Schlüssel mit Änderungszeit und Größe, damit ein bearbeitetes Foto neu gemessen wird
    private val cache=android.util.LruCache<String,Double>(4096)
    suspend fun cachedScore(context:Context,media:GalleryMedia):Double? {
        val key="${media.id}:${media.dateModified}:${media.size}"
        return cache.get(key) ?: score(context,media)?.also {cache.put(key,it)}
    }
    suspend fun score(context:Context,media:GalleryMedia):Double? = withContext(Dispatchers.IO) {
        try {
            val image=PhotoEngine.decode(context,media.uri,512)
            try {val pixels=IntArray(image.width*image.height);image.getPixels(pixels,0,image.width,0,0,image.width,image.height);score(pixels,image.width,image.height)}
            finally {image.recycle()}
        } catch(error:Exception) {if(error is CancellationException) throw error;null}
    }
    fun score(pixels:IntArray,width:Int,height:Int):Double {
        if(width<3 || height<3) return 0.0
        val gray=DoubleArray(pixels.size) {val p=pixels[it];((p shr 16 and 255)*.299+(p shr 8 and 255)*.587+(p and 255)*.114)}
        var sum=0.0;var squares=0.0;var count=0
        for(y in 1 until height-1) for(x in 1 until width-1) {
            val i=y*width+x
            val value=gray[i-1]+gray[i+1]+gray[i-width]+gray[i+width]-4*gray[i]
            sum+=value;squares+=value*value;count++
        }
        val mean=sum/count;return squares/count-mean*mean
    }
}
