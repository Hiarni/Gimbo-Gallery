package de.luma.gallery.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.View
import android.widget.RemoteViews
import de.luma.gallery.MainActivity
import de.luma.gallery.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.random.Random
import de.luma.gallery.localization.appLocale

// Zufälliges Foto je Widget; wechselt höchstens alle paar Stunden von selbst, über „Neu“ jederzeit
class RandomPhotoWidget : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SHUFFLE) return super.onReceive(context, intent)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { AppWidgetManager.getInstance(context).updateAppWidget(id, render(context.applicationContext, id, force = true)) }
            catch (error: Exception) { android.util.Log.w("RandomPhotoWidget", "update failed", error) }
            finally { pending.finish() }
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { ids.forEach { manager.updateAppWidget(it, render(context.applicationContext, it, force = false)) } }
            catch (error: Exception) { android.util.Log.w("RandomPhotoWidget", "update failed", error) }
            finally { pending.finish() }
        }
        schedule(context)
    }

    override fun onDeleted(context: Context, ids: IntArray) =
        prefs(context).edit().apply { ids.forEach { remove(photoKey(it)); remove(pickedKey(it)) } }.apply()

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(refresh(context, intArrayOf()))
        prefs(context).edit().clear().apply()
    }

    // Ein ungenauer Alarm ohne Weckrecht für alle Widgets, gerechnet vom ältesten Foto: häufiges Öffnen der App verschiebt den Wechsel nicht
    private fun schedule(context: Context) {
        val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, RandomPhotoWidget::class.java))
        val prefs = prefs(context)
        val at = nextChange(ids.map { prefs.getLong(pickedKey(it), 0L).takeIf { picked -> picked > 0 } }, System.currentTimeMillis())
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, refresh(context, ids))
    }

    // Eigener Anfragecode neben dem Mitternachts-Alarm von OnThisDayWidget
    private fun refresh(context: Context, ids: IntArray) = PendingIntent.getBroadcast(context, 1,
        Intent(context, RandomPhotoWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    internal fun render(context: Context, id: Int, force: Boolean): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_random_photo)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        // App-Sprache statt Systemsprache (Android 10-12 kennen keine Sprache je App)
        val strings = de.luma.gallery.localization.localizedResources(context)
        fun empty(text: Int) = views.withoutPhoto().apply {
            setTextViewText(R.id.widget_title, strings.getString(text))
            setViewVisibility(R.id.widget_caption, View.VISIBLE)
            setViewVisibility(R.id.widget_shuffle, View.GONE)
        }
        if (!hasWidgetMediaAccess(context)) return empty(R.string.widget_on_this_day_permission)
        val prefs = prefs(context)
        val now = System.currentTimeMillis()
        val stored = prefs.getLong(photoKey(id), -1L)
        var shown = if (!force && stored >= 0 && !isDue(prefs.getLong(pickedKey(id), 0L), now)) runCatching { photo(context, stored) }.getOrNull() else null
        var bitmap = shown?.let { runCatching { widgetThumbnail(context, it.uri) }.getOrNull() }
        if (bitmap == null) {
            shown = null
            // Defekte oder gerade gelöschte Dateien überspringen statt das Widget leer zu lassen
            for (attempt in 0 until 3) {
                val pick = runCatching { randomPhoto(context, stored) }.getOrNull() ?: break
                bitmap = runCatching { widgetThumbnail(context, pick.uri) }.getOrNull()
                if (bitmap != null) { shown = pick; break }
            }
            shown?.let { prefs.edit().putLong(photoKey(id), it.id).putLong(pickedKey(id), now).apply() }
        }
        val photo = shown ?: return empty(R.string.widget_random_empty)
        return views.apply {
            setImageViewBitmap(R.id.widget_photo, bitmap)
            setViewVisibility(R.id.widget_photo, View.VISIBLE)
            setViewVisibility(R.id.widget_icon, View.GONE)
            setViewVisibility(R.id.widget_shuffle, View.VISIBLE)
            if (photo.timestamp > 0) setTextViewText(R.id.widget_title, DateFormat.getDateInstance(DateFormat.LONG, strings.appLocale).format(Date(photo.timestamp)))
            setViewVisibility(R.id.widget_caption, if (photo.timestamp > 0) View.VISIBLE else View.GONE)
            setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, id,
                viewIntent(context, photo.uri),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            setOnClickPendingIntent(R.id.widget_shuffle, PendingIntent.getBroadcast(context, id,
                Intent(context, RandomPhotoWidget::class.java).setAction(ACTION_SHUFFLE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
    }

    private class Photo(val id: Long, val uri: Uri, val timestamp: Long)

    private val collection get() = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    // Gleiche Sammlung und Zeitstempel-Regel wie GalleryRepository.loadLibrary, damit die App das Foto per ID wiederfindet
    private val visible get() = if (Build.VERSION.SDK_INT >= 30) "is_pending = 0 AND is_trashed = 0" else "is_pending = 0"
    private val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.Images.Media.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DISPLAY_NAME)

    private fun android.database.Cursor.photo(context: Context) = ContentUris.withAppendedId(collection, getLong(0)).let { uri -> Photo(getLong(0), uri,
        getLong(1).takeIf { it > 0 } ?: de.luma.gallery.data.MovedDates.of(de.luma.gallery.data.MovedDates(context).all(), uri.toString(), getString(3), getLong(2) * 1000)) }

    private fun photo(context: Context, id: Long): Photo? =
        context.contentResolver.query(collection, projection, "$visible AND ${MediaStore.MediaColumns._ID} = ?", arrayOf(id.toString()), null)?.use { if (it.moveToFirst()) it.photo(context) else null }
            ?.takeIf { it.uri.toString() !in archivedUris(context) }

    // Nur der Cursor springt an eine zufällige Stelle; es wird nichts außer dieser einen Zeile gelesen
    private fun randomPhoto(context: Context, exclude: Long): Photo? =
        context.contentResolver.query(collection, projection, visible, null, "${MediaStore.MediaColumns._ID} ASC")?.use { cursor ->
            val hidden = archivedUris(context)
            repeat(10) {
                val index = pickRandom(cursor.count, Random.Default) { cursor.moveToPosition(it) && cursor.getLong(0) == exclude } ?: return null
                val pick = if (cursor.moveToPosition(index)) cursor.photo(context) else null
                if (pick != null && pick.uri.toString() !in hidden) return pick
            }
            null
        }

    private fun prefs(context: Context) = context.getSharedPreferences("widget_random_photo", Context.MODE_PRIVATE)
    private fun photoKey(id: Int) = "photo:$id"
    private fun pickedKey(id: Int) = "picked:$id"

    companion object {
        const val ACTION_SHUFFLE = "de.luma.gallery.widget.RANDOM_SHUFFLE"
    }
}

internal const val RANDOM_PHOTO_PERIOD = 6 * 3_600_000L
// Eine Stunde Spielraum: ungenaue Alarme kommen nie zu früh, aber Uhrumstellungen verschieben die Rechnung
internal const val RANDOM_PHOTO_MIN_AGE = RANDOM_PHOTO_PERIOD - 3_600_000L

/** Fällig, wenn das Foto alt genug ist oder die Uhr zurückgestellt wurde. */
internal fun isDue(pickedAt: Long, now: Long) = pickedAt <= 0 || now < pickedAt || now - pickedAt >= RANDOM_PHOTO_MIN_AGE

/** Nächster Wechsel: fällige oder neue Widgets bekommen jetzt ein Foto und sind eine Periode später dran, die anderen nach ihrem Alter. */
internal fun nextChange(pickedAt: List<Long?>, now: Long): Long =
    (pickedAt.map { if (it == null || isDue(it, now)) now + RANDOM_PHOTO_PERIOD else it + RANDOM_PHOTO_PERIOD }.minOrNull() ?: (now + RANDOM_PHOTO_PERIOD))

/** Zufällige Position, bei mehr als einem Eintrag möglichst nicht das bisherige Foto. */
internal fun pickRandom(count: Int, random: Random, isCurrent: (Int) -> Boolean): Int? {
    if (count <= 0) return null
    var index = random.nextInt(count)
    if (count > 1 && isCurrent(index)) index = (index + 1 + random.nextInt(count - 1)) % count
    return index
}
