package de.luma.gallery.model

import de.luma.gallery.localization.*
import de.luma.gallery.R
const val PHOTO_TEXT_LIMIT = 12
const val PHOTO_TEXT_LENGTH = 120
const val TEXT_SIZE_MIN = .025f / OVERLAY_REACH
const val TEXT_SIZE_MAX = .2f * OVERLAY_REACH


data class PhotoText(val id: String, val text: String, val x: Float = .5f, val y: Float = .5f,
    val size: Float = .06f, val color: Long = 0xFFFFFFFF, val bold: Boolean = false, val background: Boolean = true, val visible: Boolean = true, val opacity: Float = 1f) {
    init {
        requireMessage(opacity.isFinite() && opacity in 0f..1f, R.string.invalid_layers)
        requireMessage(id.isNotBlank() && id.length <= 80, R.string.invalid_text_object)
        requireMessage(text.isNotBlank() && text.length <= PHOTO_TEXT_LENGTH && text.none { it.isISOControl() && it != '\n' } && text.count { it == '\n' } <= 3, R.string.invalid_text_content)
        requireMessage(x.isFinite() && y.isFinite() && x in OVERLAY_MIN..OVERLAY_MAX && y in OVERLAY_MIN..OVERLAY_MAX && size.isFinite() && size in TEXT_SIZE_MIN..TEXT_SIZE_MAX, R.string.invalid_text_geometry)
        requireMessage(color in 0xFF000000L..0xFFFFFFFFL, R.string.invalid_text_color)
    }

    // Videos kennen keinen Zuschnitt, der Texte hinausschiebt: dort gilt weiter der sichtbare Bereich
    val inFrame get() = x in 0f..1f && y in 0f..1f && size in .025f.. .2f

    /** Ungefähre halbe Breite und Höhe des gezeichneten Rahmens, bezogen auf das Bild (wie PhotoTextRenderer: Schrift am kürzeren Rand, höchstens 90 %). */
    fun halfExtent(frameAspect: Float): Pair<Float, Float> {
        val lines = text.split('\n')
        // Eher zu breit geschätzt: ein knapp sichtbarer Text bleibt lieber, als dass er verschwindet
        val ems = lines.maxOf { line -> line.sumOf { if (it.code >= 0x2E80 || it.isSurrogate()) 1.0 else .75 } }.toFloat()
        val width = ((ems * size + .024f) * minOf(1f, 1f / frameAspect) / 2).coerceAtMost(.45f)
        val height = ((lines.size * 1.25f * size + .024f) * minOf(1f, frameAspect) / 2).coerceAtMost(.45f)
        return width to height
    }
}

fun PhotoRecipe.withText(text: PhotoText) = copy(texts = texts.map { if (it.id == text.id) text else it })
