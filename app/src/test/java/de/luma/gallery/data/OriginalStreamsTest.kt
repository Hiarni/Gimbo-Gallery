package de.luma.gallery.data

import android.Manifest
import android.content.pm.ProviderInfo
import de.luma.gallery.R
import de.luma.gallery.localization.ResourceFailure
import org.junit.After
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
class OriginalStreamsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var originals: GalleryOperationsTest.OriginalProvider
    private val uri = GalleryOperationsTest.OriginalProvider.uri(1)
    @Before fun setup() {
        originals = GalleryOperationsTest.OriginalProvider(); originals.attachInfo(app, ProviderInfo().apply { authority = "media"; exported = true; grantUriPermissions = true })
        ShadowContentResolver.registerProviderInternal("media", originals); originals.add(1, byteArrayOf(1, 2, 3))
    }
    @After fun cleanup() { originals.files.values.forEach { it.delete() } }

    @Test fun strictReadingWithoutLocationAccessStopsInsteadOfReturningTheRedactedFile() {
        val vault = runCatching { OriginalStreams.open(app, uri, strict = true, denied = R.string.vault_location_required) }.exceptionOrNull() as ResourceFailure
        assertEquals(R.string.vault_location_required, vault.messageRes)
        val move = runCatching { OriginalStreams.open(app, uri, strict = true) }.exceptionOrNull() as ResourceFailure
        assertEquals(R.string.move_location_required, move.messageRes)
        assertEquals(0, originals.opens)
        // Ohne strict wie bisher: die Datei ohne Standort genügt
        assertArrayEquals(byteArrayOf(1, 2, 3), OriginalStreams.open(app, uri).use { it.readBytes() })
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_MEDIA_LOCATION)
        assertArrayEquals(byteArrayOf(1, 2, 3), OriginalStreams.open(app, uri, strict = true).use { it.readBytes() })
    }
}
