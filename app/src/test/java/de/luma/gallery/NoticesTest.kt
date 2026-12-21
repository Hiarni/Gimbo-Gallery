package de.luma.gallery

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import de.luma.gallery.ui.PermissionSetup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de")
class NoticesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val posted get() = shadowOf(manager).allNotifications

    @Before fun setUp() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Notices.refresh(context)
    }

    private fun cloudConfigured() = context.getSharedPreferences("luma-cloud", Context.MODE_PRIVATE).edit().putString("tree", "content://drive/tree/x").commit()

    @Test fun cloudFailureMarksBackupSectionAndNotifiesOnceUntilItWorksAgain() {
        cloudConfigured()
        Notices.cloud(context, true, "Ordner fehlt")
        assertEquals(setOf("cloud"), Notices.problems)
        val notice = posted.single()
        assertEquals(Notices.CHANNEL, notice.channelId)
        assertTrue(notice.extras.getCharSequence("android.bigText").toString().contains("Ordner fehlt"))
        val open = shadowOf(notice.contentIntent).savedIntent
        assertEquals(Notices.OPEN_SETTINGS, open.getStringExtra(EXTRA_OPEN))
        assertEquals("cloud", open.getStringExtra(Notices.EXTRA_SECTION))
        assertTrue("läuft die App schon, kommt der Tipp per onNewIntent an", open.flags and android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP != 0)
        manager.cancelAll()
        Notices.cloud(context, true, "Ordner fehlt")
        assertTrue("dieselbe Störung nicht erneut melden", posted.isEmpty())
        Notices.cloud(context, false)
        assertTrue(Notices.problems.isEmpty())
    }

    @Test fun switchedOffKindShowsNeitherDotNorNotification() {
        cloudConfigured()
        Notices.enabled(context, Notices.Kind.CLOUD, false)
        Notices.cloud(context, true, "x")
        assertTrue(Notices.problems.isEmpty())
        assertTrue(posted.isEmpty())
    }

    @Test fun failedBackupWithoutFolderIsNoProblem() {
        Notices.cloud(context, true, "x")
        assertTrue(Notices.problems.isEmpty())
    }

    @Test fun missingPhotoAccessCountsOnlyAfterTheFirstSetup() {
        assertTrue(Notices.refresh(context).isEmpty())
        PermissionSetup.markDone(context)
        assertEquals(setOf("privacy"), Notices.refresh(context))
        shadowOf(context as Application).grantPermissions(*PermissionSetup.mediaPermissions().toTypedArray())
        assertTrue(Notices.refresh(context).isEmpty())
    }

    @Test fun updateNoticeListsNewsAndDisappearsOnceInstalled() {
        Notices.update(context, UpdateInfo("99.0.0", "https://example.invalid/a.apk", 1, listOf("Neu A", "Neu B")))
        val notice = posted.single()
        assertEquals("Gimbo Galerie 99.0.0 ist da", notice.extras.getCharSequence("android.title").toString())
        assertEquals("• Neu A\n• Neu B", notice.extras.getCharSequence("android.bigText").toString())
        Notices.settle(context)
        assertEquals("noch nicht installiert", 1, posted.size)
        context.getSharedPreferences("notices", Context.MODE_PRIVATE).edit().remove("sent-update").commit()
        manager.cancelAll()
        Notices.update(context, UpdateInfo(BuildConfig.VERSION_NAME, "https://example.invalid/a.apk", 1, emptyList()))
        assertEquals(1, posted.size)
        Notices.settle(context)
        assertTrue(posted.isEmpty())
    }

    @Test fun allChannelsExistInAppLanguageAndNoticesAreQuiet() {
        Notices.channels(context)
        val channels = manager.notificationChannels.associateBy { it.id }
        assertEquals("Hinweise", channels.getValue(Notices.CHANNEL).name)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channels.getValue(Notices.CHANNEL).importance)
        assertTrue(listOf("gimbo-backup", "luma-cloud", "gimbo-analysis", "luma-exports", "luma-transfers", "gimbo-vault", "luma-trash").all { it in channels })
        assertFalse(channels.getValue("luma-trash").importance == NotificationManager.IMPORTANCE_LOW)
    }

    // Ohne Benachrichtigungen bliebe die tägliche Update-Prüfung unsichtbar: dann gar nicht erst planen
    @Test fun dailyUpdateCheckNeedsNotifications() {
        fun planned() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(Notices.UPDATE_WORK).get().any { it.state == WorkInfo.State.ENQUEUED }
        Notices.schedule(context)
        assertTrue(planned())
        shadowOf(manager).setNotificationsEnabled(false)
        Notices.schedule(context)
        assertFalse(planned())
        shadowOf(manager).setNotificationsEnabled(true)
        Notices.schedule(context)
        assertTrue("nach dem Erlauben plant der nächste Start wieder", planned())
    }

    @Test fun allowingNotificationsAfterTheStartPlansTheDailyCheck() {
        fun planned() = WorkManager.getInstance(context).getWorkInfosForUniqueWork(Notices.UPDATE_WORK).get().any { it.state == WorkInfo.State.ENQUEUED }
        shadowOf(manager).setNotificationsEnabled(false)
        Notices.refresh(context)
        Notices.schedule(context)
        assertFalse(planned())
        // Freigabe im Dialog erteilt: die App kehrt zurück, ohne neu zu starten
        shadowOf(manager).setNotificationsEnabled(true)
        Notices.refresh(context)
        assertTrue(planned())
    }
}
