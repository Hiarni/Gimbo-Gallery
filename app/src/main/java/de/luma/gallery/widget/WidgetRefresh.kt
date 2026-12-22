package de.luma.gallery.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import de.luma.gallery.MainActivity

// Widgets sofort neu zeichnen (Start, Archiv, Änderung der Mediathek), sonst zeigen sie Archiviertes oder in den Tresor Verschobenes bis zum nächsten Alarm.
// Das Zufallsfoto wechselt dabei nicht, solange es noch sichtbar ist
fun refreshWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context) ?: return
    listOf(OnThisDayWidget::class.java, RandomPhotoWidget::class.java).forEach { widget ->
        manager.getAppWidgetIds(ComponentName(context, widget)).takeIf { it.isNotEmpty() }?.let { ids ->
            context.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setClass(context, widget).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}

// Tipp aufs Foto: in eigener Task wie „Öffnen mit“. Sonst landete er per onNewIntent in der offenen Galerie, verdrängte Collage oder Editor, und Zurück beendete die App
internal fun viewIntent(context: Context, uri: Uri) = Intent(Intent.ACTION_VIEW, uri).setClass(context, MainActivity::class.java)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
