package de.luma.gallery.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import de.luma.gallery.data.*
import de.luma.gallery.localization.appLocale
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

@Composable
fun CloudBackupControls() {
    val context=LocalContext.current;val strings=appStrings();val scope=rememberCoroutineScope()
    val repository=remember {CloudBackup(context.applicationContext)}
    val state by repository.states.collectAsState(initial=repository.status())
    val jobs by remember {CloudScheduler.observe(context)}.collectAsState(initial=emptyList())
    val running=jobs.firstOrNull {it.state==androidx.work.WorkInfo.State.RUNNING}
    // Von Hand gestartet, aber noch ohne passende Verbindung: sichtbar warten statt scheinbar nichts zu tun
    val waiting=running==null && jobs.any {it.state==androidx.work.WorkInfo.State.ENQUEUED && CloudScheduler.MANUAL in it.tags}
    var review by remember {mutableStateOf<List<Pair<String,String>>?>(null)}
    var busy by remember {mutableStateOf(false)}
    var error by remember {mutableStateOf<String?>(null)}
    var reviewing by rememberSaveable {mutableStateOf(false)}
    var consent by rememberSaveable {mutableStateOf(false)}
    // detached: läuft im Prozess weiter, wenn die Seite beim Drehen oder Verlassen verschwindet (Löschen soll nicht halb stehen bleiben)
    fun run(detached:Boolean=false,action:suspend()->Unit) {busy=true;error=null;scope.launch {
        try {if(detached) CloudBackup.detached.async {action()}.await() else withContext(Dispatchers.IO) {action()}} catch(e:Exception) {if(e is CancellationException) throw e;error=e.userMessage(strings,R.string.cloud_failed)} finally {busy=false}
    } }
    // Nach dem Drehen neu holen: die Liste selbst kann für den gespeicherten Zustand zu groß sein
    LaunchedEffect(reviewing) {if(reviewing) run {
        try {val list=repository.deletionReview();withContext(Dispatchers.Main) {review=list}} catch(e:Exception) {if(e !is CancellationException) reviewing=false;throw e}
    }}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {uri->if(uri!=null) run {repository.choose(uri)}}
    // Ohne diese Freigabe liefert Android die Fotos ohne Standort; wie beim ZIP-Archiv einmal fragen, eine Ablehnung gilt
    val location=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {picker.launch(state.tree?.let(android.net.Uri::parse))}
    fun choose()=if(androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_MEDIA_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
        location.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION) else picker.launch(state.tree?.let(android.net.Uri::parse))
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(strings.getString(R.string.cloud_title),style=MaterialTheme.typography.titleMedium)
        Text(strings.getString(R.string.cloud_provider_hint),style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={consent=true},enabled=!busy&&!state.automatic&&running==null,modifier=Modifier.fillMaxWidth()) {
            Icon(LumaIcons.Cloud,null);Spacer(Modifier.width(8.dp));Text(strings.getString(if(state.tree==null) R.string.cloud_choose_folder else R.string.cloud_change_folder))
        }
        if(state.tree!=null) {
            Text(state.destinationName ?: strings.getString(R.string.cloud_configured),style=MaterialTheme.typography.labelMedium)
            fun update(value:CloudStatus)=repository.save(value)
            SettingSwitch(strings.getString(R.string.cloud_automatic),null,state.automatic,true) {update(state.copy(automatic=it))}
            SettingSwitch(strings.getString(R.string.cloud_wifi),null,state.wifi,true) {update(state.copy(wifi=it))}
            SettingSwitch(strings.getString(R.string.cloud_charging),null,state.charging,true) {update(state.copy(charging=it))}
            SettingSwitch(strings.getString(R.string.photos),null,state.photos,true) {update(state.copy(photos=it))}
            SettingSwitch(strings.getString(R.string.videos),null,state.videos,true) {update(state.copy(videos=it))}
            // Erst beim Loslassen speichern: jedes Speichern plant die Sicherung bei WorkManager neu
            var hours by remember(state.hours) {mutableIntStateOf(state.hours)}
            EditorSlider(strings.getString(R.string.cloud_interval),hours.toFloat(),1f..24f,{hours=it.toInt()},{if(hours!=state.hours) update(state.copy(hours=hours))})
            SettingSwitch(strings.getString(R.string.cloud_mirror),null,state.mirror,true) {update(state.copy(mirror=it))}
            Text(strings.getString(R.string.cloud_delete_hint),style=MaterialTheme.typography.bodySmall)
            state.lastSync.takeIf {it>0}?.let {Text(strings.getString(R.string.cloud_last,DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT,strings.appLocale).format(Date(it)),state.count),style=MaterialTheme.typography.bodySmall)}
            Button(onClick={CloudScheduler.now(context,state)},enabled=!busy&&running==null&&(state.photos||state.videos),modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.cloud_sync_now))}
            if(running!=null) { LinearProgressIndicator(Modifier.fillMaxWidth());val done=running.progress.getInt("done",0);val total=running.progress.getInt("total",0)
                Text(running.progress.getString("name")?.takeIf {it.isNotBlank()}?.let {strings.getString(R.string.cloud_progress,done,total,it)} ?: "$done / $total") }
            if(waiting) Text(strings.getString(R.string.cloud_waiting_network),style=MaterialTheme.typography.bodySmall)
            if(running!=null || waiting) TextButton(onClick={CloudScheduler.cancel(context)}) {Text(strings.getString(R.string.cancel))}
            // Während eines Laufs hält der Abgleich die Sperre: die Prüfung wartete sonst bis zu seinem Ende
            if(state.mirror) OutlinedButton(onClick={reviewing=true},enabled=!busy&&running==null,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.cloud_review_deletions))}
            Text(strings.getString(R.string.cloud_restore_hint),style=MaterialTheme.typography.bodySmall)
            Text(strings.getString(R.string.cloud_schedule_hint),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        (error?:state.message)?.let {Text(it,color=MaterialTheme.colorScheme.error)}
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    if(consent) AlertDialog(onDismissRequest={consent=false},title={Text(strings.getString(R.string.cloud_title))},text={Text(strings.getString(R.string.cloud_consent))},
        confirmButton={TextButton(onClick={consent=false;choose()}) {Text(strings.getString(R.string.continue_action))}},dismissButton={TextButton(onClick={consent=false}) {Text(strings.getString(R.string.cancel))}})
    review?.let {list->AlertDialog(onDismissRequest={review=null;reviewing=false},title={Text(strings.getString(R.string.cloud_review_deletions))},text={
        Text(if(list.isEmpty()) strings.getString(R.string.cloud_no_deletions) else strings.getString(R.string.cloud_delete_review,list.size)+"\n\n"+list.take(6).joinToString("\n") {it.second})
    },confirmButton={TextButton(onClick={review=null;reviewing=false;run(detached=true) {repository.deleteConfirmed(list.map {it.first}.toSet())}},enabled=list.isNotEmpty()) {Text(strings.getString(R.string.permanently_delete))}},dismissButton={TextButton(onClick={review=null;reviewing=false}) {Text(strings.getString(R.string.cancel))}})}
}
