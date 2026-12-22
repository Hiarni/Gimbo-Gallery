package de.luma.gallery.data

import android.content.Context
import android.os.PowerManager
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object TaskRecovery {
    private val mutex=Mutex()
    private fun preferences(context:Context)=context.getSharedPreferences("gimbo-task-recovery",Context.MODE_PRIVATE)
    // Kein check(): bei vollem Speicher scheitert das Schreiben, und eine Ausnahme hier (oft im catch eines Dienstes) brächte die App bei jedem Start erneut zum Absturz
    internal fun automatic(context:Context,task:String,value:Boolean) {preferences(context).edit().putBoolean(task,value).also {if(!value) it.remove("$task-attempts")}.commit()}
    internal fun eligible(context:Context,task:String)=preferences(context).getBoolean(task,false)
    // Automatische Anläufe ohne Fortschritt: stürzt ein Element nativ ab, liefe die App sonst bei jedem Start erneut in den Absturz
    internal fun attempt(context:Context,task:String):Boolean {
        val count=preferences(context).getInt("$task-attempts",0)
        if(count>=2) return false
        // Ungezählt nie automatisch weiter: sonst gäbe es gerade bei vollem Speicher keine Grenze
        return preferences(context).edit().putInt("$task-attempts",count+1).commit()
    }
    internal fun progressed(context:Context,task:String) {preferences(context).edit().remove("$task-attempts").commit()}
    suspend fun recover(context:Context)=mutex.withLock {
        runCatching {
            ExportController.inspect(context)
            if(eligible(context,"export") && !ExportController.state.value.running && ExportController.read(context)!=null && attempt(context,"export")) ExportController.resume(context)
        }.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}
        runCatching {
            TransferController.inspect(context)
            if(eligible(context,"transfer") && !TransferController.state.value.running && TransferController.state.value.interrupted) TransferController.resume(context)
        }.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}
        runCatching {BackupController.recover(context)}.onFailure {if(it is kotlinx.coroutines.CancellationException) throw it}
    }
}

internal class TaskWakeLock(context:Context,name:String) {
    private val lock=context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"GimboGalerie:$name").apply {setReferenceCounted(false)}
    fun acquire() {lock.acquire(6*60*60*1000L)}
    fun release() {if(lock.isHeld) lock.release()}
}
