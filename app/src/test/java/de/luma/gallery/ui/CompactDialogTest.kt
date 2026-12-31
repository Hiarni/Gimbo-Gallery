package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import de.luma.gallery.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="en-w320dp-h480dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class CompactDialogTest {
    @get:Rule val compose=composeRule()

    @Test fun photoExportKeepsActionsInsideThePanelWithLargeTextAndScrollableSettings() {
        var saved:PhotoExportOptions?=null
        compose.setContent {CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.7f)) {
            MaterialTheme {PhotoExportDialog(PhotoExportOptions(),{}, {saved=it})}
        }}
        assertInSheet("Save copy","Cancel")
        compose.onNodeWithText("Save copy").performClick()
        compose.runOnIdle {assertEquals(PhotoExportOptions(),saved)}
        compose.onNodeWithText("Format, size and metadata").performScrollTo().performClick()
        compose.onNodeWithText("4096 px").performScrollTo().performClick()
        compose.onNodeWithText("8192 px").performClick()
        assertInSheet("Save copy","Cancel")
        compose.onNodeWithText("Save copy").performClick()
        compose.runOnIdle {assertEquals(8192,saved?.maxEdge)}
    }

    private fun assertInSheet(vararg buttons:String) {
        val sheet=compose.onNodeWithTag("confirm_sheet").fetchSemanticsNode().boundsInRoot
        buttons.forEach {name->
            val button=compose.onNodeWithText(name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(name,button.left>=sheet.left && button.right<=sheet.right && button.top>=sheet.top && button.bottom<=sheet.bottom)
        }
    }

    @Test fun fileInformationIsBoundedAndKeepsStorageDetailsBehindACategory() {
        val media=GalleryMedia("photo",Uri.EMPTY,"A very long filename with additional words.jpg","A long album name",1,size=12345)
        compose.setContent {CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.7f)) {
            // Feste Details statt Lesen im Hintergrund: auf dem Linux-Runner kam das Ergebnis teils nicht innerhalb von 30 s an
            MaterialTheme {MediaDetailsDialog(media,{}) {_,item,_->listOf(de.luma.gallery.R.string.info_filename to item.name,
                de.luma.gallery.R.string.album to item.album,de.luma.gallery.R.string.info_bytes to "12 kB (12345)",
                de.luma.gallery.R.string.info_lens to "Lens 50 mm",de.luma.gallery.R.string.info_uri to "content://media/external/images/media/1")}}
        }}
        compose.onNodeWithText(media.name).assertExists()
        assertContained()
        compose.onNodeWithTag("compact_dialog_content").performScrollToNode(hasText("Storage and file reference"))
        compose.onNodeWithText("Storage and file reference").performClick()
        compose.onNodeWithTag("compact_dialog_content").performScrollToNode(hasText("Storage URI"))
        compose.onNodeWithText("Storage URI").assertExists()
        assertContained()
    }

    @Test
    @Config(qualifiers="en-w640dp-h320dp")
    fun landscapeExportKeepsCopyAndReplacementActionsInsideThePanel() {
        val media=GalleryMedia("photo",Uri.parse("content://media/external/images/media/1"),"Photo.jpg","Camera",0)
        compose.setContent {CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.5f)) {
            MaterialTheme {PhotoExportDialog(PhotoExportOptions(),{}, {},overwriteItem=media,onOverwrite={_,_->})}
        }}
        assertInSheet("Save copy","Overwrite original","Cancel")
    }

    // Das Original gibt das Format vor: ein PNG lässt sich auch dann ersetzen, wenn für Kopien JPEG gewählt ist
    @Test fun replacingAPngWorksWhileCopiesAreJpeg() {
        val type=androidx.compose.runtime.mutableStateOf("image/png")
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",object:android.content.ContentProvider() {
            override fun onCreate()=true
            override fun getType(uri:Uri)=type.value
            override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):android.database.Cursor?=null
            override fun insert(uri:Uri,values:android.content.ContentValues?):Uri?=null
            override fun update(uri:Uri,values:android.content.ContentValues?,selection:String?,args:Array<out String>?)=0
            override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
        })
        val media=GalleryMedia("photo",Uri.parse("content://media/external/images/media/1"),"Photo.png","Camera",0)
        compose.setContent {MaterialTheme {androidx.compose.runtime.key(type.value) {PhotoExportDialog(PhotoExportOptions(),{}, {},overwriteItem=media,onOverwrite={_,_->})}}}
        compose.onNodeWithText("Overwrite original").assertIsEnabled()
        compose.runOnIdle {type.value="image/heic"}
        compose.onNodeWithText("Overwrite original").assertIsNotEnabled()
    }

    private fun assertContained() {
        val panel=compose.onNodeWithTag("compact_dialog").fetchSemanticsNode().boundsInRoot
        val content=compose.onNodeWithTag("compact_dialog_content").fetchSemanticsNode().boundsInRoot
        val actions=compose.onNodeWithTag("compact_dialog_actions").fetchSemanticsNode().boundsInRoot
        assertTrue(content.left>=panel.left && content.right<=panel.right)
        assertTrue(actions.left>=panel.left && actions.right<=panel.right)
        assertTrue(content.bottom<=actions.top+1)
        assertTrue(actions.bottom<=panel.bottom+1)
    }

    @Test
    @Config(qualifiers="en-w640dp-h320dp")
    fun replacementReviewCanBeCancelledWithLargeTextWithoutRequestingAWrite() {
        var writes=0
        val media=GalleryMedia("photo",Uri.parse("content://media/external/images/media/1"),"A very long source filename.jpg","Camera",0)
        compose.setContent {CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.7f)) {
            MaterialTheme {OverwriteButton(media,onOverwrite={writes++})}
        }}
        compose.onNodeWithText("Overwrite original").performClick()
        assertContained()
        compose.onNodeWithText("Cancel").assertIsDisplayed().performClick()
        compose.onNodeWithTag("compact_dialog").assertDoesNotExist()
        compose.runOnIdle {assertEquals(0,writes)}
    }

    // Qualität 60 gemerkt, danach PNG gewählt: davon ist nichts zu sehen, also darf es dem Original nicht schaden
    @Test fun aHiddenJpegQualityNeverLowersTheOriginal() {
        assertEquals(PhotoExportOptions(PhotoFormat.JPEG,quality=95),PhotoExportOptions(PhotoFormat.PNG,quality=60).forOriginal(PhotoFormat.JPEG))
        assertEquals(60,PhotoExportOptions(PhotoFormat.JPEG,quality=60).forOriginal(PhotoFormat.JPEG).quality)
        assertEquals(100,PhotoExportOptions(PhotoFormat.PNG,quality=100).forOriginal(PhotoFormat.JPEG).quality)
    }

    @Test fun theDetailsRowSaysWhetherItIsOpen() {
        compose.setContent {MaterialTheme {PhotoExportDialog(PhotoExportOptions(),{}, {})}}
        fun state(value:String)=compose.onNode(hasText("Format, size and metadata") and hasStateDescription(value))
        state("Collapsed").performScrollTo().assertExists().performClick()
        state("Expanded").assertExists()
    }

    @Test fun untilTheSettingsAreReadTheStartFollowsTheRememberedMode() {
        val dark=AppSettings(theme=ThemeMode.DARK)
        assertEquals(ThemeMode.SYSTEM,startSettings(AppSettings(),false,31).theme);assertEquals(dark,startSettings(dark,true,31))
    }
}
