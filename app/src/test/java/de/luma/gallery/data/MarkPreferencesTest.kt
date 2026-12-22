package de.luma.gallery.data

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Ohne ViewModel: dessen Hintergrundlesen der Markierungen könnte den Umzug sonst vor dem Testaufbau auslösen
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MarkPreferencesTest {
    // Favoriten und Archiv ziehen einmal aus „luma“ in die eigene Datei; geändert wird danach nur noch dort
    @Test fun marksMoveOutOfTheSharedSettingsOnce() {
        val app = RuntimeEnvironment.getApplication(); val luma = app.getSharedPreferences("luma", 0)
        app.getSharedPreferences("gimbo-marks", 0).edit().clear().commit()
        luma.edit().putStringSet("favorites", setOf("f")).putStringSet("archived", setOf("a")).putStringSet("imports", setOf("i")).commit()
        val repository = GalleryRepository(app)
        assertEquals(setOf("f"), repository.favorites()); assertEquals(setOf("a"), repository.archived())
        assertFalse(luma.contains("favorites") || luma.contains("archived")); assertEquals(setOf("i"), luma.getStringSet("imports", null))
        repository.saveFavorites(setOf("f", "g"))
        assertFalse(luma.contains("favorites")); assertEquals(setOf("f", "g"), GalleryRepository(app).favorites())
        assertEquals(setOf("a"), de.luma.gallery.widget.archivedUris(app))
    }
}
