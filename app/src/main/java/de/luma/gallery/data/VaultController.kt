package de.luma.gallery.data

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import de.luma.gallery.VaultService
import de.luma.gallery.model.GalleryMedia
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class VaultSnapshot(val unlocked:Boolean=false,val items:List<VaultItem> = emptyList(),val running:Boolean=false,
    val pending:Boolean=false,val operation:String="IMPORT",val done:Int=0,val total:Int=0,val error:String?=null,
    // Ausgang der letzten Aufgabe: überdauert Sperren und Entsperren, bis er im offenen Tresor zu sehen war
    val result:String?=null)
object VaultController {
    private val monitor=Any()
    private val taskMutex=Mutex()
    private var key:ByteArray?=null
    private var generation=0L
    private var processingKey:ByteArray?=null
    internal fun takeProcessingKey():ByteArray?=synchronized(monitor) {processingKey.also {processingKey=null}}
    private val mutable=MutableStateFlow(VaultSnapshot())
    val state=mutable.asStateFlow()
    internal fun update(transform:(VaultSnapshot)->VaultSnapshot) {mutable.update(transform)}
    internal fun keyCopy():ByteArray=synchronized(monitor) {requireNotNull(key).copyOf()}
    suspend fun unlock(context:Context)=withContext(Dispatchers.IO) {
        val version=synchronized(monitor) {generation}
        val repository=VaultRepository(context);val running=state.value.running
        val master=repository.unlock()
        var resumeKey:ByteArray?=null
        try {
            val (items,broken)=repository.scan(master);val read=runCatching {repository.pending(master)};val pending=read.getOrNull();val damagedTask=read.isFailure
            if(pending==null && !damagedTask && !state.value.running) runCatching {repository.removeOrphans()}
            // Mit Schlüssel ist bekannt, welche Kopien der offene Auftrag braucht; alte unverschlüsselte Reste daneben dürfen weg
            if(!damagedTask) runCatching {VaultInbox.prune(context,VaultInbox.referenced(context,pending))}
            ensureActive()
            val strings=de.luma.gallery.localization.localizedResources(context)
            val message=if(damagedTask) strings.getString(de.luma.gallery.R.string.vault_task_damaged) else if(broken>0) strings.getQuantityString(de.luma.gallery.R.plurals.vault_items_failed,broken,broken) else null
            synchronized(monitor) {
                if(generation!=version) throw CancellationException("Vault locked")
                if(pending!=null && !pending.optBoolean("paused",false) && TaskRecovery.eligible(context,"vault") && !state.value.running) resumeKey=master.copyOf()
                key?.fill(0);key=master;generation++
                update {it.copy(unlocked=true,items=items,pending=pending!=null || damagedTask,operation=pending?.optString("operation","IMPORT")?:state.value.operation,
                    done=pending?.optInt("done",0)?:if(damagedTask) 0 else state.value.done,total=pending?.optJSONArray("media")?.length()?:if(damagedTask) 0 else state.value.total,error=message)}
            }
        } catch(e:Throwable) {master.fill(0);resumeKey?.fill(0);throw e}
        // Ist die Aufgabe während des Einlesens fertig geworden, fehlen deren letzte Einträge in der eben gelesenen Liste
        if(running) refresh(context)
        resumeKey?.let {taskKey->
            try {
                taskMutex.withLock {
                    if(!state.value.running) runCatching {launch(context,taskKey)}.onFailure {
                        update {it.copy(error=de.luma.gallery.localization.localizedResources(context).getString(de.luma.gallery.R.string.vault_failed))}
                    }
                }
            } finally {taskKey.fill(0)}
        }
    }
    fun lock(context:Context) {
        synchronized(monitor) {generation++;key?.fill(0);key=null;thumbnails.evictAll();update {it.copy(unlocked=false,items=emptyList(),error=null,result=if(it.unlocked && !it.running) null else it.result)}}
        VaultRepository(context).clearPreviews()
    }
    suspend fun refresh(context:Context)=withContext(Dispatchers.IO) {
        val master=runCatching {keyCopy()}.getOrNull() ?: return@withContext
        val version=synchronized(monitor) {generation}
        try {
            val repository=VaultRepository(context);val items=repository.items(master);val pending=runCatching {repository.pending(master)!=null}.getOrDefault(true)
            synchronized(monitor) {if(version==generation && key!=null) update {it.copy(items=items,pending=pending)}}
        } finally {master.fill(0)}
    }
    suspend fun discard(context:Context)=taskMutex.withLock {withContext(Dispatchers.IO) {
        require(!state.value.running)
        val master=keyCopy()
        try {
            val repository=VaultRepository(context)
            // Kopien des verworfenen Auftrags; frisch geteilte, die die Tresor-Ansicht noch zeigt, bleiben
            val used=runCatching {VaultInbox.referenced(context,repository.pending(master))}.getOrDefault(emptySet())
            repository.clearPending();TaskRecovery.automatic(context,"vault",false);repository.removeOrphans()
            used.forEach(VaultInbox::drop);VaultInbox.prune(context,emptySet())
            update {it.copy(pending=false,done=0,total=0,error=null,result=null)}
        } finally {master.fill(0)}
        refresh(context)
    }}
    private val background=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+Dispatchers.IO)
    /** Geteilte Kopien verwerfen, die kein offener Auftrag mehr braucht; ist der Auftrag nicht lesbar (gesperrt, beschädigt), bleiben sie.
     *  Den Schlüssel sofort kopieren (gleich danach wird gesperrt), Entschlüsseln und Löschen laufen im Hintergrund. */
    fun discardInbox(context:Context,uris:List<android.net.Uri>):kotlinx.coroutines.Job? {
        if(uris.isEmpty()) return null
        // Ohne wartenden Auftrag gleich löschen: Klartext-Kopien sollen auch ein sofortiges Prozessende nicht überdauern
        if(!VaultInbox.pending(context)) {uris.forEach {uri->VaultInbox.discard(context,uri)};return null}
        val master=runCatching {keyCopy()}.getOrNull() ?: return null
        return background.launch {
            try {
                val keep=runCatching {VaultInbox.referenced(context,VaultRepository(context).pending(master))}.getOrNull() ?: return@launch
                uris.forEach {uri->VaultInbox.file(context,uri)?.takeIf {it !in keep}?.let(VaultInbox::drop)}
            } finally {master.fill(0)}
        }
    }
    suspend fun start(context:Context,media:List<GalleryMedia>)=taskMutex.withLock {withContext(Dispatchers.IO) {
        require(media.isNotEmpty() && media.size<=5000 && !state.value.running && !state.value.pending)
        val master=keyCopy()
        try {
            val sources=media.distinctBy {it.uri};val task=JSONObject().put("operation","IMPORT").put("done",0).put("paused",false).put("media",JSONArray(sources.map {JSONObject().put("id",UUID.randomUUID().toString()).put("source",RecipeJson.media(it))}))
            VaultRepository(context).seal(master,"pending",task)
            update {it.copy(pending=true,operation="IMPORT",done=0,total=sources.size)}
            launch(context,master)
        } finally {master.fill(0)}
    }}
    suspend fun export(context:Context,items:List<VaultItem>)=taskMutex.withLock {withContext(Dispatchers.IO) {
        require(items.isNotEmpty() && !state.value.running && !state.value.pending)
        val master=keyCopy()
        try {
            val task=JSONObject().put("operation","EXPORT").put("done",0).put("paused",false).put("media",JSONArray(items.map {JSONObject().put("id",it.id)}))
            VaultRepository(context).seal(master,"pending",task);update {it.copy(pending=true,operation="EXPORT",done=0,total=items.size)};launch(context,master)
        } finally {master.fill(0)}
    }}
    internal fun sessionCheck():()->Unit {
        val version=synchronized(monitor) {require(key!=null);generation}
        return {synchronized(monitor) {check(key!=null && generation==version)}}
    }
    private val thumbnails=object:android.util.LruCache<String,android.graphics.Bitmap>((Runtime.getRuntime().maxMemory()/16).coerceIn(4L shl 20,32L shl 20).toInt()) {
        override fun sizeOf(key:String,value:android.graphics.Bitmap)=value.allocationByteCount
    }
    suspend fun bitmap(context:Context,item:VaultItem,maxSide:Int=384):android.graphics.Bitmap?=withContext(Dispatchers.IO) {
        val name="${item.id}:$maxSide";val cacheable=maxSide<=512
        if(cacheable) synchronized(monitor) {if(key!=null) thumbnails.get(name)?.let {return@withContext it}}
        val version=synchronized(monitor) {generation}
        decode(context,item,maxSide)?.also {image->if(cacheable) synchronized(monitor) {if(key!=null && generation==version) thumbnails.put(name,image)}}
    }
    private suspend fun decode(context:Context,item:VaultItem,maxSide:Int):android.graphics.Bitmap?=withContext(Dispatchers.IO) {
        val master=keyCopy()
        try {
            VaultRepository(context).dataSource(master,item,sessionCheck()).use {source->
                if(item.media.isVideo) {
                    android.media.MediaMetadataRetriever().use {retriever->retriever.setDataSource(source);retriever.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,maxSide,maxSide)}
                } else {
                    class Stream:java.io.InputStream() {
                        var position=0L
                        override fun read():Int {val one=ByteArray(1);return if(read(one)==-1) -1 else one[0].toInt() and 255}
                        override fun read(b:ByteArray,off:Int,len:Int):Int=source.readAt(position,b,off,len).also {if(it>0) position+=it}
                    }
                    val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true}
                    android.graphics.BitmapFactory.decodeStream(Stream(),null,bounds)
                    var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>maxSide*2) sample*=2
                    val image=android.graphics.BitmapFactory.decodeStream(Stream(),null,android.graphics.BitmapFactory.Options().apply {inSampleSize=sample})
                    if(image!=null) {
                        val exif=runCatching {androidx.exifinterface.media.ExifInterface(Stream())}.getOrNull()
                        if(exif!=null && (exif.rotationDegrees!=0 || exif.isFlipped)) {
                            val matrix=android.graphics.Matrix().apply {if(exif.isFlipped) postScale(-1f,1f);postRotate(exif.rotationDegrees.toFloat())}
                            android.graphics.Bitmap.createBitmap(image,0,0,image.width,image.height,matrix,true).also {if(it!==image) image.recycle()}
                        } else image
                    } else null
                }
            }
        } finally {master.fill(0)}
    }
    suspend fun resume(context:Context)=taskMutex.withLock {withContext(Dispatchers.IO) {
        require(!state.value.running)
        val master=keyCopy()
        try {val repo=VaultRepository(context);val task=requireNotNull(repo.pending(master));task.put("paused",false);repo.seal(master,"pending",task);launch(context,master)} finally {master.fill(0)}
    }}
    internal fun launch(context:Context,master:ByteArray) {
        TaskRecovery.automatic(context,"vault",true)
        synchronized(monitor) {processingKey?.fill(0);processingKey=master.copyOf()}
        update {it.copy(running=true,error=null,result=null)}
        try {ContextCompat.startForegroundService(context,Intent(context,VaultService::class.java))}
        catch(e:Exception) {TaskRecovery.automatic(context,"vault",false);synchronized(monitor) {processingKey?.fill(0);processingKey=null};update {it.copy(running=false)};throw e}
    }
    suspend fun reset(context:Context)=taskMutex.withLock {withContext(Dispatchers.IO) {
        require(!state.value.running)
        synchronized(monitor) {generation++;key?.fill(0);key=null;processingKey?.fill(0);processingKey=null;thumbnails.evictAll()}
        VaultRepository(context).reset()
        // Klartext-Kopien des verworfenen Auftrags; frisch geteilte, die noch auf das Bestätigen warten, bleiben
        VaultInbox.prune(context,emptySet())
        TaskRecovery.automatic(context,"vault",false)
        update {VaultSnapshot()}
    }}
    fun pause(context:Context) {TaskRecovery.automatic(context,"vault",false);if(state.value.running) context.startService(Intent(context,VaultService::class.java).setAction(VaultService.PAUSE))}
    suspend fun verifyOriginals(context:Context,items:List<VaultItem>,onProgress:(done:Int,total:Int)->Unit={_,_->}):VaultVerification = withContext(Dispatchers.IO) {
        val (check,master)=try {sessionCheck() to keyCopy()} catch(_:IllegalArgumentException) {de.luma.gallery.localization.messageError(de.luma.gallery.R.string.vault_verify_locked)}
        try {
            VaultRepository(context).verifyOriginals(master,items,check,onProgress)
        } finally {master.fill(0)}
    }
    suspend fun remove(context:Context,items:List<VaultItem>)=taskMutex.withLock {withContext(Dispatchers.IO) {
        require(items.isNotEmpty() && !state.value.running && !state.value.pending)
        val master=keyCopy()
        try {
            val task=JSONObject().put("operation","DELETE").put("done",0).put("paused",false).put("media",JSONArray(items.map {JSONObject().put("id",it.id)}))
            VaultRepository(context).seal(master,"pending",task)
            update {it.copy(pending=true,operation="DELETE",done=0,total=items.size)};launch(context,master)
        } finally {master.fill(0)}
    }}
}
