package de.luma.gallery.data

import androidx.media3.common.Metadata
import androidx.media3.container.Mp4LocationData
import androidx.media3.container.Mp4TimestampData
import androidx.media3.container.XmpData
import org.junit.Assert.assertEquals
import org.junit.Test

// Videokopien: Standort und XMP der Quelle fallen weg, alles andere bleibt
class VideoMetadataTest {
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    @Test fun copiesDropLocationAndXmpOnly() {
        val time = Mp4TimestampData(1L, 2L)
        val entries = mutableSetOf<Metadata.Entry>(Mp4LocationData(47.1f, 15.4f), XmpData(byteArrayOf(1, 2)), time)
        VideoExporter.withoutLocation.updateMetadataEntries(entries)
        assertEquals(setOf<Metadata.Entry>(time), entries)
    }
}
