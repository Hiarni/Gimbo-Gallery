package de.luma.gallery.ui

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DayLabelTest {
    private val zone = TimeZone.getTimeZone("Europe/Vienna")
    private fun at(year: Int, month: Int, day: Int, hour: Int) = Calendar.getInstance(zone).apply { clear(); set(year, month - 1, day, hour, 0) }.timeInMillis

    @Test fun relativeDaysThenDatesWithoutAndWithYear() {
        val now = at(2026, 12, 16, 9)
        fun label(ms: Long) = dayLabel(ms, Locale.GERMAN, now, zone)
        assertEquals("Heute", label(at(2026, 12, 16, 1)))
        assertEquals("Gestern", label(at(2026, 12, 15, 23)))
        assertEquals("Montag", label(at(2026, 12, 14, 12)))
        assertEquals("Sonntag, 1. November", label(at(2026, 11, 1, 12)))
        assertEquals("Freitag, 5. Dezember 2025", label(at(2025, 12, 5, 12)))
    }

    @Test fun daylightSavingChangeKeepsWholeDays() {
        // 29. März 2026: Umstellung auf Sommerzeit, der Tag hat nur 23 Stunden
        assertEquals("Gestern", dayLabel(at(2026, 3, 29, 1), Locale.GERMAN, at(2026, 3, 30, 0), zone))
    }
}
