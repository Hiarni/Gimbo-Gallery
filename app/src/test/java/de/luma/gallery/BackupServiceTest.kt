package de.luma.gallery

import android.app.Application
import android.net.Uri
import android.os.ParcelFileDescriptor
import de.luma.gallery.data.BackupController
import de.luma.gallery.data.BackupOperation
import de.luma.gallery.data.BackupSnapshot
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],application=Application::class)
class BackupServiceTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private val journal get()=File(context.filesDir,"gimbo-backup-task.json")
    @After fun cleanup() {journal.deleteRecursively();File(journal.path+".bak").delete();BackupController.update(BackupSnapshot())}
    // Speicher voll: auch der letzte Stand lässt sich nicht mehr schreiben. Das ergibt eine Meldung, keinen Absturz
    @Test fun aJournalThatCannotBeWrittenEndsWithAMessageInsteadOfACrash() {
        Robolectric.setupContentProvider(JournalBreaker::class.java,"gimbo.test.breaker")
        BackupController.write(context,JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("operation",BackupOperation.PROJECT_READ.name)
            .put("status","RUNNING").put("uri","content://gimbo.test.breaker/backup.json"))
        BackupController.update(BackupSnapshot(running=true))
        val crashes=java.util.Collections.synchronizedList(ArrayList<Throwable>())
        val previous=Thread.getDefaultUncaughtExceptionHandler();Thread.setDefaultUncaughtExceptionHandler {_,e->crashes+=e}
        try {
            val service=Robolectric.buildService(BackupService::class.java).create().startCommand(0,1)
            val until=System.currentTimeMillis()+20_000
            while(BackupController.state.value.running && System.currentTimeMillis()<until) {shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(20)}
            shadowOf(android.os.Looper.getMainLooper()).idle();service.destroy()
        } finally {Thread.setDefaultUncaughtExceptionHandler(previous)}
        assertTrue(journal.isDirectory)
        assertEquals(emptyList<Throwable>(),crashes.toList())
        assertFalse(BackupController.state.value.running);assertNotNull(BackupController.state.value.message)
    }
    private fun run(operation:BackupOperation,review:de.luma.gallery.data.BackupReview,limited:Boolean=false) {
        BackupController.write(context,JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("operation",operation.name).put("limited",limited)
            .put("status","RUNNING").put("uri","content://gimbo.test.pause/backup.json").put("backup",de.luma.gallery.data.ProjectBackup.encode(review)))
        BackupController.update(BackupSnapshot(running=true))
        val service=Robolectric.buildService(BackupService::class.java).create().startCommand(0,1);val until=System.currentTimeMillis()+20_000
        while(BackupController.state.value.running && System.currentTimeMillis()<until) {shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(20)}
        service.destroy()
    }
    private fun review()="content://media/external/images/media/7".let {id->
        de.luma.gallery.data.BackupReview(emptyList(),listOf(de.luma.gallery.model.VirtualAlbum("a","Trip ${System.nanoTime()}",setOf(id),1,1)))}
    // Ohne Zugriff ließe sich nicht erkennen, ob Nummer 7 hier ein fremdes Foto ist: nichts wiederherstellen, sondern den Grund nennen
    @Test fun aRestoreWithoutAccessNeverTakesTheNumbersAsTheyAre() {
        val review=review();run(BackupOperation.PROJECT_RESTORE,review)
        assertEquals("FAILED",BackupController.read(context)!!.getString("status"));assertEquals(context.getString(R.string.backup_restore_access),BackupController.state.value.message)
        assertTrue(kotlinx.coroutines.runBlocking {de.luma.gallery.data.ProjectDatabase.get(context).albums().idByName(de.luma.gallery.model.albumNameKey(review.albums.single().name))}==null)
    }
    @Test fun aBackupMadeWithoutFullAccessSaysSo() {
        PauseWhileWriting.pause=null;Robolectric.setupContentProvider(PauseWhileWriting::class.java,"gimbo.test.pause")
        val saved=context.getString(R.string.backup_saved)
        run(BackupOperation.PROJECT_WRITE,review(),limited=true);assertEquals("$saved. ${context.getString(R.string.limited_access_hint)}",BackupController.state.value.message)
        run(BackupOperation.PROJECT_WRITE,review());assertEquals(saved,BackupController.state.value.message)
    }
    // Pause genau beim Fertigwerden: fertig bleibt fertig, sonst löschte „Verwerfen“ die gespeicherte Datei
    @Test fun pausingAtTheVeryEndKeepsTheFinishedBackup() {
        Robolectric.setupContentProvider(PauseWhileWriting::class.java,"gimbo.test.pause")
        BackupController.write(context,JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("operation",BackupOperation.PROJECT_WRITE.name)
            .put("status","RUNNING").put("uri","content://gimbo.test.pause/backup.json").put("backup","{}"))
        BackupController.update(BackupSnapshot(running=true))
        val controller=Robolectric.buildService(BackupService::class.java).create()
        PauseWhileWriting.pause={controller.get().onStartCommand(android.content.Intent().setAction(BackupService.PAUSE),0,2)}
        controller.startCommand(0,1)
        val until=System.currentTimeMillis()+20_000
        while(BackupController.state.value.running && System.currentTimeMillis()<until) {shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(20)}
        controller.destroy()
        assertEquals("COMPLETE",BackupController.read(context)!!.getString("status"))
        assertFalse(BackupController.state.value.interrupted)
    }
    class PauseWhileWriting:android.content.ContentProvider() {
        override fun onCreate()=true
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
            pause?.invoke()
            return ParcelFileDescriptor.open(File(context!!.cacheDir,"paused-backup.json"),ParcelFileDescriptor.parseMode("rwt"))
        }
        override fun getType(uri:Uri)="application/json"
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):android.database.Cursor?=null
        override fun insert(uri:Uri,values:android.content.ContentValues?):Uri?=null
        override fun update(uri:Uri,values:android.content.ContentValues?,selection:String?,args:Array<out String>?)=0
        override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
        companion object {var pause:(()->Unit)?=null}
    }
    // Ersetzt beim Öffnen das Journal durch einen nicht leeren Ordner: jedes weitere Schreiben scheitert
    class JournalBreaker:android.content.ContentProvider() {
        override fun onCreate()=true
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
            val file=File(context!!.filesDir,"gimbo-backup-task.json");file.delete();File(file,"x").mkdirs();File(file.path+".bak").writeText("{}")
            throw java.io.FileNotFoundException()
        }
        override fun getType(uri:Uri)="application/json"
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):android.database.Cursor?=null
        override fun insert(uri:Uri,values:android.content.ContentValues?):Uri?=null
        override fun update(uri:Uri,values:android.content.ContentValues?,selection:String?,args:Array<out String>?)=0
        override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
    }
}
