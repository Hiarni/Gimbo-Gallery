package de.luma.gallery

import de.luma.gallery.R
import de.luma.gallery.localization.ResourceFailure
import de.luma.gallery.localization.userMessage
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.luma.gallery.model.SourceReplacement
import de.luma.gallery.data.SourceProbe
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.data.SettingsRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import de.luma.gallery.localization.appLocale
import de.luma.gallery.data.GalleryRepository
import de.luma.gallery.data.VideoExporter
import de.luma.gallery.data.ProjectDatabase
import de.luma.gallery.data.ProjectRepository
import de.luma.gallery.data.TrashRepository
import de.luma.gallery.data.AlbumRepository
import de.luma.gallery.model.VirtualAlbum
import de.luma.gallery.model.TrashMedia
import de.luma.gallery.model.MediaAction
import de.luma.gallery.model.PendingMediaAction
import de.luma.gallery.model.SYSTEM_REQUEST_LIMIT
import de.luma.gallery.model.checkedMediaAction
import android.os.Build
import de.luma.gallery.model.AppSettings
import de.luma.gallery.model.orderedClips
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.PhotoRecipe
import de.luma.gallery.model.PhotoExportOptions
import de.luma.gallery.model.VideoRecipe
import de.luma.gallery.model.EditorProject
import de.luma.gallery.model.EditorSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class GalleryState(
    val media: List<GalleryMedia> = emptyList(),
    val libraryRevision: Long = 0,
    val thumbnailRevision: Long = 0,
    val favorites: Set<String> = emptySet(),
    val archived: Set<String> = emptySet(),
    val settings: AppSettings = AppSettings(),
    val exportOptions: PhotoExportOptions = PhotoExportOptions(),
    val settingsLoading: Boolean = false,
    val settingsReady: Boolean = true,
    val settingsError: String? = null,
    val loading: Boolean = true,
    val exporting: Boolean = false,
    val exportSnapshot: de.luma.gallery.data.ExportSnapshot = de.luma.gallery.data.ExportSnapshot(),
    val error: String? = null,
    val projects: List<EditorProject> = emptyList(),
    val projectsLoading: Boolean = true,
    val projectsError: String? = null,
    val editor: EditorSession? = null,
    val savingProject: Boolean = false,
    val backupReview: de.luma.gallery.data.BackupReview? = null,
    val backupBusy: Boolean = false,
    val archiveReview: de.luma.gallery.data.ArchiveReview? = null,
    val sourceReplacement: SourceReplacement? = null,
    val replacingSource: Boolean = false,
    val trash: List<TrashMedia> = emptyList(),
    val trashLoading: Boolean = false,
    val trashError: String? = null,
    val trashAccessLimited: Boolean = false,
    val pendingMediaAction: PendingMediaAction? = null,
    val albums: List<VirtualAlbum> = emptyList(),
    val albumsLoading: Boolean = true,
    val albumsError: String? = null,
    val savingAlbum: Boolean = false,
    val importedReferences:Set<String> = emptySet(),
    val removingImports:Boolean = false,
    val duplicateReport:de.luma.gallery.model.DuplicateReport? = null,
    val backupSnapshot:de.luma.gallery.data.BackupSnapshot = de.luma.gallery.data.BackupSnapshot(),
    val duplicateTask:de.luma.gallery.data.AnalysisTask? = null,
    val moodAnalysis:de.luma.gallery.data.AnalysisSnapshot = de.luma.gallery.data.AnalysisSnapshot(),
    val duplicateError:String? = null,
)

