package de.luma.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.GalleryState
import de.luma.gallery.R
import de.luma.gallery.model.GalleryMedia
import de.luma.gallery.model.ViewerGesture
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MediaViewer(item: GalleryMedia, state: GalleryState, onBack: () -> Unit, onEdit: () -> Unit,
    onFavorite: () -> Unit, onMove: (Int) -> Unit, onTrash: () -> Unit, onAlbum: () -> Unit, canPrevious: Boolean, canNext: Boolean,
    onArchive: () -> Unit = {}, onRemoveImport:(()->Unit)?=null, strip: List<GalleryMedia> = emptyList(), inLibrary: Boolean = true,
    onSaveFrame: (Long) -> Unit = {}, onCaptureDate: () -> Unit = {}) {
    val strings = appStrings()
    val context = LocalContext.current
    var info by remember { mutableStateOf(false) }
    // Diashow: alle 4 s weiter, hält am letzten Element an; Zurück und jede Berührung beenden sie
    var slideshow by remember {mutableStateOf(false)}
    var controls by remember { mutableStateOf(true) }
    // Android-Leisten folgen den eigenen Bedienelementen: ein Tippen blendet beide aus
    ImmersiveMedia(!controls)
    LightSystemIcons()
    var dockHeight by remember {mutableIntStateOf(0)}
    val density=LocalDensity.current
    val playerInset=dockHeight+with(density) {24.dp.roundToPx()}+WindowInsets.safeDrawing.getBottom(density)
    var more by remember(item.id) {mutableStateOf(false)}
    var videoError by remember(item.id) { mutableStateOf<String?>(null) }
    var videoPlayer by remember {mutableStateOf<androidx.media3.common.Player?>(null)}
    // Standbild vom Öffnen des Menüs: bis zum Antippen läuft das Video weiter
    var frameAt by remember {mutableLongStateOf(0)}
    var zoom by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    // Gezoomt kommt eine schärfere Fassung über das bildschirmgroße Foto; zurück auf 1x wird sie wieder freigegeben
    val detailed by remember(item.id) { derivedStateOf { zoom > 1.15f } }
    // Motion Photo: Lage des eingebetteten Videos, erkannt im Hintergrund aus Dateianfang bzw. Samsung-Anhang
    val motion by produceState<de.luma.gallery.data.MotionPhoto.Video?>(null, item.id, item.dateModified, item.size) {
        value = null
        if (!item.isVideo) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            de.luma.gallery.data.MotionPhoto.detect(context, item.uri, "${item.dateModified}:${item.size}") }
    }
    var motionPlaying by remember(item.id) { mutableStateOf(false) }
    var motionUsed by remember(item.id) { mutableStateOf(false) }
    fun playMotion(play: Boolean) { if (play) { motionUsed = true; slideshow = false }; motionPlaying = play }
    val detailSize = remember { if ((context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice) 2048 else 4096 }
    val scope = rememberCoroutineScope()
    val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    val leave by rememberUpdatedState(onBack)
    val move by rememberUpdatedState(onMove)
    val previous by rememberUpdatedState(canPrevious)
    val next by rememberUpdatedState(canNext)
    val appear=remember {androidx.compose.animation.core.Animatable(if(state.settings.thumbnailAnimations) 0f else 1f)}
    LaunchedEffect(Unit) {appear.animateTo(1f,androidx.compose.animation.core.tween(260,easing=androidx.compose.animation.core.FastOutSlowInEasing))}
    val from=remember {ViewerLaunch.bounds.also {ViewerLaunch.bounds=null}}
    // Nach unten ziehen schließt, die Zurück-Geste lässt die Ansicht schon beim Wischen schrumpfen
    var pull by remember(item.id) {mutableFloatStateOf(0f)}
    // Eingestellte Gesten (Einstellungen → Gesten); das Wischen liest sie erst beim Loslassen
    val gestures by rememberUpdatedState(state.settings)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun gesture(action: ViewerGesture) {
        if (action != ViewerGesture.NONE && action != ViewerGesture.ZOOM) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        when (action) {
            ViewerGesture.CLOSE -> leave()
            ViewerGesture.INFO -> info = true
            // Favorit, Archiv und Album merken sich die Adresse: bei fremden Dateien (z. B. per „Öffnen mit“) wäre sie nach dem Schließen wertlos
            ViewerGesture.FAVORITE -> if (inLibrary) onFavorite()
            ViewerGesture.SHARE -> share(context, listOf(item))
            ViewerGesture.EDIT -> onEdit()
            ViewerGesture.ARCHIVE -> if (inLibrary) onArchive()
            ViewerGesture.TRASH -> if (state.pendingMediaAction == null) {
                // Wie in der Auswahlleiste: Fremde Dateien (z. B. per „Öffnen mit“) lassen sich nicht löschen, Import-Verweise nur entfernen
                if (de.luma.gallery.model.canManageMedia(item)) onTrash() else onRemoveImport?.invoke()
            }
            ViewerGesture.NONE, ViewerGesture.ZOOM -> Unit
        }
    }
    // Die Berührungserkennung startet je Bild nur einmal und hielte sonst den Stand vor dem Laden der Bibliothek fest
    val onGesture by rememberUpdatedState<(ViewerGesture)->Unit> {gesture(it)}
    var back by remember {mutableFloatStateOf(0f)}
    androidx.activity.compose.PredictiveBackHandler(!info) {progress->
        try {progress.collect {back=it.progress};leave()} catch(e:kotlinx.coroutines.CancellationException) {back=0f;throw e}
    }
    androidx.activity.compose.BackHandler(slideshow) {slideshow=false}
    LaunchedEffect(slideshow,item.id) {if(slideshow) {kotlinx.coroutines.delay(if(item.isVideo) 300 else 4000);if(next) move(1) else slideshow=false}}
    val view=androidx.compose.ui.platform.LocalView.current
    DisposableEffect(slideshow) {view.keepScreenOn=slideshow;onDispose {view.keepScreenOn=false}}
    // HDR-Fotos (Ultra HDR) in voller Helligkeit, nur solange ein Foto offen ist; Videos regeln HDR selbst, das spart Strom
    val window=androidx.activity.compose.LocalActivity.current?.window
    DisposableEffect(window,item.isVideo) {
        if(android.os.Build.VERSION.SDK_INT>=34 && !item.isVideo) window?.colorMode=android.content.pm.ActivityInfo.COLOR_MODE_HDR
        onDispose {if(android.os.Build.VERSION.SDK_INT>=34) window?.colorMode=android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT}
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        val p=appear.value;alpha=p
        if(from!=null && size.width>0f) {
            // Wächst aus der angetippten Kachel: gleichmäßig skaliert, um die Kachelmitte
            val s=from.width/size.width+(1f-from.width/size.width)*p
            transformOrigin=androidx.compose.ui.graphics.TransformOrigin(0f,0f);scaleX=s;scaleY=s
            translationX=(from.center.x-size.width*s/2)*(1f-p);translationY=(from.center.y-size.height*s/2)*(1f-p)
        } else {scaleX=.94f+.06f*p;scaleY=.94f+.06f*p}
        val b=1f-.12f*back;scaleX*=b;scaleY*=b
        if(back>0f) {shape=RoundedCornerShape(28.dp);clip=true}
    }.drawBehind {drawRect(Color.Black.copy(alpha=1f-(abs(pull)/1200f).coerceIn(0f,.7f)))}) {
        Box(Modifier.fillMaxSize().semantics {
            onClick(label=strings.getString(R.string.viewer_toggle_controls)) {controls=!controls;true}
            customActions=listOf(
            CustomAccessibilityAction(strings.getString(R.string.previous_media)) {if(previous) {move(-1);true} else false},
            CustomAccessibilityAction(strings.getString(R.string.next_media)) {if(next) {move(1);true} else false},
            CustomAccessibilityAction(strings.getString(R.string.viewer_toggle_controls)) {controls=!controls;true})
        }.pointerInput(item.id) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                slideshow = false
                val nativeControls=item.isVideo && controls
                var drag = Offset.Zero; var transformed = false; var exiting = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pan = event.calculatePan()
                    val factor = event.calculateZoom()
                    if(nativeControls) continue
                    if (!item.isVideo && (event.changes.count { it.pressed } > 1 || zoom > 1.01f)) {
                        transformed = true; pull = 0f
                        val before = zoom
                        val scaled = before * factor
                        exiting = scaled < .72f
                        zoom = scaled.coerceIn(.65f,6f)
                        // Der Punkt zwischen den Fingern bleibt unter den Fingern stehen
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val focus = if (centroid == Offset.Unspecified) Offset.Zero else centroid - Offset(size.width / 2f, size.height / 2f)
                        val moved = focus - (focus - offset) * (zoom / before) + pan
                        offset = if (zoom <= 1.01f) Offset.Zero else Offset(
                            moved.x.coerceIn(-size.width * (zoom-1)/2, size.width * (zoom-1)/2),
                            moved.y.coerceIn(-size.height * (zoom-1)/2, size.height * (zoom-1)/2))
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } else {
                        drag += pan
                        if (abs(drag.x) > viewConfiguration.touchSlop && abs(drag.x) > abs(drag.y)) {
                            pull = 0f; event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (abs(drag.y) > viewConfiguration.touchSlop && abs(drag.y) > abs(drag.x) &&
                            (if (drag.y > 0) gestures.swipeDown else gestures.swipeUp) != ViewerGesture.NONE) {
                            pull = drag.y; event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else pull = 0f // zurückgezogen oder in eine Richtung ohne Aktion: beim Loslassen passiert nichts
                    }
                } while (event.changes.any { it.pressed })
                val swiped = when {pull > size.height * .18f -> gestures.swipeDown; pull < -size.height * .12f -> gestures.swipeUp; else -> null}
                if (swiped == ViewerGesture.CLOSE) {leave();return@awaitEachGesture}
                pull = 0f
                if (swiped != null) {onGesture(swiped);return@awaitEachGesture}
                if(exiting) leave() else zoom=zoom.coerceAtLeast(1f)
                if (!exiting && !transformed && abs(drag.x) > size.width * .15f && abs(drag.x) > abs(drag.y)) {
                    if (drag.x < 0 && next) move(1) else if (drag.x > 0 && previous) move(-1)
                }
            }
        }.pointerInput(item.id, state.settings.doubleTap, motion != null) { detectTapGestures(onTap = { controls = !controls },
            // Gedrückthalten spielt das Motion-Video, Loslassen (oder ein Tipp nach Antippen des Abzeichens) beendet es
            onPress = { if (motion != null) { tryAwaitRelease(); playMotion(false) } },
            onLongPress = if (motion == null) null else { _ ->
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); playMotion(true) },
            onDoubleTap = if (state.settings.doubleTap == ViewerGesture.NONE) null else { tap ->
            // Doppeltipp zoomt auf die angetippte Stelle und wieder zurück, oder löst die eingestellte Aktion aus
            if (state.settings.doubleTap != ViewerGesture.ZOOM) onGesture(state.settings.doubleTap)
            else if(!item.isVideo) {
                val fromZoom = zoom; val fromOffset = offset
                val toZoom = if (zoom > 1.01f) 1f else 2.5f
                val focus = tap - Offset(size.width / 2f, size.height / 2f)
                val toOffset = if (toZoom == 1f) Offset.Zero else Offset(
                    (-focus.x * (toZoom - 1)).coerceIn(-size.width * (toZoom-1)/2, size.width * (toZoom-1)/2),
                    (-focus.y * (toZoom - 1)).coerceIn(-size.height * (toZoom-1)/2, size.height * (toZoom-1)/2))
                if (state.settings.thumbnailAnimations) scope.launch {
                    androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { t, _ ->
                        zoom = fromZoom + (toZoom - fromZoom) * t; offset = fromOffset + (toOffset - fromOffset) * t
                    }
                } else { zoom = toZoom; offset = toOffset }
            }
        }) }.graphicsLayer {
            // Schließen: Bild folgt dem Finger und schrumpft; andere Aktionen: nur gebremst mitgehen
            val closing=(pull>0 && gestures.swipeDown==ViewerGesture.CLOSE) || (pull<0 && gestures.swipeUp==ViewerGesture.CLOSE)
            val f=if(closing) (abs(pull)/size.height).coerceIn(0f,1f) else 0f
            translationY=if(closing) pull else pull*.35f;scaleX=1f-.25f*f;scaleY=1f-.25f*f}, contentAlignment = Alignment.Center) {
            // Weicher, abgedunkelter Hintergrund aus dem Foto selbst statt reinem Schwarz (Unschärfe erst ab Android 12)
            if (!item.isVideo && android.os.Build.VERSION.SDK_INT >= 31) AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(160).build(), null,
                Modifier.fillMaxSize().blur(60.dp).graphicsLayer {alpha=.4f}, contentScale = ContentScale.Crop)
            if (item.isVideo) {
                if (videoError == null) key(item.id) { VideoPlayer(item,onError={videoError=it},autoPlay=state.settingsReady && state.settings.autoPlayVideos,showControls=controls,onSurfaceTap={controls=!controls},onPlayer={videoPlayer=it},controlInsetPx=if(controls) playerInset else 0) }
                else Text(videoError!!, Modifier.padding(24.dp), color = Color.White)
            } else Box(Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y
            }) {
                AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).memoryCacheKey("${item.uri}:viewer:${state.thumbnailRevision}:${de.luma.gallery.data.TileCache.stamp(item)}").build(), item.name,
                    Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                // Nie größer als das Original, nicht im Speicher-Cache, damit die Vorschaubilder dort bleiben
                if (detailed) AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(detailSize)
                    .precision(coil.size.Precision.INEXACT).memoryCachePolicy(coil.request.CachePolicy.DISABLED).build(), null,
                    Modifier.fillMaxSize().clearAndSetSemantics {}, contentScale = ContentScale.Fit)
                motion?.let { video -> if (motionUsed) MotionPhotoPlayer(item.uri, video, motionPlaying) }
            }
        }
        if (controls) {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(136.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.8f),Color.Transparent))))
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Horizontal))
                .padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick=onBack) {Icon(LumaIcons.ArrowBack,strings.getString(R.string.back),tint=Color.White)}
                Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                    Text(item.name,color=Color.White,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(item.album,color=Color.White.copy(alpha=.75f),style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                motion?.let {
                    val hint=strings.getString(R.string.motion_photo_hint)
                    Surface(onClick={playMotion(!motionPlaying)},shape=RoundedCornerShape(50),
                        color=if(motionPlaying) Color.White else Color.White.copy(alpha=.16f),contentColor=if(motionPlaying) Color.Black else Color.White,
                        modifier=Modifier.testTag("motion_photo_badge").semantics {contentDescription=hint;selected=motionPlaying}) {
                        Row(Modifier.padding(horizontal=10.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            Icon(LumaIcons.MotionPhoto,null,Modifier.size(16.dp))
                            Text(strings.getString(R.string.motion_photo_badge),style=MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if(canNext) IconButton(onClick={controls=false;slideshow=true}) {Icon(LumaIcons.PlayArrow,strings.getString(R.string.slideshow),tint=Color.White)}
                IconButton(onClick=onFavorite,enabled=inLibrary,modifier=Modifier.semantics {
                    selected=item.id in state.favorites
                    stateDescription=strings.getString(if(item.id in state.favorites) R.string.favorite_is_saved else R.string.favorite_not_saved)
                }) {Icon(if(item.id in state.favorites) LumaIcons.Favorite else LumaIcons.FavoriteBorder,strings.getString(R.string.favorite),tint=if(item.id in state.favorites) Color(readableAccent(state.settings.accent.toInt(),0xFF202027.toInt())) else Color.White)}
                IconButton(onClick={info=true}) {Icon(LumaIcons.Info,strings.getString(R.string.file_info),tint=Color.White)}
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom+WindowInsetsSides.Horizontal))
                .padding(horizontal=12.dp,vertical=12.dp),contentAlignment=Alignment.Center) {
                val dockColor=Color(0xFF202027)
                Column(Modifier.widthIn(max=600.dp).fillMaxWidth().onSizeChanged {dockHeight=it.height}.snackbarClearance(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                val index=remember(strip,item.id) {strip.indexOfFirst {it.id==item.id}}
                if(strip.size>1 && index>=0 && !short) {
                    val row=androidx.compose.foundation.lazy.rememberLazyListState((index-3).coerceAtLeast(0))
                    LaunchedEffect(index) {row.animateScrollToItem((index-3).coerceAtLeast(0))}
                    androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().testTag("viewer_strip"),state=row,horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically) {
                        items(strip.size,key={strip[it].id}) {i->
                            val media=strip[i]
                            // 48 dp Tippfläche, das Vorschaubild bleibt optisch kleiner
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).clickable {if(i!=index) onMove(i-index)},contentAlignment=Alignment.Center) {
                                AsyncImage(coil.request.ImageRequest.Builder(context).data(media.uri).size(120).build(),media.name,
                                    Modifier.size(if(i==index) 48.dp else 40.dp).clip(RoundedCornerShape(8.dp))
                                        .then(if(i==index) Modifier.border(2.dp,Color.White,RoundedCornerShape(8.dp)) else Modifier.graphicsLayer {alpha=.7f}),contentScale=ContentScale.Crop)
                            }
                        }
                    }
                }
                Surface(Modifier.fillMaxWidth().testTag("viewer_actions"),shape=RoundedCornerShape(32.dp),
                    color=dockColor,contentColor=Color.White) {
                    BoxWithConstraints {
                    // Quer auf niedrigen Bildschirmen Symbol und Text nebeneinander, das spart Höhe
                    val largeText=LocalDensity.current.fontScale>1.35f && maxWidth<400.dp
                    val horizontal=largeText || short && maxWidth>=480.dp
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=if(short) 2.dp else 6.dp),maxItemsInEachRow=if(largeText) 2 else 4,
                        horizontalArrangement=Arrangement.spacedBy(4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        val manageable=de.luma.gallery.model.canManageMedia(item)
                        val referenceOnly=onRemoveImport!=null && !manageable
                        ViewerAction(if(referenceOnly) LumaIcons.Close else LumaIcons.DeleteOutline,
                            strings.getString(if(referenceOnly) R.string.remove_import_references else R.string.delete),Modifier.weight(1f),
                            {if(referenceOnly) onRemoveImport?.invoke() else onTrash()},horizontal=horizontal,enabled=state.pendingMediaAction==null && (manageable || referenceOnly),contentColor=Color(0xFFFFB4AB))
                        ViewerAction(LumaIcons.Tune,strings.getString(R.string.edit),Modifier.weight(1f),onEdit,horizontal=horizontal)
                        ViewerAction(LumaIcons.Share,strings.getString(R.string.share),Modifier.weight(1f),{share(context,listOf(item))},horizontal=horizontal)
                        Box(Modifier.weight(1f)) {
                            ViewerAction(LumaIcons.More,strings.getString(R.string.more_actions),Modifier.fillMaxWidth(),{frameAt=videoPlayer?.currentPosition ?: 0;more=true},horizontal=horizontal)
                            DropdownMenu(more,{more=false},shape=RoundedCornerShape(20.dp),containerColor=MaterialTheme.colorScheme.surfaceContainerHigh) {
                                DropdownMenuItem(text={Text(strings.getString(R.string.album))},leadingIcon={Icon(LumaIcons.FolderOpen,null)},
                                    enabled=!state.savingAlbum && inLibrary,onClick={more=false;onAlbum()})
                                DropdownMenuItem(text={Text(strings.getString(if(item.id in state.archived) R.string.unarchive else R.string.library_archive))},
                                    leadingIcon={Icon(LumaIcons.Archive,null)},enabled=inLibrary,onClick={more=false;onArchive()})
                                if(!item.isVideo) DropdownMenuItem(text={Text(strings.getString(R.string.use_as))},leadingIcon={Icon(LumaIcons.PhotoLibrary,null)},onClick={
                                    more=false
                                    val intent=android.content.Intent(android.content.Intent.ACTION_ATTACH_DATA).setDataAndType(item.uri,"image/*").putExtra("mimeType","image/*").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    runCatching {context.startActivity(android.content.Intent.createChooser(intent,strings.getString(R.string.use_as)))}
                                })
                                if(item.isVideo) DropdownMenuItem(text={Text(strings.getString(R.string.frame_save))},leadingIcon={Icon(LumaIcons.Frame,null)},enabled=videoPlayer!=null && videoError==null,onClick={
                                    more=false;videoPlayer?.let {it.pause();it.seekTo(frameAt)};onSaveFrame(frameAt)
                                })
                                DropdownMenuItem(text={Text(strings.getString(R.string.capture_date_change))},leadingIcon={Icon(LumaIcons.CalendarMonth,null)},
                                    enabled=inLibrary && !state.exporting && de.luma.gallery.data.CaptureDates.supported(item),onClick={more=false;videoPlayer?.pause();onCaptureDate()})
                                if(onRemoveImport!=null && !referenceOnly) HorizontalDivider(Modifier.padding(horizontal=12.dp,vertical=4.dp))
                                if(onRemoveImport!=null && !referenceOnly) DropdownMenuItem(text={Text(strings.getString(R.string.remove_import_references))},
                                    leadingIcon={Icon(LumaIcons.Close,null)},onClick={more=false;onRemoveImport()})

                            }
                        }
                    }
                    }
                }
                }
            }
        }
    }
    if (info) MediaDetailsDialog(item, onDismiss = { info = false })
}

