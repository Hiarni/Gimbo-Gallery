package de.luma.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.GalleryState
import de.luma.gallery.R
import de.luma.gallery.data.AnalysisStatus
import de.luma.gallery.data.Sharpness
import de.luma.gallery.model.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// Inhalt auf breiten Bildschirmen schmal und mittig halten, wie die Einstellungen
internal fun Modifier.pageWidth(max:Dp=720.dp)=fillMaxWidth().wrapContentWidth().widthIn(max=max).fillMaxWidth()

// Je ähnlicher Gruppe bleibt das schärfste Foto; Fotos ohne Messwert werden nie markiert, also bleibt jede Gruppe erhalten
internal fun sharpestExtras(groups:List<DuplicateGroup>,scores:Map<String,Double?>):Set<String> = groups.filter {it.kind==DuplicateKind.SIMILAR}.flatMap {group->
    group.files.filter {scores[it.media.id]!=null}.sortedByDescending {scores[it.media.id]}.drop(1).map {it.media.id}
}.take(MEDIA_ACTION_LIMIT).toSet()

/** Gültige Markierungen, mit „fill“ auch alle überzähligen identischen Kopien, die der Nutzer nicht ausdrücklich behalten will; je Gruppe bleibt immer eine Datei. */
internal fun DuplicateReport.withExtras(selection:Set<String>,spared:Collection<String>,favorites:Set<String>,fill:Boolean=true):Set<String> {
    val result=groups.flatMapTo(LinkedHashSet()) {group->
        val order=ranked(group,favorites).map {it.media.id};val marked=order.filter {it in selection};val best=order.first()
        // Die bleibende Datei ist weg (in der Großansicht gelöscht): dann bleibt die beste der übrigen
        if(marked.size==order.size) marked-best
        // Seit dem Vormerken Favorit geworden: tauschen, außer die andere wurde ausdrücklich behalten
        else if(group.kind==DuplicateKind.EXACT && best in favorites && best in selection) order.firstOrNull {it !in selection && it !in spared}?.let {marked-best+it} ?: marked
        else marked
    }
    if(!fill) return result
    val left=groups.filter {it.kind==DuplicateKind.EXACT}.flatMap {group->val count=intArrayOf(group.files.count {it.media.id !in result});group.files.map {it.media.id to count}}.toMap()
    for(file in exactExtras(favorites)) {
        val id=file.media.id
        if(result.size>=MEDIA_ACTION_LIMIT) break
        if(id in result || id in spared || left.getValue(id)[0]<2) continue
        result+=id;left.getValue(id)[0]--
    }
    return result
}

/** Ordner einer Datei, damit sich gleichnamige Kopien unterscheiden lassen: „Android › … › WhatsApp Images“ neben „WhatsApp › Media › WhatsApp Images“. */
internal fun folderPath(media:GalleryMedia,full:Boolean=false):String {
    val parts=media.folder.substringAfter('/',"").split('/').filter {it.isNotEmpty()}
    return if(parts.isEmpty()) media.album else (if(parts.size<=3 || full) parts else listOf(parts.first(),"…",parts.last())).joinToString(" › ")
}

private const val ALL="all"
private class TileRow(val number:Int,val group:DuplicateGroup,val files:List<DuplicateFile>,val first:Boolean,val last:Boolean)

