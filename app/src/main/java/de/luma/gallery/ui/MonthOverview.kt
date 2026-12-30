package de.luma.gallery.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.R
import de.luma.gallery.localization.appLocale
import de.luma.gallery.model.GalleryMedia
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.TimeZone

internal const val UNKNOWN_MONTH = "unknown"

/** Ein Monat der Übersicht; Titelbild ist das neueste Foto (Videos nur, wenn der Monat keine Fotos hat). */
internal data class MonthTile(val key: String, val year: Int, val month: Int, val cover: GalleryMedia, val count: Int)

// Gleiches Schlüsselformat wie die Tages-Überschriften (yyyy-MM-dd), damit take(7) einer Tageskennung den Monat ergibt
internal fun monthKey(calendar: Calendar, timestamp: Long): String {
    if (timestamp == 0L) return UNKNOWN_MONTH
    calendar.timeInMillis = timestamp
    return de.luma.gallery.data.ReviewStats.monthKey(calendar)
}

/** Fasst die Liste nach Kalendermonat zusammen; Richtung wie die Liste selbst (neueste oder älteste zuerst), Unbekanntes zuletzt. */
// Formatiert nur beim Monatswechsel neu: bei 100.000 Medien lief sonst je Medium ein String.format mitten in der Zieh-Geste
internal class MonthKeys(zone: TimeZone, private val keyOf: (Calendar, Long) -> String = ::monthKey) {
    private val calendar = Calendar.getInstance(zone)
    private var start = Long.MAX_VALUE; private var end = Long.MIN_VALUE; private var cached = UNKNOWN_MONTH
    fun of(time: Long): String {
        if (time == 0L) return UNKNOWN_MONTH
        if (time < start || time >= end) {
            cached = keyOf(calendar, time)
            calendar.timeInMillis = time; calendar.set(Calendar.DAY_OF_MONTH, 1)
            // Mitternacht neu setzen nach dem Monatsschritt: fiel sie am 1. in eine Zeitumstellung, trüge add() sonst 01:00 weiter
            fun midnight() = listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND).forEach { calendar.set(it, 0) }
            midnight(); start = calendar.timeInMillis; calendar.add(Calendar.MONTH, 1); midnight(); end = calendar.timeInMillis
        }
        return cached
    }
}

internal fun monthTiles(media: List<GalleryMedia>, zone: TimeZone = TimeZone.getDefault(), keyOf: (Calendar, Long) -> String = ::monthKey): List<MonthTile> {
    val keys = MonthKeys(zone, keyOf)
    class Month(val key: String, var cover: GalleryMedia, var count: Int = 0)
    val months = HashMap<String, Month>()
    for (item in media) {
        val key = keys.of(item.timestamp)
        val month = months.getOrPut(key) { Month(key, item) }
        month.count++
        val current = month.cover
        if (current.isVideo && !item.isVideo || current.isVideo == item.isVideo && item.timestamp > current.timestamp) month.cover = item
    }
    val dated = media.filter { it.timestamp > 0 }
    val newestFirst = (dated.firstOrNull()?.timestamp ?: 0) >= (dated.lastOrNull()?.timestamp ?: 0)
    val known = months.values.filter { it.key != UNKNOWN_MONTH }.sortedBy { it.key }.let { if (newestFirst) it.reversed() else it }
    return (known + listOfNotNull(months[UNKNOWN_MONTH])).map {
        MonthTile(it.key, it.key.take(4).toIntOrNull() ?: -1, it.key.drop(5).toIntOrNull() ?: -1, it.cover, it.count)
    }
}

/** Position des ersten Rastereintrags je Monat (bei Tagesgruppen die Tages-Überschrift), gleiche Reihenfolge wie MediaGrid. */
internal fun monthStartIndices(groups: Map<String, List<GalleryMedia>>, groupByDay: Boolean, zone: TimeZone = TimeZone.getDefault()): Map<String, Int> {
    val keys = MonthKeys(zone)
    val starts = HashMap<String, Int>()
    var index = 0
    groups.forEach { (day, group) ->
        if (groupByDay) {
            starts.putIfAbsent(if (day == UNKNOWN_MONTH) UNKNOWN_MONTH else day.take(7), index)
            index += 1 + group.size
        } else group.forEach { starts.putIfAbsent(keys.of(it.timestamp), index); index++ }
    }
    return starts
}

