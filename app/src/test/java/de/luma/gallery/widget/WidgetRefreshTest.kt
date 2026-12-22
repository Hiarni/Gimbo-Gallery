package de.luma.gallery.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.luma.gallery.data.GalleryRepository
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// Archivieren zeichnet die Widgets sofort neu: sonst bliebe ein archiviertes Foto bis zum nächsten Alarm (Zufallsfoto bis zu 6 h) auf dem Startbildschirm
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetRefreshTest {
    @Test fun archivingRedrawsBothWidgets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val widgets = shadowOf(AppWidgetManager.getInstance(context))
        widgets.bindAppWidgetId(3, ComponentName(context, RandomPhotoWidget::class.java))
        widgets.bindAppWidgetId(4, ComponentName(context, OnThisDayWidget::class.java))
        shadowOf(context as android.app.Application).clearBroadcastIntents()
        GalleryRepository(context).saveArchived(setOf("content://media/external/images/media/1"))
        val updates = shadowOf(context).broadcastIntents.filter { it.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }
        assertEquals(setOf(RandomPhotoWidget::class.java.name, OnThisDayWidget::class.java.name), updates.map { it.component!!.className }.toSet())
    }
    // Kein eigener Task je Tipp: sonst stapelten sich Galerien, jede mit eigener Bibliotheksbeobachtung
    @Test fun tappingAWidgetDoesNotPileUpGalleryTasks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = viewIntent(context, android.net.Uri.parse("content://media/external/images/media/1"))
        assertEquals(0, intent.flags and (android.content.Intent.FLAG_ACTIVITY_NEW_DOCUMENT or android.content.Intent.FLAG_ACTIVITY_MULTIPLE_TASK))
        assertEquals(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // Kennzeichen „aus der eigenen App“: Zurück führt dann in die laufende Galerie
        assertEquals(true, intent.getBooleanExtra(de.luma.gallery.EXTRA_IN_APP, false))
    }
}
