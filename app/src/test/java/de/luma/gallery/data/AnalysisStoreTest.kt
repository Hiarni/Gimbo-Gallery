package de.luma.gallery.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],application=Application::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalysisStoreTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private lateinit var folder:File
    private lateinit var media:List<GalleryMedia>
    @Before fun setup() {
        context.deleteDatabase("gimbo-analysis.db")
        folder=File(context.cacheDir,"analysis-resume-test").apply {mkdirs()}
        val bitmap=Bitmap.createBitmap(40,32,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.RED)}
        val first=File(folder,"first.png");first.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val second=File(folder,"second.png").apply {writeBytes(first.readBytes())}
        bitmap.eraseColor(Color.BLUE)
        val third=File(folder,"third.png");third.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        media=listOf(first,second,third).map {GalleryMedia(it.name,TestPlatform.fileUri(it),it.name,"Camera",0,size=it.length())}
        TestPlatform.warmNativeGraphics()
    }
    @After fun cleanup() {folder.deleteRecursively();context.deleteDatabase("gimbo-analysis.db")}
    @Test fun interruptedHashingResumesFromDurableCheckpointsAndRechecksBeforeDeletion():Unit=runBlocking {
        val task=AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,media)
            store.transition(task,AnalysisStatus.RUNNING)
            try {DuplicateScanner.scan(context,media,false,store.checkpoints(task)) {comparing,done,total->
                // Mehrere Dateien laufen gleichzeitig: nach dem Ende meldet keine mehr etwas
                if(done<=2) store.progress(task,comparing,done,total);if(done>=2) throw CancellationException("Process stopped")
            };fail()} catch(_:CancellationException) {}
            task
        }
        // Gelöscht wird, was schon gemerkt ist; welche der beiden zuerst fertig war, ist offen
        val gone=AnalysisStore(context).use {store->media.first {it.id!="third.png" && store.checkpoints(task).file(it,false).first}.id};val rest=if(gone=="first.png") "second.png" else "first.png"
        File(folder,gone).delete()
        AnalysisStore(context).use {store->
            assertEquals(2,store.task(task.kind)!!.done)
            val report=DuplicateScanner.scan(context,store.sources(task),false,store.checkpoints(task)) {_,_,_->}
            assertEquals(3,report.checked);assertEquals(0,report.unavailable)
            store.complete(task,report)
            assertTrue(runCatching {DuplicateScanner.verify(context,report,setOf(rest))}.isFailure)
        }
        AnalysisStore(context).use {store->
            val restored=store.snapshot(task.kind)
            assertEquals(AnalysisStatus.COMPLETE,restored.task!!.status)
            assertEquals(setOf("first.png","second.png"),restored.report!!.groups.single().files.map {it.media.id}.toSet())
        }
    }
    @Test fun visualFingerprintsAlsoSurviveAnInterruptedComparison():Unit=runBlocking {
        val task=AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,media,true)
            try {DuplicateScanner.scan(context,media,true,store.checkpoints(task)) {comparing,done,total->if(comparing && done==total) throw CancellationException()};fail()}
            catch(_:CancellationException) {}
            task
        }
        folder.listFiles()!!.forEach {it.delete()}
        AnalysisStore(context).use {store->
            val report=DuplicateScanner.scan(context,store.sources(task),true,store.checkpoints(task)) {_,_,_->}
            assertEquals(3,report.checked);assertEquals(0,report.unavailable);assertEquals(DuplicateKind.EXACT,report.groups.single().kind)
        }
    }
    // Die nächste Suche liest unveränderte Fotos nicht noch einmal; geänderte und verworfene Prüfwerte zählen nicht
    @Test fun fingerprintsOutliveTheScanUntilThePhotoChanges():Unit=runBlocking {
        val dated=media.map {it.copy(dateModified=50)}
        AnalysisStore(context).use {store->
            val first=store.create(AnalysisKind.DUPLICATES,dated,true)
            store.complete(first,DuplicateScanner.scan(context,store.sources(first),true,store.checkpoints(first)) {_,_,_->})
            val second=store.checkpoints(store.create(AnalysisKind.DUPLICATES,dated,true))
            assertTrue(second.file(dated[0],false).first);assertEquals(DuplicateScanner.hash(context,dated[0],false).first,second.file(dated[0],false).second!!.sha256)
            assertNotNull(second.visual(dated[2]).second)
            assertFalse(second.file(dated[0].copy(dateModified=51),false).first);assertFalse(second.visual(dated[2].copy(orientation=90)).first)
            // Was eine Suche nicht kennt, ist vielleicht nur ausgeblendet (Speicherkarte, Archiv) und bleibt gemerkt; überholte Stände fallen weg
            val edited=dated[1].copy(dateModified=51)
            val third=store.create(AnalysisKind.DUPLICATES,listOf(dated[0],edited),true)
            store.complete(third,DuplicateScanner.scan(context,store.sources(third),true,store.checkpoints(third)) {_,_,_->})
            val fourth=store.checkpoints(store.create(AnalysisKind.DUPLICATES,dated,true))
            assertTrue(fourth.visual(dated[2]).first);assertTrue(fourth.file(dated[0],false).first)
            assertTrue(fourth.file(edited,false).first);assertFalse(fourth.file(dated[1],false).first)
            store.forgetPrints(listOf(dated[0]));assertFalse(fourth.file(dated[0],false).first);assertTrue(fourth.file(edited,false).first)
        }
    }
    // Absturz mit mehreren Bildern in Arbeit: alle kommen noch einmal dran, übersprungen wird nur, was allein abstürzt
    @Test fun afterACrashOnlyThePhotoThatFailsAloneIsSkipped() {
        AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,media,true);val checkpoints=store.checkpoints(task)
            checkpoints.begin(media[0],false);checkpoints.begin(media[2],false)
            assertEquals(setOf(media[0].uri.toString(),media[2].uri.toString()),checkpoints.suspects())
            assertFalse(checkpoints.visual(media[0]).first)
            checkpoints.begin(media[0],true)
            assertEquals(true to null,checkpoints.visual(media[0]));assertEquals(setOf(media[2].uri.toString()),checkpoints.suspects())
        }
    }
    // Der Dienst wechselt den Status gerade von „wartet“ auf „läuft“: die Pause gilt trotzdem
    @Test fun aPauseHoldsWhateverTheWorkerJustDid() {
        AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,media,true)
            assertTrue(store.transition(task,AnalysisStatus.RUNNING));store.pause(AnalysisKind.DUPLICATES)
            assertEquals(AnalysisStatus.PAUSED,store.task(AnalysisKind.DUPLICATES)!!.status)
            assertFalse(store.transition(task,AnalysisStatus.RUNNING))
        }
    }
    @Test fun theDatabaseOfTheFirstVersionIsUpgradedWithoutLosingTheTask() {
        AnalysisStore(context).use {it.create(AnalysisKind.DUPLICATES,media,true)}
        val path=context.getDatabasePath("gimbo-analysis.db").path
        AnalysisStore::class.java.getDeclaredField("database").apply {isAccessible=true}.get(AnalysisStore(context)).let {(it as android.database.sqlite.SQLiteOpenHelper).close()}
        android.database.sqlite.SQLiteDatabase.openDatabase(path,null,android.database.sqlite.SQLiteDatabase.OPEN_READWRITE).use {it.execSQL("DROP TABLE prints");it.version=1}
        AnalysisStore(context).use {store->
            assertEquals(media.map {it.id},store.sources(store.task(AnalysisKind.DUPLICATES)!!).map {it.id})
            store.forgetPrints(media)
        }
    }
    // Pause mitten im Bild: die Vormerkung „ohne Ergebnis“ verschwindet, das Foto wird beim Fortsetzen erneut ausgewertet
    @Test fun aPauseDuringAnImageDropsItsMarkSoItIsAnalyzedAgain():Unit=runBlocking {
        AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.MOODS,media)
            runCatching {store.markedWhile(task,"mood","a") {throw kotlinx.coroutines.CancellationException("pause")}}
            assertEquals(false,store.checkpoint(task,"mood","a").first)
            runCatching {store.markedWhile(task,"mood","b") {error("decoder")}}
            assertEquals(true to null,store.checkpoint(task,"mood","b"))
        }
    }
    // Duplikatsuche und Stimmungen schreiben gleichzeitig: wer fertig ist, darf dem anderen die Verbindung nicht schließen
    @Test fun storesShareOneConnectionThatStaysOpen() {
        val first=AnalysisStore(context);first.task(AnalysisKind.MOODS)
        AnalysisStore(context).use {it.task(AnalysisKind.DUPLICATES)}
        val field=AnalysisStore::class.java.getDeclaredField("database").apply {isAccessible=true}
        assertSame(field.get(first),field.get(AnalysisStore(context)));assertNull(first.task(AnalysisKind.MOODS))
    }
    @Test fun explicitPauseCannotBeOverwrittenByALateCompletion() {
        AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,media)
            assertTrue(store.transition(task,AnalysisStatus.PAUSED))
            store.complete(task,DuplicateReport(emptyList(),3,0))
            assertEquals(AnalysisStatus.PAUSED,store.snapshot(task.kind).task!!.status)
            assertNull(store.snapshot(task.kind).report)
            assertTrue(store.transition(store.task(task.kind)!!,AnalysisStatus.QUEUED))
            assertEquals(media,store.sources(task))
        }
    }
    @Test fun replacingAScanDoesNotAcceptOldResultsOrEraseAnotherKind() {
        AnalysisStore(context).use {store->
            val old=store.create(AnalysisKind.DUPLICATES,media)
            val mood=store.create(AnalysisKind.MOODS,media)
            val current=store.create(AnalysisKind.DUPLICATES,media.take(2),true,true)
            store.complete(old,DuplicateReport(emptyList(),3,0))
            assertEquals(current,store.task(AnalysisKind.DUPLICATES))
            assertEquals(mood,store.task(AnalysisKind.MOODS))
        }
    }
    @Test fun removedDuplicatesLeaveTheRestOfTheReportAndItsHashModeIntact() {
        fun file(id:String,hash:String)=DuplicateFile(GalleryMedia(id,Uri.parse("content://media/external/images/media/${id.hashCode() and 0xffff}"),"$id.jpg","Camera",0),hash.repeat(64),10)
        val first=DuplicateGroup("a",DuplicateKind.SIMILAR,listOf(file("a","a"),file("b","b"),file("c","b")))
        val second=DuplicateGroup("d",DuplicateKind.EXACT,listOf(file("d","d"),file("e","d")))
        val third=DuplicateGroup("f",DuplicateKind.EXACT,listOf(file("f","f"),file("g","f")))
        AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,(first.files+second.files+third.files).map {it.media})
            store.complete(task,DuplicateReport(listOf(first,second,third),5,1,true))
            assertFalse(store.removeMembers(AnalysisKind.DUPLICATES,setOf("unknown")))
            assertTrue(store.removeMembers(AnalysisKind.DUPLICATES,setOf("a","e")))
        }
        AnalysisStore(context).use {store->
            val report=store.snapshot(AnalysisKind.DUPLICATES).report!!
            // Die mittlere Gruppe fällt weg, die letzte bleibt unverändert dahinter
            assertEquals(listOf(DuplicateGroup("b",DuplicateKind.EXACT,listOf(first.files[1],first.files[2])),third),report.groups)
            assertEquals(5,report.checked);assertEquals(1,report.unavailable);assertTrue(report.original)
            assertEquals(AnalysisStatus.COMPLETE,store.task(AnalysisKind.DUPLICATES)!!.status)
        }
    }
    @Test fun hashCheckpointsOfRedactedAndOriginalStreamsAreKeptApart() {
        AnalysisStore(context).use {store->
            val task=store.create(AnalysisKind.DUPLICATES,media);val checkpoints=store.checkpoints(task)
            checkpoints.saveFile(media[0],DuplicateFile(media[0],"a".repeat(64),3),false)
            assertFalse(checkpoints.file(media[0],true).first)
            assertEquals("a".repeat(64),checkpoints.file(media[0],false).second!!.sha256)
        }
    }
    @Test fun aFailedReadKeepsTheLastValidResultsAndOnlyAddsTheError() {
        val report=DuplicateReport(emptyList(),3,0)
        val last=AnalysisSnapshot(AnalysisTask("t",AnalysisKind.DUPLICATES,true,false,AnalysisStatus.COMPLETE),report)
        val failed=AnalysisController.failedSnapshot(last,"locked")
        assertEquals(report,failed.report);assertEquals(AnalysisStatus.COMPLETE,failed.task!!.status);assertEquals("t",failed.task!!.id)
        assertEquals("locked",failed.error);assertEquals("locked",failed.task!!.error)
        assertEquals(AnalysisSnapshot(error="locked"),AnalysisController.failedSnapshot(null,"locked"))
    }
    @Test fun largeDuplicateFamiliesAvoidSingleCursorWindowSizedResultBlobs() {
        val files=(0 until 700).map {index->DuplicateFile(GalleryMedia("id:$index",Uri.parse("content://media/external/images/media/$index"),"a".repeat(3500),"Camera",0),"a".repeat(64),123)}
        val report=DuplicateReport(listOf(DuplicateGroup("large",DuplicateKind.EXACT,files)),700,0)
        AnalysisStore(context).use {store->val task=store.create(AnalysisKind.DUPLICATES,files.map {it.media});store.complete(task,report)}
        AnalysisStore(context).use {assertEquals(report,it.snapshot(AnalysisKind.DUPLICATES).report)}
    }
}
