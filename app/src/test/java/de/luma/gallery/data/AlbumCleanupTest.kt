package de.luma.gallery.data

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class AlbumCleanupTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val provider = MediaProvider()
    @Before fun setup() {
        ShadowContentResolver.registerProviderInternal("media", provider)
        context.getSharedPreferences("luma", 0).edit().clear().commit(); java.io.File(context.filesDir, "luma-missing-media.json").delete()
    }
    private fun item(id: Long, volume: String) = Uri.parse("content://media/external/images/media/$id").let { GalleryMedia(it.toString(), it, "$id.jpg", "Camera", 0, folder = "$volume/DCIM/") }

    @Test fun onlyMediaStoreEntriesThatAreReallyGoneCountAsVanished() = runBlocking {
        provider.images += setOf(1L, 2L)
        val ids = listOf("content://media/external/images/media/1", "content://media/external/images/media/3",
            "content://media/external/video/media/5", "demo:0", "content://com.android.externalstorage.documents/document/primary%3AImport.jpg")
        assertEquals(setOf("content://media/external/images/media/3", "content://media/external/video/media/5"), GalleryRepository(context).vanished(ids))
        // Antwortet MediaStore nicht, gilt nichts als gelöscht
        provider.unavailable = true
        assertNull(GalleryRepository(context).vanished(ids))
    }

    @Test fun cleanupNeedsFullAccessAndEveryKnownStorageAndNeverRunsOnTheFirstCheck() {
        val repository = GalleryRepository(context)
        val both = listOf(item(1, "external_primary"), item(2, "1234-abcd"))
        assertFalse(repository.canForgetMissing(both))
        shadowOf(context).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        assertFalse(repository.canForgetMissing(emptyList()))
        // Erster Lauf nach dem Update, Karte gerade ausgeworfen: nur merken, nichts vergessen
        assertFalse(repository.canForgetMissing(both.take(1)))
        assertTrue(repository.canForgetMissing(both.take(1)))
        // Taucht ein weiterer Speicher auf, bleibt er bekannt; fehlt er später, wird nichts vergessen, auch nach Monaten
        assertTrue(repository.canForgetMissing(both))
        assertFalse(repository.canForgetMissing(both.take(1)))
        assertFalse(repository.canForgetMissing(both.take(1)))
    }

    @Test fun onlyMediaMissingOnSeveralChecksOverThirtyDaysIsForgottenAndReappearingResets() = runBlocking {
        val repository = GalleryRepository(context)
        val day = 24L * 60 * 60 * 1000
        val gone = "content://media/external/images/media/3"; val back = "content://media/external/images/media/4"
        assertTrue(repository.longMissing(listOf(gone, back), 0).isEmpty())
        assertTrue(repository.longMissing(listOf(gone, back), 10 * day).isEmpty())
        assertTrue(repository.longMissing(listOf(gone, back), 29 * day).isEmpty())
        // ID 4 ist wieder da (z. B. .nomedia entfernt): ihre Wartezeit beginnt von vorn
        provider.images += 4L
        assertEquals(setOf(gone), repository.longMissing(listOf(gone, back), 30 * day))
        provider.images -= 4L
        assertTrue(repository.longMissing(listOf(back), 31 * day).isEmpty())
        assertTrue(repository.longMissing(listOf(back), 45 * day).isEmpty())
        assertTrue(repository.longMissing(listOf(back), 60 * day).isEmpty())
        assertEquals(setOf(back), repository.longMissing(listOf(back), 61 * day))
        // Zwei Prüfungen reichen nicht, auch wenn 30 Tage vergangen sind
        val late = "content://media/external/images/media/9"
        repository.longMissing(listOf(late), 100 * day)
        assertTrue(repository.longMissing(listOf(late), 200 * day).isEmpty())
    }

    class MediaProvider : ContentProvider() {
        val images = mutableSetOf<Long>()
        var unavailable = false
        override fun onCreate() = true
        override fun query(uri: Uri, projection: Array<out String>?, args: Bundle?, signal: CancellationSignal?): Cursor? {
            if (unavailable) return null
            val wanted = Regex("[0-9]+").findAll(args?.getString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION).orEmpty()).map { it.value.toLong() }.toSet()
            return MatrixCursor(arrayOf("_id")).apply { if (!uri.path.orEmpty().contains("video")) images.filter { it in wanted }.forEach { addRow(arrayOf<Any>(it)) } }
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
