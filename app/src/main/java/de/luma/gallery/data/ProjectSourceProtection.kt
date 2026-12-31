package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import androidx.room.withTransaction
import de.luma.gallery.model.GalleryMedia
import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock

/** Das überschriebene Medium und alle Adressen, unter denen Projekte es kannten; dort steht jetzt [target]. */
internal data class Redirect(val itemId:String,val addresses:Set<String>,val target:String)

internal class ProjectSourceProtection(private val context:Context,private val database:ProjectDatabase=ProjectDatabase.get(context),
    private val mediaOf:(Uri)->Uri?={runCatching {android.provider.MediaStore.getMediaUri(context,it)}.getOrNull()}) {
    // Die Sicherung liegt zwischen Kopie und Transaktion noch ohne Verweis: das Aufräumen beim Start darf sie dann nicht löschen
    internal companion object {
        private val files=kotlinx.coroutines.sync.Mutex()
        // Ein offener Editor schriebe sonst die alte Adresse zurück oder könnte sein Projekt nicht mehr speichern
        val redirected=kotlinx.coroutines.flow.MutableSharedFlow<Redirect>(extraBufferCapacity=16)
    }
    private val folder get()=File(context.filesDir,"luma-project-sources")
    private fun uri(file:File)=androidx.core.content.FileProvider.getUriForFile(context,"${context.packageName}.project-sources",file).toString()
    private val prefs get()=context.getSharedPreferences("luma",0)
    // Alte Adresse → neue Adresse und neue ID
    private fun redirect(value:Any?,targets:(String)->Pair<String,String>?):Boolean {
        var changed=false
        when(value) {
            is JSONObject -> value.keys().asSequence().toList().forEach {key->
                val child=value.opt(key)
                val target=if(key=="uri" || key=="image") (child as? String)?.let(targets) else null
                if(target!=null) {
                    val (to,id)=target
                    value.put(key,to)
                    if(key=="uri" && value.has("video") && value.has("id")) {value.put("id",id);value.put("demo",false)}
                    changed=true
                } else if(redirect(child,targets)) changed=true
            }
            is JSONArray -> (0 until value.length()).forEach {if(redirect(value.opt(it),targets)) changed=true}
        }
        return changed
    }
    // Dieselbe Datei heißt je nach Herkunft anders: „external“ oder „external_primary“, aus der Dateiauswahl eine Dokument-Adresse.
    // Die Nummer in der Bibliothek ist überall dieselbe
    private fun mediaId(value:String):String? {
        val uri=Uri.parse(value)
        val media=when(uri.authority) {
            android.provider.MediaStore.AUTHORITY -> uri
            "com.android.externalstorage.documents","com.android.providers.media.documents" -> mediaOf(uri)
            // „Downloads“ im Dateiwähler: getMediaUri kennt sie nicht, die Nummer steht aber in der Adresse
            "com.android.providers.downloads.documents" -> uri.lastPathSegment?.removePrefix("msf:")?.takeIf {uri.lastPathSegment!=it && it.all(Char::isDigit)}?.let {Uri.parse("content://media/external/file/$it")}
            else -> null
        } ?: return null
        val path=media.pathSegments
        return media.lastPathSegment?.takeIf {id->path.size>=3 && path[0]!="internal" && path[1] in listOf("images","video","file","downloads") && id.all(Char::isDigit)}
    }
    // originalHash: schon bekannter Hash des Originals (SafeReplacement), spart einen ganzen Lesedurchgang
    // true, wenn Projekte oder Entwürfe umgeleitet wurden
    suspend fun protect(item:GalleryMedia,original:File,taskId:String,originalHash:String?=null):Boolean=withContext(Dispatchers.IO) {files.withLock {
        val backup=File(folder,"$taskId.${original.extension}")
        // Die Adresse ist zugleich die Kennung, wie bei umgezogenen Medien
        val target=uri(backup);val id=target;val own=mediaId(item.uri.toString())
        val known=HashMap<String,Boolean>()
        fun same(value:String)=known.getOrPut(value) {value==item.uri.toString() || own!=null && mediaId(value)==own}
        val targets={value:String->if(same(value)) target to id else null}
        suspend fun pending():Pair<List<ProjectEntity>,List<Pair<String,String>>> {
            val rows=database.projects().all()
            val changed=rows.mapNotNull {row->
                // Ein unlesbares Rezept darf das Überschreiben nicht aufhalten
                val recipe=runCatching {JSONObject(row.recipeJson)}.getOrNull()
                val embedded=recipe!=null && redirect(recipe,targets)
                if(!same(row.sourceUri) && !embedded) null else row.copy(
                    sourceId=if(same(row.sourceUri)) id else row.sourceId,
                    sourceUri=if(same(row.sourceUri)) target else row.sourceUri,
                    isDemo=if(same(row.sourceUri)) false else row.isDemo,
                    recipeJson=if(embedded) recipe.toString() else row.recipeJson)
            }
            val drafts=prefs.all.entries.filter {it.key.startsWith("videoRecipe:") && it.key!="videoRecipe:${item.id}"}.mapNotNull {(key,value)->
                val json=runCatching {JSONObject(value as String)}.getOrNull() ?: return@mapNotNull null
                if(redirect(json,targets)) key to json.toString() else null
            }
            return changed to drafts
        }
        if(pending().let {(changed,drafts)->changed.isEmpty() && drafts.isEmpty()}) return@withLock false
        // Kopieren und Prüfen außerhalb der Transaktion: ein GB-Video sperrte sonst jedes Speichern von Projekten; Unbenutztes räumt cleanupUnused weg
        folder.mkdirs()
        // Unter Android 10 schreibt AtomicFile direkt in die Zieldatei: eine nach Prozessende unvollständige Kopie neu schreiben statt für immer daran zu scheitern
        val expected=originalHash ?: sha256Hex(original)
        if(!backup.exists() || sha256Hex(backup)!=expected) {
            val atomic=AtomicFile(backup);val stream=atomic.startWrite()
            try {original.inputStream().use {it.copyTo(stream)};atomic.finishWrite(stream)} catch(e:Throwable) {atomic.failWrite(stream);throw e}
            require(sha256Hex(backup)==expected)
        }
        database.withTransaction {
            val (changed,drafts)=pending()
            if(changed.isEmpty() && drafts.isEmpty()) return@withTransaction false
            changed.forEach {check(database.projects().replace(it)==1)}
            if(drafts.isNotEmpty()) check(prefs.edit().also {editor->drafts.forEach {(key,value)->editor.putString(key,value)}}.commit())
            true
        }.also {if(it) redirected.emit(Redirect(item.id,known.filterValues {same->same}.keys.toSet(),target))}
    }}
    // Stand eines Rezepts ohne die Adressen: das Umleiten auf die geschützte Kopie ist keine Bearbeitung
    internal fun withoutAddresses(recipe:String)=JSONObject(recipe).also {json->redirect(json) {"" to ""}}.toString()
    // Der gerade offene Editor zieht mit: neue Sitzung mit den neuen Adressen, null wenn ihn der Umzug nicht betrifft
    internal fun moved(session:de.luma.gallery.model.EditorSession,moved:Map<String,String>):de.luma.gallery.model.EditorSession? {
        val recipe=(session.photo?.let(RecipeJson::photo) ?: session.video?.let(RecipeJson::video))?.let(::JSONObject)
        val embedded=recipe!=null && redirect(recipe) {old->moved[old]?.let {it to it}};val source=moved[session.source.id]
        if(!embedded && source==null) return null
        return session.copy(token=java.util.UUID.randomUUID().toString(),source=source?.let {session.source.copy(id=it,uri=Uri.parse(it))} ?: session.source,
            photo=session.photo?.let {if(embedded) RecipeJson.readPhoto(recipe.toString()) else it},video=session.video?.let {if(embedded) RecipeJson.readVideo(recipe.toString()) else it})
    }
    // Verschobene Medien (alte → neue Bibliotheks-ID, zugleich Adresse): Projekte und begonnene Bearbeitungen ziehen mit um
    // guard: umschließt das Schreiben, z. B. mit der Sperre der Projekte; erst nach der eigenen, die eine Sicherung lange halten kann
    suspend fun remap(moved:Map<String,String>,guard:(suspend (suspend ()->Unit)->Unit)?=null)=withContext(Dispatchers.IO) {files.withLock {
        val write:suspend ()->Unit={rewrite(moved)}
        if(guard==null) write() else guard(write)
    }}
    private suspend fun rewrite(moved:Map<String,String>) {
        val targets={old:String->moved[old]?.let {it to it}}
        database.withTransaction {
            database.projects().all().forEach {row->
                // Ein unlesbares Rezept darf den Umzug aller anderen Projekte nicht aufhalten
                val recipe=runCatching {JSONObject(row.recipeJson)}.getOrNull() ?: return@forEach
                val embedded=redirect(recipe,targets);val source=moved[row.sourceUri]
                if(embedded || source!=null) check(database.projects().replace(row.copy(sourceId=source ?: row.sourceId,sourceUri=source ?: row.sourceUri,
                    recipeJson=if(embedded) recipe.toString() else row.recipeJson))==1)
            }
        }
        val stored=prefs.all;val editor=prefs.edit();var changed=false
        for((key,value) in stored) {
            val prefix=listOf("recipe:","videoRecipe:").firstOrNull {key.startsWith(it)} ?: continue
            val json=runCatching {JSONObject(value as String)}.getOrNull() ?: continue
            val embedded=redirect(json,targets);val renamed=moved[key.removePrefix(prefix)]?.let {prefix+it}
            if(!embedded && renamed==null) continue
            changed=true
            if(renamed!=null) editor.remove(key)
            // An der neuen ID schon begonnen: das ist die neuere Bearbeitung
            if(renamed==null || renamed !in stored) editor.putString(renamed ?: key,json.toString())
        }
        if(changed) check(editor.commit())
    }
    suspend fun cleanupUnused()=withContext(Dispatchers.IO) {files.withLock {
        database.withTransaction {
            val rows=database.projects().all()
            val references=rows.map {it.sourceUri}+rows.map {it.recipeJson}+prefs.all.filterKeys {it.startsWith("videoRecipe:")}.values.map {it.toString()}+
                exportJournalTexts(context)
            // Mit den Resten einer abgebrochenen AtomicFile-Kopie (.new, unter Android 10 .bak); maßgeblich ist der Name der Kopie selbst
            folder.listFiles()?.filter {it.isFile && it.name.matches(Regex("[a-f0-9-]{36}\\.(jpg|png|mp4)(\\.new|\\.bak)?"))}?.forEach {file->
                val uri=uri(File(folder,file.name.removeSuffix(".new").removeSuffix(".bak")))
                if(references.none {it==uri || it.contains(uri) || it.contains(uri.replace("/","\\/"))}) file.delete()
            }
        }
    }}
}

