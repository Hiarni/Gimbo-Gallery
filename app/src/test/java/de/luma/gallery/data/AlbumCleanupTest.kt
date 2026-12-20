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
        context.getSharedPreferences("luma", 0).edit().clear().commit()
    }
    private fun item(id: Long, volume: String) = Uri.parse("content://media/external/images/media/$id").let { GalleryMedia(it.toString(), it, "$id.jpg", "Camera", 0, folder = "$volume/DCIM/") }

    @Test fun onlyMediaStoreEntriesThatAreReallyGoneCountAsVanished() = runBlocking {
        provider.images += setOf(1L, 2L)
        val ids = listOf("content://media/external/images/media/1", "content://media/external/images/media/3",
            "content://media/external/video/media/5", "demo:0", "content://com.android.externalstorage.documents/document/primary%3AImport.jpg")
        assertEquals(setOf("content://media/external/images/media/3", "content://media/external/video/media/5"), GalleryRepository(context).vanished(ids))
        // Antwortet MediaStore nicht, gilt nichts als gelöscht
        provider.unavailable = true
        assertTrue(GalleryRepository(context).vanished(ids).isEmpty())
    }

    @Test fun cleanupNeedsFullAccessAndEveryRecentlySeenStorage() {
        val repository = GalleryRepository(context)
        val day = 24L * 60 * 60 * 1000
        val both = listOf(item(1, "external_primary"), item(2, "1234-abcd"))
        assertFalse(repository.canForgetMissing(both, 0))
        shadowOf(context).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        assertFalse(repository.canForgetMissing(emptyList(), 0))
        assertTrue(repository.canForgetMissing(both, 0))
        // SD-Karte ausgeworfen: ihre Medien fehlen nur vorübergehend
        assertFalse(repository.canForgetMissing(both.take(1), 10 * day))
        assertTrue(repository.canForgetMissing(both, 11 * day))
        assertFalse(repository.canForgetMissing(both.take(1), 40 * day))
        // Nach 30 Tagen ohne die Karte wird wieder aufgeräumt
        assertTrue(repository.canForgetMissing(both.take(1), 42 * day))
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
