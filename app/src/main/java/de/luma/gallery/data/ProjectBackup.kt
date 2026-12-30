package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.room.withTransaction
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import de.luma.gallery.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID


data class KnownMedia(val name: String, val size: Long)

/** store: welche Mediathek die Kennungen vergeben hat; known: Name und Größe dazu, denn auf einem anderen Gerät gehört dieselbe Kennung zu einem fremden Foto */
data class BackupReview(val projects: List<EditorProject>, val albums: List<VirtualAlbum>, val favorites: Set<String> = emptySet(), val archived: Set<String> = emptySet(),
    val store: String? = null, val known: Map<String, KnownMedia> = emptyMap()) {
    private fun sources() = projects.flatMap { p -> listOf(p.source) + p.video?.extraClips.orEmpty().map { it.source } }
    private fun overlays() = projects.flatMap { p -> p.video?.overlays.orEmpty().mapNotNull { it.imageUri } }
    private fun ids() = sources().map { it.id } + overlays() + albums.flatMap { it.mediaIds } + favorites + archived
    private fun sameDevice(here: String?) = store?.substringAfter('|', "").orEmpty().let { it.isNotEmpty() && it == here?.substringAfter('|', "") }
    val usesLibrary get() = ids().any(::isLibraryId)
    /** Vielleicht von einem anderen Gerät (ältere Sicherungen sagen es nicht): ohne vollen Zugriff ließe sich nicht zuordnen, was hier wozu gehört. */
    fun needsLibrary(here: String?) = (store == null || store != here) && usesLibrary
    /** Kennungen, zu denen eine Sicherung Name und Größe braucht. */
    internal fun unnamed() = (albums.flatMap { it.mediaIds } + overlays() + favorites + archived).toSet()

    /** Einträge den Dateien dieses Geräts zuordnen; zweiter Wert: wie viele hier fehlen und deshalb wegfallen oder neu verknüpft werden müssen. */
    fun onDevice(here: String?, library: List<GalleryMedia>): Pair<BackupReview, Int> {
        if (store != null && store == here) return this to 0
        val byId = library.associateBy { it.id }; val byFile = library.groupBy { it.name to it.size }
        // Der Wert ändert sich auch mit Systemupdates: stimmt das meiste samt Nummer überein, ist es trotzdem dieselbe Mediathek
        val files = known + sources().filter { isLibraryId(it.id) }.associate { it.id to KnownMedia(it.name, it.size) }
        // Ohne Namen gesichert (zu groß, ohne Zugriff): dann entscheidet das Gerät
        val own = (known.isEmpty() && sameDevice(here)) || files.count { (id, file) -> byId[id]?.let { it.name == file.name && it.size == file.size } == true } * 2 > files.size
        val missing = mutableSetOf<String>()
        fun find(id: String, file: KnownMedia?): String? {
            if (!isLibraryId(id)) return id
            // Ältere Sicherung, oder beim Sichern nicht erreichbar (Karte, Papierkorb): der Eintrag bleibt wie bisher
            if (file == null) return if (own || store == null) id else null.also { missing += id }
            val same = byId[id]
            if (same != null && same.name == file.name && same.size == file.size) return id
            byFile[file.name to file.size]?.takeIf { file.size > 0 }?.let { return it.first().id }
            // Auf demselben Gerät bearbeitet oder umbenannt
            if (own && same != null && (same.name == file.name || (file.size > 0 && same.size == file.size))) return id
            return if (same == null && own) id else null.also { missing += id }
        }
        fun nowhere(id: String) = "content://gimbo.missing/${UUID.nameUUIDFromBytes(id.toByteArray())}"
        fun source(media: GalleryMedia): GalleryMedia {
            val id = find(media.id, KnownMedia(media.name, media.size))
            if (id == media.id) return media
            // Kein Verweis auf ein fremdes Foto: das Projekt meldet die fehlende Quelle und lässt sich neu verknüpfen
            val found = id?.let(byId::get)?.takeIf { it.isVideo == media.isVideo } ?: return nowhere(media.id).let { media.copy(id = it, uri = it.toUri()) }
            return media.copy(id = found.id, uri = found.uri, album = found.album)
        }
        fun marks(ids: Set<String>) = ids.mapNotNullTo(LinkedHashSet()) { find(it, known[it]) }
        return copy(projects = projects.map { p -> p.copy(source = source(p.source), video = p.video?.let { v -> v.copy(extraClips = v.extraClips.map { it.copy(source = source(it.source)) },
            overlays = v.overlays.map { o -> o.copy(imageUri = o.imageUri?.let { find(it, known[it]) ?: nowhere(it) }) }) }) },
            albums = albums.map { it.copy(mediaIds = marks(it.mediaIds)) }, favorites = marks(favorites), archived = marks(archived)) to missing.size
    }
    companion object {
        fun isLibraryId(id: String) = id.startsWith("content://${android.provider.MediaStore.AUTHORITY}/")
        /** Version der Mediathek und dahinter das Gerät (nur als Prüfsumme): die Version ändert sich auch mit Systemupdates, das Gerät erst beim Zurücksetzen. */
        @android.annotation.SuppressLint("HardwareIds")
        fun store(context: Context): String {
            val version = runCatching { android.provider.MediaStore.getVersion(context) }.getOrNull().orEmpty().replace("|", "")
            val device = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID).orEmpty()
            return "$version|" + if (device.isEmpty()) "" else java.security.MessageDigest.getInstance("SHA-256").digest("gimbo-gallery:$device".toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        }
    }
}

