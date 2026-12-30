package de.luma.gallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.AtomicFile
import org.json.JSONObject

internal fun AtomicFile.writeJson(value:JSONObject)=writeAtomically(value.toString().toByteArray(Charsets.UTF_8))
internal fun AtomicFile.readJson()=readLocked {JSONObject(it.readBytes().toString(Charsets.UTF_8))}
// Nie openRead() direkt: es räumt eine angefangene Schreibdatei weg, und der gleichzeitige Schreiber verliert seinen Stand ohne Fehlermeldung.
// Je Datei eine von 16 Sperren, Fassungen derselben Datei treffen immer dieselbe; im Block keine zweite solche Datei anfassen
private val locks=Array(16) {Any()}
private fun AtomicFile.lock()=locks[baseFile.path.hashCode() and 15]
internal fun <T> AtomicFile.readLocked(block:(java.io.InputStream)->T):T=synchronized(lock()) {openRead().use(block)}
internal fun AtomicFile.writeAtomically(bytes:ByteArray) {
    synchronized(lock()) {
        var stream:java.io.FileOutputStream?=null
        try {stream=startWrite();stream.write(bytes);finishWrite(stream)}
        catch(e:Throwable) {stream?.let(::failWrite);throw e}
    }
}

class ArchiveRestoreJournal(context:Context,val id:String):java.io.Closeable {
    private class Database(context:Context):SQLiteOpenHelper(context.applicationContext,"gimbo-restore.db",null,2) {
        override fun onCreate(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE jobs (id TEXT PRIMARY KEY, folder TEXT)")
            db.execSQL("CREATE TABLE files (job TEXT NOT NULL, position INTEGER NOT NULL, name TEXT NOT NULL, uri TEXT, done INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(job,position))")
        }
        override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
            check(oldVersion==1) {"Unsupported restore database version"}
            db.execSQL("ALTER TABLE files ADD COLUMN done INTEGER NOT NULL DEFAULT 0")
        }
    }
    private val helper=Database(context)
    val folderName="Gimbo-Galerie-Restore-$id"
    var folder:String?
        get()=helper.readableDatabase.query("jobs",arrayOf("folder"),"id=?",arrayOf(id),null,null,null).use {if(it.moveToFirst()) it.getString(0) else null}
        set(value) {helper.writableDatabase.insertWithOnConflict("jobs",null,ContentValues().apply {put("id",id);put("folder",value)},SQLiteDatabase.CONFLICT_REPLACE)}
    fun name(index:Int)=field(index,"name")
    private fun field(index:Int,column:String)=helper.readableDatabase.query("files",arrayOf(column),"job=? AND position=?",arrayOf(id,index.toString()),null,null,null).use {if(it.moveToFirst()) it.getString(0) else null}
    fun plan(index:Int,name:String) {helper.writableDatabase.insertWithOnConflict("files",null,ContentValues().apply {put("job",id);put("position",index);put("name",name)},SQLiteDatabase.CONFLICT_IGNORE)}
    fun target(index:Int)=field(index,"uri")
    fun target(index:Int,uri:String) {check(helper.writableDatabase.update("files",ContentValues().apply {put("uri",uri)},"job=? AND position=?",arrayOf(id,index.toString()))==1)}
    fun done(index:Int)=field(index,"done")=="1"
    fun done(index:Int,value:Boolean) {helper.writableDatabase.update("files",ContentValues().apply {put("done",if(value) 1 else 0)},"job=? AND position=?",arrayOf(id,index.toString()))}
    fun forget(index:Int) {helper.writableDatabase.update("files",ContentValues().apply {putNull("uri");put("done",0)},"job=? AND position=?",arrayOf(id,index.toString()))}
    fun targets()=helper.readableDatabase.query("files",arrayOf("uri"),"job=? AND uri IS NOT NULL",arrayOf(id),null,null,null).use {c->buildSet {while(c.moveToNext()) add(c.getString(0))}}
    fun unverified()=helper.readableDatabase.query("files",arrayOf("uri"),"job=? AND done=0 AND uri IS NOT NULL",arrayOf(id),null,null,"position").use {c->buildList {while(c.moveToNext()) add(c.getString(0))}}
    fun delete() {
        val db=helper.writableDatabase;db.beginTransaction()
        try {db.delete("jobs","id=?",arrayOf(id));db.delete("files","job=?",arrayOf(id));db.setTransactionSuccessful()} finally {db.endTransaction()}
    }
    override fun close()=helper.close()
}
