package de.luma.gallery

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import de.luma.gallery.data.*
import de.luma.gallery.localization.localizedResources
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.*

class VaultService:Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var job:Job?=null
    private var paused=false
    private var lastStart=0
    private var shown=0L
    private val wake by lazy {TaskWakeLock(this,"vault")}
    private val strings get()=localizedResources(this)
    override fun onCreate() {super.onCreate();getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("gimbo-vault",strings.getString(R.string.vault_title),NotificationManager.IMPORTANCE_LOW))}
    private fun notice():Notification {
        val state=VaultController.state.value
        return NotificationCompat.Builder(this,"gimbo-vault").setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(this)).setContentTitle(strings.getString(when(state.operation) {"DELETE"->R.string.vault_deleting;"EXPORT"->R.string.vault_restoring;else->R.string.vault_importing}))
            .setContentText(strings.getString(R.string.review_progress,state.done,state.total)).setProgress(state.total,state.done,state.total==0).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this,60,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(0,strings.getString(R.string.background_pause),PendingIntent.getService(this,61,Intent(this,VaultService::class.java).setAction(PAUSE),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
    }
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
        lastStart=maxOf(lastStart,startId)
        if(intent?.action==PAUSE) {TaskRecovery.automatic(this,"vault",false);paused=true;job?.cancel();if(job==null) stopSelf(lastStart);return START_NOT_STICKY}
        if(job!=null) return START_NOT_STICKY
        val master=VaultController.takeProcessingKey() ?: run {VaultController.update {it.copy(running=false)};stopSelf(lastStart);return START_NOT_STICKY}
        try {ServiceCompat.startForeground(this,2016,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)}
        // Von Android abgelehnt (z. B. Zeitbudget erschöpft): nicht bei jedem Entsperren automatisch neu starten und wieder scheitern
        catch(e:Exception) {TaskRecovery.automatic(this,"vault",false);master.fill(0);VaultController.update {it.copy(running=false,error=e.userMessage(strings,R.string.vault_failed),result=e.userMessage(strings,R.string.vault_failed))};stopSelf(lastStart);return START_NOT_STICKY}
        paused=false;wake.acquire()
        job=scope.launch {
            val repository=VaultRepository(this@VaultService)
            var task:org.json.JSONObject?=null
            try {
                withContext(Dispatchers.IO) {
                    de.luma.gallery.data.VaultInbox.folder(this@VaultService) // holt Kopien aus 2.1.0 aus dem Cache, bevor der Auftrag sie öffnet
                    val request=requireNotNull(repository.pending(master));task=request
                    val media=request.getJSONArray("media")
                    val exporting=request.optString("operation")=="EXPORT"
                    val deleting=request.optString("operation")=="DELETE"
                    val vaultItems=if(exporting) repository.items(master).associateBy {it.id} else emptyMap()
                    var failed=request.optInt("failed",0);var saved=android.os.SystemClock.elapsedRealtime()
                    for(index in request.getInt("done") until media.length()) {
                        ensureActive();val source=media.getJSONObject(index)
                        try {
                            if(deleting) repository.removeId(source.getString("id"))
                            else if(exporting) repository.restore(master,requireNotNull(vaultItems[source.getString("id")]))
                            else RecipeJson.readMedia(source.getJSONObject("source")).let {media->repository.import(master,source.getString("id"),media);de.luma.gallery.data.VaultInbox.discard(this@VaultService,media.uri)}
                        } catch(e:Exception) {
                            // Fehlt die Standortfreigabe, scheitert jeder weitere Eintrag genauso: anhalten und den Grund nennen, die Aufgabe bleibt zum Fortsetzen
                            if(e is CancellationException || (e as? de.luma.gallery.localization.ResourceFailure)?.messageRes==R.string.vault_location_required) throw e
                            // Voller Speicher ebenso: sonst schlügen alle restlichen Einträge fehl und die Aufgabe (samt geteilter Kopien) wäre weg
                            if(de.luma.gallery.noSpace(e)) de.luma.gallery.localization.messageError(R.string.vault_space_needed)
                            failed++
                        } catch(_:OutOfMemoryError) {failed++}
                        request.put("done",index+1).put("failed",failed)
                        // Höchstens alle 2 s sichern: Pause sichert den Stand ohnehin, nach einem Absturz sind Import, Löschen und Wiederherstellen wiederholbar
                        if(android.os.SystemClock.elapsedRealtime()-saved>=2000) {repository.seal(master,"pending",request);saved=android.os.SystemClock.elapsedRealtime()}
                        VaultController.update {it.copy(done=index+1,total=media.length(),running=true)}
                        // Wie Sicherung und Übertragung höchstens alle 500 ms, sonst bremst die Benachrichtigung viele kleine Einträge aus
                        val now=android.os.SystemClock.elapsedRealtime()
                        if(now-shown>=500 || index+1>=media.length()) {shown=now;runCatching {getSystemService(NotificationManager::class.java).notify(2016,notice())}}
                    }
                    repository.clearPending();task=null;TaskRecovery.automatic(this@VaultService,"vault",false)
                    val result=if(failed>0) strings.getQuantityString(R.plurals.vault_items_failed,failed,failed) else null
                    VaultController.update {it.copy(pending=false,error=result,result=result)};VaultController.refresh(this@VaultService)
                }
            } catch(e:CancellationException) {
                withContext(NonCancellable+Dispatchers.IO) {task?.let {it.put("paused",paused);runCatching {repository.seal(master,"pending",it)}}}
                throw e
            } catch(e:Exception) {
                withContext(NonCancellable+Dispatchers.IO) {task?.let {runCatching {repository.seal(master,"pending",it)}}}
                TaskRecovery.automatic(this@VaultService,"vault",false);val reason=e.userMessage(strings,R.string.vault_failed);VaultController.update {it.copy(error=reason,result=reason)}}
            catch(e:OutOfMemoryError) {TaskRecovery.automatic(this@VaultService,"vault",false);val reason=strings.getString(R.string.image_memory_limit);VaultController.update {it.copy(error=reason,result=reason)}}
            finally {
                master.fill(0);wake.release()
                if(task==null || !paused) de.luma.gallery.data.showDoneNotice(this@VaultService,"gimbo-vault",2116,strings.getString(R.string.vault_title),VaultController.state.value.result ?: strings.getString(if(task==null) R.string.vault_finished else R.string.vault_interrupted),
                    // Fehlschläge zeigt nur der offene Tresor: ist er zu, auch bei offener App melden
                    always=VaultController.state.value.let {it.result!=null && !it.unlocked})
                stopForeground(STOP_FOREGROUND_REMOVE);job=null;VaultController.update {it.copy(running=false)};stopSelf(lastStart)
            }
        }
        return START_NOT_STICKY
    }
    override fun onTimeout(startId:Int,fgsType:Int) {TaskRecovery.automatic(this,"vault",false);job?.cancel();stopSelf()}
    override fun onDestroy() {scope.cancel();wake.release();super.onDestroy()}
    companion object {const val PAUSE="de.luma.gallery.PAUSE_VAULT"}
}
