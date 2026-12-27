package de.luma.gallery.data

import android.graphics.*
import de.luma.gallery.model.*
import kotlin.math.*


object PhotoInpaintRenderer {
    // Lange, dünne Striche (Stromleitung quer übers Bild) stückweise reparieren: die Speichergrenze gilt dem Rechteck um ein Stück,
    // nicht dem um den ganzen Strich, das im Export sonst fast das ganze Bild umfasste. Was in einem Stück passt, bleibt unverändert
    internal fun pieces(mark: PhotoMarkup, frameWidth: Int, frameHeight: Int, budget: Long = (Runtime.getRuntime().maxMemory() * .3 / 40).toLong()): List<PhotoMarkup> {
        val pad = minOf(frameWidth, frameHeight) * mark.width + 16
        fun fits(points: List<MarkupPoint>) = ((points.maxOf { it.x } - points.minOf { it.x }) * frameWidth + pad).toDouble() *
            ((points.maxOf { it.y } - points.minOf { it.y }) * frameHeight + pad) < budget
        val side = sqrt(budget.toDouble()) - pad
        if (mark.points.size < 2 || side <= 2 || fits(mark.points)) return listOf(mark)
        // Lange Teilstrecken unterteilen, damit schon zwei aufeinanderfolgende Punkte sicher in ein Stück passen
        val dense = ArrayList<MarkupPoint>(mark.points.size); dense += mark.points[0]
        mark.points.zipWithNext { a, b ->
            val steps = ceil(hypot((b.x - a.x) * frameWidth, (b.y - a.y) * frameHeight) / (side / 2)).toInt().coerceAtLeast(1)
            for (k in 1..steps) dense += MarkupPoint(a.x + (b.x - a.x) * k / steps, a.y + (b.y - a.y) * k / steps)
        }
        val result = ArrayList<PhotoMarkup>(); var start = 0
        for (i in 1 until dense.size) if (!fits(dense.subList(start, i + 1))) { result += mark.copy(points = dense.subList(start, i).toList()); start = i - 1 }
        result += mark.copy(points = dense.subList(start, dense.size).toList())
        return result
    }
    fun draw(bitmap: Bitmap, mark: PhotoMarkup, check: () -> Unit, frameWidth: Int = bitmap.width, frameHeight: Int = bitmap.height, originX: Int = 0, originY: Int = 0,
             budget: Long = (Runtime.getRuntime().maxMemory() * .3 / 40).toLong()) {
        val all = pieces(mark, frameWidth, frameHeight, budget)
        if (all.size == 1 || mark.opacity >= 1f) return all.forEach { drawPiece(bitmap, it, check, frameWidth, frameHeight, originX, originY) }
        val even = EvenBlend(bitmap.width, mark.opacity) { left, top, width, height, edit ->
            check(); val pixels = IntArray(width * height); bitmap.getPixels(pixels, 0, width, left, top, width, height)
            edit(pixels); bitmap.setPixels(pixels, 0, width, left, top, width, height)
        }
        all.forEach { drawPiece(bitmap, it.copy(opacity = 1f), check, frameWidth, frameHeight, originX, originY, even::add) }
        even.finish()
    }
    /**
     * Strich in Stücken unter 100 % Deckkraft: jedes Stück wird voll repariert und erst mit dem Original gemischt, wenn das nächste gezeichnet ist.
     * Sonst wirkte der Strich an den Stoßstellen doppelt. Gemerkt werden nur die Pixel der letzten zwei Stücke, auch im größten Export
     */
    internal class EvenBlend(private val width: Int, private val opacity: Float, private val edit: (left: Int, top: Int, width: Int, height: Int, (IntArray) -> Unit) -> Unit) {
        private class Piece(val left: Int, val top: Int, val width: Int, val height: Int, val indices: IntArray, val colors: IntArray)
        private var last: Piece? = null
        private val open = java.util.BitSet(); private val done = java.util.BitSet()
        private fun at(left: Int, top: Int, pieceWidth: Int, i: Int) = (top + i / pieceWidth) * width + left + i % pieceWidth
        /** Nach dem Zeichnen eines Stücks: changed sind die geänderten Stellen in seinem Rechteck, original dessen Farben davor. */
        fun add(left: Int, top: Int, width: Int, height: Int, changed: IntArray, original: IntArray) {
            var n = 0; val fresh = IntArray(changed.size)
            for (i in changed) { val at = at(left, top, width, i); if (!open.get(at)) { open.set(at); fresh[n++] = i } }
            val indices = fresh.copyOf(n); val before = last
            last = Piece(left, top, width, height, indices, IntArray(n) { original[indices[it]] })
            before?.let(::mix)
        }
        fun finish() { last?.let(::mix); last = null }
        private fun mix(piece: Piece) = edit(piece.left, piece.top, piece.width, piece.height) { pixels ->
            piece.indices.forEachIndexed { k, i ->
                val at = at(piece.left, piece.top, piece.width, i)
                // Kreuzt der Strich ein fertiges Stück, bleibt dort dessen Ergebnis
                pixels[i] = if (done.get(at)) piece.colors[k] else androidx.core.graphics.ColorUtils.blendARGB(piece.colors[k], pixels[i], opacity)
                done.set(at); open.clear(at)
            }
        }
    }
    internal fun drawPiece(bitmap: Bitmap, mark: PhotoMarkup, check: () -> Unit, frameWidth: Int, frameHeight: Int, originX: Int, originY: Int,
                          onDrawn: ((left: Int, top: Int, width: Int, height: Int, changed: IntArray, original: IntArray) -> Unit)? = null) {
        val radius = maxOf(1f, minOf(frameWidth, frameHeight) * mark.width / 2)
        val left = floor(mark.left * frameWidth - originX - radius - 4).toInt().coerceAtLeast(0)
        val top = floor(mark.top * frameHeight - originY - radius - 4).toInt().coerceAtLeast(0)
        val right = ceil(mark.right * frameWidth - originX + radius + 4).toInt().coerceAtMost(bitmap.width)
        val bottom = ceil(mark.bottom * frameHeight - originY + radius + 4).toInt().coerceAtMost(bitmap.height)
        val width = right - left; val height = bottom - top
        if (width <= 0 || height <= 0) return
        de.luma.gallery.localization.requireMessage(width.toLong() * height * 40 < Runtime.getRuntime().maxMemory() * .3, de.luma.gallery.R.string.repair_region_too_large)
        val selection = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = radius * 2; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; style = Paint.Style.STROKE }
            val canvas = Canvas(selection)
            val path = Path().apply { mark.points.forEachIndexed { i, p -> check(); val x = p.x * frameWidth - originX - left; val y = p.y * frameHeight - originY - top; if (i == 0) moveTo(x,y) else lineTo(x,y) } }
            if (mark.points.size == 1) canvas.drawPoint(mark.points[0].x * frameWidth-originX-left, mark.points[0].y * frameHeight-originY-top, paint) else canvas.drawPath(path, paint)
            val pixels = IntArray(width * height); bitmap.getPixels(pixels, 0, width, left, top, width, height)
            val original = pixels.copyOf(); val mask = BooleanArray(pixels.size); val weights = FloatArray(pixels.size)
            val alphas = java.nio.ByteBuffer.allocate(selection.rowBytes * height).also { selection.copyPixelsToBuffer(it) }.array()
            for (y in 0 until height) { check(); for (x in 0 until width) {
                val index = y * width + x; val alpha = alphas[y * selection.rowBytes + x].toInt() and 255; mask[index] = alpha > 0; weights[index] = alpha / 255f * mark.opacity
            } }
            val pending = mask.copyOf(); val queue = java.util.ArrayDeque<Int>(); val queued = BooleanArray(mask.size)
            fun enqueue(index: Int) { if (index in pending.indices && pending[index] && !queued[index]) { queued[index] = true; queue.add(index) } }
            for (y in 0 until height) for (x in 0 until width) { val i=y*width+x; if (!pending[i]) { if (x>0) enqueue(i-1); if(x+1<width) enqueue(i+1); if(y>0) enqueue(i-width); if(y+1<height) enqueue(i+width) } }
            while (queue.isNotEmpty()) {
                check(); val i=queue.removeFirst(); val x=i%width; val y=i/width
                var sum=0.0; val color=DoubleArray(3)
                for (dy in -3..3) for(dx in -3..3) {
                    val nx=x+dx; val ny=y+dy
                    if(nx !in 0 until width || ny !in 0 until height || dx==0 && dy==0) continue
                    val n=ny*width+nx; if(pending[n] || Color.alpha(pixels[n])==0) continue
                    val weight=1.0/(dx*dx+dy*dy); sum+=weight
                    color[0]+=Color.red(pixels[n])*weight; color[1]+=Color.green(pixels[n])*weight; color[2]+=Color.blue(pixels[n])*weight
                }
                if(sum==0.0) continue
                pixels[i]=Color.argb(Color.alpha(original[i]), (color[0]/sum).roundToInt(), (color[1]/sum).roundToInt(), (color[2]/sum).roundToInt()); pending[i]=false
                if(x>0) enqueue(i-1); if(x+1<width) enqueue(i+1); if(y>0) enqueue(i-width); if(y+1<height) enqueue(i+width)
            }

            for(i in pixels.indices) if(mask[i] && !pending[i]) pixels[i]=androidx.core.graphics.ColorUtils.blendARGB(original[i], pixels[i], weights[i])
            bitmap.setPixels(pixels, 0, width, left, top, width, height)
            onDrawn?.let { drawn -> val changed = IntArray(mask.indices.count { mask[it] && !pending[it] }); var n = 0
                for (i in mask.indices) if (mask[i] && !pending[i]) changed[n++] = i
                drawn(left, top, width, height, changed, original) }
        } finally { selection.recycle() }
    }
}
