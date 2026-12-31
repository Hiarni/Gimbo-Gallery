package de.luma.gallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import de.luma.gallery.GalleryState
import de.luma.gallery.model.*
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
class SettingsSearchUiTest {
    @get:Rule val compose = composeRule()

    @Test fun categoriesStartClosedAndSearchOpensOnlyMatches() {
        var settings by mutableStateOf(AppSettings())
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = settings), {}, { settings = it }, {}, {}) } }
        compose.onNodeWithText("Design & Farben").assertExists()
        compose.onNodeWithText("Schriftgröße").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("schriftgrosse")
        compose.onNodeWithText("Schriftgröße").assertExists()
        compose.onNodeWithText("Fotoübersicht").assertDoesNotExist()
        compose.onNodeWithText("Groß").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(TextSize.LARGE, settings.textSize) }
        // Treffer in einer Option zeigt nur diese Option, nicht den ganzen Bereich
        compose.onNode(hasSetTextAction()).performTextReplacement("untere leiste")
        compose.onNodeWithText("Tiefschwarz").assertDoesNotExist()
        compose.onNode(isToggleable() and hasText("Beschriftung der unteren Leiste")).assertIsOn().performClick()
        compose.runOnIdle { assertFalse(settings.navLabels) }
        compose.onNode(hasSetTextAction()).performTextReplacement("xyzq")
        compose.onNodeWithText("Keine Einstellung passt zu „xyzq“.").assertExists()
        compose.onNodeWithContentDescription("Suche leeren").performClick()
        compose.onNodeWithText("Fotoübersicht").assertExists()
        compose.onNodeWithText("Schriftgröße").assertDoesNotExist()
    }

    // Wie im Gimbo Kalender: eine Gruppe auf, die vorige zu
    @Test fun onlyOneGroupIsOpenAndTheTappedOneStaysVisible() {
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = AppSettings(), settingsReady = true), {}, {}, {}, {}) } }
        val list = compose.onNodeWithContentDescription("Einstellungen")
        compose.onNodeWithText("AUSSEHEN").assertExists()
        list.performScrollToNode(hasText("Alben")); compose.onNodeWithText("Alben").performClick()
        list.performScrollToNode(hasText("Schnellzugriff anzeigen"))
        list.performScrollToNode(hasText("Editor")); compose.onNodeWithText("Editor").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Schnellzugriff anzeigen").assertDoesNotExist()
        compose.onNodeWithText("Editor").assertIsDisplayed()
        compose.onNodeWithText("Reihenfolge der Fotowerkzeuge").assertExists()
        compose.onNodeWithText("Editor").performClick()
        compose.onNodeWithText("Reihenfolge der Fotowerkzeuge").assertDoesNotExist()
    }

    @Test fun theLastGroupScrollsItsContentIntoView() {
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = AppSettings(), settingsReady = true), {}, {}, {}, {}) } }
        compose.onNodeWithContentDescription("Einstellungen").performScrollToNode(hasText("Datenschutz & Berechtigungen"))
        compose.onNodeWithText("Datenschutz & Berechtigungen").performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithText("Datenschutz & Berechtigungen").assertIsDisplayed()
        compose.onNodeWithText("Berechtigungen").assertIsDisplayed()
    }

    // Die lange Auswahl nahm sich die ganze Zeile, der Titel brach mitten im Wort um
    @Test fun aLongGestureChoiceLeavesRoomForItsTitle() {
        compose.setContent { MaterialTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(252.dp)) {
            GestureChoice("Nach links wischen", LumaIcons.ArrowBack, listOf("Archivieren / zurückholen"), "Archivieren / zurückholen", true, { it }) {} } } }
        val title = compose.onNodeWithText("Nach links wischen").assertWidthIsAtLeast(120.dp).getUnclippedBoundsInRoot()
        assertTrue("${title.bottom - title.top}", title.bottom - title.top < 40.dp)
        compose.onNodeWithText("Archivieren / zurückholen").assertIsDisplayed()
    }

    // Normale Handybreite: der Knopf bleibt wie bei den Nachbarn neben dem Titel
    @Test fun aGestureChoiceStaysBesideItsTitleOnANormalPhone() {
        compose.setContent { MaterialTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(343.dp)) {
            GestureChoice("Nach links wischen", LumaIcons.ArrowBack, listOf("Löschen vormerken"), "Löschen vormerken", true, { it }) {} } } }
        val title = compose.onNodeWithText("Nach links wischen").getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText("Löschen vormerken").getUnclippedBoundsInRoot()
        assertTrue("$title $button", button.left >= title.right && button.top < title.bottom)
    }

    @Test fun trashAsksForItsGroupAndLandsOnIt() {
        compose.runOnIdle { settingsRequest.value = "trash" }
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = AppSettings(), settingsReady = true), {}, {}, {}, {}) } }
        compose.onNodeWithText("Papierkorb öffnen").assertIsDisplayed()
        compose.runOnIdle { assertNull(settingsRequest.value) }
    }

    @Test fun aRequestedGroupIsShownEvenWhileSearching() {
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = AppSettings(), settingsReady = true), {}, {}, {}, {}) } }
        compose.onNode(hasSetTextAction()).performTextInput("papierkorb")
        compose.waitForIdle()
        compose.runOnIdle { settingsRequest.value = "update" }
        compose.waitForIdle()
        compose.onNodeWithText("Update & Info").assertIsDisplayed()
        compose.onNodeWithText("Papierkorb").assertDoesNotExist()
    }

    @Test fun choosingAnOptionTicksOnce() {
        var ticks = 0; var settings by mutableStateOf(AppSettings(theme = ThemeMode.DARK))
        val haptics = object : androidx.compose.ui.hapticfeedback.HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) { ticks++ }
        }
        compose.setContent { CompositionLocalProvider(androidx.compose.ui.platform.LocalHapticFeedback provides haptics) { MaterialTheme {
            SettingsScreen(GalleryState(settings = settings, settingsReady = true), {}, { settings = it }, {}, {}) } } }
        compose.onNodeWithText("Design & Farben").performClick()
        compose.onNodeWithText("Hell").performClick(); compose.onNodeWithText("Hell").performClick()
        compose.runOnIdle { assertEquals(ThemeMode.LIGHT, settings.theme); assertEquals(1, ticks) }
    }

    @Test fun reviewSoundAndAlbumSortAreAdjustable() {
        var settings by mutableStateOf(AppSettings())
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = settings), {}, { settings = it }, {}, {}) } }
        compose.onNode(hasSetTextAction()).performTextInput("Ton bei Videos")
        compose.onNode(isToggleable() and hasText("Ton bei Videos")).assertIsOn().performClick()
        compose.runOnIdle { assertFalse(settings.reviewSound) }
        compose.onNode(hasSetTextAction()).performTextReplacement("Alben sortieren")
        compose.onNodeWithText("Name").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(AlbumSort.NAME, settings.albumSort) }
    }

    @Test fun problemShowsRedHintAndNoticeOpensItsSection() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("luma-cloud", android.content.Context.MODE_PRIVATE).edit().putString("tree", "content://drive/tree/x").commit()
        de.luma.gallery.Notices.cloud(context, true, "x")
        try {
            compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = AppSettings()), {}, {}, {}, {}) } }
            // Problemgruppe steht oben und nennt das Problem
            compose.onNodeWithText("Letzte Sicherung fehlgeschlagen").assertExists()
            compose.runOnIdle { settingsRequest.value = "export" }
            compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Cloud-Sicherung fehlgeschlagen"))
            compose.onNode(isToggleable() and hasText("Cloud-Sicherung fehlgeschlagen")).assertIsOn().performClick()
            compose.runOnIdle { assertTrue(de.luma.gallery.Notices.problems.isEmpty()) }
        } finally { de.luma.gallery.Notices.cloud(context, false) }
    }
}
