package de.luma.gallery

import android.app.Application
import android.net.Uri
import de.luma.gallery.data.RecipeJson
import de.luma.gallery.data.TestPlatform
import de.luma.gallery.data.VaultController
import de.luma.gallery.data.VaultRepository
import de.luma.gallery.model.GalleryMedia
import org.json.JSONArray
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
import java.security.SecureRandom
import java.util.UUID

// Aufgabenschleife des Tresors: Fortschritt, Fehler je Eintrag, Abbruch bei fehlender Standortfreigabe
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],application=Application::class)
class VaultServiceTest {
    private val context get()=RuntimeEnvironment.getApplication()
    private val key=ByteArray(32).also {SecureRandom().nextBytes(it)}
    private val files=mutableListOf<File>()
    @Before fun setup() {File(context.filesDir,"gimbo-vault").deleteRecursively();VaultController.update {it.copy(running=false,pending=false,error=null)}}
    @After fun cleanup() {files.forEach {it.delete()};File(context.filesDir,"gimbo-vault").deleteRecursively();VaultController.update {it.copy(running=false,pending=false,error=null)}}
    private fun file(name:String)=GalleryMedia(name,TestPlatform.fileUri(File(context.cacheDir,name).apply {writeBytes(ByteArray(5000) {it.toByte()});files+=this}),name,"Album",0,size=5000)
    private fun run(media:List<GalleryMedia>) {
        val task=JSONObject().put("operation","IMPORT").put("done",0).put("paused",false)
            .put("media",JSONArray(media.map {JSONObject().put("id",UUID.randomUUID().toString()).put("source",RecipeJson.media(it))}))
        VaultRepository(context).seal(key,"pending",task)
        VaultController.launch(context,key)
        val service=Robolectric.buildService(VaultService::class.java).create().startCommand(0,1)
        val until=System.currentTimeMillis()+20_000
        while(VaultController.state.value.running && System.currentTimeMillis()<until) {shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(20)}
        assertFalse(VaultController.state.value.running);service.destroy()
    }
    @Test fun importsEveryItemAndClearsTheTask() {
        run(listOf(file("a.bin"),file("b.bin")))
        assertEquals(2,VaultRepository(context).items(key).size)
        assertNull(VaultRepository(context).pending(key));assertNull(VaultController.state.value.error)
    }
    // Voller Speicher: anhalten und die Aufgabe behalten, statt alle restlichen Einträge als fehlgeschlagen abzuhaken
    @Test fun aFullDiskStopsTheTaskAndKeepsItForLater() {
        Robolectric.setupContentProvider(FullDisk::class.java,"gimbo.test.full")
        run(listOf(file("a.bin"),GalleryMedia("full",Uri.parse("content://gimbo.test.full/x.jpg"),"full.jpg","Camera",0,size=5000),file("c.bin")))
        assertEquals(context.getString(R.string.vault_space_needed),VaultController.state.value.error)
        val left=VaultRepository(context).pending(key)!!
        assertEquals(1,left.getInt("done"));assertEquals(1,VaultRepository(context).items(key).size)
    }
    @Test fun aMissingLocationPermissionStopsTheTaskWithItsReasonAndKeepsIt() {
        run(listOf(file("a.bin"),GalleryMedia("m",Uri.parse("content://media/external/images/media/5"),"m.jpg","Camera",0),file("c.bin")))
        assertEquals(context.getString(R.string.vault_location_required),VaultController.state.value.error)
        val left=VaultRepository(context).pending(key)!!
        assertEquals(1,left.getInt("done"));assertEquals(1,VaultRepository(context).items(key).size)
    }
}

// Liefert beim Lesen „kein Platz“, wie ein volles Gerät mitten im Import
class FullDisk:android.content.ContentProvider() {
    override fun onCreate()=true
    override fun getType(uri:Uri)="image/jpeg"
    override fun openFile(uri:Uri,mode:String):android.os.ParcelFileDescriptor=throw java.io.FileNotFoundException("write failed: ENOSPC (No space left on device)")
    override fun query(uri:Uri,p:Array<out String>?,s:String?,a:Array<out String>?,o:String?):android.database.Cursor?=null
    override fun insert(uri:Uri,v:android.content.ContentValues?):Uri?=null
    override fun delete(uri:Uri,s:String?,a:Array<out String>?)=0
    override fun update(uri:Uri,v:android.content.ContentValues?,s:String?,a:Array<out String>?)=0
}
