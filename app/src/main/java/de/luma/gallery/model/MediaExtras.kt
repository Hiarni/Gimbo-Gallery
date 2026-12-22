package de.luma.gallery.model

import de.luma.gallery.R
import java.text.Normalizer
import java.util.Locale

private val accents=Regex("\\p{M}+")
// Klein, ohne Akzente, ß als ss: Suche und Bildschirmfoto-Erkennung vergleichen so
internal fun String.searchKey()=Normalizer.normalize(lowercase(Locale.ROOT),Normalizer.Form.NFD).replace(accents,"").replace("ß","ss")
private val screenshotNames=Regex("(?:^|[/ _.-])(?:screenshots?|screen[_ -]?shots?|screencaptures?|bildschirmfoto(?:s)?|bildschirmaufnahme(?:n)?|captur[ae][ _-]?(?:de[ _-]?)?(?:pantalla|ecran|tela))(?:$|[/ _.-]|\\d)")
internal fun screenshotMatch(item:GalleryMedia)=!item.isVideo && screenshotNames.containsMatchIn("${item.album}/${item.name}".searchKey())

enum class ReviewAction(val labelRes:Int) {
    KEEP(R.string.review_keep), REMOVE(R.string.review_remove), ARCHIVE(R.string.library_archive), FAVORITE(R.string.favorite), SKIP(R.string.review_skip)
}

// groups: Größe jeder Karte in Reihenfolge (Serien); leer heißt jede Datei ist eine eigene Karte
data class ReviewSession(val ids:List<String>,val decisions:List<ReviewAction> = emptyList(),val groups:List<Int> = emptyList()) {
    // Anfang jeder Karte in ids, zuletzt ids.size; nur bei Serien gebraucht
    private val starts:IntArray? = if(groups.isEmpty()) null else IntArray(groups.size+1).also {s->groups.forEachIndexed {i,size->s[i+1]=s[i]+size}}
    init {
        require(ids.distinct().size==ids.size && ids.size<=MEDIA_ACTION_LIMIT && decisions.size<=ids.size)
        // Entscheidungen enden immer an einer Kartengrenze, sonst wäre eine Serie halb entschieden
        require(starts==null || groups.all {it>0} && starts.last()==ids.size && starts.binarySearch(decisions.size)>=0)
    }
    val steps get()=groups.takeIf {it.isNotEmpty()}?.size ?: ids.size
    val step get()=starts?.binarySearch(decisions.size) ?: decisions.size
    val currentId get()=ids.getOrNull(decisions.size)
    val finished get()=decisions.size==ids.size
    fun card(index:Int):List<String> = if(index !in 0 until steps) emptyList() else starts?.let {ids.subList(it[index],it[index+1])} ?: listOf(ids[index])
    val currentCard get()=card(step)
    val nextId get()=card(step+1).firstOrNull()
    // keep: welches Foto einer Serie bleibt; bei Einzelkarten ohne Bedeutung
    fun choose(action:ReviewAction,keep:Int=0)=if(finished) this else copy(decisions=decisions+seriesDecisions(action,currentCard.size,keep))
    fun undo()=if(decisions.isEmpty()) this else copy(decisions=decisions.take(starts?.get(step-1) ?: (decisions.size-1)))
    fun selected(action:ReviewAction)=ids.zip(decisions).filter {it.second==action}.map {it.first}.toSet()
    // Ohne schon gelöschte Dateien, die Entscheidungen der übrigen bleiben (Abbruch mitten im Löschen); leer gewordene Karten fallen weg
    fun without(gone:Set<String>):ReviewSession {
        val keep=ids.indices.filter {ids[it] !in gone}
        val cards=starts?.let {s->(0 until steps).map {c->(s[c] until s[c+1]).count {ids[it] !in gone}}.filter {it>0}}.orEmpty()
        return ReviewSession(keep.map {ids[it]},keep.filter {it<decisions.size}.map {decisions[it]},cards)
    }
    // Ohne die Dateien, die es nicht mehr gibt; leer gewordene Karten fallen weg
    fun retain(existing:Set<String>):ReviewSession {
        if(starts==null) return ReviewSession(ids.filter {it in existing})
        val cards=(0 until steps).map {card(it).filter {id->id in existing}}.filter {it.isNotEmpty()}
        return ReviewSession(cards.flatten(),groups=cards.map {it.size})
    }
}
