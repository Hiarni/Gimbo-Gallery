package de.luma.gallery.ui

import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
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
    @get:Rule val compose=activityRule()
    private val photos=(1..2).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0,size=100)}
    private fun mixed()=DuplicateReport(report(DuplicateKind.SIMILAR).groups+DuplicateGroup("e",DuplicateKind.EXACT,(8..9).map {DuplicateFile(GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0),"same",100)}),4,0,true)
    private fun report(kind:DuplicateKind)=DuplicateReport(listOf(DuplicateGroup("group",kind,photos.map {DuplicateFile(it,"hash",100)})),2,0,true)
    // Prozessende während der Frage nach Benachrichtigungen: die Antwort kommt vor der Bibliothek, eine leere Suche löschte das alte Ergebnis
    @Test @Config(sdk=[35]) fun anAnswerBeforeTheLibraryIsLoadedStartsNoEmptyScan() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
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
    // Ohne Standort-Zugriff sieht ein Foto mit Aufnahmeort aus wie eine Kopie ohne: erst fragen, eine Ablehnung verhindert die Suche nicht
    @Test @Config(sdk=[29]) fun theScanAsksForLocationAccessOnceAndRunsWithoutIt() {
        var asked:Any?=null;var code=0;var scans=0
        val registry=object:androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:androidx.activity.result.contract.ActivityResultContract<I,O>,input:I,options:androidx.core.app.ActivityOptionsCompat?) {asked=input;code=requestCode}
        }
        val owner=object:androidx.activity.result.ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        compose.setContent {CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) {
            LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos),emptySet(),{},{},{_,_->scans++},{},{},{_,_->},{})}}}
        compose.onNodeWithText("Prüfung starten").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(android.Manifest.permission.ACCESS_MEDIA_LOCATION,asked);assertEquals(0,scans)
            registry.dispatchResult(code,android.app.Activity.RESULT_CANCELED,null);assertEquals(1,scans)
        }
    }
    @Test fun withoutLocationAccessNothingIsMarkedByItself() {
        var selected by mutableStateOf(emptySet<String>());var state by mutableStateOf(library(report(DuplicateKind.EXACT).copy(original=false)))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertTrue(selected.isEmpty())}
        compose.onNodeWithText("Ohne Standort-Zugriff",substring=true).assertExists()
        // Auf Wunsch schon, und das gilt dann auch für das nächste Ergebnis
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").performScrollTo().performClick()
        compose.runOnIdle {assertEquals(setOf("2"),selected);selected=emptySet();state=library(mixed().copy(original=false))}
        compose.runOnIdle {assertEquals(1,selected.size)}
    }
    private fun library(report:DuplicateReport)=GalleryState(media=report.groups.flatMap {it.files}.map {it.media},duplicateReport=report)
    private fun copies(group:String,kind:DuplicateKind,count:Int)=DuplicateGroup(group,kind,(0 until count).map {DuplicateFile(GalleryMedia("$group-$it",Uri.parse("content://media/external/images/media/${group.hashCode()}$it"),"$group-$it.jpg","Camera",it.toLong()),if(kind==DuplicateKind.EXACT) group else "$group$it",100L-it)})
    private fun tile(name:String)=compose.onNode(hasContentDescription("$name zum Entfernen markieren",substring=true))
    // Überzählige identische Kopien sind sofort markiert, zwei Fingertipps genügen; eine Datei bleibt immer übrig
    @Test fun identicalCopiesAreMarkedAtOnceAndOneAlwaysStays() {
        var selected by mutableStateOf(emptySet<String>())
        var removal:Set<String>?=null
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.EXACT)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{removal=it})}}
        compose.runOnIdle {assertEquals(setOf("2"),selected);assertNull(removal)}
        tile("2.jpg").performScrollTo().assertIsOn();tile("1.jpg").assertIsOff()
        // Die bleibende Datei angetippt: tauschen statt beide zu markieren
        tile("1.jpg").performClick();compose.runOnIdle {assertEquals(setOf("1"),selected)}
        tile("1.jpg").performClick();compose.runOnIdle {assertTrue(selected.isEmpty())}
        compose.onNodeWithText("In den Papierkorb").assertDoesNotExist()
        tile("2.jpg").performClick()
        compose.onNodeWithText("In den Papierkorb").performClick()
        assertEquals(setOf("2"),removal)
    }
    // Was der Nutzer behalten will, markiert die nächste Runde nicht wieder; der Rest rückt nach
    @Test fun sparedCopiesStayUnmarkedWhenTheReportShrinks() {
        fun pair(a:Int)=DuplicateGroup("$a",DuplicateKind.EXACT,(a..a+1).map {DuplicateFile(GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",it.toLong()),"h$a",100)})
        var state by mutableStateOf(library(DuplicateReport(listOf(pair(1),pair(3)),4,0,true)))
        var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertEquals(setOf("2","4"),selected)}
        tile("4.jpg").performScrollTo().performClick();compose.runOnIdle {assertEquals(setOf("2"),selected)}
        compose.runOnIdle {state=library(DuplicateReport(listOf(pair(3),pair(5)),4,0,true))}
        compose.runOnIdle {assertEquals(setOf("6"),selected)}
    }
    @Test fun theScanOptionsOpenInViewEvenInALongList() {
        val groups=(1..20).map {g->DuplicateGroup("g$g",DuplicateKind.EXACT,(0..1).map {DuplicateFile(GalleryMedia("$g-$it",Uri.parse("content://media/$g$it"),"$g-$it.jpg","Camera",it.toLong()),"h$g",100)})}
        var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(DuplicateReport(groups,40,0,true)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithTag("duplicates_list").performScrollToIndex(12)
        compose.onNodeWithContentDescription("Suchoptionen").performClick()
        compose.onNodeWithText("Prüfung starten").assertIsDisplayed()
    }
    @Test fun marksNeverExceedTheLimitAndNeverTakeAWholeGroup() {
        val groups=(0 until 150).map {g->DuplicateGroup("g$g",DuplicateKind.EXACT,(0..2).map {DuplicateFile(GalleryMedia("$g-$it",Uri.parse("content://media/$g$it"),"$it.jpg","Camera",it.toLong()),"h$g",100)})}
        val report=DuplicateReport(groups,450,0,true)
        val marks=report.withExtras(setOf("0-0","0-1","gone"),emptyList(),emptySet())
        assertEquals(MEDIA_ACTION_LIMIT,marks.size);assertEquals(MEDIA_ACTION_LIMIT,report.safeSelection(marks).size)
        assertFalse("0-2" in marks)
    }
    // Die bleibende Datei in der Großansicht gelöscht: von den vorgemerkten muss wieder eine frei werden
    @Test fun aGroupThatLostItsKeptFileKeepsTheNextOne() {
        for(kind in DuplicateKind.entries) {
            val report=DuplicateReport(listOf(copies("a",kind,3)),3,0,true);val rest=report.living(report.groups.single().files.drop(1).map {it.media})
            assertEquals(setOf("a-2"),rest.withExtras(setOf("a-1","a-2"),emptyList(),emptySet()));assertEquals(1,rest.safeSelection(setOf("a-2")).size)
        }
    }
    @Test fun aCopyMadeFavouriteStaysAndTheOtherIsMarkedUnlessItWasKeptOnPurpose() {
        val report=DuplicateReport(listOf(copies("a",DuplicateKind.EXACT,2)),2,0,true)
        assertEquals(setOf("a-0"),report.withExtras(setOf("a-1"),emptyList(),setOf("a-1")))
        assertEquals(setOf("a-1"),report.withExtras(setOf("a-1"),listOf("a-0"),setOf("a-1")))
    }
    // Anderswo gelöscht: weder zeigen noch vormerken; mit „Rückgängig“ ist die Gruppe wieder da
    @Test fun filesMissingInTheLibraryDisappearAndComeBack() {
        val report=DuplicateReport(listOf(copies("a",DuplicateKind.EXACT,2),copies("b",DuplicateKind.EXACT,2)),4,0,true)
        val all=library(report);var state by mutableStateOf(all.copy(media=all.media.filter {it.id!="a-1"}));var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertEquals(setOf("b-1"),selected)};tile("a-0.jpg").assertDoesNotExist()
        compose.runOnIdle {state=all};compose.runOnIdle {assertEquals(setOf("a-1","b-1"),selected)}
        // Eine noch nicht geladene Mediathek sagt nichts aus
        compose.runOnIdle {state=all.copy(media=emptyList(),loading=true)};compose.runOnIdle {assertEquals(setOf("a-1","b-1"),selected)}
    }
    @Test fun aClearedSelectionStaysClearedEvenBeyondTheLimit() {
        val report=DuplicateReport((1..250).map {copies("g$it",DuplicateKind.EXACT,2)},500,0,true);var selected by mutableStateOf(emptySet<String>())
        val restore=androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(report),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertEquals(MEDIA_ACTION_LIMIT,selected.size)}
        compose.onNodeWithContentDescription("Auswahl aufheben").performClick();compose.runOnIdle {assertTrue(selected.isEmpty())}
        restore.emulateSavedInstanceStateRestore();compose.runOnIdle {assertTrue(selected.isEmpty())}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").performClick();compose.runOnIdle {assertEquals(MEDIA_ACTION_LIMIT,selected.size)}
    }
    // Alle Plätze mit vorgemerkten Kopien belegt: ein angetipptes ähnliches Foto verdrängt eine davon, statt nichts zu tun
    @Test fun aSimilarPhotoCanBeMarkedWhenAutomaticMarksFillTheLimit() {
        val report=DuplicateReport((1..MEDIA_ACTION_LIMIT).map {copies("g$it",DuplicateKind.EXACT,2)}+copies("s",DuplicateKind.SIMILAR,2),402,0,true);var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(report),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Ähnlich 1").performClick();tile("s-1.jpg").performScrollTo().performClick()
        compose.runOnIdle {assertTrue("s-1" in selected);assertEquals(MEDIA_ACTION_LIMIT,selected.size)}
    }
    // Das Ergebnis kommt aus der Datenbank vor der Mediathek: ohne Favoriten würde der Favorit selbst vorgemerkt
    @Test fun aFavouriteIsNeverMarkedBeforeTheLibraryIsKnown() {
        val report=DuplicateReport(listOf(copies("a",DuplicateKind.EXACT,2)),2,0,true);var selected by mutableStateOf(emptySet<String>())
        var state by mutableStateOf(GalleryState(duplicateReport=report,loading=true))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertTrue(selected.isEmpty());state=library(report).copy(favorites=setOf("a-1"))}
        compose.runOnIdle {assertEquals(setOf("a-0"),selected)}
    }
    private val best="In allen ähnlichen Gruppen das beste behalten"
    private val lookalikes get()=DuplicateReport(listOf(copies("s",DuplicateKind.SIMILAR,2),copies("t",DuplicateKind.SIMILAR,2)),4,0,true)
    // Misst erst, wenn „gate“ offen ist; das zweite Foto jeder Gruppe ist schärfer
    private inner class Measured {
        val gate=kotlinx.coroutines.CompletableDeferred<Unit>();var state by mutableStateOf(library(lookalikes));var selected by mutableStateOf(emptySet<String>())
        init {
            compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{},
                score={_,media->gate.await();if(media.id.endsWith("-0")) 1.0 else 90.0})}}
            compose.onNodeWithText(best).performScrollTo().performClick();compose.waitForIdle()
        }
    }
    @Test fun keepingTheBestLeavesAloneWhatWasDecidedMeanwhile() {
        val page=Measured()
        tile("s-0.jpg").performScrollTo().performClick();tile("s-0.jpg").performClick()
        compose.runOnIdle {assertTrue(page.selected.isEmpty());page.gate.complete(Unit)}
        compose.waitUntil(5000) {page.selected.isNotEmpty()};compose.runOnIdle {assertEquals(setOf("t-0"),page.selected)}
    }
    @Test fun clearingTheSelectionWhileMeasuringCounts() {
        val page=Measured();compose.runOnIdle {page.selected=setOf("s-0")}
        compose.onNodeWithContentDescription("Auswahl aufheben").performClick();compose.runOnIdle {assertTrue(page.selected.isEmpty());page.gate.complete(Unit)}
        compose.waitUntil(5000) {page.selected.isNotEmpty()};compose.runOnIdle {assertEquals(setOf("t-0"),page.selected)}
    }
    // Abgebrochen heißt abgebrochen: später darf nicht von selbst Ähnliches markiert werden
    @Test fun goingBackCancelsTheMeasurementFirst() {
        val page=Measured();compose.onNodeWithText(best).assertIsNotEnabled()
        compose.runOnUiThread {compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertFalse(compose.activity.isFinishing);page.gate.complete(Unit)}
        compose.onNodeWithText(best).assertIsEnabled();compose.runOnIdle {assertTrue(page.selected.isEmpty())}
    }
    @Test fun aNewScanCancelsTheMeasurement() {
        org.robolectric.Shadows.shadowOf(org.robolectric.RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val page=Measured()
        compose.onNodeWithContentDescription("Neu suchen").performClick()
        compose.runOnIdle {page.state=page.state.copy(duplicateReport=null)}
        compose.runOnIdle {page.state=library(lookalikes);page.gate.complete(Unit)}
        compose.onNodeWithText(best).assertIsEnabled();compose.runOnIdle {assertTrue(page.selected.isEmpty())}
    }
    @Test fun aFilterWithoutResultsIsDropped() {
        var state by mutableStateOf(library(mixed()));var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Ähnlich 1").performClick();tile("9.jpg").assertDoesNotExist()
        compose.runOnIdle {state=library(DuplicateReport(mixed().groups.takeLast(1),2,0,true))};tile("9.jpg").performScrollTo().assertExists()
    }
    // Nach der Großansicht steht die Liste mit offenen Suchoptionen wieder an ihrer Stelle
    @Test fun openOptionsDoNotMoveTheListWhenThePageComesBack() {
        val report=DuplicateReport((1..20).map {copies("g$it",DuplicateKind.EXACT,2)},40,0,true);var selected by mutableStateOf(emptySet<String>())
        val restore=androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        restore.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(report),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithContentDescription("Suchoptionen").performClick();compose.onNodeWithTag("duplicates_list").performScrollToIndex(14)
        compose.onNodeWithText("Prüfung starten").assertDoesNotExist()
        restore.emulateSavedInstanceStateRestore();compose.onNodeWithText("Prüfung starten").assertDoesNotExist()
    }
    @Test fun equalNamesAreToldApartByTheirFolder() {
        fun at(folder:String)=GalleryMedia("a",Uri.parse("content://media/a"),"IMG.jpg","WhatsApp Images",0,folder=folder)
        assertEquals("Android › … › WhatsApp Images",folderPath(at("external_primary/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")))
        assertEquals("WhatsApp › Media › WhatsApp Images",folderPath(at("external_primary/WhatsApp/Media/WhatsApp Images/")))
        assertEquals("a › b › c › d",folderPath(at("external_primary/a/b/c/d/"),full=true))
        assertEquals("WhatsApp Images",folderPath(GalleryMedia("a",Uri.parse("content://media/a"),"IMG.jpg","WhatsApp Images",0)))
    }
    @Test fun changingScanSettingsKeepsFinishedResultsAndExplainsHowToApplyThem() {
        var resets=0
        val task=de.luma.gallery.data.AnalysisTask("t",de.luma.gallery.data.AnalysisKind.DUPLICATES,true,false,de.luma.gallery.data.AnalysisStatus.COMPLETE)
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.EXACT),duplicateTask=task),setOf("2"),{},{},{_,_->},{},{resets++},{_,_->},{})}}
        compose.onNodeWithText("1 Gruppe · 2 Dateien geprüft").assertExists()
        compose.onNodeWithContentDescription("Suchoptionen").performClick()
        compose.onNodeWithText("Geänderte Einstellungen",substring=true).assertDoesNotExist()
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        compose.onNodeWithText("Geänderte Einstellungen",substring=true).assertExists()
        compose.onNodeWithText("1 Gruppe · 2 Dateien geprüft").assertExists()
        assertEquals(0,resets)
    }
    // Markierte ähnliche Fotos, Filter auf „Identische Dateien“: Entfernen darf nicht die unsichtbaren treffen
    @Test fun removalOnlyTakesWhatTheFilterShows() {
        var selected by mutableStateOf(setOf("2"))
        var removal:Set<String>?=null
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(mixed()),selected,{selected=it},{},{_,_->},{},{},{_,_->},{removal=it})}}
        compose.runOnIdle {assertEquals(setOf("2","9"),selected)}
        compose.onNodeWithText("Identisch 1").performClick()
        compose.onNodeWithText("In den Papierkorb").performClick()
        assertEquals(setOf("9"),removal);assertEquals(setOf("2","9"),selected)
    }
    // Zurück bei ausgeblendeter Auswahl: Markierungen bleiben für „Alle“ erhalten
    @Test fun backKeepsMarksTheFilterHides() {
        var selected by mutableStateOf(setOf("2"))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(mixed()),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Identisch 1").performClick()
        compose.waitForIdle()
        compose.runOnUiThread {compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertEquals(setOf("2","9"),selected)}
    }
    // Von selbst vorgemerkte Kopien halten „Zurück“ nicht auf
    @Test fun backLeavesAtOnceWhenOnlyAutomaticMarksExist() {
        var selected by mutableStateOf(emptySet<String>());var left=0
        compose.setContent {androidx.activity.compose.BackHandler {left++};LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.EXACT)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertEquals(setOf("2"),selected)}
        compose.runOnUiThread {compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertEquals(1,left);assertEquals(setOf("2"),selected)}
    }
    @Test fun backClearsTheSelectionBeforeLeaving() {
        var selected by mutableStateOf(setOf("2"))
        var left=0
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.SIMILAR)),selected,{selected=it},{left++},{_,_->},{},{},{_,_->},{})}}
        compose.runOnUiThread {compose.activity.onBackPressedDispatcher.onBackPressed()}
        compose.runOnIdle {assertTrue(selected.isEmpty());assertEquals(0,left);assertFalse(compose.activity.isFinishing)}
    }
    // Nach einem Prozessende lädt das Ergebnis erst nach: die Markierungen bleiben, zum Entfernen steht so lange nichts bereit
    @Test fun marksSurviveUntilTheReportIsLoadedAgain() {
        var selected by mutableStateOf(setOf("2","gone"));var state by mutableStateOf(GalleryState(media=photos))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(state,selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.runOnIdle {assertEquals(setOf("2","gone"),selected)}
        compose.onNodeWithText("In den Papierkorb").assertDoesNotExist()
        compose.runOnIdle {state=state.copy(duplicateReport=report(DuplicateKind.EXACT))}
        compose.runOnIdle {assertEquals(setOf("2"),selected)}
        compose.onNodeWithText("In den Papierkorb").assertExists()
    }
    @Test fun clearedCopiesCanBeMarkedAgainAndOtherMarksStay() {
        var selected by mutableStateOf(setOf("2"))
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(library(mixed()),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Identisch 1").performClick()
        compose.onNodeWithContentDescription("Auswahl aufheben").performClick()
        compose.runOnIdle {assertEquals(setOf("2"),selected)}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").performClick()
        compose.runOnIdle {assertEquals(setOf("2","9"),selected)}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").assertDoesNotExist();compose.onNodeWithText("Bestes behalten").assertDoesNotExist()
        compose.onNodeWithText("Ähnlich 1").performClick()
        compose.onNodeWithText("Bestes behalten").assertExists()
    }
    @Test fun similarPhotosHaveNoAutomaticExtraCopySelection() {
        var selected by mutableStateOf(emptySet<String>())
        compose.setContent {LumaTheme(AppSettings()) {DuplicatesScreen(GalleryState(media=photos,duplicateReport=report(DuplicateKind.SIMILAR)),selected,{selected=it},{},{_,_->},{},{},{_,_->},{})}}
        compose.onNodeWithText("Zusätzliche identische Kopien markieren").assertDoesNotExist()
        compose.onNodeWithText("Bestes behalten").assertExists()
        compose.runOnIdle {assertTrue(selected.isEmpty())}
    }
    @Test fun keepingTheSharpestMarksOnlyMeasuredBlurrierSimilarPhotos() {
        val three=(1..3).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.jpg","Camera",0,size=100)}
        val similar=DuplicateReport(listOf(DuplicateGroup("s",DuplicateKind.SIMILAR,three.map {DuplicateFile(it,"h$it",100)}),
            DuplicateGroup("e",DuplicateKind.EXACT,(4..5).map {DuplicateFile(GalleryMedia("$it",Uri.parse("content://x/$it"),"$it.jpg","Camera",0),"same",100)})),5,0,true)
        assertEquals(setOf("1","3"),sharpestExtras(similar.groups,mapOf("1" to 10.0,"2" to 90.0,"3" to 50.0,"4" to 1.0)))
        // Ohne Messwert wird nichts markiert, und die Gruppe behält immer ein Foto
        assertEquals(setOf("1"),sharpestExtras(similar.groups,mapOf("1" to 10.0,"2" to 90.0)))
        assertTrue(sharpestExtras(similar.groups,mapOf("1" to 10.0)).isEmpty())
    }
}
