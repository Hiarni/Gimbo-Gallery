package de.luma.gallery.model

import org.junit.Assert.*
import org.junit.Test

class PhotoGeometryTest {
    @Test fun landscapeAndPortraitRatiosFitInsideImage() {
        val landscape = CropBounds.centered(2f, 1f)
        assertEquals(.25f, landscape.left, .00001f)
        assertEquals(.75f, landscape.right, .00001f)
        assertEquals(1f, landscape.height, .00001f)
        val portrait = CropBounds.centered(.5f, 1f)
        assertEquals(.25f, portrait.top, .00001f)
        assertEquals(.75f, portrait.bottom, .00001f)
        assertEquals(CropBounds(), CropBounds.centered(2f, null))
    }

    @Test fun movingAgainstEdgesPreservesSize() {
        val bounds = CropBounds(.2f, .3f, .6f, .8f)
        val moved = bounds.move(100f, -100f)
        assertEquals(1f, moved.right, .00001f)
        assertEquals(0f, moved.top, .00001f)
        assertEquals(bounds.width, moved.width, .00001f)
        assertEquals(bounds.height, moved.height, .00001f)
    }

    @Test fun freeCornerResizeCannotCrossOppositeCornerOrImageEdge() {
        val bounds = CropBounds(.2f, .2f, .8f, .8f)
        for (corner in CropCorner.entries) {
            for (delta in listOf(-100f, -.1f, .1f, 100f)) {
                val result = bounds.resize(corner, delta, -delta, false)
                assertTrue(result.width >= .04999f && result.height >= .04999f)
                assertEquals(if (corner.left) bounds.right else bounds.left,
                    if (corner.left) result.right else result.left, .00001f)
                assertEquals(if (corner.top) bounds.bottom else bounds.top,
                    if (corner.top) result.bottom else result.top, .00001f)
            }
        }
    }

    @Test fun lockedResizeKeepsAspectAndAnchorEvenAtBoundaries() {
        val bounds = CropBounds(.2f, .3f, .8f, .6f)
        for (corner in CropCorner.entries) for (dx in listOf(-10f, -.1f, .1f, 10f)) {
            val result = bounds.resize(corner, dx, dx / 2, true)
            assertEquals(bounds.width / bounds.height, result.width / result.height, .0001f)
            assertEquals(if (corner.left) bounds.right else bounds.left,
                if (corner.left) result.right else result.left, .00001f)
            assertEquals(if (corner.top) bounds.bottom else bounds.top,
                if (corner.top) result.bottom else result.top, .00001f)
        }
    }

    @Test fun draggingAlongLockedDiagonalTracksTheFingerWithoutDamping() {
        val bounds = CropBounds(.2f, .3f, .8f, .6f)
        val smaller = bounds.resize(CropCorner.BOTTOM_RIGHT, -.2f, -.1f, true)
        assertEquals(.4f, smaller.width, .00001f)
        assertEquals(.2f, smaller.height, .00001f)
        assertEquals(.2f, smaller.left, .00001f)
        assertEquals(.3f, smaller.top, .00001f)
    }

    @Test fun cropUsesSameRelativeRegionAtDifferentExportResolutions() {
        val bounds = CropBounds(.1f, .2f, .7f, .9f)
        assertEquals(PixelCrop(10, 40, 60, 140), bounds.pixels(100, 200))
        assertEquals(PixelCrop(100, 400, 600, 1400), bounds.pixels(1000, 2000))
        assertEquals(PixelCrop(0, 0, 1, 1), CropBounds(.9f, .9f, 1f, 1f).pixels(1, 1))
    }

    @Test fun rotationAndMirroringKeepCropAttachedAndFourTurnsRestoreRegion() {
        val recipe = PhotoRecipe(cropBounds = CropBounds(.1f, .2f, .6f, .8f), cropRatio = 4f / 3)
        val turned = recipe.rotatedClockwise()
        assertEquals(.2f, turned.cropBounds!!.left, .00001f)
        assertEquals(.1f, turned.cropBounds.top, .00001f)
        assertEquals(.75f, turned.cropRatio!!, .00001f)
        val restored = (1..4).fold(recipe) { r, _ -> r.rotatedClockwise() }
        assertEquals(recipe.quarterTurns, restored.quarterTurns)
        assertEquals(recipe.cropBounds!!.left, restored.cropBounds!!.left, .00001f)
        val mirrored = recipe.mirrored()
        assertEquals(.4f, mirrored.cropBounds!!.left, .00001f)
        assertEquals(.9f, mirrored.cropBounds.right, .00001f)
        assertEquals(3, mirrored.rotatedClockwise().quarterTurns)
        assertEquals(.2f, mirrored.rotatedClockwise().cropBounds!!.left, .00001f)
    }

