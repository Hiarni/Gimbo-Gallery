package de.luma.gallery.data

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.content.ContextCompat
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

object DuplicateScanner {
    internal data class Visual(val hash:Long,val ratio:Float,val pixels:IntArray)
    fun originals(context:Context)=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_MEDIA_LOCATION)==PackageManager.PERMISSION_GRANTED
    suspend fun hash(context:Context,media:GalleryMedia,original:Boolean=originals(context)):Pair<String,Long> = withContext(Dispatchers.IO) {
        val print=(if(original) OriginalStreams.open(context,media.uri) else context.contentResolver.openInputStream(media.uri))?.use {hashWhileActive(it)} ?: error("Source unavailable")
        require(print.size>0)
        print.sha256 to print.size
    }
    internal interface Checkpoints {
        fun file(media:GalleryMedia,original:Boolean):Pair<Boolean,DuplicateFile?>
        fun saveFile(media:GalleryMedia,file:DuplicateFile?,original:Boolean)
        fun visual(media:GalleryMedia):Pair<Boolean,Visual?>
        /** Vor dem Dekodieren vormerken; „alone“: kein anderes Bild ist gleichzeitig in Arbeit. */
        fun begin(media:GalleryMedia,alone:Boolean)
        fun saveVisual(media:GalleryMedia,visual:Visual?)
        /** Vormerkung ohne Ergebnis zurücknehmen. */
        fun release(media:GalleryMedia)
        /** URIs der Bilder, die beim letzten Absturz gerade in Arbeit waren. */
        fun suspects():Set<String>
    }
    /** Dateien, deren Inhalt nicht mehr zum Prüfwert passt. */
    internal class ChangedException(val media:List<GalleryMedia>):Exception()
    // Ohne Fotozugriff oder ohne Speicherkarte scheitert jedes Lesen: das sagt nichts über die Fotos und darf nicht als Ergebnis gelten
    private fun requireSource(context:Context,media:GalleryMedia) {
        if(media.uri.authority!=android.provider.MediaStore.AUTHORITY) return
        val volume=media.folder.substringBefore('/',"")
        val mounted=volume.isEmpty() || runCatching {android.provider.MediaStore.getExternalVolumeNames(context)}.getOrNull()?.contains(volume)!=false
        de.luma.gallery.localization.requireMessage(de.luma.gallery.ui.PermissionSetup.anyMedia(context) && mounted,de.luma.gallery.R.string.duplicates_source_missing)
    }
    private class Entry(val media:GalleryMedia,var file:DuplicateFile?)
    private fun workers(context:Context):Int {
        val cores=Runtime.getRuntime().availableProcessors()
        return if(context.getSystemService(ActivityManager::class.java)?.isLowRamDevice==true) minOf(2,cores) else cores.coerceIn(1,4)
    }
    // Ergebnis in der Reihenfolge der Eingabe. „async“ statt „launch“: ein Abbruch aus „done“ soll die ganze Suche beenden, nicht nur einen Helfer
    private suspend fun <T,R> inParallel(items:List<T>,workers:Int,done:(Int)->Unit={},work:suspend (T)->R):List<R> = coroutineScope {
        val results=arrayOfNulls<Any?>(items.size);val next=AtomicInteger();var finished=0;val lock=Any()
        List(minOf(workers,items.size)) {async(Dispatchers.IO) {
            while(true) {
                val index=next.getAndIncrement();if(index>=items.size) break
                ensureActive();results[index]=work(items[index])
                synchronized(lock) {ensureActive();done(++finished)}
            }
        }}.awaitAll()
        @Suppress("UNCHECKED_CAST") (results.asList() as List<R>)
    }
    internal suspend fun scan(context:Context,media:List<GalleryMedia>,similar:Boolean,checkpoints:Checkpoints?=null,progress:(Boolean,Int,Int)->Unit):DuplicateReport=withContext(Dispatchers.IO) {
        val original=originals(context);val workers=workers(context)
        val entries=media.filter {!it.isVideo}.distinctBy {it.uri}.map {Entry(it,null)}
        var unavailable=0
        suspend fun read(item:GalleryMedia):DuplicateFile? {
            val cached=checkpoints?.file(item,original)
            if(cached?.first==true) return cached.second
            val checked=try {val (digest,size)=hash(context,item,original);DuplicateFile(item,digest,size)}
            catch(e:Exception) {if(e is CancellationException) throw e;requireSource(context,item);null}
            checkpoints?.saveFile(item,checked,original)
            return checked
        }
        // Gleicher Inhalt heißt gleiche Größe: Fotos mit einmaliger bekannter Größe muss man dafür nicht lesen
        val sizes=entries.groupingBy {it.media.size}.eachCount()
        val (single,candidates)=entries.partition {it.media.size>0 && sizes[it.media.size]==1}
        inParallel(candidates,workers,{progress(false,it,candidates.size)}) {read(it.media)}.forEachIndexed {index,file->candidates[index].file=file;if(file==null) unavailable++}
        val unread=unavailable
        val alone=single.toHashSet()
        val families=entries.filter {it in alone || it.file!=null}.groupBy {it.file?.sha256 ?: it.media.uri.toString()}.values.sortedByDescending {it.first().file?.bytes ?: it.first().media.size}
        val groups=mutableListOf<MutableList<Entry>>()
        if(similar) {
            fun visual(item:GalleryMedia,alone:Boolean):Visual? {
                val cached=checkpoints?.visual(item)
                if(cached?.first==true) return cached.second
                // Ein Absturz im nativen Decoder beendet den Prozess ohne Ausnahme: was gerade in Arbeit ist, muss vorher feststehen
                checkpoints?.begin(item,alone)
                val checked=try {
                    val image=PhotoEngine.decode(context,item.uri,96)
                    try {fingerprint(image)} finally {image.recycle()}
                } catch(_:Exception) {
                    try {requireSource(context,item)} catch(e:Exception) {checkpoints?.release(item);throw e}
                    null
                }
                checkpoints?.saveVisual(item,checked)
                return checked
            }
            // Verdächtige nach einem Absturz einzeln: nur das Bild, das allein wieder abstürzt, wird übersprungen, nicht seine Nachbarn
            val suspects=checkpoints?.suspects().orEmpty()
            if(suspects.isNotEmpty()) families.forEach {family->ensureActive();family.first().media.let {if(it.uri.toString() in suspects) visual(it,true)}}
            val visuals=inParallel(families,workers,{progress(true,it,families.size)}) {visual(it.first().media,false)}
            // Erste Bilder der bisherigen Gruppen; der Vergleich zweier Prüfwerte kostet fast nichts, ein Suchbaum war bei diesem Radius langsamer
            val hashes=LongArray(families.size);val heads=ArrayList<Pair<Visual,Int>>()
            families.forEachIndexed {index,family->
                ensureActive()
                val own=visuals[index]
                if(own==null) unavailable+=family.size
                var match=-1
                if(own!=null) for(k in heads.indices) if(java.lang.Long.bitCount(hashes[k] xor own.hash)<=RADIUS && looksSimilar(own,heads[k].first)) {match=heads[k].second;break}
                if(match>=0) groups[match].addAll(family)
                else {if(own!=null) {hashes[heads.size]=own.hash;heads+=own to groups.size};groups+=family.toMutableList()}
            }
            // Vor dem Löschen wird der Inhalt noch einmal verglichen: dafür braucht jedes Mitglied einer Gruppe seinen Prüfwert
            val missing=groups.filter {it.size>=2}.flatten().filter {it.file==null}
            inParallel(missing,workers,{progress(true,families.size+it,families.size+missing.size)}) {read(it.media)}.forEachIndexed {index,file->missing[index].file=file}
            groups.filter {it.size>=2}.forEach {group->unavailable+=group.count {it.file==null};group.removeAll {it.file==null}}
        } else families.forEach {groups+=it.toMutableList()}
        val result=groups.filter {it.size>=2}.mapNotNull {group->
            ensureActive()
            val sorted=separateFiles(group.mapNotNull {it.file}) {identity(context,it.media)}.sortedWith(compareByDescending<DuplicateFile> {it.bytes}.thenBy {it.media.timestamp}.thenBy {it.media.id})
            if(sorted.size<2) null else DuplicateGroup(sorted.first().media.id,if(sorted.map {it.sha256}.distinct().size==1) DuplicateKind.EXACT else DuplicateKind.SIMILAR,sorted)
        }.sortedWith(compareBy<DuplicateGroup> {it.kind}.thenByDescending {it.files.size})
        DuplicateReport(result,entries.size-unread,unavailable,original)
    }
    // Zwei Einträge der Mediathek können auf dieselbe Datei zeigen: „eine Kopie“ zu löschen nähme dann das einzige Exemplar
    private fun identity(context:Context,media:GalleryMedia):Pair<Long,Long>? = try {
        context.contentResolver.openFileDescriptor(media.uri,"r")?.use {source->android.system.Os.fstat(source.fileDescriptor).let {it.st_dev to it.st_ino}}?.takeIf {it.second!=0L}
    } catch(_:Exception) {null}
    internal fun separateFiles(files:List<DuplicateFile>,identity:(DuplicateFile)->Pair<Long,Long>?):List<DuplicateFile> {
        val seen=HashSet<Pair<Long,Long>>()
        return files.groupBy {it.sha256}.values.flatMap {same->if(same.size<2) same else same.filter {file->
            identity(file)?.let(seen::add) ?: true
        }}
    }
    suspend fun verify(context:Context,report:DuplicateReport,ids:Set<String>,identity:(DuplicateFile)->Pair<Long,Long>?={identity(context,it.media)}):List<GalleryMedia> = withContext(Dispatchers.IO) {
        val selected=report.safeSelection(ids)
        // Eine Kopie im Papierkorb bleibt lesbar, läuft aber ab: behalten zählt nur, was außerhalb liegt
        val repository=GalleryRepository(context)
        val changed=java.util.Collections.synchronizedList(mutableListOf<GalleryMedia>())
        suspend fun unchanged(file:DuplicateFile)=(hash(context,file.media,report.original).first==file.sha256).also {if(!it) changed+=file.media}
        val touched=report.groups.filter {group->group.files.any {it.media.id in ids}}
        val whole=inParallel(selected,workers(context)) {unchanged(it)}.all {it}
        // Inzwischen anderswo gelöscht: dann zählt das nächste noch vorhandene Exemplar der Gruppe
        val kept=inParallel(touched,workers(context)) {group->
            // Zwei Einträge auf dieselbe Datei sind keine zwei Exemplare
            val leaving=group.files.filter {it.media.id in ids}.mapNotNull(identity).toSet()
            group.files.filter {it.media.id !in ids}.any {file->
            try {!repository.isTrashed(file.media) && identity(file).let {it==null || it !in leaving} && unchanged(file)} catch(e:Exception) {if(e is CancellationException) throw e;false}
        }}.all {it}
        if(changed.isNotEmpty() && !(whole && kept)) throw ChangedException(changed.toList())
        require(whole && kept)
        selected.map {it.media}
    }
    // Perceptual hash (DCT of a 32×32 grey image) plus a 9×8 colour thumbnail; both are box-averaged so small previews do not alias.
    private val cosines=Array(8) {k->DoubleArray(32) {n->cos((2*n+1)*k*PI/64)}}
    private fun light(color:Int)=((color ushr 16 and 255)*299+(color ushr 8 and 255)*587+(color and 255)*114)/1000
    internal fun fingerprint(image:Bitmap):Visual {
        val w=image.width;val h=image.height;val source=IntArray(w*h);image.getPixels(source,0,w,0,0,w,h)
        fun box(tw:Int,th:Int)=IntArray(tw*th) {i->
            val x0=i%tw*w/tw;val x1=maxOf(x0+1,(i%tw+1)*w/tw);val y0=i/tw*h/th;val y1=maxOf(y0+1,(i/tw+1)*h/th)
            var r=0L;var g=0L;var b=0L
            for(y in y0 until y1) for(x in x0 until x1) {val c=source[y*w+x];r+=c ushr 16 and 255;g+=c ushr 8 and 255;b+=c and 255}
            val n=(x1-x0)*(y1-y0);(0xFF shl 24) or ((r/n).toInt() shl 16) or ((g/n).toInt() shl 8) or (b/n).toInt()
        }
        val grey=box(32,32).map {light(it).toDouble()}
        val dct=DoubleArray(64) {i->val u=i%8;val v=i/8;var sum=0.0;for(y in 0..31) for(x in 0..31) sum+=grey[y*32+x]*cosines[u][x]*cosines[v][y];sum}
        val median=dct.drop(1).sorted().let {(it[31]+it[32])/2}
        var hash=0L
        for(i in 1 until 64) if(dct[i]>median+1.0) hash=hash or (1L shl i)
        return Visual(hash,w.toFloat()/h,box(9,8))
    }
    internal const val RADIUS=8
    internal fun looksSimilar(a:Visual,b:Visual):Boolean {
        if(abs(a.ratio/b.ratio-1)>.03f || java.lang.Long.bitCount(a.hash xor b.hash)>RADIUS) return false
        var error=0.0
        a.pixels.indices.forEach {i->
            for(shift in listOf(0,8,16)) {val delta=(a.pixels[i] ushr shift and 255)-(b.pixels[i] ushr shift and 255);error+=delta*delta}
        }
        return sqrt(error/(a.pixels.size*3))<=20
    }
}
