package de.luma.gallery

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ReviewTileServiceTest {
    @Test fun tapOpensGalleryOnReviewTab() {
        val service = Robolectric.buildService(ReviewTileService::class.java).create().get()
        service.onClick()
        val started = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(OPEN_REVIEW, started.getStringExtra(EXTRA_OPEN))
        // Eine laufende Galerie bekommt den Wunsch über onNewIntent
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }
}
