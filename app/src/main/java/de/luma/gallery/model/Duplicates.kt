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
    fun exactExtras(favorites:Set<String> = emptySet()):List<DuplicateFile> = groups.filter {it.kind==DuplicateKind.EXACT}.flatMap {ranked(it,favorites).drop(1)}
    /** Vorne steht, was bleiben soll. */
    internal fun ranked(group:DuplicateGroup,favorites:Set<String>):List<DuplicateFile> =
        group.files.sortedWith(compareByDescending<DuplicateFile> {it.media.id in favorites}.thenBy {place(it.media.folder)}.thenBy {it.media.timestamp}.thenBy {it.media.id})
    /** Nur was die Mediathek noch zeigt, mit dem Ordner von dort: Ergebnisse früherer Versionen kennen nur den Albumnamen. Was im Papierkorb liegt, kommt mit „Rückgängig“ von selbst wieder. */
    fun living(library:List<GalleryMedia>):DuplicateReport {
        val ids=groups.flatMapTo(HashSet()) {group->group.files.map {it.media.id}}
        val folders=library.filter {it.id in ids}.associate {it.id to it.folder}
        return copy(groups=groups.mapNotNull {group->
            val files=group.files.mapNotNull {file->folders[file.media.id]?.let {file.copy(media=file.media.copy(folder=it))}}
            if(files.size<2) null else DuplicateGroup(if(files.any {it.media.id==group.id}) group.id else files.first().media.id,
                if(files.size<group.files.size && files.map {it.sha256}.distinct().size==1) DuplicateKind.EXACT else group.kind,files)
        })
    }
    // Was in einem eigenen Ordner liegt, wurde dort abgelegt und bleibt. Unter Messenger-Ordnern zählt Android/media, dort sucht der Chat heute; der alte WhatsApp-Ordner ist nur ein Rest
    private fun place(folder:String)=folder.substringAfter('/').let {when {it.startsWith("DCIM/")->0;it.startsWith("Android/media/")->2;it.startsWith("WhatsApp")->3;it.startsWith("Download")->4;else->1}}
}
