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
    private val mountedVolumes:()->Set<String>?={runCatching {android.provider.MediaStore.getExternalVolumeNames(context)}.getOrNull()},
    private val database:()->ProjectDatabase={ProjectDatabase.get(context)}) {
    private val resolver=context.contentResolver
    private val drafts=context.getSharedPreferences("luma",Context.MODE_PRIVATE)
    private fun draftKeys(id:String)=listOf("recipe:$id","videoRecipe:$id")
    private fun draftSnapshot(id:String)=JSONObject().apply {draftKeys(id).forEach {key->drafts.getString(key,null)?.let {put(key,it)}}}
    private fun restoreDraft(saved:JSONObject) {
        val id=saved.optString("draftId").takeIf {it.isNotEmpty()} ?: return;val values=saved.optJSONObject("draft") ?: return
        // Seit dem Abbruch weiter bearbeitet: der neuere Entwurf bleibt
        val edit=drafts.edit();draftKeys(id).forEach {key->if(values.has(key) && !drafts.contains(key)) edit.putString(key,values.getString(key))};check(edit.commit())
    }
    // In einem Projekt landen die Änderungen in der Datenbank statt im Entwurf
    internal suspend fun draftMark(id:String,projectId:String?=null):String {
        val project=projectId?.let {database().projects().find(it)}?.let {row->runCatching {ProjectSourceProtection(context,database()).withoutAddresses(row.recipeJson)}.getOrDefault(row.recipeJson)}
        return (draftSnapshot(id).toString()+project.orEmpty()).hashCode().toString()
    }
    private fun overwriteOptions(chosen:PhotoExportOptions,file:File):PhotoExportOptions {
        val bounds=android.graphics.BitmapFactory.Options().apply {inJustDecodeBounds=true};android.graphics.BitmapFactory.decodeFile(file.path,bounds)
        requireMessage(bounds.outWidth>0 && bounds.outHeight>0,R.string.source_invalid)
        // Der Editor rechnet in sRGB ohne Gainmap: HDR, Breitfarbraum und Motion-Video gingen beim Ersetzen verloren
        requireMessage(isSrgbGamut(bounds.outColorSpace),R.string.overwrite_full_quality_hint)
        requireMessage(!animatedPng(file),R.string.overwrite_full_quality_hint)
        if(android.os.Build.VERSION.SDK_INT>=34) android.graphics.BitmapFactory.decodeFile(file.path,android.graphics.BitmapFactory.Options().apply {inSampleSize=64})
            ?.let {val hdr=it.hasGainmap();it.recycle();requireMessage(!hdr,R.string.overwrite_full_quality_hint)}
        val xmp=runCatching {androidx.exifinterface.media.ExifInterface(file).getAttribute(androidx.exifinterface.media.ExifInterface.TAG_XMP)}.getOrNull().orEmpty()
        requireMessage(!lossyXmp(xmp),R.string.overwrite_full_quality_hint)
        // Ältere Samsung-Bewegtfotos tragen das Video nur als Anhang am Dateiende, ohne XMP: dieselbe Erkennung wie der Betrachter
        requireMessage(MotionPhoto.detect(context,android.net.Uri.fromFile(file),"${file.length()}-${file.lastModified()}")==null,R.string.overwrite_full_quality_hint)
        return overwriteOptions(chosen,bounds.outWidth,bounds.outHeight)
    }
    private fun directory(id:String)=File(context.filesDir,"luma-replacement-$id").also {require(java.util.UUID.fromString(id).toString()==id)}
    private fun hash(uri:Uri)=requireNotNull(resolver.openInputStream(android.provider.MediaStore.setRequireOriginal(uri))).use(::sha256Hex)
    private fun write(file:AtomicFile,json:JSONObject)=file.writeJson(json)
    suspend fun replace(task:ExportRequest,progress:(Int?)->Unit={},onCommitted:()->Unit={})=withContext(Dispatchers.IO) {
        require(task.overwrite && task.items.size==1)
        val item=task.items.single();requireMessage(canManageMedia(item),R.string.local_media_only)
        val dir=directory(task.id);dir.mkdirs()
        val journal=AtomicFile(File(dir,"journal.json"))
        val old=File(dir,"original.${if(item.isVideo) "mp4" else task.options.format.extension}")
        val edited=File(dir,"edited.${if(item.isVideo) "mp4" else task.options.format.extension}")
        if(journal.baseFile.exists() || File(journal.baseFile.path+".bak").exists()) {
            val saved=journal.readJson()
            require(saved.getString("uri")==item.uri.toString())
            // Fertig ersetzt und geprüft; was danach mit der Datei geschah, geht diesen Auftrag nichts mehr an
            if(saved.getString("phase")=="DONE") return@withContext
            recover(task.id)
            // Das Original liegt schon als neue Datei vor: nichts mehr zu ersetzen
            val now=journal.readJson()
            if(now.has("restoredAs")) messageError(Restored.entries.firstOrNull {it.name==now.optString("restoredWhy")}?.message ?: R.string.overwrite_restored_as_copy)
            // Noch nichts ersetzt und die Datei ist fort: es gibt nichts fortzusetzen. Auf einer gezogenen Karte ist sie nur ausgeblendet
            requireMessage(!de.luma.gallery.ui.PermissionSetup.anyMedia(context) || mountedVolumes()?.contains(saved.optString("volume"))!=true || runCatching {listed(item.uri)}.getOrNull()!=false,R.string.overwrite_source_missing)
            requireMessage(!saved.has("originalHash") || hash(item.uri)==saved.getString("originalHash"),R.string.overwrite_source_changed)
        }
        // Nach einem Fehler weiter bearbeitet: das alte Rezept einzubrennen verwürfe die neuen Schritte
        requireMessage(task.draft==null || task.draft==draftMark(item.id,task.projectId) || task.projectId!=null && database().projects().find(task.projectId)==null,R.string.overwrite_edit_changed)
        // Erst nach dem Wiederherstellen: eine gelöschte Datei hat keinen Typ mehr
        val mime=resolver.getType(item.uri)
        requireMessage(if(item.isVideo) mime=="video/mp4" else mime==task.options.format.mime,R.string.overwrite_format_hint)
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
        // Vor der langen Kopie: fehlt die Datei beim Fortsetzen, sagt der Speicherort, ob sie gelöscht oder nur die Karte gezogen ist
        write(journal,JSONObject().put("uri",item.uri.toString()).put("phase","COPYING").put("volume",volume(item.uri)))
        // Sicherungskopie auf den Datenträger zwingen, bevor das Original mit "wt" gekürzt wird
        resolver.openInputStream(android.provider.MediaStore.setRequireOriginal(item.uri))?.use {input->java.io.FileOutputStream(old).use {input.copyTo(it);it.fd.sync()}} ?: throw java.io.IOException()
        val originalHash=sha256Hex(old)
        write(journal,JSONObject().put("uri",item.uri.toString()).put("original",old.name).put("originalHash",originalHash).put("phase","PREPARING").put("volume",volume(item.uri)))
        val source=item.copy(uri=Uri.fromFile(old),isDemo=false)
        if(task.photo!=null) {
            val options=overwriteOptions(task.options,old)
            if(options.maxEdge>=8192) {
                val dimensions=edited.outputStream().use {TiledPhotoExporter(context).render(source,task.photo,options,it)}
                PhotoMetadata.copy(context,source,Uri.fromFile(edited),options.metadata,dimensions.first,dimensions.second,true)
            } else {
                val active=currentCoroutineContext()
                val bitmap=PhotoEngine.decode(context,source.uri,options.maxEdge)
                val rendered=try {PhotoEngine.render(bitmap,task.photo) {active.ensureActive()}} finally {bitmap.recycle()}
                try {
                    edited.outputStream().use {PhotoEngine.encode(rendered,options,it)}
                    PhotoMetadata.copy(context,source,Uri.fromFile(edited),options.metadata,rendered.width,rendered.height,true)
                } finally {rendered.recycle()}
            }
            keepZone(item.uri,edited)
        } else {
            val file=VideoExporter(context).export(source,requireNotNull(video),keepMetadata=true,progress=progress)
            // Gleiche Partition: umbenennen statt GB-weise kopieren
            try {if(!file.renameTo(edited)) file.inputStream().use {input->edited.outputStream().use {input.copyTo(it)}}} finally {file.delete()}
        }
        require(edited.length()>0)
        // Nach einem Stromausfall wird die halb geschriebene Datei am Vergleich mit dieser Fassung erkannt
        java.io.RandomAccessFile(edited,"rw").use {it.fd.sync()}
        val editedHash=sha256Hex(edited)
        currentCoroutineContext().ensureActive()
        requireMessage(hash(item.uri)==originalHash,R.string.overwrite_source_changed)
        // Schreibrecht prüfen, bevor Projekte umgeleitet werden („rw“ kürzt nicht): nach einem Neustart fehlt die Freigabe,
        // sonst zeigten die Projekte auf die versteckte Kopie und „Verwerfen“ hielte das unberührte Original für unvollständig
        resolver.openFileDescriptor(item.uri,"rw")?.close() ?: throw java.io.IOException()
        val saved=JSONObject().put("uri",item.uri.toString()).put("original",old.name).put("originalHash",originalHash)
            .put("editedHash",editedHash).put("phase","WRITING").put("draftId",item.id).put("draft",draftSnapshot(item.id)).put("name",item.name).put("volume",volume(item.uri))
        // Ab dem Umleiten der Projekte kein Abbruch mehr, sonst zeigten sie auf eine versteckte Kopie und das Original bliebe.
        // Ein einziger Block: withContext meldet einen Abbruch beim Rücksprung, zwischen zwei Blöcken wären die Projekte umgeleitet, das Original aber nie ersetzt
        withContext(NonCancellable) {
            // Erneut lesen nur, wenn umgeleitet wurde (das dauert); sonst liegt die Prüfung oben nur Augenblicke zurück
            if(ProjectSourceProtection(context,database()).protect(item,old,task.id,originalHash)) requireMessage(hash(item.uri)==originalHash,R.string.overwrite_source_changed)
            write(journal,saved)
            try {
                copy(edited,item.uri)
                requireMessage(hash(item.uri)==editedHash,R.string.copy_verify_failed)
                clearDraft(item.id)
                write(journal,saved.put("phase","DONE"))
                // Vor der Meldung: das Raster fragt noch mit dem alten Stand an und bekäme sonst das alte Bild
                item.uri.lastPathSegment?.let { TileCache.of(context).remove(setOf(it)) }
                // Filmstreifen, Hintergrund und Aussortieren fragen nach der bloßen Adresse, und die bleibt gleich
                coil.Coil.imageLoader(context).memoryCache?.let {cache->cache.keys.filter {item.uri.toString() in it.key}.forEach(cache::remove)}
                onCommitted()
                resolver.notifyChange(item.uri,null)
            } catch(e:Throwable) {
                // Inzwischen anderswo gelöscht oder bearbeitet: das Original liegt jetzt als neue Datei vor, das muss die Meldung sagen
                var why=Restored.GONE
                if(recover(task.id) {why=it}!=null) messageError(why.message)
                throw e
            }
        }
    }
    internal suspend fun phase(id:String):String?=withContext(Dispatchers.IO) {
        val journal=AtomicFile(File(directory(id),"journal.json"))
        if(!journal.baseFile.exists() && !File(journal.baseFile.path+".bak").exists()) null
        else journal.readJson().getString("phase")
    }
    suspend fun hasCommitted(id:String)=phase(id)=="DONE"
    private fun copy(file:File,uri:Uri) {
        // MediaStore liefert meist einen AutoCloseOutputStream (FileOutputStream): vor dem Schließen auf den Datenträger schreiben; Pipes können kein sync
        requireNotNull(resolver.openOutputStream(uri,"wt")).use {output->file.inputStream().use {it.copyTo(output)};output.flush()
            try {(output as? java.io.FileOutputStream)?.fd?.sync()} catch(_:java.io.SyncFailedException) {}}
    }
    // force: ausdrückliches Verwerfen; dann auch bei fehlender Karte das Original als neue Datei sichern, statt es unsichtbar liegen zu lassen
    // Liefert die neue Datei, wenn das Original nicht an seine Stelle zurück konnte
    // onCopy: warum das Original als Kopie zurückkam
    suspend fun recover(id:String,force:Boolean=false,onCopy:(Restored)->Unit={}):Uri?=withContext(Dispatchers.IO+NonCancellable) {
        val dir=directory(id);val journal=AtomicFile(File(dir,"journal.json"))
        if(!journal.baseFile.exists() && !File(journal.baseFile.path+".bak").exists()) return@withContext null
        val saved=journal.readJson()
        if(saved.getString("phase")!="WRITING") return@withContext null
        val name=saved.getString("original");require(name=="original.jpg"||name=="original.png"||name=="original.mp4")
        val original=File(dir,name);val uri=Uri.parse(saved.getString("uri"))
        requireMessage(sha256Hex(original)==saved.getString("originalHash"),R.string.copy_verify_failed)
        var restoredAs:Uri?=null;var why:Restored?=null
        val video=name.endsWith(".mp4");val extension=name.substringAfterLast('.')
        suspend fun asCopy(reason:Restored):Uri {
            val base=saved.optString("name").substringBeforeLast('.').trim().ifEmpty {"Gimbo-Galerie"}.take(80)
            return GalleryRepository(context).saveCopy(original,video,if(video) "video/mp4" else if(extension=="png") "image/png" else "image/jpeg",extension,"$base-${id.take(8)}").also {restoredAs=it;why=reason;onCopy(reason)}
        }
        val edited=File(dir,"edited.$extension")
        // Nicht lesbar heißt hier nur: das Zurückschreiben unten entscheidet
        // Mit gespeichertem Ort und ohne Standort-Freigabe gibt Android das Original nicht heraus: dann lässt sich nicht sagen, ob es inzwischen eine neuere Fassung ist
        var sealed=false
        val now=try {hash(uri)} catch(e:java.io.IOException) {null} catch(e:SecurityException) {null} catch(e:UnsupportedOperationException) {sealed=true;null}
        if(sealed && !force) messageError(R.string.overwrite_location_needed)
        // Weder Original noch Ergebnis noch ein Bruchstück davon: seither anderswo bearbeitet, diese Fassung bleibt
        val newer=now!=null && now!=saved.getString("originalHash") && now!=saved.optString("editedHash") && !halfWritten(context,uri,video,original,edited)
        val target=if(now==saved.getString("originalHash")) uri else if(sealed) asCopy(Restored.UNSEEN) else if(newer) asCopy(Restored.NEWER) else try {copy(original,uri);uri} catch(e:Exception) {
            // Die halb geschriebene Datei wurde inzwischen gelöscht: das Original als neue Datei zurückbringen, sonst bliebe die Aufgabe für immer offen.
            // Liegt sie auf einer gerade nicht eingesteckten Karte, blendet MediaStore sie nur aus: dann warten statt doppelt anlegen.
            // Fehlt nach einem Neustart das Schreibrecht, sichert nur das ausdrückliche Verwerfen das Original als Kopie
            val gone=e is java.io.FileNotFoundException && listed(uri)==false
            if(!gone && !(force && e is SecurityException)) throw e
            val volume=saved.optString("volume").ifEmpty {null}
            val mounted=volume!=null && mountedVolumes()?.contains(volume)==true
            if(gone && !force && !mounted) throw e
            asCopy(if(!gone) Restored.ACCESS else if(mounted) Restored.GONE else Restored.CARD)
        }
        // Zurückgeschrieben, nur nicht mehr nachlesbar: beim Verwerfen gilt das, sonst bliebe der Auftrag für immer offen
        val back=try {hash(target)} catch(e:UnsupportedOperationException) {if(!force) messageError(R.string.overwrite_location_needed);null}
        requireMessage(back==null || back==saved.getString("originalHash"),R.string.copy_verify_failed)
        restoreDraft(saved)
        write(journal,saved.put("phase","RESTORED").apply {restoredAs?.let {put("restoredAs",it.toString()).put("restoredWhy",why?.name)}})
        restoredAs
    }
    // null: unbekannt, dann lieber den Fehler zeigen als eine zweite Datei anlegen
    private fun volume(uri:Uri):String?=runCatching {resolver.query(uri,arrayOf(android.provider.MediaStore.MediaColumns.VOLUME_NAME),null,null,null)?.use {c->
        val column=c.getColumnIndex(android.provider.MediaStore.MediaColumns.VOLUME_NAME);if(column>=0 && c.moveToFirst()) c.getString(column) else null}}.getOrNull()
    private fun listed(uri:Uri):Boolean?=resolver.query(uri,arrayOf(android.provider.MediaStore.MediaColumns._ID),null,null,null)?.use {it.count>0}
    fun cleanup(id:String) {directory(id).deleteRecursively()}
    // Auftrag nicht mehr lesbar: jede liegengebliebene Sicherung zurückbringen und erst danach löschen
    suspend fun recoverAll(onCopy:(Restored)->Unit={}):Uri? {
        var restored:Uri?=null
        context.filesDir.listFiles {file->file.isDirectory && file.name.startsWith("luma-replacement-")}.orEmpty().forEach {dir->
            val id=dir.name.removePrefix("luma-replacement-")
            if(runCatching {java.util.UUID.fromString(id).toString()==id}.getOrDefault(false)) {recover(id,force=true,onCopy)?.let {restored=it};cleanup(id)}
        }
        return restored
    }
    // Ohne Zeitzone übernimmt Android die Aufnahmezeit nur bei zeitnaher Änderung der Datei: nach dem Überschreiben verlöre ein altes Foto sein Datum.
    // Die Zone ergibt sich aus der Zeit, die Android bisher dafür kennt
    private fun keepZone(uri:Uri,file:File) {
        val column=android.provider.MediaStore.MediaColumns.DATE_TAKEN
        val taken=runCatching {resolver.query(uri,arrayOf(column),null,null,null)?.use {c->val index=c.getColumnIndex(column);if(index>=0 && c.moveToFirst() && !c.isNull(index)) c.getLong(index) else null}}.getOrNull() ?: return
        val exif=androidx.exifinterface.media.ExifInterface(file)
        if(exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL)!=null) return
        val zone=zone(exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL) ?: return,taken) ?: return
        exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL,zone);exif.saveAttributes()
    }
    /** Warum das Original nach einem Abbruch als neue Datei zurückkam. */
    internal enum class Restored(val message:Int) {
        GONE(R.string.overwrite_restored_as_copy),ACCESS(R.string.overwrite_restored_without_access),
        CARD(R.string.overwrite_restored_card_missing),NEWER(R.string.overwrite_restored_newer),
        // Unbekannt, was an der alten Stelle liegt: nie zum Löschen auffordern
        UNSEEN(R.string.overwrite_restored_unseen)
    }
    companion object {
        // Danach gibt es nichts fortzusetzen: der Auftrag endet, sonst sperrte er jeden weiteren Export
        internal val finalFailures=Restored.entries.map {it.message}.toSet()+setOf(R.string.overwrite_full_quality_hint,R.string.overwrite_source_changed,R.string.overwrite_source_missing,R.string.overwrite_edit_changed)
        internal fun zone(local:String,taken:Long):String? {
            val time=runCatching {java.time.LocalDateTime.parse(local.trim(),java.time.format.DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss",java.util.Locale.ROOT))}.getOrNull() ?: return null
            val quarters=Math.round((time.toEpochSecond(java.time.ZoneOffset.UTC)-taken/1000)/900.0)
            return if(quarters !in -56..56) null else java.time.ZoneOffset.ofTotalSeconds((quarters*900).toInt()).id.let {if(it=="Z") "+00:00" else it}
        }
        // Animiertes PNG: der Block „acTL“ steht immer vor den Bilddaten
        internal fun animatedPng(file:File):Boolean=runCatching {java.io.DataInputStream(file.inputStream().buffered()).use(::animated)}.getOrDefault(false)
        private fun animated(input:java.io.DataInputStream):Boolean {
            if(input.readLong()!=-0x76afb1b8f2f5e5f6L) return false
            while(true) {
                val length=input.readInt();val type=input.readInt()
                if(type==0x6163544c) return true
                if(type==0x49444154 || length<0) return false
                var left=length+4L;while(left>0) {val skipped=input.skip(left);if(skipped<=0) return false;left-=skipped}
            }
        }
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
            metadata=MetadataMode.CAMERA_AND_LOCATION)
    }
}

// SHA-256 als Hex; gemeinsam für Überschreiben und Projektschutz, die dieselben Hashes vergleichen
internal fun sha256Hex(input:java.io.InputStream):String=hashStream(input).sha256
internal fun sha256Hex(file:File):String=file.inputStream().use(::sha256Hex)