    @Test fun rotationAndMirroringKeepOverlaysOnTheSameContent() {
        val box = CropBounds(.125f, .25f, .5f, .375f)
        val cover = PhotoMarkup("cover", MarkupKind.COVER, listOf(MarkupPoint(box.left, box.top), MarkupPoint(box.right, box.bottom)), color = 0xFF000000L)
        val lasso = PhotoMask("lasso", MaskShape.FREEHAND, x = .25f, y = .625f, width = .25f, height = .5f, points = listOf(MarkupPoint(.125f, .5f), MarkupPoint(.75f, .25f), MarkupPoint(.5f, .875f)))
        val recipe = PhotoRecipe(markups = listOf(cover), texts = listOf(PhotoText("text", "A", x = .25f, y = .75f)), masks = listOf(lasso), perspectiveX = .25f, perspectiveY = -.125f)
        fun PhotoRecipe.box() = markups.single().let { CropBounds(it.left, it.top, it.right, it.bottom) }
        val turned = recipe.rotatedClockwise(); val mirrored = recipe.mirrored()
        assertEquals(box.rotateClockwise(), turned.box()); assertEquals(box.mirror(), mirrored.box())
        assertEquals(.25f, turned.texts.single().x, 0f); assertEquals(.25f, turned.texts.single().y, 0f)
        assertEquals(.125f, turned.perspectiveX, 0f); assertEquals(.25f, turned.perspectiveY, 0f); assertEquals(-.25f, mirrored.perspectiveX, 0f)
        for ((x, y) in listOf(.25f to .625f, .3f to .6f, .9f to .1f)) {
            assertEquals(lasso.weight(x, y), turned.masks.single().weight(1 - y, x), .0001f)
            assertEquals(lasso.weight(x, y), mirrored.masks.single().weight(1 - x, y), .0001f)
        }
        assertEquals(1f, lasso.weight(.25f, .625f), 0f)
        assertEquals(recipe, (1..4).fold(recipe) { r, _ -> r.rotatedClockwise() })
        assertEquals(recipe, mirrored.mirrored())
    }

    @Test fun outputDimensionsNeverUpscaleAndFitEveryOfferedSize() {
        for (edge in listOf(1280, 1920, 2560, 4096)) {
            val options = PhotoExportOptions(maxEdge = edge)
            assertEquals(edge to edge / 2, fitWithin(8192, 4096, options.maxEdge))
            assertEquals(600 to 900, fitWithin(600, 900, options.maxEdge))
        }
    }

    @Test fun invalidGeometryAndExportOptionsAreRejected() {
        for (make in listOf<() -> Any>({ CropBounds(right = 0f) }, { CropBounds(left = Float.NaN) },
            { CropBounds(top = -1f) }, { PhotoExportOptions(maxEdge = 0) }, { PhotoExportOptions(quality = 101) })) {
            assertThrows(IllegalArgumentException::class.java) { make() }
        }
    }

