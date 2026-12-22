package de.luma.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// org.json gibt es in reinen JVM-Tests nur als Attrappe
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdaterReleaseTest {
    // Eigener Testschlüssel statt des Gimbo-Schlüssels, dessen privater Teil nur am PC des Herausgebers liegt
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val key = Base64.getEncoder().encodeToString(pair.public.encoded)
    private val sha = "ab".repeat(32)
    // Wie gimbo-sign.exe: r||s (64 Bytes) statt DER
    private fun sign(text: String): String {
        val der = Signature.getInstance("SHA256withECDSA").run { initSign(pair.private); update(text.toByteArray()); sign() }
        var i = 2; if (der[1].toInt() and 0x80 != 0) i += der[1].toInt() and 0x7f
        fun part(): ByteArray { val len = der[i + 1].toInt(); val v = der.copyOfRange(i + 2, i + 2 + len); i += 2 + len
            return ByteArray(32).also { v.takeLast(32).toByteArray().copyInto(it, 32 - minOf(32, v.size)) } }
        return Base64.getEncoder().encodeToString(part() + part())
    }
    private fun release(draft: Boolean = false, prerelease: Boolean = false, url: String = "https://github.com/Hiarni/Gimbo-Gallery/releases/download/v2.32.0/Gimbo-Gallery-2.32.0.apk",
                        name: String = "Gimbo-Gallery-2.32.0.apk", signature: String? = sign("Gimbo-Gallery-2.32.0.apk\n$sha"), digest: String = sha) = """
        {"tag_name":"v2.32.0","draft":$draft,"prerelease":$prerelease,"body":"<!--\n- Neu · New\n-->${signature?.let { "\\n<!-- gimbo-signature\\n$name $it\\n-->" } ?: ""}",
         "assets":[{"name":"checksums.txt","browser_download_url":"https://example.invalid/sums","size":1},
                   {"name":"$name","browser_download_url":"$url","size":4242,"digest":"sha256:$digest"}]}
    """.trimIndent()
    private fun parse(json: String) = Updater.parseRelease(json, key)

    @Test fun readsValidRelease() {
        val info = parse(release())!!
        assertEquals("2.32.0", info.version)
        assertEquals("https://github.com/Hiarni/Gimbo-Gallery/releases/download/v2.32.0/Gimbo-Gallery-2.32.0.apk", info.url)
        assertEquals(4242L, info.size)
        assertEquals(1, info.notes.size)
        assertEquals(sha, info.sha256)
    }

    // Nur ein Release mit gültiger Gimbo-Signatur über genau dieses Paket ist installierbar (sha256 gesetzt)
    @Test fun unsignedOrForeignSignedReleasesAreNotInstallable() {
        assertEquals("", parse(release(signature = null))!!.sha256)
        assertEquals("", parse(release(digest = "cd".repeat(32)))!!.sha256)
        assertEquals("", parse(release(signature = sign("Gimbo-Gallery-2.31.0.apk\n$sha")))!!.sha256)
        assertEquals("", Updater.parseRelease(release())!!.sha256)
    }

    // Unverändert (304) gilt die gemerkte Antwort; GitHubs Abfragegrenze ist kein Verbindungsfehler
    @Test fun unchangedAnswersReuseTheCacheAndTheRateLimitIsNamed() {
        assertEquals("cached", Updater.releaseText(304, "cached") { error("read") })
        assertEquals("fresh", Updater.releaseText(200, "cached") { "fresh" })
        assertThrows(Updater.RateLimited::class.java) { Updater.releaseText(403, "cached") { "x" } }
        assertThrows(Updater.RateLimited::class.java) { Updater.releaseText(429, null) { "x" } }
        assertThrows(IllegalStateException::class.java) { Updater.releaseText(304, null) { "x" } }
    }

    @Test fun ignoresDraftsAndPrereleases() {
        assertNull(parse(release(draft = true)))
        assertNull(parse(release(prerelease = true)))
    }

    @Test fun ignoresReleaseWithoutApk() {
        assertNull(parse(release(name = "Gimbo-Gallery-2.32.0.zip")))
        assertNull(parse("""{"tag_name":"v2.32.0"}"""))
    }

    // Unverschlüsselt geladene APK gilt als Fehler, nicht als „aktuell“
    @Test(expected = IllegalStateException::class) fun rejectsPlainHttpDownload() {
        parse(release(url = "http://example.invalid/Gimbo-Gallery-2.32.0.apk"))
    }
}
