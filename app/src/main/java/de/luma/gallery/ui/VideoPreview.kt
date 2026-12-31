package de.luma.gallery.ui

import android.net.Uri
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import de.luma.gallery.R
import kotlinx.coroutines.CancellationException

internal inline fun <T> videoPreviewResult(block: () -> T): Result<T> = try { Result.success(block()) }
catch (error: Exception) { if (error is CancellationException) throw error; Result.failure(error) }

internal inline fun videoPreviewOperation(onFailure: (Exception) -> Unit = {}, block: () -> Unit): Boolean {
    val result = videoPreviewResult(block)
    result.exceptionOrNull()?.let {
        Log.e("GimboVideoPreview", "Video preview operation failed", it)
        onFailure(it as Exception)
    }
    return result.isSuccess
}

@Composable
internal fun VideoPreview(uri: Uri, onError: (String) -> Unit, sources: Any? = null, content: @Composable ((Exception) -> Unit) -> Unit) {
    val strings = appStrings()
    val currentError by rememberUpdatedState(onError)
    var attempt by remember(uri) { mutableIntStateOf(0) }
    // Andere Clips: der unlesbare kann weg sein, also von selbst neu versuchen
    var failure by remember(uri, attempt, sources) { mutableStateOf<Exception?>(null) }
    LaunchedEffect(failure) {
        failure?.let {
            Log.e("GimboVideoPreview", "Video preview unavailable", it)
            currentError(strings.getString(R.string.video_play_failed))
        }
    }
    if (failure == null) key(uri, attempt) { content { failure = it } }
    else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(strings.getString(R.string.video_play_failed), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { attempt++ }) { Text(strings.getString(R.string.retry_preview)) }
        }
    }
}

/**
 * Mit Effekten bleibt ein angehaltenes Bild nach einer neuen Flächengröße abgeschnitten oder schwarz: der Player zeichnet noch in den Puffer der alten Größe.
 * Ein Sprung allein genügt nicht; erst eine neu verbundene Fläche bringt einen Puffer in der richtigen Größe, der Sprung an dieselbe Stelle füllt ihn.
 */
internal class RedrawPausedFrame(private val view: SurfaceView, private val player: () -> Player?) : SurfaceHolder.Callback {
    private val redraw = Runnable {
        videoPreviewOperation {
            player()?.let {
                // Nach dem Ende bleibt playWhenReady an: dort läuft trotzdem nichts mehr
                if (it.playbackState == Player.STATE_ENDED || it.playbackState == Player.STATE_READY && !it.playWhenReady) {
                    it.clearVideoSurfaceView(view); it.setVideoSurfaceView(view); it.seekTo(it.currentPosition)
                }
            }
        }
    }
    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    // Beim Ziehen am Griff erst nach der letzten Größe
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { view.removeCallbacks(redraw); view.postDelayed(redraw, 120) }
    override fun surfaceDestroyed(holder: SurfaceHolder) { view.removeCallbacks(redraw) }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoPreviewSurface(player: Player, configured: Boolean = true, showControls: Boolean = true,
    onSurfaceTap: (() -> Unit)? = null, controlInsetPx: Int = 0, textureSurface: Boolean = false, redrawWhenResized: Boolean = false, onFailure: (Exception) -> Unit) {
    val tap by rememberUpdatedState(onSurfaceTap)
    val failure by rememberUpdatedState(onFailure)
    AndroidView(factory = { context ->
        FrameLayout(context).apply {
            videoPreviewOperation(failure) {
                val surface = if (textureSurface) android.view.LayoutInflater.from(context)
                    .inflate(R.layout.review_video_player, this, false) as PlayerView else object : PlayerView(context) {
                    override fun performClick(): Boolean {
                        val handled = super.performClick()
                        val action = tap
                        if (action != null) { action(); return true }
                        return handled
                    }
                }
                surface.setKeepContentOnPlayerReset(true)
                // Im Editor schwarz neben dem Bild wie in der Vorschau der ganzen Zeitleiste, auch im hellen Design
                if (redrawWhenResized) surface.setBackgroundColor(android.graphics.Color.BLACK)
                if (redrawWhenResized) (surface.videoSurfaceView as? SurfaceView)?.let { it.holder.addCallback(RedrawPausedFrame(it) { surface.player }) }
                addView(surface, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }
    }, update = { container ->
        val view = container.getChildAt(0) as? PlayerView
        if (view != null) videoPreviewOperation(failure) {
            val revealControls = configured && showControls && !view.useController
            view.useController = configured && showControls
            view.controllerAutoShow = configured && showControls
            view.player = if (configured) player else null
            val overlay = view.findViewById<android.view.View>(androidx.media3.ui.R.id.exo_controller)
            val margins = overlay?.layoutParams as? ViewGroup.MarginLayoutParams
            if (margins != null && margins.bottomMargin != controlInsetPx) {
                margins.bottomMargin = controlInsetPx
                overlay.layoutParams = margins
            }
            if (!showControls || !configured) view.hideController()
            else if (revealControls) view.showController()
        }
    }, modifier = Modifier.fillMaxSize(), onRelease = { container ->
        videoPreviewOperation { (container.getChildAt(0) as? PlayerView)?.player = null }
    })
}
