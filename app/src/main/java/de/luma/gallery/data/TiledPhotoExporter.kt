package de.luma.gallery.data

import android.content.Context
import android.graphics.*
import androidx.exifinterface.media.ExifInterface
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import java.io.File
import java.io.OutputStream
import kotlin.math.*


// block: Kantenlänge eines Dekodier-Schritts; Tests nehmen kleine Werte, um die Nahtstellen zu prüfen. memory: Höchstgröße einer dekodierten Region in Byte
internal class TiledPhotoExporter(private val context: Context, private val regions: (File) -> PhotoRegions? = { PlatformPhotoRegions.open(it) }, private val block: Int = 1024,
    private val memory: Long = Runtime.getRuntime().maxMemory() / 4) {
    suspend fun render(item: GalleryMedia, recipe: PhotoRecipe, options: PhotoExportOptions, output: OutputStream): Pair<Int,Int> = withContext(Dispatchers.IO) {
        val source=File.createTempFile("luma_tile_source_",".bin",context.cacheDir)
        val files=mutableListOf(source)
        var raster: DiskRaster?=null
        val active=currentCoroutineContext();val check={active.ensureActive()}
        try {
            val input=PhotoEngine.openDemo(context,item) ?: requireNotNull(context.contentResolver.openInputStream(item.uri))
            input.use { stream -> source.outputStream().use { target -> val buffer=ByteArray(65536);while(true){check();val n=stream.read(buffer);if(n<0)break;target.write(buffer,0,n)} } }
            val decoder=runCatching { regions(source) }.getOrNull()
            requireMessage(decoder!=null,R.string.large_format_unsupported)
            val region=requireNotNull(decoder)
            try {
                val exif=runCatching{ExifInterface(source)}.getOrNull()
                // Maßstab am Zuschnitt in voller Auflösung messen: „Lange Seite bis N“ gilt für das Ergebnis
                val turned=((exif?.rotationDegrees ?: 0)/90+recipe.quarterTurns).mod(2)==1
                val full=recipe.cropPixels(if(turned) region.height else region.width,if(turned) region.width else region.height)
                val scale=minOf(1f,options.maxEdge.toFloat()/maxOf(full.width,full.height))
                val matrix=Matrix().apply {
                    setScale(scale,scale)
                    if(exif?.isFlipped==true) postScale(-1f,1f)
                    postRotate((exif?.rotationDegrees ?: 0).toFloat())
                }
                fun normalize(): RectF { val frame=RectF(0f,0f,region.width.toFloat(),region.height.toFloat());matrix.mapRect(frame);matrix.postTranslate(-frame.left,-frame.top);return frame }
                normalize()
                matrix.postRotate((recipe.quarterTurns.mod(4)*90).toFloat());if(recipe.flipHorizontal)matrix.postScale(-1f,1f)
                val frame=normalize();val fw=frame.width().roundToInt().coerceAtLeast(1);val fh=frame.height().roundToInt().coerceAtLeast(1)
                if(recipe.perspectiveX!=0f || recipe.perspectiveY!=0f)matrix.postConcat(PhotoPerspective.matrix(fw,fh,recipe.perspectiveX,recipe.perspectiveY))
                val crop=recipe.cropPixels(fw,fh);matrix.postTranslate(-crop.x.toFloat(),-crop.y.toFloat())
                requireMessage(context.cacheDir.usableSpace>spaceNeeded(crop.width,crop.height,options.format),R.string.storage_unavailable)
                val detail=maxOf(fw,fh)/PhotoEngine.PREVIEW_EDGE;val pad=PhotoEngine.sharpenStep(detail)+1
                val inverse=Matrix();check(matrix.invert(inverse))
                val file=File.createTempFile("luma_tile_",".argb",context.cacheDir);files+=file
                val initial=DiskRaster(file,crop.width,crop.height);raster=initial
                var sample=1;while(sample*2 <= 1/scale)sample*=2
                // JPEG und PNG lassen sich nicht anspringen: jede Region dekodiert ab Bildanfang. Große Blöcke statt 128-px-Kacheln halten das fast linear
                fun source(left:Int,top:Int,right:Int,bottom:Int):Rect {
                    val raw=RectF(left.toFloat(),top.toFloat(),right.toFloat(),bottom.toFloat());inverse.mapRect(raw)
                    return Rect(floor(raw.left).toInt().coerceIn(0,region.width),floor(raw.top).toInt().coerceIn(0,region.height),ceil(raw.right).toInt().coerceIn(0,region.width),ceil(raw.bottom).toInt().coerceIn(0,region.height))
                }
                fun bytes(bounds:Rect)=((bounds.width()+sample-1)/sample).toLong()*((bounds.height()+sample-1)/sample)*4
                // Perspektive dehnt die Quellregion je Block um ein Vielfaches: Blöcke nur so weit verkleinern, bis jede Region unter die Speichergrenze passt
                fun fits(step:Int)=(0 until crop.height step step).all {y->(0 until crop.width step step).all {x->
                    bytes(source(maxOf(0,x-pad),maxOf(0,y-pad),minOf(crop.width,x+step+pad),minOf(crop.height,y+step+pad)))<memory}}
                var step=block
                if(recipe.perspectiveX!=0f || recipe.perspectiveY!=0f) while(step>DiskRaster.TILE && !fits(step)) step=maxOf(DiskRaster.TILE,step/2)
                for(y in 0 until crop.height step step)for(x in 0 until crop.width step step) {
                    check();val w=minOf(step,crop.width-x);val h=minOf(step,crop.height-y)
                    val left=maxOf(0,x-pad);val top=maxOf(0,y-pad);val right=minOf(crop.width,x+w+pad);val bottom=minOf(crop.height,y+h+pad)
                    val bitmap=Bitmap.createBitmap(right-left,bottom-top,Bitmap.Config.ARGB_8888)
                    try {
                        val bounds=source(left,top,right,bottom)
                        if(bounds.width()>0 && bounds.height()>0) {
                            requireMessage(bytes(bounds)<memory, R.string.image_memory_limit)
                            val decoded=requireNotNull(region.decode(bounds,sample))
                            try {
                                val local=Matrix(matrix);local.preTranslate(bounds.left.toFloat(),bounds.top.toFloat());local.preScale(bounds.width().toFloat()/decoded.width,bounds.height().toFloat()/decoded.height);local.postTranslate(-left.toFloat(),-top.toFloat())
                                Canvas(bitmap).drawBitmap(decoded,local,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{colorFilter=PhotoEngine.colorFilter(recipe)})
                            } finally { decoded.recycle() }
                        }
                        PhotoEngine.adjust(bitmap,recipe,check,left,top,crop.width,crop.height,detail)
                        initial.write(bitmap,x,y,x-left,y-top,w,h)
                    } finally {bitmap.recycle()}
                }
            } finally {region.close();source.delete()}
            for(key in recipe.layerKeys()) {
                check();val current=requireNotNull(raster)
                val text=recipe.texts.find{"text:${it.id}"==key};val mark=recipe.markups.find{"mark:${it.id}"==key}
                if(text?.let{!it.visible || it.opacity==0f}==true || mark?.let{!it.visible || it.opacity==0f}==true)continue
                val frame=text?.let{PhotoTextRenderer.bounds(current.width,current.height,it)}
                val blockAverages = mutableMapOf<Long, Int>()
                // Nur betroffene Kacheln lesen, zeichnen und nach target schreiben
                fun paint(target:DiskRaster) {
                    for(y in 0 until current.height step DiskRaster.TILE)for(x in 0 until current.width step DiskRaster.TILE) {
                        check();val w=minOf(DiskRaster.TILE,current.width-x);val h=minOf(DiskRaster.TILE,current.height-y)
                        val hit=if(text!=null) requireNotNull(frame).intersects(x.toFloat(),y.toFloat(),(x+w).toFloat(),(y+h).toFloat()) else mark!=null && DiskPhotoLayers.touches(current.width,current.height,mark,x,y,w,h)
                        if(!hit)continue
                        val tile=current.read(x,y,w,h)
                        try {
                            if(text!=null)PhotoTextRenderer.draw(tile,listOf(text),check,current.width,current.height,x,y)
                            else DiskPhotoLayers.draw(current,tile,requireNotNull(mark),x,y,check,blockAverages)
                            target.write(tile,x,y)
                        } finally {tile.recycle()}
                    }
                }
                // Text und Zeichnungen lesen nur ihre eigene Kachel: direkt hineinschreiben statt die ganze Datei je Ebene zu kopieren (50 MP: 200 MB)
                if(text!=null || mark!!.kind !in listOf(MarkupKind.PIXELATE,MarkupKind.CLONE,MarkupKind.HEAL,MarkupKind.INPAINT)) {paint(current);continue}
                if(mark.kind==MarkupKind.INPAINT) {DiskPhotoLayers.inpaint(current,mark,check);continue}
                // Verpixeln, Klonen und Heilen lesen Nachbarpixel aus dem unveränderten Stand: in eine Kopie schreiben
                val file=File.createTempFile("luma_tile_",".argb",context.cacheDir);files+=file
                val next=DiskRaster(file,current.width,current.height)
                try {
                    current.file.inputStream().use{input->file.outputStream().use{out->val buffer=ByteArray(65536);while(true){check();val n=input.read(buffer);if(n<0)break;out.write(buffer,0,n)}}}
                    paint(next)
                } catch(e: Throwable){next.close();throw e}
                current.close();current.file.delete();raster=next
            }
            val result=requireNotNull(raster)
            if(options.format==PhotoFormat.PNG)RasterEncoders.png(result,output,check) else RasterEncoders.jpeg(result,options.quality,output,check)
            result.width to result.height
        } finally {raster?.close();files.forEach{it.delete()} }
    }
    companion object {
        internal fun spaceNeeded(width: Int,height: Int,format: PhotoFormat): Long { val raster=width.toLong()*height*4;return raster*2+(if(format==PhotoFormat.PNG) raster else raster/4)+(64L shl 20) }
    }
}
