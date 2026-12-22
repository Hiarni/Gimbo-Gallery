package de.luma.gallery.data

import android.graphics.*
import androidx.core.graphics.ColorUtils
import de.luma.gallery.model.*
import kotlin.math.*


object PhotoRetouchRenderer {
    internal class Stroke(private val mark: PhotoMarkup, private val frameWidth: Int, private val frameHeight: Int, private val sample: (Int, Int) -> Int,
        private val delta: IntArray = if (mark.kind == MarkupKind.HEAL) healDelta(mark, frameWidth, frameHeight, sample) else IntArray(3)) {
        val radius = radius(mark, frameWidth, frameHeight)
        // Nach dem Zuschnitt kann die Musterstelle außerhalb liegen: gelesen wird am nächsten Bildrand, das Rezept behält den Wert
        private val offsetX = ((mark.sample.x.coerceIn(0f, 1f) - mark.points.first().x) * frameWidth).roundToInt()
        private val offsetY = ((mark.sample.y.coerceIn(0f, 1f) - mark.points.first().y) * frameHeight).roundToInt()
        private val xs = FloatArray(mark.points.size) { mark.points[it].x * frameWidth }
        private val ys = FloatArray(mark.points.size) { mark.points[it].y * frameHeight }
        val left = floor(mark.left * frameWidth - radius).toInt().coerceIn(0, frameWidth)
        val top = floor(mark.top * frameHeight - radius).toInt().coerceIn(0, frameHeight)
        val right = ceil(mark.right * frameWidth + radius).toInt().coerceIn(left, frameWidth)
        val bottom = ceil(mark.bottom * frameHeight + radius).toInt().coerceIn(top, frameHeight)
        fun weight(gx: Int, gy: Int): Float {
            val px = gx + .5f; val py = gy + .5f; var distance = Float.MAX_VALUE
            for (i in xs.indices) {
                val j = minOf(i + 1, xs.lastIndex)
                // Teilstück weiter als der Radius entfernt: kann nicht näher liegen, die teure Rechnung entfällt (lange Striche: bis zu 256 Stücke je Pixel)
                if (px < minOf(xs[i], xs[j]) - radius || px > maxOf(xs[i], xs[j]) + radius || py < minOf(ys[i], ys[j]) - radius || py > maxOf(ys[i], ys[j]) + radius) continue
                val dx = xs[j] - xs[i]; val dy = ys[j] - ys[i]
                val t = if (dx * dx + dy * dy == 0f) 0f else (((px - xs[i]) * dx + (py - ys[i]) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
                distance = minOf(distance, hypot(px - xs[i] - t * dx, py - ys[i] - t * dy))
            }
            if (distance >= radius) return 0f
            return mark.opacity * (if (mark.kind == MarkupKind.HEAL) (radius - distance) / (radius * .2f) else radius - distance).coerceIn(0f, 1f)
        }
        fun apply(row: IntArray, offset: Int, count: Int, gx: Int, gy: Int) {
            if (gy !in top until bottom) return
            for (i in maxOf(0, left - gx) until minOf(count, right - gx)) {
                val weight = weight(gx + i, gy); if (weight <= 0f) continue
                val p = sample((gx + i + offsetX).coerceIn(0, frameWidth - 1), (gy + offsetY).coerceIn(0, frameHeight - 1))
                val color = Color.argb(Color.alpha(p), (Color.red(p) + delta[0]).coerceIn(0, 255), (Color.green(p) + delta[1]).coerceIn(0, 255), (Color.blue(p) + delta[2]).coerceIn(0, 255))
                row[offset + i] = ColorUtils.blendARGB(row[offset + i], color, weight)
            }
        }
    }
    internal fun radius(mark: PhotoMarkup, frameWidth: Int, frameHeight: Int) = maxOf(1f, minOf(frameWidth, frameHeight) * mark.width / 2)
    internal fun healDelta(mark: PhotoMarkup, frameWidth: Int, frameHeight: Int, sample: (Int, Int) -> Int): IntArray {
        val r = maxOf(2, radius(mark, frameWidth, frameHeight).roundToInt()); val step = maxOf(1, r / 16)
        fun average(x: Float, y: Float): IntArray {
            val sums = LongArray(3); var count = 0L
            for (py in (y.toInt() - r).coerceAtLeast(0)..(y.toInt() + r).coerceAtMost(frameHeight - 1) step step)
                for (px in (x.toInt() - r).coerceAtLeast(0)..(x.toInt() + r).coerceAtMost(frameWidth - 1) step step) {
                    val pixel = sample(px, py)
                    if (Color.alpha(pixel) > 0) { sums[0] += Color.red(pixel); sums[1] += Color.green(pixel); sums[2] += Color.blue(pixel); count++ }
                }
            return IntArray(3) { (sums[it] / count.coerceAtLeast(1)).toInt() }
        }
        // Beide Stellen aufs Bild begrenzt, sonst wäre der Mittelwert leer (0) und die Korrektur ein grauer Fleck
        val start = mark.points.first()
        val from = average(mark.sample.x.coerceIn(0f, 1f) * frameWidth, mark.sample.y.coerceIn(0f, 1f) * frameHeight)
        val to = average(start.x.coerceIn(0f, 1f) * frameWidth, start.y.coerceIn(0f, 1f) * frameHeight)
        return IntArray(3) { to[it] - from[it] }
    }
    fun draw(bitmap: Bitmap, mark: PhotoMarkup, check: () -> Unit) {
        val source = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        try {
            val width = bitmap.width; val line = IntArray(width); var cached = -1
            val stroke = Stroke(mark, width, bitmap.height, { x, y -> if (y != cached) { source.getPixels(line, 0, width, 0, y, width, 1); cached = y }; line[x] })
            val row = IntArray(stroke.right - stroke.left); if (row.isEmpty()) return
            for (y in stroke.top until stroke.bottom) {
                check(); bitmap.getPixels(row, 0, row.size, stroke.left, y, row.size, 1)
                stroke.apply(row, 0, row.size, stroke.left, y)
                bitmap.setPixels(row, 0, row.size, stroke.left, y, row.size, 1)
            }
        } finally { source.recycle() }
    }
}
