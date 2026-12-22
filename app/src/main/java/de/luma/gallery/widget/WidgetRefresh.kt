package de.luma.gallery.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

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
