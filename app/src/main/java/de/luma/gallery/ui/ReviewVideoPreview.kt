package de.luma.gallery.ui

import android.content.Context
import android.os.Looper
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import de.luma.gallery.R
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@androidx.annotation.OptIn(UnstableApi::class)
internal val LocalReviewVideoPlayerFactory = staticCompositionLocalOf<(Context) -> Player> {
    { context -> ExoPlayer.Builder(context).setLooper(Looper.getMainLooper())
        .setAudioAttributes(AudioAttributes.DEFAULT, false).setHandleAudioBecomingNoisy(true).build() }
}

@Composable
internal fun ReviewVideoPreview(item: GalleryMedia, autoPlay: Boolean, enabled: Boolean, muted: Boolean, onSeekTouch: (Boolean) -> Unit = {}) {
    VideoPreview(item.uri, {}) { onFailure ->
        ReviewVideoSession(item, autoPlay, enabled, muted, onSeekTouch, onFailure)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ReviewVideoSession(item: GalleryMedia, autoPlay: Boolean, enabled: Boolean, muted: Boolean, onSeekTouch: (Boolean) -> Unit,
    onFailure: (Exception) -> Unit) {
    val strings = appStrings()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val factory = LocalReviewVideoPlayerFactory.current
    val currentFailure by rememberUpdatedState(onFailure)
    val created = remember(item.uri, factory) { videoPreviewResult { factory(context) } }
    val player = created.getOrNull()
    if (player == null) {
        LaunchedEffect(created) { currentFailure(created.exceptionOrNull() as Exception) }
        return
    }
    var requestedPlaying by remember { mutableStateOf(autoPlay) }
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var position by remember { mutableLongStateOf(0) }
    var duration by remember { mutableLongStateOf(item.durationMs.coerceAtLeast(0)) }
    var buffering by remember { mutableStateOf(false) }
    val active = enabled && foreground
    DisposableEffect(player) { onDispose { videoPreviewOperation { player.release() } } }
    DisposableEffect(player, owner) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { currentFailure(error) }
            override fun onPlaybackStateChanged(playbackState: Int) { buffering = playbackState == Player.STATE_BUFFERING }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady && reason in listOf(Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)) requestedPlaying = false
            }
        }
        val lifecycle = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> foreground = true
                Lifecycle.Event.ON_PAUSE -> {
                    foreground = false
                    requestedPlaying = false
                    videoPreviewOperation(currentFailure) { player.pause() }
                }
                else -> Unit
            }
        }
        player.addListener(listener)
        owner.lifecycle.addObserver(lifecycle)
        onDispose {
            owner.lifecycle.removeObserver(lifecycle)
            videoPreviewOperation { player.removeListener(listener) }
        }
    }
    LaunchedEffect(player) {
        videoPreviewOperation(currentFailure) {
            player.repeatMode = Player.REPEAT_MODE_ONE
            player.setAudioAttributes(AudioAttributes.DEFAULT, !muted)
            player.volume = if (muted) 0f else 1f
            player.setMediaItem(MediaItem.fromUri(item.uri))
            player.prepare()
        }
    }
    LaunchedEffect(player, active, requestedPlaying) {
        videoPreviewOperation(currentFailure) { player.playWhenReady = active && requestedPlaying }
    }
    LaunchedEffect(player, muted) {
        videoPreviewOperation(currentFailure) {
            player.setAudioAttributes(AudioAttributes.DEFAULT, !muted)
            player.volume = if (muted) 0f else 1f
        }
    }
    // Beim Ziehen springt ExoPlayer nur zu schnell darstellbaren Bildern und hält die Wiedergabe an, bis der Finger loslässt
    var scrubbing by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) { if (!enabled) scrubbing = false }
    LaunchedEffect(player, scrubbing) { videoPreviewOperation(currentFailure) { (player as? ExoPlayer)?.setScrubbingModeEnabled(scrubbing) } }
    // Knapp vor dem Ende bleiben: die Vorschau läuft in Schleife und spränge sonst an den Anfang
    fun seek(to: Long) {
        position = to.coerceIn(0, (duration - 500).coerceAtLeast(0))
        videoPreviewOperation(currentFailure) { player.seekTo(position) }
    }
    // Fortschritt nur abfragen, solange das Video wirklich läuft
    LaunchedEffect(player, active, requestedPlaying, scrubbing) {
        if (active && requestedPlaying && !scrubbing) while (isActive) {
            if (!videoPreviewOperation(currentFailure) {
                position = player.currentPosition.coerceAtLeast(0)
                player.duration.takeIf { it > 0 }?.let { duration = it }
            }) break
            delay(250)
        }
    }
    Box(Modifier.fillMaxSize().testTag("review_video")) {
        VideoPreviewSurface(player, showControls = false, textureSurface = true, onFailure = currentFailure)
        if (buffering && requestedPlaying && active) CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color.White)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(140.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .7f)))))
        Surface(Modifier.align(Alignment.BottomCenter).padding(12.dp).widthIn(max = 420.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp), color = Color.Black.copy(alpha = .68f), contentColor = Color.White) {
            Column(Modifier.padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { seek(position - 10_000) }, enabled = enabled && duration > 0) { Icon(LumaIcons.Back10, strings.getString(R.string.video_back_10)) }
                    IconButton(onClick = { requestedPlaying = !requestedPlaying }, enabled = enabled,
                        modifier = Modifier.testTag("review_video_toggle")) {
                        Icon(if (requestedPlaying) LumaIcons.Stop else LumaIcons.PlayArrow,
                            strings.getString(if (requestedPlaying) R.string.video_pause else R.string.video_play), Modifier.size(30.dp))
                    }
                    IconButton(onClick = { seek(position + 10_000) }, enabled = enabled && duration > 0) { Icon(LumaIcons.Forward10, strings.getString(R.string.video_forward_10)) }
                }
                val seekTouch by rememberUpdatedState(onSeekTouch)
                DisposableEffect(Unit) { onDispose { seekTouch(false) } }
                // Schräg gezogen nähme sonst die Karte darunter die Bewegung zuerst an: sie pausiert, solange hier ein Finger liegt
                Row(Modifier.pointerInput(Unit) { awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial); seekTouch(true)
                    try { do { val event = awaitPointerEvent(PointerEventPass.Final) } while (event.changes.any { it.pressed }) } finally { seekTouch(false) }
                } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(durationLabel(position), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    Slider(if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f, { scrubbing = true; seek((it * duration).toLong()) },
                        Modifier.weight(1f).height(40.dp).testTag("review_video_seek").semantics { contentDescription = strings.getString(R.string.video_position) },
                        enabled = enabled && duration > 0, onValueChangeFinished = { scrubbing = false },
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .3f),
                            disabledThumbColor = Color.White.copy(alpha = .4f), disabledActiveTrackColor = Color.White.copy(alpha = .4f), disabledInactiveTrackColor = Color.White.copy(alpha = .2f)))
                    Text(durationLabel(duration), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}
