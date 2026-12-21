package de.luma.gallery.data

import de.luma.gallery.model.PhotoRecipe
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Entwürfe liegen in „luma“, das bei jedem Start ganz gelesen wird: sie dürfen nicht ohne Grenze wachsen
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DraftCleanupTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("luma", 0)

    @Test fun anUnchangedRecipeLeavesNoDraft() {
        prefs.edit().clear().commit()
        val repository = GalleryRepository(app)
        repository.saveRecipe("seen", PhotoRecipe())
        assertFalse(prefs.contains("recipe:seen"))
        repository.saveRecipe("edited", PhotoRecipe(saturation = .5f))
        repository.saveRecipe("edited", PhotoRecipe())
        assertFalse(prefs.contains("recipe:edited"))
    }
    @Test fun draftsOfGoneMediaCanBeListedAndCleared() {
        prefs.edit().clear().putString("recipe:a", "{}").putString("videoRecipe:b", "{}").putStringSet("favorites", setOf("a")).commit()
        val repository = GalleryRepository(app)
        assertEquals(setOf("a", "b"), repository.draftIds())
        repository.clearDrafts(listOf("b"))
        assertEquals(setOf("a"), repository.draftIds())
        assertTrue(prefs.contains("favorites"))
    }
}
