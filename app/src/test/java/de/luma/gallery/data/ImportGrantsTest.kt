package de.luma.gallery.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import de.luma.gallery.R
import de.luma.gallery.localization.ResourceFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class ImportGrantsTest {
    @org.junit.Before fun mediaStore() = TestPlatform.emptyMediaStore()
    private val app get()=RuntimeEnvironment.getApplication()

    @Test fun referencesInRecipesKeepTheGrantButDraftKeysAndOwnCacheDoNot():Unit=runBlocking {
        val prefs=app.getSharedPreferences("luma",0)
        val uri="content://imports.test/document/clip"
        prefs.edit().clear().putString("recipe:$uri","{}").commit()
        val repository=GalleryRepository(app)
        assertFalse(repository.uriStillUsed(uri))
        prefs.edit().putString("videoRecipe:other",org.json.JSONObject().put("music",org.json.JSONObject().put("uri",uri)).toString()).commit()
        assertTrue(repository.uriStillUsed(uri))
        prefs.edit().clear().putStringSet("imports",setOf(uri)).commit()
        assertTrue(repository.uriStillUsed(uri))
        prefs.edit().clear().commit()
    }

    @Test fun importRefusesMoreFilesThanAndroidKeepsGrantsFor():Unit=runBlocking {
        app.getSharedPreferences("luma",0).edit().clear().commit()
        val uris=List(101) {Uri.parse("content://imports.test/document/$it")}
        val error=runCatching {GalleryRepository(app).import(uris)}.exceptionOrNull()
        assertTrue(error is ResourceFailure && error.messageRes==R.string.import_too_many)
        assertTrue(GalleryRepository(app).importedReferences().isEmpty())
    }

    @Test fun slowProviderDoesNotBlockTheLibraryAndCachedDescriptionIsUsed():Unit=runBlocking {
        val provider=SlowProvider()
        ShadowContentResolver.registerProviderInternal("slow.test",provider)
        val uri=Uri.parse("content://slow.test/image")
        app.getSharedPreferences("luma",0).edit().clear().commit()
        val repository=GalleryRepository(app)
        repository.registerGranted(listOf(uri))
        assertEquals("Clip.png",repository.loadLibrary().single {it.uri==uri}.name)
        provider.delayMs=8000
        val started=System.currentTimeMillis()
        val item=repository.loadLibrary().singleOrNull {it.uri==uri}
        assertTrue(System.currentTimeMillis()-started<6000)
        assertEquals("Clip.png",item?.name)
        provider.delayMs=0
        repository.forgetReferences(setOf(uri.toString()))
        assertFalse(app.getSharedPreferences("luma",0).all.keys.any {it.startsWith("importMeta:")})
    }

    private class SlowProvider:ContentProvider() {
        @Volatile var delayMs=0L
        override fun onCreate()=true
        override fun getType(uri:Uri):String {if(delayMs>0) Thread.sleep(delayMs);return "image/png"}
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor =
            MatrixCursor(arrayOf("_display_name","_size")).apply {addRow(arrayOf<Any>("Clip.png",42L))}
        override fun call(method:String,arg:String?,extras:android.os.Bundle?):android.os.Bundle?=null
        override fun insert(uri:Uri,values:ContentValues?):Uri?=null
        override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?)=0
        override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?)=0
    }
}