@Composable
private fun ViewerAction(icon:androidx.compose.ui.graphics.vector.ImageVector,label:String,modifier:Modifier,onClick:()->Unit,
    horizontal:Boolean=false,enabled:Boolean=true,contentColor:Color=Color.White) {
    TextButton(onClick=onClick,enabled=enabled,modifier=modifier.heightIn(min=if(horizontal) 52.dp else 64.dp),colors=ButtonDefaults.textButtonColors(contentColor=contentColor),contentPadding=PaddingValues(horizontal=2.dp,vertical=6.dp)) {
        if(horizontal) Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Surface(shape=RoundedCornerShape(50),color=Color.White.copy(alpha=.07f)) {Box(Modifier.size(36.dp),contentAlignment=Alignment.Center) {Icon(icon,null,Modifier.size(22.dp))}}
            Text(label,Modifier.weight(1f),style=MaterialTheme.typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
        } else Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Surface(shape=RoundedCornerShape(50),color=Color.White.copy(alpha=.07f)) {Box(Modifier.size(38.dp),contentAlignment=Alignment.Center) {Icon(icon,null,Modifier.size(23.dp))}}
            Text(label,style=MaterialTheme.typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
        }
    }
}

// shortcut: Kachelposition als einfacher Merker statt Shared-Element-Übergang, reicht für das Öffnen aus dem Raster
internal object ViewerLaunch {
    private var at = 0L
    // Nur ein frischer Tipp zählt, sonst öffnete z. B. die Suche später von einer alten Kachel aus
    var bounds: androidx.compose.ui.geometry.Rect? = null
        get() = field?.takeIf { android.os.SystemClock.uptimeMillis() - at < 1000 }
        set(value) { field = value; at = android.os.SystemClock.uptimeMillis() }
}
