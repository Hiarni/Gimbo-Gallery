package de.luma.gallery.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import de.luma.gallery.R
import de.luma.gallery.GalleryViewModel
import de.luma.gallery.data.SourceProbe
import de.luma.gallery.data.VideoCompositionFactory
import de.luma.gallery.data.VideoEffects
import de.luma.gallery.data.VideoGrants
import de.luma.gallery.localization.userMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(item: GalleryMedia, mute: Boolean = false, startMs: Long = 0, endMs: Long = item.durationMs,
    playRequest: Int = 0, onError: (String) -> Unit = {}, recipe: VideoRecipe? = null, speed: Float = 1f, volume: Float = 1f,autoPlay:Boolean=false,showControls:Boolean=true,onSurfaceTap:(()->Unit)?=null,onPlayer:(androidx.media3.common.Player?)->Unit={},controlInsetPx:Int=0,playHandled:Int=0,onPlayHandled:(Int)->Unit={}) {
    VideoPreview(item.uri, onError) { onFailure ->
        ClipPlaybackSession(item, mute, startMs, endMs, playRequest, recipe, speed, volume,
            autoPlay, showControls, onSurfaceTap, controlInsetPx, playHandled, onPlayHandled, onPlayer, onFailure)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ClipPlaybackSession(item: GalleryMedia, mute: Boolean, startMs: Long, endMs: Long,
    playRequest: Int, recipe: VideoRecipe?, speed: Float, volume: Float, autoPlay: Boolean,
    showControls: Boolean, onSurfaceTap: (() -> Unit)?, controlInsetPx: Int, playHandled: Int, onPlayHandled: (Int) -> Unit, onPlayer: (androidx.media3.common.Player?) -> Unit, onFailure: (Exception) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentFailure by rememberUpdatedState(onFailure)
    val played by rememberUpdatedState(onPlayHandled)
    val info by produceState<SourceInfo?>(null, item.uri, recipe != null) {
        if (recipe != null) value = try { SourceProbe.inspect(context, item) } catch (error: Exception) { if (error is CancellationException) throw error; null }
    }
    val created = remember(item.uri) {
        videoPreviewResult {
            ExoPlayer.Builder(context).setLooper(android.os.Looper.getMainLooper())
                .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, true)
                .setHandleAudioBecomingNoisy(true).build()
        }
    }
    val player = created.getOrNull()
    if (player == null) {
        LaunchedEffect(created) { currentFailure(created.exceptionOrNull() as Exception) }
        return
    }
    DisposableEffect(player) { onPlayer(player); onDispose { onPlayer(null); videoPreviewOperation { player.release() } } }
    DisposableEffect(owner, player) {
        val lifecycle = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) videoPreviewOperation(currentFailure) { player.pause() }
        }
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { currentFailure(error) }
        }
        owner.lifecycle.addObserver(lifecycle)
        player.addListener(listener)
        onDispose {
            owner.lifecycle.removeObserver(lifecycle)
            videoPreviewOperation { player.removeListener(listener) }
        }
    }
    LaunchedEffect(player, startMs, endMs) {
        // Beim Ziehen am Trimmregler erst nach einer kurzen Pause neu laden, nicht bei jedem Zwischenwert
        if (player.mediaItemCount > 0) delay(150)
        videoPreviewOperation(currentFailure) {
            val builder = MediaItem.Builder().setUri(item.uri)
            if (endMs > startMs) builder.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs).setEndPositionMs(endMs).build())
            player.setMediaItem(builder.build())
            player.prepare()
        }
    }
    LaunchedEffect(player, autoPlay) { videoPreviewOperation(currentFailure) { player.playWhenReady = autoPlay } }
    LaunchedEffect(player, mute, speed, volume) {
        videoPreviewOperation(currentFailure) {
            player.volume = if (mute) 0f else volume.coerceIn(0f, 1f)
            player.playbackParameters = PlaybackParameters(speed)
        }
    }
    LaunchedEffect(player, info, listOf(recipe?.brightness, recipe?.contrast, recipe?.saturation, recipe?.caption,
        recipe?.quarterTurns, recipe?.flipHorizontal, recipe?.flipVertical, recipe?.cropBounds,
        recipe?.aspectRatio, recipe?.fillFrame, recipe?.temperature, recipe?.tint, recipe?.outputHeight)) {
        // Effekte bauen die Wiedergabekette neu auf: Reglerbewegungen zusammenfassen
        delay(100)
        videoPreviewOperation(currentFailure) {
            player.setVideoEffects(recipe?.let { r -> val size = info?.takeIf { r.caption?.visible == true }?.let { VideoCompositionFactory.previewSize(r, it) }; VideoEffects.visual(r, size?.width, size?.height) } ?: emptyList())
            if (!player.isPlaying) player.seekTo(player.currentPosition)
        }
    }
    LaunchedEffect(player, playRequest) {
        if (playRequest > playHandled) { videoPreviewOperation(currentFailure) { player.seekTo(0); player.play() }; played(playRequest) }
    }
    VideoPreviewSurface(player, showControls = showControls, onSurfaceTap = onSurfaceTap,
        controlInsetPx = controlInsetPx, redrawWhenResized = recipe != null, onFailure = currentFailure)
}

