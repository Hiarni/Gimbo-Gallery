package de.luma.gallery.model

import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage

// Nach dem Zuschneiden ragen Objekte über den Bildrand: der kleinste Zuschnitt (5 %) vergrößert bis zum 20-Fachen.
// Lage und Größe bleiben deshalb in diesem Rahmen erhalten, damit Aufweiten sie unverändert zurückbringt
const val OVERLAY_REACH = 20f
const val OVERLAY_MIN = 1f - OVERLAY_REACH
const val OVERLAY_MAX = OVERLAY_REACH

const val PHOTO_MARKUP_LIMIT = 32
const val PHOTO_MARKUP_POINTS = 256
const val MARKUP_WIDTH_MIN = .002f / OVERLAY_REACH
const val MARKUP_WIDTH_MAX = .1f * OVERLAY_REACH
const val MARKUP_BLOCK_MIN = .01f / OVERLAY_REACH
const val MARKUP_BLOCK_MAX = .2f * OVERLAY_REACH

enum class MarkupKind(val labelRes: Int) {
    BRUSH(R.string.markup_brush), INPAINT(R.string.inpaint_brush), CLONE(R.string.clone_brush), HEAL(R.string.heal_brush), RECTANGLE(R.string.markup_rectangle), ELLIPSE(R.string.markup_ellipse),
    ARROW(R.string.markup_arrow), PIXELATE(R.string.markup_pixelate), COVER(R.string.markup_cover)
}

data class MarkupPoint(val x: Float, val y: Float) {
    init { requireMessage(x.isFinite() && y.isFinite() && x in OVERLAY_MIN..OVERLAY_MAX && y in OVERLAY_MIN..OVERLAY_MAX, R.string.invalid_markup) }
}


data class PhotoMarkup(val id: String, val kind: MarkupKind,
    val points: List<MarkupPoint> = listOf(MarkupPoint(.3f, .3f), MarkupPoint(.7f, .7f)),
    val color: Long = 0xFFFF5252L, val width: Float = .015f, val filled: Boolean = false,
    val blockSize: Float = .04f, val visible: Boolean = true, val opacity: Float = 1f, val sample: MarkupPoint = MarkupPoint(.5f, .5f)) {
    init {
        requireMessage(opacity.isFinite() && opacity in 0f..1f, R.string.invalid_layers)
        requireMessage(id.isNotBlank() && id.length <= 80 && points.isNotEmpty() && points.size <= PHOTO_MARKUP_POINTS,
            R.string.invalid_markup)
        requireMessage(kind in listOf(MarkupKind.BRUSH, MarkupKind.CLONE, MarkupKind.HEAL, MarkupKind.INPAINT) || points.size == 2, R.string.invalid_markup)
        requireMessage(color in 0xFF000000L..0xFFFFFFFFL && width.isFinite() && width in MARKUP_WIDTH_MIN..MARKUP_WIDTH_MAX &&
            blockSize.isFinite() && blockSize in MARKUP_BLOCK_MIN..MARKUP_BLOCK_MAX, R.string.invalid_markup)
    }
    // Neue Markierung im Stil der letzten, aber immer sichtbar: eine unter „Ebenen“ ausgeblendete Vorlage ließe jeden neuen Strich verschwinden
    fun next(id: String, points: List<MarkupPoint>) = copy(id = id, points = points, visible = true, opacity = if (opacity > 0f) opacity else 1f)
    // Zu klein, um eine gewollte Markierung zu sein; ein gerader Pfeil hat in einer Richtung kaum Ausdehnung
    val tiny: Boolean get() { val wide = right - left >= .005f; val high = bottom - top >= .005f
        return !stroke && if (kind == MarkupKind.ARROW) !wide && !high else !wide || !high }
    val stroke get() = kind in listOf(MarkupKind.BRUSH, MarkupKind.CLONE, MarkupKind.HEAL, MarkupKind.INPAINT)
    val left get() = points.minOf { it.x }
    val top get() = points.minOf { it.y }
    val right get() = points.maxOf { it.x }
    val bottom get() = points.maxOf { it.y }
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2

    // Ragt das Objekt schon über den Rand, darf es nicht weiter hinaus, springt aber auch nicht beim ersten Ziehen ins Bild
    fun moved(dx: Float, dy: Float): PhotoMarkup {
        val x = dx.coerceIn(minOf(-left, 1f - right, 0f), maxOf(-left, 1f - right, 0f))
        val y = dy.coerceIn(minOf(-top, 1f - bottom, 0f), maxOf(-top, 1f - bottom, 0f))
        return copy(points = points.map { MarkupPoint((it.x + x).coerceIn(OVERLAY_MIN, OVERLAY_MAX), (it.y + y).coerceIn(OVERLAY_MIN, OVERLAY_MAX)) })
    }
    fun resized(width: Float, height: Float): PhotoMarkup {
        requireMessage(!stroke && width.isFinite() && height.isFinite(), R.string.invalid_markup)
        // Ein gerader Pfeil bleibt gerade
        val least = if (kind == MarkupKind.ARROW) 0f else .01f
        val w = width.coerceIn(least, 1f); val h = height.coerceIn(least, 1f)
        // Wie moved(): im Bild bleibt im Bild, was schon hinausragt, springt nicht hinein und wächst nicht weiter hinaus
        fun start(center: Float, size: Float, low: Float, high: Float): Float {
            val min = minOf(0f, low); val max = maxOf(1f, high) - size
            return if (min <= max) (center - size / 2).coerceIn(min, max) else center - size / 2
        }
        val x = start(centerX, w, left, right); val y = start(centerY, h, top, bottom)
        fun reach(value: Float) = value.coerceIn(OVERLAY_MIN, OVERLAY_MAX)
        // Reihenfolge je Achse behalten: ein Pfeil zeigt vom ersten zum letzten Punkt
        val across = listOf(reach(x), reach(x + w)).let { if (points.first().x > points.last().x) it.reversed() else it }
        val down = listOf(reach(y), reach(y + h)).let { if (points.first().y > points.last().y) it.reversed() else it }
        return copy(points = listOf(MarkupPoint(across[0], down[0]), MarkupPoint(across[1], down[1])))
    }
}

fun PhotoRecipe.withMarkup(markup: PhotoMarkup) = copy(markups = markups.map { if (it.id == markup.id) markup else it })
