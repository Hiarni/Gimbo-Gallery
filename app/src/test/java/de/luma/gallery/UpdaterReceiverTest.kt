package de.luma.gallery

import android.content.Intent
import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class UpdaterReceiverTest {
    private val app = RuntimeEnvironment.getApplication()
    private fun receive(status: Int) = Updater.UpdateReceiver().onReceive(app, Intent().putExtra(PackageInstaller.EXTRA_STATUS, status))

    // Nur der Abbruch durch den Nutzer heißt „abgebrochen“, alles andere ist ein Fehler
    @Test fun onlyUserAbortCountsAsCancelled() {
        receive(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals(UpdateState.Failed(R.string.update_cancelled, null), Updater.state)
        receive(PackageInstaller.STATUS_FAILURE_STORAGE)
        assertEquals(UpdateState.Failed(R.string.update_install_failed, null), Updater.state)
        receive(PackageInstaller.STATUS_FAILURE_CONFLICT)
        assertEquals(UpdateState.Failed(R.string.update_install_failed, null), Updater.state)
    }

    // „Installieren“ noch einmal: der Abbruch der verworfenen alten Sitzung trifft die neue Installation nicht
    @Test fun anAbandonedSessionDoesNotCancelTheNewOne() {
        fun aborted(session: Int) = Updater.UpdateReceiver().onReceive(app, Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_ABORTED).putExtra(PackageInstaller.EXTRA_SESSION_ID, session))
        try {
            Updater.session = 2; Updater.confirmRequested = true
            aborted(1); assertTrue(Updater.confirmRequested)
            aborted(2); assertFalse(Updater.confirmRequested)
        } finally { Updater.session = null }
    }

    @Test fun installerAnswerClearsConfirmationRequest() {
        Updater.UpdateReceiver().onReceive(app, Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
            .putExtra(Intent.EXTRA_INTENT, Intent("android.content.pm.action.CONFIRM_INSTALL")))
        assertTrue(Updater.confirmRequested)
        // onPause löscht nur die nachzuholende Bestätigung, nicht die offene Anfrage
        Updater.pendingConfirm = null
        assertTrue(Updater.confirmRequested)
        receive(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertFalse(Updater.confirmRequested)
    }
}
