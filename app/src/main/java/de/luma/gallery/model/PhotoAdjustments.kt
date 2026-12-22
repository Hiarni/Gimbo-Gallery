package de.luma.gallery.model

import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage

val HSL_LABELS = listOf(R.string.red, R.string.yellow, R.string.green, R.string.cyan, R.string.blue, R.string.magenta)
data class HslBand(val hue: Float = 0f, val saturation: Float = 0f, val lightness: Float = 0f) {
    init { requireMessage(hue.isFinite() && hue in -45f..45f && saturation.isFinite() && saturation in -1f..1f && lightness.isFinite() && lightness in -1f..1f, R.string.invalid_photo_details) }
    val neutral get() = hue == 0f && saturation == 0f && lightness == 0f
}
data class PhotoHsl(val bands: List<HslBand> = List(6) { HslBand() }) {
    init { requireMessage(bands.size == 6, R.string.invalid_photo_details) }
    val neutral get() = bands.all { it.neutral }
}
const val MASK_SIZE_MIN = .01f / OVERLAY_REACH
const val MASK_SIZE_MAX = OVERLAY_REACH
enum class MaskShape { ELLIPSE, RECTANGLE, FREEHAND, BRUSH, LUMINANCE, COLOR }
data class PhotoMask(val id: String, val shape: MaskShape = MaskShape.ELLIPSE, val x: Float = .5f, val y: Float = .5f,
    val width: Float = .5f, val height: Float = .5f, val feather: Float = .2f, val exposure: Float = 0f, val saturation: Float = 1f, val points: List<MarkupPoint> = emptyList(), val inverted: Boolean = false,
    val rangeStart: Float = 0f, val rangeEnd: Float = 1f, val brushSize: Float = .05f) {
    init { requireMessage(id.isNotBlank() && id.length <= 80 && listOf(x, y, width, height, feather, exposure, saturation).all { it.isFinite() } &&
        x in OVERLAY_MIN..OVERLAY_MAX && y in OVERLAY_MIN..OVERLAY_MAX && width in MASK_SIZE_MIN..MASK_SIZE_MAX && height in MASK_SIZE_MIN..MASK_SIZE_MAX && feather in 0f..1f && exposure in -2f..2f && saturation in 0f..2f, R.string.invalid_mask) }
    init { requireMessage(points.size <= 256 && rangeStart.isFinite() && rangeEnd.isFinite() && rangeStart in 0f..1f && rangeEnd in rangeStart..1f && brushSize.isFinite() && brushSize in .005f.. .25f, R.string.invalid_mask) }
    // Rahmen um die Punkte (Pinsel um den halben Durchmesser größer): außerhalb ist das Gewicht ohne Abstandsrechnung 0
    private val pointBounds by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val pad = if (shape == MaskShape.BRUSH) brushSize / 2 else 0f
        floatArrayOf(points.minOf { it.x } - pad, points.minOf { it.y } - pad, points.maxOf { it.x } + pad, points.maxOf { it.y } + pad)
    }
    // Teilstücke je Höhenstreifen (samt Reichweite): ein Pixel prüft nur die seines Streifens statt aller bis zu 256 Punkte.
    // Jede Kante, die die Zeile schneidet, liegt im Streifen, darum bleibt auch der Innen-Test der Freihandform richtig
    private val segmentReach get() = if (shape == MaskShape.FREEHAND) feather * .05f else brushSize / 2
    private fun segmentEnd(i: Int) = if (shape == MaskShape.FREEHAND) (i + 1) % points.size else minOf(i + 1, points.lastIndex)
    private class SegmentRows(val top: Float, val span: Float, val rows: Array<IntArray>)
    private val segmentRows by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val reach = segmentReach; val count = 64
        val top = points.minOf { it.y } - reach
        val span = ((points.maxOf { it.y } + reach - top) / count).coerceAtLeast(1e-6f)
        val lists = Array(count) { ArrayList<Int>() }
        for (i in points.indices) {
            val a = points[i]; val b = points[segmentEnd(i)]
            val from = ((minOf(a.y, b.y) - reach - top) / span).toInt().coerceIn(0, count - 1)
            val to = ((maxOf(a.y, b.y) + reach - top) / span).toInt().coerceIn(0, count - 1)
            for (row in from..to) lists[row] += i
        }
        SegmentRows(top, span, Array(count) { lists[it].toIntArray() })
    }
    // aspect: Breite/Höhe des Bildes. Pinsel und Freihand-Rand messen in Einheiten der kurzen Seite, sonst wären sie auf 16:9 oval
    fun weight(px: Float, py: Float, pixel: Int = 0, aspect: Float = 1f): Float {
        if (shape == MaskShape.FREEHAND && points.size < 3 || shape == MaskShape.BRUSH && points.isEmpty()) return 0f
        val result = rawWeight(px, py, pixel, aspect)
        return if (inverted) 1f - result else result
    }
    private fun rawWeight(px: Float, py: Float, pixel: Int, aspect: Float): Float {
        if (shape == MaskShape.LUMINANCE || shape == MaskShape.COLOR) {
            val red = (pixel ushr 16 and 255) / 255f; val green = (pixel ushr 8 and 255) / 255f; val blue = (pixel and 255) / 255f
            val value = if (shape == MaskShape.LUMINANCE) .2126f * red + .7152f * green + .0722f * blue else {
                val max = maxOf(red, green, blue); val delta = max - minOf(red, green, blue)
                if (delta == 0f) return 0f
                val hue = when (max) { red -> (green - blue) / delta; green -> (blue - red) / delta + 2f; else -> (red - green) / delta + 4f }
                ((hue / 6f) + 1f) % 1f
            }
            if (value < rangeStart || value > rangeEnd) return 0f
            val edge = minOf(if (rangeStart == 0f) 1f else value - rangeStart, if (rangeEnd == 1f) 1f else rangeEnd - value)
            return if (feather == 0f) 1f else (edge / (feather * .1f)).coerceIn(0f, 1f)
        }
        if (shape == MaskShape.FREEHAND || shape == MaskShape.BRUSH) {
            val tx = (px - x) / width + .5f; val ty = (py - y) / height + .5f
            val box = pointBounds
            if (tx < box[0] || ty < box[1] || tx > box[2] || ty > box[3]) return 0f
            // Maskeneinheiten in Bildpixel umrechnen (Maskenbreite/-höhe und Bildformat), gemessen an der kürzeren Achse: so bleibt
            // der Pinsel rund, auch nachdem Zuschneiden Breite und Höhe der Maske verschieden skaliert hat.
            // Bereichs- und Rechteckfilter bleiben in Maskeneinheiten: der Faktor ist nie kleiner als 1, sie sind also nur großzügiger
            val ratio = aspect * width / height
            val sx = if (ratio >= 1f) ratio else 1f; val sy = if (ratio >= 1f) 1f else 1f / ratio
            fun distance(a: MarkupPoint, b: MarkupPoint): Float {
                val dx = (b.x - a.x) * sx; val dy = (b.y - a.y) * sy; val qx = (tx - a.x) * sx; val qy = (ty - a.y) * sy
                val t = if (dx * dx + dy * dy == 0f) 0f else ((qx * dx + qy * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
                return kotlin.math.hypot(qx - t * dx, qy - t * dy)
            }
            // Nur Teilstücke in Reichweite (Pinselradius, Freihand-Weichzeichnung) brauchen die Abstandsrechnung; weiter entfernte änderten nichts
            val reach = segmentReach
            var nearest = Float.MAX_VALUE; var inside = false
            val index = segmentRows; val row = ((ty - index.top) / index.span).toInt()
            for (i in index.rows.getOrNull(row) ?: IntArray(0)) {
                val a = points[i]; val b = points[segmentEnd(i)]
                if (tx >= minOf(a.x, b.x) - reach && tx <= maxOf(a.x, b.x) + reach && ty >= minOf(a.y, b.y) - reach && ty <= maxOf(a.y, b.y) + reach) nearest = minOf(nearest, distance(a, b))
                if ((a.y > ty) != (b.y > ty) && tx < (b.x - a.x) * (ty - a.y) / (b.y - a.y) + a.x) inside = !inside
            }
            if (shape == MaskShape.FREEHAND) return if (!inside) 0f else if (feather == 0f) 1f else (nearest / (feather * .05f)).coerceIn(0f, 1f)
            val radius = brushSize / 2
            return if (nearest >= radius) 0f else if (feather == 0f) 1f else ((radius - nearest) / (radius * feather)).coerceIn(0f, 1f)
        }
        val dx = kotlin.math.abs(px - x) / (width / 2); val dy = kotlin.math.abs(py - y) / (height / 2)
        val distance = if (shape == MaskShape.ELLIPSE) kotlin.math.sqrt(dx * dx + dy * dy) else maxOf(dx, dy)
        return if (distance >= 1f) 0f else if (feather == 0f || distance <= 1f - feather) 1f else ((1f - distance) / feather).coerceIn(0f, 1f)
    }
}
