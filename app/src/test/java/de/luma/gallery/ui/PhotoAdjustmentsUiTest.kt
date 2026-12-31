package de.luma.gallery.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class PhotoAdjustmentsUiTest {
    @get:Rule val compose = composeRule()
    private val initial = PhotoRecipe(exposure = .2f, temperature = .4f, cropBounds = CropBounds(.1f, .2f, .7f, .8f),
        highlights = -.3f, shadows = .5f, sharpness = .4f, curves = PhotoCurves(red = ToneCurve(midtones = .7f)))

    @Test fun aLightToolCommitsAndResetsOnlyItself() {
        val state = mutableStateOf(initial); val tool = mutableStateOf(AdjustTool.SHADOWS)
        var finishes = 0
        var committed: PhotoRecipe? = null
        compose.setContent { MaterialTheme { Column(Modifier.verticalScroll(rememberScrollState())) {
            PhotoAdjustmentControls(tool.value, state.value, { state.value = it },
                { finishes++; committed = state.value }, { state.value = it; committed = it })
        } } }
        compose.onNodeWithContentDescription("Schatten").performSemanticsAction(SemanticsActions.SetProgress) { it(.8f) }
        compose.runOnIdle { assertEquals(.8f, committed!!.shadows, 0f); assertEquals(1, finishes); tool.value = AdjustTool.HIGHLIGHTS }
        compose.onNodeWithContentDescription("Schatten").assertDoesNotExist()
        compose.onNodeWithContentDescription("Lichter").performSemanticsAction(SemanticsActions.SetProgress) { it(-.7f) }
        compose.runOnIdle { assertEquals(-.7f, committed!!.highlights, 0f); assertEquals(2, finishes) }
        compose.onNodeWithContentDescription("Lichter zurücksetzen").performClick()
        compose.runOnIdle { assertEquals(initial.copy(highlights = 0f, shadows = .8f), committed) }
        compose.onNodeWithContentDescription("Lichter zurücksetzen").assertDoesNotExist()
    }

    @Test fun sharpnessCanBeSetAndResetWithoutLosingCropOrToneAdjustments() {
        val state = mutableStateOf(initial)
        var committed: PhotoRecipe? = null
        compose.setContent { MaterialTheme { Column {
            PhotoAdjustmentControls(AdjustTool.SHARPNESS, state.value, { state.value = it },
                { committed = state.value }, { state.value = it; committed = it })
        } } }
        compose.onNodeWithContentDescription("Schärfe").performSemanticsAction(SemanticsActions.SetProgress) { it(.75f) }
        compose.runOnIdle { assertEquals(initial.copy(sharpness = .75f), committed) }
        compose.onNodeWithContentDescription("Schärfe zurücksetzen").performClick()
        compose.runOnIdle { assertEquals(initial.copy(sharpness = 0f), committed) }
    }

    // Jeder Regler ändert genau seinen Wert, und jedes Werkzeug meldet sich nur bei einer Änderung als geändert
    @Test fun everyToolChangesExactlyItsOwnValue() {
        val plain = PhotoRecipe()
        AdjustTool.entries.forEach { assertFalse(it.name, it.changed(plain)) }
        AdjustTool.entries.filter { it.limits != null }.forEach { tool ->
            val moved = tool.set(plain, tool.limits!!.endInclusive)
            assertEquals(tool.limits!!.endInclusive, tool.get(moved), 0f)
            assertEquals(listOf(tool), AdjustTool.entries.filter { it.changed(moved) })
            assertEquals(plain, tool.set(moved, tool.get(plain)))
        }
        assertEquals(listOf(AdjustTool.CURVES), AdjustTool.entries.filter { it.changed(PhotoRecipe(curves = initial.curves)) })
        assertEquals(listOf(AdjustTool.MASKS), AdjustTool.entries.filter { it.changed(PhotoRecipe(masks = listOf(PhotoMask("m")))) })
    }

    @Test fun theSliderSnapsToZeroAndTheExactValueIsEnteredInTheShownUnit() {
        val state = mutableStateOf(PhotoRecipe(contrast = 1.3f))
        compose.setContent { MaterialTheme { Column { PhotoAdjustmentControls(AdjustTool.CONTRAST, state.value, { state.value = it }, {}, { state.value = it }) } } }
        compose.onNodeWithText("+30").assertExists()
        compose.onNodeWithContentDescription("Kontrast").performSemanticsAction(SemanticsActions.SetProgress) { it(1.01f) }
        compose.runOnIdle { assertEquals(1f, state.value.contrast, 0f) }
        compose.onNodeWithText("0").performClick()
        compose.onNode(hasSetTextAction()).performTextReplacement("90")
        compose.onNodeWithText("Übernehmen").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("-1")
        compose.onNodeWithText("Übernehmen").performClick()
        compose.runOnIdle { assertEquals(.99f, state.value.contrast, .0001f) }
        compose.onNodeWithText("-1").assertExists()
    }
}
