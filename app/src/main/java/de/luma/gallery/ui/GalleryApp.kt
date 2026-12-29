package de.luma.gallery.ui

import de.luma.gallery.R
import de.luma.gallery.localization.appLocale
import de.luma.gallery.localization.userMessage
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import kotlin.math.roundToInt
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

@Composable
fun GalleryApp(vm: GalleryViewModel) {
    val strings = appStrings()
    val transfer by de.luma.gallery.data.TransferController.state.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(strings.configuration.locales.toLanguageTags()) { vm.refreshLocalizedErrors() }
    val editor = state.editor
    val context = LocalContext.current
    val activity = androidx.activity.compose.LocalActivity.current
    val snackbar = remember { SnackbarHostState() }
    val snackbarClearance = remember { SnackbarClearance() }
    var bottomBarHeight by remember { mutableIntStateOf(0) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var filesOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var projectsOpen by rememberSaveable { mutableStateOf(false) }
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    var openedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(state.exportSnapshot.event) {
        val export=state.exportSnapshot
        if(export.event>vm.handledReplaceEvent && export.fileReplaced && !export.running && state.editor?.source?.id==export.overwritingSourceId) {editing=false;vm.closeEditor()}
        if(!export.running) vm.handledReplaceEvent=maxOf(vm.handledReplaceEvent,export.event)
    }
    var filter by rememberSaveable { mutableStateOf(MediaFilter.PHOTOS) }
    // Reiter, von dem aus Archiv, Favoriten, Bildschirmfotos oder eine Kreativ-Sammlung geöffnet wurden; Zurück führt dorthin
    var backPage by rememberSaveable { mutableIntStateOf(0) }
    // Gesichert: nach Prozessende baute das Raster sonst erst mit der Standardzahl auf und die Scrollstelle verrutschte
    var sessionColumns by rememberSaveable { mutableIntStateOf(vm.galleryColumns ?: state.settings.columns) }
    var sessionColumnsDefault by rememberSaveable { mutableStateOf(vm.galleryDefaultColumns) }
    // Startfenster (Android 12+) im gewählten App-Design statt im Systemdesign zeigen
    LaunchedEffect(state.settingsReady,state.settings.theme) {
        if(state.settingsReady && android.os.Build.VERSION.SDK_INT>=31) context.getSystemService(android.app.UiModeManager::class.java)?.setApplicationNightMode(when(state.settings.theme) {
            ThemeMode.DARK -> android.app.UiModeManager.MODE_NIGHT_YES; ThemeMode.LIGHT -> android.app.UiModeManager.MODE_NIGHT_NO; ThemeMode.SYSTEM -> android.app.UiModeManager.MODE_NIGHT_AUTO })
    }
    LaunchedEffect(state.settingsReady,state.settings.columns) {
        if(state.settingsReady && vm.galleryDefaultColumns != state.settings.columns) {
            // Neues ViewModel nach Prozessende, Einstellung unverändert: die gesicherte Sitzung gilt weiter
            val keep=vm.galleryDefaultColumns==null && sessionColumnsDefault==state.settings.columns
            vm.galleryDefaultColumns=state.settings.columns;sessionColumnsDefault=state.settings.columns
            if(keep) vm.galleryColumns=sessionColumns else {vm.galleryColumns=state.settings.columns;sessionColumns=state.settings.columns}
        }
    }
    var sessionAlbumColumns by rememberSaveable {mutableIntStateOf(vm.albumColumns ?: state.settings.albumColumns)}
    var sessionAlbumColumnsDefault by rememberSaveable {mutableStateOf(vm.albumDefaultColumns)}
    LaunchedEffect(state.settingsReady,state.settings.albumColumns) {
        if(state.settingsReady && vm.albumDefaultColumns!=state.settings.albumColumns) {
            val keep=vm.albumDefaultColumns==null && sessionAlbumColumnsDefault==state.settings.albumColumns
            vm.albumDefaultColumns=state.settings.albumColumns;sessionAlbumColumnsDefault=state.settings.albumColumns
            if(keep) vm.albumColumns=sessionAlbumColumns else {vm.albumColumns=state.settings.albumColumns;sessionAlbumColumns=state.settings.albumColumns}
        }
    }
    var duplicateChecking by remember {mutableStateOf(false)}
    var vaultOpen by rememberSaveable {mutableStateOf(false)}
    var vaultVerifying by remember {mutableStateOf<Pair<Int,Int>?>(null)}
    var vaultSources by remember {mutableStateOf(vm.vaultSources)}
    // Hier und bei den folgenden: den Wert schon beim Aufbau lesen. Nur im SideEffect gelesen, liefe er bei einer Änderung nicht noch einmal
    vaultSources.let {SideEffect {vm.vaultSources=it}}
    // Geteilte Klartext-Kopien nicht liegen lassen, wenn der Tresor ohne Import geschlossen wird; nur die eines wartenden Auftrags bleiben (vor lock(), das braucht den Schlüssel)
    fun discardInbox() {de.luma.gallery.data.VaultController.discardInbox(context,vaultSources.map {it.uri})}
    // Sammeln statt als Schlüssel: das Leeren der Liste würde sonst die laufende Übernahme abbrechen
    // Fotos aus der Mediathek kommen nur mit Standort-Freigabe vollständig an: vorher fragen. Gesichert, damit Drehen nicht doppelt fragt
    var inboxAsking by rememberSaveable {mutableStateOf(false)}
    var inboxAsked by rememberSaveable {mutableStateOf(false)}
    val inboxLocation=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Nach einem Prozessende sind die geteilten Dateien nicht mehr da: sagen statt still nichts tun
        if(vm.vaultIncoming.value.isEmpty()) vm.interruptedNotice.value=strings.getString(R.string.vault_share_failed) else inboxAsked=true
        inboxAsking=false
    }
    LaunchedEffect(Unit) {combine(vm.vaultIncoming,snapshotFlow {inboxAsking}) {uris,asking->if(asking) emptyList() else uris}.collect {uris->
        if(uris.isEmpty()) return@collect
        if(!inboxAsked && uris.any(de.luma.gallery.data.OriginalStreams::eligible) && !de.luma.gallery.data.OriginalStreams.located(context)) {
            inboxAsking=true
            try {inboxLocation.launch(Manifest.permission.ACCESS_MEDIA_LOCATION);return@collect} catch(_:Exception) {inboxAsking=false}
        }
        inboxAsked=false
        // Freigaben anderer Apps gelten nur kurz: erst in den App-Speicher kopieren, dann verschlüsselt der Tresor in Ruhe
        var received=emptyList<GalleryMedia>()
        val copies=try {kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {val job=coroutineContext[kotlinx.coroutines.Job];de.luma.gallery.data.VaultInbox.receive(context,uris.take(500),vm.vaultIncomingType) {job?.ensureActive()}.also {received=it}}}
            catch(e:Exception) {
                // Drehung genau am Ende des Kopierens: der neue Effekt kopiert alles noch einmal
                if(e is kotlinx.coroutines.CancellationException) {received.forEach {de.luma.gallery.data.VaultInbox.discard(context,it.uri)};throw e}
                vm.vaultIncoming.compareAndSet(uris,emptyList());snackbar.showSnackbar(e.userMessage(strings,R.string.vault_share_failed));return@collect}
        // Erst nach dem Kopieren leeren: bricht eine Drehung das Kopieren ab, versucht der neue Effekt es erneut
        vm.vaultIncoming.compareAndSet(uris,emptyList())
        if(copies.isNotEmpty()) {vm.dropExternalItem();openedId=null;editing=false;discardInbox();vaultSources=copies;vaultOpen=true}
        // Über 500 Dateien, ohne Bild- oder Videotyp oder unlesbar: sagen, wie viele fehlen, statt sie still wegzulassen
        val lost=uris.size-copies.size
        if(lost>0) snackbar.showSnackbar(strings.getQuantityString(R.plurals.vault_items_failed,lost,lost))
    }}
    var vaultLocationPending by remember {mutableStateOf(vm.vaultLocationPending)}
    vaultLocationPending.let {SideEffect {vm.vaultLocationPending=it}}
    DisposableEffect(vaultOpen,activity) {
        // Beim Aufräumen ist vaultOpen schon der neue Wert: der alte entscheidet, sonst blieben Screenshots danach überall gesperrt
        val secure=vaultOpen
        if(secure) activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {if(secure) activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)}
    }
    var duplicatesOpen by rememberSaveable {mutableStateOf(false)}
    // Duplikat-Gruppen und „Überzählige auswählen“ haben keine Obergrenze: begrenzt speichern, sonst stürzt die App beim Wechsel in den Hintergrund ab
    var duplicatePreviewIds by rememberIdList(boundedIds) {null}
    var duplicateSelection by rememberIdList(boundedTransferIds) {emptyList()}
    var creativeOpen by rememberSaveable {mutableStateOf(false)}
    var creativeIds by rememberIdList<List<String>?>(boundedIds) {null}
    var creativeTitle by rememberSaveable {mutableStateOf("")}
    var creativeShown by rememberSaveable {mutableStateOf(false)}
    var collageIds by rememberSaveable {mutableStateOf<List<String>?>(null)}
    var collageBackground by rememberSaveable {mutableLongStateOf(0xFFF8F7FA)}
    val reviewDraft=remember {de.luma.gallery.data.ReviewDraft(context)}
    var savedReview by remember {mutableStateOf(reviewDraft.read())}
    var reviewIds by rememberSaveable {mutableStateOf<List<String>?>(null)}
    val extrasLibrary=remember(state.media,state.archived) {state.media.filter {it.id !in state.archived}}
    val shortcutCounts=remember(state.media,state.archived,state.favorites,state.trash,state.duplicateReport) {shortcutCounts(state.media,state.archived,state.favorites,state.trash.size,state.duplicateReport)}
    val scanMoods=rememberWithNotifications {if(extrasLibrary.isNotEmpty()) vm.scanMoods(extrasLibrary)}
    var album by rememberSaveable { mutableStateOf<String?>(null) }
    var importsOpen by rememberSaveable {mutableStateOf(false)}
    // Rückfragen bleiben beim Drehen offen
    var importsToRemove by rememberIdList(boundedIdSet) {null}
    var virtualAlbumId by rememberSaveable { mutableStateOf<String?>(null) }
    var managedFolder by rememberSaveable {mutableStateOf<String?>(null)}
    var managedFolderAction by rememberSaveable {mutableStateOf<FolderAction?>(null)}
    var sorting by remember {mutableStateOf(false)}
    var query by rememberSaveable { mutableStateOf("") }
    var recentSearches by rememberSaveable { mutableStateOf(listOf<String>()) }
    // Zurückzuholende Medien und ob sie aus dem Aussortieren stammen (dann geht auch die Bilanz zurück)
    var undoTrash by remember { mutableStateOf<Pair<List<GalleryMedia>, Boolean>?>(null) }
    var trashItem by rememberSaveable { mutableStateOf<String?>(null) }
    // „Frist ändern“ kommt aus dem Papierkorb: Zurück führt wieder dorthin
    var trashAfterSettings by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(settingsOpen) { if (!settingsOpen) trashAfterSettings = false }
    var folderTrash by rememberSaveable { mutableStateOf<String?>(null) }
    var manageOffer by rememberSaveable { mutableStateOf(false) }
    val uiScope = rememberCoroutineScope()
    var archivedOpen by rememberSaveable { mutableStateOf(false) }
    // Kopfzeile wie Material „enterAlways“; sie verbraucht den Scrollweg selbst, darum springt das Raster nicht
    var headerOffset by rememberSaveable { mutableFloatStateOf(0f) }
    val headerMax = remember { IntArray(1) }
    var headerLocked by remember { mutableStateOf(false) }
    val headerScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var lastDir = 0f
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (headerLocked) return androidx.compose.ui.geometry.Offset.Zero
                if (available.y != 0f) lastDir = available.y
                val old = headerOffset
                headerOffset = (old + available.y).coerceIn(-headerMax[0].toFloat(), 0f)
                return androidx.compose.ui.geometry.Offset(0f, headerOffset - old)
            }
            override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                // Halb sichtbar bleibt sie nicht stehen: nach oben gewischt zeigt sie sich, nach unten verschwindet sie
                val h = headerMax[0].toFloat()
                if (headerOffset < 0f && headerOffset > -h) androidx.compose.animation.core.animate(headerOffset, if (lastDir > 0f) 0f else -h) { v, _ -> headerOffset = v }
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    var transferIds by rememberIdList(boundedTransferIds) { emptyList() }
    var transferMove by rememberSaveable { mutableStateOf(false) }
    var transferTargetUri by rememberSaveable { mutableStateOf<String?>(null) }
    var moveKeep by rememberSaveable { mutableStateOf(false) }
    var moveChecking by remember { mutableStateOf(false) }
    val moveFinishing by vm.moveFinishing.collectAsStateWithLifecycle()
    var runningOrigin by rememberSaveable { mutableStateOf(ActionOrigin.PLAIN) }
    var runningIds by rememberIdList(boundedTransferIds) { emptyList() }
    // Größe der laufenden Dateiaktion für die Aussortier-Bilanz; vorher erfassen, danach fehlen die Dateien in der Bibliothek
    var runningBytes by rememberSaveable { mutableLongStateOf(0L) }
    // Bei sehr vielen Dateien fragt Android mehrmals; nach einem Prozessende dazwischen ist nur noch die Gesamtzahl bekannt
    var runningCount by rememberSaveable { mutableIntStateOf(0) }
    var runningOthers by rememberSaveable { mutableIntStateOf(0) }
    var selection by remember { mutableStateOf(vm.gallerySelection) }
    selection.let {SideEffect {vm.gallerySelection=it}}
    var batchIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var dateIds by rememberSaveable { mutableStateOf<List<String>?>(null) }
    val dateTask by vm.dateTask.collectAsStateWithLifecycle()
    val dateGrant = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.continueCaptureDates(it.resultCode == android.app.Activity.RESULT_OK) }
    LaunchedEffect(dateTask?.sender) { dateTask?.sender?.let { sender ->
        vm.captureDateAsked()
        try { dateGrant.launch(androidx.activity.result.IntentSenderRequest.Builder(sender).build()) } catch (_: Exception) { vm.continueCaptureDates(false) } } }
    // Der Dialog „Zu Album hinzufügen“ übersteht das Drehen; sehr große Auswahlen werden nicht gespeichert (Grenze des Zustands-Bundles)
    var albumPickerIds by rememberIdList<Set<String>?>(boundedIdSet) { null }
    var removeAlbumIds by rememberIdList(boundedIdSet) { null }
    fun startCollage(photos:List<GalleryMedia>,background:Long) {collageIds=photos.map {it.id};collageBackground=background;selection=emptySet()}
    // Zurück aus Archiv, Favoriten, Screenshots oder Kreativ-Sammlung führt zur Seite, von der die erste davon geöffnet wurde
    fun keepBackPage() {if(!archivedOpen && creativeIds==null && filter!=MediaFilter.FAVORITES && filter!=MediaFilter.SCREENSHOTS) backPage=page}
    fun openScreenshots() {keepBackPage();creativeOpen=false;creativeIds=null;page=0;filter=MediaFilter.SCREENSHOTS;album=null;virtualAlbumId=null;importsOpen=false;archivedOpen=false;selection=emptySet();headerOffset=0f}
    // Archivieren blendet Medien aus, das wirkt sonst wie Löschen: kurz bestätigen und Rückgängig anbieten
    fun archiveWithUndo(ids:Set<String>,archive:Boolean) {
        vm.archive(ids,archive)
        uiScope.launch {
            val text=strings.getQuantityString(if(archive) R.plurals.archived_items else R.plurals.unarchived_items,ids.size,ids.size)
            if(snackbar.showLatest(text,strings.getString(R.string.undo))==SnackbarResult.ActionPerformed) vm.archive(ids,!archive)
        }
    }
    fun openArchive() {keepBackPage();creativeIds=null;archivedOpen=true;page=0;filter=MediaFilter.ALL;album=null;virtualAlbumId=null;importsOpen=false;selection=emptySet();headerOffset=0f}
    val virtualAlbum = state.albums.find { it.id == virtualAlbumId }
    val locale = strings.appLocale
    val sortedMedia = remember(state.media, state.settings.sort, state.settings.newestFirst, locale) { vm.sortedLibrary.of(state.media, state.settings.sort, state.settings.newestFirst, locale) }
    val albumLibrary = remember(sortedMedia, state.archived, virtualAlbum, virtualAlbumId, archivedOpen,importsOpen,state.importedReferences,creativeIds,duplicatesOpen,duplicatePreviewIds) {
        val library=sortedMedia.filter { (it.id in state.archived) == archivedOpen }
        if(duplicatesOpen && duplicatePreviewIds!=null) duplicatePreviewIds.orEmpty().toHashSet().let {ids->sortedMedia.filter {it.id in ids}} else if(creativeIds!=null) creativeIds.orEmpty().toHashSet().let {ids->library.filter {it.id in ids}} else if(importsOpen) library.filter {it.id in state.importedReferences} else virtualAlbum?.let {albumMedia(it,library)} ?: if(virtualAlbumId==null) library else emptyList()
    }
    // Suchtexte nur auf der Suchseite und nur einmal je Bibliothek; Favoriten zählen nur für den Favoriten-Filter
    // Im Hintergrund, sobald die Suchseite offen ist: Tippen wartet dann nicht auf 100.000 Datumsformate
    // Die Tabelle bleibt im ViewModel: zurück auf der Suchseite oder nach dem Drehen wird sonst alles im Hauptthread gebaut
    fun currentSearchTable() = vm.searchTable?.takeIf { it.first === state.media && it.second == locale }
    val searchTable by produceState(currentSearchTable(), state.media, locale, page == 4) {
        val fresh = currentSearchTable()
        value = interimSearchTable(value, fresh, page == 4, locale)
        if (page != 4 || fresh != null) return@produceState
        val media = state.media
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Triple(media, locale, mediaSearchKeys(media, locale)) }.also { vm.searchTable = it }
    }
    val searchKeys = searchTable?.third
    val selectFilter = if(archivedOpen || duplicatesOpen) MediaFilter.ALL else filter
    val visibleMedia = remember(albumLibrary, selectFilter, archivedOpen, state.favorites.takeIf { selectFilter == MediaFilter.FAVORITES }, page, query, album, state.settings.newestFirst, state.settings.sort, locale,duplicatesOpen,searchKeys) {
        // Bis die Suchtexte fertig sind ungefiltert: sonst baute der erste Tastendruck alle Suchtexte im Hauptthread selbst
        selectMedia(albumLibrary,selectFilter,state.favorites,if(page==4 && !duplicatesOpen && searchKeys!=null) query else "",if(duplicatesOpen) null else album,state.settings.newestFirst,locale,state.settings.sort,searchKeys,sorted=true)
    }
    val scrollStates=rememberSaveableStateHolder()
    LaunchedEffect(collageIds==null) {if(collageIds==null) scrollStates.removeState("collage")}
    // Die Einstellungen öffnen immer ohne Suche und zugeklappt
    LaunchedEffect(settingsOpen) {if(!settingsOpen) scrollStates.removeState("settings")}
    // Jede neue Sortierung beginnt oben: eigener Zähler, ein gleicher Schlüssel stellte sonst die alte Scrollstelle wieder her
    val sortSignature="${state.settings.sort.name}:${state.settings.newestFirst}:${state.settings.groupByDay}"
    var sortEpoch by rememberSaveable {mutableIntStateOf(0)}
    var seenSort by rememberSaveable {mutableStateOf<String?>(null)}
    if(state.settingsReady && seenSort!=sortSignature) {if(seenSort!=null) sortEpoch++;seenSort=sortSignature}
    val mediaScrollStates=rememberSaveableStateHolder()
    fun collectionKey(targetPage:Int=page,targetFilter:MediaFilter=filter,targetAlbum:String?=album,targetVirtualAlbum:String?=virtualAlbumId,targetImports:Boolean=importsOpen,targetArchive:Boolean=archivedOpen,targetCreative:String?=creativeTitle.takeIf {creativeIds!=null}) =
        listOf("media",targetPage.toString(),targetFilter.name,targetAlbum,targetVirtualAlbum,targetImports.toString(),targetArchive.toString(),targetCreative,state.settings.sort.name,state.settings.newestFirst.toString(),state.settings.groupByDay.toString()).joinToString("|") {value->value?.let {"${it.length}:$it"} ?: "-"}

    LaunchedEffect(virtualAlbumId, state.albumsLoading, state.albumsError, virtualAlbum?.id) {
        if (virtualAlbumId != null && !state.albumsLoading && state.albumsError == null && virtualAlbum == null) virtualAlbumId = null
    }
    // Ordner leer geräumt: zurück zu den Alben, statt den internen Pfadschlüssel über einer leeren Seite zu zeigen
    LaunchedEffect(album, state.loading, state.error, state.media) {
        val key = album ?: return@LaunchedEffect
        if (!state.loading && state.error == null && state.media.none { it.folder == key }) album = null
    }
    var permissionsVersion by remember { mutableIntStateOf(0) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionsVersion++
        vm.refresh()
    }
    var replaceProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    val replacementLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = replaceProjectId
        replaceProjectId = null
        if (uri != null && id != null) vm.prepareSourceReplacement(id, uri)
    }
    var backupReplace by remember { mutableStateOf(vm.backupReplace) }
    backupReplace.let { SideEffect { vm.backupReplace = it } }
    fun saveBackupFile(archive: Boolean, uri: Uri) = uiScope.launch {
        val existing = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { de.luma.gallery.data.BackupController.existingBytes(context, uri) }
        if (existing > 0) backupReplace = archive to uri else if (archive) vm.saveMediaArchive(uri) else vm.saveBackup(uri)
    }
    val archiveWriter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> if (uri != null) saveBackupFile(true, uri) }
    // Ohne diese Freigabe liefert Android die Fotos ohne Standort, das Archiv wäre still unvollständig
    val archiveLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { archiveWriter.launch("Gimbo-Galerie.zip") }
    fun saveArchive() { if (!state.loading && !de.luma.gallery.data.MediaArchive.fits(state.media)) uiScope.launch { snackbar.showSnackbar(strings.getString(R.string.backup_too_large)) }
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED)
        archiveLocation.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) else archiveWriter.launch("Gimbo-Galerie.zip") }
    val archiveReader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.readMediaArchive(uri) }
    val archiveTarget = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.restoreMediaArchive(uri) }
    val backupWriter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) saveBackupFile(false, uri) }
    val backupReader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.readBackup(uri) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.import(uris)
    }
    val transferTarget = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) transferTargetUri = uri.toString() else transferIds = emptyList()
    }
    LaunchedEffect(transferTargetUri, state.loading) {
        val target = transferTargetUri ?: return@LaunchedEffect
        if (state.loading) return@LaunchedEffect
        transferTargetUri = null
        val ids = transferIds.toHashSet(); transferIds = emptyList()
        val items = state.media.filter { it.id in ids }
        if (items.size == ids.size && items.isNotEmpty()) vm.startSelectionTransfer(items, Uri.parse(target), transferMove)
        // Eigener Scope: das Leeren des Schlüssels startet diesen Effekt neu und würde die Meldung sofort abbrechen
        else uiScope.launch { snackbar.showSnackbar(strings.getString(R.string.transfer_sources_missing)) }
    }
    val transferLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted || !transferMove) transferTarget.launch(null)
        else { transferIds = emptyList(); uiScope.launch { snackbar.showSnackbar(strings.getString(R.string.move_location_required)) } }
    }
    fun transferSelection(items: List<GalleryMedia>, move: Boolean) {
        transferIds = items.map { it.id }; transferMove = move
        if (items.any { it.uri.authority == "media" } && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED)
            transferLocation.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
        else transferTarget.launch(null)
    }
    fun afterMediaAction(success:Boolean,restore:Boolean=false,partial:Boolean=false) {
        val origin=runningOrigin;runningOrigin=ActionOrigin.PLAIN
        val ids=runningIds.toSet();runningIds=emptyList()
        val bytes=runningBytes;runningBytes=0L
        if(success && !restore) {
            selection=selection-ids
            if(openedId!=null && openedId in ids) {openedId=null;editing=false;vm.closeEditor()}
            if(origin==ActionOrigin.DUPLICATES && ids.isEmpty()) vm.resetDuplicateResults()
            else if(origin==ActionOrigin.DUPLICATES || vm.state.value.duplicateReport!=null) vm.removeDuplicateMembers(ids)
            duplicateSelection=duplicateSelection-ids;duplicatePreviewIds=duplicatePreviewIds?.minus(ids)
        }
        // Teilweise gelöscht: nur das Gelöschte zählen, der Entwurf bleibt ohne die gelöschten Dateien zum Fortsetzen
        if(success && origin==ActionOrigin.REVIEW) {
            if(partial) {reviewDraft.read()?.let {reviewDraft.save(it.without(ids))};savedReview=reviewDraft.read()}
            else {reviewDraft.read()?.let {applyReviewMarks(vm,it)};reviewDraft.clear();savedReview=null}
            vm.recordReview(bytes,ids.size)
        }
        if(success && restore && origin==ActionOrigin.UNDO_REVIEW) vm.recordReview(-bytes,-ids.size)
        if(origin==ActionOrigin.FOLDER) vm.finishFolderDelete(success && !partial)
        // Im Android-Dialog abgelehnt (Android 10 fragt je Datei, auch mittendrin): fragen wie bei den anderen Abbrüchen, statt still eine Kopie daraus zu machen
        if(origin==ActionOrigin.MOVE) {if(success && !partial) vm.finishMove(ids) else moveKeep=true}
    }
    // Was wirklich passiert ist, mit Anzahl und Größe; aus dem Papierkorb-Schritt heraus mit „Rückgängig“
    fun reportMediaAction(action: MediaAction, done: List<GalleryMedia>, origin: ActionOrigin, partial: Boolean) {
        if (done.isEmpty()) return
        val message = if (origin == ActionOrigin.MOVE && !partial) strings.getString(R.string.move_originals_removed) else mediaActionMessage(context, strings, action, done.size, done.sumOf { it.size.coerceAtLeast(0) }, partial)
        uiScope.launch {
            if (action == MediaAction.TRASH) {
                if (snackbar.showLatest(message, strings.getString(R.string.undo)) == SnackbarResult.ActionPerformed) undoTrash = done to (origin == ActionOrigin.REVIEW)
            } else snackbar.showLatest(message)
        }
        if (action != MediaAction.RESTORE && PermissionSetup.manageOffer(context)) { PermissionSetup.manageOffered(context); manageOffer = true }
    }
    fun finishMediaAction(pending: PendingMediaAction?, confirmed: Boolean) {
        val origin = runningOrigin
        val done = vm.lastActionItems
        val partial = pending != null && done.isNotEmpty() && done.size < pending.items.size
        // Auch ohne Abbruch weniger: vor einem Folgeschritt anderswo zurückgeholt
        if (partial || pending != null && done.isNotEmpty() && done.size < runningIds.size) { runningIds = done.map { it.id }; runningBytes = done.sumOf { it.size.coerceAtLeast(0) } }
        val ok = partial || mediaActionSucceeded(confirmed, vm.lastMediaActionSucceeded, pending != null, runningIds.isNotEmpty())
        afterMediaAction(ok, pending?.action == MediaAction.RESTORE, partial)
        if (ok && pending != null) reportMediaAction(pending.action, done, origin, partial)
        else if (mediaActionCutShort(confirmed, pending != null, runningCount, if (origin == ActionOrigin.FOLDER) runningOthers else 0)) uiScope.launch { snackbar.showSnackbar(strings.getString(R.string.action_interrupted_partly)) }
        runningCount = 0; runningOthers = 0
    }
    lateinit var continueMediaAction: (android.content.IntentSender) -> Unit
    fun nextMediaStep(confirmed: Boolean) {
        val pending = vm.state.value.pendingMediaAction
        val next = vm.confirmMediaAction(confirmed)
        if (next != null) continueMediaAction(next)
        else finishMediaAction(pending, confirmed)
    }
    val trashLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val confirmed = result.resultCode == Activity.RESULT_OK
        if (!vm.recheckRest(confirmed)) nextMediaStep(confirmed)
    }
    val stepChecked by vm.stepChecked.collectAsStateWithLifecycle()
    LaunchedEffect(stepChecked) { if (stepChecked > vm.handledStep) { vm.handledStep = stepChecked; nextMediaStep(vm.stepAllowed) } }
    continueMediaAction = { sender -> try { trashLauncher.launch(IntentSenderRequest.Builder(sender).build()) } catch (_: Exception) {
        val pending = vm.state.value.pendingMediaAction
        vm.completeMediaAction(success = false, launchFailed = true); finishMediaAction(pending, false) } }
    val legacyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result -> vm.continueLegacyDelete(result.resultCode==Activity.RESULT_OK) }
    val legacySender by vm.legacySender.collectAsStateWithLifecycle()
    LaunchedEffect(legacySender) {
        legacySender?.let { sender -> vm.legacySender.value=null
            try {legacyLauncher.launch(IntentSenderRequest.Builder(sender).build())} catch(_:Exception) {vm.legacyLaunchFailed()}
        }
    }
    val legacyEvent by vm.legacyEvent.collectAsStateWithLifecycle()
    LaunchedEffect(legacyEvent) { if(legacyEvent>vm.handledLegacyEvent) {vm.handledLegacyEvent=legacyEvent
        // Abbruch mittendrin: die schon gelöschten Originale gelten als erledigt, sonst verlören ihre Kopien Alben, Favorit und Archiv
        val done=vm.legacyDeleted;val origin=runningOrigin
        if(!vm.lastMediaActionSucceeded && done.isNotEmpty()) {runningIds=runningIds.filter {it in done};runningBytes=done.values.sum();afterMediaAction(true,partial=true)}
        else afterMediaAction(vm.lastMediaActionSucceeded)
        reportMediaAction(MediaAction.DELETE,done.map {(id,size)->GalleryMedia(id,android.net.Uri.parse(id),"","",0,false,0,size)},origin,!vm.lastMediaActionSucceeded)} }
    val requestAccess: () -> Unit = { permissionLauncher.launch(PermissionSetup.mediaPermissions().toTypedArray()) }
    val hasFullAccess = remember(permissionsVersion) { PermissionSetup.media(context) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) { permissionsVersion++; vm.refreshIfChanged(PermissionSetup.media(context)) }
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_STOP) vm.libraryVisible(event == Lifecycle.Event.ON_START)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.interruptedNotice.collect { notice -> if (notice != null) { vm.interruptedNotice.value = null; snackbar.showSnackbar(notice) } } }
    LaunchedEffect(transfer.event) { if (transfer.event > vm.handledTransferEvent) { vm.handledTransferEvent=transfer.event; vm.refresh(); transfer.message?.let { snackbar.showSnackbar(it) } } }
    val external by vm.external.collectAsStateWithLifecycle()
    // Einmal beim ersten normalen Start alle Berechtigungen abfragen, nicht bei „Öffnen mit“, Teilen oder Fotoauswahl
    // (die Anfrage einer anderen App kommt erst nach dem ersten Bild an, die Startart steht aber schon fest)
    var permissionSetup by rememberSaveable { mutableStateOf(PermissionSetup.showOnStart(PermissionSetup.done(context), external != null, activity?.intent?.action)) }
    if (permissionSetup) PermissionSetupDialog(onChanged = { permissionsVersion++; vm.refresh() }, onClose = { permissionSetup = false })
    val picking = external?.takeIf { it.kind == de.luma.gallery.ExternalKind.PICK }
    // Was nicht mehr im Raster steht (Suchbegriff, aufgehobener Favorit, gelöscht, aus dem Album genommen, archiviert in einer anderen Ansicht),
    // fällt aus der Auswahl: sonst träfen Löschen, Teilen oder Archivieren Unsichtbares
    LaunchedEffect(visibleMedia) {
        if (!duplicatesOpen && selection.isNotEmpty()) {
            val shown = visibleMedia.mapTo(HashSet()) { it.id }
            val kept = selection.filterTo(HashSet()) { it in shown }
            if (kept.size != selection.size) selection = kept
        }
    }
    // Neue Bibliothek: zwischengespeicherte Ableitungen der alten freigeben, sonst lägen zwei Bibliotheken im Speicher
    val memos = androidx.lifecycle.viewmodel.compose.viewModel<Memos>()
    if (memos.library !== state.media) { memos.slots.clear(); memos.library = state.media }
    LaunchedEffect(external) {
        val request = external ?: return@LaunchedEffect
        if (request === vm.handledExternal) return@LaunchedEffect
        vm.handledExternal = request
        val item = request.item
        // Ein offener Editor gehört zum bisherigen Bild: erst schließen, sonst liefe er mit dem neuen Bild und den alten Bearbeitungen weiter
        // Auch den Tresor schließen (er ist nach dem Verlassen ohnehin gesperrt): sonst läge das Foto unsichtbar dahinter
        if (item != null) { if (state.editor != null) { editing = false; vm.closeEditor() }
            if (vaultOpen) { vaultOpen = false; discardInbox(); vaultSources = emptyList() }
            openedId = item.id; if (request.kind == de.luma.gallery.ExternalKind.EDIT) { vm.beginEditor(item); editing = true } }
        else { filter = pickFilter(request.mime); page = if (filter == MediaFilter.VIDEOS) 1 else 0; album = null; virtualAlbumId = null; selection = emptySet() }
    }
    // Von außen geöffnet: Zurück aus Ansicht oder Editor führt in die aufrufende App
    // Kam die Anfrage in die schon laufende Galerie (Widget, Benachrichtigung), führt Zurück in die Galerie, statt die App zu beenden
    LaunchedEffect(openedId) { external?.takeIf { openedId == null && it.item != null && vm.external.value === it }?.let { vm.external.value = null; if (!it.inApp) activity?.finish() } }
    // Für eine andere App geöffnet (Auswahl, „Öffnen mit“): keine eigenen Rückfragen zu Papierkorb oder Verschieben in deren Ablauf
    val foreign = external?.inApp == false
    // Fragt die andere App nur nach Fotos oder nur nach Videos, darf über die Reiter nichts anderes zurückgehen
    fun pickAccepts(item: GalleryMedia) = picking == null || pickableFor(picking.mime, item)
    // Beim Ziehen kommt die Abweisung je Schritt: nur eine Meldung zeigen, nicht eine Warteschlange
    fun refusePick() { val text = strings.getString(R.string.pick_wrong_type); if (snackbar.currentSnackbarData?.visuals?.message != text) uiScope.launch { snackbar.showSnackbar(text) } }
    fun deliver(chosen: List<GalleryMedia>) {
        val target = activity ?: return
        val items = chosen.filter { pickAccepts(it) }
        if (items.isEmpty()) return
        val result = pickResult(context, items)
        if (result == null) { uiScope.launch { snackbar.showSnackbar(strings.getString(R.string.invalid_media_limit, PICK_LIMIT)) }; return }
        target.setResult(Activity.RESULT_OK, result); target.finish()
    }
    // Tabelle je Bibliothek: geöffnetes Medium und Auswahl ohne Suche durch die ganze Liste
    val mediaIndex=remember(state.media) {HashMap<String,IndexedValue<GalleryMedia>>(state.media.size*2).also {map->state.media.forEachIndexed {i,item->map[item.id]=IndexedValue(i,item)}}}
    val opened = state.editor?.source?.takeIf { it.id == openedId } ?: openedId?.let { mediaIndex[it]?.value } ?: external?.item?.takeIf { it.id == openedId }
    LaunchedEffect(openedId == null) { if (openedId == null) vm.viewerIds = null }
    LaunchedEffect(opened == null, state.loading) { if (openedId != null && opened == null && !state.loading) { openedId = null; editing = false } }
    LaunchedEffect(state.editor?.token) {
        state.editor?.let { openedId = it.source.id; editing = true; settingsOpen = false }
    }
    val leaveEditor: () -> Unit = {
        if (state.editor?.projectId != null) { openedId = null; projectsOpen = true }
        editing = false
        vm.closeEditor()
    }
    var mediaRequest by remember { mutableStateOf(vm.mediaRequest) }
    // Rückgängig verdrängt keine offene Anfrage
    LaunchedEffect(undoTrash) { undoTrash?.let {
        if (mediaRequest == null && vm.state.value.pendingMediaAction == null) mediaRequest = MediaRequest(PendingMediaAction(MediaAction.RESTORE, it.first), if (it.second) ActionOrigin.UNDO_REVIEW else ActionOrigin.PLAIN)
        else snackbar.showSnackbar(strings.getString(R.string.system_confirmation_busy))
        undoTrash = null } }
    mediaRequest.let {SideEffect {vm.mediaRequest=it}}
    fun removalAction()=if(state.settings.trashDays==0 || Build.VERSION.SDK_INT<30) MediaAction.DELETE else MediaAction.TRASH
    fun requestMediaAction(action:PendingMediaAction,origin:ActionOrigin=ActionOrigin.PLAIN,vault:List<de.luma.gallery.data.VaultItem> = emptyList(),asked:Boolean=false,trashed:Boolean=false) {mediaRequest=MediaRequest(action,origin,vault,asked,trashed)}
    val vaultLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        val originals = vaultLocationPending; vaultLocationPending = null
        if (!originals.isNullOrEmpty()) mediaRequest = MediaRequest(PendingMediaAction(MediaAction.DELETE, originals.map { it.media }.distinctBy { it.uri }), ActionOrigin.VAULT, originals)
    }
    val moveBlocked=moveKeep || moveChecking || moveFinishing || runningOrigin==ActionOrigin.MOVE
    LaunchedEffect(transfer.moveSources, state.pendingMediaAction==null, mediaRequest==null, state.exporting, moveBlocked, foreign) {
        if(transfer.moveSources.isNotEmpty() && !moveBlocked && !foreign && vm.state.value.pendingMediaAction==null && mediaRequest==null && !vm.state.value.exporting)
            requestMediaAction(PendingMediaAction(MediaAction.DELETE,transfer.moveSources),ActionOrigin.MOVE)
    }
    LaunchedEffect(trashOpen) { if (trashOpen) vm.refreshTrash() }
    // Beim nächsten Öffnen beginnt der Papierkorb wieder oben
    LaunchedEffect(trashOpen) { if (!trashOpen) { trashItem = null; scrollStates.removeState("trash") } }
    fun navigate(index:Int) {
        if(index!=page || album!=null || virtualAlbumId!=null || importsOpen || archivedOpen || creativeIds!=null || filter==MediaFilter.FAVORITES || filter==MediaFilter.SCREENSHOTS) {
            val targetFilter=when(index) {0->MediaFilter.PHOTOS;1->MediaFilter.VIDEOS;else->MediaFilter.ALL}
            mediaScrollStates.removeState(collectionKey(index,targetFilter,null,null,false,false,null))
            if(index==3) scrollStates.removeState("albums")
        }
        page=index;creativeIds=null;archivedOpen=false;importsOpen=false;headerOffset=0f;album=null;virtualAlbumId=null;selection=emptySet()
        filter=when(index) {0->MediaFilter.PHOTOS;1->MediaFilter.VIDEOS;else->MediaFilter.ALL}
    }
    // Tipp in der unteren oder seitlichen Leiste: verlässt auch die Einstellungen
    val tick=rememberTick()
    fun switchTo(index:Int) {if(settingsOpen || page!=index) tick();settingsOpen=false;navigate(index)}
    // Sehr große Sammlungen werden nicht gespeichert: nach einem Prozessende zurück zur Übersicht statt auf eine Seite ohne Titel. Reihenfolge der beiden Effekte zählt
    LaunchedEffect(Unit) {if(creativeShown && creativeIds==null) {navigate(backPage);creativeOpen=true}}
    LaunchedEffect(creativeIds!=null) {creativeShown=creativeIds!=null}
    val launchRequest by vm.launchRequest.collectAsStateWithLifecycle()
    LaunchedEffect(launchRequest) {
        val request = launchRequest ?: return@LaunchedEffect
        vm.launchRequest.value = null
        // Schnelleinstellung „Aussortieren“: Unterseiten schließen; Editor, Collage, Tresor und ein laufendes Aussortieren bleiben offen
        // Pausiertes Aussortieren: Fortschritt wie beim Pausieren übernehmen, sonst zeigt „Fortsetzen“ den alten Stand
        fun pauseReview() { if (reviewIds != null) { reviewIds = null; savedReview = reviewDraft.read() } }
        if (request == de.luma.gallery.Notices.OPEN_SETTINGS) {
            pauseReview()
            if (!editing) { vm.dropExternalItem(); openedId = null; if (projectsOpen) { projectsOpen = false; vm.closeEditor() } }
            duplicatesOpen = false; duplicatePreviewIds = null; creativeOpen = false; trashOpen = false
            filesOpen = false; managedFolder = null; managedFolderAction = null
            if (!editing) settingsOpen = true
            return@LaunchedEffect
        }
        if (request == de.luma.gallery.OPEN_REVIEW) {
            if (!editing) { vm.dropExternalItem(); openedId = null; if (projectsOpen) { projectsOpen = false; vm.closeEditor() } }
            duplicatesOpen = false; duplicatePreviewIds = null; creativeOpen = false; settingsOpen = false; trashOpen = false
            filesOpen = false; managedFolder = null; managedFolderAction = null
            navigate(5)
            return@LaunchedEffect
        }
        pauseReview()
        // Erinnerung „Papierkorb prüfen“: direkt dorthin
        if (request == de.luma.gallery.OPEN_TRASH) {
            if (!editing) { vm.dropExternalItem(); openedId = null; if (projectsOpen) { projectsOpen = false; vm.closeEditor() } }
            duplicatesOpen = false; duplicatePreviewIds = null; creativeOpen = false; settingsOpen = false
            filesOpen = false; managedFolder = null; managedFolderAction = null
            if (!editing) { trashItem = null; trashOpen = true }
            if (editing || vaultOpen || collageIds != null) uiScope.launch { snackbar.showSnackbar(strings.getString(if (editing) R.string.trash_reminder_later else R.string.trash_reminder_waiting)) }
            return@LaunchedEffect
        }
        if (!editing) { vm.dropExternalItem(); openedId = null }
        if (request == "MOODS") { duplicatesOpen = false; duplicatePreviewIds = null; creativeOpen = true } else duplicatesOpen = true
        if (editing || vaultOpen || collageIds != null) uiScope.launch { snackbar.showSnackbar(strings.getString(R.string.analysis_results_waiting)) }
    }
    LaunchedEffect(Unit) { vm.refreshTrash() }
    BackHandler(enabled = vaultOpen || duplicatesOpen || creativeOpen || collageIds!=null || reviewIds!=null || creativeIds!=null || (filter==MediaFilter.SCREENSHOTS || filter==MediaFilter.FAVORITES) || importsOpen || archivedOpen || filesOpen || settingsOpen || projectsOpen || trashOpen || opened != null || (album != null || virtualAlbumId != null) || selection.isNotEmpty() || page>1) {
        when {
            vaultOpen->{vaultOpen=false;discardInbox();vaultSources=emptyList();de.luma.gallery.data.VaultController.lock(context)}
            editing -> leaveEditor()
            opened != null -> { openedId = null; vm.closeEditor() }
            reviewIds!=null -> reviewIds=null
            collageIds!=null -> collageIds=null
            duplicatesOpen -> {duplicatesOpen=false;duplicatePreviewIds=null}
            creativeOpen -> creativeOpen=false
            filesOpen -> {filesOpen = false;managedFolder=null;managedFolderAction=null}
            trashOpen -> if (trashItem != null) trashItem = null else trashOpen = false
            projectsOpen -> { projectsOpen = false; vm.closeEditor() }
            settingsOpen -> { settingsOpen = false; if (trashAfterSettings) trashOpen = true }
            selection.isNotEmpty() -> selection = emptySet()
            archivedOpen -> navigate(backPage)
            creativeIds!=null -> {navigate(backPage);creativeOpen=true}
            (filter==MediaFilter.SCREENSHOTS || filter==MediaFilter.FAVORITES) -> navigate(backPage)
            album!=null || virtualAlbumId!=null || importsOpen -> { album = null; virtualAlbumId = null;importsOpen=false }
            // Von einem anderen Reiter erst zu den Fotos, von dort beendet Zurück die App
            else -> navigate(0)
        }
    }
    var reviewReplace by rememberIdList(retainedOnly<ReviewSession?>()) {null}
    fun beginReview(fresh:ReviewSession,replace:Boolean) {
        if(fresh.ids.isEmpty()) uiScope.launch {snackbar.showSnackbar(strings.getString(R.string.review_no_files))}
        else if(!replace && reviewDraft.read()?.decisions?.isNotEmpty()==true) reviewReplace=fresh
        else {reviewDraft.save(fresh);savedReview=reviewDraft.read();reviewIds=fresh.ids;selection=emptySet()}
    }
    fun startReview(items:List<GalleryMedia>,replace:Boolean=false)=beginReview(ReviewSession(items.asSequence().filter(::canManageMedia).take(MEDIA_ACTION_LIMIT).map {it.id}.toList()),replace)
    fun startSeriesReview(series:List<List<GalleryMedia>>)=beginReview(seriesSession(series.map {card->card.filter(::canManageMedia).map {it.id}}),false)
    fun resumeReview() {reviewDraft.read()?.let {draft->savedReview=draft;reviewIds=draft.ids;selection=emptySet()}}
    fun openReview() {if(reviewDraft.read()!=null) resumeReview() else startReview(extrasLibrary)}
    val selectionSummary: @Composable () -> Unit = {
        val all=remember(visibleMedia,selection) {visibleMedia.isNotEmpty() && visibleMedia.all {it.id in selection}}
        SelectionSummary(selection.size, {selection=emptySet()}, {
            selection=if(all) emptySet() else selection+visibleMedia.map {it.id}
        }, all = all)
    }
    // Reihenfolge wie in der Bibliothek
    val chosenMedia=remember(mediaIndex,selection) {selection.mapNotNull {mediaIndex[it]}.sortedBy {it.index}.map {it.value}}
    val selectionActions: @Composable () -> Unit = {
        if(selection.isNotEmpty()) {
            val chosen = chosenMedia
            // Bei großen Auswahlen nicht bei jedem Neuzeichnen über alle Medien laufen
            val manageable = remember(chosen) {chosen.all(::canManageMedia)}
            val allFavorite = remember(selection,state.favorites) {selection.all {it in state.favorites}}
            val references = remember(selection,state.importedReferences) {selection.intersect(state.importedReferences)}
            val transferAllowed = !transfer.running && !transfer.interrupted && transfer.moveSources.isEmpty() && chosen.size in 1..5000
            if(chosen.size>MEDIA_ACTION_LIMIT) Text(strings.getString(R.string.selection_limits),Modifier.padding(horizontal=16.dp),style=MaterialTheme.typography.bodySmall)
            LazyRow(modifier=Modifier.semantics {contentDescription=strings.getString(R.string.selection_actions)},contentPadding=PaddingValues(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                item { ActionButton(LumaIcons.DeleteOutline, strings.getString(R.string.delete), {
                    requestMediaAction(PendingMediaAction(removalAction(),chosen))
                },chosen.size<=MEDIA_ACTION_LIMIT && manageable && state.pendingMediaAction==null,destructive=true) }
                item { ActionButton(LumaIcons.Tune, strings.getString(R.string.edit), {
                    if(chosen.size==1) { vm.beginEditor(chosen.first()); openedId=chosen.first().id; editing=true; selection=emptySet() }
                    else batchIds=chosen.map {it.id}
                }, !state.exporting && (chosen.size==1 || chosen.size<=100 && chosen.all { !it.isVideo })) }
                item { ActionButton(if(allFavorite) LumaIcons.Favorite else LumaIcons.FavoriteBorder,strings.getString(R.string.favorite),{vm.favoriteAll(selection)},selected=allFavorite) }
                item { ActionButton(LumaIcons.Share,strings.getString(R.string.share),{share(context,chosen)},chosen.size<=MEDIA_ACTION_LIMIT) }
                item {ActionButton(LumaIcons.Review,strings.getString(R.string.review_title),{startReview(chosen)},chosen.any(::canManageMedia))}
                item { ActionButton(LumaIcons.Move,strings.getString(R.string.move),{transferSelection(chosen,true)},transferAllowed && chosen.size<=MEDIA_ACTION_LIMIT && manageable) }
                item { ActionButton(LumaIcons.Copy,strings.getString(R.string.copy),{transferSelection(chosen,false)},transferAllowed) }
                item { ActionButton(LumaIcons.FolderOpen,strings.getString(R.string.album),{albumPickerIds=selection.toSet()},!state.savingAlbum) }
                item { ActionButton(LumaIcons.Archive,strings.getString(if(archivedOpen) R.string.unarchive else R.string.library_archive),{
                    archiveWithUndo(selection,!archivedOpen);selection=emptySet()
                }) }
                item {ActionButton(LumaIcons.CalendarMonth,strings.getString(R.string.capture_date_short),{dateIds=chosen.map {it.id}},
                    chosen.size<=MEDIA_ACTION_LIMIT && !state.exporting && dateTask==null && chosen.any(de.luma.gallery.data.CaptureDates::supported))}
                item {ActionButton(LumaIcons.Lock,strings.getString(R.string.vault_secure),{vaultSources=chosen;vaultOpen=true;selection=emptySet()},chosen.size in 1..5000)}
                item {ActionButton(LumaIcons.Collage,strings.getString(R.string.collage_create),{startCollage(chosen,0xFFF8F7FA)},chosen.size in 2..9 && chosen.all {!it.isVideo} && !state.exporting)}
                if(references.isNotEmpty()) item {ActionButton(LumaIcons.Close,strings.getString(R.string.remove_import_references),{importsToRemove=references},!state.removingImports)}
                if(virtualAlbumId!=null) item { ActionButton(LumaIcons.Close,strings.getString(R.string.remove_from_album),{removeAlbumIds=selection}) }
            }

        }
    }
    // Schriftgröße gilt als Systemfaktor der Activity, damit auch Dialoge und Menüs (eigene Fenster) mitwachsen
    val textActivity = androidx.activity.compose.LocalActivity.current
    LaunchedEffect(state.settingsReady, state.settings.textSize) {
        if (state.settingsReady && textActivity != null && de.luma.gallery.TextScale.store(textActivity, state.settings.textSize.scale)) textActivity.recreate()
    }
    LumaTheme(state.settings) {
        importsToRemove?.let {ids->CompactDialog(strings.getString(R.string.remove_import_references),{importsToRemove=null},actions={
            TextButton(onClick={importsToRemove=null}) {Text(strings.getString(R.string.cancel))}
            TextButton(onClick={importsToRemove=null;openedId=null;selection=emptySet();importsOpen=false;vm.forgetImportedReferences(ids)},enabled=!state.removingImports) {Text(strings.getString(R.string.remove_import_references))}
        }) {Text(strings.getString(R.string.remove_import_references_hint));Text(strings.getQuantityString(R.plurals.media_count,ids.size,ids.size))}}
        if(sorting) {val choice by vm.sortChoice.collectAsStateWithLifecycle();MediaSortDialog(choice ?: state.settings,{sorting=false},vm::sortMedia)}
        backupReplace?.let {(archive,uri)->CompactDialog(strings.getString(R.string.backup_replace_title),{backupReplace=null},actions={
            TextButton(onClick={backupReplace=null}) {Text(strings.getString(R.string.cancel))}
            Button(onClick={backupReplace=null;if(archive) vm.saveMediaArchive(uri) else vm.saveBackup(uri)}) {Text(strings.getString(R.string.backup_replace))}
        }) {Text(strings.getString(R.string.backup_replaces_existing))}}
        reviewReplace?.let {fresh->CompactDialog(strings.getString(R.string.review_replace_title),{reviewReplace=null},actions={
            TextButton(onClick={reviewReplace=null;resumeReview()}) {Text(strings.getString(R.string.review_resume))}
            Button(onClick={reviewReplace=null;beginReview(fresh.retain(state.media.filter(::canManageMedia).mapTo(HashSet()) {it.id}),replace=true)}) {Text(strings.getString(R.string.review_replace))}
        }) {Text(strings.getString(R.string.review_replace_hint))}}
        dateIds?.mapNotNull { mediaIndex[it]?.value }?.takeIf { it.isNotEmpty() }?.let { items -> CaptureDateDialog(items, state.settings.newestFirst, { dateIds = null }) { vm.setCaptureDates(it); selection = emptySet() } }
        batchIds?.mapNotNull { mediaIndex[it]?.value }?.takeIf { it.isNotEmpty() }?.let { items -> BatchPhotoDialog(items, state.projects, state.exportOptions, { batchIds = null },
            { recipe, options -> vm.exportPhotos(items, recipe, options); batchIds = null; selection = emptySet() }) }

        state.archiveReview?.let { review ->
            // Nur „Abbrechen“ verwirft die geprüfte Kopie (oft Stunden Einlesen), nicht ein Tippen daneben
            AlertDialog(onDismissRequest = {}, title = { Text(strings.getString(R.string.archive_title)) },
                text = { Text(strings.getString(R.string.archive_review, review.media.size, review.backup.projects.size, review.backup.albums.size)) },
                confirmButton = { TextButton(onClick = { archiveTarget.launch(null) }, enabled = !state.backupBusy) { Text(strings.getString(R.string.archive_destination)) } },
                dismissButton = { TextButton(onClick = vm::dismissBackup, enabled = !state.backupBusy) { Text(strings.getString(R.string.cancel)) } })
        }
        state.backupReview?.let { review ->
            AlertDialog(onDismissRequest = vm::dismissBackup, title = { Text(strings.getString(R.string.backup_title)) },
                text = { Text(strings.getString(R.string.backup_review, review.projects.size, review.albums.size)) },
                confirmButton = { TextButton(onClick = vm::restoreBackup, enabled = !state.backupBusy) { Text(strings.getString(R.string.restore_backup)) } },
                dismissButton = { TextButton(onClick = vm::dismissBackup, enabled = !state.backupBusy) { Text(strings.getString(R.string.cancel)) } })
        }

        state.sourceReplacement?.let { SourceReplacementDialog(it, state.replacingSource, vm::cancelSourceReplacement, vm::confirmSourceReplacement) }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { CompositionLocalProvider(LocalSnackbarClearance provides snackbarClearance) {
            // Ab 600 dp (Tablet, aufgeklapptes Falt-Handy) Seitenleiste statt unterer Leiste
            val wide=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp>=600
            // Diese Ansichten füllen den ganzen Bildschirm in Schwarz und halten selbst Abstand zu Kamera und Systemleisten
            val fullScreen=opened!=null || trashOpen && trashItem!=null && !vaultOpen && !duplicatesOpen && !creativeOpen && collageIds==null && reviewIds==null
            val navShown=!vaultOpen && !duplicatesOpen && !creativeOpen && collageIds==null && reviewIds==null && !projectsOpen && !trashOpen && !filesOpen && opened == null
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    // Über Systemleiste, Tastatur und den unteren Leisten der offenen Seite; der Scaffold hebt nur um die eigene untere Leiste an
                    val lift = maxOf(WindowInsets.navigationBars.union(WindowInsets.ime).getBottom(LocalDensity.current), snackbarClearance.lift) - bottomBarHeight
                    Column(Modifier.padding(bottom = with(LocalDensity.current) { lift.coerceAtLeast(0).toDp() }), horizontalAlignment = Alignment.CenterHorizontally) {
                        // Erst nach dem Löschen anbieten, wenn klar ist, wovon die Rede ist; mit erteilter Freigabe verschwindet die Karte
                        if (manageOffer && remember(permissionsVersion) { !PermissionSetup.manageMedia(context) } && mediaRequest == null) ManageMediaOffer({
                            manageOffer = false
                            if (Build.VERSION.SDK_INT >= 31) runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_MANAGE_MEDIA, android.net.Uri.fromParts("package", context.packageName, null))) }
                        }, { manageOffer = false })
                        SnackbarHost(snackbar)
                    }
                },
                bottomBar = {
                    // Ohne untere Navigation übernimmt die Leiste selbst den Abstand zu den Systemtasten
                    Column((if(wide && !fullScreen) Modifier.navigationBarsPadding() else Modifier).onSizeChanged { bottomBarHeight = it.height }) {
                    if(!filesOpen && !vaultOpen && !duplicatesOpen && !creativeOpen && !fullScreen && reviewIds==null && collageIds==null) GalleryTasks(state,transfer,vm,
                        onFiles={trashOpen=false;filesOpen=true},onDuplicates={duplicatesOpen=true},onMoods={creativeOpen=true},onVault={vaultSources=emptyList();vaultOpen=true},onCloud={trashOpen=false;if(projectsOpen) {projectsOpen=false;vm.closeEditor()};settingsOpen=true})
                    if (navShown) Column {
                        if(settingsOpen) Unit else if(picking!=null) Surface(Modifier.fillMaxWidth().padding(horizontal=12.dp),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.primaryContainer) {
                            // Schmaler Bildschirm oder große Schrift: Text über den Knöpfen, daneben blieben ihm nur wenige Buchstaben je Zeile
                            val stacked=LocalDensity.current.fontScale>1.3f || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<360
                            val hint:@Composable (Modifier)->Unit={modifier->Text(strings.getString(if(picking.multiple) R.string.pick_hint_multiple else R.string.pick_hint),modifier,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onPrimaryContainer)}
                            val buttons:@Composable RowScope.()->Unit={
                                TextButton(onClick={activity?.setResult(Activity.RESULT_CANCELED);activity?.finish()}) {Text(strings.getString(R.string.cancel))}
                                if(picking.multiple) Button(onClick={deliver(chosenMedia.filterNot {it.isDemo})},enabled=chosenMedia.any {!it.isDemo} && chosenMedia.size<=PICK_LIMIT) {Text(strings.getString(R.string.pick_done,chosenMedia.size))}
                            }
                            if(stacked) Column(Modifier.padding(start=20.dp,end=8.dp,top=10.dp,bottom=4.dp)) {
                                hint(Modifier.fillMaxWidth().padding(end=12.dp))
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically,content=buttons)
                            } else Row(Modifier.padding(start=20.dp,end=8.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {hint(Modifier.weight(1f));buttons()}
                        } else {
                        if(selection.isNotEmpty()) selectionSummary()
                        selectionActions()
                        }
                        if(!wide) GalleryNavigation(if(settingsOpen || filter==MediaFilter.FAVORITES) -1 else page,state.settings.navLabels,::switchTo)
                    }
                    }
                },
            ) { padding ->
                val screenKey=when {
                    vaultOpen || opened!=null -> null
                    // Ein Widget kann ein Bild darüber öffnen: die Collage behält dabei ihren Stand
                    collageIds!=null->"collage"
                    reviewIds!=null || filesOpen->null
                    duplicatesOpen->"duplicates"
                    creativeOpen->"creative"
                    trashOpen->if(trashItem==null) "trash" else null
                    settingsOpen->"settings"
                    projectsOpen->"projects"
                    page==3 && album==null && virtualAlbumId==null && !importsOpen->"albums"
                    else->collectionKey()
                }
                // Seitenwechsel blendet kurz ein; Vollansicht und Raster-Zustände bleiben unberührt
                val shownPage=when {vaultOpen->"vault";collageIds!=null->"collage";reviewIds!=null->"review";duplicatesOpen->"duplicates";creativeOpen->"creative";trashOpen->"trash";filesOpen->"files";settingsOpen->"settings";projectsOpen->"projects";else->"page$page"}
                val fade=remember {androidx.compose.animation.core.Animatable(1f)}
                var lastPage by remember {mutableStateOf(shownPage)}
                LaunchedEffect(shownPage) {if(lastPage!=shownPage) {lastPage=shownPage;fade.snapTo(0f)};if(fade.value<1f) fade.animateTo(1f,androidx.compose.animation.core.tween(180))}
                // Die seitliche Leiste reicht bis an den unteren Rand, nur ihr Inhalt hält Abstand
                Row(Modifier.fillMaxSize()) {
                if(wide && navShown) GalleryRail(if(settingsOpen || filter==MediaFilter.FAVORITES) -1 else page,padding.calculateBottomPadding(),settingsOpen,{if(!settingsOpen) tick();settingsOpen=true},::switchTo)
                Box(Modifier.weight(1f).graphicsLayer {alpha=if(lastPage!=shownPage) 0f else fade.value}.padding(padding).consumeWindowInsets(padding).then(if (!fullScreen) Modifier.statusBarsPadding().then(if(wide && navShown) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).then(if(projectsOpen || filesOpen || trashOpen) Modifier.navigationBarsPadding() else Modifier) else Modifier).fillMaxSize()) {
                    val screenContent: @Composable () -> Unit = {
                    when {
                        vaultOpen -> VaultScreen(remember(state.media) {state.media.filter {!it.isDemo}},vaultSources,{vaultOpen=false;discardInbox();vaultSources=emptyList()},autoPlay=state.settings.autoPlayVideos) {originals->
                            if(vaultVerifying!=null || vaultLocationPending!=null) Unit else if(mediaRequest!=null || state.pendingMediaAction!=null) uiScope.launch {snackbar.showSnackbar(strings.getString(R.string.system_confirmation_busy))}
                            else if(originals.isNotEmpty()) {
                                if(originals.any {it.media.uri.authority=="media"} && ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_MEDIA_LOCATION)!=PackageManager.PERMISSION_GRANTED) {vaultLocationPending=originals;vaultLocation.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)}
                                else requestMediaAction(PendingMediaAction(MediaAction.DELETE,originals.map {it.media}.distinctBy {it.uri}),ActionOrigin.VAULT,originals)
                            }
                        }
                        state.settingsLoading && opened == null && !settingsOpen -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        opened != null && editing && editor != null && editor.source.id == opened.id -> key(editor.token) {
                            if (editor.source.isVideo) VideoEditor(editor.source, vm, editor, onBack = leaveEditor)
                            else PhotoEditor(editor.source, vm, editor, onBack = leaveEditor)
                        }
                        opened != null -> {
                            // Liste beim Öffnen festhalten: „Favorit aufheben“ in den Favoriten nähme das Bild sonst heraus und das Blättern endete.
                            // Erst eine Liste, die das Bild enthält (bei „Öffnen mit“ lädt die Bibliothek noch); gelöschte Medien fallen weg
                            val viewerIds = remember(visibleMedia, opened.id) {
                                vm.viewerIds?.takeIf { opened.id in it } ?: visibleMedia.map { it.id }.also { ids -> if (opened.id in ids) vm.viewerIds = ids }
                            }
                            val viewerMedia = remember(viewerIds, mediaIndex) { viewerIds.mapNotNull { mediaIndex[it]?.value } }
                            // Einmal je Bild suchen statt bei jedem Neuzeichnen mehrfach durch die ganze Bibliothek
                            val openedIndex = remember(viewerMedia, opened.id) { viewerMedia.indexOfFirst { it.id == opened.id } }
                            MediaViewer(opened, state, onBack = { openedId = null; vm.closeEditor() }, strip = viewerMedia,
                            onEdit = { vm.beginEditor(opened); editing = true }, onFavorite = { vm.favorite(opened.id) },
                            onMove = { offset -> if (openedIndex >= 0) viewerMedia.getOrNull(openedIndex + offset)?.let { openedId = it.id } }, onTrash = { requestMediaAction(PendingMediaAction(removalAction(), listOf(opened))) },
                            onArchive = { archiveWithUndo(setOf(opened.id), opened.id !in state.archived); openedId=null },
                            onAlbum = { albumPickerIds = setOf(opened.id) },
                            onSaveFrame = { position -> vm.saveFrame(opened, position) }, onCaptureDate = { dateIds = listOf(opened.id) },
                            onRemoveImport=if(opened.id in state.importedReferences) ({importsToRemove=setOf(opened.id)}) else null,
                            canPrevious = openedIndex > 0,
                            canNext = openedIndex >= 0 && openedIndex < viewerMedia.lastIndex, inLibrary = opened.id in mediaIndex)
                        }
                        collageIds!=null -> {
                            val sources=collageIds.orEmpty().mapNotNull {id->mediaIndex[id]?.value}
                            if(sources.size==collageIds.orEmpty().size) CollageEditor(sources,extrasLibrary,collageBackground,state.exporting || !state.settingsReady,{collageIds=null}) {photos,spec,options->vm.exportCollage(photos,spec,options) {collageIds=null}}
                            // Nach Prozessende lädt die Bibliothek noch: warten statt „nicht verfügbar“ (Zurück dort verwürfe die Collage)
                            else if(state.loading && state.media.isEmpty()) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {CircularProgressIndicator()}
                            else EmptyState(LumaIcons.Info,strings.getString(R.string.image_open_failed),strings.getString(R.string.review_source_missing),strings.getString(R.string.back),{collageIds=null})
                        }
                        reviewIds!=null && state.loading && state.media.isEmpty() -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {CircularProgressIndicator()}
                        reviewIds!=null -> CompositionLocalProvider(LocalReviewDraft provides reviewDraft) {
                            // Nur die Einträge dieser Runde aus der vorhandenen Tabelle, nicht eine zweite über die ganze Bibliothek
                            val reviewMedia=remember(reviewIds,mediaIndex) {reviewIds.orEmpty().mapNotNull {mediaIndex[it]?.value}}
                            ReviewScreen(reviewIds.orEmpty(),reviewMedia,state.settings,{reviewIds=null;reviewDraft.clear();savedReview=null},
                                // Entwurf wird bei jeder Entscheidung gespeichert; „Aussortieren fortsetzen“ holt ihn zurück
                                onPause={reviewIds=null;savedReview=reviewDraft.read()},onReviewSound={vm.settings(state.settings.copy(reviewSound=it))}) {session->
                            val removeIds=session.selected(ReviewAction.REMOVE)
                            val removals=state.media.filter {it.id in removeIds && canManageMedia(it)}
                            reviewIds=null
                            if(removals.isNotEmpty()) {reviewDraft.save(session);savedReview=reviewDraft.read();requestMediaAction(PendingMediaAction(removalAction(),removals),ActionOrigin.REVIEW)}
                            else {applyReviewMarks(vm,session);reviewDraft.clear();savedReview=null}
                        }
                        }
                        duplicatesOpen -> DuplicatesScreen(state,duplicateSelection.toSet(),{duplicateSelection=it.toList()},
                            onBack={duplicatesOpen=false;duplicatePreviewIds=null;duplicateSelection=emptyList()},onScan=vm::scanDuplicates,onCancel=vm::cancelDuplicateScan,onReset=vm::resetDuplicateResults,onResume=vm::resumeDuplicateScan,
                            onPreview={group,item->duplicatePreviewIds=group.files.map {it.media.id};openedId=item.id},checking=duplicateChecking,onRemove={ids->
                                duplicateChecking=true
                                uiScope.launch {try {vm.verifyDuplicateRemoval(ids)?.let {items->requestMediaAction(PendingMediaAction(removalAction(),items),ActionOrigin.DUPLICATES)}}
                                    catch(e:kotlinx.coroutines.CancellationException) {vm.interruptedNotice.value=strings.getString(R.string.duplicate_check_interrupted);throw e} finally {duplicateChecking=false}}
                            })
                        creativeOpen -> CreativeScreen(extrasLibrary,{creativeOpen=false},::startCollage,state.moodAnalysis,scanMoods,vm::pauseMoods,vm::resumeMoods) {media,title->
                            // Über Einstellungen, Papierkorb, Dateien oder Projekten geöffnet: die Sammlung läge sonst dahinter
                            trashOpen=false;settingsOpen=false;filesOpen=false;managedFolder=null;managedFolderAction=null;if(projectsOpen) {projectsOpen=false;vm.closeEditor()}
                            keepBackPage();creativeIds=media.map {it.id};creativeTitle=title;creativeOpen=false;selection=emptySet();page=0;filter=MediaFilter.ALL;album=null;virtualAlbumId=null;importsOpen=false;archivedOpen=false;headerOffset=0f
                        }
                        trashOpen && trashItem != null -> TrashViewer(state.trash, trashItem.orEmpty(), state.settings.trashSort, state.settingsReady && state.settings.autoPlayVideos,
                            state.pendingMediaAction != null, state.trashLoading, onBack = { trashItem = null }, onAction = { action, items -> requestMediaAction(PendingMediaAction(action, items), trashed = true) })
                        trashOpen -> TrashScreen(state.trash, state.trashLoading, state.trashError,
                            state.trashAccessLimited || !hasFullAccess, Build.VERSION.SDK_INT >= 30,
                            state.pendingMediaAction != null, onBack = { trashOpen = false },
                            onRefresh = vm::refreshTrash, onAccess = requestAccess,
                            onAction = { action, items -> requestMediaAction(PendingMediaAction(action, items), trashed = true) },
                            columns = state.settings.trashColumns, sort = state.settings.trashSort, pinch = state.settings.pinchColumns,
                            onView = { c, s -> vm.settings(state.settings.copy(trashColumns = c, trashSort = s)) },
                            days = state.settings.trashDays, onPeriod = { settingsRequest.value = "trash"; settingsOpen = true; trashOpen = false; trashAfterSettings = true }, onOpen = { trashItem = it.id })
                        filesOpen -> FileToolsScreen(onBack = { filesOpen = false;managedFolder=null;managedFolderAction=null }, onChanged = vm::refresh,requestedFolder=managedFolder,requestedAction=managedFolderAction,
                            useTrash=removalAction()==MediaAction.TRASH,changed=vm.filesChanged.collectAsStateWithLifecycle().value) {items,others->
                                if(mediaRequest!=null || state.pendingMediaAction!=null) uiScope.launch {snackbar.showSnackbar(strings.getString(R.string.system_confirmation_busy))}
                                else {vm.folderOthers=others;runningOthers=others.size;requestMediaAction(PendingMediaAction(MediaAction.TRASH,items),ActionOrigin.FOLDER)}
                            }
                        settingsOpen -> SettingsScreen(state, sortChoice = vm.sortChoice.collectAsStateWithLifecycle().value, onSort = vm::sortMedia, onPermissions = { permissionSetup = true }, onCancelBackup = vm::cancelBackup, onSaveArchive = { saveArchive() }, onReadArchive = { archiveReader.launch(arrayOf("application/zip", "application/octet-stream")) }, onBack = { settingsOpen = false; if (trashAfterSettings) trashOpen = true }, onSettings = vm::settings,
                            onImport = { importLauncher.launch(arrayOf("image/*", "video/*")) },
                            onTrash = { trashOpen = true }, onRetrySettings = vm::reloadSettings, onFiles = { filesOpen = true },
                            onSaveBackup = { backupWriter.launch("Gimbo-Galerie-Projekte.json") }, onReadBackup = { backupReader.launch(arrayOf("application/json", "application/octet-stream")) })
                        projectsOpen -> ProjectsScreen(state.projects, state.projectsLoading, state.projectsError,
                            onBack = { projectsOpen = false; vm.closeEditor() }, onOpen = vm::openProject,
                            onRename = vm::renameProject, onDelete = vm::deleteProject, revision = state.libraryRevision, onReplace = { project ->
                                replaceProjectId = project.id; replacementLauncher.launch(arrayOf(if (project.source.isVideo) "video/*" else "image/*")) })
                        else -> Column(Modifier.nestedScroll(headerScroll)) {
                            // Während einer Auswahl bleibt die Kopfzeile stehen
                            LaunchedEffect(selection.isEmpty()) { headerLocked = selection.isNotEmpty(); if (headerLocked) headerOffset = 0f }
                            Box(Modifier.clipToBounds().layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                                headerMax[0] = placeable.height
                                val shift = headerOffset.coerceAtLeast(-placeable.height.toFloat()).roundToInt()
                                layout(placeable.width, placeable.height + shift) { placeable.place(0, shift) }
                            }) {
                                AppHeader(if(picking!=null) strings.getString(R.string.pick_title) else if(creativeIds!=null) creativeTitle else if(archivedOpen) strings.getString(R.string.library_archive) else if(filter==MediaFilter.FAVORITES) strings.getString(R.string.favorites) else if(filter==MediaFilter.SCREENSHOTS) strings.getString(R.string.screenshots) else if(importsOpen) strings.getString(R.string.imported_media_collection) else if (page == 3 && album == null && virtualAlbumId == null) null else if (page == 4) null else virtualAlbum?.name ?: album?.let {key->state.media.firstOrNull {it.folder==key}?.album ?: key},
                                    onTrash = { trashOpen = true }, onSettings = { tick(); settingsOpen = true }, showSettings = !wide, onImport = { importLauncher.launch(arrayOf("image/*", "video/*")) },
                                    onVault={vaultSources=emptyList();vaultOpen=true},onDuplicates={duplicatesOpen=true},onCreative={creativeOpen=true},onScreenshots=::openScreenshots,
                                    onSort = { sorting = true }, onProjects = { projectsOpen = true }, onArchive = ::openArchive, counts = shortcutCounts, library = extrasLibrary, titleBelow = picking!=null) {
                                    // Fotos/Videos sitzen in der Kopfzeile statt in einer eigenen Zeile
                                    if(page<=1 && album==null && virtualAlbumId==null && !importsOpen && !archivedOpen && creativeIds==null && (filter==MediaFilter.PHOTOS || filter==MediaFilter.VIDEOS))
                                        Row(Modifier.padding(start=4.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                            listOf(0 to R.string.photos,1 to R.string.videos).forEach {(index,label)->
                                                FilterChip(page==index,{if(page!=index) switchTo(index)},label={Text(strings.getString(label))},shape=RoundedCornerShape(50),
                                                    leadingIcon=if(page==index) ({Icon(LumaIcons.Check,null,Modifier.size(18.dp))}) else null)
                                            }
                                        }
                                }
                            }
                            if(creativeIds!=null) TextButton(onClick={navigate(backPage);creativeOpen=true},modifier=Modifier.padding(start=16.dp)) {Icon(LumaIcons.ArrowBack,null);Text(strings.getString(R.string.creative_title))}
                            if(filter==MediaFilter.SCREENSHOTS) Text(strings.getString(R.string.screenshots_hint),Modifier.padding(horizontal=24.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
                            if (album != null || virtualAlbumId != null || importsOpen) TextButton(onClick = { album = null; virtualAlbumId = null;importsOpen=false; selection = emptySet() }, modifier = Modifier.padding(start = 16.dp)) {
                                Icon(LumaIcons.ArrowBack, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(strings.getString(R.string.all_albums))
                            }
                            if (page == 4) TextField(query, { query = it }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                                colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
                                placeholder = { Text(strings.getString(R.string.search_hint)) }, leadingIcon = { Icon(LumaIcons.Search, null) },
                                trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(LumaIcons.Close, strings.getString(R.string.clear_search)) } },
                                // Verlauf nur beim Absenden, sonst landen halbe Wörter darin
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { val q = query.trim(); if (q.length >= 2) recentSearches = (listOf(q) + recentSearches.filterNot { it.equals(q, true) }).take(5) }),
                                shape = RoundedCornerShape(28.dp))
                            // Vorschläge, solange das Suchfeld leer ist: zuletzt gesucht, letzte Monate, größte Ordner (alles, was die Suche versteht)
                            if (page == 4 && query.isBlank()) {
                                val suggestions by produceState(recentSearches, visibleMedia, locale, recentSearches) {
                                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { searchSuggestions(visibleMedia, locale, recentSearches) }
                                }
                                androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().testTag("search_suggestions"), contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(suggestions.size) { i -> val text = suggestions[i]
                                        // Eigene Suchen lassen sich mit dem x wieder aus dem Verlauf nehmen
                                        if (text in recentSearches) InputChip(false, { query = text }, { Text(text) }, leadingIcon = { Icon(LumaIcons.History, null, Modifier.size(18.dp)) },
                                            trailingIcon = { Icon(LumaIcons.Close, strings.getString(R.string.search_history_remove, text), Modifier.minimumInteractiveComponentSize().size(18.dp).clip(CircleShape).clickable { recentSearches = recentSearches - text }) })
                                        else SuggestionChip({ query = text }, label = { Text(text) }) }
                                }
                            }
                            // Die Suche findet auch Alben und Ordner; Antippen öffnet sie
                            if (page == 4 && query.isNotBlank()) {
                                val needle = query.trim()
                                // Gleiche Regel wie bei den Fotos (ohne Akzente), gezählt ohne Archiviertes wie im geöffneten Ordner
                                // Ordner einmal je Bibliothek; je Tastendruck werden nur noch die Ordnernamen verglichen
                                val folders = remember(extrasLibrary) {
                                    extrasLibrary.asSequence().filter { !it.isDemo }.groupBy { it.folder }.map { (folder, items) -> Triple(folder, items.first().album, items.size) to items.first().album.searchKey() }
                                }
                                val hits = remember(needle, state.albums, folders) {
                                    val key = needle.searchKey()
                                    state.albums.filter { key in it.name.searchKey() }.map { Triple(it.id, it.name, it.mediaIds.size) to true } +
                                        folders.filter { key in it.second }.sortedByDescending { it.first.third }.take(20).map { it.first to false }
                                }
                                if (hits.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().testTag("search_albums"), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(hits.size) { i -> val (hit, own) = hits[i]
                                        AssistChip({ page = 3; selection = emptySet(); filter = MediaFilter.ALL; importsOpen = false; if (own) { album = null; virtualAlbumId = hit.first } else { virtualAlbumId = null; album = hit.first } },
                                            label = { Text("${hit.second} · ${hit.third}") }, leadingIcon = { Icon(LumaIcons.FolderOpen, null, Modifier.size(18.dp)) })
                                    }
                                }
                            }
                            if (virtualAlbum != null && albumLibrary.size < virtualAlbum.mediaIds.size) Text(
                                strings.getQuantityString(R.plurals.missing_assignment_hint, virtualAlbum.mediaIds.size - albumLibrary.size, virtualAlbum.mediaIds.size - albumLibrary.size),
                                Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!hasFullAccess && state.media.isNotEmpty()) TextButton(onClick = requestAccess,
                                modifier = Modifier.padding(start = 16.dp)) { Text(strings.getString(R.string.manage_media_access)) }
                            when {
                                page == 3 && album == null && virtualAlbumId == null && !importsOpen && ((state.albumsLoading && state.albums.isEmpty()) || (state.loading && state.media.isEmpty())) -> Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {CircularProgressIndicator()}
                                page == 3 && album == null && virtualAlbumId == null && !importsOpen -> AlbumsScreen(state.albums, albumLibrary, state.albumsLoading,
                                    state.albumsError, state.savingAlbum, onOpen = { importsOpen=false;virtualAlbumId = it; filter = MediaFilter.ALL; selection = emptySet() },
                                    onFolder = { importsOpen=false;album = it; filter = MediaFilter.ALL; selection = emptySet() }, onCreate = { vm.createAlbum(it) },
                                    onRename = vm::renameAlbum, onDelete = vm::deleteAlbum,
                                    order=state.settings.albumOrder,onOrder={vm.settings(state.settings.copy(albumOrder=it))},
                                    albumSort=state.settings.albumSort,onAlbumSort={vm.settings(state.settings.copy(albumSort=it))},
                                    onArrange={vm.settings(state.settings.copy(albumOrder=it,albumSort=AlbumSort.MANUAL))},
                                    covers=state.settings.albumCovers,onCover={k,id->vm.settings(state.settings.copy(albumCovers=if(id==null) state.settings.albumCovers-k else state.settings.albumCovers+(k to id)))},
                                    revision=state.thumbnailRevision,pinch=state.settings.pinchColumns,dragSelect=state.settings.dragSelect,
                                    onDeleteAlbums=vm::deleteAlbums,onManageFolder={managedFolder=it;managedFolderAction=null;filesOpen=true},
                                    columns=sessionAlbumColumns,onColumns={sessionAlbumColumns=it;vm.albumColumns=it;if(state.settings.rememberGrid) vm.settings(state.settings.copy(albumColumns=it))},
                                    onFolderAction={name,action->
                                        // Löschen braucht keine Ordnerfreigabe mehr: die Fotos und Videos kommen über Android in den Papierkorb
                                        if(action==FolderAction.DELETE && removalAction()==MediaAction.TRASH && albumLibrary.any {it.folder==name && canManageMedia(it)}) folderTrash=name
                                        else {managedFolder=name;managedFolderAction=action;filesOpen=true}},importedReferences=state.importedReferences,
                                    onVault={vaultSources=emptyList();vaultOpen=true},onSecureMedia={items->vaultSources=items;vaultOpen=true},onScreenshots=::openScreenshots,onCreative={creativeOpen=true},onDuplicates={duplicatesOpen=true},
                                    onTrash={trashOpen=true},onArchive=::openArchive,
                                    onFavorites={keepBackPage();page=2;filter=MediaFilter.FAVORITES;creativeIds=null;archivedOpen=false;importsOpen=false;headerOffset=0f;album=null;virtualAlbumId=null;selection=emptySet()},
                                    counts=shortcutCounts,onReview=::openReview,reviewResume=savedReview!=null,
                                    shortcutKeys=state.settings.shortcuts,onShortcuts={vm.settings(state.settings.copy(shortcuts=it))},
                                    duplicateProgress=state.duplicateTask?.takeIf {it.active}?.let {if(it.total==0) 0f else it.done.toFloat()/it.total},
                                    hiddenSections=state.settings.hiddenSections,collapsedSections=state.settings.collapsedSections,onCollapsed={vm.settings(state.settings.copy(collapsedSections=it))},
                                    onOpenImports={importsOpen=true;album=null;virtualAlbumId=null;filter=MediaFilter.ALL;selection=emptySet()},onRemoveImports={importsToRemove=it})
                                // Erst nach den Einstellungen zeigen: Sortierung und Spalten bestimmen, welche Scrollposition wiederhergestellt wird
                                state.settingsLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                virtualAlbumId != null && state.albumsLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                virtualAlbumId != null && state.albumsError != null -> EmptyState(LumaIcons.Info, strings.getString(R.string.albums_unavailable), state.albumsError!!)
                                state.loading && state.media.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                state.error != null -> EmptyState(LumaIcons.Info, strings.getString(R.string.check_access), state.error!!, strings.getString(R.string.reload), vm::refresh)
                                state.media.isEmpty() && virtualAlbumId == null -> Welcome(onAccess = requestAccess,
                                    onImport = { importLauncher.launch(arrayOf("image/*", "video/*")) })
                                page == 5 -> ReviewHome(extrasLibrary, state.settings, savedReview ?: reviewDraft.read(), ::resumeReview, { startReview(it) }, { settingsOpen = true }, ::startSeriesReview)
                                else -> {
                                    val visible = visibleMedia
                                    if (visible.isEmpty()) EmptyState(LumaIcons.Search, strings.getString(R.string.empty_gallery_title),
                                        if (virtualAlbum != null && virtualAlbum.mediaIds.isEmpty()) strings.getString(R.string.empty_album_hint)
                                        else if (virtualAlbum != null && albumLibrary.isEmpty()) strings.getString(R.string.missing_album_sources_hint)
                                        else if (filter == MediaFilter.FAVORITES) strings.getString(R.string.favorites_hint) else strings.getString(R.string.search_empty_hint))
                                    else key(page, filter, album, virtualAlbumId, query, archivedOpen) {
                                        val galleryGrid=rememberSaveable(query,saver=androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {androidx.compose.foundation.lazy.grid.LazyGridState()}
                                        // Neue Sortierung: nach oben (das Raster hielte sonst die erste sichtbare Kachel fest und spränge mit ihr)
                                        var gridEpoch by rememberSaveable {mutableIntStateOf(sortEpoch)}
                                        LaunchedEffect(sortEpoch) {if(gridEpoch!=sortEpoch) {gridEpoch=sortEpoch;galleryGrid.scrollToItem(0)}}
                                        MediaGrid(visible, sessionColumns, state.favorites, selection,
                                        onColumns = { sessionColumns = it; vm.galleryColumns = it; if (state.settings.rememberGrid) vm.settings(state.settings.copy(columns = it)) },
                                        onSelection = { ids -> val kept = if (picking == null) ids else ids.filterTo(mutableSetOf()) { id -> mediaIndex[id]?.value?.let(::pickAccepts) ?: true }
                                            if (kept.size < ids.size) refusePick(); selection = kept }, animate = state.settings.thumbnailAnimations, revision = state.thumbnailRevision, gridState=galleryGrid, groupByDay = state.settings.groupByDay && state.settings.sort == MediaSort.DATE, monthOverview = state.settings.sort == MediaSort.DATE, tiles = state.settings.tileStyle, videoLength = state.settings.showVideoLength, pinch = state.settings.pinchColumns, scrubberAlways = state.settings.scrubberAlways, dragSelect = state.settings.dragSelect,
                                        onOpen = { item -> when {
                                            picking != null && !pickAccepts(item) -> refusePick()
                                            picking != null && !picking.multiple -> if (!item.isDemo) deliver(listOf(item))
                                            picking != null || selection.isNotEmpty() -> selection = selection.toggle(item.id)
                                            else -> openedId = item.id
                                        } },
                                        onSelect = { if (pickAccepts(it)) selection = selection.toggle(it.id) else refusePick() }) }
                                }
                            }
                        }
                    }
                    }
                    if(screenKey==null) screenContent() else (if(screenKey==collectionKey()) mediaScrollStates else scrollStates).SaveableStateProvider(screenKey,screenContent)
                vaultVerifying?.let {(done,total)->Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp).widthIn(max=560.dp).fillMaxWidth().testTag("vault_verifying"),shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh,tonalElevation=6.dp) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text(strings.getString(R.string.vault_verifying,done,total),style=MaterialTheme.typography.bodyMedium)
                        if(total>0) LinearProgressIndicator(progress={done.toFloat()/total},Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }}
                }
                }
            }
            albumPickerIds?.let { ids -> AlbumPickerDialog(state.albums, ids.size, state.albumsLoading, state.albumsError, state.savingAlbum,
                onDismiss = { albumPickerIds = null }, onAdd = { id -> vm.addToAlbum(id, ids); albumPickerIds = null; selection = emptySet() },
                onCreate = { name -> vm.createAlbum(name, ids); albumPickerIds = null; selection = emptySet() }) }
            removeAlbumIds?.let { ids -> AlertDialog(onDismissRequest = { removeAlbumIds = null }, title = { Text(strings.getString(R.string.remove_from_album_title)) },
                text = { Text(strings.getQuantityString(R.plurals.remove_assignments_hint, ids.size, ids.size)) },
                confirmButton = { TextButton(onClick = {
                    virtualAlbumId?.let { vm.removeFromAlbum(it, ids) }; removeAlbumIds = null; selection = emptySet()
                }, enabled = !state.savingAlbum && virtualAlbumId != null) { Text(strings.getString(R.string.remove_assignment)) } },
                dismissButton = { TextButton(onClick = { removeAlbumIds = null }) { Text(strings.getString(R.string.cancel)) } }) }
            if(moveKeep) CompactDialog(strings.getString(R.string.move_keep_originals_title),{moveKeep=false},actions={
                TextButton(onClick={moveKeep=false}) {Text(strings.getString(R.string.back))}
                Button(onClick={moveKeep=false;vm.finishMove()}) {Text(strings.getString(R.string.move_keep_originals))}
            }) {Text(strings.getString(R.string.move_keep_originals_hint))}
            folderTrash?.let {folder->
                val items=remember(folder,state.media,state.archived) {state.media.filter {it.folder==folder && it.id !in state.archived && canManageMedia(it)}}
                if(items.isEmpty()) {if(!state.loading) LaunchedEffect(folder) {folderTrash=null}}
                else FolderTrashSheet(items.first().album,items,{folderTrash=null},{folderTrash=null
                    if(mediaRequest!=null || state.pendingMediaAction!=null) uiScope.launch {snackbar.showSnackbar(strings.getString(R.string.system_confirmation_busy))}
                    else requestMediaAction(PendingMediaAction(MediaAction.TRASH,items),asked=true)}) {folderTrash=null;managedFolder=folder;managedFolderAction=FolderAction.DELETE;filesOpen=true}
            }
            mediaRequest?.let { request -> val pending=request.action; MediaActionDialog(pending, moving=request.origin==ActionOrigin.MOVE,
                auto=startsWithoutQuestion(request,remember(request) {Build.VERSION.SDK_INT==30 || !PermissionSetup.manageMedia(context)}), onDismiss = {
                mediaRequest = null
                if(request.origin==ActionOrigin.MOVE) moveKeep=true
            }, onConfirm = {confirmedItems->
                mediaRequest = null
                val origin=request.origin
                val confirmedIds=confirmedItems.map {it.id}.toSet()
                when(origin) {ActionOrigin.MOVE->moveChecking=true;ActionOrigin.DUPLICATES->duplicateChecking=true;ActionOrigin.VAULT->vaultVerifying=0 to confirmedIds.size;else->{}}
                uiScope.launch {
                    var finishMove=origin==ActionOrigin.MOVE
                    try {
                        val items = when(origin) {
                            ActionOrigin.VAULT->{
                                val result=de.luma.gallery.data.VaultController.verifyOriginals(context,request.vault.filter {it.media.id in confirmedIds}) {done,total->vaultVerifying=done to total}
                                vaultVerifying=null
                                if(result.kept>0) launch {snackbar.showSnackbar(strings.getQuantityString(R.plurals.vault_originals_kept,result.kept,result.kept))}
                                result.verified
                            }
                            ActionOrigin.DUPLICATES->vm.verifyDuplicateRemoval(confirmedIds)
                            ActionOrigin.MOVE->de.luma.gallery.data.TransferController.verifyMove(context,confirmedIds)
                            // Papierkorb: was während der Rückfrage anderswo zurückgeholt wurde, nicht mitlöschen
                            else->if(request.trashed && pending.action==MediaAction.DELETE) vm.stillTrashed(confirmedItems) else confirmedItems
                        }
                        if(request.trashed && items!=null && items.isEmpty()) {vm.refreshTrash();uiScope.launch {snackbar.showSnackbar(strings.getString(R.string.trash_already_gone))}}
                        if(items!=null && items.isNotEmpty()) {
                            val busy=vm.state.value.exporting || vm.state.value.pendingMediaAction!=null
                            // Läuft schon eine Aktion, gehören Herkunft und IDs ihr; die neue wird ohnehin abgelehnt (Hinweis kommt vom ViewModel)
                            if(!busy) {runningOrigin=origin;runningCount=items.size;runningIds=items.map {it.id};runningBytes=items.sumOf {it.size.coerceAtLeast(0)}}
                            val started=if(Build.VERSION.SDK_INT==29 && pending.action==MediaAction.DELETE) vm.startLegacyDelete(items)
                            else vm.prepareMediaAction(pending.action, items, request.trashed)?.let { sender ->
                                try { trashLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
                                catch (_: Exception) { vm.completeMediaAction(success = false, launchFailed = true)
                                    // Verschieben: Journal behalten und fragen („Originale behalten?“ oder zurück zum erneuten Versuch), statt still eine Kopie daraus zu machen
                                    if(origin==ActionOrigin.MOVE) {runningOrigin=ActionOrigin.PLAIN;runningIds=emptyList();runningBytes=0L;moveKeep=true} else afterMediaAction(false) }
                                true
                            } ?: false
                            if(started) finishMove=false
                            else if(busy) finishMove=false
                            else {runningOrigin=ActionOrigin.PLAIN;runningIds=emptyList()
                                // Android nahm die Löschanfrage nicht an: wie bei einer gescheiterten Prüfung fragen
                                if(origin==ActionOrigin.MOVE) {finishMove=false;moveKeep=true}}
                        }
                    } catch(e: Exception) {
                        if(e is kotlinx.coroutines.CancellationException) {
                            // Drehen oder Verlassen bricht die Tresor-Prüfung ab: sagen, dass die Originale noch da sind
                            if(origin==ActionOrigin.VAULT) vm.interruptedNotice.value=strings.getString(R.string.vault_check_interrupted)
                            if(origin==ActionOrigin.DUPLICATES) vm.interruptedNotice.value=strings.getString(R.string.duplicate_check_interrupted)
                            if(request.trashed && vm.state.value.pendingMediaAction==null) vm.interruptedNotice.value=strings.getString(R.string.trash_check_interrupted)
                            finishMove=false;throw e
                        }
                        // Eine gescheiterte Prüfung darf aus dem Verschieben nicht still ein Kopieren machen: Journal behalten und fragen
                        if(origin==ActionOrigin.MOVE) {finishMove=false;moveKeep=true}
                        snackbar.showSnackbar(e.userMessage(strings,if(origin==ActionOrigin.VAULT) R.string.file_action_failed else R.string.copy_source_changed))
                    } finally {
                        when(origin) {ActionOrigin.MOVE->moveChecking=false;ActionOrigin.DUPLICATES->duplicateChecking=false;ActionOrigin.VAULT->vaultVerifying=null;else->{}}
                        if(finishMove) vm.finishMove()
                    }
                }
            }) }
        }}
    }
}

