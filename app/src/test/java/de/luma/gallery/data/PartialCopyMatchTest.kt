package de.luma.gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

// Halbe Kopie aus der Zeit vor der Standortfreigabe (MediaStore lieferte die Datei ohne Standort): bleibt als eigene erkannt
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PartialCopyMatchTest {
    @Test fun aPartialCopyMadeWithoutLocationIsStillRecognisedAfterTheGrant() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val original = "GPS-12.34;" + "x".repeat(4000); val redacted = "GPS-00.00;" + "x".repeat(4000)
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
                val file = File.createTempFile("media", ".jpg").apply { deleteOnExit(); writeText(if (uri.getQueryParameter("requireOriginal") != null) original else redacted) }
                return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
            override fun getType(uri: Uri): String? = "image/jpeg"
            override fun insert(uri: Uri, v: ContentValues?): Uri? = null
            override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
        }
        provider.attachInfo(app, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        val uri = Uri.parse("content://media/external/images/media/7")
        val tools = DocumentTools(app)
        val part = hashWhileActive(redacted.take(1000).byteInputStream())
        assertTrue(tools.startsWith(uri, part))
        assertTrue(tools.startsWith(uri, hashWhileActive(original.take(1000).byteInputStream())))
        assertFalse(tools.startsWith(uri, hashWhileActive("fremde Datei".byteInputStream())))
    }
}
