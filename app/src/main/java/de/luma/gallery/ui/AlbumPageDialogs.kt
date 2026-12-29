package de.luma.gallery.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import de.luma.gallery.R
import de.luma.gallery.model.AlbumSort
import de.luma.gallery.model.GalleryMedia

// Gleicher Cache-Schlüssel wie im Medienraster: überschriebene Dateien zeigen sofort das neue Bild statt eines alten aus dem Speicher
@Composable
internal fun albumThumbnailRequest(media: GalleryMedia, revision: Long, crossfade: Boolean = false): ImageRequest {
    val context = LocalContext.current
    return remember(media.uri, media.dateModified, media.size, revision, crossfade) {
        ImageRequest.Builder(context).data(media.uri).memoryCacheKey("${media.uri}:$revision:${media.dateModified}:${media.size}").diskCacheKey(de.luma.gallery.data.TileCache.stamp(media)).crossfade(crossfade).build()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumSortButton(sort: AlbumSort, onSort: (AlbumSort) -> Unit, onArrange: () -> Unit, enabled: Boolean = true) {
    val strings = appStrings()
    var open by remember { mutableStateOf(false) }
    Box {
        TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(strings.getString(R.string.albums2_sorted_by, strings.getString(sort.labelRes))) } }, state = rememberTooltipState()) {
            IconButton(onClick = { open = true }, enabled = enabled) { Icon(LumaIcons.Sort, strings.getString(R.string.albums2_sort)) }
        }
        DropdownMenu(open, { open = false }) {
            AlbumSort.entries.forEach { option ->
                DropdownMenuItem(text = { Text(strings.getString(option.labelRes)) }, onClick = { open = false; onSort(option) },
                    leadingIcon = { if (option == sort) Icon(LumaIcons.Check, null) else Spacer(Modifier.size(24.dp)) },
                    modifier = Modifier.semantics { selected = option == sort })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(strings.getString(R.string.albums2_arrange)) }, onClick = { open = false; onArrange() },
                leadingIcon = { Icon(LumaIcons.DragHandle, null) })
        }
    }
}

// Titelbild aus den Medien des Albums wählen; "Automatisch" folgt immer dem neuesten Medium
@Composable
internal fun AlbumCoverDialog(name: String, items: List<GalleryMedia>, chosen: String?, revision: Long, onDismiss: () -> Unit, onChoose: (String?) -> Unit) {
    val strings = appStrings()
    val sorted = remember(items) { items.sortedByDescending { it.timestamp } }
    val current = chosen?.takeIf { id -> items.any { it.id == id } }
    CompactDialog(strings.getString(R.string.albums2_cover_title, name), onDismiss, actions = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) } }) {
        FilterChip(current == null, { onChoose(null) }, { Text(strings.getString(R.string.albums2_cover_auto)) },
            leadingIcon = { if (current == null) Icon(LumaIcons.Check, null, Modifier.size(18.dp)) else Icon(LumaIcons.AutoAwesome, null, Modifier.size(18.dp)) })
        if (sorted.isEmpty()) Text(strings.getString(R.string.albums2_cover_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyVerticalGrid(GridCells.Adaptive(88.dp), Modifier.fillMaxWidth().heightIn(max = 440.dp).testTag("album_cover_grid"),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(sorted, key = { it.id }) { media ->
                val isCurrent = media.id == current
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(if (isCurrent) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
                    .clickable(role = Role.Button) { onChoose(media.id) }.semantics { selected = isCurrent }) {
                    AsyncImage(albumThumbnailRequest(media, revision), media.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (media.isVideo) Icon(LumaIcons.PlayArrow, null, Modifier.align(Alignment.BottomStart).padding(4.dp).size(18.dp), tint = Color.White)
                    if (isCurrent) Icon(LumaIcons.CheckCircle, strings.getString(R.string.albums2_cover_current),
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                        tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

// Eigene Reihenfolge festlegen: am Griff ziehen oder mit Pfeilen schieben, je Gruppe getrennt
@Composable
internal fun AlbumArrangeDialog(albums: List<AlbumCard>, folders: List<AlbumCard>, onDismiss: () -> Unit, onSave: (albums: List<AlbumCard>, folders: List<AlbumCard>) -> Unit) {
    val strings = appStrings()
    // Ungespeichertes Umordnen übersteht das Drehen: gesichert wird die Reihenfolge der Schlüssel
    val albumList = rememberSaveable(saver = arrangeSaver(albums)) { albums.toMutableStateList() }
    val folderList = rememberSaveable(saver = arrangeSaver(folders)) { folders.toMutableStateList() }
    CompactDialog(strings.getString(R.string.albums2_arrange), onDismiss, actions = {
        TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) }
        TextButton(onClick = { onSave(albumList.toList(), folderList.toList()) }) { Text(strings.getString(R.string.save)) }
    }) {
        Text(strings.getString(R.string.albums2_arrange_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (albumList.isNotEmpty()) ArrangeGroup(strings.getString(R.string.my_albums), albumList)
        if (folderList.isNotEmpty()) ArrangeGroup(strings.getString(R.string.device_folders), folderList)
    }
}

@Composable
private fun ArrangeGroup(title: String, list: MutableList<AlbumCard>) {
    val strings = appStrings()
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(1) }
    Column {
        Text(title, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        list.forEachIndexed { index, card ->
            key(card.key) {
                val active = dragged == card.key
                Row(Modifier.fillMaxWidth().onSizeChanged { rowHeight = it.height.coerceAtLeast(1) }.zIndex(if (active) 1f else 0f)
                    .graphicsLayer { translationY = if (active) offset else 0f }.clip(RoundedCornerShape(12.dp))
                    .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(LumaIcons.DragHandle, strings.getString(R.string.albums2_drag, card.name), Modifier.size(48.dp).padding(12.dp).pointerInput(card.key) {
                        detectDragGestures(onDragStart = { dragged = card.key; offset = 0f }, onDragEnd = { dragged = null; offset = 0f }, onDragCancel = { dragged = null; offset = 0f }) { change, amount ->
                            change.consume(); offset += amount.y
                            // Über die halbe Zeilenhöhe hinaus tauscht die Zeile mit der Nachbarin, die Verschiebung bleibt optisch unter dem Finger
                            val i = list.indexOfFirst { it.key == card.key }
                            if (offset > rowHeight / 2f && i in 0 until list.lastIndex) { list.add(i + 1, list.removeAt(i)); offset -= rowHeight }
                            else if (offset < -rowHeight / 2f && i > 0) { list.add(i - 1, list.removeAt(i)); offset += rowHeight }
                        }
                    }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(card.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(strings.getQuantityString(R.plurals.media_count, card.items.size, card.items.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { list.add(index - 1, list.removeAt(index)) }, enabled = index > 0) { Icon(LumaIcons.ArrowUpward, strings.getString(R.string.move_up) + ": " + card.name) }
                    IconButton(onClick = { list.add(index + 1, list.removeAt(index)) }, enabled = index < list.lastIndex) { Icon(LumaIcons.ArrowDownward, strings.getString(R.string.move_down) + ": " + card.name) }
                }
            }
        }
    }
}

private fun arrangeSaver(cards: List<AlbumCard>) = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<AlbumCard>, String>(
    save = { list -> list.map { it.key } },
    restore = { keys -> (keys.mapNotNull { key -> cards.find { it.key == key } } + cards.filter { it.key !in keys }).toMutableStateList() })
