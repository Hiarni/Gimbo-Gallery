package de.luma.gallery.data

import android.net.Uri
import coil.request.Options
import coil.size.Dimension
import coil.size.Size
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MediaThumbnailFetcherTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val loader get() = coil.ImageLoader(context)
    private val media = Uri.parse("content://media/external/images/media/42")

    @Test fun smallMediaStoreRequestsUseTheSystemThumbnail() {
        val factory = MediaThumbnailFetcher.Factory(context)
        assertNotNull(factory.create(media, Options(context, size = Size(360, 360)), loader))
        assertNotNull(factory.create(media, Options(context, size = Size(640, 480)), loader))
    }

    @Test fun largeUndefinedOrForeignRequestsKeepTheNormalDecoder() {
        val factory = MediaThumbnailFetcher.Factory(context)
        assertNull(factory.create(media, Options(context, size = Size(1080, 1920)), loader))
        assertNull(factory.create(media, Options(context, size = Size.ORIGINAL), loader))
        assertNull(factory.create(media, Options(context, size = Size(Dimension(300), Dimension.Undefined)), loader))
        assertNull(factory.create(Uri.parse("content://com.other.provider/file/1"), Options(context, size = Size(200, 200)), loader))
        assertNull(factory.create(Uri.parse("file:///sdcard/a.jpg"), Options(context, size = Size(200, 200)), loader))
    }
}
