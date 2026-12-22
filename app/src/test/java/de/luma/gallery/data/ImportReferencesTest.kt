package de.luma.gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class ImportReferencesTest {
    @org.junit.Before fun mediaStore() = TestPlatform.emptyMediaStore()
    // Archiv-Wiederherstellung in einen Cloud-Ordner: ein unlesbares Video darf die Anmeldung der übrigen nicht abbrechen
    @Test fun anUnreadableRestoredFileDoesNotStopTheRegistration():Unit=runBlocking {
        val app=RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma",0).edit().clear().commit()
        val broken=Uri.parse("content://broken.test/video")
        val known=Uri.parse("content://broken.test/photo")
        val photo=de.luma.gallery.model.GalleryMedia(known.toString(),known,"Photo.jpg","Import",0,size=4,isImported=true)
        GalleryRepository(app).registerGranted(listOf(broken,known),mapOf(known to photo))
        assertEquals(setOf(broken.toString(),known.toString()),app.getSharedPreferences("luma",0).getStringSet("imports",null))
    }
    @Test fun importedReferencesHaveExplicitOriginAndRemovalPreservesFilesDraftsAndCloudCopies():Unit=runBlocking {
        val app=RuntimeEnvironment.getApplication()
        val file=File(app.cacheDir,"import-reference.png").apply {writeBytes(byteArrayOf(1,2,3,4))}
        val provider=SourceProvider(file)
        ShadowContentResolver.registerProviderInternal("imports.test",provider)
        val uri=Uri.parse("content://imports.test/source")
        val prefs=app.getSharedPreferences("luma",0)
        prefs.edit().clear().putString("recipe:$uri","saved-draft").commit()
        val repository=GalleryRepository(app)
        repository.registerGranted(listOf(uri))
        val imported=repository.loadLibrary().single {it.uri==uri}
        assertTrue(imported.isImported)
        assertEquals(imported,RecipeJson.readMedia(RecipeJson.media(imported)))
        val legacy=RecipeJson.media(imported).apply {remove("imported")}
        assertFalse(RecipeJson.readMedia(legacy).isImported)
        val ledger="""[{"id":"copy","source":"$uri","target":"content://cloud/copy","name":"Original.png","hash":"hash","size":4}]"""
        val cloudPrefs=app.getSharedPreferences("luma-cloud",0)
        cloudPrefs.edit().clear().putBoolean("mirror",true).putString("ledger",ledger).commit()
        repository.forgetReferences(setOf(uri.toString(),"unknown"))
        assertTrue(repository.importedReferences().isEmpty())
        assertFalse(repository.loadLibrary().any {it.uri==uri})
        assertArrayEquals(byteArrayOf(1,2,3,4),file.readBytes())
        assertEquals(0,provider.deletes)
        assertEquals("saved-draft",prefs.getString("recipe:$uri",null))
        assertEquals(ledger,cloudPrefs.getString("ledger",null))
        assertTrue(CloudBackup(app).deletionReview().isEmpty())
        repository.registerGranted(listOf(uri))
        assertEquals(setOf(uri.toString()),repository.importedReferences())
        file.delete()
    }

    @Test fun reloadingWhileASlowProviderIsStillReadWaitsForTheRunningScan():Unit=runBlocking {
        val app=RuntimeEnvironment.getApplication()
        app.getSharedPreferences("luma",0).edit().clear().commit()
        val file=File(app.cacheDir,"slow-import.png").apply {writeBytes(byteArrayOf(1,2,3,4))}
        val provider=SourceProvider(file)
        ShadowContentResolver.registerProviderInternal("slow.test",provider)
        val repository=GalleryRepository(app)
        repository.registerGranted((1..3).map {Uri.parse("content://slow.test/$it")})
        // Jede Datei braucht jetzt 1,2 s, ein Durchlauf also länger als die 3 s, die das Laden wartet
        provider.delay=1200;provider.calls.set(0)
        repository.loadLibrary();repository.loadLibrary()
        val until=System.currentTimeMillis()+10_000
        while(provider.calls.get()<3 && System.currentTimeMillis()<until) Thread.sleep(100)
        Thread.sleep(1500)
        assertEquals(1,provider.most.get())
        assertEquals(3,provider.calls.get())
        file.delete()
    }

    private class SourceProvider(private val file:File):ContentProvider() {
        @Volatile var delay=0L
        val calls=java.util.concurrent.atomic.AtomicInteger()
        val active=java.util.concurrent.atomic.AtomicInteger()
        val most=java.util.concurrent.atomic.AtomicInteger()
        var deletes=0
        override fun onCreate()=true
        override fun getType(uri:Uri):String {
            if(delay>0) {
                calls.incrementAndGet();most.accumulateAndGet(active.incrementAndGet(),::maxOf)
                try {Thread.sleep(delay)} finally {active.decrementAndGet()}
            }
            return "image/png"
        }
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor =
            MatrixCursor(arrayOf("_display_name","_size")).apply {addRow(arrayOf<Any>("Original.png",file.length()))}
        override fun openFile(uri:Uri,mode:String)=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY)
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int {deletes++;return 1}
        override fun insert(uri:Uri,values:ContentValues?):Uri?=null
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?)=0
    }
}
