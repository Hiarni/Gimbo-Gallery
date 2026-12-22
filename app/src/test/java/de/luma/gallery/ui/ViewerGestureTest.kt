package de.luma.gallery.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import de.luma.gallery.GalleryState
import de.luma.gallery.model.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="en-w360dp-h740dp")
class ViewerGestureTest {
    @get:Rule val compose=createAndroidComposeRule<ComponentActivity>()
    private val media=GalleryMedia("photo",Uri.parse("content://media/external/images/media/1"),"Sommerabend.jpg","Kamera",0)
    private var closed=0;private var trashed=0

    private fun show(settings:AppSettings,media:GalleryMedia=this.media) = compose.setContent {LumaTheme(settings) {
        MediaViewer(media,GalleryState(settings=settings),{closed++},{},{},{},{trashed++},{},false,false)
    }}
    // In kleinen Schritten wischen, damit die Geste wie mit dem Finger über die Berührungsschwelle läuft
    private fun swipe(vararg moves:Float) = compose.onRoot().performTouchInput {
        down(center)
        moves.forEach {dy-> repeat(10) {moveBy(Offset(0f,dy/10))}}
        up()
    }

    @Test fun aSwipeDraggedBackDoesNothingAndACompleteSwipeTriggersItsAction() {
        show(AppSettings(swipeUp=ViewerGesture.TRASH,swipeDown=ViewerGesture.NONE))
        swipe(-300f,300f)
        compose.runOnIdle {assertEquals(0,trashed);assertEquals(0,closed)}
        // Hoch und dann über den Start hinaus nach unten (dort ist nichts eingestellt): ebenfalls nichts
        swipe(-300f,500f)
        compose.runOnIdle {assertEquals(0,trashed);assertEquals(0,closed)}
        swipe(-300f)
        compose.runOnIdle {assertEquals(1,trashed);assertEquals(0,closed)}
    }

    @Test fun filesOpenedFromOtherAppsCannotBeDeletedByGestureOrButton() {
        // Per „Öffnen mit“ geöffnet: Android lässt die App diese Datei nicht in den Papierkorb legen
        show(AppSettings(swipeUp=ViewerGesture.TRASH,swipeDown=ViewerGesture.NONE),media.copy(uri=Uri.parse("content://com.android.externalstorage.documents/document/primary%3AFoto.jpg")))
        swipe(-300f)
        compose.runOnIdle {assertEquals(0,trashed)}
        compose.onNodeWithText("Delete").assertIsNotEnabled()
    }

    // Berührt, bevor die Bibliothek geladen war: danach wirkt „Favorit“ trotzdem
    @Test fun aGestureWorksAfterTheLibraryArrivesLate() {
        val settings=AppSettings(swipeUp=ViewerGesture.FAVORITE,swipeDown=ViewerGesture.NONE);var favorites=0
        val state=androidx.compose.runtime.mutableStateOf(GalleryState(settings=settings))
        compose.setContent {LumaTheme(settings) {MediaViewer(media,state.value,{},{},{favorites++},{},{},{},false,false,inLibrary=state.value.media.isNotEmpty())}}
        swipe(-300f);compose.runOnIdle {assertEquals(0,favorites);state.value=state.value.copy(media=listOf(media))}
        swipe(-300f);compose.runOnIdle {assertEquals(1,favorites)}
    }

    @Test fun pullingDownAndBackKeepsTheViewerOpen() {
        show(AppSettings())
        swipe(300f,-300f)
        compose.runOnIdle {assertEquals(0,closed)}
        swipe(300f)
        compose.runOnIdle {assertEquals(1,closed)}
    }
}
