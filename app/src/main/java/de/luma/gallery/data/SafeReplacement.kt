package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import de.luma.gallery.R
import de.luma.gallery.model.*
import de.luma.gallery.localization.messageError
import de.luma.gallery.localization.requireMessage
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

internal class SafeReplacement(private val context:Context,private val clearDraft:suspend (String)->Unit={id->GalleryRepository(context).clearDraft(id)},
    private val mountedVolumes:()->Set<String>?={runCatching {android.provider.MediaStore.getExternalVolumeNames(context)}.getOrNull()}) {
    private val resolver=context.contentResolver
    private val drafts=context.getSharedPreferences("luma",Context.MODE_PRIVATE)
    private fun draftKeys(id:String)=listOf("recipe:$id","videoRecipe:$id")
    private fun draftSnapshot(id:String)=JSONObject().apply {draftKeys(id).forEach {key->drafts.getString(key,null)?.let {put(key,it)}}}
    private fun restoreDraft(saved:JSONObject) {
        val id=saved.optString("draftId").takeIf {it.isNotEmpty()} ?: return;val values=saved.optJSONObject("draft") ?: return
        val edit=drafts.edit();draftKeys(id).forEach {key->if(values.has(key)) edit.putString(key,values.getString(key))};check(edit.commit())
    }
    private fun overwriteOptions(chosen:PhotoExportOptions,file:File):PhotoExportOptions {
        val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeFile(file.path,bounds)
        requireMessage(bounds.outWidth>0 && bounds.outHeight>0,R.string.source_invalid)
        // Der Editor rechnet in sRGB ohne Gainmap: HDR, Breitfarbraum und Motion-Video gingen beim Ersetzen verloren
        requireMessage(isSrgbGamut(bounds.outColorSpace),R.string.overwrite_full_quality_hint)
        if(android.os.Build.VERSION.SDK_INT>=34) android.graphics.BitmapFactory.decodeFile(file.path,android.graphics.BitmapFactory.Options().apply {inSampleSize=64})
            ?.let {val hdr=it.hasGainmap();it.recycle();requireMessage(!hdr,R.string.overwrite_full_quality_hint)}
        val xmp=runCatching {androidx.exifinterface.media.ExifInterface(file).getAttribute(androidx.exifinterface.media.ExifInterface.TAG_XMP)}.getOrNull().orEmpty()
        requireMessage(!lossyXmp(xmp),R.string.overwrite_full_quality_hint)
        // Ältere Samsung-Bewegtfotos tragen das Video nur als Anhang am Dateiende, ohne XMP: dieselbe Erkennung wie der Betrachter
        requireMessage(MotionPhoto.detect(context,android.net.Uri.fromFile(file),"${file.length()}-${file.lastModified()}")==null,R.string.overwrite_full_quality_hint)
        return overwriteOptions(chosen,bounds.outWidth,bounds.outHeight)
    }
    private fun directory(id:String)=File(context.filesDir,"luma-replacement-$id").also {require(java.util.UUID.fromString(id).toString()==id)}
    private fun hash(file:File)=file.inputStream().use(::sha256Hex)
    private fun hash(uri:Uri)=requireNotNull(resolver.openInputStream(android.provider.MediaStore.setRequireOriginal(uri))).use(::sha256Hex)
    private fun write(file:AtomicFile,json:JSONObject)=file.writeJson(json)
    suspend fun replace(task:ExportRequest,progress:(Int?)->Unit={},onCommitted:()->Unit={})=withContext(Dispatchers.IO) {
        require(task.overwrite && task.items.size==1)
        val item=task.items.single();requireMessage(canManageMedia(item),R.string.local_media_only)
        val mime=resolver.getType(item.uri)
        requireMessage(if(item.isVideo) mime=="video/mp4" else mime==task.options.format.mime,R.string.overwrite_format_hint)
        val dir=directory(task.id);dir.mkdirs()
        val journal=AtomicFile(File(dir,"journal.json"))
        val old=File(dir,"original.${if(item.isVideo) "mp4" else task.options.format.extension}")
        val edited=File(dir,"edited.${if(item.isVideo) "mp4" else task.options.format.extension}")
        if(journal.baseFile.exists() || File(journal.baseFile.path+".bak").exists()) {
            val saved=journal.openRead().use {JSONObject(it.readBytes().toString(Charsets.UTF_8))}
            require(saved.getString("uri")==item.uri.toString())
            if(saved.getString("phase")=="DONE") {
                requireMessage(hash(item.uri)==saved.getString("editedHash"),R.string.copy_source_changed)
                return@withContext
            }
            recover(task.id)
            // Die Datei ist fort und ihr Original schon als neue Datei gesichert: nichts mehr zu ersetzen
            if(journal.openRead().use {JSONObject(it.readBytes().toString(Charsets.UTF_8))}.has("restoredAs")) messageError(R.string.overwrite_restored_as_copy)
            requireMessage(hash(item.uri)==saved.getString("originalHash"),R.string.copy_source_changed)
        }
        // Video vor dem Kopieren prüfen: eine Ablehnung soll nicht erst nach Gigabytes Sicherungskopie kommen
        val video=if(item.isVideo) {
            val probe=android.media.MediaMetadataRetriever()
            try {
                probe.setDataSource(context,item.uri)
                val key={k:Int->probe.extractMetadata(k)?.toIntOrNull() ?: 0}
                // ST2084 (6) und HLG (7) sind HDR; der Export rechnet in SDR
                requireMessage(android.os.Build.VERSION.SDK_INT<30 || key(android.media.MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER) !in listOf(6,7),R.string.overwrite_full_quality_hint)
                overwriteVideo(requireNotNull(task.video),minOf(key(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH),key(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)),key(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE))
            } finally {probe.release()}
        } else null
        requireMessage(context.filesDir.usableSpace > (item.size.coerceAtLeast(16_000_000)*3),R.string.storage_unavailable)
        // Sicherungskopie auf den Datenträger zwingen, bevor das Original mit "wt" gekürzt wird
        resolver.openInputStream(android.provider.MediaStore.setRequireOriginal(item.uri))?.use {input->java.io.FileOutputStream(old).use {input.copyTo(it);it.fd.sync()}} ?: throw java.io.IOException()
        val originalHash=hash(old)
        write(journal,JSONObject().put("uri",item.uri.toString()).put("original",old.name).put("originalHash",originalHash).put("phase","PREPARING"))
        val source=item.copy(uri=Uri.fromFile(old),isDemo=false)
        if(task.photo!=null) {
            val options=overwriteOptions(task.options,old)
            if(options.maxEdge>=8192) {
                val dimensions=edited.outputStream().use {TiledPhotoExporter(context).render(source,task.photo,options,it)}
                if(options.format==PhotoFormat.JPEG) PhotoMetadata.copy(context,source,Uri.fromFile(edited),options.metadata,dimensions.first,dimensions.second,true)
            } else {
                val active=currentCoroutineContext()
                val bitmap=PhotoEngine.decode(context,source.uri,options.maxEdge)
                val rendered=try {PhotoEngine.render(bitmap,task.photo) {active.ensureActive()}} finally {bitmap.recycle()}
                try {
                    edited.outputStream().use {PhotoEngine.encode(rendered,options,it)}
                    if(options.format==PhotoFormat.JPEG) PhotoMetadata.copy(context,source,Uri.fromFile(edited),options.metadata,rendered.width,rendered.height,true)
                } finally {rendered.recycle()}
            }
        } else {
            val file=VideoExporter(context).export(source,requireNotNull(video),keepMetadata=true,progress=progress)
            // Gleiche Partition: umbenennen statt GB-weise kopieren
            try {if(!file.renameTo(edited)) file.inputStream().use {input->edited.outputStream().use {input.copyTo(it)}}} finally {file.delete()}
        }
        require(edited.length()>0)
        val editedHash=hash(edited)
        currentCoroutineContext().ensureActive()
        requireMessage(hash(item.uri)==originalHash,R.string.copy_source_changed)
        // Schreibrecht prüfen, bevor Projekte umgeleitet werden („rw“ kürzt nicht): nach einem Neustart fehlt die Freigabe,
        // sonst zeigten die Projekte auf die versteckte Kopie und „Verwerfen“ hielte das unberührte Original für unvollständig
        resolver.openFileDescriptor(item.uri,"rw")?.close() ?: throw java.io.IOException()
        val saved=JSONObject().put("uri",item.uri.toString()).put("original",old.name).put("originalHash",originalHash)
            .put("editedHash",editedHash).put("phase","WRITING").put("draftId",item.id).put("draft",draftSnapshot(item.id)).put("name",item.name).put("volume",volume(item.uri))
        // Ab dem Umleiten der Projekte kein Abbruch mehr, sonst zeigten sie auf eine versteckte Kopie und das Original bliebe.
        // Ein einziger Block: withContext meldet einen Abbruch beim Rücksprung, zwischen zwei Blöcken wären die Projekte umgeleitet, das Original aber nie ersetzt
        withContext(NonCancellable) {
            // Erneut lesen nur, wenn umgeleitet wurde (das dauert); sonst liegt die Prüfung oben nur Augenblicke zurück
            if(ProjectSourceProtection(context).protect(item,old,task.id,originalHash)) requireMessage(hash(item.uri)==originalHash,R.string.copy_source_changed)
            write(journal,saved)
            try {
                copy(edited,item.uri)
                requireMessage(hash(item.uri)==editedHash,R.string.copy_verify_failed)
                clearDraft(item.id)
                write(journal,saved.put("phase","DONE"))
                onCommitted()
                resolver.notifyChange(item.uri,null)
            } catch(e:Throwable) {
                // Inzwischen anderswo gelöscht: das Original liegt jetzt als neue Datei vor, das muss die Meldung sagen
                if(recover(task.id)!=null) messageError(R.string.overwrite_restored_as_copy)
                throw e
            }
        }
    }
    internal suspend fun phase(id:String):String?=withContext(Dispatchers.IO) {
        val journal=AtomicFile(File(directory(id),"journal.json"))
        if(!journal.baseFile.exists() && !File(journal.baseFile.path+".bak").exists()) null
        else journal.openRead().use {JSONObject(it.readBytes().toString(Charsets.UTF_8)).getString("phase")}
    }
    suspend fun hasCommitted(id:String)=phase(id)=="DONE"
    private fun copy(file:File,uri:Uri) {
        // MediaStore liefert meist einen AutoCloseOutputStream (FileOutputStream): vor dem Schließen auf den Datenträger schreiben; Pipes können kein sync
        requireNotNull(resolver.openOutputStream(uri,"wt")).use {output->file.inputStream().use {it.copyTo(output)};output.flush()
            try {(output as? java.io.FileOutputStream)?.fd?.sync()} catch(_:java.io.SyncFailedException) {}}
    }
    // force: ausdrückliches Verwerfen; dann auch bei fehlender Karte das Original als neue Datei sichern, statt es unsichtbar liegen zu lassen
    // Liefert die neue Datei, wenn das Original nicht an seine Stelle zurück konnte
    // onCopy(true): das Original kam als Kopie zurück, weil das Schreibrecht fehlte (die unvollständige Datei liegt noch da)
    suspend fun recover(id:String,force:Boolean=false,onCopy:(Boolean)->Unit={}):Uri?=withContext(Dispatchers.IO+NonCancellable) {
        val dir=directory(id);val journal=AtomicFile(File(dir,"journal.json"))
        if(!journal.baseFile.exists() && !File(journal.baseFile.path+".bak").exists()) return@withContext null
        val saved=journal.openRead().use {JSONObject(it.readBytes().toString(Charsets.UTF_8))}
        if(saved.getString("phase")!="WRITING") return@withContext null
        val name=saved.getString("original");require(name=="original.jpg"||name=="original.png"||name=="original.mp4")
        val original=File(dir,name);val uri=Uri.parse(saved.getString("uri"))
        requireMessage(hash(original)==saved.getString("originalHash"),R.string.copy_verify_failed)
        var restoredAs:Uri?=null
        val target=try {copy(original,uri);uri} catch(e:Exception) {
            // Die halb geschriebene Datei wurde inzwischen gelöscht: das Original als neue Datei zurückbringen, sonst bliebe die Aufgabe für immer offen.
            // Liegt sie auf einer gerade nicht eingesteckten Karte, blendet MediaStore sie nur aus: dann warten statt doppelt anlegen.
            // Fehlt nach einem Neustart das Schreibrecht, sichert nur das ausdrückliche Verwerfen das Original als Kopie
            val gone=e is java.io.FileNotFoundException && listed(uri)==false
            if(!gone && !(force && e is SecurityException)) throw e
            val volume=saved.optString("volume").ifEmpty {null}
            if(gone && !force && (volume==null || mountedVolumes()?.contains(volume)!=true)) throw e
            val video=name.endsWith(".mp4");val extension=name.substringAfterLast('.')
            val base=saved.optString("name").substringBeforeLast('.').trim().ifEmpty {"Gimbo-Galerie"}.take(80)
            GalleryRepository(context).saveCopy(original,video,if(video) "video/mp4" else if(extension=="png") "image/png" else "image/jpeg",extension,"$base-${id.take(8)}").also {restoredAs=it;onCopy(!gone)}
        }
        requireMessage(hash(target)==saved.getString("originalHash"),R.string.copy_verify_failed)
        restoreDraft(saved)
        write(journal,saved.put("phase","RESTORED").apply {restoredAs?.let {put("restoredAs",it.toString())}})
        restoredAs
    }
    // null: unbekannt, dann lieber den Fehler zeigen als eine zweite Datei anlegen
    private fun volume(uri:Uri):String?=runCatching {resolver.query(uri,arrayOf(android.provider.MediaStore.MediaColumns.VOLUME_NAME),null,null,null)?.use {c->
        val column=c.getColumnIndex(android.provider.MediaStore.MediaColumns.VOLUME_NAME);if(column>=0 && c.moveToFirst()) c.getString(column) else null}}.getOrNull()
    private fun listed(uri:Uri):Boolean?=resolver.query(uri,arrayOf(android.provider.MediaStore.MediaColumns._ID),null,null,null)?.use {it.count>0}
    fun cleanup(id:String) {directory(id).deleteRecursively()}
    // Auftrag nicht mehr lesbar: jede liegengebliebene Sicherung zurückbringen und erst danach löschen
    suspend fun recoverAll(onCopy:(Boolean)->Unit={}):Uri? {
        var restored:Uri?=null
        context.filesDir.listFiles {file->file.isDirectory && file.name.startsWith("luma-replacement-")}.orEmpty().forEach {dir->
            val id=dir.name.removePrefix("luma-replacement-")
            if(runCatching {java.util.UUID.fromString(id).toString()==id}.getOrDefault(false)) {recover(id,force=true,onCopy)?.let {restored=it};cleanup(id)}
        }
        return restored
    }
    companion object {
        // Nur der Farbumfang zählt: PNG mit gAMA meldet einen eigenen Farbraum mit sRGB-Primärfarben
        internal fun isSrgbGamut(space:android.graphics.ColorSpace?):Boolean {
            val srgb=(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB) as android.graphics.ColorSpace.Rgb).primaries
            return space==null || (space as? android.graphics.ColorSpace.Rgb)?.primaries?.let {p->p.indices.all {kotlin.math.abs(p[it]-srgb[it])<1e-3f}}==true
        }
        // hdrgm steht nur in Ultra-HDR-Fotos
        internal fun lossyXmp(xmp:String)="hdrgm:" in xmp || MotionPhoto.flagged(xmp)
        // Überschreiben behält Auflösung und Bitrate des Originals, so wie bei Fotos die volle Auflösung; über 24 Mbit/s (z. B. 4K mit 60) ginge Qualität verloren: dann nur als Kopie
        internal fun overwriteVideo(recipe:VideoRecipe,shortSide:Int,sourceBitrate:Int):VideoRecipe {
            val height=listOf(720,1080,1440,2160).firstOrNull {it>=shortSide} ?: throw de.luma.gallery.localization.MessageArgumentException(R.string.overwrite_full_quality_hint)
            val bitrate=listOf(3_000_000,6_000_000,12_000_000,24_000_000).firstOrNull {it>=sourceBitrate} ?: throw de.luma.gallery.localization.MessageArgumentException(R.string.overwrite_full_quality_hint)
            return recipe.copy(outputHeight=maxOf(recipe.outputHeight,height),bitrate=maxOf(recipe.bitrate,bitrate))
        }
        private val edges=listOf(1280,1920,2560,4096,8192,16384)
        internal fun overwriteOptions(chosen:PhotoExportOptions,width:Int,height:Int)=chosen.copy(maxEdge=edges.firstOrNull {it>=maxOf(width,height)}
            ?: throw de.luma.gallery.localization.MessageArgumentException(R.string.overwrite_full_quality_hint),
            metadata=if(chosen.format==PhotoFormat.JPEG) MetadataMode.CAMERA_AND_LOCATION else MetadataMode.NONE)
    }
}

// SHA-256 als Hex; gemeinsam für Überschreiben und Projektschutz, die dieselben Hashes vergleichen
internal fun sha256Hex(input:java.io.InputStream):String=hashStream(input).sha256
