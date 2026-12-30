package de.luma.gallery

import de.luma.gallery.data.TaskRecovery
import org.junit.Assert.assertEquals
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
    @Config(sdk = [35], qualifiers = "de")
    @Test fun theTransferMessageNamesEverythingThatDidNotMove() {
        val strings = RuntimeEnvironment.getApplication().resources
        for (waiting in listOf(true, false)) for (skipped in listOf(0, 2)) for (unchanged in listOf(0, 3)) {
            val text = TransferService.doneMessage(strings, waiting, skipped, unchanged)
            assertFalse(text, ".." in text); assertEquals(text, waiting, "geprüft" in text)
            assertEquals(text, skipped > 0, "2 Dateien waren" in text); assertEquals(text, unchanged > 0, "3 Dateien lagen" in text)
        }
        assertEquals("Dateiaktion abgeschlossen", TransferService.doneMessage(strings, false, 0, 0))
    }
    @Test fun transfersStopRetryingAfterTheForegroundTimeLimit() {
        val app = RuntimeEnvironment.getApplication()
        TaskRecovery.automatic(app, "transfer", true)
        Robolectric.buildService(TransferService::class.java).create().get().onTimeout(0, 0)
        assertFalse(TaskRecovery.eligible(app, "transfer"))
    }
}
