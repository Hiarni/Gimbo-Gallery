package de.luma.gallery.ui

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import de.luma.gallery.data.*
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val documentEntrySaver = androidx.compose.runtime.saveable.listSaver<DocumentEntry?, Any>(
    save = { entry -> entry?.let { listOf(it.uri, it.name, it.mime, it.flags, it.size) }.orEmpty() },
    restore = { DocumentEntry(it[0] as Uri, it[1] as String, it[2] as String, it[3] as Int, it[4] as Long) })

@Composable
fun FileToolsScreen(onBack: () -> Unit, onChanged: () -> Unit,requestedFolder:String?=null,requestedAction:FolderAction?=null,
    useTrash:Boolean=false,changed:Long=0,onTrash:(List<de.luma.gallery.model.GalleryMedia>,List<DocumentEntry>)->Unit={_,_->}) {
    val context = LocalContext.current
    val strings = appStrings()
    val tools = remember { DocumentTools(context) }
    val scope = rememberCoroutineScope()
    var handledAction by rememberSaveable(requestedFolder,requestedAction) {mutableStateOf(false)}
    var stack by rememberSaveable { mutableStateOf(emptyList<Uri>()) }
    val folderScrollStates=rememberSaveableStateHolder()
    var entries by remember { mutableStateOf(emptyList<DocumentEntry>()) }
    var parent by remember { mutableStateOf<DocumentEntry?>(null) }
    var localBusy by remember { mutableStateOf(false) }
    val transfer by TransferController.state.collectAsState()
    val busy = localBusy || transfer.running
    // Wie TransferController.startDocumentAction: während eine Übertragung unterbrochen ist oder ein Verschieben auf das Löschen wartet, keine Dateiaktionen
    val documentActionsBlocked = transfer.interrupted || transfer.moveSources.isNotEmpty()
    LaunchedEffect(Unit) { runCatching { TransferController.inspect(context) } }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var deleting by rememberSaveable(stateSaver = documentEntrySaver) {mutableStateOf<DocumentEntry?>(null)}
    var naming by rememberSaveable { mutableStateOf(false) }
    var renamed by rememberSaveable(stateSaver = documentEntrySaver) { mutableStateOf<DocumentEntry?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    // Überlebt Drehen in der Ordnerauswahl, sonst kommt das Ziel ohne Quelle zurück und nichts passiert
    var source by rememberSaveable(stateSaver = documentEntrySaver) { mutableStateOf<DocumentEntry?>(null) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var destination by rememberSaveable(stateSaver = documentEntrySaver) { mutableStateOf<DocumentEntry?>(null) }
    var progress by remember { mutableStateOf<DocumentTransferProgress?>(null) }
    fun run(folderTransfer: Boolean = false, operation: suspend () -> Unit) {
        // Frisch lesen: nach dem Abbrechen in back() wäre der Wert aus der Komposition veraltet
        if (localBusy || TransferController.state.value.running) return
        localBusy = true; error = null; status = null; progress = null
        job = scope.launch {
            try { operation() } catch (e: Exception) {
                if (e is CancellationException) {
                    status = strings.getString(if (folderTransfer) R.string.folder_transfer_cancelled else R.string.file_transfer_cancelled)
                    throw e
                }
                error = e.userMessage(strings, R.string.file_action_failed) +
                    if (folderTransfer) "\n" + strings.getString(R.string.folder_partial_hint) else ""
            } finally { localBusy = false; progress = null }
        }
    }
    // Cloud-Anbieter liefern oft erst eine Teilliste und laden nach
    var incomplete by remember {mutableStateOf(false)}
    suspend fun reload() {
        stack.lastOrNull()?.let {uri->
            val loadedParent=tools.describe(uri)
            var more=false
            // Was im Papierkorb liegt, bewahrt Android unter eigenem Namen im selben Ordner auf: hier nicht als Datei zeigen
            val loadedEntries=tools.children(uri,partial=true) {more=true}.filterNot {it.name.startsWith(".trashed-")}
            if(stack.lastOrNull()==uri) {entries=loadedEntries;parent=loadedParent;incomplete=more}
        }
    }
    LaunchedEffect(Unit) {if(stack.isNotEmpty()) run {reload()}}
    val firstChange=remember {changed}
    LaunchedEffect(changed) {if(changed!=firstChange && !localBusy) runCatching {reload()}}
    // Bis zu 10 s von selbst vervollständigen, ohne die Bedienung zu sperren
    LaunchedEffect(incomplete,stack.lastOrNull()) {
        if(!incomplete) return@LaunchedEffect
        repeat(20) {kotlinx.coroutines.delay(500);if(!localBusy) runCatching {reload()}}
        incomplete=false
    }
    var seenEvent by rememberSaveable {mutableLongStateOf(TransferController.state.value.event)}
    LaunchedEffect(transfer.event) {if(transfer.event!=seenEvent) {seenEvent=transfer.event;status=transfer.message;runCatching {reload()};onChanged()}}
    fun grant(uri: Uri) {
        try { context.contentResolver.takePersistableUriPermission(uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        catch (_: SecurityException) { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    val openKeys = listOfNotNull(stack.firstOrNull(), destination?.uri).mapNotNull { runCatching { permissionKey(it.toString()) }.getOrNull() }
    DisposableEffect(openKeys) { openFolders.addAll(openKeys); onDispose { openFolders.removeAll(openKeys.toSet()) } }
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) run { val previous = stack.firstOrNull(); grant(uri); stack = listOf(tools.root(uri)); reload()
            previous?.takeIf { old -> listOfNotNull(uri, destination?.uri).none { permissionKey(it.toString()) == permissionKey(old.toString()) } }?.let { old -> withContext(Dispatchers.IO) { releaseUnusedPermission(context, old, ignoreOpen = true) } } }
    }
    val targetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        // Nach dem Drehen in der Auswahl kommt das Ergebnis vor dem ersten Einlesen, das dann ausfällt: hier nachholen
        if (uri != null) run { grant(uri); destination = tools.describe(tools.root(uri)); if (parent == null) reload() }
        else source = null
    }
    LaunchedEffect(entries,requestedFolder,requestedAction,busy,transfer.interrupted) {
        if(!handledAction && !busy && requestedAction!=null && requestedFolder!=null && stack.size==1 &&
            (requestedAction !in listOf(FolderAction.COPY,FolderAction.MOVE) || !transfer.interrupted)) {
            val matches=entries.filter {it.directory && runCatching {folderKeyMatches(android.provider.DocumentsContract.getDocumentId(it.uri),requestedFolder)}.getOrDefault(false)}
            if(matches.size==1) {
                val item=matches.single();handledAction=true
                when(requestedAction) {
                    FolderAction.RENAME -> if(item.renameable) {renamed=item;name=item.name;naming=true}
                    FolderAction.DELETE -> if(item.deletable) deleting=item
                    FolderAction.COPY,FolderAction.MOVE -> {source=item;moving=requestedAction==FolderAction.MOVE;targetPicker.launch(null)}
                }
            }
        }
    }
    fun back() {
        if (transfer.running) onBack()
        // Laufendes Laden zuerst abbrechen, sonst bliebe Zurück wirkungslos
        else scope.launch { job?.cancelAndJoin(); if (stack.size > 1) run { stack = stack.dropLast(1); reload() } else onBack() }
    }
    androidx.activity.compose.BackHandler { back() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::back) { Icon(LumaIcons.ArrowBack, strings.getString(R.string.back)) }
            Text(strings.getString(R.string.file_tools), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).pageWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Ließ sich der geöffnete Ordner nicht lesen, steht hier noch der vorige: Name und Anlegen gehörten dann zu verschiedenen Ordnern
        val shownParent = parent?.takeIf { it.uri == stack.lastOrNull() }
        requestedFolder?.let {Text(strings.getString(R.string.folder_parent_grant,folderKeyLabel(it)),style=MaterialTheme.typography.bodyMedium)}
        Text(strings.getString(R.string.file_tools_hint), style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { treePicker.launch(null) }, enabled = !busy) { Text(strings.getString(R.string.choose_folder)) }
            OutlinedButton(onClick = { renamed = null; name = ""; naming = true }, enabled = !busy && !documentActionsBlocked && shownParent?.canCreate == true) { Text(strings.getString(R.string.create_folder)) }
        }
        shownParent?.let { Text(it.name, style = MaterialTheme.typography.titleMedium) }
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            (transfer.progress ?: progress)?.let { current ->
                val phase = strings.getString(when (current.phase) {
                    DocumentTransferPhase.SCANNING -> R.string.folder_scanning
                    DocumentTransferPhase.COPYING -> R.string.folder_copying
                    DocumentTransferPhase.VERIFYING -> R.string.folder_verifying
                    DocumentTransferPhase.REMOVING -> R.string.folder_removing
                })
                Text(if (current.total == 0) phase else strings.getString(R.string.folder_transfer_progress,
                    phase, current.completed, current.total, current.name), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { if (transfer.running) TransferController.cancel(context) else job?.cancel() }) { Text(strings.getString(if (transfer.running) R.string.transfer_pause else R.string.cancel)) }
        }
        if (transfer.interrupted && !transfer.running) {
            Text(strings.getString(R.string.transfer_interrupted))
            Row {
                TextButton(onClick = { run { TransferController.resume(context) } }) { Text(strings.getString(R.string.transfer_resume)) }
                TextButton(onClick = { run { TransferController.discard(context) } }) { Text(strings.getString(R.string.transfer_discard)) }
            }
            Text(strings.getString(R.string.transfer_discard_hint), style = MaterialTheme.typography.bodySmall)
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        status?.let { Text(it) }
        if(parent!=null && parent?.uri==stack.lastOrNull()) {
            if(incomplete && !busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(entries.isEmpty()) Box(Modifier.weight(1f)) {if(!incomplete) EmptyState(Icons.Rounded.FolderOff,strings.getString(R.string.file_tools_empty_title),strings.getString(R.string.file_tools_empty_hint))}
            else folderScrollStates.SaveableStateProvider(stack.last().toString()) {
            val folderList = androidx.compose.foundation.lazy.rememberLazyListState()
            Box(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), folderList, contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries, key = { it.uri.toString() }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().clickable(enabled = !busy && item.directory) { run { stack = stack + item.uri; reload() } }
                            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                                Icon(if (item.directory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile, null, Modifier.padding(9.dp).size(22.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(when { item.directory -> strings.getString(R.string.file_tools_folder); item.size >= 0 -> Formatter.formatFileSize(context, item.size); else -> item.mime },
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Box {
                                IconButton(onClick = { menu = true }, enabled = !busy) { Icon(LumaIcons.More, strings.getString(R.string.project_actions, item.name)) }
                                DropdownMenu(menu, { menu = false }) {
                                    if (item.renameable) DropdownMenuItem(text = { Text(strings.getString(R.string.rename)) }, onClick = { menu = false; renamed = item; name = item.name; naming = true }, enabled = !documentActionsBlocked)
                                    DropdownMenuItem(text = { Text(strings.getString(R.string.copy_file)) }, onClick = { menu = false; source = item; moving = false; targetPicker.launch(null) }, enabled = !transfer.interrupted)
                                    if (item.deletable) DropdownMenuItem(text = { Text(strings.getString(R.string.move_file)) }, onClick = { menu = false; source = item; moving = true; targetPicker.launch(null) }, enabled = !transfer.interrupted)
                                    if (item.deletable) DropdownMenuItem(text = { Text(strings.getString(R.string.delete)) }, onClick = { menu = false; deleting = item }, enabled = !documentActionsBlocked,
                                        colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error))
                                }
                            }
                        }
                    }
                }
            }
                FastScroller(folderList, Modifier.align(Alignment.TopEnd).offset(x = 16.dp))
            }
            }
        } else Spacer(Modifier.weight(1f))
        }
    }
    deleting?.let {selected->
        var plan by remember(selected) {mutableStateOf<de.luma.gallery.data.DeletePlan?>(null)}
        LaunchedEffect(selected) {
            try {plan=de.luma.gallery.data.DeletePlanner(context).plan(selected)}
            catch(e:Exception) {if(e is CancellationException) throw e;deleting=null;error=e.userMessage(strings,R.string.file_action_failed)}
        }
        DeleteEntrySheet(selected.name,selected.directory,plan,useTrash,onDismiss={deleting=null},
            onTrash={others->deleting=null;plan?.let {onTrash(it.media,if(others) it.others else emptyList())}},
            onForever={deleting=null;run {TransferController.startDocumentAction(context,de.luma.gallery.data.DocumentAction.DELETE,requireNotNull(stack.lastOrNull()),selected)}})
    }
    if (naming) AlertDialog(onDismissRequest = { naming = false }, title = { Text(strings.getString(if (renamed == null) R.string.create_folder else R.string.rename)) },
        text = { Column {OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(strings.getString(R.string.file_name)) })} },
        confirmButton = { TextButton(onClick = {
            val selected = renamed; val value = name; naming = false
            run {val current=requireNotNull(stack.lastOrNull());TransferController.startDocumentAction(context,if(selected==null) de.luma.gallery.data.DocumentAction.CREATE else de.luma.gallery.data.DocumentAction.RENAME,current,selected,value)}
        }, enabled = !busy && runCatching { documentName(name) }.isSuccess) { Text(strings.getString(R.string.save)) } },
        dismissButton = { TextButton(onClick = { naming = false }) { Text(strings.getString(R.string.cancel)) } })
    val selected = source; val target = destination
    // Abgebrochen: das eben erteilte Zielrecht wieder abgeben, außer es ist der gerade geöffnete Ordner
    fun dropTarget() { val old = destination; destination = null; source = null
        old?.takeIf { o -> stack.firstOrNull()?.let { permissionKey(it.toString()) } != permissionKey(o.uri.toString()) }?.let { o -> run { withContext(Dispatchers.IO) { releaseUnusedPermission(context, o.uri, ignoreOpen = true) } } } }
    if (selected != null && target != null) AlertDialog(onDismissRequest = ::dropTarget,
        title = { Text(strings.getString(if (moving) R.string.move_file else R.string.copy_file)) },
        text = { Text(strings.getString(when {
            selected.directory && moving -> R.string.move_folder_review
            selected.directory -> R.string.copy_folder_review
            moving -> R.string.move_review
            else -> R.string.copy_review
        }, selected.name, target.name)) },
        confirmButton = { TextButton(onClick = {
            val move = moving; destination = null; source = null
            run {
                TransferController.start(context, selected.uri, target.uri, move, stack.lastOrNull())
            }
        }, enabled = !busy && target.directory && target.canCreate) { Text(strings.getString(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = ::dropTarget) { Text(strings.getString(R.string.cancel)) } })
}

// Galerie-Ordner „Speicherort/relativer/Pfad/“ gegen eine Dokument-ID „primary:relativer/Pfad“: nur genau dieser Ort, kein gleichnamiger Ordner anderswo
internal fun folderKeyMatches(documentId:String,key:String):Boolean {
    val volume=key.substringBefore('/');val path=key.substringAfter('/',"").trimEnd('/')
    val documentVolume=documentId.substringBefore(':',"");val documentPath=documentId.substringAfter(':',"").trimEnd('/')
    if(documentVolume.isEmpty() || path.isEmpty()) return false
    val sameVolume=if(volume==android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY) documentVolume=="primary" else documentVolume.equals(volume,true)
    return sameVolume && documentPath.equals(path,true)
}
internal fun folderKeyLabel(key:String)=key.substringAfter('/',"").trimEnd('/').ifEmpty {key}