    @Test fun croppingMovesOverlaysWithTheImageContentAndDropsObjectsOutside() {
        val cover = PhotoMarkup("cover", MarkupKind.COVER, listOf(MarkupPoint(.6f, .4f), MarkupPoint(.8f, .6f)))
        val gone = PhotoMarkup("gone", MarkupKind.ARROW, listOf(MarkupPoint(.1f, .1f), MarkupPoint(.2f, .2f)))
        val text = PhotoText("text", "Hi", x = .75f, y = .5f, size = .05f)
        val mask = PhotoMask("mask", x = .75f, y = .5f, width = .2f, height = .4f)
        val before = PhotoRecipe(markups = listOf(cover, gone), texts = listOf(text), masks = listOf(mask))
        assertSame(before, before.recroppedFrom(before, 1f))
        val after = before.copy(cropBounds = CropBounds(.5f, 0f, 1f, 1f)).recroppedFrom(before, 1f)
        assertEquals(listOf("cover"), after.markups.map { it.id })
        assertEquals(.2f, after.markups[0].left, .00001f); assertEquals(.6f, after.markups[0].right, .00001f); assertEquals(.4f, after.markups[0].top, .00001f)
        assertEquals(.03f, after.markups[0].width, .00001f)
        assertEquals(.5f, after.texts[0].x, .00001f); assertEquals(.1f, after.texts[0].size, .00001f)
        assertEquals(.5f, after.masks[0].x, .00001f); assertEquals(.4f, after.masks[0].width, .00001f); assertEquals(.4f, after.masks[0].height, .00001f)
        val widened = after.copy(cropBounds = null).recroppedFrom(after, 1f)
        assertEquals(.6f, widened.markups[0].left, .00001f); assertEquals(.8f, widened.markups[0].right, .00001f)
        assertEquals(.75f, widened.texts[0].x, .00001f); assertEquals(.05f, widened.texts[0].size, .00001f)
        val ratio = before.copy(cropRatio = 1f).recroppedFrom(before, 2f)
        assertEquals(.7f, ratio.markups.single { it.id == "cover" }.left, .0001f); assertEquals(listOf("cover"), ratio.markups.map { it.id })
    }

    // Ein dicker Strich ragt über seine Mittellinie hinaus: solange davon etwas zu sehen ist, bleibt er erhalten
    @Test fun aThickStrokeStaysWhileItsEdgeIsStillVisible() {
        val before = PhotoRecipe(markups = listOf(PhotoMarkup("line", MarkupKind.INPAINT, listOf(MarkupPoint(.3f, .2f), MarkupPoint(.3f, .8f)), width = .1f)))
        fun cropped(left: Float) = before.copy(cropBounds = CropBounds(left, 0f, 1f, 1f)).recroppedFrom(before, 1f).markups.size
        assertEquals(1, cropped(.32f)); assertEquals(0, cropped(.36f))
    }

    @Test fun extremeCropRatiosAreRejectedInsteadOfCrashingTheEditor() {
        for (ratio in listOf(1e-9f, 1e9f)) assertThrows(IllegalArgumentException::class.java) { PhotoRecipe(cropRatio = ratio) }
        for (ratio in listOf(9f / 16, 16f / 9, .02f, 50f)) PhotoRecipe(cropRatio = ratio).boundsFor(1.5f)
    }

    @Test fun fixedRatioSnapsToExactPixelsOnTheFullImage() {
        assertEquals(PixelCrop(0, 0, 2730, 2730), PixelCrop(0, 0, 2730, 2731).snapped(1f))
        assertEquals(PixelCrop(11, 20, 300, 300), PixelCrop(10, 20, 302, 300).snapped(1f))
        // Ränder aus der 1280er-Vorschau (Seitenverhältnis leicht anders) ergeben auf 6000×4000 trotzdem ein Quadrat
        val fromPreview = PhotoRecipe(cropRatio = 1f, cropBounds = CropBounds.centered(1280f / 853, 1f)).cropPixels(6000, 4000)
        assertEquals(fromPreview.width, fromPreview.height)
        assertTrue(fromPreview.x >= 0 && fromPreview.x + fromPreview.width <= 6000)
        // 1:1 angetippt, bevor die Vorschau geladen war (Seitenverhältnis 1): volle Fläche, jetzt mittig quadratisch
        assertEquals(PixelCrop(1000, 0, 4000, 4000), PhotoRecipe(cropRatio = 1f, cropBounds = CropBounds()).cropPixels(6000, 4000))
        val wide = PhotoRecipe(cropRatio = 16f / 9).cropPixels(6000, 4000)
        assertEquals(6000 to 3375, wide.width to wide.height); assertTrue(wide.y in 312..313)
        val free = PhotoRecipe(cropBounds = CropBounds(.1f, .2f, .5f, .9f))
        assertEquals(free.boundsFor(1.5f).pixels(6000, 4000), free.cropPixels(6000, 4000))
    }

