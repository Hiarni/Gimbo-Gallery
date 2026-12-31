package de.luma.gallery.data

import android.graphics.*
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
@Config(sdk=[29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuplicateScannerTest {
    private lateinit var folder:File
    private lateinit var files:List<File>
    private lateinit var media:List<GalleryMedia>
    @Before fun sources() {
        folder=File(RuntimeEnvironment.getApplication().cacheDir,"duplicate-test").apply {mkdirs()}
        val bitmap=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {drawColor(Color.BLUE);drawRect(4f,4f,32f,60f,Paint().apply {color=Color.RED});drawRect(32f,24f,60f,40f,Paint().apply {color=Color.YELLOW})}
        val first=File(folder,"a.png");first.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val copy=File(folder,"b.png").apply {writeBytes(first.readBytes())}
        val jpeg=File(folder,"c.jpg");jpeg.outputStream().use {bitmap.compress(Bitmap.CompressFormat.JPEG,95,it)}
        bitmap.eraseColor(Color.GREEN)
        val different=File(folder,"d.png");different.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        files=listOf(first,copy,jpeg,different)
        media=files.map {GalleryMedia(it.name,Uri.fromFile(it),it.name,"Camera",0,size=it.length())}
        TestPlatform.warmNativeGraphics()
    }
    @After fun cleanup() {folder.deleteRecursively()}
    @Test fun exactScanUsesFileContentsAndDeduplicatesRepeatedSourceUris():Unit=runBlocking {
        val report=DuplicateScanner.scan(RuntimeEnvironment.getApplication(),media+media.first(),false) {_,_,_->}
        assertEquals(4,report.checked);assertEquals(1,report.groups.size);assertEquals(DuplicateKind.EXACT,report.groups.single().kind)
        assertEquals(setOf("a.png","b.png"),report.groups.single().files.map {it.media.id}.toSet())
        assertEquals(listOf("b.png"),report.exactExtras().map {it.media.id})
        val unread=GalleryMedia("gone.png",Uri.fromFile(File(folder,"gone.png")),"gone.png","Camera",0,size=1)
        val skipped=DuplicateScanner.scan(RuntimeEnvironment.getApplication(),media+unread,false) {_,_,_->}
        assertEquals(5,skipped.checked);assertEquals(0,skipped.unavailable)
    }
    @Test fun visualScanFindsEncodedVariantsAndKeepsUnrelatedColorsSeparate():Unit=runBlocking {
        val report=DuplicateScanner.scan(RuntimeEnvironment.getApplication(),media,true) {_,_,_->}
        assertEquals(1,report.groups.size)
        val source=PhotoEngine.decode(RuntimeEnvironment.getApplication(),media[0].uri,96)
        val variant=PhotoEngine.decode(RuntimeEnvironment.getApplication(),media[2].uri,96)
        val a=DuplicateScanner.fingerprint(source);val b=DuplicateScanner.fingerprint(variant)
        source.recycle();variant.recycle()
        assertTrue("Encoded variant should match; difference hash distance ${java.lang.Long.bitCount(a.hash xor b.hash)}",DuplicateScanner.looksSimilar(a,b))
        assertEquals(DuplicateKind.SIMILAR,report.groups.single().kind)
        assertEquals(setOf("a.png","b.png","c.jpg"),report.groups.single().files.map {it.media.id}.toSet())
        assertTrue(report.exactExtras().isEmpty())
    }
    @Test fun verificationRejectsAllCopiesAndChangedOrMissingKeepers():Unit=runBlocking {
        val context=RuntimeEnvironment.getApplication()
        val report=DuplicateScanner.scan(context,media,false) {_,_,_->}
        assertTrue(runCatching {report.safeSelection(setOf("a.png","b.png"))}.isFailure)
        assertEquals(listOf(media[1]),DuplicateScanner.verify(context,report,setOf("b.png")))
        files[1].appendBytes(byteArrayOf(42))
        assertTrue(runCatching {DuplicateScanner.verify(context,report,setOf("b.png"))}.isFailure)
        files[1].writeBytes(files[0].readBytes());files[0].delete()
        assertTrue(runCatching {DuplicateScanner.verify(context,report,setOf("b.png"))}.isFailure)
        assertTrue(files[1].exists())
    }
    // Kopie A landet während der Suche im Papierkorb: B ist dann die letzte lebende Kopie
    @Test @Config(sdk=[35]) fun aCopyInTheTrashNeverCountsAsTheKeptOne():Unit=runBlocking {
        val context=RuntimeEnvironment.getApplication();val trashed=mutableSetOf("1");var missing:String?=null;var changed:String?=null
        val provider=object:android.content.ContentProvider() {
            override fun onCreate()=true
            override fun query(uri:Uri,projection:Array<out String>?,args:android.os.Bundle?,signal:android.os.CancellationSignal?)=
                android.database.MatrixCursor(projection!!).apply {addRow(arrayOf(if(uri.lastPathSegment in trashed) 1 else 0))}
            override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?)=query(uri,projection,null,null)
            override fun openFile(uri:Uri,mode:String)=if(uri.lastPathSegment==missing) throw java.io.FileNotFoundException() else android.os.ParcelFileDescriptor.open(files[if(uri.lastPathSegment==changed) 2 else 0],android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            override fun getType(uri:Uri):String?=null
            override fun insert(uri:Uri,values:android.content.ContentValues?):Uri?=null
            override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?)=0
            override fun update(uri:Uri,values:android.content.ContentValues?,selection:String?,selectionArgs:Array<out String>?)=0
        }
        provider.attachInfo(context,android.content.pm.ProviderInfo().apply {authority="media";exported=true})
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("media",provider)
        val copies=(1..3).map {GalleryMedia("$it",Uri.parse("content://media/external/images/media/$it"),"$it.png","Camera",0,size=files[0].length())}
        val pair=DuplicateScanner.scan(context,copies.take(2),false) {_,_,_->}
        assertEquals(setOf("1","2"),pair.groups.single().files.map {it.media.id}.toSet())
        assertTrue(runCatching {DuplicateScanner.verify(context,pair,setOf("2"))}.isFailure)
        // Liegt noch eine dritte Kopie außerhalb, darf die zweite weg
        val three=DuplicateScanner.scan(context,copies,false) {_,_,_->}
        assertEquals(listOf(copies[1]),DuplicateScanner.verify(context,three,setOf("2")))
        trashed.clear();assertEquals(listOf(copies[1]),DuplicateScanner.verify(context,pair,setOf("2")))
        // Zwei Einträge der Mediathek auf dieselbe Datei: das wäre das einzige Exemplar
        assertTrue(runCatching {DuplicateScanner.verify(context,pair,setOf("2")) {1L to 7L}}.isFailure)
        // Die erste behaltene Kopie ist anderswo gelöscht, eine weitere passt noch
        missing="1";assertEquals(listOf(copies[2]),DuplicateScanner.verify(context,three,setOf("3")))
        assertTrue(runCatching {DuplicateScanner.verify(context,pair,setOf("2"))}.isFailure)
        missing=null
        // Nur die geänderte Datei wird genannt, damit nur ihr Prüfwert verfällt
        changed="2"
        assertEquals(listOf(copies[1]),(runCatching {DuplicateScanner.verify(context,pair,setOf("2"))}.exceptionOrNull() as DuplicateScanner.ChangedException).media)
        changed=null
        // Ohne Fotozugriff scheitert jedes Lesen: die Suche hält an, statt lauter unlesbare Fotos als Ergebnis zu speichern
        missing="1";assertEquals(de.luma.gallery.R.string.duplicates_source_missing,(runCatching {DuplicateScanner.scan(context,copies,false) {_,_,_->}}.exceptionOrNull() as de.luma.gallery.localization.ResourceFailure).messageRes)
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.READ_MEDIA_IMAGES)
        assertEquals(1,DuplicateScanner.scan(context,copies,false) {_,_,_->}.unavailable)
        val onCard=copies.map {it.copy(folder="1234-abcd/DCIM/")}
        assertTrue(runCatching {DuplicateScanner.scan(context,onCard,false) {_,_,_->}}.isFailure)
    }
    @Test fun undecodablePreviewsAreCountedPerFileAndTheHashModeIsRecorded():Unit=runBlocking {
        val context=RuntimeEnvironment.getApplication()
        val broken=listOf("x.png","y.png").map {File(folder,it).apply {writeBytes("not an image".toByteArray())}}
        val all=media+broken.map {GalleryMedia(it.name,Uri.fromFile(it),it.name,"Camera",0,size=it.length())}
        val report=DuplicateScanner.scan(context,all,true) {_,_,_->}
        assertEquals(6,report.checked);assertEquals(2,report.unavailable);assertFalse(report.original)
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.ACCESS_MEDIA_LOCATION)
        val original=DuplicateScanner.scan(context,media,false) {_,_,_->}
        assertTrue(original.original);assertEquals(listOf(media[1]),DuplicateScanner.verify(context,original,setOf("b.png")))
    }
    @Test fun sameDifferenceHashDoesNotMakeDifferentSolidColorsSimilar() {
        val red=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.RED)}
        val blue=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.BLUE)}
        val a=DuplicateScanner.fingerprint(red);val b=DuplicateScanner.fingerprint(blue)
        assertEquals(a.hash,b.hash);assertFalse(DuplicateScanner.looksSimilar(a,b));red.recycle();blue.recycle()
    }
    private fun scene(sun:Float,hill:Float,tree:Float?):Bitmap=Bitmap.createBitmap(96,72,Bitmap.Config.ARGB_8888).apply {
        val canvas=Canvas(this)
        canvas.drawPaint(Paint().apply {shader=LinearGradient(0f,0f,0f,72f,Color.rgb(90,150,230),Color.rgb(200,225,250),Shader.TileMode.CLAMP)})
        canvas.drawCircle(sun,18f,8f,Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.rgb(255,220,90)})
        canvas.drawPath(Path().apply {moveTo(0f,72f);lineTo(0f,hill);quadTo(48f,hill-20f,96f,hill+6f);lineTo(96f,72f);close()},Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.rgb(70,140,70)})
        tree?.let {canvas.drawRect(it,30f,it+6f,60f,Paint().apply {color=Color.rgb(40,90,40)})}
    }
    @Test fun differentPhotosWithTheSamePaletteAreNotSimilarButRecompressedCopiesAre() {
        val scenes=listOf(scene(20f,50f,null),scene(76f,50f,null),scene(48f,40f,null),scene(20f,56f,70f),scene(76f,44f,20f))
        val prints=scenes.map {DuplicateScanner.fingerprint(it)}
        for(i in prints.indices) for(j in i+1 until prints.size)
            assertFalse("Scenes $i and $j must not look similar (distance ${java.lang.Long.bitCount(prints[i].hash xor prints[j].hash)})",DuplicateScanner.looksSimilar(prints[i],prints[j]))
        val bytes=java.io.ByteArrayOutputStream().also {Bitmap.createScaledBitmap(scenes[0],64,48,true).compress(Bitmap.CompressFormat.JPEG,70,it)}.toByteArray()
        val copy=Bitmap.createScaledBitmap(BitmapFactory.decodeByteArray(bytes,0,bytes.size),96,72,true)
        assertTrue(DuplicateScanner.looksSimilar(prints[0],DuplicateScanner.fingerprint(copy)))
        scenes.forEach {it.recycle()};copy.recycle()
    }
    private fun screenshot(lines:List<Pair<Float,Float>>,dark:Boolean=false):Bitmap=Bitmap.createBitmap(45,96,Bitmap.Config.ARGB_8888).apply {
        val canvas=Canvas(this);canvas.drawColor(if(dark) Color.rgb(12,12,16) else Color.WHITE)
        canvas.drawRect(0f,0f,45f,8f,Paint().apply {color=Color.rgb(0,120,100)})
        lines.forEach {(y,width)->canvas.drawRect(4f,y,4f+width,y+2f,Paint().apply {color=if(dark) Color.rgb(200,200,200) else Color.DKGRAY})}
    }
    @Test fun differentScreenshotsAndNightPhotosAreNotSimilar() {
        val shots=listOf(
            screenshot(listOf(14f to 30f,22f to 20f,40f to 34f,60f to 12f)),
            screenshot(listOf(16f to 18f,30f to 36f,48f to 25f,70f to 30f,80f to 10f)),
            screenshot(listOf(20f to 36f,26f to 36f,32f to 36f,38f to 20f)),
            screenshot(listOf(50f to 30f,56f to 20f,62f to 34f,84f to 28f)),
            screenshot(listOf(14f to 30f,60f to 12f),dark=true),
            screenshot(listOf(40f to 30f,70f to 20f),dark=true))
        val prints=shots.map {DuplicateScanner.fingerprint(it)}
        for(i in prints.indices) for(j in i+1 until prints.size)
            assertFalse("Screenshots $i and $j must not look similar",DuplicateScanner.looksSimilar(prints[i],prints[j]))
        shots.forEach {it.recycle()}
    }
    @Test fun cancellationStopsReadingFurtherFilesWithoutChangingSources():Unit=runBlocking {
        var checked=0;var result:DuplicateReport?=null
        lateinit var job:Job
        job=launch {result=DuplicateScanner.scan(RuntimeEnvironment.getApplication(),media,true) {_,done,_->checked=done;job.cancel()}}
        job.join();assertNull(result);assertEquals(1,checked)
        assertTrue(files.all {it.exists()});assertArrayEquals(files[0].readBytes(),files[1].readBytes())
    }
    // Ein Absturz im nativen Decoder beendet den Prozess ohne Ausnahme: der Zwischenstand muss schon vor dem Dekodieren stehen
    @Test fun eachPreviewIsMarkedBeforeItIsDecoded():Unit=runBlocking {
        val log=java.util.Collections.synchronizedList(mutableListOf<String>())
        val checkpoints=object:DuplicateScanner.Checkpoints {
            override fun file(media:GalleryMedia,original:Boolean)=false to null
            override fun saveFile(media:GalleryMedia,file:DuplicateFile?,original:Boolean) {}
            override fun visual(media:GalleryMedia)=("fertig ${media.id}" in log) to null
            override fun begin(media:GalleryMedia,alone:Boolean) {log+=(if(alone) "allein" else "beginnt")+" ${media.id}"}
            override fun saveVisual(media:GalleryMedia,visual:DuplicateScanner.Visual?) {assertNotNull(visual);log+="fertig ${media.id}"}
            override fun release(media:GalleryMedia) {}
            override fun suspects()=setOf(this@DuplicateScannerTest.media[3].uri.toString())
        }
        DuplicateScanner.scan(RuntimeEnvironment.getApplication(),media,true,checkpoints) {_,_,_->}
        // Was beim letzten Absturz in Arbeit war, kommt zuerst und ganz allein
        assertEquals(listOf("allein d.png","fertig d.png"),log.take(2))
        listOf("a.png","c.jpg").forEach {assertTrue(log.toString(),log.indexOf("beginnt $it") in 0 until log.indexOf("fertig $it"))}
        assertEquals(6,log.size)
    }
    // Zwei Einträge der Mediathek für dieselbe Datei: das „Duplikat“ zu löschen nähme das einzige Exemplar
    @Test fun theSameFileUnderTwoEntriesIsNoDuplicate() {
        fun file(id:String,hash:String)=DuplicateFile(GalleryMedia(id,Uri.parse("content://media/$id"),"$id.jpg","Camera",0),hash,10)
        val files=listOf(file("a","1"),file("b","1"),file("c","1"),file("d","2"),file("e","1"))
        val inode=mapOf("a" to 7L,"b" to 7L,"c" to 8L,"d" to 7L)
        assertEquals(listOf("a","c","e","d"),DuplicateScanner.separateFiles(files) {file->inode[file.media.id]?.let {1L to it}}.map {it.media.id})
    }
    @Test fun theFavoriteThenTheBestPlacedCopyIsKept() {
        fun file(id:String,folder:String)=DuplicateFile(GalleryMedia(id,Uri.parse("content://media/$id"),"$id.jpg","Camera",0,folder="external_primary/$folder"),"same",10)
        val report=DuplicateReport(listOf(DuplicateGroup("g",DuplicateKind.EXACT,listOf(file("a","Download/"),file("b","WhatsApp/Media/WhatsApp Images/"),
            file("c","Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/")))),3,0)
        assertEquals(listOf("b","a"),report.exactExtras().map {it.media.id})
        assertEquals(listOf("c","b"),report.exactExtras(setOf("a")).map {it.media.id})
    }
    // Ein Chatfoto, das jemand in seinen Ordner „Urlaub“ gelegt hat, darf dort nicht vorgemerkt werden
    @Test fun aCopyFiledInAnOwnFolderStaysBeforeTheMessengerCopies() {
        fun file(id:String,folder:String)=DuplicateFile(GalleryMedia(id,Uri.parse("content://media/$id"),"$id.jpg","Camera",0,folder="external_primary/$folder"),"same",10)
        val chat=file("chat","Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/");val old=file("old","WhatsApp/Media/WhatsApp Images/");val own=file("own","Pictures/Urlaub/")
        fun extras(vararg files:DuplicateFile)=DuplicateReport(listOf(DuplicateGroup("g",DuplicateKind.EXACT,files.toList())),files.size,0).exactExtras().map {it.media.id}
        assertEquals(listOf("chat","old"),extras(old,chat,own))
        assertEquals(listOf("own"),extras(own,file("camera","DCIM/Camera/")))
        assertEquals(listOf("download"),extras(file("download","Download/"),old))
    }
    @Test fun timeSliceStartsWithTheFirstItemThatIsNotStoredYet() {
        var now=0L;val budget=SliceBudget(1000) {now}
        val stored=setOf("a.png","c.jpg")
        val saved=mutableListOf<String>()
        val checkpoints=object:DuplicateScanner.Checkpoints {
            override fun file(media:GalleryMedia,original:Boolean)=(media.id in stored) to null
            override fun saveFile(media:GalleryMedia,file:DuplicateFile?,original:Boolean) {saved+=media.id}
            override fun visual(media:GalleryMedia)=(media.id in stored) to null
            override fun begin(media:GalleryMedia,alone:Boolean) {}
            override fun saveVisual(media:GalleryMedia,visual:DuplicateScanner.Visual?) {saved+=media.id}
            override fun release(media:GalleryMedia) {}
            override fun suspects()=emptySet<String>()
        }.counting(budget)
        // Zwischenstände nachladen kostet Zeit, aber keine Scheibe
        checkpoints.file(media[0],false);checkpoints.visual(media[2]);now=5000
        assertFalse(budget.exceeded)
        checkpoints.file(media[1],false);now=5900;assertFalse(budget.exceeded)
        checkpoints.visual(media[3]);now=6001;assertTrue(budget.exceeded)
        checkpoints.saveFile(media[1],null,false);assertEquals(listOf("b.png"),saved)
    }
}
