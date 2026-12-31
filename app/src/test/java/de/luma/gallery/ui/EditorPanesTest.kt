package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1000dp-h600dp")
class EditorPanesTest {
    @get:Rule val compose = composeRule()
    @Test fun wideWindowPlacesControlsBesideThePreview() {
        compose.setContent { EditorPanes(Modifier.requiredSize(900.dp, 400.dp), { Text("Preview", it) }, { Text("Controls", it) }) }
        val preview = compose.onNodeWithText("Preview").fetchSemanticsNode().boundsInRoot
        val controls = compose.onNodeWithText("Controls").fetchSemanticsNode().boundsInRoot
        assertEquals(preview.top, controls.top, 1f)
        assertTrue(controls.left >= preview.right - 1)
    }

    // Drehen wechselt die Anordnung: ein offener Dialog samt getipptem Text bleibt
    @Test fun rotatingKeepsAnOpenTextDialogInTheControls() {
        var size by mutableStateOf(androidx.compose.ui.unit.DpSize(360.dp, 580.dp))
        val restore = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent { EditorPanes(Modifier.requiredSize(size), { Text("Preview", it) }, { Column(it) { PhotoTextControls(emptyList(), null, {}, {}, {}, {}) } }) }
        compose.onNodeWithText("Add text").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Hallo")
        compose.runOnIdle { size = androidx.compose.ui.unit.DpSize(740.dp, 360.dp) }
        restore.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Hallo").assertExists()
    }

    @Test fun portraitPanelKeepsHandleAndControlsInsideOneInsetSurface() {
        compose.setContent {EditorPanes(Modifier.requiredSize(360.dp,540.dp).testTag("panes"),{Text("Preview",it)},{Text("Controls",it.height(2000.dp))})}
        val root=compose.onNodeWithTag("panes").fetchSemanticsNode().boundsInRoot
        val initial=compose.onNodeWithTag("editor_controls").fetchSemanticsNode().boundsInRoot
        val controls=compose.onNodeWithText("Controls").fetchSemanticsNode().boundsInRoot
        assertTrue(initial.left>root.left && initial.right<root.right && initial.bottom<root.bottom)
        assertTrue(controls.left>=initial.left && controls.right<=initial.right && controls.bottom<=initial.bottom)
        compose.onNodeWithContentDescription("Tool panel — drag to resize").performClick()
        val expanded=compose.onNodeWithTag("editor_controls").fetchSemanticsNode().boundsInRoot
        assertTrue(expanded.height>initial.height)
        assertTrue(expanded.top>root.top)
    }

    // Kurzer Inhalt: das Bedienfeld ist nur so hoch wie nötig, das Bild bekommt den Rest
    @Test fun aSingleSliderLeavesTheRestOfTheHeightToThePicture() {
        compose.setContent {EditorPanes(Modifier.requiredSize(360.dp,540.dp).testTag("panes"),{Text("Preview",it)},{Box(it.height(120.dp)) {Text("Controls")}},resizable=false)}
        val root=compose.onNodeWithTag("panes").fetchSemanticsNode().boundsInRoot
        val panel=compose.onNodeWithTag("editor_controls").fetchSemanticsNode().boundsInRoot
        val preview=compose.onNodeWithText("Preview").fetchSemanticsNode().boundsInRoot
        assertTrue(preview.height>root.height*.7f)
        assertTrue(preview.bottom<=panel.top && panel.bottom<root.bottom)
        compose.onNodeWithContentDescription("Tool panel — drag to resize").assertDoesNotExist()
    }

    // Sechs Bereiche des Videoeditors auf einem quer gehaltenen Handy: keiner abgeschnitten
    @Test fun sixAreasFitBesideTheControlsOnAPhoneHeldSideways() {
        val names=listOf("Clips","Crop","Adjust","Filters","Audio","More")
        compose.setContent {EditorPanes(Modifier.requiredSize(780.dp,340.dp),{Text("Preview",it)},{
            EditorAreas(it,names,"Clips","Tools",{LumaIcons.Cut},{name->name},{}) {inner->Text("Content",inner)}
        })}
        val panel=compose.onNodeWithTag("editor_controls").fetchSemanticsNode().boundsInRoot
        val density=compose.density.density
        names.forEach {
            val button=compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode()
            assertTrue(it,button.boundsInRoot.height>=button.size.height-1 && button.boundsInRoot.bottom<=panel.bottom && button.size.height>=43*density)
        }
    }
}
