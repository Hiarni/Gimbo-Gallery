package de.luma.gallery.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.os.Build
import android.os.Bundle
import android.Manifest
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import de.luma.gallery.R
import de.luma.gallery.model.canManageMedia
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.localization.messageError
import de.luma.gallery.localization.userMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class CloudRecord(val id:String,val source:String,val target:String,val name:String,val hash:String,val size:Long,val superseded:Boolean=false,val cloudName:String=name,val modified:String?=null,val volume:String?=null,
    // Ohne Standort-Freigabe kopiert: MediaStore lieferte das Foto ohne GPS, nach der Freigabe wird es einmal neu gesichert
    val redacted:Boolean=false)
internal data class CloudLocal(val size:Long,val modified:String?,val volume:String?=null)
internal fun cloudUnchanged(previous:CloudRecord?,local:CloudLocal?,name:String,listed:DocumentEntry?,located:Boolean=false)=previous!=null && !previous.superseded && local!=null && listed!=null && previous.modified!=null &&
    previous.modified==local.modified && previous.size==local.size && previous.name==name && listed.name==previous.cloudName && (listed.size<0 || listed.size==previous.size) && !(previous.redacted && located)
internal fun cloudPriority(previous:CloudRecord?,unchanged:Boolean)=if(unchanged) 2 else if(previous==null) 0 else 1
// Bei gleicher Dringlichkeit kleine Dateien zuerst: ein großes Video am Anfang fräße sonst jedes Zeitfenster im Hintergrund und alles danach bliebe ungesichert
internal fun cloudOrder(ranked:List<Pair<de.luma.gallery.model.GalleryMedia,Int>>)=ranked.sortedWith(compareBy({it.second},{it.first.size}))
internal fun cloudKeepsVolume(volume:String?,mounted:Set<String>)=volume!=null && mounted.isNotEmpty() && volume !in mounted && volume!=android.provider.MediaStore.VOLUME_EXTERNAL
data class CloudStatus(val tree:String?=null,val automatic:Boolean=false,val wifi:Boolean=true,val charging:Boolean=false,
    val mirror:Boolean=true,val hours:Int=24,val photos:Boolean=true,val videos:Boolean=true,val lastSync:Long=0,
    val count:Int=0,val pending:Int=0,val message:String?=null,val destinationName:String?=null)
