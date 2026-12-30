package de.luma.gallery.ui

import android.app.KeyguardManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import de.luma.gallery.R
import de.luma.gallery.data.*
import de.luma.gallery.localization.userMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.*

// Nur unter Android 10 aufgerufen: canAuthenticate(Authenticators) gibt es erst ab Android 11
@Suppress("DEPRECATION")
private fun biometricsReadyOnQ(context:android.content.Context)=context.getSystemService(android.hardware.biometrics.BiometricManager::class.java).canAuthenticate()==android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
// Fragt gezielt nur die Gerätesperre ab und entsperrt über das Activity-Ergebnis; unter Android 10 gibt es dafür keinen BiometricPrompt-Ersatz
@Suppress("DEPRECATION")
private fun deviceCredentialIntent(keyguard:KeyguardManager,title:String,hint:String)=keyguard.createConfirmDeviceCredentialIntent(title,hint)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultScreen(library:List<GalleryMedia>,initialSources:List<GalleryMedia>,onBack:()->Unit,autoPlay:Boolean=true,onRemoveOriginals:(List<VaultItem>)->Unit) {
    val context=LocalContext.current
    val activity=androidx.activity.compose.LocalActivity.current
    val strings=appStrings()
    val state by VaultController.state.collectAsState()
    val scope=rememberCoroutineScope()
    var error by remember {mutableStateOf<String?>(null)}
    var opening by remember {mutableStateOf(false)}
    val known=rememberMemo("vault.known",initialSources,library) {(initialSources+library).associateBy {it.id}}
    var importIds by rememberIdList(boundedVaultIds,initialSources) {initialSources.map {it.id}}
    val imports=remember(importIds,known) {importIds.mapNotNull {known[it]}}
    fun setImports(items:List<GalleryMedia>) {importIds=items.map {it.id}}
    var locating by rememberIdList(boundedTransferIds) {emptyList()}
    // Bleibt beim Drehen offen: sonst käme die gemerkte Auswahl beim nächsten „Hinzufügen“ vorbefüllt zurück und würde mit importiert
    var picking by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(false)}
    var pickIds by rememberIdList<List<String>?>(boundedIds) {null}
    val pickLibrary=remember(pickIds,known) {pickIds?.mapNotNull {known[it]}}
    var albumMenu by remember {mutableStateOf(false)}
    var selected by rememberIdList(boundedSelection) {emptySet()}
    var removing by remember {mutableStateOf(false)}
    var viewedId by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf<String?>(null)}
    val viewed=state.items.firstOrNull {it.id==viewedId}
    var authenticating by remember {mutableStateOf<CancellationSignal?>(null)}
    var invalidated by remember {mutableStateOf(false)}
    var resetting by remember {mutableStateOf(false)}
    var discarding by remember {mutableStateOf(false)}
    fun operation(block:suspend ()->Unit) {error=null;scope.launch {try {block()} catch(e:Exception) {if(e is CancellationException) throw e;error=e.userMessage(strings,R.string.vault_failed);invalidated=(e as? de.luma.gallery.localization.ResourceFailure)?.messageRes==R.string.vault_key_invalidated} catch(e:OutOfMemoryError) {error=strings.getString(R.string.image_memory_limit)}}}
    fun unlock() {
        if((activity as? androidx.lifecycle.LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)!=true) return
        opening=true;invalidated=false;operation {try {VaultController.unlock(context)} finally {opening=false}}}
    fun secure(sources:List<GalleryMedia>) {operation {VaultController.start(context,sources)}}
    // Ohne Freigabe liefert Android die Fotos ohne Standort; danach würden die Originale mit Standort gelöscht
    // Vor dem Fortsetzen eines Imports einmal nach der Freigabe fragen. Fortgesetzt wird auch ohne sie: aus anderen Apps
    // geteilte Einträge brauchen sie nicht, und der Dienst hält mit Grund an, sobald ein Eintrag sie wirklich braucht
    var resuming by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(false)}
    val location=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {granted->val ids=locating;locating=emptyList();val resume=resuming;resuming=false
        if(resume) operation {VaultController.resume(context)}
        else if(!granted) error=strings.getString(R.string.vault_location_required)
        else ids.mapNotNull {known[it]}.takeIf {it.isNotEmpty()}?.let(::secure)}
    val credential=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {result->if(result.resultCode==android.app.Activity.RESULT_OK) unlock()}
    val keyguard=context.getSystemService(KeyguardManager::class.java)
    DisposableEffect(Unit) {onDispose {authenticating?.cancel();if(activity?.isChangingConfigurations!=true) VaultController.lock(context)}}
    LaunchedEffect(state.unlocked) {if(!state.unlocked) {selected=emptySet();viewedId=null;removing=false}}
    LaunchedEffect(state.running) {if(!state.running && state.unlocked) VaultController.refresh(context)}
    // Geteilte Kopien überdauern kein Prozessende: sagen, dass sie nicht übernommen wurden, statt still nichts zu tun
    LaunchedEffect(importIds,known) {
        if(importIds.any {it.startsWith("vault-inbox:") && it !in known}) {error=strings.getString(R.string.vault_share_failed);importIds=importIds.filter {it in known || !it.startsWith("vault-inbox:")}}
    }
    androidx.activity.compose.BackHandler(selected.isNotEmpty()) {selected=emptySet()}
    if(viewed!=null && state.unlocked) {
        VaultViewer(viewed,autoPlay,onBack={viewedId=null})
        return
    }
    if(picking && state.unlocked) MediaChoiceDialog((pickLibrary?:library).filter {!it.isDemo},1,5000,strings.getString(R.string.vault_add),{picking=false}) {items->picking=false;setImports(items)}
    LaunchedEffect(imports,state.unlocked) {if(state.unlocked && imports.size>5000) {pickIds=importIds;setImports(emptyList());picking=true}}
    if(imports.isNotEmpty() && state.unlocked) CompactDialog(strings.getString(R.string.vault_add),{setImports(emptyList())},actions={
        TextButton(onClick={setImports(emptyList())}) {Text(strings.getString(R.string.cancel))}
        Button(onClick={val sources=imports;setImports(emptyList())
            if(Build.VERSION.SDK_INT>=29 && sources.any {it.uri.authority==android.provider.MediaStore.AUTHORITY} && androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_MEDIA_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                locating=sources.map {it.id};try {location.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION)} catch(_:Exception) {locating=emptyList();error=strings.getString(R.string.vault_location_required)}
            } else secure(sources)
        },enabled=!state.running && !state.pending) {Text(strings.getString(R.string.vault_secure))}
    }) {
        Text(strings.getQuantityString(R.plurals.media_count,imports.size,imports.size))
        Text(strings.getString(R.string.vault_originals_hint))
    }
    val chosen=state.items.filter {it.id in selected}
    if(resetting) CompactDialog(strings.getString(R.string.vault_reset),{resetting=false},actions={
        TextButton(onClick={resetting=false}) {Text(strings.getString(R.string.cancel))}
        Button(onClick={resetting=false;operation {VaultController.reset(context);invalidated=false;error=null}},colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error,contentColor=MaterialTheme.colorScheme.onError)) {Text(strings.getString(R.string.vault_reset))}
    }) {Text(strings.getString(R.string.vault_reset_hint))}
    if(removing && chosen.isNotEmpty() && state.unlocked) ConfirmSheet(strings.getQuantityString(R.plurals.confirm_delete_title,chosen.size,chosen.size),{removing=false},
        strings.getQuantityString(R.plurals.confirm_delete_button,chosen.size,chosen.size),{removing=false;selected=emptySet();operation {VaultController.remove(context,chosen)}},true) {
        SheetText(strings.getString(R.string.vault_delete_hint))
    }
    if(discarding && state.pending && !state.running) ConfirmSheet(strings.getString(R.string.vault_discard_title),{discarding=false},
        strings.getString(R.string.vault_discard_task),{discarding=false;operation {VaultController.discard(context)}},true) {
        SheetText(strings.getString(R.string.vault_discard_hint))
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack) {Icon(LumaIcons.ArrowBack,strings.getString(R.string.back))}
            Text(strings.getString(R.string.vault_title),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            if(state.unlocked) IconButton(onClick={VaultController.lock(context)}) {Icon(LumaIcons.Lock,strings.getString(R.string.vault_lock))}
        }
        if(!state.unlocked) Column(Modifier.weight(1f).padding(24.dp),verticalArrangement=Arrangement.spacedBy(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f));Icon(LumaIcons.Lock,null,Modifier.size(64.dp),tint=MaterialTheme.colorScheme.primary)
            Text(strings.getString(R.string.vault_locked),style=MaterialTheme.typography.headlineSmall)
            Text(strings.getString(R.string.vault_auth_hint))
            Button(onClick={
                if(!keyguard.isDeviceSecure) context.startActivity(android.content.Intent(Settings.ACTION_SECURITY_SETTINGS))
                else if(Build.VERSION.SDK_INT<30 && !biometricsReadyOnQ(context)) {
                    credential.launch(deviceCredentialIntent(keyguard,strings.getString(R.string.vault_title),strings.getString(R.string.vault_auth_hint)))
                } else if(activity!=null) {
                    val signal=CancellationSignal();authenticating=signal
                    val builder=BiometricPrompt.Builder(context).setTitle(strings.getString(R.string.vault_unlock)).setSubtitle(strings.getString(R.string.vault_auth_hint))
                    if(Build.VERSION.SDK_INT>=30) builder.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                    else {@Suppress("DEPRECATION") builder.setDeviceCredentialAllowed(true)}
                    builder.build().authenticate(signal,context.mainExecutor,object:BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult) {authenticating=null;unlock()}
                            override fun onAuthenticationError(code:Int,message:CharSequence) {
                                authenticating=null
                                if(code !in listOf(BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED,BiometricPrompt.BIOMETRIC_ERROR_CANCELED)) error=strings.getString(R.string.vault_auth_failed)
                            }
                        })
                }
            },enabled=!opening && authenticating==null) {Text(strings.getString(if(keyguard.isDeviceSecure) R.string.vault_unlock else R.string.vault_setup_lock))}
            if(keyguard.isDeviceSecure) TextButton(onClick={credential.launch(deviceCredentialIntent(keyguard,strings.getString(R.string.vault_title),strings.getString(R.string.vault_auth_hint)))},enabled=!opening && authenticating==null) {Text(strings.getString(R.string.vault_device_lock))}
            if(opening) CircularProgressIndicator()
            error?.let {Text(it,color=MaterialTheme.colorScheme.error)}
            if(invalidated) OutlinedButton(onClick={resetting=true},enabled=!opening && !state.running) {Text(strings.getString(R.string.vault_reset))}
            Text(strings.getString(R.string.vault_local_hint),style=MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
        } else {
            Row(Modifier.padding(horizontal=16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick={pickIds=null;picking=true},enabled=!state.running && !state.pending) {Icon(LumaIcons.Add,null);Text(strings.getString(R.string.vault_add))}
                Box {
                    OutlinedButton(onClick={albumMenu=true},enabled=!state.running && !state.pending) {Icon(LumaIcons.FolderOpen,null);Text(strings.getString(R.string.album))}
                    DropdownMenu(albumMenu,{albumMenu=false}) {
                        rememberMemo("vault.folders",library) {library.filter {!it.isImported && !it.isDemo}.groupBy {it.folder}.values.sortedBy {it.first().album.lowercase()}}.forEach {media->val album=media.first().album
                            DropdownMenuItem(text={Text(album)},onClick={albumMenu=false;setImports(media)})
                        }
                    }
                }
            }
            if(state.running) Column(Modifier.padding(16.dp)) {
                LinearProgressIndicator(progress={if(state.total==0) 0f else state.done.toFloat()/state.total},modifier=Modifier.fillMaxWidth())
                Text(strings.getString(R.string.review_progress,state.done,state.total))
                TextButton(onClick={VaultController.pause(context)}) {Text(strings.getString(R.string.background_pause))}
            } else if(state.pending) Row(Modifier.padding(horizontal=8.dp)) {
                TextButton(onClick={
                    val missing=state.operation=="IMPORT" && androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.ACCESS_MEDIA_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED
                    if(!missing) operation {VaultController.resume(context)}
                    else {resuming=true;try {location.launch(android.Manifest.permission.ACCESS_MEDIA_LOCATION)} catch(_:Exception) {resuming=false;operation {VaultController.resume(context)}}}
                }) {Text(strings.getString(R.string.background_resume))}
                TextButton(onClick={discarding=true}) {Text(strings.getString(R.string.vault_discard_task))}
            }
            listOfNotNull(error?:state.error,state.result).distinct().forEach {Text(it,Modifier.padding(16.dp),color=MaterialTheme.colorScheme.error)}
            if(state.items.isEmpty()) Text(strings.getString(R.string.vault_empty),Modifier.padding(24.dp))
            val vaultGrid=androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            Box(Modifier.weight(1f)) {
                LazyVerticalGrid(GridCells.Adaptive(108.dp),Modifier.fillMaxSize(),vaultGrid,contentPadding=PaddingValues(12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                items(state.items,key={it.id}) {item->
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).combinedClickable(onLongClick={if(!state.running) selected=selected+item.id}) {
                        if(selected.isEmpty()) viewedId=item.id else selected=if(item.id in selected) selected-item.id else selected+item.id
                    }) {
                        VaultThumbnail(item,Modifier.fillMaxSize())
                        RoundCheckbox(item.id in selected,{selected=if(it) selected+item.id else selected-item.id},Modifier.align(Alignment.TopEnd),enabled=!state.running)
                        if(item.media.isVideo) Icon(LumaIcons.PlayArrow,strings.getString(R.string.videos),Modifier.align(Alignment.BottomStart).padding(8.dp),tint=androidx.compose.ui.graphics.Color.White)
                    }
                }
            }
                FastScroller(vaultGrid,Modifier.align(Alignment.TopEnd))
            }
            // Umbrechende Leiste statt seitlich scrollender: auf Deutsch rutschte „Löschen“ sonst aus dem Bild
            if(chosen.isNotEmpty()) Surface(Modifier.fillMaxWidth().padding(12.dp),shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer) {Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(strings.getQuantityString(R.plurals.media_count,chosen.size,chosen.size))
                if(chosen.count {canManageMedia(it.media)}>MEDIA_ACTION_LIMIT) Text(strings.getString(R.string.media_action_limit,MEDIA_ACTION_LIMIT),style=MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick={operation {VaultController.export(context,chosen);selected=emptySet()}},enabled=!state.running && !state.pending) {Icon(LumaIcons.PhotoLibrary,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(strings.getString(R.string.vault_restore_gallery))}
                    TextButton(onClick={onRemoveOriginals(chosen.filter {canManageMedia(it.media)}.take(MEDIA_ACTION_LIMIT))},enabled=!state.running && chosen.count {canManageMedia(it.media)} in 1..MEDIA_ACTION_LIMIT) {Icon(LumaIcons.Close,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(strings.getString(R.string.vault_remove_originals))}
                    TextButton(onClick={removing=true},enabled=!state.running && !state.pending,colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.error)) {Icon(LumaIcons.DeleteOutline,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(strings.getString(R.string.delete))}
                }
            }}
            Text(strings.getString(R.string.vault_originals_hint),Modifier.padding(horizontal=16.dp,vertical=8.dp),style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun VaultThumbnail(item:VaultItem,modifier:Modifier=Modifier,maxSide:Int=384) {
    val context=LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null,item.id,maxSide) {
        try {value=VaultController.bitmap(context,item,maxSide)} catch(e:CancellationException) {throw e} catch(_:Exception) {} catch(_:OutOfMemoryError) {}
    }
    Surface(modifier,color=MaterialTheme.colorScheme.surfaceContainerHigh) {
        if(bitmap!=null) Image(requireNotNull(bitmap).asImageBitmap(),item.media.name,Modifier.fillMaxSize(),contentScale=if(maxSide>384) ContentScale.Fit else ContentScale.Crop)
        else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {Icon(if(item.media.isVideo) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary,item.media.name)}
    }
}

