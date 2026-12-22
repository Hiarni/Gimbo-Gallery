package de.luma.gallery.data

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.net.Uri


// Neu laden 600 ms nach der letzten Änderung, aber höchstens alle minGap: ein Stapel-Export oder Kopieren meldet sich je Datei,
// jedes Neuladen liest die ganze Bibliothek. Reißen die Meldungen nicht ab (Kamera-Serie, Sync), spätestens minGap nach der ersten
class LibraryObserver(context: Context, private val minGap: Long = 10_000, changed: () -> Unit) : AutoCloseable {
    private val resolver = context.applicationContext.contentResolver
    private val handler = Handler(Looper.getMainLooper())
    private var last = Long.MIN_VALUE / 2
    private var pendingSince = Long.MIN_VALUE
    private val update = Runnable { last = android.os.SystemClock.uptimeMillis(); pendingSince = Long.MIN_VALUE; changed() }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            val now = android.os.SystemClock.uptimeMillis()
            if (pendingSince == Long.MIN_VALUE) pendingSince = now
            handler.removeCallbacks(update)
            handler.postAtTime(update, maxOf(minOf(now + 600, pendingSince + minGap), last + minGap))
        }
    }
    init { resolver.registerContentObserver(Uri.parse("content://media"), true, observer) }
    override fun close() { handler.removeCallbacks(update); resolver.unregisterContentObserver(observer) }
}
