package de.luma.gallery.data

import android.net.Uri
import coil.request.Options
import coil.size.Dimension
import coil.size.Size
import coil.request.videoFrameMillis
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
        val video = Uri.parse("content://media/external/video/media/7")
        assertNotNull(factory.create(media, Options(context, size = Size(160, 160)), loader))
        assertNotNull(factory.create(video, Options(context, size = Size(360, 360)), loader))
        assertNotNull(factory.create(video, Options(context, size = Size(640, 480)), loader))
    }

    @Test fun photoTilesDecodeTheOriginalForSharpPreviews() {
        // Androids Miniaturen sind für Rasterkacheln zu klein und zu stark komprimiert
        val factory = MediaThumbnailFetcher.Factory(context)
        val video = Uri.parse("content://media/external/video/media/7")
        assertTrue((factory.create(media, Options(context, size = Size(360, 360)), loader) as MediaThumbnailFetcher).sharp)
        assertTrue((factory.create(media, Options(context, size = Size(640, 480)), loader) as MediaThumbnailFetcher).sharp)
        assertFalse((factory.create(media, Options(context, size = Size(160, 160)), loader) as MediaThumbnailFetcher).sharp)
        assertFalse((factory.create(video, Options(context, size = Size(360, 360)), loader) as MediaThumbnailFetcher).sharp)
    }

    @Test fun onlyFastFormatsWithRespectedRotationComeFromTheOriginal() {
        // RAW stünde quer, HEIC und RAW dekodieren die ganze Datei: die bleiben bei Androids Miniatur
        assertTrue(MediaThumbnailFetcher.fromOriginal("image/jpeg"))
        assertTrue(MediaThumbnailFetcher.fromOriginal("image/webp"))
        assertTrue(MediaThumbnailFetcher.fromOriginal("image/png"))
        assertFalse(MediaThumbnailFetcher.fromOriginal("image/heic"))
        assertFalse(MediaThumbnailFetcher.fromOriginal("image/x-adobe-dng"))
        assertFalse(MediaThumbnailFetcher.fromOriginal(null))
    }

    @Test fun largeUndefinedOrForeignRequestsKeepTheNormalDecoder() {
        val factory = MediaThumbnailFetcher.Factory(context)
        assertNull(factory.create(media, Options(context, size = Size(1080, 1920)), loader))
        assertNull(factory.create(media, Options(context, size = Size.ORIGINAL), loader))
        assertNull(factory.create(media, Options(context, size = Size(Dimension(300), Dimension.Undefined)), loader))
        assertNull(factory.create(Uri.parse("content://com.other.provider/file/1"), Options(context, size = Size(200, 200)), loader))
        assertNull(factory.create(Uri.parse("file:///sdcard/a.jpg"), Options(context, size = Size(200, 200)), loader))
    }

    @Test fun specificVideoFramesStayWithTheVideoDecoder() {
        // Clip-Vorschauen im Video-Editor wollen das Bild an ihrer Startzeit, nicht die eine Miniatur des Videos
        val video = Uri.parse("content://media/external/video/media/7")
        val options = Options(context, size = Size(240, 128), parameters = coil.request.ImageRequest.Builder(context).data(video).videoFrameMillis(4_000L).build().parameters)
        assertNull(MediaThumbnailFetcher.Factory(context).create(video, options, loader))
    }
}
