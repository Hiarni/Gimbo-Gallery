package de.luma.gallery.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsSearchTest {
    private val sections = listOf(
        SearchableSection("appearance", "Darstellung Design, Farben", listOf("Design Hell Dunkel", "Tiefschwarz", "Schriftgröße Klein Groß")),
        SearchableSection("update", "Updates Nach neuer Version suchen", listOf("Automatisch suchen", "Update-Datei behalten")),
    )

    @Test fun headMatchShowsWholeSectionAndOptionMatchOnlyTheOption() {
        assertEquals(mapOf("appearance" to null), searchSettings("darstellung", sections))
        assertEquals(mapOf("appearance" to setOf(2)), searchSettings("GROSSE", sections))
        assertEquals(mapOf("update" to setOf(1)), searchSettings("  datei ", sections))
        // Tastatur ohne Umlaute
        assertEquals(mapOf("appearance" to setOf(2)), searchSettings("schriftgroesse", sections))
    }

    @Test fun everyWordMustOccurInTheSection() {
        assertEquals(mapOf("appearance" to setOf(0, 1)), searchSettings("hell schwarz", sections))
        assertEquals(emptyMap<String, Set<Int>?>(), searchSettings("hell datei", sections))
        assertEquals(mapOf("appearance" to null, "update" to null), searchSettings("  ", sections))
    }
}
