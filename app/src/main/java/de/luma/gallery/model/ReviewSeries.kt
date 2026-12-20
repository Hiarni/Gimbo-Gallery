package de.luma.gallery.model

// Höchster Abstand zwischen zwei Fotos derselben Serie; genau 3 s gehört noch dazu
const val SERIES_GAP_MS = 3_000L
// Längere Ketten sind keine Serienaufnahme mehr, sondern etwa Zeitraffer; sie werden geteilt
const val SERIES_MAX = 30

// Serien: mindestens zwei Fotos im selben Ordner, je höchstens SERIES_GAP_MS auseinander; ein Video dazwischen trennt
fun photoSeries(media:List<GalleryMedia>,gap:Long=SERIES_GAP_MS):List<List<GalleryMedia>> {
    val series=ArrayList<List<GalleryMedia>>()
    media.asSequence().filter {it.timestamp>0 && it.takenKnown && !it.isScreenshot}.groupBy {it.folder}.values.forEach {folder->
        var run=ArrayList<GalleryMedia>()
        fun close() {if(run.size>=2) series+=run;run=ArrayList()}
        folder.sortedWith(compareBy<GalleryMedia> {it.timestamp}.thenBy {it.id}).forEach {item->
            if(item.isVideo) close()
            else {
                if(run.isNotEmpty() && (item.timestamp-run.last().timestamp>gap || run.size>=SERIES_MAX)) close()
                run+=item
            }
        }
        close()
    }
    return series.sortedByDescending {it.first().timestamp}
}

// Eine Entscheidung für die ganze Serie: das gewählte Foto bleibt, die Aktion trifft den Rest; Behalten und Überspringen gelten für alle
fun seriesDecisions(action:ReviewAction,size:Int,keep:Int):List<ReviewAction> {
    if(size<=1) return List(size) {action}
    val chosen=when(action) {ReviewAction.FAVORITE->ReviewAction.FAVORITE;ReviewAction.KEEP,ReviewAction.SKIP->action;else->ReviewAction.KEEP}
    val rest=when(action) {ReviewAction.FAVORITE->ReviewAction.REMOVE;else->action}
    return List(size) {if(it==keep.coerceIn(0,size-1)) chosen else rest}
}

// Ganze Serien bis zur Höchstzahl je Durchgang; eine Serie wird nur geteilt, wenn sie allein schon zu groß ist
fun seriesSession(series:List<List<String>>,limit:Int=MEDIA_ACTION_LIMIT):ReviewSession {
    val cards=ArrayList<List<String>>();var total=0
    for(card in series) {
        if(card.isEmpty()) continue
        if(total+card.size>limit) {if(total==0) cards+=card.take(limit);break}
        cards+=card;total+=card.size
    }
    return ReviewSession(cards.flatten(),groups=cards.map {it.size})
}