class GalleryViewModel @JvmOverloads constructor(application: Application,
    private val projectRepository: ProjectRepository = ProjectRepository(ProjectDatabase.get(application)),
    private val albumRepository: AlbumRepository = AlbumRepository(projectRepository.database),
    private val settingsRepository: SettingsRepository = SettingsRepository(application)) : AndroidViewModel(application) {
    var gallerySelection: Set<String> = emptySet()
    var galleryColumns: Int? = null
    var galleryDefaultColumns: Int? = null
    var albumColumns: Int? = null
    var albumDefaultColumns: Int? = null
    var handledReplaceEvent = de.luma.gallery.data.ExportController.state.value.event
    var handledTransferEvent = de.luma.gallery.data.TransferController.state.value.event
    internal var mediaRequest: de.luma.gallery.ui.MediaRequest? = null
    // Originale, die nach der Standort-Freigabe gelöscht werden: übersteht das Drehen während der Systemabfrage
    internal var vaultLocationPending: List<de.luma.gallery.data.VaultItem>? = null
    var vaultSources: List<GalleryMedia> = emptyList()
    // Offene Rückfrage „Sicherung ersetzen?“: übersteht das Drehen; die Schreibfreigabe der gewählten Datei gilt nur in diesem Prozess
    var backupReplace: Pair<Boolean, Uri>? = null
    var handledLegacyEvent = 0L
    val legacySender = MutableStateFlow<android.content.IntentSender?>(null)
    val legacyEvent = MutableStateFlow(0L)
    // Zählt hoch, wenn vor dem nächsten Schritt nachgesehen ist, was noch im Papierkorb liegt; im ViewModel, damit Drehen nichts abbricht
    val stepChecked = MutableStateFlow(0L)
    var handledStep = 0L
    var stepAllowed = true; private set
    private var libraryVisible = true
    var lastMediaActionSucceeded = false
        private set
    val launchRequest = MutableStateFlow<String?>(null)
    // Aus anderen Apps "In den Tresor" geteilt, wartet auf die Übernahme durch die Oberfläche
    val vaultIncoming = MutableStateFlow<List<android.net.Uri>>(emptyList())
    // Typ der Freigabe als Ersatz, falls der Anbieter einer Datei keinen nennt
    var vaultIncomingType: String? = null
    val external = MutableStateFlow<ExternalRequest?>(null)
    // Schon eingerichtete Anfrage: nach dem Drehen nicht noch einmal Auswahl, Editor oder Ansicht zurücksetzen
    var handledExternal: ExternalRequest? = null
    // Liste der offenen Ansicht (IDs): übersteht Drehen und Editor, null sobald die Ansicht zu ist
    var viewerIds: List<String>? = null
    // Hinweis aus einer Prüfung, die beim Drehen abbrach: der Abbruch kommt oft erst an, wenn die neue Oberfläche schon steht
    val interruptedNotice = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    // Suchtexte zur Bibliothek und Sprache, aus der sie gebaut wurden: übersteht Seitenwechsel und Drehen
    val sortedLibrary = de.luma.gallery.model.SortedLibrary()
    // Große Bibliotheken im Hintergrund sortieren, bevor die Oberfläche die neue Reihenfolge verlangt
    suspend fun prepareSort(settings: AppSettings, media: List<GalleryMedia> = state.value.media) {
        if (media.size > 5000) withContext(kotlinx.coroutines.Dispatchers.Default) { sortedLibrary.of(media, settings.sort, settings.newestFirst, de.luma.gallery.localization.localizedResources(getApplication()).appLocale) }
    }
    // Gewählte Sortierung, solange die Bibliothek dafür noch sortiert wird; der Dialog zeigt sie schon
    val sortChoice = MutableStateFlow<AppSettings?>(null)
    private var sortJob: Job? = null
    fun sortMedia(choice: AppSettings) {
        sortChoice.value = choice; sortJob?.cancel()
        sortJob = viewModelScope.launch {
            prepareSort(choice)
            // Nur die Felder des Dialogs: andere Einstellungen können sich inzwischen geändert haben
            settings(state.value.settings.copy(sort = choice.sort, newestFirst = choice.newestFirst, groupByDay = choice.groupByDay)); sortChoice.value = null
        }
    }
    var searchTable: Triple<List<GalleryMedia>, java.util.Locale, Map<String, String>>? = null
    // Pro ViewModel nur einmal: nach Prozessende neu, beim Drehen nicht noch einmal
    var requestHandled = false
    private val strings get() = de.luma.gallery.localization.localizedResources(getApplication<Application>())
    val repository = GalleryRepository(application, projectRepository.database)
    val trashRepository = TrashRepository(application)
    private val trashRetention = de.luma.gallery.data.TrashRetention(application)
    private var trashJob: Job? = null
    private var trashVisited = false
    private val projectMutex = Mutex()
    private val projectSources by lazy { de.luma.gallery.data.ProjectSourceProtection(getApplication(), projectRepository.database) }
    // In dieser Sitzung umgezogene Medien (alte → neueste ID): noch wartende Schreibvorgänge eines Editors bekommen damit die neue Adresse
    private var relocated = emptyMap<String, String>()
    private var movedEditor: Pair<String, String>? = null
    // Nur für diese eine Sitzung: in jeder anderen meint ein neu zugefügter Clip mit derselben Adresse das neue Video
    private var protectedEditor: Pair<String, Map<String, String>>? = null
    private fun relocate(session: EditorSession): EditorSession {
        val moved = relocated + protectedEditor?.takeIf { it.first == session.token }?.second.orEmpty()
        return if (moved.isEmpty()) session else projectSources.moved(session, moved) ?: session
    }
    // Ein Medium wird gerade überschrieben, Projekte zeigen seither auf die geschützte Kopie des Originals: der offene Editor auch
    private suspend fun followProtected(redirect: de.luma.gallery.data.Redirect) {
        val open = state.value.editor ?: return
        val main = open.source.uri.toString() in redirect.addresses
        // Ein Entwurf ohne Projekt gehört zum Medium selbst und wird nicht umgeleitet
        if (main && open.projectId == null) return
        // Schon einmal umgeleitet (gescheitertes Überschreiben): das Projekt behält diese Kennung, eine zweite Umleitung kommt nur dazu
        val previous = protectedEditor?.takeIf { it.first == open.token }?.second.orEmpty()
        val moved = redirect.addresses.associateWith { redirect.target } + (if (main) mapOf(open.source.id to redirect.target) else emptyMap()) + previous
        val fresh = projectSources.moved(open, moved) ?: return
        protectedEditor = open.token to moved
        // Das eigene Überschreiben: gelingt es, schließt der Editor. Scheitert es, bleibt er offen, und nur das Speichern geht zur neuen Kennung
        if (open.source.id != redirect.itemId) replaceEditor(open, fresh)
    }
    init { viewModelScope.launch { de.luma.gallery.data.ProjectSourceProtection.redirected.collect {
        try { projectMutex.withLock { followProtected(it) } }
        catch (error: Exception) { if (error is CancellationException) throw error; mutableMessages.emit(error.userMessage(strings, R.string.project_save_failed)) }
    } } }
    // Ein offener Editor schriebe sonst die alte Adresse zurück oder könnte sein Projekt nicht mehr speichern
    private suspend fun moveEditor(moved: Map<String, String>) {
        relocated = relocated.mapValues { moved[it.value] ?: it.value } + moved
        val open = state.value.editor ?: return
        replaceEditor(open, projectSources.moved(open, moved) ?: return)
    }
    private suspend fun replaceEditor(open: EditorSession, fresh: EditorSession) {
        movedEditor = open.token to fresh.token
        mutableState.update { it.copy(editor = fresh) }
        videoImport.update { if (it?.token == open.token) it.copy(token = fresh.token) else it }
        if (fresh.projectId != null) projectRepository.update(fresh.projectId, fresh.source, fresh.photo, fresh.video)
        else if (fresh.photo != null && fresh.photo != PhotoRecipe()) repository.saveRecipe(fresh.source.id, fresh.photo)
        else if (fresh.video != null && fresh.video != VideoRecipe(0, fresh.source.durationMs)) repository.saveVideoRecipe(fresh.source.id, fresh.video)
    }
    private val albumMutex = Mutex()
    private val mutableState = MutableStateFlow(GalleryState(settingsLoading = true, settingsReady = false))
    val state = mutableState.asStateFlow()
    private val mutableMessages = MutableSharedFlow<String>(extraBufferCapacity = 8, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST)
    val messages = mutableMessages.asSharedFlow()
    private var loadJob: Job? = null
    // Vor init: das erste Laden läuft schon im Konstruktor, ein späterer Anfangswert überschriebe den gemerkten Stand
    private var resumeKey = ""
    private var reloadQueued = false
    private var openProjectJob: Job? = null

    private data class PreferenceWrite(val appearance: AppSettings? = null, val export: PhotoExportOptions? = null)
    private val preferenceWrites = Channel<PreferenceWrite>(Channel.UNLIMITED)
    private var preferencePending = 0
    private var settingsJob: Job? = null

    private var libraryObserver: de.luma.gallery.data.LibraryObserver? = null
    init {
        // Widgets auch bei verdeckter Galerie: gelöscht, in den Papierkorb oder den Tresor verschoben soll nicht auf dem Startbildschirm bleiben
        libraryObserver = de.luma.gallery.data.LibraryObserver(application) { de.luma.gallery.widget.refreshWidgets(application); if (libraryVisible) refreshIfChanged(de.luma.gallery.ui.PermissionSetup.media(application)) }
        reloadSettings()
        viewModelScope.launch {
            val dates = de.luma.gallery.data.CaptureDates(application); val stopped = dates.interrupted()
            val recovery = dates.recover()
            (recovery.message ?: R.string.capture_date_original_waiting.takeIf { recovery.open } ?: R.string.capture_date_interrupted.takeIf { stopped })?.let { interruptedNotice.value = strings.getString(it) }
        }
        viewModelScope.launch {
            for (write in preferenceWrites) {
                try {
                    write.appearance?.let { settingsRepository.saveAppearance(it) }
                    write.export?.let { settingsRepository.saveExport(it) }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    mutableMessages.tryEmit(error.userMessage(strings, R.string.settings_save_failed))
                } finally { preferencePending-- }

                if (preferencePending == 0) {
                    try { val saved = settingsRepository.values.first()
                        mutableState.update { it.copy(settings = saved.appearance, exportOptions = saved.export) }
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        settingsReadFailed()
                    }
                }
            }
        }
        viewModelScope.launch {
            try { de.luma.gallery.data.TransferController.inspect(application) } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableMessages.tryEmit(error.userMessage(strings, R.string.file_action_failed))
            }
            try { de.luma.gallery.data.ExportController.inspect(application) } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableMessages.tryEmit(de.luma.gallery.exportFailure(error, strings))
            }
        }
        // Auch beim Start: eine Übertragung kann ohne offene App fertig geworden sein
        viewModelScope.launch {
            de.luma.gallery.data.TransferController.state.map { it.event }.distinctUntilChanged().collect {
                try { applyMovedDocuments() } catch (error: Exception) { if (error is CancellationException) throw error }
            }
        }
        viewModelScope.launch {
            var lastEvent = de.luma.gallery.data.ExportController.state.value.event
            de.luma.gallery.data.ExportController.state.collect { snapshot ->
                mutableState.update { it.copy(exporting = snapshot.running, exportSnapshot = snapshot) }
                if (snapshot.event != lastEvent) {
                    if(snapshot.overwriting && (snapshot.fileReplaced || !snapshot.interrupted && snapshot.completed==snapshot.total)) mutableState.update {it.copy(libraryRevision=it.libraryRevision+1,thumbnailRevision=it.thumbnailRevision+1)}
                    lastEvent = snapshot.event; snapshot.message?.let(mutableMessages::tryEmit); refresh() }
            }
        }
        viewModelScope.launch {state.collect {de.luma.gallery.data.SharePrivacy.stripLocation=it.settings.shareWithoutLocation;de.luma.gallery.data.SharePrivacy.maxEdge=it.settings.shareSize.edge}}
        viewModelScope.launch {
            var wasRunning:Boolean?=null
            de.luma.gallery.data.AnalysisController.observe(application,de.luma.gallery.data.AnalysisKind.DUPLICATES).collect {snapshot->
                val task=snapshot.task
                // Meldung nur beim Übergang laufend -> fertig, nicht beim ersten Laden eines alten Ergebnisses
                if(wasRunning==true && task?.active!=true && snapshot.report!=null && snapshot.error==null && task?.error==null)
                    mutableMessages.tryEmit(if(snapshot.report.groups.isEmpty()) strings.getString(R.string.duplicates_none) else strings.getString(R.string.duplicates_finished,strings.getQuantityString(R.plurals.duplicates_groups,snapshot.report.groups.size,snapshot.report.groups.size)))
                wasRunning=task?.active==true
                mutableState.update {it.copy(duplicateTask=task,duplicateReport=snapshot.report,duplicateError=snapshot.error ?: task?.error)}
            }
        }
        viewModelScope.launch {
            var wasRunning:Boolean?=null
            de.luma.gallery.data.AnalysisController.observe(application,de.luma.gallery.data.AnalysisKind.MOODS).collect {snapshot->
                if(wasRunning==true && snapshot.task?.active!=true && snapshot.moods!=null && snapshot.error==null && snapshot.task?.error==null) mutableMessages.tryEmit(strings.getString(R.string.moods_finished))
                wasRunning=snapshot.task?.active==true
                mutableState.update {it.copy(moodAnalysis=snapshot)}
            }
        }
        viewModelScope.launch {
            var lastEvent=de.luma.gallery.data.BackupController.state.value.event
            de.luma.gallery.data.BackupController.state.collect {snapshot->
                mutableState.update {it.copy(backupBusy=snapshot.running,backupSnapshot=snapshot,backupReview=snapshot.backup,archiveReview=snapshot.archive)}
                if(snapshot.event!=lastEvent) {lastEvent=snapshot.event;snapshot.message?.let(mutableMessages::tryEmit);refresh()}
            }
        }
        refresh()
        viewModelScope.launch {
            albumRepository.albums.catch {
                mutableState.update { state -> state.copy(albumsLoading = false, albumsError = strings.getString(R.string.album_load_failed)) }
            }.collect { albums -> mutableState.update { it.copy(albums = albums, albumsLoading = false, albumsError = null) } }
        }
        viewModelScope.launch {
            projectRepository.projects.catch {
                mutableState.update { state -> state.copy(projectsLoading = false, projectsError = strings.getString(R.string.project_load_failed)) }
            }.collect { projects -> mutableState.update { it.copy(projects = projects, projectsLoading = false, projectsError = null) } }
        }
    }

    fun refreshLocalizedErrors() {
        mutableState.update { it.copy(
            settingsError = it.settingsError?.let { strings.getString(R.string.settings_load_failed) },
            error = it.error?.let { strings.getString(R.string.media_load_failed) },
            projectsError = it.projectsError?.let { strings.getString(R.string.project_load_failed) },
            albumsError = it.albumsError?.let { strings.getString(R.string.album_load_failed) },
            trashError = it.trashError?.let { strings.getString(R.string.trash_load_failed) },
        ) }
    }

    fun createAlbum(name: String, ids: Set<String> = emptySet()) = albumWrite {
        albumRepository.create(name, ids)
        mutableMessages.emit(if (ids.isEmpty()) strings.getString(R.string.album_created) else strings.getString(R.string.album_created_with_media))
    }
    fun renameAlbum(id: String, name: String) = albumWrite { albumRepository.rename(id, name) }
    fun deleteAlbums(ids:Set<String>) = albumWrite {albumRepository.deleteMany(ids);mutableMessages.emit(strings.getString(R.string.album_removed))}
    fun deleteAlbum(id: String) = deleteAlbums(setOf(id))
    fun addToAlbum(id: String, ids: Set<String>) = albumWrite {
        val count = albumRepository.add(id, ids)
        mutableMessages.emit(if (count == 0) strings.getString(R.string.media_already_assigned) else strings.getQuantityString(R.plurals.album_media_added, count, count))
    }
    fun removeFromAlbum(id: String, ids: Set<String>) = albumWrite {
        albumRepository.remove(id, ids); mutableMessages.emit(strings.getString(R.string.assignment_removed))
    }
    private fun albumWrite(operation: suspend () -> Unit) {
        if (state.value.savingAlbum) return
        mutableState.update { it.copy(savingAlbum = true) }
        viewModelScope.launch {
            try { albumMutex.withLock { operation() } }
            catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableMessages.emit(error.userMessage(strings, R.string.album_save_storage_failed))
            } finally { mutableState.update { it.copy(savingAlbum = false) } }
        }
    }

    fun beginEditor(item: GalleryMedia) {
        openProjectJob?.cancel()
        mutableState.update { it.copy(editor = EditorSession(UUID.randomUUID().toString(), item,
            photo = if (item.isVideo) null else repository.loadRecipe(item.id),
            video = if (item.isVideo) repository.loadVideoRecipe(item) else null)) }
        state.value.editor?.video?.takeIf { it.extraClips.isNotEmpty() }?.let { recipe -> openProjectJob = viewModelScope.launch { reportMissingClips(recipe) } }
    }
    private suspend fun reportMissingClips(recipe: VideoRecipe) {
        val missing = recipe.extraClips.any { clip ->
            try { repository.checkSource(clip.source); false }
            catch (e: Exception) { if (e is CancellationException) throw e; true }
        }
        if (missing) mutableMessages.emit(strings.getString(R.string.video_missing_clip))
    }

    fun closeEditor() { openProjectJob?.cancel(); videoImportJob?.cancel(); videoImport.value = null; mutableState.update { it.copy(editor = null) } }

    /**
     * Clips, Musik und Bilder für den Videoeditor einlesen. Hier statt in der Oberfläche: aus der Cloud dauert es Sekunden, und Drehen bräche es sonst ab.
     * Der Editor übernimmt das Ergebnis in den dann aktuellen Stand und leert [videoImport].
     */
    internal val videoImport = MutableStateFlow<de.luma.gallery.model.VideoImport?>(null)
    private var videoImportJob: Job? = null
    internal fun importForVideo(token: String, uris: List<android.net.Uri>, read: suspend () -> de.luma.gallery.model.VideoImport) {
        videoImportJob?.cancel()
        videoImport.value = de.luma.gallery.model.VideoImport(token)
        videoImportJob = viewModelScope.launch {
            val grants = de.luma.gallery.data.VideoGrants
            val result = try { uris.forEach { grants.take(getApplication(), it) }; read() }
            catch (e: Exception) {
                if (e is CancellationException) throw e
                uris.forEach { grants.releaseIfUnused(getApplication(), it) }
                de.luma.gallery.model.VideoImport(token, error = e.userMessage(strings, R.string.video_import_failed))
            }
            videoImport.update { it?.let { current -> result.copy(token = current.token, running = false, uris = uris) } }
        }
    }

    // Der Editor konnte das Eingelesene nicht mehr unterbringen
    internal fun releaseImport(uris: List<android.net.Uri>) { viewModelScope.launch { uris.forEach { de.luma.gallery.data.VideoGrants.releaseIfUnused(getApplication(), it) } } }

    fun openProject(id: String) {
        openProjectJob?.cancel()
        openProjectJob = viewModelScope.launch {
            try {
                val project = projectMutex.withLock { projectRepository.find(id) } ?: error(strings.getString(R.string.project_not_found))
                if (project.video != null) {
                    if (project.video.includeSource) repository.checkSource(project.source)
                    reportMissingClips(project.video)
                }
                else repository.checkSource(project.source)
                // Die Prüfung dauert bei Cloud-Dateien: inzwischen kann ein Überschreiben das Projekt umgeleitet haben
                projectMutex.withLock {
                    val now = projectRepository.find(id) ?: error(strings.getString(R.string.project_not_found))
                    mutableState.update { it.copy(editor = EditorSession(UUID.randomUUID().toString(), now.source, now.id, now.photo, now.video)) }
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableMessages.emit(if (error is ResourceFailure && error.messageRes == R.string.source_in_trash)
                    strings.getString(R.string.restore_project_source)
                    else strings.getString(R.string.project_source_unavailable))
            }
        }
    }

    fun photoDraft(session: EditorSession, recipe: PhotoRecipe) {
        mutableState.update { if (it.editor?.token == session.token) it.copy(editor = it.editor.copy(photo = recipe)) else it }
        if (session.projectId == null) repository.saveRecipe(session.source.id, recipe)
        else projectWrite { relocate(session.copy(photo = recipe)).let { projectRepository.update(session.projectId, it.source, photo = it.photo) } }
    }

    fun videoDraft(given: EditorSession, recipe: VideoRecipe) {
        // Inzwischen als Projekt gesichert: der neue Stand gehört dorthin, auch wenn der Aufrufer es noch nicht weiß
        val session = state.value.editor?.takeIf { it.token == given.token } ?: given
        if (!recipe.isValid(session.source.durationMs)) return
        mutableState.update { if (it.editor?.token == session.token) it.copy(editor = it.editor.copy(video = recipe)) else it }
        if (session.projectId == null) repository.saveVideoRecipe(session.source.id, recipe)
        else projectWrite { relocate(session.copy(video = recipe)).let { projectRepository.update(session.projectId, it.source, video = it.video) } }
    }

    fun saveProject(name: String, asCopy: Boolean, photo: PhotoRecipe? = null, video: VideoRecipe? = null) {
        val session = state.value.editor ?: return
        if (state.value.savingProject) return
        mutableState.update { it.copy(savingProject = true) }
        projectWrite {
            try {
                val now = relocate(session.copy(photo = photo, video = video))
                val id = projectRepository.save(now.source, name, now.photo, now.video, if (asCopy) null else session.projectId)
                mutableState.update { current -> if (current.editor != null && (current.editor.token == session.token || movedEditor == session.token to current.editor.token)) current.copy(editor = current.editor.copy(projectId = id)) else current }
                mutableMessages.emit(strings.getString(R.string.project_saved))
            } finally { mutableState.update { it.copy(savingProject = false) } }
        }
    }

    // Nach Prozessende im Dateiwähler lädt die Bibliothek noch (leere Liste): erst warten, sonst entstünde ein leeres Archiv, das als Sicherung gilt
    fun saveMediaArchive(uri:Uri) = backupTask {
        val library=state.first {!it.loading}
        requireMessage(library.error==null,R.string.media_load_failed)
        requireMessage(library.media.isNotEmpty() || de.luma.gallery.ui.PermissionSetup.anyMedia(getApplication()),R.string.cloud_access_missing)
        de.luma.gallery.data.BackupController.start(getApplication(),de.luma.gallery.data.BackupOperation.ARCHIVE_WRITE,uri,library.media)
    }
    fun readMediaArchive(uri:Uri) = backupTask {de.luma.gallery.data.BackupController.start(getApplication(),de.luma.gallery.data.BackupOperation.ARCHIVE_READ,uri)}
    // Nach Prozessende im Ordnerwähler ist die Prüfung noch nicht geladen: erst aus dem Journal holen, statt die Wahl zu verwerfen
    private suspend fun pendingReview() = de.luma.gallery.data.BackupController.let { it.recover(getApplication()); it.state.value }
    fun restoreMediaArchive(tree:Uri) = backupTask {
        val review=state.value.archiveReview ?: pendingReview().archive ?: return@backupTask
        de.luma.gallery.data.BackupController.start(getApplication(),de.luma.gallery.data.BackupOperation.ARCHIVE_RESTORE,tree,archive=review)
    }
    fun saveBackup(uri:Uri) = backupTask {de.luma.gallery.data.BackupController.start(getApplication(),de.luma.gallery.data.BackupOperation.PROJECT_WRITE,uri)}
    fun readBackup(uri:Uri) = backupTask {de.luma.gallery.data.BackupController.start(getApplication(),de.luma.gallery.data.BackupOperation.PROJECT_READ,uri)}
    fun dismissBackup() = backupTask {de.luma.gallery.data.BackupController.dismiss(getApplication())}
    fun restoreBackup() = backupTask {
        val review=state.value.backupReview ?: pendingReview().backup ?: return@backupTask
        de.luma.gallery.data.BackupController.start(getApplication(),de.luma.gallery.data.BackupOperation.PROJECT_RESTORE,review=review)
    }
    fun cancelBackup() {de.luma.gallery.data.BackupController.pause(getApplication())}
    fun resumeBackup() = backupTask {de.luma.gallery.data.BackupController.resume(getApplication())}
    private fun backupTask(block:suspend ()->Unit)=viewModelScope.launch {
        try {block()} catch(error:Exception) {if(error is CancellationException) throw error;mutableMessages.emit(error.userMessage(strings,R.string.backup_failed))}
    }

    fun prepareSourceReplacement(id: String, uri: Uri) = viewModelScope.launch {
        if (state.value.replacingSource) return@launch
        mutableState.update { it.copy(replacingSource = true, sourceReplacement = null) }
        try {
            val project = projectMutex.withLock { projectRepository.find(id) } ?: error("missing")
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val (source, dimensions, old) = try {
                val source = repository.inspectSource(uri)
                requireMessage(source.isVideo == project.source.isVideo, R.string.source_wrong_kind)
                project.video?.let { requireMessage(it.isValid(source.durationMs), R.string.source_too_short) }
                val dimensions = SourceProbe.inspect(getApplication(), source)
                val old = runCatching { SourceProbe.inspect(getApplication(), project.source) }.getOrElse { error ->
                    if (error is CancellationException) throw error; null }
                Triple(source, dimensions, old)
            } catch (error: Exception) { if (error !is CancellationException && uri != project.source.uri) repository.releaseUnused(uri); throw error }
            mutableState.update { it.copy(sourceReplacement = SourceReplacement(project, source, old, dimensions)) }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableMessages.emit(error.userMessage(strings, R.string.source_replace_failed))
        } finally { mutableState.update { it.copy(replacingSource = false) } }
    }
    fun cancelSourceReplacement() {
        val review = state.value.sourceReplacement
        mutableState.update { it.copy(sourceReplacement = null) }
        if (review != null && review.source.uri != review.project.source.uri) viewModelScope.launch { runCatching { repository.releaseUnused(review.source.uri) } }
    }
    fun confirmSourceReplacement() {
        val review = state.value.sourceReplacement ?: return
        if (state.value.replacingSource) return
        mutableState.update { it.copy(replacingSource = true) }
        projectWrite {
            try {
                val fresh = repository.inspectSource(review.source.uri)
                requireMessage(fresh.copy(album = review.source.album) == review.source && SourceProbe.inspect(getApplication(), fresh) == review.replacementInfo, R.string.source_review_changed)
                projectRepository.replaceSource(review.project, fresh)
                mutableState.update { current -> current.copy(sourceReplacement = null,
                    editor = current.editor?.let { if (it.projectId == review.project.id)
                        it.copy(token = UUID.randomUUID().toString(), source = review.source) else it }) }
                mutableMessages.emit(strings.getString(R.string.source_replaced))
            } finally { mutableState.update { it.copy(replacingSource = false, sourceReplacement = null) } }
        }
    }

    fun renameProject(id: String, name: String) = projectWrite { projectRepository.rename(id, name) }
    fun deleteProject(id: String) = projectWrite { projectRepository.delete(id); mutableMessages.emit(strings.getString(R.string.project_removed)) }

    private fun projectWrite(operation: suspend () -> Unit) = viewModelScope.launch {
        try { projectMutex.withLock { operation() } }
        catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableMessages.emit(error.userMessage(strings, R.string.project_save_failed))
        }
    }

    fun refresh() = reloadLibrary()
    // Stand der Mediathek und des Zugriffs; jeder Ladevorgang merkt ihn sich zu Beginn, Android 10 kennt keinen Stand (null)
    // Je eingehängtem Speicher dessen Generation: eine ausgeworfene oder eingesteckte SD-Karte ändert sonst keine Zahl
    private fun libraryKey(access: Boolean): String? {
        // Eingeschränkter Zugriff: eine in den Einstellungen geänderte Auswahl ändert keine Generation; die Liste ist klein, also immer neu laden
        if (android.os.Build.VERSION.SDK_INT < 30 || !access) return null
        val app = getApplication<Application>()
        val volumes = runCatching { android.provider.MediaStore.getExternalVolumeNames(app).sorted() }.getOrNull() ?: return null
        val parts = volumes.map { volume -> "$volume=" + (runCatching { android.provider.MediaStore.getGeneration(app, volume) }.getOrNull() ?: return null) }
        return parts.joinToString(",") + ":$access"
    }
    // Beim Zurückkehren oder nach einer Änderungsmeldung nur neu laden, wenn sich die Mediathek oder der Zugriff seit dem letzten Laden geändert hat
    // Beim ersten Zugriff laden Favoriten, Archiv und Importe ihre Einstellungsdateien von der Platte: das im Hintergrund,
    // danach liegen sie im Speicher und dürfen im Hauptthread gelesen werden (dort, wo auch Markieren schreibt)
    private suspend fun loadMarks() = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.favorites(); repository.archived(); repository.importedReferences() }
    fun refreshIfChanged(access: Boolean) {
        // Markierungen einer anderen Instanz übernehmen
        if (loadJob != null) viewModelScope.launch { loadMarks()
            repository.favorites().let { f -> repository.archived().let { a -> if (f != state.value.favorites || a != state.value.archived) mutableState.update { it.copy(favorites = f, archived = a) } } } }
        val key = libraryKey(access)
        if (key != null && key == resumeKey) return
        reloadLibrary()
    }
    fun libraryVisible(visible: Boolean) { libraryVisible = visible }

    private fun reloadLibrary() {
        if (trashVisited) refreshTrash()
        if (loadJob?.isActive == true) { reloadQueued = true; return }
        loadJob = viewModelScope.launch {
            do {
                reloadQueued = false
                resumeKey = libraryKey(de.luma.gallery.ui.PermissionSetup.media(getApplication())).orEmpty()
                mutableState.update { it.copy(loading = true, error = null) }
                try {
                    val library = repository.loadLibrary()
                    loadMarks()
                    // Gleiche Liste behalten: sonst rechnen alle remember(state.media) bei jedem Neuladen neu.
                    // Der Vergleich von 100.000 Einträgen läuft im Hintergrund, nicht im Hauptthread
                    val previous = state.value.media
                    val unchanged = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { library == previous }
                    if (!unchanged) prepareSort(state.value.settings, library)
                    mutableState.update { val same = unchanged && it.media === previous; it.copy(media = if(same) it.media else library, importedReferences=repository.importedReferences(), favorites = repository.favorites(), archived = repository.archived(),loading = false, libraryRevision = it.libraryRevision + if(same) 0 else 1) }
                    // Neue Liste: die Suchtabelle der alten hielte sonst die ganze vorige Bibliothek im Speicher
                    // Eigener Auftrag: als Teil des Ladens ginge ein Neuladen während des Aufräumens verloren. Auch nach dem ersten Laden,
                    // sonst blieben Kacheln liegen, wenn inzwischen alles gelöscht oder der Zugriff entzogen ist
                    if (!unchanged || previous.isEmpty()) viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { de.luma.gallery.data.TileCache.of(getApplication())
                        .keepOnly(library.mapTo(HashSet(), de.luma.gallery.data.TileCache::key)) }
                    if (state.value.media !== previous) { searchTable = null; sortedLibrary.keepOnly(state.value.media) }
                    forgetMissingAssignments(library)
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    // Importe, Favoriten und Archiv hängen nicht am MediaStore: auch bei gescheitertem Laden anzeigen
                    loadMarks()
                    mutableState.update { it.copy(loading = false, error = strings.getString(R.string.media_load_failed), importedReferences = repository.importedReferences(),
                        favorites = repository.favorites(), archived = repository.archived()) }
                }
            } while (reloadQueued)
        }
    }

    // Albumzuordnungen und Bearbeitungsentwürfe gelöschter Medien aufräumen; ein Fehler dabei stört das Laden nicht.
    // Beide in einem Aufruf von longMissing: die Wartezeit-Datei kennt nur die zuletzt übergebenen Kennungen
    private fun forgetMissingAssignments(library: List<GalleryMedia>) = viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
        try { if (repository.canForgetMissing(library)) albumMutex.withLock {
            val known = HashSet<String>(library.size * 2).apply { library.forEach { add(it.id); add(it.uri.toString()) } }
            val drafts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.draftIds() }.filterTo(HashSet()) { it !in known }
            // Favoriten und Archiv gelöschter Medien mit derselben Wartezeit vergessen, sonst wachsen die Listen ohne Ende
            val marks = (repository.favorites() + repository.archived()).filterTo(HashSet()) { it !in known }
            val dates = de.luma.gallery.data.MovedDates(getApplication())
            val dated = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dates.all().keys }.filterTo(HashSet()) { it !in known }
            var due = emptySet<String>()
            albumRepository.forgetMissing(library) { ids -> repository.longMissing(ids + drafts + marks + dated).also { due = it } }
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.clearDrafts(due.filter { it in drafts }); dates.record(emptyMap(), due.filterTo(HashSet()) { it in dated }) }
            if (due.any { it in marks }) {
                val favorites = repository.favorites() - due; val archived = repository.archived() - due
                repository.saveFavorites(favorites); repository.saveArchived(archived)
                mutableState.update { it.copy(favorites = favorites, archived = archived) }
            }
        } }
        catch (error: Exception) { if (error is CancellationException) throw error }
    }

    fun refreshTrash() {
        trashVisited = true
        if (Build.VERSION.SDK_INT < 30) return
        trashJob?.cancel()
        trashJob = viewModelScope.launch {
            mutableState.update { it.copy(trashLoading = true, trashError = null) }
            try {
                val snapshot = trashRepository.load()
                mutableState.update { it.copy(trash = snapshot.items, trashLoading = false,
                    trashAccessLimited = snapshot.accessLimited) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(trashLoading = false, trashError = strings.getString(R.string.trash_load_failed)) }
            }
        }
    }

    // Android 10 löscht einzeln: was vor einem Abbruch schon gelöscht ist, behandelt die Oberfläche als erledigt (Alben, Favoriten, Verschieben)
    // ID → Größe, damit die Bilanz beim Aussortieren nur zählt, was wirklich weg ist
    var legacyDeleted: Map<String, Long> = emptyMap(); private set
    fun startLegacyDelete(items: List<GalleryMedia>): Boolean {
        if (!mediaActionAllowed()) return false
        legacyDeleted = emptyMap()
        mutableState.update {it.copy(pendingMediaAction=checkedMediaAction(MediaAction.DELETE,items))}
        runLegacyDelete(); return true
    }
    fun continueLegacyDelete(granted: Boolean) {
        if (granted) runLegacyDelete() else {completeMediaAction(false);legacyEvent.update {it+1}}
    }
    fun legacyLaunchFailed() {completeMediaAction(false,launchFailed=true);legacyEvent.update {it+1}}
    private fun runLegacyDelete() = viewModelScope.launch {
        val sender=deleteLegacyNext()
        if(sender!=null) legacySender.value=sender else legacyEvent.update {it+1}
    }
    private fun mediaActionAllowed(): Boolean {
        if (state.value.pendingMediaAction == null && !state.value.exporting) return true
        mutableMessages.tryEmit(strings.getString(if(state.value.exporting) R.string.media_action_wait_export else R.string.system_confirmation_busy)); return false
    }
    internal suspend fun deleteLegacyNext(): android.content.IntentSender? {
        check(Build.VERSION.SDK_INT==29)
        try {
            while(state.value.pendingMediaAction?.items?.isNotEmpty()==true) {
                val pending=state.value.pendingMediaAction!!
                val item=pending.items.first()
                try {
                    val removed=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {getApplication<Application>().contentResolver.delete(item.uri,null,null)}
                    requireMessage(removed>0,R.string.system_action_unavailable)
                    legacyDeleted = legacyDeleted + (item.id to item.size)
                    mutableState.update {it.copy(pendingMediaAction=pending.copy(items=pending.items.drop(1)))}
                } catch(e:android.app.RecoverableSecurityException) {return e.userAction.actionIntent.intentSender}
            }
            completeMediaAction(true)
        } catch(e:Exception) {
            if(e is CancellationException) throw e
            completeMediaAction(false);mutableMessages.emit(e.userMessage(strings,R.string.system_action_unavailable))
        }
        return null
    }
    // Android nimmt höchstens SYSTEM_REQUEST_LIMIT Medien je Anfrage: mehr läuft in mehreren Schritten, actionDone zählt die bestätigten
    private var actionDone = 0
    private var actionFromTrash = false
    // Was die letzte Aktion wirklich erledigt hat; weniger als angefragt, wenn ein späterer Schritt abgelehnt wurde
    var lastActionItems: List<GalleryMedia> = emptyList(); private set
    suspend fun stillTrashed(items: List<GalleryMedia>) = trashRepository.stillTrashed(items)
    fun prepareMediaAction(action: MediaAction, items: List<GalleryMedia>, trashed: Boolean = false): android.content.IntentSender? {
        if (!mediaActionAllowed()) return null
        actionDone = 0; actionFromTrash = trashed && action == MediaAction.DELETE
        return try {
            val pending = checkedMediaAction(action, items)
            val sender = trashRepository.request(action, pending.items.take(SYSTEM_REQUEST_LIMIT))
            if (pending.action == MediaAction.TRASH && state.value.settings.trashDays > 0) trashRetention.record(pending.items, state.value.settings.trashDays)
            mutableState.update { it.copy(pendingMediaAction = pending) }
            sender
        } catch (error: Exception) {
            mutableMessages.tryEmit(error.userMessage(strings, R.string.system_action_unavailable))
            null
        }
    }

    /** Zwischen zwei Android-Fragen kann eine andere App etwas zurückholen: den Rest neu prüfen, dann meldet [stepChecked]. false, wenn nichts zu prüfen ist. */
    fun recheckRest(confirmed: Boolean): Boolean {
        val pending = state.value.pendingMediaAction
        val asked = actionDone + SYSTEM_REQUEST_LIMIT
        if (!confirmed || !actionFromTrash || pending == null || asked >= pending.items.size) return false
        viewModelScope.launch {
            stepAllowed = try {
                val rest = stillTrashed(pending.items.drop(asked))
                mutableState.update { it.copy(pendingMediaAction = pending.copy(items = pending.items.take(asked) + rest)) }
                true
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                // Ohne Antwort endet es hier wie bei einer Ablehnung: das Bestätigte zählt, der Rest bleibt
                actionDone = asked; false
            }
            stepChecked.update { it + 1 }
        }
        return true
    }

    /** Antwort auf eine Android-Anfrage; liefert die nächste, solange noch Medien übrig sind. */
    fun confirmMediaAction(confirmed: Boolean): android.content.IntentSender? {
        val pending = state.value.pendingMediaAction
        if (!confirmed || pending == null || actionDone + SYSTEM_REQUEST_LIMIT >= pending.items.size) { completeMediaAction(confirmed); return null }
        actionDone += SYSTEM_REQUEST_LIMIT
        return try { trashRepository.request(pending.action, pending.items.drop(actionDone).take(SYSTEM_REQUEST_LIMIT)) }
            catch (_: Exception) { completeMediaAction(success = false, launchFailed = true); null }
    }

    fun completeMediaAction(success: Boolean, launchFailed: Boolean = false) {
        val pending = state.value.pendingMediaAction
        val done = if (success) pending?.items.orEmpty() else pending?.items.orEmpty().take(actionDone)
        actionDone = 0; lastActionItems = done
        lastMediaActionSucceeded = pending != null && (success || done.isNotEmpty())
        // Zurückgeholtes und Gelöschtes sofort aus dem Papierkorb nehmen: bis zum Neuladen träfe „Leeren“ sonst eben gerettete Fotos
        val left = if (done.isEmpty() || pending?.action == MediaAction.TRASH) emptySet() else done.mapTo(HashSet()) { it.id }
        mutableState.update { it.copy(pendingMediaAction = null, trash = if (left.isEmpty()) it.trash else it.trash.filter { entry -> entry.media.id !in left }) }
        if(pending!=null) {
            if(done.isNotEmpty()) {
                if(pending.action==MediaAction.TRASH && state.value.settings.trashDays>0) trashRetention.record(done,state.value.settings.trashDays)
                else trashRetention.forget(done)
            }
            if(pending.action==MediaAction.TRASH && done.size<pending.items.size) trashRetention.forget(pending.items.drop(done.size))
        }
        // Eigener Auftrag: „Öffnen mit“ schließt sich nach dem Löschen und bricht das Neuladen samt Aufräumen ab
        val gone = legacyDeleted.keys + if (pending?.action == MediaAction.TRASH || pending?.action == MediaAction.DELETE) done.map { it.id } else emptyList()
        if (gone.isNotEmpty()) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            de.luma.gallery.data.TileCache.of(getApplication()).remove(gone.mapTo(HashSet()) { it.substringAfterLast('/') })
        }
        refresh()
        if (launchFailed) mutableMessages.tryEmit(strings.getString(R.string.android_confirmation_failed))
        // Was geklappt hat, meldet die Oberfläche selbst: mit Anzahl, Größe und „Rückgängig“
        else if (pending != null && !lastMediaActionSucceeded && legacyDeleted.isEmpty()) mutableMessages.tryEmit(strings.getString(R.string.action_canceled))
    }

    // „Dateien“: andere Dateien, die nach dem Papierkorb-Schritt endgültig gelöscht werden sollen (eigenes Häkchen in der Rückfrage)
    internal var folderOthers: List<de.luma.gallery.data.DocumentEntry> = emptyList()
    // Zählt hoch, wenn sich der Inhalt eines Ordners geändert hat, damit „Dateien“ neu liest
    val filesChanged = MutableStateFlow(0L)
    fun finishFolderDelete(success: Boolean) {
        val others = folderOthers; folderOthers = emptyList()
        if (!success || others.isEmpty()) { filesChanged.update { it + 1 }; return }
        viewModelScope.launch {
            try {
                val removed = de.luma.gallery.data.DeletePlanner(getApplication()).deleteOthers(others); val kept = others.size - removed
                mutableMessages.emit(listOfNotNull(if (removed > 0) strings.getQuantityString(R.plurals.folder_others_deleted, removed, removed) else null,
                    if (kept > 0) strings.getQuantityString(R.plurals.folder_others_failed, kept, kept) else null).joinToString("\n"))
            } finally { filesChanged.update { it + 1 } }
        }
    }

    fun reloadSettings() {
        settingsJob?.cancel()
        mutableState.update { it.copy(settingsLoading = true, settingsError = null) }
        settingsJob = viewModelScope.launch {
            settingsRepository.values.catch { error ->
                if (error is CancellationException) throw error
                settingsReadFailed()
            }.collect { saved ->
                mutableState.update { if (preferencePending == 0) it.copy(settings = saved.appearance, exportOptions = saved.export,
                    settingsLoading = false, settingsReady = true, settingsError = null)
                    else it.copy(settingsLoading = false, settingsReady = true, settingsError = null) }
            }
        }
    }

    private fun settingsReadFailed() { mutableState.update { it.copy(settingsLoading = false, settingsReady = false,
        settingsError = strings.getString(R.string.settings_load_failed)) } }

    fun settings(settings: AppSettings) {
        if (!state.value.settingsReady) return
        preferencePending++
        mutableState.update { it.copy(settings = settings) }
        preferenceWrites.trySend(PreferenceWrite(appearance = settings))
    }

    // Vom gespeicherten Stand ausgehen: eine zweite Instanz („Öffnen mit“ in fremder App) kann ihn inzwischen geändert haben
    fun archive(ids: Set<String>, archived: Boolean) {
        val stored = repository.archived(); val value = if(archived) stored + ids else stored - ids
        repository.saveArchived(value); mutableState.update { it.copy(archived = value) }
    }
    fun favoriteAll(ids: Set<String>) {
        val stored = repository.favorites(); val value = if(ids.all { it in stored }) stored - ids else stored + ids
        repository.saveFavorites(value); mutableState.update { it.copy(favorites=value) }
    }
    // Bilanz des Aussortierens; ein Schreibfehler darf das bestätigte Löschen nicht trüben
    fun recordReview(bytes: Long, count: Int) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { de.luma.gallery.data.ReviewStats(getApplication<Application>()).record(System.currentTimeMillis(), bytes, count) }
        }
    }
    // Nur hinzufügen, gegen den gespeicherten Stand: nach einem Prozessende ist der geladene noch leer, und favoriteAll schaltet um
    fun addFavorites(ids: Set<String>) {
        if (ids.isEmpty()) return
        val value = repository.favorites() + ids
        repository.saveFavorites(value); mutableState.update { it.copy(favorites = value) }
    }
    val moveFinishing = MutableStateFlow(false)
    // deleted: Originale, die wirklich weg sind; nur deren Markierungen ziehen auf die Kopie um
    fun finishMove(deleted: Set<String> = emptySet()) {
        if (moveFinishing.value) return
        moveFinishing.value = true
        viewModelScope.launch {
            try {
                runCatching {
                    val moved = de.luma.gallery.data.SelectionTransfer(getApplication()).movedIds(deleted)
                    // Das Neuladen nach dem Löschen lief schon, bevor das alte Datum der Kopien gemerkt war
                    if (moved.isNotEmpty()) refresh()
                    // Das Journal ist gleich weg: vorher merken, sonst gingen die Zuordnungen verloren, wenn das Umschreiben scheitert
                    val store = de.luma.gallery.data.MovedMedia(getApplication<Application>())
                    withContext(kotlinx.coroutines.Dispatchers.IO) { store.record(moved) }
                    remapMoved(moved); store.done(moved)
                }
                    .onFailure { if (it is CancellationException) throw it }
                de.luma.gallery.data.TransferController.finishMove(getApplication())
            }
            catch (e: Exception) { if (e is CancellationException) throw e; mutableMessages.emit(e.userMessage(strings, R.string.file_action_failed)) }
            finally { moveFinishing.value = false }
        }
    }
    fun startSelectionTransfer(items: List<GalleryMedia>, target: Uri, move: Boolean) = viewModelScope.launch {
        try { de.luma.gallery.data.TransferController.startSelection(getApplication(),items,target,move) }
        catch(e: Exception) { if(e is CancellationException) throw e; mutableMessages.emit(e.userMessage(strings,R.string.file_action_failed)) }
    }
    fun favorite(id: String) = favoriteAll(setOf(id))

    /** sender: Android 10 will die Freigabe für die nächste Datei. */
    data class DateTask(val done: Int, val total: Int, val failed: Int = 0, val sender: android.content.IntentSender? = null)
    val dateTask = MutableStateFlow<DateTask?>(null)
    private var dateQueue: List<Pair<GalleryMedia, Long>> = emptyList()
    fun setCaptureDates(values: Map<GalleryMedia, Long>) {
        if (values.isEmpty()) return
        // Läuft schon ein Stapel: hinten anhängen
        dateTask.value?.let { dateQueue += values.toList(); dateTask.value = it.copy(total = it.total + values.size); return }
        dateQueue = values.toList(); dateTask.value = DateTask(0, values.size); runCaptureDates()
    }
    // Beim Drehen nicht noch einmal fragen
    fun captureDateAsked() { dateTask.update { it?.copy(sender = null) } }
    fun continueCaptureDates(granted: Boolean) {
        val task = dateTask.value ?: return
        // Abgelehnt: nur diese Datei auslassen, die übrigen fragen selbst
        if (!granted) dateQueue = dateQueue.drop(1)
        dateTask.value = task.copy(done = task.done + if (granted) 0 else 1, failed = task.failed + if (granted) 0 else 1, sender = null); runCaptureDates()
    }
    private fun runCaptureDates() = viewModelScope.launch {
        val dates = de.luma.gallery.data.CaptureDates(getApplication()); dates.begin()
        while (dateQueue.isNotEmpty()) {
            val (item, millis) = dateQueue.first(); var failed = 0
            try { dates.set(item, millis) }
            catch (error: Exception) {
                if (error is CancellationException) throw error
                if (error is android.app.RecoverableSecurityException) { dateTask.update { it?.copy(sender = error.userAction.actionIntent.intentSender) }; return@launch }
                failed = 1
            }
            dateQueue = dateQueue.drop(1); dateTask.update { it?.copy(done = it.done + 1, failed = it.failed + failed) }
        }
        val task = dateTask.value ?: return@launch
        dateTask.value = null
        // Ließ sich eine Datei nicht einmal zurückschreiben, gleich noch einmal versuchen statt erst beim nächsten Start
        val recovery = if (task.failed > 0) dates.recover() else de.luma.gallery.data.CaptureDates.Recovery()
        if (dateTask.value == null) dates.end()
        refresh()
        val changed = task.total - task.failed
        mutableMessages.emit(listOfNotNull(if (changed > 0 || task.failed == 0) strings.getQuantityString(R.plurals.capture_date_changed, changed, changed) else null,
            if (task.failed > 0) strings.getQuantityString(R.plurals.capture_date_failed, task.failed, task.failed) else null,
            (recovery.message ?: R.string.capture_date_original_waiting.takeIf { recovery.open })?.let(strings::getString)).joinToString(" "))
    }

    private var savingFrame = false
    fun saveFrame(item: GalleryMedia, positionMs: Long) = viewModelScope.launch {
        if (savingFrame) return@launch
        savingFrame = true
        try { repository.saveFrame(item, positionMs); mutableMessages.emit(strings.getString(R.string.frame_saved)); refresh() }
        catch (error: Exception) { if (error is CancellationException) throw error; mutableMessages.emit(error.userMessage(strings, R.string.frame_failed)) }
        finally { savingFrame = false }
    }

    private suspend fun applyMovedDocuments() {
        val moved = de.luma.gallery.data.MovedMedia(getApplication<Application>())
        val pending = withContext(kotlinx.coroutines.Dispatchers.IO) { moved.pending() }
        if (pending.isEmpty()) return
        remapMoved(pending); moved.done(pending)
    }
    // Favoriten, Archiv, Alben, Projekte und Entwürfe hängen an der ID: nach dem Verschieben auf die neue ID der Kopie umschreiben
    internal suspend fun remapMoved(moved: Map<String, String>) {
        if (moved.isEmpty()) return
        state.first { !it.settingsLoading } // Titelbilder stehen in den Einstellungen
        val favorites = repository.favorites().map { moved[it] ?: it }.toSet(); val archived = repository.archived().map { moved[it] ?: it }.toSet()
        repository.saveFavorites(favorites); repository.saveArchived(archived)
        mutableState.update { it.copy(favorites = favorites, archived = archived) }
        albumRepository.replaceMedia(moved)
        // Sperre der Projekte erst im letzten Schritt: das Umschreiben wartet, solange ein Original gesichert wird, Projekte bleiben bedienbar
        projectSources.remap(moved) { write -> projectMutex.withLock { write(); withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { moveEditor(moved) } } }
        val settings = state.value.settings
        if (settings.albumCovers.values.any { it in moved }) settings(settings.copy(albumCovers = settings.albumCovers.mapValues { moved[it.value] ?: it.value }))
    }

    fun forgetImportedReferences(ids:Set<String>) {
        if(state.value.removingImports) return
        mutableState.update {it.copy(removingImports=true)}
        viewModelScope.launch {
            try {
                repository.forgetReferences(ids)
                mutableState.update {it.copy(importedReferences=repository.importedReferences(),media=it.media.filterNot {item->item.isImported && item.id in ids})}
                refresh()
                mutableMessages.emit(strings.getString(R.string.import_references_removed))
            } catch(e:Exception) {
                if(e is CancellationException) throw e
                mutableMessages.emit(e.userMessage(strings,R.string.file_action_failed))
            } finally {mutableState.update {it.copy(removingImports=false)}}
        }
    }

    fun openExternal(kind: ExternalKind, uri: Uri, type: String?, inApp: Boolean = false) = viewModelScope.launch {
        try {
            // Nur content://: ein file://-Pfad öffnete Dateien mit den Rechten der Galerie, auch ihre eigenen privaten (wie beim Tresor-Eingang)
            requireMessage(uri.scheme == android.content.ContentResolver.SCHEME_CONTENT && !de.luma.gallery.data.VaultInbox.internalFile(getApplication(), uri), R.string.image_open_failed)
            val item = state.value.media.find { it.id == uri.toString() }
                ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repository.describe(uri, fallbackMime = type) }
            external.value = ExternalRequest(kind, item, inApp = inApp)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            // Beim Kaltstart gibt es noch keine Oberfläche, die Meldung wartet auf sie
            interruptedNotice.value = error.userMessage(strings, R.string.image_open_failed)
        }
    }
    // Die App führt selbst woanders hin: „Zurück in die aufrufende App“ gilt nicht mehr
    fun dropExternalItem() { if (external.value?.item != null) external.value = null }

    fun import(uris: List<Uri>) = viewModelScope.launch {
        try {
            val failures = repository.import(uris)
            refresh()
            if (failures.isEmpty()) mutableMessages.emit(strings.getString(R.string.media_added))
            else if (failures.size == uris.size) mutableMessages.emit(failures.first().userMessage(strings, R.string.import_failed))
            else mutableMessages.emit(strings.getQuantityString(R.plurals.import_partial, failures.size, failures.size))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableMessages.emit(error.userMessage(strings, R.string.import_failed))
        }
    }

    fun scanDuplicates(similar:Boolean,includeArchived:Boolean) = analysisTask {
        val sources=state.value.media.filter {!it.isVideo && !it.isImported && de.luma.gallery.model.canManageMedia(it) && (includeArchived || it.id !in state.value.archived)}
        de.luma.gallery.data.AnalysisController.start(getApplication(),de.luma.gallery.data.AnalysisKind.DUPLICATES,sources,similar,includeArchived)
    }
    fun cancelDuplicateScan() = analysisTask {de.luma.gallery.data.AnalysisController.pause(getApplication(),de.luma.gallery.data.AnalysisKind.DUPLICATES)}
    fun resumeDuplicateScan() = analysisTask {de.luma.gallery.data.AnalysisController.resume(getApplication(),de.luma.gallery.data.AnalysisKind.DUPLICATES)}
    fun removeDuplicateMembers(ids:Set<String>) = analysisTask {if(ids.isNotEmpty()) de.luma.gallery.data.AnalysisController.removeDuplicateMembers(getApplication(),ids)}
    fun resetDuplicateResults() = analysisTask {de.luma.gallery.data.AnalysisController.reset(getApplication(),de.luma.gallery.data.AnalysisKind.DUPLICATES)}
    fun scanMoods(media:List<GalleryMedia>) = analysisTask {de.luma.gallery.data.AnalysisController.start(getApplication(),de.luma.gallery.data.AnalysisKind.MOODS,media)}
    fun resumeMoods() = analysisTask {de.luma.gallery.data.AnalysisController.resume(getApplication(),de.luma.gallery.data.AnalysisKind.MOODS)}
    fun pauseMoods() = analysisTask {de.luma.gallery.data.AnalysisController.pause(getApplication(),de.luma.gallery.data.AnalysisKind.MOODS)}
    private fun analysisTask(block:suspend ()->Unit) = viewModelScope.launch {
        try {block()} catch(e:Exception) {if(e is CancellationException) throw e;mutableMessages.emit(e.userMessage(strings,R.string.background_task_failed))}
    }
    suspend fun verifyDuplicateRemoval(ids:Set<String>):List<GalleryMedia>? {
        return try {
            val report=state.value.duplicateReport ?: return null
            val items=de.luma.gallery.data.DuplicateScanner.verify(getApplication(),report,ids)
            require(items.all {de.luma.gallery.model.canManageMedia(it)})
            mutableState.update {it.copy(duplicateError=null)}
            items
        } catch(e:Exception) {if(e is CancellationException) throw e;(e as? de.luma.gallery.data.DuplicateScanner.ChangedException)?.let {runCatching {de.luma.gallery.data.AnalysisController.forgetPrints(getApplication(),it.media)}};mutableState.update {it.copy(duplicateError=strings.getString(R.string.duplicates_changed))};mutableMessages.emit(strings.getString(R.string.duplicates_changed));null}
    }

    fun exportPhoto(item: GalleryMedia, recipe: PhotoRecipe, options: PhotoExportOptions) = exportPhotos(listOf(item), recipe, options)
    fun exportPhotos(items: List<GalleryMedia>, recipe: PhotoRecipe, options: PhotoExportOptions) = startPhotoExport(items,recipe,options,false)
    private fun startPhotoExport(items:List<GalleryMedia>,recipe:PhotoRecipe,options:PhotoExportOptions,overwrite:Boolean,quality:Int=options.quality) {
        if (!state.value.settingsReady || state.value.exporting) return
        preferencePending++
        // Beim Überschreiben gibt das Original das Format vor; die eigene Wahl für Kopien bleibt gemerkt
        val remembered = if (overwrite) options.copy(format = state.value.exportOptions.format, quality = quality) else options
        mutableState.update { it.copy(exportOptions = remembered) }
        preferenceWrites.trySend(PreferenceWrite(export = remembered))
        exportOperation { de.luma.gallery.data.ExportController.start(getApplication(), de.luma.gallery.data.ExportRequest(items = items, photo = recipe, options = options,overwrite=overwrite,projectId=overwriteProject(items.first(),overwrite))) }
    }
    // onStarted nur, wenn der Export wirklich läuft: sonst bliebe von der Collage nichts übrig
    fun exportCollage(items:List<GalleryMedia>,spec:de.luma.gallery.model.CollageSpec,options:PhotoExportOptions,onStarted:()->Unit) {
        if(!state.value.settingsReady || state.value.exporting) return
        exportOperation {de.luma.gallery.data.ExportController.start(getApplication(),de.luma.gallery.data.ExportRequest(items=items,options=options.copy(metadata=de.luma.gallery.model.MetadataMode.NONE),collage=spec));onStarted()}
    }
    // quality: die im Blatt gewählte Qualität für Kopien, options kann für das Original eine höhere haben
    fun overwritePhoto(item:GalleryMedia,recipe:PhotoRecipe,options:PhotoExportOptions,quality:Int=options.quality) = startPhotoExport(listOf(item),recipe,options,true,quality)
    fun overwriteVideo(item:GalleryMedia,recipe:VideoRecipe) = exportOperation {de.luma.gallery.data.ExportController.start(getApplication(),de.luma.gallery.data.ExportRequest(items=listOf(item),video=recipe,overwrite=true,projectId=overwriteProject(item,true)))}
    // Wartet die letzte Änderung ab: der Auftrag merkt sich den Stand des Projekts, um spätere Bearbeitungen zu erkennen
    private suspend fun overwriteProject(item:GalleryMedia,overwrite:Boolean):String? {
        val id=state.value.editor?.takeIf {overwrite && it.source.id==item.id}?.projectId
        if(id!=null) projectMutex.withLock {}
        return id
    }
    fun exportVideo(item: GalleryMedia, recipe: VideoRecipe) {
        exportOperation { de.luma.gallery.data.ExportController.start(getApplication(), de.luma.gallery.data.ExportRequest(items = listOf(item), video = recipe)) }
    }
    fun resumeExport() = exportOperation { de.luma.gallery.data.ExportController.resume(getApplication()) }
    fun discardExport() = exportOperation { de.luma.gallery.data.ExportController.discard(getApplication())?.let { mutableMessages.emit(strings.getString(it)) } }
    // Liegt noch ein Export, zeigt die Oberfläche ihn samt Fortsetzen und Verwerfen, statt nur darauf hinzuweisen
    val showTasks = kotlinx.coroutines.flow.MutableStateFlow(false)
    private fun exportOperation(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (error: Exception) {
                if (error is CancellationException) throw error
                if ((error as? ResourceFailure)?.messageRes == R.string.export_already_pending) showTasks.value = true
                else mutableMessages.emit(de.luma.gallery.exportFailure(error, strings))
            }
        }
    }

    override fun onCleared() { if (dateTask.value != null) de.luma.gallery.data.CaptureDates.active = false; libraryObserver?.close(); super.onCleared() }

    fun cancelExport() { de.luma.gallery.data.ExportController.cancel(getApplication()) }
}

enum class ExternalKind { VIEW, EDIT, PICK }
// inApp: kam per onNewIntent in die laufende Galerie (Widget, Benachrichtigung): Zurück führt dann in die Galerie statt aus der App
data class ExternalRequest(val kind: ExternalKind, val item: GalleryMedia? = null, val mime: String = "*/*", val multiple: Boolean = false, val inApp: Boolean = false)
