package de.luma.gallery.ui

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.MEDIA_ACTION_LIMIT
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Eine andere App bekommt höchstens MEDIA_ACTION_LIMIT Adressen: mehr sprengt die Übergabe beim Beenden
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PickResultTest {
    private fun items(count: Int) = List(count) { GalleryMedia("$it", Uri.parse("content://media/external/images/media/$it"), "$it.jpg", "", 0) }
    @Test fun aPickAboveTheLimitIsNotDelivered() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(MEDIA_ACTION_LIMIT, pickResult(context, items(MEDIA_ACTION_LIMIT))!!.clipData!!.itemCount)
        assertNull(pickResult(context, items(MEDIA_ACTION_LIMIT + 1)))
    }
}
