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
        if (all.size == 1) { drawPiece(bitmap, mark, check, frameWidth, frameHeight, originX, originY); return }
        Repair(mark, bitmap.width) { left, top, width, height, edit ->
            check(); val pixels = IntArray(width * height); bitmap.getPixels(pixels, 0, width, left, top, width, height)
            edit(pixels); bitmap.setPixels(pixels, 0, width, left, top, width, height)
        }.use { repair -> repair.run(all) { drawPiece(bitmap, it, check, frameWidth, frameHeight, originX, originY, repair) } }
    }
    /**
     * Strich in Stücken: was vom ganzen Strich noch nicht repariert ist, gilt keinem Stück als Umgebung, sonst füllte es aus dem Objekt, das weg soll.
     * Repariert wird mit voller Stärke; Deckkraft und weicher Rand kommen erst am Ende dazu, sonst wirkten sie an Stoßstellen und Kreuzungen doppelt.
     * spill: Zwischenablage der Originalfarben im großen Export, dort wären sie im Speicher zu groß
     */
    internal class Repair(val whole: PhotoMarkup, private val width: Int, spill: java.io.File? = null,
        private val edit: (left: Int, top: Int, width: Int, height: Int, (IntArray) -> Unit) -> Unit) : AutoCloseable {
        private class Piece(val left: Int, val top: Int, val width: Int, val height: Int, val data: ByteArray?)
        private val pieces = ArrayList<Piece>()
        private val repaired = java.util.BitSet()
        private var count = 0L
        private val store = spill?.let { java.io.RandomAccessFile(it, "rw") }
        fun isRepaired(x: Int, y: Int) = repaired.get(y * width + x)
        /** draw liefert, wie viele Stellen des Stücks noch keine Umgebung hatten: die kommen dran, sobald ihre Nachbarn fertig sind. */
        fun run(all: List<PhotoMarkup>, draw: (PhotoMarkup) -> Int) {
            var open = all
            while (open.isNotEmpty()) { val before = count; open = open.filter { draw(it) > 0 }; if (count == before) break }
            finish()
        }
        /** changed: reparierte Stellen im Rechteck, original dessen Farben davor, alphas die Deckung des ganzen Strichs. */
        fun add(left: Int, top: Int, width: Int, height: Int, changed: IntArray, original: IntArray, alphas: ByteArray) {
            count += changed.size
            for (i in changed) repaired.set((top + i / width) * this.width + left + i % width)
            // Voll deckende Stellen brauchen das Original nicht mehr
            val mixed = if (whole.opacity < 1f) changed else changed.filter { alphas[it] != (-1).toByte() }.toIntArray()
            if (mixed.isEmpty()) return
            val bits = java.util.BitSet(width * height).apply { mixed.forEach(::set) }.toByteArray()
            val data = java.nio.ByteBuffer.allocate(8 + bits.size + mixed.size * 5).putInt(bits.size).put(bits).putInt(mixed.size)
            for (i in mixed) data.putInt(original[i]); for (i in mixed) data.put(alphas[i])
            store?.run { writeInt(data.capacity()); write(data.array()) }
            pieces += Piece(left, top, width, height, if (store == null) data.array() else null)
        }
        private fun finish() {
            store?.seek(0)
            pieces.forEach { piece ->
                val data = java.nio.ByteBuffer.wrap(piece.data ?: ByteArray(store!!.readInt()).also(store::readFully))
                val fresh = java.util.BitSet.valueOf(ByteArray(data.getInt()).also(data::get)); val n = data.getInt(); val colors = data.position()
                edit(piece.left, piece.top, piece.width, piece.height) { pixels ->
                    var i = fresh.nextSetBit(0); var k = 0
                    while (i >= 0) {
                        val weight = (data.get(colors + n * 4 + k).toInt() and 255) / 255f * whole.opacity
                        pixels[i] = androidx.core.graphics.ColorUtils.blendARGB(data.getInt(colors + k * 4), pixels[i], weight); k++; i = fresh.nextSetBit(i + 1)
                    }
                }
            }
        }
        override fun close() { store?.close() }
    }
    /** baseX/baseY: Lage der Bitmap im Raster von repair. Liefert, wie viele Stellen offen blieben, weil ihnen noch jede Umgebung fehlt. */
    internal fun drawPiece(bitmap: Bitmap, mark: PhotoMarkup, check: () -> Unit, frameWidth: Int, frameHeight: Int, originX: Int, originY: Int,
                          repair: Repair? = null, baseX: Int = 0, baseY: Int = 0): Int {
        val radius = maxOf(1f, minOf(frameWidth, frameHeight) * mark.width / 2)
        val left = floor(mark.left * frameWidth - originX - radius - 4).toInt().coerceAtLeast(0)
        val top = floor(mark.top * frameHeight - originY - radius - 4).toInt().coerceAtLeast(0)
        val right = ceil(mark.right * frameWidth - originX + radius + 4).toInt().coerceAtMost(bitmap.width)
        val bottom = ceil(mark.bottom * frameHeight - originY + radius + 4).toInt().coerceAtMost(bitmap.height)
        val width = right - left; val height = bottom - top
        if (width <= 0 || height <= 0) return 0
        de.luma.gallery.localization.requireMessage(width.toLong() * height * 40 < Runtime.getRuntime().maxMemory() * .3, de.luma.gallery.R.string.repair_region_too_large)
        fun coverage(mark: PhotoMarkup): ByteArray {
            val selection = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
            try {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = radius * 2; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; style = Paint.Style.STROKE }
                val canvas = Canvas(selection)
                val path = Path().apply { mark.points.forEachIndexed { i, p -> check(); val x = p.x * frameWidth - originX - left; val y = p.y * frameHeight - originY - top; if (i == 0) moveTo(x,y) else lineTo(x,y) } }
                if (mark.points.size == 1) canvas.drawPoint(mark.points[0].x * frameWidth-originX-left, mark.points[0].y * frameHeight-originY-top, paint) else canvas.drawPath(path, paint)
                val rows = java.nio.ByteBuffer.allocate(selection.rowBytes * height).also { selection.copyPixelsToBuffer(it) }.array()
                return if (selection.rowBytes == width) rows else ByteArray(width * height).also { for (y in 0 until height) rows.copyInto(it, y * width, y * selection.rowBytes, y * selection.rowBytes + width) }
            } finally { selection.recycle() }
        }
        val pixels = IntArray(width * height); bitmap.getPixels(pixels, 0, width, left, top, width, height)
        val original = pixels.copyOf(); val mask = BooleanArray(pixels.size)
        val piece = coverage(mark); val alphas = if (repair == null) piece else coverage(repair.whole)
        val pending = BooleanArray(pixels.size)
        for (y in 0 until height) { check(); for (x in 0 until width) {
            val index = y * width + x; pending[index] = alphas[index] != 0.toByte() && repair?.isRepaired(baseX + left + x, baseY + top + y) != true
            mask[index] = pending[index] && piece[index] != 0.toByte()
        } }
        val queue = java.util.ArrayDeque<Int>(); val queued = BooleanArray(mask.size)
        fun enqueue(index: Int) { if (index in pending.indices && mask[index] && pending[index] && !queued[index]) { queued[index] = true; queue.add(index) } }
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

        if (repair == null) for(i in pixels.indices) if(mask[i] && !pending[i]) pixels[i]=androidx.core.graphics.ColorUtils.blendARGB(original[i], pixels[i], (alphas[i].toInt() and 255) / 255f * mark.opacity)
        bitmap.setPixels(pixels, 0, width, left, top, width, height)
        repair?.let { val changed = IntArray(mask.indices.count { i -> mask[i] && !pending[i] }); var n = 0
            for (i in mask.indices) if (mask[i] && !pending[i]) changed[n++] = i
            it.add(baseX + left, baseY + top, width, height, changed, original, alphas) }
        return pixels.indices.count { mask[it] && pending[it] }
    }
}
