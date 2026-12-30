package de.luma.gallery.data

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.*
import de.luma.gallery.MainActivity
import de.luma.gallery.R
import de.luma.gallery.localization.localizedResources
import de.luma.gallery.localization.userMessage
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AnalysisController {
    private val mutex=Mutex()
    private val revision=java.util.concurrent.atomic.AtomicLong()
    private val changes=MutableSharedFlow<Unit>(replay=1,extraBufferCapacity=1)
    internal fun changed() {changes.tryEmit(Unit)}
    private fun name(kind:AnalysisKind)="gimbo-analysis-${kind.name}"
    private fun enqueue(context:Context,task:AnalysisTask,policy:ExistingWorkPolicy) {
        val request=OneTimeWorkRequestBuilder<AnalysisWorker>().setInputData(workDataOf("kind" to task.kind.name,"task" to task.id))
            .setBackoffCriteria(BackoffPolicy.LINEAR,10,TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(name(task.kind),policy,request)
    }
    suspend fun recover(context:Context)=mutex.withLock {withContext(Dispatchers.IO) {
        AnalysisStore(context).use {store->AnalysisKind.entries.forEach {kind->store.task(kind)?.takeIf {it.active}?.let {enqueue(context,it,ExistingWorkPolicy.KEEP)}}}
        changed()
    }}
    suspend fun start(context:Context,kind:AnalysisKind,media:List<GalleryMedia>,similar:Boolean=false,archived:Boolean=false)=mutex.withLock {withContext(Dispatchers.IO) {
        AnalysisStore(context).use {store->
            if(store.task(kind)?.active==true) return@use
            val sources=if(kind==AnalysisKind.MOODS) MoodAnalysis.sources(media) else media.filter {!it.isVideo}.distinctBy {it.uri}
            val task=store.create(kind,sources,similar,archived)
            enqueue(context,task,ExistingWorkPolicy.REPLACE)
        }
        changed()
    }}
    suspend fun resume(context:Context,kind:AnalysisKind)=mutex.withLock {withContext(Dispatchers.IO) {
        AnalysisStore(context).use {store->store.task(kind)?.takeIf {!it.active && it.status!=AnalysisStatus.COMPLETE}?.let {task->
            if(store.transition(task,AnalysisStatus.QUEUED)) enqueue(context,task,ExistingWorkPolicy.REPLACE)
        }}
        changed()
    }}
    suspend fun pause(context:Context,kind:AnalysisKind)=mutex.withLock {withContext(Dispatchers.IO) {
        AnalysisStore(context).use {it.pause(kind)}
        WorkManager.getInstance(context).cancelUniqueWork(name(kind)).result.get()
        changed()
    }}
    suspend fun reset(context:Context,kind:AnalysisKind)=mutex.withLock {withContext(Dispatchers.IO) {
        AnalysisStore(context).use {store->if(store.task(kind)?.active!=true) store.clear(kind)}
        changed()
    }}
    suspend fun removeDuplicateMembers(context:Context,ids:Set<String>)=mutex.withLock {withContext(Dispatchers.IO) {
        if(AnalysisStore(context).use {it.removeMembers(AnalysisKind.DUPLICATES,ids)}) {revision.incrementAndGet();changed()}
    }}
    /** Gemerkte Prüfwerte verwerfen: diese Dateien haben sich trotz gleicher Größe und Änderungszeit geändert. */
    suspend fun forgetPrints(context:Context,media:List<GalleryMedia>)=withContext(Dispatchers.IO) {AnalysisStore(context).use {it.forgetPrints(media)}}
    internal fun continueLater(context:Context,task:AnalysisTask)=enqueue(context,task,ExistingWorkPolicy.APPEND_OR_REPLACE)
    fun observe(context:Context,kind:AnalysisKind):Flow<AnalysisSnapshot> {
        var last:AnalysisSnapshot?=null
        return flow {
            var previous:AnalysisTask?=null
            var seen=-1L
            var cached=AnalysisSnapshot()
            combine(changes.onStart {emit(Unit)},WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(name(kind))) {_,_->Unit}
                .collect {
                    val current=revision.get()
                    val snapshot=withContext(Dispatchers.IO) {AnalysisStore(context).use {store->
                        val task=store.task(kind)
                        if(task==previous && current==seen) cached else store.snapshot(kind)
                    }}
                    previous=snapshot.task;seen=current;cached=snapshot;last=snapshot;emit(snapshot)
                }
        }.retryWhen {error,attempt->
            if(error is CancellationException) return@retryWhen false
            val strings=localizedResources(context)
            val message=if(error is OutOfMemoryError) strings.getString(R.string.image_memory_limit) else error.userMessage(strings,R.string.background_task_failed)
            emit(failedSnapshot(last,message))
            delay(minOf(30_000L,1_000L shl attempt.coerceAtMost(5L).toInt()))
            true
        }.distinctUntilChanged()
    }
    internal fun failedSnapshot(last:AnalysisSnapshot?,message:String)=(last ?: AnalysisSnapshot()).let {it.copy(task=it.task?.copy(error=message),error=message)}
}

// Die Zeitscheibe zählt erst ab dem ersten noch nicht gespeicherten Eintrag: das Nachladen der Zwischenstände (beim Vergleich
// samt neuer Gruppierung) dauert bei großen Bibliotheken selbst Minuten und dürfte sonst jede Scheibe ohne Fortschritt aufbrauchen
internal class SliceBudget(private val limit:Long,private val clock:()->Long=SystemClock::elapsedRealtime) {
    @Volatile private var started:Long?=null
    @Synchronized fun fresh() {if(started==null) started=clock()}
    val exceeded get()=started?.let {clock()-it>limit}==true
}
internal fun DuplicateScanner.Checkpoints.counting(budget:SliceBudget):DuplicateScanner.Checkpoints=object:DuplicateScanner.Checkpoints by this {
    override fun file(media:GalleryMedia,original:Boolean)=this@counting.file(media,original).also {if(!it.first) budget.fresh()}
    override fun visual(media:GalleryMedia)=this@counting.visual(media).also {if(!it.first) budget.fresh()}
}

class AnalysisWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    private val kind get()=AnalysisKind.valueOf(requireNotNull(inputData.getString("kind")))
    private val strings get()=localizedResources(applicationContext)
    private fun notice(task:AnalysisTask?=null):ForegroundInfo {
        val manager=applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("gimbo-analysis",strings.getString(R.string.background_tasks),NotificationManager.IMPORTANCE_LOW))
        val intent=Intent(applicationContext,MainActivity::class.java).putExtra("gimbo.analysis",kind.name)
        val pending=PendingIntent.getActivity(applicationContext,30+kind.ordinal,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification=NotificationCompat.Builder(applicationContext,"gimbo-analysis").setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(applicationContext))
            .setContentTitle(strings.getString(if(kind==AnalysisKind.DUPLICATES) R.string.duplicates_title else R.string.moods_title))
            .setContentText(if(task==null) strings.getString(R.string.background_continues) else (if(kind==AnalysisKind.DUPLICATES) strings.getString(if(task.comparing) R.string.duplicates_comparing else R.string.duplicates_hashing)+" " else "")+strings.getString(R.string.review_progress,task.done,task.total))
            .setContentIntent(pending).setOnlyAlertOnce(true).setOngoing(true).setProgress(task?.total?:0,task?.done?:0,task==null || task.total==0)
            .addAction(0,strings.getString(R.string.background_pause),PendingIntent.getBroadcast(applicationContext,40+kind.ordinal,Intent(applicationContext,de.luma.gallery.AnalysisActionReceiver::class.java).putExtra("kind",kind.name),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
        return ForegroundInfo(2010+kind.ordinal,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
    override suspend fun getForegroundInfo()=notice()
    // Abschluss als eigene Meldung, die Fortschrittsmeldung verschwindet mit dem Dienst
    private fun finished(text:String)=showDoneNotice(applicationContext,"gimbo-analysis",2020+kind.ordinal,strings.getString(if(kind==AnalysisKind.DUPLICATES) R.string.duplicates_title else R.string.moods_title),text,always=true)
    override suspend fun doWork():Result = withContext(Dispatchers.IO) {
        AnalysisStore(applicationContext).use {store->
            val initial=store.task(kind) ?: return@withContext Result.success()
            if(initial.id!=inputData.getString("task") || !initial.active) return@withContext Result.success()
            if(!store.transition(initial,AnalysisStatus.RUNNING)) return@withContext Result.success()
            var task=store.task(kind) ?: return@withContext Result.success()
            AnalysisController.changed()
            val budget=SliceBudget(SLICE)
            var lastNotice=0L
            fun progress(comparing:Boolean,done:Int,total:Int) {
                if(budget.exceeded) throw AnalysisYield()
                if(task.comparing && !comparing) return
                val completed=(if(task.comparing==comparing) maxOf(task.done,done) else done).coerceAtMost(total)
                val phase=task.comparing!=comparing
                task=task.copy(comparing=comparing,done=completed,total=total)
                // Höchstens alle 250 ms in die Datenbank (vorher je Foto ein Schreibvorgang); Fortsetzen nutzt ohnehin die Zwischenstände
                if(phase || SystemClock.elapsedRealtime()-lastNotice>=250 || done==total) {
                    store.progress(task,comparing,completed,total)
                    AnalysisController.changed();lastNotice=SystemClock.elapsedRealtime()
                }
            }
            try {
                val foreground=try {setForeground(notice(task));true} catch(e:Exception) {if(e is CancellationException) throw e;false}
                // Ohne Vordergrunddienst (Neustart nach 4 Minuten im Hintergrund, ab Android 12 verboten) bleibt der Fortschritt als normale Meldung sichtbar
                val manager=applicationContext.getSystemService(NotificationManager::class.java)
                fun show(info:ForegroundInfo)=try {manager.notify(info.notificationId,info.notification)} catch(_:SecurityException) {}
                if(!foreground) show(notice(task))
                val noticeJob=launch {while(isActive) {delay(1500);try {notice(store.task(kind)).let {if(foreground) setForeground(it) else show(it)}} catch(e:Exception) {if(e is CancellationException) throw e}}}
                try {
                    val sources=store.sources(task)
                    if(kind==AnalysisKind.DUPLICATES) {
                        val report=DuplicateScanner.scan(applicationContext,sources,task.similar,store.checkpoints(task).counting(budget),::progress)
                        ensureActive();store.complete(task,report)
                        finished(if(report.groups.isEmpty()) strings.getString(R.string.duplicates_none) else strings.getString(R.string.duplicates_finished,strings.getQuantityString(R.plurals.duplicates_groups,report.groups.size,report.groups.size)))
                    } else {
                        sources.forEachIndexed {index,media->
                            ensureActive()
                            if(!store.checkpoint(task,"mood",media.uri.toString()).first) {
                                budget.fresh()
                                val photo=store.markedWhile(task,"mood",media.uri.toString()) {MoodAnalysis.analyze(applicationContext,media)}
                                store.saveCheckpoint(task,"mood",media.uri.toString(),photo?.let {JSONObject().put("mood",it.mood.name).put("score",it.score)})
                            }
                            progress(false,index+1,sources.size)
                        }
                        ensureActive();store.complete(task)
                        finished(strings.getString(R.string.moods_finished))
                    }
                } finally {noticeJob.cancelAndJoin();if(!foreground) manager.cancel(2010+kind.ordinal)}
                AnalysisController.changed();Result.success()
            } catch(e:AnalysisYield) {
                store.task(kind)?.takeIf {it.id==task.id && it.active}?.let {if(store.transition(it,AnalysisStatus.QUEUED)) AnalysisController.continueLater(applicationContext,it)}
                AnalysisController.changed();Result.success()
            } catch(e:CancellationException) {
                withContext(NonCancellable) {
                    store.task(kind)?.takeIf {it.id==task.id && it.active}?.let {store.transition(it,AnalysisStatus.QUEUED)}
                    AnalysisController.changed()
                }
                throw e
            } catch(e:OutOfMemoryError) {
                store.task(kind)?.takeIf {it.id==task.id && it.active}?.let {store.transition(it,AnalysisStatus.FAILED,strings.getString(R.string.image_memory_limit))}
                finished(strings.getString(R.string.image_memory_limit))
                AnalysisController.changed();Result.failure()
            } catch(e:Exception) {
                // Ein verbotener Vordergrund-Start landet nicht hier: setForeground fängt ihn oben ab und zeigt nur eine Mitteilung
                store.task(kind)?.takeIf {it.id==task.id && it.active}?.let {store.transition(it,AnalysisStatus.FAILED,e.userMessage(strings,R.string.background_task_failed))}
                finished(e.userMessage(strings,R.string.background_task_failed))
                AnalysisController.changed();Result.failure()
            }
        }
    }
    private class AnalysisYield:Exception()
    companion object {private const val SLICE=4*60*1000L}
}
