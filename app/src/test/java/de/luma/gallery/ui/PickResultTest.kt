package de.luma.gallery.ui

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import de.luma.gallery.model.GalleryMedia
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Eine andere App bekommt höchstens PICK_LIMIT Adressen: mehr sprengt die Übergabe beim Beenden; übliche größere Auswahlen (300) gehen durch
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PickResultTest {
    private fun items(count: Int) = List(count) { GalleryMedia("$it", Uri.parse("content://media/external/images/media/$it"), "$it.jpg", "", 0) }
    @Test fun aPickAboveTheLimitIsNotDelivered() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals(300, pickResult(context, items(300))!!.clipData!!.itemCount)
        assertEquals(PICK_LIMIT, pickResult(context, items(PICK_LIMIT))!!.clipData!!.itemCount)
        assertNull(pickResult(context, items(PICK_LIMIT + 1)))
    }
}
