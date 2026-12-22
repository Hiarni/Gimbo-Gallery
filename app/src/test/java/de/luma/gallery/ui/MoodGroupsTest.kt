package de.luma.gallery.ui

import android.net.Uri
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Die Stimmungskarten zeigen nur Gruppen ab zwei Fotos, die besten zuerst, in fester Reihenfolge
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MoodGroupsTest {
    private fun photo(id: String) = GalleryMedia(id, Uri.parse("content://media/external/images/media/$id"), "$id.jpg", "", 0)
    @Test fun groupsNeedTwoPhotosAndListTheBestFirst() {
        val moods = PhotoMood.entries.take(2)
        val groups = groupMoods(listOf(MoodPhoto(photo("a"), moods[1], .2f), MoodPhoto(photo("b"), moods[1], .9f), MoodPhoto(photo("c"), moods[0], .5f)))
        assertEquals(listOf(moods[1]), groups.keys.toList())
        assertEquals(listOf("b", "a"), groups.getValue(moods[1]).map { it.id })
        assertTrue(groupMoods(emptyList()).isEmpty())
    }
}
