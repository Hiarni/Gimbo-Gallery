package de.luma.gallery.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.sqrt

object PhotoPerspective {
    private const val FOLD_LIMIT = .95
    fun matrix(width: Int, height: Int, horizontal: Float, vertical: Float): Matrix {
        val (x, y) = limited(horizontal, vertical)
        val w = width.toFloat(); val h = height.toFloat()
        val top = maxOf(y, 0f) * w; val bottom = maxOf(-y, 0f) * w
        val left = maxOf(x, 0f) * h; val right = maxOf(-x, 0f) * h
        return Matrix().apply {
            check(setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0,
                floatArrayOf(top, left, w - top, right, w - bottom, h - right, bottom, h - left), 0, 4))
        }
    }

    // Beide Regler zusammen falten das Viereck ab a/(1-a)+b/(1-b) >= 1: dann beide gleich stark verkleinern, bis die Summe .95 ist
    internal fun limited(horizontal: Float, vertical: Float): Pair<Float, Float> {
        val a = abs(horizontal.toDouble()); val b = abs(vertical.toDouble())
        if (a / (1 - a) + b / (1 - b) <= FOLD_LIMIT) return horizontal to vertical
        // Kleinere Nullstelle von (2+c)ab·s² - (1+c)(a+b)·s + c = 0 mit c = Grenze
        val c = FOLD_LIMIT
        val s = ((1 + c) * (a + b) - sqrt((1 + c) * (1 + c) * (a + b) * (a + b) - 4 * c * (2 + c) * a * b)) / (2 * (2 + c) * a * b)
        return (horizontal * s).toFloat() to (vertical * s).toFloat()
    }
}
