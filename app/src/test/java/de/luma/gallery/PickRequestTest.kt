package de.luma.gallery

import android.net.Uri
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.MediaFilter
import de.luma.gallery.ui.pickFilter
import de.luma.gallery.ui.pickableFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Andere Apps nennen erlaubte Typen auch über EXTRA_MIME_TYPES oder mehrere Typen zugleich
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PickRequestTest {
    private val photo = GalleryMedia("p", Uri.EMPTY, "Foto.jpg", "Kamera", 0)
    private val video = GalleryMedia("v", Uri.EMPTY, "Film.mp4", "Kamera", 0, isVideo = true)

    @Test fun extraMimeTypesDecideWhatMayBeReturned() {
        val onlyImages = pickMime("*/*", arrayOf("image/*"), null)
        assertTrue(pickableFor(onlyImages, photo)); assertFalse(pickableFor(onlyImages, video))
        val both = pickMime("image/*", arrayOf("image/*", "video/*"), null)
        assertTrue(pickableFor(both, photo)); assertTrue(pickableFor(both, video))
        assertEquals(MediaFilter.ALL, pickFilter(both))
    }

    @Test fun imageAndVideoInOneTypeAcceptsBoth() {
        assertTrue(pickableFor("image/* video/*", photo)); assertTrue(pickableFor("image/* video/*", video))
        assertEquals(MediaFilter.VIDEOS, pickFilter("video/mp4")); assertEquals(MediaFilter.PHOTOS, pickFilter("image/*"))
        assertEquals("*/*", pickMime(null, null, null))
    }
}
