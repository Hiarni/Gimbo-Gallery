package de.luma.gallery.data

import org.junit.Assert.*
import org.junit.Test

// Ein Helfer für alle Prüfsummen (Kopieren, Sicherung, Duplikate, Tresor): Wert, Kopie und Obergrenze
class HashStreamTest {
    @Test fun hashesCopiesAndStopsAtTheLimit() {
        val copy = java.io.ByteArrayOutputStream()
        val print = hashStream("abc".byteInputStream(), copy)
        assertEquals(DocumentTools.Fingerprint(3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"), print)
        assertEquals("abc", copy.toString(Charsets.UTF_8.name()))
        val big = ByteArray(200_000) { 7 }
        val partial = java.io.ByteArrayOutputStream()
        assertThrows(IllegalStateException::class.java) { hashStream(big.inputStream(), partial) { check(it <= 100_000) } }
        assertTrue(partial.size() <= 100_000)
    }
}
