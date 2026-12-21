package de.luma.gallery.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/** Untere Leisten melden, wie weit sie vom Fensterrand hochreichen; Meldungen erscheinen darüber. */
internal class SnackbarClearance {
    private val reserved = mutableStateMapOf<Any, Int>()
    val lift: Int get() = reserved.values.maxOrNull() ?: 0
    fun set(key: Any, px: Int) { if (reserved[key] != px) reserved[key] = px }
    fun remove(key: Any) { reserved.remove(key) }
}

internal val LocalSnackbarClearance = staticCompositionLocalOf<SnackbarClearance?> { null }

@Composable
internal fun Modifier.snackbarClearance(): Modifier {
    val clearance = LocalSnackbarClearance.current ?: return this
    val key = remember { Any() }
    DisposableEffect(clearance) { onDispose { clearance.remove(key) } }
    return onGloballyPositioned {
        val root = it.findRootCoordinates().size.height
        clearance.set(key, (root - it.positionInRoot().y).toInt().coerceIn(0, root))
    }
}
