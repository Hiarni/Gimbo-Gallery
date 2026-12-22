package de.luma.gallery

import de.luma.gallery.data.BackupController
import de.luma.gallery.data.BackupSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Das stille Update beendet die App: nicht mitten in einer Sicherung, einem Export, einer Übertragung oder im Tresor
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpdaterBusyTest {
    private val info = UpdateInfo("99.0.0", "https://github.com/Hiarni/Gimbo-Gallery/releases/download/v99.0.0/Gimbo-Gallery.apk", 1, emptyList())
    @After fun reset() { BackupController.update(BackupSnapshot()); Updater.state = UpdateState.Idle }

    @Test fun runningWorkHoldsTheInstallBack() {
        BackupController.update(BackupSnapshot(running = true))
        Updater.state = UpdateState.Available(info)
        Updater.install(RuntimeEnvironment.getApplication())
        assertEquals(UpdateState.Failed(R.string.update_wait_for_tasks, info), Updater.state)
    }
}
