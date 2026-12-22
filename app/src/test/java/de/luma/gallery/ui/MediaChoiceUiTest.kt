package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import de.luma.gallery.R
import de.luma.gallery.model.GalleryMedia
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MediaChoiceUiTest {
    @get:Rule val compose = createComposeRule()
    private fun text(id: Int, vararg args: Any) = RuntimeEnvironment.getApplication().getString(id, *args)
    private val media = List(1500) { GalleryMedia("m$it", Uri.parse("content://media/external/images/media/$it"), "IMG_$it.jpg", "Camera", it.toLong()) }

    // Tresor wählt bis zu 5.000 auf einmal: so viele IDs dürfen nicht in den gespeicherten Zustand (Absturz beim Wechsel in den Hintergrund)
    @Test fun aHugeChoiceIsNotKeptInSavedState() {
        var chosen: List<GalleryMedia>? = null
        val restore = StateRestorationTester(compose)
        restore.setContent { MaterialTheme { MediaChoiceDialog(media, 1, 5000, "Tresor", {}) { chosen = it } } }
        compose.onNodeWithText(text(R.string.select_all)).performClick()
        compose.onNodeWithText(text(R.string.media_choice_hint, 1, 5000, 1500)).assertExists()
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(text(R.string.media_choice_hint, 1, 5000, 0)).assertExists()
        compose.runOnIdle { assertEquals(null, chosen) }
    }
}
