package de.luma.gallery

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

internal const val EXTRA_OPEN = "gimbo.open"
internal const val OPEN_REVIEW = "REVIEW"
internal const val OPEN_TRASH = "TRASH"

// Schnelleinstellung: öffnet die Galerie direkt auf dem Reiter „Aussortieren“
class ReviewTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            subtitle = getString(R.string.app_name)
            updateTile()
        }
    }

    // Lint kennt die Versionsweiche nicht: vor Android 14 gibt es die PendingIntent-Variante noch nicht
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val open = Runnable {
            // Ab Android 14 wirft die Intent-Variante
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, reviewIntent(this), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            else @Suppress("DEPRECATION") startActivityAndCollapse(reviewIntent(this))
        }
        if (isLocked) unlockAndRun(open) else open.run()
    }
}

// SINGLE_TOP mit CLEAR_TOP: eine laufende Galerie bekommt den Wunsch über onNewIntent statt nur nach vorn zu kommen
// Eigene Aktion: sonst wäre es für Android derselbe PendingIntent wie der des Widgets, das danach auch Aussortieren öffnen würde
internal fun reviewIntent(context: Context): Intent = Intent(context, MainActivity::class.java).setAction("de.luma.gallery.OPEN_REVIEW").putExtra(EXTRA_OPEN, OPEN_REVIEW)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
