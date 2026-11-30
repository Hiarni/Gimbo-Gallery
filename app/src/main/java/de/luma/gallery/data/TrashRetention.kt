package de.luma.gallery.data

import android.content.Context
import androidx.core.content.edit
import de.luma.gallery.model.*

class TrashRetention(context: Context) {
    private val prefs=context.getSharedPreferences("luma-trash-policy",Context.MODE_PRIVATE)
    fun record(items:List<GalleryMedia>,days:Int,now:Long=System.currentTimeMillis()) {
        require(days in 1..30)
        prefs.edit { items.forEach { putLong(it.uri.toString(),now+days*86_400_000L);putLong(RECORDED+it.uri,System.currentTimeMillis()) } }
    }
    fun deadline(media:GalleryMedia):Long? = prefs.getLong(media.uri.toString(),Long.MAX_VALUE).takeIf {it!=Long.MAX_VALUE}
    fun forget(items:List<GalleryMedia>) { prefs.edit { items.forEach { remove(it.uri.toString());remove(RECORDED+it.uri) } } }
    fun prune(trashed:List<GalleryMedia>,loadedSince:Long) {
        val keep=trashed.map { media(it.uri.toString()) }.toSet()
        val stale=prefs.all.keys.filter { !it.startsWith(RECORDED) && media(it) !in keep && prefs.getLong(RECORDED+it,0L)<loadedSince }
        if(stale.isNotEmpty()) prefs.edit { stale.forEach { remove(it);remove(RECORDED+it) } }
    }
    fun due(items:List<TrashMedia>,now:Long=System.currentTimeMillis()):List<GalleryMedia> = items.filter {
        val due=prefs.getLong(it.media.uri.toString(),Long.MAX_VALUE)
        due<=now
    }.map { it.media }.take(MEDIA_ACTION_LIMIT)
    private fun media(key:String)=android.net.Uri.parse(key).let { if(it.authority=="media") "${it.pathSegments.getOrNull(1)}/${it.lastPathSegment}" else key }
    private companion object { const val RECORDED="recorded:" }
}
