package de.luma.gallery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import de.luma.gallery.R
import de.luma.gallery.localization.messageError
import org.json.JSONArray
import org.json.JSONObject

/** Verzeichnis der Cloud-Kopien. Geschrieben werden nur Änderungen: die frühere JSON-Datei wurde bei jedem Speichern ganz neu geschrieben. */
internal class CloudLedger(private val context:Context) {
    private class Database(context:Context):SQLiteOpenHelper(context.applicationContext,"gimbo-cloud.db",null,1) {
        override fun onCreate(db:SQLiteDatabase) {
            db.execSQL("CREATE TABLE copies (position INTEGER PRIMARY KEY AUTOINCREMENT, id TEXT NOT NULL UNIQUE, source TEXT NOT NULL, target TEXT NOT NULL, name TEXT NOT NULL, hash TEXT NOT NULL, size INTEGER NOT NULL, old INTEGER NOT NULL, cloud_name TEXT NOT NULL, modified TEXT, volume TEXT, redacted INTEGER NOT NULL)")
        }
        override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int)=error("Unsupported cloud database version")
    }
    private val prefs=context.getSharedPreferences("luma-cloud",Context.MODE_PRIVATE)
    private val legacy=android.util.AtomicFile(java.io.File(context.filesDir,"luma-cloud-ledger.json"))
    private fun <T> transaction(block:(SQLiteDatabase)->T):T=try {
        Database(context).use {helper->val db=helper.writableDatabase;db.beginTransaction();try {block(db).also {db.setTransactionSuccessful()}} finally {db.endTransaction()}}
    } catch(_:android.database.sqlite.SQLiteException) {messageError(R.string.storage_unavailable)}
    fun read():List<CloudRecord> {
        adopt()
        return transaction {db->db.query("copies",arrayOf("id","source","target","name","hash","size","old","cloud_name","modified","volume","redacted"),null,null,null,null,"position").use {c->
            ArrayList<CloudRecord>(c.count).apply {while(c.moveToNext()) add(CloudRecord(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5),c.getInt(6)!=0,c.getString(7),c.getString(8),c.getString(9),c.getInt(10)!=0))}
        }}
    }
    /** Ein geänderter Eintrag behält seinen Platz: volle Verzeichnisse geben die ältesten zuerst auf. */
    fun save(changed:Collection<CloudRecord>,removed:Collection<String>) {
        if(changed.isEmpty() && removed.isEmpty()) return
        transaction {db->removed.forEach {db.delete("copies","id=?",arrayOf(it))};changed.forEach {put(db,it)}}
    }
    fun clear() {transaction {it.delete("copies",null,null)};legacy.delete();prefs.edit().remove("ledger").commit()}
    private fun put(db:SQLiteDatabase,n:CloudRecord) {
        val row=ContentValues().apply {put("id",n.id);put("source",n.source);put("target",n.target);put("name",n.name);put("hash",n.hash);put("size",n.size);put("old",if(n.superseded) 1 else 0)
            put("cloud_name",n.cloudName);put("modified",n.modified);put("volume",n.volume);put("redacted",if(n.redacted) 1 else 0)}
        if(db.update("copies",row,"id=?",arrayOf(n.id))==0) db.insertOrThrow("copies",null,row)
    }
    // Bis 2.50 lag das Verzeichnis in einer JSON-Datei, davor in den Einstellungen: einmal übernehmen, erst danach dort löschen
    private fun adopt() {
        val stored=legacy.baseFile.exists() || java.io.File(legacy.baseFile.path+".bak").exists()
        val text=if(stored) legacy.openRead().use {it.readBytes().toString(Charsets.UTF_8)} else prefs.getString("ledger",null) ?: return
        val a=JSONArray(text)
        transaction {db->db.delete("copies",null,null);for(i in 0 until a.length()) put(db,record(a.getJSONObject(i)))}
        prefs.edit().remove("ledger").commit();legacy.delete()
    }
    private fun record(o:JSONObject)=CloudRecord(o.getString("id"),o.getString("source"),o.getString("target"),o.getString("name"),o.getString("hash"),o.getLong("size"),o.optBoolean("old"),o.optString("cloudName",o.getString("name")),
        o.optString("modified").takeIf {it.isNotEmpty()},o.optString("volume").takeIf {it.isNotEmpty()},o.optBoolean("redacted"))
}
