package de.luma.gallery.data

import android.content.*
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import de.luma.gallery.model.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SafeReplacementTest {
    private val app get()=RuntimeEnvironment.getApplication()
    private lateinit var provider:WritableProvider
    private lateinit var task:ExportRequest
    @Before fun setup() {
        TestPlatform.resetFileProvider(app)
        provider=WritableProvider();provider.attachInfo(app,ProviderInfo().apply {authority="media";exported=true;grantUriPermissions=true})
        ShadowContentResolver.registerProviderInternal("media",provider)
        provider.file=File.createTempFile("replacement-test-",".jpg",app.cacheDir)
        val image=Bitmap.createBitmap(40,20,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.BLUE)}
        provider.file.outputStream().use {image.compress(Bitmap.CompressFormat.JPEG,95,it)};image.recycle()
        task=ExportRequest(items=listOf(GalleryMedia("original",Uri.parse("content://media/external/images/media/1"),"original.jpg","Camera",1000,size=provider.file.length())),
            photo=PhotoRecipe(quarterTurns=1),overwrite=true)
    }
    @After fun cleanup() {provider.file.delete();provider.created.values.forEach {it.delete()};SafeReplacement(app).cleanup(task.id)}
    @Test fun overwriteRotatesOriginalAndResumingCompletedCommitDoesNotRotateAgain()=runBlocking {
        val before=provider.file.readBytes()
        GalleryRepository(app).saveRecipe("original",task.photo!!)
        val replacement=SafeReplacement(app);replacement.replace(task)
        assertEquals(PhotoRecipe(),GalleryRepository(app).loadRecipe("original"))
        val after=provider.file.readBytes();assertFalse(before.contentEquals(after))
        val image=android.graphics.BitmapFactory.decodeFile(provider.file.path)
        assertEquals(20,image.width);assertEquals(40,image.height);image.recycle()
        val nextDraft=PhotoRecipe(saturation=.7f);GalleryRepository(app).saveRecipe("original",nextDraft)
        replacement.replace(ExportRequest.read(task.json()));assertArrayEquals(after,provider.file.readBytes())
        assertEquals(nextDraft,GalleryRepository(app).loadRecipe("original"));assertFalse(replacement.phase(task.id)=="WRITING")
    }
    // Das Raster fragt nach der Meldung zuerst noch mit dem alten Stand an: dann darf keine alte Kachel mehr da sein
    @Test fun theOldTileIsGoneBeforeTheGridIsTold()=runBlocking {
        val tile=TileCache.of(app).file("1","1-1",300,300).apply {parentFile!!.mkdirs();writeText("x")}
        var there:Boolean?=null
        SafeReplacement(app).replace(task,onCommitted={there=tile.exists()});assertEquals(false,there)
    }
    // Sind Projekte schon auf die private Kopie umgeleitet, läuft das Überschreiben zu Ende: sonst zeigten sie für immer auf eine versteckte Kopie
    @Test fun cancellingAfterProjectsWereRedirectedStillFinishesTheOverwrite()=runBlocking {
        val recipe=VideoRecipe(0,5000,overlays=listOf(VideoOverlay("overlay",imageUri=task.items.single().uri.toString(),startMs=0,endMs=1000)))
        app.getSharedPreferences("luma",0).edit().putString("videoRecipe:other",RecipeJson.video(recipe)).commit()
        val sources=File(app.filesDir,"luma-project-sources")
        try {
            val before=provider.file.readBytes()
            lateinit var job:kotlinx.coroutines.Job
            provider.onRead={if(sources.list()?.isNotEmpty()==true) job.cancel()}
            job=kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {SafeReplacement(app).replace(task)}
            job.join()
            assertFalse(before.contentEquals(provider.file.readBytes()))
        } finally {app.getSharedPreferences("luma",0).edit().clear().commit();sources.deleteRecursively()}
    }
    @Test fun failureAfterTruncationRestoresExactOriginalBytes()=runBlocking {
        val before=provider.file.readBytes();provider.failNextWrite=true
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        assertArrayEquals(before,provider.file.readBytes())
        SafeReplacement(app).replace(task)
        assertFalse(before.contentEquals(provider.file.readBytes()))
    }
    @Test fun cacheFailureBeforeCommitMarkerRestoresOriginalAndDiscardNeedsNoFileAccess()=runBlocking {
        val before=provider.file.readBytes()
        val replacement=SafeReplacement(app,clearDraft={throw java.io.IOException("Preference write failed")})
        assertTrue(runCatching {replacement.replace(task)}.isFailure)
        assertArrayEquals(before,provider.file.readBytes())
        assertFalse(replacement.hasCommitted(task.id));assertFalse(replacement.phase(task.id)=="WRITING")
    }
    @Test fun unsupportedFormatNeverOpensOriginalForWriting()=runBlocking {
        val before=provider.file.readBytes()
        assertTrue(runCatching {SafeReplacement(app).replace(task.copy(options=PhotoExportOptions(format=PhotoFormat.PNG)))}.isFailure)
        assertArrayEquals(before,provider.file.readBytes());assertEquals(0,provider.writes)
    }
    // Älteres Samsung-Bewegtfoto: Video nur als SEF-Anhang am Ende, kein XMP. Überschreiben würde es still verwerfen
    @Test fun samsungMotionPhotoWithoutXmpIsNeverOverwritten()=runBlocking {
        val name="MotionPhoto_Data".toByteArray(Charsets.ISO_8859_1)
        val mp4=byteArrayOf(0,0,0,24)+"ftypmp42".toByteArray(Charsets.ISO_8859_1)+ByteArray(28)
        val entry=java.nio.ByteBuffer.allocate(8+name.size+mp4.size).order(java.nio.ByteOrder.LITTLE_ENDIAN).putShort(0).putShort(0x0a30).putInt(name.size).put(name).put(mp4).array()
        val dir=java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).put("SEFH".toByteArray()).putInt(107).putInt(1).putShort(0).putShort(0x0a30).putInt(entry.size).putInt(entry.size).array()
        val end=java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(dir.size).put("SEFT".toByteArray()).array()
        provider.file.appendBytes(entry+dir+end)
        val before=provider.file.readBytes()
        val failure=runCatching {SafeReplacement(app).replace(task)}.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.overwrite_full_quality_hint,(failure as? de.luma.gallery.localization.ResourceFailure)?.messageRes)
        assertArrayEquals(before,provider.file.readBytes());assertEquals(0,provider.writes)
    }
    @Test fun overwriteKeepsFullResolutionAndAllPhotoDataWhateverTheCopyOptionsSay()=runBlocking {
        val image=Bitmap.createBitmap(1500,30,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.GREEN)}
        provider.file.outputStream().use {image.compress(Bitmap.CompressFormat.JPEG,95,it)};image.recycle()
        androidx.exifinterface.media.ExifInterface(provider.file).apply {
            setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,"2024:05:01 10:11:12");setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME,"2024:05:01 10:11:12")
            setAttribute(androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE,"52/1,30/1,0/1");setAttribute(androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF,"N")
            setAttribute(androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE,"13/1,24/1,0/1");setAttribute(androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE_REF,"E")
            setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ARTIST,"Tester");saveAttributes()
        }
        SafeReplacement(app).replace(task.copy(items=listOf(task.items.single().copy(size=provider.file.length())),photo=PhotoRecipe(saturation=.5f),options=PhotoExportOptions(maxEdge=1280,quality=90,metadata=MetadataMode.NONE)))
        val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeFile(provider.file.path,bounds)
        assertEquals(1500,bounds.outWidth);assertEquals(30,bounds.outHeight)
        val exif=androidx.exifinterface.media.ExifInterface(provider.file)
        assertEquals("2024:05:01 10:11:12",exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("N",exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF));assertNotNull(exif.latLong)
        assertEquals("Tester",exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_ARTIST))
    }
    // Der Dialog verspricht Datum, Ort und Kamera für jedes Format, auch beim Rendern in Kacheln (über 4096 px)
    @Test fun overwritingAPngKeepsItsPhotoData()=runBlocking {
        for(width in listOf(1500,5000)) {
            val image=Bitmap.createBitmap(width,30,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.GREEN)}
            provider.file.outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)};image.recycle();provider.mime="image/png"
            androidx.exifinterface.media.ExifInterface(provider.file).apply {
                setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,"2024:05:01 10:11:12");setAttribute(androidx.exifinterface.media.ExifInterface.TAG_MAKE,"Gimbo");setLatLong(52.5,13.4);saveAttributes()
            }
            val png=task.copy(id=java.util.UUID.randomUUID().toString(),items=listOf(task.items.single().copy(size=provider.file.length())),photo=PhotoRecipe(saturation=.5f),options=PhotoExportOptions(format=PhotoFormat.PNG))
            try {SafeReplacement(app).replace(png)} finally {SafeReplacement(app).cleanup(png.id)}
            val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeFile(provider.file.path,bounds)
            assertEquals("image/png",bounds.outMimeType);assertEquals(width,bounds.outWidth)
            val exif=androidx.exifinterface.media.ExifInterface(provider.file)
            assertEquals("2024:05:01 10:11:12",exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL))
            assertEquals("Gimbo",exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_MAKE));assertNotNull(exif.latLong)
        }
    }
    @Test fun overwriteOptionsPickTheSmallestSizeThatKeepsEveryPixel() {
        val chosen=PhotoExportOptions(maxEdge=1280,quality=80,metadata=MetadataMode.NONE)
        assertEquals(PhotoExportOptions(maxEdge=4096,quality=80,metadata=MetadataMode.CAMERA_AND_LOCATION),SafeReplacement.overwriteOptions(chosen,4032,3024))
        assertEquals(8192,SafeReplacement.overwriteOptions(chosen,8000,6000).maxEdge);assertEquals(1280,SafeReplacement.overwriteOptions(chosen,640,480).maxEdge)
        assertEquals(16384,SafeReplacement.overwriteOptions(chosen,16384,100).maxEdge)
        // Größer als der Editor rendern kann: ablehnen statt das Original zu verkleinern
        assertTrue(runCatching {SafeReplacement.overwriteOptions(chosen,20000,100)}.isFailure)
        val video=VideoRecipe(0,10_000)
        assertEquals(2160,SafeReplacement.overwriteVideo(video,2160,20_000_000).outputHeight)
        assertEquals(24_000_000,SafeReplacement.overwriteVideo(video,2160,20_000_000).bitrate)
        // 4K mit 40 Mbit/s: Überschreiben würde die Qualität dauerhaft senken
        assertTrue(runCatching {SafeReplacement.overwriteVideo(video,2160,40_000_000)}.isFailure)
        assertEquals(1080,SafeReplacement.overwriteVideo(video,720,2_000_000).outputHeight)
        assertTrue(runCatching {SafeReplacement.overwriteVideo(video,4320,0)}.isFailure)
        assertTrue(SafeReplacement.lossyXmp("<x GCamera:MotionPhoto=\"1\"/>"));assertTrue(SafeReplacement.lossyXmp("hdrgm:Version=\"1.0\""))
        assertFalse(SafeReplacement.lossyXmp("<x GCamera:MotionPhoto=\"0\"/>"));assertFalse(SafeReplacement.lossyXmp(""))
        assertEquals(MetadataMode.CAMERA_AND_LOCATION,SafeReplacement.overwriteOptions(chosen.copy(format=PhotoFormat.PNG),100,100).metadata)
    }
    @Test fun interruptedCommitAfterTheDraftWasClearedBringsTheDraftBackWithTheOriginal()=runBlocking {
        val before=provider.file.readBytes();GalleryRepository(app).saveRecipe("original",task.photo!!)
        val replacement=SafeReplacement(app,clearDraft={GalleryRepository(app).clearDraft(it);throw java.io.IOException("Process stopped")})
        assertTrue(runCatching {replacement.replace(task)}.isFailure)
        assertArrayEquals(before,provider.file.readBytes());assertEquals(task.photo,GalleryRepository(app).loadRecipe("original"))
    }
    @Test fun interruptedOverwriteOfAFileDeletedMeanwhileBringsTheOriginalBackAsNewFile()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        // Schreiben und Zurückschreiben scheitern: wie ein Prozessende mitten im Ersetzen
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        assertTrue(SafeReplacement(app).phase(task.id)=="WRITING")
        provider.deleted=true
        var noAccess:Boolean?=null
        SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id) {noAccess=it}
        assertEquals(false,noAccess)
        assertFalse(SafeReplacement(app).phase(task.id)=="WRITING")
        val values=provider.inserted.single()
        assertEquals("Pictures/Gimbo Galerie",values.getAsString(android.provider.MediaStore.MediaColumns.RELATIVE_PATH))
        assertTrue(values.getAsString(android.provider.MediaStore.MediaColumns.DISPLAY_NAME).startsWith("original-"))
        assertArrayEquals(before,provider.created.values.single().readBytes())
        // Ein zweiter Aufruf legt keine weitere Kopie an, und das Fortsetzen endet mit klarer Meldung statt endlos zu scheitern
        SafeReplacement(app).recover(task.id);assertEquals(1,provider.inserted.size)
        val resumed=runCatching {SafeReplacement(app).replace(task)}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure
        assertEquals(de.luma.gallery.R.string.overwrite_restored_as_copy,resumed.messageRes);assertEquals(1,provider.inserted.size)
    }
    // Ohne Schreibrecht (Freigabe nach Neustart weg): scheitern, bevor Projekte umgeleitet werden oder das Journal „WRITING“ sagt
    @Test fun withoutWriteAccessNothingIsRedirectedOrMarkedAsWriting()=runBlocking {
        val recipe=VideoRecipe(0,5000,overlays=listOf(VideoOverlay("overlay",imageUri=task.items.single().uri.toString(),startMs=0,endMs=1000)))
        app.getSharedPreferences("luma",0).edit().putString("videoRecipe:other",RecipeJson.video(recipe)).commit()
        val sources=File(app.filesDir,"luma-project-sources")
        try {
            val before=provider.file.readBytes();provider.denyWrites=true
            assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
            assertTrue(sources.list().isNullOrEmpty())
            assertFalse(SafeReplacement(app).phase(task.id)=="WRITING")
            assertArrayEquals(before,provider.file.readBytes())
        } finally {app.getSharedPreferences("luma",0).edit().clear().commit();sources.deleteRecursively()}
    }
    // Nach einem Neustart fehlt das Schreibrecht: Fortsetzen scheitert, Verwerfen bringt das Original als Kopie zurück statt festzuhängen
    @Test fun discardingWithoutWriteAccessStillBringsTheOriginalBack()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        provider.denyWrites=true
        assertTrue(runCatching {SafeReplacement(app).recover(task.id)}.isFailure)
        // Die Meldung muss sagen, dass die unvollständige Datei noch da ist, nicht dass sie gelöscht wurde
        var noAccess:Boolean?=null
        assertNotNull(SafeReplacement(app).recover(task.id,force=true) {noAccess=it})
        assertEquals(true,noAccess)
        assertArrayEquals(before,provider.created.values.single().readBytes())
        assertFalse(SafeReplacement(app).phase(task.id)=="WRITING")
    }
    // Unlesbarer Auftrag: Verwerfen darf die Sicherung des Originals weder vergessen noch ungenutzt liegen lassen
    @Test fun discardingAnUnreadableExportRestoresAndRemovesEveryBackup()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        ExportController.remove(app);ExportController.update(ExportSnapshot(interrupted=true))
        try {ExportController.discard(app)} finally {ExportController.update(ExportSnapshot())}
        assertArrayEquals(before,provider.file.readBytes())
        assertFalse(File(app.filesDir,"luma-replacement-${task.id}").exists())
    }
    // Fortgesetzt und sofort abgebrochen: die Sicherung des halb geschriebenen Originals geht nie ungenutzt verloren
    @Test fun cancellingRightAfterResumingNeverDropsTheOnlyIntactOriginal() {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {runBlocking {SafeReplacement(app).replace(task)}}.isFailure)
        provider.file.writeBytes(byteArrayOf(1));runBlocking {ExportController.write(app,task)};ExportController.update(ExportSnapshot(interrupted=true))
        val service=org.robolectric.Robolectric.buildService(de.luma.gallery.ExportService::class.java).create()
        try {
            service.get().onStartCommand(android.content.Intent().setAction(de.luma.gallery.ExportService.START),0,1)
            service.get().onStartCommand(android.content.Intent().setAction(de.luma.gallery.ExportService.CANCEL),0,2)
            val end=System.currentTimeMillis()+20_000
            while(ExportController.state.value.let {it.running || it.event==0L} && System.currentTimeMillis()<end) {org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();Thread.sleep(20)}
            val restored=provider.file.readBytes().contentEquals(before)
            assertTrue(restored || runBlocking {SafeReplacement(app).phase(task.id)}=="WRITING" && runBlocking {ExportController.read(app)}!=null)
        } finally {service.destroy();ExportController.remove(app);ExportController.update(ExportSnapshot())}
    }
    // Sicherung beschädigt (Prüfsumme passt nicht): Wiederherstellen scheitert, die Sicherung bleibt für einen weiteren Versuch liegen
    @Test fun aFailedRecoveryOfAnUnreadableExportKeepsTheBackup()=runBlocking {
        provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        val dir=File(app.filesDir,"luma-replacement-${task.id}")
        dir.listFiles {f->f.name.startsWith("original.")}!!.single().appendBytes(byteArrayOf(1))
        assertTrue(runCatching {SafeReplacement(app).recoverAll()}.isFailure)
        assertTrue(dir.exists())
    }
    // BMP, GIF, DNG lassen sich auf Geräten nicht in Ausschnitten lesen (Robolectric kann es): ab 8192 trotzdem exportieren, solange das Bild in den Speicher passt
    @Test fun aLargeExportOfAFormatWithoutRegionDecodingFallsBackToTheWholeImage()=runBlocking {
        val width=4;val height=2;val row=(width*3+3)/4*4;val data=row*height
        val bmp=java.nio.ByteBuffer.allocate(54+data).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            put('B'.code.toByte());put('M'.code.toByte());putInt(54+data);putInt(0);putInt(54)
            putInt(40);putInt(width);putInt(height);putShort(1);putShort(24);putInt(0);putInt(data);putInt(2835);putInt(2835);putInt(0);putInt(0)
            repeat(height) {repeat(width) {put(255.toByte());put(0);put(0)};repeat(row-width*3) {put(0)}}
        }.array()
        provider.file.writeBytes(bmp)
        val item=task.items.single().copy(name="original.bmp",size=bmp.size.toLong())
        val uri=GalleryRepository(app,null) {null}.exportPhoto(item,PhotoRecipe(),PhotoExportOptions(PhotoFormat.PNG,8192))
        assertTrue(provider.created.getValue(uri.path!!).length()>0)
    }
    // Unlesbarer Auftrag und kein Schreibrecht: die Meldung sagt, dass die unvollständige Datei noch da ist
    @Test fun discardingAnUnreadableExportWithoutWriteAccessSaysTheFileIsStillThere()=runBlocking {
        provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        provider.denyWrites=true
        ExportController.remove(app);ExportController.update(ExportSnapshot(interrupted=true))
        val message=try {ExportController.discard(app)} finally {ExportController.update(ExportSnapshot())}
        assertEquals(de.luma.gallery.R.string.overwrite_restored_without_access,message)
    }
    @Test fun interruptedOverwriteOnAnEjectedCardWaitsInsteadOfCreatingACopy()=runBlocking {
        provider.volume="1234-abcd";provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        // Karte ausgeworfen: MediaStore blendet die Datei aus, sie ist aber nicht gelöscht
        provider.deleted=true
        assertTrue(runCatching {SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id)}.isFailure)
        assertTrue(SafeReplacement(app).phase(task.id)=="WRITING");assertTrue(provider.inserted.isEmpty())
        // Ausdrücklich verworfen (Karte kommt nie wieder): das Original nicht unsichtbar liegen lassen
        SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id,force=true)
        assertFalse(SafeReplacement(app).phase(task.id)=="WRITING");assertEquals(1,provider.inserted.size)
    }
    @Test fun overwriteOfAFileDeletedDuringTheWriteSaysTheOriginalCameBackAsCopy()=runBlocking {
        provider.deleteOnWrite=true
        val error=runCatching {SafeReplacement(app,mountedVolumes={setOf("external_primary")}).replace(task)}.exceptionOrNull()
        assertEquals(de.luma.gallery.R.string.overwrite_restored_as_copy,(error as de.luma.gallery.localization.ResourceFailure).messageRes)
        assertEquals(1,provider.inserted.size)
    }
    @Test fun interruptedOverwriteOnUnknownStorageWaitsInsteadOfCreatingACopy()=runBlocking {
        // Journal ohne Speicherangabe (vor 2.31 oder Abfrage gescheitert): wie bei ausgeworfener Karte warten
        provider.volume=null;provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        provider.deleted=true
        assertTrue(runCatching {SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id)}.isFailure)
        assertTrue(provider.inserted.isEmpty())
        SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id,force=true)
        assertEquals(1,provider.inserted.size)
    }
    class WritableProvider:ContentProvider() {
        lateinit var file:File;var onRead:(()->Unit)?=null;var onProbe:(()->Unit)?=null;var writes=0;var failNextWrite=false;var failWrites=0;var deleted=false;var deleteOnWrite=false;var denyWrites=false;var volume:String?="external_primary"
        val inserted=mutableListOf<ContentValues>();val created=linkedMapOf<String,File>()
        override fun onCreate()=true
        var mime="image/jpeg"
        override fun getType(uri:Uri)=mime
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
            created[uri.path]?.let {return ParcelFileDescriptor.open(it,if(mode.contains('w')) ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE else ParcelFileDescriptor.MODE_READ_ONLY)}
            if(deleted) throw java.io.FileNotFoundException(uri.toString())
            if(denyWrites && mode.contains('w')) throw SecurityException("No write access")
            // Nur Probe auf Schreibrecht, schreibt nichts
            if(mode=="rw") onProbe?.invoke()
            if(mode=="rw") return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_WRITE)
            if(!mode.contains('w')) onRead?.invoke()
            if(mode.contains('w')) {
                writes++
                if(deleteOnWrite) {deleteOnWrite=false;deleted=true;throw java.io.IOException("Deleted elsewhere")}
                if(failNextWrite || failWrites>0) {failNextWrite=false;failWrites--;file.writeBytes(byteArrayOf(0));throw java.io.IOException("Write interrupted")}
            }
            return ParcelFileDescriptor.open(file,if(mode.contains('w')) ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE else ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun query(uri:Uri,projection:Array<out String>?,selection:String?,args:Array<out String>?,order:String?):Cursor=
            android.database.MatrixCursor(arrayOf("_id","is_pending","volume_name")).apply {
                if(uri.path=="/external/images/media/1" && !deleted) addRow(arrayOf<Any?>(1,0,volume))
                // Nachschlagen nach Name: schon angelegte Kopien gelten als fertig
                if(selection!=null) inserted.forEachIndexed {index,values->if(values.getAsString("_display_name")==args?.getOrNull(0) && values.getAsString("relative_path")+"/"==args.getOrNull(1)) addRow(arrayOf<Any>(100+index,0,"external_primary"))}
            }
        override fun insert(uri:Uri,values:ContentValues?):Uri {
            inserted+=ContentValues(values);val result=uri.buildUpon().appendPath((99+inserted.size).toString()).build()
            created[result.path!!]=File.createTempFile("replacement-copy-",".jpg",RuntimeEnvironment.getApplication().cacheDir);return result
        }
        override fun update(uri:Uri,values:ContentValues?,selection:String?,args:Array<out String>?)=if(uri.path in created) 1 else 0
        override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
    }
}
