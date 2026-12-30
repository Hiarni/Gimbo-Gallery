package de.luma.gallery.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.AtomicFile
import androidx.core.content.ContextCompat
import de.luma.gallery.BackupService
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class BackupOperation { ARCHIVE_WRITE, ARCHIVE_READ, ARCHIVE_RESTORE, PROJECT_WRITE, PROJECT_READ, PROJECT_RESTORE }
data class BackupSnapshot(val running:Boolean=false,val interrupted:Boolean=false,val done:Int=0,val total:Int=0,
    val archive:ArchiveReview?=null,val backup:BackupReview?=null,val event:Long=0,val message:String?=null)
object BackupController {
    private val mutex=Mutex()
    private val mutable=MutableStateFlow(BackupSnapshot())
    val state=mutable.asStateFlow()
    private fun journal(context:Context)=AtomicFile(File(context.filesDir,"gimbo-backup-task.json"))
    internal fun read(context:Context):JSONObject? {
        val file=journal(context)
        if(!file.baseFile.exists() && !File(file.baseFile.path+".bak").exists()) return null
        return file.readJson()
    }
    // Nur das Ziel lesen, ohne das Journal (Medienliste und Projektstand, oft zig MB) ganz einzulesen: die Freigabe-Prüfung läuft nach jeder Übertragung
    internal fun targetUri(context:Context):String? {
        val file=journal(context)
        if(!file.baseFile.exists() && !File(file.baseFile.path+".bak").exists()) return null
        return file.readLocked {stream->android.util.JsonReader(stream.reader()).use {json->
            json.beginObject()
            while(json.hasNext()) {
                if(json.nextName()=="uri") return@readLocked if(json.peek()==android.util.JsonToken.NULL) null else json.nextString()
                json.skipValue()
            }
            null
        }}
    }
    internal fun write(context:Context,task:JSONObject) {
        keepFinishedRestore(context,task)
        journal(context).writeJson(task)
    }
    // Ordner einer fertigen Wiederherstellung merken; auch beim Ersetzen oder Verwerfen, denn Journale älterer Versionen kamen nie durch write
    private fun keepFinishedRestore(context:Context,task:JSONObject?) {
        if(task?.optString("operation")==BackupOperation.ARCHIVE_RESTORE.name && task.optString("status")=="COMPLETE") previousUri(task)?.let {keepRestoreTree(context,it)}
    }
    // Nach einer fertigen Wiederherstellung liegen Musik und Tonspuren der Projekte nur in diesem Ordner: die Freigabe bleibt dauerhaft
    private fun restorePrefs(context:Context)=context.getSharedPreferences("luma-backup",Context.MODE_PRIVATE)
    internal fun restoreTrees(context:Context):Set<String> = restorePrefs(context).getStringSet("restoreTrees",emptySet()).orEmpty()
    private fun keepRestoreTree(context:Context,uri:Uri) {restorePrefs(context).edit().putStringSet("restoreTrees",restoreTrees(context)+uri.toString()).commit()}
    internal fun update(value:BackupSnapshot) {mutable.value=value}
    internal fun archiveFile(context:Context,id:String)=File(context.filesDir,"gimbo-backup-$id.zip")
    internal fun archiveSource(context:Context,task:JSONObject):File?=task.optString("source").takeIf {it.matches(Regex("gimbo-backup-[a-f0-9-]+\\.zip"))}?.let {File(context.filesDir,it)}
    internal fun discard(context:Context,task:JSONObject,keep:File?=null,keepUri:Uri?=null) {
        listOfNotNull(archiveFile(context,task.getString("id")),archiveSource(context,task)).filter {it!=keep}.forEach {it.delete()}
        ArchiveRestoreJournal(context,task.getString("id")).use {journal->
            if(task.optString("status")!="COMPLETE" && task.optString("operation")==BackupOperation.ARCHIVE_RESTORE.name)
                runCatching {journal.unverified()}.getOrDefault(emptyList()).forEach {runCatching {DocumentsContract.deleteDocument(context.contentResolver,Uri.parse(it))}}
            journal.delete()
        }
        val uri=task.optString("uri").takeIf {it.isNotBlank()}?.let(Uri::parse)
        if(uri!=null && uri!=keepUri && !task.optBoolean("preexisting") && task.optString("status")!="COMPLETE" && task.optString("operation") in listOf(BackupOperation.ARCHIVE_WRITE.name,BackupOperation.PROJECT_WRITE.name))
            runCatching {DocumentsContract.deleteDocument(context.contentResolver,uri)}
    }
    internal fun cleanOrphans(context:Context,keep:Set<File>) {
        context.filesDir.listFiles()?.filter {it.isFile && it.name.matches(Regex("gimbo-backup-[a-f0-9-]+\\.zip")) && it !in keep}?.forEach {it.delete()}
    }
    fun existingBytes(context:Context,uri:Uri):Long=try {
        context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.SIZE),null,null,null)?.use {if(it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L} ?: 0L
    } catch(e:Exception) {0L}
    private fun previousUri(task:JSONObject?)=task?.optString("uri")?.takeIf {it.isNotBlank()}?.let(Uri::parse)
    suspend fun start(context:Context,operation:BackupOperation,uri:Uri?=null,media:List<GalleryMedia> = emptyList(),review:BackupReview?=null,archive:ArchiveReview?=null)=mutex.withLock {
        check(!state.value.running)
        uri?.takeIf {it.scheme=="content"}?.let {source->
            val flags=if(operation in listOf(BackupOperation.ARCHIVE_WRITE,BackupOperation.PROJECT_WRITE,BackupOperation.ARCHIVE_RESTORE)) Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION else Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(source,flags)
        }
        withContext(Dispatchers.IO) {
            val previous=runCatching {read(context)}.getOrNull()
            val snapshot=if(operation in listOf(BackupOperation.ARCHIVE_WRITE,BackupOperation.PROJECT_WRITE)) GalleryRepository(context).let {gallery->
                // Im Archiv stehen Name und Größe schon bei den Medien
                val library=if(operation==BackupOperation.PROJECT_WRITE) try {gallery.loadLibrary()} catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;emptyList()} else emptyList()
                ProjectBackup(ProjectDatabase.get(context)).snapshot(library,gallery.favorites(),gallery.archived(),BackupReview.store(context))
            } else review?.let(ProjectBackup::encode)
            val preexisting=uri!=null && operation in listOf(BackupOperation.ARCHIVE_WRITE,BackupOperation.PROJECT_WRITE) && existingBytes(context,uri)>0
            val task=JSONObject().put("id",UUID.randomUUID().toString()).put("operation",operation.name).put("uri",uri?.toString())
                .put("media",JSONArray(media.map(RecipeJson::media))).put("backup",snapshot).put("source",archive?.file?.name).put("status","RUNNING").put("preexisting",preexisting)
                // Was jetzt nicht zu sehen ist, fehlt der Sicherung, auch wenn der Zugriff später dazukommt
                .put("limited",!de.luma.gallery.ui.PermissionSetup.media(context))
            write(context,task)
            previous?.let {old->keepFinishedRestore(context,old);runCatching {discard(context,old,archive?.file,uri)};if(previousUri(old)!=uri) releaseUnusedPermission(context,previousUri(old))}
            cleanOrphans(context,setOfNotNull(archive?.file))
        }
        // Der Dienst liest aus dem Journal: der Prüfdialog schließt, Pause und Fehler landen auf der Aufgabenkarte statt unter ihm
        if(operation==BackupOperation.ARCHIVE_RESTORE || operation==BackupOperation.PROJECT_RESTORE) update(state.value.copy(archive=null,backup=null))
        launch(context)
    }
    private fun launch(context:Context) {
        stopped=false
        TaskRecovery.automatic(context,"backup",true)
        update(state.value.copy(running=true,interrupted=false,message=null))
        try {ContextCompat.startForegroundService(context,Intent(context,BackupService::class.java))}
        catch(e:Exception) {update(state.value.copy(running=false,interrupted=true));throw e}
    }
    @Volatile private var stopped=false
    suspend fun recover(context:Context)=mutex.withLock {
        // Pause oder Fehler schon gelesen: das Journal (bis zu einige MB Medienliste) nicht bei jeder Rückkehr neu lesen
        if(state.value.running || (state.value.interrupted && stopped)) return@withLock
        val task=withContext(Dispatchers.IO) {read(context)} ?: return@withLock
        when(task.getString("status")) {
            // Nicht automatisch fortsetzbar (Zeitlimit, Abbruch): wie Pause nur einmal lesen, Fortsetzen startet launch() und setzt stopped zurück
            "RUNNING"->if(TaskRecovery.eligible(context,"backup")) launch(context) else {stopped=true;update(state.value.copy(interrupted=true))}
            "REVIEW"->if(state.value.archive?.file!=archiveFile(context,task.getString("id")) && state.value.backup==null) loadReview(context,task)
            "PAUSED","FAILED"->{stopped=true;update(state.value.copy(interrupted=true))}
            // Journale älterer Versionen behalten nach dem Erfolg die ganze Medienliste: einmal verkleinern
            "COMPLETE"->if(task.has("media") || task.has("backup")) withContext(Dispatchers.IO) {task.remove("media");task.remove("backup");write(context,task)}
        }
    }
    internal suspend fun loadReview(context:Context,task:JSONObject) {
        val operation=BackupOperation.valueOf(task.getString("operation"))
        if(operation==BackupOperation.ARCHIVE_READ) {
            val review=MediaArchive(context,ProjectBackup(ProjectDatabase.get(context))).validate(archiveFile(context,task.getString("id")),content=false)
            update(state.value.copy(running=false,interrupted=false,archive=review,backup=null))
        } else {
            // Bis 8 MB JSON: nicht im Hauptthread dekodieren (der Start ruft das aus lifecycleScope auf)
            val backup=withContext(Dispatchers.IO) {ProjectBackup.decode(task.getString("backup"))}
            update(state.value.copy(running=false,interrupted=false,backup=backup,archive=null))
        }
    }
    suspend fun resume(context:Context)=mutex.withLock {
        check(!state.value.running)
        withContext(Dispatchers.IO) {val task=requireNotNull(read(context));task.put("status","RUNNING");write(context,task)}
        launch(context)
    }
    fun pause(context:Context) {TaskRecovery.automatic(context,"backup",false);if(state.value.running) context.startService(Intent(context,BackupService::class.java).setAction(BackupService.PAUSE))}
    suspend fun dismiss(context:Context)=mutex.withLock {
        if(state.value.running) return@withLock
        TaskRecovery.automatic(context,"backup",false)
        val review=withContext(Dispatchers.IO) {
            val task=read(context)
            keepFinishedRestore(context,task)
            // Eine unfertige Wiederherstellung verwerfen heißt nicht das eingelesene Archiv verwerfen (oft Stunden): zurück zur Prüfung, dort anderes Ziel oder Abbrechen
            val copy=task?.takeIf {it.optString("operation")==BackupOperation.ARCHIVE_RESTORE.name && it.optString("status")!="COMPLETE"}?.let {archiveSource(context,it)}?.takeIf {it.isFile}
            task?.let {discard(context,it,keep=copy)}
            journal(context).delete()
            val review=copy?.let {file->runCatching {
                val next=JSONObject().put("id",file.name.removePrefix("gimbo-backup-").removeSuffix(".zip")).put("operation",BackupOperation.ARCHIVE_READ.name).put("status","REVIEW")
                write(context,next);next
            }.getOrNull()}
            cleanOrphans(context,setOfNotNull(copy.takeIf {review!=null}))
            releaseUnusedPermission(context,previousUri(task))
            review
        }
        if(review!=null && runCatching {loadReview(context,review)}.isSuccess) return@withLock
        if(review!=null) withContext(Dispatchers.IO) {journal(context).delete();cleanOrphans(context,emptySet())}
        state.value.archive?.file?.takeIf {it.name.startsWith("gimbo-backup-") && it.parentFile==context.filesDir}?.delete()
        update(BackupSnapshot(event=state.value.event))
    }
}
