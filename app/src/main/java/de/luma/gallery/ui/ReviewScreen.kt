package de.luma.gallery.ui

import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.R
import de.luma.gallery.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

internal val LocalReviewDraft=staticCompositionLocalOf<de.luma.gallery.data.ReviewDraft?> {null}

@Composable
fun ReviewScreen(ids:List<String>,media:List<GalleryMedia>,settings:AppSettings,onBack:()->Unit,onPause:(()->Unit)?=null,onReviewSound:(Boolean)->Unit={},onApply:(ReviewSession)->Unit) {
    val strings=appStrings()
    val haptic=LocalHapticFeedback.current
    val draft=LocalReviewDraft.current
    // Kartengrößen (Serien) stehen im Entwurf, der vor dem Öffnen immer gespeichert wird
    val saved=remember(ids) {draft?.read()?.takeIf {it.ids==ids}}
    val groups=saved?.groups.orEmpty()
    var decisions by rememberSaveable(ids) {mutableStateOf(saved?.decisions?.map {it.name}.orEmpty())}
    val session=ReviewSession(ids,decisions.map {ReviewAction.valueOf(it)},groups)
    // Nachschlagen über eine Tabelle statt die ganze Bibliothek bei jeder Entscheidung zu durchsuchen
    val byId=remember(media) {media.associateBy {it.id}}
    val card=session.currentCard
    val isSeries=card.size>1
    val series=remember(card,byId) {if(isSeries) card.mapNotNull {byId[it]} else emptyList()}
    // Gewähltes Foto je Serie (Schlüssel: erstes Foto); bleibt nach Rückgängig erhalten
    var picks by rememberSaveable(ids) {mutableStateOf(mapOf<String,String>())}
    val picked=card.firstOrNull()?.let {picks[it]}
    val context=androidx.compose.ui.platform.LocalContext.current
    // Schärfe der Serie im Hintergrund; danach schon die nächste Serie vormessen, damit der Vorschlag gleich dasteht
    val following=if(isSeries) session.card(session.step+1) else emptyList()
    val scores by produceState(SeriesScores(),series) {
        value=SeriesScores()
        if(series.isEmpty()) return@produceState
        series.forEach {photo->de.luma.gallery.data.Sharpness.cachedScore(context,photo)?.let {value=value.copy(values=value.values+(photo.id to it))}}
        value=value.copy(done=true)
        if(following.size>1) following.forEach {id->byId[id]?.let {de.luma.gallery.data.Sharpness.cachedScore(context,it)}}
    }
    val suggestedId=if(scores.done && scores.values.isNotEmpty()) series.maxByOrNull {scores.values[it.id] ?: -1.0}?.id else null
    val chosenId=picked?.takeIf {it in card} ?: suggestedId ?: series.firstOrNull()?.id
    val item=if(isSeries) chosenId?.let {byId[it]} else session.currentId?.let {byId[it]}
    // Die Wischkarte hält ihren Rückruf fest; ohne das bliebe die Wahl von vor der Schärfemessung hängen
    val latestChosen by rememberUpdatedState(chosenId)
    val next=session.nextId?.let {byId[it]}
    val hasVideo=remember(ids,byId) {ids.any {byId[it]?.isVideo==true}}
    var finish by remember {mutableStateOf(false)}
    var leaving by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var feedback by remember {mutableStateOf<ReviewAction?>(null)}
    var feedbackKey by remember {mutableIntStateOf(0)}
    var feedbackVisible by remember {mutableStateOf(false)}
    var undoFeedback by remember {mutableStateOf(false)}
    val animate=settings.reviewPlayful && settings.thumbnailAnimations
    var actionsOpen by remember {mutableStateOf(false)}
    // Ton gilt sofort und wird als Einstellung gespeichert; ändert sie sich von außen, zieht der Knopf nach
    var sound by rememberSaveable {mutableStateOf(settings.reviewSound)}
    LaunchedEffect(settings.reviewSound) {sound=settings.reviewSound}
    fun choose(action:ReviewAction) {
        val current=ReviewSession(ids,decisions.map {ReviewAction.valueOf(it)},groups)
        if(current.finished || current.currentId!=session.currentId || finish || leaving || busy) return
        val keep=current.currentCard.indexOf(latestChosen)
        if(keep>=0 && current.currentCard.size>1) picks=picks+(current.currentCard.first() to current.currentCard[keep])
        val updated=current.choose(action,keep.coerceAtLeast(0))
        draft?.save(updated)
        decisions=updated.decisions.map {it.name}
        feedback=action;feedbackKey++;undoFeedback=false;feedbackVisible=true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun undo() {
        if(busy) return
        val updated=session.undo()
        draft?.save(updated)
        decisions=updated.decisions.map {it.name};feedbackVisible=false;undoFeedback=true;feedbackKey++
    }
    LaunchedEffect(feedbackKey) {
        if(feedbackVisible || undoFeedback) {delay(1200);feedbackVisible=false;undoFeedback=false}
    }
    val leave={if(decisions.isEmpty()) onBack() else leaving=true}
    androidx.activity.compose.BackHandler {leave()}
    if(leaving) CompactDialog(strings.getString(R.string.review_discard_title),{leaving=false},actions={
        TextButton(onClick={leaving=false}) {Text(strings.getString(R.string.cancel))}
        onPause?.let {TextButton(onClick={leaving=false;it()}) {Text(strings.getString(R.string.review_pause))}}
        TextButton(onClick=onBack) {Text(strings.getString(R.string.review_discard))}
    }) {Text(strings.getString(R.string.review_discard_hint))}
    if(finish) CompactDialog(strings.getString(R.string.review_summary),{finish=false},actions={
        TextButton(onClick={finish=false}) {Text(strings.getString(R.string.back))}
        Button(onClick={finish=false;onApply(session)}) {Text(strings.getString(R.string.review_apply))}
    }) {
        Text(strings.getString(R.string.review_progress,session.step,session.steps),style=MaterialTheme.typography.titleMedium)
        ReviewAction.entries.forEach {action->
            val count=session.selected(action).size
            if(count>0) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                ReviewActionGlyph(action,Modifier.size(40.dp))
                Text(strings.getString(R.string.review_action_count,strings.getString(action.labelRes),count))
            }
        }
        if(!session.finished) Text(strings.getString(R.string.review_remaining,ids.size-decisions.size))
        Text(strings.getString(R.string.review_confirm_hint),style=MaterialTheme.typography.bodySmall)
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().semantics {paneTitle=strings.getString(R.string.review_title)}) {
        val compact=LocalDensity.current.fontScale>1.25f || maxHeight<600.dp
        // Quer: Navigation links, Entscheidungen rechts, die Karte bekommt die volle Höhe
        val side=maxWidth>maxHeight && maxWidth>=600.dp
        val railLabels=maxHeight>=460.dp
        val progressText=strings.getString(R.string.review_progress,session.step,session.steps)
        val progressValue={if(session.steps==0) 1f else session.step.toFloat()/session.steps}
        @Composable fun SoundToggle() {
            if(hasVideo) Box(Modifier.testTag("review_sound")) {
                LabeledIconButton(if(sound) androidx.compose.material.icons.Icons.AutoMirrored.Rounded.VolumeUp else LumaIcons.VolumeOff,
                    strings.getString(if(sound) R.string.video_sound_off else R.string.video_sound_on),{sound=!sound;onReviewSound(sound)},active=sound)
            }
        }
        @Composable fun MoreMenu() {
            Box {
                LabeledIconButton(LumaIcons.More,strings.getString(R.string.more_actions),{actionsOpen=true},enabled=!session.finished && !busy)
                DropdownMenu(actionsOpen,{actionsOpen=false}) {
                    (if(item==null) listOf(ReviewAction.SKIP) else listOf(ReviewAction.REMOVE,ReviewAction.KEEP,ReviewAction.FAVORITE,ReviewAction.ARCHIVE,ReviewAction.SKIP)).forEach {action->
                        DropdownMenuItem(text={Text(strings.getString(action.cardLabelRes(isSeries)),color=if(action==ReviewAction.REMOVE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)},leadingIcon={Icon(action.icon,null)},onClick={actionsOpen=false;choose(action)},enabled=!busy && !session.finished)
                    }
                }
            }
        }
        @Composable fun FinishButton() {LabeledIconButton(LumaIcons.Check,strings.getString(R.string.review_finish),{finish=true},enabled=decisions.isNotEmpty() && !busy)}
        @Composable fun Tally() {
            // Laufende Bilanz: wie viele je Aktion und wie viel Platz frei wird
            val tally=ReviewAction.entries.filter {it!=ReviewAction.SKIP}.map {it to session.selected(it)}.filter {it.second.isNotEmpty()}
            if(tally.isNotEmpty()) Row(Modifier.padding(top=4.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
                tally.forEach {(action,ids)->Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                    Icon(action.icon,null,Modifier.size(14.dp),tint=reviewTint(action));Text(ids.size.toString(),style=MaterialTheme.typography.labelMedium)}}
                val removed=tally.firstOrNull {it.first==ReviewAction.REMOVE}?.second.orEmpty()
                val freed=remember(removed,byId) {removed.sumOf {byId[it]?.size?.coerceAtLeast(0) ?: 0L}}
                if(freed>0) Text(strings.getString(R.string.review_freed,android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current,freed)),
                    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
        @Composable fun Header() {
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                LabeledIconButton(LumaIcons.ArrowBack,strings.getString(R.string.back),leave)
                Column(Modifier.weight(1f).padding(horizontal=8.dp)) {
                    Text(progressText,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurface,maxLines=1,overflow=TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(progress=progressValue,modifier=Modifier.fillMaxWidth().height(4.dp),trackColor=MaterialTheme.colorScheme.surfaceContainerHighest)
                    if(!compact) Tally()
                }
                SoundToggle();MoreMenu();FinishButton()
            }
        }
        @Composable fun Rail() {
            Column(Modifier.fillMaxHeight().width(76.dp).padding(vertical=4.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween) {
                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    LabeledIconButton(LumaIcons.ArrowBack,strings.getString(R.string.back),leave)
                    Text(progressText,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurface,maxLines=2,textAlign=TextAlign.Center)
                    LinearProgressIndicator(progress=progressValue,modifier=Modifier.width(48.dp).height(4.dp),trackColor=MaterialTheme.colorScheme.surfaceContainerHighest)
                }
                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)) {SoundToggle();MoreMenu();FinishButton()}
            }
        }
        @Composable fun Deck(modifier:Modifier) {
            BoxWithConstraints(modifier.padding(horizontal=8.dp,vertical=6.dp).clipToBounds(),contentAlignment=Alignment.Center) {
                val tight=maxHeight<170.dp
                if(session.finished) Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Surface(shape=CircleShape,color=MaterialTheme.colorScheme.primaryContainer) {Icon(LumaIcons.Check,null,Modifier.padding(22.dp).size(34.dp),tint=MaterialTheme.colorScheme.primary)}
                    Text(strings.getString(R.string.review_done),style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
                    Text(strings.getString(R.string.review_complete_hint),textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick={finish=true},enabled=decisions.isNotEmpty()) {Text(strings.getString(R.string.review_summary))}
                } else key(session.currentId) {
                    Box(Modifier.widthIn(max=640.dp).fillMaxSize(),contentAlignment=Alignment.Center) {
                        ReviewPhotoDeck(item,next,settings,finish || leaving,busy,{busy=it},{action->busy=false;choose(action)},
                            {feedbackVisible=false;undoFeedback=false},!sound,SeriesCard(series,chosenId,suggestedId,isSeries && !scores.done) {id->card.firstOrNull()?.let {picks=picks+(it to id)}}.takeIf {isSeries})
                    }
                }
                val visible=feedbackVisible && settings.reviewPlayful
                val transition=remember(feedbackKey) {MutableTransitionState(false)}
                transition.targetState=visible
                androidx.compose.animation.AnimatedVisibility(visibleState=transition,modifier=Modifier.align(if(feedbackKey%2==0) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft).padding(12.dp),
                    enter=if(animate) fadeIn(tween(110))+scaleIn(spring(dampingRatio=.65f,stiffness=Spring.StiffnessMedium),initialScale=.78f)+slideInVertically {it/4} else fadeIn(snap()),
                    exit=if(animate) fadeOut(tween(180))+scaleOut(tween(180),targetScale=.94f)+slideOutVertically {-it/5} else fadeOut(snap())) {
                    feedback?.let {action->
                        ReviewPopup(action,strings.getString(action.feedbackRes(feedbackKey)),Modifier.testTag("review_feedback").semantics {liveRegion=LiveRegionMode.Polite},
                            hint=if(action in listOf(ReviewAction.REMOVE,ReviewAction.ARCHIVE,ReviewAction.FAVORITE)) strings.getString(R.string.review_marked) else strings.getString(action.labelRes),
                            compact=tight,left=feedbackKey%2!=0)
                    }
                }
                if(undoFeedback && settings.reviewPlayful) Surface(Modifier.align(Alignment.TopCenter).padding(12.dp).semantics {liveRegion=LiveRegionMode.Polite},shape=ReviewBubbleShape(true),color=MaterialTheme.colorScheme.surfaceContainerHigh,shadowElevation=6.dp) {
                    Row(Modifier.padding(start=16.dp,end=16.dp,top=12.dp,bottom=20.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {Icon(LumaIcons.Undo,null,Modifier.size(20.dp));Text(strings.getString(R.string.review_undo_feedback),style=MaterialTheme.typography.labelLarge,maxLines=2)}
                }
            }
        }
        @Composable fun Bar(vertical:Boolean) {key(session.currentId) {ReviewActionBar(settings.reviewLeft,settings.reviewRight,!busy && !finish && !leaving && !session.finished,decisions.isNotEmpty() && !busy,item!=null,::undo,::choose,vertical,!vertical || railLabels,isSeries)}}
        Column(Modifier.fillMaxSize()) {
            if(!side) Header()
            // Karte bleibt an derselben Stelle im Baum, sonst ginge ein Wischen beim Drehen verloren
            Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                if(side) Rail()
                Deck(Modifier.weight(1f).fillMaxHeight())
                if(side) Bar(true)
            }
            if(!side) Bar(false)
        }
    }
}

@Composable
private fun ReviewPhotoDeck(item:GalleryMedia?,next:GalleryMedia?,settings:AppSettings,blocked:Boolean,busy:Boolean,onBusy:(Boolean)->Unit,onChoose:(ReviewAction)->Unit,onDragStart:()->Unit,videoMuted:Boolean,series:SeriesCard?=null) {
    val strings=appStrings()
    val haptic=LocalHapticFeedback.current
    val scope=rememberCoroutineScope()
    var drag by remember {mutableStateOf(Offset.Zero)}
    var dragging by remember {mutableStateOf(false)}
    var exiting by remember {mutableStateOf(false)}
    var flying by remember {mutableStateOf(false)}
    var crossed by remember {mutableStateOf(false)}
    var returning by remember {mutableStateOf<kotlinx.coroutines.Job?>(null)}
    val flight=remember {Animatable(Offset.Zero,Offset.VectorConverter)}
    val animate=settings.reviewPlayful && settings.thumbnailAnimations
    val entry=remember {Animatable(if(animate) .06f else 0f)}
    LaunchedEffect(animate) {if(animate) entry.animateTo(0f,spring(dampingRatio=.75f,stiffness=Spring.StiffnessMedium)) else entry.snapTo(0f)}
    val updatedChoose by rememberUpdatedState(onChoose)
    val updatedBusy by rememberUpdatedState(busy || blocked)
    val context=androidx.compose.ui.platform.LocalContext.current
    val dateFormat=remember {java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG)}
    DisposableEffect(Unit) {onDispose {onBusy(false)}}
    LaunchedEffect(blocked) {
        if(blocked && exiting) {flight.stop();drag=Offset.Zero;dragging=false;exiting=false;flying=false;onBusy(false)}
    }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val density=LocalDensity.current
        val width=with(density) {maxWidth.toPx().coerceAtLeast(1f)}
        val height=with(density) {maxHeight.toPx().coerceAtLeast(1f)}
        val threshold=width*.24f
        val upThreshold=height*.16f
        val slop=with(density) {18.dp.toPx()}
        // Die Lage wird nur beim Zeichnen gelesen, so setzt Wischen nicht jedes Bild neu zusammen
        fun position()=if(flying) flight.value else drag
        // Nach oben (deutlich mehr hoch als seitlich), sonst links oder rechts; jede Richtung mit ihrer eingestellten Aktion
        fun upward(p:Offset)=item!=null && -p.y>abs(p.x) && -p.y>slop
        fun actionFor(p:Offset)=when {item==null->ReviewAction.SKIP;upward(p)->settings.reviewUp;p.x<0->settings.reviewLeft;else->settings.reviewRight}
        fun ready(p:Offset)=if(upward(p)) -p.y>=upThreshold else abs(p.x)>=threshold
        fun progress():Float {val p=position();return (if(upward(p)) -p.y/upThreshold else abs(p.x)/threshold).coerceIn(0f,1f)}
        val keys=arrayOf<Any?>(item?.id,settings.reviewLeft,settings.reviewRight,settings.reviewUp,width,height,slop)
        val up by remember(*keys) {derivedStateOf {upward(position())}}
        val action by remember(*keys) {derivedStateOf {actionFor(position())}}
        val armed by remember(*keys) {derivedStateOf {ready(position())}}
        val stamped by remember(*keys) {derivedStateOf {val p=position();abs(p.x)>slop || -p.y>slop}}
        val leftward by remember(*keys) {derivedStateOf {position().x<0}}
        fun Offset.tilt()=if(animate) (x/width*10f).coerceIn(-12f,12f) else 0f
        val shape=RoundedCornerShape(32.dp)
        // Stapel: angedeutete dritte Karte und die nächste Karte, die beim Wischen nach vorn rückt
        Surface(Modifier.fillMaxSize().padding(horizontal=30.dp).padding(top=26.dp).clearAndSetSemantics {},shape=shape,color=MaterialTheme.colorScheme.surfaceContainerHigh) {}
        if(next!=null) Surface(Modifier.fillMaxSize().padding(horizontal=14.dp).padding(top=13.dp).graphicsLayer {val scale=.97f+.03f*progress();scaleX=scale;scaleY=scale}.clearAndSetSemantics {},shape=shape,color=MaterialTheme.colorScheme.surfaceContainerLow) {
            AsyncImage(next.uri,null,Modifier.fillMaxSize().graphicsLayer {alpha=.5f+.5f*progress()},contentScale=ContentScale.Crop)
        }
        Surface(Modifier.fillMaxSize().testTag("review_card").graphicsLayer {
            val p=position()
            translationX=p.x;translationY=p.y
            scaleX=1f-entry.value;scaleY=1f-entry.value
            rotationZ=p.tilt()
        }.semantics(mergeDescendants=true) {
            stateDescription=strings.getString(if(settings.reviewGestures) R.string.review_swipe_instruction else R.string.review_menu_hint,
                strings.getString(if(item==null) ReviewAction.SKIP.labelRes else settings.reviewLeft.cardLabelRes(series!=null)),strings.getString(if(item==null) ReviewAction.SKIP.labelRes else settings.reviewRight.cardLabelRes(series!=null)))
            customActions=(if(item==null) listOf(ReviewAction.SKIP) else ReviewAction.entries).map {choice->
                CustomAccessibilityAction(strings.getString(choice.cardLabelRes(series!=null))) {if(updatedBusy || exiting) false else {exiting=true;updatedChoose(choice);true}}
            }
        }.pointerInput(settings.reviewGestures,settings.reviewLeft,settings.reviewRight,settings.reviewUp,width,height,item?.id) {
            if(settings.reviewGestures) detectDragGestures(onDragStart={
                if(!updatedBusy && !exiting) {
                    // Greift man die zurückfedernde Karte, geht es von ihrer jetzigen Lage aus weiter
                    returning?.cancel();returning=null
                    if(flying) {drag=flight.value;flying=false}
                    dragging=true;crossed=false;onDragStart()
                }
            },onDragEnd={
                if(!updatedBusy && !exiting && ready(drag)) {
                    val choice=actionFor(drag);val start=drag
                    val target=if(upward(start)) Offset(start.x,-height*1.4f) else Offset(if(start.x<0) -width*1.4f else width*1.4f,start.y*1.5f)
                    exiting=true;dragging=false
                    if(animate) {
                        onBusy(true)
                        scope.launch {flight.snapTo(start);flying=true;flight.animateTo(target,tween(200,easing=FastOutLinearInEasing));updatedChoose(choice)}
                    } else updatedChoose(choice)
                } else if(!exiting) {
                    // Während die Karte hinausfliegt, darf ein neuer Wisch den Flug nicht abbrechen (sonst bliebe der Stapel gesperrt)
                    val start=drag;dragging=false;drag=Offset.Zero;crossed=false
                    if(animate && start!=Offset.Zero) returning=scope.launch {
                        flight.snapTo(start);flying=true
                        flight.animateTo(Offset.Zero,spring(dampingRatio=.7f,stiffness=Spring.StiffnessMediumLow))
                        flying=false;returning=null
                    }
                }
            },onDragCancel={if(!exiting) {dragging=false;drag=Offset.Zero;crossed=false}}) {change,amount->
                change.consume()
                if(!updatedBusy && !exiting) {
                    drag=Offset((drag.x+amount.x).coerceIn(-width*1.2f,width*1.2f),(drag.y+amount.y).coerceIn(-height,height*.25f))
                    val nowReady=ready(drag)
                    if(nowReady && !crossed) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    crossed=nowReady
                }
            }
        },shape=shape,color=if(android.os.Build.VERSION.SDK_INT>=31) Color.Black else MaterialTheme.colorScheme.surfaceContainerLow,shadowElevation=if(dragging) 14.dp else 6.dp) {
            Box(contentAlignment=Alignment.Center) {
                var previewFailed by remember(item?.uri) {mutableStateOf(false)}
                // Unscharfer Hintergrund aus einer kleinen Fassung des Fotos füllt die Ränder, das Foto selbst bleibt ganz sichtbar
                if(item!=null && !item.isVideo && android.os.Build.VERSION.SDK_INT>=31) AsyncImage(coil.request.ImageRequest.Builder(context).data(item.uri).size(160).build(),null,
                    Modifier.fillMaxSize().blur(48.dp),contentScale=ContentScale.Crop,alpha=.55f)
                if(item?.isVideo==true) ReviewVideoPreview(item,settings.autoPlayVideos,!blocked && !busy && !dragging && !exiting,videoMuted)
                else if(item!=null) AsyncImage(item.uri,item.name,Modifier.fillMaxSize(),contentScale=ContentScale.Fit,onError={previewFailed=true},onSuccess={previewFailed=false})
                if(item==null || previewFailed && item.isVideo.not()) Column(Modifier.padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Icon(if(item?.isVideo==true) LumaIcons.PlayArrow else LumaIcons.PhotoLibrary,null,Modifier.size(40.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(strings.getString(if(item==null) R.string.review_source_missing else R.string.preview_unavailable),textAlign=TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if(item!=null && !item.isVideo) Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.6f))))
                    .padding(start=20.dp,end=20.dp,top=36.dp,bottom=18.dp)) {
                    Column(Modifier.clearAndSetSemantics {}) {
                        Text(dateFormat.format(java.util.Date(item.timestamp)),color=Color.White,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(if(series!=null) strings.getQuantityString(R.plurals.review_series_photos,series.photos.size,series.photos.size)+" · "+strings.getString(if(series.checking) R.string.review_series_checking else R.string.review_series_hint)
                            else listOfNotNull(item.album.takeIf {it.isNotBlank()},item.size.takeIf {it>0}?.let {android.text.format.Formatter.formatShortFileSize(context,it)}).joinToString(" · "),
                            color=Color.White.copy(alpha=.8f),style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                    if(series!=null) SeriesStrip(series)
                }
                val tint=reviewTint(action)
                Box(Modifier.matchParentSize().drawBehind {val p=progress();if(p>0f) drawRect(tint.copy(alpha=.28f*p))})
            }
        }
        // Eigene Ebene über der Karte, wandert mit ihr; so bleibt der Stempel für Bedienhilfen eigenständig
        if(stamped) Box(Modifier.fillMaxSize().graphicsLayer {
            val p=position();translationX=p.x;translationY=p.y;rotationZ=p.tilt()
        }) {
            ReviewStamp(action,strings.getString(if(settings.reviewPlayful) action.stampRes else action.labelRes),
                    if(armed) strings.getString(R.string.review_release_short) else series?.let {strings.getString(action.cardLabelRes(true))},::progress,
                    Modifier.align(when {up->Alignment.Center;leftward->AbsoluteAlignment.TopRight;else->AbsoluteAlignment.TopLeft}).padding(24.dp).testTag("review_drag_stamp"),
                    if(up) 0f else if(leftward) 14f else -14f)
        }
    }
}

// Stempel auf der Karte, leicht gekippt wie ein Aufdruck
@Composable
private fun ReviewStamp(action:ReviewAction,title:String,hint:String?,progress:()->Float,modifier:Modifier,tilt:Float) {
    val tint=reviewTint(action)
    Surface(modifier.graphicsLayer {val p=progress();rotationZ=tilt;alpha=.35f+.65f*p;val scale=.9f+.1f*p;scaleX=scale;scaleY=scale},shape=RoundedCornerShape(16.dp),
        color=MaterialTheme.colorScheme.surface.copy(alpha=.9f),border=BorderStroke(3.dp,tint)) {
        Row(Modifier.padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Icon(action.icon,null,Modifier.size(26.dp),tint=tint)
            Column {
                Text(title,color=reviewInk(action),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,maxLines=1)
                if(hint!=null) Text(hint,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
            }
        }
    }
}

@Composable
private fun ReviewActionBar(left:ReviewAction,right:ReviewAction,enabled:Boolean,canUndo:Boolean,hasItem:Boolean,onUndo:()->Unit,onChoose:(ReviewAction)->Unit,vertical:Boolean=false,labels:Boolean=true,series:Boolean=false) {
    val strings=appStrings()
    @Composable fun Round(icon:ImageVector,label:String,size:androidx.compose.ui.unit.Dp,action:ReviewAction?,active:Boolean,tag:String,showLabel:Boolean,modifier:Modifier,onClick:()->Unit) {
        Column(modifier.testTag(tag),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Surface(onClick=onClick,enabled=active,shape=CircleShape,color=if(action==null) MaterialTheme.colorScheme.surfaceContainerHigh else reviewBackground(action),
                contentColor=if(action==null) MaterialTheme.colorScheme.onSurfaceVariant else reviewInk(action),
                border=action?.let {BorderStroke(2.dp,reviewTint(it).copy(alpha=.5f))},shadowElevation=if(size>56.dp) 6.dp else 2.dp,
                modifier=Modifier.size(size).graphicsLayer {alpha=if(active) 1f else .4f}.semantics {contentDescription=label}) {
                Box(contentAlignment=Alignment.Center) {Icon(icon,null,Modifier.size(size*.44f))}
            }
            if(showLabel) Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center,modifier=Modifier.clearAndSetSemantics {})
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        @Composable fun Buttons(cell:Modifier) {
            Round(LumaIcons.Undo,strings.getString(R.string.undo),46.dp,null,canUndo,"review_undo",false,cell,onUndo)
            val first=if(hasItem) left else ReviewAction.SKIP;val second=if(hasItem) right else ReviewAction.SKIP
            Round(first.icon,strings.getString(first.cardLabelRes(series)),66.dp,first,enabled,"review_direction_left",labels,cell) {onChoose(first)}
            Round(LumaIcons.Star,strings.getString(if(series) ReviewAction.FAVORITE.cardLabelRes(true) else R.string.favorite),52.dp,ReviewAction.FAVORITE,enabled && hasItem,"review_favorite",labels,cell) {onChoose(ReviewAction.FAVORITE)}
            Round(second.icon,strings.getString(second.cardLabelRes(series)),66.dp,second,enabled,"review_direction_right",labels,cell) {onChoose(second)}
            Round(LumaIcons.ArrowForward,strings.getString(R.string.review_skip),46.dp,null,enabled,"review_skip",false,cell) {onChoose(ReviewAction.SKIP)}
        }
        // Quer ohne Platz für Beschriftungen wird die Leiste schmaler, die Karte gewinnt die Breite
        if(vertical) Column(Modifier.fillMaxHeight().width(if(labels) 124.dp else 88.dp).verticalScroll(rememberScrollState()).padding(vertical=6.dp).testTag("review_directions"),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(if(labels) 0.dp else 8.dp,Alignment.CenterVertically)) {Buttons(Modifier)}
        else Row(Modifier.fillMaxWidth().wrapContentWidth().widthIn(max=520.dp).padding(start=8.dp,end=8.dp,top=6.dp,bottom=10.dp).snackbarClearance().testTag("review_directions"),verticalAlignment=Alignment.Bottom) {Buttons(Modifier.weight(1f))}
    }
}

private val ReviewAction.icon:ImageVector get()=when(this) {
    ReviewAction.KEEP->LumaIcons.Check;ReviewAction.REMOVE->LumaIcons.DeleteOutline;ReviewAction.ARCHIVE->LumaIcons.Archive;ReviewAction.FAVORITE->LumaIcons.Favorite;ReviewAction.SKIP->LumaIcons.ArrowForward
}

// Bei Serien trifft die Aktion den Rest, das gewählte Foto bleibt
private fun ReviewAction.cardLabelRes(series:Boolean):Int = if(!series) labelRes else when(this) {
    ReviewAction.KEEP->R.string.review_series_keep_all;ReviewAction.REMOVE->R.string.review_series_remove_rest;ReviewAction.ARCHIVE->R.string.review_series_archive_rest
    ReviewAction.FAVORITE->R.string.review_series_favorite_rest;ReviewAction.SKIP->R.string.review_skip
}

private data class SeriesScores(val values:Map<String,Double> = emptyMap(),val done:Boolean=false)
private class SeriesCard(val photos:List<GalleryMedia>,val chosenId:String?,val suggestedId:String?,val checking:Boolean,val onPick:(String)->Unit)

// Leiste aller Serienfotos; scrollt nur, wenn sie überläuft, sonst bleibt Wischen auf ihr möglich
@Composable
private fun SeriesStrip(series:SeriesCard) {
    val strings=appStrings()
    val context=androidx.compose.ui.platform.LocalContext.current
    val scroll=rememberScrollState()
    val shape=RoundedCornerShape(12.dp)
    Row(Modifier.padding(top=10.dp).horizontalScroll(scroll,enabled=scroll.maxValue>0).testTag("review_series_strip"),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        series.photos.forEachIndexed {index,photo->
            val selected=photo.id==series.chosenId
            val suggested=photo.id==series.suggestedId
            val label=strings.getString(R.string.batch_preview_position,index+1,series.photos.size)+(if(suggested) ", "+strings.getString(R.string.review_series_suggested) else "")
            Box(Modifier.size(56.dp).clip(shape).border(if(selected) 3.dp else 1.dp,if(selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha=.45f),shape)
                .selectable(selected,role=androidx.compose.ui.semantics.Role.RadioButton) {series.onPick(photo.id)}
                .semantics {contentDescription=label;if(selected) stateDescription=strings.getString(R.string.review_series_chosen)}) {
                AsyncImage(remember(photo.uri) {coil.request.ImageRequest.Builder(context).data(photo.uri).size(160).build()},null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                if(suggested) Icon(LumaIcons.AutoAwesome,null,Modifier.align(Alignment.TopEnd).padding(3.dp).background(Color.Black.copy(alpha=.55f),CircleShape).padding(2.dp).size(12.dp),tint=Color.White)
                if(selected) Icon(LumaIcons.CheckCircle,null,Modifier.align(Alignment.BottomStart).padding(3.dp).background(MaterialTheme.colorScheme.primary,CircleShape).size(14.dp),tint=MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

private val ReviewAction.stampRes:Int get()=when(this) {
    ReviewAction.KEEP->R.string.review_stamp_keep;ReviewAction.REMOVE->R.string.review_stamp_remove;ReviewAction.ARCHIVE->R.string.review_stamp_archive;ReviewAction.FAVORITE->R.string.review_stamp_favorite;ReviewAction.SKIP->R.string.review_stamp_skip
}

@Composable
private fun reviewTint(action:ReviewAction):Color=when(action) {
    ReviewAction.REMOVE->MaterialTheme.colorScheme.error
    ReviewAction.SKIP->MaterialTheme.colorScheme.onSurfaceVariant
    ReviewAction.ARCHIVE->lerp(MaterialTheme.colorScheme.primary,Color(0xFFE2B75C),.55f)
    ReviewAction.FAVORITE->lerp(MaterialTheme.colorScheme.primary,Color(0xFFEB77A8),.55f)
    ReviewAction.KEEP->lerp(MaterialTheme.colorScheme.primary,Color(0xFF68D7A8),.5f)
}

@Composable
private fun reviewBackground(action:ReviewAction)=lerp(MaterialTheme.colorScheme.surfaceContainerHigh,reviewTint(action),.1f)

@Composable
private fun reviewInk(action:ReviewAction)=Color(readableAccent(reviewTint(action).toArgb(),reviewBackground(action).toArgb()))

@Composable
private fun ReviewActionGlyph(action:ReviewAction,modifier:Modifier=Modifier,progress:Float?=null) {
    Box(modifier,contentAlignment=Alignment.Center) {
        Surface(Modifier.fillMaxSize().padding(if(progress!=null) 4.dp else 0.dp),shape=CircleShape,color=reviewBackground(action),contentColor=reviewInk(action)) {
            Box(contentAlignment=Alignment.Center) {Icon(action.icon,null,Modifier.size(24.dp))}
        }
        if(progress!=null) CircularProgressIndicator(progress={progress},modifier=Modifier.fillMaxSize(),color=reviewInk(action),strokeWidth=2.dp,trackColor=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.4f))
    }
}

private fun ReviewAction.feedbackRes(sequence:Int):Int {
    val messages=when(this) {
        ReviewAction.KEEP->listOf(R.string.review_keep_bubble_1,R.string.review_keep_bubble_2,R.string.review_keep_bubble_3)
        ReviewAction.REMOVE->listOf(R.string.review_remove_bubble_1,R.string.review_remove_bubble_2,R.string.review_remove_bubble_3)
        ReviewAction.ARCHIVE->listOf(R.string.review_archive_bubble_1,R.string.review_archive_bubble_2,R.string.review_archive_bubble_3)
        ReviewAction.FAVORITE->listOf(R.string.review_favorite_bubble_1,R.string.review_favorite_bubble_2,R.string.review_favorite_bubble_3)
        ReviewAction.SKIP->listOf(R.string.review_skip_bubble_1,R.string.review_skip_bubble_2,R.string.review_skip_bubble_3)
    }
    return messages[(sequence-1).coerceAtLeast(0)%messages.size]
}

private class ReviewBubbleShape(val left:Boolean):Shape {
    override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline {
        val tail=with(density) {8.dp.toPx()}.coerceAtMost(size.height/4)
        val radius=with(density) {24.dp.toPx()}.coerceAtMost((size.height-tail)/2)
        val x=size.width*(if(left) .24f else .76f)
        val path=Path().apply {
            addRoundRect(RoundRect(Rect(0f,0f,size.width,size.height-tail),CornerRadius(radius,radius)))
            moveTo(x-tail,size.height-tail-1f)
            cubicTo(x-tail*.5f,size.height-tail*.6f,x-tail*.4f,size.height,x,size.height)
            cubicTo(x+tail*.4f,size.height,x+tail*.5f,size.height-tail*.6f,x+tail,size.height-tail-1f)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
private fun ReviewPopup(action:ReviewAction,title:String,modifier:Modifier=Modifier,hint:String?=null,progress:Float?=null,compact:Boolean=false,playful:Boolean=true,left:Boolean=false) {
    val tint=reviewTint(action)
    val background=reviewBackground(action)
    val ink=Color(readableAccent(tint.toArgb(),lerp(background,tint,.08f).toArgb()))
    val shape=if(playful) ReviewBubbleShape(left) else RoundedCornerShape(22.dp)
    Box(modifier.widthIn(max=280.dp).shadow(if(playful) 8.dp else 2.dp,shape).clip(shape).background(Brush.linearGradient(listOf(lerp(background,tint,.08f),background)))) {
        if(playful) Canvas(Modifier.matchParentSize()) {
            drawCircle(tint.copy(alpha=.12f),size.minDimension*.62f,Offset(if(left) size.width else 0f,0f))
            drawCircle(ink.copy(alpha=.16f),2.dp.toPx(),Offset(size.width-18.dp.toPx(),13.dp.toPx()))
            drawCircle(ink.copy(alpha=.1f),1.5.dp.toPx(),Offset(size.width-28.dp.toPx(),21.dp.toPx()))
        }
        Row(Modifier.padding(start=14.dp,end=18.dp,top=12.dp,bottom=if(playful) 20.dp else 12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            ReviewActionGlyph(action,Modifier.size(if(compact) 36.dp else 44.dp),progress)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(title,color=ink,style=if(compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(hint!=null) Text(hint,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
        }
    }
}
@Composable
fun ReviewGestureSettings(settings:AppSettings,enabled:Boolean,onSettings:(AppSettings)->Unit) {
    val strings=appStrings()
    Text(strings.getString(R.string.review_gestures),style=MaterialTheme.typography.titleSmall)
    Text(strings.getString(R.string.review_settings_hint),style=MaterialTheme.typography.bodySmall)
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(strings.getString(R.string.review_swipe_enabled),Modifier.weight(1f))
        Switch(settings.reviewGestures,{onSettings(settings.copy(reviewGestures=it))},enabled=enabled)
    }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(strings.getString(R.string.review_playful),Modifier.weight(1f))
        Switch(settings.reviewPlayful,{onSettings(settings.copy(reviewPlayful=it))},enabled=enabled)
    }
    Text(strings.getString(R.string.review_playful_hint),style=MaterialTheme.typography.bodySmall)
    // Links, nach oben und rechts: je eine eingestellte Aktion
    listOf(-1,0,1).forEach {side->
        var menu by remember {mutableStateOf(false)}
        val selected=when(side) {-1->settings.reviewLeft;0->settings.reviewUp;else->settings.reviewRight}
        Column {
            Text(strings.getString(when(side) {-1->R.string.review_left;0->R.string.review_up;else->R.string.review_right}),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
            Box {
                OutlinedButton(onClick={menu=true},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
                    Icon(selected.icon,null,Modifier.size(20.dp));Spacer(Modifier.width(8.dp))
                    Text(strings.getString(selected.labelRes),Modifier.weight(1f));Icon(LumaIcons.ChevronDown,null)
                }
                DropdownMenu(menu,{menu=false}) {ReviewAction.entries.forEach {action->DropdownMenuItem(text={Text(strings.getString(action.labelRes))},leadingIcon={Icon(action.icon,null)},trailingIcon={if(action==selected) Icon(LumaIcons.Check,null)},onClick={menu=false;onSettings(when(side) {-1->settings.copy(reviewLeft=action);0->settings.copy(reviewUp=action);else->settings.copy(reviewRight=action)})})}}
            }
        }
    }
}
