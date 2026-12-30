package de.luma.gallery.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.AtomicFile
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// planned: vorab geplanter Zielname; nach einem Prozessende liegt dort höchstens eine halbe oder schon fertige Kopie
internal data class SelectionCopy(val media: GalleryMedia, val target: String? = null, val size: Long = -1, val hash: String? = null, val planned: String? = null, val volume: String? = null)
internal data class SelectionTask(val tree: String, val move: Boolean, val copies: List<SelectionCopy>, val waiting: Boolean = false)
internal class SelectionJournal(context: Context) {
    private val file=AtomicFile(File(context.filesDir,"luma-selection-transfer.json"))
    fun read(): SelectionTask? {
        val backup=File(file.baseFile.path+".bak")
        if(!file.baseFile.exists() && !backup.exists()) return null
        requireMessage((if(backup.exists()) backup else file.baseFile).length()<=8*1024*1024,R.string.file_action_failed)
        val bytes=file.readLocked { it.readBytes() }
        requireMessage(bytes.size<=8*1024*1024,R.string.file_action_failed)
        val o=JSONObject(bytes.toString(Charsets.UTF_8));require(o.getInt("v")==1)
        val a=o.getJSONArray("items");require(a.length() in 1..5000)
        val copies=(0 until a.length()).map { i -> val n=a.getJSONObject(i)
            val uri=Uri.parse(n.getString("uri"));require(uri.scheme=="content")
            val media=GalleryMedia(n.getString("id"),uri,n.getString("name"),n.getString("album"),n.getLong("time"),n.getBoolean("video"),n.getLong("duration"),n.getLong("bytes"))
            val planned=n.optString("planned").takeIf { it.isNotBlank() }?.also { require(it.length<=255 && '/' !in it) }
            SelectionCopy(media,n.optString("target").takeIf { it.isNotBlank() },n.optLong("size",-1),n.optString("hash").takeIf { it.isNotBlank() },planned,n.optString("volume").takeIf { it.isNotBlank() })
        }
        val tree=o.getString("tree");require(Uri.parse(tree).scheme=="content")
        require(copies.map { it.media.uri }.distinct().size==copies.size)
        require(copies.all { it.target==null || Uri.parse(it.target).scheme=="content" && it.size>=0 && it.hash?.matches(Regex("[a-f0-9]{64}"))==true })
        return SelectionTask(tree,o.getBoolean("move"),copies,o.optBoolean("waiting"))
    }
    fun write(task: SelectionTask) {
        val a=JSONArray();task.copies.forEach { n -> val m=n.media
            a.put(JSONObject().put("id",m.id).put("uri",m.uri).put("name",m.name).put("album",m.album).put("time",m.timestamp)
                .put("video",m.isVideo).put("duration",m.durationMs).put("bytes",m.size).put("target",n.target).put("size",n.size).put("hash",n.hash).put("planned",n.planned).put("volume",n.volume))
        }
        val o=JSONObject().put("v",1).put("tree",task.tree).put("move",task.move).put("waiting",task.waiting).put("items",a)
        file.writeJson(o)
    }
    fun delete()=file.delete()
}
data class MoveVerification(val verified:List<GalleryMedia>,val kept:Int)
internal class SelectionTransfer(private val context:Context) {
    // Während des Laufs verschwundene Quellen (von einer anderen App gelöscht): übersprungen statt die Aufgabe für immer zu blockieren
    var skipped=0; private set
    // Beim Verschieben schon im Zielordner: nichts zu tun
    var unchanged=0; private set
    // Fort nur, wenn MediaStore die Zeile nicht mehr kennt und kein Speicher fehlt. Offline, gezogene Karte oder Fehler: unterbrochen
    // statt übersprungen, sonst fielen die Dateien beim späteren Fortsetzen für immer weg. Dokument-Adressen bleiben im Zweifel unterbrochen
    // Nur der eigene Speicher der Datei zählt; ist er unbekannt (schon vor dem Lauf gelöscht), darf gar keiner fehlen
    // Ohne vollen Fotozugriff nennt MediaStore auch vorhandene Dateien nicht: dann gilt keine als fort
    private fun gone(copy:SelectionCopy)=copy.media.uri.authority==android.provider.MediaStore.AUTHORITY && de.luma.gallery.ui.PermissionSetup.media(context) &&
        (copy.volume?.let { volume -> volume==android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY || runCatching { volume in android.provider.MediaStore.getExternalVolumeNames(context) }.getOrDefault(false) } ?: !GalleryRepository(context).volumeMissing()) &&
        runCatching { context.contentResolver.query(copy.media.uri,arrayOf(android.provider.MediaStore.MediaColumns._ID),null,null,null)?.use { it.count==0 } }.getOrNull()==true
    private fun volumes(copies:List<SelectionCopy>):List<SelectionCopy> {
        val open=copies.filter { it.target==null && it.volume==null && it.media.uri.authority==android.provider.MediaStore.AUTHORITY }
        if(open.isEmpty()) return copies
        val known=HashMap<Pair<Boolean,String>,String>()
        open.map { it.media.isVideo }.distinct().forEach { video -> runCatching {
            context.contentResolver.query(mediaCollection(video),arrayOf(android.provider.MediaStore.MediaColumns._ID,android.provider.MediaStore.MediaColumns.VOLUME_NAME),null,null,null)?.use { c ->
                while(c.moveToNext()) if(!c.isNull(1)) known[video to c.getString(0)]=c.getString(1) } } }
        return copies.map { if(it.volume==null) it.copy(volume=known[it.media.isVideo to it.media.uri.lastPathSegment.orEmpty()]) else it }
    }
    private fun inPlace(copy:SelectionCopy,entry:DocumentEntry?)=entry!=null && copy.media.uri.authority==android.provider.MediaStore.AUTHORITY &&
        runCatching { android.provider.MediaStore.getMediaUri(context,entry.uri) }.getOrNull()?.lastPathSegment.let { it!=null && it==copy.media.uri.lastPathSegment }
    suspend fun run(initial:SelectionTask,progress:suspend(DocumentTransferProgress)->Unit):List<GalleryMedia> = withContext(Dispatchers.IO) {
        val journal=SelectionJournal(context);val tools=DocumentTools(context);val root=tools.root(Uri.parse(initial.tree))
        var task=initial
        requireMessage(!task.move || task.copies.all { canManageMedia(it.media) },R.string.local_media_only)
        val listing=tools.children(root)
        val children=listing.map { it.uri.toString() }.toSet()
        val names=listing.mapTo(mutableSetOf()) { it.name.lowercase(java.util.Locale.ROOT) }
        val existing=listing.associateBy { it.name.lowercase(java.util.Locale.ROOT) }
        fun n(copy:SelectionCopy)=copy.media.name.lowercase(java.util.Locale.ROOT)
        if(task.move) {
            // Liegt die Datei schon im Zielordner, entstünde sonst eine „(2)“ und das Original würde gelöscht
            val left=task.copies.filterNot { it.target==null && inPlace(it,existing[n(it)]) };unchanged=task.copies.size-left.size
            if(left.isEmpty()) { journal.delete();return@withContext emptyList() }
            task=task.copy(copies=left)
        }
        task=task.copy(copies=volumes(task.copies))
        // Fehlende Kopie: neu anlegen, sonst scheiterte jedes Fortsetzen daran. Den Inhalt prüft beim Verschieben verifyMove() vor dem Löschen
        task=task.copy(copies=task.copies.map { if(it.target!=null && it.target !in children) it.copy(target=null,size=-1,hash=null) else it })
        // Geplante Kopien mitzählen: sonst wüchse der Ordner über die Grenze und Prüfung oder Fortsetzen scheiterten erst danach.
        // Gleichnamige beim Kopieren nicht: die werden als gleiche Datei übernommen; ein abweichender Inhalt als „(2)“ fängt children() später ab
        requireMessage(listing.size+task.copies.count { it.target==null && (task.move || n(it) !in existing) }<5000,R.string.folder_too_large)
        // Zielnamen einmal vorab planen und sichern: stirbt der Prozess mitten in einer Datei, findet das Fortsetzen sie unter
        // diesem Namen wieder, statt eine „(2)“ daneben zu legen und die halbe Datei unter dem echten Namen liegen zu lassen
        if(task.copies.any { it.target==null && it.planned==null }) {
            val taken=HashSet(names).apply { task.copies.forEach { c -> c.planned?.let { add(it.lowercase(java.util.Locale.ROOT)) } } }
            task=task.copy(copies=task.copies.map { c -> if(c.target==null && c.planned==null) c.copy(planned=DocumentTools.freeName(c.media.name,taken).also { taken+=it.lowercase(java.util.Locale.ROOT) }) else c })
            withContext(NonCancellable) { journal.write(task) }
        }
        task.copies.forEach { c -> c.planned?.let { names+=it.lowercase(java.util.Locale.ROOT) } }
        var saved=android.os.SystemClock.elapsedRealtime();var dirty=false;val missing=HashSet<Int>()
        try {
            task.copies.indices.forEach { i ->
                currentCoroutineContext().ensureActive()
                val n=task.copies[i]
                progress(DocumentTransferProgress(DocumentTransferPhase.COPYING,i,task.copies.size,n.media.name))
                // Das Journal wird beim Kopieren nur alle 2 s geschrieben: eine nach einem Prozessende schon vorhandene gleiche Datei übernehmen statt „(2)“ anzulegen
                val same=if(n.target==null && !task.move) existing[n.media.name.lowercase(java.util.Locale.ROOT)]?.let { entry ->
                    runCatching { tools.fingerprint(entry.uri).takeIf { it==tools.fingerprint(n.media.uri) }?.let { entry to it } }.getOrNull() } else null
                if(same!=null) {
                    task=task.copy(copies=task.copies.toMutableList().also { it[i]=n.copy(target=same.first.uri.toString(),size=same.second.size,hash=same.second.sha256) })
                    dirty=true
                } else if(n.target==null) {
                    val mime=runCatching { context.contentResolver.getType(n.media.uri) }.getOrNull()
                    if(mime==null && gone(n)) { missing+=i;return@forEach }
                    // Kein Typ heißt nicht erreichbar (gezogene Karte, entzogener Zugriff), nicht „kein Bild“
                    requireMessage(mime!=null,R.string.transfer_source_unreachable)
                    requireMessage(mime.orEmpty().let { it.startsWith("image/")||it.startsWith("video/") },R.string.not_media_file)
                    var name=n.planned
                    n.planned?.let { existing[it.lowercase(java.util.Locale.ROOT)] }?.let { left ->
                        val source=tools.fingerprint(n.media.uri,task.move);val found=runCatching { tools.fingerprint(left.uri) }.getOrNull()
                        if(found==source) {
                            task=task.copy(copies=task.copies.toMutableList().also { it[i]=n.copy(target=left.uri.toString(),size=source.size,hash=source.sha256) })
                            dirty=true;return@forEach
                        }
                        // Kleiner als die Quelle und beginnt wie sie: die halbe Kopie des abgebrochenen Laufs. Sonst gehört die Datei nicht uns und bleibt
                        val ours=found!=null && found.size<source.size && tools.startsWith(n.media.uri,found)
                        val removed=ours && runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver,left.uri) }.getOrDefault(false)
                        if(!removed) name=null
                    }
                    // Ein Fehler beim Öffnen zählt nur als übersprungen, wenn die Quelle wirklich fort ist (sonst z. B. Ziel weg: Abbruch wie bisher)
                    val copy=try { tools.copyVerified(DocumentEntry(n.media.uri,n.media.name,mime,0),root,names,task.move,name) }
                        catch(e:java.io.FileNotFoundException) { if(gone(n)) { missing+=i;return@forEach } else throw e }
                    task=task.copy(copies=task.copies.toMutableList().also { it[i]=n.copy(target=copy.uri.toString(),size=copy.fingerprint.size,hash=copy.fingerprint.sha256) })
                    dirty=true
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(task.move || now-saved>=2000) { withContext(NonCancellable) { journal.write(task) };saved=now;dirty=false }
                }
            }
        } finally { if(dirty) withContext(NonCancellable) { runCatching { journal.write(task) } } }
        skipped=missing.size
        if(missing.isNotEmpty()) task=task.copy(copies=task.copies.filterIndexed { i,_ -> i !in missing })
        if(task.copies.isEmpty()) { journal.delete();return@withContext emptyList() }
        // Kopie und Quelle prüft verifyMove() direkt vor dem Löschen noch einmal: hier nicht ein weiteres Mal alles lesen
        if(task.move) { journal.write(task.copy(waiting=true)); task.copies.map { it.media } }
        else { journal.delete();emptyList() }
    }
    // Verwerfen: halbe Kopien eines abgebrochenen Laufs (geplanter Name, kleiner als die Quelle) entfernen; fertige oder fremde Dateien bleiben
    suspend fun dropPartials(task:SelectionTask) = withContext(Dispatchers.IO) {
        val pending=task.copies.filter { it.target==null && it.planned!=null }
        if(pending.isEmpty()) return@withContext
        val tools=DocumentTools(context)
        val byName=runCatching { tools.children(tools.root(Uri.parse(task.tree))) }.getOrNull()?.associateBy { it.name.lowercase(java.util.Locale.ROOT) } ?: return@withContext
        pending.forEach { n -> val left=byName[n.planned!!.lowercase(java.util.Locale.ROOT)] ?: return@forEach
            if(left.size !in 0 until BackupController.existingBytes(context,n.media.uri)) return@forEach
            // Gleichnamige Datei des Nutzers (in der Pause abgelegt) bleibt: gelöscht wird nur, was wie die Quelle beginnt
            val ours=runCatching { tools.fingerprint(left.uri) }.getOrNull()?.let { tools.startsWith(n.media.uri,it) } ?: false
            if(ours) runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver,left.uri) }
        }
    }
    // Neue Bibliotheks-IDs der verschobenen Kopien (alte ID → neue); nicht gefundene fehlen, z. B. noch nicht eingelesen
    // Auch Quellen, die ein früherer, abgebrochener Durchgang schon gelöscht hat: ihr Journal ist gleich weg
    suspend fun movedIds(deleted:Set<String>):Map<String,String> = withContext(Dispatchers.IO) {
        val task=SelectionJournal(context).read() ?: return@withContext emptyMap()
        val dates=HashMap<String,Pair<Long,String>>()
        task.copies.filter { it.target!=null && (it.media.id in deleted || gone(it)) }.mapNotNull { n -> n.target?.let { target ->
            // Eine unlesbare Antwort kostet nur diesen Eintrag, nicht die Zuordnungen aller anderen
            libraryId(context,Uri.parse(target),n.media.isVideo)?.let { id ->
                keptDate(context,id,n.media.timestamp,n.planned ?: n.media.name)?.let { dates[id]=it }
                n.media.id to id } } }.toMap().also { MovedDates(context).record(dates,it.keys) }
    }
    // ids: was der Nutzer im Löschdialog bestätigt. Abgewählte bleiben unberührt, und eine inzwischen gelöschte Quelle
    // blockiert nicht den Rest: ihre fertige Kopie bleibt einfach als Kopie
    // Veränderte oder nicht prüfbare bleiben als Original liegen und werden gezählt, statt das Löschen aller übrigen zu sperren
    suspend fun verifyMove(ids:Set<String>):MoveVerification = withContext(Dispatchers.IO) {
        val task=requireNotNull(SelectionJournal(context).read());require(task.move&&task.waiting)
        val tools=DocumentTools(context);val children=tools.children(tools.root(Uri.parse(task.tree))).map { it.uri.toString() }.toSet()
        val confirmed=task.copies.filter { it.media.id in ids && !gone(it) }
        var failure:Exception?=null
        val verified=confirmed.filter { n -> try {
            requireMessage(n.target in children,R.string.copy_verification_failed)
            val expected=DocumentTools.Fingerprint(n.size,n.hash!!)
            requireMessage(tools.fingerprint(Uri.parse(n.target))==expected,R.string.copy_verification_failed)
            requireMessage(tools.fingerprint(n.media.uri,true)==expected,R.string.copy_source_changed);true
        } catch(e:CancellationException) { throw e } catch(e:Exception) { failure=e;false } }
        if(verified.isEmpty()) failure?.let { throw it }
        MoveVerification(verified.map { it.media },confirmed.size-verified.size)
    }
}
