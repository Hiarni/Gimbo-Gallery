package de.luma.gallery.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Reiter verlassen und wieder öffnen: gleiche Bibliothek, keine neue Rechnung; neue Bibliothek, neu gerechnet
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class MemoTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun aRevisitWithTheSameLibraryReusesTheResult() {
        var runs = 0
        var shown by mutableStateOf(true)
        var library by mutableStateOf(listOf(1, 2, 3))
        compose.setContent { if (shown) rememberMemo("test", library) { runs++; library.sum() } }
        compose.runOnIdle { shown = false }
        compose.runOnIdle { shown = true }
        compose.runOnIdle { assertEquals(1, runs) }
        compose.runOnIdle { library = listOf(4) }
        compose.runOnIdle { assertEquals(2, runs) }
    }
}
