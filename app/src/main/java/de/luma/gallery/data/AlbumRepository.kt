package de.luma.gallery.data

import de.luma.gallery.localization.*
import de.luma.gallery.R
import androidx.room.withTransaction
import de.luma.gallery.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.UUID

class AlbumRepository(private val database: ProjectDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val dao = database.albums()
    // Alben mit Tausenden Einträgen nicht im Hauptthread zusammensetzen
    val albums = dao.observeAll().map { rows -> rows.map { it.toAlbum() } }.flowOn(Dispatchers.Default)
    suspend fun find(id: String): VirtualAlbum? = dao.find(id)?.toAlbum()

    suspend fun create(name: String, mediaIds: Set<String> = emptySet(),restoredId:String?=null,times:Pair<Long,Long>?=null): String = database.withTransaction {
        val clean = albumName(name)
        val key = albumNameKey(clean)
        requireMessage(dao.idByName(key) == null, R.string.album_duplicate)
        validateIds(mediaIds)
        requireMessage(dao.albumCount() < MAX_ALBUMS, R.string.album_limit_albums)
        val id = restoredId ?: UUID.randomUUID().toString()
        val time = now()
        dao.insert(AlbumEntity(id, clean, key, times?.first?.takeIf { it > 0 } ?: time, times?.second?.takeIf { it > 0 } ?: time))
        // Nur prüfen, wenn etwas hinzukommt: ein Altbestand über der Grenze soll leere Alben nicht sperren
        if (mediaIds.isNotEmpty()) { dao.add(mediaIds.map { AlbumMemberEntity(id, it, time) }); checkMembers() }
        id
    }

    suspend fun rename(id: String, name: String) = database.withTransaction {
        val clean = albumName(name)
        val key = albumNameKey(clean)
        requireMessage(dao.idByName(key).let { it == null || it == id }, R.string.album_duplicate)
        checkMessage(dao.rename(id, clean, key, now()) == 1, R.string.album_missing)
    }

    suspend fun add(id: String, mediaIds: Set<String>): Int = database.withTransaction {
        requireMessage(mediaIds.isNotEmpty(), R.string.select_media_first)
        validateIds(mediaIds)
        checkMessage(dao.find(id) != null, R.string.album_missing)
        val time = now()
        val count = dao.add(mediaIds.map { AlbumMemberEntity(id, it, time) }).count { it != -1L }
        if (count > 0) { checkMembers(); dao.touch(id, time) }
        count
    }

    suspend fun remove(id: String, mediaIds: Set<String>): Int = database.withTransaction {
        validateIds(mediaIds)
        checkMessage(dao.find(id) != null, R.string.album_missing)
        val count = mediaIds.sumOf { dao.remove(id, it) }
        if (count > 0) dao.touch(id, now())
        count
    }
    suspend fun deleteMany(ids:Set<String>) = database.withTransaction {ids.forEach {dao.delete(it)}}
    suspend fun delete(id: String) { dao.delete(id) }

    // Verschobene Medien bekommen eine neue ID: die Zuordnung zieht mit; war die neue schon im Album, fällt die alte weg
    suspend fun replaceMedia(moved: Map<String, String>) = database.withTransaction {
        moved.forEach { (old, new) -> dao.replaceMedia(old, new) }
        moved.keys.chunked(500).forEach { dao.removeMedia(it) }
    }

    // Zuordnungen gelöschter Medien entfernen, sonst wachsen sie ohne Ende bis über die Grenze der Sicherung.
    // vanished bestätigt, was wirklich fort ist; hier fehlt es nur in der gerade geladenen Mediathek.
    suspend fun forgetMissing(library: Collection<GalleryMedia>, vanished: suspend (Collection<String>) -> Set<String>): Int {
        val known = HashSet<String>(library.size * 2).apply { library.forEach { add(it.id); add(it.uri.toString()) } }
        val candidates = dao.memberIds().filter { it !in known }
        // Auch ohne Kandidaten fragen: so vergisst die Wartezeit wieder aufgetauchte Einträge
        val gone = vanished(candidates)
        if (gone.isEmpty()) return 0
        return database.withTransaction { gone.chunked(500).sumOf { dao.removeMedia(it) } }
    }

    // Dieselben Grenzen wie in der Sicherung: was hier hineinpasst, lässt sich auch sichern und zurückholen
    private suspend fun checkMembers() = requireMessage(dao.memberCount() <= MAX_MEMBERS, R.string.album_limit_members)
    private fun validateIds(ids: Set<String>) { requireMessage(ids.all { it.isNotBlank() }, R.string.invalid_media_reference) }
    private fun AlbumWithMembers.toAlbum() = VirtualAlbum(album.id, album.name, members.map { it.mediaId }.toSet(), album.createdAt, album.updatedAt)
    companion object { const val MAX_ALBUMS = 1000; const val MAX_MEMBERS = 100_000 }
}
