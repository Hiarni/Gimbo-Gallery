package de.luma.gallery.ui

import de.luma.gallery.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.model.*

enum class FolderAction(val label:Int) { DELETE(R.string.delete), RENAME(R.string.rename), MOVE(R.string.move_file), COPY(R.string.copy_file) }

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AlbumsScreen(albums: List<VirtualAlbum>, library: List<GalleryMedia>, loading: Boolean, error: String?, busy: Boolean,
    onOpen: (String) -> Unit, onFolder: (String) -> Unit, onCreate: (String) -> Unit,
    onRename: (String, String) -> Unit, onDelete: (String) -> Unit,
    order:List<String> = emptyList(),onOrder:(List<String>)->Unit={},onDeleteAlbums:(Set<String>)->Unit={ids->ids.forEach(onDelete)},
    onManageFolder:(String)->Unit={},columns:Int=2,onColumns:(Int)->Unit={},
    onFolderAction:(String,FolderAction)->Unit={name,_->onManageFolder(name)},onAtTop:(Boolean)->Unit={},importedReferences:Set<String> = emptySet(),onOpenImports:()->Unit={},onRemoveImports:(Set<String>)->Unit={},onScreenshots:(()->Unit)?=null,onCreative:(()->Unit)?=null,onDuplicates:(()->Unit)?=null,onTrash:(()->Unit)?=null,onArchive:(()->Unit)?=null,onVault:(()->Unit)?=null,onSecureMedia:((List<GalleryMedia>)->Unit)?=null,
    onFavorites:(()->Unit)?=null,favoriteCount:Int=0,onReview:(()->Unit)?=null,reviewResume:Boolean=false,
    shortcutKeys:List<String> = DEFAULT_SHORTCUTS,onShortcuts:(List<String>)->Unit={},
    duplicateProgress:Float?=null,hiddenSections:Set<String> = emptySet(),collapsedSections:Set<String> = emptySet(),onCollapsed:(Set<String>)->Unit={}) {
    fun sectionOpen(section:String)=section !in collapsedSections
    fun toggleSection(section:String)=onCollapsed(if(sectionOpen(section)) collapsedSections+section else collapsedSections-section)
    var editingShortcuts by remember {mutableStateOf(false)}
    val strings = appStrings()
    var creating by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    val renaming=albums.firstOrNull {it.id==renamingId}
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val deleting=albums.firstOrNull {it.id==deletingId}
    var selection by remember {mutableStateOf(emptySet<String>())}
    androidx.activity.compose.BackHandler(enabled=selection.isNotEmpty()) {selection=emptySet()}
    var removeMany by remember {mutableStateOf(false)}
    var choosingFolder by remember {mutableStateOf(false)}
    val grid=rememberLazyGridState()
    val scope=rememberCoroutineScope()
    val notifyAtTop by rememberUpdatedState(onAtTop)
    LaunchedEffect(grid) {snapshotFlow {Pair(grid.firstVisibleItemIndex==0 && grid.firstVisibleItemScrollOffset==0,selection.isEmpty())}.collect {(atTop,canNotify)->if(canNotify) notifyAtTop(atTop)}}
    // Während eines Scans setzt sich der Bildschirm mehrmals je Sekunde neu zusammen: nur bei neuen Daten neu rechnen
    val importedFiles=remember(library,importedReferences) {library.filter {it.id in importedReferences || it.isImported}}
    val deviceLibrary=remember(library) {library.filterNot {it.isImported}}
    val byId=remember(library) {library.associateBy {it.id}}
    val screenshotCount=remember(library) {library.count {it.isScreenshot}}
    val orderedAlbums=remember(albums,order) {albums.sortedWith(compareBy<VirtualAlbum> {order.indexOf("virtual:${it.id}").let {i->if(i<0) Int.MAX_VALUE else i}}.thenBy {it.name.lowercase()})}
    // Ordner nach Speicherort und Pfad getrennt; alte Reihenfolgen nach Namen gelten weiter
    val folders = remember(deviceLibrary,order) {deviceLibrary.groupBy { it.folder }.toList().sortedWith(compareBy<Pair<String,List<GalleryMedia>>> {(key,files)->
        (order.indexOf("folder:$key").takeIf {it>=0} ?: order.indexOf("folder:${files.first().album}")).let {i->if(i<0) Int.MAX_VALUE else i}}.thenBy {it.second.first().album.lowercase()})}
    val sameNames = remember(folders) {folders.groupingBy { it.second.first().album }.eachCount().filterValues { it > 1 }.keys}
    fun folderName(key:String) = folders.firstOrNull {it.first==key}?.second?.first()?.album ?: key
    fun folderLabel(key:String) = folderName(key).let {name-> if(name !in sameNames) name
        else strings.getString(if(key.startsWith(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)) R.string.folder_on_device else R.string.folder_on_card,name)}
    fun reorder(key:String,direction:Int) {
        val keys=if(key.startsWith("virtual:")) orderedAlbums.map {"virtual:${it.id}"} else folders.map {"folder:${it.first}"}
        val list=keys.toMutableList();val i=list.indexOf(key);val j=(i+direction).coerceIn(0,list.lastIndex)
        if(i>=0 && i!=j) {val other=list[j];list[j]=key;list[i]=other;onOrder(order.filter {it.startsWith(if(key.startsWith("virtual:")) "folder:" else "virtual:")}+list)}
    }
    val keys=remember(orderedAlbums,importedReferences.isNotEmpty(),folders) {orderedAlbums.map {"virtual:${it.id}"}+(if(importedReferences.isNotEmpty()) listOf("imports") else emptyList())+folders.map {"folder:${it.first}"}}
    LaunchedEffect(keys) {selection=selection.intersect(keys.toSet())}
    val virtualSelection=selection.filter {it.startsWith("virtual:")}.map {it.removePrefix("virtual:")}.toSet()
    val folderSelection=selection.filter {it.startsWith("folder:")}.map {folderName(it.removePrefix("folder:"))}
    fun toggle(key:String) {selection=if(key in selection) selection-key else selection+key}
    if(editingShortcuts) CompactDialog(strings.getString(R.string.library_shortcuts),{editingShortcuts=false},actions={TextButton(onClick={editingShortcuts=false}) {Text(strings.getString(R.string.done))}}) {
        ShortcutEditor(shortcutKeys,albums,onShortcuts)
    }
    Column(Modifier.fillMaxSize()) {
    // Ab fünf Spalten werden Namen unlesbar; Aktionen bleiben über die Auswahlleiste erreichbar
    val shown=columns.coerceIn(2,4)
    LazyVerticalGrid(GridCells.Fixed(shown), state=grid,
        modifier=Modifier.weight(1f).semantics {contentDescription=strings.getString(R.string.album_grid)}
            .then(selectableGridGestures(grid,keys,shown,selection,onColumns,{selection=it},scope,4)),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Schnellzugriff aus den Einstellungen: Reihenfolge, ausgeblendete Kacheln und angeheftete eigene Alben
        val actions=mapOf("favorites" to onFavorites,"review" to onReview,"vault" to onVault,"trash" to onTrash,"archive" to onArchive,"screenshots" to onScreenshots,"creative" to onCreative,"duplicates" to onDuplicates)
        val tiles=shortcutKeys.mapNotNull {key->
            if(key.startsWith("album:")) albums.find {it.id==key.removePrefix("album:")}?.let {album->
                val items=album.mediaIds.mapNotNull {byId[it]}
                Triple(key,{if(selection.isEmpty()) onOpen(album.id)},@Composable {ShortcutTile(album.name,null,null,items.maxByOrNull {it.timestamp},items.size,Modifier.fillMaxWidth())})
            } else shortcutInfo[key]?.let {(label,icon,hue)->actions[key]?.let {open->
                val count=when(key) {"screenshots"->screenshotCount;"favorites"->favoriteCount;else->null}
                val text=strings.getString(if(key=="review" && reviewResume) R.string.review_resume else label)
                Triple(key,{if(selection.isEmpty()) open()},@Composable {ShortcutTile(text,icon,hue,null,count,Modifier.fillMaxWidth(),if(key=="duplicates") duplicateProgress else null)})
            }}
        }
        if("shortcuts" !in hiddenSections) item(key="smart",span={GridItemSpan(maxLineSpan)}) {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                SectionHeader(strings.getString(R.string.library_shortcuts),sectionOpen("shortcuts"),{toggleSection("shortcuts")}) {
                    TextButton(onClick={editingShortcuts=true}) {Icon(LumaIcons.Tune,null,Modifier.size(18.dp));Spacer(Modifier.width(6.dp));Text(strings.getString(R.string.shortcuts_edit))}
                }
                if(sectionOpen("shortcuts")) {
                // Quer und auf Tablets mehr Kacheln je Reihe statt vier gedehnte
                val perRow=(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp/100).coerceIn(4,8)
                tiles.chunked(perRow).forEach {row-> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    row.forEach {(key,open,tile)->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(enabled=selection.isEmpty(),role=androidx.compose.ui.semantics.Role.Button,onClick=open).padding(vertical=6.dp).testTag("shortcut:$key")) {tile()}
                    }
                    repeat(perRow-row.size) {Spacer(Modifier.weight(1f))}
                } }
                }
            }
        }
        if("albums" !in hiddenSections) item(key="albums_header",span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SectionHeader(strings.getString(R.string.my_albums),sectionOpen("albums"),{toggleSection("albums")}) {
                    TextButton(onClick = { creating = true }, enabled = !loading && error == null && !busy) { Text(strings.getString(R.string.new_album)) }
                }
                if(sectionOpen("albums")) Text(strings.getString(R.string.album_intro),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
                error?.let { Text(it, Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.error) }
                if (sectionOpen("albums") && !loading && error == null && albums.isEmpty()) Surface(Modifier.fillMaxWidth().padding(top=12.dp),shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Icon(LumaIcons.PhotoLibrary,null,Modifier.size(28.dp),tint=MaterialTheme.colorScheme.primary)
                        Text(strings.getString(R.string.no_custom_albums),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                        FilledTonalIconButton(onClick={creating=true},enabled=!busy) {Icon(LumaIcons.Add,strings.getString(R.string.new_album))}
                    }
                }
            }
        }
        items(if("albums" in hiddenSections || !sectionOpen("albums")) emptyList() else orderedAlbums, key = { "virtual:${it.id}" }) { album ->
            val available = remember(album.mediaIds,byId) {album.mediaIds.mapNotNull {byId[it]}.sortedByDescending {it.timestamp}}
            val key="virtual:${album.id}"
            Column {
                Box(Modifier.then(if(key in selection) Modifier.border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(16.dp)) else Modifier).semantics {selected=key in selection}) {
                    AlbumThumbnail(available, album.name,onSelect={toggle(key)}) {
                        if(selection.isEmpty()) onOpen(album.id) else toggle(key)
                    }
                    if(selection.isNotEmpty()) SelectionIndicator(if(key in selection) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,Modifier.align(Alignment.TopStart).padding(8.dp),overMedia=true)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {if(selection.isEmpty()) onOpen(album.id) else toggle(key)}) {
                        Text(album.name, fontWeight = FontWeight.Medium, maxLines = if(shown>3) 1 else 2, overflow = TextOverflow.Ellipsis)
                        Text(strings.getString(R.string.album_counts, available.size, album.mediaIds.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    var menu by remember { mutableStateOf(false) }
                    if(shown<=3) Box {
                        IconButton(onClick = { menu = true }, enabled = !busy && error == null) { Icon(LumaIcons.More, strings.getString(R.string.album_actions, album.name)) }
                        DropdownMenu(menu, { menu = false }) {
                            if(onSecureMedia!=null) DropdownMenuItem(text={Text(strings.getString(R.string.vault_secure))},leadingIcon={Icon(LumaIcons.Lock,null)},enabled=available.isNotEmpty(),onClick={menu=false;onSecureMedia(available)})
                            DropdownMenuItem(text={Text(strings.getString(R.string.select_album))},onClick={menu=false;selection=selection+key})
                            DropdownMenuItem(text={Text(strings.getString(R.string.move_up))},onClick={menu=false;reorder("virtual:${album.id}",-1)})
                            DropdownMenuItem(text={Text(strings.getString(R.string.move_down))},onClick={menu=false;reorder("virtual:${album.id}",1)})
                            DropdownMenuItem(text = { Text(strings.getString(R.string.rename)) }, onClick = { menu = false; renamingId = album.id })
                            DropdownMenuItem(text = { Text(strings.getString(R.string.remove_album)) }, onClick = { menu = false; deletingId = album.id })
                        }
                    }
                }
            }
        }
        if(importedReferences.isNotEmpty()) item(key="imports") {
            Column {
                Box(Modifier.then(if("imports" in selection) Modifier.border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(16.dp)) else Modifier).semantics {selected="imports" in selection}) {
                    AlbumThumbnail(importedFiles,strings.getString(R.string.imported_media_collection),onSelect={toggle("imports")}) {
                        if(selection.isEmpty()) onOpenImports() else toggle("imports")
                    }
                    if(selection.isNotEmpty()) SelectionIndicator(if("imports" in selection) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,Modifier.align(Alignment.TopStart).padding(8.dp),overMedia=true)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {if(selection.isEmpty()) onOpenImports() else toggle("imports")}) {
                        Text(strings.getString(R.string.imported_media_collection),fontWeight=FontWeight.Medium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        Text(strings.getString(R.string.album_counts,importedFiles.size,importedReferences.size),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if(shown<=3) {
                        var menu by remember {mutableStateOf(false)}
                        Box {
                            IconButton(onClick={menu=true}) {Icon(LumaIcons.More,strings.getString(R.string.album_actions,strings.getString(R.string.imported_media_collection)))}
                            DropdownMenu(menu,{menu=false}) {
                                DropdownMenuItem(text={Text(strings.getString(R.string.select_album))},onClick={menu=false;selection=selection+"imports"})
                                DropdownMenuItem(text={Text(strings.getString(R.string.remove_import_references))},onClick={menu=false;onRemoveImports(importedReferences)})
                            }
                        }
                    }
                }
                Text(strings.getString(R.string.import_collection_label),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionHeader(strings.getString(R.string.device_folders),sectionOpen("folders"),{toggleSection("folders")}) {}
                if (sectionOpen("folders") && folders.isEmpty()) Text(strings.getString(R.string.no_device_folders),
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        items(if(sectionOpen("folders")) folders else emptyList(), key = { "folder:${it.first}" }) { (folderKey, files) ->
            val key="folder:$folderKey";val name=folderLabel(folderKey)
            Column {
                Box(Modifier.then(if(key in selection) Modifier.border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(16.dp)) else Modifier).semantics {selected=key in selection}) {
                    AlbumThumbnail(files,name,onSelect={toggle(key)}) {
                        if(selection.isEmpty()) onFolder(folderKey) else toggle(key)
                    }
                    if(selection.isNotEmpty()) SelectionIndicator(if(key in selection) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,Modifier.align(Alignment.TopStart).padding(8.dp),overMedia=true)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable {if(selection.isEmpty()) onFolder(folderKey) else toggle(key)}) {
                        Text(name,fontWeight=FontWeight.Medium,maxLines=if(shown>3) 1 else 2,overflow=TextOverflow.Ellipsis)
                        Text(strings.getQuantityString(R.plurals.media_count, files.size, files.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    var folderMenu by remember {mutableStateOf(false)}
                    if(shown<=3) Box {
                        IconButton(onClick={folderMenu=true}) {Icon(LumaIcons.More,strings.getString(R.string.album_actions,name))}
                        DropdownMenu(folderMenu,{folderMenu=false}) {
                            if(onSecureMedia!=null) DropdownMenuItem(text={Text(strings.getString(R.string.vault_secure))},leadingIcon={Icon(LumaIcons.Lock,null)},enabled=files.isNotEmpty(),onClick={folderMenu=false;onSecureMedia(files)})
                            DropdownMenuItem(text={Text(strings.getString(R.string.select_album))},onClick={folderMenu=false;selection=selection+key})
                            DropdownMenuItem(text={Text(strings.getString(R.string.manage_folder))},onClick={folderMenu=false;onManageFolder(folderName(folderKey))})
                            FolderAction.entries.forEach {action->DropdownMenuItem(text={Text(strings.getString(action.label))},onClick={folderMenu=false;onFolderAction(folderName(folderKey),action)})}
                            DropdownMenuItem(text={Text(strings.getString(R.string.move_up))},onClick={folderMenu=false;reorder(key,-1)})
                            DropdownMenuItem(text={Text(strings.getString(R.string.move_down))},onClick={folderMenu=false;reorder(key,1)})
                        }
                    }
                }
            }
        }
    }
    if(selection.isNotEmpty()) Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh) {Column {
        SelectionSummary(selection.size,{selection=emptySet()},{selection=if(selection.size==keys.size) emptySet() else keys.toSet()},all=selection.size==keys.size)
        androidx.compose.foundation.lazy.LazyRow(contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            if(onSecureMedia!=null && (virtualSelection.isNotEmpty() || folderSelection.isNotEmpty())) item {
                val files=(orderedAlbums.filter {it.id in virtualSelection}.flatMap {album->album.mediaIds.mapNotNull {byId[it]}}+folders.filter {"folder:${it.first}" in selection}.flatMap {it.second}).distinctBy {it.id}
                TextButton(onClick={onSecureMedia(files)},enabled=!busy && files.isNotEmpty()) {Text(strings.getString(R.string.vault_secure))}
            }
            if(virtualSelection.isNotEmpty()) item {TextButton(onClick={removeMany=true},enabled=!busy) {Text(strings.getString(R.string.remove_album))}}
            if(selection.size==1 && virtualSelection.isNotEmpty()) item {TextButton(onClick={renamingId=virtualSelection.firstOrNull()},enabled=!busy) {Text(strings.getString(R.string.rename))}}
            if("imports" in selection) item {TextButton(onClick={onRemoveImports(importedReferences)}) {Text(strings.getString(R.string.remove_import_references))}}
            if(folderSelection.size==1) FolderAction.entries.forEach {action->item {TextButton(onClick={onFolderAction(folderSelection.single(),action)},enabled=!busy) {Text(strings.getString(action.label))}}}
            if(folderSelection.isNotEmpty()) item {TextButton(onClick={if(folderSelection.size==1) onManageFolder(folderSelection.single()) else choosingFolder=true}) {Text(strings.getString(R.string.manage_folder))}}
            if(selection.size==1 && "imports" !in selection) {
                item {TextButton(onClick={reorder(selection.single(),-1)}) {Text(strings.getString(R.string.move_up))}}
                item {TextButton(onClick={reorder(selection.single(),1)}) {Text(strings.getString(R.string.move_down))}}
            }
        }
    }}
    }
    if(choosingFolder) CompactDialog(strings.getString(R.string.manage_folder),{choosingFolder=false},actions={TextButton(onClick={choosingFolder=false}) {Text(strings.getString(R.string.close))}}) {
        folderSelection.forEach {name->TextButton(onClick={choosingFolder=false;onManageFolder(name)},modifier=Modifier.fillMaxWidth()) {Text(name)}}
    }
    if(removeMany) AlertDialog(onDismissRequest={removeMany=false},title={Text(strings.getString(R.string.remove_album_title))},
        text={Text(strings.getString(R.string.remove_selected_albums_hint))},confirmButton={TextButton(onClick={onDeleteAlbums(virtualSelection);selection=selection.filterNot {it.startsWith("virtual:")}.toSet();removeMany=false},enabled=!busy) {Text(strings.getString(R.string.remove_album))}},
        dismissButton={TextButton(onClick={removeMany=false}) {Text(strings.getString(R.string.cancel))}})
    if (creating) AlbumNameDialog("", false, albums.map { albumNameKey(it.name) }.toSet(), busy,
        { creating = false }, { name -> onCreate(name); creating = false })
    renaming?.let { album -> AlbumNameDialog(album.name, true, albums.filter { it.id != album.id }.map { albumNameKey(it.name) }.toSet(), busy,
        { renamingId = null }, { name -> onRename(album.id, name); renamingId = null }) }
    deleting?.let { album -> AlertDialog(onDismissRequest = { deletingId = null }, title = { Text(strings.getString(R.string.remove_album_title)) },
        text = { Text(strings.getString(R.string.remove_album_hint, album.name)) },
        confirmButton = { TextButton(onClick = { onDelete(album.id); deletingId = null }, enabled = !busy) { Text(strings.getString(R.string.remove_album)) } },
        dismissButton = { TextButton(onClick = { deletingId = null }) { Text(strings.getString(R.string.cancel)) } }) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumThumbnail(items: List<GalleryMedia>, name: String, onSelect:()->Unit={}, onOpen: () -> Unit) {
    val strings = appStrings()
    // Ein ruhiges Titelbild: das neueste Medium, unabhängig von der gewählten Sortierung
    val media = remember(items) { items.maxByOrNull { it.timestamp } }
    Surface(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen).semantics {onLongClick {onSelect();true}},
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(contentAlignment = Alignment.Center) {
            if (media == null) Icon(LumaIcons.FolderOpen, null, Modifier.size(36.dp))
            else AsyncImage(media.uri, strings.getString(R.string.album_preview, name), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun AlbumNameDialog(initialName: String, existing: Boolean, otherNameKeys: Set<String>, busy: Boolean,
    onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val strings = appStrings()
    var name by rememberSaveable { mutableStateOf(initialName) }
    val valid = runCatching { albumNameKey(name) !in otherNameKeys }.getOrDefault(false)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing) strings.getString(R.string.rename_album) else strings.getString(R.string.new_album)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it.take(80) }, label = { Text(strings.getString(R.string.album_name)) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), enabled = !busy)
            Text(strings.getString(R.string.album_local_hint), style = MaterialTheme.typography.bodySmall)
            if (name.isNotBlank() && !valid) Text(strings.getString(R.string.invalid_album_name_hint), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { onSave(albumName(name)) }, enabled = valid && !busy) {
        Text(if (existing) strings.getString(R.string.rename) else strings.getString(R.string.create_album))
    } }, dismissButton = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) } })
}

