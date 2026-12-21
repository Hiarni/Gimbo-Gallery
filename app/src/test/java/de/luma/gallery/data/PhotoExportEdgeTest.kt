package de.luma.gallery.data

import de.luma.gallery.model.CropBounds
import de.luma.gallery.model.PhotoRecipe
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// „Lange Seite bis N“ gilt für den Zuschnitt: ein Viertel eines 48-MP-Fotos soll nicht auf die halbe Größe schrumpfen
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PhotoExportEdgeTest {
    private val quarter = PhotoRecipe(cropBounds = CropBounds(.25f, .25f, .75f, .75f))
    private val plenty = Long.MAX_VALUE / 4

    @Test fun aCropSmallerThanTheLimitKeepsFullResolution() {
        assertEquals(8000, PhotoEngine.exportEdge(8000, 6000, quarter, 4096, plenty))
    }
    @Test fun aLargerCropIsScaledSoItsLongSideMeetsTheLimit() {
        assertEquals(4096, PhotoEngine.exportEdge(8000, 6000, PhotoRecipe(), 4096, plenty))
        assertEquals(8192, PhotoEngine.exportEdge(16000, 12000, quarter, 4096, plenty))
    }
    @Test fun memoryLimitsTheDecodeButNeverBelowTheLimit() {
        // Speicher reicht nur für etwa 4096 × 3072: dann wie bisher die Grenze selbst
        assertEquals(4096, PhotoEngine.exportEdge(8000, 6000, quarter, 4096, 4096L * 3072 * 20))
    }
}