class ProjectBackup(private val database: ProjectDatabase) {
    suspend fun snapshot(library: List<GalleryMedia> = emptyList(), favorites: Set<String> = emptySet(), archived: Set<String> = emptySet(), store: String? = null): String = database.withTransaction {
        val projects = ProjectRepository(database).projects.first(); val albums = AlbumRepository(database).albums.first()
        // Bestände aus der Zeit vor den Grenzen: den Grund nennen statt „Sicherung ungültig“
        requireMessage(projects.size <= ProjectRepository.MAX_PROJECTS, R.string.project_limit)
        requireMessage(albums.size <= AlbumRepository.MAX_ALBUMS, R.string.album_limit_albums)
        val plain = BackupReview(projects, albums, favorites, archived, store); val marked = plain.unnamed()
        val full = plain.copy(known = library.filter { it.id in marked }.associate { it.id to KnownMedia(it.name, it.size) })
        // Zu groß: lieber ohne die Namen sichern als gar nicht. Die Mediathek bleibt genannt, damit ein anderes Gerät nichts Fremdes zuordnet
        (encode(full).takeIf { it.toByteArray(Charsets.UTF_8).size <= MAX_BYTES } ?: encode(plain)).also {
            // Eigene Meldung: „Sicherung ungültig“ ließe nicht erkennen, dass alte Projekte oder Alben weg müssen
            requireMessage(it.toByteArray(Charsets.UTF_8).size <= MAX_BYTES, R.string.backup_projects_too_large)
            decode(it)
        }
    }

    suspend fun restore(review: BackupReview,token:String?=null) = database.withTransaction {

        val checked = decode(encode(review))
        val projects = ProjectRepository(database)
        for ((index,project) in checked.projects.withIndex()) {
            currentCoroutineContext().ensureActive()
            val id=token?.let {UUID.nameUUIDFromBytes("$it:project:$index".toByteArray()).toString()}
            if(id==null || database.projects().find(id)==null) projects.save(project.source, project.name, project.photo, project.video,restoredId=id,times=project.createdAt to project.updatedAt)
        }
        val albums = AlbumRepository(database)
        for ((index,album) in checked.albums.withIndex()) {
            val id=token?.let {UUID.nameUUIDFromBytes("$it:album:$index".toByteArray()).toString()}
            if(id!=null && database.albums().find(id)!=null) continue
            var name = album.name
            var suffix = 2
            while (database.albums().idByName(albumNameKey(name)) != null) {
                name = album.name.take(70) + " (${suffix++})"
            }
            albums.create(name, album.mediaIds,restoredId=id,times=album.createdAt to album.updatedAt)
        }
    }

    // Vor dem Kopieren der Medien prüfen, ob Projekte und Alben neben den vorhandenen Platz haben; restore käme sonst erst nach Stunden an die Grenze
    // present: Kennungen der Medien, die wirklich mitkommen; Einträge für fehlende fallen beim Wiederherstellen weg
    suspend fun checkRoom(review: BackupReview, token: String?, present: Set<String>) {
        val albums = database.albums()
        val added = review.albums.filterIndexed { index, _ -> token == null || albums.find(UUID.nameUUIDFromBytes("$token:album:$index".toByteArray()).toString()) == null }
        requireMessage(albums.albumCount() + added.size <= AlbumRepository.MAX_ALBUMS, R.string.album_limit_albums)
        requireMessage(albums.memberCount() + added.sumOf { album -> album.mediaIds.count { it in present } } <= AlbumRepository.MAX_MEMBERS, R.string.album_limit_members)
        val projects = database.projects()
        val newProjects = review.projects.indices.count { index -> token == null || projects.find(UUID.nameUUIDFromBytes("$token:project:$index".toByteArray()).toString()) == null }
        requireMessage(projects.count() + newProjects <= ProjectRepository.MAX_PROJECTS, R.string.project_limit)
    }

