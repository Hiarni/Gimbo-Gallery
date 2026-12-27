package de.luma.gallery.data

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.*
import kotlin.math.*

internal object DiskPhotoLayers {
    fun touches(width: Int,height: Int,mark: PhotoMarkup,left: Int,top: Int,w: Int,h: Int): Boolean {
        val padding = minOf(width, height) * maxOf(mark.width * 4, .08f)
        return !(left + w < mark.left * width - padding || left > mark.right * width + padding || top + h < mark.top * height - padding || top > mark.bottom * height + padding)
    }
    fun draw(source: DiskRaster,tile: Bitmap,mark: PhotoMarkup,left: Int,top: Int,check: ()->Unit, averages: MutableMap<Long, Int> = mutableMapOf()) {
        if (!touches(source.width,source.height,mark,left,top,tile.width,tile.height)) return
        if(mark.kind !in listOf(MarkupKind.PIXELATE,MarkupKind.CLONE,MarkupKind.HEAL)) {
            PhotoMarkupRenderer.draw(tile,listOf(mark),check,source.width,source.height,left,top);return
        }
        if(mark.kind!=MarkupKind.PIXELATE) {
            val delta=if(mark.kind==MarkupKind.HEAL) {
                if(Long.MIN_VALUE !in averages) PhotoRetouchRenderer.healDelta(mark,source.width,source.height,source::pixel).forEachIndexed{i,v->averages[Long.MIN_VALUE+i]=v}
                IntArray(3){averages.getValue(Long.MIN_VALUE+it)}
            } else IntArray(3)
            val stroke=PhotoRetouchRenderer.Stroke(mark,source.width,source.height,source::pixel,delta)
            val line=IntArray(tile.width)
            for(y in 0 until tile.height) {check();tile.getPixels(line,0,line.size,0,y,line.size,1);stroke.apply(line,0,line.size,left,top+y);tile.setPixels(line,0,line.size,0,y,line.size,1)}
            return
        }
        val block=maxOf(1,(minOf(source.width,source.height)*mark.blockSize).roundToInt())
        // Wie PhotoMarkupRenderer: Raster beginnt am sichtbaren Rand, auch wenn das Objekt nach dem Zuschnitt hinausragt
        val ml=floor(mark.left*source.width).toInt().coerceIn(0,source.width);val mt=floor(mark.top*source.height).toInt().coerceIn(0,source.height)
        val mr=ceil(mark.right*source.width).toInt().coerceIn(ml,source.width);val mb=ceil(mark.bottom*source.height).toInt().coerceIn(mt,source.height)
        val row=IntArray(tile.width)
        for(y in 0 until tile.height) {
            check();tile.getPixels(row,0,row.size,0,y,row.size,1)
            for(x in row.indices) {
                val gx=left+x;val gy=top+y
                if(gx !in ml until mr || gy !in mt until mb)continue
                val bx=ml+(gx-ml)/block*block;val by=mt+(gy-mt)/block*block
                val key=(by.toLong() shl 32) or bx.toLong()
                val color=averages.getOrPut(key) {
                    val endX=minOf(mr,bx+block,source.width);val endY=minOf(mb,by+block,source.height)
                    var a=0L;var r=0L;var g=0L;var b=0L;var n=0
                    for(py in by.coerceAtLeast(0) until endY) {check();for(p in source.row(py,bx.coerceAtLeast(0),(endX-bx.coerceAtLeast(0)).coerceAtLeast(0))){val alpha=Color.alpha(p);a+=alpha;r+=Color.red(p)*alpha;g+=Color.green(p)*alpha;b+=Color.blue(p)*alpha;n++}}
                    Color.argb((a/n.coerceAtLeast(1)).toInt(),(r/a.coerceAtLeast(1)).toInt(),(g/a.coerceAtLeast(1)).toInt(),(b/a.coerceAtLeast(1)).toInt())
                }
                row[x]=ColorUtils.blendARGB(row[x],color,mark.opacity)
            }
            tile.setPixels(row,0,row.size,0,y,row.size,1)
        }
    }
    // Stückweise aus dem Ziel (Kopie des Stands) lesen und zurückschreiben: so baut jedes Stück auf dem vorigen auf wie im Speicher
    // Liest und schreibt nur den Bereich um jedes Stück, wie die Vollbild-Fassung in einer Bitmap: braucht keine Kopie des ganzen Rasters
    fun inpaint(target: DiskRaster,whole: PhotoMarkup,check: ()->Unit,budget: Long=(Runtime.getRuntime().maxMemory()*.3/40).toLong()) { val source=target
        val pieces=PhotoInpaintRenderer.pieces(whole,source.width,source.height,budget)
        val even=if(pieces.size>1 && whole.opacity<1f) PhotoInpaintRenderer.EvenBlend(source.width,whole.opacity) { left,top,width,height,edit ->
            check();val region=target.read(left,top,width,height)
            try {val pixels=IntArray(width*height);region.getPixels(pixels,0,width,0,0,width,height);edit(pixels);region.setPixels(pixels,0,width,0,0,width,height);target.write(region,left,top)} finally {region.recycle()}
        } else null
        pieces.forEach { mark ->
        val radius=minOf(source.width,source.height)*mark.width/2+5
        val left=floor(mark.left*source.width-radius).toInt().coerceAtLeast(0);val top=floor(mark.top*source.height-radius).toInt().coerceAtLeast(0)
        val right=ceil(mark.right*source.width+radius).toInt().coerceAtMost(source.width);val bottom=ceil(mark.bottom*source.height+radius).toInt().coerceAtMost(source.height)
        requireMessage((right-left).toLong()*(bottom-top)*40 < Runtime.getRuntime().maxMemory()*.3,R.string.repair_region_too_large)
        if(right<=left || bottom<=top)return@forEach
        val region=target.read(left,top,right-left,bottom-top)
        try {
            if(even==null) {PhotoInpaintRenderer.drawPiece(region,mark,check,source.width,source.height,left,top);target.write(region,left,top)}
            else {
                // Erst zurückschreiben, dann mischen: gemischt wird im Ziel
                var drawn: (()->Unit)?=null
                PhotoInpaintRenderer.drawPiece(region,mark.copy(opacity=1f),check,source.width,source.height,left,top) {l,t,w,h,changed,original->drawn={even.add(left+l,top+t,w,h,changed,original)}}
                target.write(region,left,top);drawn?.invoke()
            }
        } finally {region.recycle()}
        }
        even?.finish()
    }
}