private fun Set<String>.toggle(id: String) = if (id in this) this - id else this + id

internal data class MediaRequest(val action:PendingMediaAction,val origin:ActionOrigin,val vault:List<de.luma.gallery.data.VaultItem> = emptyList(),val asked:Boolean=false,val trashed:Boolean=false)

/**
 * Ohne eigene Rückfrage nur, wo schon gefragt wurde oder nichts verloren geht. Mit der Freigabe „Medien verwalten“ fragt Android
 * beim Papierkorb nicht mehr (systemAsks=false): dann muss die Galerie selbst fragen, sonst löscht ein Fehltipp sofort.
 */
internal fun startsWithoutQuestion(request:MediaRequest,systemAsks:Boolean)=when(request.action.action) {
    MediaAction.DELETE->false
    MediaAction.RESTORE->request.origin in setOf(ActionOrigin.PLAIN,ActionOrigin.FOLDER,ActionOrigin.UNDO_REVIEW)
    MediaAction.TRASH->request.origin==ActionOrigin.FOLDER || request.origin==ActionOrigin.PLAIN && (request.asked || systemAsks)
}

// Antwort an eine andere App; über PICK_LIMIT keine: Tausende Adressen sprengen die Übergabe, die Galerie stürzte dann beim Beenden ab
internal fun pickResult(context: android.content.Context, items: List<GalleryMedia>): Intent? {
    if (items.isEmpty() || items.size > PICK_LIMIT) return null
    return Intent().setData(items.first().uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply {
        clipData = android.content.ClipData.newUri(context.contentResolver, items.first().name, items.first().uri).apply { items.drop(1).forEach { addItem(android.content.ClipData.Item(it.uri)) } }
    }
}

internal const val PICK_LIMIT = 1000
internal const val SAVED_ID_LIMIT = 1000
// ID-Listen im gespeicherten Zustand: über SAVED_ID_LIMIT nichts speichern, sonst sprengt das Bundle die Größengrenze und die App stürzt ab
private fun <T:Collection<String>?> boundedSaver(limit:Int=SAVED_ID_LIMIT,restore:(ArrayList<String>)->T)=
    androidx.compose.runtime.saveable.Saver<T,ArrayList<String>>(save={ids->ids?.takeIf {it.size<=limit}?.let {ArrayList(it)}},restore=restore)
// Tresor-Import: bis 2000 Einträge auch nach einem Prozessende (kurze Inhalts-IDs)
internal val boundedVaultIds = boundedSaver<List<String>>(2000) {it}
// Nur fürs Drehen (über rememberIdList im ViewModel), nicht im gespeicherten Zustand
internal fun <T> retainedOnly() = androidx.compose.runtime.saveable.Saver<T,ArrayList<String>>(save={null},restore={null})
internal val boundedIds = boundedSaver<List<String>?> {it}
internal val boundedTransferIds = boundedSaver<List<String>> {it}
private val boundedIdSet = boundedSaver<Set<String>?> {it.toSet()}
internal val boundedSelection = boundedSaver<Set<String>> {it.toSet()}

// Lange ID-Listen überstehen das Drehen im ViewModel der Activity (ohne Grenze); der gespeicherte Zustand (bis SAVED_ID_LIMIT) dient nur nach einem Prozessende.
// Verknüpft über einen kleinen Schlüssel im gespeicherten Zustand: nur wer ihn nach dem Drehen zurückbekommt, bekommt auch die Liste zurück
internal class IdLists : androidx.lifecycle.ViewModel() {
    // Höchstens 16 Listen: Einträge von Bildschirmen, die nach dem Drehen nicht wiederkommen, fallen nach und nach heraus
    val values = object : LinkedHashMap<String, MutableState<*>>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MutableState<*>>?) = size > 16
    }
}
@Composable
internal fun <T> rememberIdList(saver: androidx.compose.runtime.saveable.Saver<T, ArrayList<String>>, vararg inputs: Any?, initial: () -> T): MutableState<T> {
    val lists = androidx.lifecycle.viewmodel.compose.viewModel<IdLists>()
    val activity = androidx.activity.compose.LocalActivity.current
    val token = rememberSaveable(*inputs) { java.util.UUID.randomUUID().toString() }
    // Über der Grenze ist im gespeicherten Zustand nichts: dann gilt der Stand von vor dem Drehen
    @Suppress("UNCHECKED_CAST")
    val state = rememberSaveable(*inputs, stateSaver = saver) { mutableStateOf(lists.values[token]?.let { it.value as T } ?: initial()) }
    // Das State-Objekt selbst merken: jede Änderung kommt an, auch wenn die Liste nie gezeichnet, nur in Rückrufen gelesen wird.
    // Geschlossen (nicht nur gedreht) wird der Eintrag verworfen, damit ein neues Öffnen leer beginnt
    DisposableEffect(token, state) {
        lists.values[token] = state
        onDispose { if (activity?.isChangingConfigurations != true) lists.values.remove(token) }
    }
    return state
}