    suspend fun read(context: Context, uri: Uri): BackupReview = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->

            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                requireMessage(out.size() + count <= MAX_BYTES, R.string.backup_invalid)
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } ?: throw java.io.IOException()
        decode(bytes.toString(Charsets.UTF_8))
    }

    companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        fun encode(review: BackupReview): String = JSONObject().put("format", "luma-projects").put("version", 1)
            .put("projects", JSONArray(review.projects.map { p -> JSONObject().put("name", p.name).put("created", p.createdAt).put("updated", p.updatedAt)
                .put("source", JSONObject().put("id", p.source.id).put("uri", p.source.uri.toString()).put("name", p.source.name)
                    .put("album", p.source.album).put("timestamp", p.source.timestamp).put("video", p.source.isVideo)
                    .put("duration", p.source.durationMs).put("size", p.source.size).put("demo", p.source.isDemo))
                .put("recipe", if (p.source.isVideo) RecipeJson.video(requireNotNull(p.video)) else RecipeJson.photo(requireNotNull(p.photo))) }))
            .put("albums", JSONArray(review.albums.map { a -> JSONObject().put("name", a.name).put("created", a.createdAt).put("updated", a.updatedAt).put("members", JSONArray(a.mediaIds.toList())) }))
            .put("favorites", JSONArray(review.favorites.toList())).put("archived", JSONArray(review.archived.toList())).putOpt("store", review.store)
            .put("known", JSONObject().apply { review.known.forEach { (id, file) -> put(id, JSONArray(listOf(file.name, file.size))) } }).toString()

        fun decode(value: String): BackupReview {
            requireMessage(value.toByteArray(Charsets.UTF_8).size <= MAX_BYTES, R.string.backup_invalid)
            val json = JSONObject(value)
            requireMessage(json.getString("format") == "luma-projects" && json.getInt("version") == 1, R.string.backup_invalid)
            val projects = json.getJSONArray("projects"); val albums = json.getJSONArray("albums")
            requireMessage(projects.length() <= ProjectRepository.MAX_PROJECTS && albums.length() <= AlbumRepository.MAX_ALBUMS, R.string.backup_invalid)
            var totalMembers = 0
            fun mark(id: String) = id.also { requireMessage(it.isNotBlank() && it.length <= 4096, R.string.backup_invalid) }
            fun marks(key: String) = json.optJSONArray(key)?.let { a -> (0 until a.length()).mapTo(LinkedHashSet()) { mark(a.getString(it)) } }.orEmpty()
            val known = json.optJSONObject("known")?.let { all -> all.keys().asSequence().associate { id -> all.getJSONArray(id).let { mark(id) to KnownMedia(it.getString(0), it.getLong(1)) } } }.orEmpty()
            return BackupReview((0 until projects.length()).map { index ->
                val p = projects.getJSONObject(index); val s = p.getJSONObject("source")
                val uri = s.getString("uri").toUri()
                val demo = s.getBoolean("demo")
                // file:// nur für die mitgelieferten Demo-Bilder: eine fremde Sicherung könnte sonst private Dateien der Galerie als Quelle eintragen
                requireMessage(uri.scheme == "content" || (demo && uri.toString().startsWith("file:///android_asset/demo/")), R.string.backup_invalid)
                fun text(key: String) = s.getString(key).also { requireMessage(it.length <= 4096, R.string.backup_invalid) }
                val source = GalleryMedia(text("id"), uri, text("name"), text("album"), s.getLong("timestamp"), s.getBoolean("video"), s.getLong("duration"), s.getLong("size"), demo)
                requireMessage(source.id.isNotBlank() && source.durationMs >= 0 && source.size >= 0, R.string.backup_invalid)
                val photo = if (source.isVideo) null else RecipeJson.readPhoto(p.getString("recipe"))
                val video = if (source.isVideo) RecipeJson.readVideo(p.getString("recipe")) else null
                requireMessage(video == null || video.isValid(source.durationMs), R.string.backup_invalid)
                // Zusatzclips ebenso (Musik und Overlays lassen ohnehin nur content:// zu)
                requireMessage(video?.extraClips.orEmpty().all { it.source.uri.scheme == "content" }, R.string.backup_invalid)
                EditorProject(UUID.randomUUID().toString(), projectName(p.getString("name")), source, photo, video, p.optLong("created"), p.optLong("updated"))
            }, (0 until albums.length()).map { index ->
                val a = albums.getJSONObject(index); val members = a.getJSONArray("members")
                totalMembers += members.length()
                requireMessage(totalMembers <= AlbumRepository.MAX_MEMBERS, R.string.backup_invalid)
                val ids = (0 until members.length()).map { mark(members.getString(it)) }.toSet()
                VirtualAlbum(UUID.randomUUID().toString(), albumName(a.getString("name")), ids, a.optLong("created"), a.optLong("updated"))
            }, marks("favorites"), marks("archived"), json.optString("store").takeIf { it.isNotBlank() }, known)
        }
    }
}
