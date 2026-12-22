package de.luma.gallery.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.GalleryState
import de.luma.gallery.R
import de.luma.gallery.data.Sharpness
import de.luma.gallery.model.*
import kotlinx.coroutines.launch

// Inhalt auf breiten Bildschirmen schmal und mittig halten, wie die Einstellungen
internal fun Modifier.pageWidth(max:Dp=720.dp)=fillMaxWidth().wrapContentWidth().widthIn(max=max).fillMaxWidth()

// Je ähnlicher Gruppe bleibt das schärfste Foto; Fotos ohne Messwert werden nie markiert, also bleibt jede Gruppe erhalten
internal fun DuplicateReport.sharpestExtras(scores:Map<String,Double?>):Set<String> = groups.filter {it.kind==DuplicateKind.SIMILAR}.flatMap {group->
    group.files.filter {scores[it.media.id]!=null}.sortedByDescending {scores[it.media.id]}.drop(1).map {it.media.id}
}.take(MEDIA_ACTION_LIMIT).toSet()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DuplicatesScreen(state:GalleryState,selection:Set<String>,onSelection:(Set<String>)->Unit,onBack:()->Unit,
    onScan:(Boolean,Boolean)->Unit,onCancel:()->Unit,onReset:()->Unit,onPreview:(DuplicateGroup,GalleryMedia)->Unit,onRemove:(Set<String>)->Unit,checking:Boolean=false,onResume:()->Unit={}) {
    val strings=appStrings()
    val scanTask=state.duplicateTask;val scanning=scanTask?.active==true;val scanDone=scanTask?.done?:0;val scanTotal=scanTask?.total?:0
    var similar by rememberSaveable {mutableStateOf(true)}
    var archived by rememberSaveable {mutableStateOf(false)}
    LaunchedEffect(state.duplicateTask?.id) {state.duplicateTask?.let {similar=it.similar;archived=it.archived}}
    var filter by rememberSaveable {mutableStateOf<DuplicateKind?>(null)}
    val report=state.duplicateReport
    // Entfernt wird nur, was der Filter zeigt: Ausgeblendete Markierungen bleiben erhalten und gelten wieder unter „Alle“
    val shown=remember(selection,filter,report) {if(report==null) emptySet() else if(filter==null) selection else report.groups.filter {it.kind==filter}.flatMap {g->g.files.map {it.media.id}}.toSet().let {ids->selection.filterTo(LinkedHashSet()) {it in ids}}}
    // Wie Galerie, Alben und Papierkorb: Zurück hebt zuerst die sichtbare Auswahl auf, ausgeblendete Markierungen bleiben
    androidx.activity.compose.BackHandler(shown.isNotEmpty()) {onSelection(selection-shown)}
    val currentReport by rememberUpdatedState(report)
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var sharpening by remember {mutableStateOf<Pair<Int,Int>?>(null)}
    // Nach einem Prozessende lädt das Ergebnis erst: bis dahin sagt es nichts über die Markierungen
    LaunchedEffect(report) {if(report!=null) onSelection(selection.intersect(report.groups.flatMap {it.files}.map {it.media.id}.toSet()))}
    val currentSelection by rememberUpdatedState(selection)
    // Neu markiert wird nur die eigene Art, Markierungen der anderen bleiben; die neuen zuerst, sonst fielen sie an der Obergrenze weg
    fun mark(kind:DuplicateKind,report:DuplicateReport,ids:Set<String>) {
        val own=report.groups.filter {it.kind==kind}.flatMapTo(HashSet()) {g->g.files.map {it.media.id}}
        onSelection((ids+(currentSelection-own)).take(MEDIA_ACTION_LIMIT).toSet())
    }
    // Nach einem Prozessende kommt die Antwort vor der Bibliothek: eine leere Suche löschte nur das alte Ergebnis
    val scan=rememberWithNotifications {if(state.media.isNotEmpty()) onScan(similar,archived)}
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack) {Icon(LumaIcons.ArrowBack,strings.getString(R.string.back))}
            Text(strings.getString(R.string.duplicates_title),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
        }
        val full:LazyGridItemSpanScope.()->GridItemSpan={GridItemSpan(maxLineSpan)}
        // Auf breiten Bildschirmen stehen die Dateien nebeneinander, Steuerung und Überschriften über die ganze Breite
        LazyVerticalGrid(GridCells.Adaptive(320.dp),Modifier.weight(1f).pageWidth(1100.dp),contentPadding=PaddingValues(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item(span=full) {
                Surface(Modifier.pageWidth(),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(strings.getString(R.string.duplicates_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        SettingSwitch(strings.getString(R.string.duplicates_include_similar),null,similar,!scanning && !checking) {similar=it}
                        SettingSwitch(strings.getString(R.string.duplicates_include_archive),null,archived,!scanning && !checking) {archived=it}
                        state.duplicateTask?.takeIf {!it.active && (it.similar!=similar || it.archived!=archived)}?.let {Text(strings.getString(R.string.duplicates_settings_changed),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)}
                        if(scanning) {
                            Text(strings.getString(if(scanTask?.comparing==true) R.string.duplicates_comparing else R.string.duplicates_hashing))
                            LinearProgressIndicator(progress={if(scanTotal==0) 0f else scanDone.toFloat()/scanTotal},modifier=Modifier.fillMaxWidth())
                            Text(strings.getString(R.string.review_progress,scanDone,scanTotal))
                            Text(strings.getString(R.string.background_continues),style=MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick=onCancel,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.background_pause))}
                        } else Button(onClick={onSelection(emptySet());scan()},enabled=!checking && state.media.any {!it.isVideo && !it.isImported && canManageMedia(it)},modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.duplicates_scan))}
                        if(state.duplicateTask?.status in listOf(de.luma.gallery.data.AnalysisStatus.PAUSED,de.luma.gallery.data.AnalysisStatus.FAILED)) {
                            OutlinedButton(onClick=onResume,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.background_resume))}
                            Text(strings.getString(R.string.review_progress,scanDone,scanTotal),style=MaterialTheme.typography.bodySmall)
                        }
                        if(report!=null && !scanning) TextButton(onClick={onSelection(emptySet());onReset()},enabled=!checking) {Text(strings.getString(R.string.duplicates_discard))}
                        state.duplicateError?.let {Text(it,color=MaterialTheme.colorScheme.error)}
                    }
                }
            }
            if(report!=null) item(span=full) {
                Column {
                    Text(listOf(strings.getQuantityString(R.plurals.duplicates_checked,report.checked,report.checked),strings.getQuantityString(R.plurals.duplicates_groups,report.groups.size,report.groups.size),strings.getString(R.string.duplicates_unreadable,report.unavailable)).joinToString(" · "),style=MaterialTheme.typography.bodySmall)
                    if(report.groups.isEmpty()) Text(strings.getString(R.string.duplicates_none),style=MaterialTheme.typography.titleMedium)
                    else {
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            item {FilterChip(filter==null,{filter=null},{Text(strings.getString(R.string.all))})}
                            items(DuplicateKind.entries) {kind->FilterChip(filter==kind,{filter=kind},{Text(strings.getString(kind.labelRes))})}
                        }
                        FlowRow(verticalArrangement=Arrangement.Center) {
                            if(filter!=DuplicateKind.SIMILAR && report.groups.any {it.kind==DuplicateKind.EXACT}) TextButton(onClick={mark(DuplicateKind.EXACT,report,report.exactExtras())},enabled=!checking && sharpening==null) {Text(strings.getString(R.string.duplicates_select_extras))}
                            if(filter!=DuplicateKind.EXACT && report.groups.any {it.kind==DuplicateKind.SIMILAR}) TextButton(onClick={
                                val files=report.groups.filter {it.kind==DuplicateKind.SIMILAR}.flatMap {it.files}
                                // Gleicher Inhalt hat gleiche Schärfe: jede Datei nur einmal messen
                                val unique=files.distinctBy {it.sha256}
                                sharpening=0 to unique.size
                                scope.launch {
                                    try {
                                        val byHash=unique.mapIndexed {index,file->(file.sha256 to Sharpness.score(context,file.media)).also {sharpening=index+1 to unique.size}}.toMap()
                                        if(currentReport===report) mark(DuplicateKind.SIMILAR,report,report.sharpestExtras(files.associate {it.media.id to byHash[it.sha256]}))
                                    } finally {sharpening=null}
                                }
                            },enabled=!checking && sharpening==null) {
                                sharpening?.let {(done,total)->
                                    CircularProgressIndicator(progress={if(total==0) 0f else done.toFloat()/total},modifier=Modifier.size(16.dp),strokeWidth=2.dp);Spacer(Modifier.width(8.dp))
                                    Text(strings.getString(R.string.review_progress,done,total))
                                } ?: Text(strings.getString(R.string.duplicates_keep_sharpest))
                            }
                        }
                    }
                }
            }
            report?.groups.orEmpty().filter {filter==null || it.kind==filter}.forEach {group->
                item(key="group:${group.id}",span=full) {
                    Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(strings.getString(group.kind.labelRes),style=MaterialTheme.typography.titleMedium)
                        if(group.kind==DuplicateKind.SIMILAR) Text(strings.getString(R.string.duplicates_similar_hint),style=MaterialTheme.typography.bodySmall)
                    }
                }
                val remaining=group.files.count {it.media.id !in selection}
                items(group.files,key={"file:${it.media.id}"}) {file->
                    val id=file.media.id;val checked=id in selection
                    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                            AsyncImage(file.media.uri,file.media.name,Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)).clickable {onPreview(group,file.media)},contentScale=ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(horizontal=10.dp).clickable {onPreview(group,file.media)}) {
                                Text(file.media.name,style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(file.media.album,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                                Text(android.text.format.Formatter.formatFileSize(context,file.bytes),style=MaterialTheme.typography.bodySmall)
                                if(!checked && remaining==1) Text(strings.getString(R.string.duplicates_kept),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
                            }
                            RoundCheckbox(checked,{onSelection(if(checked) selection-id else selection+id)},enabled=!checking && (checked || remaining>1 && selection.size<MEDIA_ACTION_LIMIT),modifier=Modifier.semantics {contentDescription=strings.getString(R.string.duplicates_mark_file,file.media.name)})
                        }
                    }
                }
            }
        }
        if(shown.isNotEmpty()) Surface(Modifier.snackbarClearance(),color=MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(strings.getQuantityString(R.plurals.media_count,shown.size,shown.size))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick={onSelection(selection-shown)},enabled=!checking) {Text(strings.getString(R.string.clear_selection))}
                    Button(onClick={onRemove(shown)},enabled=!checking) {Text(strings.getString(R.string.duplicates_review_title))}
                }
                if(checking) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}
