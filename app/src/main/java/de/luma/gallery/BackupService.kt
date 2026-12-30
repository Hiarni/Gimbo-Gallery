package de.luma.gallery

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import de.luma.gallery.data.*
import de.luma.gallery.localization.localizedResources
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.*

class BackupService:Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var job:Job?=null
    private var paused=false
    // Android beendet lange Hintergrundarbeit nach Stunden: dann nicht beim nächsten Start still von vorn beginnen
    private var timedOut=false
    private var shown=0L
    private val wake by lazy {TaskWakeLock(this,"backup")}
    private val strings get()=localizedResources(this)
    private fun notice():android.app.Notification {
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("gimbo-backup",strings.getString(R.string.backup_title),NotificationManager.IMPORTANCE_LOW))
        val progress=BackupController.state.value
        return NotificationCompat.Builder(this,"gimbo-backup").setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(this))
            .setContentTitle(strings.getString(R.string.backup_title)).setContentText(strings.getString(R.string.review_progress,progress.done,progress.total))
            .setProgress(progress.total,progress.done,progress.total==0).setOnlyAlertOnce(true).setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this,50,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(0,strings.getString(R.string.background_pause),PendingIntent.getService(this,51,Intent(this,BackupService::class.java).setAction(PAUSE),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        if(intent?.action==PAUSE) {TaskRecovery.automatic(this,"backup",false);paused=true;job?.cancel();if(job==null) stopSelf();return START_NOT_STICKY}
        if(job!=null) return START_STICKY
        if(intent==null && !TaskRecovery.eligible(this,"backup")) {stopSelf();return START_NOT_STICKY}
        try {ServiceCompat.startForeground(this,2015,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)}
        catch(e:Exception) {TaskRecovery.automatic(this,"backup",false);BackupController.update(BackupController.state.value.copy(running=false,interrupted=true,message=e.userMessage(strings,R.string.backup_failed)));stopSelf();return START_NOT_STICKY}
        paused=false;timedOut=false;wake.acquire()
        BackupController.update(BackupController.state.value.copy(running=true,interrupted=false))
        job=scope.launch {
            var task:org.json.JSONObject?=null
            var message:String?=null
            // Letzter Stand nach Abbruch oder Fehler: scheitert auch das (Speicher voll), gilt der vorige Eintrag, statt dass die App abstürzt
            fun keep(task:org.json.JSONObject,status:String?) {
                status?.let {task.put("status",it)}
                // Eingelesenes liest ein neuer Versuch ohnehin wieder; die Projekte nicht mitschreiben
                if(status!=null && task.optString("operation")==BackupOperation.PROJECT_READ.name) task.remove("backup")
                runCatching {BackupController.write(this@BackupService,task)}
            }
            // Medienarchiv und Projektsicherung haben eigene Meldungen: sonst hieße ein Archiv mit tausenden Fotos „Projektsicherung“
            fun isArchive()=task?.optString("operation")?.startsWith("ARCHIVE_")==true
            try {
                withContext(Dispatchers.IO) {
                    val request=requireNotNull(BackupController.read(this@BackupService));task=request
                    if(request.getString("status")!="RUNNING") return@withContext
                    val operation=BackupOperation.valueOf(request.getString("operation"))
                    val id=request.getString("id")
                    val backup=ProjectBackup(ProjectDatabase.get(this@BackupService))
                    val archive=MediaArchive(this@BackupService,backup)
                    val uri=request.optString("uri").takeIf {it.isNotBlank()}?.let(Uri::parse)
                    val progress:(Int,Int)->Unit={done,total->BackupController.update(BackupController.state.value.copy(done=done,total=total))
                        val now=android.os.SystemClock.elapsedRealtime();if(now-shown>=500 || done>=total) {shown=now;runCatching {getSystemService(NotificationManager::class.java).notify(2015,notice())}}}
                    var written:ArchiveWriteResult?=null
                    val notes=mutableListOf<String>()
                    when(operation) {
                        BackupOperation.ARCHIVE_WRITE->{val sources=request.getJSONArray("media");written=archive.write(requireNotNull(uri),(0 until sources.length()).map {RecipeJson.readMedia(sources.getJSONObject(it))},request.getString("backup"),progress)}
                        BackupOperation.ARCHIVE_READ->{archive.read(requireNotNull(uri),BackupController.archiveFile(this@BackupService,id));request.put("status","REVIEW")}
                        BackupOperation.ARCHIVE_RESTORE->{
                            val file=requireNotNull(BackupController.archiveSource(this@BackupService,request))
                            ArchiveRestoreJournal(this@BackupService,id).use {journal->archive.restoreFile(file,requireNotNull(uri),journal,progress)}

                        }
                        BackupOperation.PROJECT_WRITE->{val bytes=request.getString("backup").toByteArray(Charsets.UTF_8);require(bytes.size<=ProjectBackup.MAX_BYTES)
                            contentResolver.openOutputStream(requireNotNull(uri),"wt")?.use {it.write(bytes)} ?: error("Destination unavailable")
                            // Gesichert ist schon: der Hinweis darf das nicht mehr scheitern lassen
                            val saved=runCatching {ProjectBackup.decode(request.getString("backup"))}.getOrNull()
                            val inside=saved?.projects.orEmpty().count {it.source.uri.authority=="$packageName.project-sources"}
                            if(request.optBoolean("limited") && saved?.usesLibrary==true) notes+=strings.getString(R.string.limited_access_hint)
                            if(inside>0) notes+=strings.getQuantityString(R.plurals.backup_inside_only,inside,inside)}
                        BackupOperation.PROJECT_READ->{request.put("backup",ProjectBackup.encode(backup.read(this@BackupService,requireNotNull(uri))));request.put("status","REVIEW")}
                        BackupOperation.PROJECT_RESTORE->{
                            val review=ProjectBackup.decode(request.getString("backup"));val gallery=GalleryRepository(this@BackupService);val store=BackupReview.store(this@BackupService)
                            val access=de.luma.gallery.ui.PermissionSetup.media(this@BackupService)
                            de.luma.gallery.localization.requireMessage(access || !review.needsLibrary(store),R.string.backup_restore_access)
                            val (here,missing)=if(access) review.onDevice(store,gallery.loadLibrary()) else review to 0
                            backup.restore(here,id);gallery.addMarks(here.favorites,here.archived)
                            if(missing>0) notes+=strings.getQuantityString(R.plurals.backup_not_here,missing,missing)
                        }
                    }
                    // Fertig: die Medienliste nicht im Journal lassen, das bei jeder Rückkehr in die App gelesen wird
                    if(request.getString("status")!="REVIEW") {request.put("status","COMPLETE");request.remove("media");request.remove("backup")}
                    BackupController.write(this@BackupService,request)
                    TaskRecovery.automatic(this@BackupService,"backup",false)
                    if(operation==BackupOperation.ARCHIVE_RESTORE) {
                        BackupController.archiveSource(this@BackupService,request)?.delete();ArchiveRestoreJournal(this@BackupService,id).use {it.delete()}
                    }
                    // Eingelesen ist es schon: eine Pause in diesem Moment darf die Prüfung nicht verschlucken
                    if(request.getString("status")=="REVIEW") withContext(NonCancellable) {BackupController.loadReview(this@BackupService,request)}
                    else {
                        BackupController.update(BackupController.state.value.copy(archive=null,backup=null))
                        message=strings.getString(when(operation) {BackupOperation.ARCHIVE_RESTORE->R.string.archive_restored;BackupOperation.PROJECT_RESTORE->R.string.backup_restored
                            BackupOperation.ARCHIVE_WRITE->R.string.archive_saved;else->R.string.backup_saved})
                        written?.takeIf {it.skipped>0}?.let {result->message=strings.getQuantityString(R.plurals.backup_saved_skipped,result.skipped,result.skipped)+
                            (if(result.projectsSkipped>0) " "+strings.getQuantityString(R.plurals.backup_projects_skipped,result.projectsSkipped,result.projectsSkipped) else "")}
                        if(written?.withoutLocation==true) notes+=strings.getString(R.string.archive_without_location)
                        if(operation==BackupOperation.ARCHIVE_WRITE && request.optBoolean("limited")) notes+=strings.getString(R.string.limited_access_hint)
                        if(notes.isNotEmpty()) message=message?.let {if(it.endsWith(".")) it else "$it."}
                        message=(listOfNotNull(message)+notes).joinToString(" ")
                    }
                }
            } catch(e:CancellationException) {
                // Im selben Moment fertig geworden: das bleibt fertig, „Verwerfen“ löschte sonst die gespeicherte Datei
                val open=task?.optString("status")=="RUNNING"
                withContext(NonCancellable+Dispatchers.IO) {task?.let {keep(it,if(paused && open) "PAUSED" else null)}}
                if(timedOut && open) message=strings.getString(R.string.backup_interrupted)
                throw e
            } catch(e:Exception) {
                TaskRecovery.automatic(this@BackupService,"backup",false)
                withContext(Dispatchers.IO) {task?.let {keep(it,"FAILED")}}
                message=e.userMessage(strings,if(isArchive()) R.string.archive_failed else R.string.backup_failed)
            } catch(e:VirtualMachineError) { // auch StackOverflowError aus tief verschachteltem JSON, sonst Absturzschleife über TaskRecovery
                TaskRecovery.automatic(this@BackupService,"backup",false)
                withContext(Dispatchers.IO) {task?.let {keep(it,"FAILED")}}
                message=strings.getString(if(isArchive()) R.string.archive_failed else R.string.backup_failed)
            } finally {
                val status=task?.optString("status")
                BackupController.update(BackupController.state.value.copy(running=false,interrupted=status in listOf("RUNNING","PAUSED","FAILED"),event=BackupController.state.value.event+1,message=message))
                de.luma.gallery.data.showDoneNotice(this@BackupService,"gimbo-backup",2115,strings.getString(R.string.backup_title),message)
                stopForeground(STOP_FOREGROUND_REMOVE);job=null;wake.release();stopSelf()
            }
        }
        return START_STICKY
    }
    override fun onTimeout(startId:Int,fgsType:Int) {timedOut=true;TaskRecovery.automatic(this,"backup",false);job?.cancel();stopSelf()}
    override fun onDestroy() {scope.cancel();wake.release();super.onDestroy()}
    companion object {const val PAUSE="de.luma.gallery.PAUSE_BACKUP"}
}
