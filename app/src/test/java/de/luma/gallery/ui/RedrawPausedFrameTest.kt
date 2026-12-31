package de.luma.gallery.ui

import android.os.Looper
import android.view.SurfaceView
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Angehaltenes Video: nach einer neuen Flächengröße wird das Bild einmal neu gezeichnet, laufende und noch ladende Videos bleiben in Ruhe. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RedrawPausedFrameTest {
    private var playing = false
    private var state = Player.STATE_READY
    private val calls = mutableListOf<String>()
    private val player = java.lang.reflect.Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
        when (method.name) {
            "getPlayWhenReady" -> playing
            "getPlaybackState" -> state
            "getCurrentPosition" -> 1234L
            "clearVideoSurfaceView", "setVideoSurfaceView" -> { calls += method.name; null }
            "seekTo" -> { calls += "seekTo ${args[0]}"; null }
            else -> error(method.name)
        }
    } as Player

    // Erst die Fläche neu verbinden, dann zeichnen
    private val redrawn = listOf("clearVideoSurfaceView", "setVideoSurfaceView", "seekTo 1234")

    private fun resize(vararg heights: Int, destroy: Boolean = false): List<String> {
        calls.clear()
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val view = SurfaceView(activity); activity.setContentView(view)
        val redraw = RedrawPausedFrame(view) { player }
        heights.forEach { redraw.surfaceChanged(view.holder, 0, 100, it) }
        if (destroy) redraw.surfaceDestroyed(view.holder)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        return calls.toList()
    }

    @Test fun manySizesWhileDraggingRedrawThePausedFrameOnceAtItsPosition() = assertEquals(redrawn, resize(100, 90, 80, 70))
    @Test fun aFinishedVideoIsRedrawnToo() {
        state = Player.STATE_ENDED; assertEquals(redrawn, resize(80))
        // So bleibt der Player nach dem Abspielen bis zum Ende wirklich stehen
        playing = true; assertEquals(redrawn, resize(80))
    }
    @Test fun playingAndLoadingVideosAreLeftAlone() {
        playing = true; assertEquals(emptyList<String>(), resize(80))
        playing = false; state = Player.STATE_BUFFERING; assertEquals(emptyList<String>(), resize(80))
    }
    @Test fun nothingHappensAfterTheSurfaceIsGone() = assertEquals(emptyList<String>(), resize(80, destroy = true))
}
