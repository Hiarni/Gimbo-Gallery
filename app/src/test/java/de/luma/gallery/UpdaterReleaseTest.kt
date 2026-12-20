package de.luma.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// org.json gibt es in reinen JVM-Tests nur als Attrappe
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdaterReleaseTest {
    private fun release(draft: Boolean = false, prerelease: Boolean = false, url: String = "https://github.com/Hiarni/Gimbo-Gallery/releases/download/v2.32.0/Gimbo-Gallery-2.32.0.apk",
                        name: String = "Gimbo-Gallery-2.32.0.apk") = """
        {"tag_name":"v2.32.0","draft":$draft,"prerelease":$prerelease,"body":"<!--\n- Neu · New\n-->",
         "assets":[{"name":"checksums.txt","browser_download_url":"https://example.invalid/sums","size":1},
                   {"name":"$name","browser_download_url":"$url","size":4242}]}
    """.trimIndent()

    @Test fun readsValidRelease() {
        val info = Updater.parseRelease(release())!!
        assertEquals("2.32.0", info.version)
        assertEquals("https://github.com/Hiarni/Gimbo-Gallery/releases/download/v2.32.0/Gimbo-Gallery-2.32.0.apk", info.url)
        assertEquals(4242L, info.size)
        assertEquals(1, info.notes.size)
    }

    @Test fun ignoresDraftsAndPrereleases() {
        assertNull(Updater.parseRelease(release(draft = true)))
        assertNull(Updater.parseRelease(release(prerelease = true)))
    }

    @Test fun ignoresReleaseWithoutApk() {
        assertNull(Updater.parseRelease(release(name = "Gimbo-Gallery-2.32.0.zip")))
        assertNull(Updater.parseRelease("""{"tag_name":"v2.32.0"}"""))
    }

    // Unverschlüsselt geladene APK gilt als Fehler, nicht als „aktuell“
    @Test(expected = IllegalStateException::class) fun rejectsPlainHttpDownload() {
        Updater.parseRelease(release(url = "http://example.invalid/Gimbo-Gallery-2.32.0.apk"))
    }
}
