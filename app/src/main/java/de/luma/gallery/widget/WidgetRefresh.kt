package de.luma.gallery.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import de.luma.gallery.MainActivity
import de.luma.gallery.R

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

// Der Startbildschirm wendet neue Angaben auf die bestehende Ansicht an: ohne das bliebe das vorige Foto unter dem Leertext stehen
internal fun RemoteViews.withoutPhoto() = apply {
    setImageViewResource(R.id.widget_photo, 0)
    setViewVisibility(R.id.widget_photo, View.GONE)
    setViewVisibility(R.id.widget_icon, View.VISIBLE)
}

// Tipp aufs Foto: läuft die Galerie schon, kommt er per onNewIntent als Anfrage aus der App, Zurück führt dann in die Galerie zurück
internal fun viewIntent(context: Context, uri: Uri) = Intent(Intent.ACTION_VIEW, uri).setClass(context, MainActivity::class.java)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra(de.luma.gallery.EXTRA_IN_APP, true)
