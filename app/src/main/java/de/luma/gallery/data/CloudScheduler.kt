package de.luma.gallery.data

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.*
import de.luma.gallery.MainActivity
import de.luma.gallery.R
import de.luma.gallery.localization.localizedResources
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

object CloudScheduler {
    private const val PERIODIC="luma-cloud-periodic"
    internal const val MANUAL="luma-cloud-manual"
    private const val LOCAL_AUTHORITY="com.android.externalstorage.documents"
    fun configure(context:Context,config:CloudStatus,delayed:Boolean=false) {
        val manager=WorkManager.getInstance(context)
        if(!config.automatic || config.tree==null) {manager.cancelUniqueWork(PERIODIC);return}
        val constraints=Constraints.Builder().setRequiredNetworkType(network(config))
            .setRequiresCharging(config.charging).setRequiresBatteryNotLow(true).build()
        manager.enqueueUniquePeriodicWork(PERIODIC,ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<CloudBackupWorker>(config.hours.toLong(),TimeUnit.HOURS).setConstraints(constraints)
                .apply {if(delayed) setInitialDelay(config.hours.toLong(),TimeUnit.HOURS)}.build())
    }
    internal fun network(config:CloudStatus)=if(config.tree?.let {android.net.Uri.parse(it).authority}==LOCAL_AUTHORITY) NetworkType.NOT_REQUIRED else if(config.wifi) NetworkType.UNMETERED else NetworkType.CONNECTED
    internal fun manualPolicy(states:List<WorkInfo.State>)=if(states.any {it==WorkInfo.State.RUNNING}) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
    // Auch von Hand gestartet gilt „Nur ohne Volumenbegrenzung“: sonst gingen Gigabytes über mobile Daten
    internal fun manualRequest(config:CloudStatus)=OneTimeWorkRequestBuilder<CloudBackupWorker>().addTag(MANUAL)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(network(config)).build()).build()
    fun now(context:Context,config:CloudStatus) {
        val manager=WorkManager.getInstance(context);val existing=manager.getWorkInfosForUniqueWork(MANUAL)
        existing.addListener({
            val policy=try {manualPolicy(existing.get().map {it.state})} catch(_:Exception) {ExistingWorkPolicy.KEEP}
            manager.enqueueUniqueWork(MANUAL,policy,manualRequest(config))
        },Runnable::run)
    }
    // Bricht nur den laufenden Lauf ab; die automatische Sicherung bleibt eingeschaltet (dafür gibt es den eigenen Schalter)
    fun cancel(context:Context) {
        val manager=WorkManager.getInstance(context);manager.cancelUniqueWork(MANUAL)
        val periodic=manager.getWorkInfosForUniqueWork(PERIODIC)
        periodic.addListener({
            // Ein laufender geplanter Lauf endet nur mit seiner Planung: gleich neu planen, erst nach dem Intervall wieder starten
            if(runCatching {periodic.get()}.getOrDefault(emptyList()).any {it.state==WorkInfo.State.RUNNING}) {
                manager.cancelUniqueWork(PERIODIC);configure(context,CloudBackup(context).status(),delayed=true)
            }
        },Runnable::run)
    }
    fun observe(context:Context)=kotlinx.coroutines.flow.combine(WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(MANUAL),
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(PERIODIC)) { a,b -> a+b }
    fun trash(context:Context) { WorkManager.getInstance(context).enqueueUniquePeriodicWork("luma-trash-reminder",ExistingPeriodicWorkPolicy.KEEP,
        PeriodicWorkRequestBuilder<TrashReminderWorker>(24,TimeUnit.HOURS).build()) }
}
class CloudBackupWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    private val strings get()=localizedResources(applicationContext)
    private fun notice(done:Int=0,total:Int=0,name:String=""):ForegroundInfo {
        val manager=applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("luma-cloud",strings.getString(R.string.cloud_title),NotificationManager.IMPORTANCE_LOW))
        val pending=PendingIntent.getActivity(applicationContext,22,Intent(applicationContext,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification=NotificationCompat.Builder(applicationContext,"luma-cloud").setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(applicationContext))
            .setContentTitle(strings.getString(R.string.cloud_title)).setContentText(strings.getString(R.string.cloud_progress,done,total,name)).setContentIntent(pending)
            .setOngoing(true).setProgress(total,done,total==0).build()
        return ForegroundInfo(2003,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
    override suspend fun getForegroundInfo()=notice()
    private var foreground=false
    private var shown=0L
    private suspend fun promote() {
        foreground=try {setForeground(notice());true} catch(e:CancellationException) {throw e} catch(_:IllegalStateException) {false}
    }
    private fun show(done:Int,total:Int,name:String) {
        val now=android.os.SystemClock.elapsedRealtime()
        if(!foreground || now-shown<500 && done<total) return
        shown=now
        if(android.os.Build.VERSION.SDK_INT>=33 && androidx.core.content.ContextCompat.checkSelfPermission(applicationContext,android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED) return
        try {applicationContext.getSystemService(NotificationManager::class.java).notify(2003,notice(done,total,name).notification)} catch(_:SecurityException) {}
    }
    override suspend fun doWork():Result {
        val repository=CloudBackup(applicationContext)
        if(repository.status().tree==null) return Result.failure()
        return try {
            promote()
            var reported=0L
            repository.synchronize { done,total,name -> show(done,total,name)
                val now=android.os.SystemClock.elapsedRealtime();if(now-reported>=500 || done>=total) {reported=now;setProgress(workDataOf("done" to done,"total" to total,"name" to name))} }
            de.luma.gallery.Notices.cloud(applicationContext,false)
            Result.success()
        } catch(e:CancellationException) {
            if(isStopped && (android.os.Build.VERSION.SDK_INT<31 || stopReason!=WorkInfo.STOP_REASON_CANCELLED_BY_APP)) runCatching {repository.message(strings.getString(R.string.cloud_interrupted))}
            throw e
        }
        catch(e:Exception) {
            val text=e.userMessage(strings,R.string.cloud_failed);repository.message(text)
            if(runAttemptCount>=2) {de.luma.gallery.Notices.cloud(applicationContext,true,text);Result.failure()} else Result.retry()
        }
    }
}
class TrashReminderWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val context=applicationContext
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {TileCache.of(context).removeVanished(context)}
        if(android.os.Build.VERSION.SDK_INT<30) return Result.success()
        return try {
            val due=TrashRetention(context).due(TrashRepository(context).load().items)
            if(due.isNotEmpty()) {
                val strings=localizedResources(context);val manager=context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel("luma-trash",strings.getString(R.string.trash),NotificationManager.IMPORTANCE_DEFAULT))
                val pending=PendingIntent.getActivity(context,23,Intent(context,MainActivity::class.java).setAction("de.luma.gallery.OPEN_TRASH").putExtra(de.luma.gallery.EXTRA_OPEN,de.luma.gallery.OPEN_TRASH),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                try {manager.notify(2004,NotificationCompat.Builder(context,"luma-trash").setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(context)).setContentTitle(strings.getString(R.string.trash_due_title))
                    .setContentText(strings.getQuantityString(R.plurals.trash_due_hint,due.size,due.size)).setContentIntent(pending).setAutoCancel(true).build())}catch(_:SecurityException) { }
            };Result.success()
        } catch(e:CancellationException) {throw e} catch(_:Exception) {Result.retry()}
    }
}
