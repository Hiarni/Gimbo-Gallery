package de.luma.gallery.model

import de.luma.gallery.R
import kotlin.math.roundToInt


data class CropBounds(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    init {
        require(listOf(left, top, right, bottom).all { it.isFinite() })
        require(left >= 0 && top >= 0 && right <= 1 && bottom <= 1 && right > left && bottom > top)
    }
    val width get() = right - left
    val height get() = bottom - top

    fun move(dx: Float, dy: Float): CropBounds {
        val x = dx.coerceIn(-left, 1 - right)
        val y = dy.coerceIn(-top, 1 - bottom)
        return CropBounds((left + x).coerceAtLeast(0f), (top + y).coerceAtLeast(0f),
            (right + x).coerceAtMost(1f), (bottom + y).coerceAtMost(1f))
    }


    fun resize(corner: CropCorner, dx: Float, dy: Float, lockRatio: Boolean): CropBounds {
        val horizontal = if (corner.left) -dx else dx
        val vertical = if (corner.top) -dy else dy
        val maxWidth = if (corner.left) right else 1 - left
        val maxHeight = if (corner.top) bottom else 1 - top
        val w: Float
        val h: Float
        if (lockRatio) {
            val ratio = width / height
            val delta = (horizontal + vertical / ratio) / (1 + 1 / (ratio * ratio))
            val maximum = minOf(maxWidth, maxHeight * ratio)
            w = (width + delta).coerceIn(minOf(.05f, maximum), maximum)
            h = w / ratio
        } else {
            w = (width + horizontal).coerceIn(minOf(.05f, maxWidth), maxWidth)
            h = (height + vertical).coerceIn(minOf(.05f, maxHeight), maxHeight)
        }
        return CropBounds(if (corner.left) (right - w).coerceAtLeast(0f) else left,
            if (corner.top) (bottom - h).coerceAtLeast(0f) else top,
            if (corner.left) right else (left + w).coerceAtMost(1f),
            if (corner.top) bottom else (top + h).coerceAtMost(1f))
    }

    fun pixels(imageWidth: Int, imageHeight: Int): PixelCrop {
        require(imageWidth > 0 && imageHeight > 0)
        val x = (left * imageWidth).roundToInt().coerceIn(0, imageWidth - 1)
        val y = (top * imageHeight).roundToInt().coerceIn(0, imageHeight - 1)
        val endX = (right * imageWidth).roundToInt().coerceIn(x + 1, imageWidth)
        val endY = (bottom * imageHeight).roundToInt().coerceIn(y + 1, imageHeight)
        return PixelCrop(x, y, endX - x, endY - y)
    }

    fun withSize(newWidth: Float, newHeight: Float): CropBounds {
        val w = newWidth.coerceIn(.000001f, 1f)
        val h = newHeight.coerceIn(.000001f, 1f)
        val x = ((left + right - w) / 2).coerceIn(0f, 1 - w)
        val y = ((top + bottom - h) / 2).coerceIn(0f, 1 - h)
        return CropBounds(x, y, (x + w).coerceAtMost(1f), (y + h).coerceAtMost(1f))
    }

    fun mirror() = CropBounds(1 - right, top, 1 - left, bottom)
    fun rotateClockwise() = CropBounds(1 - bottom, left, 1 - top, right)

    companion object {
        fun centered(imageAspect: Float, ratio: Float?): CropBounds {
            require(imageAspect.isFinite() && imageAspect > 0)
            if (ratio == null) return CropBounds()
            require(ratio.isFinite() && ratio > 0)
            val w = minOf(1f, ratio / imageAspect)
            val h = minOf(1f, imageAspect / ratio)
            return CropBounds((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2)
        }
    }
}

enum class CropCorner(val left: Boolean, val top: Boolean) {
    TOP_LEFT(true, true), TOP_RIGHT(false, true), BOTTOM_LEFT(true, false), BOTTOM_RIGHT(false, false)
}
data class PixelCrop(val x: Int, val y: Int, val width: Int, val height: Int)

fun PhotoRecipe.boundsFor(imageAspect: Float) = cropBounds ?: CropBounds.centered(imageAspect, cropRatio)
// Pixelausschnitt beim Rendern: festes Verhältnis exakt einhalten, auch wenn die Ränder aus der kleinen Vorschau stammen
fun PhotoRecipe.cropPixels(width: Int, height: Int): PixelCrop {
    val crop = boundsFor(width.toFloat() / height).pixels(width, height)
    return cropRatio?.let { crop.snapped(it) } ?: crop
}
// Die zu lange Seite mittig auf round(andere Seite × Verhältnis) kürzen, nie über den Ausschnitt hinaus
fun PixelCrop.snapped(ratio: Float): PixelCrop {
    val w = (height * ratio).roundToInt().coerceIn(1, width)
    if (w < width) return PixelCrop(x + (width - w) / 2, y, w, height)
    val h = (width / ratio).roundToInt().coerceIn(1, height)
    return PixelCrop(x, y + (height - h) / 2, width, h)
}
private fun PhotoRecipe.overlaysMapped(swap: Boolean, map: (MarkupPoint) -> MarkupPoint) = copy(
    markups = markups.map { it.copy(points = it.points.map(map), sample = map(it.sample)) },
    texts = texts.map { val p = map(MarkupPoint(it.x, it.y)); it.copy(x = p.x, y = p.y) },
    masks = masks.map { val p = map(MarkupPoint(it.x, it.y)); it.copy(x = p.x, y = p.y, width = if (swap) it.height else it.width,
        height = if (swap) it.width else it.height, points = it.points.map(map)) })
fun PhotoRecipe.rotatedClockwise() = overlaysMapped(true) { MarkupPoint(1 - it.y, it.x) }.copy(quarterTurns = (quarterTurns + if (flipHorizontal) -1 else 1).mod(4),
    cropRatio = cropRatio?.let { 1 / it },
    cropBounds = cropBounds?.rotateClockwise(), perspectiveX = 0f - perspectiveY, perspectiveY = perspectiveX)
// Objekte wandern mit dem Bildinhalt und dürfen dabei über den Rand ragen; Zurücknehmen des Zuschnitts stellt sie unverändert wieder her
fun PhotoRecipe.recroppedFrom(before: PhotoRecipe, imageAspect: Float): PhotoRecipe {
    val old = before.boundsFor(imageAspect); val new = boundsFor(imageAspect)
    if (old == new) return this
    fun x(value: Float) = (old.left + value * old.width - new.left) / new.width
    fun y(value: Float) = (old.top + value * old.height - new.top) / new.height
    // Greift nur bei Zuschnitten unter 5 % (etwa aus alten Rezepten), sonst bleibt alles exakt umkehrbar
    fun reach(value: Float) = value.coerceIn(OVERLAY_MIN, OVERLAY_MAX)
    fun point(p: MarkupPoint) = MarkupPoint(reach(x(p.x)), reach(y(p.y)))
    val scale = minOf(old.width * imageAspect, old.height) / minOf(new.width * imageAspect, new.height)
    val oldAspect = old.width * imageAspect / old.height
    return copy(markups = markups.filter {
            // Striche und Umrisse ragen um ihre halbe Breite über die Mittellinie hinaus: erst fort, wenn auch der Rand draußen liegt
            val reach = if (it.stroke || it.kind == MarkupKind.ARROW || !it.filled && (it.kind == MarkupKind.RECTANGLE || it.kind == MarkupKind.ELLIPSE)) it.width * scale / 2 else 0f
            val newAspect = new.width * imageAspect / new.height
            val w = reach * minOf(1f, 1 / newAspect); val h = reach * minOf(1f, newAspect)
            x(it.right) + w >= 0f && x(it.left) - w <= 1f && y(it.bottom) + h >= 0f && y(it.top) - h <= 1f }.map {
            it.copy(points = it.points.map(::point), sample = point(it.sample), width = (it.width * scale).coerceIn(MARKUP_WIDTH_MIN, MARKUP_WIDTH_MAX),
                blockSize = (it.blockSize * scale).coerceIn(MARKUP_BLOCK_MIN, MARKUP_BLOCK_MAX)) },
        texts = texts.filter {
            val (halfWidth, halfHeight) = it.halfExtent(oldAspect)
            // Der Renderer schiebt Texte ganz ins Bild: maßgeblich ist, wo der Text bisher gezeichnet wurde
            val cx = x(it.x.coerceIn(halfWidth, 1f - halfWidth)); val cy = y(it.y.coerceIn(halfHeight, 1f - halfHeight))
            val w = halfWidth * old.width / new.width; val h = halfHeight * old.height / new.height
            cx + w >= 0f && cx - w <= 1f && cy + h >= 0f && cy - h <= 1f
        }.map { it.copy(x = reach(x(it.x)), y = reach(y(it.y)), size = (it.size * scale).coerceIn(TEXT_SIZE_MIN, TEXT_SIZE_MAX)) },
        masks = masks.map { if (it.shape == MaskShape.LUMINANCE || it.shape == MaskShape.COLOR) it else it.copy(x = reach(x(it.x)), y = reach(y(it.y)),
            width = (it.width * old.width / new.width).coerceIn(MASK_SIZE_MIN, MASK_SIZE_MAX), height = (it.height * old.height / new.height).coerceIn(MASK_SIZE_MIN, MASK_SIZE_MAX)) })
}
fun PhotoRecipe.mirrored() = overlaysMapped(false) { MarkupPoint(1 - it.x, it.y) }.copy(flipHorizontal = !flipHorizontal, cropBounds = cropBounds?.mirror(), perspectiveX = 0f - perspectiveX)

enum class PhotoFormat(val label: String, val mime: String, val extension: String) {
    JPEG("JPEG", "image/jpeg", "jpg"), PNG("PNG", "image/png", "png")
}
enum class MetadataMode(val labelRes: Int) { NONE(R.string.metadata_none), CAMERA(R.string.metadata_camera), CAMERA_AND_LOCATION(R.string.metadata_location) }
data class PhotoExportOptions(val format: PhotoFormat = PhotoFormat.JPEG, val maxEdge: Int = 4096, val quality: Int = 95, val metadata: MetadataMode = MetadataMode.NONE) {
    init { require(maxEdge in listOf(1280, 1920, 2560, 4096, 8192, 16384)); require(quality in 60..100) }
}


fun fitWithin(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
    require(width > 0 && height > 0 && maxEdge > 0)
    val scale = minOf(1f, maxEdge.toFloat() / maxOf(width, height))
    return maxOf(1, (width * scale).roundToInt()) to maxOf(1, (height * scale).roundToInt())
}
