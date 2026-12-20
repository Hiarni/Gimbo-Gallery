package de.luma.gallery.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import de.luma.gallery.GalleryState
import de.luma.gallery.model.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="de")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryInteractionTest {
    @get:Rule val compose=createComposeRule()
    private lateinit var file:File
    @Before fun source() {
        file=File.createTempFile("gallery-interaction-", ".png",RuntimeEnvironment.getApplication().cacheDir)
        val bitmap=Bitmap.createBitmap(100,80,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.CYAN)}
        file.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
    }
    @After fun cleanup() {file.delete()}
    private fun media(i:Int)=GalleryMedia("photo-$i",Uri.fromFile(file),"Photo-$i.png","Camera",1000)
    @Test fun swipingViewerNavigatesAndDoubleTapDoesNotNavigate() {
        var index by mutableIntStateOf(1)
        compose.setContent {MaterialTheme {MediaViewer(media(index),GalleryState(),{}, {}, {}, {index+=it}, {}, {},true,true)}}
        compose.onNodeWithContentDescription("Photo-1.png").performTouchInput {swipeLeft()}
        compose.runOnIdle {assertEquals(2,index)}
        compose.onNodeWithContentDescription("Photo-2.png").performTouchInput {doubleClick()}
        compose.onNodeWithContentDescription("Photo-2.png").performTouchInput {swipeLeft()}
        compose.runOnIdle {assertEquals(2,index)}
    }
    @Test fun slideshowAdvancesHidesChromeAndStopsOnTouch() {
        var index by mutableIntStateOf(1)
        compose.setContent {MaterialTheme {MediaViewer(media(index),GalleryState(),{}, {}, {}, {index+=it}, {}, {},true,true)}}
        compose.onNodeWithContentDescription("Diashow").performClick()
        compose.onNodeWithContentDescription("Diashow").assertDoesNotExist()
        compose.mainClock.autoAdvance=false
        compose.mainClock.advanceTimeBy(4100)
        compose.runOnIdle {assertEquals(2,index)}
        compose.mainClock.advanceTimeBy(4100)
        compose.runOnIdle {assertEquals(3,index)}
        compose.onNodeWithContentDescription("Photo-3.png").performTouchInput {click()}
        compose.mainClock.advanceTimeBy(9000)
        compose.runOnIdle {assertEquals(3,index)}
    }
    private fun scrubberGrid(always:Boolean):androidx.compose.foundation.lazy.grid.LazyGridState {
        lateinit var state:androidx.compose.foundation.lazy.grid.LazyGridState
        val media=(1..300).map(::media)
        compose.setContent {MaterialTheme {state=androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            MediaGrid(media,3,emptySet(),emptySet(),onOpen={},onSelect={},onColumns={},onSelection={},gridState=state,scrubberAlways=always)}}
        return state
    }
    private fun dragHandleDown()=compose.onNodeWithContentDescription("Zu Datum springen").performTouchInput {
        down(center);repeat(25) {moveBy(Offset(0f,40f));advanceEventTime(30)};up()
    }
    @Test fun dateHandleStaysGrabbableAfterScrollingAndCanBeShownPermanently() {
        // Ohne Option ist der Griff ohne Scrollen unsichtbar und fängt keine Gesten ab
        var state=scrubberGrid(always=false)
        dragHandleDown()
        compose.runOnIdle {assertEquals(0,state.firstVisibleItemIndex)}
        // Nach dem Scrollen bleibt er 3 s greifbar: 2,5 s später springt er noch durch die Bibliothek
        compose.mainClock.autoAdvance=false
        compose.onNodeWithContentDescription("Medienraster").performTouchInput {
            down(center);repeat(10) {moveBy(Offset(0f,-30f));advanceEventTime(200)};advanceEventTime(500);up()
        }
        compose.mainClock.advanceTimeBy(2500)
        dragHandleDown()
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {assertTrue(state.firstVisibleItemIndex.toString(),state.firstVisibleItemIndex>200)}
        compose.mainClock.autoAdvance=true
    }
    @Test fun permanentDateHandleWorksWithoutScrollingFirst() {
        val state=scrubberGrid(always=true)
        dragHandleDown()
        compose.runOnIdle {assertTrue(state.firstVisibleItemIndex.toString(),state.firstVisibleItemIndex>200)}
    }
    @Test fun pinchingGridChangesColumnCountAndLongPressStartsSelection() {
        var columns by mutableIntStateOf(3);var selection by mutableStateOf(emptySet<String>())
        val media=(1..9).map(::media)
        compose.setContent {MaterialTheme {MediaGrid(media,columns,emptySet(),selection,onOpen={},onSelect={selection=selection+it.id},
            onColumns={columns=it},onSelection={selection=it})}}
        compose.onNodeWithContentDescription("Photo-1.png").performTouchInput {longClick()}
        compose.runOnIdle {assertEquals(setOf("photo-1"),selection)}
        compose.onRoot().performTouchInput {
            down(0,center+Offset(-30f,0f));down(1,center+Offset(30f,0f))
            for(i in 1..5) {updatePointerTo(0,center+Offset(-30f-i*12,0f));updatePointerTo(1,center+Offset(30f+i*12,0f));move();advanceEventTime(20)}
            up(0);up(1)
        }
        compose.runOnIdle {assertEquals(2,columns);assertEquals(setOf("photo-1"),selection)}
    }
    @Test fun pinchingPastMaximumColumnsOpensMonthsAndTappingAMonthJumpsToIt() {
        fun at(month:Int,day:Int)=java.util.Calendar.getInstance().apply {clear();set(2026,month-1,day,12,0)}.timeInMillis
        fun dated(id:String,time:Long)=GalleryMedia(id,Uri.fromFile(file),"$id.png","Camera",time)
        // März: 20 Tage mit je 2 Fotos (20 Überschriften + 40 Kacheln), danach beginnt der Februar bei Position 60
        val media=(0 until 40).map {dated("m$it",at(3,28-it/2))}+(0 until 40).map {dated("f$it",at(2,28-it/2))}+(0 until 200).map {dated("j$it",at(1,28-it/8))}
        lateinit var state:androidx.compose.foundation.lazy.grid.LazyGridState
        compose.setContent {MaterialTheme {state=androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            MediaGrid(media,8,emptySet(),emptySet(),onOpen={},onSelect={},onColumns={},onSelection={},gridState=state)}}
        fun pinch(inward:Boolean)=compose.onRoot().performTouchInput {
            val (from,step)=if(inward) 120f to -20f else 30f to 20f
            down(0,center+Offset(-from,0f));down(1,center+Offset(from,0f))
            for(i in 1..5) {updatePointerTo(0,center+Offset(-from-i*step,0f));updatePointerTo(1,center+Offset(from+i*step,0f));move();advanceEventTime(20)}
            up(0);up(1)
        }
        pinch(inward=true)
        compose.onNodeWithTag("month_overview").assertExists()
        compose.onNodeWithTag("month:2026-01").assertExists()
        compose.onNodeWithTag("month:2026-02").performClick()
        compose.onNodeWithTag("month_overview").assertDoesNotExist()
        compose.runOnIdle {assertEquals(60,state.firstVisibleItemIndex)}
        compose.onNodeWithTag("day_selection:2026-02-28").assertIsDisplayed()
        // Auseinanderziehen in der Übersicht führt ebenfalls zurück ins Raster
        pinch(inward=true)
        compose.onNodeWithTag("month_overview").assertExists()
        pinch(inward=false)
        compose.onNodeWithTag("month_overview").assertDoesNotExist()
        compose.onNodeWithContentDescription("Medienraster").assertExists()
    }
    @Test fun draggingAfterLongPressSelectsARange() {
        var selection by mutableStateOf(emptySet<String>())
        val media=(1..12).map(::media)
        compose.setContent {MaterialTheme {MediaGrid(media,3,emptySet(),selection,onOpen={},onSelect={selection=selection+it.id},
            onColumns={},onSelection={selection=it})}}
        val grid=compose.onNodeWithContentDescription("Medienraster").fetchSemanticsNode().boundsInRoot
        val start=compose.onNodeWithContentDescription("Photo-1.png").fetchSemanticsNode().boundsInRoot.center-grid.topLeft
        val end=compose.onNodeWithContentDescription("Photo-3.png").fetchSemanticsNode().boundsInRoot.center-grid.topLeft
        compose.onNodeWithContentDescription("Medienraster").performTouchInput {
            down(start);advanceEventTime(700);moveTo(end,200);up()
        }
        compose.runOnIdle {assertEquals(setOf("photo-1","photo-2","photo-3"),selection)}
        compose.onNodeWithContentDescription("Photo-2.png").assertIsSelected()
    }
    @Test fun zoomingOutPastFitReturnsToOverview() {
        var returned=0
        compose.setContent {MaterialTheme {MediaViewer(media(1),GalleryState(),{returned++},{},{},{},{},{},false,false)}}
        compose.onNodeWithContentDescription("Photo-1.png").performTouchInput {
            down(0,center+Offset(-100f,0f));down(1,center+Offset(100f,0f))
            for(i in 1..6) {updatePointerTo(0,center+Offset(-100f+i*10,0f));updatePointerTo(1,center+Offset(100f-i*10,0f));move();advanceEventTime(20)}
            up(0);up(1)
        }
        compose.runOnIdle {assertEquals(1,returned)}
    }
    @Test fun rangeSelectionReversesCleanlyAndFiltersPreserveGeometryAndMarkup() {
        val ids=listOf("a","b","c","d")
        assertEquals(setOf("z","a","b","c"),rangeSelection(setOf("z"),ids,"c","a",true))
        assertEquals(setOf("d"),rangeSelection(ids.toSet(),ids,"a","c",false))
        assertEquals(setOf("z"),rangeSelection(setOf("z"),ids,"missing","a",true))
        val recipe=PhotoRecipe(quarterTurns=1,flipHorizontal=true,cropBounds=CropBounds(.1f,.1f,.8f,.8f),
            texts=listOf(PhotoText("text","Test")),masks=listOf(PhotoMask("mask")))
        PHOTO_PRESETS.forEach {preset->
            assertEquals(recipe,recipe.withPreset(preset.recipe,0f))
            val applied=recipe.withPreset(preset.recipe,1f)
            assertEquals(recipe.cropBounds,applied.cropBounds);assertEquals(recipe.quarterTurns,applied.quarterTurns)
            assertEquals(recipe.texts,applied.texts);assertEquals(recipe.masks,applied.masks)
        }
        assertNotSame(LumaIcons.FavoriteBorder,LumaIcons.Favorite)
    }
}