// Teure Ableitungen der ganzen Bibliothek (Gruppieren, Tabellen) überleben das Verlassen eines Reiters: beim nächsten Besuch nur neu, wenn sich die Eingaben geändert haben
internal class Memos : androidx.lifecycle.ViewModel() { val slots = HashMap<String, Pair<List<Any?>, Any?>>(); var library: Any? = null }
@Composable
internal fun <T> rememberMemo(name: String, vararg inputs: Any?, compute: () -> T): T {
    val memos = androidx.lifecycle.viewmodel.compose.viewModel<Memos>()
    return remember(*inputs) {
        val keys = inputs.toList()
        @Suppress("UNCHECKED_CAST")
        val cached = memos.slots[name]?.takeIf { (old, _) -> old.size == keys.size && keys.indices.all { old[it] === keys[it] || old[it] == keys[it] } }?.second as T?
        cached ?: compute().also { memos.slots[name] = keys to it }
    }
}

internal fun applyReviewMarks(vm:GalleryViewModel,session:ReviewSession) {
    val archive=session.selected(ReviewAction.ARCHIVE);if(archive.isNotEmpty()) vm.archive(archive,true)
    vm.addFavorites(session.selected(ReviewAction.FAVORITE))
}

internal enum class ActionOrigin { PLAIN, MOVE, VAULT, DUPLICATES, REVIEW, FOLDER, UNDO_REVIEW }

