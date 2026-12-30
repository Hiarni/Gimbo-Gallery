package de.luma.gallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import de.luma.gallery.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class AnalysisKind { DUPLICATES, MOODS }
enum class AnalysisStatus { QUEUED, RUNNING, PAUSED, FAILED, COMPLETE }
data class AnalysisTask(val id:String,val kind:AnalysisKind,val similar:Boolean,val archived:Boolean,val status:AnalysisStatus,
    val comparing:Boolean=false,val done:Int=0,val total:Int=0,val error:String?=null) {
    val active get()=status==AnalysisStatus.QUEUED || status==AnalysisStatus.RUNNING
}
data class AnalysisSnapshot(val task:AnalysisTask?=null,val report:DuplicateReport?=null,val moods:List<MoodPhoto>?=null,val error:String?=null)

/** Alle teilen sich eine Verbindung: ein langer Start der Duplikatsuche ließ die Stimmungsanalyse sonst nach 2,5 s mit „database is locked“ scheitern. */
internal class AnalysisStore(context:Context):AutoCloseable {
    private val database=shared(context)
    private val readableDatabase get()=database.readableDatabase
    private val writableDatabase get()=database.writableDatabase
    override fun close() {} // bleibt für die anderen offen
    private companion object {
        private var open:Pair<String,Database>?=null
        fun shared(context:Context):Database=synchronized(this) {
            val path=context.applicationContext.getDatabasePath("gimbo-analysis.db").path
            open?.takeIf {it.first==path}?.second ?: Database(context).also {open?.second?.close();open=path to it}
        }
    }
    private class Database(context:Context):SQLiteOpenHelper(context.applicationContext,"gimbo-analysis.db",null,2) {
    init {setWriteAheadLoggingEnabled(true)} // viele kleine Schreibvorgänge während der Suche, dazu parallele Leser
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL("CREATE TABLE jobs (kind TEXT PRIMARY KEY, id TEXT NOT NULL, similar INTEGER NOT NULL, archived INTEGER NOT NULL, status TEXT NOT NULL, comparing INTEGER NOT NULL, done INTEGER NOT NULL, total INTEGER NOT NULL, error TEXT, result TEXT)")
        db.execSQL("CREATE TABLE sources (job TEXT NOT NULL, position INTEGER NOT NULL, media TEXT NOT NULL, PRIMARY KEY(job, position))")
        db.execSQL("CREATE TABLE checkpoints (job TEXT NOT NULL, phase TEXT NOT NULL, key TEXT NOT NULL, value TEXT, PRIMARY KEY(job, phase, key))")
        db.execSQL("CREATE TABLE groups_found (job TEXT NOT NULL, position INTEGER NOT NULL, id TEXT NOT NULL, kind TEXT NOT NULL, PRIMARY KEY(job, position))")
        db.execSQL("CREATE TABLE members_found (job TEXT NOT NULL, group_position INTEGER NOT NULL, position INTEGER NOT NULL, value TEXT NOT NULL, PRIMARY KEY(job, group_position, position))")
        createPrints(db)
    }
    // Bleibt über die einzelne Suche hinaus: ein unverändertes Foto muss man nicht bei jeder Suche wieder lesen
    private fun createPrints(db:SQLiteDatabase)=db.execSQL("CREATE TABLE prints (phase TEXT NOT NULL, key TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(phase, key))")
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        // Bildprüfwerte hingen bis Version 1 am Inhalt statt am Foto; eine unterbrochene Suche berechnet sie neu
        if(oldVersion<2) {createPrints(db);db.execSQL("DELETE FROM checkpoints WHERE phase='visual'")}
    }
    }
    fun task(kind:AnalysisKind):AnalysisTask? = readableDatabase.query("jobs",null,"kind=?",arrayOf(kind.name),null,null,null).use { c ->
        if(!c.moveToFirst()) null else AnalysisTask(c.getString(c.getColumnIndexOrThrow("id")),kind,c.getInt(c.getColumnIndexOrThrow("similar"))!=0,
            c.getInt(c.getColumnIndexOrThrow("archived"))!=0,AnalysisStatus.valueOf(c.getString(c.getColumnIndexOrThrow("status"))),
            c.getInt(c.getColumnIndexOrThrow("comparing"))!=0,c.getInt(c.getColumnIndexOrThrow("done")),c.getInt(c.getColumnIndexOrThrow("total")),
            c.getString(c.getColumnIndexOrThrow("error")))
    }
    private fun transaction(block:()->Unit) {val db=writableDatabase;db.beginTransaction();try {block();db.setTransactionSuccessful()} finally {db.endTransaction()}}
    fun create(kind:AnalysisKind,media:List<GalleryMedia>,similar:Boolean=false,archived:Boolean=false):AnalysisTask {
        val task=AnalysisTask(UUID.randomUUID().toString(),kind,similar,archived,AnalysisStatus.QUEUED,total=media.size)
        transaction {
            clearRows(kind)
            writableDatabase.insertOrThrow("jobs",null,ContentValues().apply {
                put("kind",kind.name);put("id",task.id);put("similar",if(similar) 1 else 0);put("archived",if(archived) 1 else 0)
                put("status",task.status.name);put("comparing",0);put("done",0);put("total",media.size)
            })
            media.forEachIndexed {index,item->writableDatabase.insertOrThrow("sources",null,ContentValues().apply {
                put("job",task.id);put("position",index);put("media",json(item).toString())
            })}
        }
        return task
    }
    // Ordner für die Anzeige, Änderungszeit und Drehung für die gemerkten Prüfwerte
    private fun json(media:GalleryMedia)=RecipeJson.media(media).put("folder",media.folder).put("modified",media.dateModified).put("orientation",media.orientation)
    private fun media(json:JSONObject)=RecipeJson.readMedia(json).let {it.copy(folder=json.optString("folder",it.album),dateModified=json.optLong("modified"),orientation=json.optInt("orientation"))}
    fun sources(task:AnalysisTask):List<GalleryMedia> = readableDatabase.query("sources",arrayOf("media"),"job=?",arrayOf(task.id),null,null,"position").use { c ->
        buildList {while(c.moveToNext()) add(media(JSONObject(c.getString(0))))}
    }
    fun clear(kind:AnalysisKind)=transaction {clearRows(kind)}
    private fun clearRows(kind:AnalysisKind) {
        task(kind)?.let {task->listOf("sources","checkpoints","groups_found","members_found").forEach {writableDatabase.delete(it,"job=?",arrayOf(task.id))}}
        writableDatabase.delete("jobs","kind=?",arrayOf(kind.name))
    }
    fun transition(task:AnalysisTask,status:AnalysisStatus,error:String?=null):Boolean = writableDatabase.update("jobs",ContentValues().apply {
        put("status",status.name);put("error",error)
    },"id=? AND status=?",arrayOf(task.id,task.status.name))==1
    // Ohne vorher gelesenen Status: der Dienst kann ihn im selben Moment wechseln, und die Pause ginge verloren
    fun pause(kind:AnalysisKind) {
        writableDatabase.update("jobs",ContentValues().apply {put("status",AnalysisStatus.PAUSED.name);putNull("error")},"kind=? AND status IN (?,?)",arrayOf(kind.name,AnalysisStatus.QUEUED.name,AnalysisStatus.RUNNING.name))
    }
    fun progress(task:AnalysisTask,comparing:Boolean,done:Int,total:Int) {
        writableDatabase.update("jobs",ContentValues().apply {put("comparing",if(comparing) 1 else 0);put("done",done);put("total",total)},
            "id=? AND status IN (?,?)",arrayOf(task.id,AnalysisStatus.QUEUED.name,AnalysisStatus.RUNNING.name))
    }
    fun checkpoint(task:AnalysisTask,phase:String,key:String):Pair<Boolean,JSONObject?> = readableDatabase.query("checkpoints",arrayOf("value"),
        "job=? AND phase=? AND key=?",arrayOf(task.id,phase,key),null,null,null).use {c->
        if(!c.moveToFirst()) false to null else true to c.getString(0)?.let(::JSONObject)
    }
    fun saveCheckpoint(task:AnalysisTask,phase:String,key:String,value:JSONObject?) {
        writableDatabase.insertWithOnConflict("checkpoints",null,ContentValues().apply {put("job",task.id);put("phase",phase);put("key",key);put("value",value?.toString())},SQLiteDatabase.CONFLICT_REPLACE)
    }
    // Vor riskanter Arbeit „ohne Ergebnis“ vormerken: stürzt der native Decoder ab, überspringt der nächste Lauf das Bild, statt wieder daran zu sterben.
    // Pause oder Abbruch nehmen die Vormerkung zurück, sonst bliebe das Bild nach dem Fortsetzen ohne Ergebnis
    internal suspend fun <T> markedWhile(task:AnalysisTask,phase:String,key:String,work:suspend ()->T):T {
        saveCheckpoint(task,phase,key,null)
        return try {work()} catch(e:kotlinx.coroutines.CancellationException) {
            writableDatabase.delete("checkpoints","job=? AND phase=? AND key=?",arrayOf(task.id,phase,key));throw e
        }
    }
    // Ohne bekannte Änderungszeit oder Größe ließe sich ein geändertes Foto nicht erkennen: dann gilt der Prüfwert nur für diese Suche
    private fun printKey(media:GalleryMedia)=if(media.dateModified>0 && media.size>0) "${media.uri}|${TileCache.stamp(media)}" else null
    private fun print(phase:String,media:GalleryMedia):JSONObject? = printKey(media)?.let {key->readableDatabase.query("prints",arrayOf("value"),"phase=? AND key=?",arrayOf(phase,key),null,null,null).use {c->
        if(c.moveToFirst()) JSONObject(c.getString(0)) else null
    }}
    private fun savePrint(phase:String,media:GalleryMedia,value:JSONObject) {
        val key=printKey(media) ?: return
        writableDatabase.insertWithOnConflict("prints",null,ContentValues().apply {put("phase",phase);put("key",key);put("value",value.toString())},SQLiteDatabase.CONFLICT_REPLACE)
    }
    private fun deletePrint(key:String) {writableDatabase.delete("prints","phase IN ('hash','hash-original','visual') AND key=?",arrayOf(key))}
    // Überholte Stände fallen weg. Fotos, die diese Suche nicht kennt, sind vielleicht nur ausgeblendet (Speicherkarte, Archiv, Teilzugriff):
    // ihre Werte gehen erst, wenn sich sehr viele davon angesammelt haben
    private fun prunePrints(task:AnalysisTask,spare:Int=5000) {
        val current=sources(task).mapNotNullTo(HashSet(),::printKey);val uris=current.mapTo(HashSet()) {it.substringBeforeLast('|')}
        val others=readableDatabase.rawQuery("SELECT DISTINCT key FROM prints",null).use {c->buildList {while(c.moveToNext()) c.getString(0).let {if(it !in current) add(it)}}}
        val (stale,unknown)=others.partition {it.substringBeforeLast('|') in uris}
        stale.forEach(::deletePrint)
        if(unknown.size>maxOf(spare,current.size)) unknown.forEach(::deletePrint)
    }
    fun forgetPrints(media:Collection<GalleryMedia>)=transaction {media.mapNotNull(::printKey).forEach(::deletePrint)}
    fun checkpoints(task:AnalysisTask)=object:DuplicateScanner.Checkpoints {
        private fun phase(original:Boolean)=if(original) "hash-original" else "hash"
        override fun file(media:GalleryMedia,original:Boolean):Pair<Boolean,DuplicateFile?> {
            val cached=checkpoint(task,phase(original),media.uri.toString()).takeIf {it.first} ?: print(phase(original),media).let {(it!=null) to it}
            return cached.first to cached.second?.let {DuplicateFile(media,it.getString("hash"),it.getLong("bytes"))}
        }
        override fun saveFile(media:GalleryMedia,file:DuplicateFile?,original:Boolean) {
            val value=file?.let {JSONObject().put("hash",it.sha256).put("bytes",it.bytes)}
            if(value!=null && printKey(media)!=null) savePrint(phase(original),media,value) else saveCheckpoint(task,phase(original),media.uri.toString(),value)
        }
        override fun visual(media:GalleryMedia):Pair<Boolean,DuplicateScanner.Visual?> {
            val own=checkpoint(task,"visual",media.uri.toString())
            // Allein in Arbeit und trotzdem abgestürzt: dieses Bild überspringen; waren mehrere in Arbeit, ist noch keines schuld
            when(own.second?.optString("busy")) {"alone"->return true to null;"many"->return false to null}
            val cached=own.takeIf {it.first} ?: print("visual",media).let {(it!=null) to it}
            return cached.first to cached.second?.let {v->val pixels=v.getJSONArray("pixels");require(pixels.length()==72)
                DuplicateScanner.Visual(v.getLong("hash"),v.getDouble("ratio").toFloat(),IntArray(72) {pixels.getInt(it)})}
        }
        override fun begin(media:GalleryMedia,alone:Boolean)=saveCheckpoint(task,"visual",media.uri.toString(),JSONObject().put("busy",if(alone) "alone" else "many"))
        override fun saveVisual(media:GalleryMedia,visual:DuplicateScanner.Visual?) {
            val value=visual?.let {JSONObject().put("hash",it.hash).put("ratio",it.ratio).put("pixels",JSONArray(it.pixels.toList()))}
            if(value!=null && printKey(media)!=null) {
                savePrint("visual",media,value)
                writableDatabase.delete("checkpoints","job=? AND phase='visual' AND key=?",arrayOf(task.id,media.uri.toString()))
            } else saveCheckpoint(task,"visual",media.uri.toString(),value)
        }
        override fun release(media:GalleryMedia) {writableDatabase.delete("checkpoints","job=? AND phase='visual' AND key=?",arrayOf(task.id,media.uri.toString()))}
        override fun suspects():Set<String> = readableDatabase.query("checkpoints",arrayOf("key"),"job=? AND phase='visual' AND value LIKE ?",arrayOf(task.id,"%\"busy\":\"many\"%"),null,null,null).use {c->
            buildSet {while(c.moveToNext()) add(c.getString(0))}
        }
    }
    private fun writeGroups(task:AnalysisTask,report:DuplicateReport) {
        writableDatabase.delete("groups_found","job=?",arrayOf(task.id));writableDatabase.delete("members_found","job=?",arrayOf(task.id))
        report.groups.forEachIndexed {groupIndex,group->writeGroup(task,groupIndex,group)}
    }
    private fun writeGroup(task:AnalysisTask,position:Int,group:DuplicateGroup) {
        writableDatabase.insertOrThrow("groups_found",null,ContentValues().apply {put("job",task.id);put("position",position);put("id",group.id);put("kind",group.kind.name)})
        group.files.forEachIndexed {index,file->writableDatabase.insertOrThrow("members_found",null,ContentValues().apply {
            put("job",task.id);put("group_position",position);put("position",index)
            put("value",JSONObject().put("media",json(file.media)).put("hash",file.sha256).put("bytes",file.bytes).toString())
        })}
    }
    // Gruppen mit ihrer Position; Lücken in den Positionen (nach dem Entfernen) sind erlaubt, sie bestimmen nur die Reihenfolge
    private fun readGroups(task:AnalysisTask):List<Pair<Int,DuplicateGroup>> {
        val members=readableDatabase.query("members_found",arrayOf("group_position","value"),"job=?",arrayOf(task.id),null,null,"group_position, position").use {c->
            val byGroup=HashMap<Int,MutableList<DuplicateFile>>()
            while(c.moveToNext()) {val f=JSONObject(c.getString(1));byGroup.getOrPut(c.getInt(0)) {ArrayList()}+=DuplicateFile(media(f.getJSONObject("media")),f.getString("hash"),f.getLong("bytes"))}
            byGroup
        }
        return readableDatabase.query("groups_found",arrayOf("position","id","kind"),"job=?",arrayOf(task.id),null,null,"position").use {c->buildList {
            while(c.moveToNext()) add(c.getInt(0) to DuplicateGroup(c.getString(1),DuplicateKind.valueOf(c.getString(2)),members[c.getInt(0)].orEmpty()))
        }}
    }
    private fun result(report:DuplicateReport)=JSONObject().put("checked",report.checked).put("unavailable",report.unavailable).put("original",report.original).toString()
    fun complete(task:AnalysisTask,report:DuplicateReport?=null) = transaction {
        val current=task(task.kind)
        if(current?.id!=task.id || !current.active) return@transaction
        if(report!=null) {writeGroups(task,report);prunePrints(task)}
        writableDatabase.update("jobs",ContentValues().apply {
            put("status",AnalysisStatus.COMPLETE.name);putNull("error")
            put("result",report?.let(::result))
        },"id=?",arrayOf(task.id))
    }
    fun removeMembers(kind:AnalysisKind,ids:Set<String>):Boolean {
        var changed=false
        transaction {
            val task=task(kind)?.takeIf {it.status==AnalysisStatus.COMPLETE && kind!=AnalysisKind.MOODS && ids.isNotEmpty()} ?: return@transaction
            // Nur betroffene Gruppen neu schreiben; ihre Position bleibt, damit die übrigen unangetastet bleiben
            for((position,group) in readGroups(task)) {
                if(group.files.none {it.media.id in ids}) continue
                val files=group.files.filter {it.media.id !in ids}
                writableDatabase.delete("groups_found","job=? AND position=?",arrayOf(task.id,position.toString()))
                writableDatabase.delete("members_found","job=? AND group_position=?",arrayOf(task.id,position.toString()))
                if(files.size>=2) writeGroup(task,position,DuplicateGroup(if(files.any {it.media.id==group.id}) group.id else files.first().media.id,
                    if(files.map {it.sha256}.distinct().size==1) DuplicateKind.EXACT else group.kind,files))
                changed=true
            }
        }
        return changed
    }
    fun snapshot(kind:AnalysisKind):AnalysisSnapshot {
        val task=task(kind) ?: return AnalysisSnapshot()
        if(task.status!=AnalysisStatus.COMPLETE) return AnalysisSnapshot(task)
        if(kind==AnalysisKind.MOODS) return AnalysisSnapshot(task,moods=sources(task).mapNotNull {media->
            checkpoint(task,"mood",media.uri.toString()).second?.let {MoodPhoto(media,PhotoMood.valueOf(it.getString("mood")),it.getDouble("score").toFloat())}
        })
        val groups=readGroups(task).map {it.second}
        val result=readableDatabase.query("jobs",arrayOf("result"),"id=?",arrayOf(task.id),null,null,null).use {c->check(c.moveToFirst());JSONObject(c.getString(0))}
        return AnalysisSnapshot(task,DuplicateReport(groups,result.getInt("checked"),result.getInt("unavailable"),result.optBoolean("original",false)))
    }
}
