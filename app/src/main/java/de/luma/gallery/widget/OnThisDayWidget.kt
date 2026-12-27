package de.luma.gallery.widget

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import android.view.View
import android.widget.RemoteViews
import de.luma.gallery.MainActivity
import de.luma.gallery.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import de.luma.gallery.localization.appLocale

class OnThisDayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val views = render(context.applicationContext)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (error: Exception) {
                // Ein misslungenes Widget-Update darf nicht die ganze App beenden
                android.util.Log.w("OnThisDayWidget", "update failed", error)
            } finally { pending.finish() }
        }
        nextMidnight(context)
    }

    override fun onDisabled(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(refresh(context, intArrayOf()))

    // Neuer Tag, neues Foto: ungenauer Alarm ohne Weckrecht, Android liefert ihn auch im Tiefschlaf beim nächsten Wachwerden
    // Alle Widgets statt nur der übergebenen: der Alarm ist einer für alle und FLAG_UPDATE_CURRENT ersetzt die IDs
    private fun nextMidnight(context: Context) {
        val at = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 5) }
        val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, OnThisDayWidget::class.java))
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at.timeInMillis, refresh(context, ids))
    }

    private fun refresh(context: Context, ids: IntArray) = PendingIntent.getBroadcast(context, 0,
        Intent(context, OnThisDayWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    internal fun render(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_on_this_day)
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0,
            Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        // App-Sprache statt Systemsprache (Android 10-12 kennen keine Sprache je App)
        val strings = de.luma.gallery.localization.localizedResources(context)
        fun empty(text: Int) = views.withoutPhoto().apply {
            setTextViewText(R.id.widget_title, strings.getString(text))
            setViewVisibility(R.id.widget_subtitle, View.GONE)
        }
        if (!hasWidgetMediaAccess(context)) return empty(R.string.widget_on_this_day_permission)
        val today = Calendar.getInstance()
        val (uri, timestamp) = runCatching { pickForDay(onThisDayCandidates(context, today), today) }.getOrNull()
            ?: return empty(R.string.widget_on_this_day_empty)
        val bitmap = runCatching { widgetThumbnail(context, uri) }.getOrNull() ?: return empty(R.string.widget_on_this_day_empty)
        val years = yearsAgo(timestamp, today)
        return views.apply {
            setImageViewBitmap(R.id.widget_photo, bitmap)
            setViewVisibility(R.id.widget_photo, View.VISIBLE)
            setViewVisibility(R.id.widget_icon, View.GONE)
            setTextViewText(R.id.widget_title, strings.getQuantityString(R.plurals.widget_on_this_day_years, years, years))
            setTextViewText(R.id.widget_subtitle, DateFormat.getDateInstance(DateFormat.LONG, strings.appLocale).format(Date(timestamp)))
            setViewVisibility(R.id.widget_subtitle, View.VISIBLE)
            setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 1,
                viewIntent(context, uri),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
    }
}

// Gleiche Sammlung und Zeitstempel-Regel wie GalleryRepository.loadLibrary, damit die App das Foto per ID wiederfindet
internal fun onThisDayCandidates(context: Context, today: Calendar): List<Pair<Uri, Long>> {
    val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    val selection = if (Build.VERSION.SDK_INT >= 30) "is_pending = 0 AND is_trashed = 0" else "is_pending = 0"
    val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.Images.Media.DATE_TAKEN, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.DISPLAY_NAME)
    val hidden = archivedUris(context); val dates = de.luma.gallery.data.MovedDates(context).all()
    val items = mutableListOf<Pair<Uri, Long>>()
    // Ein Kalender für alle Zeilen statt einer je Foto (die Abfrage läuft über die ganze Bibliothek)
    val reuse = Calendar.getInstance(today.timeZone)
    context.contentResolver.query(collection, projection, selection, null, "${MediaStore.MediaColumns._ID} ASC")?.use { cursor ->
        while (cursor.moveToNext()) {
            val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
            val taken = cursor.getLong(1).takeIf { it > 0 } ?: de.luma.gallery.data.MovedDates.of(dates, uri.toString(), cursor.getString(3), cursor.getLong(2) * 1000)
            if (!isOnThisDay(taken, today, reuse)) continue
            if (uri.toString() !in hidden) items += uri to taken
        }
    }
    return items
}

// Im App-Archiv Versteckte sollen nicht groß auf dem Startbildschirm erscheinen
internal fun archivedUris(context: Context): Set<String> =
    de.luma.gallery.data.markPreferences(context).getStringSet("archived", emptySet()).orEmpty()

internal fun hasWidgetMediaAccess(context: Context) =
    (if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)).any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

// Software-Bitmap in RGB_565: höchstens 600 × 600 × 2 Byte, bleibt unter der Binder-Grenze von RemoteViews
internal fun widgetThumbnail(context: Context, uri: Uri): Bitmap {
    val source = context.contentResolver.loadThumbnail(uri, Size(600, 600), null)
    val scale = minOf(1f, 600f / maxOf(source.width, source.height))
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true) else source
    return scaled.copy(Bitmap.Config.RGB_565, false)
}

// Gleiche Regel wie sameDay in ui/ReviewHome.kt: ±3 Tage über Monats- und Jahresgrenzen, nur aus früheren Jahren
// Echter Abstand statt Jahreszahl-Differenz, sonst zählt 30.12.2024 am 1.1.2026 als zwei Jahre
internal fun yearsAgo(timestamp: Long, today: Calendar) = Math.round((today.timeInMillis - timestamp) / (365.2425 * 86_400_000)).toInt().coerceAtLeast(1)

// reuse: ein Kalender für lange Listen (Aufräumen prüft die ganze Bibliothek)
internal fun isOnThisDay(timestamp: Long, today: Calendar, reuse: Calendar? = null): Boolean {
    if (timestamp <= 0) return false
    val taken = (reuse ?: Calendar.getInstance(today.timeZone)).apply { timeInMillis = timestamp }
    val gap = abs(taken.get(Calendar.DAY_OF_YEAR) - today.get(Calendar.DAY_OF_YEAR))
    // Mindestens 300 Tage zurück: sonst wäre ein Foto vom 30. Dezember am 2. Januar schon "vor 1 Jahr"
    return taken.get(Calendar.YEAR) < today.get(Calendar.YEAR) && minOf(gap, 365 - gap) <= 3 && today.timeInMillis - timestamp > 300L * 86_400_000
}

// Feste Auswahl je Kalendertag, damit das Widget über den Tag dasselbe Foto zeigt
internal fun <T> pickForDay(items: List<T>, today: Calendar): T? =
    if (items.isEmpty()) null else items[Math.floorMod(today.get(Calendar.YEAR) * 366 + today.get(Calendar.DAY_OF_YEAR), items.size)]
