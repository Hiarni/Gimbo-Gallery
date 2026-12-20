package de.luma.gallery.ui

import androidx.compose.runtime.Immutable
import de.luma.gallery.model.AlbumSort
import de.luma.gallery.model.GalleryMedia

// Eine Kachel der Alben-Seite: eigenes Album ("virtual:<id>") oder Geräteordner ("folder:<speicher+pfad>")
@Immutable
internal class AlbumCard(
    val key: String,
    val id: String,
    val name: String,
    val items: List<GalleryMedia>,
    val assigned: Int = items.size,
    // Ordnername für Ordneraktionen und ältere Reihenfolgen, die Ordner noch nach Namen speicherten
    val folderName: String = name,
    val legacyKey: String? = null,
) {
    val newest: Long = items.maxOfOrNull { it.timestamp } ?: Long.MIN_VALUE
    val isFolder get() = key.startsWith("folder:")
}

internal fun sortAlbumCards(cards: List<AlbumCard>, sort: AlbumSort, order: List<String>, names: Comparator<in String>): List<AlbumCard> {
    val byName = compareBy<AlbumCard, String>(names) { it.name }.thenBy { it.key }
    return when (sort) {
        AlbumSort.NEWEST -> cards.sortedWith(compareByDescending<AlbumCard> { it.newest }.then(byName))
        AlbumSort.NAME -> cards.sortedWith(byName)
        AlbumSort.COUNT -> cards.sortedWith(compareByDescending<AlbumCard> { it.items.size }.then(byName))
        AlbumSort.MANUAL -> {
            val index = HashMap<String, Int>().apply { order.forEachIndexed { i, key -> putIfAbsent(key, i) } }
            cards.sortedWith(compareBy<AlbumCard> { index[it.key] ?: it.legacyKey?.let(index::get) ?: Int.MAX_VALUE }.then(byName))
        }
    }
}

// Neue eigene Reihenfolge aus dem, was gerade zu sehen ist; Einträge gerade nicht sichtbarer Ordner (z. B. ganz archiviert) bleiben erhalten
internal fun albumOrderOf(albums: List<AlbumCard>, folders: List<AlbumCard>, previous: List<String>): List<String> {
    val shown = (albums + folders).flatMap { listOfNotNull(it.key, it.legacyKey) }.toHashSet()
    return albums.map { it.key } + folders.map { it.key } + previous.filter { it.startsWith("folder:") && it !in shown }
}

// Verschiebt eine Kachel innerhalb ihrer Gruppe um eine Stelle; null, wenn sie schon am Rand steht
internal fun moveAlbumCard(albums: List<AlbumCard>, folders: List<AlbumCard>, key: String, direction: Int, previous: List<String>): List<String>? {
    fun move(group: List<AlbumCard>): List<AlbumCard>? {
        val i = group.indexOfFirst { it.key == key }
        if (i < 0) return null
        val j = (i + direction).coerceIn(0, group.lastIndex)
        return if (i == j) null else group.toMutableList().apply { add(j, removeAt(i)) }
    }
    return move(albums)?.let { albumOrderOf(it, folders, previous) } ?: move(folders)?.let { albumOrderOf(albums, it, previous) }
}

// Selbst gewähltes Titelbild, solange es noch im Album liegt; sonst das neueste Medium
internal fun albumCover(items: List<GalleryMedia>, chosen: String?): GalleryMedia? =
    chosen?.let { id -> items.firstOrNull { it.id == id } } ?: items.maxByOrNull { it.timestamp }