    private fun assertSameOverlays(expected: PhotoRecipe, actual: PhotoRecipe) {
        assertEquals(expected.markups.map { it.id }, actual.markups.map { it.id })
        expected.markups.zip(actual.markups).forEach { (e, a) ->
            e.points.zip(a.points).forEach { (p, q) -> assertEquals(p.x, q.x, 1e-4f); assertEquals(p.y, q.y, 1e-4f) }
            assertEquals(e.width, a.width, 1e-5f); assertEquals(e.blockSize, a.blockSize, 1e-5f)
        }
        assertEquals(expected.texts.map { it.id }, actual.texts.map { it.id })
        expected.texts.zip(actual.texts).forEach { (e, a) -> assertEquals(e.x, a.x, 1e-4f); assertEquals(e.y, a.y, 1e-4f); assertEquals(e.size, a.size, 1e-5f) }
        expected.masks.zip(actual.masks).forEach { (e, a) ->
            assertEquals(e.x, a.x, 1e-4f); assertEquals(e.y, a.y, 1e-4f); assertEquals(e.width, a.width, 1e-4f); assertEquals(e.height, a.height, 1e-4f)
        }
    }

    @Test fun croppingInAndBackOutRestoresOverlaysThatReachedPastTheEdge() {
        val aspect = 4f / 3
        val plate = PhotoMarkup("plate", MarkupKind.PIXELATE, listOf(MarkupPoint(.4f, .45f), MarkupPoint(.6f, .55f)), blockSize = .15f)
        val line = PhotoMarkup("line", MarkupKind.BRUSH, listOf(MarkupPoint(.3f, .2f), MarkupPoint(.7f, .3f)), width = .09f)
        val caption = PhotoText("caption", "Kennzeichen", x = .1f, y = .5f, size = .18f)
        val oval = PhotoMask("oval", x = .5f, y = .5f, width = .5f, height = 1f)
        val before = PhotoRecipe(markups = listOf(plate, line), texts = listOf(caption), masks = listOf(oval))
        // Linken Rand bis zur Mitte des Kennzeichens ziehen: es ragt zur Hälfte hinaus und behält seine volle Ausdehnung
        val half = before.copy(cropBounds = CropBounds(.5f, 0f, 1f, 1f)).recroppedFrom(before, aspect)
        val cut = half.markups.single { it.id == "plate" }
        assertEquals(-.2f, cut.left, 1e-5f); assertEquals(.2f, cut.right, 1e-5f); assertEquals(.225f, cut.blockSize, 1e-5f)
        assertEquals(-.8f, half.texts.single().x, 1e-5f); assertEquals(.27f, half.texts.single().size, 1e-5f)
        assertEquals(1f, half.masks.single().width, 1e-5f)
        assertSameOverlays(before, half.copy(cropBounds = CropBounds()).recroppedFrom(half, aspect))
        assertSameOverlays(before, half.copy(cropBounds = null).recroppedFrom(half, aspect))
        // 1:1 auf 4:3 und zurücksetzen: der Text am Rand kommt an dieselbe Stelle zurück
        val square = before.copy(cropRatio = 1f).recroppedFrom(before, aspect)
        assertEquals(-1f / 30, square.texts.single().x, 1e-5f)
        assertSameOverlays(before, square.copy(cropRatio = null).recroppedFrom(square, aspect))
        // Ellipse 0,5 breit, Zuschnitt auf 40 %: 1,25 statt auf 1 gekappt
        val narrow = before.copy(cropBounds = CropBounds(.3f, 0f, .7f, 1f)).recroppedFrom(before, aspect)
        assertEquals(1.25f, narrow.masks.single().width, 1e-5f)
        assertSameOverlays(before, narrow.copy(cropBounds = null).recroppedFrom(narrow, aspect))
        // Kleinster Zuschnitt (5 %) und zurück: alles bleibt im erlaubten Bereich
        val tiny = before.copy(cropBounds = CropBounds(.92f, .92f, .97f, .97f)).recroppedFrom(before, aspect)
        assertSameOverlays(before.copy(markups = emptyList(), texts = emptyList()), tiny.copy(cropBounds = null).recroppedFrom(tiny, aspect))
    }

