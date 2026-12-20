package de.luma.gallery.data

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoPerspectiveHostTest {
    @Test fun bothSlidersAtTheLimitKeepTheImageConvexInEveryDirection() {
        for (horizontal in listOf(-.4f, .4f)) for (vertical in listOf(-.4f, .4f)) {
            val corners = floatArrayOf(0f, 0f, 400f, 0f, 400f, 300f, 0f, 300f)
            PhotoPerspective.matrix(400, 300, horizontal, vertical).mapPoints(corners)
            // Kreuzprodukte aufeinanderfolgender Kanten: alle positiv = konvex und Ecken in derselben Reihenfolge
            for (i in 0 until 4) {
                val ax = corners[i * 2]; val ay = corners[i * 2 + 1]
                val bx = corners[(i + 1) % 4 * 2]; val by = corners[(i + 1) % 4 * 2 + 1]
                val cx = corners[(i + 2) % 4 * 2]; val cy = corners[(i + 2) % 4 * 2 + 1]
                assertTrue("$horizontal/$vertical corner $i", (bx - ax) * (cy - by) - (by - ay) * (cx - bx) > 1f)
            }
            assertTrue(corners.all { it.isFinite() && it >= -.01f && it <= 400.01f })
        }
        val (x, y) = PhotoPerspective.limited(.4f, .4f)
        assertEquals(x, y, 0f); assertEquals(.95f, x / (1 - x) + y / (1 - y), .001f)
        // Einzelne Regler und kleine Werte bleiben unverändert
        assertEquals(.4f to 0f, PhotoPerspective.limited(.4f, 0f)); assertEquals(-.2f to .25f, PhotoPerspective.limited(-.2f, .25f))
    }
}