@Composable
fun DuplicatesScreen(state:GalleryState,selection:Set<String>,onSelection:(Set<String>)->Unit,onBack:()->Unit,
    onScan:(Boolean,Boolean)->Unit,onCancel:()->Unit,onReset:()->Unit,onPreview:(DuplicateGroup,GalleryMedia)->Unit,onRemove:(Set<String>)->Unit,checking:Boolean=false,onResume:()->Unit={},trash:Boolean=true,
    score:suspend (android.content.Context,GalleryMedia)->Double?=Sharpness::cachedScore) {
    val strings=appStrings()
    val context=LocalContext.current
    val scanTask=state.duplicateTask;val scanning=scanTask?.active==true;val scanDone=scanTask?.done?:0;val scanTotal=scanTask?.total?:0
    var similar by rememberSaveable {mutableStateOf(true)}
    var archived by rememberSaveable {mutableStateOf(false)}
    LaunchedEffect(scanTask?.id) {scanTask?.let {similar=it.similar;archived=it.archived}}
    var options by rememberSaveable {mutableStateOf(false)}
    var filter by rememberSaveable {mutableStateOf<DuplicateKind?>(null)}
    // Vom Nutzer behaltene Kopien: sie werden nach dem nächsten Löschen nicht wieder von selbst markiert
    var spared by rememberIdList(boundedTransferIds) {emptyList()}
    // Aus: „Auswahl aufheben“ gilt, bis der Nutzer die Kopien wieder markieren lässt; „spared“ kennt nur die gezeigten. Null: noch nicht entschieden
    var chosen by rememberSaveable {mutableStateOf<Boolean?>(null)}
    // Eine leere oder nicht lesbare Mediathek sagt nichts darüber, was es noch gibt
    val known=state.media.isNotEmpty() && state.error==null
    val report=remember(state.duplicateReport,scanning,known,state.media) {state.duplicateReport?.takeIf {!scanning}?.let {if(known) it.living(state.media) else it}}
    // Ohne Standort-Zugriff nullt Android den Aufnahmeort beim Lesen: ein Foto mit und eine Kopie ohne Ort sehen dann gleich aus. Von selbst markiert wird so nichts
    val automatic=chosen ?: (report?.original!=false)
    val groups=remember(report,filter) {report?.groups.orEmpty().filter {filter==null || it.kind==filter}}
    val extras=remember(report,state.favorites) {report?.exactExtras(state.favorites).orEmpty()}
    // Entfernt wird nur, was der Filter zeigt: Ausgeblendete Markierungen bleiben erhalten und gelten wieder unter „Alle“
    val shown=remember(selection,groups) {groups.flatMap {it.files}.filter {it.media.id in selection}}
    val shownIds=remember(shown) {shown.mapTo(LinkedHashSet()) {it.media.id}}
    val currentSelection by rememberUpdatedState(selection)
    // Nach einem Prozessende lädt das Ergebnis erst: bis dahin sagt es nichts über die Markierungen. Und vor der Mediathek sind die Favoriten
    // noch unbekannt, ein Favorit würde sonst selbst vorgemerkt
    LaunchedEffect(report,known) {if(report!=null && known) {
        onSelection(report.withExtras(selection,spared,state.favorites,automatic))
        if(report.groups.none {it.kind==filter}) filter=null
    }}
    fun unmark(ids:Set<String>) {spared=(spared+ids).distinct();onSelection(selection-ids)}
    // Zurück nimmt zuerst eigene Markierungen zurück; die vorgemerkten identischen Kopien halten nicht auf, sie sind beim nächsten Öffnen wieder da
    val own=remember(shownIds,extras) {shownIds-extras.map {it.media.id}.toSet()}
    androidx.activity.compose.BackHandler(own.isNotEmpty()) {unmark(own)}
    val scope=rememberCoroutineScope()
    // Gesichert: nach der Großansicht oder dem Drehen läuft die Messung weiter, schon Gemessenes ist sofort da
    var measuring by rememberSaveable {mutableStateOf<String?>(null)}
    // Währenddessen von Hand entschieden: diese Gruppen lässt das Ergebnis in Ruhe
    var decided by rememberSaveable {mutableStateOf(emptyList<String>())}
    fun measure(key:String) {decided=emptyList();measuring=key}
    androidx.activity.compose.BackHandler(measuring!=null) {measuring=null}
    // Je Gruppe das schärfste Foto behalten; gleicher Inhalt hat gleiche Schärfe und wird nur einmal gemessen
    LaunchedEffect(measuring,report) {
        val key=measuring ?: return@LaunchedEffect;if(report==null) return@LaunchedEffect
        val chosen=report.groups.filter {it.kind==DuplicateKind.SIMILAR && (key==ALL || it.id==key)}
        val files=chosen.flatMap {it.files};val gate=Semaphore(4)
        val scores=coroutineScope {files.distinctBy {it.sha256}.map {file->async {gate.withPermit {file.sha256 to score(context,file.media)}}}.awaitAll().toMap()}
        // Neu markiert wird nur in diesen Gruppen; die neuen zuerst, sonst fielen sie an der Obergrenze weg
        val open=chosen.filter {group->group.files.none {it.media.id in decided}}
        onSelection((sharpestExtras(open,files.associate {it.media.id to scores[it.sha256]})+(currentSelection-open.flatMap {it.files}.map {it.media.id}.toSet())).take(MEDIA_ACTION_LIMIT).toSet())
        measuring=null
    }
    fun toggle(group:DuplicateGroup,id:String) {
        val marked=group.files.map {it.media.id}.filter {it in selection}
        if(measuring!=null) decided=decided+id
        when {
            id in selection->unmark(setOf(id))
            group.files.size-marked.size>1->{
                // An der Obergrenze weicht eine nur vorgemerkte Kopie; sie ist nach dem Löschen wieder dabei
                val room=if(selection.size<MEDIA_ACTION_LIMIT) emptySet() else setOfNotNull(extras.lastOrNull {it.media.id in selection && it.media.id !in marked}?.media?.id)
                if(selection.size-room.size<MEDIA_ACTION_LIMIT) {spared=spared-id;onSelection(selection-room+id)}
            }
            // Die letzte bleibende Datei angetippt: tauschen, damit immer eine übrig ist
            else->{spared=spared-id+marked.first();onSelection(selection-marked.first()+id)}
        }
    }
    // Nach einem Prozessende kommt die Antwort vor der Bibliothek: eine leere Suche löschte nur das alte Ergebnis
    val scan=rememberWithNotifications {measuring=null;if(state.media.isNotEmpty()) onScan(similar,archived)}
    // Einmal fragen wie beim ZIP-Archiv, eine Ablehnung gilt
    val location=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {scan()}
    val startScan={
        options=false;filter=null;chosen=null;spared=emptyList();onSelection(emptySet())
        if(de.luma.gallery.data.DuplicateScanner.originals(context) || state.media.none {!it.isVideo && it.uri.authority==android.provider.MediaStore.AUTHORITY}) scan()
        else location.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
    }
    val canScan=!checking && !scanning && state.media.any {!it.isVideo && !it.isImported && canManageMedia(it)}
    val largeText=LocalDensity.current.fontScale>1.3f
    val list=rememberLazyListState()
    LaunchedEffect(scanning) {if(scanning) list.scrollToItem(0)}
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={measuring=null;onBack()}) {Icon(LumaIcons.ArrowBack,strings.getString(R.string.back))}
            Text(strings.getString(R.string.duplicates_short),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            if(report!=null) {
                IconButton(onClick=startScan,enabled=canScan) {Icon(LumaIcons.Refresh,strings.getString(R.string.duplicates_rescan))}
                // Die Liste hält ihre Stelle, wenn darüber etwas dazukommt: ohne Rollen klappten die Optionen unsichtbar auf
                IconButton(onClick={options=!options;if(options) scope.launch {withFrameNanos {};list.scrollToItem(0)}}) {Icon(LumaIcons.Tune,strings.getString(R.string.duplicates_options),tint=if(options) MaterialTheme.colorScheme.primary else LocalContentColor.current)}
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
        val columns=if(maxWidth>=600.dp) (minOf(maxWidth,1100.dp)/170.dp).toInt().coerceIn(3,6) else if(largeText) 2 else 3
        val phone=maxWidth<600.dp
        val rows=remember(groups,columns,phone) {groups.flatMapIndexed {number,group->
            // Zwei Fotos füllen auf dem Handy die Breite, so sieht man Unterschiede besser
            val parts=group.files.chunked(if(phone && group.files.size==2) 2 else columns)
            parts.mapIndexed {index,files->TileRow(number+1,group,files,index==0,index==parts.lastIndex)}
        }}
        // Rechts bleibt Platz für den Ziehgriff
        val side=if(rows.size>6) 28.dp else 12.dp
        LazyColumn(Modifier.fillMaxSize().pageWidth(1100.dp).testTag("duplicates_list"),list,contentPadding=PaddingValues(start=12.dp,end=side,bottom=16.dp)) {
            if(scanning || report==null || options) item(key="controls") {
                Surface(Modifier.pageWidth().padding(vertical=8.dp),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        if(scanning) {
                            Text(strings.getString(if(scanTask?.comparing==true) R.string.duplicates_comparing else R.string.duplicates_hashing))
                            LinearProgressIndicator(progress={if(scanTotal==0) 0f else scanDone.toFloat()/scanTotal},modifier=Modifier.fillMaxWidth())
                            Text(strings.getString(R.string.review_progress,scanDone,scanTotal))
                            Text(strings.getString(R.string.background_continues),style=MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick=onCancel,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.background_pause))}
                        } else {
                            Text(strings.getString(R.string.duplicates_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            SettingSwitch(strings.getString(R.string.duplicates_include_similar),null,similar,!checking) {similar=it}
                            SettingSwitch(strings.getString(R.string.duplicates_include_archive),null,archived,!checking) {archived=it}
                            scanTask?.takeIf {it.similar!=similar || it.archived!=archived}?.let {Text(strings.getString(R.string.duplicates_settings_changed),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)}
                            if(scanTask?.status==AnalysisStatus.PAUSED || scanTask?.status==AnalysisStatus.FAILED) {
                                OutlinedButton(onClick=onResume,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.background_resume))}
                                Text(strings.getString(R.string.review_progress,scanDone,scanTotal),style=MaterialTheme.typography.bodySmall)
                            }
                            Button(onClick=startScan,enabled=canScan,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.duplicates_scan))}
                            if(report!=null) TextButton(onClick={options=false;measuring=null;onSelection(emptySet());onReset()},enabled=!checking) {Text(strings.getString(R.string.duplicates_discard))}
                        }
                    }
                }
            }
            state.duplicateError?.let {item(key="error") {Text(it,Modifier.padding(8.dp),color=MaterialTheme.colorScheme.error)}}
            if(report!=null) item(key="summary") {
                Column(Modifier.padding(horizontal=4.dp)) {
                    val free=remember(extras) {extras.sumOf {it.bytes}}
                    if(report.groups.isEmpty()) Text(strings.getString(R.string.duplicates_none),style=MaterialTheme.typography.titleMedium)
                    else if(free>0) Text(strings.getString(R.string.duplicates_free,android.text.format.Formatter.formatShortFileSize(context,free)),style=MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull(strings.getQuantityString(R.plurals.duplicates_groups,report.groups.size,report.groups.size),strings.getQuantityString(R.plurals.duplicates_checked,report.checked,report.checked),
                        report.unavailable.takeIf {it>0}?.let {strings.getString(R.string.duplicates_unreadable,it)}).joinToString(" · "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(!report.original && extras.isNotEmpty()) Text(strings.getString(R.string.duplicates_without_location),Modifier.padding(top=4.dp),style=MaterialTheme.typography.bodySmall)
                    if(report.groups.map {it.kind}.distinct().size>1 || filter!=null) LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        item {FilterChip(filter==null,{filter=null},{Text("${strings.getString(R.string.all)} ${report.groups.size}")})}
                        items(DuplicateKind.entries) {kind->FilterChip(filter==kind,{filter=kind},{Text("${strings.getString(kind.labelRes)} ${report.groups.count {it.kind==kind}}")})}
                    }
                    if(filter!=DuplicateKind.SIMILAR && selection.size<MEDIA_ACTION_LIMIT && extras.any {it.media.id !in selection && (!automatic || it.media.id in spared)}) TextButton(onClick={chosen=true;spared=emptyList();onSelection(report.withExtras(selection,emptyList(),state.favorites))},enabled=!checking) {Text(strings.getString(R.string.duplicates_select_extras))}
                }
            }
            val firstSimilar=rows.indexOfFirst {it.group.kind==DuplicateKind.SIMILAR}
            itemsIndexed(rows,key={_,row->"row:${row.group.id}:${row.files.first().media.id}"}) {index,row->
                if(index==firstSimilar) Column(Modifier.padding(start=4.dp,end=4.dp,top=12.dp)) {
                    Text(strings.getString(R.string.duplicates_similar_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(groups.count {it.kind==DuplicateKind.SIMILAR}>1) TextButton(onClick={measure(ALL)},enabled=!checking && measuring==null) {Busy(measuring==ALL);Text(strings.getString(R.string.duplicates_keep_sharpest_all))}
                }
                // Jede Bildreihe ist ein eigener Listeneintrag, sonst bremste eine Gruppe mit Hunderten Fotos; zusammen sehen sie wie eine Karte aus
                Surface(Modifier.padding(top=if(row.first) 12.dp else 0.dp),shape=RoundedCornerShape(topStart=if(row.first) 24.dp else 0.dp,topEnd=if(row.first) 24.dp else 0.dp,bottomStart=if(row.last) 24.dp else 0.dp,bottomEnd=if(row.last) 24.dp else 0.dp),
                    color=MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,top=if(row.first) 6.dp else 0.dp,bottom=12.dp)) {
                        if(row.first) Row(Modifier.fillMaxWidth().heightIn(min=40.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            val exact=row.group.kind==DuplicateKind.EXACT
                            Text(if(exact) row.group.files.first().media.name else strings.getQuantityString(R.plurals.duplicates_similar_count,row.group.files.size,row.group.files.size),
                                Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.MiddleEllipsis)
                            if(exact) Text("${row.group.files.size} × ${android.text.format.Formatter.formatShortFileSize(context,row.group.files.first().bytes)}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            else TextButton(onClick={measure(row.group.id)},enabled=!checking && measuring==null) {Busy(measuring==row.group.id);Text(strings.getString(R.string.duplicates_keep_sharpest))}
                        }
                        // Kürzt der Weg zwei verschiedene Ordner auf denselben Text, stehen sie ganz da
                        val full=remember(row.group) {row.group.files.map {it.media}.distinctBy {it.folder}.let {all->all.distinctBy {folderPath(it)}.size<all.size}}
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            row.files.forEach {file->DuplicateTile(row.group,file,file.media,file.media.id in selection,!checking,full,state.thumbnailRevision,Modifier.weight(1f),{onPreview(row.group,file.media)}) {toggle(row.group,file.media.id)}}
                            repeat((if(phone && row.group.files.size==2) 2 else columns)-row.files.size) {Spacer(Modifier.weight(1f))}
                        }
                    }
                }
            }
        }
        FastScroller(list,Modifier.align(Alignment.TopEnd),always=true) {index->rows.getOrNull(index-(list.layoutInfo.totalItemsCount-rows.size))?.let {strings.getString(R.string.review_progress,it.number,groups.size)}}
        }
        if(shown.isNotEmpty()) Surface(Modifier.snackbarClearance(),color=MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp)) {
                val text:@Composable (Modifier)->Unit={modifier->Column(modifier) {
                    Text(strings.getQuantityString(R.plurals.duplicates_marked,shown.size,shown.size),style=MaterialTheme.typography.titleSmall)
                    Text(android.text.format.Formatter.formatShortFileSize(context,shown.sumOf {it.bytes}),style=MaterialTheme.typography.bodySmall)
                }}
                val buttons:@Composable RowScope.()->Unit={
                    IconButton(onClick={if(extras.any {it.media.id in shownIds}) chosen=false;if(measuring!=null) decided=decided+shownIds;unmark(shownIds)},enabled=!checking) {Icon(LumaIcons.Close,strings.getString(R.string.clear_selection))}
                    Button(onClick={onRemove(shownIds)},enabled=!checking) {Text(strings.getString(if(trash) R.string.move_to_trash else R.string.permanently_delete))}
                }
                if(largeText) {text(Modifier);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically,content=buttons)}
                else Row(verticalAlignment=Alignment.CenterVertically) {text(Modifier.weight(1f).padding(start=8.dp));buttons()}
                if(selection.size>=MEDIA_ACTION_LIMIT) Text(strings.getString(R.string.duplicates_limit,MEDIA_ACTION_LIMIT),Modifier.padding(start=8.dp),style=MaterialTheme.typography.bodySmall)
                if(checking) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Busy(active:Boolean) {if(active) {CircularProgressIndicator(Modifier.size(16.dp),strokeWidth=2.dp);Spacer(Modifier.width(8.dp))}}

