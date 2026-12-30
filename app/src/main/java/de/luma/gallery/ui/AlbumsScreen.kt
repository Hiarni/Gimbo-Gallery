package de.luma.gallery.ui

import de.luma.gallery.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.localization.appLocale
import de.luma.gallery.model.*
import kotlin.math.roundToInt

enum class FolderAction(val label:Int) { DELETE(R.string.delete), RENAME(R.string.rename), MOVE(R.string.move_file), COPY(R.string.copy_file) }

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AlbumsScreen(albums: List<VirtualAlbum>, library: List<GalleryMedia>, loading: Boolean, error: String?, busy: Boolean,
    onOpen: (String) -> Unit, onFolder: (String) -> Unit, onCreate: (String) -> Unit,
    onRename: (String, String) -> Unit, onDelete: (String) -> Unit,
    order:List<String> = emptyList(),onOrder:(List<String>)->Unit={},onDeleteAlbums:(Set<String>)->Unit={ids->ids.forEach(onDelete)},
    onManageFolder:(String)->Unit={},columns:Int=2,onColumns:(Int)->Unit={},
    onFolderAction:(String,FolderAction)->Unit={name,_->onManageFolder(name)},importedReferences:Set<String> = emptySet(),onOpenImports:()->Unit={},onRemoveImports:(Set<String>)->Unit={},onScreenshots:(()->Unit)?=null,onCreative:(()->Unit)?=null,onDuplicates:(()->Unit)?=null,onTrash:(()->Unit)?=null,onArchive:(()->Unit)?=null,onVault:(()->Unit)?=null,onSecureMedia:((List<GalleryMedia>)->Unit)?=null,
    onFavorites:(()->Unit)?=null,counts:Map<String,Int> = emptyMap(),onReview:(()->Unit)?=null,reviewResume:Boolean=false,
    shortcutKeys:List<String> = DEFAULT_SHORTCUTS,onShortcuts:(List<String>)->Unit={},
    duplicateProgress:Float?=null,hiddenSections:Set<String> = emptySet(),collapsedSections:Set<String> = emptySet(),onCollapsed:(Set<String>)->Unit={},
    albumSort:AlbumSort=AlbumSort.NEWEST,onAlbumSort:(AlbumSort)->Unit={},
    // Eigene Reihenfolge speichern und zugleich auf "Eigene Reihenfolge" umschalten (in einem Schritt, sonst überschreibt eine Speicherung die andere)
    onArrange:(List<String>)->Unit={onOrder(it);onAlbumSort(AlbumSort.MANUAL)},
    covers:Map<String,String> = emptyMap(),onCover:(key:String,mediaId:String?)->Unit={_,_->},revision:Long=0,pinch:Boolean=true,dragSelect:Boolean=true) {
    fun sectionOpen(section:String)=section !in collapsedSections
    fun toggleSection(section:String)=onCollapsed(if(sectionOpen(section)) collapsedSections+section else collapsedSections-section)
    var editingShortcuts by remember {mutableStateOf(false)}
    val strings = appStrings()
    val locale = strings.appLocale
    var creating by rememberSaveable { mutableStateOf(false) }
    var renamingId by rememberSaveable { mutableStateOf<String?>(null) }
    val renaming=albums.firstOrNull {it.id==renamingId}
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    val deleting=albums.firstOrNull {it.id==deletingId}
    var coverKey by rememberSaveable { mutableStateOf<String?>(null) }
    var arranging by rememberSaveable { mutableStateOf(false) }
    var selection by rememberIdList(boundedSelection) {emptySet()}
    androidx.activity.compose.BackHandler(enabled=selection.isNotEmpty()) {selection=emptySet()}
    var removeMany by rememberSaveable {mutableStateOf(false)}
    var choosingFolder by remember {mutableStateOf(false)}
    val grid=rememberLazyGridState()
    val scope=rememberCoroutineScope()
    // Während eines Scans setzt sich der Bildschirm mehrmals je Sekunde neu zusammen: nur bei neuen Daten neu rechnen
    val importedFiles=rememberMemo("albums.imported",library,importedReferences) {library.filter {it.id in importedReferences || it.isImported}}
    val deviceLibrary=rememberMemo("albums.device",library) {library.filterNot {it.isImported}}
    val byId=rememberMemo("albums.byId",library) {library.associateBy {it.id}}
    // Erkennung prüft Namen per Regex: beim ersten Mal je Bibliothek im Hintergrund
    val screenshotCount by produceState<Int?>(null,library) {value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {library.count {it.isScreenshot}}}
    val names=remember(locale) {java.text.Collator.getInstance(locale).apply {strength=java.text.Collator.PRIMARY}}
    val albumCards=remember(albums,byId) {albums.map {AlbumCard("virtual:${it.id}",it.id,it.name,it.mediaIds.mapNotNull {id->byId[id]},it.mediaIds.size)}}
    // Ordner nach Speicherort und Pfad getrennt; gleichnamige Ordner tragen den Speicherort im Namen
    val folderCards=rememberMemo("albums.folders",deviceLibrary,locale) {
        val groups=deviceLibrary.groupBy {it.folder}
        val sameNames=groups.values.groupingBy {it.first().album}.eachCount().filterValues {it>1}.keys
        groups.map {(key,files)->
            val name=files.first().album
            val label=if(name !in sameNames) name else strings.getString(if(key.startsWith(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)) R.string.folder_on_device else R.string.folder_on_card,name)
            AlbumCard("folder:$key",key,label,files,legacyKey="folder:$name")
        }
    }
    val orderedAlbums=remember(albumCards,albumSort,order,names) {sortAlbumCards(albumCards,albumSort,order,names)}
    val folders=remember(folderCards,albumSort,order,names) {sortAlbumCards(folderCards,albumSort,order,names)}
    val importsName=strings.getString(R.string.imported_media_collection)
    val cardsByKey=remember(orderedAlbums,folders,importedFiles,importsName) {(orderedAlbums+folders).associateBy {it.key}+("imports" to AlbumCard("imports","imports",importsName,importedFiles))}
    // Verschieben gilt immer der sichtbaren Reihenfolge und schaltet auf die eigene Reihenfolge um
    fun reorder(key:String,direction:Int) {moveAlbumCard(orderedAlbums,folders,key,direction,order)?.let(onArrange)}
    // Nur Sichtbares ist auswählbar: zugeklappte oder ausgeblendete Bereiche zählen bei „Alle auswählen“ und Entfernen nicht mit
    val albumsShown="albums" !in hiddenSections && sectionOpen("albums");val foldersShown=sectionOpen("folders")
    val keys=remember(orderedAlbums,importedReferences.isNotEmpty(),folders,albumsShown,foldersShown) {(if(albumsShown) orderedAlbums.map {it.key} else emptyList())+(if(importedReferences.isNotEmpty()) listOf("imports") else emptyList())+(if(foldersShown) folders.map {it.key} else emptyList())}
    LaunchedEffect(keys) {selection=selection.intersect(keys.toSet())}
    val virtualSelection=selection.filter {it.startsWith("virtual:")}.map {it.removePrefix("virtual:")}.toSet()
    // Ordneraktionen bekommen den Schlüssel mit Speicherort und Pfad, nicht nur den Namen: gleichnamige Ordner anderswo bleiben unberührt
    val folderSelection=selection.filter {it.startsWith("folder:")}.mapNotNull {cardsByKey[it]}
    fun toggle(key:String) {selection=if(key in selection) selection-key else selection+key}
    if(editingShortcuts) CompactDialog(strings.getString(R.string.library_shortcuts),{editingShortcuts=false},actions={TextButton(onClick={editingShortcuts=false}) {Text(strings.getString(R.string.done))}}) {
        ShortcutEditor(shortcutKeys,albums,onShortcuts)
    }
    // Ohne untere Leiste (Querformat mit Seitenleiste) läge das Ende sonst unter der Navigationsleiste; gemessen, damit nichts doppelt gepolstert wird
    val density=LocalDensity.current
    val navigationBottom=WindowInsets.navigationBars.getBottom(density)
    var bottomGap by remember {mutableIntStateOf(0)}
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned {bottomGap=(it.findRootCoordinates().size.height-it.boundsInRoot().bottom).roundToInt()}) {
    val navigationOverlap=with(density) {(navigationBottom-bottomGap).coerceAtLeast(0).toDp()}
    // Breite Bildschirme: Inhalt mittig mit Höchstbreite, mehr Spalten statt riesiger Kacheln
    val contentWidth=minOf(maxWidth,1480.dp)-24.dp
    val side=(maxWidth-contentWidth)/2
    // Ab fünf gewählten Spalten werden Namen unlesbar; Aktionen bleiben über die Auswahlleiste erreichbar
    val chosen=columns.coerceIn(2,4)
    val shown=(contentWidth.value*chosen/380f).roundToInt().coerceIn(chosen,10)
    val tileWidth=contentWidth/shown
    val roomy=tileWidth>=120.dp
    Column(Modifier.fillMaxSize()) {
    Box(Modifier.weight(1f)) {
        LazyVerticalGrid(GridCells.Fixed(shown), state=grid,
        modifier=Modifier.fillMaxSize().semantics {contentDescription=strings.getString(R.string.album_grid)}
            .then(selectableGridGestures(grid,keys,chosen,selection,onColumns,{selection=it},scope,4,pinch,dragSelect,startPadding=side)),
        contentPadding = PaddingValues(start=side,end=side,top=4.dp,bottom=12.dp+if(selection.isEmpty()) navigationOverlap else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Schnellzugriff aus den Einstellungen: Reihenfolge, ausgeblendete Kacheln und angeheftete eigene Alben
        val actions=mapOf("favorites" to onFavorites,"review" to onReview,"vault" to onVault,"trash" to onTrash,"archive" to onArchive,"screenshots" to onScreenshots,"creative" to onCreative,"duplicates" to onDuplicates)
        val tiles=shortcutKeys.mapNotNull {key->
            if(key.startsWith("album:")) cardsByKey["virtual:${key.removePrefix("album:")}"]?.let {card->
                Triple(key,{if(selection.isEmpty()) onOpen(card.id)},@Composable {ShortcutTile(card.name,null,null,remember(card.items,covers[card.key]) {albumCover(card.items,covers[card.key])},card.items.size,Modifier.fillMaxWidth(),revision=revision)})
            } else shortcutInfo[key]?.let {(label,icon,hue)->actions[key]?.let {open->
                val count=if(key=="screenshots") screenshotCount else counts[key]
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
                // Quer und auf Tablets mehr Kacheln je Reihe statt vier gedehnte; gleich volle Reihen statt einer einzelnen Kachel am Ende
                val most=(contentWidth/84.dp).toInt().coerceIn(4,8)
                val rows=((tiles.size+most-1)/most).coerceAtLeast(1)
                val perRow=((tiles.size+rows-1)/rows).coerceAtLeast(4)
                tiles.chunked(perRow).forEach {row-> Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    row.forEach {(id,open,tile)-> key(id) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(enabled=selection.isEmpty(),role=Role.Button,onClick=open).padding(vertical=6.dp).testTag("shortcut:$id")) {tile()}
                    }}
                    repeat(perRow-row.size) {Spacer(Modifier.weight(1f))}
                } }
                }
            }
        }
        if("albums" !in hiddenSections) item(key="albums_header",span = { GridItemSpan(maxLineSpan) }) {
            Column {
                SectionHeader(strings.getString(R.string.my_albums),sectionOpen("albums"),{toggleSection("albums")},albums.size.takeIf {it>0}) {
                    AlbumSortButton(albumSort,onAlbumSort,{arranging=true})
                    TextButton(onClick = { creating = true }, enabled = !loading && error == null && !busy) {
                        Icon(LumaIcons.Add,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp));Text(strings.getString(R.string.new_album))
                    }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
                if (sectionOpen("albums") && !loading && error == null && albums.isEmpty()) Surface(Modifier.fillMaxWidth().padding(top=4.dp),shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Icon(LumaIcons.PhotoLibrary,null,Modifier.size(28.dp),tint=MaterialTheme.colorScheme.primary)
                        Text(strings.getString(R.string.no_custom_albums),Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                        FilledTonalIconButton(onClick={creating=true},enabled=!busy) {Icon(LumaIcons.Add,strings.getString(R.string.new_album))}
                    }
                }
            }
        }
        items(if("albums" in hiddenSections || !sectionOpen("albums")) emptyList() else orderedAlbums, key = { it.key }) { card ->
            val subtitle=if(card.items.size==card.assigned) strings.getQuantityString(R.plurals.media_count,card.items.size,card.items.size) else strings.getString(R.string.album_counts,card.items.size,card.assigned)
            AlbumCardTile(card.key,card.name,subtitle,remember(card.items,covers[card.key]) {albumCover(card.items,covers[card.key])},revision,card.key in selection,selection.isNotEmpty(),!roomy || tileWidth<150.dp,
                {onOpen(card.id)},{toggle(card.key)},if(!roomy) null else {close->
                if(onSecureMedia!=null) DropdownMenuItem(text={Text(strings.getString(R.string.vault_secure))},leadingIcon={Icon(LumaIcons.Lock,null)},enabled=card.items.isNotEmpty(),onClick={close();onSecureMedia(card.items)})
                DropdownMenuItem(text={Text(strings.getString(R.string.select_album))},onClick={close();selection=selection+card.key})
                DropdownMenuItem(text={Text(strings.getString(R.string.albums2_cover))},leadingIcon={Icon(LumaIcons.PhotoLibrary,null)},enabled=card.items.isNotEmpty(),onClick={close();coverKey=card.key})
                DropdownMenuItem(text={Text(strings.getString(R.string.move_up))},leadingIcon={Icon(LumaIcons.ArrowUpward,null)},onClick={close();reorder(card.key,-1)})
                DropdownMenuItem(text={Text(strings.getString(R.string.move_down))},leadingIcon={Icon(LumaIcons.ArrowDownward,null)},onClick={close();reorder(card.key,1)})
                DropdownMenuItem(text = { Text(strings.getString(R.string.rename)) }, onClick = { close(); renamingId = card.id })
                DropdownMenuItem(text = { Text(strings.getString(R.string.remove_album)) }, leadingIcon={Icon(LumaIcons.DeleteOutline,null)}, onClick = { close(); deletingId = card.id })
            },enabled=!busy && error==null)
        }
        if(importedReferences.isNotEmpty()) item(key="imports") {
            Column {
                AlbumCardTile("imports",importsName,strings.getString(R.string.album_counts,importedFiles.size,importedReferences.size),remember(importedFiles,covers["imports"]) {albumCover(importedFiles,covers["imports"])},revision,
                    "imports" in selection,selection.isNotEmpty(),!roomy || tileWidth<150.dp,onOpenImports,{toggle("imports")},if(!roomy) null else {close->
                    DropdownMenuItem(text={Text(strings.getString(R.string.select_album))},onClick={close();selection=selection+"imports"})
                    DropdownMenuItem(text={Text(strings.getString(R.string.albums2_cover))},leadingIcon={Icon(LumaIcons.PhotoLibrary,null)},enabled=importedFiles.isNotEmpty(),onClick={close();coverKey="imports"})
                    DropdownMenuItem(text={Text(strings.getString(R.string.remove_import_references))},onClick={close();onRemoveImports(importedReferences)})
                })
                Text(strings.getString(R.string.import_collection_label),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
            }
        }
        item(key="folders_header",span = { GridItemSpan(maxLineSpan) }) {
            Column {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SectionHeader(strings.getString(R.string.device_folders),sectionOpen("folders"),{toggleSection("folders")},folders.size.takeIf {it>0}) {
                    // Ohne sichtbaren Albenbereich sitzt der Sortier-Knopf hier
                    if("albums" in hiddenSections) AlbumSortButton(albumSort,onAlbumSort,{arranging=true})
                }
                if (sectionOpen("folders") && folders.isEmpty()) Text(strings.getString(R.string.no_device_folders),
                    Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        items(if(sectionOpen("folders")) folders else emptyList(), key = { it.key }) { card ->
            AlbumCardTile(card.key,card.name,strings.getQuantityString(R.plurals.media_count,card.items.size,card.items.size),remember(card.items,covers[card.key]) {albumCover(card.items,covers[card.key])},revision,
                card.key in selection,selection.isNotEmpty(),!roomy || tileWidth<150.dp,{onFolder(card.id)},{toggle(card.key)},if(!roomy) null else {close->
                if(onSecureMedia!=null) DropdownMenuItem(text={Text(strings.getString(R.string.vault_secure))},leadingIcon={Icon(LumaIcons.Lock,null)},enabled=card.items.isNotEmpty(),onClick={close();onSecureMedia(card.items)})
                DropdownMenuItem(text={Text(strings.getString(R.string.select_album))},onClick={close();selection=selection+card.key})
                DropdownMenuItem(text={Text(strings.getString(R.string.albums2_cover))},leadingIcon={Icon(LumaIcons.PhotoLibrary,null)},onClick={close();coverKey=card.key})
                DropdownMenuItem(text={Text(strings.getString(R.string.manage_folder))},onClick={close();onManageFolder(card.id)})
                FolderAction.entries.forEach {action->DropdownMenuItem(text={Text(strings.getString(action.label))},onClick={close();onFolderAction(card.id,action)})}
                DropdownMenuItem(text={Text(strings.getString(R.string.move_up))},leadingIcon={Icon(LumaIcons.ArrowUpward,null)},onClick={close();reorder(card.key,-1)})
                DropdownMenuItem(text={Text(strings.getString(R.string.move_down))},leadingIcon={Icon(LumaIcons.ArrowDownward,null)},onClick={close();reorder(card.key,1)})
            })
        }
    }
        FastScroller(grid,Modifier.align(Alignment.TopEnd))
    }
    if(selection.isNotEmpty()) Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh) {Column(Modifier.padding(bottom=navigationOverlap)) {
        SelectionSummary(selection.size,{selection=emptySet()},{selection=if(selection.size==keys.size) emptySet() else keys.toSet()},all=selection.size==keys.size)
        androidx.compose.foundation.lazy.LazyRow(contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            if(onSecureMedia!=null && (virtualSelection.isNotEmpty() || folderSelection.isNotEmpty())) item {
                val files=(orderedAlbums+folders).filter {it.key in selection}.flatMap {it.items}.distinctBy {it.id}
                TextButton(onClick={onSecureMedia(files)},enabled=!busy && files.isNotEmpty()) {Text(strings.getString(R.string.vault_secure))}
            }
            if(virtualSelection.isNotEmpty()) item {TextButton(onClick={removeMany=true},enabled=!busy) {Text(strings.getString(R.string.remove_album))}}
            if(selection.size==1 && virtualSelection.isNotEmpty()) item {TextButton(onClick={renamingId=virtualSelection.firstOrNull()},enabled=!busy) {Text(strings.getString(R.string.rename))}}
            if(selection.size==1) item {TextButton(onClick={coverKey=selection.single()}) {Text(strings.getString(R.string.albums2_cover))}}
            if("imports" in selection) item {TextButton(onClick={onRemoveImports(importedReferences)}) {Text(strings.getString(R.string.remove_import_references))}}
            if(folderSelection.size==1) FolderAction.entries.forEach {action->item {TextButton(onClick={onFolderAction(folderSelection.single().id,action)},enabled=!busy) {Text(strings.getString(action.label))}}}
            if(folderSelection.isNotEmpty()) item {TextButton(onClick={if(folderSelection.size==1) onManageFolder(folderSelection.single().id) else choosingFolder=true}) {Text(strings.getString(R.string.manage_folder))}}
            if(selection.size==1 && "imports" !in selection) {
                item {TextButton(onClick={reorder(selection.single(),-1)}) {Text(strings.getString(R.string.move_up))}}
                item {TextButton(onClick={reorder(selection.single(),1)}) {Text(strings.getString(R.string.move_down))}}
            }
        }
    }}
    }
    }
    if(choosingFolder) CompactDialog(strings.getString(R.string.manage_folder),{choosingFolder=false},actions={TextButton(onClick={choosingFolder=false}) {Text(strings.getString(R.string.close))}}) {
        folderSelection.forEach {card->TextButton(onClick={choosingFolder=false;onManageFolder(card.id)},modifier=Modifier.fillMaxWidth()) {Text(card.name)}}
    }
    coverKey?.let {key->cardsByKey[key]?.let {card->
        AlbumCoverDialog(card.name,card.items,covers[key],revision,{coverKey=null}) {id->onCover(key,id);coverKey=null}
    }}
    if(arranging) AlbumArrangeDialog(orderedAlbums,folders,{arranging=false}) {a,f->onArrange(albumOrderOf(a,f,order));arranging=false}
    if(removeMany && virtualSelection.isNotEmpty()) AlertDialog(onDismissRequest={removeMany=false},title={Text(strings.getString(R.string.remove_album_title))},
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

@Composable
private fun AlbumCardTile(key:String,title:String,subtitle:String,cover:GalleryMedia?,revision:Long,selected:Boolean,selecting:Boolean,compact:Boolean,
    onOpen:()->Unit,onToggle:()->Unit,menu:(@Composable ColumnScope.(close:()->Unit)->Unit)?,enabled:Boolean=true) {
    val strings=appStrings()
    Column(Modifier.testTag("album:$key")) {
        Box(Modifier.then(if(selected) Modifier.border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(16.dp)) else Modifier)) {
            AlbumThumbnail(cover,title,revision,selected,onSelect=onToggle) {if(selecting) onToggle() else onOpen()}
            if(selecting) SelectionIndicator(if(selected) ToggleableState.On else ToggleableState.Off,Modifier.align(Alignment.TopStart).padding(8.dp),overMedia=true)
        }
        Row(Modifier.padding(top=2.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable {if(selecting) onToggle() else onOpen()}.padding(vertical=4.dp)) {
                Text(title,fontWeight=FontWeight.Medium,style=MaterialTheme.typography.bodyMedium,maxLines=if(compact) 1 else 2,overflow=TextOverflow.Ellipsis)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(menu!=null) {
                var open by remember {mutableStateOf(false)}
                Box {
                    IconButton(onClick={open=true},enabled=enabled) {Icon(LumaIcons.More,strings.getString(R.string.album_actions,title))}
                    DropdownMenu(open,{open=false}) {menu {open=false}}
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumThumbnail(media: GalleryMedia?, name: String, revision: Long, selected: Boolean = false, onSelect:()->Unit={}, onOpen: () -> Unit) {
    val strings = appStrings()
    Surface(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).testTag("album_cover:${media?.id}").clickable(onClick = onOpen).semantics {this.selected=selected;onLongClick {onSelect();true}},
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Box(contentAlignment = Alignment.Center) {
            if (media == null) Icon(LumaIcons.FolderOpen, strings.getString(R.string.album_preview, name), Modifier.size(36.dp))
            else AsyncImage(albumThumbnailRequest(media, revision), strings.getString(R.string.album_preview, name), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

@Composable
private fun SectionHeader(title:String,open:Boolean,onToggle:()->Unit,count:Int?=null,actions:@Composable RowScope.()->Unit) {
    val strings=appStrings()
    val rotation by androidx.compose.animation.core.animateFloatAsState(if(open) 0f else -90f,label="section")
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role=androidx.compose.ui.semantics.Role.Button,onClick=onToggle)
            .semantics(mergeDescendants=true) {stateDescription=strings.getString(if(open) R.string.section_expanded else R.string.section_collapsed)}
            .padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            if(count!=null) Text(count.toString(),Modifier.padding(start=8.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(LumaIcons.ChevronDown,null,Modifier.padding(start=4.dp).size(20.dp).graphicsLayer {rotationZ=rotation},tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        actions()
    }
}
