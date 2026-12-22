package de.luma.gallery.model

import org.junit.Assert.*
import org.junit.Test

class PhotoAdjustmentRulesTest {
    // Masken suchen nur die Teilstücke des Höhenstreifens ab: Ergebnis muss dem Durchlauf über alle Teilstücke gleichen
    @Test fun freehandAndBrushMasksMatchTheFullSearchOverAllSegments() {
        val random = java.util.Random(7)
        repeat(6) { round ->
            val points = List(40 + round * 30) { MarkupPoint(.1f + random.nextFloat() * .8f, .1f + random.nextFloat() * .8f) }
            listOf(MaskShape.FREEHAND, MaskShape.BRUSH).forEach { shape ->
                val mask = PhotoMask("m", shape, width = 1f, height = 1f, feather = .4f, points = points, brushSize = .06f)
                for (y in 0 until 60) for (x in 0 until 60) {
                    val px = (x + .5f) / 60; val py = (y + .5f) / 60
                    assertEquals("$shape $x/$y", reference(mask, px, py), mask.weight(px, py), 1e-5f)
                }
            }
        }
    }
    private fun reference(mask: PhotoMask, px: Float, py: Float): Float {
        val points = mask.points; val freehand = mask.shape == MaskShape.FREEHAND
        var nearest = Float.MAX_VALUE; var inside = false
        for (i in points.indices) {
            val a = points[i]; val b = points[if (freehand) (i + 1) % points.size else minOf(i + 1, points.lastIndex)]
            val dx = b.x - a.x; val dy = b.y - a.y; val qx = px - a.x; val qy = py - a.y
            val t = if (dx * dx + dy * dy == 0f) 0f else ((qx * dx + qy * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
            nearest = minOf(nearest, kotlin.math.hypot(qx - t * dx, qy - t * dy))
            if ((a.y > py) != (b.y > py) && px < (b.x - a.x) * (py - a.y) / (b.y - a.y) + a.x) inside = !inside
        }
        if (freehand) return if (!inside) 0f else (nearest / (mask.feather * .05f)).coerceIn(0f, 1f)
        val radius = mask.brushSize / 2
        return if (nearest >= radius) 0f else ((radius - nearest) / (radius * mask.feather)).coerceIn(0f, 1f)
    }
    @Test fun newAdjustmentsRejectNonFiniteAndOutOfRangeValues() {
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1.01f, 1.01f)) {
            assertThrows(IllegalArgumentException::class.java) { PhotoRecipe(highlights = value) }
            assertThrows(IllegalArgumentException::class.java) { PhotoRecipe(shadows = value) }
        }
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY, -.01f, 1.01f)) {
            assertThrows(IllegalArgumentException::class.java) { PhotoRecipe(sharpness = value) }
        }
        assertEquals(-1f, PhotoRecipe(highlights = -1f).highlights, 0f)
        assertEquals(1f, PhotoRecipe(shadows = 1f, sharpness = 1f).sharpness, 0f)
    }

    @Test fun strokeMasksSkipPixelsOutsideTheirPointsWithoutChangingWeights() = listOf(
        listOf(MarkupPoint(.3f, .4f), MarkupPoint(.5f, .45f), MarkupPoint(.6f, .7f)),
        // Langer Zickzack-Strich: übersprungene ferne Teilstücke dürfen kein Gewicht ändern
        List(200) { MarkupPoint(.05f + it * .0045f, if (it % 2 == 0) .2f + it * .003f else .35f + it * .002f) }).forEach { stroke ->
        val brush = PhotoMask("brush", MaskShape.BRUSH, x = .4f, y = .6f, width = .5f, height = .8f, feather = .5f, points = stroke, brushSize = .1f)
        val lasso = brush.copy(id = "lasso", shape = MaskShape.FREEHAND, feather = .3f)
        // Vergleich mit der vollen Abstandsrechnung ohne Rahmen
        fun reference(mask: PhotoMask, px: Float, py: Float): Float {
            val tx = (px - mask.x) / mask.width + .5f; val ty = (py - mask.y) / mask.height + .5f
            val ratio = mask.width / mask.height; val sx = maxOf(ratio, 1f); val sy = maxOf(1f / ratio, 1f)
            var nearest = Float.MAX_VALUE; var inside = false
            for (i in stroke.indices) {
                val a = stroke[i]; val b = stroke[if (mask.shape == MaskShape.FREEHAND) (i + 1) % stroke.size else minOf(i + 1, stroke.lastIndex)]
                val dx = (b.x - a.x) * sx; val dy = (b.y - a.y) * sy; val qx = (tx - a.x) * sx; val qy = (ty - a.y) * sy
                val t = if (dx * dx + dy * dy == 0f) 0f else ((qx * dx + qy * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
                nearest = minOf(nearest, kotlin.math.hypot(qx - t * dx, qy - t * dy))
                if ((a.y > ty) != (b.y > ty) && tx < (b.x - a.x) * (ty - a.y) / (b.y - a.y) + a.x) inside = !inside
            }
            if (mask.shape == MaskShape.FREEHAND) return if (!inside) 0f else (nearest / (mask.feather * .05f)).coerceIn(0f, 1f)
            val radius = mask.brushSize / 2
            return if (nearest >= radius) 0f else ((radius - nearest) / (radius * mask.feather)).coerceIn(0f, 1f)
        }
        var covered = 0
        for (mask in listOf(brush, lasso)) for (iy in 0..100) for (ix in 0..100) {
            val px = ix / 100f; val py = iy / 100f; val expected = reference(mask, px, py)
            if (expected > 0f) covered++
            assertEquals(expected, mask.weight(px, py), 0f)
            assertEquals(1f - expected, mask.copy(inverted = true).weight(px, py), 0f)
        }
        assertTrue(covered > 50)
        assertEquals(0f, brush.weight(.05f, .05f), 0f); assertEquals(1f, brush.copy(inverted = true).weight(.05f, .05f), 0f)
        if (stroke.size == 3) assertEquals(0f, lasso.weight(.95f, .95f), 0f)
    }
    // Auf einem Bild doppelt so breit wie hoch ist der Pinsel rund: gleicher Abstand quer und hoch, gemessen an der kurzen Seite
    @Test fun brushMasksAreRoundOnWidePhotos() {
        val brush = PhotoMask("round", MaskShape.BRUSH, width = 1f, height = 1f, feather = 0f, points = listOf(MarkupPoint(.5f, .5f)), brushSize = .2f)
        assertEquals(1f, brush.weight(.5f, .59f, aspect = 2f), 0f)
        assertEquals(1f, brush.weight(.545f, .5f, aspect = 2f), 0f)
        assertEquals(0f, brush.weight(.59f, .5f, aspect = 2f), 0f)
    }
    // Zuschneiden 4:3 → 1:1 skaliert Breite und Höhe der Maske verschieden: der Pinsel trifft danach dieselben Bildpunkte wie vorher
    @Test fun cropKeepsBrushMasksOnTheSamePixels() {
        val stroke = listOf(MarkupPoint(.5f, .5f))
        val before = PhotoMask("crop", MaskShape.BRUSH, width = 1f, height = 1f, feather = 0f, points = stroke, brushSize = .2f)
        // Mittiger 1:1-Ausschnitt eines 4:3-Bilds: Breite der Maske wird 4/3, Bildformat 1
        val after = before.copy(width = 4f / 3f)
        // Punkt 0,09 der kurzen Seite rechts vom Mittelpunkt: vorher im Bild x = .5 + .09·3/4, nachher .5 + .09
        assertEquals(before.weight(.5f + .09f * .75f, .5f, aspect = 4f / 3f), after.weight(.59f, .5f, aspect = 1f), 0f)
        assertEquals(before.weight(.5f + .11f * .75f, .5f, aspect = 4f / 3f), after.weight(.61f, .5f, aspect = 1f), 0f)
        assertEquals(1f, after.weight(.59f, .5f, aspect = 1f), 0f); assertEquals(0f, after.weight(.61f, .5f, aspect = 1f), 0f)
    }
}
