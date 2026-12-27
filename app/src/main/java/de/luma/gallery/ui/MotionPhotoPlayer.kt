package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.ui.PlayerView
import de.luma.gallery.R
import de.luma.gallery.data.MotionPhoto
import de.luma.gallery.data.RangeDataSource

/** Spielt das in ein Foto eingebettete Video stumm in Schleife über dem Foto ab, solange [playing] gilt. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun MotionPhotoPlayer(uri: Uri, video: MotionPhoto.Video, playing: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Erst beim ersten Abspielen angelegt und bis zum Wechsel des Fotos behalten, damit erneutes Halten sofort startet
    val player = remember(uri, video) {
        ExoPlayer.Builder(context).setLooper(android.os.Looper.getMainLooper()).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            // Tonspur gar nicht erst dekodieren; ohne Audio-Attribute fordert der Spieler auch keinen Audiofokus an
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
            val source = RangeDataSource.Factory(DefaultDataSource.Factory(context), video)
            setMediaSource(ProgressiveMediaSource.Factory(source, ExtractorsFactory { arrayOf(Mp4Extractor()) }).createMediaSource(MediaItem.fromUri(uri)))
            prepare()
        }
    }
    var frame by remember(player) { mutableStateOf(false) }
    val live by rememberUpdatedState(playing)
    // Im Hintergrund pausieren wie die anderen Vorschauen, sonst liefe die Schleife unsichtbar weiter
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(player, owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) player.pause()
            else if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && live) player.play()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { frame = true }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    LaunchedEffect(player, playing) {
        if (playing) { player.seekTo(0); player.play() } else { player.pause(); frame = false }
    }
    // Unsichtbar bis zum ersten Bild, sonst blitzte beim Start eine leere Fläche über dem Foto auf
    AndroidView(factory = { android.widget.FrameLayout(it).apply { addView(android.view.LayoutInflater.from(it).inflate(R.layout.review_video_player, this, false)) } },
        update = { val view = it.getChildAt(0) as PlayerView; view.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT); view.player = player },
        onRelease = { (it.getChildAt(0) as PlayerView).player = null },
        modifier = modifier.fillMaxSize().clearAndSetSemantics {}.graphicsLayer { alpha = if (playing && frame) 1f else 0f })
}