// Zahl und Einheit bleiben beim Umbruch zusammen
internal fun shortSize(context: android.content.Context, bytes: Long): String = android.text.format.Formatter.formatShortFileSize(context, bytes).replace(' ', '\u00a0')

/** „12 Medien in den Papierkorb verschoben · 48 MB“ */
internal fun mediaActionMessage(context: android.content.Context, strings: android.content.res.Resources, action: MediaAction, count: Int, bytes: Long, partial: Boolean): String {
    val text = strings.getQuantityString(when (action) { MediaAction.TRASH -> R.plurals.media_trashed; MediaAction.RESTORE -> R.plurals.media_restored; MediaAction.DELETE -> R.plurals.media_deleted }, count, count)
    val size = bytes.takeIf { it > 0 && action != MediaAction.RESTORE }?.let { shortSize(context, it) }
        ?.let { if (action == MediaAction.DELETE) strings.getString(R.string.size_freed, it) else it }
    return listOfNotNull(text, size).joinToString(" · ") + if (partial) ". " + strings.getString(R.string.media_rest_unchanged) else ""
}

@Composable
private fun AppHeader(title: String?, onTrash:()->Unit, onSettings: () -> Unit, showSettings: Boolean, onImport: () -> Unit, onProjects: () -> Unit, onArchive: () -> Unit, onSort: () -> Unit,onCreative:()->Unit,onScreenshots:()->Unit,onDuplicates:()->Unit,onVault:()->Unit,counts:Map<String,Int>,library:List<GalleryMedia>,titleBelow:Boolean=false,leading:@Composable RowScope.()->Unit={}) {
    val strings = appStrings()
    var more by remember {mutableStateOf(false)}
    // Die Erkennung prüft Namen per Regex: erst beim Öffnen des Menüs und im Hintergrund
    val screenshots by produceState(0,library,more) {if(more) value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {library.count {it.isScreenshot}}}
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val compact=maxWidth<400.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.35f
    // Neben Fotos/Videos und den Knöpfen blieben dem Titel nur wenige Buchstaben
    val below=titleBelow && title!=null && maxWidth<600.dp
    Column {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        leading()
        if(title!=null && !below) Text(title, Modifier.weight(1f).padding(start=4.dp), style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        else Spacer(Modifier.weight(1f))
        if(de.luma.gallery.Updater.infoOf(de.luma.gallery.Updater.state)!=null) Surface(onClick=onSettings,shape=RoundedCornerShape(50),color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(end=4.dp)) {
            Text(strings.getString(R.string.update_badge),Modifier.padding(horizontal=12.dp,vertical=6.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onPrimary)
        }
        if(!compact) LabeledIconButton(LumaIcons.Sort,strings.getString(R.string.sort_media),onSort)
        Box {
            LabeledIconButton(LumaIcons.More,strings.getString(R.string.more_actions),{more=true})
            DropdownMenu(more,{more=false}) {
                if(compact) {
                    DropdownMenuItem(text={Text(strings.getString(R.string.sort_media))},leadingIcon={Icon(LumaIcons.Sort,null)},onClick={more=false;onSort()})
                    HorizontalDivider(Modifier.padding(vertical=4.dp))
                }
                listOf(
                    listOf(Triple(R.string.duplicates_title,LumaIcons.Duplicates,onDuplicates)),
                    listOf(Triple(R.string.vault_title,LumaIcons.Lock,onVault),Triple(R.string.creative_title,LumaIcons.Collage,onCreative),Triple(R.string.projects,LumaIcons.Projects,onProjects)),
                    listOf(Triple(R.string.library_archive,LumaIcons.Archive,onArchive),Triple(R.string.trash,LumaIcons.DeleteOutline,onTrash),Triple(R.string.screenshots,LumaIcons.Screenshot,onScreenshots),Triple(R.string.add_media,LumaIcons.Add,onImport))
                ).forEachIndexed {index,group->
                    if(index>0) HorizontalDivider(Modifier.padding(vertical=4.dp))
                    group.forEach {(label,icon,action)->
                        val count=when(label) {R.string.duplicates_title->counts["duplicates"];R.string.library_archive->counts["archive"];R.string.trash->counts["trash"];R.string.screenshots->screenshots;else->null} ?: 0
                        DropdownMenuItem(text={Text(strings.getString(label))},leadingIcon={Icon(icon,null)},onClick={more=false;action()},
                            trailingIcon=if(count>0) {{CountBadge(count)}} else null)
                    }
                }
            }
        }
        // In der seitlichen Leiste sind die Einstellungen ein eigener Eintrag
        if(showSettings) LabeledIconButton(LumaIcons.Settings,settingsLabel(),onSettings,dot=settingsDot())
    }
    if(below) Text(title.orEmpty(),Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp),style=MaterialTheme.typography.headlineSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
    }
    }
}

