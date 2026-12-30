package de.luma.gallery.model

import de.luma.gallery.R

enum class DuplicateKind(val labelRes:Int) { EXACT(R.string.duplicates_exact), SIMILAR(R.string.duplicates_similar) }
data class DuplicateFile(val media:GalleryMedia,val sha256:String,val bytes:Long)
data class DuplicateGroup(val id:String,val kind:DuplicateKind,val files:List<DuplicateFile>) {
    init {require(files.size>=2 && files.map {it.media.id}.distinct().size==files.size)}
}
data class DuplicateReport(val groups:List<DuplicateGroup>,val checked:Int,val unavailable:Int,val original:Boolean=false) {
    init {require(groups.flatMap {it.files}.map {it.media.id}.distinct().size==groups.sumOf {it.files.size})}
    fun safeSelection(ids:Set<String>):List<DuplicateFile> {
        require(ids.isNotEmpty() && ids.size<=MEDIA_ACTION_LIMIT)
        val all=groups.flatMap {it.files};require(ids.all {id->all.any {it.media.id==id}})
        require(groups.all {group->group.files.any {it.media.id !in ids}})
        return all.filter {it.media.id in ids}
    }
    /** Überzählige identische Kopien; es bleibt der Favorit, sonst die Datei am besten Ort, sonst die älteste. */
    fun exactExtras(favorites:Set<String> = emptySet()):List<DuplicateFile> = groups.filter {it.kind==DuplicateKind.EXACT}.flatMap {group->
        group.files.sortedWith(compareByDescending<DuplicateFile> {it.media.id in favorites}.thenBy {place(it.media.folder)}.thenBy {it.media.timestamp}.thenBy {it.media.id}).drop(1)
    }
    // Android/media ist der Ordner, den Messenger heute benutzen: dort gelöscht, fehlte das Bild im Chat. Der alte WhatsApp-Ordner daneben ist nur ein Rest
    private fun place(folder:String)=folder.substringAfter('/').let {when {it.startsWith("DCIM/")->0;it.startsWith("Android/media/")->1;it.startsWith("Download")->3;else->2}}
}
