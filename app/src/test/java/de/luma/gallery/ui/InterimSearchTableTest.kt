package de.luma.gallery.ui

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

// Neue Bibliothek während der Suche: bis ihre Tabelle fertig ist, filtert die vorige weiter, statt kurz alles zu zeigen
class InterimSearchTableTest {
    private val old = Triple(listOf("a"), Locale.GERMAN, mapOf("a" to "urlaub"))
    @Test fun thePreviousTableBridgesTheRecalculationOnlyWhereItIsSafe() {
        assertSame(old, interimSearchTable(old, null, true, Locale.GERMAN))
        val fresh = Triple(listOf("a", "b"), Locale.GERMAN, mapOf("a" to "urlaub", "b" to "strand"))
        assertSame(fresh, interimSearchTable(old, fresh, true, Locale.GERMAN))
        // Außerhalb der Suche hielte sie die vorige Bibliothek im Speicher; aus der leeren Liste kennt sie keine ID; andere Sprache, andere Texte
        assertNull(interimSearchTable(old, null, false, Locale.GERMAN))
        assertNull(interimSearchTable(Triple(emptyList<String>(), Locale.GERMAN, emptyMap()), null, true, Locale.GERMAN))
        assertNull(interimSearchTable(old, null, true, Locale.ENGLISH))
    }
}
