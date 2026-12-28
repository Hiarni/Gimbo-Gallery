package de.luma.gallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import de.luma.gallery.GalleryState
import de.luma.gallery.localization.AppLanguage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SettingsStorageUiTest {
    @get:Rule val compose = composeRule()
    @Test fun retentionSliderSavesOnceWhenReleased() {
        val saved = mutableListOf<de.luma.gallery.model.AppSettings>()
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settingsReady = true), {}, { saved += it }, {}, {}) } }
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Papierkorb"))
        compose.onNodeWithText("Papierkorb").performClick()
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasContentDescription("Tage (0 = sofort löschen)"))
        compose.onNode(hasContentDescription("Tage (0 = sofort löschen)") and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo))
            .performTouchInput { down(centerRight - androidx.compose.ui.geometry.Offset(20f, 0f)); repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(-width / 20f, 0f)) }; up() }
        compose.mainClock.advanceTimeBy(1000)
        // Ein Zug über den Regler speichert einmal beim Loslassen, nicht jeden Zwischenwert
        compose.runOnIdle { assertEquals(listOf(0), saved.map { it.trashDays }) }
    }

    @Test fun unreadableSettingsDisableAppearanceButPermitLanguageAndExplicitRetry() {
        var retries = 0; var selected: AppLanguage? = null
        compose.setContent { MaterialTheme {
            SettingsScreen(GalleryState(settingsReady = false, settingsError = "Ladefehler"), {}, {}, {}, {},
                onLanguage = { selected = it }, onRetrySettings = { retries++ })
        } }
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Ladefehler"))
        compose.onNodeWithText("Ladefehler").assertExists()
        compose.onNodeWithText("Hell").assertDoesNotExist()
        compose.onNodeWithText("Design & Farben").performClick()
        compose.onNodeWithText("Hell").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Größe & Sprache"))
        compose.onNodeWithText("Größe & Sprache").performClick()
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasContentDescription("Sprache auswählen"))
        compose.onNodeWithContentDescription("Sprache auswählen").performScrollTo().performClick()
        compose.onNodeWithText("English").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Einstellungen erneut laden"))
        compose.onNodeWithText("Einstellungen erneut laden").performClick()
        compose.runOnIdle { assertEquals(AppLanguage.ENGLISH, selected); assertEquals(1, retries) }
    }
}
