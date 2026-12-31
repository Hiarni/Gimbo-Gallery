package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.luma.gallery.GalleryState
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.R
import de.luma.gallery.data.*

@Composable
internal fun GalleryTasks(state:GalleryState,transfer:TransferSnapshot,vm:GalleryViewModel,onFiles:()->Unit,onDuplicates:()->Unit,onMoods:()->Unit,onVault:()->Unit,onCloud:()->Unit={},pill:Boolean=true) {
    val strings=appStrings()
    val context=androidx.compose.ui.platform.LocalContext.current
    val cloudInfos by remember(context) {CloudScheduler.observe(context)}.collectAsState(initial=emptyList())
    // Ein unterbrochenes Überschreiben braucht nach einem Neustart das Schreibrecht neu: erst anfragen, dann fortsetzen oder verwerfen.
    // Beides läuft auch bei Ablehnung weiter: Fortsetzen meldet dann den Fehler, Verwerfen legt das Original als Kopie ab.
    // Die gewählte Aktion übersteht Drehen und Prozessende, solange der Systemdialog offen ist
    var afterGrant by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf<String?>(null)}
    fun act(action:String) {if(action=="resume") vm.resumeExport() else vm.discardExport()}
    val writeRequest=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) {
        afterGrant?.let(::act);afterGrant=null
    }
    fun withWriteAccess(action:String) {
        val uri=state.exportSnapshot.pendingOverwrite
        if(uri==null || android.os.Build.VERSION.SDK_INT<30) {act(action);return}
        try {afterGrant=action;writeRequest.launch(androidx.activity.result.IntentSenderRequest.Builder(android.provider.MediaStore.createWriteRequest(context.contentResolver,listOf(uri)).intentSender).build())}
        catch(_:Exception) {afterGrant=null;act(action)}
    }
    val cloud=cloudInfos.firstOrNull {it.state==androidx.work.WorkInfo.State.RUNNING}
    val vault by VaultController.state.collectAsState()
    val dates by vm.dateTask.collectAsState()
    val duplicate=state.duplicateTask
    val mood=state.moodAnalysis.task
    val duplicatePending=duplicate?.status in listOf(AnalysisStatus.RUNNING,AnalysisStatus.QUEUED,AnalysisStatus.PAUSED,AnalysisStatus.FAILED)
    val moodPending=mood?.status in listOf(AnalysisStatus.RUNNING,AnalysisStatus.QUEUED,AnalysisStatus.PAUSED,AnalysisStatus.FAILED)
    val transferPending=transfer.running || transfer.interrupted || transfer.moveSources.isNotEmpty()
    val exportPending=state.exporting || state.exportSnapshot.interrupted
    val backupPending=state.backupBusy || state.backupSnapshot.interrupted
    val count=listOf(duplicatePending,moodPending,transferPending,exportPending,backupPending,vault.running,cloud!=null,dates!=null).count {it}
    var expanded by remember {mutableStateOf(false)}
    val asked by vm.showTasks.collectAsState()
    LaunchedEffect(asked) {if(asked) {expanded=true;vm.showTasks.value=false}}
    // Sonst öffnete sich die Liste bei der nächsten Aufgabe von selbst
    LaunchedEffect(count==0) {if(count==0) expanded=false}
    if(count==0) return
    // Pille mit Name und Fortschritt der ersten Aufgabe; eine einzelne Aufgabe mit eigener Seite öffnet direkt
    data class Line(val title:String,val done:Int,val total:Int,val active:Boolean,val open:(()->Unit)?)
    val lines=listOfNotNull(
        Line(strings.getString(R.string.duplicates_title),duplicate?.done?:0,duplicate?.total?:0,duplicate?.active==true,onDuplicates).takeIf {duplicatePending},
        Line(strings.getString(R.string.moods_title),mood?.done?:0,mood?.total?:0,mood?.active==true,onMoods).takeIf {moodPending},
        Line(strings.getString(R.string.transfer_channel),transfer.progress?.completed?:0,transfer.progress?.total?:0,transfer.running || transfer.moveSources.isNotEmpty(),onFiles).takeIf {transferPending},
        Line(strings.getString(R.string.backup_title),state.backupSnapshot.done,state.backupSnapshot.total,state.backupBusy,null).takeIf {backupPending},
        Line(strings.getString(R.string.export_notification_title),state.exportSnapshot.completed,state.exportSnapshot.total,state.exporting,null).takeIf {exportPending},
        cloud?.let {Line(strings.getString(R.string.cloud_title),it.progress.getInt("done",0),it.progress.getInt("total",0),true,onCloud)},
        Line(strings.getString(R.string.vault_title),vault.done,vault.total,true,onVault).takeIf {vault.running},
        dates?.let {Line(strings.getString(R.string.capture_date_change),it.done,it.total,true,null)})
    val first=lines.sortedByDescending {it.active}.first()
    val fraction=if(first.total>0) first.done.toFloat()/first.total else null
    val label=listOfNotNull(first.title,fraction?.let {"${(it*100).toInt()} %"},if(!first.active) strings.getString(R.string.background_paused_short) else null,
        (lines.size-1).takeIf {it>0}?.let {"+$it"}).joinToString(" · ")
    if(pill) Box(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),contentAlignment=androidx.compose.ui.Alignment.Center) {
        Surface(onClick={val only=lines.singleOrNull()?.open;if(only!=null) only() else expanded=true},shape=RoundedCornerShape(50),color=MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier=Modifier.heightIn(min=48.dp).semantics {contentDescription=strings.getString(R.string.background_tasks)+": "+label}) {
            Row(Modifier.padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                if(first.active) {
                    if(fraction!=null) CircularProgressIndicator(progress={fraction},modifier=Modifier.size(18.dp),strokeWidth=2.5.dp,trackColor=MaterialTheme.colorScheme.primary.copy(alpha=.2f))
                    else CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.5.dp)
                } else Icon(LumaIcons.Stop,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(label,style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
    // Fortsetzen und Verwerfen schließen die Liste, sonst läge die Meldung dazu dahinter
    if(expanded) CompactDialog(strings.getString(R.string.background_tasks),{expanded=false},actions={TextButton(onClick={expanded=false}) {Text(strings.getString(R.string.close))}}) {
        Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(duplicatePending) TaskCard(strings.getString(R.string.duplicates_title),duplicate?.done?:0,duplicate?.total?:0,duplicate?.active==true,
                onOpen={expanded=false;onDuplicates()},onPause=if(duplicate?.active==true) ({vm.cancelDuplicateScan();Unit}) else null)
            if(moodPending) TaskCard(strings.getString(R.string.moods_title),mood?.done?:0,mood?.total?:0,mood?.active==true,
                onOpen={expanded=false;onMoods()},onPause=if(mood?.active==true) ({vm.pauseMoods();Unit}) else null)
            if(transferPending) TaskCard(strings.getString(R.string.transfer_channel),transfer.progress?.completed?:0,transfer.progress?.total?:0,transfer.running,
                onOpen={expanded=false;onFiles()})
            if(backupPending) TaskCard(strings.getString(R.string.backup_title),state.backupSnapshot.done,state.backupSnapshot.total,state.backupBusy,
                onPause=if(state.backupBusy) ({vm.cancelBackup();Unit}) else null,onResume=if(state.backupSnapshot.interrupted) ({expanded=false;vm.resumeBackup();Unit}) else null,onDiscard=if(state.backupSnapshot.interrupted) ({expanded=false;vm.dismissBackup();Unit}) else null)
            if(exportPending) TaskCard(strings.getString(R.string.export_notification_title),state.exportSnapshot.completed,state.exportSnapshot.total,state.exporting,
                onPause=if(state.exporting) ({vm.cancelExport();Unit}) else null,onResume=if(state.exportSnapshot.interrupted) ({expanded=false;withWriteAccess("resume")}) else null,onDiscard=if(state.exportSnapshot.interrupted) ({expanded=false;withWriteAccess("discard")}) else null,pauseLabel=R.string.cancel,
                note=if(state.exportSnapshot.interrupted) state.exportSnapshot.message ?: strings.getString(R.string.export_interrupted) else null)
            if(cloud!=null) TaskCard(strings.getString(R.string.cloud_title),cloud.progress.getInt("done",0),cloud.progress.getInt("total",0),true,onOpen={expanded=false;onCloud()})
            if(vault.running) TaskCard(strings.getString(when(vault.operation) {"DELETE"->R.string.vault_deleting;"EXPORT"->R.string.vault_restoring;else->R.string.vault_importing}),vault.done,vault.total,true,onOpen={expanded=false;onVault()})
            dates?.let {TaskCard(strings.getString(R.string.capture_date_change),it.done,it.total,true)}
        }
    }
}

@Composable
private fun TaskCard(title:String,done:Int,total:Int,running:Boolean,onOpen:(()->Unit)?=null,onPause:(()->Unit)?=null,onResume:(()->Unit)?=null,onDiscard:(()->Unit)?=null,pauseLabel:Int=R.string.background_pause,note:String?=null) {
    val strings=appStrings()
    Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(title,style=MaterialTheme.typography.titleSmall)
            if(total>0) {Text(strings.getString(R.string.review_progress,done,total),style=MaterialTheme.typography.bodySmall);LinearProgressIndicator(progress={done.toFloat()/total},modifier=Modifier.fillMaxWidth())}
            else if(running) LinearProgressIndicator(Modifier.fillMaxWidth())
            note?.let {Text(it,style=MaterialTheme.typography.bodyMedium)}
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                onOpen?.let {TextButton(onClick=it) {Text(strings.getString(R.string.background_open))}}
                onPause?.let {TextButton(onClick=it) {Text(strings.getString(pauseLabel))}}
                onResume?.let {TextButton(onClick=it) {Text(strings.getString(R.string.background_resume))}}
                onDiscard?.let {TextButton(onClick=it) {Text(strings.getString(R.string.collage_discard))}}
            }
        }
    }
}
