package de.luma.gallery.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class OnThisDayWidgetTest {
    private fun day(year: Int, month: Int, date: Int, hour: Int = 12) = Calendar.getInstance().apply { clear(); set(year, month, date, hour, 0) }

    @Test fun matchesNearbyDaysOfEarlierYearsOnly() {
        val today = day(2026, Calendar.DECEMBER, 17)
        assertTrue(isOnThisDay(day(2020, Calendar.DECEMBER, 17).timeInMillis, today))
        assertTrue(isOnThisDay(day(2025, Calendar.DECEMBER, 14).timeInMillis, today))
        assertTrue(isOnThisDay(day(2025, Calendar.DECEMBER, 20).timeInMillis, today))
        assertFalse(isOnThisDay(day(2025, Calendar.DECEMBER, 21).timeInMillis, today))
        assertFalse(isOnThisDay(day(2026, Calendar.DECEMBER, 17).timeInMillis, today))
        assertFalse(isOnThisDay(0, today))
    }

    @Test fun wrapsAcrossYearEnd() {
        val today = day(2026, Calendar.JANUARY, 1)
        assertTrue(isOnThisDay(day(2024, Calendar.DECEMBER, 30).timeInMillis, today))
        assertFalse(isOnThisDay(day(2024, Calendar.DECEMBER, 20).timeInMillis, today))
        assertEquals(1, yearsAgo(day(2024, Calendar.DECEMBER, 30).timeInMillis, today))
        assertEquals(6, yearsAgo(day(2020, Calendar.JANUARY, 1).timeInMillis, today))
    }

    @Test fun pickIsStableWithinADayAndChangesNextDay() {
        val items = listOf("a", "b", "c", "d")
        assertNull(pickForDay(emptyList<String>(), day(2026, Calendar.MAY, 1)))
        assertEquals(pickForDay(items, day(2026, Calendar.MAY, 1, 0)), pickForDay(items, day(2026, Calendar.MAY, 1, 23)))
        assertTrue(pickForDay(items, day(2026, Calendar.MAY, 1)) != pickForDay(items, day(2026, Calendar.MAY, 2)))
    }
}
