package de.luma.gallery.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import kotlinx.coroutines.launch

/** Ziehgriff am rechten Rand langer Raster; erscheint beim Scrollen, sobald mehr als [LONG] Bildschirmhöhen vorhanden sind. */
@Composable
internal fun FastScroller(grid: LazyGridState, modifier: Modifier, always: Boolean = false, description: String = appStrings().getString(R.string.fast_scroller), label: (Int) -> String? = { null }) =
    FastScroller(grid, { grid.firstVisibleItemIndex }, { grid.layoutInfo.totalItemsCount }, { grid.layoutInfo.visibleItemsInfo.size }, { grid.canScrollForward }, { grid.scrollToItem(it) }, modifier, always, description, label)

@Composable
internal fun FastScroller(list: LazyListState, modifier: Modifier, always: Boolean = false, description: String = appStrings().getString(R.string.fast_scroller), label: (Int) -> String? = { null }) =
    FastScroller(list, { list.firstVisibleItemIndex }, { list.layoutInfo.totalItemsCount }, { list.layoutInfo.visibleItemsInfo.size }, { list.canScrollForward }, { list.scrollToItem(it) }, modifier, always, description, label)

private const val LONG = 3

@Composable
private fun FastScroller(state: ScrollableState, first: () -> Int, total: () -> Int, visible: () -> Int, more: () -> Boolean, scrollTo: suspend (Int) -> Unit,
    modifier: Modifier, always: Boolean, description: String, label: (Int) -> String?) {
    var dragging by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    // Wie viele Einträge zu sehen sind, schwankt mit ihrer Höhe: einmal da, bleibt der Griff bis deutlich unter der Grenze, sonst verschwände er unter dem Finger
    val before = remember(state) { booleanArrayOf(false) }
    val long by remember(state) { derivedStateOf { (held || dragging || total() > visible().coerceAtLeast(1) * (if (before[0]) LONG - 1 else LONG)).also { before[0] = it } } }
    if (!long) return
    val scope = rememberCoroutineScope()
    var fraction by remember { mutableFloatStateOf(0f) }
    val shown = always || dragging || held || state.isScrollInProgress
    // Bleibt nach dem Scrollen 3 s stehen, damit man ihn in Ruhe greifen kann; ein aufgelegter Finger hält ihn sichtbar
    val alpha by animateFloatAsState(if (shown) 1f else 0f, if (shown) tween(120) else tween(400, delayMillis = 3000), label = "scroller")
    // Der letzte Eintrag wird nie der oberste: am Ende der Liste steht der Griff trotzdem ganz unten
    fun last() = (total() - visible()).coerceAtLeast(1)
    fun positionOf() = if (!more()) 1f else (first().toFloat() / last()).coerceIn(0f, 1f)
    BoxWithConstraints(modifier.fillMaxHeight().width(if (dragging) 240.dp else 48.dp)) {
        val track = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val thumb = with(LocalDensity.current) { 64.dp.toPx() }
        // Aktuelle Spurlänge lesen: die Kopfleiste ändert die Höhe während des Ziehens
        val span by rememberUpdatedState((track - thumb).coerceAtLeast(1f))
        Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, ((if (dragging) fraction else positionOf()) * span).toInt()) }.graphicsLayer { this.alpha = alpha }
            // Unsichtbar fängt er keine Tipps ab; sichtbar lässt er sich über die ganze Höhe ziehen
            // Solange der Finger liegt, bleibt der Griff angemeldet: sonst bricht das Ausblenden eine begonnene Geste ab
            .then(if (alpha > 0f || held) Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    held = true
                    try {
                        do { val event = awaitPointerEvent() } while (event.changes.any { it.pressed })
                    } finally { held = false }
                }
            }.pointerInput(Unit) {
                detectVerticalDragGestures(onDragStart = { fraction = positionOf(); dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { change, amount ->
                    change.consume()
                    fraction = (fraction + amount / span).coerceIn(0f, 1f)
                    val target = if (fraction >= 1f) total() - 1 else (fraction * last()).toInt()
                    scope.launch { scrollTo(target.coerceAtLeast(0)) }
                }
            } else Modifier).semantics { contentDescription = description }.testTag("fast_scroller"), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val text = if (dragging) label((fraction * (total() - 1)).toInt().coerceAtLeast(0)) else null
                if (text != null) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 4.dp, modifier = Modifier.padding(end = 8.dp)) {
                    Text(text, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
                }
                // Etwas breiter als die sichtbare Lasche; mehr nähme den Knöpfen am Zeilenende die Tipps weg
                Box(Modifier.size(width = 32.dp, height = 64.dp), contentAlignment = Alignment.CenterEnd) {
                    Surface(shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp), color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(width = if (dragging) 30.dp else 24.dp, height = 48.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(LumaIcons.UnfoldMore, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                    }
                }
            }
        }
    }
}
