package de.luma.gallery.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.content.ContextCompat
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import java.security.MessageDigest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

object DuplicateScanner {
    internal data class Visual(val hash:Long,val ratio:Float,val pixels:IntArray)
    fun originals(context:Context)=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_MEDIA_LOCATION)==PackageManager.PERMISSION_GRANTED
    suspend fun hash(context:Context,media:GalleryMedia,original:Boolean=originals(context)):Pair<String,Long> = withContext(Dispatchers.IO) {
        val digest=MessageDigest.getInstance("SHA-256");val buffer=ByteArray(64*1024);var size=0L
        (if(original) OriginalStreams.open(context,media.uri) else context.contentResolver.openInputStream(media.uri))?.use {input->
            while(true) {ensureActive();val count=input.read(buffer);if(count<0) break;if(count>0) {digest.update(buffer,0,count);size+=count}}
        } ?: error("Source unavailable")
        require(size>0)
        digest.digest().joinToString("") {"%02x".format(it.toInt() and 255)} to size
    }
    internal interface Checkpoints {
        fun file(media:GalleryMedia,original:Boolean):Pair<Boolean,DuplicateFile?>
        fun saveFile(media:GalleryMedia,file:DuplicateFile?,original:Boolean)
        fun visual(digest:String):Pair<Boolean,Visual?>
        fun saveVisual(digest:String,visual:Visual?)
    }
    suspend fun scan(context:Context,media:List<GalleryMedia>,similar:Boolean,progress:(Boolean,Int,Int)->Unit):DuplicateReport = scan(context,media,similar,null,progress)
    internal suspend fun scan(context:Context,media:List<GalleryMedia>,similar:Boolean,checkpoints:Checkpoints?,progress:(Boolean,Int,Int)->Unit):DuplicateReport=withContext(Dispatchers.IO) {
        val original=originals(context)
        val sources=media.filter {!it.isVideo}.distinctBy {it.uri}
        val files=mutableListOf<DuplicateFile>();var unavailable=0;var unique=0
        // Exakte Duplikate haben dieselbe Größe: Fotos mit einmaliger bekannter Größe muss man nicht lesen
        val sizes=sources.groupingBy {it.size}.eachCount()
        sources.forEachIndexed {index,item->
            ensureActive()
            if(!similar && item.size>0 && sizes[item.size]==1) {unique++;progress(false,index+1,sources.size);return@forEachIndexed}
            val cached=checkpoints?.file(item,original)
            val file=if(cached?.first==true) cached.second else {
                val checked=try {val (digest,size)=hash(context,item,original);DuplicateFile(item,digest,size)}
                catch(e:Exception) {if(e is CancellationException) throw e;null}
                checkpoints?.saveFile(item,checked,original)
                checked
            }
            if(file!=null) files+=file else unavailable++
            progress(false,index+1,sources.size)
        }
        val families=files.groupBy {it.sha256}.values.sortedByDescending {it.first().bytes}
        val groups=mutableListOf<MutableList<DuplicateFile>>()
        if(similar) {
            val tree=VisualTree()
            families.forEachIndexed {index,family->
                ensureActive()
                val digest=family.first().sha256
                val cached=checkpoints?.visual(digest)
                val visual=if(cached?.first==true) cached.second else {
                    // Erst als „nicht lesbar“ vormerken: stürzt der native Decoder ab, überspringt der nächste Lauf dieses Bild, statt wieder daran zu sterben
                    checkpoints?.saveVisual(digest,null)
                    val checked=try {
                        val image=PhotoEngine.decode(context,family.first().media.uri,96)
                        try {fingerprint(image)} finally {image.recycle()}
                    } catch(e:Exception) {if(e is CancellationException) throw e;null}
                    checkpoints?.saveVisual(digest,checked)
                    checked
                }
                if(visual==null) unavailable+=family.size
                val match=visual?.let {tree.matches(it.hash,RADIUS).firstOrNull {candidate->looksSimilar(it,candidate.visual)}}
                if(match!=null) groups[match.group].addAll(family)
                else {val group=groups.size;groups+=family.toMutableList();if(visual!=null) tree.add(visual,group)}
                progress(true,index+1,families.size)
            }
        } else families.forEach {groups+=it.toMutableList()}
        val result=groups.filter {it.size>=2}.map {group->
            val sorted=group.sortedWith(compareByDescending<DuplicateFile> {it.bytes}.thenBy {it.media.timestamp}.thenBy {it.media.id})
            DuplicateGroup(sorted.first().media.id,if(group.map {it.sha256}.distinct().size==1) DuplicateKind.EXACT else DuplicateKind.SIMILAR,sorted)
        }.sortedWith(compareBy<DuplicateGroup> {it.kind}.thenByDescending {it.files.size})
        DuplicateReport(result,files.size+unique,unavailable,original)
    }
    suspend fun verify(context:Context,report:DuplicateReport,ids:Set<String>):List<GalleryMedia> {
        val selected=report.safeSelection(ids)
        val keepers=report.groups.filter {group->group.files.any {it.media.id in ids}}.map {group->group.files.first {it.media.id !in ids}}
        for(file in selected+keepers) require(hash(context,file.media,report.original).first==file.sha256)
        return selected.map {it.media}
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
    private class VisualTree {
        data class Entry(val visual:Visual,val group:Int)
        class Node(val hash:Long,val entries:MutableList<Entry>,val children:MutableMap<Int,Node> = mutableMapOf())
        var root:Node?=null
        fun add(visual:Visual,group:Int) {
            val entry=Entry(visual,group);val first=root
            if(first==null) {root=Node(visual.hash,mutableListOf(entry));return}
            var node:Node=first
            while(true) {
                val distance=java.lang.Long.bitCount(node.hash xor visual.hash)
                if(distance==0) {node.entries+=entry;return}
                val child=node.children[distance]
                if(child==null) {node.children[distance]=Node(visual.hash,mutableListOf(entry));return}
                node=child
            }
        }
        fun matches(hash:Long,radius:Int):List<Entry> {
            val found=mutableListOf<Entry>();val queue=ArrayDeque<Node>();root?.let {queue.add(it)}
            while(queue.isNotEmpty()) {
                val node=queue.removeFirst();val distance=java.lang.Long.bitCount(node.hash xor hash)
                if(distance<=radius) found+=node.entries
                node.children.forEach {(edge,child)->if(edge in distance-radius..distance+radius) queue.add(child)}
            }
            return found
        }
    }
}
