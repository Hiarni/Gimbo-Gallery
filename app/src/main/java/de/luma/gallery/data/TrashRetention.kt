package de.luma.gallery.data

import android.content.Context
import androidx.core.content.edit
import de.luma.gallery.model.*

class TrashRetention(context: Context) {
    private val prefs=context.getSharedPreferences("luma-trash-policy",Context.MODE_PRIVATE)
    init { migrate() }
    fun record(items:List<GalleryMedia>,days:Int,now:Long=System.currentTimeMillis()) {
        require(days in 1..30)
        prefs.edit { items.forEach { val key=key(it);putLong(key,now+days*86_400_000L);putLong(RECORDED+key,System.currentTimeMillis()) } }
    }
    fun deadline(media:GalleryMedia):Long? = prefs.getLong(key(media),Long.MAX_VALUE).takeIf {it!=Long.MAX_VALUE}
    fun forget(items:List<GalleryMedia>) { prefs.edit { items.forEach { val key=key(it);remove(key);remove(RECORDED+key) } } }
    fun prune(trashed:List<GalleryMedia>,loadedSince:Long) {
        val keep=trashed.map { key(it) }.toSet()
        val stale=prefs.all.keys.filter { !it.startsWith(RECORDED) && media(it) !in keep && prefs.getLong(RECORDED+it,0L)<loadedSince }
        if(stale.isNotEmpty()) prefs.edit { stale.forEach { remove(it);remove(RECORDED+it) } }
    }
    fun due(items:List<TrashMedia>,now:Long=System.currentTimeMillis()):List<GalleryMedia> = items.filter {
        val due=prefs.getLong(key(it.media),Long.MAX_VALUE)
        due<=now
    }.map { it.media }.take(MEDIA_ACTION_LIMIT)
    private fun key(media:GalleryMedia)=media(media.uri.toString())
    private fun migrate() {
        val old=prefs.all.keys.filter { !it.startsWith(RECORDED) && media(it)!=it }
        if(old.isEmpty()) return
        prefs.edit {
            old.forEach { raw->
                val key=media(raw);val deadline=prefs.getLong(raw,Long.MAX_VALUE);val recorded=prefs.getLong(RECORDED+raw,0L)
                putLong(key,minOf(deadline,prefs.getLong(key,Long.MAX_VALUE)));putLong(RECORDED+key,maxOf(recorded,prefs.getLong(RECORDED+key,0L)))
                remove(raw);remove(RECORDED+raw)
            }
        }
    }
    private fun media(key:String)=android.net.Uri.parse(key).let { if(it.authority=="media") "${it.pathSegments.getOrNull(1)}/${it.lastPathSegment}" else key }
    private companion object { const val RECORDED="recorded:" }
}
