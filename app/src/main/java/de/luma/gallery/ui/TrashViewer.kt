package de.luma.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.R
import de.luma.gallery.model.*

/** Medium aus dem Papierkorb groß ansehen und durchblättern; wiederherstellen oder löschen geht direkt von hier. */
@Composable
internal fun TrashViewer(media: List<TrashMedia>, start: String, sort: TrashSort, autoPlay: Boolean, busy: Boolean, loading: Boolean, onBack: () -> Unit, onAction: (MediaAction, List<GalleryMedia>) -> Unit) {
    val strings = appStrings()
    val context = LocalContext.current
    val retention = remember(context) { de.luma.gallery.data.TrashRetention(context) }
    val now = remember(media) { System.currentTimeMillis() }
    val sorted = remember(media, sort) { sortTrash(media, sort) { trashDue(it, retention.deadline(it.media)) } }
    val leave by rememberUpdatedState(onBack)
    androidx.activity.compose.BackHandler { leave() }
    // Das letzte Medium ist wiederhergestellt oder gelöscht: zurück zur Übersicht. Beim Neuladen nach einem Prozessende ist die Liste nur kurz leer,
    // bleibt sie es nach dem Laden (anderswo geleert, Ladefehler), geht es ebenfalls zurück
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(sorted.isEmpty(), loading) { if (sorted.isNotEmpty() || loading) loaded = true else if (loaded) leave() }
    if (sorted.isEmpty()) { Box(Modifier.fillMaxSize().background(Color.Black)); return }
    LightSystemIcons()
    var controls by rememberSaveable { mutableStateOf(true) }
    ImmersiveMedia(!controls)
    val pager = rememberPagerState(sorted.indexOfFirst { it.media.id == start }.coerceAtLeast(0)) { sorted.size }
    var zoomed by remember { mutableStateOf(false) }
    var barHeight by remember { mutableIntStateOf(0) }
    val current = sorted[pager.currentPage.coerceIn(sorted.indices)]
    // Am Medium, nicht an der Seitenzahl: rückt nach dem Löschen ein Video nach, bleibt die Seite gleich und das Wischen gesperrt
    LaunchedEffect(current.media.id) { zoomed = false }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize().testTag("trash_pager"), userScrollEnabled = !zoomed, key = { sorted[it].media.id }) { page ->
            val item = sorted[page].media
            var failed by remember(item.uri) { mutableStateOf(false) }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                when {
                    failed -> Text(strings.getString(R.string.trash_item_gone), Modifier.padding(32.dp), color = Color.White)
                    // Nur das sichtbare Video hält einen Player offen
                    item.isVideo && page == pager.settledPage -> VideoPlayer(item, onError = { failed = true }, autoPlay = autoPlay, showControls = controls,
                        onSurfaceTap = { controls = !controls }, controlInsetPx = if (controls) barHeight else 0)
                    else -> ZoomPhoto(item, page == pager.currentPage, { controls = !controls }, { if (!item.isVideo) failed = true }) { if (page == pager.currentPage) zoomed = it }
                }
            }
        }
        if (controls) {
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Black.copy(alpha = .6f), Color.Transparent)))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(LumaIcons.ArrowBack, strings.getString(R.string.back), tint = Color.White) }
                Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(current.media.name, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val due = trashDue(current, retention.deadline(current.media))
                    Text(listOfNotNull(current.media.album.takeIf { it.isNotBlank() }, due?.let { daysLeftLabel(it, now)?.first }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = .8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("${pager.currentPage + 1} / ${sorted.size}", Modifier.padding(end = 10.dp), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .8f))
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { barHeight = it.height }.snackbarClearance()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .75f))))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                TrashButtons({ onAction(MediaAction.RESTORE, listOf(current.media)) }, { onAction(MediaAction.DELETE, listOf(current.media)) }, !busy && !loading, Modifier.widthIn(max = 480.dp).fillMaxWidth())
            }
        }
    }
}

// Zwei Finger oder Doppeltipp zoomen; bei normaler Größe gehört das Wischen dem Blättern
@Composable
private fun ZoomPhoto(item: GalleryMedia, active: Boolean, onTap: () -> Unit, onError: () -> Unit, onZoomed: (Boolean) -> Unit) {
    val context = LocalContext.current
    var zoom by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    val tap by rememberUpdatedState(onTap)
    val report by rememberUpdatedState(onZoomed)
    LaunchedEffect(active) { if (!active) { zoom = 1f; offset = Offset.Zero } }
    LaunchedEffect(zoom > 1.01f) { report(zoom > 1.01f) }
    fun limit(value: Offset, width: Int, height: Int) = if (zoom <= 1.01f) Offset.Zero else
        Offset(value.x.coerceIn(-width * (zoom - 1) / 2, width * (zoom - 1) / 2), value.y.coerceIn(-height * (zoom - 1) / 2, height * (zoom - 1) / 2))
    Box(Modifier.fillMaxSize().clipToBounds().pointerInput(item.id) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } > 1 || zoom > 1.01f) {
                    val before = zoom
                    zoom = (before * event.calculateZoom()).coerceIn(1f, 6f)
                    val centroid = event.calculateCentroid(useCurrent = false)
                    val focus = if (centroid == Offset.Unspecified) Offset.Zero else centroid - Offset(size.width / 2f, size.height / 2f)
                    offset = limit(focus - (focus - offset) * (zoom / before) + event.calculatePan(), size.width, size.height)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }.pointerInput(item.id) {
        detectTapGestures(onDoubleTap = { point ->
            val focus = point - Offset(size.width / 2f, size.height / 2f)
            if (zoom > 1.01f) { zoom = 1f; offset = Offset.Zero } else { zoom = 2.5f; offset = limit(focus * -1.5f, size.width, size.height) }
        }, onTap = { tap() })
    }) {
        AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(2048).build(), item.name,
            Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y },
            contentScale = ContentScale.Fit, onError = { onError() })
    }
}