private sealed interface MonthEntry { val key: String }
private data class YearEntry(val year: Int) : MonthEntry { override val key get() = "year:$year" }
private data class TileEntry(val tile: MonthTile, val label: String, val full: String) : MonthEntry { override val key get() = "month:${tile.key}" }

/** Kompakte Übersicht nach Jahren und Monaten; Auseinanderziehen oder Antippen springt zurück ins Raster. */
@Composable
internal fun MonthOverview(tiles: List<MonthTile>, revision: Long, state: LazyGridState, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val strings = appStrings()
    val locale = strings.appLocale
    val unknown = strings.getString(R.string.date_unknown)
    val entries = remember(tiles, locale, unknown) {
        val name = SimpleDateFormat("LLLL", locale)
        val full = SimpleDateFormat("LLLL yyyy", locale)
        val calendar = Calendar.getInstance()
        val list = ArrayList<MonthEntry>(tiles.size + 8)
        var year: Int? = null
        tiles.forEach { tile ->
            if (tile.year != year) { year = tile.year; list += YearEntry(tile.year) }
            if (tile.key == UNKNOWN_MONTH) list += TileEntry(tile, unknown, unknown)
            else {
                calendar.clear(); calendar.set(tile.year, tile.month - 1, 1, 12, 0)
                list += TileEntry(tile, name.format(calendar.time).replaceFirstChar { it.titlecase(locale) }, full.format(calendar.time))
            }
        }
        list
    }
    val open by rememberUpdatedState(onOpen)
    val currentEntries by rememberUpdatedState(entries)
    // Monat unter der Fingermitte, sonst der erste sichtbare
    fun monthAt(point: Offset): String? {
        val visible = state.layoutInfo.visibleItemsInfo.filter { (it.key as? String)?.startsWith("month:") == true }
        val hit = visible.firstOrNull { point.x >= it.offset.x && point.x < it.offset.x + it.size.width && point.y >= it.offset.y && point.y < it.offset.y + it.size.height }
            ?: visible.firstOrNull()
        return (hit?.key as? String)?.removePrefix("month:") ?: currentEntries.firstNotNullOfOrNull { (it as? TileEntry)?.tile?.key }
    }
    Box(modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(96.dp), state = state, contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize().testTag("month_overview").semantics { contentDescription = strings.getString(R.string.month_overview) }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var scale = 1f
                var done = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    // Nur Zwei-Finger-Gesten abfangen, Wischen scrollt die Übersicht weiter normal
                    if (event.changes.count { it.pressed } >= 2) {
                        scale *= event.calculateZoom()
                        if (!done && scale > 1.22f) { done = true; monthAt(event.calculateCentroid())?.let(open) }
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }) {
        items(entries, key = { it.key }, span = { if (it is YearEntry) GridItemSpan(maxLineSpan) else GridItemSpan(1) }, contentType = { it is YearEntry }) { entry ->
            when (entry) {
                is YearEntry -> Text(if (entry.year < 0) unknown else entry.year.toString(), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.titleMedium)
                is TileEntry -> Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { open(entry.tile.key) }.testTag("month:${entry.tile.key}")
                    .semantics(mergeDescendants = true) { contentDescription = entry.full }) {
                    Surface(Modifier.fillMaxWidth().aspectRatio(1f), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        AsyncImage(albumThumbnailRequest(entry.tile.cover, revision), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Text(entry.label, Modifier.padding(start = 4.dp, top = 6.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(entry.tile.count.toString(), Modifier.padding(start = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
        FastScroller(state, Modifier.align(androidx.compose.ui.Alignment.TopEnd))
    }
}