// Antippen wechselt zwischen „bleibt“ und „löschen“, das Eck-Symbol zeigt das Foto groß
@Composable
private fun DuplicateTile(group:DuplicateGroup,file:DuplicateFile,media:GalleryMedia,marked:Boolean,enabled:Boolean,fullPath:Boolean,revision:Long,modifier:Modifier,onPreview:()->Unit,onToggle:()->Unit) {
    val strings=appStrings()
    val path=folderPath(media,fullPath).let {if(media.folder.contains('/') && !media.folder.startsWith(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)) strings.getString(R.string.folder_on_card,it) else it}
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxSize().toggleable(marked,enabled,Role.Checkbox) {onToggle()}.semantics {
                contentDescription=strings.getString(R.string.duplicates_mark_file,media.name)+", "+path
                stateDescription=strings.getString(if(marked) R.string.delete else R.string.duplicates_stays)
            }) {
                AsyncImage(albumThumbnailRequest(media,revision),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                if(marked) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.5f)))
                Surface(Modifier.align(Alignment.BottomStart).padding(6.dp),shape=RoundedCornerShape(50),
                    color=if(marked) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface.copy(alpha=.9f),contentColor=if(marked) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface) {
                    Row(Modifier.padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        Icon(if(marked) LumaIcons.DeleteOutline else LumaIcons.Check,null,Modifier.size(14.dp))
                        Text(strings.getString(if(marked) R.string.delete else R.string.duplicates_stays),Modifier.clearAndSetSemantics {},style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
            IconButton(onClick=onPreview,modifier=Modifier.align(Alignment.TopEnd)) {
                Surface(shape=RoundedCornerShape(50),color=Color.Black.copy(alpha=.5f),contentColor=Color.White) {Icon(LumaIcons.Enlarge,strings.getString(R.string.duplicates_enlarge,media.name),Modifier.padding(7.dp).size(14.dp))}
            }
        }
        if(group.kind==DuplicateKind.SIMILAR) Text(android.text.format.Formatter.formatShortFileSize(LocalContext.current,file.bytes),Modifier.padding(top=4.dp),style=MaterialTheme.typography.labelMedium,maxLines=1)
        Text(path,Modifier.padding(top=2.dp),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=if(fullPath) 5 else 3,overflow=TextOverflow.Ellipsis)
    }
}
