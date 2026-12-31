package de.luma.gallery

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import de.luma.gallery.data.*
import de.luma.gallery.localization.localizedResources
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.*


// „Kein Platz“ vom System, auch eingepackt (Media3, Streams): ein großes Video gibt seine Teildatei danach frei, die Platzprüfung allein sähe dann wieder genug
internal fun noSpace(error: Throwable): Boolean = generateSequence(error) { it.cause }.take(8).any {
    (it as? android.system.ErrnoException)?.errno == android.system.OsConstants.ENOSPC || it.message.orEmpty().contains("ENOSPC") || it.message.orEmpty().contains("No space left")
}

// Der wahre Grund gehört in Meldung und Protokoll: „Speicher prüfen“ bei jedem Fehler schickte auf die falsche Fährte
internal fun exportFailure(error: Throwable, strings: android.content.res.Resources): String {
    android.util.Log.e("GimboExport", "Export failed", error)
    return if (error !is de.luma.gallery.localization.ResourceFailure && noSpace(error)) strings.getString(R.string.export_no_space)
        else error.userMessage(strings, strings.getString(R.string.export_failed_reason, error.javaClass.simpleName))
}

class ExportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val wake by lazy { TaskWakeLock(this,"export") }
    private var cancelRequested = false
    private val strings get() = localizedResources(this)
    private val manager get() = getSystemService(NotificationManager::class.java)
    // Fehler am Ziel (Datei nicht anlegbar, Speicher fast voll) unterbrechen wie bisher, damit „Fortsetzen“ nach dem Freiräumen greift.
    // Fehlt die Standortfreigabe, scheitert jedes weitere Bild genauso: anhalten, damit „Fortsetzen“ nach dem Erlauben greift.
    // Alles andere liegt am einzelnen Bild und wird übersprungen. Nur statfs, kein Zugriff auf Anbieter: läuft im Hauptthread
    internal fun targetFailure(error: Exception): Boolean {
        if ((error as? de.luma.gallery.localization.ResourceFailure)?.messageRes in setOf(R.string.storage_unavailable, R.string.file_create_failed, R.string.metadata_permission_required)) return true
        if (noSpace(error)) return true
        @Suppress("DEPRECATION") val shared = android.os.Environment.getExternalStorageDirectory()
        return runCatching { shared.usableSpace < LOW_SPACE || cacheDir.usableSpace < LOW_SPACE }.getOrDefault(false)
    }

    // Die Collage schließt beim Start und ein Stapel hat Fertiges hinter sich: beide bleiben fortsetzbar
    private fun repeatable(request: ExportRequest?) = request != null && !request.overwrite && request.collage == null && request.outputCount == 1

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); manager.createNotificationChannel(NotificationChannel(CHANNEL, strings.getString(R.string.export_channel), NotificationManager.IMPORTANCE_LOW)) }
    private fun notification(progress: Int? = null, completed: Int = 0, total: Int = 1) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(this)).setContentTitle(strings.getString(R.string.export_notification_title))
        .setContentText(strings.getString(R.string.export_count, completed, total))
        .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        .setOngoing(true).setOnlyAlertOnce(true).setProgress(100, progress ?: 0, progress == null)
        .addAction(0, strings.getString(R.string.cancel), PendingIntent.getService(this, 2, Intent(this, ExportService::class.java).setAction(CANCEL), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build()
    // Nicht über ServiceCompat: das kennt „mediaProcessing“ nicht, streicht den Typ, und Android 15+ verbietet den Start ohne Typ
    private fun goForeground() {
        if (Build.VERSION.SDK_INT >= 35) try { startForeground(NOTICE, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING); return }
            catch (error: Exception) { android.util.Log.w("GimboExport", "mediaProcessing refused", error) } // etwa das Tageslimit: dataSync hat ein eigenes
        startForeground(NOTICE, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCEL) { TaskRecovery.automatic(this,"export",false); cancelRequested = true; job?.cancel(); if (job == null) stopSelf(); return START_NOT_STICKY }
        if (job != null) return START_STICKY
        // Neustart durch Android nach Prozessende zählt wie ein automatischer Anlauf
        if(intent==null && !(TaskRecovery.eligible(this,"export") && TaskRecovery.attempt(this,"export"))) {stopSelf();return START_NOT_STICKY}
        try { goForeground() } catch (error: Exception) {
            val old = ExportController.state.value
            ExportController.update(old.copy(running = false, interrupted = true, event = old.event + 1,
                message = exportFailure(error, strings)))
            stopSelf(); return START_NOT_STICKY
        }
        wake.acquire()
        ExportController.update(ExportController.state.value.copy(running=true,interrupted=false))
        cancelRequested = false
        job = scope.launch {
            var request: ExportRequest? = null
            var success = false
            var canceled = false
            var restoredAsCopy = false
            var fileReplaced=false
            var notice=false
            var message: String? = null
            try {
                ExportController.markServiceRunning()
                val task = requireNotNull(ExportController.read(this@ExportService))
                request = task
                // Von Android neu gestartet: die Oberfläche weiß sonst nicht, dass ein Original ersetzt wird, und ließe den Editor mit der alten Fassung offen
                if(task.overwrite) task.items.single().let {item->ExportController.update(ExportController.state.value.copy(overwriting=true,overwritingSourceId=item.id,pendingOverwrite=item.uri))}
                val repository = GalleryRepository(this@ExportService)
                for (index in task.completed until task.outputCount) {
                    ensureActive()
                    val current = task.items[index]
                    ExportController.update(ExportController.state.value.copy(running = true, completed = index, total = task.outputCount, percent = null, interrupted = false))
                    manager.notify(NOTICE, notification(null, index, task.outputCount))
                    val outputName = task.outputName(index)
                    // Im Stapel ein unlesbares Bild überspringen: sonst scheiterte jedes Fortsetzen am selben Bild und der Auftrag sperrte jeden neuen Export
                    val batch=!task.overwrite && task.collage==null && task.outputCount>1
                    var skipped=request?.skipped ?: task.skipped
                    try {
                    if(task.overwrite) SafeReplacement(this@ExportService).replace(task,progress={percent->ExportController.update(ExportController.state.value.copy(percent=percent))},onCommitted={fileReplaced=true})
                    else if(task.collage!=null) repository.exportCollage(task.items,task.collage,task.options,outputName)
                    else if (task.photo != null) repository.exportPhoto(current, task.photo, task.options, outputName)
                    else {
                        val recipe = requireNotNull(task.video)
                        if (repository.exportExists(true, "$outputName.mp4") == null) {
                            val file = VideoExporter(this@ExportService).export(current, recipe) { percent ->
                                val old = ExportController.state.value
                                if (old.percent != percent) {
                                    ExportController.update(old.copy(percent = percent)); manager.notify(NOTICE, notification(percent, index, task.outputCount))
                                }
                            }
                            try { repository.saveVideoFile(file, outputName) } finally { file.delete() }
                        }
                    }
                    } catch (error: Exception) { if (error is CancellationException || !batch || targetFailure(error)) throw error; skipped++ }
                    catch (error: OutOfMemoryError) { if (!batch) throw error; skipped++ }
                    val finished = task.copy(completed = index + 1, skipped = skipped)
                    request = finished
                    ExportController.write(this@ExportService, finished)
                    TaskRecovery.progressed(this@ExportService,"export")
                    if(task.overwrite) SafeReplacement(this@ExportService).cleanup(task.id)
                }
                success = true
                val skipped = request?.skipped ?: 0
                message = strings.getQuantityString(R.plurals.saved_files, task.outputCount - skipped, task.outputCount - skipped) +
                    (if (skipped > 0) " " + strings.getQuantityString(R.plurals.vault_items_failed, skipped, skipped) else "")
            } catch (error: CancellationException) {
                withContext(NonCancellable) {
                    val task=request
                    if(task?.overwrite==true && SafeReplacement(this@ExportService).hasCommitted(task.id)) {
                        try {
                            val finished=task.copy(completed=task.outputCount)
                            ExportController.write(this@ExportService,finished);request=finished;success=true
                            message=strings.getQuantityString(R.plurals.saved_files,task.outputCount,task.outputCount)
                        } catch(e:Exception) {message=exportFailure(e,strings)}
                    } else {
                        // Ein Prozessende traf das Original halb geschrieben, und der Abbruch kommt vor dem Zurückspielen: erst wiederherstellen,
                        // die Sicherung ist die einzige ganze Fassung. Ohne gelesenen Auftrag oder bei einem Fehler bleibt er fortsetzbar
                        var why=SafeReplacement.Restored.GONE
                        val safe=task!=null && (!task.overwrite || try {restoredAsCopy=SafeReplacement(this@ExportService).recover(task.id) {why=it}!=null;true} catch(e:Exception) {false})
                        canceled=(cancelRequested || restoredAsCopy) && safe;message=strings.getString(if(restoredAsCopy) why.message else if(canceled) R.string.export_canceled else R.string.export_interrupted)}
                }
                if(!success) throw error
            }
            catch (error: Exception) {
                TaskRecovery.automatic(this@ExportService,"export",false); message = exportFailure(error, strings)
                // Verlustfreies Überschreiben unmöglich oder die Datei samt Original schon anders gesichert: endgültig beenden, sonst blockiert der Auftrag das empfohlene „als Kopie speichern“
                val reason = (error as? de.luma.gallery.localization.ResourceFailure)?.messageRes
                if (request?.overwrite == true && reason in SafeReplacement.finalFailures) canceled = true
                restoredAsCopy = canceled && reason != R.string.overwrite_full_quality_hint
                // Am einzelnen Bild gescheitert: Fortsetzen träfe denselben Fehler, und die Bearbeitung ist je Medium gespeichert. Nicht jeden weiteren Export sperren
                if (repeatable(request) && !targetFailure(error)) { canceled = true; notice = true }
            }
            catch (error: VirtualMachineError) { TaskRecovery.automatic(this@ExportService,"export",false); message = strings.getString(R.string.image_memory_limit)
                if (repeatable(request)) { canceled = true; notice = true } }
            finally {
                if (success || canceled) {TaskRecovery.automatic(this@ExportService,"export",false);ExportController.remove(this@ExportService);request?.takeIf {it.overwrite}?.let {SafeReplacement(this@ExportService).cleanup(it.id)}}
                val old = ExportController.state.value
                ExportController.update(old.copy(running = false, percent = null, interrupted = !success && !canceled,
                    completed = request?.completed ?: old.completed, event = old.event + 1, message = message,fileReplaced=fileReplaced))
                // Wer im Hintergrund ist, muss erfahren, dass das Original jetzt als neue Datei in „Gimbo Galerie“ liegt
                if(!canceled || restoredAsCopy || notice) de.luma.gallery.data.showDoneNotice(this@ExportService,CHANNEL,NOTICE+100,strings.getString(R.string.export_channel),message)
                stopForeground(STOP_FOREGROUND_REMOVE); job = null; stopSelf()
            }
        }
        return START_STICKY
    }
    override fun onTimeout(startId: Int, fgsType: Int) { job?.cancel(); stopSelf() }
    override fun onDestroy() { scope.cancel(); wake.release(); super.onDestroy() }
    companion object { const val START = "de.luma.gallery.EXPORT"; const val CANCEL = "de.luma.gallery.CANCEL_EXPORT"; private const val CHANNEL = "luma-exports"; private const val NOTICE = 2001; private const val LOW_SPACE = 64L * 1024 * 1024 }
}
