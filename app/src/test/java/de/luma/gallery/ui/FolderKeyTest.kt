package de.luma.gallery.ui

import org.junit.Assert.*
import org.junit.Test

// Ordner löschen aus den Alben: DCIM/Camera und Pictures/Camera heißen gleich, gemeint ist nur einer
class FolderKeyTest {
    @Test fun onlyTheFolderAtTheExactPlaceMatches() {
        val key = "external_primary/Pictures/Camera/"
        assertTrue(folderKeyMatches("primary:Pictures/Camera", key))
        assertFalse(folderKeyMatches("primary:DCIM/Camera", key))
        assertFalse(folderKeyMatches("1A2B-3C4D:Pictures/Camera", key))
        assertTrue(folderKeyMatches("1A2B-3C4D:DCIM/Camera", "1a2b-3c4d/DCIM/Camera/"))
        assertFalse(folderKeyMatches("Camera", "Camera"))
        assertEquals("Pictures/Camera", folderKeyLabel(key))
    }
}
