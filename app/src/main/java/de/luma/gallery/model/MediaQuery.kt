package de.luma.gallery.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun searchDateFormat(locale: Locale) = SimpleDateFormat("yyyy-MM-dd dd.MM.yyyy MMMM yyyy", locale)
private fun mediaSearchKey(item: GalleryMedia, date: SimpleDateFormat) = "${item.name} ${item.album} ${date.format(Date(item.timestamp))}".searchKey()

/** Suchtext (Name, Ordner, Datum in mehreren Schreibweisen) für jedes Medium, einmal je Bibliothek und Sprache. */
fun mediaSearchKeys(media: List<GalleryMedia>, locale: Locale): Map<String, String> {
    val date = searchDateFormat(locale)
    return media.associate { it.id to mediaSearchKey(it, date) }
}

fun selectMedia(
    media: List<GalleryMedia>,
    filter: MediaFilter,
    favorites: Set<String>,
    query: String = "",
    album: String? = null,
    newestFirst: Boolean = true,
    locale: Locale = Locale.getDefault(),
    sort: MediaSort = MediaSort.DATE,
    // Vorab berechnete Suchtexte je Medien-ID (mediaSearchKeys), damit nicht jeder Tastendruck alle neu aufbaut
    searchKeys: Map<String, String>? = null,
    // Schon mit sortMedia geordnet: nur noch filtern
    sorted: Boolean = false,
): List<GalleryMedia> {
    val words = query.searchKey().split(Regex("\\s+")).filter { it.isNotBlank() }
    val date by lazy { searchDateFormat(locale) }
    val result = media.filter { item ->
        (album == null || item.folder == album) &&
            when (filter) {
                MediaFilter.ALL -> true
                MediaFilter.PHOTOS -> !item.isVideo
                MediaFilter.VIDEOS -> item.isVideo
                MediaFilter.FAVORITES -> item.id in favorites
                MediaFilter.SCREENSHOTS -> item.isScreenshot
            } && (words.isEmpty() || (searchKeys?.get(item.id) ?: mediaSearchKey(item, date)).let { key -> words.all { it in key } })
    }
    return if(sorted) result else sortMedia(result,sort,newestFirst,locale)
}

/** Die zuletzt sortierte Bibliothek: Filter, Ordner und Alben behalten die Reihenfolge und müssen nicht jedes Mal neu sortieren. */
class SortedLibrary {
    private data class Entry(val source:List<GalleryMedia>,val sort:MediaSort,val newestFirst:Boolean,val locale:Locale,val result:List<GalleryMedia>)
    // Zwei Plätze: während die neue Bibliothek vorbereitet wird, zeigt die Oberfläche noch die alte
    private val entries=ArrayDeque<Entry>()
    fun of(media:List<GalleryMedia>,sort:MediaSort,newestFirst:Boolean,locale:Locale):List<GalleryMedia> {
        synchronized(entries) {entries.firstOrNull {it.source===media && it.sort==sort && it.newestFirst==newestFirst && it.locale==locale}}?.let {return it.result}
        val result=sortMedia(media,sort,newestFirst,locale)
        synchronized(entries) {entries.addFirst(Entry(media,sort,newestFirst,locale,result));while(entries.size>2) entries.removeLast()}
        return result
    }
    fun keepOnly(media:List<GalleryMedia>)=synchronized(entries) {entries.removeAll {it.source!==media}}
}

fun sortMedia(media:List<GalleryMedia>,sort:MediaSort,newestFirst:Boolean,locale:Locale):List<GalleryMedia> {
    val collator=java.text.Collator.getInstance(locale).apply {strength=java.text.Collator.PRIMARY}
    // Vergleichsschlüssel einmal je Text statt Collator-Vergleich bei jedem der n·log n Vergleiche
    val collationKeys=HashMap<String,java.text.CollationKey>()
    val alphabet=Comparator<String> {a,b->collationKeys.getOrPut(a) {collator.getCollationKey(a)}.compareTo(collationKeys.getOrPut(b) {collator.getCollationKey(b)})}
    val primary: Comparator<GalleryMedia> = when(sort) {
        MediaSort.DATE -> compareBy {it.timestamp}
        MediaSort.NAME -> compareBy(alphabet) {it.name}
        MediaSort.SIZE -> compareBy {it.size}
        MediaSort.DURATION -> compareBy {it.durationMs}
        MediaSort.TYPE -> compareBy<GalleryMedia> {it.isVideo}.thenBy {it.name.substringAfterLast('.', "").lowercase(Locale.ROOT)}
        MediaSort.ALBUM -> compareBy(alphabet) {it.album}
    }
    return media.sortedWith((if(newestFirst) primary.reversed() else primary).thenBy {it.id})
}
