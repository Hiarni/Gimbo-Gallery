package de.luma.gallery

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class UpdaterCleanupTest {
    private val app = RuntimeEnvironment.getApplication()
    private fun apk() = File(File(app.cacheDir, "update").apply { mkdirs() }, "Gimbo-Gallery.apk").apply { writeText("apk") }

    @Test fun deletesLeftoverUpdateFileByDefault() {
        val file = apk()
        assertFalse(Updater.keepFile(app))
        Updater.cleanup(app)
        assertFalse(file.exists())
    }

    @Test fun keepsUpdateFileWhenWanted() {
        val file = apk()
        Updater.keepFile(app, true)
        Updater.cleanup(app)
        assertTrue(file.exists())
        Updater.keepFile(app, false)
        Updater.cleanup(app)
        assertFalse(file.exists())
    }
}
