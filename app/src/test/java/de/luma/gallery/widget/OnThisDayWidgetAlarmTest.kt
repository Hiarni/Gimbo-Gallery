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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnThisDayWidgetAlarmTest {
    // Robolectric stellt Widget-Aktualisierungen allen Empfängern der Aktion zu; nur den eigenen Alarm prüfen
    // Robolectric 4.14 hat für operation noch keinen Getter, nur das veraltete Feld
    @Suppress("DEPRECATION")
    private fun midnightAlarm(context: Context) = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .single { shadowOf(it.operation).savedIntent.component?.className == OnThisDayWidget::class.java.name }

    @Test fun updateSchedulesNextRefreshShortlyAfterMidnight() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.sendBroadcast(Intent(context, OnThisDayWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(7)))
        shadowOf(Looper.getMainLooper()).idle()
        val alarm = midnightAlarm(context)
        val at = Calendar.getInstance().apply { timeInMillis = alarm.triggerAtMs }
        val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        assertEquals(AlarmManager.RTC, alarm.getType())
        assertEquals(tomorrow.get(Calendar.DAY_OF_YEAR), at.get(Calendar.DAY_OF_YEAR))
        assertEquals(0, at.get(Calendar.HOUR_OF_DAY))
    }

    // Ein Alarm für alle: auch wenn Android nur das neue Widget meldet, frischt Mitternacht beide auf
    @Test fun midnightRefreshCoversAllWidgetsNotOnlyTheUpdatedOne() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val widgets = shadowOf(AppWidgetManager.getInstance(context))
        widgets.bindAppWidgetId(7, ComponentName(context, OnThisDayWidget::class.java))
        widgets.bindAppWidgetId(8, ComponentName(context, OnThisDayWidget::class.java))
        context.sendBroadcast(Intent(context, OnThisDayWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(8)))
        shadowOf(Looper.getMainLooper()).idle()
        val alarm = midnightAlarm(context)
        @Suppress("DEPRECATION") val ids = shadowOf(alarm.operation).savedIntent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)!!
        assertArrayEquals(intArrayOf(7, 8), ids.sortedArray())
    }
}