class CloudBackup(private val context:Context) {
    private val prefs=context.getSharedPreferences("luma-cloud",Context.MODE_PRIVATE)
    private val ledger=android.util.AtomicFile(java.io.File(context.filesDir,"luma-cloud-ledger.json"))
    val states=callbackFlow {
        val listener=android.content.SharedPreferences.OnSharedPreferenceChangeListener { _,_->trySend(status()) }
        prefs.registerOnSharedPreferenceChangeListener(listener);trySend(status())
        awaitClose {prefs.unregisterOnSharedPreferenceChangeListener(listener)}
    }
    fun status()=CloudStatus(prefs.getString("tree",null),prefs.getBoolean("automatic",false),prefs.getBoolean("wifi",true),prefs.getBoolean("charging",false),
        prefs.getBoolean("mirror",true),prefs.getInt("hours",24).coerceIn(1,24),prefs.getBoolean("photos",true),prefs.getBoolean("videos",true),prefs.getLong("last",0),
        prefs.getInt("count",0),prefs.getInt("pending",0),prefs.getString("message",null),prefs.getString("destination",null))
    fun save(value:CloudStatus) {
        require(value.hours in 1..24)
        prefs.edit {putBoolean("automatic",value.automatic);putBoolean("wifi",value.wifi);putBoolean("charging",value.charging);putBoolean("mirror",value.mirror)
            putInt("hours",value.hours);putBoolean("photos",value.photos);putBoolean("videos",value.videos)}
        CloudScheduler.configure(context,value)
    }
    suspend fun choose(tree:Uri)=mutex.withLock {
        requireMessage(!status().automatic,R.string.cloud_disable_first)
        context.contentResolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val old=prefs.getString("tree",null)
        try {
            val tools=DocumentTools(context);val root=tools.describe(tools.root(tree))
            requireMessage(root.canCreate,R.string.provider_action_unsupported)
            val known=prefs.getString("root",null)
            // Den eigenen Ordner direkt abfragen: den ganzen gewählten Ordner aufzulisten scheitert ab 5.000 Einträgen
            val stale=old==tree.toString() && known!=null && tools.find(Uri.parse(known))?.directory!=true
            val provider=context.packageManager.resolveContentProvider(tree.authority.orEmpty(),0)?.loadLabel(context.packageManager)?.toString().orEmpty()
            prefs.edit(commit=true) {putString("tree",tree.toString());putString("destination",listOf(provider,root.name).filter {it.isNotBlank()}.joinToString(" · "));remove("message")
                if(old!=tree.toString() || stale) {ledger.delete();remove("root");remove("leftovers");remove("inflight");remove("ledger");putInt("count",0);putInt("pending",0);putLong("last",0)} }
        } catch(e:Exception) {if(old!=tree.toString()) releaseUnusedPermission(context,tree);throw e}
        if(old!=null && old!=tree.toString()) releaseUnusedPermission(context,Uri.parse(old))
    }
    internal fun records():List<CloudRecord> {
        val backup=java.io.File(ledger.baseFile.path+".bak")
        val text=if(ledger.baseFile.exists() || backup.exists()) {
            require((if(backup.exists()) backup else ledger.baseFile).length()<=MAX_BYTES);ledger.openRead().use {it.readBytes().toString(Charsets.UTF_8)}
        } else prefs.getString("ledger","[]")!!
        require(text.length<=MAX_BYTES)
        val a=JSONArray(text);require(a.length()<=MAX_LEDGER)
        return (0 until a.length()).map { i->val o=a.getJSONObject(i)
            CloudRecord(o.getString("id"),o.getString("source"),o.getString("target"),o.getString("name"),o.getString("hash"),o.getLong("size"),o.optBoolean("old"),o.optString("cloudName",o.getString("name")),
                o.optString("modified").takeIf {it.isNotEmpty()},o.optString("volume").takeIf {it.isNotEmpty()},o.optBoolean("redacted"))
        }
    }
    private fun write(records:List<CloudRecord>,pending:Int=prefs.getInt("pending",0)) {
        val a=JSONArray();records.forEach { n->a.put(JSONObject().put("id",n.id).put("source",n.source).put("target",n.target).put("name",n.name).put("hash",n.hash).put("size",n.size).put("old",n.superseded).put("cloudName",n.cloudName)
            .put("modified",n.modified).put("volume",n.volume).apply {if(n.redacted) put("redacted",true)}) }
        val bytes=a.toString().toByteArray(Charsets.UTF_8);requireMessage(bytes.size<=MAX_BYTES,R.string.cloud_limit)
        try {ledger.writeAtomically(bytes)} catch(_:java.io.IOException) {messageError(R.string.storage_unavailable)}
        requireMessage(prefs.edit().remove("ledger").putInt("count",records.count {!it.superseded}).putInt("pending",pending).commit(),R.string.storage_unavailable)
    }
    private fun local(media:List<de.luma.gallery.model.GalleryMedia>):Map<String,CloudLocal> {
        val wanted=media.mapTo(HashSet()) {it.uri.toString()};val result=HashMap<String,CloudLocal>()
        for(video in listOf(false,true)) {
            val collection=mediaCollection(video)
            try {context.contentResolver.query(collection,arrayOf(MediaStore.MediaColumns._ID,MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.DATE_MODIFIED,MediaStore.MediaColumns.VOLUME_NAME),null,null,null)?.use { c->
                while(c.moveToNext()) {
                    val key=android.content.ContentUris.withAppendedId(collection,c.getLong(0)).toString();if(key !in wanted) continue
                    result[key]=CloudLocal(if(c.isNull(1)) -1 else c.getLong(1),if(c.isNull(2) || c.getLong(2)<=0) null else "m:${c.getLong(2)}",if(c.isNull(3)) null else c.getString(3))
                }
            }} catch(e:CancellationException) {throw e} catch(_:Exception) {}
        }
        media.filter {it.uri.authority!=MediaStore.AUTHORITY && it.uri.toString() !in result}.forEach { m->
            try {context.contentResolver.query(m.uri,arrayOf(android.provider.OpenableColumns.SIZE,DocumentsContract.Document.COLUMN_LAST_MODIFIED),null,null,null)?.use { c->
                if(c.moveToFirst()) result[m.uri.toString()]=CloudLocal(if(c.isNull(0)) -1 else c.getLong(0),if(c.isNull(1) || c.getLong(1)<=0) null else "d:${c.getLong(1)}")
            }} catch(e:CancellationException) {throw e} catch(_:Exception) {}
        }
        return result
    }
    fun message(value:String) {prefs.edit {putString("message",value)}}
    private suspend fun root():Uri {
        val tree=Uri.parse(requireNotNull(status().tree));val tools=DocumentTools(context);val parent=tools.root(tree)
        val known=prefs.getString("root",null)?.let(Uri::parse)
        if(known!=null) {
            requireMessage(tools.find(known)?.directory==true,R.string.cloud_folder_changed)
            return known
        }
        // Zufälliger Name, daher ohne Auflisten des gewählten Ordners (der Fotos-Ordner eines Anbieters hat oft Zehntausende Einträge)
        val created=withContext(Dispatchers.IO) {requireNotNull(DocumentsContract.createDocument(context.contentResolver,parent,DocumentsContract.Document.MIME_TYPE_DIR,
            "Gimbo-Galerie-Backup-${UUID.randomUUID().toString().take(8)}"))}
        requireMessage(prefs.edit().putString("root",created.toString()).commit(),R.string.storage_unavailable)
        return created
    }
    private fun leftovers():Set<String> = prefs.getStringSet("leftovers",null).orEmpty().toSet()
    // Beendet zugleich die Vormerkung der laufenden Kopie
    private fun leftovers(uris:Set<String>) {prefs.edit().remove("inflight").apply {if(uris.isEmpty()) remove("leftovers") else putStringSet("leftovers",uris)}.commit()}
    // Name des eigenen Zielordners (zufällig, daher eindeutig): liegt er im Gerätespeicher oder auf der SD-Karte, stehen die Kopien selbst in der Bibliothek
    private suspend fun ownFolder():String? = prefs.getString("root",null)?.let {DocumentTools(context).find(Uri.parse(it))?.name}
    private fun inside(path:String?,own:String?)=own!=null && "/$own/" in "/$path/"
    private fun partialAccess()=Build.VERSION.SDK_INT>=34 && ContextCompat.checkSelfPermission(context,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)==PackageManager.PERMISSION_GRANTED
    suspend fun synchronize(progress:suspend(Int,Int,String)->Unit={_,_,_->})=mutex.withLock {
        val config=status();requireMessage(config.tree!=null,R.string.cloud_choose_folder)
        val kinds=listOf(false,true).filter {if(it) config.videos else config.photos};val limited=kinds.any {!fullAccess(it)}
        val own=ownFolder();val (copies,library)=GalleryRepository(context).loadLibrary().partition {inside(it.folder,own)}
        val media=library.filter {if(it.isVideo) config.videos else config.photos}
        // Ohne Freigabe liefert MediaStore einfach nichts: das wäre sonst eine „erfolgreiche“ Sicherung ohne Dateien. Einzeln hinzugefügte Dateien gehen auch so
        requireMessage(media.isNotEmpty() || !limited || partialAccess() || kinds.any(::fullAccess),R.string.cloud_access_missing)
        val tools=DocumentTools(context);val folder=root();var records=records()
        val located=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_MEDIA_LOCATION)==PackageManager.PERMISSION_GRANTED
        val listing=tools.children(folder,MAX_LEDGER+LIMIT)
        val currentTargets=listing.associateBy {it.uri.toString()}
        val names=listing.mapTo(mutableSetOf()) {it.name.lowercase(java.util.Locale.ROOT)}
        // Eine Kopie, die ein Prozessende (Neustart, Update) mitten im Schreiben traf, ohne Eintrag wegräumen: sonst bliebe sie für immer liegen
        // Ebenso Reste, die sich nach einem Fehler nicht löschen ließen (Ziel war weg): vorgemerkt, bis das Löschen gelingt
        val stale=leftovers();val inflight=prefs.getString("inflight",null)
        val cutOff=if(stale.isEmpty() && inflight==null) emptySet() else {
            val kept=records.mapTo(HashSet()) {it.target}
            val (removed,stuck)=listing.filter {(it.name==inflight || it.uri.toString() in stale) && !it.directory && it.uri.toString() !in kept}.partition {runCatching {DocumentsContract.deleteDocument(context.contentResolver,it.uri)}.getOrDefault(false)}
            names-=removed.map {it.name.lowercase(java.util.Locale.ROOT)}.toSet()
            leftovers(stuck.map {it.uri.toString()}.toSet());removed.toSet()
        }
        val byName=listing.filter {!it.directory && it.size>=0 && it !in cutOff}.groupBy {it.name}
        val states=withContext(Dispatchers.IO) {local(media)};val keys=media.mapTo(HashSet()) {it.uri.toString()}
        var dirty=false
        // Früher als eigene Fotos mitgesicherte Kopien: überzählig, über „Löschungen prüfen“ entfernbar
        val copied=copies.mapTo(HashSet()) {it.uri.toString()}
        if(records.any {!it.superseded && it.source in copied}) {records=records.map {if(it.source in copied) it.copy(superseded=true) else it};dirty=true}
        if(!config.mirror && records.any {it.superseded}) {records=records.filter {!it.superseded};dirty=true}
        // Einträge ohne Kopie und ohne lebende Quelle (z. B. Abbruch beim Löschen) fallen weg, bevor ein neuer gleichnamiger Ziel-Uri sie erben kann
        records.filter {it.target !in currentTargets && (it.superseded || it.source !in keys)}.takeIf {it.isNotEmpty()}?.let {gone->records=records-gone.toSet();dirty=true}
        val active=records.filter {!it.superseded}.associateBy {it.source}.toMutableMap()
        val referenced=records.mapTo(mutableSetOf()) {it.target}
        // Einträge, deren Quelle fort ist, deren Kopie aber noch liegt: Verschieben gibt der Datei eine neue Adresse, ihr Eintrag zieht mit statt neu hochzuladen
        val mounted=try {MediaStore.getExternalVolumeNames(context)} catch(_:Exception) {emptySet()}
        val orphans=records.filter {!it.superseded && it.source !in keys && !cloudKeepsVolume(it.volume,mounted) && currentTargets[it.target]?.name==it.cloudName}.groupByTo(HashMap()) {it.name}
        val ranked=media.map {m->val previous=active[m.uri.toString()];m to cloudPriority(previous,cloudUnchanged(previous,states[m.uri.toString()],m.name,previous?.let {currentTargets[it.target]},located))}.let(::cloudOrder)
        // Über dem Limit Neues und Geändertes zuerst sichern; der Rest folgt im nächsten Lauf
        val ordered=ranked.take(LIMIT).map {it.first};val deferred=ranked.drop(LIMIT).count {it.second<2};var skipped=0;var failed=0
        var saved=android.os.SystemClock.elapsedRealtime()
        // Das Ledger wird ganz neu geschrieben: je größer, desto seltener (bei 30.000 Einträgen alle 32 s)
        fun save(force:Boolean) {val now=android.os.SystemClock.elapsedRealtime();if(dirty && (force || now-saved>=2000+records.size)) {write(records);dirty=false;saved=now}}
        fun replace(old:CloudRecord,updated:CloudRecord) {records=records.map {if(it.id==old.id) updated else it};active[updated.source]=updated;dirty=true;save(false)}
        try {
            ordered.forEachIndexed { i,m ->
                currentCoroutineContext().ensureActive();progress(i,ordered.size,m.name)
                val key=m.uri.toString();val state=states[key];val previous=active[key];val listed=previous?.let {currentTargets[it.target]}
                try {
                    if(cloudUnchanged(previous,state,m.name,listed,located)) {
                        if(state?.volume!=null && previous!!.volume!=state.volume) replace(previous,previous.copy(volume=state.volume))
                        return@forEachIndexed
                    }
                    val intact=previous!=null && listed!=null && listed.name==previous.cloudName && (listed.size<0 || listed.size==previous.size)
                    val adoptable=byName[copyName(m.name)].orEmpty().filter {it.uri.toString() !in referenced}
                    val moved=if(previous==null) orphans[m.name].orEmpty().filter {state==null || state.size==it.size} else emptyList()
                    val hash=if(previous!=null || adoptable.isNotEmpty() || moved.isNotEmpty()) tools.fingerprint(m.uri) else null
                    moved.firstOrNull {it.hash==hash?.sha256 && it.size==hash.size && currentTargets.getValue(it.target).size.let {size->size<0 || size==it.size}}?.let {old->
                        orphans.getValue(m.name).remove(old)
                        replace(old,old.copy(source=key,modified=state?.takeIf {it.size==hash!!.size}?.modified,volume=state?.volume,redacted=old.redacted && !located))
                        return@forEachIndexed
                    }
                    if(intact && hash!=null && previous!!.hash==hash.sha256 && previous.size==hash.size && previous.name==m.name) {
                        replace(previous,previous.copy(modified=state?.takeIf {it.size==hash.size}?.modified,volume=state?.volume ?: previous.volume,redacted=previous.redacted && !located))
                        return@forEachIndexed
                    }
                    // Unterscheidet nur der fehlende Standort die alte Kopie, wird sie ersetzt statt als alte Fassung behalten: sonst lägen nach der Freigabe alle Fotos doppelt in der Cloud
                    val upgrade=intact && hash!=null && previous!!.redacted && located && previous.name==m.name && redactedHash(m.uri)==previous.hash
                    if(records.size>=MAX_LEDGER && !config.mirror && !upgrade) records.firstOrNull {it.source !in keys}?.let {old->records=records-old;orphans[old.name]?.remove(old);dirty=true}
                    if(records.size>=MAX_LEDGER && !upgrade) {skipped++;return@forEachIndexed}
                    val adopted=if(hash==null) null else adoptable.firstOrNull {it.size==hash.size && tools.fingerprint(it.uri)==hash}
                    val created=if(adopted!=null) adopted.uri to hash!! else {
                        val mime=context.contentResolver.getType(m.uri).orEmpty();requireMessage(mime.startsWith("image/")||mime.startsWith("video/"),R.string.not_media_file)
                        val planned=DocumentTools.freeName(m.name,names)
                        requireMessage(prefs.edit().putString("inflight",planned).commit(),R.string.storage_unavailable)
                        var stuck=emptySet<String>()
                        val copy=try {tools.copyVerified(DocumentEntry(m.uri,m.name,mime,0),folder,names,fixed=planned,onLeftover={stuck=setOf(it.toString())})} finally {leftovers(leftovers()+stuck)}
                        if(hash!=null && copy.fingerprint!=hash) {
                            // Quelle hat sich beim Kopieren geändert: Kopie ohne Eintrag nicht liegen lassen, sonst legte jeder Lauf eine weitere an
                            withContext(NonCancellable) {if(!runCatching {DocumentsContract.deleteDocument(context.contentResolver,copy.uri)}.getOrDefault(false)) leftovers(leftovers()+copy.uri.toString())}
                            messageError(R.string.copy_source_changed)
                        }
                        copy.uri to copy.fingerprint
                    }
                    val record=CloudRecord(UUID.randomUUID().toString(),key,created.first.toString(),m.name,created.second.sha256,created.second.size,cloudName=adopted?.name ?: tools.describe(created.first).name,
                        modified=state?.takeIf {it.size==created.second.size}?.modified,volume=state?.volume,redacted=!located && OriginalStreams.eligible(m.uri))
                    val replaced=upgrade && withContext(NonCancellable) {runCatching {DocumentsContract.deleteDocument(context.contentResolver,Uri.parse(previous!!.target))}.getOrDefault(false)}
                    records=records.mapNotNull {if(it.id==previous?.id) it.takeIf {intact && config.mirror && !replaced && records.size<MAX_LEDGER}?.copy(superseded=true) else it}+record
                    active[key]=record;referenced+=record.target;dirty=true;save(false)
                } catch(e:CancellationException) {throw e} catch(e:Exception) {
                    // Eine unlesbare Quelle (veralteter MediaStore-Eintrag) überspringen; fehlender Zielordner und volles Verzeichnis bleiben endgültig
                    if(e is de.luma.gallery.localization.ResourceFailure && e.messageRes in listOf(R.string.cloud_limit,R.string.storage_unavailable)) throw e
                    // Ziel voll: jede weitere Datei scheitert genauso, also abbrechen statt alle einzeln als fehlgeschlagen zu zählen
                    if(generateSequence<Throwable>(e) {it.cause}.any {it is android.system.ErrnoException && it.errno==android.system.OsConstants.ENOSPC}) messageError(R.string.storage_unavailable)
                    requireMessage(tools.find(folder)?.directory==true,R.string.cloud_folder_changed)
                    failed++
                }
            }
        } finally {withContext(NonCancellable) {runCatching {save(true)}}}
        val pending=if(config.mirror) candidates(records).size else 0
        val strings=de.luma.gallery.localization.localizedResources(context)
        val notes=listOfNotNull(failed.takeIf {it>0}?.let {strings.getQuantityString(R.plurals.vault_items_failed,it,it)},skipped.takeIf {it>0}?.let {strings.getQuantityString(R.plurals.cloud_skipped,it,it)},
            deferred.takeIf {it>0}?.let {strings.getQuantityString(R.plurals.cloud_deferred,it,it)},if(limited) strings.getString(R.string.limited_access_hint) else null)
        write(records,pending);prefs.edit {putLong("last",System.currentTimeMillis());if(notes.isEmpty()) remove("message") else putString("message",notes.joinToString(" "))};progress(ordered.size,ordered.size,"")
    }
    private fun fullAccess(video:Boolean):Boolean {
        val permission=if(Build.VERSION.SDK_INT>=33) {if(video) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_MEDIA_IMAGES} else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context,permission)==PackageManager.PERMISSION_GRANTED
    }
    // Prüfsumme der Fassung ohne Standort, wie sie ohne Freigabe gesichert wurde
    private suspend fun redactedHash(uri:Uri):String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use {hashWhileActive(it).sha256}
        }.getOrElse {if(it is CancellationException) throw it;null}
    }
    private suspend fun candidates(records:List<CloudRecord>):List<CloudRecord> = withContext(Dispatchers.IO) {
        if(!status().mirror) return@withContext emptyList()
        val args=Bundle().apply {if(Build.VERSION.SDK_INT>=30) {putInt(MediaStore.QUERY_ARG_MATCH_TRASHED,MediaStore.MATCH_INCLUDE);putInt(MediaStore.QUERY_ARG_MATCH_PENDING,MediaStore.MATCH_INCLUDE)}}
        // Verschobene Dateien haben eine neue Adresse, und erst der nächste Abgleich zieht ihren Eintrag um: bis dahin ist die Kopie keine Löschung
        val own=ownFolder();val owned=records.filter {!it.superseded}.mapTo(HashSet()) {it.source};val untracked=HashSet<Pair<String?,Long>>()
        val existing=listOf(false,true).associateWith {video->
            val collection=mediaCollection(video)
            try {context.contentResolver.query(collection,arrayOf("_id",MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.RELATIVE_PATH),args,null)?.use {c->HashSet<String>().apply {while(c.moveToNext()) {
                val key=android.content.ContentUris.withAppendedId(collection,c.getLong(0)).toString();add(key)
                if(key !in owned && !inside(c.getString(3),own)) untracked+=c.getString(1) to c.getLong(2)
            }}}}
            catch(e:CancellationException) {throw e} catch(_:Exception) {null}
        }
        val mounted=try {MediaStore.getExternalVolumeNames(context)} catch(_:Exception) {emptySet()}
        records.filter { n ->
            if(n.superseded) true
            else Uri.parse(n.source).let {uri->
                val video=uri.pathSegments.getOrNull(1)=="video"
                canManageMedia(de.luma.gallery.model.GalleryMedia(n.source,uri,n.name,"",0,isVideo=video)) && fullAccess(video) && existing[video]?.contains(n.source)==false && (n.name to n.size) !in untracked && !cloudKeepsVolume(n.volume,mounted)
            }
        }
    }
    suspend fun deletionReview():List<Pair<String,String>> = mutex.withLock {candidates(records()).map {it.id to it.name}}
    // Das Ergebnis bleibt als Meldung der Cloud-Karte gespeichert: das Löschen läuft weiter, wenn die Seite beim Drehen verschwindet
    // Ein späteres erfolgreiches Löschen nimmt nur die eigene alte Fehlermeldung weg, nicht die Hinweise des Abgleichs
    suspend fun deleteConfirmed(ids:Set<String>) {
        try {deleteLocked(ids)} catch(e:Exception) {
            if(e !is kotlinx.coroutines.CancellationException) e.userMessage(de.luma.gallery.localization.localizedResources(context),R.string.cloud_failed).let {
                prefs.edit {putString("message",it);putString("deleteMessage",it)}
            }
            throw e
        }
        prefs.edit {if(prefs.getString("message",null)==prefs.getString("deleteMessage",null)) remove("message");remove("deleteMessage")}
    }
    private suspend fun deleteLocked(ids:Set<String>)=mutex.withLock {
        val tools=DocumentTools(context);val folder=root();val records=records();val allowed=candidates(records).associateBy {it.id}
        val children=tools.children(folder,MAX_LEDGER+LIMIT).associateBy {it.uri.toString()}
        // Ledger höchstens alle 2 s (plus 1 ms je Eintrag) schreiben; geht ein Stand verloren, fehlt nur das Ziel und synchronize verwirft den Eintrag vor dem nächsten Kopieren
        val removed=HashSet<String>();var dirty=false;var saved=android.os.SystemClock.elapsedRealtime();var kept=0
        fun remaining()=records.filter {it.id !in removed}
        try {
            for(id in ids) {
                currentCoroutineContext().ensureActive();val n=allowed[id]?:continue
                if(children[n.target]==null) {removed+=id;dirty=true;continue}
                // Umbenannte oder geänderte Kopie gehört jetzt dem Nutzer: behalten und mit den übrigen weitermachen, am Ende einmal melden
                val target=Uri.parse(n.target)
                if(children[n.target]?.name!=n.cloudName || tools.fingerprint(target)!=DocumentTools.Fingerprint(n.size,n.hash)) {kept++;continue}
                withContext(NonCancellable+Dispatchers.IO) {
                    requireMessage(DocumentsContract.deleteDocument(context.contentResolver,target),R.string.provider_action_unsupported)
                    removed+=id;dirty=true
                    val now=android.os.SystemClock.elapsedRealtime();if(now-saved>=2000+records.size) {write(remaining());dirty=false;saved=now}
                }
            }
        } catch(e:Throwable) {if(dirty) withContext(NonCancellable) {runCatching {write(remaining())}};throw e}
        val left=remaining();write(left,candidates(left).size)
        requireMessage(kept==0,R.string.cloud_conflict)
    }
    companion object {
        // Für Aufgaben, die nicht mit der Oberfläche enden dürfen (bestätigtes Löschen)
        internal val detached=kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+Dispatchers.IO)
        private val mutex=Mutex()
        // Läuft gerade eine Sicherung? Das Update wartet dann, statt sie mitten in einer Datei abzubrechen
        internal val running get()=mutex.isLocked
        const val LIMIT=20_000;const val MAX_LEDGER=30_000;private const val MAX_BYTES=24*1024*1024}
}