    @Test fun textsCompletelyOutsideTheCropAreRemovedLikeDrawings() {
        val aspect = 4f / 3
        val corner = PhotoText("corner", "Hi", x = .05f, y = .5f, size = .06f)
        val edge = PhotoText("edge", "Kennzeichen", x = .05f, y = .5f, size = .06f)
        val centre = PhotoText("centre", "Mitte", x = .5f, y = .5f)
        val before = PhotoRecipe(texts = listOf(corner, edge, centre))
        val square = before.copy(cropRatio = 1f).recroppedFrom(before, aspect)
        assertEquals(listOf("edge", "centre"), square.texts.map { it.id })
        val right = before.copy(cropBounds = CropBounds(.6f, 0f, 1f, 1f)).recroppedFrom(before, aspect)
        assertEquals(emptyList<String>(), right.texts.map { it.id })
        // Schätzung des Rahmens: breiter mit mehr Zeichen, höchstens 90 % des Bildes
        assertTrue(edge.halfExtent(aspect).first > corner.halfExtent(aspect).first)
        assertEquals(.45f, PhotoText("long", "W".repeat(100), size = .2f).halfExtent(1f).first, 1e-6f)
    }

    @Test fun movingAnObjectThatReachesPastTheEdgeNeitherJumpsInsideNorMovesFurtherOut() {
        val mark = PhotoMarkup("id", MarkupKind.RECTANGLE, listOf(MarkupPoint(-.2f, .4f), MarkupPoint(.2f, .6f)))
        val left = mark.moved(-.1f, 0f); assertEquals(-.2f, left.left, 1e-6f)
        val right = mark.moved(.05f, 0f); assertEquals(-.15f, right.left, 1e-6f)
        val wide = PhotoMarkup("wide", MarkupKind.COVER, listOf(MarkupPoint(-.3f, 0f), MarkupPoint(1.4f, 1f)))
        assertEquals(-.2f, wide.moved(.1f, 0f).left, 1e-6f); assertEquals(1f, wide.moved(-.5f, 0f).right, 1e-5f)
        // Größe ändern: Mitte bleibt beim Verkleinern, beim Vergrößern wächst es nur ins Bild hinein, nie weiter hinaus
        val smaller = mark.resized(.3f, .2f); assertEquals(-.15f, smaller.left, 1e-6f); assertEquals(.15f, smaller.right, 1e-6f)
        val larger = mark.resized(.6f, .2f); assertEquals(-.2f, larger.left, 1e-6f); assertEquals(.4f, larger.right, 1e-6f)
        assertEquals(.4f, larger.top, 1e-6f); assertEquals(.6f, larger.bottom, 1e-6f)
        val inside = PhotoMarkup("in", MarkupKind.RECTANGLE, listOf(MarkupPoint(.7f, .4f), MarkupPoint(.9f, .6f))).resized(.4f, .2f)
        assertEquals(.6f, inside.left, 1e-6f); assertEquals(1f, inside.right, 1e-6f)
    }

    @Test fun aTextShiftedIntoTheFrameByTheRendererStaysWhileItIsStillVisible() {
        // Halbe Breite 0,15 im vollen Bild: nach 25 % links bei -0,13 gespeichert, gezeichnet aber ganz im Bild
        val text = PhotoText("t", "Hi", x = .15f, y = .5f, size = .184f)
        assertEquals(.15f, text.halfExtent(1f).first, 1e-3f)
        val before = PhotoRecipe(texts = listOf(text))
        val first = before.copy(cropBounds = CropBounds(.25f, 0f, 1f, 1f)).recroppedFrom(before, 1f)
        assertEquals(-.1333f, first.texts.single().x, 1e-3f)
        val second = first.copy(cropBounds = CropBounds(.35f, 0f, 1f, 1f)).recroppedFrom(first, 1f)
        assertEquals(1, second.texts.size)
        val back = second.copy(cropBounds = null).recroppedFrom(second, 1f)
        assertEquals(.15f, back.texts.single().x, 1e-4f); assertEquals(.184f, back.texts.single().size, 1e-5f)
    }

    @Test fun videoCaptionsStayInsideTheFrame() {
        assertThrows(IllegalArgumentException::class.java) { VideoRecipe(0, 1000, caption = PhotoText("c", "A", x = 1.5f)) }
        assertThrows(IllegalArgumentException::class.java) { VideoOverlay("o", text = PhotoText("c", "A", size = .5f)) }
        assertEquals(.5f, VideoRecipe(0, 1000, caption = PhotoText("c", "A")).caption!!.x, 0f)
    }
}