internal object VideoGrants {
    private const val KEY="videoGrants"
    private val taken=java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val mutex=kotlinx.coroutines.sync.Mutex()
    private fun prefs(context:Context)=context.getSharedPreferences("luma",0)
    private fun record(context:Context,change:(Set<String>)->Set<String>)=synchronized(this) {val prefs=prefs(context);prefs.edit().putStringSet(KEY,change(prefs.getStringSet(KEY,emptySet())!!.toSet())).apply()}
    fun take(context:Context,uri:Uri) {
        taken+=uri.toString();record(context) {it+uri.toString()}
        context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    internal fun unused(candidates:Collection<String>,texts:List<String>,imports:Set<String>)=candidates.filter {uri->
        val escaped=uri.replace("/","\\/");uri !in imports && texts.none {it.contains(uri) || it.contains(escaped)}
    }
    private suspend fun release(context:Context,candidates:Collection<String>)=withContext(Dispatchers.IO) {
        if(candidates.isEmpty()) return@withContext emptyList<String>()
        val prefs=prefs(context)
        val rows=try {ProjectDatabase.get(context).projects().all()} catch(e:Exception) {if(e is kotlinx.coroutines.CancellationException) throw e;return@withContext emptyList<String>()}
        val texts=prefs.all.values.filterIsInstance<String>()+rows.flatMap {listOf(it.sourceUri,it.recipeJson)}+
            exportJournalTexts(context)
        unused(candidates,texts,prefs.getStringSet("imports",emptySet())!!).onEach {uri->
            runCatching {context.contentResolver.releasePersistableUriPermission(Uri.parse(uri),android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)}
        }
    }
    suspend fun releaseIfUnused(context:Context,uri:Uri)=mutex.withLock {
        val released=release(context,listOf(uri.toString()))
        if(released.isNotEmpty()) {taken-=uri.toString();record(context) {it-uri.toString()}}
    }
    suspend fun sweep(context:Context)=mutex.withLock {
        val recorded=prefs(context).getStringSet(KEY,emptySet())!!.toSet()
        val held=withContext(Dispatchers.IO) {runCatching {context.contentResolver.persistedUriPermissions.map {it.uri.toString()}.toSet()}.getOrDefault(recorded)}
        val released=release(context,recorded.filter {it in held && it !in taken}).toSet()
        val gone=recorded.filter {it !in held && it !in taken}.toSet()
        if(released.isNotEmpty() || gone.isNotEmpty()) record(context) {it-released-gone}
    }
}

// Ein laufender oder abgebrochener Export verweist auf seine Quellen (Schrägstriche im JSON maskiert)
private fun exportJournalTexts(context:Context)=listOf("luma-export.json","luma-export.json.bak").map {File(context.filesDir,it)}.filter {it.isFile}.map {it.readText().replace("\\","")}
