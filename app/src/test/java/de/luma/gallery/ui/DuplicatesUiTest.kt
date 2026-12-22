package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import de.luma.gallery.GalleryState
import de.luma.gallery.model.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="de-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class DuplicatesUiTest {
    @get:Rule val compose=createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val photos=(1..2).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0,size=100)}
    private fun report(kind:DuplicateKind)=DuplicateReport(listOf(DuplicateGroup("group",kind,photos.map {DuplicateFile(it,"hash",100)})),2,0)
    // Prozessende während der Frage nach Benachrichtigungen: die Antwort kommt vor der Bibliothek, eine leere Suche löschte das alte Ergebnis
    @Test @Config(sdk=[35]) fun anAnswerBeforeTheLibraryIsLoadedStartsNoEmptyScan() {
        var launched:Int?=null;var answer=false;var scans=0;var media by mutableStateOf(photos)
        val registry=object:androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:androidx.activity.result.contract.ActivityResultContract<I,O>,input:I,options:androidx.core.app.ActivityOptionsCompat?) {launched=requestCode}
        }
        val owner=object:androidx.activity.result.ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        val restore=androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent {
            remember {!answer || registry.dispatchResult(launched!!,android.app.Activity.RESULT_OK,android.content.Intent())}
            CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) {
                LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=media),emptySet(),{},{},{_,_->scans++},{},{},{_,_->},{})}}
        }
        compose.onNodeWithText("Prüfung starten").performScrollTo().performClick()
        compose.runOnIdle {assertNotNull(launched);assertEquals(0,scans);media=emptyList();answer=true}
        restore.emulateSavedInstanceStateRestore();compose.runOnIdle {assertEquals(0,scans)}
        // Nur gedreht: die Bibliothek ist da, die Suche startet
        compose.runOnIdle {media=photos;answer=false;launched=null}
        compose.onNodeWithText("Prüfung starten").performScrollTo().performClick()
        compose.runOnIdle {answer=true};restore.emulateSavedInstanceStateRestore();compose.runOnIdle {assertEquals(1,scans)}
    }
    @Test fun selectingCopiesKeepsOneUncheckedAndHandsTheSelectionToTheRemovalReview() {
        var selected by mutableStateOf(emptySet<String>())
        var removal:Set<String>?=null
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.EXACT)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{removal=it})}}
        assertTrue(selected.isEmpty());assertNull(removal)
        compose.onNodeWithContentDescription("2.jpg zum Entfernen markieren").performScrollTo().performClick()
        assertEquals(setOf("2"),selected)
        compose.onNodeWithContentDescription("1.jpg zum Entfernen markieren").performScrollTo().assertIsNotEnabled().assertIsOff()
        compose.onNodeWithText("Diese Datei bleibt erhalten").assertExists();assertNull(removal)
        compose.onNodeWithText("Entfernen prüfen").performClick()
        assertEquals(setOf("2"),removal)
    }
    @Test fun changingScanSettingsKeepsFinishedResultsAndExplainsHowToApplyThem() {
        var resets=0
        val task=de.luma.gallery.data.AnalysisTask("t",de.luma.gallery.data.AnalysisKind.DUPLICATES,true,false,de.luma.gallery.data.AnalysisStatus.COMPLETE)
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.EXACT),duplicateTask=task),setOf("2"),{},{},{_,_->},{},{resets++},{_,_->},{})}}
        compose.onNodeWithText("2 Dateien geprüft · 1 Gruppe · 0 nicht vollständig lesbar").assertExists()
        compose.onNodeWithText("Geänderte Einstellungen",substring=true).assertDoesNotExist()
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        compose.onNodeWithText("Geänderte Einstellungen",substring=true).assertExists()
        compose.onNodeWithText("2 Dateien geprüft · 1 Gruppe · 0 nicht vollständig lesbar").assertExists()
        assertEquals(0,resets)
    }
    // Markierte ähnliche Fotos, Filter auf „Identische Dateien“: Entfernen darf nicht die unsichtbaren treffen
    @Test fun removalOnlyTakesWhatTheFilterShows() {
        var selected by mutableStateOf(setOf("2"))
        var removal:Set<String>?=null
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.SIMILAR)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{removal=it})}}
        compose.onNodeWithText("Entfernen prüfen").assertExists()
        compose.onNodeWithText("Identische Dateien").performClick()
        compose.onNodeWithText("Entfernen prüfen").assertDoesNotExist()
        assertNull(removal);assertEquals(setOf("2"),selected)
    }
    // Zurück bei ausgeblendeter Auswahl: Markierungen bleiben für „Alle“ erhalten
    @Test fun backKeepsMarksTheFilterHides() {
        var selected by mutableStateOf(setOf("2"))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.SIMILAR)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Identische Dateien").performClick()
        compose.waitForIdle()
        compose.runOnUiThread {compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertEquals(setOf("2"),selected)}
    }
    @Test fun backClearsTheSelectionBeforeLeaving() {
        var selected by mutableStateOf(setOf("2"))
        var left=0
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.EXACT)),selected,{selected=it},{left++},{_,_->},{},{},{_,_->},{})}}
        compose.runOnUiThread {compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertTrue(selected.isEmpty());assertEquals(0,left);assertFalse(compose.activity.isFinishing)}
    }
    // Nach einem Prozessende lädt das Ergebnis erst nach: die Markierungen bleiben, zum Entfernen steht so lange nichts bereit
    @Test fun marksSurviveUntilTheReportIsLoadedAgain() {
        var selected by mutableStateOf(setOf("2","gone"));var state by mutableStateOf(GalleryState(media=photos))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertEquals(setOf("2","gone"),selected)}
        compose.onNodeWithText("Entfernen prüfen").assertDoesNotExist()
        compose.runOnIdle {state=state.copy(duplicateReport=report(DuplicateKind.EXACT))}
        compose.runOnIdle {assertEquals(setOf("2"),selected)}
        compose.onNodeWithText("Entfernen prüfen").assertExists()
    }
    // Die Auswahlknöpfe wirken nur auf das, was der Filter zeigt, und lassen Markierungen der anderen Art stehen
    @Test fun selectionButtonsFollowTheFilterAndKeepOtherMarks() {
        val more=(3..4).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0,size=100)}
        val mixed=DuplicateReport(report(DuplicateKind.EXACT).groups+DuplicateGroup("similar",DuplicateKind.SIMILAR,more.map {DuplicateFile(it,"h${it.id}",100)}),4,0)
        var selected by mutableStateOf(setOf("3"))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos+more,duplicateReport=mixed),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").performScrollTo().performClick()
        compose.runOnIdle {assertEquals(setOf("3","2"),selected)}
        fun filter(name:String)=compose.onNode(hasText(name) and hasClickAction()).performScrollTo().performClick()
        filter("Identische Dateien")
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").assertExists();compose.onNodeWithText("Bestes Foto behalten").assertDoesNotExist()
        filter("Ähnliche Fotos")
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").assertDoesNotExist();compose.onNodeWithText("Bestes Foto behalten").assertExists()
    }
    // Obergrenze schon mit der anderen Art ausgeschöpft: der Knopf wirkt trotzdem
    @Test fun aSelectionButtonStillWorksWhenTheLimitIsReached() {
        val more=(10..210).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0,size=100)}
        val mixed=DuplicateReport(report(DuplicateKind.EXACT).groups+DuplicateGroup("similar",DuplicateKind.SIMILAR,more.map {DuplicateFile(it,"h${it.id}",100)}),203,0)
        var selected by mutableStateOf(more.drop(1).map {it.id}.toSet())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos+more,duplicateReport=mixed),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").performScrollTo().performClick()
        compose.runOnIdle {assertTrue("2" in selected);assertEquals(MEDIA_ACTION_LIMIT,selected.size)}
    }
    @Test fun similarPhotosHaveNoAutomaticExtraCopySelection() {
        var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.SIMILAR)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").assertDoesNotExist()
        compose.onNodeWithText("Bestes Foto behalten").assertExists()
        assertTrue(selected.isEmpty())
    }
    @Test fun keepingTheSharpestMarksOnlyMeasuredBlurrierSimilarPhotos() {
        val three=(1..3).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0,size=100)}
        val similar=DuplicateReport(listOf(DuplicateGroup("s",DuplicateKind.SIMILAR,three.map {DuplicateFile(it,"h$it",100)}),
            DuplicateGroup("e",DuplicateKind.EXACT,(4..5).map {DuplicateFile(GalleryMedia("$it",Uri.parse("content://x/$it"),"$it.jpg","Camera",0),"same",100)})),5,0)
        assertEquals(setOf("1","3"),similar.sharpestExtras(mapOf("1" to 10.0,"2" to 90.0,"3" to 50.0,"4" to 1.0)))
        // Ohne Messwert wird nichts markiert, und die Gruppe behält immer ein Foto
        assertEquals(setOf("1"),similar.sharpestExtras(mapOf("1" to 10.0,"2" to 90.0)))
        assertTrue(similar.sharpestExtras(mapOf("1" to 10.0)).isEmpty())
    }
}
