package de.luma.gallery

import de.luma.gallery.data.TaskRecovery
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ServiceTimeoutTest {
    // Androids Zeitlimit für den Dienst: danach nicht bei jedem Entsperren automatisch neu starten und wieder scheitern
    @Test fun theVaultStopsRetryingAfterTheForegroundTimeLimit() {
        val app = RuntimeEnvironment.getApplication()
        TaskRecovery.automatic(app, "vault", true)
        Robolectric.buildService(VaultService::class.java).create().get().onTimeout(0, 0)
        assertFalse(TaskRecovery.eligible(app, "vault"))
    }
    @Test fun transfersStopRetryingAfterTheForegroundTimeLimit() {
        val app = RuntimeEnvironment.getApplication()
        TaskRecovery.automatic(app, "transfer", true)
        Robolectric.buildService(TransferService::class.java).create().get().onTimeout(0, 0)
        assertFalse(TaskRecovery.eligible(app, "transfer"))
    }
}
