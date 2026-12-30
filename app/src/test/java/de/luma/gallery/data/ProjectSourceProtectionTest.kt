package de.luma.gallery.data

import android.net.Uri
import androidx.room.Room
import de.luma.gallery.model.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class ProjectSourceProtectionTest {
    private val app get()=RuntimeEnvironment.getApplication()
    private lateinit var database:ProjectDatabase
    private lateinit var original:File
    private lateinit var repository:ProjectRepository
    @Before fun setup() {
        TestPlatform.resetFileProvider(app)
        database=Room.inMemoryDatabaseBuilder(app,ProjectDatabase::class.java).build();repository=ProjectRepository(database)
        original=File.createTempFile("protected-source-test-",".jpg",app.cacheDir).apply {writeBytes(byteArrayOf(1,2,3,4))}
        app.getSharedPreferences("luma",0).edit().clear().commit()
    }
    @After fun cleanup() {database.close();original.delete();File(app.filesDir,"luma-project-sources").deleteRecursively()}
    private fun photo()=GalleryMedia("original",Uri.parse("content://media/external/images/media/1"),"Photo.jpg","Camera",0,size=4)
    @Test fun projectsKeepRecipesAndShareOneVerifiedOriginalCopyUntilNoLongerReferenced()=runBlocking {
        val source=photo();val recipe=PhotoRecipe(quarterTurns=1)
        val first=repository.save(source,"One",photo=recipe);val second=repository.save(source,"Two",photo=PhotoRecipe(saturation=0f))
        val protection=ProjectSourceProtection(app,database)
        protection.protect(source,original,UUID.randomUUID().toString())
        val a=repository.find(first)!!;val b=repository.find(second)!!
        assertEquals("content",a.source.uri.scheme);assertEquals(a.source.uri,b.source.uri);assertEquals(recipe,a.photo)
        assertArrayEquals(original.readBytes(),File(app.filesDir,"luma-project-sources/${a.source.uri.lastPathSegment}").readBytes())
        protection.cleanupUnused();assertTrue(File(app.filesDir,"luma-project-sources/${a.source.uri.lastPathSegment}").exists())
        repository.delete(first);protection.cleanupUnused();assertTrue(File(app.filesDir,"luma-project-sources/${a.source.uri.lastPathSegment}").exists())
        repository.delete(second);protection.cleanupUnused();assertFalse(File(app.filesDir,"luma-project-sources/${a.source.uri.lastPathSegment}").exists())
    }
    @Test fun embeddedOverlaySourcesAndCachedVideoDraftsAreAlsoProtected()=runBlocking {
        val source=photo();val video=GalleryMedia("video",Uri.parse("content://media/external/video/media/2"),"Video.mp4","Camera",0,true,5000)
        val recipe=VideoRecipe(0,5000,overlays=listOf(VideoOverlay("overlay",imageUri=source.uri.toString(),startMs=0,endMs=1000)))
        val id=repository.save(video,"Composition",video=recipe)
        app.getSharedPreferences("luma",0).edit().putString("videoRecipe:other",RecipeJson.video(recipe)).commit()
        assertTrue(ProjectSourceProtection(app,database).protect(source,original,UUID.randomUUID().toString()))
        // Nichts verweist darauf: nichts umgeleitet, SafeReplacement liest das Original nicht noch einmal
        assertFalse(ProjectSourceProtection(app,database).protect(GalleryMedia("unused",Uri.parse("content://media/external/images/media/99"),"X.jpg","Camera",0),original,UUID.randomUUID().toString()))
        val saved=repository.find(id)!!;assertEquals(video,saved.source)
        val uri=saved.video!!.overlays.single().imageUri!!
        assertEquals("${app.packageName}.project-sources",Uri.parse(uri).authority);assertArrayEquals(original.readBytes(),app.contentResolver.openInputStream(Uri.parse(uri))!!.use {it.readBytes()})
        val draft=RecipeJson.readVideo(app.getSharedPreferences("luma",0).getString("videoRecipe:other",null)!!)
        assertEquals(uri,draft.overlays.single().imageUri)
    }
    // Aus der Dateiauswahl oder einer anderen App heißt dieselbe Datei anders: auch diese Projekte behalten das alte Original
    @Test fun projectsThatKnowTheFileByAnotherAddressAreProtectedToo()=runBlocking {
        val document="content://com.android.externalstorage.documents/document/primary%3ADCIM%2FPhoto.jpg";val other="content://com.android.externalstorage.documents/document/primary%3ADCIM%2FOther.jpg"
        fun overlay(id:String,uri:String)=VideoOverlay(id,imageUri=uri,startMs=0,endMs=1000)
        val video=GalleryMedia("video",Uri.parse("content://media/external/video/media/2"),"Video.mp4","Camera",0,true,5000)
        val id=repository.save(video,"Composition",video=VideoRecipe(0,5000,overlays=listOf(overlay("a",document),overlay("b","content://media/external_primary/images/media/1"),overlay("c",other),overlay("d","content://com.android.providers.downloads.documents/document/msf%3A1"),overlay("e","content://com.android.providers.downloads.documents/document/msf%3A9"))))
        val single=repository.save(photo().copy(id=document,uri=Uri.parse(document)),"Foto",photo=PhotoRecipe(quarterTurns=1))
        val protection=ProjectSourceProtection(app,database) {uri->Uri.parse("content://media/external_primary/file/${if(uri.toString()==document) 1 else 3}")}
        assertTrue(protection.protect(photo(),original,UUID.randomUUID().toString()))
        val overlays=repository.find(id)!!.video!!.overlays.map {it.imageUri!!}
        assertEquals(listOf("${app.packageName}.project-sources","${app.packageName}.project-sources"),overlays.take(2).map {Uri.parse(it).authority});assertEquals(other,overlays[2])
        assertEquals("${app.packageName}.project-sources",Uri.parse(overlays[3]).authority);assertEquals("com.android.providers.downloads.documents",Uri.parse(overlays[4]).authority)
        assertEquals("${app.packageName}.project-sources",repository.find(single)!!.source.uri.authority)
    }
    @Test fun anUnreadableRecipeDoesNotStopTheOverwrite()=runBlocking {
        val other=photo().copy(id="x",uri=Uri.parse("content://media/external/images/media/5"))
        val broken=repository.save(other,"Broken",photo=PhotoRecipe());val good=repository.save(photo(),"Good",photo=PhotoRecipe())
        database.projects().let {dao->dao.replace(dao.find(broken)!!.copy(recipeJson="{"))}
        assertTrue(ProjectSourceProtection(app,database).protect(photo(),original,UUID.randomUUID().toString()))
        assertEquals("{",database.projects().find(broken)!!.recipeJson);assertEquals("${app.packageName}.project-sources",repository.find(good)!!.source.uri.authority)
    }
    // Verschoben: die Datei hat eine neue ID, Projekt, eingebettete Bilder und begonnene Bearbeitungen finden sie dort wieder
    @Test fun projectsAndDraftsFollowMovedMedia()=runBlocking {
        val old="content://media/external/images/media/1";val new="content://media/external/images/media/7"
        val clip="content://media/external/video/media/2";val movedClip="content://media/external/video/media/8"
        val source=photo().copy(id=old);val video=GalleryMedia(clip,Uri.parse(clip),"Video.mp4","Camera",0,true,5000)
        val recipe=VideoRecipe(0,5000,overlays=listOf(VideoOverlay("overlay",imageUri=old,startMs=0,endMs=1000)))
        val first=repository.save(source,"Foto",photo=PhotoRecipe(quarterTurns=1));val second=repository.save(video,"Video",video=recipe)
        val prefs=app.getSharedPreferences("luma",0)
        prefs.edit().putString("recipe:$old",RecipeJson.photo(PhotoRecipe(quarterTurns=2))).putString("videoRecipe:$clip",RecipeJson.video(recipe)).putString("recipe:keep","{}").commit()
        ProjectSourceProtection(app,database).remap(mapOf(old to new,clip to movedClip))
        val a=repository.find(first)!!;assertEquals(new,a.source.id);assertEquals(Uri.parse(new),a.source.uri);assertEquals(PhotoRecipe(quarterTurns=1),a.photo)
        val b=repository.find(second)!!;assertEquals(movedClip,b.source.id);assertEquals(new,b.video!!.overlays.single().imageUri)
        assertEquals(setOf("recipe:$new","videoRecipe:$movedClip","recipe:keep"),prefs.all.keys)
        assertEquals(PhotoRecipe(quarterTurns=2),RecipeJson.readPhoto(prefs.getString("recipe:$new",null)!!))
        assertEquals(new,RecipeJson.readVideo(prefs.getString("videoRecipe:$movedClip",null)!!).overlays.single().imageUri)
        // Unter der neuen ID schon weiterbearbeitet: die neuere Fassung bleibt
        prefs.edit().putString("recipe:$old",RecipeJson.photo(PhotoRecipe(quarterTurns=3))).commit()
        ProjectSourceProtection(app,database).remap(mapOf(old to new))
        assertEquals(PhotoRecipe(quarterTurns=2),RecipeJson.readPhoto(prefs.getString("recipe:$new",null)!!));assertFalse(prefs.contains("recipe:$old"))
    }
    @Test fun pendingExportJournalKeepsTheProtectedCopyUntilItIsGone()=runBlocking {
        val source=photo();val video=GalleryMedia("video",Uri.parse("content://media/external/video/media/2"),"Video.mp4","Camera",0,true,5000)
        val recipe=VideoRecipe(0,5000,overlays=listOf(VideoOverlay("overlay",imageUri=source.uri.toString(),startMs=0,endMs=1000)))
        val id=repository.save(video,"Composition",video=recipe)
        val protection=ProjectSourceProtection(app,database)
        protection.protect(source,original,UUID.randomUUID().toString())
        val saved=repository.find(id)!!;val file=File(app.filesDir,"luma-project-sources/${Uri.parse(saved.video!!.overlays.single().imageUri).lastPathSegment}")
        try {
            ExportController.write(app,ExportRequest(items=listOf(video),video=saved.video))
            repository.delete(id);protection.cleanupUnused();assertTrue(file.exists())
            ExportController.remove(app);protection.cleanupUnused();assertFalse(file.exists())
        } finally {ExportController.remove(app)}
    }
    @Test fun onlyUnreferencedVideoGrantsAreReleased() {
        val texts=listOf(RecipeJson.video(VideoRecipe(0,1000,music=VideoMusic("content://docs/music/1","Song",1000))),"""{"items":[{"uri":"content:\/\/docs\/clip\/2"}]}""")
        assertEquals(listOf("content://docs/free/4"),VideoGrants.unused(listOf("content://docs/music/1","content://docs/clip/2","content://docs/import/3","content://docs/free/4"),texts,setOf("content://docs/import/3")))
    }

    // Android 10: AtomicFile schreibt direkt ins Ziel, ein Prozessende hinterlässt eine Teilkopie; Fortsetzen muss sie ersetzen statt immer zu scheitern
    // Abgebrochene AtomicFile-Kopie (.new, unter Android 10 .bak): ohne Projekt dazu wird auch der Rest aufgeräumt, mit Projekt bleibt er
    @Test fun leftoversOfAnInterruptedCopyAreCleanedUpWithTheirCopy()=runBlocking {
        val dir=File(app.filesDir,"luma-project-sources").apply {mkdirs()}
        val unused=UUID.randomUUID().toString()
        File(dir,"$unused.jpg.new").writeBytes(byteArrayOf(1));File(dir,"$unused.mp4.bak").writeBytes(byteArrayOf(1))
        val source=photo();repository.save(source,"One",photo=PhotoRecipe(quarterTurns=1))
        val kept=UUID.randomUUID().toString()
        ProjectSourceProtection(app,database).protect(source,original,kept)
        File(dir,"$kept.jpg.bak").writeBytes(byteArrayOf(1))
        ProjectSourceProtection(app,database).cleanupUnused()
        assertEquals(setOf("$kept.jpg","$kept.jpg.bak"),dir.list()!!.toSet())
    }

    @Test fun aPartialCopyFromAnEarlierRunIsReplaced()=runBlocking {
        val source=photo();repository.save(source,"One",photo=PhotoRecipe(quarterTurns=1))
        val taskId=UUID.randomUUID().toString()
        File(app.filesDir,"luma-project-sources").mkdirs();File(app.filesDir,"luma-project-sources/$taskId.jpg").writeBytes(byteArrayOf(1,2))
        ProjectSourceProtection(app,database).protect(source,original,taskId)
        assertArrayEquals(original.readBytes(),File(app.filesDir,"luma-project-sources/$taskId.jpg").readBytes())
    }
}
