package de.luma.gallery.ui

import android.net.Uri
import de.luma.gallery.model.GalleryMedia
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MonthOverviewTest {
    private val zone = TimeZone.getTimeZone("Europe/Berlin")
    private fun at(year: Int, month: Int, day: Int, hour: Int = 12) = Calendar.getInstance(zone).apply { clear(); set(year, month - 1, day, hour, 0) }.timeInMillis
    private fun item(id: String, time: Long, video: Boolean = false) = GalleryMedia(id, Uri.parse("content://media/$id"), "$id.jpg", "Camera", time, isVideo = video)

    @Test fun groupsByMonthNewestFirstWithNewestPhotoAsCover() {
        val media = listOf(item("v", at(2026, 3, 20), video = true), item("a", at(2026, 3, 15)), item("b", at(2026, 3, 2)),
            item("c", at(2025, 12, 31, 23)), item("d", at(2025, 1, 1, 0)), item("x", 0))
        val tiles = monthTiles(media, zone)
        assertEquals(listOf("2026-03", "2025-12", "2025-01", UNKNOWN_MONTH), tiles.map { it.key })
        assertEquals(listOf(3, 1, 1, 1), tiles.map { it.count })
        // Neuestes Foto, nicht das neuere Video
        assertEquals("a", tiles[0].cover.id)
        assertEquals(2025 to 12, tiles[1].year to tiles[1].month)
        assertEquals(-1, tiles[3].year)
    }

    @Test fun followsOldestFirstOrder() {
        val media = listOf(item("a", at(2024, 5, 1)), item("b", at(2024, 6, 1)), item("c", at(2025, 2, 1)))
        assertEquals(listOf("2024-05", "2024-06", "2025-02"), monthTiles(media, zone).map { it.key })
    }

    @Test fun videoOnlyMonthUsesNewestVideo() {
        val media = listOf(item("v2", at(2026, 2, 9), video = true), item("v1", at(2026, 2, 3), video = true))
        assertEquals("v2", monthTiles(media, zone).single().cover.id)
    }

    @Test fun startIndicesPointAtFirstDayHeaderOrFirstItemOfMonth() {
        val days = linkedMapOf(
            "2026-03-15" to listOf(item("a", at(2026, 3, 15)), item("b", at(2026, 3, 15))),
            "2026-03-02" to listOf(item("c", at(2026, 3, 2))),
            "2026-02-28" to listOf(item("d", at(2026, 2, 28))),
            "unknown" to listOf(item("x", 0)))
        // Überschrift 0, a, b, Überschrift 3, c, Überschrift 5, d, Überschrift 7, x
        assertEquals(mapOf("2026-03" to 0, "2026-02" to 5, UNKNOWN_MONTH to 7), monthStartIndices(days, groupByDay = true, zone = zone))
        val flat = mapOf("all" to days.values.flatten())
        assertEquals(mapOf("2026-03" to 0, "2026-02" to 3, UNKNOWN_MONTH to 4), monthStartIndices(flat, groupByDay = false, zone = zone))
    }

    // 100.000 Medien: nur beim Monatswechsel formatieren, Monatsgrenzen (auch um Mitternacht und zur Zeitumstellung) bleiben richtig
    @Test fun formatsOncePerMonthAndKeepsBoundaries() {
        val times = (0 until 1200).map { at(2026, 3, 31, 23) - it * 3_600_000L } + listOf(at(2026, 4, 1, 0), at(2026, 3, 29, 2), at(2026, 2, 28, 23))
        val media = times.sortedDescending().mapIndexed { i, t -> item("m$i", t) }
        var calls = 0
        val tiles = monthTiles(media, zone) { calendar, time -> calls++; monthKey(calendar, time) }
        val expected = media.groupBy { monthKey(Calendar.getInstance(zone), it.timestamp) }
        assertEquals(expected.keys.toList(), tiles.map { it.key })
        assertEquals(expected.values.map { it.size }, tiles.map { it.count })
        assertEquals(tiles.size, calls)
    }

    // Asunción stellte am 1.10.2023 um 00:00 auf Sommerzeit um: Fotos am 1.11. kurz nach Mitternacht gehören trotzdem zum November
    @Test fun monthBoundaryAfterAMidnightClockChangeStaysAtMidnight() {
        val asuncion = TimeZone.getTimeZone("America/Asuncion")
        fun at(month: Int, day: Int, hour: Int, minute: Int) = Calendar.getInstance(asuncion).apply { clear(); set(2023, month - 1, day, hour, minute) }.timeInMillis
        val media = listOf(item("nov", at(11, 1, 0, 30)), item("oct", at(10, 15, 12, 0))).sortedByDescending { it.timestamp }
        val keys = MonthKeys(asuncion)
        assertEquals(listOf("2023-11", "2023-10"), media.reversed().map { keys.of(it.timestamp) }.reversed())
        assertEquals(listOf("2023-11", "2023-10"), monthTiles(media, asuncion).map { it.key })
    }
}
