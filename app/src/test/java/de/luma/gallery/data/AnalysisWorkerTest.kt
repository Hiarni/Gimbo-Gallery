package de.luma.gallery.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import java.io.File

// Der Worker steuert Status und Abschluss der Hintergrundanalyse: ein Fehler hier ließe Aufgaben ewig „läuft“ anzeigen
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],application=Application::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnalysisWorkerTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private lateinit var folder:File
    private lateinit var media:List<GalleryMedia>
    @Before fun setup() {
        context.deleteDatabase("gimbo-analysis.db")
        folder=File(context.cacheDir,"analysis-worker-test").apply {mkdirs()}
        val bitmap=Bitmap.createBitmap(40,32,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.RED)}
        val first=File(folder,"first.png");first.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        val second=File(folder,"second.png").apply {writeBytes(first.readBytes())}
        media=listOf(first,second).map {GalleryMedia(it.name,TestPlatform.fileUri(it),it.name,"Camera",0,size=it.length())}
    }
    @After fun cleanup() {folder.deleteRecursively();context.deleteDatabase("gimbo-analysis.db")}
    private fun worker(task:AnalysisTask)=TestListenableWorkerBuilder<AnalysisWorker>(context)
        .setInputData(workDataOf("kind" to task.kind.name,"task" to task.id)).build()

    @Test fun aDuplicateScanRunsToTheEndAndFindsTheCopy():Unit=runBlocking {
        val task=AnalysisStore(context).use {it.create(AnalysisKind.DUPLICATES,media)}
        assertEquals(ListenableWorker.Result.success(),worker(task).doWork())
        AnalysisStore(context).use {store->
            assertEquals(AnalysisStatus.COMPLETE,store.task(AnalysisKind.DUPLICATES)?.status)
            assertEquals(1,store.snapshot(AnalysisKind.DUPLICATES).report?.groups?.size)
        }
    }
    @Test fun aMoodRunMarksEveryPhotoAndCompletes():Unit=runBlocking {
        val task=AnalysisStore(context).use {it.create(AnalysisKind.MOODS,media)}
        assertEquals(ListenableWorker.Result.success(),worker(task).doWork())
        AnalysisStore(context).use {store->
            assertEquals(AnalysisStatus.COMPLETE,store.task(AnalysisKind.MOODS)?.status)
            media.forEach {assertTrue(store.checkpoint(task,"mood",it.uri.toString()).first)}
        }
    }
    // Ein veralteter Auftrag (Aufgabe inzwischen ersetzt oder pausiert) darf die aktuelle nicht anfassen
    @Test fun aStaleRequestLeavesThePausedTaskAlone():Unit=runBlocking {
        val task=AnalysisStore(context).use {store->store.create(AnalysisKind.DUPLICATES,media).also {store.transition(it,AnalysisStatus.PAUSED)}}
        assertEquals(ListenableWorker.Result.success(),worker(task).doWork())
        assertEquals(AnalysisStatus.PAUSED,AnalysisStore(context).use {it.task(AnalysisKind.DUPLICATES)?.status})
    }
}
