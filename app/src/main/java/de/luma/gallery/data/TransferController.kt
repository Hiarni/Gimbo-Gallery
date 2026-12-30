package de.luma.gallery.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import de.luma.gallery.TransferService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class TransferSnapshot(val running: Boolean = false, val interrupted: Boolean = false,
    val progress: DocumentTransferProgress? = null, val moveSources: List<de.luma.gallery.model.GalleryMedia> = emptyList(), val message: String? = null, val event: Long = 0)
object TransferController {
    private val mutable = MutableStateFlow(TransferSnapshot())
    val state = mutable.asStateFlow()
    private val mutex = Mutex()
    internal fun update(value: TransferSnapshot) { mutable.value = value }
    suspend fun inspect(context: Context) = mutex.withLock {
        if (!state.value.running) withContext(Dispatchers.IO) {
            try {
                val selection = SelectionJournal(context).read()
                // Kopien fertig, nur die Originale fehlen noch: keine Unterbrechung. Nach einem Prozessende kommt so die Frage danach wieder
                val waiting = selection?.takeIf { it.move && it.waiting }?.copies?.filter { it.target != null }?.map { it.media }.orEmpty()
                update(state.value.let { it.copy(interrupted = TransferJournal(context).read() != null || selection != null && waiting.isEmpty() || DocumentActionJournal(context).read() != null,
                    moveSources = it.moveSources.ifEmpty { waiting }) })
            }
            catch (e: Exception) { update(state.value.copy(interrupted = true)); throw e }
        }
    }
    suspend fun startDocumentAction(context:Context,action:DocumentAction,parent:Uri,source:DocumentEntry?=null,name:String="")=mutex.withLock {
        check(!state.value.running && !state.value.interrupted && state.value.moveSources.isEmpty())
        withContext(Dispatchers.IO) {DocumentActionJournal(context).write(DocumentActionTask(action,parent,source,if(action==DocumentAction.DELETE) "" else documentName(name)))}
        launch(context)
    }
    suspend fun start(context: Context, source: Uri, target: Uri, move: Boolean, sourceParent: Uri? = null) = mutex.withLock {
        check(!state.value.running && !state.value.interrupted && state.value.moveSources.isEmpty())
        withContext(Dispatchers.IO) { TransferJournal(context).write(TransferTask(source.toString(), target.toString(), move, sourceParent = sourceParent?.toString())) }
        launch(context)
    }
    suspend fun startSelection(context: Context, media: List<de.luma.gallery.model.GalleryMedia>, target: Uri, move: Boolean) = mutex.withLock {
        check(!state.value.running && !state.value.interrupted && state.value.moveSources.isEmpty())
        require(media.size in 1..if(move) de.luma.gallery.model.MEDIA_ACTION_LIMIT else 5000)
        context.contentResolver.takePersistableUriPermission(target, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        withContext(Dispatchers.IO) { SelectionJournal(context).write(SelectionTask(target.toString(),move,media.map { SelectionCopy(it) })) }
        launch(context)
    }
    suspend fun verifyMove(context: Context, ids: Set<String>) = SelectionTransfer(context).verifyMove(ids)
    suspend fun finishMove(context: Context) = mutex.withLock {
        withContext(Dispatchers.IO) { val tree = runCatching { SelectionJournal(context).read()?.tree }.getOrNull(); SelectionJournal(context).delete(); tree?.let { releaseUnusedPermission(context, Uri.parse(it)) } }
        update(state.value.copy(moveSources=emptyList(),interrupted=false))
    }
    suspend fun resume(context: Context) = mutex.withLock { check(!state.value.running); launch(context) }
    private fun launch(context: Context) {
        TaskRecovery.automatic(context,"transfer",true)
        update(state.value.copy(running = true, interrupted = false, message = null))
        try { ContextCompat.startForegroundService(context, Intent(context, TransferService::class.java).setAction(TransferService.START)) }
        catch (e: Throwable) { update(state.value.copy(running = false, interrupted = true)); throw e }
    }
    suspend fun discard(context: Context) = mutex.withLock {
        check(!state.value.running)
        TaskRecovery.automatic(context,"transfer",false)
        var moved = false
        // Zurück oder Drehen darf nicht zwischen Merken und Löschen des Journals abbrechen
        withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
            val folder = runCatching { TransferJournal(context).read() }.getOrNull()
            // Ebenso im Ordner-Auftrag
            if (folder?.move == true && ResumableTransfer(context) {}.remember(folder)) moved = true
            folder?.let { task -> if (!task.verified) partialTargets(context, task).forEach { runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(it)) } } }
            val selection = runCatching { SelectionJournal(context).read() }.getOrNull()
            // Schon gelöschte Originale: ihre Favoriten, Alben und Projekte gehören jetzt zur Kopie, das Journal kennt sie als Einziges
            if (selection?.move == true) runCatching { SelectionTransfer(context).movedIds(emptySet()) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { MovedMedia(context).record(it); moved = true }
            selection?.let { runCatching { SelectionTransfer(context).dropPartials(it) } }
            val tree = selection?.tree
            TransferJournal(context).delete(); SelectionJournal(context).delete();DocumentActionJournal(context).delete()
            tree?.let { releaseUnusedPermission(context, Uri.parse(it)) }
            // Auch verworfen gibt die Ordnerübertragung ihr Zielrecht zurück, sonst kostet jede einen Platz im Importbudget
            folder?.let { releaseTransferTarget(context, it) }
        }
        // Ein neues Ereignis lässt die offene App die gemerkten Umzüge gleich anwenden
        update(state.value.let { it.copy(interrupted = false, progress = null, moveSources = emptyList(), message = if (moved) null else it.message, event = if (moved) it.event + 1 else it.event) })
    }
    // Auch Dateien, die nach dem Anlegen noch nicht im Journal standen: ihr vorgemerkter Name war beim Planen frei
    internal suspend fun partialTargets(context: Context, task: TransferTask): List<String> {
        val tools = DocumentTools(context); val listings = HashMap<String, List<DocumentEntry>>()
        val owned = task.nodes.mapNotNullTo(HashSet()) { it.target }
        return task.nodes.filter { !it.directory && it.hash == null }.mapNotNull { node ->
            // Ist die Quelle fort, kann die Kopie die einzige sein: nur eine leere verwerfen
            node.target?.takeIf { runCatching { tools.find(Uri.parse(node.source)) != null || tools.find(Uri.parse(it))?.size == 0L }.getOrDefault(false) } ?: node.targetName?.takeIf { node.target == null }?.let { name ->
                val parent = if (node.parent < 0) task.destination else task.nodes[node.parent].target ?: return@mapNotNull null
                val listed = listings.getOrPut(parent) { runCatching { tools.children(Uri.parse(parent)) }.getOrDefault(emptyList()) }
                // Ist die Quelle fort, kann die Datei die vom Nutzer selbst hierher verschobene einzige Kopie sein; eine fremde Datei gleichen Namens bleibt ebenso
                listed.firstOrNull { !it.directory && it.name == name && it.uri.toString() !in owned }?.takeIf { runCatching { tools.isPartialCopy(it, node.source.toUri()) }.getOrDefault(false) }?.uri?.toString()
            }
        }
    }
    fun cancel(context: Context) { TaskRecovery.automatic(context,"transfer",false); if (state.value.running) context.startService(Intent(context, TransferService::class.java).setAction(TransferService.CANCEL)) }
}
