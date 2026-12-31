package de.luma.gallery.data

import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import androidx.core.content.ContextCompat
import de.luma.gallery.ExportService
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File


data class ExportSnapshot(val running: Boolean = false, val completed: Int = 0, val total: Int = 0,
    val percent: Int? = null, val interrupted: Boolean = false, val event: Long = 0, val message: String? = null, val overwriting:Boolean=false,val overwritingSourceId:String?=null,val fileReplaced:Boolean=false,
    // Unterbrochenes Überschreiben: nach einem Neustart fehlt das Schreibrecht, die Oberfläche fragt es vor Fortsetzen/Verwerfen neu an
    val pendingOverwrite:android.net.Uri?=null)
object ExportController {
    private val mutable = MutableStateFlow(ExportSnapshot())
    val state = mutable.asStateFlow()
    private val mutex = Mutex()
    internal fun update(value: ExportSnapshot) { mutable.value = value }
    private fun journal(context: Context) = AtomicFile(File(context.filesDir, "luma-export.json"))
    internal suspend fun write(context: Context, request: ExportRequest) = withContext(Dispatchers.IO) {
        journal(context).writeAtomically(request.json().toByteArray(Charsets.UTF_8))
    }
    internal suspend fun read(context: Context): ExportRequest? = withContext(Dispatchers.IO) {
        val file = journal(context)
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) null else file.readLocked { stream ->
            requireMessage(file.baseFile.length() <= 4_000_000, R.string.invalid_export_request)
            ExportRequest.read(stream.readBytes().toString(Charsets.UTF_8))
        }
    }
    internal fun remove(context: Context) { journal(context).delete() }
    // Zwischendateien von Export und Kachel-Export im Cache (auch beim App-Start aufgeräumt)
    internal fun isLeftover(file: File) = (file.name.startsWith("luma_export_") && file.extension == "mp4") || file.name.startsWith("luma_tile_") || file.name.startsWith("luma_metadata_")
    suspend fun inspect(context: Context) = mutex.withLock {
        if (state.value.running) return@withLock
        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.filter(::isLeftover)?.forEach { it.delete() } }
        try { read(context)?.let { request -> if (!state.value.running) update(state.value.copy(interrupted = true, completed = request.completed, total = request.outputCount,
            pendingOverwrite = request.items.singleOrNull()?.uri?.takeIf { request.overwrite })) } }
        catch (error: Exception) { if (!state.value.running) update(state.value.copy(interrupted = true)); throw error }
    }
    internal suspend fun markServiceRunning() = mutex.withLock { update(state.value.copy(running = true, interrupted = false)) }
    suspend fun start(context: Context, request: ExportRequest) = mutex.withLock {
        requireMessage(!state.value.running && !state.value.interrupted, R.string.export_already_pending)
        // Kurz nach dem Start hat inspect() einen liegengebliebenen Auftrag vielleicht noch nicht gemeldet: nie überschreiben, sonst verwaist die Sicherung eines Originals
        val pending = try { read(context) != null } catch (error: Exception) { if (error is kotlinx.coroutines.CancellationException) throw error; true }
        if (pending) update(state.value.copy(interrupted = true))
        requireMessage(!pending, R.string.export_already_pending)
        val task = if (request.overwrite) request.copy(draft = SafeReplacement(context).draftMark(request.items.single().id, request.projectId)) else request
        write(context, task)
        launch(context, task)
    }
    suspend fun resume(context: Context) = mutex.withLock {
        requireMessage(!state.value.running, R.string.export_already_pending)
        val request = read(context)
        requireMessage(request != null, R.string.invalid_export_request)
        launch(context, request!!)
    }
    private fun launch(context: Context, request: ExportRequest) {
        TaskRecovery.automatic(context,"export",true)
        update(state.value.copy(running = true, interrupted = false, message = null, percent = null, completed = request.completed, total = request.outputCount,overwriting=request.overwrite,overwritingSourceId=if(request.overwrite) request.items.single().id else null,fileReplaced=false,
            pendingOverwrite = request.items.singleOrNull()?.uri?.takeIf { request.overwrite }))
        try { ContextCompat.startForegroundService(context, Intent(context, ExportService::class.java).setAction(ExportService.START)) }
        catch (error: Throwable) { update(state.value.copy(running = false, interrupted = true)); throw error }
    }
    // Meldung, wenn das Original jetzt als neue Datei im Ordner "Gimbo Galerie" liegt, sonst null
    suspend fun discard(context: Context): Int? = mutex.withLock {
        requireMessage(!state.value.running, R.string.export_already_pending)
        val task = try { read(context) } catch (error: Exception) { if (error is kotlinx.coroutines.CancellationException) throw error; null }
        var why = SafeReplacement.Restored.GONE
        val restoredAs = if (task?.overwrite == true) SafeReplacement(context).recover(task.id, force = true) { why = it }.also { SafeReplacement(context).cleanup(task.id) }
            else if (task == null) SafeReplacement(context).recoverAll { if (it != SafeReplacement.Restored.GONE) why = it } else null
        // Halb geschriebene Ausgaben der offenen Bilder nicht eine Woche lang liegen lassen; exportExists löscht unfertige Einträge
        if (task != null && !task.overwrite) runCatching { val repository = GalleryRepository(context); val video = task.video != null
            for (index in task.completed until task.outputCount) repository.exportExists(video, "${task.outputName(index)}.${if (video) "mp4" else task.options.format.extension}") }
        TaskRecovery.automatic(context,"export",false)
        remove(context); update(state.value.copy(interrupted = false, completed = 0, total = 0, pendingOverwrite = null))
        if (restoredAs == null) null else why.message
    }
    fun cancel(context: Context) {
        TaskRecovery.automatic(context,"export",false)
        if (state.value.running) context.startService(Intent(context, ExportService::class.java).setAction(ExportService.CANCEL))
    }
}
