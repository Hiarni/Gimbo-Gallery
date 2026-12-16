package de.luma.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun comparesVersions() {
        assertTrue(Updater.newer("0.97 Beta", "1.0.0"))
        assertTrue(Updater.newer("1.0.0", "1.0.1"))
        assertTrue(Updater.newer("1.9.0", "1.10.0"))
        assertFalse(Updater.newer("1.0.0", "1.0.0"))
        assertFalse(Updater.newer("1.2.0", "1.1.9"))
        assertFalse(Updater.newer("1.0.0", "v1.0"))
    }

    @Test fun readsHiddenNotes() {
        val body = "* Sichtbar\n<!--\n- Neue Leiste · New bar\n- Update-Funktion · Update check\n-->"
        assertEquals(listOf("Neue Leiste", "Update-Funktion"), Updater.notes(body, german = true))
        assertEquals(listOf("New bar", "Update check"), Updater.notes(body, german = false))
    }
}
