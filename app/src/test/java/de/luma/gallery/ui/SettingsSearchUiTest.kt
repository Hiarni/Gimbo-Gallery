package de.luma.gallery.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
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
    @get:Rule val compose = createComposeRule()

    @Test fun categoriesStartClosedAndSearchOpensOnlyMatches() {
        var settings by mutableStateOf(AppSettings())
        compose.setContent { MaterialTheme { SettingsScreen(GalleryState(settings = settings), {}, { settings = it }, {}, {}) } }
        compose.onNodeWithText("Darstellung").assertExists()
        compose.onNodeWithText("Schriftgröße").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).performTextInput("schriftgrosse")
        compose.onNodeWithText("Schriftgröße").assertExists()
        compose.onNodeWithText("Galerie & Sortierung").assertDoesNotExist()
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
        compose.onNodeWithText("Galerie & Sortierung").assertExists()
        compose.onNodeWithText("Schriftgröße").assertDoesNotExist()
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
            compose.runOnIdle { settingsRequest.value = "update" }
            compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Cloud-Sicherung fehlgeschlagen"))
            compose.onNode(isToggleable() and hasText("Cloud-Sicherung fehlgeschlagen")).assertIsOn().performClick()
            compose.runOnIdle { assertTrue(de.luma.gallery.Notices.problems.isEmpty()) }
        } finally { de.luma.gallery.Notices.cloud(context, false) }
    }
}
