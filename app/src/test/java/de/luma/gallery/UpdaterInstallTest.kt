package de.luma.gallery

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest

// Die Installationsschranke: ein Paket mit falscher Prüfsumme oder ohne gültiges APK wird gelöscht und nie an den Installer gegeben
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdaterInstallTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val bytes = ByteArray(4096) { (it * 7).toByte() }
    private lateinit var server: ServerSocket
    private val url get() = "http://127.0.0.1:${server.localPort}/Gimbo-Gallery-99.0.0.apk"
    // Kleinster HTTP-Server: liefert jedem Aufruf dasselbe Paket
    @Before fun serve() {
        server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        Thread {
            while (!server.isClosed) runCatching { server.accept().use { socket ->
                val reader = socket.getInputStream().bufferedReader()
                while (reader.readLine().orEmpty().isNotEmpty()) Unit
                onRequest()
                socket.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(bytes); flush() }
            } }
        }.apply { isDaemon = true }.start()
    }
    @Volatile private var onRequest: () -> Unit = {}
    @After fun stop() { server.close(); Updater.state = UpdateState.Idle; de.luma.gallery.data.BackupController.update(de.luma.gallery.data.BackupSnapshot()) }
    private fun hex(data: ByteArray) = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
    private fun install(sha: String): UpdateInfo {
        val info = UpdateInfo("99.0.0", url, bytes.size.toLong(), emptyList(), sha)
        Updater.state = UpdateState.Available(info)
        Updater.install(app)
        return info
    }
    private fun nothingInstalled() {
        assertTrue(app.packageManager.packageInstaller.mySessions.isEmpty())
        assertTrue(Updater.folder(app).listFiles().orEmpty().isEmpty())
    }
    // Eine Sicherung, die während des Downloads startet, hält das Update zurück: sonst beendet es die App mitten darin
    @Test fun workStartedDuringTheDownloadHoldsTheInstallBack() {
        onRequest = { de.luma.gallery.data.BackupController.update(de.luma.gallery.data.BackupSnapshot(running = true)) }
        val info = install(hex(bytes))
        assertEquals(UpdateState.Failed(R.string.update_wait_for_tasks, info), Updater.state)
        nothingInstalled()
    }
    @Test fun aWrongChecksumIsDeletedAndNeverInstalled() {
        val info = install("0".repeat(64))
        assertEquals(UpdateState.Failed(R.string.update_invalid, info), Updater.state)
        nothingInstalled()
    }
    @Test fun aMatchingChecksumThatIsNoApkIsNotInstalledEither() {
        val info = install(hex(bytes))
        assertEquals(UpdateState.Failed(R.string.update_invalid, info), Updater.state)
        nothingInstalled()
    }
}
