package de.luma.gallery.ui

import de.luma.gallery.R
import de.luma.gallery.localization.appLocale
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY_MS = 86_400_000L

/** Die frühere von Android-Frist und eigener Aufbewahrungsfrist. */
internal fun trashDue(item: TrashMedia, appDeadline: Long?): Long? = listOfNotNull(item.expiresAt, appDeadline).minOrNull()

/** Restliche Tage, aufgerundet; bis drei Tage gilt ein Medium als „läuft bald ab“. */
internal fun trashDays(due: Long, now: Long): Int = ((due - now + DAY_MS - 1) / DAY_MS).toInt()
internal fun expiresSoon(due: Long?, now: Long): Boolean = due != null && trashDays(due, now) <= 3

internal fun sortTrash(items: List<TrashMedia>, sort: TrashSort, due: (TrashMedia) -> Long?): List<TrashMedia> = when (sort) {
    TrashSort.EXPIRES -> items.sortedWith(compareBy<TrashMedia> { due(it) ?: Long.MAX_VALUE }.thenBy { it.media.name.lowercase() })
    // Androids Frist ist immer Löschzeitpunkt plus 30 Tage, die eigene Frist hängt von der Einstellung beim Löschen ab
    TrashSort.RECENT -> items.sortedWith(compareByDescending<TrashMedia> { it.expiresAt ?: Long.MIN_VALUE }.thenBy { it.media.name.lowercase() })
    TrashSort.LARGEST -> items.sortedWith(compareByDescending<TrashMedia> { it.media.size }.thenBy { it.media.name.lowercase() })
    TrashSort.NAME -> items.sortedBy { it.media.name.lowercase() }
}