// Nach dem Systemdialog: nur dann gelten Folgeaktionen (Marken des Aussortierens, Bilanz, Entwurf löschen).
// Nach Prozessende fehlt pending; dann zählt die bestätigte, noch laufende Aktion selbst
/** Meldung zur letzten Aktion; ein noch sichtbares „Rückgängig“ der vorigen weicht, sonst träfe der Knopf das falsche Medium. */
internal suspend fun SnackbarHostState.showLatest(message: String, action: String? = null): SnackbarResult {
    currentSnackbarData?.takeIf { it.visuals.actionLabel != null }?.dismiss()
    return showSnackbar(message, action, duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long)
}

/** Bestätigt, aber nach einem Prozessende sind die übrigen Dateien einer mehrteiligen Anfrage oder die angekreuzten anderen Dateien nicht mehr bekannt. */
internal fun mediaActionCutShort(confirmed: Boolean, pendingKnown: Boolean, count: Int, others: Int = 0) = confirmed && !pendingKnown && (count > SYSTEM_REQUEST_LIMIT || others > 0)

internal fun mediaActionSucceeded(confirmed: Boolean, lastSucceeded: Boolean, pendingKnown: Boolean, running: Boolean) =
    confirmed && (lastSucceeded || !pendingKnown && running)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MediaGrid(media: List<GalleryMedia>, columns: Int, favorites: Set<String>, selection: Set<String>,
    onOpen: (GalleryMedia) -> Unit, onSelect: (GalleryMedia) -> Unit, onColumns: (Int) -> Unit, onSelection: (Set<String>) -> Unit, animate: Boolean = true, revision: Long = 0, groupByDay: Boolean = true, monthOverview: Boolean = true, gridState:androidx.compose.foundation.lazy.grid.LazyGridState?=null, tiles: TileStyle = TileStyle.STANDARD, videoLength: Boolean = true, pinch: Boolean = true, dragSelect: Boolean = true, scrubberAlways: Boolean = false) {
    val strings = appStrings()
    val extra = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 360).coerceAtLeast(0) / 180
    val shown = columns + extra
    // Gespeichert wird die Handy-Zahl (2–8); die Extra-Spalten breiter Bildschirme kommen nur in der Anzeige dazu
    val resize: (Int) -> Unit = { onColumns((it - extra).coerceIn(2, 8)) }
    val locale = strings.appLocale
    val timeZone=java.util.TimeZone.getDefault()
    // Über das Schließen der Vollansicht hinweg: sonst gruppierte jedes Zurück die ganze Bibliothek neu
    val groups = rememberMemo("grid.groups", media, groupByDay,timeZone.id) {
        if(groupByDay) dayGroups(media,timeZone) else mapOf("all" to media)
    }
    val fallbackGrid=androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val grid=gridState ?: fallbackGrid
    val scope = rememberCoroutineScope()
    // Zeitstempel je Listeneintrag (Überschriften und Kacheln) für die Scrollleiste mit Datum
    val stamps = rememberMemo("grid.stamps", groups, groupByDay) { groups.values.flatMap { group -> (if(groupByDay) listOf(group.first().timestamp) else emptyList()) + group.map { it.timestamp } } }
    // Monatsübersicht nur für diese Sitzung; Einstieg merkt sich den Monat der obersten sichtbaren Zeile
    var monthEntry by rememberSaveable { mutableStateOf<String?>(null) }
    val months = pinch && monthOverview && monthEntry != null
    BackHandler(months) { monthEntry = null }
    LaunchedEffect(pinch, monthOverview) { if (!pinch || !monthOverview) monthEntry = null }
    if (months) {
        val monthList = remember(media, timeZone.id) { monthTiles(media, timeZone) }
        val monthGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
        LaunchedEffect(Unit) {
            // Jahres-Überschriften mitzählen; beginnt der Monat ein Jahr, die Überschrift mit zeigen
            var position = 0; var year: Int? = null
            for (tile in monthList) {
                val opensYear = tile.year != year
                if (opensYear) { year = tile.year; position++ }
                if (tile.key == monthEntry) { monthGrid.scrollToItem(maxOf(0, if (opensYear) position - 1 else position)); break }
                position++
            }
        }
        MonthOverview(monthList, revision, monthGrid, onOpen = { key ->
            val start = monthStartIndices(groups, groupByDay, timeZone)[key] ?: 0
            monthEntry = null
            grid.requestScrollToItem(start)
        })
        return
    }
    val gestures = selectableGridGestures(grid, remember(media) { media.map { it.id } }, shown, selection, resize, onSelection, scope, maximumColumns = 8 + extra, pinch = pinch, dragSelect = dragSelect, startPadding = tiles.gap.dp,
        onPinchBeyond = if (!monthOverview) null else { { monthEntry = stamps.getOrNull(grid.firstVisibleItemIndex)?.let { monthKey(java.util.Calendar.getInstance(timeZone), it) } ?: UNKNOWN_MONTH } }).semantics {contentDescription=strings.getString(R.string.media_grid)}
    val scrubberShown = stamps.size>shown*12
    // Dauerhaft eingeblendeter Ziehgriff liegt rechts über den Überschriften: Anzahl und Auswahlkreis davon freihalten
    val headerEnd = if(scrubberAlways && scrubberShown) (48 - tiles.gap).coerceAtLeast(0).dp else 0.dp
    Box {
    LazyVerticalGrid(GridCells.Fixed(shown), state = grid, modifier = gestures, contentPadding = PaddingValues(tiles.gap.dp, 0.dp, tiles.gap.dp, 12.dp),
        horizontalArrangement = Arrangement.spacedBy(tiles.gap.dp), verticalArrangement = Arrangement.spacedBy(tiles.gap.dp)) {
        groups.forEach { (key, group) ->
            if(groupByDay) item(key = "date:$key", span = { GridItemSpan(maxLineSpan) }) {
                val ids=remember(group) {group.map {it.id}.toSet()}
                DaySelectionHeader(if(key=="unknown") strings.getString(R.string.date_unknown) else dayLabel(group.first().timestamp,locale),
                    ids,selection,onSelection,Modifier.padding(top=12.dp,bottom=4.dp).testTag("day_selection:$key"),end=headerEnd)
            }
            items(group, key = { it.id }) { item ->
                var thumbnailFailed by remember(item.uri, revision, item.dateModified) { mutableStateOf(false) }
                val tile = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
                // Ausgewählte Kacheln rücken leicht zurück, damit die Auswahl auch ohne Rahmen auffällt
                val inset by androidx.compose.animation.core.animateFloatAsState(if(item.id in selection) .86f else 1f, label="selected")
                // Ein Layer für Skalierung und Zuschnitt: getrennt ging beim Umsortieren der Zuschnitt verloren und Bilder ragten heraus
                val tileShape = RoundedCornerShape(if(item.id in selection) 14.dp else tiles.corner.dp)
                Box(Modifier.then(if(animate) Modifier.animateItem() else Modifier).aspectRatio(1f).graphicsLayer {scaleX=inset;scaleY=inset;shape=tileShape;clip=true}
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .onPlaced { tile[0] = it }
                    .clickable(onClick = { ViewerLaunch.bounds = tile[0]?.takeIf { it.isAttached }?.boundsInRoot(); onOpen(item) })
                    .semantics { selected = item.id in selection; onLongClick {onSelect(item);true} }) {
                    AsyncImage(albumThumbnailRequest(item, revision, animate),
                        item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { thumbnailFailed=true }, onSuccess={thumbnailFailed=false})
                    if (item.id in favorites) Icon(LumaIcons.Favorite, strings.getString(R.string.favorite), Modifier.align(Alignment.TopEnd).padding(8.dp).size(16.dp), tint = Color.White)
                    if(thumbnailFailed) Icon(if(item.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary, strings.getString(R.string.preview_unavailable), Modifier.align(Alignment.Center).size(36.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    if (item.isVideo && videoLength) Surface(Modifier.align(Alignment.BottomEnd).padding(5.dp), color = Color.Black.copy(alpha = .65f), shape = RoundedCornerShape(5.dp)) {
                        Text("▶ ${durationLabel(item.durationMs)}", Modifier.padding(4.dp), fontSize = 12.sp, color = Color.White)
                    }
                    if (item.id in selection) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha=.12f)).border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(14.dp)))
                    }
                    if(selection.isNotEmpty()) SelectionIndicator(if(item.id in selection) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off,Modifier.align(Alignment.TopStart).padding(8.dp),overMedia=true,animate=animate)
                }
            }
        }
    }
    if(scrubberShown) DateScrubber(grid,stamps,scrubberAlways,Modifier.align(Alignment.TopEnd))
    // Mitlaufendes Datum beim Scrollen (LazyGrid kennt keine festen Überschriften)
    if(groupByDay) {
        val current by remember(stamps) { derivedStateOf { stamps.getOrNull(grid.firstVisibleItemIndex)?.takeIf {grid.firstVisibleItemIndex>0} } }
        androidx.compose.animation.AnimatedVisibility(grid.isScrollInProgress && current!=null,Modifier.align(Alignment.TopCenter).padding(top=8.dp),
            enter=androidx.compose.animation.fadeIn(),exit=androidx.compose.animation.fadeOut()) {
            Surface(shape=RoundedCornerShape(50),color=MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha=.94f),shadowElevation=2.dp) {
                Text(current?.let {if(it==0L) strings.getString(R.string.date_unknown) else dayLabel(it,locale)}.orEmpty(),Modifier.padding(horizontal=14.dp,vertical=6.dp),style=MaterialTheme.typography.labelLarge)
            }
        }
    }
    }
}

