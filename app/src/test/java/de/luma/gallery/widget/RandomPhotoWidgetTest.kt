package de.luma.gallery.widget

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RandomPhotoWidgetTest {
    private val hour = 3_600_000L

    // Ungenau und ohne Weckrecht, ein Alarm für alle Widgets
    @Test fun updateSchedulesOneNonWakingRefreshForAllWidgetsAFewHoursAhead() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val widgets = shadowOf(AppWidgetManager.getInstance(context))
        widgets.bindAppWidgetId(7, ComponentName(context, RandomPhotoWidget::class.java))
        widgets.bindAppWidgetId(8, ComponentName(context, RandomPhotoWidget::class.java))
        val before = System.currentTimeMillis()
        context.sendBroadcast(Intent(context, RandomPhotoWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(8)))
        shadowOf(Looper.getMainLooper()).idle()
        @Suppress("DEPRECATION") val alarm = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .single { shadowOf(it.operation).savedIntent.component?.className == RandomPhotoWidget::class.java.name }
        assertEquals(AlarmManager.RTC, alarm.getType())
        assertTrue(alarm.triggerAtMs - before in (6 * hour - 60_000)..(6 * hour + 60_000))
        @Suppress("DEPRECATION") assertArrayEquals(intArrayOf(7, 8), shadowOf(alarm.operation).savedIntent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)!!.sortedArray())
    }

    @Test fun photoChangesAtMostEveryFewHours() {
        val now = 100 * hour
        assertTrue(isDue(0, now))
        assertFalse(isDue(now - 2 * hour, now))
        assertFalse(isDue(now - 4 * hour, now))
        assertTrue(isDue(now - 6 * hour, now))
        // Zurückgestellte Uhr: sonst bliebe das Foto bis zur alten Zeit stehen
        assertTrue(isDue(now + hour, now))
    }

    @Test fun nextChangeFollowsOldestPickInsteadOfLastAppStart() {
        val now = 100 * hour
        assertEquals(now + 6 * hour, nextChange(emptyList(), now))
        assertEquals(now + 6 * hour, nextChange(listOf(null), now))
        // Vor 3 h gewählt: Wechsel in 3 h, nicht erst 6 h nach dem jetzigen Aktualisieren
        assertEquals(now + 3 * hour, nextChange(listOf(now - 3 * hour, now - hour), now))
        // Fälliges Widget wird jetzt neu gewählt und ist dann eine Periode später dran
        assertEquals(now + 5 * hour, nextChange(listOf(now - 7 * hour, now - hour), now))
    }

    @Test fun randomPickAvoidsCurrentPhotoWhenPossible() {
        assertNull(pickRandom(0, Random(1)) { false })
        assertEquals(0, pickRandom(1, Random(1)) { true })
        repeat(200) { seed -> assertNotEquals(2, pickRandom(5, Random(seed)) { it == 2 }) }
        val seen = (0 until 200).map { pickRandom(5, Random(it)) { false } }.toSet()
        assertEquals(setOf(0, 1, 2, 3, 4), seen)
    }
}
