package de.luma.gallery.model

import org.junit.Assert.*
import org.junit.Test

class PhotoMarkupTest {
    @Test fun geometryMovesAndResizesWithinTheImageWithoutChangingIdentityOrStyle() {
        val mark = PhotoMarkup("id", MarkupKind.RECTANGLE)
        val moved = mark.moved(2f, -2f)
        assertEquals(.6f, moved.left, .0001f); assertEquals(1f, moved.right, .0001f)
        assertEquals(0f, moved.top, .0001f); assertEquals("id", moved.id)
        val resized = moved.resized(.8f, .9f)
        assertEquals(.8f, resized.right - resized.left, .0001f)
        assertEquals(.9f, resized.bottom - resized.top, .0001f)
        assertTrue(resized.left >= 0 && resized.right <= 1 && resized.top >= 0 && resized.bottom <= 1)
        assertEquals(mark.color, resized.color)
    }

    @Test fun resizingAnArrowKeepsItsDirection() {
        val start = MarkupPoint(.8f, .3f); val end = MarkupPoint(.4f, .7f)
        for (points in listOf(listOf(start, end), listOf(end, start), listOf(MarkupPoint(.8f, .7f), MarkupPoint(.4f, .3f)))) {
            val arrow = PhotoMarkup("a", MarkupKind.ARROW, points).resized(.2f, .1f)
            assertEquals(points[0].x > points[1].x, arrow.points[0].x > arrow.points[1].x)
            assertEquals(points[0].y > points[1].y, arrow.points[0].y > arrow.points[1].y)
            assertEquals(.2f, arrow.right - arrow.left, .0001f); assertEquals(.6f, arrow.centerX, .0001f)
        }
    }
    @Test fun aStraightArrowStaysStraightWhenResized() {
        val arrow = PhotoMarkup("a", MarkupKind.ARROW, listOf(MarkupPoint(.2f, .5f), MarkupPoint(.5f, .5f))).resized(.6f, 0f)
        assertEquals(arrow.points[0].y, arrow.points[1].y, 0f); assertEquals(.6f, arrow.right - arrow.left, .0001f)
    }
    @Test fun aStraightArrowIsNotTooSmall() {
        fun mark(kind: MarkupKind, x: Float, y: Float) = PhotoMarkup("a", kind, listOf(MarkupPoint(.2f, .5f), MarkupPoint(.2f + x, .5f + y)))
        assertFalse(mark(MarkupKind.ARROW, .4f, 0f).tiny); assertFalse(mark(MarkupKind.ARROW, 0f, .4f).tiny); assertTrue(mark(MarkupKind.ARROW, .001f, .001f).tiny)
        assertTrue(mark(MarkupKind.RECTANGLE, .4f, 0f).tiny); assertFalse(mark(MarkupKind.RECTANGLE, .4f, .1f).tiny); assertFalse(mark(MarkupKind.BRUSH, 0f, 0f).tiny)
    }

    @Test fun aNewMarkupTakesTheStyleButNeverTheHiddenStateOfTheLastOne() {
        val hidden = PhotoMarkup("old", MarkupKind.BRUSH, listOf(MarkupPoint(.1f, .1f)), color = 0xFF00FF00L, width = .03f, visible = false, opacity = 0f)
        val next = hidden.next("new", listOf(MarkupPoint(.5f, .5f)))
        assertTrue(next.visible); assertEquals(1f, next.opacity, 0f)
        assertEquals(0xFF00FF00L, next.color); assertEquals(.03f, next.width, 0f); assertEquals("new", next.id)
        assertEquals(.4f, hidden.copy(opacity = .4f).next("n", hidden.points).opacity, 0f)
    }
    @Test fun invalidCoordinatesWidthsColorsAndUnboundedObjectsAreRejected() {
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY, -19.5f, 20.5f))
            assertThrows(IllegalArgumentException::class.java) { MarkupPoint(value, .5f) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("", MarkupKind.BRUSH) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("id", MarkupKind.BRUSH, emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("id", MarkupKind.RECTANGLE, listOf(MarkupPoint(.5f, .5f))) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("id", MarkupKind.BRUSH, List(257) { MarkupPoint(.5f, .5f) }) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("id", MarkupKind.BRUSH, width = Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("id", MarkupKind.PIXELATE, blockSize = .0001f) }
        assertThrows(IllegalArgumentException::class.java) { PhotoMarkup("id", MarkupKind.COVER, color = 0x80000000) }
        val mark = PhotoMarkup("id", MarkupKind.BRUSH)
        assertThrows(IllegalArgumentException::class.java) { PhotoRecipe(markups = listOf(mark, mark)) }
        assertThrows(IllegalArgumentException::class.java) { PhotoRecipe(markups = List(33) { mark.copy(id = "$it") }) }
    }
}
