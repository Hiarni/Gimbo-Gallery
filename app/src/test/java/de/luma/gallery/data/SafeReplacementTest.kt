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
        var why:SafeReplacement.Restored?=null
        SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id) {why=it}
        assertEquals(SafeReplacement.Restored.GONE,why)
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
        var why:SafeReplacement.Restored?=null
        assertNotNull(SafeReplacement(app).recover(task.id,force=true) {why=it})
        assertEquals(SafeReplacement.Restored.ACCESS,why)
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
        var why:SafeReplacement.Restored?=null
        SafeReplacement(app,mountedVolumes={setOf("external_primary")}).recover(task.id,force=true) {why=it}
        assertFalse(SafeReplacement(app).phase(task.id)=="WRITING");assertEquals(1,provider.inserted.size)
        // Die halbe Datei liegt noch auf der Karte: nicht „gelöscht“ melden
        assertEquals(SafeReplacement.Restored.CARD,why)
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
    private fun jpeg(color:Int)=java.io.ByteArrayOutputStream().also {out->Bitmap.createBitmap(30,30,Bitmap.Config.ARGB_8888).apply {eraseColor(color)}.compress(Bitmap.CompressFormat.JPEG,90,out)}.toByteArray()
    // In einem Projekt stehen die neueren Schritte in der Datenbank, nicht im Entwurf
    @Test fun aRetryFromAProjectNoticesLaterEditsButNotTheRedirectedAddress()=runBlocking {
        val database=androidx.room.Room.inMemoryDatabaseBuilder(app,ProjectDatabase::class.java).build()
        try {
            val projects=ProjectRepository(database);val source=task.items.single();val before=provider.file.readBytes()
            val id=projects.save(source,"Projekt",photo=task.photo)
            fun replacement()=SafeReplacement(app,mountedVolumes={setOf("external_primary")},database={database})
            suspend fun attempt()=runCatching {replacement().replace(task)}.exceptionOrNull().let {(it as? de.luma.gallery.localization.ResourceFailure)?.messageRes}
            task=task.copy(projectId=id);task=task.copy(draft=replacement().draftMark("original",id));assertEquals(task,ExportRequest.read(task.json()))
            provider.failWrites=2;assertNull(attempt());assertEquals("WRITING",replacement().phase(task.id))
            // Nur die Adresse geändert: kein neuer Stand
            val video=VideoRecipe(0,5000,overlays=listOf(VideoOverlay("o",imageUri="content://a/1",startMs=0,endMs=1000)));val protection=ProjectSourceProtection(app,database)
            assertEquals(protection.withoutAddresses(RecipeJson.video(video)),protection.withoutAddresses(RecipeJson.video(video.copy(overlays=video.overlays.map {it.copy(imageUri="content://b/2")}))))
            // Das Projekt zeigt seit dem Versuch auf die geschützte Kopie
            val moved=projects.find(id)!!.source;assertTrue(moved.uri.authority!!.endsWith(".project-sources"))
            projects.update(id,moved,photo=PhotoRecipe(quarterTurns=1,saturation=.5f))
            assertEquals(de.luma.gallery.R.string.overwrite_edit_changed,attempt());assertArrayEquals(before,provider.file.readBytes())
            // Projekt gelöscht: keine neueren Schritte mehr, Fortsetzen geht wieder
            projects.delete(id);assertNull(attempt());assertFalse(before.contentEquals(provider.file.readBytes()))
        } finally {database.close();File(app.filesDir,"luma-project-sources").deleteRecursively()}
    }
    // Das Umleiten allein ist keine Bearbeitung, auch wenn das Projekt dieselbe Datei noch einmal als Clip enthält
    @Test fun redirectingAProjectDoesNotLookLikeAnEdit()=runBlocking {
        val database=androidx.room.Room.inMemoryDatabaseBuilder(app,ProjectDatabase::class.java).build()
        try {
            val uri=Uri.parse("content://media/external/video/media/1");val source=GalleryMedia(uri.toString(),uri,"1.mp4","Test",0,true,4000)
            val projects=ProjectRepository(database);val recipe=VideoRecipe(0,4000,extraClips=listOf(VideoClip("c",source,0,4000)))
            val id=projects.save(source,"Film",video=recipe);val replacement=SafeReplacement(app,database={database});val before=replacement.draftMark(source.id,id)
            assertTrue(ProjectSourceProtection(app,database).protect(source,provider.file,java.util.UUID.randomUUID().toString()))
            val moved=projects.find(id)!!;assertNotEquals(uri,moved.video!!.extraClips.single().source.uri);assertEquals(before,replacement.draftMark(source.id,id))
            projects.update(id,moved.source,video=moved.video.copy(endMs=1000));assertNotEquals(before,replacement.draftMark(source.id,id))
        } finally {database.close();File(app.filesDir,"luma-project-sources").deleteRecursively()}
    }
    private suspend fun failure()=runCatching {SafeReplacement(app,mountedVolumes={setOf("external_primary")}).replace(task)}.exceptionOrNull().let {(it as? de.luma.gallery.localization.ResourceFailure)?.messageRes}
    // Nach dem Abbruch hat eine andere App die Datei bearbeitet und gespeichert: ihre Fassung bleibt, das Original kommt als neue Datei dazu
    @Test fun anInterruptedOverwriteNeverReplacesAVersionSavedElsewhereSince()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        val newer=jpeg(Color.RED);provider.file.writeBytes(newer)
        assertEquals(de.luma.gallery.R.string.overwrite_restored_newer,failure())
        assertArrayEquals(newer,provider.file.readBytes());assertArrayEquals(before,provider.created.values.single().readBytes())
        assertEquals(de.luma.gallery.R.string.overwrite_restored_newer,failure());assertEquals(1,provider.inserted.size)
    }
    // Standort-Freigabe nach dem Abbruch entzogen: Android gibt ein Foto mit Ort nicht mehr im Original heraus
    @Test fun withoutLocationAccessTheTaskSaysSoAndCanStillBeDiscarded()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        provider.sealed=true
        assertEquals(de.luma.gallery.R.string.overwrite_location_needed,failure());assertEquals("WRITING",SafeReplacement(app).phase(task.id))
        var why:SafeReplacement.Restored?=null
        assertNotNull(SafeReplacement(app).recover(task.id,force=true) {why=it})
        assertEquals(SafeReplacement.Restored.UNSEEN,why);assertArrayEquals(before,provider.created.values.single().readBytes());assertEquals("RESTORED",SafeReplacement(app).phase(task.id))
    }
    // Vor dem Ersetzen anderswo gelöscht: es gibt nichts fortzusetzen, der Auftrag endet
    @Test fun aFileDeletedBeforeItWasReplacedEndsTheTask()=runBlocking {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.READ_MEDIA_IMAGES)
        // Schon beim Anlegen der Sicherungskopie und nach dem Rechnen
        for(last in 1..2) {
        provider.deleted=false;SafeReplacement(app).cleanup(task.id)
        var reads=0;provider.onRead={if(++reads==last) {provider.deleted=true;if(last==1) throw java.io.IOException()}}
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure);provider.onRead=null
        // Karte gezogen: nur ausgeblendet, der Auftrag bleibt
        val pulled=runCatching {SafeReplacement(app,mountedVolumes={emptySet()}).replace(task)}.exceptionOrNull()
        assertFalse((pulled as? de.luma.gallery.localization.ResourceFailure)?.messageRes in SafeReplacement.finalFailures)
        val message=failure();assertEquals(de.luma.gallery.R.string.overwrite_source_missing,message);assertTrue(message in SafeReplacement.finalFailures)
        }
    }
    // Ein Bruchstück des Ergebnisses ist keine fremde Fassung, auch wenn der Kopf schon lesbar ist
    @Test fun aHalfWrittenResultIsStillReplacedByTheOriginal()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        val edited=File(app.filesDir,"luma-replacement-${task.id}").listFiles {f->f.name.startsWith("edited.")}!!.single().readBytes()
        provider.file.writeBytes(edited.copyOf(edited.size-20))
        assertNull(SafeReplacement(app).recover(task.id));assertArrayEquals(before,provider.file.readBytes());assertTrue(provider.inserted.isEmpty())
    }
    @Test fun resumingAfterTheFileWasDeletedBringsTheOriginalBackAtOnce()=runBlocking {
        val before=provider.file.readBytes();provider.failWrites=2
        assertTrue(runCatching {SafeReplacement(app).replace(task)}.isFailure)
        provider.deleted=true
        assertEquals(de.luma.gallery.R.string.overwrite_restored_as_copy,failure())
        assertArrayEquals(before,provider.created.values.single().readBytes())
    }
    // Nach dem Fehler weiter bearbeitet: weder das alte Rezept einbrennen noch den neuen Entwurf löschen
    @Test fun aRetryWithAnOldRecipeKeepsTheNewerDraftAndTheFile()=runBlocking {
        val repository=GalleryRepository(app);val before=provider.file.readBytes()
        repository.saveRecipe("original",task.photo!!);task=task.copy(draft=SafeReplacement(app).draftMark("original"))
        assertEquals(task,ExportRequest.read(task.json()))
        provider.failWrites=2;assertNull(failure());assertEquals("WRITING",SafeReplacement(app).phase(task.id))
        val next=PhotoRecipe(quarterTurns=1,saturation=.5f);repository.saveRecipe("original",next)
        assertEquals(de.luma.gallery.R.string.overwrite_edit_changed,failure())
        assertArrayEquals(before,provider.file.readBytes());assertEquals(next,repository.loadRecipe("original"))
        repository.clearDraft("original")
    }
    @Test fun aSourceChangedWhileRenderingEndsTheTaskWithAClearMessage()=runBlocking {
        val newer=jpeg(Color.GREEN);var reads=0
        provider.onRead={if(++reads==2) provider.file.writeBytes(newer)}
        val message=failure();provider.onRead=null
        assertEquals(de.luma.gallery.R.string.overwrite_source_changed,message);assertTrue(message in SafeReplacement.finalFailures)
        assertArrayEquals(newer,provider.file.readBytes())
    }
    // Ohne Zeitzone gälte für Android nach dem Überschreiben die Aufnahmezeit nicht mehr
    @Test fun aPhotoWithoutTimeZoneKeepsItsDate()=runBlocking {
        val exif=androidx.exifinterface.media.ExifInterface(provider.file.path)
        exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,"2019:07:14 15:20:00");exif.saveAttributes()
        provider.taken=java.time.Instant.parse("2019-07-14T13:20:00Z").toEpochMilli()
        SafeReplacement(app).replace(task)
        val after=androidx.exifinterface.media.ExifInterface(provider.file.path)
        assertEquals("2019:07:14 15:20:00",after.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("+02:00",after.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
        assertEquals("-03:30",SafeReplacement.zone("2019:07:14 15:20:00",java.time.Instant.parse("2019-07-14T18:50:01Z").toEpochMilli()))
        assertEquals("+00:00",SafeReplacement.zone("2019:07:14 15:20:00",java.time.Instant.parse("2019-07-14T15:20:00Z").toEpochMilli()))
        // Von Hand gesetztes Datum ohne Bezug zum EXIF: nichts erfinden
        assertNull(SafeReplacement.zone("2019:07:14 15:20:00",java.time.Instant.parse("2021-01-01T00:00:00Z").toEpochMilli()))
    }
    @Test fun anAnimatedPngIsNotReplacedByAStillImage()=runBlocking {
        val still=java.io.ByteArrayOutputStream().also {out->Bitmap.createBitmap(4,4,Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG,100,out)}.toByteArray()
        // Hinter den Kopf (8 Zeichen Kennung, 25 Zeichen IHDR) den Animationsblock setzen
        val control=java.nio.ByteBuffer.allocate(20).putInt(8).putInt(0x6163544c).putInt(2).putInt(0).putInt(0x799f8a60.toInt()).array()
        provider.file.writeBytes(still);assertFalse(SafeReplacement.animatedPng(provider.file))
        provider.file.writeBytes(still.copyOf(33)+control+still.copyOfRange(33,still.size));assertTrue(SafeReplacement.animatedPng(provider.file))
        provider.mime="image/png";task=task.copy(options=task.options.copy(format=PhotoFormat.PNG))
        assertEquals(de.luma.gallery.R.string.overwrite_full_quality_hint,failure());assertEquals(0,provider.writes)
    }
    // Ansichten, die nur nach der Adresse fragen, dürfen nach dem Überschreiben nicht das alte Bild zeigen
    @Test fun theOldPictureLeavesTheMemoryCache()=runBlocking {
        val cache=coil.Coil.imageLoader(app).memoryCache!!;val key=coil.memory.MemoryCache.Key(task.items.single().uri.toString())
        cache[key]=coil.memory.MemoryCache.Value(Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888))
        SafeReplacement(app).replace(task);assertNull(cache[key])
    }
    class WritableProvider:ContentProvider() {
        lateinit var file:File;var onRead:(()->Unit)?=null;var onProbe:(()->Unit)?=null;var writes=0;var failNextWrite=false;var failWrites=0;var deleted=false;var deleteOnWrite=false;var denyWrites=false;var volume:String?="external_primary"
        val inserted=mutableListOf<ContentValues>();val created=linkedMapOf<String,File>()
        override fun onCreate()=true
        var mime="image/jpeg"
        // Wie auf Geräten: eine gelöschte oder ausgeblendete Datei hat keinen Typ
        override fun getType(uri:Uri)=mime.takeIf {!deleted || uri.path in created}
        var taken:Long?=null;var sealed=false
        override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor {
            created[uri.path]?.let {return ParcelFileDescriptor.open(it,if(mode.contains('w')) ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_TRUNCATE else ParcelFileDescriptor.MODE_READ_ONLY)}
            if(deleted) throw java.io.FileNotFoundException(uri.toString())
            if(sealed && uri.path !in created && uri.getQueryParameter("requireOriginal")=="1") throw UnsupportedOperationException()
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
            android.database.MatrixCursor(arrayOf("_id","is_pending","volume_name","datetaken")).apply {
                if(uri.path=="/external/images/media/1" && !deleted) addRow(arrayOf<Any?>(1,0,volume,taken))
                // Nachschlagen nach Name: schon angelegte Kopien gelten als fertig
                if(selection!=null) inserted.forEachIndexed {index,values->if(values.getAsString("_display_name")==args?.getOrNull(0) && values.getAsString("relative_path")+"/"==args.getOrNull(1)) addRow(arrayOf<Any?>(100+index,0,"external_primary",null))}
            }
        override fun insert(uri:Uri,values:ContentValues?):Uri {
            inserted+=ContentValues(values);val result=uri.buildUpon().appendPath((99+inserted.size).toString()).build()
            created[result.path!!]=File.createTempFile("replacement-copy-",".jpg",RuntimeEnvironment.getApplication().cacheDir);return result
        }
        override fun update(uri:Uri,values:ContentValues?,selection:String?,args:Array<out String>?)=if(uri.path in created) 1 else 0
        override fun delete(uri:Uri,selection:String?,args:Array<out String>?)=0
    }
}
