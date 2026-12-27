package de.luma.gallery.widget

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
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

    // Wie beim Zufallsfoto: im App-Archiv Verstecktes erscheint nicht groß auf dem Startbildschirm
    @Test fun skipsArchivedPhotos() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ShadowContentResolver.registerProviderInternal("media", MediaProvider(listOf(
            1L to day(2020, Calendar.DECEMBER, 17).timeInMillis,
            2L to day(2024, Calendar.DECEMBER, 18).timeInMillis,
            3L to day(2026, Calendar.JUNE, 1).timeInMillis)))
        val today = day(2026, Calendar.DECEMBER, 17)
        assertEquals(listOf(1L, 2L), onThisDayCandidates(context, today).map { it.first.lastPathSegment!!.toLong() })
        de.luma.gallery.data.markPreferences(context).edit().putStringSet("archived", setOf("content://media/external/images/media/2")).commit()
        assertEquals(setOf("content://media/external/images/media/2"), archivedUris(context))
        assertEquals(listOf(1L), onThisDayCandidates(context, today).map { it.first.lastPathSegment!!.toLong() })
    }

    // Verschoben und ohne Aufnahmezeit: es gilt das gemerkte Datum wie in der Galerie, nicht das der Kopie
    @Test fun movedPhotosKeepTheirDay() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ShadowContentResolver.registerProviderInternal("media", MediaProvider(listOf(5L to 0L)))
        val taken = day(2022, Calendar.DECEMBER, 17).timeInMillis
        de.luma.gallery.data.MovedDates(context).record(mapOf("content://media/external/images/media/5" to (taken to "A.jpg")))
        assertEquals(listOf(taken), onThisDayCandidates(context, day(2026, Calendar.DECEMBER, 17)).map { it.second })
    }

    class MediaProvider(private val rows: List<Pair<Long, Long>>) : ContentProvider() {
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
            MatrixCursor(requireNotNull(projection)).apply {
                rows.forEach { (id, taken) -> addRow(projection.map<String, Any?> { column -> when (column) { "_id" -> id; "datetaken" -> taken; "_display_name" -> "A.jpg"; "date_added" -> 1_790_000_000L; else -> 0L } }.toTypedArray()) }
            }
        override fun getType(uri: Uri) = "image/jpeg"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
