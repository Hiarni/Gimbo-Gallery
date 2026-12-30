package de.luma.gallery.data

import android.net.Uri
import androidx.room.Room
import androidx.room.withTransaction
import de.luma.gallery.model.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ProjectBackupTest {
    @Test fun referenceBackupRestoresIndependentProjectsAndResolvesAlbumNames() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val projects = ProjectRepository(database); val albums = AlbumRepository(database)
            val source = GalleryMedia("ref", Uri.parse("content://gone/image/1"), "A.png", "Device", 0)
            val recipe = PhotoRecipe(exposure = .3f, texts = listOf(PhotoText("t", "Two\nlines", opacity = .5f)))
            val id = projects.save(source, "Retained", photo = recipe)
            albums.create("Trip", setOf(source.id))
            val backup = ProjectBackup(database)
            val json = backup.snapshot()
            val checked = ProjectBackup.decode(json)
            backup.restore(checked)
            assertEquals(2, projects.projects.first().size)
            assertEquals(recipe, projects.find(id)!!.photo)
            assertTrue(projects.projects.first().all { it.source == source && it.photo == recipe })
            assertEquals(setOf("Trip", "Trip (2)"), albums.albums.first().map { it.name }.toSet())
        } finally { database.close() }
    }
    // Eine fremde Sicherung darf keine file://-Quelle eintragen (private Dateien der Galerie); Demo-Bilder aus der App bleiben möglich
    @Test fun backupsAcceptFileSourcesOnlyForBundledDemos() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val projects = ProjectRepository(database)
            projects.save(GalleryMedia("demo", Uri.parse("file:///android_asset/demo/a.jpg"), "a.jpg", "", 0, isDemo = true), "Demo", photo = PhotoRecipe())
            val json = ProjectBackup(database).snapshot()
            assertEquals(1, ProjectBackup.decode(json).projects.size)
            // org.json schreibt „\/“: nur den Ordner tauschen, file:///data/demo/a.jpg statt der Demo aus der App
            val private = json.replace("android_asset", "data").also { assertNotEquals(json, it) }
            assertTrue(runCatching { ProjectBackup.decode(private) }.isFailure)
            assertTrue(runCatching { ProjectBackup.decode(private.replace("\"demo\":true", "\"demo\":false")) }.isFailure)
            val clip = GalleryMedia("clip", Uri.parse("content://media/external/video/media/2"), "b.mp4", "", 0, isVideo = true, durationMs = 2000)
            val video = GalleryMedia("video", Uri.parse("content://media/external/video/media/1"), "a.mp4", "", 0, isVideo = true, durationMs = 2000)
            projects.save(video, "Film", video = VideoRecipe(0, 2000, extraClips = listOf(VideoClip("c", clip))))
            val withClip = ProjectBackup(database).snapshot()
            assertEquals(2, ProjectBackup.decode(withClip).projects.size)
            // Nur den Ort des Zusatzclips tauschen (das Rezept steht als Text in der Sicherung)
            val edited = org.json.JSONObject(withClip)
            val film = edited.getJSONArray("projects").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.single { it.getString("name") == "Film" } }
            film.put("recipe", org.json.JSONObject(film.getString("recipe")).apply { getJSONArray("clips").getJSONObject(0).getJSONObject("source").put("uri", "file:///data/x.mp4") }.toString())
            assertTrue(runCatching { ProjectBackup.decode(edited.toString()) }.isFailure)
        } finally { database.close() }
    }
    @Test fun invalidBackupCannotPartiallyImportProjects() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val valid = EditorProject("id", "Good", GalleryMedia("ref", Uri.parse("content://gone/1"), "A", "", 0), PhotoRecipe(), null, 0, 0)
            val review = BackupReview(listOf(valid, valid.copy(name = "\n")), emptyList())
            assertTrue(runCatching { ProjectBackup(database).restore(review) }.isFailure)
            assertTrue(ProjectRepository(database).projects.first().isEmpty())
            assertTrue(runCatching { ProjectBackup.decode("""{"format":"luma-projects","version":2,"projects":[],"albums":[]}""") }.isFailure)
        } finally { database.close() }
    }
    private fun limitOf(failure: Throwable?) = (failure as? de.luma.gallery.localization.ResourceFailure)?.messageRes
    private suspend fun fill(database: ProjectDatabase, count: Int) = database.withTransaction {
        repeat(count) { i -> database.projects().insert(ProjectEntity("p$i", "P$i", "s", "content://gone/$i", "A.png", "", 0, false, 0, 0, false, RecipeJson.photo(PhotoRecipe()), 0, 0)) }
    }
    @Test fun archiveRestoreChecksTheProjectLimitBeforeCopyingMedia() = runBlocking {
        val database=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),ProjectDatabase::class.java).build()
        try {
            fill(database, ProjectRepository.MAX_PROJECTS - 1)
            val source=GalleryMedia("ref",Uri.parse("content://gone/image/1"),"Photo.png","Camera",0)
            val project=EditorProject("old","Project",source,PhotoRecipe(),null,0,0)
            ProjectBackup(database).checkRoom(BackupReview(listOf(project),emptyList()),"job",emptySet())
            val failure=runCatching {ProjectBackup(database).checkRoom(BackupReview(listOf(project,project),emptyList()),"job",emptySet())}.exceptionOrNull()
            assertEquals(de.luma.gallery.R.string.project_limit,limitOf(failure))
        } finally {database.close()}
    }
    @Test fun backupOfAnOldStockAboveTheLimitNamesTheReason() = runBlocking {
        val database=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),ProjectDatabase::class.java).build()
        try {
            fill(database, ProjectRepository.MAX_PROJECTS + 1)
            assertEquals(de.luma.gallery.R.string.project_limit,limitOf(runCatching {ProjectBackup(database).snapshot()}.exceptionOrNull()))
        } finally {database.close()}
    }
    private fun photo(id: Int, name: String, size: Long) = "content://media/external/images/media/$id".let { GalleryMedia(it, Uri.parse(it), name, "Camera", 0, size = size) }
    private fun trip(vararg media: GalleryMedia, store: String? = "phone-a") = BackupReview(listOf(EditorProject("p", "Project", media.first(), PhotoRecipe(), null, 5, 9)),
        listOf(VirtualAlbum("a", "Trip", media.map { it.id }.toSet(), 3, 4)), setOf(media.first().id), setOf(media.last().id), store, if (store == null) emptyMap() else media.associate { it.id to KnownMedia(it.name, it.size) })
    // Anderes Handy: dieselbe Nummer ist dort ein fremdes Foto
    @Test fun aBackupFromAnotherDeviceFindsItsFilesByNameAndSizeAndNeverTakesForeignOnes() {
        val beach = photo(1234, "beach.jpg", 100); val lost = photo(1235, "lost.jpg", 200)
        val review = ProjectBackup.decode(ProjectBackup.encode(trip(beach, lost)))
        val foreign = listOf(photo(1234, "passport.jpg", 7), photo(1235, "other.jpg", 8), photo(20, "beach.jpg", 100))
        assertTrue(review.needsLibrary("phone-b")); assertFalse(review.needsLibrary("phone-a"))
        val (here, missing) = review.onDevice("phone-b", foreign)
        assertEquals(1, missing); assertEquals(setOf(foreign[2].id), here.albums.single().mediaIds); assertEquals(setOf(foreign[2].id), here.favorites); assertTrue(here.archived.isEmpty())
        assertEquals(foreign[2].uri, here.projects.single().source.uri)
        // Fehlt die Quelle, zeigt das Projekt auf nichts statt auf das fremde Foto
        val gone = trip(lost).onDevice("phone-b", foreign).first.projects.single().source
        assertEquals("gimbo.missing", gone.uri.authority); assertEquals("lost.jpg", gone.name)
        assertTrue(trip(beach).onDevice("phone-b", emptyList()).first.albums.single().mediaIds.isEmpty())
    }
    @Test fun aBackupFromTheSameLibraryStaysAsItIs() {
        val review = trip(photo(1, "a.jpg", 1), photo(2, "b.jpg", 2))
        assertEquals(review to 0, review.onDevice("phone-a", listOf(photo(1, "renamed-and-edited.jpg", 99))))
    }
    // Nach einem Systemupdate meldet Android einen anderen Wert: was beim Sichern nicht erreichbar war oder bearbeitet wurde, bleibt trotzdem
    @Test fun aSystemUpdateKeepsEveryEntryOfTheSameLibrary() {
        val here = listOf(photo(1, "a.jpg", 1), photo(2, "b.jpg", 2), photo(3, "edited.jpg", 30))
        val review = trip(here[0], here[1], photo(3, "edited.jpg", 3)).let { it.copy(favorites = it.favorites + photo(4, "card.jpg", 4).id) }
        assertEquals(review to 0, review.onDevice("phone-a-updated", here))
        // Anderes Gerät: derselbe Name unter derselben Nummer genügt nicht
        assertTrue(trip(photo(3, "image.jpg", 3)).onDevice("phone-b", listOf(photo(3, "image.jpg", 30))).first.favorites.isEmpty())
    }
    // Ohne Namen (zu groß oder ohne Zugriff gesichert) und ohne Projekte entscheidet allein das Gerät
    @Test fun aBackupWithoutNamesIsKeptOnTheSameDeviceOnly() {
        val review = BackupReview(emptyList(), listOf(VirtualAlbum("a", "Trip", setOf(photo(1, "a.jpg", 1).id), 1, 1)), setOf(photo(2, "b.jpg", 2).id), store = "v1|phone-a")
        assertEquals(review to 0, review.onDevice("v2|phone-a", listOf(photo(1, "a.jpg", 1))))
        val project = review.copy(projects = listOf(EditorProject("p", "P", photo(9, "deleted.jpg", 9), PhotoRecipe(), null, 1, 1)))
        assertEquals(project to 0, project.onDevice("v2|phone-a", listOf(photo(1, "a.jpg", 1))))
        val (there, missing) = review.onDevice("v1|phone-b", listOf(photo(1, "foreign.jpg", 1)))
        assertEquals(2, missing); assertTrue(there.albums.single().mediaIds.isEmpty() && there.favorites.isEmpty())
        val context = RuntimeEnvironment.getApplication(); android.provider.Settings.Secure.putString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID, "0123456789abcdef")
        val store = BackupReview.store(context); assertFalse("0123456789abcdef" in store); assertEquals(24, store.substringAfter('|').length)
    }
    @Test fun overlaysNeverShowForeignPhotos() {
        val clip = GalleryMedia("content://media/external/video/media/9", Uri.parse("content://media/external/video/media/9"), "v.mp4", "Camera", 0, true, 5000, size = 9)
        val logo = photo(1, "logo.png", 5); val recipe = VideoRecipe(0, 5000, overlays = listOf(VideoOverlay("o", imageUri = logo.id, startMs = 0, endMs = 1000)))
        val review = BackupReview(listOf(EditorProject("p", "P", clip, null, recipe, 1, 1)), emptyList(), store = "phone-a", known = mapOf(logo.id to KnownMedia(logo.name, logo.size)))
        fun image(library: List<GalleryMedia>) = review.onDevice("phone-b", library).first.projects.single().video!!.overlays.single().imageUri
        assertEquals("gimbo.missing", Uri.parse(image(listOf(photo(1, "foreign.jpg", 50)))).authority)
        assertEquals(photo(7, "logo.png", 5).id, image(listOf(photo(1, "foreign.jpg", 50), photo(7, "logo.png", 5))))
    }
    // Zu groß für alle Namen: die Mediathek bleibt genannt, sonst hielte ein anderes Gerät die Nummern für seine
    @Test fun anOversizedBackupStillNamesItsLibrary() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            val library = (1..3000).map { photo(it, "$it".padEnd(3000, 'x'), 1) }
            val review = ProjectBackup.decode(ProjectBackup(database).snapshot(library, library.map { it.id }.toSet(), store = "phone-a"))
            assertEquals("phone-a", review.store); assertTrue(review.known.isEmpty()); assertEquals(3000, review.favorites.size)
        } finally { database.close() }
    }
    // Ältere Sicherungen nennen nur bei Projekten Name und Größe
    @Test fun anOlderBackupProtectsProjectsAndKeepsAlbumEntries() {
        val a = photo(1, "a.jpg", 1); val absent = photo(2, "b.jpg", 2)
        assertEquals("gimbo.missing", trip(a, store = null).onDevice("x", listOf(photo(1, "foreign.jpg", 50))).first.projects.single().source.uri.authority)
        // Fehlt sie hier, könnte ihre Nummer später ein neues Foto bekommen; auf demselben Gerät (das meiste stimmt) bleibt sie, etwa für die Karte
        assertEquals("gimbo.missing", trip(absent, store = null).onDevice("x", listOf(a)).first.projects.single().source.uri.authority)
        val more = photo(3, "c.jpg", 3); val stock = trip(absent, store = null).let { it.copy(projects = it.projects + listOf(a, more).map { m -> EditorProject(m.name, m.name, m, PhotoRecipe(), null, 1, 1) }) }
        assertEquals(stock to 0, stock.onDevice("x", listOf(a, more)))
        assertEquals(setOf(a.id), trip(a, store = null).onDevice("x", listOf(photo(1, "foreign.jpg", 50))).first.albums.single().mediaIds)
        val old = ProjectBackup.decode("""{"format":"luma-projects","version":1,"projects":[],"albums":[{"name":"Trip","members":["${a.id}"]}]}""")
        assertTrue(old.needsLibrary("x")); assertNull(old.store); assertTrue(old.favorites.isEmpty() && old.known.isEmpty()); assertEquals(setOf(a.id), old.albums.single().mediaIds)
    }
    @Test fun marksAndDatesTravelWithTheBackup() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ProjectDatabase::class.java).build()
        try {
            var now = 100L; val source = photo(1, "a.jpg", 1)
            val projects = ProjectRepository(database) { now }; AlbumRepository(database) { now }.create("Trip", setOf(source.id))
            projects.save(source, "First", PhotoRecipe()); now = 200; projects.save(source, "Second", PhotoRecipe())
            val review = ProjectBackup.decode(ProjectBackup(database).snapshot(listOf(source, photo(2, "unused.jpg", 2)), setOf(source.id), setOf("x"), "phone-a"))
            assertEquals(setOf(source.id), review.favorites); assertEquals(setOf("x"), review.archived); assertEquals(mapOf(source.id to KnownMedia("a.jpg", 1)), review.known)
            projects.projects.first().forEach { projects.delete(it.id) }; ProjectBackup(database).restore(review)
            assertEquals(listOf("Second" to 200L, "First" to 100L), projects.projects.first().map { it.name to it.updatedAt })
            assertEquals(listOf(100L, 100L), AlbumRepository(database).albums.first().map { it.createdAt })
        } finally { database.close() }
    }
    @Test fun retryAfterCommittedRestoreDoesNotDuplicateProjectsOrAlbums() = runBlocking {
        val database=Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(),ProjectDatabase::class.java).build()
        try {
            val source=GalleryMedia("ref",Uri.parse("content://gone/image/1"),"Photo.png","Camera",0)
            val review=BackupReview(listOf(EditorProject("old","Project",source,PhotoRecipe(),null,0,0)),listOf(VirtualAlbum("old-album","Trip",setOf(source.id),0,0)))
            val backup=ProjectBackup(database)
            backup.restore(review,"restore-job");backup.restore(review,"restore-job")
            assertEquals(1,ProjectRepository(database).projects.first().size)
            assertEquals(1,AlbumRepository(database).albums.first().size)
            assertEquals(setOf(source.id),AlbumRepository(database).albums.first().single().mediaIds)
        } finally {database.close()}
    }

}