// Ziehgriff am rechten Rand: springt durch die Bibliothek und zeigt dabei Monat und Jahr
@Composable
private fun DateScrubber(grid:androidx.compose.foundation.lazy.grid.LazyGridState,stamps:List<Long>,always:Boolean,modifier:Modifier) {
    val strings=appStrings()
    val scope=rememberCoroutineScope()
    val month=remember(strings.appLocale) {SimpleDateFormat("LLLL yyyy",strings.appLocale)}
    var dragging by remember {mutableStateOf(false)}
    var held by remember {mutableStateOf(false)}
    var fraction by remember {mutableFloatStateOf(0f)}
    val current by rememberUpdatedState(stamps)
    val shown=always || dragging || held || grid.isScrollInProgress
    // Bleibt nach dem Scrollen 3 s stehen, damit man ihn in Ruhe greifen kann; ein aufgelegter Finger hält ihn sichtbar
    val alpha by androidx.compose.animation.core.animateFloatAsState(if(shown) 1f else 0f,
        if(shown) androidx.compose.animation.core.tween(120) else androidx.compose.animation.core.tween(400,delayMillis=3000),label="scrubber")
    fun positionOf()=(grid.firstVisibleItemIndex.toFloat()/(current.size-1).coerceAtLeast(1)).coerceIn(0f,1f)
    BoxWithConstraints(modifier.fillMaxHeight().width(if(dragging) 240.dp else 48.dp)) {
        val track=constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val thumb=with(LocalDensity.current) {64.dp.toPx()}
        // Aktuelle Spurlänge lesen: die Kopfleiste ändert die Höhe während des Ziehens
        val span by rememberUpdatedState((track-thumb).coerceAtLeast(1f))
        val position=if(dragging) fraction else positionOf()
        val index=(position*(stamps.size-1)).toInt().coerceIn(0,stamps.lastIndex)
        Box(Modifier.align(Alignment.TopEnd).offset {androidx.compose.ui.unit.IntOffset(0,(position*(track-thumb)).toInt())}.graphicsLayer {this.alpha=alpha}
            // Unsichtbar fängt er keine Tipps ab; sichtbar lässt er sich über die ganze Höhe ziehen
            // Solange der Finger liegt, bleibt der Griff angemeldet: sonst bricht das Ausblenden eine begonnene Geste ab
            .then(if(alpha>0f || held) Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed=false)
                    held=true
                    try {
                        do {val event=awaitPointerEvent()} while(event.changes.any {it.pressed})
                    } finally {held=false}
                }
            }.pointerInput(Unit) {
                detectVerticalDragGestures(onDragStart={fraction=positionOf();dragging=true},onDragEnd={dragging=false},onDragCancel={dragging=false}) {change,amount->
                    change.consume()
                    fraction=(fraction+amount/span).coerceIn(0f,1f)
                    val target=(fraction*(current.size-1)).toInt()
                    scope.launch {grid.scrollToItem(target)}
                }
            } else Modifier).semantics {contentDescription=strings.getString(R.string.date_scrubber)},contentAlignment=Alignment.CenterEnd) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                if(dragging && stamps[index]>0L) Surface(shape=RoundedCornerShape(50),color=MaterialTheme.colorScheme.primaryContainer,shadowElevation=4.dp,modifier=Modifier.padding(end=8.dp)) {
                    Text(month.format(Date(stamps[index])),Modifier.padding(horizontal=14.dp,vertical=8.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onPrimaryContainer)
                }
                // Großer Greifbereich, schmale sichtbare Lasche
                Box(Modifier.size(width=48.dp,height=64.dp),contentAlignment=Alignment.CenterEnd) {
                    Surface(shape=RoundedCornerShape(topStart=24.dp,bottomStart=24.dp),color=MaterialTheme.colorScheme.primary,modifier=Modifier.size(width=if(dragging) 30.dp else 24.dp,height=48.dp)) {
                        Box(contentAlignment=Alignment.Center) {Icon(LumaIcons.ChevronDown,null,Modifier.size(16.dp).graphicsLayer {rotationZ=90f},tint=MaterialTheme.colorScheme.onPrimary)}
                    }
                }
            }
        }
    }
}

