package de.luma.gallery.ui

import android.net.Uri
import de.luma.gallery.model.GalleryMedia
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

// Monate beim Aussortieren: ein Durchlauf über die neueste-zuerst sortierte Liste, ohne Datum nicht einsortiert
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ReviewMonthsTest {
    private fun at(id: String, year: Int, month: Int) = GalleryMedia(id, Uri.parse("content://media/external/images/media/$id"), "$id.jpg", "Camera",
        Calendar.getInstance().apply { clear(); set(year, month, 15, 12, 0) }.timeInMillis)
    @Test fun monthsFollowTheNewestFirstPoolAndSkipUndatedItems() {
        assertTrue(reviewMonths(emptyList()).isEmpty())
        val undated = GalleryMedia("x", Uri.parse("content://media/external/images/media/9"), "x.jpg", "Camera", 0)
        val months = reviewMonths(listOf(at("1", 2026, 5), at("2", 2026, 5), undated, at("3", 2026, 4), at("4", 2025, 5)))
        assertEquals(listOf(2026 to 5, 2026 to 4, 2025 to 5), months.map { it.year to it.month })
        assertEquals(listOf("1", "2"), months.first().items.map { it.id })
        assertEquals(4, months.sumOf { it.items.size })
    }
}