@Composable
fun TrashScreen(media: List<TrashMedia>, loading: Boolean, error: String?, accessLimited: Boolean,
    supported: Boolean, busy: Boolean, onBack: () -> Unit, onRefresh: () -> Unit, onAccess: () -> Unit,
    onAction: (MediaAction, List<GalleryMedia>) -> Unit, columns: Int = 3, sort: TrashSort = TrashSort.EXPIRES,
    pinch: Boolean = true, onView: (Int, TrashSort) -> Unit = { _, _ -> }, days: Int = 30, onPeriod: () -> Unit = {}, onOpen: (GalleryMedia) -> Unit = {}) {
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    val retention = remember(context) { de.luma.gallery.data.TrashRetention(context) }
    val now = remember(media) { System.currentTimeMillis() }
    val dueOf = remember(media) { media.associate { it.media.id to trashDue(it, retention.deadline(it.media)) } }
    val sorted = remember(media, sort, dueOf) { sortTrash(media, sort) { dueOf[it.media.id] } }
    val overdue = remember(media) { retention.due(media, now) }
    var selected by rememberIdList(boundedTransferIds) { emptyList() }
    val selectedSet = remember(selected) { selected.toHashSet() }
    val chosen = remember(sorted, selectedSet) { sorted.filter { it.media.id in selectedSet }.map { it.media } }
    // Nach Prozessende ist die Liste kurz leer, bevor sie neu lädt: dann die Auswahl behalten
    LaunchedEffect(media) { if (media.isNotEmpty()) { val ids = media.mapTo(HashSet()) { it.media.id }; selected = selected.filter { it in ids } } }
    val selecting = chosen.isNotEmpty()
    androidx.activity.compose.BackHandler(selecting) { selected = emptyList() }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var shownSort by rememberSaveable { mutableStateOf(sort) }
    LaunchedEffect(sort) { if (sort != shownSort) { shownSort = sort; gridState.scrollToItem(0); listState.scrollToItem(0) } }
    var viewMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    val viewColumns = columns.coerceIn(1, 5)
    val toggle: (GalleryMedia) -> Unit = { item -> selected = if (item.id in selectedSet) selected - item.id else selected + item.id }
    val tap: (GalleryMedia) -> Unit = { item -> if (selecting) toggle(item) else onOpen(item) }
    val all = remember(sorted) { sorted.map { it.media } }
    // Auch beim Neuladen, solange die alte Liste dasteht: sonst rückten Menüzeilen unter dem Finger nach
    val ready = supported && error == null && media.isNotEmpty()
    // Löschen und Zurückholen nur mit frischer Liste: eine alte kann Fotos nennen, die längst wieder in der Galerie sind
    val fresh = !busy && !loading
    val low = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp }
    // Schmal oder mit großer Schrift bliebe für den Titel kein Platz: „Leeren“ und „Ansicht“ stehen dann im Menü
    val roomy = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / androidx.compose.ui.platform.LocalDensity.current.fontScale >= 330
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selecting) LabeledIconButton(LumaIcons.Close, strings.getString(R.string.clear_selection), { selected = emptyList() })
            else LabeledIconButton(LumaIcons.ArrowBack, strings.getString(R.string.back), { selected = emptyList(); onBack() })
            Column(Modifier.weight(1f)) {
                Text(if (selecting) strings.getString(R.string.selected_count, chosen.size) else strings.getString(R.string.trash),
                    style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ready) {
                    val size = (if (selecting) chosen else all).sumOf { it.size }.takeIf { it > 0 }?.let { shortSize(context, it) }
                    Text(listOfNotNull(if (selecting) null else strings.getQuantityString(R.plurals.media_count, media.size, media.size), size).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
            if (selecting) TextButton(onClick = { selected = all.map { it.id } }, enabled = fresh && chosen.size < media.size) { Text(strings.getString(R.string.select_all)) }
            else {
                if (ready && roomy) TextButton(onClick = { onAction(MediaAction.DELETE, all) }, enabled = fresh, contentPadding = PaddingValues(horizontal = 8.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(strings.getString(R.string.trash_empty_short)) }
                Box {
                    if (ready && roomy) LabeledIconButton(LumaIcons.Grid, strings.getString(R.string.trash_view), { viewMenu = true }, active = viewMenu)
                    DropdownMenu(viewMenu, { viewMenu = false }) {
                        MenuTitle(strings.getString(R.string.trash_sort))
                        TrashSort.entries.forEach { option ->
                            DropdownMenuItem({ Text(strings.getString(option.labelRes)) }, { onView(viewColumns, option); viewMenu = false },
                                trailingIcon = { if (option == sort) Icon(LumaIcons.Check, null) })
                        }
                        HorizontalDivider()
                        MenuTitle(strings.getString(R.string.trash_view))
                        TRASH_VIEWS.forEach { (count, label) ->
                            DropdownMenuItem({ Text(strings.getString(label)) }, { onView(count, sort); viewMenu = false },
                                trailingIcon = { if (count == viewColumns) Icon(LumaIcons.Check, null) })
                        }
                    }
                }
                Box {
                    LabeledIconButton(LumaIcons.More, strings.getString(R.string.more_actions), { moreMenu = true }, active = moreMenu)
                    DropdownMenu(moreMenu, { moreMenu = false }) {
                        if (ready) {
                            DropdownMenuItem({ Text(strings.getString(R.string.select_all)) }, { moreMenu = false; selected = all.map { it.id } },
                                leadingIcon = { Icon(LumaIcons.CheckCircle, null) }, enabled = fresh)
                            DropdownMenuItem({ Text(strings.getString(R.string.trash_restore_all)) }, { moreMenu = false; onAction(MediaAction.RESTORE, all) },
                                leadingIcon = { Icon(LumaIcons.Undo, null) }, enabled = fresh)
                            if (!roomy) DropdownMenuItem({ Text(strings.getString(R.string.trash_view)) }, { moreMenu = false; viewMenu = true },
                                leadingIcon = { Icon(LumaIcons.Grid, null) })
                            if (!roomy) DropdownMenuItem({ Text(strings.getString(R.string.trash_empty_all)) }, { moreMenu = false; onAction(MediaAction.DELETE, all) },
                                leadingIcon = { Icon(LumaIcons.DeleteOutline, null) }, enabled = fresh,
                                colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error, leadingIconColor = MaterialTheme.colorScheme.error))
                        }
                        DropdownMenuItem({ Text(strings.getString(R.string.refresh)) }, { moreMenu = false; onRefresh() },
                            leadingIcon = { Icon(LumaIcons.Refresh, null) }, enabled = supported && !loading && !busy)
                        DropdownMenuItem({ Text(strings.getString(R.string.manage_media_access)) }, { moreMenu = false; onAccess() },
                            leadingIcon = { Icon(LumaIcons.PrivacyTip, null) }, enabled = !busy)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).pageWidth(if (viewColumns == 1) 720.dp else 1200.dp)) {
            if (supported && accessLimited) TrashNotice(strings.getString(R.string.limited_access_hint), strings.getString(R.string.manage_media_access), onAccess, !busy)
            // Vor dem Neuladen steht die alte Liste noch da: nur beim ersten Laden den Kreis zeigen, sonst blitzt die Seite nach jeder Aktion
            when {
                !supported -> EmptyState(LumaIcons.DeleteOutline, strings.getString(R.string.trash_min_android), strings.getString(R.string.trash_android_10_hint))
                loading && media.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                error != null -> Box(Modifier.weight(1f)) { EmptyState(LumaIcons.Info, strings.getString(R.string.check_access), error, strings.getString(R.string.reload), onRefresh) }
                media.isEmpty() -> Box(Modifier.weight(1f)) { EmptyState(LumaIcons.DeleteOutline, strings.getString(R.string.trash_empty_title), strings.getString(R.string.trash_empty_hint)) }
                else -> {
                    var pinchScale by remember { mutableFloatStateOf(1f) }
                    val pinchModifier = if (!pinch) Modifier else Modifier.pointerInput(viewColumns, sort) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            pinchScale = 1f
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.none { it.pressed }) break
                                if (event.changes.count { it.pressed } >= 2) {
                                    pinchScale *= event.calculateZoom()
                                    if (pinchScale > 1.25f || pinchScale < .8f) {
                                        val next = (viewColumns + if (pinchScale > 1f) -1 else 1).coerceIn(1, 5)
                                        if (next != viewColumns) { onView(next, sort); event.changes.forEach { it.consume() }; break }
                                        pinchScale = 1f
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    // Hinweis auf die Frist; Überfälliges löscht die App nie von selbst, sie bietet es hier an
                    val notice: @Composable () -> Unit = {
                        if (overdue.isNotEmpty()) TrashNotice(strings.getQuantityString(R.plurals.trash_overdue, overdue.size, overdue.size),
                            strings.getString(R.string.permanently_delete), { onAction(MediaAction.DELETE, overdue) }, fresh, urgent = true)
                        else TrashNotice(if (days in 1..29) strings.getQuantityString(R.plurals.trash_info_days, days, days) else strings.getString(R.string.trash_info),
                            strings.getString(R.string.trash_change_period), onPeriod, true)
                    }
                    // Nach Frist sortiert zeigt sich in zwei Gruppen, was bald verschwindet; sonst bleibt es eine Liste
                    val soon = if (sort == TrashSort.EXPIRES) sorted.filter { expiresSoon(dueOf[it.media.id], now) } else emptyList()
                    val groups = if (soon.isEmpty()) listOf(null to sorted) else listOf(strings.getString(R.string.trash_sort_expires) to soon,
                        strings.getString(R.string.trash_later) to sorted.drop(soon.size)).filter { it.second.isNotEmpty() }
                    if (viewColumns == 1) Box(Modifier.weight(1f)) {
                        LazyColumn(Modifier.fillMaxSize().then(pinchModifier).testTag("trash_list"), listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item(key = "notice") { notice() }
                        groups.forEach { (title, items) ->
                            if (title != null) item(key = "group:$title") { TrashGroup(title, items.size) }
                            items(items, key = { it.media.id }) { item ->
                                TrashRow(item.media, dueOf[item.media.id], item.expiresAt, retention.deadline(item.media), now, item.media.id in selectedSet, selecting, !busy, { tap(item.media) }) { toggle(item.media) }
                            }
                        }
                    }
                        FastScroller(listState, Modifier.align(Alignment.TopEnd))
                    } else Box(Modifier.weight(1f)) {
                        LazyVerticalGrid(GridCells.Adaptive(TRASH_TILE[viewColumns] ?: 112.dp), Modifier.fillMaxSize().then(pinchModifier).testTag("trash_grid"), gridState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item(key = "notice", span = { GridItemSpan(maxLineSpan) }) { notice() }
                        groups.forEach { (title, items) ->
                            if (title != null) item(key = "group:$title", span = { GridItemSpan(maxLineSpan) }) { TrashGroup(title, items.size) }
                            items(items, key = { it.media.id }) { item ->
                                TrashTile(item.media, dueOf[item.media.id], now, item.media.id in selectedSet, selecting, viewColumns, !busy, { tap(item.media) }) { toggle(item.media) }
                            }
                        }
                    }
                        FastScroller(gridState, Modifier.align(Alignment.TopEnd))
                    }
                    if (selecting) Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (low) 4.dp else 8.dp).snackbarClearance(), shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        TrashButtons({ onAction(MediaAction.RESTORE, chosen) }, { onAction(MediaAction.DELETE, chosen) }, fresh, Modifier.padding(if (low) 4.dp else 8.dp))
                    }
                }
            }
            if (busy) Text(strings.getString(R.string.system_confirmation_busy), Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MenuTitle(text: String) = Text(text, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)

@Composable
private fun TrashGroup(title: String, count: Int) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() },
    verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrashNotice(text: String, action: String, onAction: () -> Unit, enabled: Boolean, urgent: Boolean = false) {
    Surface(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(18.dp),
        color = if (urgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer) {
        FlowRow(Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall,
                color = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onAction, enabled = enabled, contentPadding = PaddingValues(horizontal = 10.dp),
                colors = if (urgent) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer) else ButtonDefaults.textButtonColors()) { Text(action) }
        }
    }
}

/** Wiederherstellen und Löschen nebeneinander, in der Auswahl und in der großen Ansicht gleich. */
@Composable
internal fun TrashButtons(onRestore: () -> Unit, onDelete: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val strings = appStrings()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onRestore, Modifier.weight(1.25f).heightIn(min = 48.dp), enabled = enabled, contentPadding = PaddingValues(horizontal = 10.dp)) {
            Icon(LumaIcons.Undo, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            FitText(strings.getString(R.string.trash_bring_back), MaterialTheme.typography.labelLarge)
        }
        Button(onDelete, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled, contentPadding = PaddingValues(horizontal = 10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
            Icon(LumaIcons.DeleteOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            FitText(strings.getString(R.string.delete), MaterialTheme.typography.labelLarge)
        }
    }
}

// Antippen öffnet oder schaltet die Auswahl um, Gedrückthalten wählt aus
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Modifier.trashClick(checked: Boolean, selecting: Boolean, enabled: Boolean, onTap: () -> Unit, onToggle: () -> Unit): Modifier {
    val strings = appStrings()
    return semantics { selected = checked }.combinedClickable(enabled = enabled, onClickLabel = strings.getString(if (selecting) R.string.trash_select_item else R.string.trash_open_item),
        onLongClickLabel = strings.getString(R.string.trash_select_item), onLongClick = onToggle, onClick = onTap)
}

// Mindestbreite je Größe: hochkant 2 bis 5 Spalten, quer entsprechend mehr
private val TRASH_TILE = mapOf(2 to 170.dp, 3 to 112.dp, 4 to 84.dp, 5 to 64.dp)

private val TRASH_VIEWS = listOf(1 to R.string.trash_view_list, 2 to R.string.trash_view_large, 3 to R.string.trash_view_medium,
    4 to R.string.trash_view_small, 5 to R.string.trash_view_tiny)

@Composable
internal fun daysLeftLabel(due: Long?, now: Long): Pair<String, Boolean>? {
    val strings = appStrings()
    due ?: return null
    val days = trashDays(due, now)
    return (if (days <= 0) strings.getString(R.string.trash_today) else strings.getQuantityString(R.plurals.trash_days_left, days, days)) to expiresSoon(due, now)
}

@Composable
private fun TrashTile(item: GalleryMedia, due: Long?, now: Long, checked: Boolean, selecting: Boolean, columns: Int, enabled: Boolean, onTap: () -> Unit, onToggle: () -> Unit) {
    val strings = appStrings()
    val inset by animateDpAsState(if (checked) 8.dp else 0.dp, label = "trashInset")
    val corner = if (columns >= 4) 8.dp else 12.dp
    val label = daysLeftLabel(due, now)
    var failed by remember(item.id) { mutableStateOf(false) }
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(corner))
        .background(if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
        .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(item.name, label?.first).joinToString(", ") }
        .trashClick(checked, selecting, enabled, onTap, onToggle)) {
        Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(if (checked) corner else 0.dp)), contentAlignment = Alignment.Center) {
            if (failed) Icon(if (item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else AsyncImage(item.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
            if (columns <= 4 && item.isVideo) Box(Modifier.fillMaxWidth().height(32.dp).align(Alignment.BottomCenter)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .55f)))))
        }
        // Die Tage stehen nur dort, wo es eilt; bei allen anderen wären sie überall gleich
        if (label?.second == true && columns <= 4) Surface(Modifier.align(Alignment.BottomStart).padding(inset + 5.dp), shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) {
            FitText(label.first, MaterialTheme.typography.labelSmall, Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
        } else if (label?.second == true) Box(Modifier.align(Alignment.BottomStart).padding(inset + 4.dp).size(8.dp)
            .background(MaterialTheme.colorScheme.error, androidx.compose.foundation.shape.CircleShape))
        if (item.isVideo && !failed) Icon(LumaIcons.PlayArrow, strings.getString(R.string.videos), Modifier.align(Alignment.BottomEnd).padding(inset + 5.dp).size(18.dp), tint = Color.White)
        if (selecting || checked) SelectionIndicator(if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,
            Modifier.align(Alignment.TopEnd).padding(inset + 5.dp), overMedia = true, enabled = enabled)
    }
}