@OptIn(ExperimentalMaterial3Api::class,ExperimentalLayoutApi::class)
@Composable
fun VideoEditor(item: GalleryMedia, vm: GalleryViewModel, session: EditorSession, onBack: () -> Unit) {
    val strings = appStrings(); val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var history by remember(session.token) { mutableStateOf(VideoEditorHistory.restore(session.token, session.video ?: VideoRecipe(0, item.durationMs))) }
    LaunchedEffect(history) { VideoEditorHistory.save(session.token, history) }
    LaunchedEffect(Unit) { try { VideoGrants.sweep(context) } catch (e: Exception) { if (e is CancellationException) throw e } }
    var draft by remember(history.present) { mutableStateOf(history.present) }
    // Für die Dateiauswahl: das Einlesen läuft weiter, während der Nutzer schneidet
    val current by rememberUpdatedState(draft)
    var selected by rememberSaveable(session.token) { mutableStateOf("primary") }
    var page by rememberSaveable(session.token) { mutableStateOf(VideoToolPage.CLIPS) }
    // Je Bereich bleibt das zuletzt benutzte Werkzeug gewählt
    var chosen by rememberSaveable(session.token, stateSaver = videoToolsSaver) { mutableStateOf(DEFAULT_VIDEO_TOOLS) }
    var timelinePreview by rememberSaveable(session.token) { mutableStateOf(true) }
    var previewPositionMs by remember { mutableLongStateOf(0) }; var previewSeek by remember { mutableIntStateOf(0) }
    var play by remember { mutableIntStateOf(0) }; var played by remember { mutableIntStateOf(0) }; var error by remember { mutableStateOf<String?>(null) }
    // Gespeichert: Androids Rückfrage zum Überschreiben liefert ihr Ergebnis nach dem Drehen nur an einen noch vorhandenen Knopf
    var confirm by rememberSaveable { mutableStateOf(false) }; var projectDialog by rememberSaveable { mutableStateOf(false) }
    var preciseTrim by rememberSaveable {mutableStateOf(false)}
    // Kennung gespeichert: das Ergebnis des Dateiauswählers kommt nach dem Drehen sonst ins Leere
    var replacingClipId by rememberSaveable { mutableStateOf<String?>(null) }
    // Bisheriger und neuer Clip als Text: beide überstehen so das Drehen
    var replacingClip by rememberSaveable { mutableStateOf<String?>(null) }
    var clipReplacement by rememberSaveable { mutableStateOf<String?>(null) }
    var captionDialog by rememberSaveable { mutableStateOf(false) }
    val enteredProjectId = remember(session.token) { session.projectId }
    LaunchedEffect(session.projectId) { if (session.projectId != null && session.projectId != enteredProjectId) vm.videoDraft(session, draft) }
    val clips = draft.orderedClips(item); val active = clips.find { it.id == selected } ?: clips.firstOrNull()
    val project = state.projects.find { it.id == session.projectId }
    val sourceMime by produceState<String?>(null, item.uri) {
        value = withContext(Dispatchers.IO) {
            try { context.contentResolver.getType(item.uri) }
            catch (error: Exception) { if (error is CancellationException) throw error; null }
        }
    }
    // Der nächste gelungene Schritt räumt eine alte Fehlermeldung weg
    fun commit(value: VideoRecipe) { error = null; history = history.commit(value); if (value.isValid(item.durationMs)) vm.videoDraft(session, value) }
    fun accept(value: History<VideoRecipe>) { history = value; if (value.present.isValid(item.durationMs)) vm.videoDraft(session, value.present) }
    fun updateClip(clip: VideoClip) {
        draft = if (clip.id == "primary") draft.copy(startMs = clip.startMs, endMs = clip.endMs, mute = clip.mute, speed = clip.speed, volume = clip.volume)
            else draft.copy(extraClips = draft.extraClips.map { if (it.id == clip.id) clip else it })
    }
    val import by vm.videoImport.collectAsStateWithLifecycle()
    val importing = import?.let { it.token == session.token && it.running } == true
    LaunchedEffect(import) {
        val done = import?.takeIf { it.token == session.token && !it.running } ?: return@LaunchedEffect
        vm.videoImport.value = null
        done.error?.let { error = it }
        done.replacement?.let { clipReplacement = clipText(it) }
        done.apply?.let { step ->
            // Abgelehnt: inzwischen ist die Grenze an Clips, Tonspuren oder Ebenen erreicht
            val next = try { step(current) } catch (e: IllegalArgumentException) { null }
            if (next != null) commit(next) else { error = strings.getString(R.string.video_import_failed); vm.releaseImport(done.uris) }
        }
    }
    val addClips = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.size > current.additionalClipCapacity(item)) error = strings.getString(R.string.video_import_failed)
        else if (uris.isNotEmpty()) vm.importForVideo(session.token, uris) {
            val additions = uris.map { uri ->
                val source = vm.repository.inspectSource(uri); require(source.isVideo && source.durationMs in 500..604_800_000)
                VideoClip(UUID.randomUUID().toString(), source)
            }
            VideoImport(session.token, apply = { recipe -> require(additions.size <= recipe.additionalClipCapacity(item)); recipe.copy(extraClips = recipe.extraClips + additions) })
        }
    }
    val replaceClipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val previous = draft.extraClips.find { it.id == replacingClipId }
        replacingClip = previous?.takeIf { uri != null }?.let(::clipText); replacingClipId = null
        val app = context.applicationContext
        if (uri != null && previous != null) vm.importForVideo(session.token, listOf(uri)) {
            val source = vm.repository.inspectSource(uri)
            require(source.isVideo && source.durationMs in 500..604_800_000)
            de.luma.gallery.data.SourceProbe.inspect(app, source)
            val fits = previous.endMs <= source.durationMs
            VideoImport(session.token, replacement = previous.copy(source = source,
                startMs = if (fits) previous.startMs else 0,
                endMs = if (fits) previous.endMs else source.durationMs))
        }
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val app = context.applicationContext; val name = strings.getString(R.string.music)
        if (uri != null) vm.importForVideo(session.token, listOf(uri)) {
            val music = importMusic(app, uri, name)
            VideoImport(session.token, apply = { it.copy(music = music) })
        }
    }
    val tooShort = item.durationMs < 500
    // Die Vorschau zeigt ihren Fehler selbst: er verdrängt keinen Hinweis, der sonst nirgends steht
    val playbackFailed: (String) -> Unit = { if (error == null) error = it }
    // Die Clip-Vorschau kennt weder Übergänge, Musik, Ebenen noch Keyframes und wird nie lauter als das Original: dort zählt die ganze Zeitleiste.
    // Nach dem gesicherten Stand, damit die Vorschau nicht mitten im Ziehen wechselt
    val needsTimeline = page == VideoToolPage.ADVANCED || page == VideoToolPage.AUDIO || page == VideoToolPage.CLIPS && (chosen[page] == VideoTool.TRANSITION ||
        chosen[page] == VideoTool.VOLUME && (history.present.orderedClips(item).find { it.id == active?.id }?.volume ?: 1f) > 1f)
    val wholeTimeline = timelinePreview || needsTimeline
    val previewContent: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.padding(8.dp)) {
            if (wholeTimeline) VideoCompositionPreview(item, draft, play, previewPositionMs, previewSeek, played, { played = it }, playbackFailed)
            else active?.let { clip -> key(clip.id) { VideoPlayer(clip.source, clip.mute, clip.startMs, clip.endMs, play, playbackFailed, draft, clip.speed, clip.volume, playHandled = played, onPlayHandled = { played = it }) } }
        }
    }
    fun pick(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, tool: VideoTool, changed: Boolean = false) =
        EditorTool(icon, strings.getString(label), tool == chosen[page], changed) { chosen = chosen + (page to tool) }
    val tool = chosen[page]
    val tools = when (page) {
        VideoToolPage.CLIPS -> listOf(pick(LumaIcons.Cut, R.string.tool_trim, VideoTool.TRIM), pick(LumaIcons.Speed, R.string.tool_speed, VideoTool.SPEED, active?.speed != 1f),
            pick(LumaIcons.Volume, R.string.tool_volume, VideoTool.VOLUME, active?.let { it.volume != 1f || it.mute } == true),
            pick(LumaIcons.Transition, R.string.tool_transition, VideoTool.TRANSITION, draft.transitionMs > 0), pick(LumaIcons.More, R.string.tool_clip_actions, VideoTool.ACTIONS))
        VideoToolPage.FRAME -> listOf(pick(LumaIcons.Aspect, R.string.tool_aspect, VideoTool.ASPECT, draft.aspectRatio != null),
            EditorTool(LumaIcons.Rotate90DegreesCw, strings.getString(R.string.tool_rotate), changed = draft.quarterTurns.mod(4) != 0) { commit(draft.rotatedClockwise()) },
            EditorTool(LumaIcons.Flip, strings.getString(R.string.mirror), changed = draft.flipHorizontal) { commit(draft.copy(flipHorizontal = !draft.flipHorizontal)) },
            EditorTool(LumaIcons.SwapVertical, strings.getString(R.string.tool_flip_vertical), changed = draft.flipVertical) { commit(draft.copy(flipVertical = !draft.flipVertical)) },
            pick(LumaIcons.Tune, R.string.tool_precise, VideoTool.PRECISE, draft.cropBounds != null))
        VideoToolPage.COLOR -> listOf(pick(LumaIcons.Sun, R.string.brightness, VideoTool.BRIGHTNESS, draft.brightness != 0f), pick(LumaIcons.Contrast, R.string.contrast, VideoTool.CONTRAST, draft.contrast != 0f),
            pick(LumaIcons.Saturation, R.string.saturation, VideoTool.SATURATION, draft.saturation != 0f), pick(LumaIcons.Warmth, R.string.tool_warmth, VideoTool.WARMTH, draft.temperature != 0f),
            pick(LumaIcons.Tint, R.string.tool_tint, VideoTool.TINT, draft.tint != 0f), pick(LumaIcons.Text, R.string.text, VideoTool.TEXT, draft.caption != null))
        VideoToolPage.AUDIO -> listOf(pick(LumaIcons.Audio, R.string.music, VideoTool.MUSIC, draft.music != null), pick(LumaIcons.FadeIn, R.string.tool_fade_in, VideoTool.FADE_IN, draft.fadeInMs > 0),
            pick(LumaIcons.FadeOut, R.string.tool_fade_out, VideoTool.FADE_OUT, draft.fadeOutMs > 0))
        VideoToolPage.FILTERS, VideoToolPage.ADVANCED -> emptyList()
    }
    val controlsContent: @Composable (Modifier) -> Unit = { modifier ->
        if (state.exporting) ExportStatus(vm::cancelExport, state.exportSnapshot)
        else EditorAreas(modifier, VideoToolPage.entries, page, strings.getString(R.string.editor2_video_tools), { it.icon }, { strings.getString(it.labelRes) }, { page = it }) { inner -> Column(inner) {
            // Unter einer halben Sekunde lässt sich nichts sichern: sagen, warum Speichern grau bleibt
            (strings.getString(R.string.video_clip_min_length).takeIf { tooShort } ?: error)?.let { Text(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (tools.isNotEmpty()) key(page) { EditorToolRow(tools) } else Spacer(Modifier.height(12.dp))
            key(page) { Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
            when (page) {
            VideoToolPage.CLIPS -> {
            // Regler direkt unter den Clips, damit er ohne Scrollen zu sehen ist; die Wahl der Vorschau steht darunter
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton({ play++ }) { Icon(LumaIcons.PlayArrow, strings.getString(if (wholeTimeline) R.string.preview_timeline else R.string.play_clip)) }
            LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                itemsIndexed(clips, key = { _, clip -> clip.id }) { index, clip -> VideoClipCard(clip,index,active?.id==clip.id) {selected=clip.id;timelinePreview=false} }
                item { OutlinedButton(onClick = { addClips.launch(arrayOf("video/*")) }, enabled = draft.additionalClipCapacity(item) > 0 && !importing && !tooShort) { Icon(LumaIcons.Add, null); Text(strings.getString(R.string.add_video_clips)) } }
            }
            }
            when (tool) {
                VideoTool.TRANSITION -> SingleSlider(strings.getString(R.string.video_transition), draft.transitionMs / 1000f, 0f..2f, { draft = draft.copy(transitionMs = (it * 1000).toLong()) }, { commit(draft) },
                    percent = false, neutral = 0f, onReset = { commit(draft.copy(transitionMs = 0)) })
                VideoTool.SPEED -> active?.let { clip -> SingleSlider(strings.getString(R.string.video_speed), clip.speed, .25f..4f, { updateClip(clip.copy(speed = it)) }, { commit(draft) },
                    percent = false, neutral = 1f, onReset = { updateClip(clip.copy(speed = 1f)); commit(draft) }) }
                VideoTool.VOLUME -> active?.let { clip ->
                    SingleSlider(strings.getString(R.string.audio_volume), clip.volume, 0f..2f, { updateClip(clip.copy(volume = it)) }, { commit(draft) },
                        percent = false, neutral = 1f, onReset = { updateClip(clip.copy(volume = 1f)); commit(draft) })
                    SettingSwitch(strings.getString(R.string.mute_audio), null, clip.mute, true) { updateClip(clip.copy(mute = it)); commit(draft) }
                }
                VideoTool.ACTIONS -> active?.let { clip ->
                    val index = clips.indexOf(clip)
                    fun shift(by: Int) { val order = clips.map { it.id }.toMutableList(); java.util.Collections.swap(order, index, index + by); commit(draft.copy(clipOrder = order)) }
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { shift(-1) }, enabled = index > 0) { Text(strings.getString(R.string.move_up)) }
                        TextButton(onClick = { shift(1) }, enabled = index < clips.lastIndex) { Text(strings.getString(R.string.move_down)) }
                        TextButton(onClick={if(draft.additionalClipCapacity(item)>0) commit(draft.duplicateClip(item,clip.id))},enabled=draft.additionalClipCapacity(item)>0) {Text(strings.getString(R.string.duplicate_clip))}
                        TextButton(onClick={if(draft.additionalClipCapacity(item)>0) commit(draft.splitClip(item,clip.id,(clip.startMs+clip.endMs)/2))},enabled=draft.additionalClipCapacity(item)>0 && clip.endMs-clip.startMs>=1000) {Text(strings.getString(R.string.split_clip_middle))}
                        if (clip.id != "primary") TextButton(onClick = { replacingClipId = clip.id; replaceClipPicker.launch(arrayOf("video/*")) }, enabled = !importing) {
                            Text(strings.getString(R.string.replace_clip))
                        }
                        TextButton(onClick = { commit(if (clip.id == "primary") draft.copy(includeSource = false) else draft.copy(extraClips = draft.extraClips.filter { it.id != clip.id })) }, enabled = clips.size > 1,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(strings.getString(R.string.remove_clip)) }
                    }
                    Text(strings.getString(R.string.timeline_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> active?.let { clip ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${videoTimecode(clip.startMs)} – ${videoTimecode(clip.endMs)}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        IconButton({ preciseTrim = true }) { Icon(LumaIcons.Tune, strings.getString(R.string.precise_trim)) }
                    }
                    RangeSlider(clip.startMs.toFloat()..clip.endMs.toFloat(), { range -> if (range.endInclusive - range.start >= 500)
                        updateClip(clip.copy(startMs = range.start.toLong(), endMs = range.endInclusive.toLong().coerceAtMost(clip.source.durationMs))) }, onValueChangeFinished = { commit(draft) }, valueRange = 0f..maxOf(clip.source.durationMs.toFloat(), 1f), modifier = Modifier.semantics { contentDescription = strings.getString(R.string.trim_range) })
                    Text(strings.getString(R.string.total_video_length, durationLabel(draft.outputDuration(item))), style = MaterialTheme.typography.labelLarge)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(wholeTimeline, { timelinePreview = true }, { Text(strings.getString(R.string.preview_all)) })
                FilterChip(!wholeTimeline, { timelinePreview = false }, { Text(strings.getString(R.string.preview_clip)) }, enabled = !needsTimeline)
            }
            }
            VideoToolPage.FRAME -> VideoGeometryControls(tool == VideoTool.PRECISE,draft,{draft=it},{commit(draft)},::commit)
            VideoToolPage.FILTERS -> VideoFilterControls(draft,{draft=it},{commit(draft)},::commit)
            VideoToolPage.COLOR -> {
            @Composable fun slider(title: Int, value: Float, set: (Float) -> VideoRecipe) = key(title) {
                SingleSlider(strings.getString(title), value, -1f..1f, { draft = set(it) }, { commit(draft) }, onReset = { commit(set(0f)) }) }
            when (tool) {
                VideoTool.CONTRAST -> slider(R.string.contrast, draft.contrast) { draft.copy(contrast = it) }
                VideoTool.SATURATION -> slider(R.string.saturation, draft.saturation) { draft.copy(saturation = it) }
                VideoTool.WARMTH -> slider(R.string.temperature, draft.temperature) { draft.copy(temperature = it) }
                VideoTool.TINT -> slider(R.string.tint, draft.tint) { draft.copy(tint = it) }
                VideoTool.TEXT -> {
                    TextButton(onClick = { captionDialog = true }) { Text(strings.getString(if (draft.caption == null) R.string.add_text else R.string.edit_text)) }
                    draft.caption?.let { text ->
                        EditorSlider(strings.getString(R.string.text_horizontal_position), text.x * 100, 0f..100f, { draft = draft.copy(caption = text.copy(x = it / 100)) }, { commit(draft) })
                        EditorSlider(strings.getString(R.string.text_vertical_position), text.y * 100, 0f..100f, { draft = draft.copy(caption = text.copy(y = it / 100)) }, { commit(draft) })
                        EditorSlider(strings.getString(R.string.text_size), text.size * 100, 2.5f..20f, { draft = draft.copy(caption = text.copy(size = (it / 100).coerceIn(.025f, .2f))) }, { commit(draft) })
                        TextButton(onClick = { commit(draft.copy(caption = null)) }) { Text(strings.getString(R.string.remove_text)) }
                    }
                }
                else -> slider(R.string.brightness, draft.brightness) { draft.copy(brightness = it) }
            }
            }
            VideoToolPage.AUDIO -> when (tool) {
                VideoTool.FADE_IN -> SingleSlider(strings.getString(R.string.audio_fade_in), draft.fadeInMs / 1000f, 0f..10f, { draft = draft.copy(fadeInMs = (it * 1000).toLong()) }, { commit(draft) },
                    percent = false, onReset = { commit(draft.copy(fadeInMs = 0)) })
                VideoTool.FADE_OUT -> SingleSlider(strings.getString(R.string.audio_fade_out), draft.fadeOutMs / 1000f, 0f..10f, { draft = draft.copy(fadeOutMs = (it * 1000).toLong()) }, { commit(draft) },
                    percent = false, onReset = { commit(draft.copy(fadeOutMs = 0)) })
                else -> {
                    OutlinedButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }, enabled = !importing) { Text(strings.getString(R.string.add_music)) }
                    draft.music?.let { music ->
                        Text(music.name, style = MaterialTheme.typography.titleSmall)
                        EditorSlider(strings.getString(R.string.music_volume), music.volume, 0f..2f, { draft = draft.copy(music = music.copy(volume = it)) }, { commit(draft) })
                        TextButton(onClick = { commit(draft.copy(music = null)) }) { Text(strings.getString(R.string.remove_music)) }
                    }
                    Text(strings.getString(R.string.music_preview_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            VideoToolPage.ADVANCED -> VideoAdvancedControls(item, draft, { draft = it }, { commit(draft) }, ::commit, { error = it }, { previewPositionMs = it; previewSeek++; timelinePreview = true; played = play }, importing) { uri, read ->
                vm.importForVideo(session.token, listOf(uri)) { VideoImport(session.token, apply = read()) }
            }
            }
            } }
        } }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(strings.getString(R.string.edit_video),
            project?.name?.let { strings.getString(R.string.autosave_project, it) } ?: strings.getString(R.string.original_preserved), onBack,
            canUndo = history.past.isNotEmpty() && !state.exporting, canRedo = history.future.isNotEmpty() && !state.exporting,
            onUndo = { accept(history.undo()) }, onRedo = { accept(history.redo()) },
            projectLinked = project != null, projectEnabled = draft.isValid(item.durationMs) && !state.exporting && !state.savingProject,
            onProject = { projectDialog = true },
            saveEnabled = draft.isValid(item.durationMs) && !state.exporting && !importing, onSave = { confirm = true })
        EditorPanes(Modifier.weight(1f), previewContent, controlsContent,
            resizable = !state.exporting && (page == VideoToolPage.CLIPS || page == VideoToolPage.ADVANCED || tool == VideoTool.PRECISE || tool == VideoTool.TEXT))
    }
    if(preciseTrim) active?.let {clip->VideoTrimDialog(clip,{preciseTrim=false}) {start,end->updateClip(clip.copy(startMs=start,endMs=end));commit(draft);preciseTrim=false}}
    clipReplacement?.let { saved ->
        val replacement = remember(saved) { de.luma.gallery.data.RecipeJson.readVideo(saved).extraClips.single() }
        AlertDialog(onDismissRequest = { clipReplacement = null; replacingClip = null },
            title = { Text(strings.getString(R.string.replace_clip)) },
            text = { Text(strings.getString(R.string.replace_clip_review, replacement.source.name,
                durationLabel(replacement.startMs), durationLabel(replacement.endMs))) },
            confirmButton = { TextButton(onClick = {
                if (draft.extraClips.find { it.id == replacement.id }?.let(::clipText) == replacingClip)
                    commit(draft.copy(extraClips = draft.extraClips.map { if (it.id == replacement.id) replacement else it }))
                else error = strings.getString(R.string.source_review_changed)
                clipReplacement = null; replacingClip = null
            }) { Text(strings.getString(R.string.apply)) } },
            dismissButton = { TextButton(onClick = { clipReplacement = null; replacingClip = null }) { Text(strings.getString(R.string.cancel)) } })
    }
    if (confirm) ConfirmSheet(strings.getString(R.string.save), { confirm = false }, strings.getString(R.string.save_copy), { confirm = false; vm.exportVideo(item, draft) }, destructive = false,
        enabled = draft.isValid(item.durationMs) && !state.exporting && !importing,
        secondary = { modifier -> OverwriteButton(item, draft.isValid(item.durationMs) && !state.exporting && !importing && sourceMime == "video/mp4", modifier) { confirm = false; vm.overwriteVideo(item, draft) } }) {
        // Auflösung und Datenrate gehören zum Speichern, nicht zu den Bearbeitungswerkzeugen
        SaveDetails(strings.getString(R.string.save_details_video), "${draft.outputHeight}p · ${draft.bitrate / 1_000_000} Mbps") {
            Text(strings.getString(R.string.video_resolution), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(720, 1080, 1440, 2160).forEach { height -> FilterChip(draft.outputHeight == height, { commit(draft.copy(outputHeight = height)) }, { Text("${height}p") }) } }
            Text(strings.getString(R.string.video_bitrate), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(3, 6, 12, 24).forEach { mbps -> FilterChip(draft.bitrate == mbps * 1_000_000, { commit(draft.copy(bitrate = mbps * 1_000_000)) }, { Text("$mbps Mbps") }) } }
        }
        Text(strings.getString(R.string.export_video_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (projectDialog) SaveProjectDialog(project?.name ?: item.name.substringBeforeLast('.'), session.projectId != null,
        onDismiss = { projectDialog = false }, onSave = { name, copy -> vm.saveProject(name, copy, video = draft); projectDialog = false })
    if (captionDialog) PhotoTextDialog(draft.caption?.text.orEmpty(), draft.caption != null, { captionDialog = false }) {
        commit(draft.copy(caption = draft.caption?.copy(text = it) ?: PhotoText("video-caption", it))); captionDialog = false
    }
}

internal val VideoEditorHistory = HistoryStore<VideoRecipe>()

internal enum class VideoToolPage(val labelRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    CLIPS(R.string.timeline, LumaIcons.Timeline), FRAME(R.string.area_crop, LumaIcons.Crop), COLOR(R.string.area_adjust, LumaIcons.Tune),
    FILTERS(R.string.filters, LumaIcons.AutoAwesome), AUDIO(R.string.audio, LumaIcons.Audio), ADVANCED(R.string.tool_more, LumaIcons.Layers)
}

internal enum class VideoTool { TRIM, SPEED, VOLUME, TRANSITION, ACTIONS, ASPECT, PRECISE, BRIGHTNESS, CONTRAST, SATURATION, WARMTH, TINT, TEXT, MUSIC, FADE_IN, FADE_OUT }

private val DEFAULT_VIDEO_TOOLS = mapOf(VideoToolPage.CLIPS to VideoTool.TRIM, VideoToolPage.FRAME to VideoTool.ASPECT, VideoToolPage.COLOR to VideoTool.BRIGHTNESS, VideoToolPage.AUDIO to VideoTool.MUSIC)

private val videoToolsSaver = androidx.compose.runtime.saveable.listSaver<Map<VideoToolPage, VideoTool>, String>(
    save = { chosen -> chosen.flatMap { listOf(it.key.name, it.value.name) } },
    restore = { names -> names.chunked(2).associate { (page, tool) -> VideoToolPage.valueOf(page) to VideoTool.valueOf(tool) } })

private fun clipText(clip: VideoClip) = de.luma.gallery.data.RecipeJson.video(VideoRecipe(0, 500, extraClips = listOf(clip)))
