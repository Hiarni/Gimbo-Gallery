package de.luma.gallery.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Spielt Start, Scrollen im Raster, Vollansicht, Alben und Aussortieren durch, damit diese Wege vorkompiliert ausgeliefert werden. */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test fun generate() = rule.collect(packageName = "dev.hiarni.gimbo.gallery", includeInStartupProfile = true) {
        for (permission in listOf("READ_MEDIA_IMAGES", "READ_MEDIA_VIDEO", "ACCESS_MEDIA_LOCATION", "POST_NOTIFICATIONS"))
            device.executeShellCommand("pm grant $packageName android.permission.$permission")
        pressHome()
        startActivityAndWait()
        // Ersteinrichtung der Berechtigungen überspringen, falls sie erscheint
        device.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("Later|Später|Close|Schließen"))), 2_000)?.click()
        val media = By.desc(java.util.regex.Pattern.compile("Media grid|Medienraster"))
        device.wait(Until.findObject(media), 10_000) ?: return@collect
        // Vor jedem Wischen neu suchen: beim Nachladen der Bibliothek entsteht das Raster neu, ein gemerktes Element wäre veraltet
        for (direction in List(3) { Direction.DOWN } + List(3) { Direction.UP }) {
            try { device.findObject(media)?.run { setGestureMargin(device.displayWidth / 5); fling(direction) } } catch (_: StaleObjectException) { }
            device.waitForIdle()
        }
        try {
            device.findObject(media)?.children?.firstOrNull { it.contentDescription?.endsWith(".jpg") == true || it.contentDescription?.endsWith(".png") == true }?.let {
                it.click(); device.waitForIdle(); device.pressBack(); device.waitForIdle()
            }
        } catch (_: StaleObjectException) { }
        for (tab in listOf("Albums|Alben", "Sort out|Aussortieren", "Photos|Fotos")) {
            device.findObject(By.text(java.util.regex.Pattern.compile(tab)))?.click()
            device.waitForIdle()
        }
    }
}