@Composable
internal fun Welcome(onAccess: () -> Unit, onImport: () -> Unit) {
    val strings = appStrings()
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(LumaIcons.PhotoLibrary, null, Modifier.padding(26.dp).size(42.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(24.dp))
        Text(strings.getString(R.string.welcome_title), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Text(strings.getString(R.string.welcome_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAccess, modifier = Modifier.fillMaxWidth()) { Text(strings.getString(R.string.allow_media_access)) }
        OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth()) { Text(strings.getString(R.string.choose_files)) }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, detail: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true, selected: Boolean? = null, destructive:Boolean=false) {
    val strings = appStrings()
    TextButton(onClick = onClick, enabled = enabled, shape=RoundedCornerShape(18.dp), colors=ButtonDefaults.textButtonColors(contentColor=if(destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface), modifier = Modifier.widthIn(min=64.dp,max=132.dp).semantics { selected?.let { stateDescription = strings.getString(if(it) R.string.favorite_is_saved else R.string.favorite_not_saved) } }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(23.dp))
            Spacer(Modifier.height(5.dp))
            Text(label, style=MaterialTheme.typography.labelMedium, maxLines=2, overflow=TextOverflow.Ellipsis, textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

fun durationLabel(ms: Long): String = "%d:%02d".format(Locale.ROOT, ms / 60000, (ms / 1000) % 60)

internal fun share(context: android.content.Context, media: List<GalleryMedia>) {
    val strings = de.luma.gallery.localization.localizedResources(context)
    if (media.isEmpty() || media.size > MEDIA_ACTION_LIMIT) return
    // Kopien ohne Standort entstehen im Hintergrund; schlägt das fehl, geht lieber nichts hinaus als das Original mit Standort
    if (de.luma.gallery.data.SharePrivacy.busy) return
    val scope = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycleScope ?: return
    de.luma.gallery.data.SharePrivacy.busy = true
    scope.launch { try {
    val uris = try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { de.luma.gallery.data.SharePrivacy.prepare(context, media) } }
        // Drehen beendet die Activity und damit die Vorbereitung: das ist kein Fehlschlag, nichts melden
        catch (e: Exception) { if (e is kotlinx.coroutines.CancellationException) throw e; android.widget.Toast.makeText(context, strings.getString(R.string.share_failed), android.widget.Toast.LENGTH_LONG).show(); return@launch }
    val mime = when {
        media.none { it.isVideo } -> "image/*"
        media.all { it.isVideo } -> "video/*"
        else -> "*/*"
    }
    val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = mime
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris.first())
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        clipData = android.content.ClipData.newUri(context.contentResolver, strings.getString(R.string.media), uris.first()).apply {
            uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
        }
    }
    runCatching { context.startActivity(Intent.createChooser(intent, strings.getString(R.string.share))) }
    } finally { de.luma.gallery.data.SharePrivacy.busy = false } }
}

// Fragt eine App nur nach Fotos oder nur nach Videos, startet die Auswahl dort und gibt nichts anderes zurück
internal fun pickFilter(mime: String) = when {
    mime.contains("image") == mime.contains("video") -> MediaFilter.ALL
    mime.contains("video") -> MediaFilter.VIDEOS
    else -> MediaFilter.PHOTOS
}
internal fun pickableFor(mime: String, item: GalleryMedia) = when (pickFilter(mime)) {
    MediaFilter.VIDEOS -> item.isVideo
    MediaFilter.PHOTOS -> !item.isVideo
    else -> true
}

// Tagesgruppen mit Schlüssel „yyyy-MM-dd“ (monthStartIndices nimmt davon 7 Zeichen). Formatiert wird nur beim Tageswechsel:
// sonst kostete jede neue Liste bei 100.000 Medien hunderte Millisekunden im Hauptthread
// Suchvorschläge: zuletzt gesucht, die sechs neuesten Monate, die sechs größten Ordner (läuft im Hintergrund, sortiert die ganze Bibliothek)
internal fun searchSuggestions(media: List<GalleryMedia>, locale: Locale, recent: List<String>): List<String> {
    val month = SimpleDateFormat("MMMM yyyy", locale)
    return (recent + media.sortedByDescending { it.timestamp }.asSequence().map { month.format(Date(it.timestamp)) }.distinct().take(6).toList() +
        media.groupingBy { it.album }.eachCount().entries.sortedByDescending { it.value }.take(6).map { it.key }).distinct()
}

// Bis die Suchtabelle der neuen Bibliothek fertig ist, die vorige weiter nutzen: sonst zeigte die Suche nach jedem Neuladen kurz die ganze Bibliothek.
// Nicht die aus der leeren Liste (sie kennt keine ID, jeder Treffer liefe über den Hauptthread) und nicht außerhalb der Suche (sie hielte die vorige Bibliothek im Speicher)
internal fun <T> interimSearchTable(previous: Triple<List<T>, java.util.Locale, Map<String, String>>?, fresh: Triple<List<T>, java.util.Locale, Map<String, String>>?,
                                    searching: Boolean, locale: java.util.Locale) =
    fresh ?: previous?.takeIf { searching && it.second == locale && it.first.isNotEmpty() }

internal fun dayGroups(media: List<GalleryMedia>, zone: java.util.TimeZone,
    keyOf: (Long) -> String = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = zone }.let { format -> { time: Long -> format.format(Date(time)) } }): Map<String, List<GalleryMedia>> {
    val calendar = java.util.Calendar.getInstance(zone)
    fun dayStart(time: Long, days: Int): Long {
        calendar.timeInMillis = time; if (days != 0) calendar.add(java.util.Calendar.DAY_OF_MONTH, days)
        listOf(java.util.Calendar.HOUR_OF_DAY, java.util.Calendar.MINUTE, java.util.Calendar.SECOND, java.util.Calendar.MILLISECOND).forEach { calendar.set(it, 0) }
        return calendar.timeInMillis
    }
    var start = Long.MAX_VALUE; var end = Long.MIN_VALUE; var key = ""
    return media.groupBy { item ->
        val time = item.timestamp
        if (time == 0L) "unknown"
        else { if (time < start || time >= end) { key = keyOf(time); start = dayStart(time, 0); end = dayStart(time, 1) }; key }
    }
}