@Composable
private fun VaultViewer(item:VaultItem,autoPlay:Boolean,onBack:()->Unit) {
    val strings=appStrings();val context=LocalContext.current
    var scale by remember {mutableFloatStateOf(1f)}
    var pan by remember {mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    var video by remember {mutableStateOf<android.media.MediaPlayer?>(null)}
    var playing by remember {mutableStateOf(false)}
    var position by remember {mutableFloatStateOf(0f)}
    var duration by remember {mutableFloatStateOf(0f)}
    var error by remember {mutableStateOf(false)}
    var controls by remember {mutableStateOf(true)}
    ImmersiveMedia(!controls)
    val scope=rememberCoroutineScope()
    var mediaSource by remember {mutableStateOf<VaultDataSource?>(null)}
    val player=remember(item.id) {if(item.media.isVideo) android.media.MediaPlayer() else null}
    DisposableEffect(player) {onDispose {runCatching {player?.release()};runCatching {mediaSource?.close()}}}
    // Im Hintergrund pausieren wie die anderen Vorschauen, sonst liefe der Ton eines privaten Videos weiter
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(player,owner) {
        val observer=androidx.lifecycle.LifecycleEventObserver {_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_PAUSE) runCatching {if(player?.isPlaying==true) {player.pause();playing=false}}}
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(player) {while(isActive && player!=null) {delay(300);runCatching {position=player.currentPosition.toFloat();playing=player.isPlaying}}}
    androidx.activity.compose.BackHandler(onBack=onBack)
    Column(Modifier.fillMaxSize().safeDrawingPadding().pointerInput(Unit) {detectTapGestures(onTap={controls=!controls})}) {
        if(controls) Row(verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack) {Icon(LumaIcons.ArrowBack,strings.getString(R.string.back))}
            Text(item.media.name,Modifier.weight(1f),maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if(player!=null) AndroidView(factory={android.view.SurfaceView(it).apply {setSecure(true);holder.addCallback(object:android.view.SurfaceHolder.Callback {
            var requested=false
            override fun surfaceCreated(holder:android.view.SurfaceHolder) {
                player.setDisplay(holder)
                if(requested) return
                requested=true
                scope.launch {
                    var source:VaultDataSource?=null
                    try {
                        val master=VaultController.keyCopy()
                        source=try {withContext(NonCancellable+Dispatchers.IO) {VaultRepository(context).dataSource(master,item,VaultController.sessionCheck())}} finally {master.fill(0)}
                        ensureActive()
                        mediaSource=source
                        player.setDataSource(source)
                        player.setOnPreparedListener {duration=it.duration.toFloat();video=it;if(autoPlay) {it.start();playing=true}}
                        player.setOnErrorListener {_,_,_->error=true;true};player.prepareAsync()
                    } catch(e:CancellationException) {if(mediaSource!==source) runCatching {source?.close()};throw e}
                    catch(_:Exception) {if(mediaSource!==source) runCatching {source?.close()};error=true}
                }
            }
            override fun surfaceChanged(holder:android.view.SurfaceHolder,format:Int,width:Int,height:Int) {}
            override fun surfaceDestroyed(holder:android.view.SurfaceHolder) {runCatching {player.setDisplay(null)}}
        })}},modifier=Modifier.fillMaxWidth().weight(1f))
        else Box(Modifier.fillMaxWidth().weight(1f).clip(androidx.compose.ui.graphics.RectangleShape).pointerInput(Unit) {detectTransformGestures {_,delta,zoom,_->scale=(scale*zoom).coerceIn(1f,5f);pan=if(scale==1f) androidx.compose.ui.geometry.Offset.Zero else pan+delta}}) {
            VaultThumbnail(item,Modifier.fillMaxSize().graphicsLayer {scaleX=scale;scaleY=scale;translationX=pan.x;translationY=pan.y},2048)
        }
        if(video!=null && controls) Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={if(playing) player?.pause() else player?.start();playing=!playing}) {Icon(if(playing) LumaIcons.Stop else LumaIcons.PlayArrow,strings.getString(if(playing) R.string.vault_pause_video else R.string.play_clip))}
            Slider(position,{position=it;player?.seekTo(it.toInt())},Modifier.weight(1f),valueRange=0f..maxOf(duration,1f))
        }
        if(error) Text(strings.getString(R.string.video_play_failed),Modifier.padding(16.dp),color=MaterialTheme.colorScheme.error)
    }
}
