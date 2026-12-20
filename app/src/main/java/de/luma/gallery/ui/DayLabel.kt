package de.luma.gallery.ui

import android.icu.text.DateTimePatternGenerator
import android.icu.text.RelativeDateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Tagesüberschrift: „Heute“, „Gestern“, Wochentag in der letzten Woche, im laufenden Jahr ohne Jahreszahl. */
internal fun dayLabel(timestamp: Long, locale: Locale, now: Long = System.currentTimeMillis(), zone: TimeZone = TimeZone.getDefault()): String {
    fun day(ms: Long) = Calendar.getInstance(zone).apply { timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    val then = day(timestamp); val today = day(now)
    val days = Math.round((today.timeInMillis - then.timeInMillis) / 86_400_000.0).toInt()
    // ICU-Formatierer: die Muster von getBestPattern nutzen z. B. „cccc“, das java.text nicht überall kennt
    fun pattern(skeleton: String) = android.icu.text.SimpleDateFormat(dayHeadingPattern(locale, skeleton), locale)
        .apply { timeZone = android.icu.util.TimeZone.getTimeZone(zone.id) }.format(Date(timestamp))
    val relative = RelativeDateTimeFormatter.getInstance(locale)
    return when {
        days == 0 -> relative.format(RelativeDateTimeFormatter.Direction.THIS, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
        days == 1 -> relative.format(RelativeDateTimeFormatter.Direction.LAST, RelativeDateTimeFormatter.AbsoluteUnit.DAY)
        days in 2..6 -> pattern("EEEE")
        then.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> pattern("EEEEdMMMM")
        else -> pattern(dayHeadingSkeleton)
    }.replaceFirstChar { it.titlecase(locale) }
}

internal const val dayHeadingSkeleton = "EEEEdMMMMyyyy"

internal fun dayHeadingPattern(locale: Locale, skeleton: String = dayHeadingSkeleton): String = DateTimePatternGenerator.getInstance(locale).getBestPattern(skeleton)

/** Blendet die Ränder einer waagrechten Liste aus, solange dort noch mehr kommt. */
internal fun androidx.compose.ui.Modifier.fadingEdges(start: Boolean, end: Boolean, width: androidx.compose.ui.unit.Dp = 28.dp) =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 2)
        if (start) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black), 0f, w),
            size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        if (end) drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color.Transparent), size.width - w, size.width),
            topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