@Composable
fun AlbumPickerDialog(albums: List<VirtualAlbum>, count: Int, loading: Boolean, error: String?, busy: Boolean,
    onDismiss: () -> Unit, onAdd: (String) -> Unit, onCreate: (String) -> Unit) {
    val strings = appStrings()
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    val valid = runCatching { albumNameKey(name) !in albums.map { albumNameKey(it.name) } }.getOrDefault(false)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(strings.getString(R.string.add_to_album)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(strings.getQuantityString(R.plurals.selection_location_hint, count, count))
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                error != null -> Text(error, color = MaterialTheme.colorScheme.error)
                albums.isEmpty() -> Text(strings.getString(R.string.first_album_for_selection))
                else -> LazyColumn(Modifier.heightIn(max = 200.dp)) {
                    items(albums, key = { it.id }) { album ->
                        TextButton(onClick = { onAdd(album.id) }, enabled = !busy && count > 0, modifier = Modifier.fillMaxWidth()) {
                            Text(album.name, Modifier.fillMaxWidth(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (creating || albums.isEmpty()) OutlinedTextField(name, { name = it.take(80) }, label = { Text(strings.getString(R.string.new_album_name)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy && !loading && error == null)
            else TextButton(onClick = { creating = true }, enabled = !busy && !loading && error == null) { Text(strings.getString(R.string.new_album_for_selection)) }
        }
    }, confirmButton = {
        if (creating || albums.isEmpty()) TextButton(onClick = { onCreate(albumName(name)) },
            enabled = valid && count > 0 && !busy && !loading && error == null) { Text(strings.getString(R.string.create_and_add)) }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text(strings.getString(R.string.cancel)) } })
}

// Überschrift eines Bereichs: Antippen klappt auf und zu, rechts optional Knöpfe
@Composable
private fun SectionHeader(title:String,open:Boolean,onToggle:()->Unit,actions:@Composable RowScope.()->Unit) {
    val strings=appStrings()
    val rotation by androidx.compose.animation.core.animateFloatAsState(if(open) 0f else -90f,label="section")
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=onToggle)
            .semantics(mergeDescendants=true) {stateDescription=strings.getString(if(open) R.string.section_expanded else R.string.section_collapsed)}
            .padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            Icon(LumaIcons.ChevronDown,null,Modifier.padding(start=4.dp).size(20.dp).graphicsLayer {rotationZ=rotation},tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        actions()
    }
}
