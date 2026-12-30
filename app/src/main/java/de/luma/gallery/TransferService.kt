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


class TransferService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val wake by lazy { TaskWakeLock(this,"transfer") }
    private var shown = 0L
    private val strings get() = localizedResources(this)
    private val manager get() = getSystemService(NotificationManager::class.java)
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); manager.createNotificationChannel(NotificationChannel(CHANNEL, strings.getString(R.string.transfer_channel), NotificationManager.IMPORTANCE_LOW)) }
    private fun notification(progress: DocumentTransferProgress? = null): Notification {
        val text = progress?.let { strings.getString(R.string.transfer_notice, it.completed, it.total, it.name) } ?: strings.getString(R.string.folder_scanning)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(this))
            .setContentTitle(strings.getString(R.string.transfer_channel)).setContentText(text).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setProgress(progress?.total ?: 0, progress?.completed ?: 0, progress == null || progress.total == 0)
            .addAction(0, strings.getString(R.string.transfer_pause), PendingIntent.getService(this, 11, Intent(this, TransferService::class.java).setAction(CANCEL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) { TaskRecovery.automatic(this,"transfer",false); job?.cancel(); if (job == null) stopSelf(); return START_NOT_STICKY }
        if (job != null) return START_STICKY
        if(intent==null && !TaskRecovery.eligible(this,"transfer")) {stopSelf();return START_NOT_STICKY}
        try { ServiceCompat.startForeground(this, NOTICE, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
        // Von Android abgelehnt oder Zeitbudget erschöpft: nicht bei jedem Öffnen automatisch neu starten und wieder scheitern
        catch (e: Exception) { TaskRecovery.automatic(this,"transfer",false); finish(false, e.userMessage(strings, R.string.file_action_failed)); stopSelf(); return START_NOT_STICKY }
        wake.acquire()
        TransferController.update(TransferController.state.value.copy(running=true,interrupted=false))
        job = scope.launch {
            var success = false; var skipped = 0; var unchanged = 0; var single = false
            var message = strings.getString(R.string.transfer_interrupted)
            try {
                val progress: suspend (DocumentTransferProgress) -> Unit = { p ->
                    TransferController.update(TransferController.state.value.copy(running = true, progress = p))
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - shown >= 500 || p.completed >= p.total) { shown = now; withContext(Dispatchers.Main) { runCatching { manager.notify(NOTICE, notification(p)) } } }
                }
                val selected = withContext(Dispatchers.IO) { SelectionJournal(this@TransferService).read() }
                val document=withContext(Dispatchers.IO) {DocumentActionJournal(this@TransferService).read()}
                if(document!=null) { single = true; DocumentActionJournal(this@TransferService).run(this@TransferService,document) }
                else if (selected != null) {
                    val transfer = SelectionTransfer(this@TransferService)
                    val sources = transfer.run(selected, progress); skipped = transfer.skipped; unchanged = transfer.unchanged
                    TransferController.update(TransferController.state.value.copy(moveSources=sources))
                    if (!selected.move || sources.isEmpty()) withContext(Dispatchers.IO) { releaseUnusedPermission(this@TransferService, android.net.Uri.parse(selected.tree)) }
                } else {
                    val journal = TransferJournal(this@TransferService)
                    val task = withContext(Dispatchers.IO) { requireNotNull(journal.read()) }
                    ResumableTransfer(this@TransferService) { checkpoint -> withContext(Dispatchers.IO) { journal.write(checkpoint) } }.run(task, progress)
                    skipped = task.nodes.count { it.skipped && !it.directory }
                    withContext(Dispatchers.IO) { journal.delete(); releaseTransferTarget(this@TransferService, task) }
                }
                success = true; message = doneMessage(strings, TransferController.state.value.moveSources.isNotEmpty(), skipped, unchanged)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { TaskRecovery.automatic(this@TransferService,"transfer",false); message = e.userMessage(strings, R.string.file_action_failed) }
            catch (e:OutOfMemoryError) {TaskRecovery.automatic(this@TransferService,"transfer",false);message=strings.getString(R.string.image_memory_limit)}
            // Eine abgelehnte Einzelaktion ist erledigt, nicht unterbrochen: sonst sperrte sie alle weiteren Übertragungen
            finally { finish(success, message, !success && !(single && runCatching { DocumentActionJournal(this@TransferService).read() }.getOrNull() == null)); stopForeground(STOP_FOREGROUND_REMOVE); job = null; stopSelf() }
        }
        return START_STICKY
    }
    private fun finish(success: Boolean, message: String, interrupted: Boolean = !success) {
        if(success) TaskRecovery.automatic(this,"transfer",false)
        val old = TransferController.state.value
        TransferController.update(old.copy(running = false, interrupted = interrupted, progress = if (interrupted) old.progress else null, message = message, event = old.event + 1))
        de.luma.gallery.data.showDoneNotice(this, CHANNEL, NOTICE + 100, strings.getString(R.string.transfer_channel), message)
    }
    override fun onTimeout(startId: Int, fgsType: Int) { TaskRecovery.automatic(this,"transfer",false); job?.cancel(); stopSelf() }
    override fun onDestroy() { scope.cancel(); wake.release(); super.onDestroy() }
    companion object {
        internal fun doneMessage(strings: android.content.res.Resources, waiting: Boolean, skipped: Int, unchanged: Int) = listOfNotNull(
            if (waiting) strings.getString(R.string.transfer_originals_waiting) else strings.getString(R.string.file_action_done) + (if (skipped > 0 || unchanged > 0) "." else ""),
            if (skipped > 0) strings.getQuantityString(R.plurals.transfer_skipped, skipped, skipped) else null,
            if (unchanged > 0) strings.getQuantityString(R.plurals.transfer_unchanged, unchanged, unchanged) else null).joinToString(" ")
        const val START = "de.luma.gallery.TRANSFER"; const val CANCEL = "de.luma.gallery.PAUSE_TRANSFER"; private const val CHANNEL = "luma-transfers"; private const val NOTICE = 2002 }
}
