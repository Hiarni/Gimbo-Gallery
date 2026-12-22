package de.luma.gallery.ui

import android.net.Uri
import de.luma.gallery.model.GalleryMedia
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.*

// Tagesgruppen: gleiches Ergebnis wie das Formatieren jedes Eintrags, auch über die Zeitumstellung, aber nur ein Datumsformat je Tag
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DayGroupsTest {
    private fun media(time: Long) = GalleryMedia("$time", Uri.parse("content://media/$time"), "$time.jpg", "", time)
    @Test fun groupsMatchFormattingEveryItemAndFormatOncePerDay() {
        val zone = TimeZone.getTimeZone("Europe/Vienna")
        // Rund um den 30. März 2025 (Umstellung auf Sommerzeit), absteigend wie im Raster, alle 7 Minuten ein Foto
        val end = 1743379200000L + 2 * 86_400_000L
        val items = (0 until 1200).map { media(end - it * 7 * 60_000L) } + media(0)
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = zone }
        val expected = items.groupBy { if (it.timestamp == 0L) "unknown" else format.format(Date(it.timestamp)) }
        var calls = 0
        val actual = dayGroups(items, zone) { calls++; format.format(Date(it)) }
        assertEquals(expected, actual)
        assertEquals(expected.keys.size - 1, calls)
    }

    // Suchvorschläge (im Hintergrund berechnet): zuletzt gesucht, dann neueste Monate, dann größte Ordner, ohne Doppelte
    @Test fun searchSuggestionsListRecentMonthsAndBiggestFolders() {
        fun item(id: String, time: Long, album: String) = GalleryMedia(id, Uri.parse("content://media/$id"), "$id.jpg", album, time)
        val utc = TimeZone.getTimeZone("UTC"); val calendar = Calendar.getInstance(utc)
        fun at(month: Int) = calendar.apply { clear(); set(2026, month - 1, 10, 12, 0) }.timeInMillis
        val default = TimeZone.getDefault(); TimeZone.setDefault(utc)
        try {
            val media = listOf(item("a", at(1), "Strand"), item("b", at(3), "Kamera"), item("c", at(2), "Kamera"), item("d", at(3), "Kamera"))
            assertEquals(listOf("Kamera", "März 2026", "Februar 2026", "Jänner 2026", "Strand"),
                searchSuggestions(media, Locale.forLanguageTag("de-AT"), listOf("Kamera")))
        } finally { TimeZone.setDefault(default) }
    }
}
