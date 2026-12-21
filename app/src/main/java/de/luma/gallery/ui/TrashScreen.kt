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
    pinch: Boolean = true, onView: (Int, TrashSort) -> Unit = { _, _ -> }) {
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    val retention = remember(context) { de.luma.gallery.data.TrashRetention(context) }
    val now = remember(media) { System.currentTimeMillis() }
    val dueOf = remember(media) { media.associate { it.media.id to trashDue(it, retention.deadline(it.media)) } }
    val sorted = remember(media, sort, dueOf) { sortTrash(media, sort) { dueOf[it.media.id] } }
    var selected by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val selectedSet = remember(selected) { selected.toHashSet() }
    val chosen = remember(sorted, selectedSet) { sorted.filter { it.media.id in selectedSet }.map { it.media } }
    // Nach Prozessende ist die Liste kurz leer, bevor sie neu lädt: dann die Auswahl behalten
    LaunchedEffect(media) { if (media.isNotEmpty()) { val ids = media.mapTo(HashSet()) { it.media.id }; selected = selected.filter { it in ids } } }
    androidx.activity.compose.BackHandler(chosen.isNotEmpty()) { selected = emptyList() }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var shownSort by rememberSaveable { mutableStateOf(sort) }
    LaunchedEffect(sort) { if (sort != shownSort) { shownSort = sort; gridState.scrollToItem(0); listState.scrollToItem(0) } }
    var viewMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val viewColumns = columns.coerceIn(1, 5)
    val toggle: (GalleryMedia) -> Unit = { item -> selected = if (item.id in selectedSet) selected - item.id else selected + item.id }
    val ready = supported && !loading && error == null && media.isNotEmpty()
    // Quer auf dem Handy: Sortieren und Auswahl wandern in die Kopfzeile, damit das Raster Höhe behält
    val low = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp < 480 && it.screenWidthDp > it.screenHeightDp }
    val sortButton: @Composable () -> Unit = {
        Box {
        // Niedrig quer nur als Symbol: mit Text schöbe der Knopf bei großer Schrift „Mehr“ aus der Kopfzeile
        if (low) LabeledIconButton(LumaIcons.Sort, strings.getString(R.string.trash_sort) + ": " + strings.getString(sort.labelRes),
            { sortMenu = true }, enabled = !busy, active = sortMenu)
        else TextButton(onClick = { sortMenu = true }, enabled = !busy,
            modifier = Modifier.semantics { contentDescription = strings.getString(R.string.trash_sort) + ": " + strings.getString(sort.labelRes) }) {
            Icon(LumaIcons.Sort, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
            Text(strings.getString(sort.labelRes)); Icon(LumaIcons.ChevronDown, null, Modifier.size(18.dp))
        }
        DropdownMenu(sortMenu, { sortMenu = false }) {
            TrashSort.entries.forEach { option ->
                DropdownMenuItem({ Text(strings.getString(option.labelRes)) }, { onView(viewColumns, option); sortMenu = false },
                    trailingIcon = { if (option == sort) Icon(LumaIcons.Check, null) })
            }
        }
        }
    }
    val selectButton: @Composable () -> Unit = {
    TextButton(onClick = { selected = if (chosen.isNotEmpty()) emptyList() else sorted.take(MEDIA_ACTION_LIMIT).map { it.media.id } }, enabled = !busy) {
        Text(if (chosen.isNotEmpty()) strings.getString(R.string.clear_selection) else strings.getString(R.string.select_all))
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledIconButton(LumaIcons.ArrowBack, strings.getString(R.string.back), { selected = emptyList(); onBack() })
            Column(Modifier.weight(1f)) {
                Text(strings.getString(R.string.trash), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ready) Text(if (chosen.isNotEmpty()) strings.getString(R.string.trash_selected_count, chosen.size, media.size)
                    else strings.getQuantityString(R.plurals.media_count, media.size, media.size) + media.sumOf { it.media.size }.takeIf { it > 0 }
                        ?.let { " · " + android.text.format.Formatter.formatShortFileSize(context, it) }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (ready && low) { sortButton(); selectButton() }
            if (ready) Box {
                LabeledIconButton(LumaIcons.Grid, strings.getString(R.string.trash_view), { viewMenu = true }, active = viewMenu)
                DropdownMenu(viewMenu, { viewMenu = false }) {
                    Text(strings.getString(R.string.trash_view), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    TRASH_VIEWS.forEach { (count, label) ->
                        DropdownMenuItem({ Text(strings.getString(label)) }, { onView(count, sort); viewMenu = false },
                            trailingIcon = { if (count == viewColumns) Icon(LumaIcons.Check, null) })
                    }
                }
            }
            Box {
                LabeledIconButton(LumaIcons.More, strings.getString(R.string.more_actions), { moreMenu = true }, active = moreMenu)
                DropdownMenu(moreMenu, { moreMenu = false }) {
                    DropdownMenuItem({ Text(strings.getString(R.string.refresh)) }, { moreMenu = false; onRefresh() },
                        leadingIcon = { Icon(LumaIcons.Refresh, null) }, enabled = supported && !loading && !busy)
                    DropdownMenuItem({ Text(strings.getString(R.string.manage_media_access)) }, { moreMenu = false; onAccess() },
                        leadingIcon = { Icon(LumaIcons.PrivacyTip, null) }, enabled = !busy)
                }
            }
        }
        Column(Modifier.weight(1f).pageWidth(if (viewColumns == 1) 720.dp else 1200.dp)) {
            if (supported && accessLimited) Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(strings.getString(R.string.limited_access_hint), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onAccess, enabled = !busy) { Text(strings.getString(R.string.manage_media_access)) }
                }
            }
            when {
                !supported -> EmptyState(LumaIcons.DeleteOutline, strings.getString(R.string.trash_min_android), strings.getString(R.string.trash_android_10_hint))
                loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                error != null -> Box(Modifier.weight(1f)) { EmptyState(LumaIcons.Info, strings.getString(R.string.check_access), error, strings.getString(R.string.reload), onRefresh) }
                media.isEmpty() -> Box(Modifier.weight(1f)) { EmptyState(LumaIcons.DeleteOutline, strings.getString(R.string.trash_empty_title), strings.getString(R.string.trash_empty_hint)) }
                else -> {
                    if (!low) Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { sortButton() }
                        selectButton()
                    }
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
                    val limitReached = chosen.size >= MEDIA_ACTION_LIMIT
                    if (viewColumns == 1) LazyColumn(Modifier.weight(1f).then(pinchModifier).testTag("trash_list"), listState, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sorted, key = { it.media.id }) { item ->
                            val checked = item.media.id in selectedSet
                            TrashRow(item.media, dueOf[item.media.id], item.expiresAt, retention.deadline(item.media), now, checked, !busy && (checked || !limitReached)) { toggle(item.media) }
                        }
                    } else LazyVerticalGrid(GridCells.Adaptive(TRASH_TILE[viewColumns] ?: 112.dp), Modifier.weight(1f).then(pinchModifier).testTag("trash_grid"), gridState,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(sorted, key = { it.media.id }) { item ->
                            val checked = item.media.id in selectedSet
                            TrashTile(item.media, dueOf[item.media.id], now, checked, chosen.isNotEmpty(), viewColumns,
                                !busy && (checked || !limitReached)) { toggle(item.media) }
                        }
                    }
                    if (media.size > MEDIA_ACTION_LIMIT) Text(strings.getString(R.string.media_action_limit, MEDIA_ACTION_LIMIT),
                        Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // Ohne Auswahl gelten die Knöpfe für alles; Löschen fragt danach noch einmal mit Vorschau nach
                    val targets = chosen.ifEmpty { sorted.take(MEDIA_ACTION_LIMIT).map { it.media } }
                    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (low) 4.dp else 8.dp).snackbarClearance(), shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.padding(if (low) 4.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onAction(MediaAction.RESTORE, targets) }, enabled = !busy, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Text(strings.getString(if (chosen.isEmpty()) R.string.trash_restore_all else R.string.restore), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Button(onClick = { onAction(MediaAction.DELETE, targets) }, enabled = !busy, modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
                                contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Text(strings.getString(if (chosen.isEmpty()) R.string.trash_empty_all else R.string.permanently_delete), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            if (busy) Text(strings.getString(R.string.system_confirmation_busy), Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

// Mindestbreite je Größe: hochkant 2 bis 5 Spalten, quer entsprechend mehr
private val TRASH_TILE = mapOf(2 to 170.dp, 3 to 112.dp, 4 to 84.dp, 5 to 64.dp)

private val TRASH_VIEWS = listOf(1 to R.string.trash_view_list, 2 to R.string.trash_view_large, 3 to R.string.trash_view_medium,
    4 to R.string.trash_view_small, 5 to R.string.trash_view_tiny)

@Composable
private fun daysLeftLabel(due: Long?, now: Long): Pair<String, Boolean>? {
    val strings = appStrings()
    due ?: return null
    val days = ((due - now + DAY_MS - 1) / DAY_MS).toInt()
    return (if (days <= 0) strings.getString(R.string.trash_today) else strings.getQuantityString(R.plurals.trash_days_left, days, days)) to (days <= 3)
}

@Composable
private fun TrashTile(item: GalleryMedia, due: Long?, now: Long, checked: Boolean, selecting: Boolean, columns: Int, enabled: Boolean, onToggle: () -> Unit) {
    val strings = appStrings()
    val inset by animateDpAsState(if (checked) 8.dp else 0.dp, label = "trashInset")
    val corner = if (columns >= 4) 8.dp else 12.dp
    val label = daysLeftLabel(due, now)
    var failed by remember(item.id) { mutableStateOf(false) }
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(corner))
        .background(if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
        .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(item.name, label?.first).joinToString(", ") }
        .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })) {
        Box(Modifier.fillMaxSize().padding(inset).clip(RoundedCornerShape(if (checked) corner else 0.dp)), contentAlignment = Alignment.Center) {
            if (failed) Icon(if (item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else AsyncImage(item.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
            if (columns <= 4) Box(Modifier.fillMaxWidth().height(32.dp).align(Alignment.BottomCenter)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .55f)))))
        }
        if (label != null && columns <= 4) Surface(Modifier.align(Alignment.BottomStart).padding(inset + 5.dp), shape = RoundedCornerShape(50),
            color = if (label.second) MaterialTheme.colorScheme.error else Color.Black.copy(alpha = .55f),
            contentColor = if (label.second) MaterialTheme.colorScheme.onError else Color.White) {
            FitText(label.first, MaterialTheme.typography.labelSmall, Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
        } else if (label?.second == true) Box(Modifier.align(Alignment.BottomStart).padding(inset + 4.dp).size(8.dp)
            .background(MaterialTheme.colorScheme.error, androidx.compose.foundation.shape.CircleShape))
        if (item.isVideo && !failed) Icon(LumaIcons.PlayArrow, strings.getString(R.string.videos), Modifier.align(Alignment.BottomEnd).padding(inset + 5.dp).size(18.dp), tint = Color.White)
        if (selecting || checked) SelectionIndicator(if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,
            Modifier.align(Alignment.TopEnd).padding(inset + 5.dp), overMedia = true, enabled = enabled)
    }
}

@Composable
private fun TrashRow(item: GalleryMedia, due: Long?, expiresAt: Long?, appDeadline: Long?, now: Long, checked: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    val label = daysLeftLabel(due, now)
    Surface(shape = RoundedCornerShape(20.dp), color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() }).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            var failed by remember(item.id) { mutableStateOf(false) }
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                if (failed) Icon(if (item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, null, Modifier.size(28.dp))
                else AsyncImage(item.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
                if (item.isVideo && !failed) Icon(LumaIcons.PlayArrow, null, Modifier.align(Alignment.BottomEnd).padding(3.dp).size(16.dp), tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(item.album.takeIf { it.isNotBlank() }, item.size.takeIf { it > 0 }?.let { android.text.format.Formatter.formatShortFileSize(context, it) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val format = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, strings.appLocale)
                Text(expiresAt?.let { strings.getString(R.string.expiry_date, format.format(Date(it))) } ?: strings.getString(R.string.expiry_unavailable),
                    style = MaterialTheme.typography.labelMedium, color = if (label?.second == true) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                appDeadline?.let { Text(strings.getString(R.string.app_trash_deadline, format.format(Date(it))), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            RoundCheckbox(checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
fun MediaActionDialog(pending: PendingMediaAction, onDismiss: () -> Unit, onConfirm: (List<de.luma.gallery.model.GalleryMedia>) -> Unit, moving: Boolean = false, auto: Boolean = false) {
    // Papierkorb und Wiederherstellen fragt Android ohnehin selbst; ein zweiter Dialog davor wäre doppelt
    if (auto) { LaunchedEffect(pending) { onConfirm(pending.items) }; return }
    val strings = appStrings()
    val context = androidx.compose.ui.platform.LocalContext.current
    val items = pending.items
    var selected by rememberSaveable(items.map { it.id }, pending.action) { mutableStateOf(items.map { it.id }) }
    val selectedSet = remember(selected) { selected.toHashSet() }
    val chosen = items.filter { it.id in selectedSet }
    val destructive = pending.action == MediaAction.DELETE
    val title = when (pending.action) {
        MediaAction.TRASH -> strings.getString(R.string.trash_action_title)
        MediaAction.RESTORE -> strings.getString(R.string.restore_action_title)
        MediaAction.DELETE -> strings.getString(R.string.delete_action_title)
    }
    val detail = when (pending.action) {
        MediaAction.TRASH -> strings.getString(R.string.trash_action_hint)
        MediaAction.RESTORE -> strings.getString(R.string.restore_action_hint)
        MediaAction.DELETE -> strings.getString(R.string.delete_action_hint)
    }
    val tone = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val pager = androidx.compose.foundation.pager.rememberPagerState { items.size }
    val stripState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(pager.currentPage) { stripState.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0)) }
    val scope = rememberCoroutineScope()
    val toggle: (GalleryMedia) -> Unit = { item -> selected = if (item.id in selectedSet) selected - item.id else selected + item.id }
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
                    if (bytes > 0) Text(android.text.format.Formatter.formatShortFileSize(context, bytes), style = MaterialTheme.typography.bodySmall,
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
                val checked = item.id in selectedSet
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
                            Modifier.fillMaxSize().alpha(if (item.id in selectedSet) 1f else .3f), contentScale = ContentScale.Crop)
                        if (item.id in selectedSet) Icon(LumaIcons.CheckCircle, null, Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp), tint = tone)
                    }
                }
            }
    }
    val notes: @Composable () -> Unit = {
            if (!compact) Text(strings.getString(R.string.confirm_selection_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(shape = RoundedCornerShape(14.dp), color = if (destructive) MaterialTheme.colorScheme.errorContainer.copy(alpha = .55f) else MaterialTheme.colorScheme.surfaceContainerHighest) {
                Row(Modifier.fillMaxWidth().padding(if (compact) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(LumaIcons.Info, null, Modifier.size(20.dp), tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (moving) strings.getString(R.string.move_verified_short) else detail, style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
                }
            }
    }
    CompactDialog(if (moving) strings.getString(R.string.move_finish_title) else title, onDismiss, actions = {
        TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) }
        Button(onClick = { onConfirm(chosen) }, enabled = chosen.isNotEmpty(), colors = ButtonDefaults.buttonColors(containerColor = if (destructive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
            contentColor = if (destructive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary)) {
            Text(strings.getString(when (pending.action) { MediaAction.DELETE -> R.string.permanently_delete; MediaAction.RESTORE -> R.string.restore; MediaAction.TRASH -> R.string.move_to_trash }))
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
