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


data class BackupReview(val projects: List<EditorProject>, val albums: List<VirtualAlbum>)

class ProjectBackup(private val database: ProjectDatabase) {
    suspend fun snapshot(): String = database.withTransaction {
        val projects = ProjectRepository(database).projects.first(); val albums = AlbumRepository(database).albums.first()
        // Bestände aus der Zeit vor den Grenzen: den Grund nennen statt „Sicherung ungültig“
        requireMessage(projects.size <= ProjectRepository.MAX_PROJECTS, R.string.project_limit)
        requireMessage(albums.size <= AlbumRepository.MAX_ALBUMS, R.string.album_limit_albums)
        encode(BackupReview(projects, albums)).also {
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
            if(id==null || database.projects().find(id)==null) projects.save(project.source, project.name, project.photo, project.video,restoredId=id)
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
            albums.create(name, album.mediaIds,restoredId=id)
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
            .put("projects", JSONArray(review.projects.map { p -> JSONObject().put("name", p.name)
                .put("source", JSONObject().put("id", p.source.id).put("uri", p.source.uri.toString()).put("name", p.source.name)
                    .put("album", p.source.album).put("timestamp", p.source.timestamp).put("video", p.source.isVideo)
                    .put("duration", p.source.durationMs).put("size", p.source.size).put("demo", p.source.isDemo))
                .put("recipe", if (p.source.isVideo) RecipeJson.video(requireNotNull(p.video)) else RecipeJson.photo(requireNotNull(p.photo))) }))
            .put("albums", JSONArray(review.albums.map { a -> JSONObject().put("name", a.name).put("members", JSONArray(a.mediaIds.toList())) })).toString()

        fun decode(value: String): BackupReview {
            requireMessage(value.toByteArray(Charsets.UTF_8).size <= MAX_BYTES, R.string.backup_invalid)
            val json = JSONObject(value)
            requireMessage(json.getString("format") == "luma-projects" && json.getInt("version") == 1, R.string.backup_invalid)
            val projects = json.getJSONArray("projects"); val albums = json.getJSONArray("albums")
            requireMessage(projects.length() <= ProjectRepository.MAX_PROJECTS && albums.length() <= AlbumRepository.MAX_ALBUMS, R.string.backup_invalid)
            var totalMembers = 0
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
                EditorProject(UUID.randomUUID().toString(), projectName(p.getString("name")), source, photo, video, 0, 0)
            }, (0 until albums.length()).map { index ->
                val a = albums.getJSONObject(index); val members = a.getJSONArray("members")
                totalMembers += members.length()
                requireMessage(totalMembers <= AlbumRepository.MAX_MEMBERS, R.string.backup_invalid)
                val ids = (0 until members.length()).map { members.getString(it).also { id ->
                    requireMessage(id.isNotBlank() && id.length <= 4096, R.string.backup_invalid)
                } }.toSet()
                VirtualAlbum(UUID.randomUUID().toString(), albumName(a.getString("name")), ids, 0, 0)
            })
        }
    }
}