@Composable
private fun TrashRow(item: GalleryMedia, due: Long?, expiresAt: Long?, appDeadline: Long?, now: Long, checked: Boolean, selecting: Boolean, enabled: Boolean, onTap: () -> Unit, onToggle: () -> Unit) {
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    val label = daysLeftLabel(due, now)
    Surface(shape = RoundedCornerShape(20.dp), color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().trashClick(checked, selecting, enabled, onTap, onToggle).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            var failed by remember(item.id) { mutableStateOf(false) }
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                if (failed) Icon(if (item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, null, Modifier.size(28.dp))
                else AsyncImage(item.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
                if (item.isVideo && !failed) Icon(LumaIcons.PlayArrow, null, Modifier.align(Alignment.BottomEnd).padding(3.dp).size(16.dp), tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(item.album.takeIf { it.isNotBlank() }, item.size.takeIf { it > 0 }?.let { shortSize(context, it) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val format = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, strings.appLocale)
                Text(expiresAt?.let { strings.getString(R.string.expiry_date, format.format(Date(it))) } ?: strings.getString(R.string.expiry_unavailable),
                    style = MaterialTheme.typography.labelMedium, color = if (label?.second == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                appDeadline?.let { Text(strings.getString(R.string.app_trash_deadline, format.format(Date(it))), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (selecting) RoundCheckbox(checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
fun MediaActionDialog(pending: PendingMediaAction, onDismiss: () -> Unit, onConfirm: (List<de.luma.gallery.model.GalleryMedia>) -> Unit, moving: Boolean = false, auto: Boolean = false) {
    // Wann das gilt, entscheidet startsWithoutQuestion
    if (auto) { LaunchedEffect(pending) { onConfirm(pending.items) }; return }
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    val items = pending.items
    // Gemerkt wird nur, was abgewählt ist: das bleibt auch bei tausenden Medien klein
    var kept by rememberSaveable(items.size, items.firstOrNull()?.id, pending.action) { mutableStateOf(emptyList<String>()) }
    val keptSet = remember(kept) { kept.toHashSet() }
    val chosen = remember(items, keptSet) { items.filter { it.id !in keptSet } }
    var oneByOne by rememberSaveable(items.size, items.firstOrNull()?.id, pending.action) { mutableStateOf(false) }
    val destructive = pending.action == MediaAction.DELETE
    val detail = when {
        moving -> strings.getString(R.string.move_verified_short)
        destructive -> chosen.sumOf { it.size }.takeIf { it > 0 }?.let { strings.getString(R.string.confirm_delete_hint_size, shortSize(context, it)) }
            ?: strings.getString(R.string.confirm_delete_hint)
        pending.action == MediaAction.TRASH -> strings.getString(R.string.confirm_trash_hint)
        else -> ""
    }
    val button = when (pending.action) {
        MediaAction.DELETE -> strings.getQuantityString(R.plurals.confirm_delete_button, chosen.size.coerceAtLeast(1), chosen.size)
        MediaAction.RESTORE -> strings.getString(R.string.restore)
        MediaAction.TRASH -> strings.getString(R.string.move_to_trash)
    }
    if (!oneByOne) {
        val title = if (moving) strings.getString(R.string.move_finish_title) else strings.getQuantityString(when (pending.action) {
            MediaAction.DELETE -> R.plurals.confirm_delete_title; MediaAction.TRASH -> R.plurals.confirm_trash_title; MediaAction.RESTORE -> R.plurals.confirm_restore_title }, chosen.size, chosen.size)
        ConfirmSheet(title, onDismiss, button, { onConfirm(chosen) }, destructive, chosen.isNotEmpty(), header = { MediaPeek(chosen, destructive) }) {
            if (detail.isNotEmpty()) SheetText(detail)
            if (items.size > 1) SheetLink(strings.getString(R.string.confirm_one_by_one)) { oneByOne = true }
        }
        return
    }
    val tone = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val pager = androidx.compose.foundation.pager.rememberPagerState { items.size }
    val stripState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(pager.currentPage) { stripState.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0)) }
    val scope = rememberCoroutineScope()
    val toggle: (GalleryMedia) -> Unit = { item -> kept = if (item.id in keptSet) kept - item.id else kept + item.id }
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp < 500 && it.screenWidthDp > it.screenHeightDp }
    val header: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!compact) Surface(Modifier.size(44.dp), shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (destructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer) {
                    Box(contentAlignment = Alignment.Center) { Icon(if (pending.action == MediaAction.RESTORE) LumaIcons.Undo else LumaIcons.DeleteOutline, null, Modifier.size(24.dp)) }
                }
                Column(Modifier.weight(1f)) {
                    Text(strings.getQuantityString(R.plurals.media_count, chosen.size, chosen.size), style = MaterialTheme.typography.titleMedium)
                    val bytes = chosen.sumOf { it.size }
                    if (bytes > 0) Text(shortSize(context, bytes), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (items.size > 1) Text("${pager.currentPage + 1} / ${items.size}", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
    }
    val preview: @Composable (Modifier) -> Unit = { modifier ->
            androidx.compose.foundation.pager.HorizontalPager(pager, modifier.testTag("confirm_pager"),
                pageSpacing = 8.dp, key = { items[it].id }) { index ->
                val item = items[index]
                val checked = item.id !in keptSet
                var failed by remember(item.uri) { mutableStateOf(false) }
                val fade by androidx.compose.animation.core.animateFloatAsState(if (checked) 1f else .35f, label = "confirmFade")
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(Color.Black)
                    .border(if (checked) 2.dp else 1.dp, if (checked) tone else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                    .semantics { contentDescription = strings.getString(R.string.confirm_select_media, index + 1, items.size) + ", " + item.name.take(100) }
                    .toggleable(checked, role = Role.Checkbox) { toggle(item) }) {
                    if (failed) Icon(if (item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, null, Modifier.align(Alignment.Center).size(48.dp), tint = Color.White)
                    else AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(1080).build(), null, Modifier.fillMaxSize().alpha(fade),
                        contentScale = ContentScale.Fit, onError = { failed = true }, onSuccess = { failed = false })
                    if (item.isVideo && !failed) Surface(Modifier.align(Alignment.Center), shape = androidx.compose.foundation.shape.CircleShape, color = Color.Black.copy(alpha = .5f)) {
                        Icon(LumaIcons.PlayArrow, null, Modifier.padding(10.dp).size(28.dp), tint = Color.White)
                    }
                    if (!checked) Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text(strings.getString(R.string.confirm_kept), Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    Box(Modifier.fillMaxWidth().height(44.dp).align(Alignment.BottomCenter)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .7f)))))
                    Text(item.name, Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(.8f),
                        style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    SelectionIndicator(if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,
                        Modifier.align(Alignment.TopEnd).padding(10.dp), overMedia = true)
                }
            }
    }
    val strip: @Composable () -> Unit = {
            if (items.size > 1) LazyRow(state = stripState, horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                items(items.size, key = { items[it].id }) { index ->
                    val item = items[index]
                    val current = index == pager.currentPage
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
                        .border(if (current) 2.dp else 0.dp, if (current) MaterialTheme.colorScheme.onSurface else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = item.name) { scope.launch { pager.animateScrollToPage(index) } }
                        .semantics { contentDescription = item.name }) {
                        AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(160).build(), null,
                            Modifier.fillMaxSize().alpha(if (item.id !in keptSet) 1f else .3f), contentScale = ContentScale.Crop)
                        if (item.id !in keptSet) Icon(LumaIcons.CheckCircle, null, Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp), tint = tone)
                    }
                }
            }
    }
    val notes: @Composable () -> Unit = {
            if (!compact) Text(strings.getString(R.string.confirm_selection_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(shape = RoundedCornerShape(14.dp), color = if (destructive) MaterialTheme.colorScheme.errorContainer.copy(alpha = .55f) else MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(Modifier.fillMaxWidth().padding(if (compact) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(LumaIcons.Info, null, Modifier.size(20.dp), tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(detail, style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
                }
            }
    }
    CompactDialog(strings.getString(R.string.confirm_one_by_one), onDismiss, actions = {
        TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) }
        Button(onClick = { onConfirm(chosen) }, enabled = chosen.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            contentColor = if (destructive) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary)) {
            Text(button)
        }
    }) {
        // Quer reicht die Höhe nicht für Bild und Angaben untereinander: Bild links, Angaben rechts
        if (compact) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Platz, den CompactDialog quer nach Leisten, Titel und Knöpfen übrig lässt
            preview(Modifier.weight(1f).height(((androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 80) * .9f - 140).coerceIn(120f, 260f).dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { header(); strip(); notes() }
        } else { header(); preview(Modifier.fillMaxWidth().height(260.dp)); strip(); notes() }
    }
}
